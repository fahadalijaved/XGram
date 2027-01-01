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
package com.fahadali.xgram.compose.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import android.view.View
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.layout.XgramSlideMenu

/** The color of a menu's card, the one the app's other menus have: on the black theme it is a step above the page, not black. */
internal val menuContainerColor: Color
  @Composable @ReadOnlyComposable get() {
    MaterialTheme.colorScheme // read again when the theme changes
    if (isClassic) return Color(org.thunderdog.challegram.theme.Theme.getColor(org.thunderdog.challegram.theme.ColorId.overlayFilling))
    return Color(XgramExpressive.color(XgramAmoled.floatingRole(XgramExpressive.SURFACE_CONTAINER)))
  }

/**
 * Hold and slide for a Compose menu, as every other menu has it ([XgramSlideMenu]): the finger whose long press opened the
 * menu goes on to a row, which lights up, and letting go there picks it. Call [onOpened] from the long press, [onClosed]
 * when the menu goes, and give each item a [row]'s modifier and interactions.
 */
internal class SlideMenuRows : XgramSlideMenu.Rows {
  internal class Row {
    val interactions = MutableInteractionSource()
    internal var coordinates: LayoutCoordinates? = null
    internal var view: View? = null
    internal var onClick: () -> Unit = {}
    val modifier: Modifier = Modifier.onGloballyPositioned { coordinates = it }
  }

  private val rows = ArrayList<Row>()
  private var isMenuOpen = false
  private var marked: Row? = null
  private var press: PressInteraction.Press? = null

  fun onOpened() {
    isMenuOpen = true
    XgramSlideMenu.onMenuOpened(this)
  }

  fun onClosed() {
    isMenuOpen = false
  }

  /** An item of the menu that does [onClick]. */
  @Composable
  fun row(onClick: () -> Unit): Row {
    val row = remember(this) { Row() }
    val view = LocalView.current
    SideEffect {
      row.onClick = onClick
      row.view = view
    }
    DisposableEffect(this, row) {
      rows.add(row)
      onDispose { rows.remove(row) }
    }
    return row
  }

  override fun isOpen(): Boolean = isMenuOpen

  override fun rowAt(rawX: Float, rawY: Float): Any? = rows.firstOrNull { row ->
    val place = row.coordinates?.takeIf { it.isAttached }
    if (place != null) {
      val at = place.positionOnScreen()
      rawX >= at.x && rawX < at.x + place.size.width && rawY >= at.y && rawY < at.y + place.size.height
    } else {
      false
    }
  }

  override fun mark(row: Any?, rawX: Float, rawY: Float) {
    press?.let { marked?.interactions?.tryEmit(PressInteraction.Cancel(it)) }
    press = null
    marked = row as Row?
    val place = marked?.coordinates?.takeIf { it.isAttached } ?: return
    // The ripple starts under the finger
    press = PressInteraction.Press(Offset(rawX, rawY) - place.positionOnScreen()).also { marked?.interactions?.tryEmit(it) }
    marked?.view?.let { XgramHaptics.segmentTick(it) }
  }

  override fun pick(row: Any) = (row as Row).onClick()
}
