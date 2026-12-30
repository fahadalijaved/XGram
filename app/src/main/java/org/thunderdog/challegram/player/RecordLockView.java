/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 10/12/2017
 */
package org.thunderdog.challegram.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.RequiresApi;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.DrawAlgorithms;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.PorterDuffPaint;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;

import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;

public class RecordLockView extends View {
  public static final int BUTTON_SIZE = RecordControllerButton.BUTTON_SIZE;
  public static final int BUTTON_EXPANDED = 33;

  /** XGram M3E: 48dp, a finger's size and as wide as the round video's buttons above it. */
  private final float size = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? com.fahadali.xgram.appearance.XgramR5Composer.TOOLBAR_BUTTON : BUTTON_SIZE;

  private final Drawable drawableVoice;
  private final Drawable drawableRound;

  public RecordLockView (Context context) {
    super(context);

    drawableVoice = Drawables.get(context.getResources(), R.drawable.baseline_mic_24);
    drawableRound = Drawables.get(context.getResources(), R.drawable.deproko_baseline_msg_video_24);

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      setOutlineProvider(new android.view.ViewOutlineProvider() {
        @Override
        @RequiresApi(Build.VERSION_CODES.LOLLIPOP)
        public void getOutline (View view, android.graphics.Outline outline) {
          outline.setRoundRect(0, 0, view.getMeasuredWidth(), (int) (view.getMeasuredHeight() - Screen.dp(BUTTON_EXPANDED) * collapseFactor), Screen.dp(size / 2f));
        }
      });
    }
    setLayoutParams(new ViewGroup.LayoutParams(Screen.dp(size), Screen.dp(size + BUTTON_EXPANDED)));
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    if (e.getAction() == MotionEvent.ACTION_DOWN) {
      float bottom = getMeasuredHeight() - Screen.dp(BUTTON_EXPANDED) * collapseFactor;
      if (e.getY() > bottom) {
        return false;
      }
    }

    return Views.onTouchEvent(this, e) && super.onTouchEvent(e);
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    setPivotX(getMeasuredWidth() / 2);
    setPivotY(getCenterY());
  }

  private float getCenterY () {
    return (int) (getMeasuredHeight() - Screen.dp(BUTTON_EXPANDED) * collapseFactor) - Screen.dp(size / 2f);
  }

  private float collapseFactor;

  /** XGram: where it ends: a recording that was never locked leaves it at its full length. */
  public float xgramBottom () {
    return getMeasuredHeight() - Screen.dp(BUTTON_EXPANDED) * collapseFactor;
  }

  public void setCollapseFactor (float factor) {
    if (this.collapseFactor != factor) {
      this.collapseFactor = factor;
      setPivotY(getCenterY());
      invalidate();
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        invalidateOutline();
      }
    }
  }

  private float sendFactor;

  public void setSendFactor (float sendFactor) {
    if (this.sendFactor != sendFactor) {
      this.sendFactor = sendFactor;
      invalidate();
    }
  }

  private float editFactor;

  public void setEditFactor (float editFactor) {
    if (this.editFactor != editFactor) {
      this.editFactor = editFactor;
      invalidate();
    }
  }

  public static final int MODE_DEFAULT = 0;
  public static final int MODE_AUDIO = 1;
  public static final int MODE_VIDEO = 2;

  private int mode = MODE_DEFAULT;

  public void setMode (int mode) {
    this.mode = mode;
  }


  private static final RectF tmpRect = new RectF();

  // XGram: Material 3 Expressive lock: a full-corner secondaryContainer pill whose lock, stop and resume glyphs are
  // onSecondaryContainer; the stop square has extra-small (4dp) corners. Same geometry and animation as Telegram X.
  private @androidx.annotation.Nullable Paint xgramIconPaint;
  private int xgramIconColor;

  private Paint xgramIconPaint (int color, float alpha) {
    if (xgramIconPaint == null || xgramIconColor != color) {
      xgramIconColor = color;
      xgramIconPaint = Paints.createPorterDuffPaint(xgramIconPaint, color);
    }
    xgramIconPaint.setAlpha((int) (255f * MathUtils.clamp(alpha) * (((color >>> 24) & 0xff) / 255f)));
    return xgramIconPaint;
  }

  private void xgramDraw (Canvas c) {
    final int pillColor = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER);
    final int glyphColor = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER);
    final float stopCorner = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XS);

    RectF rectF = Paints.getRectF();
    final int viewWidth = getMeasuredWidth();
    final int viewHeight = getMeasuredHeight();
    rectF.set(0, 0, viewWidth, viewHeight - Screen.dp(BUTTON_EXPANDED) * collapseFactor);
    float radius = Math.min(rectF.width(), rectF.height()) / 2f;
    c.drawRoundRect(rectF, radius, radius, Paints.fillingPaint(pillColor));

    int bottomCy = (int) (rectF.bottom - Screen.dp(size) / 2);

    int cx = viewWidth / 2;
    int cy = Screen.dp(size) / 2;

    int totalDy = (int) (Screen.dp(2f) * collapseFactor * (1f - sendFactor));

    int width = (int) (Screen.dp(6f) + Screen.dp(2f) * (1f - sendFactor));
    int height = (int) (Screen.dp(6f) + Screen.dp(1f) * (mode == MODE_DEFAULT ? (1f - sendFactor) : 1f));
    int dy = (int) (Screen.dp(size) / 3f * (1f - collapseFactor));
    rectF.set(cx - width, cy - height + dy + totalDy, cx + width, cy + height + dy + totalDy);

    if (mode == MODE_DEFAULT) {
      // the lock body, which becomes the stop square
      final float corner = Screen.dp(2f) + (stopCorner - Screen.dp(2f)) * sendFactor;
      c.drawRoundRect(rectF, corner, corner, Paints.fillingPaint(glyphColor));
    } else {
      final float pauseAlpha = 1f - editFactor;
      final float alpha = editFactor;
      final float r = Screen.dp(2) * (1f - sendFactor) + Screen.dp(1f) * sendFactor;

      if (editFactor < 1f) {
        c.drawRoundRect(rectF, r, r, Paints.fillingPaint(ColorUtils.alphaColor(pauseAlpha, glyphColor)));
        final float w = Screen.dp(2);
        final float h = MathUtils.fromTo(Screen.dp(2), rectF.height() / 2f + 1, sendFactor);
        tmpRect.set(cx - w, rectF.centerY() - h, cx + w, rectF.centerY() + h);
        c.drawRoundRect(tmpRect, r, r, Paints.fillingPaint(ColorUtils.alphaColor(pauseAlpha, pillColor)));
      }

      if (editFactor > 0f) {
        Drawables.drawCentered(c, mode == MODE_VIDEO ? drawableRound : drawableVoice, rectF.centerX(), rectF.centerY(), xgramIconPaint(glyphColor, alpha));
      }
    }

    if (sendFactor < 1f) {
      if (mode == MODE_DEFAULT) {
        c.drawCircle(cx, rectF.centerY(), Screen.dp(2f), Paints.fillingPaint(ColorUtils.alphaColor(1f - sendFactor, pillColor)));
      }
      dy /= 2;
      rectF.offset(0, -dy);
      Paint paint = Paints.strokeBigPaint(ColorUtils.alphaColor(1f - sendFactor, glyphColor));
      rectF.set(cx - Screen.dp(5f), rectF.top - Screen.dp(5f), cx + Screen.dp(5f), rectF.top + Screen.dp(5f));
      c.drawArc(rectF, 180f, 180f, false, paint);
      if (dy > 0) {
        int x = (int) rectF.left;
        int y = (int) rectF.centerY();
        c.drawLine(x, y, x, y + dy, paint);
        c.drawLine(rectF.right, y, rectF.right, y + Math.min(Screen.dp(2f), dy), paint);
      }
    }

    if (collapseFactor < 1f) {
      DrawAlgorithms.drawDirection(c, cx, bottomCy, ColorUtils.alphaColor(1f - (collapseFactor >= .5f ? 1f : collapseFactor / .5f), glyphColor), Gravity.TOP);
    }
  }

  @Override
  protected void onDraw (Canvas c) {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramDraw(c);
      return;
    }
    int fillingColor = Theme.fillingColor();

    RectF rectF = Paints.getRectF();
    final int viewWidth = getMeasuredWidth();
    final int viewHeight = getMeasuredHeight();
    rectF.set(0, 0, viewWidth, viewHeight - Screen.dp(BUTTON_EXPANDED) * collapseFactor);
    int radius = Screen.dp(size) / 2;
    c.drawRoundRect(rectF, radius, radius, Paints.fillingPaint(fillingColor));

    int bottomCy = (int) rectF.bottom - radius;

    int cx = viewWidth / 2;
    int cy = Screen.dp(size) / 2;

    final int grayColor = Theme.iconColor();
    final int redColor = Theme.getColor(ColorId.iconNegative);

    int totalDy = (int) (Screen.dp(2f) * collapseFactor * (1f - sendFactor));

    int width = (int) (Screen.dp(6f) + Screen.dp(2f) * (1f - sendFactor));
    int height = (int) (Screen.dp(6f) + Screen.dp(1f) * (mode == MODE_DEFAULT ? (1f - sendFactor) : 1f));
    int dy = (int) (Screen.dp(size) / 3f * (1f - collapseFactor));
    rectF.set(cx - width, cy - height + dy + totalDy, cx + width, cy + height + dy + totalDy);

    final float r = Screen.dp(2) * (1f - sendFactor);
    if (mode == MODE_DEFAULT) {
      c.drawRoundRect(rectF, Screen.dp(2f), Screen.dp(2f), Paints.fillingPaint(ColorUtils.fromToArgb(grayColor, redColor, sendFactor)));
    } else {
      final float pauseAlpha = 1f - editFactor;
      final float alpha = editFactor;

      if (editFactor < 1f) {
        c.drawRoundRect(rectF, r, r, Paints.fillingPaint(ColorUtils.alphaColor(pauseAlpha, grayColor)));
        final float w = Screen.dp(2);
        final float h = MathUtils.fromTo(Screen.dp(2), rectF.height() / 2f + 1, sendFactor);
        tmpRect.set(cx - w, rectF.centerY() - h, cx + w, rectF.centerY() + h);
        c.drawRoundRect(tmpRect, r, r, Paints.fillingPaint(ColorUtils.alphaColor(pauseAlpha, fillingColor)));
      }

      if (editFactor > 0f) {
        Drawables.drawCentered(c, mode == MODE_VIDEO ? drawableRound : drawableVoice, rectF.centerX(), rectF.centerY(), PorterDuffPaint.get(ColorId.icon, alpha));
      }
    }

    if (sendFactor < 1f) {
      if (mode == MODE_DEFAULT) {
        c.drawCircle(cx, rectF.centerY(), Screen.dp(2f), Paints.fillingPaint(ColorUtils.alphaColor(1f - sendFactor, fillingColor)));
      }
      dy /= 2;
      rectF.offset(0, -dy);
      Paint paint = Paints.strokeBigPaint(ColorUtils.alphaColor(1f - sendFactor, grayColor));
      rectF.set(cx - Screen.dp(5f), rectF.top - Screen.dp(5f), cx + Screen.dp(5f), rectF.top + Screen.dp(5f));
      c.drawArc(rectF, 180f, 180f, false, paint);
      if (dy > 0) {
        int x = (int) rectF.left;
        int y = (int) rectF.centerY();
        c.drawLine(x, y, x, y + dy, paint);
        c.drawLine(rectF.right, y, rectF.right, y + Math.min(Screen.dp(2f), dy), paint);
      }
    }

    if (collapseFactor < 1f) {
      DrawAlgorithms.drawDirection(c, cx, bottomCy, ColorUtils.alphaColor(1f - (collapseFactor >= .5f ? 1f : collapseFactor / .5f), grayColor), Gravity.TOP);
    }
  }


}
