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

import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.chats.XgramMyWords
import com.fahadali.xgram.chats.XgramSpeechPacks
import com.fahadali.xgram.chats.XgramTidy
import com.fahadali.xgram.chats.XgramTidyRules
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.tool.Intents
import org.thunderdog.challegram.tool.UI

/** Voice to text: the engine that turns voice messages into text, and Gemini's key and model. */
@Composable
fun VoiceToTextPage() {
  val host = LocalXgramHost.current
  // Gemini Nano is offered only where the phone has it
  var hasNano by remember { mutableStateOf(XgramTidy.phoneCan()) }
  LaunchedEffect(Unit) { XgramTidy.checkPhone { hasNano = XgramTidy.phoneCan() } }
  SettingsPage(title = str(R.string.XgramSpeechTitle), pinnedHeight = VOICE_PREVIEW, pinned = { VoiceToTextPreview() }) {
    val settings = XgramSettings.instance()
    val engine = settings.speechEngine()
    val key = settings.geminiKey()
    val model = settings.speechGeminiModel()

    header(R.string.XgramSpeechHeaderEngine)
    group {
      value(R.id.btn_xgramSpeechEngine, s(R.string.XgramSpeechEngine), speechEngineName(engine)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramSpeechEngine),
            options = ENGINES.map { speechEngineName(it) to it },
            subtitles = ENGINES.map { s(speechEngineInfo(it)) },
            selected = engine
          ) { picked ->
            settings.setSpeechEngine(picked)
            if (picked == XgramSettings.SPEECH_TINY && !XgramSpeechPacks.hasAny()) host.openPage(XgramPage.SPEECH_LANGUAGES)
          }
        )
      }
      link(R.id.btn_xgramSpeechLanguages, s(R.string.XgramSpeechLanguages), XgramSpeechPacks.summary()) {
        host.openPage(XgramPage.SPEECH_LANGUAGES)
      }
      switch(R.id.btn_xgramLiveCaptions, s(R.string.XgramLiveCaptions), s(R.string.XgramLiveCaptionsSub), checked = settings.liveCaptions()) {
        settings.setLiveCaptions(it)
      }
      switch(R.id.btn_xgramSpeechOwn, s(R.string.XgramSpeechOwn), s(speechOwnSub()), checked = settings.transcribeOwn()) {
        settings.setTranscribeOwn(it)
      }
    }
    description(s(speechEngineInfo(engine)) + if (engine == XgramSettings.SPEECH_GEMINI && key.isEmpty()) "\n\n" + s(R.string.XgramSpeechGeminiKeyBelow) else "", "engineInfo")

    header(R.string.XgramTidyHeader)
    val tidyEngine = settings.tidyEngine()
    group {
      switch(R.id.btn_xgramTidySpeech, s(R.string.XgramTidy), s(R.string.XgramTidySub), checked = settings.tidySpeech()) {
        settings.setTidySpeech(it)
      }
      value(R.id.btn_xgramTidyEngine, s(R.string.XgramTidyEngine), tidyEngineName(tidyEngine)) {
        val engines = tidyEngines(hasNano)
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramTidyEngine),
            options = engines.map { tidyEngineName(it) to it },
            subtitles = engines.map { s(tidyEngineInfo(it)) },
            selected = tidyEngine
          ) { picked ->
            pickTidyEngine(picked)
          }
        )
      }
      switch(R.id.btn_xgramTidyPhoneFirst, s(R.string.XgramTidyFirst), s(tidyFirstSub()), checked = settings.phoneHearsFirst(), enabled = XgramTidy.canPhoneHearFirst()) {
        settings.setPhoneHearsFirst(it)
      }
      switch(R.id.btn_xgramTidyLatin, s(R.string.XgramTidyLatin), tidyLatinSub(), checked = settings.writeLatin(), enabled = settings.canWriteLatin()) {
        settings.setWriteLatin(it)
      }
      link(R.id.btn_xgramMyWords, s(R.string.XgramMyWords), XgramMyWords.summary()) {
        host.openPage(XgramPage.MY_WORDS)
      }
    }
    description(s(R.string.XgramTidyInfo) + "\n\n" + tidyEngineNote(tidyEngine), "tidyInfo")

    header(R.string.XgramSpeechGemini)
    group {
      value(R.id.btn_xgramSpeechGeminiKey, s(R.string.XgramSpeechGeminiKey), if (key.isEmpty()) s(R.string.XgramSpeechGeminiKeyNone) else speechKeyMasked(key)) {
        host.prompt(PromptSpec(title = s(R.string.XgramSpeechGeminiKey), hint = s(R.string.XgramSpeechGeminiKeyHint), initial = key) { text ->
          settings.setGeminiKey(text)
        })
      }
      value(R.id.btn_xgramSpeechGeminiModel, s(R.string.XgramSpeechGeminiModel), speechModelName(model)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramSpeechGeminiModel),
            options = MODELS.map { speechModelName(it) to it },
            subtitles = MODELS.map { s(modelInfo(it)) },
            selected = model
          ) { picked ->
            settings.setSpeechGeminiModel(picked)
          }
        )
      }
      link(R.id.btn_xgramSpeechGeminiGetKey, s(R.string.XgramSpeechGeminiGetKey), "aistudio.google.com/apikey") {
        Intents.openLink("https://aistudio.google.com/apikey")
      }
      if (key.isNotEmpty()) {
        action(R.id.btn_xgramSpeechGeminiRemove, s(R.string.XgramSpeechGeminiRemove), destructive = true) {
          host.confirm(ConfirmSpec(text = s(R.string.XgramSpeechGeminiRemoveInfo), confirm = s(R.string.XgramSpeechGeminiRemove), destructive = true) {
            settings.setGeminiKey("")
          })
        }
      }
    }
    description(R.string.XgramSpeechGeminiInfo)
  }
}

private val ENGINES = listOf(XgramSettings.SPEECH_AUTO, XgramSettings.SPEECH_TELEGRAM, XgramSettings.SPEECH_TINY, XgramSettings.SPEECH_PHONE, XgramSettings.SPEECH_GEMINI)
private val MODELS = listOf(XgramSettings.GEMINI_FLASH_LITE, XgramSettings.GEMINI_FLASH, XgramSettings.GEMINI_PRO)

fun speechEngineName(engine: Int): String = s(
  when (engine) {
    XgramSettings.SPEECH_TELEGRAM -> R.string.XgramSpeechTelegram
    XgramSettings.SPEECH_TINY -> R.string.XgramSpeechTiny
    XgramSettings.SPEECH_PHONE -> R.string.XgramSpeechPhone
    XgramSettings.SPEECH_GEMINI -> R.string.XgramSpeechGemini
    else -> R.string.XgramSpeechAuto
  }
)

fun speechEngineInfo(engine: Int): Int = when (engine) {
  XgramSettings.SPEECH_TELEGRAM -> R.string.XgramSpeechTelegramInfo
  XgramSettings.SPEECH_TINY -> R.string.XgramSpeechTinyInfo
  XgramSettings.SPEECH_PHONE -> R.string.XgramSpeechPhoneInfo
  XgramSettings.SPEECH_GEMINI -> R.string.XgramSpeechGeminiEngineInfo
  else -> R.string.XgramSpeechAutoInfo
}

// For the classic page too

fun speechOwnSub(): Int = if (XgramSettings.instance().wordsStayHere()) R.string.XgramSpeechOwnSub else R.string.XgramSpeechOwnSubCloud

/** Not to be translated: what the switch below writes, and what it is without it. */
internal const val LATIN_EXAMPLE = "Kya haal hai?"
internal const val USUAL_EXAMPLE = "کیا حال ہے؟"

fun tidyLatinSub(): String = Lang.getString(R.string.XgramTidyLatinSub, LATIN_EXAMPLE.lowercase().dropLast(1))

// Tidy up what you say

fun tidyFirstSub(): Int = if (!XgramTidy.canPhoneHearFirst()) R.string.XgramTidyFirstNeeds else if (XgramTidy.geminiHears()) R.string.XgramTidyFirstSub else R.string.XgramTidyFirstSubWords

fun tidyEngines(hasNano: Boolean): IntArray =
  if (hasNano || XgramSettings.instance().tidyEngine() == XgramSettings.TIDY_PHONE) intArrayOf(XgramSettings.TIDY_AUTO, XgramSettings.TIDY_XGRAM, XgramSettings.TIDY_GEMINI, XgramSettings.TIDY_PHONE, XgramSettings.TIDY_TELEGRAM)
  else intArrayOf(XgramSettings.TIDY_AUTO, XgramSettings.TIDY_XGRAM, XgramSettings.TIDY_GEMINI, XgramSettings.TIDY_TELEGRAM)

fun tidyEngineName(engine: Int): String = s(
  when (engine) {
    XgramSettings.TIDY_GEMINI -> R.string.XgramSpeechGemini
    XgramSettings.TIDY_TELEGRAM -> R.string.XgramTidyTelegram
    XgramSettings.TIDY_PHONE -> R.string.XgramTidyPhone
    XgramSettings.TIDY_XGRAM -> R.string.XgramHub
    else -> R.string.XgramSpeechAuto
  }
)

fun tidyEngineInfo(engine: Int): Int = when (engine) {
  XgramSettings.TIDY_GEMINI -> R.string.XgramTidyGeminiInfo
  XgramSettings.TIDY_TELEGRAM -> R.string.XgramTidyTelegramInfo
  XgramSettings.TIDY_PHONE -> R.string.XgramTidyPhoneInfo
  XgramSettings.TIDY_XGRAM -> R.string.XgramTidyXgramInfo
  else -> R.string.XgramTidyAutoInfo
}

/** Under the rows: what the chosen one does, and that Gemini still needs its key, or hears you itself. */
/** English, German and the others XGram tidies up by itself, by their names. */
private fun tidyLanguages(): String = XgramTidyRules.languages().map { XgramSpeechPacks.nameOf(it) }.sortedWith(java.text.Collator.getInstance(Lang.locale())).joinToString(Lang.getConcatSeparator())

fun tidyEngineNote(engine: Int): String =
  s(tidyEngineInfo(engine)) + (if (engine == XgramSettings.TIDY_XGRAM) " " + s(R.string.XgramTidyXgramLanguages, tidyLanguages()) else "") +
    if (engine == XgramSettings.TIDY_GEMINI && XgramSettings.instance().geminiKey().isEmpty()) " " + s(R.string.XgramSpeechGeminiKeyBelow)
  else if (XgramTidy.phoneHearsFirst()) "\n\n" + s(R.string.XgramTidyFirstInfo)
  else if (XgramTidy.geminiHears()) "\n\n" + s(R.string.XgramTidyHears) else ""

fun pickTidyEngine(engine: Int) {
  XgramSettings.instance().setTidyEngine(engine)
  if (engine == XgramSettings.TIDY_PHONE && XgramTidy.preparePhone()) UI.showToast(R.string.XgramTidyPhoneGet, Toast.LENGTH_LONG)
}

fun speechModelName(model: String): String = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> s(R.string.XgramSpeechModelLite)
  XgramSettings.GEMINI_FLASH -> s(R.string.XgramSpeechModelFlash)
  XgramSettings.GEMINI_PRO -> s(R.string.XgramSpeechModelPro)
  else -> model
}

private fun modelInfo(model: String): Int = when (model) {
  XgramSettings.GEMINI_FLASH_LITE -> R.string.XgramSpeechModelLiteInfo
  XgramSettings.GEMINI_PRO -> R.string.XgramSpeechModelProInfo
  else -> R.string.XgramSpeechModelFlashInfo
}

/** The key's start and end only, so it can be recognized without showing it. */
fun speechKeyMasked(key: String): String = if (key.length <= 10) "••••" else key.take(4) + "••••" + key.takeLast(4)
