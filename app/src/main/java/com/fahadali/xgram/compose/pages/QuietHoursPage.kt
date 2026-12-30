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

import android.icu.text.DateFormatSymbols
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.alerts.XgramQuietHours
import com.fahadali.xgram.appearance.XgramSnackbar
import com.fahadali.xgram.chats.XgramShareFavorites
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.ReorderRow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.TileRow
import com.fahadali.xgram.compose.ui.reorderGroup
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsRowColors
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tileColor
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/**
 * Notifications and sounds › Quiet hours: no sounds at night, except from the people picked (com.fahadali.xgram.alerts).
 * Classic: XgramSettingsController.buildQuiet.
 */
@Composable
fun QuietHoursPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  var isLoaded by remember { mutableStateOf(false) }
  LaunchedEffect(tdlib) {
    XgramQuietHours.PICKS.load(tdlib) { UI.post { isLoaded = true } }
  }
  SettingsPage(title = str(R.string.XgramQuiet), pinnedHeight = QUIET_PREVIEW, pinned = { QuietHoursPreview(isLoaded) }) {
    @Suppress("UNUSED_VARIABLE") val version = host.version // the list again after a change
    val settings = XgramSettings.instance()
    val reason = XgramSettingDeps.quietReason()
    group {
      mainSwitch(R.id.btn_xgramQuiet, s(R.string.XgramQuietUse), XgramQuietHours.status(), checked = settings.quietHours()) {
        settings.setQuietHours(it)
      }
    }

    header(R.string.XgramQuietWhen)
    group("when") {
      custom("time", R.id.btn_xgramQuietTime) { shapes -> TimeRow(shapes, host) }
      custom("days", R.id.btn_xgramQuietDays) { shapes -> DaysRow(shapes, host) }
    }
    description(R.string.XgramQuietDaysInfo)

    header(R.string.XgramQuietWho)
    group {
      action(R.id.btn_xgramQuietAdd, s(R.string.XgramQuietAdd), icon = R.drawable.baseline_add_24) {
        XgramQuietHours.pick(host.controller) { host.changed() }
      }
    }
    reorderGroup(
      key = "quietChats",
      id = R.id.btn_xgramQuietChat,
      rows = XgramQuietHours.PICKS.shown(tdlib).map { id ->
        val title = XgramShareFavorites.title(tdlib, id, isLoaded)
        ReorderRow(
          key = id.toString(), title = title, icon = XgramShareFavorites.icon(tdlib, id),
          onTap = {
            host.confirm(
              ConfirmSpec(text = s(R.string.XgramQuietRemove, title), confirm = s(R.string.Remove)) {
                XgramQuietHours.PICKS.set(tdlib.id(), id, false)
                host.changed()
              }
            )
          }
        )
      },
      onSwipeAway = { key ->
        val undo = XgramQuietHours.PICKS.remove(tdlib.id(), key.toLong())
        XgramSnackbar.showUndo(s(R.string.XgramQuietRemoved)) {
          undo.run()
          host.changed()
        }
      },
      canMove = false
    ) { }
    description(R.string.XgramQuietWhoInfo)

    group {
      switch(
        R.id.btn_xgramQuietCalls, s(R.string.XgramQuietCalls), s(if (reason != 0) reason else R.string.XgramQuietCallsSub),
        checked = settings.quietCalls(), enabled = reason == 0
      ) {
        settings.setQuietCalls(it)
      }
    }
    description(R.string.XgramQuietInfo)
  }
}

/** When they start and when they end, each with the clock to set it. */
@Composable
private fun TimeRow(shapes: ListItemShapes, host: XgramComposeHost) {
  host.version
  val settings = XgramSettings.instance()
  Row(
    Modifier.fillMaxWidth().clip(shapes.shape).background(settingsRowColors(R.id.btn_xgramQuietTime).containerColor).padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    TimeTile(s(R.string.XgramQuietFrom), XgramQuietHours.time(settings.quietFrom()), RoundedCornerShape(20.dp, 8.dp, 8.dp, 20.dp), Modifier.weight(1f)) {
      XgramQuietHours.pickTime(host.activity, true) { host.changed() }
    }
    TimeTile(s(R.string.XgramNightTo), XgramQuietHours.time(settings.quietTo()), RoundedCornerShape(8.dp, 20.dp, 20.dp, 8.dp), Modifier.weight(1f)) {
      XgramQuietHours.pickTime(host.activity, false) { host.changed() }
    }
  }
}

/** The days they start on, as a connected group: any of them, but at least one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DaysRow(shapes: ListItemShapes, host: XgramComposeHost) {
  host.version
  val settings = XgramSettings.instance()
  val view = LocalView.current
  val days = settings.quietDays()
  TileRow(R.id.btn_xgramQuietDays, shapes, s(R.string.XgramQuietDays), XgramQuietHours.daysText()) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
      XgramQuietHours.week().forEachIndexed { index, day ->
        val name = XgramQuietHours.dayName(day, DateFormatSymbols.WIDE)
        ToggleButton(
          checked = XgramQuietHours.hasDay(days, day),
          onCheckedChange = { isOn ->
            val changed = if (isOn) days or (1 shl day) else days and (1 shl day).inv()
            if (changed != 0) {
              settings.setQuietDays(changed)
              XgramHaptics.toggle(view, isOn)
              host.changed()
            } else {
              UI.showToast(R.string.XgramQuietOneDay, Toast.LENGTH_SHORT)
            }
          },
          modifier = Modifier.weight(1f).height(44.dp).semantics { contentDescription = name },
          shapes = when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            6 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
          },
          colors = ToggleButtonDefaults.colors(containerColor = tileColor()), // the card has the other one's
          contentPadding = PaddingValues(0.dp)
        ) {
          Text(XgramQuietHours.dayName(day, DateFormatSymbols.NARROW), maxLines = 1)
        }
      }
    }
  }
}
