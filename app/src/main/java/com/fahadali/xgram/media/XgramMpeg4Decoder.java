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
package com.fahadali.xgram.media;

import android.os.Parcel;
import android.os.Process;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.decoder.Decoder;
import androidx.media3.decoder.DecoderException;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.decoder.VideoDecoderOutputBuffer;

import org.thunderdog.challegram.N;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * MPEG-4 Part 2 with FFmpeg (mpeg4.cpp), on a thread of its own.
 *
 * Not one of ExoPlayer's SimpleDecoder: that wants a picture for each packet at once, while FFmpeg keeps some back, as it
 * decodes several at a time and some are shown in another order, and gives the last ones only at the end of the video.
 */
final class XgramMpeg4Decoder implements Decoder<DecoderInputBuffer, VideoDecoderOutputBuffer, DecoderException> {
  static final String NAME = "ffmpeg.mpeg4";

  private static final int INPUT_BUFFERS = 4;
  private static final int OUTPUT_BUFFERS = 4;
  private static final int DEFAULT_INPUT_SIZE = 64 * 1024;
  private static final int MAX_FIRST_INPUT_SIZE = 1024 * 1024; // It grows for a larger packet
  private static final int MAX_INPUT_SIZE = 8 * 1024 * 1024; // Far above any real picture: a made-up file could take all memory
  private static final int MAX_THREADS = 4;

  /** A broken packet costs a picture or two, and the video goes on. But so many before the first picture are no video at all. */
  private static final int MAX_ERRORS_AT_START = 50;
  private static final int MAX_ERRORS = 1000;
  private static final int MAX_DRAW_FAILURES = 10;

  // What N.xgramMpeg4Receive says, the same numbers as in mpeg4.cpp
  private static final int STATE_FRAME = 0;
  private static final int STATE_NEEDS_INPUT = 1;
  private static final int STATE_ENDED = 2;
  private static final int STATE_BROKEN = 3;

  private final Format format;
  private final int rotation;
  private final long maxPixels;

  private final Object lock = new Object();
  // All below by lock
  private final ArrayDeque<DecoderInputBuffer> freeInputs = new ArrayDeque<>();
  private final ArrayDeque<DecoderInputBuffer> queuedInputs = new ArrayDeque<>();
  private final ArrayDeque<VideoDecoderOutputBuffer> freeOutputs = new ArrayDeque<>();
  private final ArrayDeque<VideoDecoderOutputBuffer> queuedOutputs = new ArrayDeque<>();
  private final VideoDecoderOutputBuffer[] outputs = new VideoDecoderOutputBuffer[OUTPUT_BUFFERS];
  @Nullable private DecoderInputBuffer dequeuedInput;
  @Nullable private DecoderException failure;
  private boolean isOpened, isFlushed, isReleased;
  private long startTimeUs = C.TIME_UNSET;
  private int skippedCount;
  @Nullable private Callback callback;
  @Nullable private Executor executor;

  // Only for the thread of the player, once opened
  private long ptr; // Of FFmpeg; 0 after release
  @Nullable private Surface surface, ownSurface;
  private int drawFailures;

  XgramMpeg4Decoder (@NonNull Format format, long maxPixels) throws DecoderException {
    this.format = format;
    this.rotation = ((format.rotationDegrees % 360) + 360) % 360;
    this.maxPixels = maxPixels;
    int inputSize = format.maxInputSize != Format.NO_VALUE ? Math.min(format.maxInputSize, MAX_FIRST_INPUT_SIZE) : DEFAULT_INPUT_SIZE;
    for (int i = 0; i < INPUT_BUFFERS; i++) {
      DecoderInputBuffer input = new InputBuffer();
      input.ensureSpaceForWrite(inputSize);
      freeInputs.add(input);
    }
    for (int i = 0; i < OUTPUT_BUFFERS; i++) {
      outputs[i] = new VideoDecoderOutputBuffer(this::releaseOutput);
      freeOutputs.add(outputs[i]);
    }
    new Thread(this::run, "XgramMpeg4").start();
    boolean isInterrupted = false;
    synchronized (lock) {
      while (!isOpened && failure == null) {
        try {
          lock.wait();
        } catch (InterruptedException e) {
          isInterrupted = true;
        }
      }
    }
    if (isInterrupted) {
      Thread.currentThread().interrupt();
    }
    if (failure != null) {
      throw failure;
    }
  }

  @Override
  @NonNull
  public String getName () {
    return NAME;
  }

  @Override
  public void setOutputStartTimeUs (long outputStartTimeUs) {
    synchronized (lock) {
      startTimeUs = outputStartTimeUs;
    }
  }

  @Override
  public void setCallback (@Nullable Callback callback, @Nullable Executor executor) {
    synchronized (lock) {
      this.callback = callback;
      this.executor = executor;
    }
  }

  @Override
  @Nullable
  public DecoderInputBuffer dequeueInputBuffer () throws DecoderException {
    synchronized (lock) {
      throwFailure();
      if (dequeuedInput == null) {
        dequeuedInput = freeInputs.pollFirst();
      }
      return dequeuedInput;
    }
  }

  @Override
  public void queueInputBuffer (DecoderInputBuffer input) throws DecoderException {
    synchronized (lock) {
      throwFailure();
      if (input != dequeuedInput) {
        throw new IllegalArgumentException();
      }
      dequeuedInput = null;
      queuedInputs.addLast(input);
      lock.notifyAll();
    }
  }

  @Override
  @Nullable
  public VideoDecoderOutputBuffer dequeueOutputBuffer () throws DecoderException {
    synchronized (lock) {
      throwFailure();
      return queuedOutputs.pollFirst();
    }
  }

  private void throwFailure () throws DecoderException {
    if (failure != null) {
      throw failure;
    }
  }

  @Override
  public void flush () {
    synchronized (lock) {
      isFlushed = true;
      skippedCount = 0;
      if (dequeuedInput != null) {
        clearInput(dequeuedInput);
        dequeuedInput = null;
      }
      while (!queuedInputs.isEmpty()) {
        clearInput(queuedInputs.removeFirst());
      }
      while (!queuedOutputs.isEmpty()) {
        releaseOutput(queuedOutputs.removeFirst());
      }
      lock.notifyAll();
    }
  }

  @Override
  public void release () {
    forgetSurface();
    ptr = 0;
    synchronized (lock) {
      queuedOutputs.clear();
      for (VideoDecoderOutputBuffer output : outputs) {
        // Also the one that the renderer has, as it forgets it
        releaseFrame(output);
      }
      // The thread closes FFmpeg's decoder: pictures still being made take a moment, which the app shouldn't wait for
      isReleased = true;
      lock.notifyAll();
    }
  }

  // Rendering, on the thread of the player like all above

  void render (@NonNull VideoDecoderOutputBuffer output, @NonNull Surface surface) throws DecoderException {
    if (ptr == 0 || output.decoderPrivate == 0 || !surface.isValid()) {
      return;
    }
    if (this.surface != surface) {
      forgetSurface();
      this.surface = surface;
      this.ownSurface = copyOf(surface);
    }
    if (N.xgramMpeg4Render(ptr, output.decoderPrivate, ownSurface != null ? ownSurface : surface, rotation)) {
      drawFailures = 0;
    } else if (++drawFailures >= MAX_DRAW_FAILURES) {
      // Not at once, as a surface may be on its way out
      throw new DecoderException("Can't draw " + output.width + "x" + output.height);
    }
  }

  /**
   * Once drawn on, a surface is taken until its object is gone, and the phone's decoders can't show the next video on it.
   * So this one draws through an object of its own for the same picture, which goes as soon as it's done.
   */
  @Nullable
  private static Surface copyOf (Surface surface) {
    Parcel parcel = Parcel.obtain();
    try {
      surface.writeToParcel(parcel, 0);
      parcel.setDataPosition(0);
      Surface copy = Surface.CREATOR.createFromParcel(parcel);
      return copy.isValid() ? copy : null;
    } catch (RuntimeException e) {
      return null;
    } finally {
      parcel.recycle();
    }
  }

  void forgetSurface () {
    if (ptr != 0) {
      N.xgramMpeg4ForgetSurface(ptr);
    }
    surface = null;
    if (ownSurface != null) {
      ownSurface.release();
      ownSurface = null;
    }
  }

  // Buffers

  private static final class InputBuffer extends DecoderInputBuffer {
    InputBuffer () {
      super(BUFFER_REPLACEMENT_MODE_DIRECT);
    }

    @Override
    public void ensureSpaceForWrite (int length) {
      if (length > MAX_INPUT_SIZE) {
        // The player reports it as an error. It wouldn't survive an OutOfMemoryError here
        throw new InsufficientCapacityException(MAX_INPUT_SIZE, length);
      }
      super.ensureSpaceForWrite(length);
    }
  }

  private void clearInput (DecoderInputBuffer input) {
    input.clear();
    freeInputs.addLast(input);
  }

  private void releaseOutput (VideoDecoderOutputBuffer output) {
    synchronized (lock) {
      releaseFrame(output);
      output.clear();
      freeOutputs.addLast(output);
      lock.notifyAll();
    }
  }

  private static void releaseFrame (VideoDecoderOutputBuffer output) {
    long framePtr = output.decoderPrivate;
    output.decoderPrivate = 0;
    if (framePtr != 0) {
      N.xgramMpeg4ReleaseFrame(framePtr);
    }
  }

  // The thread

  private void run () {
    long ptr = 0;
    DecoderException failure = null;
    try {
      // FFmpeg's own threads get the priority that this one has now
      Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);
      ptr = N.xgramMpeg4Open(getHeaders(format), format.width, format.height, maxPixels, Math.max(1, Math.min(MAX_THREADS, Runtime.getRuntime().availableProcessors())));
      if (ptr == 0) {
        throw new DecoderException("Can't open the decoder");
      }
      synchronized (lock) {
        this.ptr = ptr;
        isOpened = true;
        lock.notifyAll();
      }
      Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY);
      decode(ptr);
    } catch (DecoderException e) {
      failure = e;
    } catch (Throwable t) {
      failure = new DecoderException("Unexpected error", t);
    }
    if (failure != null) {
      Runnable notification;
      Executor executor;
      synchronized (lock) {
        this.failure = failure;
        lock.notifyAll();
        notification = callback != null ? callback::onOutputBufferAvailable : null;
        executor = this.executor;
      }
      // The renderer learns of the failure once it asks for a picture
      notifyRenderer(executor, notification);
    }
    if (ptr != 0) {
      synchronized (lock) {
        while (!isReleased) {
          try {
            lock.wait();
          } catch (InterruptedException ignored) { }
        }
      }
      N.xgramMpeg4Close(ptr);
    }
  }

  private void decode (long ptr) throws DecoderException, InterruptedException {
    final long[] info = new long[4];
    final float pixelRatio = format.pixelWidthHeightRatio >= .1f && format.pixelWidthHeightRatio <= 10f ? format.pixelWidthHeightRatio : 1f;
    boolean canReceive = false, isDraining = false;
    int keptCount = 0; // Packets without their picture yet
    int errorCount = 0;
    boolean hasPicture = false;
    long lastTimeUs = Long.MIN_VALUE;
    while (true) {
      boolean reset;
      DecoderInputBuffer input = null;
      VideoDecoderOutputBuffer output = null;
      synchronized (lock) {
        while (!isReleased && !isFlushed && (canReceive ? freeOutputs.isEmpty() : isDraining || queuedInputs.isEmpty())) {
          lock.wait();
        }
        if (isReleased) {
          return;
        }
        reset = isFlushed;
        isFlushed = false;
        if (!reset) {
          if (canReceive) {
            output = freeOutputs.removeFirst();
          } else {
            input = queuedInputs.removeFirst();
          }
        }
      }

      if (reset) {
        N.xgramMpeg4Flush(ptr);
        canReceive = isDraining = false;
        keptCount = errorCount = 0;
        lastTimeUs = Long.MIN_VALUE;
        continue;
      }

      if (input != null) {
        boolean isSent;
        if (input.isEndOfStream()) {
          isSent = N.xgramMpeg4Send(ptr, null, 0, 0);
          isDraining = true;
        } else if (input.data == null || input.data.limit() == 0) {
          isSent = true;
          keptCount++;
        } else {
          isSent = N.xgramMpeg4Send(ptr, input.data, input.data.limit(), input.timeUs);
          keptCount++;
        }
        canReceive = true;
        if (!isSent) {
          errorCount++;
        }
        Runnable notification;
        Executor executor;
        synchronized (lock) {
          clearInput(input);
          notification = callback != null ? callback::onInputBufferAvailable : null;
          executor = this.executor;
        }
        notifyRenderer(executor, notification);
      } else {
        long framePtr = N.xgramMpeg4Receive(ptr, info);
        int state = (int) info[0];
        boolean isReady = false;
        if (state == STATE_FRAME) {
          errorCount = 0;
          hasPicture = true;
          keptCount = Math.max(0, keptCount - 1);
          // Always onwards, as the renderer shows pictures in the order they come
          long timeUs = info[1];
          if (timeUs <= lastTimeUs && lastTimeUs != Long.MIN_VALUE) {
            timeUs = lastTimeUs + 1;
          }
          lastTimeUs = timeUs;
          output.init(timeUs, C.VIDEO_OUTPUT_MODE_SURFACE_YUV, null);
          // As it is to be shown. Pixels that aren't square are told in no other way
          int width = Math.max(1, Math.round(info[2] * pixelRatio)), height = (int) info[3];
          boolean isSideways = rotation == 90 || rotation == 270;
          output.initForPrivateFrame(isSideways ? height : width, isSideways ? width : height);
          isReady = true;
        } else if (state == STATE_NEEDS_INPUT) {
          canReceive = false;
        } else if (state == STATE_ENDED) {
          canReceive = false;
          output.addFlag(C.BUFFER_FLAG_END_OF_STREAM);
          isReady = true;
        } else if (state == STATE_BROKEN) {
          errorCount++;
        } else {
          releaseOutput(output);
          throw new DecoderException("Unsupported pixels");
        }

        Runnable notification = null;
        Executor executor = null;
        synchronized (lock) {
          output.decoderPrivate = framePtr;
          if (!isReady || isFlushed || isReleased) {
            releaseOutput(output);
          } else if (state == STATE_FRAME && startTimeUs != C.TIME_UNSET && output.timeUs < startTimeUs) {
            // After a seek, on the way from the key frame
            skippedCount++;
            releaseOutput(output);
          } else {
            output.skippedOutputBufferCount = skippedCount + (state == STATE_ENDED ? keptCount : 0);
            skippedCount = 0;
            queuedOutputs.addLast(output);
            notification = callback != null ? callback::onOutputBufferAvailable : null;
            executor = this.executor;
          }
        }
        notifyRenderer(executor, notification);
      }

      if (errorCount >= (hasPicture ? MAX_ERRORS : MAX_ERRORS_AT_START)) {
        throw new DecoderException("Can't decode the video");
      }
    }
  }

  private static void notifyRenderer (@Nullable Executor executor, @Nullable Runnable notification) {
    if (executor != null && notification != null) {
      executor.execute(notification);
    }
  }

  @Nullable
  private static byte[] getHeaders (Format format) {
    List<byte[]> parts = format.initializationData;
    int size = 0;
    for (byte[] part : parts) {
      size += part.length;
    }
    if (size == 0) {
      return null;
    }
    byte[] headers = new byte[size];
    int offset = 0;
    for (byte[] part : parts) {
      System.arraycopy(part, 0, headers, offset, part.length);
      offset += part.length;
    }
    return headers;
  }
}
