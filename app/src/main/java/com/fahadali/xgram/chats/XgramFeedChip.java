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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.widget.TextView;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.appearance.XgramPickButtons;

import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.core.ColorUtils;

/**
 * A topic in the Feed's interests card with Expressive design, Material's toggle button: a pill while it is off, a rounded
 * square in the primary color once it is picked, tighter while it is pressed.
 */
@SuppressLint({"ViewConstructor", "AppCompatCustomView"})
final class XgramFeedChip extends TextView implements FactorAnimator.Target {
  private final XgramPickButtons.Press press = new XgramPickButtons.Press(this);
  private final BoolAnimator picked = new BoolAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 200L);
  private final RectF rect = new RectF();

  XgramFeedChip (Context context) {
    super(context);
    setWillNotDraw(false);
  }

  void setPicked (boolean isPicked, boolean animated) {
    XgramAppMotion.use(picked, XgramExpressive.SPATIAL_FAST, true);
    picked.setValue(isPicked, animated && isAttachedToWindow() && !XgramMotion.reduce());
    updateText();
  }

  private float factor () {
    return Math.max(0f, Math.min(1f, picked.getFloatValue()));
  }

  private void updateText () {
    setTextColor(ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.ON_SURFACE), XgramExpressive.color(XgramExpressive.ON_PRIMARY), factor()));
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    updateText();
    invalidate();
  }

  @Override
  public void onInitializeAccessibilityNodeInfo (android.view.accessibility.AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(info);
    info.setClassName(android.widget.CheckBox.class.getName());
    info.setCheckable(true);
    info.setChecked(picked.getValue());
  }

  @Override
  protected void drawableStateChanged () {
    super.drawableStateChanged();
    if (press != null) { // called from the constructor of TextView
      press.set(isPressed());
    }
  }

  @Override
  protected void onDraw (Canvas c) {
    final float f = factor(), p = press.get(), full = getHeight() / 2f;
    float corner = full + (Screen.dpf(14f) - full) * f;
    corner += (Screen.dpf(9f) - corner) * p;
    rect.set(getScrollX(), getScrollY(), getScrollX() + getWidth(), getScrollY() + getHeight()); // one centred line: TextView scrolls to it
    c.drawRoundRect(rect, corner, corner, Paints.fillingPaint(ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.SURFACE_BRIGHT), XgramExpressive.color(XgramExpressive.PRIMARY), f)));
    super.onDraw(c);
  }
}
