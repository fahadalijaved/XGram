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

import android.os.Handler;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.decoder.CryptoConfig;
import androidx.media3.decoder.DecoderException;
import androidx.media3.decoder.VideoDecoderOutputBuffer;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.video.DecoderVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;

/**
 * Videos of MPEG-4 Part 2 (DivX, Xvid, old cameras) decoded by the app itself. Many phones have no hardware decoder for
 * them any more, and Android's own one in software takes only small sizes, so that others didn't play at all.
 *
 * tgx.player.PlayerRenderersFactory puts it after the phone's decoders, so ExoPlayer takes it when none of them claims the
 * video, or before them once one failed.
 */
public final class XgramMpeg4Renderer extends DecoderVideoRenderer {
  /** Any side up to 4K, upright too */
  private static final long MAX_PIXELS = 4096 * 2304;

  @Nullable private XgramMpeg4Decoder decoder;
  @Nullable private Object output;

  public XgramMpeg4Renderer (long allowedJoiningTimeMs, @Nullable Handler eventHandler, @Nullable VideoRendererEventListener eventListener, int maxDroppedFramesToNotify) {
    super(allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFramesToNotify);
  }

  /** The name of its decoder when it plays this video, or null. */
  @Nullable
  public static String decoderNameFor (@NonNull Format format) {
    return isMpeg4(format) && isSizeSupported(format) ? XgramMpeg4Decoder.NAME : null;
  }

  private static boolean isMpeg4 (Format format) {
    return MimeTypes.VIDEO_MP4V.equals(format.sampleMimeType);
  }

  private static boolean isSizeSupported (Format format) {
    return format.width <= 0 || format.height <= 0 || (long) format.width * format.height <= MAX_PIXELS;
  }

  @Override
  @NonNull
  public String getName () {
    return "XgramMpeg4Renderer";
  }

  @Override
  public int supportsFormat (@NonNull Format format) {
    if (!isMpeg4(format)) {
      return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
    }
    if (format.cryptoType != C.CRYPTO_TYPE_NONE) {
      return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM);
    }
    if (!isSizeSupported(format)) {
      // Not "exceeds", with which ExoPlayer would try it anyway and stop, instead of playing the sound alone
      return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE);
    }
    return RendererCapabilities.create(C.FORMAT_HANDLED, ADAPTIVE_NOT_SEAMLESS, TUNNELING_NOT_SUPPORTED);
  }

  @Override
  @NonNull
  protected XgramMpeg4Decoder createDecoder (@NonNull Format format, @Nullable CryptoConfig cryptoConfig) throws DecoderException {
    // Sizes are rounded up inside FFmpeg
    XgramMpeg4Decoder decoder = new XgramMpeg4Decoder(format, MAX_PIXELS + MAX_PIXELS / 8);
    this.decoder = decoder;
    return decoder;
  }

  @Override
  protected void releaseDecoder () {
    super.releaseDecoder();
    decoder = null;
  }

  @Override
  public void handleMessage (int messageType, @Nullable Object message) throws ExoPlaybackException {
    if (messageType == MSG_SET_VIDEO_OUTPUT && message != output) {
      output = message;
      if (decoder != null) {
        decoder.forgetSurface();
      }
    }
    super.handleMessage(messageType, message);
  }

  @Override
  protected void renderOutputBufferToSurface (@NonNull VideoDecoderOutputBuffer outputBuffer, @NonNull Surface surface) throws DecoderException {
    try {
      if (decoder != null) {
        decoder.render(outputBuffer, surface);
      }
    } finally {
      outputBuffer.release();
    }
  }

  @Override
  protected void setDecoderOutputMode (@C.VideoOutputMode int outputMode) {
    // It only draws on surfaces
  }
}
