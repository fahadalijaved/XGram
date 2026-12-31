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
package com.fahadali.xgram.compose

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.chats.XgramStickerMaker
import com.fahadali.xgram.compose.ui.tgxIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.ui.MessagesController

/**
 * XGram: Make a sticker (the button beside Search stickers): the sticker as it will be sent, cut out, rounded or as a
 * circle, with or without a white edge. Edit goes on in the photo editor.
 */
object XgramStickerMakerDialog {
  private class Made(val shape: Int, val edge: Boolean, val bitmap: Bitmap?)

  @JvmStatic
  fun show(chat: MessagesController, source: XgramStickerMaker.Source): Boolean {
    return XgramR5ChatPickers.show(chat.context()) { dismiss ->
      Content(chat, source, dismiss)
    }
  }

  @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
  @Composable
  private fun Content(chat: MessagesController, source: XgramStickerMaker.Source, dismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val view = LocalView.current
    var cut by remember { mutableIntStateOf(XgramStickerMaker.CUT_WORKING) }
    var shape by remember { mutableIntStateOf(XgramStickerMaker.SHAPE_CUT) }
    var edge by remember { mutableStateOf(true) }
    var made by remember { mutableStateOf<Made?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    val hasNoCut = cut == XgramStickerMaker.CUT_NOTHING || cut == XgramStickerMaker.CUT_UNAVAILABLE

    DisposableEffect(Unit) {
      val stop = XgramStickerMaker.findSubject(source) { state ->
        cut = state
        if ((state == XgramStickerMaker.CUT_NOTHING || state == XgramStickerMaker.CUT_UNAVAILABLE) && shape == XgramStickerMaker.SHAPE_CUT) {
          shape = XgramStickerMaker.SHAPE_ROUNDED
        }
      }
      onDispose { stop.run() }
    }
    LaunchedEffect(shape, edge, cut) {
      made = Made(shape, edge, withContext(Dispatchers.Default) { XgramStickerMaker.make(source, shape, edge) })
    }
    // Only the one that is shown is sent: not the one before, while a new one is being made
    val ready = made?.takeIf { it.shape == shape && it.edge == edge }?.bitmap

    Surface(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .padding(horizontal = 24.dp, vertical = 16.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = cs.surfaceContainerHigh
    ) {
      Column(Modifier.padding(top = 24.dp, bottom = 16.dp)) {
        Text(Lang.getString(R.string.XgramStickerMake), style = MaterialTheme.typography.headlineSmall, color = cs.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
          Box(
            Modifier
              .padding(start = 24.dp, end = 24.dp, top = 16.dp)
              .fillMaxWidth()
              .height(minOf(280f, LocalConfiguration.current.screenHeightDp * .4f).dp)
              .clip(MaterialTheme.shapes.large)
              .background(cs.surfaceContainerHighest)
              .padding(16.dp),
            contentAlignment = Alignment.Center
          ) {
            val shown = if (shape == XgramStickerMaker.SHAPE_CUT && cut != XgramStickerMaker.CUT_READY) null else made?.bitmap
            Crossfade(shown, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramSticker") { bitmap ->
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                  Image(bitmap.asImageBitmap(), contentDescription = Lang.getString(R.string.XgramStickerPreview), modifier = Modifier.fillMaxSize())
                } else {
                  LoadingIndicator()
                }
              }
            }
          }
          val status = when (cut) {
            XgramStickerMaker.CUT_WORKING -> R.string.XgramStickerCutWorking
            XgramStickerMaker.CUT_DOWNLOADING -> R.string.XgramStickerCutDownloading
            XgramStickerMaker.CUT_NOTHING -> R.string.XgramStickerCutNothing
            XgramStickerMaker.CUT_UNAVAILABLE -> R.string.XgramStickerCutUnavailable
            else -> R.string.XgramStickerCutReady
          }
          Text(
            Lang.getString(status),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }
          )

          Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            val names = intArrayOf(R.string.XgramStickerShapeCut, R.string.XgramStickerShapeRounded, R.string.XgramStickerShapeCircle)
            names.forEachIndexed { index, name -> // in the order of XgramStickerMaker.SHAPE_
              ToggleButton(
                checked = shape == index,
                onCheckedChange = {
                  shape = index
                  XgramHaptics.tap(view)
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                enabled = !isBusy && !(index == XgramStickerMaker.SHAPE_CUT && hasNoCut),
                shapes = when (index) {
                  0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                  names.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                  else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
              ) { Text(Lang.getString(name), maxLines = 1) }
            }
          }

          FilterChip(
            selected = edge,
            enabled = !isBusy,
            onClick = {
              edge = !edge
              XgramHaptics.toggle(view, edge)
            },
            label = { Text(Lang.getString(R.string.XgramStickerEdge)) },
            leadingIcon = if (edge) {
              { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else {
              null
            },
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)
          )
        }

        fun save(then: (java.io.File, Int, Int) -> Unit) {
          val bitmap = ready ?: return
          isBusy = true
          XgramStickerMaker.save(bitmap) { file, width, height ->
            isBusy = false
            if (file != null && view.isAttachedToWindow) { // closed in the meantime: nothing happens
              dismiss()
              then(file, width, height)
            }
          }
        }
        FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
          TextButton(
            enabled = !isBusy,
            onClick = {
              dismiss()
              XgramStickerMaker.edit(chat, source, shape)
            }
          ) { Text(Lang.getString(R.string.edit)) }
          TextButton(enabled = !isBusy && ready != null, onClick = { save { file, _, _ -> XgramStickerMaker.addToPack(chat, file) } }) { Text(Lang.getString(R.string.XgramStickerToPack)) }
          Button(enabled = !isBusy && ready != null, onClick = { save { file, width, height -> chat.xgramSendMadeSticker(file, width, height) } }) { Text(Lang.getString(R.string.Send)) }
        }
      }
    }
  }
}
