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

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

/**
 * Hold a playing video and it runs at 2x until the finger is lifted; a slide to the side makes it faster or slower, in
 * steps (Chats and messages > Gestures). The speed picked in the viewer's menu ({@link #base}) is what it goes back to;
 * that one stays until the viewer is closed.
 */
public final class XgramHoldSpeed implements Runnable {
  public static final float[] SPEEDS = {.5f, 1f, 1.5f, 2f, 2.5f, 3f};
  private static final int FIRST = 3;
  private static final float STEP_DP = 44f;

  private static float base = 1f;

  /** The speed videos play at while nothing is held. */
  public static float base () {
    return base;
  }

  public static void setBase (float speed) {
    base = speed;
  }

  public static String name (float speed) {
    return (speed == Math.round(speed) ? Integer.toString(Math.round(speed)) : Float.toString(speed)) + "×";
  }

  public interface Host {
    /** A video plays under the finger, not zoomed, and nothing else moves. */
    boolean canHoldSpeed ();
    void setHoldSpeed (float speed);
    /** The gesture underneath ends without a tap. */
    void cancelTouches ();
  }

  /** What {@link #onTouchEvent} did with an event: it goes on as usual, or it is taken. */
  private final View view;
  private final Host host;
  private float downX, downY, holdX, lastX;
  private boolean isDown, isHeld;
  private int step;

  public XgramHoldSpeed (View view, Host host) {
    this.view = view;
    this.host = host;
  }

  public boolean isHeld () {
    return isHeld;
  }

  /** @return whether the event is taken */
  public boolean onTouchEvent (MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        end();
        if (XgramSettings.instance().holdVideoSpeed() && host.canHoldSpeed()) {
          isDown = true;
          downX = lastX = e.getX();
          downY = e.getY();
          view.postDelayed(this, ViewConfiguration.getLongPressTimeout());
        }
        return false;
      case MotionEvent.ACTION_MOVE:
        lastX = e.getX();
        if (isHeld) {
          final int moved = Math.round((lastX - holdX) / Screen.dp(STEP_DP));
          final int next = Math.max(0, Math.min(SPEEDS.length - 1, FIRST + moved));
          if (next != step) {
            step = next;
            XgramHaptics.segmentTick(view);
            host.setHoldSpeed(SPEEDS[step]);
          }
          return true;
        }
        if (isDown && Math.max(Math.abs(e.getX() - downX), Math.abs(e.getY() - downY)) > Screen.getTouchSlop()) {
          forget();
        }
        return false;
      case MotionEvent.ACTION_POINTER_DOWN:
        forget();
        return isHeld;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        final boolean wasHeld = isHeld;
        end();
        return wasHeld;
      }
    }
    return isHeld;
  }

  private void forget () {
    isDown = false;
    view.removeCallbacks(this);
  }

  /** Lifted, or the video went away: the speed from before. */
  public void end () {
    forget();
    if (isHeld) {
      isHeld = false;
      host.setHoldSpeed(0f);
    }
  }

  @Override
  public void run () {
    if (!isDown || !host.canHoldSpeed()) {
      return;
    }
    isDown = false;
    isHeld = true;
    holdX = lastX;
    step = FIRST;
    XgramHaptics.longPress(view);
    host.cancelTouches();
    if (view.getParent() != null) {
      view.getParent().requestDisallowInterceptTouchEvent(true); // a slide belongs to the speed now
    }
    host.setHoldSpeed(SPEEDS[step]);
  }

  /** The pill over the video: the speed, and under it for the first times what a slide does. */
  public static final class Sign {
    private final View view;
    private final XgramMotion.Value shown;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float alpha;
    private float speed = 2f;
    private boolean isShown, hasHint;
    private @Nullable Drawable icon;

    public Sign (View view) {
      this.view = view;
      this.shown = new XgramMotion.Value(XgramExpressive.EFFECTS_DEFAULT, 0f, (v, value, velocity) -> {
        alpha = Math.max(0f, Math.min(1f, value));
        view.invalidate();
      });
      text.setTypeface(Fonts.getRobotoMedium());
      hint.setTypeface(Fonts.getRobotoRegular());
      hint.setTextAlign(Paint.Align.CENTER);
    }

    /** {@code speed} 0: it goes. */
    public void set (float speed) {
      final boolean show = speed > 0f;
      if (show) {
        this.speed = speed;
        if (!isShown) {
          hasHint = XgramSettings.instance().takeHint("hold_speed", 3);
        }
      }
      if (isShown != show) {
        isShown = show;
        shown.animateTo(show ? 1f : 0f);
      }
      view.invalidate();
    }

    public void draw (Canvas c, int width, int top) {
      if (alpha <= 0f) {
        return;
      }
      text.setTextSize(Screen.sp(16f));
      hint.setTextSize(Screen.sp(13f));
      final String name = name(speed);
      final float iconSize = Screen.dp(20f), gap = Screen.dp(6f), height = Screen.dp(40f);
      final float textWidth = Math.max(text.measureText(name), text.measureText("2.5×")); // the pill keeps its size
      final float pill = Screen.dp(16f) * 2 + textWidth + gap + iconSize;
      final float left = (width - pill) / 2f;
      rect.set(left, top, left + pill, top + height);
      fill.setColor(ColorUtils.setAlphaComponent(0xff000000, (int) (150 * alpha)));
      c.drawRoundRect(rect, height / 2f, height / 2f, fill);
      final int white = ColorUtils.setAlphaComponent(0xffffffff, (int) (255 * alpha));
      text.setColor(white);
      c.drawText(name, left + Screen.dp(16f) + (textWidth - text.measureText(name)) / 2f, rect.centerY() - (text.ascent() + text.descent()) / 2f, text);
      if (icon == null) {
        icon = Drawables.get(view.getResources(), R.drawable.baseline_fast_forward_24);
      }
      if (icon != null) {
        final float scale = iconSize / icon.getMinimumWidth();
        c.save();
        c.translate(rect.right - Screen.dp(16f) - iconSize, rect.centerY() - iconSize / 2f);
        c.scale(speed < 1f ? -scale : scale, scale, 0f, 0f); // slower: it points back
        if (speed < 1f) {
          c.translate(-icon.getMinimumWidth(), 0f);
        }
        final Paint paint = Paints.getPorterDuffPaint(0xffffffff);
        paint.setAlpha((int) (255 * alpha));
        Drawables.draw(c, icon, 0f, 0f, paint);
        paint.setAlpha(255);
        c.restore();
      }
      if (hasHint) {
        hint.setColor(white);
        hint.setShadowLayer(Screen.dp(2f), 0f, 0f, ColorUtils.setAlphaComponent(0xff000000, (int) (160 * alpha)));
        c.drawText(Lang.getString(R.string.XgramHoldSpeedHint), width / 2f, rect.bottom + Screen.dp(20f), hint);
      }
    }
  }
}
