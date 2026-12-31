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

import android.content.Context;
import android.view.View;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Settings → XGram → Chat list → Side menu: which items the drawer shows (exteraGram custom drawer), and in what order. */
public final class XgramDrawerItemsController extends RecyclerViewController<Void> implements View.OnClickListener {
  // Telegram X's order. Settings can't be hidden, only moved; Night mode, Expressive design and Ghost mode sit below the line.
  // XGram: public for the Compose Side menu page (xgram-m3e)
  // XGram: Activity first (com.fahadali.xgram.activity); an order saved before it existed keeps it there (no rank)
  public static final String[] KEYS = {"activity", "story", "contacts", "hub", "calls", "saved", "bookmarks", "later", "drafts", "feed", "saved_by_chat", "downloads", "all_accounts", "live", "screenshot", "settings", "invite", "proxy", "help"};
  public static final int[] NAMES = {R.string.XgramActivity, R.string.XgramStoryPostItem, R.string.Contacts, R.string.XgramHub, R.string.Calls, R.string.SavedMessages, R.string.XgramBookmarks, R.string.XgramLater, R.string.XgramDrafts, R.string.XgramFeed, R.string.XgramSavedByChat, R.string.XgramTransfers, R.string.XgramAllAccounts, R.string.XgramR6B7LiveLocations, R.string.XgramShot, R.string.Settings, R.string.InviteFriends, R.string.Proxy, R.string.Help};
  public static final String[] TOGGLE_KEYS = {"night", "expressive", "frosted", "ghost", "holiday"};
  public static final int[] TOGGLE_NAMES = {R.string.NightMode, R.string.XgramExpressive, R.string.XgramFrostedBars, R.string.XgramGhostMode, R.string.XgramHoliday};
  public static final String KEY_SETTINGS = "settings";
  /** The Expressive design switch: only on Android 13 or newer (XgramExpressive.isAvailable), like the option itself. */
  public static final String KEY_EXPRESSIVE = "expressive";
  public static final String KEY_GHOST = "ghost";
  /** The Frosted bars switch (Appearance): Expressive design only. */
  public static final String KEY_FROSTED = "frosted";
  /** The Holiday look switch (XgramFestive): only from 1 December to 7 January. */
  public static final String KEY_HOLIDAY = "holiday";

  /** Whether the side menu can show this item on this device; the settings lists leave out the others. */
  public static boolean isAvailable (String key) {
    if (KEY_HOLIDAY.equals(key)) {
      return com.fahadali.xgram.appearance.XgramFestive.isSeason();
    }
    if (KEY_FROSTED.equals(key)) {
      return com.fahadali.xgram.appearance.XgramFrost.isAvailable();
    }
    return !KEY_EXPRESSIVE.equals(key) || com.fahadali.xgram.appearance.XgramExpressive.isAvailable();
  }

  /**
   * Ghost mode is a button in the side menu's header (its page: In the side menu, At the top), not a switch in its list. The navigation
   * rail has no such header: its switch stays.
   */
  public static boolean ghostAtTop () {
    final XgramSettings settings = XgramSettings.instance();
    return settings.drawerGhostTop() && !settings.drawerItemHidden(KEY_GHOST);
  }

  /** Ghost mode in the side menu, a choice on its own page: {@link #GHOST_PLACES}. */
  public static final int GHOST_TOP = 0, GHOST_LIST = 1, GHOST_HIDDEN = 2;
  public static final int[] GHOST_PLACES = {R.string.XgramGhostPlaceTop, R.string.XgramGhostPlaceList, R.string.XgramMenuEditHidden};

  public static int ghostPlace () {
    final XgramSettings settings = XgramSettings.instance();
    return settings.drawerItemHidden(KEY_GHOST) ? GHOST_HIDDEN : settings.drawerGhostTop() ? GHOST_TOP : GHOST_LIST;
  }

  public static void setGhostPlace (org.thunderdog.challegram.BaseActivity context, int place) {
    final XgramSettings settings = XgramSettings.instance();
    settings.setDrawerItemHidden(KEY_GHOST, place == GHOST_HIDDEN);
    if (place != GHOST_HIDDEN) {
      settings.setDrawerGhostTop(place == GHOST_TOP);
    }
    updateDrawer(context);
  }

  /** The switches below the side menu's line: they move only among themselves. */
  public static boolean isToggleKey (@Nullable String key) {
    for (String toggleKey : TOGGLE_KEYS) {
      if (toggleKey.equals(key)) {
        return true;
      }
    }
    return false;
  }

  /** The stored key of a side menu item, in the drawer itself or on this screen; null for anything else. */
  @Nullable
  public static String keyOf (ListItem item) {
    int id = item.getId();
    if (id == R.id.btn_xgramDrawerItem) {
      return item.getData() instanceof String ? (String) item.getData() : null;
    } else if (id == R.id.btn_xgramActivity) {
      return "activity";
    } else if (id == R.id.btn_xgramPostStory) {
      return "story"; // XGram: post a story
    } else if (id == R.id.btn_contacts) {
      return "contacts";
    } else if (id == R.id.btn_xgramHub) {
      return "hub";
    } else if (id == R.id.btn_calls) {
      return "calls";
    } else if (id == R.id.btn_savedMessages) {
      return "saved";
    } else if (id == R.id.btn_xgramBookmarks) {
      return "bookmarks";
    } else if (id == R.id.btn_xgramLater) {
      return "later"; // XGram Later
    } else if (id == R.id.btn_xgramDrafts) {
      return "drafts"; // XGram: drafts and scheduled messages
    } else if (id == R.id.btn_xgramFeed) {
      return "feed"; // XGram Feed
    } else if (id == R.id.btn_xgramSavedByChat) {
      return "saved_by_chat";
    } else if (id == R.id.btn_xgramDownloads) {
      return "downloads";
    } else if (id == R.id.btn_xgramAllAccounts) {
      return "all_accounts";
    } else if (id == R.id.btn_xgramLivePeople) {
      return "live";
    } else if (id == R.id.btn_xgramScreenshot) {
      return "screenshot";
    } else if (id == R.id.btn_settings) {
      return KEY_SETTINGS;
    } else if (id == R.id.btn_invite) {
      return "invite";
    } else if (id == R.id.btn_proxy) {
      return "proxy";
    } else if (id == R.id.btn_help) {
      return "help";
    } else if (id == R.id.btn_night) {
      return "night";
    } else if (id == R.id.btn_xgramExpressive) {
      return KEY_EXPRESSIVE;
    } else if (id == R.id.btn_xgramFrostedBars) {
      return KEY_FROSTED;
    } else if (id == R.id.btn_xgramGhostMode) {
      return "ghost";
    } else if (id == R.id.btn_xgramHoliday) {
      return KEY_HOLIDAY;
    }
    return null;
  }

  /** The icons of {@link #KEYS} and {@link #TOGGLE_KEYS} in the side menu. */
  public static @androidx.annotation.DrawableRes int iconOf (String key) { // public: also for the picture on the Side menu page
    final boolean m3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    switch (key) {
      case "activity": return m3 ? R.drawable.outline_notifications_24 : R.drawable.baseline_notifications_24;
      case "story": return R.drawable.baseline_camera_alt_24;
      case "contacts": return R.drawable.baseline_perm_contact_calendar_24;
      case "hub": return R.drawable.baseline_stars_24;
      case "calls": return R.drawable.baseline_call_24;
      case "saved": return com.fahadali.xgram.xdrive.XDrive.icon(R.drawable.baseline_bookmark_24);
      case "bookmarks": return m3 ? R.drawable.baseline_star_border_24 : R.drawable.baseline_star_24;
      case "later": return R.drawable.baseline_watch_later_24;
      case "drafts": return R.drawable.baseline_edit_24;
      case "feed": return R.drawable.baseline_article_24;
      case "saved_by_chat": return R.drawable.baseline_forum_24;
      case "downloads": return R.drawable.baseline_file_download_24;
      case "all_accounts": return R.drawable.xgram_all_accounts_24;
      case "live": return R.drawable.baseline_location_on_24;
      case "screenshot": return R.drawable.xgram_r6_b8_screenshot_24;
      case KEY_SETTINGS: return R.drawable.baseline_settings_24;
      case "invite": return R.drawable.baseline_person_add_24;
      case "proxy": return R.drawable.baseline_security_24;
      case "help": return R.drawable.baseline_help_24;
      case "night": return R.drawable.baseline_brightness_2_24;
      case KEY_EXPRESSIVE: return R.drawable.baseline_palette_24;
      case KEY_FROSTED: return R.drawable.baseline_layers_24;
      case "ghost": return R.drawable.baseline_ghost_24;
      case KEY_HOLIDAY: return R.drawable.baseline_party_popper_24;
      default: return 0;
    }
  }

  /** Whether the side menu would show it now, were it not hidden: not what another setting turned off. */
  public static boolean showsNow (String key) {
    switch (key) {
      case "activity": return com.fahadali.xgram.activity.XgramActivity.isOn();
      case "story": return XgramSettings.instance().showStories();
      case "calls": return org.thunderdog.challegram.unsorted.Settings.instance().chatFoldersEnabled();
      case "proxy": return org.thunderdog.challegram.unsorted.Settings.instance().getAvailableProxyCount() > 0;
      case "all_accounts": return com.fahadali.xgram.chats.XgramAllAccountsController.isAvailable();
      case "live": return com.fahadali.xgram.chats.XgramLivePeople.isAnyone(org.thunderdog.challegram.telegram.TdlibManager.instance().currentNoWakeup());
      default: return isAvailable(key);
    }
  }

  /**
   * Holding an item of the side menu (or of the unfolded navigation rail) arranges it there (XgramMenuEditor), with the
   * same list as this page.
   */
  public static com.fahadali.xgram.appearance.XgramMenuEditor.Model editor (org.thunderdog.challegram.BaseActivity context, @Nullable Runnable reopen) {
    return new com.fahadali.xgram.appearance.XgramMenuEditor.Model() {
      @androidx.annotation.NonNull
      @Override
      public List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items () {
        final List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items = new ArrayList<>();
        add(items, KEYS, NAMES, com.fahadali.xgram.appearance.XgramMenuEditor.IN_MENU);
        add(items, TOGGLE_KEYS, TOGGLE_NAMES, com.fahadali.xgram.appearance.XgramMenuEditor.SWITCHES);
        return items;
      }

      private void add (List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items, String[] keys, int[] names, int home) {
        for (String key : XgramReorder.ordered(XgramReorder.DRAWER, keys)) {
          for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(key) && showsNow(key)) {
              final com.fahadali.xgram.appearance.XgramMenuEditor.Item item = new com.fahadali.xgram.appearance.XgramMenuEditor.Item(key, Lang.getString(names[i]), iconOf(key), home,
                !KEY_SETTINGS.equals(key) && XgramSettings.instance().drawerItemHidden(key) ? com.fahadali.xgram.appearance.XgramMenuEditor.HIDDEN : home,
                false, !KEY_SETTINGS.equals(key));
              if (KEY_GHOST.equals(key) && reopen == null) { // the rail has no header to put it in
                item.setChoices(XgramSettings.instance().drawerGhostTop() ? GHOST_TOP : GHOST_LIST, Lang.getString(GHOST_PLACES[GHOST_TOP]), Lang.getString(GHOST_PLACES[GHOST_LIST]));
              }
              items.add(item);
            }
          }
        }
      }

      @Override
      public boolean hasMore () {
        return false;
      }

      @Override
      public boolean hasSwitches () {
        return true;
      }

      @Override
      public void save (@androidx.annotation.NonNull List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items) {
        for (com.fahadali.xgram.appearance.XgramMenuEditor.Item item : items) {
          final boolean hide = item.place == com.fahadali.xgram.appearance.XgramMenuEditor.HIDDEN;
          if (item.canHide && hide != XgramSettings.instance().drawerItemHidden(item.key)) {
            XgramSettings.instance().setDrawerItemHidden(item.key, hide);
          }
          if (item.hasChoices()) {
            XgramSettings.instance().setDrawerGhostTop(item.choice == GHOST_TOP);
          }
        }
        final List<String> full = new ArrayList<>(XgramReorder.ordered(XgramReorder.DRAWER, KEYS));
        full.addAll(XgramReorder.ordered(XgramReorder.DRAWER, TOGGLE_KEYS));
        final String[] defaultKeys = new String[KEYS.length + TOGGLE_KEYS.length];
        System.arraycopy(KEYS, 0, defaultKeys, 0, KEYS.length);
        System.arraycopy(TOGGLE_KEYS, 0, defaultKeys, KEYS.length, TOGGLE_KEYS.length);
        com.fahadali.xgram.appearance.XgramMenuEditor.saveOrder(XgramReorder.DRAWER, full, defaultKeys, items);
        updateDrawer(context);
      }

      @Override
      public void reset () {
        XgramReorder.reset(XgramReorder.DRAWER);
        for (String[] keys : new String[][] {KEYS, TOGGLE_KEYS}) {
          for (String key : keys) {
            XgramSettings.instance().setDrawerItemHidden(key, false);
          }
        }
        if (reopen == null) {
          XgramSettings.instance().setDrawerGhostTop(true);
        }
        updateDrawer(context);
      }

      @Override
      public void reopen () {
        if (reopen != null) { // the rail; the side menu never closed
          reopen.run();
        }
      }
    };
  }

  private SettingsAdapter adapter;
  private XgramReorder.Ui reorder;

  public XgramDrawerItemsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramDrawerItems;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramSideMenu);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (reorder != null) {
          reorder.bind(item, view);
        }
        Object data = item.getData();
        if (data instanceof String && view.getToggler() != null) {
          view.getToggler().setRadioEnabled(!XgramSettings.instance().drawerItemHidden((String) data), isUpdate);
        } else if (item.getId() == R.id.btn_xgramDrawerBelowStatus) {
          view.getToggler().setRadioEnabled(XgramSettings.instance().drawerBelowStatusBar(), isUpdate);
        }
      }
    };
    adapter.setItems(buildItems(), false);
    recyclerView.setAdapter(adapter);
    reorder = new XgramReorder.Ui(recyclerView, adapter, XgramReorder.DRAWER, XgramDrawerItemsController::keyOf,
      item -> isToggleKey(keyOf(item)) ? "toggles" : "main", // the line in the side menu stays between them
      this::updateDrawer);
  }

  /** Rows of this page. The settings search indexes these too. */
  static List<ListItem> buildItems () {
    List<ListItem> items = new ArrayList<>();
    // Hide phone number, the header's line, is in Settings → XGram → Privacy and ghost mode only.
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramSideMenuItems));
    addSection(items, KEYS, NAMES);
    addSection(items, TOGGLE_KEYS, TOGGLE_NAMES);
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramSideMenuInfo));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramDrawerBelowStatus, 0, R.string.XgramDrawerBelowStatus));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramDrawerBelowStatusSub));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramResetOrder, R.drawable.baseline_replay_24, R.string.XgramResetOrder));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    return items;
  }

  /** How many items the side menu hides (Settings → XGram shows it). Settings can't be hidden. */
  static int hiddenCount () {
    int count = 0;
    for (String key : KEYS) {
      if (!KEY_SETTINGS.equals(key) && isAvailable(key) && XgramSettings.instance().drawerItemHidden(key)) {
        count++;
      }
    }
    for (String key : TOGGLE_KEYS) {
      if (isAvailable(key) && XgramSettings.instance().drawerItemHidden(key)) {
        count++;
      }
    }
    return count;
  }

  private static void addSection (List<ListItem> items, String[] keys, int[] names) {
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    // No separator rows: they would be dragged along. XgramReorder draws the lines.
    for (String key : XgramReorder.ordered(XgramReorder.DRAWER, keys)) {
      if (!isAvailable(key)) {
        continue;
      }
      int name = 0;
      for (int i = 0; i < keys.length; i++) {
        if (keys[i].equals(key)) {
          name = names[i];
        }
      }
      items.add(new ListItem(KEY_SETTINGS.equals(key) ? ListItem.TYPE_SETTING : ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramDrawerItem, 0, name).setData(key));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
  }

  private void updateDrawer () {
    updateDrawer(context);
  }

  private static void updateDrawer (org.thunderdog.challegram.BaseActivity context) {
    if (context.getDrawer() != null) {
      context.getDrawer().xgramUpdateMenuItems();
    }
    if (context.xgramTwoPane() != null) {
      context.xgramTwoPane().update(); // XGram M3E: the navigation rail's destinations follow at once
    }
  }

  @Override
  public void onClick (View v) {
    Object tag = v.getTag();
    if (v.getId() == R.id.btn_xgramResetOrder) {
      XgramReorder.reset(XgramReorder.DRAWER);
      adapter.setItems(buildItems(), false);
      updateDrawer();
    } else if (v.getId() == R.id.btn_xgramDrawerBelowStatus) {
      XgramSettings.instance().setDrawerBelowStatusBar(adapter.toggleView(v)); // the menu takes its place when it opens
    } else if (v.getId() == R.id.btn_xgramDrawerItem && tag instanceof ListItem && ((ListItem) tag).getData() instanceof String) {
      String key = (String) ((ListItem) tag).getData();
      if (KEY_SETTINGS.equals(key)) {
        return; // always shown, can only be moved
      }
      boolean shown = adapter.toggleView(v);
      XgramSettings.instance().setDrawerItemHidden(key, !shown);
      updateDrawer();
    }
  }
}
