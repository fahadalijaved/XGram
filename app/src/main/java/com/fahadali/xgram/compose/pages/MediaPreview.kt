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

import com.fahadali.xgram.chats.XgramMusicLinks
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.Lake
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.files.XgramPdf
import com.fahadali.xgram.media.XgramVideoQuality
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.unsorted.Settings
import java.util.Calendar

/** The PDF file is only in it where XGram can open one. */
internal val MEDIA_PREVIEW = if (XgramPdf.isSupported()) 344.dp else 293.dp

/** A chat with a GIF, a video, a hidden photo and a link, and the player, as Media, links and camera makes them. */
@Composable
internal fun MediaPreview() {
  settingsVersion()
  val settings = XgramSettings.instance()
  val tgx = Settings.instance()
  Picture(MEDIA_PREVIEW, s(R.string.XgramMediaPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
      Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val plays = tgx.needAutoplayGIFs()
        Tile("GIF", if (plays) 0 else R.drawable.baseline_play_arrow_36_white, if (plays) .6f else 0f, R.id.btn_autoplayGIFs)
        // In the chat with a seek bar, by itself or after a tap; otherwise a tap opens it full screen
        val isInline = settings.inlineVideo()
        val playsVideo = isInline && plays && settings.inlineVideoStart() == XgramSettings.INLINE_VIDEO_START_AUTO
        Tile("0:24", if (playsVideo) 0 else R.drawable.baseline_play_arrow_36_white, if (isInline) (if (playsVideo) .35f else .001f) else 0f, R.id.btn_xgramInlineVideo)
        Spoiler(settings.spoilerNoBlur(), settings.pictureText())
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Quality(R.drawable.baseline_wifi_24, settings.videoQualityWifi(), R.id.btn_xgramVideoQualityWifi)
        Quality(R.drawable.baseline_signal_cellular_alt_24, settings.videoQualityMobile(), R.id.btn_xgramVideoQualityMobile)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        FoundDate(settings.textFinds(), Modifier.weight(1f, fill = false))
        Link(settings.cleanLinks())
      }
      if (XgramPdf.isSupported()) PdfFile(settings.pdfFiles())
      MusicLink(settings.musicLinks())
      Player(settings.playerLyrics())
    }
  }
}

/** A GIF or a video. [icon]: a play button (0: it plays); [progress]: its seek bar (0: none). */
@Composable
private fun RowScope.Tile(label: String, @DrawableRes icon: Int, progress: Float, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.weight(1f).fillMaxHeight().from(id, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
    Lake(Modifier.fillMaxSize())
    if (icon != 0) {
      Box(Modifier.size(34.dp).background(scheme.inverseSurface.copy(alpha = .7f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(icon), contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(22.dp))
      }
    }
    Text(
      label, style = MaterialTheme.typography.labelSmall, color = scheme.inverseOnSurface, maxLines = 1,
      modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(scheme.inverseSurface.copy(alpha = .75f), CircleShape).padding(horizontal = 7.dp, vertical = 1.dp)
    )
    if (progress > 0f) {
      Box(Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().height(4.dp).background(scheme.surface.copy(alpha = .5f), CircleShape)) {
        Box(Modifier.fillMaxWidth(progress.coerceAtLeast(.06f)).height(4.dp).background(scheme.surface, CircleShape))
      }
    }
  }
}

/** How sharp videos stream, on Wi-Fi or on mobile data. */
@Composable
private fun RowScope.Quality(@DrawableRes icon: Int, quality: Int, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.weight(1f).from(id, CircleShape).background(scheme.surface).height(28.dp).padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(tgxIcon(icon), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
    Text(XgramVideoQuality.name(quality), style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** A photo under a spoiler: blurred, or only dimmed; with a word found in it when pictures are read. */
@Composable
private fun RowScope.Spoiler(isClear: Boolean, isRead: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.weight(1f).fillMaxHeight().from(R.id.btn_xgramSpoilerNoBlur, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
    Lake(Modifier.fillMaxSize().then(if (isClear) Modifier else Modifier.blur(14.dp)))
    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = if (isClear) .35f else .2f)))
    Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(24.dp))
    // A word found in the photo
    Appear(isRead, Modifier.align(Alignment.BottomCenter).padding(6.dp)) {
      Row(Modifier.from(R.id.btn_xgramPictureText, CircleShape).background(scheme.primary).padding(start = 5.dp, end = 8.dp, top = 1.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(13.dp))
        Text("abc", style = MaterialTheme.typography.labelSmall, color = scheme.onPrimary, maxLines = 1)
      }
    }
  }
}

/** A PDF file, read in XGram or handed to another app. */
@Composable
private fun PdfFile(isInXgram: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(R.id.btn_xgramPdf, bubbleShape()).background(scheme.surface).padding(start = 8.dp, end = 8.dp).height(44.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Box(Modifier.size(30.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.baseline_description_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(17.dp))
    }
    Text("Lake.pdf", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
    Row(
      Modifier.background(if (isInXgram) scheme.primaryContainer else scheme.surfaceContainerHighest, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      val color = if (isInXgram) scheme.onPrimaryContainer else scheme.onSurfaceVariant
      Icon(tgxIcon(if (isInXgram) R.drawable.baseline_search_24 else R.drawable.baseline_open_in_browser_24), contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
      Text(if (isInXgram) s(R.string.XgramPdfPage, 1, 3) else s(R.string.OpenInExternalApp), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
  }
}

/** A link to YouTube Music, and what a tap on it does. */
@Composable
private fun MusicLink(choice: String) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(R.id.btn_xgramMusicLinks, bubbleShape()).background(scheme.surface).padding(start = 12.dp, end = 14.dp).height(34.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(tgxIcon(XgramMusicLinks.icon(choice)), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
    Text("YouTube Music: " + XgramMusicLinks.currentName(), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** A message with a date in it, to be tapped or not. */
@Composable
private fun FoundDate(isFound: Boolean, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  val time = remember { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 19); set(Calendar.MINUTE, 0) } }
  val color by animateColorAsState(if (isFound) scheme.primary else scheme.onSurface, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "found")
  Text(
    s(R.string.XgramLaterTomorrow, Lang.time(time)), color = color, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = modifier.padding(end = 8.dp).from(R.id.btn_xgramTextFinds, bubbleShape()).background(scheme.surface).padding(horizontal = 14.dp, vertical = 7.dp)
  )
}

/** A link you send, with what follows you around in it or without. */
@Composable
private fun Link(isClean: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Text(
    buildAnnotatedString {
      append("lake.com")
      if (!isClean) withStyle(SpanStyle(color = scheme.onPrimary.copy(alpha = .7f))) { append("?fbclid=x2") }
    },
    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline), color = scheme.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = Modifier.from(R.id.btn_xgramCleanLinks, bubbleShape()).background(scheme.primary).padding(horizontal = 14.dp, vertical = 7.dp)
  )
}

/** The music player, with the line that is sung. */
@Composable
private fun Player(hasLyrics: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().from(R.id.btn_xgramPlayerLyrics, RoundedCornerShape(18.dp)).background(scheme.surfaceContainerHigh).height(46.dp).padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Box(Modifier.size(30.dp).background(scheme.tertiaryContainer, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.baseline_music_note_24), contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(s(R.string.XgramPreviewSong), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Appear(hasLyrics) { Text(s(R.string.XgramPreviewLyrics), style = MaterialTheme.typography.bodySmall, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Icon(tgxIcon(R.drawable.baseline_pause_24), contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(22.dp))
  }
}
