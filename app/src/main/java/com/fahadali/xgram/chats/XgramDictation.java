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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.N;
import org.thunderdog.challegram.helper.Recorder;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Voice typing (Telegram Premium), like official Telegram: the microphone is recorded into a voice file (Opus, as voice
 * messages), then Telegram's speech recognition turns it into text (TDLib recognizeSpeechInFile), the partial text
 * arriving as it is recognized (updateSpeechRecognitionInFile). One dictation at a time.
 */
public final class XgramDictation {
  private XgramDictation () { }

  public interface Listener {
    /** Text so far (partial), or the final text. */
    void onText (String text, boolean isFinal);
    /** Recording ended and recognition started. */
    void onRecognizing ();
    /** Nothing to show: canceled, too short, failed ([error] set) or no speech. */
    void onDone (@Nullable String error);
  }

  private static final int SAMPLE_RATE = 48000;
  private static final int FRAME_BYTES = 1920; // 20 ms of 48 kHz 16-bit mono
  private static final long MIN_DURATION_MS = 700;
  /** Long recordings are stopped here (Telegram limits how long recognized audio may be). */
  public static final long MAX_DURATION_MS = 120_000;

  private static final AtomicLong nextId = new AtomicLong(SystemClock.elapsedRealtime());

  @Nullable private static Session session;

  private static final class Session {
    final Tdlib tdlib;
    final Listener listener;
    final long recognitionId = nextId.incrementAndGet();
    final File file;
    volatile boolean stop, canceled;
    long startTime;
    boolean recognizing;

    Session (Tdlib tdlib, Listener listener, File file) {
      this.tdlib = tdlib;
      this.listener = listener;
      this.file = file;
    }
  }

  public static boolean isActive () {
    return session != null;
  }

  public static boolean isListening () {
    Session s = session;
    return s != null && !s.recognizing;
  }

  /** Starts listening; false when it can't (another dictation or a voice message is being recorded). */
  @UiThread
  public static boolean start (Tdlib tdlib, Listener listener) {
    if (session != null || Recorder.instance().isRecording()) {
      return false;
    }
    File dir = new File(org.thunderdog.challegram.unsorted.AppContext.get().getCacheDir(), "xgram_dictation");
    if (!dir.exists() && !dir.mkdirs()) {
      return false;
    }
    Session s = new Session(tdlib, listener, new File(dir, s_name()));
    session = s;
    s.startTime = SystemClock.elapsedRealtime();
    Thread thread = new Thread(() -> record(s), "XgramDictation");
    thread.start();
    UI.post(() -> {
      if (session == s && !s.recognizing) {
        stop(); // the longest a dictation records
      }
    }, MAX_DURATION_MS);
    return true;
  }

  private static String s_name () {
    return "dictation_" + nextId.incrementAndGet() + ".ogg";
  }

  /** Stops listening and turns what was said into text. */
  @UiThread
  public static void stop () {
    Session s = session;
    if (s != null && !s.recognizing) {
      s.recognizing = true;
      s.stop = true;
      if (SystemClock.elapsedRealtime() - s.startTime < MIN_DURATION_MS) {
        s.canceled = true;
      }
    }
  }

  /** Stops without any text (recording or recognizing). */
  @UiThread
  public static void cancel () {
    Session s = session;
    if (s != null) {
      s.canceled = true;
      s.stop = true;
      s.recognizing = true;
      session = null;
      s.listener.onDone(null);
    }
  }

  @SuppressLint("MissingPermission") // checked by the caller
  private static void record (Session s) {
    AudioRecord recorder = null;
    boolean started = false;
    try {
      int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
      if (minBuffer <= 0) {
        minBuffer = 1280;
      }
      recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuffer * 10);
      if (N.startRecord(s.file.getPath(), SAMPLE_RATE) == 0) {
        throw new IllegalStateException("startRecord");
      }
      started = true;
      recorder.startRecording();
      ByteBuffer read = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder());
      ByteBuffer frame = ByteBuffer.allocateDirect(FRAME_BYTES).order(ByteOrder.nativeOrder());
      while (!s.stop) {
        read.clear();
        int length = recorder.read(read, read.capacity());
        if (length <= 0) {
          break;
        }
        read.limit(length);
        while (read.hasRemaining()) {
          int oldLimit = -1;
          if (read.remaining() > frame.remaining()) {
            oldLimit = read.limit();
            read.limit(read.position() + frame.remaining());
          }
          frame.put(read);
          if (!frame.hasRemaining()) {
            N.writeFrame(frame, FRAME_BYTES);
            frame.rewind();
          }
          if (oldLimit != -1) {
            read.limit(oldLimit);
          }
        }
      }
      if (frame.position() > 0) {
        N.writeFrame(frame, frame.position());
      }
    } catch (Throwable t) {
      s.canceled = true;
      UI.post(() -> finish(s, t.getMessage() != null ? t.getMessage() : "recording failed"));
    } finally {
      if (started) {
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
    UI.post(() -> recognize(s));
  }

  @UiThread
  private static void recognize (Session s) {
    if (session != s) {
      s.file.delete();
      return;
    }
    if (s.canceled || !s.file.isFile() || s.file.length() == 0) {
      finish(s, null);
      return;
    }
    s.recognizing = true;
    s.listener.onRecognizing();
    s.tdlib.send(new TdApi.RecognizeSpeechInFile(new TdApi.InputFileLocal(s.file.getPath()), s.recognitionId), (result, error) -> UI.post(() -> {
      if (session != s) {
        return;
      }
      if (result != null && result.text != null && !result.text.trim().isEmpty()) {
        session = null;
        s.file.delete();
        s.listener.onText(result.text.trim(), true);
        s.listener.onDone(null);
      } else {
        finish(s, error != null ? error.message : null);
      }
    }));
  }

  @UiThread
  private static void finish (Session s, @Nullable String error) {
    s.file.delete();
    if (session == s) {
      session = null;
      s.listener.onDone(error);
    }
  }

  /** TDLib thread: partially recognized text of the running dictation. */
  public static void onPartialText (TdApi.UpdateSpeechRecognitionInFile update) {
    UI.post(() -> {
      Session s = session;
      if (s != null && s.recognitionId == update.recognitionId && update.partialText != null && !update.partialText.isEmpty()) {
        s.listener.onText(update.partialText, false);
      }
    });
  }
}
