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
package com.fahadali.xgram.appearance;

import android.graphics.Outline;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.tool.Screen;

/**
 * Material's carousel for a sideways list of tiles: a tile that reaches the edge isn't cut off by it, it gets narrower and
 * keeps its round corners, down to a sliver that slides out. The list and its tiles stay as they are; only what shows of the
 * outer ones changes, so taps, scrolling and TalkBack are the list's own. Expressive design only.
 */
public final class XgramCarousel extends RecyclerView.OnScrollListener implements View.OnLayoutChangeListener, RecyclerView.OnChildAttachStateChangeListener {
  private static final float EDGE_DP = 8f, SLIVER_DP = 28f;

  private final RecyclerView list;
  private final float radius;

  private XgramCarousel (RecyclerView list, float radiusDp) {
    this.list = list;
    this.radius = Screen.dpf(radiusDp);
  }

  /** {@code radiusDp}: the tiles' own corners. */
  public static void attach (@NonNull RecyclerView list, float radiusDp) {
    if (!XgramExpressive.isEnabled()) {
      return;
    }
    final XgramCarousel carousel = new XgramCarousel(list, radiusDp);
    list.addOnScrollListener(carousel);
    list.addOnLayoutChangeListener(carousel);
    list.addOnChildAttachStateChangeListener(carousel);
  }

  @Override
  public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
    update();
  }

  @Override
  public void onLayoutChange (View v, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
    update();
  }

  @Override
  public void onChildViewAttachedToWindow (@NonNull View view) { }

  @Override
  public void onChildViewDetachedFromWindow (@NonNull View view) {
    if (view.getOutlineProvider() instanceof Mask) {
      view.setClipToOutline(false);
      view.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    }
  }

  private void update () {
    final int width = list.getWidth(), edge = Screen.dp(EDGE_DP);
    for (int i = 0; i < list.getChildCount(); i++) {
      final View tile = list.getChildAt(i);
      final int w = tile.getWidth(), most = Math.max(0, w - Screen.dp(SLIVER_DP));
      final int left = Math.min(most, Math.max(0, edge - tile.getLeft())), right = Math.min(most - left, Math.max(0, tile.getRight() - (width - edge)));
      final boolean isMasked = tile.getOutlineProvider() instanceof Mask;
      if (left <= 0 && right <= 0) {
        if (isMasked) {
          onChildViewDetachedFromWindow(tile);
        }
        continue;
      }
      final Mask mask = isMasked ? (Mask) tile.getOutlineProvider() : new Mask(radius);
      if (!isMasked) {
        tile.setOutlineProvider(mask);
        tile.setClipToOutline(true);
      }
      if (mask.left != left || mask.right != right) {
        mask.left = left;
        mask.right = right;
        tile.invalidateOutline();
      }
    }
  }

  private static final class Mask extends ViewOutlineProvider {
    private final float radius;
    /** What isn't shown of the tile at its sides, px. */
    int left, right;

    Mask (float radius) {
      this.radius = radius;
    }

    @Override
    public void getOutline (View view, Outline outline) {
      final int from = left, to = Math.max(from, view.getWidth() - right);
      outline.setRoundRect(from, 0, to, view.getHeight(), Math.min(radius, (to - from) / 2f));
    }
  }
}
