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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramLoadingIndicator
import com.fahadali.xgram.appearance.XgramLoadingShapes
import com.fahadali.xgram.appearance.XgramMotion
import org.thunderdog.challegram.R

/** Material's loading indicator in the shapes picked in Appearance › Loading shapes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun XgramLoading(modifier: Modifier = Modifier) {
  LoadingIndicator(modifier, polygons = remember { XgramLoadingShapes.polygons(XgramLoadingShapes.current()).toList() })
}

/** [XgramLoading] in its round container. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun XgramContainedLoading(modifier: Modifier = Modifier) {
  ContainedLoadingIndicator(modifier, polygons = remember { XgramLoadingShapes.polygons(XgramLoadingShapes.current()).toList() })
}

/** Appearance › Loading shapes: every set at work, a tap picks one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LoadingShapesRow(shapes: ListItemShapes) {
  var picked by remember { mutableIntStateOf(XgramLoadingShapes.current()) }
  // One clock for all of them; with Reduce motion each stands still in its first shape
  var time by remember { mutableLongStateOf(0L) }
  if (!XgramMotion.reduce()) {
    LaunchedEffect(Unit) {
      val start = withFrameMillis { it }
      while (true) {
        withFrameMillis { time = it - start }
      }
    }
  }
  Column(Modifier.fillMaxWidth().clip(shapes.shape).background(MaterialTheme.colorScheme.surfaceBright).padding(horizontal = 16.dp, vertical = 14.dp)) {
    Text(s(R.string.XgramLoadingShapes), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
      // Eight sets: two full rows, or one where there is room
      FlowRow(
        Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (maxWidth >= 640.dp) 8 else 4
      ) {
        for (set in 0 until XgramLoadingShapes.count()) {
          LoadingTile(set, picked == set, Modifier.weight(1f), { time }) {
            picked = set
            XgramSettings.instance().setLoadingShapes(set)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoadingTile(set: Int, isPicked: Boolean, modifier: Modifier, time: () -> Long, onPick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val source = remember { MutableInteractionSource() }
  val pressed by source.collectIsPressedAsState()
  val corner by animateDpAsState(if (pressed) 12.dp else if (isPicked) 28.dp else 18.dp, motion.fastSpatialSpec(), label = "xgramLoadingCorner")
  val container by animateColorAsState(if (isPicked) scheme.primaryContainer else scheme.surfaceContainerHigh, motion.fastEffectsSpec(), label = "xgramLoadingTile")
  val content by animateColorAsState(if (isPicked) scheme.onPrimaryContainer else scheme.primary, motion.fastEffectsSpec(), label = "xgramLoadingShape")
  val view = LocalView.current
  Column(
    modifier
      .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
      .background(container)
      .selectable(isPicked, source, ripple(), role = Role.RadioButton) {
        XgramHaptics.segmentTick(view)
        onPick()
      }
      .padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(Modifier.size(40.dp)) {
      Canvas(Modifier.size(40.dp)) {
        val now = time()
        drawIntoCanvas { XgramLoadingIndicator.draw(it.nativeCanvas, size.width / 2f, size.height / 2f, size.width, content.toArgb(), now, set) }
      }
    }
    Text(
      s(XgramLoadingShapes.name(set)), style = MaterialTheme.typography.labelMedium, color = if (isPicked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
      textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp)
    )
  }
}
