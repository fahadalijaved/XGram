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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.appearance.XgramComposeSettingsIcons
import com.fahadali.xgram.appearance.XgramM3Colors
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.theme.LocalClassic
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import kotlin.math.roundToInt

// Strings, icons and small parts shared by every page.

/** A string from Telegram X's language pack (never stringResource). Plain function: usable in page builders. */
fun s(@StringRes id: Int, vararg args: Any): String =
  if (args.isEmpty()) Lang.getString(id) else Lang.getString(id, *args)

/** [s] that recomposes when the language pack changes. */
@Composable
fun str(@StringRes id: Int, vararg args: Any): String {
  LocalXgramHost.current.langVersion
  return s(id, *args)
}

/**
 * A Telegram X drawable through the user's icon pack. With the Classic pack every icon of a page is from the XGram Line
 * family (outlined at rest), so rows never mix filled Telegram X icons with outlined ones.
 */
@Composable
fun tgxIcon(@DrawableRes id: Int): Painter = painterResource(XgramComposeSettingsIcons.map(id))

/** The arrow of a page's back button; right to left it points to the right. */
@Composable
fun BackArrow(description: String, tint: Color = LocalContentColor.current) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  Icon(tgxIcon(R.drawable.baseline_arrow_back_24), contentDescription = description, modifier = if (isRtl) Modifier.scale(-1f, 1f) else Modifier, tint = tint)
}

/**
 * Keeps Telegram X's swipe-back from starting on this element (sliders, drag handles, horizontal scrollers). The
 * element registers with the page's controller while it is attached; its bounds in the window are worked out only when
 * a swipe could start, never while the page scrolls.
 */
fun Modifier.xgramNoSwipeBack(): Modifier = this then NoSwipeBackElement

private data object NoSwipeBackElement : ModifierNodeElement<NoSwipeBackNode>() {
  override fun create(): NoSwipeBackNode = NoSwipeBackNode()

  override fun update(node: NoSwipeBackNode) = Unit
}

private class NoSwipeBackNode : Modifier.Node(), CompositionLocalConsumerModifierNode, LayoutAwareModifierNode {
  private var host: XgramComposeHost? = null
  // Placing only keeps the coordinates (the same object every frame); nothing is measured or allocated then.
  private var coordinates: LayoutCoordinates? = null

  override fun onAttach() {
    val h = currentValueOf(LocalXgramHost)
    host = h
    h.noSwipeBack(this, ::bounds)
  }

  override fun onDetach() {
    host?.noSwipeBack(this, null)
    host = null
    coordinates = null
  }

  override fun onPlaced(coordinates: LayoutCoordinates) {
    this.coordinates = coordinates
  }

  private fun bounds(): android.graphics.Rect? {
    val c = coordinates?.takeIf { it.isAttached } ?: return null
    val b = c.boundsInWindow()
    return android.graphics.Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
  }
}

/** Leading icon look: one in a 40dp tone circle (every row of a page, as the rows taken over from Telegram X), or a plain 24dp icon. */
enum class IconStyle { PLAIN, CIRCLE }

@Composable
fun RowIcon(@DrawableRes icon: Int, style: IconStyle = IconStyle.PLAIN, tint: Color = Color.Unspecified, enabled: Boolean = true, destructive: Boolean = false) {
  val classic = LocalClassic.current
  if (classic != null && style == IconStyle.CIRCLE) {
    val color = if (destructive) MaterialTheme.colorScheme.error else classic.icon
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = if (enabled) color else color.copy(alpha = color.alpha * .5f))
    }
  } else if (style == IconStyle.CIRCLE) {
    val cs = MaterialTheme.colorScheme
    val container = if (!enabled) cs.onSurface.copy(alpha = .12f) else if (destructive) cs.errorContainer else cs.primaryContainer
    val content = if (!enabled) cs.onSurface.copy(alpha = .38f) else if (destructive) cs.onErrorContainer else cs.onPrimaryContainer
    Box(Modifier.size(40.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = content)
    }
  } else {
    Icon(tgxIcon(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = if (tint.isSpecified) tint else LocalContentColor.current)
  }
}

/** The trailing switch of a row: the row is the toggle target, and with [onChange] the switch can be dragged too. */
@Composable
fun SettingsSwitch(checked: Boolean, enabled: Boolean = true, onChange: ((Boolean) -> Unit)? = null) {
  DraggableSwitch(checked, enabled, onChange) {
    Icon(
      tgxIcon(if (checked) R.drawable.baseline_check_24 else R.drawable.baseline_close_24),
      contentDescription = null,
      modifier = Modifier.size(SwitchDefaults.IconSize)
    )
  }
}

/**
 * Material 3's switch inside a row that is the toggle target itself. With [onChange] its handle follows the finger
 * (Material 3 1.6), and a tap on it is a tap on the row. For TalkBack and the keyboard only the row is there, and the
 * row stays as tall as it was: the 48dp target is the row's.
 */
@Composable
fun DraggableSwitch(checked: Boolean, enabled: Boolean, onChange: ((Boolean) -> Unit)?, thumbContent: @Composable () -> Unit) {
  if (isClassic) {
    ClassicSwitch(checked, enabled) // no drag: a tap on it is the row's
    return
  }
  val cs = MaterialTheme.colorScheme
  val colors = SwitchDefaults.colors(
    checkedIconColor = Color(XgramM3Colors.switchCheckColor(cs.onPrimaryContainer.toArgb(), cs.onPrimary.toArgb(), cs.primary.toArgb()))
  )
  if (onChange == null || !enabled) {
    Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = colors, thumbContent = thumbContent)
    return
  }
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Switch(
      checked = checked,
      onCheckedChange = onChange,
      modifier = Modifier.xgramNoSwipeBack().focusProperties { canFocus = false }.clearAndSetSemantics { },
      colors = colors,
      thumbContent = thumbContent
    )
  }
}

// Highlight: a row opened from search or a Telegram X shortcut pulses twice.

class XgramHighlight(val id: Int, val key: String?) {
  val progress = Animatable(0f)

  /** Without a key (a search result, a link) any row of that id: a row of tiles has a key of its own. */
  fun matches(id: Int, key: String?): Boolean = id != 0 && id == this.id && (this.key == null || key == this.key)
}

val LocalXgramHighlight = staticCompositionLocalOf<XgramHighlight?> { null }

/** Scrolls the page to the row with an id (and a key, for one of several) and pulses it: a tap on what that row changes in the page's picture. */
internal val LocalPointAt = staticCompositionLocalOf<(Int, String?) -> Unit> { { _, _ -> } }

/**
 * Colors of a settings row (Android 16 Settings): a card lighter than the page (surfaceBright on surfaceContainer),
 * pulsing to secondaryContainer while it is the highlighted row.
 */
@Composable
fun settingsRowColors(id: Int = 0, key: String? = null, container: Color = Color.Unspecified): ListItemColors {
  val cs = MaterialTheme.colorScheme
  val base = if (container.isSpecified) container else cs.surfaceBright
  val highlight = LocalXgramHighlight.current
  val p = if (highlight != null && highlight.matches(id, key)) highlight.progress.value else 0f
  val color = if (p > 0f) lerp(base, cs.secondaryContainer, p) else base
  if (isClassic) { // picked: as dark as the others, Material's own color for it is the grey of the themes' icons
    return ListItemDefaults.segmentedColors(
      containerColor = color, disabledContainerColor = color,
      selectedContentColor = MaterialTheme.colorScheme.onSurface, selectedSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
  return ListItemDefaults.segmentedColors(containerColor = color, disabledContainerColor = color)
}
