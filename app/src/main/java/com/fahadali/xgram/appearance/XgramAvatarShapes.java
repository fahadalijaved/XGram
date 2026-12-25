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
package com.fahadali.xgram.appearance;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.graphics.shapes.RoundedPolygon;

import org.thunderdog.challegram.R;

/**
 * Appearance › Avatar shape: Material's shapes for the profile photos, next to the rounded corners. They are stored in the
 * same setting ({@link com.fahadali.xgram.XgramSettings#avatarCorners()}): {@link #EACH_ITS_OWN} and the numbers after it.
 * What asks for the corners only (floating buttons, the online dot's place) goes on as for a circle. Main thread only.
 */
public final class XgramAvatarShapes {
  private XgramAvatarShapes () { }

  /** Every chat has one of the shapes, always the same one. */
  public static final int EACH_ITS_OWN = 1000;

  /** Stored by their place: only add at the end. A face stays whole in all of them but the last. In a class of its own: nothing is worked out for who has round photos. */
  private static final class Shapes {
    static final RoundedPolygon[] ALL = {
      XgramShapes.COOKIE_9, XgramShapes.CLOVER_4, XgramShapes.CLOVER_8, XgramShapes.SUNNY, XgramShapes.SOFT_BURST, XgramShapes.GEM,
      XgramShapes.ARCH, XgramShapes.SLANTED, XgramShapes.PENTAGON, XgramShapes.GHOSTISH, XgramShapes.PIXEL_CIRCLE, XgramShapes.HEART
    };
  }

  private static final @StringRes int[] NAMES = {
    R.string.XgramAvatarCookie, R.string.XgramAvatarClover, R.string.XgramAvatarFlower, R.string.XgramAvatarSun, R.string.XgramAvatarBurst, R.string.XgramAvatarGem,
    R.string.XgramAvatarArch, R.string.XgramAvatarSlanted, R.string.XgramAvatarPentagon, R.string.XgramAvatarGhost, R.string.XgramAvatarPixels, R.string.XgramAvatarHeart
  };

  public static boolean isShape (int corners) {
    return corners >= EACH_ITS_OWN;
  }

  @StringRes
  public static int name (int corners) {
    final int index = corners - EACH_ITS_OWN - 1;
    return index >= 0 && index < NAMES.length ? NAMES[index] : R.string.XgramAvatarMixed;
  }

  /** {@code corners} and every choice after them. */
  public static int[] withShapes (@NonNull int[] corners) {
    final int[] result = java.util.Arrays.copyOf(corners, corners.length + NAMES.length + 1);
    for (int i = 0; i <= NAMES.length; i++) {
      result[corners.length + i] = EACH_ITS_OWN + i;
    }
    return result;
  }

  /** The number of the shape for the chat, user or group {@code id}, for {@link #build}. */
  public static int indexOf (int corners, long id) {
    final int index = corners - EACH_ITS_OWN - 1;
    if (index >= 0 && index < NAMES.length) {
      return index;
    }
    final long mixed = (id ^ (id >>> 29)) * 0x9E3779B97F4A7C15L; // ids next to each other get shapes that aren't
    return (int) ((mixed >>> 33) % (NAMES.length - 1)); // not the heart
  }

  private static final Path[] UNIT = new Path[NAMES.length];
  private static final RectF[] UNIT_BOUNDS = new RectF[NAMES.length];
  private static final RectF to = new RectF();
  private static final Matrix matrix = new Matrix();

  /** The shape as large as {@code rect}, times {@code scale} around its middle (from about 1.7 on it covers all of it). */
  public static void build (int index, @NonNull RectF rect, float scale, @NonNull Path out) {
    if (UNIT[index] == null) {
      UNIT[index] = new Path();
      UNIT_BOUNDS[index] = new RectF();
      XgramShapes.toPath(Shapes.ALL[index], UNIT[index]);
      UNIT[index].computeBounds(UNIT_BOUNDS[index], true);
    }
    final float dx = rect.width() * (scale - 1f) / 2f, dy = rect.height() * (scale - 1f) / 2f;
    to.set(rect.left - dx, rect.top - dy, rect.right + dx, rect.bottom + dy);
    matrix.setRectToRect(UNIT_BOUNDS[index], to, Matrix.ScaleToFit.FILL);
    out.rewind();
    UNIT[index].transform(matrix, out);
  }
}
