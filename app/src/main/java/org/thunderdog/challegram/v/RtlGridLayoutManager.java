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
 * File created on 27/10/2018
 */
package org.thunderdog.challegram.v;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.core.Lang;

public class RtlGridLayoutManager extends GridLayoutManager {
  private boolean alignOnly;

  public RtlGridLayoutManager (Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
    super(context, attrs, defStyleAttr, defStyleRes);
  }

  public RtlGridLayoutManager (Context context, int spanCount) {
    super(context, spanCount);
  }

  public RtlGridLayoutManager (Context context, int spanCount, int orientation, boolean reverseLayout) {
    super(context, spanCount, orientation, reverseLayout);
  }

  public RtlGridLayoutManager setAlignOnly (boolean alignOnly) {
    this.alignOnly = alignOnly;
    return this;
  }

  @Override
  protected final boolean isLayoutRTL () {
    return !alignOnly && Lang.rtl();
  }

  // XGram: rows outside the screen laid out too, while two fingers resize the grid (com.fahadali.xgram.layout.XgramGridPinch)

  private float xgramExtraSpace;

  /** {@code part} of the list's height above and below it. True when it changed: the list needs a layout. */
  public boolean xgramSetExtraSpace (float part) {
    if (xgramExtraSpace == part) {
      return false;
    }
    xgramExtraSpace = part;
    return true;
  }

  @Override
  protected void calculateExtraLayoutSpace (@NonNull RecyclerView.State state, @NonNull int[] extraLayoutSpace) {
    super.calculateExtraLayoutSpace(state, extraLayoutSpace);
    if (xgramExtraSpace > 0f) {
      final int extra = Math.round(getHeight() * xgramExtraSpace);
      extraLayoutSpace[0] = Math.max(extraLayoutSpace[0], extra);
      extraLayoutSpace[1] = Math.max(extraLayoutSpace[1], extra);
    }
  }

  private boolean isCanScrollVertically = true;
  private boolean isCanScrollHorizontally = true;

  public void setCanScrollVertically (boolean canScrollVertically) {
    isCanScrollVertically = canScrollVertically;
  }

  public void setCanScrollHorizontally (boolean canScrollHorizontally) {
    isCanScrollHorizontally = canScrollHorizontally;
  }

  @Override
  public boolean canScrollVertically () {
    return isCanScrollVertically && super.canScrollVertically();
  }

  @Override
  public boolean canScrollHorizontally () {
    return isCanScrollHorizontally && super.canScrollHorizontally();
  }
}
