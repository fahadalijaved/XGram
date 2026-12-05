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

import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.topics.XgramForums;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ChatsController;
import org.thunderdog.challegram.ui.MessagesController;

import tgx.td.data.MessageWithProperties;

import tgx.td.Td;

/**
 * Reply in another chat (official Telegram's): pick a chat (and a topic, in a forum), and that chat opens with the
 * message in its reply bar, so the reply shows the original with its sender, like Telegram users' cross-chat and
 * cross-topic replies. Like a normal reply, it then stays in that chat's draft until sent or cleared.
 */
public final class XgramReplyElsewhere {
  private XgramReplyElsewhere () { }

  public static void start (ViewController<?> context, TdApi.Message message) {
    Tdlib tdlib = context.tdlib();
    ChatsController picker = new ChatsController(context.context(), tdlib);
    picker.setArguments(new ChatsController.Arguments(new ChatsController.PickerDelegate() {
      @Override
      public boolean onChatPicked (TdApi.Chat chat, Runnable onDone) {
        if (!tdlib.canSendBasicMessage(chat)) {
          UI.showToast(R.string.YouCantSendMessages, Toast.LENGTH_SHORT);
          return false;
        }
        if (tdlib.isForum(chat.id)) {
          XgramForums.pickTopic(picker, chat.id, picked -> replyIn(context, picker, message, chat, picked.topicId));
        } else {
          replyIn(context, picker, message, chat, null);
        }
        return false;
      }

      @Override
      public int getTitleStringRes () {
        return R.string.XgramReplyElsewhereTitle;
      }
    }));
    context.navigateTo(picker);
    if (tdlib.isForum(message.chatId)) {
      // In a topics group the other topics come first; closing them shows all chats
      final TdApi.Chat here = tdlib.chat(message.chatId);
      UI.post(() -> {
        if (here != null && !picker.isDestroyed()) {
          XgramForums.pickTopic(picker, here.id, picked -> replyIn(context, picker, message, here, picked.topicId));
        }
      }, 300);
    }
  }

  // The reply waiting for the chat it was meant for: set in its reply bar when that chat opens

  private static @Nullable MessageWithProperties pending;
  private static long pendingChatId;
  private static @Nullable TdApi.MessageTopic pendingTopicId;
  private static long pendingUntil;

  private static void replyIn (ViewController<?> context, ViewController<?> picker, TdApi.Message message, TdApi.Chat chat, @Nullable TdApi.MessageTopic topicId) {
    Tdlib tdlib = context.tdlib();
    tdlib.getMessageProperties(message, properties -> tdlib.ui().post(() -> {
      if (properties == null || context.isDestroyed()) {
        return;
      }
      pending = new MessageWithProperties(message, properties);
      pendingChatId = chat.id;
      pendingTopicId = topicId;
      pendingUntil = android.os.SystemClock.uptimeMillis() + 120_000L;
      if (!picker.isDestroyed()) {
        picker.navigateBack();
      }
      // once the picker and the topics sheet have gone: a chat opened while the screen still animates is dropped
      openWhenIdle(context, chat.id, topicId, 0);
    }));
  }

  private static void openWhenIdle (ViewController<?> context, long chatId, @Nullable TdApi.MessageTopic topicId, int attempt) {
    UI.post(() -> {
      if (context.isDestroyed()) {
        return;
      }
      if (context.context().isNavigationBusy() && attempt < 30) {
        openWhenIdle(context, chatId, topicId, attempt + 1);
        return;
      }
      if (context instanceof MessagesController && apply((MessagesController) context)) {
        return; // the chat (and topic) it was already in
      }
      if (topicId instanceof TdApi.MessageTopicForum) {
        XgramForums.openTopicLink(context, chatId, (TdApi.MessageTopicForum) topicId, null, null);
      } else {
        context.tdlib().ui().openChat(context, chatId, new TdlibUi.ChatOpenParameters().keepStack());
      }
    }, attempt == 0 ? 350 : 100);
  }

  /** Called when a chat shows: puts the waiting reply in its reply bar if it's the chat (and topic) picked. */
  public static boolean apply (MessagesController c) {
    MessageWithProperties message = pending;
    if (message == null || c.getChatId() != pendingChatId || c.inPreviewMode() || c.isInForceTouchMode()) {
      return false;
    }
    if (android.os.SystemClock.uptimeMillis() > pendingUntil) {
      pending = null;
      return false;
    }
    TdApi.MessageTopic current = c.getMessageTopicId();
    if (pendingTopicId != null && (current == null || !Td.equalsTo(pendingTopicId, current))) {
      return false;
    }
    pending = null;
    c.showReply(message, null, 0, "", true, true);
    return true;
  }
}
