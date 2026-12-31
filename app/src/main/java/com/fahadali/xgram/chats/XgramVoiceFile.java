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

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * A sound as Telegram's voice messages want it: Ogg with Opus in one channel. Songs saved as Ogg have two (or are Vorbis), and
 * would arrive as a song. The phone's own encoder does it: the app's (N.startRecord) has room for one recording at a time, and
 * the user may be making one.
 */
final class XgramVoiceFile {
  private XgramVoiceFile () { }

  private static final int RATE = 48000, BIT_RATE = 64000;
  private static final int WAIT_US = 10000, MAX_WAITS = 1000; // ten seconds without any progress: it hangs
  private static final long KEEP_MS = 24 * 60 * 60 * 1000L; // sent long before that

  /** The new file, or null when this phone can't. Not on the main thread. */
  static File convert (String path) {
    final File folder = new File(AppContext.get().getCacheDir(), "xgram_as_voice");
    final File[] old = folder.listFiles();
    if (old != null) {
      final long now = System.currentTimeMillis();
      for (File file : old) {
        if (now - file.lastModified() > KEEP_MS) {
          //noinspection ResultOfMethodCallIgnored
          file.delete();
        }
      }
    }
    File out = null;
    try {
      if (!folder.isDirectory() && !folder.mkdirs()) {
        throw new IOException("no folder");
      }
      out = File.createTempFile("voice", ".ogg", folder);
      convert(path, out.getPath());
      if (!isVoice(out.getPath())) {
        throw new IOException("not a voice message");
      }
      return out;
    } catch (Throwable t) {
      Log.w("XGram: no voice message from a sound", t);
      if (out != null) {
        //noinspection ResultOfMethodCallIgnored
        out.delete();
      }
      return null;
    }
  }

  /** Whether the file is Opus in one channel already. */
  static boolean isVoice (String path) {
    final MediaExtractor extractor = new MediaExtractor();
    try {
      extractor.setDataSource(path);
      final MediaFormat format = selectAudio(extractor);
      return format != null && MediaFormat.MIMETYPE_AUDIO_OPUS.equals(format.getString(MediaFormat.KEY_MIME)) && format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1;
    } catch (Throwable t) {
      Log.w("XGram: what sound is it?", t);
      return false;
    } finally {
      extractor.release();
    }
  }

  private static MediaFormat selectAudio (MediaExtractor extractor) {
    for (int i = 0; i < extractor.getTrackCount(); i++) {
      final MediaFormat format = extractor.getTrackFormat(i);
      final String mime = format.getString(MediaFormat.KEY_MIME);
      if (mime != null && mime.startsWith("audio/")) {
        extractor.selectTrack(i);
        return format;
      }
    }
    return null;
  }

  private static void convert (String from, String to) throws IOException {
    final MediaExtractor extractor = new MediaExtractor();
    MediaCodec decoder = null;
    Writer writer = null;
    try {
      extractor.setDataSource(from);
      final MediaFormat format = selectAudio(extractor);
      if (format == null) {
        throw new IOException("no audio");
      }
      decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
      decoder.configure(format, null, null, 0);
      decoder.start();
      writer = new Writer(to);
      int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE), channels = Math.max(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
      final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      boolean inputDone = false;
      int waits = 0;
      while (true) {
        if (!inputDone) {
          final int in = decoder.dequeueInputBuffer(0);
          if (in >= 0) {
            final ByteBuffer buffer = decoder.getInputBuffer(in);
            final int size = buffer != null ? extractor.readSampleData(buffer, 0) : -1;
            if (size < 0) {
              decoder.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
              inputDone = true;
            } else {
              decoder.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
              extractor.advance();
            }
            waits = 0;
          }
        }
        final int out = decoder.dequeueOutputBuffer(info, WAIT_US);
        if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          final MediaFormat changed = decoder.getOutputFormat();
          rate = changed.getInteger(MediaFormat.KEY_SAMPLE_RATE);
          channels = Math.max(1, changed.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
          waits = 0;
        } else if (out >= 0) {
          final ByteBuffer buffer = decoder.getOutputBuffer(out);
          if (buffer != null && info.size > 0) {
            buffer.position(info.offset);
            buffer.limit(info.offset + info.size);
            writer.sound(buffer.order(ByteOrder.nativeOrder()).asShortBuffer(), rate, channels);
          }
          decoder.releaseOutputBuffer(out, false);
          if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
            break;
          }
          waits = 0;
        } else if (++waits > MAX_WAITS) {
          throw new IOException("the decoder hangs");
        }
      }
      writer.end();
    } finally {
      if (writer != null) {
        writer.release();
      }
      if (decoder != null) {
        try {
          decoder.stop();
        } catch (Throwable ignored) { }
        decoder.release();
      }
      extractor.release();
    }
  }

  /** Sound of any rate and number of channels in, the file out. */
  private static final class Writer {
    private final MediaCodec encoder;
    private final MediaMuxer muxer;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private final short[] samples = new short[4096];
    private int count, track = -1;
    private long written;

    // From one rate to the other, along a line between two samples
    private double next;
    private long index;
    private int previous;

    Writer (String path) throws IOException {
      final MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, 1);
      format.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
      format.setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT);
      muxer = new MediaMuxer(path, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG);
      MediaCodec encoder = null;
      try {
        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        encoder.start();
      } catch (Throwable t) {
        if (encoder != null) {
          encoder.release();
        }
        muxer.release();
        throw t;
      }
      this.encoder = encoder;
    }

    void sound (ShortBuffer sound, int rate, int channels) throws IOException {
      final double step = (double) rate / RATE;
      while (sound.remaining() >= channels) {
        int mixed = 0;
        for (int c = 0; c < channels; c++) {
          mixed += sound.get();
        }
        mixed /= channels;
        while (next <= index) {
          samples[count++] = (short) Math.round(previous + (mixed - previous) * (next - (index - 1)));
          next += step;
          if (count == samples.length) {
            flush();
          }
        }
        previous = mixed;
        index++;
      }
    }

    private void flush () throws IOException {
      int from = 0, waits = 0;
      while (from < count) {
        final int in = encoder.dequeueInputBuffer(WAIT_US);
        if (in >= 0) {
          final ByteBuffer buffer = encoder.getInputBuffer(in);
          buffer.clear();
          final int size = Math.min(count - from, buffer.remaining() / 2);
          buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(samples, from, size);
          encoder.queueInputBuffer(in, 0, size * 2, written * 1000000L / RATE, 0);
          written += size;
          from += size;
          waits = 0;
        } else if (++waits > MAX_WAITS) {
          throw new IOException("the encoder hangs");
        }
        save(false);
      }
      count = 0;
    }

    void end () throws IOException {
      flush();
      int in, waits = 0;
      while ((in = encoder.dequeueInputBuffer(WAIT_US)) < 0) {
        save(false);
        if (++waits > MAX_WAITS) {
          throw new IOException("the encoder hangs");
        }
      }
      encoder.queueInputBuffer(in, 0, 0, written * 1000000L / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
      save(true);
      if (track == -1) {
        throw new IOException("no sound");
      }
      muxer.stop(); // writes the last page
    }

    /** What the encoder has ready goes into the file; {@code toEnd}: all of it. */
    private void save (boolean toEnd) throws IOException {
      int waits = 0;
      while (true) {
        final int out = encoder.dequeueOutputBuffer(info, toEnd ? WAIT_US : 0);
        if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          track = muxer.addTrack(encoder.getOutputFormat());
          muxer.start();
        } else if (out >= 0) {
          final ByteBuffer buffer = encoder.getOutputBuffer(out);
          if (buffer != null && info.size > 0 && track != -1 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
            muxer.writeSampleData(track, buffer, info);
          }
          encoder.releaseOutputBuffer(out, false);
          if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
            return;
          }
          waits = 0;
        } else if (out == MediaCodec.INFO_TRY_AGAIN_LATER) {
          if (!toEnd) {
            return;
          }
          if (++waits > MAX_WAITS) {
            throw new IOException("the encoder hangs");
          }
        }
      }
    }

    void release () {
      try {
        encoder.stop();
      } catch (Throwable ignored) { }
      encoder.release();
      try {
        muxer.release();
      } catch (Throwable ignored) { }
    }
  }
}
