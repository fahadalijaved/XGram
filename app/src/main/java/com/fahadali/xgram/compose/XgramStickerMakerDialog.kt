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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import com.fahadali.xgram.compose.ui.XgramLoading
import androidx.compose.material3.MaterialTheme
import com.fahadali.xgram.compose.ui.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.fahadali.xgram.compose.ui.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.chats.XgramStickerMaker
import com.fahadali.xgram.compose.ui.tgxIcon
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.ui.MessagesController

/**
 * XGram: Make a sticker (the button beside Search stickers): the sticker as it will be sent, cut out, rounded or as a
 * circle, with or without a white edge. Two fingers or the slider zoom it, one finger moves it. Edit goes on in the
 * photo editor.
 */
object XgramStickerMakerDialog {
  private class Made(val shape: Int, val edge: Boolean, val frame: XgramStickerMaker.Frame, val bitmap: Bitmap?)

  private fun lookOf(shape: Int, edge: Boolean): Int = shape * 2 + (if (edge) 1 else 0)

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
    val frames = remember { mutableStateMapOf<Int, XgramStickerMaker.Frame>() } // each shape keeps its own
    val frame = frames[shape] ?: XgramStickerMaker.Frame.NONE
    val pictures = remember { mutableStateMapOf<Int, Bitmap>() } // the newest of each look
    var isBusy by remember { mutableStateOf(false) }
    fun setFrame(zoom: Float, x: Float, y: Float) {
      if (shape == XgramStickerMaker.SHAPE_CIRCLE) {
        source.keepCircle()
      }
      frames[shape] = XgramStickerMaker.frame(source, shape, zoom, x, y)
    }
    val canFrame = shape != XgramStickerMaker.SHAPE_CUT || cut == XgramStickerMaker.CUT_READY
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
      val ofShape = shape // a tap while one is being made changes both: it's still the one from before
      val ofEdge = edge
      // While it's being zoomed or moved: the newest one as soon as the one before is done
      snapshotFlow { frames[ofShape] ?: XgramStickerMaker.Frame.NONE }.conflate().collect { wanted ->
        val bitmap = withContext(Dispatchers.Default) { XgramStickerMaker.make(source, ofShape, ofEdge, wanted) }
        if (bitmap != null) {
          pictures[lookOf(ofShape, ofEdge)] = bitmap
        }
        made = Made(ofShape, ofEdge, wanted, bitmap)
      }
    }
    // Only the one that is shown is sent: not the one before, while a new one is being made
    val ready = made?.takeIf { it.shape == shape && it.edge == edge && it.frame == frame }?.bitmap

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
              .then(
                if (isBusy || !canFrame) Modifier else Modifier.pointerInput(shape) {
                  awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val picture = pictures[lookOf(shape, edge)]
                    var isOurs = false
                    var moved = Offset.Zero
                    do {
                      val event = awaitPointerEvent()
                      if (picture == null || event.changes.any { it.isConsumed }) {
                        break
                      }
                      val now = frames[shape] ?: XgramStickerMaker.Frame.NONE
                      val fingers = event.changes.count { it.pressed }
                      val pan = event.calculatePan()
                      if (!isOurs) { // one finger on a sticker that has no room to move scrolls the window
                        moved += pan
                        isOurs = fingers > 1 || (moved.getDistance() > viewConfiguration.touchSlop && XgramStickerMaker.canMove(source, shape, now.zoom))
                      }
                      if (isOurs) {
                        val room = Size(size.width - 32.dp.toPx(), size.height - 32.dp.toPx())
                        val scale = minOf(room.width / picture.width, room.height / picture.height)
                        val inset = XgramStickerMaker.inset(shape, edge) * 2f
                        val width = (picture.width - inset) * scale
                        val height = (picture.height - inset) * scale
                        val zoom = (now.zoom * event.calculateZoom()).coerceIn(XgramStickerMaker.minZoom(shape), XgramStickerMaker.MAX_ZOOM)
                        val middle = event.calculateCentroid(useCurrent = false)
                        // What is between the fingers stays there
                        val x = if (middle.isSpecified) (middle.x - size.width / 2f) / width else 0f
                        val y = if (middle.isSpecified) (middle.y - size.height / 2f) / height else 0f
                        setFrame(zoom, x - (x - now.x) * zoom / now.zoom + pan.x / width, y - (y - now.y) * zoom / now.zoom + pan.y / height)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                      }
                    } while (event.changes.any { it.pressed })
                  }
                }
              )
              .padding(16.dp),
            contentAlignment = Alignment.Center
          ) {
            val isWaiting = made == null || (shape == XgramStickerMaker.SHAPE_CUT && cut != XgramStickerMaker.CUT_READY)
            val shown = if (isWaiting) -1 else made?.takeIf { it.bitmap != null }?.let { lookOf(it.shape, it.edge) } ?: -1
            Crossfade(shown, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramSticker") { look ->
              val bitmap = pictures[look]
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                  Image(bitmap.asImageBitmap(), contentDescription = Lang.getString(R.string.XgramStickerPreview), modifier = Modifier.fillMaxSize())
                } else {
                  XgramLoading()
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

          // For one hand and for TalkBack; each step of the slider is the same change of size
          val zoomName = Lang.getString(R.string.CameraVolumeZoom)
          Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(tgxIcon(R.drawable.baseline_remove_24), contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
            Slider(
              value = ln(frame.zoom),
              onValueChange = { value ->
                val zoom = exp(value)
                setFrame(zoom, frame.x * zoom / frame.zoom, frame.y * zoom / frame.zoom)
              },
              valueRange = ln(XgramStickerMaker.minZoom(shape))..ln(XgramStickerMaker.MAX_ZOOM),
              enabled = !isBusy && canFrame,
              modifier = Modifier.weight(1f).semantics {
                contentDescription = zoomName
                stateDescription = "${(frame.zoom * 100f).roundToInt()}%"
              }
            )
            Icon(tgxIcon(R.drawable.baseline_add_24), contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
          }

          Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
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
