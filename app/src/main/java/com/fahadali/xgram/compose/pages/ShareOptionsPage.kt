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
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.chats.XgramShareOptionsController
import com.fahadali.xgram.compose.ui.ReorderRow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.reorderGroup
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Share sheet options: the order of the options holding Send shows in the share sheet. No switches: the sheet shows
 * the options the picked chats have.
 */
@Composable
fun ShareOptionsPage() {
  SettingsPage(title = str(R.string.XgramShareOptions)) {
    val keys = XgramShareOptionsController.KEYS

    description(R.string.XgramShareOptionsInfo)
    reorderGroup(
      key = "shareOptions",
      id = R.id.btn_xgramShareOption,
      rows = XgramReorder.ordered(XgramReorder.SHARE_OPTIONS, keys).mapNotNull { key ->
        val index = keys.indexOf(key)
        if (index < 0) {
          null
        } else {
          ReorderRow(key = key, title = s(XgramShareOptionsController.NAMES[index]), icon = XgramShareOptionsController.ICONS[index])
        }
      }
    ) { order ->
      XgramReorder.save(XgramReorder.SHARE_OPTIONS, order)
    }

    group {
      action(R.id.btn_xgramResetOrder, s(R.string.XgramResetOrder), icon = R.drawable.baseline_replay_24) {
        XgramReorder.reset(XgramReorder.SHARE_OPTIONS)
      }
    }
  }
}
