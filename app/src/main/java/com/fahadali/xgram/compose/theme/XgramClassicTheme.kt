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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.fahadali.xgram.compose.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.appearance.XgramExpressive
import org.thunderdog.challegram.theme.ColorId
import org.thunderdog.challegram.theme.Theme

/** The colors of Telegram X's own parts that Material has no role for, and [scheme], the page's. */
internal class ClassicColors(val scheme: ColorScheme, val bar: ColorScheme) {
  private fun of(id: Int) = Color(Theme.getColor(id))
  val header = of(ColorId.headerBackground)
  val headerIcon = of(ColorId.headerIcon)
  val tab = of(ColorId.headerTabActive)
  val tabText = of(ColorId.headerTabActiveText)
  val tabTextInactive = of(ColorId.headerTabInactiveText)
  val icon = of(ColorId.icon)
  val button = of(ColorId.circleButtonRegular)
  val buttonIcon = of(ColorId.circleButtonRegularIcon)
  val send = of(ColorId.chatSendButton)
  val switchOn = of(ColorId.togglerActive)
  val switchOnTrack = of(ColorId.togglerActiveBackground)
  val switchOff = of(ColorId.togglerInactive)
  val switchOffTrack = of(ColorId.togglerInactiveBackground)
}

/** Null in Expressive; the shared parts of the pages (compose.ui) look here for which design they are drawn in. */
internal val LocalClassic = staticCompositionLocalOf<ClassicColors?> { null }

/** [content] in the design the app is in: as it is in Expressive, in [XgramClassicTheme] otherwise. */
@Composable
internal fun XgramDesign(dark: Boolean, themeVersion: Int, content: @Composable () -> Unit) {
  if (XgramExpressive.isEnabled()) content() else XgramClassicTheme(dark, themeVersion, content)
}

private val Corner = RoundedCornerShape(4.dp)

/** Telegram X's nearly square corners. */
internal val ClassicShapes = Shapes(
  extraSmall = Corner, small = Corner, medium = Corner, large = Corner, extraLarge = Corner,
  largeIncreased = Corner, extraLargeIncreased = Corner, extraExtraLarge = Corner
)

/**
 * The classic design for what is drawn in Compose there too: the colors of the user's Telegram X theme, nearly square
 * corners and calm motion. Inside [XgramM3Theme], which has the font. [themeVersion]: another theme reads the colors again.
 */
@Composable
internal fun XgramClassicTheme(dark: Boolean, themeVersion: Int = 0, content: @Composable () -> Unit) {
  val colors = remember(dark, themeVersion) {
    val scheme = classicColors(dark)
    ClassicColors(scheme, barColors(scheme))
  }
  CompositionLocalProvider(LocalClassic provides colors) {
    val fonts = MaterialTheme.typography
    val typography = remember(fonts) { fonts.copy(headlineSmall = fonts.headlineSmall.copy(fontSize = 20.sp, lineHeight = 26.sp)) } // a window's title
    MaterialExpressiveTheme(colorScheme = colors.scheme, motionScheme = MotionScheme.standard(), shapes = ClassicShapes, typography = typography, content = content)
  }
}

private fun classicColors(dark: Boolean): ColorScheme {
  fun of(id: Int) = Color(Theme.getColor(id))
  val filling = of(ColorId.filling)
  val text = of(ColorId.text)
  val light = of(ColorId.textLight)
  val accent = of(ColorId.textNeutral)
  // What stands in for a picture that isn't there, and every tinted box: see-through in the themes, and here it lies on others
  val box = of(ColorId.placeholder).compositeOver(filling)
  // What is picked, or under the finger while something is dragged
  val picked = accent.copy(alpha = accent.alpha * .18f).compositeOver(filling)
  val negative = of(ColorId.textNegative)
  return (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent, onPrimary = filling, primaryContainer = picked, onPrimaryContainer = text, inversePrimary = of(ColorId.tooltip_textLink),
    secondary = accent, onSecondary = filling, secondaryContainer = picked, onSecondaryContainer = of(ColorId.icon),
    tertiary = accent, onTertiary = filling, tertiaryContainer = box, onTertiaryContainer = text,
    background = filling, onBackground = text,
    surface = filling, onSurface = text, surfaceVariant = filling, onSurfaceVariant = light, surfaceTint = filling,
    // A page is the themes' grey with white rows on it, as Telegram X's settings; boxes on a row are a shade off it
    surfaceBright = filling, surfaceDim = filling, surfaceContainerLowest = filling, surfaceContainerLow = filling,
    surfaceContainer = of(ColorId.background), surfaceContainerHigh = filling, surfaceContainerHighest = box,
    inverseSurface = of(ColorId.tooltip).copy(alpha = 1f), inverseOnSurface = of(ColorId.tooltip_text),
    outline = light, outlineVariant = of(ColorId.separator),
    error = negative, onError = filling, errorContainer = box, onErrorContainer = negative
  )
}

/** The same roles on Telegram X's header. */
private fun barColors(page: ColorScheme): ColorScheme {
  val header = Color(Theme.getColor(ColorId.headerBackground))
  val text = Color(Theme.getColor(ColorId.headerText))
  val subtitle = text.copy(alpha = text.alpha * Theme.getSubtitleAlpha())
  return page.copy(
    primary = text, onPrimary = header, secondaryContainer = Color.Transparent, onSecondaryContainer = text,
    background = header, onBackground = text, surface = header, onSurface = text, onSurfaceVariant = subtitle,
    surfaceContainer = header, surfaceContainerHigh = Color.Transparent, surfaceContainerHighest = Color.Transparent
  )
}
