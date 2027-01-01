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

// XGram: videos of MPEG-4 Part 2 (DivX, Xvid, old cameras) with FFmpeg, for the player. Newer phones have no hardware
// decoder for them, and Android's own one in software takes only small sizes. Java side: XgramMpeg4Decoder

#include <jni.h>
#include <log.h>
#include <libyuv.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <algorithm>
#include <cstdint>
#include <memory>
#include <new>
#include <string>
extern "C" {
#include <libavcodec/avcodec.h>
#include <libavutil/mem.h>
}

#include "bridge.h"

// What receive() says, the same numbers as in XgramMpeg4Decoder
#define STATE_FRAME 0
#define STATE_NEEDS_INPUT 1
#define STATE_ENDED 2
#define STATE_BROKEN 3
#define STATE_UNSUPPORTED 4

// Up to this size the colors, kept at half the size, are smoothed as they are scaled up
#define MAX_SMOOTH_PIXELS (1920 * 1088)

struct Mpeg4Decoder {
  AVCodecContext *context = nullptr;
  AVPacket *packet = nullptr;

  // Only for the thread that renders
  jobject surface = nullptr;
  ANativeWindow *window = nullptr;
  int windowWidth = 0, windowHeight = 0;
  std::unique_ptr<uint8_t[]> rotated;
  size_t rotatedSize = 0;
};

static void forgetSurface (JNIEnv *env, Mpeg4Decoder *decoder) {
  if (decoder->window != nullptr) {
    ANativeWindow_release(decoder->window);
    decoder->window = nullptr;
  }
  if (decoder->surface != nullptr) {
    env->DeleteGlobalRef(decoder->surface);
    decoder->surface = nullptr;
  }
  decoder->windowWidth = decoder->windowHeight = 0;
}

static void closeDecoder (JNIEnv *env, Mpeg4Decoder *decoder) {
  forgetSurface(env, decoder);
  avcodec_free_context(&decoder->context);
  av_packet_free(&decoder->packet);
  delete decoder;
}

JNI_FUNC(jlong, xgramMpeg4Open, jbyteArray headers, jint width, jint height, jlong maxPixels,
         jint threads) {
  const AVCodec *codec = avcodec_find_decoder(AV_CODEC_ID_MPEG4);
  if (codec == nullptr) {
    return 0;
  }
  auto *decoder = new(std::nothrow) Mpeg4Decoder();
  if (decoder == nullptr) {
    return 0;
  }
  decoder->context = avcodec_alloc_context3(codec);
  decoder->packet = av_packet_alloc();
  if (decoder->context == nullptr || decoder->packet == nullptr) {
    closeDecoder(env, decoder);
    return 0;
  }
  AVCodecContext *context = decoder->context;
  context->width = std::max(0, (int) width);
  context->height = std::max(0, (int) height);
  context->max_pixels = maxPixels;
  context->thread_count = std::max(1, (int) threads);
  context->thread_type = FF_THREAD_FRAME;
  const jsize headersSize = headers != nullptr ? env->GetArrayLength(headers) : 0;
  if (headersSize > 0) {
    context->extradata =
      (uint8_t *) av_mallocz((size_t) headersSize + AV_INPUT_BUFFER_PADDING_SIZE);
    if (context->extradata == nullptr) {
      closeDecoder(env, decoder);
      return 0;
    }
    context->extradata_size = headersSize;
    env->GetByteArrayRegion(headers, 0, headersSize, (jbyte *) context->extradata);
  }
  const int result = avcodec_open2(context, codec, nullptr);
  if (result < 0) {
    loge(TAG_VIDEO, "can't open the decoder of MPEG-4, %d", result);
    closeDecoder(env, decoder);
    return 0;
  }
  return (jlong) (intptr_t) decoder;
}

// data: a direct buffer, or null at the end of the video. Returns false when FFmpeg refused it
JNI_FUNC(jboolean, xgramMpeg4Send, jlong ptr, jobject data, jint size, jlong timeUs) {
  auto *decoder = (Mpeg4Decoder *) (intptr_t) ptr;
  if (data == nullptr) {
    return avcodec_send_packet(decoder->context, nullptr) >= 0 ? JNI_TRUE : JNI_FALSE;
  }
  auto *bytes = (uint8_t *) env->GetDirectBufferAddress(data);
  if (bytes == nullptr || size <= 0 || size > env->GetDirectBufferCapacity(data)) {
    return JNI_FALSE;
  }
  // Without a buffer of FFmpeg's own, it copies the data
  AVPacket *packet = decoder->packet;
  packet->data = bytes;
  packet->size = size;
  // AVI has times only in the order of decoding, which FFmpeg notices when it has both
  packet->pts = packet->dts = timeUs;
  const int result = avcodec_send_packet(decoder->context, packet);
  av_packet_unref(packet);
  return result >= 0 ? JNI_TRUE : JNI_FALSE;
}

// info: state, time in microseconds, width, height. Returns the frame, for xgramMpeg4ReleaseFrame
JNI_FUNC(jlong, xgramMpeg4Receive, jlong ptr, jlongArray info) {
  auto *decoder = (Mpeg4Decoder *) (intptr_t) ptr;
  jlong values[4] = {STATE_BROKEN, 0, 0, 0};
  AVFrame *frame = av_frame_alloc();
  if (frame != nullptr) {
    const int result = avcodec_receive_frame(decoder->context, frame);
    if (result == AVERROR(EAGAIN)) {
      values[0] = STATE_NEEDS_INPUT;
    } else if (result == AVERROR_EOF) {
      values[0] = STATE_ENDED;
    } else if (result >= 0) {
      if ((frame->format == AV_PIX_FMT_YUV420P || frame->format == AV_PIX_FMT_YUVJ420P) &&
          frame->width > 0 && frame->height > 0) {
        values[0] = STATE_FRAME;
        values[1] = frame->best_effort_timestamp != AV_NOPTS_VALUE ?
          frame->best_effort_timestamp : INT64_MIN;
        values[2] = frame->width;
        values[3] = frame->height;
      } else {
        // The studio profile, of 10 and 12 bits
        loge(TAG_VIDEO, "can't show pixels of MPEG-4 in format %d", frame->format);
        values[0] = STATE_UNSUPPORTED;
      }
    }
    if (values[0] != STATE_FRAME) {
      av_frame_free(&frame);
    }
  }
  env->SetLongArrayRegion(info, 0, 4, values);
  return (jlong) (intptr_t) frame;
}

JNI_FUNC(void, xgramMpeg4ReleaseFrame, jlong framePtr) {
  auto *frame = (AVFrame *) (intptr_t) framePtr;
  av_frame_free(&frame);
}

JNI_FUNC(void, xgramMpeg4Flush, jlong ptr) {
  avcodec_flush_buffers(((Mpeg4Decoder *) (intptr_t) ptr)->context);
}

JNI_FUNC(void, xgramMpeg4ForgetSurface, jlong ptr) {
  forgetSurface(env, (Mpeg4Decoder *) (intptr_t) ptr);
}

// Once nothing else runs on the decoder. Its frames may be released later
JNI_FUNC(void, xgramMpeg4Close, jlong ptr) {
  closeDecoder(env, (Mpeg4Decoder *) (intptr_t) ptr);
}

static const libyuv::YuvConstants *colorsOf (const AVFrame *frame) {
  // For libyuv's RGBA with red first, which takes the planes of colors swapped
  const bool isFullRange =
    frame->color_range == AVCOL_RANGE_JPEG || frame->format == AV_PIX_FMT_YUVJ420P;
  bool isHd;
  switch (frame->colorspace) {
    case AVCOL_SPC_BT709:
      isHd = true;
      break;
    case AVCOL_SPC_BT470BG:
    case AVCOL_SPC_SMPTE170M:
      isHd = false;
      break;
    default:
      // As Android guesses for its own decoders
      isHd = std::max(frame->width, frame->height) > 720 ||
        std::min(frame->width, frame->height) > 576;
      break;
  }
  if (isHd) {
    return isFullRange ? &libyuv::kYvuF709Constants : &libyuv::kYvuH709Constants;
  }
  return isFullRange ? &libyuv::kYvuJPEGConstants : &libyuv::kYvuI601Constants;
}

// rotation: clockwise, 0, 90, 180 or 270. Returns false when the surface can't be drawn on
JNI_FUNC(jboolean, xgramMpeg4Render, jlong ptr, jlong framePtr, jobject surface, jint rotation) {
  auto *decoder = (Mpeg4Decoder *) (intptr_t) ptr;
  const auto *frame = (const AVFrame *) (intptr_t) framePtr;
  if (decoder->surface == nullptr || !env->IsSameObject(decoder->surface, surface)) {
    forgetSurface(env, decoder);
    decoder->window = ANativeWindow_fromSurface(env, surface);
    if (decoder->window == nullptr) {
      return JNI_FALSE;
    }
    decoder->surface = env->NewGlobalRef(surface);
  }

  const uint8_t *y = frame->data[0], *u = frame->data[1], *v = frame->data[2];
  int yStride = frame->linesize[0], uStride = frame->linesize[1], vStride = frame->linesize[2];
  int width = frame->width, height = frame->height;
  if (rotation != 0) {
    const bool isSideways = rotation == 90 || rotation == 270;
    const int rotatedWidth = isSideways ? height : width;
    const int rotatedHeight = isSideways ? width : height;
    const int colorWidth = (rotatedWidth + 1) / 2, colorHeight = (rotatedHeight + 1) / 2;
    const size_t ySize = (size_t) rotatedWidth * rotatedHeight;
    const size_t colorSize = (size_t) colorWidth * colorHeight;
    const size_t size = ySize + colorSize * 2;
    if (decoder->rotatedSize < size) {
      decoder->rotatedSize = 0;
      decoder->rotated.reset(new(std::nothrow) uint8_t[size]);
      if (decoder->rotated == nullptr) {
        return JNI_FALSE;
      }
      decoder->rotatedSize = size;
    }
    uint8_t *toY = decoder->rotated.get();
    uint8_t *toU = toY + ySize, *toV = toU + colorSize;
    if (libyuv::I420Rotate(y, yStride, u, uStride, v, vStride, toY, rotatedWidth, toU, colorWidth,
                           toV, colorWidth, width, height,
                           (libyuv::RotationMode) rotation) != 0) {
      return JNI_FALSE;
    }
    y = toY;
    u = toU;
    v = toV;
    yStride = rotatedWidth;
    uStride = vStride = colorWidth;
    width = rotatedWidth;
    height = rotatedHeight;
  }

  if (decoder->windowWidth != width || decoder->windowHeight != height) {
    if (ANativeWindow_setBuffersGeometry(decoder->window, width, height,
                                         WINDOW_FORMAT_RGBA_8888) != 0) {
      return JNI_FALSE;
    }
    decoder->windowWidth = width;
    decoder->windowHeight = height;
  }
  ANativeWindow_Buffer buffer;
  if (ANativeWindow_lock(decoder->window, &buffer, nullptr) != 0) {
    return JNI_FALSE;
  }
  bool isDrawn = false;
  if (buffer.bits != nullptr && buffer.width >= width && buffer.height >= height &&
      (buffer.format == WINDOW_FORMAT_RGBA_8888 || buffer.format == WINDOW_FORMAT_RGBX_8888)) {
    const libyuv::FilterMode filter = (int64_t) width * height <= MAX_SMOOTH_PIXELS ?
      libyuv::kFilterBilinear : libyuv::kFilterNone;
    isDrawn = libyuv::I420ToARGBMatrixFilter(y, yStride, v, vStride, u, uStride,
                                             (uint8_t *) buffer.bits, buffer.stride * 4,
                                             colorsOf(frame), width, height, filter) == 0;
  }
  // Posted in any case, as it is locked
  return ANativeWindow_unlockAndPost(decoder->window) == 0 && isDrawn ? JNI_TRUE : JNI_FALSE;
}
