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

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.fahadali.xgram.compose.ui.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.chats.XgramCollage
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.loader.ImageFile
import org.thunderdog.challegram.loader.ImageGalleryFile
import org.thunderdog.challegram.tool.UI

/**
 * XGram: "As one picture" (hold Send in the gallery): the picked photos in one, as it will be sent. A drag moves a
 * photo in its frame, taps on two of them swap them; under it the layouts, the shape, and the space between them.
 */
object XgramCollageDialog {
  fun interface SendCallback {
    fun onSend(picture: ImageGalleryFile)
  }

  @JvmStatic
  fun show(context: Context, files: List<ImageFile>, onSend: SendCallback): Boolean {
    return XgramR5ChatPickers.show(context) { dismiss ->
      Content(files, dismiss, onSend)
    }
  }

  @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
  @Composable
  private fun Content(files: List<ImageFile>, dismiss: () -> Unit, onSend: SendCallback) {
    val cs = MaterialTheme.colorScheme
    val view = LocalView.current
    val layouts = remember { XgramCollage.layouts(files.size) }
    val places = remember { mutableStateListOf<XgramCollage.Place>().apply { files.forEach { add(XgramCollage.Place(it, null, .5f, .5f)) } } }
    var layout by remember { mutableIntStateOf(0) }
    var shape by remember { mutableIntStateOf(XgramCollage.SHAPE_SQUARE) }
    var hasSpace by remember { mutableStateOf(true) }
    var isRound by remember { mutableStateOf(true) }
    var isDark by remember { mutableStateOf(false) }
    var picked by remember { mutableIntStateOf(-1) }
    var isBusy by remember { mutableStateOf(false) }
    val look = remember(shape, hasSpace, isRound, isDark) { XgramCollage.Look(shape, hasSpace, isRound, isDark) }
    val currentLook by rememberUpdatedState(look)
    val frames = layouts[layout]

    DisposableEffect(Unit) {
      val stop = XgramCollage.load(files) { file, bitmap ->
        val index = places.indexOfFirst { it.file === file }
        if (bitmap == null) {
          UI.showToast(R.string.XgramCollageFailed, Toast.LENGTH_SHORT)
        } else if (index != -1) {
          places[index] = places[index].withBitmap(bitmap)
        }
      }
      onDispose { stop.run() }
    }

    Surface(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .padding(horizontal = 24.dp, vertical = 16.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = cs.surfaceContainerHigh
    ) {
      Column(Modifier.padding(top = 24.dp, bottom = 16.dp)) {
        Text(Lang.getString(R.string.XgramCollage), style = MaterialTheme.typography.headlineSmall, color = cs.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
          Spacer(Modifier.height(16.dp))
          val description = Lang.getString(R.string.XgramCollageHint)
          // As high for every shape, so that what is under it stays where it is; on a low window there is room to scroll
          Box(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(minOf(300f, LocalConfiguration.current.screenHeightDp * .42f).dp),
            contentAlignment = Alignment.Center
          ) {
            Canvas(
              Modifier
                .aspectRatio(XgramCollage.ratio(shape))
                .clip(RoundedCornerShape(4.dp))
                .semantics { contentDescription = description }
                .pointerInput(layout, shape) {
                  var index = -1
                  detectDragGestures(
                    onDragStart = { index = if (isBusy) -1 else XgramCollage.frameAt(frames, it.x / size.width, it.y / size.height) },
                    onDrag = { change, amount ->
                      if (index != -1) {
                        change.consume()
                        places[index] = XgramCollage.moved(places[index], frames[index], currentLook, size.width.toFloat(), size.height.toFloat(), amount.x, amount.y)
                      }
                    }
                  )
                }
                .pointerInput(layout, shape) {
                  detectTapGestures {
                    val index = if (isBusy) -1 else XgramCollage.frameAt(frames, it.x / size.width, it.y / size.height)
                    if (index != -1 && picked != -1 && picked != index) {
                      val other = places[picked]
                      places[picked] = places[index]
                      places[index] = other
                      picked = -1
                      XgramHaptics.tap(view)
                    } else {
                      picked = if (picked == index) -1 else index
                    }
                  }
                }
            ) {
              XgramCollage.draw(drawContext.canvas.nativeCanvas, size.width, size.height, frames, places, look)
              if (picked != -1) {
                val frame = frames[picked]
                val stroke = 4.dp.toPx()
                drawRoundRect(
                  color = cs.primary,
                  topLeft = Offset(frame.left * size.width + stroke / 2f, frame.top * size.height + stroke / 2f),
                  size = Size(frame.width() * size.width - stroke, frame.height() * size.height - stroke),
                  cornerRadius = CornerRadius(12.dp.toPx()),
                  style = Stroke(stroke)
                )
              }
            }
          }
          Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(start = 24.dp, end = 24.dp, top = 8.dp).clearAndSetSemantics { } // the picture says it
          )

          Row(
            Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp)
          ) {
            layouts.forEachIndexed { index, item ->
              val isOn = index == layout
              val color = if (isOn) cs.onSecondaryContainer else cs.onSurfaceVariant
              val name = Lang.getString(R.string.XgramCollageLayout, index + 1)
              Canvas(
                Modifier
                  .size(48.dp)
                  .clip(MaterialTheme.shapes.medium)
                  .background(if (isOn) cs.secondaryContainer else Color.Transparent)
                  .selectable(selected = isOn, enabled = !isBusy, role = Role.RadioButton) {
                    layout = index
                    picked = -1
                    XgramHaptics.tap(view)
                  }
                  .semantics { contentDescription = name }
                  .padding(10.dp)
              ) {
                val gap = 1.dp.toPx()
                for (frame in item) {
                  drawRoundRect(
                    color = color,
                    topLeft = Offset(frame.left * size.width + gap, frame.top * size.height + gap),
                    size = Size(frame.width() * size.width - gap * 2f, frame.height() * size.height - gap * 2f),
                    cornerRadius = CornerRadius(2.dp.toPx())
                  )
                }
              }
            }
          }

          Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            val names = intArrayOf(R.string.XgramCollageSquare, R.string.XgramCollageTall, R.string.XgramCollageWide)
            names.forEachIndexed { index, name ->
              ToggleButton(
                checked = shape == index,
                onCheckedChange = {
                  shape = index
                  XgramHaptics.tap(view)
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                enabled = !isBusy,
                shapes = when (index) {
                  0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                  names.size - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                  else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
              ) { Text(Lang.getString(name), maxLines = 1) }
            }
          }

          FlowRow(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(R.string.XgramCollageSpace, hasSpace, !isBusy) { hasSpace = it }
            Chip(R.string.XgramCollageRound, isRound, !isBusy) { isRound = it }
            Chip(R.string.XgramCollageDark, isDark, !isBusy && (hasSpace || isRound)) { isDark = it }
          }
        }

        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
          TextButton(onClick = dismiss) { Text(Lang.getString(R.string.Cancel)) }
          Button(
            enabled = !isBusy && places.all { it.bitmap != null },
            onClick = {
              isBusy = true
              picked = -1
              XgramCollage.make(places.toList(), frames, look) { picture ->
                isBusy = false
                if (picture == null) {
                  UI.showToast(R.string.XgramCollageFailed, Toast.LENGTH_SHORT)
                } else if (view.isAttachedToWindow) { // closed in the meantime: not sent
                  dismiss()
                  onSend.onSend(picture)
                }
              }
            }
          ) { Text(Lang.getString(if (isBusy) R.string.XgramCollageBusy else R.string.Send)) }
        }
      }
    }
  }

  @Composable
  private fun Chip(name: Int, isOn: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    FilterChip(
      selected = isOn,
      enabled = enabled,
      onClick = {
        XgramHaptics.toggle(view, !isOn)
        onChange(!isOn)
      },
      label = { Text(Lang.getString(name)) },
      leadingIcon = if (isOn) {
        { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
      } else {
        null
      }
    )
  }
}
