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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.fahadali.xgram.compose.ui

import android.os.SystemClock
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// A card group whose rows can be dragged into a new order (side menu items, message menu, chat actions): the
// Android 16 Settings look of SettingsGroup, plus a drag handle on every row. Lists are short, so a plain Column.

/**
 * One row of a reorderable group. [checked] null: the row has no switch, it can only move. [enabled] false greys
 * the switch out (it does nothing until another setting is on; [subtitle] can say which); the row still moves.
 * [inMore] not null: a More toggle before the switch (Message menu: the option waits under the menu's More).
 * [onTap]: what a tap on a row without a switch does.
 */
class ReorderRow(
  val key: String,
  val title: String,
  @DrawableRes val icon: Int = 0,
  val checked: Boolean? = null,
  val enabled: Boolean = true,
  val subtitle: String? = null,
  val inMore: Boolean? = null,
  val onTap: (() -> Unit)? = null
)

/** Content type of a reorderable group in the page's list (PageBlock.TYPE_* leave 10 free for it). */
private const val TYPE_REORDER = 10

/**
 * What a row with the More toggle gives to everything but its title: the list item's paddings and gaps (56dp), the
 * handle, gap and icon (72dp), the toggle's 48dp target, gap and switch (108dp).
 */
private val MORE_ROW_FIXED_WIDTH = 236.dp

/** The room a title needs at the default text size for a long single word ("Transcribe") not to break mid-word. */
private val MORE_ROW_TITLE_MIN_WIDTH = 120.dp

/** While a row is held, Telegram X's swipe-back stays off everywhere on the page. */
private val NO_SWIPE_EVERYWHERE: () -> android.graphics.Rect? = {
  android.graphics.Rect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2)
}

/**
 * A reorderable card group. [id] is the classic rows' id (search and highlight use it with the row's key).
 * [onToggle] gets a row's new switch state, [onDrop] the keys in their new order after a row was moved; both are
 * followed by host.changed(). Rows move only inside their own group. [onSwipeAway]: a row swiped to the side (as a chat of
 * the chat list) leaves the group; called once it is gone, followed by host.changed() too. [canMove] false: the order means
 * nothing, so the rows have no handles.
 */
fun PageScope.reorderGroup(
  key: String,
  id: Int,
  rows: List<ReorderRow>,
  onToggle: (key: String, checked: Boolean) -> Unit = { _, _ -> },
  onMore: (key: String, inMore: Boolean) -> Unit = { _, _ -> },
  onSwipeAway: ((key: String) -> Unit)? = null,
  canMove: Boolean = true,
  onDrop: (keys: List<String>) -> Unit
) {
  if (rows.isEmpty()) {
    return
  }
  // Same spacing as PageScope.group: none under a header, 16dp after anything else.
  val gap = groupGap()
  // The rows are listed for the page's highlight lookup (search results scroll to this group); the block draws them.
  // Unlike PageScope.group the group stays one item: rows are dragged inside it.
  val lookup = rows.map { row -> GroupRow(id, row.key, "$id:${row.key}", TYPE_REORDER) { _ -> } }
  add("r:$key", TYPE_REORDER, lookup) { ReorderGroupBlock(id, rows, gap, onToggle, onMore, onSwipeAway, canMove, onDrop) }
}

private const val OWNER_HANDLE = 1
private const val OWNER_ROW = 2

/** Drag state of one group. Changed on the main thread only (pointer input, frame callbacks). */
@Stable
private class ReorderState(val host: XgramComposeHost, val scope: CoroutineScope) {
  /** The order while a row is being dragged; null: the order the page passes in. */
  var local by mutableStateOf<List<String>?>(null)
  var dragged by mutableStateOf<String?>(null)
  /** The row gliding into its slot after it was let go. */
  var settling by mutableStateOf<String?>(null)
  /** Offset of the dragged (or settling) row from its slot. */
  var dragOffset by mutableFloatStateOf(0f)
  var owner = 0
  private var droppedAt = 0L
  private var moved = false
  /** How far the finger moved the held row (not counting scrolling): picking a row up never scrolls by itself. */
  private var travel = 0f
  private var settleJob: Job? = null

  /**
   * Where each row is laid out. Only the coordinates are kept as rows are placed (scrolling places them every frame);
   * sizes and positions are read from them while a row is held.
   */
  private val slots = HashMap<String, Slot>()
  private val offsets = HashMap<String, MutableFloatState>()
  private val jobs = HashMap<String, Job>()

  // Updated after every composition.
  var hapticView: android.view.View? = null // XgramHaptics: the Haptic feedback switch, ticks spaced out
  var spec: FiniteAnimationSpec<Float> = spring()
  var gapPx = 0f
  var incoming: List<String> = emptyList()
  var onDrop: (List<String>) -> Unit = {}

  /** The row being swiped out of the group, if rows of this group can be. */
  val swipe = SwipeState(host, scope) { hapticView }

  fun offset(key: String): MutableFloatState = offsets.getOrPut(key) { mutableFloatStateOf(0f) }

  fun slot(key: String): Slot = slots.getOrPut(key) { Slot() }

  private fun attached(key: String): LayoutCoordinates? = slots[key]?.coordinates?.takeIf { it.isAttached }

  /** The row's height in px, null while it is not laid out. */
  private fun height(key: String): Int? = attached(key)?.size?.height

  /** The top of the row's slot in the window (before the drag offset), null while it is not laid out. */
  private fun slotTop(key: String): Float? = attached(key)?.positionInWindow()?.y

  fun isMoving(key: String): Boolean = dragged == key || settling == key

  /** A tap on the row flips its switch, unless it is the release of a row that was held (or of its handle). */
  fun acceptsClick(): Boolean = dragged == null && !swipe.isBusy && SystemClock.uptimeMillis() - droppedAt > 250

  fun start(key: String, by: Int): Boolean {
    if (dragged != null || swipe.isBusy) {
      return false
    }
    swipe.clear()
    settleJob?.cancel()
    jobs.remove(key)?.cancel()
    val shift = offset(key)
    val from = if (settling == key) dragOffset else shift.floatValue
    shift.floatValue = 0f
    settling = null
    if (local == null) {
      local = incoming
    }
    dragOffset = from
    owner = by
    moved = false
    travel = 0f
    dragged = key
    XgramHaptics.longPress(hapticView)
    host.noSwipeBack(this, NO_SWIPE_EVERYWHERE)
    return true
  }

  /**
   * Moves the held row by [dy] px; it trades places with a neighbor once past half of it. [byFinger] false: the page
   * scrolled under the row.
   */
  fun drag(dy: Float, by: Int, byFinger: Boolean = true) {
    val key = dragged ?: return
    if (by != owner) {
      return
    }
    if (byFinger) {
      travel += abs(dy)
    }
    val list = (local ?: return).toMutableList()
    var index = list.indexOf(key)
    if (index < 0) {
      return
    }
    val self = (height(key) ?: 0) + gapPx
    var offset = dragOffset + dy
    var swapped = false
    while (true) {
      if (offset > 0f && index < list.size - 1) {
        val next = list[index + 1]
        val step = (height(next) ?: 0) + gapPx
        if (offset > step / 2f) {
          list[index] = next
          list[index + 1] = key
          offset -= step
          slide(next, self) // it moves up into the held row's old slot
          index++
          swapped = true
          continue
        }
      } else if (offset < 0f && index > 0) {
        val previous = list[index - 1]
        val step = (height(previous) ?: 0) + gapPx
        if (-offset > step / 2f) {
          list[index] = previous
          list[index - 1] = key
          offset += step
          slide(previous, -self)
          index--
          swapped = true
          continue
        }
      }
      break
    }
    // The row stays inside its card.
    if (index == 0 && offset < 0f) {
      offset = 0f
    }
    if (index == list.size - 1 && offset > 0f) {
      offset = 0f
    }
    dragOffset = offset
    if (swapped) {
      local = list
      moved = true
      XgramHaptics.segmentTick(hapticView)
    }
  }

  fun end(by: Int) {
    val key = dragged ?: return
    if (by != owner) {
      return
    }
    val order = local
    val from = dragOffset
    owner = 0
    droppedAt = SystemClock.uptimeMillis()
    dragged = null
    host.noSwipeBack(this, null)
    if (moved && order != null) {
      onDrop(order)
    }
    local = null
    settling = key
    settleJob?.cancel()
    settleJob = scope.launch {
      animate(from, 0f, animationSpec = spec) { value, _ -> dragOffset = value }
      if (settling == key) {
        settling = null
      }
    }
  }

  /** Accessibility: moves a row one place up or down. */
  fun moveBy(key: String, delta: Int) {
    if (dragged != null) {
      return
    }
    val list = incoming.toMutableList()
    val from = list.indexOf(key)
    val to = from + delta
    if (from < 0 || to < 0 || to >= list.size) {
      return
    }
    list.removeAt(from)
    list.add(to, key)
    onDrop(list)
  }

  /** A neighbor that traded places starts from where it was ([by] px away) and springs into its new slot. */
  private fun slide(key: String, by: Float) {
    val shift = offset(key)
    jobs.remove(key)?.cancel()
    shift.floatValue += by
    jobs[key] = scope.launch {
      animate(shift.floatValue, 0f, animationSpec = spec) { value, _ -> shift.floatValue = value }
    }
  }

  /**
   * px per second to scroll the page while the held row reaches the top app bar (positive) or the bottom of the
   * screen (negative), faster the further it goes.
   */
  fun autoScrollVelocity(view: View, density: Density): Float {
    val key = dragged ?: return 0f
    val slot = slotTop(key) ?: return 0f
    val height = height(key) ?: return 0f
    if (travel < with(density) { 8.dp.toPx() }) {
      return 0f
    }
    val location = IntArray(2)
    view.getLocationInWindow(location)
    val edge = with(density) { 16.dp.toPx() }
    val ramp = with(density) { 64.dp.toPx() }
    val bar = with(density) { 64.dp.toPx() } // the collapsed top app bar
    val max = with(density) { 900.dp.toPx() }
    val top = location[1] + host.topInset + bar + edge
    val bottom = location[1] + view.height - host.bottomInset - edge
    val rowTop = slot + dragOffset
    val rowBottom = rowTop + height
    return when {
      rowTop < top -> max * ((top - rowTop) / ramp).coerceIn(0.1f, 1f)
      rowBottom > bottom -> -max * ((rowBottom - bottom) / ramp).coerceIn(0.1f, 1f)
      else -> 0f
    }
  }
}

// A swiped row, in the numbers of the chat list's swipe (chats/XgramChatSwipe): dragged that far it comes loose, and
// holds on again only well before that; a flick lets it go earlier. Held, it follows the finger slowly and its neighbors
// lean along.
private val SWIPE_LOOSE = 84.dp
private val SWIPE_HOLD = 60.dp
private val SWIPE_FLICK = 40.dp
private val SWIPE_FLICK_VELOCITY = 900.dp
private const val SWIPE_HELD = .62f
private const val SWIPE_NEAR = .22f
private const val SWIPE_FAR = .07f

/**
 * One row on its way out of the group. Lengths are in px towards the side it goes to. Its place and size are read only
 * while laying out and drawing. Changed on the main thread only.
 */
@Stable
internal class SwipeState(val host: XgramComposeHost, val scope: CoroutineScope, val hapticView: () -> View?) {
  var key by mutableStateOf<String?>(null)
    private set
  /** 0: held, 1: loose (a little more in the bounce). */
  var free by mutableFloatStateOf(0f)
    private set
  /** How far the place of a row that left has closed, 0..1. */
  var closed by mutableFloatStateOf(0f)
    private set
  private var isDragging by mutableStateOf(false)
  private var isLeaving by mutableStateOf(false)
  private var dragged by mutableFloatStateOf(0f)
  /** The row's way once the finger is off it. */
  private var way by mutableFloatStateOf(0f)
  private var width = 0f
  private var index = 0
  private var isLoose = false
  private var isRemoved = false
  private var isStill = false
  private var job: Job? = null
  private var freeJob: Job? = null

  // Updated after every composition.
  var density: Density = Density(1f)
  var spatial: FiniteAnimationSpec<Float> = spring()
  var fastSpatial: FiniteAnimationSpec<Float> = spring()
  var effects: FiniteAnimationSpec<Float> = spring()
  var onSwipeAway: (String) -> Unit = {}

  /** Under the finger or leaving; a row only coming back can be caught, or make place for another gesture. */
  val isBusy: Boolean
    get() = isDragging || isLeaving

  private fun px(value: Dp): Float = with(density) { value.toPx() }

  /** How far the row is from its place. */
  fun shift(): Float = when {
    !isDragging -> way
    isStill -> dragged
    else -> dragged * (SWIPE_HELD + (1f - SWIPE_HELD) * free)
  }

  /** How far the row at [other] leans along with the held one. */
  fun lean(other: Int): Float {
    if (key == null || isLeaving || isStill) {
      return 0f
    }
    val part = when (abs(other - index)) {
      1 -> SWIPE_NEAR
      2 -> SWIPE_FAR
      else -> return 0f
    }
    return shift() * (1f - free) * part
  }

  /** The row fades on the last part of its way out: there may be room beside the group. */
  fun alpha(): Float = if (isLeaving && width > 0f) 1f - ((way / width - .5f) / .4f).coerceIn(0f, 1f) else 1f

  fun start(rowKey: String, index: Int, width: Float): Boolean {
    if (isBusy || index < 0) {
      return false
    }
    clear()
    this.index = index
    this.width = width
    isStill = XgramMotion.reduce()
    key = rowKey
    isDragging = true
    host.noSwipeBack(this, NO_SWIPE_EVERYWHERE)
    return true
  }

  fun drag(distance: Float) {
    if (!isDragging) {
      return
    }
    dragged = max(0f, distance)
    setLoose(dragged >= px(if (isLoose) SWIPE_HOLD else SWIPE_LOOSE))
  }

  private fun setLoose(loose: Boolean) {
    if (isLoose == loose) {
      return
    }
    isLoose = loose
    XgramHaptics.gestureThreshold(hapticView(), loose)
    animateFree(if (loose) 1f else 0f)
  }

  private fun animateFree(target: Float) {
    freeJob?.cancel()
    freeJob = scope.launch {
      animate(free, target, animationSpec = fastSpatial) { value, _ -> free = value }
    }
  }

  /** The finger is off the row; [speed] in px per second. [isCancelled]: the gesture was taken away, nothing happens. */
  fun release(speed: Float, isCancelled: Boolean) {
    if (!isDragging) {
      return
    }
    val flick = px(SWIPE_FLICK_VELOCITY)
    if (!isCancelled && (if (isLoose) speed < -flick else speed > flick && dragged >= px(SWIPE_FLICK))) {
      setLoose(!isLoose) // thrown back, or thrown away
    }
    val from = shift()
    way = from
    isDragging = false
    host.noSwipeBack(this, null)
    job?.cancel()
    if (isLoose && !isCancelled) {
      isLeaving = true
      job = scope.launch {
        launch {
          animate(from, width, max(0f, speed), effects) { value, _ -> way = value }
        }
        // Its place closes once it is nearly out
        snapshotFlow { way >= width * .8f }.first { it }
        animate(0f, 1f, animationSpec = effects) { value, _ -> closed = value.coerceIn(0f, 1f) }
        closed = 1f
        remove()
      }
    } else {
      isLoose = false
      animateFree(0f)
      job = scope.launch {
        animate(from, 0f, animationSpec = spatial) { value, _ -> way = value }
        clear()
      }
    }
  }

  private fun remove() {
    val rowKey = key
    if (rowKey != null && !isRemoved) {
      isRemoved = true
      onSwipeAway(rowKey) // the page takes the row out; its place stays closed until then
    }
  }

  /** The row is off the page: removed, or the page was closed or scrolled away while it was still leaving. */
  fun forget(rowKey: String) {
    if (key != rowKey) {
      return
    }
    if (isLeaving && !isRemoved) {
      val away = onSwipeAway
      UI.post { away(rowKey) }
    }
    clear()
  }

  fun clear() {
    if (key == null) {
      return
    }
    if (isDragging) {
      host.noSwipeBack(this, null)
    }
    key = null
    isDragging = false
    isLeaving = false
    isLoose = false
    isRemoved = false
    dragged = 0f
    way = 0f
    free = 0f
    closed = 0f
    freeJob?.cancel()
    freeJob = null
    val last = job
    job = null
    last?.cancel()
  }
}

/** For a list of its own whose rows are swiped out ([swipeAway]); [onSwipeAway] gets the row's key and takes it out. */
@Composable
internal fun rememberSwipeState(host: XgramComposeHost, onSwipeAway: (String) -> Unit): SwipeState {
  val scope = rememberCoroutineScope()
  val view by rememberUpdatedState(LocalView.current)
  val density = LocalDensity.current
  val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
  val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
  val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
  val swipe = remember(host) { SwipeState(host, scope) { view } }
  SideEffect {
    swipe.density = density
    swipe.spatial = spatial
    swipe.fastSpatial = fastSpatial
    swipe.effects = effects
    swipe.onSwipeAway = onSwipeAway
  }
  DisposableEffect(swipe) {
    onDispose { swipe.clear() }
  }
  return swipe
}

/** The row itself, inside [swipeAway]: it goes with the finger, and its neighbours lean along ([index]: its place in the list). */
@Composable
internal fun Modifier.swipedRow(rowKey: String, swipe: SwipeState, index: Int): Modifier {
  val side = if (LocalLayoutDirection.current != LayoutDirection.Rtl) -1f else 1f
  return graphicsLayer {
    val isSwiped = swipe.key == rowKey
    translationX = side * (if (isSwiped) swipe.shift() else swipe.lean(index))
    alpha = if (isSwiped) swipe.alpha() else 1f
  }
}

/** What a swiped row leaves behind: Remove, squeezed out of the gap, then as tall as the row once it is loose. */
private fun DrawScope.drawSwipeAction(swipe: SwipeState, toLeft: Boolean, icon: Painter, held: Color, loose: Color, onHeld: Color, onLoose: Color) {
  val w = min(swipe.shift() - 8.dp.toPx(), size.width)
  if (w <= 0f) {
    return
  }
  val free = swipe.free
  val part = free.coerceIn(0f, 1f)
  val alpha = 1f - swipe.closed
  val full = size.height * (1f - swipe.closed)
  val h = min(full, full * (.7f + .3f * free))
  if (h <= 0f || alpha <= 0f) {
    return
  }
  val left = if (toLeft) size.width - w else 0f
  val pill = min(w, h) / 2f
  val radius = min(pill, pill + (16.dp.toPx() - pill) * part)
  drawRoundRect(lerp(held, loose, part), Offset(left, (full - h) / 2f), Size(w, h), CornerRadius(radius), alpha = alpha)
  val seen = ((w - 20.dp.toPx()) / 20.dp.toPx()).coerceIn(0f, 1f)
  if (seen > 0f) {
    val side = 24.dp.toPx()
    withTransform({
      translate(left + (w - side) / 2f, (full - side) / 2f)
      val grown = seen * (.85f + .25f * free)
      scale(grown, grown, Offset(side / 2f, side / 2f))
    }) {
      with(icon) {
        draw(Size(side, side), seen * alpha, ColorFilter.tint(lerp(onHeld, onLoose, part)))
      }
    }
  }
}

/** Holds the coordinates of one row's slot (set as it is placed, read only while a row is held). */
private class Slot {
  var coordinates: LayoutCoordinates? = null
}

@Composable
private fun ReorderGroupBlock(
  id: Int,
  rows: List<ReorderRow>,
  topGap: Dp,
  onToggle: (String, Boolean) -> Unit,
  onMore: (String, Boolean) -> Unit,
  onSwipeAway: ((String) -> Unit)?,
  canMove: Boolean,
  onDrop: (List<String>) -> Unit
) {
  val host = LocalXgramHost.current
  val density = LocalDensity.current
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
  val state = remember { ReorderState(host, scope) }
  val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
  val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
  val currentOnDrop by rememberUpdatedState(onDrop)
  val currentOnSwipeAway by rememberUpdatedState(onSwipeAway)
  val incoming = rows.map { it.key }
  val gap = if (isClassic) 0.dp else ListItemDefaults.SegmentedGap // the classic design has lines instead
  val gapPx = with(density) { gap.toPx() }

  SideEffect {
    state.hapticView = view
    state.spec = spec
    state.gapPx = gapPx
    state.incoming = incoming
    state.onDrop = { keys ->
      currentOnDrop(keys)
      host.changed()
    }
    state.swipe.density = density
    state.swipe.spatial = spec
    state.swipe.fastSpatial = fastSpatial
    state.swipe.effects = effects
    state.swipe.onSwipeAway = { key ->
      currentOnSwipeAway?.invoke(key)
      host.changed()
    }
  }
  DisposableEffect(state) {
    onDispose { host.noSwipeBack(state, null) }
  }

  // Dragging near the top or bottom of the screen scrolls the page: the scroll goes to the page's list (and the
  // collapsing app bar) through nested scrolling, and the held row is moved back by what scrolled, so it stays
  // under the finger.
  val dispatcher = remember { NestedScrollDispatcher() }
  val connection = remember { object : NestedScrollConnection {} }
  if (state.dragged != null) {
    LaunchedEffect(Unit) {
      var last = 0L
      while (true) {
        val now = withFrameNanos { it }
        if (last != 0L) {
          val velocity = state.autoScrollVelocity(view, density)
          if (velocity != 0f) {
            val delta = Offset(0f, velocity * ((now - last) / 1_000_000_000f))
            val pre = dispatcher.dispatchPreScroll(delta, NestedScrollSource.UserInput)
            val post = dispatcher.dispatchPostScroll(pre, delta - pre, NestedScrollSource.UserInput)
            val scrolled = pre.y + post.y
            if (scrolled != 0f) {
              state.drag(-scrolled, state.owner, byFinger = false)
            }
          }
        }
        last = now
      }
    }
  }

  val order = state.local ?: incoming
  val byKey = rows.associateBy { it.key }
  val shown = order.filter { byKey.containsKey(it) }
  val hasMoreToggle = rows.any { it.inMore != null }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    // Rows with the More toggle on a narrow screen (the Fold's cover screen) or with large text: the decorative icons
    // and the gap before the switch give their room to the titles, which would otherwise break single words mid-word.
    // The whole group at once, so its rows stay aligned.
    val compact = hasMoreToggle && maxWidth - MORE_ROW_FIXED_WIDTH < MORE_ROW_TITLE_MIN_WIDTH * density.fontScale
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = topGap)
        .nestedScroll(connection, dispatcher),
      verticalArrangement = Arrangement.spacedBy(gap)
    ) {
      shown.forEachIndexed { index, rowKey ->
        key(rowKey) {
          ReorderItem(id, byKey.getValue(rowKey), index, shown.size, state, onToggle, onMore, compact, canSwipe = onSwipeAway != null, canMove = canMove)
        }
      }
    }
  }
}

@Composable
private fun ReorderItem(
  id: Int,
  row: ReorderRow,
  index: Int,
  count: Int,
  state: ReorderState,
  onToggle: (String, Boolean) -> Unit,
  onMore: (String, Boolean) -> Unit,
  compact: Boolean,
  canSwipe: Boolean,
  canMove: Boolean
) {
  val host = LocalXgramHost.current
  val view = LocalView.current
  val rowKey = row.key
  val isDragged = state.dragged == rowKey
  val slide = state.offset(rowKey)
  val slot = remember(rowKey) { state.slot(rowKey) }
  val swipe = state.swipe
  // A held or swiped row is a card of its own; the others keep the group's corners for their place in it.
  val shapes = if (isClassic) {
    ClassicRowShapes
  } else if (isDragged || swipe.key == rowKey) {
    ListItemDefaults.segmentedShapes(index = 0, count = 1)
  } else {
    ListItemDefaults.segmentedShapes(index = index, count = count)
  }

  // The held row is the M3E dragged list item: the row reports the drag as a DragInteraction, and SegmentedListItem
  // draws its dragged state (tertiaryContainer and onTertiaryContainer, CornerLarge, 8dp elevation) and animates in and
  // out of it itself.
  val interactions = remember { MutableInteractionSource() }
  if (isDragged) {
    LaunchedEffect(interactions) {
      val start = DragInteraction.Start()
      interactions.emit(start)
      try {
        awaitCancellation()
      } finally {
        interactions.tryEmit(DragInteraction.Stop(start))
      }
    }
  }

  // A search result for this row: once the page has scrolled to the group, make sure the row itself is on screen.
  val requester = remember { BringIntoViewRequester() }
  val highlight = LocalXgramHighlight.current
  if (highlight != null && highlight.matches(id, rowKey)) {
    LaunchedEffect(highlight) {
      snapshotFlow { highlight.progress.value > 0f }.first { it }
      requester.bringIntoView()
    }
  }

  val moveUp = str(R.string.XgramComposeMoveUp)
  val moveDown = str(R.string.XgramComposeMoveDown)
  val removeLabel = str(R.string.Remove)
  val swipeModifier = if (canSwipe) Modifier.swipeAway(rowKey, state) else Modifier
  // The side a swiped row goes to: 1 right, -1 left (as in the chat list)
  val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
  val modifier = Modifier
    .zIndex(if (state.isMoving(rowKey)) 1f else 0f)
    .bringIntoViewRequester(requester)
    .then(swipeModifier)
    .onPlaced { coordinates -> slot.coordinates = coordinates }
    .then(if (canMove) Modifier.pointerInput(rowKey) {
      // Holding a row anywhere picks it up too.
      detectDragGesturesAfterLongPress(
        onDragStart = { state.start(rowKey, OWNER_ROW) },
        onDragEnd = { state.end(OWNER_ROW) },
        onDragCancel = { state.end(OWNER_ROW) },
        onDrag = { change, amount ->
          if (state.owner == OWNER_ROW && state.dragged == rowKey) {
            change.consume()
            state.drag(amount.y, OWNER_ROW)
          }
        }
      )
    } else Modifier)
    .graphicsLayer {
      translationY = if (state.isMoving(rowKey)) state.dragOffset else slide.floatValue
      if (canSwipe) {
        val isSwiped = swipe.key == rowKey
        translationX = side * (if (isSwiped) swipe.shift() else swipe.lean(index))
        alpha = if (isSwiped) swipe.alpha() else 1f
      }
    }
    .classicLine(index < count - 1 && !isDragged, start = 16.dp)
    .semantics {
      val actions = ArrayList<CustomAccessibilityAction>(3)
      if (canMove && index > 0) {
        actions.add(CustomAccessibilityAction(moveUp) { state.moveBy(rowKey, -1); true })
      }
      if (canMove && index < count - 1) {
        actions.add(CustomAccessibilityAction(moveDown) { state.moveBy(rowKey, 1); true })
      }
      if (canSwipe) {
        actions.add(CustomAccessibilityAction(removeLabel) { swipe.onSwipeAway(rowKey); true })
      }
      customActions = actions
    }

  val leading: @Composable () -> Unit = {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (canMove) DragHandle(rowKey, state)
      if (row.icon != 0 && !compact) {
        if (canMove) Spacer(Modifier.width(8.dp))
        RowIcon(row.icon)
      }
    }
  }
  val colors = settingsRowColors(id, rowKey)
  val checked = row.checked
  val subtitle = row.subtitle
  val supporting: (@Composable () -> Unit)? = if (subtitle != null) {
    { Text(subtitle) }
  } else {
    null
  }
  if (checked != null) {
    val change: (Boolean) -> Unit = {
      // Letting go of a row that was held without moving it must not flip its switch.
      if (state.acceptsClick()) {
        onToggle(rowKey, it)
        XgramHaptics.toggle(view, it) // the switch's haptic (Pixel apps)
        host.changed()
      }
    }
    // A disabled row only stops the switch: holding it (and its handle) still moves it.
    SegmentedListItem(
      onClick = { change(!checked) },
      shapes = shapes,
      modifier = modifier.semantics {
        role = Role.Switch
        toggleableState = ToggleableState(checked)
      },
      enabled = row.enabled,
      leadingContent = leading,
      trailingContent = {
        val inMore = row.inMore
        if (inMore != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            MoreToggle(inMore, row.enabled) {
              // letting go of a row that was held (picked up, moved or not) must not flip it either
              if (state.acceptsClick()) {
                onMore(rowKey, it)
                host.changed()
              }
            }
            // compact: the toggle's 48dp target already keeps 4dp around its 40dp button
            if (!compact) {
              Spacer(Modifier.width(8.dp))
            }
            SettingsSwitch(checked, row.enabled, change)
          }
        } else {
          SettingsSwitch(checked, row.enabled, change)
        }
      },
      supportingContent = supporting,
      colors = colors,
      interactionSource = interactions,
      content = { Text(row.title) }
    )
  } else {
    // A row that can only move: the interactive item too, so its press and dragged states match the rows around it. A
    // tap does nothing unless the row has something for it; screen readers read its text as one label, with the move
    // actions.
    val onTap = row.onTap
    val description = if (subtitle != null) row.title + ", " + subtitle else row.title
    SegmentedListItem(
      onClick = {
        // letting go of a row that was held is no tap
        if (onTap != null && state.acceptsClick()) {
          onTap()
        }
      },
      shapes = shapes,
      modifier = modifier.clearAndSetSemantics {
        contentDescription = description
        if (onTap != null) {
          role = Role.Button
          onClick { onTap(); true }
        }
      },
      leadingContent = leading,
      supportingContent = supporting,
      colors = colors,
      interactionSource = interactions,
      content = { Text(row.title) }
    )
  }
}

/**
 * Lets a row be swiped out of its group: the gesture, Remove in the gap behind the row, and the place that closes after
 * it. A row that comes back (Undo) opens its place again. The row itself moves in its own layer, further in.
 */
@Composable
private fun Modifier.swipeAway(rowKey: String, state: ReorderState): Modifier =
  swipeAway(rowKey, state.swipe, isNew = state.incoming.isNotEmpty() && !state.incoming.contains(rowKey), indexOf = { if (state.dragged == null) state.incoming.indexOf(rowKey) else -1 })

/**
 * [isNew]: it opens its place. [indexOf]: its place in the list, below 0 when it can't be swiped now. [onlyFromList]: what the
 * row stands for stays, so it isn't shown as deleting.
 */
@Composable
internal fun Modifier.swipeAway(rowKey: String, swipe: SwipeState, isNew: Boolean, onlyFromList: Boolean = false, indexOf: () -> Int): Modifier {
  val place by rememberUpdatedState(indexOf)
  val toLeft = LocalLayoutDirection.current != LayoutDirection.Rtl
  val scheme = MaterialTheme.colorScheme
  val icon = tgxIcon(if (onlyFromList) R.drawable.baseline_close_24 else R.drawable.baseline_delete_24)
  // A row that wasn't in the group a moment ago; not when the page opens
  val open = remember(rowKey) { mutableFloatStateOf(if (isNew) 0f else 1f) }
  LaunchedEffect(rowKey) {
    if (open.floatValue < 1f) {
      animate(open.floatValue, 1f, animationSpec = swipe.effects) { value, _ -> open.floatValue = value.coerceIn(0f, 1f) }
    }
  }
  DisposableEffect(rowKey) {
    onDispose { swipe.forget(rowKey) }
  }
  return this
    .layout { measurable, constraints ->
      val placeable = measurable.measure(constraints)
      val part = open.floatValue * (if (swipe.key == rowKey) 1f - swipe.closed else 1f)
      layout(placeable.width, (placeable.height * part).roundToInt()) {
        placeable.placeWithLayer(0, 0) { alpha = open.floatValue }
      }
    }
    .drawBehind {
      if (swipe.key == rowKey) {
        if (onlyFromList) {
          drawSwipeAction(swipe, toLeft, icon, scheme.secondaryContainer, scheme.secondary, scheme.onSecondaryContainer, scheme.onSecondary)
        } else {
          drawSwipeAction(swipe, toLeft, icon, scheme.errorContainer, scheme.error, scheme.onErrorContainer, scheme.onError)
        }
      }
    }
    .pointerInput(rowKey, toLeft) {
      val side = if (toLeft) -1f else 1f
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var distance = 0f
        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
          val moved = change.position - down.position
          if (over * side > 0f && abs(moved.x) > abs(moved.y) && swipe.start(rowKey, place(), size.width.toFloat())) {
            change.consume()
            distance = over * side
          }
        } ?: return@awaitEachGesture
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        tracker.addPointerInputChange(first)
        swipe.drag(distance)
        // Every move is this row's now, also one that only goes up or down (horizontalDrag leaves those to the page)
        val isDone = drag(down.id) { change ->
          distance += change.positionChange().x * side
          tracker.addPointerInputChange(change)
          change.consume()
          swipe.drag(distance)
        }
        swipe.release(tracker.calculateVelocity().x * side, isCancelled = !isDone)
      }
    }
}

/**
 * The More toggle of a Message menu row: a standard icon toggle button, secondaryContainer while the option waits
 * under More. Its taps are its own (no switch flip); holding it picks the row up, as anywhere on the row.
 */
@Composable
private fun MoreToggle(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
  val label = str(R.string.XgramMenuUnderMore)
  IconToggleButton(
    checked = checked,
    onCheckedChange = onChange,
    enabled = enabled,
    colors = IconButtonDefaults.iconToggleButtonColors(
      checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
      checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ),
    modifier = Modifier.semantics { contentDescription = label }
  ) {
    Icon(tgxIcon(R.drawable.baseline_more_horiz_24), contentDescription = null, modifier = Modifier.size(24.dp))
  }
}

/** The handle picks the row up at once; its touches never reach the row (no switch flip, no page scroll). */
@Composable
private fun DragHandle(rowKey: String, state: ReorderState) {
  Box(
    modifier = Modifier
      .size(40.dp)
      .xgramNoSwipeBack()
      .pointerInput(rowKey) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          down.consume()
          if (!state.start(rowKey, OWNER_HANDLE)) {
            return@awaitEachGesture
          }
          try {
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (change.changedToUpIgnoreConsumed()) {
                change.consume()
                break
              }
              val dy = change.positionChangeIgnoreConsumed().y
              change.consume()
              if (dy != 0f) {
                state.drag(dy, OWNER_HANDLE)
              }
            }
          } finally {
            state.end(OWNER_HANDLE)
          }
        }
      },
    contentAlignment = Alignment.Center
  ) {
    Icon(
      tgxIcon(R.drawable.baseline_drag_handle_24),
      contentDescription = null,
      modifier = Modifier.size(24.dp),
      // the leading slot's content color: onSurfaceVariant at rest, the dragged and disabled colors like the row icon
      tint = LocalContentColor.current
    )
  }
}
