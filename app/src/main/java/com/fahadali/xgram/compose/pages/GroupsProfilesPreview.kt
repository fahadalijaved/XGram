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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.PersonAvatar
import com.fahadali.xgram.compose.ui.PictureText
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

internal val GROUPS_PROFILES_PREVIEW = 264.dp

/** Two pieces of the app as Groups, channels and profiles makes them: a channel's post and a profile. */
@Composable
internal fun GroupsProfilesPreview() {
  PictureText {
    val inner = 10.dp
    Row(Modifier.fillMaxWidth().height(GROUPS_PROFILES_PREVIEW).clearAndSetSemantics { contentDescription = s(R.string.XgramGroupsProfilesPreview) }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      Post(RoundedCornerShape(28.dp, inner, inner, 28.dp), Modifier.weight(1.25f))
      Profile(RoundedCornerShape(inner, 28.dp, 28.dp, inner), Modifier.weight(1f))
    }
  }
}

/** Your own message in a group with how many have read it, and a channel's post: its reactions and the round button that forwards it. */
@Composable
private fun Post(shape: RoundedCornerShape, modifier: Modifier) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val settings = XgramSettings.instance()
  Column(modifier.fillMaxHeight().clip(shape).background(chatBrush()).border(1.dp, scheme.outlineVariant, shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)) {
    Own(settings.messageReaders())
    Row(verticalAlignment = Alignment.Bottom) {
      Column(Modifier.weight(1f).from(R.id.btn_xgramR7ChannelReactions, bubbleShape()).background(scheme.surface).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(s(R.string.XgramPreviewChannel), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s(R.string.XgramPreviewPost), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        AnimatedVisibility(
          settings.channelReactions(), enter = expandVertically(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
          exit = shrinkVertically(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
        ) {
          Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Reaction("\u2764\uFE0F 12")
            Reaction("\uD83D\uDC4D 8")
          }
        }
      }
      AnimatedVisibility(
        settings.channelForwardButton(), enter = expandHorizontally(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkHorizontally(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) {
        Box(Modifier.padding(start = 6.dp).from(R.id.btn_xgramChannelForwardButton, CircleShape).size(32.dp).background(scheme.surface), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.baseline_forward_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        }
      }
    }
    // Pulled up at the end of a channel, with the round Mute button beside it when the bar is not there
    val isRound = settings.smallMute()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Appear(settings.pullToNext()) {
          Row(Modifier.from(R.id.btn_xgramPullToNext, CircleShape).background(scheme.surface).padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(tgxIcon(R.drawable.baseline_arrow_upward_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
            Text(s(R.string.XgramPreviewNextChannel), style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      Appear(isRound) {
        Box(Modifier.padding(start = 6.dp).from(R.id.btn_xgramSmallMute, RoundedCornerShape(10.dp)).size(32.dp).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.baseline_notifications_off_24), contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
        }
      }
    }
    Appear(!isRound) {
      Box(Modifier.fillMaxWidth().from(R.id.btn_xgramSmallMute, CircleShape).height(28.dp).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Text(s(R.string.Mute), style = MaterialTheme.typography.labelMedium, color = scheme.onSecondaryContainer, maxLines = 1)
      }
    }
  }
}

/** The eye and the number are beside the checks, as in a chat. */
@Composable
private fun ColumnScope.Own(isCounted: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val decent = scheme.onPrimaryContainer.copy(alpha = .7f)
  Row(
    Modifier.align(Alignment.End).from(R.id.btn_xgramReaders, bubbleShape()).background(scheme.primaryContainer).padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(s(R.string.XgramPreviewTyped), style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    AnimatedVisibility(
      isCounted, enter = expandHorizontally(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
      exit = shrinkHorizontally(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
    ) {
      Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(tgxIcon(R.drawable.baseline_visibility_14), contentDescription = null, tint = decent, modifier = Modifier.size(14.dp))
        Text("7", style = MaterialTheme.typography.labelSmall, color = decent, maxLines = 1)
      }
    }
    Icon(tgxIcon(R.drawable.baseline_done_all_24), contentDescription = null, tint = decent, modifier = Modifier.padding(start = 6.dp).size(16.dp))
  }
}

@Composable
private fun Reaction(text: String) {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.from(R.id.btn_xgramR7ChannelReactions, CircleShape).background(scheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 3.dp)) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = scheme.onSecondaryContainer, maxLines = 1)
  }
}

/** A profile: the time where someone is, their ID, and the tab it opens on. */
@Composable
private fun Profile(shape: RoundedCornerShape, modifier: Modifier) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  Column(
    modifier.fillMaxHeight().clip(shape).background(scheme.surface).border(1.dp, scheme.outlineVariant, shape).padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    PersonAvatar(46.dp)
    Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    Line(settings.profileLocalTime(), R.drawable.baseline_access_time_24, "21:40", R.id.btn_xgramProfileLocalTime)
    Line(settings.showPeerIds(), 0, "ID 1234567", R.id.btn_xgramShowPeerIds)
    Spacer(Modifier.weight(1f))
    Tabs(settings.profileTab(), Settings.instance().needSeparateMediaTab())
  }
}

@Composable
private fun Line(isShown: Boolean, @DrawableRes icon: Int, text: String, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  AnimatedVisibility(
    isShown, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
  ) {
    Row(Modifier.from(id, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      if (icon != 0) Icon(tgxIcon(icon), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
      Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
    }
  }
}

/** The shared media tabs, the one a profile opens on in view. */
@Composable
private fun Tabs(tab: Int, isSeparate: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val media = if (isSeparate) listOf(s(R.string.Photos), s(R.string.Videos)) else listOf(s(R.string.XgramProfileTabMedia))
  val others = XgramSettingDeps.PROFILE_TAB_CHOICES.filter { it != XgramSettings.PROFILE_TAB_FIRST && it != XgramSettings.PROFILE_TAB_MEDIA }
  val names = media + others.map { s(XgramSettingDeps.profileTabName(it)) }
  val selected = others.indexOf(tab).let { if (it < 0) 0 else media.size + it }
  val list = rememberLazyListState()
  LaunchedEffect(selected, names.size) { list.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
  LazyRow(
    Modifier.fillMaxWidth().from(R.id.btn_xgramProfileTab, RoundedCornerShape(0.dp)), state = list, userScrollEnabled = false,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    items(names.size, key = { names[it] }) { i ->
      val container by animateColorAsState(if (i == selected) scheme.secondaryContainer else Color.Transparent, motion.defaultEffectsSpec(), label = "xgramTab")
      Box(Modifier.background(container, CircleShape).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Text(names[i], style = MaterialTheme.typography.labelMedium, color = if (i == selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, maxLines = 1)
      }
    }
  }
}
