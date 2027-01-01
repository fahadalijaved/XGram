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
@file:OptIn(ExperimentalLayoutApi::class)

package com.fahadali.xgram.compose

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.chats.XgramChatTheme
import org.drinkless.tdlib.TdApi
import com.fahadali.xgram.compose.ui.isClassic
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/**
 * XGram: the chat theme picker (Telegram chat themes), an M3E dialog: No theme, Telegram's emoji themes, then the
 * themes of the user's upgraded gifts. Each tile previews the theme in the current light or dark mode: its
 * background, an incoming and an outgoing bubble, and its emoji (or the gift's name). A tap sets it and closes.
 */
object XgramChatThemePicker {
  fun interface Callback {
    fun onPicked(name: String?, isGift: Boolean)
  }

  /** Takes the gift themes once they are loaded: the dialog opens at once with Telegram's themes, and they join it. */
  fun interface GiftSink {
    fun setGiftThemes(giftThemes: List<TdApi.GiftChatTheme>)
  }

  private class Tile(val name: String?, val isGift: Boolean, val label: String, val caption: String?, val settings: TdApi.ThemeSettings?)

  @JvmStatic
  fun show(
    context: Context,
    title: String,
    emojiThemes: List<TdApi.EmojiChatTheme>,
    current: String?,
    dark: Boolean,
    onPick: Callback
  ): GiftSink? {
    val basic = ArrayList<Tile>()
    basic.add(Tile(null, false, "", Lang.getString(R.string.XgramChatThemeOff), null))
    emojiThemes.forEach { basic.add(Tile(it.name, false, it.name, null, if (dark) it.darkSettings else it.lightSettings)) }
    val gifts = mutableStateListOf<Tile>()
    val shown = XgramR5ChatPickers.show(context) { dismiss ->
      Content(title, basic, gifts, current, dark, dismiss) { tile -> onPick.onPicked(tile.name, tile.isGift) }
    }
    if (!shown) {
      return null
    }
    return GiftSink { giftThemes ->
      gifts.clear()
      giftThemes.filter { it.gift != null }.forEach {
        gifts.add(Tile(it.gift.name, true, "", "${it.gift.title} #${it.gift.number}", if (dark) it.darkSettings else it.lightSettings))
      }
    }
  }

  @Composable
  private fun Content(title: String, basic: List<Tile>, gifts: List<Tile>, current: String?, dark: Boolean, dismiss: () -> Unit, onPick: (Tile) -> Unit) {
    Surface(
      modifier = Modifier
        .widthIn(max = 440.dp)
        .padding(horizontal = 24.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(4.dp))
        Text(Lang.getString(R.string.XgramChatThemeInfo), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(16.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
        ) {
          Tiles(basic, current, dark, dismiss, onPick)
          if (gifts.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(Lang.getString(R.string.XgramChatThemeGifts), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 8.dp))
            Spacer(Modifier.height(8.dp))
            Tiles(gifts, current, dark, dismiss, onPick)
          }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = dismiss) { Text(Lang.getString(R.string.Cancel)) }
        }
      }
    }
  }

  @Composable
  private fun Tiles(tiles: List<Tile>, current: String?, dark: Boolean, dismiss: () -> Unit, onPick: (Tile) -> Unit) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      tiles.forEach { tile ->
        val selected = tile.name == current
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
          ThemeTile(tile, selected, dark) {
            dismiss()
            if (!selected) {
              onPick(tile)
            }
          }
          if (tile.caption != null) {
            Spacer(Modifier.height(4.dp))
            Text(
              tile.caption,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }

  @Composable
  private fun ThemeTile(tile: Tile, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (isClassic) 4.dp else 18.dp)
    val s = tile.settings
    val backgroundArgb = XgramChatTheme.backgroundColor(s)
    val background = if (backgroundArgb != 0) Color(backgroundArgb) else MaterialTheme.colorScheme.surfaceContainerLowest
    val incoming = if (dark) Color(0xff2b2d31) else Color.White
    val outgoing = if (s != null) Color(XgramChatTheme.bubbleColor(s)) else MaterialTheme.colorScheme.primaryContainer
    Box(
      modifier = Modifier
        .size(width = 76.dp, height = 100.dp)
        .clip(shape)
        .background(background)
        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        .clickable(onClick = onClick)
    ) {
      Column(modifier = Modifier.padding(10.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(width = 40.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(incoming))
        Box(Modifier.align(Alignment.End).size(width = 40.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(outgoing))
      }
      if (tile.label.isNotEmpty()) {
        Text(tile.label, fontSize = 26.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
      } else if (tile.name == null) {
        Text("✕", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
      } else {
        Text("🎁", fontSize = 26.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
      }
    }
  }
}
