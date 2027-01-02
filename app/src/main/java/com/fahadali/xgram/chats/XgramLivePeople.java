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

import android.os.SystemClock;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibChatList;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MapController;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import me.vkryl.core.lambda.RunnableData;
import me.vkryl.leveldb.LevelDB;
import tgx.td.ChatId;
import tgx.td.ChatPosition;
import tgx.td.Td;

/**
 * XGram: everyone who shares a live location with you, on one map (the side menu's Live locations row, which is
 * there while somebody does). Telegram knows live locations per chat only: XGram notes the chats where one arrives, with the time it
 * ends, and asks those for the people in them, and the newest chats of the list too when the map opens (a location that
 * came while the app was away).
 */
public final class XgramLivePeople {
  private XgramLivePeople () { }

  public interface Listener {
    /** Any thread: a chat was added or its people have stopped. */
    void onLivePeopleChanged (Tdlib tdlib);
  }

  /** account_chat → when the last of its live locations ends, seconds (XgramAccountData removes them). */
  public static final String PREFIX = "xgram_live_";
  /** Telegram's "until I turn it off". */
  private static final int FOREVER = Integer.MAX_VALUE;
  private static final int RECENT_CHATS = 20, PER_CHAT = 100;

  private static final CopyOnWriteArraySet<Listener> listeners = new CopyOnWriteArraySet<>();
  private static final Map<Integer, Map<Long, Long>> noted = new ConcurrentHashMap<>();

  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  private static Map<Long, Long> map (Tdlib tdlib) {
    Map<Long, Long> map = noted.get(tdlib.id());
    if (map == null) {
      map = new ConcurrentHashMap<>();
      final String prefix = PREFIX + tdlib.id() + "_";
      final List<String> ended = new ArrayList<>();
      final long now = now(tdlib);
      for (LevelDB.Entry entry : Settings.instance().pmc().find(prefix)) {
        try {
          final long until = entry.asLong();
          if (until > now) {
            map.put(Long.parseLong(entry.key().substring(prefix.length())), until);
          } else {
            ended.add(entry.key());
          }
        } catch (Throwable ignored) { }
      }
      for (String key : ended) {
        Settings.instance().remove(key);
      }
      final Map<Long, Long> existing = noted.putIfAbsent(tdlib.id(), map);
      if (existing != null) {
        map = existing;
      }
    }
    return map;
  }

  /** The account in this slot logged out (its stored keys are removed by XgramAccountData). */
  public static void forgetAccount (int accountId) {
    noted.remove(accountId);
  }

  private static long now (Tdlib tdlib) {
    return tdlib.currentTimeMillis() / 1000L;
  }

  /** {@code until}: 0 when nobody there shares any more. */
  private static void note (Tdlib tdlib, long chatId, long until) {
    final Map<Long, Long> map = map(tdlib);
    final Long old = map.get(chatId);
    if (old != null ? old == until : until == 0) {
      return;
    }
    final String key = PREFIX + tdlib.id() + "_" + chatId;
    if (until == 0) {
      map.remove(chatId);
      Settings.instance().remove(key);
    } else {
      map.put(chatId, until);
      Settings.instance().putLong(key, until);
    }
    for (Listener listener : listeners) {
      listener.onLivePeopleChanged(tdlib);
    }
  }

  /** Not from secret, hidden and locked chats: their people stay in there. */
  private static boolean isOnMap (Tdlib tdlib, long chatId) {
    return !ChatId.isSecret(chatId) && !XgramHiddenChats.isHidden(tdlib, chatId) && !tdlib.hasPasscode(chatId);
  }

  /** The chats somebody shares in, as far as the app has heard; those that ended are left out. */
  private static List<Long> chats (Tdlib tdlib) {
    final List<Long> chats = new ArrayList<>();
    final long now = now(tdlib);
    for (Map.Entry<Long, Long> entry : map(tdlib).entrySet()) {
      if (entry.getValue() > now && isOnMap(tdlib, entry.getKey())) {
        chats.add(entry.getKey());
      }
    }
    return chats;
  }

  /** Whether somebody shares a live location with this account now. */
  public static boolean isAnyone (@Nullable Tdlib tdlib) {
    return tdlib != null && !chats(tdlib).isEmpty();
  }

  /** Somebody else's live location that hasn't ended. */
  private static boolean isLive (Tdlib tdlib, TdApi.Message message) {
    if (!Td.isLiveLocation(message.content) || message.isOutgoing || message.schedulingState != null || tdlib.isSelfSender(message) || tdlib.isChannel(message.chatId)) {
      return false;
    }
    final TdApi.MessageLiveLocation live = (TdApi.MessageLiveLocation) message.content;
    return live.location.livePeriod > 0 && live.expiresIn > 0;
  }

  private static long endOf (TdApi.Message message) {
    final int period = ((TdApi.MessageLiveLocation) message.content).location.livePeriod;
    return period == FOREVER ? Long.MAX_VALUE : (long) message.date + period;
  }

  /** A new message, as TDLib reports it. */
  public static void onNewMessage (Tdlib tdlib, TdApi.Message message) {
    if (isLive(tdlib, message)) {
      final Long old = map(tdlib).get(message.chatId);
      note(tdlib, message.chatId, Math.max(old != null ? old : 0, endOf(message)));
    }
  }

  /** When a chat nothing was noted for was asked last (uptime): its locations came while the app was closed, or are yours. */
  private static final Map<String, Long> asked = new ConcurrentHashMap<>();
  private static final long ASK_AGAIN_MS = 5 * 60_000L;

  /** A message changed: one that has ended may have been the chat's last, one that moves may be of somebody new here, or shared for longer than noted. */
  public static void onMessageContentChanged (Tdlib tdlib, long chatId, TdApi.MessageContent content) {
    if (!Td.isLiveLocation(content)) {
      return;
    }
    final Long until = map(tdlib).get(chatId);
    if (((TdApi.MessageLiveLocation) content).expiresIn == 0) {
      if (until != null) {
        ask(tdlib, chatId, null);
      }
    } else if ((until == null || until <= now(tdlib)) && !tdlib.isChannel(chatId)) {
      final String key = tdlib.id() + "_" + chatId;
      final long now = SystemClock.uptimeMillis();
      final Long last = asked.get(key);
      if (last == null || now - last > ASK_AGAIN_MS) {
        asked.put(key, now);
        ask(tdlib, chatId, null);
      }
    }
  }

  /** Messages are gone: the location may have been one of them. */
  public static void onMessagesDeleted (Tdlib tdlib, TdApi.UpdateDeleteMessages update) {
    if (update.isPermanent && map(tdlib).containsKey(update.chatId)) {
      ask(tdlib, update.chatId, null);
    }
  }

  /** Who shares in that chat now; {@code after} on TDLib's thread. */
  private static void ask (Tdlib tdlib, long chatId, @Nullable RunnableData<List<TdApi.Message>> after) {
    tdlib.send(new TdApi.GetChat(chatId), (chat, chatError) -> { }); // one from the last launch may not be loaded yet
    tdlib.send(new TdApi.SearchChatRecentLocationMessages(chatId, PER_CHAT), (messages, error) -> {
      final List<TdApi.Message> live = new ArrayList<>();
      if (messages != null) {
        long until = 0;
        for (TdApi.Message message : messages.messages) {
          if (message != null && isLive(tdlib, message)) {
            live.add(message);
            until = Math.max(until, endOf(message));
          }
        }
        note(tdlib, chatId, until);
      } else if (error != null && error.code == 400) {
        note(tdlib, chatId, 0); // you left it, or it is gone
      }
      if (after != null) {
        after.runWithData(live);
      }
    });
  }

  private static final long LOOK_AGAIN_MS = 10 * 60_000L;
  private static final Map<Integer, Long> looked = new ConcurrentHashMap<>();

  /**
   * Everyone's newest location, a person once; {@code after} on the main thread. {@code lookAround}: also in the newest
   * chats of the list, at most every ten minutes.
   */
  public static void load (Tdlib tdlib, boolean lookAround, RunnableData<List<TdApi.Message>> after) {
    final Collection<Long> chats = new LinkedHashSet<>(chats(tdlib));
    final long now = SystemClock.uptimeMillis();
    final Long last = looked.get(tdlib.id());
    if (!lookAround || (last != null && now - last < LOOK_AGAIN_MS)) {
      load(tdlib, chats, after);
      return;
    }
    looked.put(tdlib.id(), now);
    tdlib.chatList(ChatPosition.CHAT_LIST_MAIN).getChats(null, entries -> {
      int recent = 0;
      for (TdlibChatList.Entry entry : entries) {
        if (recent == RECENT_CHATS) {
          break;
        }
        final long chatId = entry.chat.id;
        if (!tdlib.isChannel(chatId) && !tdlib.isBotChat(chatId) && !tdlib.isSelfChat(chatId) && isOnMap(tdlib, chatId)) {
          chats.add(chatId);
          recent++;
        }
      }
      load(tdlib, chats, after);
    });
  }

  private static void load (Tdlib tdlib, Collection<Long> chats, RunnableData<List<TdApi.Message>> after) {
    final Map<Long, TdApi.Message> people = new HashMap<>();
    final int[] left = {chats.size()};
    if (chats.isEmpty()) {
      UI.post(() -> after.runWithData(new ArrayList<>()));
      return;
    }
    for (long chatId : chats) {
      ask(tdlib, chatId, messages -> {
        synchronized (people) {
          for (TdApi.Message message : messages) {
            final long sender = Td.getSenderId(message.senderId);
            final TdApi.Message other = people.get(sender);
            if (other == null || time(message) > time(other)) {
              people.put(sender, message);
            }
          }
          if (--left[0] > 0) {
            return;
          }
        }
        UI.post(() -> after.runWithData(new ArrayList<>(people.values())));
      });
    }
  }

  public static int time (TdApi.Message message) {
    return Math.max(message.date, message.editDate);
  }

  private static boolean isOpening;

  /** The map with everyone, or a word that nobody shares now. */
  public static void open (@Nullable ViewController<?> context) {
    if (context == null || isOpening) {
      return;
    }
    final Tdlib tdlib = context.tdlib();
    isOpening = true;
    load(tdlib, !isAnyone(tdlib), people -> {
      isOpening = false;
      if (context.isDestroyed()) {
        return;
      }
      if (people.isEmpty()) {
        UI.showToast(R.string.XgramLivePeopleNobody, Toast.LENGTH_SHORT);
      } else {
        tdlib.ui().openMap(context, MapController.Args.xgramEveryone(people));
      }
    });
  }
}
