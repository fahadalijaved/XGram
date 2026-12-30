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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramAutoTranslate
import com.fahadali.xgram.chats.XgramTidy
import com.fahadali.xgram.chats.XgramTidyRules
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import kotlinx.coroutines.delay
import org.thunderdog.challegram.R

internal val VOICE_PREVIEW = 236.dp

private val WAVE = intArrayOf(5, 9, 14, 8, 18, 24, 15, 10, 20, 26, 17, 9, 13, 22, 16, 7, 12, 19, 25, 14, 8, 11, 6)

/** A voice message with its text, and who writes it. With live captions the words come as they are said. */
@Composable
internal fun VoiceToTextPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val engine = settings.speechEngine()
  val isLive = settings.liveCaptions()
  // Telegram AI fixes the sentence, the others also take the correction in it; XGram's own rules do right here what they do
  var asked by remember { mutableIntStateOf(0) } // whether the phone has Gemini Nano comes a moment later
  LaunchedEffect(Unit) { XgramTidy.checkPhone { asked++ } }
  val isThorough = remember(asked, settings.tidyEngine(), settings.geminiKey()) { XgramTidy.isThorough() }
  val asSaid = s(R.string.XgramTidyPictureSaid)
  val tidied = if (!settings.tidySpeech()) asSaid else if (isThorough) s(R.string.XgramTidyPictureTidy) else if (XgramTidy.isByRules()) XgramTidyRules.tidy(asSaid, listOf(XgramAutoTranslate.base(XgramAutoTranslate.appLanguage()))) else s(R.string.XgramTidyPictureFixed)
  val isPhoneFirst = XgramTidy.phoneHearsFirst()
  val words = s(R.string.XgramTextIconsText1).split(' ')
  // With live captions the message is being played, half way; without, its whole text is there after you ask for it
  val half = (words.size + 1) / 2
  var said by remember { mutableIntStateOf(if (isLive) half else words.size) }
  val seen = remember { arrayOf(isLive) }
  LaunchedEffect(isLive) {
    if (seen[0] != isLive) {
      seen[0] = isLive
      if (isLive) {
        for (i in 0..half) {
          said = i
          delay(260)
        }
      }
    }
    said = if (isLive) half else words.size
  }
  Picture(VOICE_PREVIEW, s(R.string.XgramVoicePreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
      Column(Modifier.from(R.id.btn_xgramLiveCaptions, bubbleShape()).background(scheme.surface).padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(Modifier.size(40.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(if (isLive) R.drawable.baseline_pause_36_white else R.drawable.baseline_play_arrow_36_white), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(26.dp))
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            WAVE.forEachIndexed { i, height ->
              val color by animateColorAsState(if (!isLive || i < WAVE.size * said / words.size) scheme.primary else scheme.outlineVariant, MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramWave")
              Box(Modifier.size(3.dp, height.dp).background(color, CircleShape))
            }
          }
          Text("0:03", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        Text(
          buildAnnotatedString {
            append(words.take(said).joinToString(" "))
            // The room the whole text takes, so the bubble doesn't grow with every word
            withStyle(SpanStyle(color = scheme.onSurface.copy(alpha = 0f))) { append(words.drop(said).joinToString("") { " $it" }) }
          },
          style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2, modifier = Modifier.padding(start = 6.dp)
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.from(R.id.btn_xgramSpeechEngine, CircleShape).background(scheme.surface).padding(start = 10.dp, end = 14.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          val icon = when (engine) {
            XgramSettings.SPEECH_TELEGRAM -> R.drawable.deproko_baseline_send_24
            XgramSettings.SPEECH_PHONE, XgramSettings.SPEECH_TINY -> R.drawable.xgram_m3e_r4pre_device_phone_24
            else -> R.drawable.baseline_auto_awesome_24
          }
          Icon(tgxIcon(icon), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
          Text(speechEngineName(engine), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
        }
        // A recording that waits to be sent: its words, or the button that asks for them
        Crossfade(
          settings.transcribeOwn(), Modifier.weight(1f, fill = false).from(R.id.btn_xgramSpeechOwn, CircleShape).background(scheme.surface).padding(horizontal = 14.dp).height(32.dp),
          animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramOwn"
        ) { own ->
          Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            Text(
              if (own) "“" + s(R.string.XgramTextIconsText1) + "”" else s(R.string.XgramVoiceTranscribe),
              style = MaterialTheme.typography.labelLarge, color = if (own) scheme.onSurface else scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
          }
        }
        // Urdu in its own letters, or as people type it
        if (settings.canWriteLatin()) {
          Crossfade(
            settings.writeLatin(), Modifier.from(R.id.btn_xgramTidyLatin, CircleShape).background(scheme.surface).padding(horizontal = 14.dp).height(32.dp),
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramLatin"
          ) { latin ->
            Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
              Text(if (latin) LATIN_EXAMPLE else USUAL_EXAMPLE, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
            }
          }
        }
      }
      // The message box after a dictation: the words as they came, or tidied up
      Row(
        Modifier.fillMaxWidth().from(R.id.btn_xgramTidySpeech, CircleShape).background(scheme.surface).padding(start = 14.dp, end = 6.dp).height(44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Crossfade(tidied, Modifier.weight(1f), animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramTidy") { text ->
          val tidy = text != asSaid
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Your phone listens first: it hears, then Gemini writes
            Row(verticalAlignment = Alignment.CenterVertically) {
              AnimatedVisibility(
                tidy && isPhoneFirst,
                enter = expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
              ) {
                Icon(
                  tgxIcon(R.drawable.xgram_m3e_r4pre_device_phone_24), contentDescription = null, tint = scheme.primary,
                  modifier = Modifier.padding(end = 4.dp).from(R.id.btn_xgramTidyPhoneFirst, CircleShape).size(20.dp)
                )
              }
              Icon(
                tgxIcon(if (tidy) R.drawable.baseline_auto_awesome_24 else R.drawable.baseline_mic_24), contentDescription = null,
                tint = if (tidy) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
              )
            }
            Text(
              text,
              style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
          }
        }
        Box(Modifier.size(32.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.deproko_baseline_send_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}
