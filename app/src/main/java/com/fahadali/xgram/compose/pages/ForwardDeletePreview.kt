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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramShareFavorites
import com.fahadali.xgram.chats.XgramUndoDelete
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R

internal val FORWARD_PREVIEW = 292.dp

/** A message you forwarded, the share sheet's first chats, and a chat you just deleted. */
@Composable
internal fun ForwardDeletePreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  val tdlib = LocalXgramHost.current.tdlib
  val hidesSender = when (settings.forwardSender()) {
    XgramSettings.FORWARD_HIDE_SENDER -> true
    XgramSettings.FORWARD_REMEMBER -> settings.forwardLastHidden()
    else -> false
  }
  Picture(FORWARD_PREVIEW, s(R.string.XgramForwardPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom), horizontalAlignment = Alignment.End) {
      Column(Modifier.from(R.id.btn_xgramForwardSender, bubbleShape()).background(scheme.primary).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Appear(!hidesSender) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(tgxIcon(R.drawable.baseline_forward_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(15.dp))
            Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary, maxLines = 1)
          }
        }
        Text(s(R.string.XgramMenusBarsText2), style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary, maxLines = 1)
      }
      // The share sheet: Saved Messages, then the favorites
      val favorites = XgramShareFavorites.ids(tdlib.id()).size
      Row(
        Modifier.fillMaxWidth().from(R.id.btn_xgramFavoriteChats, RoundedCornerShape(22.dp)).background(scheme.surface).padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
      ) {
        Box(Modifier.size(38.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.baseline_bookmark_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
        }
        for (i in 0 until 4) {
          val isFavorite = i < favorites
          Box(Modifier.size(38.dp).background(if (isFavorite) scheme.primaryContainer else scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
              tgxIcon(if (isFavorite) R.drawable.baseline_star_24 else R.drawable.baseline_person_24), contentDescription = null,
              tint = if (isFavorite) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
            )
          }
        }
      }
      // The box in the question before a message goes
      val isForAll = settings.deleteForEveryoneByDefault()
      Row(
        Modifier.align(Alignment.Start).from(R.id.btn_xgramDeleteForEveryone, CircleShape).background(scheme.surface).padding(start = 9.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
      ) {
        Icon(tgxIcon(if (isForAll) R.drawable.baseline_check_circle_24 else R.drawable.baseline_check_box_outline_blank_24), contentDescription = null, tint = if (isForAll) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Text(s(R.string.XgramDeleteForEveryone), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
      }
      Deleted(settings.undoDelete())
    }
  }
}

/** A chat's row and a message right after they were deleted: with Undo the row is gone and the message fades, each with its bar. */
@Composable
private fun Deleted(mode: Int) {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
    Appear(mode == XgramUndoDelete.MESSAGES_TOO) {
      Text(
        s(R.string.XgramMenusBarsText1), style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary, maxLines = 1,
        modifier = Modifier.alpha(.35f).background(scheme.primary, bubbleShape()).padding(horizontal = 14.dp, vertical = 9.dp)
      )
    }
    Row(
      Modifier.fillMaxWidth().from(R.id.btn_xgramUndoDelete, RoundedCornerShape(18.dp)).background(scheme.inverseSurface).padding(start = 14.dp, end = 6.dp).height(44.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        s(if (mode == XgramUndoDelete.MESSAGES_TOO) R.string.XgramUndoDeleteMessage else R.string.XgramUndoDeleteChat), style = MaterialTheme.typography.bodyMedium,
        color = scheme.inverseOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
      )
      Appear(mode != XgramUndoDelete.OFF) {
        Text(s(R.string.XgramUndoSendUndo), style = MaterialTheme.typography.labelLarge, color = scheme.inversePrimary, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp))
      }
    }
  }
}
