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
package com.fahadali.xgram.guide

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.graphics.shapes.RoundedPolygon
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.appearance.XgramShapes
import com.fahadali.xgram.chats.XgramBookmarksController
import com.fahadali.xgram.chats.XgramDraftsController
import com.fahadali.xgram.chats.XgramFeedController
import com.fahadali.xgram.chats.XgramSavedTopics
import com.fahadali.xgram.compose.XgramComposeController
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.later.XgramLaterController
import com.fahadali.xgram.search.SettingsLinks
import org.thunderdog.challegram.R
import org.thunderdog.challegram.navigation.ViewController

/**
 * Everything XGram can do, by subject: Settings › Know XGram shows it (GuidePage), and What's new opens its rows the same
 * way ([open]). A new feature gets its row here. The same in both designs.
 */
object XgramFeatureList {
  /** [target]: where a tap goes ([open]); null when the feature has no page, its text then says where it is. */
  class Feature(
    @DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val text: Int, val target: String? = null,
    /** Only there with Expressive design, or only with the classic one. */
    val expressiveOnly: Boolean = false, val classicOnly: Boolean = false,
    /** False: not now. */
    val isThere: () -> Boolean = { true }
  )

  class Group(val key: String, @DrawableRes val icon: Int, @StringRes val title: Int, val shape: RoundedPolygon, private val all: List<Feature>) {
    fun features(): List<Feature> {
      val expressive = XgramExpressive.isEnabled()
      return all.filter { (if (expressive) !it.classicOnly else !it.expressiveOnly) && it.isThere() }
    }
  }

  /**
   * [target]: the name a link to a setting has ([SettingsLinks]), whose row then lights up (more than one, with commas: the
   * first that is there now), or one of XGram's pages that are no setting, with an @.
   */
  @JvmStatic
  fun open(from: ViewController<*>, target: String) {
    val tdlib = from.tdlib()
    if (from.isDestroyed || tdlib == null) {
      return
    }
    val context = from.context()
    when (target) {
      "@BOOKMARKS" -> from.navigateTo(XgramBookmarksController(context, tdlib))
      "@LATER" -> from.navigateTo(XgramLaterController(context, tdlib))
      "@DRAFTS" -> from.navigateTo(XgramDraftsController(context, tdlib))
      "@SAVED" -> from.navigateTo(XgramSavedTopics.page(context, tdlib))
      "@DOWNLOADS" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.DOWNLOADS))
      "@ALL_ACCOUNTS" -> from.navigateTo(com.fahadali.xgram.chats.XgramAllAccountsController(context, tdlib))
      "@LIVE" -> com.fahadali.xgram.chats.XgramLivePeople.open(from)
      "@FEED" -> from.navigateTo(XgramFeedController(context, tdlib))
      "@XDRIVE" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.XDRIVE))
      "@NAME_COLORS" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.NAME_COLORS))
      "@GUIDE" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.GUIDE))
      "@QUICK_RESULTS" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.QUICK_RESULTS))
      "@STARS" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.STARS))
      "@SUPPORT" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.SUPPORT))
      "@PREMIUM" -> from.navigateTo(XgramComposeController.create(context, tdlib, XgramPage.PREMIUM))
      else -> SettingsLinks.openFirst(from, target.split(','))
    }
  }

  val GROUPS = listOf(
    Group("privacy", R.drawable.baseline_ghost_24, R.string.XgramAllPrivacy, XgramShapes.CLOVER_8, listOf(
      Feature(R.drawable.baseline_ghost_24, R.string.XgramAllPrivacy1, R.string.XgramAllPrivacy1Text, "GhostMode"),
      Feature(R.drawable.baseline_ghost_24, R.string.XgramGhostTop, R.string.XgramGhostTopSub, "GhostTop"),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllPrivacy2, R.string.XgramAllPrivacy2Text, "GhostThisAccount,GhostMode"),
      Feature(R.drawable.baseline_watch_later_24, R.string.XgramAllPrivacy3, R.string.XgramAllPrivacy3Text, "GhostScheduleSend"),
      Feature(R.drawable.baseline_camera_alt_24, R.string.XgramAllPrivacy4, R.string.XgramAllPrivacy4Text, "GhostDontReadStories"),
      Feature(R.drawable.baseline_flash_on_24, R.string.XgramAllPrivacy5, R.string.XgramAllPrivacy5Text),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramAllPrivacy6, R.string.XgramAllPrivacy6Text, "privacy/hiddenChats"),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramWnFinger, R.string.XgramWnFingerText, "privacy/hiddenChatsFinger"),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramHiddenChatsChange, R.string.XgramHiddenChatsChangeWnText, "privacy/hiddenChats"),
      Feature(R.drawable.baseline_filter_variant_remove_24, R.string.XgramAllPrivacy7, R.string.XgramAllPrivacy7Text, "Filters"),
      Feature(R.drawable.baseline_block_24, R.string.XgramAllPrivacy8, R.string.XgramAllPrivacy8Text, "HiddenPeople"),
      Feature(R.drawable.baseline_block_24, R.string.XgramAllPrivacy9, R.string.XgramAllPrivacy9Text, "HideBlocked"),
      Feature(R.drawable.baseline_close_24, R.string.XgramAllPrivacy10, R.string.XgramAllPrivacy10Text, "HideSponsored"),
      Feature(R.drawable.baseline_vpn_key_24, R.string.XgramHideProxyChannelWn, R.string.XgramHideProxyChannelWnText, "HideProxyChannel"),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramAllPrivacy11, R.string.XgramAllPrivacy11Text, "privacy/hidePhone"),
      Feature(R.drawable.baseline_link_24, R.string.XgramAllPrivacy12, R.string.XgramAllPrivacy12Text, "ui/cleanLinks"),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllPrivacy13, R.string.XgramAllPrivacy13Text, "privacy/allowScreenshots"),
      Feature(R.drawable.baseline_file_download_24, R.string.XgramAllPrivacy14, R.string.XgramAllPrivacy14Text, "privacy/allowSaving"),
      Feature(R.drawable.baseline_security_24, R.string.XgramAllPrivacy15, R.string.XgramAllPrivacy15Text, "privacy/contentCapture"),
      Feature(R.drawable.baseline_lock_24, R.string.XgramLockShortcut, R.string.XgramWnLockText, "privacy/passcode"),
      Feature(R.drawable.baseline_lock_24, R.string.XgramPinLetters, R.string.XgramPinLettersWnText, "passcode/letters,privacy/passcode"),
      Feature(R.drawable.baseline_person_add_24, R.string.XgramStrangersWn, R.string.XgramStrangersWnText, "privacyRules/requests"),
      Feature(R.drawable.baseline_delete_sweep_24, R.string.XgramNewChatsTtl, R.string.XgramNewChatsTtlWnText, "privacy/newChatsTtl")
    )),
    Group("lost", R.drawable.baseline_history_24, R.string.XgramAllLost, XgramShapes.FLOWER, listOf(
      Feature(R.drawable.baseline_delete_24, R.string.XgramAllLost1, R.string.XgramAllLost1Text, "HistorySaveDeleted"),
      Feature(R.drawable.baseline_edit_24, R.string.XgramAllLost2, R.string.XgramAllLost2Text, "HistorySaveEdits"),
      Feature(R.drawable.baseline_auto_delete_24, R.string.XgramAllLost3, R.string.XgramAllLost3Text, "KeepViewOnce"),
      Feature(R.drawable.baseline_access_time_24, R.string.XgramAllLost4, R.string.XgramAllLost4Text, "SaveLastSeen"),
      Feature(R.drawable.baseline_star_border_24, R.string.XgramAllLost5, R.string.XgramAllLost5Text, "@BOOKMARKS"),
      Feature(R.drawable.baseline_watch_later_24, R.string.XgramAllLost6, R.string.XgramAllLost6Text, "@LATER"),
      Feature(R.drawable.baseline_notifications_off_24, R.string.XgramAllLost7, R.string.XgramAllLost7Text, "LaterRow"),
      Feature(R.drawable.baseline_edit_24, R.string.XgramAllLost8, R.string.XgramAllLost8Text, "@DRAFTS"),
      Feature(R.drawable.baseline_image_24, R.string.XgramPicturesWn, R.string.XgramPicturesWnText),
      Feature(R.drawable.baseline_bookmark_24, R.string.XgramAllLost9, R.string.XgramAllLost9Text, "@SAVED"),
      Feature(R.drawable.deproko_baseline_pin_24, R.string.XgramSavedPin, R.string.XgramSavedPinText, "@SAVED"),
      Feature(R.drawable.baseline_file_download_24, R.string.XgramTransfers, R.string.XgramDownloadsText, "@DOWNLOADS"),
      Feature(R.drawable.baseline_file_download_24, R.string.XgramAllLost10, R.string.XgramAllLost10Text)
    )),
    Group("write", R.drawable.baseline_edit_24, R.string.XgramAllWrite, XgramShapes.COOKIE_4, listOf(
      Feature(R.drawable.baseline_keyboard_24, R.string.XgramAllWrite1, R.string.XgramAllWrite1Text, "@QUICK_RESULTS"),
      Feature(R.drawable.baseline_undo_24, R.string.XgramAllWrite2, R.string.XgramAllWrite2Text, "UndoSend"),
      Feature(R.drawable.deproko_baseline_stickers_24, R.string.XgramAskSend, R.string.XgramAskSendText, "AskSendStickers"),
      Feature(R.drawable.baseline_schedule_24, R.string.XgramAllWrite3, R.string.XgramAllWrite3Text),
      Feature(R.drawable.baseline_repeat_24, R.string.XgramAllWrite4, R.string.XgramAllWrite4Text),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramAllWrite5, R.string.XgramAllWrite5Text, "AiTools"),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramAiOwn, R.string.XgramWnAiOwnText, "AiTools"),
      Feature(R.drawable.baseline_mic_24, R.string.XgramAllWrite6, R.string.XgramAllWrite6Text),
      Feature(R.drawable.baseline_mic_24, R.string.XgramAllWrite7, R.string.XgramAllWrite7Text, "TapToRecord"),
      Feature(R.drawable.baseline_music_note_24, R.string.XgramAllWrite8, R.string.XgramAllWrite8Text),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllWrite9, R.string.XgramAllWrite9Text),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllWrite10, R.string.XgramAllWrite10Text, "InputButtons"),
      Feature(R.drawable.baseline_code_24, R.string.XgramAllWrite11, R.string.XgramAllWrite11Text),
      Feature(R.drawable.baseline_emoticon_outline_24, R.string.XgramAllWrite12, R.string.XgramAllWrite12Text, "WordEmoji"),
      Feature(R.drawable.baseline_tune_24, R.string.XgramAllWrite13, R.string.XgramAllWrite13Text, "InputButtons"),
      Feature(R.drawable.baseline_chat_bubble_24, R.string.XgramFloatingBox, R.string.XgramFloatingBoxSub, "FloatingBox"),
      Feature(R.drawable.baseline_keyboard_24, R.string.XgramWnUrdu, R.string.XgramWnUrduText, "UrduToUrdu,InputButtons"),
      Feature(R.drawable.baseline_link_24, R.string.XgramAllWrite14, R.string.XgramAllWrite14Text, "ui/fixLinkPreviews"),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllWrite15, R.string.XgramAllWrite15Text),
      Feature(R.drawable.baseline_reply_24, R.string.XgramAllWrite16, R.string.XgramAllWrite16Text)
    )),
    Group("messages", R.drawable.baseline_chat_bubble_24, R.string.XgramAllMessages, XgramShapes.COOKIE_9, listOf(
      Feature(R.drawable.baseline_gesture_24, R.string.XgramAllMessages1, R.string.XgramAllMessages1Text),
      Feature(R.drawable.baseline_drag_handle_24, R.string.XgramAllMessages2, R.string.XgramAllMessages2Text, "MessageMenu"),
      Feature(R.drawable.baseline_more_horiz_24, R.string.XgramAllMessages3, R.string.XgramAllMessages3Text, "ShortMenus"),
      Feature(R.drawable.baseline_share_24, R.string.XgramAllMessages4, R.string.XgramAllMessages4Text),
      Feature(R.drawable.baseline_star_24, R.string.XgramFavoriteChats, R.string.XgramWnFavoritesText, "FavoriteChats"),
      Feature(R.drawable.baseline_reply_24, R.string.XgramAllMessages5, R.string.XgramAllMessages5Text, "SwipeLeft"),
      Feature(R.drawable.baseline_favorite_24, R.string.XgramAllMessages6, R.string.XgramAllMessages6Text, "DoubleTapReaction"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramAllMessages7, R.string.XgramAllMessages7Text, "TextSelectDrag"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramSelMenu, R.string.XgramWnSelMenuText, "SelectionMenu"),
      Feature(R.drawable.baseline_schedule_24, R.string.XgramWnMoment, R.string.XgramWnMomentText),
      Feature(R.drawable.baseline_replay_24, R.string.XgramAllMessages8, R.string.XgramAllMessages8Text, "MessageMenu"),
      Feature(R.drawable.baseline_info_24, R.string.XgramAllMessages9, R.string.XgramAllMessages9Text, "TapTimeDetails"),
      Feature(R.drawable.baseline_access_time_24, R.string.XgramAllMessages10, R.string.XgramAllMessages10Text, "x:look/seconds,ShowSeconds"),
      Feature(R.drawable.baseline_date_range_24, R.string.XgramFindsWn, R.string.XgramFindsWnText, "ui/textFinds"),
      Feature(R.drawable.baseline_forward_24, R.string.XgramAllMessages11, R.string.XgramAllMessages11Text, "ForwardSender"),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramAllMessages12, R.string.XgramAllMessages12Text, "AiTools"),
      Feature(R.drawable.baseline_delete_sweep_24, R.string.XgramAllMessages13, R.string.XgramAllMessages13Text),
      Feature(R.drawable.baseline_article_24, R.string.XgramAllMessages14, R.string.XgramAllMessages14Text)
    )),
    Group("chats", R.drawable.baseline_archive_24, R.string.XgramAllChats, XgramShapes.PENTAGON, listOf(
      Feature(R.drawable.xgram_all_accounts_24, R.string.XgramAllAccountsWn, R.string.XgramAllAccountsWnText, "@ALL_ACCOUNTS"),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllChats1, R.string.XgramAllChats1Text, "ChatListThumbs"),
      Feature(R.drawable.baseline_view_list_24, R.string.XgramAllChats2, R.string.XgramAllChats2Text, "ChatListView"),
      Feature(R.drawable.baseline_view_list_24, R.string.XgramListLines, R.string.XgramListLinesWnText, "ListLines"),
      Feature(R.drawable.baseline_archive_24, R.string.XgramAllChats3, R.string.XgramAllChats3Text, "ChatSwipe"),
      Feature(R.drawable.baseline_visibility_24, R.string.XgramAllChats4, R.string.XgramAllChats4Text, "ChatLongPress"),
      Feature(R.drawable.baseline_folder_24, R.string.XgramAllChats5, R.string.XgramAllChats5Text, "folders/startFolder"),
      Feature(R.drawable.baseline_folder_24, R.string.XgramAllChats6, R.string.XgramAllChats6Text, "folders/hideAllChats"),
      Feature(R.drawable.baseline_folder_24, R.string.XgramTabButtonsWn, R.string.XgramTabButtonsWnText, "folders/tabButtons"),
      Feature(R.drawable.baseline_label_24, R.string.XgramAllChats7, R.string.XgramAllChats7Text),
      Feature(R.drawable.baseline_tune_24, R.string.XgramAllChats8, R.string.XgramAllChats8Text, "HeaderButtons"),
      Feature(R.drawable.baseline_view_list_24, R.string.XgramAllChats9, R.string.XgramAllChats9Text, "BottomNav"),
      Feature(R.drawable.baseline_gesture_24, R.string.XgramAllChats10, R.string.XgramAllChats10Text, "x:navbar/glide", expressiveOnly = true),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllChats11, R.string.XgramAllChats11Text, "x:navbar/accountSwipe", expressiveOnly = true),
      Feature(R.drawable.baseline_search_24, R.string.XgramNavSearch, R.string.XgramNavSearchText, "x:navbar/search"),
      Feature(R.drawable.xgram_menu_24, R.string.XgramAllChats12, R.string.XgramAllChats12Text, "SideMenu"),
      Feature(R.drawable.xgram_menu_24, R.string.XgramDrawerBelowStatusWn, R.string.XgramDrawerBelowStatusWnText, "DrawerBelowStatus"),
      Feature(R.drawable.baseline_person_24, R.string.XgramListTitle, R.string.XgramListTitleWnText, "ListTitle"),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllChats13, R.string.XgramAllChats13Text),
      Feature(R.drawable.baseline_sort_24, R.string.XgramPeopleOrderWn, R.string.XgramPeopleOrderWnText),
      Feature(R.drawable.baseline_person_24, R.string.XgramNoteWn, R.string.XgramNoteWnText),
      Feature(R.drawable.baseline_undo_24, R.string.XgramUndoDelete, R.string.XgramUndoDeleteWnText, "UndoDelete"),
      Feature(R.drawable.xgram_r6_b8_screenshot_24, R.string.XgramShot, R.string.XgramShotWnText),
      Feature(R.drawable.baseline_bullhorn_24, R.string.XgramMyChannel, R.string.XgramMyChannelWnText, "settings/channel"),
      Feature(R.drawable.baseline_date_range_24, R.string.XgramCalendarWn, R.string.XgramCalendarWnText),
      Feature(R.drawable.baseline_keyboard_24, R.string.XgramKeysWn, R.string.XgramKeysWnText),
      Feature(R.drawable.baseline_apps_24, R.string.XgramWidgets, R.string.XgramWidgetsSub, "Widgets"),
      Feature(R.drawable.baseline_history_24, R.string.XgramInactive, R.string.XgramInactiveWnText, "Inactive")
    )),
    Group("groups", R.drawable.baseline_forum_24, R.string.XgramAllGroups, XgramShapes.COOKIE_7, listOf(
      Feature(R.drawable.baseline_forum_24, R.string.XgramAllGroups1, R.string.XgramAllGroups1Text),
      Feature(R.drawable.baseline_notifications_off_24, R.string.XgramCommunityMuteWn, R.string.XgramCommunityMuteWnText),
      Feature(R.drawable.baseline_notifications_active_24, R.string.XgramTopicNotifyWn, R.string.XgramTopicNotifyWnText),
      Feature(R.drawable.baseline_forum_24, R.string.XgramForumTopicCount, R.string.XgramForumTopicCountSub, "ForumTopicCount"),
      Feature(R.drawable.baseline_search_24, R.string.XgramTopicFind, R.string.XgramTopicFindText),
      Feature(R.drawable.baseline_visibility_24, R.string.XgramReaders, R.string.XgramReadersWnText, "Readers"),
      Feature(R.drawable.baseline_date_range_24, R.string.XgramEventWn, R.string.XgramEventWnText),
      Feature(R.drawable.baseline_location_on_24, R.string.XgramLivePeopleWn, R.string.XgramLivePeopleWnText, "@LIVE"),
      Feature(R.drawable.baseline_poll_24, R.string.XgramPollVotes, R.string.XgramPollVotesText),
      Feature(R.drawable.baseline_identifier_24, R.string.XgramAllGroups2, R.string.XgramAllGroups2Text, "ShowPeerIds"),
      Feature(R.drawable.baseline_done_all_24, R.string.XgramAllGroups3, R.string.XgramAllGroups3Text),
      Feature(R.drawable.baseline_group_24, R.string.XgramAllGroups4, R.string.XgramAllGroups4Text),
      Feature(R.drawable.baseline_article_24, R.string.XgramAllGroups5, R.string.XgramAllGroups5Text, "@FEED"),
      Feature(R.drawable.baseline_keyboard_arrow_down_24, R.string.XgramAllGroups6, R.string.XgramAllGroups6Text, "PullToNext"),
      Feature(R.drawable.baseline_notifications_off_24, R.string.XgramSmallMute, R.string.XgramSmallMuteWnText, "SmallMute"),
      Feature(R.drawable.baseline_favorite_24, R.string.XgramAllGroups7, R.string.XgramAllGroups7Text, "R7ChannelReactions"),
      Feature(R.drawable.baseline_poll_24, R.string.XgramAllGroups8, R.string.XgramAllGroups8Text),
      Feature(R.drawable.baseline_person_add_24, R.string.XgramAllGroups9, R.string.XgramAllGroups9Text, "ApproveAlways"),
      Feature(R.drawable.baseline_done_all_24, R.string.XgramRequestsWn, R.string.XgramRequestsWnText),
      Feature(R.drawable.baseline_alternate_email_24, R.string.XgramAllGroups10, R.string.XgramAllGroups10Text),
      Feature(R.drawable.baseline_chat_bubble_24, R.string.XgramAllGroups11, R.string.XgramAllGroups11Text)
    )),
    Group("media", R.drawable.baseline_camera_alt_24, R.string.XgramAllMedia, XgramShapes.VERY_SUNNY, listOf(
      Feature(R.drawable.baseline_edit_24, R.string.XgramAllMedia1, R.string.XgramAllMedia1Text),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramAllMedia2, R.string.XgramAllMedia2Text),
      Feature(R.drawable.xgram_editor_blur, R.string.XgramAllMedia3, R.string.XgramAllMedia3Text),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllMedia4, R.string.XgramAllMedia4Text, "PhotosHd"),
      Feature(R.drawable.baseline_camera_alt_24, R.string.XgramAllMedia5, R.string.XgramAllMedia5Text, "ui/cameraType"),
      Feature(R.drawable.baseline_videocam_24, R.string.XgramAllMedia6, R.string.XgramAllMedia6Text, "ui/cameraVideo4k"),
      Feature(R.drawable.baseline_camera_alt_24, R.string.XgramAllMedia7, R.string.XgramAllMedia7Text),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllMedia8, R.string.XgramAllMedia8Text),
      Feature(R.drawable.baseline_grid_view_24, R.string.XgramAllMedia9, R.string.XgramAllMedia9Text),
      Feature(R.drawable.baseline_search_24, R.string.XgramAllMedia10, R.string.XgramAllMedia10Text),
      Feature(R.drawable.baseline_search_24, R.string.XgramPictureText, R.string.XgramPictureTextSub, "ui/pictureText"),
      Feature(R.drawable.baseline_videocam_24, R.string.XgramAllMedia11, R.string.XgramAllMedia11Text, "ui/inlineVideo"),
      Feature(R.drawable.baseline_insert_drive_file_24, R.string.XgramAllMedia12, R.string.XgramAllMedia12Text),
      Feature(R.drawable.baseline_drag_handle_24, R.string.XgramAllMedia13, R.string.XgramAllMedia13Text, "AttachTabs"),
      Feature(R.drawable.baseline_description_24, R.string.XgramAllMedia14, R.string.XgramAllMedia14Text, "ui/pdf"),
      Feature(R.drawable.baseline_zoom_out_map_24, R.string.XgramAllMedia15, R.string.XgramAllMedia15Text, "ui/roundWide"),
      Feature(R.drawable.xgram_baseline_hd_24, R.string.XgramQualityWn, R.string.XgramQualityWnText, "ui/videoQualityWifi"),
      Feature(R.drawable.xgram_collage_24, R.string.XgramCollageWn, R.string.XgramCollageWnText),
      Feature(R.drawable.baseline_image_24, R.string.XgramAutoSave, R.string.XgramAutoSaveWnText, "data/autoSavePrivate"),
      Feature(R.drawable.xgram_subtitles_24, R.string.XgramSubtitles, R.string.XgramSubtitlesText),
      Feature(R.drawable.xgram_subtitles_24, R.string.XgramSubtitlesMakeWn, R.string.XgramSubtitlesMakeWnText),
      Feature(R.drawable.baseline_fast_forward_24, R.string.XgramHoldSpeed, R.string.XgramHoldSpeedWnText, "HoldVideoSpeed")
    )),
    Group("stickers", R.drawable.baseline_emoticon_outline_24, R.string.XgramAllStickers, XgramShapes.HEART, listOf(
      Feature(R.drawable.deproko_baseline_stickers_24, R.string.XgramAllStickers1, R.string.XgramAllStickers1Text, "stickers/myPacks"),
      Feature(R.drawable.baseline_emoticon_outline_24, R.string.XgramAllStickers2, R.string.XgramAllStickers2Text, "stickers/myPacks"),
      Feature(R.drawable.xgram_make_sticker_24, R.string.XgramStickerMakeWn, R.string.XgramStickerMakeWnText),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramAllStickers3, R.string.XgramAllStickers3Text, "stickers/noPack"),
      Feature(R.drawable.deproko_baseline_gif_24, R.string.XgramAllStickers4, R.string.XgramAllStickers4Text),
      Feature(R.drawable.baseline_file_download_24, R.string.XgramAllStickers5, R.string.XgramAllStickers5Text),
      Feature(R.drawable.baseline_emoticon_outline_24, R.string.XgramAllStickers6, R.string.XgramAllStickers6Text, "EmojiSet"),
      Feature(R.drawable.baseline_gesture_24, R.string.XgramAllStickers7, R.string.XgramAllStickers7Text, "EmojiCategorySwipe"),
      Feature(R.drawable.baseline_access_time_24, R.string.XgramAllStickers8, R.string.XgramAllStickers8Text, "x:look/hideMediaTime,HideMediaTime")
    )),
    Group("sound", R.drawable.baseline_music_note_24, R.string.XgramAllSound, XgramShapes.SUNNY, listOf(
      Feature(R.drawable.baseline_music_note_24, R.string.XgramAllSound1, R.string.XgramAllSound1Text, "ui/playerLyrics"),
      Feature(R.drawable.baseline_translate_24, R.string.XgramAllSound2, R.string.XgramAllSound2Text),
      Feature(R.drawable.baseline_mic_24, R.string.XgramAllSound3, R.string.XgramAllSound3Text, "Speech"),
      Feature(R.drawable.baseline_mic_24, R.string.XgramWnOffline, R.string.XgramWnOfflineText, "SpeechLanguages,Speech"),
      Feature(R.drawable.xgram_m3e_r4pre_device_phone_24, R.string.XgramMixedWn, R.string.XgramMixedWnText, "SpeechLanguages,Speech"),
      Feature(R.drawable.baseline_mic_24, R.string.XgramSpeechOwn, R.string.XgramSpeechOwnSub, "SpeechOwn,Speech"),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramTidyWn, R.string.XgramTidyWnText, "TidySpeech,Speech"),
      Feature(R.drawable.baseline_translate_24, R.string.XgramTidyLatin, R.string.XgramTidyLatinWnText, "TidyLatin,Speech"),
      Feature(R.drawable.baseline_book_24, R.string.XgramMyWordsWn, R.string.XgramMyWordsWnText, "MyWords,Speech"),
      Feature(R.drawable.xgram_m3e_r4pre_device_phone_24, R.string.XgramTidyFirst, R.string.XgramTidyFirstSub, "TidyPhoneFirst,Speech"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramAllSound4, R.string.XgramAllSound4Text, "LiveCaptions"),
      Feature(R.drawable.baseline_music_note_24, R.string.XgramAllSound5, R.string.XgramAllSound5Text),
      Feature(R.drawable.baseline_mic_24, R.string.XgramAsVoiceWn, R.string.XgramAsVoiceWnText),
      Feature(R.drawable.baseline_volume_up_24, R.string.XgramTalkWn, R.string.XgramTalkWnText),
      Feature(R.drawable.baseline_file_download_24, R.string.XgramAllSound6, R.string.XgramAllSound6Text),
      Feature(R.drawable.baseline_volume_up_24, R.string.XgramReadAloudSetting, R.string.XgramReadAloudSettingSub, "ui/readAloud"),
      Feature(R.drawable.baseline_music_note_24, R.string.XgramSkipSilence, R.string.XgramSkipSilenceSub, "ui/skipSilence"),
      Feature(R.drawable.xgram_r6_b1_timer_24, R.string.XgramSleepTimer, R.string.XgramSleepWnText),
      Feature(R.drawable.baseline_mic_24, R.string.XgramVoiceHq, R.string.XgramVoiceHqSub, "ui/voiceHq"),
      Feature(R.drawable.baseline_mic_24, R.string.XgramVoiceNoiseFilter, R.string.XgramVoiceNoiseFilterSub, "ui/voiceNoiseFilter"),
      Feature(R.drawable.baseline_link_24, R.string.XgramMusicLinks, R.string.XgramWnMusicText, "ui/musicLinks")
    )),
    Group("drive", R.drawable.baseline_cloud_24, R.string.XgramAllDrive, XgramShapes.PUFFY, listOf(
      Feature(R.drawable.baseline_cloud_24, R.string.XgramAllDrive1, R.string.XgramAllDrive1Text, "@XDRIVE"),
      Feature(R.drawable.baseline_auto_awesome_24, R.string.XgramAllDrive2, R.string.XgramAllDrive2Text, "@XDRIVE"),
      Feature(R.drawable.baseline_folder_24, R.string.XgramAllDrive3, R.string.XgramAllDrive3Text, "XDriveAutoSort"),
      Feature(R.drawable.baseline_eye_off_24, R.string.XgramAllDrive4, R.string.XgramAllDrive4Text, "XDriveHideSecrets"),
      Feature(R.drawable.baseline_music_note_24, R.string.XgramAllDrive5, R.string.XgramAllDrive5Text, "@XDRIVE")
    )),
    Group("language", R.drawable.baseline_translate_24, R.string.XgramAllLanguage, XgramShapes.GEM, listOf(
      Feature(R.drawable.baseline_translate_24, R.string.XgramAllLanguage1, R.string.XgramAllLanguage1Text, "TrAutoAll"),
      Feature(R.drawable.baseline_translate_24, R.string.XgramAllLanguage2, R.string.XgramAllLanguage2Text, "TrProvider"),
      Feature(R.drawable.baseline_block_24, R.string.XgramAllLanguage3, R.string.XgramAllLanguage3Text, "TrDoNotTranslate"),
      Feature(R.drawable.baseline_chat_bubble_24, R.string.XgramAllLanguage4, R.string.XgramAllLanguage4Text, "TrStyle"),
      Feature(R.drawable.baseline_translate_24, R.string.XgramTrList, R.string.XgramTrListSub, "TrList"),
      Feature(R.drawable.baseline_translate_24, R.string.XgramArticleTranslateWn, R.string.XgramArticleTranslateWnText)
    )),
    Group("look", R.drawable.baseline_palette_24, R.string.XgramAllLook, XgramShapes.SOFT_BURST, listOf(
      Feature(R.drawable.baseline_palette_24, R.string.XgramAllLook1, R.string.XgramAllLook1Text, "ColorSource", expressiveOnly = true),
      Feature(R.drawable.baseline_palette_24, R.string.XgramContrast, R.string.XgramContrastWnText, "x:colors/contrast", expressiveOnly = true),
      Feature(R.drawable.baseline_palette_24, R.string.XgramAllLook2, R.string.XgramAllLook2Text, "MaterialYou,ColorSource"),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllLook3, R.string.XgramAllLook3Text, "x:look/wallpaper"),
      Feature(R.drawable.baseline_palette_24, R.string.XgramWallpaperColorsLong, R.string.XgramWallpaperColorsWnText, "x:look/wallpaperColors"),
      Feature(R.drawable.baseline_image_24, R.string.XgramChatWallpaperWn, R.string.XgramChatWallpaperWnText),
      Feature(R.drawable.baseline_image_24, R.string.XgramWallpaperMoveWn, R.string.XgramWallpaperMoveWnText),
      Feature(R.drawable.baseline_palette_24, R.string.XgramBubbleShape, R.string.XgramWnOutlineText, "x:look/bubbleShape"),
      Feature(R.drawable.baseline_layers_24, R.string.XgramAllLook4, R.string.XgramAllLook4Text, "FrostedBars", expressiveOnly = true),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllLook5, R.string.XgramAllLook5Text, "x:look/avatarShape,AvatarCorners"),
      Feature(R.drawable.baseline_palette_24, R.string.XgramWnTint, R.string.XgramWnTintText, "x:look/avatarTint,AvatarTint"),
      Feature(R.drawable.baseline_settings_24, R.string.XgramAllLook6, R.string.XgramAllLook6Text, "SettingsHome", expressiveOnly = true),
      Feature(R.drawable.baseline_account_circle_24, R.string.XgramSettingsPhotoWn, R.string.XgramSettingsPhotoWnText, "SettingsPhoto", expressiveOnly = true),
      Feature(R.drawable.baseline_sync_24, R.string.XgramAllLook7, R.string.XgramAllLook7Text, "LoadingShapes", expressiveOnly = true),
      Feature(R.drawable.baseline_brightness_2_24, R.string.XgramAllLook8, R.string.XgramAllLook8Text, "NightLook", expressiveOnly = true),
      Feature(R.drawable.baseline_palette_24, R.string.XgramAllLook9, R.string.XgramAllLook9Text, "Themes", classicOnly = true),
      Feature(R.drawable.baseline_apps_24, R.string.XgramAllLook10, R.string.XgramAllLook10Text, "AppIcon"),
      Feature(R.drawable.baseline_apps_24, R.string.XgramAllLook11, R.string.XgramAllLook11Text, "IconPack"),
      Feature(R.drawable.baseline_apps_24, R.string.XgramWnMatch, R.string.XgramWnMatchText, "MatchIconPack"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramAllLook12, R.string.XgramAllLook12Text, "Font"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramWnFonts, R.string.XgramWnFontsText, "FontAdd,Font"),
      Feature(R.drawable.baseline_format_text_24, R.string.XgramAllLook13, R.string.XgramAllLook13Text, "AppSize"),
      Feature(R.drawable.baseline_person_24, R.string.XgramAllLook14, R.string.XgramAllLook14Text, "@NAME_COLORS"),
      Feature(R.drawable.baseline_flash_on_24, R.string.XgramAllLook15, R.string.XgramAllLook15Text, "Haptics"),
      Feature(R.drawable.baseline_flash_on_24, R.string.XgramCalmOnSaver, R.string.XgramCalmOnSaverWnText, "CalmOnSaver"),
      Feature(R.drawable.baseline_star_24, R.string.XgramAllLook16, R.string.XgramAllLook16Text, "Holiday", isThere = { XgramFestive.isSeason() })
    )),
    Group("wide", R.drawable.baseline_devices_other_24, R.string.XgramAllWide, XgramShapes.ARCH, listOf(
      Feature(R.drawable.baseline_devices_other_24, R.string.XgramAllWide1, R.string.XgramAllWide1Text, "TwoPane"),
      Feature(R.drawable.baseline_drag_handle_24, R.string.XgramAllWide2, R.string.XgramAllWide2Text, "PaneResizable"),
      Feature(R.drawable.baseline_view_list_24, R.string.XgramAllWide3, R.string.XgramAllWide3Text, "NavRail", expressiveOnly = true),
      Feature(R.drawable.baseline_devices_other_24, R.string.XgramAllWide4, R.string.XgramAllWide4Text, "FoldTabletop,LargeScreens"),
      Feature(R.drawable.baseline_open_in_browser_24, R.string.XgramAllWide5, R.string.XgramAllWide5Text, "OpenBeside"),
      Feature(R.drawable.baseline_gesture_24, R.string.XgramAllWide6, R.string.XgramAllWide6Text, "DragDrop")
    )),
    Group("alerts", R.drawable.baseline_notifications_24, R.string.XgramAllAlerts, XgramShapes.COOKIE_12, listOf(
      Feature(R.drawable.baseline_notifications_24, R.string.XgramAllAlerts1, R.string.XgramAllAlerts1Text, "SectionActivity"),
      Feature(R.drawable.baseline_notifications_paused_24, R.string.XgramQuiet, R.string.XgramQuietWnText, "SectionQuiet"),
      Feature(R.drawable.baseline_search_24, R.string.XgramAllAlerts2, R.string.XgramAllAlerts2Text, "SectionKeywords"),
      Feature(R.drawable.baseline_location_on_24, R.string.XgramAllAlerts3, R.string.XgramAllAlerts3Text, "SectionCheckIn"),
      Feature(R.drawable.baseline_notifications_active_24, R.string.XgramAllAlerts4, R.string.XgramAllAlerts4Text, "notif/unifiedPush"),
      Feature(R.drawable.baseline_call_24, R.string.XgramLiveUpdatesWn, R.string.XgramLiveUpdatesWnText, "notif/liveUpdates", isThere = { com.fahadali.xgram.push.XgramLiveUpdates.isAvailable() }),
      Feature(R.drawable.baseline_apps_24, R.string.XgramAllAlerts5, R.string.XgramAllAlerts5Text, "NotificationIcon"),
      Feature(R.drawable.baseline_call_24, R.string.XgramAllAlerts6, R.string.XgramAllAlerts6Text, "settings/calls")
    )),
    Group("plus", R.drawable.baseline_star_24, R.string.XgramAllPlus, XgramShapes.PUFFY_DIAMOND, listOf(
      Feature(R.drawable.baseline_star_24, R.string.XgramAllPlus1, R.string.XgramAllPlus1Text, "@STARS"),
      Feature(R.drawable.baseline_premium_star_24, R.string.XgramAllPlus2, R.string.XgramAllPlus2Text, "@PREMIUM"),
      Feature(R.drawable.baseline_image_24, R.string.XgramAllPlus3, R.string.XgramAllPlus3Text),
      Feature(R.drawable.baseline_work_24, R.string.XgramAllPlus4, R.string.XgramAllPlus4Text, "@PREMIUM"),
      Feature(R.drawable.baseline_apps_24, R.string.XgramAllPlus5, R.string.XgramAllPlus5Text)
    )),
    Group("more", R.drawable.baseline_security_24, R.string.XgramAllMore, XgramShapes.BUN, listOf(
      Feature(R.drawable.baseline_file_download_24, R.string.XgramAllMore1, R.string.XgramAllMore1Text, "data/downloadBoost"),
      Feature(R.drawable.baseline_flash_on_24, R.string.XgramAllMore2, R.string.XgramAllMore2Text, "proxy/fastest"),
      Feature(R.drawable.baseline_link_24, R.string.XgramAllMore3, R.string.XgramAllMore3Text, "proxy/subAuto"),
      Feature(R.drawable.baseline_security_24, R.string.XgramAllMore4, R.string.XgramAllMore4Text, "proxy/offVpn"),
      Feature(R.drawable.baseline_cloud_24, R.string.XgramAllMore5, R.string.XgramAllMore5Text, "CloudBackup"),
      Feature(R.drawable.baseline_system_update_24, R.string.XgramAllMore6, R.string.XgramAllMore6Text, "settings/appUpdates"),
      Feature(R.drawable.baseline_search_24, R.string.XgramAllMore7, R.string.XgramAllMore7Text),
      Feature(R.drawable.baseline_link_24, R.string.XgramAllMore8, R.string.XgramAllMore8Text),
      Feature(R.drawable.baseline_folder_24, R.string.XgramAllMore9, R.string.XgramAllMore9Text, "data/saveFiles")
    ))
  )
}
