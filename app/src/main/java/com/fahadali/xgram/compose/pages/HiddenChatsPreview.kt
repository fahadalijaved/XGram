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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.chats.XgramHiddenChats
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.PersonAvatar
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R

internal val HIDDEN_CHATS_PREVIEW = 176.dp

/** The chat list with a chat that isn't in it, and what opens the hidden ones: nothing yet, a password or a fingerprint too. */
@Composable
internal fun HiddenChatsPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val tdlib = LocalXgramHost.current.tdlib
  val hasPin = XgramHiddenChats.hasPin(tdlib)
  Picture(HIDDEN_CHATS_PREVIEW, s(R.string.XgramHiddenPreview)) {
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonAvatar(44.dp)
        Column {
          Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1)
          Text(s(R.string.XgramMenusBarsText1), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      Row(
        Modifier.fillMaxWidth().from(R.id.btn_xgramHiddenChats, RoundedCornerShape(24.dp)).background(scheme.secondaryContainer).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(Modifier.size(44.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(if (hasPin) R.drawable.baseline_lock_24 else R.drawable.baseline_eye_off_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(s(R.string.XgramHiddenChats), style = MaterialTheme.typography.titleMedium, color = scheme.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Appear(hasPin) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              repeat(6) { Box(Modifier.size(7.dp).background(scheme.onSecondaryContainer, CircleShape)) }
            }
          }
        }
        Appear(XgramHiddenChats.usesFingerprint(tdlib)) {
          Box(Modifier.from(R.id.btn_xgramHiddenChatsFinger, CircleShape).size(40.dp).background(scheme.surface), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(R.drawable.baseline_fingerprint_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
          }
        }
      }
    }
  }
}
