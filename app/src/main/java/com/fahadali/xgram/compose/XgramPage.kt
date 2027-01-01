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
package com.fahadali.xgram.compose

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.fahadali.xgram.XgramSettingsController
import com.fahadali.xgram.compose.pages.ActivityPage
import com.fahadali.xgram.compose.pages.AppearancePage
import com.fahadali.xgram.compose.pages.BackupPage
import com.fahadali.xgram.compose.pages.ChatActionsPage
import com.fahadali.xgram.compose.pages.ChatListPage
import com.fahadali.xgram.compose.pages.FiltersPage
import com.fahadali.xgram.compose.pages.HiddenPeoplePage
import com.fahadali.xgram.compose.pages.HistoryPage
import com.fahadali.xgram.compose.pages.InputButtonsPage
import com.fahadali.xgram.compose.pages.LargeScreensPage
import com.fahadali.xgram.compose.pages.MainPage
import com.fahadali.xgram.compose.pages.MessageBoxPage
import com.fahadali.xgram.compose.pages.MessageMenuPage
import com.fahadali.xgram.compose.pages.MessagesPage
import com.fahadali.xgram.compose.pages.NavBarPage
import com.fahadali.xgram.compose.pages.PrivacyPage
import com.fahadali.xgram.compose.pages.SideMenuPage
import com.fahadali.xgram.compose.pages.TranslateTargetPage
import com.fahadali.xgram.compose.pages.TranslationPage
import com.fahadali.xgram.compose.pages.UniversalSearchPage
import com.fahadali.xgram.compose.pages.UpdatesPage
import com.fahadali.xgram.compose.pages.WhatsNewPage
import com.fahadali.xgram.compose.pages.WordFiltersPage
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.navigation.ViewController

/** XGram's Compose settings pages. Never renumber: add new pages at the end. */
enum class XgramPage {
  MAIN, APPEARANCE, CHAT_LIST, MESSAGES, TRANSLATION, SIDE_MENU, PRIVACY, FILTERS, HISTORY, NETWORK, UPDATES, BACKUP,
  MESSAGE_MENU, CHAT_ACTIONS, INPUT_BUTTONS, TRANSLATE_TARGET, WORD_FILTERS, HIDDEN_PEOPLE, WHATS_NEW,
  NAV_BAR, SEARCH, XDRIVE, HEADER_BUTTONS, ACTIVITY, LARGE_SCREENS, CHAT_MENU, STARS, PREMIUM, NAME_COLORS, QUICK_REPLIES, QUICK_REPLY, BUSINESS, BUSINESS_GREETING, BUSINESS_AWAY, BUSINESS_HOURS, BUSINESS_LOCATION, BUSINESS_INTRO, BUSINESS_LINKS, BUSINESS_BOT, VOICE_TO_TEXT, STORY_POST, MY_STICKER_PACKS, CHANNEL_REVENUE, FEED_INTERESTS, MESSAGE_BOX,
  SHARE_OPTIONS, XDRIVE_FOLDER, XDRIVE_ORGANIZE, XDRIVE_SETTINGS, CHECK_IN, KEYWORDS, LOCAL_TIME, XDRIVE_NOTE, QUICK_RESULTS,
  ROW_MENU, PROFILE_MENU, ATTACH_TABS, GUIDE, GUIDE_TOUR, GUIDE_ALL, TEXT_ICONS, MENUS_BARS, COLORS_NIGHT, SUPPORT, GESTURES, CHAT_MENUS, GROUPS_PROFILES, SPEECH_LANGUAGES, SELECTION_MENU, FAVORITE_CHATS, PDF, SAVED_CHATS, DOWNLOADS, QUIET_HOURS, INACTIVE_CHATS, MY_WORDS, CHAT_CALENDAR, FORWARD_DELETE, MOTION;

  companion object {
    /** The page of an XgramSettingsController.SECTION_* (PRIVACY is the Ghost mode page). */
    @JvmStatic
    fun fromSection(section: Int): XgramPage = when (section) {
      XgramSettingsController.SECTION_APPEARANCE -> APPEARANCE
      XgramSettingsController.SECTION_GHOST, XgramSettingsController.SECTION_PRIVACY -> PRIVACY
      XgramSettingsController.SECTION_HISTORY -> HISTORY
      XgramSettingsController.SECTION_MESSAGES -> MESSAGES
      XgramSettingsController.SECTION_BACKUP -> BACKUP
      XgramSettingsController.SECTION_UPDATES -> UPDATES
      XgramSettingsController.SECTION_CHAT_LIST -> CHAT_LIST
      XgramSettingsController.SECTION_TRANSLATION -> TRANSLATION
      XgramSettingsController.SECTION_FILTERS -> FILTERS
      XgramSettingsController.SECTION_ACTIVITY -> ACTIVITY
      XgramSettingsController.SECTION_LARGE_SCREENS -> LARGE_SCREENS
      XgramSettingsController.SECTION_MESSAGE_BOX -> MESSAGE_BOX
      XgramSettingsController.SECTION_VOICE_TO_TEXT -> VOICE_TO_TEXT
      XgramSettingsController.SECTION_XDRIVE -> XDRIVE_SETTINGS
      XgramSettingsController.SECTION_CHECK_IN -> CHECK_IN
      XgramSettingsController.SECTION_KEYWORDS -> KEYWORDS
      XgramSettingsController.SECTION_QUIET -> QUIET_HOURS
      XgramSettingsController.SECTION_TEXT_ICONS -> TEXT_ICONS
      XgramSettingsController.SECTION_MENUS_BARS -> MENUS_BARS
      XgramSettingsController.SECTION_MOTION -> MOTION
      XgramSettingsController.SECTION_FORWARD_DELETE -> FORWARD_DELETE
      XgramSettingsController.SECTION_COLORS_NIGHT -> COLORS_NIGHT
      XgramSettingsController.SECTION_GESTURES -> GESTURES
      XgramSettingsController.SECTION_CHAT_MENUS -> CHAT_MENUS
      XgramSettingsController.SECTION_GROUPS_PROFILES -> GROUPS_PROFILES
      else -> MAIN
    }
  }
}

/** Shows a page. Each page lives in its own file in compose/pages and takes no parameters. */
@Composable
internal fun XgramPageContent(page: XgramPage) {
  when (page) {
    XgramPage.MAIN -> MainPage()
    XgramPage.APPEARANCE -> AppearancePage()
    XgramPage.CHAT_LIST -> ChatListPage()
    XgramPage.MESSAGES -> MessagesPage()
    XgramPage.TRANSLATION -> TranslationPage()
    XgramPage.SIDE_MENU -> SideMenuPage()
    XgramPage.PRIVACY -> PrivacyPage()
    XgramPage.FILTERS -> FiltersPage()
    XgramPage.HISTORY -> HistoryPage()
    // Retired: its rows are on Data and storage (Download boost, Prefer IPv6) and Proxy (Turn proxy off); nothing opens it
    XgramPage.NETWORK -> Unit
    XgramPage.UPDATES -> UpdatesPage()
    XgramPage.BACKUP -> BackupPage()
    XgramPage.MESSAGE_MENU -> MessageMenuPage()
    XgramPage.CHAT_ACTIONS -> ChatActionsPage()
    XgramPage.INPUT_BUTTONS -> InputButtonsPage()
    XgramPage.TRANSLATE_TARGET -> TranslateTargetPage()
    XgramPage.WORD_FILTERS -> WordFiltersPage()
    XgramPage.HIDDEN_PEOPLE -> HiddenPeoplePage()
    XgramPage.WHATS_NEW -> WhatsNewPage()
    XgramPage.NAV_BAR -> NavBarPage()
    XgramPage.SEARCH -> UniversalSearchPage()
    XgramPage.XDRIVE -> com.fahadali.xgram.compose.pages.XDrivePage()
    XgramPage.HEADER_BUTTONS -> com.fahadali.xgram.compose.pages.HeaderButtonsPage()
    XgramPage.ACTIVITY -> ActivityPage()
    XgramPage.LARGE_SCREENS -> LargeScreensPage()
    XgramPage.CHAT_MENU -> com.fahadali.xgram.compose.pages.ChatMenuPage()
    XgramPage.STARS -> com.fahadali.xgram.compose.pages.StarsPage()
    XgramPage.PREMIUM -> com.fahadali.xgram.compose.pages.PremiumPage()
    XgramPage.NAME_COLORS -> com.fahadali.xgram.compose.pages.NameColorsPage()
    XgramPage.QUICK_REPLIES -> com.fahadali.xgram.compose.pages.QuickRepliesPage()
    XgramPage.QUICK_REPLY -> com.fahadali.xgram.compose.pages.QuickReplyPage()
    XgramPage.BUSINESS -> com.fahadali.xgram.compose.pages.BusinessPage()
    XgramPage.BUSINESS_GREETING -> com.fahadali.xgram.compose.pages.BusinessGreetingPage()
    XgramPage.BUSINESS_AWAY -> com.fahadali.xgram.compose.pages.BusinessAwayPage()
    XgramPage.BUSINESS_HOURS -> com.fahadali.xgram.compose.pages.BusinessHoursPage()
    XgramPage.BUSINESS_LOCATION -> com.fahadali.xgram.compose.pages.BusinessLocationPage()
    XgramPage.BUSINESS_INTRO -> com.fahadali.xgram.compose.pages.BusinessIntroPage()
    XgramPage.BUSINESS_LINKS -> com.fahadali.xgram.compose.pages.BusinessLinksPage()
    XgramPage.BUSINESS_BOT -> com.fahadali.xgram.compose.pages.BusinessBotPage()
    XgramPage.VOICE_TO_TEXT -> com.fahadali.xgram.compose.pages.VoiceToTextPage()
    XgramPage.STORY_POST -> com.fahadali.xgram.compose.pages.StoryPostPage()
    XgramPage.MY_STICKER_PACKS -> com.fahadali.xgram.compose.pages.MyStickerPacksPage()
    XgramPage.CHANNEL_REVENUE -> com.fahadali.xgram.compose.pages.ChannelRevenuePage()
    XgramPage.FEED_INTERESTS -> com.fahadali.xgram.compose.pages.FeedInterestsPage()
    XgramPage.MESSAGE_BOX -> MessageBoxPage()
    XgramPage.SHARE_OPTIONS -> com.fahadali.xgram.compose.pages.ShareOptionsPage()
    XgramPage.FAVORITE_CHATS -> com.fahadali.xgram.compose.pages.FavoriteChatsPage()
    XgramPage.XDRIVE_FOLDER -> com.fahadali.xgram.compose.pages.XDriveFolderPage()
    XgramPage.XDRIVE_ORGANIZE -> com.fahadali.xgram.compose.pages.XDriveOrganizePage()
    XgramPage.XDRIVE_SETTINGS -> com.fahadali.xgram.compose.pages.XDriveSettingsPage()
    XgramPage.CHECK_IN -> com.fahadali.xgram.compose.pages.CheckInPage()
    XgramPage.KEYWORDS -> com.fahadali.xgram.compose.pages.KeywordAlertsPage()
    XgramPage.LOCAL_TIME -> com.fahadali.xgram.compose.pages.LocalTimePage()
    XgramPage.XDRIVE_NOTE -> com.fahadali.xgram.compose.pages.XDriveNotePage()
    XgramPage.QUICK_RESULTS -> com.fahadali.xgram.compose.pages.QuickResultsPage()
    XgramPage.ROW_MENU -> com.fahadali.xgram.compose.pages.ListMenuPage(com.fahadali.xgram.chats.XgramListMenu.ROW)
    XgramPage.PROFILE_MENU -> com.fahadali.xgram.compose.pages.ListMenuPage(com.fahadali.xgram.chats.XgramListMenu.PROFILE)
    XgramPage.SELECTION_MENU -> com.fahadali.xgram.compose.pages.ListMenuPage(com.fahadali.xgram.chats.XgramListMenu.SELECTION)
    XgramPage.ATTACH_TABS -> com.fahadali.xgram.compose.pages.ListMenuPage(com.fahadali.xgram.chats.XgramListMenu.ATTACH)
    XgramPage.GUIDE -> com.fahadali.xgram.compose.pages.GuidePage()
    XgramPage.GUIDE_TOUR -> com.fahadali.xgram.compose.pages.GuideTourPage()
    XgramPage.GUIDE_ALL -> com.fahadali.xgram.compose.pages.GuideAllPage()
    XgramPage.TEXT_ICONS -> com.fahadali.xgram.compose.pages.TextIconsPage()
    XgramPage.MENUS_BARS -> com.fahadali.xgram.compose.pages.MenusBarsPage()
    XgramPage.MOTION -> com.fahadali.xgram.compose.pages.MotionPage()
    XgramPage.FORWARD_DELETE -> com.fahadali.xgram.compose.pages.ForwardDeletePage()
    XgramPage.COLORS_NIGHT -> com.fahadali.xgram.compose.pages.ColorsNightPage()
    XgramPage.SUPPORT -> com.fahadali.xgram.compose.pages.SupportPage()
    XgramPage.GESTURES -> com.fahadali.xgram.compose.pages.GesturesPage()
    XgramPage.CHAT_MENUS -> com.fahadali.xgram.compose.pages.ChatMenusPage()
    XgramPage.GROUPS_PROFILES -> com.fahadali.xgram.compose.pages.GroupsProfilesPage()
    XgramPage.SPEECH_LANGUAGES -> com.fahadali.xgram.compose.pages.SpeechLanguagesPage()
    XgramPage.PDF -> com.fahadali.xgram.compose.pages.PdfPage()
    XgramPage.SAVED_CHATS -> com.fahadali.xgram.compose.pages.SavedChatsPage()
    XgramPage.DOWNLOADS -> com.fahadali.xgram.compose.pages.DownloadsPage()
    XgramPage.QUIET_HOURS -> com.fahadali.xgram.compose.pages.QuietHoursPage()
    XgramPage.INACTIVE_CHATS -> com.fahadali.xgram.compose.pages.InactiveChatsPage()
    XgramPage.MY_WORDS -> com.fahadali.xgram.compose.pages.MyWordsPage()
    XgramPage.CHAT_CALENDAR -> com.fahadali.xgram.compose.pages.ChatCalendarPage()
  }
}

/**
 * A page that is not rebuilt in Compose yet: a note and a row that opens the classic page ([open] gets the row to
 * point at, from search or a shortcut). Replaced by the page's own content.
 */
@Composable
fun ClassicStubPage(@StringRes title: Int, open: (highlightId: Int) -> ViewController<*>) {
  val host = LocalXgramHost.current
  val highlightId = remember { host.highlightId }
  SettingsPage(title = str(title)) {
    description(s(R.string.XgramComposeStubInfo), "stub")
    group {
      link(id = 0, title = s(R.string.XgramComposeOpenClassic)) {
        host.open(open(highlightId))
      }
    }
  }
}
