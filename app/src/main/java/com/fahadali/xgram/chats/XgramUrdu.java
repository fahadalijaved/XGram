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
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Urdu written in Latin letters ("kya haal hai") to Urdu ("کیا حال ہے") and back, made on the phone: a list of words
 * (assets/xgram_roman_urdu.txt), the forms of its verbs, and rules for what isn't in it, like names. No Android classes
 * here, so it can be tried on a computer.
 */
public final class XgramUrdu {
  private static final int MAX_LENGTH = 1000;

  /** A verb's endings, Urdu and Latin, after a consonant and after a vowel. */
  private static final String[][] AFTER_CONSONANT = {
    {"نا", "na"}, {"نے", "ne", "nay"}, {"نی", "ni"}, {"تا", "ta"}, {"تے", "te", "tay"}, {"تی", "ti"}, {"", ""}, {"ا", "a"}, {"ے", "e", "ay"}, {"ی", "i"},
    {"یں", "ein", "en"}, {"وں", "un", "oon"}, {"و", "o"}, {"یے", "iye", "iay"}, {"ے گا", "ega"}, {"ے گی", "egi"}, {"یں گے", "enge", "engay"},
    {"وں گا", "unga", "oonga"}, {"وں گی", "ungi", "oongi"}, {"و گے", "oge", "ogay"}, {"و گی", "ogi"}, {" کر", "kar"}
  }, AFTER_VOWEL = {
    {"نا", "na"}, {"نے", "ne", "nay"}, {"نی", "ni"}, {"تا", "ta"}, {"تے", "te", "tay"}, {"تی", "ti"}, {"", ""}, {"یا", "ya"}, {"ئی", "yi", "i"}, {"ئے", "ye", "e"},
    {"ئیں", "yen", "yein", "ein", "en"}, {"ؤں", "un", "oon", "on"}, {"ؤ", "o"}, {"ئیے", "iye"}, {"ئے گا", "yega", "ega"}, {"ئے گی", "yegi", "egi"}, {"ئیں گے", "yenge", "enge"},
    {"ؤں گا", "unga", "oonga", "onga"}, {"ؤں گی", "ungi", "oongi", "ongi"}, {"ؤ گے", "oge"}, {"ؤ گی", "ogi"}, {" کر", "kar"}
  };

  /** Roman Urdu that is English too, or only noise: no sign of the language. */
  private static final Set<String> UNCLEAR = new HashSet<>(Arrays.asList((
    "a ab am an and any are as at bad bait bar bare barre bas be beta book but by can char chat chore dam dar dare day dear den der did din do done dun dur ek far fir for from g gay " +
    "gaya get go good ha hai hair hale hall ham har has hat hath have hay he hen her here hi hip his hit ho home hot how hu hue hum hun i if in into is it jaw jay k ke ki kin kind ko la lag " +
    "lain lake lane lay le lee len let li lie like lo log lot love main male man mar mare mat maut maze me men mere mil min mint more mot mut my n na nah nai nana nau nay ne near nehi new no nor not now o " +
    "of oh old on one or our out pal par pas pass pat pay pe pee pen per pi pita pool poor pore pr pure put q ran rat ray roman rona rose roti roz run sa saal sab safar saga sage sake same sat saw say se see seen " +
    "she sher shy si sir so some son soon sub such sue sun ta tab tak taken tan tar te tea teen ten than the thee them then there they thin this to toe took tore tum un up us use uth very was way we what when who " +
    "why will with wo woe work ya yard ye yes you").split(" ")));
  static {
    // (short, but nobody writes them in English)
    UNCLEAR.removeAll(Arrays.asList("hai", "gaya", "nehi", "saal", "roz", "roti", "maut"));
  }

  private final Map<String, String> toUrdu = new HashMap<>(8192), toRoman = new HashMap<>(8192);
  private final Set<String> english = new HashSet<>();

  public XgramUrdu (Reader words) throws IOException {
    try (BufferedReader reader = new BufferedReader(words)) {
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        if (line.isEmpty() || line.charAt(0) == '#') {
          continue;
        }
        final String[] parts = line.split(" ");
        final boolean isVerb = parts[0].equals("v") || parts[0].equals("w");
        if (isVerb) {
          for (String[] ending : parts[0].equals("v") ? AFTER_CONSONANT : AFTER_VOWEL) {
            for (int spelling = 2; spelling < parts.length; spelling++) {
              for (int i = 1; i < ending.length; i++) {
                add(parts[1] + ending[0], parts[spelling] + ending[i], true);
              }
            }
          }
          continue;
        }
        final char mark = parts[0].charAt(0);
        final String urdu = (mark == '~' || mark == '=' ? parts[0].substring(1) : parts[0]).replace('|', ' ');
        for (int i = 1; i < parts.length; i++) {
          final String roman = parts[i];
          add(urdu, roman, mark != '~');
          if (mark == '=') {
            english.add(roman.toLowerCase(Locale.ROOT));
          }
        }
      }
    }
  }

  private void add (String urdu, String roman, boolean bothWays) {
    final String small = roman.toLowerCase(Locale.ROOT); // (places and people are in the list as they are written)
    if (bothWays && !toUrdu.containsKey(small)) {
      toUrdu.put(small, urdu);
    }
    if (urdu.indexOf(' ') == -1) {
      if (!toRoman.containsKey(urdu)) {
        toRoman.put(urdu, roman);
      }
      final String plain = plain(urdu);
      if (!toRoman.containsKey(plain)) {
        toRoman.put(plain, roman);
      }
    }
  }

  // What is it?

  private static boolean isLatin (char c) {
    return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
  }

  private static boolean isUrdu (char c) {
    return c >= 0x0621 && c <= 0x06d3 && Character.isLetter(c) || isMark(c);
  }

  /** The short vowels and other marks above and below the letters. */
  private static boolean isMark (char c) {
    return c >= 0x064b && c <= 0x0655 || c == 0x0670;
  }

  /** {@code text} in the other letters, or null when it isn't Urdu. */
  public String convert (String text, boolean allowUrdu, boolean allowRoman) {
    if (text == null || text.length() > MAX_LENGTH) {
      return null;
    }
    int latin = 0, urdu = 0, others = 0;
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i);
      if (isLatin(c)) {
        latin++;
      } else if (isUrdu(c)) {
        urdu++;
      } else if (Character.isLetter(c)) {
        others++;
      }
    }
    if (others > 0) {
      return null;
    }
    final String result;
    if (urdu > latin) {
      result = allowRoman && (looksUrdu(text) || urdu == 1) ? toRoman(text) : null;
    } else {
      result = allowUrdu && urdu == 0 && looksRoman(text) ? toUrdu(text) : null;
    }
    return result != null && !result.equals(text) ? result : null;
  }

  /** Arabic and Persian use most of the same letters: a word of the list says it is Urdu, or a letter only Urdu has. */
  private boolean looksUrdu (String text) {
    int words = 0, known = 0;
    for (String word : text.split("[^\\u0621-\\u06d3]+")) {
      if (word.isEmpty()) {
        continue;
      }
      words++;
      if (word.indexOf('ٹ') != -1 || word.indexOf('ڈ') != -1 || word.indexOf('ڑ') != -1 || word.indexOf('ے') != -1 || word.indexOf('ں') != -1 || word.indexOf('ھ') != -1 || toRoman.containsKey(plain(word))) {
        known++;
      }
    }
    return known > 0 && known * 2 >= words;
  }

  // For XgramSpelling

  /** The Urdu word somebody types this way (small letters); null: not in the list. */
  String urduOf (String typed) {
    return toUrdu.get(typed);
  }

  /** It says nothing about the language: English too, or both. */
  boolean isUnclear (String typed) {
    return UNCLEAR.contains(typed) || english.contains(typed);
  }

  boolean looksRoman (String text) {
    int known = 0, unknown = 0;
    for (String token : text.toLowerCase(Locale.ROOT).split("\\s+")) {
      if (!isWord(token)) {
        continue; // a link, a mention
      }
      for (String word : token.split("[^a-z]+")) {
        if (word.isEmpty() || UNCLEAR.contains(word) || english.contains(word)) {
          continue;
        }
        if (toUrdu.containsKey(shorten(word))) {
          known++;
        } else {
          unknown++;
        }
      }
    }
    return known > 0 && known * 2 >= known + unknown;
  }

  /** Not a link, an address, a mention, a hashtag, a command or a code: those stay as they are. */
  private static boolean isWord (String token) {
    for (int i = 0; i < token.length(); i++) {
      final char c = token.charAt(i);
      if (c == '@' || c == '#' || c == '/' || c == '_' || c == '\\' || c >= '0' && c <= '9') {
        return false;
      }
      if ((c == '.' || c == ':') && i > 0 && i + 1 < token.length() && isLatin(token.charAt(i - 1)) && isLatin(token.charAt(i + 1))) {
        return false;
      }
    }
    return true;
  }

  /** "nahiiiii" is "nahii", then "nahi" is looked up. */
  private String shorten (String word) {
    if (toUrdu.containsKey(word)) {
      return word;
    }
    if (word.endsWith("y") && toUrdu.containsKey(word.substring(0, word.length() - 1) + 'e')) {
      return word.substring(0, word.length() - 1) + 'e'; // "mujhy"
    }
    final String twice = word.replaceAll("(.)\\1{2,}", "$1$1");
    return toUrdu.containsKey(twice) ? twice : twice.replaceAll("(.)\\1+$", "$1");
  }

  // Roman Urdu to Urdu

  /** کے (of) and کہ (that) are both "ke": it is the second between "he says", "I know" and what is said or known. */
  private static final Set<String> THAT = new HashSet<>(Arrays.asList("ke", "k", "kay", "keh")),
    BEFORE_THAT = new HashSet<>(Arrays.asList(("na nahi hai hain hoon hun ho tha thi thay raha rahi rahe kaha kehta kehti kehte kehna bola boli bolo bataya batao socha suna likha laga lagta lagti pata maloom chahta chahti chahte chahiye dua umeed yaqeen " +
      "samajh zaroori shukar dekha dekho itna itni kyun matlab baat gaya gayi").split(" "))),
    AFTER_THAT = new HashSet<>(Arrays.asList(("kya kia main mein mai mujhe mujhay hum ham tum tu aap ap wo woh yeh ye us is usne isne unhone maine mene agar jab ab koi kis kab kahan kyun kaise kon kaun sab kitna kitni kitne aaj kal mera meri tumhara tumhari unka uska uski").split(" ")));

  /** The first letters of {@code text}, small. */
  private static String letters (String text) {
    int end = 0;
    while (end < text.length() && isLatin(text.charAt(end))) {
      end++;
    }
    return text.substring(0, end).toLowerCase(Locale.ROOT);
  }

  public String toUrdu (String text) {
    final StringBuilder out = new StringBuilder(text.length());
    String previous = "";
    int i = 0;
    while (i < text.length()) {
      if (Character.isWhitespace(text.charAt(i))) {
        out.append(text.charAt(i++));
        continue;
      }
      int end = i;
      while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
        end++;
      }
      final String token = text.substring(i, end), before = previous;
      previous = letters(token);
      if (previous.equals("o") || previous.equals("u")) {
        if (before.endsWith("salam") || before.endsWith("salaam")) {
          i = Math.min(text.length(), end + 1); // "Assalam o alaikum" is written without it
          continue;
        }
      }
      if (THAT.contains(previous) && BEFORE_THAT.contains(before) && AFTER_THAT.contains(letters(text.substring(end).trim()))) {
        out.append(token.length() == previous.length() ? "کہ" : "کہ" + token.substring(previous.length()));
      } else if (isWord(token)) {
        tokenToUrdu(token, out);
      } else {
        out.append(token);
      }
      i = end;
    }
    return out.toString();
  }

  private void tokenToUrdu (String token, StringBuilder out) {
    final String whole = token.toLowerCase(Locale.ROOT);
    if (whole.indexOf('\'') > 0 || whole.indexOf('-') > 0) { // "insha'allah", "assalam-o-alaikum"
      final String known = toUrdu.get(whole);
      if (known != null) {
        out.append(known);
        return;
      }
    }
    int i = 0;
    while (i < token.length()) {
      final char c = token.charAt(i);
      if (isLatin(c)) {
        int end = i;
        while (end < token.length() && (isLatin(token.charAt(end)) || token.charAt(end) == '\'' && end + 1 < token.length() && isLatin(token.charAt(end + 1)))) {
          end++;
        }
        out.append(wordToUrdu(token.substring(i, end)));
        i = end;
        continue;
      }
      if (c == '-' && i > 0 && i + 1 < token.length() && isLatin(token.charAt(i - 1)) && isLatin(token.charAt(i + 1))) {
        out.append(' ');
      } else {
        out.append(c == '?' ? '؟' : c == ',' ? '،' : c == ';' ? '؛' : c == '.' && isEnd(token, i) ? '۔' : c);
      }
      i++;
    }
  }

  /** The one full stop of a sentence, not the dots of "...". */
  private static boolean isEnd (String token, int i) {
    return i > 0 && isLatin(token.charAt(i - 1)) && i + 1 == token.length();
  }

  private String wordToUrdu (String original) {
    final String word = shorten(original.toLowerCase(Locale.ROOT));
    final String known = toUrdu.get(word);
    if (known != null) {
      return known;
    }
    if (word.matches("(ha){2,}h?")) {
      return word.replaceAll("ha", "ہا").replace("h", "");
    }
    return looksEnglish(word) || original.length() > 1 && original.equals(original.toUpperCase(Locale.ROOT)) ? original : byLetters(word.replace("'", ""));
  }

  private static boolean looksEnglish (String word) {
    return word.length() == 1 || word.indexOf('x') != -1 || word.contains("ck") || word.contains("wh") || word.contains("tion") || word.contains("sion") || word.contains("ough") || word.contains("ight") ||
      word.endsWith("ing") || word.endsWith("ment") || word.endsWith("ness") || word.endsWith("ly") || word.endsWith("ed") && word.length() > 5 || word.endsWith("ity") || word.endsWith("ous") || word.endsWith("ful") || word.endsWith("able");
  }

  private static final String[] SOUNDS = {
    "chh", "چھ", "sh", "ش", "ch", "چ", "kh", "خ", "gh", "غ", "th", "تھ", "dh", "دھ", "bh", "بھ", "ph", "ف", "jh", "جھ", "zh", "ژ", "b", "ب", "c", "ک", "d", "د", "f", "ف",
    "g", "گ", "h", "ہ", "j", "ج", "k", "ک", "l", "ل", "m", "م", "n", "ن", "p", "پ", "q", "ق", "r", "ر", "s", "س", "t", "ت", "v", "و", "w", "و", "x", "کس", "y", "ی", "z", "ز"
  };

  private static boolean isVowel (char c) {
    return "aeiou".indexOf(c) != -1;
  }

  /** A word that isn't in the list, mostly a name: "Fahad", "Bilal". */
  private static String byLetters (String word) {
    final StringBuilder out = new StringBuilder(word.length());
    int i = 0;
    while (i < word.length()) {
      if (isVowel(word.charAt(i)) || word.charAt(i) == 'y' && i > 0 && word.charAt(i - 1) == 'a' && i + 1 == word.length()) {
        int end = i;
        while (end < word.length() && isVowel(word.charAt(end))) {
          end++;
        }
        final String vowel = word.substring(i, end);
        final boolean first = i == 0, last = end == word.length() || end + 1 == word.length() && word.charAt(end) == 'y';
        if (first) {
          out.append(vowel.startsWith("aa") ? "آ" : vowel.equals("a") || vowel.equals("i") || vowel.equals("u") || vowel.equals("e") ? "ا" : vowel.startsWith("o") || vowel.startsWith("au") || vowel.startsWith("ou") ? "او" : "ای");
        } else if (last) {
          out.append(vowel.equals("a") || vowel.equals("aa") ? "ا" : vowel.equals("i") || vowel.equals("ee") || vowel.equals("ii") ? "ی" : vowel.startsWith("e") || vowel.equals("ai") || vowel.equals("ay") ? "ے" : vowel.equals("ia") ? "یہ" : vowel.equals("ua") ? "وا" : "و");
          if (word.endsWith("ay") && end + 1 == word.length()) {
            out.setLength(out.length() - 1);
            out.append('ے');
            end++;
          }
        } else if (vowel.equals("aa") || vowel.equals("a") && end + 1 == word.length() && out.length() > 1 && !isShort(word)) {
          out.append("ا"); // "Bilal", "Usman": the last a is long
        } else if (vowel.equals("ia") || vowel.equals("iya")) {
          out.append("یا");
        } else if (vowel.startsWith("ee") || vowel.startsWith("ai") || vowel.startsWith("ei") || vowel.equals("ie") || vowel.equals("e") && end + 1 < word.length() && isVowel(word.charAt(Math.min(end + 1, word.length() - 1)))) {
          out.append("ی");
        } else if (vowel.startsWith("o") || vowel.startsWith("au")) {
          out.append("و");
        }
        i = end;
        continue;
      }
      if (i > 0 && word.charAt(i) == word.charAt(i - 1)) {
        i++; // "Muhammad" has one m there
        continue;
      }
      for (int sound = 0; sound < SOUNDS.length; sound += 2) {
        if (word.startsWith(SOUNDS[sound], i)) {
          final boolean nasal = SOUNDS[sound].equals("n") && i + 1 == word.length() && i > 1 && isVowel(word.charAt(i - 1)) && isVowel(word.charAt(i - 2));
          out.append(nasal ? "ں" : SOUNDS[sound + 1]);
          i += SOUNDS[sound].length() - 1;
          break;
        }
      }
      i++;
    }
    return out.toString();
  }

  /** Both vowels are a's: "Fahad", "Asad", "Ahmad" are short. */
  private static boolean isShort (String word) {
    int vowels = 0;
    for (int i = 0; i < word.length(); i++) {
      if (isVowel(word.charAt(i))) {
        vowels++;
        if (word.charAt(i) != 'a') {
          return false;
        }
      }
    }
    return vowels == 2;
  }

  // Urdu to Roman Urdu

  /** Without its marks, and with the Arabic forms of letters as Urdu's. */
  private static String plain (String word) {
    final StringBuilder out = new StringBuilder(word.length());
    for (int i = 0; i < word.length(); i++) {
      final char c = word.charAt(i);
      if (!isMark(c)) {
        out.append(c == 'ي' || c == 'ى' ? 'ی' : c == 'ك' ? 'ک' : c == 'ه' || c == 'ۂ' || c == 'ۃ' || c == 'ة' ? 'ہ' : c);
      }
    }
    return out.toString();
  }

  public String toRoman (String text) {
    final StringBuilder out = new StringBuilder(text.length() * 2);
    boolean starts = true; // a sentence
    String last = "";
    int i = 0;
    while (i < text.length()) {
      final char c = text.charAt(i);
      if (isUrdu(c)) {
        int end = i;
        while (end < text.length() && isUrdu(text.charAt(end))) {
          end++;
        }
        final String word = text.substring(i, end), known = known(word, starts, last, next(text, end)), latin = known != null ? known : wordToRoman(plain(word));
        out.append(starts && !latin.isEmpty() ? Character.toUpperCase(latin.charAt(0)) + latin.substring(1) : latin);
        starts = false;
        last = word;
        i = end;
        continue;
      }
      out.append(c == '؟' ? '?' : c == '،' ? ',' : c == '؛' ? ';' : c == '۔' ? '.' : c >= 0x06f0 && c <= 0x06f9 ? (char) (c - 0x06f0 + '0') : c >= 0x0660 && c <= 0x0669 ? (char) (c - 0x0660 + '0') : c);
      starts = c == '۔' || c == '؟' || c == '!' || c == '.' || c == '\n' || starts && !Character.isLetterOrDigit(c);
      i++;
    }
    return out.toString();
  }

  /** The Urdu word after {@code end}, or nothing at the end of a sentence. */
  private static String next (String text, int end) {
    int start = end;
    while (start < text.length() && text.charAt(start) == ' ') {
      start++;
    }
    end = start;
    while (end < text.length() && isUrdu(text.charAt(end))) {
      end++;
    }
    return text.substring(start, end);
  }

  private static final Set<String> AFTER_DID = new HashSet<>(Arrays.asList("", "تھا", "گیا", "جائے", "جاتا", "جا", "ہو", "ہوا", "لیکن", "مگر", "اور", "تو", "کرو")),
    BEFORE_WHAT = new HashSet<>(Arrays.asList("یہ", "وہ", "کہ", "نام", "بات", "مطلب", "تو", "اب", "اور")),
    AFTER_SLEEP = new HashSet<>(Arrays.asList("رہا", "رہی", "رہے", "گیا", "گئی", "گئے", "جاؤ", "جا", "کر"));

  /** The word of the list; a few are written the same in Urdu and are told apart by their neighbours. */
  private String known (String word, boolean starts, String last, String next) {
    switch (word) {
      case "میں":
        return starts ? "main" : "mein";
      case "کیا": // what, or did
        return !starts && AFTER_DID.contains(next) && !BEFORE_WHAT.contains(last) ? "kiya" : "kya";
      case "سو": // a hundred, or sleep
        return AFTER_SLEEP.contains(next) ? "so" : "sau";
    }
    return toRoman.get(word);
  }

  private static final String LETTERS = "ا,a,آ,aa,ب,b,پ,p,ت,t,ٹ,t,ث,s,ج,j,چ,ch,ح,h,خ,kh,د,d,ڈ,d,ذ,z,ر,r,ڑ,r,ز,z,ژ,zh,س,s,ش,sh,ص,s,ض,z,ط,t,ظ,z,ع,a,غ,gh,ف,f,ق,q,ک,k,گ,g,ل,l,م,m,ن,n,ں,n,ہ,h,ۂ,h,ء,,ئ,,ؤ,o,ے,ay";
  private static final Map<Character, String> LATIN = new HashMap<>();
  static {
    final String[] letters = LETTERS.split(",", -1);
    for (int i = 0; i + 1 < letters.length; i += 2) {
      LATIN.put(letters[i].charAt(0), letters[i + 1]);
    }
  }

  private String wordToRoman (String word) {
    final String again = toRoman.get(word);
    if (again != null) {
      return again;
    }
    // Sounds first, then an a where two consonants can't stand together
    final String[] sounds = new String[word.length()];
    int count = 0;
    for (int i = 0; i < word.length(); i++) {
      final char c = word.charAt(i);
      if (c == 'ھ') {
        if (count > 0) {
          sounds[count - 1] += "h";
        }
        continue;
      }
      final boolean first = i == 0, last = i + 1 == word.length();
      final boolean afterVowel = count > 0 && isVowel(sounds[count - 1].charAt(sounds[count - 1].length() - 1));
      final boolean beforeVowel = !last && "اآوی".indexOf(word.charAt(i + 1)) != -1;
      String sound;
      if (c == 'و') {
        sound = first || afterVowel && !last || beforeVowel && word.charAt(i + 1) != 'و' ? "w" : "o";
      } else if (c == 'ی') {
        sound = first || beforeVowel && !afterVowel && word.charAt(i + 1) == 'ا' || afterVowel && beforeVowel ? "y" : "i";
      } else if (c == 'ا' && first && !last && (word.charAt(1) == 'و' || word.charAt(1) == 'ی')) {
        continue; // او, ای: the letter after it is the vowel
      } else if ((c == 'ہ' || c == 'ع') && last && !afterVowel && count > 0) {
        sound = "a";
      } else if (c == 'ا' && !first && !last) {
        sound = "aa";
      } else {
        sound = LATIN.get(c);
      }
      if (sound != null && !sound.isEmpty()) {
        sounds[count++] = sound;
      }
    }
    final StringBuilder out = new StringBuilder();
    for (int i = 0; i < count; i++) {
      out.append(sounds[i]);
      if (isVowel(sounds[i].charAt(0)) || i + 1 == count || isVowel(sounds[i + 1].charAt(0))) {
        continue;
      }
      int run = 1; // consonants from here on
      while (i + run < count && !isVowel(sounds[i + run].charAt(0))) {
        run++;
      }
      final boolean afterStart = i == 0, toEnd = i + run == count;
      if (afterStart || toEnd && run == 2 || run > 2) {
        out.append('a');
      }
    }
    return out.toString();
  }
}
