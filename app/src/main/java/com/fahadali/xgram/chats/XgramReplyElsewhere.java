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

import tgx.td.Td;

/**
 * Reply in another chat (official Telegram's): pick a chat (and a topic, in a forum), and that chat opens with the
 * message in its reply bar, so the reply shows the original with its sender, like Telegram users' cross-chat and
 * cross-topic replies. The reply is put in that chat's draft, so it survives until sent or cleared.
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
  }

  private static void replyIn (ViewController<?> context, ViewController<?> picker, TdApi.Message message, TdApi.Chat chat, @Nullable TdApi.MessageTopic topicId) {
    Tdlib tdlib = context.tdlib();
    boolean sameTopic = chat.id == message.chatId && (topicId == null ? !(message.topicId instanceof TdApi.MessageTopicForum) : Td.equalsTo(topicId, message.topicId));
    TdApi.InputMessageReplyTo replyTo = sameTopic ?
      new TdApi.InputMessageReplyToMessage(message.id, null, 0, "") :
      new TdApi.InputMessageReplyToExternalMessage(message.chatId, message.id, null, 0, "");
    // Keep what was already typed there (the chat's own draft; a topic's draft comes with the topic)
    TdApi.DraftMessageContent content = topicId == null && chat.draftMessage != null && chat.draftMessage.content != null ?
      chat.draftMessage.content :
      new TdApi.DraftMessageContentText(new TdApi.FormattedText("", new TdApi.TextEntity[0]), null);
    TdApi.DraftMessage draft = new TdApi.DraftMessage(replyTo, (int) (System.currentTimeMillis() / 1000L), content, 0, null);
    tdlib.send(new TdApi.SetChatDraftMessage(chat.id, topicId, draft), (ok, error) -> tdlib.ui().post(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      if (context.isDestroyed()) {
        return;
      }
      if (!picker.isDestroyed()) {
        picker.navigateBack();
      }
      if (topicId instanceof TdApi.MessageTopicForum) {
        XgramForums.openTopicLink(context, chat.id, (TdApi.MessageTopicForum) topicId, null, null);
      } else {
        tdlib.ui().openChat(context, chat.id, new TdlibUi.ChatOpenParameters().keepStack());
      }
    }));
  }
}
