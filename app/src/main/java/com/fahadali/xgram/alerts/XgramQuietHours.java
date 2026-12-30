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
package com.fahadali.xgram.alerts;

import android.app.TimePickerDialog;
import android.content.Context;
import android.icu.text.DateFormatSymbols;
import android.widget.Toast;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.chats.XgramChatPicks;
import com.fahadali.xgram.compose.XgramR5ChatPickers;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ChatsController;

import java.time.LocalDateTime;
import java.util.Calendar;

import tgx.td.ChatId;

/**
 * Notifications and sounds › Quiet hours: at night messages arrive without a sound, a vibration or a pop-up, and wait in
 * the notifications. The people and chats on the account's list get through. The hours are the same for all accounts.
 */
public final class XgramQuietHours {
  private XgramQuietHours () { }

  /** The list of each account. */
  public static final String PREFIX = "xgram_quietlist_";
  /** The people and chats that still get through. A secret chat is kept as its person ({@link #whoOf}). */
  public static final XgramChatPicks PICKS = new XgramChatPicks(PREFIX);

  private static final int DAY = 24 * 60;
  public static final int ALL_DAYS = 0b1111111;

  // Now

  /** Quiet hours are on, and it is night. */
  public static boolean isNow () {
    final XgramSettings settings = XgramSettings.instance();
    if (!settings.quietHours()) {
      return false;
    }
    final LocalDateTime now = LocalDateTime.now();
    return isQuietAt(settings.quietFrom(), settings.quietTo(), settings.quietDays(), now.getDayOfWeek().getValue() - 1, now.getHour() * 60 + now.getMinute());
  }

  /**
   * Whether {@code day} (Monday is 0) at {@code minute} is quiet. {@code days}: a bit for each day the hours start on, so a night that starts
   * on Friday goes on until Saturday morning. The same time twice is a whole day.
   */
  static boolean isQuietAt (int from, int to, int days, int day, int minute) {
    if (from < to) {
      return hasDay(days, day) && minute >= from && minute < to;
    }
    return minute >= from ? hasDay(days, day) : minute < to && hasDay(days, day + 6);
  }

  /** Whether the hours start on {@code day}: Monday is 0, and 7 is the next Monday. */
  public static boolean hasDay (int days, int day) {
    return (days & (1 << (day % 7))) != 0;
  }

  /**
   * A message of {@code chatId} makes no sound now. {@code settingsChatId}: whose notification settings count, which is the sender's
   * own chat when they mention you or reply to you in a group: then they get through as in their own chat.
   */
  public static boolean silences (Tdlib tdlib, long chatId, long settingsChatId) {
    // Saved Messages only tells you something that you planned yourself
    return isNow() && !tdlib.isSelfChat(chatId) && !getsThrough(tdlib, chatId) && !getsThrough(tdlib, settingsChatId);
  }

  /** A call of {@code userId} doesn't ring now. */
  public static boolean silencesCall (Tdlib tdlib, long userId) {
    return !XgramSettings.instance().quietCalls() && isNow() && !getsThrough(tdlib, ChatId.fromUserId(userId));
  }

  private static boolean getsThrough (Tdlib tdlib, long chatId) {
    return PICKS.contains(tdlib.id(), whoOf(tdlib, chatId));
  }

  private static long whoOf (Tdlib tdlib, long chatId) {
    if (ChatId.isSecret(chatId)) {
      final long userId = tdlib.chatUserId(chatId);
      return userId != 0 ? ChatId.fromUserId(userId) : chatId;
    }
    return chatId;
  }

  // The settings pages

  public static String time (int minutes) {
    return U.timeToString(minutes / 60, minutes % 60, 0);
  }

  public static String hours () {
    final XgramSettings settings = XgramSettings.instance();
    return Lang.getString(R.string.XgramQuietHoursOf, time(settings.quietFrom()), time(settings.quietTo()));
  }

  /** What stands under Use quiet hours: what they do, or until when they are on now. */
  public static String status () {
    if (!isNow()) {
      return Lang.getString(R.string.XgramQuietUseSub);
    }
    final XgramSettings settings = XgramSettings.instance();
    if (settings.quietFrom() == settings.quietTo()) {
      final LocalDateTime now = LocalDateTime.now();
      final int today = now.getDayOfWeek().getValue() - 1;
      if (hasDay(settings.quietDays(), now.getHour() * 60 + now.getMinute() >= settings.quietFrom() ? today + 1 : today)) {
        return Lang.getString(R.string.XgramQuietNowAlways); // the next day follows without a gap
      }
    }
    return Lang.getString(R.string.XgramQuietNow, time(settings.quietTo()));
  }

  /** The days in the order of the user's calendar: Monday is 0. */
  public static int[] week () {
    final int first = (Calendar.getInstance(Lang.locale()).getFirstDayOfWeek() + 5) % 7; // Sunday is 1 there
    final int[] week = new int[7];
    for (int i = 0; i < 7; i++) {
      week[i] = (first + i) % 7;
    }
    return week;
  }

  /** {@code width}: DateFormatSymbols.NARROW, ABBREVIATED or WIDE. */
  public static String dayName (int day, int width) {
    return DateFormatSymbols.getInstance(Lang.locale()).getWeekdays(DateFormatSymbols.STANDALONE, width)[(day + 1) % 7 + 1];
  }

  /** "Every day", or the names of the days. */
  public static String daysText () {
    final int days = XgramSettings.instance().quietDays();
    if (days == ALL_DAYS) {
      return Lang.getString(R.string.XgramQuietEveryDay);
    }
    final StringBuilder b = new StringBuilder();
    for (int day : week()) {
      if (hasDay(days, day)) {
        if (b.length() > 0) {
          b.append(Lang.getConcatSeparator());
        }
        b.append(dayName(day, DateFormatSymbols.ABBREVIATED));
      }
    }
    return b.toString();
  }

  /** The clock to set when they start or end; {@code after} once it is set. */
  public static void pickTime (Context context, boolean isStart, Runnable after) {
    final XgramSettings settings = XgramSettings.instance();
    final int time = isStart ? settings.quietFrom() : settings.quietTo();
    final String title = Lang.getString(isStart ? R.string.XgramQuietFrom : R.string.XgramNightTo);
    final boolean is24Hour = !UI.needAmPm();
    if (XgramR5ChatPickers.showTimePicker(context, title, time / 60, time % 60, is24Hour, (hour, minute) -> setTime(isStart, hour, minute, after))) {
      return;
    }
    final TimePickerDialog dialog = new TimePickerDialog(context, Theme.dialogTheme(), (view, hour, minute) -> setTime(isStart, hour, minute, after), time / 60, time % 60, is24Hour);
    dialog.setTitle(title);
    ViewSupport.showTimePicker(dialog);
  }

  private static void setTime (boolean isStart, int hour, int minute, Runnable after) {
    final int time = (hour * 60 + minute) % DAY;
    if (isStart) {
      XgramSettings.instance().setQuietFrom(time);
    } else {
      XgramSettings.instance().setQuietTo(time);
    }
    after.run();
  }

  /** Add a person or a chat: the chat list to pick from. {@code onAdded} on the main thread. */
  public static void pick (ViewController<?> context, Runnable onAdded) {
    final Tdlib tdlib = context.tdlib();
    final ChatsController picker = new ChatsController(context.context(), tdlib);
    picker.setArguments(new ChatsController.Arguments(new ChatsController.PickerDelegate() {
      @Override
      public boolean onChatPicked (TdApi.Chat chat, Runnable onDone) {
        if (tdlib.isSelfChat(chat)) {
          UI.showToast(R.string.XgramQuietSaved, Toast.LENGTH_SHORT);
          return false;
        }
        PICKS.set(tdlib.id(), whoOf(tdlib, chat.id), true);
        onAdded.run();
        picker.navigateBack();
        return false; // true would open the chat
      }

      @Override
      public int getTitleStringRes () {
        return R.string.XgramQuietAdd;
      }
    }));
    context.navigateTo(picker);
  }
}
