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

import com.fahadali.xgram.XgramSearchHit
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramSettingsController
import com.fahadali.xgram.appearance.XgramColorSource
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.compose.XgramComposeController
import com.fahadali.xgram.compose.chatStyle
import com.fahadali.xgram.compose.XgramChatStylePanel
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.layout.XgramNavToolbar
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.navigation.ViewController

/**
 * The XGram part of the settings search. Its rows are read from XGram's own page lists when the index is built
 * (XgramComposeBridge.searchIndex, every row a page shows); this adds the words they are also found by, and the rows
 * only Compose draws: the Navigation bar page and Appearance's custom colors (Expressive design), and Message style's
 * own rows (both looks: Telegram X's preview page with XGram's rows, XgramChatLook).
 */
internal object XgramSearchIndex {
  val NONE = IntArray(0)

  /** Extra words of an XGram row, by its id. */
  fun keywords(id: Int): IntArray = when (id) {
    R.id.btn_xgramMaterialYou -> intArrayOf(R.string.XgramSearchKwDark, R.string.XgramSearchKwMaterialYou)
    // Night mode opens Telegram X's Themes page (Themes and Chats before): the color theme and Auto night mode
    R.id.btn_xgramAutoNightMode -> intArrayOf(R.string.XgramSearchKwDark, R.string.XgramSearchKwAutoNight, R.string.ColorTheme)
    R.id.btn_xgramNightLook -> intArrayOf(R.string.XgramSearchKwDark, R.string.XgramPureBlack, R.string.XgramNightBlue, R.string.XgramSearchKwPower)
    R.id.btn_xgramThemes -> intArrayOf(R.string.XgramSearchKwDark)
    R.id.btn_xgramGhostMode, R.id.btn_xgramGhostOffline, R.id.btn_xgramGhostDontRead, R.id.btn_xgramGhostReadOnSend,
    R.id.btn_xgramSaveLastSeen -> intArrayOf(R.string.XgramSearchKwLastSeen)
    R.id.btn_xgramSectionPrivacy -> intArrayOf(R.string.XgramSearchKwLastSeen) // the Ghost mode page
    R.id.btn_xgramIconPack -> intArrayOf(R.string.XgramSearchKwIcons)
    R.id.btn_xgramMatchIconPack -> intArrayOf(R.string.XgramSearchKwIcons, R.string.XgramSearchKwAvatarShape, R.string.XgramSearchKwLoadingShapes)
    R.id.btn_xgramFontAdd -> intArrayOf(R.string.XgramSearchKwOwnFont)
    R.id.btn_xgramBubblesChats, R.id.btn_xgramBubblesChannels -> intArrayOf(R.string.XgramSearchKwBubbles)
    R.id.btn_xgramAppIcon -> intArrayOf(R.string.XgramSearchKwAppIcon, R.string.XgramSearchKwIcons)
    R.id.btn_xgramNotificationIcon -> intArrayOf(R.string.XgramSearchKwNotify, R.string.XgramSearchKwIcons)
    R.id.btn_xgramTwoPane, R.id.btn_xgramNavRail, R.id.btn_xgramNavRailNames, R.id.btn_xgramLargeScreens, R.id.btn_xgramPaneSplitEvenly, R.id.btn_xgramPaneResizable,
    R.id.btn_xgramFoldHingeSplit, R.id.btn_xgramFoldTabletop -> intArrayOf(R.string.XgramSearchKwTwoPane)
    R.id.btn_xgramBottomNav -> intArrayOf(R.string.XgramSearchKwNavBar)
    R.id.btn_xgramHistorySaveDeleted, R.id.btn_xgramHistorySaveEdits -> intArrayOf(R.string.XgramSearchKwDeleted)
    R.id.btn_xgramTrProvider -> intArrayOf(R.string.XgramSearchKwTranslate, R.string.XgramSearchKwTranslateProvider)
    R.id.btn_xgramSpeechEngine, R.id.btn_xgramSpeechLanguages -> intArrayOf(R.string.XgramSearchKwSpeechTiny)
    R.id.btn_xgramTidySpeech, R.id.btn_xgramTidyEngine, R.id.btn_xgramTidyPhoneFirst -> intArrayOf(R.string.XgramSearchKwTidy)
    R.id.btn_xgramSpeechOwn -> intArrayOf(R.string.XgramSearchKwSpeechTiny, R.string.XgramSearchKwTidy)
    R.id.btn_xgramTidyLatin -> intArrayOf(R.string.XgramSearchKwLatin, R.string.XgramSearchKwTidy)
    R.id.btn_xgramMyWords -> intArrayOf(R.string.XgramSearchKwMyWords, R.string.XgramSearchKwTidy)
    R.id.btn_xgramWidgets -> intArrayOf(R.string.XgramSearchKwWidgets)
    R.id.btn_xgramInactive -> intArrayOf(R.string.XgramSearchKwInactive)
    R.id.btn_xgramListTitle -> intArrayOf(R.string.XgramSearchKwListTitle)
    R.id.btn_xgramHoldVideoSpeed -> intArrayOf(R.string.XgramSearchKwVideoSpeed)
    R.id.btn_xgramUndoDelete -> intArrayOf(R.string.XgramUndoDeleteWords)
    R.id.btn_xgramCalmOnSaver -> intArrayOf(R.string.XgramSearchKwCalmOnSaver)
    R.id.btn_xgramSmallMute -> intArrayOf(R.string.XgramSearchKwSmallMute)
    R.id.btn_xgramListLines -> intArrayOf(R.string.XgramSearchKwListLines)
    R.id.btn_xgramHideProxyChannel -> intArrayOf(R.string.XgramSearchKwProxyChannel)
    R.id.btn_xgramDrawerBelowStatus -> intArrayOf(R.string.XgramSearchKwDrawerBelow)
    R.id.btn_xgramReaders -> intArrayOf(R.string.XgramSearchKwReaders)
    R.id.btn_xgramTrList -> intArrayOf(R.string.XgramSearchKwTranslate, R.string.XgramChatList)
    R.id.btn_xgramTrTarget -> intArrayOf(R.string.XgramSearchKwTranslate, R.string.XgramSearchKwLanguage)
    R.id.btn_xgramTrStyle -> intArrayOf(R.string.XgramSearchKwTranslate, R.string.XgramSearchKwTranslateStyle)
    // Telegram X's Quick translate and Do not translate, on the one Translation page now
    R.id.btn_xgramTrQuick, R.id.btn_xgramTrDoNotTranslate -> intArrayOf(R.string.XgramSearchKwTranslate)
    R.id.btn_xgramHideSponsored -> intArrayOf(R.string.XgramSearchKwAds)
    R.id.btn_xgramExportSettings, R.id.btn_xgramImportSettings -> intArrayOf(R.string.XgramSearchKwBackup)
    R.id.btn_xgramUpdateChannel, R.id.btn_xgramUpdateCheck, R.id.btn_xgramAboutVersion -> intArrayOf(R.string.XgramSearchKwVersion, R.string.XgramSearchKwUpdateChannel)
    R.id.btn_xgramExpressive -> intArrayOf(R.string.XgramSearchKwExpressive)
    // Telegram X's Custom Vibrations row is gone (it did nothing on Android 13+): "vibration" finds this one
    R.id.btn_reduceMotion -> intArrayOf(R.string.XgramSearchKwPower, R.string.XgramSearchKwAccessibility)
    R.id.btn_xgramHaptics -> intArrayOf(R.string.XgramSearchKwHaptic, R.string.CustomVibrations)
    R.id.btn_xgramHoliday, R.id.btn_xgramSnow, R.id.btn_xgramSantaHat, R.id.btn_xgramChristmasColors, R.id.btn_xgramChristmasThemes -> intArrayOf(R.string.XgramSearchKwSnow)
    R.id.btn_xgramMenuStyle -> intArrayOf(R.string.XgramSearchKwMenuStyle)
    R.id.btn_xgramSettingsHome -> intArrayOf(R.string.XgramSearchKwSettingsHome)
    R.id.btn_xgramSettingsPhoto -> intArrayOf(R.string.XgramSearchKwSettingsPhoto)
    R.id.btn_xgramLoadingShapes -> intArrayOf(R.string.XgramSearchKwLoadingShapes)
    R.id.btn_xgramAvatarCorners -> intArrayOf(R.string.XgramSearchKwAvatarShape)
    R.id.btn_xgramAvatarTint -> intArrayOf(R.string.XgramSearchKwColors, R.string.XgramSearchKwProfile)
    R.id.btn_xgramShortMenus, R.id.btn_xgramMessageMenuIcons, R.id.btn_xgramChatMenuIcons -> intArrayOf(R.string.XgramSearchKwShortMenus)
    R.id.btn_xgramColorsNight -> intArrayOf(R.string.XgramSearchKwColors, R.string.XgramSearchKwDark, R.string.XgramSearchKwMaterialYou)
    R.id.btn_xgramColorSource -> intArrayOf(R.string.XgramSearchKwColors, R.string.XgramSearchKwMaterialYou, R.string.XgramSearchKwExpressive)
    R.id.btn_xgramChatListView -> intArrayOf(R.string.XgramSearchKwChatListView)
    R.id.btn_xgramChatListBigText -> intArrayOf(R.string.XgramSearchKwChatListView, R.string.XgramSearchKwFont)
    R.id.btn_xgramChatLook -> intArrayOf(R.string.XgramSearchKwWallpaper, R.string.XgramSearchKwFont, R.string.XgramSearchKwBubbles, R.string.XgramSearchKwStickers)
    R.id.btn_useHoldToPreview, R.id.btn_xgramChatLongPress -> intArrayOf(R.string.XgramSearchKwPeek)
    R.id.btn_xgramChatSwipe -> intArrayOf(R.string.XgramSearchKwChatSwipe)
    R.id.btn_xgramGuide -> intArrayOf(R.string.XgramSearchKwGuide)
    // Telegram X's Swipe actions and Quick Reaction, on XGram's page next to the two swipes
    R.id.btn_xgramSwipeLeft, R.id.btn_xgramSwipeRight -> intArrayOf(R.string.XgramSearchKwSwipes)
    R.id.btn_chatSwipes -> intArrayOf(R.string.XgramSearchKwSwipes, R.string.ChatQuickActions)
    R.id.btn_quick_reaction -> intArrayOf(R.string.XgramSearchKwReactions, R.string.QuickReaction, R.string.XgramSearchKwSwipes)
    // Telegram X's Send with Enter: its row is XGram's now
    R.id.btn_xgramEnterToSend -> intArrayOf(R.string.XgramSearchKwKeyboard, R.string.SendByEnter)
    R.id.btn_xgramEmojiSet -> intArrayOf(R.string.XgramSearchKwEmoji, R.string.XgramSearchKwEmojiSet)
    R.id.btn_xgramFont -> intArrayOf(R.string.XgramSearchKwFont, R.string.XgramSearchKwAppFont, R.string.XgramSearchKwOwnFont, R.string.UseSystemFonts) // with Expressive design, Add a font is in its row
    R.id.btn_xgramAppSize -> intArrayOf(R.string.XgramSearchKwFont)
    R.id.btn_xgramArchiveMode -> intArrayOf(R.string.XgramSearchKwArchive, R.string.XgramSearchKwArchivePull)
    // Telegram X's Archive settings, a row of Chat list › Archive now (its own rows: TgxSearchIndex)
    R.id.btn_archiveSettings -> intArrayOf(R.string.XgramSearchKwArchive)
    R.id.btn_xgramShowPeerIds, R.id.btn_xgramProfileTab -> intArrayOf(R.string.XgramSearchKwProfile)
    R.id.btn_xgramProfileLocalTime -> intArrayOf(R.string.XgramSearchKwLocalTime)
    R.id.btn_xgramUndoSend, R.id.btn_xgramUndoSendVoice, R.id.btn_xgramUndoSendBubbles, R.id.btn_xgramUndoSendNewest -> intArrayOf(R.string.XgramSearchKwUnsend, R.string.XgramSearchKwDelaySend)
    R.id.btn_xgramAskSendStickers, R.id.btn_xgramAskSendGifs, R.id.btn_xgramAskSendVoice -> intArrayOf(R.string.XgramSearchKwAskSend)
    R.id.btn_xgramForwardSender -> intArrayOf(R.string.XgramSearchKwForward)
    R.id.btn_xgramUrduToUrdu, R.id.btn_xgramUrduToRoman -> intArrayOf(R.string.XgramSearchKwUrdu)
    R.id.btn_xgramQuickResults, R.id.btn_xgramQuickResultsHelp -> intArrayOf(R.string.XgramSearchKwQuickResults)
    R.id.btn_xgramShareOptions -> intArrayOf(R.string.XgramSearchKwShareOptions)
    R.id.btn_xgramFavoriteChats, R.id.btn_xgramFavoriteChatAdd -> intArrayOf(R.string.XgramSearchKwFavoriteChats)
    R.id.btn_xgramMessageMenu, R.id.btn_xgramChatMenu, R.id.btn_xgramSideMenu, R.id.btn_xgramRowMenu, R.id.btn_xgramProfileMenu, R.id.btn_xgramSelectionMenu,
    R.id.btn_xgramAttachTabs -> intArrayOf(R.string.XgramSearchKwArrangeMenu)
    R.id.btn_xgramTextSelectDrag -> intArrayOf(R.string.XgramSearchKwSelectText)
    R.id.btn_xgramDoubleTapReact -> intArrayOf(R.string.XgramSearchKwDoubleTap)
    R.id.btn_xgramDoubleTapReaction -> intArrayOf(R.string.XgramSearchKwDoubleTap, R.string.XgramSearchKwDefaultReaction)
    R.id.btn_xgramEmojiCategorySwipe -> intArrayOf(R.string.XgramSearchKwEmojiSwipe, R.string.XgramSearchKwEmoji)
    // Telegram X's rows on Message box and sending and under Profiles
    R.id.btn_hideChatKeyboard -> intArrayOf(R.string.XgramSearchKwKeyboard)
    R.id.btn_markdown -> intArrayOf(R.string.XgramSearchKwMarkdown)
    R.id.btn_mosaic -> intArrayOf(R.string.XgramSearchKwAlbum)
    R.id.btn_separateMedia -> intArrayOf(R.string.XgramSearchKwSharedMedia, R.string.XgramSearchKwProfile)
    R.id.btn_xgramMessageBox -> intArrayOf(R.string.XgramSearchKwKeyboard)
    R.id.btn_xgramGestures -> intArrayOf(R.string.XgramSearchKwSwipes, R.string.XgramSearchKwDoubleTap)
    // Found by Telegram's name for it too
    R.id.btn_xgramXDrivePage, R.id.btn_xgramXDrive, R.id.btn_xgramXDriveOpensChat, R.id.btn_xgramXDriveAutoSort,
    R.id.btn_xgramXDriveHideSecrets -> intArrayOf(R.string.XgramSearchKwXDrive)
    R.id.btn_xgramChatCallButtons -> intArrayOf(R.string.XgramSearchKwCalls)
    R.id.btn_xgramBotButtonIcons -> intArrayOf(R.string.XgramSearchKwBotButtons, R.string.XgramSearchKwIcons)
    R.id.btn_xgramActivityShow, R.id.btn_xgramActivityReactions, R.id.btn_xgramActivityMuted, R.id.btn_xgramActivityDiscussion,
    R.id.btn_xgramActivityLookBack, R.id.btn_xgramActivityBadge,
    R.id.btn_xgramActivityHidden, R.id.btn_xgramActivityClearAll -> intArrayOf(R.string.XgramSearchKwActivity)
    R.id.btn_xgramSectionActivity -> intArrayOf(R.string.XgramSearchKwActivity, R.string.XgramSearchKwLater)
    R.id.btn_xgramSectionCheckIn -> intArrayOf(R.string.XgramSearchKwCheckIn)
    R.id.btn_xgramSectionQuiet, R.id.btn_xgramQuiet, R.id.btn_xgramQuietTime, R.id.btn_xgramQuietDays, R.id.btn_xgramQuietAdd,
    R.id.btn_xgramQuietCalls -> intArrayOf(R.string.XgramSearchKwQuiet)
    R.id.btn_xgramSectionKeywords, R.id.btn_xgramKeywordAlerts, R.id.btn_xgramKeywordAdd, R.id.btn_xgramKeywordChannels -> intArrayOf(R.string.XgramSearchKwKeywords)
    R.id.btn_xgramActivityNavBar -> intArrayOf(R.string.XgramSearchKwActivity, R.string.XgramSearchKwNavBar)
    R.id.btn_xgramLaterRow, R.id.btn_xgramLaterRaise, R.id.btn_xgramLaterWakeEarly, R.id.btn_xgramLaterExact,
    R.id.btn_xgramLaterChannel -> intArrayOf(R.string.XgramSearchKwLater)
    R.id.btn_xgramCheckInTimer, R.id.btn_xgramCheckInGrace, R.id.btn_xgramCheckInRadius, R.id.btn_xgramCheckInLocation,
    R.id.btn_xgramCheckInBattery, R.id.btn_xgramCheckInFollowUp -> intArrayOf(R.string.XgramSearchKwCheckIn)
    else -> NONE
  }

  /** A row of a Compose-only XGram page: its key in the recent searches, the result, its words. */
  class Item(val key: String, val hit: XgramSearchHit, val kw: IntArray)

  /**
   * The Navigation bar page (Chat list > Navigation bar), titles in the app language. Compose in both looks, so a result
   * opens it itself; the classic look's bar has only its tabs there (the switch is the Chat list row's).
   */
  fun navBar(expressive: Boolean): List<Item> {
    val section = XgramSettingsController.SECTION_CHAT_LIST
    val pathParts = listOf(Lang.getString(R.string.XgramChatList), Lang.getString(R.string.XgramBottomNavOption))
    val path = Lang.getString(R.string.XgramSettingsSearchPath, pathParts[0], pathParts[1])
    val kw = intArrayOf(R.string.XgramSearchKwNavBar)
    val icon = R.drawable.baseline_forum_24
    val firstTab = try {
      XgramNavToolbar.orderedKeys().firstOrNull()
    } catch (t: Throwable) {
      null
    }
    fun item(name: String, id: Int, title: Int, key: String?, words: IntArray = kw): Item {
      val text = Lang.getString(title)
      val open: (ViewController<*>) -> ViewController<*> = { from ->
        XgramComposeController.create(from.context(), from.tdlib(), XgramPage.NAV_BAR, id, key)
      }
      return Item("x:navbar/$name", XgramSearchHit(XgramPage.NAV_BAR, section, 0, id, key, false, icon, text, text.lowercase(), path, pathParts = pathParts, open = open), words)
    }
    // Activity's tab row, while it is on (the page shows it only then)
    val activity = if (com.fahadali.xgram.activity.XgramActivity.isOn()) {
      listOf(item("activity", R.id.btn_xgramNavBarTab, R.string.XgramActivity, "activity", intArrayOf(R.string.XgramSearchKwNavBar, R.string.XgramSearchKwActivity)))
    } else {
      emptyList()
    }
    if (!expressive) {
      return listOf(
        item("tabs", R.id.btn_xgramNavBarTab, R.string.XgramNavBarTabs, firstTab),
        item("search", R.id.btn_xgramNavSearch, R.string.XgramNavSearch, null),
        item("hideDrawer", R.id.btn_xgramNavBarHideDrawer, R.string.XgramNavBarHideDrawer, null),
        item("reset", R.id.btn_xgramNavBarReset, R.string.XgramNavBarReset, null)
      ) + activity
    }
    return listOf(
      item("switch", R.id.btn_xgramBottomNav, R.string.XgramBottomNavOption, null),
      item("style", R.id.btn_xgramNavBarStyle, R.string.XgramNavBarStyle, null),
      item("glide", R.id.btn_xgramNavGlide, R.string.XgramNavGlide, null),
      item("scroll", R.id.btn_xgramNavBarScroll, R.string.XgramNavBarScroll, null, intArrayOf(R.string.XgramSearchKwNavBar, R.string.XgramSearchKwNavScroll)),
      item("tabs", R.id.btn_xgramNavBarTab, R.string.XgramNavBarTabs, firstTab),
      item("search", R.id.btn_xgramNavSearch, R.string.XgramNavSearch, null),
      item("profile", R.id.btn_xgramNavBarProfile, R.string.XgramNavBarProfile, null),
      item("accountSwipe", R.id.btn_xgramNavAccountSwipe, R.string.XgramAccountSwipe, null, intArrayOf(R.string.XgramSearchKwNavBar, R.string.XgramSearchKwAccounts)),
      item("hideDrawer", R.id.btn_xgramNavBarHideDrawer, R.string.XgramNavBarHideDrawer, null),
      item("reset", R.id.btn_xgramNavBarReset, R.string.XgramNavBarReset, null)
    ) + activity
  }

  /**
   * Colors and night mode's custom rows (the swatches, the style, More colors), drawn only by the Compose page and only
   * while Custom is picked.
   */
  fun customColors(): List<Item> {
    if (!XgramColorSource.isAvailable()) {
      return emptyList()
    }
    val section = XgramSettingsController.SECTION_COLORS_NIGHT
    val pathParts = listOf(Lang.getString(R.string.XgramAppearance), Lang.getString(R.string.XgramColorsNight))
    val path = Lang.getString(R.string.XgramSettingsSearchPath, pathParts[0], pathParts[1])
    val kw = intArrayOf(R.string.XgramSearchKwColors, R.string.XgramSearchKwMaterialYou)
    // [key]: the custom row's key on the page (AppearanceColors.colorSource), so the result points at it
    fun item(name: String, id: Int, title: Int, key: String?, kw: IntArray): Item {
      val text = Lang.getString(title)
      return Item("x:colors/$name", XgramSearchHit(XgramPage.COLORS_NIGHT, section, 0, id, key, false, R.drawable.baseline_palette_24, text, text.lowercase(), path, pathParts = pathParts), kw)
    }
    val contrast = item("contrast", R.id.btn_xgramContrast, R.string.XgramContrast, null, intArrayOf(R.string.XgramContrastWords))
    if (XgramSettings.instance().colorSource() != XgramSettings.COLOR_SOURCE_CUSTOM) {
      return listOf(contrast)
    }
    val hasHue = !XgramColorSource.isMonochrome() // Monochrome hides the colors (AppearanceColors.kt)
    return listOfNotNull(
      contrast,
      if (hasHue) item("seed", R.id.btn_xgramColorSeed, R.string.XgramColorsSeed, "colors_seed", kw) else null,
      // Christmas colors have no styles (AppearanceColors.kt)
      if (XgramSettings.instance().colorSeed() != XgramColorSource.CHRISTMAS) item("style", R.id.btn_xgramColorStyle, R.string.XgramColorsStyle, "colors_style", kw) else null,
      if (hasHue) item("more", R.id.btn_xgramColorMore, R.string.XgramColorsMore, null, kw) else null
    )
  }

  /**
   * Chat style's own controls (Appearance > Chat style: XgramChatStylePanel, or XgramChatLook's rows in the classic look),
   * in both looks. Not an XGram settings page: a result opens it itself ([XgramSearchHit.open]).
   */
  fun messageStyle(): List<Item> {
    val section = XgramSettingsController.SECTION_APPEARANCE
    val pathParts = listOf(Lang.getString(R.string.XgramAppearance), Lang.getString(R.string.XgramChatStyle))
    val path = Lang.getString(R.string.XgramSettingsSearchPath, pathParts[0], pathParts[1])
    fun item(name: String, title: Int, words: IntArray, tool: Int): Item {
      val open: (ViewController<*>) -> ViewController<*> = { from -> chatStyle(from.context(), from.tdlib(), tool) }
      val text = Lang.getString(title)
      // The page's row on Appearance stands for them: without a page to open, a result points at it
      return Item(
        "x:look/$name",
        XgramSearchHit(XgramPage.APPEARANCE, section, 0, R.id.btn_xgramChatLook, null, false, R.drawable.baseline_palette_24, text, text.lowercase(), path, pathParts = pathParts, open = open),
        words
      )
    }
    val bubbles = intArrayOf(R.string.XgramSearchKwBubbles)
    return listOf(
      item("wallpaper", R.string.XgramWallpaper, intArrayOf(R.string.XgramSearchKwWallpaper), XgramChatStylePanel.WALLPAPER),
      item("wallpaperColors", R.string.XgramWallpaperColorsLong, intArrayOf(R.string.XgramWallpaperColorsWords), XgramChatStylePanel.WALLPAPER),
      item("textSize", R.string.XgramTextSize, intArrayOf(R.string.XgramSearchKwFont), XgramChatStylePanel.SIZES),
      item("stickerSize", R.string.XgramStickerSize, intArrayOf(R.string.XgramSearchKwStickers), XgramChatStylePanel.SIZES),
      item("emojiSize", R.string.XgramEmojiSize, intArrayOf(R.string.XgramSearchKwEmoji), XgramChatStylePanel.SIZES),
      item("bubbleShape", R.string.XgramBubbleShape, bubbles, XgramChatStylePanel.BUBBLES),
      item("bubbleCorners", R.string.XgramBubbleCorners, bubbles, XgramChatStylePanel.BUBBLES),
      item("mergedCorners", R.string.XgramBubbleMergedCorners, bubbles, XgramChatStylePanel.BUBBLES),
      item("bubbleTail", R.string.XgramBubbleTail, bubbles, XgramChatStylePanel.BUBBLES_MORE),
      item("bubbleOutline", R.string.XgramBubbleOutline, bubbles, XgramChatStylePanel.BUBBLES_OUTLINE),
      item("bubbleLineIn", R.string.XgramBubbleLineIn, intArrayOf(R.string.XgramSearchKwBubbles, R.string.XgramSearchKwColors), XgramChatStylePanel.BUBBLES_OUTLINE),
      item("bubbleLineOut", R.string.XgramBubbleLineOut, intArrayOf(R.string.XgramSearchKwBubbles, R.string.XgramSearchKwColors), XgramChatStylePanel.BUBBLES_OUTLINE),
      item("avatarAtLast", R.string.XgramAvatarAtLast, intArrayOf(R.string.XgramSearchKwProfile), XgramChatStylePanel.AVATARS),
      item("avatarInline", R.string.XgramAvatarInline, intArrayOf(R.string.XgramSearchKwProfile), XgramChatStylePanel.AVATARS)
    ) + if (!XgramExpressive.isEnabled()) emptyList() else listOf( // in the classic look they are rows of Appearance
      item("bubblesChats", R.string.XgramBubblesChats, bubbles, XgramChatStylePanel.BUBBLES_MORE),
      item("bubblesChannels", R.string.XgramBubblesChannels, bubbles, XgramChatStylePanel.BUBBLES_MORE),
      item("avatarShape", R.string.XgramAvatarCorners, intArrayOf(R.string.XgramSearchKwAvatarShape), XgramChatStylePanel.AVATARS),
      item("avatarTint", R.string.XgramAvatarTint, intArrayOf(R.string.XgramSearchKwColors, R.string.XgramSearchKwProfile), XgramChatStylePanel.AVATARS),
      item("buttonShape", R.string.XgramChatFabsAvatarShape, intArrayOf(R.string.XgramSearchKwAvatarShape), XgramChatStylePanel.AVATARS),
      item("seconds", R.string.XgramShowSeconds, intArrayOf(), XgramChatStylePanel.TIME),
      item("hideMediaTime", R.string.XgramHideMediaTime, intArrayOf(), XgramChatStylePanel.TIME),
      item("timeAtBottom", R.string.XgramPlainTimeBottom, intArrayOf(), XgramChatStylePanel.TIME)
    )
  }
}
