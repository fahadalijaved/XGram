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
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.checkin.XgramCheckInSheet
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Notifications and sounds › Check In: the safety timer's defaults (com.fahadali.xgram.checkin, started from a chat's ⋮
 * menu). The same rows as the classic page.
 */
@Composable
fun CheckInPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramCheckInHeader)) {
    val settings = XgramSettings.instance()
    group {
      val timer = settings.checkInTimer()
      value(R.id.btn_xgramCheckInTimer, s(R.string.XgramCheckInTimer), XgramCheckInSheet.durationName(timer)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCheckInTimer),
            options = XgramSettings.CHECK_IN_TIMERS.map { XgramCheckInSheet.durationName(it) to it },
            selected = timer
          ) { minutes ->
            settings.setCheckInTimer(minutes)
          }
        )
      }
      buttons(
        R.id.btn_xgramCheckInGrace, s(R.string.XgramCheckInGrace),
        // Short labels: four full plurals don't fit the connected row on the folded screen.
        XgramSettings.CHECK_IN_GRACES.map { s(R.string.XgramCheckInMinShort, it) to it },
        selected = settings.checkInGrace(),
        subtitle = s(R.string.XgramCheckInGraceSub)
      ) {
        settings.setCheckInGrace(it)
      }
      // How close counts as arrived, for "End when I arrive at a place…".
      buttons(
        R.id.btn_xgramCheckInRadius, s(R.string.XgramCheckInRadius),
        XgramSettings.CHECK_IN_RADII.map { XgramCheckInSheet.radiusName(it) to it },
        selected = settings.checkInRadius()
      ) {
        settings.setCheckInRadius(it)
      }
      val location = settings.checkInLocation()
      switch(R.id.btn_xgramCheckInLocation, s(R.string.XgramCheckInIncludeLocation), s(R.string.XgramCheckInLocationSub), checked = location) {
        settings.setCheckInLocation(it)
      }
      switch(R.id.btn_xgramCheckInBattery, s(R.string.XgramCheckInIncludeBattery), checked = settings.checkInBattery()) {
        settings.setCheckInBattery(it)
      }
      // Only applies while the alert carries a location.
      switch(
        R.id.btn_xgramCheckInFollowUp, s(R.string.XgramCheckInFollowUp),
        s(if (location) R.string.XgramCheckInFollowUpSub else R.string.XgramCheckInFollowUpNeeds),
        checked = settings.checkInFollowUp(), enabled = location
      ) {
        settings.setCheckInFollowUp(it)
      }
    }
    description(R.string.XgramCheckInInfo)
  }
}
