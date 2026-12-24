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
 * File created on 23/10/2016
 */
package org.thunderdog.challegram.component.attach;

import android.content.Context;
import android.view.MotionEvent;

import androidx.recyclerview.widget.RecyclerView;

public class MediaBottomBaseRecyclerView extends RecyclerView {
  public MediaBottomBaseRecyclerView (Context context) {
    super(context);
  }

  private boolean isDown;

  @Override
  public boolean onInterceptTouchEvent (MotionEvent e) {
    switch (e.getAction()) {
      case MotionEvent.ACTION_DOWN: {
        isDown = true;
        break;
      }
      case MotionEvent.ACTION_UP: {
        isDown = false;
        break;
      }
    }
    return super.onInterceptTouchEvent(e);
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    switch (e.getAction()) {
      case MotionEvent.ACTION_DOWN: {
        isDown = true;
        break;
      }
      case MotionEvent.ACTION_UP: {
        isDown = false;
        break;
      }
      case MotionEvent.ACTION_CANCEL: {
        if (xgramCancelListener != null) {
          xgramCancelListener.run(); // XGram: the item touch listeners never get this cancel (see below)
        }
        break;
      }
    }
    return e.getAction() != MotionEvent.ACTION_CANCEL && super.onTouchEvent(e);
  }

  private @androidx.annotation.Nullable Runnable xgramCancelListener;

  /** XGram: told when this list swallows a cancel, which its item touch listeners (drag-select) then never see. */
  public void xgramSetCancelListener (@androidx.annotation.Nullable Runnable listener) {
    this.xgramCancelListener = listener;
  }

  /**
   * XGram: {@code offsetInWindow} is how far the list itself has moved since the last event, as the sheet does when the
   * list is pulled down at its top. RecyclerView keeps that value, and it stays as it was while there is no nested
   * parent, so in a drag that comes from {@link #processEvent} instead: every move up was taken for one down, and the
   * list didn't scroll again until the sheet was closed.
   */
  @Override
  public boolean dispatchNestedPreScroll (int dx, int dy, int[] consumed, int[] offsetInWindow, int type) {
    if (offsetInWindow != null) {
      offsetInWindow[0] = offsetInWindow[1] = 0;
    }
    return super.dispatchNestedPreScroll(dx, dy, consumed, offsetInWindow, type);
  }

  public void processEvent (MotionEvent e) {
    if (isDown) {
      dispatchTouchEvent(e);
    }
  }
}
