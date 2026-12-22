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
import com.fahadali.xgram.alerts.XgramKeywordAlerts
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Notifications and sounds › Keyword alerts: words that notify in muted chats too (com.fahadali.xgram.alerts). The same
 * rows as the classic page.
 */
@Composable
fun KeywordAlertsPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramKeywords)) {
    val settings = XgramSettings.instance()
    val reason = XgramSettingDeps.keywordReason()
    group {
      mainSwitch(R.id.btn_xgramKeywordAlerts, s(R.string.XgramKeywordsUse), s(R.string.XgramKeywordsUseSub), checked = settings.keywordAlerts()) {
        settings.setKeywordAlerts(it)
      }
    }

    header(R.string.XgramKeywordsWords)
    group {
      action(R.id.btn_xgramKeywordAdd, s(R.string.XgramKeywordsAdd), icon = R.drawable.baseline_add_24) {
        host.prompt(
          PromptSpec(title = s(R.string.XgramKeywordsAdd), hint = s(R.string.XgramKeywordsHint), confirm = s(R.string.Save)) { text ->
            settings.addKeyword(text)
          }
        )
      }
      for (word in settings.keywords()) {
        // The user's own words: one row each, tap to remove
        action(R.id.btn_xgramKeyword, word, key = word) {
          host.confirm(
            ConfirmSpec(text = word, confirm = s(R.string.XgramKeywordsRemove), destructive = true) {
              settings.removeKeyword(word)
            }
          )
        }
      }
    }
    description(R.string.XgramKeywordsWordsInfo)

    group {
      switch(
        R.id.btn_xgramKeywordChannels, s(R.string.XgramKeywordsChannels), s(if (reason != 0) reason else R.string.XgramKeywordsChannelsSub),
        checked = settings.keywordChannels(), enabled = reason == 0
      ) {
        settings.setKeywordChannels(it)
      }
      link(R.id.btn_xgramKeywordSound, s(R.string.XgramKeywordsSound), s(R.string.XgramKeywordsSoundSub)) {
        XgramKeywordAlerts.openSoundSettings(host.activity)
      }
    }
    description(R.string.XgramKeywordsInfo)
  }
}
