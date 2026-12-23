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

import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.widget.PopupLayout;

/**
 * A menu that a long press opened while its finger is still down, as official Telegram's accounts on the Profile tab: the
 * finger slides onto a row, which lights up, and letting go there picks it. Letting go where it was held (the menu may have
 * opened right under it), or anywhere else, leaves the menu open for a tap. The touches come from the view that was held ({@link #onTouchEvent}): Android keeps
 * sending them there, whatever opened above it.
 */
final class XgramSlideMenu {
  /** The finger slides from here (dp): more than the touch slop, so a hand that isn't quite still picks nothing. */
  private static final float START = 24f;

  private final PopupLayout popup;
  private final int[] rowIds;
  private final int[] location = new int[2];
  private final Rect visible = new Rect();
  private float startX, startY;
  private boolean started, moved, finished;
  @Nullable private View marked;

  /** {@code rowIds}: the menu's rows a finger can slide onto (their view ids are the options' ids). */
  XgramSlideMenu (@NonNull PopupLayout popup, @NonNull int[] rowIds) {
    this.popup = popup;
    this.rowIds = rowIds;
  }

  /** The finger lifted, or a new press began: the menu is on its own from here. */
  boolean isFinished () {
    return finished;
  }

  /** The held view's touches while the finger is down. False once the menu no longer takes them. */
  boolean onTouchEvent (@NonNull MotionEvent e) {
    if (finished || popup.isWindowHidden() || popup.isDestroyed()) {
      finish();
      return false;
    }
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        finish();
        return false;
      case MotionEvent.ACTION_MOVE: {
        final float x = e.getRawX(), y = e.getRawY();
        if (!started) {
          started = true;
          startX = x;
          startY = y;
        }
        if (!moved && Math.max(Math.abs(x - startX), Math.abs(y - startY)) > Screen.dp(START)) {
          moved = true;
        }
        if (moved) {
          mark(rowAt(x, y), x, y);
        }
        return true;
      }
      case MotionEvent.ACTION_UP: {
        final View picked = moved ? rowAt(e.getRawX(), e.getRawY()) : null;
        finish();
        if (picked != null) {
          picked.performClick();
        }
        return true;
      }
      case MotionEvent.ACTION_POINTER_DOWN: // a second finger, or the first one of two lifted: a tap picks from here
      case MotionEvent.ACTION_POINTER_UP:
      case MotionEvent.ACTION_CANCEL:
        finish();
        return true;
    }
    return true;
  }

  private void finish () {
    finished = true;
    mark(null, 0f, 0f);
  }

  @Nullable
  private View rowAt (float rawX, float rawY) {
    for (int id : rowIds) {
      final View row = popup.findViewById(id);
      if (row == null || !row.isShown() || !row.getLocalVisibleRect(visible)) {
        continue; // also a row scrolled out of a long menu
      }
      row.getLocationOnScreen(location);
      if (visible.contains((int) rawX - location[0], (int) rawY - location[1])) {
        return row;
      }
    }
    return null;
  }

  private void mark (@Nullable View row, float rawX, float rawY) {
    if (marked == row) {
      return;
    }
    if (marked != null) {
      marked.setPressed(false);
    }
    marked = row;
    if (row != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        // The ripple starts under the finger
        final Drawable background = row.getBackground();
        if (background != null) {
          row.getLocationOnScreen(location);
          background.setHotspot(rawX - location[0], rawY - location[1]);
        }
      }
      row.setPressed(true);
      com.fahadali.xgram.XgramHaptics.segmentTick(row); // a tick per row under the finger
    }
  }
}
