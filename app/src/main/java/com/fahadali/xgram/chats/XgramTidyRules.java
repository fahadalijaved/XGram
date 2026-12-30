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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * "Tidy up what you say" by XGram itself, on the phone and without a model: ums go, words said twice by accident, and what
 * somebody corrected ("at five, no wait, at six"); "new line" and "scratch that" are done; sentences begin with a capital
 * letter. For the languages of {@link XgramTidyLanguage}; others only lose sounds like "ähm". It leaves alone whatever it
 * isn't sure of: a word too many is better than one that is missing. No Android classes here, so it can be tried on a computer.
 */
public final class XgramTidyRules {
  private XgramTidyRules () { }

  private static final class Token {
    /** What is before the word (a quote, a bracket), the word, and what is after it. */
    String before, word, after;
    final String small;

    Token (String text) {
      int from = 0, to = text.length();
      while (from < to && !isWord(text.charAt(from))) {
        from++;
      }
      while (to > from && !isWord(text.charAt(to - 1))) {
        to--;
      }
      before = text.substring(0, from);
      word = text.substring(from, to);
      after = text.substring(to);
      small = word.replace('İ', 'i').toLowerCase(Locale.ROOT).replace('’', '\'');
    }

    private static boolean isWord (char c) {
      return Character.isLetterOrDigit(c) || Character.getType(c) == Character.NON_SPACING_MARK || Character.getType(c) == Character.COMBINING_SPACING_MARK || Character.isSurrogate(c);
    }

    boolean endsSentence () {
      return has(".?!…۔؟।");
    }

    boolean hasMark () {
      return has(".?!…۔؟।,،;؛:–-");
    }

    private boolean has (String marks) {
      for (int i = 0; i < after.length(); i++) {
        if (marks.indexOf(after.charAt(i)) != -1) {
          return true;
        }
      }
      return false;
    }
  }

  private static final Pattern MARKS = Pattern.compile("[.,!?;:…،؛؟۔–-]+");

  private static Set<String> set (String words) {
    return new HashSet<>(Arrays.asList(words.split(" ")));
  }

  private static final Set<String> UMS = set("um umm ummm uh uhh uhhh uhm uhmm er erm hm hmm ähm äh öhm euh ehm эм ээ эээ ээм اُم امم");

  /** Words of other languages too: "um fünf", "um carro", "er kommt". */
  private static final Set<String> UNCLEAR_UMS = set("um er");
  /** Letters and units too ("size M", "5 мм", "800 hm"), so only where a part of a sentence begins. */
  private static final Set<String> LETTERS = set("эм hm мм");
  /** Words too ("nations", "ambitions"), so only with a mark after them. */
  private static final Set<String> WORDS = set("امم همم э");

  /** English, Urdu or both: there are lists of the usual words of these. */
  static boolean isOurs (String text) {
    final List<Token> words = new ArrayList<>();
    for (String word : text.trim().split("\\s+")) {
      words.add(new Token(word));
    }
    final XgramTidyLanguage language = languageOf(words, XgramTidyLanguage.ALL, false);
    return language != null && language.isOurs();
  }

  private static XgramTidyLanguage languageOf (List<Token> words, List<XgramTidyLanguage> among, boolean isOneOf) {
    final List<String> small = new ArrayList<>(words.size());
    for (Token word : words) {
      small.add(word.small);
    }
    return XgramTidyLanguage.of(small, among, isOneOf);
  }

  /** "at five... no, at six" is a pause, no end. */
  private static boolean isOver (Token word) {
    return word.endsSentence() && !word.after.contains("..") && !word.after.contains("…");
  }

  /** "3000? No, no, no, 2800": three of them say it. How many there are from [at] on, or 0. */
  private static int manyNos (XgramTidyLanguage in, List<Token> words, int at) {
    int count = 0;
    while (at + count < words.size() && in.no.contains(words.get(at + count).small) && words.get(at + count).small.equals(words.get(at).small)) {
      count++;
      if (words.get(at + count - 1).endsSentence()) {
        break;
      }
    }
    return count >= 3 && at + count < words.size() ? count : 0;
  }

  /** There are rules for each of [languages], so it can only be one of [among]. */
  private static boolean isOneOf (List<String> languages, List<XgramTidyLanguage> among) {
    boolean isOneOf = !languages.isEmpty();
    for (String language : languages) {
      boolean has = false;
      for (XgramTidyLanguage one : among) {
        has |= one.has(language);
      }
      isOneOf &= has;
    }
    return isOneOf;
  }

  /** No space after the first ones, nor before the others: "(like this", "and so on, ...". */
  private static final String OPENS = "([{“‘«„¿¡", CLOSES = ",.;:!?)]}”»…%،؛؟۔।、。！？，", ENDS = ".?!…؟۔।。！？";
  /** No names, so without a capital inside an English sentence; next to the lists of {@link XgramTidyLanguage}. */
  private static final Set<String> INSIDE = set("it its this that these those is isn't are aren't was wasn't were for with from in on at by as can could would should do don't does did have has please maybe let let's which who where why about not today tomorrow yesterday tonight");

  /**
   * What was said, the way it goes on from what stands [before] it in the message box and into what stands [after] it: with the
   * spaces around it, and in the middle of a sentence without a capital letter and a full stop of its own.
   * @param languages as in {@link #tidy}
   */
  static String fit (String said, String before, String after, List<String> languages) {
    int lines = 0;
    while (lines < said.length() && said.charAt(lines) == '\n') {
      lines++;
    }
    if (lines > 0 && !before.trim().isEmpty()) { // "new line, ..."
      final String newLines = said.substring(0, lines);
      return newLines + fit(said.substring(lines), before + newLines, after, languages);
    }
    String text = said.trim();
    if (text.isEmpty()) {
      return text;
    }
    int end = before.length(), start = 0;
    while (end > 0 && before.charAt(end - 1) == ' ') {
      end--;
    }
    while (start < after.length() && after.charAt(start) == ' ') {
      start++;
    }
    final boolean isInside = end > 0 && (isInWord(before.codePointBefore(end)) || ",;(،؛，".indexOf(before.charAt(end - 1)) != -1);
    if (isInside) {
      text = goingOn(text, languages);
    }
    if (start < after.length()) {
      final int next = after.codePointAt(start);
      if (ENDS.indexOf(next) != -1) {
        text = withoutEnd(text, next);
      } else if (CLOSES.indexOf(next) != -1 || Character.isLowerCase(next) || (isInside && Character.isLetter(next) && !Character.isUpperCase(next) && !Character.isTitleCase(next)) ||
          (isInside && next == 'I' && (start + 1 == after.length() || !isInWord(after.codePointAt(start + 1))))) { // "I think [maybe] I'll come". Many languages have no capitals
        text = withoutStop(text);
      }
    }
    boolean isQuoted = false; // a quote begins before it
    for (int i = 0; i < before.length(); i++) {
      isQuoted ^= before.charAt(i) == '"';
    }
    final StringBuilder out = new StringBuilder(text.length() + 2);
    if (!before.isEmpty()) {
      final char last = before.charAt(before.length() - 1);
      if ((last == '¿' || last == '¡') && text.charAt(0) == last && text.length() > 1) {
        text = text.substring(1);
      }
      final boolean opens = OPENS.indexOf(last) != -1 || (last == '"' && isQuoted) ||
        ((last == '@' || last == '#') && (before.length() == 1 || Character.isWhitespace(before.charAt(before.length() - 2)))); // not "C#"
      if (!opens && !Character.isWhitespace(last) && CLOSES.indexOf(text.charAt(0)) == -1 && !(isWithoutSpaces(before.codePointBefore(before.length())) && isWithoutSpaces(text.codePointAt(0)))) {
        out.append(' ');
      }
    }
    out.append(text);
    if (!after.isEmpty()) {
      final char next = after.charAt(0);
      if (!Character.isWhitespace(next) && CLOSES.indexOf(next) == -1 && !(next == '"' && isQuoted) && !(isWithoutSpaces(text.codePointBefore(text.length())) && isWithoutSpaces(after.codePointAt(0)))) {
        out.append(' ');
      }
    }
    return out.toString();
  }

  /**
   * [text], all that was said so far, without what [kept] has of it: as many words, for its last ones may have been heard better
   * since. Where words have no spaces between them, as many signs.
   */
  public static String wordsAfter (String text, String kept) {
    text = text.trim();
    return text.substring(skip(text, count(kept.trim())));
  }

  private static int count (String text) {
    int count = 0;
    for (int at = 0; at < text.length(); at = nextUnit(text, at)) {
      count++;
    }
    return count;
  }

  private static int skip (String text, int count) {
    int at = 0;
    for (; count > 0 && at < text.length(); count--) {
      at = nextUnit(text, at);
    }
    return at;
  }

  /** Where the unit after the one at [at] begins: a word with its marks, or one sign of those written without spaces. */
  private static int nextUnit (String text, int at) {
    int code = text.codePointAt(at);
    final boolean isSign = isWithoutSpaces(code);
    at += Character.charCount(code);
    while (at < text.length()) {
      code = text.codePointAt(at);
      if (Character.isWhitespace(code)) {
        break;
      }
      if (isInWord(code) && (isSign || isWithoutSpaces(code))) {
        return at;
      }
      at += Character.charCount(code);
    }
    while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
      at++;
    }
    return at;
  }

  /**
   * Where the words end in [now], after somebody typed into [shown], in which [after] characters stood behind them. What was
   * typed right there, with the [cursor] behind it, belongs to them.
   */
  static int wordsEnd (String now, String shown, int after, int cursor) {
    final int was = shown.length() - after;
    final boolean isSameBefore = now.startsWith(shown.substring(0, was)), isSameAfter = now.endsWith(shown.substring(was));
    if (isSameBefore && isSameAfter) {
      final int more = now.length() - shown.length();
      return more <= 0 || cursor > was + more ? was : was + more;
    }
    return isSameBefore ? was : isSameAfter ? now.length() - after : now.length();
  }

  /** "Because it's late." after "I'll go home". Only words that are no names lose their capital. */
  private static String goingOn (String text, List<String> languages) {
    final List<Token> words = new ArrayList<>();
    for (String word : text.split("\\s+")) {
      words.add(new Token(word));
    }
    final Token first = words.get(0);
    if (!first.before.isEmpty() || first.word.isEmpty() || !Character.isUpperCase(first.word.charAt(0)) || !first.word.substring(1).equals(first.word.substring(1).toLowerCase(Locale.ROOT))) {
      return text; // "UN", "iPhone"
    }
    final List<XgramTidyLanguage> among = XgramTidyLanguage.among(languages);
    XgramTidyLanguage in = isOneOf(languages, among) && among.size() == 1 ? among.get(0) : languageOf(words, among, isOneOf(languages, among));
    if (in == null && among.contains(XgramTidyLanguage.OURS) && INSIDE.contains(first.small)) {
      in = XgramTidyLanguage.OURS; // "Maybe." is too short to tell, and no name in any language
    }
    if (in == null || (in.isOurs() && (first.small.equals("i") || first.small.startsWith("i'")))) {
      return text;
    }
    final boolean isNoName = in.small.contains(first.small) || in.early.contains(first.small) || in.goOn.contains(first.small) || in.noNames.contains(first.small) || (in.isOurs() && INSIDE.contains(first.small));
    return isNoName ? first.small.substring(0, 1) + text.substring(1) : text;
  }

  /** The sentence isn't over there. "At 5 p.m." and "Wait..." keep what they end with. */
  private static String withoutStop (String text) {
    final int last = text.length() - 1;
    return last < 1 || ".۔।。".indexOf(text.charAt(last)) == -1 || hasDots(text) ? text : text.substring(0, last);
  }

  /** What follows ends the sentence with [mark]: one is enough. "At 5 p.m.?" is right. */
  private static String withoutEnd (String text, int mark) {
    final int last = text.length() - 1;
    return last < 1 || ENDS.indexOf(text.charAt(last)) == -1 || (mark != '.' && hasDots(text)) ? text : text.substring(0, last);
  }

  /** The last word has a dot before the one at its end too. */
  private static boolean hasDots (String text) {
    for (int i = text.length() - 2; i >= 0 && !Character.isWhitespace(text.charAt(i)); i--) {
      if (text.charAt(i) == '.') {
        return true;
      }
    }
    return false;
  }

  /** A letter, a digit, or a sign on one; no emoji. */
  static boolean isInWord (int codePoint) {
    if (codePoint >= 0xfe00 && codePoint <= 0xfe0f) {
      return false; // they make an emoji of a sign, as in the red heart
    }
    final int type = Character.getType(codePoint);
    return Character.isLetterOrDigit(codePoint) || type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK;
  }

  /** Chinese, Japanese, Thai, Lao, Khmer and Burmese have none between their words. */
  static boolean isWithoutSpaces (int codePoint) {
    final Character.UnicodeBlock block = Character.UnicodeBlock.of(codePoint);
    if (block == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION || block == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS) {
      return true;
    }
    switch (Character.UnicodeScript.of(codePoint)) {
      case HAN: case HIRAGANA: case KATAKANA: case THAI: case LAO: case KHMER: case MYANMAR:
        return true;
      default:
        return false;
    }
  }

  /** The ones it knows more of than their ums, as codes. */
  public static List<String> languages () {
    final List<String> languages = new ArrayList<>(Arrays.asList("en", "ur"));
    for (XgramTidyLanguage one : XgramTidyLanguage.ALL) {
      if (!one.isOurs()) {
        languages.add(one.code);
      }
    }
    return languages;
  }

  /**
   * @param languages the only ones it can be in, as codes ("en", "ur", "de"); none when that isn't known. Which one of them it
   * is, or of all there are rules for, is told line by line from the words
   */
  public static String tidy (String said, List<String> languages) {
    return tidy(said, languages, false, false);
  }

  /**
   * The same for words that go into a text: "new line" at their beginning gives one when there [isText] before them, and nothing
   * is left of "Let's meet at five. Scratch that."
   */
  static String tidyPart (String said, List<String> languages, boolean isText) {
    return tidy(said, languages, true, isText);
  }

  private static String tidy (String said, List<String> languages, boolean isPart, boolean isAfterText) {
    final List<XgramTidyLanguage> among = XgramTidyLanguage.among(languages);
    final boolean isOneOf = isOneOf(languages, among);
    final List<Token> words = new ArrayList<>();
    final StringBuilder out = new StringBuilder(said.length());
    final String[] lines = said.trim().split("\\n", -1);
    XgramTidyLanguage before = null;
    boolean isScratched = false;
    for (int i = 0; i < lines.length; i++) {
      words.clear();
      for (String part : lines[i].trim().split("\\s+")) {
        if (!words.isEmpty() && MARKS.matcher(part).matches()) {
          words.get(words.size() - 1).after += " " + part; // "Tu viens lundi ?"
        } else if (!part.isEmpty()) {
          words.add(new Token(part));
        }
      }
      XgramTidyLanguage in = isOneOf && among.size() == 1 ? among.get(0) : languageOf(words, among, isOneOf);
      if (in == null && words.size() <= 4) {
        in = before; // too short to tell
      }
      before = in;
      ums(in, words, among, isOneOf);
      if (in != null) {
        repeats(in, words);
        corrected(in, words);
        repeats(in, words);
        isScratched |= commands(in, words, isAfterText && i == 0);
        sentences(in, words);
      }
      out.append(i > 0 ? "\n" : "").append(write(words));
    }
    int newLines = 0;
    while (isAfterText && newLines < out.length() && out.charAt(newLines) == '\n') {
      newLines++;
    }
    final String text = out.toString().trim();
    for (int i = 0; i < text.length(); i++) {
      if (Character.isLetterOrDigit(text.charAt(i))) {
        return out.substring(0, newLines) + text;
      }
    }
    return newLines > 0 && text.isEmpty() ? out.substring(0, newLines) : isPart && isScratched && text.isEmpty() ? "" : said; // there was nothing else in it
  }

  /** "¿Eh, vienes?" is "¿Vienes?": what opens there goes with the next word. */
  private static void keepOpening (List<Token> words, int from, int to) {
    if (to < words.size() && words.get(to).before.isEmpty() && !words.get(from).before.isEmpty() && !words.get(from).word.isEmpty()) {
      words.get(to).before = words.get(from).before;
    }
  }

  /** Takes [from, to) out. What ended there may end the word before it: "it's um." is "it's." */
  private static void remove (XgramTidyLanguage in, List<Token> words, int from, int to) {
    final Token last = words.get(to - 1);
    keepOpening(words, from, to);
    if (Character.isUpperCase(first(words.get(from).word)) && to < words.size() && (from == 0 || words.get(from - 1).endsSentence())) {
      words.get(to).word = capital(in, words.get(to).word);
    }
    if (from > 0 && last.endsSentence() && !words.get(from - 1).endsSentence()) {
      words.get(from - 1).after = last.after;
    }
    words.subList(from, to).clear();
  }

  /**
   * "um" and "er" said as such, in a line that seems to be English: "um so I think", but "Um acht kommt The Voice",
   * "Tem um filme na Netflix, The Crown".
   */
  private static boolean isUm (List<Token> words, int at, List<XgramTidyLanguage> among, boolean isKnown) {
    if (isKnown && among.size() == 1) {
      return true;
    }
    int ours = 0;
    for (Token word : words) {
      if (XgramTidyLanguage.OURS.isHint(word.small)) {
        ours++;
        if (XgramTidyLanguage.OURS.isSign(word.small)) {
          continue;
        }
      }
      for (XgramTidyLanguage one : among) {
        if ((one.code.equals("de") || one.code.equals("pt")) && !UNCLEAR_UMS.contains(word.small) && (one.isSign(word.small) || ((isKnown || one.isNumber(word.small)) && one.isHint(word.small) && !XgramTidyLanguage.OURS.isHint(word.small)))) {
          return false;
        }
      }
    }
    if (words.get(at).small.equals("er")) { // "Er, the boss, war sauer"
      return words.get(at).after.startsWith(",") && (at == 0 || words.get(at - 1).hasMark()) && ours * 2 >= words.size() - 1;
    }
    return words.get(at).after.startsWith(",") && (at == 0 || words.get(at - 1).hasMark()) || ours * 4 >= words.size() - 1;
  }

  private static void ums (XgramTidyLanguage in, List<Token> words, List<XgramTidyLanguage> among, boolean isKnown) {
    for (int i = words.size() - 1; i >= 0; i--) {
      final Token word = words.get(i);
      final boolean isOwn = word.hasMark();
      if (!(in != null && in.isOurs()) && (WORDS.contains(word.small) && !isOwn || LETTERS.contains(word.small) && i > 0 && !words.get(i - 1).hasMark())) {
        continue;
      }
      if (UNCLEAR_UMS.contains(word.small) && !(in != null && in.isOurs() && isUm(words, i, among, isKnown))) {
        continue;
      }
      if (word.word.length() > 1 && word.word.equals(word.word.toUpperCase(Locale.ROOT)) && !word.word.equals(word.small)) {
        continue; // "UM" and "ER" are names
      }
      if (in != null && in.isOurs() || !UNCLEAR_UMS.contains(word.small) && UMS.contains(word.small)) {
        // (Umm Al Quwain is a place)
        if (UMS.contains(word.small) && !(word.small.equals("umm") && i < words.size() - 1 && (words.get(i + 1).small.equals("al") || words.get(i + 1).small.startsWith("al-") || words.get(i + 1).small.startsWith("ul")))) {
          remove(in, words, i, i + 1);
        }
      } else if (in != null && in.ums.contains(word.small) && !word.after.matches(".*[?!؟].*")) { // "Bonito, eh?"
        remove(in, words, i, i + 1);
      }
    }
  }

  private static boolean isSame (List<Token> words, int a, int b, int count) {
    for (int i = 0; i < count; i++) {
      if (words.get(a + i).small.isEmpty() || !words.get(a + i).small.equals(words.get(b + i).small)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isNotSoon (XgramTidyLanguage in, List<Token> words, int from) {
    for (int i = from; i < Math.min(from + 3, words.size()); i++) {
      if (in.isNot(words.get(i).small)) {
        return true;
      }
    }
    return false;
  }

  /** "I want, I want to" is "I want to"; the second one stays, it is the one that goes on. */
  private static void repeats (XgramTidyLanguage in, List<Token> words) {
    for (int count = 4; count >= 1; count--) {
      for (int i = 0; i + 2 * count <= words.size(); ) {
        boolean isSmall = false, isInOneGo = true;
        for (int at = i; at < i + count; at++) {
          isSmall |= in.small.contains(words.get(at).small);
          isInOneGo &= !words.get(at).endsSentence() || in.goOn.contains(words.get(at).small);
        }
        if (count == 1) {
          isInOneGo &= !words.get(i).hasMark() || words.get(i).endsSentence() || in.stammered.contains(words.get(i).small);
          isInOneGo &= !words.get(i).small.equals("he") || !words.get(i + 1).hasMark(); // "He he, that was funny"
          if (!in.isOurs()) {
            final boolean isStart = i == 0 || words.get(i - 1).hasMark();
            isSmall |= in.early.contains(words.get(i).small) && isStart &&
              !(i + 2 < words.size() && !words.get(i + 1).hasMark() && words.get(i + 2).small.matches(in.meant));
            isInOneGo &= !words.get(i).after.equals(",") || isStart; // "dachte ich, ich wäre"
            // "de A a B", "el gol de De Paul", "un discours de de Gaulle"
            final boolean isName = Character.isUpperCase(first(words.get(i).word)), isNextName = Character.isUpperCase(first(words.get(i + 1).word));
            isInOneGo &= (!isNextName || words.get(i).endsSentence()) && (isStart || !isName); // nor "Yang Yang"
            isInOneGo &= i + 2 >= words.size() || in.code.equals("de") || isNextName || words.get(i + 1).hasMark() || !Character.isUpperCase(first(words.get(i + 2).word));
            // "la la la", "oder oder oder"
            isInOneGo &= in.stammered.contains(words.get(i).small) || !(i + 2 < words.size() && isSame(words, i, i + 2, 1)) && !(i > 0 && isSame(words, i, i - 1, 1));
          }
        } else { // "I know, I know" is meant; "I want, I want to" goes on
          isInOneGo &= i + 2 * count < words.size() && !words.get(i + 2 * count - 1).hasMark();
          if (!in.isOurs()) {
            isSmall = true;
            isInOneGo &= in.starts.contains(words.get(i).small) && (i == 0 || words.get(i - 1).hasMark()) && !words.get(i + count - 1).after.matches(".*[;:؛].*") &&
              !(isInOneGo && isNotSoon(in, words, i + 2 * count)) && !(count > 2 && words.get(i + count - 1).hasMark()); // "er liebt mich, er liebt mich nicht"
          }
        }
        if (isSmall && isInOneGo && isSame(words, i, i + count, count)) {
          words.get(i + count).before = words.get(i).before;
          if (Character.isUpperCase(first(words.get(i).word))) {
            words.get(i + count).word = in.capital(words.get(i + count).word);
          }
          words.subList(i, i + count).clear();
        } else {
          i++;
        }
      }
    }
  }

  private static char first (String word) {
    return word.isEmpty() ? ' ' : word.charAt(0);
  }

  private static String capital (XgramTidyLanguage in, String word) {
    return in != null ? in.capital(word) : word.isEmpty() ? word : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
  }

  private static int marker (List<Token> words, int at, String[][] markers) {
    for (String[] marker : markers) {
      boolean is = at + marker.length < words.size();
      for (int i = 0; is && i < marker.length; i++) {
        is = words.get(at + i).small.equals(marker[i]);
      }
      if (is) {
        return marker.length;
      }
    }
    return 0;
  }

  /** How far back a sentence is begun anew: "I'll come at five, no wait, I'll come at six". */
  private static final int BACK = 6;

  /**
   * Where the words begin that are said anew from [next] on, up to the correction at [end]: "at five, no, six", "five o'clock,
   * no, six o'clock", "a las cinco, no, a las seis". -1: these aren't of one kind.
   */
  private static int fromKind (XgramTidyLanguage in, List<Token> words, int end, int next) {
    for (int around = 0; around <= 3; around++) {
      for (int after = 0; after <= Math.min(3, around); after++) { // "paanch baje hai, nahi, chay baje hai"
        final int before = around - after, was = end - 1 - after, now = next + before;
        if (was - before < 0 || now + after >= words.size() || !in.isSameKind(words.get(was).small, words.get(now).small)) {
          continue;
        }
        boolean isSame = after == 0 || (isSame(words, was + 1, now + 1, after) && (after == 1 || !words.get(was + 1).hasMark()));
        for (int i = 0; i < before && isSame; i++) {
          isSame = words.get(was - before + i).small.equals(words.get(next + i).small) && (before == 1 || !words.get(was - before + i).endsSentence());
        }
        if (isSame) {
          final boolean isPart = before == 0 && was > 0 && !words.get(was - 1).hasMark() &&
            in.isPart(was > 1 && !words.get(was - 2).hasMark() ? words.get(was - 2).small : "", words.get(was - 1).small, words.get(was).small);
          return isPart ? -1 : was - before;
        }
      }
    }
    return -1;
  }

  /** Where the words begin that are said anew: "I'll come at five, no wait, I'll come at six", "the butter, no wait, the milk". -1: they aren't. */
  private static int fromSame (XgramTidyLanguage in, List<Token> words, int end, int next) {
    final int length = partFrom(words, next);
    for (int at = end - 1; at >= Math.max(0, end - BACK); at--) {
      if (at < end - 1 && (words.get(at).hasMark() || in.goOn.contains(words.get(at).small))) {
        break; // "the salad and the wine, no wait, the beer"
      }
      int same = 0;
      while (at + same < end && next + same < words.size() && isSame(words, at + same, next + same, 1)) {
        same++;
      }
      final int before = end - at;
      if (same == 0 || same == before) {
        continue;
      }
      final boolean isStart = at == 0 || words.get(at - 1).hasMark() || in.goOn.contains(words.get(at - 1).small);
      if (isStart && same > 1 || length == before && (before == 2 || same > 1 || isSame(words, end - 1, next + length - 1, 1))) {
        return at;
      }
    }
    return -1;
  }

  /** "I can't come today, sorry, tomorrow works", "Monday, yes, Tuesday, no, Wednesday, yes": nothing is taken back there. */
  private static boolean isMeant (XgramTidyLanguage in, List<Token> words, int from, int end, int next) {
    for (int at = end - 1; at >= 0 && (at == end - 1 || !words.get(at).endsSentence()); at--) {
      final Token word = words.get(at);
      final boolean isAnswer = word.hasMark() && (at == 0 || words.get(at - 1).hasMark());
      if (in.isNot(word.small) && !(isAnswer && in.no.contains(word.small)) && !(at > 0 && FILLERS.contains(words.get(at - 1).small + " " + word.small))) {
        return true;
      }
    }
    if (from > 1 && !words.get(from - 2).endsSentence() && isAnswer(in, words.get(from - 1))) {
      return true;
    }
    for (int at = next + 1; at < Math.min(words.size(), next + 5) && !words.get(at - 1).endsSentence(); at++) {
      // "um sechs, ja?" and "jam enam ya." aren't answers
      if (isAnswer(in, words.get(at)) && !words.get(at).after.matches(".*[?؟].*") && (!in.code.equals("id") || words.get(at - 1).hasMark())) {
        return true;
      }
    }
    return false;
  }

  /** Not a "no" in it, only "sorry" or "wait": what follows may be something else, "I'll be there at five, sorry, ten minutes late". */
  private static boolean isSoft (XgramTidyLanguage in, List<Token> words, int at, int count) {
    for (int i = at; i < at + count; i++) {
      if (in.no.contains(words.get(i).small) || in.isNot(words.get(i).small)) {
        return false;
      }
    }
    return marker(words, at, in.corrections) == 0 && marker(words, at, in.clear) == 0 && marker(words, at, in.rather) == 0;
  }

  /** How many words there are from [at] on, up to a mark. */
  private static int partFrom (List<Token> words, int at) {
    int count = 1;
    while (at + count < words.size() && !words.get(at + count - 1).hasMark()) {
      count++;
    }
    return count;
  }

  private static final Set<String> OR = set("or oder ou o или veya atau أو یا ya یا");
  /** Not a "not" after these: "pues nada", "en plus". */
  private static final Set<String> FILLERS = new HashSet<>(Arrays.asList("pues nada", "en plus", "de plus", "y nada"));

  private static boolean isAnswer (XgramTidyLanguage in, Token word) {
    return word.hasMark() && (in.yes.contains(word.small) || in.no.contains(word.small));
  }

  private static boolean isQuestion (List<Token> words, int at) {
    while (at < words.size() - 1 && !words.get(at).endsSentence()) {
      at++;
    }
    return words.get(at).after.matches(".*[?؟].*");
  }

  /** Words that may follow what is said anew: "Nahi, chay baje hai." */
  private static final Set<String> TAILS = set("hai hain hoga hogi please instead ہے ہیں ہوگا ہوگی");

  /**
   * "Let's meet at 5. No, at 6.": the speech engine ends a sentence where somebody only stops for a moment. It is taken back when
   * nothing else is said there: not in "The shop opens at 5. No, at 6 we eat".
   */
  private static boolean isOnlyThat (XgramTidyLanguage in, List<Token> words, int from, int end, int next, boolean isOver) {
    final int length = partFrom(words, next), more = length - (end - from);
    final Token last = words.get(next + length - 1);
    if (more != 0 && !(more == 1 && (TAILS.contains(last.small) || words.get(from).small.equals(words.get(next).small)))) {
      return false;
    }
    if (isOver && (from == 0 || words.get(from - 1).endsSentence() || last.after.matches(".*[?؟].*"))) {
      return false; // "Monday. No. Tuesday. Yes."
    }
    final Token then = next + length < words.size() ? words.get(next + length) : null;
    return then == null || !(isAnswer(in, then) || in.isSameKind(last.small, then.small));
  }

  private static void corrected (XgramTidyLanguage in, List<Token> words) {
    for (int i = 1; i < words.size(); i++) {
      final int nos = manyNos(in, words, i);
      int count = nos > 0 ? nos : marker(words, i, in.corrections);
      final boolean isMaybe = nos > 0 || count == 0;
      if (count == 0) {
        count = marker(words, i, in.maybe);
      }
      if (count == 0) {
        continue;
      }
      final Token before = words.get(i - 1), marker = words.get(i + count - 1);
      final boolean isAgain = marker(words, i, in.again) == count;
      final boolean isTwice = (isAgain || marker(words, i, in.clear) == count || (before.hasMark() && marker(words, i, in.rather) == count)) &&
        !isOver(before) && ((before.hasMark() && marker.hasMark()) || !isQuestion(words, i + count));
      // "There is no wait at the airport", "I came at five, no one was there", "At five? No, at six"
      final boolean isSure = !isMaybe && before.hasMark() && marker.hasMark() && !isOver(marker);
      final boolean isStop = isOver(before) && !before.after.matches(".*[?!؟].*");
      final boolean isNewSentence = isOver(marker) || (isStop && isMaybe);
      if (isNewSentence ? !in.no.contains(words.get(i).small) || !marker.hasMark() || (isOver(before) && !isStop) :
          isMaybe && !isTwice && nos == 0 && (!before.hasMark() || isOver(before) || !marker.hasMark())) {
        continue; // "I can't come today, sorry. Tomorrow is fine."
      }
      final int next = i + count;
      int from = fromKind(in, words, i, next);
      if (from == -1 && isSure) {
        from = fromSame(in, words, i, next);
      }
      if (from == -1 || isMeant(in, words, from, i, next) || (isNewSentence && !isOnlyThat(in, words, from, i, next, isOver(marker)))) {
        continue;
      }
      if (from > 0 && OR.contains(words.get(from - 1).small) || isAgain && !(before.hasMark() && marker.hasMark()) && from == i - 1) {
        continue; // "Monday or Tuesday, no, Wednesday is better", "I came at five, no one was there"
      }
      if (nos == 0 && !before.hasMark() && !isAgain && in.no.contains(words.get(i).small) && in.no.contains(marker.small)) {
        boolean isNumber = false;
        for (int at = from; at < i; at++) {
          isNumber |= in.isNumber(words.get(at).small);
        }
        boolean isList = false;
        for (int at = next; at < next + partFrom(words, next); at++) {
          isList |= in.no.contains(words.get(at).small);
        }
        if (!isNumber || isList) {
          continue; // "Hoy no no, mañana voy", "aaj nahi, kal aaunga", "ek nahi, do nahi, teen"
        }
      }
      if (isSoft(in, words, i, count) && (partFrom(words, next) > i - from || (from > 0 && in.isSameKind(words.get(from - 1).small, words.get(from).small)))) {
        continue; // (or somebody counts: "one, two, wait, three")
      }
      final Token first = words.get(from), now = words.get(next);
      if (from == 0 || words.get(from - 1).endsSentence()) {
        now.word = in.capital(now.word);
      } else if (!first.word.equals(first.word.toUpperCase(Locale.ROOT)) && first.word.equals(first.small) && now.small.equals(first.small)) {
        now.word = first.word; // no capital letter in the middle of a sentence
      }
      keepOpening(words, from, next);
      words.subList(from, next).clear();
      i = Math.max(0, from - 1);
    }
  }

  private static final Set<String> SHORT = set("dr sr sra srta mr mrs ms m mme mlle prof st herr sig");

  /** Whether a sentence ends there; not in "am 5. Mai", "Dr. Khan", "Und. Dann ging ich". */
  private static boolean isEnd (XgramTidyLanguage in, List<Token> words, int at) {
    final Token word = words.get(at);
    if (!word.endsSentence() || !word.after.equals(".") || at == words.size() - 1) {
      return word.endsSentence();
    }
    final Token next = words.get(at + 1);
    return !(SHORT.contains(word.small) || in.goOn.contains(word.small) || (word.word.length() == 1 && Character.isUpperCase(first(word.word))) ||
      (Character.isDigit(first(word.word)) && (in.kinds.get(2).contains(next.small) || Character.isLowerCase(first(next.word)))));
  }

  /** Words of the longest one: "effacer la dernière phrase" is four. */
  private static final int MOST = 5;

  /**
   * What is said about the text itself, where it is said by itself.
   * @param isAfterText there is something in the line before these words
   * @return a sentence was taken back
   */
  private static boolean commands (XgramTidyLanguage in, List<Token> words, boolean isAfterText) {
    int start = 0;
    boolean isScratched = false;
    for (int i = 0; i < words.size(); i++) {
      if (!words.get(i).hasMark() && i < words.size() - 1) {
        continue;
      }
      final int count = i + 1 - start;
      final StringBuilder said = new StringBuilder();
      for (int at = start; at <= i && count <= MOST; at++) {
        said.append(at > start ? " " : "").append(words.get(at).small);
      }
      final String command = said.toString();
      // As the last thing or in a question it is something else: "a new phone, a new line?"
      final boolean isIt = in.isOurs() || (i < words.size() - 1 && !words.get(i).after.matches(".*[?؟].*"));
      final boolean isLine = isIt && in.newLine.contains(command), isParagraph = isIt && in.newParagraph.contains(command);
      if ((start > 0 || isAfterText) && (isLine || isParagraph)) {
        final Token line = new Token("");
        line.after = isLine ? "\n" : "\n\n";
        words.subList(start, i + 1).clear();
        words.add(start, line);
        final Token before = start > 0 ? words.get(start - 1) : null;
        if (before != null && (before.after.equals(",") || before.after.equals("،"))) {
          before.after = "";
        }
        i = start;
      } else if (start > 0 && in.scratch.contains(command) && (in.isOurs() || !words.get(i).after.matches(".*[?؟].*"))) {
        int from = start - 1;
        while (from > 0 && words.get(from).word.isEmpty() && words.get(from).after.startsWith("\n")) {
          from--; // there is no sentence in it yet
        }
        while (from > 0 && !isEnd(in, words, from - 1) && !words.get(from - 1).after.contains("\n")) {
          from--;
        }
        words.subList(from, i + 1).clear();
        i = from - 1;
        isScratched = true;
      }
      start = i + 1;
    }
    return isScratched;
  }

  private static void sentences (XgramTidyLanguage in, List<Token> words) {
    boolean starts = in.isOurs() || !words.isEmpty() && !words.get(0).word.isEmpty();
    for (int i = 0; i < words.size(); i++) {
      final Token word = words.get(i);
      if (word.word.equals("i") && in.isOurs()) {
        word.word = "I";
      }
      if (starts && !word.word.isEmpty()) {
        if (word.word.equals(word.small) && !word.word.matches(".*[/@.].*")) { // not "iPhone", "google.com"
          word.word = in.capital(word.word);
        }
        starts = false;
      }
      if (i < words.size() - 1 && in.goOn.contains(word.small) && (word.after.equals(".") || word.after.equals("۔") || (word.after.equals("...") && in.isOurs())) &&
          !words.get(i + 1).small.isEmpty() && (in.isOurs() || word.word.equals(word.small) || (word.word.length() > 1 && (i == 0 || words.get(i - 1).endsSentence()))) && // "И. В. Петров", "ohne Wenn und Aber."
          !(in.code.equals("de") && i > 0 && words.get(i - 1).small.equals("na"))) { // "Na und."
        word.after = "";
        final Token next = words.get(i + 1);
        if ((in.small.contains(next.small) || in.goOn.contains(next.small) || in.noNames.contains(next.small)) && !(in.isOurs() && (next.small.equals("i") || next.small.startsWith("i'")))) {
          next.word = next.small.substring(0, 1) + next.word.substring(1);
        }
      }
      // "at 5 p.m. tomorrow", "I was thinking... maybe not"
      // Only for English and Urdu: elsewhere it may be a date, "am 14. bis", and the speech engines write the capitals themselves
      starts |= in.isOurs() && word.endsSentence() && word.word.indexOf('.') == -1 && !word.after.contains("...") && !word.after.contains("…") || word.after.contains("\n");
    }
  }

  private static String write (List<Token> words) {
    final StringBuilder out = new StringBuilder();
    for (Token word : words) {
      if (out.length() > 0 && !word.after.startsWith("\n") && out.charAt(out.length() - 1) != '\n') {
        out.append(' ');
      }
      out.append(word.before).append(word.word).append(word.after);
    }
    return out.toString();
  }
}
