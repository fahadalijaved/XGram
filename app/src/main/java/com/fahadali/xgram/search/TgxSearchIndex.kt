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
package com.fahadali.xgram.search

import android.os.Build
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramSettingsController
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.compose.XgramComposeController
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.XgramSettingsPages
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.ui.SettingsNotificationController
import org.thunderdog.challegram.ui.SettingsPrivacyController
import org.thunderdog.challegram.config.Config
import org.thunderdog.challegram.config.Device
import org.thunderdog.challegram.core.BiometricAuthentication
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.theme.Theme
import org.thunderdog.challegram.theme.ThemeInfo
import org.thunderdog.challegram.theme.ThemeManager
import org.thunderdog.challegram.ui.PasscodeSetupController
import org.thunderdog.challegram.ui.SettingsPasskeysController
import org.thunderdog.challegram.unsorted.Passcode
import org.thunderdog.challegram.unsorted.Settings

/**
 * The Telegram X part of the settings search: every Telegram X settings page and the rows people look for, written
 * out by hand. Every title, icon, id and keyword is an R reference, so a renamed or removed string or row breaks the
 * build instead of the search.
 *
 * Rule: a new Telegram X row that a user can look for gets a line here (or its id goes in [IGNORED]).
 * scripts/audit_settings_search.py lists rows of the indexed pages that are in neither; debug builds log rows that a
 * result could not find (XgramSearchHighlight).
 *
 * A page is opened the way its parent page opens it (TgxSearchOpen). Building the index sends nothing to TDLib.
 */
internal object TgxSearchIndex {
  val pages = ArrayList<TgxPage>()
  val rows = ArrayList<TgxRow>()

  /**
   * Rows of the indexed pages left out on purpose: per-chat or per-user lists, radio options of dialogs, rows that need
   * the storage or the network statistics, debug-only, crash screen and source code rows, suggestions, edit fields, rows
   * that only show while something about calls needs fixing or was changed (accept calls here, full screen alerts, reset),
   * rows whose result opens their page directly (XGram, Push services, Premium), rows of XGram's pages (Ghost mode too) that
   * XGram's part of the index has (its categories, What's new, Support), Themes in the Classic settings layout (found on
   * Appearance). Ids starting with btn_secret_, btn_test_, btn_tdlib_ (debug sections) and btn_customChat_ (one chat's
   * notifications) are left out as a whole.
   */
  @JvmField
  val IGNORED: IntArray = intArrayOf(
    R.id.btn_suggestion, R.id.btn_sourceCodeChanges, R.id.btn_tdlib, R.id.btn_session, R.id.btn_currentSession,
    R.id.btn_showMore, R.id.btn_calls_vibrate, R.id.btn_calls_ringtone,
    R.id.btn_showOtherChats, R.id.btn_storagePath, R.id.btn_testingUtils,
    R.id.btn_xgramPushRegisterAgain, R.id.btn_alwaysAllow, R.id.btn_neverAllow, R.id.btn_chatDoNotTranslateAppLang,
    R.id.btn_chatDoNotTranslateSelected, R.id.btn_appLogs, R.id.language, R.id.btn_xgramSettings, R.id.btn_xgramTgxPrivacy,
    R.id.btn_pushService, R.id.btn_experiment, R.id.btn_launchApp, R.id.btn_update, R.id.btn_showError, R.id.btn_shareError,
    R.id.btn_eraseDatabase, R.id.btn_changePhoneNumber, R.id.btn_logout, R.id.btn_checkUpdates, R.id.btn_dataUsageOther,
    R.id.btn_autoNightModeScheduled_timeOn, R.id.btn_autoNightModeScheduled_timeOff, R.id.btn_autoNightModeScheduled_location,
    R.id.btn_xgramPremium, R.id.btn_xgramSectionChats, R.id.btn_xgramSectionBackup, R.id.btn_xgramGuide, R.id.btn_xgramWhatsNew, R.id.btn_xgramAboutSupport,
    R.id.btn_themeSettings, R.id.btn_xgramSectionFilters, R.id.btn_xgramSectionHistory, R.id.btn_xgramSectionActivity,
    R.id.btn_xgramSectionCheckIn, R.id.btn_xgramSectionKeywords, R.id.btn_xgramSectionQuiet, R.id.btn_xgramTopicNotify, // the last one: only in a group's own notifications
    R.id.btn_calls_acceptOnDevice, R.id.btn_fullScreenAlerts, R.id.btn_resetCallSettings
  )

  /** One Settings: the name a page has there (its row on the main Settings page and its own title), 0: Telegram X's. */
  fun oneSettingsTitle(key: String): Int = when (key) {
    "notif" -> R.string.XgramMainNotifications
    "language" -> R.string.XgramMainLanguage
    else -> 0
  }

  private val ALWAYS: (SearchEnv) -> Boolean = { true }
  private val NONE = IntArray(0)

  private fun kw(vararg res: Int): IntArray = res

  private fun page(
    key: String,
    title: Int,
    icon: Int,
    parent: TgxPage?,
    parentRow: RowRef?,
    sentence: Int = 0,
    kw: IntArray = NONE,
    visible: (SearchEnv) -> Boolean = ALWAYS,
    open: (OpenCtx) -> Opened
  ): TgxPage {
    val p = TgxPage(key, title, sentence, icon, parent, parentRow, kw, visible, open)
    pages.add(p)
    return p
  }

  /** A row of [page] that opens [page] and is pointed at; key "t:" + [key]. */
  private fun row(
    page: TgxPage,
    key: String,
    title: Int,
    row: RowRef?,
    icon: Int = 0,
    group: Int = 0,
    sentence: Int = 0,
    kw: IntArray = NONE,
    visible: (SearchEnv) -> Boolean = ALWAYS,
    soft: Boolean = false,
    open: ((OpenCtx) -> Opened)? = null,
    toggle: InlineToggle? = null,
    titleText: (() -> String)? = null
  ) {
    rows.add(TgxRow(page, "t:$key", title, sentence, row, icon, group, kw, visible, soft, null, open, toggle, titleText))
  }

  /** A page, listed on [on] (its path): it opens [target]; key "t:" + [key]. */
  private fun entry(
    on: TgxPage,
    key: String,
    target: TgxPage,
    title: Int = target.title,
    sentence: Int = target.sentence,
    icon: Int = target.icon,
    group: Int = 0,
    kw: IntArray = target.kw,
    visible: (SearchEnv) -> Boolean = target.visible
  ) {
    rows.add(TgxRow(on, "t:$key", title, sentence, null, icon, group, kw, visible, false, target, null, null, null))
  }

  private fun push(make: (OpenCtx) -> org.thunderdog.challegram.navigation.ViewController<*>): (OpenCtx) -> Opened =
    { ctx -> Opened.Push(make(ctx)) }

  // Pages

  private lateinit var settings: TgxPage
  private lateinit var devices: TgxPage
  private lateinit var websites: TgxPage
  private lateinit var notifications: TgxPage
  private lateinit var calls: TgxPage
  private lateinit var appearance: TgxPage
  private lateinit var colorsNight: TgxPage
  private lateinit var chatList: TgxPage
  private lateinit var messages: TgxPage
  private lateinit var archive: TgxPage
  private lateinit var data: TgxPage
  private lateinit var storage: TgxPage
  private lateinit var networkUsage: TgxPage
  private lateinit var proxy: TgxPage
  private lateinit var privacy: TgxPage
  private lateinit var privacyRules: TgxPage
  private lateinit var privacyDevice: TgxPage
  private lateinit var privacySecret: TgxPage
  private lateinit var privacyAccount: TgxPage
  private lateinit var privacyHidden: TgxPage
  private lateinit var notifEvents: TgxPage
  private lateinit var notifBadge: TgxPage
  private lateinit var notifDelivery: TgxPage
  private lateinit var blocked: TgxPage
  private lateinit var passcode: TgxPage
  private lateinit var themes: TgxPage
  private lateinit var tweaks: TgxPage
  private lateinit var chatOptions: TgxPage
  private lateinit var voiceOptions: TgxPage
  private lateinit var stickers: TgxPage
  private lateinit var language: TgxPage
  private lateinit var translation: TgxPage
  private lateinit var folders: TgxPage
  private lateinit var logout: TgxPage
  private lateinit var appLogs: TgxPage

  /** Notifications of private chats, groups and channels. */
  private val scopes = arrayOfNulls<TgxPage>(3)

  /** The privacy rule pages, in the privacy page's order, with the key part of each. */
  private val ruleKeys = arrayOf("status", "photo", "audio", "birthdate", "bio", "phone", "findByPhone", "forwards", "invites", "voice", "calls", "p2p")
  private val rulePages = arrayOfNulls<TgxPage>(ruleKeys.size)

  init {
    definePages()
    settingsRows()
    devicesRows()
    notificationRows()
    dataRows()
    privacyRows()
    passcodeRows()
    themeRows()
    interfaceRows()
    stickerRows()
    languageRows()
    folderRows()
    accountRows()
  }

  private fun definePages() {
    settings = page("settings", R.string.Settings, R.drawable.baseline_settings_24, null, null) { Opened.MainSettings }
    devices = page(
      "devices", R.string.Devices, R.drawable.baseline_devices_other_24, settings, RowRef(R.id.btn_devices),
      kw = kw(R.string.XgramSearchKwSessions), open = push { TgxSearchOpen.sessions(it.context, it.tdlib) }
    )
    notifications = page(
      "notif", R.string.Notifications, R.drawable.baseline_notifications_24, settings, RowRef(R.id.btn_notificationSettings),
      kw = kw(R.string.XgramSearchKwNotify), open = push { TgxSearchOpen.notifications(it.context, it.tdlib) }
    )
    calls = page(
      "calls", R.string.Calls, R.drawable.baseline_call_24, notifications, RowRef(R.id.btn_xgramLinkCalls),
      kw = kw(R.string.XgramSearchKwCalls), open = push { TgxSearchOpen.callSettings(it.context, it.tdlib) }
    )
    val scopeTitles = intArrayOf(R.string.PrivateChats, R.string.Groups, R.string.Channels)
    val scopeIcons = intArrayOf(R.drawable.baseline_person_24, R.drawable.baseline_group_24, R.drawable.baseline_bullhorn_24)
    val scopeKeys = arrayOf("private", "groups", "channels")
    for (i in 0 until 3) {
      val which = i
      scopes[i] = page(
        "notif/" + scopeKeys[i], scopeTitles[i], scopeIcons[i], notifications,
        RowRef(R.id.btn_notifications_snooze, data = { TgxSearchOpen.isScope(it, which) }),
        kw = kw(R.string.XgramSearchKwNotify), open = push { TgxSearchOpen.notificationScope(it.context, it.tdlib, which) }
      )
    }
    // XGram's pages (both designs) that open a Telegram X page: only for the path and the way back to the row, their own
    // rows are XGram's part of the index. Appearance: Telegram X's Themes page (the color theme and night mode), on Colors and night mode
    appearance = page(
      "appearance", R.string.XgramAppearance, R.drawable.baseline_palette_24, settings, RowRef(R.id.btn_xgramSectionAppearance),
      open = push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_APPEARANCE) }
    )
    colorsNight = page(
      "colorsNight", R.string.XgramColorsNight, R.drawable.baseline_palette_24, appearance, RowRef(R.id.btn_xgramColorsNight),
      open = push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_COLORS_NIGHT) }
    )
    // Chat list: Telegram X's Archive settings, in Archive
    chatList = page(
      "chatList", R.string.XgramChatList, R.drawable.baseline_forum_24, settings, RowRef(R.id.btn_xgramSectionChatList),
      open = push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_CHAT_LIST) }
    )
    // Chats and messages: Telegram X's Media, links and camera and Stickers and emoji, at the top
    messages = page(
      "messages", R.string.XgramMessages, R.drawable.baseline_chat_bubble_24, settings, RowRef(R.id.btn_xgramSectionChats),
      open = push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_MESSAGES) }
    )
    archive = page(
      "archive", R.string.ArchiveSettings, R.drawable.baseline_archive_24, chatList, RowRef(R.id.btn_archiveSettings),
      kw = kw(R.string.XgramSearchKwArchive), open = push { TgxSearchOpen.archiveSettings(it.context, it.tdlib) }
    )
    data = page(
      "data", R.string.DataSettings, R.drawable.baseline_data_usage_24, settings, RowRef(R.id.btn_chatSettings),
      kw = kw(R.string.XgramSearchKwDataUsage, R.string.XgramSearchKwStorage), open = push { TgxSearchOpen.data(it.context, it.tdlib) }
    )
    storage = page(
      "storage", R.string.StorageUsage, R.drawable.baseline_storage_24, data, RowRef(R.id.btn_storageUsage),
      kw = kw(R.string.XgramSearchKwStorage), open = push { TgxSearchOpen.storage(it.context, it.tdlib) }
    )
    networkUsage = page(
      "net", R.string.NetworkUsage, R.drawable.baseline_import_export_24, data, RowRef(R.id.btn_dataUsageTotal),
      kw = kw(R.string.XgramSearchKwDataUsage), open = push { TgxSearchOpen.networkUsage(it.context, it.tdlib) }
    )
    proxy = page(
      "proxy", R.string.Proxy, R.drawable.baseline_security_24, data, RowRef(R.id.btn_proxy),
      kw = kw(R.string.XgramSearchKwProxy), open = push { TgxSearchOpen.proxy(it.context, it.tdlib) }
    )
    privacy = page(
      "privacy", R.string.PrivacySettings, R.drawable.baseline_lock_24, settings, RowRef(R.id.btn_privacySettings),
      kw = kw(R.string.XgramSearchKwSecurity, R.string.XgramSearchKwPrivacyRule), open = push { TgxSearchOpen.privacy(it.context, it.tdlib) }
    )
    fun part(key: String, title: Int, icon: Int, id: Int, which: Int) =
      page(key, title, icon, privacy, RowRef(id), kw = kw(R.string.XgramSearchKwPrivacyRule), open = push { TgxSearchOpen.privacyPart(it.context, it.tdlib, which) })
    privacyRules = part("privacyRules", R.string.XgramPrivacyRules, R.drawable.baseline_visibility_24, R.id.btn_xgramPrivacyRules, SettingsPrivacyController.PART_RULES)
    privacyDevice = part("privacyDevice", R.string.XgramHeaderDevice, R.drawable.xgram_m3e_r4pre_device_phone_24, R.id.btn_xgramPrivacyDevice, SettingsPrivacyController.PART_DEVICE)
    privacySecret = part("privacySecret", R.string.SecretChats, R.drawable.baseline_lock_24, R.id.btn_xgramPrivacySecret, SettingsPrivacyController.PART_SECRET)
    privacyAccount = part("privacyAccount", R.string.XgramPrivacyAccount, R.drawable.baseline_perm_contact_calendar_24, R.id.btn_xgramPrivacyAccount, SettingsPrivacyController.PART_ACCOUNT)
    privacyHidden = part("privacyHidden", R.string.XgramHiddenChats, R.drawable.baseline_eye_off_24, R.id.btn_xgramPrivacyHidden, SettingsPrivacyController.PART_HIDDEN)
    fun section(key: String, title: Int, icon: Int, id: Int, which: Int) =
      page(key, title, icon, notifications, RowRef(id), kw = kw(R.string.XgramSearchKwNotify), open = push { TgxSearchOpen.notificationSection(it.context, it.tdlib, which) })
    notifEvents = section("notifEvents", R.string.XgramNotifEvents, R.drawable.baseline_volume_up_24, R.id.btn_xgramNotifEvents, SettingsNotificationController.Section.XGRAM_EVENTS)
    notifBadge = section("notifBadge", R.string.BadgeCounter, R.drawable.baseline_apps_24, R.id.btn_xgramNotifBadge, SettingsNotificationController.Section.APP_BADGE)
    notifDelivery = section("notifDelivery", R.string.XgramNotifDelivery, R.drawable.baseline_sync_24, R.id.btn_xgramNotifDelivery, SettingsNotificationController.Section.XGRAM_DELIVERY)
    websites = page(
      "websites", R.string.WebSessionsTitle, R.drawable.baseline_public_24, privacy, RowRef(R.id.btn_sessions),
      kw = kw(R.string.XgramSearchKwSessions, R.string.XgramSearchKwWebsites), open = push { TgxSearchOpen.websites(it.context, it.tdlib) }
    )
    blocked = page(
      "blocked", R.string.BlockedSenders, R.drawable.baseline_remove_circle_24, privacyRules, RowRef(R.id.btn_blockedSenders),
      kw = kw(R.string.XgramSearchKwBlocked), open = push { TgxSearchOpen.blocked(it.context, it.tdlib) }
    )
    row(privacyRules, "privacyRules/requests", R.string.XgramRequests, RowRef(R.id.btn_xgramRequests), kw = kw(R.string.XgramSearchKwRequests))
    val rules = TgxSearchOpen.privacyRules()
    for (i in rules.indices) {
      val setting = rules[i]
      val extra = when (setting.getConstructor()) {
        TdApi.UserPrivacySettingShowStatus.CONSTRUCTOR -> R.string.XgramSearchKwLastSeen
        TdApi.UserPrivacySettingShowPhoneNumber.CONSTRUCTOR, TdApi.UserPrivacySettingAllowFindingByPhoneNumber.CONSTRUCTOR -> R.string.XgramSearchKwPhone
        TdApi.UserPrivacySettingAllowCalls.CONSTRUCTOR, TdApi.UserPrivacySettingAllowPeerToPeerCalls.CONSTRUCTOR -> R.string.XgramSearchKwCalls
        TdApi.UserPrivacySettingShowBirthdate.CONSTRUCTOR -> R.string.XgramSearchKwBirthday
        TdApi.UserPrivacySettingShowBio.CONSTRUCTOR -> R.string.XgramSearchKwBio
        TdApi.UserPrivacySettingShowProfilePhoto.CONSTRUCTOR -> R.string.XgramSearchKwProfile
        else -> 0
      }
      rulePages[i] = page(
        "rule/" + ruleKeys[i], TgxSearchOpen.privacyRuleName(setting), TgxSearchOpen.privacyRuleIcon(setting), privacyRules,
        RowRef(R.id.btn_privacyRule, longId = setting.getConstructor().toLong()),
        kw = if (extra != 0) kw(R.string.XgramSearchKwPrivacyRule, extra) else kw(R.string.XgramSearchKwPrivacyRule)
      ) { ctx ->
        // Voice and video messages without Premium: Telegram X's Premium alert on the privacy page's row instead.
        val c = TgxSearchOpen.privacyRule(ctx.context, ctx.tdlib, setting)
        if (c != null) Opened.Push(c) else Opened.Parent
      }
    }
    passcode = page(
      "passcode", R.string.PasscodeTitle, R.drawable.baseline_lock_24, privacy, RowRef(R.id.btn_passcode),
      sentence = R.string.XgramR6B8PasscodeLock, kw = kw(R.string.XgramSearchKwPasscode)
    ) { ctx ->
      // With a passcode set, the unlock screen comes first: the row is pointed at once the settings show.
      Opened.Gated({ it is PasscodeSetupController }) { TgxSearchOpen.openPasscode(ctx.from) }
    }
    // The classic look's: with Expressive design its color themes change nothing, and night mode is on Colors and night mode
    themes = page(
      "themes", R.string.Themes, R.drawable.baseline_palette_24, colorsNight, RowRef(R.id.btn_xgramAutoNightMode),
      kw = kw(R.string.XgramSearchKwDark, R.string.XgramSearchKwCustomTheme), visible = { !XgramExpressive.isEnabled() }, open = push { TgxSearchOpen.themes(it.context, it.tdlib) }
    )
    tweaks = page(
      "ui", R.string.XgramMainAdvanced, R.drawable.baseline_extension_24, settings, RowRef(R.id.btn_tweakSettings),
      kw = kw(R.string.XgramSearchKwInterface), open = push { TgxSearchOpen.interfaceOptions(it.context, it.tdlib) }
    )
    // One Settings: Tweaks' chat items have their own page, opened from Chats and messages
    chatOptions = page(
      "chatOptions", R.string.XgramChatOptions, R.drawable.baseline_image_24, messages, RowRef(R.id.btn_xgramLinkChatOptions),
      kw = kw(R.string.XgramSearchKwMedia), open = push { TgxSearchOpen.chatOptions(it.context, it.tdlib) }
    )
    voiceOptions = page(
      "voiceOptions", R.string.XgramHeaderVoiceVideo, R.drawable.baseline_mic_24, chatOptions, RowRef(R.id.btn_xgramVoiceVideo),
      kw = kw(R.string.XgramSearchKwMedia), open = push { TgxSearchOpen.voiceOptions(it.context, it.tdlib) }
    )
    stickers = page(
      "stickers", R.string.StickersAndEmoji, R.drawable.deproko_baseline_stickers_filled_24, messages, RowRef(R.id.btn_xgramLinkStickers),
      kw = kw(R.string.XgramSearchKwStickers, R.string.XgramSearchKwEmoji, R.string.XgramSearchKwReactions)
    ) { ctx ->
      Opened.Push(TgxSearchOpen.stickers(ctx.context, ctx.tdlib, ctx.settings()))
    }
    language = page(
      "language", R.string.Language, R.drawable.baseline_language_24, settings, RowRef(R.id.btn_languageSettings),
      kw = kw(R.string.XgramSearchKwLanguage), open = push { TgxSearchOpen.language(it.context, it.tdlib) }
    )
    // One Translation page, XGram's (its rows are XGram's part of the index); Telegram X's page is only its Do not
    // translate now, opened from there
    translation = page(
      "translate", R.string.Translation, R.drawable.baseline_translate_24, language, RowRef(R.id.btn_chatTranslateStyle),
      kw = kw(R.string.XgramSearchKwTranslate),
      open = push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_TRANSLATION) }
    )
    folders = page(
      "folders", R.string.ChatFolders, R.drawable.baseline_folder_copy_24, settings, RowRef(R.id.btn_chatFolders),
      kw = kw(R.string.XgramSearchKwFolders), visible = { Settings.instance().chatFoldersEnabled() },
      open = push { TgxSearchOpen.folders(it.context, it.tdlib) }
    )
    logout = page(
      "logout", R.string.LogOut, R.drawable.baseline_logout_24, settings, null,
      kw = kw(R.string.XgramSearchKwAccount, R.string.XgramSearchKwAccounts), open = push { TgxSearchOpen.logOut(it.context, it.tdlib) }
    )
    appLogs = page(
      "logs", R.string.AppLogs, R.drawable.baseline_build_24, settings, RowRef(R.id.btn_build),
      kw = kw(R.string.XgramSearchKwDebug, R.string.XgramSearchKwVersion), open = push { TgxSearchOpen.appLogs(it.context, it.tdlib) }
    )
  }

  private fun settingsRows() {
    val s = settings
    row(s, "settings/userId", R.string.UserId, RowRef(R.id.btn_peer_id), R.drawable.baseline_identifier_24,
      kw = kw(R.string.XgramSearchKwProfile), visible = { Settings.instance().showPeerIds() })
    row(s, "settings/username", R.string.Username, null, R.drawable.baseline_alternate_email_24,
      kw = kw(R.string.XgramSearchKwUsername), open = push { TgxSearchOpen.editUsername(it.context, it.tdlib) })
    row(s, "settings/phone", R.string.Phone, RowRef(R.id.btn_phone), R.drawable.baseline_phone_24, kw = kw(R.string.XgramSearchKwPhone))
    row(s, "settings/changeNumber", R.string.PhoneNumberChange, null, R.drawable.baseline_sim_card_24,
      kw = kw(R.string.XgramSearchKwPhone), open = push { TgxSearchOpen.changeNumber(it.context, it.tdlib) })
    row(s, "settings/birthday", R.string.Birthdate, RowRef(R.id.btn_birthdate), R.drawable.baseline_cake_variant_24,
      kw = kw(R.string.XgramSearchKwBirthday), visible = { it.tdlib.myUserFull()?.birthdate != null })
    row(s, "settings/bio", R.string.UserBio, null, R.drawable.baseline_info_24,
      kw = kw(R.string.XgramSearchKwBio), open = push { TgxSearchOpen.editBio(it.context, it.tdlib) })
    row(s, "settings/channel", R.string.XgramMyChannel, RowRef(R.id.btn_xgramMyChannel), R.drawable.baseline_bullhorn_24, kw = kw(R.string.XgramSearchKwProfile))
    row(s, "settings/name", R.string.EditName, null, R.drawable.baseline_edit_24,
      kw = kw(R.string.XgramSearchKwProfile), open = push { TgxSearchOpen.editName(it.context, it.tdlib) })
    entry(s, "settings/devices", devices)
    // The XGram page is only in the Classic settings layout
    row(s, "settings/xgram", R.string.XgramSettings, null, R.drawable.baseline_stars_24, kw = kw(R.string.XgramSearchKwXgram),
      visible = { XgramSettings.instance().classicSettingsLayout() },
      open = push { XgramSettingsPages.main(it.context, it.tdlib) })
    entry(s, "settings/notifications", notifications)
    entry(notifications, "settings/calls", calls)
    entry(s, "settings/data", data)
    entry(s, "settings/privacy", privacy)
    entry(messages, "settings/stickers", stickers)
    // XGram's own Themes page (the theme pack) is "Themes" in its part of the index: this one by the link that opens it
    entry(colorsNight, "settings/themes", themes, title = R.string.XgramAllThemes)
    entry(messages, "settings/chatOptions", chatOptions)
    row(s, "settings/premium", R.string.XgramMainPremium, null, R.drawable.baseline_premium_star_24,
      open = push { XgramComposeController.create(it.context, it.tdlib, XgramPage.PREMIUM) })
    row(s, "settings/appUpdates", R.string.XgramUpdAppUpdates, RowRef(R.id.btn_xgramAppUpdates), R.drawable.baseline_system_update_24,
      kw = kw(R.string.XgramSearchKwVersion, R.string.XgramSearchKwUpdateChannel))
    entry(s, "settings/interface", tweaks)
    entry(s, "settings/folders", folders)
    entry(s, "settings/language", language)
    // Outbound rows: the result points at them, it never opens the chat or the page itself.
    row(s, "settings/group", R.string.XgramAboutGroup, RowRef(R.id.btn_xgramAboutGroup), R.drawable.baseline_forum_24, kw = kw(R.string.XgramSearchKwSupport),
      visible = { !XgramSettings.instance().classicSettingsLayout() })
    // Rows of the page in the Classic settings layout; otherwise a tap on the version has them: the result points there
    for (classic in booleanArrayOf(true, false)) {
      val at = { id: Int -> RowRef(if (classic) id else R.id.btn_build) }
      val here: (SearchEnv) -> Boolean = { XgramSettings.instance().classicSettingsLayout() == classic }
      val end = if (classic) "" else "AtVersion"
      row(s, "settings/help$end", R.string.AskAQuestion, at(R.id.btn_help), R.drawable.baseline_live_help_24, kw = kw(R.string.XgramSearchKwSupport), visible = here)
      row(s, "settings/faq$end", R.string.TelegramFAQ, at(R.id.btn_faq), R.drawable.baseline_help_24, kw = kw(R.string.XgramSearchKwFaq), visible = here)
      row(s, "settings/policy$end", R.string.PrivacyPolicy, at(R.id.btn_privacyPolicy), R.drawable.baseline_policy_24, visible = here)
      row(s, "settings/source$end", R.string.ViewSourceCode, if (classic) RowRef(R.id.btn_sourceCode, data = { it == null }) else RowRef(R.id.btn_build),
        R.drawable.baseline_code_24, kw = kw(R.string.XgramSearchKwSource), visible = here)
    }
    row(s, "settings/copyReport", R.string.CopyReportData, RowRef(R.id.btn_copyDebug), R.drawable.baseline_bug_report_24,
      kw = kw(R.string.XgramSearchKwDebug), visible = { Config.SHOW_COPY_REPORT_DETAILS_IN_SETTINGS })
    row(s, "settings/version", R.string.XgramAboutVersion, RowRef(R.id.btn_build), R.drawable.baseline_info_24,
      kw = kw(R.string.XgramSearchKwVersion, R.string.XgramSearchKwDebug))
    // Night mode: its switch flips it right in the results; the row opens Themes at Auto night mode.
    val isExpressive = XgramExpressive.isEnabled()
    row(
      if (isExpressive) colorsNight else themes, "settings/nightMode", R.string.NightMode,
      if (isExpressive) RowRef(R.id.btn_xgramAutoNightMode) else RowRef(afterHeader = R.string.AutoNightMode), R.drawable.baseline_brightness_2_24,
      kw = kw(R.string.XgramSearchKwDark, R.string.XgramSearchKwPower),
      toggle = InlineToggle({ Theme.isDark() }) { ThemeManager.instance().toggleNightMode() },
      open = if (isExpressive) push { XgramSettingsPages.open(it.context, it.tdlib, XgramSettingsController.SECTION_COLORS_NIGHT, R.id.btn_xgramAutoNightMode) } else null
    )
    entry(s, "logout", logout)
    entry(s, "logs", appLogs, kw = kw(R.string.XgramSearchKwDebug))
  }

  private fun devicesRows() {
    val d = devices
    row(d, "devices/qr", R.string.ScanQR, RowRef(R.id.btn_qrLogin), R.drawable.xt3000_baseline_qrcode_scan_24,
      kw = kw(R.string.XgramSearchKwSessions), visible = { it.tdlib.allowQrLoginCamera() })
    row(d, "devices/ttl", R.string.SessionTerminateTtl, RowRef(R.id.btn_sessionTtl), R.drawable.baseline_auto_delete_24,
      kw = kw(R.string.XgramSearchKwSessions))
    row(d, "devices/terminateAll", R.string.TerminateAllSessions, RowRef(R.id.btn_terminateAllSessions), R.drawable.baseline_cancel_24,
      sentence = R.string.XgramM3eR4preSbTerminateAll, kw = kw(R.string.XgramSearchKwSessions), soft = true)
    entry(privacy, "websites", websites)
    row(websites, "websites/disconnectAll", R.string.TerminateAllWebSessions, RowRef(R.id.btn_terminateAllSessions), R.drawable.baseline_cancel_24,
      kw = kw(R.string.XgramSearchKwWebsites), soft = true)
  }

  private fun notificationRows() {
    val n = notifications
    row(n, "notif/mode", R.string.NotificationsMode, RowRef(afterHeader = R.string.NotificationsMode),
      kw = kw(R.string.XgramSearchKwAccounts), visible = { it.tdlib.context().isMultiUser() })
    entry(n, "notif/private", scopes[0]!!)
    entry(n, "notif/groups", scopes[1]!!)
    entry(n, "notif/channels", scopes[2]!!)
    row(notifDelivery, "notif/unifiedPush", R.string.XgramUnifiedPush, RowRef(R.id.btn_xgramUnifiedPush), kw = kw(R.string.XgramSearchKwPush))
    row(notifDelivery, "notif/fetchMissing", R.string.ForegroundSync, RowRef(R.id.btn_foregroundSync), kw = kw(R.string.XgramSearchKwPower),
      visible = { !Config.FOREGROUND_SYNC_ALWAYS_ENABLED })
    row(notifEvents, "notif/inChatSounds", R.string.InChatSound, RowRef(R.id.btn_inApp_chatSounds))
    row(notifEvents, "notif/newContacts", R.string.EventNewContact2, RowRef(R.id.btn_events_contactJoined), kw = kw(R.string.XgramSearchKwContacts))
    row(notifEvents, "notif/scheduled", R.string.EventScheduledMessage, RowRef(R.id.btn_events_sentScheduled))
    row(notifEvents, "notif/archiveMute", R.string.ArchiveNonContacts, RowRef(R.id.btn_archiveMuteNonContacts), group = R.string.UnknownChats,
      kw = kw(R.string.XgramSearchKwArchive), visible = { it.tdlib.autoArchiveAvailable() })
    row(notifEvents, "notif/silenceNonContacts", R.string.MuteNonContacts, RowRef(R.id.btn_silenceNonContacts), group = R.string.UnknownChats)
    row(notifBadge, "notif/badgeMuted", R.string.BadgeCounterMuted, RowRef(R.id.btn_appBadgeCountMuted), kw = kw(R.string.XgramSearchKwBadge))
    row(notifBadge, "notif/badgeArchived", R.string.BadgeCounterArchive, RowRef(R.id.btn_appBadgeCountArchive), kw = kw(R.string.XgramSearchKwBadge))
    row(notifBadge, "notif/badgeMessages", R.string.BadgeCounterMessages, RowRef(R.id.btn_appBadgeCountMessages), kw = kw(R.string.XgramSearchKwBadge))
    row(notifDelivery, "notif/liveUpdates", R.string.XgramLiveUpdates, RowRef(R.id.btn_xgramLiveUpdates), kw = kw(R.string.XgramSearchKwLiveUpdates),
      visible = { com.fahadali.xgram.push.XgramLiveUpdates.isAvailable() })
    row(notifDelivery, "notif/merge", R.string.NotificationMerge, RowRef(R.id.btn_mergeCategories), group = R.string.NotificationAdvanced)
    // Replaced by the error row while notifications are blocked
    row(notifDelivery, "notif/system", R.string.SystemNotificationSettings, RowRef(R.id.btn_showAdvanced, stringRes = R.string.SystemNotificationSettings),
      group = R.string.NotificationAdvanced, kw = kw(R.string.XgramSearchKwSystem), soft = true)

    val c = calls
    row(c, "calls/channel", R.string.NotificationChannelMore, RowRef(R.id.btn_calls_channel), kw = kw(R.string.XgramSearchKwCalls),
      visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O })
    row(c, "calls/passcode", R.string.PasscodeRequireForCalls, RowRef(R.id.btn_passcodeCalls), kw = kw(R.string.XgramSearchKwPasscode))
    row(c, "calls/confirm", R.string.ConfirmCalls, RowRef(R.id.btn_confirmCalls), kw = kw(R.string.XgramSearchKwCalls))

    val scopeKeys = arrayOf("private", "groups", "channels")
    for (i in 0 until 3) {
      val p = scopes[i]!!
      val k = "notif/" + scopeKeys[i] + "/"
      row(p, k + "enabled", R.string.NotificationsSetting, RowRef(R.id.btn_notifications_snooze), kw = kw(R.string.XgramSearchKwMute))
      row(p, k + "preview", R.string.MessagePreview, RowRef(R.id.btn_notifications_preview))
      row(p, k + "imagePreview", R.string.MessageContentPreview, RowRef(R.id.btn_notifications_contentPreview),
        visible = { Config.NEED_NOTIFICATION_CONTENT_PREVIEW }, soft = true)
      row(p, k + "vibrate", R.string.Vibrate, RowRef(R.id.btn_notifications_vibrate), soft = true)
      row(p, k + "sound", R.string.Sound, RowRef(R.id.btn_notifications_sound), soft = true)
      row(p, k + "light", R.string.NotificationsLed, RowRef(R.id.btn_notifications_led))
      row(p, k + "importance", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) R.string.NotificationImportance else R.string.NotificationsPriority,
        RowRef(R.id.btn_notifications_priorityOrImportance), kw = kw(R.string.XgramSearchKwImportance), soft = true)
      row(p, k + "channel", R.string.NotificationChannelMore, RowRef(R.id.btn_notifications_channel),
        visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O })
      row(p, k + "dismissed", R.string.IncludeDismissed, RowRef(R.id.btn_notifications_includeDismissed))
      if (i == 0) {
        row(p, k + "secretLock", R.string.ShowSecret, RowRef(R.id.btn_hideSecretChats), kw = kw(R.string.XgramSearchKwSecret))
      } else if (i == 1) {
        row(p, k + "mentions", R.string.Mentions, RowRef(R.id.btn_events_mentions))
        row(p, k + "pinned", R.string.PinnedMessages, RowRef(R.id.btn_events_pinnedMessages))
      }
    }

    val a = archive
    row(a, "archive/unmuted", R.string.ArchiveSettingUnmutedChats, RowRef(R.id.btn_keepUnmutedChatsArchived), group = R.string.ArchiveSettingUnmutedChatsTitle)
    row(a, "archive/folders", R.string.ArchiveSettingFolderChats, RowRef(R.id.btn_keepFolderChatsArchived), group = R.string.ArchiveSettingFolderChatsTitle,
      visible = { it.tdlib.hasFolders() }, soft = true)
    row(a, "archive/unknown", R.string.ArchiveNonContacts, RowRef(R.id.btn_archiveMuteNonContacts), group = R.string.UnknownChats, soft = true)
    row(a, "archive/asFolder", R.string.ArchiveAppearanceToggle, RowRef(R.id.btn_archiveAsFolder), group = R.string.ArchiveAppearanceTitle,
      visible = { it.tdlib.hasFolders() }, soft = true)
  }

  private fun dataRows() {
    val d = data
    entry(d, "data/storage", storage)
    entry(d, "data/network", networkUsage)
    row(d, "data/saveFiles", R.string.XgramSaveFolderFiles, RowRef(R.id.btn_xgramSaveFolderFiles), group = R.string.XgramSaveFolders, kw = kw(R.string.XgramSearchKwSaveFolder))
    row(d, "data/autoSavePrivate", R.string.InPrivateChats, RowRef(R.id.btn_xgramAutoSavePrivate), group = R.string.XgramAutoSave, kw = kw(R.string.XgramAutoSaveWords))
    row(d, "data/autoSaveGroups", R.string.InGroups, RowRef(R.id.btn_xgramAutoSaveGroups), group = R.string.XgramAutoSave, kw = kw(R.string.XgramAutoSaveWords))
    row(d, "data/autoSaveChannels", R.string.InChannels, RowRef(R.id.btn_xgramAutoSaveChannels), group = R.string.XgramAutoSave, kw = kw(R.string.XgramAutoSaveWords))
    row(d, "data/saveMedia", R.string.XgramSaveFolderMedia, RowRef(R.id.btn_xgramSaveFolderMedia), group = R.string.XgramSaveFolders, kw = kw(R.string.XgramSearchKwSaveFolder))
    row(d, "data/saver", R.string.DataSaver, RowRef(R.id.btn_dataSaver), kw = kw(R.string.XgramSearchKwPower, R.string.XgramSearchKwDataUsage))
    row(d, "data/saverAuto", R.string.TurnOnAutomatically, RowRef(R.id.btn_dataSaverForce), group = R.string.DataSaver)
    row(d, "data/lessCalls", R.string.VoipUseLessData, RowRef(R.id.btn_lessDataForCalls), group = R.string.Connection, kw = kw(R.string.XgramSearchKwCalls))
    entry(d, "data/proxy", proxy, group = R.string.Connection)
    // XGram's, from its Network page (gone): Prefer IPv6 in Connection, Download boost under Automatic media download
    row(d, "data/ipv6", R.string.XgramPreferIpv6, RowRef(R.id.btn_xgramPreferIpv6), group = R.string.Connection)
    row(d, "data/autodl", R.string.AutomaticMediaDownload, RowRef(afterHeader = R.string.AutomaticMediaDownload), kw = kw(R.string.XgramSearchKwDownload))
    row(d, "data/autodl/private", R.string.InPrivateChats, RowRef(R.id.btn_inPrivateChats), group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwDownload))
    row(d, "data/autodl/groups", R.string.InGroups, RowRef(R.id.btn_inGroupChats), group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwDownload))
    row(d, "data/autodl/channels", R.string.InChannels, RowRef(R.id.btn_inChannelChats), group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwDownload))
    row(d, "data/limitMobile", R.string.RestrictOverMobile, RowRef(R.id.btn_mediaMobileLimits, reveal = R.id.btn_showAdvanced),
      group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwDownload, R.string.XgramSearchKwSizeLimit))
    row(d, "data/limitWifi", R.string.RestrictOnWiFi, RowRef(R.id.btn_mediaWiFiLimits, reveal = R.id.btn_showAdvanced),
      group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwSizeLimit))
    row(d, "data/limitRoaming", R.string.RestrictOnRoaming, RowRef(R.id.btn_mediaRoamingLimits, reveal = R.id.btn_showAdvanced),
      group = R.string.AutomaticMediaDownload, kw = kw(R.string.XgramSearchKwSizeLimit))
    row(d, "data/downloadBoost", R.string.XgramDownloadBoost, RowRef(R.id.btn_xgramDownloadBoost), group = R.string.AutomaticMediaDownload,
      kw = kw(R.string.XgramSearchKwDownload, R.string.XgramSearchKwSpeed))
    row(d, "data/downloadBoostLevel", R.string.XgramBoostStrength, RowRef(R.id.btn_xgramDownloadBoostLevel), group = R.string.AutomaticMediaDownload,
      kw = kw(R.string.XgramSearchKwDownload, R.string.XgramSearchKwSpeed))

    val st = storage
    row(st, "storage/keepMedia", R.string.KeepMedia, RowRef(R.id.btn_keepMedia), kw = kw(R.string.XgramSearchKwKeepMedia))
    row(st, "storage/settings", R.string.SettingsAndThemes, RowRef(R.id.btn_settings))
    row(st, "storage/localizations", R.string.LanguageDatabase, RowRef(R.id.btn_languageSettings))
    row(st, "storage/localDb", R.string.LocalDatabase, RowRef(R.id.btn_localDatabase), kw = kw(R.string.XgramSearchKwDatabase))
    row(st, "storage/media", R.string.MediaAndFiles, RowRef(R.id.btn_clearCache))

    val net = networkUsage
    row(net, "net/mobile", R.string.MobileUsage, RowRef(R.id.btn_dataUsageMobile), R.drawable.baseline_signal_cellular_alt_24)
    row(net, "net/wifi", R.string.WiFiUsage, RowRef(R.id.btn_dataUsageWiFi), R.drawable.baseline_wifi_24)
    row(net, "net/roaming", R.string.RoamingUsage, RowRef(R.id.btn_dataUsageRoaming), R.drawable.baseline_public_24)
    row(net, "net/reset", R.string.ResetStatistics, RowRef(R.id.btn_resetNetworkStats))

    val p = proxy
    row(p, "proxy/add", R.string.ProxyAdd, RowRef(R.id.btn_addProxy), R.drawable.baseline_add_24)
    row(p, "proxy/autoSwitch", R.string.ProxyAutoSwitch, RowRef(R.id.btn_proxyAutoSwitch), visible = { Settings.instance().availableProxyCount > 0 })
    row(p, "proxy/none", R.string.ProxyNone, RowRef(R.id.btn_noProxy), group = R.string.ProxyConnections)
    row(p, "proxy/fastest", R.string.XgramProxyFastest, RowRef(R.id.btn_xgramProxyFastest), R.drawable.baseline_flash_on_24, kw = kw(R.string.XgramSearchKwProxy))
    // XGram's Turn proxy off (from its Network page, gone) and the list's own options
    row(p, "proxy/offVpn", R.string.XgramProxyOffVpn, RowRef(R.id.btn_xgramProxyOffVpn), group = R.string.XgramProxyRules, kw = kw(R.string.XgramSearchKwProxy))
    row(p, "proxy/offWifi", R.string.XgramProxyOffWifi, RowRef(R.id.btn_xgramProxyOffWifi), group = R.string.XgramProxyRules, kw = kw(R.string.XgramSearchKwProxy))
    row(p, "proxy/offMobile", R.string.XgramProxyOffMobile, RowRef(R.id.btn_xgramProxyOffMobile), group = R.string.XgramProxyRules, kw = kw(R.string.XgramSearchKwProxy))
    row(p, "proxy/autoSort", R.string.XgramProxyAutoSort, RowRef(R.id.btn_xgramProxyAutoSort), kw = kw(R.string.XgramSearchKwProxy))
    row(p, "proxy/subAuto", R.string.XgramProxySubAuto, RowRef(R.id.btn_xgramProxySubAuto), kw = kw(R.string.XgramSearchKwProxy))
    row(p, "proxy/calls", R.string.UseProxyForCalls, RowRef(R.id.btn_useProxyForCalls), group = R.string.ProxyOther, kw = kw(R.string.XgramSearchKwCalls), soft = true)
  }

  private fun privacyRows() {
    val p = privacy
    entry(p, "privacy/sessions", devices, title = R.string.SessionsTitle, group = R.string.SecurityTitle)
    entry(p, "privacy/passcode", passcode, group = R.string.SecurityTitle)
    row(p, "privacy/2fa", R.string.TwoStepVerification, RowRef(R.id.btn_2fa), R.drawable.mrgrigri_baseline_textbox_password_24,
      group = R.string.SecurityTitle, kw = kw(R.string.XgramSearchKw2fa))
    row(p, "privacy/2fa/changePassword", R.string.ChangePassword, RowRef(R.id.btn_2fa), R.drawable.mrgrigri_baseline_textbox_password_24,
      group = R.string.TwoStepVerification, kw = kw(R.string.XgramSearchKw2fa))
    row(p, "privacy/2fa/recoveryEmail", R.string.SetRecoveryEmail, RowRef(R.id.btn_2fa), R.drawable.baseline_alternate_email_24,
      group = R.string.TwoStepVerification, kw = kw(R.string.XgramSearchKw2fa))
    row(p, "privacy/loginEmail", R.string.LoginEmail, RowRef(R.id.btn_loginEmail), R.drawable.baseline_alternate_email_24,
      group = R.string.SecurityTitle, soft = true)
    row(p, "privacy/passkeys", R.string.Passkeys, RowRef(R.id.btn_passkeys), R.drawable.baseline_vpn_key_24,
      group = R.string.SecurityTitle, visible = { SettingsPasskeysController.isAvailable(it.tdlib) })
    // Ghost mode, Filters and Saved history are XGram's part of the index. Hidden chats: pointed at, its password is asked there
    row(privacyHidden, "privacy/hiddenChats", R.string.XgramHiddenChatsOpen, RowRef(R.id.btn_xgramHiddenChats), R.drawable.baseline_eye_off_24)
    row(privacyHidden, "privacy/hiddenChatsPassword", R.string.XgramHiddenChatsChange, RowRef(R.id.btn_xgramHiddenChatsPassword), R.drawable.baseline_eye_off_24,
      visible = { com.fahadali.xgram.chats.XgramHiddenChats.hasPin(it.tdlib) })
    row(privacyHidden, "privacy/hiddenChatsFinger", R.string.XgramHiddenChatsFinger, RowRef(R.id.btn_xgramHiddenChatsFinger), R.drawable.baseline_eye_off_24,
      visible = { com.fahadali.xgram.chats.XgramHiddenChats.canUseFingerprint(it.tdlib) })
    // XGram's This device (from its Ghost mode page) with Telegram X's switches for restricted content (from Interface)
    row(privacyDevice, "privacy/allowScreenshots", R.string.XgramAllowScreenshots, RowRef(R.id.btn_xgramAllowScreenshots),
      kw = kw(R.string.XgramSearchKwScreenshot))
    row(privacyDevice, "privacy/allowSaving", R.string.XgramSaveProtected, RowRef(R.id.btn_xgramSaveProtected),
      kw = kw(R.string.XgramSearchKwScreenshot, R.string.XgramSearchKwExportProtected))
    row(privacyDevice, "privacy/hidePhone", R.string.XgramHidePhone, RowRef(R.id.btn_xgramHidePhone),
      kw = kw(R.string.XgramSearchKwPhone, R.string.XgramSearchKwScreenshot))
    row(privacyDevice, "privacy/contentCapture", R.string.XgramBlockContentCapture, RowRef(R.id.btn_xgramBlockContentCapture),
      kw = kw(R.string.XgramSearchKwScreenshot))
    row(privacyDevice, "privacy/sensitive", R.string.DisplaySensitiveContent, RowRef(R.id.btn_restrictSensitiveContent),
      kw = kw(R.string.XgramSearchKwSensitive),
      visible = { it.tdlib.canIgnoreSensitiveContentRestriction() && (TgxSearchOpen.sideLoaded() || it.tdlib.ignoreSensitiveContentRestrictions()) })
    row(privacyDevice, "privacy/ignoreRestrictions", R.string.IgnoreRestrictions, RowRef(R.id.btn_ignoreContentRestrictions),
      kw = kw(R.string.XgramSearchKwSensitive), visible = { TgxSearchOpen.sideLoaded() || !Settings.instance().needRestrictContent() })
    entry(privacyRules, "privacy/blocked", blocked)
    for (i in rulePages.indices) {
      entry(privacyRules, "privacy/rule/" + ruleKeys[i], rulePages[i]!!)
    }
    row(privacyRules, "privacy/newChats", R.string.PrivacyMessagePreview, RowRef(R.id.btn_newChatsPrivacy), R.drawable.baseline_chat_bubble_24,
      kw = kw(R.string.XgramSearchKwNewChats))
    row(privacyAccount, "privacy/newChatsTtl", R.string.XgramNewChatsTtl, RowRef(R.id.btn_xgramNewChatsTtl), group = R.string.Chats, kw = kw(R.string.XgramNewChatsTtlWords))
    row(privacyAccount, "privacy/suggestContacts", R.string.SuggestContacts, RowRef(R.id.btn_suggestContacts), group = R.string.Contacts, kw = kw(R.string.XgramSearchKwContacts))
    row(privacyAccount, "privacy/deleteSynced", R.string.SyncContactsDelete, RowRef(R.id.btn_resetContacts), group = R.string.Contacts, kw = kw(R.string.XgramSearchKwContacts))
    row(privacyAccount, "privacy/syncContacts", R.string.SyncContacts, RowRef(R.id.btn_syncContacts), group = R.string.Contacts, kw = kw(R.string.XgramSearchKwContacts))
    row(privacyAccount, "privacy/payments", R.string.PrivacyPaymentsClear, RowRef(R.id.btn_clearPaymentAndShipping), group = R.string.PrivacyBots, kw = kw(R.string.XgramSearchKwPayments))
    row(privacySecret, "privacy/secretPreviews", R.string.SecretWebPage, RowRef(R.id.btn_secretLinkPreviews), kw = kw(R.string.XgramSearchKwSecret))
    row(privacySecret, "privacy/hideSecret", R.string.HideSecret, RowRef(R.id.btn_hideSecretChats), kw = kw(R.string.XgramSearchKwSecret))
    row(privacySecret, "privacy/incognitoKeyboard", R.string.IncognitoKeyboard, RowRef(R.id.btn_incognitoMode), kw = kw(R.string.XgramSearchKwKeyboard))
    row(privacySecret, "privacy/mapProvider", R.string.MapPreviewProvider, RowRef(R.id.btn_mapProvider), kw = kw(R.string.XgramSearchKwMaps))
    row(privacyAccount, "privacy/drafts", R.string.PrivacyDeleteCloudDrafts, RowRef(R.id.btn_clearAllDrafts), group = R.string.PrivacyAdvanced, kw = kw(R.string.XgramSearchKwDrafts))
    row(privacyAccount, "privacy/accountTtl", R.string.DeleteAccountIfAwayFor2, RowRef(R.id.btn_accountTTL), group = R.string.PrivacyAdvanced,
      kw = kw(R.string.XgramSearchKwAccount, R.string.XgramSearchKwSelfDestruct))
    // Destructive: pointed at, never run
    row(privacyAccount, "privacy/deleteAccount", R.string.DeleteMyAccount, RowRef(R.id.btn_deleteAccount), group = R.string.PrivacyAdvanced, kw = kw(R.string.XgramSearchKwAccount))

    // On the rule pages
    val status = rulePages[0]!!
    row(status, "rule/status/hideReadTime", R.string.HideReadTime, RowRef(R.id.btn_togglePermission, stringRes = R.string.HideReadTime),
      kw = kw(R.string.XgramSearchKwLastSeen), soft = true)
    val photo = rulePages[1]!!
    row(photo, "rule/photo/public", R.string.PublicPhoto, RowRef(R.id.btn_togglePermission, stringRes = R.string.PublicPhoto),
      kw = kw(R.string.XgramSearchKwProfile), soft = true)

    // Expressive design: the "Block user" row above the list, added once the blocked list loads
    row(blocked, "blocked/add", R.string.BlockUser, RowRef(R.id.btn_blockSender), R.drawable.baseline_block_24,
      kw = kw(R.string.XgramSearchKwBlocked), visible = { it.expressive }, soft = true)
    // Telegram X's look: blocking starts from the header's add button; the result opens Blocked users
    row(blocked, "blocked/add", R.string.BlockUser, null, R.drawable.baseline_block_24,
      kw = kw(R.string.XgramSearchKwBlocked), visible = { !it.expressive })
  }

  private fun passcodeRows() {
    val p = passcode
    val enabled: (SearchEnv) -> Boolean = { Passcode.instance().isEnabled }
    row(p, "passcode/lock", R.string.PasscodeItem, RowRef(R.id.btn_passcode), R.drawable.baseline_lock_24, sentence = R.string.XgramR6B8PasscodeLock)
    row(p, "passcode/change", R.string.ChangePasscode, RowRef(R.id.btn_passcode_change), R.drawable.mrgrigri_baseline_textbox_password_24,
      sentence = R.string.XgramR6B8ChangePasscode, visible = enabled)
    if (BiometricAuthentication.ONLY_FINGERPRINT) {
      row(p, "passcode/biometrics", R.string.passcode_fingerprint, RowRef(R.id.btn_biometrics), R.drawable.baseline_fingerprint_24,
        sentence = R.string.XgramR6B8UnlockFingerprint, visible = { Passcode.instance().isEnabled && BiometricAuthentication.isAvailable() }, soft = true)
    } else {
      row(p, "passcode/biometrics", R.string.passcode_biometrics, RowRef(R.id.btn_biometrics), R.drawable.baseline_fingerprint_24,
        sentence = R.string.XgramR6B8UnlockBiometrics, visible = { Passcode.instance().isEnabled && BiometricAuthentication.isAvailable() }, soft = true)
    }
    row(p, "passcode/invisible", R.string.passcode_passcodeInvisibility, RowRef(R.id.btn_pattern), R.drawable.baseline_eye_off_24,
      sentence = R.string.XgramR6B8PasscodeInvisibility, visible = enabled, soft = true)
    row(p, "passcode/letters", R.string.XgramPinLetters, RowRef(R.id.btn_xgramPinLetters), R.drawable.baseline_format_text_24,
      kw = kw(R.string.XgramSearchKwPinLetters), visible = { Passcode.instance().isEnabled && Passcode.instance().getMode() == Passcode.MODE_PINCODE }, soft = true)
    row(p, "passcode/autoLock", R.string.AutoLock, RowRef(R.id.btn_passcode_auto), R.drawable.xgram_r6_b8_timer_24,
      sentence = R.string.XgramR6B8AutoLock, kw = kw(R.string.XgramSearchKwAutoLock), visible = enabled)
    row(p, "passcode/notifContent", R.string.AllowNotifications, RowRef(R.id.btn_notificationContent), R.drawable.baseline_notifications_24,
      sentence = R.string.XgramR6B8NotificationsContent, kw = kw(R.string.XgramSearchKwNotify), visible = enabled)
    row(p, "passcode/screenCapture", R.string.ScreenCapture, RowRef(R.id.btn_screenCapture), R.drawable.xgram_r6_b8_screenshot_24,
      sentence = R.string.XgramR6B8ScreenCapture, kw = kw(R.string.XgramSearchKwScreenshot), visible = enabled)
  }

  private fun themeRows() {
    val t = themes
    // Bubbles, wallpaper, icon pack, message style and chat list view: XGram's part of the index (Appearance, Chat list)
    row(t, "themes/colorTheme", R.string.ColorTheme, RowRef(afterHeader = R.string.ColorTheme), kw = kw(R.string.XgramSearchKwDark))
    // The built-in themes; their names are read when the index is built
    for (info in ThemeManager.instance().builtinThemes) {
      val themeInfo: ThemeInfo = info
      val themeId = themeInfo.id
      val dark = Theme.isDarkTheme(themeId)
      row(
        t, "themes/theme/$themeId", ThemeManager.getBuiltinThemeName(themeId), RowRef(R.id.btn_theme, data = { (it as? ThemeInfo)?.id == themeId }),
        R.drawable.baseline_palette_24, group = R.string.ColorTheme, kw = if (dark) kw(R.string.XgramSearchKwDark) else NONE
      )
    }
    row(t, "themes/create", R.string.ThemeCreate, RowRef(R.id.btn_themeCreate), group = R.string.ColorTheme, kw = kw(R.string.XgramSearchKwCustomTheme))
    row(t, "themes/autoNight", R.string.AutoNightMode, RowRef(afterHeader = R.string.AutoNightMode), kw = kw(R.string.XgramSearchKwDark, R.string.XgramSearchKwAutoNight))
  }

  private fun interfaceRows() {
    val u = tweaks
    // Media, links and camera, with XGram's own rows
    val playback = R.string.XgramHeaderPlayback
    val links = R.string.XgramHeaderLinks
    val camera = R.string.XgramHeaderCamera
    row(chatOptions, "ui/autoplayGifs", R.string.AutoplayGifs, RowRef(R.id.btn_autoplayGIFs), group = playback, kw = kw(R.string.XgramSearchKwMedia, R.string.XgramSearchKwPower))
    row(chatOptions, "ui/inlineVideo", R.string.XgramInlineVideo, RowRef(R.id.btn_xgramInlineVideo), group = playback, kw = kw(R.string.XgramSearchKwMedia))
    row(chatOptions, "ui/videoQualityWifi", R.string.XgramQualityWifi, RowRef(R.id.btn_xgramVideoQualityWifi), group = playback, kw = kw(R.string.XgramSearchKwQuality))
    row(chatOptions, "ui/videoQualityMobile", R.string.XgramQualityMobile, RowRef(R.id.btn_xgramVideoQualityMobile), group = playback, kw = kw(R.string.XgramSearchKwQuality))
    row(chatOptions, "ui/inlineVideoStart", R.string.XgramInlineVideoStart, RowRef(R.id.btn_xgramInlineVideoStart), group = playback, kw = kw(R.string.XgramSearchKwMedia))
    row(chatOptions, "ui/videoAutoHide", R.string.XgramVideoAutoHide, RowRef(R.id.btn_xgramVideoAutoHide), group = playback, kw = kw(R.string.XgramSearchKwMedia))
    row(chatOptions, "ui/spoilerNoBlur", R.string.XgramSpoilerNoBlur, RowRef(R.id.btn_xgramSpoilerNoBlur), group = playback, kw = kw(R.string.XgramSearchKwMedia))
    row(chatOptions, "ui/keepScreenOn", R.string.XgramKeepScreenOn, RowRef(R.id.btn_xgramKeepScreenOn), group = playback, kw = kw(R.string.XgramSearchKwPower))
    row(chatOptions, "ui/playerLyrics", R.string.XgramPlayerLyrics, RowRef(R.id.btn_xgramPlayerLyrics), group = R.string.XgramHeaderMusic, kw = kw(R.string.XgramSearchKwMedia))
    row(chatOptions, "ui/inAppBrowser", R.string.UseInAppBrowser, RowRef(R.id.btn_useInAppBrowser), group = links, kw = kw(R.string.XgramSearchKwBrowser),
      visible = { Config.IN_APP_BROWSER_AVAILABLE })
    row(chatOptions, "ui/musicLinks", R.string.XgramMusicLinks, RowRef(R.id.btn_xgramMusicLinks), group = links, kw = kw(R.string.XgramSearchKwMusicLinks))
    row(chatOptions, "ui/cleanLinks", R.string.XgramCleanLinks, RowRef(R.id.btn_xgramCleanLinks), group = links)
    row(chatOptions, "ui/fixLinkPreviews", R.string.XgramFixLinkPreviews, RowRef(R.id.btn_xgramFixLinkPreviews), group = links, kw = kw(R.string.XgramSearchKwEmbeds))
    row(chatOptions, "ui/textFinds", R.string.XgramFinds, RowRef(R.id.btn_xgramTextFinds), group = links, kw = kw(R.string.XgramSearchKwFinds))
    // Reduce motion and Use system fonts are on XGram's Appearance page: XGram's part of the index
    row(u, "ui/rtl", R.string.RtlLayout, RowRef(R.id.btn_switchRtl), kw = kw(R.string.XgramSearchKwRtl),
      visible = { Lang.rtl() || Lang.getLanguageDirection() != Lang.LANGUAGE_DIRECTION_LTR })
    row(chatOptions, "ui/explicitDice", R.string.UseExplicitDice, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_EXPLICIT_DICE), group = playback,
      visible = { Settings.instance().getNewSetting(Settings.SETTING_FLAG_EXPLICIT_DICE) })
    // Hide keyboard on chat scroll, Remember media grouping, Edit Markdown (Message box and sending), Swipe actions and
    // Separate photo and video tabs (Chats and messages) and Chat Previews (Chat list) are on XGram's pages: XGram's part
    // of the index
    row(data, "data/saveEdited", R.string.SaveOutgoingPhotos, RowRef(R.id.btn_saveToGallery), group = R.string.XgramAutoSave, kw = kw(R.string.XgramSearchKwGallery))
    row(chatOptions, "ui/instantView", R.string.AutoInstantView, RowRef(R.id.btn_instantViewMode), group = links, kw = kw(R.string.XgramSearchKwInstantView))
    row(chatOptions, "ui/wrapCode", R.string.WrapCodeBlocks, RowRef(R.id.btn_wrapCodeBlocks), group = playback,
      visible = { !Config.AUTOMATIC_CODE_WRAPPING })
    row(chatOptions, "ui/embeds", R.string.OpenEmbed, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_NO_EMBEDS), group = links,
      kw = kw(R.string.XgramSearchKwEmbeds))
    row(u, "ui/sizeUnit", R.string.SizeUnit, RowRef(R.id.btn_sizeUnit), kw = kw(R.string.XgramSearchKwSizeUnit))
    row(chatOptions, "ui/pictureText", R.string.XgramPictureText, RowRef(R.id.btn_xgramPictureText), group = if (com.fahadali.xgram.files.XgramPdf.isSupported()) R.string.XgramHeaderPicturesFiles else R.string.XgramHeaderPictures, kw = kw(R.string.XgramSearchKwPictureText))
    row(chatOptions, "ui/pdf", R.string.XgramPdf, RowRef(R.id.btn_xgramPdf), group = R.string.XgramHeaderPicturesFiles, kw = kw(R.string.XgramSearchKwMedia),
      visible = { com.fahadali.xgram.files.XgramPdf.isSupported() })
    row(voiceOptions, "ui/earpieceVoice", R.string.XgramEarpieceVoice, RowRef(R.id.btn_earpieceMode), group = playback, kw = kw(R.string.XgramSearchKwEarpiece, R.string.EarpieceMode))
    row(voiceOptions, "ui/earpieceVideo", R.string.XgramEarpieceVideo, RowRef(R.id.btn_earpieceModeVideo), group = playback, kw = kw(R.string.XgramSearchKwEarpiece, R.string.EarpieceMode))
    row(voiceOptions, "ui/skipSilence", R.string.XgramSkipSilence, RowRef(R.id.btn_xgramSkipSilence), group = playback, kw = kw(R.string.XgramSearchKwSkipSilence))
    row(voiceOptions, "ui/readAloud", R.string.XgramReadAloudSetting, RowRef(R.id.btn_xgramReadAloudSetting), group = playback, kw = kw(R.string.XgramSearchKwReadAloud))
    row(voiceOptions, "ui/voiceHq", R.string.XgramVoiceHq, RowRef(R.id.btn_xgramVoiceHq), group = R.string.XgramHeaderRecording, kw = kw(R.string.XgramSearchKwVoiceHq))
    row(voiceOptions, "ui/voiceNoiseFilter", R.string.XgramVoiceNoiseFilter, RowRef(R.id.btn_xgramVoiceNoiseFilter), group = R.string.XgramHeaderRecording, kw = kw(R.string.XgramSearchKwVoiceNoiseFilter))
    row(voiceOptions, "ui/rearRounds", R.string.UseRearRoundVideos, RowRef(R.id.btn_rearRounds), group = R.string.XgramHeaderRecording, kw = kw(R.string.XgramSearchKwCamera))
    row(voiceOptions, "ui/hqRounds", R.string.UseHqRoundVideos, RowRef(R.id.btn_hqRounds), group = R.string.XgramHeaderRecording, kw = kw(R.string.XgramSearchKwCamera),
      visible = { !Device.NEED_HQ_ROUND_VIDEOS && Config.ROUND_VIDEOS_RECORD_SUPPORTED })
    row(voiceOptions, "ui/roundWide", R.string.XgramRoundWide, RowRef(R.id.btn_xgramRoundWide), group = R.string.XgramHeaderRecording, kw = kw(R.string.XgramSearchKwCamera),
      visible = { com.fahadali.xgram.camera.XgramRoundWide.isSupported(org.thunderdog.challegram.tool.UI.getContext()) })
    row(chatOptions, "ui/cameraType", R.string.CameraType, RowRef(R.id.btn_cameraType), group = camera, kw = kw(R.string.XgramSearchKwCamera),
      visible = { Config.CUSTOM_CAMERA_AVAILABLE && Config.CAMERA_X_AVAILABLE })
    row(chatOptions, "ui/systemCamera", R.string.CameraUseSystem, RowRef(R.id.btn_cameraType), group = camera, kw = kw(R.string.XgramSearchKwCamera),
      visible = { Config.CUSTOM_CAMERA_AVAILABLE && !Config.CAMERA_X_AVAILABLE })
    row(chatOptions, "ui/cameraKeep", R.string.CameraKeepMedia, RowRef(R.id.btn_cameraSetting, longId = Settings.SETTING_FLAG_CAMERA_KEEP_DISCARDED_MEDIA),
      group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = { Config.CUSTOM_CAMERA_AVAILABLE })
    val cameraSettings: (SearchEnv) -> Boolean = { Config.CUSTOM_CAMERA_AVAILABLE && Settings.instance().cameraType != Settings.CAMERA_TYPE_SYSTEM }
    row(chatOptions, "ui/cameraGrid", R.string.CameraGrid, RowRef(R.id.btn_cameraSetting, longId = Settings.SETTING_FLAG_CAMERA_SHOW_GRID),
      group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraSettings)
    row(chatOptions, "ui/cameraVolume", R.string.CameraVolume, RowRef(R.id.btn_cameraVolume), group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraSettings)
    row(chatOptions, "ui/cameraRatio", R.string.CameraRatio, RowRef(R.id.btn_cameraRatio), group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraSettings)
    val cameraVideo: (SearchEnv) -> Boolean = { cameraSettings(it) && Settings.instance().cameraType == Settings.CAMERA_TYPE_X }
    row(chatOptions, "ui/cameraVideo4k", R.string.XgramCameraVideo4k, RowRef(R.id.btn_xgramCameraVideo4k), group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraVideo)
    row(chatOptions, "ui/cameraVideo60", R.string.XgramCameraVideo60, RowRef(R.id.btn_xgramCameraVideo60), group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraVideo)
    row(chatOptions, "ui/cameraFlip", R.string.CameraFlip, RowRef(R.id.btn_cameraSetting, longId = Settings.SETTING_FLAG_CAMERA_NO_FLIP),
      group = camera, kw = kw(R.string.XgramSearchKwCamera), visible = cameraSettings)
    row(u, "ui/builtinDecoding", R.string.ForceBuiltinDecoding, RowRef(R.id.btn_forceExoPlayerExtensions), group = R.string.Other, kw = kw(R.string.XgramSearchKwCodec))
    row(u, "ui/noHls", R.string.DisableHlsVideo, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_FORCE_DISABLE_HLS_VIDEO),
      group = R.string.Other, kw = kw(R.string.XgramSearchKwCodec), visible = { Config.HLS_VIDEO_ENABLED })
    row(u, "ui/compressAudio", R.string.CompressAudio, RowRef(R.id.btn_audioCompression), group = R.string.Other, kw = kw(R.string.XgramSearchKwMedia))
    row(u, "ui/settingsLayout", R.string.XgramSettingsClassic, RowRef(R.id.btn_xgramSettingsClassic))
  }

  private fun stickerRows() {
    val s = stickers
    // Quick Reaction is on XGram's Chats and messages page: XGram's part of the index
    row(s, "stickers/bigReactions", R.string.BigReactions, RowRef(R.id.btn_big_reactions), group = R.string.Reactions, kw = kw(R.string.XgramSearchKwReactions))
    row(s, "stickers/avatarsReactions", R.string.AvatarsInReactions, RowRef(R.id.btn_avatarsInReactions), group = R.string.Reactions, kw = kw(R.string.XgramSearchKwReactions))
    row(s, "stickers/emojiPacks", R.string.EmojiPacks, RowRef(R.id.btn_animatedEmojiSettings), R.drawable.baseline_emoticon_outline_24,
      group = R.string.EmojiHeader, kw = kw(R.string.XgramSearchKwEmoji))
    // The emoji set is on XGram's Appearance page only
    row(s, "stickers/suggestEmoji", R.string.SuggestAnimatedEmoji, RowRef(R.id.btn_emojiSuggestions), group = R.string.EmojiHeader, kw = kw(R.string.XgramSearchKwEmoji))
    row(s, "stickers/animatedEmoji", R.string.AnimatedEmoji, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_NO_ANIMATED_EMOJI),
      group = R.string.EmojiHeader, kw = kw(R.string.XgramSearchKwEmoji, R.string.XgramSearchKwPower))
    row(s, "stickers/bigEmoji", R.string.BigEmoji, RowRef(R.id.btn_useBigEmoji), group = R.string.EmojiHeader, kw = kw(R.string.XgramSearchKwEmoji))
    row(s, "stickers/emojiOrder", R.string.DynamicEmojiPackOrder, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_DYNAMIC_ORDER_EMOJI_PACKS),
      group = R.string.EmojiHeader, kw = kw(R.string.XgramSearchKwEmoji))
    row(s, "stickers/sets", R.string.StickerPacks, RowRef(R.id.btn_stickerSettings), R.drawable.deproko_baseline_insert_sticker_24,
      group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers))
    row(s, "stickers/myPacks", R.string.XgramStickerPacksMine, RowRef(R.id.btn_xgramMyStickerPacks), R.drawable.baseline_add_24,
      group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers, R.string.XgramSearchKwEmoji, R.string.XgramEmojiPackNew),
      open = push { XgramComposeController.create(it.context, it.tdlib, XgramPage.MY_STICKER_PACKS) }, soft = true) // the page itself, not the row that leads to it
    row(s, "stickers/suggest", R.string.SuggestStickers, RowRef(R.id.btn_stickerSuggestions), group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers))
    row(s, "stickers/loop", R.string.LoopAnimatedStickers, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_NO_ANIMATED_STICKERS_LOOP),
      group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers, R.string.XgramSearchKwPower))
    row(s, "stickers/order", R.string.DynamicStickerPackOrder, RowRef(R.id.btn_toggleNewSetting, longId = Settings.SETTING_FLAG_DYNAMIC_ORDER_STICKER_PACKS),
      group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers))
    row(s, "stickers/noPack", R.string.XgramStickerNoPack, RowRef(R.id.btn_xgramStickerNoPack), group = R.string.Stickers, kw = kw(R.string.XgramSearchKwStickers))
  }

  private fun languageRows() {
    entry(language, "language/translation", translation)
  }

  private fun folderRows() {
    val f = folders
    row(f, "folders/create", R.string.CreateNewFolder, RowRef(R.id.btn_createNewFolder), R.drawable.baseline_add_24, group = R.string.ChatFolders,
      kw = kw(R.string.XgramSearchKwNewFolder))
    // Folder tabs: XGram's folder settings live here with Telegram X's (they were on XGram's Chat list page)
    row(f, "folders/hideTabs", R.string.XgramHideFolders, RowRef(R.id.btn_xgramHideFolders), group = R.string.XgramTgxFolderTabs,
      kw = kw(R.string.XgramSearchKwFolders))
    row(f, "folders/appearance", R.string.ChatFoldersAppearance, RowRef(R.id.btn_chatFolderStyle), group = R.string.XgramTgxFolderTabs,
      kw = kw(R.string.XgramSearchKwFolderStyle))
    row(f, "folders/hideAllChats", R.string.XgramHideAllChats, RowRef(R.id.btn_xgramHideAllChats), group = R.string.XgramTgxFolderTabs,
      kw = kw(R.string.XgramSearchKwFolders))
    row(f, "folders/tabButtons", R.string.XgramTabButtons, RowRef(R.id.btn_xgramTabButtons), group = R.string.XgramTgxFolderTabs, kw = kw(R.string.XgramSearchKwTabButtons))
    row(f, "folders/tabsPlace", R.string.XgramTabsPlace, RowRef(R.id.btn_xgramTabsPlace), group = R.string.XgramTgxFolderTabs, kw = kw(R.string.XgramSearchKwTabsPlace))
    row(f, "folders/allChatsLabel", R.string.XgramAllChatsLabel, RowRef(R.id.btn_xgramAllChatsLabel), group = R.string.XgramTgxFolderTabs,
      kw = kw(R.string.XgramSearchKwFolders))
    row(f, "folders/archiveAsFolder", R.string.ArchiveAsFolder, RowRef(R.id.btn_archiveAsFolder), group = R.string.XgramTgxFolderTabs,
      kw = kw(R.string.XgramSearchKwArchive))
    // Behaviour
    row(f, "folders/startFolder", R.string.XgramStartFolder, RowRef(R.id.btn_xgramStartFolder), group = R.string.XgramHeaderFolderBehaviour,
      kw = kw(R.string.XgramSearchKwFolders))
    row(f, "folders/badge", R.string.BadgeCounter, RowRef(R.id.btn_appBadge), group = R.string.XgramHeaderFolderBehaviour, kw = kw(R.string.XgramSearchKwBadge))
    row(f, "folders/recommended", R.string.RecommendedFolders, RowRef(afterHeader = R.string.RecommendedFolders), kw = kw(R.string.XgramSearchKwFolders), soft = true)
  }

  private fun accountRows() {
    val l = logout
    row(l, "logout/addAccount", R.string.SignOutAltAddAccount, RowRef(R.id.btn_addAccount), R.drawable.baseline_person_add_24, kw = kw(R.string.XgramSearchKwAccounts))

    val g = appLogs
    row(g, "logs/share", R.string.XgramLogsShare, RowRef(R.id.btn_xgramLogsShare), R.drawable.baseline_share_24)
    row(g, "logs/detailed", R.string.XgramLogsDetailed, RowRef(R.id.btn_xgramLogsDetailed), R.drawable.baseline_bug_report_24)
    row(g, "logs/verbosity", R.string.DebugVerbosity, RowRef(R.id.btn_log_verbosity), group = R.string.AppLogs)
    row(g, "logs/tags", R.string.DebugLogTags, RowRef(R.id.btn_log_tags), group = R.string.AppLogs)
    row(g, "logs/files", R.string.DebugLogFiles, RowRef(R.id.btn_log_files), group = R.string.AppLogs)
    row(g, "logs/logcat", R.string.DebugLogcat, RowRef(R.id.btn_log_android), group = R.string.AppLogs)
    row(g, "logs/push", R.string.PushServices, null, R.drawable.baseline_sync_24, kw = kw(R.string.XgramSearchKwNotify, R.string.XgramSearchKwPush),
      open = push { TgxSearchOpen.pushServices(it.context, it.tdlib) })
    // XGram's tester check, then Telegram X's warning: the page opens by itself
    row(g, "logs/experimental", R.string.ExperimentalSettings, null, R.drawable.templarian_baseline_flask_24, kw = kw(R.string.XgramSearchKwDebug),
      visible = { Settings.instance().hasLogsEnabled() }, open = { ctx -> TgxSearchOpen.openTesterPage(ctx.from, false); Opened.Done })
    row(g, "logs/tdlib", R.string.TdlibLogs, null, R.drawable.baseline_build_24, kw = kw(R.string.XgramSearchKwDebug),
      visible = { Settings.instance().hasLogsEnabled() }, open = { ctx -> TgxSearchOpen.openTesterPage(ctx.from, true); Opened.Done })
  }

}
