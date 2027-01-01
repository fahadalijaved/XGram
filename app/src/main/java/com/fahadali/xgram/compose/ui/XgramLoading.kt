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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.appearance.XgramLoadingIndicator
import com.fahadali.xgram.appearance.XgramLoadingShapes
import com.fahadali.xgram.appearance.XgramMotion

/** Material's loading indicator in the shapes picked in Appearance › Text and icons. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun XgramLoading(modifier: Modifier = Modifier) {
  if (isClassic) {
    ClassicLoading(modifier)
    return
  }
  val set = remember { XgramLoadingShapes.current() }
  if (XgramLoadingShapes.isDrawn(set)) {
    XgramLoadingSample(set, LoadingIndicatorDefaults.indicatorColor, modifier.progressSemantics().size(48.dp))
  } else {
    LoadingIndicator(modifier, polygons = remember { XgramLoadingShapes.polygons(set).toList() })
  }
}

/** Telegram X's: a thin ring that turns, never larger than 48dp in the room it gets. */
@Composable
private fun ClassicLoading(modifier: Modifier) {
  Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.sizeIn(maxWidth = 48.dp, maxHeight = 48.dp).fillMaxSize(.7f), strokeWidth = 3.dp) }
}

/** The loading animation of [set] at work, in the size [modifier] gives it. With Reduce motion it stands still. */
@Composable
fun XgramLoadingSample(set: Int, color: Color, modifier: Modifier) {
  val time = loadingClock()
  Canvas(modifier) {
    val now = time()
    drawIntoCanvas {
      XgramLoadingIndicator.draw(it.nativeCanvas, size.width / 2f, size.height / 2f, size.minDimension * XgramLoadingIndicator.ACTIVE_INDICATOR_SCALE, color.toArgb(), now, set)
    }
  }
}

/** [XgramLoading] in its round container. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun XgramContainedLoading(modifier: Modifier = Modifier) {
  if (isClassic) {
    ClassicLoading(modifier)
    return
  }
  val set = remember { XgramLoadingShapes.current() }
  if (XgramLoadingShapes.isDrawn(set)) {
    XgramLoadingSample(
      set, LoadingIndicatorDefaults.containedIndicatorColor,
      modifier.progressSemantics().size(48.dp).background(LoadingIndicatorDefaults.containedContainerColor, LoadingIndicatorDefaults.containerShape)
    )
  } else {
    ContainedLoadingIndicator(modifier, polygons = remember { XgramLoadingShapes.polygons(set).toList() })
  }
}

/** Time in ms for [LoadingSample]s that run together. With Reduce motion it stands still. */
@Composable
internal fun loadingClock(): () -> Long {
  var time by remember { mutableLongStateOf(0L) }
  if (!XgramMotion.reduce()) {
    LaunchedEffect(Unit) {
      val start = withFrameMillis { it }
      while (true) {
        withFrameMillis { time = it - start }
      }
    }
  }
  return { time }
}

/** The loading animation of [set] in a tile that picks it (Appearance › Text and icons). */
@Composable
internal fun LoadingSample(set: Int, color: Color, time: () -> Long) {
  Canvas(Modifier.size(40.dp)) {
    val now = time()
    drawIntoCanvas { XgramLoadingIndicator.draw(it.nativeCanvas, size.width / 2f, size.height / 2f, size.width, color.toArgb(), now, set) }
  }
}
