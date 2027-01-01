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

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.ghost.XgramGhost;
import com.fahadali.xgram.update.XgramUpdateScreen;
import com.fahadali.xgram.update.XgramUpdates;

import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.base.TogglerView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.AppUpdater;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * XGram's own settings: a short list of categories, each opening its own page (the same controller with a section).
 * Every setting has one home page: Settings › XGram › category › page at most. A row that also fits elsewhere (Telegram
 * X's pages, another category) is a link there that opens its home and points at it. The Compose pages
 * (com.fahadali.xgram.compose.pages) show the same rows with the same words.
 */
public final class XgramSettingsController extends RecyclerViewController<Integer> implements View.OnClickListener, View.OnLongClickListener, AppUpdater.Listener {
  // Never renumber: new sections get the next number (search recents and deep links keep them).
  public static final int SECTION_MAIN = 0, SECTION_APPEARANCE = 1, SECTION_GHOST = 2, SECTION_HISTORY = 3,
    SECTION_CHATS = 4, SECTION_PRIVACY = 5, SECTION_NETWORK = 6, SECTION_BACKUP = 7, SECTION_UPDATES = 8,
    SECTION_CHAT_LIST = 9, SECTION_TRANSLATION = 10, SECTION_FILTERS = 11, SECTION_ACTIVITY = 12, SECTION_LARGE_SCREENS = 13,
    SECTION_MESSAGE_BOX = 14, SECTION_VOICE_TO_TEXT = 15, SECTION_XDRIVE = 16, SECTION_CHECK_IN = 17,
    SECTION_KEYWORDS = 18, SECTION_TEXT_ICONS = 19, SECTION_MENUS_BARS = 20, SECTION_COLORS_NIGHT = 21, SECTION_GESTURES = 22,
    SECTION_CHAT_MENUS = 23, SECTION_GROUPS_PROFILES = 24, SECTION_QUIET = 25, SECTION_FORWARD_DELETE = 26, SECTION_MOTION = 27;
  /** Chats and messages: the page that was Chats, then Messages (same id). */
  public static final int SECTION_MESSAGES = SECTION_CHATS;
  // SECTION_GHOST and SECTION_PRIVACY are one page, Ghost mode, saved as SECTION_PRIVACY (see section() and ghost()). The
  // rest of XGram's privacy is on Telegram X's Privacy and Security › This device (SettingsPrivacyController).

  /** Pages the settings search reads, in the main page's order. Add a new section here. */
  static final int[] SEARCH_SECTIONS = {
    SECTION_MAIN, SECTION_APPEARANCE, SECTION_COLORS_NIGHT, SECTION_TEXT_ICONS, SECTION_MENUS_BARS, SECTION_MOTION, SECTION_LARGE_SCREENS, SECTION_CHAT_LIST, SECTION_MESSAGES, SECTION_GESTURES, SECTION_MESSAGE_BOX, SECTION_FORWARD_DELETE, SECTION_CHAT_MENUS, SECTION_GROUPS_PROFILES,
    SECTION_VOICE_TO_TEXT, SECTION_XDRIVE, SECTION_PRIVACY,
    SECTION_ACTIVITY, SECTION_QUIET, SECTION_KEYWORDS, SECTION_CHECK_IN, SECTION_TRANSLATION, SECTION_FILTERS, SECTION_HISTORY, SECTION_BACKUP,
    SECTION_UPDATES
  };

  /**
   * The section whose page opens [section] (Large screens and foldables is a page of Appearance, Gestures, Message box and
   * sending, Chat menus, Groups, channels and profiles, Voice to text and XDrive are pages of Chats and messages), or SECTION_MAIN for the categories (App updates too: About ›
   * Version and Telegram X's App updates open it).
   */
  static int sectionParent (int section) {
    switch (section) {
      case SECTION_COLORS_NIGHT:
      case SECTION_TEXT_ICONS:
      case SECTION_MENUS_BARS:
      case SECTION_MOTION:
      case SECTION_LARGE_SCREENS: return SECTION_APPEARANCE;
      case SECTION_FORWARD_DELETE: return SECTION_MESSAGE_BOX;
      case SECTION_GESTURES:
      case SECTION_CHAT_MENUS:
      case SECTION_GROUPS_PROFILES:
      case SECTION_MESSAGE_BOX:
      case SECTION_VOICE_TO_TEXT:
      case SECTION_XDRIVE: return SECTION_MESSAGES;
      default: return SECTION_MAIN;
    }
  }

  /** One Settings: Telegram X's Settings with XGram's pages in its groups (Settings layout: not Classic). */
  static boolean oneSettings () {
    return !XgramSettings.instance().classicSettingsLayout();
  }

  /**
   * The path to a page as the user walks it, from below Settings to the page itself: Privacy and security › Filters,
   * Chats and messages › Message box and sending. With Classic settings layout, from below the XGram page.
   */
  static List<String> sectionPath (int section) {
    List<String> path = new ArrayList<>(3);
    @StringRes int group = oneSettings() ? sectionGroup(section) : 0;
    if (group != 0) {
      path.add(com.fahadali.xgram.appearance.XgramR5Lists.label(group));
    }
    int parent = sectionParent(section);
    if (parent != SECTION_MAIN) {
      int above = sectionParent(parent);
      if (above != SECTION_MAIN) {
        path.add(Lang.getString(sectionTitleRes(above)));
      }
      path.add(Lang.getString(sectionTitleRes(parent)));
    }
    path.add(Lang.getString(sectionTitleRes(section)));
    return path;
  }

  /** One Settings: the row of the main Settings page whose page opens [section] (XgramSettingsLinks); 0: a row of its own. */
  private static @StringRes int sectionGroup (int section) {
    switch (section) {
      case SECTION_GHOST:
      case SECTION_PRIVACY:
      case SECTION_FILTERS:
      case SECTION_HISTORY: return R.string.PrivacySettings;
      case SECTION_ACTIVITY:
      case SECTION_QUIET:
      case SECTION_KEYWORDS:
      case SECTION_CHECK_IN: return R.string.XgramMainNotifications;
      case SECTION_TRANSLATION: return R.string.XgramMainLanguage;
      case SECTION_BACKUP: return R.string.XgramMainAdvanced;
      default: return 0;
    }
  }

  /**
   * One Settings: where a row of XGram's own main page (Classic settings layout only) is now, for the settings search;
   * null: it has no row, or Telegram X's part of the search has it (Translation, the version).
   */
  static @androidx.annotation.Nullable List<String> mainRowPath (@IdRes int id) {
    List<String> path = new ArrayList<>(2);
    if (id == R.id.btn_xgramLogsShare) {
      path.add(Lang.getString(R.string.XgramMainAdvanced));
    } else if (id == R.id.btn_xgramGuide || id == R.id.btn_xgramWhatsNew || id == R.id.btn_xgramAboutSupport) {
      path.add(Lang.getString(R.string.Settings));
      path.add(Lang.getString(R.string.XgramAbout));
    } else {
      int section = sectionOfMainRow(id);
      if (section == SECTION_MAIN || section == SECTION_TRANSLATION) {
        return null;
      }
      @StringRes int group = sectionGroup(section);
      path.add(group != 0 ? com.fahadali.xgram.appearance.XgramR5Lists.label(group) : Lang.getString(R.string.Settings));
    }
    return path;
  }

  /** Pages further in (their own controllers) that the settings search reads too. */
  static final int SUB_SIDE_MENU = 1, SUB_CHAT_ACTIONS = 2, SUB_MESSAGE_MENU = 3, SUB_INPUT_BUTTONS = 4,
    SUB_WORD_FILTERS = 5, SUB_HIDDEN_PEOPLE = 6, SUB_HEADER_BUTTONS = 7, SUB_CHAT_MENU = 8, SUB_SHARE_OPTIONS = 9, SUB_ROW_MENU = 10, SUB_PROFILE_MENU = 11, SUB_ATTACH_TABS = 12, SUB_SELECTION_MENU = 13, SUB_FAVORITE_CHATS = 14;
  static final int[] SEARCH_SUB_PAGES = {
    SUB_SIDE_MENU, SUB_CHAT_ACTIONS, SUB_ROW_MENU, SUB_MESSAGE_MENU, SUB_CHAT_MENU, SUB_PROFILE_MENU, SUB_SELECTION_MENU, SUB_SHARE_OPTIONS, SUB_FAVORITE_CHATS, SUB_INPUT_BUTTONS, SUB_ATTACH_TABS, SUB_WORD_FILTERS, SUB_HIDDEN_PEOPLE, SUB_HEADER_BUTTONS
  };

  private SettingsAdapter adapter;

  // Settings search (the universal one: XGram's rows first, then Telegram X's)
  private @IdRes int highlightId; // row to scroll to and flash once shown
  private com.fahadali.xgram.search.SearchIndex searchIndex;
  private boolean showingResults;
  private View lastTouchView; // where a result row was last touched (switch vs. row)
  private float lastTouchX;

  private boolean manualUpdateCheck; // Updates: show the result of "Check for updates"

  public XgramSettingsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  public static XgramSettingsController section (Context context, Tdlib tdlib, int section) {
    XgramSettingsController c = new XgramSettingsController(context, tdlib);
    c.setArguments(section == SECTION_GHOST ? SECTION_PRIVACY : section);
    return c;
  }

  /**
   * A section page that scrolls to one row and flashes it once shown: settings search, and shortcuts from Telegram X's
   * pages (for example Translation at R.id.btn_xgramTrProvider).
   */
  public static XgramSettingsController section (Context context, Tdlib tdlib, int section, @IdRes int highlightId) {
    XgramSettingsController c = section(context, tdlib, section);
    c.highlightId = highlightId;
    return c;
  }

  /**
   * Ghost mode settings. Opened by Privacy and Security's Ghost mode row, the main screen's ghost button, a long
   * press on the side menu's Ghost mode switch, a long press on the Quick Settings tile and What's new.
   */
  public static XgramSettingsController ghost (Context context, Tdlib tdlib) {
    return section(context, tdlib, SECTION_PRIVACY);
  }

  private int section () {
    Integer section = getArguments();
    return section != null ? section : SECTION_MAIN;
  }

  @Override
  public int getId () {
    return section() == SECTION_MAIN ? R.id.controller_xgramSettings : R.id.controller_xgramSettingsSection;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(sectionTitleRes(section()));
  }

  static @StringRes int sectionTitleRes (int section) {
    switch (section) {
      case SECTION_APPEARANCE: return R.string.XgramAppearance;
      case SECTION_CHAT_LIST: return R.string.XgramChatList;
      case SECTION_MESSAGES: return R.string.XgramMessages;
      case SECTION_GESTURES: return R.string.XgramHeaderGestures;
      case SECTION_CHAT_MENUS: return R.string.XgramChatMenus;
      case SECTION_GROUPS_PROFILES: return R.string.XgramGroupsProfiles;
      case SECTION_MESSAGE_BOX: return R.string.XgramMessageBoxPage;
      case SECTION_VOICE_TO_TEXT: return R.string.XgramSpeechTitle;
      case SECTION_XDRIVE: return R.string.XgramXDrive;
      case SECTION_TRANSLATION: return R.string.XgramTranslation;
      case SECTION_GHOST:
      case SECTION_PRIVACY: return R.string.XgramGhostMode;
      case SECTION_FILTERS: return R.string.XgramFilters;
      case SECTION_HISTORY: return R.string.XgramHistory;
      case SECTION_BACKUP: return R.string.XgramBackup;
      case SECTION_UPDATES: return R.string.XgramUpdates;
      case SECTION_ACTIVITY: return R.string.XgramActivitySection;
      case SECTION_CHECK_IN: return R.string.XgramCheckInHeader;
      case SECTION_KEYWORDS: return R.string.XgramKeywords;
      case SECTION_QUIET: return R.string.XgramQuiet;
      case SECTION_LARGE_SCREENS: return R.string.XgramLargeScreens;
      case SECTION_TEXT_ICONS: return R.string.XgramTextIcons;
      case SECTION_MENUS_BARS: return R.string.XgramMenusBars;
      case SECTION_MOTION: return R.string.XgramMotionPage;
      case SECTION_FORWARD_DELETE: return R.string.XgramHeaderForwardDelete;
      case SECTION_COLORS_NIGHT: return R.string.XgramColorsNight;
      default: return R.string.XgramSettings;
    }
  }

  /** Same icons as the main page's category rows; search results without their own icon use them. */
  static @DrawableRes int sectionIcon (int section) {
    switch (section) {
      case SECTION_APPEARANCE: return R.drawable.baseline_palette_24;
      case SECTION_CHAT_LIST: return R.drawable.baseline_forum_24;
      case SECTION_MESSAGES: return R.drawable.baseline_chat_bubble_24;
      case SECTION_GESTURES: return R.drawable.baseline_gesture_24;
      case SECTION_CHAT_MENUS: return R.drawable.baseline_more_horiz_24;
      case SECTION_GROUPS_PROFILES: return R.drawable.baseline_group_24;
      case SECTION_MESSAGE_BOX: return R.drawable.deproko_baseline_send_24;
      case SECTION_VOICE_TO_TEXT: return R.drawable.baseline_mic_24;
      case SECTION_XDRIVE: return R.drawable.baseline_cloud_24;
      case SECTION_TRANSLATION: return R.drawable.baseline_translate_24;
      case SECTION_GHOST:
      case SECTION_PRIVACY: return R.drawable.baseline_ghost_24;
      case SECTION_FILTERS: return R.drawable.baseline_filter_variant_remove_24;
      case SECTION_HISTORY: return R.drawable.baseline_history_24;
      case SECTION_BACKUP: return R.drawable.baseline_import_export_24;
      case SECTION_UPDATES: return R.drawable.baseline_system_update_24;
      case SECTION_ACTIVITY: return R.drawable.baseline_notifications_active_24;
      case SECTION_CHECK_IN: return R.drawable.baseline_location_on_24;
      case SECTION_KEYWORDS: return R.drawable.baseline_search_24;
      case SECTION_QUIET: return R.drawable.baseline_notifications_paused_24;
      case SECTION_LARGE_SCREENS: return R.drawable.baseline_devices_other_24;
      case SECTION_TEXT_ICONS: return R.drawable.baseline_format_text_24;
      case SECTION_MENUS_BARS: return R.drawable.baseline_layers_24;
      case SECTION_MOTION: return R.drawable.baseline_flash_on_24;
      case SECTION_FORWARD_DELETE: return R.drawable.baseline_forward_24;
      case SECTION_COLORS_NIGHT: return R.drawable.baseline_palette_24;
      default: return R.drawable.baseline_settings_24;
    }
  }

  // Pages further in, for the settings search

  /** The section whose page opens it. */
  static int subPageParent (int subPage) {
    switch (subPage) {
      case SUB_SIDE_MENU:
      case SUB_CHAT_ACTIONS:
      case SUB_ROW_MENU:
      case SUB_HEADER_BUTTONS: return SECTION_CHAT_LIST;
      case SUB_MESSAGE_MENU:
      case SUB_CHAT_MENU:
      case SUB_PROFILE_MENU:
      case SUB_SELECTION_MENU: return SECTION_CHAT_MENUS;
      case SUB_SHARE_OPTIONS:
      case SUB_FAVORITE_CHATS:
      case SUB_ATTACH_TABS:
      case SUB_INPUT_BUTTONS: return SECTION_MESSAGE_BOX;
      case SUB_WORD_FILTERS:
      case SUB_HIDDEN_PEOPLE: return SECTION_FILTERS;
      default: return SECTION_MAIN;
    }
  }

  static @StringRes int subPageTitleRes (int subPage) {
    switch (subPage) {
      case SUB_CHAT_ACTIONS: return R.string.XgramChatActionsOrder;
      case SUB_HEADER_BUTTONS: return R.string.XgramHeaderButtons;
      case SUB_MESSAGE_MENU: return R.string.XgramMessageMenu;
      case SUB_CHAT_MENU: return R.string.XgramChatMenu;
      case SUB_ROW_MENU: return R.string.XgramRowMenu;
      case SUB_PROFILE_MENU: return R.string.XgramProfileMenu;
      case SUB_SELECTION_MENU: return R.string.XgramSelMenu;
      case SUB_ATTACH_TABS: return R.string.XgramAttachTabs;
      case SUB_SHARE_OPTIONS: return R.string.XgramShareOptions;
      case SUB_FAVORITE_CHATS: return R.string.XgramFavoriteChats;
      case SUB_INPUT_BUTTONS: return R.string.XgramInputButtons;
      case SUB_WORD_FILTERS: return R.string.XgramWordFilters;
      case SUB_HIDDEN_PEOPLE: return R.string.XgramShadowBanned;
      case SUB_SIDE_MENU:
      default: return R.string.XgramSideMenu;
    }
  }

  static @DrawableRes int subPageIcon (int subPage) {
    return sectionIcon(subPageParent(subPage));
  }

  /** Rows of a page further in, read from that page's own list. */
  List<ListItem> buildSubPageItems (int subPage) {
    switch (subPage) {
      case SUB_CHAT_ACTIONS: return com.fahadali.xgram.chats.XgramChatActionsController.buildItems();
      case SUB_HEADER_BUTTONS: return com.fahadali.xgram.chats.XgramHeaderButtonsController.buildItems();
      case SUB_MESSAGE_MENU: return com.fahadali.xgram.chats.XgramMessageMenuController.buildItems();
      case SUB_CHAT_MENU: return com.fahadali.xgram.chats.XgramChatMenuController.buildItems();
      case SUB_ROW_MENU: return com.fahadali.xgram.chats.XgramListMenuController.buildItems(com.fahadali.xgram.chats.XgramListMenu.ROW);
      case SUB_PROFILE_MENU: return com.fahadali.xgram.chats.XgramListMenuController.buildItems(com.fahadali.xgram.chats.XgramListMenu.PROFILE);
      case SUB_SELECTION_MENU: return com.fahadali.xgram.chats.XgramListMenuController.buildItems(com.fahadali.xgram.chats.XgramListMenu.SELECTION);
      case SUB_ATTACH_TABS: return com.fahadali.xgram.chats.XgramListMenuController.buildItems(com.fahadali.xgram.chats.XgramListMenu.ATTACH);
      case SUB_SHARE_OPTIONS: return com.fahadali.xgram.chats.XgramShareOptionsController.buildItems();
      case SUB_FAVORITE_CHATS: return com.fahadali.xgram.chats.XgramShareFavoritesController.buildItems();
      case SUB_INPUT_BUTTONS: return com.fahadali.xgram.chats.XgramInputButtonsController.buildItems();
      case SUB_WORD_FILTERS: {
        List<ListItem> items = com.fahadali.xgram.chats.XgramFiltersController.buildItems(false);
        List<ListItem> rows = new ArrayList<>(items.size());
        for (ListItem item : items) {
          if (item.getId() != R.id.btn_xgramFilter) { // the words themselves are the user's, not settings
            rows.add(item);
          }
        }
        return rows;
      }
      case SUB_HIDDEN_PEOPLE: return com.fahadali.xgram.chats.XgramFiltersController.buildItems(true);
      case SUB_SIDE_MENU: return XgramDrawerItemsController.buildItems();
      default: return new ArrayList<>();
    }
  }

  private RecyclerViewController<?> openSubPage (int subPage) {
    return subPage(context, tdlib, subPage);
  }

  /** A page further in (SUB_*), as its row opens it; the settings search opens it the same way. */
  public static RecyclerViewController<?> subPage (Context context, Tdlib tdlib, int subPage) {
    switch (subPage) {
      case SUB_CHAT_ACTIONS: return new com.fahadali.xgram.chats.XgramChatActionsController(context, tdlib);
      case SUB_HEADER_BUTTONS: return new com.fahadali.xgram.chats.XgramHeaderButtonsController(context, tdlib);
      case SUB_MESSAGE_MENU: return new com.fahadali.xgram.chats.XgramMessageMenuController(context, tdlib);
      case SUB_CHAT_MENU: return new com.fahadali.xgram.chats.XgramChatMenuController(context, tdlib);
      case SUB_ROW_MENU: return new com.fahadali.xgram.chats.XgramListMenuController(context, tdlib, com.fahadali.xgram.chats.XgramListMenu.ROW);
      case SUB_PROFILE_MENU: return new com.fahadali.xgram.chats.XgramListMenuController(context, tdlib, com.fahadali.xgram.chats.XgramListMenu.PROFILE);
      case SUB_SELECTION_MENU: return new com.fahadali.xgram.chats.XgramListMenuController(context, tdlib, com.fahadali.xgram.chats.XgramListMenu.SELECTION);
      case SUB_ATTACH_TABS: return new com.fahadali.xgram.chats.XgramListMenuController(context, tdlib, com.fahadali.xgram.chats.XgramListMenu.ATTACH);
      case SUB_SHARE_OPTIONS: return new com.fahadali.xgram.chats.XgramShareOptionsController(context, tdlib);
      case SUB_FAVORITE_CHATS: return new com.fahadali.xgram.chats.XgramShareFavoritesController(context, tdlib);
      case SUB_INPUT_BUTTONS: return new com.fahadali.xgram.chats.XgramInputButtonsController(context, tdlib);
      case SUB_WORD_FILTERS: return com.fahadali.xgram.chats.XgramFiltersController.words(context, tdlib);
      case SUB_HIDDEN_PEOPLE: return com.fahadali.xgram.chats.XgramFiltersController.people(context, tdlib);
      case SUB_SIDE_MENU:
      default: return new XgramDrawerItemsController(context, tdlib);
    }
  }

  /** The section a category row of the main page opens; SECTION_MAIN for its other rows. */
  static int sectionOfMainRow (@IdRes int id) {
    if (id == R.id.btn_xgramSectionAppearance) {
      return SECTION_APPEARANCE;
    } else if (id == R.id.btn_xgramSectionChatList) {
      return SECTION_CHAT_LIST;
    } else if (id == R.id.btn_xgramSectionChats) {
      return SECTION_MESSAGES;
    } else if (id == R.id.btn_xgramSectionTranslation) {
      return SECTION_TRANSLATION;
    } else if (id == R.id.btn_xgramSectionActivity) {
      return SECTION_ACTIVITY;
    } else if (id == R.id.btn_xgramSectionCheckIn) {
      return SECTION_CHECK_IN;
    } else if (id == R.id.btn_xgramSectionKeywords) {
      return SECTION_KEYWORDS;
    } else if (id == R.id.btn_xgramSectionQuiet) {
      return SECTION_QUIET;
    } else if (id == R.id.btn_xgramSectionPrivacy) {
      return SECTION_PRIVACY;
    } else if (id == R.id.btn_xgramSectionFilters) {
      return SECTION_FILTERS;
    } else if (id == R.id.btn_xgramSectionHistory) {
      return SECTION_HISTORY;
    } else if (id == R.id.btn_xgramSectionUpdates) {
      return SECTION_UPDATES;
    } else if (id == R.id.btn_xgramSectionBackup) {
      return SECTION_BACKUP;
    }
    return SECTION_MAIN;
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    if (section() == SECTION_QUIET) {
      com.fahadali.xgram.alerts.XgramQuietHours.PICKS.load(tdlib, () -> runOnUiThreadOptional(() -> {
        quietLoaded = true;
        rebuildQuiet();
      }));
    }
    // The owner's test channel: looked up now, so Test builds shows in the update channels without waiting for a check
    if (section() == SECTION_UPDATES) {
      XgramUpdates.findTestChannel(tdlib, () -> {
        if (!isDestroyed()) {
          updateUpdateRows();
        }
      });
    }
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        XgramSettings settings = XgramSettings.instance();
        @IdRes int id = item.getId();
        // A fixed line under the title (toggle(), link() with a subtitle); values below replace it.
        CharSequence subtitle = item.getCharSequenceValue();
        if (subtitle != null) {
          view.setData(subtitle);
        }
        if (id == R.id.btn_xgramSectionAppearance) {
          view.setData(R.string.XgramAppearanceSummary);
        } else if (id == R.id.btn_xgramSectionChatList) {
          view.setData(R.string.XgramChatListSummary);
        } else if (id == R.id.btn_xgramSectionChats) {
          view.setData(R.string.XgramMessagesSummary);
        } else if (id == R.id.btn_xgramSectionTranslation) {
          view.setData(R.string.XgramTranslationSummary);
        } else if (id == R.id.btn_xgramSectionActivity) {
          view.setData(R.string.XgramActivitySectionSummary);
        } else if (id == R.id.btn_xgramSectionCheckIn) {
          view.setData(R.string.XgramCheckInPageSub);
        } else if (id == R.id.btn_xgramSectionKeywords) {
          view.setData(R.string.XgramKeywordsPageSub);
        } else if (id == R.id.btn_xgramSectionQuiet) {
          view.setData(R.string.XgramQuietPageSub);
        } else if (id == R.id.btn_xgramQuiet) {
          view.setData(com.fahadali.xgram.alerts.XgramQuietHours.status());
          view.getToggler().setRadioEnabled(settings.quietHours(), isUpdate);
        } else if (id == R.id.btn_xgramQuietTime) {
          view.setData(com.fahadali.xgram.alerts.XgramQuietHours.hours());
        } else if (id == R.id.btn_xgramQuietDays) {
          view.setData(com.fahadali.xgram.alerts.XgramQuietHours.daysText());
        } else if (id == R.id.btn_xgramQuietCalls) {
          view.getToggler().setRadioEnabled(settings.quietCalls(), isUpdate);
          setReason(view, XgramSettingDeps.quietReason());
        } else if (id == R.id.btn_xgramKeywordAlerts) {
          view.getToggler().setRadioEnabled(settings.keywordAlerts(), isUpdate);
        } else if (id == R.id.btn_xgramKeywordChannels) {
          view.getToggler().setRadioEnabled(settings.keywordChannels(), isUpdate);
          setReason(view, XgramSettingDeps.keywordReason());
        } else if (id == R.id.btn_xgramSideMenu) {
          int hidden = XgramDrawerItemsController.hiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(R.string.XgramSideMenuSummary));
        } else if (id == R.id.btn_xgramSectionPrivacy) {
          view.setData(XgramSettingDeps.ghostSummary());
        } else if (id == R.id.btn_xgramSectionFilters) {
          view.setData(R.string.XgramFiltersSummary);
        } else if (id == R.id.btn_xgramSectionHistory) {
          view.setData(R.string.XgramHistorySummary);
        } else if (id == R.id.btn_xgramSectionBackup) {
          view.setData(R.string.XgramBackupSummary);
        } else if (id == R.id.btn_xgramSectionUpdates) {
          view.setData(R.string.XgramUpdatesSummary);
        } else if (id == R.id.btn_xgramUpdateChannel) {
          view.setData(XgramUpdates.channelName(XgramUpdates.channel()));
        } else if (id == R.id.btn_xgramUpdateMode) {
          view.setData(XgramUpdates.modeName(Settings.instance().getAutoUpdateMode()));
          view.setEnabled(XgramUpdates.channel() != XgramUpdates.CHANNEL_OFF);
        } else if (id == R.id.btn_xgramUpdateInstalled) {
          // The build's own kind, from its post; the channel picked above is a separate setting.
          int kind = XgramUpdates.installedKind();
          view.setData(kind == -1 ? com.fahadali.xgram.update.XgramVersion.withBuild() : Lang.getString(R.string.XgramUpdateInstalledValue, com.fahadali.xgram.update.XgramVersion.withBuild(), Lang.getString(XgramUpdates.kindName(kind))));
        } else if (id == R.id.btn_xgramUpdateCheck) {
          if (!(item.getData() instanceof XgramSettingsSearch.Entry)) { // a search result keeps its title
            bindUpdateCheck(view, isUpdate);
          }
        } else if (id == R.id.btn_xgramThemes) {
          // Expressive design draws with the Material You colors whatever the theme: locked, the reason instead.
          boolean locked = XgramSettingDeps.themesLocked();
          view.setData(locked ? Lang.getString(R.string.XgramThemesExpressive) : currentThemeName());
          view.setEnabled(!locked);
        } else if (id == R.id.btn_xgramMaterialYou) {
          // Shown on and locked with Expressive design; the saved choice is kept for when it is off.
          boolean locked = XgramSettingDeps.themesLocked();
          view.getToggler().setRadioEnabled(locked || com.fahadali.xgram.appearance.XgramMaterialYou.isEnabled(), isUpdate);
          if (locked) {
            view.setData(R.string.XgramMaterialYouExpressive);
          }
          view.setEnabled(!locked);
        } else if (id == R.id.btn_xgramAutoNightMode) {
          view.setData(XgramSettingDeps.autoNightModeName());
        } else if (id == R.id.btn_xgramExpressive) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.appearance.XgramExpressive.isEnabled(), isUpdate);
        } else if (id == R.id.btn_reduceMotion) {
          view.getToggler().setRadioEnabled(Settings.instance().xgramReduceMotion(), isUpdate);
        } else if (id == R.id.btn_xgramShortMenus) {
          view.getToggler().setRadioEnabled(settings.shortMenus(), isUpdate);
        } else if (id == R.id.btn_xgramAvatarTint) {
          view.getToggler().setRadioEnabled(settings.avatarTint(), isUpdate);
        } else if (id == R.id.btn_xgramSettingsPhoto) {
          view.getToggler().setRadioEnabled(settings.settingsPhoto(), isUpdate);
        } else if (id == R.id.btn_xgramFrostedBars) {
          view.getToggler().setRadioEnabled(settings.frostedBars(), isUpdate);
        } else if (id == R.id.btn_xgramHaptics) {
          view.getToggler().setRadioEnabled(settings.hapticFeedback(), isUpdate);
        } else if (id == R.id.btn_xgramSnow) {
          view.getToggler().setRadioEnabled(settings.snow(), isUpdate);
        } else if (id == R.id.btn_xgramHoliday) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.appearance.XgramFestive.anyOn(), isUpdate);
        } else if (id == R.id.btn_xgramSantaHat) {
          view.getToggler().setRadioEnabled(settings.santaHat(), isUpdate);
        } else if (id == R.id.btn_xgramChristmasColors) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.appearance.XgramFestive.christmasColors(), isUpdate);
        } else if (id == R.id.btn_xgramChristmasThemes) {
          view.setData(R.string.XgramChristmasThemesSub);
        } else if (id == R.id.btn_xgramLoadingShapes) {
          view.setData(com.fahadali.xgram.appearance.XgramLoadingShapes.name(com.fahadali.xgram.appearance.XgramLoadingShapes.current()));
        } else if (id == R.id.btn_xgramSettingsHome) {
          view.setData(settings.settingsHome() == XgramSettings.SETTINGS_HOME_CARDS ? R.string.XgramSettingsHomeCards : R.string.XgramSettingsHomeList);
        } else if (id == R.id.btn_xgramMenuStyle) {
          view.setData(com.fahadali.xgram.appearance.XgramCompactMenu.styleName(settings.menuStyle()));
        } else if (id == R.id.btn_xgramComposeTgx) {
          view.getToggler().setRadioEnabled(settings.composeTgxPages(), isUpdate);
        } else if (id == R.id.btn_xgramColorSource) {
          view.setData(com.fahadali.xgram.appearance.XgramColorSource.summary());
          view.setEnabled(com.fahadali.xgram.appearance.XgramColorSource.isAvailable());
        } else if (id == R.id.btn_xgramEmojiSet) {
          view.setData(emojiSetName());
        } else if (id == R.id.btn_xgramFont) {
          view.setData(com.fahadali.xgram.appearance.XgramFonts.name(settings.appFont()));
        } else if (id == R.id.btn_xgramAppSize) {
          view.setData(com.fahadali.xgram.appearance.XgramAppSize.name(settings.appSize()));
        } else if (id == R.id.btn_xgramGhostTop) {
          view.setData(Lang.getString(XgramDrawerItemsController.GHOST_PLACES[XgramDrawerItemsController.ghostPlace()]));
        } else if (id == R.id.btn_xgramHistoryRetention) {
          int days = settings.historyRetentionDays();
          view.setData(days == 0 ? Lang.getString(R.string.XgramRetentionForever) : Lang.getString(R.string.XgramRetentionDays, days));
        } else if (id == R.id.btn_xgramAppIcon) {
          view.setData(Lang.getString(com.fahadali.xgram.appicons.XgramAppIcons.current(context).nameRes));
        } else if (id == R.id.btn_xgramNotificationIcon) {
          view.setData(notificationIconName(settings.notificationIcon()));
        } else if (id == R.id.btn_xgramAboutVersion) {
          view.setData(aboutVersionValue(context().appUpdater()));
        } else if (id == R.id.btn_xgramLogsShare) {
          view.setData(R.string.XgramLogsShareInfo);
        } else if (id == R.id.btn_xgramAboutBasedOn) {
          view.setData(BuildConfig.TGX_VERSION_NAME + " · " + Lang.getString(R.string.XgramAboutBasedOnInfo));
        } else if (id == R.id.btn_xgramAboutSupport) {
          view.setData(R.string.XgramAboutSupportInfo);
        } else if (id == R.id.btn_xgramBubblesChats) {
          view.getToggler().setRadioEnabled(tdlib.settings().chatStyle() == org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_BUBBLES, isUpdate);
        } else if (id == R.id.btn_xgramBubblesChannels) {
          view.getToggler().setRadioEnabled(!tdlib.settings().forcePlainModeInChannels(), isUpdate);
        } else if (id == R.id.btn_xgramAvatarCorners) {
          view.setData(avatarCornersName(settings.avatarCorners()));
        } else if (id == R.id.btn_xgramChatFabsAvatarShape) {
          view.getToggler().setRadioEnabled(settings.chatFabsAvatarShape(), isUpdate);
        } else if (id == R.id.btn_xgramMatchIconPack) {
          view.getToggler().setRadioEnabled(settings.matchIconPack(), isUpdate);
        } else if (id == R.id.btn_xgramBotButtonIcons) {
          view.getToggler().setRadioEnabled(settings.botButtonIcons(), isUpdate);
        } else if (id == R.id.btn_xgramChatListView) {
          view.setData(com.fahadali.xgram.chats.XgramChatListMode.name(org.thunderdog.challegram.unsorted.Settings.instance().getChatListMode()));
        } else if (id == R.id.btn_xgramChatListBigText) {
          // Only three lines have bigger text; otherwise the switch keeps the choice for when they are picked
          boolean bigText = com.fahadali.xgram.chats.XgramChatListMode.isBigTextEnabled();
          view.getToggler().setRadioEnabled(com.fahadali.xgram.chats.XgramChatListMode.isBigTextChecked(), isUpdate);
          view.setData(bigText ? R.string.XgramChatListBigTextSub : R.string.XgramChatListBigTextOff);
          view.setEnabled(bigText);
        } else if (id == R.id.btn_useHoldToPreview) {
          view.getToggler().setRadioEnabled(Settings.instance().needPreviewChatOnHold(), isUpdate);
        } else if (id == R.id.btn_xgramChatLongPress) {
          view.setData(com.fahadali.xgram.chats.XgramChatLongPress.modeName(settings.chatLongPress()));
          setReason(view, XgramSettingDeps.chatLongPressReason()); // needs Telegram X's Chat previews, the row above
        } else if (id == R.id.btn_xgramChatActionsOrder) {
          view.setData(XgramReorder.hasOrder(XgramReorder.CHAT_ACTIONS) ? R.string.XgramOrderCustom : R.string.XgramOrderDefault);
        } else if (id == R.id.btn_xgramMessageMenu) {
          int hidden = messageMenuHiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(XgramReorder.hasOrder(XgramReorder.MESSAGE_MENU) ? R.string.XgramOrderCustom : R.string.XgramOrderDefault));
        } else if (id == R.id.btn_xgramLiveCaptions) {
          view.getToggler().setRadioEnabled(settings.liveCaptions(), isUpdate);
        } else if (id == R.id.btn_xgramSpeechOwn) {
          view.getToggler().setRadioEnabled(settings.transcribeOwn(), isUpdate);
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechOwnSub());
        } else if (id == R.id.btn_xgramTidyPhoneFirst) {
          view.getToggler().setRadioEnabled(settings.phoneHearsFirst(), isUpdate);
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyFirstSub());
          view.setEnabled(com.fahadali.xgram.chats.XgramTidy.canPhoneHearFirst());
        } else if (id == R.id.btn_xgramTidyLatin) {
          view.getToggler().setRadioEnabled(settings.writeLatin(), isUpdate);
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyLatinSub());
          view.setEnabled(settings.canWriteLatin());
        } else if (id == R.id.btn_xgramTidySpeech) {
          view.getToggler().setRadioEnabled(settings.tidySpeech(), isUpdate);
        } else if (id == R.id.btn_xgramTidyEngine) {
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyEngineName(settings.tidyEngine()));
        } else if (id == R.id.btn_xgramSpeechEngine || id == R.id.btn_xgramSpeech) { // the row that opens the page shows it too
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechEngineName(settings.speechEngine()));
        } else if (id == R.id.btn_xgramWidgets) {
          view.setData(R.string.XgramWidgetsSub);
        } else if (id == R.id.btn_xgramMyWords) {
          view.setData(com.fahadali.xgram.chats.XgramMyWords.summary());
        } else if (id == R.id.btn_xgramSpeechLanguages) {
          view.setData(com.fahadali.xgram.chats.XgramSpeechPacks.summary());
        } else if (id == R.id.btn_xgramSpeechGeminiKey) {
          String key = settings.geminiKey();
          view.setData(key.isEmpty() ? Lang.getString(R.string.XgramSpeechGeminiKeyNone) : com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechKeyMasked(key));
        } else if (id == R.id.btn_xgramSpeechGeminiModel) {
          view.setData(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechModelName(settings.speechGeminiModel()));
        } else if (id == R.id.btn_xgramSpeechGeminiGetKey) {
          view.setData("aistudio.google.com/apikey");
        } else if (id == R.id.btn_xgramChatMenu) {
          int hidden = com.fahadali.xgram.chats.XgramChatMenu.hiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(XgramReorder.hasOrder(XgramReorder.CHAT_MENU) ? R.string.XgramOrderCustom : R.string.XgramOrderDefault));
        } else if (com.fahadali.xgram.chats.XgramListMenu.ofRow(id) != null) {
          final com.fahadali.xgram.chats.XgramListMenu menu = com.fahadali.xgram.chats.XgramListMenu.ofRow(id);
          final int hidden = menu.hiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(menu.hasOrder() ? R.string.XgramOrderCustom : R.string.XgramOrderDefault));
        } else if (id == R.id.btn_xgramFavoriteChats) {
          final int count = com.fahadali.xgram.chats.XgramShareFavorites.shown(tdlib).size();
          view.setData(count > 0 ? Lang.plural(R.string.xChats, count) : Lang.getString(R.string.XgramNone));
        } else if (id == R.id.btn_xgramShareOptions) {
          view.setData(XgramReorder.hasOrder(XgramReorder.SHARE_OPTIONS) ? R.string.XgramOrderCustom : R.string.XgramOrderDefault);
        } else if (id == R.id.btn_xgramInputButtons) {
          int hidden = com.fahadali.xgram.chats.XgramInputButtonsController.hiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(R.string.XgramAllShown));
        } else if (id == R.id.btn_xgramHeaderButtons) {
          int hidden = com.fahadali.xgram.chats.XgramHeaderButtonsController.hiddenCount();
          view.setData(hidden > 0 ? Lang.getString(R.string.XgramHiddenCount, hidden) : Lang.getString(R.string.XgramAllShown));
        } else if (id == R.id.btn_xgramFilters) {
          int count = com.fahadali.xgram.chats.XgramFilters.getFilters().size();
          view.setData(count == 0 ? Lang.getString(R.string.XgramNone) : count == 1 ? Lang.getString(R.string.XgramFilterCountOne) : Lang.getString(R.string.XgramFilterCount, count));
        } else if (id == R.id.btn_xgramHiddenPeople) {
          int count = com.fahadali.xgram.chats.XgramFilters.shadowBannedCount(tdlib);
          view.setData(count == 0 ? Lang.getString(R.string.XgramNone) : count == 1 ? Lang.getString(R.string.XgramPeopleCountOne) : Lang.getString(R.string.XgramPeopleCount, count));
        } else if (id == R.id.btn_xgramChatSwipe) {
          view.setData(com.fahadali.xgram.chats.XgramChatSwipe.name(settings.chatSwipe()));
        } else if (id == R.id.btn_xgramSwipeLeft || id == R.id.btn_xgramSwipeRight) {
          view.setData(com.fahadali.xgram.chats.XgramSwipeActions.name(com.fahadali.xgram.chats.XgramSwipeActions.current(tdlib, id == R.id.btn_xgramSwipeRight)));
        } else if (id == R.id.btn_chatSwipes) {
          view.setData(com.fahadali.xgram.chats.XgramSwipeActions.builtInName(com.fahadali.xgram.chats.XgramSwipeActions.builtIn()));
        } else if (id == R.id.btn_quick_reaction) {
          // Quick reactions in swipes: their names once loaded, as Double tap reaction below
          view.setData(com.fahadali.xgram.chats.XgramDoubleTapReaction.quickValue(tdlib));
          com.fahadali.xgram.chats.XgramDoubleTapReaction.loadQuick(tdlib, () -> {
            if (!isDestroyed() && adapter != null) {
              adapter.updateValuedSettingById(R.id.btn_quick_reaction);
            }
          });
        } else if (id == R.id.btn_xgramIconPack) {
          view.setData(com.fahadali.xgram.appearance.XgramIconPack.name(com.fahadali.xgram.appearance.XgramIconPack.current()));
        } else if (id == R.id.btn_xgramGhostMode) {
          view.getToggler().setRadioEnabled(settings.isGhostModeEnabled(), isUpdate);
        } else if (id == R.id.btn_xgramGhostAskStories) {
          view.getToggler().setRadioEnabled(settings.ghostAskStories(), isUpdate);
          setReason(view, XgramSettingDeps.ghostAskStoriesReason());
        } else if (id == R.id.btn_xgramGhostThisAccount) {
          view.getToggler().setRadioEnabled(XgramGhost.isOnFor(tdlib.id()), isUpdate);
        } else if (id == R.id.btn_xgramGhostDontRead) {
          view.getToggler().setRadioEnabled(settings.ghostDontRead(), isUpdate);
        } else if (id == R.id.btn_xgramGhostReadOnSend) {
          view.getToggler().setRadioEnabled(settings.ghostReadOnSend(), isUpdate);
          setReason(view, XgramSettingDeps.ghostReadReason());
        } else if (id == R.id.btn_xgramGhostLocalRead) {
          view.getToggler().setRadioEnabled(settings.ghostLocalRead(), isUpdate);
          setReason(view, XgramSettingDeps.ghostReadReason());
        } else if (id == R.id.btn_xgramGhostDontReadStories) {
          view.getToggler().setRadioEnabled(settings.ghostDontReadStories(), isUpdate);
        } else if (id == R.id.btn_xgramGhostTypingForStickers) {
          view.getToggler().setRadioEnabled(settings.ghostTypingForStickers(), isUpdate);
          setReason(view, XgramSettingDeps.ghostTypingForStickersReason());
        } else if (id == R.id.btn_xgramGhostSilent) {
          view.getToggler().setRadioEnabled(settings.ghostSilent(), isUpdate);
          setReason(view, XgramSettingDeps.ghostSilentReason());
        } else if (id == R.id.btn_xgramGhostScheduleSend) {
          view.getToggler().setRadioEnabled(settings.ghostScheduleSend(), isUpdate);
          setReason(view, XgramSettingDeps.ghostScheduleSendReason());
        } else if (id == R.id.btn_xgramGhostDontType) {
          view.getToggler().setRadioEnabled(settings.ghostDontType(), isUpdate);
        } else if (id == R.id.btn_xgramGhostOffline) {
          view.getToggler().setRadioEnabled(settings.ghostOffline(), isUpdate);
        } else if (id == R.id.btn_xgramHistorySaveDeleted) {
          view.getToggler().setRadioEnabled(settings.historySaveDeleted(), isUpdate);
        } else if (id == R.id.btn_xgramHistorySaveMedia) {
          view.getToggler().setRadioEnabled(settings.historySaveMedia(), isUpdate);
          setReason(view, XgramSettingDeps.historyRedDeletedReason()); // Needs Save deleted messages
        } else if (id == R.id.btn_xgramHistorySaveEdits) {
          view.getToggler().setRadioEnabled(settings.historySaveEdits(), isUpdate);
        } else if (id == R.id.btn_xgramKeepViewOnce) {
          view.getToggler().setRadioEnabled(settings.keepViewOnce(), isUpdate);
        } else if (id == R.id.btn_xgramHistoryRedDeleted) {
          view.getToggler().setRadioEnabled(settings.historyRedDeleted(), isUpdate);
          setReason(view, XgramSettingDeps.historyRedDeletedReason());
        } else if (id == R.id.btn_xgramHistoryFadeDeleted) {
          view.getToggler().setRadioEnabled(settings.historyFadeDeleted(), isUpdate);
          setReason(view, XgramSettingDeps.historyRedDeletedReason());
        } else if (id == R.id.btn_xgramHideSponsored) {
          view.getToggler().setRadioEnabled(settings.hideSponsored(), isUpdate);
        } else if (id == R.id.btn_xgramShowPeerIds) {
          view.getToggler().setRadioEnabled(settings.showPeerIds(), isUpdate);
        } else if (id == R.id.btn_xgramLimitMessageWidth) {
          view.getToggler().setRadioEnabled(settings.limitMessageWidth(), isUpdate);
        } else if (id == R.id.btn_xgramFoldHingeSplit) {
          view.getToggler().setRadioEnabled(settings.foldHingeSplit(), isUpdate);
          setReason(view, XgramSettingDeps.twoPaneOptionReason());
        } else if (id == R.id.btn_xgramFoldTabletop) {
          view.getToggler().setRadioEnabled(settings.foldTabletop(), isUpdate);
        } else if (id == R.id.btn_xgramPaneSplitEvenly) {
          view.getToggler().setRadioEnabled(settings.paneSplitEvenly(), isUpdate);
          setReason(view, XgramSettingDeps.twoPaneOptionReason());
        } else if (id == R.id.btn_xgramPaneResizable) {
          view.getToggler().setRadioEnabled(settings.paneResizable(), isUpdate);
          setReason(view, XgramSettingDeps.paneResizableReason());
        } else if (id == R.id.btn_xgramDragDrop) {
          view.getToggler().setRadioEnabled(settings.dragDrop(), isUpdate);
        } else if (id == R.id.btn_xgramOpenBeside) {
          view.getToggler().setRadioEnabled(settings.openBeside(), isUpdate);
        } else if (id == R.id.btn_xgramTwoPane) {
          view.getToggler().setRadioEnabled(settings.twoPaneLayout(), isUpdate);
        } else if (id == R.id.btn_xgramNavRail) {
          view.getToggler().setRadioEnabled(settings.navRail(), isUpdate);
          setReason(view, com.fahadali.xgram.layout.XgramNavRail.settingReason());
        } else if (id == R.id.btn_xgramNavRailNames) {
          view.getToggler().setRadioEnabled(settings.navRailNames(), isUpdate);
          view.setEnabled(settings.navRail() && com.fahadali.xgram.layout.XgramNavRail.settingReason() == 0);
        } else if (id == R.id.btn_xgramBottomNav) {
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            view.setData(com.fahadali.xgram.layout.XgramNavToolbar.summary());
          } else {
            view.setData(settings.bottomNav() ? R.string.XgramNavBarClassicOn : R.string.XgramBottomNavOptionSub);
          }
        } else if (id == R.id.btn_xgramListTitle) {
          view.setData(com.fahadali.xgram.layout.XgramListTitle.nameOf(settings.listTitle()));
        } else if (id == R.id.btn_xgramHoldVideoSpeed) {
          view.getToggler().setRadioEnabled(settings.holdVideoSpeed(), isUpdate);
        } else if (id == R.id.btn_xgramUndoDelete) {
          view.setData(com.fahadali.xgram.chats.XgramUndoDelete.name(settings.undoDelete()));
        } else if (id == R.id.btn_xgramCalmOnSaver) {
          view.getToggler().setRadioEnabled(settings.calmOnSaver(), isUpdate);
        } else if (id == R.id.btn_xgramSmallMute) {
          view.getToggler().setRadioEnabled(settings.smallMute(), isUpdate);
        } else if (id == R.id.btn_xgramListLines) {
          view.getToggler().setRadioEnabled(settings.listLines(), isUpdate);
        } else if (id == R.id.btn_xgramHideProxyChannel) {
          view.getToggler().setRadioEnabled(settings.hideProxyChannel(), isUpdate);
        } else if (id == R.id.btn_xgramHideFab) {
          view.setData(XgramSettingDeps.newChatButtonName(XgramSettingDeps.newChatButton()));
        } else if (id == R.id.btn_xgramConnectionStatusStart) {
          view.getToggler().setRadioEnabled(settings.connectionStatusAtStart(), isUpdate);
          setReason(view, XgramSettingDeps.connectionStatusPositionReason());
        } else if (id == R.id.btn_xgramProfileTab) {
          view.setData(XgramSettingDeps.profileTabName(settings.profileTab()));
        } else if (id == R.id.btn_xgramPullToNext) {
          view.getToggler().setRadioEnabled(settings.pullToNext(), isUpdate);
        } else if (id == R.id.btn_xgramChannelForwardButton) {
          view.getToggler().setRadioEnabled(settings.channelForwardButton(), isUpdate);
        } else if (id == R.id.btn_xgramReaders) {
          view.getToggler().setRadioEnabled(settings.messageReaders(), isUpdate);
        } else if (id == R.id.btn_xgramProfileLocalTime) {
          view.getToggler().setRadioEnabled(settings.profileLocalTime(), isUpdate);
        } else if (id == R.id.btn_xgramXDrive) {
          view.getToggler().setRadioEnabled(settings.xdrive(), isUpdate);
        } else if (id == R.id.btn_xgramXDriveOpensChat) {
          view.getToggler().setRadioEnabled(settings.xdriveOpensChat(), isUpdate);
          setReason(view, XgramSettingDeps.xdriveReason());
        } else if (id == R.id.btn_xgramXDriveAutoSort) {
          view.getToggler().setRadioEnabled(settings.xdriveAutoSort(), isUpdate);
          setReason(view, XgramSettingDeps.xdriveReason());
        } else if (id == R.id.btn_xgramXDriveHideSecrets) {
          view.getToggler().setRadioEnabled(settings.xdriveHideSecrets(), isUpdate);
          setReason(view, XgramSettingDeps.xdriveReason());
        } else if (id == R.id.btn_xgramActivityShow) {
          view.getToggler().setRadioEnabled(settings.activityOn(), isUpdate);
        } else if (id == R.id.btn_xgramActivityReactions) {
          view.getToggler().setRadioEnabled(settings.activityReactions(), isUpdate);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityMuted) {
          view.getToggler().setRadioEnabled(settings.activityMuted(), isUpdate);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityDiscussion) {
          view.getToggler().setRadioEnabled(settings.activityDiscussion(), isUpdate);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityLookBack) {
          view.getToggler().setRadioEnabled(settings.activityLookBack(), isUpdate);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityBadge) {
          view.getToggler().setRadioEnabled(settings.activityBadge(), isUpdate);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityNavBar) {
          // The bar's Activity tab, chosen with the other tabs on the Navigation bar page
          boolean tab = settings.bottomNav() && (settings.navTabs() & (1 << com.fahadali.xgram.layout.XgramNavToolbar.DEST_ACTIVITY)) != 0;
          view.setData(tab ? R.string.XgramActivityNavBarTab : R.string.XgramActivityBarOff);
          setReason(view, XgramSettingDeps.activityOptionsReason());
        } else if (id == R.id.btn_xgramActivityHidden) {
          int hidden = com.fahadali.xgram.activity.XgramActivityStore.instance().summary(tdlib.id()).hiddenCount();
          view.setData(hidden == 0 ? Lang.getString(R.string.XgramNone) : hidden == 1 ? Lang.getString(R.string.XgramActivityHiddenCountOne) : Lang.getString(R.string.XgramActivityHiddenCountMany, hidden));
        } else if (id == R.id.btn_xgramLaterRow) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.later.XgramLater.showRow(), isUpdate);
        } else if (id == R.id.btn_xgramLaterRaise) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.later.XgramLater.raiseWoken(), isUpdate);
        } else if (id == R.id.btn_xgramLaterWakeEarly) {
          view.setData(com.fahadali.xgram.later.XgramLater.wakeEarlyName(com.fahadali.xgram.later.XgramLater.wakeEarlyMode()));
        } else if (id == R.id.btn_xgramLaterExact) {
          view.setData(com.fahadali.xgram.later.XgramLater.exactRowValue(context()));
        } else if (id == R.id.btn_xgramR7ChannelReactions) {
          view.getToggler().setRadioEnabled(settings.channelReactions(), isUpdate);
        } else if (id == R.id.btn_xgramApproveAlways) {
          view.getToggler().setRadioEnabled(!settings.joinRequestApproveDirectly(), isUpdate);
        } else if (id == R.id.btn_separateMedia) {
          view.getToggler().setRadioEnabled(Settings.instance().needSeparateMediaTab(), isUpdate);
        } else if (id == R.id.btn_hideChatKeyboard) {
          view.getToggler().setRadioEnabled(Settings.instance().needHideChatKeyboardOnScroll(), isUpdate);
        } else if (id == R.id.btn_markdown) {
          view.getToggler().setRadioEnabled(Settings.instance().getNewSetting(Settings.SETTING_FLAG_EDIT_MARKDOWN), isUpdate);
        } else if (id == R.id.btn_mosaic) {
          view.getToggler().setRadioEnabled(Settings.instance().rememberAlbumSetting(), isUpdate);
        } else if (id == R.id.btn_xgramSaveLastSeen) {
          view.getToggler().setRadioEnabled(settings.saveLastSeen(), isUpdate);
        } else if (id == R.id.btn_xgramShowSeconds) {
          view.getToggler().setRadioEnabled(settings.showSeconds(), isUpdate);
        } else if (id == R.id.btn_xgramHideMediaTime) {
          view.getToggler().setRadioEnabled(settings.hideMediaTime(), isUpdate);
        } else if (id == R.id.btn_xgramPlainTimeBottom) {
          view.getToggler().setRadioEnabled(settings.plainTimeAtBottom(), isUpdate);
        } else if (id == R.id.btn_xgramTapTimeDetails) {
          view.getToggler().setRadioEnabled(settings.tapTimeForDetails(), isUpdate);
        } else if (id == R.id.btn_xgramTextSelectDrag) {
          view.getToggler().setRadioEnabled(settings.textSelectDrag(), isUpdate);
        } else if (id == R.id.btn_xgramDoubleTapReact || id == R.id.btn_xgramDoubleTapOwn) {
          view.setData(com.fahadali.xgram.chats.XgramSwipeActions.name(settings.doubleTapAction(id == R.id.btn_xgramDoubleTapOwn)));
        } else if (id == R.id.btn_xgramDoubleTapReaction) {
          // Double tap reaction: this account's default reaction (its name once loaded), used while Double tap to react is on
          view.setData(com.fahadali.xgram.chats.XgramDoubleTapReaction.rowValue(tdlib));
          setReason(view, XgramSettingDeps.doubleTapReactionReason());
          com.fahadali.xgram.chats.XgramDoubleTapReaction.load(tdlib, () -> {
            if (!isDestroyed() && adapter != null) {
              adapter.updateValuedSettingById(R.id.btn_xgramDoubleTapReaction);
            }
          });
        } else if (id == R.id.btn_xgramEmojiCategorySwipe) {
          view.getToggler().setRadioEnabled(settings.emojiCategorySwipe(), isUpdate);
        } else if (id == R.id.btn_xgramNoLinkPreviews) {
          view.getToggler().setRadioEnabled(settings.noLinkPreviews(), isUpdate);
        } else if (id == R.id.btn_xgramForwardSender) {
          view.setData(com.fahadali.xgram.chats.XgramForwardOptions.defaultName(settings.forwardSender()));
        } else if (id == R.id.btn_xgramArchiveMode) {
          view.setData(tdlib.settings().needHideArchive() ? R.string.XgramArchiveHiddenValue : R.string.XgramArchivePinned);
        } else if (id == R.id.btn_xgramMergeCommunities) {
          view.getToggler().setRadioEnabled(settings.mergeCommunities(), isUpdate);
        } else if (id == R.id.btn_xgramForumTopicCount) {
          view.getToggler().setRadioEnabled(settings.forumTopicCount(), isUpdate);
        } else if (id == R.id.btn_xgramShowStories) {
          view.getToggler().setRadioEnabled(settings.showStories(), isUpdate);
        } else if (id == R.id.btn_xgramChatListThumbs) {
          view.getToggler().setRadioEnabled(settings.chatListThumbs(), isUpdate);
        } else if (id == R.id.btn_xgramHideListEmojiStatus) {
          view.getToggler().setRadioEnabled(settings.hideListEmojiStatus(), isUpdate);
        } else if (id == R.id.btn_xgramChatCallButtons) {
          view.getToggler().setRadioEnabled(settings.chatCallButtons(), isUpdate);
        } else if (id == R.id.btn_xgramHideBlocked) {
          view.getToggler().setRadioEnabled(settings.hideBlocked(), isUpdate);
        } else if (id == R.id.btn_xgramZalgoFilter) {
          view.getToggler().setRadioEnabled(settings.zalgoFilter(), isUpdate);
        } else if (id == R.id.btn_xgramDeleteForEveryone) {
          view.getToggler().setRadioEnabled(settings.deleteForEveryoneByDefault(), isUpdate);
        } else if (id == R.id.btn_xgramAiTools) {
          view.getToggler().setRadioEnabled(settings.aiTools(), isUpdate);
        } else if (id == R.id.btn_xgramTrAlways) {
          view.getToggler().setRadioEnabled(settings.translateAlways(), isUpdate);
        } else if (id == R.id.btn_xgramTrFallback) {
          view.getToggler().setRadioEnabled(settings.translateFallback(), isUpdate);
          // Only a third-party service can fail over to Telegram.
          setReason(view, XgramSettingDeps.translateFallbackReason());
        } else if (id == R.id.btn_xgramTrProvider) {
          view.setData(com.fahadali.xgram.translate.XgramTranslator.name(settings.translateProvider()));
        } else if (id == R.id.btn_xgramTrKey) {
          String key = translateKey();
          view.setData(key.isEmpty() ? Lang.getString(R.string.XgramTrKeyNone) : com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechKeyMasked(key));
        } else if (id == R.id.btn_xgramTrModel) {
          view.setData(settings.translateProvider() == com.fahadali.xgram.translate.XgramTranslator.PROVIDER_GEMINI ?
            com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechModelName(settings.translateGeminiModel()) : settings.translateAiModel());
        } else if (id == R.id.btn_xgramTrAiUrl) {
          view.setData(settings.translateAiUrl());
        } else if (id == R.id.btn_xgramTrTarget) {
          view.setData(com.fahadali.xgram.chats.XgramTranslateTargetController.currentName());
        } else if (id == R.id.btn_xgramTrAutoAll) {
          view.getToggler().setRadioEnabled(settings.translateAutoAll(), isUpdate);
        } else if (id == R.id.btn_xgramCloudBackup) {
          view.getToggler().setRadioEnabled(settings.cloudBackup(), isUpdate);
        } else if (id == R.id.btn_xgramCloudBackupNow) {
          view.setData(XgramCloudBackup.lastBackupText(tdlib));
        } else if (id == R.id.btn_xgramTrList) {
          view.getToggler().setRadioEnabled(settings.translateList(), isUpdate);
        } else if (id == R.id.btn_xgramTrSuggest) {
          view.getToggler().setRadioEnabled(settings.translateSuggest(), isUpdate);
        } else if (id == R.id.btn_xgramTrStyle) {
          view.setData(translateStyleName());
        } else if (id == R.id.btn_xgramTrQuick) {
          view.getToggler().setRadioEnabled(Settings.instance().needUseQuickTranslation(), isUpdate);
        } else if (id == R.id.btn_xgramTrDoNotTranslate) {
          view.setData(doNotTranslateSummary());
        } else if (id == R.id.btn_xgramPhotosHd) {
          view.getToggler().setRadioEnabled(settings.photosHd(), isUpdate);
        } else if (id == R.id.btn_xgramMentionComma) {
          view.getToggler().setRadioEnabled(settings.mentionComma(), isUpdate);
        } else if (id == R.id.btn_xgramWordEmoji) {
          view.getToggler().setRadioEnabled(settings.wordEmoji(), isUpdate);
        } else if (id == R.id.btn_xgramSilentVideoGif) {
          view.getToggler().setRadioEnabled(settings.silentVideosAsGifs(), isUpdate);
        } else if (id == R.id.btn_xgramStayOnSend) {
          view.getToggler().setRadioEnabled(settings.stayOnSend(), isUpdate);
        } else if (id == R.id.btn_xgramAskSendStickers) {
          view.getToggler().setRadioEnabled(settings.askSendStickers(), isUpdate);
        } else if (id == R.id.btn_xgramAskSendGifs) {
          view.getToggler().setRadioEnabled(settings.askSendGifs(), isUpdate);
        } else if (id == R.id.btn_xgramAskSendVoice) {
          view.getToggler().setRadioEnabled(settings.askSendVoice(), isUpdate);
        } else if (id == R.id.btn_xgramFloatingBox) {
          view.getToggler().setRadioEnabled(settings.floatingBox(), isUpdate);
        } else if (id == R.id.btn_xgramTapToRecord) {
          view.getToggler().setRadioEnabled(settings.tapToRecord(), isUpdate);
          setReason(view, XgramSettingDeps.tapToRecordReason());
        } else if (id == R.id.btn_xgramCheckInTimer) {
          view.setData(com.fahadali.xgram.checkin.XgramCheckInSheet.durationName(settings.checkInTimer()));
        } else if (id == R.id.btn_xgramCheckInGrace) {
          view.setData(com.fahadali.xgram.checkin.XgramCheckInSheet.durationName(settings.checkInGrace()));
        } else if (id == R.id.btn_xgramCheckInRadius) {
          view.setData(com.fahadali.xgram.checkin.XgramCheckInSheet.radiusName(settings.checkInRadius()));
        } else if (id == R.id.btn_xgramCheckInLocation) {
          view.getToggler().setRadioEnabled(settings.checkInLocation(), isUpdate);
        } else if (id == R.id.btn_xgramCheckInBattery) {
          view.getToggler().setRadioEnabled(settings.checkInBattery(), isUpdate);
        } else if (id == R.id.btn_xgramCheckInFollowUp) {
          view.getToggler().setRadioEnabled(settings.checkInFollowUp(), isUpdate);
          // Only applies while the alert carries a location.
          setReason(view, settings.checkInLocation() ? 0 : R.string.XgramCheckInFollowUpNeeds);
        } else if (id == R.id.btn_xgramEnterToSend) {
          view.setData(com.fahadali.xgram.layout.XgramKeyboard.enterToSendName(com.fahadali.xgram.layout.XgramKeyboard.enterToSend()));
        } else if (id == R.id.btn_xgramUndoSend) {
          view.setData(com.fahadali.xgram.chats.XgramUndoSend.delayName(settings.undoSendSeconds()));
        } else if (id == R.id.btn_xgramUndoSendBubbles) {
          view.getToggler().setRadioEnabled(settings.undoSendBubbles(), isUpdate);
          setReason(view, XgramSettingDeps.undoSendOptionsReason());
        } else if (id == R.id.btn_xgramUndoSendNewest) {
          view.getToggler().setRadioEnabled(settings.undoSendNewestOnly(), isUpdate);
          setReason(view, XgramSettingDeps.undoSendOptionsReason());
        } else if (id == R.id.btn_xgramUndoSendVoice) {
          view.getToggler().setRadioEnabled(settings.undoSendVoice(), isUpdate);
          setReason(view, XgramSettingDeps.undoSendVoiceReason());
        }
        // Settings search: results show where they live; locked switches stay tappable. Keep this last.
        XgramSettingsSearch.bindResult(item, view, isUpdate);
      }

      @SuppressLint("ClickableViewAccessibility")
      @Override
      public void modifySettingView (int viewType, SettingView settingView) {
        if (viewType == ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER) {
          // Search results: a tap on the switch flips it, a tap elsewhere opens the row's page.
          settingView.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
              lastTouchView = v;
              lastTouchX = e.getX();
            }
            return false;
          });
        }
      }
    };

    adapter.setItems(buildSectionItems(section()), false);
    if (section() == SECTION_UPDATES || section() == SECTION_MAIN) { // the main page's About › Version follows it too
      context().appUpdater().addListener(this);
    }

    recyclerView.setItemAnimator(null); // search swaps the whole list on every keystroke
    recyclerView.setAdapter(adapter);
    if (highlightId != 0) {
      int index = adapter.indexOfViewById(highlightId);
      if (index != -1) {
        ((LinearLayoutManager) recyclerView.getLayoutManager()).scrollToPositionWithOffset(index, Screen.dp(72f));
      }
    }
  }

  // Pages

  /** Rows of one page. The settings search indexes these same lists, so every row a page shows is searchable. */
  List<ListItem> buildSectionItems (int section) {
    List<ListItem> items = new ArrayList<>();
    switch (section) {
      case SECTION_APPEARANCE: buildAppearance(items); break;
      case SECTION_LARGE_SCREENS: buildLargeScreens(items); break;
      case SECTION_TEXT_ICONS: buildTextIcons(items); break;
      case SECTION_MENUS_BARS: buildMenusBars(items); break;
      case SECTION_MOTION: buildMotion(items); break;
      case SECTION_FORWARD_DELETE: buildForwardDelete(items); break;
      case SECTION_COLORS_NIGHT: buildColorsNight(items); break;
      case SECTION_CHAT_LIST: buildChatList(items); break;
      case SECTION_MESSAGES: buildMessages(items); break;
      case SECTION_GESTURES: buildGestures(items); break;
      case SECTION_CHAT_MENUS: buildChatMenus(items); break;
      case SECTION_GROUPS_PROFILES: buildGroupsProfiles(items); break;
      case SECTION_MESSAGE_BOX: buildMessageBox(items); break;
      case SECTION_VOICE_TO_TEXT: buildVoiceToText(items); break;
      case SECTION_XDRIVE: buildXDrive(items); break;
      case SECTION_ACTIVITY: buildActivity(items); break;
      case SECTION_CHECK_IN: buildCheckIn(items); break;
      case SECTION_KEYWORDS: buildKeywords(items); break;
      case SECTION_QUIET: buildQuiet(items); break;
      case SECTION_TRANSLATION: buildTranslation(items); break;
      case SECTION_GHOST:
      case SECTION_PRIVACY: buildPrivacy(items); break;
      case SECTION_FILTERS: buildFilters(items); break;
      case SECTION_HISTORY: buildHistory(items); break;
      case SECTION_BACKUP: buildBackup(items); break;
      case SECTION_UPDATES: buildUpdates(items); break;
      default: buildMain(items); break;
    }
    return items;
  }

  /** Holiday look's switches come with it and go with it, or with the last of them that is turned off; once the switch has moved. */
  private void foldHoliday (boolean always) {
    if (com.fahadali.xgram.appearance.XgramFestive.isSeason() && (always || !com.fahadali.xgram.appearance.XgramFestive.anyOn())) {
      runOnUiThreadOptional(() -> adapter.setItems(buildSectionItems(section()), false), null, 200L);
    }
  }

  private static void addRows (List<ListItem> items, ListItem... rows) {
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    for (int i = 0; i < rows.length; i++) {
      if (i > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      items.add(rows[i]);
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
  }

  private static ListItem header (@StringRes int title) {
    return new ListItem(ListItem.TYPE_HEADER, 0, 0, title);
  }

  private static ListItem description (@StringRes int text) {
    return new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, text);
  }

  /** A switch with a short line under its title: its scope or effect. */
  private static ListItem toggle (@IdRes int id, @StringRes int title, @StringRes int subtitle) {
    return toggle(id, 0, title, subtitle);
  }

  private static ListItem toggle (@IdRes int id, int icon, @StringRes int title, @StringRes int subtitle) {
    return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, id, icon, title).setStringValue(Lang.getString(subtitle));
  }

  /** A switch without a line under its title. */
  private static ListItem toggle (@IdRes int id, @StringRes int title) {
    return new ListItem(ListItem.TYPE_RADIO_SETTING, id, 0, title);
  }

  /** A Telegram X switch on an XGram page: its own string, in sentence case with Expressive design (the settings search). */
  private static ListItem tgxToggle (@IdRes int id, @StringRes int title) {
    return new ListItem(ListItem.TYPE_RADIO_SETTING, id, 0, com.fahadali.xgram.appearance.XgramR5Lists.label(title), false);
  }

  /** A row that opens a page or a choice; setValuedSetting puts its current value under the title. */
  private static ListItem link (@IdRes int id, @StringRes int title) {
    return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, id, 0, title);
  }

  /** A row that opens a page, with a fixed line under its title. */
  private static ListItem link (@IdRes int id, int icon, @StringRes int title, @StringRes int subtitle) {
    return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, id, icon, title).setStringValue(Lang.getString(subtitle));
  }

  private static ListItem category (@IdRes int id, int icon, int title) {
    return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, id, icon, title);
  }

  private void buildMain (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramGuide, R.drawable.baseline_explore_24, R.string.XgramGuide),
      new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramWhatsNew, R.drawable.baseline_whatshot_24, R.string.XgramWhatsNew));
    // The look and the everyday screens, then XGram's own features, then the plumbing
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      category(R.id.btn_xgramSectionAppearance, R.drawable.baseline_palette_24, R.string.XgramAppearance),
      category(R.id.btn_xgramSectionChatList, R.drawable.baseline_forum_24, R.string.XgramChatList),
      category(R.id.btn_xgramSectionChats, R.drawable.baseline_chat_bubble_24, R.string.XgramMessages),
      category(R.id.btn_xgramSectionPrivacy, R.drawable.baseline_ghost_24, R.string.XgramGhostMode)
    );
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      category(R.id.btn_xgramSectionActivity, R.drawable.baseline_notifications_active_24, R.string.XgramActivitySection),
      category(R.id.btn_xgramSectionQuiet, R.drawable.baseline_notifications_paused_24, R.string.XgramQuiet),
      category(R.id.btn_xgramSectionKeywords, R.drawable.baseline_search_24, R.string.XgramKeywords),
      category(R.id.btn_xgramSectionCheckIn, R.drawable.baseline_location_on_24, R.string.XgramCheckInHeader),
      category(R.id.btn_xgramSectionTranslation, R.drawable.baseline_translate_24, R.string.XgramTranslation),
      category(R.id.btn_xgramSectionFilters, R.drawable.baseline_filter_variant_remove_24, R.string.XgramFilters),
      category(R.id.btn_xgramSectionHistory, R.drawable.baseline_history_24, R.string.XgramHistory)
    );
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramPremium, R.drawable.baseline_premium_star_24, R.string.XgramMainPremium));
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      category(R.id.btn_xgramSectionBackup, R.drawable.baseline_import_export_24, R.string.XgramBackup)
    );
    items.add(header(R.string.XgramAbout));
    addRows(items,
      // A tap opens App updates (also on Telegram X's main Settings page), a long press copies the version
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramAboutVersion, R.drawable.baseline_info_24, R.string.XgramAboutVersion),
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramLogsShare, R.drawable.baseline_share_24, R.string.XgramLogsShare),
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramAboutBasedOn, R.drawable.baseline_code_24, R.string.XgramAboutBasedOn),
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramAboutSupport, R.drawable.baseline_favorite_24, R.string.XgramAboutSupport)
    );
    items.add(description(R.string.XgramAboutCredits));
    // Debug builds' test switches (the send menu's, Activity's) are in Telegram X's Testing Utilities.
  }

  /**
   * Appearance: Expressive design first (it decides what the rest offers), a page for each thing with a look of its own, then
   * the switches that belong to none of them: motion, touch and the holidays; in the classic look, messages and avatars
   * (Telegram X's Chats had the bubbles). Rows a look can't use are left out, not greyed.
   */
  private void buildAppearance (List<ListItem> items) {
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    if (com.fahadali.xgram.appearance.XgramExpressive.isAvailable()) { // Android 13+
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
      // One switch: Telegram X's own pages follow Expressive design (XgramSettings.composeTgxPages)
      addRows(items, toggle(R.id.btn_xgramExpressive, R.string.XgramExpressive, R.string.XgramExpressiveSub));
      items.add(description(expressive ? R.string.XgramExpressiveNote : R.string.XgramExpressiveNoteClassic));
    }
    if (!com.fahadali.xgram.appearance.XgramExpressive.isAvailable()) {
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    }
    // With Expressive design these show what they change on a picture of the app at their top
    addRows(items,
      link(R.id.btn_xgramChatLook, R.drawable.baseline_image_24, R.string.XgramChatStyle, R.string.XgramChatStyleSub), // the wallpaper too
      link(R.id.btn_xgramColorsNight, R.drawable.baseline_palette_24, R.string.XgramColorsNight, XgramSettingDeps.colorsNightInfo()),
      link(R.id.btn_xgramTextIcons, R.drawable.baseline_format_text_24, R.string.XgramTextIcons, XgramSettingDeps.textIconsInfo()),
      link(R.id.btn_xgramMenusBars, R.drawable.baseline_layers_24, R.string.XgramMenusBars, XgramSettingDeps.menusBarsInfo()),
      link(R.id.btn_xgramMotionPage, R.drawable.baseline_flash_on_24, R.string.XgramMotionPage, com.fahadali.xgram.appearance.XgramFestive.isSeason() ? R.string.XgramMotionPageSubHoliday : R.string.XgramMotionPageSub),
      // Two panes, the fold, drag and drop: mostly for tablets and unfolded phones, so a page of their own
      link(R.id.btn_xgramLargeScreens, R.drawable.baseline_devices_other_24, R.string.XgramLargeScreens, R.string.XgramLargeScreensSummary)
    );
    if (!expressive) { // with it, they are on Chat style, over a chat that shows them (XgramChatStylePanel)
      items.add(header(R.string.XgramHeaderMessagesAvatars));
      final List<ListItem> chats = new ArrayList<>();
      chats.add(toggle(R.id.btn_xgramBubblesChats, R.string.XgramBubblesChats));
      chats.add(toggle(R.id.btn_xgramBubblesChannels, R.string.XgramBubblesChannels));
      // How a message shows its time
      chats.add(toggle(R.id.btn_xgramShowSeconds, R.string.XgramShowSeconds, R.string.XgramShowSecondsSub));
      chats.add(toggle(R.id.btn_xgramHideMediaTime, R.string.XgramHideMediaTime, R.string.XgramHideMediaTimeSub));
      chats.add(toggle(R.id.btn_xgramPlainTimeBottom, R.string.XgramPlainTimeBottom, R.string.XgramPlainTimeBottomSub));
      chats.add(link(R.id.btn_xgramAvatarCorners, R.string.XgramAvatarCorners));
      chats.add(toggle(R.id.btn_xgramAvatarTint, R.string.XgramAvatarTint, R.string.XgramAvatarTintSub));
      addRows(items, chats.toArray(new ListItem[0]));
    }
  }

  /**
   * Appearance › Colors and night mode: where the colors come from, the themes, and what night mode looks like and when it
   * comes (compose.pages.ColorsNightPage).
   */
  private void buildColorsNight (List<ListItem> items) {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // The Compose page is the one shown then; these rows are what the settings search finds (the custom color rows:
      // XgramSearchIndex.customColors). When it is dark, what dark looks like (Material, pure black, night blue), and
      // where the colors come from: the wallpaper or a picked one (XgramColorSource).
      addRows(items,
        link(R.id.btn_xgramAutoNightMode, R.string.XgramNightWhen),
        link(R.id.btn_xgramNightLook, R.string.XgramNightLook),
        link(R.id.btn_xgramColorSource, R.string.XgramColorsSource)
      );
    } else if (com.fahadali.xgram.appearance.XgramMaterialYou.isAvailable()) {
      // Android 12+: Material You's note goes right under it. Night mode: Auto night mode, on Telegram X's Themes page (every
      // color theme and the theme editor too, also opened from Themes), which has no row on the main Settings page now.
      addRows(items,
        link(R.id.btn_xgramThemes, R.string.XgramThemes),
        link(R.id.btn_xgramAutoNightMode, R.string.XgramAutoNightMode),
        toggle(R.id.btn_xgramMaterialYou, R.string.XgramMaterialYou, R.string.XgramMaterialYouSub)
      );
      items.add(description(R.string.XgramMaterialYouInfo));
    } else {
      addRows(items, link(R.id.btn_xgramThemes, R.string.XgramThemes), link(R.id.btn_xgramAutoNightMode, R.string.XgramAutoNightMode));
    }
  }

  /** Your own fonts but the one in use. */
  private static List<com.fahadali.xgram.appearance.XgramOwnFonts.Family> removableFonts () {
    final List<com.fahadali.xgram.appearance.XgramOwnFonts.Family> fonts = com.fahadali.xgram.appearance.XgramOwnFonts.all();
    for (int i = fonts.size() - 1; i >= 0; i--) {
      if (!com.fahadali.xgram.appearance.XgramOwnFonts.canRemove(fonts.get(i))) {
        fonts.remove(i);
      }
    }
    return fonts;
  }

  /** Remove a font comes with the first one that was added, and goes with the last. */
  private void rebuildTextIcons () {
    if (adapter != null && !isDestroyed()) {
      final List<ListItem> items = new ArrayList<>();
      buildTextIcons(items);
      adapter.setItems(items, false);
    }
  }

  /** Appearance › Motion and haptics, the holidays with them (compose.pages.MotionPage). */
  private void buildMotion (List<ListItem> items) {
    // Reduce motion: Telegram X's (it was in Advanced). Haptic feedback: every haptic of the app (XgramHaptics), on any
    // Android version, so outside Expressive's check. Holiday look (XgramFestive), from 1 December to 7 January: one switch
    // for snow, the hat and the colors (themes without Expressive design), which are listed only while any is on
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    final boolean season = com.fahadali.xgram.appearance.XgramFestive.isSeason();
    final boolean festive = season && com.fahadali.xgram.appearance.XgramFestive.anyOn();
    final List<ListItem> feel = new ArrayList<>();
    feel.add(tgxToggle(R.id.btn_reduceMotion, R.string.ReduceMotion));
    feel.add(toggle(R.id.btn_xgramCalmOnSaver, R.string.XgramCalmOnSaver, R.string.XgramCalmOnSaverSub));
    feel.add(toggle(R.id.btn_xgramHaptics, R.string.XgramHaptics, R.string.XgramHapticsSub));
    if (season) {
      feel.add(toggle(R.id.btn_xgramHoliday, R.string.XgramHoliday, R.string.XgramHolidaySub));
    }
    if (festive) {
      feel.add(toggle(R.id.btn_xgramSnow, com.fahadali.xgram.appearance.XgramFestive.showerName(), com.fahadali.xgram.appearance.XgramFestive.showerInfo()));
      feel.add(toggle(R.id.btn_xgramSantaHat, com.fahadali.xgram.appearance.XgramFestive.hatName(), com.fahadali.xgram.appearance.XgramFestive.hatInfo()));
      feel.add(expressive ? toggle(R.id.btn_xgramChristmasColors, com.fahadali.xgram.appearance.XgramFestive.colorsName(), com.fahadali.xgram.appearance.XgramFestive.colorsInfo()) :
        link(R.id.btn_xgramChristmasThemes, com.fahadali.xgram.appearance.XgramFestive.themesName()));
    }
    addRows(items, feel.toArray(new ListItem[0]));
    if (festive) {
      items.add(description(com.fahadali.xgram.appearance.XgramFestive.showerNote()));
    }
  }

  /** Appearance › Menus and bars: how menus open. Expressive design shows it on a small chat (compose.pages.MenusBarsPage). */
  private void buildMenusBars (List<ListItem> items) {
    addRows(items, toggle(R.id.btn_xgramShortMenus, R.string.XgramShortMenus, R.string.XgramShortMenusSub));
    items.add(description(R.string.XgramShortMenusInfo));
    // Telegram X's bottom sheets, or simple menus as a card next to what was tapped (XgramCompactMenu)
    addRows(items, link(R.id.btn_xgramMenuStyle, R.string.XgramMenuStyle));
    items.add(description(R.string.XgramMenuStyleInfo));
    if (com.fahadali.xgram.appearance.XgramFrost.isAvailable()) { // Expressive design, Android 12+
      addRows(items, toggle(R.id.btn_xgramFrostedBars, R.string.XgramFrostedBars, R.string.XgramFrostedBarsSub));
      items.add(description(R.string.XgramFrostedBarsInfo));
    }
    if (XgramSettingDeps.settingsHomeShown()) {
      addRows(items, link(R.id.btn_xgramSettingsHome, R.string.XgramSettingsHome)); // the main Settings page as a list or as cards
      items.add(description(R.string.XgramSettingsHomeInfo));
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) { // the classic header always opens the photo that wide
      addRows(items, toggle(R.id.btn_xgramSettingsPhoto, R.string.XgramSettingsPhoto, R.string.XgramSettingsPhotoSub));
      items.add(description(R.string.XgramSettingsPhotoInfo));
    }
  }

  /**
   * Appearance › Text and icons: the font, the size of everything, the icon pack, the emoji and XGram's own icons on the
   * phone. Expressive design shows them on a piece of the app (compose.pages.TextIconsPage).
   */
  private void buildTextIcons (List<ListItem> items) {
    List<ListItem> text = new ArrayList<>();
    if (com.fahadali.xgram.appearance.XgramFonts.isAvailable()) {
      text.add(link(R.id.btn_xgramFont, R.string.XgramFont)); // the app font (Android 8+: font variations)
      if (com.fahadali.xgram.appearance.XgramOwnFonts.isAvailable()) {
        if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) { // there, they are tiles in the row of fonts
          text.add(link(R.id.btn_xgramFontAdd, 0, R.string.XgramFontAdd, R.string.XgramFontAddSub)); // your own: it is in the list of fonts then
          final StringBuilder own = new StringBuilder();
          for (com.fahadali.xgram.appearance.XgramOwnFonts.Family family : removableFonts()) {
            own.append(own.length() > 0 ? Lang.getConcatSeparator() : "").append(family.name);
          }
          if (own.length() > 0) {
            text.add(link(R.id.btn_xgramFontRemove, R.string.XgramFontRemoveOne).setStringValue(own.toString()));
          }
        }
      }
    }
    text.add(link(R.id.btn_xgramAppSize, R.string.XgramAppSize));
    text.add(link(R.id.btn_xgramIconPack, R.string.XgramIconPack));
    text.add(toggle(R.id.btn_xgramMatchIconPack, R.string.XgramMatchIconPack, R.string.XgramMatchIconPackSub));
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      text.add(link(R.id.btn_xgramLoadingShapes, R.string.XgramLoadingShapes)); // what loading and pull to refresh turn into
      // XGram M3E: a bot button's leading emoji as a Material icon (only Expressive design draws M3 bot buttons)
      text.add(toggle(R.id.btn_xgramBotButtonIcons, R.string.XgramBotButtonIcons, R.string.XgramBotButtonIconsSub));
    }
    text.add(link(R.id.btn_xgramEmojiSet, R.string.XgramEmoji));
    text.add(link(R.id.btn_xgramAppIcon, R.string.XgramAppIcon));
    text.add(link(R.id.btn_xgramNotificationIcon, R.string.XgramNotificationIcon));
    addRows(items, text.toArray(new ListItem[0]));
  }

  /** Appearance › Large screens and foldables: two panes, the navigation rail, the fold's postures, drag and drop. */
  private void buildLargeScreens (List<ListItem> items) {
    items.add(header(R.string.XgramHeaderTwoPanes));
    addRows(items,
      toggle(R.id.btn_xgramTwoPane, R.string.XgramTwoPane, R.string.XgramTwoPaneSub),
      toggle(R.id.btn_xgramPaneSplitEvenly, R.string.XgramPaneSplitEvenly, R.string.XgramPaneSplitEvenlySub),
      toggle(R.id.btn_xgramPaneResizable, R.string.XgramPaneResizable, R.string.XgramPaneResizableSub)
    );
    // How to drag the handle, or why there is none while split evenly (updated with the switches).
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramPaneInfo, 0, XgramSettingDeps.paneInfo()));
    addRows(items, toggle(R.id.btn_xgramLimitMessageWidth, R.string.XgramLimitMessageWidth, R.string.XgramLimitMessageWidthSub));
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // The navigation rail is only in Expressive design
      items.add(header(R.string.XgramHeaderNavigation));
      addRows(items, toggle(R.id.btn_xgramNavRail, R.string.XgramNavRailOption, R.string.XgramNavRailOptionSub),
        toggle(R.id.btn_xgramNavRailNames, R.string.XgramNavRailNames, R.string.XgramNavRailNamesSub));
    }
    // Foldables: the posture rows only where a fold can be reported (androidx.window, minSdk 23 builds).
    if (com.fahadali.xgram.layout.XgramWindow.isPostureSupported()) {
      items.add(header(R.string.XgramHeaderFoldables));
      addRows(items,
        toggle(R.id.btn_xgramFoldHingeSplit, R.string.XgramFoldHingeSplit, R.string.XgramFoldHingeSplitSub),
        toggle(R.id.btn_xgramFoldTabletop, R.string.XgramFoldTabletop, R.string.XgramFoldTabletopSub)
      );
      items.add(description(R.string.XgramFoldInfo));
    }
    items.add(header(R.string.XgramHeaderDragDrop));
    addRows(items,
      toggle(R.id.btn_xgramDragDrop, R.string.XgramDragDrop, R.string.XgramDragDropSub),
      toggle(R.id.btn_xgramOpenBeside, R.string.XgramOpenBeside, R.string.XgramOpenBesideSub)
    );
    items.add(description(R.string.XgramDragDropInfo));
  }

  private void buildChatList (List<ListItem> items) {
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    // View: how the list looks. One line, two lines or three lines: Telegram X's popup with One line added; then what the
    // rows show (the same rows as the Compose page).
    items.add(header(R.string.XgramHeaderView));
    if (expressive) {
      // Bigger text for three lines: the Compose page's switch under the card, here for the settings search
      addRows(items,
        link(R.id.btn_xgramChatListView, R.string.XgramChatListView),
        new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramChatListBigText, 0, R.string.XgramChatListBigText)
      );
    } else {
      addRows(items, link(R.id.btn_xgramChatListView, R.string.XgramChatListView));
    }
    items.add(description(R.string.XgramChatListViewInfo));
    addRows(items,
      toggle(R.id.btn_xgramShowStories, R.string.XgramShowStories, R.string.XgramShowStoriesSub),
      toggle(R.id.btn_xgramChatListThumbs, R.string.XgramChatListThumbs, R.string.XgramChatListThumbsSub),
      toggle(R.id.btn_xgramListLines, R.string.XgramListLines, R.string.XgramListLinesSub),
      toggle(R.id.btn_xgramHideListEmojiStatus, R.string.XgramHideListEmojiStatus, R.string.XgramHideListEmojiStatusSub),
      toggle(R.id.btn_xgramMergeCommunities, R.string.XgramMergeCommunities, R.string.XgramMergeCommunitiesSub),
      toggle(R.id.btn_xgramForumTopicCount, R.string.XgramForumTopicCount, R.string.XgramForumTopicCountSub)
    );
    // Chat folders is a row of the main Settings page: every folder setting is there

    // Getting around: the bars, the side menu, the buttons above the list and the new chat button
    items.add(header(R.string.XgramHeaderNavigation));
    List<ListItem> navigation = new ArrayList<>();
    // The bar has a page of its own: its switch and its tabs (and Expressive design's colors, profile and side menu)
    navigation.add(link(R.id.btn_xgramBottomNav, R.string.XgramBottomNavOption));
    navigation.add(link(R.id.btn_xgramSideMenu, R.string.XgramSideMenu));
    navigation.add(link(R.id.btn_xgramHeaderButtons, R.string.XgramHeaderButtons)); // the chat list's top row: lock, ghost mode, Activity, Search
    navigation.add(link(R.id.btn_xgramListTitle, R.string.XgramListTitle)); // Chats, or the user's name
    navigation.add(link(R.id.btn_xgramHideFab, R.string.XgramNavBarFab)); // at the side, with the navigation bar or hidden
    if (XgramSettingDeps.connectionStatusPositionEnabled()) {
      // Only the status bar text reads it, and Expressive design shows the connection in the app instead.
      navigation.add(toggle(R.id.btn_xgramConnectionStatusStart, R.string.XgramConnectionStatusStart, R.string.XgramConnectionStatusStartSub));
    }
    addRows(items, navigation.toArray(new ListItem[0]));
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, link(R.id.btn_xgramWidgets, R.string.XgramWidgets), link(R.id.btn_xgramInactive, 0, R.string.XgramInactive, R.string.XgramInactiveSub));

    // Archive: where the archive sits and what stays in it (Telegram X's Archive settings, on Notifications before)
    items.add(header(R.string.XgramArchiveHeader));
    addRows(items,
      link(R.id.btn_xgramArchiveMode, R.string.XgramArchiveMode), // pinned at the top or hidden (pull down), per account
      link(R.id.btn_archiveSettings, 0, R.string.ArchiveSettings, R.string.ArchiveSettingsDesc)
    );

    items.add(header(R.string.XgramChats));
    addRows(items,
      // Telegram X's (it was on Media, links and camera): the next row starts from it
      toggle(R.id.btn_useHoldToPreview, R.string.HoldToPreview, R.string.XgramChatPreviewsSub),
      link(R.id.btn_xgramChatLongPress, R.string.XgramChatLongPress),
      link(R.id.btn_xgramChatSwipe, R.string.XgramChatSwipe),
      link(R.id.btn_xgramChatActionsOrder, R.string.XgramChatActionsOrder),
      link(R.id.btn_xgramRowMenu, R.string.XgramRowMenu)
    );
  }

  /**
   * Chats and messages: what happens inside a chat. Its own pages first (the message box and sending; Telegram X's media,
   * links and camera; its Stickers and emoji; Voice to text), then the menus, gestures, forwarding and deleting, groups
   * and channels, profiles and Telegram's AI tools. The same rows as the Compose page.
   */
  private void buildMessages (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    List<ListItem> pages = new ArrayList<>();
    pages.add(link(R.id.btn_xgramGestures, R.drawable.baseline_gesture_24, R.string.XgramHeaderGestures, R.string.XgramGesturesSub));
    pages.add(link(R.id.btn_xgramMessageBox, R.drawable.deproko_baseline_send_24, R.string.XgramMessageBoxPage, R.string.XgramMessageBoxPageSub));
    pages.add(link(R.id.btn_xgramChatMenus, R.drawable.baseline_more_horiz_24, R.string.XgramChatMenus, R.string.XgramChatMenusSub));
    pages.add(link(R.id.btn_xgramGroupsProfiles, R.drawable.baseline_group_24, R.string.XgramGroupsProfiles, R.string.XgramGroupsProfilesSub));
    pages.add(link(R.id.btn_xgramLinkChatOptions, R.drawable.baseline_image_24, R.string.XgramChatOptions, R.string.XgramChatOptionsSub));
    pages.add(link(R.id.btn_xgramLinkStickers, R.drawable.deproko_baseline_stickers_filled_24, R.string.StickersAndEmoji, R.string.XgramStickersEmojiSub));
    pages.add(category(R.id.btn_xgramSpeech, R.drawable.baseline_mic_24, R.string.XgramSpeechTitle)); // its value: the engine
    pages.add(link(R.id.btn_xgramXDrivePage, R.drawable.baseline_cloud_24, R.string.XgramXDrive, R.string.XgramXDrivePageSub));
    addRows(items, pages.toArray(new ListItem[0]));
  }

  /** Chats and messages › Chat menus: what the menus in a chat show, the call button next to one, and Telegram's AI tools in them. The same rows as compose/pages/ChatMenusPage.kt. */
  private void buildChatMenus (List<ListItem> items) {
    // No header: the rows say what they are. The call buttons sit next to ⋮, in private chats.
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramMessageMenu, R.string.XgramMessageMenu),
      link(R.id.btn_xgramChatMenu, R.string.XgramChatMenu),
      link(R.id.btn_xgramProfileMenu, R.string.XgramProfileMenu),
      link(R.id.btn_xgramSelectionMenu, R.string.XgramSelMenu),
      toggle(R.id.btn_xgramChatCallButtons, R.string.XgramChatCallButtons, R.string.XgramChatCallButtonsSub)
    );

    items.add(header(R.string.XgramHeaderTelegramAi));
    addRows(items, toggle(R.id.btn_xgramAiTools, R.string.XgramAiTools, R.string.XgramAiToolsSub));
    items.add(description(R.string.XgramAiToolsInfo));
  }

  /** Chats and messages › Groups, channels and profiles. The same rows as compose/pages/GroupsProfilesPage.kt. */
  private void buildGroupsProfiles (List<ListItem> items) {
    items.add(header(R.string.XgramHeaderGroupsChannels));
    addRows(items, toggle(R.id.btn_xgramR7ChannelReactions, R.string.XgramR7ChReactTitle, R.string.XgramR7ChReactSub));
    items.add(description(R.string.XgramR7ChReactInfo));
    addRows(items,
      toggle(R.id.btn_xgramReaders, R.string.XgramReaders, R.string.XgramReadersSub),
      toggle(R.id.btn_xgramChannelForwardButton, R.string.XgramChannelForwardButton, R.string.XgramChannelForwardButtonSub),
      toggle(R.id.btn_xgramSmallMute, R.string.XgramSmallMute, R.string.XgramSmallMuteSub),
      toggle(R.id.btn_xgramPullToNext, R.string.XgramPullToNext, R.string.XgramPullToNextSub),
      // The add button on a join request asks first, until "Approve, and don't ask again" is picked once
      toggle(R.id.btn_xgramApproveAlways, R.string.XgramJoinRequestConfirm, R.string.XgramJoinRequestConfirmInfo)
    );

    items.add(header(R.string.XgramHeaderProfiles));
    addRows(items,
      toggle(R.id.btn_xgramShowPeerIds, R.string.XgramShowPeerIds, R.string.XgramShowPeerIdsSub),
      toggle(R.id.btn_xgramProfileLocalTime, R.string.XgramProfileLocalTime, R.string.XgramProfileLocalTimeSub),
      link(R.id.btn_xgramProfileTab, R.string.XgramProfileTab),
      tgxToggle(R.id.btn_separateMedia, R.string.SeparateMediaTab) // Telegram X's: photos and videos as two shared media tabs
    );
  }

  /** Chats and messages › Gestures: swipes and double taps on a message. The same rows as the Compose page (compose/pages/GesturesPage.kt). */
  private void buildGestures (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramSwipeLeft, R.string.XgramSwipeLeft),
      link(R.id.btn_xgramSwipeRight, R.string.XgramSwipeRight),
      // Telegram X's Swipe actions and Quick Reaction: what else the two swipes offer
      link(R.id.btn_chatSwipes, R.string.XgramSwipeBuiltIn),
      link(R.id.btn_quick_reaction, R.string.XgramSwipeReactions)
    );
    items.add(description(R.string.XgramSwipeInfo));
    addRows(items,
      link(R.id.btn_xgramDoubleTapReact, R.string.XgramDoubleTapReceived), // Double tap on received messages
      link(R.id.btn_xgramDoubleTapOwn, R.string.XgramDoubleTapOwn), // and on your own
      link(R.id.btn_xgramDoubleTapReaction, R.string.XgramDoubleTapReaction), // the account's default reaction
      toggle(R.id.btn_xgramTextSelectDrag, R.string.XgramSelTextDrag, R.string.XgramSelTextDragSub), // Select text without the menu
      toggle(R.id.btn_xgramTapTimeDetails, R.string.XgramTapTimeDetails, R.string.XgramTapTimeDetailsSub),
      toggle(R.id.btn_xgramHoldVideoSpeed, R.string.XgramHoldSpeed, R.string.XgramHoldSpeedSub)
    );
  }

  /**
   * Chats and messages › Message box and sending: the message box's buttons and what typing does, then how messages are
   * sent, then Undo send. The same rows as the Compose page (compose/pages/MessageBoxPage.kt).
   */
  private void buildMessageBox (List<ListItem> items) {
    items.add(header(R.string.XgramMessageBox));
    addRows(items,
      link(R.id.btn_xgramInputButtons, R.string.XgramInputButtons),
      link(R.id.btn_xgramAttachTabs, R.string.XgramAttachTabs),
      toggle(R.id.btn_xgramFloatingBox, R.string.XgramFloatingBox, R.string.XgramFloatingBoxSub),
      toggle(R.id.btn_xgramTapToRecord, R.string.XgramTapToRecord, R.string.XgramTapToRecordSub)
    );
    items.add(description(R.string.XgramTapToRecordInfo));
    // The only Enter control: Telegram X's Interface › Send with Enter is hidden (XgramKeyboard.enterToSend)
    addRows(items, link(R.id.btn_xgramEnterToSend, R.string.XgramEnterToSend));
    items.add(description(R.string.XgramEnterToSendInfo));
    addRows(items,
      toggle(R.id.btn_xgramWordEmoji, R.string.XgramWordEmoji, R.string.XgramWordEmojiSub),
      toggle(R.id.btn_xgramMentionComma, R.string.XgramMentionComma, R.string.XgramMentionCommaSub),
      toggle(R.id.btn_xgramEmojiCategorySwipe, R.string.XgramEmojiCategorySwipe, R.string.XgramEmojiCategorySwipeSub), // the emoji panel's grid
      // Telegram X's two switches for typing (they were on Media, links and camera)
      tgxToggle(R.id.btn_hideChatKeyboard, R.string.HideChatKeyboard),
      tgxToggle(R.id.btn_markdown, R.string.EditMarkdown)
    );
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, XgramUi.markdownHint(this), false));

    items.add(header(R.string.XgramHeaderSending));
    addRows(items,
      toggle(R.id.btn_xgramPhotosHd, R.string.XgramPhotosHd, R.string.XgramPhotosHdSub),
      toggle(R.id.btn_xgramSilentVideoGif, R.string.XgramSilentVideoGif, R.string.XgramSilentVideoGifSub),
      tgxToggle(R.id.btn_mosaic, R.string.RememberAlbumSetting), // Telegram X's (it was on Media, links and camera)
      toggle(R.id.btn_xgramNoLinkPreviews, R.string.XgramNoLinkPreviews, R.string.XgramNoLinkPreviewsSub),
      toggle(R.id.btn_xgramStayOnSend, R.string.XgramStayOnSend, R.string.XgramStayOnSendSub)
    );

    items.add(header(R.string.XgramAskSend));
    addRows(items,
      toggle(R.id.btn_xgramAskSendStickers, R.string.XgramAskStickers, R.string.XgramAskSub),
      toggle(R.id.btn_xgramAskSendGifs, R.string.XgramAskGifs, R.string.XgramAskSub),
      toggle(R.id.btn_xgramAskSendVoice, R.string.XgramAskVoice, R.string.XgramAskVoiceSub)
    );

    // No header: the first row is called Undo send
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramUndoSend, R.string.XgramUndoSend),
      toggle(R.id.btn_xgramUndoSendBubbles, R.string.XgramUndoSendBubbles, R.string.XgramUndoSendBubblesSub),
      toggle(R.id.btn_xgramUndoSendNewest, R.string.XgramUndoSendNewest, R.string.XgramUndoSendNewestSub),
      toggle(R.id.btn_xgramUndoSendVoice, R.string.XgramUndoSendVoice, R.string.XgramUndoSendVoiceSub)
    );
    items.add(description(R.string.XgramUndoSendInfo));

    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, link(R.id.btn_xgramForwardDelete, 0, R.string.XgramHeaderForwardDelete, R.string.XgramForwardDeleteSub));
  }

  /** Message box and sending › Forwarding and deleting: also what the share sheet shows (compose/pages/ForwardDeletePage.kt). */
  private void buildForwardDelete (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramForwardSender, R.string.XgramFwdSetting), // Show sender, Hide sender or the last choice
      link(R.id.btn_xgramFavoriteChats, R.string.XgramFavoriteChats), // the first ones in the share sheet
      link(R.id.btn_xgramShareOptions, R.string.XgramShareOptions), // what holding Send shows in the share sheet, in order
      toggle(R.id.btn_xgramDeleteForEveryone, R.string.XgramDeleteForEveryone, R.string.XgramCheckedByDefault),
      link(R.id.btn_xgramUndoDelete, R.string.XgramUndoDelete)
    );
  }

  /** Chats and messages › Voice to text: the same choices as Expressive design's page (compose/pages/VoiceToTextPage.kt). */
  private void buildVoiceToText (List<ListItem> items) {
    items.add(header(R.string.XgramSpeechHeaderEngine));
    addRows(items,
      link(R.id.btn_xgramSpeechEngine, R.string.XgramSpeechEngine),
      link(R.id.btn_xgramSpeechLanguages, R.string.XgramSpeechLanguages),
      toggle(R.id.btn_xgramLiveCaptions, R.string.XgramLiveCaptions, R.string.XgramLiveCaptionsSub),
      toggle(R.id.btn_xgramSpeechOwn, R.string.XgramSpeechOwn, com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechOwnSub())
    );
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramSpeechEngineInfo, 0, speechEngineInfo(), false));
    com.fahadali.xgram.chats.XgramTidy.checkPhone(null); // whether "Tidy up with" offers Gemini Nano
    items.add(header(R.string.XgramTidyHeader));
    addRows(items,
      toggle(R.id.btn_xgramTidySpeech, R.string.XgramTidy, R.string.XgramTidySub),
      link(R.id.btn_xgramTidyEngine, R.string.XgramTidyEngine),
      toggle(R.id.btn_xgramTidyPhoneFirst, R.string.XgramTidyFirst, com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyFirstSub()),
      toggle(R.id.btn_xgramTidyLatin, R.string.XgramTidyLatin, R.string.XgramTidyLatinSub), // its text is set with the switch
      link(R.id.btn_xgramMyWords, R.string.XgramMyWords)
    );
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramTidyEngineInfo, 0, tidyEngineInfo(), false));
    items.add(header(R.string.XgramSpeechGemini));
    final List<ListItem> gemini = new ArrayList<>();
    gemini.add(link(R.id.btn_xgramSpeechGeminiKey, R.string.XgramSpeechGeminiKey));
    gemini.add(link(R.id.btn_xgramSpeechGeminiModel, R.string.XgramSpeechGeminiModel));
    gemini.add(link(R.id.btn_xgramSpeechGeminiGetKey, R.string.XgramSpeechGeminiGetKey));
    if (!XgramSettings.instance().geminiKey().isEmpty()) {
      gemini.add(link(R.id.btn_xgramSpeechGeminiRemove, R.string.XgramSpeechGeminiRemove).setTextColorId(org.thunderdog.challegram.theme.ColorId.textNegative));
    }
    addRows(items, gemini.toArray(new ListItem[0]));
    items.add(description(R.string.XgramSpeechGeminiInfo));
  }

  /** Chats and messages › XDrive: Saved Messages as a drive (compose/pages/XDriveSettingsPage.kt has the same rows). */
  private void buildXDrive (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      toggle(R.id.btn_xgramXDrive, R.string.XgramXDriveUse, R.string.XgramXDriveUseSub),
      toggle(R.id.btn_xgramXDriveOpensChat, R.string.XgramXDriveOpensChat, R.string.XgramXDriveOpensChatInfo),
      toggle(R.id.btn_xgramXDriveAutoSort, R.string.XgramXDriveAutoSort, R.string.XgramXDriveAutoSortSub),
      toggle(R.id.btn_xgramXDriveHideSecrets, R.string.XgramXDriveHideSecrets, R.string.XgramXDriveHideSecretsSub)
    );
    items.add(description(R.string.XgramXDriveInfo));
  }

  /** What each option does, over the options of a sheet: an option is one line, so a sentence after its name was cut off. */
  private static CharSequence optionInfos (String[] names, String[] infos) {
    android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
    for (int i = 0; i < names.length; i++) {
      if (i > 0) {
        b.append("\n\n");
      }
      int start = b.length();
      b.append(names[i]);
      b.setSpan(Lang.newBoldSpan(org.thunderdog.challegram.util.text.Text.needFakeBold(names[i])), start, b.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      b.append(": ").append(infos[i]);
    }
    return b;
  }

  /** The note under the engine: what it does, and that Gemini still needs its key. */
  private static String speechEngineInfo () {
    final XgramSettings settings = XgramSettings.instance();
    final int engine = settings.speechEngine();
    String info = Lang.getString(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechEngineInfo(engine));
    return engine == XgramSettings.SPEECH_GEMINI && settings.geminiKey().isEmpty() ? info + "\n\n" + Lang.getString(R.string.XgramSpeechGeminiKeyBelow) : info;
  }

  private static String tidyEngineInfo () {
    return Lang.getString(R.string.XgramTidyInfo) + "\n\n" + com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyEngineNote(XgramSettings.instance().tidyEngine());
  }

  private void updateTidyEngineInfo () {
    int index = adapter.indexOfViewById(R.id.btn_xgramTidyEngineInfo);
    if (index != -1 && adapter.getItems().get(index).setStringIfChanged(tidyEngineInfo())) {
      adapter.updateItem(index);
    }
  }

  private void updateSpeechEngineInfo () {
    int index = adapter.indexOfViewById(R.id.btn_xgramSpeechEngineInfo);
    if (index != -1 && adapter.getItems().get(index).setStringIfChanged(speechEngineInfo())) {
      adapter.updateItem(index);
    }
  }

  /**
   * Activity and reminders: Activity (com.fahadali.xgram.activity, every mention, reply and reaction in one place),
   * Later's snoozed chats (com.fahadali.xgram.later) and Check In's timer (com.fahadali.xgram.checkin, started from a
   * chat's ⋮ menu).
   */
  private void buildActivity (List<ListItem> items) {
    // No header: the switch says what it is.
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, toggle(R.id.btn_xgramActivityShow, R.string.XgramActivityShow, R.string.XgramActivityShowInfo));
    items.add(header(R.string.XgramHeaderInclude));
    addRows(items,
      toggle(R.id.btn_xgramActivityReactions, R.string.XgramActivityIncludeReactions, R.string.XgramActivityIncludeReactionsInfo),
      toggle(R.id.btn_xgramActivityMuted, R.string.XgramActivityIncludeMuted, R.string.XgramActivityIncludeMutedInfo),
      toggle(R.id.btn_xgramActivityDiscussion, R.string.XgramActivityIncludeDiscussion, R.string.XgramActivityIncludeDiscussionInfo),
      toggle(R.id.btn_xgramActivityLookBack, R.string.XgramActivityLookBack, R.string.XgramActivityLookBackInfo)
    );
    items.add(header(R.string.XgramHeaderWhereItShows));
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    addRows(items,
      toggle(R.id.btn_xgramActivityBadge, R.string.XgramActivityBadge, R.string.XgramActivityBadgeInfo),
      link(R.id.btn_xgramActivityNavBar, R.string.XgramActivityNavBar) // a tab of the bar, chosen on the bar's page
    );
    // The bell above the chat list: its only switch is on Header buttons
    items.add(description(expressive ? R.string.XgramActivityNavBarInfo : R.string.XgramActivityWhereInfo));
    addRows(items,
      link(R.id.btn_xgramActivityHidden, R.string.XgramActivityHiddenChats),
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramActivityClearAll, 0, R.string.XgramActivityClearAll)
        .setStringValue(Lang.getString(R.string.XgramActivityClearAllInfo))
        .setTextColorId(org.thunderdog.challegram.theme.ColorId.textNegative)
    );
    items.add(description(R.string.XgramActivityLocalNote));

    // Later: snoozed chats and reminders
    items.add(header(R.string.XgramLaterHeader));
    addRows(items,
      toggle(R.id.btn_xgramLaterRow, R.string.XgramLaterRowSetting, R.string.XgramLaterRowSettingSub),
      toggle(R.id.btn_xgramLaterRaise, R.string.XgramLaterRaise, R.string.XgramLaterRaiseSub),
      link(R.id.btn_xgramLaterWakeEarly, R.string.XgramLaterWakeEarly),
      link(R.id.btn_xgramLaterExact, R.string.XgramLaterExact),
      link(R.id.btn_xgramLaterChannel, 0, R.string.XgramLaterChannelLink, R.string.XgramLaterChannelLinkSub)
    );
  }

  /** Notifications and sounds › Quiet hours: no sounds at night, except from the people picked (compose/pages/QuietHoursPage.kt). */
  private void buildQuiet (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, toggle(R.id.btn_xgramQuiet, R.string.XgramQuietUse, R.string.XgramQuietUseSub));
    items.add(header(R.string.XgramQuietWhen));
    addRows(items, link(R.id.btn_xgramQuietTime, R.string.XgramQuietHours), link(R.id.btn_xgramQuietDays, R.string.XgramQuietDays));
    items.add(description(R.string.XgramQuietDaysInfo));
    items.add(header(R.string.XgramQuietWho));
    final List<ListItem> rows = new ArrayList<>();
    rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramQuietAdd, R.drawable.baseline_add_24, R.string.XgramQuietAdd));
    if (tdlib != null && section() == SECTION_QUIET) { // not for the settings search
      for (long chatId : com.fahadali.xgram.alerts.XgramQuietHours.PICKS.shown(tdlib)) {
        rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramQuietChat, com.fahadali.xgram.chats.XgramShareFavorites.icon(tdlib, chatId), com.fahadali.xgram.chats.XgramShareFavorites.title(tdlib, chatId, quietLoaded), false).setLongId(chatId));
      }
    }
    addRows(items, rows.toArray(new ListItem[0]));
    items.add(description(R.string.XgramQuietWhoInfo));
    addRows(items, toggle(R.id.btn_xgramQuietCalls, R.string.XgramQuietCalls, R.string.XgramQuietCallsSub));
    items.add(description(R.string.XgramQuietInfo));
  }

  private boolean quietLoaded; // the names of the people on the list are there

  private void rebuildQuiet () {
    if (adapter != null && !isDestroyed()) {
      adapter.setItems(buildSectionItems(section()), false);
    }
  }

  /** Which days the quiet hours start on: at least one. */
  private void showQuietDays () {
    final int[] week = com.fahadali.xgram.alerts.XgramQuietHours.week();
    final int days = XgramSettings.instance().quietDays();
    final ListItem[] items = new ListItem[week.length];
    for (int i = 0; i < week.length; i++) {
      // Option ids: the day + 1
      items[i] = new ListItem(ListItem.TYPE_CHECKBOX_OPTION, week[i] + 1, 0, com.fahadali.xgram.alerts.XgramQuietHours.dayName(week[i], android.icu.text.DateFormatSymbols.WIDE), com.fahadali.xgram.alerts.XgramQuietHours.hasDay(days, week[i]));
    }
    showSettings(new SettingsWrapBuilder(R.id.btn_xgramQuietDays)
      .addHeaderItem(Lang.getString(R.string.XgramQuietDaysInfo))
      .setRawItems(items)
      .setIntDelegate((settingsId, result) -> {
        int picked = 0;
        for (int day = 0; day < 7; day++) {
          if (result.get(day + 1) != 0) {
            picked |= 1 << day;
          }
        }
        if (picked == 0) {
          org.thunderdog.challegram.tool.UI.showToast(R.string.XgramQuietOneDay, android.widget.Toast.LENGTH_SHORT);
        } else if (adapter != null && !isDestroyed()) {
          XgramSettings.instance().setQuietDays(picked);
          adapter.updateValuedSettingById(R.id.btn_xgramQuietDays);
          adapter.updateValuedSettingById(R.id.btn_xgramQuiet);
        }
      }));
  }

  /** Notifications and sounds › Keyword alerts: words that notify in muted chats too (compose/pages/KeywordAlertsPage.kt). */
  private void buildKeywords (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, toggle(R.id.btn_xgramKeywordAlerts, R.string.XgramKeywordsUse, R.string.XgramKeywordsUseSub));
    items.add(header(R.string.XgramKeywordsWords));
    final List<ListItem> rows = new ArrayList<>();
    rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramKeywordAdd, R.drawable.baseline_add_24, R.string.XgramKeywordsAdd));
    for (String word : XgramSettings.instance().keywords()) {
      rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramKeyword, 0, word, false).setData(word));
    }
    addRows(items, rows.toArray(new ListItem[0]));
    items.add(description(R.string.XgramKeywordsWordsInfo));
    addRows(items,
      toggle(R.id.btn_xgramKeywordChannels, R.string.XgramKeywordsChannels, R.string.XgramKeywordsChannelsSub),
      link(R.id.btn_xgramKeywordSound, 0, R.string.XgramKeywordsSound, R.string.XgramKeywordsSoundSub)
    );
    items.add(description(R.string.XgramKeywordsInfo));
  }

  /** Notifications and sounds › Check In: a safety timer, started from a chat's ⋮ menu (compose/pages/CheckInPage.kt). */
  private void buildCheckIn (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramCheckInTimer, R.string.XgramCheckInTimer),
      link(R.id.btn_xgramCheckInGrace, R.string.XgramCheckInGrace),
      link(R.id.btn_xgramCheckInRadius, R.string.XgramCheckInRadius),
      toggle(R.id.btn_xgramCheckInLocation, R.string.XgramCheckInIncludeLocation, R.string.XgramCheckInLocationSub),
      toggle(R.id.btn_xgramCheckInBattery, R.string.XgramCheckInIncludeBattery),
      toggle(R.id.btn_xgramCheckInFollowUp, R.string.XgramCheckInFollowUp, R.string.XgramCheckInFollowUpSub)
    );
    items.add(description(R.string.XgramCheckInInfo));
  }

  private void buildTranslation (List<ListItem> items) {
    items.add(header(R.string.XgramHeaderService));
    addRows(items,
      link(R.id.btn_xgramTrProvider, R.string.XgramTrProvider),
      toggle(R.id.btn_xgramTrFallback, R.string.XgramTrFallback, R.string.XgramTrFallbackSub)
    );
    // The chosen AI or keyed service's address, key and model (the same rows as the Expressive page)
    switch (XgramSettings.instance().translateProvider()) {
      case com.fahadali.xgram.translate.XgramTranslator.PROVIDER_GEMINI:
        addRows(items, link(R.id.btn_xgramTrKey, R.string.XgramTrKey), link(R.id.btn_xgramTrModel, R.string.XgramTrModel));
        break;
      case com.fahadali.xgram.translate.XgramTranslator.PROVIDER_AI:
        addRows(items, link(R.id.btn_xgramTrAiUrl, R.string.XgramTrAiUrl), link(R.id.btn_xgramTrKey, R.string.XgramTrKey), link(R.id.btn_xgramTrModel, R.string.XgramTrModel));
        break;
      case com.fahadali.xgram.translate.XgramTranslator.PROVIDER_DEEPL:
        addRows(items, link(R.id.btn_xgramTrKey, R.string.XgramTrKey));
        break;
    }
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramTrProviderInfo, 0, com.fahadali.xgram.translate.XgramTranslator.info(XgramSettings.instance().translateProvider()), false));

    items.add(header(R.string.XgramHeaderAutoTranslate));
    addRows(items,
      link(R.id.btn_xgramTrTarget, R.string.XgramTrTarget),
      toggle(R.id.btn_xgramTrAutoAll, R.string.XgramTrAutoAll),
      toggle(R.id.btn_xgramTrList, R.string.XgramTrList, R.string.XgramTrListSub),
      toggle(R.id.btn_xgramTrSuggest, R.string.XgramTrSuggest, R.string.XgramTrSuggestSub)
    );
    items.add(description(R.string.XgramTrAutoAllInfo));

    // In the message menu: Telegram X's style (pop-up, inline or none), Translate always, and while there is a style,
    // Telegram X's Quick translate and Do not translate (its page lists the languages). One Translation page: Telegram X's
    // own page is only Do not translate now.
    items.add(header(R.string.XgramHeaderInMessageMenu));
    if (Settings.instance().getChatTranslateMode() == Settings.TRANSLATE_MODE_NONE) {
      addRows(items, link(R.id.btn_xgramTrStyle, R.string.XgramTrStyle));
    } else {
      addRows(items,
        link(R.id.btn_xgramTrStyle, R.string.XgramTrStyle),
        toggle(R.id.btn_xgramTrAlways, R.string.XgramTrAlways, R.string.XgramTrAlwaysSub)
      );
      items.add(description(R.string.XgramTrAlwaysInfo));
      addRows(items,
        toggle(R.id.btn_xgramTrQuick, R.string.QuickTranslate, R.string.QuickTranslateDesc),
        link(R.id.btn_xgramTrDoNotTranslate, R.string.DoNotTranslate)
      );
    }
  }

  /**
   * Ghost mode (SECTION_PRIVACY): the main screen's ghost button, the side menu switch and the Quick Settings tile open it.
   * Reading, typing, online status and sending only: screenshots, saving, the phone number and content capture are on
   * Privacy and Security › This device, hidden people on Filters.
   */
  private void buildPrivacy (List<ListItem> items) {
    // No header: the switch is called Ghost mode already.
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, toggle(R.id.btn_xgramGhostMode, R.drawable.baseline_ghost_24, R.string.XgramGhostModeToggle, R.string.XgramGhostModeSub));
    items.add(description(R.string.XgramGhostModeInfo));
    addRows(items, link(R.id.btn_xgramGhostTop, R.string.XgramGhostPlace));
    if (XgramGhost.hasSeveralAccounts()) {
      // Per account (AyuGram): with several accounts, ghost mode can be off for this one
      addRows(items, new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramGhostThisAccount, 0, R.string.XgramGhostThisAccount)
        .setStringValue(Lang.getString(R.string.XgramGhostThisAccountSub, tdlib.accountName())));
    }
    items.add(header(R.string.XgramHeaderReading));
    addRows(items,
      toggle(R.id.btn_xgramGhostDontRead, R.string.XgramGhostDontRead, R.string.XgramGhostDontReadSub),
      toggle(R.id.btn_xgramGhostReadOnSend, R.string.XgramGhostReadOnSend, R.string.XgramGhostReadOnSendSub),
      toggle(R.id.btn_xgramGhostLocalRead, R.string.XgramGhostLocalRead, R.string.XgramGhostLocalReadSub),
      toggle(R.id.btn_xgramGhostDontReadStories, R.string.XgramGhostDontReadStories, R.string.XgramGhostDontReadStoriesSub),
      toggle(R.id.btn_xgramGhostAskStories, R.string.XgramGhostAskStories, R.string.XgramGhostAskStoriesSub)
    );
    items.add(header(R.string.XgramHeaderTyping));
    addRows(items,
      toggle(R.id.btn_xgramGhostDontType, R.string.XgramGhostDontType, R.string.XgramGhostDontTypeSub),
      toggle(R.id.btn_xgramGhostTypingForStickers, R.string.XgramGhostTypingForStickers, R.string.XgramGhostTypingForStickersSub)
    );
    items.add(header(R.string.XgramHeaderOnlineStatus));
    addRows(items,
      toggle(R.id.btn_xgramGhostOffline, R.string.XgramGhostOffline, R.string.XgramGhostOfflineSub),
      toggle(R.id.btn_xgramGhostScheduleSend, R.string.XgramGhostScheduleSend, R.string.XgramGhostScheduleSendSub)
    );
    items.add(header(R.string.XgramHeaderSending));
    addRows(items, toggle(R.id.btn_xgramGhostSilent, R.string.XgramGhostSilent, R.string.XgramGhostSilentSub));

    items.add(description(R.string.XgramPrivacyInfo));
  }

  private void buildFilters (List<ListItem> items) {
    items.add(header(R.string.XgramHeaderHide));
    addRows(items,
      toggle(R.id.btn_xgramHideSponsored, R.string.XgramHideSponsored, R.string.XgramHideSponsoredSub),
      toggle(R.id.btn_xgramHideProxyChannel, R.string.XgramHideProxyChannel, R.string.XgramHideProxyChannelSub),
      toggle(R.id.btn_xgramHideBlocked, R.string.XgramHideBlocked, R.string.XgramHideBlockedSub),
      toggle(R.id.btn_xgramZalgoFilter, R.string.XgramZalgoFilter, R.string.XgramZalgoFilterSub)
    );
    items.add(header(R.string.XgramHeaderWords));
    addRows(items, link(R.id.btn_xgramFilters, R.string.XgramWordFilters));
    items.add(description(R.string.XgramFiltersInfo));
    items.add(header(R.string.XgramHeaderPeople));
    addRows(items, link(R.id.btn_xgramHiddenPeople, R.string.XgramShadowBanned));
    items.add(description(R.string.XgramShadowBanInfo));
  }

  private void buildHistory (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items, link(R.id.btn_xgramHistoryView, R.drawable.baseline_history_24, R.string.XgramHistoryView, R.string.XgramHistoryViewSub));
    items.add(header(R.string.XgramHeaderSaving));
    addRows(items,
      toggle(R.id.btn_xgramHistorySaveDeleted, R.string.XgramHistorySaveDeleted),
      toggle(R.id.btn_xgramHistorySaveMedia, R.string.XgramHistorySaveMedia, R.string.XgramHistorySaveMediaSub),
      toggle(R.id.btn_xgramHistorySaveEdits, R.string.XgramHistorySaveEdits),
      toggle(R.id.btn_xgramKeepViewOnce, R.string.XgramKeepViewOnce, R.string.XgramKeepViewOnceSub),
      link(R.id.btn_xgramHistoryRetention, R.string.XgramHistoryRetention)
    );
    items.add(description(R.string.XgramHistorySettingsInfo));
    items.add(header(R.string.XgramHeaderDisplay));
    addRows(items,
      toggle(R.id.btn_xgramHistoryRedDeleted, R.string.XgramHistoryRedDeleted, R.string.XgramHistoryRedDeletedSub),
      toggle(R.id.btn_xgramHistoryFadeDeleted, R.string.XgramHistoryFadeDeleted, R.string.XgramHistoryFadeDeletedSub)
    );
    items.add(header(R.string.XgramHeaderLastSeen));
    addRows(items, toggle(R.id.btn_xgramSaveLastSeen, R.string.XgramSaveLastSeen, R.string.XgramSaveLastSeenSub));
    items.add(description(R.string.XgramLastSeenInfo));
  }

  /**
   * The page's rows after a choice that brings some or takes some away: only those move, with Telegram X's own list
   * motion, and the others are filled again in place (the whole page was swapped, so they popped in and out).
   */
  private void showRows (List<ListItem> rows) {
    final List<ListItem> shown = adapter.getItems();
    final int oldCount = shown.size(), newCount = rows.size(), both = Math.min(oldCount, newCount);
    int top = 0;
    while (top < both && sameRow(shown.get(top), rows.get(top))) {
      top++;
    }
    int bottom = 0;
    while (bottom < both - top && sameRow(shown.get(oldCount - 1 - bottom), rows.get(newCount - 1 - bottom))) {
      bottom++;
    }
    final org.thunderdog.challegram.component.attach.CustomItemAnimator animator = new org.thunderdog.challegram.component.attach.CustomItemAnimator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR, 180L);
    animator.setSupportsChangeAnimations(false);
    getRecyclerView().setItemAnimator(animator);
    shown.clear();
    shown.addAll(rows);
    if (oldCount - top - bottom > 0) {
      adapter.notifyItemRangeRemoved(top, oldCount - top - bottom);
    }
    if (newCount - top - bottom > 0) {
      adapter.notifyItemRangeInserted(top, newCount - top - bottom);
    }
    if (top > 0) {
      adapter.notifyItemRangeChanged(0, top);
    }
    if (bottom > 0) {
      adapter.notifyItemRangeChanged(newCount - bottom, bottom);
    }
    removeItemAnimatorDelayed(); // the search swaps the whole list without one
  }

  private static boolean sameRow (ListItem a, ListItem b) {
    return a.getViewType() == b.getViewType() && a.getId() == b.getId() && a.getStringResource() == b.getStringResource();
  }

  /** Telegram, Google Translate or Yandex Translate; a third-party service asks once, saying the text goes to it. */
  private void showTranslateProviderOptions () {
    com.fahadali.xgram.translate.XgramTranslateProviderPicker.show(this, this::setTranslateProvider);
  }

  private void setTranslateProvider (int provider) {
    final int before = XgramSettings.instance().translateProvider();
    XgramSettings.instance().setTranslateProvider(provider);
    if (adapter.indexOfViewById(R.id.btn_xgramTrProvider) != -1 && (com.fahadali.xgram.translate.XgramTranslator.needsSetup(before) || com.fahadali.xgram.translate.XgramTranslator.needsSetup(provider))) {
      showRows(buildSectionItems(section())); // the service's key, model and address rows come and go
      return;
    }
    adapter.updateValuedSettingById(R.id.btn_xgramTrProvider);
    adapter.updateValuedSettingById(R.id.btn_xgramTrFallback);
    updateTranslateProviderInfo();
  }

  /** The key the chosen translation service uses. */
  private String translateKey () {
    final XgramSettings settings = XgramSettings.instance();
    switch (settings.translateProvider()) {
      case com.fahadali.xgram.translate.XgramTranslator.PROVIDER_GEMINI: return settings.geminiKey();
      case com.fahadali.xgram.translate.XgramTranslator.PROVIDER_DEEPL: return settings.translateDeeplKey();
      default: return settings.translateAiKey();
    }
  }

  /** The note under Translation service says who translates. */
  private void updateTranslateProviderInfo () {
    int index = adapter.indexOfViewById(R.id.btn_xgramTrProviderInfo);
    if (index != -1) {
      CharSequence info = com.fahadali.xgram.translate.XgramTranslator.info(XgramSettings.instance().translateProvider());
      if (adapter.getItems().get(index).setStringIfChanged(info)) {
        adapter.updateItem(index);
      }
    }
  }

  // Settings that depend on other settings (XgramSettingDeps)

  /** A row that only applies while another setting allows it: greyed, with the reason under its title (0: usable). */
  private static void setReason (SettingView view, @StringRes int reason) {
    if (reason != 0) {
      view.setData(reason);
    }
    view.setEnabled(reason == 0);
  }

  /** A note whose text follows other settings. */
  private void updateDescription (@IdRes int id, @StringRes int text) {
    int index = adapter.indexOfViewById(id);
    if (index != -1 && adapter.getItems().get(index).setStringIfChanged(text)) {
      adapter.updateItem(index);
    }
  }

  /** Activity locks its other rows while it is off. */
  private void updateActivityRows () {
    adapter.updateValuedSettingById(R.id.btn_xgramActivityReactions);
    adapter.updateValuedSettingById(R.id.btn_xgramActivityMuted);
    adapter.updateValuedSettingById(R.id.btn_xgramActivityDiscussion);
    adapter.updateValuedSettingById(R.id.btn_xgramActivityLookBack);
    adapter.updateValuedSettingById(R.id.btn_xgramActivityBadge);
    adapter.updateValuedSettingById(R.id.btn_xgramActivityNavBar);
  }

  /** Default profile tab: the shared media tab a profile opens on (First tab, Media, Files, Links, Music, Voice, GIFs). */
  private void showProfileTabOptions () {
    final int[] choices = XgramSettingDeps.PROFILE_TAB_CHOICES;
    final int current = XgramSettings.instance().profileTab();
    ListItem[] items = new ListItem[choices.length];
    for (int i = 0; i < choices.length; i++) {
      // Option ids: the index + 1; the group is the row's id
      items[i] = new ListItem(ListItem.TYPE_RADIO_OPTION, i + 1, 0, XgramSettingDeps.profileTabName(choices[i]), R.id.btn_xgramProfileTab, choices[i] == current);
    }
    showSettings(new SettingsWrapBuilder(R.id.btn_xgramProfileTab)
      .addHeaderItem(Lang.getString(R.string.XgramProfileTabInfo))
      .setRawItems(items)
      .setIntDelegate((settingsId, result) -> {
        int picked = result.get(R.id.btn_xgramProfileTab);
        if (picked >= 1 && picked <= choices.length) {
          XgramSettings.instance().setProfileTab(choices[picked - 1]);
        }
        if (adapter != null && !isDestroyed()) {
          adapter.updateValuedSettingById(R.id.btn_xgramProfileTab);
        }
      }));
  }

  /** App size (XgramAppSize): all of XGram smaller or bigger; OK with a new size restarts the app, as Font does. */
  private void showAppSizeOptions () {
    final int[] sizes = com.fahadali.xgram.appearance.XgramAppSize.SIZES;
    final int saved = XgramSettings.instance().appSize();
    ListItem[] items = new ListItem[sizes.length];
    for (int i = 0; i < sizes.length; i++) {
      // Option ids: the index + 1; the group is the row's id
      items[i] = new ListItem(ListItem.TYPE_RADIO_OPTION, i + 1, 0, com.fahadali.xgram.appearance.XgramAppSize.name(sizes[i]), R.id.btn_xgramAppSize, sizes[i] == saved);
    }
    showSettings(new SettingsWrapBuilder(R.id.btn_xgramAppSize)
      .addHeaderItem(Lang.getString(R.string.XgramAppSizeInfo))
      .setRawItems(items)
      .setIntDelegate((settingsId, result) -> {
        int picked = result.get(R.id.btn_xgramAppSize);
        if (picked >= 1 && picked <= sizes.length && sizes[picked - 1] != saved && !isDestroyed()) {
          XgramSettings.instance().setAppSize(sizes[picked - 1]);
          adapter.updateValuedSettingById(R.id.btn_xgramAppSize);
          org.thunderdog.challegram.tool.UI.post(() -> XgramApp.restart(context), 300);
        }
      }));
  }

  /** Two-pane layout and Split evenly lock the pane rows below them. */
  private void updatePaneRows () {
    adapter.updateValuedSettingById(R.id.btn_xgramPaneSplitEvenly);
    adapter.updateValuedSettingById(R.id.btn_xgramPaneResizable);
    adapter.updateValuedSettingById(R.id.btn_xgramFoldHingeSplit);
    updateDescription(R.id.btn_xgramPaneInfo, XgramSettingDeps.paneInfo());
  }

  private void buildBackup (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramExportSettings, R.drawable.baseline_share_24, R.string.XgramExportSettings, R.string.XgramExportSettingsSub),
      link(R.id.btn_xgramImportSettings, R.drawable.baseline_file_download_24, R.string.XgramImportSettings, R.string.XgramImportSettingsSub)
    );
    items.add(description(R.string.XgramBackupInfo));
    items.add(header(R.string.XgramCloudBackupHeader));
    addRows(items,
      toggle(R.id.btn_xgramCloudBackup, R.string.XgramCloudBackup, R.string.XgramCloudBackupSub),
      category(R.id.btn_xgramCloudBackupNow, R.drawable.baseline_cloud_24, R.string.XgramCloudBackupNow),
      category(R.id.btn_xgramCloudRestore, R.drawable.baseline_cloud_download_24, R.string.XgramCloudRestoreRow)
    );
    items.add(description(R.string.XgramCloudBackupInfo));
    addRows(items, new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramResetSettings, R.drawable.baseline_delete_24, R.string.XgramResetSettings).setTextColorId(org.thunderdog.challegram.theme.ColorId.textNegative));
  }

  private void buildUpdates (List<ListItem> items) {
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addRows(items,
      link(R.id.btn_xgramUpdateChannel, R.string.XgramUpdateChannel),
      link(R.id.btn_xgramUpdateMode, R.string.XgramUpdateMode)
    );
    items.add(description(XgramUpdates.testChatId() != 0 ? R.string.XgramUpdateChannelInfoTest : R.string.XgramUpdateChannelInfo));
    addRows(items,
      new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramUpdateCheck, R.drawable.baseline_system_update_24, R.string.CheckForUpdates),
      new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramUpdateInstalled, R.drawable.baseline_info_24, R.string.XgramUpdateInstalled)
    );
    items.add(description(XgramUpdates.channel() == XgramUpdates.CHANNEL_TEST ? R.string.XgramUpdateCheckInfoTest : R.string.XgramUpdateCheckInfo));
  }

  // Values

  /** The theme in use: a built-in one's name, or the name of an installed theme (XGram's themes are installed ones). */
  static String currentThemeName () { // XGram: package, for XgramComposeBridge
    try {
      int themeId = org.thunderdog.challegram.theme.ThemeManager.instance().currentThemeId();
      if (org.thunderdog.challegram.theme.ThemeManager.isCustomTheme(themeId)) {
        String name = Settings.instance().getCustomThemeName(org.thunderdog.challegram.theme.ThemeManager.resolveCustomThemeId(themeId));
        return name != null && !name.isEmpty() ? name : Lang.getString(R.string.ThemeCustom);
      }
      return Lang.getString(org.thunderdog.challegram.theme.ThemeManager.getBuiltinThemeName(themeId));
    } catch (RuntimeException e) { // a theme being edited has no name
      return Lang.getString(R.string.ThemeCustom);
    }
  }

  /** The emoji set, as Settings → Stickers and emoji shows it. */
  static CharSequence emojiSetName () { // XGram: package, for XgramComposeBridge
    if (com.fahadali.xgram.appearance.XgramSystemEmoji.isEnabled()) {
      return Lang.getString(R.string.XgramEmojiSystem);
    }
    Settings.EmojiPack emojiPack = Settings.instance().getEmojiPack();
    if (emojiPack == null || BuildConfig.EMOJI_BUILTIN_ID.equals(emojiPack.identifier)) {
      return Lang.getString(R.string.EmojiBuiltIn);
    }
    return emojiPack.displayName;
  }

  /** Telegram X's translation style, with the names its own page uses. */
  /** Telegram X's Do not translate, as its page shows it: the app language, or the languages picked. */
  public static String doNotTranslateSummary () {
    Settings tgx = Settings.instance();
    if (tgx.getChatDoNotTranslateMode() != Settings.DO_NOT_TRANSLATE_MODE_SELECTED) {
      return Lang.getLanguageName(tgx.getLanguage().packInfo.pluralCode, "");
    }
    String[] languages = tgx.getAllNotTranslatableLanguages();
    if (languages == null || languages.length == 0) {
      return Lang.getString(R.string.PickLanguages);
    }
    if (languages.length < 4) {
      StringBuilder builder = new StringBuilder();
      for (String lang : languages) {
        if (builder.length() > 0) {
          builder.append(", ");
        }
        builder.append(Lang.getLanguageName(lang, lang));
      }
      return builder.toString();
    }
    return Lang.plural(R.string.DoNotTranslateLanguages, languages.length).toString();
  }

  static @StringRes int translateStyleName () { // XGram: package, for XgramComposeBridge
    switch (Settings.instance().getChatTranslateMode()) {
      case Settings.TRANSLATE_MODE_INLINE: return R.string.ChatTranslateStyle2;
      case Settings.TRANSLATE_MODE_NONE: return R.string.XgramMainOff;
      case Settings.TRANSLATE_MODE_POPUP:
      default: return R.string.ChatTranslateStyle1;
    }
  }

  private static @StringRes int notificationIconName (int icon) {
    return icon == XgramSettings.NOTIFICATION_ICON_TELEGRAM_X ? R.string.XgramNotificationIconTelegramX : R.string.XgramNotificationIconXgram;
  }

  /** XGram's X or Telegram X's original glyph in the status bar, apart from the app icon. New notifications use it. */
  private void showNotificationIconOptions () {
    boolean telegramX = XgramSettings.instance().notificationIcon() == XgramSettings.NOTIFICATION_ICON_TELEGRAM_X;
    showSettings(new SettingsWrapBuilder(R.id.btn_xgramNotificationIcon)
      .addHeaderItem(Lang.getString(R.string.XgramNotificationIconInfo))
      .setRawItems(new ListItem[] {
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_xgramNotificationIconXgram, 0, R.string.XgramNotificationIconXgram, R.id.btn_xgramNotificationIcon, !telegramX),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_xgramNotificationIconTelegramX, 0, R.string.XgramNotificationIconTelegramX, R.id.btn_xgramNotificationIcon, telegramX)
      })
      .setIntDelegate((settingsId, result) -> {
        int picked = result.get(R.id.btn_xgramNotificationIcon);
        XgramSettings.instance().setNotificationIcon(picked == R.id.btn_xgramNotificationIconTelegramX ? XgramSettings.NOTIFICATION_ICON_TELEGRAM_X : XgramSettings.NOTIFICATION_ICON_XGRAM);
        if (adapter != null && !isDestroyed()) {
          adapter.updateValuedSettingById(R.id.btn_xgramNotificationIcon);
        }
      }));
  }

  static int messageMenuHiddenCount () { // XGram: package, for XgramComposeBridge
    int count = 0;
    for (com.fahadali.xgram.chats.XgramMessageMenu.Option option : com.fahadali.xgram.chats.XgramMessageMenu.OPTIONS) {
      // Only options the Message menu page lists (XDrive's Add to folder: while XDrive is on), so the count
      // never names a hidden option the user can't see there to show again
      if (com.fahadali.xgram.chats.XgramMessageMenu.isAvailable(option.key) && com.fahadali.xgram.chats.XgramMessageMenu.isHidden(option.key)) {
        count++;
      }
    }
    return count;
  }

  /**
   * About › Version: this build's version and how updates stand, the states Telegram X's main Settings shows on its
   * App updates row (XGram's own way in to App updates).
   */
  static String aboutVersionValue (AppUpdater updater) { // XGram: package, for XgramComposeBridge
    @StringRes int status;
    if (XgramUpdates.channel() == XgramUpdates.CHANNEL_OFF) {
      status = R.string.XgramAboutUpdatesOff;
    } else {
      switch (updater.state()) {
        case AppUpdater.State.CHECKING:
          status = R.string.XgramAboutUpdateChecking;
          break;
        case AppUpdater.State.AVAILABLE:
        case AppUpdater.State.DOWNLOADING:
          status = R.string.XgramAboutUpdateAvailable;
          break;
        case AppUpdater.State.READY_TO_INSTALL:
        case AppUpdater.State.INSTALLING:
          status = R.string.XgramAboutUpdateReady;
          break;
        case AppUpdater.State.NONE:
        default:
          status = R.string.XgramAboutUpToDate;
          break;
      }
    }
    return Lang.getString(R.string.XgramAboutVersionValue, com.fahadali.xgram.update.XgramVersion.name(), Lang.getString(status));
  }

  /** The "Check for updates" row follows the updater, as in Telegram X's own settings. */
  private void bindUpdateCheck (SettingView v, boolean isUpdate) {
    AppUpdater updater = context().appUpdater();
    if (XgramUpdates.channel() == XgramUpdates.CHANNEL_OFF) {
      v.setEnabledAnimated(false, isUpdate);
      v.setName(R.string.CheckForUpdates);
      return;
    }
    switch (updater.state()) {
      case AppUpdater.State.CHECKING:
        v.setEnabledAnimated(false, isUpdate);
        v.setName(R.string.CheckingForUpdates);
        break;
      case AppUpdater.State.AVAILABLE: {
        v.setEnabledAnimated(true, isUpdate);
        long bytesToDownload = updater.totalBytesToDownload() - updater.bytesDownloaded();
        if (bytesToDownload > 0) {
          v.setName(Lang.getStringBold(R.string.DownloadUpdateSize, Strings.buildSize(bytesToDownload)));
        } else {
          v.setName(R.string.DownloadUpdate);
        }
        break;
      }
      case AppUpdater.State.DOWNLOADING:
        v.setEnabledAnimated(false, isUpdate);
        v.setName(Lang.getDownloadProgress(updater.bytesDownloaded(), updater.totalBytesToDownload(), true));
        break;
      case AppUpdater.State.READY_TO_INSTALL:
        v.setEnabledAnimated(true, isUpdate);
        v.setName(R.string.InstallUpdate);
        break;
      case AppUpdater.State.NONE:
      case AppUpdater.State.INSTALLING:
      default:
        v.setEnabledAnimated(true, isUpdate);
        v.setName(R.string.CheckForUpdates);
        break;
    }
  }

  private void onUpdateCheckClick () {
    if (XgramUpdates.channel() == XgramUpdates.CHANNEL_OFF) {
      return;
    }
    AppUpdater updater = context().appUpdater();
    switch (updater.state()) {
      case AppUpdater.State.NONE:
        manualUpdateCheck = true;
        updater.checkForUpdatesNow();
        break;
      case AppUpdater.State.AVAILABLE:
        // XGram's update screen: the notes, the download and the install in one card
        if (!XgramUpdateScreen.show(this)) {
          updater.downloadUpdate();
        }
        break;
      case AppUpdater.State.READY_TO_INSTALL:
        if (!XgramUpdateScreen.install(this)) {
          updater.installUpdate();
        }
        break;
      default:
        break;
    }
  }

  private void showUpdateChannelOptions () {
    int[] channels = XgramUpdates.channels(); // Test builds only where the test channel is known
    String[] titles = new String[channels.length];
    for (int i = 0; i < channels.length; i++) {
      titles[i] = Lang.getString(XgramUpdates.channelName(channels[i]));
    }
    XgramChoice.show(this, Lang.getString(XgramUpdates.testChatId() != 0 ? R.string.XgramUpdateChannelInfoTest : R.string.XgramUpdateChannelInfo), titles, XgramChoice.indexOf(channels, XgramUpdates.channel()), (itemView, optionId) -> {
      int channel = channels[optionId - 1];
      if (channel != XgramUpdates.channel()) {
        XgramUpdates.setChannel(channel);
        AppUpdater updater = context().appUpdater();
        updater.resetXgramUpdate();
        if (channel != XgramUpdates.CHANNEL_OFF && updater.state() == AppUpdater.State.NONE) {
          manualUpdateCheck = true;
          updater.checkForUpdatesNow();
        }
        updateUpdateRows();
      }
      return true;
    });
  }

  private void showUpdateModeOptions () {
    if (XgramUpdates.channel() == XgramUpdates.CHANNEL_OFF) {
      return;
    }
    int[] modes = {Settings.AUTO_UPDATE_MODE_PROMPT, Settings.AUTO_UPDATE_MODE_WIFI_ONLY, Settings.AUTO_UPDATE_MODE_ALWAYS, Settings.AUTO_UPDATE_MODE_NEVER};
    String[] titles = new String[modes.length];
    for (int i = 0; i < modes.length; i++) {
      titles[i] = Lang.getString(XgramUpdates.modeName(modes[i]));
    }
    XgramChoice.show(this, null, titles, XgramChoice.indexOf(modes, Settings.instance().getAutoUpdateMode()), (itemView, optionId) -> {
      Settings.instance().setAutoUpdateMode(modes[optionId - 1]);
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateMode);
      return true;
    });
  }

  private void updateUpdateRows () {
    if (adapter != null) {
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateChannel);
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateMode);
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateCheck);
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateInstalled);
    }
  }

  @Override
  public void onAppUpdateStateChanged (int state, int oldState, boolean isApk) {
    if (isDestroyed()) {
      return;
    }
    if (manualUpdateCheck && oldState == AppUpdater.State.CHECKING) {
      manualUpdateCheck = false;
      if (state == AppUpdater.State.NONE) {
        // Not a toast: the card says it's up to date (or why the check failed) and shows what's in this build
        com.fahadali.xgram.update.XgramUpdateScreen.upToDate(this, XgramUpdates.lastError());
      }
    }
    if (adapter != null) {
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateCheck);
      adapter.updateValuedSettingById(R.id.btn_xgramAboutVersion);
    }
  }

  @Override
  public void onAppUpdateDownloadProgress (long bytesDownloaded, long totalBytesToDownload) {
    if (adapter != null && !isDestroyed()) {
      adapter.updateValuedSettingById(R.id.btn_xgramUpdateCheck);
    }
  }

  @Override
  public void destroy () {
    super.destroy();
    context().appUpdater().removeListener(this);
  }

  private void updateGhostToggles () {
    adapter.updateValuedSettingById(R.id.btn_xgramGhostMode);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostDontRead);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostReadOnSend);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostLocalRead);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostDontReadStories);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostAskStories);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostDontType);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostOffline);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostTypingForStickers);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostScheduleSend);
    adapter.updateValuedSettingById(R.id.btn_xgramGhostSilent);
  }

  private static boolean isValueRow (int viewType) {
    switch (viewType) {
      case ListItem.TYPE_SETTING:
      case ListItem.TYPE_RADIO_SETTING:
      case ListItem.TYPE_VALUED_SETTING_COMPACT:
      case ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER:
        return true;
    }
    return false;
  }

  /**
   * Every value and switch the page shows, again: a page further in, another screen (the side menu, Telegram X's own
   * pages, the Quick Settings tile) or the result of a search may have changed them. Covers search results too.
   */
  private void refreshValues () {
    List<ListItem> shown = adapter.getItems();
    for (int i = 0; i < shown.size(); i++) {
      ListItem item = shown.get(i);
      if (item.getId() != 0 && isValueRow(item.getViewType())) {
        adapter.updateValuedSettingByPosition(i);
      }
    }
    if (!showingResults) {
      updateTranslateProviderInfo();
      updateDescription(R.id.btn_xgramPaneInfo, XgramSettingDeps.paneInfo());
    }
  }

  @Override
  public void onFocus () {
    super.onFocus();
    if (adapter != null) {
      refreshValues();
      if (highlightId != 0) {
        int id = highlightId;
        highlightId = 0;
        XgramSettingsSearch.flash(getRecyclerView(), adapter.indexOfViewById(id));
      }
    }
  }

  // Search

  @Override
  protected int getMenuId () {
    return R.id.menu_search;
  }

  @Override
  protected int getSearchMenuId () {
    return R.id.menu_clear;
  }

  @Override
  protected int getSearchHint () {
    return R.string.XgramSettingsSearchHint;
  }

  @Override
  protected void onEnterSearchMode () {
    super.onEnterSearchMode();
    searchIndex = buildSearchIndex();
  }

  /** Every setting, Telegram X's too; XGram's rows read from this controller's own page lists. */
  private com.fahadali.xgram.search.SearchIndex buildSearchIndex () {
    return com.fahadali.xgram.search.SettingsSearchEngine.build(this, com.fahadali.xgram.search.SettingsSearch.ORIGIN_XGRAM, XgramComposeBridge.searchHits(this));
  }

  @Override
  protected void onSearchInputChanged (String query) {
    super.onSearchInputChanged(query);
    if (adapter == null) {
      return;
    }
    if (query.trim().isEmpty()) {
      showPage();
      return;
    }
    if (searchIndex == null) {
      searchIndex = buildSearchIndex();
    }
    showingResults = true;
    adapter.setItems(XgramSettingsSearch.buildHitResults(com.fahadali.xgram.search.SettingsSearchEngine.search(searchIndex, query)), false);
    scrollToTop();
  }

  @Override
  protected void onLeaveSearchMode () {
    super.onLeaveSearchMode();
    showPage();
    searchIndex = null;
  }

  private void showPage () {
    if (showingResults && adapter != null) {
      showingResults = false;
      adapter.setItems(buildSectionItems(section()), false);
      scrollToTop();
    }
  }

  private void scrollToTop () {
    ((LinearLayoutManager) getRecyclerView().getLayoutManager()).scrollToPositionWithOffset(0, 0);
  }

  /** A tap on a search result. Returns false to let onClick run the row's own action (the result's switch, or main-page rows). */
  private boolean onSearchResultClick (View v) {
    if (!showingResults || !(v.getTag() instanceof ListItem)) {
      return false;
    }
    ListItem item = (ListItem) v.getTag();
    if (item.getData() instanceof com.fahadali.xgram.search.SearchEntry) {
      // A Telegram X setting: its page opens in this stack and points at the row (Night mode's switch flips here)
      com.fahadali.xgram.search.SearchEntry result = (com.fahadali.xgram.search.SearchEntry) item.getData();
      com.fahadali.xgram.search.InlineToggle toggle = result.getToggle();
      if (toggle != null && isSwitchTouch(v)) {
        adapter.toggleView(v);
        toggle.getToggle().invoke();
        return true;
      }
      preventLeavingSearchMode();
      com.fahadali.xgram.search.SettingsSearchOpen.open(this, result, true);
      return true;
    }
    if (!(item.getData() instanceof XgramSettingsSearch.Entry)) {
      return false;
    }
    XgramSettingsSearch.Entry entry = (XgramSettingsSearch.Entry) item.getData();
    if (entry.isToggle && !item.getBoolValue() && isSwitchTouch(v)) {
      return false; // flip it right here (getBoolValue = locked by another switch)
    }
    XgramSettings.instance().addSearchRecent(XgramSettingsSearch.recentKey(entry));
    if (entry.subPage != 0) {
      // A row of a page further in (Side Menu, Message menu, ...): open that page and point at the row.
      preventLeavingSearchMode();
      RecyclerViewController<?> c = openSubPage(entry.subPage);
      navigateTo(c);
      XgramSettingsSearch.flashWhenShown(c, entry);
      return true;
    }
    if (entry.section == SECTION_MAIN) {
      preventLeavingSearchMode(); // come back to the results
      return false; // sections, What's new, About: same action as on the main page
    }
    if (entry.section == section()) {
      closeSearchMode(() -> {
        if (!isDestroyed()) {
          XgramSettingsSearch.flash(getRecyclerView(), adapter.indexOfViewById(entry.id));
        }
      });
      return true;
    }
    preventLeavingSearchMode();
    navigateTo(section(context, tdlib, entry.section, entry.id));
    return true;
  }

  private boolean isSwitchTouch (View v) {
    if (v != lastTouchView || !(v instanceof SettingView)) {
      return false;
    }
    TogglerView toggler = ((SettingView) v).getToggler();
    if (toggler == null) {
      return false;
    }
    int slop = Screen.dp(12f);
    return lastTouchX >= toggler.getLeft() - slop && lastTouchX <= toggler.getRight() + slop;
  }

  @Override
  public void onClick (View v) {
    if (onSearchResultClick(v)) { // settings search: opened the row's page
      return;
    }
    XgramSettings settings = XgramSettings.instance();
    @IdRes int id = v.getId();
    boolean wasOffline = settings.ghostOffline();
    if (id == R.id.btn_xgramGhostAskStories) {
      if (!settings.ghostDontReadStories()) {
        settings.setGhostAskStories(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramGhostThisAccount) {
      XgramGhost.setOnFor(tdlib.id(), adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramGhostMode) {
      settings.setGhostModeEnabled(!settings.isGhostModeEnabled());
    } else if (id == R.id.btn_xgramGhostDontRead) {
      settings.setGhostDontRead(!settings.ghostDontRead());
    } else if (id == R.id.btn_xgramGhostReadOnSend) {
      if (!settings.ghostDontRead()) {
        return;
      }
      settings.setGhostReadOnSend(!settings.ghostReadOnSend());
    } else if (id == R.id.btn_xgramGhostLocalRead) {
      if (!settings.ghostDontRead()) {
        return;
      }
      settings.setGhostLocalRead(!settings.ghostLocalRead());
    } else if (id == R.id.btn_xgramGhostDontReadStories) {
      settings.setGhostDontReadStories(!settings.ghostDontReadStories());
    } else if (id == R.id.btn_xgramGhostTypingForStickers) {
      settings.setGhostTypingForStickers(!settings.ghostTypingForStickers());
    } else if (id == R.id.btn_xgramGhostDontType) {
      settings.setGhostDontType(!settings.ghostDontType());
    } else if (id == R.id.btn_xgramGhostOffline) {
      settings.setGhostOffline(!settings.ghostOffline());
    } else if (id == R.id.btn_xgramGhostSilent) {
      if (!XgramSettingDeps.ghostSilentEnabled()) {
        return;
      }
      settings.setGhostSilent(!settings.ghostSilent());
    } else if (id == R.id.btn_xgramGhostScheduleSend) {
      if (!settings.ghostOffline()) {
        return;
      }
      settings.setGhostScheduleSend(!settings.ghostScheduleSend());
    } else if (id == R.id.btn_xgramHistorySaveDeleted) {
      settings.setHistorySaveDeleted(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramHistorySaveMedia);
      adapter.updateValuedSettingById(R.id.btn_xgramHistoryRedDeleted);
      adapter.updateValuedSettingById(R.id.btn_xgramHistoryFadeDeleted);
      return;
    } else if (id == R.id.btn_xgramHistorySaveMedia) {
      if (settings.historySaveDeleted()) {
        settings.setHistorySaveMedia(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramHistorySaveEdits) {
      settings.setHistorySaveEdits(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramKeepViewOnce) {
      settings.setKeepViewOnce(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramHistoryFadeDeleted) {
      if (XgramSettingDeps.historyRedDeletedEnabled()) {
        settings.setHistoryFadeDeleted(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramHistoryRedDeleted) {
      if (XgramSettingDeps.historyRedDeletedEnabled()) {
        settings.setHistoryRedDeleted(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramHideSponsored) {
      settings.setHideSponsored(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramShowPeerIds) {
      settings.setShowPeerIds(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramSaveLastSeen) {
      settings.setSaveLastSeen(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramShowSeconds) {
      settings.setShowSeconds(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramHideMediaTime) {
      settings.setHideMediaTime(adapter.toggleView(v));
      XgramUi.invalidateAll(context());
      return;
    } else if (id == R.id.btn_xgramPlainTimeBottom) {
      settings.setPlainTimeAtBottom(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramBubblesChats) {
      tdlib.settings().setChatStyle(adapter.toggleView(v) ? org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_BUBBLES : org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_MODERN);
      return;
    } else if (id == R.id.btn_xgramBubblesChannels) {
      tdlib.settings().setForcePlainModeInChannels(!adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramShortMenus) {
      settings.setShortMenus(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramAvatarTint) {
      settings.setAvatarTint(adapter.toggleView(v));
      XgramUi.invalidateAll(context);
      return;
    } else if (id == R.id.btn_xgramSettingsPhoto) {
      settings.setSettingsPhoto(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramFrostedBars) {
      settings.setFrostedBars(adapter.toggleView(v));
      XgramUi.invalidateAll(context);
      return;
    } else if (id == R.id.btn_reduceMotion) {
      Settings.instance().setReduceMotion(adapter.toggleView(v));
      XgramUi.invalidateAll(context); // the chat list's snow next to this page starts or stops
      return;
    } else if (id == R.id.btn_xgramAppSize) {
      showAppSizeOptions();
      return;
    } else if (id == R.id.btn_xgramChatFabsAvatarShape) {
      settings.setChatFabsAvatarShape(adapter.toggleView(v));
      // Open chats (the other pane) redraw now; their buttons take the shape before they draw (CircleButton.draw)
      com.fahadali.xgram.XgramUi.invalidateAll(context);
      return;
    } else if (id == R.id.btn_xgramMatchIconPack) {
      settings.setMatchIconPack(adapter.toggleView(v));
      com.fahadali.xgram.XgramUi.invalidateAll(context); // every avatar on screen
      return;
    } else if (id == R.id.btn_xgramBotButtonIcons) {
      settings.setBotButtonIcons(adapter.toggleView(v));
      // The icon slot is the same either way (XgramBotButtonLabel): open chats only need a redraw
      com.fahadali.xgram.XgramUi.invalidateAll(context);
      return;
    } else if (id == R.id.btn_xgramTapTimeDetails) {
      settings.setTapTimeForDetails(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTextSelectDrag) {
      settings.setTextSelectDrag(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramDoubleTapReact || id == R.id.btn_xgramDoubleTapOwn) {
      final boolean own = id == R.id.btn_xgramDoubleTapOwn;
      com.fahadali.xgram.chats.XgramSwipeActions.showDoubleTapPicker(this, own, () -> {
        adapter.updateValuedSettingById(id);
        adapter.updateValuedSettingById(R.id.btn_xgramDoubleTapReaction); // used only while a double tap reacts
      });
      return;
    } else if (id == R.id.btn_xgramDoubleTapReaction) {
      // The account's default reaction, picked in Telegram X's reaction grid (one choice)
      if (settings.doubleTapReacts()) {
        navigateTo(com.fahadali.xgram.chats.XgramDoubleTapReaction.newPicker(context, tdlib));
      }
      return;
    } else if (id == R.id.btn_xgramEmojiCategorySwipe) {
      settings.setEmojiCategorySwipe(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramNoLinkPreviews) {
      settings.setNoLinkPreviews(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramLimitMessageWidth) {
      settings.setLimitMessageWidth(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramFoldHingeSplit) {
      if (!XgramSettingDeps.twoPaneOptionsEnabled()) {
        return;
      }
      settings.setFoldHingeSplit(adapter.toggleView(v));
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update();
      }
      return;
    } else if (id == R.id.btn_xgramFoldTabletop) {
      settings.setFoldTabletop(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramPaneSplitEvenly) {
      if (!XgramSettingDeps.twoPaneOptionsEnabled()) {
        return;
      }
      settings.setPaneSplitEvenly(adapter.toggleView(v));
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update();
      }
      updatePaneRows();
      return;
    } else if (id == R.id.btn_xgramPaneResizable) {
      if (!XgramSettingDeps.paneResizableEnabled()) {
        return;
      }
      settings.setPaneResizable(adapter.toggleView(v));
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update();
      }
      return;
    } else if (id == R.id.btn_xgramDragDrop) {
      settings.setDragDrop(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramOpenBeside) {
      settings.setOpenBeside(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramDeleteForEveryone) {
      settings.setDeleteForEveryoneByDefault(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramAiTools) {
      settings.setAiTools(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrAlways) {
      settings.setTranslateAlways(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrFallback) {
      if (!com.fahadali.xgram.translate.XgramTranslator.isThirdParty(settings.translateProvider())) {
        return; // Telegram itself has nothing to fall back to
      }
      settings.setTranslateFallback(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrProvider) {
      showTranslateProviderOptions();
      return;
    } else if (id == R.id.btn_xgramTrKey) {
      final int provider = settings.translateProvider();
      final boolean gemini = provider == com.fahadali.xgram.translate.XgramTranslator.PROVIDER_GEMINI;
      final int hint = gemini ? R.string.XgramSpeechGeminiKeyHint : provider == com.fahadali.xgram.translate.XgramTranslator.PROVIDER_DEEPL ? R.string.XgramTrDeeplKeyHint : R.string.XgramTrAiKeyHint;
      openInputAlert(Lang.getString(R.string.XgramTrKey), Lang.getString(hint), R.string.Save, R.string.Cancel, translateKey(), (inputView, result) -> {
        if (gemini) {
          settings.setGeminiKey(result.trim()); // the app's one Gemini key (Voice to text, XDrive)
        } else if (provider == com.fahadali.xgram.translate.XgramTranslator.PROVIDER_DEEPL) {
          settings.setTranslateDeeplKey(result);
        } else {
          settings.setTranslateAiKey(result);
        }
        adapter.updateValuedSettingById(R.id.btn_xgramTrKey);
        return true;
      }, true);
      return;
    } else if (id == R.id.btn_xgramTrAiUrl) {
      openInputAlert(Lang.getString(R.string.XgramTrAiUrl), Lang.getString(R.string.XgramTrAiUrlHint), R.string.Save, R.string.Cancel, settings.translateAiUrl(), (inputView, result) -> {
        settings.setTranslateAiUrl(result);
        adapter.updateValuedSettingById(R.id.btn_xgramTrAiUrl);
        return true;
      }, true);
      return;
    } else if (id == R.id.btn_xgramTrModel) {
      if (settings.translateProvider() == com.fahadali.xgram.translate.XgramTranslator.PROVIDER_GEMINI) {
        final java.util.List<String> models = com.fahadali.xgram.compose.pages.TranslationPageKt.getTRANSLATE_GEMINI_MODELS();
        final String[] titles = new String[models.size()], infos = new String[models.size()];
        for (int i = 0; i < models.size(); i++) {
          titles[i] = com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechModelName(models.get(i));
          infos[i] = Lang.getString(com.fahadali.xgram.compose.pages.TranslationPageKt.translateGeminiModelInfo(models.get(i)));
        }
        XgramChoice.show(this, optionInfos(titles, infos), titles, models.indexOf(settings.translateGeminiModel()), (itemView, optionId) -> {
          settings.setTranslateGeminiModel(models.get(optionId - 1));
          adapter.updateValuedSettingById(R.id.btn_xgramTrModel);
          return true;
        });
      } else {
        openInputAlert(Lang.getString(R.string.XgramTrModel), Lang.getString(R.string.XgramTrAiModelHint), R.string.Save, R.string.Cancel, settings.translateAiModel(), (inputView, result) -> {
          settings.setTranslateAiModel(result);
          adapter.updateValuedSettingById(R.id.btn_xgramTrModel);
          return true;
        }, true);
      }
      return;
    } else if (id == R.id.btn_xgramTrTarget) {
      navigateTo(new com.fahadali.xgram.chats.XgramTranslateTargetController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramTrAutoAll) {
      settings.setTranslateAutoAll(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrList) {
      settings.setTranslateList(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrSuggest) {
      settings.setTranslateSuggest(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrStyle) {
      // Telegram X's translation style; Quick translate and Do not translate come and go with it
      final int[] modes = {Settings.TRANSLATE_MODE_POPUP, Settings.TRANSLATE_MODE_INLINE, Settings.TRANSLATE_MODE_NONE};
      final String[] titles = {Lang.getString(R.string.ChatTranslateStyle1), Lang.getString(R.string.ChatTranslateStyle2), Lang.getString(R.string.XgramMainOff)};
      XgramChoice.show(this, Lang.getString(R.string.XgramTrStyleInfo), titles, XgramChoice.indexOf(modes, Settings.instance().getChatTranslateMode()), (itemView, optionId) -> {
        Settings.instance().setChatTranslateMode(modes[optionId - 1]);
        showRows(buildSectionItems(section()));
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramTrQuick) {
      Settings.instance().setUseQuickTranslation(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramTrDoNotTranslate) {
      navigateTo(new org.thunderdog.challegram.ui.SettingsLanguageTranslateController(context, tdlib)); // the languages
      return;
    } else if (id == R.id.btn_xgramPhotosHd) {
      settings.setPhotosHd(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramMentionComma) {
      settings.setMentionComma(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramWordEmoji) {
      settings.setWordEmoji(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramSilentVideoGif) {
      settings.setSilentVideosAsGifs(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramStayOnSend) {
      settings.setStayOnSend(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramAskSendStickers) {
      settings.setAskSendStickers(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramAskSendGifs) {
      settings.setAskSendGifs(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramAskSendVoice) {
      settings.setAskSendVoice(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramFloatingBox) {
      settings.setFloatingBox(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramTapToRecord) {
      if (XgramSettingDeps.tapToRecordEnabled()) {
        settings.setTapToRecord(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramCheckInTimer || id == R.id.btn_xgramCheckInGrace) {
      final boolean timer = id == R.id.btn_xgramCheckInTimer;
      final int[] choices = timer ? XgramSettings.CHECK_IN_TIMERS : XgramSettings.CHECK_IN_GRACES;
      String[] titles = new String[choices.length];
      for (int i = 0; i < choices.length; i++) {
        titles[i] = com.fahadali.xgram.checkin.XgramCheckInSheet.durationName(choices[i]);
      }
      // The row's line shows the value, so the alert delay's subtitle heads its choices.
      XgramChoice.show(this, timer ? null : Lang.getString(R.string.XgramCheckInGraceSub), titles, XgramChoice.indexOf(choices, timer ? settings.checkInTimer() : settings.checkInGrace()), (itemView, optionId) -> {
        if (timer) {
          settings.setCheckInTimer(choices[optionId - 1]);
        } else {
          settings.setCheckInGrace(choices[optionId - 1]);
        }
        adapter.updateValuedSettingById(timer ? R.id.btn_xgramCheckInTimer : R.id.btn_xgramCheckInGrace);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramCheckInRadius) {
      final int[] radii = XgramSettings.CHECK_IN_RADII;
      String[] titles = new String[radii.length];
      for (int i = 0; i < radii.length; i++) {
        titles[i] = com.fahadali.xgram.checkin.XgramCheckInSheet.radiusName(radii[i]);
      }
      XgramChoice.show(this, null, titles, XgramChoice.indexOf(radii, settings.checkInRadius()), (itemView, optionId) -> {
        settings.setCheckInRadius(radii[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramCheckInRadius);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramCheckInLocation) {
      settings.setCheckInLocation(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramCheckInFollowUp); // follows the switch
      return;
    } else if (id == R.id.btn_xgramCheckInBattery) {
      settings.setCheckInBattery(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramCheckInFollowUp) {
      if (settings.checkInLocation()) {
        settings.setCheckInFollowUp(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramEnterToSend) {
      int[] modes = {XgramSettings.ENTER_TO_SEND_AUTO, XgramSettings.ENTER_TO_SEND_ON, XgramSettings.ENTER_TO_SEND_OFF};
      String[] titles = new String[modes.length];
      for (int i = 0; i < modes.length; i++) {
        titles[i] = com.fahadali.xgram.layout.XgramKeyboard.enterToSendName(modes[i]);
      }
      XgramChoice.show(this, null, titles, XgramChoice.indexOf(modes, settings.enterToSend()), (itemView, optionId) -> {
        settings.setEnterToSend(modes[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramEnterToSend);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramUndoSend) {
      final int[] delays = XgramSettings.UNDO_SEND_SECONDS;
      String[] titles = new String[delays.length];
      for (int i = 0; i < delays.length; i++) {
        titles[i] = com.fahadali.xgram.chats.XgramUndoSend.delayName(delays[i]);
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramUndoSendChoiceInfo), titles, XgramChoice.indexOf(delays, settings.undoSendSeconds()), (itemView, optionId) -> {
        settings.setUndoSendSeconds(delays[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramUndoSend);
        adapter.updateValuedSettingById(R.id.btn_xgramUndoSendBubbles); // locked while Undo send is off
        adapter.updateValuedSettingById(R.id.btn_xgramUndoSendNewest);
        adapter.updateValuedSettingById(R.id.btn_xgramUndoSendVoice);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramUndoSendBubbles) {
      if (XgramSettingDeps.undoSendOptionsEnabled()) {
        settings.setUndoSendBubbles(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramUndoSendNewest) {
      if (XgramSettingDeps.undoSendOptionsEnabled()) {
        settings.setUndoSendNewestOnly(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramUndoSendVoice) {
      if (XgramSettingDeps.undoSendVoiceEnabled()) {
        settings.setUndoSendVoice(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramInputButtons) {
      navigateTo(new com.fahadali.xgram.chats.XgramInputButtonsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramHeaderButtons) {
      navigateTo(new com.fahadali.xgram.chats.XgramHeaderButtonsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramArchiveMode) {
      // Telegram X's Hide from Chat List, per account: the chat list follows at once (ChatsController.onPreferenceChanged)
      String[] titles = {Lang.getString(R.string.XgramArchivePinned), Lang.getString(R.string.XgramArchiveHiddenValue)};
      XgramChoice.show(this, Lang.getString(R.string.XgramArchiveModeInfo), titles, tdlib.settings().needHideArchive() ? 1 : 0, (itemView, optionId) -> {
        tdlib.settings().setUserPreference(org.thunderdog.challegram.telegram.TdlibSettingsManager.PREFERENCE_HIDE_ARCHIVE, optionId == 2);
        adapter.updateValuedSettingById(R.id.btn_xgramArchiveMode);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramMergeCommunities) {
      settings.setMergeCommunities(adapter.toggleView(v));
      com.fahadali.xgram.chats.XgramCommunities.notifyAllAccounts(); // the setting is shared by every account
      return;
    } else if (id == R.id.btn_xgramForumTopicCount) {
      settings.setForumTopicCount(adapter.toggleView(v)); // the chat list follows by itself
      return;
    } else if (id == R.id.btn_xgramShowStories) {
      settings.setShowStories(adapter.toggleView(v)); // the same as the Compose page's switch
      return;
    } else if (id == R.id.btn_xgramChatListThumbs) {
      settings.setChatListThumbs(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramHideListEmojiStatus) {
      settings.setHideListEmojiStatus(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramChatCallButtons) {
      settings.setChatCallButtons(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramInactive) {
      navigateTo(com.fahadali.xgram.chats.XgramInactiveChats.page(context, tdlib));
      return;
    } else if (id == R.id.btn_archiveSettings) {
      // Telegram X's Archive settings (what stays archived, show as folder): on Chat list now, not Notifications
      navigateTo(new org.thunderdog.challegram.ui.SettingsArchiveChatListController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramLaterRow) {
      com.fahadali.xgram.later.XgramLater.setShowRow(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramLaterRaise) {
      com.fahadali.xgram.later.XgramLater.setRaiseWoken(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramLaterWakeEarly) {
      com.fahadali.xgram.later.XgramLater.showWakeEarlyPicker(this, () -> adapter.updateValuedSettingById(R.id.btn_xgramLaterWakeEarly));
      return;
    } else if (id == R.id.btn_xgramLaterExact) {
      com.fahadali.xgram.later.XgramLater.openExactRow(this);
      return;
    } else if (id == R.id.btn_xgramLaterChannel) {
      com.fahadali.xgram.later.XgramLater.openReminderChannelSettings(context());
      return;
    } else if (id == R.id.btn_xgramHideBlocked) {
      settings.setHideBlocked(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramZalgoFilter) {
      settings.setZalgoFilter(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramForwardSender) {
      // Forwarding: how the forward sheet starts (com.fahadali.xgram.chats.XgramForwardOptions)
      final int[] modes = com.fahadali.xgram.chats.XgramForwardOptions.DEFAULTS;
      String[] titles = new String[modes.length];
      for (int i = 0; i < modes.length; i++) {
        titles[i] = com.fahadali.xgram.chats.XgramForwardOptions.defaultName(modes[i]);
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramFwdSettingInfo), titles, XgramChoice.indexOf(modes, settings.forwardSender()), (itemView, optionId) -> {
        settings.setForwardSender(modes[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramForwardSender);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramSideMenu) {
      navigateTo(new XgramDrawerItemsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramListTitle) {
      final int[] modes = com.fahadali.xgram.layout.XgramListTitle.MODES;
      final String[] titles = new String[modes.length];
      for (int i = 0; i < modes.length; i++) {
        titles[i] = Lang.getString(com.fahadali.xgram.layout.XgramListTitle.nameOf(modes[i]));
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramListTitleInfo), titles, XgramChoice.indexOf(modes, settings.listTitle()), (itemView, optionId) -> {
        settings.setListTitle(modes[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramListTitle);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramHoldVideoSpeed) {
      settings.setHoldVideoSpeed(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramUndoDelete) {
      // Undo after deleting: off, chats, or chats and messages
      final String[] titles = {com.fahadali.xgram.chats.XgramUndoDelete.name(0), com.fahadali.xgram.chats.XgramUndoDelete.name(1), com.fahadali.xgram.chats.XgramUndoDelete.name(2)};
      XgramChoice.show(this, Lang.getString(R.string.XgramUndoDeleteInfo), titles, settings.undoDelete(), (itemView, optionId) -> {
        settings.setUndoDelete(optionId - 1);
        adapter.updateValuedSettingById(R.id.btn_xgramUndoDelete);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramCalmOnSaver) {
      settings.setCalmOnSaver(adapter.toggleView(v));
      XgramUi.invalidateAll(context);
      return;
    } else if (id == R.id.btn_xgramSmallMute) {
      settings.setSmallMute(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramListLines) {
      settings.setListLines(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramHideProxyChannel) {
      settings.setHideProxyChannel(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramHideFab) {
      // New chat button: at the side, with the navigation bar (Expressive design's, while it is on) or hidden
      final int[] modes = XgramSettingDeps.newChatButtonChoices();
      String[] titles = new String[modes.length];
      for (int i = 0; i < modes.length; i++) {
        titles[i] = Lang.getString(XgramSettingDeps.newChatButtonName(modes[i]));
      }
      XgramChoice.show(this, null, titles, XgramChoice.indexOf(modes, XgramSettingDeps.newChatButton()), (itemView, optionId) -> {
        XgramSettingDeps.setNewChatButton(modes[optionId - 1]);
        if (context.xgramTwoPane() != null) {
          context.xgramTwoPane().update(); // where the button goes; Hide reaches the chat list by itself
        }
        adapter.updateValuedSettingById(R.id.btn_xgramHideFab);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramConnectionStatusStart) {
      if (XgramSettingDeps.connectionStatusPositionEnabled()) {
        settings.setConnectionStatusAtStart(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramProfileTab) {
      showProfileTabOptions();
      return;
    } else if (id == R.id.btn_xgramChatLook) {
      org.thunderdog.challegram.ui.MessagesController c = new org.thunderdog.challegram.ui.MessagesController(context, tdlib);
      c.setArguments(new org.thunderdog.challegram.ui.MessagesController.Arguments(org.thunderdog.challegram.ui.MessagesController.PREVIEW_MODE_WALLPAPER, null, null));
      navigateTo(c);
      return;
    } else if (id == R.id.btn_xgramEmojiSet) {
      // Telegram X's emoji set picker (with XGram's System set); its only row, no longer on Stickers and emoji too.
      navigateTo(new org.thunderdog.challegram.ui.SettingsCloudEmojiController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramPullToNext) {
      settings.setPullToNext(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramChannelForwardButton) {
      settings.setChannelForwardButton(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramReaders) {
      settings.setMessageReaders(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramProfileLocalTime) {
      settings.setProfileLocalTime(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramXDrive) {
      settings.setXdrive(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramXDriveOpensChat);
      adapter.updateValuedSettingById(R.id.btn_xgramXDriveAutoSort);
      adapter.updateValuedSettingById(R.id.btn_xgramXDriveHideSecrets);
      return;
    } else if (id == R.id.btn_xgramXDriveOpensChat) {
      settings.setXdriveOpensChat(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramXDriveAutoSort) {
      settings.setXdriveAutoSort(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramXDriveHideSecrets) {
      settings.setXdriveHideSecrets(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramXDrivePage) {
      navigateTo(section(context, tdlib, SECTION_XDRIVE));
      return;
    } else if (id == R.id.btn_xgramActivityShow) {
      settings.setActivityOn(adapter.toggleView(v));
      updateActivityRows();
      return;
    } else if (id == R.id.btn_xgramActivityHidden) {
      navigateTo(new com.fahadali.xgram.activity.XgramActivityHiddenController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramActivityClearAll) {
      showOptions(Lang.getString(R.string.XgramActivityClearAllConfirm) + "\n\n" + Lang.getString(R.string.XgramActivityClearAllInfo),
        new int[] {R.id.btn_xgramActivityClearAllConfirm, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.XgramActivityClearAllButton), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL},
        new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_xgramActivityClearAllConfirm) {
            com.fahadali.xgram.activity.XgramActivityStore.instance().clearAll(tdlib.id());
            org.thunderdog.challegram.tool.UI.showToast(Lang.getString(R.string.XgramActivityAllCleared), android.widget.Toast.LENGTH_SHORT);
          }
          return true;
        });
      return;
    } else if (id == R.id.btn_xgramActivityNavBar) {
      // The bar's Activity tab is chosen with the other tabs, on the Navigation bar page
      if (XgramSettingDeps.activityOptionsEnabled()) {
        navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.NAV_BAR));
      }
      return;
    } else if (id == R.id.btn_xgramActivityReactions || id == R.id.btn_xgramActivityMuted || id == R.id.btn_xgramActivityDiscussion ||
      id == R.id.btn_xgramActivityLookBack || id == R.id.btn_xgramActivityBadge) {
      if (!XgramSettingDeps.activityOptionsEnabled()) {
        return; // the reason is under the title
      }
      boolean value = adapter.toggleView(v);
      if (id == R.id.btn_xgramActivityReactions) {
        settings.setActivityReactions(value);
      } else if (id == R.id.btn_xgramActivityMuted) {
        settings.setActivityMuted(value);
      } else if (id == R.id.btn_xgramActivityDiscussion) {
        settings.setActivityDiscussion(value);
      } else if (id == R.id.btn_xgramActivityLookBack) {
        settings.setActivityLookBack(value);
      } else {
        settings.setActivityBadge(value);
      }
      return;
    } else if (id == R.id.btn_xgramR7ChannelReactions) {
      settings.setChannelReactions(adapter.toggleView(v)); // open chats follow (MessagesController listens)
      return;
    } else if (id == R.id.btn_xgramApproveAlways) {
      settings.setJoinRequestApproveDirectly(!adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_separateMedia) {
      Settings.instance().setNeedSeparateMediaTab(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_hideChatKeyboard) {
      Settings.instance().setNeedHideChatKeyboardOnScroll(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_markdown) {
      Settings.instance().setNewSetting(Settings.SETTING_FLAG_EDIT_MARKDOWN, adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_mosaic) {
      Settings.instance().setRememberAlbumSetting(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramChatMenus) {
      navigateTo(section(context, tdlib, SECTION_CHAT_MENUS));
      return;
    } else if (id == R.id.btn_xgramGroupsProfiles) {
      navigateTo(section(context, tdlib, SECTION_GROUPS_PROFILES));
      return;
    } else if (id == R.id.btn_xgramGestures) {
      navigateTo(section(context, tdlib, SECTION_GESTURES));
      return;
    } else if (id == R.id.btn_xgramMessageBox) {
      navigateTo(section(context, tdlib, SECTION_MESSAGE_BOX));
      return;
    } else if (id == R.id.btn_xgramSpeech) {
      navigateTo(section(context, tdlib, SECTION_VOICE_TO_TEXT));
      return;
    } else if (id == R.id.btn_xgramLinkChatOptions || id == R.id.btn_xgramLinkStickers) {
      XgramSettingsLinks.open(this, id); // Telegram X's pages
      return;
    } else if (id == R.id.btn_xgramTwoPane) {
      settings.setTwoPaneLayout(adapter.toggleView(v));
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update();
      }
      updatePaneRows();
      return;
    } else if (id == R.id.btn_xgramNavRailNames) {
      settings.setNavRailNames(adapter.toggleView(v));
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update();
      }
      return;
    } else if (id == R.id.btn_xgramNavRail) {
      if (com.fahadali.xgram.layout.XgramNavRail.settingReason() != 0) {
        return;
      }
      settings.setNavRail(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramNavRailNames);
      if (context.xgramTwoPane() != null) {
        context.xgramTwoPane().update(); // the rail comes or goes at once, and the chat list's header with it
      }
      return;
    } else if (id == R.id.btn_xgramBottomNav) {
      // Its page, in both designs: the switch and the tabs, and with Expressive design the colors, profile and side menu
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.NAV_BAR));
      return;
    } else if (id == R.id.btn_xgramCloudBackup) {
      boolean on = adapter.toggleView(v);
      settings.setCloudBackup(on);
      if (on) {
        XgramCloudBackup.backUp(tdlib, true);
      }
      return;
    } else if (id == R.id.btn_xgramCloudBackupNow) {
      XgramCloudBackup.addListener(new Runnable() {
        @Override
        public void run () {
          XgramCloudBackup.removeListener(this);
          if (!isDestroyed()) {
            adapter.updateValuedSettingById(R.id.btn_xgramCloudBackupNow); // the last backup's time under the row
          }
        }
      });
      XgramCloudBackup.backUp(tdlib, true);
      return;
    } else if (id == R.id.btn_xgramCloudRestore) {
      XgramCloudBackup.restoreLatest(tdlib);
      return;
    } else if (id == R.id.btn_xgramExportSettings) {
      XgramBackupFile.export(); // a .xgram file: a copy in Downloads/XGram, then the share sheet
      return;
    } else if (id == R.id.btn_xgramImportSettings) {
      XgramBackupFile.pickAndImport(context); // Android's file picker, then a confirmation
      return;
    } else if (id == R.id.btn_xgramAboutSupport) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.SUPPORT));
      return;
    } else if (id == R.id.btn_xgramAboutBasedOn) {
      tdlib.ui().openUrl(this, "https://github.com/TGX-Android/Telegram-X", new org.thunderdog.challegram.telegram.TdlibUi.UrlOpenParameters().disableInstantView());
      return;
    } else if (id == R.id.btn_xgramAboutVersion) {
      navigateTo(section(context, tdlib, SECTION_UPDATES)); // a long press copies the version (onLongClick)
      return;
    } else if (id == R.id.btn_xgramLogsShare) {
      XgramLogs.confirmAndShare(this);
      return;
    } else if (id == R.id.btn_xgramResetSettings) {
      showOptions(Lang.getString(R.string.XgramResetSettingsConfirm), new int[] {R.id.btn_xgramResetSettings, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.XgramResetSettings), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_xgramResetSettings) {
            XgramBackup.reset();
            org.thunderdog.challegram.tool.UI.post(() -> XgramApp.restart(context), 300);
          }
          return true;
        });
      return;
    } else if (id == R.id.btn_xgramGhostTop) {
      final int[] places = {XgramDrawerItemsController.GHOST_TOP, XgramDrawerItemsController.GHOST_LIST, XgramDrawerItemsController.GHOST_HIDDEN};
      final String[] titles = new String[places.length];
      for (int i = 0; i < places.length; i++) {
        titles[i] = Lang.getString(XgramDrawerItemsController.GHOST_PLACES[places[i]]);
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramGhostPlace), titles, XgramChoice.indexOf(places, XgramDrawerItemsController.ghostPlace()), (itemView, optionId) -> {
        XgramDrawerItemsController.setGhostPlace(context, places[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramGhostTop);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramHistoryRetention) {
      int[] days = {7, 30, 365, 0};
      String[] titles = new String[days.length];
      for (int i = 0; i < days.length; i++) {
        titles[i] = days[i] == 0 ? Lang.getString(R.string.XgramRetentionForever) : Lang.getString(R.string.XgramRetentionDays, days[i]);
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramHistoryRetentionInfo), titles, XgramChoice.indexOf(days, settings.historyRetentionDays()), (itemView, optionId) -> {
        settings.setHistoryRetentionDays(days[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramHistoryRetention);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramMessageMenu) {
      navigateTo(new com.fahadali.xgram.chats.XgramMessageMenuController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramChatMenu) {
      navigateTo(new com.fahadali.xgram.chats.XgramChatMenuController(context, tdlib));
      return;
    } else if (com.fahadali.xgram.chats.XgramListMenu.ofRow(id) != null) {
      navigateTo(new com.fahadali.xgram.chats.XgramListMenuController(context, tdlib, com.fahadali.xgram.chats.XgramListMenu.ofRow(id)));
      return;
    } else if (id == R.id.btn_xgramFavoriteChats) {
      navigateTo(new com.fahadali.xgram.chats.XgramShareFavoritesController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramShareOptions) {
      navigateTo(new com.fahadali.xgram.chats.XgramShareOptionsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramLiveCaptions) {
      settings.setLiveCaptions(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramTidySpeech) {
      settings.setTidySpeech(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramSpeechOwn); // whether the words of a recording leave the phone
      adapter.updateValuedSettingById(R.id.btn_xgramTidyPhoneFirst);
      adapter.updateValuedSettingById(R.id.btn_xgramTidyLatin);
      updateTidyEngineInfo();
    } else if (id == R.id.btn_xgramTidyPhoneFirst) {
      settings.setPhoneHearsFirst(adapter.toggleView(v));
      updateTidyEngineInfo();
    } else if (id == R.id.btn_xgramTidyLatin) {
      settings.setWriteLatin(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramSpeechOwn) {
      settings.setTranscribeOwn(adapter.toggleView(v));
    } else if (id == R.id.btn_xgramTidyEngine) {
      int[] engines = com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyEngines(com.fahadali.xgram.chats.XgramTidy.phoneCan());
      String[] titles = new String[engines.length], infos = new String[engines.length];
      for (int i = 0; i < engines.length; i++) {
        titles[i] = com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyEngineName(engines[i]);
        infos[i] = Lang.getString(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.tidyEngineInfo(engines[i]));
      }
      XgramChoice.show(this, optionInfos(titles, infos), titles, XgramChoice.indexOf(engines, settings.tidyEngine()), (itemView, optionId) -> {
        com.fahadali.xgram.compose.pages.VoiceToTextPageKt.pickTidyEngine(engines[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramTidyEngine);
        adapter.updateValuedSettingById(R.id.btn_xgramSpeechOwn);
        adapter.updateValuedSettingById(R.id.btn_xgramTidyPhoneFirst);
        adapter.updateValuedSettingById(R.id.btn_xgramTidyLatin);
        updateTidyEngineInfo();
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramSpeechEngine) {
      int[] engines = {XgramSettings.SPEECH_AUTO, XgramSettings.SPEECH_TELEGRAM, XgramSettings.SPEECH_TINY, XgramSettings.SPEECH_PHONE, XgramSettings.SPEECH_GEMINI};
      String[] titles = new String[engines.length], infos = new String[engines.length];
      for (int i = 0; i < engines.length; i++) {
        titles[i] = com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechEngineName(engines[i]);
        infos[i] = Lang.getString(com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechEngineInfo(engines[i]));
      }
      XgramChoice.show(this, optionInfos(titles, infos), titles, XgramChoice.indexOf(engines, settings.speechEngine()), (itemView, optionId) -> {
        settings.setSpeechEngine(engines[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramSpeechEngine);
        adapter.updateValuedSettingById(R.id.btn_xgramSpeechOwn); // on by itself with an engine on this phone
        adapter.updateValuedSettingById(R.id.btn_xgramTidyPhoneFirst); // whether Gemini gets any sound then
        updateTidyEngineInfo();
        adapter.updateValuedSettingById(R.id.btn_xgramTidyLatin);
        updateSpeechEngineInfo();
        if (engines[optionId - 1] == XgramSettings.SPEECH_TINY && !com.fahadali.xgram.chats.XgramSpeechPacks.hasAny()) {
          navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.SPEECH_LANGUAGES));
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramWidgets) {
      com.fahadali.xgram.widget.XgramWidgets.add(this);
      return;
    } else if (id == R.id.btn_xgramMyWords) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.MY_WORDS));
      return;
    } else if (id == R.id.btn_xgramSpeechLanguages) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.SPEECH_LANGUAGES));
      return;
    } else if (id == R.id.btn_xgramSpeechGeminiKey) {
      // Saving it empty removes the key (shared with XDrive's Organize)
      openInputAlert(Lang.getString(R.string.XgramSpeechGeminiKey), Lang.getString(R.string.XgramSpeechGeminiKeyHint), R.string.Save, R.string.Cancel, settings.geminiKey(), (inputView, result) -> {
        settings.setGeminiKey(result.trim());
        adapter.setItems(buildSectionItems(section()), false); // Remove key comes or goes too
        return true;
      }, true);
      return;
    } else if (id == R.id.btn_xgramSpeechGeminiRemove) {
      showOptions(Lang.getString(R.string.XgramSpeechGeminiRemoveInfo), new int[] {R.id.btn_delete, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.XgramSpeechGeminiRemove), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL},
        new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_delete) {
            settings.setGeminiKey("");
            adapter.setItems(buildSectionItems(section()), false);
          }
          return true;
        });
      return;
    } else if (id == R.id.btn_xgramSpeechGeminiModel) {
      String[] models = {XgramSettings.GEMINI_FLASH_LITE, XgramSettings.GEMINI_FLASH, XgramSettings.GEMINI_PRO};
      int[] modelInfo = {R.string.XgramSpeechModelLiteInfo, R.string.XgramSpeechModelFlashInfo, R.string.XgramSpeechModelProInfo};
      String[] titles = new String[models.length], infos = new String[models.length];
      for (int i = 0; i < models.length; i++) {
        titles[i] = com.fahadali.xgram.compose.pages.VoiceToTextPageKt.speechModelName(models[i]);
        infos[i] = Lang.getString(modelInfo[i]);
      }
      XgramChoice.show(this, optionInfos(titles, infos), titles, java.util.Arrays.asList(models).indexOf(settings.speechGeminiModel()), (itemView, optionId) -> {
        settings.setSpeechGeminiModel(models[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_xgramSpeechGeminiModel);
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramSpeechGeminiGetKey) {
      tdlib.ui().openUrl(this, "https://aistudio.google.com/apikey", new org.thunderdog.challegram.telegram.TdlibUi.UrlOpenParameters().disableInstantView());
      return;
    } else if (id == R.id.btn_xgramFilters) {
      navigateTo(com.fahadali.xgram.chats.XgramFiltersController.words(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramHiddenPeople) {
      navigateTo(com.fahadali.xgram.chats.XgramFiltersController.people(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramMaterialYou) {
      if (XgramSettingDeps.themesLocked()) {
        return; // Expressive design: always the Material You colors
      }
      adapter.toggleView(v);
      com.fahadali.xgram.appearance.XgramMaterialYou.toggle(this, () -> {
        if (!isDestroyed()) {
          adapter.updateValuedSettingById(R.id.btn_xgramMaterialYou);
          adapter.updateValuedSettingById(R.id.btn_xgramThemes);
        }
      });
      return;
    } else if (id == R.id.btn_xgramExpressive) {
      adapter.toggleView(v);
      com.fahadali.xgram.appearance.XgramExpressive.setEnabled(this, !com.fahadali.xgram.appearance.XgramExpressive.isEnabled());
      return;
    } else if (id == R.id.btn_xgramLoadingShapes) {
      final String[] names = new String[com.fahadali.xgram.appearance.XgramLoadingShapes.count()];
      for (int i = 0; i < names.length; i++) {
        names[i] = Lang.getString(com.fahadali.xgram.appearance.XgramLoadingShapes.name(i));
      }
      XgramChoice.show(this, null, names, com.fahadali.xgram.appearance.XgramLoadingShapes.current(), (itemView, optionId) -> {
        if (optionId >= 1 && optionId <= names.length) {
          settings.setLoadingShapes(optionId - 1);
          adapter.updateValuedSettingById(R.id.btn_xgramLoadingShapes);
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramSettingsHome) {
      XgramChoice.show(this, null, new String[] {Lang.getString(R.string.XgramSettingsHomeList), Lang.getString(R.string.XgramSettingsHomeCards)}, settings.settingsHome(), (itemView, optionId) -> {
        if (optionId == 1 || optionId == 2) {
          settings.setSettingsHome(optionId - 1);
          adapter.updateValuedSettingById(R.id.btn_xgramSettingsHome);
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramMenuStyle) {
      final int[] styles = {XgramSettings.MENU_STYLE_SHEETS, XgramSettings.MENU_STYLE_COMPACT};
      final String[] titles = new String[styles.length];
      for (int i = 0; i < styles.length; i++) {
        titles[i] = com.fahadali.xgram.appearance.XgramCompactMenu.styleName(styles[i]);
      }
      XgramChoice.show(this, null, titles, XgramChoice.indexOf(styles, settings.menuStyle()), (itemView, optionId) -> {
        if (optionId >= 1 && optionId <= styles.length) {
          settings.setMenuStyle(styles[optionId - 1]);
          adapter.updateValuedSettingById(R.id.btn_xgramMenuStyle);
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramHoliday) {
      com.fahadali.xgram.appearance.XgramFestive.setAll(this, adapter.toggleView(v));
      foldHoliday(true);
      return;
    } else if (id == R.id.btn_xgramSnow) {
      settings.setSnow(adapter.toggleView(v));
      XgramUi.invalidateAll(context); // two panes: the chat list is next to this page
      foldHoliday(false);
      return;
    } else if (id == R.id.btn_xgramSantaHat) {
      settings.setSantaHat(adapter.toggleView(v));
      XgramUi.invalidateAll(context);
      foldHoliday(false);
      return;
    } else if (id == R.id.btn_xgramChristmasColors) {
      com.fahadali.xgram.appearance.XgramFestive.setChristmasColors(this, adapter.toggleView(v));
      foldHoliday(false);
      return;
    } else if (id == R.id.btn_xgramChristmasThemes) {
      navigateTo(new com.fahadali.xgram.appearance.XgramThemesController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramHaptics) {
      // Saved before the switch moves, so its own toggle haptic plays when turned on and not when turned off
      settings.setHapticFeedback(!settings.hapticFeedback());
      adapter.toggleView(v);
      return;
    } else if (id == R.id.btn_xgramComposeTgx) {
      settings.setComposeTgxPages(adapter.toggleView(v)); // applies to Telegram X pages opened next
      return;
    } else if (id == R.id.btn_xgramChatListBigText) {
      if (com.fahadali.xgram.chats.XgramChatListMode.isBigTextEnabled()) {
        com.fahadali.xgram.chats.XgramChatListMode.setBigText(adapter.toggleView(v));
      }
      return;
    } else if (id == R.id.btn_xgramColorSource) {
      // Only with Expressive design, whose settings are the Compose pages: Colors and night mode there, at this row
      if (com.fahadali.xgram.appearance.XgramColorSource.isAvailable()) {
        navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.COLORS_NIGHT, R.id.btn_xgramColorSource));
      }
      return;
    } else if (id == R.id.btn_xgramThemes) {
      if (!XgramSettingDeps.themesLocked()) {
        navigateTo(new com.fahadali.xgram.appearance.XgramThemesController(context, tdlib));
      }
      return;
    } else if (id == R.id.btn_xgramAutoNightMode) {
      // Telegram X's Themes page: the color theme and night mode settings (Auto night mode).
      navigateTo(new org.thunderdog.challegram.ui.SettingsThemeController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramSectionAppearance) {
      navigateTo(section(context, tdlib, SECTION_APPEARANCE));
      return;
    } else if (id == R.id.btn_xgramSectionChatList) {
      navigateTo(section(context, tdlib, SECTION_CHAT_LIST));
      return;
    } else if (id == R.id.btn_xgramSectionChats) {
      navigateTo(section(context, tdlib, SECTION_MESSAGES));
      return;
    } else if (id == R.id.btn_xgramSectionTranslation) {
      navigateTo(section(context, tdlib, SECTION_TRANSLATION));
      return;
    } else if (id == R.id.btn_xgramSectionActivity) {
      navigateTo(section(context, tdlib, SECTION_ACTIVITY));
      return;
    } else if (id == R.id.btn_xgramSectionCheckIn) {
      navigateTo(section(context, tdlib, SECTION_CHECK_IN));
      return;
    } else if (id == R.id.btn_xgramSectionKeywords) {
      navigateTo(section(context, tdlib, SECTION_KEYWORDS));
      return;
    } else if (id == R.id.btn_xgramSectionQuiet) {
      navigateTo(section(context, tdlib, SECTION_QUIET));
      return;
    } else if (id == R.id.btn_xgramQuiet) {
      settings.setQuietHours(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramQuiet);
      adapter.updateValuedSettingById(R.id.btn_xgramQuietCalls);
      return;
    } else if (id == R.id.btn_xgramQuietTime) {
      // When they start, then when they end
      com.fahadali.xgram.alerts.XgramQuietHours.pickTime(context, true, () -> {
        rebuildQuiet();
        if (!isDestroyed()) {
          com.fahadali.xgram.alerts.XgramQuietHours.pickTime(context, false, this::rebuildQuiet);
        }
      });
      return;
    } else if (id == R.id.btn_xgramQuietDays) {
      showQuietDays();
      return;
    } else if (id == R.id.btn_xgramQuietAdd) {
      com.fahadali.xgram.alerts.XgramQuietHours.pick(this, this::rebuildQuiet);
      return;
    } else if (id == R.id.btn_xgramQuietChat) {
      final long chatId = ((ListItem) v.getTag()).getLongId();
      showOptions(Lang.getString(R.string.XgramQuietRemove, com.fahadali.xgram.chats.XgramShareFavorites.title(tdlib, chatId, quietLoaded)), new int[] {R.id.btn_delete, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.Remove), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL},
        new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_delete) {
            com.fahadali.xgram.alerts.XgramQuietHours.PICKS.set(tdlib.id(), chatId, false);
            rebuildQuiet();
          }
          return true;
        });
      return;
    } else if (id == R.id.btn_xgramQuietCalls) {
      settings.setQuietCalls(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramKeywordAlerts) {
      settings.setKeywordAlerts(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramKeywordChannels);
      return;
    } else if (id == R.id.btn_xgramKeywordChannels) {
      settings.setKeywordChannels(adapter.toggleView(v));
      return;
    } else if (id == R.id.btn_xgramKeywordSound) {
      com.fahadali.xgram.alerts.XgramKeywordAlerts.openSoundSettings(context);
      return;
    } else if (id == R.id.btn_xgramKeywordAdd) {
      openInputAlert(Lang.getString(R.string.XgramKeywordsAdd), Lang.getString(R.string.XgramKeywordsHint), R.string.Save, R.string.Cancel, null, (inputView, result) -> {
        if (settings.addKeyword(result)) {
          adapter.setItems(buildSectionItems(section()), false);
        }
        return true;
      }, true);
      return;
    } else if (id == R.id.btn_xgramKeyword) {
      final Object word = v.getTag() instanceof ListItem ? ((ListItem) v.getTag()).getData() : null;
      if (word instanceof String) {
        showOptions((String) word, new int[] {R.id.btn_delete, R.id.btn_cancel},
          new String[] {Lang.getString(R.string.XgramKeywordsRemove), Lang.getString(R.string.Cancel)},
          new int[] {OptionColor.RED, OptionColor.NORMAL},
          new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
            if (optionId == R.id.btn_delete) {
              settings.removeKeyword((String) word);
              adapter.setItems(buildSectionItems(section()), false);
            }
            return true;
          });
      }
      return;
    } else if (id == R.id.btn_xgramLargeScreens) {
      navigateTo(section(context, tdlib, SECTION_LARGE_SCREENS));
      return;
    } else if (id == R.id.btn_xgramColorsNight) {
      navigateTo(section(context, tdlib, SECTION_COLORS_NIGHT));
      return;
    } else if (id == R.id.btn_xgramTextIcons) {
      navigateTo(section(context, tdlib, SECTION_TEXT_ICONS));
      return;
    } else if (id == R.id.btn_xgramMenusBars) {
      navigateTo(section(context, tdlib, SECTION_MENUS_BARS));
      return;
    } else if (id == R.id.btn_xgramMotionPage) {
      navigateTo(section(context, tdlib, SECTION_MOTION));
      return;
    } else if (id == R.id.btn_xgramForwardDelete) {
      navigateTo(section(context, tdlib, SECTION_FORWARD_DELETE));
      return;
    } else if (id == R.id.btn_xgramFontAdd) {
      com.fahadali.xgram.appearance.XgramOwnFonts.pick(context, added -> {
        if (!added.isEmpty() && !isDestroyed()) {
          org.thunderdog.challegram.tool.UI.showToast(com.fahadali.xgram.appearance.XgramOwnFonts.addedText(added), android.widget.Toast.LENGTH_SHORT);
          rebuildTextIcons();
          com.fahadali.xgram.appearance.XgramFonts.showPicker(this); // to pick it
        }
      });
      return;
    } else if (id == R.id.btn_xgramFontRemove) {
      final List<com.fahadali.xgram.appearance.XgramOwnFonts.Family> fonts = removableFonts();
      final Options.Builder b = new Options.Builder().info(Lang.getString(R.string.XgramFontRemoveInfo));
      for (int i = 0; i < fonts.size(); i++) {
        b.item(new OptionItem(i, Lang.getString(R.string.XgramFontRemove, fonts.get(i).name), OptionColor.RED, R.drawable.baseline_delete_24));
      }
      showOptions(b.build(), (itemView, index) -> {
        if (index >= 0 && index < fonts.size()) {
          com.fahadali.xgram.appearance.XgramOwnFonts.remove(fonts.get(index));
          rebuildTextIcons();
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramSectionPrivacy) {
      navigateTo(section(context, tdlib, SECTION_PRIVACY));
      return;
    } else if (id == R.id.btn_xgramSectionFilters) {
      navigateTo(section(context, tdlib, SECTION_FILTERS));
      return;
    } else if (id == R.id.btn_xgramSectionHistory) {
      navigateTo(section(context, tdlib, SECTION_HISTORY));
      return;
    } else if (id == R.id.btn_xgramSectionBackup) {
      navigateTo(section(context, tdlib, SECTION_BACKUP));
      return;
    } else if (id == R.id.btn_xgramSectionUpdates) {
      navigateTo(section(context, tdlib, SECTION_UPDATES));
      return;
    } else if (id == R.id.btn_xgramUpdateChannel) {
      showUpdateChannelOptions();
      return;
    } else if (id == R.id.btn_xgramUpdateMode) {
      showUpdateModeOptions();
      return;
    } else if (id == R.id.btn_xgramUpdateCheck) {
      onUpdateCheckClick();
      return;
    } else if (id == R.id.btn_xgramUpdateInstalled) {
      org.thunderdog.challegram.tool.UI.copyText(com.fahadali.xgram.update.XgramVersion.withBuild(), R.string.CopiedText);
      return;
    } else if (id == R.id.btn_xgramAppIcon) {
      navigateTo(new com.fahadali.xgram.appicons.XgramAppIconsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramNotificationIcon) {
      showNotificationIconOptions();
      return;
    } else if (id == R.id.btn_xgramFont) {
      com.fahadali.xgram.appearance.XgramFonts.showPicker(this); // OK with a new font restarts the app
      return;
    } else if (id == R.id.btn_xgramGuide) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.GUIDE)); // the same page in both designs
      return;
    } else if (id == R.id.btn_xgramWhatsNew) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.WHATS_NEW)); // the same page in both designs
      return;
    } else if (id == R.id.btn_xgramPremium) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.PREMIUM));
      return;
    } else if (id == R.id.btn_xgramIconPack) {
      navigateTo(new com.fahadali.xgram.appearance.XgramIconPacksController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramChatListView) {
      com.fahadali.xgram.chats.XgramChatListMode.showModePicker(this, () -> adapter.updateValuedSettingById(R.id.btn_xgramChatListView));
      return;
    } else if (id == R.id.btn_useHoldToPreview) {
      Settings.instance().setNeedPreviewChatsOnHold(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramChatLongPress); // needs it
      return;
    } else if (id == R.id.btn_xgramChatLongPress) {
      if (XgramSettingDeps.chatLongPressEnabled()) { // off: the reason is under the title
        com.fahadali.xgram.chats.XgramChatLongPress.showModePicker(this, () -> adapter.updateValuedSettingById(R.id.btn_xgramChatLongPress));
      }
      return;
    } else if (id == R.id.btn_xgramChatActionsOrder) {
      navigateTo(new com.fahadali.xgram.chats.XgramChatActionsController(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramChatSwipe) {
      com.fahadali.xgram.chats.XgramChatSwipe.showPicker(this, () -> adapter.updateValuedSettingById(R.id.btn_xgramChatSwipe));
      return;
    } else if (id == R.id.btn_xgramSwipeLeft || id == R.id.btn_xgramSwipeRight) {
      com.fahadali.xgram.chats.XgramSwipeActions.showPicker(this, id == R.id.btn_xgramSwipeRight, () -> {
        adapter.updateValuedSettingById(id);
        adapter.updateValuedSettingById(R.id.btn_chatSwipes); // Reply or Forward picked again brings it back there
      });
      return;
    } else if (id == R.id.btn_chatSwipes) {
      final int[] choices = com.fahadali.xgram.chats.XgramSwipeActions.BUILT_IN_CHOICES;
      final String[] titles = new String[choices.length];
      for (int i = 0; i < choices.length; i++) {
        titles[i] = com.fahadali.xgram.chats.XgramSwipeActions.builtInName(choices[i]);
      }
      XgramChoice.show(this, Lang.getString(R.string.XgramSwipeBuiltInInfo), titles, XgramChoice.indexOf(choices, com.fahadali.xgram.chats.XgramSwipeActions.builtIn()), (itemView, optionId) -> {
        com.fahadali.xgram.chats.XgramSwipeActions.setBuiltIn(choices[optionId - 1]);
        adapter.updateValuedSettingById(R.id.btn_chatSwipes);
        adapter.updateValuedSettingById(R.id.btn_xgramSwipeLeft); // what they do depends on it
        adapter.updateValuedSettingById(R.id.btn_xgramSwipeRight);
        return true;
      });
      return;
    } else if (id == R.id.btn_quick_reaction) {
      navigateTo(com.fahadali.xgram.chats.XgramDoubleTapReaction.newQuickPicker(context, tdlib));
      return;
    } else if (id == R.id.btn_xgramAvatarCorners) {
      int[] values = com.fahadali.xgram.appearance.XgramAvatarShapes.withShapes(XgramSettings.AVATAR_CORNERS);
      String[] names = new String[values.length];
      for (int i = 0; i < values.length; i++) {
        names[i] = avatarCornersName(values[i]);
      }
      XgramChoice.show(this, null, names, XgramChoice.indexOf(values, settings.avatarCorners()), (itemView, optionId) -> {
        final int index = optionId - 1;
        if (index >= 0 && index < values.length) {
          settings.setAvatarCorners(values[index]);
          adapter.updateValuedSettingById(R.id.btn_xgramAvatarCorners);
          // Redraw every avatar on screen now (lists only redraw rows when scrolled otherwise).
          com.fahadali.xgram.XgramUi.invalidateAll(context);
        }
        return true;
      });
      return;
    } else if (id == R.id.btn_xgramHistoryView) {
      navigateTo(new com.fahadali.xgram.history.XgramHistoryController(context, tdlib));
      return;
    } else {
      return;
    }
    if (wasOffline != settings.ghostOffline()) {
      XgramGhost.applyOnlineState();
    }
    updateGhostToggles();
  }

  @Override
  public boolean onLongClick (View v) {
    if (v.getId() == R.id.btn_xgramAboutVersion && !showingResults) {
      org.thunderdog.challegram.tool.UI.copyText(Lang.getAppBuildAndVersion(tdlib), R.string.CopiedText);
      return true;
    }
    if (!(v.getTag() instanceof ListItem)) {
      return false;
    }
    // Any other row, or a result of the search: a link that opens it
    final ListItem item = (ListItem) v.getTag();
    if (item.getData() instanceof com.fahadali.xgram.search.SearchEntry) {
      return com.fahadali.xgram.search.SettingsLinks.copy(this, (com.fahadali.xgram.search.SearchEntry) item.getData());
    }
    if (item.getData() instanceof XgramSettingsSearch.Entry) {
      final XgramSettingsSearch.Entry entry = (XgramSettingsSearch.Entry) item.getData();
      return com.fahadali.xgram.search.SettingsLinks.copy(this, entry.id, entry.key);
    }
    return com.fahadali.xgram.search.SettingsLinks.copy(this, item.getId(), XgramSettingsSearch.keyOf(item));
  }

  static String avatarCornersName (int percent) { // XGram: package, for XgramComposeBridge
    if (com.fahadali.xgram.appearance.XgramAvatarShapes.isShape(percent)) {
      return Lang.getString(com.fahadali.xgram.appearance.XgramAvatarShapes.name(percent));
    } else if (percent < 0) {
      return Lang.getString(R.string.XgramAvatarCornersTheme);
    } else if (percent >= 100) {
      return Lang.getString(R.string.XgramAvatarCornersCircle);
    } else if (percent >= 50) {
      return Lang.getString(R.string.XgramAvatarCornersRounded);
    } else if (percent >= 30) {
      return Lang.getString(R.string.XgramAvatarCornersSquircle);
    } else {
      return Lang.getString(R.string.XgramAvatarCornersSquare);
    }
  }
}
