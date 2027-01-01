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

import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.telegram.ChatFolderStyle;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.unsorted.Settings;

/**
 * Settings that only do something while another setting allows it. Both settings UIs (the Compose pages and
 * XgramSettingsController) grey these rows out, still visible, and some give the reason under the title. Each rule
 * follows the code that reads the setting: a row is only locked where it provably has no effect.
 * Reasons are string ids, 0 when the row is usable.
 */
public final class XgramSettingDeps {
  private XgramSettingDeps () { }

  private static XgramSettings s () {
    return XgramSettings.instance();
  }

  // Appearance

  /**
   * Expressive design resolves Telegram X's colors to the Material You roles whatever theme is in use (Theme.getColor,
   * XgramM3Colors): Themes and the Material You switch change nothing then. The theme only decides day or night, which
   * Telegram X's night mode switches. Nothing is changed or saved: with Expressive design off both work as before.
   */
  public static boolean themesLocked () {
    return XgramExpressive.isEnabled();
  }

  // What is on the pages of Appearance, under their names there

  public static @StringRes int colorsNightInfo () {
    return XgramExpressive.isEnabled() ? R.string.XgramColorsNightSub : R.string.XgramColorsNightSubClassic;
  }

  public static @StringRes int textIconsInfo () {
    return XgramExpressive.isEnabled() ? R.string.XgramTextIconsSub : R.string.XgramTextIconsSubClassic;
  }

  public static @StringRes int menusBarsInfo () {
    return !XgramExpressive.isEnabled() ? R.string.XgramMenusBarsSubClassic : settingsHomeShown() ? R.string.XgramMenusBarsSub : R.string.XgramMenusBarsSubFrosted;
  }

  /** Whether the first page of Settings comes as a list or as cards: Expressive design's, with one Settings. */
  public static boolean settingsHomeShown () {
    return XgramExpressive.isEnabled() && !s().classicSettingsLayout();
  }

  /** Telegram X's auto night mode, as its Themes page names it. */
  public static @StringRes int autoNightModeName () {
    switch (Settings.instance().getNightMode()) {
      case Settings.NIGHT_MODE_SYSTEM:
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? R.string.AutoNightSystemQ : R.string.AutoNightSystem;
      case Settings.NIGHT_MODE_AUTO:
        return R.string.AutoNightAutomatic;
      case Settings.NIGHT_MODE_SCHEDULED:
        return R.string.AutoNightScheduled;
      case Settings.NIGHT_MODE_NONE:
      default:
        return R.string.AutoNightDisabled;
    }
  }

  /** The buttons at the top of a menu and what waits under More are what makes it short (XgramMessageMenu, XgramChatMenu). */
  public static @StringRes int shortMenusReason () {
    return s().shortMenus() ? 0 : R.string.XgramShortMenusNeeded;
  }

  /** Split evenly, Resize panes and Split panes at the fold only shape the two panes (XgramTwoPane.update). */
  public static boolean twoPaneOptionsEnabled () {
    return s().twoPaneLayout();
  }

  /** Split evenly sets the widths itself: no handle and no saved width (XgramTwoPane.canResize, computeLeftWidth). */
  public static boolean paneResizableEnabled () {
    return s().twoPaneLayout() && !s().paneSplitEvenly();
  }

  public static @StringRes int twoPaneOptionReason () {
    return s().twoPaneLayout() ? 0 : R.string.XgramNeedsTwoPane;
  }

  public static @StringRes int paneResizableReason () {
    if (!s().twoPaneLayout()) {
      return R.string.XgramNeedsTwoPane;
    }
    return s().paneSplitEvenly() ? R.string.XgramPaneResizableEven : 0;
  }

  /** The note under the pane switches: how to drag the handle, or why there is none while split evenly. */
  public static @StringRes int paneInfo () {
    return s().twoPaneLayout() && s().paneSplitEvenly() ? R.string.XgramPaneInfoEven : R.string.XgramPaneInfo;
  }

  // Chat list

  /**
   * The "All chats" label is the first folder tab's (MainController): no tabs while folders are hidden here, no All
   * chats tab while Hide All chats leaves it out, and Telegram X's icons-only folder style shows no label on any tab.
   */
  public static boolean allChatsLabelEnabled (Tdlib tdlib) {
    return allChatsLabelReason(tdlib) == 0;
  }

  /** Tabs as buttons does nothing while the folder tabs are hidden. */
  public static @StringRes int tabButtonsReason (Tdlib tdlib) {
    return s().hideFolders(tdlib.accountId()) ? R.string.XgramAllChatsLabelNoTabs : 0;
  }

  /** The name has the chat list's bar to itself and the folder tabs are in a row under it: not with the tabs at the bottom. */
  public static boolean tabsUnderName (Tdlib tdlib) {
    return s().listTitle() != com.fahadali.xgram.layout.XgramListTitle.CHATS && (s().bottomNav() || tdlib.settings().displayFoldersAtTop());
  }

  /** Tabs under the name is for the row they have there. */
  public static @StringRes int tabsPlaceReason (Tdlib tdlib) {
    return s().hideFolders(tdlib.accountId()) ? R.string.XgramAllChatsLabelNoTabs : tabsUnderName(tdlib) ? 0 : R.string.XgramTabsPlaceNoName;
  }

  /** Left (right in a language that is written from there) or Center. */
  public static @StringRes int tabsPlaceName (boolean isCentered) {
    return isCentered ? R.string.XgramEditorAlignCenter : org.thunderdog.challegram.core.Lang.rtl() ? R.string.XgramEditorAlignRight : R.string.XgramEditorAlignLeft;
  }

  public static @StringRes int allChatsLabelReason (Tdlib tdlib) {
    if (s().hideFolders(tdlib.accountId())) {
      return R.string.XgramAllChatsLabelNoTabs;
    }
    if (allChatsHidden(tdlib)) {
      return R.string.XgramAllChatsLabelHidden;
    }
    return tdlib.settings().chatFolderStyle() == ChatFolderStyle.ICON_ONLY ? R.string.XgramAllChatsLabelIcons : 0;
  }

  /**
   * Hide All chats leaves "All chats" out of the folder tabs (MainController.updatePagerSections) only while another
   * folder has a tab: without one All chats stays, as the only list.
   */
  public static boolean hideAllChatsEnabled (Tdlib tdlib) {
    return hideAllChatsReason(tdlib) == 0;
  }

  public static @StringRes int hideAllChatsReason (Tdlib tdlib) {
    if (s().hideFolders(tdlib.accountId())) {
      return R.string.XgramAllChatsLabelNoTabs;
    }
    return hasFolderTab(tdlib, tdlib.chatFolders()) ? 0 : R.string.XgramHideAllChatsNoFolder;
  }

  /** "All chats" has no tab now: Hide All chats is on and another folder has a tab. */
  public static boolean allChatsHidden (Tdlib tdlib) {
    return s().hideAllChats(tdlib.accountId()) && hideAllChatsEnabled(tdlib);
  }

  /**
   * One of these folders has a tab here: its eye in Chat folders isn't off (TdlibSettingsManager.isChatFolderEnabled).
   * Hide folder tabs is checked by the callers (MainController passes no folders then).
   */
  public static boolean hasFolderTab (Tdlib tdlib, @Nullable TdApi.ChatFolderInfo[] chatFolders) {
    if (chatFolders == null || !Settings.instance().chatFoldersEnabled()) {
      return false;
    }
    for (TdApi.ChatFolderInfo chatFolder : chatFolders) {
      if (tdlib.settings().isChatFolderEnabled(chatFolder.id)) {
        return true;
      }
    }
    return false;
  }

  // Default profile tab (Messages): the shared media tab a profile opens on (ProfileController#xgramApplyDefaultTab)

  public static final int[] PROFILE_TAB_CHOICES = {
    XgramSettings.PROFILE_TAB_FIRST, XgramSettings.PROFILE_TAB_MEDIA, XgramSettings.PROFILE_TAB_FILES,
    XgramSettings.PROFILE_TAB_LINKS, XgramSettings.PROFILE_TAB_MUSIC, XgramSettings.PROFILE_TAB_VOICE,
    XgramSettings.PROFILE_TAB_GIFS
  };

  public static @StringRes int profileTabName (int value) {
    switch (value) {
      case XgramSettings.PROFILE_TAB_MEDIA:
        return R.string.XgramProfileTabMedia;
      case XgramSettings.PROFILE_TAB_FILES:
        return R.string.XgramProfileTabFiles;
      case XgramSettings.PROFILE_TAB_LINKS:
        return R.string.XgramProfileTabLinks;
      case XgramSettings.PROFILE_TAB_MUSIC:
        return R.string.XgramProfileTabMusic;
      case XgramSettings.PROFILE_TAB_VOICE:
        return R.string.XgramProfileTabVoice;
      case XgramSettings.PROFILE_TAB_GIFS:
        return R.string.XgramProfileTabGifs;
      case XgramSettings.PROFILE_TAB_FIRST:
      default:
        return R.string.XgramProfileTabFirst;
    }
  }

  // Start folder (Chat list): the tab the chat list opens on at launch, per account (MainController#xgramStartFolder)

  /** Start folder needs folder tabs: Telegram X's chat folders on and not hidden here. 0 while it can be picked. */
  public static @StringRes int startFolderReason (Tdlib tdlib) {
    if (!Settings.instance().chatFoldersEnabled()) {
      return R.string.XgramStartFolderNoFolders;
    }
    if (s().hideFolders(tdlib.accountId())) {
      return R.string.XgramAllChatsLabelNoTabs;
    }
    return 0;
  }

  /**
   * The choices, in the tabs' order of kind: First tab, Last opened, All chats (while it has a tab), Archive (while it
   * has one) and each folder with a tab.
   */
  public static int[] startFolderChoices (Tdlib tdlib) {
    java.util.ArrayList<Integer> choices = new java.util.ArrayList<>();
    choices.add(XgramSettings.START_FOLDER_FIRST);
    choices.add(XgramSettings.START_FOLDER_LAST);
    if (!allChatsHidden(tdlib) && tdlib.settings().isChatListEnabled(tgx.td.ChatPosition.CHAT_LIST_MAIN)) {
      choices.add(XgramSettings.START_FOLDER_ALL);
    }
    if (tdlib.settings().isChatListEnabled(tgx.td.ChatPosition.CHAT_LIST_ARCHIVE)) {
      choices.add(XgramSettings.START_FOLDER_ARCHIVE);
    }
    TdApi.ChatFolderInfo[] chatFolders = tdlib.chatFolders();
    if (chatFolders != null) {
      for (TdApi.ChatFolderInfo chatFolder : chatFolders) {
        if (tdlib.settings().isChatFolderEnabled(chatFolder.id)) {
          choices.add(chatFolder.id);
        }
      }
    }
    int[] result = new int[choices.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = choices.get(i);
    }
    return result;
  }

  /** A choice's name: a folder's own name, or "Removed folder" once it's gone (the first tab opens then). */
  public static String startFolderName (Tdlib tdlib, int value) {
    switch (value) {
      case XgramSettings.START_FOLDER_FIRST:
        return org.thunderdog.challegram.core.Lang.getString(R.string.XgramStartFolderFirst);
      case XgramSettings.START_FOLDER_LAST:
        return org.thunderdog.challegram.core.Lang.getString(R.string.XgramStartFolderLast);
      case XgramSettings.START_FOLDER_ALL:
        return org.thunderdog.challegram.core.Lang.getString(R.string.XgramStartFolderAll);
      case XgramSettings.START_FOLDER_ARCHIVE:
        return org.thunderdog.challegram.core.Lang.getString(R.string.XgramStartFolderArchive);
    }
    TdApi.ChatFolderInfo info = tdlib.chatFolderInfo(value);
    return info != null && info.name != null && info.name.text != null ? info.name.text.text : org.thunderdog.challegram.core.Lang.getString(R.string.XgramStartFolderGone);
  }

  /**
   * Status on the left only places the connection text over the status bar (NetworkStatusBarView), which Expressive
   * design does not create (BaseActivity): the connection shows in the app then (XgramConnection). The choice is kept.
   */
  public static boolean connectionStatusPositionEnabled () {
    return !XgramExpressive.isEnabled();
  }

  public static @StringRes int connectionStatusPositionReason () {
    return connectionStatusPositionEnabled() ? 0 : R.string.XgramConnectionStatusExpressive;
  }

  /**
   * Every Long press on a chat choice starts from Telegram X's force touch, which only reaches a chat while its Chat
   * previews, the row above, is on (BaseView.needForceTouch): with it off, a long press does neither. Chat previews also
   * covers the other lists (calls, members, comments), so it is a switch of its own.
   */
  public static boolean chatLongPressEnabled () {
    return Settings.instance().needPreviewChatOnHold();
  }

  public static @StringRes int chatLongPressReason () {
    return chatLongPressEnabled() ? 0 : R.string.XgramChatLongPressNeedsPreviews;
  }

  /**
   * New chat button (Chat list › Navigation): one choice over two settings, Hide (KEY_HIDE_FAB) and where it goes
   * (KEY_NAV_FAB). With the navigation bar is Expressive design's floating bar only (MainController.xgramFabAtSide),
   * so it is offered and shown only while that bar is on; otherwise the button is at the side.
   */
  public static final int NEW_CHAT_SIDE = 0, NEW_CHAT_WITH_BAR = 1, NEW_CHAT_HIDDEN = 2;

  public static boolean newChatWithBarAvailable () {
    return XgramExpressive.isEnabled() && s().bottomNav();
  }

  public static int newChatButton () {
    if (s().hideFab()) {
      return NEW_CHAT_HIDDEN;
    }
    return newChatWithBarAvailable() && s().navFab() == XgramSettings.NAV_FAB_WITH_BAR ? NEW_CHAT_WITH_BAR : NEW_CHAT_SIDE;
  }

  /** The choices the row offers now, in order. */
  public static int[] newChatButtonChoices () {
    return newChatWithBarAvailable() ? new int[] {NEW_CHAT_SIDE, NEW_CHAT_WITH_BAR, NEW_CHAT_HIDDEN} : new int[] {NEW_CHAT_SIDE, NEW_CHAT_HIDDEN};
  }

  /** Hidden keeps where the button goes, for when it is shown again. */
  public static void setNewChatButton (int mode) {
    s().setHideFab(mode == NEW_CHAT_HIDDEN);
    if (mode != NEW_CHAT_HIDDEN) {
      s().setNavFab(mode == NEW_CHAT_WITH_BAR ? XgramSettings.NAV_FAB_WITH_BAR : XgramSettings.NAV_FAB_SIDE);
    }
  }

  public static @StringRes int newChatButtonName (int mode) {
    switch (mode) {
      case NEW_CHAT_WITH_BAR: return R.string.XgramNavBarFabWithBar;
      case NEW_CHAT_HIDDEN: return R.string.XgramNavBarFabHidden;
      case NEW_CHAT_SIDE:
      default: return R.string.XgramNavBarFabSide;
    }
  }

  /** The line under a choice: what it does (At the side mentions the bar only while there is one). */
  public static @StringRes int newChatButtonInfo (int mode) {
    switch (mode) {
      case NEW_CHAT_WITH_BAR: return R.string.XgramNavBarFabWithBarSub;
      case NEW_CHAT_HIDDEN: return R.string.XgramNavBarFabHiddenSub;
      case NEW_CHAT_SIDE:
      default: return newChatWithBarAvailable() ? R.string.XgramNavBarFabSideSub : R.string.XgramNewChatSideSub;
    }
  }

  /** Activity's other rows only do something while Activity is on (com.fahadali.xgram.activity.XgramActivity.isOn). */
  public static boolean activityOptionsEnabled () {
    return s().activityOn();
  }

  public static @StringRes int activityOptionsReason () {
    return activityOptionsEnabled() ? 0 : R.string.XgramActivityNeedsOn;
  }

  // Messages

  /** Which calls ring matters only in quiet hours. */
  public static @StringRes int quietReason () {
    return s().quietHours() ? 0 : R.string.XgramQuietNeedOn;
  }

  /** Keyword alerts' own choices need the alerts on. */
  public static @StringRes int keywordReason () {
    return s().keywordAlerts() ? 0 : R.string.XgramKeywordsNeedOn;
  }

  /** XDrive's own choices need XDrive on. */
  public static @StringRes int xdriveReason () {
    return s().xdrive() ? 0 : R.string.XgramXDriveNeedsOn;
  }

  /** Start playing is only read for videos played in the message (XgramInlineVideo). */
  public static boolean inlineVideoStartEnabled () {
    return s().inlineVideo();
  }

  /**
   * Starting automatically also needs Telegram X's Autoplay GIFs (XgramInlineVideo.autoplay): with it off, videos
   * don't start by themselves and a tap opens them in the media viewer (On tap plays them here). Nothing is changed or
   * saved.
   */
  public static boolean inlineVideoAutoplayBlocked () {
    XgramSettings settings = s();
    return settings.inlineVideo() && settings.inlineVideoStart() == XgramSettings.INLINE_VIDEO_START_AUTO && !Settings.instance().needAutoplayGIFs();
  }

  /** The note under the video rows: what they do, or that Autoplay GIFs keeps videos from starting by themselves. */
  public static @StringRes int inlineVideoInfo () {
    return inlineVideoAutoplayBlocked() ? R.string.XgramInlineVideoInfoNoAutoplay : R.string.XgramInlineVideoInfo;
  }

  /** Tap to record changes the voice and video button, which Message box buttons can hide (MessagesController). */
  public static boolean tapToRecordEnabled () {
    return !s().inputButtonHidden(XgramSettings.INPUT_BUTTON_VOICE);
  }

  public static @StringRes int tapToRecordReason () {
    return tapToRecordEnabled() ? 0 : R.string.XgramTapToRecordNoButton;
  }

  /** Delay voice and video messages is only read while Undo send is on (XgramUndoSend.mayHoldNotes). */
  public static boolean undoSendVoiceEnabled () {
    return s().undoSendSeconds() > 0;
  }

  public static @StringRes int undoSendVoiceReason () {
    return undoSendVoiceEnabled() ? 0 : R.string.XgramUndoSendOffReason;
  }

  /** The other Undo send switches (faded bubbles in the chat, only the newest waits) are only read while it is on. */
  public static boolean undoSendOptionsEnabled () {
    return undoSendVoiceEnabled();
  }

  public static @StringRes int undoSendOptionsReason () {
    return undoSendVoiceReason();
  }

  /**
   * Message menu options that XGram only adds while another setting is on (XgramMessageActions): Summarize needs
   * Telegram AI tools, Edit history needs Save edit history. Their switches change nothing until then.
   */
  public static boolean messageMenuOptionEnabled (String key) {
    return messageMenuOptionReason(key) == 0;
  }

  public static @StringRes int messageMenuOptionReason (String key) {
    if ("summarize".equals(key)) {
      return s().aiTools() ? 0 : R.string.XgramNeedsAiTools;
    }
    if ("edit_history".equals(key)) {
      return s().historySaveEdits() ? 0 : R.string.XgramNeedsSaveEdits;
    }
    return 0;
  }

  /** Double tap reaction: used while a double tap reacts, on received messages or your own. */
  public static @StringRes int doubleTapReactionReason () {
    return s().doubleTapReacts() ? 0 : R.string.XgramDoubleTapReactionOff;
  }

  // Translation

  /** Only a third-party service can fail over to Telegram (XgramTranslator). */
  public static @StringRes int translateFallbackReason () {
    return com.fahadali.xgram.translate.XgramTranslator.isThirdParty(s().translateProvider()) ? 0 : R.string.XgramTrFallbackTelegram;
  }

  // Privacy

  /** The value of the rows that open Ghost mode: what it hides now ("On · reading, stories"), or what the page has. */
  public static String ghostSummary () {
    final XgramSettings settings = s();
    final boolean[] on = {settings.ghostDontRead(), settings.ghostDontReadStories(), settings.ghostDontType(), settings.ghostOffline()};
    final int[] names = {R.string.XgramGhostSummaryReading, R.string.XgramGhostSummaryStories, R.string.XgramGhostSummaryTyping, R.string.XgramGhostSummaryOnline};
    StringBuilder parts = new StringBuilder();
    for (int i = 0; i < on.length; i++) {
      if (on[i]) {
        if (parts.length() > 0) {
          parts.append(", ");
        }
        parts.append(org.thunderdog.challegram.core.Lang.getString(names[i]));
      }
    }
    return parts.length() > 0 ? org.thunderdog.challegram.core.Lang.getString(R.string.XgramGhostSummaryOn, parts.toString()) :
      org.thunderdog.challegram.core.Lang.getString(R.string.XgramPrivacySummary);
  }

  /** Mark read when sending and Clear unread locally: only while messages aren't read (Hide read status). */
  public static @StringRes int ghostReadReason () {
    return s().ghostDontRead() ? 0 : R.string.XgramNeedsGhostDontRead;
  }

  /** Ask before viewing stories: with Don't mark stories as seen on there is nothing to ask. */
  public static @StringRes int ghostAskStoriesReason () {
    return s().ghostDontReadStories() ? R.string.XgramGhostAskStoriesOff : 0;
  }

  /** Typing for stickers: with Hide typing on nothing is sent. */
  public static @StringRes int ghostTypingForStickersReason () {
    return s().ghostDontType() ? R.string.XgramGhostTypingForStickersOff : 0;
  }

  /** Send as scheduled: only while offline (Hide online status). */
  public static @StringRes int ghostScheduleSendReason () {
    return s().ghostOffline() ? 0 : R.string.XgramNeedsGhostOffline;
  }

  /** Send silently only applies while not reading, not typing or offline is on (XgramSettings.applyGhostSend). */
  public static boolean ghostSilentEnabled () {
    XgramSettings settings = s();
    return settings.ghostDontRead() || settings.ghostDontType() || settings.ghostOffline();
  }

  public static @StringRes int ghostSilentReason () {
    return ghostSilentEnabled() ? 0 : R.string.XgramGhostSilentOff;
  }

  // History

  /** Deleted messages only stay in chats while they are saved (XgramDeleted.keepInChat, merge): nothing to color. */
  public static boolean historyRedDeletedEnabled () {
    return s().historySaveDeleted();
  }

  public static @StringRes int historyRedDeletedReason () {
    return historyRedDeletedEnabled() ? 0 : R.string.XgramNeedsSaveDeleted;
  }

  // Network

  /** The strength is only read while boost is on (XgramDownloadBoost.level). It is kept for when it is. */
  public static boolean downloadBoostLevelEnabled () {
    return s().downloadBoost();
  }

  /** The rules turn a proxy off and back on (XgramProxyRules.apply): without one they do nothing. */
  public static boolean proxyRulesEnabled () {
    return Settings.instance().hasProxyConfiguration();
  }

  /** The note under the proxy rules: what they do, or that there is no proxy for them yet. */
  public static @StringRes int proxyRulesInfo () {
    return proxyRulesEnabled() ? R.string.XgramProxyRulesInfo : R.string.XgramProxyRulesNoProxy;
  }
}
