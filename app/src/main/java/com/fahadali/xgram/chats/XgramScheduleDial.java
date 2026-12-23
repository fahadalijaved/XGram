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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;

import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.widget.RootFrameLayout;

/**
 * Schedule by dial: hold Send, slide to the side without lifting the finger, and a quarter ring opens around the button
 * with a few times on it (15 minutes to tomorrow morning, and a calendar for any other). The one the finger points at is
 * lit, a card beside the ring says when that is, and letting go schedules the message; back on the button, letting go
 * does nothing.
 * <p>
 * Only the drawing and which time is picked: the gesture is HapticMenuHelper's, sending is the chat's. Expressive
 * design: a surfaceContainerHigh ring, primaryContainer up to the picked time, a primary thumb that springs from one
 * time to the next. Classic: the theme's filling and its accent.
 */
public final class XgramScheduleDial extends View implements RootFrameLayout.MarginModifier {
  /** One time on the ring: a short label or an icon there, and what the card says. */
  public static final class Option {
    public final @Nullable String label;
    public final @Nullable Drawable icon;
    public final String title, subtitle;
    /** Unix time in seconds, or 0 for the calendar. */
    public final int sendDate;

    public Option (@Nullable String label, @Nullable Drawable icon, String title, String subtitle, int sendDate) {
      this.label = label;
      this.icon = icon != null ? icon.mutate() : null;
      this.title = title;
      this.subtitle = subtitle;
      this.sendDate = sendDate;
    }
  }

  public interface Callback {
    void onDialPicked (Option option);
  }

  /** The middle of the ring, its width, the thumb; how far from the button a finger points at a time (all dp). */
  private static final float RADIUS = 140f, BAND = 52f, THUMB = 22f, DEAD_ZONE = 52f;
  private static final float BUTTON = 20f, CARD_GAP = 16f, CARD_HEIGHT = 64f, CARD_CORNER = 16f, TICK = 5f, TICK_INSET = 4f;
  /** A time counts once the dial was there to be seen: a flick that opens it and lifts at once cancels instead. */
  private static final long MIN_OPEN_MS = 180L;
  /** The room it needs above the button's centre (dp): the ring and its card. */
  public static final float ROOM = 200f;
  /** The ring goes on under the first time and past the last one, off the screen's edges. */
  private static final float START_ANGLE = 180f, SWEEP = 90f, EXTRA_BEFORE = 26f, EXTRA_AFTER = 24f;
  private static final int TICKS_PER_STEP = 3;

  private final Option[] options;
  private final Callback callback;
  private final String cancelText;
  private final Drawable buttonIcon;
  private final boolean rtl, m3 = XgramExpressive.isEnabled();
  private float centerX, centerY;
  /** The button's centre and the last finger, on the screen: this view's own place is only known once it is laid out. */
  private float anchorX, anchorY, fingerX, fingerY;
  private boolean hasFinger;
  private long openedAt;
  private final int[] at = new int[2];
  private int selected = -1;
  private boolean scrim;

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF();
  private final Typeface labelFace, titleFace, subtitleFace;

  /** 0: closed, 1: open (it may spring past 1). */
  private final XgramMotion.Value open = new XgramMotion.Value(XgramExpressive.SPATIAL_DEFAULT, 0f, (v, value, velocity) -> invalidate());
  /** Where the thumb is, in options (0 the first), and whether there is one. */
  private final XgramMotion.Value thumb = new XgramMotion.Value(XgramExpressive.SPATIAL_FAST, 0f, (v, value, velocity) -> invalidate());
  private final XgramMotion.Value lit = new XgramMotion.Value(XgramExpressive.EFFECTS_FAST, 0f, (v, value, velocity) -> invalidate());

  public XgramScheduleDial (Context context, Option[] options, Drawable buttonIcon, String cancelText, boolean rtl, Callback callback) {
    super(context);
    this.options = options;
    this.callback = callback;
    this.buttonIcon = buttonIcon.mutate();
    this.cancelText = cancelText;
    this.rtl = rtl;
    this.labelFace = m3 ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, true) : Fonts.getRobotoMedium();
    this.titleFace = m3 ? XgramExpressive.typeface(XgramExpressive.TS_TITLE_M, true) : Fonts.getRobotoMedium();
    this.subtitleFace = m3 ? XgramExpressive.typeface(XgramExpressive.TS_BODY_M, false) : Fonts.getRobotoRegular();
  }

  /** The button's centre on the screen, and whether the dial darkens what is behind it (nothing else has). */
  public void open (float screenX, float screenY, boolean scrim) {
    this.anchorX = screenX;
    this.anchorY = screenY;
    this.scrim = scrim;
    this.openedAt = SystemClock.uptimeMillis();
    setTranslationZ(Screen.dp(24f)); // over the menu it takes the place of, for drawing and for touches
    place();
    if (XgramMotion.reduce()) {
      open.setValue(1f);
      invalidate();
    } else {
      open.animateTo(1f);
    }
  }

  /** The top of the ring and its card in this view: what is above the button (the message's preview) stays clear of it. */
  public float top () {
    final float outer = RADIUS + BAND / 2f;
    return centerY - Screen.dp(Math.max(outer, outer * .7072f + CARD_HEIGHT));
  }

  public float openFactor () {
    return Math.max(0f, Math.min(1f, open.getValue()));
  }

  private void place () {
    if (getWidth() > 0) {
      getLocationOnScreen(at);
      centerX = anchorX - at[0];
      centerY = anchorY - at[1];
    }
  }

  @Override
  protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    place();
    if (hasFinger) {
      point(fingerX - at[0], fingerY - at[1]);
    }
  }

  /** The whole popup is the dial's: the insets a popup gives its children would move the ring away from the button. */
  @Override
  public void onApplyMarginInsets (View child, FrameLayout.LayoutParams params, Rect legacyInsets, Rect insets, Rect insetsWithoutIme) {
    params.setMargins(0, 0, 0, 0);
  }

  /** Another finger never reaches what the dial covers. */
  @Override
  public boolean onTouchEvent (MotionEvent event) {
    return true;
  }

  /** The finger on the screen: the time it points at, or none while it is on (or near) the button. */
  public void onFinger (float screenX, float screenY) {
    fingerX = screenX;
    fingerY = screenY;
    hasFinger = true;
    if (getWidth() > 0) {
      place();
      point(screenX - at[0], screenY - at[1]);
    }
  }

  private void point (float x, float y) {
    final float dx = rtl ? x - centerX : centerX - x, dy = centerY - y; // away from the screen's edge, and up
    int index = -1;
    if (Math.hypot(dx, dy) >= Screen.dp(DEAD_ZONE)) {
      final double angle = Math.toDegrees(Math.atan2(dy, dx)); // 0: beside the button, 90: right above it
      final float step = SWEEP / (options.length - 1);
      if (angle >= -EXTRA_BEFORE && angle <= SWEEP + EXTRA_AFTER) {
        index = Math.max(0, Math.min(options.length - 1, (int) Math.round(angle / step)));
        if (selected != -1 && index != selected && Math.abs(angle / step - selected) < .62f) {
          index = selected; // between two times the picked one stays: no flicker, no wrong one while lifting the finger
        }
      }
    }
    select(index);
  }

  private void select (int index) {
    if (selected == index) {
      return;
    }
    final boolean first = selected == -1;
    selected = index;
    if (index != -1) {
      XgramHaptics.tick(this);
      if (first && lit.getValue() < .05f || XgramMotion.reduce()) {
        thumb.setValue(index);
      } else {
        thumb.animateTo(index);
      }
    }
    if (XgramMotion.reduce()) {
      lit.setValue(index != -1 ? 1f : 0f);
    } else {
      lit.animateTo(index != -1 ? 1f : 0f);
    }
    invalidate();
  }

  @Nullable
  public Option selected () {
    return selected != -1 ? options[selected] : null;
  }

  /** Goes away with the menu's popup. */
  public void close () {
    if (XgramMotion.reduce()) {
      open.setValue(0f);
      invalidate();
    } else {
      open.setSpring(XgramExpressive.EFFECTS_FAST).animateTo(0f);
    }
  }

  /** The finger was lifted: the time it pointed at is taken. False when there was none, or too soon to have seen it. */
  public boolean release () {
    final Option option = selected();
    if (option == null || SystemClock.uptimeMillis() - openedAt < MIN_OPEN_MS) {
      return false;
    }
    XgramHaptics.confirm(this);
    callback.onDialPicked(option);
    return true;
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    open.cancel();
    thumb.cancel();
    lit.cancel();
  }

  // Drawing

  private static int alpha (int color, float alpha) {
    return XgramExpressive.withAlpha(color, alpha); // of the color's own alpha, clamped
  }

  private int ringColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.filling);
  }

  private int accent () {
    if (m3) {
      return XgramExpressive.color(XgramExpressive.PRIMARY);
    }
    // Light text on the lighter themes' accent is hard to read at this size: a bit deeper then
    final int accent = Theme.getColor(ColorId.fillingPositive);
    return luminance(onAccent()) > luminance(accent) ? me.vkryl.core.ColorUtils.fromToArgb(accent, 0xff000000, .25f) : accent;
  }

  private static float luminance (int color) {
    return .299f * (color >> 16 & 0xff) + .587f * (color >> 8 & 0xff) + .114f * (color & 0xff);
  }

  private int onAccent () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_PRIMARY) : Theme.getColor(ColorId.fillingPositiveContent);
  }

  private int trail () {
    return m3 ? XgramExpressive.color(XgramExpressive.PRIMARY_CONTAINER) : me.vkryl.core.ColorUtils.fromToArgb(ringColor(), accent(), .35f);
  }

  private int onTrail () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_PRIMARY_CONTAINER) : Theme.getColor(ColorId.text);
  }

  private int text () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text);
  }

  private int textSecondary () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight);
  }

  /** The canvas angle of a place on the ring, in options. */
  private float angleAt (float position) {
    final float angle = START_ANGLE + SWEEP * position / (options.length - 1);
    return rtl ? 540f - angle : angle; // mirrored: from the other side, up
  }

  private float xAt (float angle, float radius) {
    return centerX + (float) (Math.cos(Math.toRadians(angle)) * radius);
  }

  private float yAt (float angle, float radius) {
    return centerY + (float) (Math.sin(Math.toRadians(angle)) * radius);
  }

  private void arc (Canvas c, float from, float to, float radius) {
    final float a = angleAt(from), b = angleAt(to);
    rect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
    c.drawArc(rect, Math.min(a, b), Math.abs(b - a), false, paint);
  }

  @Override
  protected void onDraw (@NonNull Canvas c) {
    final float progress = open.getValue(), visible = openFactor();
    if (visible <= 0f) {
      return;
    }
    final float fade = Math.min(1f, visible * 1.6f);
    if (scrim) {
      c.drawColor(alpha(0x66000000, visible));
    }
    final int last = options.length - 1;
    final float step = SWEEP / last;
    final float radius = Screen.dp(RADIUS) * (.82f + .18f * progress), band = Screen.dp(BAND);
    final float before = -EXTRA_BEFORE / step, after = last + EXTRA_AFTER / step;
    final float end = before + (after - before) * visible; // it grows from beside the button upwards
    final float litFactor = Math.max(0f, Math.min(1f, lit.getValue()));
    final float position = Math.max(-.25f, Math.min(last + .25f, thumb.getValue()));

    // Ring, and its part up to the picked time
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeCap(Paint.Cap.BUTT);
    paint.setStrokeWidth(band);
    paint.setColor(alpha(ringColor(), fade));
    arc(c, before, end, radius);
    if (litFactor > 0f) {
      paint.setColor(alpha(trail(), fade * litFactor));
      arc(c, before, Math.min(end, position), radius);
    }

    // Small marks along its outer edge, as on a watch
    paint.setStrokeWidth(Math.max(1f, Screen.dp(1.5f)));
    paint.setStrokeCap(Paint.Cap.ROUND);
    final float markTo = radius + band / 2f - Screen.dp(TICK_INSET), markFrom = markTo - Screen.dp(TICK);
    for (int i = 0; i <= last * TICKS_PER_STEP; i++) {
      final float mark = i / (float) TICKS_PER_STEP;
      if (mark > end) {
        break;
      }
      if (i % TICKS_PER_STEP == 0) {
        continue; // a time is there
      }
      final float angle = angleAt(mark);
      paint.setColor(alpha(litFactor > 0f && mark < position ? me.vkryl.core.ColorUtils.fromToArgb(textSecondary(), onTrail(), litFactor) : textSecondary(), fade * .55f));
      c.drawLine(xAt(angle, markFrom), yAt(angle, markFrom), xAt(angle, markTo), yAt(angle, markTo), paint);
    }

    // Thumb and the times
    paint.setStyle(Paint.Style.FILL);
    if (litFactor > 0f) {
      final float angle = angleAt(position);
      paint.setColor(alpha(accent(), fade * litFactor));
      c.drawCircle(xAt(angle, radius), yAt(angle, radius), Screen.dp(THUMB) * (.7f + .3f * litFactor), paint);
    }
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setTypeface(labelFace);
    textPaint.setTextSize(Screen.dp(14f));
    final float labelShift = -(textPaint.ascent() + textPaint.descent()) / 2f;
    for (int i = 0; i <= last; i++) {
      final float appear = Math.max(0f, Math.min(1f, (end - i) * 1.5f));
      if (appear <= 0f) {
        continue;
      }
      final float under = litFactor * Math.max(0f, 1f - Math.abs(i - position) * 2f); // the thumb is under it
      final int plain = m3 ? textSecondary() : text(); // the classic themes' light text is too faint for these
      int color = litFactor > 0f && i < position ? me.vkryl.core.ColorUtils.fromToArgb(plain, onTrail(), litFactor) : plain;
      color = alpha(me.vkryl.core.ColorUtils.fromToArgb(color, onAccent(), under), fade * appear);
      final float angle = angleAt(i), x = xAt(angle, radius), y = yAt(angle, radius);
      final Option option = options[i];
      if (option.icon != null) {
        final int half = Screen.dp(11f);
        option.icon.setBounds(Math.round(x) - half, Math.round(y) - half, Math.round(x) + half, Math.round(y) + half);
        option.icon.setTint(color);
        option.icon.draw(c);
      } else if (option.label != null) {
        textPaint.setColor(color);
        c.drawText(option.label, x, y + labelShift, textPaint);
      }
    }

    // The button, as a clock now
    paint.setColor(alpha(accent(), fade));
    c.drawCircle(centerX, centerY, Screen.dp(BUTTON), paint);
    final int half = Screen.dp(12f);
    buttonIcon.setBounds(Math.round(centerX) - half, Math.round(centerY) - half, Math.round(centerX) + half, Math.round(centerY) + half);
    buttonIcon.setTint(alpha(onAccent(), fade));
    buttonIcon.draw(c);

    drawCard(c, radius + band / 2f, fade);
  }

  /** What the picked time is ("in 1 hour", "today at 20:49"), outside the ring at its middle, away from the finger. */
  private void drawCard (Canvas c, float outer, float fade) {
    final boolean none = selected == -1;
    final String title = none ? cancelText : options[selected].title, subtitle = none ? null : options[selected].subtitle;
    textPaint.setTypeface(titleFace);
    textPaint.setTextSize(Screen.dp(18f));
    final float titleWidth = textPaint.measureText(title);
    float width = titleWidth;
    if (subtitle != null) {
      textPaint.setTypeface(subtitleFace);
      textPaint.setTextSize(Screen.dp(14f));
      width = Math.max(width, textPaint.measureText(subtitle));
    }
    final float padX = Screen.dp(16f), height = Screen.dp(subtitle != null ? CARD_HEIGHT : 44f), gap = Screen.dp(CARD_GAP);
    final float edge = xAt(rtl ? 315f : 225f, outer) + (rtl ? gap : -gap), bottom = yAt(225f, outer);
    final float margin = Screen.dp(12f);
    float left = rtl ? edge : edge - width - padX * 2f;
    left = Math.max(margin, Math.min(getWidth() - margin - width - padX * 2f, left));
    rect.set(left, bottom - height, left + width + padX * 2f, bottom);
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(alpha(ringColor(), fade));
    final float corner = Screen.dp(m3 ? CARD_CORNER : 10f);
    c.drawRoundRect(rect, corner, corner, paint);
    textPaint.setTextAlign(rtl ? Paint.Align.LEFT : Paint.Align.RIGHT);
    final float x = rtl ? rect.left + padX : rect.right - padX;
    textPaint.setTypeface(titleFace);
    textPaint.setTextSize(Screen.dp(18f));
    textPaint.setColor(alpha(none ? textSecondary() : text(), fade));
    c.drawText(title, x, subtitle != null ? rect.top + Screen.dp(28f) : rect.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint);
    if (subtitle != null) {
      textPaint.setTypeface(subtitleFace);
      textPaint.setTextSize(Screen.dp(14f));
      textPaint.setColor(alpha(textSecondary(), fade));
      c.drawText(subtitle, x, rect.top + Screen.dp(49f), textPaint);
    }
  }
}
