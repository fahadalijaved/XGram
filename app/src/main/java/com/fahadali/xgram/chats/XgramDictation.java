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

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.N;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.helper.Recorder;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Voice typing: what is said becomes text while it is said, in pieces that end at the pauses and are joined in order. One
 * dictation at a time. Who hears it ({@link #hearer}):
 * <ul>
 * <li>Telegram (Premium), like official Telegram: each piece is an Opus file, as voice messages are, and goes to TDLib's
 *   recognizeSpeechInFile as soon as it ends, its text arriving as it is recognized (updateSpeechRecognitionInFile).</li>
 * <li>This phone (XgramTinySpeech), each piece in its own language.</li>
 * <li>Gemini with the user's key: it gets the whole recording at the end and writes what was meant, also when languages
 *   are mixed. Meanwhile this phone's words show, where it has a language for it.</li>
 * <li>This phone and Gemini (Your phone listens first): this phone hears it all, and at the end Gemini makes the message of
 *   its words. Sound goes only where this phone has no words, and nothing at all when there is nothing to tidy up.</li>
 * </ul>
 */
public final class XgramDictation {
  private XgramDictation () { }

  public interface Listener {
    /** All the text so far; [isFinal] once everything said is recognized. */
    void onText (String text, boolean isFinal);
    /** Gemini heard it: every word as it was said, and the message as it was meant. No other text comes after it. */
    void onWritten (String said, String written);
    /**
     * Gemini had no answer ([reason]), or the user didn't wait for it or it heard nobody (null): the words are what this
     * phone heard, if it listened too. Its last ones may still come.
     */
    void onWithoutGemini (@Nullable String reason);
    /** This phone heard it all, and there is nothing to tidy up: the words stay, and nobody is asked. */
    void onClean ();
    /**
     * Gemini had no answer and nobody else heard it. The recording is still there: {@link #again} asks once more,
     * {@link #cancel} gives up.
     */
    void onNoAnswer (String reason);
    /** Some of what was said is missing: the microphone stopped, or a piece took too long. {@link #onDone} follows. */
    void onCut ();
    /** The voice's loudness while listening, 0..1. */
    void onLevel (float level);
    /** Listening ended; the last pieces are still being recognized, or [byGemini] the whole of it: {@link #finish} ends the wait. */
    void onRecognizing (boolean byGemini);
    /** Over: after the final text, or canceled, or nothing was said, or it failed ([error] set). */
    void onDone (@Nullable String error);
  }

  private static final int SAMPLE_RATE = 48000;
  private static final int FRAME_BYTES = 1920; // 20 ms of 48 kHz 16-bit mono
  private static final int PAUSE_FRAMES = 25; // a 0.5 s pause ends a piece...
  private static final int MIN_PIECE_FRAMES = 50; // ...of at least 1 s
  private static final int MAX_PIECE_FRAMES = 350; // pieces are cut at 7 s (Telegram refuses long ones: MSG_VOICE_TOO_LONG)
  // This phone hears better what isn't cut: after 10 s a short breath is enough, and at 20 s it is cut anyway
  private static final int LONG_PIECE_FRAMES = 500, SHORT_PAUSE_FRAMES = 10, MAX_PHONE_PIECE_FRAMES = 1000;
  /** Less than this, with no voice in it: nothing was said. */
  private static final int MIN_FRAMES = 50;
  /** A dictation stops listening by itself after this. */
  public static final long MAX_DURATION_MS = 5 * 60_000;

  private static final AtomicLong nextId = new AtomicLong(SystemClock.elapsedRealtime());

  @Nullable private static Session session;

  private static final int NOBODY = 0, TELEGRAM = 1, PHONE = 2, GEMINI = 3;

  /** Gemini where it tidies up or is the picked engine; else as for voice messages, what is picked or the first that can. */
  private static int hearer (Tdlib tdlib) {
    final XgramSettings settings = XgramSettings.instance();
    final int engine = settings.speechEngine();
    final boolean hasKey = !settings.geminiKey().isEmpty(), hasPhone = XgramTinySpeech.isReady();
    if (XgramTidy.phoneHearsFirst()) {
      return PHONE;
    }
    if (XgramTidy.hearsItself() || (engine == XgramSettings.SPEECH_GEMINI && hasKey)) {
      return GEMINI;
    }
    if (hasPhone && (engine == XgramSettings.SPEECH_TINY || engine == XgramSettings.SPEECH_PHONE)) {
      return PHONE;
    }
    if (settings.speechStaysHere()) {
      return NOBODY; // its language isn't there (yet): what was said doesn't leave the phone instead
    }
    return tdlib.hasPremium() ? TELEGRAM : hasKey && engine == XgramSettings.SPEECH_AUTO ? GEMINI : hasPhone ? PHONE : NOBODY;
  }

  /** Somebody can hear it: Telegram with Premium, Gemini with a key, or this phone with a downloaded language. */
  public static boolean canHear (Tdlib tdlib) {
    return hearer(tdlib) != NOBODY;
  }

  /** Voice typing stays on this phone, and its language isn't there (yet): a hold records a voice message meanwhile. */
  public static boolean waitsForLanguage (Tdlib tdlib) {
    return XgramSettings.instance().speechStaysHere() && !canHear(tdlib);
  }

  private static final class Piece {
    final long recognitionId = nextId.incrementAndGet();
    final @Nullable File file; // null: heard by this phone
    String text = "";
    @Nullable XgramTinySpeech.Heard heard; // for Gemini, when this phone hears first
    @Nullable short[] sound; // until then: a phrase this phone doesn't get done isn't lost
    boolean done;

    Piece (@Nullable File file) {
      this.file = file;
    }

    void delete () {
      if (file != null) {
        file.delete();
      }
    }
  }

  private static final class Session {
    final Tdlib tdlib;
    final Listener listener;
    final File dir;
    final int hearer;
    /** This phone's hearing, null without it. */
    final @Nullable XgramTinySpeech.Live live;
    /** This phone hears, and at the end Gemini gets its words: once. */
    final boolean isPhoneFirst;
    boolean isPhoneFirstOver;
    /** The recording is kept until then: it goes along where the words may not be enough ({@link XgramTidy#needsRecording}). */
    final boolean keepsRecording;
    @Nullable File along;
    /** Gemini's: the whole recording, and the question. */
    @Nullable File whole;
    @Nullable XgramGeminiSpeech.Task task;
    boolean isWriting, isWaiting; // Gemini is asked; the user is asked, whether to try again
    final List<Piece> pieces = new ArrayList<>(); // UI thread
    volatile boolean stop, canceled;
    boolean listeningEnded, finished;
    boolean isMicBroken, isCut;
    @Nullable String lastError, geminiError;
    long endedAt; // listening
    int turn; // of the wait for the last pieces

    Session (Tdlib tdlib, Listener listener, File dir) {
      this.tdlib = tdlib;
      this.listener = listener;
      this.dir = dir;
      this.hearer = hearer(tdlib);
      this.isPhoneFirst = hearer == PHONE && XgramTidy.phoneHearsFirst();
      this.keepsRecording = isPhoneFirst && XgramTidy.geminiHears();
      this.live = hearer == PHONE || (hearer == GEMINI && XgramTinySpeech.isReady()) ? new XgramTinySpeech.Live(tdlib, isPhoneFirst) : null;
    }

    /** Over: nothing more is heard or asked, and the files go. */
    void end () {
      finished = true;
      isWriting = isWaiting = false;
      if (task != null) {
        task.cancel();
        task = null;
      }
      if (live != null) {
        live.isOver = true;
      }
      if (whole != null) {
        whole.delete();
        whole = null;
      }
      if (along != null) {
        along.delete();
        along = null;
      }
      for (Piece piece : pieces) {
        piece.delete();
      }
    }

    void stopWriting () {
      isWriting = false;
      if (task != null) {
        task.cancel();
        task = null;
      }
    }

    boolean hasWords () {
      for (Piece piece : pieces) {
        if (!piece.text.trim().isEmpty()) {
          return true;
        }
      }
      return false;
    }

    String text () {
      String text = "";
      for (Piece piece : pieces) {
        text = XgramTinySpeech.join(text, piece.text.trim());
      }
      return live != null ? XgramTinySpeech.withoutCut(text) : text;
    }
  }

  public static boolean isActive () {
    return session != null;
  }

  public static boolean isListening () {
    Session s = session;
    return s != null && !s.stop;
  }

  /** Some of what was said is text already. */
  @UiThread
  public static boolean hasWords () {
    Session s = session;
    return s != null && s.hasWords();
  }

  /** Who hears what is being said, by name; null: nobody is talking. */
  @UiThread
  public static @Nullable String hearerName () {
    final Session s = session;
    return s == null ? null : s.hearer == TELEGRAM ? Lang.getString(R.string.XgramSpeechTelegram) : s.hearer == GEMINI ? Lang.getString(R.string.XgramSpeechGemini) : "TinyASR";
  }

  /** For "which engine was that, and what took so long?": a few lines each time, never a word of what was said, nor the key. */
  static void log (String what) {
    android.util.Log.i("XGramVoice", what);
  }

  static void logStart (String what, String hearer) {
    final XgramSettings settings = XgramSettings.instance();
    log(what + ": heard by " + hearer + ", languages here " + XgramSpeechPacks.ready().size() + ", engine " + settings.speechEngine()
      + ", tidy up " + (settings.tidySpeech() ? "on" : "off") + " with " + settings.tidyEngine() + ", key " + (settings.geminiKey().isEmpty() ? "no" : "yes")
      + ", phone first " + (XgramTidy.phoneHearsFirst() ? "yes" : settings.phoneHearsFirst() ? "on, but it can't" : "off") + ", Latin " + (settings.writeLatin() ? "on" : "off"));
  }

  /** The words show while they are said; else all of them come at the end. */
  @UiThread
  public static boolean isLive () {
    Session s = session;
    return s != null && (s.live != null || s.hearer == TELEGRAM);
  }

  /** Starts listening; false when it can't (another dictation or a voice message is being recorded). */
  @UiThread
  public static boolean start (Tdlib tdlib, Listener listener) {
    if (session != null || Recorder.instance().isRecording() || !canHear(tdlib)) {
      return false;
    }
    File dir = new File(AppContext.get().getCacheDir(), "xgram_dictation");
    if (!dir.exists() && !dir.mkdirs()) {
      return false;
    }
    final File[] left = dir.listFiles(); // of a time when the app ended while somebody was talking
    if (left != null) {
      for (File file : left) {
        file.delete();
      }
    }
    Session s = new Session(tdlib, listener, dir);
    session = s;
    logStart("voice typing", s.hearer == TELEGRAM ? "Telegram" : s.hearer == GEMINI ? "Gemini" : "TinyASR");
    new Thread(() -> record(s), "XgramDictation").start();
    if (s.hearer == GEMINI || XgramTidy.asksGemini()) {
      XgramGeminiSpeech.warmUp();
    }
    UI.post(() -> {
      if (session == s) {
        stop(); // the longest a dictation listens
      }
    }, MAX_DURATION_MS);
    return true;
  }

  /** Stops listening; the text of what was said follows (onText final, then onDone). */
  @UiThread
  public static void stop () {
    Session s = session;
    if (s != null) {
      s.stop = true;
    }
  }

  /** Stops without any text. */
  @UiThread
  public static void cancel () {
    Session s = session;
    if (s != null) {
      s.canceled = true;
      s.stop = true;
      session = null;
      s.end();
      s.listener.onDone(null);
    }
  }

  /**
   * Doesn't wait any longer. For Gemini: what this phone heard stays, as it was said, and its last phrases still come. For
   * those: what is there stays. Without a word yet there is nothing to keep, and only {@link #cancel} gives that up.
   */
  @UiThread
  public static void finish () {
    Session s = session;
    if (s == null || !s.listeningEnded || s.isWaiting || !s.hasWords()) {
      return;
    }
    if (s.isWriting) {
      s.stopWriting();
      s.listener.onWithoutGemini(null);
      hearTheRest(s);
    } else {
      finishNow(s);
    }
  }

  /** After {@link Listener#onNoAnswer}: Gemini gets the same once more. */
  @UiThread
  public static void again () {
    Session s = session;
    if (s != null && s.isWaiting && (s.whole != null || s.isPhoneFirst)) {
      s.isWaiting = false;
      s.geminiError = null;
      askGemini(s);
    }
  }

  private static File newPieceFile (Session s) {
    return new File(s.dir, "piece_" + nextId.incrementAndGet() + ".ogg");
  }

  @SuppressLint("MissingPermission") // checked by the caller
  private static void record (Session s) {
    AudioRecord recorder = null;
    boolean writing = false, heardAny = false, hadSpeech = false;
    boolean mayWrite = s.hearer != PHONE || s.keepsRecording;
    int allFrames = 0;
    File file = null;
    short[] phrase = s.live != null ? new short[XgramSpeechAudio.RATE * 4] : null; // the piece as this phone hears it
    int phraseCount = 0;
    try {
      int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
      if (minBuffer <= 0) {
        minBuffer = 1280;
      }
      recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuffer * 4, FRAME_BYTES * 8));
      recorder.startRecording();
      ByteBuffer frame = ByteBuffer.allocateDirect(FRAME_BYTES).order(ByteOrder.nativeOrder());
      short[] samples = new short[FRAME_BYTES / 2];
      float noise = 0f; // the quiet room's level, followed slowly
      int pieceFrames = 0, pauseFrames = 0;
      final int maxFrames = s.hearer == TELEGRAM ? MAX_PIECE_FRAMES : MAX_PHONE_PIECE_FRAMES;
      long lastLevel = 0;
      while (!s.stop) {
        frame.clear();
        int read = 0;
        while (read < FRAME_BYTES && !s.stop) {
          int n = recorder.read(frame, FRAME_BYTES - read);
          if (n <= 0) {
            throw new IllegalStateException("microphone read " + n);
          }
          read += n;
          frame.position(read);
        }
        if (read < FRAME_BYTES) {
          break;
        }
        frame.rewind();
        frame.asShortBuffer().get(samples);
        double sum = 0;
        for (short sample : samples) {
          sum += (double) sample * sample;
        }
        float rms = (float) Math.sqrt(sum / samples.length);
        noise = noise == 0f ? rms : rms < noise ? noise * .9f + rms * .1f : noise * .998f + rms * .002f;
        boolean speech = rms > Math.max(noise * 2.5f, 350f);

        if (!writing && mayWrite) {
          file = newPieceFile(s);
          writing = N.startRecord(file.getPath(), SAMPLE_RATE) != 0;
          if (!writing) {
            if (s.hearer != PHONE) {
              throw new IllegalStateException("startRecord");
            }
            mayWrite = false; // this phone hears it all the same, only without the recording to go along
            file.delete();
            file = null;
          }
        }
        if (writing) {
          frame.rewind();
          N.writeFrame(frame, FRAME_BYTES);
        }
        if (phrase != null) {
          if (phraseCount + samples.length / 3 > phrase.length) {
            phrase = Arrays.copyOf(phrase, phrase.length * 2);
          }
          for (int i = 0; i + 2 < samples.length; i += 3) { // 48 to 16 kHz
            phrase[phraseCount++] = (short) ((samples[i] + samples[i + 1] + samples[i + 2]) / 3);
          }
        }
        allFrames++;
        pieceFrames++;
        if (speech) {
          hadSpeech = true;
          heardAny = true;
          pauseFrames = 0;
        } else {
          pauseFrames++;
        }

        long now = SystemClock.elapsedRealtime();
        if (now - lastLevel >= 50) {
          lastLevel = now;
          final float level = Math.min(1f, Math.max(0f, (rms - noise) / 4000f));
          UI.post(() -> {
            if (session == s && !s.stop) {
              s.listener.onLevel(level);
            }
          });
        }

        boolean endPiece = (hadSpeech && pauseFrames >= PAUSE_FRAMES && pieceFrames >= MIN_PIECE_FRAMES) || pieceFrames >= maxFrames;
        if (s.hearer != TELEGRAM && hadSpeech && pieceFrames >= LONG_PIECE_FRAMES && pauseFrames >= SHORT_PAUSE_FRAMES) {
          endPiece = true;
        }
        if (!hadSpeech && pieceFrames >= MAX_PIECE_FRAMES / 2) {
          endPiece = true; // a long silence: start over, nothing to send
        }
        if (endPiece) {
          if (s.hearer == TELEGRAM) {
            N.stopRecord(false);
            writing = false;
            finishPiece(s, file, hadSpeech);
            file = null;
          }
          if (phrase != null) {
            if (hadSpeech) {
              hearOnPhone(s, Arrays.copyOf(phrase, phraseCount), phraseCount);
            }
            phraseCount = 0;
          }
          pieceFrames = 0;
          pauseFrames = 0;
          hadSpeech = false;
        }
      }
    } catch (Throwable t) {
      final String error = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
      UI.post(() -> {
        s.lastError = error;
        s.isMicBroken = true;
      });
    } finally {
      if (writing) {
        try {
          N.stopRecord(false);
        } catch (Throwable ignored) { }
      }
      if (recorder != null) {
        try {
          recorder.stop();
        } catch (Throwable ignored) { }
        recorder.release();
      }
    }
    if (phrase != null && phraseCount > 0 && (hadSpeech || (!heardAny && allFrames >= MIN_FRAMES))) { // what was being said when listening stopped
      hearOnPhone(s, Arrays.copyOf(phrase, phraseCount), phraseCount);
    }
    if (file != null && s.hearer == TELEGRAM) {
      finishPiece(s, file, true); // what was being said when listening stopped
    }
    final File whole = s.hearer == GEMINI ? file : null, along = s.hearer == PHONE ? file : null;
    final boolean hasVoice = heardAny || allFrames >= MIN_FRAMES;
    UI.post(() -> {
      s.listeningEnded = true;
      s.endedAt = SystemClock.elapsedRealtime();
      if (session != s) {
        if (whole != null) {
          whole.delete();
        }
        if (along != null) {
          along.delete();
        }
        return;
      }
      s.whole = whole;
      s.along = along;
      if (whole == null || !hasVoice || whole.length() == 0) {
        hearTheRest(s);
      } else if (mayAskGemini()) {
        askGemini(s);
      } else { // Tidy up was turned off meanwhile, and only that had asked Gemini: the voice doesn't go there anymore
        if (s.live == null) { // by itself, that is: nobody else heard it, and Telegram takes only short pieces
          s.geminiError = Lang.getString(R.string.XgramDictateOnlyGemini);
        }
        hearTheRest(s);
      }
    });
  }

  /** Whether the recording may go to Gemini now that it is over: an engine that was picked counts, unless Gemini tidies up. */
  private static boolean mayAskGemini () {
    final int engine = XgramSettings.instance().speechEngine();
    return engine == XgramSettings.SPEECH_AUTO || engine == XgramSettings.SPEECH_GEMINI || XgramTidy.hearsItself();
  }

  /** The longest "Finishing…" waits for the next of the last pieces once listening ended, in ms. */
  private static final long FINISH_TIMEOUT_MS = 8000;
  /** The same for this phone: an old one may be slow, or busy with a voice message. */
  private static final long PHONE_TIMEOUT_MS = 20_000;

  /** Listening ended, and nobody waits for Gemini: the pieces that are missing come in. */
  @UiThread
  private static void hearTheRest (Session s) {
    if (session == s) {
      s.listener.onRecognizing(false);
      checkDone(s);
    }
  }

  /**
   * A piece Telegram is slow to recognize (a busy upload in a big group) kept "Finishing…" up for ever, and the box locked:
   * when nothing came for a while, what arrived so far (pieces' partial texts too) goes in as it is.
   */
  @UiThread
  private static void limitWait (Session s) {
    final int turn = ++s.turn;
    UI.post(() -> {
      if (turn == s.turn && session == s && !s.isWriting && !s.isWaiting) {
        s.isCut = true;
        finishNow(s);
      }
    }, s.hearer == TELEGRAM ? FINISH_TIMEOUT_MS : PHONE_TIMEOUT_MS);
  }

  /** With the whole recording, or with what this phone heard. */
  @UiThread
  private static void askGemini (Session s) {
    s.isWriting = true;
    s.listener.onRecognizing(true);
    final XgramSettings settings = XgramSettings.instance();
    final boolean tidy = settings.tidySpeech();
    final List<XgramTinySpeech.Heard> heard = s.whole == null ? heard(s) : null;
    final String along = heard != null && s.along != null && s.along.length() > 0 && XgramTidy.needsRecording(heard) ? s.along.getPath() : null;
    final boolean isCut = s.isMicBroken || (heard != null && (s.isCut || hasGaps(s)) && !XgramTidy.geminiHears()); // else Gemini gets the sound of what is missing
    final XgramGeminiSpeech.Written result = (exact, meant, error) -> UI.post(() -> {
      if (session != s || !s.isWriting) {
        return;
      }
      s.isWriting = false;
      final boolean hadRecording = s.task != null && s.task.getHadRecording();
      s.task = null;
      final Answer answer = new Answer(heard, hadRecording, s.text(), tidy, exact, meant, error);
      if (answer.written != null) {
        session = null;
        s.end();
        s.listener.onWritten(answer.said, answer.written);
        if (isCut) {
          s.listener.onCut();
        }
        s.listener.onDone(null);
        return;
      }
      if (answer.isNobody) { // it heard nobody: this phone's words, if there are any, are better than none
        if (s.lastError == null) {
          s.lastError = Lang.getString(R.string.XgramVoiceTextNone);
        }
        s.listener.onWithoutGemini(null);
      } else {
        s.geminiError = answer.error;
        s.listener.onWithoutGemini(s.geminiError);
      }
      hearTheRest(s);
    });
    if (s.whole != null) {
      s.task = XgramGeminiSpeech.write(s.whole.getPath(), settings.geminiKey(), settings.speechGeminiModel(), tidy, result);
      return;
    }
    s.task = XgramGeminiSpeech.writeHeard(heard, along, settings.geminiKey(), settings.speechGeminiModel(), null, result); // not half of it in the box: that can be sent or typed in
  }

  /** What came of a question to Gemini: here, and for a recording (XgramVoiceTranscript). */
  static final class Answer {
    /** The words as they were said, and the message; both null when nothing can be used. */
    final @Nullable String said, written;
    /** There was an answer, and it is that nobody spoke. */
    final boolean isNobody;
    /** Why there is no message, when it isn't that. */
    final @Nullable String error;

    /** @param heard what this phone gave it ({@code withRecording}: and that too), null: only the recording; {@code words}: all of that as it shows */
    Answer (@Nullable List<XgramTinySpeech.Heard> heard, boolean withRecording, String words, boolean tidy, @Nullable String exact, @Nullable String meant, @Nullable String error) {
      final boolean isThere = exact != null && meant != null;
      this.isNobody = isThere && exact.isEmpty();
      String written = !isThere || isNobody ? null : heard != null ? XgramTidy.ofHeard(heard, meant, withRecording) : tidy ? XgramTidy.meant(exact, meant) : meant;
      final boolean isInvented = isThere && !isNobody && written == null;
      this.written = written;
      this.said = written == null ? null : heard == null ? exact : words.isEmpty() ? written : words;
      this.error = written != null || isNobody ? null : isInvented ? Lang.getString(R.string.XgramTidyNoAnswer) : error != null ? error : "";
      log("Gemini got " + (heard == null ? "the recording" : withRecording ? "the words and the recording" : "the words") + ": "
        + (isInvented ? "something else came, left out" : isNobody ? "nobody heard" : written == null ? "no answer, " + error : written.equals(said) ? "nothing changed" : "tidied up"));
    }
  }

  /** For the log: how many, and how sure this phone is of them. */
  static String phrases (List<XgramTinySpeech.Heard> all) {
    int clear = 0;
    for (XgramTinySpeech.Heard heard : all) {
      clear += heard.isClear ? 1 : 0;
    }
    return all.size() + " phrases, " + clear + " clear";
  }

  /** Somebody spoke and this phone has no words for it: whoever only gets its words has to know. */
  private static boolean hasGaps (Session s) {
    for (Piece piece : s.pieces) {
      if (piece.heard != null && !piece.heard.missed.isEmpty()) {
        return true;
      }
    }
    return false;
  }

  /** All that this phone has for Gemini; the sound only while Gemini may hear anything. */
  private static List<XgramTinySpeech.Heard> heard (Session s) {
    final boolean withSound = XgramTidy.geminiHears();
    final List<XgramTinySpeech.Heard> all = new ArrayList<>();
    for (Piece piece : s.pieces) {
      XgramTinySpeech.Heard heard = piece.heard;
      if (heard == null) { // it wasn't heard, or not to its end
        heard = new XgramTinySpeech.Heard();
        if (!piece.text.trim().isEmpty()) {
          heard.readings.add(new String[] {null, piece.text.trim()});
        }
        if (withSound && piece.sound != null) {
          heard.missed.add(XgramTinySpeech.wav(piece.sound, 0, piece.sound.length));
        }
      }
      all.add(heard);
    }
    return forGemini(all);
  }

  /** What Gemini may have of it: the sound only while it may hear anything, and nothing of a phrase that is empty then. */
  static List<XgramTinySpeech.Heard> forGemini (List<XgramTinySpeech.Heard> phrases) {
    final boolean withSound = XgramTidy.geminiHears();
    final List<XgramTinySpeech.Heard> all = new ArrayList<>();
    for (XgramTinySpeech.Heard phrase : phrases) {
      final XgramTinySpeech.Heard heard = new XgramTinySpeech.Heard();
      heard.readings.addAll(phrase.readings);
      heard.isClear = phrase.isClear;
      if (withSound) {
        heard.missed.addAll(phrase.missed);
      }
      if (!heard.missed.isEmpty() || !heard.readings.isEmpty()) {
        all.add(heard);
      }
    }
    return all;
  }

  /** The words of a piece this phone hears by itself. */
  private static void hearOnPhone (Session s, short[] data, int count) {
    UI.post(() -> {
      if (session != s || s.live == null) {
        return;
      }
      final Piece piece = new Piece(null);
      piece.sound = s.isPhoneFirst ? data : null;
      s.pieces.add(piece);
      XgramTinySpeech.hearPhrase(s.live, data, count, new XgramTinySpeech.PhraseListener() {
        @Override
        public void onHeard (XgramTinySpeech.Heard heard) {
          if (session == s && !piece.done) {
            piece.heard = heard;
            piece.sound = null;
          }
        }

        @Override
        public void onText (String text, boolean done) {
          if (session != s || piece.done) {
            return;
          }
          piece.text = text;
          piece.done = done;
          s.listener.onText(s.text(), false);
          checkDone(s);
        }

        @Override
        public void onError (String error) {
          if (session != s || piece.done) {
            return;
          }
          piece.done = true;
          s.isCut = true;
          s.lastError = error;
          checkDone(s);
        }
      });
    });
  }

  @UiThread
  private static void finishNow (Session s) {
    if (s.finished || s.isWriting || s.isWaiting || session != s) {
      return;
    }
    for (Piece piece : s.pieces) {
      if (!piece.done) {
        piece.done = true; // its late answer is ignored (the session is over by then); its file goes with it
      }
    }
    checkDone(s);
  }

  /** To Telegram. */
  private static void finishPiece (Session s, File file, boolean hadSpeech) {
    if (!hadSpeech || s.canceled || file.length() == 0) {
      file.delete();
      return;
    }
    UI.post(() -> {
      if (session != s) {
        file.delete();
        return;
      }
      Piece piece = new Piece(file);
      s.pieces.add(piece);
      s.tdlib.send(new TdApi.RecognizeSpeechInFile(new TdApi.InputFileLocal(file.getPath()), piece.recognitionId), (result, error) -> UI.post(() -> {
        piece.done = true;
        file.delete();
        if (session != s) {
          return;
        }
        if (result != null && result.text != null) {
          piece.text = result.text;
        } else if (error != null) {
          s.lastError = "MSG_VOICE_TOO_LONG".equals(error.message) ? Lang.getString(R.string.XgramDictateTooLong) : error.message;
        }
        s.listener.onText(s.text(), false);
        checkDone(s);
      }));
    });
  }

  @UiThread
  private static void checkDone (Session s) {
    if (s.finished || !s.listeningEnded || s.isWriting || s.isWaiting || session != s) {
      return;
    }
    for (Piece piece : s.pieces) {
      if (!piece.done) {
        limitWait(s);
        return;
      }
    }
    if (s.isPhoneFirst && !s.isPhoneFirstOver) {
      s.isPhoneFirstOver = true;
      final List<XgramTinySpeech.Heard> heard = heard(s);
      if (!heard.isEmpty() && XgramTidy.phoneHearsFirst()) { // else it was turned off meanwhile
        log(phrases(heard) + ", all heard " + (SystemClock.elapsedRealtime() - s.endedAt) + " ms after the end");
        if (s.isCut || !XgramTidy.isClean(heard)) {
          askGemini(s);
          return;
        }
        log("nothing to tidy up, Gemini wasn't asked");
        s.listener.onClean();
      }
    }
    String text = s.text();
    if (text.isEmpty() && s.geminiError != null && (s.whole != null || s.isPhoneFirst)) { // nobody has a word of it, but the recording is there
      s.isWaiting = true;
      s.listener.onNoAnswer(s.geminiError);
      return;
    }
    session = null;
    s.end();
    if ((s.isCut || s.isMicBroken || hasGaps(s)) && (!text.isEmpty() || s.lastError == null)) {
      s.listener.onCut();
    }
    if (!text.isEmpty()) {
      s.listener.onText(text, true);
      s.listener.onDone(null);
    } else {
      s.listener.onDone(s.lastError);
    }
  }

  /** TDLib thread: partially recognized text of a piece. */
  public static void onPartialText (TdApi.UpdateSpeechRecognitionInFile update) {
    UI.post(() -> {
      Session s = session;
      if (s == null || update.partialText == null) {
        return;
      }
      for (Piece piece : s.pieces) {
        if (piece.recognitionId == update.recognitionId && !piece.done) {
          piece.text = update.partialText;
          s.listener.onText(s.text(), false);
          checkDone(s); // words still come: the wait begins anew
          return;
        }
      }
    });
  }
}
