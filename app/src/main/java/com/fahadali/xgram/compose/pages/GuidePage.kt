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

package com.fahadali.xgram.compose.pages

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramSettingsController
import com.fahadali.xgram.XgramTips
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.appearance.XgramShapes
import com.fahadali.xgram.appicons.XgramAppIconsController
import com.fahadali.xgram.chats.XgramBookmarksController
import com.fahadali.xgram.chats.XgramMessageMenuController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramChatStylePanel
import com.fahadali.xgram.compose.XgramComposeController
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.XgramSettingsPages
import com.fahadali.xgram.compose.chatStyle
import com.fahadali.xgram.compose.theme.LocalClassic
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.ClassicBarHeight
import com.fahadali.xgram.compose.ui.ClassicBarTitle
import com.fahadali.xgram.compose.ui.IconStyle
import com.fahadali.xgram.compose.ui.RowIcon
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.readVersions
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.settingsRowColors
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.compose.ui.xgramNoSwipeBack
import com.fahadali.xgram.guide.XgramFeatureList
import com.fahadali.xgram.later.XgramLaterController
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.ui.SettingsFoldersController

/*
 * Settings › Know XGram: short tours of what isn't found by looking, and under them everything XGram can do
 * ([XgramFeatureList]), by subject. A tour has its steps, and a step may have the place it is about: "Show me" opens it,
 * with the row in question lit up; so does a tap on a feature. The same in both designs.
 */

private class Step(
  @DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val text: Int,
  /** Only there with Expressive design. */
  val expressiveOnly: Boolean = false,
  /** False: what it is about isn't there with the settings as they are. */
  val isThere: () -> Boolean = { true },
  /** Its picture is the schedule dial at work ([GuideDialScene]) instead of a shape with the icon. */
  val dial: Boolean = false,
  val show: ((XgramComposeHost) -> Unit)? = null
)

/** [key] is what the tour's page is opened with ([XgramComposeHost.data]). */
private class Tour(val key: String, @DrawableRes val icon: Int, @StringRes val title: Int, val shape: RoundedPolygon, vararg val all: Step) {
  fun steps(): List<Step> = all.filter { (!it.expressiveOnly || XgramExpressive.isEnabled()) && it.isThere() }
}

private fun row(section: Int, id: Int): (XgramComposeHost) -> Unit = { it.open(XgramSettingsPages.open(it.activity, it.tdlib, section, id)) }

private fun page(page: XgramPage): (XgramComposeHost) -> Unit = { it.openPage(page) }

private val TOURS = listOf(
  Tour("menus", R.drawable.baseline_gesture_24, R.string.XgramGuideMenus, XgramShapes.COOKIE_9,
    Step(R.drawable.baseline_gesture_24, R.string.XgramGuideMenus1, R.string.XgramGuideMenus1Text),
    Step(R.drawable.baseline_drag_handle_24, R.string.XgramGuideMenus2, R.string.XgramGuideMenus2Text) {
      if (XgramExpressive.isEnabled()) it.openPage(XgramPage.MESSAGE_MENU) else it.open(XgramMessageMenuController(it.activity, it.tdlib))
    },
    Step(R.drawable.baseline_more_horiz_24, R.string.XgramGuideMenus3, R.string.XgramGuideMenus3Text, show = row(XgramSettingsController.SECTION_MENUS_BARS, R.id.btn_xgramShortMenus)),
    Step(R.drawable.baseline_settings_24, R.string.XgramGuideMenus4, R.string.XgramGuideMenus4Text, show = page(XgramPage.NAV_BAR))
  ),
  Tour("ghost", R.drawable.baseline_ghost_24, R.string.XgramGuideGhost, XgramShapes.CLOVER_8,
    Step(R.drawable.baseline_ghost_24, R.string.XgramGuideGhost1, R.string.XgramGuideGhost1Text, show = row(XgramSettingsController.SECTION_PRIVACY, R.id.btn_xgramGhostMode)),
    Step(R.drawable.baseline_visibility_24, R.string.XgramGuideGhost2, R.string.XgramGuideGhost2Text),
    Step(R.drawable.baseline_watch_later_24, R.string.XgramGuideGhost3, R.string.XgramGuideGhost3Text, show = row(XgramSettingsController.SECTION_PRIVACY, R.id.btn_xgramGhostScheduleSend)),
    Step(R.drawable.baseline_camera_alt_24, R.string.XgramGuideGhost4, R.string.XgramGuideGhost4Text, show = row(XgramSettingsController.SECTION_PRIVACY, R.id.btn_xgramGhostDontReadStories))
  ),
  Tour("look", R.drawable.baseline_palette_24, R.string.XgramGuideLook, XgramShapes.SOFT_BURST,
    Step(R.drawable.baseline_palette_24, R.string.XgramGuideLook1, R.string.XgramGuideLook1Text, expressiveOnly = true, show = row(XgramSettingsController.SECTION_COLORS_NIGHT, R.id.btn_xgramColorSource)),
    Step(R.drawable.baseline_settings_24, R.string.XgramGuideLook2, R.string.XgramGuideLook2Text, expressiveOnly = true, isThere = { !XgramSettings.instance().classicSettingsLayout() }, show = row(XgramSettingsController.SECTION_MENUS_BARS, R.id.btn_xgramSettingsHome)),
    Step(R.drawable.baseline_sync_24, R.string.XgramGuideLook3, R.string.XgramGuideLook3Text, expressiveOnly = true, show = row(XgramSettingsController.SECTION_TEXT_ICONS, R.id.btn_xgramLoadingShapes)),
    Step(R.drawable.baseline_person_24, R.string.XgramGuideLook5, R.string.XgramGuideLook5Text, show = {
      if (XgramExpressive.isEnabled()) it.open(chatStyle(it.activity, it.tdlib, XgramChatStylePanel.AVATARS)) else it.open(XgramSettingsPages.open(it.activity, it.tdlib, XgramSettingsController.SECTION_APPEARANCE, R.id.btn_xgramAvatarCorners))
    }),
    Step(R.drawable.baseline_apps_24, R.string.XgramGuideLook4, R.string.XgramGuideLook4Text) { it.open(XgramAppIconsController(it.activity, it.tdlib)) }
  ),
  Tour("chats", R.drawable.baseline_archive_24, R.string.XgramGuideChats, XgramShapes.PENTAGON,
    Step(R.drawable.baseline_archive_24, R.string.XgramGuideChats1, R.string.XgramGuideChats1Text, show = row(XgramSettingsController.SECTION_CHAT_LIST, R.id.btn_xgramChatSwipe)),
    Step(R.drawable.baseline_lock_24, R.string.XgramGuideChats2, R.string.XgramGuideChats2Text),
    Step(R.drawable.baseline_folder_24, R.string.XgramGuideChats3, R.string.XgramGuideChats3Text) { it.open(SettingsFoldersController(it.activity, it.tdlib)) }
  ),
  Tour("write", R.drawable.baseline_edit_24, R.string.XgramGuideWrite, XgramShapes.COOKIE_4,
    Step(R.drawable.baseline_keyboard_24, R.string.XgramGuideWrite1, R.string.XgramGuideWrite1Text, show = page(XgramPage.QUICK_RESULTS)),
    Step(R.drawable.baseline_schedule_24, R.string.XgramGuideWrite5, R.string.XgramGuideWrite5Text, dial = true),
    Step(R.drawable.baseline_undo_24, R.string.XgramGuideWrite2, R.string.XgramGuideWrite2Text, show = row(XgramSettingsController.SECTION_MESSAGE_BOX, R.id.btn_xgramUndoSend)),
    Step(R.drawable.baseline_image_24, R.string.XgramGuideWrite3, R.string.XgramGuideWrite3Text, show = row(XgramSettingsController.SECTION_MESSAGE_BOX, R.id.btn_xgramPhotosHd)),
    Step(R.drawable.baseline_share_24, R.string.XgramGuideWrite4, R.string.XgramGuideWrite4Text)
  ),
  Tour("later", R.drawable.baseline_watch_later_24, R.string.XgramGuideLater, XgramShapes.FLOWER,
    Step(R.drawable.baseline_watch_later_24, R.string.XgramGuideLater1, R.string.XgramGuideLater1Text) { it.open(XgramLaterController(it.activity, it.tdlib)) },
    Step(R.drawable.baseline_star_24, R.string.XgramGuideLater2, R.string.XgramGuideLater2Text) { it.open(XgramBookmarksController(it.activity, it.tdlib)) },
    Step(R.drawable.baseline_history_24, R.string.XgramGuideLater3, R.string.XgramGuideLater3Text, show = row(XgramSettingsController.SECTION_HISTORY, R.id.btn_xgramHistorySaveDeleted))
  ),
  Tour("wide", R.drawable.baseline_devices_other_24, R.string.XgramGuideWide, XgramShapes.ARCH,
    Step(R.drawable.baseline_devices_other_24, R.string.XgramGuideWide1, R.string.XgramGuideWide1Text, show = row(XgramSettingsController.SECTION_LARGE_SCREENS, R.id.btn_xgramTwoPane)),
    Step(R.drawable.baseline_gesture_24, R.string.XgramGuideWide2, R.string.XgramGuideWide2Text, show = row(XgramSettingsController.SECTION_LARGE_SCREENS, R.id.btn_xgramDragDrop))
  )
)

/** The colors a tour or a step takes by its place. */
private class Look(val container: Color, val content: Color, val shape: Color, val onShape: Color)

@Composable
private fun look(index: Int): Look {
  val c = MaterialTheme.colorScheme
  return when (index % 3) {
    0 -> Look(c.primaryContainer, c.onPrimaryContainer, c.primary, c.onPrimary)
    1 -> Look(c.tertiaryContainer, c.onTertiaryContainer, c.tertiary, c.onTertiary)
    else -> Look(c.secondaryContainer, c.onSecondaryContainer, c.secondary, c.onSecondary)
  }
}

private fun openTour(host: XgramComposeHost, tour: Tour) =
  host.open(XgramComposeController.about(host.activity, host.tdlib, XgramPage.GUIDE_TOUR, tour.key))

private fun stepCount(tour: Tour): String {
  val count = tour.steps().size
  return if (count == 1) Lang.getString(R.string.XgramGuideStepsOne) else Lang.getString(R.string.XgramGuideSteps, count)
}

@Composable
fun GuidePage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramGuide)) {
    description(R.string.XgramGuideInfo)
    if (!XgramExpressive.isEnabled()) group("toursList") {
      for (tour in TOURS) link(0, s(tour.title), stepCount(tour), icon = tour.icon, key = tour.key) { openTour(host, tour) }
    } else item("tours") { TourCarousel(TOURS) { openTour(host, it) } }
    header(R.string.XgramGuideAll)
    group {
      XgramFeatureList.GROUPS.forEachIndexed { i, all ->
        custom(all.key, R.id.btn_xgramGuideAll) { shapes ->
          val count = all.features().size
          ShapeRow(all.icon, s(all.title), s(R.string.XgramGuideFeatures, count), all.shape, look(i), shapes, settingsRowColors(R.id.btn_xgramGuideAll, all.key)) {
            host.open(XgramComposeController.about(host.activity, host.tdlib, XgramPage.GUIDE_ALL, all.key))
          }
        }
      }
    }
    val settings = XgramSettings.instance()
    group {
      switch(R.id.btn_xgramTips, s(R.string.XgramTips), s(R.string.XgramTipsSub), checked = settings.tips()) { settings.setTips(it) }
    }
  }
}

@Composable
private fun TourCarousel(tours: List<Tour>, onOpen: (Tour) -> Unit) {
  val state = rememberCarouselState { tours.size }
  val shape = MaterialTheme.shapes.extraLarge
  // From edge to edge of the page, past the page's own side padding
  BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp).bleed(16.dp).xgramNoSwipeBack()) {
    HorizontalMultiBrowseCarousel(
      state = state,
      // On a phone one card leads and the next one peeks; with less than this Material fits two narrow ones, and their names don't
      preferredItemWidth = if (maxWidth < 600.dp) maxWidth - 88.dp else 280.dp,
      modifier = Modifier.fillMaxWidth().height(232.dp),
      itemSpacing = 8.dp,
      minSmallItemWidth = 48.dp,
      maxSmallItemWidth = NARROW,
      contentPadding = PaddingValues(horizontal = 16.dp)
    ) { index ->
      TourCard(tours[index], look(index), Modifier.maskClip(shape), carouselItemDrawInfo) { onOpen(tours[index]) }
    }
  }
}

/** Wider than its place by [side] on both sides. */
private fun Modifier.bleed(side: Dp): Modifier = layout { measurable, constraints ->
  val extra = side.roundToPx()
  val width = constraints.maxWidth + extra * 2
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/** How far a card is open: 1 at its full width, 0 as the carousel's narrow edge. */
private fun openness(info: CarouselItemDrawInfo): Float =
  if (info.maxSize <= info.minSize) 1f else ((info.size - info.minSize) / (info.maxSize - info.minSize)).coerceIn(0f, 1f)

/** 1 while the card is a narrow edge ([NARROW] or less), 0 when it is open: its smallest size is only reached off the screen. */
private fun narrowness(info: CarouselItemDrawInfo, narrow: Float): Float =
  if (info.maxSize <= narrow) 0f else (1f - (info.size - narrow) / (info.maxSize - narrow)).coerceIn(0f, 1f)

private val NARROW = 64.dp

@Composable
private fun TourCard(tour: Tour, look: Look, modifier: Modifier, info: CarouselItemDrawInfo, onClick: () -> Unit) {
  val view = LocalView.current
  val name = s(tour.title)
  val count = stepCount(tour)
  Box(
    modifier
      .fillMaxSize()
      .background(look.container)
      .clickable(role = Role.Button) {
        XgramHaptics.tick(view)
        onClick()
      }
      .clearAndSetSemantics { contentDescription = "$name, $count" }
  ) {
    // The tour's shape, half out of the corner; it turns as the card opens
    ShapeCanvas(Modifier.fillMaxSize()) { c ->
      val open = openness(info)
      val size = size.height * .74f
      c.draw(tour.shape, info.maskRect.right - size * .16f, size * .2f, size, 40f * (1f - open), look.shape.copy(alpha = .16f))
    }
    // The badge waits in the middle of the narrow edge and goes to its corner as the card opens
    Box(
      Modifier
        .padding(start = 18.dp, top = 18.dp)
        .size(52.dp)
        .graphicsLayer {
          val rest = narrowness(info, NARROW.toPx())
          translationX = (info.maskRect.center.x - 44.dp.toPx()) * rest
          scaleX = 1f - .3f * rest
          scaleY = scaleX
        },
      contentAlignment = Alignment.Center
    ) {
      ShapeCanvas(Modifier.fillMaxSize()) { c -> c.draw(tour.shape, size.width / 2f, size.height / 2f, size.width, 0f, look.shape) }
      Icon(tgxIcon(tour.icon), contentDescription = null, tint = look.onShape, modifier = Modifier.size(26.dp))
    }
    Column(
      Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 16.dp)
        .graphicsLayer { alpha = ((openness(info) - .45f) / .4f).coerceIn(0f, 1f) }
    ) {
      Text(name, style = MaterialTheme.typography.titleLargeEmphasized, color = look.content, maxLines = 3, overflow = TextOverflow.Ellipsis)
      Text(count, style = MaterialTheme.typography.labelLarge, color = look.content.copy(alpha = .8f), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
  }
}

/** A row whose icon sits on one of Material's shapes; without [onClick] it only tells. */
@Composable
private fun ShapeRow(@DrawableRes icon: Int, title: String, text: String, shape: RoundedPolygon, look: Look, shapes: ListItemShapes, colors: ListItemColors, onClick: (() -> Unit)?) {
  val leading: @Composable () -> Unit = {
    if (isClassic) RowIcon(icon, IconStyle.CIRCLE) else Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
      ShapeCanvas(Modifier.fillMaxSize()) { c -> c.draw(shape, size.width / 2f, size.height / 2f, size.width, 0f, look.container) }
      Icon(tgxIcon(icon), contentDescription = null, tint = look.content, modifier = Modifier.size(22.dp))
    }
  }
  if (onClick != null) {
    SegmentedListItem(onClick = onClick, shapes = shapes, leadingContent = leading, supportingContent = { Text(text) }, colors = colors, content = { Text(title) })
  } else {
    SegmentedListItem(
      shapes = shapes, modifier = Modifier.semantics(mergeDescendants = true) { }, leadingContent = leading,
      supportingContent = { Text(text) }, colors = colors, content = { Text(title) }
    )
  }
}

// Everything XGram can do: one subject

@Composable
fun GuideAllPage() {
  val host = LocalXgramHost.current
  val index = remember { XgramFeatureList.GROUPS.indexOfFirst { it.key == host.data } }
  val all = XgramFeatureList.GROUPS.getOrNull(index) ?: return
  SettingsPage(title = s(all.title)) {
    description(R.string.XgramGuideAllInfo)
    group {
      for (feature in all.features()) {
        val key = feature.title.toString()
        custom(key, R.id.btn_xgramGuideFeature) { shapes ->
          ShapeRow(
            feature.icon, s(feature.title), s(feature.text), all.shape, look(index), shapes, settingsRowColors(R.id.btn_xgramGuideFeature, key),
            feature.target?.let { { XgramFeatureList.open(host.controller, it) } }
          )
        }
      }
    }
  }
}

// A tour

/** The shape at the top turns into the next one as the steps go by under the finger; its icon and color go along. */
@Composable
fun GuideTourPage() {
  val host = LocalXgramHost.current
  val tour = remember { TOURS.firstOrNull { it.key == host.data } } ?: return
  LaunchedEffect(tour) { XgramTips.onTourOpened(tour.key) }
  host.readVersions()
  val steps = remember(tour) { tour.steps() }
  val pager = rememberPagerState { steps.size }
  val scope = rememberCoroutineScope()
  val view = LocalView.current
  val cs = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val classic = isClassic
  LaunchedEffect(pager) {
    snapshotFlow { pager.settledPage }.drop(1).collect { XgramHaptics.segmentTick(view) }
  }
  fun go(page: Int) {
    scope.launch { if (XgramMotion.reduce()) pager.scrollToPage(page) else pager.animateScrollToPage(page, animationSpec = androidx.compose.animation.core.spring(.82f, 380f)) }
  }
  Column(
    Modifier.fillMaxSize().background(cs.surfaceContainer).padding(top = if (classic) 0.dp else with(density) { host.topInset.toDp() }, bottom = with(density) { host.bottomInset.toDp() }),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    if (classic) BarSurface {
      Row(Modifier.fillMaxWidth().padding(top = with(density) { host.topInset.toDp() }).height(ClassicBarHeight).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramComposeBack)) }
        ClassicBarTitle(s(tour.title), null, Modifier.weight(1f))
      }
    } else Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramComposeBack), tint = cs.onSurface) }
      Text(s(tour.title), style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp, end = 16.dp).semantics { heading() })
    }
    LinearWavyProgressIndicator(
      progress = { (pager.position() + 1f) / steps.size },
      modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
      amplitude = { if (XgramMotion.reduce()) 0f else 1f }
    )
    BoxWithConstraints(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()) {
      val art = min(maxHeight * .46f, maxWidth * .74f).coerceAtMost(300.dp)
      HorizontalPager(pager, Modifier.fillMaxSize().xgramNoSwipeBack(), key = { it }) { page ->
        StepText(steps[page], str(R.string.XgramGuideStep, page + 1, steps.size), art + 24.dp) { steps[page].show?.invoke(host) }
      }
      StepArt(tour, steps, pager, min(art * 1.18f, maxWidth - 32.dp), Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(art))
    }
    Row(
      Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      val isFirst = pager.targetPage == 0
      val isLast = pager.targetPage == steps.size - 1
      FilledTonalButton(onClick = { go(pager.targetPage - 1) }, enabled = !isFirst, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = if (classic) 48.dp else 56.dp)) {
        Text(s(R.string.XgramGuideBack), style = MaterialTheme.typography.titleMedium)
      }
      Button(onClick = { if (isLast) host.back() else go(pager.targetPage + 1) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1.7f).heightIn(min = if (classic) 48.dp else 56.dp)) {
        Text(s(if (isLast) R.string.XgramGuideDone else R.string.XgramGuideNext), style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

private fun PagerState.position(): Float = currentPage + currentPageOffsetFraction

@Composable
private fun StepText(step: Step, place: String, top: Dp, onShow: () -> Unit) {
  // Below the shape, also when it is longer than the room there: it scrolls there, not under the shape
  Column(
    Modifier.padding(top = top).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 28.dp, top = 12.dp, end = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Text(place, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Text(
      s(step.title), style = MaterialTheme.typography.headlineMediumEmphasized, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
      modifier = Modifier.padding(top = 6.dp).semantics { heading() }
    )
    Text(
      s(step.text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
      modifier = Modifier.padding(top = 10.dp)
    )
    if (step.show != null) {
      FilledTonalButton(onClick = onShow, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(top = 18.dp, bottom = 16.dp).heightIn(min = 48.dp)) {
        Text(s(R.string.XgramGuideShow))
      }
    }
  }
}

/** What a tour's steps turn through, from its own shape on. */
private val STEP_SHAPES = arrayOf(XgramShapes.CLOVER_4, XgramShapes.COOKIE_7, XgramShapes.PUFFY_DIAMOND, XgramShapes.VERY_SUNNY)

@Composable
private fun StepArt(tour: Tour, steps: List<Step>, pager: PagerState, sceneWidth: Dp, modifier: Modifier) {
  val looks = steps.indices.map { look(it) }
  val shapes = remember(tour) { steps.indices.map { if (it == 0) tour.shape else STEP_SHAPES[(it - 1) % STEP_SHAPES.size] } }
  val morphs = remember(shapes) { shapes.zipWithNext { a, b -> Morph(a, b) } }
  val classic = LocalClassic.current // only the icon there
  // A slow turn of its own on top; none with Reduce motion
  var turn by remember { mutableFloatStateOf(0f) }
  if (!XgramMotion.reduce() && classic == null) {
    LaunchedEffect(Unit) {
      val start = withFrameMillis { it }
      while (true) {
        withFrameMillis { turn = (it - start) % 60_000L * .006f }
      }
    }
  }
  Box(modifier, contentAlignment = Alignment.Center) {
    if (classic == null) ShapeCanvas(Modifier.fillMaxSize()) { c ->
      val at = pager.position().coerceIn(0f, (steps.size - 1).toFloat())
      val from = floor(at).toInt().coerceIn(0, steps.size - 1)
      val part = at - from
      val to = (from + 1).coerceAtMost(steps.size - 1)
      val angle = turn + at * 60f
      val x = size.width / 2f
      val y = size.height / 2f
      val scene = (if (steps[from].dial) 1f - part else 0f) + (if (to != from && steps[to].dial) part else 0f) // the shapes make room for it
      val back = lerp(looks[from].container, looks[to].container, part).copy(alpha = 1f - scene)
      val front = lerp(looks[from].shape, looks[to].shape, part).copy(alpha = 1f - scene)
      if (morphs.isEmpty() || part == 0f) {
        c.draw(shapes[from], x, y, size.width * .96f, -angle, back)
        c.draw(shapes[from], x, y, size.width * .56f, angle, front)
      } else {
        c.draw(morphs[from], part, x, y, size.width * .96f, -angle, back)
        c.draw(morphs[from], part, x, y, size.width * .56f, angle, front)
      }
    }
    steps.forEachIndexed { i, step ->
      if (step.dial) {
        val playing by remember(pager) { derivedStateOf { pager.settledPage == i } }
        GuideDialScene(
          playing, looks[i].container,
          Modifier.requiredSize(sceneWidth, sceneWidth * .7f).graphicsLayer {
            val away = abs(pager.position() - i).coerceAtMost(1f)
            alpha = 1f - away
            scaleX = 1f - .2f * away
            scaleY = scaleX
          }
        )
        return@forEachIndexed
      }
      Icon(
        tgxIcon(step.icon), contentDescription = null, tint = classic?.icon ?: looks[i].onShape,
        modifier = Modifier.size(64.dp).graphicsLayer {
          val away = abs(pager.position() - i)
          alpha = (1f - away * 2f).coerceIn(0f, 1f)
          scaleX = 1f - .4f * away.coerceAtMost(1f)
          scaleY = scaleX
        }
      )
    }
  }
}

// Drawing Material's shapes: a path, its matrix and its paint are kept, nothing is made while drawing

private class ShapeDrawer {
  var canvas: android.graphics.Canvas? = null
  private val path = Path()
  private val matrix = Matrix()
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

  fun draw(shape: RoundedPolygon, x: Float, y: Float, size: Float, angle: Float, color: Color) = finish(XgramShapes.toPath(shape, path), x, y, size, angle, color)

  fun draw(morph: Morph, progress: Float, x: Float, y: Float, size: Float, angle: Float, color: Color) = finish(XgramShapes.toPath(morph, progress, path), x, y, size, angle, color)

  private fun finish(path: Path, x: Float, y: Float, size: Float, angle: Float, color: Color) {
    XgramShapes.fit(path, x, y, size, angle, matrix)
    paint.color = color.toArgb()
    canvas?.drawPath(path, paint)
  }
}

@Composable
private fun ShapeCanvas(modifier: Modifier, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(ShapeDrawer) -> Unit) {
  val drawer = remember { ShapeDrawer() }
  Canvas(modifier) {
    drawIntoCanvas {
      drawer.canvas = it.nativeCanvas
      draw(drawer)
      drawer.canvas = null
    }
  }
}
