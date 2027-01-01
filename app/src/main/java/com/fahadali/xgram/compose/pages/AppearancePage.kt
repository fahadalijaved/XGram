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
import com.fahadali.xgram.XgramUi
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramChatStylePanel
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.chatStyle
import com.fahadali.xgram.compose.ui.PageScope
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Appearance, on one screen: Expressive design (and Telegram X's pages in Compose), a page for each thing with a look of its
 * own (chats, colors and night mode, text and icons, menus and bars, motion and haptics, large screens). A new option goes on one of
 * the pages.
 */
@Composable
fun AppearancePage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramAppearance)) {
    val settings = XgramSettings.instance()
    val expressiveOn = XgramExpressive.isEnabled()

    expressive(host)

    // Most show what they change on a picture of the app at their top; the last is for tablets and unfolded phones
    group("looks") {
      // The wallpaper and what messages look like, over a chat (XgramChatStylePanel)
      link(R.id.btn_xgramChatLook, s(R.string.XgramChatStyle), s(R.string.XgramChatStyleSub), icon = R.drawable.baseline_image_24) {
        host.open(chatStyle(host.activity, host.tdlib, XgramChatStylePanel.WALLPAPER))
      }
      link(R.id.btn_xgramColorsNight, s(R.string.XgramColorsNight), s(XgramSettingDeps.colorsNightInfo()), icon = R.drawable.baseline_palette_24) { host.openPage(XgramPage.COLORS_NIGHT) }
      link(R.id.btn_xgramTextIcons, s(R.string.XgramTextIcons), s(XgramSettingDeps.textIconsInfo()), icon = R.drawable.baseline_format_text_24) { host.openPage(XgramPage.TEXT_ICONS) }
      link(R.id.btn_xgramMenusBars, s(R.string.XgramMenusBars), s(XgramSettingDeps.menusBarsInfo()), icon = R.drawable.baseline_layers_24) { host.openPage(XgramPage.MENUS_BARS) }
      link(R.id.btn_xgramMotionPage, s(R.string.XgramMotionPage), s(if (XgramFestive.isSeason()) R.string.XgramMotionPageSubHoliday else R.string.XgramMotionPageSub), icon = R.drawable.baseline_flash_on_24) { host.openPage(XgramPage.MOTION) }
      link(R.id.btn_xgramLargeScreens, s(R.string.XgramLargeScreens), s(R.string.XgramLargeScreensSummary), icon = R.drawable.baseline_devices_other_24) { host.openPage(XgramPage.LARGE_SCREENS) }
    }

    if (!expressiveOn) { // with it, they are on Chat style, over a chat that shows them
      header(R.string.XgramHeaderMessagesAvatars)
      group {
        switch(
          R.id.btn_xgramBubblesChats, s(R.string.XgramBubblesChats),
          checked = host.tdlib.settings().chatStyle() == org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_BUBBLES
        ) {
          host.tdlib.settings().setChatStyle(
            if (it) org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_BUBBLES else org.thunderdog.challegram.theme.ThemeManager.CHAT_STYLE_MODERN
          )
        }
        switch(
          R.id.btn_xgramBubblesChannels, s(R.string.XgramBubblesChannels),
          checked = !host.tdlib.settings().forcePlainModeInChannels()
        ) {
          host.tdlib.settings().setForcePlainModeInChannels(!it)
        }
        // How a message shows its time (they were on Chats and messages › Details)
        switch(R.id.btn_xgramShowSeconds, s(R.string.XgramShowSeconds), s(R.string.XgramShowSecondsSub), checked = settings.showSeconds()) {
          settings.setShowSeconds(it)
        }
        switch(R.id.btn_xgramHideMediaTime, s(R.string.XgramHideMediaTime), s(R.string.XgramHideMediaTimeSub), checked = settings.hideMediaTime()) {
          settings.setHideMediaTime(it)
          XgramUi.invalidateAll(host.activity)
        }
        switch(R.id.btn_xgramPlainTimeBottom, s(R.string.XgramPlainTimeBottom), s(R.string.XgramPlainTimeBottomSub), checked = settings.plainTimeAtBottom()) {
          settings.setPlainTimeAtBottom(it)
        }
        custom("avatar_shape", R.id.btn_xgramAvatarCorners) { shapes ->
          com.fahadali.xgram.compose.ui.AvatarShapeRow(shapes) {
            settings.setAvatarCorners(it)
            // Redraw every avatar on screen now (lists only redraw rows when scrolled otherwise).
            XgramUi.invalidateAll(host.activity)
          }
        }
      }
    }
  }
}

/**
 * Expressive design (Android 13+), the page's first group: turning it off restarts the app with the classic pages. With
 * it, Telegram X's own pages in Compose.
 */
private fun PageScope.expressive(host: XgramComposeHost) {
  if (!XgramExpressive.isAvailable()) {
    return
  }
  group {
    switch(R.id.btn_xgramExpressive, s(R.string.XgramExpressive), s(R.string.XgramExpressiveSub), checked = XgramExpressive.isEnabled()) {
      host.confirm(
        ConfirmSpec(
          title = s(R.string.XgramExpressive),
          text = s(R.string.XgramExpressiveInfo),
          confirm = s(R.string.AppUpdateRestart)
        ) {
          XgramExpressive.setEnabled(host.controller, !XgramExpressive.isEnabled())
        }
      )
    }
  }
  // Turning it off asks first, and says that the app restarts
  if (!XgramExpressive.isEnabled()) {
    description(R.string.XgramExpressiveNoteClassic)
  }
}
