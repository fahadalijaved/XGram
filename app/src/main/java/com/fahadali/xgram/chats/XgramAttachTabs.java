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

import com.fahadali.xgram.XgramReorder;

import java.util.ArrayList;
import java.util.List;

/**
 * The tabs of the attach sheet in the user's order: hold one in the bar and drag it, or Settings › Message box and
 * sending › Attach menu tabs ({@link XgramListMenu#ATTACH}), the same list.
 */
public final class XgramAttachTabs {
  private XgramAttachTabs () { }

  /** By Telegram X's number of the tab (MediaLayout), in its order. */
  private static final String[] KEYS = {"contact", "file", "gallery", "location", "poll"};

  /** Telegram X's numbers of the tabs that ask for access to files. */
  public static final int FILE = 1, GALLERY = 2;

  /** The tab the attach sheet opens with: the one in the middle of the bar. */
  public static int start () {
    final int[] tabs = order(false);
    return tabs[tabs.length / 2];
  }

  /** The tabs' numbers from left to right. */
  public static int[] order (boolean rtl) {
    final int[] result = new int[KEYS.length];
    int n = 0;
    for (String key : XgramReorder.ordered(XgramListMenu.ATTACH.list, KEYS)) {
      for (int i = 0; i < KEYS.length; i++) {
        if (KEYS[i].equals(key)) {
          result[rtl ? KEYS.length - 1 - n : n] = i;
          n++;
        }
      }
    }
    return result;
  }

  public static void save (int[] tabs, boolean rtl) {
    final List<String> keys = new ArrayList<>(tabs.length);
    for (int i = 0; i < tabs.length; i++) {
      keys.add(KEYS[tabs[rtl ? tabs.length - 1 - i : i]]);
    }
    XgramReorder.save(XgramListMenu.ATTACH.list, keys);
  }
}
