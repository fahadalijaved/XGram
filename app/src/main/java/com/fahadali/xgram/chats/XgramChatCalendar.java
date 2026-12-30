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

import com.fahadali.xgram.compose.XgramComposeController;
import com.fahadali.xgram.compose.XgramPage;

import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.ui.MessagesController;

import java.lang.ref.WeakReference;

import tgx.td.ChatId;
import tgx.td.MessageId;

/**
 * A chat's calendar (compose.pages.ChatCalendarPage), from the chat's menu or by holding the date that floats over its
 * messages. A tapped day is shown in the chat the calendar was opened from.
 */
public final class XgramChatCalendar {
  private XgramChatCalendar () { }

  public static final long FIRST_MESSAGE_ID = MessageId.MIN_VALID_ID;

  private static WeakReference<MessagesController> openedFrom;

  /** @param date a moment in the month to open at, in seconds; 0: today */
  public static void open (MessagesController c, int date) {
    openedFrom = new WeakReference<>(c);
    c.navigateTo(XgramComposeController.about(c.context(), c.tdlib(), XgramPage.CHAT_CALENDAR, c.getChatId() + ":" + date));
  }

  /** Back to the chat, at the first message of the day that starts at {@code date}. */
  public static void jump (ViewController<?> page, long chatId, int date) {
    final MessagesController c = openedFrom != null ? openedFrom.get() : null;
    page.navigateBack();
    if (c != null && !c.isDestroyed() && c.getChatId() == chatId) {
      c.jumpToBeginningOfTheDay(date);
    }
  }

  /** Telegram deletes by date in private chats and small groups only. */
  public static boolean canDeleteDays (Tdlib tdlib, long chatId) {
    return ChatId.isPrivate(chatId) || ChatId.isBasicGroup(chatId);
  }

  /** The other person's copy can go too. */
  public static boolean canDeleteForBoth (Tdlib tdlib, long chatId) {
    return ChatId.isPrivate(chatId) && !tdlib.isSelfChat(chatId) && !tdlib.isBotChat(chatId);
  }
}
