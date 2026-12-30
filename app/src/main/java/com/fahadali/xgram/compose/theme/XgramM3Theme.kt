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

package com.fahadali.xgram.compose.theme

import android.os.Build
import android.view.View
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramColorSource
import com.fahadali.xgram.appearance.XgramExpressive
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.unsorted.Settings

/**
 * Material 3 Expressive theme of XGram's Compose pages: the wallpaper (dynamic) colors, dark or light as Telegram X's
 * theme is (Theme.isDark: auto night mode and the user's choice, not the system setting), expressive motion, the
 * default type scale in the app font ([XgramFontFamilies]) and the default shapes. [themeVersion] changes after a
 * wallpaper or palette change, so the colors are read again.
 * With Pure black on ([XgramAmoled]) the dark scheme's surfaces are black and near-black, as on the rest of the app.
 */
@Composable
fun XgramM3Theme(dark: Boolean, themeVersion: Int, content: @Composable () -> Unit) {
  val context = LocalContext.current
  // Read on every composition (cached, cheap); toggling it bumps themeVersion as well.
  val pureBlack = dark && XgramAmoled.isEnabled()
  // Colours > Custom: the picked colour and style (a change bumps themeVersion as well); null with the wallpaper's
  val custom = if (XgramColorSource.isOwn()) XgramColorSource.shownKey() else null
  val scheme = remember(dark, themeVersion, pureBlack, custom) {
    val base = if (custom != null) {
      // The scheme material-color-utilities makes from the picked colour, as the views draw with (XgramColorSource)
      xgramSeedColorScheme(XgramColorSource.currentComposeColors(dark))
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      // The dynamic schemes keep Compose's own default error colors; the views use the system's: two reds for the same thing
      fun role(index: Int) = Color(XgramExpressive.color(index))
      (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).copy(
        error = role(XgramExpressive.ERROR), onError = role(XgramExpressive.ON_ERROR),
        errorContainer = role(XgramExpressive.ERROR_CONTAINER), onErrorContainer = role(XgramExpressive.ON_ERROR_CONTAINER)
      )
    } else {
      if (dark) darkColorScheme() else lightColorScheme()
    }
    if (pureBlack) pureBlackScheme(base) else base
  }
  // Reduce motion: the standard springs, as the views' (XgramMotion.token)
  val still = com.fahadali.xgram.appearance.XgramMotion.reduce()
  val motion = remember(still) { if (still) MotionScheme.standard() else MotionScheme.expressive() }
  // The default type scale in the app font (XgramFonts, read once per process: a change restarts the app)
  val mixed = Settings.instance().languagePackInfo.isRtl && !Lang.rtl()
  val typography = remember(mixed) { XgramFontFamilies.typography(mixed) }
  val shapes = remember { Shapes() }
  // Compose's own haptics (text selection handles, Material components) follow Haptic feedback too
  val platformHaptics = LocalHapticFeedback.current
  val haptics = remember(platformHaptics) { XgramGatedHapticFeedback(platformHaptics) }
  CompositionLocalProvider(LocalHapticFeedback provides haptics, LocalDensity provides densityAfterReturn()) {
    MaterialExpressiveTheme(
      colorScheme = scheme,
      motionScheme = motion,
      shapes = shapes,
      typography = typography,
      content = content
    )
  }
}

/** How long a page takes to come to rest after it is on the screen again: the page is composed once more then, not on its way in. */
private const val RETURN_MS = 450L

/**
 * The density, the same but not equal to the one before each time this view has been out of the window and is back. A page
 * under another one is out of the window and keeps its composition. Compose forgets then which state its layers read
 * (OwnerSnapshotObserver.stopObserving), and on the way back measures and draws the page again but doesn't ask the layers:
 * everything in a graphicsLayer { } block stood still from then on (squeezes, fading titles, the icons of the guide). A layer
 * is asked again when its density changes (NodeCoordinator.updateLayerBlock), Compose 1.14.
 */
@Composable
private fun densityAfterReturn(): Density {
  val base = LocalDensity.current
  val view = LocalView.current
  var returns by remember { mutableIntStateOf(0) }
  DisposableEffect(view) {
    var wasAway = false
    val settled = Runnable { returns++ }
    val listener = object : View.OnAttachStateChangeListener {
      override fun onViewAttachedToWindow(v: View) {
        if (wasAway) {
          wasAway = false
          v.postDelayed(settled, RETURN_MS)
        }
      }

      override fun onViewDetachedFromWindow(v: View) {
        wasAway = true
        v.removeCallbacks(settled)
      }
    }
    view.addOnAttachStateChangeListener(listener)
    onDispose {
      view.removeOnAttachStateChangeListener(listener)
      view.removeCallbacks(settled)
    }
  }
  return remember(base, returns) { if (returns == 0) base else ReturnedDensity(base, returns) }
}

/** [base] in everything it does (font scaling too), but only equal to itself. */
private class ReturnedDensity(private val base: Density, private val count: Int) : Density by base {
  override fun equals(other: Any?): Boolean = other is ReturnedDensity && other.count == count && other.base == base

  override fun hashCode(): Int = base.hashCode() * 31 + count
}

/** The platform's haptics when Appearance › Haptic feedback is on ([XgramHaptics.enabled]); nothing when it's off. */
private class XgramGatedHapticFeedback(private val base: HapticFeedback) : HapticFeedback {
  override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
    if (XgramHaptics.enabled()) {
      base.performHapticFeedback(hapticFeedbackType)
    }
  }
}

/**
 * The dark scheme with Pure black, the same levels as the views ([XgramAmoled.pureBlack]): the page roles black
 * (background, surface, dim, lowest, low: sheets, and surfaceContainer: SettingsPage and its app bar, the navigation
 * bar), surfaceBright and surfaceContainerHigh the card step (settings rows, dialogs, the search bar) and
 * surfaceContainerHighest the chip step (switch tracks), tinted very slightly with their own Material You hue.
 * Content colors, outlines and the accent containers stay as they are. The surface tint is black too, so a component
 * with tonal elevation on a black container (black equals surface here) stays black instead of turning primary-grey.
 */
private fun pureBlackScheme(s: ColorScheme): ColorScheme {
  fun step(role: Int, c: Color) = Color(XgramAmoled.pureBlack(role, c.toArgb()))
  return s.copy(
    background = step(XgramExpressive.SURFACE, s.background),
    surface = step(XgramExpressive.SURFACE, s.surface),
    surfaceDim = step(XgramExpressive.SURFACE_DIM, s.surfaceDim),
    // For the views lowest is the chip step (a recessed chip in a bubble, see XgramAmoled); Compose has no such use,
    // and its components read lowest as the darkest page level: black.
    surfaceContainerLowest = step(XgramExpressive.SURFACE, s.surfaceContainerLowest),
    surfaceContainerLow = step(XgramExpressive.SURFACE_CONTAINER_LOW, s.surfaceContainerLow),
    surfaceContainer = step(XgramExpressive.SURFACE_CONTAINER, s.surfaceContainer),
    surfaceContainerHigh = step(XgramExpressive.SURFACE_CONTAINER_HIGH, s.surfaceContainerHigh),
    surfaceContainerHighest = step(XgramExpressive.SURFACE_CONTAINER_HIGHEST, s.surfaceContainerHighest),
    surfaceBright = step(XgramExpressive.SURFACE_BRIGHT, s.surfaceBright),
    surfaceTint = step(XgramExpressive.SURFACE, s.surface) // black, or Night blue's page
  )
}
