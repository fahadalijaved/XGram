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
package com.fahadali.xgram.layout;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.graphics.shapes.Morph;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramLoadingShapes;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.appearance.XgramShapes;

import org.thunderdog.challegram.tool.Screen;

/**
 * The icon of the empty pane (no chat open yet) on one of Material's shapes, as the empty lists have it. Only for the fun of
 * it, a tap turns it into the next shape, those of Appearance › Loading shapes.
 */
final class XgramPaneShape extends ImageView {
  static final float SIZE_DP = 144f, ICON_DP = 56f;

  private final Path path = new Path();
  private final Matrix matrix = new Matrix();
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  /** How many shapes it has gone through, on its way to the next one in between. */
  private final XgramExpressive.Spring shape = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 0f, (s, value) -> invalidate());
  private int taps;

  XgramPaneShape (Context context) {
    super(context);
    final int padding = Screen.dp((SIZE_DP - ICON_DP) / 2f);
    setPadding(padding, padding, padding, padding);
    setScaleType(ScaleType.FIT_CENTER);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    shape.setThreshold(.002f);
    setOnClickListener(v -> {
      taps++;
      XgramHaptics.segmentTick(this);
      if (XgramMotion.reduce()) {
        shape.setValue(taps);
        invalidate();
      } else {
        shape.animateTo(taps);
      }
    });
    setSoundEffectsEnabled(false);
  }

  @Override
  protected void onDraw (@NonNull Canvas c) {
    final int set = XgramLoadingShapes.current();
    final Morph[] morphs = XgramLoadingShapes.morphs(set);
    if (morphs != null && morphs.length > 0) {
      final float at = Math.max(0f, shape.getValue());
      final int step = (int) at;
      XgramShapes.toPath(morphs[step % morphs.length], at - step, path);
      XgramShapes.fit(path, getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) * XgramLoadingShapes.scale(set), 90f * at, matrix);
      paint.setColor(XgramExpressive.color(XgramExpressive.PRIMARY_CONTAINER));
      c.drawPath(path, paint);
    }
    super.onDraw(c);
  }
}
