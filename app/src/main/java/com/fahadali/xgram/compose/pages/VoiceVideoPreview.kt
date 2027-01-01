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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.camera.XgramRoundWide
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.Lake
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

internal val VOICE_VIDEO_PREVIEW = 236.dp

/** A video message and how it is recorded, a voice message of yours, and a message that can be read aloud. */
@Composable
internal fun VoiceVideoPreview() {
  settingsVersion()
  val settings = XgramSettings.instance()
  val tgx = Settings.instance()
  Picture(VOICE_VIDEO_PREVIEW, s(R.string.XgramVoiceVideoPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
      Row(Modifier.fillMaxWidth().height(112.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // A phone whose cameras always show all they see has no wide angle button
        RoundVideo(XgramRoundWide.isSupported(LocalContext.current) && settings.roundWide())
        Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val isRear = tgx.startRoundWithRear()
          Fact(if (isRear) R.drawable.baseline_camera_rear_24 else R.drawable.baseline_camera_front_24, if (tgx.needHqRoundVideos()) "HQ" else null, R.id.btn_rearRounds)
          Fact(earpieceIcon(tgx.getEarpieceMode(true)), s(earpieceName(tgx.getEarpieceMode(true))), R.id.btn_earpieceModeVideo)
          Fact(R.drawable.baseline_mic_24, s(if (settings.voiceNoiseFilter()) R.string.XgramPreviewNoNoise else R.string.XgramPreviewNoise), R.id.btn_xgramVoiceNoiseFilter)
        }
      }
      Voice(tgx.getEarpieceMode(false), settings.skipSilence(), settings.voiceHq(), settings.voiceNoiseFilter())
      Appear(settings.readAloud()) { ReadAloud() }
    }
  }
}

/** One thing about the video message, next to it. */
@Composable
private fun Fact(@DrawableRes icon: Int, text: String?, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(id, CircleShape).background(scheme.surface).height(32.dp).padding(horizontal = 11.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Icon(tgxIcon(icon), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
    if (text != null) Text(text, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

private fun earpieceIcon(mode: Int): Int = if (mode == Settings.EARPIECE_MODE_NEVER) R.drawable.baseline_volume_up_24 else R.drawable.baseline_phone_in_talk_24

private fun earpieceName(mode: Int): Int = when (mode) {
  Settings.EARPIECE_MODE_NEVER -> R.string.XgramPreviewSpeaker
  Settings.EARPIECE_MODE_ALWAYS -> R.string.XgramPreviewEarpiece
  else -> R.string.XgramPreviewAtEar
}

/** A round video of somebody at the lake: close, or with more of the lake and the button that does it. */
@Composable
private fun RowScope.RoundVideo(hasWide: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val zoom by animateFloatAsState(if (hasWide) 1f else 1.9f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "xgramRoundWide")
  Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
    Box(Modifier.aspectRatio(1f)) {
      Box(Modifier.fillMaxSize().from(R.id.btn_xgramRoundWide, CircleShape)) {
        Box(Modifier.fillMaxSize().graphicsLayer {
          scaleX = zoom
          scaleY = zoom
          transformOrigin = TransformOrigin(.5f, .85f)
        }) {
          Lake(Modifier.fillMaxSize())
          Icon(tgxIcon(R.drawable.baseline_person_24), contentDescription = null, tint = scheme.inverseSurface, modifier = Modifier.align(Alignment.BottomCenter).fillMaxSize(.55f))
        }
      }
      Appear(hasWide, Modifier.align(Alignment.BottomEnd)) {
        Box(Modifier.size(24.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.baseline_zoom_out_map_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(15.dp))
        }
      }
    }
  }
}

/** A voice message you recorded, with or without the noise around you, and where it plays: always the earpiece, the earpiece at your ear, or the speaker. */
@Composable
private fun Voice(mode: Int, isTight: Boolean, isHq: Boolean, isClean: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val noise by animateFloatAsState(if (isClean) 0f else 1f, motion.defaultSpatialSpec(), label = "xgramNoise")
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    Row(
      Modifier.from(R.id.btn_earpieceMode, bubbleShape()).background(scheme.primary).height(38.dp).padding(start = 5.dp, end = 14.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
      Box(Modifier.size(28.dp).background(scheme.onPrimary, CircleShape), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(R.drawable.baseline_play_arrow_36_white), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(19.dp))
      }
      // Its pause in the middle, or without it; noise fills the pause and everything quiet
      Row(Modifier.from(R.id.btn_xgramSkipSilence, CircleShape), verticalAlignment = Alignment.CenterVertically) {
        Bars(noise, 3, 9, 13, 4, 15, 11)
        Appear(!isTight) { Bars(noise, 2, 2, 2, 2, 2, 2, 2) }
        Bars(noise, 3, 12, 16, 9, 2, 10, 3)
      }
      AnimatedVisibility(
        isHq, enter = expandHorizontally(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkHorizontally(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) {
        Text(
          "HQ", style = MaterialTheme.typography.labelSmall, color = scheme.onPrimary, maxLines = 1,
          modifier = Modifier.from(R.id.btn_xgramVoiceHq, CircleShape).background(scheme.onPrimary.copy(alpha = .2f)).padding(horizontal = 6.dp, vertical = 1.dp)
        )
      }
      Icon(tgxIcon(if (mode == Settings.EARPIECE_MODE_NEVER) R.drawable.baseline_volume_up_24 else R.drawable.baseline_phone_in_talk_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(17.dp))
      Text(
        s(when (mode) {
          Settings.EARPIECE_MODE_NEVER -> R.string.XgramPreviewSpeaker
          Settings.EARPIECE_MODE_ALWAYS -> R.string.XgramPreviewEarpiece
          else -> R.string.XgramPreviewAtEar
        }), style = MaterialTheme.typography.labelMedium, color = scheme.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false)
      )
    }
  }
}

/** How loud a voice message is, in dp. [noise]: 1 with the noise around you, which is never quite still; 0 without it. */
@Composable
private fun Bars(noise: Float, vararg heights: Int) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    heights.forEachIndexed { i, height ->
      val loud = height + (NOISE[i % NOISE.size] - height).coerceAtLeast(0) * noise.coerceAtLeast(0f)
      Box(Modifier.padding(end = 2.dp).size(2.dp, loud.dp).background(MaterialTheme.colorScheme.onPrimary, CircleShape))
    }
  }
}

private val NOISE = intArrayOf(6, 5, 7, 5, 6, 8, 5)

/** A message's Read aloud. */
@Composable
private fun ReadAloud() {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(R.id.btn_xgramReadAloudSetting, CircleShape).background(scheme.surface).padding(start = 10.dp, end = 14.dp).height(34.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Icon(tgxIcon(R.drawable.baseline_volume_up_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(17.dp))
    Text(s(R.string.XgramReadAloud), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
  }
}
