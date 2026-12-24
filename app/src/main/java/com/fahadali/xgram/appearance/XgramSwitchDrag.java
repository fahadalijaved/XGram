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

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Screen;

import me.vkryl.core.MathUtils;

/**
 * Drags the handle of a Material 3 switch, as Google's own does since Material 3 1.6 (December 2026): it follows the
 * finger, and lets go to the nearer side, or the way it was thrown. One gesture's worth, on the view whose tap flips the
 * switch (its row, or the switch itself): a tap stays that view's own, and a drag that ends on the other side clicks it
 * once, so everything a tap does (a question first, a request to Telegram) happens the same way.
 */
public final class XgramSwitchDrag implements View.OnTouchListener {
  /** The switch. Positions: 0 off, 1 on. */
  public interface Host {
    float position ();
    boolean isOn ();
    /** The finger moved the handle. */
    void moveTo (float position);
    /** The handle grew under the finger (true), or was let go. */
    void setHeld (boolean held);
    /** Springs the handle to where the switch is now. */
    void settle ();
  }

  /** Way between the two ends of the handle, dp (track 52, handle centers 16 from its ends). */
  private static final float TRAVEL_DP = 20f;
  /** Faster than this the throw decides, not the nearer side (AnchoredDraggableDefaults). */
  private static final float THROW_DP_PER_SECOND = 125f;

  private final Host host;
  private final View target;
  private final int slop;
  private float downX, downY, startPosition;
  private boolean dragging;
  private @Nullable VelocityTracker velocity;

  private XgramSwitchDrag (@NonNull Host host, @NonNull View target) {
    this.host = host;
    this.target = target;
    this.slop = ViewConfiguration.get(target.getContext()).getScaledTouchSlop();
  }

  /** A finger went down on the switch: {@code target} is about to get the same event, and this one with it. */
  @SuppressLint("ClickableViewAccessibility") // taps and TalkBack go to the target, as before
  public static void start (@NonNull Host host, @NonNull View target) {
    target.setOnTouchListener(new XgramSwitchDrag(host, target));
  }

  @SuppressLint("ClickableViewAccessibility")
  @Override
  public boolean onTouch (View v, MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = e.getRawX();
        downY = e.getRawY();
        startPosition = host.position();
        velocity = VelocityTracker.obtain();
        track(e);
        // The page must not take a sideways move for its swipe back; a move up or down gives the gesture to its list
        disallowIntercept(true);
        return false;
      case MotionEvent.ACTION_MOVE: {
        if (velocity == null) {
          return false; // the gesture was let go of below, its last events still come here
        }
        track(e);
        final float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
        if (!dragging) {
          if (Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx)) {
            disallowIntercept(false);
            finish();
            return false;
          }
          if (Math.abs(dx) <= slop) {
            return false;
          }
          dragging = true;
          downX += Math.signum(dx) * slop; // no jump by the slop
          cancelPress(e);
          host.setHeld(true);
        }
        host.moveTo(MathUtils.clamp(startPosition + direction() * (e.getRawX() - downX) / Screen.dpf(TRAVEL_DP)));
        return true;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        if (!dragging) {
          finish();
          return false;
        }
        boolean on = host.isOn();
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
          float speed = 0f;
          if (velocity != null) {
            track(e);
            velocity.computeCurrentVelocity(1000);
            speed = direction() * velocity.getXVelocity();
          }
          on = Math.abs(speed) >= Screen.dpf(THROW_DP_PER_SECOND) ? speed > 0f : host.position() >= .5f;
        }
        finish();
        host.setHeld(false);
        if (on != host.isOn()) {
          target.performClick();
        }
        host.settle(); // where the switch is now: the click may have been refused, or asked something first
        return true;
      }
    }
    return dragging;
  }

  private static float direction () {
    return Lang.rtl() ? -1f : 1f;
  }

  /** The velocity in screen coordinates: the row may move under the finger. */
  private void track (MotionEvent e) {
    if (velocity != null) {
      final MotionEvent copy = MotionEvent.obtain(e);
      copy.setLocation(e.getRawX(), e.getRawY());
      velocity.addMovement(copy);
      copy.recycle();
    }
  }

  /** The row lets go: no ripple, no long press, no click of its own any more. */
  private void cancelPress (MotionEvent e) {
    final MotionEvent cancel = MotionEvent.obtain(e);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    target.onTouchEvent(cancel);
    cancel.recycle();
  }

  private void disallowIntercept (boolean disallow) {
    final ViewParent parent = target.getParent();
    if (parent != null) {
      parent.requestDisallowInterceptTouchEvent(disallow);
    }
  }

  private void finish () {
    dragging = false;
    if (velocity != null) {
      velocity.recycle();
      velocity = null;
    }
    target.setOnTouchListener(null);
  }
}
