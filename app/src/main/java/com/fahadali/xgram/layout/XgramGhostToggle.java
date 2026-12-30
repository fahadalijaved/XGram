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
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.accessibility.AccessibilityNodeInfo;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Screen;

import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;

/**
 * Ghost mode as a button in the side menu's header, across from the photo (Chat list > Side menu > Ghost mode at the
 * top), instead of its switch in the list. With Expressive design the small filled icon toggle button of Material 3:
 * 40dp, round and quiet while off, the primary color with 12dp corners while on, 8dp while pressed. Without it a round
 * button over the photo that fills the header: dark glass while off, white while on. The view is 48dp, the touch target.
 */
public final class XgramGhostToggle extends XgramNavRail.StateView {
  /** The touch target, and the button drawn in its middle. */
  public static final float TARGET = 48f, SIZE = 40f;
  private static final float ICON = 24f;

  private final boolean m3 = XgramExpressive.isEnabled();
  private final Drawable icon;
  private final RectF rect = new RectF();
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  /** On (the colors: effects; the shape: spatial), and the press (the corner). */
  private final XgramExpressive.Spring color, shape, press;
  private boolean isOn, pressedState;

  public XgramGhostToggle (Context context) {
    super(context);
    icon = Drawables.get(context.getResources(), R.drawable.baseline_ghost_24);
    color = new XgramExpressive.Spring(XgramExpressive.EFFECTS_DEFAULT, 0f, (s, value) -> invalidate()).setThreshold(.002f);
    shape = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, 0f, (s, value) -> invalidate()).setThreshold(.002f);
    press = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, 0f, (s, value) -> invalidate()).setThreshold(.002f);
    updateLabel();
  }

  public void updateLabel () {
    setContentDescription(Lang.getString(R.string.XgramGhostMode));
  }

  public void setOn (boolean isOn, boolean animated) {
    this.isOn = isOn;
    final float target = isOn ? 1f : 0f;
    if (animated) {
      color.animateTo(target);
      shape.animateTo(target);
    } else {
      color.setValue(target);
      shape.setValue(target);
    }
    invalidate();
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    setMeasuredDimension(Screen.dp(TARGET), Screen.dp(TARGET));
  }

  @Override
  protected void drawableStateChanged () {
    super.drawableStateChanged();
    final boolean pressed = isPressed();
    if (pressed != pressedState && press != null) {
      pressedState = pressed;
      press.animateTo(pressed ? 1f : 0f);
    }
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    setOn(isOn, false);
    press.setValue(0f);
  }

  private int contentColor () {
    final float on = MathUtils.clamp(color.getValue());
    if (m3) {
      return ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT), XgramExpressive.color(XgramExpressive.ON_PRIMARY), on);
    }
    return ColorUtils.fromToArgb(0xffffffff, 0xff2b3137, on);
  }

  private int containerColor () {
    final float on = MathUtils.clamp(color.getValue());
    if (m3) {
      return ColorUtils.fromToArgb(XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER), XgramExpressive.color(XgramExpressive.PRIMARY), on);
    }
    return ColorUtils.fromToArgb(0x80000000, 0xffffffff, on);
  }

  @Override
  protected int stateLayerColor () {
    return contentColor();
  }

  @Override
  protected void onDraw (Canvas c) {
    final float size = Screen.dpf(SIZE), cx = getWidth() / 2f, cy = getHeight() / 2f;
    rect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
    float radius = size / 2f;
    if (m3) {
      radius += (Screen.dpf(XgramExpressive.CORNER_M) - radius) * MathUtils.clamp(shape.getValue());
      radius += (Screen.dpf(XgramExpressive.CORNER_S) - radius) * MathUtils.clamp(press.getValue());
    }
    paint.setColor(containerColor());
    c.drawRoundRect(rect, radius, radius, paint);
    setStateShape(rect.left, rect.top, rect.right, rect.bottom, radius);
    drawState(c);
    XgramNavRail.drawIcon(c, icon, cx, cy, Screen.dpf(ICON), contentColor(), 1f);
  }

  @Override
  public void onInitializeAccessibilityNodeInfo (AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(info);
    info.setClassName("android.widget.ToggleButton"); // "Ghost mode, on, double tap to toggle"
    info.setCheckable(true);
    info.setChecked(isOn);
    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, Lang.getString(R.string.XgramGhostMode) + ", " + Lang.getString(R.string.Settings)));
  }
}
