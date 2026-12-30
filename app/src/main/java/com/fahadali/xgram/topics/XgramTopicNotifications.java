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
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibForumTopicManager;
import org.thunderdog.challegram.telegram.TdlibNotification;
import org.thunderdog.challegram.telegram.TdlibNotificationGroup;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import me.vkryl.core.collection.IntList;
import me.vkryl.leveldb.LevelDB;
import tgx.td.Td;

/**
 * Notifications of a topic that is turned on in a muted group. TDLib only looks at the group and makes none, so they are
 * made here: as one more group of notifications next to TDLib's own, which Telegram X shows like any other (the same
 * look, sound, Reply and Mark as read). TDLib doesn't know them: what it would do with them (wait a moment, take away the
 * ones that were read or deleted, count them, bring them back after a restart) is done here and in TdlibNotificationHelper.
 * <p>
 * A push for such a topic makes XGram get the new messages, so it works with XGram closed too.
 */
public final class XgramTopicNotifications {
  private XgramTopicNotifications () { }

  /** Groups and notifications from here on are ours. TDLib counts its own up from 1. */
  private static final int FIRST_ID = 0x40000000;
  /** Older than this when it arrives (after days offline): too late to notify. */
  private static final long MAX_AGE_SECONDS = 24 * 60 * 60;
  /** More than this many of a topic aren't kept, only counted. */
  public static final int GROUP_SIZE = 10;
  /** Messages that come together make one notification, and one read at once makes none. */
  private static final long DELAY_MS = 500;
  /** You are using Telegram on another device: time to read it there, as TDLib gives its own. */
  private static final long OTHER_DEVICE_DELAY_MS = 30_000;

  /** Per account and group: what is shown, for after a restart ({@link Saved}). */
  public static final String PREFIX = "xgram_topicnote_";
  private static final String KEY_LAST_ID = "xgram_topicnotes_last";

  public static boolean isOwn (int id) {
    return id >= FIRST_ID;
  }

  /** The same for a topic every time: what is still shown from before the app was closed is replaced, not doubled. */
  public static int groupId (long chatId, int forumTopicId) {
    return FIRST_ID | (Long.hashCode(chatId * 31 + forumTopicId) & 0x1fffffff);
  }

  // Which messages

  /** The message is from a topic that is turned on while its group is muted, and TDLib doesn't notify about it. */
  public static boolean notifies (Tdlib tdlib, TdApi.Message message) {
    return isFromTopic(tdlib, message) && !isMentionByTdlib(tdlib, message);
  }

  private static boolean isFromTopic (Tdlib tdlib, TdApi.Message message) {
    if (message.isOutgoing || message.sendingState != null || message.schedulingState != null || !(message.topicId instanceof TdApi.MessageTopicForum) ||
      !XgramTopicMute.isOn(tdlib, message.chatId, ((TdApi.MessageTopicForum) message.topicId).forumTopicId)) {
      return false;
    }
    final TdApi.Chat chat = tdlib.chat(message.chatId);
    final TdApi.ChatMemberStatus status = chat != null ? tdlib.chatStatus(message.chatId) : null;
    return chat != null && (status == null || TD.isMember(status)) && !tdlib.chatNotificationsEnabled(chat) && !Td.isPinned(message.content);
  }

  /** TDLib notifies about mentions and replies to you itself, but not when the chat with their sender is muted. */
  private static boolean isMentionByTdlib (Tdlib tdlib, TdApi.Message message) {
    if (!message.containsUnreadMention || tdlib.notifications().areMentionsDisabled(message.chatId)) {
      return false;
    }
    final TdApi.Chat sender = tdlib.chat(Td.getSenderId(message.senderId));
    return sender != null ? tdlib.chatNotificationsEnabled(sender) : tdlib.scopeMuteFor(new TdApi.NotificationSettingsScopePrivateChats()) == 0;
  }

  /** The topic is open in front of you, by itself or among all messages: they are read as they come. */
  private static boolean isOnScreen (Tdlib tdlib, long chatId, TdApi.MessageTopic topicId) {
    if (UI.getUiState() != UI.State.RESUMED) {
      return false;
    }
    try {
      final ViewController<?> c = UI.getCurrentStackItem();
      if (!(c instanceof MessagesController) || !c.isSameTdlib(tdlib) || ((MessagesController) c).getActiveChatId() != chatId) {
        return false;
      }
      final TdApi.MessageTopic open = ((MessagesController) c).getMessageTopicId();
      return open != null ? Td.equalsTo(open, topicId) :
        ((MessagesController) c).getMessageThread() == null && !((MessagesController) c).areScheduledOnly() && !((MessagesController) c).inPreviewMode();
    } catch (Throwable ignored) { // the screens change on another thread
      return false;
    }
  }

  // New ones: they wait a moment, so messages that come together are one notification

  private static final class Pending {
    final Tdlib tdlib;
    final long chatId;
    final int forumTopicId;
    final List<TdApi.Message> messages = new ArrayList<>();

    Pending (Tdlib tdlib, long chatId, int forumTopicId) {
      this.tdlib = tdlib;
      this.chatId = chatId;
      this.forumTopicId = forumTopicId;
    }
  }

  /** Key: account and group. Guarded by itself. */
  private static final Map<String, Pending> pending = new HashMap<>();
  /** Account and chat: where something was shown. */
  private static final Set<String> shown = ConcurrentHashMap.newKeySet();

  private static String key (Tdlib tdlib, long id) {
    return tdlib.id() + "_" + id;
  }

  /** TDLib thread, on every new message. */
  public static void onNewMessage (Tdlib tdlib, TdApi.Message message) {
    try {
      if (!isFromTopic(tdlib, message)) {
        return;
      }
      final int forumTopicId = ((TdApi.MessageTopicForum) message.topicId).forumTopicId;
      final long age = tdlib.currentTimeMillis() / 1000L - message.date;
      final TdApi.ForumTopic topic = loadedTopic(tdlib, message.chatId, forumTopicId);
      final TdApi.Supergroup supergroup = tdlib.chatToSupergroup(message.chatId);
      if ((topic != null && message.id <= topic.lastReadInboxMessageId) || age > MAX_AGE_SECONDS ||
        (supergroup != null && message.date < supergroup.date) || isOnScreen(tdlib, message.chatId, message.topicId)) {
        return;
      }
      final String key = key(tdlib, groupId(message.chatId, forumTopicId));
      final Pending first = new Pending(tdlib, message.chatId, forumTopicId);
      synchronized (pending) {
        final Pending waiting = pending.get(key);
        if (waiting != null) {
          waiting.messages.add(message);
          return;
        }
        first.messages.add(message);
        pending.put(key, first);
      }
      if (topic == null) { // TDLib tells where a topic is read (on another device too) only once it was asked for it
        tdlib.ui().post(() -> tdlib.topics().findOrRequest(new TdlibForumTopicManager.Key(message.chatId, forumTopicId), null));
      }
      final long delay = isOnlineElsewhere(tdlib) ? Math.max(DELAY_MS, OTHER_DEVICE_DELAY_MS - Math.max(0, age - 1) * 1000L) : DELAY_MS;
      tdlib.notifications().xgramPost(() -> {
        synchronized (pending) {
          if (pending.get(key) != first) { // shown already, and what waits now has its own time
            return;
          }
        }
        show(tdlib, key);
      }, delay);
    } catch (Throwable t) {
      Log.e("Cannot notify about a topic", t);
    }
  }

  private static @Nullable TdApi.ForumTopic loadedTopic (Tdlib tdlib, long chatId, int forumTopicId) {
    final TdlibForumTopicManager.Entry entry = tdlib.topics().find(new TdlibForumTopicManager.Key(chatId, forumTopicId));
    return entry != null ? entry.value : null;
  }

  private static boolean isOnlineElsewhere (Tdlib tdlib) {
    final TdApi.User me = tdlib.isOnline() ? null : tdlib.myUser();
    return me != null && me.status instanceof TdApi.UserStatusOnline && ((TdApi.UserStatusOnline) me.status).expires > tdlib.currentTimeMillis() / 1000L;
  }

  /** Any thread: everything that waits is shown now: the app was only started for it, and may be closed again. */
  public static void showNow (Tdlib tdlib) {
    final List<String> keys = new ArrayList<>();
    synchronized (pending) {
      for (Map.Entry<String, Pending> entry : pending.entrySet()) {
        if (entry.getValue().tdlib == tdlib) {
          keys.add(entry.getKey());
        }
      }
    }
    for (String key : keys) {
      show(tdlib, key);
    }
  }

  private static void show (Tdlib tdlib, String key) {
    try {
      showImpl(tdlib, key);
    } catch (Throwable t) {
      Log.e("Cannot notify about a topic", t);
    }
  }

  private static void showImpl (Tdlib tdlib, String key) {
    final List<TdApi.Message> known;
    synchronized (pending) {
      final Pending waiting = pending.get(key);
      if (waiting == null) {
        return;
      }
      known = new ArrayList<>(waiting.messages);
    }
    if (known.isEmpty()) {
      synchronized (pending) {
        final Pending waiting = pending.get(key);
        if (waiting != null && waiting.messages.isEmpty()) {
          pending.remove(key);
        }
      }
      return;
    }
    final TdApi.Message first = known.get(0);
    final TdApi.ForumTopic topic = loadedTopic(tdlib, first.chatId, ((TdApi.MessageTopicForum) first.topicId).forumTopicId);
    final TdApi.ChatNotificationSettings settings = topic != null ? topic.notificationSettings : null;
    final boolean isSilent = settings != null && !settings.useDefaultSound && settings.soundId == 0;
    final boolean showPreview = tdlib.notifications().isShowPreviewEnabled(first.chatId, false);
    final List<TdApi.Message> skipped = new ArrayList<>();
    for (TdApi.Message message : known) { // not under the lock: it asks for chats
      if (!notifies(tdlib, message) || isOnScreen(tdlib, message.chatId, message.topicId)) {
        skipped.add(message);
      }
    }
    synchronized (pending) { // what was read or deleted meanwhile is gone from it, and what is from now on comes after this
      final Pending waiting = pending.remove(key);
      if (waiting == null) {
        return;
      }
      waiting.messages.removeIf(message -> {
        for (TdApi.Message skip : skipped) {
          if (skip == message) {
            return true;
          }
        }
        return false;
      });
      final int count = waiting.messages.size(), more = Math.max(0, count - GROUP_SIZE);
      if (count == 0) {
        return;
      }
      final TdApi.Notification[] added = new TdApi.Notification[count - more];
      for (int i = 0; i < added.length; i++) {
        final TdApi.Message message = waiting.messages.get(more + i);
        added[i] = new TdApi.Notification(nextId(), message.date, false, new TdApi.NotificationTypeNewMessage(message, showPreview));
      }
      Settings.instance().putInt(KEY_LAST_ID, lastId);
      shown.add(key(tdlib, waiting.chatId));
      tdlib.xgramOnNotificationGroup(new TdApi.UpdateNotificationGroup(
        groupId(waiting.chatId, waiting.forumTopicId), new TdApi.NotificationGroupTypeMessages(), waiting.chatId, waiting.chatId, isSilent ? 0 : 1,
        more, added, new int[0]
      ));
    }
  }

  private static int lastId;

  /** Goes up, also over restarts: Telegram X remembers up to which one a group was dismissed. */
  private static int nextId () {
    if (lastId == 0) {
      lastId = Math.max(FIRST_ID, Settings.instance().getInt(KEY_LAST_ID, 0));
    }
    return ++lastId;
  }

  // What TDLib does with its own

  /** What is shown for a topic: notifications and their messages, the oldest first. */
  public static final class Saved {
    public final int groupId;
    public final long chatId;
    public final int totalCount;
    public final int[] ids;
    public final long[] messageIds;

    private Saved (int groupId, long chatId, int totalCount, int[] ids, long[] messageIds) {
      this.groupId = groupId;
      this.chatId = chatId;
      this.totalCount = totalCount;
      this.ids = ids;
      this.messageIds = messageIds;
    }

    private long[] toArray () {
      final long[] value = new long[2 + ids.length * 2];
      value[0] = chatId;
      value[1] = totalCount;
      for (int i = 0; i < ids.length; i++) {
        value[2 + i * 2] = ids[i];
        value[3 + i * 2] = messageIds[i];
      }
      return value;
    }

    private static @Nullable Saved restore (int groupId, @Nullable long[] value) {
      if (value == null || value.length < 4 || value.length % 2 != 0) {
        return null;
      }
      final int count = value.length / 2 - 1;
      final int[] ids = new int[count];
      final long[] messageIds = new long[count];
      for (int i = 0; i < count; i++) {
        ids[i] = (int) value[2 + i * 2];
        messageIds[i] = value[3 + i * 2];
      }
      return new Saved(groupId, value[0], (int) value[1], ids, messageIds);
    }
  }

  /** Key: account and group. */
  private static final Map<String, Saved> saved = new ConcurrentHashMap<>();
  private static final Map<Integer, Boolean> loaded = new ConcurrentHashMap<>();

  private static Map<String, Saved> saved (int accountId) {
    loaded.computeIfAbsent(accountId, id -> { // another thread that asks meanwhile waits for it
      final String prefix = PREFIX + id + "_";
      for (LevelDB.Entry entry : Settings.instance().pmc().find(prefix)) {
        try {
          final int groupId = Integer.parseInt(entry.key().substring(prefix.length()));
          final Saved value = Saved.restore(groupId, entry.asLongArray());
          if (value != null) {
            saved.putIfAbsent(id + "_" + groupId, value);
            shown.add(id + "_" + value.chatId);
          }
        } catch (Throwable ignored) { }
      }
      return true;
    });
    return saved;
  }

  public static @Nullable Saved saved (Tdlib tdlib, int groupId) {
    return saved(tdlib.id()).get(key(tdlib, groupId));
  }

  /** The groups that are shown for a chat, or all of the account for 0. */
  public static List<Saved> savedOf (Tdlib tdlib, long chatId) {
    final List<Saved> found = new ArrayList<>();
    for (Map.Entry<String, Saved> entry : saved(tdlib.id()).entrySet()) {
      if (entry.getKey().startsWith(tdlib.id() + "_") && (chatId == 0 || entry.getValue().chatId == chatId)) {
        found.add(entry.getValue());
      }
    }
    return found;
  }

  /** Notifications thread, after every change of the group. */
  public static void save (Tdlib tdlib, int groupId, @Nullable TdlibNotificationGroup group) {
    final String key = key(tdlib, groupId);
    if (group == null || group.isEmpty()) {
      if (saved(tdlib.id()).remove(key) != null) {
        Settings.instance().remove(PREFIX + key);
      }
      return;
    }
    final int count = group.notifications().size();
    final int[] ids = new int[count];
    final long[] messageIds = new long[count];
    int i = 0;
    for (TdlibNotification notification : group.notifications()) {
      ids[i] = notification.getId();
      messageIds[i++] = notification.findMessageId();
    }
    final Saved value = new Saved(groupId, group.getChatId(), group.getTotalCount(), ids, messageIds);
    saved(tdlib.id()).put(key, value);
    Settings.instance().putLongArray(PREFIX + key, value.toArray());
  }

  /** Something of the chat is shown or about to be. */
  private static boolean isShown (Tdlib tdlib, long chatId) {
    saved(tdlib.id());
    return shown.contains(key(tdlib, chatId));
  }

  /** Any thread: read up to this message, in this topic or (null) in the whole chat: what waits doesn't come anymore. */
  public static void dropWaiting (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topicId, long upToMessageId) {
    synchronized (pending) {
      for (Pending waiting : pending.values()) {
        if (waiting.tdlib == tdlib && waiting.chatId == chatId) {
          waiting.messages.removeIf(message -> message.id <= upToMessageId && (topicId == null || Td.equalsTo(message.topicId, topicId)));
        }
      }
    }
  }

  /** TDLib thread: the group was read as a whole ("View as messages", or in an app without topics). The server's position, before ghost mode's. */
  public static void onChatRead (Tdlib tdlib, long chatId, long upToMessageId) {
    dropWaiting(tdlib, chatId, null, upToMessageId);
    if (isShown(tdlib, chatId)) {
      tdlib.notifications().xgramRemoveOwnNotifications(chatId, upToMessageId);
    }
  }

  /** Notifications thread: takes away what the group has up to this notification (dismissed, read or muted). */
  public static void remove (Tdlib tdlib, TdlibNotificationGroup group, int maxNotificationId) {
    final IntList ids = new IntList(group.notifications().size());
    for (TdlibNotification notification : group.notifications()) {
      if (notification.getId() <= maxNotificationId) {
        ids.append(notification.getId());
      }
    }
    remove(tdlib, group, ids.get(), true);
  }

  /** {@code andOlder}: and all before them that are only counted. */
  public static void remove (Tdlib tdlib, TdlibNotificationGroup group, int[] notificationIds, boolean andOlder) {
    if (notificationIds.length > 0) {
      tdlib.xgramOnNotificationGroup(new TdApi.UpdateNotificationGroup(
        group.getId(), new TdApi.NotificationGroupTypeMessages(), group.getChatId(), group.getChatId(), 0, andOlder ? -1 : 0, new TdApi.Notification[0], notificationIds
      ));
    }
  }

  /** Any thread: the topic is muted now, or does the same as its muted group again. */
  static void onTurnedOff (Tdlib tdlib, long chatId, int forumTopicId) {
    tdlib.notifications().xgramRemoveTopicNotifications(chatId, new TdApi.MessageTopicForum(forumTopicId), Long.MAX_VALUE, true);
  }

  /** TDLib thread. The ids are sorted. */
  public static void onMessagesDeleted (Tdlib tdlib, long chatId, long[] messageIds) {
    synchronized (pending) {
      for (Pending waiting : pending.values()) {
        if (waiting.tdlib == tdlib && waiting.chatId == chatId) {
          waiting.messages.removeIf(message -> java.util.Arrays.binarySearch(messageIds, message.id) >= 0);
        }
      }
    }
    if (isShown(tdlib, chatId)) {
      tdlib.notifications().xgramOnTopicMessagesDeleted(chatId, messageIds);
    }
  }

  /** TDLib thread. */
  public static void onMessageContentChanged (Tdlib tdlib, long chatId, long messageId, TdApi.MessageContent content) {
    synchronized (pending) {
      for (Pending waiting : pending.values()) {
        if (waiting.tdlib == tdlib && waiting.chatId == chatId) {
          for (TdApi.Message message : waiting.messages) {
            if (message.id == messageId) {
              message.content = content;
            }
          }
        }
      }
    }
    if (isShown(tdlib, chatId)) {
      tdlib.notifications().xgramOnTopicMessageChanged(chatId, messageId, content);
    }
  }

  static void forgetAccount (int accountId) {
    synchronized (pending) {
      com.fahadali.xgram.XgramAccountData.removeKeys(pending.keySet(), accountId + "_");
    }
    com.fahadali.xgram.XgramAccountData.removeKeys(shown, accountId + "_");
    com.fahadali.xgram.XgramAccountData.removeKeys(saved.keySet(), accountId + "_");
    loaded.remove(accountId);
  }

  // The buttons on a notification

  private static final String JOB = "xgram_topic_notification";
  /** Longer than this the app isn't kept for an answer. */
  private static final long MAX_WAIT_MS = 5_000;

  /** Requests of a notification's button that aren't answered yet, and what waits for them. Guarded by the list. */
  private static int sending;
  private static final List<Runnable> afterSending = new ArrayList<>();

  /** A button asks the server for something: run the result once it has answered. */
  static Runnable onSending (Tdlib tdlib) {
    synchronized (afterSending) {
      sending++;
    }
    tdlib.xgramIncrementJobReferenceCount(JOB);
    // TDLib says OK to the request itself before it is sent: this one is answered by the server, after it
    return () -> tdlib.send(new TdApi.GetCountryCode(), (country, error) -> {
      final List<Runnable> acts;
      synchronized (afterSending) {
        sending--;
        acts = sending == 0 ? new ArrayList<>(afterSending) : new ArrayList<>();
        if (sending == 0) {
          afterSending.clear();
        }
      }
      for (Runnable act : acts) {
        act.run();
      }
      tdlib.xgramDecrementJobReferenceCount(JOB);
    });
  }

  /** Runs it once what a button asked for has reached the server: the app may be stopped right after. */
  public static void whenSent (Tdlib tdlib, Runnable act) {
    final AtomicBoolean isDone = new AtomicBoolean();
    final Runnable once = () -> {
      if (!isDone.getAndSet(true)) {
        act.run();
      }
    };
    synchronized (afterSending) {
      if (sending > 0) {
        afterSending.add(once);
        tdlib.ui().postDelayed(once, MAX_WAIT_MS);
        return;
      }
    }
    once.run();
  }

  /** Mark as read: only this topic, the others keep what is unread in them. */
  public static void read (Tdlib tdlib, long chatId, int forumTopicId, long[] messageIds) {
    final Runnable done = onSending(tdlib);
    final Runnable view = () -> tdlib.send(new TdApi.ViewMessages(chatId, messageIds, new TdApi.MessageSourceForumTopicHistory(), true), (ok, error) -> done.run());
    if (loadedTopic(tdlib, chatId, forumTopicId) != null) {
      view.run();
    } else { // TDLib reads only in topics it knows
      tdlib.send(new TdApi.GetForumTopic(chatId, forumTopicId), (topic, error) -> view.run());
    }
  }
}
