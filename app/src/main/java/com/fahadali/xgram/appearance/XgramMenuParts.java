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

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;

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
  /** Their icons; null: the ones the same options have elsewhere (XgramHeaderMenuIcons). */
  public final @Nullable int[] quickIcons;
  /** The row that folds {@link #foldIds} open and shut; 0: none. */
  public final int moreRowId;
  public final int[] foldIds;
  public final String[] foldTitles;
  /** The folded rows' icons; null: the ones the same options have elsewhere (XgramHeaderMenuIcons). */
  public final @Nullable int[] foldIcons;
  /** Holding an option arranges the menu where it is (XgramMenuEditor); null: it can't be. */
  public @Nullable XgramMenuEditor.Model editor;

  public XgramMenuParts (@NonNull int[] quickIds, @NonNull String[] quickTitles, int moreRowId, @NonNull int[] foldIds, @NonNull String[] foldTitles) {
    this(quickIds, quickTitles, moreRowId, foldIds, foldTitles, null);
  }

  public XgramMenuParts (@NonNull int[] quickIds, @NonNull String[] quickTitles, int moreRowId, @NonNull int[] foldIds, @NonNull String[] foldTitles, @Nullable int[] foldIcons) {
    this(quickIds, quickTitles, null, moreRowId, foldIds, foldTitles, foldIcons);
  }

  /** Icons at the top only. */
  public XgramMenuParts (@NonNull int[] quickIds, @NonNull String[] quickTitles, @NonNull int[] quickIcons) {
    this(quickIds, quickTitles, quickIcons, 0, NO_IDS, NO_TITLES, null);
  }

  private XgramMenuParts (int[] quickIds, String[] quickTitles, @Nullable int[] quickIcons, int moreRowId, int[] foldIds, String[] foldTitles, @Nullable int[] foldIcons) {
    this.quickIds = quickIds;
    this.quickTitles = quickTitles;
    this.quickIcons = quickIcons;
    this.moreRowId = foldIds.length > 0 ? moreRowId : 0;
    this.foldIds = foldIds;
    this.foldTitles = foldTitles;
    this.foldIcons = foldIcons;
  }

  public boolean isEmpty () {
    return quickIds.length == 0 && moreRowId == 0;
  }

  /** A ⋮ menu put in order by {@link #arrange}. */
  public static final class Menu {
    public final int[] ids, icons;
    public final String[] titles;
    public final @Nullable XgramMenuParts parts;

    public Menu (int[] ids, String[] titles, @Nullable int[] icons, @Nullable XgramMenuParts parts) {
      this.ids = ids;
      this.titles = titles;
      this.icons = icons;
      this.parts = parts;
    }
  }

  /** Longer than this, a menu's rarely used rows go under More. */
  private static final int MAX_ROWS = 8;
  /** Fewer than this many of them stay where they are: a fold around two rows saves one. */
  private static final int MIN_FOLD = 3;

  /** What is used once for a chat or a person, if ever: under More when the menu is long. */
  public static boolean isRare (int id) {
    return id == R.id.btn_xgramAddToFolder || id == R.id.btn_xgramAutoTranslate || id == R.id.btn_xgramChatWallpaperReset ||
      id == R.id.btn_xgramSuggestBirthday || id == R.id.btn_xgramLocalTimeSet || id == R.id.btn_xgramDisableSharing ||
      id == R.id.btn_xgramEnableSharing || id == R.id.btn_setPasscode || id == R.id.more_btn_privacy || id == R.id.btn_xgramExportChat ||
      id == R.id.btn_xgramAddToHomeScreen || id == R.id.btn_newSecretChat || id == R.id.more_btn_clearCache || id == R.id.more_btn_viewStats ||
      id == R.id.btn_enabledReactions || id == R.id.btn_recentActions || id == R.id.btn_xgramBulkUnban || id == R.id.btn_xgramBoost ||
      id == R.id.btn_xgramSettingsClassic || id == R.id.btn_xgramHideChat || id == R.id.more_btn_xgramLaterSnooze;
  }

  /**
   * A ⋮ menu as Material 3 Expressive has long ones, for the menus that have no order of the user's (a chat's has):
   * what deletes, blocks or leaves goes last (a group of its own then), and with more than {@link #MAX_ROWS} rows the
   * rarely used ones fold under More. The rest keeps its order.
   */
  @NonNull
  public static Menu arrange (@NonNull int[] ids, @NonNull String[] titles, @Nullable int[] icons) {
    return arrange(ids, titles, icons, null);
  }

  /** {@link #arrange(int[], String[], int[])} for a menu the user can arrange ({@code menu}): their order, without what they hid, and More as they filled it. */
  @NonNull
  public static Menu arrange (@NonNull int[] ids, @NonNull String[] titles, @Nullable int[] icons, @Nullable com.fahadali.xgram.chats.XgramListMenu menu) {
    if (menu != null) {
      final java.util.List<Integer> shown = menu.shown(ids);
      final int[] shownIds = new int[shown.size()], shownIcons = icons != null ? new int[shown.size()] : null;
      final String[] shownTitles = new String[shown.size()];
      for (int i = 0; i < shownIds.length; i++) {
        final int at = shown.get(i);
        shownIds[i] = ids[at];
        shownTitles[i] = titles[at];
        if (shownIcons != null) {
          shownIcons[i] = icons[at];
        }
      }
      ids = shownIds;
      titles = shownTitles;
      icons = shownIcons;
    }
    final int count = ids.length;
    final boolean[] last = new boolean[count], folded = new boolean[count];
    final boolean ownOrder = menu != null && menu.hasOrder();
    int rare = 0, chosen = 0;
    boolean atEnd = true;
    for (int i = count - 1; i >= 0; i--) {
      final String key = menu != null ? menu.keyOf(ids[i]) : null;
      if (key != null && menu.isUnderMore(key)) {
        folded[i] = true;
        chosen++;
        continue;
      }
      // In the user's own order only what already is at the end counts as the end
      last[i] = XgramExpressive.isEnabled() && XgramHeaderMenuIcons.isDestructive(ids[i], titles[i]) && (!ownOrder || atEnd);
      atEnd = atEnd && last[i];
      if (!last[i] && isRare(ids[i]) && !(key != null && menu.isInMenu(key))) {
        folded[i] = true;
        rare++;
      }
    }
    final boolean shortMenus = com.fahadali.xgram.XgramSettings.instance().shortMenus();
    if (chosen > 0 && count <= MAX_ROWS) {
      // Short enough: only what the user put under More goes there
      for (int i = 0; i < count; i++) {
        final String key = menu.keyOf(ids[i]);
        folded[i] = folded[i] && key != null && menu.isUnderMore(key);
      }
      rare = 0;
    }
    rare += chosen;
    // One row alone under More saves nothing, also when the user put it there (as in a chat's own menu)
    final boolean fold = shortMenus && (chosen > 0 ? rare > 1 && rare < count : count > MAX_ROWS && rare >= MIN_FOLD);
    final int rows = fold ? count - rare + 1 : count;
    final int[] outIds = new int[rows], outIcons = icons != null ? new int[rows] : null;
    final String[] outTitles = new String[rows];
    final int[] foldIds = new int[fold ? rare : 0], foldIcons = icons != null ? new int[fold ? rare : 0] : null;
    final String[] foldTitles = new String[fold ? rare : 0];
    int n = 0, f = 0;
    for (int pass = 0; pass < 2; pass++) {
      for (int i = 0; i < count; i++) {
        if (last[i] != (pass == 1)) {
          continue;
        }
        if (fold && folded[i]) {
          foldIds[f] = ids[i];
          foldTitles[f] = titles[i];
          if (foldIcons != null) {
            foldIcons[f] = icons[i] != 0 ? icons[i] : XgramHeaderMenuIcons.icon(ids[i], titles[i]);
          }
          f++;
          continue;
        }
        outIds[n] = ids[i];
        outTitles[n] = titles[i];
        if (outIcons != null) {
          outIcons[n] = icons[i];
        }
        n++;
      }
      if (pass == 0 && fold) {
        outIds[n] = R.id.btn_xgramChatMenuMore;
        outTitles[n] = Lang.getString(R.string.XgramChatMenuMoreItem);
        n++;
      }
    }
    return new Menu(outIds, outTitles, outIcons, fold ? new XgramMenuParts(NO_IDS, NO_TITLES, R.id.btn_xgramChatMenuMore, foldIds, foldTitles, foldIcons) : null);
  }
}
