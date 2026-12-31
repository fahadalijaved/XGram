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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramDrawerItemsController
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFestive
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.AvatarShape
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsVersion
import com.fahadali.xgram.compose.ui.tgxIcon
import org.thunderdog.challegram.R

internal val SIDE_MENU_PREVIEW = 268.dp

/** The status bar in the picture. */
private val STATUS_BAR = 22.dp

private class MenuItem(val key: String, val name: String, val isSwitch: Boolean)

private fun menuItems(keys: Array<String>, names: IntArray, isSwitch: Boolean): List<MenuItem> =
  XgramReorder.ordered(XgramReorder.DRAWER, keys)
    .filter { XgramDrawerItemsController.isAvailable(it) && XgramDrawerItemsController.showsNow(it) && (it != XgramDrawerItemsController.KEY_GHOST || !XgramDrawerItemsController.ghostAtTop()) && (it == XgramDrawerItemsController.KEY_SETTINGS || !XgramSettings.instance().drawerItemHidden(it)) }
    .map { MenuItem(it, s(names[keys.indexOf(it)]), isSwitch) }

/** Whether a switch of the side menu is on now. */
private fun isOn(key: String, isDark: Boolean): Boolean = when (key) {
  "night" -> isDark
  XgramDrawerItemsController.KEY_EXPRESSIVE -> XgramExpressive.isEnabled()
  XgramDrawerItemsController.KEY_FROSTED -> XgramSettings.instance().frostedBars()
  XgramDrawerItemsController.KEY_HOLIDAY -> XgramFestive.anyOn()
  else -> XgramSettings.instance().isAnyGhostEnabled()
}

/** The side menu over a chat list: what it shows, in its order. It moves to what was just changed. */
@Composable
internal fun SideMenuPreview() {
  settingsVersion()
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val all = menuItems(XgramDrawerItemsController.KEYS, XgramDrawerItemsController.NAMES, false) + menuItems(XgramDrawerItemsController.TOGGLE_KEYS, XgramDrawerItemsController.TOGGLE_NAMES, true)
  val keys = all.map { it.key }
  val list = rememberLazyListState()
  val isDark = LocalXgramHost.current.isDark
  val seen = remember { arrayOf(keys) }
  LaunchedEffect(keys) {
    val before = seen[0]
    seen[0] = keys
    val changed = keys.indices.firstOrNull { keys[it] != before.getOrNull(it) } ?: if (keys.size < before.size) keys.size else return@LaunchedEffect
    list.animateScrollToItem((changed - 2).coerceIn(0, (keys.size - 1).coerceAtLeast(0)))
  }
  // Below the status bar, or up behind it
  val isBelow = XgramSettings.instance().drawerBelowStatusBar()
  val menuTop by animateDpAsState(if (isBelow) STATUS_BAR else 0.dp, motion.defaultSpatialSpec(), label = "xgramMenuTop")
  Picture(SIDE_MENU_PREVIEW, s(R.string.XgramSideMenuPreview)) {
    // The chat list behind it
    Column(Modifier.fillMaxSize().background(scheme.surfaceContainerHighest).padding(top = STATUS_BAR + 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
      repeat(7) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
          Column(verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.End) {
            Box(Modifier.size(26.dp, 6.dp).background(scheme.outlineVariant, CircleShape))
            Box(Modifier.size((44 - it % 4 * 7).dp, 6.dp).background(scheme.outlineVariant.copy(alpha = .6f), CircleShape))
          }
        }
      }
    }
    val shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
    Column(Modifier.padding(top = menuTop.coerceAtLeast(0.dp)).fillMaxHeight().fillMaxWidth(.72f).from(R.id.btn_xgramDrawerBelowStatus, shape).clip(shape).background(scheme.surfaceContainerLow)) {
      Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp + (STATUS_BAR - menuTop).coerceAtLeast(0.dp), end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
          AvatarShape(1, XgramSettings.instance().avatarCorners(), scheme.primaryContainer)
          Icon(tgxIcon(R.drawable.baseline_person_24), contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
        }
        Text(s(R.string.XgramPreviewYou), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        AnimatedVisibility(
          XgramDrawerItemsController.ghostAtTop(),
          enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
          exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
        ) {
          // As the real one: round and quiet while ghost mode is off, the primary color and squarer while it is on
          val isOn = XgramSettings.instance().isAnyGhostEnabled()
          Box(Modifier.size(32.dp).from(R.id.btn_xgramDrawerItem, if (isOn) RoundedCornerShape(10.dp) else CircleShape, XgramDrawerItemsController.KEY_GHOST).background(if (isOn) scheme.primary else scheme.surfaceContainer), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(XgramDrawerItemsController.iconOf(XgramDrawerItemsController.KEY_GHOST)), contentDescription = null, tint = if (isOn) scheme.onPrimary else scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
          }
        }
      }
      LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, userScrollEnabled = false) {
        items(all, key = { it.key }) { item ->
          Row(
            Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec()).fillMaxWidth().from(R.id.btn_xgramDrawerItem, CircleShape, item.key).height(34.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Icon(tgxIcon(XgramDrawerItemsController.iconOf(item.key)), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            Text(item.name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (item.isSwitch) {
              val isOn = isOn(item.key, isDark)
              Box(Modifier.size(24.dp, 14.dp).background(if (isOn) scheme.primary else scheme.surfaceContainerHighest, CircleShape).padding(3.dp), contentAlignment = if (isOn) Alignment.CenterEnd else Alignment.CenterStart) {
                Box(Modifier.size(8.dp).background(if (isOn) scheme.onPrimary else scheme.outline, CircleShape))
              }
            }
          }
        }
      }
    }
    Row(Modifier.fillMaxWidth().height(STATUS_BAR).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("12:30", style = MaterialTheme.typography.labelSmall, color = scheme.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
      Box(Modifier.size(18.dp, 9.dp).border(1.dp, scheme.onSurface, RoundedCornerShape(3.dp)).padding(2.dp)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(.7f).background(scheme.onSurface, RoundedCornerShape(1.dp)))
      }
    }
  }
}
