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

import android.icu.text.DateFormatSymbols
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import com.fahadali.xgram.appicons.XgramAppIcons
import androidx.core.graphics.drawable.toBitmap
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.alerts.XgramQuietHours
import com.fahadali.xgram.chats.XgramShareFavorites
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.PersonAvatar
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.push.XgramLiveUpdates
import org.thunderdog.challegram.R
import org.thunderdog.challegram.unsorted.Settings

internal val NOTIFICATIONS_PREVIEW = 226.dp
internal val NOTIF_EVENTS_PREVIEW = 256.dp
internal val NOTIF_BADGE_PREVIEW = 150.dp
internal val NOTIF_DELIVERY_PREVIEW = if (XgramLiveUpdates.isAvailable()) 204.dp else 168.dp
internal val CALLS_PREVIEW = 184.dp
internal val TOPIC_NOTIFICATIONS_PREVIEW = 142.dp
internal val QUIET_PREVIEW = 292.dp

/** A notification as Android shows it. */
@Composable
private fun Card(title: String, text: String, @DrawableRes icon: Int, id: Int, isOn: Boolean, @DrawableRes mark: Int = 0) {
  val scheme = MaterialTheme.colorScheme
  Card(title, text, id, isOn, mark) {
    Box(Modifier.size(34.dp).background(if (isOn) scheme.primary else scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, tint = if (isOn) scheme.onPrimary else scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
    }
  }
}

@Composable
private fun Card(title: String, text: String, id: Int, isOn: Boolean, @DrawableRes mark: Int, picture: @Composable () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val shown by animateFloatAsState(if (isOn) 1f else .45f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramNotice")
  Row(
    Modifier.fillMaxWidth().alpha(shown).from(id, RoundedCornerShape(20.dp)).background(scheme.surface).height(54.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    picture()
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val end = if (!isOn) R.drawable.baseline_notifications_off_24 else mark
    if (end != 0) Icon(tgxIcon(end), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
  }
}

/** A message from a person, a group and a channel: the ones that are off stay silent. */
@Composable
internal fun NotificationsPreview() {
  settingsVersion()
  val tdlib = LocalXgramHost.current.tdlib
  val notifications = tdlib.notifications()
  Picture(NOTIFICATIONS_PREVIEW, s(R.string.XgramNotificationsPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
      Card(s(R.string.XgramTextIconsName1), s(R.string.XgramPreviewAsk), R.drawable.baseline_person_24, R.id.btn_notifications_snooze, tdlib.scopeMuteFor(notifications.scopePrivate()) == 0)
      Card(s(R.string.XgramTextIconsName2), s(R.string.XgramTextIconsText2), R.drawable.baseline_group_24, R.id.btn_notifications_snooze, tdlib.scopeMuteFor(notifications.scopeGroup()) == 0)
      Card(s(R.string.XgramPreviewChannel), s(R.string.XgramPreviewPost), R.drawable.baseline_bullhorn_24, R.id.btn_notifications_snooze, tdlib.scopeMuteFor(notifications.scopeChannel()) == 0)
    }
  }
}

/** A message in a topic with a setting of its own and one in a topic that does the same as the group: the page's own topics. */
@Composable
internal fun TopicNotificationsPreview() {
  settingsVersion()
  val host = LocalXgramHost.current
  val page = host.controller as? com.fahadali.xgram.topics.XgramTopicNotificationsController
  val texts = listOf(R.string.XgramPreviewAsk, R.string.XgramTextIconsText2)
  Picture(TOPIC_NOTIFICATIONS_PREVIEW, s(R.string.XgramTopicNotifyPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
      page?.xgramExamples()?.forEachIndexed { index, topic ->
        // Named as the notification of a topic is (TdlibNotificationStyle)
        Card(page.xgramChatTitle() + " › " + com.fahadali.xgram.topics.XgramForums.topicTitle(topic.info), s(texts[index]), if (index == 0) R.id.btn_xgramTopicNotifyRow else 0, page.xgramIsOn(topic), 0) {
          com.fahadali.xgram.compose.tgx.TgxTopicIcon(host.tdlib, topic.info, 34.dp)
        }
      }
    }
  }
}

/** The quiet hours and their days, and what a message and a call do then: from anyone, and from someone on the list. */
@Composable
internal fun QuietHoursPreview(isLoaded: Boolean) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val tdlib = LocalXgramHost.current.tdlib
  val settings = XgramSettings.instance()
  val isOn = settings.quietHours()
  val from = settings.quietFrom()
  val to = settings.quietTo()
  val days = settings.quietDays()
  val someone = XgramQuietHours.PICKS.shown(tdlib).firstOrNull()
  Picture(QUIET_PREVIEW, s(R.string.XgramQuietPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
      QuietNight(isOn, from, to)
      Row(Modifier.fillMaxWidth().from(R.id.btn_xgramQuietDays).padding(bottom = 3.dp)) {
        XgramQuietHours.week().forEach { day ->
          val isDay = XgramQuietHours.hasDay(days, day)
          val shown by animateFloatAsState(if (isDay) 1f else .38f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramQuietDay")
          Text(
            XgramQuietHours.dayName(day, DateFormatSymbols.NARROW), Modifier.weight(1f).alpha(shown), textAlign = TextAlign.Center, maxLines = 1,
            style = MaterialTheme.typography.labelMedium, color = if (isOn && isDay) scheme.primary else scheme.onSurfaceVariant
          )
        }
      }
      Card(s(R.string.XgramTextIconsName2), s(R.string.XgramTextIconsText2), R.drawable.baseline_group_24, R.id.btn_xgramQuiet, !isOn)
      // Whoever is first on the list
      Appear(someone != null) {
        val shown = remember { mutableStateOf(someone) }
        if (someone != null) shown.value = someone
        val id = shown.value
        if (id != null) Card(XgramShareFavorites.title(tdlib, id, isLoaded), s(R.string.XgramPreviewAsk), XgramShareFavorites.icon(tdlib, id), R.id.btn_xgramQuietChat, true, R.drawable.baseline_volume_up_24)
      }
      Card(s(R.string.IncomingCall), s(R.string.XgramPreviewStranger), R.drawable.baseline_call_24, R.id.btn_xgramQuietCalls, !isOn || settings.quietCalls())
    }
  }
}

/** The quiet hours in one piece, also a night: in the middle of a bar of 24 hours, the times they start and end under their ends. */
@Composable
private fun QuietNight(isOn: Boolean, from: Int, to: Int) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val length by animateFloatAsState((if (to > from) to - from else to - from + 1440) / 1440f, motion.defaultSpatialSpec(), label = "xgramQuietLength")
  val color by animateColorAsState(if (isOn) scheme.primary else scheme.outlineVariant, motion.defaultEffectsSpec(), label = "xgramQuietColor")
  val moon by animateColorAsState(if (isOn) scheme.onPrimary else scheme.onSurfaceVariant, motion.defaultEffectsSpec(), label = "xgramQuietMoon")
  Column(Modifier.fillMaxWidth().from(R.id.btn_xgramQuietTime), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(Modifier.fillMaxWidth().height(30.dp).clip(CircleShape).background(scheme.surface), contentAlignment = Alignment.Center) {
      Box(Modifier.fillMaxWidth(length.coerceIn(0f, 1f)).height(30.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(R.drawable.baseline_brightness_2_24), contentDescription = null, tint = moon, modifier = Modifier.size(18.dp))
      }
    }
    Layout({
      Text(XgramQuietHours.time(from), style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1)
      Text(XgramQuietHours.time(to), style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1)
    }) { times, constraints ->
      val (start, end) = times.map { it.measure(Constraints()) }
      val width = constraints.maxWidth
      val side = (width * (1f - length.coerceIn(0f, 1f)) / 2f).roundToInt()
      val gap = 8.dp.roundToPx()
      // Under its end, but inside the bar and never on the other one
      val startX = minOf(maxOf(side - start.width / 2, 0), (width - gap) / 2 - start.width)
      val endX = maxOf(minOf(width - side - end.width / 2, width - end.width), (width + gap) / 2)
      layout(width, maxOf(start.height, end.height)) {
        start.placeRelative(startX, 0)
        end.placeRelative(endX, 0)
      }
    }
  }
}

/** The sound in an open chat, and what else tells you something. */
@Composable
internal fun NotificationEventsPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val controller = LocalXgramHost.current.controller as? org.thunderdog.challegram.ui.SettingsNotificationController
  Picture(NOTIF_EVENTS_PREVIEW, s(R.string.XgramNotifEventsPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
      val hasSound = controller?.xgramIsOn(R.id.btn_inApp_chatSounds) ?: true
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s(R.string.XgramPreviewAsk), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, modifier = Modifier.background(scheme.surface, bubbleShape()).padding(horizontal = 14.dp, vertical = 8.dp))
        Icon(tgxIcon(if (hasSound) R.drawable.baseline_volume_up_24 else R.drawable.baseline_notifications_off_24), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.from(R.id.btn_inApp_chatSounds, CircleShape).size(22.dp))
      }
      Card("Leo", s(R.string.XgramPreviewJoined), R.drawable.baseline_person_add_24, R.id.btn_events_contactJoined, controller?.xgramIsOn(R.id.btn_events_contactJoined) ?: true)
      Card(s(R.string.XgramTextIconsName1), s(R.string.XgramPreviewScheduled), R.drawable.baseline_schedule_24, R.id.btn_events_sentScheduled, controller?.xgramIsOn(R.id.btn_events_sentScheduled) ?: true)
      Card(s(R.string.XgramPreviewStranger), s(R.string.XgramPreviewBlocked), R.drawable.baseline_help_24, R.id.btn_silenceNonContacts, !(controller?.xgramIsOn(R.id.btn_silenceNonContacts) ?: false))
    }
  }
}

/** XGram's icon on the home screen with what its number counts: two chats, three muted ones, one in the archive; or their messages. */
@Composable
internal fun NotificationBadgePreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val flags = Settings.instance().badgeFlags
  val hasMuted = flags and Settings.BADGE_FLAG_MUTED != 0
  val hasArchived = flags and Settings.BADGE_FLAG_ARCHIVED != 0
  val isMessages = flags and Settings.BADGE_FLAG_MESSAGES != 0
  val count = (if (isMessages) 7 else 2) + (if (hasMuted) (if (isMessages) 24 else 3) else 0) + (if (hasArchived) (if (isMessages) 4 else 1) else 0)
  Picture(NOTIF_BADGE_PREVIEW, s(R.string.XgramNotifBadgePreview)) {
    Row(Modifier.fillMaxSize().background(chatBrush()).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
      Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        // The icon that is set (Appearance > App icon), in the launcher's shape
        val context = LocalContext.current
        val icon = remember { ContextCompat.getDrawable(context, XgramAppIcons.current(context).iconRes)?.toBitmap(216, 216)?.asImageBitmap() }
        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)))
        Box(Modifier.align(Alignment.TopEnd).height(28.dp).background(scheme.error, CircleShape).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
          Text("$count", style = MaterialTheme.typography.labelLarge, color = scheme.onError, maxLines = 1)
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Counted(true, s(R.string.Chats), if (isMessages) 7 else 2, R.id.btn_appBadgeCountMessages)
        Counted(hasMuted, s(R.string.XgramPreviewMuted), if (isMessages) 24 else 3, R.id.btn_appBadgeCountMuted)
        Counted(hasArchived, s(R.string.ArchiveTitle), if (isMessages) 4 else 1, R.id.btn_appBadgeCountArchive)
      }
    }
  }
}

@Composable
private fun Counted(isOn: Boolean, text: String, count: Int, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val shown by animateFloatAsState(if (isOn) 1f else .6f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramCounted")
  Row(Modifier.alpha(shown).from(id, CircleShape).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    Box(Modifier.width(34.dp).background(if (isOn) scheme.primary else scheme.outlineVariant, CircleShape).padding(vertical = 2.dp), contentAlignment = Alignment.Center) { Text("$count", style = MaterialTheme.typography.labelMedium, color = if (isOn) scheme.onPrimary else scheme.onSurface, maxLines = 1) }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** The way of a notification: Telegram, who brings it, your phone. Above it the top of the screen, during a call. */
@Composable
internal fun NotificationDeliveryPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val controller = LocalXgramHost.current.controller as? org.thunderdog.challegram.ui.SettingsNotificationController
  val isUnified = XgramSettings.instance().unifiedPush()
  val isFetched = controller?.xgramIsOn(R.id.btn_foregroundSync) ?: false
  Picture(NOTIF_DELIVERY_PREVIEW, s(R.string.XgramNotifDeliveryPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
      if (XgramLiveUpdates.isAvailable()) PhoneTop(XgramLiveUpdates.isOn())
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Stop(R.drawable.baseline_cloud_24, "Telegram", 0)
        Way()
        Stop(if (isUnified) R.drawable.baseline_sync_24 else R.drawable.baseline_notifications_active_24, if (isUnified) "UnifiedPush" else "Google", R.id.btn_xgramUnifiedPush)
        Way()
        Stop(R.drawable.xgram_m3e_r4pre_device_phone_24, s(R.string.XgramPreviewPhone), 0)
      }
      Appear(isFetched, Modifier.align(Alignment.CenterHorizontally)) {
        Row(Modifier.from(R.id.btn_foregroundSync, CircleShape).background(scheme.surface).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
          Icon(tgxIcon(R.drawable.baseline_sync_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
          Text(s(R.string.XgramPreviewFetched), style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

/** The phone's status bar while a call runs: with live updates its time stays in sight. */
@Composable
private fun PhoneTop(isOn: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth().from(R.id.btn_xgramLiveUpdates, CircleShape).height(28.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("12:30", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
      Appear(isOn) {
        Row(Modifier.background(scheme.primary, CircleShape).height(24.dp).padding(start = 7.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          Icon(tgxIcon(R.drawable.baseline_call_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
          Text("4:21", style = MaterialTheme.typography.labelMedium, color = scheme.onPrimary, maxLines = 1)
        }
      }
    }
    Icon(tgxIcon(R.drawable.baseline_wifi_24), contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
    Icon(tgxIcon(R.drawable.baseline_signal_cellular_alt_24), contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
  }
}

@Composable
private fun Stop(@DrawableRes icon: Int, name: String, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.from(id, RoundedCornerShape(18.dp)).width(78.dp).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(50.dp).background(if (id != 0) scheme.primary else scheme.surface, CircleShape), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, tint = if (id != 0) scheme.onPrimary else scheme.primary, modifier = Modifier.size(25.dp))
    }
    Text(name, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun RowScope.Way() {
  val scheme = MaterialTheme.colorScheme
  Row(Modifier.weight(1f).padding(bottom = 22.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
    repeat(4) { Box(Modifier.size(5.dp).background(scheme.primary.copy(alpha = .35f + it * .2f), CircleShape)) }
  }
}

/** A call that comes in, and the question before one goes out. */
@Composable
internal fun CallsPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  Picture(CALLS_PREVIEW, s(R.string.XgramCallsPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
      Row(Modifier.fillMaxWidth().background(scheme.surface, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonAvatar(44.dp)
        Column(Modifier.weight(1f)) {
          Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1)
          Text(s(R.string.XgramPreviewRinging), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Answer(R.drawable.baseline_call_end_24, scheme.error, scheme.onError)
        Answer(R.drawable.baseline_call_24, scheme.primary, scheme.onPrimary)
      }
      Appear(Settings.instance().needOutboundCallsPrompt(), Modifier.align(Alignment.End)) {
        Row(Modifier.from(R.id.btn_confirmCalls, RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHigh).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(s(R.string.XgramPreviewCallAsk, s(R.string.XgramTextIconsName1)), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
          Text(s(R.string.Call), style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary, maxLines = 1, modifier = Modifier.background(scheme.primary, CircleShape).padding(horizontal = 16.dp, vertical = 7.dp))
        }
      }
    }
  }
}

@Composable
private fun Answer(@DrawableRes icon: Int, color: Color, tint: Color) {
  Box(Modifier.size(42.dp).background(color, CircleShape), contentAlignment = Alignment.Center) { Icon(tgxIcon(icon), contentDescription = null, tint = tint, modifier = Modifier.size(21.dp)) }
}
