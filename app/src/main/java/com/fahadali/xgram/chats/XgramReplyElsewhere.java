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
import org.thunderdog.challegram.core.Lang;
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
    final TdApi.Chat here = tdlib.chat(message.chatId);
    if (here != null && tdlib.isForum(here.id)) {
      // In a topics group its topics come first, over the chat; "Other chats" opens the chat list
      XgramForums.pickTopic(context, here.id, picked -> replyIn(context, null, message, here, picked.topicId),
        Lang.getString(R.string.XgramReplyElsewhereOther), () -> openPicker(context, message));
    } else {
      openPicker(context, message);
    }
  }

  private static void openPicker (ViewController<?> context, TdApi.Message message) {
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

  // The reply waiting for the chat it was meant for: set in its reply bar when that chat opens

  private static @Nullable MessageWithProperties pending;
  private static long pendingChatId;
  private static @Nullable TdApi.MessageTopic pendingTopicId;
  private static long pendingUntil;

  private static void replyIn (ViewController<?> context, @Nullable ViewController<?> picker, TdApi.Message message, TdApi.Chat chat, @Nullable TdApi.MessageTopic topicId) {
    Tdlib tdlib = context.tdlib();
    pending = null;
    pendingChatId = chat.id;
    pendingTopicId = topicId;
    pendingUntil = android.os.SystemClock.uptimeMillis() + 120_000L;
    // The chat opens right away; the reply goes in its reply bar as soon as the message's details are ready
    tdlib.getMessageProperties(message, properties -> tdlib.ui().post(() -> {
      if (properties == null || pendingChatId != chat.id || pendingTopicId != topicId) {
        return;
      }
      pending = new MessageWithProperties(message, properties);
      ViewController<?> top = context.context().navigation() != null ? context.context().navigation().getCurrentStackItem() : null;
      if (top instanceof MessagesController && !top.isDestroyed()) {
        apply((MessagesController) top);
      }
    }));
    if (picker != null && !picker.isDestroyed() && context instanceof MessagesController && ((MessagesController) context).getChatId() == chat.id &&
      (topicId == null ? ((MessagesController) context).getMessageTopicId() == null : Td.equalsTo(topicId, ((MessagesController) context).getMessageTopicId()))) {
      picker.navigateBack(); // the chat it started in: the reply is set there when it shows again
      return;
    }
    ViewController<?> from = picker != null && !picker.isDestroyed() ? picker : context;
    openWhenIdle(from, chat.id, topicId, 0, picker);
  }

  private static void openWhenIdle (ViewController<?> from, long chatId, @Nullable TdApi.MessageTopic topicId, int attempt, @Nullable ViewController<?> picker) {
    UI.post(() -> {
      if (from.isDestroyed()) {
        return;
      }
      if (from.context().isNavigationBusy() && attempt < 30) {
        // a sheet still closing: a chat opened now would be dropped
        openWhenIdle(from, chatId, topicId, attempt + 1, picker);
        return;
      }
      if (from instanceof MessagesController && isPendingChat((MessagesController) from)) {
        apply((MessagesController) from);
        return; // the chat (and topic) it was already in: the reply goes there, now or once its details are ready
      }
      // no waiting for its messages with the chat list still showing: the chat slides in and they fill in
      org.thunderdog.challegram.navigation.NavigationController.xgramNoWaitUntil = android.os.SystemClock.uptimeMillis() + 1500L;
      if (topicId instanceof TdApi.MessageTopicForum) {
        XgramForums.openTopicLink(from, chatId, (TdApi.MessageTopicForum) topicId, null, null);
      } else {
        from.tdlib().ui().openChat(from, chatId, new TdlibUi.ChatOpenParameters().keepStack());
      }
      if (picker != null) {
        pickerRemoving = true;
        removeWhenCovered(picker, 0);
      }
    }, attempt == 0 ? 0 : 60);
  }

  /** Back from the chat goes to where Reply in another chat started, not to the chat list it was picked from. */
  private static void removeWhenCovered (ViewController<?> picker, int attempt) {
    UI.post(() -> {
      if (picker.isDestroyed()) {
        pickerRemoving = false;
        return;
      }
      org.thunderdog.challegram.navigation.NavigationController navigation = picker.context().navigation();
      if (navigation == null) {
        pickerRemoving = false;
        return;
      }
      if (navigation.getCurrentStackItem() == picker || picker.context().isNavigationBusy()) {
        if (attempt < 40) {
          removeWhenCovered(picker, attempt + 1);
        } else {
          pickerRemoving = false;
        }
        return;
      }
      org.thunderdog.challegram.navigation.NavigationStack stack = navigation.getStack();
      int index = stack.indexOf(picker);
      if (index != -1) {
        stack.remove(index);
        picker.destroy();
      }
      pickerRemoving = false;
    }, 150);
  }

  private static boolean pickerRemoving;

  private static void showKeyboardWhenSettled (MessagesController c, int attempt) {
    UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      if ((pickerRemoving || c.context().isNavigationBusy() || !c.isFocused()) && attempt < 40) {
        showKeyboardWhenSettled(c, attempt + 1);
        return;
      }
      c.showKeyboard();
    }, attempt == 0 ? 120 : 80);
  }

  private static boolean isPendingChat (MessagesController c) {
    if (c.getChatId() != pendingChatId) {
      return false;
    }
    TdApi.MessageTopic current = c.getMessageTopicId();
    return pendingTopicId == null ? current == null : current != null && Td.equalsTo(pendingTopicId, current);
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
    // The keyboard opens once the chat has settled: opened while it still slid in (or while the picker was being
    // removed) it was closed again by the navigation, and had to be opened by hand
    c.showReply(message, null, 0, "", true, false);
    showKeyboardWhenSettled(c, 0);
    return true;
  }
}
