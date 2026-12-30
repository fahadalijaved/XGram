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

import androidx.compose.runtime.Composable
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.ghost.XgramGhost
import com.fahadali.xgram.XgramDrawerItemsController
import com.fahadali.xgram.compose.ChoiceSpec
import org.thunderdog.challegram.R

/**
 * Ghost mode (Privacy and Security's row, the main screen's ghost button, the side menu switch and the Quick Settings tile
 * open this page): the master switch, then its parts: reading, typing, online status and sending. Protected chats and this
 * device's own privacy are on Privacy and Security › This device (SettingsPrivacyController), hidden people on Filters.
 */
@Composable
fun PrivacyPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramGhostMode), pinnedHeight = GHOST_PREVIEW, pinned = { GhostPreview() }) {
    val settings = XgramSettings.instance()

    // No header: the switch is called Ghost mode already.
    group {
      mainSwitch(
        R.id.btn_xgramGhostMode, s(R.string.XgramGhostModeToggle), s(R.string.XgramGhostModeSub), R.drawable.baseline_ghost_24,
        checked = settings.isGhostModeEnabled()
      ) {
        ghost(settings) { settings.setGhostModeEnabled(it) }
      }
    }
    description(R.string.XgramGhostModeInfo)

    // The button across from the photo (XgramGhostToggle), the switch in the list, or neither
    group {
      val place = XgramDrawerItemsController.ghostPlace()
      value(R.id.btn_xgramGhostTop, s(R.string.XgramGhostPlace), s(XgramDrawerItemsController.GHOST_PLACES[place])) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramGhostPlace),
            options = XgramDrawerItemsController.GHOST_PLACES.mapIndexed { index, name -> s(name) to index },
            selected = place,
            subtitles = listOf(s(R.string.XgramGhostTopSub), null, null)
          ) { XgramDrawerItemsController.setGhostPlace(host.activity, it) }
        )
      }
    }

    // Per account (AyuGram): with several accounts, ghost mode can be off for this one
    if (XgramGhost.hasSeveralAccounts()) {
      group {
        switch(
          R.id.btn_xgramGhostThisAccount, s(R.string.XgramGhostThisAccount),
          s(R.string.XgramGhostThisAccountSub, host.tdlib.accountName()),
          checked = XgramGhost.isOnFor(host.tdlib.id())
        ) {
          XgramGhost.setOnFor(host.tdlib.id(), it)
        }
      }
    }

    header(R.string.XgramHeaderReading)
    group {
      switch(R.id.btn_xgramGhostDontRead, s(R.string.XgramGhostDontRead), s(R.string.XgramGhostDontReadSub), checked = settings.ghostDontRead()) {
        ghost(settings) { settings.setGhostDontRead(it) }
      }
      val readReason = XgramSettingDeps.ghostReadReason()
      switch(
        R.id.btn_xgramGhostReadOnSend, s(R.string.XgramGhostReadOnSend), s(if (readReason != 0) readReason else R.string.XgramGhostReadOnSendSub),
        checked = settings.ghostReadOnSend(), enabled = readReason == 0
      ) {
        ghost(settings) { settings.setGhostReadOnSend(it) }
      }
      switch(
        R.id.btn_xgramGhostLocalRead, s(R.string.XgramGhostLocalRead), s(if (readReason != 0) readReason else R.string.XgramGhostLocalReadSub),
        checked = settings.ghostLocalRead(), enabled = readReason == 0
      ) {
        ghost(settings) { settings.setGhostLocalRead(it) }
      }
      switch(R.id.btn_xgramGhostDontReadStories, s(R.string.XgramGhostDontReadStories), s(R.string.XgramGhostDontReadStoriesSub), checked = settings.ghostDontReadStories()) {
        ghost(settings) { settings.setGhostDontReadStories(it) }
      }
      val askReason = XgramSettingDeps.ghostAskStoriesReason()
      switch(
        R.id.btn_xgramGhostAskStories, s(R.string.XgramGhostAskStories), s(if (askReason != 0) askReason else R.string.XgramGhostAskStoriesSub),
        checked = settings.ghostAskStories(), enabled = askReason == 0
      ) {
        settings.setGhostAskStories(it)
      }
    }

    header(R.string.XgramHeaderTyping)
    group {
      switch(R.id.btn_xgramGhostDontType, s(R.string.XgramGhostDontType), s(R.string.XgramGhostDontTypeSub), checked = settings.ghostDontType()) {
        ghost(settings) { settings.setGhostDontType(it) }
      }
      val stickersReason = XgramSettingDeps.ghostTypingForStickersReason()
      switch(
        R.id.btn_xgramGhostTypingForStickers, s(R.string.XgramGhostTypingForStickers), s(if (stickersReason != 0) stickersReason else R.string.XgramGhostTypingForStickersSub),
        checked = settings.ghostTypingForStickers(), enabled = stickersReason == 0
      ) {
        ghost(settings) { settings.setGhostTypingForStickers(it) }
      }
    }

    header(R.string.XgramHeaderOnlineStatus)
    group {
      switch(R.id.btn_xgramGhostOffline, s(R.string.XgramGhostOffline), s(R.string.XgramGhostOfflineSub), checked = settings.ghostOffline()) {
        ghost(settings) { settings.setGhostOffline(it) }
      }
      val scheduleReason = XgramSettingDeps.ghostScheduleSendReason()
      switch(
        R.id.btn_xgramGhostScheduleSend, s(R.string.XgramGhostScheduleSend), s(if (scheduleReason != 0) scheduleReason else R.string.XgramGhostScheduleSendSub),
        checked = settings.ghostScheduleSend(), enabled = scheduleReason == 0
      ) {
        ghost(settings) { settings.setGhostScheduleSend(it) }
      }
    }

    header(R.string.XgramHeaderSending)
    group {
      // Only while not reading, not typing or offline is on.
      val silentReason = XgramSettingDeps.ghostSilentReason()
      switch(
        R.id.btn_xgramGhostSilent, s(R.string.XgramGhostSilent),
        s(if (silentReason != 0) silentReason else R.string.XgramGhostSilentSub),
        checked = settings.ghostSilent(), enabled = silentReason == 0
      ) {
        ghost(settings) { settings.setGhostSilent(it) }
      }
    }

    description(R.string.XgramPrivacyInfo)
  }
}

/** A ghost mode setter: going offline or online is sent right away, as on the classic page. */
private inline fun ghost(settings: XgramSettings, change: () -> Unit) {
  val wasOffline = settings.ghostOffline()
  change()
  if (wasOffline != settings.ghostOffline()) {
    XgramGhost.applyOnlineState()
  }
}
