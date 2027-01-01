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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.SheetState
import androidx.compose.material3.SliderState
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.graphics.shapes.RoundedPolygon
import com.fahadali.xgram.compose.theme.LocalClassic

// Material's Expressive parts that Telegram X's classic design has another look for. They have the same names as Material's: a
// page imports them from here and is right in both designs.

/** Whether this is drawn in the classic design. */
internal val isClassic: Boolean
  @Composable @ReadOnlyComposable get() = LocalClassic.current != null

/** Behind what has no picture (a folder's badge, a file's): a tint in Expressive, Telegram X's grey in the classic design. */
internal val boxColor: Color
  @Composable @ReadOnlyComposable get() = if (isClassic) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer

/** The room a page's own item leaves at its sides: in the classic design [SettingsPage] has left it already. */
internal val itemSide: Dp
  @Composable @ReadOnlyComposable get() = if (isClassic) 0.dp else 16.dp

/** The height of a page's bar: Telegram X's in the classic design. */
@Composable
internal fun barHeight(expressive: Dp): Dp = if (isClassic) ClassicBarHeight else expressive

internal val ClassicBarHeight = 56.dp

/**
 * What holds a page's bar, the status bar's room in it: nothing of its own in Expressive, Telegram X's header in the classic
 * design, its color and text colors for everything inside and its shadow on the page.
 */
@Composable
internal fun BarSurface(content: @Composable () -> Unit) {
  val classic = LocalClassic.current
  if (classic == null) {
    content()
    return
  }
  Box(Modifier.zIndex(1f).shadow(2.dp).background(classic.header)) {
    MaterialTheme(colorScheme = classic.bar) {
      CompositionLocalProvider(LocalContentColor provides classic.headerIcon, content = content)
    }
  }
}

/** One of Material's shapes; a plain circle in the classic design. */
@Composable
internal fun RoundedPolygon.toShape(): Shape = if (isClassic) CircleShape else toShape(startAngle = 0)

/** A thin line under a row ([isShown]), from [start] on, as between Telegram X's rows. Nothing in Expressive. */
@Composable
internal fun Modifier.classicLine(isShown: Boolean, start: Dp = 72.dp): Modifier {
  val classic = LocalClassic.current
  if (classic == null || !isShown) return this
  val color = classic.scheme.outlineVariant
  return drawWithContent {
    drawContent()
    val from = start.toPx()
    val left = if (layoutDirection == LayoutDirection.Rtl) 0f else from
    drawRect(color, Offset(left, size.height - 1f), Size(size.width - from, 1f))
  }
}

/** The corners of a row in a group: none in the classic design, its rows go from edge to edge. */
internal val ClassicRowShapes = ListItemShapes(RectangleShape, RectangleShape, RectangleShape, RectangleShape, RectangleShape, RectangleShape)

// Menus and sheets

private val Square = RoundedCornerShape(0.dp)
private val SquareShapes = Shapes(Square, Square, Square, Square, Square, Square, Square, Square)

/** In the classic design a menu opened from the bar has the page's colors, not the bar's. */
@Composable
internal fun DropdownMenuPopup(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val classic = LocalClassic.current
  if (classic == null) {
    androidx.compose.material3.DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
  } else {
    MaterialTheme(colorScheme = classic.scheme, shapes = SquareShapes) {
      CompositionLocalProvider(LocalContentColor provides classic.scheme.onSurface) {
        androidx.compose.material3.DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
      }
    }
  }
}

/** Between two groups of a menu; the classic design's menus are one piece. */
@Composable
internal fun MenuGroupGap() {
  if (!isClassic) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
}

/** In the classic design square and without a handle, as Telegram X's own sheets. */
@Composable
internal fun ModalBottomSheet(onDismissRequest: () -> Unit, sheetState: SheetState, content: @Composable ColumnScope.() -> Unit) {
  if (isClassic) {
    androidx.compose.material3.ModalBottomSheet(
      onDismissRequest = onDismissRequest, sheetState = sheetState, shape = RectangleShape,
      containerColor = MaterialTheme.colorScheme.surface, dragHandle = null
    ) {
      Spacer(Modifier.height(16.dp))
      content()
    }
  } else {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState, content = content)
  }
}

// Buttons

@Composable
internal fun Button(
  onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shapes: ButtonShapes? = null,
  colors: ButtonColors = ButtonDefaults.buttonColors(), contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit
) {
  if (shapes == null || isClassic) {
    val shape = if (isClassic) MaterialTheme.shapes.small else ButtonDefaults.shape
    androidx.compose.material3.Button(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, contentPadding = contentPadding, content = content)
  } else {
    androidx.compose.material3.Button(onClick = onClick, shapes = shapes, modifier = modifier, enabled = enabled, colors = colors, contentPadding = contentPadding, content = content)
  }
}

@Composable
internal fun FilledTonalButton(
  onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shapes: ButtonShapes? = null,
  colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(), contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit
) {
  if (isClassic) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier, enabled = enabled, shape = MaterialTheme.shapes.small, contentPadding = contentPadding, content = content)
  } else if (shapes == null) {
    androidx.compose.material3.FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, contentPadding = contentPadding, content = content)
  } else {
    androidx.compose.material3.FilledTonalButton(onClick = onClick, shapes = shapes, modifier = modifier, enabled = enabled, colors = colors, contentPadding = contentPadding, content = content)
  }
}

/** One of a few in a row, connected; words with a line under the picked one in the classic design, as Telegram X's tabs. */
@Composable
internal fun ToggleButton(
  checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shapes: ToggleButtonShapes, content: @Composable RowScope.() -> Unit
) {
  if (!isClassic) {
    androidx.compose.material3.ToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, shapes = shapes, content = content)
    return
  }
  val cs = MaterialTheme.colorScheme
  val color = if (checked) cs.primary else cs.onSurfaceVariant
  Row(
    modifier.height(48.dp).toggleable(checked, enabled = enabled, onValueChange = onCheckedChange).drawWithContent {
      drawContent()
      val line = (if (checked) 2.dp else 1.dp).toPx()
      drawRect(if (checked) cs.primary else cs.outlineVariant, Offset(0f, size.height - line), Size(size.width, line))
    }.alpha(if (enabled) 1f else .4f),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
  ) {
    CompositionLocalProvider(LocalContentColor provides color) { ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() } }
  }
}

/** A chip that is on or off; a box to tick with its words in the classic design. */
@Composable
internal fun FilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, leadingIcon: (@Composable () -> Unit)? = null) {
  if (!isClassic) {
    androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = label, modifier = modifier, enabled = enabled, leadingIcon = leadingIcon)
    return
  }
  Row(
    modifier.height(48.dp).toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() }).alpha(if (enabled) 1f else .4f),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
  ) {
    Checkbox(checked = selected, onCheckedChange = null)
    ProvideTextStyle(MaterialTheme.typography.bodyLarge) { label() }
  }
}

/** A field with an outline; with a line under it in the classic design. */
@Composable
internal fun OutlinedTextField(
  value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, label: @Composable (() -> Unit)? = null, placeholder: @Composable (() -> Unit)? = null,
  visualTransformation: VisualTransformation = VisualTransformation.None, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, minLines: Int = 1
) {
  if (isClassic) {
    val none = Color.Transparent
    TextField(
      value = value, onValueChange = onValueChange, modifier = modifier, label = label, placeholder = placeholder, visualTransformation = visualTransformation,
      keyboardOptions = keyboardOptions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
      colors = TextFieldDefaults.colors(focusedContainerColor = none, unfocusedContainerColor = none, disabledContainerColor = none, errorContainerColor = none)
    )
  } else {
    androidx.compose.material3.OutlinedTextField(
      value = value, onValueChange = onValueChange, modifier = modifier, label = label, placeholder = placeholder, visualTransformation = visualTransformation,
      keyboardOptions = keyboardOptions, singleLine = singleLine, maxLines = maxLines, minLines = minLines
    )
  }
}

// Progress

@Composable
internal fun LinearWavyProgressIndicator(
  progress: () -> Float, modifier: Modifier = Modifier, color: Color = WavyProgressIndicatorDefaults.indicatorColor,
  amplitude: (Float) -> Float = WavyProgressIndicatorDefaults.indicatorAmplitude
) {
  if (isClassic) {
    LinearProgressIndicator(
      progress = progress, modifier = modifier, color = color, trackColor = color.copy(alpha = color.alpha * .2f),
      strokeCap = StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = { }
    )
  } else {
    androidx.compose.material3.LinearWavyProgressIndicator(progress = progress, modifier = modifier, color = color, amplitude = amplitude)
  }
}

@Composable
internal fun LinearWavyProgressIndicator(modifier: Modifier = Modifier) {
  if (isClassic) {
    val color = MaterialTheme.colorScheme.primary
    LinearProgressIndicator(modifier = modifier, color = color, trackColor = color.copy(alpha = color.alpha * .2f), strokeCap = StrokeCap.Butt, gapSize = 0.dp)
  } else {
    androidx.compose.material3.LinearWavyProgressIndicator(modifier = modifier)
  }
}

@Composable
internal fun CircularWavyProgressIndicator(progress: () -> Float, modifier: Modifier, color: Color, trackColor: Color, amplitude: (Float) -> Float) {
  if (isClassic) {
    CircularProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor, strokeWidth = 3.dp, gapSize = 0.dp)
  } else {
    androidx.compose.material3.CircularWavyProgressIndicator(progress = progress, modifier = modifier, color = color, trackColor = trackColor, amplitude = amplitude)
  }
}

// Slider

/** In the classic design a thin line and a round thumb. */
@Composable
internal fun Slider(
  value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
  onValueChangeFinished: () -> Unit = { }
) {
  if (!isClassic) {
    androidx.compose.material3.Slider(
      value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished
    )
    return
  }
  val primary = MaterialTheme.colorScheme.primary
  val color = if (enabled) primary else primary.copy(alpha = primary.alpha * .4f)
  val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
  if (state.value != value) {
    state.value = value
  }
  androidx.compose.material3.Slider(
    state = state, onValueChange = onValueChange, modifier = modifier, enabled = enabled, onValueChangeFinished = onValueChangeFinished,
    thumb = { Box(Modifier.size(16.dp).background(color, CircleShape)) },
    track = { s ->
      Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        val part = s.coercedValueAsFraction
        drawRect(color.copy(alpha = color.alpha * .25f))
        drawRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width * (1f - part) else 0f, 0f), Size(size.width * part, size.height))
      }
    }
  )
}

// Switch

/** Telegram X's switch: a round thumb on a thin track. Only the look: the row is what is tapped. */
@Composable
internal fun ClassicSwitch(checked: Boolean, enabled: Boolean) {
  val c = LocalClassic.current ?: return
  val on by animateFloatAsState(if (checked) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "classicSwitch")
  Canvas(Modifier.size(width = 38.dp, height = 24.dp)) {
    val dim = if (enabled) 1f else .5f
    val track = 14.dp.toPx()
    val thumb = 10.dp.toPx()
    val inset = 1.dp.toPx()
    drawRoundRect(
      lerp(c.switchOffTrack, c.switchOnTrack, on), Offset(inset, (size.height - track) / 2f), Size(size.width - inset * 2f, track),
      CornerRadius(track / 2f), alpha = dim
    )
    val at = if (layoutDirection == LayoutDirection.Rtl) 1f - on else on
    val center = Offset(thumb + inset + (size.width - (thumb + inset) * 2f) * at, size.height / 2f)
    drawCircle(Color.Black.copy(alpha = .18f), thumb + inset, center.copy(y = center.y + inset * .5f))
    drawCircle(lerp(c.switchOff, c.switchOn, on), thumb, center)
  }
}
