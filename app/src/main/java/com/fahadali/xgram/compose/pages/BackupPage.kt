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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.fahadali.xgram.XgramApp
import com.fahadali.xgram.XgramBackup
import com.fahadali.xgram.XgramBackupFile
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/** Backup: export every XGram setting as text, import it from the clipboard, or reset them all. */
@Composable
fun BackupPage() {
  val host = LocalXgramHost.current
  var lastBackup by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.fahadali.xgram.XgramCloudBackup.lastBackupText(host.tdlib)) }
  androidx.compose.runtime.DisposableEffect(Unit) {
    val listener = Runnable { lastBackup = com.fahadali.xgram.XgramCloudBackup.lastBackupText(host.tdlib) }
    com.fahadali.xgram.XgramCloudBackup.addListener(listener)
    onDispose { com.fahadali.xgram.XgramCloudBackup.removeListener(listener) }
  }
  SettingsPage(title = str(R.string.XgramBackup)) {
    group {
      link(R.id.btn_xgramExportSettings, s(R.string.XgramExportSettings), s(R.string.XgramExportSettingsSub), icon = R.drawable.baseline_share_24) {
        XgramBackupFile.export() // a .xgram file: a copy in Downloads/XGram, then the share sheet
      }
      link(R.id.btn_xgramImportSettings, s(R.string.XgramImportSettings), s(R.string.XgramImportSettingsSub), icon = R.drawable.baseline_file_download_24) {
        XgramBackupFile.pickAndImport(host.activity) // Android's file picker, then a confirmation
      }
    }
    description(R.string.XgramBackupInfo)

    // XGram: the settings in Saved Messages, kept up to date and offered after logging in on a new phone
    header(R.string.XgramCloudBackupHeader)
    group {
      switch(R.id.btn_xgramCloudBackup, s(R.string.XgramCloudBackup), s(R.string.XgramCloudBackupSub), checked = com.fahadali.xgram.XgramSettings.instance().cloudBackup()) {
        com.fahadali.xgram.XgramSettings.instance().setCloudBackup(it)
        if (it) {
          com.fahadali.xgram.XgramCloudBackup.backUp(host.tdlib, true)
        }
      }
      link(R.id.btn_xgramCloudBackupNow, s(R.string.XgramCloudBackupNow), lastBackup, icon = R.drawable.baseline_cloud_24) {
        com.fahadali.xgram.XgramCloudBackup.backUp(host.tdlib, true)
      }
      link(R.id.btn_xgramCloudRestore, s(R.string.XgramCloudRestoreRow), icon = R.drawable.baseline_cloud_download_24) {
        com.fahadali.xgram.XgramCloudBackup.restoreLatest(host.tdlib)
      }
    }
    description(R.string.XgramCloudBackupInfo)

    group {
      action(R.id.btn_xgramResetSettings, s(R.string.XgramResetSettings), icon = R.drawable.baseline_delete_24, destructive = true) {
        host.confirm(
          ConfirmSpec(text = s(R.string.XgramResetSettingsConfirm), confirm = s(R.string.XgramResetSettings), destructive = true) {
            XgramBackup.reset()
            UI.post(Runnable { XgramApp.restart(host.activity) }, 300L)
          }
        )
      }
    }
  }
}
