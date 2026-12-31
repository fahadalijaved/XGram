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

import android.content.Intent;
import android.icu.text.DisplayContext;
import android.icu.text.RelativeDateTimeFormatter;
import android.icu.util.ULocale;
import android.net.Uri;
import android.os.LocaleList;
import android.provider.CalendarContract;
import android.text.format.DateFormat;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.later.XgramLaterPicker;
import com.fahadali.xgram.later.XgramLaterTimes;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.collection.IntList;
import me.vkryl.core.StringUtils;

/**
 * XGram: dates and tracking numbers in a message can be tapped (Settings › Chats and messages › Media, links and
 * camera): the calendar, a reminder on the message, the parcel's page. They are found on the phone
 * ({@link XgramTextFinder}) and only while the message is drawn: what is copied, forwarded or edited has none of it.
 */
public final class XgramFinds {
  private XgramFinds () { }

  /** A part of a message's text that was found, not sent: Telegram's own dates are plain {@link TdApi.TextEntityTypeDateTime}. */
  public static final class Found extends TdApi.TextEntityTypeDateTime {
    public final XgramTextFinder.Find find;

    Found (XgramTextFinder.Find find) {
      super(find instanceof XgramTextFinder.Date ? (int) (((XgramTextFinder.Date) find).millis / 1000L) : 0, null);
      this.find = find;
    }
  }

  // Finders, one for the languages a text may be in: the app's, the phone's, English, and those of the text's script

  private static final Map<String, XgramTextFinder> finders = new LinkedHashMap<>();
  private static String making;

  private static List<Locale> locales (String text) {
    final LinkedHashMap<String, Locale> locales = new LinkedHashMap<>();
    add(locales, Lang.locale());
    final LocaleList phone = LocaleList.getDefault();
    for (int i = 0; i < phone.size() && i < 4; i++) {
      add(locales, phone.get(i));
    }
    add(locales, Locale.ENGLISH);
    for (int i = 0; i < text.length(); i++) {
      final Character.UnicodeBlock block = text.charAt(i) > 0x24f ? Character.UnicodeBlock.of(text.charAt(i)) : null;
      final String[] more = block == Character.UnicodeBlock.CYRILLIC ? new String[] {"ru", "uk"} : block == Character.UnicodeBlock.ARABIC ? new String[] {"ar", "ur", "fa"} :
        block == Character.UnicodeBlock.DEVANAGARI ? new String[] {"hi"} : null;
      if (more != null) {
        for (String language : more) {
          add(locales, Locale.forLanguageTag(language));
        }
        break;
      }
    }
    return new ArrayList<>(locales.values());
  }

  private static void add (Map<String, Locale> to, @Nullable Locale locale) {
    if (locale != null && !locale.getLanguage().isEmpty() && !to.containsKey(locale.getLanguage())) {
      to.put(locale.getLanguage(), locale);
    }
  }

  private static String[] relativeDays (Locale locale) {
    final RelativeDateTimeFormatter f = RelativeDateTimeFormatter.getInstance(ULocale.forLocale(locale), null, RelativeDateTimeFormatter.Style.LONG, DisplayContext.CAPITALIZATION_NONE);
    return new String[] {
      f.format(RelativeDateTimeFormatter.Direction.THIS, RelativeDateTimeFormatter.AbsoluteUnit.DAY),
      f.format(RelativeDateTimeFormatter.Direction.NEXT, RelativeDateTimeFormatter.AbsoluteUnit.DAY),
      f.format(RelativeDateTimeFormatter.Direction.NEXT_2, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
    };
  }

  /** Null while it is made: the names of days and months of some languages take a moment, and a message doesn't wait. */
  private static @Nullable XgramTextFinder finder (String text) {
    final List<Locale> locales = locales(text);
    final StringBuilder key = new StringBuilder();
    for (Locale locale : locales) {
      key.append(locale.getLanguage()).append(' ');
    }
    final String id = key.toString();
    synchronized (finders) {
      final XgramTextFinder finder = finders.get(id);
      if (finder != null || id.equals(making)) {
        return finder;
      }
      making = id;
    }
    Background.instance().post(() -> {
      XgramTextFinder made = null;
      try {
        final char[] order = DateFormat.getDateFormatOrder(UI.getContext());
        made = new XgramTextFinder(locales, XgramFinds::relativeDays, order.length > 0 && order[0] == 'M');
      } catch (Throwable t) {
        Log.e("XGram: no finder for dates", t);
      }
      synchronized (finders) {
        if (made != null) {
          finders.put(id, made);
          making = null;
        } // else: not again until the app starts anew
      }
    });
    return null;
  }

  /** Called when the app shows its first chat, so that the first messages already have it. */
  public static void prepare () {
    if (XgramSettings.instance().textFinds()) {
      finder("");
    }
  }

  /** The text as it is drawn: with a tappable part for each date and tracking number found in it. */
  public static @NonNull TdApi.FormattedText mark (@NonNull TGMessage msg, @NonNull TdApi.FormattedText text) {
    if (!XgramSettings.instance().textFinds() || StringUtils.isEmpty(text.text) || msg.isSponsoredMessage()) {
      return text;
    }
    boolean hasDigit = false;
    for (int i = 0; i < text.text.length() && !hasDigit; i++) {
      hasDigit = Character.isDigit(text.text.charAt(i));
    }
    final TdApi.Message message = msg.getMessage();
    if (!hasDigit || message == null) {
      return text;
    }
    try {
      final XgramTextFinder finder = finder(text.text);
      if (finder == null) {
        return text;
      }
      final long now = msg.tdlib().currentTimeMillis();
      final long sentAt = message.date > 0 ? message.date * 1000L : now;
      // News are full of dates: in a channel only those with a time
      final List<XgramTextFinder.Find> finds = finder.find(text.text, sentAt, now, TimeZone.getDefault(), message.isChannelPost);
      if (finds.isEmpty()) {
        return text;
      }
      final List<TdApi.TextEntity> entities = new ArrayList<>();
      if (text.entities != null) {
        Collections.addAll(entities, text.entities);
      }
      final int sent = entities.size();
      for (XgramTextFinder.Find find : finds) {
        boolean isFree = true;
        for (int i = 0; i < sent && isFree; i++) {
          final TdApi.TextEntity entity = entities.get(i);
          isFree = find.end <= entity.offset || find.start >= entity.offset + entity.length; // a link or a bold word stays what it is
        }
        if (isFree) {
          entities.add(new TdApi.TextEntity(find.start, find.end - find.start, new Found(find)));
        }
      }
      if (entities.size() == sent) {
        return text;
      }
      Collections.sort(entities, (a, b) -> a.offset != b.offset ? Integer.compare(a.offset, b.offset) : Integer.compare(b.length, a.length));
      return new TdApi.FormattedText(text.text, entities.toArray(new TdApi.TextEntity[0]));
    } catch (Throwable t) {
      Log.e("XGram: looking for dates failed", t);
      return text;
    }
  }

  // The tap

  private static final int CALENDAR = 1, REMIND_BEFORE = 2, REMIND = 3, TRACK = 4, COPY = 5;
  private static final long HOUR = TimeUnit.HOURS.toMillis(1);

  /** A date or a tracking number in {@code msg} was tapped. */
  public static boolean onClick (@NonNull TGMessage msg, String text, TdApi.TextEntityTypeDateTime type) {
    final ViewController<?> c = msg.controller();
    if (c == null || c.isDestroyed()) {
      return false;
    }
    final XgramTextFinder.Find find = type instanceof Found ? ((Found) type).find : null;
    if (find instanceof XgramTextFinder.Parcel) {
      openParcel(c, (XgramTextFinder.Parcel) find);
      return true;
    }
    if (find == null && type.unixTime * 1000L <= System.currentTimeMillis()) {
      return false; // Telegram's own date, and it is over: the calendar opens on that day
    }
    final XgramTextFinder.Date date = (XgramTextFinder.Date) find;
    final long millis = date != null ? date.millis : type.unixTime * 1000L, endMillis = date != null ? date.endMillis : 0;
    final boolean isAllDay = date != null && date.isAllDay;
    final long now = System.currentTimeMillis();
    final long remindAt = isAllDay ? morning(millis) : millis, before = isAllDay ? 0 : millis - HOUR;

    final IntList ids = new IntList(4), icons = new IntList(4);
    final List<String> titles = new ArrayList<>(4);
    ids.append(CALENDAR);
    icons.append(R.drawable.baseline_date_range_24);
    titles.add(Lang.getString(R.string.XgramEventCalendar));
    final TdApi.Message message = msg.getMessage();
    if (XgramLaterPicker.canRemind(msg)) {
      if (before > now + 60_000L) {
        ids.append(REMIND_BEFORE);
        icons.append(R.drawable.baseline_watch_later_24);
        titles.add(Lang.getString(R.string.XgramFindsRemind, XgramLaterTimes.formatWake(before)));
      }
      if (remindAt > now + 60_000L) {
        ids.append(REMIND);
        icons.append(R.drawable.baseline_notifications_24);
        titles.add(Lang.getString(R.string.XgramFindsRemind, XgramLaterTimes.formatWake(remindAt)));
      }
    }
    ids.append(COPY);
    icons.append(R.drawable.baseline_content_copy_24);
    titles.add(Lang.getString(R.string.Copy));
    String title = isAllDay ? Lang.dateYearFull(millis / 1000L, TimeUnit.SECONDS) : XgramLaterTimes.formatWake(millis);
    if (endMillis != 0) {
      title += " – " + Lang.time(endMillis / 1000L, TimeUnit.SECONDS);
    }
    c.showOptions(title, ids.get(), titles.toArray(new String[0]), null, icons.get(), (view, id) -> {
      if (id == CALENDAR) {
        addToCalendar(c, msg, millis, endMillis, isAllDay);
      } else if (id == REMIND_BEFORE || id == REMIND) {
        XgramLaterPicker.remindAt(c, msg.tdlib(), message, id == REMIND ? remindAt : before);
      } else if (id == COPY) {
        UI.copyText(text, R.string.CopiedText);
      }
      return true;
    });
    return true;
  }

  /** Nine in the morning of that day. */
  private static long morning (long day) {
    final Calendar c = Calendar.getInstance();
    c.setTimeInMillis(day);
    c.set(Calendar.HOUR_OF_DAY, 9);
    return c.getTimeInMillis();
  }

  private static void openParcel (ViewController<?> c, XgramTextFinder.Parcel parcel) {
    final Uri uri = Uri.parse(parcel.url);
    final String host = uri.getHost() != null ? uri.getHost().replaceFirst("^(?:www|t|tools)\\.", "") : parcel.url;
    c.showOptions(parcel.number, new int[] {TRACK, COPY}, new String[] {Lang.getString(R.string.XgramFindsTrack, host), Lang.getString(R.string.Copy)}, null,
      new int[] {R.drawable.baseline_open_in_browser_24, R.drawable.baseline_content_copy_24}, (view, id) -> {
        if (id == TRACK) {
          Intents.xgramOpenInBrowser(c.context(), uri);
        } else if (id == COPY) {
          UI.copyText(parcel.number, R.string.CopiedText);
        }
        return true;
      });
  }

  /** The phone's calendar opens with it filled in; it is saved there, or not. */
  private static void addToCalendar (ViewController<?> c, TGMessage msg, long millis, long endMillis, boolean isAllDay) {
    final TdApi.FormattedText text = tgx.td.Td.textOrCaption(msg.getMessage().content);
    final String note = text != null ? text.text.trim() : "";
    final int line = note.indexOf('\n');
    String title = line != -1 ? note.substring(0, line) : note;
    if (title.codePointCount(0, title.length()) > 80) {
      title = title.substring(0, title.offsetByCodePoints(0, 77)).trim() + "…";
    }
    final Intent intent = new Intent(Intent.ACTION_INSERT)
      .setData(CalendarContract.Events.CONTENT_URI)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      .putExtra(CalendarContract.Events.TITLE, title)
      .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, isAllDay ? millis + 12 * HOUR : millis)
      .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, isAllDay ? millis + 13 * HOUR : endMillis != 0 ? endMillis : millis + HOUR);
    if (isAllDay) { // from noon: calendars read a whole day's time in UTC, where midnight here can be the day before
      intent.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true);
    }
    if (!note.equals(title)) {
      intent.putExtra(CalendarContract.Events.DESCRIPTION, note);
    }
    try {
      c.context().startActivity(intent);
    } catch (Throwable t) {
      Log.w("No calendar for a date", t);
      UI.showToast(R.string.XgramEventNoCalendar, Toast.LENGTH_SHORT);
    }
  }
}
