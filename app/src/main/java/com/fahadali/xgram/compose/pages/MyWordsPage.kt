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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramSnackbar
import com.fahadali.xgram.chats.XgramMyWords
import com.fahadali.xgram.chats.XgramTinySpeech
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.ReorderRow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.reorderGroup
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.Strings

private val MY_WORDS_PREVIEW = 196.dp

/** Of the user's messages with Roman Urdu: with fewer no spelling is typed often enough to know. */
private const val FEW_MESSAGES = 20

/**
 * Voice to text › My words: names and other words the way they are to be written, and what was learned from how the user
 * types and what they put right (chats/XgramMyWords). The same page in both designs.
 */
@Composable
fun MyWordsPage() {
  val host = LocalXgramHost.current
  LaunchedEffect(Unit) { XgramMyWords.prepare(host.tdlib) { host.changed() } }
  val settings = XgramSettings.instance()
  val learns = settings.learnWords()
  // Only Urdu and Hindi in Latin letters have a spelling to learn; the rest of the page is for every language
  val spells = settings.writeLatin() || XgramTinySpeech.canWriteLatin()
  val learned = remember(host.version, learns) { XgramMyWords.learned() } // theirs, instead of
  SettingsPage(title = str(R.string.XgramMyWords), pinnedHeight = MY_WORDS_PREVIEW, pinned = { MyWordsPreview(learned) }) {
    group {
      action(R.id.btn_xgramMyWordsAdd, s(R.string.XgramMyWordsAdd), icon = R.drawable.baseline_add_24) {
        host.prompt(PromptSpec(title = s(R.string.XgramMyWordsAdd), hint = s(R.string.XgramMyWordsHint)) { text ->
          XgramMyWords.add(text)
        })
      }
    }
    reorderGroup(
      key = "myWords",
      id = R.id.btn_xgramMyWord,
      rows = XgramMyWords.words().map { word ->
        ReorderRow(
          key = word, title = word, subtitle = XgramMyWords.heardFor(word)?.let { s(R.string.XgramMyWordsInstead, it) },
          onTap = {
            host.prompt(PromptSpec(title = s(R.string.XgramMyWordsChange), hint = s(R.string.XgramMyWordsHint), initial = word) { text ->
              XgramMyWords.change(word, text)
            })
          }
        )
      },
      onSwipeAway = { word ->
        val undo = XgramMyWords.remove(word)
        XgramSnackbar.showUndo(s(R.string.XgramMyWordsRemoved, word)) {
          undo.run()
          host.changed()
        }
      },
      canMove = false
    ) { }
    description(R.string.XgramMyWordsInfo)

    header(R.string.XgramMyWordsLearned)
    group {
      switch(R.id.btn_xgramMyWordsLearn, s(R.string.XgramMyWordsLearn), s(if (spells) R.string.XgramMyWordsLearnSub else R.string.XgramMyWordsLearnSubFixes), checked = learns) {
        settings.setLearnWords(it)
        XgramMyWords.prepare(host.tdlib) { host.changed() }
      }
      if (learns && spells) {
        // What it does right now and what it found: an empty list alone doesn't tell
        val looking = XgramMyWords.looking()
        val found = XgramMyWords.found()
        val status = when {
          !settings.writeLatin() -> s(R.string.XgramMyWordsLookOff, s(R.string.XgramTidyLatin))
          looking != null -> s(R.string.XgramMyWordsLooking, looking[0], looking[1])
          found == null -> null
          else -> s(R.string.XgramMyWordsFound, Strings.buildCounter(found[0].toLong()), Strings.buildCounter(found[1].toLong())) + when {
            learned.isNotEmpty() -> ""
            found[1] < FEW_MESSAGES -> " " + s(R.string.XgramMyWordsTooFew)
            else -> " " + s(R.string.XgramMyWordsUsual)
          }
        }
        action(R.id.btn_xgramMyWordsLook, s(R.string.XgramMyWordsLook), status, enabled = settings.writeLatin() && looking == null) {
          XgramMyWords.lookAgain(host.tdlib) { host.changed() }
          host.changed()
        }
      }
    }
    reorderGroup(
      key = "mySpelling",
      id = R.id.btn_xgramMySpelling,
      rows = learned.map { (theirs, ours) ->
        ReorderRow(
          key = theirs, title = theirs, subtitle = s(R.string.XgramMyWordsInstead, ours),
          onTap = {
            host.confirm(ConfirmSpec(text = s(R.string.XgramMyWordsRefuse, theirs, ours), confirm = s(R.string.Remove)) {
              XgramMyWords.refuse(theirs)
            })
          }
        )
      },
      onSwipeAway = { theirs ->
        val undo = XgramMyWords.refuse(theirs)
        XgramSnackbar.showUndo(s(R.string.XgramMyWordsRemoved, theirs)) {
          undo.run()
          host.changed()
        }
      },
      canMove = false
    ) { }
    if (learned.isNotEmpty() || XgramMyWords.hasFixes()) {
      group {
        action(R.id.btn_xgramMyWordsForget, s(R.string.XgramMyWordsForget), destructive = true) {
          host.confirm(ConfirmSpec(text = s(R.string.XgramMyWordsForgetInfo), confirm = s(R.string.XgramMyWordsForget), destructive = true) {
            XgramMyWords.forget()
          })
        }
      }
    }
    description((if (spells) s(R.string.XgramMyWordsSpellInfo) + "\n\n" else "") + s(R.string.XgramMyWordsLearnInfo), "learnInfo")
  }
}

private const val PLACE = "##"

/** What is written now, instead of what: the user's words, their spelling, and one of the words in a message. */
@Composable
private fun MyWordsPreview(learned: List<Array<String>>) {
  val scheme = MaterialTheme.colorScheme
  LocalXgramHost.current.version
  val words = XgramMyWords.words()
  val heard = words.firstOrNull { XgramMyWords.heardFor(it) != null }?.let { arrayOf(it, XgramMyWords.heardFor(it)?.substringBefore(", ") ?: "") }
  val spelled = learned.firstOrNull()
  // While one goes it still says what it was
  val lastHeard = remember { arrayOf(heard) }
  val lastSpelled = remember { arrayOf(spelled) }
  if (heard != null) lastHeard[0] = heard
  if (spelled != null) lastSpelled[0] = spelled
  Picture(MY_WORDS_PREVIEW, s(R.string.XgramMyWordsPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
      Appear(heard != null) {
        lastHeard[0]?.let { (theirs, ours) -> Instead(ours, theirs, R.id.btn_xgramMyWord, theirs) }
      }
      Appear(spelled != null) {
        lastSpelled[0]?.let { (theirs, ours) -> Instead(ours.substringBefore(", "), theirs, R.id.btn_xgramMySpelling, theirs) }
      }
      // Nothing yet: an example, faded, that leads to Add
      Appear(heard == null && spelled == null) {
        Box(Modifier.alpha(.5f)) { Instead("x gram", "XGram", R.id.btn_xgramMyWordsAdd, null) }
      }
      // The message box after a dictation
      Row(
        Modifier.fillMaxWidth().from(if (words.isEmpty()) R.id.btn_xgramMyWordsAdd else R.id.btn_xgramMyWord, CircleShape, words.firstOrNull()).background(scheme.surface).padding(start = 14.dp, end = 6.dp).height(44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(tgxIcon(R.drawable.baseline_mic_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
        val text = s(R.string.XgramMyWordsPicture)
        Text(
          buildAnnotatedString {
            val at = text.indexOf(PLACE).coerceAtLeast(0)
            append(text.substring(0, at))
            withStyle(SpanStyle(color = scheme.onPrimaryContainer, background = scheme.primaryContainer, fontWeight = FontWeight.Medium)) { append(words.firstOrNull() ?: "XGram") }
            append(text.substring(at).removePrefix(PLACE))
          },
          modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Box(Modifier.size(32.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.deproko_baseline_send_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

@Composable
private fun Instead(ours: String, theirs: String, id: Int, key: String?) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(id, CircleShape, key).background(scheme.surface).padding(start = 16.dp, end = 6.dp).height(40.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Text(ours, modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, textDecoration = TextDecoration.LineThrough, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Icon(tgxIcon(R.drawable.baseline_arrow_forward_24), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp).scale(if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f, 1f))
    Box(Modifier.background(scheme.primaryContainer, CircleShape).padding(horizontal = 12.dp).height(28.dp), contentAlignment = Alignment.Center) {
      Text(theirs, style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
