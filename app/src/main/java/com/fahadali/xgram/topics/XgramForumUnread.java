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

import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import me.vkryl.leveldb.LevelDB;

/**
 * Chat list badge of groups with topics. The server doesn't lower a forum's unread count when its topics are read
 * one by one, and TDLib sends no update for it, so the badge would stay forever. Like the official apps, XGram counts
 * the unread messages of the topics instead.
 *
 * TDLib's own count still changes when new messages arrive: those changes are carried over to XGram's number.
 *
 * The badge itself shows how many topics have something unread, as the official apps do, or those messages (Settings ›
 * Chat list): {@link #badge}. Everything else (folder and app badges, reading a chat) goes by the messages.
 */
public final class XgramForumUnread {
  private XgramForumUnread () { }

  /** The badge XGram shows. */
  private static final Map<String, Integer> counts = new ConcurrentHashMap<>();
  /** The last count TDLib reported, to carry its changes (new messages) over. */
  private static final Map<String, Integer> tdlibCounts = new ConcurrentHashMap<>();
  private static final Set<String> requested = ConcurrentHashMap.newKeySet();
  private static final ThreadLocal<Boolean> applying = new ThreadLocal<>();
  /** TDLib's own count, before ghost mode lowers it: the app's chat object may already hold the lowered one. */
  private static final Map<String, Integer> rawCounts = new ConcurrentHashMap<>();

  private static String key (Tdlib tdlib, long chatId) {
    return tdlib.id() + "_" + chatId;
  }

  // Kept on disk, so a cold start shows the last counted badge instead of TDLib's stale one.

  private static final String PREFIX = "xgram_fu_";
  private static volatile boolean loaded;
  /** Loaded from disk and not counted again yet in this process. */
  private static final Set<String> restored = ConcurrentHashMap.newKeySet();
  private static final Set<String> dirty = ConcurrentHashMap.newKeySet();
  private static final java.util.concurrent.ScheduledExecutorService writer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
    Thread thread = new Thread(r, "XgramForumUnread");
    thread.setPriority(Thread.MIN_PRIORITY);
    return thread;
  });

  private static void ensureLoaded () {
    if (loaded) {
      return;
    }
    synchronized (XgramForumUnread.class) {
      if (loaded) {
        return;
      }
      for (LevelDB.Entry stored : Settings.instance().pmc().find(PREFIX)) {
        long[] values = stored.asLongArray();
        if (values == null || values.length < 2) {
          continue;
        }
        String key = stored.key().substring(PREFIX.length());
        if (counts.putIfAbsent(key, (int) values[0]) == null) {
          tdlibCounts.put(key, (int) values[1]);
          restored.add(key);
          if (values.length >= TOPICS_AT) {
            Set<Integer> topics = new HashSet<>();
            for (int i = TOPICS_AT; i < values.length; i++) {
              topics.add((int) values[i]);
            }
            unreadTopics.putIfAbsent(key, topics);
          }
        }
      }
      loaded = true;
    }
  }

  private static void save (String key) {
    if (dirty.add(key)) {
      writer.schedule(XgramForumUnread::flush, 1, java.util.concurrent.TimeUnit.SECONDS);
    }
  }

  /** The app goes to the background: writes pending badges now. */
  public static void flushNow () {
    writer.execute(XgramForumUnread::flush);
  }

  private static void flush () {
    for (String key : dirty.toArray(new String[0])) {
      dirty.remove(key);
      Integer count = counts.get(key);
      Integer tdlibCount = tdlibCounts.get(key);
      if (count == null || tdlibCount == null) {
        Settings.instance().pmc().remove(PREFIX + key);
      } else {
        Set<Integer> topics = unreadTopics.get(key);
        long[] values = new long[topics != null ? TOPICS_AT + topics.size() : 2];
        values[0] = count;
        values[1] = tdlibCount;
        if (topics != null) {
          values[2] = topics.size();
          int i = TOPICS_AT;
          for (int forumTopicId : topics) {
            values[i++] = forumTopicId;
          }
        }
        Settings.instance().pmc().putLongArray(PREFIX + key, values);
      }
    }
  }

  // The topics with something unread

  /** Where their ids start in what is stored; without them (stored by an older version) they aren't known yet. */
  private static final int TOPICS_AT = 3;

  /** Topics with something unread, by forum; no entry while they aren't known. A set in here is never changed, only replaced. */
  private static final Map<String, Set<Integer>> unreadTopics = new ConcurrentHashMap<>();

  /** Nothing is unread in the forum: no topic is either. */
  private static void clearTopics (String key) {
    unreadTopics.put(key, Collections.emptySet());
  }

  /**
   * Takes which topics have something unread; {@code seen}: the topics that were looked at, others stay as they are
   * (null: all of them were). Returns whether it changed anything.
   */
  private static boolean setTopics (String key, Set<Integer> unread, @Nullable Set<Integer> seen) {
    final boolean[] changed = new boolean[1];
    unreadTopics.compute(key, (k, known) -> {
      if (seen != null && known == null) {
        return null; // the topics that weren't looked at aren't known
      }
      Set<Integer> now = new HashSet<>(unread);
      if (seen != null) {
        for (Integer forumTopicId : known) {
          if (!seen.contains(forumTopicId)) {
            now.add(forumTopicId);
          }
        }
      }
      changed[0] = !now.equals(known);
      return now;
    });
    return changed[0];
  }

  /**
   * The number on a chat's badge: its unread messages or, for a group with topics, how many topics have some.
   * {@link Tdlib#CHAT_MARKED_AS_UNREAD} (a dot): marked as unread, or the topics aren't known yet, which takes a moment
   * once per group: a number of messages there would turn into one of topics.
   */
  public static int badge (Tdlib tdlib, TdApi.Chat chat) {
    if (chat.unreadCount <= 0) {
      return chat.isMarkedAsUnread ? Tdlib.CHAT_MARKED_AS_UNREAD : 0;
    }
    if (!tdlib.isForum(chat.id)) {
      return chat.unreadCount;
    }
    ensureLoaded();
    String key = key(tdlib, chat.id);
    Set<Integer> topics = unreadTopics.get(key);
    if (topics == null || !counts.containsKey(key)) {
      requestIfNeeded(tdlib, chat); // also a group that had nothing unread when its row was made
    }
    if (!XgramSettings.instance().forumTopicCount()) {
      return chat.unreadCount;
    }
    // A count from between two updates: something is unread, so at least one topic and never more than the messages.
    return topics != null ? Math.max(1, Math.min(topics.size(), chat.unreadCount)) : Tdlib.CHAT_MARKED_AS_UNREAD;
  }

  /** TDLib thread, {@code updateNewMessage}: its topic has something unread now, or nothing after a message of your own. */
  public static void onNewMessage (Tdlib tdlib, TdApi.Message message) {
    if (message.schedulingState != null || !tdlib.isForum(message.chatId)) {
      return;
    }
    String key = key(tdlib, message.chatId);
    // A message without a topic is one of General
    int forumTopicId = message.topicId == null ? XgramForums.GENERAL_TOPIC_ID :
      message.topicId instanceof TdApi.MessageTopicForum ? ((TdApi.MessageTopicForum) message.topicId).forumTopicId : 0;
    if (forumTopicId == 0) {
      return;
    }
    if (!message.isOutgoing) {
      arrived.merge(key, 1, Integer::sum);
    }
    Set<Integer> unread = message.isOutgoing ? Collections.emptySet() : Collections.singleton(forumTopicId);
    if (setTopics(key, unread, Collections.singleton(forumTopicId))) {
      onTopicsChanged(tdlib, message.chatId);
    }
  }

  /** A topic list of the forum knows these topics ({@code seen}, null: all of them), {@code unread} have something unread. */
  public static void onTopicsSeen (Tdlib tdlib, long chatId, Set<Integer> unread, @Nullable Set<Integer> seen) {
    if (setTopics(key(tdlib, chatId), unread, seen)) {
      tdlib.runOnTdlibThread(() -> onTopicsChanged(tdlib, chatId));
    }
  }

  /** TDLib thread: the number of topics may be another one with as many messages as before. */
  private static void onTopicsChanged (Tdlib tdlib, long chatId) {
    if (counts.containsKey(key(tdlib, chatId))) {
      save(key(tdlib, chatId));
    }
    if (XgramSettings.instance().forumTopicCount()) {
      redraw(tdlib, chatId);
    }
  }

  /** TDLib thread: runs the chat's unread count through the app once more, so every row shows its badge as it is now. */
  private static void redraw (Tdlib tdlib, long chatId) {
    TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null || chat.unreadCount <= 0) {
      return;
    }
    String key = key(tdlib, chatId);
    Integer raw = counts.containsKey(key) ? null : rawCounts.get(key); // not counted here: ghost mode lowers TDLib's again
    apply(tdlib, chat, raw != null ? raw : chat.unreadCount);
  }

  /** TDLib thread: sets the chat's unread count to XGram's; TDLib's own stays the one it was. */
  private static void apply (Tdlib tdlib, TdApi.Chat chat, int unreadCount) {
    applying.set(true);
    try {
      tdlib.xgramApplyReadInbox(chat.id, com.fahadali.xgram.ghost.XgramLocalRead.serverReadUpTo(tdlib, chat.id, chat.lastReadInboxMessageId), unreadCount);
    } finally {
      applying.set(false);
    }
  }

  /** Topics or messages was switched in Settings (shared by all accounts): the rows of all groups with topics follow. */
  public static void onBadgeModeChanged () {
    ensureLoaded();
    for (org.thunderdog.challegram.telegram.TdlibAccount account : org.thunderdog.challegram.telegram.TdlibManager.instance()) {
      Tdlib tdlib = account.activeTdlib();
      if (tdlib == null) {
        continue;
      }
      String prefix = tdlib.id() + "_";
      Set<Long> chatIds = new HashSet<>();
      for (Set<String> keys : java.util.Arrays.asList(counts.keySet(), unreadTopics.keySet())) {
        for (String key : keys) {
          if (key.startsWith(prefix)) {
            chatIds.add(Long.parseLong(key.substring(prefix.length())));
          }
        }
      }
      tdlib.runOnTdlibThread(() -> {
        for (long chatId : chatIds) {
          if (tdlib.isForum(chatId)) {
            redraw(tdlib, chatId);
          }
        }
      });
    }
  }

  /** New messages of a forum since TDLib last changed its count: after a while offline it adds many at once. */
  private static final Map<String, Integer> arrived = new ConcurrentHashMap<>();

  /**
   * TDLib thread, TDLib's count changed by {@code delta}: when messages were read or came in without XGram seeing in
   * which topics (the group read bit by bit on another device, too many messages while offline to get them all), the
   * topics are counted again. One group after the other.
   */
  private static void recountTopics (Tdlib tdlib, long chatId, int delta) {
    String key = key(tdlib, chatId);
    Integer seen = arrived.remove(key);
    Set<Integer> topics = unreadTopics.get(key);
    if (topics == null || !requested.contains(key)) {
      return; // a group not counted yet since the app started is counted with its row
    }
    // One message more than seen: its updateNewMessage may still come
    boolean missed = delta < 0 ? topics.size() > 1 : delta - (seen != null ? seen : 0) > 1;
    if (!missed) {
      return;
    }
    tdlib.ui().postDelayed(() -> refresh(tdlib, chatId), nextSlotDelay(0));
  }

  /**
   * TDLib thread, {@code updateNewChat}, before ghost mode: keeps TDLib's own count and, for a forum counted before,
   * puts the stored badge in its place (plus what TDLib's count changed by meanwhile). Returns whether it did.
   */
  public static boolean rewriteChat (Tdlib tdlib, TdApi.Chat chat) {
    ensureLoaded();
    String key = key(tdlib, chat.id);
    rawCounts.put(key, chat.unreadCount);
    Integer count = counts.get(key);
    if (count == null) {
      if (chat.unreadCount == 0 && tdlib.isForum(chat.id)) {
        clearTopics(key);
      }
      return false;
    }
    Integer previous = tdlibCounts.put(key, chat.unreadCount);
    int delta = previous != null ? chat.unreadCount - previous : 0;
    if (delta != 0) {
      count = Math.max(0, count + delta);
      counts.put(key, count);
    }
    if (count == 0) {
      clearTopics(key);
    }
    if (delta != 0 || previous == null) {
      save(key);
    }
    chat.unreadCount = count;
    return true;
  }

  /**
   * TDLib thread, {@code updateChatReadInbox}: replaces TDLib's count of a forum with XGram's. Returns false when
   * XGram doesn't know the forum's topics yet (TDLib's count stays).
   */
  public static boolean rewrite (Tdlib tdlib, TdApi.UpdateChatReadInbox update) {
    ensureLoaded();
    String key = key(tdlib, update.chatId);
    if (!Boolean.TRUE.equals(applying.get())) {
      rawCounts.put(key, update.unreadCount);
    }
    Integer count = counts.get(key);
    if (count == null) {
      if (update.unreadCount == 0 && tdlib.isForum(update.chatId)) {
        clearTopics(key);
      }
      return false;
    }
    if (!tdlib.isForum(update.chatId) && !XgramChannelInbox.isInbox(tdlib, update.chatId)) {
      counts.remove(key);
      tdlibCounts.remove(key);
      unreadTopics.remove(key);
      restored.remove(key);
      save(key);
      return false;
    }
    if (!Boolean.TRUE.equals(applying.get())) {
      Integer previous = tdlibCounts.put(key, update.unreadCount);
      int delta = previous != null ? update.unreadCount - previous : 0;
      if (delta != 0) {
        count = Math.max(0, count + delta);
        counts.put(key, count);
        if (count == 0) {
          clearTopics(key);
        } else {
          recountTopics(tdlib, update.chatId, delta);
        }
      }
      if (previous == null || previous != update.unreadCount) {
        save(key);
      }
    }
    update.unreadCount = count;
    return true;
  }

  /** The topics of a channel's direct messages changed: shows the sum of their unread messages. */
  public static void update (Tdlib tdlib, long chatId, int unreadCount) {
    update(tdlib, chatId, unreadCount, false);
  }

  /** The topics of a forum changed: the sum of their unread messages and which of them have some ({@link #onTopicsSeen}). */
  public static void update (Tdlib tdlib, long chatId, int unreadCount, Set<Integer> unread, @Nullable Set<Integer> seen) {
    update(tdlib, chatId, unreadCount, setTopics(key(tdlib, chatId), unread, seen));
  }

  private static void update (Tdlib tdlib, long chatId, int unreadCount, boolean topicsChanged) {
    String key = key(tdlib, chatId);
    if (!counts.containsKey(key)) {
      TdApi.Chat chat = tdlib.chat(chatId);
      if (chat == null) {
        return;
      }
      Integer raw = rawCounts.get(key);
      tdlibCounts.put(key, raw != null ? raw : chat.unreadCount);
    }
    Integer previous = counts.put(key, unreadCount);
    restored.remove(key);
    if (previous == null || previous != unreadCount || topicsChanged) {
      save(key);
    }
    // Always: after a TDLib restart the chat holds TDLib's count again even when the sum hasn't changed.
    tdlib.runOnTdlibThread(() -> {
      TdApi.Chat chat = tdlib.chat(chatId);
      if (chat != null && (chat.unreadCount != unreadCount || (topicsChanged && XgramSettings.instance().forumTopicCount()))) {
        apply(tdlib, chat, unreadCount);
      }
    });
  }

  /** The badge XGram shows for the forum, or TDLib's count when XGram hasn't counted it yet; -1 if the chat is unknown. */
  public static int current (Tdlib tdlib, long chatId) {
    Integer count = counts.get(key(tdlib, chatId));
    if (count != null) {
      return count;
    }
    TdApi.Chat chat = tdlib.chat(chatId);
    return chat != null ? chat.unreadCount : -1;
  }

  /** Whether XGram counts the forum's badge itself (TDLib's count is replaced). */
  public static boolean isCounted (Tdlib tdlib, long chatId) {
    return counts.containsKey(key(tdlib, chatId));
  }

  /**
   * TDLib thread: TDLib's own unread count of any chat, before XGram changes it (topic sums here, ghost mode's local
   * reads); -1 when no count was seen yet.
   */
  public static int rawCount (Tdlib tdlib, long chatId) {
    Integer raw = rawCounts.get(key(tdlib, chatId));
    return raw != null ? raw : -1;
  }

  /** {@code GetForumTopics} always asks the server, so a forum's badge is counted again at most this often. */
  private static final long REFRESH_DELAY_MS = 5000;
  /** Read positions of topics in forums whose badge XGram counts, by account_chat_topic. */
  private static final Map<String, Long> readIds = new ConcurrentHashMap<>();
  private static final Set<String> refreshPending = ConcurrentHashMap.newKeySet();
  private static final Map<String, Long> lastRefreshAt = new ConcurrentHashMap<>();

  /**
   * TDLib thread, {@code updateForumTopic}, before TDLib's topic cache takes it ({@code previous} is the cached topic,
   * if any): a topic read here, from a notification or on another device lowers the badge of a forum whose list isn't
   * open. Only a moved read position counts, so the refresh's own updates can't loop.
   */
  public static void onTopicUpdate (Tdlib tdlib, TdApi.UpdateForumTopic update, @Nullable TdApi.ForumTopic previous) {
    String key = key(tdlib, update.chatId);
    if (!counts.containsKey(key)) {
      return;
    }
    String topicKey = key + "_" + update.forumTopicId;
    Long known = readIds.put(topicKey, update.lastReadInboxMessageId);
    long previousRead = previous != null ? previous.lastReadInboxMessageId : known != null ? known : -1;
    if (previousRead != update.lastReadInboxMessageId) {
      long chatId = update.chatId;
      tdlib.ui().post(() -> refresh(tdlib, chatId));
    }
  }

  /**
   * Counts the forum's topics again from the server, at least {@link #REFRESH_DELAY_MS} after the call and after the
   * last count, one request for all calls in between. Skipped while a fully loaded topic list keeps the badge itself.
   */
  @UiThread
  public static void refresh (Tdlib tdlib, long chatId) {
    String key = key(tdlib, chatId);
    if (!refreshPending.add(key)) {
      return;
    }
    long now = SystemClock.uptimeMillis();
    Long last = lastRefreshAt.get(key);
    long delay = last == null && !counts.containsKey(key) ? 0 : Math.max(REFRESH_DELAY_MS, last != null ? last + REFRESH_DELAY_MS - now : 0);
    tdlib.ui().postDelayed(() -> {
      refreshPending.remove(key);
      if (ForumTopicList.isFullyLoaded(tdlib, chatId) || !tdlib.isForum(chatId)) {
        return;
      }
      long floodWait = XgramTopicFlood.waitMs(tdlib);
      if (floodWait > 0) {
        // The server asked to wait: counted once it may be asked again.
        tdlib.ui().postDelayed(() -> refresh(tdlib, chatId), floodWait);
        return;
      }
      lastRefreshAt.put(key, SystemClock.uptimeMillis());
      tdlib.send(new TdApi.GetForumTopics(chatId, "", 0, false, false, 0, 0, 0, 100), (topics, error) -> {
        if (topics == null) {
          XgramTopicFlood.onError(tdlib, error, 0);
          return;
        }
        for (TdApi.ForumTopic topic : topics.topics) {
          readIds.put(key + "_" + topic.info.forumTopicId, topic.lastReadInboxMessageId);
        }
        onCounted(tdlib, chatId, topics);
      });
    }, delay);
  }

  /** The first page of the forum's topics: the unread ones are in it, as topics come sorted by their last message. */
  private static void onCounted (Tdlib tdlib, long chatId, TdApi.ForumTopics topics) {
    int sum = 0;
    Set<Integer> unread = new HashSet<>();
    for (TdApi.ForumTopic topic : topics.topics) {
      XgramTopicMute.onSettings(tdlib, chatId, topic); // which ones are turned on by themselves
      int count = Math.max(0, XgramForums.normalizeUnread(tdlib, topic).unreadCount);
      if (count > 0) {
        sum += count;
        unread.add(topic.info.forumTopicId);
      }
    }
    final int unreadCount = sum;
    tdlib.ui().post(() -> {
      // A list that finished loading meanwhile knows more than these 100 topics.
      if (!ForumTopicList.isFullyLoaded(tdlib, chatId)) {
        update(tdlib, chatId, unreadCount, unread, null);
      }
    });
  }

  /** Chat list: counts the topics of a forum with unread messages once, so its badge is right without opening it. */
  public static void requestIfNeeded (Tdlib tdlib, TdApi.Chat chat) {
    String key = key(tdlib, chat.id);
    Integer raw = rawCounts.get(key);
    if (Math.max(raw != null ? raw : 0, chat.unreadCount) <= 0 || !tdlib.isForum(chat.id) || !requested.add(key)) {
      return;
    }
    // Spaced out: a chat list full of unread forums would otherwise ask for all of them at once.
    long chatId = chat.id;
    tdlib.ui().postDelayed(() -> sendRequest(tdlib, chatId, key), nextSlotDelay(0));
  }

  private static final long REQUEST_SPACING_MS = 300;
  private static long nextRequestAt;

  /** Reserves the next free request slot at least {@code minDelayMs} from now; returns the delay until it. */
  private static long nextSlotDelay (long minDelayMs) {
    long now = SystemClock.uptimeMillis();
    long at;
    synchronized (XgramForumUnread.class) {
      at = Math.max(now + minDelayMs, nextRequestAt);
      nextRequestAt = at + REQUEST_SPACING_MS;
    }
    return at - now;
  }

  private static void sendRequest (Tdlib tdlib, long chatId, String key) {
    long floodWait = XgramTopicFlood.waitMs(tdlib);
    if (floodWait > 0) {
      // The server asked to wait: back in the queue after the wait, still spaced out from the others.
      tdlib.ui().postDelayed(() -> sendRequest(tdlib, chatId, key), nextSlotDelay(floodWait));
      return;
    }
    tdlib.send(new TdApi.GetForumTopics(chatId, "", 0, false, false, 0, 0, 0, 100), (topics, error) -> {
      if (topics == null) {
        // The key stays requested until the retry, so rebuilt rows don't ask again meanwhile.
        tdlib.ui().postDelayed(() -> {
          requested.remove(key);
          TdApi.Chat chat = tdlib.chat(chatId);
          if (chat != null) {
            requestIfNeeded(tdlib, chat);
          }
        }, XgramTopicFlood.onError(tdlib, error, 30_000));
        return;
      }
      onCounted(tdlib, chatId, topics);
    });
  }

  /** TDLib thread: the client restarts and sends its chats again, so each forum is counted once more. */
  public static void onChatsReset (Tdlib tdlib) {
    com.fahadali.xgram.XgramAccountData.removeKeys(requested, tdlib.id() + "_");
  }

  public static void forgetAccount (int accountId) {
    String prefix = accountId + "_";
    com.fahadali.xgram.XgramAccountData.removeKeys(counts.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(tdlibCounts.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(unreadTopics.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(arrived.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(requested, prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(readIds.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(lastRefreshAt.keySet(), prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(restored, prefix);
    com.fahadali.xgram.XgramAccountData.removeKeys(rawCounts.keySet(), prefix);
    // On the writer thread, after any write still in flight.
    writer.execute(() -> Settings.instance().pmc().removeByPrefix(PREFIX + prefix));
  }
}
