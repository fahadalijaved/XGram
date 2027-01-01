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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.pages

import com.fahadali.xgram.widget.XgramWidgets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramChatListViewCard
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.chats.XgramChatListMode
import com.fahadali.xgram.chats.XgramChatLongPress
import com.fahadali.xgram.chats.XgramChatSwipe
import com.fahadali.xgram.chats.XgramCommunities
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.LocalXgramHighlight
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.layout.XgramListTitle
import com.fahadali.xgram.layout.XgramNavToolbar
import org.thunderdog.challegram.R
import org.thunderdog.challegram.telegram.TdlibSettingsManager
import org.thunderdog.challegram.unsorted.Settings

/**
 * Chat list: the view (lines, bigger text, stories, Premium statuses, one row per community), getting around (the bars,
 * the side menu, the header's buttons, the new chat button), the archive and its settings, chat previews, what a long
 * press on a chat does and the order of its actions. Chat folders is a main Settings row of its own.
 */
@Composable
fun ChatListPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramChatList), pinnedHeight = CHAT_LIST_PREVIEW, pinned = { ChatListPreview() }) {
    val settings = XgramSettings.instance()
    val expressive = XgramExpressive.isEnabled()

    // View: how the list looks. One line, two lines or three lines: the tiles pick it at once, the chat list springs to
    // it (the card has no title of its own), then what the rows show.
    header(R.string.XgramHeaderView)
    group {
      custom(CHAT_LIST_VIEW_KEY, R.id.btn_xgramChatListView) { shapes ->
        ChatListViewCardRow(shapes)
      }
      val bigTextEnabled = XgramChatListMode.isBigTextEnabled()
      switch(
        R.id.btn_xgramChatListBigText, s(R.string.XgramChatListBigText),
        s(if (bigTextEnabled) R.string.XgramChatListBigTextSub else R.string.XgramChatListBigTextOff),
        checked = XgramChatListMode.isBigTextChecked(), enabled = bigTextEnabled
      ) {
        XgramChatListMode.setBigText(it)
      }
    }
    description(R.string.XgramChatListViewInfo)
    group {
      // Stories, like official Telegram: a ring around photos with new stories, a tap on the photo plays them
      switch(R.id.btn_xgramShowStories, s(R.string.XgramShowStories), s(R.string.XgramShowStoriesSub), checked = settings.showStories()) {
        settings.setShowStories(it)
      }
      switch(R.id.btn_xgramChatListThumbs, s(R.string.XgramChatListThumbs), s(R.string.XgramChatListThumbsSub), checked = settings.chatListThumbs()) {
        settings.setChatListThumbs(it)
      }
      switch(R.id.btn_xgramListLines, s(R.string.XgramListLines), s(R.string.XgramListLinesSub), checked = settings.listLines()) {
        settings.setListLines(it)
      }
      switch(R.id.btn_xgramHideListEmojiStatus, s(R.string.XgramHideListEmojiStatus), s(R.string.XgramHideListEmojiStatusSub), checked = settings.hideListEmojiStatus()) {
        settings.setHideListEmojiStatus(it)
      }
      switch(R.id.btn_xgramMergeCommunities, s(R.string.XgramMergeCommunities), s(R.string.XgramMergeCommunitiesSub), checked = settings.mergeCommunities()) {
        settings.setMergeCommunities(it)
        XgramCommunities.notifyAllAccounts() // the setting is shared by every account
      }
      // The badge of a group with topics: topics with something new, like official Telegram, or messages
      switch(R.id.btn_xgramForumTopicCount, s(R.string.XgramForumTopicCount), s(R.string.XgramForumTopicCountSub), checked = settings.forumTopicCount()) {
        settings.setForumTopicCount(it)
      }
    }
    // Chat folders is a row of the main Settings page: every folder setting is there

    // Getting around: the bars, the side menu, the buttons above the list and the new chat button
    header(R.string.XgramHeaderNavigation)
    group {
      // The floating navigation bar at the bottom of the chat list on narrow windows; with the rail on too (Appearance ›
      // Large screens and foldables), the rail shows on wide windows and the bar on narrow ones. Expressive design: the M3E
      // floating toolbar, whose page sets it up (its tabs, the photo, the colors); the same id, so settings search still
      // finds it
      if (expressive) {
        link(R.id.btn_xgramBottomNav, s(R.string.XgramBottomNavOption), subtitle = XgramNavToolbar.summary()) {
          host.openPage(XgramPage.NAV_BAR)
        }
      } else {
        // The classic look's bar: the same page, for its switch and its tabs
        link(R.id.btn_xgramBottomNav, s(R.string.XgramBottomNavOption), subtitle = s(if (settings.bottomNav()) R.string.XgramNavBarClassicOn else R.string.XgramBottomNavOptionSub)) {
          host.openPage(XgramPage.NAV_BAR)
        }
      }
      val hiddenItems = XgramComposeBridge.drawerHiddenCount()
      value(
        R.id.btn_xgramSideMenu, s(R.string.XgramSideMenu),
        if (hiddenItems > 0) s(R.string.XgramHiddenCount, hiddenItems) else s(R.string.XgramSideMenuSummary)
      ) {
        host.openPage(XgramPage.SIDE_MENU)
      }
      // The chat list's top row: the lock, ghost mode, Activity's bell and Search (the lock's and the bell's only switches)
      val hiddenButtons = com.fahadali.xgram.chats.XgramHeaderButtonsController.hiddenCount()
      value(
        R.id.btn_xgramHeaderButtons, s(R.string.XgramHeaderButtons),
        if (hiddenButtons > 0) s(R.string.XgramHiddenCount, hiddenButtons) else s(R.string.XgramAllShown)
      ) {
        host.openPage(XgramPage.HEADER_BUTTONS)
      }
      // At the top left: Chats, or who is signed in
      buttons(
        R.id.btn_xgramListTitle, s(R.string.XgramListTitle),
        XgramListTitle.MODES.map { s(XgramListTitle.nameOf(it)) to it },
        selected = settings.listTitle(),
        subtitle = s(R.string.XgramListTitleInfo)
      ) {
        settings.setListTitle(it)
      }
      // New chat button: at the side, with the navigation bar (only while the bar is on) or hidden
      val newChat = XgramSettingDeps.newChatButton()
      value(R.id.btn_xgramHideFab, s(R.string.XgramNavBarFab), s(XgramSettingDeps.newChatButtonName(newChat))) {
        val choices = XgramSettingDeps.newChatButtonChoices().toList()
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramNavBarFab),
            options = choices.map { s(XgramSettingDeps.newChatButtonName(it)) to it },
            selected = newChat,
            subtitles = choices.map { s(XgramSettingDeps.newChatButtonInfo(it)) }
          ) { mode ->
            XgramSettingDeps.setNewChatButton(mode)
            host.activity.xgramTwoPane()?.update() // where the button goes; Hide reaches the chat list by itself
          }
        )
      }
      // Only the status bar text reads it, and Expressive design shows the connection in the app instead: not shown then.
      if (XgramSettingDeps.connectionStatusPositionEnabled()) {
        switch(
          R.id.btn_xgramConnectionStatusStart, s(R.string.XgramConnectionStatusStart), s(R.string.XgramConnectionStatusStartSub),
          checked = settings.connectionStatusAtStart()
        ) {
          settings.setConnectionStatusAtStart(it)
        }
      }
    }
    group {
      // On the phone's home screen: unread or pinned chats
      link(R.id.btn_xgramWidgets, s(R.string.XgramWidgets), s(R.string.XgramWidgetsSub)) {
        XgramWidgets.add(host.controller)
      }
      // Groups and channels that went quiet, the longest silent first, to leave many at once
      link(R.id.btn_xgramInactive, s(R.string.XgramInactive), s(R.string.XgramInactiveSub)) {
        host.openPage(XgramPage.INACTIVE_CHATS)
      }
    }

    // Archive: where the archive sits and what stays in it (Telegram X's Archive settings, on Notifications before)
    header(R.string.XgramArchiveHeader)
    group {
      // Telegram X's Hide from Chat List (the archive row's menu), per account: hidden, a pull down on the chat list shows
      // it (Telegram's "Swipe down for archive", XgramArchivePull)
      val hideArchive = host.tdlib.settings().needHideArchive()
      buttons(
        R.id.btn_xgramArchiveMode, s(R.string.XgramArchiveMode),
        listOf(s(R.string.XgramArchivePinned) to false, s(R.string.XgramArchiveHidden) to true),
        selected = hideArchive,
        subtitle = s(if (hideArchive) R.string.XgramArchiveHiddenSub else R.string.XgramArchivePinnedSub)
      ) {
        host.tdlib.settings().setUserPreference(TdlibSettingsManager.PREFERENCE_HIDE_ARCHIVE, it)
      }
      link(R.id.btn_archiveSettings, XgramR5Lists.label(R.string.ArchiveSettings), s(R.string.ArchiveSettingsDesc)) {
        host.open(org.thunderdog.challegram.ui.SettingsArchiveChatListController(host.activity, host.tdlib))
      }
    }

    header(R.string.XgramChats)
    group {
      // Telegram X's (it was on Media, links and camera): previews in every list, and what the next row starts from
      switch(R.id.btn_useHoldToPreview, XgramR5Lists.label(R.string.HoldToPreview), s(R.string.XgramChatPreviewsSub), checked = Settings.instance().needPreviewChatOnHold()) {
        Settings.instance().setNeedPreviewChatsOnHold(it)
      }
      // With Chat previews off, the reason instead
      val longPressReason = XgramSettingDeps.chatLongPressReason()
      buttons(
        R.id.btn_xgramChatLongPress, s(R.string.XgramChatLongPress),
        listOf(
          s(R.string.XgramChatLongPressSelect) to XgramChatLongPress.MODE_SELECT,
          s(R.string.XgramChatLongPressPreview) to XgramChatLongPress.MODE_PREVIEW,
          s(R.string.XgramChatLongPressQuick) to XgramChatLongPress.MODE_QUICK,
          s(R.string.XgramChatLongPressCompact) to XgramChatLongPress.MODE_COMPACT
        ),
        selected = settings.chatLongPress(),
        enabled = longPressReason == 0,
        subtitle = if (longPressReason != 0) s(longPressReason) else null
      ) {
        settings.setChatLongPress(it)
      }
      val swipe = settings.chatSwipe()
      value(R.id.btn_xgramChatSwipe, s(R.string.XgramChatSwipe), XgramChatSwipe.name(swipe)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramChatSwipe),
            info = s(R.string.XgramChatSwipeInfo),
            options = XgramChatSwipe.ACTIONS.map { XgramChatSwipe.name(it) to it },
            selected = swipe
          ) { settings.setChatSwipe(it) }
        )
      }
      value(
        R.id.btn_xgramChatActionsOrder, s(R.string.XgramChatActionsOrder),
        s(if (XgramReorder.hasOrder(XgramReorder.CHAT_ACTIONS)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
      ) {
        host.openPage(XgramPage.CHAT_ACTIONS)
      }
      val rowMenuHidden = com.fahadali.xgram.chats.XgramListMenu.ROW.hiddenCount()
      value(
        R.id.btn_xgramRowMenu, s(com.fahadali.xgram.chats.XgramListMenu.ROW.title),
        if (rowMenuHidden > 0) {
          s(R.string.XgramHiddenCount, rowMenuHidden)
        } else {
          s(if (com.fahadali.xgram.chats.XgramListMenu.ROW.hasOrder()) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
        }
      ) {
        host.openPage(XgramPage.ROW_MENU)
      }
    }
  }
}

private const val CHAT_LIST_VIEW_KEY = "chatListView"

/**
 * The chat list view card (a native view, XgramChatListViewCard; Telegram X's Themes page has a row that opens this page)
 * in the group's shape, on the group's card color, pulsing to secondaryContainer when settings search points at it
 * (search knows the row by its id alone).
 */
@Composable
private fun ChatListViewCardRow(shapes: ListItemShapes) {
  val host = LocalXgramHost.current
  val cs = MaterialTheme.colorScheme
  val highlight = LocalXgramHighlight.current
  val p = if (highlight != null && highlight.matches(R.id.btn_xgramChatListView, null)) highlight.progress.value else 0f
  val container = if (p > 0f) lerp(cs.surfaceBright, cs.secondaryContainer, p) else cs.surfaceBright
  Box(Modifier.fillMaxWidth().clip(shapes.shape).background(container)) {
    AndroidView(
      factory = { context ->
        XgramChatListViewCard(context).also { card ->
          card.setListener { mode ->
            Settings.instance().setChatListMode(mode)
            host.changed() // the switch below follows
          }
        }
      },
      update = { card ->
        // Read: the card follows a change made elsewhere (the classic popup) and every theme or Pure black change
        host.version
        host.themeVersion
        host.isDark
        card.setMode(Settings.instance().chatListMode, true)
        card.invalidateTiles()
      },
      modifier = Modifier.fillMaxWidth()
    )
  }
}
