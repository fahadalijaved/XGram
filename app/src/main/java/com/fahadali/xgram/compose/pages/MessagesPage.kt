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
package com.fahadali.xgram.compose.pages

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramSettingsLinks
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.chats.XgramDoubleTapReaction
import com.fahadali.xgram.chats.XgramForwardOptions
import com.fahadali.xgram.chats.XgramInlineVideo
import com.fahadali.xgram.chats.XgramSwipeActions
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.GroupScope
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

/**
 * Chats and messages: what happens inside a chat. Its own pages first (Message box and sending; Telegram X's Media, links
 * and camera; its Stickers and emoji; Voice to text), then the menus, gestures, forwarding and deleting, groups and
 * channels, profiles and Telegram's AI tools. The same rows as the classic page.
 */
@Composable
fun MessagesPage() {
  val host = LocalXgramHost.current
  // Double tap reaction: its row names this account's default reaction, read again once that reaction is loaded
  // (checked after every change and focus, so a reaction picked in the grid or on another device is loaded too)
  DisposableEffect(host.tdlib, host.version) {
    var active = true
    XgramDoubleTapReaction.load(host.tdlib) {
      if (active) {
        host.changed()
      }
    }
    onDispose { active = false }
  }
  SettingsPage(title = str(R.string.XgramMessages)) {
    val settings = XgramSettings.instance()
    // Worked out once per build of the page, not while rows are drawn.
    val hidden = XgramComposeBridge.messageMenuHiddenCount()

    group {
      link(R.id.btn_xgramMessageBox, s(R.string.XgramMessageBoxPage), s(R.string.XgramMessageBoxPageSub), icon = R.drawable.deproko_baseline_send_24) {
        host.openPage(XgramPage.MESSAGE_BOX)
      }
      link(R.id.btn_xgramLinkChatOptions, s(R.string.XgramChatOptions), s(R.string.XgramChatOptionsSub), icon = R.drawable.baseline_image_24) {
        XgramSettingsLinks.open(host.controller, R.id.btn_xgramLinkChatOptions)
      }
      // Telegram X's Stickers and emoji page needs the Settings page under it
      if (XgramSettingsLinks.findSettings(host.controller) != null) {
        link(
          R.id.btn_xgramLinkStickers, XgramR5Lists.label(R.string.StickersAndEmoji), s(R.string.XgramStickersEmojiSub),
          icon = R.drawable.deproko_baseline_stickers_filled_24
        ) {
          XgramSettingsLinks.open(host.controller, R.id.btn_xgramLinkStickers)
        }
      }
      // Voice to text: which engine turns voice messages into text (Telegram, the phone, Gemini with your key)
      value(R.id.btn_xgramSpeech, s(R.string.XgramSpeechTitle), speechEngineName(settings.speechEngine()), icon = R.drawable.baseline_mic_24) {
        host.openPage(XgramPage.VOICE_TO_TEXT)
      }
    }

    // No header over this group: the rows say what they are.
    group {
      value(
        R.id.btn_xgramMessageMenu, s(R.string.XgramMessageMenu),
        if (hidden > 0) {
          s(R.string.XgramHiddenCount, hidden)
        } else {
          s(if (XgramReorder.hasOrder(XgramReorder.MESSAGE_MENU)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
        }
      ) {
        host.openPage(XgramPage.MESSAGE_MENU)
      }
      // The chat's ⋮ menu, trimmed the same way
      val chatMenuHidden = com.fahadali.xgram.chats.XgramChatMenu.hiddenCount()
      value(
        R.id.btn_xgramChatMenu, s(R.string.XgramChatMenu),
        if (chatMenuHidden > 0) {
          s(R.string.XgramHiddenCount, chatMenuHidden)
        } else {
          s(if (XgramReorder.hasOrder(XgramReorder.CHAT_MENU)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
        }
      ) {
        host.openPage(XgramPage.CHAT_MENU)
      }
      // Next to ⋮, in private chats
      switch(R.id.btn_xgramChatCallButtons, s(R.string.XgramChatCallButtons), s(R.string.XgramChatCallButtonsSub), checked = settings.chatCallButtons()) {
        settings.setChatCallButtons(it)
      }
    }

    header(R.string.XgramHeaderGestures)
    group {
      swipe(host, settings, R.id.btn_xgramSwipeLeft, R.string.XgramSwipeLeft, toRight = false)
      swipe(host, settings, R.id.btn_xgramSwipeRight, R.string.XgramSwipeRight, toRight = true)
    }
    description(R.string.XgramSwipeInfo)
    group {
      // Double tap on a message: one action for received messages, one for your own (Edit only there); with one set,
      // a single tap opens the menu a moment later
      doubleTap(host, settings, R.id.btn_xgramDoubleTapReact, R.string.XgramDoubleTapReceived, own = false)
      doubleTap(host, settings, R.id.btn_xgramDoubleTapOwn, R.string.XgramDoubleTapOwn, own = true)
      // Double tap reaction: the account's default reaction (TdApi.SetDefaultReactionType), picked in Telegram X's
      // reaction grid (one choice); what a double tap sends first
      value(
        R.id.btn_xgramDoubleTapReaction, s(R.string.XgramDoubleTapReaction), XgramDoubleTapReaction.rowValue(host.tdlib),
        enabled = settings.doubleTapReacts()
      ) {
        host.open(XgramDoubleTapReaction.newPicker(host.activity, host.tdlib))
      }
      // Select text without the menu: a long press on text that moves selects (XgramTextSelection)
      switch(R.id.btn_xgramTextSelectDrag, s(R.string.XgramSelTextDrag), s(R.string.XgramSelTextDragSub), checked = settings.textSelectDrag()) {
        settings.setTextSelectDrag(it)
      }
      switch(R.id.btn_xgramTapTimeDetails, s(R.string.XgramTapTimeDetails), s(R.string.XgramTapTimeDetailsSub), checked = settings.tapTimeForDetails()) {
        settings.setTapTimeForDetails(it)
      }
    }

    header(R.string.XgramHeaderForwardDelete)
    group {
      // Sender in forwards: whether the forward sheet starts with Show sender or Hide sender, or as the last forward did
      val forwardSender = settings.forwardSender()
      value(R.id.btn_xgramForwardSender, s(R.string.XgramFwdSetting), XgramForwardOptions.defaultName(forwardSender)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramFwdSetting),
            info = s(R.string.XgramFwdSettingInfo),
            options = XgramForwardOptions.DEFAULTS.map { XgramForwardOptions.defaultName(it) to it },
            selected = forwardSender
          ) { picked ->
            settings.setForwardSender(picked)
          }
        )
      }
      switch(
        R.id.btn_xgramDeleteForEveryone, s(R.string.XgramDeleteForEveryone), s(R.string.XgramCheckedByDefault),
        checked = settings.deleteForEveryoneByDefault()
      ) {
        settings.setDeleteForEveryoneByDefault(it)
      }
    }

    // The page's media part: the photo editor and the camera have no settings of their own
    header(R.string.XgramHeaderVideos)
    group {
      switch(R.id.btn_xgramInlineVideo, s(R.string.XgramInlineVideo), s(R.string.XgramInlineVideoSub), checked = settings.inlineVideo()) {
        settings.setInlineVideo(it)
        // Open chats are rebuilt too: whether a video message gets the player is decided when the message is made.
        XgramInlineVideo.postSettingChanged()
      }
      buttons(
        R.id.btn_xgramInlineVideoStart, s(R.string.XgramInlineVideoStart),
        listOf(
          s(R.string.XgramInlineVideoStartAuto) to XgramSettings.INLINE_VIDEO_START_AUTO,
          s(R.string.XgramInlineVideoStartTap) to XgramSettings.INLINE_VIDEO_START_TAP
        ),
        selected = settings.inlineVideoStart(),
        enabled = XgramSettingDeps.inlineVideoStartEnabled() // only read for videos played in the message
      ) {
        settings.setInlineVideoStart(it)
      }
    }
    // What the rows do, or that Telegram X's Autoplay GIFs keeps videos from starting by themselves.
    description(XgramSettingDeps.inlineVideoInfo())
    group {
      switch(
        R.id.btn_xgramVideoAutoHide, s(R.string.XgramVideoAutoHide), s(R.string.XgramVideoAutoHideSub),
        checked = settings.videoAutoHide()
      ) {
        settings.setVideoAutoHide(it)
      }
      switch(R.id.btn_xgramSpoilerNoBlur, s(R.string.XgramSpoilerNoBlur), s(R.string.XgramSpoilerNoBlurSub), checked = settings.spoilerNoBlur()) {
        settings.setSpoilerNoBlur(it)
      }
    }
    description(R.string.XgramVideoAutoHideInfo)

    header(R.string.XgramHeaderMusic)
    group {
      switch(R.id.btn_xgramPlayerLyrics, s(R.string.XgramPlayerLyrics), s(R.string.XgramPlayerLyricsSub), checked = settings.playerLyrics()) {
        settings.setPlayerLyrics(it)
      }
    }
    description(R.string.XgramPlayerLyricsInfo)

    header(R.string.XgramHeaderLinks)
    group {
      switch(R.id.btn_xgramCleanLinks, s(R.string.XgramCleanLinks), s(R.string.XgramCleanLinksSub), checked = settings.cleanLinks()) {
        settings.setCleanLinks(it)
      }
      switch(R.id.btn_xgramFixLinkPreviews, s(R.string.XgramFixLinkPreviews), s(R.string.XgramFixLinkPreviewsSub), checked = settings.fixLinkPreviews()) {
        settings.setFixLinkPreviews(it)
      }
    }
    description(R.string.XgramFixLinkPreviewsInfo)

    header(R.string.XgramHeaderGroupsChannels)
    group {
      switch(
        R.id.btn_xgramR7ChannelReactions, s(R.string.XgramR7ChReactTitle), s(R.string.XgramR7ChReactSub),
        checked = settings.channelReactions()
      ) {
        // Open chats follow at once: MessagesController listens for the key.
        settings.setChannelReactions(it)
      }
    }
    description(R.string.XgramR7ChReactInfo)

    group {
      switch(R.id.btn_xgramChannelForwardButton, s(R.string.XgramChannelForwardButton), s(R.string.XgramChannelForwardButtonSub), checked = settings.channelForwardButton()) {
        settings.setChannelForwardButton(it)
      }
      switch(R.id.btn_xgramPullToNext, s(R.string.XgramPullToNext), s(R.string.XgramPullToNextSub), checked = settings.pullToNext()) {
        settings.setPullToNext(it)
      }
      // Join requests: the add button asks first, until "Approve, and don't ask again" is picked once
      switch(R.id.btn_xgramApproveAlways, s(R.string.XgramJoinRequestConfirm), s(R.string.XgramJoinRequestConfirmInfo), checked = !settings.joinRequestApproveDirectly()) {
        settings.setJoinRequestApproveDirectly(!it)
      }
    }

    header(R.string.XgramHeaderProfiles)
    group {
      switch(R.id.btn_xgramShowPeerIds, s(R.string.XgramShowPeerIds), s(R.string.XgramShowPeerIdsSub), checked = settings.showPeerIds()) {
        settings.setShowPeerIds(it)
      }
      // The shared media tab a profile opens on; a profile without it opens its first tab
      val profileTab = settings.profileTab()
      value(R.id.btn_xgramProfileTab, s(R.string.XgramProfileTab), s(XgramSettingDeps.profileTabName(profileTab))) {
        val choices = XgramSettingDeps.PROFILE_TAB_CHOICES.toList()
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramProfileTab),
            info = s(R.string.XgramProfileTabInfo),
            options = choices.map { s(XgramSettingDeps.profileTabName(it)) to it },
            selected = profileTab
          ) { settings.setProfileTab(it) }
        )
      }
      // Telegram X's: photos and videos as two shared media tabs (it was on Media, links and camera)
      switch(R.id.btn_separateMedia, XgramR5Lists.label(R.string.SeparateMediaTab), checked = Settings.instance().needSeparateMediaTab()) {
        Settings.instance().setNeedSeparateMediaTab(it)
      }
    }

    header(R.string.XgramHeaderTelegramAi)
    group {
      switch(R.id.btn_xgramAiTools, s(R.string.XgramAiTools), s(R.string.XgramAiToolsSub), checked = settings.aiTools()) {
        settings.setAiTools(it)
      }
    }
    description(R.string.XgramAiToolsInfo)
  }
}

/** Double tap on a received message or on your own: the action it takes, picked in a sheet. */
private fun GroupScope.doubleTap(host: XgramComposeHost, settings: XgramSettings, id: Int, @StringRes title: Int, own: Boolean) {
  val current = settings.doubleTapAction(own)
  val actions = if (own) XgramSwipeActions.DOUBLE_TAP_OWN else XgramSwipeActions.DOUBLE_TAP_RECEIVED
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = actions.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        settings.setDoubleTapAction(own, action)
      }
    )
  }
}

/** Swipe left or right: the action a swipe on a message takes, picked in a sheet. */
private fun GroupScope.swipe(host: XgramComposeHost, settings: XgramSettings, id: Int, @StringRes title: Int, toRight: Boolean) {
  val current = settings.swipeAction(toRight)
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = XgramSwipeActions.ACTIONS.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        settings.setSwipeAction(toRight, action)
      }
    )
  }
}
