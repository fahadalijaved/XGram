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
import com.fahadali.xgram.XgramUi
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.appearance.XgramThemesController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

/**
 * Appearance > Motion and haptics: how much moves, what you feel, and the holidays' snow and hat while it is their time. The same
 * rows as the classic page (XgramSettingsController.buildMotion).
 */
@Composable
fun MotionPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramMotionPage), pinnedHeight = MOTION_PREVIEW, pinned = { MotionPreview() }) {
    val settings = XgramSettings.instance()
    val expressiveOn = XgramExpressive.isEnabled()
    // Reduce motion: Telegram X's (it was in Advanced); the animations read it as they start.
    // Haptic feedback: every haptic of the app (XgramHaptics), on any Android version, so outside Expressive's check.
    // Saved before the row's own toggle haptic (SwitchRow), so turning it on is felt and turning it off isn't.
    // Holiday look (XgramFestive), from 1 December to 7 January: one switch for snow, the hat and the colors, which are
    // listed only while any is on; from 1 January the same switches are New Year's. The chat list and the bar next to this
    // page (two panes) change at once.
    val festive = XgramFestive.isSeason() && XgramFestive.anyOn()
    group("feel") {
      switch(R.id.btn_reduceMotion, XgramR5Lists.label(R.string.ReduceMotion), checked = Settings.instance().xgramReduceMotion()) {
        Settings.instance().setReduceMotion(it)
        XgramUi.invalidateAll(host.activity) // the chat list's snow next to this page starts or stops
      }
      switch(R.id.btn_xgramCalmOnSaver, s(R.string.XgramCalmOnSaver), s(R.string.XgramCalmOnSaverSub), checked = settings.calmOnSaver()) {
        settings.setCalmOnSaver(it)
        XgramUi.invalidateAll(host.activity)
      }
      switch(R.id.btn_xgramHaptics, s(R.string.XgramHaptics), s(R.string.XgramHapticsSub), checked = settings.hapticFeedback()) {
        settings.setHapticFeedback(it)
      }
      if (XgramFestive.isSeason()) {
        switch(R.id.btn_xgramHoliday, s(R.string.XgramHoliday), s(R.string.XgramHolidaySub), checked = festive) {
          XgramFestive.setAll(host.controller, it)
        }
        if (festive) {
          switch(R.id.btn_xgramSnow, s(XgramFestive.showerName()), s(XgramFestive.showerInfo()), checked = settings.snow()) {
            settings.setSnow(it)
            XgramUi.invalidateAll(host.activity)
          }
          switch(R.id.btn_xgramSantaHat, s(XgramFestive.hatName()), s(XgramFestive.hatInfo()), checked = settings.santaHat()) {
            settings.setSantaHat(it)
            XgramUi.invalidateAll(host.activity)
          }
          if (expressiveOn) {
            switch(R.id.btn_xgramChristmasColors, s(XgramFestive.colorsName()), s(XgramFestive.colorsInfo()), checked = XgramFestive.christmasColors()) {
              XgramFestive.setChristmasColors(host.controller, it)
            }
          } else {
            link(R.id.btn_xgramChristmasThemes, s(XgramFestive.themesName()), s(R.string.XgramChristmasThemesSub)) {
              host.open(XgramThemesController(host.activity, host.tdlib))
            }
          }
        }
      }
    }
    if (festive) {
      description(XgramFestive.showerNote())
    }
  }
}
