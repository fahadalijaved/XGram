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
package com.fahadali.xgram.compose

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.XgramUi
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramBubbleShape
import com.fahadali.xgram.appearance.XgramChatLook
import com.fahadali.xgram.compose.pages.ColorSwatch
import com.fahadali.xgram.compose.theme.XgramM3Theme
import com.fahadali.xgram.compose.ui.AvatarShapeStrip
import com.fahadali.xgram.compose.ui.ConnectedButtons
import com.fahadali.xgram.compose.ui.XgramContainedLoading
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.editor.MorphBox
import com.fahadali.xgram.editor.ThickSlider
import com.fahadali.xgram.editor.pageSurface
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt
import me.vkryl.android.widget.FrameLayoutFix
import org.thunderdog.challegram.R
import org.thunderdog.challegram.component.chat.WallpaperAdapter
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.theme.TGBackground
import org.thunderdog.challegram.theme.Theme
import org.thunderdog.challegram.theme.ThemeManager
import org.thunderdog.challegram.ui.MessagesController
import org.thunderdog.challegram.unsorted.Settings

/**
 * Chat style (Appearance), with Expressive design: over a chat that shows every change as it is made lie a card with the
 * controls and a toolbar with what they are for: the wallpaper, the sizes of text, stickers and emoji, the bubbles, the
 * avatars and the time. Everything about how messages look is here, where it shows, instead of in rows on Appearance; the
 * chat turns to plain messages when that is what a control is about. Built as the photo editor's controls are.
 * [isOneChat]: the wallpaper of one chat (from its menu or its profile), so only the wallpapers, without the toolbar.
 */
@SuppressLint("ViewConstructor")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
class XgramChatStylePanel(
  context: Context, private val tdlib: Tdlib, private val host: Host, private val wallpapers: WallpaperAdapter, startTool: Int, private val isOneChat: Boolean
) : FrameLayoutFix(context) {
  interface Host {
    /** The messages look different now; [reload]: they have to be made again. */
    fun onStyleChanged(reload: Boolean)
    /** The chat shows bubbles from now on, or plain messages. */
    fun onPreviewBubbles(bubbles: Boolean)
    fun onBlur()
    fun onGallery()
    /** Your own photo follows the fingers from now on, or stays where it is. */
    fun onMovePhoto(on: Boolean)
    /** Message colors from the wallpaper: of the one chat, or of every chat without a choice of its own. */
    fun hasWallpaperColors(): Boolean
    fun setWallpaperColors(on: Boolean)
  }

  companion object {
    const val WALLPAPER = 0
    const val SIZES = 1
    const val BUBBLES = 2
    const val AVATARS = 3
    const val TIME = 4
    // Where the bubbles' card opens (Settings' search)
    const val BUBBLES_OUTLINE = 5
    const val BUBBLES_MORE = 6

    /** Opened with [tool], the chat has bubbles also when chats are without them: it is about those, or what is behind them. */
    @JvmStatic
    fun needsBubbles(tool: Int): Boolean = tool == WALLPAPER || tool == BUBBLES || tool == BUBBLES_OUTLINE

    private const val PART_SHAPE = 0
    private const val PART_OUTLINE = 1
    private const val PART_MORE = 2

    private const val CARD = 320f
    /** A row of the time's card with a name, two lines under it and room around them; that card is only as high as its three. */
    private const val TIME_ROW = 68f
    private const val TIME_TEXT = 52f
    private const val EDGE = 8f
    /** What is over and under the card: the bars, the toolbar, their gaps and a little of the chat. */
    private const val AROUND = 250f
    private const val BAR = 64f
    private const val GAP = 8f
  }

  private class Tool(val id: Int, @param:DrawableRes val icon: Int, @param:StringRes val name: Int)

  private val tools = listOf(
    Tool(WALLPAPER, R.drawable.baseline_image_24, R.string.XgramWallpaper),
    Tool(SIZES, R.drawable.xgram_r5_chat_text_size_24, R.string.XgramStyleSizes),
    Tool(BUBBLES, R.drawable.baseline_chat_bubble_24, R.string.XgramStyleBubbles),
    Tool(AVATARS, R.drawable.baseline_account_circle_24, R.string.XgramStyleAvatars),
    Tool(TIME, R.drawable.baseline_access_time_24, R.string.XgramStyleTime)
  )

  private var tool by mutableIntStateOf(if (isOneChat) WALLPAPER else if (startTool > TIME) BUBBLES else startTool)
  /** What the bubbles' card shows. */
  private var part by mutableIntStateOf(if (startTool == BUBBLES_OUTLINE) PART_OUTLINE else if (startTool == BUBBLES_MORE) PART_MORE else PART_SHAPE)
  /** The settings were changed elsewhere (Reset in the menu). */
  private var version by mutableIntStateOf(0)
  private var tiles by mutableStateOf<List<TGBackground>>(emptyList())
  private var tilesVersion by mutableIntStateOf(0)
  private var isBlurred by mutableStateOf(false)
  private var canBlur by mutableStateOf(false)
  private var isMoving by mutableStateOf(false)
  private var canMove by mutableStateOf(false)

  private val owner = XgramComposeOwner()

  init {
    XgramComposeFlags.ensure()
    addView(ComposeView(context).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner.lifecycle))
      setViewTreeLifecycleOwner(owner)
      setViewTreeViewModelStoreOwner(owner)
      setViewTreeSavedStateRegistryOwner(owner)
      setContent {
        CompositionLocalProvider(LocalLayoutDirection provides if (Lang.rtl()) LayoutDirection.Rtl else LayoutDirection.Ltr) {
          XgramM3Theme(dark = Theme.isDark(), themeVersion = 0) { Controls() } // the theme doesn't change while the page is open
        }
      }
    }, newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    wallpapers.xgramObserve { onWallpapers() }
    onWallpapers()
    owner.moveTo(Lifecycle.State.RESUMED)
  }

  private fun onWallpapers() {
    tiles = wallpapers.xgramTiles()
    tilesVersion++
  }

  fun refresh() {
    version++
  }

  // Bubbles or plain messages

  private var inChats: Boolean
    get() = tdlib.settings().chatStyle() == ThemeManager.CHAT_STYLE_BUBBLES
    set(value) = tdlib.settings().setChatStyle(if (value) ThemeManager.CHAT_STYLE_BUBBLES else ThemeManager.CHAT_STYLE_MODERN)

  private var inChannels: Boolean
    get() = !tdlib.settings().forcePlainModeInChannels()
    set(value) = tdlib.settings().setForcePlainModeInChannels(!value)

  fun setBlur(isBlurred: Boolean, canBlur: Boolean) {
    this.isBlurred = isBlurred
    this.canBlur = canBlur
  }

  /** [canMove]: the wallpaper is a photo of your own. */
  fun setMoving(isMoving: Boolean, canMove: Boolean) {
    this.isMoving = isMoving
    this.canMove = canMove
  }

  fun destroy() {
    wallpapers.xgramObserve(null)
    owner.destroy()
  }

  @Composable
  private fun Controls() {
    Column(
      Modifier.fillMaxWidth().padding(top = GAP.dp, bottom = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(GAP.dp)
    ) {
      Card()
      if (!isOneChat) {
        Toolbar()
      }
    }
  }

  @Composable
  private fun Card() {
    val shape = RoundedCornerShape(28.dp)
    // On a low screen (a phone on its side) the card leaves room for the toolbar and some of the chat, and scrolls
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val most = maxOf(window - AROUND.dp, 120.dp)
    val fontScale = LocalDensity.current.fontScale
    val motion = MaterialTheme.motionScheme
    LaunchedEffect(tool) {
      if (tool != WALLPAPER && isMoving) {
        host.onMovePhoto(false) // its chip is out of sight
      }
    }
    val height by animateDpAsState(minOf(contentHeight(tool, fontScale), most), motion.defaultSpatialSpec(), label = "xgramStyleCardHeight")
    Surface(
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .widthIn(max = 560.dp)
        .fillMaxWidth()
        .height(height)
        .pointerInput(Unit) { } // not to the chat under it
        .pageSurface(shape, menuContainerColor),
      shape = shape,
      color = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      AnimatedContent(
        targetState = tool,
        transitionSpec = {
          (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = .94f)) togetherWith fadeOut(motion.fastEffectsSpec()) using null // the card's own height moves
        },
        label = "xgramStyleCard"
      ) { shown ->
        // At its full height from the start, so nothing in it is squeezed while the card grows
        val content = contentHeight(shown, fontScale)
        Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = most < content).height(content)) {
          when (shown) {
            WALLPAPER -> Wallpapers()
            SIZES -> Sizes()
            BUBBLES -> Bubbles()
            TIME -> Time()
            else -> Avatars()
          }
        }
      }
    }
  }

  /** Larger system text needs more of it. */
  private fun contentHeight(tool: Int, fontScale: Float): Dp =
    if (tool == TIME) (EDGE * 2 + timeRow(fontScale) * 3).dp else (CARD + maxOf(fontScale - 1f, 0f) * 80f).dp

  private fun timeRow(fontScale: Float): Float = TIME_ROW + maxOf(fontScale - 1f, 0f) * TIME_TEXT

  // The toolbar, as the photo editor's

  @Composable
  private fun Toolbar() {
    HorizontalFloatingToolbar(
      expanded = true,
      colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = Color.Transparent,
        toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
      ),
      contentPadding = PaddingValues(horizontal = 6.dp),
      modifier = Modifier.height(BAR.dp).pageSurface(CircleShape, menuContainerColor),
      expandedShadowElevation = 0.dp
    ) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        tools.forEach { ToolButton(it) }
      }
    }
  }

  @Composable
  private fun ToolButton(item: Tool) {
    val view = LocalView.current
    val isSelected = tool == item.id
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val container by animateColorAsState(if (isSelected) scheme.secondaryContainer else scheme.secondaryContainer.copy(alpha = 0f), motion.fastEffectsSpec(), label = "xgramStyleTool")
    val content by animateColorAsState(if (isSelected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, motion.fastEffectsSpec(), label = "xgramStyleToolIcon")
    val open by animateFloatAsState(if (isSelected) 1f else 0f, motion.defaultSpatialSpec(), label = "xgramStyleToolOpen")
    val name = s(item.name)
    Row(
      Modifier
        .height(48.dp)
        .clip(CircleShape)
        .background(container)
        .selectable(selected = isSelected, role = Role.Tab) {
          if (!isSelected) {
            XgramHaptics.segmentTick(view)
            tool = item.id
            // A wallpaper shows behind bubbles only; the bubbles' last part has the switches for having them
            host.onPreviewBubbles(item.id == WALLPAPER || (item.id == BUBBLES && part != PART_MORE) || inChats)
          }
        }
        .semantics { contentDescription = name }
        .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(tgxIcon(item.icon), contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
      Text(
        name,
        color = content,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
          .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val width = ((placeable.width + 12.dp.roundToPx()) * open.coerceAtLeast(0f)).roundToInt()
            layout(width, placeable.height) { placeable.placeRelative(8.dp.roundToPx(), 0) }
          }
          .graphicsLayer { alpha = ((open - .4f) / .6f).coerceIn(0f, 1f) }
      )
    }
  }

  // The wallpaper

  @Composable
  private fun Wallpapers() {
    Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 8.dp)) {
      Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        if (tiles.isEmpty()) {
          XgramContainedLoading()
        } else {
          Tiles()
        }
      }
      // The chips scroll sideways when the language makes them longer than a phone is wide; the last one is wider while it is on
      var hasColors by remember { mutableStateOf(host.hasWallpaperColors()) }
      val chips = rememberScrollState()
      LaunchedEffect(hasColors, chips.maxValue) {
        if (hasColors && !isMoving && chips.maxValue in 1 until Int.MAX_VALUE) {
          chips.animateScrollTo(chips.maxValue)
        }
      }
      LaunchedEffect(isMoving) {
        if (isMoving) {
          chips.animateScrollTo(0) // its chip is the second one
        }
      }
      Row(Modifier.fillMaxWidth().horizontalScroll(chips).padding(start = 16.dp, end = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val view = LocalView.current
        // A picture: patterns and colors have nothing to blur, nor has the chat without a wallpaper
        val canBlur = canBlur && remember(tilesVersion) { tiles.none { wallpapers.xgramIsPlain(it) && wallpapers.xgramIsSelected(it) } }
        AssistChip(
          onClick = host::onGallery,
          label = { Text(s(R.string.Gallery)) },
          leadingIcon = { Icon(tgxIcon(R.drawable.baseline_image_24), contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) }
        )
        if (canMove) {
          FilterChip(
            selected = isMoving,
            onClick = {
              XgramHaptics.toggle(view, !isMoving)
              host.onMovePhoto(!isMoving)
            },
            label = { Text(s(R.string.XgramWallpaperMove)) },
            leadingIcon = if (isMoving) {
              { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else {
              null
            }
          )
        }
        FilterChip(
          selected = isBlurred && canBlur,
          onClick = {
            XgramHaptics.toggle(view, !isBlurred)
            isBlurred = !isBlurred
            host.onBlur()
          },
          enabled = canBlur,
          label = { Text(s(R.string.ChatBackgroundBlur)) },
          leadingIcon = if (isBlurred && canBlur) {
            { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
          } else {
            null
          }
        )
        // The messages take the colors of what is behind them; every chat with a wallpaper of its own has its own
        val hasWallpaper = remember(tilesVersion) { tiles.none { wallpapers.xgramIsPlain(it) && wallpapers.xgramIsSelected(it) } }
        FilterChip(
          selected = hasColors && hasWallpaper,
          onClick = {
            hasColors = !hasColors
            XgramHaptics.toggle(view, hasColors)
            host.setWallpaperColors(hasColors)
            host.onStyleChanged(false)
          },
          enabled = hasWallpaper,
          label = { Text(s(R.string.XgramWallpaperColors)) },
          leadingIcon = if (hasColors && hasWallpaper) {
            { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
          } else {
            null
          }
        )
      }
    }
  }

  @Composable
  private fun Tiles() {
    val first = remember { tiles.indexOfFirst { wallpapers.xgramIsSelected(it) }.coerceAtLeast(0) }
    val state = rememberCarouselState(initialItem = first) { tiles.size }
    HorizontalMultiBrowseCarousel(
      state = state,
      preferredItemWidth = 100.dp,
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)),
      itemSpacing = 8.dp,
      minSmallItemWidth = 28.dp,
      maxSmallItemWidth = 44.dp
    ) { index ->
      tiles.getOrNull(index)?.let { Tile(it) }
    }
  }

  /** The picked one has a frame and a check on a cookie, as the picked color and avatar shape do. */
  @Composable
  private fun CarouselItemScope.Tile(wallpaper: TGBackground) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val isPicked = remember(wallpaper, tilesVersion) { wallpapers.xgramIsSelected(wallpaper) }
    val isPlain = remember(wallpaper, tilesVersion) { wallpapers.xgramIsPlain(wallpaper) }
    val picked by animateFloatAsState(if (isPicked) 1f else 0f, motion.fastSpatialSpec(), label = "xgramTile")
    val shape = TILE // the same for all of them: the carousel keeps the clip a tile had first
    val name = when {
      isPlain -> s(if (XgramAmoled.isBlackActive()) R.string.XgramPureBlack else R.string.XgramWallpaperNone)
      wallpaper.isCustom -> s(R.string.Gallery)
      else -> s(R.string.XgramWallpaper)
    }
    val info = carouselItemDrawInfo
    Box(
      Modifier
        .fillMaxSize()
        .maskClip(shape)
        .then(if (picked > .05f) Modifier.maskBorder(BorderStroke((3f * picked.coerceIn(0f, 1f)).dp, scheme.primary), shape) else Modifier) // 0 wide it is still a hairline
        .selectable(selected = isPicked, role = Role.RadioButton) {
          XgramHaptics.segmentTick(view)
          wallpapers.xgramPick(wallpaper)
        }
        .clearAndSetSemantics { contentDescription = name }, // the view inside is not for TalkBack: walking through it never ended
      contentAlignment = Alignment.Center
    ) {
      when {
        wallpaper.isCustom && !isPicked -> Labelled(R.drawable.baseline_image_24, name, scheme.tertiaryContainer, scheme.onTertiaryContainer)
        isPlain -> Labelled(if (isPicked) 0 else R.drawable.baseline_block_24, name, scheme.surface, scheme.onSurfaceVariant)
        else -> Picture(wallpaper)
      }
      if (picked > 0f) {
        Box(Modifier.graphicsLayer {
          translationX = info.maskRect.center.x - info.maxSize / 2f // the ones at the edges are cut by the carousel
          val fit = ((info.maskRect.width - 12.dp.toPx()) / 48.dp.toPx()).coerceIn(0f, 1f) // whole on a narrow one too
          scaleX = picked * fit
          scaleY = picked * fit
        }) {
          MorphBox(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, isPicked, scheme.primary, Modifier.size(48.dp)) {
            Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(24.dp))
          }
        }
      }
    }
  }

  @Composable
  private fun CarouselItemScope.Labelled(@DrawableRes icon: Int, name: String, color: Color, content: Color) {
    Box(Modifier.fillMaxSize().background(color), contentAlignment = Alignment.Center) {
      val info = carouselItemDrawInfo
      Column(
        Modifier.graphicsLayer {
          translationX = info.maskRect.center.x - info.maxSize / 2f
          // Its words go before the tile is too narrow for them
          alpha = ((info.maskRect.width / info.maxSize - .55f) / .3f).coerceIn(0f, 1f)
        },
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        if (icon != 0) {
          Icon(tgxIcon(icon), contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
          Spacer(Modifier.height(8.dp))
        } else {
          Spacer(Modifier.height(72.dp)) // the check is there
        }
        Text(name, color = content, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(84.dp))
      }
    }
  }

  /** Drawn as the chat draws it, by Telegram X's own tile. */
  @Composable
  private fun Picture(wallpaper: TGBackground) {
    key(wallpaper) {
      AndroidView(
        factory = { context ->
          WallpaperAdapter.WallpaperView(context).apply {
            xgramOnlyContent()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            setWallpaper(wallpaper, false, false)
            attach()
          }
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.performDestroy() }
      )
    }
  }

  // The sizes

  @Composable
  private fun Sizes() {
    val settings = XgramSettings.instance()
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      val fonts = Settings.CHAT_FONT_SIZES
      Stops(s(R.string.XgramStyleText), R.drawable.xgram_r5_chat_text_size_24, fonts.size, { fonts.indexOfClosest(Settings.instance().chatFontSize) }, { fonts[it].roundToInt().toString() }) {
        if (Settings.instance().setChatFontSize(fonts[it])) {
          host.onStyleChanged(false)
        }
      }
      val stickers = XgramChatLook.STICKER_SCALES
      Stops(s(R.string.XgramStyleStickers), R.drawable.deproko_baseline_stickers_24, stickers.size, { stickers.indexOfClosest(settings.stickerScale()) }, { XgramChatLook.percent(stickers[it]) }) {
        settings.setStickerScale(stickers[it])
        host.onStyleChanged(false)
      }
      val emoji = XgramChatLook.EMOJI_SCALES
      Stops(s(R.string.XgramStyleEmoji), R.drawable.baseline_emoticon_outline_24, emoji.size, { emoji.indexOfClosest(XgramChatLook.emojiScale()) }, { XgramChatLook.emojiText(emoji[it]) }) {
        host.onStyleChanged(XgramChatLook.setEmojiScale(emoji[it]))
      }
    }
  }

  private fun FloatArray.indexOfClosest(value: Float): Int = indices.minBy { abs(this[it] - value) }

  private fun IntArray.indexOfClosest(value: Int): Int = indices.minBy { abs(this[it] - value) }

  /** A setting with a few values: its name, the value, and the slider the photo editor has. The chat above follows the finger. */
  @Composable
  private fun Stops(
    name: String, @DrawableRes icon: Int, count: Int, get: () -> Int, text: (Int) -> String,
    modifier: Modifier = Modifier, version: Int = this.version, onPick: (Int) -> Unit
  ) {
    val view = LocalView.current
    var at by remember(version) { mutableIntStateOf(get()) }
    var position by remember(version) { mutableFloatStateOf(at.toFloat()) }
    Column(modifier) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(text(at), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
      }
      ThickSlider(
        key = name.hashCode(), value = position, range = 0f..(count - 1).toFloat(), isCentered = false, height = 28.dp, iconRes = icon,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = text(at) }, label = name
      ) { value, isDone ->
        val index = value.roundToInt().coerceIn(0, count - 1)
        position = if (isDone) index.toFloat() else value
        if (index != at) {
          at = index
          XgramHaptics.segmentTick(view) // one on each stop
          onPick(index)
        }
      }
    }
  }

  // The bubbles

  /** Their shape, the line around them, and where they are: one at a time, each with room. */
  @Composable
  private fun Bubbles() {
    val view = LocalView.current
    val motion = MaterialTheme.motionScheme
    Column(Modifier.fillMaxSize().padding(top = 10.dp)) {
      ConnectedButtons(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup()) {
        intArrayOf(PART_SHAPE, PART_OUTLINE, PART_MORE).forEach {
          ToggleButton(
            checked = part == it,
            onCheckedChange = { _ ->
              if (part != it) {
                part = it
                XgramHaptics.segmentTick(view)
                host.onPreviewBubbles(it != PART_MORE || inChats)
              }
            },
            modifier = Modifier.semantics {
              role = Role.Tab
              selected = part == it
            },
            contentPadding = PaddingValues(horizontal = 6.dp),
            colors = ToggleButtonDefaults.colors(containerColor = tileColor), // the card has the other one's
            shapes = when (it) {
              PART_SHAPE -> ButtonGroupDefaults.connectedLeadingButtonShapes()
              PART_OUTLINE -> ButtonGroupDefaults.connectedMiddleButtonShapes()
              else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
          ) {
            Text(s(when (it) {
              PART_SHAPE -> R.string.XgramStyleShape
              PART_OUTLINE -> R.string.XgramStyleOutline
              else -> R.string.XgramSelMore
            }), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      AnimatedContent(
        targetState = part,
        modifier = Modifier.fillMaxWidth().weight(1f),
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
        label = "xgramBubblePart"
      ) { shown ->
        when (shown) {
          PART_SHAPE -> BubbleShapes()
          PART_OUTLINE -> BubbleOutline()
          else -> BubblePlaces()
        }
      }
    }
  }

  @Composable
  private fun BubbleShapes() {
    val settings = XgramSettings.instance()
    var picked by remember(version) { mutableIntStateOf(XgramBubbleShape.picked()) }
    var corners by remember { mutableIntStateOf(0) }
    var look by remember { mutableIntStateOf(0) }
    val onShape = {
      picked = XgramBubbleShape.picked()
      look++
      onBubble()
    }
    Column(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      ShapeStrip(picked, look) {
        XgramBubbleShape.pick(it)
        version++ // the corners, and whether there is a tail, are the shape's
        onBubble()
      }
      val radii = XgramChatLook.BUBBLE_RADII
      Stops(
        s(R.string.XgramStyleCorners), 0, radii.size, { radii.indexOfClosest(XgramBubbleShape.radius().roundToInt()) }, { XgramChatLook.radiusText(radii[it]) },
        Modifier.padding(horizontal = 20.dp)
      ) {
        settings.setBubbleRadius(radii[it])
        corners++ // the ones between messages follow in some shapes
        onShape()
      }
      Stops(
        s(R.string.XgramStyleCornersBetween), 0, radii.size, { radii.indexOfClosest(XgramBubbleShape.merged().roundToInt()) }, { XgramChatLook.radiusText(radii[it]) },
        Modifier.padding(horizontal = 20.dp), version = version * 1000 + corners
      ) {
        settings.setBubbleMergeRadius(radii[it])
        onShape()
      }
    }
  }

  @Composable
  private fun BubbleOutline() {
    val settings = XgramSettings.instance()
    var colors by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      val lines = XgramBubbleShape.LINES
      Stops(
        s(R.string.XgramBubbleOutline), 0, lines.size, { lines.indexOfClosest(settings.bubbleLine()) }, { XgramChatLook.lineText(lines[it]) },
        Modifier.padding(horizontal = 20.dp)
      ) {
        XgramBubbleShape.pickLine(lines[it])
        colors++ // none while it is off
        onBubble()
      }
      LineColors(R.string.XgramStyleLineIn, false, version * 1000 + colors)
      LineColors(R.string.XgramStyleLineOut, true, version * 1000 + colors)
    }
  }

  /** The outline's colors, for your messages or everyone else's; the picked one's name is beside the title. */
  @Composable
  private fun LineColors(@StringRes title: Int, isOutgoing: Boolean, version: Int) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    var picked by remember(version) { mutableIntStateOf(XgramBubbleShape.pickedLineColor(isOutgoing)) }
    val colors = XgramBubbleShape.LINE_COLORS
    Column(Modifier.fillMaxWidth()) {
      Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(s(title), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(s(XgramBubbleShape.nameOfLine(picked)), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
      }
      val scroll = rememberScrollState()
      ScrollToPicked(scroll, colors.indexOf(picked), 40.dp, 20.dp)
      Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { color ->
          key(color) {
            val shown = when (color) {
              XgramBubbleShape.LINE_NONE -> null
              XgramBubbleShape.LINE_PLAIN -> listOf(scheme.onSurface.copy(alpha = .3f).compositeOver(tileColor))
              else -> listOf(Color(XgramBubbleShape.lineColor(color, isOutgoing, 0)))
            }
            ColorSwatch(shown, picked == color, true, 40.dp, s(title) + ": " + s(XgramBubbleShape.nameOfLine(color)), tileColor) {
              if (picked != color) {
                val wasOff = XgramSettings.instance().bubbleLine() == 0
                picked = color
                XgramHaptics.segmentTick(view)
                XgramBubbleShape.pickLineColor(isOutgoing, color)
                if (wasOff != (XgramSettings.instance().bubbleLine() == 0)) {
                  this@XgramChatStylePanel.version++ // the outline came on, or nothing is left of it
                }
                onBubble()
              }
            }
          }
        }
      }
    }
  }

  /** A row that is longer than the card opens where the picked one shows, and goes there when another one is picked. */
  @Composable
  private fun ScrollToPicked(scroll: ScrollState, index: Int, item: Dp, edge: Dp) {
    val density = LocalDensity.current
    val wasShown = remember { BooleanArray(1) }
    LaunchedEffect(index, item) {
      val isOpening = !wasShown[0]
      wasShown[0] = true
      if (index < 0) {
        return@LaunchedEffect
      }
      val width = snapshotFlow { scroll.viewportSize }.first { it > 0 }
      val target = with(density) {
        val start = (edge + (item + 8.dp) * index).roundToPx()
        val end = start + item.roundToPx()
        val around = (item / 2 + 8.dp).roundToPx() // with some of the next one, so that it is clear there are more
        when {
          start - around < scroll.value -> start - around
          end + around > scroll.value + width -> end + around - width
          else -> return@LaunchedEffect
        }.coerceAtLeast(0)
      }
      if (isOpening) {
        scroll.scrollTo(target)
      } else {
        scroll.animateScrollTo(target)
      }
    }
  }

  @Composable
  private fun BubblePlaces() {
    val settings = XgramSettings.instance()
    Column(Modifier.fillMaxSize().padding(horizontal = EDGE.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
      SwitchLine(R.string.XgramBubbleTail, 0, 52, { settings.bubbleTail() }) {
        settings.setBubbleTail(it)
        onBubble()
      }
      SwitchLine(R.string.XgramBubblesChats, 0, 52, { inChats }) {
        inChats = it
        host.onPreviewBubbles(it)
      }
      SwitchLine(R.string.XgramBubblesChannels, 0, 52, { inChannels }) {
        inChannels = it
        host.onPreviewBubbles(it)
      }
    }
  }

  /**
   * The ready shapes, each as two messages in a row with its name; the row scrolls where they don't all fit. Corners set by
   * hand are the first one then, "Your own", which follows them ([look] counts the changes).
   */
  @Composable
  private fun ShapeStrip(picked: Int, look: Int, onPick: (Int) -> Unit) {
    val shapes = if (picked == XgramBubbleShape.NONE) intArrayOf(XgramBubbleShape.NONE) + XgramBubbleShape.ALL else XgramBubbleShape.ALL
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val fitting = (maxWidth - 32.dp - 8.dp * (shapes.size - 1)) / shapes.size
      val width = if (fitting >= 72.dp) fitting else 88.dp
      val scroll = rememberScrollState()
      ScrollToPicked(scroll, shapes.indexOf(picked), width, 16.dp)
      Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shapes.forEach { shape ->
          key(shape) {
            ShapeTile(shape, picked == shape, width, if (shape == XgramBubbleShape.NONE) look else 0) {
              if (shape != XgramBubbleShape.NONE) {
                onPick(shape)
              }
            }
          }
        }
      }
    }
  }

  /** As the tile of an avatar shape: rounder when it is picked, less round under a finger. */
  @Composable
  private fun ShapeTile(shape: Int, isPicked: Boolean, width: Dp, look: Int, onPick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (isPressed) 12.dp else if (isPicked) 28.dp else 18.dp, motion.fastSpatialSpec(), label = "xgramBubbleCorner")
    val container by animateColorAsState(if (isPicked) scheme.primaryContainer else tileColor, motion.fastEffectsSpec(), label = "xgramBubbleTile")
    val content by animateColorAsState(if (isPicked) scheme.onPrimaryContainer else scheme.primary, motion.fastEffectsSpec(), label = "xgramBubbleShape")
    val text by animateColorAsState(if (isPicked) scheme.onPrimaryContainer else scheme.onSurfaceVariant, motion.fastEffectsSpec(), label = "xgramBubbleName")
    val path = remember { Path() }
    val rect = remember { RectF() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val words = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Column(
      Modifier
        .width(width)
        .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
        .background(container)
        .selectable(isPicked, source, ripple(), role = Role.RadioButton) {
          XgramHaptics.segmentTick(view)
          onPick()
        }
        .padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 7.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
      key(look) { // drawn again with each change by hand
        Canvas(Modifier.fillMaxWidth().height(60.dp)) {
          paint.color = content.toArgb()
          words.color = container.toArgb()
          XgramBubbleShape.drawSample(drawContext.canvas.nativeCanvas, shape, size.width, size.height, path, rect, paint, words)
        }
      }
      Text(s(XgramBubbleShape.nameOf(shape)), style = MaterialTheme.typography.labelMedium, color = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }

  /** The shape of the bubbles changed: they show, also when chats are without them (channels may have them). */
  private fun onBubble() {
    host.onPreviewBubbles(true)
    host.onStyleChanged(false)
  }

  /** A switch and what it does; [info] 0: the name says it. Its highlight has the card's corners, so it keeps [EDGE] from the sides. */
  @Composable
  private fun SwitchLine(@StringRes name: Int, @StringRes info: Int, height: Int, get: () -> Boolean, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    var isOn by remember(version) { mutableStateOf(get()) }
    val change: (Boolean) -> Unit = {
      isOn = it
      XgramHaptics.toggle(view, it)
      onChange(it)
    }
    Row(Modifier.fillMaxWidth().clip(LINE).toggleable(isOn, role = Role.Switch, onValueChange = change).height(height.dp).padding(horizontal = (20f - EDGE).dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(s(name), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (info != 0) {
          Text(s(info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
      }
      Switch(checked = isOn, onCheckedChange = null, thumbContent = { // the whole line is the switch
        Icon(tgxIcon(if (isOn) R.drawable.baseline_check_24 else R.drawable.baseline_close_24), contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize))
      })
    }
  }

  // The avatars: their shape, which message has one, and the round buttons that go with them

  @Composable
  private fun Avatars() {
    val settings = XgramSettings.instance()
    val view = LocalView.current
    var place by remember(version) { mutableIntStateOf(if (settings.avatarInline()) IN_BUBBLE else if (settings.avatarAtLastMessage()) AT_LAST else AT_FIRST) }
    Column(Modifier.fillMaxSize().padding(top = 14.dp, bottom = EDGE.dp), verticalArrangement = Arrangement.SpaceBetween) {
      AvatarShapeStrip { corners ->
        settings.setAvatarCorners(corners)
        host.onStyleChanged(false)
        XgramUi.invalidateAll(context) // every other avatar on the screen (two panes)
      }
      Text(s(R.string.XgramStyleAvatarsInfo), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 20.dp))
      ConnectedButtons(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        intArrayOf(AT_FIRST, AT_LAST, IN_BUBBLE).forEach {
          ToggleButton(
            checked = place == it,
            onCheckedChange = { _ ->
              if (place != it) {
                place = it
                XgramHaptics.segmentTick(view)
                settings.setAvatarAtLastMessage(it == AT_LAST)
                settings.setAvatarInline(it == IN_BUBBLE)
                host.onPreviewBubbles(true) // only bubbles have a choice
                host.onStyleChanged(false)
              }
            },
            modifier = Modifier.semantics { role = Role.RadioButton },
            contentPadding = PaddingValues(horizontal = 6.dp),
            colors = ToggleButtonDefaults.colors(containerColor = tileColor), // the card has the other one's
            shapes = when (it) {
              AT_FIRST -> ButtonGroupDefaults.connectedLeadingButtonShapes()
              AT_LAST -> ButtonGroupDefaults.connectedMiddleButtonShapes()
              else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            }
          ) {
            Text(s(when (it) {
              AT_FIRST -> R.string.XgramStyleAvatarFirst
              AT_LAST -> R.string.XgramStyleAvatarLast
              else -> R.string.XgramStyleAvatarInside
            }), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      Column(Modifier.padding(horizontal = EDGE.dp)) {
        SwitchLine(R.string.XgramAvatarTint, 0, 48, { settings.avatarTint() }) {
          settings.setAvatarTint(it)
          host.onStyleChanged(false)
          XgramUi.invalidateAll(context)
        }
        SwitchLine(R.string.XgramChatFabsAvatarShape, 0, 48, { settings.chatFabsAvatarShape() }) {
          settings.setChatFabsAvatarShape(it)
          XgramUi.invalidateAll(context)
        }
      }
    }
  }

  // When a message was sent

  @Composable
  private fun Time() {
    val settings = XgramSettings.instance()
    val row = timeRow(LocalDensity.current.fontScale).roundToInt()
    Column(Modifier.fillMaxSize().padding(EDGE.dp)) {
      SwitchLine(R.string.XgramShowSeconds, R.string.XgramShowSecondsSub, row, { settings.showSeconds() }) {
        settings.setShowSeconds(it)
        host.onPreviewBubbles(inChats)
        host.onStyleChanged(true)
      }
      SwitchLine(R.string.XgramHideMediaTime, R.string.XgramHideMediaTimeSub, row, { settings.hideMediaTime() }) {
        settings.setHideMediaTime(it)
        host.onPreviewBubbles(true) // it is about bubbles only
        host.onStyleChanged(true)
        XgramUi.invalidateAll(context)
      }
      SwitchLine(R.string.XgramPlainTimeBottom, R.string.XgramStylePlainTimeInfo, row, { settings.plainTimeAtBottom() }) {
        settings.setPlainTimeAtBottom(it)
        host.onPreviewBubbles(false) // and this about plain messages
        host.onStyleChanged(true)
      }
    }
  }
}

/** The page: a chat that shows how messages look, with these controls; [tool]: what it opens with. */
internal fun chatStyle(context: Context, tdlib: Tdlib, tool: Int): MessagesController {
  val c = MessagesController(context, tdlib)
  c.setArguments(MessagesController.Arguments(MessagesController.PREVIEW_MODE_WALLPAPER, null, null).also { it.xgramStyleTool = tool })
  return c
}

private val TILE = RoundedCornerShape(24.dp)
/** The card's 28dp corners, 8dp further in. */
private val LINE = RoundedCornerShape(20.dp)

/** What is picked from on the card. The card has the highest container on the black theme already: a step over it there. */
private val tileColor: Color
  @Composable @ReadOnlyComposable get() {
    val scheme = MaterialTheme.colorScheme
    val card = menuContainerColor
    return if (card == scheme.surfaceContainerHighest) scheme.onSurface.copy(alpha = .1f).compositeOver(card) else scheme.surfaceContainerHighest
  }

private const val AT_FIRST = 0
private const val AT_LAST = 1
private const val IN_BUBBLE = 2
