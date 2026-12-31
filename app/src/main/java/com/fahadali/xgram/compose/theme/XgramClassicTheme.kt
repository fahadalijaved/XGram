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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.thunderdog.challegram.theme.ColorId
import org.thunderdog.challegram.theme.Theme

/**
 * The classic design for what is drawn in Compose there too: the colors of the user's Telegram X theme, nearly square
 * corners and calm motion. Inside [XgramM3Theme], which has the font.
 */
@Composable
fun XgramClassicTheme(dark: Boolean, content: @Composable () -> Unit) {
  val scheme = remember(dark) { classicColors(dark) }
  val shapes = remember {
    val corner = RoundedCornerShape(4.dp)
    Shapes(extraSmall = corner, small = corner, medium = corner, large = corner, extraLarge = corner)
  }
  MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.standard(), shapes = shapes, typography = MaterialTheme.typography, content = content)
}

private fun classicColors(dark: Boolean): ColorScheme {
  fun of(id: Int) = Color(Theme.getColor(id))
  val filling = of(ColorId.filling)
  val text = of(ColorId.text)
  val light = of(ColorId.textLight)
  val accent = of(ColorId.textNeutral)
  return (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent, onPrimary = filling,
    // What stands in for a picture that isn't there
    secondaryContainer = of(ColorId.placeholder), onSecondaryContainer = of(ColorId.icon),
    background = filling, onBackground = text,
    surface = filling, onSurface = text, surfaceVariant = filling, onSurfaceVariant = light, surfaceTint = filling,
    surfaceBright = filling, surfaceDim = filling, surfaceContainerLowest = filling, surfaceContainerLow = filling,
    surfaceContainer = of(ColorId.overlayFilling), surfaceContainerHigh = filling, surfaceContainerHighest = filling,
    outline = light, outlineVariant = of(ColorId.separator),
    error = of(ColorId.textNegative), onError = filling
  )
}
