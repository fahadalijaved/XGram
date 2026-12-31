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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Which part of your own photo is the wallpaper: {zoom, x, y}. The zoom counts from the size at which the photo just covers
 * the chat (1), x and y are the point of the photo in the middle of the chat (0 to 1 of its width and height). Kept so and
 * not cut into a file of its own: a foldable's two screens and a phone on its side each show what fits around that point.
 * No frame (null): the middle of the photo, not zoomed.
 */
public final class XgramWallpaperFrame {
  private XgramWallpaperFrame () { }

  private static final float MOST = 5f;

  public static @Nullable String toText (@Nullable float[] frame) {
    return frame != null ? frame[0] + "," + frame[1] + "," + frame[2] : null;
  }

  public static @Nullable float[] fromText (@Nullable String text) {
    if (text == null) {
      return null;
    }
    try {
      final String[] parts = text.split(",");
      final float[] frame = {Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2])};
      return frame[0] >= 1f && frame[0] <= MOST && frame[1] >= 0f && frame[1] <= 1f && frame[2] >= 0f && frame[2] <= 1f ? frame : null;
    } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
      return null;
    }
  }

  /** The nearest point to {@code at} that can be in the middle with no empty edge. */
  private static float within (float at, float size, float viewSize) {
    final float half = Math.min(viewSize / (2f * size), .5f);
    return Math.max(half, Math.min(1f - half, at));
  }

  /** How far the middle of the photo is from the middle of the chat, across or down; {@code size} with the zoom in it. */
  public static float offset (float at, float size, float viewSize) {
    return (.5f - within(at, size, viewSize)) * size;
  }

  /**
   * The frame after the fingers moved by ({@code dx}, {@code dy}) and apart by {@code by}, around ({@code focusX},
   * {@code focusY}): what was under them stays under them. {@code size}: the photo when it just covers the chat.
   */
  public static float[] moved (@Nullable float[] frame, float[] size, float viewWidth, float viewHeight, float dx, float dy, float by, float focusX, float focusY) {
    final float zoom = frame != null ? frame[0] : 1f, next = Math.max(1f, Math.min(MOST, zoom * by));
    return new float[] {
      next,
      along(frame != null ? frame[1] : .5f, size[0], viewWidth, zoom, next, dx, focusX - viewWidth / 2f),
      along(frame != null ? frame[2] : .5f, size[1], viewHeight, zoom, next, dy, focusY - viewHeight / 2f)
    };
  }

  private static float along (float at, float size, float viewSize, float zoom, float next, float d, float focus) {
    final float under = within(at, size * zoom, viewSize) + focus / (size * zoom);
    return within(under - (focus + d) / (size * next), size * next, viewSize);
  }

  /** Over the chat of the wallpaper screen while the photo is moved: one finger moves it, two zoom it as well. */
  @SuppressLint("ViewConstructor")
  public static final class TouchView extends View {
    public interface Target {
      void onMove (float dx, float dy, float by, float focusX, float focusY);
      /** The fingers are off the screen again. */
      void onMoved ();
    }

    private final Target target;
    private final int slop;
    private float x, y, span;
    private boolean moves;

    public TouchView (Context context, @NonNull Target target) {
      super(context);
      this.target = target;
      this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent (MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          moves = false;
          getParent().requestDisallowInterceptTouchEvent(true);
          read(e);
          break;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_POINTER_UP: // the fingers that are left go on from where they are
          read(e);
          break;
        case MotionEvent.ACTION_MOVE: {
          final float oldX = x, oldY = y, oldSpan = span;
          read(e);
          if (!moves && e.getPointerCount() == 1 && Math.hypot(x - oldX, y - oldY) < slop) {
            x = oldX;
            y = oldY;
            break;
          }
          moves = true;
          target.onMove(x - oldX, y - oldY, oldSpan > 0f && span > 0f ? span / oldSpan : 1f, oldX, oldY);
          break;
        }
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          if (moves) {
            moves = false;
            target.onMoved();
          }
          break;
      }
      return true;
    }

    /** The middle of the fingers that are down, and how far they are from it. */
    private void read (MotionEvent e) {
      final int up = e.getActionMasked() == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1;
      final int count = e.getPointerCount() - (up != -1 ? 1 : 0);
      x = y = span = 0f;
      for (int i = 0; i < e.getPointerCount(); i++) {
        if (i != up) {
          x += e.getX(i) / count;
          y += e.getY(i) / count;
        }
      }
      if (count > 1) {
        for (int i = 0; i < e.getPointerCount(); i++) {
          if (i != up) {
            span += (float) Math.hypot(e.getX(i) - x, e.getY(i) - y) / count;
          }
        }
      }
    }
  }
}
