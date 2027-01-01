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
package com.fahadali.xgram.compose.ui

import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.LocalTextStyle
import org.thunderdog.challegram.core.Lang
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.TextStyle
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.compose.LocalXgramHost

/** A title with what is picked, and tiles to pick from under it. */
@Composable
internal fun TileRow(id: Int, shapes: ListItemShapes, title: String, value: String, key: String? = null, tiles: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().clip(shapes.shape).background(settingsRowColors(id, key).containerColor).padding(vertical = 14.dp)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
      Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
    tiles()
  }
}

/**
 * For a name in a narrow place: a word that may be too long for its line ("Benachrichtigungen") is divided as its language
 * does it, with a hyphen, not at any letter. Only for long words, or shorter ones would be divided to fill the line.
 */
private fun TextStyle.forLongWords(text: String): TextStyle =
  if (text.split(' ', '\u00a0').any { it.length >= 14 }) copy(hyphens = Hyphens.Auto, localeList = LocaleList(Lang.locale().toLanguageTag())) else this

/**
 * A name on a card, wrapped at its spaces: when its longest word is wider than the card the letters get smaller, down to
 * three quarters, and only then the word is divided. (A layout of its own: the cards of a row ask each other for their
 * height, and nothing that composes while it is measured can answer that.)
 */
@Composable
internal fun FittedText(text: String, style: TextStyle, color: Color, maxLines: Int, modifier: Modifier = Modifier) {
  val measurer = rememberTextMeasurer(cacheSize = 4)
  val base = LocalTextStyle.current.merge(style).copy(color = color)
  val drawn = remember { mutableStateOf<TextLayoutResult?>(null) }
  fun fit(width: Int): TextLayoutResult {
    val limits = Constraints(maxWidth = width)
    var fitted = base
    if (width != Constraints.Infinity) {
      // (a hyphen is no place for a new line: "Milchglas-Leis|ten"; and measured again, as the gaps between the letters
      // don't shrink with them: "Datensparmodu|s")
      val words = text.split(' ', '\u00a0')
      fun longest(style: TextStyle) = words.maxOfOrNull { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0
      var scale = 1f
      var widest = longest(base)
      while (widest > width && scale > .75f) {
        scale = (scale * minOf(width.toFloat() / (widest + 1), .98f)).coerceAtLeast(.75f)
        fitted = base.copy(fontSize = base.fontSize * scale, lineHeight = base.lineHeight * scale)
        widest = longest(fitted)
      }
      if (widest > width) fitted = fitted.forLongWords(text)
    }
    return measurer.measure(text, fitted, TextOverflow.Ellipsis, maxLines = maxLines, constraints = limits)
  }
  Layout(
    {}, modifier.semantics { this.text = AnnotatedString(text) }.drawBehind { drawn.value?.let { drawText(it) } },
    object : MeasurePolicy {
      override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = fit(constraints.maxWidth)
        drawn.value = result
        return layout(constraints.constrainWidth(result.size.width), constraints.constrainHeight(result.size.height)) {}
      }

      override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = fit(width).size.height
      override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = fit(width).size.height
      override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0
      override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = fit(Constraints.Infinity).size.width
    }
  )
}

/** A tile on a card: a step above it, also in pure black, where the card has the usual color itself. */
@Composable
internal fun tileColor(): Color {
  LocalXgramHost.current.themeVersion
  return if (isClassic || XgramAmoled.isActive()) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Tile(isPicked: Boolean, name: String, role: Role = Role.RadioButton, onPick: () -> Unit, content: @Composable ColumnScope.(Color) -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val source = remember { MutableInteractionSource() }
  val pressed by source.collectIsPressedAsState()
  val corner by animateDpAsState(if (pressed) 12.dp else if (isPicked) 28.dp else 18.dp, motion.fastSpatialSpec(), label = "xgramTileCorner")
  val container by animateColorAsState(if (isPicked) scheme.primaryContainer else tileColor(), motion.fastEffectsSpec(), label = "xgramTile")
  val color by animateColorAsState(if (isPicked) scheme.onPrimaryContainer else scheme.onSurfaceVariant, motion.fastEffectsSpec(), label = "xgramTileContent")
  val view = LocalView.current
  Column(
    Modifier
      .width(92.dp)
      .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
      .background(container)
      .selectable(isPicked, source, ripple(), role = role) {
        XgramHaptics.segmentTick(view)
        onPick()
      }
      .padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) { content(color) }
    }
    Text(name, style = MaterialTheme.typography.labelMedium, color = color, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp))
  }
}

@Composable
internal fun Tiles(first: Int, state: LazyListState = rememberLazyListState((first - 1).coerceAtLeast(0)), content: LazyListScope.() -> Unit) {
  LazyRow(
    Modifier.fillMaxWidth().padding(top = 12.dp).xgramNoSwipeBack().selectableGroup(), state,
    contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content
  )
}
