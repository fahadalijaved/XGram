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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.PersonAvatar
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

internal val MOTION_PREVIEW = 188.dp

/**
 * A chat in which a message comes in each time a switch changes: it slides, or is simply there with Reduce motion. The phone
 * shakes with haptic feedback, and in the holidays there is their snow and hat.
 */
@Composable
internal fun MotionPreview() {
  val version = settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val isReduced = Settings.instance().xgramReduceMotion()
  val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
  val arrival = remember { Animatable(1f) }
  LaunchedEffect(version, isReduced) {
    if (isReduced) {
      arrival.snapTo(1f)
    } else {
      arrival.snapTo(0f)
      arrival.animateTo(1f, spec)
    }
  }
  val isSeason = XgramFestive.isSeason()
  val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
  Picture(MOTION_PREVIEW, s(R.string.XgramMotionPreview)) {
    Box(Modifier.fillMaxSize().background(chatBrush())) {
      if (isSeason && settings.snow() && !isReduced) Shower()
      Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box {
            PersonAvatar(40.dp)
            if (isSeason && settings.santaHat()) Hat(Modifier.offset((-3).dp, (-12).dp).size(26.dp, 20.dp).from(R.id.btn_xgramSantaHat))
          }
          // It leaves a fading trace on its way, so that the picture shows the motion when it stands still too
          Box(Modifier.weight(1f).from(R.id.btn_reduceMotion)) { // as wide as there is, so that the bubble isn't cut on its way
            if (!isReduced) {
              for (step in 2 downTo 1) {
                Text(
                  s(R.string.XgramMenusBarsText1), style = MaterialTheme.typography.bodyMedium, color = Color.Transparent, maxLines = 1,
                  modifier = Modifier.padding(start = (step * 12).dp).alpha(.3f / step).background(scheme.surface, bubbleShape()).padding(horizontal = 14.dp, vertical = 9.dp)
                )
              }
            }
            Text(
              s(R.string.XgramMenusBarsText1), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1,
              modifier = Modifier.graphicsLayer { translationX = side * (1f - arrival.value) * 72.dp.toPx() }.background(scheme.surface, bubbleShape()).padding(horizontal = 14.dp, vertical = 9.dp)
            )
          }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          val feels = settings.hapticFeedback()
          Row(
            Modifier.from(R.id.btn_xgramHaptics, CircleShape).background(if (feels) scheme.primaryContainer else scheme.surfaceContainerHighest).height(48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Appear(feels) { Shake(8, 16) }
            Icon(tgxIcon(R.drawable.xgram_m3e_r4pre_device_phone_24), contentDescription = null, tint = if (feels) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            Appear(feels) { Shake(16, 8) }
          }
          Appear(settings.calmOnSaver(), Modifier.weight(1f, fill = false)) {
            Text(
              s(R.string.XgramCalmOnSaver), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
              modifier = Modifier.from(R.id.btn_xgramCalmOnSaver, RoundedCornerShape(18.dp)).background(scheme.surface).padding(horizontal = 14.dp, vertical = 7.dp)
            )
          }
        }
      }
    }
  }
}

/** The lines beside a phone that vibrates. */
@Composable
private fun Shake(vararg heights: Int) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    for (height in heights) {
      Box(Modifier.size(2.5.dp, height.dp).background(MaterialTheme.colorScheme.onPrimaryContainer, CircleShape))
    }
  }
}

/** Snow, or the new year's confetti. */
@Composable
private fun Shower() {
  val scheme = MaterialTheme.colorScheme
  val colors = if (XgramFestive.isNewYear()) listOf(scheme.primary, scheme.tertiary, scheme.secondary) else listOf(scheme.surface)
  Canvas(Modifier.fillMaxSize()) {
    for (i in 0 until 34) {
      val x = (i * 61 % 100) / 100f * size.width
      val y = (i * 37 % 100) / 100f * size.height
      drawCircle(colors[i % colors.size], (1.6f + i % 3 * .7f).dp.toPx(), Offset(x, y), alpha = .8f)
    }
  }
}

/** Santa's hat, or the new year's party hat. */
@Composable
private fun Hat(modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  val isParty = XgramFestive.isNewYear()
  val cloth = if (isParty) scheme.tertiary else Color(0xFFD32F2F)
  val trim = if (isParty) scheme.tertiaryContainer else Color.White
  Canvas(modifier) {
    val path = Path().apply {
      moveTo(size.width * .1f, size.height * .85f)
      lineTo(size.width * if (isParty) .5f else .3f, size.height * .12f)
      lineTo(size.width * .9f, size.height * .85f)
      close()
    }
    drawPath(path, cloth)
    drawLine(trim, Offset(size.width * .1f, size.height * .86f), Offset(size.width * .9f, size.height * .86f), size.height * .2f, androidx.compose.ui.graphics.StrokeCap.Round)
    drawCircle(trim, size.height * .13f, Offset(size.width * if (isParty) .5f else .3f, size.height * .14f))
  }
}
