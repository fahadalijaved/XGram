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

import com.fahadali.xgram.chats.XgramUrduText
import androidx.compose.runtime.Composable
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramInputButtonsController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/** Message box buttons: which buttons the message box shows. Open chats update at once. */
@Composable
fun InputButtonsPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramInputButtons), pinnedHeight = INPUT_BUTTONS_PREVIEW, pinned = { InputButtonsPreview() }) {
    val settings = XgramSettings.instance()

    description(R.string.XgramInputButtonsInfo)
    group {
      XgramInputButtonsController.KEYS.forEachIndexed { index, key ->
        switch(
          R.id.btn_xgramInputButton, s(XgramInputButtonsController.NAMES[index]),
          icon = XgramInputButtonsController.ICONS[index], checked = XgramInputButtonsController.isShown(key, host.tdlib.hasPremium()), key = key
        ) {
          XgramInputButtonsController.setShown(host.tdlib, key, it)
        }
      }
    }
    // The note is about the buttons above (commands, camera, scheduled), so it stays under them
    description(R.string.XgramInputButtonsNote)
    group {
      switch(
        R.id.btn_xgramInputAttachTyping, s(R.string.XgramInputAttachTyping), subtitle = s(R.string.XgramInputAttachTypingInfo),
        icon = R.drawable.deproko_baseline_attach_26, checked = settings.inputAttachWhileTyping()
      ) {
        settings.setInputAttachWhileTyping(it)
      }
      switch(
        R.id.btn_xgramQuickResults, s(R.string.XgramQuickResults), subtitle = s(R.string.XgramQuickResultsInfo),
        icon = R.drawable.baseline_auto_awesome_24, checked = settings.quickResults()
      ) {
        settings.setQuickResults(it)
      }
      link(R.id.btn_xgramQuickResultsHelp, s(R.string.XgramQuickHelp), s(R.string.XgramQuickHelpSub), icon = R.drawable.baseline_help_24) {
        host.openPage(XgramPage.QUICK_RESULTS)
      }
      switch(
        R.id.btn_xgramHoldQuickSend, s(R.string.XgramHoldQuickSend), subtitle = s(R.string.XgramHoldQuickSendInfo),
        icon = R.drawable.baseline_gesture_24, checked = settings.holdQuickSend()
      ) {
        settings.setHoldQuickSend(it)
      }
    }
    header(R.string.XgramUrduHeader)
    group {
      switch(R.id.btn_xgramUrduToUrdu, s(R.string.XgramUrduToUrdu), s(R.string.XgramUrduToUrduSub), checked = settings.urduToUrdu()) {
        settings.setUrduToUrdu(it)
        XgramUrduText.prepare()
      }
      switch(R.id.btn_xgramUrduToRoman, s(R.string.XgramUrduToRoman), s(R.string.XgramUrduToRomanSub), checked = settings.urduToRoman()) {
        settings.setUrduToRoman(it)
        XgramUrduText.prepare()
      }
    }
    description(R.string.XgramUrduInfo)
    header(R.string.XgramComposerSize)
    group {
      val size = settings.composerSize()
      radio(R.id.btn_xgramComposerSizeCompact, s(R.string.XgramComposerSizeCompact), selected = size == XgramSettings.COMPOSER_COMPACT) {
        settings.setComposerSize(XgramSettings.COMPOSER_COMPACT)
      }
      radio(R.id.btn_xgramComposerSizeComfortable, s(R.string.XgramComposerSizeComfortable), selected = size == XgramSettings.COMPOSER_COMFORTABLE) {
        settings.setComposerSize(XgramSettings.COMPOSER_COMFORTABLE)
      }
      radio(R.id.btn_xgramComposerSizeLarge, s(R.string.XgramComposerSizeLarge), selected = size == XgramSettings.COMPOSER_LARGE) {
        settings.setComposerSize(XgramSettings.COMPOSER_LARGE)
      }
    }
    description(R.string.XgramComposerSizeInfo)
  }
}
