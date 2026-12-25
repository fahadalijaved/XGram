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

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramR5Sheets;

import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.widget.PopupLayout;

import me.vkryl.core.StringUtils;

/**
 * XGram: hold and slide, in one motion, in every menu that a long press opens (a sheet, a compact popup, a card): the finger
 * that held a chat, a link, a tab of the bar... goes on to the menu's rows, the row under it lights up, and letting go there
 * picks it. Letting go where it was held (the menu may have opened right under it), or beside the menu, leaves the menu open
 * for a tap.
 * <p>
 * Android keeps sending a touch to the view it began on, whatever opened above it, so the slide sits in front of the views
 * of the window the touch is in: BaseActivity and PopupLayout ask {@link #onWindowTouch} before their views. While a menu is
 * open over a held finger the views get no moves (a list doesn't scroll under it), and once the finger slides their touch is
 * cancelled. The menus say that they opened ({@link #onMenuOpened}); a menu that opens by a tap has no finger to follow.
 * Main thread only.
 */
public final class XgramSlideMenu {
  /** The rows of an open menu. */
  public interface Rows {
    /** False once the menu closes: nothing is marked or picked from then on. */
    boolean isOpen ();
    /** The row at this place on the screen, or null. */
    @Nullable Object rowAt (float rawX, float rawY);
    /** Lights up {@code row} instead of the one before; null: none. */
    void mark (@Nullable Object row, float rawX, float rawY);
    /** The finger lifted on {@code row}: as a tap on it. */
    void pick (@NonNull Object row);
  }

  /** The finger slides from here (dp): more than the touch slop, so a hand that isn't quite still picks nothing. */
  private static final float START = 24f;
  /**
   * A menu opens from a long press when the finger is down for about that long (ms less than the system's long press). One
   * that comes late, after a tap that had to load something, leaves a new touch alone unless it rests as long as that.
   */
  private static final long HOLD_SLACK_MS = 50L;

  private static final int PASS = 0, TAKE = 1, TAKE_AND_CANCEL = 2;

  // The touch there is now

  private static boolean isDown, strayed;
  private static float downX, downY, lastX, lastY;
  private static long downTime;

  @Nullable private static XgramSlideMenu current;
  private static boolean cancelling;

  private final Rows rows;
  private final float startX, startY;
  private boolean sliding, ended;
  @Nullable private Object marked;

  private XgramSlideMenu (Rows rows, float startX, float startY) {
    this.rows = rows;
    this.startX = startX;
    this.startY = startY;
  }

  // Menus

  /** A menu of {@code items} (ViewController.showOptions) opened: a question (one action, or Cancel beside it) is no menu. */
  public static void onMenuOpened (@Nullable PopupLayout popup, @NonNull ViewController.Options options) {
    if (popup == null || !isDown || options.items == null) {
      return;
    }
    final int cancels = XgramR5Sheets.countRows(options.items, true);
    final int actions = XgramR5Sheets.countRows(options.items, false) - cancels;
    if (actions > 1 || (actions == 1 && cancels == 0 && StringUtils.isEmpty(options.title) && StringUtils.isEmpty(options.info))) {
      onMenuOpened(popup);
    }
  }

  /** A menu opened in {@code popup}: its rows are its views with a click listener. */
  public static void onMenuOpened (@Nullable PopupLayout popup) {
    if (popup != null && isDown) {
      onMenuOpened(new ViewRows(popup));
    }
  }

  /** A menu opened: when a finger is held still now, it can slide onto the rows. */
  public static void onMenuOpened (@NonNull Rows rows) {
    if (isDown && !strayed && SystemClock.uptimeMillis() - downTime >= ViewConfiguration.getLongPressTimeout() - HOLD_SLACK_MS) {
      if (current != null) {
        current.end();
      }
      current = new XgramSlideMenu(rows, lastX, lastY);
    }
  }

  /** The menu that just opened leaves the finger alone: its moves do something else there (they drag what is held). */
  public static void release () {
    if (current != null) {
      current.end();
      current = null;
    }
  }

  // Touches

  /** The views get a cancel now, because the finger slides over a menu: not a touch of the user's. */
  public static boolean isCancelling () {
    return cancelling;
  }

  /** A touch of {@code activity}'s window, before its views get it. True: it is the menu's, they don't. */
  public static boolean onWindowTouch (@NonNull Activity activity, @NonNull MotionEvent e) {
    final int result = take(e);
    if (result == TAKE_AND_CANCEL) {
      final MotionEvent cancel = beginCancel(e);
      try {
        activity.dispatchTouchEvent(cancel);
      } finally {
        endCancel(cancel);
      }
    }
    return result != PASS;
  }

  /** Where a finger was last on the screen, when that is no longer ago than {@code ms}. */
  public static boolean lastTouch (@NonNull android.graphics.PointF out, long ms) {
    if (downTime == 0L || SystemClock.uptimeMillis() - downTime > ms) {
      return false;
    }
    out.set(lastX, lastY);
    return true;
  }

  /** {@link #onWindowTouch(Activity, MotionEvent)} for a popup, which may be a window of its own. */
  public static boolean onWindowTouch (@NonNull PopupLayout popup, @NonNull MotionEvent e) {
    final int result = take(e);
    if (result == TAKE_AND_CANCEL) {
      final MotionEvent cancel = beginCancel(e);
      try {
        popup.dispatchTouchEvent(cancel);
      } finally {
        endCancel(cancel);
      }
    }
    return result != PASS;
  }

  private static MotionEvent beginCancel (MotionEvent e) {
    cancelling = true;
    final MotionEvent cancel = MotionEvent.obtain(e);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    return cancel;
  }

  private static void endCancel (MotionEvent cancel) {
    cancelling = false;
    cancel.recycle();
  }

  /** The same event may come twice, from the activity and from a popup among its views: only when it passed. */
  private static int take (MotionEvent e) {
    if (cancelling) {
      return PASS;
    }
    final int action = e.getActionMasked();
    switch (action) {
      case MotionEvent.ACTION_DOWN:
        isDown = true;
        strayed = false;
        downX = lastX = e.getRawX();
        downY = lastY = e.getRawY();
        downTime = SystemClock.uptimeMillis();
        break;
      case MotionEvent.ACTION_MOVE:
        lastX = e.getRawX();
        lastY = e.getRawY();
        strayed = strayed || isPast(lastX - downX, lastY - downY);
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
        strayed = true;
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        isDown = false;
        break;
    }
    final XgramSlideMenu menu = current;
    if (menu == null) {
      return PASS;
    }
    switch (action) {
      case MotionEvent.ACTION_DOWN: // the last touch never ended
        menu.end();
        current = null;
        return PASS;
      case MotionEvent.ACTION_MOVE:
        return menu.onMove(e.getRawX(), e.getRawY());
      case MotionEvent.ACTION_UP: {
        if (menu.sliding && !menu.ended && isPast(e.getRawX() - lastX, e.getRawY() - lastY)) {
          menu.mark(menu.rows.rowAt(e.getRawX(), e.getRawY()), e.getRawX(), e.getRawY()); // lifted elsewhere than it last was
        }
        final Object picked = !menu.ended && menu.rows.isOpen() ? menu.marked : null; // the one that is lit
        menu.end();
        current = null;
        if (picked != null) {
          menu.rows.pick(picked);
        }
        break;
      }
      case MotionEvent.ACTION_CANCEL:
        menu.end();
        current = null;
        break;
      case MotionEvent.ACTION_POINTER_DOWN: // a second finger, or the first one of two lifted: a tap picks from here
      case MotionEvent.ACTION_POINTER_UP:
        menu.end();
        break;
    }
    return menu.sliding ? TAKE : PASS;
  }

  private static boolean isPast (float dx, float dy) {
    return Math.max(Math.abs(dx), Math.abs(dy)) > Screen.dp(START);
  }

  private int onMove (float x, float y) {
    if (!ended && !rows.isOpen()) {
      end();
    }
    if (ended) {
      return sliding ? TAKE : PASS;
    }
    final boolean starts = !sliding && isPast(x - startX, y - startY);
    if (starts) {
      sliding = true;
    }
    if (sliding) {
      mark(rows.rowAt(x, y), x, y);
    }
    return starts ? TAKE_AND_CANCEL : TAKE;
  }

  private void end () {
    ended = true;
    mark(null, 0f, 0f);
  }

  private void mark (@Nullable Object row, float x, float y) {
    if (marked != row) {
      marked = row;
      rows.mark(row, x, y);
    }
  }

  // A popup's rows

  private static final class ViewRows implements Rows {
    /** Between two rows (dp): the last one stays lit over the gap between tiles. */
    private static final float GAP = 4f;

    private final PopupLayout popup;
    private final int[] location = new int[2];
    private final Rect visible = new Rect();
    @Nullable private View marked;

    ViewRows (PopupLayout popup) {
      this.popup = popup;
    }

    @Override
    public boolean isOpen () {
      return !popup.isWindowHidden() && !popup.isDestroyed();
    }

    @Override
    @Nullable
    public Object rowAt (float rawX, float rawY) {
      final View menu = popup.getBoundView();
      final View row = menu != null ? find(menu, menu, rawX, rawY) : null;
      return row == null && marked != null && isAt(marked, rawX, rawY, Screen.dp(GAP)) ? marked : row;
    }

    /** The innermost view with a click listener there; a row scrolled out of a long menu isn't. */
    @Nullable
    private View find (View menu, View view, float rawX, float rawY) {
      if (!isAt(view, rawX, rawY, 0)) {
        return null;
      }
      if (view instanceof ViewGroup) {
        final ViewGroup group = (ViewGroup) view;
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
          final View child = group.getChildAt(i);
          final View found = child != null ? find(menu, child, rawX, rawY) : null;
          if (found != null) {
            return found;
          }
        }
      }
      return view != menu && view.isEnabled() && view.hasOnClickListeners() ? view : null;
    }

    private boolean isAt (View view, float rawX, float rawY, int margin) {
      if (!view.isShown() || !view.getLocalVisibleRect(visible)) {
        return false;
      }
      view.getLocationOnScreen(location);
      visible.inset(0, -margin);
      return visible.contains((int) rawX - location[0], (int) rawY - location[1]);
    }

    @Override
    public void mark (@Nullable Object row, float rawX, float rawY) {
      if (marked != null) {
        marked.setPressed(false);
      }
      marked = (View) row;
      if (marked == null) {
        return;
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        // The ripple starts under the finger
        final Drawable background = marked.getBackground();
        if (background != null) {
          marked.getLocationOnScreen(location);
          background.setHotspot(rawX - location[0], rawY - location[1]);
        }
      }
      marked.setPressed(true);
      com.fahadali.xgram.XgramHaptics.segmentTick(marked); // a tick per row under the finger
    }

    @Override
    public void pick (@NonNull Object row) {
      ((View) row).performClick();
    }
  }
}
