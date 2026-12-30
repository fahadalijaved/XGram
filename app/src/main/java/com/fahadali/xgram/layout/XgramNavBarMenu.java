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
package com.fahadali.xgram.layout;

import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.XgramReorder;
import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.activity.XgramActivity;
import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMenuEditor;
import com.fahadali.xgram.compose.XgramComposeController;
import com.fahadali.xgram.compose.XgramPage;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.MenuMoreWrap;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.lambda.RunnableBool;

/**
 * XGram: holding Settings in the bottom bar opens the bar's own menu there: Arrange tabs, search at the left or the right
 * end, the photo in the bar or beside it, Glide, the colors and what scrolling does to it. As every menu of the bar it opens under the finger, which slides on onto a row and lets go there
 * ({@link XgramSlideMenu}). Arrange tabs turns the menu into its editor ({@link XgramMenuEditor}) above the bar, and the bar
 * shows every change at once. The same settings as Chat list › Navigation bar has; in the classic design the bar has only
 * its tabs to arrange.
 */
final class XgramNavBarMenu {
  private XgramNavBarMenu () { }

  /**
   * Whether holding {@code dest} opens the menu: Settings, or while it is no tab, each tab that has no menu of its own (the
   * toolbar's Feed has one, and never asks here). With only Chats and Profile the bar's settings page is left.
   */
  static boolean opensFrom (int dest, boolean hasSettings) {
    return dest == XgramNavRail.DEST_SETTINGS ||
      !hasSettings && dest != XgramNavRail.DEST_CHATS && dest != XgramNavToolbar.DEST_PROFILE;
  }

  /**
   * {@code c}: the screen in front; {@code bar}: what the editor stays clear of; {@code onArranging}: whether the tabs are
   * being arranged. Null: it can't open now.
   */
  @Nullable
  static PopupLayout show (@NonNull BaseActivity activity, @NonNull ViewController<?> c, @NonNull View bar, @Nullable RunnableBool onArranging) {
    final XgramSettings settings = XgramSettings.instance();
    final ViewController.Options.Builder b = new ViewController.Options.Builder();
    b.item(row(R.id.btn_xgramNavArrange, R.string.XgramNavArrange, R.drawable.baseline_drag_handle_24, false));
    b.item(ViewController.OptionItem.SEPARATOR);
    final int search = settings.navSearch(); // a tap on the one that is on turns it off
    b.item(row(R.id.btn_xgramNavSearchLeft, searchName(R.string.XgramNavSearchLeft), R.drawable.baseline_search_24, search == XgramSettings.NAV_SEARCH_LEFT));
    b.item(row(R.id.btn_xgramNavSearchRight, searchName(R.string.XgramNavSearchRight), R.drawable.baseline_search_24, search == XgramSettings.NAV_SEARCH_RIGHT));
    if (XgramExpressive.isEnabled()) {
      b.item(ViewController.OptionItem.SEPARATOR);
      b.item(row(R.id.btn_xgramNavBarProfile, R.string.XgramNavPhotoBeside, R.drawable.baseline_account_circle_24, XgramNavToolbar.profilePlace() == XgramSettings.NAV_PROFILE_BUTTON));
      b.item(row(R.id.btn_xgramNavGlide, R.string.XgramNavGlideHold, R.drawable.baseline_gesture_24, settings.navGlide()));
      b.item(row(R.id.btn_xgramNavBarStyle, R.string.XgramNavVibrant, R.drawable.baseline_palette_24, settings.navStyle() == XgramSettings.NAV_STYLE_VIBRANT));
      b.item(ViewController.OptionItem.SEPARATOR);
      final int scroll = settings.navScroll();
      b.item(row(R.id.btn_xgramNavScrollHide, R.string.XgramNavScrollHides, 0, scroll == XgramSettings.NAV_SCROLL_HIDE));
      b.item(row(R.id.btn_xgramNavScrollShrink, R.string.XgramNavScrollShrinks, 0, scroll == XgramSettings.NAV_SCROLL_SHRINK));
      b.item(row(R.id.btn_xgramNavScrollCollapse, R.string.XgramNavScrollCollapses, 0, scroll == XgramSettings.NAV_SCROLL_COLLAPSE));
    }
    b.item(ViewController.OptionItem.SEPARATOR);
    b.item(row(R.id.btn_xgramBottomNav, R.string.XgramNavBarSettings, R.drawable.baseline_settings_24, false));
    final ViewController.Options options = b.build();
    final XgramMenuEditor.Model tabs = new Tabs(activity, bar, onArranging);
    options.xgramEditor = tabs; // holding a row, as in the other menus
    return c.showOptions(options, (itemView, id) -> {
      if (id == R.id.btn_xgramNavArrange) {
        final MenuMoreWrap card = Views.findAncestor(itemView, MenuMoreWrap.class, false);
        if (card != null) {
          return !XgramMenuEditor.open(card, XgramExpressive.isEnabled() ? Screen.dp(MenuMoreWrap.PADDING) : 0, false, XgramMenuEditor.DIM_NONE, tabs); // it takes the card's place and closes it
        }
        XgramMenuEditor.open(bar, 0, false, XgramMenuEditor.DIM_NONE, tabs); // a sheet slides away, the editor comes out of the bar
        return true;
      }
      if (id == R.id.btn_xgramNavSearchLeft || id == R.id.btn_xgramNavSearchRight) {
        final int place = id == R.id.btn_xgramNavSearchLeft ? XgramSettings.NAV_SEARCH_LEFT : XgramSettings.NAV_SEARCH_RIGHT;
        XgramNavToolbar.setSearchPlace(settings.navSearch() == place ? XgramSettings.NAV_SEARCH_OFF : place);
      } else if (id == R.id.btn_xgramNavBarProfile) {
        // Out of the bar, or back into it (also when it was hidden: it comes back beside the bar)
        XgramNavToolbar.setProfilePlace(XgramNavToolbar.profilePlace() == XgramSettings.NAV_PROFILE_BUTTON ? XgramSettings.NAV_PROFILE_TAB : XgramSettings.NAV_PROFILE_BUTTON);
      } else if (id == R.id.btn_xgramNavGlide) {
        settings.setNavGlide(!settings.navGlide());
      } else if (id == R.id.btn_xgramNavBarStyle) {
        settings.setNavStyle(settings.navStyle() == XgramSettings.NAV_STYLE_VIBRANT ? XgramSettings.NAV_STYLE_STANDARD : XgramSettings.NAV_STYLE_VIBRANT);
      } else if (id == R.id.btn_xgramNavScrollHide) {
        settings.setNavScroll(XgramSettings.NAV_SCROLL_HIDE);
      } else if (id == R.id.btn_xgramNavScrollShrink) {
        settings.setNavScroll(XgramSettings.NAV_SCROLL_SHRINK);
      } else if (id == R.id.btn_xgramNavScrollCollapse) {
        settings.setNavScroll(XgramSettings.NAV_SCROLL_COLLAPSE);
      } else if (id == R.id.btn_xgramBottomNav) {
        if (!c.isDestroyed()) {
          c.navigateTo(XgramComposeController.create(activity, c.tdlib(), XgramPage.NAV_BAR));
        }
        return true;
      }
      update(activity);
      return true;
    });
  }

  /** "Search button · Left" */
  private static String searchName (@StringRes int side) {
    return Lang.getString(R.string.XgramNavSearch) + " · " + Lang.getString(side);
  }

  private static ViewController.OptionItem row (int id, @StringRes int name, @DrawableRes int icon, boolean isOn) {
    return row(id, Lang.getString(name), icon, isOn);
  }

  private static ViewController.OptionItem row (int id, String name, @DrawableRes int icon, boolean isOn) {
    final ViewController.OptionItem item = new ViewController.OptionItem(id, name, ViewController.OptionColor.NORMAL, icon);
    if (isOn) {
      item.xgramTrailing = XgramChoice.check();
    }
    return item;
  }

  private static void update (BaseActivity activity) {
    final XgramTwoPane panes = activity.xgramTwoPane();
    if (panes != null) {
      panes.update();
    }
  }

  /** The bar's tabs as the editor's options: in the bar, or hidden. */
  private static final class Tabs implements XgramMenuEditor.Model {
    private final BaseActivity activity;
    private final View bar;
    private final @Nullable RunnableBool onArranging;

    Tabs (BaseActivity activity, View bar, @Nullable RunnableBool onArranging) {
      this.activity = activity;
      this.bar = bar;
      this.onArranging = onArranging;
    }

    @Override
    public void onArranging (boolean isArranging) {
      if (onArranging != null) {
        onArranging.runWithBool(isArranging);
      }
    }

    @Override
    public View beside () {
      return bar;
    }

    @Override
    public int title () {
      return R.string.XgramNavArrange;
    }

    @Override
    public int partName (int place) {
      return place == XgramMenuEditor.IN_MENU ? R.string.XgramNavBarProfileTab : 0; // "In the bar"
    }

    @Override
    public int resetName (boolean again) {
      return again ? R.string.XgramNavResetTabsAgain : R.string.XgramNavResetTabs;
    }

    @Override
    public int emptyHint (int place) {
      return R.string.XgramNavArrangeEmpty;
    }

    @Override
    public boolean hasMore () {
      return false;
    }

    @NonNull
    @Override
    public List<XgramMenuEditor.Item> items () {
      final XgramSettings settings = XgramSettings.instance();
      final boolean m3 = XgramExpressive.isEnabled();
      final int[] shown = m3 ? XgramNavToolbar.tabDests() : XgramNavBar.classicDestinations();
      final List<XgramMenuEditor.Item> items = new ArrayList<>();
      for (String key : XgramNavToolbar.orderedKeys()) {
        final int dest = XgramNavToolbar.destOf(key);
        if (dest == XgramNavToolbar.DEST_ACTIVITY && !XgramActivity.isOn()) {
          continue;
        }
        if (dest == XgramNavToolbar.DEST_PROFILE && (!m3 || XgramNavToolbar.profilePlace() == XgramSettings.NAV_PROFILE_BUTTON)) {
          continue; // the classic bar has no photo; beside the bar it is no tab
        }
        items.add(new XgramMenuEditor.Item(key, XgramNavToolbar.tabTitle(key), XgramNavToolbar.tabIcon(key), XgramMenuEditor.IN_MENU,
          XgramChoice.indexOf(shown, dest) != -1 ? XgramMenuEditor.IN_MENU : XgramMenuEditor.HIDDEN, false, dest != XgramNavToolbar.DEST_CHATS));
      }
      return items;
    }

    @Override
    public int refusal (@NonNull XgramMenuEditor.Item item, int place, @NonNull List<XgramMenuEditor.Item> items) {
      if (place == item.place) {
        return 0;
      }
      int count = 0;
      for (XgramMenuEditor.Item other : items) {
        if (other.place != XgramMenuEditor.HIDDEN) {
          count++;
        }
      }
      if (place == XgramMenuEditor.HIDDEN) {
        return count <= XgramNavToolbar.MIN_TABS ? R.string.XgramNavBarMin : 0;
      }
      return count < XgramNavToolbar.maxTabs() ? 0 : XgramNavToolbar.maxTabs() < XgramNavToolbar.MAX_TABS ? R.string.XgramNavBarMaxSearch : R.string.XgramNavBarMax;
    }

    @Override
    public void save (@NonNull List<XgramMenuEditor.Item> items) {
      final XgramSettings settings = XgramSettings.instance();
      for (XgramMenuEditor.Item item : items) {
        final int dest = XgramNavToolbar.destOf(item.key);
        final boolean on = item.place != XgramMenuEditor.HIDDEN;
        if (dest == XgramNavToolbar.DEST_CHATS) {
          continue;
        }
        if (dest == XgramNavToolbar.DEST_PROFILE) {
          if (on != (XgramNavToolbar.profilePlace() == XgramSettings.NAV_PROFILE_TAB)) {
            settings.setNavProfile(on ? XgramSettings.NAV_PROFILE_TAB : XgramSettings.NAV_PROFILE_OFF);
          }
        } else if (on != ((settings.navTabs() & (1 << dest)) != 0)) {
          settings.setNavTabOn(dest, on);
        }
      }
      XgramMenuEditor.saveOrder(XgramReorder.NAV_BAR, XgramNavToolbar.orderedKeys(), XgramNavToolbar.DEFAULT_ORDER, items);
      update(activity);
    }

    /** The tabs only: Glide, the colors and scrolling are the menu's. */
    @Override
    public void reset () {
      final XgramSettings settings = XgramSettings.instance();
      XgramReorder.reset(XgramReorder.NAV_BAR);
      for (String key : XgramNavToolbar.DEFAULT_ORDER) {
        final int dest = XgramNavToolbar.destOf(key);
        if (dest != XgramNavToolbar.DEST_CHATS && dest != XgramNavToolbar.DEST_PROFILE) {
          settings.setNavTabOn(dest, (XgramSettings.NAV_TABS_DEFAULT & (1 << dest)) != 0);
        }
      }
      if (XgramExpressive.isEnabled() && settings.navProfile() == XgramSettings.NAV_PROFILE_OFF) {
        settings.setNavProfile(XgramSettings.NAV_PROFILE_TAB); // beside the bar it is no tab: that stays
      }
      update(activity);
    }

    @Override
    public void reopen () { } // the bar is there
  }
}
