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
package com.fahadali.xgram;

import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramSnackbar;
import com.fahadali.xgram.compose.XgramComposeController;
import com.fahadali.xgram.compose.XgramPage;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

/**
 * Tips now and then (Settings › Know XGram): a notice in the chat list with one thing worth knowing and Show me, which opens
 * the tour it is from. One every few days, each only once, none in the first days, none for a tour that was opened already.
 * With Expressive design, whose notices can have a button. Main thread only.
 */
public final class XgramTips {
  private XgramTips () { }

  private static final long EVERY_MS = 3L * 24L * 60L * 60L * 1000L;
  /** The chat list settles first (and whatever else it has to say comes before a tip). */
  private static final long DELAY_MS = 2500L;

  private static final String KEY_LAST = "xgram_tip_last", KEY_SEEN = "xgram_tip_seen";

  /** The tours (GuidePage) in the order their tips come, and the tips. The place in the list is stored: only add at the end. */
  private static final String[] TOURS = {"menus", "write", "ghost", "look", "chats", "later"};
  private static final @StringRes int[] TEXTS = {
    R.string.XgramTipMenus, R.string.XgramTipWrite, R.string.XgramTipGhost, R.string.XgramTipLook, R.string.XgramTipChats, R.string.XgramTipLater
  };

  private static int next () {
    final int seen = Settings.instance().pmc().getInt(KEY_SEEN, 0);
    for (int i = 0; i < TOURS.length; i++) {
      if ((seen & (1 << i)) == 0) {
        return i;
      }
    }
    return -1;
  }

  /** The tour was opened: its tip has nothing new to say. */
  public static void onTourOpened (@Nullable String tour) {
    for (int i = 0; i < TOURS.length; i++) {
      if (TOURS[i].equals(tour)) {
        setSeen(i);
      }
    }
  }

  private static void setSeen (int tip) {
    Settings.instance().pmc().putInt(KEY_SEEN, Settings.instance().pmc().getInt(KEY_SEEN, 0) | (1 << tip));
  }

  private static boolean isDue () {
    if (!XgramExpressive.isEnabled() || !XgramSettings.instance().tips() || next() == -1) {
      return false;
    }
    final long now = System.currentTimeMillis(), last = Settings.instance().pmc().getLong(KEY_LAST, 0L);
    if (last == 0L || last > now) { // the first time here, or the clock went back
      Settings.instance().pmc().putLong(KEY_LAST, now);
      return false;
    }
    return now - last >= EVERY_MS;
  }

  /** The chat list is in front. */
  public static void onChatList (@NonNull ViewController<?> main) {
    if (isDue()) {
      UI.post(() -> show(main), DELAY_MS);
    }
  }

  private static void show (ViewController<?> main) {
    if (main.isDestroyed() || !main.isFocused() || main.inSearchMode() || main.inSelectMode() || main.context().isActivityBusyWithSomething() ||
      main.context().isWindowPopupShowing() || main.context().isPasscodeShowing() ||
      XgramSnackbar.isShowing() || main.context().getDrawer() != null && main.context().getDrawer().isVisible() || !isDue()) {
      return; // another time
    }
    final int tip = next();
    if (XgramSnackbar.show(Lang.getString(TEXTS[tip]), Toast.LENGTH_LONG, R.drawable.baseline_lightbulb_24, Lang.getString(R.string.XgramGuideShow), () -> {
      if (!main.isDestroyed()) {
        main.navigateTo(XgramComposeController.about(main.context(), main.tdlib(), XgramPage.GUIDE_TOUR, TOURS[tip]));
      }
    })) {
      setSeen(tip);
      Settings.instance().pmc().putLong(KEY_LAST, System.currentTimeMillis());
    }
  }
}
