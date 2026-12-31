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

import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeDelegate;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.util.OptionDelegate;

/**
 * XGram: a setting with a few values, as a menu (a sheet or a compact popup, Appearance › Menus): a tap picks one, and the
 * one that is on now has a check at the end of its row.
 */
public final class XgramChoice {
  private XgramChoice () { }

  /**
   * @param current the index of the value that is on, or -1 (no check)
   * @param delegate gets the tapped value's index + 1 as its option id, the current one too
   */
  public static void show (@NonNull ViewController<?> c, @Nullable CharSequence info, @NonNull String[] titles, int current, @NonNull OptionDelegate delegate) {
    show(c, null, info, titles, current, delegate);
  }

  /** @param anchor what the list opens at as a popup, null: what was tapped. From a ⋮ menu its button: the tapped row is gone by then. */
  public static void show (@NonNull ViewController<?> c, @Nullable android.view.View anchor, @Nullable CharSequence info, @NonNull String[] titles, int current, @NonNull OptionDelegate delegate) {
    final ViewController.Options.Builder b = new ViewController.Options.Builder().info(info);
    final ThemeDelegate forcedTheme = c.xgramMoreMenuForcedTheme(); // over photos and videos: dark, as the ⋮ there
    for (int i = 0; i < titles.length; i++) {
      // Option ids: the index + 1 (0 is a separator's)
      final ViewController.OptionItem item = new ViewController.OptionItem.Builder().id(i + 1).name(titles[i]).build();
      if (i == current) {
        item.xgramTrailing = check(forcedTheme != null ? forcedTheme.getColor(ColorId.iconActive) : Theme.getColor(ColorId.iconActive));
      }
      b.item(item);
    }
    final ViewController.Options options = b.build();
    options.xgramAnchor = anchor;
    c.showOptions(options, delegate, forcedTheme);
  }

  /** Where {@code value} is in {@code values}, or -1. */
  public static int indexOf (@NonNull int[] values, int value) {
    for (int i = 0; i < values.length; i++) {
      if (values[i] == value) {
        return i;
      }
    }
    return -1;
  }

  /** The check at the end of the row that is on (OptionItem.xgramTrailing). */
  public static @Nullable Drawable check () {
    return check(Theme.getColor(ColorId.iconActive));
  }

  private static @Nullable Drawable check (int color) {
    final Drawable drawable = Drawables.get(R.drawable.baseline_check_24);
    if (drawable != null) {
      drawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
    }
    return drawable;
  }
}
