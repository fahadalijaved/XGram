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
package com.fahadali.xgram.music;

import java.util.HashMap;
import java.util.Map;

/**
 * XGram: how a line of lyrics sounds, in Latin letters, made on the phone. Russian (and other Cyrillic) and Korean have
 * their own rules here: the system's converter writes them letter by letter ("packa" for пачка, "salanghaeyo" for 사랑해요).
 * Chinese, Japanese kana, Hindi and Greek come from the system's ({@link Converter}). Scripts that leave the vowels out
 * (Arabic, Hebrew) or that the system can't read well (Thai) have none, and neither has a Japanese line with kanji: the
 * system would read those as Chinese. No Android classes here, so the rules can be tried on a computer.
 */
public final class XgramRomanize {
  public interface Converter {
    /** {@code text} by the ICU transliterator {@code id}, or null when there is none. */
    String convert (String id, String text);
  }

  private static final int NONE = 0, LATIN = 1, CYRILLIC = 2, HANGUL = 3, KANA = 4, HAN = 5, DEVANAGARI = 6, GREEK = 7, OTHER = 8;

  private final Converter converter;
  private final boolean japanese, ukrainian;

  /** {@code lyrics}: the whole song, which says what its letters are (kanji or Chinese, Russian or Ukrainian). */
  public XgramRomanize (String lyrics, Converter converter) {
    this.converter = converter;
    boolean kana = false, ukrainian = false;
    for (int i = 0; i < lyrics.length(); i++) {
      final char c = lyrics.charAt(i);
      kana = kana || scriptOf(c) == KANA;
      ukrainian = ukrainian || "іїєґІЇЄҐ".indexOf(c) != -1;
    }
    this.japanese = kana;
    this.ukrainian = ukrainian;
  }

  private static int scriptOf (int c) {
    if (!Character.isLetter(c) && Character.getType(c) != Character.NON_SPACING_MARK && Character.getType(c) != Character.COMBINING_SPACING_MARK) {
      return NONE;
    }
    final Character.UnicodeScript script = Character.UnicodeScript.of(c);
    if (script == null) {
      return OTHER;
    }
    switch (script) {
      case LATIN: return LATIN;
      case CYRILLIC: return CYRILLIC;
      case HANGUL: return HANGUL;
      case HIRAGANA: case KATAKANA: return KANA;
      case HAN: return HAN;
      case DEVANAGARI: return DEVANAGARI;
      case GREEK: return GREEK;
      case COMMON: case INHERITED: return c == 0x30fc ? KANA : NONE; // the long vowel mark of kana
      default: return OTHER;
    }
  }

  /** How {@code line} sounds, or null when it is in Latin letters already or can't be told. */
  public String line (String line) {
    final StringBuilder out = new StringBuilder(line.length() * 2);
    boolean any = false;
    int i = 0;
    while (i < line.length()) {
      final int script = scriptOf(line.codePointAt(i));
      int end = i + Character.charCount(line.codePointAt(i));
      while (end < line.length() && scriptOf(line.codePointAt(end)) == script) {
        end += Character.charCount(line.codePointAt(end));
      }
      final String part = line.substring(i, end);
      String text;
      switch (script) {
        case NONE: case LATIN: text = part; break;
        case CYRILLIC: text = cyrillic(part); break;
        case HANGUL: text = hangul(part); break;
        case KANA: text = converter.convert("Hiragana-Latin; Katakana-Latin", part); break;
        case HAN: text = japanese ? null : converter.convert("Han-Latin", part); break;
        case DEVANAGARI: text = devanagari(part); break;
        case GREEK: text = strip(converter.convert("Greek-Latin/UNGEGN", part), "\u0331"); break;
        default: text = null; break;
      }
      if (text == null) {
        return null;
      }
      any = any || script != NONE && script != LATIN;
      out.append(text);
      i = end;
    }
    return any ? out.toString().trim() : null;
  }

  // Cyrillic

  private static final Map<Character, String> CYRILLIC_LETTERS = new HashMap<>();

  static {
    final String[] letters = {
      "а", "a", "б", "b", "в", "v", "г", "g", "д", "d", "е", "e", "ж", "zh", "з", "z", "и", "i", "й", "y", "к", "k", "л", "l", "м", "m", "н", "n",
      "о", "o", "п", "p", "р", "r", "с", "s", "т", "t", "у", "u", "ф", "f", "х", "kh", "ц", "ts", "ч", "ch", "ш", "sh", "щ", "shch", "ъ", "", "ы", "y",
      "ь", "", "э", "e", "ю", "yu", "я", "ya", "ё", "yo", "і", "i", "ї", "yi", "є", "ye", "ґ", "g", "ў", "w", "ј", "y", "љ", "ly", "њ", "ny", "ћ", "ch",
      "ђ", "dj", "џ", "dzh", "ѓ", "gj", "ќ", "kj", "ѕ", "dz", "қ", "q", "ғ", "gh", "ү", "u", "ұ", "u", "ө", "o", "ә", "a", "ң", "ng", "һ", "h"
    };
    for (int i = 0; i < letters.length; i += 2) {
      CYRILLIC_LETTERS.put(letters[i].charAt(0), letters[i + 1]);
    }
  }

  private String cyrillic (String text) {
    final StringBuilder out = new StringBuilder(text.length() * 2);
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i), low = Character.toLowerCase(c);
      String letter = CYRILLIC_LETTERS.get(low);
      if (letter == null) {
        if (Character.isLetter(c)) {
          return null;
        }
        continue; // a stress mark
      }
      if (ukrainian && low == 'г') {
        letter = "h";
      } else if (ukrainian && low == 'и') {
        letter = "y";
      } else if (!ukrainian && low == 'е' && (i == 0 || "аеёиоуыэюяъь".indexOf(Character.toLowerCase(text.charAt(i - 1))) != -1)) {
        letter = "ye";
      }
      if (c != low && !letter.isEmpty()) {
        final boolean caps = i + 1 < text.length() && Character.isUpperCase(text.charAt(i + 1)) || i > 0 && Character.isUpperCase(text.charAt(i - 1));
        letter = caps ? letter.toUpperCase(java.util.Locale.ROOT) : Character.toUpperCase(letter.charAt(0)) + letter.substring(1);
      }
      out.append(letter);
    }
    return out.toString();
  }

  // Korean: Revised Romanization, as it is said: a last consonant moves over to a following vowel and changes before others

  private static final String[] FIRST = {"g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"};
  private static final String[] VOWEL = {"a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"};
  /** At the end of a word or before a consonant. */
  private static final String[] LAST = {"", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"};
  /** Before a vowel: what stays, and what moves over. */
  private static final String[] STAYS = {"", "", "", "k", "", "n", "", "", "", "l", "l", "l", "l", "l", "l", "", "", "", "p", "", "", "ng", "", "", "", "", "", ""};
  private static final String[] MOVES = {"", "g", "kk", "s", "n", "j", "n", "d", "r", "g", "m", "b", "s", "t", "p", "r", "m", "b", "s", "s", "ss", "", "j", "ch", "k", "t", "p", ""};

  private static String hangul (String text) {
    final StringBuilder out = new StringBuilder(text.length() * 3);
    String carried = null; // the consonant the syllable before left for this one
    for (int i = 0; i < text.length(); i++) {
      final int s = text.charAt(i) - 0xac00;
      if (s < 0 || s >= 11172) {
        return null; // single letters (ㅋㅋ): nothing to say
      }
      final int first = s / 588, vowel = s % 588 / 28, last = s % 28;
      out.append(carried != null ? carried : FIRST[first]).append(VOWEL[vowel]);
      carried = null;
      final int next = i + 1 < text.length() ? text.charAt(i + 1) - 0xac00 : -1;
      if (next < 0 || next >= 11172 || last == 0) {
        out.append(LAST[last]);
        continue;
      }
      final int nextFirst = next / 588, nextVowel = next % 588 / 28;
      if (nextFirst == 11) { // a vowel follows
        if (nextVowel == 20 && (last == 7 || last == 25)) {
          carried = last == 7 ? "j" : "ch"; // 같이: gachi
        } else {
          out.append(STAYS[last]);
          carried = MOVES[last];
        }
        continue;
      }
      final String end = LAST[last];
      if (nextFirst == 2 || nextFirst == 6) { // before n and m
        out.append("k".equals(end) ? "ng" : "t".equals(end) ? "n" : "p".equals(end) ? "m" : end);
        if (nextFirst == 2 && "l".equals(end)) {
          carried = "l"; // 설날: seollal
        }
      } else if (nextFirst == 5) { // before r
        if ("l".equals(end) || "n".equals(end)) {
          out.append("l");
          carried = "l"; // 신라: silla
        } else {
          out.append("k".equals(end) ? "ng" : "t".equals(end) ? "n" : "p".equals(end) ? "m" : end);
          carried = "n"; // 독립: dongnip
        }
      } else if (last == 27 || last == 6 || last == 15) { // h with a consonant after it: 좋다: jota
        out.append(last == 6 ? "n" : last == 15 ? "l" : "");
        carried = nextFirst == 0 ? "k" : nextFirst == 3 ? "t" : nextFirst == 12 ? "ch" : null;
        if (nextFirst == 9 && last == 27) {
          carried = "ss"; // 좋소: josso
        }
      } else if (nextFirst == 18 && ("k".equals(end) || "t".equals(end) || "p".equals(end))) {
        carried = last == 22 ? "ch" : end; // 축하: chuka
      } else {
        out.append(end);
      }
    }
    return out.toString();
  }

  // Hindi: the a of a word's last consonant is written but not said

  private String devanagari (String text) {
    final int last = text.length() - 1;
    final char c = text.charAt(last);
    final boolean consonant = c >= 0x0915 && c <= 0x0939 || c >= 0x0958 && c <= 0x095f;
    final String said = consonant && text.length() > 1 ? text + '\u094d' : text;
    final String latin = converter.convert("Devanagari-Latin", said);
    // (e and o are always long there, so their marks say nothing)
    return latin != null ? latin.replace("m\u0310", "n").replace("\u1e41", "n").replace("c", "ch").replace('\u014d', 'o').replace('\u0113', 'e') : null;
  }

  private static String strip (String text, String mark) {
    return text != null ? text.replace(mark, "") : null;
  }
}
