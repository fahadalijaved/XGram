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
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.chats.XgramListMenu
import com.fahadali.xgram.compose.ui.ReorderRow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.reorderGroup
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/** The menu of a chat in the chat list, a profile's ⋮ menu or the attach sheet's tabs: what it shows and in what order. Holding an option in the menu itself does the same. */
@Composable
fun ListMenuPage(menu: XgramListMenu) {
  SettingsPage(title = str(menu.title)) {
    // With Short menus off (Appearance) nothing is under More
    val canFold = menu.canFold && XgramSettingDeps.shortMenusReason() == 0

    description(menu.info)
    reorderGroup(
      key = menu.list,
      id = R.id.btn_xgramListMenuItem,
      rows = menu.ordered().map { option ->
        val underMore = canFold && menu.goesUnderMore(option)
        ReorderRow(
          key = option.key, title = s(option.name), icon = menu.iconOf(option), checked = if (menu.canHide) !menu.isHidden(option.key) else null,
          subtitle = if (underMore) s(R.string.XgramMenuUnderMore) else null,
          inMore = if (canFold) underMore else null
        )
      },
      onToggle = { key, shown ->
        menu.setHidden(key, !shown)
      },
      onMore = { key, inMore ->
        menu.setUnderMore(key, inMore)
        if (inMore) {
          menu.setHidden(key, false) // under More is shown: one tap away
        }
      }
    ) { order ->
      XgramReorder.save(menu.list, order)
    }

    group {
      action(R.id.btn_xgramResetOrder, s(R.string.XgramMenuEditReset), icon = R.drawable.baseline_replay_24) {
        menu.reset()
      }
    }
  }
}
