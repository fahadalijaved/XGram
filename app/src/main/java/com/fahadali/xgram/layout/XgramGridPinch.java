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

import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.Rect;
import android.os.Build;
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

import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.v.RtlGridLayoutManager;

import java.util.ArrayList;

/**
 * XGram: two fingers resize a grid of photos: apart for bigger tiles (fewer columns), together for smaller ones. The
 * shared media tabs (SharedMediaController) and the gallery picker (MediaBottomGalleryController); XDrive's grid (Compose)
 * takes the same steps.
 *
 * <p>From one number of columns to the next is a step ({@link XgramGridZoom}): the old grid stays below as a picture, the
 * list lays the new one out over it and fades in as the fingers move. Every date and every month goes from its old place to
 * its new one by itself ({@link XgramGridPlan}), and in a month the tiles of both grids have the same size and place on the
 * way, so photos turn into others where they are. Only the tiles' own transforms move (one layout per step), and they are
 * all back to none once it is over.
 *
 * <p>What is saved is the difference to the default number of columns, which depends on the window: a phone, a tablet and
 * both sides of a foldable each get a grid that much bigger or smaller.
 */
public final class XgramGridPinch extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener, ViewTreeObserver.OnPreDrawListener, XgramGridZoom.Grid, XgramGridPlan.Items {
  public interface Host {
    /** The columns shown now. */
    int getPinchColumns ();

    /** The columns of this window without a pinch. */
    int getPinchDefaultColumns ();

    /** The item is one of the grid's tiles (not a date or anything else as wide as the list). */
    boolean isPinchTile (int position);

    /**
     * Saves {@code columns} ({@link #savePinchColumns}) and shows them from the next layout
     * on, with the row of the item at {@code anchor} {@code offset} px under the list's top.
     */
    void setPinchColumns (int columns, int anchor, int offset);

    /** Only saves {@code columns}, as the difference to the default (see {@link #columns}): the list is going away. */
    void savePinchColumns (int columns);

    /** The new columns are laid out, not drawn yet. True when the host asked for one more layout (it moved the list). */
    default boolean onPinchLaidOut () {
      return false;
    }

    /** A pinch began: the list has the gesture alone from here. */
    default void onPinchStarted () { }

    /** The fingers lifted and the grid is at rest. */
    default void onPinchFinished () { }
  }

  /** The fewest columns, and how many more than the default. */
  private static final int MIN_COLUMNS = 2, MORE_COLUMNS = 3;

  /** The columns to show: the window's default and the saved difference. */
  public static int columns (int defaultColumns, int delta) {
    return defaultColumns <= MIN_COLUMNS ? defaultColumns : Math.max(MIN_COLUMNS, Math.min(defaultColumns + MORE_COLUMNS, defaultColumns + delta));
  }

  /** From one step to the next the tiles get about this much bigger or smaller. */
  private static final float STEP = 1.25f;

  /**
   * The columns a step from {@code columns} leads to, or 0 when there is none. A narrow grid goes column by column (5, 4, 3,
   * 2). A wide one (a tablet, an open foldable) skips some (10, 8, 6, 5): one column of ten is so little that a small
   * movement would run through several, and with each one every photo changes its place. The window's own number is
   * always one of them.
   */
  public static int next (int columns, boolean more, int defaultColumns) {
    final int end = columns(defaultColumns, more ? MORE_COLUMNS : -defaultColumns);
    if (more ? columns >= end : columns <= end) {
      return 0;
    }
    int next = defaultColumns;
    if (more) {
      if (columns < defaultColumns) {
        // down from the window's number, the last one that is still more than now
        for (int fewer = fewer(next); fewer > columns; fewer = fewer(fewer)) {
          next = fewer;
        }
        return next;
      }
      while (next <= columns) {
        next = Math.max(next + 1, Math.round(next * STEP));
      }
      return Math.min(end, next);
    }
    if (columns > defaultColumns) {
      for (int bigger = Math.max(next + 1, Math.round(next * STEP)); bigger < columns; bigger = Math.max(bigger + 1, Math.round(bigger * STEP))) {
        next = bigger;
      }
      return next;
    }
    while (next >= columns) {
      next = fewer(next);
    }
    return Math.max(end, next);
  }

  private static int fewer (int columns) {
    return Math.min(columns - 1, Math.round(columns / STEP));
  }

  /** Something between the tiles (a date) in the old grid. */
  private static final class Label {
    int position;
    Picture picture;
    float left, top;
  }

  /** How much of the list's height is laid out above and below it meanwhile: rows that only pass by on the way. */
  private static final float EXTRA = .2f;

  private static final int LAID_OUT = 0, COLUMNS_SET = 1, HOST_SYNC = 2;

  private final RecyclerView list;
  private final Host host;
  private final int touchSlop;
  private final XgramGridZoom zoom = new XgramGridZoom(this);
  private final XgramExpressive.Spring stepSpring, liveSpring;

  // The gesture: two fingers down (tracking), then a pinch (pinching). claimed: the rest of the gesture is this one's
  private boolean tracking, claimed, pinching;
  private float startSpan, focusX, focusY;

  // What is drawn
  private boolean active;
  private int shownColumns, phase = LAID_OUT;
  private boolean reverting; // the old columns are back, laid out from the next frame on
  @Nullable private ViewTreeObserver observer;

  // The step
  private int fromColumns, anchor, anchorOffset;
  private float left, right; // the sides of the tiles, the same in both grids
  private boolean wasPastHalf;
  @Nullable private XgramGridPlan.Shot oldShot;
  @Nullable private XgramGridPlan plan; // null until the new grid is laid out
  private final Rect clip = new Rect();
  @Nullable private Picture oldTiles;
  private int oldTilesTop; // how far above the list's top the picture begins: rows outside the screen are in it
  private final ArrayList<Label> oldLabels = new ArrayList<>();

  public XgramGridPinch (@NonNull RecyclerView list, @NonNull Host host) {
    this.list = list;
    this.host = host;
    this.touchSlop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
    this.stepSpring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 0f, (s, value) -> {
      setProgress(value);
      list.invalidate();
    }).setThreshold(.002f);
    this.stepSpring.setEndListener(this::settleStep);
    this.liveSpring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 1f, (s, value) -> {
      zoom.setLive(value);
      list.invalidate();
    }).setThreshold(.001f);
    this.liveSpring.setEndListener(list::invalidate);
    list.addItemDecoration(this); // the old grid, below the tiles
    list.addOnItemTouchListener(this);
    list.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrollStateChanged (@NonNull RecyclerView recyclerView, int newState) {
        if (newState == RecyclerView.SCROLL_STATE_DRAGGING && zoom.isStepping() && !pinching) {
          settleStep(); // one finger scrolls already: the picture below wouldn't go with it
        }
      }
    });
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
        if (zoom.isStepping() && stepSpring.getTarget() < .5f) {
          host.savePinchColumns(fromColumns); // a size that was being given up isn't kept
        }
        dropStep();
        finish();
      }
    });
  }

  /** The gesture ended where this listener couldn't see it (a list that swallows its cancel events). */
  public void cancel () {
    release();
    tracking = claimed = false;
    if (!active) {
      setExtraSpace(0f); // two fingers that didn't move
    }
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
        if (zoom.isStepping() && stepSpring.getTarget() > .5f && zoom.progress() > .8f) {
          settleStep(); // the new grid nearly covers the old one: it is the grid at once
        }
        if (zoom.isStepping() || reverting) {
          claim(); // no tap or scroll in a grid that isn't the one that shows; a second finger takes it where it is
        }
        return claimed;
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
    setExtraSpace(EXTRA);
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
    stepSpring.cancel();
    liveSpring.cancel();
    // A grid that is still on its way is taken where it is
    zoom.take(zoom.isStepping() || zoom.live() != 1f ? span(e) : startSpan);
    if (!active) {
      active = true;
      shownColumns = host.getPinchColumns();
      observer = list.getViewTreeObserver();
      observer.addOnPreDrawListener(this);
    }
  }

  private void move (MotionEvent e) {
    if (host.getPinchColumns() != shownColumns) { // the window changed under the fingers (an unfold): from its columns on
      dropStep();
      shownColumns = host.getPinchColumns();
      zoom.setLive(1f);
      zoom.take(span(e));
    }
    focusX = (e.getX(0) + e.getX(1)) / 2f;
    focusY = (e.getY(0) + e.getY(1)) / 2f;
    final float before = zoom.progress();
    zoom.move(span(e), e.getEventTime(), phase == LAID_OUT, shownColumns);
    if (zoom.isStepping() && zoom.progress() != before) {
      tick();
    }
    list.invalidate();
  }

  private void release () {
    if (!pinching) {
      return;
    }
    pinching = false;
    if (zoom.isStepping()) {
      final float target = zoom.goesOn() ? 1f : 0f;
      stepSpring.setValue(zoom.progress());
      if (zoom.progress() == target) {
        settleStep();
      } else {
        stepSpring.animateTo(target, zoom.velocity());
      }
    } else if (zoom.live() != 1f) {
      liveSpring.setValue(zoom.live());
      liveSpring.animateTo(1f);
    }
    list.invalidate();
  }

  // Steps

  @Override
  public int onStepStarted (boolean more) {
    final RecyclerView.LayoutManager manager = list.getLayoutManager();
    final int next = next(shownColumns, more, host.getPinchDefaultColumns());
    if (next == 0 || manager == null) {
      return 0;
    }
    View under = null;
    float nearest = Float.MAX_VALUE;
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      if (view.getWidth() > 0 && host.isPinchTile(list.getChildAdapterPosition(view))) {
        final float distance = (float) Math.hypot(centerX(view) - focusX, centerY(view) - focusY);
        if (distance < nearest) {
          nearest = distance;
          under = view;
        }
      }
    }
    if (under == null) {
      return 0; // only dates on screen
    }
    fromColumns = shownColumns;
    anchor = list.getChildAdapterPosition(under);
    anchorOffset = manager.getDecoratedTop(under) - list.getPaddingTop();
    takePicture();
    left = Float.MAX_VALUE;
    right = -Float.MAX_VALUE;
    oldShot = shot(fromColumns);
    wasPastHalf = false;
    reverting = false;
    phase = COLUMNS_SET;
    final float tile = (list.getWidth() - list.getPaddingLeft() - list.getPaddingRight()) / (float) next;
    host.setPinchColumns(next, anchor, Math.round(centerY(under) - tile / 2f) - list.getPaddingTop());
    shownColumns = host.getPinchColumns();
    if (shownColumns == fromColumns) { // the host keeps its grid
      phase = LAID_OUT;
      dropPicture();
      return 0;
    }
    return shownColumns;
  }

  @Override
  public void onStepFinished () {
    if (!wasPastHalf) {
      XgramHaptics.segmentTick(list); // a step that took no time
    }
    dropPicture();
    list.invalidate();
  }

  @Override
  public void onStepReverted () {
    // The old picture stays until the old columns are laid out again, right where they were
    reverting = true;
    phase = COLUMNS_SET;
    host.setPinchColumns(fromColumns, anchor, anchorOffset);
    shownColumns = host.getPinchColumns();
    list.invalidate();
  }

  /** The spring is there, or has no more time: the grid it went to is the grid. */
  private void settleStep () {
    if (!zoom.isStepping() || pinching) {
      return;
    }
    final boolean goesOn = stepSpring.getTarget() > .5f;
    stepSpring.cancel();
    zoom.finish();
    if (goesOn) {
      wasPastHalf = true; // it ticked on its way, or doesn't
      onStepFinished();
    } else {
      onStepReverted();
    }
  }

  private void setProgress (float progress) {
    zoom.setProgress(progress);
    tick();
  }

  /** A light tick where letting go would lead to the other grid. */
  private void tick () {
    final boolean pastHalf = zoom.progress() > XgramGridZoom.GOES_ON;
    if (pastHalf != wasPastHalf) {
      wasPastHalf = pastHalf;
      XgramHaptics.segmentTick(list);
    }
  }

  private void dropStep () {
    stepSpring.cancel();
    zoom.finish();
    reverting = false;
    phase = LAID_OUT;
    dropPicture();
  }

  private void dropPicture () {
    oldTiles = null;
    oldLabels.clear();
    oldShot = null;
    plan = null;
  }

  private static float centerX (View view) {
    return view.getLeft() + view.getWidth() / 2f;
  }

  private static float centerY (View view) {
    return view.getTop() + view.getHeight() / 2f;
  }

  // What the list shows, for the plan

  @Override
  public int count () {
    final RecyclerView.LayoutManager manager = list.getLayoutManager();
    return manager != null ? manager.getItemCount() : 0;
  }

  @Override
  public boolean isTile (int position) {
    return host.isPinchTile(position);
  }

  /** The dates and tiles that are laid out now. Widens {@link #left} and {@link #right} to the sides of the tiles. */
  private XgramGridPlan.Shot shot (int columns) {
    final XgramGridPlan.Shot shot = new XgramGridPlan.Shot(columns, pitch(columns), this);
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      final int position = list.getChildAdapterPosition(view);
      if (position == RecyclerView.NO_POSITION || view.getWidth() <= 0) {
        continue;
      }
      shot.add(position, view.getTop(), view.getHeight());
      if (host.isPinchTile(position)) {
        left = Math.min(left, view.getLeft());
        right = Math.max(right, view.getRight());
      }
    }
    return shot;
  }

  /** From one tile to the next: a tile and the gap. */
  private float pitch (int columns) {
    float first = Float.MAX_VALUE, last = -Float.MAX_VALUE, next = Float.MAX_VALUE;
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      if (view.getWidth() > 0 && host.isPinchTile(list.getChildAdapterPosition(view))) {
        first = Math.min(first, centerX(view));
        last = Math.max(last, centerX(view));
      }
    }
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      final float distance = centerX(view) - first;
      if (distance > view.getWidth() / 2f && host.isPinchTile(list.getChildAdapterPosition(view))) {
        next = Math.min(next, distance);
      }
    }
    if (next == Float.MAX_VALUE) { // one column of photos: about
      return (list.getWidth() - list.getPaddingLeft() - list.getPaddingRight()) / (float) columns;
    }
    return (last - first) / Math.round((last - first) / next); // over all of them, as a tile may be a pixel wider
  }

  /** The grid as it is, drawn once: its tiles, and what is between them by itself. */
  private void takePicture () {
    dropPicture();
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || list.getWidth() <= 0 || list.getHeight() <= 0) {
      return; // no pictures on a hardware canvas: the new grid comes in without the old one below
    }
    int above = 0, below = list.getHeight();
    for (int i = list.getChildCount() - 1; i >= 0; i--) {
      above = Math.max(above, -list.getChildAt(i).getTop());
      below = Math.max(below, list.getChildAt(i).getBottom());
    }
    final Picture tiles = new Picture();
    final Canvas c = tiles.beginRecording(list.getWidth(), above + below);
    c.translate(0, above);
    oldTilesTop = above;
    final RecyclerView.State state = new RecyclerView.State();
    final int decorations = list.getItemDecorationCount();
    for (int i = 0; i < decorations; i++) {
      final RecyclerView.ItemDecoration decoration = list.getItemDecorationAt(i);
      if (decoration != this) {
        decoration.onDraw(c, list, state); // what is behind the tiles (classic design)
      }
    }
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      final int position = list.getChildAdapterPosition(view);
      if (position == RecyclerView.NO_POSITION || view.getWidth() <= 0 || view.getHeight() <= 0) {
        continue;
      }
      if (host.isPinchTile(position)) {
        final int save = c.save();
        c.translate(view.getLeft(), view.getTop());
        view.draw(c);
        c.restoreToCount(save);
      } else {
        final Label label = new Label();
        label.position = position;
        label.picture = new Picture();
        view.draw(label.picture.beginRecording(view.getWidth(), view.getHeight()));
        label.picture.endRecording();
        label.left = view.getLeft();
        label.top = view.getTop();
        oldLabels.add(label);
      }
    }
    for (int i = 0; i < decorations; i++) {
      final RecyclerView.ItemDecoration decoration = list.getItemDecorationAt(i);
      if (!(decoration instanceof com.fahadali.xgram.appearance.XgramScrollIndicator)) {
        decoration.onDrawOver(c, list, state); // the corners of a group
      }
    }
    tiles.endRecording();
    oldTiles = tiles;
  }

  /** The new grid is laid out: how every date and month gets there from the old one. */
  private void measureStep () {
    plan = oldShot != null ? XgramGridPlan.of(oldShot, shot(shownColumns), list.getHeight(), focusY) : null;
  }

  private void setExtraSpace (float part) {
    final RecyclerView.LayoutManager manager = list.getLayoutManager();
    if (manager instanceof RtlGridLayoutManager && ((RtlGridLayoutManager) manager).xgramSetExtraSpace(part)) {
      list.requestLayout();
    }
  }

  // Drawing

  @Override
  public boolean onPreDraw () {
    if (!active) {
      return true;
    }
    if (zoom.isStepping() && host.getPinchColumns() != shownColumns) {
      dropStep(); // the window changed on the way (an unfold): the grid is the one it has now
      shownColumns = host.getPinchColumns();
    }
    if (phase == COLUMNS_SET) {
      phase = HOST_SYNC;
      if (host.onPinchLaidOut() && list.isLayoutRequested()) {
        return false; // once: the old frame stays until that layout
      }
    }
    if (phase == HOST_SYNC) {
      phase = LAID_OUT;
      if (reverting) {
        reverting = false;
        dropPicture();
      } else if (zoom.isStepping()) {
        measureStep();
      }
    }
    if (!pinching && !zoom.isStepping() && !liveSpring.isRunning()) {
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
    final float cx = centerX(view), cy = centerY(view);
    if (zoom.isStepping()) {
      final XgramGridPlan.Block block = plan != null ? plan.blockOf(position) : null;
      if (block == null) {
        reset(view); // nothing in common with the old grid, or it came in just now
        return;
      }
      final float progress = zoom.progress(), top = block.top(progress);
      if (!tile) {
        transform(view, 1f, 0f, top - block.newTop(), 1f); // a date is there once
        return;
      }
      final float scale = plan.newScale(progress), scaleY = plan.newScaleY(progress), width = view.getWidth() * scale, height = view.getHeight() * scaleY;
      final float x = side(view.getLeft(), scale), y = plan.newGridTop(block, progress) + (view.getTop() - block.newTop()) * scaleY;
      transform(view, scale, x + width / 2f - cx, y + height / 2f - cy, oldTiles == null || plan.isBeyondOld(block, position) ? 1f : XgramGridZoom.newAlpha(progress));
      view.setScaleY(scaleY);
      clip(view, x, y, width, height, scale, scaleY, top, top + block.height(progress));
    } else {
      final float live = zoom.live(); // a date keeps its size and its side, and moves with the rows around it
      reset(view);
      if (live == 1f) {
        return;
      }
      transform(view, tile ? live : 1f, tile ? (focusX - cx) * (1f - live) : 0f, (focusY - cy) * (1f - live), 1f);
    }
  }

  /** Where a tile's left side goes: the first column stays at its side of the grid, the others come in and go at the far one. */
  private float side (float viewLeft, float scale) {
    return Lang.rtl() ? right - (right - viewLeft) * scale : left + (viewLeft - left) * scale;
  }

  /** The part of a tile inside its month: the last rows fold up under the next date, the last column at the grid's side. */
  private void clip (View view, float x, float y, float width, float height, float scale, float scaleY, float top, float bottom) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR2) {
      return;
    }
    if (x >= left - 1f && x + width <= right + 1f && y >= top - 1f && y + height <= bottom + 1f) {
      view.setClipBounds(null);
      return;
    }
    clip.set(Math.max(0, Math.round((left - x) / scale)), Math.max(0, Math.round((top - y) / scaleY)), Math.min(view.getWidth(), Math.round((right - x) / scale)), Math.min(view.getHeight(), Math.round((bottom - y) / scaleY)));
    if (clip.left >= clip.right || clip.top >= clip.bottom) {
      clip.setEmpty();
    }
    view.setClipBounds(clip);
  }

  @Override
  public void onDraw (@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
    if (oldTiles == null || plan == null || !zoom.isStepping()) {
      return;
    }
    final float progress = zoom.progress(), scale = plan.oldScale(progress), scaleY = plan.oldScaleY(progress);
    final int alpha = Math.round(255f * XgramGridZoom.oldAlpha(progress));
    final int saveAll = c.save();
    if (list.getClipToPadding()) {
      c.clipRect(list.getPaddingLeft(), list.getPaddingTop(), list.getWidth() - list.getPaddingRight(), list.getHeight() - list.getPaddingBottom()); // as the tiles
    }
    for (Label label : oldLabels) {
      final XgramGridPlan.Block block = plan.blockOf(label.position);
      if (block != null && !block.isInNew()) { // it leaves the screen; the others are the list's own
        final int save = c.save();
        c.translate(label.left, block.top(progress) + label.top - block.oldTop());
        c.drawPicture(label.picture);
        c.restoreToCount(save);
      }
    }
    if (alpha > 0) {
      final int saveTiles = alpha < 255 ? c.saveLayerAlpha(0, 0, list.getWidth(), list.getHeight(), alpha, Canvas.ALL_SAVE_FLAG) : c.save();
      for (XgramGridPlan.Block block : plan.blocks()) {
        if (!block.isTiles() || !block.isInOld()) {
          continue;
        }
        final float top = plan.oldTop(block, progress), bottom = plan.oldBottom(block, progress);
        if (bottom <= Math.max(0f, top) || top >= list.getHeight()) {
          continue;
        }
        final int save = c.save();
        c.clipRect(left, top, right, bottom);
        c.translate(side(0f, scale), plan.oldGridTop(block, progress) - block.oldTop() * scaleY);
        c.scale(scale, scaleY);
        c.translate(0, -oldTilesTop);
        c.drawPicture(oldTiles);
        c.restoreToCount(save);
      }
      c.restoreToCount(saveTiles);
    }
    c.restoreToCount(saveAll);
  }

  private static void transform (View view, float scale, float x, float y, float alpha) {
    view.setScaleX(scale);
    view.setScaleY(scale);
    view.setTranslationX(x);
    view.setTranslationY(y);
    view.setAlpha(alpha);
  }

  private static void reset (View view) {
    transform(view, 1f, 0f, 0f, 1f);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
      view.setClipBounds(null);
    }
  }

  private void finish () {
    if (!active) {
      return;
    }
    active = false;
    liveSpring.setValue(1f);
    zoom.setLive(1f);
    phase = LAID_OUT;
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
    setExtraSpace(0f);
    host.onPinchFinished();
  }
}
