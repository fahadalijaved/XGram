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

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A voice message is being recorded, and this phone is the one to hear it (TinyASR is picked, or your phone listens first for
 * Gemini): it hears each phrase while the next one is being said, so only the last one is left once the recording stops. It has the recorder's sound from the first moment on,
 * but hears nothing before the recording is locked: until then it is most likely sent as soon as the finger is lifted.
 * Whatever goes wrong here, the recording itself goes on, and is heard as a whole afterwards ({@link #of} has none then).
 */
public final class XgramHearAhead {
  /** The one that belongs to the recording, from its first moment until it is sent or deleted. */
  private static volatile @Nullable XgramHearAhead current; // set on the main thread

  /** More than this waiting to be heard, in samples: not locked for long, or a phone slower than speech. */
  private static final int MAX_WAITING = 3 * 60 * XgramSpeechAudio.RATE;

  private static final class Piece {
    @Nullable short[] sound; // until it is heard
    @Nullable XgramTinySpeech.Heard heard;
    String text = "";
    boolean isAsked, isDone;
  }

  private final Tdlib tdlib;
  /** Gemini makes the message of what is heard; else the words are used as this phone hears them. */
  private final boolean isForGemini;

  // Only on the recorder's thread
  private boolean isRecording;
  private final Cutter cutter = new Cutter();

  // Only on the main thread
  private final List<Piece> pieces = new ArrayList<>();
  private @Nullable XgramTinySpeech.Live live; // once it may hear
  private boolean isBroken;
  private @Nullable String path; // while the recording is stopped
  private @Nullable XgramTinySpeech.RecordingListener listener;
  private @Nullable Runnable otherwise;

  private XgramHearAhead (Tdlib tdlib, boolean isForGemini) {
    this.tdlib = tdlib;
    this.isForGemini = isForGemini;
  }

  // The recorder

  /** A new recording. Where the library once took the app with it, it isn't asked before the recording is safe. */
  @UiThread
  public static void begin (Tdlib tdlib, boolean isSecret) {
    final XgramHearAhead last = current;
    if (last != null) {
      current = null;
      last.end();
    }
    try {
      if (!XgramTinySpeech.hasCrashed() && XgramSettings.instance().transcribeOwn()) {
        final boolean isForGemini = !isSecret && XgramTidy.phoneHearsFirst();
        if (isForGemini || (XgramTinySpeech.isChosen() && XgramTinySpeech.isReady() && (isSecret || !XgramTidy.hearsItself()))) {
          current = new XgramHearAhead(tdlib, isForGemini);
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: can't hear while recording", t);
    }
  }

  /** The recording goes on after a stop. */
  @UiThread
  public static void goOn () {
    final XgramHearAhead ahead = current;
    if (ahead != null) {
      ahead.path = null;
      ahead.listener = null;
      ahead.otherwise = null;
    }
  }

  /** It is locked: the hands are free, and the words will be shown. */
  @UiThread
  public static void hear () {
    final XgramHearAhead ahead = current;
    if (ahead != null) {
      ahead.hearWaiting();
      if (ahead.isForGemini) {
        XgramGeminiSpeech.warmUp(); // it is asked the moment the recording stops
      }
    }
  }

  /** The recording is sent or deleted. */
  @UiThread
  public static void drop () {
    final XgramHearAhead ahead = current;
    if (ahead != null) {
      ahead.end();
    }
  }

  /** Recorder's thread: the microphone is on. The recorder tells the one it gets here about all that follows. */
  public static @Nullable XgramHearAhead onStart () {
    final XgramHearAhead ahead = current;
    if (ahead != null) {
      ahead.isRecording = true;
    }
    return ahead;
  }

  /** Recorder's thread: 48 kHz, 16 bit, mono. The buffer stays as it is. */
  public void onSound (ByteBuffer buffer, int length) {
    if (!isRecording) {
      return;
    }
    try {
      add(buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer(), length / 2);
    } catch (Throwable t) {
      isRecording = false;
      Log.w("XGram: can't hear while recording", t);
      UI.post(this::giveUp);
    }
  }

  /** Recorder's thread: the microphone is off. */
  public void onStop () {
    if (isRecording) {
      isRecording = false;
      cut();
    }
  }

  /** The recording is at [path] and can be heard; it may still go on. Any thread. */
  public void onSaved (String path) {
    UI.post(() -> this.path = path);
  }

  /** Nobody will ask for its words anymore. Any thread. */
  public void end () {
    UI.post(() -> {
      if (current == this) {
        current = null;
      }
      listener = null;
      otherwise = null;
      giveUp();
    });
  }

  private void add (ShortBuffer sound, int count) {
    for (int i = Math.min(count, sound.remaining()); i > 0; i--) {
      final short[] phrase = cutter.add(sound.get());
      if (phrase != null) {
        addPhrase(phrase);
      }
    }
  }

  /** What was said until now is a phrase. */
  private void cut () {
    final short[] phrase = cutter.end();
    if (phrase != null) {
      addPhrase(phrase);
    }
  }

  private void addPhrase (short[] sound) {
    UI.post(() -> {
      if (isBroken) {
        return;
      }
      final Piece piece = new Piece();
      piece.sound = sound;
      pieces.add(piece);
      int waiting = 0;
      for (Piece other : pieces) {
        waiting += other.sound != null ? other.sound.length : 0;
      }
      if (waiting > MAX_WAITING) {
        giveUp();
      } else if (live != null) {
        hearWaiting();
      }
    });
  }

  /**
   * Cuts what is being said into phrases the way {@link XgramTinySpeech} cuts a finished recording: at a pause, or after
   * 12 seconds at the quietest moment of the last four. How loud the room and the voice are is known from what came so far.
   */
  static final class Cutter {
    private static final int FRAME = XgramSpeechAudio.RATE / 50; // 20 ms
    private static final int PAUSE = 20, SHORTEST = 75, LONGEST = 600, LOOK_BACK = 200; // frames
    /** Until then no pause ends a phrase: the room isn't known yet, and a word could be taken for it. */
    private static final int UNKNOWN = 200;
    private static final int ROOM = 3000; // the last minute

    private short[] data = new short[FRAME * (LONGEST + 1)];
    private int count;
    private final float[] levels = new float[LONGEST + 2]; // of the frames in data
    private int frames, pause;
    private final float[] room = new float[ROOM];
    private int heard; // frames in all
    private float loud;
    private boolean hadLoud;
    private int sum, inSum; // three samples of 48 kHz are one of 16
    private final XgramTinySpeech.Loudness loudness = new XgramTinySpeech.Loudness();

    /** @return a phrase, when one ends here */
    @Nullable short[] add (short sample) {
      sum += sample;
      if (++inSum < 3) {
        return null;
      }
      data[count++] = (short) (sum / 3);
      sum = inSum = 0;
      if (count < (frames + 1) * FRAME) {
        return null;
      }
      loudness.add(data, frames * FRAME, FRAME);
      double power = 0;
      for (int i = frames * FRAME; i < count; i++) {
        power += (double) data[i] * data[i];
      }
      final float level = (float) Math.sqrt(power / FRAME);
      room[heard++ % ROOM] = level;
      if (heard % 25 == 0) {
        final float[] sorted = Arrays.copyOf(room, Math.min(heard, ROOM));
        Arrays.sort(sorted);
        loud = Math.max(sorted[sorted.length / 5] * 2.5f, 300f / loudness.gain());
      }
      levels[frames++] = level;
      if (heard >= UNKNOWN && level > loud) {
        hadLoud = true;
        pause = 0;
      } else {
        pause++;
      }
      if (hadLoud && heard >= UNKNOWN && pause >= PAUSE && frames > SHORTEST) {
        return cut(frames - PAUSE / 2);
      }
      if (frames > LONGEST) {
        int at = frames - 1;
        for (int back = at; back > frames - 1 - LOOK_BACK; back--) {
          if (levels[back] < levels[at]) {
            at = back;
          }
        }
        return cut(at);
      }
      return null;
    }

    /** @return what is left, however short */
    @Nullable short[] end () {
      sum = inSum = 0;
      final short[] phrase = count > 0 ? louder(count) : null;
      count = frames = pause = 0;
      return phrase;
    }

    private short[] cut (int at) {
      final short[] phrase = louder(at * FRAME);
      count -= phrase.length;
      frames -= at;
      System.arraycopy(data, phrase.length, data, 0, count);
      System.arraycopy(levels, at, levels, 0, frames);
      pause = 0;
      return phrase;
    }

    private short[] louder (int length) {
      final short[] phrase = Arrays.copyOf(data, length);
      XgramTinySpeech.makeLouder(phrase, length, loudness.gain());
      return phrase;
    }
  }

  // Hearing

  private void hearWaiting () {
    if (isBroken) {
      return;
    }
    if (live == null) {
      live = new XgramTinySpeech.Live(tdlib, isForGemini);
    }
    for (Piece piece : pieces) {
      if (!piece.isAsked) {
        piece.isAsked = true;
        final short[] sound = piece.sound;
        XgramTinySpeech.hearPhrase(live, sound, sound.length, true, new XgramTinySpeech.PhraseListener() {
          @Override
          public void onHeard (XgramTinySpeech.Heard heard) {
            piece.heard = heard;
          }

          @Override
          public void onText (String text, boolean isDone) {
            if (isBroken) {
              return;
            }
            piece.text = text;
            if (isDone) {
              if (piece.heard == null) { // no words, and it couldn't be looked at any closer
                piece.heard = new XgramTinySpeech.Heard();
                if (isForGemini) {
                  piece.heard.missed.add(XgramTinySpeech.wav(sound, 0, sound.length));
                }
              }
              piece.isDone = true;
              piece.sound = null;
            }
            tell();
          }

          @Override
          public void onError (String error) {
            giveUp();
          }
        });
      }
    }
  }

  private void giveUp () {
    if (isBroken) {
      return;
    }
    isBroken = true;
    if (live != null) {
      live.isOver = true;
    }
    pieces.clear();
    final Runnable otherwise = this.otherwise;
    listener = null;
    this.otherwise = null;
    if (otherwise != null) {
      otherwise.run();
    }
  }

  private void tell () {
    final XgramTinySpeech.RecordingListener listener = this.listener;
    if (listener == null) {
      return;
    }
    String text = "";
    final List<XgramTinySpeech.Heard> all = new ArrayList<>();
    boolean isDone = true;
    for (Piece piece : pieces) {
      final String words = piece.text.trim();
      if (!words.isEmpty()) {
        text = XgramTinySpeech.join(text, words);
      }
      if (!piece.isDone) {
        isDone = false;
      } else if (!piece.heard.readings.isEmpty() || !piece.heard.missed.isEmpty()) {
        all.add(piece.heard);
      }
    }
    if (!isDone) {
      listener.onText(text, false);
    } else if (text.isEmpty() && all.isEmpty()) {
      giveUp(); // the whole recording once more, before it says that nobody spoke
    } else {
      this.listener = null;
      this.otherwise = null;
      listener.onHeard(all);
      listener.onText(XgramTinySpeech.withoutCut(text), true);
    }
  }

  // The words

  /** What this phone has heard of the recording at [path] so far; null: nothing, it has to be heard as a whole. */
  @UiThread
  static @Nullable XgramHearAhead of (Tdlib tdlib, @Nullable String path, boolean isForGemini) {
    final XgramHearAhead ahead = current;
    return ahead != null && !ahead.isBroken && ahead.isForGemini == isForGemini && ahead.tdlib == tdlib && path != null && path.equals(ahead.path) && !ahead.pieces.isEmpty() ? ahead : null;
  }

  /** The words so far, and all of them once the last phrase is heard. [otherwise]: it didn't work out, the listener gets nothing. */
  @UiThread
  void listen (XgramTinySpeech.RecordingListener listener, Runnable otherwise) {
    this.listener = listener;
    this.otherwise = otherwise;
    int done = 0;
    for (Piece piece : pieces) {
      done += piece.isDone ? 1 : 0;
    }
    XgramDictation.log(done + " of " + pieces.size() + " phrases heard while recording");
    hearWaiting();
    UI.post(this::tell);
  }
}
