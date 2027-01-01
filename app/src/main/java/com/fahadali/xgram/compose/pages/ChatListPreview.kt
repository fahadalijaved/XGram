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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.chats.XgramChatListMode
import com.fahadali.xgram.chats.XgramFoldersPreview
import com.fahadali.xgram.chats.XgramHeaderButtonsController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.AvatarShape
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.layout.XgramListTitle
import com.fahadali.xgram.layout.XgramNavToolbar
import com.fahadali.xgram.xdrive.XDrive
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.unsorted.Settings

internal val CHAT_LIST_PREVIEW = 264.dp
internal val HEADER_BUTTONS_PREVIEW = 112.dp

/** A small chat list as Settings > Chat list makes it: its lines, stories, photos, statuses, communities, archive and buttons. */
@Composable
internal fun ChatListPreview() {
  val host = LocalXgramHost.current
  host.version // read: it follows every switch
  val settings = XgramSettings.instance()
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val tile = XgramChatListMode.tileOf(Settings.instance().chatListMode)
  val isBig = tile == XgramChatListMode.TILE_THREE_LINES && XgramChatListMode.isBigTextChecked()
  val rowHeight by animateDpAsState(
    when (tile) {
      XgramChatListMode.TILE_ONE_LINE -> 38.dp
      XgramChatListMode.TILE_TWO_LINES -> 52.dp
      else -> if (isBig) 76.dp else 68.dp
    }, motion.defaultSpatialSpec(), label = "xgramRow"
  )
  val hasBar = settings.bottomNav()
  val newChat = XgramSettingDeps.newChatButton()
  Picture(CHAT_LIST_PREVIEW, s(R.string.XgramChatListPreview)) {
    Column(Modifier.fillMaxSize()) {
      ListBar(R.id.btn_xgramHeaderButtons, hasKeys = false)
      // With the user's own name in the bar, the folder tabs at the top are in a row of their own under it
      val tabs = XgramFoldersPreview.tabs(host.tdlib)
      AnimatedVisibility(
        settings.listTitle() != XgramListTitle.CHATS && tabs.isNotEmpty() && (hasBar || host.tdlib.settings().displayFoldersAtTop()),
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) {
        Row(Modifier.fillMaxWidth().from(R.id.btn_xgramListTitle).height(34.dp).horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp, if (settings.folderTabsCentered()) Alignment.CenterHorizontally else Alignment.Start), verticalAlignment = Alignment.CenterVertically) {
          tabs.take(8).forEachIndexed { i, tab -> FolderTab(tab, isFirst = i == 0, isLast = i == tabs.size - 1, isButton = settings.folderTabButtons()) }
        }
      }
      AnimatedVisibility(
        !host.tdlib.settings().needHideArchive(),
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) {
        Row(
          Modifier.fillMaxWidth().from(R.id.btn_xgramArchiveMode).height(38.dp).padding(horizontal = 14.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(tgxIcon(R.drawable.baseline_archive_24), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
          Text(s(R.string.ArchiveTitle), style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
      }
      Chat(
        1, tile, isBig, rowHeight, s(R.string.XgramTextIconsName1), s(R.string.XgramPreviewCaption), "9:41",
        hasStory = settings.showStories(), hasPhoto = settings.chatListThumbs(), hasStatus = !settings.hideListEmojiStatus(), unread = 2, hasLine = settings.listLines()
      )
      val isMerged = settings.mergeCommunities()
      Chat(
        3, tile, isBig, rowHeight, if (isMerged) s(R.string.XgramPreviewCommunity) else s(R.string.XgramPreviewCommunityOne),
        s(if (isMerged) R.string.XgramPreviewCommunityChats else R.string.XgramPreviewCommunityText), "8:05", isCommunity = isMerged, id = R.id.btn_xgramMergeCommunities,
        unread = if (settings.forumTopicCount()) 3 else 48, badgeId = R.id.btn_xgramForumTopicCount, hasLine = settings.listLines() // a group with topics: 48 messages in 3 of them
      )
      // Merged, the community's second chat is in the row above, and the next chat takes its place
      Chat(
        4, tile, isBig, rowHeight, s(if (isMerged) R.string.XgramPreviewOther else R.string.XgramPreviewCommunityTwo), s(R.string.XgramMenusBarsText1), "7:20",
        id = if (isMerged) R.id.btn_xgramChatListView else R.id.btn_xgramMergeCommunities, hasLine = settings.listLines()
      )
      Chat(5, tile, isBig, rowHeight, s(R.string.XgramTextIconsName2), s(R.string.XgramTextIconsText2), "7:02")
    }
    Bottom(hasBar, newChat)
  }
}

/** Only the bar, with a chat under it, for the page of its buttons. */
@Composable
internal fun HeaderButtonsPreview() {
  settingsVersion()
  Picture(HEADER_BUTTONS_PREVIEW, s(R.string.XgramChatListPreview)) {
    Column(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
      ListBar(R.id.btn_xgramHeaderButton, hasKeys = true)
      Chat(1, XgramChatListMode.TILE_TWO_LINES, false, 56.dp, s(R.string.XgramTextIconsName1), s(R.string.XgramTextIconsText1), "9:41", unread = 2, id = 0)
    }
  }
}

/** The chat list's bar: the side menu, the title and the buttons that are shown, each from the setting [id]. */
@Composable
private fun ListBar(id: Int, hasKeys: Boolean) {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  Row(Modifier.fillMaxWidth().height(46.dp).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    HeaderIcon(R.drawable.xgram_menu_24, if (hasKeys) 0 else R.id.btn_xgramSideMenu) // the buttons' page has no row for it
    val title = XgramListTitle.get(LocalXgramHost.current.tdlib).toString()
    AnimatedContent(
      title, Modifier.padding(start = 6.dp).weight(1f).from(if (hasKeys) 0 else R.id.btn_xgramListTitle),
      transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }, contentAlignment = Alignment.CenterStart, label = "xgramListTitle"
    ) { shown ->
      Text(shown, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    XgramHeaderButtonsController.KEYS.forEachIndexed { i, key ->
      AnimatedVisibility(
        XgramHeaderButtonsController.isShown(key), enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
      ) { HeaderIcon(XgramHeaderButtonsController.ICONS[i], id, if (hasKeys) key else null) }
    }
  }
}

@Composable
private fun FolderTab(tab: XgramFoldersPreview.Tab, isFirst: Boolean, isLast: Boolean, isButton: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val back = if (tab.isOpen) (if (isButton) scheme.primary else scheme.secondaryContainer) else if (isButton) scheme.surfaceContainerHighest else Color.Transparent
  val color = if (!tab.isOpen) scheme.onSurfaceVariant else if (isButton) scheme.onPrimary else scheme.onSecondaryContainer
  val start = if (!isButton || tab.isOpen || isFirst) 13.dp else 6.dp
  val end = if (!isButton || tab.isOpen || isLast) 13.dp else 6.dp
  val hasName = tab.name.isNotEmpty()
  Row(
    Modifier.height(26.dp).background(back, RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)).padding(horizontal = if (hasName) 12.dp else 9.dp),
    horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
  ) {
    val emoji = tab.emoji
    if (tab.showsIcon && emoji != null) {
      Text(emoji, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    } else if (tab.showsIcon) {
      Icon(tgxIcon(tab.icon), contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    }
    if (hasName) {
      Text(tab.name, Modifier.widthIn(max = 100.dp), style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun HeaderIcon(@DrawableRes icon: Int, id: Int, key: String? = null) {
  Box(Modifier.from(id, CircleShape, key).size(32.dp), contentAlignment = Alignment.Center) {
    Icon(tgxIcon(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
  }
}

@Composable
private fun Chat(
  number: Int, tile: Int, isBig: Boolean, height: Dp, name: String, text: String, time: String,
  hasStory: Boolean = false, hasPhoto: Boolean = false, hasStatus: Boolean = false, isCommunity: Boolean = false, unread: Int = 0, id: Int = R.id.btn_xgramChatListView, badgeId: Int = 0,
  hasLine: Boolean = false
) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  settingsVersion()
  val isOneLine = tile == XgramChatListMode.TILE_ONE_LINE
  val avatar by animateDpAsState(if (isOneLine) 26.dp else if (tile == XgramChatListMode.TILE_TWO_LINES) 40.dp else 48.dp, motion.defaultSpatialSpec(), label = "xgramAvatar")
  val ring by animateFloatAsState(if (hasStory) 1f else 0f, motion.defaultSpatialSpec(), label = "xgramRing")
  val container = if (number % 2 == 1) scheme.primaryContainer else scheme.tertiaryContainer
  val content = if (number % 2 == 1) scheme.onPrimaryContainer else scheme.onTertiaryContainer
  // From where the text starts, as in the list
  val line by animateFloatAsState(if (hasLine) 1f else 0f, motion.defaultEffectsSpec(), label = "xgramLine")
  val lineColor = scheme.outlineVariant
  Row(
    Modifier.fillMaxWidth().drawBehind {
      if (line > 0f) {
        val from = (14.dp + avatar + 12.dp).toPx()
        val to = size.width - 14.dp.toPx()
        val y = size.height - .5.dp.toPx()
        val isRtl = layoutDirection == LayoutDirection.Rtl
        drawLine(lineColor, Offset(if (isRtl) size.width - from else from, y), Offset(if (isRtl) size.width - to else to, y), 1.dp.toPx(), alpha = line.coerceIn(0f, 1f))
      }
    }.from(id).height(height).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(Modifier.size(avatar).from(if (number == 1 && id != 0) R.id.btn_xgramShowStories else id, CircleShape), contentAlignment = Alignment.Center) {
      if (ring > 0f) {
        Box(Modifier.fillMaxSize().border(2.dp * ring.coerceIn(0f, 1f), Brush.linearGradient(listOf(scheme.primary, scheme.tertiary)), CircleShape))
      }
      if (isCommunity) {
        // The community's chats behind one photo
        Box(Modifier.fillMaxSize().padding(start = 8.dp, top = 8.dp)) { AvatarShape(number + 1, XgramSettings.instance().avatarCorners(), scheme.secondaryContainer) }
      }
      Box(Modifier.fillMaxSize().padding(4.dp * ring.coerceIn(0f, 1f)).padding(end = if (isCommunity) 6.dp else 0.dp, bottom = if (isCommunity) 6.dp else 0.dp), contentAlignment = Alignment.Center) {
        AvatarShape(number, XgramSettings.instance().avatarCorners(), container)
        Text(name.take(1), style = if (isOneLine) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium, color = content, maxLines = 1)
      }
    }
    val nameStyle = MaterialTheme.typography.titleSmall
    val textStyle = if (isBig) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium
    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(name, style = nameStyle, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        AnimatedVisibility(hasStatus, enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
          Box(Modifier.from(R.id.btn_xgramHideListEmojiStatus, CircleShape).size(18.dp), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(R.drawable.baseline_premium_star_24), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
          }
        }
      }
      // One line has room for the name only
      if (!isOneLine) {
        Preview(text, hasPhoto, textStyle, Modifier.fillMaxWidth(), if (tile == XgramChatListMode.TILE_THREE_LINES) 2 else 1)
      }
    }
    Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (unread > 0 && isOneLine) Badge(unread, badgeId)
        Text(time, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
      }
      if (unread > 0 && !isOneLine) Badge(unread, badgeId)
    }
  }
}

@Composable
private fun Badge(count: Int, id: Int) {
  val scheme = MaterialTheme.colorScheme
  Box(
    (if (id != 0) Modifier.from(id, CircleShape) else Modifier)
      .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).height(18.dp).widthIn(min = 18.dp).background(scheme.primary, CircleShape).padding(horizontal = 5.dp),
    contentAlignment = Alignment.Center
  ) {
    Text("$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = scheme.onPrimary, maxLines = 1)
  }
}

/** The last message, with its small photo when Photo previews is on. */
@Composable
private fun Preview(text: String, hasPhoto: Boolean, style: androidx.compose.ui.text.TextStyle, modifier: Modifier, lines: Int = 1) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  Row(modifier.animateContentSize(motion.defaultSpatialSpec()), verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically) {
    AnimatedVisibility(hasPhoto, enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
      Box(
        Modifier.padding(end = 6.dp).from(R.id.btn_xgramChatListThumbs, RoundedCornerShape(5.dp)).size(20.dp).background(Brush.linearGradient(listOf(scheme.tertiary, scheme.primary))),
        contentAlignment = Alignment.Center
      ) { Icon(tgxIcon(R.drawable.baseline_image_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(13.dp)) }
    }
    Text(text, style = style, color = scheme.onSurfaceVariant, maxLines = lines, overflow = TextOverflow.Ellipsis)
  }
}

@DrawableRes
private fun tabIcon(key: String): Int = when (key) {
  "calls" -> R.drawable.baseline_call_24
  "contacts" -> R.drawable.baseline_perm_contact_calendar_24
  "saved" -> XDrive.icon(R.drawable.baseline_bookmark_24)
  "settings" -> R.drawable.baseline_settings_24
  "profile" -> R.drawable.baseline_person_24
  "activity" -> R.drawable.outline_notifications_24
  "feed" -> R.drawable.baseline_article_24
  else -> R.drawable.baseline_chat_bubble_24
}

/** The navigation bar and the New chat button, where they are set to be. */
@Composable
private fun BoxScope.Bottom(hasBar: Boolean, newChat: Int) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val barShown = scaleIn(motion.defaultSpatialSpec(), initialScale = .8f) + fadeIn(motion.fastEffectsSpec())
  val barGone = scaleOut(motion.fastSpatialSpec(), targetScale = .8f) + fadeOut(motion.fastEffectsSpec())
  AnimatedVisibility(
    newChat == XgramSettingDeps.NEW_CHAT_SIDE, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = if (hasBar) 60.dp else 12.dp),
    enter = barShown, exit = barGone
  ) { NewChat(RoundedCornerShape(14.dp)) }
  // Search at the bar's left or right end, whatever the direction (Navigation bar > Search button)
  val search = if (hasBar) XgramSettings.instance().navSearch() else XgramSettings.NAV_SEARCH_OFF
  val searchFirst = if (Lang.rtl()) XgramSettings.NAV_SEARCH_RIGHT else XgramSettings.NAV_SEARCH_LEFT
  Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    AnimatedVisibility(search == searchFirst, enter = barShown, exit = barGone) { SearchButton() }
    AnimatedVisibility(hasBar, enter = barShown, exit = barGone) {
      Row(
        Modifier.from(R.id.btn_xgramBottomNav, CircleShape).background(scheme.surfaceContainerHigh).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
      ) {
        XgramNavToolbar.tabKeys().forEachIndexed { i, key ->
          Box(Modifier.size(if (i == 0) 54.dp else 40.dp, 32.dp).background(if (i == 0) scheme.secondaryContainer else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(tabIcon(key)), contentDescription = null, tint = if (i == 0) scheme.onSecondaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
          }
        }
      }
    }
    AnimatedVisibility(search != XgramSettings.NAV_SEARCH_OFF && search != searchFirst, enter = barShown, exit = barGone) { SearchButton() }
    AnimatedVisibility(newChat == XgramSettingDeps.NEW_CHAT_WITH_BAR, enter = barShown, exit = barGone) { NewChat(CircleShape) }
  }
}

@Composable
private fun SearchButton() {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.from(R.id.btn_xgramBottomNav, CircleShape).size(40.dp).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
    Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
  }
}

@Composable
private fun NewChat(shape: androidx.compose.ui.graphics.Shape) {
  val scheme = MaterialTheme.colorScheme
  Box(Modifier.from(R.id.btn_xgramHideFab, shape).size(40.dp).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
    Icon(tgxIcon(R.drawable.baseline_edit_24), contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
  }
}
