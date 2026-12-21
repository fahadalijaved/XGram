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

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.activity.XgramActivity
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.ReorderRow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.reorderGroup
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.layout.XgramNavToolbar
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/**
 * Chat list > Navigation > Navigation bar (Expressive design): the floating navigation toolbar of narrow windows. A live
 * preview of it (the real pill and photo, a tap moves the selection), the switch and the colors, what scrolling down
 * does (the bar slides away, shrinks to its icons or folds into the tab on screen, XgramSettings.navScroll), the tabs
 * (up to 6, Chats always, in the user's order), where the profile photo goes (and whether a swipe on it switches
 * accounts, XgramAccountSwipe), whether the side menu stays, and a reset to XGram's layout (XgramSettings.resetNavBar).
 * Every change reaches the toolbar at once. Where the New chat button goes is Chat list > Navigation's New chat button
 * (XgramSettingDeps.newChatButton).
 */
@Composable
fun NavBarPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramBottomNavOption)) {
    val settings = XgramSettings.instance()
    // Without Expressive design the bar is Telegram X's flat bottom bar: its switch and its tabs only
    val expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled()

    if (expressive) item("navPreview") {
      AndroidView(
        factory = { XgramNavToolbar.newPreview(host.activity) },
        update = { preview ->
          host.version // read: the preview follows every change on this page
          preview.sync()
        },
        modifier = Modifier.fillMaxWidth().height(96.dp)
      )
    }

    group {
      switch(R.id.btn_xgramBottomNav, s(R.string.XgramBottomNavOption), s(if (expressive) R.string.XgramNavBarSub else R.string.XgramBottomNavOptionSub), checked = settings.bottomNav()) {
        settings.setBottomNav(it)
        updateToolbar(host)
      }
      if (expressive) buttons(
        R.id.btn_xgramNavBarStyle, s(R.string.XgramNavBarStyle),
        listOf(
          s(R.string.XgramNavBarStyleStandard) to XgramSettings.NAV_STYLE_STANDARD,
          s(R.string.XgramNavBarStyleVibrant) to XgramSettings.NAV_STYLE_VIBRANT
        ),
        selected = settings.navStyle()
      ) {
        settings.setNavStyle(it)
        updateToolbar(host)
      }
      // The look and the motion together: names under the icons, the pages following a finger along the bar
      if (expressive) switch(R.id.btn_xgramNavGlide, s(R.string.XgramNavGlide), s(R.string.XgramNavGlideSub), checked = settings.navGlide()) {
        settings.setNavGlide(it)
        updateToolbar(host)
      }
    }

    // What scrolling down a list does to the bar: it slides away, shrinks to its icons, or folds into the tab on screen
    val scrollMode = settings.navScroll()
    if (expressive) group {
      buttons(
        R.id.btn_xgramNavBarScroll, s(R.string.XgramNavBarScroll),
        listOf(
          s(R.string.XgramNavBarScrollHide) to XgramSettings.NAV_SCROLL_HIDE,
          s(R.string.XgramNavBarScrollShrink) to XgramSettings.NAV_SCROLL_SHRINK,
          s(R.string.XgramNavBarScrollCollapse) to XgramSettings.NAV_SCROLL_COLLAPSE
        ),
        selected = scrollMode
      ) {
        settings.setNavScroll(it)
        updateToolbar(host)
      }
    }
    if (expressive) description(
      when (scrollMode) {
        XgramSettings.NAV_SCROLL_SHRINK -> R.string.XgramNavBarScrollShrinkInfo
        XgramSettings.NAV_SCROLL_COLLAPSE -> R.string.XgramNavBarScrollCollapseInfo
        else -> R.string.XgramNavBarScrollHideInfo
      }
    )

    header(R.string.XgramNavBarTabs)
    val profileMode = settings.navProfile()
    val allKeys = XgramNavToolbar.orderedKeys()
    // Activity's row only while Activity is on (Activity and reminders)
    val activityOn = XgramActivity.isOn()
    val shownKeys = allKeys.filter { (it != PROFILE || (expressive && profileMode == XgramSettings.NAV_PROFILE_TAB)) && (it != ACTIVITY || activityOn) }
    val count = XgramNavToolbar.enabledTabCount()
    reorderGroup(
      key = "navTabs",
      id = R.id.btn_xgramNavBarTab,
      rows = shownKeys.map { key -> tabRow(settings, key, count) },
      onToggle = { key, on -> setTabOn(host, settings, key, on) }
    ) { keys ->
      // The profile's and Activity's places are kept while their rows are not shown (photo beside the bar, or off;
      // Activity off), in the order they had
      val order = keys.toMutableList()
      for (hidden in allKeys.filter { it == PROFILE || it == ACTIVITY }) {
        if (!order.contains(hidden)) {
          val index = allKeys.indexOf(hidden).coerceIn(0, order.size)
          order.add(index, hidden)
        }
      }
      XgramReorder.save(XgramReorder.NAV_BAR, order)
      updateToolbar(host)
    }
    description(if (expressive) R.string.XgramNavBarInfo else R.string.XgramNavBarClassicInfo)

    if (expressive) group {
      buttons(
        R.id.btn_xgramNavBarProfile, s(R.string.XgramNavBarProfile),
        listOf(
          s(R.string.XgramNavBarProfileButton) to XgramSettings.NAV_PROFILE_BUTTON,
          s(R.string.XgramNavBarProfileTab) to XgramSettings.NAV_PROFILE_TAB,
          s(R.string.XgramNavBarProfileOff) to XgramSettings.NAV_PROFILE_OFF
        ),
        selected = profileMode
      ) { mode ->
        setProfileMode(host, settings, mode)
      }
      // Up or down on the photo: the next or previous account, as in Google's apps (no photo with Your profile off)
      switch(
        R.id.btn_xgramNavAccountSwipe, s(R.string.XgramAccountSwipe),
        s(if (profileMode == XgramSettings.NAV_PROFILE_OFF) R.string.XgramAccountSwipeOff else R.string.XgramAccountSwipeSub),
        checked = settings.navAccountSwipe(), enabled = profileMode != XgramSettings.NAV_PROFILE_OFF
      ) {
        settings.setNavAccountSwipe(it)
        updateToolbar(host)
      }
    }
    if (expressive) description(if (settings.navAccountSwipe()) R.string.XgramNavBarProfileInfoSwipe else R.string.XgramNavBarProfileInfo)

    // No menu button and no edge swipe while the bar is shown: the side menu's items go to the chat list's overflow
    if (expressive) group {
      switch(
        R.id.btn_xgramNavBarHideDrawer, s(R.string.XgramNavBarHideDrawer), s(R.string.XgramNavBarHideDrawerSub),
        checked = settings.navHideDrawer()
      ) {
        settings.setNavHideDrawer(it)
        updateToolbar(host)
      }
    }
    // With Your profile off there is no photo to long press: the accounts are in the overflow menu too
    if (expressive) description(if (profileMode == XgramSettings.NAV_PROFILE_OFF) R.string.XgramNavBarHideDrawerInfoNoPhoto else R.string.XgramNavBarHideDrawerInfo)

    group {
      action(R.id.btn_xgramNavBarReset, s(R.string.XgramNavBarReset), icon = R.drawable.baseline_replay_24) {
        settings.resetNavBar()
        updateToolbar(host)
      }
    }
  }
}

private const val CHATS = "chats"
private const val PROFILE = "profile"
private const val ACTIVITY = "activity"

/**
 * One tab's row. Chats and the profile (shown only as a tab) have no switch: they only move. With 6 tabs on, the off
 * ones can't be turned on; with 2, the on ones (but Chats) can't be turned off.
 */
private fun tabRow(settings: XgramSettings, key: String, count: Int): ReorderRow {
  val dest = XgramNavToolbar.destOf(key)
  val title = XgramNavToolbar.tabTitle(key)
  val icon = XgramNavToolbar.tabIcon(key)
  if (key == CHATS || key == PROFILE) {
    return ReorderRow(key = key, title = title, icon = icon, checked = null)
  }
  val on = (settings.navTabs() and (1 shl dest)) != 0
  val atMax = !on && count >= XgramNavToolbar.MAX_TABS
  val atMin = on && count <= XgramNavToolbar.MIN_TABS
  val subtitle = when {
    atMax -> s(R.string.XgramNavBarMax)
    atMin -> s(R.string.XgramNavBarMin)
    dest == XgramNavToolbar.DEST_SAVED -> s(R.string.XgramNavBarSavedSub)
    else -> null
  }
  return ReorderRow(key = key, title = title, icon = icon, checked = on, enabled = !atMax && !atMin, subtitle = subtitle)
}

private fun setTabOn(host: XgramComposeHost, settings: XgramSettings, key: String, on: Boolean) {
  val dest = XgramNavToolbar.destOf(key)
  if (dest < 0 || key == CHATS || key == PROFILE) {
    return
  }
  val count = XgramNavToolbar.enabledTabCount()
  if ((on && count >= XgramNavToolbar.MAX_TABS) || (!on && count <= XgramNavToolbar.MIN_TABS)) {
    return
  }
  settings.setNavTabOn(dest, on)
  updateToolbar(host)
}

/** The photo as a tab while 6 tabs are on: the last of them (not Chats) makes room, and a toast says which. */
private fun setProfileMode(host: XgramComposeHost, settings: XgramSettings, mode: Int) {
  if (mode == settings.navProfile()) {
    return
  }
  if (mode == XgramSettings.NAV_PROFILE_TAB && XgramNavToolbar.enabledTabCount() >= XgramNavToolbar.MAX_TABS) {
    val last = XgramNavToolbar.orderedKeys().lastOrNull { key ->
      val dest = XgramNavToolbar.destOf(key)
      key != CHATS && key != PROFILE && dest >= 0 && (settings.navTabs() and (1 shl dest)) != 0 &&
        (key != ACTIVITY || XgramActivity.isOn()) // a tab only while Activity is on
    }
    if (last != null) {
      settings.setNavTabOn(XgramNavToolbar.destOf(last), false)
      UI.showToast(s(R.string.XgramNavBarMadeRoom, XgramNavToolbar.tabTitle(last)), Toast.LENGTH_SHORT)
    }
  }
  val leavingTab = settings.navProfile() == XgramSettings.NAV_PROFILE_TAB && mode != XgramSettings.NAV_PROFILE_TAB
  settings.setNavProfile(mode)
  if (leavingTab && XgramNavToolbar.enabledTabCount() < 2) {
    // The profile was the only tab beside Chats: Settings takes its place (as the bar would), and the page shows it
    settings.setNavTabOn(XgramNavToolbar.DEST_SETTINGS, true)
  }
  updateToolbar(host)
}

private fun updateToolbar(host: XgramComposeHost) {
  host.activity.xgramTwoPane()?.update()
}
