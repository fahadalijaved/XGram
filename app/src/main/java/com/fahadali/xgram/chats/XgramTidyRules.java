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

/**
 * "Tidy up what you say" by XGram itself, on the phone and without a model: ums go, words said twice by accident, and what
 * somebody corrected ("at five, no wait, at six"); "new line" and "scratch that" are done; sentences begin with a capital
 * letter. For English, Urdu and Roman Urdu; other languages only lose sounds like "ähm". It leaves alone whatever it isn't sure of: a
 * word too many is better than one that is missing. No Android classes here, so it can be tried on a computer.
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
      small = word.toLowerCase(Locale.ROOT).replace('’', '\'');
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

  private static Set<String> set (String words) {
    return new HashSet<>(Arrays.asList(words.split(" ")));
  }

  /** Nobody says them twice on purpose; unlike "very very", "bar bar" and "no no". */
  private static final Set<String> SMALL_WORDS = set("i the a an to of and but we he she they my your his their our if because i'm " +
    "main ke ki ka ko se ne aur hum tum aap wo woh ye yeh lekin agar mera meri mere " +
    "کے کی کا کو سے نے اور ہم تم آپ وہ یہ لیکن اگر میرا میری میرے");
  /** Of these also with a comma in between: "I, I think". Of the others that may be two parts of a sentence: "if you want to, to be honest". */
  private static final Set<String> STAMMERED = set("i the a");

  private static final Set<String> UMS = set("um umm ummm uh uhh uhhh uhm uhmm er erm hm hmm ähm äh öhm euh ehm эм ээ эээ ээм اُم امم");

  /** Words of other languages too: "um fünf", "um carro", "er kommt". */
  private static final Set<String> UNCLEAR_UMS = set("um er");

  /** Common in English or Roman Urdu, and not a word of other languages: "mein", "have" and "want" are. */
  private static final Set<String> ENGLISH = set("the and are you that this with what i'm it's don't can't yes tomorrow today wait think know they there about would because five six"),
    ROMAN_URDU = set("hain nahi aur kya hoon bhi raha rahi rahe acha theek yaar bhai abhi mujhe aap lekin baje");

  /** English, Urdu or both, by a look at the words: what is said below about small words is only true for these. */
  static boolean isOurs (String text) {
    final List<Token> words = new ArrayList<>();
    for (String word : text.trim().split("\\s+")) {
      words.add(new Token(word));
    }
    return isOurs(words);
  }

  private static boolean isOurs (List<Token> words) {
    int signs = 0, all = 0;
    for (Token word : words) {
      if (!word.small.isEmpty()) {
        all++;
        signs += ENGLISH.contains(word.small) || ROMAN_URDU.contains(word.small) || word.small.indexOf('ے') != -1 || word.small.indexOf('ں') != -1 || word.small.indexOf('ہ') != -1 ? 1 : 0;
      }
    }
    return signs > 0 && signs * 8 >= all;
  }

  /** Somebody corrects what they just said. */
  private static final String[][] CORRECTIONS = corrections("no wait|wait no|no sorry|sorry no|sorry i mean|no i mean|i mean no|i mean|wait i mean|nahi ruko|nahi sorry|sorry nahi|nahi wait|wait nahi|نہیں رکو|نہیں سوری|سوری نہیں");
  /** They may do so with these, or only say no: when that stands between two commas, and what follows is of the same kind as what was before. */
  private static final String[][] MAYBE_CORRECTIONS = corrections("no no|no|wait|sorry|nahi nahi|nahi|نہیں نہیں|نہیں|سوری");

  private static String[][] corrections (String list) {
    final String[] all = list.split("\\|");
    final String[][] corrections = new String[all.length][];
    for (int i = 0; i < all.length; i++) {
      corrections[i] = all[i].split(" ");
    }
    return corrections;
  }

  /** Said twice between two of a kind they need no commas: "the total is 400 no no 500". */
  private static final String[][] TWICE = corrections("no no|nahi nahi|نہیں نہیں");

  private static final Set<String> NO = set("no nahi نہیں");

  /** "3000? No, no, no, 2800": three of them say it, but not to a whole sentence before. How many there are from [at] on, or 0. */
  private static int manyNos (List<Token> words, int at) {
    if (words.get(at - 1).endsSentence() && !words.get(at - 1).after.matches("[?؟]+")) {
      return 0;
    }
    int count = 0;
    while (at + count < words.size() && NO.contains(words.get(at + count).small) && words.get(at + count).small.equals(words.get(at).small)) {
      count++;
      if (words.get(at + count - 1).endsSentence()) {
        break;
      }
    }
    return count >= 3 && at + count < words.size() ? count : 0;
  }

  /** Of one kind: a word of these in the place of another one is a correction. */
  private static final List<Set<String>> KINDS = Arrays.asList(
    set("one two three four five six seven eight nine ten eleven twelve fifteen twenty thirty forty fifty sixty teen chaar char paanch chay chhe saat aath nau das gyarah barah ایک دو تین چار پانچ چھ سات آٹھ نو دس گیارہ بارہ"),
    set("monday tuesday wednesday thursday friday saturday sunday peer mangal budh jumerat juma jumma hafta itwar پیر منگل بدھ جمعرات جمعہ ہفتہ اتوار"),
    set("january february march april june july august september october november december"),
    set("today tomorrow yesterday tonight aaj kal parson آج کل پرسوں")
  );

  private static boolean isSameKind (String a, String b) {
    if (a.equals(b)) {
      return false;
    }
    if (isNumber(a) && isNumber(b)) {
      return true;
    }
    for (Set<String> kind : KINDS) {
      if (kind.contains(a) && kind.contains(b)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isNumber (String word) {
    return !word.isEmpty() && Character.isDigit(word.charAt(0)) || KINDS.get(0).contains(word);
  }

  private static final Set<String> NEW_LINE = new HashSet<>(Arrays.asList("new line", "newline", "next line", "nayi line", "nai line", "agli line", "نئی لائن", "اگلی لائن")),
    NEW_PARAGRAPH = new HashSet<>(Arrays.asList("new paragraph", "next paragraph", "naya paragraph", "نیا پیراگراف")),
    SCRATCH = new HashSet<>(Arrays.asList("scratch that", "strike that"));

  /** A pause for thought after these: the speech engine ends a sentence there, and the speaker doesn't. */
  private static final Set<String> GO_ON = set("and but or because if the aur lekin magar kyunke agar jo ke اور لیکن مگر کیونکہ اگر جو کہ");
  /** They have their capital letter only from the sentence that wasn't one. Any other word may be a name. */
  private static final Set<String> NO_NAMES = set("so then when even all what how after before there here some many most more just not also now you there's that's it's " +
    "kuch sab phir jab tab ab kya kaise bilkul yahan wahan nahi haan mujhe hamara hamari");

  /** @param isOurs only English and Urdu are spoken here; else the words have to look like it */
  public static String tidy (String said, boolean isOurs) {
    final List<Token> words = new ArrayList<>();
    final StringBuilder out = new StringBuilder(said.length());
    final String[] lines = said.trim().split("\\n", -1);
    for (int i = 0; i < lines.length; i++) {
      words.clear();
      for (String part : lines[i].trim().split("\\s+")) {
        if (!part.isEmpty()) {
          words.add(new Token(part));
        }
      }
      final boolean isIt = isOurs || isOurs(words);
      ums(words, isIt);
      if (isIt) {
        repeats(words);
        corrected(words);
        repeats(words);
        commands(words);
        sentences(words);
      }
      out.append(i > 0 ? "\n" : "").append(write(words));
    }
    final String text = out.toString().trim();
    for (int i = 0; i < text.length(); i++) {
      if (Character.isLetterOrDigit(text.charAt(i))) {
        return text;
      }
    }
    return said; // there was nothing else in it
  }

  /** Takes [from, to) out. What ended there may end the word before it: "it's um." is "it's." */
  private static void remove (List<Token> words, int from, int to) {
    final Token last = words.get(to - 1);
    if (Character.isUpperCase(first(words.get(from).word)) && to < words.size() && (from == 0 || words.get(from - 1).endsSentence())) {
      words.get(to).word = capital(words.get(to).word);
    }
    if (from > 0 && last.endsSentence() && !words.get(from - 1).endsSentence()) {
      words.get(from - 1).after = last.after;
    }
    words.subList(from, to).clear();
  }

  private static void ums (List<Token> words, boolean isOurs) {
    for (int i = words.size() - 1; i >= 0; i--) {
      final Token word = words.get(i);
      // (Umm Al Quwain is a place)
      if (UMS.contains(word.small) && (isOurs || !UNCLEAR_UMS.contains(word.small)) && !(word.small.equals("umm") && i < words.size() - 1 && (words.get(i + 1).small.equals("al") || words.get(i + 1).small.startsWith("al-") || words.get(i + 1).small.startsWith("ul"))) && !(word.word.length() > 1 && word.word.equals(word.word.toUpperCase(Locale.ROOT)) && !word.word.equals(word.small))) { // "UM" and "ER" are names
        remove(words, i, i + 1);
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

  /** "I want, I want to" is "I want to"; the second one stays, it is the one that goes on. */
  private static void repeats (List<Token> words) {
    for (int count = 4; count >= 1; count--) {
      for (int i = 0; i + 2 * count <= words.size(); ) {
        boolean isSmall = false, isInOneGo = true;
        for (int at = i; at < i + count; at++) {
          isSmall |= SMALL_WORDS.contains(words.get(at).small);
          isInOneGo &= !words.get(at).endsSentence() || GO_ON.contains(words.get(at).small);
        }
        if (count == 1) {
          isInOneGo &= !words.get(i).hasMark() || words.get(i).endsSentence() || STAMMERED.contains(words.get(i).small);
        } else { // "I know, I know" is meant; "I want, I want to" goes on
          isInOneGo &= i + 2 * count < words.size() && !words.get(i + 2 * count - 1).hasMark();
        }
        if (isSmall && isInOneGo && isSame(words, i, i + count, count)) {
          words.get(i + count).before = words.get(i).before;
          if (Character.isUpperCase(first(words.get(i).word))) {
            words.get(i + count).word = capital(words.get(i + count).word);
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

  private static String capital (String word) {
    return word.isEmpty() ? word : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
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

  private static void corrected (List<Token> words) {
    for (int i = 1; i < words.size(); i++) {
      final int nos = manyNos(words, i);
      int count = nos > 0 ? nos : marker(words, i, CORRECTIONS);
      final boolean isMaybe = nos > 0 || count == 0;
      if (count == 0) {
        count = marker(words, i, MAYBE_CORRECTIONS);
      }
      if (count == 0) {
        continue;
      }
      final Token before = words.get(i - 1), marker = words.get(i + count - 1);
      final boolean isTwice = marker(words, i, TWICE) == count && !before.endsSentence();
      if (marker.endsSentence()) {
        continue; // "I can't come today, sorry. Tomorrow is fine."
      }
      // "There is no wait at the airport", "I came at five, no one was there", "At five? No, at six"
      final boolean isSure = !isMaybe && before.hasMark() && marker.hasMark();
      if (isMaybe && !isTwice && nos == 0 && (!before.hasMark() || before.endsSentence() || !marker.hasMark())) {
        continue;
      }
      final int next = i + count;
      int from = -1;
      if (isSameKind(words.get(i - 1).small, words.get(next).small)) {
        from = i - 1; // "at five, no, six"
      } else if (i > 1 && next + 1 < words.size() && words.get(i - 2).small.equals(words.get(next).small) && isSameKind(words.get(i - 1).small, words.get(next + 1).small)) {
        from = i - 2; // "at five, no, at six"
      } else if (i > 1 && next + 1 < words.size() && words.get(i - 1).small.equals(words.get(next + 1).small) && isSameKind(words.get(i - 2).small, words.get(next).small)) {
        from = i - 2; // "paanch baje, nahi, chhe baje"
      } else if (isSure) {
        for (int at = i - 1; at >= Math.max(0, i - BACK) && from == -1 && (at == i - 1 || !words.get(at).endsSentence()); at--) {
          if (words.get(at).small.equals(words.get(next).small)) {
            from = at;
          }
        }
      }
      if (from == -1) {
        continue;
      }
      final Token first = words.get(from), now = words.get(next);
      if (from == 0 || words.get(from - 1).endsSentence()) {
        now.word = capital(now.word);
      } else if (!first.word.equals(first.word.toUpperCase(Locale.ROOT)) && first.word.equals(first.small) && now.small.equals(first.small)) {
        now.word = first.word; // no capital letter in the middle of a sentence
      }
      words.subList(from, next).clear();
      i = Math.max(0, from - 1);
    }
  }

  /** What is said about the text itself, where it is said by itself. */
  private static void commands (List<Token> words) {
    int start = 0;
    for (int i = 0; i < words.size(); i++) {
      if (!words.get(i).hasMark() && i < words.size() - 1) {
        continue;
      }
      final int count = i + 1 - start;
      final StringBuilder said = new StringBuilder();
      for (int at = start; at <= i && count <= 2; at++) {
        said.append(at > start ? " " : "").append(words.get(at).small);
      }
      final String command = said.toString();
      final boolean isLine = NEW_LINE.contains(command), isParagraph = NEW_PARAGRAPH.contains(command);
      if (start > 0 && (isLine || isParagraph)) {
        final Token line = new Token("");
        line.after = isLine ? "\n" : "\n\n";
        words.subList(start, i + 1).clear();
        words.add(start, line);
        final Token before = words.get(start - 1);
        if (before.after.equals(",") || before.after.equals("،")) {
          before.after = "";
        }
        i = start;
      } else if (start > 0 && SCRATCH.contains(command)) {
        int from = start - 1;
        while (from > 0 && !words.get(from - 1).endsSentence() && !words.get(from - 1).after.contains("\n")) {
          from--;
        }
        words.subList(from, i + 1).clear();
        i = from - 1;
      }
      start = i + 1;
    }
  }

  private static void sentences (List<Token> words) {
    boolean starts = true;
    for (int i = 0; i < words.size(); i++) {
      final Token word = words.get(i);
      if (word.word.equals("i")) {
        word.word = "I";
      }
      if (starts && !word.word.isEmpty()) {
        if (word.word.equals(word.small)) { // not "iPhone"
          word.word = capital(word.word);
        }
        starts = false;
      }
      if (i < words.size() - 1 && GO_ON.contains(word.small) && (word.after.equals(".") || word.after.equals("۔") || word.after.equals("..."))) {
        word.after = "";
        final Token next = words.get(i + 1);
        if ((SMALL_WORDS.contains(next.small) || GO_ON.contains(next.small) || NO_NAMES.contains(next.small)) && !next.small.equals("i") && !next.small.startsWith("i'")) {
          next.word = next.word.substring(0, 1).toLowerCase(Locale.ROOT) + next.word.substring(1);
        }
      }
      // "at 5 p.m. tomorrow", "I was thinking... maybe not"
      starts |= word.endsSentence() && word.word.indexOf('.') == -1 && !word.after.contains("...") && !word.after.contains("…") || word.after.contains("\n");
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
