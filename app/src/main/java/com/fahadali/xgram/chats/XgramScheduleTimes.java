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

import android.content.Context;
import android.graphics.drawable.Drawable;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;

import java.util.Calendar;
import java.util.concurrent.TimeUnit;

/** The times on the schedule dial ({@link XgramScheduleDial}): from 15 minutes to tomorrow morning, and any other. */
public final class XgramScheduleTimes {
  private XgramScheduleTimes () { }

  private static final int MORNING_HOUR = 9;
  /** Before this hour "tomorrow morning" is the coming one: today's, for somebody still awake. */
  private static final int NIGHT_ENDS_HOUR = 5;

  @Nullable
  public static XgramScheduleDial newDial (ViewController<?> c, XgramScheduleDial.Callback callback) {
    final Context context = c.context();
    final Drawable morning = icon(context, R.drawable.baseline_brightness_5_24), calendar = icon(context, R.drawable.baseline_date_range_24), clock = icon(context, R.drawable.baseline_watch_later_24);
    if (morning == null || calendar == null || clock == null) {
      return null;
    }
    // The server's clock, as the other ways to schedule: a phone's wrong clock doesn't move the message
    final long now = c.tdlib().currentTime(TimeUnit.SECONDS);
    final long tomorrowMorning = nextMorning(now);
    final boolean today = isSameDay(now, tomorrowMorning);
    final XgramScheduleDial.Option[] options = {
      in(now, 15, R.string.XgramDial15m, Lang.getString(R.string.XgramDialInMinutes, "15")),
      in(now, 30, R.string.XgramDial30m, Lang.getString(R.string.XgramDialInMinutes, "30")),
      in(now, 60, R.string.XgramDial1h, Lang.getString(R.string.XgramDialInHour)),
      in(now, 180, R.string.XgramDial3h, Lang.getString(R.string.XgramDialInHours, "3")),
      new XgramScheduleDial.Option(null, morning, Lang.getString(today ? R.string.XgramDialThisMorning : R.string.XgramDialTomorrowMorning), Lang.getString(R.string.XgramDialAt, Lang.time(tomorrowMorning, TimeUnit.SECONDS)), (int) tomorrowMorning),
      new XgramScheduleDial.Option(null, calendar, Lang.getString(R.string.XgramDialCustom), Lang.getString(R.string.XgramDialCustomSub), 0)
    };
    return new XgramScheduleDial(context, options, clock, Lang.getString(R.string.XgramDialCancel), Lang.rtl(), callback);
  }

  @Nullable
  private static Drawable icon (Context context, @DrawableRes int res) {
    return ContextCompat.getDrawable(context, res);
  }

  private static XgramScheduleDial.Option in (long now, int minutes, int labelRes, String title) {
    final long at = now + TimeUnit.MINUTES.toSeconds(minutes);
    return new XgramScheduleDial.Option(Lang.getString(labelRes), null, title, when(now, at), (int) at);
  }

  private static String when (long now, long at) {
    final String time = Lang.time(at, TimeUnit.SECONDS);
    return Lang.getString(isSameDay(now, at) ? R.string.XgramDialToday : R.string.XgramDialTomorrow, time);
  }

  private static Calendar calendar (long seconds) {
    final Calendar c = Calendar.getInstance();
    c.setTimeInMillis(TimeUnit.SECONDS.toMillis(seconds));
    return c;
  }

  static boolean isSameDay (long a, long b) {
    final Calendar x = calendar(a), y = calendar(b);
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
  }

  /** The next morning at 9:00 in the phone's time zone; before 5:00 the one of the same day. */
  static long nextMorning (long now) {
    final Calendar c = calendar(now);
    if (c.get(Calendar.HOUR_OF_DAY) >= NIGHT_ENDS_HOUR) {
      c.add(Calendar.DAY_OF_YEAR, 1);
    }
    c.set(Calendar.HOUR_OF_DAY, MORNING_HOUR);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    return TimeUnit.MILLISECONDS.toSeconds(c.getTimeInMillis());
  }
}
