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
package com.fahadali.xgram.topics;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibForumTopicManager;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import me.vkryl.leveldb.LevelDB;

/**
 * Which forum topics are muted, for notifications. TDLib builds local notifications from the chat's mute state only
 * and never looks at the topic's own notification settings, so a muted topic keeps notifying while the app is
 * connected. This remembers the time until which each topic is muted, fed by updateForumTopic, loaded topics and
 * the mute actions themselves. The time is stored, not the duration, because TDLib sends nothing when a topic
 * mute expires.
 * <p>
 * A topic turned on inside a muted forum gets no notification from TDLib at all: {@link XgramTopicNotifications} makes
 * it. Which topics those are is stored, so a push that starts the app finds them before any topic is loaded.
 */
public final class XgramTopicMute {
  private XgramTopicMute () { }

  /** Per account, chat and topic: turned on by itself, now ({@link #ON}) or once its own mute is over (that time). */
  public static final String PREFIX = "xgram_topicon_";

  /** The topic does what its group does, or is turned on by itself whatever the group does. */
  private static final long FOLLOWS = 0, ON = -1;
  /** Muted for longer than this is muted forever. */
  private static final long FOREVER_MS = 366L * 24 * 60 * 60 * 1000;

  /** Key: account, chat and topic. Value: muted until this time (ms), {@link #ON} or {@link #FOLLOWS}. */
  private static final Map<String, Long> mutedUntil = new ConcurrentHashMap<>();
  private static final Map<Integer, Boolean> loaded = new ConcurrentHashMap<>();

  private static String key (Tdlib tdlib, long chatId, int forumTopicId) {
    return tdlib.id() + "_" + chatId + "_" + forumTopicId;
  }

  private static Map<String, Long> states (int accountId) {
    loaded.computeIfAbsent(accountId, id -> { // another thread that asks meanwhile waits for it
      for (LevelDB.Entry entry : Settings.instance().pmc().find(PREFIX + id + "_")) {
        try {
          mutedUntil.putIfAbsent(entry.key().substring(PREFIX.length()), entry.asLong());
        } catch (Throwable ignored) { }
      }
      return true;
    });
    return mutedUntil;
  }

  private static boolean isStored (long until) {
    return until == ON || (until > 0 && until - System.currentTimeMillis() < FOREVER_MS);
  }

  /** Remembers the topic's notification settings; returns the time until which it is muted (0 or less when it is not). */
  public static long onSettings (Tdlib tdlib, long chatId, int forumTopicId, @Nullable TdApi.ChatNotificationSettings settings) {
    long until;
    if (settings == null || settings.useDefaultMuteFor) {
      until = FOLLOWS;
    } else if (settings.muteFor <= 0) {
      until = ON;
    } else {
      until = System.currentTimeMillis() + settings.muteFor * 1000L;
    }
    final String key = key(tdlib, chatId, forumTopicId);
    final Long known = states(tdlib.id()).put(key, until);
    final long before = known != null ? known : FOLLOWS;
    if (isStored(until)) {
      if (!isStored(before) || Math.abs(before - until) > 60_000L) {
        Settings.instance().putLong(PREFIX + key, until);
      }
    } else if (isStored(before)) {
      Settings.instance().remove(PREFIX + key);
    }
    if (isOn(before) && !isOn(until)) {
      XgramTopicNotifications.onTurnedOff(tdlib, chatId, forumTopicId);
    }
    return until;
  }

  private static boolean isOn (long until) {
    return until != FOLLOWS && until <= System.currentTimeMillis();
  }

  /** Whether the topic is turned on by itself: it notifies also when its group is muted. */
  public static boolean isOn (Tdlib tdlib, long chatId, int forumTopicId) {
    final Long until = states(tdlib.id()).get(key(tdlib, chatId, forumTopicId));
    return until != null && isOn(until);
  }

  /** For how many seconds the topic is still muted by itself, 0 when it isn't. */
  public static int muteFor (Tdlib tdlib, long chatId, int forumTopicId) {
    final Long until = states(tdlib.id()).get(key(tdlib, chatId, forumTopicId));
    return until != null ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, (until - System.currentTimeMillis() + 999) / 1000L)) : 0;
  }

  public static void onSettings (Tdlib tdlib, long chatId, @Nullable TdApi.ForumTopic topic) {
    if (topic != null && topic.info != null) {
      onSettings(tdlib, chatId, topic.info.forumTopicId, topic.notificationSettings);
    }
  }

  /** Whether the topic is muted by its own settings. An unknown topic counts as not muted. */
  public static boolean isMuted (Tdlib tdlib, long chatId, int forumTopicId) {
    Long until = states(tdlib.id()).get(key(tdlib, chatId, forumTopicId));
    return until != null && until > System.currentTimeMillis();
  }

  /**
   * Whether the message's topic is muted. Safe on any thread. When the topic was never seen, its settings are
   * asked for so that the next messages of that topic are filtered; this one is let through.
   */
  public static boolean isMutedMessage (Tdlib tdlib, @Nullable TdApi.Message message) {
    if (message == null || !(message.topicId instanceof TdApi.MessageTopicForum)) {
      return false;
    }
    final long chatId = message.chatId;
    final int forumTopicId = ((TdApi.MessageTopicForum) message.topicId).forumTopicId;
    Long until = states(tdlib.id()).get(key(tdlib, chatId, forumTopicId));
    if (until == null) {
      TdlibForumTopicManager.Key key = new TdlibForumTopicManager.Key(chatId, forumTopicId);
      TdlibForumTopicManager.Entry entry = tdlib.topics().find(key); // synchronized, fine off the UI thread
      if (entry != null && entry.value != null) {
        until = onSettings(tdlib, chatId, forumTopicId, entry.value.notificationSettings);
      } else {
        tdlib.ui().post(() -> tdlib.topics().findOrRequest(key, (loadedEntry, inPlace) -> {
          if (loadedEntry.value != null) {
            onSettings(tdlib, chatId, forumTopicId, loadedEntry.value.notificationSettings);
          }
        }));
        return false;
      }
    }
    return until > System.currentTimeMillis();
  }

  public static void forgetAccount (int accountId) {
    com.fahadali.xgram.XgramAccountData.removeKeys(mutedUntil.keySet(), accountId + "_");
    loaded.remove(accountId);
    XgramTopicNotifications.forgetAccount(accountId);
  }
}
