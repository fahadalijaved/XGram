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

import android.content.res.Resources;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.data.TGChat;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.telegram.Tdlib;

import java.util.concurrent.TimeUnit;

import me.vkryl.core.StringUtils;

/**
 * What a screen reader says for the rows that draw themselves: a chat of the list and a message. Telegram X draws them on
 * one surface, so TalkBack found nothing in them, and its double tap did nothing.
 */
public final class XgramTalkBack {
  private XgramTalkBack () { }

  private static void add (StringBuilder b, @Nullable CharSequence text) {
    if (!StringUtils.isEmpty(text)) {
      b.append(b.length() > 0 ? ", " : "").append(text);
    }
  }

  private static void add (StringBuilder b, boolean condition, int string) {
    if (condition) {
      add(b, Lang.getString(string));
    }
  }

  /** The name, what is new in it, the last message and its time. */
  public static @Nullable CharSequence chat (@Nullable TGChat chat) {
    if (chat == null || chat.getTitle() == null) {
      return null;
    }
    final StringBuilder b = new StringBuilder(chat.getTitle().getText());
    final int unread = chat.getUnreadCount();
    if (unread > 0) {
      add(b, Lang.getString(R.string.XgramTalkUnread, Integer.toString(unread)));
    }
    add(b, unread == Tdlib.CHAT_MARKED_AS_UNREAD, R.string.XgramTalkMarked);
    add(b, chat.hasUnreadMentions(), R.string.XgramTalkMention);
    final String prefix = chat.getPrefix() != null ? chat.getPrefix().getText() : "";
    final String text = chat.getText() != null ? chat.getText().getText() : "";
    add(b, (prefix.isEmpty() || prefix.endsWith(" ") ? prefix : prefix + " ") + text);
    add(b, chat.getTime());
    if (!chat.isArchive()) {
      add(b, chat.isFailed(), R.string.XgramTalkFailed);
      add(b, chat.isOutgoing() && !chat.isFailed() && !chat.isSelfChat(), chat.isSending() ? R.string.XgramTalkSending : chat.isUnread() ? R.string.Sent : R.string.XgramTalkRead);
      add(b, chat.isPinned(), R.string.XgramTalkPinned);
      add(b, !chat.isSelfChat() && !chat.notificationsEnabled(), R.string.XgramTalkMuted);
    }
    return b;
  }

  /** Who sent it, what it is, when, and whether it was read. */
  public static CharSequence message (TGMessage message) {
    final TdApi.Message msg = message.getMessage();
    final StringBuilder b = new StringBuilder();
    final boolean isMine = msg.isOutgoing && !msg.isChannelPost;
    if (isMine) {
      add(b, Lang.getString(R.string.XgramTalkYou));
    } else if (!msg.isChannelPost && message.getSender() != null) {
      add(b, message.getSender().getName());
    }
    if (msg.replyTo != null && msg.replyTo.getConstructor() == TdApi.MessageReplyToMessage.CONSTRUCTOR) {
      add(b, Lang.getString(R.string.XgramTalkReply));
    }
    final int count = message.getCombinedMessageCount();
    if (msg.content.getConstructor() == TdApi.MessageText.CONSTRUCTOR) {
      add(b, ((TdApi.MessageText) msg.content).text.text);
    } else {
      add(b, ContentPreview.getChatListPreview(message.tdlib(), msg.chatId, msg, false).buildText(true));
    }
    if (count > 1) {
      add(b, Lang.getString(R.string.XgramTalkAlbum, Integer.toString(count)));
    }
    add(b, Lang.time(message.getDate(), TimeUnit.SECONDS));
    add(b, message.isEdited(), R.string.XgramTalkEdited);
    if (message.isFailed()) {
      add(b, Lang.getString(R.string.XgramTalkFailed));
    } else if (isMine) {
      add(b, Lang.getString(message.isNotSent() ? R.string.XgramTalkSending : message.isUnread() ? R.string.Sent : R.string.XgramTalkRead));
    }
    return b;
  }

  /**
   * A double tap on a picture, a video, a voice message or a file opens or plays it, as a finger on it does: how far from
   * the corner of what the message shows, in pixels. 0: it has nothing to open, and the double tap shows the message's menu.
   */
  public static int openAt (TGMessage message) {
    final int dp;
    switch (message.getMessage().content.getConstructor()) {
      case TdApi.MessageVoiceNote.CONSTRUCTOR:
      case TdApi.MessageAudio.CONSTRUCTOR:
      case TdApi.MessageDocument.CONSTRUCTOR:
        dp = 24; // the round button
        break;
      case TdApi.MessagePhoto.CONSTRUCTOR:
      case TdApi.MessageVideo.CONSTRUCTOR:
      case TdApi.MessageAnimation.CONSTRUCTOR:
      case TdApi.MessageVideoNote.CONSTRUCTOR:
      case TdApi.MessageLocation.CONSTRUCTOR:
      case TdApi.MessageVenue.CONSTRUCTOR:
      case TdApi.MessageContact.CONSTRUCTOR:
        dp = 48; // past the length and size in its corner
        break;
      default:
        return 0;
    }
    return Math.round(dp * Resources.getSystem().getDisplayMetrics().density);
  }
}
