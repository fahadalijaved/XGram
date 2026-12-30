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
 */
package org.thunderdog.challegram.widget;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Screen;

import java.util.ArrayList;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.lambda.Destroyable;
import me.vkryl.core.lambda.Future;

public class CollapseListView extends FrameLayoutFix implements Destroyable, org.thunderdog.challegram.theme.ThemeInvalidateListener {
  public interface Item extends Future<View> {
    int getVisualHeight ();

    default boolean allowCollapse () {
      return true;
    }

    default void onCompletelyHidden () { }
  }

  public static final class ViewItem implements Item {
    private final View view;
    private final int height;

    public ViewItem (View view, int height) {
      this.view = view;
      this.height = height;
    }

    @Override
    public int getVisualHeight () {
      return height;
    }

    @Override
    public View getValue () {
      return view;
    }
  }

  private static class Entry {
    final Item item;
    final View view;
    final ShadowView shadowView;
    final BoolAnimator isVisible;

    int height;
    float xgramClipTop; // XGram: where the card above it ends, 0 for the first one
    @Nullable com.fahadali.xgram.appearance.XgramM3Chat.CardDrawable xgramCard; // XGram: Material 3 Expressive card

    public Entry (Item item, View view, ShadowView shadowView, FactorAnimator.Target target) {
      this.item = item;
      this.view = view;
      this.shadowView = shadowView;
      this.isVisible = new BoolAnimator(0, target, AnimatorUtils.DECELERATE_INTERPOLATOR, 180l);
      // XGram: Material 3 Expressive bars slide in and out on the spatial default spring, clamped (the factor feeds
      // the bar stack's height and the messages inset, so it never goes past 1). Nothing with Expressive design off.
      com.fahadali.xgram.appearance.XgramAppMotion.use(this.isVisible, com.fahadali.xgram.appearance.XgramExpressive.SPATIAL_DEFAULT, true);
      this.height = item.getVisualHeight();
    }
  }

  private final ArrayList<Entry> entries = new ArrayList<>();
  private final FactorAnimator globalVisibility = new FactorAnimator(0, (id, factor, fraction, callee) -> updatePositions(), AnimatorUtils.DECELERATE_INTERPOLATOR, 180l, 1f);

  public CollapseListView (@NonNull Context context) {
    super(context);
    // XGram: the bars collapse with the header (search, selection) on the same clamped spatial default spring
    com.fahadali.xgram.appearance.XgramAppMotion.use(globalVisibility, com.fahadali.xgram.appearance.XgramExpressive.SPATIAL_DEFAULT, true);
  }

  @Override
  public boolean onTouchEvent (MotionEvent event) {
    return super.onTouchEvent(event) || event.getAction() != MotionEvent.ACTION_DOWN || event.getY() < getTotalVisualHeight();
  }

  // XGram: Material 3 Expressive. The bars become a segmented card group (surfaceContainerHigh, outer corners 20dp,
  // inner 4dp, 2dp gaps, 8dp side margins) with no shadows; items passed here keep their own full-width look.
  private @Nullable Item[] xgramPlainItems;

  public void xgramSetPlainItems (@Nullable Item... items) {
    this.xgramPlainItems = items;
  }

  // XGram: the card group sits on an opaque backing in the app bar color (full width, 8dp above the first card and
  // 8dp below the last one), so the messages never show between, beside or above the cards.
  private @Nullable com.fahadali.xgram.appearance.XgramM3Chat.ColorSource xgramBackingColor;
  private final android.graphics.Paint xgramBackingPaint = new android.graphics.Paint();
  private int xgramBackingBottom;

  public void xgramSetBackingColor (@Nullable com.fahadali.xgram.appearance.XgramM3Chat.ColorSource source) {
    this.xgramBackingColor = source;
    setWillNotDraw(false);
    if (xgramGlass == null && source != null && com.fahadali.xgram.appearance.XgramFrost.isAvailable()) {
      xgramGlass = new XgramGlass(getContext());
      xgramGlass.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      addView(xgramGlass, 0); // below every card
      xgramSyncGlass();
    }
    invalidate();
  }

  /** Where the bars end: the visible height of the cards and the padding around them, which have an opaque backing unless they are glass. */
  public int xgramBackingBottom () {
    return xgramBackingBottom;
  }

  /** XGram: the messages show under and around the cards, up to the app bar: they are glass now, without the backing. */
  public boolean xgramShowsGlass () {
    return xgramWasGlass;
  }

  @Override
  public void onThemeInvalidate (boolean isTempUpdate) {
    invalidate();
    if (xgramGlass != null) {
      xgramGlass.invalidate(); // its colours are in its own drawing
    }
  }

  // XGram: Frosted bars: the cards are glass over the messages, which go on under them up to the app bar, so there is no
  // backing then. All of them are one piece of glass (one blur a frame), drawn by a view below the cards.
  private @Nullable XgramGlass xgramGlass;
  private boolean xgramWasGlass;

  private final class XgramGlass extends View {
    private final com.fahadali.xgram.appearance.XgramFrost.Panel frost = new com.fahadali.xgram.appearance.XgramFrost.Panel(this).insidePopup();
    private final android.graphics.Path shape = new android.graphics.Path();
    private final android.graphics.RectF bounds = new android.graphics.RectF();

    XgramGlass (Context context) {
      super(context);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      setVisibility(INVISIBLE); // laid out, and nothing behind it is recorded while there are no cards
      frost.onRedraw(CollapseListView.this::invalidate); // solid from now on (the phone saves battery): dispatchDraw brings the backing back
    }

    private void build () {
      shape.rewind();
      for (Entry entry : entries) {
        if (entry.xgramCard != null && xgramIsShown(entry) && entry.view.getWidth() > 0) {
          entry.xgramCard.addTo(shape, entry.view.getLeft(), entry.view.getTop() + entry.view.getTranslationY(), entry.view.getWidth(), entry.view.getHeight());
        }
      }
      shape.computeBounds(bounds, true);
    }

    void update () {
      final boolean visible = xgramWasGlass && xgramCardGroupVisibility() > 0f;
      if (visible) {
        build();
        if (!bounds.isEmpty()) {
          frost.expect(bounds);
        }
        invalidate();
      }
      final int visibility = visible ? VISIBLE : INVISIBLE;
      if (getVisibility() != visibility) {
        setVisibility(visibility);
      }
    }

    @Override
    protected void onDraw (@NonNull android.graphics.Canvas c) {
      build(); // a card that changed its height did so after update()
      final int color = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH);
      if (!bounds.isEmpty() && !frost.draw(c, shape, bounds, color)) {
        c.drawPath(shape, org.thunderdog.challegram.tool.Paints.fillingPaint(color));
      }
    }
  }

  /** XGram: the cards are see-through (with Frosted bars on, where the messages lie under them). */
  public boolean xgramIsGlass () {
    return xgramGlass != null && com.fahadali.xgram.appearance.XgramFrost.on(getContext());
  }

  private void xgramSyncGlass () {
    final boolean isGlass = xgramIsGlass();
    if (xgramWasGlass != isGlass) {
      xgramWasGlass = isGlass;
      for (Entry entry : entries) {
        if (entry.xgramCard != null) {
          entry.xgramCard.setGlass(isGlass);
        }
      }
      updatePositions();
      if (heightChangeListener != null) {
        heightChangeListener.onTotalHeightChanged(this); // the same height, but the messages show from somewhere else
      }
    }
  }

  @Override
  protected boolean drawChild (@NonNull android.graphics.Canvas c, View child, long drawingTime) {
    if (xgramWasGlass) {
      for (Entry entry : entries) {
        if (entry.view == child && entry.xgramClipTop > 0f) { // it comes out from under the card above, which is see-through
          final int saveCount = c.save();
          c.clipRect(0f, entry.xgramClipTop, getWidth(), getHeight());
          final boolean result = super.drawChild(c, child, drawingTime);
          c.restoreToCount(saveCount);
          return result;
        }
      }
    }
    return super.drawChild(c, child, drawingTime);
  }

  /** XGram: Screenshot: what of the list below can't be seen for these bars: each card when they are glass, all of it otherwise. */
  public void xgramAddCover (android.graphics.Path out) {
    if (xgramWasGlass && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      for (Entry entry : entries) {
        if (xgramIsShown(entry) && entry.view.getWidth() > 0) {
          final float left = entry.view.getLeft(), top = entry.view.getTop() + entry.view.getTranslationY();
          if (entry.xgramCard != null) {
            entry.xgramCard.addTo(out, left, top, entry.view.getWidth(), entry.view.getHeight());
          } else {
            out.addRect(left, top, left + entry.view.getWidth(), top + entry.view.getHeight(), android.graphics.Path.Direction.CW);
          }
        }
      }
    } else {
      final int height = getTotalVisualHeight();
      if (height > 0) {
        out.addRect(0, 0, getWidth(), height, android.graphics.Path.Direction.CW);
      }
    }
  }

  private float xgramCardGroupVisibility () {
    float max = 0f;
    for (Entry entry : entries) {
      if (entry.xgramCard != null && entry.height > 0) {
        float visibility = entry.isVisible.getFloatValue();
        if (entry.item.allowCollapse()) {
          visibility *= globalVisibility.getFactor();
        }
        max = Math.max(max, visibility);
      }
    }
    return Math.max(0f, Math.min(1f, max));
  }

  @Override
  protected void dispatchDraw (android.graphics.Canvas c) {
    if (xgramGlass != null && xgramWasGlass != xgramIsGlass()) {
      post(this::xgramSyncGlass); // switched, or the phone saves battery now: the cards change with the next frame
    }
    if (!xgramWasGlass && xgramBackingColor != null && xgramBackingBottom > 0 && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramBackingPaint.setColor(xgramBackingColor.color());
      c.drawRect(0, 0, getWidth(), xgramBackingBottom, xgramBackingPaint);
    }
    super.dispatchDraw(c);
  }

  private boolean xgramIsPlain (Item item) {
    if (xgramPlainItems != null) {
      for (Item plain : xgramPlainItems) {
        if (plain == item) {
          return true;
        }
      }
    }
    return false;
  }

  public void initWithList (Item[] items, @Nullable ViewController<?> themeProvider) {
    if (!entries.isEmpty())
      throw new IllegalStateException();
    if (items.length == 0)
      throw new IllegalArgumentException();

    final boolean xgramCards = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    entries.ensureCapacity(items.length);
    for (Item item : items) {
      ShadowView shadowView = new ShadowView(getContext());
      shadowView.setSimpleBottomTransparentShadow(false);
      shadowView.setVisibility(View.GONE);
      shadowView.setAlpha(0f);
      shadowView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(7f)));
      addView(shadowView, 0);
      if (themeProvider != null) {
        themeProvider.addThemeInvalidateListener(shadowView);
      }

      View view = item.getValue();
      view.setVisibility(View.GONE);
      addView(view, 0);

      FactorAnimator.Target target = new FactorAnimator.Target() {
        @Override
        public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
          updatePositions();
        }

        @Override
        public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
          if (finalFactor == 0f) {
            item.onCompletelyHidden();
          }
        }
      };

      Entry entry = new Entry(item, view, shadowView, target);
      if (xgramCards && !xgramIsPlain(item)) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof MarginLayoutParams) {
          ((MarginLayoutParams) params).leftMargin = Screen.dp(8f);
          ((MarginLayoutParams) params).rightMargin = Screen.dp(8f);
          view.setLayoutParams(params);
        }
        entry.xgramCard = com.fahadali.xgram.appearance.XgramM3Chat.applyCard(view);
      }
      entries.add(entry);
    }
    entries.trimToSize();
  }

  public void setGlobalVisibility (float globalVisibility, boolean animated) {
    if (animated) {
      this.globalVisibility.animateTo(globalVisibility);
    } else {
      this.globalVisibility.forceFactor(globalVisibility);
      updatePositions();
    }
  }

  public void hideAll (boolean animated) {
    for (Entry entry : entries) {
      entry.isVisible.setValue(false, animated);
    }
  }

  public void setItemVisible (Item item, boolean isVisible, boolean animated) {
    int i = indexOf(item);
    if (i != -1) {
      entries.get(i).isVisible.setValue(isVisible, animated);
    }
  }

  public void forceItemVisibility (Item item, boolean isVisible, float visibilityFactor) {
    int i = indexOf(item);
    if (i != -1) {
      entries.get(i).isVisible.forceValue(isVisible, visibilityFactor);
      updatePositions();
    }
  }

  public boolean isVisible (Item item) {
    int i = indexOf(item);
    return i != -1 && entries.get(i).isVisible.getFloatValue() > 0f;
  }

  public void notifyItemHeightChanged (Item item) {
    int i = indexOf(item);
    if (i != -1) {
      Entry entry = entries.get(i);
      int newHeight = item.getVisualHeight();
      if (entry.height != newHeight) {
        entry.height = newHeight;
        updatePositions();
      }
    }
  }

  private int indexOf (Item item) {
    int i = 0;
    for (Entry entry : entries) {
      if (entry.item == item)
        return i;
      i++;
    }
    return -1;
  }

  private void updatePositions () {
    final boolean xgramCards = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    float xgramPad = 0f;
    boolean xgramPadded = false, xgramHasAbove = false;
    if (xgramCards) {
      xgramUpdateSegments();
      xgramPad = Screen.dp(8f) * xgramCardGroupVisibility();
    }
    float y = 0;
    for (Entry entry : entries) {
      if (xgramPad > 0f && !xgramPadded && entry.xgramCard != null) {
        xgramPadded = true;
        y += xgramPad; // XGram: 8dp between the app bar (or the topic tabs) and the first card
      }
      float visibility = entry.isVisible.getFloatValue();
      if (entry.item.allowCollapse()) {
        visibility *= globalVisibility.getFactor();
      }
      int height = entry.height;

      float positionY = y - (float) height * (1f - visibility);

      int viewVisibility = visibility > 0f ? View.VISIBLE : View.GONE;

      entry.view.setTranslationY(positionY);
      final float xgramClipTop = xgramHasAbove && visibility < 1f ? y : 0f;
      if (entry.xgramClipTop != xgramClipTop) {
        entry.xgramClipTop = xgramClipTop;
        if (xgramWasGlass) {
          invalidate();
        }
      }
      xgramHasAbove |= visibility > 0f && height > 0;
      if (entry.view.getVisibility() != viewVisibility) {
        entry.view.setVisibility(viewVisibility);
      }

      positionY += height;

      entry.shadowView.setAlpha(visibility);
      entry.shadowView.setTranslationY(positionY);
      int shadowVisibility = xgramCards ? View.GONE : viewVisibility; // XGram: no shadows in Material 3 Expressive
      if (entry.shadowView.getVisibility() != shadowVisibility) {
        entry.shadowView.setVisibility(shadowVisibility);
      }

      y += height * visibility;
    }
    y += xgramPad; // XGram: 8dp of backing below the last card
    int xgramBottom = xgramCards ? Math.round(y) : 0;
    if (xgramBackingBottom != xgramBottom) {
      xgramBackingBottom = xgramBottom;
      invalidate();
    }
    if (xgramGlass != null) {
      xgramGlass.update();
    }
    notifyTotalHeightChanged(Math.round(y));
  }

  /** XGram: segment of each visible card over the visible cards (a plain item breaks the group). */
  private void xgramUpdateSegments () {
    final int count = entries.size();
    for (int i = 0; i < count; i++) {
      Entry entry = entries.get(i);
      if (entry.xgramCard == null || !xgramIsShown(entry)) {
        continue;
      }
      boolean first = true, last = true;
      for (int j = i - 1; j >= 0; j--) {
        Entry other = entries.get(j);
        if (xgramIsShown(other)) {
          first = other.xgramCard == null;
          break;
        }
      }
      for (int j = i + 1; j < count; j++) {
        Entry other = entries.get(j);
        if (xgramIsShown(other)) {
          last = other.xgramCard == null;
          break;
        }
      }
      int segment;
      if (first && last) {
        segment = com.fahadali.xgram.appearance.XgramExpressive.SEGMENT_SINGLE;
      } else if (first) {
        segment = com.fahadali.xgram.appearance.XgramExpressive.SEGMENT_FIRST;
      } else if (last) {
        segment = com.fahadali.xgram.appearance.XgramExpressive.SEGMENT_LAST;
      } else {
        segment = com.fahadali.xgram.appearance.XgramExpressive.SEGMENT_MIDDLE;
      }
      boolean changed = false;
      if (entry.xgramCard.getSegment() != segment) {
        entry.xgramCard.setSegment(segment);
        changed = true;
      }
      // The corners follow the neighbours as they slide in and out instead of switching between outer and inner in
      // one frame: an edge is as inner as there is card next to it (the visibility of the cards on that side, up to a
      // plain item, against this card's own), so the pinned card's bottom corners close as the action bar comes out
      // from under it, and nothing changes while the whole group collapses together (search, selection).
      final float own = xgramVisibility(entry);
      float above = 0f, below = 0f;
      for (int j = i - 1; j >= 0 && above < own; j--) {
        Entry other = entries.get(j);
        float visibility = xgramVisibility(other);
        if (visibility <= 0f || other.height <= 0) {
          continue;
        }
        if (other.xgramCard == null) {
          break;
        }
        above += visibility;
      }
      for (int j = i + 1; j < count && below < own; j++) {
        Entry other = entries.get(j);
        float visibility = xgramVisibility(other);
        if (visibility <= 0f || other.height <= 0) {
          continue;
        }
        if (other.xgramCard == null) {
          break;
        }
        below += visibility;
      }
      if (entry.xgramCard.setCornerFactors(Math.min(1f, above / own), Math.min(1f, below / own))) {
        changed = true;
      }
      if (changed) {
        entry.view.invalidateOutline();
      }
    }
  }

  /** XGram: how far {@code entry} is shown (its own visibility, and the bars' while it collapses with them). */
  private float xgramVisibility (Entry entry) {
    float visibility = entry.isVisible.getFloatValue();
    if (entry.item.allowCollapse()) {
      visibility *= globalVisibility.getFactor();
    }
    return Math.max(0f, Math.min(1f, visibility));
  }

  private boolean xgramIsShown (Entry entry) {
    return xgramVisibility(entry) > 0f && entry.height > 0;
  }

  private int lastHeight;

  public int getTotalVisualHeight () {
    int height = 0;
    for (Entry entry : entries) {
      float visibility = entry.isVisible.getFloatValue();
      if (entry.item.allowCollapse()) {
        visibility *= globalVisibility.getFactor();
      }
      height += entry.height * visibility;
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      height += 2 * Math.round(Screen.dp(8f) * xgramCardGroupVisibility()); // XGram: padding above and below the cards
    }
    notifyTotalHeightChanged(height);
    return height;
  }

  public interface TotalHeightChangeListener {
    void onTotalHeightChanged (CollapseListView listView);
  }

  private TotalHeightChangeListener heightChangeListener;

  public void setTotalHeightChangeListener (TotalHeightChangeListener totalHeightChangeListener) {
    this.heightChangeListener = totalHeightChangeListener;
  }

  private void notifyTotalHeightChanged (int height) {
    if (this.lastHeight != height) {
      this.lastHeight = height;
      if (heightChangeListener != null) {
        heightChangeListener.onTotalHeightChanged(this);
      }
    }
  }

  @Override
  public void performDestroy () {
    for (Entry entry : entries) {
      if (entry.item instanceof Destroyable) {
        ((Destroyable) entry.item).performDestroy();
      }
      if (entry.view instanceof Destroyable) {
        ((Destroyable) entry.view).performDestroy();
      }
    }
    removeAllViews();
  }
}
