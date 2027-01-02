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

import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramSnackbar;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

/**
 * Voice to text › My words: {@link XgramSpelling} in the app. The user's own words, which a dictation writes the way they
 * are here and TinyASR listens for; and, with Learn how I write, how they spell Roman Urdu in what they type, and what they
 * put right in a dictated text before they send it. All of it stays on this phone (and in their own backup).
 */
public final class XgramMyWords {
  private XgramMyWords () { }

  private static final XgramSpelling spelling = new XgramSpelling();

  // The words. Main thread, but for hints()

  private static final class Word {
    final String text;
    /** The user wrote it down; else it was learned. */
    final boolean isAdded;
    final List<String> heard = new ArrayList<>();

    Word (String text, boolean isAdded) {
      this.text = text;
      this.isAdded = isAdded;
    }
  }

  private static @Nullable List<Word> words;

  private static synchronized List<Word> all () {
    if (words == null) {
      words = new ArrayList<>();
      for (String line : Settings.instance().getString(XgramSettings.KEY_MY_WORDS, "").split("\n")) {
        final String[] parts = line.split("\t");
        if (parts.length >= 2 && XgramSpelling.hasLetters(parts[0])) {
          final Word word = new Word(parts[0], parts[1].equals("+"));
          for (int i = 2; i < parts.length; i++) {
            word.heard.add(parts[i]);
          }
          words.add(word);
        }
      }
      use();
    }
    return words;
  }

  private static void use () {
    final List<XgramSpelling.Entry> entries = new ArrayList<>();
    for (Word word : words) {
      final XgramSpelling.Entry entry = new XgramSpelling.Entry(word.text);
      entry.heard.addAll(word.heard);
      entries.add(entry);
    }
    spelling.setEntries(entries);
  }

  private static synchronized void save () {
    final StringBuilder saved = new StringBuilder();
    for (Word word : all()) {
      saved.append(saved.length() > 0 ? "\n" : "").append(word.text).append('\t').append(word.isAdded ? '+' : '-');
      for (String heard : word.heard) {
        saved.append('\t').append(heard);
      }
    }
    Settings.instance().putString(XgramSettings.KEY_MY_WORDS, saved.toString());
    use();
  }

  private static @Nullable Word find (String text) {
    for (Word word : all()) {
      if (XgramSpelling.key(word.text).equals(XgramSpelling.key(text))) {
        return word;
      }
    }
    return null;
  }

  private static final int MAX_WORDS = 300, MAX_LENGTH = 40;

  /** The newest first, as they are to be written. */
  public static synchronized List<String> words () {
    final List<String> list = new ArrayList<>();
    for (Word word : all()) {
      list.add(0, word.text);
    }
    return list;
  }

  /** What it came out as before, for the row; null: nothing yet. */
  public static synchronized @Nullable String heardFor (String text) {
    final Word word = find(text);
    return word != null && !word.heard.isEmpty() ? TextUtils.join(", ", word.heard) : null;
  }

  private static String clean (String text) {
    final String word = text.replaceAll("[\\s|]+", " ").trim();
    return word.length() > MAX_LENGTH ? word.substring(0, MAX_LENGTH).trim() : word;
  }

  /** false: nothing to add, or it is there. */
  public static synchronized boolean add (String typed) {
    final String text = clean(typed);
    if (!XgramSpelling.hasLetters(text) || all().size() >= MAX_WORDS) {
      return false;
    }
    return put(text, find(text), true);
  }

  /** The same word in other letters, or another one: what it was heard as stays with it. */
  public static synchronized void change (String text, String typed) {
    final Word was = find(text);
    final String now = clean(typed);
    if (was != null && !XgramSpelling.hasLetters(now)) {
      remove(text);
    } else if (was != null && !was.text.equals(now)) {
      final Word other = find(now);
      if (other != null && other != was) {
        all().remove(other);
      }
      put(now, was, true);
    }
  }

  private static boolean put (String text, @Nullable Word instead, boolean isAdded) {
    if (instead != null && instead.text.equals(text) && instead.isAdded == isAdded) {
      return false;
    }
    final Word word = new Word(text, isAdded);
    final int at = instead != null ? all().indexOf(instead) : -1;
    if (instead != null) {
      word.heard.addAll(instead.heard);
    }
    if (at != -1) {
      all().set(at, word);
    } else {
      all().add(word);
    }
    save();
    return true;
  }

  /** @return brings it back */
  public static synchronized Runnable remove (String text) {
    final Word word = find(text);
    final int at = word != null ? all().indexOf(word) : -1;
    if (at != -1) {
      all().remove(at);
      save();
    }
    return () -> {
      synchronized (XgramMyWords.class) {
        if (at != -1 && find(text) == null) {
          all().add(Math.min(at, all().size()), word);
          save();
        }
      }
    };
  }

  /** For the row that opens the page. */
  public static String summary () {
    final List<String> list = words();
    return list.isEmpty() ? Lang.getString(R.string.XgramMyWordsSub) : TextUtils.join(", ", list.subList(0, Math.min(8, list.size())));
  }

  private static final int MAX_HINTS = 60;

  /** What TinyASR listens for: names and other words that aren't in every sentence. From its own thread. */
  static List<String> hints () {
    final List<String> hints = new ArrayList<>();
    for (String word : words()) {
      if (hints.size() < MAX_HINTS && word.length() >= 3 && !spelling.isOurs(word)) {
        hints.add(word);
      }
    }
    return hints;
  }

  /** The settings came from a backup, or are gone. */
  public static synchronized void reload () {
    words = null;
    all();
    pending = null;
    spelling.load(Settings.instance().getString(XgramSettings.KEY_SPELLING, ""));
  }

  // The spelling of Roman Urdu

  private static boolean isLoading, isReading;
  /** Pages that are open. Main thread. */
  private static final List<Runnable> waiting = new ArrayList<>();

  private static void tellWaiting () {
    final List<Runnable> all = new ArrayList<>(waiting);
    if (!isReading) { // else there is more to come
      waiting.clear();
    }
    for (Runnable one : all) {
      one.run();
    }
  }

  private static boolean learns () {
    return XgramSettings.instance().learnWords();
  }

  private static boolean spells () {
    return learns() && XgramSettings.instance().writeLatin();
  }

  /** Main thread. A chat opens: the lists are there before something is dictated. */
  public static void prepare () {
    all();
    if (XgramSettings.instance().writeLatin() && !spelling.hasLists() && !isLoading) {
      isLoading = true;
      Background.instance().post(() -> {
        load();
        UI.post(() -> {
          isLoading = false;
          tellWaiting();
        });
      });
    }
  }

  /** Main thread. The lists, and once what the user typed before; [onReady] is called when there is more to show. */
  public static void prepare (Tdlib tdlib, @Nullable Runnable onReady) {
    prepare();
    final boolean isToRead = spells() && !isReading && found() == null;
    if (onReady != null && (isLoading || isReading || isToRead)) {
      waiting.add(onReady);
    }
    if (isToRead) {
      isReading = true;
      readAt = readOf = 0;
      Background.instance().post(() -> {
        load();
        UI.post(() -> {
          if (spelling.hasLists()) {
            readTyped(tdlib);
          } else {
            isReading = false;
            tellWaiting();
          }
        });
      });
    }
  }

  /** Main thread. Older messages once more: what was typed since, or it found too little. */
  public static void lookAgain (Tdlib tdlib, @Nullable Runnable onReady) {
    if (!isReading) {
      Settings.instance().remove(XgramSettings.KEY_SPELLING_FOUND);
    }
    prepare(tdlib, onReady);
  }

  /** The chat it is at and how many there are, both 0 before the first one; null: it isn't looking. Main thread. */
  public static @Nullable int[] looking () {
    return isReading ? new int[] {readAt, readOf} : null;
  }

  /** What it looked at: the user's messages, and those with Roman Urdu. null: not yet. */
  public static @Nullable int[] found () {
    final String found = Settings.instance().getString(XgramSettings.KEY_SPELLING_FOUND, "");
    final int space = found.indexOf(' ');
    try {
      return space > 0 ? new int[] {Integer.parseInt(found.substring(0, space)), Integer.parseInt(found.substring(space + 1))} : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /** In the background: a tenth of a second. */
  private static void load () {
    if (!spelling.hasLists()) {
      try {
        spelling.load(Settings.instance().getString(XgramSettings.KEY_SPELLING, ""));
        spelling.setLists(new XgramHindi(asset("xgram_hindi.txt")), new XgramUrdu(asset("xgram_roman_urdu.txt")));
      } catch (Throwable t) {
        Log.w("XGram: the words of Roman Urdu can't be read", t);
      }
    }
  }

  private static InputStreamReader asset (String name) throws java.io.IOException {
    return new InputStreamReader(AppContext.get().getAssets().open(name), StandardCharsets.UTF_8);
  }

  private static void saveCounts () {
    Settings.instance().putString(XgramSettings.KEY_SPELLING, spelling.save());
  }

  private static final int READ_CHATS = 40, READ_MESSAGES = 100, READ_PAGES = 4, READ_GROUP_PAGES = 2;
  private static int readAt, readOf; // main thread
  private static int readMine, readRoman; // in the background

  /** How they wrote in the newest chats and groups, so it knows from the first dictation on. Not in secret chats. */
  private static void readTyped (Tdlib tdlib) {
    final List<Long> chats = new ArrayList<>();
    tdlib.chatList(new TdApi.ChatListMain()).iterate(chat -> {
      final boolean isPrivate = chat.type.getConstructor() == TdApi.ChatTypePrivate.CONSTRUCTOR;
      if (chats.size() < READ_CHATS && (isPrivate ? !tdlib.isBotChat(chat) && !tdlib.isServiceNotificationsChat(chat.id) : isGroup(chat))) {
        chats.add(chat.id);
      }
    }, READ_CHATS * 6, more -> { });
    if (chats.isEmpty()) { // the chats aren't there yet: another time
      isReading = false;
      tellWaiting();
      return;
    }
    readOf = chats.size();
    Background.instance().post(() -> {
      readMine = readRoman = 0;
      spelling.startCounts();
    });
    readNext(tdlib, chats.iterator());
  }

  private static void readNext (Tdlib tdlib, Iterator<Long> chats) {
    if (chats.hasNext()) {
      readAt++;
      tellWaiting();
      readChat(tdlib, chats.next(), 0, 0, chats);
      return;
    }
    Background.instance().post(() -> {
      if (readMine > 0) {
        saveCounts();
      } else { // nothing came, maybe there was no connection: what it knew before stays
        spelling.load(Settings.instance().getString(XgramSettings.KEY_SPELLING, ""));
      }
      final int mine = readMine, roman = readRoman;
      android.util.Log.i("XGramVoice", "my words: looked at " + mine + " messages, " + roman + " with Roman Urdu, " + spelling.learned().size() + " spellings");
      UI.post(() -> {
        isReading = false;
        if (mine > 0) { // else another time, maybe there was no connection
          Settings.instance().putString(XgramSettings.KEY_SPELLING_FOUND, mine + " " + roman);
        }
        tellWaiting();
      });
    });
  }

  private static boolean isGroup (TdApi.Chat chat) {
    return chat.type.getConstructor() == TdApi.ChatTypeBasicGroup.CONSTRUCTOR ||
      (chat.type.getConstructor() == TdApi.ChatTypeSupergroup.CONSTRUCTOR && !((TdApi.ChatTypeSupergroup) chat.type).isChannel);
  }

  /** Page by page: the first one often has only the newest message. In a group only the user's own messages are asked for. */
  private static void readChat (Tdlib tdlib, long chatId, long from, int page, Iterator<Long> chats) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    final boolean isGroup = chat != null && isGroup(chat);
    final TdApi.Function<?> request = isGroup ?
      new TdApi.SearchChatMessages(chatId, null, "", new TdApi.MessageSenderUser(tdlib.myUserId()), from, 0, READ_MESSAGES, null) :
      new TdApi.GetChatHistory(chatId, from, 0, READ_MESSAGES, false);
    tdlib.client().send(request, result -> {
      TdApi.Message[] found = new TdApi.Message[0];
      long last = 0;
      if (result.getConstructor() == TdApi.Messages.CONSTRUCTOR) {
        found = ((TdApi.Messages) result).messages;
        for (TdApi.Message message : found) {
          last = message != null ? message.id : last;
        }
      } else if (result.getConstructor() == TdApi.FoundChatMessages.CONSTRUCTOR) {
        found = ((TdApi.FoundChatMessages) result).messages;
        last = ((TdApi.FoundChatMessages) result).nextFromMessageId;
      }
      final TdApi.Message[] messages = found;
      final long next = last;
      Background.instance().post(() -> {
        for (TdApi.Message message : messages) {
          if (message != null && message.isOutgoing && message.forwardInfo == null && message.viaBotUserId == 0 && message.content.getConstructor() == TdApi.MessageText.CONSTRUCTOR) {
            readMine++;
            if (spelling.count(((TdApi.MessageText) message.content).text.text)) {
              readRoman++;
            }
          }
        }
      });
      UI.post(() -> {
        if (next != 0 && next != from && (isGroup ? page + 1 < READ_GROUP_PAGES : page + 1 < READ_PAGES && messages.length < READ_MESSAGES / 2)) {
          readChat(tdlib, chatId, next, page + 1, chats);
        } else {
          readNext(tdlib, chats);
        }
      });
    });
  }

  /** The spellings that differ from the usual ones: theirs, and what it is instead of. */
  public static List<String[]> learned () {
    spelling.setCounting(learns());
    return spells() && !isReading ? spelling.learned() : Collections.emptyList(); // all at once when it is done
  }

  /** @return takes it again */
  public static Runnable refuse (String theirs) {
    spelling.refuse(theirs, true);
    saveCounts();
    return () -> {
      spelling.refuse(theirs, false);
      saveCounts();
    };
  }

  /** Words were put right in what was dictated. */
  public static synchronized boolean hasFixes () {
    for (Word word : all()) {
      if (!word.isAdded || !word.heard.isEmpty()) {
        return true;
      }
    }
    return false;
  }

  /** The words they added stay. */
  public static synchronized void forget () {
    for (int i = all().size() - 1; i >= 0; i--) {
      final Word word = all().get(i);
      word.heard.clear();
      if (!word.isAdded) {
        all().remove(i);
      }
    }
    save();
    pending().clear();
    savePending();
    spelling.forgetCounts();
    saveCounts();
    Settings.instance().putString(XgramSettings.KEY_SPELLING_FOUND, "0 0"); // not by itself again
  }

  // A dictation

  /** A dictated text the way the user writes. Main thread, with every word that comes. */
  public static String write (String text) {
    all();
    spelling.setCounting(learns());
    return spelling.write(text, XgramSettings.instance().writeLatin());
  }

  /** One dictation: what stood in the message box when it was over, as it was said and tidied up. What is sent then is held against it. */
  private static final class Dictated {
    final Set<String> texts = new java.util.LinkedHashSet<>();
    /** With Undo send it may come back for a moment. */
    long sentAt;
    String sent;
  }

  private static final List<Dictated> dictated = new ArrayList<>(); // the newest last. Main thread
  private static final int MAX_DICTATED = 6;
  private static final long KEEP_SENT_MS = 60_000;

  private static void dropSent () {
    final long now = SystemClock.elapsedRealtime();
    dictated.removeIf(one -> one.sentAt != 0 && now - one.sentAt > KEEP_SENT_MS);
  }

  /** Not from secret chats. Main thread. */
  public static void onDictated (String... texts) {
    dropSent();
    Dictated of = null;
    for (Dictated one : dictated) {
      for (String text : texts) {
        if (one.sentAt == 0 && one.texts.contains(text)) {
          of = one;
        }
      }
    }
    if (of == null) {
      of = new Dictated();
    }
    for (String text : texts) {
      if (!text.trim().isEmpty()) {
        of.texts.add(text);
      }
    }
    dictated.remove(of);
    if (!of.texts.isEmpty()) {
      dictated.add(of);
    }
    if (dictated.size() > MAX_DICTATED) {
      dictated.remove(0);
    }
  }

  /** Text from the message box is sent. Main thread. */
  public static void onSent (Tdlib tdlib, String text) {
    if (text.trim().isEmpty() || !learns()) {
      return;
    }
    dropSent();
    stayed(text);
    final Map<String, Dictated> before = new LinkedHashMap<>(); // the newest first
    for (int i = dictated.size() - 1; i >= 0; i--) {
      final Dictated one = dictated.get(i);
      if (text.equals(one.sent)) {
        return; // the same once more, after a question
      }
      for (String said : one.texts) {
        before.putIfAbsent(said, one);
      }
    }
    final boolean counts = spells();
    if (before.isEmpty() && !counts) {
      return;
    }
    Background.instance().post(() -> {
      String was = null;
      float most = 0f;
      for (String one : before.keySet()) {
        final float same = one.equals(text) ? 2f : spelling.likeness(one, text);
        if (same > most) {
          most = same;
          was = one;
        }
      }
      if (was == null) {
        if (counts) {
          load();
          if (spelling.count(text)) {
            saveCounts();
          }
        }
        return;
      }
      final String from = was;
      final List<XgramSpelling.Fix> fixes;
      if (from.equals(text)) {
        fixes = Collections.emptyList();
      } else {
        final Set<String> names = new HashSet<>();
        for (String name : XgramTinySpeech.names(tdlib)) {
          names.add(name.toLowerCase(Locale.ROOT));
        }
        fixes = spelling.fixes(from, text, names);
      }
      UI.post(() -> {
        final Dictated of = before.get(from);
        of.sentAt = SystemClock.elapsedRealtime();
        of.sent = text;
        learn(fixes, text);
      });
    });
  }

  /** In a language without a list of its usual words: one that is sent as it was is right, so it isn't the one to be put right. */
  private static synchronized void stayed (String text) {
    if (!pending().isEmpty() && !XgramTidyRules.isOurs(text)) {
      final Set<String> words = XgramSpelling.keysOf(text);
      if (pending().removeIf(line -> words.contains(line.substring(0, line.indexOf('\t'))))) {
        savePending();
      }
    }
  }

  /** What was put right once: "heard, tab, text". The second time it is learned. */
  private static @Nullable Set<String> pending;
  private static final int MAX_PENDING = 60;

  private static Set<String> pending () {
    if (pending == null) {
      pending = Collections.newSetFromMap(new LinkedHashMap<>());
      for (String line : Settings.instance().getString(XgramSettings.KEY_FIXES, "").split("\n")) {
        if (line.indexOf('\t') > 0) {
          pending.add(line);
        }
      }
    }
    return pending;
  }

  private static void savePending () {
    Settings.instance().putString(XgramSettings.KEY_FIXES, TextUtils.join("\n", pending()));
  }

  private static synchronized void learn (List<XgramSpelling.Fix> fixes, String sent) {
    final Set<String> stayed = fixes.isEmpty() ? Collections.emptySet() : XgramSpelling.keysOf(sent);
    final List<XgramSpelling.Fix> learned = new ArrayList<>();
    all();
    final String before = Settings.instance().getString(XgramSettings.KEY_MY_WORDS, "");
    for (XgramSpelling.Fix fix : fixes) {
      if (fix.text.length() > MAX_LENGTH || fix.heard.length() > MAX_LENGTH * 2) {
        continue;
      }
      // Changed back: what was learned isn't always right
      final Word wrong = find(fix.heard);
      if (XgramSpelling.key(fix.heard).equals(XgramSpelling.key(fix.text)) && !fix.isSure) {
        if (wrong != null && !wrong.isAdded) {
          all().remove(wrong);
          save();
        }
        continue;
      }
      if (wrong != null && wrong.heard.removeIf(heard -> XgramSpelling.key(heard).equals(XgramSpelling.key(fix.text)))) {
        if (wrong.heard.isEmpty() && !wrong.isAdded) {
          all().remove(wrong);
        }
        save();
        continue;
      }
      if (!fix.isSure && stayed.contains(XgramSpelling.key(fix.heard))) {
        continue; // it is right somewhere else in the same text
      }
      final String key = XgramSpelling.key(fix.heard) + '\t' + fix.text;
      if (!fix.isSure && find(fix.text) == null && pending().add(key)) {
        while (pending().size() > MAX_PENDING) {
          final Iterator<String> first = pending().iterator();
          first.next();
          first.remove();
        }
        savePending();
        continue;
      }
      if (pending().remove(key)) {
        savePending();
      }
      if (remember(fix)) {
        learned.add(fix);
      }
    }
    if (!learned.isEmpty()) {
      final XgramSpelling.Fix last = learned.get(learned.size() - 1);
      final String text = Lang.getString(R.string.XgramMyWordsRemembered, last.text, last.heard);
      final boolean isShown = XgramSnackbar.showUndo(text, () -> {
        synchronized (XgramMyWords.class) {
          Settings.instance().putString(XgramSettings.KEY_MY_WORDS, before);
          words = null;
          all();
        }
      });
      if (!isShown) { // the classic design
        UI.showToast(text, android.widget.Toast.LENGTH_SHORT);
      }
    }
  }

  private static boolean remember (XgramSpelling.Fix fix) {
    Word word = find(fix.text);
    if (word == null) {
      if (all().size() >= MAX_WORDS) {
        return false;
      }
      all().add(word = new Word(fix.text, false));
    } else if (fix.isSure && !word.text.equals(fix.text)) { // in other letters: "Xgram"
      put(fix.text, word, word.isAdded);
      word = find(fix.text);
    }
    final String heard = XgramSpelling.key(fix.heard);
    if (!heard.equals(XgramSpelling.key(word.text))) {
      for (Word other : all()) { // it stands for one word only
        other.heard.removeIf(one -> XgramSpelling.key(one).equals(heard));
      }
      word.heard.add(fix.heard);
      if (word.heard.size() > 8) {
        word.heard.remove(0);
      }
    }
    save();
    return true;
  }
}
