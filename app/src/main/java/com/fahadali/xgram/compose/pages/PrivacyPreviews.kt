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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.AvatarShape
import com.fahadali.xgram.compose.ui.Lake
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.PictureText
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.telegram.PrivacySettings
import org.thunderdog.challegram.ui.SettingsPrivacyController
import org.thunderdog.challegram.unsorted.Settings

internal val PRIVACY_RULES_PREVIEW = 292.dp
internal val PRIVACY_DEVICE_PREVIEW = 232.dp
internal val SECRET_CHATS_PREVIEW = 236.dp

@Composable
private fun Halves(height: Dp, description: String, left: @Composable (Modifier, RoundedCornerShape) -> Unit, right: @Composable (Modifier, RoundedCornerShape) -> Unit) {
  val inner = 10.dp
  PictureText {
    Row(Modifier.fillMaxWidth().height(height).clearAndSetSemantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      left(Modifier.weight(1f), RoundedCornerShape(28.dp, inner, inner, 28.dp))
      right(Modifier.weight(1f), RoundedCornerShape(inner, 28.dp, 28.dp, inner))
    }
  }
}

@Composable
private fun Modifier.half(shape: RoundedCornerShape): Modifier {
  val scheme = MaterialTheme.colorScheme
  return fillMaxHeight().clip(shape).background(scheme.surface).border(1.dp, scheme.outlineVariant, shape).padding(12.dp)
}

/** Your profile twice: as a stranger sees it and as your contacts do, by the rules of Who can see and reach you. */
@Composable
internal fun PrivacyRulesPreview() {
  Halves(PRIVACY_RULES_PREVIEW, s(R.string.XgramPrivacyRulesPreview), { m, shape -> SeenBy(m, shape, false) }, { m, shape -> SeenBy(m, shape, true) })
}

@Composable
private fun SeenBy(modifier: Modifier, shape: RoundedCornerShape, isContact: Boolean) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val controller = LocalXgramHost.current.controller as? SettingsPrivacyController
  /** Everybody; contacts for your contacts; until a rule is loaded it counts as open. */
  fun isSeen(key: Int): Boolean = when (controller?.xgramRuleMode(key) ?: -1) {
    PrivacySettings.Mode.NOBODY -> false
    PrivacySettings.Mode.CONTACTS -> isContact
    else -> true
  }
  Column(modifier.half(shape), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(s(if (isContact) R.string.XgramPreviewContacts else R.string.XgramPreviewStrangers), style = MaterialTheme.typography.titleSmall, color = if (isContact) scheme.tertiary else scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Box(Modifier.padding(top = 4.dp).size(48.dp).from(R.id.btn_privacyRule, CircleShape, "${TdApi.UserPrivacySettingShowProfilePhoto.CONSTRUCTOR}"), contentAlignment = Alignment.Center) {
      val hasPhoto = isSeen(TdApi.UserPrivacySettingShowProfilePhoto.CONSTRUCTOR)
      AvatarShape(1, XgramSettings.instance().avatarCorners(), if (hasPhoto) scheme.primaryContainer else scheme.surfaceContainerHighest)
      if (hasPhoto) Box(Modifier.size(40.dp).clip(CircleShape)) { Lake(Modifier.fillMaxSize()) } else Icon(tgxIcon(R.drawable.baseline_person_24), contentDescription = null, tint = scheme.outline, modifier = Modifier.size(24.dp))
    }
    Text(s(R.string.XgramPreviewYou), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
    Text(
      s(if (isSeen(TdApi.UserPrivacySettingShowStatus.CONSTRUCTOR)) R.string.status_Online else R.string.status_LastSeenRecently), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1,
      modifier = Modifier.from(R.id.btn_privacyRule, CircleShape, "${TdApi.UserPrivacySettingShowStatus.CONSTRUCTOR}")
    )
    Spacer(Modifier.weight(1f))
    Known(R.drawable.baseline_call_24, "+1 555 0142", TdApi.UserPrivacySettingShowPhoneNumber.CONSTRUCTOR, isSeen(TdApi.UserPrivacySettingShowPhoneNumber.CONSTRUCTOR))
    Known(R.drawable.baseline_info_24, s(R.string.XgramPreviewBio), TdApi.UserPrivacySettingShowBio.CONSTRUCTOR, isSeen(TdApi.UserPrivacySettingShowBio.CONSTRUCTOR))
    Known(R.drawable.baseline_cake_variant_24, "12.06.", TdApi.UserPrivacySettingShowBirthdate.CONSTRUCTOR, isSeen(TdApi.UserPrivacySettingShowBirthdate.CONSTRUCTOR))
    Known(R.drawable.baseline_music_note_24, s(R.string.XgramPreviewSong), TdApi.UserPrivacySettingShowProfileAudio.CONSTRUCTOR, isSeen(TdApi.UserPrivacySettingShowProfileAudio.CONSTRUCTOR))
    FirstMessage(!isContact && XgramSettings.instance().messageRequests())
  }
}

/** Where the first message of theirs lands: with your chats or in Requests. */
@Composable
private fun FirstMessage(waits: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
  val back by animateColorAsState(if (waits) scheme.tertiaryContainer else scheme.surfaceContainerHighest, effects, label = "xgramRequest")
  val front by animateColorAsState(if (waits) scheme.onTertiaryContainer else scheme.onSurfaceVariant, effects, label = "xgramRequestText")
  Row(
    Modifier.padding(top = 5.dp).fillMaxWidth().height(30.dp).from(R.id.btn_xgramRequests, CircleShape).background(back).padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
  ) {
    Icon(tgxIcon(if (waits) R.drawable.baseline_person_add_24 else R.drawable.baseline_chat_bubble_24), contentDescription = null, tint = front, modifier = Modifier.size(15.dp))
    Text(s(if (waits) R.string.XgramRequestsTitle else R.string.Chats), color = front, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/** A line of the profile, or a bar in its place when it isn't shown. */
@Composable
private fun Known(@DrawableRes icon: Int, text: String, key: Int, isSeen: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth().from(R.id.btn_privacyRule, CircleShape, "$key").height(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
    Icon(tgxIcon(if (isSeen) icon else R.drawable.baseline_eye_off_24), contentDescription = null, tint = if (isSeen) scheme.primary else scheme.outline, modifier = Modifier.size(15.dp))
    if (isSeen) Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    else Box(Modifier.size(54.dp, 6.dp).background(scheme.outlineVariant, CircleShape))
  }
}

/** A photo in a chat that doesn't allow saving, and your own number on this phone. */
@Composable
internal fun PrivacyDevicePreview() {
  Halves(PRIVACY_DEVICE_PREVIEW, s(R.string.XgramPrivacyDevicePreview), { m, shape -> Protected(m, shape) }, { m, shape -> Own(m, shape) })
}

@Composable
private fun Protected(modifier: Modifier, shape: RoundedCornerShape) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  Column(modifier.half(shape), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(tgxIcon(R.drawable.baseline_lock_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
      Text(s(R.string.XgramPreviewProtected), style = MaterialTheme.typography.titleSmall, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))) { Lake(Modifier.fillMaxSize()) }
    Can(settings.allowScreenshots(), R.drawable.xgram_r6_b8_screenshot_24, s(R.string.XgramPreviewScreenshot), R.id.btn_xgramAllowScreenshots)
    Can(settings.saveProtected(), R.drawable.baseline_file_download_24, s(R.string.Save), R.id.btn_xgramSaveProtected)
  }
}

/** Something this phone may do, or not. */
@Composable
private fun Can(isAllowed: Boolean, @DrawableRes icon: Int, text: String, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().from(id, CircleShape).background(if (isAllowed) scheme.primaryContainer else scheme.surfaceContainerHigh).height(30.dp).padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    val color = if (isAllowed) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Icon(tgxIcon(icon), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    Icon(tgxIcon(if (isAllowed) R.drawable.baseline_check_24 else R.drawable.baseline_block_24), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
  }
}

@Composable
private fun Own(modifier: Modifier, shape: RoundedCornerShape) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val settings = XgramSettings.instance()
  Column(modifier.half(shape), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(s(R.string.Settings), style = MaterialTheme.typography.titleSmall, color = scheme.tertiary, maxLines = 1)
    Box(Modifier.padding(top = 6.dp).size(54.dp), contentAlignment = Alignment.Center) {
      AvatarShape(1, settings.avatarCorners(), scheme.tertiaryContainer)
      Icon(tgxIcon(R.drawable.baseline_person_24), contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(28.dp))
    }
    Text(s(R.string.XgramPreviewYou), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
    // Your number, or nothing in its place
    Appear(!settings.hidePhone()) {
      Text("+1 555 0142", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.from(R.id.btn_xgramHidePhone, CircleShape).padding(horizontal = 6.dp))
    }
    Spacer(Modifier.weight(1f))
    Can(!settings.blockContentCapture(), R.drawable.baseline_auto_awesome_24, s(R.string.XgramPreviewCapture), R.id.btn_xgramBlockContentCapture)
  }
}

/** A secret chat: a link with or without its preview, the keyboard that learns nothing, and what a notification says. */
@Composable
internal fun SecretChatsPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val tgx = Settings.instance()
  Picture(SECRET_CHATS_PREVIEW, s(R.string.XgramSecretChatsPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
      // The notification: who writes, or only that something came
      val isHidden = tgx.needHideSecretChats()
      Row(
        Modifier.fillMaxWidth().from(R.id.btn_hideSecretChats, RoundedCornerShape(20.dp)).background(scheme.surface).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(Modifier.size(34.dp).background(if (isHidden) scheme.surfaceContainerHighest else scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(if (isHidden) R.drawable.baseline_eye_off_24 else R.drawable.baseline_lock_24), contentDescription = null, tint = if (isHidden) scheme.onSurfaceVariant else scheme.onPrimary, modifier = Modifier.size(18.dp))
        }
        Text(s(if (isHidden) R.string.XgramPreviewSecretHidden else R.string.XgramPreviewSecretShown), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Column(Modifier.align(Alignment.End).from(R.id.btn_secretLinkPreviews, bubbleShape()).background(scheme.primary).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text("example.com/lake", style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary, maxLines = 1)
        Appear(tgx.needSecretLinkPreviews()) {
          Row(Modifier.padding(top = 6.dp).height(36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(3.dp, 36.dp).background(scheme.onPrimary, CircleShape))
            Column {
              Text(s(R.string.XgramPreviewLink), style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary, maxLines = 1)
              Text(s(R.string.XgramPreviewLinkText), style = MaterialTheme.typography.bodySmall, color = scheme.onPrimary.copy(alpha = .8f), maxLines = 1)
            }
          }
        }
      }
      val isIncognito = tgx.needsIncognitoMode()
      Row(
        Modifier.fillMaxWidth().from(R.id.btn_incognitoMode, RoundedCornerShape(14.dp)).background(if (isIncognito) scheme.primaryContainer else scheme.surfaceContainerHigh).height(38.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        val color = if (isIncognito) scheme.onPrimaryContainer else scheme.onSurfaceVariant
        Icon(tgxIcon(if (isIncognito) R.drawable.baseline_eye_off_24 else R.drawable.baseline_keyboard_24), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(s(if (isIncognito) R.string.XgramPreviewKeyboardOff else R.string.XgramPreviewKeyboardOn), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}
