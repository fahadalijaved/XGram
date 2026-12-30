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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramDrawerItemsController
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.PictureText
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.ghost.XgramGhost
import org.thunderdog.challegram.R

internal val GHOST_PREVIEW = 244.dp

/** The same moment on two phones: you read a message and type an answer, and what the other person sees of it. */
@Composable
internal fun GhostPreview() {
  PictureText {
    Row(Modifier.fillMaxWidth().height(GHOST_PREVIEW).clearAndSetSemantics { contentDescription = s(R.string.XgramGhostPreview) }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      val inner = 10.dp
      You(Modifier.weight(1f), RoundedCornerShape(28.dp, inner, inner, 28.dp))
      They(Modifier.weight(1f), RoundedCornerShape(inner, 28.dp, 28.dp, inner))
    }
  }
}

@Composable
private fun Half(modifier: Modifier, shape: RoundedCornerShape, content: @Composable ColumnScope.() -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Column(
    modifier.fillMaxHeight().clip(shape).background(scheme.surface).border(1.dp, scheme.outlineVariant, shape).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content
  )
}

@Composable
private fun You(modifier: Modifier, shape: RoundedCornerShape) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val isOn = XgramGhost.isOnFor(LocalXgramHost.current.tdlib.id())
  val isHidden = isOn && settings.ghostDontRead()
  Half(modifier, shape) {
    Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(s(R.string.XgramPreviewYou), style = MaterialTheme.typography.titleSmall, color = scheme.primary, maxLines = 1, modifier = Modifier.weight(1f))
      GhostSign(isOn && (isHidden || settings.ghostDontType() || settings.ghostOffline()), XgramDrawerItemsController.ghostAtTop())
    }
    Appear(settings.ghostAskStories() && !(isOn && settings.ghostDontReadStories())) {
      Fact(R.drawable.baseline_visibility_16, s(R.string.XgramPreviewStoryAsk), R.id.btn_xgramGhostAskStories)
    }
    Spacer(Modifier.weight(1f))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        s(R.string.XgramPreviewAsk), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2,
        modifier = Modifier.weight(1f, fill = false).background(scheme.surfaceContainerHigh, bubbleShape()).padding(horizontal = 12.dp, vertical = 8.dp)
      )
      // Read for real, or cleared here only: the badge goes; otherwise it stays
      Appear(isHidden && !settings.ghostLocalRead()) {
        Box(Modifier.from(R.id.btn_xgramGhostLocalRead, CircleShape).size(20.dp).background(scheme.primary), contentAlignment = Alignment.Center) {
          Text("1", style = MaterialTheme.typography.labelSmall, color = scheme.onPrimary, maxLines = 1)
        }
      }
    }
    Fact(R.drawable.baseline_visibility_16, s(R.string.XgramPreviewYouRead), R.id.btn_xgramGhostDontRead)
    Row(Modifier.fillMaxWidth().height(40.dp).background(scheme.surfaceContainerHigh, CircleShape).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(s(R.string.XgramPreviewTyped) + "|", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
      Box(Modifier.from(R.id.btn_xgramGhostScheduleSend, CircleShape).size(30.dp).background(scheme.primary), contentAlignment = Alignment.Center) {
        val isScheduled = isOn && settings.ghostOffline() && settings.ghostScheduleSend()
        Icon(tgxIcon(if (isScheduled) R.drawable.baseline_schedule_24 else R.drawable.deproko_baseline_send_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(17.dp))
      }
    }
  }
}

@Composable
private fun They(modifier: Modifier, shape: RoundedCornerShape) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val isOn = XgramGhost.isOnFor(LocalXgramHost.current.tdlib.id())
  val isHidden = isOn && settings.ghostDontRead()
  Half(modifier, shape) {
    Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(s(R.string.XgramPreviewThey), style = MaterialTheme.typography.titleSmall, color = scheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      // The sound your message arrives with
      val isSilent = isOn && settings.ghostSilent() && (settings.ghostDontRead() || settings.ghostDontType() || settings.ghostOffline())
      Swap(if (isSilent) R.drawable.baseline_notifications_off_24 else R.drawable.baseline_notifications_24, R.id.btn_xgramGhostSilent)
    }
    val isOffline = isOn && settings.ghostOffline()
    Row(Modifier.from(R.id.btn_xgramGhostOffline, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Box(Modifier.size(9.dp).background(if (isOffline) scheme.outlineVariant else scheme.tertiary, CircleShape))
      Text(s(if (isOffline) R.string.status_LastSeenRecently else R.string.status_Online), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val isStoryHidden = isOn && settings.ghostDontReadStories()
    Fact(if (isStoryHidden) R.drawable.baseline_eye_off_24 else R.drawable.baseline_visibility_16, s(if (isStoryHidden) R.string.XgramPreviewStoryHidden else R.string.XgramPreviewStorySeen), R.id.btn_xgramGhostDontReadStories)
    Spacer(Modifier.weight(1f))
    Row(
      Modifier.align(Alignment.End).from(R.id.btn_xgramGhostDontRead, bubbleShape()).background(scheme.tertiary).padding(start = 11.dp, end = 7.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Text(s(R.string.XgramPreviewAsk), style = MaterialTheme.typography.bodyMedium, color = scheme.onTertiary, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
      Icon(tgxIcon(if (isHidden) R.drawable.deproko_baseline_check_single_24 else R.drawable.deproko_baseline_check_double_24), contentDescription = null, tint = scheme.onTertiary, modifier = Modifier.size(16.dp))
    }
    // Hidden until you answer
    Appear(isHidden && settings.ghostReadOnSend(), Modifier.align(Alignment.End)) {
      Fact(R.drawable.deproko_baseline_check_double_24, s(R.string.XgramPreviewReadOnSend), R.id.btn_xgramGhostReadOnSend)
    }
    Appear(!(isOn && settings.ghostDontType())) {
      Row(
        Modifier.from(R.id.btn_xgramGhostDontType, bubbleShape()).background(scheme.surfaceContainerHigh).padding(horizontal = 14.dp).height(36.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        for (alpha in floatArrayOf(.35f, .65f, 1f)) Box(Modifier.size(7.dp).background(scheme.onSurfaceVariant.copy(alpha = alpha), CircleShape))
      }
    }
  }
}

/** A line of what someone knows. */
@Composable
private fun Fact(@DrawableRes icon: Int, text: String, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(Modifier.from(id, CircleShape), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Icon(tgxIcon(icon), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
    Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** An icon that grows into another one, or into nothing (0). */
/** The ghost across from your name: the side menu's button when it is at the top, else only the sign that ghost mode is on. */
@Composable
private fun GhostSign(isOn: Boolean, isButton: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val container by animateColorAsState(if (!isButton) scheme.primary.copy(alpha = 0f) else if (isOn) scheme.primary else scheme.surfaceContainerHighest, motion.defaultEffectsSpec(), label = "xgramGhostContainer")
  val content by animateColorAsState(if (isButton && isOn) scheme.onPrimary else scheme.onSurfaceVariant, motion.defaultEffectsSpec(), label = "xgramGhostContent")
  val corner by animateDpAsState(if (isOn) 7.dp else 12.dp, motion.fastSpatialSpec(), label = "xgramGhostCorner")
  val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
  Box(Modifier.from(R.id.btn_xgramGhostTop, shape).from(R.id.btn_xgramGhostMode, shape).size(24.dp).background(container, shape), contentAlignment = Alignment.Center) {
    Appear(isOn || isButton) {
      Icon(tgxIcon(R.drawable.baseline_ghost_24), contentDescription = null, tint = content, modifier = Modifier.size(17.dp))
    }
  }
}

@Composable
private fun Swap(@DrawableRes icon: Int, id: Int) {
  val motion = MaterialTheme.motionScheme
  AnimatedContent(
    icon, contentAlignment = Alignment.Center, label = "xgramGhost",
    transitionSpec = { scaleIn(motion.defaultSpatialSpec(), initialScale = .5f) + fadeIn(motion.fastEffectsSpec()) togetherWith scaleOut(motion.fastSpatialSpec(), targetScale = .5f) + fadeOut(motion.fastEffectsSpec()) }
  ) { it ->
    Box(Modifier.size(24.dp).from(id, CircleShape), contentAlignment = Alignment.Center) {
      if (it != 0) Icon(tgxIcon(it), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
    }
  }
}
