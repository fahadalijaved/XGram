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
import androidx.compose.ui.platform.LocalContext
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramCatchUpVoice
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Catch up: what makes the recap (Gemini Nano on the phone or Gemini with the key, and which model), how much it reads,
 * and the voice Listen reads it with. The classic look has the same rows (XgramSettingsController.buildMessages).
 */
@Composable
fun CatchUpPage() {
  val host = LocalXgramHost.current
  val context = LocalContext.current
  DisposableEffect(Unit) { onDispose { XgramCatchUpVoice.stopPreview() } }
  SettingsPage(title = str(R.string.XgramCatchUp)) {
    val settings = XgramSettings.instance()
    val engine = settings.catchUpEngine()
    val key = settings.geminiKey()
    val voice = settings.catchUpVoice()
    val usesGeminiVoice = voice == XgramSettings.CATCHUP_VOICE_GEMINI || (voice == XgramSettings.CATCHUP_VOICE_AUTO && key.isNotEmpty())

    header(R.string.XgramCatchUpHeaderRecap)
    group {
      value(R.id.btn_xgramCatchUpEngine, s(R.string.XgramCatchUpEngine), catchUpEngineName(engine)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCatchUpEngine),
            options = CATCHUP_ENGINES.map { catchUpEngineName(it) to it },
            subtitles = CATCHUP_ENGINES.map { s(catchUpEngineInfo(it)) },
            selected = engine
          ) { settings.setCatchUpEngine(it) }
        )
      }
      value(R.id.btn_xgramCatchUpModel, s(R.string.XgramCatchUpModel), speechModelName(settings.catchUpModel()), enabled = engine != XgramSettings.CATCHUP_PHONE) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCatchUpModel),
            options = CATCHUP_MODELS.map { speechModelName(it) to it },
            subtitles = CATCHUP_MODELS.map { s(catchUpModelInfo(it)) },
            selected = settings.catchUpModel()
          ) { settings.setCatchUpModel(it) }
        )
      }
      buttons(
        R.id.btn_xgramCatchUpRecent, s(R.string.XgramCatchUpRecent),
        CATCHUP_RECENT.map { it.toString() to it },
        selected = settings.catchUpRecent(),
        subtitle = s(R.string.XgramCatchUpRecentValue, settings.catchUpRecent())
      ) { settings.setCatchUpRecent(it) }
      value(R.id.btn_xgramCatchUpKey, s(R.string.XgramSpeechGeminiKey), if (key.isEmpty()) s(R.string.XgramSpeechGeminiKeyNone) else speechKeyMasked(key)) {
        host.prompt(PromptSpec(title = s(R.string.XgramSpeechGeminiKey), hint = s(R.string.XgramSpeechGeminiKeyHint), initial = key) { text ->
          settings.setGeminiKey(text)
        })
      }
    }
    description(R.string.XgramCatchUpRecapInfo)

    header(R.string.XgramCatchUpHeaderListen)
    group {
      value(R.id.btn_xgramCatchUpVoice, s(R.string.XgramCatchUpVoice), catchUpVoiceName(voice)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCatchUpVoice),
            options = CATCHUP_VOICES.map { catchUpVoiceName(it) to it },
            subtitles = CATCHUP_VOICES.map { s(catchUpVoiceInfo(it)) },
            selected = voice
          ) { settings.setCatchUpVoice(it) }
        )
      }
      value(R.id.btn_xgramCatchUpGeminiVoice, s(R.string.XgramCatchUpGeminiVoice), XgramCatchUpVoice.voiceName(settings.catchUpGeminiVoice()), enabled = usesGeminiVoice) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCatchUpGeminiVoice),
            options = XgramCatchUpVoice.VOICES.map { it.first to it.first },
            subtitles = XgramCatchUpVoice.VOICES.map { it.second },
            onPlay = { index, done -> XgramCatchUpVoice.playSample(XgramCatchUpVoice.VOICES[index].first) { if (!it) done() } },
            selected = settings.catchUpGeminiVoice()
          ) { picked ->
            settings.setCatchUpGeminiVoice(picked)
          }
        )
      }
      value(R.id.btn_xgramCatchUpTtsModel, s(R.string.XgramCatchUpTtsModel), catchUpTtsModelName(settings.catchUpTtsModel()), enabled = usesGeminiVoice) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramCatchUpTtsModel),
            options = CATCHUP_TTS_MODELS.map { catchUpTtsModelName(it) to it },
            subtitles = CATCHUP_TTS_MODELS.map { s(catchUpTtsModelInfo(it)) },
            selected = settings.catchUpTtsModel()
          ) { settings.setCatchUpTtsModel(it) }
        )
      }
      buttons(
        R.id.btn_xgramCatchUpSpeed, s(R.string.XgramCatchUpSpeed),
        CATCHUP_SPEEDS.map { catchUpSpeedName(it) to it },
        selected = settings.catchUpSpeed()
      ) { settings.setCatchUpSpeed(it) }
      action(R.id.btn_xgramCatchUpTry, s(R.string.XgramCatchUpTry), if (usesGeminiVoice) XgramCatchUpVoice.voiceName(settings.catchUpGeminiVoice()) else s(R.string.XgramCatchUpVoicePhone), icon = R.drawable.baseline_volume_up_24) {
        XgramCatchUpVoice.preview(context)
      }
    }
    description(R.string.XgramCatchUpListenInfo)
  }
}

private val CATCHUP_ENGINES = listOf(XgramSettings.CATCHUP_AUTO, XgramSettings.CATCHUP_PHONE, XgramSettings.CATCHUP_GEMINI)
private val CATCHUP_MODELS = listOf(XgramSettings.GEMINI_FLASH_LITE, XgramSettings.GEMINI_FLASH, XgramSettings.GEMINI_PRO)
private val CATCHUP_RECENT = listOf(50, 100, 200)
private val CATCHUP_VOICES = listOf(XgramSettings.CATCHUP_VOICE_AUTO, XgramSettings.CATCHUP_VOICE_GEMINI, XgramSettings.CATCHUP_VOICE_PHONE)
private val CATCHUP_TTS_MODELS = listOf(XgramSettings.CATCHUP_TTS_FLASH, XgramSettings.CATCHUP_TTS_FLASH_LITE)
private val CATCHUP_SPEEDS = listOf(XgramSettings.CATCHUP_SPEED_SLOW, XgramSettings.CATCHUP_SPEED_NORMAL, XgramSettings.CATCHUP_SPEED_FAST)

fun catchUpEngineName(engine: Int): String = s(
  when (engine) {
    XgramSettings.CATCHUP_PHONE -> R.string.XgramCatchUpEnginePhone
    XgramSettings.CATCHUP_GEMINI -> R.string.XgramCatchUpEngineGemini
    else -> R.string.XgramCatchUpEngineAuto
  }
)

fun catchUpEngineInfo(engine: Int): Int = when (engine) {
  XgramSettings.CATCHUP_PHONE -> R.string.XgramCatchUpEnginePhoneInfo
  XgramSettings.CATCHUP_GEMINI -> R.string.XgramCatchUpEngineGeminiInfo
  else -> R.string.XgramCatchUpEngineAutoInfo
}

fun catchUpModelInfo(model: String): Int = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> R.string.XgramSpeechModelLiteInfo
  XgramSettings.GEMINI_PRO -> R.string.XgramSpeechModelProInfo
  else -> R.string.XgramSpeechModelFlashInfo
}

fun catchUpVoiceName(voice: Int): String = s(
  when (voice) {
    XgramSettings.CATCHUP_VOICE_GEMINI -> R.string.XgramCatchUpVoiceGemini
    XgramSettings.CATCHUP_VOICE_PHONE -> R.string.XgramCatchUpVoicePhone
    else -> R.string.XgramCatchUpVoiceAuto
  }
)

fun catchUpVoiceInfo(voice: Int): Int = when (voice) {
  XgramSettings.CATCHUP_VOICE_GEMINI -> R.string.XgramCatchUpVoiceGeminiInfo
  XgramSettings.CATCHUP_VOICE_PHONE -> R.string.XgramCatchUpVoicePhoneInfo
  else -> R.string.XgramCatchUpVoiceAutoInfo
}

fun catchUpTtsModelName(model: String): String = when (model) {
  XgramSettings.CATCHUP_TTS_FLASH -> s(R.string.XgramCatchUpTtsFlash)
  XgramSettings.CATCHUP_TTS_FLASH_LITE -> s(R.string.XgramCatchUpTtsFlashLite)
  else -> model
}

fun catchUpTtsModelInfo(model: String): Int =
  if (model == XgramSettings.CATCHUP_TTS_FLASH_LITE) R.string.XgramCatchUpTtsFlashLiteInfo else R.string.XgramCatchUpTtsFlashInfo

fun catchUpSpeedName(speed: Int): String = s(
  when (speed) {
    XgramSettings.CATCHUP_SPEED_SLOW -> R.string.XgramCatchUpSpeedSlow
    XgramSettings.CATCHUP_SPEED_FAST -> R.string.XgramCatchUpSpeedFast
    else -> R.string.XgramCatchUpSpeedNormal
  }
)
