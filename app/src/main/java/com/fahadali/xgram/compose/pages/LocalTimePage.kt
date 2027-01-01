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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.chats.XgramLocalTime
import androidx.compose.material3.MaterialTheme
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.itemSide
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI
import java.util.Locale

/** By Telegram's name ("Riyadh"), the zone's id ("Asia/Riyadh"), or its country ("Saudi Arabia", in the app's language too). */
private fun matches(zone: TdApi.TimeZone, words: String): Boolean {
  if (zone.name.lowercase().contains(words) || zone.id.lowercase().replace('_', ' ').contains(words)) {
    return true
  }
  val region = runCatching { android.icu.util.TimeZone.getRegion(zone.id) }.getOrNull()
  if (region.isNullOrEmpty() || region == "001") {
    return false
  }
  val country = Locale("", region)
  return country.getDisplayCountry(Locale.ENGLISH).lowercase().contains(words) || country.displayCountry.lowercase().contains(words)
}

/**
 * Local time, for one person (the page's data is their id): automatic (their business hours' time zone, or a guess from
 * their number), hidden, or a time zone picked for them, kept on this phone. Opened from their profile.
 */
@Composable
fun LocalTimePage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  val userId = host.data?.toLongOrNull() ?: return
  var query by rememberSaveable { mutableStateOf("") }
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
    val automatic = XgramLocalTime.automatic(tdlib, user, tdlib.cache().userFull(userId))
    val now = System.currentTimeMillis()
    val pick: (String?) -> Unit = { id ->
      XgramLocalTime.pick(tdlib, userId, id)
      host.back()
    }
    val list = zones.orEmpty()
    val words = query.trim().lowercase()

    description(s(R.string.XgramLocalTimeFor, tdlib.cache().userName(userId)), "for")
    // First on the page: what it finds comes right under it, clear of the keyboard
    item("search") {
      val keyboard = LocalSoftwareKeyboardController.current
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = itemSide, vertical = 8.dp),
        placeholder = { Text(str(R.string.XgramLocalTimeSearch)) },
        leadingIcon = { Icon(painterResource(R.drawable.baseline_search_24), contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        shape = if (isClassic) MaterialTheme.shapes.small else CircleShape
      )
    }

    if (words.isEmpty()) {
      group {
        radio(
          R.id.btn_xgramLocalTimeOption, s(R.string.XgramLocalTimeAutomatic), selected = picked == null, key = "auto",
          subtitle = if (automatic != null) XgramLocalTime.text(automatic) else XgramLocalTime.unknownReason(tdlib, user)
        ) { pick(null) }
        radio(R.id.btn_xgramLocalTimeOption, s(R.string.XgramLocalTimeHide), selected = picked == XgramLocalTime.HIDDEN, key = "hide") { pick(XgramLocalTime.HIDDEN) }
        // What was picked shows here too: its place in the list is far down
        val known = if (picked != null && picked != XgramLocalTime.HIDDEN) XgramLocalTime.zoneOf(picked) else null
        if (picked != null && known != null) {
          radio(
            R.id.btn_xgramLocalTimeOption, list.firstOrNull { it.id == picked }?.name ?: picked, selected = true, key = "picked",
            subtitle = XgramLocalTime.time(known, now) + " · " + XgramLocalTime.difference(known, now)
          ) { pick(picked) }
        }
      }
      description(R.string.XgramLocalTimeInfo)
    }

    val found = if (words.isEmpty()) list else list.filter { matches(it, words) }
    if (found.isNotEmpty()) {
      header(R.string.XgramBusinessTimeZone)
      group {
        for (zone in found) {
          val known = XgramLocalTime.zoneOf(zone.id) ?: continue
          radio(
            R.id.btn_xgramLocalTimeOption, zone.name, selected = picked == zone.id, key = zone.id,
            subtitle = XgramLocalTime.time(known, now) + " · " + XgramLocalTime.difference(known, now)
          ) { pick(zone.id) }
        }
      }
    } else if (words.isNotEmpty() && list.isNotEmpty()) {
      description(R.string.XgramLocalTimeNoResults)
    }
  }
}
