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
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How this user writes, for what they dictate. Roman Urdu has no fixed spelling: "mein" is "main", "me" and "may" too, and
 * what somebody types most of the time is right for them ({@link #count}). Other words are theirs: names, and what they
 * put right in a dictated text before they sent it ({@link #fixes}). {@link #write} then writes a dictated text their way.
 * No Android classes here, so it can be tried on a computer; {@link XgramMyWords} is this in the app.
 */
public final class XgramSpelling {
  /** A word of the user's own list, the way it is to be written, and what it came out as before. */
  public static final class Entry {
    public final String text;
    public final Set<String> heard = new LinkedHashSet<>();

    public Entry (String text) {
      this.text = text;
    }
  }

  /** What was changed by hand: [heard] stood there. */
  public static final class Fix {
    public final String heard, text;
    /** A name or another special word: once is enough. Else it may have been another thought, and takes two. */
    public final boolean isSure;

    Fix (String heard, String text, boolean isSure) {
      this.heard = heard;
      this.text = text;
      this.isSure = isSure;
    }
  }

  // The text, word by word

  private static final class Token {
    /** What is around the word, and the word. */
    final String before, word, after;
    final String key;

    Token (String token) {
      int from = 0, to = token.length();
      while (from < to && !Character.isLetterOrDigit(token.charAt(from))) {
        from++;
      }
      while (to > from && !isPart(token.charAt(to - 1))) {
        to--;
      }
      before = token.substring(0, from);
      word = token.substring(from, to);
      after = token.substring(to);
      key = key(word);
    }

    /** A letter, a digit, or a mark of the letter before. */
    private static boolean isPart (char c) {
      return Character.isLetterOrDigit(c) || Character.getType(c) == Character.NON_SPACING_MARK || Character.getType(c) == Character.COMBINING_SPACING_MARK;
    }
  }

  /** Small and without spaces: two texts with the same one are the same word. "I'd" isn't "ID". */
  static String key (String word) {
    final StringBuilder key = new StringBuilder(word.length());
    for (int i = 0; i < word.length(); i++) {
      final char c = word.charAt(i);
      if (!Character.isWhitespace(c)) {
        key.append(c == '’' ? '\'' : c);
      }
    }
    return key.toString().toLowerCase(Locale.ROOT);
  }

  /** Something that can be said. */
  static boolean hasLetters (String text) {
    for (int i = 0; i < text.length(); i++) {
      if (Character.isLetterOrDigit(text.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  /** "XGram's" without its end. */
  private static String owner (String word) {
    return word.length() > 3 && (word.endsWith("'s") || word.endsWith("’s")) ? word.substring(0, word.length() - 2) : null;
  }

  private static boolean isLink (String token) {
    return token.indexOf('@') != -1 || token.indexOf('#') != -1 || token.indexOf('/') != -1 || token.indexOf('_') != -1 || token.indexOf('\\') != -1;
  }

  private static List<Token> tokens (String text) {
    final List<Token> tokens = new ArrayList<>();
    for (String token : text.trim().split("\\s+")) {
      if (!token.isEmpty()) {
        tokens.add(new Token(token));
      }
    }
    return tokens;
  }

  /** Words aren't kept apart by spaces there. */
  private static boolean hasSpaces (String text) {
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i);
      if (c >= 0x0e00 && c <= 0x0eff || c >= 0x1000 && c <= 0x109f || c >= 0x1780 && c <= 0x17ff || c >= 0x3040 && c <= 0x9fff) {
        return false;
      }
    }
    return true;
  }

  private static boolean isLatin (String word) {
    for (int i = 0; i < word.length(); i++) {
      final char c = word.charAt(i);
      if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z')) {
        return false;
      }
    }
    return !word.isEmpty();
  }

  // The user's own words

  private static final int MOST_WORDS = 4;
  private final Map<String, String> own = new HashMap<>();
  /** Everybody's, unless the user has them otherwise: "x gram". */
  private static final String[] ALWAYS = {"XGram", "TinyASR"};
  private final List<Entry> entries = new ArrayList<>();

  public synchronized void setEntries (Collection<Entry> all) {
    entries.clear();
    entries.addAll(all);
    own.clear();
    mine.clear();
    for (Entry entry : all) {
      for (String heard : entry.heard) {
        own.put(key(heard), entry.text);
      }
    }
    for (Entry entry : all) {
      final String key = key(entry.text);
      own.put(key, entry.text); // itself in the right letters: "ali", "ware house"
      if (key.length() > 2 && key.indexOf('.') == key.length() - 1) {
        own.put(key.substring(0, key.length() - 1), entry.text); // "dr" for "Dr."
      }
    }
    for (String word : ALWAYS) {
      if (!own.containsKey(key(word))) {
        own.put(key(word), word);
      }
    }
  }

  /** The most common words: two of them are no name that came apart ("no or" isn't Noor), and one isn't misheard every time. */
  private static final Set<String> COMMON = new HashSet<>(Arrays.asList((
    "a about after again all also always am an and another any are as ask at away back bad be because been before being best better between big but by call came can can't come could day did " +
    "didn't different do does doesn't doing don't done down each eight else end enough even ever every feel few find first five for four from get getting give go going good got great had half " +
    "happy hard has have having he hello help her here hey hi him his home hope hour how i i'll i'm i've if in into is isn't it it's its just keep kind know last late later least left let let's " +
    "like little long look lot love made make making man many may maybe me mean men might more morning most much must my need never new next nice night nine no not nothing now of off office ok " +
    "okay old on once one only open or other our out over own part people place please point put ready really right said same say see send seven she should show since six so some someone something " +
    "soon sorry start still stop such sure take talk tell ten than thank thanks that that's the their them then there these they they're thing things think this those thought three through time " +
    "to today together told tomorrow too try trying two under until up us use used very wait want was wasn't watch way we week well went were what what's when where which while who why will with " +
    "won't word words work working would yeah year years yes yesterday yet you you're your " +
    "eleven twelve thirteen thirty fourteen forty fifteen fifty sixteen sixty seventeen seventy eighteen eighty nineteen ninety twenty hundred thousand monday tuesday wednesday thursday friday " +
    "saturday sunday january february march april june july august september october november december morning evening tonight weekend week month").split(" ")));

  /** Said all the time, in English or Urdu. */
  private boolean isCommon (String key) {
    return COMMON.contains(key) || (urdu != null && (urdu.isUnclear(key) || urduOf(key) != null || written.containsKey(key)));
  }

  /** The user's word for [count] words from [at] and what is after them, if they have one. */
  private String ownAt (List<Token> tokens, int at, int count) {
    final Token last = tokens.get(at + count - 1);
    if (count == 1) {
      if (last.word.isEmpty()) {
        return null;
      }
      if (!last.after.isEmpty()) {
        final String whole = own.get(key(last.word + last.after)); // "C++", "dr."
        if (whole != null) {
          return whole;
        }
      }
      final String text = own.get(last.key), of = text == null ? owner(last.word) : null, owned = of != null ? own.get(key(of)) : null;
      if (owned != null && isRight(owned, key(of), tokens, at)) {
        return owned + last.word.substring(of.length()) + last.after;
      }
      return text != null && isRight(text, last.key, tokens, at) ? text + last.after : null;
    }
    final StringBuilder key = new StringBuilder();
    boolean hasCommon = false;
    for (int i = at; i < at + count; i++) {
      final Token token = tokens.get(i);
      if (token.word.isEmpty() || (i > at && !token.before.isEmpty()) || (i + 1 < at + count && !token.after.isEmpty())) {
        return null; // a comma in between
      }
      final String of = i + 1 == at + count && own.get(key + token.key) == null ? owner(token.word) : null;
      key.append(of != null ? key(of) : token.key);
      hasCommon |= isCommon(token.key);
    }
    final String text = own.get(key.toString());
    if (text == null || (hasCommon && key(text).contentEquals(key))) {
      return null; // "hi na" isn't Hina
    }
    final String of = owner(last.word);
    return text + (of != null && key.toString().endsWith(key(of)) ? last.word.substring(of.length()) : "") + last.after;
  }

  /** A common word is only another one where it is Urdu ("to" is "toh" for them), and gets no capitals ("it", IT). */
  private boolean isRight (String text, String key, List<Token> tokens, int at) {
    if (!COMMON.contains(key) && !(urdu != null && urdu.isUnclear(key))) {
      return true;
    }
    return !key(text).equals(key) && urdu != null && isUrdu(tokens, at);
  }

  // The spelling of Roman Urdu

  private XgramHindi hindi;
  private XgramUrdu urdu;
  private Set<String> english = Collections.emptySet();
  /** What a dictation writes, and how common it is. */
  private Map<String, Integer> written = Collections.emptyMap();
  /** The sounds of what a dictation writes: words that sound otherwise don't matter. */
  private final Set<String> sounds = new HashSet<>(4096);
  private final Map<String, List<String>> writtenBySound = new HashMap<>(8192), writtenByUrdu = new HashMap<>(8192);
  /** Asked for with every word that is said. */
  private final Map<String, String> soundOf = new HashMap<>(), mine = new HashMap<>();
  /** How often each was typed, and the same by sound and by the Urdu word. */
  private final Map<String, Integer> counts = new LinkedHashMap<>();
  private final Map<String, Set<String>> bySound = new HashMap<>(), byUrdu = new HashMap<>();
  /** The user doesn't want these. */
  private final Set<String> refused = new HashSet<>();

  /** "is mein" is "isme" for many: counted as one word, with its space. */
  private static final Set<String> PRONOUNS = new HashSet<>(Arrays.asList("is", "us", "in", "un", "jis", "kis", "jin", "kin", "aap", "ap", "mujh", "tujh", "hum", "tum")),
    AFTER_PRONOUNS = new HashSet<>(Arrays.asList("mein", "main", "me", "may", "mai", "ko", "ne", "se", "ke", "ka", "ki", "pe", "par"));

  public synchronized void setLists (XgramHindi hindi, XgramUrdu urdu) {
    this.hindi = hindi;
    this.urdu = urdu;
    written = new HashMap<>(8192);
    for (Map.Entry<String, Integer> entry : hindi.written().entrySet()) {
      final String word = entry.getKey();
      if (isLatin(word) && word.equals(word.toLowerCase(Locale.ROOT))) {
        written.put(word, entry.getValue());
        sounds.add(XgramHindi.sound(word));
        put(writtenBySound, XgramHindi.sound(word), word);
        final String of = urduOf(word);
        if (of != null) {
          put(writtenByUrdu, of, word);
        }
      }
    }
    for (String pronoun : PRONOUNS) {
      for (String after : AFTER_PRONOUNS) {
        sounds.add(XgramHindi.sound(pronoun + after));
      }
    }
    english = hindi.englishWords();
    index();
  }

  public synchronized boolean hasLists () {
    return urdu != null;
  }

  private static int split (String word) {
    return word.indexOf(' ');
  }

  private static void put (Map<String, List<String>> map, String key, String word) {
    List<String> words = map.get(key);
    if (words == null) {
      map.put(key, words = new ArrayList<>(2));
    }
    words.add(word);
  }

  private String soundOf (String word) {
    String sound = soundOf.get(word);
    if (sound == null) {
      if (soundOf.size() > 8000) {
        soundOf.clear();
      }
      soundOf.put(word, sound = XgramHindi.sound(split(word) == -1 ? word : word.replace(" ", "")));
    }
    return sound;
  }

  /** Typed in a hurry, and in no list, or there as another word: "ha" is "hai" far more often than "haan". */
  private static final Map<String, String> SHORT = new HashMap<>();

  static {
    for (String pair : ("ha hai|hn hain|hyn hain|hon hoon|ma main|mn mein|thek theek|tik theek|thik theek|gy gaye|gye gaye|gia gaya|gyi gayi|bta bata|btao batao|btana batana|kyon kyun|bhot bohat|tb tab|ptta pata|tmhe tumhe|tmhare tumhare|tmhara tumhara|bhe bhi|keh ke|lkn lekin|lekn lekin|magr magar|zada zyada|bai bhai|kerta karta|kerna karna|hga hoga|chlo chalo|mjhy mujhe|smjh samajh|wqt waqt|dkho dekho").split("\\|")) {
      final int space = pair.indexOf(' ');
      SHORT.put(pair.substring(0, space), pair.substring(space + 1));
    }
  }

  /** null: not in the list, or two words (this and that one are the same letters in Urdu, "is ko" and "us ko"). */
  private String urduOf (String word) {
    if (split(word) != -1) {
      return null;
    }
    final String full = SHORT.get(word);
    String found = urdu.urduOf(full != null ? full : word);
    if (found == null && word.length() > 1 && word.endsWith("y")) {
      found = urdu.urduOf(word.substring(0, word.length() - 1) + 'e'); // "mujhy", "sy"
    }
    return found != null ? found.replace(" ", "") : null;
  }

  private void index () {
    mine.clear();
    bySound.clear();
    byUrdu.clear();
    if (urdu != null) {
      for (String word : counts.keySet()) {
        index(word);
      }
    }
  }

  private void index (String word) {
    mine.clear();
    add(bySound, soundOf(word), word);
    final String of = urduOf(word);
    if (of != null) {
      add(byUrdu, of, word);
    }
  }

  private static void add (Map<String, Set<String>> map, String key, String word) {
    Set<String> words = map.get(key);
    if (words == null) {
      map.put(key, words = new LinkedHashSet<>());
    }
    words.add(word);
  }

  /** Roman Urdu and nothing else. */
  private boolean isClear (List<Token> tokens, int i) {
    if (i < 0 || i >= tokens.size() || !isLatin(tokens.get(i).word)) {
      return false;
    }
    final String word = tokens.get(i).key;
    return !urdu.isUnclear(word) && !COMMON.contains(word) && !english.contains(word) && (urduOf(word) != null || written.containsKey(word));
  }

  /** Ours too, but hardly ever meant. */
  private static final Set<String> ENGLISH_ONLY = new HashSet<>(Arrays.asList("he", "she", "the", "be", "we"));

  private static final Set<String> BEFORE_ENGLISH = new HashSet<>(Arrays.asList(("the a an my your our their his her this that these to of for i we you they he she it can will would could should " +
    "please let don't and with from no any very so not is are was").split(" ")));

  /** The word at [i] is Roman Urdu here: "main" next to "ghar" is, after "the" it isn't. */
  private boolean isUrdu (List<Token> tokens, int i) {
    if (isClear(tokens, i)) {
      return true;
    }
    final String word = tokens.get(i).key;
    if (!isLatin(tokens.get(i).word) || ENGLISH_ONLY.contains(word) || (english.contains(word) && !urdu.isUnclear(word) && !COMMON.contains(word))) {
      return false;
    }
    final boolean isEnglishToo = COMMON.contains(word) || urdu.isUnclear(word);
    final boolean before = i > 0 && tokens.get(i - 1).after.isEmpty() && isClear(tokens, i - 1), after = tokens.get(i).after.isEmpty() && isClear(tokens, i + 1);
    if (!isEnglishToo) {
      return before || after;
    }
    if (i > 0 && tokens.get(i - 1).after.isEmpty() && !before && BEFORE_ENGLISH.contains(tokens.get(i - 1).key) && !(PRONOUNS.contains(tokens.get(i - 1).key) && AFTER_PRONOUNS.contains(word))) {
      return false;
    }
    if (word.equals("to") && i > 0 && tokens.get(i - 1).after.isEmpty() && !before) {
      final String last = tokens.get(i - 1).key;
      if (COMMON.contains(last) || english.contains(last) || urduOf(last) == null) {
        return false; // "welcome to Lahore"; "hum to" is Urdu
      }
    }
    return before || after;
  }

  private boolean isCounting = true;

  /** What they typed counts. Without, only the spellings among their own words do. */
  public synchronized void setCounting (boolean isCounting) {
    if (this.isCounting != isCounting) {
      this.isCounting = isCounting;
      mine.clear();
    }
  }

  private static final int MAX_COUNTED = 1500, MAX_TOKENS = 400;

  /** Something the user typed. true: there was Roman Urdu in it. */
  public synchronized boolean count (String typed) {
    if (urdu == null || typed.length() > 1000) {
      return false;
    }
    final List<Token> tokens = tokens(typed);
    final StringBuilder full = new StringBuilder(typed.length() + 16);
    for (Token token : tokens) {
      final String of = SHORT.get(token.key);
      full.append(token.before).append(of != null ? of : token.word).append(token.after).append(' ');
    }
    if (!urdu.looksRoman(full.toString())) {
      return false;
    }
    boolean has = false;
    for (int i = 0; i < tokens.size(); i++) {
      final Token token = tokens.get(i);
      if (isLink(token.before + token.word + token.after) || token.word.length() > 14 || !isUrdu(tokens, i)) {
        continue;
      }
      if ((i > 0 && tokens.get(i - 1).key.equals(token.key)) || (i + 1 < tokens.size() && tokens.get(i + 1).key.equals(token.key))) {
        continue; // "ha ha ha"
      }
      if (i + 1 < tokens.size() && token.after.isEmpty() && PRONOUNS.contains(token.key) && AFTER_PRONOUNS.contains(tokens.get(i + 1).key)) {
        has |= count(token.key + " " + tokens.get(i + 1).key, 1);
      }
      has |= count(token.key, 1);
    }
    return has;
  }

  private boolean count (String word, int times) {
    final Integer had = counts.get(word);
    if (had == null) {
      if (counts.size() >= MAX_COUNTED || !(sounds.contains(soundOf(word)) || urduOf(word) != null)) {
        return false;
      }
      counts.put(word, times);
      index(word);
    } else {
      counts.put(word, had + times);
      mine.clear();
    }
    return true;
  }

  private int countOf (String word) {
    final Integer count = counts.get(word);
    return count != null ? count : 0;
  }

  /** They typed it a few times, and more often than ours. When it is another word of ours too, a lot more often. */
  private static final int ENOUGH = 3, ENOUGH_FOR_ANOTHER = 15, TIMES_MORE = 8;

  /** Of our words, the one [other] is most likely to be: "kya" for "kia", not "kiya". null: none that anybody would say so. */
  private String usualFor (String other) {
    final String of = urduOf(other);
    final List<String> sameSound = writtenBySound.get(soundOf(other)), sameWord = of != null ? writtenByUrdu.get(of) : null;
    String best = null;
    int most = 0;
    for (int by = 0; by < 3 && best == null; by++) { // the same word and sound, "nhi", then by the sound alone
      final List<String> same = by == 1 ? sameWord : sameSound;
      for (String word : same != null ? same : Collections.<String>emptyList()) {
        final String wordOf = urduOf(word);
        if (written.get(word) > most && (by == 2 ? of == null || wordOf == null : of != null && of.equals(wordOf))) {
          most = written.get(word);
          best = word;
        }
      }
    }
    return best;
  }

  /** How the user writes [word], one of ours or two that may be one; itself when that isn't known. */
  String mine (String word) {
    String result = mine.get(word);
    if (result == null) {
      mine.put(word, result = look(word));
    }
    return result;
  }

  /** The spelling of [word] among the user's own words: "may" there is for "mein". null: none. */
  private String said (String word) {
    final String sound = soundOf(word);
    for (Entry entry : entries) {
      if (isLatin(entry.text) && entry.text.equals(entry.text.toLowerCase(Locale.ROOT)) && soundOf(entry.text).equals(sound) && (split(word) != -1 ? writtenBySound.get(sound) == null : word.equals(usualFor(entry.text)))) {
        return entry.text;
      }
    }
    return null;
  }

  private String look (String word) {
    final String said = said(word);
    if (said != null || !isCounting) {
      return said != null ? said : word;
    }
    final String sound = soundOf(word);
    final boolean isPair = split(word) != -1;
    final Set<String> found = new LinkedHashSet<>();
    final String of = urduOf(word);
    final Set<String> same = bySound.get(sound), meant = of != null ? byUrdu.get(of) : null;
    if (same != null) {
      found.addAll(same);
    }
    if (meant != null) {
      found.addAll(meant);
    }
    final int ours = countOf(word);
    String best = word;
    int most = 0;
    for (String other : found) {
      final String otherOf = urduOf(other);
      if (other.equals(word) || refused.contains(other) || (of != null && otherOf != null && !of.equals(otherOf))) {
        continue; // "hai" and "hain" are two words
      }
      final int count = countOf(other);
      // It is another word of ours ("main", I, for "mein", in), or stands for one ("kia" for "kya", and maybe "kiya"): only
      // when they write both this way, which takes longer to know
      final boolean isUsual = isPair || word.equals(usualFor(other)), isAnother = written.containsKey(other) || split(other) != -1 || !isUsual;
      if (!isUsual && !soundOf(other).equals(sound)) {
        continue; // "tou" isn't "tu"
      }
      if (isAnother ? count < ENOUGH_FOR_ANOTHER || ours * TIMES_MORE > count : count < ENOUGH || ours >= count) {
        continue;
      }
      final int weight = isAnother ? count / 4 : count;
      if (weight > most) {
        most = weight;
        best = other;
      }
    }
    return best;
  }

  // Writing

  private static String cased (String word, String like) {
    if (word.isEmpty() || like.isEmpty() || !Character.isUpperCase(like.charAt(0)) || !word.equals(word.toLowerCase(Locale.ROOT))) {
      return word;
    }
    return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1); // a sentence begins
  }

  /** [text], which was dictated, the way this user writes. @param roman its Roman Urdu in their spelling too */
  public synchronized String write (String text, boolean roman) {
    roman &= urdu != null && (!counts.isEmpty() || !entries.isEmpty());
    if ((own.isEmpty() && !roman) || text.isEmpty() || !hasSpaces(text)) {
      return text;
    }
    final StringBuilder out = new StringBuilder(text.length() + 16);
    // Line by line and with its spaces, because only words change
    final List<Token> tokens = new ArrayList<>();
    final List<String> spaces = new ArrayList<>();
    for (int i = 0; i < text.length(); ) {
      int end = i;
      while (end < text.length() && Character.isWhitespace(text.charAt(end))) {
        end++;
      }
      spaces.add(text.substring(i, end));
      i = end;
      while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
        end++;
      }
      tokens.add(new Token(text.substring(i, end)));
      i = end;
    }
    for (int i = 0; i < tokens.size(); ) {
      final Token token = tokens.get(i);
      out.append(spaces.get(i));
      if (token.word.isEmpty() || isLink(token.before + token.word + token.after)) {
        out.append(token.before).append(token.word).append(token.after);
        i++;
        continue;
      }
      int took = 0;
      for (int count = Math.min(MOST_WORDS, tokens.size() - i); count > 0 && took == 0; count--) {
        final String mine = ownAt(tokens, i, count);
        if (mine != null) {
          out.append(token.before).append(cased(mine, token.word)); // with what is after it
          took = count;
        }
      }
      if (took == 0 && roman && isUrdu(tokens, i)) {
        final Token next = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
        if (next != null && token.after.isEmpty() && next.before.isEmpty() && PRONOUNS.contains(token.key) && AFTER_PRONOUNS.contains(next.key)) {
          final String both = token.key + " " + next.key, mine = mine(both);
          if (!mine.equals(both) && split(mine) == -1) {
            out.append(token.before).append(cased(mine, token.word)).append(next.after);
            took = 2;
          }
        }
        if (took == 0) {
          final String mine = written.containsKey(token.key) ? mine(token.key) : token.key;
          out.append(token.before).append(mine.equals(token.key) ? token.word : cased(mine, token.word)).append(token.after);
          took = 1;
        }
      }
      if (took == 0) {
        out.append(token.before).append(token.word).append(token.after);
        took = 1;
      }
      i += took;
    }
    return out.toString();
  }

  /** A word of Roman Urdu in small letters: said all the time, and not to be listened for. */
  synchronized boolean isOurs (String word) {
    return urdu != null && isLatin(word) && word.equals(word.toLowerCase(Locale.ROOT)) && (sounds.contains(soundOf(word)) || urduOf(word) != null);
  }

  // What they put right

  /** How much of [dictated] is in [sent], 0: that is something else. */
  public synchronized float likeness (String dictated, String sent) {
    final List<Token> a = tokens(dictated), b = tokens(sent);
    if (a.isEmpty() || b.isEmpty()) {
      return 0f;
    }
    final List<String> left = new ArrayList<>(b.size());
    for (Token token : b) {
      left.add(token.key);
    }
    int same = 0;
    for (Token token : a) {
      if (left.remove(token.key)) {
        same++;
      }
    }
    if (same * 2 >= a.size() && same * 4 >= b.size()) {
      return (float) same / a.size();
    }
    if (a.size() <= 3 && b.size() <= 3) {
      for (Fix fix : fixes(dictated, sent, Collections.emptySet())) { // "XPRAM"
        if (fix.isSure) {
          return .1f;
        }
      }
    }
    return 0f;
  }

  /** [sent] was [dictated] before the user worked on it. @param names words that are names, small letters */
  public synchronized List<Fix> fixes (String dictated, String sent, Set<String> names) {
    if (dictated.equals(sent) || !hasSpaces(dictated) || !hasSpaces(sent)) {
      return Collections.emptyList();
    }
    final List<Token> a = tokens(dictated), b = tokens(sent);
    if (a.isEmpty() || b.isEmpty() || a.size() > MAX_TOKENS || b.size() > MAX_TOKENS) {
      return Collections.emptyList();
    }
    final int[][] same = new int[a.size() + 1][b.size() + 1];
    for (int i = a.size() - 1; i >= 0; i--) {
      for (int j = b.size() - 1; j >= 0; j--) {
        same[i][j] = a.get(i).key.equals(b.get(j).key) ? same[i + 1][j + 1] + 1 : Math.max(same[i + 1][j], same[i][j + 1]);
      }
    }
    if (same[0][0] * 2 < a.size() && a.size() > 3) {
      return Collections.emptyList(); // written anew
    }
    final List<Fix> found = new ArrayList<>();
    isKnown = XgramTidyRules.isOurs(sent);
    int i = 0, j = 0;
    while (i < a.size() || j < b.size()) {
      if (i < a.size() && j < b.size() && a.get(i).key.equals(b.get(j).key)) {
        final String was = a.get(i).word, is = b.get(j).word;
        if (!was.equals(is)) { // the letters only
          if (was.equals(own.get(key(was))) && !isSpecial(is, Collections.emptySet())) {
            found.add(new Fix(was, is, false)); // ours were wrong
          } else if (isSpecial(is, Collections.emptySet()) && !isCommon(key(is))) {
            found.add(new Fix(was, is, true)); // "xgram"
          }
        }
        i++;
        j++;
        continue;
      }
      final int fromA = i, fromB = j;
      while ((i < a.size() || j < b.size()) && !(i < a.size() && j < b.size() && a.get(i).key.equals(b.get(j).key))) {
        if (j >= b.size() || (i < a.size() && same[i + 1][j] >= same[i][j + 1])) {
          i++;
        } else {
          j++;
        }
      }
      changed(a.subList(fromA, i), b.subList(fromB, j), names, fromB == 0 || b.get(fromB - 1).after.matches(".*[.?!…۔؟।].*"), found);
    }
    return found;
  }

  /** A capital inside, only capitals, letters with digits, or a name they know: nobody writes that by the way. */
  private static boolean isSpecial (String word, Set<String> names) {
    boolean hasLetter = false, hasDigit = false, hasInner = false;
    for (int i = 0; i < word.length(); i++) {
      final char c = word.charAt(i);
      hasLetter |= Character.isLetter(c);
      hasDigit |= Character.isDigit(c);
      hasInner |= i > 0 && Character.isUpperCase(c);
    }
    return hasInner || (hasLetter && hasDigit) || names.contains(word.toLowerCase(Locale.ROOT));
  }

  /** English or Urdu, of which there are lists of the usual words. */
  private boolean isKnown;

  /** The words in it, as {@link #key} has them. */
  static Set<String> keysOf (String text) {
    final Set<String> keys = new HashSet<>();
    for (Token token : tokens(text)) {
      keys.add(token.key);
    }
    return keys;
  }

  /** In a language without a list the short words are the usual ones: "haben", "eve". */
  private static final int SHORT_WORD = 6;

  /** In a language without a list: "einen" and "einem" are both right, "красный" and "красная" too. */
  private static boolean isOtherEnding (String a, String b) {
    int same = 0;
    while (same < a.length() && same < b.length() && a.charAt(same) == b.charAt(same)) {
      same++;
    }
    return same >= Math.max(a.length(), b.length()) - 2;
  }

  /** @param isStart a sentence begins here */
  private void changed (List<Token> a, List<Token> b, Set<String> names, boolean isStart, List<Fix> found) {
    if (a.isEmpty() || b.isEmpty() || a.size() > MOST_WORDS || b.size() > 3) {
      return;
    }
    if (a.size() == b.size() && a.size() > 1) { // word by word, when each is like its own
      boolean areAlike = true;
      for (int i = 0; i < a.size(); i++) {
        areAlike &= areAlike(a.get(i).key, b.get(i).key, .5f);
      }
      if (areAlike) {
        for (int i = 0; i < a.size(); i++) {
          changed(a.subList(i, i + 1), b.subList(i, i + 1), names, isStart && i == 0, found);
        }
        return;
      }
    }
    final StringBuilder heard = new StringBuilder(), text = new StringBuilder();
    boolean isSpecial = false;
    for (int i = 0; i < a.size(); i++) {
      if (a.get(i).word.isEmpty() || isLink(a.get(i).word) || (i + 1 < a.size() && !a.get(i).after.isEmpty())) {
        return;
      }
      heard.append(i > 0 ? " " : "").append(a.get(i).word);
    }
    for (int i = 0; i < b.size(); i++) {
      final Token token = b.get(i);
      if (token.word.isEmpty() || isLink(token.before + token.word + token.after) || (i + 1 < b.size() && !token.after.isEmpty())) {
        return;
      }
      isSpecial |= isSpecial(token.word, names);
      text.append(i > 0 ? " " : "").append(token.word);
    }
    String was = heard.toString(), is = text.toString();
    if (owner(was) != null && owner(is) != null) {
      was = owner(was);
      is = owner(is);
    }
    final String wasKey = key(was), isKey = key(is);
    for (Entry entry : entries) {
      if (key(entry.text).equals(wasKey)) {
        for (String before : entry.heard) {
          if (key(before).equals(isKey)) {
            found.add(new Fix(was, is, false)); // back to what was said: ours was wrong
            return;
          }
        }
      }
    }
    if (wasKey.isEmpty() || isKey.isEmpty() || (!wasKey.equals(isKey) && !(areAlike(wasKey, isKey, isSpecial ? .55f : .3f) && (isSpecial || firstSound(wasKey) == firstSound(isKey))))) {
      return; // another word, not a better one
    }
    if (!wasKey.replaceAll("\\D", "").equals(isKey.replaceAll("\\D", ""))) {
      return; // another time, day or price
    }
    if (a.size() == 1) {
      // A word that is right in other sentences stays: "to" isn't "two" every time, "sab" isn't Saba, "karta" isn't "karti".
      // Only another spelling of the same Urdu word is learned, and "main" isn't one of "mein"
      final boolean isUrdu = urdu != null && isLatin(was) && isLatin(is) && (written.containsKey(wasKey) || urduOf(wasKey) != null);
      if (isUrdu) {
        final String wasOf = urduOf(wasKey), isOf = urduOf(isKey);
        if ((written.containsKey(isKey) && !isSpecial) || b.size() > 1 || !(wasOf != null && isOf != null ? wasOf.equals(isOf) : XgramHindi.sound(wasKey).equals(XgramHindi.sound(isKey)))) {
          return;
        }
      } else if (isCommon(wasKey) || (!isSpecial && ((isLatin(is) && stem(wasKey).equals(stem(isKey))) || (!isKnown && (wasKey.length() < SHORT_WORD || isOtherEnding(wasKey, isKey)))))) {
        return; // "walks", "walked"
      }
    } else {
      boolean areCommon = true;
      for (Token token : a) {
        areCommon &= isCommon(token.key);
      }
      final boolean isPair = a.size() == 2 && b.size() == 1 && PRONOUNS.contains(a.get(0).key) && AFTER_PRONOUNS.contains(a.get(1).key);
      if (areCommon && !(isPair && XgramHindi.sound(wasKey).equals(XgramHindi.sound(isKey)))) {
        return; // "call me" is no name
      }
    }
    // Small at the start of a sentence as in the middle of it
    final boolean isPlain = isStart && !isSpecial && !names.contains(is.toLowerCase(Locale.ROOT)) && Character.isUpperCase(is.charAt(0)) && Character.isUpperCase(was.charAt(0));
    found.add(new Fix(was, isPlain ? is.substring(0, 1).toLowerCase(Locale.ROOT) + is.substring(1) : is, isSpecial));
  }

  private static char firstSound (String word) {
    return isLatin(word) ? XgramHindi.sound(word).charAt(0) : word.charAt(0);
  }

  private static String stem (String word) {
    return word.length() > 4 ? word.replaceAll("(ing|ed|es|er|ly|s|d|e)$", "") : word;
  }

  /** They sound about the same: at most [part] of the letters differ, and they begin alike. */
  private static boolean areAlike (String a, String b, float part) {
    final String x = isLatin(a) ? XgramHindi.sound(a) : a, y = isLatin(b) ? XgramHindi.sound(b) : b;
    if (x.isEmpty() || y.isEmpty()) {
      return false;
    }
    int[] row = new int[y.length() + 1];
    for (int j = 0; j < row.length; j++) {
      row[j] = j;
    }
    for (int i = 1; i <= x.length(); i++) {
      final int[] next = new int[row.length];
      next[0] = i;
      for (int j = 1; j < row.length; j++) {
        next[j] = Math.min(Math.min(next[j - 1], row[j]) + 1, row[j - 1] + (x.charAt(i - 1) == y.charAt(j - 1) ? 0 : 1));
      }
      row = next;
    }
    return row[y.length()] <= part * Math.max(x.length(), y.length());
  }

  // For the page, and to keep it

  /** The spellings that differ from ours, the ones typed most first: theirs, ours. */
  public synchronized List<String[]> learned () {
    if (urdu == null || counts.isEmpty()) {
      return Collections.emptyList();
    }
    final Map<String, String> found = new LinkedHashMap<>();
    final List<String> ours = new ArrayList<>(written.keySet());
    for (String pronoun : PRONOUNS) {
      for (String after : new String[] {"mein", "ko", "ne", "se", "ke", "ka", "ki", "pe", "par"}) {
        ours.add(pronoun + " " + after);
      }
    }
    Collections.sort(ours);
    for (String word : ours) {
      final String mine = mine(word);
      if (!mine.equals(word) && (split(word) == -1 || split(mine) == -1) && said(word) == null) {
        final String had = found.get(mine);
        found.put(mine, had == null ? word : had + ", " + word);
      }
    }
    final List<String[]> list = new ArrayList<>();
    for (Map.Entry<String, String> entry : found.entrySet()) {
      list.add(new String[] {entry.getKey(), entry.getValue()});
    }
    Collections.sort(list, (x, y) -> Integer.compare(countOf(y[0]), countOf(x[0])));
    return list;
  }

  /** Not this one anymore, or again. */
  public synchronized void refuse (String spelling, boolean refuse) {
    if (refuse) {
      refused.add(spelling);
    } else {
      refused.remove(spelling);
    }
    mine.clear();
  }

  /** Everything typed is about to be read again. What is refused stays so. */
  public synchronized void startCounts () {
    counts.clear();
    index();
  }

  public synchronized void forgetCounts () {
    counts.clear();
    refused.clear();
    index();
  }

  /** "mein:12 is_mein:3 -may": how often, and what is refused. */
  public synchronized String save () {
    final StringBuilder saved = new StringBuilder(counts.size() * 9);
    for (Map.Entry<String, Integer> entry : counts.entrySet()) {
      saved.append(saved.length() > 0 ? " " : "").append(entry.getKey().replace(' ', '_')).append(':').append(entry.getValue());
    }
    for (String word : refused) {
      saved.append(saved.length() > 0 ? " " : "").append('-').append(word.replace(' ', '_'));
    }
    return saved.toString();
  }

  public synchronized void load (String saved) {
    counts.clear();
    refused.clear();
    for (String part : saved.split(" ")) {
      final int at = part.indexOf(':');
      if (part.startsWith("-")) {
        refused.add(part.substring(1).replace('_', ' '));
      } else if (at > 0 && at + 1 < part.length() && part.length() - at < 9 && part.substring(at + 1).matches("[0-9]+")) {
        counts.put(part.substring(0, at).replace('_', ' '), Integer.parseInt(part.substring(at + 1)));
      }
    }
    index();
  }
}
