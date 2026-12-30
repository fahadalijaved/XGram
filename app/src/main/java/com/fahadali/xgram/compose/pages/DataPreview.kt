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

import androidx.compose.ui.unit.Dp
import org.thunderdog.challegram.ui.SettingsArchiveChatListController
import com.fahadali.xgram.compose.ui.AvatarShape
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramDownloadBoost
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.files.XgramAutoSave
import com.fahadali.xgram.files.XgramSaveFolder
import org.thunderdog.challegram.R
import org.thunderdog.challegram.telegram.PrivacySettings
import org.thunderdog.challegram.telegram.TdlibFilesManager
import org.thunderdog.challegram.unsorted.Settings

internal val DATA_PREVIEW = 332.dp
internal val LANGUAGE_PREVIEW = 198.dp

private val KINDS = listOf(
  TdlibFilesManager.DOWNLOAD_FLAG_PHOTO to R.drawable.baseline_image_24, TdlibFilesManager.DOWNLOAD_FLAG_VIDEO to R.drawable.baseline_videocam_24,
  TdlibFilesManager.DOWNLOAD_FLAG_FILE to R.drawable.baseline_insert_drive_file_24, TdlibFilesManager.DOWNLOAD_FLAG_MUSIC to R.drawable.baseline_music_note_24
)

/** What loads by itself on each kind of connection, where saved files go, and how strongly Download boost pulls. */
@Composable
internal fun DataPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val files = LocalXgramHost.current.tdlib.files()
  val wanted = files.downloadInPrivateChats or files.downloadInGroupChats or files.downloadInChannelChats
  Picture(DATA_PREVIEW, s(R.string.XgramDataPreview)) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Network(R.drawable.baseline_wifi_24, s(R.string.XgramPreviewWifi), wanted and files.excludeOverWiFi.inv(), false)
        Network(R.drawable.baseline_signal_cellular_alt_24, s(R.string.XgramPreviewMobile), wanted and files.excludeOverMobile.inv(), files.isDataSaverEnabledOverMobile)
        Network(R.drawable.baseline_public_24, s(R.string.XgramPreviewRoaming), wanted and files.excludeOverRoaming.inv(), files.isDataSaverEnabledOverRoaming)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SavedTo(R.drawable.baseline_insert_drive_file_24, XgramSaveFolder.text(XgramSaveFolder.FILES), XgramSaveFolder.isSet(XgramSaveFolder.FILES), R.id.btn_xgramSaveFolderFiles)
        SavedTo(R.drawable.baseline_image_24, XgramSaveFolder.text(XgramSaveFolder.MEDIA), XgramSaveFolder.isSet(XgramSaveFolder.MEDIA), R.id.btn_xgramSaveFolderMedia)
      }
      // What goes to the gallery by itself: from people, groups and channels
      Row(Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh, CircleShape).height(38.dp).padding(start = 14.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s(R.string.XgramAutoSave), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        SavesItself(settings.autoSave(XgramAutoSave.PRIVATE), R.drawable.baseline_person_24, R.id.btn_xgramAutoSavePrivate)
        SavesItself(settings.autoSave(XgramAutoSave.GROUPS), R.drawable.baseline_group_24, R.id.btn_xgramAutoSaveGroups)
        SavesItself(settings.autoSave(XgramAutoSave.CHANNELS), R.drawable.baseline_bullhorn_24, R.id.btn_xgramAutoSaveChannels)
      }
      val level = if (settings.downloadBoost()) XgramDownloadBoost.level() else 0
      Row(Modifier.fillMaxWidth().from(R.id.btn_xgramDownloadBoost, CircleShape).background(scheme.surfaceContainerHigh).height(38.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(tgxIcon(R.drawable.baseline_flash_on_24), contentDescription = null, tint = if (level > 0) scheme.primary else scheme.outline, modifier = Modifier.size(19.dp))
        Text(s(R.string.XgramDownloadBoost), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        for (i in 1..XgramDownloadBoost.LEVEL_MAX) {
          val color by animateColorAsState(if (i <= level) scheme.primary else scheme.outlineVariant, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramBoost")
          Box(Modifier.size(7.dp, (7 + i * 4).dp).background(color, CircleShape))
        }
      }
    }
  }
}

@Composable
private fun RowScope.Network(@DrawableRes icon: Int, name: String, flags: Int, isSaving: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Column(
    Modifier.weight(1f).fillMaxHeight().from(if (isSaving) R.id.btn_dataSaver else R.id.btn_inPrivateChats, RoundedCornerShape(20.dp)).background(scheme.secondaryContainer.copy(alpha = if (isSaving) .45f else 1f)).padding(vertical = 12.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(tgxIcon(icon), contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(24.dp))
    Text(name, style = MaterialTheme.typography.labelMedium, color = scheme.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.weight(1f))
    for (pair in KINDS.chunked(2)) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((flag, kind) in pair) {
          // With Data saver on nothing loads by itself there
          val isOn = !isSaving && flags and flag != 0
          Box(Modifier.size(32.dp).background(if (isOn) scheme.primary else scheme.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(kind), contentDescription = null, tint = if (isOn) scheme.onPrimary else scheme.outline, modifier = Modifier.size(17.dp))
          }
        }
      }
    }
  }
}

/** One kind of chats: filled in when its photos save themselves, wider with a second picture when its videos do too. */
@Composable
private fun SavesItself(what: Int, @DrawableRes icon: Int, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val back by animateColorAsState(if (what != XgramAutoSave.OFF) scheme.primary else scheme.surface, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramSaves")
  val color = if (what != XgramAutoSave.OFF) scheme.onPrimary else scheme.outline
  Row(Modifier.from(id, CircleShape).background(back, CircleShape).height(28.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    Icon(tgxIcon(icon), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    if (what == XgramAutoSave.ALL) Icon(tgxIcon(R.drawable.baseline_videocam_24), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
  }
}

/** Where one kind of thing is saved: a folder of one's own is filled in. */
@Composable
private fun RowScope.SavedTo(@DrawableRes icon: Int, place: String, isOwn: Boolean, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val color = if (isOwn) scheme.onPrimaryContainer else scheme.onSurfaceVariant
  Row(
    Modifier.weight(1f).from(id, CircleShape).background(if (isOwn) scheme.primaryContainer else scheme.surfaceContainerHigh).height(38.dp).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(tgxIcon(icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
    // The end of a path says more than its start
    Text(place, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, overflow = if (isOwn) TextOverflow.StartEllipsis else TextOverflow.Ellipsis)
  }
}

/** A few of the app's own words, in the language that is picked. */
@Composable
internal fun LanguagePreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  Picture(LANGUAGE_PREVIEW, s(R.string.XgramLanguagePreview)) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
      Text(s(R.string.Settings), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1)
      for ((icon, name) in listOf(R.drawable.baseline_notifications_24 to R.string.Notifications, R.drawable.baseline_lock_24 to R.string.PrivacySettings)) {
        Row(Modifier.fillMaxWidth().background(scheme.surfaceContainerHigh, CircleShape).height(38.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Icon(tgxIcon(icon), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
          Text(s(name), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (name in intArrayOf(R.string.Chats, R.string.Contacts, R.string.Calls)) {
          Text(s(name), style = MaterialTheme.typography.labelMedium, color = scheme.onSecondaryContainer, maxLines = 1, modifier = Modifier.background(scheme.secondaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp))
        }
      }
    }
  }
}

/** With the third chat only when the page has its row. */
internal fun archivePreviewHeight(hasUnknown: Boolean): Dp = if (hasUnknown) 190.dp else 134.dp

/** Three chats a message comes to: which stay in the archive and which come back to the chat list. */
@Composable
internal fun ArchivePreview() {
  settingsVersion()
  val controller = LocalXgramHost.current.controller as? SettingsArchiveChatListController
  val settings = controller?.xgramArchiveSettings()
  Picture(archivePreviewHeight(controller?.xgramHasUnknown() == true), s(R.string.XgramArchivePreview)) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
      Stays(1, s(R.string.XgramTextIconsName2), s(R.string.XgramPreviewUnmuted), settings?.keepUnmutedChatsArchived ?: false, R.id.btn_keepUnmutedChatsArchived)
      Stays(2, s(R.string.XgramPreviewCommunity), s(R.string.XgramPreviewInFolder), settings?.keepChatsFromFoldersArchived ?: false, R.id.btn_keepFolderChatsArchived)
      if (controller?.xgramHasUnknown() == true) Stays(3, s(R.string.XgramPreviewStranger), s(R.string.XgramPreviewBlocked), settings?.archiveAndMuteNewChatsFromUnknownUsers ?: false, R.id.btn_archiveMuteNonContacts)
    }
  }
}

@Composable
private fun Stays(number: Int, name: String, text: String, isArchived: Boolean, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val container by animateColorAsState(if (isArchived) scheme.surfaceContainerHighest else scheme.primaryContainer, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "xgramStays")
  Row(Modifier.fillMaxWidth().from(id).height(50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
      AvatarShape(number, XgramSettings.instance().avatarCorners(), if (number % 2 == 1) scheme.primaryContainer else scheme.tertiaryContainer)
      Text(name.take(1), style = MaterialTheme.typography.titleSmall, color = if (number % 2 == 1) scheme.onPrimaryContainer else scheme.onTertiaryContainer, maxLines = 1)
    }
    Column(Modifier.weight(1f)) {
      Text(name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.background(container, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      val color = if (isArchived) scheme.onSurfaceVariant else scheme.onPrimaryContainer
      Icon(tgxIcon(if (isArchived) R.drawable.baseline_archive_24 else R.drawable.baseline_forum_24), contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
      Text(s(if (isArchived) R.string.Archive else R.string.Chats), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
  }
}
