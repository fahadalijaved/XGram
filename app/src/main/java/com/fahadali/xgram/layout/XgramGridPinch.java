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

import java.util.ArrayList;

/**
 * XGram: two fingers resize a grid of photos: apart for bigger tiles (fewer columns), together for smaller ones. The
 * shared media tabs (SharedMediaController) and the gallery picker (MediaBottomGalleryController); XDrive's grid (Compose)
 * takes the same steps.
 *
 * <p>From one number of columns to the next is a step ({@link XgramGridZoom}): the old grid stays below as a picture, the
 * list lays the new one out over it and fades in as the fingers move. The tiles of both have the same size and place on the
 * way, so photos turn into others where they are. Only the tiles' own transforms move (one layout per step), and they are
 * all back to none once it is over.
 *
 * <p>What is saved is the difference to the default number of columns, which depends on the window: a phone, a tablet and
 * both sides of a foldable each get a grid that much bigger or smaller.
 */
public final class XgramGridPinch extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener, ViewTreeObserver.OnPreDrawListener, XgramGridZoom.Grid {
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

  /** Something between the tiles (a date), in the picture of the old grid: it keeps its size and its side. */
  private static final class Label {
    Picture picture;
    float left, centerY, height;
    boolean above; // the first tile: it only moves when the whole grid does
  }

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

  // The step: where the old grid's tiles are and the new one's. (x, y): the point of each that is on the other's
  private int fromColumns, anchor, anchorOffset, firstTile;
  private float oldX, oldY, oldSize, newX, newY, newSize;
  private float oldLeft, oldRight, oldUp, oldDown; // the edges of the old grid's tiles
  private int oldTop;
  private boolean hasOldTop, fromTop, wasPastHalf;
  @Nullable private Picture oldTiles;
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
    oldLeft = oldUp = Float.MAX_VALUE;
    oldRight = oldDown = -Float.MAX_VALUE;
    final int count = list.getChildCount();
    for (int i = 0; i < count; i++) {
      final View view = list.getChildAt(i);
      if (view.getWidth() > 0 && host.isPinchTile(list.getChildAdapterPosition(view))) {
        oldLeft = Math.min(oldLeft, view.getLeft());
        oldUp = Math.min(oldUp, view.getTop());
        oldRight = Math.max(oldRight, view.getRight());
        oldDown = Math.max(oldDown, view.getBottom());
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
    oldX = centerX(under);
    oldY = centerY(under);
    oldSize = pitch(under);
    firstTile = 0;
    final int itemCount = manager.getItemCount();
    while (firstTile < itemCount && !host.isPinchTile(firstTile)) {
      firstTile++;
    }
    final View first = manager.findViewByPosition(firstTile);
    hasOldTop = first != null;
    oldTop = first != null ? first.getTop() : 0;
    wasPastHalf = false;
    takePicture();
    reverting = false;
    phase = COLUMNS_SET;
    final float tile = (list.getWidth() - list.getPaddingLeft() - list.getPaddingRight()) / (float) next;
    host.setPinchColumns(next, anchor, Math.round(oldY - tile / 2f) - list.getPaddingTop());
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
    final boolean pastHalf = zoom.progress() > .5f;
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
  }

  private static float centerX (View view) {
    return view.getLeft() + view.getWidth() / 2f;
  }

  private static float centerY (View view) {
    return view.getTop() + view.getHeight() / 2f;
  }

  /** From one tile's middle to the next one's: a tile and the gap. */
  private float pitch (View tile) {
    float pitch = Float.MAX_VALUE;
    for (int i = list.getChildCount() - 1; i >= 0; i--) {
      final View view = list.getChildAt(i);
      final float distance = Math.abs(centerX(view) - centerX(tile));
      if (distance > tile.getWidth() / 2f && host.isPinchTile(list.getChildAdapterPosition(view))) {
        pitch = Math.min(pitch, distance);
      }
    }
    return pitch != Float.MAX_VALUE ? pitch : tile.getWidth();
  }

  /** The grid as it is, drawn once: its tiles, and what is between them by itself. */
  private void takePicture () {
    dropPicture();
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || list.getWidth() <= 0 || list.getHeight() <= 0) {
      return; // no pictures on a hardware canvas: the new grid comes in without the old one below
    }
    final Picture tiles = new Picture();
    final Canvas c = tiles.beginRecording(list.getWidth(), list.getHeight());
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
        label.picture = new Picture();
        view.draw(label.picture.beginRecording(view.getWidth(), view.getHeight()));
        label.picture.endRecording();
        label.left = view.getLeft();
        label.centerY = centerY(view);
        label.height = view.getHeight();
        label.above = position < firstTile;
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

  /** The new grid is laid out: which of its tiles is on the old one under the fingers. */
  private void measureStep () {
    final RecyclerView.LayoutManager manager = list.getLayoutManager();
    final View first = hasOldTop && manager != null ? manager.findViewByPosition(firstTile) : null;
    final View same = manager != null ? manager.findViewByPosition(anchor) : null;
    fromTop = first != null && Math.abs(first.getTop() - oldTop) <= 2;
    View column = null, nearest = null;
    float columnDistance = Float.MAX_VALUE, nearestDistance = Float.MAX_VALUE;
    for (int i = list.getChildCount() - 1; i >= 0; i--) {
      final View view = list.getChildAt(i);
      if (view.getWidth() > 0 && host.isPinchTile(list.getChildAdapterPosition(view))) {
        final float x = Math.abs(centerX(view) - oldX), distance = (float) Math.hypot(x, centerY(view) - oldY);
        if (x < columnDistance) {
          columnDistance = x;
          column = view;
        }
        if (distance < nearestDistance) {
          nearestDistance = distance;
          nearest = view;
        }
      }
    }
    if (column == null) { // no tiles any more
      newX = oldX;
      newY = oldY;
      newSize = oldSize;
      return;
    }
    newSize = pitch(column);
    zoom.setSizes(oldSize, newSize);
    // The photo under the fingers stays there when its place in the new grid is near. From one side to the other the whole
    // grid would slide along with it: the rows keep their place instead, and the photo turns into the one that is there
    newX = same != null && Math.abs(centerX(same) - oldX) <= newSize * 1.05f ? centerX(same) : centerX(column);
    if (fromTop) {
      oldY = oldTop; // both grids begin at the same place (under a profile's header): they grow from there
      newY = first.getTop();
    } else {
      newY = same != null && Math.abs(centerY(same) - oldY) <= newSize * 1.5f ? centerY(same) : centerY(nearest);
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
      if (fromTop && !tile && position < firstTile) {
        reset(view); // what is above the grid stays where it is
        return;
      }
      final float progress = zoom.progress(), scale = XgramGridZoom.size(oldSize, newSize, progress) / newSize;
      final float x = XgramGridZoom.mix(oldX, newX, progress), y = XgramGridZoom.mix(oldY, newY, progress);
      // Where the tile is on the old grid: the same all the way, as both have the same size
      final float overX = oldX + (cx - newX) / newSize * oldSize, overY = oldY + (cy - newY) / newSize * oldSize;
      final boolean edge = tile && (overX < oldLeft || overX > oldRight || overY < oldUp || overY > oldDown);
      final float alpha = oldTiles == null ? 1f : edge ? XgramGridZoom.edgeAlpha(progress) : XgramGridZoom.newAlpha(progress);
      transform(view, tile ? scale : 1f, tile ? x + (cx - newX) * scale - cx : 0f, y + (cy - newY) * scale - cy, alpha);
    } else {
      final float live = zoom.live(); // a date keeps its size and its side, and moves with the rows around it
      transform(view, tile ? live : 1f, tile ? (focusX - cx) * (1f - live) : 0f, (focusY - cy) * (1f - live), 1f);
    }
  }

  @Override
  public void onDraw (@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
    if (oldTiles == null || !zoom.isStepping() && !reverting) {
      return;
    }
    final float progress = zoom.progress();
    final int alpha = Math.round(255f * XgramGridZoom.oldAlpha(progress));
    if (alpha <= 0) {
      return;
    }
    final float scale = XgramGridZoom.size(oldSize, newSize, progress) / oldSize;
    final float x = XgramGridZoom.mix(oldX, newX, progress), y = XgramGridZoom.mix(oldY, newY, progress);
    final int save = alpha < 255 ? c.saveLayerAlpha(0, 0, list.getWidth(), list.getHeight(), alpha, Canvas.ALL_SAVE_FLAG) : c.save();
    if (list.getClipToPadding()) {
      c.clipRect(list.getPaddingLeft(), list.getPaddingTop(), list.getWidth() - list.getPaddingRight(), list.getHeight() - list.getPaddingBottom()); // as the tiles
    }
    for (Label label : oldLabels) {
      if (label.above && fromTop) {
        continue;
      }
      final int saveLabel = c.save();
      c.translate(label.left, y + (label.centerY - oldY) * scale - label.height / 2f);
      c.drawPicture(label.picture);
      c.restoreToCount(saveLabel);
    }
    c.translate(x - oldX * scale, y - oldY * scale);
    c.scale(scale, scale);
    c.drawPicture(oldTiles);
    c.restoreToCount(save);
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
    host.onPinchFinished();
  }
}
