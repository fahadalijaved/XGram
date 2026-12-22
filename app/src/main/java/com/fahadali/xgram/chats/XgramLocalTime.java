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

import android.os.Build;
import android.text.format.DateFormat;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.TGCountry;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Someone's local time on their profile. Telegram only tells the time zone of businesses with opening hours; for others it
 * is the one the user picked for them (on this phone only), else a guess from the country of a phone number they can see,
 * when that country has a single time.
 */
public final class XgramLocalTime {
  private XgramLocalTime () { }

  /** Per account and person: a time zone's id, or {@link #HIDDEN}. Nothing: automatic. */
  public static final String PREFIX = "xgram_lt_";
  public static final String HIDDEN = "-";

  public static final int SOURCE_PICKED = 0, SOURCE_BUSINESS = 1, SOURCE_PHONE = 2;

  public static final class Zone {
    public final TimeZone zone;
    public final int source;

    Zone (TimeZone zone, int source) {
      this.zone = zone;
      this.source = source;
    }
  }

  private static String key (Tdlib tdlib, long userId) {
    return PREFIX + tdlib.id() + "_" + userId;
  }

  /** What was picked for this person: a time zone's id, {@link #HIDDEN}, or null for automatic. */
  @Nullable
  public static String picked (Tdlib tdlib, long userId) {
    final String value = Settings.instance().pmc().getString(key(tdlib, userId), null);
    return value == null || value.isEmpty() ? null : value;
  }

  public static void pick (Tdlib tdlib, long userId, @Nullable String zoneId) {
    if (zoneId != null) {
      Settings.instance().pmc().putString(key(tdlib, userId), zoneId);
    } else {
      Settings.instance().pmc().remove(key(tdlib, userId));
    }
  }

  /** Whether a person can have one here at all: not a bot, not yourself, not a deleted account. */
  public static boolean canHave (Tdlib tdlib, @Nullable TdApi.User user) {
    return user != null && user.type != null && user.type.getConstructor() == TdApi.UserTypeRegular.CONSTRUCTOR && !tdlib.isSelfUserId(user.id) && !user.isSupport;
  }

  /** The time zone to show on a profile, or null: not known, turned off, or a guess that is your own time anyway. */
  @Nullable
  public static Zone shown (Tdlib tdlib, @Nullable TdApi.User user, @Nullable TdApi.UserFullInfo full) {
    if (!XgramSettings.instance().profileLocalTime() || !canHave(tdlib, user)) {
      return null;
    }
    final String picked = picked(tdlib, user.id);
    if (HIDDEN.equals(picked)) {
      return null;
    }
    final TimeZone zone = picked != null ? zoneOf(picked) : null;
    if (zone != null) {
      return new Zone(zone, SOURCE_PICKED);
    }
    final Zone found = automatic(tdlib, user, full);
    final long now = System.currentTimeMillis();
    return found != null && (found.source != SOURCE_PHONE || found.zone.getOffset(now) != TimeZone.getDefault().getOffset(now)) ? found : null;
  }

  @Nullable
  public static Zone automatic (Tdlib tdlib, @Nullable TdApi.User user, @Nullable TdApi.UserFullInfo full) {
    final TdApi.BusinessOpeningHours hours = full != null && full.businessInfo != null ? full.businessInfo.openingHours : null;
    if (hours != null) {
      final TimeZone zone = zoneOf(hours.timeZoneId);
      if (zone != null) {
        return new Zone(zone, SOURCE_BUSINESS);
      }
    }
    if (user != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      try {
        final String country = country(tdlib, user);
        final TimeZone zone = country != null ? singleZone(country) : null;
        if (zone != null) {
          return new Zone(zone, SOURCE_PHONE);
        }
      } catch (Throwable ignored) { } // a country Android has no zones for
    }
    return null;
  }

  /**
   * The country of their number: the number itself if you can see it, else what Telegram says about a stranger who wrote
   * to you first (their country without the number); null: neither.
   */
  @Nullable
  private static String country (Tdlib tdlib, TdApi.User user) {
    if (user.phoneNumber != null && !user.phoneNumber.isEmpty()) {
      return countryOf(user.phoneNumber);
    }
    final TdApi.Chat chat = tdlib.chat(tgx.td.ChatId.fromUserId(user.id));
    if (chat != null && chat.actionBar instanceof TdApi.ChatActionBarReportAddBlock) {
      final TdApi.AccountInfo info = ((TdApi.ChatActionBarReportAddBlock) chat.actionBar).accountInfo;
      if (info != null && info.phoneNumberCountryCode != null && !info.phoneNumberCountryCode.isEmpty()) {
        return info.phoneNumberCountryCode;
      }
    }
    return null;
  }

  /** Why {@link #automatic} has nothing for this person. */
  public static String unknownReason (Tdlib tdlib, @Nullable TdApi.User user) {
    return Lang.getString(user != null && country(tdlib, user) != null ? R.string.XgramLocalTimeUnknownCountry : R.string.XgramLocalTimeUnknown);
  }

  @Nullable
  public static TimeZone zoneOf (@Nullable String id) {
    if (id == null || id.isEmpty()) {
      return null;
    }
    final TimeZone zone = TimeZone.getTimeZone(id);
    return "GMT".equals(zone.getID()) && !id.equals("GMT") ? null : zone; // Java's answer to an id it doesn't know
  }

  /** The country (ISO code) of an international number, by its longest matching calling code. */
  @Nullable
  static String countryOf (String phoneNumber) {
    final String digits = phoneNumber.startsWith("+") ? phoneNumber.substring(1) : phoneNumber;
    for (int length = Math.min(4, digits.length()); length > 0; length--) {
      final String code = digits.substring(0, length);
      final TGCountry.Country country = TGCountry.instance().get(code);
      if (country != null && code.equals(country.number)) {
        return country.code;
      }
    }
    return null;
  }

  /** The country's time zone when it is the same time everywhere in it now, else null: no guess. */
  @RequiresApi(Build.VERSION_CODES.N)
  @Nullable
  private static TimeZone singleZone (String country) {
    final Set<String> ids = android.icu.util.TimeZone.getAvailableIDs(android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, country, null);
    final long now = System.currentTimeMillis();
    TimeZone result = null;
    for (String id : ids) {
      final TimeZone zone = zoneOf(id);
      if (zone == null) {
        continue;
      }
      if (result == null) {
        result = zone;
      } else if (result.getOffset(now) != zone.getOffset(now)) {
        return null;
      }
    }
    return result;
  }

  // Texts

  /** "14:32", or "Wed 01:15" when it is another day there. */
  public static String time (TimeZone zone, long now) {
    final Date date = new Date(now);
    final java.text.DateFormat format = DateFormat.getTimeFormat(UI.getContext());
    format.setTimeZone(zone);
    final String time = format.format(date);
    final Calendar here = Calendar.getInstance(), there = Calendar.getInstance(zone);
    here.setTimeInMillis(now);
    there.setTimeInMillis(now);
    if (here.get(Calendar.DAY_OF_YEAR) == there.get(Calendar.DAY_OF_YEAR)) {
      return time;
    }
    final SimpleDateFormat day = new SimpleDateFormat("EEE", Locale.getDefault());
    day.setTimeZone(zone);
    return day.format(date) + " " + time;
  }

  /** "2 h ahead of you", "3 h 30 min behind you", "same time as you". */
  public static String difference (TimeZone zone, long now) {
    final int minutes = (zone.getOffset(now) - TimeZone.getDefault().getOffset(now)) / 60_000;
    if (minutes == 0) {
      return Lang.getString(R.string.XgramLocalTimeSame);
    }
    final int total = Math.abs(minutes), h = total / 60, m = total % 60;
    final String amount = h == 0 ? Lang.getString(R.string.XgramLocalTimeMin, m) : m == 0 ? Lang.getString(R.string.XgramLocalTimeHour, h) : Lang.getString(R.string.XgramLocalTimeHourMin, h, m);
    return Lang.getString(minutes > 0 ? R.string.XgramLocalTimeAhead : R.string.XgramLocalTimeBehind, amount);
  }

  /** The profile row: the time there and how far it is from yours. */
  public static String text (Zone zone) {
    final long now = System.currentTimeMillis();
    return time(zone.zone, now) + " · " + difference(zone.zone, now);
  }

  /** Under it: what this is, and where it comes from when that isn't certain. */
  public static String label (Zone zone) {
    return Lang.getString(zone.source == SOURCE_PHONE ? R.string.XgramLocalTimeFromPhone : zone.source == SOURCE_PICKED ? R.string.XgramLocalTimePicked : R.string.XgramLocalTime);
  }

  /** The page to pick a time zone for a person (compose/pages/LocalTimePage.kt, the same in both designs). */
  public static void openPicker (org.thunderdog.challegram.navigation.ViewController<?> from, long userId) {
    from.navigateTo(com.fahadali.xgram.compose.XgramComposeController.about(from.context(), from.tdlib(), com.fahadali.xgram.compose.XgramPage.LOCAL_TIME, Long.toString(userId)));
  }
}
