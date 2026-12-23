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
import androidx.compose.ui.unit.LayoutDirection
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.layout.XgramGridPinch
import com.fahadali.xgram.layout.XgramGridPlan
import com.fahadali.xgram.layout.XgramGridZoom
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.thunderdog.challegram.Log

/** The content types of what a zoom moves: the tiles, and the months between them. */
internal const val TILE = "cell"
internal const val MONTH = "month"

/**
 * Two fingers resize XDrive's tiles, in the same steps as the shared media tabs (XgramGridPinch): the old grid stays below
 * as a picture while the new one fades in over it, and every month goes from its old place to its new one by itself
 * (XgramGridPlan). What is above the tiles (folders, uploads) stays where it is.
 */
internal class XDriveGridZoom(private val grid: LazyGridState, private val view: View, private val scope: CoroutineScope) : XgramGridZoom.Grid, XgramGridPlan.Items {
  private val zoom = XgramGridZoom(this)

  /** A pinch is on, or on its way to rest: the items don't move by themselves, the zoom moves them. */
  var active by mutableStateOf(false)
    private set

  private var frame by mutableIntStateOf(0) // drawn again

  // From the composition
  var defaultColumns = 3

  /** Where the tiles and their months begin among the grid's items, and which of them are tiles. */
  var firstItem = 0
  var tileAt: (Int) -> Boolean = { false }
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

  // The step
  private var old: Picture? = null
  private var recording: Picture? = null
  private var oldShot: XgramGridPlan.Shot? = null
  private var plan: XgramGridPlan? = null
  private var oldWidth = 0
  private var oldTile = 0
  private var laidOut = true
  private var reverting = false
  private var pastHalf = false
  private var cut = 0f
  private var fromColumns = 0
  private var fromIndex = 0
  private var fromOffset = 0

  override fun count(): Int = grid.layoutInfo.totalItemsCount

  override fun isTile(position: Int): Boolean = tileAt(position)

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
    val now = zoom.progress() > XgramGridZoom.GOES_ON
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
    val shot = shot(columns)
    fromColumns = columns
    fromIndex = grid.firstVisibleItemIndex
    fromOffset = grid.firstVisibleItemScrollOffset
    // While the beginning is in sight the list keeps it where it is, and the tiles grow from there
    val beginning = fromIndex == 0 || fromIndex < firstItem
    val first = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= firstItem }
    cut = if (fromIndex < firstItem && first != null) max(0f, top(first)) else 0f
    val middle = centerY(under)
    oldTile = under.size.width
    oldWidth = width
    old = picture()
    oldShot = shot
    plan = null
    pastHalf = false
    laidOut = false
    resize(next)
    if (!beginning) {
      val tile = (width - inset * 2) / next
      grid.requestScrollToItem(under.index, -(middle - tile / 2f + grid.layoutInfo.viewportStartOffset).roundToInt())
    }
    return next
  }

  /** The months and tiles on the screen, for the plan. */
  private fun shot(columns: Int): XgramGridPlan.Shot {
    val shot = XgramGridPlan.Shot(columns, (width - inset * 2) / columns, this)
    for (item in grid.layoutInfo.visibleItemsInfo) {
      if (item.index >= firstItem) shot.add(item.index, top(item), item.size.height.toFloat())
    }
    return shot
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

  /** The new grid is laid out: how every month gets there from the old one. */
  private fun measure() {
    val tile = tiles().firstOrNull()
    if (tile == null || tile.size.width == oldTile) return
    laidOut = true
    plan = oldShot?.let { XgramGridPlan.of(it, shot(shown()), height.toFloat(), focus.y) }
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
    val plan = plan
    val picture = old
    if (plan == null || picture == null) {
      // Nothing in common with the old grid, or going back before the new one was there
      drawContent()
      return
    }
    if (cut > 0f) {
      clipRect(bottom = cut) { this@drawStep.drawContent() }
    }
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = inset
    val right = size.width - inset
    val row = plan.rowPitch(progress)
    val oldScale = plan.oldScale(progress)
    val oldScaleY = plan.oldScaleY(progress)
    val newScale = plan.newScale(progress)
    val newScaleY = plan.newScaleY(progress)
    // The first column stays at its side of the grid, the others come in and go at the far one
    fun side(scale: Float): Float = if (rtl) right - right * scale else left - left * scale
    clipRect(top = cut) {
      for (block in plan.blocks()) {
        val top = block.top(progress)
        val bottom = top + block.height(progress)
        if (bottom <= cut || top >= size.height) continue
        if (!block.isTiles) { // a month's name is there once
          clipRect(top = top, bottom = bottom) {
            if (block.isInNew) drawNew(0f, top - block.newTop(), 1f, 1f, 1f, this@drawStep) else drawOld(picture, 0f, top - block.oldTop(), 1f, 1f, 1f)
          }
          continue
        }
        if (block.isInOld) {
          clipRect(left, plan.oldTop(block, progress), right, plan.oldBottom(block, progress)) {
            drawOld(picture, side(oldScale), plan.oldGridTop(block, progress) - block.oldTop() * oldScaleY, oldScale, oldScaleY, XgramGridZoom.oldAlpha(progress))
          }
        }
        if (block.isInNew) {
          val x = side(newScale)
          val y = plan.newGridTop(block, progress) - block.newTop() * newScaleY
          val oldGrid = plan.oldGridTop(block, progress)
          clipRect(left, plan.newTop(block, progress), right, plan.newBottom(block, progress)) {
            // Over the old photos it fades in; where the old grid never was it is simply there
            // (the picture has only what was on the screen, also of a row at its edge)
            val first = max(oldGrid + plan.oldFirstRow(block) * row, oldGrid + (cut - block.oldTop()) * oldScaleY)
            val end = min(oldGrid + plan.oldEndRow(block) * row, oldGrid + (size.height - block.oldTop()) * oldScaleY)
            if (block.isInOld && end > first) {
              val wide = min(right - left, plan.oldColumns() * plan.pitch(progress))
              val from = if (rtl) right - wide else left
              clipRect(from, first, from + wide, end, ClipOp.Difference) { drawNew(x, y, newScale, newScaleY, 1f, this@drawStep) }
              clipRect(from, first, from + wide, end) { drawNew(x, y, newScale, newScaleY, XgramGridZoom.newAlpha(progress), this@drawStep) }
            } else {
              drawNew(x, y, newScale, newScaleY, 1f, this@drawStep)
            }
          }
        }
      }
    }
  }

  private fun DrawScope.drawOld(picture: Picture, x: Float, y: Float, scaleX: Float, scaleY: Float, shown: Float) {
    val alpha = (shown * 255f).roundToInt()
    if (alpha <= 0) return
    drawIntoCanvas {
      val c = it.nativeCanvas
      val save = if (alpha < 255) c.saveLayerAlpha(0f, 0f, size.width, size.height, alpha) else c.save()
      c.translate(x, y)
      c.scale(scaleX, scaleY)
      c.drawPicture(picture)
      c.restoreToCount(save)
    }
  }

  private fun DrawScope.drawNew(x: Float, y: Float, scaleX: Float, scaleY: Float, shown: Float, content: ContentDrawScope) {
    val alpha = (shown * 255f).roundToInt()
    if (alpha <= 0) return
    drawIntoCanvas {
      val c = it.nativeCanvas
      val save = if (alpha < 255) c.saveLayerAlpha(0f, 0f, size.width, size.height, alpha) else c.save()
      withTransform({
        translate(x, y)
        scale(scaleX, scaleY, Offset.Zero)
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
