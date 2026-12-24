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
package com.fahadali.xgram.chats;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramMenuParts;
import com.fahadali.xgram.appearance.XgramQuickRow;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;

import java.util.ArrayList;
import java.util.List;

/**
 * What is used most in the menu of a message, side by side above the other options: Reply, Share, Pin, Edit and Copy, in
 * the user's order (Message menu). The sheet has them as buttons with their names under the icons (XgramQuickRow), the
 * popup as icons.
 */
public final class XgramMessageQuick {
  private XgramMessageQuick () { }

  /** A row with a single button saves nothing: the options stay as they are then. */
  private static final int MIN_BUTTONS = 2;

  /** Whether the option goes in the row. {@code hasCopy}: the message has text to copy; without, its link is what there is to copy. */
  static boolean isButton (int id, boolean hasCopy) {
    return id == R.id.btn_messageReply || id == R.id.btn_messageShare || id == R.id.btn_messageEdit ||
      id == R.id.btn_messagePin || id == R.id.btn_messageUnpin || id == R.id.btn_messageCopy || id == R.id.btn_copyTranslation ||
      (id == R.id.btn_messageCopyLink && !hasCopy);
  }

  /** The options that go in the row, taken from a menu already filtered (XgramMessageMenu.filter); null: no row. */
  private static @Nullable List<ViewController.OptionItem> pick (@Nullable ViewController.OptionItem[] items) {
    if (items == null || !XgramMessageMenu.showsIcons()) {
      return null;
    }
    boolean hasCopy = false;
    for (ViewController.OptionItem item : items) {
      if (item != null && (item.id == R.id.btn_messageCopy || item.id == R.id.btn_copyTranslation)) {
        hasCopy = true;
        break;
      }
    }
    final List<ViewController.OptionItem> quick = new ArrayList<>(5);
    for (ViewController.OptionItem item : items) {
      if (item == null || item.icon == 0 || item.name == null) {
        continue;
      }
      final int id = item.id;
      if (isButton(id, hasCopy)) {
        quick.add(item);
      }
    }
    // Something must be left under the row
    return quick.size() >= MIN_BUTTONS && quick.size() < items.length ? quick : null;
  }

  /** The options as buttons: a name that fits under an icon in place of a long one (Unpin playlist, Copy translation). */
  private static ViewController.OptionItem[] asButtons (List<ViewController.OptionItem> quick) {
    final ViewController.OptionItem[] buttons = new ViewController.OptionItem[quick.size()];
    for (int i = 0; i < buttons.length; i++) {
      final ViewController.OptionItem item = quick.get(i);
      final int name = item.id == R.id.btn_messagePin ? R.string.Pin : item.id == R.id.btn_messageUnpin ? R.string.Unpin :
        item.id == R.id.btn_copyTranslation ? R.string.Copy : 0;
      buttons[i] = name != 0 ? new ViewController.OptionItem(item.id, org.thunderdog.challegram.core.Lang.getString(name), item.textColor, item.icon) : item;
    }
    return buttons;
  }

  private static ViewController.OptionItem[] without (ViewController.OptionItem[] items, List<ViewController.OptionItem> quick, @Nullable ViewController.OptionItem first) {
    final List<ViewController.OptionItem> rest = new ArrayList<>(items.length);
    if (first != null) {
      rest.add(first);
    }
    for (ViewController.OptionItem item : items) {
      if (!quick.contains(item)) {
        rest.add(item);
      }
    }
    return rest.toArray(new ViewController.OptionItem[0]);
  }

  /** The sheet's options with the row as the first of them ({@code R.id.btn_xgramMessageQuick}). */
  public static @Nullable ViewController.Options apply (@Nullable ViewController.Options options) {
    final List<ViewController.OptionItem> quick = options != null ? pick(options.items) : null;
    if (quick == null) {
      return options;
    }
    final ViewController.OptionItem row = new ViewController.OptionItem(R.id.btn_xgramMessageQuick, "", ViewController.OptionColor.NORMAL, 0);
    row.xgramQuick = asButtons(quick);
    final ViewController.Options result = new ViewController.Options(options.info, options.title, options.subtitle, without(options.items, quick, row), options.maxLineCount);
    result.xgramMore = options.xgramMore;
    result.xgramEditor = options.xgramEditor;
    return result;
  }

  /** {@link #apply} for the plain option sheet, which a message that takes no reactions gets (ViewController.showOptions). */
  public static @NonNull ViewController.Options applyPlain (@NonNull ViewController.Options options) {
    final List<ViewController.OptionItem> quick = pick(options.items);
    if (quick == null) {
      return options;
    }
    final ViewController.Options result = new ViewController.Options(options.info, options.title, options.subtitle, without(options.items, quick, null), options.maxLineCount);
    result.xgramQuick = asButtons(quick);
    result.xgramEditor = options.xgramEditor;
    return result;
  }

  /** The popup's card: its icons at the top ({@link #parts}) and the options left for its rows. */
  public static final class Popup {
    public final ViewController.OptionItem[] rows;
    public final @Nullable XgramMenuParts parts;

    Popup (ViewController.OptionItem[] rows, @Nullable XgramMenuParts parts) {
      this.rows = rows;
      this.parts = parts;
    }
  }

  public static @NonNull Popup popup (@NonNull ViewController.OptionItem[] items) {
    final List<ViewController.OptionItem> quick = pick(items);
    if (quick == null) {
      return new Popup(items, null);
    }
    return new Popup(without(items, quick, null), XgramQuickRow.parts(asButtons(quick)));
  }
}
