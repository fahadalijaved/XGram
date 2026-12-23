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
package com.fahadali.xgram.camera;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.Binarizer;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** XGram: the text of a QR code somewhere in a still picture (the camera's own reader is CameraQrBridge). Plain Java. */
final class XgramQrReader {
  private XgramQrReader () { }

  /**
   * Null when there is none that can be read. Several sizes are tried: a small code in a big photo needs the full one, and
   * the dots of a photographed screen or paper melt together in a smaller one.
   */
  static String read (int[] pixels, int width, int height) {
    final Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
    hints.put(DecodeHintType.POSSIBLE_FORMATS, Collections.singletonList(BarcodeFormat.QR_CODE));
    hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
    hints.put(DecodeHintType.ALSO_INVERTED, Boolean.TRUE); // light on dark
    final MultiFormatReader reader = new MultiFormatReader();
    reader.setHints(hints);
    while (true) {
      final LuminanceSource source = new RGBLuminanceSource(width, height, pixels);
      for (int way = 0; way < 2; way++) {
        final Binarizer binarizer = way == 0 ? new HybridBinarizer(source) : new GlobalHistogramBinarizer(source);
        try {
          final String text = reader.decodeWithState(new BinaryBitmap(binarizer)).getText();
          if (text != null && !text.isEmpty()) {
            return text;
          }
        } catch (ReaderException | RuntimeException ignored) { // the next way, the next size
        }
      }
      if (Math.min(width, height) < 240) {
        return null;
      }
      pixels = half(pixels, width, height);
      width /= 2;
      height /= 2;
    }
  }

  /** Each pixel the average of four. */
  private static int[] half (int[] pixels, int width, int height) {
    final int w = width / 2, h = height / 2;
    final int[] out = new int[w * h];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        final int i = y * 2 * width + x * 2;
        final int a = pixels[i], b = pixels[i + 1], c = pixels[i + width], d = pixels[i + width + 1];
        final int red = ((a >> 16 & 0xff) + (b >> 16 & 0xff) + (c >> 16 & 0xff) + (d >> 16 & 0xff)) >> 2;
        final int green = ((a >> 8 & 0xff) + (b >> 8 & 0xff) + (c >> 8 & 0xff) + (d >> 8 & 0xff)) >> 2;
        final int blue = ((a & 0xff) + (b & 0xff) + (c & 0xff) + (d & 0xff)) >> 2;
        out[y * w + x] = 0xff000000 | red << 16 | green << 8 | blue;
      }
    }
    return out;
  }
}
