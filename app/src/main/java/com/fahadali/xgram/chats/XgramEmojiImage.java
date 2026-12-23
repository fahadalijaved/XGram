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

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import androidx.annotation.NonNull;

/** XGram: a picture as a custom emoji, which Telegram takes at exactly 100 by 100 (XgramStickerPacks). */
final class XgramEmojiImage {
  private XgramEmojiImage () { }

  static final int SIZE = 100;
  private static final float CORNER = 16f;

  /**
   * A picture with see-through parts (a logo, a cut-out) is used whole, without the empty space around it. A photo is cut
   * to the square in its middle, with round corners. {@code source} isn't changed or recycled.
   */
  static @NonNull Bitmap make (@NonNull Bitmap source) {
    final int width = source.getWidth(), height = source.getHeight();
    final Rect content = seeThroughContent(source);
    final Rect part;
    if (content != null) {
      part = content;
    } else {
      final int side = Math.min(width, height);
      part = new Rect((width - side) / 2, (height - side) / 2, (width - side) / 2 + side, (height - side) / 2 + side);
    }
    // By halves: straight from a big picture most of its pixels would be left out
    Bitmap small = Bitmap.createBitmap(source, part.left, part.top, part.width(), part.height());
    while (Math.max(small.getWidth(), small.getHeight()) >= SIZE * 2) {
      final Bitmap half = Bitmap.createScaledBitmap(small, Math.max(1, small.getWidth() / 2), Math.max(1, small.getHeight() / 2), true);
      if (small != source && small != half) {
        small.recycle();
      }
      small = half;
    }
    final float scale = SIZE / (float) Math.max(small.getWidth(), small.getHeight());
    final float w = small.getWidth() * scale, h = small.getHeight() * scale, x = (SIZE - w) / 2f, y = (SIZE - h) / 2f;
    final Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
    final Canvas c = new Canvas(out);
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    if (content != null) {
      c.drawBitmap(small, null, new RectF(x, y, x + w, y + h), paint);
    } else {
      final BitmapShader shader = new BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      final Matrix matrix = new Matrix();
      matrix.setScale(scale, scale);
      matrix.postTranslate(x, y);
      shader.setLocalMatrix(matrix);
      paint.setShader(shader);
      c.drawRoundRect(new RectF(0, 0, SIZE, SIZE), CORNER, CORNER, paint);
    }
    if (small != source) {
      small.recycle();
    }
    return out;
  }

  /** The box around what can be seen, null for a picture without see-through parts (or with nothing else). */
  private static Rect seeThroughContent (Bitmap source) {
    if (!source.hasAlpha()) {
      return null;
    }
    final int width = source.getWidth(), height = source.getHeight();
    final int[] row = new int[width];
    int left = width, top = height, right = -1, bottom = -1;
    long clear = 0;
    for (int y = 0; y < height; y++) {
      source.getPixels(row, 0, width, 0, y, width, 1);
      for (int x = 0; x < width; x++) {
        if (row[x] >>> 24 > 16) {
          left = Math.min(left, x);
          right = Math.max(right, x);
          top = Math.min(top, y);
          bottom = y;
        } else {
          clear++;
        }
      }
    }
    if (right == -1 || clear * 200 < (long) width * height) { // (less than half a percent: a photo with soft edges)
      return null;
    }
    return new Rect(left, top, right + 1, bottom + 1);
  }
}
