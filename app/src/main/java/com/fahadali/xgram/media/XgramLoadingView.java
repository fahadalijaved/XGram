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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramLoadingIndicator;

import org.thunderdog.challegram.tool.Screen;

/**
 * Something is loading: the Material 3 Expressive loading indicator (classic design: a turning arc), centred in the
 * view, over a round container when it has one. It comes in only after a moment, so what loads at once never flashes
 * it, and fades both ways. While it's hidden nothing is drawn and no frames are asked for.
 */
public final class XgramLoadingView extends View {
  public static final float SIZE_DP = 48f;

  private static final long DELAY_MS = 300L;

  private final @ColorInt int color, containerColor;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF();
  private boolean loading;
  private long startedAt;

  /** {@code containerColor} 0: no container. */
  public XgramLoadingView (Context context, @ColorInt int color, @ColorInt int containerColor) {
    super(context);
    this.color = color;
    this.containerColor = containerColor;
    setVisibility(GONE);
    setAlpha(0f);
  }

  public void setLoading (boolean loading) {
    if (this.loading == loading) {
      return;
    }
    this.loading = loading;
    animate().cancel();
    if (loading) {
      if (getVisibility() != VISIBLE) {
        startedAt = SystemClock.uptimeMillis();
        setAlpha(0f);
        setVisibility(VISIBLE);
      }
      animate().alpha(1f).setStartDelay(getAlpha() > 0f ? 0L : DELAY_MS).setDuration(150L).start();
    } else if (getAlpha() <= 0f) {
      setVisibility(GONE);
    } else {
      animate().alpha(0f).setStartDelay(0L).setDuration(120L).withEndAction(() -> {
        if (!this.loading) {
          setVisibility(GONE);
        }
      }).start();
    }
  }

  @Override
  protected void onDraw (@NonNull Canvas c) {
    final float cx = getWidth() / 2f, cy = getHeight() / 2f, size = Screen.dp(SIZE_DP);
    if (containerColor != 0) {
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(containerColor);
      c.drawCircle(cx, cy, size / 2f, paint);
    }
    final long elapsed = SystemClock.uptimeMillis() - startedAt;
    if (XgramExpressive.isEnabled()) {
      XgramLoadingIndicator.draw(c, cx, cy, size * XgramLoadingIndicator.ACTIVE_INDICATOR_SCALE, color, elapsed);
    } else {
      final float radius = Screen.dp(14f);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(Screen.dp(3f));
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setColor(color);
      rect.set(cx - radius, cy - radius, cx + radius, cy + radius);
      c.drawArc(rect, (elapsed % 1100L) / 1100f * 360f, 100f, false, paint);
    }
    postInvalidateOnAnimation();
  }
}
