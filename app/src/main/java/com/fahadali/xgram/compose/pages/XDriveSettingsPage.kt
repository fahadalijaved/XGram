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
import org.thunderdog.challegram.R

/**
 * Chats and messages › XDrive (and XDrive's ⋮ › Settings): Saved Messages as a drive or as the chat, and sorting what is
 * saved. The same rows as the classic page (XgramSettingsController.buildXDrive).
 */
@Composable
fun XDriveSettingsPage() {
  LocalXgramHost.current.version
  SettingsPage(title = str(R.string.XgramXDrive)) {
    val settings = XgramSettings.instance()
    val reason = XgramSettingDeps.xdriveReason()
    group {
      mainSwitch(R.id.btn_xgramXDrive, s(R.string.XgramXDriveUse), s(R.string.XgramXDriveUseSub), checked = settings.xdrive()) {
        settings.setXdrive(it)
      }
    }
    group {
      switch(
        R.id.btn_xgramXDriveOpensChat, s(R.string.XgramXDriveOpensChat), s(if (reason != 0) reason else R.string.XgramXDriveOpensChatInfo),
        checked = settings.xdriveOpensChat(), enabled = reason == 0
      ) {
        settings.setXdriveOpensChat(it)
      }
      switch(
        R.id.btn_xgramXDriveAutoSort, s(R.string.XgramXDriveAutoSort), s(if (reason != 0) reason else R.string.XgramXDriveAutoSortSub),
        checked = settings.xdriveAutoSort(), enabled = reason == 0
      ) {
        settings.setXdriveAutoSort(it)
      }
      switch(
        R.id.btn_xgramXDriveHideSecrets, s(R.string.XgramXDriveHideSecrets), s(if (reason != 0) reason else R.string.XgramXDriveHideSecretsSub),
        checked = settings.xdriveHideSecrets(), enabled = reason == 0
      ) {
        settings.setXdriveHideSecrets(it)
      }
    }
    description(R.string.XgramXDriveInfo)
  }
}
