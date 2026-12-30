/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.chats;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;

import androidx.annotation.AnyThread;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * "Read 7": how many have read the user's own messages in a small group, beside their time (TGMessage draws it). Telegram
 * sends no update when one more person reads a message, so the open chat asks: only for messages in sight, one at a time,
 * a new one often, an old one seldom, both less and less while nothing changes, and not once everybody has read it. Who they
 * are is in the message's menu.
 */
public final class XgramReaders {
  // Telegram's limits today; TDLib checks its own and answers with an error past them
  private static final int MAX_MEMBERS = 100;
  private static final long MAX_AGE = TimeUnit.DAYS.toSeconds(7);

  private static final long SETTLE = 300, ERROR_PAUSE = TimeUnit.MINUTES.toMillis(5);

  private static final class Readers {
    volatile int count;
    long askedAt;
    int unchanged; // answers in a row with the same number
    boolean isRefused; // Telegram doesn't tell: too old, or the group is too large
  }

  /** Kept while the app runs: a chat opened again shows them at once. */
  private static final LruCache<String, Readers> cache = new LruCache<>(1000);

  /** When an account may ask again after "too many requests". Main thread only. */
  private static final Map<Integer, Long> pausedUntil = new HashMap<>();

  private static String key (Tdlib tdlib, long chatId, long messageId) {
    return tdlib.id() + ":" + chatId + ":" + messageId;
  }

  /** One of the user's own in a group: TGMessage makes the counter only for these. */
  @AnyThread
  public static boolean canHave (Tdlib tdlib, TdApi.Message message) {
    return message.isOutgoing && !message.isChannelPost && message.schedulingState == null && message.chatId != 0 && tdlib.isMultiChat(message.chatId);
  }

  /** How many have read it as far as the app knows; 0: nobody, not known, or switched off. */
  @AnyThread
  public static int count (Tdlib tdlib, long chatId, long messageId) {
    if (!XgramSettings.instance().messageReaders()) {
      return 0;
    }
    final Readers readers = cache.get(key(tdlib, chatId, messageId));
    return readers != null ? readers.count : 0;
  }

  private final MessagesManager manager;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable check = this::check;
  private boolean isFocused, isAsking;

  public XgramReaders (MessagesManager manager) {
    this.manager = manager;
  }

  /** The chat is on the screen, or left it. */
  @UiThread
  public void setFocused (boolean isFocused) {
    this.isFocused = isFocused;
    onMessagesShown();
  }

  /** Other messages are in sight, or somebody read one: asked once the list has been still for a moment. */
  @UiThread
  public void onMessagesShown () {
    handler.removeCallbacks(check);
    if (isFocused && !isAsking && XgramSettings.instance().messageReaders()) {
      handler.postDelayed(check, SETTLE);
    }
  }

  private void check () {
    handler.removeCallbacks(check);
    if (!isFocused || isAsking || !XgramSettings.instance().messageReaders()) {
      return;
    }
    final long now = SystemClock.elapsedRealtime();
    long wait = -1, chatId = 0;
    int members = 0;
    for (TGMessage message : manager.xgramVisibleMessages()) {
      if (!message.xgramCanHaveReaders() || message.isUnread() || message.isSending() || message.isFailed()) {
        continue;
      }
      if (chatId != message.getChatId()) {
        chatId = message.getChatId();
        members = message.tdlib().chatMemberCount(chatId); // 0: not known yet, xgramOnMembersKnown() comes back
      }
      final long due = dueIn(message, members, now);
      if (due == 0) {
        final Long paused = pausedUntil.get(message.tdlib().id());
        if (paused != null && now < paused) {
          handler.postDelayed(check, paused - now);
          return;
        }
        ask(message);
        return;
      }
      if (due > 0 && (wait == -1 || due < wait)) {
        wait = due;
      }
    }
    if (wait != -1) {
      handler.postDelayed(check, Math.max(wait, 1000));
    }
  }

  /** In how long to ask about it (again), 0: now, -1: not at all. */
  private static long dueIn (TGMessage message, int members, long now) {
    final Tdlib tdlib = message.tdlib();
    final long age = tdlib.currentTimeMillis() / 1000L - message.getMessage().date;
    if (age >= MAX_AGE || members <= 1 || members > MAX_MEMBERS) {
      return -1;
    }
    final Readers readers = cache.get(key(tdlib, message.getChatId(), message.getId()));
    if (readers == null) {
      return 0;
    }
    if (readers.isRefused || readers.count >= members - 1) {
      return -1;
    }
    final long often = age < TimeUnit.MINUTES.toSeconds(10) ? 20 : age < TimeUnit.DAYS.toSeconds(1) ? 60 : 300;
    final long pause = Math.min(300, often << Math.min(readers.unchanged, 4));
    return Math.max(0, readers.askedAt + TimeUnit.SECONDS.toMillis(pause) - now);
  }

  private void ask (TGMessage message) {
    final Tdlib tdlib = message.tdlib();
    final long chatId = message.getChatId(), messageId = message.getId();
    isAsking = true;
    tdlib.send(new TdApi.GetMessageViewers(chatId, messageId), (viewers, error) -> UI.post(() -> {
      isAsking = false;
      final String key = key(tdlib, chatId, messageId);
      @Nullable Readers readers = cache.get(key);
      if (readers == null) {
        readers = new Readers();
        cache.put(key, readers);
      }
      readers.askedAt = SystemClock.elapsedRealtime();
      if (viewers != null) {
        readers.unchanged = readers.count == viewers.viewers.length ? readers.unchanged + 1 : 0;
        readers.count = viewers.viewers.length;
        message.xgramCheckReaders();
      } else if (error.code == 429) {
        pausedUntil.put(tdlib.id(), readers.askedAt + ERROR_PAUSE);
      } else if (error.code == 400) {
        readers.isRefused = true;
      }
      check();
    }));
  }
}
