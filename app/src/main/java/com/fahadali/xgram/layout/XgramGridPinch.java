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

import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.appearance.XgramExpressive;

/**
 * XGram: two fingers resize a grid of photos, as in official Telegram and Google Photos: apart for bigger tiles (fewer
 * columns), together for smaller ones. The shared media tabs (SharedMediaController) and the gallery picker
 * (MediaBottomGalleryController); XDrive's grid (Compose) uses {@link #columns} and {@link #next} for the same steps.
 *
 * <p>The tiles follow the fingers a part of the way. Where the next column count fits better, the grid takes it, with a
 * light tick: the tile under the fingers stays there, every tile that stays near goes from where it was drawn to its new
 * place and size, the ones that change rows fade in at theirs. Letting go springs the rest back. Only the tiles' own
 * transforms move (no layout per frame), and they are all back to none once it is over.
 *
 * <p>What is saved is the difference to the default number of columns, which depends on the window: a phone, a tablet and
 * both sides of a foldable each get a grid that much bigger or smaller.
 */
public final class XgramGridPinch implements RecyclerView.OnItemTouchListener, ViewTreeObserver.OnPreDrawListener {
  public interface Host {
    /** The columns shown now. */
    int getPinchColumns ();

    /** The columns of this window without a pinch. */
    int getPinchDefaultColumns ();

    /** The item is one of the grid's tiles (not a date or anything else as wide as the list). */
    boolean isPinchTile (int position);

    /**
     * Saves {@code columns} (as the difference to the default, see {@link #columns}) and shows them from the next layout
     * on, with the row of the item at {@code anchor} {@code offset} px under the list's top.
     */
    void setPinchColumns (int columns, int anchor, int offset);

    /** The new columns are laid out, not drawn yet. True when the host asked for one more layout (it moved the list). */
    default boolean onPinchLaidOut () {
      return false;
    }

    /** A pinch began: the list has the gesture alone from here. */
    default void onPinchStarted () { }

    /** The fingers lifted. */
    default void onPinchFinished () { }
  }

  /** The fewest columns, and how many more than the default. */
  private static final int MIN_COLUMNS = 2, MORE_COLUMNS = 3;
  /** How far the fingers go past the point where both counts fit as well, so a hand that isn't still doesn't flip them. */
  private static final float HYSTERESIS = 1.05f;
  /** The part of the zoom the tiles follow, and at the last count. */
  private static final float FOLLOW = .6f, FOLLOW_END = .25f;
  /** A tile that would fly further than this many tiles sideways changed its row: it fades in instead. */
  private static final float MAX_FLIGHT = 1.6f;

  /** The columns to show: the window's default and the saved difference. */
  public static int columns (int defaultColumns, int delta) {
    return defaultColumns <= MIN_COLUMNS ? defaultColumns : Math.max(MIN_COLUMNS, Math.min(defaultColumns + MORE_COLUMNS, defaultColumns + delta));
  }

  /** The columns after a zoom of {@code scale} (over 1: bigger) of a grid that shows {@code columns}. */
  public static int next (int columns, float scale, int defaultColumns) {
    final int min = columns(defaultColumns, -defaultColumns), max = columns(defaultColumns, defaultColumns);
    while (columns > min && scale > Math.sqrt(columns / (columns - 1f)) * HYSTERESIS) {
      scale *= (columns - 1f) / columns;
      columns--;
    }
    while (columns < max && scale < Math.sqrt(columns / (columns + 1f)) / HYSTERESIS) {
      scale *= (columns + 1f) / columns;
      columns++;
    }
    return columns;
  }

  /** Where an item was drawn when the columns changed. */
  private static final class Place {
    float cx, cy, width, alpha;
  }

  private static final int LAID_OUT = 0, COLUMNS_SET = 1, HOST_SYNC = 2;

  private final RecyclerView list;
  private final Host host;
  private final int touchSlop;

  // The gesture: two fingers down (tracking), then a pinch (pinching). claimed: the rest of the gesture is this one's
  private boolean tracking, claimed, pinching;
  private float startSpan, startLive;
  private int startColumns, lastColumns;

  // What is drawn: the grid zoomed by live around the focus (list coordinates), on its way from the old places
  private boolean active;
  private float focusX, focusY, live = 1f;
  private int phase = LAID_OUT;
  private float oldTile;
  private final SparseArray<Place> places = new SparseArray<>();
  private final XgramExpressive.Spring flight, settle;
  @Nullable private ViewTreeObserver observer;

  public XgramGridPinch (@NonNull RecyclerView list, @NonNull Host host) {
    this.list = list;
    this.host = host;
    this.touchSlop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
    this.flight = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 1f, (s, value) -> list.invalidate()).setThreshold(.002f);
    this.flight.setEndListener(list::invalidate);
    this.settle = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 1f, (s, value) -> {
      live = value;
      list.invalidate();
    }).setThreshold(.001f);
    this.settle.setEndListener(list::invalidate);
    list.addOnItemTouchListener(this);
    list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
      @Override
      public void onChildViewAttachedToWindow (@NonNull View view) { }

      @Override
      public void onChildViewDetachedFromWindow (@NonNull View view) {
        if (active) {
          reset(view); // it may come back as another item, or somewhere else
        }
      }
    });
    list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override
      public void onViewAttachedToWindow (@NonNull View v) { }

      @Override
      public void onViewDetachedFromWindow (@NonNull View v) {
        cancel();
        finish();
      }
    });
  }

  /** The gesture ended where this listener couldn't see it (a list that swallows its cancel events). */
  public void cancel () {
    release();
    tracking = claimed = false;
  }

  // Touches

  @Override
  public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    return onTouch(e);
  }

  @Override
  public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    onTouch(e);
  }

  @Override
  public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }

  /** True while the gesture is a pinch's: the tiles get a cancel, the list doesn't scroll. */
  private boolean onTouch (MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        cancel(); // the last gesture, if its end never came here
        return false;
      }
      case MotionEvent.ACTION_POINTER_DOWN: {
        if (e.getPointerCount() == 2 && (claimed || host.getPinchDefaultColumns() > MIN_COLUMNS && isOnTiles((e.getY(0) + e.getY(1)) / 2f))) {
          tracking = true;
          startSpan = span(e);
          if (!claimed && list.getScrollState() != RecyclerView.SCROLL_STATE_DRAGGING) {
            claim(); // at once: the first finger's long press would open or select its tile before the fingers move
          }
        }
        return claimed;
      }
      case MotionEvent.ACTION_MOVE: {
        if (tracking && e.getPointerCount() >= 2) {
          if (!pinching && Math.abs(span(e) - startSpan) > touchSlop) {
            if (!claimed) {
              claim(); // the list was scrolling
            }
            begin(e);
          }
          if (pinching) {
            move(e);
          }
        }
        return claimed;
      }
      case MotionEvent.ACTION_POINTER_UP: {
        if (e.getActionIndex() < 2) { // one of the two that pinch
          release();
          tracking = false;
        }
        return claimed; // the finger that stays doesn't scroll or open anything
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        final boolean own = claimed;
        cancel();
        return own;
      }
    }
    return claimed;
  }

  private void claim () {
    claimed = true;
    final ViewParent parent = list.getParent();
    if (parent != null) {
      parent.requestDisallowInterceptTouchEvent(true); // no other page, no drag of the sheet
    }
    host.onPinchStarted();
  }

  /** The fingers are over the tiles or a date between them, not over a profile's header (its list gets those touches too). */
  private boolean isOnTiles (float y) {
    int top = Integer.MAX_VALUE, bottom = Integer.MIN_VALUE;
    for (int i = list.getChildCount() - 1; i >= 0; i--) {
      final View view = list.getChildAt(i);
      if (host.isPinchTile(list.getChildAdapterPosition(view))) {
        top = Math.min(top, view.getTop());
        bottom = Math.max(bottom, view.getBottom());
      }
    }
    return y >= top && y <= bottom; // never without tiles
  }

  private static float span (MotionEvent e) {
    return Math.max(1f, (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)));
  }

  private void begin (MotionEvent e) {
    pinching = true;
    settle.cancel();
    startSpan = span(e);
    startLive = (float) Math.pow(live, 1f / FOLLOW); // a grid still settling is taken where it is
    startColumns = lastColumns = host.getPinchColumns();
    if (!active) {
      active = true;
      observer = list.getViewTreeObserver();
      observer.addOnPreDrawListener(this);
    }
  }

  private void move (MotionEvent e) {
    if (host.getPinchColumns() != lastColumns) {
      begin(e); // the window changed under the fingers (an unfold): from its columns on
    }
    focusX = (e.getX(0) + e.getX(1)) / 2f;
    focusY = (e.getY(0) + e.getY(1)) / 2f;
    final int columns = host.getPinchColumns(), defaultColumns = host.getPinchDefaultColumns();
    float scale = startLive * span(e) / startSpan * columns / startColumns;
    final int next = phase == LAID_OUT ? next(columns, scale, defaultColumns) : columns;
    if (next != columns) {
      change(next);
      lastColumns = host.getPinchColumns();
      scale *= lastColumns / (float) columns;
    }
    final boolean end = scale > 1f ? next <= columns(defaultColumns, -defaultColumns) : next >= columns(defaultColumns, defaultColumns);
    live = (float) Math.pow(scale, end ? FOLLOW_END : FOLLOW);
    list.invalidate();
  }

  private void release () {
    if (!pinching) {
      return;
    }
    pinching = false;
    settle.setValue(live);
    settle.animateTo(1f);
    list.invalidate();
    host.onPinchFinished();
  }

  // Columns

  private void change (int next) {
    places.clear();
    int anchor = RecyclerView.NO_POSITION;
    float anchorY = 0f, nearest = Float.MAX_VALUE;
    oldTile = 0f;
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      final int position = list.getChildAdapterPosition(view);
      if (position == RecyclerView.NO_POSITION) {
        continue;
      }
      final Place place = new Place();
      place.cx = view.getLeft() + view.getWidth() / 2f + view.getTranslationX();
      place.cy = view.getTop() + view.getHeight() / 2f + view.getTranslationY();
      place.width = view.getWidth() * view.getScaleX();
      place.alpha = view.getAlpha();
      places.put(position, place);
      if (host.isPinchTile(position)) {
        final float distance = (float) Math.hypot(place.cx - focusX, place.cy - focusY);
        if (distance < nearest) {
          nearest = distance;
          anchor = position;
          anchorY = place.cy;
          oldTile = place.width;
        }
      }
    }
    if (anchor == RecyclerView.NO_POSITION) {
      return; // only dates on screen
    }
    final float tile = (list.getWidth() - list.getPaddingLeft() - list.getPaddingRight()) / (float) next;
    phase = COLUMNS_SET;
    host.setPinchColumns(next, anchor, Math.round(anchorY - tile / 2f) - list.getPaddingTop());
    XgramHaptics.segmentTick(list);
  }

  @Override
  public boolean onPreDraw () {
    if (!active) {
      return true;
    }
    if (phase == COLUMNS_SET) {
      phase = HOST_SYNC;
      if (host.onPinchLaidOut() && list.isLayoutRequested()) {
        return false; // once: the old frame stays until that layout
      }
    }
    if (phase == HOST_SYNC) {
      phase = LAID_OUT;
      flight.setValue(0f);
      flight.animateTo(1f);
    }
    if (!pinching && !flight.isRunning() && !settle.isRunning()) {
      finish();
      return true;
    }
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      place(list.getChildAt(i));
    }
    return true;
  }

  private void place (View view) {
    final int position = list.getChildAdapterPosition(view);
    if (position == RecyclerView.NO_POSITION || view.getWidth() <= 0) {
      return; // on its way out: it stays as it is
    }
    final boolean tile = host.isPinchTile(position);
    final float cx = view.getLeft() + view.getWidth() / 2f, cy = view.getTop() + view.getHeight() / 2f;
    // In the zoomed grid. A date keeps its size and its side, and moves with the rows around it
    float x = tile ? focusX + (cx - focusX) * live : cx, y = focusY + (cy - focusY) * live;
    float scale = tile ? live : 1f, alpha = 1f;
    final float t = flight.getValue(); // may go a little past 1
    if (t != 1f) {
      final Place from = places.get(position);
      final float shown = Math.max(0f, Math.min(1f, t));
      if (from != null && (!tile || Math.abs(from.cx - x) <= view.getWidth() * MAX_FLIGHT)) {
        x = tile ? from.cx + (x - from.cx) * t : x;
        y = from.cy + (y - from.cy) * t;
        scale = tile ? from.width / view.getWidth() + (scale - from.width / view.getWidth()) * t : 1f;
        alpha = from.alpha + (1f - from.alpha) * shown;
      } else {
        // It wasn't there: in from its place in a grid of the old size
        final float old = tile && oldTile > 0f ? oldTile / (view.getWidth() * live) : 1f;
        final float zoom = old + (1f - old) * t;
        if (tile) {
          x = focusX + (x - focusX) * zoom;
          scale *= zoom;
        }
        y = focusY + (y - focusY) * zoom;
        alpha = shown;
      }
    }
    view.setScaleX(scale);
    view.setScaleY(scale);
    view.setTranslationX(x - cx);
    view.setTranslationY(y - cy);
    view.setAlpha(alpha);
  }

  private static void reset (View view) {
    view.setScaleX(1f);
    view.setScaleY(1f);
    view.setTranslationX(0f);
    view.setTranslationY(0f);
    view.setAlpha(1f);
  }

  private void finish () {
    if (!active) {
      return;
    }
    active = false;
    flight.setValue(1f);
    settle.setValue(1f);
    live = 1f;
    phase = LAID_OUT;
    places.clear();
    if (observer != null && observer.isAlive()) {
      observer.removeOnPreDrawListener(this);
    } else {
      list.getViewTreeObserver().removeOnPreDrawListener(this);
    }
    observer = null;
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      reset(list.getChildAt(i));
    }
  }
}
