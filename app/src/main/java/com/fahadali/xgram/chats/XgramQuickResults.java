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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.tool.TGCountry;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quick results while typing (idea from exteraGram): the message box text is read as a small query and answered
 * on the device, with nothing sent anywhere.
 * <ul>
 *   <li>Sums with "=" before or after them: "=12*7+3", "12*7=", "=(2+3)^2", "=15% of 80", "=sqrt(16)", "=200+10%"</li>
 *   <li>Unit conversions: "5 km in miles", "100 f to c", "3 kg in lb", "1 gb in mb" (length, mass, temperature,
 *   volume, data, speed, time)</li>
 *   <li>Time zones: "time in Tokyo", "time in London"</li>
 *   <li>Currency: "100 usd in eur", "50 sar to pkr", "$20 in euro". The rates come from a table downloaded once a day,
 *   only when such a query is typed ({@link XgramExchangeRates})</li>
 * </ul>
 * <p>
 * The sum parser is a small recursive descent parser over the text: no scripting engine, a length and depth limit,
 * and anything it doesn't understand gives no result.
 */
public final class XgramQuickResults {
  private XgramQuickResults () { }

  public static final int KIND_MATH = 0, KIND_UNIT = 1, KIND_TIME = 2, KIND_CURRENCY = 3, KIND_URDU = 4, KIND_SAID = 5;

  public static final class Result {
    public final int kind;
    /** The trimmed text the result answers (a dismissed result stays hidden while the text is the same). */
    public final @NonNull String query;
    /** What the chip shows. */
    public final @NonNull String display;
    /** What replaces the message box text on a tap. */
    public final @NonNull String insert;

    Result (int kind, @NonNull String query, @NonNull String display, @NonNull String insert) {
      this.kind = kind;
      this.query = query;
      this.display = display;
      this.insert = insert;
    }
  }

  /** Tidy up what you say: from the tidied text to the exact words, and back. */
  public static Result said (@NonNull String text, @NonNull String display, @NonNull String other) {
    return new Result(KIND_SAID, text, display, other);
  }

  private static final int MAX_LENGTH = 120;

  /**
   * The answer to {@code text}, or null when it is not a query this understands. A currency query has no answer until
   * there is a table of rates: {@code onRatesLoaded} is called (UI thread) when one arrives, to ask again.
   */
  @Nullable
  public static Result compute (@Nullable CharSequence text, boolean is24Hour, @Nullable Runnable onRatesLoaded) {
    if (text == null || text.length() == 0 || text.length() > MAX_LENGTH) {
      return null;
    }
    String query = text.toString().trim();
    if (query.isEmpty() || query.indexOf('\n') != -1 || query.indexOf('@') != -1 || query.startsWith("/") || query.indexOf(':') != -1) {
      // Never over a mention, a command or an emoji search: their own suggestions show there
      return null;
    }
    try {
      if (query.charAt(0) == '=' || query.charAt(query.length() - 1) == '=') {
        return math(query);
      }
      Result r = base(query, query, false);
      if (r != null) {
        return r;
      }
      r = time(query, is24Hour);
      if (r != null) {
        return r;
      }
      r = convert(query);
      if (r != null) {
        return r;
      }
      return currency(query, onRatesLoaded);
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  // Sums

  /** A sum with "=" before or after it: "=12*7", "12*7=". */
  @Nullable
  private static Result math (@NonNull String query) {
    final int start = query.charAt(0) == '=' ? 1 : 0;
    final int end = query.length() > start && query.charAt(query.length() - 1) == '=' ? query.length() - 1 : query.length();
    final String expr = query.substring(start, end).trim();
    if (expr.isEmpty()) {
      return null;
    }
    final Result inBase = base(query, expr, true);
    if (inBase != null) {
      return inBase;
    }
    Parser parser = new Parser(expr);
    double value = parser.parse();
    if (Double.isNaN(value) || Double.isInfinite(value) || !parser.hadOperation) {
      return null;
    }
    String formatted = format(value, 10);
    if (formatted == null) {
      return null;
    }
    return new Result(KIND_MATH, query, "= " + formatted, expr + " = " + formatted);
  }

  // Number systems

  private static final Pattern BASE_QUERY = Pattern.compile("(.+?)\\s+(?:in|to|as)\\s+(hex|hexadecimal|bin|binary|oct|octal|dec|decimal)", Pattern.CASE_INSENSITIVE);
  private static final Pattern WHOLE_NUMBER = Pattern.compile("[-−]?(?:0[xX][0-9a-fA-F]+|0[bB][01]+|0[oO][0-7]+|\\d+)");
  /** Up to here a double holds every whole number. */
  private static final double MAX_WHOLE = 9007199254740992.0;

  /** "255 in hex", "0xff in decimal", "0b1010 to hex"; with = also a sum: "=2^8-1 in binary". */
  @Nullable
  private static Result base (@NonNull String query, @NonNull String expr, boolean sums) {
    final Matcher m = BASE_QUERY.matcher(expr);
    if (!m.matches()) {
      return null;
    }
    final String from = m.group(1).trim();
    if (!sums && !WHOLE_NUMBER.matcher(from).matches()) {
      return null;
    }
    final double value = new Parser(from).parse();
    if (value != Math.rint(value) || Math.abs(value) >= MAX_WHOLE) {
      return null;
    }
    final long whole = (long) Math.abs(value);
    final String number;
    switch (Character.toLowerCase(m.group(2).charAt(0))) {
      case 'h': number = "0x" + Long.toHexString(whole).toUpperCase(Locale.ROOT); break;
      case 'b': number = "0b" + Long.toBinaryString(whole); break;
      case 'o': number = "0o" + Long.toOctalString(whole); break;
      default: number = Long.toString(whole); break;
    }
    final String answer = value < 0 ? "-" + number : number;
    if (answer.equals(from)) {
      return null; // "5 in decimal"
    }
    final String sentence = from + " = " + answer;
    return new Result(KIND_MATH, query, sums ? "= " + answer : sentence, sentence);
  }

  private static final class ParseException extends RuntimeException {
    ParseException () {
      super();
    }
  }

  /** expr := term (('+'|'-') term)*; term := unary (('*'|'/'|'mod') unary)*; unary := ('-'|'+') unary | power; power := postfix ('^' unary)?; postfix := primary ('%'|'!'|'²'...)* */
  private static final class Parser {
    private final String s;
    private int pos;
    private int depth;
    boolean hadOperation;
    /** The term just parsed was a bare percentage ("10%"): "200 + 10%" adds 10% of 200. */
    private boolean lastWasPercent;

    Parser (String s) {
      this.s = s.toLowerCase(Locale.ROOT);
    }

    double parse () {
      double v = expr();
      skipSpaces();
      if (pos != s.length()) {
        throw new ParseException();
      }
      return v;
    }

    private void enter () {
      if (++depth > 40) {
        throw new ParseException();
      }
    }

    private void skipSpaces () {
      while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
        pos++;
      }
    }

    private boolean eat (char c) {
      skipSpaces();
      if (pos < s.length() && s.charAt(pos) == c) {
        pos++;
        return true;
      }
      return false;
    }

    private boolean eatWord (String word) {
      skipSpaces();
      if (s.startsWith(word, pos)) {
        int end = pos + word.length();
        if (end == s.length() || !Character.isLetter(s.charAt(end))) {
          pos = end;
          return true;
        }
      }
      return false;
    }

    private double expr () {
      enter();
      lastWasPercent = false;
      double v = term();
      while (true) {
        boolean plus;
        if (eat('+')) {
          plus = true;
        } else if (eat('-') || eat('−')) {
          plus = false;
        } else {
          break;
        }
        hadOperation = true;
        lastWasPercent = false;
        double r = term();
        if (lastWasPercent) {
          r = v * r; // "200 + 10%": r is .10
        }
        v = plus ? v + r : v - r;
        lastWasPercent = false;
      }
      depth--;
      return v;
    }

    private double term () {
      double v = unary();
      while (true) {
        int op;
        if (eat('*') || eat('×') || eat('·') || eat('x')) { // 12x7 too
          op = 0;
        } else if (eat('/') || eat('÷')) {
          op = 1;
        } else if (eatWord("mod")) {
          op = 2;
        } else {
          break;
        }
        hadOperation = true;
        double r = unary();
        lastWasPercent = false;
        switch (op) {
          case 0: v *= r; break;
          case 1: v /= r; break;
          default: v %= r; break;
        }
      }
      return v;
    }

    private double unary () {
      enter();
      double v;
      if (eat('-') || eat('−')) {
        v = -unary();
      } else if (eat('+')) {
        v = unary();
      } else {
        v = power();
      }
      depth--;
      return v;
    }

    private double power () {
      double base = postfix();
      if (eat('^')) {
        hadOperation = true;
        double exponent = unary(); // right associative: 2^3^2 = 2^9
        lastWasPercent = false;
        return Math.pow(base, exponent);
      }
      return base;
    }

    private double postfix () {
      double v = primary();
      lastWasPercent = false;
      while (true) {
        if (eat('%')) {
          hadOperation = true;
          v /= 100.0;
          if (eatWord("of")) {
            v *= unary(); // "15% of 80"
            lastWasPercent = false;
          } else {
            lastWasPercent = true;
          }
        } else if (eat('!')) {
          hadOperation = true;
          v = factorial(v);
          lastWasPercent = false;
        } else if (pos < s.length() && (s.charAt(pos) == '⁻' || superscript(s.charAt(pos)) != -1)) { // 2³, 10⁻²
          hadOperation = true;
          v = Math.pow(v, superscripts());
          lastWasPercent = false;
        } else {
          break;
        }
      }
      return v;
    }

    private static int superscript (char c) {
      return "⁰¹²³⁴⁵⁶⁷⁸⁹".indexOf(c);
    }

    private double superscripts () {
      final boolean negative = s.charAt(pos) == '⁻';
      if (negative) {
        pos++;
      }
      int value = 0, digits = 0;
      while (pos < s.length() && superscript(s.charAt(pos)) != -1) {
        value = value * 10 + superscript(s.charAt(pos));
        pos++;
        if (++digits > 4) {
          throw new ParseException();
        }
      }
      if (digits == 0) {
        throw new ParseException();
      }
      return negative ? -value : value;
    }

    private double primary () {
      skipSpaces();
      if (pos >= s.length()) {
        throw new ParseException();
      }
      char c = s.charAt(pos);
      if (c == '(') {
        pos++;
        double v = expr();
        if (!eat(')')) {
          throw new ParseException();
        }
        return v;
      }
      if (Character.isDigit(c) || c == '.') {
        return number();
      }
      if (c == 'π') {
        pos++;
        return Math.PI;
      }
      if (c == '√') { // √16
        pos++;
        hadOperation = true;
        return Math.sqrt(unary());
      }
      if (Character.isLetter(c)) {
        int start = pos;
        while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)))) {
          pos++;
        }
        String name = s.substring(start, pos);
        switch (name) {
          case "pi": return Math.PI;
          case "e": return Math.E;
        }
        hadOperation = true;
        double arg = unary(); // "sqrt(16)" or "sqrt 16"
        return function(name, arg);
      }
      throw new ParseException();
    }

    /** 0xff, 0b1010, 0o17; -1 when there is none here. */
    private double otherBase () {
      if (pos + 2 >= s.length() || s.charAt(pos) != '0') {
        return -1;
      }
      final char kind = s.charAt(pos + 1);
      final int radix = kind == 'x' ? 16 : kind == 'b' ? 2 : kind == 'o' ? 8 : 0;
      if (radix == 0 || s.charAt(pos + 2) > 'f' || Character.digit(s.charAt(pos + 2), radix) == -1) {
        return -1;
      }
      double value = 0;
      int at = pos + 2;
      while (at < s.length() && Character.digit(s.charAt(at), radix) != -1) {
        value = value * radix + Character.digit(s.charAt(at), radix);
        at++;
      }
      if (value >= MAX_WHOLE || at < s.length() && Character.isLetterOrDigit(s.charAt(at))) {
        throw new ParseException(); // 0b12, or too long to be exact
      }
      pos = at;
      hadOperation = true; // "=0xff" is a question already
      return value;
    }

    private double number () {
      final double other = otherBase();
      if (other != -1) {
        return other;
      }
      StringBuilder digits = new StringBuilder();
      boolean dot = false;
      while (pos < s.length()) {
        char c = s.charAt(pos);
        if (Character.isDigit(c)) {
          digits.append((char) ('0' + Character.digit(c, 10))); // ١٢ is 12
          pos++;
        } else if ((c == ',' || c == '_') && !dot && isThousandsGroup(pos)) {
          pos++; // 1,000,000 or 1_000
        } else if (!dot && (c == '.' || (c == ',' && pos + 1 < s.length() && Character.isDigit(s.charAt(pos + 1))))) {
          dot = true; // 1.5 or 1,5
          digits.append('.');
          pos++;
        } else {
          break;
        }
      }
      String n = digits.toString();
      if (n.isEmpty() || n.equals(".")) {
        throw new ParseException();
      }
      return Double.parseDouble(n);
    }

    /** A separator followed by exactly three digits (then not another digit): a thousands group. */
    private boolean isThousandsGroup (int at) {
      for (int i = 1; i <= 3; i++) {
        if (at + i >= s.length() || !Character.isDigit(s.charAt(at + i))) {
          return false;
        }
      }
      return at + 4 >= s.length() || !Character.isDigit(s.charAt(at + 4));
    }

    private static double function (String name, double x) {
      switch (name) {
        case "sqrt": return Math.sqrt(x);
        case "cbrt": return Math.cbrt(x);
        case "abs": return Math.abs(x);
        case "ln": return Math.log(x);
        case "log": case "lg": return Math.log10(x);
        case "log2": return Math.log(x) / Math.log(2);
        case "exp": return Math.exp(x);
        // Degrees, as a calculator app's default
        case "sin": return clean(Math.sin(Math.toRadians(x)));
        case "cos": return clean(Math.cos(Math.toRadians(x)));
        case "tan": return clean(Math.tan(Math.toRadians(x)));
        case "asin": return Math.toDegrees(Math.asin(x));
        case "acos": return Math.toDegrees(Math.acos(x));
        case "atan": return Math.toDegrees(Math.atan(x));
        case "round": return Math.rint(x);
        case "floor": return Math.floor(x);
        case "ceil": return Math.ceil(x);
      }
      throw new ParseException();
    }

    /** sin(180) is 1.2e-16 in doubles: show 0. */
    private static double clean (double v) {
      return Math.abs(v) < 1e-12 ? 0 : v;
    }

    private static double factorial (double v) {
      if (v < 0 || v > 170 || v != Math.rint(v)) {
        throw new ParseException();
      }
      double r = 1;
      for (int i = 2; i <= (int) v; i++) {
        r *= i;
      }
      return r;
    }
  }

  /** {@code value} with up to {@code significant} digits, without trailing zeros; null for a number too long to show. */
  @Nullable
  static String format (double value, int significant) {
    if (Double.isNaN(value) || Double.isInfinite(value)) {
      return null;
    }
    if (value == 0) {
      return "0";
    }
    double abs = Math.abs(value);
    BigDecimal d = new BigDecimal(value).round(new MathContext(significant)).stripTrailingZeros();
    if (abs >= 1e15 || abs < 1e-6) {
      String sci = d.toString(); // 1.234E+20
      return sci.replace("E+", "e").replace("E", "e");
    }
    String plain = d.toPlainString();
    return plain.equals("-0") ? "0" : plain;
  }

  // Units

  private static final int CAT_LENGTH = 0, CAT_MASS = 1, CAT_TEMP = 2, CAT_VOLUME = 3, CAT_DATA = 4, CAT_SPEED = 5, CAT_TIME = 6;

  private static final class Unit {
    final int category;
    /** The unit in the category's base unit (m, kg, L, byte, m/s, s); for temperatures a marker (see {@link #toKelvin}). */
    final double factor;
    final String symbol;

    Unit (int category, double factor, String symbol) {
      this.category = category;
      this.factor = factor;
      this.symbol = symbol;
    }
  }

  private static final Map<String, Unit> UNITS = new HashMap<>();

  private static void unit (int category, double factor, String symbol, String... names) {
    Unit u = new Unit(category, factor, symbol);
    UNITS.put(symbol.toLowerCase(Locale.ROOT), u);
    for (String name : names) {
      UNITS.put(name, u);
    }
  }

  static {
    // Length (m)
    unit(CAT_LENGTH, 1e-6, "µm", "um", "micrometer", "micrometre", "micron");
    unit(CAT_LENGTH, 1e-3, "mm", "millimeter", "millimetre");
    unit(CAT_LENGTH, 1e-2, "cm", "centimeter", "centimetre");
    unit(CAT_LENGTH, 1, "m", "meter", "metre");
    unit(CAT_LENGTH, 1e3, "km", "kilometer", "kilometre", "kms");
    unit(CAT_LENGTH, 0.0254, "in", "inch", "inches", "\"");
    unit(CAT_LENGTH, 0.3048, "ft", "foot", "feet", "'");
    unit(CAT_LENGTH, 0.9144, "yd", "yard", "yds");
    unit(CAT_LENGTH, 1609.344, "mi", "mile");
    unit(CAT_LENGTH, 1852, "nmi", "nautical mile");
    // Mass (kg)
    unit(CAT_MASS, 1e-6, "mg", "milligram", "milligramme");
    unit(CAT_MASS, 1e-3, "g", "gram", "gramme", "gr", "grams");
    unit(CAT_MASS, 1, "kg", "kilogram", "kilogramme", "kilo", "kgs");
    unit(CAT_MASS, 1000, "t", "tonne", "ton", "metric ton");
    unit(CAT_MASS, 0.45359237, "lb", "lbs", "pound");
    unit(CAT_MASS, 0.028349523125, "oz", "ounce");
    unit(CAT_MASS, 6.35029318, "st", "stone");
    // Temperature (see toKelvin)
    unit(CAT_TEMP, 0, "°C", "c", "celsius", "centigrade", "degc", "deg c", "degree celsius", "degrees celsius");
    unit(CAT_TEMP, 1, "°F", "f", "fahrenheit", "degf", "deg f", "degree fahrenheit", "degrees fahrenheit");
    unit(CAT_TEMP, 2, "K", "kelvin");
    // Volume (L)
    unit(CAT_VOLUME, 1e-3, "ml", "milliliter", "millilitre", "cc");
    unit(CAT_VOLUME, 1e-2, "cl", "centiliter", "centilitre");
    unit(CAT_VOLUME, 0.1, "dl", "deciliter", "decilitre");
    unit(CAT_VOLUME, 1, "L", "l", "liter", "litre", "ltr");
    unit(CAT_VOLUME, 1000, "m³", "m3", "cubic meter", "cubic metre");
    unit(CAT_VOLUME, 0.00492892159375, "tsp", "teaspoon");
    unit(CAT_VOLUME, 0.01478676478125, "tbsp", "tablespoon");
    unit(CAT_VOLUME, 0.0295735295625, "fl oz", "floz", "fluid ounce");
    unit(CAT_VOLUME, 0.2365882365, "cup");
    unit(CAT_VOLUME, 0.473176473, "pt", "pint");
    unit(CAT_VOLUME, 0.946352946, "qt", "quart");
    unit(CAT_VOLUME, 3.785411784, "gal", "gallon");
    // Data (byte): kB, MB, GB… are decimal, KiB, MiB, GiB… binary
    unit(CAT_DATA, 0.125, "bit", "bits");
    unit(CAT_DATA, 1, "B", "b", "byte");
    unit(CAT_DATA, 1e3, "kB", "kilobyte");
    unit(CAT_DATA, 1e6, "MB", "megabyte");
    unit(CAT_DATA, 1e9, "GB", "gigabyte", "gig");
    unit(CAT_DATA, 1e12, "TB", "terabyte");
    unit(CAT_DATA, 1e15, "PB", "petabyte");
    unit(CAT_DATA, 1024, "KiB", "kibibyte");
    unit(CAT_DATA, 1048576, "MiB", "mebibyte");
    unit(CAT_DATA, 1073741824, "GiB", "gibibyte");
    unit(CAT_DATA, 1099511627776d, "TiB", "tebibyte");
    unit(CAT_DATA, 125, "kbit", "kilobit");
    unit(CAT_DATA, 125000, "Mbit", "megabit");
    unit(CAT_DATA, 125000000, "Gbit", "gigabit");
    // Speed (m/s)
    unit(CAT_SPEED, 1, "m/s", "mps", "meters per second", "metres per second");
    unit(CAT_SPEED, 1 / 3.6, "km/h", "kmh", "kph", "kmph", "kilometers per hour", "kilometres per hour");
    unit(CAT_SPEED, 0.44704, "mph", "mi/h", "miles per hour");
    unit(CAT_SPEED, 0.3048, "ft/s", "fps", "feet per second");
    unit(CAT_SPEED, 1852 / 3600.0, "kn", "knot", "kt", "kts");
    // Time (s)
    unit(CAT_TIME, 1e-3, "ms", "millisecond", "msec");
    unit(CAT_TIME, 1, "s", "sec", "second", "secs");
    unit(CAT_TIME, 60, "min", "minute", "mins");
    unit(CAT_TIME, 3600, "h", "hr", "hour", "hrs");
    unit(CAT_TIME, 86400, "d", "day");
    unit(CAT_TIME, 604800, "wk", "week", "wks");
    unit(CAT_TIME, 2629746, "mo", "month");
    unit(CAT_TIME, 31556952, "yr", "year", "y", "yrs");
  }

  /** "5 km in miles", "100 f to c", "-3.5 °C into kelvin". */
  private static final Pattern UNIT_QUERY = Pattern.compile(
    "^(-?(?:\\d+(?:[.,]\\d+)?|[.,]\\d+))\\s*([^\\d\\s][^\\d]*?)\\s+(?:in|to|into|as)\\s+([^\\d][^\\d]*?)\\s*\\??$",
    Pattern.CASE_INSENSITIVE
  );

  @Nullable
  private static Result convert (@NonNull String query) {
    Matcher m = UNIT_QUERY.matcher(query);
    if (!m.matches()) {
      return null;
    }
    String number = m.group(1);
    Unit from = findUnit(m.group(2)), to = findUnit(m.group(3));
    if (number == null || from == null || to == null || from.category != to.category || from == to) {
      return null;
    }
    double amount = Double.parseDouble(number.replace(',', '.'));
    double value;
    if (from.category == CAT_TEMP) {
      value = fromKelvin(toKelvin(amount, from), to);
    } else {
      value = amount * from.factor / to.factor;
    }
    String formatted = format(value, 6);
    if (formatted == null) {
      return null;
    }
    String text = number + " " + from.symbol + " = " + formatted + " " + to.symbol;
    return new Result(KIND_UNIT, query, text, text);
  }

  @Nullable
  private static Unit findUnit (@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    String name = raw.trim().replaceAll("\\s+", " ");
    if (name.isEmpty()) {
      return null;
    }
    // Case is ignored: "mb" and "Mb" are read as megabytes, as people mean (megabits are "Mbit")
    name = name.toLowerCase(Locale.ROOT);
    if (name.endsWith(".")) {
      name = name.substring(0, name.length() - 1);
    }
    if (name.startsWith("° ")) {
      name = "°" + name.substring(2);
    }
    if (name.startsWith("°") && name.length() == 2) {
      name = name.substring(1); // °c, °f
    }
    Unit u = UNITS.get(name);
    if (u == null && name.endsWith("s")) {
      u = UNITS.get(name.substring(0, name.length() - 1)); // miles, kilograms, liters, degrees...
    }
    if (u == null && name.startsWith("degrees ")) {
      u = UNITS.get(name.substring("degrees ".length()));
    }
    if (u == null && name.startsWith("degree ")) {
      u = UNITS.get(name.substring("degree ".length()));
    }
    return u;
  }

  private static double toKelvin (double v, Unit unit) {
    if (unit.factor == 0) {
      return v + 273.15;
    } else if (unit.factor == 1) {
      return (v - 32) * 5 / 9 + 273.15;
    }
    return v;
  }

  private static double fromKelvin (double k, Unit unit) {
    if (unit.factor == 0) {
      return k - 273.15;
    } else if (unit.factor == 1) {
      return (k - 273.15) * 9 / 5 + 32;
    }
    return k;
  }

  // Currency

  /** "100 usd in eur", "1,500 saudi riyals to pkr", "$20 in euro", "Rs. 500 to usd": a sign or a name on one side of the amount. */
  private static final Pattern CURRENCY_QUERY = Pattern.compile(
    "^(?:([^\\d\\s.,+\\-=()]{1,4}|rs\\.)\\s*)?(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:[.,]\\d+)?)\\s*([^\\d\\s][^\\d]*?)?\\s+(?:in|to|into|as)\\s+([^\\d]+?)\\s*\\??$",
    Pattern.CASE_INSENSITIVE
  );

  /** Signs and names (lower case, singular) of currencies; three letter codes are found by themselves. */
  private static final Map<String, String> CURRENCIES = new HashMap<>();

  private static void currencyNames (String code, String... names) {
    for (String name : names) {
      CURRENCIES.put(name, code);
    }
  }

  static {
    currencyNames("USD", "$", "us$", "dollar", "us dollar", "american dollar", "buck");
    currencyNames("EUR", "€", "euro");
    currencyNames("GBP", "£", "pound", "british pound", "pound sterling", "sterling", "quid");
    currencyNames("PKR", "pakistani rupee", "pak rupee");
    currencyNames("INR", "₹", "rs", "₨", "rupee", "indian rupee");
    currencyNames("LKR", "sri lankan rupee");
    currencyNames("NPR", "nepali rupee", "nepalese rupee");
    currencyNames("SAR", "﷼", "riyal", "saudi riyal");
    currencyNames("QAR", "qatari riyal");
    currencyNames("OMR", "omani rial", "omani riyal");
    currencyNames("IRR", "rial", "iranian rial");
    currencyNames("AED", "dirham", "uae dirham", "emirati dirham", "dhs", "dh");
    currencyNames("MAD", "moroccan dirham");
    currencyNames("KWD", "dinar", "kuwaiti dinar");
    currencyNames("BHD", "bahraini dinar");
    currencyNames("JOD", "jordanian dinar");
    currencyNames("IQD", "iraqi dinar");
    currencyNames("EGP", "egyptian pound");
    currencyNames("TRY", "₺", "lira", "turkish lira");
    currencyNames("BDT", "৳", "taka", "bangladeshi taka");
    currencyNames("AFN", "afghani");
    currencyNames("JPY", "¥", "yen", "japanese yen");
    currencyNames("CNY", "yuan", "chinese yuan", "renminbi", "rmb");
    currencyNames("KRW", "₩", "won", "korean won");
    currencyNames("RUB", "₽", "ruble", "rouble", "russian ruble");
    currencyNames("UAH", "₴", "hryvnia");
    currencyNames("KZT", "₸", "tenge");
    currencyNames("CHF", "franc", "swiss franc");
    currencyNames("SEK", "krona", "swedish krona");
    currencyNames("NOK", "krone", "norwegian krone");
    currencyNames("DKK", "danish krone");
    currencyNames("PLN", "zł", "zloty", "złoty");
    currencyNames("CAD", "c$", "ca$", "canadian dollar");
    currencyNames("AUD", "a$", "au$", "australian dollar");
    currencyNames("NZD", "nz$", "new zealand dollar");
    currencyNames("SGD", "s$", "singapore dollar");
    currencyNames("HKD", "hk$", "hong kong dollar");
    currencyNames("BRL", "r$", "real", "brazilian real");
    currencyNames("MXN", "peso", "mexican peso");
    currencyNames("PHP", "₱", "philippine peso");
    currencyNames("THB", "฿", "baht", "thai baht");
    currencyNames("MYR", "rm", "ringgit", "malaysian ringgit");
    currencyNames("IDR", "rp", "rupiah", "indonesian rupiah");
    currencyNames("VND", "₫", "dong", "vietnamese dong");
    currencyNames("ILS", "₪", "shekel");
    currencyNames("NGN", "₦", "naira");
    currencyNames("ZAR", "rand", "south african rand");
  }

  @Nullable
  private static Result currency (@NonNull String query, @Nullable Runnable onRatesLoaded) {
    Matcher m = CURRENCY_QUERY.matcher(query);
    if (!m.matches()) {
      return null;
    }
    String before = m.group(1), number = m.group(2), after = m.group(3);
    if (number == null || (before == null) == (after == null)) {
      return null; // the currency is on one side of the amount
    }
    String from = findCurrency(before != null ? before : after), to = findCurrency(m.group(4));
    if (from == null || to == null || from.equals(to)) {
      return null;
    }
    // "1,500" is a thousands group, "1,5" is one and a half
    boolean hasGroups = number.matches("\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?");
    double amount = Double.parseDouble(hasGroups ? number.replace(",", "") : number.replace(',', '.'));
    String formatted = formatMoney(XgramExchangeRates.convert(amount, from, to, onRatesLoaded));
    if (formatted == null) {
      return null;
    }
    String text = number + " " + from + " = " + formatted + " " + to;
    return new Result(KIND_CURRENCY, query, text, text);
  }

  /** The code of the currency {@code raw} names: a code ("usd"), a sign ("$") or a name ("dollars"). */
  @Nullable
  private static String findCurrency (@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    String name = raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    if (name.endsWith(".")) {
      name = name.substring(0, name.length() - 1);
    }
    String code = CURRENCIES.get(name);
    if (code == null && name.endsWith("s")) {
      code = CURRENCIES.get(name.substring(0, name.length() - 1)); // dollars, riyals
    }
    if (code != null) {
      return name.startsWith("rupee") || name.equals("rs") || name.equals("₨") ? localRupee(code) : code;
    }
    if (name.length() != 3) {
      return null;
    }
    try {
      return Currency.getInstance(name.toUpperCase(Locale.ROOT)).getCurrencyCode();
    } catch (IllegalArgumentException ignored) {
      return null; // not a currency
    }
  }

  /** "Rupees" alone: those of the phone's country when it has rupees, else India's. */
  @NonNull
  private static String localRupee (@NonNull String defaultCode) {
    String country = TGCountry.instance().getCurrentCode();
    if (country != null) {
      switch (country) {
        case "PK": return "PKR";
        case "LK": return "LKR";
        case "NP": return "NPR";
        case "MU": return "MUR";
        case "SC": return "SCR";
      }
    }
    return defaultCode;
  }

  /** "27,670.03"; four digits for less than one ("0.003614"); null for no number or one too long to show. */
  @Nullable
  private static String formatMoney (double value) {
    if (Double.isNaN(value) || Double.isInfinite(value) || Math.abs(value) >= 1e15) {
      return null;
    }
    if (Math.abs(value) < 1) {
      return format(value, 4);
    }
    String text = String.format(Locale.US, "%,.2f", value);
    return text.endsWith(".00") ? text.substring(0, text.length() - 3) : text;
  }

  // Time zones

  private static final Pattern TIME_QUERY = Pattern.compile(
    "^(?:what(?:'s|’s| is)? the )?(?:current )?time (?:now )?(?:in|at) (.+?)\\s*\\??$",
    Pattern.CASE_INSENSITIVE
  );

  private static final Map<String, String> CITIES = new HashMap<>();

  private static void city (String zone, String... names) {
    for (String name : names) {
      CITIES.put(name, zone);
    }
  }

  static {
    city("Asia/Tokyo", "tokyo", "japan", "osaka", "kyoto");
    city("Europe/London", "london", "uk", "england", "united kingdom", "britain", "manchester", "edinburgh");
    city("America/New_York", "new york", "nyc", "new york city", "boston", "washington", "washington dc", "miami", "atlanta", "toronto", "philadelphia", "detroit");
    city("America/Chicago", "chicago", "dallas", "houston", "austin", "mexico city", "minneapolis");
    city("America/Denver", "denver", "salt lake city");
    city("America/Phoenix", "phoenix");
    city("America/Los_Angeles", "los angeles", "la", "san francisco", "sf", "seattle", "las vegas", "vancouver", "san diego", "silicon valley", "california");
    city("America/Anchorage", "anchorage", "alaska");
    city("Pacific/Honolulu", "honolulu", "hawaii");
    city("America/Sao_Paulo", "sao paulo", "são paulo", "rio", "rio de janeiro", "brazil");
    city("America/Argentina/Buenos_Aires", "buenos aires", "argentina");
    city("America/Bogota", "bogota", "bogotá", "colombia");
    city("America/Lima", "lima", "peru");
    city("America/Santiago", "santiago", "chile");
    city("Europe/Paris", "paris", "france");
    city("Europe/Berlin", "berlin", "germany", "munich", "frankfurt", "hamburg");
    city("Europe/Madrid", "madrid", "spain", "barcelona");
    city("Europe/Rome", "rome", "italy", "milan");
    city("Europe/Amsterdam", "amsterdam", "netherlands");
    city("Europe/Brussels", "brussels", "belgium");
    city("Europe/Zurich", "zurich", "geneva", "switzerland");
    city("Europe/Vienna", "vienna", "austria");
    city("Europe/Stockholm", "stockholm", "sweden");
    city("Europe/Oslo", "oslo", "norway");
    city("Europe/Copenhagen", "copenhagen", "denmark");
    city("Europe/Helsinki", "helsinki", "finland");
    city("Europe/Warsaw", "warsaw", "poland");
    city("Europe/Prague", "prague", "czechia");
    city("Europe/Athens", "athens", "greece");
    city("Europe/Istanbul", "istanbul", "turkey", "ankara");
    city("Europe/Kyiv", "kyiv", "kiev", "ukraine");
    city("Europe/Moscow", "moscow", "saint petersburg", "st petersburg");
    city("Europe/Minsk", "minsk", "belarus");
    city("Europe/Lisbon", "lisbon", "portugal");
    city("Europe/Dublin", "dublin", "ireland");
    city("Asia/Dubai", "dubai", "abu dhabi", "uae");
    city("Asia/Riyadh", "riyadh", "saudi arabia", "jeddah", "mecca", "makkah", "medina");
    city("Asia/Qatar", "doha", "qatar");
    city("Asia/Tehran", "tehran", "iran");
    city("Asia/Baghdad", "baghdad", "iraq");
    city("Asia/Jerusalem", "jerusalem", "tel aviv", "israel");
    city("Africa/Cairo", "cairo", "egypt");
    city("Asia/Karachi", "karachi", "lahore", "islamabad", "pakistan", "rawalpindi", "faisalabad", "peshawar");
    city("Asia/Kolkata", "delhi", "new delhi", "mumbai", "bangalore", "bengaluru", "kolkata", "chennai", "hyderabad", "india");
    city("Asia/Kathmandu", "kathmandu", "nepal");
    city("Asia/Dhaka", "dhaka", "bangladesh");
    city("Asia/Kabul", "kabul", "afghanistan");
    city("Asia/Tashkent", "tashkent", "uzbekistan");
    city("Asia/Almaty", "almaty", "kazakhstan");
    city("Asia/Bangkok", "bangkok", "thailand");
    city("Asia/Ho_Chi_Minh", "ho chi minh", "saigon", "hanoi", "vietnam");
    city("Asia/Jakarta", "jakarta", "indonesia");
    city("Asia/Singapore", "singapore");
    city("Asia/Kuala_Lumpur", "kuala lumpur", "malaysia");
    city("Asia/Manila", "manila", "philippines");
    city("Asia/Shanghai", "beijing", "shanghai", "china", "shenzhen", "guangzhou");
    city("Asia/Hong_Kong", "hong kong");
    city("Asia/Taipei", "taipei", "taiwan");
    city("Asia/Seoul", "seoul", "korea", "south korea");
    city("Australia/Sydney", "sydney", "canberra", "australia");
    city("Australia/Melbourne", "melbourne");
    city("Australia/Brisbane", "brisbane");
    city("Australia/Perth", "perth");
    city("Australia/Adelaide", "adelaide");
    city("Pacific/Auckland", "auckland", "wellington", "new zealand");
    city("Africa/Lagos", "lagos", "nigeria");
    city("Africa/Nairobi", "nairobi", "kenya");
    city("Africa/Johannesburg", "johannesburg", "cape town", "south africa");
    city("Africa/Casablanca", "casablanca", "morocco");
    city("UTC", "utc", "gmt", "zulu");
  }

  @Nullable
  private static Result time (@NonNull String query, boolean is24Hour) {
    Matcher m = TIME_QUERY.matcher(query);
    if (!m.matches()) {
      return null;
    }
    String place = m.group(1);
    if (place == null) {
      return null;
    }
    place = place.trim().replaceAll("\\s+", " ");
    ZoneId zone = findZone(place);
    if (zone == null) {
      return null;
    }
    ZonedDateTime now = ZonedDateTime.now(zone);
    DateTimeFormatter formatter = DateTimeFormatter.ofPattern(is24Hour ? "HH:mm" : "h:mm a", Locale.getDefault());
    DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE", Locale.getDefault());
    String name = titleCase(place);
    String text = name + ": " + now.format(formatter) + ", " + now.format(day) + " (" + offsetName(zone.getRules().getOffset(Instant.now())) + ")";
    return new Result(KIND_TIME, query, text, text);
  }

  @Nullable
  private static ZoneId findZone (@NonNull String place) {
    String key = place.toLowerCase(Locale.ROOT);
    String id = CITIES.get(key);
    if (id != null) {
      return ZoneId.of(id);
    }
    // Any other city of the time zone database: "Europe/Lisbon" is found by "lisbon", "America/Port_of_Spain" by "port of spain"
    String wanted = key.replace(' ', '_');
    for (String available : ZoneId.getAvailableZoneIds()) {
      int slash = available.lastIndexOf('/');
      if (slash == -1) {
        continue;
      }
      if (available.substring(slash + 1).toLowerCase(Locale.ROOT).equals(wanted)) {
        return ZoneId.of(available);
      }
    }
    // Abbreviations: EST, PST, JST...
    if (place.length() >= 3 && place.length() <= 4 && place.equals(place.toUpperCase(Locale.ROOT))) {
      String shortId = ZoneId.SHORT_IDS.get(place);
      if (shortId != null) {
        return ZoneId.of(shortId);
      }
    }
    return null;
  }

  @NonNull
  private static String offsetName (@NonNull ZoneOffset offset) {
    int total = offset.getTotalSeconds();
    if (total == 0) {
      return "UTC";
    }
    int abs = Math.abs(total);
    int hours = abs / 3600, minutes = (abs % 3600) / 60;
    return "UTC" + (total < 0 ? "−" : "+") + hours + (minutes != 0 ? String.format(Locale.ROOT, ":%02d", minutes) : "");
  }

  @NonNull
  private static String titleCase (@NonNull String s) {
    if (s.length() <= 3 && s.equals(s.toUpperCase(Locale.ROOT))) {
      return s; // UTC, NYC
    }
    StringBuilder b = new StringBuilder(s.length());
    boolean start = true;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      b.append(start ? Character.toUpperCase(c) : c);
      start = c == ' ' || c == '-';
    }
    return b.toString();
  }
}
