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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramChatLook
import com.fahadali.xgram.compose.theme.XgramM3Theme
import com.fahadali.xgram.compose.ui.XgramContainedLoading
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.editor.MorphBox
import com.fahadali.xgram.editor.ThickSlider
import com.fahadali.xgram.editor.pageSurface
import kotlin.math.abs
import kotlin.math.roundToInt
import me.vkryl.android.widget.FrameLayoutFix
import org.thunderdog.challegram.R
import org.thunderdog.challegram.component.chat.WallpaperAdapter
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.theme.TGBackground
import org.thunderdog.challegram.theme.Theme
import org.thunderdog.challegram.unsorted.Settings

/**
 * Chat style (Appearance), with Expressive design: over a chat that shows every change as it is made lie a card with the
 * controls and a toolbar with what they are for: the wallpaper, the sizes of text, stickers and emoji, the bubbles, and where
 * the avatars are. It is one page for what were two (Wallpaper and Message style), built as the photo editor's controls are.
 * [isOneChat]: the wallpaper of one chat (from its profile), so only the wallpapers, without the toolbar.
 */
@SuppressLint("ViewConstructor")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
class XgramChatStylePanel(
  context: Context, private val host: Host, private val wallpapers: WallpaperAdapter, startTool: Int, private val isOneChat: Boolean
) : FrameLayoutFix(context) {
  interface Host {
    /** The messages look different now; [reload]: they have to be made again. */
    fun onStyleChanged(reload: Boolean)
    fun onBlur()
    fun onGallery()
  }

  companion object {
    const val WALLPAPER = 0
    const val SIZES = 1
    const val BUBBLES = 2
    const val AVATARS = 3

    private const val CARD = 232f
    private const val BAR = 64f
    private const val GAP = 8f
  }

  private class Tool(val id: Int, @param:DrawableRes val icon: Int, @param:StringRes val name: Int)

  private val tools = listOf(
    Tool(WALLPAPER, R.drawable.baseline_image_24, R.string.XgramWallpaper),
    Tool(SIZES, R.drawable.xgram_r5_chat_text_size_24, R.string.XgramStyleSizes),
    Tool(BUBBLES, R.drawable.baseline_chat_bubble_24, R.string.XgramStyleBubbles),
    Tool(AVATARS, R.drawable.baseline_account_circle_24, R.string.XgramStyleAvatars)
  )

  private var tool by mutableIntStateOf(if (isOneChat) WALLPAPER else startTool)
  /** The settings were changed elsewhere (Reset in the menu). */
  private var version by mutableIntStateOf(0)
  private var tiles by mutableStateOf<List<TGBackground>>(emptyList())
  private var tilesVersion by mutableIntStateOf(0)
  private var isBlurred by mutableStateOf(false)
  private var canBlur by mutableStateOf(false)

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

  fun setBlur(isBlurred: Boolean, canBlur: Boolean) {
    this.isBlurred = isBlurred
    this.canBlur = canBlur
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
    Surface(
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .widthIn(max = 560.dp)
        .fillMaxWidth()
        .height(CARD.dp)
        .pointerInput(Unit) { } // not to the chat under it
        .pageSurface(shape, menuContainerColor),
      shape = shape,
      color = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      val motion = MaterialTheme.motionScheme
      AnimatedContent(
        targetState = tool,
        transitionSpec = {
          (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = .94f)) togetherWith fadeOut(motion.fastEffectsSpec())
        },
        label = "xgramStyleCard"
      ) { shown ->
        when (shown) {
          WALLPAPER -> Wallpapers()
          SIZES -> Sizes()
          BUBBLES -> Bubbles()
          else -> Avatars()
        }
      }
    }
  }

  // The toolbar, as the photo editor's

  @Composable
  private fun Toolbar() {
    HorizontalFloatingToolbar(
      expanded = true,
      colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = Color.Transparent,
        toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
      ),
      contentPadding = PaddingValues(horizontal = 8.dp),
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
          }
        }
        .semantics { contentDescription = name }
        .padding(horizontal = 14.dp),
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
      Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val view = LocalView.current
        // A picture: patterns and colors have nothing to blur, nor has the chat without a wallpaper
        val canBlur = canBlur && remember(tilesVersion) { tiles.none { wallpapers.xgramIsPlain(it) && wallpapers.xgramIsSelected(it) } }
        if (!isOneChat) {
          AssistChip(
            onClick = host::onGallery,
            label = { Text(s(R.string.Gallery)) },
            leadingIcon = { Icon(tgxIcon(R.drawable.baseline_image_24), contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) }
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
  private fun Stops(name: String, @DrawableRes icon: Int, count: Int, get: () -> Int, text: (Int) -> String, onPick: (Int) -> Unit) {
    val view = LocalView.current
    var at by remember(version) { mutableIntStateOf(get()) }
    var position by remember(version) { mutableFloatStateOf(at.toFloat()) }
    Column {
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

  @Composable
  private fun Bubbles() {
    val settings = XgramSettings.instance()
    val view = LocalView.current
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      val radii = XgramChatLook.BUBBLE_RADII
      Stops(s(R.string.XgramStyleCorners), 0, radii.size, { radii.indexOfClosest(settings.bubbleRadius()) }, { XgramChatLook.radiusText(radii[it]) }) {
        settings.setBubbleRadius(radii[it])
        host.onStyleChanged(false)
      }
      Stops(s(R.string.XgramStyleCornersBetween), 0, radii.size, { radii.indexOfClosest(settings.bubbleMergeRadius()) }, { XgramChatLook.radiusText(radii[it]) }) {
        settings.setBubbleMergeRadius(radii[it])
        host.onStyleChanged(false)
      }
      var tail by remember(version) { mutableStateOf(settings.bubbleTail()) }
      val change: (Boolean) -> Unit = {
        tail = it
        settings.setBubbleTail(it)
        XgramHaptics.toggle(view, it)
        host.onStyleChanged(false)
      }
      Row(Modifier.fillMaxWidth().height(48.dp).toggleable(tail, role = Role.Switch, onValueChange = change), verticalAlignment = Alignment.CenterVertically) {
        Text(s(R.string.XgramBubbleTail), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(checked = tail, onCheckedChange = change, thumbContent = {
          Icon(tgxIcon(if (tail) R.drawable.baseline_check_24 else R.drawable.baseline_close_24), contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize))
        })
      }
    }
  }

  // Where the avatars are

  @Composable
  private fun Avatars() {
    val settings = XgramSettings.instance()
    val view = LocalView.current
    var place by remember(version) { mutableIntStateOf(if (settings.avatarInline()) IN_BUBBLE else if (settings.avatarAtLastMessage()) AT_LAST else AT_FIRST) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp)) {
      Text(s(R.string.XgramStyleAvatarsInfo), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 4.dp))
      Row(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        intArrayOf(AT_FIRST, AT_LAST, IN_BUBBLE).forEach {
          AvatarPlace(it, isOn = place == it, name = s(when (it) {
            AT_FIRST -> R.string.XgramStyleAvatarFirst
            AT_LAST -> R.string.XgramStyleAvatarLast
            else -> R.string.XgramStyleAvatarInside
          }), Modifier.weight(1f)) {
            if (place != it) {
              place = it
              XgramHaptics.segmentTick(view)
              settings.setAvatarAtLastMessage(it == AT_LAST)
              settings.setAvatarInline(it == IN_BUBBLE)
              host.onStyleChanged(false)
            }
          }
        }
      }
    }
  }

  @Composable
  private fun AvatarPlace(place: Int, isOn: Boolean, name: String, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(if (isOn) 32.dp else 16.dp, motion.fastSpatialSpec(), label = "xgramAvatarPlace")
    val container by animateColorAsState(if (isOn) scheme.secondaryContainer else if (XgramAmoled.isActive()) scheme.onSurface.copy(alpha = .1f) else scheme.surfaceContainerHighest, motion.fastEffectsSpec(), label = "xgramAvatarPlaceColor")
    val bubble = if (isOn) scheme.onSecondaryContainer.copy(alpha = .3f) else scheme.onSurfaceVariant.copy(alpha = .3f)
    val avatar = if (isOn) scheme.primary else scheme.onSurfaceVariant
    Column(
      modifier.fillMaxSize().clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(container).selectable(selected = isOn, role = Role.RadioButton, onClick = onClick).padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Canvas(Modifier.fillMaxWidth().weight(1f)) { drawPlace(place, bubble, avatar, layoutDirection == LayoutDirection.Rtl) }
      Text(name, style = MaterialTheme.typography.labelMedium, color = if (isOn) scheme.onSecondaryContainer else scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
  }
}

private val TILE = RoundedCornerShape(24.dp)

private const val AT_FIRST = 0
private const val AT_LAST = 1
private const val IN_BUBBLE = 2

/** Three messages of one sender, and the avatar where it would be. */
private fun DrawScope.drawPlace(place: Int, bubble: Color, avatar: Color, rtl: Boolean) {
  val gap = 4.dp.toPx()
  val height = ((size.height - gap * 2f) / 3f).coerceAtMost(26.dp.toPx())
  val top = (size.height - height * 3f - gap * 2f) / 2f
  val column = if (place == IN_BUBBLE) 0f else height + gap
  val round = CornerRadius(height * .36f)
  floatArrayOf(.78f, 1f, .62f).forEachIndexed { index, part ->
    val y = top + (height + gap) * index
    val width = (size.width - column) * part
    drawRoundRect(bubble, Offset(if (rtl) size.width - column - width else column, y), Size(width, height), round)
    val hasAvatar = when (place) {
      AT_LAST -> index == 2
      else -> index == 0
    }
    if (hasAvatar) {
      val radius = if (place == IN_BUBBLE) height * .3f else height / 2f
      val x = if (place == IN_BUBBLE) height * .5f else height / 2f
      drawCircle(avatar, radius, Offset(if (rtl) size.width - x else x, y + height / 2f))
    }
  }
}
