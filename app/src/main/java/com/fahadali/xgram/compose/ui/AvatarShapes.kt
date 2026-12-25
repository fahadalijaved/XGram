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

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramAvatarShapes
import org.thunderdog.challegram.R

/** Appearance › Avatar shape: round corners and Material's shapes side by side, a tap picks one. */
@Composable
internal fun AvatarShapeRow(shapes: ListItemShapes, onPick: (Int) -> Unit) {
  val choices = remember { XgramAvatarShapes.withShapes(XgramSettings.AVATAR_CORNERS) }
  var picked by remember { mutableIntStateOf(XgramSettings.instance().avatarCorners()) }
  val state = rememberLazyListState(initialFirstVisibleItemIndex = (choices.indexOf(picked) - 1).coerceAtLeast(0))
  Column(Modifier.fillMaxWidth().clip(shapes.shape).background(MaterialTheme.colorScheme.surfaceBright).padding(vertical = 14.dp)) {
    Text(
      s(R.string.XgramAvatarCorners), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 16.dp)
    )
    LazyRow(
      Modifier.fillMaxWidth().padding(top = 12.dp).xgramNoSwipeBack().selectableGroup(), state,
      contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      items(choices.size, key = { choices[it] }) { i ->
        AvatarShapeTile(choices[i], picked == choices[i]) {
          picked = choices[i]
          onPick(choices[i])
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AvatarShapeTile(corners: Int, isPicked: Boolean, onPick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val source = remember { MutableInteractionSource() }
  val pressed by source.collectIsPressedAsState()
  val corner by animateDpAsState(if (pressed) 12.dp else if (isPicked) 28.dp else 18.dp, motion.fastSpatialSpec(), label = "xgramAvatarCorner")
  val container by animateColorAsState(if (isPicked) scheme.primaryContainer else scheme.surfaceContainerHigh, motion.fastEffectsSpec(), label = "xgramAvatarTile")
  val content by animateColorAsState(if (isPicked) scheme.onPrimaryContainer else scheme.primary, motion.fastEffectsSpec(), label = "xgramAvatarShape")
  val view = LocalView.current
  val path = remember { Path() }
  val rect = remember { RectF() }
  val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
  Column(
    Modifier
      .width(84.dp)
      .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
      .background(container)
      .selectable(isPicked, source, ripple(), role = Role.RadioButton) {
        XgramHaptics.segmentTick(view)
        onPick()
      }
      .padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Canvas(Modifier.size(44.dp)) {
      paint.color = content.toArgb()
      drawIntoCanvas { canvas ->
        val c = canvas.nativeCanvas
        fun shape(index: Int, l: Float, t: Float, size: Float) {
          rect.set(l, t, l + size, t + size)
          XgramAvatarShapes.build(index, rect, 1f, path)
          c.drawPath(path, paint)
        }
        when {
          corners == XgramAvatarShapes.EACH_ITS_OWN -> { // four of them
            val small = size.width * .47f
            val far = size.width - small
            shape(0, 0f, 0f, small)
            shape(1, far, 0f, small)
            shape(4, 0f, far, small)
            shape(7, far, far, small)
          }
          XgramAvatarShapes.isShape(corners) -> shape(XgramAvatarShapes.indexOf(corners, 0L), 0f, 0f, size.width)
          else -> {
            val radius = size.width / 2f * (if (corners < 0) 1f else corners / 100f)
            c.drawRoundRect(0f, 0f, size.width, size.height, radius, radius, paint)
          }
        }
      }
    }
    Text(
      when (corners) { // the ones that don't fit under a tile
        -1 -> s(R.string.XgramAvatarTileTheme)
        40 -> s(R.string.XgramAvatarTileSoft)
        XgramAvatarShapes.EACH_ITS_OWN -> s(R.string.XgramAvatarTileMixed)
        else -> XgramComposeBridge.avatarCornersName(corners)
      }, style = MaterialTheme.typography.labelMedium,
      color = if (isPicked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
      textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp)
    )
  }
}
