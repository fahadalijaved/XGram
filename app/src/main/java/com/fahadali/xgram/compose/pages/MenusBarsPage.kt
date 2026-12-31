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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramUi
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramFrost
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.Lake
import com.fahadali.xgram.compose.ui.PageScope
import com.fahadali.xgram.compose.ui.Picture
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.from
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import kotlin.math.roundToInt
import org.thunderdog.challegram.R

/**
 * Appearance > Menus and bars: how menus open (a sheet or a card), whether long ones are short, and whether bars and menus
 * let the page shine through, under a small chat with its menu open that shows it. Then the first page of Settings.
 */
@Composable
fun MenusBarsPage() {
  val host = LocalXgramHost.current
  host.version // read: the picture follows every change on this page
  val settings = XgramSettings.instance()
  val isCompact = settings.menuStyle() == XgramSettings.MENU_STYLE_COMPACT
  val isShort = settings.shortMenus()
  val isFrosted = XgramFrost.isAvailable() && settings.frostedBars()
  SettingsPage(title = str(R.string.XgramMenusBars), pinnedHeight = 300.dp, pinned = { MenuPreview(isCompact, isShort, isFrosted) }) {
    group("menus") {
      // The buttons at the top of long menus, and More for what is rarely needed
      switch(R.id.btn_xgramShortMenus, s(R.string.XgramShortMenus), s(R.string.XgramShortMenusSub), checked = isShort) { settings.setShortMenus(it) }
      // Telegram X's bottom sheets, or simple menus as a card next to what was tapped (XgramCompactMenu)
      buttons(
        R.id.btn_xgramMenuStyle, s(R.string.XgramMenuStyle),
        listOf(
          s(R.string.XgramMenuStyleSheets) to XgramSettings.MENU_STYLE_SHEETS,
          s(R.string.XgramMenuStyleCompact) to XgramSettings.MENU_STYLE_COMPACT
        ),
        selected = settings.menuStyle()
      ) { settings.setMenuStyle(it) }
    }
    description(R.string.XgramMenuStyleInfo)
    if (XgramFrost.isAvailable()) {
      group("bars") {
        // The bars and menus of the page next to this one (two panes) change at once
        switch(R.id.btn_xgramFrostedBars, s(R.string.XgramFrostedBars), s(R.string.XgramFrostedBarsSub), checked = isFrosted) {
          settings.setFrostedBars(it)
          XgramUi.invalidateAll(host.activity)
        }
      }
      description(R.string.XgramFrostedBarsInfo)
    }
    settingsHome()
  }
}

/** How the main Settings page looks, with a picture of it. */
private fun PageScope.settingsHome() {
  if (!XgramExpressive.isEnabled()) return // the classic one always opens the photo that wide
  val settings = XgramSettings.instance()
  val isCards = XgramSettingDeps.settingsHomeShown() && settings.settingsHome() == XgramSettings.SETTINGS_HOME_CARDS
  val isAcross = settings.settingsPhoto()
  item("settingsTop") { SettingsTopPreview(isCards, isAcross) }
  group("settingsPhoto") {
    switch(R.id.btn_xgramSettingsPhoto, s(R.string.XgramSettingsPhoto), s(R.string.XgramSettingsPhotoSub), checked = isAcross) { settings.setSettingsPhoto(it) }
  }
  description(R.string.XgramSettingsPhotoInfo)
  if (XgramSettingDeps.settingsHomeShown()) {
    // The main Settings page: its sections as a list or as cards (XgramSettingsHome)
    group {
      buttons(
        R.id.btn_xgramSettingsHome, s(R.string.XgramSettingsHome),
        listOf(
          s(R.string.XgramSettingsHomeList) to XgramSettings.SETTINGS_HOME_LIST,
          s(R.string.XgramSettingsHomeCards) to XgramSettings.SETTINGS_HOME_CARDS
        ),
        selected = XgramSettings.instance().settingsHome()
      ) {
        XgramSettings.instance().setSettingsHome(it)
      }
    }
    description(R.string.XgramSettingsHomeInfo)
  }
}

/** The top of Settings: the photo across it or round in the middle, and the sections as a list or as cards. */
@Composable
private fun SettingsTopPreview(isCards: Boolean, isAcross: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  Picture(228.dp, s(R.string.XgramSettingsTopPreview), Modifier.padding(top = 16.dp)) {
    Column(Modifier.fillMaxSize().background(scheme.surfaceContainer)) {
      AnimatedContent(
        isAcross, modifier = Modifier.fillMaxWidth().height(132.dp).from(R.id.btn_xgramSettingsPhoto, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec()) }, label = "xgramSettingsPhoto"
      ) { across ->
        Box(Modifier.fillMaxSize()) {
          if (across) {
            Lake(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.35f to Color.Transparent, 1f to Color.Black.copy(alpha = .75f))))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 12.dp)) {
              Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1)
              Text(s(R.string.status_Online), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .85f), maxLines = 1)
            }
          } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
              Box(Modifier.size(58.dp).clip(CircleShape)) { Lake(Modifier.fillMaxSize()) }
              Text(s(R.string.XgramTextIconsName1), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
              Text(s(R.string.status_Online), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
          }
        }
      }
      AnimatedContent(
        isCards, modifier = Modifier.fillMaxWidth().weight(1f).from(if (XgramSettingDeps.settingsHomeShown()) R.id.btn_xgramSettingsHome else 0).padding(horizontal = 12.dp, vertical = 10.dp),
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec()) }, label = "xgramSettingsRows"
      ) { cards ->
        if (cards) {
          Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionPart(R.drawable.baseline_palette_24, R.string.XgramAppearance, scheme.primaryContainer, scheme.onPrimaryContainer, Modifier.weight(1f).fillMaxSize())
            SectionPart(R.drawable.baseline_lock_24, R.string.XgramCardPrivacy, scheme.tertiaryContainer, scheme.onTertiaryContainer, Modifier.weight(1f).fillMaxSize())
          }
        } else {
          Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionRow(R.drawable.baseline_palette_24, R.string.XgramAppearance, RoundedCornerShape(16.dp, 16.dp, 4.dp, 4.dp), Modifier.weight(1f))
            SectionRow(R.drawable.baseline_lock_24, R.string.XgramCardPrivacy, RoundedCornerShape(4.dp, 4.dp, 16.dp, 16.dp), Modifier.weight(1f))
          }
        }
      }
    }
  }
}

@Composable
private fun SectionPart(@DrawableRes icon: Int, name: Int, color: Color, onColor: Color, modifier: Modifier) {
  Column(modifier.background(color, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
    Icon(tgxIcon(icon), contentDescription = null, tint = onColor, modifier = Modifier.size(22.dp))
    Text(s(name), style = MaterialTheme.typography.titleSmall, color = onColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun SectionRow(@DrawableRes icon: Int, name: Int, shape: Shape, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  Row(modifier.fillMaxWidth().background(scheme.surfaceBright, shape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(tgxIcon(icon), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
    Text(s(name), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

private class Entry(@param:DrawableRes val icon: Int, val name: Int, val isRed: Boolean = false)

private val REPLY = Entry(R.drawable.baseline_reply_24, R.string.Reply)
private val COPY = Entry(R.drawable.baseline_content_copy_24, R.string.Copy)
private val FORWARD = Entry(R.drawable.baseline_forward_24, R.string.Share)
private val PIN = Entry(R.drawable.deproko_baseline_pin_24, R.string.MessagePin)
private val DELETE = Entry(R.drawable.baseline_delete_24, R.string.Delete, isRed = true)
private val MORE = Entry(R.drawable.baseline_more_horiz_24, R.string.XgramChatMenuMoreItem)

@Composable
private fun MenuPreview(isCompact: Boolean, isShort: Boolean, isFrosted: Boolean) {
  val scheme = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val page = rememberGraphicsLayer()
  var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
  Box(
    Modifier
      .fillMaxWidth()
      .height(300.dp)
      .clip(RoundedCornerShape(28.dp))
      .onGloballyPositioned { root = it }
      .clearAndSetSemantics { contentDescription = s(R.string.XgramTextIconsPreview) }
  ) {
    // The chat, kept as a picture for what lies over it
    Box(
      Modifier.fillMaxSize().drawWithContent {
        page.record { this@drawWithContent.drawContent() }
        drawLayer(page)
      }
    ) { Chat() }
    Row(
      Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth().height(44.dp).glass(page, root, CircleShape, isFrosted, scheme.surfaceContainerHigh, .54f).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Icon(tgxIcon(R.drawable.baseline_emoticon_outline_24), contentDescription = null, tint = scheme.onSurfaceVariant)
      Text(s(R.string.Message), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
    }
    AnimatedContent(
      isCompact,
      modifier = Modifier.fillMaxSize(),
      transitionSpec = {
        // Each as it opens in a chat: the card out of the message, the sheet from below
        val enter = if (targetState) scaleIn(motion.defaultSpatialSpec(), initialScale = .7f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)) + fadeIn(motion.fastEffectsSpec()) else slideInVertically(motion.defaultSpatialSpec()) { it }
        val exit = if (targetState) slideOutVertically(motion.fastSpatialSpec()) { it } else fadeOut(motion.fastEffectsSpec())
        enter togetherWith exit using SizeTransform(clip = false)
      },
      label = "xgramMenuPreview"
    ) { compact ->
      Box(Modifier.fillMaxSize()) {
        if (compact) {
          Menu(
            isShort,
            Modifier.padding(start = 28.dp, top = 46.dp).width(212.dp).glass(page, root, RoundedCornerShape(20.dp), isFrosted, scheme.surfaceContainer, .76f)
          )
        } else {
          Menu(
            isShort,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().glass(page, root, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), isFrosted, scheme.surfaceContainerLow, .76f).padding(vertical = 6.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun Chat() {
  val scheme = MaterialTheme.colorScheme
  Column(
    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(scheme.primaryContainer, scheme.surface, .25f), lerp(scheme.secondaryContainer, scheme.surface, .35f), lerp(scheme.tertiaryContainer, scheme.surface, .45f)))).padding(horizontal = 14.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Bubble(R.string.XgramTextIconsText1, isMine = false, Modifier)
    Bubble(R.string.XgramMenusBarsText1, isMine = true, Modifier.align(Alignment.End))
    Bubble(R.string.XgramMenusBarsText2, isMine = false, Modifier)
    Bubble(R.string.XgramMenusBarsText3, isMine = true, Modifier.align(Alignment.End))
    Bubble(R.string.XgramStyleDemoSecond, isMine = false, Modifier)
  }
}

@Composable
private fun Bubble(text: Int, isMine: Boolean, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  Text(
    s(text), style = MaterialTheme.typography.bodyMedium, color = if (isMine) scheme.onPrimary else scheme.onSurface, maxLines = 1,
    modifier = modifier.background(if (isMine) scheme.primary else scheme.surface, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 9.dp)
  )
}

@Composable
private fun Menu(isShort: Boolean, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  Column(modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).padding(vertical = 6.dp)) {
    if (isShort) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(REPLY, COPY, FORWARD, DELETE).forEach {
          Box(Modifier.size(42.dp).background(scheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(tgxIcon(it.icon), contentDescription = null, tint = if (it.isRed) scheme.error else scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
          }
        }
      }
    }
    (if (isShort) listOf(PIN, MORE) else listOf(REPLY, COPY, FORWARD, PIN, DELETE)).forEach {
      val color = if (it.isRed) scheme.error else scheme.onSurface
      Row(Modifier.fillMaxWidth().height(35.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(tgxIcon(it.icon), contentDescription = null, tint = if (it.isRed) scheme.error else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(s(it.name), style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1)
      }
    }
  }
}

/** Solid in [color], or what [page] shows behind it, blurred, under [coat] of that color: as XgramFrost does it for the app's bars. */
@Composable
private fun Modifier.glass(page: GraphicsLayer, root: LayoutCoordinates?, shape: Shape, isFrosted: Boolean, color: Color, coat: Float): Modifier {
  val blurred = rememberGraphicsLayer()
  var at by remember { mutableStateOf(Offset.Zero) }
  return this
    .onGloballyPositioned { if (root != null && root.isAttached) at = root.localPositionOf(it, Offset.Zero) }
    .clip(shape)
    .drawBehind {
      if (isFrosted) {
        val radius = 20.dp.toPx()
        blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        blurred.record(IntSize(size.width.roundToInt(), size.height.roundToInt())) { translate(-at.x, -at.y) { drawLayer(page) } }
        drawLayer(blurred)
        drawRect(color.copy(alpha = coat))
      } else {
        drawRect(color)
      }
    }
}
