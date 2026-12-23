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

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import com.fahadali.xgram.chats.XgramQuickResults
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.thunderdog.challegram.R

/**
 * Message box buttons › What you can type: everything Quick results answers, each with an example. The answers come from
 * XgramQuickResults itself, so the page can't promise what doesn't work; currencies have none here (they need the rates,
 * and looking at this page downloads nothing). The same page in both designs.
 */
@Composable
fun QuickResultsPage() {
  val is24Hour = DateFormat.is24HourFormat(LocalXgramHost.current.activity)
  fun answer(example: String): String? = XgramQuickResults.compute(example, is24Hour, null)?.display

  SettingsPage(title = str(R.string.XgramQuickHelp)) {
    description(R.string.XgramQuickHelpInfo)

    header(R.string.XgramQuickHelpSums)
    group {
      for (example in SUMS) {
        info(0, example, answer(example), key = example)
      }
      info(0, "=sqrt(16)", s(R.string.XgramQuickHelpFunctions, answer("=sqrt(16)") ?: ""), key = "functions")
    }
    description(R.string.XgramQuickHelpSumsInfo)

    header(R.string.XgramQuickHelpUnits)
    group {
      for ((example, units) in UNITS) {
        info(0, example, listOfNotNull(answer(example), s(units)).joinToString("\n"), key = example)
      }
    }
    description(R.string.XgramQuickHelpUnitsInfo)

    header(R.string.XgramQuickHelpCurrency)
    group {
      for ((example, about) in CURRENCIES) {
        info(0, example, s(about), key = example)
      }
    }
    description(R.string.XgramQuickHelpCurrencyInfo)

    header(R.string.XgramQuickHelpTime)
    group {
      for (example in TIMES) {
        info(0, example, answer(example), key = example)
      }
    }
    description(R.string.XgramQuickHelpTimeInfo)
  }
}

// What is typed is the same in every language, so these are not strings to translate

private val SUMS = listOf("=12*7+3", "12*7=", "=12x7", "=100/8", "=(2+3)*4", "=2^10", "=2³+1", "=15% of 80", "=200+10%", "=17 mod 5", "=5!", "=0xff+1")

private class Example(val text: String, @StringRes val about: Int) {
  operator fun component1() = text
  operator fun component2() = about
}

private val UNITS = listOf(
  Example("5 km in miles", R.string.XgramQuickHelpLength),
  Example("70 kg to lb", R.string.XgramQuickHelpWeight),
  Example("30 c to f", R.string.XgramQuickHelpTemperature),
  Example("2 cups in ml", R.string.XgramQuickHelpVolume),
  Example("5 gb in mb", R.string.XgramQuickHelpData),
  Example("100 km/h in mph", R.string.XgramQuickHelpSpeed),
  Example("90 min in hours", R.string.XgramQuickHelpDuration),
  Example("255 in hex", R.string.XgramQuickHelpBases)
)

private val CURRENCIES = listOf(
  Example("100 usd in eur", R.string.XgramQuickHelpCodes),
  Example("$20 in euro", R.string.XgramQuickHelpSigns),
  Example("50 riyals to rupees", R.string.XgramQuickHelpNames)
)

private val TIMES = listOf("time in Tokyo", "time in New York", "time in Pakistan", "time in UTC")
