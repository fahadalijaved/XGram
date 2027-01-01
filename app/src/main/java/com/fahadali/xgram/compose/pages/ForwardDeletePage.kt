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
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramForwardOptions
import com.fahadali.xgram.chats.XgramShareFavorites
import com.fahadali.xgram.chats.XgramUndoDelete
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/**
 * Message box and sending > Forwarding and deleting: what a forward says of its sender, what the share sheet shows, and what
 * deleting does. The same rows as the classic page (XgramSettingsController.buildForwardDelete).
 */
@Composable
fun ForwardDeletePage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramHeaderForwardDelete), pinnedHeight = FORWARD_PREVIEW, pinned = { ForwardDeletePreview() }) {
    val settings = XgramSettings.instance()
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
      // The first chats of the share sheet
      val favorites = XgramShareFavorites.shown(host.tdlib).size
      value(R.id.btn_xgramFavoriteChats, s(R.string.XgramFavoriteChats), if (favorites > 0) Lang.plural(R.string.xChats, favorites.toLong()) else s(R.string.XgramNone)) {
        host.openPage(XgramPage.FAVORITE_CHATS)
      }
      // What holding Send shows in the share sheet, in the user's order
      value(
        R.id.btn_xgramShareOptions, s(R.string.XgramShareOptions),
        s(if (XgramReorder.hasOrder(XgramReorder.SHARE_OPTIONS)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
      ) {
        host.openPage(XgramPage.SHARE_OPTIONS)
      }
      switch(
        R.id.btn_xgramDeleteForEveryone, s(R.string.XgramDeleteForEveryone), s(R.string.XgramCheckedByDefault),
        checked = settings.deleteForEveryoneByDefault()
      ) {
        settings.setDeleteForEveryoneByDefault(it)
      }
      value(R.id.btn_xgramUndoDelete, s(R.string.XgramUndoDelete), XgramUndoDelete.name(settings.undoDelete()).toString()) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramUndoDelete),
            info = s(R.string.XgramUndoDeleteInfo),
            options = (0..2).map { XgramUndoDelete.name(it).toString() to it },
            selected = settings.undoDelete()
          ) { picked ->
            settings.setUndoDelete(picked)
          }
        )
      }
    }
  }
}
