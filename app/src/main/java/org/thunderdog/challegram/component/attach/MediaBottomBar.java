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
 * File created on 19/10/2016
 */
package org.thunderdog.challegram.component.attach;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;

import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ViewUtils;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ColorUtils;

public class MediaBottomBar extends FrameLayoutFix implements GestureDetector.OnGestureListener {
  static class BarItem {
    private final int iconResource;
    private final String name;
    private final int backgroundColorId;
    private final int paddingTop;

    // internal
    private float measuredWidth;
    private Drawable icon;
    /** XGram M3E: the active (filled) drawing, always its own instance (see XgramIconCrossfade). */
    private @androidx.annotation.Nullable Drawable activeIcon;
    private float factor;
    // XGram: how far from its place it is drawn while the tabs are dragged into another order, px
    private float xgramShift;
    private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramExpressive.Spring xgramShiftSpring;

    public BarItem (@DrawableRes int icon, int name, int backgroundColorId) {
      this.iconResource = icon;
      this.name = Lang.getString(name);
      this.backgroundColorId = backgroundColorId;
      this.paddingTop = 0;
    }

    public BarItem (@DrawableRes int icon, int name, int backgroundColorId, int paddingTop) {
      this.iconResource = icon;
      this.name = Lang.getString(name);
      this.backgroundColorId = backgroundColorId;
      this.paddingTop = paddingTop;
    }
  }

  interface Callback {
    boolean onBottomPrepareSectionChange (int fromIndex, int toIndex, boolean ignorePermissionsRequest);
    void onBottomFactorChanged (float factor);
    void onBottomSectionChanged (int index);

    void onBottomTopRequested (int currentIndex);

    /** XGram: a page swiped aside came back: nothing changed. */
    default void xgramOnSectionChangeCancelled (int toIndex) { }

    /** XGram: whether holding a tab can move it to another place. */
    default boolean xgramCanMoveTabs () {
      return false;
    }

    /** XGram: the tab at {@code from} is dragged to {@code to} (the next one in either direction). */
    default void xgramOnTabMoved (int from, int to) { }

    /** XGram: the dragged tab was let go: the order stays. */
    default void xgramOnTabsArranged () { }
  }

  // Data
  private BarItem[] items;
  private int index;
  private Callback callback;

  // Paints
  // private final TextPaint textPaint;

  // Metrics
  private final int barHeight;
  private final int textY;
  private final int iconActivePadding;

  private int lastBarWidth, lastScreenHeight;
  private float maxTextWidth;
  private int itemNormalWidth;
  private int itemActiveDiff;
  private int itemStartX;
  private float circleRadius;

  private final GestureDetector flingDetector;

  private static final float TEXT_SIZE = 14f;

  public MediaBottomBar (Context context) {
    super(context);

    flingDetector = new GestureDetector(context, this);

    barHeight = getBarHeight();
    iconActivePadding = Screen.dp(10f);
    textY = barHeight - Screen.dp(9f);

    setWillNotDraw(false);
    ViewUtils.setBackground(this, new MediaBottomBarBackground());
    if (xgramM3()) {
      // XGram: what is in the toolbar of picked items stays inside the floating pill
      setPadding(Screen.dp(XGRAM_PILL_SIDE), 0, Screen.dp(XGRAM_PILL_SIDE), 0);
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
        setOutlineProvider(new android.view.ViewOutlineProvider() {
          @Override
          public void getOutline (View view, android.graphics.Outline outline) {
            if (xgramPillRect.isEmpty()) {
              outline.setEmpty();
            } else {
              outline.setRoundRect(Math.round(xgramPillRect.left), Math.round(xgramPillRect.top), Math.round(xgramPillRect.right), Math.round(xgramPillRect.bottom), xgramPillRect.height() / 2f);
            }
          }
        });
        setElevation(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.ELEVATION_3));
      }
    }
    setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeight, Gravity.BOTTOM));
  }

  public void setBottomInset (int inset) {
    Views.setPaddingBottom(this, inset);
    Views.setLayoutHeight(this, barHeight + inset);
  }

  // Getters

  public static int getBarHeight () {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return Screen.dp(XGRAM_BAR_HEIGHT); // XGram: the Material 3 Expressive floating toolbar and the space around it
    }
    return Screen.dp(56f);
  }

  /** XGram: the floating toolbar (a 64dp pill, as the main screen's bar), its space above and under it, and at its sides. */
  private static final float XGRAM_PILL_HEIGHT = 64f, XGRAM_PILL_MARGIN = 8f, XGRAM_PILL_SIDE = 12f;
  /** XGram: the room the toolbar takes at the bottom of the sheet; the selection bar is laid out in the same. */
  public static final float XGRAM_BAR_HEIGHT = XGRAM_PILL_HEIGHT + XGRAM_PILL_MARGIN * 2f;

  /** XGram: how far the 56dp selection bar contents move down to stay centred in the taller bar. */
  public static int xgramContentOffset () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? (Screen.dp(XGRAM_BAR_HEIGHT) - Screen.dp(56f)) / 2 : 0;
  }

  public int getCurrentBarWidth () {
    /*if (lastBarWidth != 0 && lastBarWidth == getMeasuredWidth() && false) {
      return lastBarWidth;
    }*/
    return getCurrentBarWidth(Screen.currentWidth());
  }

  /** XGram: the same for a bar {@code barWidth} wide (the sheet kept within its pane, see MediaLayout#xgramPaneView). */
  public int getCurrentBarWidth (int barWidth) {
    int maxItemWidth = Screen.dp(168f);
    int itemWidth = barWidth / items.length;
    return itemWidth > maxItemWidth ? maxItemWidth * items.length : barWidth;
  }

  public int getCurrentIndex () {
    return index;
  }

  // Setters

  public void setItems (BarItem[] items, int currentIndex) {
    float maxTextWidth = 0;
    int index = 0;
    for (BarItem item : items) {
      if (item.name == null || item.name.isEmpty()) {
        throw new IllegalArgumentException("item.itemIconResource == 0 || item.itemName == null || item.itemName.isEmpty()");
      }
      item.measuredWidth = U.measureText(item.name, Paints.getRegularTextPaint(TEXT_SIZE));
      if (item.measuredWidth > maxTextWidth) {
        maxTextWidth = item.measuredWidth;
      }
      item.icon = item.iconResource == 0 ? null : Drawables.get(getResources(), item.iconResource);
      item.activeIcon = xgramM3() ? xgramActiveIcon(item.iconResource) : null;
      if (index == currentIndex) {
        item.factor = 1f;
      }
      index++;
    }
    this.index = currentIndex;
    this.maxTextWidth = maxTextWidth;
    this.items = items;
    this.lastBarWidth = 0; // Resetting all related metrics
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramLabels = null; // XGram: re-ellipsize for the new items
      if (xgramIndicator == null) {
        xgramIndicator = new com.fahadali.xgram.appearance.XgramExpressive.Spring(com.fahadali.xgram.appearance.XgramExpressive.SPATIAL_FAST, currentIndex, (s, value) -> invalidate());
      } else {
        xgramIndicator.setValue(currentIndex);
      }
    }
  }

  // XGram: a Material 3 Expressive floating toolbar, the main screen's bar in small (XgramNavToolbar): a 64dp pill in the
  // same container colour, floating over the photos. The tab shown is a 48dp secondaryContainer pill with its icon and,
  // next to it, its label; the others are icons in 48dp slots. As the page changes, one spring opens the new tab's slot
  // and closes the old one's, and the pill grows and shrinks with them. While items are picked the pill becomes the
  // toolbar for them: it opens to the sheet's width, the tabs fade out and MediaLayout fades the toolbar's buttons in.
  // Icons: each item keeps two drawables, the rest one (outlined) and the active one (filled with the Classic pack),
  // and only the two items of a switch crossfade, on the switch's spring, through XgramIconCrossfade: one drawable
  // drawn twice per frame at two alphas came out at the last alpha for both passes (a VectorDrawable's alpha is
  // synced once per frame), so the icons blinked out as a switch started and ended.
  private float xgramSlot; // how wide a closed tab is, px
  private static final float XGRAM_PAD = 8f, XGRAM_SLOT = 48f, XGRAM_SLOT_MIN = 44f, XGRAM_LEAD = 12f, XGRAM_ICON = 24f, XGRAM_GAP = 8f, XGRAM_TRAIL = 16f;

  private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramExpressive.Spring xgramIndicator;
  private @androidx.annotation.Nullable android.text.TextPaint xgramLabelPaint;
  private @androidx.annotation.Nullable Paint xgramIconPaint, xgramIconActivePaint;
  private int xgramIconColor, xgramIconActiveColor;
  private final android.graphics.RectF xgramRect = new android.graphics.RectF();
  private final Paint.FontMetrics xgramLabelMetrics = new Paint.FontMetrics();
  private @androidx.annotation.Nullable String[] xgramLabels;
  private int xgramLabelsWidth = -1;
  /** The pill, and the tabs' slots in it, as they are now. */
  private final android.graphics.RectF xgramPillRect = new android.graphics.RectF();
  private float[] xgramLeft = new float[0], xgramWidth = new float[0], xgramOpenWidth = new float[0];
  private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramFrost.Panel xgramFrost;

  private static boolean xgramM3 () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
  }

  /**
   * The active item's icon, a drawable of its own: the filled Material icon with the Classic pack (whose rest icon is
   * the outlined Line drawing, as the navigation rail), the pack's own drawing with any other pack.
   */
  private @androidx.annotation.Nullable Drawable xgramActiveIcon (@DrawableRes int iconRes) {
    if (iconRes == 0) {
      return null;
    }
    if (com.fahadali.xgram.appearance.XgramIconPack.current() == com.fahadali.xgram.appearance.XgramIconPack.PACK_TELEGRAM_X) {
      Drawable filled = androidx.core.content.res.ResourcesCompat.getDrawable(getResources(), iconRes, null); // not through the icon pack table
      if (filled != null) {
        return filled.mutate();
      }
    }
    return Drawables.get(getResources(), iconRes);
  }

  /** How open the tab {@code i} is: 1 the one shown, in between while the page changes (a little past 1 as it springs). */
  private float xgramOpen (int i) {
    if (xgramSwitchTo != -1 && xgramSwitchTo != index) {
      return i == xgramSwitchTo ? factor : i == index ? 1f - factor : 0f;
    }
    return i == index ? 1f : 0f;
  }

  /** The labels as they fit next to the icon of an open tab, and how wide that tab is; again only for a new width or items. */
  private void xgramMeasureLabels (int barWidth) {
    if (xgramLabels != null && xgramLabels.length == items.length && xgramLabelsWidth == barWidth) {
      return;
    }
    if (xgramLabelPaint == null) {
      xgramLabelPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
      xgramLabelPaint.setTypeface(com.fahadali.xgram.appearance.XgramExpressive.typeface(com.fahadali.xgram.appearance.XgramExpressive.TS_LABEL_L, false));
      xgramLabelPaint.setTextSize(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.textSizeSp(com.fahadali.xgram.appearance.XgramExpressive.TS_LABEL_L)));
    }
    final int count = items.length;
    xgramLabels = new String[count];
    xgramOpenWidth = new float[count];
    xgramLeft = new float[count];
    xgramWidth = new float[count];
    xgramLabelsWidth = barWidth;
    final float around = Screen.dp(XGRAM_LEAD + XGRAM_ICON + XGRAM_GAP + XGRAM_TRAIL);
    float widest = 0f;
    for (BarItem item : items) {
      widest = Math.max(widest, xgramLabelPaint.measureText(item.name));
    }
    float room = barWidth - Screen.dp(XGRAM_PILL_SIDE + XGRAM_PAD) * 2f - Screen.dp(XGRAM_SLOT) * (count - 1) - around;
    xgramSlot = Screen.dp(XGRAM_SLOT);
    if (room < widest && count > 1) {
      // A narrow screen: the other tabs give up some of their width first, as in the main bar
      final float narrower = Math.max(Screen.dp(XGRAM_SLOT_MIN), xgramSlot - (widest - room) / (count - 1));
      room += (xgramSlot - narrower) * (count - 1);
      xgramSlot = narrower;
    }
    for (int i = 0; i < count; i++) {
      String label = items[i].name;
      if (xgramLabelPaint.measureText(label) > room) {
        label = room > Screen.dp(24f) ? android.text.TextUtils.ellipsize(label, xgramLabelPaint, room, android.text.TextUtils.TruncateAt.END).toString() : "";
      }
      xgramLabels[i] = label;
      xgramOpenWidth[i] = label.isEmpty() ? xgramSlot : around + xgramLabelPaint.measureText(label);
    }
  }

  /** Places the tabs and the pill around them for this moment; the shadow follows. */
  private void xgramPlace () {
    final int barWidth = getMeasuredWidth();
    if (!xgramM3() || items == null || items.length == 0 || barWidth <= 0) {
      return;
    }
    xgramMeasureLabels(barWidth);
    final float slot = xgramSlot, pad = Screen.dp(XGRAM_PAD);
    float total = pad * 2f;
    for (int i = 0; i < items.length; i++) {
      xgramWidth[i] = Math.max(slot, slot + (xgramOpenWidth[i] - slot) * xgramOpen(i));
      total += xgramWidth[i];
    }
    float x = (barWidth - total) / 2f;
    final float left = x, right = x + total;
    x += pad;
    for (int i = 0; i < items.length; i++) {
      xgramLeft[i] = x;
      x += xgramWidth[i];
    }
    final float picked = me.vkryl.core.MathUtils.clamp(overlayFactor), side = Screen.dp(XGRAM_PILL_SIDE), top = Screen.dp(XGRAM_PILL_MARGIN);
    xgramPillRect.set(left + (side - left) * picked, top, right + (barWidth - side - right) * picked, top + Screen.dp(XGRAM_PILL_HEIGHT));
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
      invalidateOutline();
    }
  }

  private void xgramDraw (Canvas c, float itemsAlpha) {
    if (xgramPillRect.isEmpty()) {
      return;
    }
    final int container = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramAmoled.floatingRole(Theme.isDark() ?
      com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH : com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOWEST)); // the main bar's (XgramNavToolbar)
    final float corner = xgramPillRect.height() / 2f;
    if (xgramFrost == null) {
      xgramFrost = new com.fahadali.xgram.appearance.XgramFrost.Panel(this).insidePopup().asMenu(); // over photos of any brightness: more of its color, for the icons
    }
    if (!xgramFrost.draw(c, xgramPillRect, corner, container)) {
      c.drawRoundRect(xgramPillRect, corner, corner, Paints.fillingPaint(container));
    }
    if (itemsAlpha <= 0f) {
      return;
    }
    final float cy = xgramPillRect.centerY(), half = Screen.dp(XGRAM_SLOT) / 2f;
    final int save = c.save();
    c.clipRect(xgramPillRect); // the pill opens and closes over the tabs
    // The tab shown, or in between the two of a switch
    final float indicatorLeft, indicatorRight;
    if (xgramSwitchTo != -1 && xgramSwitchTo != index) {
      indicatorLeft = xgramLeft[index] + (xgramLeft[xgramSwitchTo] - xgramLeft[index]) * factor;
      indicatorRight = xgramLeft[index] + xgramWidth[index] + (xgramLeft[xgramSwitchTo] + xgramWidth[xgramSwitchTo] - xgramLeft[index] - xgramWidth[index]) * factor;
    } else {
      indicatorLeft = xgramLeft[index] + items[index].xgramShift;
      indicatorRight = indicatorLeft + xgramWidth[index];
    }
    xgramRect.set(indicatorLeft, cy - half, indicatorRight, cy + half);
    c.drawRoundRect(xgramRect, half, half, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER), itemsAlpha)));
    if (xgramPressedIndex >= 0 && xgramPressedIndex < items.length) {
      // The pressed tab's state layer: its content color at 10%
      final int content = com.fahadali.xgram.appearance.XgramExpressive.color(xgramPressedIndex == index ? com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER : com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE);
      xgramRect.set(xgramLeft[xgramPressedIndex], cy - half, xgramLeft[xgramPressedIndex] + xgramWidth[xgramPressedIndex], cy + half);
      c.drawRoundRect(xgramRect, half, half, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(content, com.fahadali.xgram.appearance.XgramExpressive.STATE_PRESSED * itemsAlpha)));
    }

    xgramLabelPaint.getFontMetrics(xgramLabelMetrics);
    final float labelY = cy - (xgramLabelMetrics.ascent + xgramLabelMetrics.descent) / 2f;
    final int inactive = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT);
    final int active = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER);
    // Two icon paints (inactive, active), rebuilt only when the theme colors change; the fades are layers
    if (xgramIconPaint == null || xgramIconColor != inactive) {
      xgramIconPaint = Paints.createPorterDuffPaint(xgramIconPaint, xgramIconColor = inactive);
    }
    if (xgramIconActivePaint == null || xgramIconActiveColor != active) {
      xgramIconActivePaint = Paints.createPorterDuffPaint(xgramIconActivePaint, xgramIconActiveColor = active);
    }
    final boolean rtl = Lang.rtl();
    for (int n = 0; n < items.length; n++) {
      // The tab in the hand last, over the others
      final int i = xgramDragIndex == -1 ? n : n == items.length - 1 ? xgramDragIndex : n >= xgramDragIndex ? n + 1 : n;
      final BarItem item = items[i];
      final float open = me.vkryl.core.MathUtils.clamp(xgramOpen(i)); // the slot may spring a little too far, the colors do not
      final float left = xgramLeft[i] + item.xgramShift, right = left + xgramWidth[i];
      if (i == xgramDragIndex && i != index) {
        // In the hand: on a state layer of its own, as a dragged one has it
        xgramRect.set(left, cy - half, right, cy + half);
        c.drawRoundRect(xgramRect, half, half, Paints.fillingPaint(me.vkryl.core.ColorUtils.compositeColor(container, com.fahadali.xgram.appearance.XgramExpressive.withAlpha(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE), .16f))));
      }
      final float start = xgramSlot / 2f + (Screen.dp(XGRAM_LEAD + XGRAM_ICON / 2f) - xgramSlot / 2f) * open; // in the middle of a closed tab
      final float iconX = rtl ? right - start : left + start;
      if (item.icon != null) {
        com.fahadali.xgram.appearance.XgramIconCrossfade.draw(c, item.icon, xgramIconPaint, item.activeIcon != null ? item.activeIcon : item.icon, xgramIconActivePaint, iconX, cy, open, itemsAlpha);
      }
      final float labelAlpha = me.vkryl.core.MathUtils.clamp((open - .4f) / .6f) * itemsAlpha;
      if (labelAlpha > 0f && !xgramLabels[i].isEmpty()) {
        final int saveLabel = c.save();
        c.clipRect(left, cy - half, right, cy + half);
        xgramLabelPaint.setColor(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(active, labelAlpha));
        xgramLabelPaint.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        final float labelX = Screen.dp(XGRAM_LEAD + XGRAM_ICON + XGRAM_GAP);
        c.drawText(xgramLabels[i], rtl ? right - labelX : left + labelX, labelY, xgramLabelPaint);
        c.restoreToCount(saveLabel);
      }
    }
    c.restoreToCount(save);
  }

  public void setCallback (Callback callback) {
    this.callback = callback;
  }

  // Metrics

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    updateBarMetrics();
  }

  private void updateBarMetrics () {
    int barWidth = getMeasuredWidth();
    if (barWidth <= 0) {
      return;
    }
    if (lastBarWidth == barWidth && lastScreenHeight == Screen.currentHeight()) {
      return;
    }

    lastBarWidth = barWidth;
    lastScreenHeight = Screen.currentHeight();

    int maxItemWidth = Screen.dp(168f);
    int itemWidth = barWidth / items.length;

    int totalWidth;
    if (itemWidth > maxItemWidth) {
      this.itemStartX = (barWidth - maxItemWidth * items.length) / 2;
      totalWidth = maxItemWidth * items.length;
      itemWidth = maxItemWidth;
    } else {
      this.itemStartX = 0;
      totalWidth = barWidth;
    }

    int itemActiveWidth = Math.max(itemWidth, (int) (maxTextWidth + Screen.dp(40f)));
    int itemNormalWidth = (totalWidth - itemActiveWidth) / (items.length - 1);

    this.itemNormalWidth = itemNormalWidth;
    this.itemActiveDiff = itemActiveWidth - itemNormalWidth;
    if (xgramM3()) {
      // XGram: navigation bar items share the width equally (the active item does not grow)
      this.itemNormalWidth = totalWidth / items.length;
      this.itemActiveDiff = 0;
    }

    this.circleRadius = (float) Math.sqrt((barWidth * barWidth) + (barHeight * barHeight)) * .5f;
    xgramPlace(); // XGram
  }

  // Event handler

  private float touchStartX, touchStartY;
  private int touchIndex = -1, touchCenterX = -1;

  private int findCenterX (int lookupIndex) {
    if (items == null || items.length == 0) {
      return -1;
    }
    if (xgramM3()) {
      return lookupIndex < 0 || lookupIndex >= items.length ? -1 : lookupIndex < xgramLeft.length ? Math.round(xgramLeft[lookupIndex] + xgramWidth[lookupIndex] / 2f) : 0;
    }
    int cx = itemStartX;
    int index = 0;
    for (BarItem item : items) {
      int itemWidth = itemNormalWidth + (int) ((float) itemActiveDiff * item.factor);
      if (index == lookupIndex) {
        return cx + itemWidth / 2;
      }
      index++;
      cx += itemWidth;
    }
    return -1;
  }

  private int findTouchIndex (float x) {
    if (items == null || items.length == 0) {
      return -1;
    }
    if (xgramM3()) {
      for (int i = 0; i < xgramLeft.length && i < items.length; i++) {
        // the pill's ends belong to the first and the last tab
        if ((x >= xgramLeft[i] || (i == 0 && x >= xgramPillRect.left)) && (x < xgramLeft[i] + xgramWidth[i] || (i == items.length - 1 && x < xgramPillRect.right))) {
          return i;
        }
      }
      return -1;
    }
    int cx = itemStartX;
    int index = 0;
    for (BarItem item : items) {
      int itemWidth = itemNormalWidth + (int) ((float) itemActiveDiff * item.factor);
      if (x >= cx && x < cx + itemWidth) {
        return index;
      }
      index++;
      cx +=  itemWidth;
    }
    return -1;
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    if (xgramM3() && e.getAction() == MotionEvent.ACTION_DOWN && !xgramPillRect.contains(e.getX(), e.getY())) {
      return false; // XGram: beside the floating pill: what is under it
    }
    flingDetector.onTouchEvent(e);

    if (items == null || items.length == 0 || overlayFactor != 0f) {
      return true;
    }

    float x = e.getX();
    float y = e.getY();
    if (xgramDragIndex != -1) {
      // XGram: a held tab follows the finger to another place
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_MOVE:
          xgramDragTo(x);
          break;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          xgramDrop();
          break;
      }
      return true;
    }
    if (xgramM3()) {
      xgramTrackPress(e, x, y);
    }

    switch (e.getAction()) {
      case MotionEvent.ACTION_DOWN: {
        touchIndex = -1;
        touchCenterX = -1;
        touchStartX = x;
        touchStartY = y;
        if (xgramM3()) {
          touchIndex = findTouchIndex(x); // XGram: the tabs differ in width
          touchCenterX = findCenterX(touchIndex);
          return true;
        }

        int cx = itemStartX;
        int index = 0;
        for (BarItem item : items) {
          int itemWidth = itemNormalWidth + (int) ((float) itemActiveDiff * item.factor);
          if (x >= cx && x < cx + itemWidth) {
            touchIndex = index;
            touchCenterX = cx + (int) ((float) itemWidth * .5f);
            break;
          }
          index++;
          cx += itemWidth;
        }

        return true;
      }
      case MotionEvent.ACTION_MOVE: {
        if (touchIndex != -1) {
          float xDiff = Math.abs(touchStartX - x);
          float yDiff = Math.abs(touchStartY - y);
          if (Math.max(xDiff, yDiff) > Screen.getTouchSlopBig()) {
            touchIndex = -1;
          }
        }
        break;
      }
      case MotionEvent.ACTION_CANCEL: {
        touchIndex = -1;
        return true;
      }
      case MotionEvent.ACTION_UP: {
        if (touchIndex != -1 && findTouchIndex(x) == touchIndex) {
          performSelection(touchIndex, false);
          return true;
        }
        break;
      }
    }
    return true;
  }

  // XGram: the pressed item, for its state layer

  private int xgramPressedIndex = -1;

  private void xgramTrackPress (MotionEvent e, float x, float y) {
    int pressed = xgramPressedIndex;
    switch (e.getAction()) {
      case MotionEvent.ACTION_DOWN:
        pressed = findTouchIndex(x);
        break;
      case MotionEvent.ACTION_MOVE:
        if (pressed != -1 && Math.max(Math.abs(touchStartX - x), Math.abs(touchStartY - y)) > Screen.getTouchSlopBig()) {
          pressed = -1;
        }
        break;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        pressed = -1;
        break;
    }
    if (pressed != xgramPressedIndex) {
      xgramPressedIndex = pressed;
      invalidate();
    }
  }

  // Animation

  public boolean setSelectedIndex (int index) {
   return setSelectedIndex(index, false);
  }

  public boolean setSelectedIndex (int index, boolean ignorePermissionsRequest) {
    int centerX = findCenterX(index);
    if (centerX == -1) {
      return false;
    }
    touchCenterX = centerX;
    touchIndex = index;
    return performSelection(index, ignorePermissionsRequest);
  }

  private boolean isAnimating;
  private BarItem fromItem, toItem;
  private float factor;

  private boolean performSelection (final int index, boolean ignorePermissionsRequest) {
    if (isAnimating) {
      return false;
    }
    ViewUtils.onClick(this);
    if (callback != null) {
      if (this.index == index) {
        callback.onBottomTopRequested(index);
      } else if (!callback.onBottomPrepareSectionChange(this.index, index, ignorePermissionsRequest)) {
        return false;
      }
    }
    if (this.index == index) {
      return false;
    }
    this.isAnimating = true;
    this.fromItem = items[this.index];
    this.toItem = items[index];

    if (xgramM3()) {
      xgramStartSwitch(index); // XGram: one spring drives the page switch and the indicator
      return true;
    }

    ValueAnimator obj;
    obj = AnimatorUtils.simpleValueAnimator();
    obj.addUpdateListener(animation -> setFactor(AnimatorUtils.getFraction(animation)));
    obj.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        factor = 0f;
        MediaBottomBar.this.index = index;
        if (callback != null) {
          callback.onBottomSectionChanged(index);
        }
        isAnimating = false;
      }
    });
    obj.setDuration(240l);
    obj.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
    obj.start();
    if (xgramIndicator != null && xgramM3()) {
      xgramIndicator.animateTo(index); // XGram: the indicator springs to the new item
    }

    return true;
  }

  // XGram: Material 3 Expressive tab switch. One spring (standard spatial default) moves the page fraction and the
  // indicator together, so the indicator lands as the incoming page settles. Reduce motion: a 150ms linear crossfade.

  private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramExpressive.Spring xgramSwitchSpring;
  private int xgramSwitchTo = -1;

  private void xgramStartSwitch (final int toIndex) {
    xgramSwitchTo = toIndex;
    if (com.fahadali.xgram.appearance.XgramMotion.reduce()) {
      ValueAnimator obj = AnimatorUtils.simpleValueAnimator();
      obj.addUpdateListener(animation -> setFactor(AnimatorUtils.getFraction(animation)));
      obj.addListener(new AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (Animator animation) {
          xgramFinishSwitch(toIndex);
        }
      });
      obj.setDuration(150L);
      obj.setInterpolator(AnimatorUtils.LINEAR_INTERPOLATOR);
      obj.start();
      return;
    }
    if (xgramSwitchSpring == null) {
      xgramSwitchSpring = new com.fahadali.xgram.appearance.XgramExpressive.Spring(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, 0f, (s, value) -> setFactor(value));
    }
    xgramSwitchSpring.setEndListener(() -> xgramFinishSwitch(toIndex));
    xgramSwitchSpring.setValue(0f);
    xgramSwitchSpring.animateTo(1f);
  }

  // XGram: a page swiped sideways (MediaLayout): the finger moves the switch a tap springs through, the pill with it, and
  // letting go springs it on or back

  /** The page at {@code toIndex} starts coming in under the finger; false: it can't now. */
  public boolean xgramBeginSwipe (int toIndex) {
    if (isAnimating || items == null || overlayFactor != 0f || callback == null || xgramDragIndex != -1 || toIndex < 0 || toIndex >= items.length || toIndex == index) {
      return false;
    }
    touchCenterX = findCenterX(toIndex);
    if (!callback.onBottomPrepareSectionChange(index, toIndex, false)) {
      return false;
    }
    isAnimating = true;
    fromItem = items[index];
    toItem = items[toIndex];
    factor = 0f;
    xgramSwitchTo = toIndex;
    return true;
  }

  /** How far the page has come in, 0..1. */
  public void xgramSwipeTo (float factor) {
    if (xgramSwitchTo != -1) {
      setFactor(me.vkryl.core.MathUtils.clamp(factor));
    }
  }

  /** The finger let go, moving at {@code velocity} pages per second towards the new page. */
  public void xgramEndSwipe (boolean commit, float velocity) {
    final int toIndex = xgramSwitchTo;
    if (toIndex == -1) {
      return;
    }
    if (xgramSwitchSpring == null) {
      xgramSwitchSpring = new com.fahadali.xgram.appearance.XgramExpressive.Spring(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, 0f, (s, value) -> setFactor(value));
    }
    final float target = commit ? 1f : 0f;
    final Runnable end = () -> {
      if (commit) {
        xgramFinishSwitch(toIndex);
      } else {
        xgramCancelSwitch(toIndex);
      }
    };
    xgramSwitchSpring.setEndListener(null);
    xgramSwitchSpring.setValue(factor);
    if (factor == target) {
      end.run();
      return;
    }
    xgramSwitchSpring.setEndListener(end);
    xgramSwitchSpring.animateTo(target, velocity);
  }

  private void xgramCancelSwitch (int toIndex) {
    if (!isAnimating || xgramSwitchTo != toIndex) {
      return;
    }
    fromItem.factor = 1f;
    toItem.factor = 0f;
    factor = 0f;
    xgramSwitchTo = -1;
    if (xgramIndicator != null) {
      xgramIndicator.setValue(index);
    }
    xgramPlace();
    invalidate();
    if (callback != null) {
      callback.xgramOnSectionChangeCancelled(toIndex);
    }
    isAnimating = false;
  }

  private void xgramFinishSwitch (int toIndex) {
    if (!isAnimating || xgramSwitchTo != toIndex) {
      return;
    }
    if (fromItem != null) {
      fromItem.factor = 0f;
    }
    if (toItem != null) {
      toItem.factor = 1f;
    }
    factor = 0f;
    MediaBottomBar.this.index = toIndex;
    xgramSwitchTo = -1;
    if (xgramIndicator != null) {
      xgramIndicator.setValue(toIndex);
    }
    xgramPlace();
    invalidate();
    if (callback != null) {
      callback.onBottomSectionChanged(toIndex);
    }
    isAnimating = false;
  }

  private void setFactor (float factor) {
    if (this.factor != factor) {
      this.factor = factor;
      this.fromItem.factor = 1f - factor;
      this.toItem.factor = factor;
      if (xgramSwitchTo != -1 && xgramIndicator != null) {
        xgramIndicator.setValue(index + (xgramSwitchTo - index) * factor); // XGram: on the page switch's spring
      }
      xgramPlace(); // XGram
      invalidate();
      if (callback != null) {
        callback.onBottomFactorChanged(factor);
      }
    }
  }

  private float overlayFactor, overlayRadius;
  private int overlayCenterX, overlayCenterY;

  public void prepareOverlayAnimation () {
    overlayCenterX = itemStartX;
    overlayCenterY = barHeight / 2 - (int) ((float) (iconActivePadding - items[index].paddingTop) * factor);
    overlayRadius = (float) Math.sqrt((getMeasuredWidth() * getMeasuredWidth()) + (barHeight * barHeight)) * .5f;
    int cx = itemStartX;
    int i = 0;
    for (BarItem item : items) {
      int itemWidth = itemNormalWidth + Math.round((float) itemActiveDiff * item.factor);
      if (i == index) {
        overlayCenterX = cx + itemWidth / 2;
        break;
      }
      cx += itemWidth;
      i++;
    }
  }

  public void setOverlayFactor (float factor) {
    if (this.overlayFactor != factor) {
      this.overlayFactor = factor;
      xgramPlace(); // XGram
      invalidate();
    }
  }

  // Drawing

  private static final float TEXT_THRESHOLD = .55f;
  private static final float TEXT_SCALE = .2f;

  private class MediaBottomBarBackground extends Drawable {
    private Paint iconPaint;
    private int iconColor;

    @Override
    public void draw (@NonNull Canvas c) {
      updateBarMetrics();
      int barWidth = getMeasuredWidth();
      if (items == null || items.length == 0 || barWidth == 0) {
        return;
      }

      int centerX = barWidth / 2;
      int centerY = barHeight / 2;
      int barHeight = MediaBottomBar.this.barHeight + MediaBottomBar.this.getPaddingBottom();

      if (xgramM3()) {
        // XGram: the selection toolbar shares the bar's surfaceContainer: the items fade out, no reveal circle
        xgramDraw(c, 1f - overlayFactor);
        return;
      }
      if (overlayFactor != 1f) {
        int backgroundColor = Theme.getColor(items[index].backgroundColorId);


        if (factor == 0f) {
          c.drawRect(0, 0, barWidth, barHeight, Paints.fillingPaint(backgroundColor));
        } else {
          int toColor = Theme.getColor(toItem.backgroundColorId);

          c.drawRect(0, 0, barWidth, barHeight, Paints.fillingPaint(ColorUtils.compositeColor(backgroundColor, ColorUtils.alphaColor(factor, toColor))));

          float cx = touchCenterX;
          float cy = centerY - (int) ((float) (iconActivePadding - fromItem.paddingTop) * factor);

          float x = cx + (centerX - cx) * factor;
          float y = cy + (centerY - cy) * factor;

          c.drawCircle(x, y, circleRadius * factor, Paints.fillingPaint(toColor));
        }

        int cx = itemStartX;
        for (BarItem item : items) {
          int itemWidth = itemNormalWidth + Math.round((float) itemActiveDiff * item.factor);
          int itemCenterX = cx + itemWidth / 2 + Math.round(item.xgramShift); // XGram: dragged into another place

          int iconCenterY = item.factor == 0f ? centerY : centerY - (int) ((float) (iconActivePadding - item.paddingTop) * item.factor);
          int iconAlpha = item.factor == 1f ? 255 : 255 - (int) ((255f * .25f) * (1f - item.factor));
          int color = Theme.getColor(ColorId.attachText);
          Paint bitmapPaint = iconPaint != null && iconColor == color ? iconPaint : (iconPaint = Paints.createPorterDuffPaint(iconPaint, iconColor = color));
          bitmapPaint.setAlpha(iconAlpha);
          if (item.icon != null) {
            Drawables.draw(c, item.icon, itemCenterX - item.icon.getMinimumWidth() / 2, iconCenterY - (int) ((float) item.icon.getMinimumHeight() * .5f), bitmapPaint);
          } else {
            c.drawCircle(itemCenterX, iconCenterY, Screen.dp(12f), Paints.fillingPaint(0xffffffff));
          }

          if (item.factor == 1f) {
            int textX = itemCenterX - (int) (item.measuredWidth * .5f);
            c.drawText(item.name, textX, textY, Paints.getRegularTextPaint(TEXT_SIZE, color));
          } else if (item.factor >= TEXT_THRESHOLD) {
            c.save();
            c.translate(itemCenterX, textY);

            float scale = (1f - TEXT_SCALE) + TEXT_SCALE * item.factor;
            c.scale(scale, scale);

            int textX = -(int) (item.measuredWidth * .5f);
            float textFactor = (item.factor - TEXT_THRESHOLD) / (1f - TEXT_THRESHOLD);

            c.drawText(item.name, textX, 0, Paints.getRegularTextPaint(TEXT_SIZE, ColorUtils.alphaColor(textFactor, color)));
            c.restore();
          }

          cx += itemWidth;
        }
      }

      if (overlayFactor != 0f) {
        final int fillingColor = Theme.fillingColor();
        if (overlayFactor != 1f) {
          c.drawCircle(overlayCenterX + (centerX - overlayCenterX) * overlayFactor, overlayCenterY + (centerY - overlayCenterY) * overlayFactor, overlayRadius * overlayFactor, Paints.fillingPaint(fillingColor));
          c.drawRect(0, 0, barWidth, barHeight, Paints.fillingPaint(ColorUtils.color((int) (255f * overlayFactor), fillingColor)));
        } else {
          c.drawRect(0, 0, barWidth, barHeight, Paints.fillingPaint(fillingColor));
        }
      }
    }

    @Override
    public void setAlpha (int alpha) {

    }

    @Override
    public void setColorFilter (ColorFilter colorFilter) {

    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.UNKNOWN;
    }
  }

  public int getCurrentColor ()  {
    if (xgramM3()) {
      return com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOW); // XGram: the sheet's own, which goes on under the floating pill
    }
    int backgroundColor = Theme.getColor(items[index].backgroundColorId);
    if (factor != 0f) {
      int toColor = Theme.getColor(toItem.backgroundColorId);
      backgroundColor = ColorUtils.compositeColor(backgroundColor, ColorUtils.alphaColor(factor, toColor));
    }
    return backgroundColor;
  }

  // Gestures


  @Override
  public boolean onDown (MotionEvent e) {
    return true;
  }

  @Override
  public void onShowPress (MotionEvent e) {

  }

  @Override
  public boolean onSingleTapUp (MotionEvent e) {
    return false;
  }

  @Override
  public boolean onScroll (MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
    return false;
  }

  @Override
  public void onLongPress (MotionEvent e) {
    if (overlayFactor != 0f || items == null || touchIndex == -1 || touchIndex >= items.length || isAnimating) {
      return;
    }
    final int held = touchIndex;
    final boolean canMove = callback != null && callback.xgramCanMoveTabs() && items.length > 1;
    if (canMove) {
      // XGram: and it can be dragged to another place from here on
      touchIndex = -1; // letting go doesn't switch
      xgramDragIndex = held;
      xgramDragX = e.getX();
      xgramDragStarted = false;
      if (getParent() != null) {
        getParent().requestDisallowInterceptTouchEvent(true);
      }
      if (xgramPressedIndex != -1) {
        xgramPressedIndex = -1;
      }
      performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
      invalidate();
    }
    // XGram: only the tab shown has its name on it: held, the others say theirs, as the main bar's
    if (!xgramM3() || held == index || held >= xgramLeft.length) {
      return;
    }
    if (!canMove) {
      touchIndex = -1; // letting go doesn't switch
      performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    }
    xgramHeldTooltip = org.thunderdog.challegram.tool.UI.getContext(getContext()).tooltipManager().builder(this)
      .locate((view, outRect) -> {
        if (held < xgramLeft.length) {
          outRect.set(Math.round(xgramLeft[held]), Math.round(xgramPillRect.top), Math.round(xgramLeft[held] + xgramWidth[held]), Math.round(xgramPillRect.bottom));
        }
      }).show(null, items[held].name).hideDelayed();
  }

  // XGram: a held tab, dragged to another place: the ones it passes spring to the place it left. The order is kept
  // (MediaLayout), and Settings › Message box and sending › Attach menu tabs shows the same one.

  private int xgramDragIndex = -1;
  private float xgramDragX;
  private boolean xgramDragStarted;
  private @androidx.annotation.Nullable org.thunderdog.challegram.navigation.TooltipOverlayView.TooltipInfo xgramHeldTooltip;

  /** Where the tab's place starts, and how wide it is. */
  private float xgramTabLeft (int i) {
    if (xgramM3()) {
      return i < xgramLeft.length ? xgramLeft[i] : 0f;
    }
    float x = itemStartX;
    for (int k = 0; k < i; k++) {
      x += xgramTabWidth(k);
    }
    return x;
  }

  private float xgramTabWidth (int i) {
    return xgramM3() ? (i < xgramWidth.length ? xgramWidth[i] : 0f) : itemNormalWidth + Math.round((float) itemActiveDiff * items[i].factor);
  }

  private void xgramDragTo (float x) {
    if (!xgramDragStarted && Math.abs(x - xgramDragX) <= Screen.getTouchSlop()) {
      return; // held to read its name
    }
    if (!xgramDragStarted) {
      xgramDragStarted = true;
      xgramDragX = x;
      if (xgramHeldTooltip != null) {
        xgramHeldTooltip.hideNow();
        xgramHeldTooltip = null;
      }
    }
    final BarItem held = items[xgramDragIndex];
    final int last = items.length - 1;
    held.xgramShift += x - xgramDragX;
    xgramDragX = x;
    while (true) {
      final float left = xgramTabLeft(xgramDragIndex) + held.xgramShift, right = left + xgramTabWidth(xgramDragIndex);
      if (xgramDragIndex < last && right > xgramTabLeft(xgramDragIndex + 1) + xgramTabWidth(xgramDragIndex + 1) / 2f + Screen.dp(4f)) {
        xgramSwap(xgramDragIndex, xgramDragIndex + 1);
      } else if (xgramDragIndex > 0 && left < xgramTabLeft(xgramDragIndex - 1) + xgramTabWidth(xgramDragIndex - 1) / 2f - Screen.dp(4f)) {
        xgramSwap(xgramDragIndex, xgramDragIndex - 1);
      } else {
        break;
      }
    }
    // Not out of the bar
    final float min = xgramTabLeft(0) - xgramTabLeft(xgramDragIndex), max = xgramTabLeft(last) + xgramTabWidth(last) - xgramTabWidth(xgramDragIndex) - xgramTabLeft(xgramDragIndex);
    held.xgramShift = Math.max(min, Math.min(max, held.xgramShift));
    invalidate();
  }

  /** The held tab at {@code from} and the one next to it, {@code to}, change places; both stay where they are drawn. */
  private void xgramSwap (int from, int to) {
    final BarItem held = items[from], other = items[to];
    final float heldAt = xgramTabLeft(from) + held.xgramShift, otherAt = xgramTabLeft(to) + other.xgramShift;
    items[from] = other;
    items[to] = held;
    index = index == from ? to : index == to ? from : index;
    xgramDragIndex = to;
    if (xgramIndicator != null) {
      xgramIndicator.setValue(index);
    }
    xgramLabels = null; // measured by place
    xgramPlace();
    held.xgramShift = heldAt - xgramTabLeft(to);
    xgramSettle(other, otherAt - xgramTabLeft(from));
    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    if (callback != null) {
      callback.xgramOnTabMoved(from, to);
    }
  }

  /** From {@code shift} away to its place. */
  private void xgramSettle (BarItem item, float shift) {
    if (item.xgramShiftSpring == null) {
      item.xgramShiftSpring = new com.fahadali.xgram.appearance.XgramExpressive.Spring(com.fahadali.xgram.appearance.XgramExpressive.SPATIAL_FAST, shift, (s, value) -> {
        item.xgramShift = value;
        invalidate();
      }).setThreshold(.5f);
    }
    item.xgramShift = shift;
    item.xgramShiftSpring.setValue(shift);
    item.xgramShiftSpring.animateTo(0f);
  }

  private void xgramDrop () {
    final BarItem held = items[xgramDragIndex];
    xgramDragIndex = -1;
    xgramHeldTooltip = null; // it goes by itself
    xgramSettle(held, held.xgramShift);
    invalidate();
    if (xgramDragStarted && callback != null) {
      callback.xgramOnTabsArranged();
    }
    xgramDragStarted = false;
  }

  private boolean handleFling (boolean left) {
    if (items == null || items.length == 0 || overlayFactor != 0f) {
      return false;
    }
    int toIndex = left ? Math.max(0, index - 1) : Math.min(index + 1, items.length - 1);
    return toIndex != index && setSelectedIndex(toIndex);
  }

  @Override
  public boolean onFling (MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
    return Math.abs(velocityX) > Screen.dp(250, 1f) && handleFling(velocityX >= 0);
  }
}
