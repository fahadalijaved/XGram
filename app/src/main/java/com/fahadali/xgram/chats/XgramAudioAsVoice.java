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

import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.N;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.tool.UI;

import java.io.File;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.lambda.RunnableData;
import tgx.td.Td;

/**
 * Songs and recordings from the phone as voice messages (hold Send > As a voice message: in the attach menu's File, or while
 * they wait above the message box). Telegram takes MP3,
 * M4A and Ogg Opus in one channel (what other apps record) as they are: only the waveform is read from them. Other Ogg files,
 * songs mostly, are made into that first (XgramVoiceFile).
 */
public final class XgramAudioAsVoice {
  private XgramAudioAsVoice () { }

  public static final class Sound {
    final String path;
    final @Nullable String mime;
    final long duration; // milliseconds, 0: not known yet

    public Sound (String path, @Nullable String mime, long duration) {
      this.path = path;
      this.mime = mime;
      this.duration = duration;
    }
  }

  /** Of a longer one the waveform stays flat: reading all of it would keep the user waiting. */
  private static final int MAX_WAVEFORM_SECONDS = 15 * 60;

  /** By its name: a file that can go as a voice message. */
  public static boolean fits (@Nullable String path) {
    final String name = path != null ? path.toLowerCase(Locale.ROOT) : "";
    return name.startsWith("/") && (name.endsWith(".mp3") || name.endsWith(".m4a") || isOgg(name));
  }

  private static boolean isOgg (String name) {
    return name.endsWith(".ogg") || name.endsWith(".oga") || name.endsWith(".opus");
  }

  /** The messages to send, in order, on the main thread; what turned out to be something else goes as it always did. */
  @UiThread
  public static void prepare (@NonNull List<Sound> sounds, @Nullable TdApi.FormattedText lastCaption, @NonNull RunnableData<TdApi.InputMessageContent[]> onReady) {
    final Runnable busy = () -> UI.showToast(R.string.XgramAsVoiceBusy, Toast.LENGTH_SHORT);
    UI.post(busy, 600);
    // Its own thread: a long song takes a while, and the app's background thread has other work
    QUEUE.execute(() -> {
      final TdApi.InputMessageContent[] out = new TdApi.InputMessageContent[sounds.size()];
      for (int i = 0; i < out.length; i++) {
        out[i] = content(sounds.get(i), i == out.length - 1 && !Td.isEmpty(lastCaption) ? lastCaption : null);
      }
      UI.post(() -> {
        UI.cancel(busy);
        onReady.runWithData(out);
      });
    });
  }

  /** One after the other, in the order they were sent. */
  private static final ThreadPoolExecutor QUEUE = new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> new Thread(r, "XgramAsVoice"));
  static {
    QUEUE.allowCoreThreadTimeOut(true);
  }

  private static TdApi.InputMessageContent content (Sound sound, @Nullable TdApi.FormattedText caption) {
    long duration = sound.duration;
    boolean isVoice = !isOgg(sound.path.toLowerCase(Locale.ROOT));
    final MediaExtractor extractor = new MediaExtractor();
    try {
      extractor.setDataSource(sound.path);
      for (int i = 0; i < extractor.getTrackCount(); i++) {
        final MediaFormat format = extractor.getTrackFormat(i);
        final String mime = format.getString(MediaFormat.KEY_MIME);
        if (mime != null && mime.startsWith("audio/")) {
          isVoice |= MediaFormat.MIMETYPE_AUDIO_OPUS.equals(mime) && format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1;
          if (duration <= 0 && format.containsKey(MediaFormat.KEY_DURATION)) {
            duration = format.getLong(MediaFormat.KEY_DURATION) / 1000;
          }
          break;
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: what sound is it?", t);
    } finally {
      extractor.release();
    }
    final int seconds = (int) Math.max(1, Math.round(duration / 1000d));
    final File converted = isVoice ? null : XgramVoiceFile.convert(sound.path);
    isVoice |= converted != null;
    final TdApi.InputFile file = converted != null ? TD.createInputFile(converted.getPath(), "audio/ogg") : TD.createInputFile(sound.path, sound.mime);
    if (!isVoice) {
      return new TdApi.InputMessageAudio(new TdApi.InputAudio(file, null, seconds, null, null), caption);
    }
    return new TdApi.InputMessageVoiceNote(new TdApi.InputVoiceNote(file, seconds, seconds <= MAX_WAVEFORM_SECONDS ? waveform(sound.path) : new byte[0]), caption, null);
  }

  private static byte[] waveform (String path) {
    final Peaks peaks = new Peaks();
    try {
      XgramSpeechAudio.decode(path, peaks, () -> false);
      final byte[] waveform = peaks.count > 0 ? N.getWaveform2(peaks.data, peaks.count) : null;
      return waveform != null ? waveform : new byte[0];
    } catch (Throwable t) {
      Log.w("XGram: no waveform", t);
      return new byte[0];
    }
  }

  /** The loudest moment of each twentieth of a second. */
  private static final class Peaks extends OutputStream {
    private static final int BLOCK = XgramSpeechAudio.RATE / 20;

    short[] data = new short[1024];
    int count;
    private int low = -1, peak, inBlock;

    @Override
    public void write (int b) {
      if (low == -1) {
        low = b & 0xff;
        return;
      }
      peak = Math.max(peak, Math.abs((int) (short) (low | b << 8)));
      low = -1;
      if (++inBlock == BLOCK) {
        if (count == data.length) {
          data = Arrays.copyOf(data, count * 2);
        }
        data[count++] = (short) Math.min(peak, Short.MAX_VALUE);
        peak = inBlock = 0;
      }
    }

    @Override
    public void write (byte[] b, int off, int len) {
      for (int i = off; i < off + len; i++) {
        write(b[i]);
      }
    }
  }
}
