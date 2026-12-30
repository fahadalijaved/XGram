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
import androidx.compose.runtime.DisposableEffect
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramDoubleTapReaction
import com.fahadali.xgram.chats.XgramSwipeActions
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.GroupScope
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Chats and messages > Gestures: what a swipe on a message and a double tap do, under a small chat to try them on. Every
 * choice plays there once as it is made.
 */
@Composable
fun GesturesPage() {
  val host = LocalXgramHost.current
  // Double tap reaction and Quick reactions in swipes: their rows name the reactions, read again once those are loaded
  // (checked after every change and focus, so a reaction picked in the grid or on another device is loaded too)
  DisposableEffect(host.tdlib, host.version) {
    var active = true
    val changed = Runnable {
      if (active) {
        host.changed()
      }
    }
    XgramDoubleTapReaction.load(host.tdlib, changed)
    XgramDoubleTapReaction.loadQuick(host.tdlib, changed)
    onDispose { active = false }
  }
  SettingsPage(title = str(R.string.XgramHeaderGestures), pinnedHeight = GESTURES_PREVIEW, pinned = { GesturesPreview() }) {
    val settings = XgramSettings.instance()
    group {
      swipe(host, R.id.btn_xgramSwipeLeft, R.string.XgramSwipeLeft, toRight = false)
      swipe(host, R.id.btn_xgramSwipeRight, R.string.XgramSwipeRight, toRight = true)
      // Telegram X's Swipe actions and Quick Reaction: what else the two swipes offer
      val builtIn = XgramSwipeActions.builtIn()
      value(R.id.btn_chatSwipes, s(R.string.XgramSwipeBuiltIn), XgramSwipeActions.builtInName(builtIn)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramSwipeBuiltIn),
            info = s(R.string.XgramSwipeBuiltInInfo),
            options = XgramSwipeActions.BUILT_IN_CHOICES.map { XgramSwipeActions.builtInName(it) to it },
            selected = builtIn
          ) { picked ->
            XgramSwipeActions.setBuiltIn(picked)
          }
        )
      }
      value(R.id.btn_quick_reaction, s(R.string.XgramSwipeReactions), XgramDoubleTapReaction.quickValue(host.tdlib)) {
        host.open(XgramDoubleTapReaction.newQuickPicker(host.activity, host.tdlib))
      }
    }
    description(R.string.XgramSwipeInfo)
    group {
      // Double tap on a message: one action for received messages, one for your own (Edit only there); with one set,
      // a single tap opens the menu a moment later
      doubleTap(host, settings, R.id.btn_xgramDoubleTapReact, R.string.XgramDoubleTapReceived, own = false)
      doubleTap(host, settings, R.id.btn_xgramDoubleTapOwn, R.string.XgramDoubleTapOwn, own = true)
      // Double tap reaction: the account's default reaction (TdApi.SetDefaultReactionType), picked in Telegram X's
      // reaction grid (one choice); what a double tap sends first
      val reactionReason = XgramSettingDeps.doubleTapReactionReason()
      value(
        R.id.btn_xgramDoubleTapReaction, s(R.string.XgramDoubleTapReaction),
        if (reactionReason != 0) s(reactionReason) else XgramDoubleTapReaction.rowValue(host.tdlib), enabled = reactionReason == 0
      ) {
        host.open(XgramDoubleTapReaction.newPicker(host.activity, host.tdlib))
      }
      // Select text without the menu: a long press on text that moves selects (XgramTextSelection)
      switch(R.id.btn_xgramTextSelectDrag, s(R.string.XgramSelTextDrag), s(R.string.XgramSelTextDragSub), checked = settings.textSelectDrag()) {
        settings.setTextSelectDrag(it)
      }
      switch(R.id.btn_xgramTapTimeDetails, s(R.string.XgramTapTimeDetails), s(R.string.XgramTapTimeDetailsSub), checked = settings.tapTimeForDetails()) {
        settings.setTapTimeForDetails(it)
      }
      // In the video viewer: 2x while a finger is on the video, a slide for another speed (XgramHoldSpeed)
      switch(R.id.btn_xgramHoldVideoSpeed, s(R.string.XgramHoldSpeed), s(R.string.XgramHoldSpeedSub), checked = settings.holdVideoSpeed()) {
        settings.setHoldVideoSpeed(it)
      }
    }
  }
}

/** Double tap on a received message or on your own: the action it takes, picked in a sheet. */
private fun GroupScope.doubleTap(host: XgramComposeHost, settings: XgramSettings, id: Int, @StringRes title: Int, own: Boolean) {
  val current = settings.doubleTapAction(own)
  val actions = if (own) XgramSwipeActions.DOUBLE_TAP_OWN else XgramSwipeActions.DOUBLE_TAP_RECEIVED
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = actions.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        settings.setDoubleTapAction(own, action)
      }
    )
  }
}

/** Swipe left or right: the action a swipe on a message takes, picked in a sheet. */
private fun GroupScope.swipe(host: XgramComposeHost, id: Int, @StringRes title: Int, toRight: Boolean) {
  val current = XgramSwipeActions.current(host.tdlib, toRight)
  value(id, s(title), XgramSwipeActions.name(current)) {
    host.choose(
      ChoiceSpec(
        title = s(title),
        options = XgramSwipeActions.ACTIONS.map { XgramSwipeActions.name(it) to it },
        selected = current
      ) { action ->
        XgramSwipeActions.set(toRight, action)
      }
    )
  }
}
