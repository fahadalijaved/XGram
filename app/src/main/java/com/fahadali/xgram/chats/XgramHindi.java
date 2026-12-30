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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Hindi letters to Roman Urdu, the way it is typed in chats ("theek hai"), or to Urdu letters. TinyASR told to hear Hindi
 * hears Urdu and English in one sentence, which it doesn't when told to hear Urdu, but writes what isn't English in Hindi
 * letters ({@link XgramTinySpeech}). A list says how people spell the words (assets/xgram_hindi.txt, made by
 * scripts/ci/tinyasr/spellings.py); it is asked by sound, because Hindi letters say how a word sounds. Rules for the rest.
 * No Android classes here, so it can be tried on a computer.
 */
public final class XgramHindi {
  /** A word somebody typed, and how it is written in Urdu. */
  private static final class Spelling {
    final String typed, written, urdu;
    final int count;

    Spelling (String typed, int count, String urdu, String written) {
      this.typed = typed;
      this.count = count;
      this.urdu = urdu;
      this.written = written;
    }
  }

  private final Map<String, Spelling> known = new HashMap<>(1024);
  private final Map<String, String> english = new HashMap<>(4096);
  private final Map<String, List<Spelling>> bySound = new HashMap<>(8192), byRoughSound = new HashMap<>(8192);

  /**
   * The list, by the first letter of a line: "=" an English word in Hindi letters and in its own, a Hindi letter for a word
   * that is known as it is (Roman, Urdu), else a typed word, how often it was, its Urdu, and the spelling to use if it is another.
   */
  public XgramHindi (Reader words) throws IOException {
    try (BufferedReader reader = new BufferedReader(words)) {
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        if (line.isEmpty() || line.charAt(0) == '#') {
          continue;
        }
        final String[] parts = line.split(" ");
        if (parts[0].equals("=")) {
          english.put(plain(parts[1]), parts[2]);
        } else if (isHindi(line.charAt(0))) {
          final String roman = parts[1].replace('_', ' ');
          known.put(plain(parts[0]), new Spelling(roman, 0, parts[2].replace('_', ' '), roman));
        } else {
          final Spelling spelling = new Spelling(parts[0], Integer.parseInt(parts[1]), parts[2], parts.length > 3 ? parts[3] : parts[0]);
          final String sound = sound(spelling.typed);
          add(bySound, sound, spelling);
          add(byRoughSound, rough(sound), spelling);
        }
      }
    }
  }

  private static void add (Map<String, List<Spelling>> map, String sound, Spelling spelling) {
    List<Spelling> list = map.get(sound);
    if (list == null) {
      map.put(sound, list = new ArrayList<>(2));
    }
    list.add(spelling);
  }

  public static boolean isHindi (char c) {
    return c >= 0x0900 && c <= 0x0963 || c >= 0x0966 && c <= 0x097f;
  }

  /** Letters with their marks apart, without the two signs nobody sees. */
  private static String plain (String word) {
    return Normalizer.normalize(word, Normalizer.Form.NFD).replace("\u200c", "").replace("\u200d", "");
  }

  // For XgramSpelling

  /** Every spelling of Roman Urdu this writes by its list, and how often people typed it. */
  Map<String, Integer> written () {
    final Map<String, Integer> all = new HashMap<>(8192);
    for (Spelling spelling : known.values()) {
      all.put(spelling.written, 1);
    }
    for (List<Spelling> spellings : bySound.values()) {
      for (Spelling spelling : spellings) {
        all.put(spelling.written, 1);
      }
    }
    for (List<Spelling> spellings : bySound.values()) {
      for (Spelling spelling : spellings) {
        if (all.containsKey(spelling.typed)) {
          all.put(spelling.typed, Math.max(all.get(spelling.typed), spelling.count));
        }
      }
    }
    return all;
  }

  Set<String> englishWords () {
    final Set<String> all = new HashSet<>(2048);
    for (String word : english.values()) {
      all.add(word.toLowerCase(Locale.ROOT));
    }
    return all;
  }

  // The text

  /** @param names the way somebody's name is spelled, by its sound ({@link #sound}); for words that aren't in the list */
  public String toRoman (String text, Map<String, String> names) {
    return convert(text, names, true);
  }

  public String toUrdu (String text) {
    return convert(text, Collections.emptyMap(), false);
  }

  private String convert (String text, Map<String, String> names, boolean isRoman) {
    final StringBuilder out = new StringBuilder(text.length() + 16);
    for (int i = 0; i < text.length(); ) {
      final char c = text.charAt(i);
      if (!isHindi(c)) {
        out.append(c == '।' || c == '॥' ? isRoman ? '.' : '۔' : c == '\u200c' || c == '\u200d' ? "" : String.valueOf(c));
        i++;
        continue;
      }
      int end = i + 1;
      while (end < text.length() && (isHindi(text.charAt(end)) || text.charAt(end) == '\u200c' || text.charAt(end) == '\u200d')) {
        end++;
      }
      final String word = word(plain(text.substring(i, end)), names, isRoman);
      out.append(word);
      i = end;
      if (!isRoman && i < text.length() && !word.isEmpty() && word.charAt(word.length() - 1) > 'z') {
        final int mark = ",;?.".indexOf(text.charAt(i));
        if (mark != -1) {
          out.append("،؛؟۔".charAt(mark));
          i++;
        }
      }
    }
    return out.toString();
  }

  private static final Set<String> PRONOUNS = new HashSet<>(Arrays.asList("उस", "इस", "उन", "इन", "आप", "हम", "तुम", "मुझ", "तुझ", "किस", "जिस", "जिन", "सब", "किसी", "उसी", "इसी"));
  /** Hindi writes them together with the word before, Urdu doesn't: "us ke". */
  private static final String[] AFTER_PRONOUNS = {"को", "के", "की", "का", "से", "में", "पर", "पे", "तक"};

  private String word (String hindi, Map<String, String> names, boolean isRoman) {
    final Spelling as = known.get(hindi);
    if (as != null) {
      return isRoman ? as.written : as.urdu;
    }
    for (String after : AFTER_PRONOUNS) {
      if (hindi.length() > after.length() && hindi.endsWith(after) && PRONOUNS.contains(hindi.substring(0, hindi.length() - after.length()))) {
        return word(hindi.substring(0, hindi.length() - after.length()), names, isRoman) + " " + word(after, names, isRoman);
      }
    }
    if (soundsEnglish(hindi)) {
      final String word = english.get(hindi);
      if (word != null) {
        return word;
      }
    }
    final String roman = roman(hindi);
    final Spelling spelling = spelling(roman, hindi);
    if (spelling != null) {
      return isRoman ? spelling.written : spelling.urdu;
    }
    final String word = english.get(hindi);
    if (word != null) {
      return word;
    }
    if (!isRoman) {
      final int stem = hindi.length() - 2;
      if (stem > 0 && (hindi.endsWith("गा") || hindi.endsWith("गी") || hindi.endsWith("गे")) && "ेोएओं".indexOf(hindi.charAt(stem - 1)) != -1) {
        return word(hindi.substring(0, stem), names, false) + " " + urdu(hindi.substring(stem)); // "will come" is two words
      }
      final String urdu = urdu(hindi);
      return urdu.isEmpty() ? roman : urdu;
    }
    final String name = names.get(sound(roman));
    return name != null ? name : roman;
  }

  /** The letters Hindi uses for the t, d and o of English; Urdu has the first two, but not in many words. */
  private static boolean soundsEnglish (String hindi) {
    for (int i = 0; i < hindi.length(); i++) {
      final char c = hindi.charAt(i);
      if (c == 'ट' || c == 'ॉ' || c == 'ऑ' || c == 'ॅ' || (c == 'ड' && (i + 1 == hindi.length() || hindi.charAt(i + 1) != '़'))) {
        return true;
      }
    }
    return false;
  }

  private Spelling spelling (String roman, String hindi) {
    final String sound = sound(roman);
    List<Spelling> found = bySound.get(sound);
    if (found == null) {
      found = byRoughSound.get(rough(sound));
    }
    if (found == null) {
      return null;
    }
    final char last = hindi.charAt(hindi.length() - 1);
    final boolean isNasal = last == 'ं' || last == 'ँ', endsWithN = last == 'न' || last == 'ण';
    Spelling best = null;
    float most = -1f;
    for (Spelling spelling : found) {
      if (endsWithN && !spelling.typed.endsWith("n")) {
        continue; // the sound leaves it out: "hoon" is typed "hu" too
      }
      final float fits = (spelling.typed.endsWith("n") == isNasal ? 2f : 0f) + (spelling.typed.equals(roman) ? .5f : 0f) + Math.min(spelling.count, 50) / 50f;
      if (fits > most) {
        most = fits;
        best = spelling;
      }
    }
    return best;
  }

  private static final String[][] SAME = {
    {"(ch|sh|kh|gh|th|dh|bh|jh)\\1", "$1"}, {"([b-df-hj-np-tvxz])\\1+", "$1"}, {"ee|ii|iy(?=a)|y(?=a)|y$", "i"}, {"oo|uu", "u"}, {"a+", "a"}, {"ai|ei|ay|ey", "e"}, {"au|ou", "o"},
    {"(?<=[aeiou])n$", ""}, {"(?<=[aeiou])h$", ""}
  };
  private static final Pattern[] SAME_PATTERNS = new Pattern[SAME.length];
  static {
    for (int i = 0; i < SAME.length; i++) {
      SAME_PATTERNS[i] = Pattern.compile(SAME[i][0]);
    }
  }

  /** What stays of a word in Latin letters when spellings of the same word are to be the same: "zyada" and "ziyaada". */
  public static String sound (String typed) {
    String s = typed.toLowerCase(Locale.ROOT).replace("ph", "f").replace("chh", "ch").replace('w', 'v').replace('q', 'k').replace("x", "ks");
    for (int i = 0; i < SAME.length; i++) {
      s = SAME_PATTERNS[i].matcher(s).replaceAll(SAME[i][1]);
    }
    return s;
  }

  /** Hindi often leaves out the dot that makes z of j and gh of g. */
  private static String rough (String sound) {
    return sound.replace('z', 'j').replace("gh", "g").replace("eh", "ah");
  }

  // The rules

  private static final String CONSONANTS = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहळ", VOWELS = "अआइईउऊऋएऐओऔऑऍ", SIGNS = "ािीुूृेैोौॉॅ", DOTTED = "कखगजडढफ";
  private static final String[] ROMAN = {"k", "kh", "g", "gh", "n", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th", "d", "dh", "n", "p", "ph", "b", "bh", "m", "y", "r", "l", "w", "sh", "sh", "s", "h", "l"},
    ROMAN_DOTTED = {"q", "kh", "gh", "z", "r", "rh", "f"},
    ROMAN_VOWELS = {"a", "aa", "i", "ee", "u", "oo", "ri", "e", "ai", "o", "au", "o", "e"},
    ROMAN_SIGNS = {"aa", "i", "ee", "u", "oo", "ri", "e", "ai", "o", "au", "o", "e"};
  private static final String[] URDU = {"ک", "کھ", "گ", "گھ", "ن", "چ", "چھ", "ج", "جھ", "ن", "ٹ", "ٹھ", "ڈ", "ڈھ", "ن", "ت", "تھ", "د", "دھ", "ن", "پ", "پھ", "ب", "بھ", "م", "ی", "ر", "ل", "و", "ش", "ش", "س", "ہ", "ل"},
    URDU_DOTTED = {"ق", "خ", "غ", "ز", "ڑ", "ڑھ", "ف"};
  private static final char VIRAMA = '\u094d', DOT = '\u093c';

  /** How it sounds, in Latin letters. */
  static String roman (String hindi) {
    final List<String[]> parts = new ArrayList<>(); // consonant and vowel; null: the "a" that isn't written, and often isn't said
    boolean isNasal = false;
    for (int i = 0; i < hindi.length(); i++) {
      final char c = hindi.charAt(i);
      final int consonant = CONSONANTS.indexOf(c), vowel = VOWELS.indexOf(c);
      isNasal = c == 'ं' || c == 'ँ';
      if (consonant != -1) {
        String latin = ROMAN[consonant], sign = null;
        if (i + 1 < hindi.length() && hindi.charAt(i + 1) == DOT) {
          i++;
          latin = DOTTED.indexOf(c) != -1 ? ROMAN_DOTTED[DOTTED.indexOf(c)] : latin;
        }
        if (i + 1 < hindi.length()) {
          final char next = hindi.charAt(i + 1);
          if (next == VIRAMA) {
            sign = "";
            i++;
          } else if (SIGNS.indexOf(next) != -1) {
            sign = ROMAN_SIGNS[SIGNS.indexOf(next)];
            i++;
          }
        }
        parts.add(new String[] {latin, sign});
      } else if (vowel != -1) {
        parts.add(new String[] {"", ROMAN_VOWELS[vowel]});
      } else if (isNasal && !parts.isEmpty()) {
        parts.add(new String[] {"n", ""});
      } else if (c == 'ः') {
        parts.add(new String[] {"h", ""});
      } else if (Character.isDigit(c)) {
        parts.add(new String[] {String.valueOf(Character.digit(c, 10)), ""});
      }
    }
    final int count = parts.size();
    if (count > 1 && parts.get(count - 1)[1] == null) {
      parts.get(count - 1)[1] = "";
    }
    for (int i = count - 2; i > 0; i--) {
      final String[] part = parts.get(i), before = parts.get(i - 1), after = parts.get(i + 1);
      if (part[1] == null && !part[0].isEmpty() && !"".equals(before[1]) && !"".equals(after[1]) && !after[0].isEmpty()) {
        part[1] = "";
      }
    }
    final StringBuilder out = new StringBuilder();
    for (int i = 0; i < count; i++) {
      final String[] part = parts.get(i);
      final boolean isLast = i == count - 1 || (i == count - 2 && isNasal);
      String vowel = part[1];
      if (vowel == null) { // "kahna" is said "kehna", "shahar" is "shehar"
        vowel = i + 2 < count && parts.get(i + 1)[0].equals("h") && (parts.get(i + 1)[1] == null || parts.get(i + 1)[1].isEmpty()) ? "e" : "a";
      } else if (isLast && vowel.equals("aa")) {
        vowel = "a";
      } else if (isLast && vowel.equals("ee")) {
        vowel = "i";
      }
      if (part[0].isEmpty() && i > 0 && out.length() > 0) { // "gae" is typed "gaye"
        final char before = out.charAt(out.length() - 1);
        if ((vowel.equals("e") && (before == 'a' || before == 'i')) || (vowel.equals("i") && before == 'a')) {
          out.append('y');
        }
      }
      out.append(part[0]).append(vowel);
    }
    return out.toString().replace("chchh", "chh").replace("chch", "ch").replace("oong", "ung");
  }

  /** In Urdu letters, which leave the short vowels out. */
  static String urdu (String hindi) {
    final StringBuilder out = new StringBuilder();
    for (int i = 0; i < hindi.length(); i++) {
      final char c = hindi.charAt(i);
      final int consonant = CONSONANTS.indexOf(c), vowel = VOWELS.indexOf(c), sign = SIGNS.indexOf(c);
      final boolean isLast = i == hindi.length() - 1;
      final boolean isEnd = isLast || (i == hindi.length() - 2 && (hindi.charAt(i + 1) == 'ं' || hindi.charAt(i + 1) == 'ँ'));
      if (consonant != -1) {
        final boolean isDotted = !isLast && hindi.charAt(i + 1) == DOT && DOTTED.indexOf(c) != -1;
        out.append(isDotted ? URDU_DOTTED[DOTTED.indexOf(c)] : URDU[consonant]);
        if (!isLast && hindi.charAt(i + 1) == VIRAMA && i + 2 < hindi.length() && hindi.charAt(i + 2) == c) {
          i += 2; // the same twice is written once
          if (i + 1 < hindi.length() && hindi.charAt(i + 1) == DOT) {
            i++;
          }
        }
      } else if (vowel != -1) {
        final boolean isFirst = i == 0;
        switch (c) {
          case 'अ': case 'इ': case 'उ': out.append(isFirst ? "ا" : "ئ"); break;
          case 'आ': case 'ऑ': out.append(isFirst ? "آ" : "ا"); break;
          case 'ई': out.append(isFirst ? "ای" : "ئی"); break;
          case 'ऊ': case 'ओ': case 'औ': out.append(isFirst ? "او" : "ؤ"); break;
          case 'ऋ': out.append("ر"); break;
          default: out.append(isFirst ? isEnd ? "اے" : "ای" : isEnd ? "ئے" : "ئی"); break;
        }
      } else if (sign != -1) {
        switch (c) {
          case 'ि': case 'ु': break;
          case 'ा': case 'ॉ': out.append("ا"); break;
          case 'ी': out.append("ی"); break;
          case 'ू': case 'ो': case 'ौ': out.append("و"); break;
          case 'ृ': out.append("ر"); break;
          default: out.append(isLast ? "ے" : "ی"); break;
        }
      } else if (c == 'ं' || c == 'ँ') {
        out.append(isLast ? "ں" : "ن");
      } else if (Character.isDigit(c)) {
        out.append(Character.digit(c, 10));
      }
    }
    return out.toString();
  }
}
