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

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.fahadali.xgram.XgramReorder;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The chat's ⋮ menu, trimmed to what the user wants, like the Message menu (XgramMessageMenu): each option shows, waits
 * under a "More…" item at the end, or is hidden, and the options keep the user's order. Settings → XGram → Messages →
 * Chat menu. An option still only appears where it applies (Leave group in groups, Recent Actions for admins, Show
 * topics as… in forums); the chat's thread menu (comments) is left as it is.
 */
public final class XgramChatMenu {
  private XgramChatMenu () { }

  public static final String KEY_HIDDEN = "xgram_chat_menu_hidden";
  /** The options the user put under More… (a comma separated list of keys, like {@link #KEY_HIDDEN}). */
  public static final String KEY_MORE = "xgram_chat_menu_more";
  /** Search, Mute, Translate and Snooze as icons at the top of the menu. On by default. */
  public static final String KEY_ICONS = "xgram_chat_menu_icons";

  /**
   * Under More until the user says otherwise: the menu had grown to fifteen rows and more (owner, 2026-12-24). What
   * changes how the chat shows, what waits in it and leaving it stay in sight.
   */
  private static final String DEFAULT_MORE = "history,add_to_folder,wallpaper_reset,rename,first_message,calendar,screenshot,export,recent_actions,delete_my_messages,delete_all_posts,find_delete,ghost,undo_send,check_in,report,passcode,home_screen,share_contact";
  /** Stored in place of an empty list under {@link #KEY_MORE}: nothing is under More, by choice. */
  private static final String NOTHING = "-";
  /** The options that are icons at the top ({@link #KEY_ICONS}), unless they are hidden or under More. */
  private static final List<String> ICON_KEYS = java.util.Arrays.asList("search", "mute", "translate", "later");

  public static final class Option {
    /** Stored when hidden or under More: stays the same across builds, unlike the ids. */
    public final String key;
    public final int[] ids;
    @StringRes public final int name;
    @DrawableRes public final int icon;

    Option (String key, @StringRes int name, @DrawableRes int icon, @IdRes int... ids) {
      this.key = key;
      this.name = name;
      this.icon = icon;
      this.ids = ids;
    }
  }

  /** In the default order, of the menu and of the settings list. */
  public static final Option[] OPTIONS = {
    new Option("search", R.string.Search, R.drawable.baseline_search_24, R.id.btn_search),
    new Option("scheduled", R.string.ScheduledMessages, R.drawable.baseline_date_range_24, R.id.btn_viewScheduled),
    new Option("topic_notifications", R.string.XgramTopicNotify, R.drawable.baseline_notifications_active_24, R.id.btn_xgramTopicNotify),
    new Option("topics_layout", R.string.XgramTopicsLayoutMenu, R.drawable.baseline_view_list_24, R.id.btn_xgramTopicsLayout),
    new Option("view_as_topics", R.string.XgramViewAsTopics, R.drawable.baseline_forum_24, R.id.btn_xgramViewAsTopics),
    new Option("community", R.string.XgramOpenCommunity, R.drawable.baseline_group_24, R.id.btn_xgramOpenCommunity),
    new Option("mute", R.string.XgramChatMenuMute, R.drawable.baseline_notifications_off_24, R.id.btn_mute),
    new Option("translate", R.string.XgramTranslateChat, R.drawable.baseline_translate_24, R.id.btn_xgramAutoTranslate),
    new Option("history", R.string.XgramChatHistory, R.drawable.baseline_history_24, R.id.btn_xgramChatHistory),
    new Option("xdrive", R.string.XgramXDriveOpenXDrive, R.drawable.baseline_cloud_24, R.id.btn_xgramOpenXDrive),
    new Option("saved_by_chat", R.string.XgramSavedByChat, R.drawable.baseline_bookmark_24, R.id.btn_xgramSavedByChat),
    new Option("add_to_folder", R.string.AddToFolder, R.drawable.baseline_create_new_folder_24, R.id.btn_xgramAddToFolder),
    new Option("later", R.string.XgramLaterSnoozeChat, R.drawable.baseline_notifications_paused_24, R.id.btn_xgramLaterSnoozeChat, R.id.btn_xgramLaterUnsnooze),
    new Option("wallpaper", R.string.XgramChatWallpaper, R.drawable.baseline_image_24, R.id.btn_xgramChatWallpaper),
    new Option("wallpaper_reset", R.string.XgramChatWallpaperReset, R.drawable.baseline_undo_24, R.id.btn_xgramChatWallpaperReset),
    new Option("rename", R.string.XgramRenameLocally, R.drawable.baseline_edit_24, R.id.btn_xgramRenameLocally),
    new Option("first_message", R.string.XgramGoToFirstMessage, R.drawable.baseline_arrow_upward_24, R.id.btn_xgramGoToFirstMessage),
    new Option("calendar", R.string.XgramCalendar, R.drawable.baseline_date_range_24, R.id.btn_xgramCalendar),
    new Option("export", R.string.XgramExportChat, R.drawable.baseline_file_download_24, R.id.btn_xgramExportChat),
    new Option("screenshot", R.string.XgramShot, R.drawable.xgram_r6_b8_screenshot_24, R.id.btn_xgramScreenshot),
    new Option("recent_actions", R.string.EventLog, R.drawable.baseline_assignment_24, R.id.btn_xgramRecentActions),
    new Option("ghost", R.string.XgramGhostExcludeChat, R.drawable.baseline_ghost_24, R.id.btn_xgramGhostExclude),
    new Option("undo_send", R.string.XgramUndoSendExclude, R.drawable.baseline_undo_24, R.id.btn_xgramUndoSendExclude),
    new Option("check_in", R.string.XgramCheckIn, R.drawable.baseline_location_on_24, R.id.btn_xgramCheckIn),
    new Option("passcode", R.string.PasscodeTitle, R.drawable.baseline_lock_24, R.id.btn_setPasscode),
    new Option("home_screen", R.string.XgramHomeScreen, R.drawable.baseline_home_24, R.id.btn_xgramAddToHomeScreen),
    new Option("share_contact", R.string.ShareMyContactInfo, R.drawable.baseline_contact_phone_24, R.id.btn_shareMyContact),
    new Option("pinned", R.string.PinnedMessage, R.drawable.deproko_baseline_pin_24, R.id.btn_showPinnedMessage),
    new Option("bot_help", R.string.BotHelp, R.drawable.baseline_help_24, R.id.btn_botHelp),
    new Option("bot_settings", R.string.BotSettings, R.drawable.baseline_settings_24, R.id.btn_botSettings),
    new Option("linked_chat", R.string.XgramChatMenuLinked, R.drawable.baseline_link_24, R.id.btn_openLinkedChat),
    new Option("direct_messages", R.string.DirectMessages, R.drawable.baseline_chat_bubble_24, R.id.btn_openDirectMessages),
    // What deletes or reports comes last, also under More: red, and out of the way of the rest
    new Option("delete_my_messages", R.string.XgramDeleteMyMessages, R.drawable.baseline_delete_sweep_24, R.id.btn_xgramDeleteMyMessages),
    new Option("delete_all_posts", R.string.XgramDeleteAllPosts, R.drawable.baseline_delete_sweep_24, R.id.btn_xgramDeleteAllPosts),
    new Option("find_delete", R.string.XgramFindDelete, R.drawable.baseline_delete_sweep_24, R.id.btn_xgramFindDelete),
    new Option("report", R.string.Report, R.drawable.baseline_report_24, R.id.btn_reportChat),
    new Option("clear_history", R.string.ClearHistory, R.drawable.templarian_baseline_broom_24, R.id.btn_clearChatHistory),
    new Option("leave", R.string.XgramChatMenuLeave, R.drawable.baseline_exit_to_app_24, R.id.btn_removeChatFromList, R.id.btn_removeChatFromListAndStop, R.id.btn_returnToChat)
  };

  /** Whether the option exists in this build and setup (Open XDrive: only while XDrive is on). */
  public static boolean isAvailable (String key) {
    return !"xdrive".equals(key) || com.fahadali.xgram.xdrive.XDrive.on();
  }

  private static volatile Set<String> hidden, more;

  private static Set<String> readSet (String settingKey) {
    Set<String> set = new HashSet<>();
    for (String key : Settings.instance().getString(settingKey, "").split(",")) {
      if (!key.isEmpty()) {
        set.add(key);
      }
    }
    return set;
  }

  private static void writeSet (String settingKey, Set<String> set) {
    if (set.isEmpty()) {
      Settings.instance().remove(settingKey);
    } else {
      Settings.instance().putString(settingKey, String.join(",", set));
    }
  }

  private static Set<String> hidden () {
    if (hidden == null) {
      hidden = readSet(KEY_HIDDEN);
    }
    return hidden;
  }

  /** What is under More: nothing with Short menus off (Appearance), whatever was put there. */
  private static Set<String> more () {
    return com.fahadali.xgram.XgramSettings.instance().shortMenus() ? storedMore() : java.util.Collections.emptySet();
  }

  private static final String KEY_MORE_SHORT = "xgram_smm_chat"; // no start of a text the backup collects (XgramBackup)

  /**
   * Once: who chose what is under More before the menu got short (2026-12-24) gets the rarely used options there too.
   * Their menu stayed as long as it was otherwise. What they change after this is theirs.
   */
  private static void mergeShort () {
    final Settings settings = Settings.instance();
    if (settings.getBoolean(KEY_MORE_SHORT, false)) {
      return;
    }
    settings.putBoolean(KEY_MORE_SHORT, true);
    if (settings.containsKey(KEY_MORE)) {
      final Set<String> set = readSet(KEY_MORE);
      if (!set.contains(NOTHING)) {
        set.addAll(java.util.Arrays.asList(DEFAULT_MORE.split(",")));
        set.removeAll(hidden());
        writeSet(KEY_MORE, set);
      }
    }
  }

  private static Set<String> storedMore () {
    if (more == null) {
      mergeShort();
      more = readSet(KEY_MORE);
      if (!Settings.instance().containsKey(KEY_MORE)) {
        more = new HashSet<>(java.util.Arrays.asList(DEFAULT_MORE.split(",")));
      }
    }
    return more;
  }

  public static boolean isHidden (String key) {
    return hidden().contains(key);
  }

  /** Hidden drops the option's place under More: shown again, it comes back in the menu itself. */
  public static void setHidden (String key, boolean isHidden) {
    Set<String> set = new HashSet<>(hidden());
    if (isHidden) {
      set.add(key);
    } else {
      set.remove(key);
    }
    hidden = set;
    writeSet(KEY_HIDDEN, set);
    if (isHidden) {
      setUnderMore(key, false);
    }
  }

  public static boolean isUnderMore (String key) {
    return more().contains(key) && !isHidden(key);
  }

  public static void setUnderMore (String key, boolean underMore) {
    Set<String> set = new HashSet<>(storedMore());
    if (underMore) {
      set.add(key);
    } else {
      set.remove(key);
    }
    set.remove(NOTHING);
    more = set;
    if (set.isEmpty()) {
      Settings.instance().putString(KEY_MORE, NOTHING);
    } else {
      writeSet(KEY_MORE, set);
    }
  }

  /** The icons at the top of the menu are on, and so are Short menus (Appearance). */
  /** Whether the option is one of the icons at the top while they are on, for the picture on the Chat menu page. */
  public static boolean showsAsIcon (String key) {
    return showsIcons() && ICON_KEYS.contains(key);
  }

  public static boolean showsIcons () {
    return iconsOn() && com.fahadali.xgram.XgramSettings.instance().shortMenus();
  }

  /** The switch, on both settings pages. */
  public static boolean iconsOn () {
    return Settings.instance().getBoolean(KEY_ICONS, true);
  }

  public static void setIconsOn (boolean value) {
    Settings.instance().putBoolean(KEY_ICONS, value);
  }

  /** Options hidden, of those the settings page lists. */
  public static int hiddenCount () {
    int count = 0;
    for (Option option : OPTIONS) {
      if (isAvailable(option.key) && isHidden(option.key)) {
        count++;
      }
    }
    return count;
  }

  /** After a backup import or reset. */
  public static void reload () {
    hidden = null;
    more = null;
  }

  public static String[] defaultKeys () {
    String[] keys = new String[OPTIONS.length];
    for (int i = 0; i < keys.length; i++) {
      keys[i] = OPTIONS[i].key;
    }
    return keys;
  }

  /** The menu as the user wants it: {@link #ids}/{@link #titles}, the icons above them and what is folded under More. */
  public static final class Menu {
    public final int[] ids;
    public final String[] titles;
    public final com.fahadali.xgram.appearance.XgramMenuParts parts;

    Menu (int[] ids, String[] titles, com.fahadali.xgram.appearance.XgramMenuParts parts) {
      this.ids = ids;
      this.titles = titles;
      this.parts = parts;
    }
  }

  /**
   * Holding an option in a chat's ⋮ menu arranges it there (XgramMenuEditor): {@code ids}, {@code titles} are the menu as
   * built, before {@link #apply}. The same lists as the settings page (Chat menu).
   */
  public static com.fahadali.xgram.appearance.XgramMenuEditor.Model editor (@NonNull int[] ids, @NonNull String[] titles, @NonNull Runnable reopen) {
    return new com.fahadali.xgram.appearance.XgramMenuEditor.Model() {
      @NonNull
      @Override
      public List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items () {
        final List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items = new ArrayList<>();
        for (String key : XgramReorder.ordered(XgramReorder.CHAT_MENU, defaultKeys())) {
          for (int i = 0; i < ids.length; i++) {
            final int index = optionIndexOf(ids[i]);
            if (index != -1 && OPTIONS[index].key.equals(key)) {
              final int icon = com.fahadali.xgram.appearance.XgramHeaderMenuIcons.icon(ids[i], titles[i]);
              items.add(new com.fahadali.xgram.appearance.XgramMenuEditor.Item(key, titles[i], icon != 0 ? icon : OPTIONS[index].icon,
                showsIcons() && ICON_KEYS.contains(key) ? com.fahadali.xgram.appearance.XgramMenuEditor.BUTTONS : com.fahadali.xgram.appearance.XgramMenuEditor.IN_MENU,
                isHidden(key) ? com.fahadali.xgram.appearance.XgramMenuEditor.HIDDEN : isUnderMore(key) ? com.fahadali.xgram.appearance.XgramMenuEditor.UNDER_MORE : com.fahadali.xgram.appearance.XgramMenuEditor.IN_MENU,
                true, true).setRed(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && com.fahadali.xgram.appearance.XgramHeaderMenuIcons.isDestructive(ids[i], titles[i])));
              break;
            }
          }
        }
        return items;
      }

      @Override
      public boolean hasMore () {
        return com.fahadali.xgram.XgramSettings.instance().shortMenus();
      }

      @Override
      public void save (@NonNull List<com.fahadali.xgram.appearance.XgramMenuEditor.Item> items) {
        for (com.fahadali.xgram.appearance.XgramMenuEditor.Item item : items) {
          final boolean hide = item.place == com.fahadali.xgram.appearance.XgramMenuEditor.HIDDEN;
          if (hide != isHidden(item.key)) {
            setHidden(item.key, hide);
          }
          if (!hide && hasMore() && isUnderMore(item.key) != (item.place == com.fahadali.xgram.appearance.XgramMenuEditor.UNDER_MORE)) {
            setUnderMore(item.key, item.place == com.fahadali.xgram.appearance.XgramMenuEditor.UNDER_MORE);
          }
        }
        com.fahadali.xgram.appearance.XgramMenuEditor.saveOrder(XgramReorder.CHAT_MENU, XgramReorder.ordered(XgramReorder.CHAT_MENU, defaultKeys()), defaultKeys(), items);
      }

      @Override
      public void reset () {
        XgramReorder.reset(XgramReorder.CHAT_MENU);
        Settings.instance().remove(KEY_HIDDEN);
        Settings.instance().remove(KEY_MORE);
        reload();
      }

      @Override
      public void reopen () {
        reopen.run();
      }
    };
  }

  private static int optionIndexOf (int id) {
    for (int i = 0; i < OPTIONS.length; i++) {
      for (int optionId : OPTIONS[i].ids) {
        if (optionId == id) {
          return i;
        }
      }
    }
    return -1;
  }

  /**
   * The chat's ⋮ menu as built (only the options that apply here), in the user's order, without the hidden ones and
   * with those under More taken out: the More row ({@code R.id.btn_xgramChatMenuMore}) opens them in place, above what
   * deletes or leaves at the end. What is an icon at the top is no row; fewer than two of them stay rows.
   * Ids the user can't choose about (debug rows) keep their place at the end.
   */
  @NonNull
  public static Menu apply (@NonNull int[] ids, @NonNull String[] titles) {
    List<String> order = XgramReorder.ordered(XgramReorder.CHAT_MENU, defaultKeys());
    List<Integer> outIds = new ArrayList<>(ids.length + 1), moreIds = new ArrayList<>(), iconIds = new ArrayList<>();
    List<String> outTitles = new ArrayList<>(ids.length + 1), moreTitles = new ArrayList<>(), iconTitles = new ArrayList<>();
    boolean[] placed = new boolean[ids.length];
    int iconCount = 0;
    if (showsIcons()) {
      for (int id : ids) {
        final int index = optionIndexOf(id);
        if (index != -1 && isIcon(OPTIONS[index].key)) {
          iconCount++;
        }
      }
    }
    for (String key : order) {
      for (int i = 0; i < ids.length; i++) {
        if (placed[i]) {
          continue;
        }
        int index = optionIndexOf(ids[i]);
        if (index == -1 || !OPTIONS[index].key.equals(key)) {
          continue;
        }
        placed[i] = true;
        if (isHidden(key)) {
          continue;
        }
        if (isUnderMore(key)) {
          moreIds.add(ids[i]);
          moreTitles.add(titles[i]);
        } else if (iconCount >= 2 && isIcon(key)) {
          iconIds.add(ids[i]);
          iconTitles.add(iconName(ids[i], titles[i]));
        } else {
          outIds.add(ids[i]);
          outTitles.add(titles[i]);
        }
      }
    }
    for (int i = 0; i < ids.length; i++) {
      if (!placed[i]) {
        outIds.add(ids[i]);
        outTitles.add(titles[i]);
      }
    }
    // Above what clears or leaves at the end, also when that is all there is besides
    int at = outIds.size();
    while (at > 0 && com.fahadali.xgram.appearance.XgramHeaderMenuIcons.isDestructive(outIds.get(at - 1), outTitles.get(at - 1))) {
      at--;
    }
    if (moreIds.size() == 1 && !Settings.instance().containsKey(KEY_MORE)) {
      // A fold around one row saves nothing: the row itself (unless the user filled More: then it is where they put it)
      outIds.add(at, moreIds.remove(0));
      outTitles.add(at, moreTitles.remove(0));
    }
    if (!moreIds.isEmpty()) {
      outIds.add(at, R.id.btn_xgramChatMenuMore);
      outTitles.add(at, Lang.getString(R.string.XgramChatMenuMoreItem));
    }
    return new Menu(toArray(outIds), outTitles.toArray(new String[0]), new com.fahadali.xgram.appearance.XgramMenuParts(
      toArray(iconIds), iconTitles.toArray(new String[0]), R.id.btn_xgramChatMenuMore, toArray(moreIds), moreTitles.toArray(new String[0])
    ));
  }

  /** Whether the option of a chat in the list is a button at the top of its menu ({@link #withQuickRow}). */
  static boolean isListButton (int id) {
    return showsIcons() && (id == R.id.btn_notifications || listButtonName(id) != 0);
  }

  /** The name of an option of a chat in the list as a button at the top of its menu; 0: it is no button. */
  private static @StringRes int listButtonName (int id) {
    if (id == R.id.btn_pinChat) {
      return R.string.Pin;
    }
    if (id == R.id.btn_unpinChat) {
      return R.string.Unpin;
    }
    if (id == R.id.btn_archiveChat) {
      return R.string.Archive;
    }
    if (id == R.id.btn_unarchiveChat) {
      return R.string.Unarchive;
    }
    if (id == R.id.btn_markChatAsRead) {
      return R.string.XgramQuickMarkRead;
    }
    return id == R.id.btn_markChatAsUnread ? R.string.XgramQuickMarkUnread : 0;
  }

  /**
   * The menu of a chat in the list (TdlibUi.showChatOptions) with Mute, Pin, Archive and Mark as read side by side at the
   * top, as the icons of the chat's own menu ({@link #showsIcons}).
   */
  @NonNull
  public static ViewController.Options withQuickRow (@NonNull ViewController.Options options) {
    if (!showsIcons()) {
      return options;
    }
    final List<ViewController.OptionItem> quick = new ArrayList<>(4), rest = new ArrayList<>(options.items.length);
    for (ViewController.OptionItem item : options.items) {
      final boolean notifications = item.id == R.id.btn_notifications;
      final int name = notifications ? (item.icon == R.drawable.baseline_notifications_off_24 ? R.string.Mute : R.string.Unmute) : listButtonName(item.id);
      if (name != 0) {
        quick.add(new ViewController.OptionItem(item.id, Lang.getString(name), item.textColor, item.icon));
      } else {
        rest.add(item);
      }
    }
    if (quick.size() < 2 || rest.isEmpty()) {
      return options;
    }
    final ViewController.Options result = new ViewController.Options(options.info, options.title, options.subtitle, rest.toArray(new ViewController.OptionItem[0]), options.maxLineCount);
    result.xgramQuick = quick.toArray(new ViewController.OptionItem[0]);
    result.xgramEditor = options.xgramEditor;
    return result;
  }

  /** The name under an icon: "Translate" and "Snooze" in place of "Translate chat" and "Snooze chat…". */
  private static String iconName (int id, String title) {
    return id == R.id.btn_xgramAutoTranslate ? Lang.getString(R.string.Translate) : id == R.id.btn_xgramLaterSnoozeChat ? Lang.getString(R.string.XgramLaterSnoozeShort) : title;
  }

  /** Whether the option would be an icon at the top (with the icons on). */
  private static boolean isIcon (String key) {
    return ICON_KEYS.contains(key) && !isHidden(key) && !isUnderMore(key);
  }

  private static int[] toArray (List<Integer> list) {
    int[] array = new int[list.size()];
    for (int i = 0; i < array.length; i++) {
      array[i] = list.get(i);
    }
    return array;
  }
}
