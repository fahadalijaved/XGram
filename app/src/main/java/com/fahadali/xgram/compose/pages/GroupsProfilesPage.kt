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
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

/** Chats and messages > Groups, channels and profiles, under a channel's post and a profile. */
@Composable
fun GroupsProfilesPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramGroupsProfiles), pinnedHeight = GROUPS_PROFILES_PREVIEW, pinned = { GroupsProfilesPreview() }) {
    val settings = XgramSettings.instance()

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
      // How many have read your own messages in a small group, beside the time
      switch(R.id.btn_xgramReaders, s(R.string.XgramReaders), s(R.string.XgramReadersSub), checked = settings.messageReaders()) {
        settings.setMessageReaders(it)
      }
      switch(R.id.btn_xgramChannelForwardButton, s(R.string.XgramChannelForwardButton), s(R.string.XgramChannelForwardButtonSub), checked = settings.channelForwardButton()) {
        settings.setChannelForwardButton(it)
      }
      switch(R.id.btn_xgramSmallMute, s(R.string.XgramSmallMute), s(R.string.XgramSmallMuteSub), checked = settings.smallMute()) {
        settings.setSmallMute(it)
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
      switch(R.id.btn_xgramProfileLocalTime, s(R.string.XgramProfileLocalTime), s(R.string.XgramProfileLocalTimeSub), checked = settings.profileLocalTime()) {
        settings.setProfileLocalTime(it)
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
  }
}
