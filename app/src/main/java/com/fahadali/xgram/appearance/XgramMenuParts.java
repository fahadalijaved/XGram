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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * What makes a long menu short (Material 3 Expressive's menus, 1.5 and on): a row of icons at the top for what is used
 * most, and the rarely used rows folded under More, which opens in place. The menu's other rows are given as before;
 * these are not among them, except the More row itself ({@link #moreRowId}).
 */
public final class XgramMenuParts {
  public static final int[] NO_IDS = {};
  public static final String[] NO_TITLES = {};

  /** The icons at the top, with their names (TalkBack, and the tooltip on a long press). */
  public final int[] quickIds;
  public final String[] quickTitles;
  /** The row that folds {@link #foldIds} open and shut; 0: none. */
  public final int moreRowId;
  public final int[] foldIds;
  public final String[] foldTitles;
  /** The folded rows' icons; null: the ones the same options have elsewhere (XgramHeaderMenuIcons). */
  public final @Nullable int[] foldIcons;

  public XgramMenuParts (@NonNull int[] quickIds, @NonNull String[] quickTitles, int moreRowId, @NonNull int[] foldIds, @NonNull String[] foldTitles) {
    this(quickIds, quickTitles, moreRowId, foldIds, foldTitles, null);
  }

  public XgramMenuParts (@NonNull int[] quickIds, @NonNull String[] quickTitles, int moreRowId, @NonNull int[] foldIds, @NonNull String[] foldTitles, @Nullable int[] foldIcons) {
    this.quickIds = quickIds;
    this.quickTitles = quickTitles;
    this.moreRowId = foldIds.length > 0 ? moreRowId : 0;
    this.foldIds = foldIds;
    this.foldTitles = foldTitles;
    this.foldIcons = foldIcons;
  }

  public boolean isEmpty () {
    return quickIds.length == 0 && moreRowId == 0;
  }
}
