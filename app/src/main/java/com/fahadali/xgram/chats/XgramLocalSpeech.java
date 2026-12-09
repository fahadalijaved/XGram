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

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.annotation.UiThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

/**
 * Voice and round video messages turned into text on the phone, free and without Telegram Premium: the file's audio is
 * decoded (MediaExtractor + MediaCodec), mixed to 16 kHz mono and streamed into Android's speech recognition
 * (on-device when the phone has it) as its audio source, in a segmented session so long messages are heard to the end.
 * Android 13 and newer (a recognizer that takes an audio source).
 */
public final class XgramLocalSpeech {
  private XgramLocalSpeech () { }

  public interface Listener {
    /** The text so far; [done] once the whole message was heard. Main thread. */
    void onText (String text, boolean done);
    /** It failed: a message to show. Main thread. */
    void onError (String message);
  }

  private static final int RATE = 16000;

  public static boolean isSupported () {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isRecognitionAvailable(AppContext.get());
  }

  /** Downloads [file] if needed, then transcribes it. */
  public static void transcribe (Tdlib tdlib, TdApi.File file, Listener listener) {
    if (!isSupported()) {
      UI.post(() -> listener.onError(Lang.getString(R.string.XgramLocalSpeechUnsupported)));
      return;
    }
    if (file.local != null && file.local.isDownloadingCompleted) {
      UI.post(() -> start(file.local.path, listener));
      return;
    }
    tdlib.send(new TdApi.DownloadFile(file.id, 32, 0, 0, true), (downloaded, error) -> UI.post(() -> {
      if (downloaded != null && downloaded.local != null && downloaded.local.isDownloadingCompleted) {
        start(downloaded.local.path, listener);
      } else {
        listener.onError(error != null ? error.message : Lang.getString(R.string.XgramTranscriptFailed));
      }
    }));
  }

  @UiThread
  private static void start (String path, Listener listener) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      new Session(path, listener).start();
    }
  }

  @RequiresApi(Build.VERSION_CODES.TIRAMISU)
  private static final class Session implements RecognitionListener {
    private final String path;
    private final Listener listener;
    private final ArrayList<String> segments = new ArrayList<>();
    private String partial = "";
    private SpeechRecognizer recognizer;
    private Intent intent;
    private ParcelFileDescriptor readEnd;
    private volatile boolean finished;
    private final Runnable timeout = () -> finish(null);
    /** Ways to ask, tried in order while the phone refuses (some recognizers turn down some of them, e.g. error 10). */
    private static final int ON_DEVICE = 1, SEGMENTED = 2;
    private int[] modes;
    private int attempt;
    /** Bumped on each retry: the previous try's decoder stops. */
    private volatile int generation;

    Session (String path, Listener listener) {
      this.path = path;
      this.listener = listener;
    }

    void start () {
      final Context context = AppContext.get();
      final boolean onDevice = SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
      modes = onDevice ?
        new int[] {ON_DEVICE | SEGMENTED, SEGMENTED, ON_DEVICE, 0} :
        new int[] {SEGMENTED, 0};
      attempt = 0;
      UI.post(timeout, 15 * 60 * 1000); // a hung recognizer never keeps the button busy forever
      run();
    }

    private void run () {
      if (finished) {
        return;
      }
      final Context context = AppContext.get();
      final int mode = modes[attempt];
      final int gen = generation;
      final ParcelFileDescriptor[] pipe;
      try {
        pipe = ParcelFileDescriptor.createPipe();
      } catch (IOException e) {
        finish(Lang.getString(R.string.XgramTranscriptFailed));
        return;
      }
      readEnd = pipe[0];
      try {
        recognizer = (mode & ON_DEVICE) != 0 ?
          SpeechRecognizer.createOnDeviceSpeechRecognizer(context) : SpeechRecognizer.createSpeechRecognizer(context);
      } catch (Throwable t) {
        try {
          pipe[1].close();
        } catch (IOException ignored) { }
        retryOr(Lang.getString(R.string.XgramTranscriptFailed));
        return;
      }
      recognizer.setRecognitionListener(this);
      intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
      intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
      intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
      intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
      intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd);
      intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
      intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE);
      intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
      if ((mode & SEGMENTED) != 0) {
        intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
      }
      recognizer.startListening(intent);
      final ParcelFileDescriptor writeEnd = pipe[1];
      new Thread(() -> decode(writeEnd, gen), "XgramLocalSpeech").start();
    }

    /** Nothing heard yet: asks again the next way, else fails with [error]. */
    @UiThread
    private void retryOr (String error) {
      if (finished) {
        return;
      }
      if (segments.isEmpty() && partial.isEmpty() && attempt + 1 < modes.length) {
        generation++;
        if (recognizer != null) {
          try {
            recognizer.destroy();
          } catch (Throwable ignored) { }
          recognizer = null;
        }
        if (readEnd != null) {
          try {
            readEnd.close();
          } catch (IOException ignored) { }
        }
        attempt++;
        UI.post(this::run, 400); // give the speech service a moment to let go of the last try
      } else if (!segments.isEmpty() || !partial.isEmpty()) {
        finish(null);
      } else {
        finish(error);
      }
    }

    /** The file's audio as 16 kHz mono 16-bit PCM into [writeEnd]; closing it ends the session. */
    private void decode (ParcelFileDescriptor writeEnd, int gen) {
      MediaExtractor extractor = new MediaExtractor();
      MediaCodec codec = null;
      try (OutputStream out = new FileOutputStream(writeEnd.getFileDescriptor())) {
        extractor.setDataSource(path);
        MediaFormat format = null;
        for (int i = 0; i < extractor.getTrackCount(); i++) {
          MediaFormat f = extractor.getTrackFormat(i);
          String mime = f.getString(MediaFormat.KEY_MIME);
          if (mime != null && mime.startsWith("audio/")) {
            extractor.selectTrack(i);
            format = f;
            break;
          }
        }
        if (format == null) {
          throw new IOException("no audio");
        }
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
        codec.configure(format, null, null, 0);
        codec.start();
        int rate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
        int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean inputDone = false, outputDone = false;
        long sum = 0;
        int count = 0;
        double position = 0; // in source frames, where the next 16 kHz sample ends
        long sourceFrame = 0;
        byte[] chunk = new byte[8192];
        int chunkSize = 0;
        while (!outputDone && !finished && gen == generation) {
          if (!inputDone) {
            int in = codec.dequeueInputBuffer(10000);
            if (in >= 0) {
              ByteBuffer buffer = codec.getInputBuffer(in);
              int size = buffer != null ? extractor.readSampleData(buffer, 0) : -1;
              if (size < 0) {
                codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                inputDone = true;
              } else {
                codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                extractor.advance();
              }
            }
          }
          int outIndex = codec.dequeueOutputBuffer(info, 10000);
          if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            MediaFormat f = codec.getOutputFormat();
            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            channels = Math.max(1, f.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
          } else if (outIndex >= 0) {
            ByteBuffer buffer = codec.getOutputBuffer(outIndex);
            if (buffer != null && info.size > 0) {
              buffer.position(info.offset);
              buffer.limit(info.offset + info.size);
              java.nio.ShortBuffer samples = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
              final double step = (double) rate / RATE;
              while (samples.remaining() >= channels) {
                int mixed = 0;
                for (int c = 0; c < channels; c++) {
                  mixed += samples.get();
                }
                sum += mixed / channels;
                count++;
                sourceFrame++;
                if (sourceFrame >= position + step) {
                  position += step;
                  int value = (int) (sum / count);
                  sum = 0;
                  count = 0;
                  chunk[chunkSize++] = (byte) (value & 0xff);
                  chunk[chunkSize++] = (byte) ((value >> 8) & 0xff);
                  if (chunkSize == chunk.length) {
                    out.write(chunk, 0, chunkSize);
                    chunkSize = 0;
                  }
                }
              }
            }
            codec.releaseOutputBuffer(outIndex, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true;
            }
          }
        }
        if (chunkSize > 0) {
          out.write(chunk, 0, chunkSize);
        }
        // a second of silence so the last words are not cut off
        out.write(new byte[RATE * 2]);
      } catch (Throwable t) {
        if (!finished && gen == generation) {
          UI.post(() -> {
            if (gen == generation) {
              finish(segments.isEmpty() ? Lang.getString(R.string.XgramTranscriptFailed) : null);
            }
          });
        }
      } finally {
        if (codec != null) {
          try {
            codec.stop();
          } catch (Throwable ignored) { }
          codec.release();
        }
        extractor.release();
        try {
          writeEnd.close();
        } catch (IOException ignored) { }
      }
    }

    private String text () {
      StringBuilder b = new StringBuilder();
      for (String s : segments) {
        if (b.length() > 0) b.append(' ');
        b.append(s);
      }
      if (!partial.isEmpty()) {
        if (b.length() > 0) b.append(' ');
        b.append(partial);
      }
      return b.toString();
    }

    @UiThread
    private void finish (@Nullable String error) {
      if (finished) {
        return;
      }
      finished = true;
      UI.removePendingRunnable(timeout);
      if (recognizer != null) {
        try {
          recognizer.destroy();
        } catch (Throwable ignored) { }
      }
      if (readEnd != null) {
        try {
          readEnd.close();
        } catch (IOException ignored) { }
      }
      if (error != null) {
        listener.onError(error);
      } else {
        partial = "";
        listener.onText(text(), true);
      }
    }

    @Nullable
    private static String first (Bundle results) {
      ArrayList<String> list = results != null ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
      return list != null && !list.isEmpty() && list.get(0) != null ? list.get(0).trim() : null;
    }

    @Override public void onReadyForSpeech (Bundle params) { }
    @Override public void onBeginningOfSpeech () { }
    @Override public void onRmsChanged (float rmsdB) { }
    @Override public void onBufferReceived (byte[] buffer) { }
    @Override public void onEndOfSpeech () { }
    @Override public void onEvent (int eventType, Bundle params) { }

    @Override
    public void onPartialResults (Bundle partialResults) {
      if (finished) return;
      String s = first(partialResults);
      if (s != null) {
        partial = s;
        listener.onText(text(), false);
      }
    }

    @Override
    public void onSegmentResults (Bundle segmentResults) {
      if (finished) return;
      String s = first(segmentResults);
      partial = "";
      if (s != null && !s.isEmpty()) {
        segments.add(s);
      }
      listener.onText(text(), false);
    }

    @Override
    public void onEndOfSegmentedSession () {
      finish(null);
    }

    @Override
    public void onResults (Bundle results) {
      if (finished) return;
      String s = first(results);
      partial = "";
      if (s != null && !s.isEmpty()) {
        segments.add(s);
      }
      finish(null);
    }

    @Override
    public void onError (int error) {
      if (finished) return;
      switch (error) {
        case SpeechRecognizer.ERROR_NO_MATCH:
        case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
          finish(null); // nothing (more) was said
          break;
        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
          finish(Lang.getString(R.string.XgramLocalSpeechMic));
          break;
        case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
        case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE: {
          if ((modes[attempt] & ON_DEVICE) != 0) {
            try {
              recognizer.triggerModelDownload(intent);
            } catch (Throwable ignored) { }
          }
          retryOr(Lang.getString(R.string.XgramLocalSpeechModel));
          break;
        }
        default:
          retryOr(Lang.getString(R.string.XgramTranscriptFailed) + " (" + error + ")");
          break;
      }
    }
  }
}
