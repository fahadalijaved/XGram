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

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramUi
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.appearance.XgramFrost
import com.fahadali.xgram.appearance.XgramAppSize
import com.fahadali.xgram.appearance.XgramFonts
import com.fahadali.xgram.appearance.XgramIconPack
import com.fahadali.xgram.appearance.XgramIconPacksController
import com.fahadali.xgram.appearance.XgramMaterialYou
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.appearance.XgramThemesController
import com.fahadali.xgram.appicons.XgramAppIcons
import com.fahadali.xgram.appicons.XgramAppIconsController
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.theme.XgramFontFamilies
import com.fahadali.xgram.compose.ui.GroupScope
import com.fahadali.xgram.compose.ui.PageScope
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.ui.MessagesController
import org.thunderdog.challegram.ui.SettingsCloudEmojiController
import org.thunderdog.challegram.ui.SettingsThemeController
import org.thunderdog.challegram.unsorted.Settings
import org.thunderdog.challegram.util.Permissions

/**
 * Appearance: Expressive design (and Telegram X's pages in Compose), motion, haptics and menus, the colors, text and
 * icons, messages and avatars, then the page for large screens. Rows a look can't use are left out, not greyed: Colors
 * and Pure black are Expressive design's, Themes and Material You the classic look's.
 */
@Composable
fun AppearancePage() {
  val host = LocalXgramHost.current
  // Material You rebuilds the themes: a loading indicator stands in for its switch until that is done.
  var materialYouBusy by remember { mutableStateOf(false) }
  // Colors > More colors: its dialog is open
  var moreColors by remember { mutableStateOf(false) }
  SettingsPage(title = str(R.string.XgramAppearance)) {
    val settings = XgramSettings.instance()
    // Values from Telegram X, worked out once per build of the page, not while rows are drawn.
    val themeName = XgramComposeBridge.currentThemeName()
    val emojiSetName = XgramComposeBridge.emojiSetName()
    val avatarCornersName = XgramComposeBridge.avatarCornersName(settings.avatarCorners())
    val expressiveOn = XgramExpressive.isEnabled()

    expressive(host)

    // Reduce motion: Telegram X's (it was in Advanced); the animations read it as they start. Above Haptic feedback, whose
    // note is under the group.
    // Haptic feedback: every haptic of the app (XgramHaptics), on any Android version, so outside Expressive's group.
    // Saved before the row's own toggle haptic (SwitchRow), so turning it on is felt and turning it off isn't.
    group {
      switch(R.id.btn_reduceMotion, XgramR5Lists.label(R.string.ReduceMotion), checked = Settings.instance().needReduceMotion()) {
        Settings.instance().setReduceMotion(it)
        XgramUi.invalidateAll(host.activity) // the chat list's snow next to this page starts or stops
      }
      switch(R.id.btn_xgramHaptics, s(R.string.XgramHaptics), s(R.string.XgramHapticsSub), checked = settings.hapticFeedback()) {
        settings.setHapticFeedback(it)
      }
    }
    description(R.string.XgramHapticsInfo)
    if (expressiveOn) {
      group {
        custom("loading_shapes", R.id.btn_xgramLoadingShapes) { shapes -> com.fahadali.xgram.compose.ui.LoadingShapesRow(shapes) }
      }
      description(R.string.XgramLoadingShapesInfo)
    }

    // Holiday look (XgramFestive), from 1 December to 7 January: one switch for snow, the hat and the colors, which are
    // listed only while any is on; from 1 January the same switches are New Year's. The chat list and the bar next to this
    // page (two panes) change at once.
    if (XgramFestive.isSeason()) {
      val festive = XgramFestive.anyOn()
      group {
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
      if (festive) {
        description(XgramFestive.showerNote())
      }
    }

    // Menus: Telegram X's bottom sheets, or simple menus as a card next to what was tapped (XgramCompactMenu)
    group {
      buttons(
        R.id.btn_xgramMenuStyle, s(R.string.XgramMenuStyle),
        listOf(
          s(R.string.XgramMenuStyleSheets) to XgramSettings.MENU_STYLE_SHEETS,
          s(R.string.XgramMenuStyleCompact) to XgramSettings.MENU_STYLE_COMPACT
        ),
        selected = settings.menuStyle()
      ) {
        settings.setMenuStyle(it)
      }
    }
    description(R.string.XgramMenuStyleInfo)
    // The buttons at the top of long menus, and More for what is rarely needed
    group {
      switch(R.id.btn_xgramShortMenus, s(R.string.XgramShortMenus), s(R.string.XgramShortMenusSub), checked = settings.shortMenus()) {
        settings.setShortMenus(it)
      }
    }
    description(R.string.XgramShortMenusInfo)

    header(R.string.XgramColors)
    if (expressiveOn) {
      // Expressive design's colors: the wallpaper's or a picked one (AppearanceColors.kt)
      colorSource(host) { moreColors = true }
      group {
        nightMode(host, R.string.XgramThemesNightMode)
        if (XgramAmoled.isAvailable()) {
          // Black Material You surfaces in night mode; the whole app (this page too) repaints at once.
          switch(
            R.id.btn_xgramPureBlack, s(R.string.XgramPureBlack), s(R.string.XgramPureBlackSub),
            checked = XgramAmoled.savedStyle() == XgramAmoled.STYLE_PURE_BLACK
          ) {
            XgramAmoled.setStyle(if (it) XgramAmoled.STYLE_PURE_BLACK else XgramAmoled.STYLE_DEFAULT)
            host.themeChanged()
          }
          // Telegram X's Night Blue backgrounds instead (turning one on turns the other off)
          switch(
            R.id.btn_xgramNightBlue, s(R.string.XgramNightBlue), s(R.string.XgramNightBlueSub),
            checked = XgramAmoled.savedStyle() == XgramAmoled.STYLE_NIGHT_BLUE
          ) {
            XgramAmoled.setStyle(if (it) XgramAmoled.STYLE_NIGHT_BLUE else XgramAmoled.STYLE_DEFAULT)
            host.themeChanged()
          }
        }
      }
      description(R.string.XgramThemeExpressiveInfo)
      if (XgramFrost.isAvailable()) {
        // The bars and menus of the page next to this one (two panes) change at once
        group {
          switch(R.id.btn_xgramFrostedBars, s(R.string.XgramFrostedBars), s(R.string.XgramFrostedBarsSub), checked = settings.frostedBars()) {
            settings.setFrostedBars(it)
            XgramUi.invalidateAll(host.activity)
          }
        }
        description(R.string.XgramFrostedBarsInfo)
      }
    } else if (XgramMaterialYou.isAvailable()) {
      group {
        themes(host, themeName)
        nightMode(host, R.string.XgramAutoNightMode)
        switch(
          R.id.btn_xgramMaterialYou, s(R.string.XgramMaterialYou), s(R.string.XgramMaterialYouSub),
          checked = XgramMaterialYou.isEnabled(), busy = materialYouBusy
        ) {
          materialYouBusy = true
          XgramMaterialYou.toggle(host.controller) {
            materialYouBusy = false
            if (!host.controller.isDestroyed) {
              host.changed()
              host.themeChanged()
            }
          }
        }
      }
      description(R.string.XgramMaterialYouInfo)
    } else {
      group {
        themes(host, themeName)
        nightMode(host, R.string.XgramAutoNightMode)
      }
    }

    header(R.string.XgramHeaderTextIcons)
    group {
      font(host)
      systemFonts(host)
      appSize(host)
      iconPack(host)
      emojiSet(host, emojiSetName)
      appIcon(host)
      notificationIcon(host)
    }

    header(R.string.XgramHeaderMessagesAvatars)
    group {
      link(R.id.btn_xgramChatLook, s(R.string.XgramChatLookRow), s(R.string.XgramChatLookSub)) {
        val c = MessagesController(host.activity, host.tdlib)
        c.setArguments(MessagesController.Arguments(MessagesController.PREVIEW_MODE_FONT_SIZE, null, null))
        host.open(c)
      }
      // One Settings: the wallpaper and bubbles, from Telegram X's Themes page (it keeps the color theme and night mode)
      link(R.id.btn_xgramWallpaper, s(R.string.XgramWallpaper)) {
        val openWallpaper = {
          val c = MessagesController(host.activity, host.tdlib)
          c.setArguments(MessagesController.Arguments(MessagesController.PREVIEW_MODE_WALLPAPER, null, null))
          host.open(c)
        }
        // The photos permission first, for the wallpapers from the gallery (as the classic page)
        if (!host.activity.permissions().requestReadExternalStorage(Permissions.ReadType.IMAGES) { openWallpaper() }) {
          openWallpaper()
        }
      }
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
      value(R.id.btn_xgramAvatarCorners, s(R.string.XgramAvatarCorners), avatarCornersName) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramAvatarCorners),
            options = XgramSettings.AVATAR_CORNERS.map { XgramComposeBridge.avatarCornersName(it) to it },
            selected = settings.avatarCorners()
          ) { percent ->
            settings.setAvatarCorners(percent)
            // Redraw every avatar on screen now (lists only redraw rows when scrolled otherwise).
            XgramUi.invalidateAll(host.activity)
          }
        )
      }
      // The chat's floating buttons in the avatars' shape: only Expressive design draws them as M3 FABs. Open chats
      // (the other pane) redraw now; their buttons take the shape before they draw (CircleButton.draw).
      if (expressiveOn) {
        switch(
          R.id.btn_xgramChatFabsAvatarShape, s(R.string.XgramChatFabsAvatarShape), s(R.string.XgramChatFabsAvatarShapeSub),
          checked = settings.chatFabsAvatarShape()
        ) {
          settings.setChatFabsAvatarShape(it)
          XgramUi.invalidateAll(host.activity)
        }
        // A bot button's leading emoji as a Material icon: the icon slot is the same either way (XgramBotButtonLabel),
        // so open chats only need a redraw
        switch(
          R.id.btn_xgramBotButtonIcons, s(R.string.XgramBotButtonIcons), s(R.string.XgramBotButtonIconsSub),
          checked = settings.botButtonIcons()
        ) {
          settings.setBotButtonIcons(it)
          XgramUi.invalidateAll(host.activity)
        }
      }
    }

    // Two panes, the fold, drag and drop: mostly for tablets and unfolded phones, so a page of their own
    group {
      link(
        R.id.btn_xgramLargeScreens, s(R.string.XgramLargeScreens), s(R.string.XgramLargeScreensSummary),
        icon = R.drawable.baseline_devices_other_24
      ) {
        host.openPage(XgramPage.LARGE_SCREENS)
      }
    }
  }
  if (moreColors) {
    XgramMoreColorsDialog { moreColors = false }
  }
}

/** The classic look's themes (with Expressive design, its colors are Material You's whatever the theme: not shown). */
private fun GroupScope.themes(host: XgramComposeHost, name: String) {
  value(R.id.btn_xgramThemes, s(R.string.XgramThemes), name) {
    host.open(XgramThemesController(host.activity, host.tdlib))
  }
}

/**
 * Telegram X's Themes page: the color theme and Auto night mode (the side menu has the night mode switch). [title]: the
 * classic look has Themes next to it, so only Night mode there.
 */
private fun GroupScope.nightMode(host: XgramComposeHost, @StringRes title: Int) {
  value(R.id.btn_xgramAutoNightMode, s(title), s(XgramSettingDeps.autoNightModeName())) {
    host.open(SettingsThemeController(host.activity, host.tdlib))
  }
}

private fun GroupScope.iconPack(host: XgramComposeHost) {
  value(R.id.btn_xgramIconPack, s(R.string.XgramIconPack), s(XgramIconPack.name(XgramIconPack.current()))) {
    host.open(XgramIconPacksController(host.activity, host.tdlib))
  }
}

private fun GroupScope.appIcon(host: XgramComposeHost) {
  value(R.id.btn_xgramAppIcon, s(R.string.XgramAppIcon), s(XgramAppIcons.current(host.activity).nameRes)) {
    host.open(XgramAppIconsController(host.activity, host.tdlib))
  }
}

/** XGram's X or Telegram X's original glyph in the status bar, apart from the app icon. New notifications use it. */
private fun GroupScope.notificationIcon(host: XgramComposeHost) {
  val settings = XgramSettings.instance()
  val current = settings.notificationIcon()
  val options = listOf(
    s(R.string.XgramNotificationIconXgram) to XgramSettings.NOTIFICATION_ICON_XGRAM,
    s(R.string.XgramNotificationIconTelegramX) to XgramSettings.NOTIFICATION_ICON_TELEGRAM_X
  )
  value(R.id.btn_xgramNotificationIcon, s(R.string.XgramNotificationIcon), options.first { it.second == current }.first) {
    host.choose(
      ChoiceSpec(
        title = s(R.string.XgramNotificationIcon),
        info = s(R.string.XgramNotificationIconInfo),
        options = options,
        selected = current
      ) { icon ->
        settings.setNotificationIcon(icon)
      }
    )
  }
}

private fun GroupScope.emojiSet(host: XgramComposeHost, name: String) {
  // Telegram X's emoji set picker (with XGram's System set); its only row, no longer on Stickers and emoji too.
  value(R.id.btn_xgramEmojiSet, s(R.string.XgramEmoji), name) {
    host.open(SettingsCloudEmojiController(host.activity, host.tdlib))
  }
}

/**
 * App size (XgramAppSize): all of XGram smaller or bigger, confirmed, then the app restarts (Telegram X keeps measured
 * sizes for the whole process).
 */
private fun GroupScope.appSize(host: XgramComposeHost) {
  val saved = XgramSettings.instance().appSize()
  value(R.id.btn_xgramAppSize, s(R.string.XgramAppSize), XgramAppSize.name(saved)) {
    host.choose(
      ChoiceSpec(
        title = s(R.string.XgramAppSize),
        info = s(R.string.XgramAppSizeInfo),
        options = XgramAppSize.SIZES.map { XgramAppSize.name(it) to it },
        selected = saved
      ) { size ->
        if (size != saved) {
          host.confirm(
            ConfirmSpec(
              title = s(R.string.XgramAppSize),
              text = s(R.string.XgramAppSizeRestartText, "$size%"),
              confirm = s(R.string.AppUpdateRestart)
            ) {
              XgramSettings.instance().setAppSize(size)
              val context = host.activity
              org.thunderdog.challegram.tool.UI.post({ com.fahadali.xgram.XgramApp.restart(context) }, 300)
            }
          )
        }
      }
    )
  }
}

/**
 * The app font (XgramFonts, Android 8+): Google Sans Flex (the default), Google Sans Rounded or System, each option
 * with a preview line, both in its own font. A new font is confirmed, then the app restarts: Telegram X keeps its
 * paints and measured text for the whole process.
 */
private fun GroupScope.font(host: XgramComposeHost) {
  if (!XgramFonts.isAvailable()) {
    return
  }
  val saved = XgramSettings.instance().appFont()
  value(R.id.btn_xgramFont, s(R.string.XgramFont), XgramFonts.name(saved)) {
    val fonts = listOf(XgramFonts.FLEX, XgramFonts.ROUNDED, XgramFonts.SYSTEM)
    val preview = s(R.string.XgramFontPreview)
    host.choose(
      ChoiceSpec(
        title = s(R.string.XgramFont),
        info = s(R.string.XgramFontInfo),
        options = fonts.map { XgramFonts.name(it) to it },
        selected = saved,
        subtitles = fonts.map { preview },
        fonts = fonts.map { XgramFontFamilies.preview(it) }
      ) { font ->
        host.confirm(
          ConfirmSpec(
            title = s(R.string.XgramFont),
            text = s(R.string.XgramFontRestartText, XgramFonts.name(font)),
            confirm = s(R.string.AppUpdateRestart)
          ) {
            XgramFonts.apply(host.activity, font)
          }
        )
      }
    )
  }
}

/**
 * Use system fonts, Telegram X's (it was in Advanced): Roboto or the phone's font, for Font: System only, so it is shown
 * only then. A change is confirmed, then the app restarts, as Font above.
 */
private fun GroupScope.systemFonts(host: XgramComposeHost) {
  if (!XgramFonts.systemFontsApply()) {
    return
  }
  switch(R.id.btn_systemFonts, XgramR5Lists.label(R.string.UseSystemFonts), checked = Settings.instance().useSystemFonts()) { on ->
    if (!XgramFonts.restoreSystemFonts()) {
      host.confirm(
        ConfirmSpec(
          title = XgramR5Lists.label(R.string.UseSystemFonts),
          text = XgramFonts.systemFontsWarning(host.controller, on).toString(),
          confirm = s(R.string.AppUpdateRestart)
        ) {
          XgramFonts.applySystemFonts(host.activity, on)
        }
      )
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
  // Without it, Colors isn't on the page: the note says custom colors come with it
  description(if (XgramExpressive.isEnabled()) R.string.XgramExpressiveNote else R.string.XgramExpressiveNoteClassic)
  if (XgramExpressive.isEnabled() && !XgramSettings.instance().classicSettingsLayout()) {
    // The main Settings page: its sections as a list or as cards (XgramSettingsHome)
    group {
      buttons(
        R.id.btn_xgramSettingsHome, s(R.string.XgramSettingsHome),
        listOf(
          s(R.string.XgramSettingsHomeList) to XgramSettings.SETTINGS_HOME_LIST,
          s(R.string.XgramSettingsHomeCards) to XgramSettings.SETTINGS_HOME_CARDS
        ),
        selected = XgramSettings.instance().settingsHome()
      ) {
        XgramSettings.instance().setSettingsHome(it)
      }
    }
    description(R.string.XgramSettingsHomeInfo)
  }
}
