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
package com.fahadali.xgram.guide;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings, About, What's new (WhatsNewPage, the same in both designs): what this Stable brings and what the ones before it
 * brought, most rows opening the feature. Everything XGram can do is in Know XGram ({@link XgramFeatureList}). After an update
 * the welcome card shows the highlights (com.fahadali.xgram.update.XgramUpdateScreen.welcomeIfNeeded). With each Stable
 * {@link #NOW} moves down to {@link #BEFORE}, and the texts with it (xgram_whatsnew.xml).
 */
public final class XgramWhatsNew {
  private XgramWhatsNew () { }

  /** {@code target}: what a tap opens (XgramFeatureList.open), null when there is nothing to open. */
  public static final class Entry {
    public final int icon, title, subtitle;
    public final @Nullable String target;
    private final boolean expressiveOnly;

    Entry (@DrawableRes int icon, @StringRes int title, @StringRes int subtitle, @Nullable String target, boolean expressiveOnly) {
      this.icon = icon;
      this.title = title;
      this.subtitle = subtitle;
      this.target = target;
      this.expressiveOnly = expressiveOnly;
    }
  }

  /** What comes after 0.32.0, on top of its list in the test builds. With that Stable NOW goes to BEFORE and this becomes NOW. */
  private static final Entry[] NEXT = {
    new Entry(R.drawable.baseline_call_24, R.string.XgramLiveUpdatesWn, R.string.XgramLiveUpdatesWnText, "notif/liveUpdates", false),
    new Entry(R.drawable.baseline_account_circle_24, R.string.XgramSettingsPhotoWn, R.string.XgramSettingsPhotoWnText, "SettingsPhoto", true),
    new Entry(R.drawable.xgram_all_accounts_24, R.string.XgramAllAccountsWn, R.string.XgramAllAccountsWnText, "@ALL_ACCOUNTS", false),
    new Entry(R.drawable.baseline_person_add_24, R.string.XgramStrangersWn, R.string.XgramStrangersWnText, "privacyRules/requests", false),
    new Entry(R.drawable.xgram_make_sticker_24, R.string.XgramStickerMakeWn, R.string.XgramStickerMakeWnText, null, false),
    new Entry(R.drawable.baseline_date_range_24, R.string.XgramFindsWn, R.string.XgramFindsWnText, "ui/textFinds", false),
    new Entry(R.drawable.baseline_location_on_24, R.string.XgramLivePeopleWn, R.string.XgramLivePeopleWnText, "@LIVE", false),
    new Entry(R.drawable.baseline_folder_24, R.string.XgramTabButtonsWn, R.string.XgramTabButtonsWnText, "folders/tabButtons", false),
    new Entry(R.drawable.xgram_menu_24, R.string.XgramDrawerBelowStatusWn, R.string.XgramDrawerBelowStatusWnText, "DrawerBelowStatus", false),
    new Entry(R.drawable.baseline_vpn_key_24, R.string.XgramHideProxyChannelWn, R.string.XgramHideProxyChannelWnText, "HideProxyChannel", false),
    new Entry(R.drawable.baseline_view_list_24, R.string.XgramListLines, R.string.XgramListLinesWnText, "ListLines", false),
    new Entry(R.drawable.baseline_notifications_off_24, R.string.XgramSmallMute, R.string.XgramSmallMuteWnText, "SmallMute", false),
    new Entry(R.drawable.baseline_sort_24, R.string.XgramPeopleOrderWn, R.string.XgramPeopleOrderWnText, null, false),
    new Entry(R.drawable.baseline_image_24, R.string.XgramWallpaperMoveWn, R.string.XgramWallpaperMoveWnText, null, false),
    new Entry(R.drawable.baseline_eye_off_24, R.string.XgramHiddenChatsChange, R.string.XgramHiddenChatsChangeWnText, "privacy/hiddenChats", false),
    new Entry(R.drawable.baseline_image_24, R.string.XgramChatWallpaperWn, R.string.XgramChatWallpaperWnText, null, false),
    new Entry(R.drawable.xgram_collage_24, R.string.XgramCollageWn, R.string.XgramCollageWnText, null, false),
    new Entry(R.drawable.baseline_flash_on_24, R.string.XgramCalmOnSaver, R.string.XgramCalmOnSaverWnText, "CalmOnSaver", false),
    new Entry(R.drawable.baseline_lock_24, R.string.XgramPinLetters, R.string.XgramPinLettersWnText, "passcode/letters,privacy/passcode", false),
    new Entry(R.drawable.baseline_keyboard_24, R.string.XgramKeysWn, R.string.XgramKeysWnText, null, false),
    new Entry(R.drawable.xgram_baseline_hd_24, R.string.XgramQualityWn, R.string.XgramQualityWnText, "ui/videoQualityWifi", false),
    new Entry(R.drawable.baseline_mic_24, R.string.XgramAsVoiceWn, R.string.XgramAsVoiceWnText, null, false),
    new Entry(R.drawable.baseline_translate_24, R.string.XgramArticleTranslateWn, R.string.XgramArticleTranslateWnText, null, false),
    new Entry(R.drawable.xgram_subtitles_24, R.string.XgramSubtitlesMakeWn, R.string.XgramSubtitlesMakeWnText, null, false),
    new Entry(R.drawable.baseline_date_range_24, R.string.XgramCalendarWn, R.string.XgramCalendarWnText, null, false),
    new Entry(R.drawable.baseline_image_24, R.string.XgramAutoSaveWn, R.string.XgramAutoSaveWnText, "data/autoSavePrivate", false),
    new Entry(R.drawable.baseline_bullhorn_24, R.string.XgramMyChannelWn, R.string.XgramMyChannelWnText, "settings/channel", false),
    new Entry(R.drawable.baseline_delete_sweep_24, R.string.XgramNewChatsTtlWn, R.string.XgramNewChatsTtlWnText, "privacy/newChatsTtl", false),
    new Entry(R.drawable.baseline_done_all_24, R.string.XgramRequestsWn, R.string.XgramRequestsWnText, null, false),
    new Entry(R.drawable.baseline_palette_24, R.string.XgramContrastWn, R.string.XgramContrastWnText, "x:colors/contrast", true),
    new Entry(R.drawable.xgram_r6_b8_screenshot_24, R.string.XgramShotWn, R.string.XgramShotWnText, null, false),
    new Entry(R.drawable.baseline_palette_24, R.string.XgramWallpaperColorsWn, R.string.XgramWallpaperColorsWnText, "x:look/wallpaperColors", false),
    new Entry(R.drawable.baseline_undo_24, R.string.XgramUndoDeleteWn, R.string.XgramUndoDeleteWnText, "UndoDelete", false),
    new Entry(R.drawable.baseline_person_24, R.string.XgramNoteWn, R.string.XgramNoteWnText, null, false),
    new Entry(R.drawable.xgram_r6_b1_timer_24, R.string.XgramSleepTimer, R.string.XgramSleepWnText, null, false),
    new Entry(R.drawable.baseline_fast_forward_24, R.string.XgramHoldSpeed, R.string.XgramHoldSpeedWnText, "HoldVideoSpeed", false),
    new Entry(R.drawable.baseline_person_24, R.string.XgramListTitle, R.string.XgramListTitleWnText, "ListTitle", false),
    new Entry(R.drawable.baseline_notifications_paused_24, R.string.XgramQuiet, R.string.XgramQuietWnText, "SectionQuiet", false),
    new Entry(R.drawable.baseline_visibility_24, R.string.XgramReaders, R.string.XgramReadersWnText, "Readers", false),
    new Entry(R.drawable.baseline_date_range_24, R.string.XgramEventWn, R.string.XgramEventWnText, null, false),
    new Entry(R.drawable.baseline_history_24, R.string.XgramInactive, R.string.XgramInactiveWnText, "Inactive", false),
    new Entry(R.drawable.xgram_m3e_r4pre_device_phone_24, R.string.XgramMixedWn, R.string.XgramMixedWnText, "SpeechLanguages,Speech", false),
    new Entry(R.drawable.baseline_mic_24, R.string.XgramSpeechOwn, R.string.XgramSpeechOwnSub, "SpeechOwn,Speech", false),
    new Entry(R.drawable.baseline_translate_24, R.string.XgramTidyLatin, R.string.XgramTidyLatinWnText, "TidyLatin,Speech", false),
    new Entry(R.drawable.baseline_auto_awesome_24, R.string.XgramTidyWn, R.string.XgramTidyWnText, "TidySpeech,Speech", false),
    new Entry(R.drawable.baseline_book_24, R.string.XgramMyWordsWn, R.string.XgramMyWordsWnText, "MyWords,Speech", false),
    new Entry(R.drawable.baseline_image_24, R.string.XgramPicturesWn, R.string.XgramPicturesWnText, "@DRAFTS", false),
    new Entry(R.drawable.baseline_notifications_active_24, R.string.XgramTopicNotifyWn, R.string.XgramTopicNotifyWnText, null, false),
    new Entry(R.drawable.baseline_notifications_off_24, R.string.XgramCommunityMuteWn, R.string.XgramCommunityMuteWnText, null, false),
    new Entry(R.drawable.baseline_search_24, R.string.XgramNavSearch, R.string.XgramNavSearchText, "x:navbar/search", false),
    new Entry(R.drawable.baseline_ghost_24, R.string.XgramGhostTop, R.string.XgramGhostTopSub, "GhostTop", false)
  };

  private static final Entry[] NOW = {
    new Entry(R.drawable.baseline_palette_24, R.string.XgramBubbleShape, R.string.XgramWnOutlineText, "x:look/bubbleShape", false),
    new Entry(R.drawable.baseline_mic_24, R.string.XgramWnOffline, R.string.XgramWnOfflineText, "SpeechLanguages,Speech", false),
    new Entry(R.drawable.baseline_description_24, R.string.XgramAllMedia14, R.string.XgramAllMedia14Text, "ui/pdf", false),
    new Entry(R.drawable.baseline_zoom_out_map_24, R.string.XgramAllMedia15, R.string.XgramAllMedia15Text, "ui/roundWide", false),
    new Entry(R.drawable.baseline_chat_bubble_24, R.string.XgramFloatingBox, R.string.XgramFloatingBoxSub, "FloatingBox", false),
    new Entry(R.drawable.baseline_star_24, R.string.XgramFavoriteChats, R.string.XgramWnFavoritesText, "FavoriteChats", false),
    new Entry(R.drawable.baseline_mic_24, R.string.XgramVoiceHq, R.string.XgramVoiceHqSub, "ui/voiceHq", false),
    new Entry(R.drawable.baseline_mic_24, R.string.XgramVoiceNoiseFilter, R.string.XgramVoiceNoiseFilterSub, "ui/voiceNoiseFilter", false),
    new Entry(R.drawable.deproko_baseline_stickers_24, R.string.XgramAskSend, R.string.XgramAskSendText, "AskSendStickers", false),
    new Entry(R.drawable.xgram_subtitles_24, R.string.XgramSubtitles, R.string.XgramSubtitlesText, null, false),
    new Entry(R.drawable.baseline_schedule_24, R.string.XgramWnMoment, R.string.XgramWnMomentText, null, false),
    new Entry(R.drawable.baseline_volume_up_24, R.string.XgramReadAloudSetting, R.string.XgramReadAloudSettingSub, "ui/readAloud", false),
    new Entry(R.drawable.baseline_music_note_24, R.string.XgramSkipSilence, R.string.XgramSkipSilenceSub, "ui/skipSilence", false),
    new Entry(R.drawable.baseline_search_24, R.string.XgramPictureText, R.string.XgramPictureTextSub, "ui/pictureText", false),
    new Entry(R.drawable.baseline_format_text_24, R.string.XgramSelMenu, R.string.XgramWnSelMenuText, "SelectionMenu", false),
    new Entry(R.drawable.baseline_auto_awesome_24, R.string.XgramAiOwn, R.string.XgramWnAiOwnText, "AiTools", false),
    new Entry(R.drawable.baseline_translate_24, R.string.XgramTrList, R.string.XgramTrListSub, "TrList", false),
    new Entry(R.drawable.baseline_keyboard_24, R.string.XgramWnUrdu, R.string.XgramWnUrduText, "UrduToUrdu,InputButtons", false),
    new Entry(R.drawable.baseline_apps_24, R.string.XgramWidgets, R.string.XgramWidgetsSub, "Widgets", false),
    new Entry(R.drawable.baseline_link_24, R.string.XgramMusicLinks, R.string.XgramWnMusicText, "ui/musicLinks", false),
    new Entry(R.drawable.baseline_folder_24, R.string.XgramAllMore9, R.string.XgramAllMore9Text, "data/saveFiles", false),
    new Entry(R.drawable.baseline_lock_24, R.string.XgramLockShortcut, R.string.XgramWnLockText, "privacy/passcode", false),
    new Entry(R.drawable.baseline_forum_24, R.string.XgramForumTopicCount, R.string.XgramForumTopicCountSub, "ForumTopicCount", false),
    new Entry(R.drawable.baseline_search_24, R.string.XgramTopicFind, R.string.XgramTopicFindText, null, false),
    new Entry(R.drawable.baseline_poll_24, R.string.XgramPollVotes, R.string.XgramPollVotesText, null, false),
    new Entry(R.drawable.baseline_forum_24, R.string.XgramSavedByChat, R.string.XgramSavedChatsText, "@SAVED", false),
    new Entry(R.drawable.baseline_file_download_24, R.string.XgramTransfers, R.string.XgramDownloadsText, "@DOWNLOADS", false)
  };

  private static final Entry[] BEFORE = {
    new Entry(R.drawable.baseline_visibility_24, R.string.XgramWnLive, R.string.XgramWnLiveText, "ChatListView", true),
    new Entry(R.drawable.baseline_gesture_24, R.string.XgramWnGestures, R.string.XgramWnGesturesText, "SwipeLeft", true),
    new Entry(R.drawable.baseline_ghost_24, R.string.XgramWnGhost, R.string.XgramWnGhostText, "GhostMode", true),
    new Entry(R.drawable.baseline_brightness_2_24, R.string.XgramWnNight, R.string.XgramWnNightText, "AutoNightMode", true),
    new Entry(R.drawable.baseline_format_text_24, R.string.XgramWnFonts, R.string.XgramWnFontsText, "FontAdd,Font", false),
    new Entry(R.drawable.baseline_apps_24, R.string.XgramWnMatch, R.string.XgramWnMatchText, "MatchIconPack", false),
    new Entry(R.drawable.baseline_palette_24, R.string.XgramWnTint, R.string.XgramWnTintText, "x:look/avatarTint,AvatarTint", false),
    new Entry(R.drawable.baseline_person_24, R.string.XgramWnAccounts, R.string.XgramWnAccountsText, null, true),
    new Entry(R.drawable.baseline_eye_off_24, R.string.XgramWnFinger, R.string.XgramWnFingerText, "privacy/hiddenChatsFinger", false),
    new Entry(R.drawable.baseline_layers_24, R.string.XgramWnGlass, R.string.XgramWnGlassText, "FrostedBars", true),
    new Entry(R.drawable.baseline_translate_24, R.string.XgramWnLanguages, R.string.XgramWnLanguagesText, null, false),
    new Entry(R.drawable.baseline_favorite_24, R.string.XgramWnSupport, R.string.XgramWnSupportText, "@SUPPORT", false),
    new Entry(R.drawable.baseline_settings_24, R.string.XgramWnSettings, R.string.XgramWnSettingsText, "SettingsHome", true),
    new Entry(R.drawable.baseline_image_24, R.string.XgramWnChatStyle, R.string.XgramWnChatStyleText, "x:look/wallpaper", false),
    new Entry(R.drawable.baseline_edit_24, R.string.XgramWnEditor, R.string.XgramWnEditorText, null, true),
    new Entry(R.drawable.baseline_add_24, R.string.XgramWnPictures, R.string.XgramWnPicturesText, null, false),
    new Entry(R.drawable.baseline_layers_24, R.string.XgramWnFrosted, R.string.XgramWnFrostedText, "FrostedBars", true),
    new Entry(R.drawable.baseline_person_24, R.string.XgramWnShapes, R.string.XgramWnShapesText, "x:look/avatarShape,AvatarCorners", false),
    new Entry(R.drawable.baseline_drag_handle_24, R.string.XgramWnMenus, R.string.XgramWnMenusText, "MessageMenu", false),
    new Entry(R.drawable.baseline_gesture_24, R.string.XgramWnHold, R.string.XgramWnHoldText, null, false),
    new Entry(R.drawable.baseline_poll_24, R.string.XgramWnAttach, R.string.XgramWnAttachText, "AttachTabs", false),
    new Entry(R.drawable.baseline_article_24, R.string.XgramWnFeed, R.string.XgramWnFeedText, "@FEED", false),
    new Entry(R.drawable.baseline_forum_24, R.string.XgramWnTopics, R.string.XgramWnTopicsText, null, false),
    new Entry(R.drawable.baseline_archive_24, R.string.XgramWnSwipe, R.string.XgramWnSwipeText, "ChatSwipe", false),
    new Entry(R.drawable.baseline_sync_24, R.string.XgramWnLoading, R.string.XgramWnLoadingText, "LoadingShapes", true),
    new Entry(R.drawable.deproko_baseline_stickers_24, R.string.XgramWnStickers, R.string.XgramWnStickersText, "stickers/noPack", false),
    new Entry(R.drawable.baseline_explore_24, R.string.XgramWnGuide, R.string.XgramWnGuideText, "@GUIDE", false),
    new Entry(R.drawable.baseline_image_24, R.string.XgramWnPreviews, R.string.XgramWnPreviewsText, "ChatListThumbs", false),
    new Entry(R.drawable.baseline_emoticon_outline_24, R.string.XgramWnFace, R.string.XgramWnFaceText, "stickers/myPacks", false),
    new Entry(R.drawable.baseline_grid_view_24, R.string.XgramWnGrid, R.string.XgramWnGridText, null, false),
    new Entry(R.drawable.baseline_music_note_24, R.string.XgramWnSing, R.string.XgramWnSingText, null, false),
    new Entry(R.drawable.baseline_videocam_24, R.string.XgramWnFrame, R.string.XgramWnFrameText, null, false),
    new Entry(R.drawable.baseline_keyboard_24, R.string.XgramWnQuick, R.string.XgramWnQuickText, "@QUICK_RESULTS", false),
    new Entry(R.drawable.baseline_link_24, R.string.XgramWnLinks, R.string.XgramWnLinksText, null, false)
  };

  /** This Stable's news; what only Expressive design has is left out with the classic one. */
  public static List<Entry> now () {
    final List<Entry> result = shown(NEXT);
    result.addAll(shown(NOW));
    return result;
  }

  public static List<Entry> before () {
    return shown(BEFORE);
  }

  private static List<Entry> shown (Entry[] entries) {
    final boolean expressive = XgramExpressive.isEnabled();
    final List<Entry> result = new ArrayList<>(entries.length);
    for (Entry entry : entries) {
      if ((expressive || !entry.expressiveOnly) && (entry.title != R.string.XgramLiveUpdatesWn || com.fahadali.xgram.push.XgramLiveUpdates.isAvailable())) {
        result.add(entry);
      }
    }
    return result;
  }
}
