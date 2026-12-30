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

import com.fahadali.xgram.chats.XgramUrduText
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.chats.XgramFloatingBox
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramInputButtonsController
import com.fahadali.xgram.chats.XgramUndoDelete
import com.fahadali.xgram.chats.XgramUndoSend
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Appear
import com.fahadali.xgram.compose.ui.Lake
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.bubbleShape
import com.fahadali.xgram.compose.ui.chatBrush
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.layout.XgramKeyboard
import org.thunderdog.challegram.R

internal val MESSAGE_BOX_PREVIEW = 268.dp
internal val INPUT_BUTTONS_PREVIEW = 188.dp

/** What was sent last in the picture: the setting that was just changed picks it. */
private enum class Sent { PHOTO, VIDEO, LINK, DELETED, STICKER, GIF, VOICE }

/** The end of a chat as Message box and sending makes it: what was sent, what still waits, and the message box. */
@Composable
internal fun MessageBoxPreview() {
  settingsVersion()
  val settings = XgramSettings.instance()
  val motion = MaterialTheme.motionScheme
  var sent by remember { mutableStateOf(Sent.PHOTO) }
  var isTyping by remember { mutableStateOf(false) }
  // What Ask before sending holds back: nothing waits to be undone then, and nothing is typed
  val asks = sent == Sent.STICKER && settings.askSendStickers() || sent == Sent.GIF && settings.askSendGifs()
  val isRecorded = sent == Sent.VOICE && settings.askSendVoice()
  OnChange(settings.photosHd()) { sent = Sent.PHOTO }
  OnChange(settings.silentVideosAsGifs()) { sent = Sent.VIDEO }
  OnChange(settings.noLinkPreviews()) { sent = Sent.LINK }
  OnChange(settings.undoDelete()) { sent = Sent.DELETED; isTyping = false }
  OnChange(settings.askSendStickers()) { sent = Sent.STICKER; isTyping = false }
  OnChange(settings.askSendGifs()) { sent = Sent.GIF; isTyping = false }
  OnChange(settings.askSendVoice()) { sent = Sent.VOICE; isTyping = false }
  OnChange(listOf(settings.wordEmoji(), settings.mentionComma(), XgramKeyboard.enterToSend())) {
    isTyping = true
    if (sent >= Sent.STICKER) sent = Sent.PHOTO
  }
  OnChange(listOf(settings.undoSendSeconds(), settings.undoSendBubbles())) { if (sent >= Sent.STICKER) sent = Sent.PHOTO }
  OnChange(settings.tapToRecord()) {
    isTyping = false
    if (isRecorded) sent = Sent.PHOTO
  }
  OnChange(settings.floatingBox()) { if (isRecorded) sent = Sent.PHOTO }
  val delay = if (asks || isRecorded || sent == Sent.DELETED) 0 else settings.undoSendSeconds()
  Picture(MESSAGE_BOX_PREVIEW, s(R.string.XgramMessageBoxPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
      // The older messages leave at the top when there is less room, as in a chat; the message box keeps its size
      Column(Modifier.weight(1f).fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
        // Gone with a message waiting: only a sliver of it would be left at the top
        Appear(!(delay > 0 && settings.undoSendBubbles()), Modifier.align(Alignment.Start)) {
          Text(
            s(R.string.XgramMenusBarsText2), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface, bubbleShape()).padding(horizontal = 14.dp, vertical = 9.dp)
          )
        }
        AnimatedContent(
          sent, contentAlignment = Alignment.BottomEnd, label = "xgramSent",
          transitionSpec = { scaleIn(motion.defaultSpatialSpec(), initialScale = .8f) + fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }
        ) { it ->
          settingsVersion()
          when (it) {
            Sent.LINK -> Link(!settings.noLinkPreviews())
            Sent.PHOTO -> Media(0, if (settings.photosHd()) "HD" else null, R.id.btn_xgramPhotosHd)
            Sent.DELETED -> Deleted(settings.undoDelete())
            Sent.VIDEO -> Media(if (settings.silentVideosAsGifs()) 0 else R.drawable.baseline_play_arrow_36_white, if (settings.silentVideosAsGifs()) "GIF" else "0:04", R.id.btn_xgramSilentVideoGif)
            Sent.STICKER -> Asked(settings.askSendStickers(), R.string.XgramAskSendSticker, R.id.btn_xgramAskSendStickers, { Sticker(48f) }) { Sticker(64f) }
            Sent.GIF -> Asked(settings.askSendGifs(), R.string.XgramAskSendGif, R.id.btn_xgramAskSendGifs, { Lake(Modifier.size(96.dp, 56.dp).clip(RoundedCornerShape(12.dp))) }) {
              Media(0, "GIF", R.id.btn_xgramAskSendGifs)
            }
            // Held back, it is still in the message box
            Sent.VOICE -> Appear(!settings.askSendVoice()) { VoiceBubble() }
          }
        }
        Appear(delay > 0 && settings.undoSendBubbles()) { Waiting() }
      }
      Appear(delay > 0) { UndoBar(delay) }
      Appear(isTyping && settings.wordEmoji(), Modifier.align(Alignment.Start).padding(start = 34.dp)) {
        Box(Modifier.from(R.id.btn_xgramWordEmoji, CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 5.dp)) {
          Text("\u2764\uFE0F", style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
      }
      // The bar behind the box, over the picture's own margins; gone with Floating message box
      val bar by animateFloatAsState(if (settings.floatingBox()) 0f else 1f, motion.defaultEffectsSpec(), label = "xgramBar")
      val surface = MaterialTheme.colorScheme.surface
      Box(Modifier.drawBehind {
        val side = 10.dp.toPx()
        drawRect(surface, Offset(-side, -5.dp.toPx()), Size(size.width + side * 2f, size.height + 5.dp.toPx() + side), alpha = bar)
      }) {
        Box(Modifier.matchParentSize().from(R.id.btn_xgramFloatingBox))
        AnimatedContent(
          isRecorded, label = "xgramRecorded",
          transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using SizeTransform(clip = false) }
        ) { recorded ->
          settingsVersion()
          if (recorded) {
            Recorded()
          } else {
            Composer(isTyping, hasHint = true, lift = 1f - bar) {
              isTyping = !isTyping
              if (sent >= Sent.STICKER) sent = Sent.PHOTO
            }
          }
        }
      }
      Appear(isTyping) { Keyboard() }
    }
  }
}

/** Only the message box, for the page of its buttons: empty and with something typed. */
@Composable
internal fun InputButtonsPreview() {
  settingsVersion()
  Picture(INPUT_BUTTONS_PREVIEW, s(R.string.XgramMessageBoxPreview)) {
    Column(Modifier.fillMaxSize().background(chatBrush()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
      Composer(false, hasHint = false, onTap = null)
      Appear(XgramUrduText.isOn()) { UrduChip() }
      Composer(true, hasHint = false, onTap = null)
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

/** What the chip above the message box makes of Roman Urdu, or of Urdu. */
@Composable
private fun UrduChip() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val isUrdu = XgramSettings.instance().urduToUrdu()
  Row(
    Modifier.from(if (isUrdu) R.id.btn_xgramUrduToUrdu else R.id.btn_xgramUrduToRoman, RoundedCornerShape(8.dp)).background(scheme.secondaryContainer).padding(horizontal = 10.dp).height(30.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Icon(tgxIcon(R.drawable.baseline_translate_24), contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
    Text(if (isUrdu) "\u06A9\u06CC\u0627 \u062D\u0627\u0644 \u06C1\u06D2" else "Kya haal hai", style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer, maxLines = 1)
  }
}

/** Runs [then] when [value] changes, not when the page opens. */
@Composable
private fun OnChange(value: Any, then: () -> Unit) {
  val before = remember { arrayOf(value) }
  LaunchedEffect(value) {
    if (before[0] != value) {
      before[0] = value
      then()
    }
  }
}

@Composable
private fun Media(@DrawableRes icon: Int, badge: String?, id: Int) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  Box(Modifier.from(id, bubbleShape()).size(148.dp, 88.dp), contentAlignment = Alignment.Center) {
    Lake(Modifier.fillMaxSize())
    if (icon != 0) {
      Box(Modifier.size(38.dp).background(scheme.inverseSurface.copy(alpha = .7f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(icon), contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(24.dp))
      }
    }
    androidx.compose.animation.AnimatedVisibility(
      badge != null, Modifier.align(Alignment.TopStart).padding(7.dp),
      enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
    ) {
      Text(badge ?: "", style = MaterialTheme.typography.labelMedium, color = scheme.inverseOnSurface, maxLines = 1, modifier = Modifier.background(scheme.inverseSurface.copy(alpha = .8f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
    }
  }
}

@Composable
private fun Link(hasPreview: Boolean) {
  val scheme = MaterialTheme.colorScheme
  Column(Modifier.from(R.id.btn_xgramNoLinkPreviews, bubbleShape()).background(scheme.primary).padding(horizontal = 14.dp, vertical = 9.dp)) {
    Text("example.com/lake", style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary, maxLines = 1)
    Appear(hasPreview) {
      Row(Modifier.padding(top = 6.dp).height(38.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(3.dp, 38.dp).background(scheme.onPrimary, CircleShape))
        Column {
          Text(s(R.string.XgramPreviewLink), style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary, maxLines = 1)
          Text(s(R.string.XgramPreviewLinkText), style = MaterialTheme.typography.bodySmall, color = scheme.onPrimary.copy(alpha = .8f), maxLines = 1)
        }
      }
    }
  }
}

/** A tapped sticker or GIF: the sheet that asks first, or, without it, the message. */
@Composable
private fun Asked(asks: Boolean, @StringRes question: Int, id: Int, picture: @Composable () -> Unit, message: @Composable () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  AnimatedContent(
    asks, contentAlignment = Alignment.BottomEnd, label = "xgramAsked",
    transitionSpec = { scaleIn(motion.defaultSpatialSpec(), initialScale = .8f) + fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }
  ) { ask ->
    if (ask) {
      Column(Modifier.from(id, RoundedCornerShape(24.dp)).width(228.dp).background(scheme.surfaceContainerLow).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)) {
        Text(s(question), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(58.dp), contentAlignment = Alignment.Center) { picture() }
        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
          Text(s(R.string.Cancel), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
          Text(s(R.string.Send), style = MaterialTheme.typography.labelLarge, color = scheme.onPrimary, maxLines = 1, modifier = Modifier.background(scheme.primary, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp))
        }
      }
    } else {
      Box(Modifier.from(id, RoundedCornerShape(18.dp))) { message() }
    }
  }
}

@Composable
private fun Sticker(size: Float) {
  Text("\uD83E\uDD86", fontSize = size.sp, lineHeight = (size * 1.15f).sp, maxLines = 1)
}

/** A voice message that went as soon as the button was let go. */
@Composable
private fun VoiceBubble() {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.from(R.id.btn_xgramAskSendVoice, bubbleShape()).background(scheme.primary).height(46.dp).padding(start = 7.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
  ) {
    Box(Modifier.size(32.dp).background(scheme.onPrimary, CircleShape), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.baseline_play_arrow_36_white), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
    }
    Sound(scheme.onPrimary)
    Text("0:07", style = MaterialTheme.typography.labelMedium, color = scheme.onPrimary, maxLines = 1)
  }
}

/** The message box with a recording that waits: delete it, play it, send it. */
@Composable
private fun Recorded() {
  val scheme = MaterialTheme.colorScheme
  val height = XgramSettings.composerRowDp().dp
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      Modifier.weight(1f).height(height).from(R.id.btn_xgramAskSendVoice, RoundedCornerShape(26.dp)).background(scheme.surfaceContainerHigh).padding(start = 12.dp, end = 14.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(tgxIcon(R.drawable.baseline_delete_24), contentDescription = null, tint = scheme.error, modifier = Modifier.size(22.dp))
      Icon(tgxIcon(R.drawable.baseline_play_arrow_36_white), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
      Box(Modifier.weight(1f)) { Sound(scheme.primary) }
      Text("0:07", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
    Box(Modifier.size(height.coerceAtMost(56.dp)).background(scheme.primary, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.deproko_baseline_send_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(23.dp))
    }
  }
}

/** What was said, as a voice message draws it. */
@Composable
private fun Sound(color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    for (bar in intArrayOf(4, 9, 14, 7, 17, 12, 5, 3, 10, 16, 11, 6, 13, 8, 4)) {
      Box(Modifier.size(2.5.dp, bar.dp).background(color, CircleShape))
    }
  }
}

/** A message that can still be taken back, faded as in the chat. */
@Composable
private fun Waiting() {
  val scheme = MaterialTheme.colorScheme
  Text(
    s(R.string.XgramMenusBarsText1), style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary, maxLines = 1,
    modifier = Modifier.alpha(.55f).from(R.id.btn_xgramUndoSendBubbles, bubbleShape()).background(scheme.primary).padding(horizontal = 14.dp, vertical = 9.dp)
  )
}

@Composable
private fun UndoBar(delay: Int) {
  val scheme = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().from(R.id.btn_xgramUndoSend, RoundedCornerShape(18.dp)).background(scheme.surfaceContainerHigh).padding(start = 12.dp, end = 6.dp).height(44.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(progress = { .7f }, modifier = Modifier.fillMaxSize(), strokeWidth = 3.dp)
      Text("$delay", style = MaterialTheme.typography.labelSmall, color = scheme.onSurface, maxLines = 1)
    }
    Text(
      s(R.string.XgramUndoSendIn, XgramUndoSend.delayName(delay)), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Text(s(R.string.XgramUndoSendUndo), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp))
  }
}

/** The message box: empty with its buttons, or with something typed. [lift]: 1 when it floats. [onTap] on its text types or clears it. */
@Composable
private fun Composer(isTyping: Boolean, hasHint: Boolean, lift: Float = 0f, onTap: (() -> Unit)?) {
  settingsVersion()
  val settings = XgramSettings.instance()
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val height by animateDpAsState(XgramSettings.composerRowDp().dp, motion.defaultSpatialSpec(), label = "xgramBox")
  val tap = Modifier.clickable(enabled = onTap != null) { onTap?.invoke() }
  // Floating, it has the colour and the shadow it has in a chat (XgramFloatingBox)
  val shape = RoundedCornerShape(26.dp)
  val shadow = if (scheme.surface.luminance() > .5f) lift.coerceIn(0f, 1f) else 0f
  val color = if (lift > 0f) lerp(scheme.surfaceContainerHigh, Color(XgramFloatingBox.color()), lift.coerceIn(0f, 1f)) else scheme.surfaceContainerHigh
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      Modifier.weight(1f).height(height)
        .dropShadow(shape, Shadow(radius = 13.dp, color = Color.Black, offset = DpOffset(0.dp, 4.dp), alpha = .15f * shadow))
        .dropShadow(shape, Shadow(radius = 3.dp, color = Color.Black, offset = DpOffset(0.dp, 1.dp), alpha = .13f * shadow))
        .clip(shape).background(color).padding(start = 9.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Held, it sends what was sent last
      Box(Modifier.from(if (hasHint) 0 else R.id.btn_xgramHoldQuickSend, CircleShape).size(28.dp), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(R.drawable.baseline_emoticon_outline_24), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(23.dp))
      }
      Box(Modifier.weight(1f).height(height).then(tap).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
        val name = "@" + s(R.string.XgramTextIconsName1).lowercase()
        Text(
          if (isTyping) (if (settings.mentionComma()) "$name, " else "$name ") + s(R.string.XgramPreviewLove) else s(R.string.Message),
          style = MaterialTheme.typography.bodyLarge, color = if (isTyping) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
      }
      XgramInputButtonsController.KEYS.forEachIndexed { i, key ->
        // Voice messages have the button next to the box, and voice typing is a hold on that one
        if (key != XgramSettings.INPUT_BUTTON_VOICE && key != XgramSettings.INPUT_BUTTON_DICTATE) BoxButton(!isTyping && !settings.inputButtonHidden(key), XgramInputButtonsController.ICONS[i], if (hasHint) R.id.btn_xgramInputButtons else R.id.btn_xgramInputButton, if (hasHint) null else key)
      }
      BoxButton(!isTyping || settings.inputAttachWhileTyping(), R.drawable.deproko_baseline_attach_26, if (hasHint) R.id.btn_xgramAttachTabs else R.id.btn_xgramInputAttachTyping, null)
    }
    val hasVoice = !settings.inputButtonHidden(XgramSettings.INPUT_BUTTON_VOICE)
    AnimatedVisibility(
      isTyping || hasVoice, enter = expandHorizontally(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
      exit = shrinkHorizontally(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val press by animateFloatAsState(if (isTyping) 1f else 0f, motion.defaultSpatialSpec(), label = "xgramSend")
        Box(
          Modifier.from(
            if (!hasHint) if (isTyping) 0 else R.id.btn_xgramInputButton else if (isTyping) R.id.btn_xgramEnterToSend else R.id.btn_xgramTapToRecord,
            RoundedCornerShape((24f - 8f * press).dp), if (hasHint || isTyping) null else XgramSettings.INPUT_BUTTON_VOICE
          )
            .size(height.coerceAtMost(56.dp)).background(scheme.primary),
          contentAlignment = Alignment.Center
        ) {
          AnimatedContent(
            isTyping, label = "xgramSendIcon", contentAlignment = Alignment.Center,
            transitionSpec = { scaleIn(motion.defaultSpatialSpec(), initialScale = .5f) + fadeIn(motion.fastEffectsSpec()) togetherWith scaleOut(motion.fastSpatialSpec(), targetScale = .5f) + fadeOut(motion.fastEffectsSpec()) }
          ) { typing ->
            settingsVersion()
            if (typing || !hasHint) {
              Icon(tgxIcon(if (typing) R.drawable.deproko_baseline_send_24 else R.drawable.baseline_mic_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(23.dp))
            } else {
              // How a recording starts
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(tgxIcon(R.drawable.baseline_mic_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
                Text(s(if (settings.tapToRecord()) R.string.XgramPreviewTap else R.string.XgramPreviewHold), style = MaterialTheme.typography.labelSmall, color = scheme.onPrimary, maxLines = 1)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BoxButton(isShown: Boolean, @DrawableRes icon: Int, id: Int, key: String?) {
  val motion = MaterialTheme.motionScheme
  AnimatedVisibility(
    isShown, enter = expandHorizontally(motion.defaultSpatialSpec()) + scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
    exit = shrinkHorizontally(motion.fastSpatialSpec()) + scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
  ) {
    Box(Modifier.from(id, CircleShape, key).size(31.dp), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
    }
  }
}

/** The keyboard's last row: what its Enter key does. */
@Composable
private fun Keyboard() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val isSending = XgramKeyboard.typedEnterSends(LocalXgramHost.current.activity)
  Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Key("?123", 52.dp)
    Key(",", 32.dp)
    Box(Modifier.weight(1f).height(34.dp).background(scheme.surfaceContainerHighest, RoundedCornerShape(10.dp)))
    Key(".", 32.dp)
    Box(Modifier.from(R.id.btn_xgramEnterToSend, CircleShape).size(58.dp, 34.dp).background(if (isSending) scheme.primary else scheme.tertiaryContainer), contentAlignment = Alignment.Center) {
      Icon(
        tgxIcon(if (isSending) R.drawable.deproko_baseline_send_24 else R.drawable.xgram_keyboard_return_24), contentDescription = null,
        tint = if (isSending) scheme.onPrimary else scheme.onTertiaryContainer, modifier = Modifier.size(19.dp)
      )
    }
  }
}

@Composable
private fun Key(text: String, width: Dp) {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.width(width).height(34.dp).background(scheme.surfaceContainerHighest, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
  }
}
