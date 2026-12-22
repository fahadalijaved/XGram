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

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.history.XgramDeleted;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.ChatHeaderView;
import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDelegate;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import tgx.td.MessageId;
import tgx.td.Td;

/**
 * The messages people send to a channel you run (TDLib: an administered direct messages group with one topic per person):
 * a list with a row for each person ({@link XgramChannelInboxController}), and each person's messages as a chat of its own
 * instead of everybody's in one. TDLib sends every topic it knows with updateDirectMessagesChatTopic, whole each time, so
 * they are only kept here.
 */
public final class XgramChannelInbox {
  private XgramChannelInbox () { }

  public interface Listener {
    /** UI thread. */
    void onChannelTopicChanged (Tdlib tdlib, TdApi.DirectMessagesChatTopic topic);
  }

  /** The last choice for a channel's messages: everybody's in one chat, as Telegram X shows them. */
  public static final String KEY_MERGED_PREFIX = "xgram_dmm_";

  // Account and chat, then the topic's id
  private static final Map<String, Map<Long, TdApi.DirectMessagesChatTopic>> chats = new ConcurrentHashMap<>();
  /** Chats whose people are all known: only then do their unread messages add up to the chat's. */
  private static final Set<String> complete = ConcurrentHashMap.newKeySet();
  /** UI thread. */
  private static final Set<String> badgePending = new java.util.HashSet<>();
  /** UI thread. Weak: whoever listens keeps its listener in a field. */
  private static final Set<Listener> listeners = Collections.newSetFromMap(new WeakHashMap<>());

  private static String key (Tdlib tdlib, long chatId) {
    return tdlib.id() + "_" + chatId;
  }

  /** TDLib thread. */
  public static void onUpdate (Tdlib tdlib, TdApi.DirectMessagesChatTopic topic) {
    Map<Long, TdApi.DirectMessagesChatTopic> topics = chats.get(key(tdlib, topic.chatId));
    if (topics == null) {
      chats.put(key(tdlib, topic.chatId), topics = new ConcurrentHashMap<>());
    }
    topics.put(topic.id, topic);
    UI.post(() -> {
      for (Listener listener : new ArrayList<>(listeners)) {
        listener.onChannelTopicChanged(tdlib, topic);
      }
      postBadge(tdlib, topic.chatId);
    });
  }

  /** The list came to its end: every person is known. */
  @UiThread
  public static void onAllLoaded (Tdlib tdlib, long chatId) {
    complete.add(key(tdlib, chatId));
    postBadge(tdlib, chatId);
  }

  /** Reading one person doesn't lower the chat's own count (as in a forum): the chat list shows the sum instead. */
  @UiThread
  private static void postBadge (Tdlib tdlib, long chatId) {
    final String key = key(tdlib, chatId);
    if (!complete.contains(key) || !badgePending.add(key)) {
      return;
    }
    UI.post(() -> {
      badgePending.remove(key);
      if (!complete.contains(key)) {
        return;
      }
      long sum = 0;
      for (TdApi.DirectMessagesChatTopic topic : topics(tdlib, chatId)) {
        sum += topic.unreadCount;
      }
      XgramForumUnread.update(tdlib, chatId, (int) Math.min(Integer.MAX_VALUE, sum));
    }, 300L);
  }

  /** The account in this slot logged out, or its TDLib starts again and tells about everything anew. */
  public static void forgetAccount (int accountId) {
    com.fahadali.xgram.XgramAccountData.removeKeys(complete, accountId + "_");
    com.fahadali.xgram.XgramAccountData.removeKeys(chats.keySet(), accountId + "_");
  }

  @UiThread
  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  @UiThread
  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  @AnyThread
  @Nullable
  public static TdApi.DirectMessagesChatTopic find (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topicId) {
    return topicId instanceof TdApi.MessageTopicDirectMessages ? find(tdlib, chatId, ((TdApi.MessageTopicDirectMessages) topicId).directMessagesChatTopicId) : null;
  }

  @AnyThread
  @Nullable
  public static TdApi.DirectMessagesChatTopic find (Tdlib tdlib, long chatId, long topicId) {
    final Map<Long, TdApi.DirectMessagesChatTopic> topics = chats.get(key(tdlib, chatId));
    return topics != null ? topics.get(topicId) : null;
  }

  /** The people who wrote to the channel, the latest first. */
  @NonNull
  public static List<TdApi.DirectMessagesChatTopic> topics (Tdlib tdlib, long chatId) {
    final Map<Long, TdApi.DirectMessagesChatTopic> topics = chats.get(key(tdlib, chatId));
    final List<TdApi.DirectMessagesChatTopic> result = new ArrayList<>();
    if (topics != null) {
      for (TdApi.DirectMessagesChatTopic topic : topics.values()) {
        if (topic.order != 0) { // 0: not in the list (its messages were deleted)
          result.add(topic);
        }
      }
    }
    Collections.sort(result, (a, b) -> a.order != b.order ? Long.compare(b.order, a.order) : Long.compare(b.id, a.id));
    return result;
  }

  // Opening

  /** The messages of a channel you run. */
  public static boolean isInbox (Tdlib tdlib, long chatId) {
    final TdApi.Supergroup supergroup = tdlib.chatToSupergroup(chatId);
    return supergroup != null && supergroup.isAdministeredDirectMessagesGroup;
  }

  /** Whether a tap on it shows the people, not everybody's messages in one chat. */
  public static boolean opensAsList (Tdlib tdlib, long chatId) {
    return isInbox(tdlib, chatId) && !Settings.instance().pmc().getBoolean(KEY_MERGED_PREFIX + key(tdlib, chatId), false);
  }

  public static void setMerged (Tdlib tdlib, long chatId, boolean merged) {
    if (merged) {
      Settings.instance().pmc().putBoolean(KEY_MERGED_PREFIX + key(tdlib, chatId), true);
    } else {
      Settings.instance().pmc().remove(KEY_MERGED_PREFIX + key(tdlib, chatId));
    }
  }

  private static XgramChannelInboxController newController (TdlibDelegate context, TdApi.Chat chat) {
    final XgramChannelInboxController c = new XgramChannelInboxController(context.context(), context.tdlib());
    c.setArguments(new XgramChannelInboxController.Arguments(chat));
    return c;
  }

  /** The list in the chat's place, from wherever the chat was opened. */
  public static void openRouted (TdlibDelegate context, TdApi.Chat chat, boolean fromNotification) {
    XgramForums.openRoutedList(context, newController(context, chat), fromNotification);
  }

  /** From the chat with everybody's messages back to the list, which takes its place. */
  public static void showByPerson (TdlibDelegate context, TdApi.Chat chat) {
    if (XgramForums.openList(context, newController(context, chat), true)) {
      setMerged(context.tdlib(), chat.id, false);
    }
  }

  /** One person's messages: at the first unread one, else where they were left, else at the last. */
  public static void openTopic (TdlibDelegate context, TdApi.Chat chat, TdApi.DirectMessagesChatTopic topic) {
    final TdlibUi.ChatOpenParameters params = new TdlibUi.ChatOpenParameters().keepStack();
    params.messageTopicId = new TdApi.MessageTopicDirectMessages(topic.id);
    final Settings.SavedMessageId saved = topic.unreadCount > 0 ? null : Settings.instance().getScrollMessageId(context.tdlib().id(), chat.id, params.messageTopicId);
    if (topic.unreadCount > 0) {
      params.highlightMessage(MessagesManager.HIGHLIGHT_MODE_UNREAD, new MessageId(chat.id, topic.lastReadInboxMessageId != 0 ? topic.lastReadInboxMessageId : MessageId.MIN_VALID_ID));
    } else if (saved != null && saved.id != null && saved.id.getChatId() == chat.id && saved.id.getMessageId() != 0) {
      params.highlightMessage(MessagesManager.HIGHLIGHT_MODE_POSITION_RESTORE, saved.id);
    } else if (topic.lastMessage != null) {
      params.highlightMessage(MessagesManager.HIGHLIGHT_MODE_UNREAD, new MessageId(chat.id, topic.lastMessage.id));
    } else {
      params.highlightMessage(MessagesManager.HIGHLIGHT_MODE_NONE, null);
    }
    context.tdlib().ui().openChat(context, chat, params);
  }

  /** Asks, then deletes this person's messages, nobody else's. */
  @UiThread
  public static void confirmDelete (ViewController<?> c, TdApi.DirectMessagesChatTopic topic, @Nullable Runnable after) {
    final Tdlib tdlib = c.tdlib();
    c.showOptions(Lang.getString(R.string.XgramInboxDeleteConfirm, tdlib.senderName(topic.senderId)), new int[] {R.id.btn_delete, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramInboxDelete), Lang.getString(R.string.Cancel)},
      new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          tdlib.send(new TdApi.DeleteDirectMessagesChatTopicHistory(topic.chatId, topic.id), (ok, error) -> UI.post(() -> {
            if (error != null) {
              UI.showError(error);
            } else if (after != null && !c.isDestroyed()) {
              after.run();
            }
          }));
        }
        return true;
      });
  }

  // In the chat

  /**
   * The header of one person's messages: their photo and name, with the channel under it. False: the person isn't known
   * yet (a chat restored after Android closed XGram); they are asked for, and come with {@link Listener}.
   */
  @UiThread
  public static boolean bindHeader (Tdlib tdlib, ChatHeaderView headerCell, TdApi.Chat chat, TdApi.MessageTopic topicId) {
    headerCell.xgramSetStatusTopic(chat.id, topicId); // only their "typing…"
    final TdApi.DirectMessagesChatTopic topic = find(tdlib, chat.id, topicId);
    if (topic == null || topic.senderId == null) {
      if (topicId instanceof TdApi.MessageTopicDirectMessages) {
        tdlib.send(new TdApi.GetDirectMessagesChatTopic(chat.id, ((TdApi.MessageTopicDirectMessages) topicId).directMessagesChatTopicId), (result, error) -> {
          if (result != null) {
            onUpdate(tdlib, result);
          }
        });
      }
      return false;
    }
    headerCell.setForcedSubtitle(Lang.getString(R.string.XgramInboxTo, tdlib.chatTitle(chat)));
    headerCell.getAvatarReceiver().requestMessageSender(tdlib, topic.senderId, AvatarReceiver.Options.FULL_SIZE);
    headerCell.setShowVerify(false); // the channel's
    headerCell.setTitle(tdlib.senderName(topic.senderId));
    return true;
  }

  /**
   * A page of one person's messages after XGram put back the deleted ones it saved: those are kept without their topic,
   * so of them only what this person sent stays.
   */
  public static TdApi.Message[] onlyTopic (Tdlib tdlib, long chatId, TdApi.Message[] messages, TdApi.MessageTopic topicId) {
    final TdApi.DirectMessagesChatTopic topic = find(tdlib, chatId, topicId);
    final List<TdApi.Message> result = new ArrayList<>(messages.length);
    for (TdApi.Message message : messages) {
      final boolean fits;
      if (message.topicId != null) {
        fits = Td.equalsTo(message.topicId, topicId);
      } else {
        fits = !XgramDeleted.isDeleted(tdlib, message.chatId, message.id) || (topic != null && Td.equalsTo(message.senderId, topic.senderId));
      }
      if (fits) {
        result.add(message);
      }
    }
    return result.size() == messages.length ? messages : result.toArray(new TdApi.Message[0]);
  }
}
