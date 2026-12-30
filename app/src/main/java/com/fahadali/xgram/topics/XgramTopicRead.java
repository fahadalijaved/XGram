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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import me.vkryl.core.collection.LongList;

/**
 * Mark as read (and Reply) on the notification of a chat with topics: only the topics its messages are in are read. Read as
 * messages of the chat, everything older in all the other topics would be read too.
 */
public final class XgramTopicRead {
  private XgramTopicRead () { }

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

  /** Reads the messages, each in its own topic. {@code topicId}: the one all of them are in, null when it isn't known. */
  public static void read (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topicId, long[] messageIds) {
    final Runnable done = onSending(tdlib);
    if (topicId instanceof TdApi.MessageTopicForum) {
      readTopic(tdlib, chatId, ((TdApi.MessageTopicForum) topicId).forumTopicId, messageIds, done);
      return;
    }
    final Map<Integer, LongList> topics = new LinkedHashMap<>();
    final int[] left = {messageIds.length};
    for (long messageId : messageIds) {
      tdlib.send(new TdApi.GetMessage(chatId, messageId), (message, error) -> {
        final boolean isLast;
        synchronized (topics) {
          if (message != null && message.topicId instanceof TdApi.MessageTopicForum) {
            final int forumTopicId = ((TdApi.MessageTopicForum) message.topicId).forumTopicId;
            LongList ids = topics.get(forumTopicId);
            if (ids == null) {
              topics.put(forumTopicId, ids = new LongList(messageIds.length));
            }
            ids.append(messageId);
          }
          isLast = --left[0] == 0;
        }
        if (isLast) {
          readTopics(tdlib, chatId, topics, done);
        }
      });
    }
  }

  private static void readTopics (Tdlib tdlib, long chatId, Map<Integer, LongList> topics, Runnable done) {
    if (topics.isEmpty()) { // all of them are deleted
      done.run();
      return;
    }
    final int[] left = {topics.size()};
    for (Map.Entry<Integer, LongList> topic : topics.entrySet()) {
      readTopic(tdlib, chatId, topic.getKey(), topic.getValue().get(), () -> {
        final boolean isLast;
        synchronized (left) {
          isLast = --left[0] == 0;
        }
        if (isLast) {
          done.run();
        }
      });
    }
  }

  private static void readTopic (Tdlib tdlib, long chatId, int forumTopicId, long[] messageIds, Runnable done) {
    final Runnable view = () -> tdlib.send(new TdApi.ViewMessages(chatId, messageIds, new TdApi.MessageSourceForumTopicHistory(), true), (ok, error) -> done.run());
    final TdlibForumTopicManager.Entry entry = tdlib.topics().find(new TdlibForumTopicManager.Key(chatId, forumTopicId));
    if (entry != null && entry.value != null) {
      view.run();
    } else { // TDLib reads only in topics it knows
      tdlib.send(new TdApi.GetForumTopic(chatId, forumTopicId), (topic, error) -> view.run());
    }
  }
}
