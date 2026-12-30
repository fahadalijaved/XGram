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

import android.os.Build;
import android.content.Context;
import android.app.ApplicationExitInfo;
import android.app.ActivityManager;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.json.JSONObject;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.N;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Voice to text on the phone with TinyASR ({@link XgramTinyAsr}, its languages in {@link XgramSpeechPacks}). As measured
 * on 2026-12-27: the recording is made louder first, and every stretch of 1.5 seconds without a word is heard once more
 * by itself, because the search sometimes loses a whole sentence. It hears one language at a time: with several picked,
 * each phrase between two pauses is heard in its own, so an English sentence after an Urdu one comes out right.
 */
public final class XgramTinySpeech {
  private XgramTinySpeech () { }

  interface Listener extends XgramLocalSpeech.Listener {
    /** Where each word of the text starts, as a share of the recording (0 to 1). Main thread, just before the whole text. */
    void onTimes (float[] starts);
  }

  private static final int RATE = XgramSpeechAudio.RATE, CHUNK = RATE / 2;
  private static final float GAP = 1.5f;
  /** Of a longer recording the beginning is heard. */
  private static final int MAX_SECONDS = 40 * 60;
  /** The pack stays in memory this long (about 90 MB): the next voice message is usually close behind. */
  private static final long KEEP = 45_000;
  /** An error inside the library ends the app. After this many in a row the engine stops by itself. */
  private static final int MAX_CRASHES = 2;

  private static @Nullable Boolean isLoaded;
  private static final ExecutorService thread = Executors.newSingleThreadExecutor(runnable -> {
    final Thread thread = new Thread(runnable, "XgramTinySpeech");
    thread.setDaemon(true);
    return thread;
  });

  private static synchronized boolean load () {
    if (isLoaded == null) {
      try {
        System.loadLibrary("xgramasr");
        isLoaded = XgramTinyAsr.version() > 0;
      } catch (Throwable t) {
        Log.w("XGram: no speech library", t);
        isLoaded = false;
      }
    }
    return isLoaded;
  }

  /** The user's engine is this one. */
  static boolean isChosen () {
    return XgramSettings.instance().speechEngine() == XgramSettings.SPEECH_TINY;
  }

  /** It can start right now, for Auto too. */
  static boolean isReady () {
    return !XgramSpeechPacks.ready().isEmpty() && !isStopped();
  }

  private static int crashes = -1;

  /**
   * How many times in a row the library took the app with it. The stored number goes up before the library works and to
   * 0 after it, so one that is left over means the app ended meanwhile: only counted when that was a crash in a library,
   * not when it was closed, updated or ended by Android.
   */
  private static synchronized int crashes () {
    if (crashes == -1) {
      crashes = Settings.instance().getInt(XgramSettings.KEY_SPEECH_RUNS, 0);
      if (crashes > 0 && !endedInLibrary()) {
        crashes--;
        Settings.instance().putInt(XgramSettings.KEY_SPEECH_RUNS, crashes);
      }
    }
    return crashes;
  }

  private static synchronized void setCrashes (int count) {
    crashes = count;
  }

  /** The user picked an engine again: another try. */
  public static void forgetCrashes () {
    setCrashes(0);
  }

  private static boolean endedInLibrary () {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      return true;
    }
    try {
      final Context context = AppContext.get();
      final ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
      for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(null, 0, 10)) {
        if (context.getPackageName().equals(exit.getProcessName())) {
          return exit.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE; // the newest one
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: how did the app end?", t);
    }
    return false;
  }

  private static boolean isStopped () {
    return crashes() >= MAX_CRASHES;
  }

  /** The last time it worked it took the app with it. */
  static boolean hasCrashed () {
    return crashes() > 0;
  }

  static void transcribe (Tdlib tdlib, TdApi.File file, XgramLocalSpeech.Listener listener) {
    final List<String> languages = XgramSpeechPacks.ready();
    if (languages.isEmpty() || isStopped()) {
      final String error = Lang.getString(!languages.isEmpty() ? R.string.XgramSpeechTinyOff : XgramSpeechPacks.isLoadingAny() ? R.string.XgramSpeechTinyWait : R.string.XgramSpeechTinyNoLanguage);
      UI.post(() -> listener.onError(error));
      return;
    }
    final List<String> names = names(tdlib);
    XgramSpeechAudio.withFile(tdlib, file, path -> thread.execute(() -> {
      try {
        hear(path, languages, names, listener);
      } catch (Throwable t) {
        Log.w("XGram: TinyASR", t);
        UI.post(() -> listener.onError(Lang.getString(R.string.XgramTranscriptFailed)));
      }
    }), listener::onError);
  }

  /** Of the chat list, so many chats are looked at for so many names. */
  private static final int NAME_CHATS = 100, MAX_NAMES = 30;
  /**
   * How much it wants to hear one of them. Measured (scripts/ci/tinyasr/tricks.py): 73 % of the names came out right in Urdu
   * without being told and 83 % with it, 66 % and 80 % in English; names nobody said cost next to nothing.
   */
  private static final float NAME_SCORE = 1.3f;

  /** The people the user writes with, the newest first: names that are likely to be said. They only go to the library on this phone. */
  private static List<String> names (Tdlib tdlib) {
    final java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
    try {
      final List<TdApi.Chat> chats = new ArrayList<>();
      tdlib.chatList(new TdApi.ChatListMain()).iterate(chats::add, NAME_CHATS, more -> { });
      for (TdApi.Chat chat : chats) {
        final TdApi.User user = tdlib.chatUser(chat);
        if (user != null && user.type instanceof TdApi.UserTypeRegular && names.size() < MAX_NAMES) {
          for (String word : (user.firstName + " " + user.lastName).split("[^\\p{L}\\p{M}'’-]+")) {
            if (word.length() >= 3 && names.size() < MAX_NAMES) {
              names.add(word);
            }
          }
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: names for TinyASR", t);
    }
    return new ArrayList<>(names);
  }

  /** Those in the letters the language is written in; null: none are. */
  private static @Nullable byte[] namesIn (String language, List<String> names) {
    final StringBuilder found = new StringBuilder();
    try {
      final Character.UnicodeScript script = Character.UnicodeScript.forName(android.icu.util.ULocale.addLikelySubtags(new android.icu.util.ULocale(language)).getScript());
      for (String name : names) {
        if (Character.UnicodeScript.of(name.codePointAt(0)) == script) {
          found.append(found.length() > 0 ? "|" : "").append(name);
        }
      }
    } catch (IllegalArgumentException e) {
      return null; // written in more than one script
    }
    return found.length() > 0 ? found.toString().getBytes(StandardCharsets.UTF_8) : null;
  }

  // One recording at a time, on its own thread

  private static final class Word {
    final String text;
    final float start, end;
    final boolean isJoined;

    Word (String text, float start, float end, boolean isJoined) {
      this.text = text;
      this.start = start;
      this.end = end;
      this.isJoined = isJoined;
    }
  }

  private static final class Samples extends OutputStream {
    short[] data = new short[RATE];
    int count;
    private int low = -1;

    @Override
    public void write (int b) {
      if (low == -1) {
        low = b & 0xff;
        return;
      }
      if (count == data.length) {
        data = Arrays.copyOf(data, data.length + data.length / 2);
      }
      data[count++] = (short) (low | b << 8);
      low = -1;
    }

    @Override
    public void write (byte[] b, int off, int len) {
      for (int i = off; i < off + len; i++) {
        write(b[i]);
      }
    }
  }

  private static Samples samples (String path) throws Exception {
    final Samples audio = new Samples();
    final short[] opus = N.xgramDecodeOpus(path, MAX_SECONDS); // what voice messages are
    if (opus != null && opus.length > 0) {
      audio.data = opus;
      audio.count = opus.length;
    } else {
      XgramSpeechAudio.decode(path, audio, () -> audio.count >= MAX_SECONDS * RATE);
    }
    if (audio.count == 0) {
      throw new IOException("no audio");
    }
    makeLouder(audio.data, audio.count);
    return audio;
  }

  private static void hear (String path, List<String> languages, List<String> names, XgramLocalSpeech.Listener listener) throws Exception {
    if (!load()) {
      UI.post(() -> listener.onError(Lang.getString(R.string.XgramSpeechTinyMissing)));
      return;
    }
    final Samples audio = samples(path);
    libraryWorks();
    try {
      final int threads = XgramTinyAsr.pinToFastCores();
      final List<Word> words = new ArrayList<>();
      for (Phrase phrase : phrases(audio.data, audio.count, languages, threads)) {
        hear(phrase, audio.data, languages, threads, names, words, () -> {
          final String text = textOf(words, null);
          UI.post(() -> listener.onText(text, false));
        });
      }
      final float length = (float) audio.count / RATE;
      final List<Float> starts = new ArrayList<>();
      final String text = textOf(words, starts);
      final float[] shares = new float[starts.size()];
      for (int i = 0; i < shares.length; i++) {
        shares[i] = Math.min(1f, starts.get(i) / length);
      }
      UI.post(() -> {
        if (listener instanceof Listener) {
          ((Listener) listener).onTimes(shares);
        }
        listener.onText(text, true);
      });
    } finally {
      libraryDone();
    }
  }

  /** From here to {@link #libraryDone} the library works: when it takes the app with it, the number stays. */
  private static void libraryWorks () {
    Settings.instance().putInt(XgramSettings.KEY_SPEECH_RUNS, crashes() + 1);
  }

  private static void libraryDone () {
    setCrashes(0);
    Settings.instance().putInt(XgramSettings.KEY_SPEECH_RUNS, 0);
    UI.removePendingRunnable(release);
    UI.post(release, KEEP);
  }

  // Voice typing: what is said is heard phrase by phrase, while the next one is being said

  /** One dictation: the language of the phrase before counts for one that is too short to tell. */
  static final class Live {
    private final List<String> languages = XgramSpeechPacks.ready(), names;
    private final boolean isForGemini;
    private @Nullable String language;
    volatile boolean isOver;

    /** @param isForGemini Gemini writes the message from what this phone heard: it gets a {@link Heard} of each phrase */
    Live (Tdlib tdlib, boolean isForGemini) {
      this.names = names(tdlib);
      this.isForGemini = isForGemini;
    }
  }

  /** One phrase for whoever makes the message of it. */
  public static final class Heard {
    /** Language (null: not known) and words, the likeliest first. More than one where this phone isn't sure of the language. */
    final List<String[]> readings = new ArrayList<>();
    /** Where somebody speaks and no words came of it: how that sounds, as WAV files. */
    final List<byte[]> missed = new ArrayList<>();
    /** Words all through it, and surely in this language. */
    boolean isClear;
  }

  interface PhraseListener extends XgramLocalSpeech.Listener {
    /** Just before the whole text of the phrase. Main thread. */
    void onHeard (Heard heard);
  }

  /** So sure of a phrase's language, and with words all through it, it isn't heard in another one as well. */
  private static final float VERY_SURE = .9f;
  /** Somebody speaks this long without a word of it: Gemini gets the sound, with a little of what is around it. */
  private static final float MISSED = 1.2f, AROUND = .5f;

  /**
   * From where to where, in seconds, somebody speaks and there are no words. Without the detector only a phrase without any
   * word counts.
   */
  private static List<float[]> missed (List<Word> words, short[] data, int count, long detector) {
    final List<float[]> missed = new ArrayList<>();
    float end = 0f;
    for (int i = 0; i <= words.size(); i++) {
      final float start = i < words.size() ? words.get(i).start : (float) count / RATE;
      if (start - end >= MISSED) {
        final int from = Math.max(0, (int) (end * RATE)), to = Math.min(count, (int) (start * RATE));
        if (from < to && (detector == 0 ? words.isEmpty() : XgramTinyAsr.detect(detector, Arrays.copyOfRange(data, from, to), to - from, null, new float[1]) != null)) {
          missed.add(new float[] {end, start});
        }
      }
      end = i < words.size() ? Math.max(end, words.get(i).end) : end;
    }
    return missed;
  }

  private static Heard heardOf (Live live, short[] data, int count, List<Word> words, float sure, int threads) throws Exception {
    final Heard heard = new Heard();
    final String text = textOf(words, null);
    if (!text.isEmpty()) {
      heard.readings.add(new String[] {live.language, text});
    }
    final long detector = detector(threads);
    // With one language on the phone nobody asked yet whether that is the one being spoken
    final boolean isSure = live.languages.size() > 1 ? sure >= VERY_SURE
      : detector != 0 && live.language != null && live.language.equals(XgramTinyAsr.detect(detector, data, Math.min(count, DETECT_SAMPLES), null, new float[1]));
    List<float[]> missed = missed(words, data, count, detector);
    final String other = !isSure || text.isEmpty() || !missed.isEmpty() ? otherLanguage(data, 0, count, live.languages, live.language, threads) : null;
    if (other != null && !live.isOver) {
      final List<Word> all = new ArrayList<>();
      hear(new Phrase(0, count, other), data, Collections.singletonList(other), threads, live.names, all, null);
      final String otherText = textOf(all, null);
      if (!otherText.isEmpty()) {
        heard.readings.add(new String[] {other, otherText});
      }
      if (!missed.isEmpty()) {
        add(words, all);
        missed = missed(all, data, count, detector);
      }
    }
    heard.isClear = isSure && missed.isEmpty() && heard.readings.size() == 1;
    for (int i = 0; i < missed.size(); i++) {
      final float start = missed.get(i)[0] - AROUND;
      float end = missed.get(i)[1] + AROUND;
      while (i + 1 < missed.size() && missed.get(i + 1)[0] - AROUND <= end) {
        end = missed.get(++i)[1] + AROUND;
      }
      heard.missed.add(wav(data, Math.max(0, (int) (start * RATE)), Math.min(count, (int) (end * RATE))));
    }
    return heard;
  }

  /** What was heard is kept when something goes wrong with the rest of it; null: then there is nothing. */
  private static @Nullable Heard heardOrPlain (Live live, short[] data, int count, List<Word> words, float sure, int threads) {
    try {
      return heardOf(live, data, count, words, sure, threads);
    } catch (Exception e) {
      Log.w("XGram: TinyASR, a phrase in another language", e);
      final String text = textOf(words, null);
      if (text.isEmpty()) {
        return null;
      }
      final Heard heard = new Heard();
      heard.readings.add(new String[] {live.language, text});
      return heard;
    }
  }

  static byte[] wav (short[] data, int from, int to) {
    final int bytes = (to - from) * 2;
    final java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(44 + bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    out.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + bytes).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
    out.putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
    out.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes);
    out.asShortBuffer().put(data, from, to - from);
    return out.array();
  }

  private static void tell (Live live, XgramLocalSpeech.Listener listener, String soFar) {
    UI.post(() -> {
      if (!live.isOver) {
        listener.onText(soFar, false);
      }
    });
  }

  /** @param heard gets all of it when it is for Gemini; it stays null when nothing came of it */
  private static String hearOne (Live live, short[] data, int count, int threads, Heard[] heard, java.util.function.Consumer<String> onText) throws Exception {
    final float[] sure = new float[1];
    live.language = languageOf(data, 0, count, live.languages, live.language, threads, sure);
    final List<Word> words = new ArrayList<>();
    hear(new Phrase(0, count, live.language), data, live.languages, threads, live.names, words, () -> onText.accept(textOf(words, null)));
    final String text = textOf(words, null);
    if (!live.isForGemini) {
      return text;
    }
    onText.accept(text); // whoever waits for it begins anew: what follows may take as long again
    heard[0] = heardOrPlain(live, data, count, words, sure[0], threads);
    if (heard[0] != null && text.isEmpty() && !heard[0].readings.isEmpty()) {
      live.language = heard[0].readings.get(0)[0]; // it was the other language
      return heard[0].readings.get(0)[1];
    }
    return text;
  }

  interface RecordingListener extends XgramLocalSpeech.Listener {
    /** All its phrases, just before the whole text. Main thread. */
    void onHeard (List<Heard> phrases);
  }

  /** A whole recording as voice typing hears it, for Gemini to write. Nothing comes once {@link Live#isOver}. */
  static void hearRecording (Tdlib tdlib, TdApi.File file, Live live, RecordingListener listener) {
    XgramSpeechAudio.withFile(tdlib, file, path -> thread.execute(() -> {
      if (live.isOver) {
        return;
      }
      try {
        if (!load() || live.languages.isEmpty()) {
          throw new IOException(Lang.getString(R.string.XgramSpeechTinyMissing));
        }
        final Samples audio = samples(path);
        final List<Heard> phrases = new ArrayList<>();
        final StringBuilder all = new StringBuilder();
        libraryWorks();
        try {
          final int threads = XgramTinyAsr.pinToFastCores();
          for (Phrase phrase : split(audio.data, audio.count)) {
            if (live.isOver) {
              return;
            }
            final short[] data = Arrays.copyOfRange(audio.data, phrase.from, phrase.to);
            if (data.length == 0) {
              continue;
            }
            final String before = all.length() > 0 ? all + " " : "";
            final Heard[] heard = new Heard[1];
            final String text = hearOne(live, data, data.length, threads, heard, soFar -> tell(live, listener, before + soFar));
            if (heard[0] == null) {
              heard[0] = new Heard();
              heard[0].missed.add(wav(data, 0, data.length));
            }
            if (!heard[0].readings.isEmpty() || !heard[0].missed.isEmpty()) {
              phrases.add(heard[0]);
            }
            if (!text.isEmpty()) {
              all.append(all.length() > 0 ? " " : "").append(text);
            }
          }
        } finally {
          libraryDone();
        }
        final String text = all.toString();
        UI.post(() -> {
          if (!live.isOver) {
            listener.onHeard(phrases);
            listener.onText(text, true);
          }
        });
      } catch (Throwable t) {
        Log.w("XGram: TinyASR, a recording for Gemini", t);
        final String error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
        UI.post(() -> {
          if (!live.isOver) {
            listener.onError(error);
          }
        });
      }
    }), listener::onError);
  }

  /**
   * Hears one phrase, after those before it. The listener gets its words on the main thread, and its whole text at the
   * end (empty when there are none); nothing comes once {@link Live#isOver}.
   */
  static void hearPhrase (Live live, short[] data, int count, XgramLocalSpeech.Listener listener) {
    hearPhrase(live, data, count, false, listener);
  }

  /** @param isLoud it is as loud as it has to be; else that is done here, in place */
  static void hearPhrase (Live live, short[] data, int count, boolean isLoud, XgramLocalSpeech.Listener listener) {
    thread.execute(() -> {
      if (live.isOver) {
        return;
      }
      String text = "", error = null;
      Heard heard = null;
      try {
        if (!load() || live.languages.isEmpty()) {
          throw new IOException(Lang.getString(R.string.XgramSpeechTinyMissing));
        }
        if (!isLoud) {
          makeLouder(data, count);
        }
        libraryWorks();
        try {
          final Heard[] all = new Heard[1];
          text = hearOne(live, data, count, XgramTinyAsr.pinToFastCores(), all, soFar -> tell(live, listener, soFar));
          heard = all[0];
        } finally {
          libraryDone();
        }
      } catch (Throwable t) {
        Log.w("XGram: TinyASR, voice typing", t);
        error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
      }
      final String found = text, failure = error;
      final Heard foundOut = heard;
      UI.post(() -> {
        if (live.isOver) {
          return;
        }
        if (failure != null) {
          listener.onError(failure);
        } else {
          if (foundOut != null && listener instanceof PhraseListener) {
            ((PhraseListener) listener).onHeard(foundOut);
          }
          listener.onText(found, true);
        }
      });
    });
  }

  // Which language each part is in

  /** A part of the recording, in samples, that is heard in one language. */
  private static final class Phrase {
    final int from;
    int to;
    @Nullable String language;

    Phrase (int from, int to, @Nullable String language) {
      this.from = from;
      this.to = to;
      this.language = language;
    }
  }

  private static final int FRAME = RATE / 50; // 20 ms
  private static final int PAUSE_FRAMES = 20, MIN_FRAMES = 75, MAX_FRAMES = 600, LOOK_BACK = 200;
  /** A longer recording is heard in the language of its first half minute: looking at every phrase would take too long. */
  private static final int MAX_PHRASES_SECONDS = 10 * 60;
  /**
   * Another language than the one before has to be this sure of itself, and to have this much to go by. Measured with Urdu
   * and English in one recording (scripts/ci/tinyasr/phrases.py): a sixth of it was heard in the wrong language with .8, a
   * sixteenth with .5, and recordings in one language lost nothing.
   */
  private static final float SURE = .5f;
  private static final int SURE_SAMPLES = RATE, DETECT_SAMPLES = 10 * RATE;

  /** The recording in one part for each stretch of one language; a single one when there is nothing to tell apart. */
  private static List<Phrase> phrases (short[] data, int count, List<String> languages, int threads) throws IOException {
    if (languages.size() == 1) {
      return Collections.singletonList(new Phrase(0, count, languages.get(0)));
    }
    String language = languageOf(data, 0, Math.min(count, 30 * RATE), languages, null, threads);
    if (count > MAX_PHRASES_SECONDS * RATE) {
      return Collections.singletonList(new Phrase(0, count, language));
    }
    final List<Phrase> phrases = new ArrayList<>();
    Phrase last = null;
    for (Phrase phrase : split(data, count)) {
      language = languageOf(data, phrase.from, phrase.to, languages, language, threads);
      if (last != null && language.equals(last.language)) {
        last.to = phrase.to;
      } else {
        phrase.language = language;
        phrases.add(last = phrase);
      }
    }
    return phrases;
  }

  /** Cut in the middle of each pause; where nobody pauses for 12 seconds, at the quietest moment of the last 4. */
  private static List<Phrase> split (short[] data, int count) {
    final int frames = count / FRAME;
    final float[] levels = new float[frames];
    for (int i = 0; i < frames; i++) {
      double sum = 0;
      for (int at = i * FRAME; at < (i + 1) * FRAME; at++) {
        sum += (double) data[at] * data[at];
      }
      levels[i] = (float) Math.sqrt(sum / FRAME);
    }
    final float[] sorted = levels.clone();
    Arrays.sort(sorted);
    final float loud = Math.max(frames > 0 ? sorted[frames / 5] * 2.5f : 0f, 300f); // a fifth of any recording is the room
    final List<Phrase> phrases = new ArrayList<>();
    int from = 0, pause = 0;
    for (int i = 0; i < frames; i++) {
      pause = levels[i] > loud ? 0 : pause + 1;
      int cut = -1;
      if (pause >= PAUSE_FRAMES && i - from >= MIN_FRAMES) {
        cut = i - PAUSE_FRAMES / 2;
      } else if (i - from >= MAX_FRAMES) {
        cut = i;
        for (int back = i; back > i - LOOK_BACK; back--) {
          if (levels[back] < levels[cut]) {
            cut = back;
          }
        }
      }
      if (cut > from) {
        phrases.add(new Phrase(from * FRAME, cut * FRAME, null));
        from = cut;
        pause = 0;
      }
    }
    phrases.add(new Phrase(from * FRAME, count, null)); // what is left, however short
    return phrases;
  }

  /** The likeliest of the picked languages, or the one before when it isn't sure (null: there is none, the likeliest it is). */
  private static String languageOf (short[] data, int from, int to, List<String> languages, @Nullable String before, int threads) throws IOException {
    return languageOf(data, from, to, languages, before, threads, new float[1]);
  }

  /** @param howSure gets how sure it is that the returned one is spoken, 0 to 1 */
  private static String languageOf (short[] data, int from, int to, List<String> languages, @Nullable String before, int threads, float[] howSure) throws IOException {
    if (languages.size() == 1) {
      howSure[0] = 1f;
      return languages.get(0);
    }
    final long detector = detector(threads);
    final int count = Math.min(to - from, before == null ? 30 * RATE : DETECT_SAMPLES);
    String found = null;
    final float[] sure = new float[1];
    if (detector != 0 && count > 0) {
      found = XgramTinyAsr.detect(detector, from == 0 ? data : Arrays.copyOfRange(data, from, from + count), count, android.text.TextUtils.join(",", languages), sure);
    }
    if (found == null || !languages.contains(found)) {
      return before != null ? before : languages.get(0);
    }
    if (before == null || found.equals(before) || (count >= SURE_SAMPLES && sure[0] >= SURE)) {
      howSure[0] = sure[0];
      return found;
    }
    return before;
  }

  /** The likeliest of the picked languages besides this one; null: there is none, or nobody speaks. */
  private static @Nullable String otherLanguage (short[] data, int from, int to, List<String> languages, String language, int threads) throws IOException {
    final List<String> others = new ArrayList<>(languages);
    others.remove(language);
    final long detector = detector(threads);
    if (others.isEmpty() || detector == 0 || to <= from) {
      return null;
    }
    final int count = Math.min(to - from, DETECT_SAMPLES);
    final String found = XgramTinyAsr.detect(detector, from == 0 ? data : Arrays.copyOfRange(data, from, from + count), count, android.text.TextUtils.join(",", others), new float[1]);
    return found != null && others.contains(found) ? found : null;
  }

  /**
   * A part shorter than this gets a quiet room around it, as measured (tricks.py): of two or three words in Urdu twice as many
   * came out right, in English one and a half times as many. Silence without any noise doesn't help.
   */
  private static final int SHORT = 2 * RATE, QUIET_BEFORE = RATE * 3 / 10, QUIET_AFTER = RATE * 6 / 10;

  private static short[] inQuietRoom (short[] data, int from, int to) {
    final short[] padded = new short[QUIET_BEFORE + (to - from) + QUIET_AFTER];
    final java.util.Random room = new java.util.Random(5);
    for (int i = 0; i < padded.length; i++) {
      padded[i] = (short) (room.nextInt(61) - 30);
    }
    System.arraycopy(data, from, padded, QUIET_BEFORE, to - from);
    return padded;
  }

  /** Hears one part and adds its words, with their times in the whole recording. Where it has none, another of the languages may. */
  private static void hear (Phrase phrase, short[] data, List<String> languages, int threads, List<String> allNames, List<Word> words, @Nullable Runnable onWords) throws Exception {
    final long models = models(XgramSpeechPacks.packOf(phrase.language), threads);
    final byte[] names = namesIn(phrase.language, allNames);
    final List<Word> own = new ArrayList<>();
    final List<Word> before = new ArrayList<>(words);
    final Runnable onOwn = () -> {
      words.clear();
      words.addAll(before);
      words.addAll(own);
      if (onWords != null) {
        onWords.run();
      }
    };
    if (phrase.to - phrase.from < SHORT) {
      final short[] padded = inQuietRoom(data, phrase.from, phrase.to);
      final List<Word> heard = new ArrayList<>();
      recognize(models, phrase.language, 0, names, padded, 0, padded.length, heard, null);
      final float first = (float) phrase.from / RATE, last = (float) phrase.to / RATE, shift = first - (float) QUIET_BEFORE / RATE;
      for (Word word : heard) {
        own.add(new Word(word.text, Math.max(first, Math.min(last, word.start + shift)), Math.max(first, Math.min(last, word.end + shift)), word.isJoined));
      }
    } else {
      recognize(models, phrase.language, 0, names, data, phrase.from, phrase.to, own, onOwn);
      // Where no words came it hears once more, word by word, and then in another language: a sentence in English inside one
      // in Urdu. Measured (phrases.py), of 100 words wrong with both in one recording: 15.6 with neither, 13.1 with the first,
      // 12.0 with the two. In recordings of one language the second changes nothing.
      final List<Word> found = new ArrayList<>();
      for (int[] gap : gaps(own, phrase.from, phrase.to)) {
        recognize(models, phrase.language, 1, names, data, gap[0], gap[1], found, null);
      }
      add(found, own);
      found.clear();
      try {
        for (int[] gap : languages.size() > 1 ? gaps(own, phrase.from, phrase.to) : Collections.<int[]>emptyList()) {
          final String other = otherLanguage(data, gap[0], gap[1], languages, phrase.language, threads);
          if (other != null) { // else nobody speaks there. From here on [models] may be gone: a small phone keeps only one pack
            recognize(models(XgramSpeechPacks.packOf(other), threads), other, 0, namesIn(other, allNames), data, gap[0], gap[1], found, null);
          }
        }
      } catch (Exception e) { // the words that are there stay
        Log.w("XGram: TinyASR, a gap in another language", e);
      }
      add(found, own);
    }
    onOwn.run();
  }

  /** The loudest thousandth at half of the full range, but at most 30 times as loud. */
  private static void makeLouder (short[] data, int count) {
    final Loudness loudness = new Loudness();
    loudness.add(data, 0, count);
    makeLouder(data, count, loudness.gain());
  }

  static final class Loudness {
    private final int[] levels = new int[32769];
    private long count;

    void add (short[] data, int from, int count) {
      for (int i = from; i < from + count; i++) {
        levels[Math.abs((int) data[i])]++;
      }
      this.count += count;
    }

    float gain () {
      int peak = 32768;
      for (long above = levels[peak]; peak > 1 && above * 1000 < count; above += levels[peak]) {
        peak--;
      }
      return Math.min(16384f / peak, 30f);
    }
  }

  static void makeLouder (short[] data, int count, float gain) {
    for (int i = 0; i < count; i++) {
      data[i] = (short) Math.max(-32768, Math.min(32767, (int) (data[i] * gain)));
    }
  }

  private static byte[] read (File file) throws IOException {
    try (InputStream in = new FileInputStream(file)) {
      final ByteArrayOutputStream out = new ByteArrayOutputStream((int) file.length());
      final byte[] buffer = new byte[64 * 1024];
      for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
        out.write(buffer, 0, read);
      }
      return out.toByteArray();
    }
  }

  // In memory while they are needed, only on this thread

  private static final Runnable release = () -> thread.execute(XgramTinySpeech::free);
  /** The packs by name, the one used last at the end. */
  private static final java.util.LinkedHashMap<String, Long> loaded = new java.util.LinkedHashMap<>(4, .75f, true);
  private static long loadedDetector;

  private static void free () {
    for (long models : loaded.values()) {
      XgramTinyAsr.free(models);
    }
    loaded.clear();
    if (loadedDetector != 0) {
      XgramTinyAsr.freeDetector(loadedDetector);
      loadedDetector = 0;
    }
  }

  private static long detector (int threads) throws IOException {
    if (loadedDetector == 0) {
      loadedDetector = XgramTinyAsr.loadDetector(read(XgramSpeechPacks.DETECTOR.file()), read(XgramSpeechPacks.VOICE.file()), threads);
    }
    return loadedDetector;
  }

  private static int keptPacks;

  /** Two languages of two packs in turn: both stay (about 90 MB each) where the phone has the memory for it. */
  private static int keptPacks () {
    if (keptPacks == 0) {
      final ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
      ((ActivityManager) AppContext.get().getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(info);
      keptPacks = info.totalMem >= 5L << 30 ? 2 : 1;
    }
    return keptPacks;
  }

  private static long models (XgramSpeechPacks.Pack pack, int threads) throws IOException {
    final Long ready = loaded.get(pack.name);
    if (ready != null) {
      return ready;
    }
    for (java.util.Iterator<Long> i = loaded.values().iterator(); loaded.size() >= keptPacks() && i.hasNext(); ) {
      XgramTinyAsr.free(i.next());
      i.remove();
    }
    final String[] error = new String[1];
    final long models = XgramTinyAsr.load(pack.file().getPath(), XgramSpeechPacks.VOICE.file().getPath(), XgramSpeechPacks.PARAGRAPHS.file().getPath(), threads, error);
    if (models == 0) {
      throw new IOException(error[0]);
    }
    loaded.put(pack.name, models);
    return models;
  }

  /** Hears a stretch of the recording; its words are added with their times in the whole one. */
  private static void recognize (long models, String language, int beam, @Nullable byte[] names, short[] data, int from, int to, List<Word> words, @Nullable Runnable onWords) throws Exception {
    final String[] error = new String[1];
    final long file = XgramTinyAsr.open(models, language, beam, error);
    if (file == 0) {
      throw new IOException(error[0]);
    }
    try {
      if (names != null) {
        XgramTinyAsr.expect(file, names, NAME_SCORE);
      }
      final float offset = (float) from / RATE;
      final short[] chunk = new short[CHUNK];
      for (int at = from; at < to || at == from; at += CHUNK) {
        final int count = Math.min(CHUNK, to - at);
        System.arraycopy(data, at, chunk, 0, count);
        XgramTinyAsr.push(file, chunk, count);
        if (at + CHUNK >= to) {
          XgramTinyAsr.finish(file);
        }
        boolean isNew = false;
        for (byte[] found = XgramTinyAsr.next(file); found != null; found = XgramTinyAsr.next(file)) {
          final JSONArray list = new JSONArray(new String(found, StandardCharsets.UTF_8));
          for (int i = 0; i < list.length(); i++) {
            final JSONObject word = list.getJSONObject(i);
            words.add(new Word(word.getString("text"), offset + (float) word.getDouble("start"), offset + (float) word.getDouble("end"), word.optBoolean("join")));
            isNew = true;
          }
        }
        if (isNew && onWords != null) {
          onWords.run();
        }
      }
    } finally {
      XgramTinyAsr.close(file);
    }
  }

  /** The stretches from {@code first} to {@code last}, in samples, that have no words. */
  private static List<int[]> gaps (List<Word> words, int first, int last) {
    final List<int[]> gaps = new ArrayList<>();
    final float length = (float) last / RATE;
    float end = (float) first / RATE;
    for (int i = 0; i <= words.size(); i++) {
      final float start = i < words.size() ? words.get(i).start : length;
      if (start - end >= GAP) {
        final int from = Math.max(first, (int) (end * RATE)), to = Math.min(last, (int) (start * RATE));
        if (from < to) {
          gaps.add(new int[] {from, to});
        }
      }
      end = i < words.size() ? words.get(i).end : end;
    }
    return gaps;
  }

  private static void add (List<Word> found, List<Word> words) {
    if (!found.isEmpty()) {
      words.addAll(found);
      Collections.sort(words, (a, b) -> Float.compare(a.start, b.start));
    }
  }

  /** @param starts gets the time of each word between spaces, as they are counted for live captions */
  private static String textOf (List<Word> words, @Nullable List<Float> starts) {
    final StringBuilder text = new StringBuilder();
    for (Word word : words) {
      if (!word.isJoined && text.length() > 0 && !Character.isWhitespace(text.charAt(text.length() - 1))) {
        text.append(' ');
      }
      boolean inWord = text.length() > 0 && !Character.isWhitespace(text.charAt(text.length() - 1));
      for (int i = 0; i < word.text.length(); i++) {
        final boolean isSpace = Character.isWhitespace(word.text.charAt(i));
        if (!isSpace && !inWord && starts != null) {
          starts.add(word.start);
        }
        inWord = !isSpace;
      }
      final int from = text.length();
      text.append(word.text);
      latinMarks(text, from);
    }
    return text.toString().trim();
  }

  /** The Urdu pack writes the English in between in Latin letters, but ends it with a mark of its own: "how are you؟". */
  private static void latinMarks (StringBuilder text, int from) {
    for (int i = Math.max(1, from); i < text.length(); i++) {
      final int at = "؟،؛۔".indexOf(text.charAt(i));
      if (at != -1 && Character.isLetter(text.charAt(i - 1)) && Character.UnicodeScript.of(text.charAt(i - 1)) == Character.UnicodeScript.LATIN) {
        text.setCharAt(i, "?,;.".charAt(at));
      }
    }
  }
}
