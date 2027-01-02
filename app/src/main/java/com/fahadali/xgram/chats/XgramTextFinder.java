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

import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * XGram: finds dates and tracking numbers in a message's text, on the phone, with plain rules (nothing of Android in
 * here, so it can be tried out anywhere). It would rather miss one than mark something that is none: a weekday or
 * "tomorrow" counts only with a time next to it, a tracking number only when its check digit is right or the text calls
 * it one.
 */
public final class XgramTextFinder {
  /** Something in the text: {@code [start, end)}. */
  public static class Find {
    public final int start, end;

    Find (int start, int end) {
      this.start = start;
      this.end = end;
    }
  }

  public static final class Date extends Find {
    /** When it begins, and ends (0: not said). A day without a time begins at midnight. */
    public final long millis, endMillis;
    public final boolean isAllDay;

    Date (int start, int end, long millis, long endMillis, boolean isAllDay) {
      super(start, end);
      this.millis = millis;
      this.endMillis = endMillis;
      this.isAllDay = isAllDay;
    }
  }

  public static final class Parcel extends Find {
    public final String number, url;

    Parcel (int start, int end, String number, String url) {
      super(start, end);
      this.number = number;
      this.url = url;
    }
  }

  /** "today", "tomorrow" and "the day after tomorrow" of a language, any of them null. */
  public interface RelativeDays {
    String[] of (Locale locale);
  }

  // Letters, their marks and digits: what a word is made of. Android's \b and Java's differ, so neither is used.
  private static final String WORD = "[\\p{L}\\p{M}\\p{N}]";
  private static final String BEFORE = "(?<!" + WORD + ")(?<!\\d[.,:/-])", AFTER = "(?!" + WORD + ")(?![.,:/-]\\d)";

  /** What makes a number alone, or one with a dot, a time: "at 5", "um 17.30". */
  private static final String AT = "(?:at|@|um|в|о|alle|las|às|kl|kl\\.|klo|ore|jam|pukul|saat|الساعة|ساعت)";
  private static final String BAJE = "(?:baje|bajay|بجے|बजे)";
  /** 17:30, 5:30 pm, 5pm, 17h, 17h30, 17 Uhr, 5 بجے, and "at 5". */
  private static final String TIME =
    "(?:(\\d{1,2})[:.٫](\\d{2})(?:\\s?(a\\.?m\\.?|p\\.?m\\.?)(?!" + WORD + "))?(?:\\s?(?:uhr|h|" + BAJE + ")(?!" + WORD + "))?" +
    "|(\\d{1,2})\\s?(a\\.?m\\.?|p\\.?m\\.?)(?!" + WORD + ")" +
    "|(\\d{1,2})\\s?(?:h(\\d{2})?|uhr|o['’]clock|" + BAJE + ")(?!" + WORD + ")" +
    "|(?<=(?<!" + WORD + ")" + AT + "\\s)(\\d{1,2})(?!\\s?[%€\\$£₹°/]|" + WORD + "))";
  private static final int TIME_GROUPS = 8;
  /** Between a day and its time: nothing, a comma, a dash, or up to two short words ("at", "um", "a las"). A gap is taken whole (++): a message with thousands of spaces took seconds. */
  private static final String LINK = "(?:\\s*+(?:[,،@–—-]\\s*+)?(?:[\\p{L}\\p{M}]{1,9}\\.?\\s++){0,2})";
  private static final Pattern DOT_AT = Pattern.compile("(?<!" + WORD + ")" + AT + "\\s*$");
  private static final Pattern LATE = Pattern.compile("evening|afternoon|night|abend|nachmittag|soir|après-midi|tarde|noche|sera|shaam|sham |raat|вечер|дня|مساء|شام|رات|शाम|रात"),
    EARLY = Pattern.compile("morning|früh|morgens|matin|mattina|por la mañana|manhã|subah|утр|صباح|صبح|सुबह"),
    ENDS_WITH_BAJE = Pattern.compile("\\d\\s?" + BAJE);

  /** "3 May 1980" is not the next 3 May. */
  private static final String NO_YEAR = "(?!,?\\s+(?:de\\s+)?\\d{4}(?!\\d))";

  private static final long DAY_MS = 24 * 60 * 60 * 1000L;

  private final Map<String, Integer> months = new HashMap<>(), weekdays = new HashMap<>(), relative = new HashMap<>();
  private final Pattern dayFirst, timeFirst, dayOnly;
  private final boolean isMonthFirst;
  private final int dayGroups;

  /** {@code locales}: the languages to look for, the reader's own first (its order of day and month counts). */
  public XgramTextFinder (List<Locale> locales, RelativeDays relativeDays, boolean isMonthFirst) {
    this.isMonthFirst = isMonthFirst;
    for (Locale locale : locales) {
      final DateFormatSymbols symbols = DateFormatSymbols.getInstance(locale);
      add(months, symbols.getMonths(), 0, 3);
      add(months, symbols.getShortMonths(), 0, 3);
      add(weekdays, symbols.getWeekdays(), 0, 3);
      final String[] days = relativeDays.of(locale);
      for (int i = 0; days != null && i < days.length; i++) {
        final String day = days[i] != null ? normalize(days[i]).trim() : "";
        if (day.length() > 1 && !hasDigit(day) && !relative.containsKey(day)) {
          relative.put(day, i);
        }
      }
    }
    if (!relative.isEmpty()) {
      relative.put("tonight", 0);
    }
    // Urdu and Hindi, in their own letters and in Latin ones. "Kal" is yesterday too: with a time ahead it is tomorrow
    final String[][] kal = {{"aaj", "آج", "आज"}, {"kal", "کل", "कल"}, {"parso", "parson", "پرسوں", "परसों"}};
    for (int i = 0; i < kal.length; i++) {
      for (String word : kal[i]) {
        relative.put(word, i);
      }
    }
    final String month = anyOf(months), weekday = anyOf(weekdays), near = anyOf(relative);
    // 1 near, 2 weekday; day and month: 3 4 (5 year) or 6 7 (8 year); numbers: 9 10 11 year first, 12 13 14 year last
    final String ordinal = "(?:st|nd|rd|th|er|e|º|ª|\\.)?";
    final String withMonth =
      "(\\d{1,2})" + ordinal + "\\s*(?:of\\s+|de\\s+|d['’])?(" + month + ")\\.?(?:,?\\s+(?:de\\s+)?(20\\d{2})(?!\\d)|" + NO_YEAR + ")" +
      "|(" + month + ")\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?!\\d|[:.]\\d|\\s?[ap]\\.?m)(?:,?\\s+(20\\d{2})(?!\\d)|" + NO_YEAR + ")";
    final String numbers = "(20\\d{2})-(\\d{2})-(\\d{2})|(\\d{1,2})[./-](\\d{1,2})[./-](20\\d{2})";
    final String day = "(?:(" + near + ")|(" + weekday + ")(?!,?\\s+\\d{1,2}" + ordinal + "\\s*(?:" + month + "))|(?:(?:" + weekday + "),?\\s+(?:the\\s+|den\\s+|le\\s+)?)?(?:" + withMonth + ")|" + numbers + ")";
    dayGroups = 14;
    final String range = "(?:\\s*(?:-|–|—|to|bis|until|till)\\s*" + TIME + ")?";
    dayFirst = Pattern.compile(BEFORE + day + "(?!" + WORD + ")" + LINK + TIME + range + AFTER);
    timeFirst = Pattern.compile(BEFORE + TIME + range + LINK + day + AFTER);
    dayOnly = Pattern.compile(BEFORE + "(?:(?:" + weekday + "),?\\s+(?:the\\s+|den\\s+|le\\s+)?)?(?:" + withMonth + "|" + numbers + ")" + AFTER);
  }

  private static void add (Map<String, Integer> to, String[] names, int offset, int minLength) {
    for (int i = 0; i < names.length; i++) {
      String name = names[i] != null ? normalize(names[i]).trim() : "";
      if (name.endsWith(".")) {
        name = name.substring(0, name.length() - 1);
      }
      if (name.length() >= minLength && !hasDigit(name) && !to.containsKey(name)) {
        to.put(name, i + offset);
      }
    }
  }

  /** The longest first: "mayo" before "may". */
  private static String anyOf (Map<String, Integer> words) {
    if (words.isEmpty()) {
      return "(?!)";
    }
    final List<String> sorted = new ArrayList<>(new TreeSet<>(words.keySet()));
    Collections.sort(sorted, (a, b) -> Integer.compare(b.length(), a.length()));
    final StringBuilder b = new StringBuilder("(?:");
    for (int i = 0; i < sorted.size(); i++) {
      b.append(i > 0 ? "|" : "").append(Pattern.quote(sorted.get(i)));
    }
    return b.append(")(?![\\p{L}\\p{M}])").toString();
  }

  private static boolean hasDigit (CharSequence text) {
    for (int i = 0; i < text.length(); i++) {
      if (Character.isDigit(text.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  /** Small letters and 0 to 9 for the digits of every script, each character in its place. */
  private static String normalize (String text) {
    final char[] chars = text.toCharArray();
    for (int i = 0; i < chars.length; i++) {
      final char c = chars[i];
      if (c > 127 && Character.isDigit(c)) {
        chars[i] = (char) ('0' + Character.digit(c, 10));
      } else if (c == '\u00a0' || c == '\u202f' || c == '\u2009') {
        chars[i] = ' ';
      } else {
        chars[i] = Character.toLowerCase(c);
      }
    }
    return new String(chars);
  }

  private static final int MAX_LENGTH = 3000;

  /**
   * @param sentAt when the message was written: what "tomorrow" is counted from
   * @param now    what is over by now is not found
   * @param needTime leaves out days without a time
   */
  public List<Find> find (String original, long sentAt, long now, TimeZone zone, boolean needTime) {
    if (original.length() > MAX_LENGTH || !hasDigit(original)) {
      return Collections.emptyList();
    }
    final String text = normalize(original);
    final List<Find> finds = new ArrayList<>();
    findParcels(text, finds);
    findDates(original, text, dayFirst, 1, 1 + dayGroups, sentAt, now, zone, finds);
    findDates(original, text, timeFirst, 1 + TIME_GROUPS * 2, 1, sentAt, now, zone, finds);
    if (!needTime) {
      findDates(original, text, dayOnly, -1, -1, sentAt, now, zone, finds);
    }
    Collections.sort(finds, (a, b) -> Integer.compare(a.start, b.start));
    return finds;
  }

  private static boolean isFree (List<Find> finds, int start, int end) {
    for (Find find : finds) {
      if (start < find.end && end > find.start) {
        return false;
      }
    }
    return true;
  }

  // Dates

  private void findDates (String original, String text, Pattern pattern, int dayGroup, int timeGroup, long sentAt, long now, TimeZone zone, List<Find> to) {
    final Matcher m = pattern.matcher(text);
    while (m.find()) {
      final Calendar c = Calendar.getInstance(zone);
      c.setTimeInMillis(sentAt);
      final int sentMinutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
      final boolean isAllDay = timeGroup == -1;
      if (isAllDay && m.group(4) != null && Character.isLowerCase(original.charAt(m.start(4)))) {
        continue; // "I may 5 times"
      }
      int from = -1, until = -1;
      if (!isAllDay) {
        from = minutes(m, timeGroup, null);
        if (from == -1 || isPrice(text, m, timeGroup)) {
          continue;
        }
        final boolean isBareHour = m.group(timeGroup + 7) != null || (m.group(timeGroup + 5) != null && ENDS_WITH_BAJE.matcher(m.group()).find());
        if (from < 12 * 60 && half(m, timeGroup) == null && (LATE.matcher(m.group()).find() || (isBareHour && from >= 60 && from < 7 * 60 && !EARLY.matcher(m.group()).find()))) {
          from += 12 * 60; // "tomorrow evening at 8:30", "tonight at 8", "at 5"
        }
        if (hasTime(m, timeGroup + TIME_GROUPS)) {
          until = minutes(m, timeGroup + TIME_GROUPS, null);
          final String half = half(m, timeGroup + TIME_GROUPS);
          if (half != null && half(m, timeGroup) == null) { // 5:00 to 6:30 pm
            final int sameHalf = minutes(m, timeGroup, half);
            from = sameHalf != -1 && sameHalf < until ? sameHalf : from;
          }
        }
      }
      final String near = dayGroup != -1 ? m.group(dayGroup) : null, weekday = dayGroup != -1 ? m.group(dayGroup + 1) : null;
      startOfDay(c);
      if (near != null) {
        final Integer days = relative.get(near);
        if (days == null) {
          continue;
        }
        c.add(Calendar.DAY_OF_MONTH, days);
      } else if (weekday != null) {
        final Integer day = weekdays.get(weekday);
        if (day == null) {
          continue;
        }
        int days = (day - c.get(Calendar.DAY_OF_WEEK) + 7) % 7;
        if (days == 0 && from <= sentMinutes) {
          days = 7;
        }
        c.add(Calendar.DAY_OF_MONTH, days);
      } else if (!setDate(c, m, dayGroup != -1 ? dayGroup + 2 : 1)) {
        continue;
      }
      final long day = c.getTimeInMillis();
      final long millis = isAllDay ? day : at(c, from);
      long endMillis = 0;
      if (until != -1) {
        endMillis = at(c, until);
        if (endMillis <= millis) {
          endMillis += DAY_MS; // past midnight
        }
      }
      final long over = isAllDay ? day + DAY_MS : endMillis != 0 ? endMillis : millis + 60 * 60 * 1000L;
      if (over <= now || millis - now > 3 * 366 * DAY_MS || !isFree(to, m.start(), m.end())) {
        continue;
      }
      to.add(new Date(m.start(), m.end(), millis, endMillis, isAllDay));
    }
  }

  private static void startOfDay (Calendar c) {
    c.set(Calendar.HOUR_OF_DAY, 0);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
  }

  /** That time on the calendar's day, also on a day the clocks change. */
  private static long at (Calendar day, int minutes) {
    final Calendar c = (Calendar) day.clone();
    c.set(Calendar.HOUR_OF_DAY, minutes / 60);
    c.set(Calendar.MINUTE, minutes % 60);
    return c.getTimeInMillis();
  }

  private static boolean hasTime (Matcher m, int group) {
    return m.group(group) != null || m.group(group + 3) != null || m.group(group + 5) != null || m.group(group + 7) != null;
  }

  /** "12.50 tomorrow": a dot makes a time only with "am", "Uhr" or an "at" before it. */
  private static boolean isPrice (String text, Matcher m, int group) {
    if (m.group(group) == null || text.charAt(m.end(group)) == ':' || m.group(group + 2) != null) {
      return false;
    }
    final int end = m.end(group + 1);
    final String after = text.substring(end, Math.min(text.length(), end + 4)).trim();
    return !after.startsWith("uhr") && !after.startsWith("h") && !DOT_AT.matcher(text.substring(Math.max(0, m.start(group) - 8), m.start(group))).find();
  }

  /** "a", "p" or null. */
  private static String half (Matcher m, int group) {
    final String half = m.group(group + 2) != null ? m.group(group + 2) : m.group(group + 4);
    return half != null ? half.substring(0, 1) : null;
  }

  /** Minutes from midnight, -1 when it is no time of day. */
  private static int minutes (Matcher m, int group, String otherHalf) {
    int hour, minute = 0;
    if (m.group(group) != null) {
      hour = Integer.parseInt(m.group(group));
      minute = Integer.parseInt(m.group(group + 1));
    } else if (m.group(group + 3) != null) {
      hour = Integer.parseInt(m.group(group + 3));
    } else if (m.group(group + 5) != null) {
      hour = Integer.parseInt(m.group(group + 5));
      minute = m.group(group + 6) != null ? Integer.parseInt(m.group(group + 6)) : 0;
    } else if (m.group(group + 7) != null) {
      hour = Integer.parseInt(m.group(group + 7));
    } else {
      return -1;
    }
    final String half = half(m, group) != null ? half(m, group) : otherHalf;
    if (half != null) {
      if (hour < 1 || hour > 12) {
        return -1;
      }
      hour = hour % 12 + (half.equals("p") ? 12 : 0);
    }
    return hour < 24 && minute < 60 ? hour * 60 + minute : -1;
  }

  /** The day the numbers and the month say; without a year the next one from the message on. */
  private boolean setDate (Calendar c, Matcher m, int group) {
    int day, month, year = 0;
    if (m.group(group) != null) {
      day = Integer.parseInt(m.group(group));
      month = month(m.group(group + 1));
      year = m.group(group + 2) != null ? Integer.parseInt(m.group(group + 2)) : 0;
    } else if (m.group(group + 3) != null) {
      month = month(m.group(group + 3));
      day = Integer.parseInt(m.group(group + 4));
      year = m.group(group + 5) != null ? Integer.parseInt(m.group(group + 5)) : 0;
    } else if (m.group(group + 6) != null) {
      year = Integer.parseInt(m.group(group + 6));
      month = Integer.parseInt(m.group(group + 7)) - 1;
      day = Integer.parseInt(m.group(group + 8));
    } else {
      final int first = Integer.parseInt(m.group(group + 9)), second = Integer.parseInt(m.group(group + 10));
      year = Integer.parseInt(m.group(group + 11));
      final boolean monthFirst = second > 12 || (isMonthFirst && first <= 12);
      month = (monthFirst ? first : second) - 1;
      day = monthFirst ? second : first;
    }
    if (month < 0 || month > 11 || day < 1 || day > 31) {
      return false;
    }
    final long sentDay = c.getTimeInMillis();
    final int sentYear = c.get(Calendar.YEAR);
    for (int y = year != 0 ? year : sentYear; ; y++) {
      c.clear();
      c.set(y, month, day);
      final boolean isReal = c.get(Calendar.DAY_OF_MONTH) == day && c.get(Calendar.MONTH) == month; // no 31 June
      if (year != 0) {
        return isReal;
      }
      if (isReal && c.getTimeInMillis() >= sentDay) {
        return c.getTimeInMillis() - sentDay < 330 * DAY_MS; // "3 May" in June: the one that has been
      }
      if (y > sentYear) {
        return false;
      }
    }
  }

  private int month (String name) {
    final Integer month = months.get(name);
    return month != null ? month : -1;
  }

  // Tracking numbers

  private static final Pattern UPS = Pattern.compile("(?<!" + WORD + ")1z[0-9a-z]{16}(?!" + WORD + ")");
  /** The post offices of the world: RR123456789CN. */
  private static final Pattern POST = Pattern.compile("(?<!" + WORD + ")([a-z]{2}) ?(\\d{3} ?\\d{3} ?\\d{3}) ?([a-z]{2})(?!" + WORD + ")");
  private static final Pattern USPS = Pattern.compile("(?<![\\d+])(?<!\\d )9[1-5]\\d{2}(?: ?\\d{4}){4}(?: ?\\d{2})?(?! ?\\d)");
  private static final Pattern DHL = Pattern.compile("(?<!" + WORD + ")(?:00340434\\d{12}|jjd\\d{16,20}|jd\\d{18})(?!" + WORD + ")");
  private static final Pattern NAMED = Pattern.compile(
    "(?:tracking(?: ?(?:number|no|nr|id|code))?|track(?: it)? (?:number|no|id|code)|sendungsnummer|трек(?:-номер| номер|-код| код)?|numéro de suivi|número de seguimiento|codice di tracciamento|numero di tracking|ٹریکنگ نمبر|رقم التتبع)" +
    "\\s*+(?:is|ist|:|#|-|\\.|=)*+\\s*+((?=[a-z0-9-]*\\d{5})[a-z0-9][a-z0-9-]{7,33})(?!" + WORD + ")");

  private static void findParcels (String text, List<Find> to) {
    Matcher m = UPS.matcher(text);
    while (m.find()) {
      final String number = m.group().toUpperCase(Locale.ROOT);
      if (isUps(number)) {
        addParcel(to, m.start(), m.end(), number, "https://www.ups.com/track?tracknum=" + number);
      }
    }
    m = POST.matcher(text);
    while (m.find()) {
      final String digits = m.group(2).replace(" ", ""), number = (m.group(1) + digits + m.group(3)).toUpperCase(Locale.ROOT);
      if (isPost(digits) && isCountry(m.group(3))) {
        addParcel(to, m.start(), m.end(), number, anyCarrier(number));
      }
    }
    m = USPS.matcher(text);
    while (m.find()) {
      final String number = m.group().replace(" ", "");
      if (isGs1(number)) {
        addParcel(to, m.start(), m.end(), number, "https://tools.usps.com/go/TrackConfirmAction?tLabels=" + number);
      }
    }
    m = DHL.matcher(text);
    while (m.find()) {
      final String number = m.group().toUpperCase(Locale.ROOT);
      if (!number.startsWith("0") || isGs1(number)) {
        addParcel(to, m.start(), m.end(), number, number.startsWith("0") ? "https://www.dhl.de/de/privatkunden/pakete-empfangen/verfolgen.html?piececode=" + number : anyCarrier(number));
      }
    }
    m = NAMED.matcher(text);
    while (m.find()) {
      final String number = m.group(1).toUpperCase(Locale.ROOT);
      addParcel(to, m.start(1), m.end(1), number, anyCarrier(number));
    }
  }

  private static void addParcel (List<Find> to, int start, int end, String number, String url) {
    if (isFree(to, start, end)) {
      to.add(new Parcel(start, end, number, url));
    }
  }

  private static String anyCarrier (String number) {
    return "https://t.17track.net/en#nums=" + number;
  }

  private static boolean isUps (String number) {
    int sum = 0;
    for (int i = 2; i < 17; i++) {
      final char c = number.charAt(i);
      final int value = c <= '9' ? c - '0' : (c - 'A' + 2) % 10;
      sum += i % 2 == 0 ? value : value * 2;
    }
    final char last = number.charAt(17);
    return last <= '9' && (10 - sum % 10) % 10 == last - '0';
  }

  private static boolean isPost (String digits) {
    final int[] weights = {8, 6, 4, 2, 3, 5, 9, 7};
    int sum = 0;
    for (int i = 0; i < 8; i++) {
      sum += (digits.charAt(i) - '0') * weights[i];
    }
    final int left = 11 - sum % 11;
    return (left == 10 ? 0 : left == 11 ? 5 : left) == digits.charAt(8) - '0';
  }

  private static boolean isCountry (String code) {
    for (String country : Locale.getISOCountries()) {
      if (country.equalsIgnoreCase(code)) {
        return true;
      }
    }
    return false;
  }

  /** The check digit of most long numbers on labels. */
  private static boolean isGs1 (String number) {
    int sum = 0;
    for (int i = number.length() - 2, weight = 3; i >= 0; i--, weight = 4 - weight) {
      sum += (number.charAt(i) - '0') * weight;
    }
    return (10 - sum % 10) % 10 == number.charAt(number.length() - 1) - '0';
  }
}
