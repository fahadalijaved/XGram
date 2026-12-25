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
 * File created on 10/12/2016
 */
package org.thunderdog.challegram.mediaview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.view.MotionEvent;

import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.navigation.CounterHeaderView;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;

public class CounterView extends CounterHeaderView {
  public CounterView (Context context) {
    super(context);
    // XGram: Material 3 Expressive: white text on the dark scheme's surfaceContainerHighest pill (see drawSpecial). The
    // counter sits on the media, which stays dark whatever the app theme, like the rest of the on-media chrome
    // (XgramM3MediaChrome.onMedia), so neither follows a light app theme.
    init(14f, ColorId.white, Screen.dp(16f), 0, Screen.dp(9f) + Screen.dp(10f));
    if (Config.HARDWARE_CLIP_PATH_FIX) {
      Views.setLayerType(this, LAYER_TYPE_HARDWARE);
    }
  }

  // XGram M3E: the count beside the opened photo's check, two connected buttons (XgramPickButtons)

  private com.fahadali.xgram.appearance.XgramPickButtons.Surface xgramSurface;
  private com.fahadali.xgram.appearance.XgramPickButtons.Press xgramPress;

  /** Drawn as Material 3 Expressive's button over what is drawn before {@code first}. Expressive design only; before initCounter. */
  public void xgramSetButton (android.view.View first) {
    xgramSurface = new com.fahadali.xgram.appearance.XgramPickButtons.Surface(this, first);
    xgramPress = new com.fahadali.xgram.appearance.XgramPickButtons.Press(this);
    init(17f, ColorId.white, Screen.dp(22f), 0, Screen.dp(30f)); // the numerals' baseline in 48dp
  }

  @Override
  public void onInitializeAccessibilityNodeInfo (android.view.accessibility.AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(info);
    info.setClassName(android.widget.Button.class.getName());
    info.setContentDescription(org.thunderdog.challegram.core.Lang.getString(org.thunderdog.challegram.R.string.XgramPickCount, String.valueOf(getCounter())));
  }

  @Override
  protected void drawableStateChanged () {
    super.drawableStateChanged();
    if (xgramPress != null) {
      xgramPress.set(isPressed());
    }
  }

  @Override
  protected boolean needSpecial () {
    return true;
  }

  private Path path = Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT ? new Path() : null;
  private float lastLeft, lastRight;

  @Override
  protected boolean alignRight () {
    return false;
  }

  @Override
  protected void drawSpecial (Canvas c, int width, int add) {
    c.save();

    if (xgramSurface != null) {
      final int size = getMeasuredHeight();
      lastLeft = Math.min(getMeasuredWidth() - size, getMeasuredWidth() - add - Screen.dp(17f) * 2);
      lastRight = getMeasuredWidth();
      c.clipPath(com.fahadali.xgram.appearance.XgramPickButtons.drawCount(c, xgramSurface, lastLeft, lastRight, size, xgramPress.get()));
      c.translate((lastLeft + lastRight) / 2f - width / 2f, 0);
      return;
    }

    int viewWidth = getMeasuredWidth();
    int viewHeight = getMeasuredHeight();
    int radius = viewHeight / 2;

    RectF rectF = Paints.getRectF();

    float strokeWidth = Screen.dp(2f);
    float left = viewWidth - radius - radius - add / 2 + strokeWidth / 2;
    float right = viewWidth - strokeWidth / 2;
    rectF.set(left, strokeWidth / 2, right, viewHeight - strokeWidth / 2);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      c.drawRoundRect(rectF, radius, radius, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(com.fahadali.xgram.appearance.XgramM3MediaChrome.onMedia(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGHEST), .9f)));
    } else {
      c.drawRoundRect(rectF, radius, radius, Paints.fillingPaint(0xa0000000));
      c.drawRoundRect(rectF, radius, radius, Paints.getProgressPaint(0xffffffff, strokeWidth));
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT && path != null) {
      if (lastLeft != left || lastRight != right) {
        lastLeft = left;
        lastRight = right;
        path.reset();
        path.addRoundRect(rectF, radius, radius, Path.Direction.CCW);
      }
      try {
        c.clipPath(path);
      } catch (Throwable ignored) { }
    }

    int textLeft = (int) (left + right) / 2 - width / 2;
    c.translate(textLeft, 0);
  }

  @Override
  protected void restoreSpecial (Canvas c) {
    c.restore();
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    int size = getLayoutParams().height;
    setMeasuredDimension(size + fullWidth, heightMeasureSpec);
    setPivotX(getMeasuredWidth() - size / 2);
    setPivotY(getMeasuredHeight() / 2);
  }

  @Override
  public boolean onTouchEvent (MotionEvent event) {
    if (xgramSurface != null && event.getAction() == MotionEvent.ACTION_DOWN && event.getX() < lastLeft) {
      return false; // XGram: the view is as wide as five numerals, the button isn't
    }
    return Views.isValid(this) && super.onTouchEvent(event);
  }
}
