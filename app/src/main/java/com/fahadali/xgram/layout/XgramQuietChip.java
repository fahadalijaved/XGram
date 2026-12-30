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
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.accessibility.AccessibilityNodeInfo;

import com.fahadali.xgram.alerts.XgramQuietHours;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;

/**
 * "Until 07:00" in the side menu's header while it is quiet (XgramQuietHours), across from the photo. With Expressive
 * design a chip of Material 3: 32dp, 8dp corners, an 18dp icon, filled as a chip that is on. Without it a round one over
 * the photo that fills the header: white on dark glass. The view is 48dp high, the touch target, and as wide as the chip.
 */
public final class XgramQuietChip extends XgramNavRail.StateView {
  /** The touch target's height, and the chip drawn in its middle. */
  public static final float TARGET = 48f;
  private static final float HEIGHT = 32f, ICON = 18f, ICON_START = 8f, ICON_GAP = 8f, TEXT_END = 16f;

  private final boolean m3 = XgramExpressive.isEnabled();
  private final Drawable icon;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
  private String text = "";
  private float textWidth;

  public XgramQuietChip (Context context) {
    super(context);
    icon = Drawables.get(context.getResources(), R.drawable.baseline_notifications_paused_24);
    final float size = m3 ? XgramExpressive.textSizeSp(XgramExpressive.TS_LABEL_L) : 14f;
    textPaint.setTypeface(m3 ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false) : Fonts.getRobotoMedium());
    textPaint.setTextSize(Screen.dp(size)); // as the name and the number beside it
    if (m3) {
      textPaint.setLetterSpacing(XgramExpressive.trackingSp(XgramExpressive.TS_LABEL_L) / size);
    }
  }

  /**
   * What it says, in at most {@code maxWidth}: until when, or only the time, or that the quiet hours are on without an end.
   * Where that doesn't fit whole it is the icon alone: TalkBack and the page behind it say the rest.
   */
  public void update (int maxWidth) {
    final float room = maxWidth - Screen.dpf(ICON_START + ICON + ICON_GAP + TEXT_END);
    final String until = XgramQuietHours.until();
    String text = until != null ? until : Lang.getString(R.string.XgramQuiet);
    if (until != null && textPaint.measureText(text) > room) {
      text = XgramQuietHours.endTime();
    }
    if (textPaint.measureText(text) > room) {
      text = "";
    }
    setContentDescription(Lang.getString(R.string.XgramQuiet) + ", " + XgramQuietHours.status());
    if (!text.equals(this.text)) {
      this.text = text;
      textWidth = textPaint.measureText(text);
      requestLayout();
      invalidate();
    }
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    final float width = text.isEmpty() ? Screen.dpf(HEIGHT) : Screen.dpf(ICON_START + ICON + ICON_GAP + TEXT_END) + textWidth;
    setMeasuredDimension((int) Math.ceil(width), Screen.dp(TARGET));
  }

  @Override
  protected int stateLayerColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : 0xffffffff;
  }

  @Override
  protected void onDraw (Canvas c) {
    final boolean rtl = Lang.rtl();
    final int width = getWidth();
    final float cy = getHeight() / 2f, half = Screen.dpf(HEIGHT) / 2f, radius = m3 ? Screen.dpf(XgramExpressive.CORNER_S) : half;
    paint.setColor(m3 ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) : 0x80000000);
    c.drawRoundRect(0, cy - half, width, cy + half, radius, radius, paint);
    setStateShape(0, cy - half, width, cy + half, radius);
    drawState(c);
    final int content = stateLayerColor();
    final float iconCenter = text.isEmpty() ? width / 2f : Screen.dpf(ICON_START + ICON / 2f), textStart = Screen.dpf(ICON_START + ICON + ICON_GAP);
    XgramNavRail.drawIcon(c, icon, rtl ? width - iconCenter : iconCenter, cy, Screen.dpf(ICON), content, 1f);
    textPaint.setColor(content);
    c.drawText(text, rtl ? width - textStart - textWidth : textStart, cy - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint);
  }

  @Override
  public void onInitializeAccessibilityNodeInfo (AccessibilityNodeInfo info) {
    super.onInitializeAccessibilityNodeInfo(info);
    info.setClassName("android.widget.Button"); // it opens the page
  }
}
