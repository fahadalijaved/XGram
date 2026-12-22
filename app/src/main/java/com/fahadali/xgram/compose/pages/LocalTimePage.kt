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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.chats.XgramLocalTime
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/**
 * Local time, for one person (the page's data is their id): automatic (their business hours' time zone, or a guess from
 * their number), hidden, or a time zone picked for them, kept on this phone. Opened from their profile.
 */
@Composable
fun LocalTimePage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  val userId = host.data?.toLongOrNull() ?: return
  var zones by remember { mutableStateOf<List<TdApi.TimeZone>?>(null) }
  DisposableEffect(tdlib) {
    var active = true
    tdlib.send(TdApi.GetTimeZones()) { result, _ ->
      // Each row's key is its zone's id: no id twice
      UI.post { if (active && result != null) zones = result.timeZones.distinctBy { it.id }.sortedBy { it.utcTimeOffset } }
    }
    onDispose { active = false }
  }
  SettingsPage(title = str(R.string.XgramLocalTime)) {
    val user = tdlib.cache().user(userId)
    val picked = XgramLocalTime.picked(tdlib, userId)
    val automatic = XgramLocalTime.automatic(user, tdlib.cache().userFull(userId))
    val now = System.currentTimeMillis()
    val pick: (String?) -> Unit = { id ->
      XgramLocalTime.pick(tdlib, userId, id)
      host.back()
    }
    description(s(R.string.XgramLocalTimeFor, tdlib.cache().userName(userId)), "for")
    group {
      radio(
        R.id.btn_xgramLocalTimeOption, s(R.string.XgramLocalTimeAutomatic), selected = picked == null, key = "auto",
        subtitle = if (automatic != null) XgramLocalTime.text(automatic) else s(R.string.XgramLocalTimeUnknown)
      ) { pick(null) }
      radio(R.id.btn_xgramLocalTimeOption, s(R.string.XgramLocalTimeHide), selected = picked == XgramLocalTime.HIDDEN, key = "hide") { pick(XgramLocalTime.HIDDEN) }
    }
    description(R.string.XgramLocalTimeInfo)
    val list = zones
    if (!list.isNullOrEmpty()) {
      header(R.string.XgramBusinessTimeZone)
      group {
        for (zone in list) {
          val known = XgramLocalTime.zoneOf(zone.id) ?: continue
          radio(
            R.id.btn_xgramLocalTimeOption, zone.name, selected = picked == zone.id, key = zone.id,
            subtitle = XgramLocalTime.time(known, now) + " · " + XgramLocalTime.difference(known, now)
          ) { pick(zone.id) }
        }
      }
    }
  }
}
