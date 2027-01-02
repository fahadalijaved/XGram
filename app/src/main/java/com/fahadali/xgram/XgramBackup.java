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

import org.json.JSONArray;
import org.json.JSONObject;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibSettingsManager;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.Iterator;

import me.vkryl.leveldb.LevelDB;

/**
 * Export, import and reset of XGram's settings (NagramX / exteraGram backup). Settings are stored untyped, so every
 * key prefix is listed here with its type. Local data (message history, local reads, last seen, Activity's items) is
 * not included.
 */
public final class XgramBackup {
  private XgramBackup () { }

  /** The XDrive switch: also the beginning of keys that aren't settings ({@link #reset}). */
  private static final String KEY_XDRIVE = "xgram_xdrive";

  private static final String[] BOOLEAN_PREFIXES = {XgramSettings.KEY_FLOATING_BOX,
    // XgramSettings toggles
    "xgram_ghost_dont_read", "xgram_ghost_dont_type", "xgram_ghost_offline", "xgram_ghost_schedule_send", "xgram_ghost_silent", "xgram_ghost_read_on_send",
    "xgram_ghost_local_read", "xgram_history_save_deleted", "xgram_history_save_edits", "xgram_history_save_media", "xgram_history_red_deleted",
    "xgram_hide_sponsored", "xgram_show_peer_ids", "xgram_two_pane", "xgram_icon_theme", "xgram_merge_communities", "xgram_save_last_seen", "xgram_show_seconds", "xgram_tap_time_details",
    "xgram_clean_links", "xgram_fix_link_previews", "xgram_ghost_typing_for_stickers", "xgram_allow_screenshots", "xgram_save_protected", "xgram_proxy_off_vpn", "xgram_proxy_off_wifi", "xgram_proxy_off_mobile", "xgram_hide_phone", "xgram_block_content_capture", "xgram_prefer_ipv6", "xgram_limit_message_width", "xgram_delete_for_everyone", "xgram_hide_blocked", "xgram_forward_without_author", "xgram_ai_tools", "xgram_hide_fab", "xgram_all_chats_label", "xgram_pull_to_next", "xgram_bubble_tail", "xgram_download_boost_on", "xgram_tap_to_record", "xgram_system_emoji", "xgram_tr_always", "xgram_tr_fallback", XgramSettings.KEY_TR_AUTO_ALL, XgramSettings.KEY_TR_LIST,
    XgramSettings.KEY_INLINE_VIDEO, XgramSettings.KEY_VIDEO_AUTO_HIDE,
    // Lyrics in the music player (Media, links and camera): on by default, so turning it off is kept too
    XgramSettings.KEY_PLAYER_LYRICS,
    XgramSettings.KEY_URDU_TO_URDU, XgramSettings.KEY_URDU_TO_ROMAN, // Urdu (Message box buttons)
    XgramSettings.KEY_PICTURE_TEXT, // Find text in pictures (Media, links and camera)
    XgramSettings.KEY_READ_ALOUD, // Read messages aloud (Media, links and camera)
    XgramSettings.KEY_SKIP_SILENCE, // Skip silence (Media, links and camera)
    XgramSettings.KEY_MESSAGE_REQUESTS, // Message requests (Who can see and reach you)
    XgramSettings.KEY_LIVE_UPDATES, // Live updates (How notifications arrive)
    XgramSettings.KEY_SETTINGS_PHOTO, // Your photo across the top of Settings (Menus and bars)
    XgramSettings.KEY_TEXT_FINDS, // Dates and tracking numbers (Media, links and camera)
    XgramSettings.KEY_VOICE_HQ, XgramSettings.KEY_VOICE_NOISE_FILTER, // Recording voice messages (Media, links and camera)
    // Foldables (Appearance > Large screens and foldables)
    XgramSettings.KEY_FOLD_HINGE_SPLIT, XgramSettings.KEY_FOLD_TABLETOP,
    XgramSettings.KEY_PANE_SPLIT_EVENLY, XgramSettings.KEY_PANE_RESIZABLE, XgramSettings.KEY_NAV_RAIL, XgramSettings.KEY_NAV_RAIL_NAMES, XgramSettings.KEY_BOTTOM_NAV, XgramSettings.KEY_NAV_GLIDE, XgramSettings.KEY_DRAWER_GHOST_TOP, XgramSettings.KEY_NAV_HIDE_DRAWER,
    XgramSettings.KEY_NAV_ACCOUNT_SWIPE, // no int prefix may match it ("xgram_nav_profile", "xgram_swipe_"...)
    // Pure black night mode (Appearance, with Expressive design)
    XgramSettings.KEY_PURE_BLACK,
    // Frosted bars, Hide the time on stickers and GIFs (Appearance)
    XgramSettings.KEY_FROSTED_BARS, XgramSettings.KEY_AVATAR_TINT, XgramSettings.KEY_MATCH_ICON_PACK, XgramSettings.KEY_HIDE_MEDIA_TIME,
    // Icons at the top of a chat's menu (Chats and messages > Chat menu): on by default, so turning it off is kept too
    com.fahadali.xgram.chats.XgramChatMenu.KEY_ICONS,
    // Short menus (Appearance) and the icons at the top of a message's menu: on by default too
    XgramSettings.KEY_SHORT_MENUS, com.fahadali.xgram.chats.XgramMessageMenu.KEY_ICONS,
    // Chat buttons match avatar shape (Appearance, with Expressive design)
    XgramSettings.KEY_CHAT_FABS_AVATAR_SHAPE,
    // Material icons on bot buttons (Appearance, with Expressive design): on by default, so turning it off is kept too
    XgramSettings.KEY_BOT_BUTTON_ICONS,
    XgramSettings.KEY_DRAG_DROP, XgramSettings.KEY_OPEN_BESIDE,
    XgramSettings.KEY_SAVED_CHATS_GRID, // From chats: covers instead of rows
    // Reactions in channels (Messages)
    XgramSettings.KEY_CHANNEL_REACTIONS,
    // Bubble outline (Chat style)
    XgramSettings.KEY_BUBBLE_OUTLINE, XgramSettings.KEY_BUBBLE_LINE_ACCENT,
    // Bigger text, kept for three lines (Chat list view)
    XgramSettings.KEY_CHAT_LIST_BIG_TEXT,
    // Ask before sending (Message box and sending)
    XgramSettings.KEY_ASK_SEND_STICKERS, XgramSettings.KEY_ASK_SEND_GIFS, XgramSettings.KEY_ASK_SEND_VOICE, XgramSettings.KEY_PDF, XgramSettings.KEY_ROUND_WIDE, XgramSettings.KEY_ROUND_WIDE_ON,
    // Undo send: voice and video messages wait too, faded bubbles in the chat, only the newest waits (Message box and sending)
    XgramSettings.KEY_UNDO_SEND_VOICE, XgramSettings.KEY_UNDO_SEND_BUBBLES, XgramSettings.KEY_UNDO_SEND_NEWEST,
    // Activity (Chat list), one by one: no prefix may match the per-viewer filter "xgram_actview_filter" (not a setting)
    XgramSettings.KEY_ACTIVITY_ON, XgramSettings.KEY_ACTIVITY_REACTIONS, XgramSettings.KEY_ACTIVITY_MUTED, XgramSettings.KEY_ACTIVITY_DISCUSSION,
    XgramSettings.KEY_ACTIVITY_LOOKBACK, XgramSettings.KEY_ACTIVITY_BADGE, XgramSettings.KEY_ACTIVITY_HEADER,
    // Later (Chat list)
    com.fahadali.xgram.later.XgramLater.KEY_ROW, com.fahadali.xgram.later.XgramLater.KEY_RAISE,
    // Check In defaults (Messages); the live Check Ins ("xgram_ci_") are not settings and never listed here
    XgramSettings.KEY_CHECKIN_LOCATION, XgramSettings.KEY_CHECKIN_BATTERY, XgramSettings.KEY_CHECKIN_FOLLOW,
    // Developer (debug builds): test items in the send menu; a release build never shows them, whatever is imported
    XgramSettings.KEY_SEND_MENU_TESTS,
    // Attach button while typing (Message box buttons), avatar next to the last message (Chat look)
    XgramSettings.KEY_INPUT_ATTACH_TYPING, XgramSettings.KEY_AVATAR_AT_LAST, XgramSettings.KEY_AVATAR_INLINE,
    // Lock button in the chat list (Passcode lock), Popup menu (Message menu)
    XgramSettings.KEY_HIDE_LOCK_BUTTON, XgramSettings.KEY_MESSAGE_POPUP,
    // Header buttons (Chat list): the ghost mode indicator and Search ("xgram_header_hide_" + the button)
    XgramSettings.KEY_HOLD_VIDEO_SPEED,
    XgramSettings.KEY_WALLPAPER_COLORS,
    XgramSettings.KEY_CALM_ON_SAVER,
    XgramSettings.KEY_PIN_LETTERS,
    XgramSettings.KEY_PEOPLE_BY_ONLINE,
    XgramSettings.KEY_SMALL_MUTE,
    XgramSettings.KEY_HIDE_PROXY_CHANNEL,
    XgramSettings.KEY_DRAWER_BELOW_STATUS,
    XgramSettings.KEY_FOLDER_TAB_BUTTONS,
    XgramSettings.KEY_TABS_CENTERED,
    XgramSettings.KEY_HEADER_BUTTON_HIDDEN,
    // Forwarding (Messages): the last choice, for Remember my last choice (messages, and selected text)
    XgramSettings.KEY_FORWARD_LAST_HIDDEN, XgramSettings.KEY_FORWARD_LAST_TEXT_ONLY,
    // Long press on text selects it, Double tap to react, Swipe between emoji categories (on by default, so turning it
    // off is kept too) (Messages > Gestures)
    XgramSettings.KEY_TEXT_SELECT_DRAG, XgramSettings.KEY_DOUBLE_TAP_REACT, XgramSettings.KEY_EMOJI_CATEGORY_SWIPE, XgramSettings.KEY_WORD_EMOJI, XgramSettings.KEY_MENTION_COMMA, XgramSettings.KEY_CHAT_LIST_THUMBS, XgramSettings.KEY_LIST_LINES, XgramSettings.KEY_FORUM_TOPIC_COUNT, XgramSettings.KEY_CHANNEL_FORWARD_BUTTON, XgramSettings.KEY_MESSAGE_READERS, XgramSettings.KEY_PROXY_AUTO_SORT, XgramSettings.KEY_PROXY_SUB_AUTO, XgramSettings.KEY_LIVE_CAPTIONS, XgramSettings.KEY_TIDY_SPEECH, XgramSettings.KEY_SPEECH_OWN, XgramSettings.KEY_TIDY_LATIN, XgramSettings.KEY_TIDY_PHONE_FIRST, XgramSettings.KEY_LEARN_WORDS,
    // Add to group or channel (a bot's profile): as an admin, with every right
    XgramSettings.KEY_ADD_BOT_ADMIN, XgramSettings.KEY_ADD_BOT_ALL_RIGHTS,
    // Expressive design and New look for Telegram X pages (Appearance): on by default, so turning one off is kept too
    com.fahadali.xgram.appearance.XgramExpressive.KEY, XgramSettings.KEY_COMPOSE_TGX_PAGES,
    // Haptic feedback (Appearance): on by default, so turning it off is kept too
    XgramSettings.KEY_HAPTICS,
    // Tips now and then (Know XGram): on by default too
    XgramSettings.KEY_TIPS,
    // Keyword alerts (Notifications and sounds), Local time in profiles (Messages): on by default, so turning one off is kept too
    XgramSettings.KEY_KEYWORD_ALERTS, XgramSettings.KEY_KEYWORD_CHANNELS, XgramSettings.KEY_PROFILE_LOCAL_TIME,
    XgramSettings.KEY_QUIET, XgramSettings.KEY_QUIET_CALLS, // Quiet hours (Notifications and sounds)
    // per chat / per sender
    "xgram_sb_", "xgram_ghost_ex_", "xgram_tabs_side_", "xgram_drawer_hide_", "xgram_input_hide_", XgramSettings.KEY_UNDO_SEND_EXCLUDE,
    // per account: removed by reset, but exported by Telegram user in "accounts" (see exportAccounts)
    XgramSettings.KEY_HIDE_FOLDERS, XgramSettings.KEY_HIDE_ALL_CHATS, com.fahadali.xgram.chats.XgramAutoTranslate.KEY_PREFIX,
    // Left out until 0.32: they came back at their defaults on a new phone
    "xgram_no_link_previews", "xgram_quick_results", "xgram_hold_quick_send", "xgram_stay_on_send", "xgram_photos_hd", "xgram_silent_video_gif",
    "xgram_zalgo_filter", "xgram_chat_call_buttons", "xgram_plain_time_bottom", "xgram_spoiler_no_blur", "xgram_stickers_without_pack", "xgram_join_request_approve_directly",
    "xgram_tr_suggest", "xgram_ghost_dont_read_stories", "xgram_ghost_ask_stories", "xgram_keep_view_once", "xgram_history_fade_deleted", "xgram_hide_list_emoji_status",
    "xgram_show_stories", "xgram_connection_status_start", "xgram_snow", "xgram_santa_hat", "xgram_settings_classic", "xgram_camera_video_4k",
    "xgram_camera_video_60", "xgram_feed_compact", "xgram_player_lyrics_translation", "xgram_player_lyrics_sound", "xgram_xdrive_opens_chat", "xgram_xdrive_auto_sort",
    "xgram_xdrive_hide_secrets", "xgram_xdrive_grid", "xgram_cloud_backup",
    KEY_XDRIVE,
    XgramSettings.KEY_START_FOLDER_PREFIX, // ints, never exported as booleans: isPerAccountKey
    com.fahadali.xgram.chats.XgramShareFavorites.PREFIX, // Favorite chats: ids, the same
    com.fahadali.xgram.alerts.XgramQuietHours.PREFIX // Quiet hours: who gets through, the same
  };

  /** Kept per account slot, so exported by Telegram user in "accounts" instead of as they are. */
  private static boolean isPerAccountKey (String key) {
    return key.startsWith(XgramSettings.KEY_HIDE_FOLDERS) || key.startsWith(XgramSettings.KEY_HIDE_ALL_CHATS) || key.startsWith(com.fahadali.xgram.chats.XgramAutoTranslate.KEY_PREFIX) || key.startsWith(XgramSettings.KEY_START_FOLDER_PREFIX) || key.startsWith(com.fahadali.xgram.chats.XgramShareFavorites.PREFIX) || key.startsWith(com.fahadali.xgram.alerts.XgramQuietHours.PREFIX);
  }
  /** Telegram X's own per account list of folders hidden on this device ("Hide in XGram" in Chat folders). */
  private static final String HIDDEN_FOLDERS_KEY = "disabled_chat_filter_ids";

  /** The Telegram user logged in to an account slot, or null: per account settings follow the user, not the slot. */
  private static String accountUser (TdlibAccount account) {
    long userId = account.isUnauthorized() ? 0 : account.getKnownUserId();
    return userId != 0 ? (account.isDebug() ? "test_" : "") + userId : null;
  }

  /** Every logged in account's per account settings, empty ones too, so a restore brings back what was shown. */
  private static JSONObject exportAccounts () {
    JSONObject accounts = new JSONObject();
    for (TdlibAccount account : TdlibManager.instance()) {
      String user = accountUser(account);
      if (user != null && !accounts.has(user)) {
        one(user, () -> accounts.put(user, exportAccount(account)));
      }
    }
    return accounts;
  }

  private static JSONObject exportAccount (TdlibAccount account) throws org.json.JSONException {
    JSONArray hiddenFolders = new JSONArray();
    int[] ids = Settings.instance().getIntArray(TdlibSettingsManager.key(HIDDEN_FOLDERS_KEY, account.id));
    if (ids != null) {
      for (int id : ids) {
        hiddenFolders.put(id);
      }
    }
    JSONObject values = new JSONObject();
    values.put("hideFolders", XgramSettings.instance().hideFolders(account.id));
    values.put("hideAllChats", XgramSettings.instance().hideAllChats(account.id));
    values.put("hiddenFolders", hiddenFolders);
    values.put("startFolder", XgramSettings.instance().startFolder(account.id)); // Start folder (Chat list)
    values.put("hideArchive", TdlibSettingsManager.xgramHideArchive(account)); // Archive: pinned at the top or hidden (Chat list)
    values.put("autoTranslate", com.fahadali.xgram.chats.XgramAutoTranslate.exportAccount(account.id)); // chats set in their menu
    values.put("shareFavorites", com.fahadali.xgram.chats.XgramShareFavorites.exportAccount(account.id)); // Favorite chats
    values.put("quietHours", com.fahadali.xgram.alerts.XgramQuietHours.PICKS.exportAccount(account.id)); // Quiet hours: who gets through
    values.put("later", com.fahadali.xgram.later.XgramLater.exportAccount(account.id)); // Later: pending and due items
    return values;
  }

  /** Sets the per account settings of each account here whose user is in the backup; returns how many. */
  private static int importAccounts (JSONObject accounts) throws org.json.JSONException {
    int count = 0;
    for (TdlibAccount account : TdlibManager.instance()) {
      String user = accountUser(account);
      JSONObject values = user != null ? accounts.optJSONObject(user) : null;
      if (values == null) {
        continue;
      }
      if (values.optBoolean("hideFolders", false)) {
        pmc().putBoolean(XgramSettings.hideFoldersKey(account.id), true);
      } else {
        pmc().remove(XgramSettings.hideFoldersKey(account.id));
      }
      if (values.optBoolean("hideAllChats", false)) {
        pmc().putBoolean(XgramSettings.hideAllChatsKey(account.id), true);
      } else {
        pmc().remove(XgramSettings.hideAllChatsKey(account.id));
      }
      JSONArray hiddenFolders = values.optJSONArray("hiddenFolders");
      String key = TdlibSettingsManager.key(HIDDEN_FOLDERS_KEY, account.id);
      if (hiddenFolders == null || hiddenFolders.length() == 0) {
        Settings.instance().remove(key);
      } else {
        int[] ids = new int[hiddenFolders.length()];
        for (int i = 0; i < ids.length; i++) {
          ids[i] = hiddenFolders.getInt(i);
        }
        Settings.instance().putIntArray(key, ids);
      }
      if (values.has("startFolder")) {
        pmc().putInt(XgramSettings.startFolderKey(account.id), values.optInt("startFolder", XgramSettings.START_FOLDER_FIRST));
      }
      if (values.has("hideArchive")) {
        TdlibSettingsManager.xgramSetHideArchive(account, values.optBoolean("hideArchive", false)); // older backups keep the choice
      }
      if (values.has("autoTranslate")) {
        com.fahadali.xgram.chats.XgramAutoTranslate.importAccount(account.id, values.optJSONObject("autoTranslate"));
      }
      if (values.has("shareFavorites")) {
        com.fahadali.xgram.chats.XgramShareFavorites.importAccount(account.id, values.optJSONArray("shareFavorites"));
      }
      if (values.has("quietHours")) {
        com.fahadali.xgram.alerts.XgramQuietHours.PICKS.importAccount(account.id, values.optJSONArray("quietHours"));
      }
      com.fahadali.xgram.later.XgramLater.importAccount(account.id, values.optJSONArray("later")); // Later: merged, local items win
      count++;
    }
    return count;
  }
  private static final String[] STRING_PREFIXES = {"xgram_filters", "xgram_ln_", com.fahadali.xgram.chats.XgramListMenu.KEY_PREFIX, com.fahadali.xgram.chats.XgramLocalTime.PREFIX, XgramSettings.KEY_KEYWORDS, "xgram_menu_hidden", com.fahadali.xgram.chats.XgramMessageMenu.KEY_MORE, com.fahadali.xgram.chats.XgramChatMenu.KEY_HIDDEN, com.fahadali.xgram.chats.XgramChatMenu.KEY_MORE, com.fahadali.xgram.chats.XgramMessageMenu.KEY_IN_MENU, XgramReorder.KEY_PREFIX, XgramSettings.KEY_TR_TARGET, XgramSettings.KEY_MUSIC_LINKS, XgramSettings.KEY_MY_WORDS, XgramSettings.KEY_SPELLING, XgramSettings.KEY_FIXES};
  private static final String[] INT_PREFIXES = {"xgram_tab_", "xgram_history_retention", "xgram_avatar_corners", "xgram_chat_long_press", "xgram_look_", "xgram_icon_pack", "xgram_cmode_", "xgram_update_channel", "xgram_download_boost_level", "xgram_swipe_", "xgram_tr_provider", XgramSettings.KEY_INLINE_VIDEO_START, XgramSettings.KEY_ENTER_TO_SEND, XgramSettings.KEY_PANE_LIST_WIDTH, XgramSettings.KEY_NOTIFICATION_ICON, XgramSettings.KEY_REACTION_BAR, XgramSettings.KEY_NAV_TABS, XgramSettings.KEY_NAV_PROFILE, XgramSettings.KEY_NAV_STYLE, XgramSettings.KEY_NAV_SEARCH, XgramSettings.KEY_NAV_FAB, XgramSettings.KEY_NAV_SCROLL, XgramSettings.KEY_UNDO_SEND, XgramSettings.KEY_TIDY_ENGINE, XgramSettings.KEY_ACTIVITY_BAR, XgramSettings.KEY_TRANSFERS_DAYS,
    com.fahadali.xgram.later.XgramLater.KEY_WAKE_EARLY, // Later
    XgramSettings.KEY_GRID_COLUMNS, // Photo grids resized with two fingers
    XgramSettings.KEY_TIME_PICKER, // Wheels, clock or typing, as used last
    XgramSettings.KEY_DOUBLE_TAP_RECEIVED, XgramSettings.KEY_DOUBLE_TAP_OWN, // Double tap (Gestures)
    "xgram_speech_engine", "xgram_xdrive_sort", "xgram_feed_mode",
    XgramSettings.KEY_LIST_TITLE,
    XgramSettings.KEY_UNDO_DELETE,
    XgramSettings.KEY_SCREENSHOT_BLUR,
    XgramSettings.KEY_COLOR_CONTRAST,
    XgramSettings.KEY_AUTO_SAVE_PRIVATE,
    XgramSettings.KEY_AUTO_SAVE_GROUPS,
    XgramSettings.KEY_AUTO_SAVE_CHANNELS,
    XgramSettings.KEY_VIDEO_QUALITY_WIFI,
    XgramSettings.KEY_VIDEO_QUALITY_MOBILE,
    XgramSettings.KEY_APP_FONT, // Font (Appearance): applies at the next start
    XgramSettings.KEY_APP_SIZE, // App size (Appearance): applies at the next start
    XgramSettings.KEY_KEEP_SCREEN_ON, // Keep screen on (Media, links and camera)
    XgramSettings.KEY_COMPOSER_SIZE, // Message box size: as a switch before, which made every backup empty once it was changed
    XgramSettings.KEY_CHECKIN_TIMER, XgramSettings.KEY_CHECKIN_GRACE, XgramSettings.KEY_CHECKIN_RADIUS, // Check In
    XgramSettings.KEY_QUIET_FROM, XgramSettings.KEY_QUIET_TO, XgramSettings.KEY_QUIET_DAYS, // Quiet hours
    XgramSettings.KEY_COLOR_SOURCE, XgramSettings.KEY_COLOR_SEED, XgramSettings.KEY_COLOR_STYLE, // Colours (Appearance)
    XgramSettings.KEY_FORWARD_SENDER, // Forwarding (Messages)
    XgramSettings.KEY_MENU_STYLE, // Menus (Appearance): Sheets or Compact popups
    XgramSettings.KEY_SETTINGS_HOME, // Settings page (Appearance): List or Cards
    XgramSettings.KEY_LOADING_SHAPES, // Loading shapes (Appearance)
    XgramSettings.KEY_CHAT_SWIPE, // Swipe a chat left (Chat list)
    XgramSettings.KEY_PROFILE_TAB, // Default profile tab (Messages)
    XgramSettings.KEY_NIGHT_SURFACES, // Pure black or Night blue (Appearance)
    // Chat export's last media types and size limit: the exact keys (a bare "xgram_export_" prefix would read the
    // running export's string key as an int)
    com.fahadali.xgram.export.ExportOptions.KEY_TYPES, com.fahadali.xgram.export.ExportOptions.KEY_SIZE_MB};
  /** Data rather than settings: exported and imported, but kept by {@link #reset}. */
  private static final String[] LONG_PREFIXES = {"xgram_bm_"};

  private static LevelDB pmc () {
    return Settings.instance().pmc();
  }

  private interface Value {
    void put () throws Exception;
  }

  /** A value that can't be read (another type than its list says) is left out: it must not cost all the others. */
  private static void one (String key, Value value) {
    try {
      value.put();
    } catch (Throwable t) {
      org.thunderdog.challegram.Log.w("Settings backup: %s is left out", t, key);
    }
  }

  /** All settings as JSON, or null when it can't be made. */
  public static @androidx.annotation.Nullable String export () {
    try {
      JSONObject booleans = new JSONObject(), strings = new JSONObject(), ints = new JSONObject();
      for (String prefix : BOOLEAN_PREFIXES) {
        for (LevelDB.Entry entry : pmc().find(prefix)) {
          if (isBooleanKey(entry.key()) && !isPerAccountKey(entry.key())) {
            one(entry.key(), () -> booleans.put(entry.key(), entry.asBoolean()));
          }
        }
      }
      for (String prefix : STRING_PREFIXES) {
        for (LevelDB.Entry entry : pmc().find(prefix)) {
          one(entry.key(), () -> strings.put(entry.key(), pmc().getString(entry.key(), "")));
        }
      }
      for (String prefix : INT_PREFIXES) {
        for (LevelDB.Entry entry : pmc().find(prefix)) {
          // A font of your own is a file, which isn't in the backup (and its name is no number)
          one(entry.key(), () -> {
            final boolean isOwnFont = entry.key().equals(XgramSettings.KEY_APP_FONT_OWN) || entry.key().equals(XgramSettings.KEY_APP_FONT) && entry.asInt() == com.fahadali.xgram.appearance.XgramFonts.OWN;
            if (!entry.key().startsWith("xgram_tabs_side_") && !isOwnFont) {
              ints.put(entry.key(), entry.asInt());
            }
          });
        }
      }
      JSONObject longs = new JSONObject();
      for (String prefix : LONG_PREFIXES) {
        for (LevelDB.Entry entry : pmc().find(prefix)) {
          one(entry.key(), () -> longs.put(entry.key(), entry.asLong()));
        }
      }
      JSONObject root = new JSONObject();
      root.put("app", "XGram");
      root.put("version", 1);
      root.put("booleans", booleans);
      root.put("strings", strings);
      root.put("ints", ints);
      root.put("longs", longs);
      root.put("accounts", exportAccounts());
      return root.toString(2);
    } catch (Throwable t) {
      org.thunderdog.challegram.Log.e("Settings backup: export failed", t);
      return null;
    }
  }

  private static boolean hasPrefix (String key, String[] prefixes) {
    for (String prefix : prefixes) {
      if (key.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isBooleanKey (String key) {
    for (String prefix : BOOLEAN_PREFIXES) {
      if (prefix.endsWith("_") ? key.startsWith(prefix) : key.equals(prefix)) {
        return true;
      }
    }
    return false;
  }

  /** {@code json} is a settings backup made by {@link #export} (the app marker), without importing anything. */
  public static boolean isBackup (String json) {
    try {
      return "XGram".equals(new JSONObject(json.trim()).optString("app"));
    } catch (Throwable t) {
      return false;
    }
  }

  /** Imports settings exported by {@link #export}. Returns the number of values set, or -1 if it isn't a backup. */
  public static int importJson (String json) {
    try {
      JSONObject root = new JSONObject(json.trim());
      if (!"XGram".equals(root.optString("app"))) {
        return -1;
      }
      int count = 0;
      JSONObject booleans = root.optJSONObject("booleans");
      if (booleans != null) {
        for (Iterator<String> it = booleans.keys(); it.hasNext(); ) {
          final String key = it.next();
          if (key.startsWith("xgram_") && isBooleanKey(key) && !isPerAccountKey(key)) {
            one(key, () -> pmc().putBoolean(key, booleans.getBoolean(key)));
            count++;
          }
        }
        if (!pmc().getBoolean(XgramSettings.KEY_PICTURE_TEXT, false)) { // Find text in pictures is off now
          com.fahadali.xgram.chats.XgramPictureText.forgetNow();
        }
        if (booleans.has(XgramSettings.KEY_INLINE_VIDEO)) {
          // The restored Play videos in chat choice counts as one made after the one-time switch-on
          // (XgramSettings.loadInlineVideo), which would otherwise turn it back on at the next start.
          pmc().putBoolean(XgramSettings.KEY_INLINE_VIDEO_V2, true);
        }
      }
      JSONObject strings = root.optJSONObject("strings");
      if (strings != null) {
        for (Iterator<String> it = strings.keys(); it.hasNext(); ) {
          final String key = it.next();
          if (key.equals("xgram_filters") || key.startsWith("xgram_ln_") || key.startsWith(com.fahadali.xgram.chats.XgramListMenu.KEY_PREFIX) || key.startsWith(com.fahadali.xgram.chats.XgramLocalTime.PREFIX) || key.equals(XgramSettings.KEY_KEYWORDS) || key.equals("xgram_menu_hidden") || key.equals(com.fahadali.xgram.chats.XgramMessageMenu.KEY_MORE) || key.equals(com.fahadali.xgram.chats.XgramChatMenu.KEY_HIDDEN) || key.equals(com.fahadali.xgram.chats.XgramChatMenu.KEY_MORE) || key.equals(com.fahadali.xgram.chats.XgramMessageMenu.KEY_IN_MENU) || key.startsWith(XgramReorder.KEY_PREFIX) || key.equals(XgramSettings.KEY_TR_TARGET) || key.equals(XgramSettings.KEY_MUSIC_LINKS) || key.equals(XgramSettings.KEY_MY_WORDS) || key.equals(XgramSettings.KEY_SPELLING) || key.equals(XgramSettings.KEY_SPELLING_FOUND) || key.equals(XgramSettings.KEY_FIXES)) {
            one(key, () -> pmc().putString(key, strings.getString(key)));
            count++;
          }
        }
      }
      JSONObject ints = root.optJSONObject("ints");
      if (ints != null) {
        for (Iterator<String> it = ints.keys(); it.hasNext(); ) {
          final String key = it.next();
          if (key.startsWith("xgram_tab_") || key.startsWith("xgram_cmode_") || key.equals("xgram_history_retention") || key.equals("xgram_avatar_corners") || key.equals("xgram_chat_long_press") || key.equals("xgram_download_boost_level") || key.equals("xgram_swipe_left") || key.equals("xgram_swipe_right") || key.equals(XgramSettings.KEY_DOUBLE_TAP_RECEIVED) || key.equals(XgramSettings.KEY_DOUBLE_TAP_OWN) || key.equals("xgram_tr_provider") || key.equals(XgramSettings.KEY_INLINE_VIDEO_START) || key.equals(XgramSettings.KEY_ENTER_TO_SEND) || key.equals(XgramSettings.KEY_PANE_LIST_WIDTH) || key.equals(XgramSettings.KEY_NOTIFICATION_ICON) || key.equals(XgramSettings.KEY_REACTION_BAR) || key.equals(XgramSettings.KEY_NAV_TABS) || key.equals(XgramSettings.KEY_NAV_PROFILE) || key.equals(XgramSettings.KEY_NAV_STYLE) || key.equals(XgramSettings.KEY_NAV_SEARCH) || key.equals(XgramSettings.KEY_NAV_FAB) || key.equals(XgramSettings.KEY_NAV_SCROLL) || key.equals(XgramSettings.KEY_UNDO_SEND) || key.equals(XgramSettings.KEY_ACTIVITY_BAR) ||
            key.startsWith("xgram_look_") || key.equals(com.fahadali.xgram.appearance.XgramIconPack.KEY) || key.equals("xgram_update_channel") || // Chat look, Icons, Updates
            key.equals(com.fahadali.xgram.later.XgramLater.KEY_WAKE_EARLY) || // Later
            key.equals(XgramSettings.KEY_LIST_TITLE) ||
            key.equals("xgram_speech_engine") || key.equals("xgram_xdrive_sort") || key.equals("xgram_feed_mode") ||
            key.equals(XgramSettings.KEY_TIDY_ENGINE) || // Tidy up with
            key.equals(XgramSettings.KEY_PROFILE_TAB) || // Default profile tab
            key.equals(XgramSettings.KEY_UNDO_DELETE) ||
            key.equals(XgramSettings.KEY_SCREENSHOT_BLUR) ||
            key.equals(XgramSettings.KEY_COLOR_CONTRAST) ||
            key.equals(XgramSettings.KEY_AUTO_SAVE_PRIVATE) ||
            key.equals(XgramSettings.KEY_AUTO_SAVE_GROUPS) ||
            key.equals(XgramSettings.KEY_AUTO_SAVE_CHANNELS) ||
            key.equals(XgramSettings.KEY_VIDEO_QUALITY_WIFI) ||
            key.equals(XgramSettings.KEY_VIDEO_QUALITY_MOBILE) ||
            key.equals(XgramSettings.KEY_APP_FONT) || // Font
            key.equals(XgramSettings.KEY_APP_SIZE) || // App size
            key.equals(XgramSettings.KEY_KEEP_SCREEN_ON) || // Keep screen on
            key.equals(XgramSettings.KEY_TRANSFERS_DAYS) || // Uploads and downloads: how long finished ones stay
            key.equals(XgramSettings.KEY_COMPOSER_SIZE) || // Message box size
            key.equals(XgramSettings.KEY_CHECKIN_TIMER) || key.equals(XgramSettings.KEY_CHECKIN_GRACE) || key.equals(XgramSettings.KEY_CHECKIN_RADIUS) || // Check In
            key.equals(XgramSettings.KEY_QUIET_FROM) || key.equals(XgramSettings.KEY_QUIET_TO) || key.equals(XgramSettings.KEY_QUIET_DAYS) || // Quiet hours
            key.equals(XgramSettings.KEY_COLOR_SOURCE) || key.equals(XgramSettings.KEY_COLOR_SEED) || key.equals(XgramSettings.KEY_COLOR_STYLE) || // Colours
            key.equals(XgramSettings.KEY_FORWARD_SENDER) || // Forwarding
            key.equals(XgramSettings.KEY_MENU_STYLE) || // Menus
            key.equals(XgramSettings.KEY_SETTINGS_HOME) || // Settings page
            key.equals(XgramSettings.KEY_LOADING_SHAPES) || // Loading shapes
            key.equals(XgramSettings.KEY_CHAT_SWIPE) || // Swipe a chat left
            key.equals(XgramSettings.KEY_TIME_PICKER) || // Wheels, clock or typing
            key.startsWith(XgramSettings.KEY_GRID_COLUMNS) || // Photo grids resized with two fingers
            key.equals(XgramSettings.KEY_NIGHT_SURFACES) || // Pure black or Night blue
            key.equals(com.fahadali.xgram.export.ExportOptions.KEY_TYPES) || key.equals(com.fahadali.xgram.export.ExportOptions.KEY_SIZE_MB)) { // Chat export
            one(key, () -> pmc().putInt(key, ints.getInt(key)));
            count++;
          }
        }
      }
      if (booleans != null && booleans.has(XgramSettings.KEY_BUBBLE_OUTLINE) && (ints == null || !ints.has(XgramSettings.KEY_BUBBLE_LINE))) {
        pmc().remove(XgramSettings.KEY_BUBBLE_LINE); // an older backup: its switch counts, not the width set here
      }
      JSONObject longs = root.optJSONObject("longs");
      if (longs != null) {
        for (Iterator<String> it = longs.keys(); it.hasNext(); ) {
          final String key = it.next();
          if (hasPrefix(key, LONG_PREFIXES)) {
            one(key, () -> pmc().putLong(key, longs.getLong(key)));
            count++;
          }
        }
      }
      JSONObject accounts = root.optJSONObject("accounts");
      if (accounts != null) {
        count += importAccounts(accounts);
      }
      com.fahadali.xgram.alerts.XgramKeywordAlerts.onWordsChanged();
      com.fahadali.xgram.chats.XgramMyWords.reload();
      return count;
    } catch (Throwable t) {
      return -1;
    }
  }

  /** Removes every XGram setting (not the message history or the login). The app restarts to apply defaults. */
  public static void reset () {
    for (String prefix : BOOLEAN_PREFIXES) {
      if (prefix.equals(KEY_XDRIVE)) {
        pmc().remove(prefix); // as a prefix it would take XDrive's saved keys and folders too
      } else {
        pmc().removeByPrefix(prefix);
      }
    }
    for (String prefix : STRING_PREFIXES) {
      pmc().removeByPrefix(prefix);
    }
    for (String prefix : INT_PREFIXES) {
      pmc().removeByPrefix(prefix);
    }
    com.fahadali.xgram.chats.XgramPictureText.forgetNow(); // Find text in pictures is off again
    // Ghost mode is off after a reset: counters lowered on this device go back to the server's.
    com.fahadali.xgram.ghost.XgramLocalRead.clearAll();
    com.fahadali.xgram.chats.XgramAutoTranslate.reload();
    com.fahadali.xgram.chats.XgramShareFavorites.reload();
    com.fahadali.xgram.alerts.XgramQuietHours.PICKS.reload();
    com.fahadali.xgram.chats.XgramChatMenu.reload();
    com.fahadali.xgram.chats.XgramListMenu.reload();
    com.fahadali.xgram.alerts.XgramKeywordAlerts.onWordsChanged();
    com.fahadali.xgram.chats.XgramMyWords.reload();
  }
}
