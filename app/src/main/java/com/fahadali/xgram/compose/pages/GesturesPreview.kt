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

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramDoubleTapReaction
import com.fahadali.xgram.chats.XgramSwipeActions
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.compose.ui.xgramNoSwipeBack
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.thunderdog.challegram.R
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.unsorted.Settings

internal val GESTURES_PREVIEW = 232.dp

// As far as a bubble follows the finger, where letting go acts, and from one action to the next (TGMessage, bubbles)
private const val MOVE_MAX = 64f
private const val THRESHOLD = 42f
private const val STEP = 28f

/** What a swipe can do: from the setting [id], an icon or a reaction. */
private class Act(val id: Int, @param:DrawableRes val icon: Int, val emoji: String?, val name: String)

/** What was just tried, for the line under the messages. */
private class Tried(val id: Int, @param:DrawableRes val icon: Int, val emoji: String?, val gesture: String, val name: String)

/** The actions of a swipe and the one in the middle, laid out as TGMessage.computeQuickButtons and XgramSwipeActions.arrange do. */
private fun swipeActions(tdlib: Tdlib, toRight: Boolean): Pair<List<Act>, Int> {
  val chosen = XgramSettings.instance().swipeAction(toRight)
  if (chosen == XgramSwipeActions.NOTHING) return emptyList<Act>() to 0
  val rowId = if (toRight) R.id.btn_xgramSwipeRight else R.id.btn_xgramSwipeLeft
  fun act(action: Int, id: Int) = Act(id, XgramSwipeActions.iconOf(action), null, XgramSwipeActions.name(action))
  val usual = XgramSwipeActions.defaultAction(toRight)
  val isIn = XgramSwipeActions.builtIn() and (if (toRight) XgramSwipeActions.BUILT_IN_SHARE else XgramSwipeActions.BUILT_IN_REPLY) != 0
  val row = if (isIn) listOf(act(usual, if (chosen == usual) rowId else R.id.btn_chatSwipes)) else emptyList()
  val reactions = Settings.instance().getQuickReactions(tdlib).map {
    Act(R.id.btn_quick_reaction, 0, XgramDoubleTapReaction.emoji(tdlib, TD.toReactionType(it)), XgramSwipeActions.name(XgramSwipeActions.REACT))
  }
  val before = reactions.filterIndexed { i, _ -> i % 2 == 1 }.reversed()
  val after = reactions.filterIndexed { i, _ -> i % 2 == 0 }
  if (toRight && chosen == XgramSwipeActions.REACT && reactions.isNotEmpty()) {
    return before + after + row to if (after.isEmpty()) before.size - 1 else before.size
  }
  val list = (if (toRight) row else before + row + after).toMutableList()
  var middle = if (toRight) 0 else before.size
  if (chosen == XgramSwipeActions.REACT) {
    middle = (middle until list.size).firstOrNull { list[it].emoji != null } ?: (middle - 1 downTo 0).firstOrNull { list.getOrNull(it)?.emoji != null } ?: middle
  } else if (chosen != usual) {
    middle = middle.coerceIn(0, list.size)
    list.add(middle, act(chosen, rowId))
  }
  return list to middle
}

/** One message to try the gestures on. */
private class TryState(val isMine: Boolean) {
  val drag = Animatable(0f)
  val press = Animatable(1f)
  var acts by mutableStateOf<List<Act>>(emptyList())
  var choice by mutableIntStateOf(0)
  var isArmed by mutableStateOf(false)
  var reaction by mutableStateOf<String?>(null)
  var selection by mutableStateOf<TextRange?>(null)
  var layout: TextLayoutResult? = null

  fun begin(tdlib: Tdlib, toRight: Boolean): Int {
    val (list, middle) = swipeActions(tdlib, toRight)
    acts = list
    choice = middle
    return middle
  }

  fun swiped(toRight: Boolean): Tried {
    val act = acts.getOrNull(choice)
    val gesture = s(if (toRight) R.string.XgramTrySwipeRight else R.string.XgramTrySwipeLeft)
    if (act == null) {
      return Tried(if (toRight) R.id.btn_xgramSwipeRight else R.id.btn_xgramSwipeLeft, R.drawable.baseline_block_24, null, gesture, XgramSwipeActions.name(XgramSwipeActions.NOTHING))
    }
    if (act.emoji != null) react(act.emoji)
    return Tried(act.id, act.icon, act.emoji, gesture, act.name)
  }

  fun doubleTapped(tdlib: Tdlib): Tried {
    val action = XgramSettings.instance().doubleTapAction(isMine)
    val id = if (isMine) R.id.btn_xgramDoubleTapOwn else R.id.btn_xgramDoubleTapReact
    val emoji = if (action == XgramSwipeActions.REACT) XgramDoubleTapReaction.emoji(tdlib, XgramDoubleTapReaction.current(tdlib)) else null
    if (emoji != null) react(emoji)
    return Tried(id, XgramSwipeActions.iconOf(action), emoji, s(R.string.XgramTryDoubleTap), XgramSwipeActions.name(action))
  }

  /** Again: taken back, as in a chat. */
  private fun react(emoji: String) {
    reaction = if (reaction == emoji) null else emoji
  }
}

/** A message received and one of your own: swipes, double taps, a tap on the time and hold and drag do here what they do in a chat. */
@Composable
internal fun GesturesPreview() {
  val host = LocalXgramHost.current
  host.version // read: a choice is played as it is made
  val settings = XgramSettings.instance()
  val motion = MaterialTheme.motionScheme
  val maxPx = with(LocalDensity.current) { MOVE_MAX.dp.toPx() }
  val received = remember { TryState(false) }
  val own = remember { TryState(true) }
  var tried by remember { mutableStateOf<Tried?>(null) }
  LaunchedEffect(tried) {
    if (tried != null) {
      delay(4000)
      tried = null
    }
    received.selection = null
    own.selection = null
  }

  // The choice that was just made plays once
  val choices = listOf<Any>(
    settings.swipeAction(false), settings.swipeAction(true), XgramSwipeActions.builtIn(), Settings.instance().getQuickReactions(host.tdlib).joinToString(),
    settings.doubleTapAction(false), settings.doubleTapAction(true), XgramDoubleTapReaction.key(host.tdlib), settings.textSelectDrag(), settings.tapTimeForDetails(), settings.holdVideoSpeed()
  )
  val seen = remember { arrayOf(choices) }
  val settle = motion.defaultSpatialSpec<Float>()
  LaunchedEffect(choices) {
    val before = seen[0]
    seen[0] = choices
    val changed = choices.indices.firstOrNull { choices[it] != before[it] } ?: return@LaunchedEffect
    listOf(received, own).forEach {
      it.isArmed = false
      it.drag.snapTo(0f)
      it.press.snapTo(1f)
    }
    delay(400) // the sheet it was picked in goes first
    when (changed) {
      0, 3 -> received.playSwipe(host.tdlib, false, maxPx, settle) { tried = it }
      1 -> received.playSwipe(host.tdlib, true, maxPx, settle) { tried = it }
      2 -> received.playSwipe(host.tdlib, (choices[2] as Int) xor (before[2] as Int) and XgramSwipeActions.BUILT_IN_REPLY == 0, maxPx, settle) { tried = it }
      4 -> tried = received.playDoubleTap(host.tdlib, settle)
      5 -> tried = own.playDoubleTap(host.tdlib, settle)
      6 -> tried = (if (settings.doubleTapAction(false) == XgramSwipeActions.REACT) received else own).also { it.reaction = null }.playDoubleTap(host.tdlib, settle)
      7 -> if (settings.textSelectDrag()) {
        received.layout?.let { layout ->
          val first = layout.getWordBoundary(0)
          val last = layout.getWordBoundary(layout.layoutInput.text.length * 2 / 3)
          received.selection = first
          delay(350)
          received.selection = TextRange(first.min, last.max)
        }
        tried = Tried(R.id.btn_xgramTextSelectDrag, R.drawable.baseline_format_text_24, null, s(R.string.XgramTryDrag), s(R.string.XgramTrySelected))
      }
      8 -> tried = timeTapped()
      9 -> tried = Tried(R.id.btn_xgramHoldVideoSpeed, if (settings.holdVideoSpeed()) R.drawable.baseline_fast_forward_24 else R.drawable.baseline_speed_24, null, s(R.string.XgramTryVideo), if (settings.holdVideoSpeed()) "2×" else "1×")
    }
  }

  Picture(GESTURES_PREVIEW, s(R.string.XgramGesturesPreview), Modifier.xgramNoSwipeBack()) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(horizontal = 14.dp, vertical = 12.dp)) {
      Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
        TryMessage(received, s(R.string.XgramTextIconsText1), "9:41") { tried = it }
        TryMessage(own, s(R.string.XgramMenusBarsText1), "9:42") { tried = it }
      }
      Result(tried)
    }
  }
}

private fun timeTapped(): Tried =
  if (XgramSettings.instance().tapTimeForDetails()) {
    Tried(R.id.btn_xgramTapTimeDetails, R.drawable.baseline_info_24, null, s(R.string.XgramTryTapTime), s(R.string.XgramTryDetails))
  } else {
    Tried(R.id.btn_xgramTapTimeDetails, R.drawable.baseline_more_horiz_24, null, s(R.string.XgramTryTapTime), s(R.string.XgramTryMenu))
  }

private suspend fun TryState.playSwipe(tdlib: Tdlib, toRight: Boolean, maxPx: Float, settle: FiniteAnimationSpec<Float>, onLetGo: (Tried) -> Unit) {
  begin(tdlib, toRight)
  val end = (if (acts.isEmpty()) maxPx * .18f else maxPx) * (if (toRight) 1f else -1f)
  drag.animateTo(end, tween(420)) { isArmed = acts.isNotEmpty() && abs(value) >= maxPx * THRESHOLD / MOVE_MAX }
  delay(if (acts.isEmpty()) 60 else 420)
  reaction = null
  onLetGo(swiped(toRight))
  isArmed = false
  drag.animateTo(0f, settle)
}

private suspend fun TryState.playDoubleTap(tdlib: Tdlib, settle: FiniteAnimationSpec<Float>): Tried {
  repeat(2) {
    press.animateTo(.95f, tween(70))
    press.animateTo(1f, tween(90))
  }
  val result = doubleTapped(tdlib)
  press.animateTo(1f, settle)
  return result
}

@Composable
private fun TryMessage(state: TryState, text: String, time: String, onTried: (Tried) -> Unit) {
  settingsVersion()
  val host = LocalXgramHost.current
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val settle = motion.defaultSpatialSpec<Float>()
  val tried by rememberUpdatedState(onTried)
  Box(
    Modifier.fillMaxWidth().pointerInput(state) {
      val maxPx = MOVE_MAX.dp.toPx()
      val threshold = THRESHOLD.dp.toPx()
      val step = STEP.dp.toPx() * 1.2f
      var raw = 0f
      var startY = 0f
      var side = 0
      var middle = 0
      fun back() {
        state.isArmed = false
        scope.launch { state.drag.animateTo(0f, settle) }
      }
      fun moved(change: PointerInputChange) {
        raw += change.positionChange().x
        val now = if (raw > 0f) 1 else -1
        if (now != side) {
          side = now
          startY = change.position.y
          middle = state.begin(host.tdlib, raw > 0f)
        }
        val x = if (state.acts.isEmpty()) raw * .15f else raw
        scope.launch { state.drag.snapTo(x.coerceIn(-maxPx, maxPx)) }
        val isArmed = state.acts.isNotEmpty() && abs(raw) >= threshold
        if (isArmed != state.isArmed) {
          state.isArmed = isArmed
          if (isArmed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
        if (isArmed) {
          // Up or down picks another one, as in a chat
          val choice = (middle + ((change.position.y - startY) / step).roundToInt()).coerceIn(0, state.acts.lastIndex)
          if (choice != state.choice) {
            state.choice = choice
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
          }
        }
        change.consume()
      }
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
          raw = over
          side = 0
          change.consume()
        } ?: return@awaitEachGesture
        // Not detectHorizontalDragGestures: it leaves out a finger that only goes up or down
        val isDone = drag(first.id) { moved(it) }
        if (isDone && (state.isArmed || state.acts.isEmpty() && abs(raw) >= threshold)) tried(state.swiped(raw > 0f))
        back()
      }
    }
  ) {
    Acts(state, Modifier.align(if (state.drag.value > 0f) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight))
    val container = if (state.isMine) scheme.primary else scheme.surface
    val content = if (state.isMine) scheme.onPrimary else scheme.onSurface
    Column(
      Modifier
        .align(if (state.isMine) Alignment.CenterEnd else Alignment.CenterStart)
        .absoluteOffset { IntOffset(state.drag.value.roundToInt(), 0) }
        .graphicsLayer {
          scaleX = state.press.value
          scaleY = state.press.value
        }
        .clip(bubbleShape())
        .background(container)
        .pointerInput(state) {
          detectTapGestures(
            onDoubleTap = { tried(state.doubleTapped(host.tdlib)) },
            onTap = { tried(Tried(0, R.drawable.baseline_more_horiz_24, null, s(R.string.XgramTryTap), s(R.string.XgramTryMenu))) }
          )
        }
        .padding(start = 14.dp, end = 6.dp, top = 9.dp, bottom = 9.dp)
    ) {
      Row(verticalAlignment = Alignment.Bottom) {
        val marker = lerp(container, if (state.isMine) scheme.onPrimary else scheme.primary, .32f)
        Text(
          text, style = MaterialTheme.typography.bodyMedium, color = content, maxLines = 1, onTextLayout = { state.layout = it },
          modifier = Modifier
            .weight(1f, fill = false)
            .drawBehind {
              val range = state.selection
              val layout = state.layout
              if (range != null && layout != null) drawPath(layout.getPathForRange(range.min, min(range.max, layout.layoutInput.text.length)), marker)
            }
            .pointerInput(state) {
              var first = TextRange.Zero
              fun word(x: Float, y: Float): TextRange? = state.layout?.let { it.getWordBoundary(it.getOffsetForPosition(androidx.compose.ui.geometry.Offset(x, y))) }
              detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                  if (XgramSettings.instance().textSelectDrag()) {
                    first = word(at.x, at.y) ?: TextRange.Zero
                    state.selection = first
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  }
                },
                onDragCancel = { state.selection = null },
                onDragEnd = {
                  if (state.selection != null) {
                    tried(Tried(R.id.btn_xgramTextSelectDrag, R.drawable.baseline_format_text_24, null, s(R.string.XgramTryDrag), s(R.string.XgramTrySelected)))
                  }
                }
              ) { change, _ ->
                val to = if (state.selection != null) word(change.position.x, change.position.y) else null
                if (to != null) state.selection = TextRange(min(first.min, to.min), max(first.max, to.max))
              }
            }
        )
        Text(
          time, style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = .75f), maxLines = 1,
          modifier = Modifier.clip(CircleShape).pointerInput(Unit) { detectTapGestures { tried(timeTapped()) } }.padding(horizontal = 8.dp, vertical = 2.dp)
        )
      }
      val reaction = state.reaction
      val last = remember { arrayOf("") }
      if (reaction != null) last[0] = reaction
      AnimatedVisibility(
        reaction != null, enter = expandVertically(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) {
        Box(Modifier.padding(top = 6.dp).background(if (state.isMine) scheme.onPrimary.copy(alpha = .2f) else scheme.secondaryContainer, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp)) {
          Text(last[0], style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
      }
    }
  }
}

/** The actions in the room the bubble left: the one that letting go picks is level with it, filled once it would act. */
@Composable
private fun Acts(state: TryState, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val moved = state.drag.value
  if (moved == 0f || state.acts.isEmpty()) return
  Box(modifier) {
    state.acts.forEachIndexed { i, act ->
      key(i) {
        val isChosen = i == state.choice
        val size by animateFloatAsState(if (isChosen) if (state.isArmed) 1.1f else .85f else .62f, motion.fastSpatialSpec(), label = "xgramAct")
        val place by animateFloatAsState((i - state.choice) * STEP, motion.fastSpatialSpec(), label = "xgramActPlace")
        val fill by animateFloatAsState(if (isChosen && state.isArmed) 1f else 0f, motion.fastEffectsSpec(), label = "xgramActFill")
        Box(
          Modifier
            .size(32.dp)
            .graphicsLayer {
              // Half way between the picture's edge and the bubble
              translationX = (if (moved > 0f) 1f else -1f) * (abs(moved) / 2f - 30.dp.toPx())
              translationY = place.dp.toPx()
              // They grow out of nothing, no alpha: a layer with one is cut at its parent's edge
              val grown = (abs(moved) / THRESHOLD.dp.toPx()).coerceIn(0f, 1f)
              scaleX = size * grown
              scaleY = size * grown
            }
            .background(lerp(scheme.surfaceContainerHighest, scheme.tertiaryContainer, fill), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          if (act.emoji != null) {
            Text(act.emoji, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
          } else {
            Icon(tgxIcon(act.icon), contentDescription = null, tint = lerp(scheme.onSurfaceVariant, scheme.onTertiaryContainer, fill), modifier = Modifier.size(19.dp))
          }
        }
      }
    }
  }
}

/** What the finger did and what it does in a chat; before that, what to try. A tap on it goes to its setting. */
@Composable
private fun Result(tried: Tried?) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  AnimatedContent(
    tried, Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center, label = "xgramTried",
    transitionSpec = { scaleIn(motion.defaultSpatialSpec(), initialScale = .85f) + fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }
  ) { it ->
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      if (it == null) {
        settingsVersion()
        Text(
          s(if (XgramSettings.instance().textSelectDrag()) R.string.XgramGesturesTryHold else R.string.XgramGesturesTry), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1,
          autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize, stepSize = .5.sp)
        )
      } else {
        Row(
          (if (it.id != 0) Modifier.from(it.id, CircleShape) else Modifier.clip(CircleShape)).height(36.dp).background(scheme.primaryContainer).padding(start = 12.dp, end = 16.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (it.emoji != null) {
            Text(it.emoji, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
          } else {
            Icon(tgxIcon(it.icon), contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
          }
          Text(it.gesture, style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
          Text(it.name, style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}
