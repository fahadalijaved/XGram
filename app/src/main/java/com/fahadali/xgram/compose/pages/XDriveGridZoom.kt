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

import android.graphics.Picture
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.layout.XgramGridPinch
import com.fahadali.xgram.layout.XgramGridZoom
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.thunderdog.challegram.Log

/** The content types of what a zoom moves: the tiles, and the months between them. */
internal const val TILE = "cell"
internal const val MONTH = "month"

/**
 * Two fingers resize XDrive's tiles, in the same steps as the shared media tabs (XgramGridZoom, XgramGridPinch): the old
 * grid stays below as a picture while the new one fades in over it, both as big as the fingers make them. What is above the
 * tiles (folders, uploads) stays where it is.
 */
internal class XDriveGridZoom(private val grid: LazyGridState, private val view: View, private val scope: CoroutineScope) : XgramGridZoom.Grid {
  private val zoom = XgramGridZoom(this)

  /** A pinch is on, or on its way to rest: the items don't move by themselves, the zoom moves them. */
  var active by mutableStateOf(false)
    private set

  private var frame by mutableIntStateOf(0) // drawn again

  // From the composition
  var defaultColumns = 3
  var inset = 0f
  var spec: FiniteAnimationSpec<Float>? = null
  var shown: () -> Int = { 3 }
  var resize: (Int) -> Unit = { }

  private var width = 0
  private var height = 0
  private var focus = Offset.Zero
  private var pinching = false
  private var settling: Job? = null
  private var goingBack = false

  // The step. (x, y): the point of each grid that is on the other's
  private var old: Picture? = null
  private var recording: Picture? = null
  private var oldWidth = 0
  private var oldTile = 0
  private var laidOut = true
  private var reverting = false
  private var pastHalf = false
  private var fromTop = false
  private var cut = 0f
  private var fromColumns = 0
  private var fromIndex = 0
  private var fromOffset = 0
  private var anchor = 0
  private var oldX = 0f
  private var oldY = 0f
  private var oldLeft = 0f // the edges of the old grid's tiles
  private var oldRight = 0f
  private var oldUp = 0f
  private var oldDown = 0f
  private var newX = 0f
  private var newY = 0f
  private var newTile = 0

  private fun tiles(): List<LazyGridItemInfo> = grid.layoutInfo.visibleItemsInfo.filter { it.contentType == TILE && it.size.width > 0 }
  private fun top(item: LazyGridItemInfo): Float = (item.offset.y - grid.layoutInfo.viewportStartOffset).toFloat()
  private fun centerX(item: LazyGridItemInfo): Float = item.offset.x + inset + item.size.width / 2f
  private fun centerY(item: LazyGridItemInfo): Float = top(item) + item.size.height / 2f

  // The gesture

  fun prepare() {
    active = true
  }

  fun begin(startSpan: Float, span: Float) {
    settling?.cancel()
    settling = null
    goingBack = false
    if (reverting) {
      reverting = false
      old = null
      laidOut = true
    }
    pinching = true
    active = true
    zoom.take(if (zoom.isStepping || zoom.live() != 1f) span else startSpan) // a grid still on its way is taken where it is
  }

  fun move(span: Float, center: Offset, time: Long) {
    focus = center
    zoom.move(span, time, laidOut && !reverting, shown())
    tick()
    frame++
  }

  /**
   * A finger lands while the grid is on its way to rest. True: the gesture is the zoom's, so it doesn't tap or scroll a
   * grid that isn't the one that shows. When the new grid nearly covers the old one it is the grid at once instead.
   */
  private fun holds(): Boolean {
    if (pinching || (!zoom.isStepping && !reverting)) return false
    if (reverting || goingBack || zoom.progress() < .8f) return true
    settling?.cancel()
    settling = null
    zoom.finish()
    onStepFinished()
    active = false
    return false
  }

  /** The page closes: a size that was being given up isn't kept. */
  fun leave() {
    if (zoom.isStepping && goingBack) resize(fromColumns)
  }

  /** The fingers lifted. */
  fun release() {
    if (!pinching) {
      if (!zoom.isStepping && settling == null) active = false
      return
    }
    pinching = false
    val spec = spec.takeUnless { XgramMotion.reduce() }
    settling = scope.launch {
      if (zoom.isStepping) {
        val on = zoom.goesOn()
        goingBack = !on
        if (spec != null) {
          Animatable(zoom.progress()).animateTo(if (on) 1f else 0f, spec, zoom.velocity()) {
            zoom.setProgress(value)
            tick()
            frame++
          }
        }
        if (zoom.isStepping) {
          zoom.finish()
          if (on) {
            onStepFinished()
          } else {
            goBack()
            afterBack()
          }
        }
      } else if (zoom.live() != 1f) {
        if (spec != null) {
          Animatable(zoom.live()).animateTo(1f, spec) {
            zoom.setLive(value)
            frame++
          }
        }
        zoom.setLive(1f)
        frame++
      }
      awaitLayout()
      settling = null
      active = false
    }
  }

  private fun tick() {
    if (!zoom.isStepping) return
    val now = zoom.progress() > .5f
    if (now != pastHalf) {
      pastHalf = now
      XgramHaptics.segmentTick(view)
    }
  }

  // Steps

  override fun onStepStarted(more: Boolean): Int {
    val columns = shown()
    val next = XgramGridPinch.next(columns, more, defaultColumns)
    val under = tiles().minByOrNull { hypot(centerX(it) - focus.x, centerY(it) - focus.y) }
    if (next == 0 || under == null || width <= 0 || height <= 0) return 0
    val lead = grid.layoutInfo.visibleItemsInfo.first()
    fromColumns = columns
    fromIndex = grid.firstVisibleItemIndex
    fromOffset = grid.firstVisibleItemScrollOffset
    // While the beginning is in sight the list keeps it where it is, and the tiles grow from there
    fromTop = lead.index == 0 || (lead.contentType != TILE && lead.contentType != MONTH)
    val firstTop = top(tiles().minBy { it.index })
    cut = if (fromTop) max(0f, firstTop) else 0f
    anchor = under.index
    oldX = centerX(under)
    oldY = if (fromTop) firstTop else centerY(under)
    oldTile = under.size.width
    oldWidth = width
    val moved = grid.layoutInfo.visibleItemsInfo.filter { it.contentType == TILE || it.contentType == MONTH }
    oldLeft = moved.minOf { it.offset.x + inset }
    oldRight = moved.maxOf { it.offset.x + inset + it.size.width }
    oldUp = moved.minOf { top(it) }
    oldDown = moved.maxOf { top(it) + it.size.height }
    old = picture()
    pastHalf = false
    laidOut = false
    resize(next)
    if (!fromTop) {
      val tile = (width - inset * 2) / next
      grid.requestScrollToItem(anchor, -(oldY - tile / 2f + grid.layoutInfo.viewportStartOffset).roundToInt())
    }
    return next
  }

  override fun onStepFinished() {
    old = null
    laidOut = true
    frame++
  }

  override fun onStepReverted() {
    goBack()
    scope.launch { afterBack() }
  }

  /** The old columns again, under their picture until they are laid out. */
  private fun goBack() {
    reverting = true
    resize(fromColumns)
    grid.requestScrollToItem(fromIndex, fromOffset)
    frame++
  }

  private suspend fun afterBack() {
    awaitLayout()
    if (reverting) {
      reverting = false
      old = null
      laidOut = true
      frame++
    }
  }

  private suspend fun awaitLayout() {
    withFrameNanos { }
    withFrameNanos { }
  }

  /** The grid below [cut] as it is, drawn once. The page is drawn aside, and [drawGrid] keeps its own part of it. */
  private fun picture(): Picture? {
    val picture = Picture()
    recording = picture
    try {
      val page = Picture()
      view.draw(page.beginRecording(1, 1))
      page.endRecording()
    } catch (t: Throwable) {
      Log.w("XDrive: no picture of the grid", t) // the new one comes in without it
      recording = null
      return null
    }
    val taken = recording == null
    recording = null
    return if (taken) picture else null
  }

  /** The new grid is laid out: which of its tiles is on the old one under the fingers. */
  private fun measure() {
    val tiles = tiles()
    val column = tiles.minByOrNull { abs(centerX(it) - oldX) }
    if (column == null || column.size.width == oldTile) return
    laidOut = true
    newTile = column.size.width
    zoom.setSizes(oldTile.toFloat(), newTile.toFloat())
    // As in XgramGridPinch: the photo under the fingers stays there when its place in the new grid is near
    val same = tiles.firstOrNull { it.index == anchor }
    newX = if (same != null && abs(centerX(same) - oldX) <= newTile * 1.05f) centerX(same) else centerX(column)
    newY = when {
      fromTop -> top(tiles.minBy { it.index })
      same != null && abs(centerY(same) - oldY) <= newTile * 1.5f -> centerY(same)
      else -> centerY(tiles.minBy { hypot(centerX(it) - oldX, centerY(it) - oldY) })
    }
  }

  // Drawing

  private fun ContentDrawScope.drawGrid() {
    frame // drawn again when it changes
    width = size.width.roundToInt()
    height = size.height.roundToInt()
    val picture = recording
    if (picture != null) {
      recording = null
      val c = picture.beginRecording(width, height)
      c.clipRect(0f, cut, size.width, size.height)
      draw(this, layoutDirection, Canvas(c), size) { this@drawGrid.drawContent() }
      picture.endRecording()
    }
    if (old != null && oldWidth != width) { // the window changed on the way (an unfold)
      old = null
      reverting = false
      laidOut = true
      zoom.finish()
    }
    if (reverting) {
      if (tiles().firstOrNull()?.size?.width == oldTile) drawContent() else drawStep(0f)
      return
    }
    if (zoom.isStepping) {
      if (!laidOut) measure()
      if (laidOut) {
        drawStep(zoom.progress())
        return
      }
    }
    val live = zoom.live()
    if (live != 1f) {
      clipRect {
        withTransform({ scale(live, live, focus) }) { this@drawGrid.drawContent() }
      }
    } else {
      drawContent()
    }
  }

  private fun ContentDrawScope.drawStep(progress: Float) {
    if (newTile <= 0) {
      drawContent()
      return
    }
    if (cut > 0f) {
      clipRect(bottom = cut) { this@drawStep.drawContent() }
    }
    val tile = XgramGridZoom.size(oldTile.toFloat(), newTile.toFloat(), progress)
    val x = XgramGridZoom.mix(oldX, newX, progress)
    val y = XgramGridZoom.mix(oldY, newY, progress)
    clipRect(top = cut) {
      val picture = old
      if (picture != null && newTile < oldTile) {
        // Past the edges of the old grid, which move in from the screen's as its tiles get smaller
        val factor = tile / oldTile
        val left = x + (oldLeft - oldX) * factor
        val up = y + (oldUp - oldY) * factor
        val right = x + (oldRight - oldX) * factor
        val down = y + (oldDown - oldY) * factor
        clipRect(left, up, right, down, ClipOp.Difference) { drawNew(x, y, tile, XgramGridZoom.edgeAlpha(progress), this@drawStep) }
      }
      val oldAlpha = (XgramGridZoom.oldAlpha(progress) * 255f).roundToInt()
      if (picture != null && oldAlpha > 0) {
        val factor = tile / oldTile
        drawIntoCanvas {
          val c = it.nativeCanvas
          val save = if (oldAlpha < 255) c.saveLayerAlpha(0f, 0f, size.width, size.height, oldAlpha) else c.save()
          c.translate(x - oldX * factor, y - oldY * factor)
          c.scale(factor, factor)
          c.drawPicture(picture)
          c.restoreToCount(save)
        }
      }
      drawNew(x, y, tile, if (picture != null) XgramGridZoom.newAlpha(progress) else 1f, this@drawStep)
    }
  }

  private fun DrawScope.drawNew(x: Float, y: Float, tile: Float, shown: Float, content: ContentDrawScope) {
    val alpha = (shown * 255f).roundToInt()
    if (alpha <= 0) return
    val factor = tile / newTile
    drawIntoCanvas {
      val c = it.nativeCanvas
      val save = if (alpha < 255) c.saveLayerAlpha(0f, 0f, size.width, size.height, alpha) else c.save()
      withTransform({
        translate(x - newX * factor, y - newY * factor)
        scale(factor, factor, Offset.Zero)
      }) { content.drawContent() }
      c.restoreToCount(save)
    }
  }

  /**
   * On the grid. The tiles' taps and long presses end once the second finger lands, a scroll that is already going once the
   * fingers move apart.
   */
  val modifier: Modifier = Modifier
    .drawWithContent { drawGrid() }
    .pointerInput(this) {
      awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var span = 0f
        var first: PointerId? = null
        var second: PointerId? = null
        var claimed = holds()
        var pinched = false
        try {
          do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val fingers = event.changes.filter { it.pressed }
            if (fingers.size >= 2) {
              val now = (fingers[0].position - fingers[1].position).getDistance().coerceAtLeast(1f)
              if (fingers[0].id != first || fingers[1].id != second) {
                first = fingers[0].id
                second = fingers[1].id
                span = now
                if (pinching) begin(now, now)
              }
              if (!claimed && !grid.isScrollInProgress) {
                claimed = true
                prepare()
              }
              if (!pinching && abs(now - span) > viewConfiguration.touchSlop) {
                pinched = true
                begin(span, now)
              }
              if (pinching) move(now, (fingers[0].position + fingers[1].position) / 2f, fingers[0].uptimeMillis)
            } else {
              first = null
              if (pinching) release()
            }
            if (claimed || pinched) event.changes.forEach { it.consume() }
          } while (event.changes.any { it.pressed })
        } finally {
          if (claimed || pinched) release()
        }
      }
    }
}
