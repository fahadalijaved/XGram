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

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import androidx.annotation.NonNull;
import androidx.graphics.shapes.Morph;

import org.thunderdog.challegram.tool.Screen;

import me.vkryl.core.ColorUtils;

/**
 * What a message swiped sideways shows beside it with Expressive design (reply, forward and the others): a circle that grows
 * with the pull and turns into one of Material's shapes, in the strong color, once letting go counts. Main thread only.
 */
public final class XgramSwipeShape {
  private XgramSwipeShape () { }

  /** The circle's size, and how much larger the shape is that it turns into. */
  private static final float SIZE_DP = 32f, GROWTH = .16f;

  private static final Path path = new Path();
  private static final Matrix matrix = new Matrix();
  private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static Morph morph;

  /** 0: a circle, 1: the shape. {@code ready} may go past 1 for a moment (its spring); {@code chosen}: 1 for the action letting go picks. */
  private static float turned (float ready, float chosen) {
    return XgramMotion.clamp01(ready) * chosen;
  }

  /** How large it is against the icon's own size: {@code pull} 0..1 up to where letting go counts. */
  public static float scale (float pull, float ready, float chosen) {
    final float own = .55f + .45f * pull;
    return own * chosen + (.6f + .4f * Math.min(ready, chosen)) * (1f - chosen) + GROWTH * ready * chosen;
  }

  /** {@code room}: the height there is for it, px. */
  public static void draw (@NonNull Canvas c, float cx, float cy, float pull, float ready, float chosen, float alpha, float room) {
    final float turned = turned(ready, chosen), size = Math.min(Math.max(room, Screen.dpf(SIZE_DP)), Screen.dpf(SIZE_DP) * scale(pull, ready, chosen));
    if (morph == null) {
      morph = new Morph(XgramShapes.CIRCLE, XgramShapes.COOKIE_9);
    }
    XgramShapes.toPath(morph, turned, path);
    XgramShapes.fit(path, cx, cy, size, 60f * turned, matrix);
    paint.setColor(XgramExpressive.withAlpha(ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER), XgramExpressive.color(XgramExpressive.PRIMARY), turned), alpha));
    c.drawPath(path, paint);
  }

  public static int iconColor (float ready, float chosen, float alpha) {
    return XgramExpressive.withAlpha(ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER), XgramExpressive.color(XgramExpressive.ON_PRIMARY), turned(ready, chosen)), alpha);
  }
}
