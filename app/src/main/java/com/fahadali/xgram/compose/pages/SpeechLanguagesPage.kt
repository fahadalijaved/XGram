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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.fahadali.xgram.chats.XgramSpeechPacks
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/** Voice to text › Offline languages: what TinyASR can hear, each a download. The same page in both designs. */
@Composable
fun SpeechLanguagesPage() {
  val host = LocalXgramHost.current
  DisposableEffect(Unit) {
    val onChange = Runnable { host.changed() } // a download goes on
    XgramSpeechPacks.addListener(onChange)
    onDispose { XgramSpeechPacks.removeListener(onChange) }
  }
  val languages = remember { XgramSpeechPacks.all() } // in the same order while the page is open
  SettingsPage(title = str(R.string.XgramSpeechLanguages), pinnedHeight = VOICE_PREVIEW, pinned = { VoiceToTextPreview() }) {
    description(R.string.XgramSpeechLanguagesInfo)
    group {
      for (code in languages) {
        switch(R.id.btn_xgramSpeechLanguage, XgramSpeechPacks.nameOf(code), XgramSpeechPacks.stateOf(code), checked = XgramSpeechPacks.isOn(code), key = code) {
          XgramSpeechPacks.set(code, it)
        }
      }
    }
  }
}
