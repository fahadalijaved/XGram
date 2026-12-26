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
package com.fahadali.xgram.editor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.appearance.XgramFrost
import com.fahadali.xgram.appearance.XgramIconPack
import com.fahadali.xgram.compose.XgramComposeFlags
import com.fahadali.xgram.compose.XgramComposeOwner
import com.fahadali.xgram.compose.theme.XgramM3Theme
import com.fahadali.xgram.compose.ui.s
import kotlin.math.abs
import kotlin.math.roundToInt
import me.vkryl.android.widget.FrameLayoutFix
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.mediaview.data.FiltersState
import org.thunderdog.challegram.theme.ColorId
import org.thunderdog.challegram.theme.Theme

/**
 * The photo editor's controls with Expressive design: close, undo, redo and Done at the top; at the bottom one floating
 * toolbar with every tool (crop, adjust, draw, text, sticker, cut out; a video: crop, quality) and over it a card with
 * what the tool of now has. Built of Material 3's newest parts: the floating toolbar, connected button groups that morph,
 * the thick sliders with their centred track, the shape library and its morphs, the expressive springs.
 *
 * It only shows and asks: MediaViewController keeps the photo, the tools' state and their engines (the same as with the
 * classic design, whose controls stay as they were) and sets what is shown here.
 */
@SuppressLint("ViewConstructor")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
class XgramEditorPanel(context: Context, private val host: Host) : FrameLayoutFix(context) {
  interface Host {
    fun onEditorTool(tool: Int)
    fun onEditorCancel()
    fun onEditorDone()
    fun onEditorUndo()
    fun onEditorRedo()
    /** Undo was held: all of the drawing goes. */
    fun onEditorClear()
    fun onEditorRatio(index: Int)
    fun onEditorRotate()
    fun onEditorMirror()
    fun onEditorReset()
    fun onEditorStraighten(degrees: Float, isDone: Boolean)
    fun onEditorAdjust(key: Int, value: Int, isDone: Boolean)
    fun onEditorTint(key: Int, colorId: Int)
    fun onEditorBrush(tool: Int)
    fun onEditorShape(shape: Int)
    fun onEditorColor(color: Int, hue: Float)
    fun onEditorSize(value: Float, isDone: Boolean)
    fun onEditorCutout(item: Int)
    fun onEditorTolerance(value: Float, isDone: Boolean)
    fun onEditorQuality(index: Int)
  }

  companion object {
    const val TOOL_CROP = 0
    const val TOOL_ADJUST = 1
    const val TOOL_DRAW = 2
    const val TOOL_TEXT = 3
    const val TOOL_STICKER = 4
    const val TOOL_CUTOUT = 5
    const val TOOL_QUALITY = 6

    private const val BAR = 64f
    private const val CARD = 176f
    /** One row that scrolls, in a short window (a phone in landscape): the photo keeps most of it. */
    private const val CARD_SHORT = 72f
    private const val GAP = 8f
    private const val SHORT_WINDOW = 520f
    private val TOOL_PADDINGS = listOf(12.dp, 10.dp, 8.dp)
    const val TOP = 64f
    /** What close, undo and redo take at the start in a short and wide window, with some room; Done takes less at the end. */
    private const val CORNER = 184f

    /** Short and wide, a phone in landscape: the tools and the card share one row, so that the photo gets the height. */
    private fun isOneRow(widthDp: Float, heightDp: Float) = heightDp < SHORT_WINDOW && widthDp >= 640f

    /**
     * The dp the controls take at the top and at the bottom of a window of this size, without its bars. With all of them in
     * one row the photo goes up between the buttons at the top, when it is narrow enough: [aspect] is how much longer its
     * long side is.
     */
    @JvmStatic
    fun topDp(widthDp: Float, heightDp: Float, aspect: Float): Float =
      if (isOneRow(widthDp, heightDp) && widthDp - CORNER * 2f >= (heightDp - GAP - bottomDp(widthDp, heightDp)) * aspect) GAP else TOP

    @JvmStatic
    fun bottomDp(widthDp: Float, heightDp: Float): Float =
      if (isOneRow(widthDp, heightDp)) GAP + BAR + GAP else GAP + (if (heightDp < SHORT_WINDOW) CARD_SHORT else CARD) + GAP + BAR + GAP
  }

  // What shows, set by MediaViewController

  var tool by mutableIntStateOf(TOOL_CROP)
  var isVideo by mutableStateOf(false)
  /** A profile photo is only cropped, to a square. */
  var isSquareOnly by mutableStateOf(false)
  var canUndo by mutableStateOf(false)
  var canRedo by mutableStateOf(false)

  var ratios by mutableStateOf(emptyArray<String>())
  var ratio by mutableIntStateOf(0)
  var degrees by mutableFloatStateOf(0f)
  var isMirrored by mutableStateOf(false)
  var canReset by mutableStateOf(false)

  private val adjusted = mutableStateMapOf<Int, Int>()
  private var adjusting by mutableIntStateOf(FiltersState.KEY_ENHANCE)

  var brush by mutableIntStateOf(XgramPaintTools.TOOL_PEN)
  var shape by mutableIntStateOf(XgramPaintTools.SHAPE_RECTANGLE)
  var brushColor by mutableIntStateOf(0xffff3300.toInt())
  var brushHue by mutableFloatStateOf(0f)
  var brushSize by mutableFloatStateOf(.25f)
  private var isMixing by mutableStateOf(false)

  var cutoutMode by mutableIntStateOf(XgramCutoutEditor.MODE_WAND)
  var isCutoutGlobal by mutableStateOf(false)
  var isCutoutSoft by mutableStateOf(false)
  var tolerance by mutableFloatStateOf(.3f)

  var qualityCount by mutableIntStateOf(1)
  var quality by mutableIntStateOf(0)
  var qualityInfo by mutableStateOf("")

  /** Taps do nothing while a tool is on its way in or out, or the photo is being made. */
  var isBusy by mutableStateOf(false)

  private var topInset by mutableIntStateOf(0)
  private var bottomInset by mutableIntStateOf(0)
  private var isShort by mutableStateOf(false)
  private var isOneRow by mutableStateOf(false)
  /** Frosted bars are on: the controls are see-through. */
  private var isGlass by mutableStateOf(XgramFrost.on(context))
  private var themeVersion by mutableIntStateOf(0)

  fun setAdjusted(state: FiltersState) {
    for (item in ADJUSTMENTS) {
      adjusted[item.key] = state.getValue(item.key)
      if (item.tintKey != 0) {
        adjusted[item.tintKey] = state.getValue(item.tintKey)
      }
    }
  }

  fun setInsets(top: Int, bottom: Int) {
    topInset = top
    bottomInset = bottom
  }

  /** The panel opens: from the first page of each tool. */
  fun reset() {
    isMixing = false
    animate().cancel()
    alpha = 1f
    isGlass = XgramFrost.on(context)
    themeVersion++
  }

  private val owner = XgramComposeOwner()
  private val topView = newView { TopBar() }
  private val bottomView = newView { BottomControls() }

  init {
    clipChildren = false
    addView(topView, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
    addView(bottomView, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    owner.moveTo(Lifecycle.State.RESUMED)
    setShown(0f)
  }

  private fun newView(content: @Composable () -> Unit): ComposeView {
    XgramComposeFlags.ensure()
    return ComposeView(context).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner.lifecycle))
      setViewTreeLifecycleOwner(owner)
      setViewTreeViewModelStoreOwner(owner)
      setViewTreeSavedStateRegistryOwner(owner)
      setContent {
        val direction = if (Lang.rtl()) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides direction, LocalGlass provides if (isGlass) this@XgramEditorPanel else null) {
          XgramM3Theme(dark = true, themeVersion = themeVersion) { content() } // over photos the controls are always dark
        }
      }
    }
  }

  /** Faded as it is drawn, not by way of a layer as large as the screen. */
  override fun hasOverlappingRendering() = false

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    val density = resources.displayMetrics.density
    val short = h / density < SHORT_WINDOW
    val oneRow = isOneRow(w / density, h / density)
    if (isShort != short || isOneRow != oneRow) {
      post { // not during the layout that is measuring them
        isShort = short
        isOneRow = oneRow
      }
    }
  }

  /** Back, while a color is being mixed: to the color dots. */
  fun closeMixer(): Boolean {
    val wasMixing = isMixing && tool == TOOL_DRAW
    isMixing = false
    return wasMixing
  }

  /** 0: gone, 1: there. The two halves come from their edges. */
  fun setShown(factor: Float) {
    val alpha = factor.coerceIn(0f, 1f)
    val density = resources.displayMetrics.density
    topView.alpha = alpha
    topView.translationY = -24f * density * (1f - factor)
    bottomView.alpha = alpha
    bottomView.translationY = 48f * density * (1f - factor)
    visibility = if (alpha > 0f) View.VISIBLE else View.INVISIBLE
  }

  /** The text editor lies over it, with controls of its own at the same places. */
  fun setCovered(isCovered: Boolean) {
    animate().alpha(if (isCovered) 0f else 1f).setDuration(if (isCovered) 90L else 180L).start()
  }

  /** While a text or a sticker is dragged the bin takes the controls' place. */
  fun setControlsAlpha(alpha: Float) {
    bottomView.alpha = alpha
    bottomView.visibility = if (alpha > 0f) View.VISIBLE else View.INVISIBLE
  }

  fun destroy() {
    owner.destroy()
  }

  private fun act(action: () -> Unit): () -> Unit = { if (!isBusy) action() }

  // The top

  @Composable
  private fun TopBar() {
    val density = resources.displayMetrics.density
    Row(
      Modifier
        .fillMaxWidth()
        .padding(top = (topInset / density).dp)
        .height(TOP.dp)
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      RoundButton(R.drawable.baseline_close_24, s(R.string.Cancel), corners = ALL_ROUND, onClick = act(host::onEditorCancel))
      Spacer(if (isOneRow) Modifier.width(GAP.dp) else Modifier.weight(1f))
      if (!isVideo) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
          RoundButton(
            R.drawable.baseline_undo_24, s(R.string.XgramEditorUndo), corners = START_ROUND, enabled = canUndo,
            onHold = if (tool == TOOL_DRAW || tool == TOOL_CUTOUT) act(host::onEditorClear) else null, onClick = act(host::onEditorUndo)
          )
          RoundButton(R.drawable.baseline_undo_24, s(R.string.XgramEditorRedo), corners = END_ROUND, enabled = canRedo, isFlipped = true, onClick = act(host::onEditorRedo))
        }
      }
      Spacer(Modifier.weight(1f))
      Button(onClick = act(host::onEditorDone), shapes = ButtonDefaults.shapes(), modifier = Modifier.height(48.dp), contentPadding = PaddingValues(horizontal = 22.dp)) {
        Text(s(R.string.Done), style = MaterialTheme.typography.titleMedium, maxLines = 1)
      }
    }
  }

  // The bottom

  @Composable
  private fun BottomControls() {
    val density = resources.displayMetrics.density
    val around = Modifier.fillMaxWidth().padding(top = GAP.dp, bottom = (bottomInset / density).dp + GAP.dp)
    if (isOneRow) {
      Row(around.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
        Toolbar(Modifier)
        Card(Modifier.weight(1f).height(BAR.dp))
      }
    } else {
      Column(around, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(GAP.dp)) {
        Card(Modifier.padding(horizontal = 12.dp).widthIn(max = if (isShort) 840.dp else 520.dp).fillMaxWidth().height(if (isShort) CARD_SHORT.dp else CARD.dp))
        Toolbar(Modifier.padding(horizontal = 12.dp))
      }
    }
  }

  @Composable
  private fun Card(modifier: Modifier) {
    Surface(
      modifier = modifier
        .pointerInput(Unit) { } // the photo under it gets no touches
        .editorSurface(RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainer),
      shape = RoundedCornerShape(28.dp),
      color = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      val motion = MaterialTheme.motionScheme
      AnimatedContent(
        targetState = if (tool == TOOL_DRAW && isMixing) TOOL_MIX else tool,
        transitionSpec = {
          (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = .94f)) togetherWith fadeOut(motion.fastEffectsSpec())
        },
        label = "xgramEditorCard"
      ) { shown ->
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
          when (shown) {
            TOOL_CROP -> CropCard()
            TOOL_ADJUST -> AdjustCard()
            TOOL_MIX -> MixCard()
            TOOL_CUTOUT -> CutoutCard()
            TOOL_QUALITY -> QualityCard()
            else -> DrawCard()
          }
        }
      }
    }
  }

  @Composable
  private fun Toolbar(modifier: Modifier) {
    val items = if (isVideo) VIDEO_TOOLS else PHOTO_TOOLS
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
      // The name of the tool of now stands beside its icon where it fits, for every tool alike; else the icons get all of it
      val style = MaterialTheme.typography.labelLarge
      val measurer = rememberTextMeasurer()
      val names = items.map { s(it.name) }
      val density = LocalDensity.current
      val widest = remember(names, style, density) { with(density) { names.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() } + 12.dp }
      val room = maxWidth - 16.dp - 24.dp * items.size
      val named = if (isOneRow) null else TOOL_PADDINGS.firstOrNull { it * 2 * items.size + widest <= room }
      val padding = named ?: (room / (2 * items.size)).coerceIn(4.dp, 12.dp)
      HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
          toolbarContainerColor = Color.Transparent,
          toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.height(BAR.dp).editorSurface(CircleShape, MaterialTheme.colorScheme.surfaceContainerHigh),
        expandedShadowElevation = 0.dp
      ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
          items.forEach { ToolButton(it, isSelected = tool == it.tool, padding = padding, isNamed = named != null) }
        }
      }
    }
  }

  @Composable
  private fun ToolButton(item: ToolItem, isSelected: Boolean, padding: Dp, isNamed: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val container by animateColorAsState(if (isSelected) selectedColor() else selectedColor().copy(alpha = 0f), motion.fastEffectsSpec(), label = "xgramTool")
    val content by animateColorAsState(if (isSelected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, motion.fastEffectsSpec(), label = "xgramToolIcon")
    val open by animateFloatAsState(if (isSelected && isNamed) 1f else 0f, motion.defaultSpatialSpec(), label = "xgramToolOpen")
    val name = s(item.name)
    Row(
      Modifier
        .height(48.dp)
        .clip(CircleShape)
        .background(container)
        .selectable(selected = isSelected, role = Role.Tab, onClick = act { if (!isSelected) host.onEditorTool(item.tool) })
        .semantics { contentDescription = name }
        .padding(horizontal = padding),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(icon(item.icon), contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
      // The name opens beside the icon of the tool of now, on the spatial spring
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

  // Crop

  @Composable
  private fun CropCard() {
    val ruler: @Composable (Modifier) -> Unit = { modifier -> Ruler(degrees, modifier, act = { value, done -> degrees = value; host.onEditorStraighten(value, done) }) }
    val shapes: @Composable (Modifier) -> Unit = { modifier ->
      ConnectedRow(modifier) {
        ratios.forEachIndexed { index, label ->
          GroupButton(index, ratios.size, ratio == index, label, Modifier.weight(if (label.length > 5) 1.7f else if (label.length > 3) 1.15f else 1f), onClick = act { host.onEditorRatio(index) }) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
          }
        }
      }
    }
    val actions: @Composable RowScope.(Modifier) -> Unit = { modifier ->
      ActionButton(R.drawable.baseline_rotate_90_degrees_ccw_24, s(R.string.XgramEditorRotate), modifier, onClick = act(host::onEditorRotate))
      ActionButton(R.drawable.dot_baseline_flip_horizontal_24, s(R.string.XgramEditorMirror), modifier, isOn = isMirrored, onClick = act(host::onEditorMirror))
      ActionButton(R.drawable.xgram_editor_reset, s(R.string.Reset), modifier, enabled = canReset, onClick = act(host::onEditorReset))
    }
    if (isShort) {
      ShortCard {
        if (!isVideo) ruler(Modifier.width(260.dp).height(56.dp))
        if (!isSquareOnly) shapes(Modifier.width(340.dp))
        actions(Modifier)
      }
    } else {
      Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        if (!isVideo) ruler(Modifier.fillMaxWidth().height(56.dp)) // a video isn't straightened
        if (!isSquareOnly) shapes(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { actions(Modifier.weight(1f)) }
      }
    }
  }

  // Adjust

  @Composable
  private fun AdjustCard() {
    val item = ADJUSTMENTS.first { it.key == adjusting }
    val value = adjusted[item.key] ?: 0
    if (isShort) {
      ShortCard {
        AdjustSlider(item, value, Modifier.width(240.dp))
        ADJUSTMENTS.forEach { AdjustDial(it, withName = false) }
      }
      return
    }
    Column(Modifier.fillMaxSize().padding(vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(s(item.name), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.weight(1f))
        if (item.tintKey != 0) {
          Tints(item)
          Spacer(Modifier.width(12.dp))
        }
        // A tap on the number takes it back to nothing
        Text(
          if (value > 0 && FiltersState.canBeNegative(item.key)) "+$value" else "$value",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = if (value != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.End,
          modifier = Modifier.clip(CircleShape).clickable(enabled = value != 0, onClickLabel = s(R.string.Reset), onClick = act { adjust(item.key, 0, true) }).widthIn(min = 36.dp)
        )
      }
      AdjustSlider(item, value, Modifier.fillMaxWidth().padding(horizontal = 18.dp))
      Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ADJUSTMENTS.forEach { AdjustDial(it, withName = true) }
      }
    }
  }

  private fun adjust(key: Int, value: Int, isDone: Boolean) {
    adjusted[key] = value
    host.onEditorAdjust(key, value, isDone)
  }

  @Composable
  private fun AdjustSlider(item: Adjustment, value: Int, modifier: Modifier) {
    val view = LocalView.current
    val signed = FiltersState.canBeNegative(item.key)
    ThickSlider(
      key = item.key, value = value / 100f, range = if (signed) -1f..1f else 0f..1f, isCentered = signed, height = 36.dp, iconRes = item.icon, modifier = modifier, label = s(item.name),
      onChange = change@{ raw, done ->
        if (done) {
          // What it is now: Undo may have come before the finger's end is told
          adjust(item.key, adjusted[item.key] ?: 0, true)
          return@change
        }
        var next = (raw * 100f).roundToInt()
        if (signed && abs(next) <= 3) {
          next = 0 // it rests at the middle
        }
        val before = adjusted[item.key] ?: 0
        if (next != before && (next == 0 || next == 100 || next == -100)) {
          XgramHaptics.segmentTick(view)
        }
        if (next != before) {
          adjust(item.key, next, false)
        }
      }
    )
  }

  /** A round button that wears its value as a ring; the one of now is a cookie. */
  @Composable
  private fun AdjustDial(item: Adjustment, withName: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val isSelected = adjusting == item.key
    val value = (adjusted[item.key] ?: 0) / 100f
    val ring by animateFloatAsState(value, motion.fastEffectsSpec(), label = "xgramDialRing")
    val name = s(item.name)
    Column(
      Modifier
        .width(72.dp)
        .clip(RoundedCornerShape(20.dp))
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { adjusting = item.key })
        .padding(vertical = 2.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        val ringColor = scheme.primary
        Canvas(Modifier.size(52.dp)) {
          val inset = 1.5.dp.toPx()
          if (ring != 0f) {
            drawArc(
              ringColor, startAngle = -90f, sweepAngle = 360f * ring, useCenter = false, topLeft = Offset(inset, inset),
              size = Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
            )
          }
        }
        MorphBox(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, isSelected, if (isSelected) selectedColor() else chipColor(), Modifier.size(43.dp)) {
          Icon(icon(item.icon), contentDescription = if (withName) null else name, tint = if (isSelected) scheme.onSecondaryContainer else scheme.onSurface, modifier = Modifier.size(20.dp))
        }
      }
      if (withName) {
        Text(
          name, style = MaterialTheme.typography.labelSmall, color = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
          fontWeight = if (isSelected) FontWeight.SemiBold else null, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
      }
    }
  }

  /** The color of the shadows, or of the highlights. */
  @Composable
  private fun Tints(item: Adjustment) {
    val current = adjusted[item.tintKey] ?: 0
    val ids = if (item.tintKey == FiltersState.KEY_SHADOWS_COLOR_ID) FiltersState.SHADOWS_TINT_COLOR_IDS else FiltersState.HIGHLIGHTS_TINT_COLOR_IDS
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
      ids.forEach { id ->
        val color = Color(Theme.getColor(if (id == 0) ColorId.white else id))
        MorphBox(
          MaterialShapes.Circle, MaterialShapes.Cookie9Sided, current == id, color,
          Modifier.size(20.dp).selectable(selected = current == id, role = Role.RadioButton, onClick = act {
            adjusted[item.tintKey] = id
            host.onEditorTint(item.tintKey, id)
          })
        ) {
          if (current == id) CheckMark(color, 12.dp)
        }
      }
    }
  }

  // Draw

  @Composable
  private fun DrawCard() {
    val tools: @Composable (Modifier) -> Unit = { modifier ->
      ConnectedRow(modifier) {
        DRAW_TOOLS.forEachIndexed { index, it ->
          GroupButton(index, DRAW_TOOLS.size, brush == it, s(XgramPaintTools.name(it)), Modifier.weight(1f), onClick = act { host.onEditorBrush(it) }) {
            Icon(icon(XgramPaintTools.icon(it, shape)), contentDescription = null, modifier = Modifier.size(22.dp))
          }
        }
      }
    }
    if (isShort) {
      ShortCard {
        tools(Modifier.width(352.dp))
        if (XgramPaintTools.usesColor(brush)) ColorDots(brushColor, Modifier.width(340.dp), onOwn = { isMixing = true }, onPick = { if (!isBusy) host.onEditorColor(it, hueOf(it)) })
        if (brush == XgramPaintTools.TOOL_SHAPES) ShapeChoice()
        SizeSlider(Modifier.width(240.dp))
      }
      return
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      tools(Modifier.fillMaxWidth())
      Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
        if (XgramPaintTools.usesColor(brush)) {
          ColorDots(brushColor, Modifier.fillMaxWidth(), onOwn = { isMixing = true }, onPick = { if (!isBusy) host.onEditorColor(it, hueOf(it)) })
        } else {
          val hint = XgramPaintTools.hint(brush)
          if (hint != 0) {
            Text(s(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
          }
        }
      }
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (brush == XgramPaintTools.TOOL_SHAPES) ShapeChoice()
        SizeSlider(Modifier.weight(1f))
      }
    }
  }

  @Composable
  private fun ShapeChoice() {
    val shapes = XgramPaintTools.SHAPES
    ConnectedRow(Modifier.width(156.dp)) {
      shapes.forEachIndexed { index, it ->
        GroupButton(index, shapes.size, shape == it, s(XgramPaintTools.shapeName(it)), Modifier.weight(1f), onClick = act { host.onEditorShape(it) }) {
          Icon(icon(XgramPaintTools.shapeIcon(it)), contentDescription = null, modifier = Modifier.size(20.dp))
        }
      }
    }
  }

  @Composable
  private fun SizeSlider(modifier: Modifier) {
    val dotColor = if (XgramPaintTools.usesColor(brush)) Color(brushColor) else MaterialTheme.colorScheme.onSurfaceVariant
    val size = XgramPaintTools.size(brush, brushSize)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ThickSlider(
        key = brush, value = brushSize, range = 0f..1f, isCentered = false, height = 24.dp, iconRes = 0, modifier = Modifier.weight(1f), label = s(R.string.XgramEditorSize),
        onChange = { value, done -> if (!done) { brushSize = value; host.onEditorSize(value, false) } }
      )
      // As thick as it draws, up to the place it has
      Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        val ring = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.requiredSize(40.dp)) {
          val radius = (size.dp.toPx() / 2f).coerceAtMost(this.size.width / 2f)
          drawCircle(dotColor, radius)
          drawCircle(ring, radius, style = Stroke(1.dp.toPx()))
        }
      }
    }
  }

  @Composable
  private fun MixCard() {
    ColorMixer(brushColor, brushHue, isShort, onPick = { color, hue -> host.onEditorColor(color, hue) }, onDone = { isMixing = false })
  }

  // Cut out

  @Composable
  private fun CutoutCard() {
    val modes = intArrayOf(XgramCutoutEditor.MODE_WAND, XgramCutoutEditor.MODE_BACKGROUND_ERASER, XgramCutoutEditor.MODE_ERASE, XgramCutoutEditor.MODE_RESTORE)
    val choice: @Composable (Modifier) -> Unit = { modifier ->
      ConnectedRow(modifier) {
        modes.forEachIndexed { index, it ->
          GroupButton(index, modes.size, cutoutMode == it, s(XgramCutoutEditor.name(it)), Modifier.weight(1f), onClick = act { host.onEditorCutout(it) }) {
            Icon(icon(XgramCutoutEditor.icon(it)), contentDescription = null, modifier = Modifier.size(22.dp))
          }
        }
      }
    }
    val switches: @Composable () -> Unit = {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SwitchButton(XgramCutoutEditor.ITEM_GLOBAL, isCutoutGlobal, enabled = cutoutMode == XgramCutoutEditor.MODE_WAND)
        SwitchButton(XgramCutoutEditor.ITEM_SOFT, isCutoutSoft)
        SwitchButton(XgramCutoutEditor.ITEM_INVERT, false)
      }
    }
    val slider: @Composable (Modifier) -> Unit = { modifier ->
      if (XgramCutoutEditor.usesTolerance(cutoutMode)) {
        ThickSlider(
          key = -1, value = tolerance, range = 0f..1f, isCentered = false, height = 24.dp, iconRes = 0, modifier = modifier, label = s(R.string.XgramEditorCutoutTolerance),
          onChange = { value, done -> if (!done) tolerance = value; host.onEditorTolerance(tolerance, done) }
        )
      } else {
        SizeSlider(modifier)
      }
    }
    if (isShort) {
      ShortCard {
        choice(Modifier.width(200.dp))
        switches()
        slider(Modifier.width(240.dp))
      }
      return
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        choice(Modifier.weight(1f))
        switches()
      }
      Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text(s(XgramCutoutEditor.name(cutoutMode)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(s(XgramCutoutEditor.hint(cutoutMode, isCutoutGlobal)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      slider(Modifier.fillMaxWidth())
    }
  }

  @Composable
  private fun SwitchButton(item: Int, isOn: Boolean, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    ToggleButton(
      checked = isOn,
      onCheckedChange = { if (!isBusy) host.onEditorCutout(item) },
      enabled = enabled,
      modifier = Modifier.size(44.dp).semantics { contentDescription = s(XgramCutoutEditor.name(item)) },
      shapes = ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size),
      colors = ToggleButtonDefaults.colors(
        containerColor = chipColor(), contentColor = scheme.onSurface,
        checkedContainerColor = scheme.tertiaryContainer, checkedContentColor = scheme.onTertiaryContainer
      ),
      contentPadding = PaddingValues(0.dp)
    ) {
      Icon(icon(XgramCutoutEditor.icon(item)), contentDescription = null, modifier = Modifier.size(22.dp))
    }
  }

  // A video's quality

  @Composable
  private fun QualityCard() {
    val last = (qualityCount - 1).coerceAtLeast(1)
    val slider: @Composable (Modifier) -> Unit = { modifier ->
      ThickSlider(
        key = qualityCount, value = quality.toFloat(), range = 0f..last.toFloat(), isCentered = false, height = 36.dp, iconRes = 0, modifier = modifier, label = s(R.string.XgramEditorQuality),
        steps = (qualityCount - 2).coerceAtLeast(0), enabled = qualityCount > 1,
        onChange = { value, _ ->
          val index = value.roundToInt()
          if (index != quality) {
            quality = index
            host.onEditorQuality(index)
          }
        }
      )
    }
    if (isShort) {
      ShortCard {
        slider(Modifier.width(300.dp))
        Text(qualityInfo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
      }
      return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Text(s(R.string.XgramEditorQuality), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
      slider(Modifier.fillMaxWidth())
      Row(Modifier.fillMaxWidth()) {
        Text(s(R.string.QualityWorse), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(s(R.string.QualityBetter), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Text(qualityInfo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
  }
}

// The tools

private const val TOOL_MIX = 100

/** The colors of the dots. */
private val COLORS = intArrayOf(
  0xffffffff.toInt(), 0xff16181c.toInt(), 0xffff3300.toInt(), 0xffff9500.toInt(), 0xffffeb3b.toInt(),
  0xff34c759.toInt(), 0xff00e5ff.toInt(), 0xff2f6bff.toInt(), 0xffb04dff.toInt()
)

private class ToolItem(val tool: Int, @DrawableRes val icon: Int, val name: Int)

private val PHOTO_TOOLS = listOf(
  ToolItem(XgramEditorPanel.TOOL_CROP, R.drawable.baseline_crop_rotate_24, R.string.XgramEditorCrop),
  ToolItem(XgramEditorPanel.TOOL_ADJUST, R.drawable.baseline_tune_24, R.string.XgramEditorAdjust),
  ToolItem(XgramEditorPanel.TOOL_DRAW, R.drawable.baseline_brush_24, R.string.XgramEditorDraw),
  ToolItem(XgramEditorPanel.TOOL_TEXT, R.drawable.xgram_editor_text, R.string.XgramEditorText),
  ToolItem(XgramEditorPanel.TOOL_STICKER, R.drawable.deproko_baseline_insert_sticker_24, R.string.XgramEditorSticker),
  ToolItem(XgramEditorPanel.TOOL_CUTOUT, R.drawable.xgram_editor_cutout, R.string.XgramEditorCutout)
)

private val VIDEO_TOOLS = listOf(
  ToolItem(XgramEditorPanel.TOOL_CROP, R.drawable.baseline_crop_rotate_24, R.string.XgramEditorCrop),
  ToolItem(XgramEditorPanel.TOOL_QUALITY, R.drawable.baseline_settings_24, R.string.XgramEditorQuality)
)

private val DRAW_TOOLS = XgramPaintTools.TOOLS.filter { it != XgramPaintTools.TOOL_CUTOUT }

private class Adjustment(val key: Int, @DrawableRes val icon: Int, val name: Int, val tintKey: Int = 0)

private val ADJUSTMENTS = listOf(
  Adjustment(FiltersState.KEY_ENHANCE, R.drawable.xgram_editor_enhance, R.string.Enhance),
  Adjustment(FiltersState.KEY_EXPOSURE, R.drawable.xgram_editor_exposure, R.string.Exposure),
  Adjustment(FiltersState.KEY_CONTRAST, R.drawable.xgram_editor_contrast, R.string.Contrast),
  Adjustment(FiltersState.KEY_WARMTH, R.drawable.xgram_editor_warmth, R.string.Warmth),
  Adjustment(FiltersState.KEY_SATURATION, R.drawable.xgram_editor_saturation, R.string.Saturation),
  Adjustment(FiltersState.KEY_HIGHLIGHTS, R.drawable.xgram_editor_highlights, R.string.Highlights, FiltersState.KEY_HIGHLIGHTS_COLOR_ID),
  Adjustment(FiltersState.KEY_SHADOWS, R.drawable.xgram_editor_shadows, R.string.Shadows, FiltersState.KEY_SHADOWS_COLOR_ID),
  Adjustment(FiltersState.KEY_FADE, R.drawable.xgram_editor_fade, R.string.Fade),
  Adjustment(FiltersState.KEY_VIGNETTE, R.drawable.xgram_editor_vignette, R.string.Vignette),
  Adjustment(FiltersState.KEY_GRAIN, R.drawable.xgram_editor_grain, R.string.Grain),
  Adjustment(FiltersState.KEY_SHARPEN, R.drawable.xgram_editor_sharpen, R.string.Sharpen)
)

private val RAINBOW = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

internal fun hueOf(argb: Int): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }[0]

@Composable
private fun icon(@DrawableRes id: Int) = painterResource(XgramIconPack.map(id))

// The parts, for the text editor's panel too

/** Frosted bars: the view of the controls, whose surfaces show what is drawn before it, blurred. Null: they are solid. */
internal val LocalGlass = staticCompositionLocalOf<View?> { null }

/** A button's color on a card: on glass a little light, so that the photo's colors come through it too. */
@Composable
internal fun chipColor(): Color = if (LocalGlass.current != null) Color.White.copy(alpha = .13f) else MaterialTheme.colorScheme.surfaceContainerHighest

/** The picked tool's, and a slider's track. */
@Composable
internal fun selectedColor(): Color = if (LocalGlass.current != null) Color.White.copy(alpha = .22f) else MaterialTheme.colorScheme.secondaryContainer

/** What the controls lie on: [color], or with Frosted bars the photo behind it, blurred, under a coat ([XgramFrost]). */
@Composable
internal fun Modifier.editorSurface(shape: Shape, color: Color, coat: Float = .55f): Modifier {
  val glass = LocalGlass.current
  return this then EditorSurface(shape, if (glass != null) MaterialTheme.colorScheme.surfaceContainerHighest else color, coat, glass, LocalView.current)
}

/** The same on a page of the app, in its own colors (Chat style): the page behind it, blurred, under a menu's coat of [color]. */
@Composable
internal fun Modifier.pageSurface(shape: Shape, color: Color): Modifier {
  val view = LocalView.current
  return this then EditorSurface(shape, color, 0f, if (XgramFrost.on(view.context)) view else null, view)
}

private data class EditorSurface(val shape: Shape, val color: Color, val coat: Float, val glass: View?, val view: View) : ModifierNodeElement<EditorSurfaceNode>() {
  override fun create() = EditorSurfaceNode(this)

  override fun update(node: EditorSurfaceNode) {
    val before = node.spec
    node.spec = this
    if (before.glass !== glass || before.view !== view || before.coat != coat) {
      node.renew()
    }
  }
}

private class EditorSurfaceNode(var spec: EditorSurface) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
  private var panel: XgramFrost.Panel? = null
  private var at = Offset.Zero
  private val rect = RectF()

  override fun onAttach() = renew()

  override fun onDetach() {
    panel?.release()
    panel = null
  }

  fun renew() {
    panel?.release()
    // Drawn again as soon as what is behind it is there, or lies elsewhere: Compose keeps its drawing otherwise
    panel = spec.glass?.let {
      val panel = XgramFrost.Panel(spec.view)
      (if (it === spec.view) panel.asMenu() else panel.overMedia(it, spec.coat)).calm(60L).onRedraw { if (isAttached) invalidateDraw() }
    }
  }

  override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
    val position = coordinates.positionInRoot()
    if (at != position) {
      at = position
      invalidateDraw()
    }
  }

  override fun ContentDrawScope.draw() {
    val outline = Path().apply { addOutline(spec.shape.createOutline(size, layoutDirection, this@draw)) }
    if (!drawGlass(outline)) {
      drawPath(outline, spec.color)
    }
    drawContent()
  }

  private fun DrawScope.drawGlass(outline: Path): Boolean {
    val panel = panel ?: return false
    // The panel counts in its view's coordinates, the drawing here in this part's
    val canvas = drawContext.canvas.nativeCanvas
    val moved = Path().apply { addPath(outline, at) }
    rect.set(at.x, at.y, at.x + size.width, at.y + size.height)
    val save = canvas.save()
    canvas.translate(-at.x, -at.y)
    val drawn = panel.draw(canvas, moved.asAndroidPath(), rect, spec.color.toArgb())
    canvas.restoreToCount(save)
    return drawn
  }
}

internal const val ALL_ROUND = 0
internal const val START_ROUND = 1
internal const val END_ROUND = 2

/** A row of color dots, the one of now a cookie with a check, after a color wheel for one of the user's own ([onOwn]). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ColorDots(selected: Int, modifier: Modifier, onOwn: () -> Unit, onPick: (Int) -> Unit) {
  val own by rememberUpdatedState(selected)
  val isOwn = COLORS.none { it == selected }
  BoxWithConstraints(modifier.height(40.dp), contentAlignment = Alignment.Center) {
    val dot = minOf(32.dp, maxWidth / (COLORS.size + 1)) // a little smaller where they would not all fit
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      // One of the user's own: the color wheel, with the color of now in its middle when it is one
      Box(
        Modifier.size(dot).selectable(selected = isOwn, role = Role.RadioButton, onClick = onOwn).semantics { contentDescription = s(R.string.XgramEditorOwnColor) },
        contentAlignment = Alignment.Center
      ) {
        val grow by animateFloatAsState(if (isOwn) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "xgramWheel")
        val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
        Box(
          Modifier.size(dot).graphicsLayer { scaleX = .8f + .2f * grow; scaleY = scaleX }.drawWithCache {
            val path = Path()
            val matrix = Matrix()
            val wheel = Brush.sweepGradient(RAINBOW)
            onDrawBehind {
              path.rewind()
              morph.toPath(grow.coerceIn(0f, 1f), path)
              matrix.reset()
              matrix.scale(size.width, size.height)
              path.transform(matrix)
              drawPath(path, wheel)
              if (grow > 0f) {
                drawCircle(Color.White, 9.dp.toPx() * grow)
                drawCircle(Color(own), 7.5.dp.toPx() * grow)
              }
            }
          }
        )
      }
      COLORS.forEach { argb ->
        val isSelected = argb == selected
        val grow by animateFloatAsState(if (isSelected) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "xgramDot")
        Box(
          Modifier
            .size(dot)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onPick(argb) })
            .semantics { contentDescription = String.format("#%06X", argb and 0xffffff) },
          contentAlignment = Alignment.Center
        ) {
          MorphBox(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, isSelected, Color(argb), Modifier.size(dot).graphicsLayer { scaleX = .8f + .2f * grow; scaleY = scaleX }, outline = argb == COLORS[1]) {
            if (isSelected) CheckMark(Color(argb), dot * .56f)
          }
        }
      }
    }
  }
}

/** A color of the user's own: its hue, how strong and how bright it is. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ColorMixer(color: Int, startHue: Float, isShort: Boolean, onPick: (Int, Float) -> Unit, onDone: () -> Unit) {
  val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
  var hue by remember { mutableFloatStateOf(if (start[1] == 0f) startHue.coerceIn(0f, 360f) else start[0]) }
  var strength by remember { mutableFloatStateOf(start[1]) }
  var light by remember { mutableFloatStateOf(start[2]) }
  val pick = {
    onPick(android.graphics.Color.HSVToColor(floatArrayOf(hue, strength, light)), hue)
  }
  val sliders: @Composable (Modifier) -> Unit = { modifier ->
    ColorTrack(s(R.string.XgramEditorHue), hue / 360f, RAINBOW, modifier) { hue = it * 360f; pick() }
    ColorTrack(s(R.string.XgramEditorStrength), strength, listOf(Color.hsv(0f, 0f, light), Color.hsv(hue.coerceIn(0f, 360f), 1f, light)), modifier) { strength = it; pick() }
    ColorTrack(s(R.string.XgramEditorBrightness), light, listOf(Color.Black, Color.hsv(hue.coerceIn(0f, 360f), strength, 1f)), modifier) { light = it; pick() }
  }
  val done: @Composable () -> Unit = {
    MorphBox(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, true, Color(color), Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = s(R.string.Done), onClick = onDone), outline = true) {
      CheckMark(Color(color), 24.dp)
    }
  }
  if (isShort) {
    ShortCard {
      done()
      sliders(Modifier.width(220.dp))
    }
  } else {
    Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { sliders(Modifier.fillMaxWidth()) }
      done()
    }
  }
}


/** A 48dp tonal icon button, alone or half of a connected pair; its corners tighten while it is pressed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RoundButton(
  @DrawableRes id: Int, name: String, corners: Int, enabled: Boolean = true, isFlipped: Boolean = false, onHold: (() -> Unit)? = null, onClick: () -> Unit
) {
  val source = remember { MutableInteractionSource() }
  val pressed by source.collectIsPressedAsState()
  val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
  val start by animateDpAsState(if (pressed) 10.dp else if (corners == END_ROUND) 8.dp else 24.dp, spec, label = "xgramStart")
  val end by animateDpAsState(if (pressed) 10.dp else if (corners == START_ROUND) 8.dp else 24.dp, spec, label = "xgramEnd")
  val shape = RoundedCornerShape(start.coerceAtLeast(0.dp), end.coerceAtLeast(0.dp), end.coerceAtLeast(0.dp), start.coerceAtLeast(0.dp))
  val scheme = MaterialTheme.colorScheme
  val content by animateColorAsState(if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = .38f), MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramRound")
  Box(
    Modifier
      .size(48.dp)
      .editorSurface(shape, scheme.surfaceContainerHigh)
      .clip(shape)
      .combinedClickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, enabled = enabled, role = Role.Button, onLongClick = onHold, onClick = onClick)
      .semantics { contentDescription = name },
    contentAlignment = Alignment.Center
  ) {
    Icon(icon(id), contentDescription = null, tint = content, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = if (isFlipped) -1f else 1f })
  }
}

/** What scrolls out at the two ends fades instead of being cut. */
private fun Modifier.fadingEnds(width: Dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
  drawContent()
  val end = (width.toPx() / size.width).coerceIn(0f, .5f)
  drawRect(Brush.horizontalGradient(0f to Color.Transparent, end to Color.Black, 1f - end to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Several controls in one row that scrolls: a short window. */
@Composable
internal fun ShortCard(content: @Composable RowScope.() -> Unit) {
  Row(
    Modifier.fillMaxSize().fadingEnds(14.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    content = content
  )
}

@Composable
internal fun ConnectedRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
  Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), content = content)
}

/** One of a connected button group: round at the group's ends, a full circle once it is on, tighter while pressed. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GroupButton(index: Int, count: Int, isOn: Boolean, name: String, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  ToggleButton(
    checked = isOn,
    onCheckedChange = { if (!isOn) onClick() },
    modifier = modifier.height(44.dp).semantics {
      role = Role.RadioButton
      contentDescription = name
    },
    shapes = when (index) {
      0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
      count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
      else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    },
    colors = ToggleButtonDefaults.colors(
      containerColor = chipColor(), contentColor = scheme.onSurface,
      checkedContainerColor = scheme.primary, checkedContentColor = scheme.onPrimary
    ),
    contentPadding = PaddingValues(0.dp)
  ) {
    content()
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionButton(@DrawableRes id: Int, name: String, modifier: Modifier, enabled: Boolean = true, isOn: Boolean = false, onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  FilledTonalButton(
    onClick = onClick,
    shapes = ButtonDefaults.shapes(),
    modifier = modifier.height(44.dp),
    enabled = enabled,
    colors = if (isOn) ButtonDefaults.filledTonalButtonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary) else ButtonDefaults.filledTonalButtonColors(containerColor = selectedColor(), disabledContainerColor = chipColor().copy(alpha = chipColor().alpha * .6f)),
    contentPadding = PaddingValues(horizontal = 10.dp)
  ) {
    Icon(icon(id), contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(6.dp))
    Text(name, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
  }
}

/** [content] on a shape that morphs from [from] to [to] once it [isOn]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MorphBox(from: RoundedPolygon, to: RoundedPolygon, isOn: Boolean, color: Color, modifier: Modifier, outline: Boolean = false, content: @Composable () -> Unit) {
  val progress by animateFloatAsState(if (isOn) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "xgramMorph")
  val morph = remember(from, to) { Morph(from, to) }
  val fill by rememberUpdatedState(color)
  val line = MaterialTheme.colorScheme.outline
  Box(
    modifier.drawWithCache {
      val path = Path()
      val matrix = Matrix()
      onDrawBehind {
        path.rewind()
        morph.toPath(progress.coerceIn(0f, 1f), path)
        matrix.reset()
        matrix.scale(size.width, size.height)
        path.transform(matrix)
        drawPath(path, fill)
        if (outline) {
          drawPath(path, line, style = Stroke(1.dp.toPx()))
        }
      }
    },
    contentAlignment = Alignment.Center
  ) {
    content()
  }
}

@Composable
private fun CheckMark(on: Color, size: Dp) {
  Icon(icon(R.drawable.baseline_check_24), contentDescription = null, tint = if (on.luminance() > .4f) Color(0xff1b1b1f) else Color.White, modifier = Modifier.size(size))
}

/**
 * Material 3 Expressive's thick slider (its S and M sizes): from the start, or with [isCentered] from its middle, with the
 * icon of what it changes inside the track.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ThickSlider(
  key: Int, value: Float, range: ClosedFloatingPointRange<Float>, isCentered: Boolean, height: Dp, @DrawableRes iconRes: Int, modifier: Modifier, label: String,
  steps: Int = 0, enabled: Boolean = true, onChange: (Float, Boolean) -> Unit
) {
  val state = remember(key, range.start, range.endInclusive, steps) { SliderState(value, steps, range) }
  SideEffect {
    if (state.value != value) {
      state.value = value
    }
  }
  val change by rememberUpdatedState(onChange)
  val source = remember { MutableInteractionSource() }
  val colors = SliderDefaults.colors(inactiveTrackColor = selectedColor())
  val corner = if (height > 30.dp) 12.dp else 8.dp
  Box(modifier.height(height + 12.dp), contentAlignment = Alignment.CenterStart) {
    Slider(
      state = state,
      onValueChange = {
        state.value = it
        change(state.value, false)
      },
      modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
      enabled = enabled,
      onValueChangeFinished = { change(state.value, true) },
      colors = colors,
      interactionSource = source,
      thumb = { SliderDefaults.Thumb(interactionSource = source, colors = colors, enabled = enabled, thumbSize = DpSize(4.dp, height + 10.dp)) },
      track = {
        if (isCentered) {
          SliderDefaults.CenteredTrack(sliderState = it, modifier = Modifier.height(height), enabled = enabled, colors = colors, drawStopIndicator = null, trackCornerSize = corner)
        } else {
          SliderDefaults.Track(sliderState = it, trackCornerSize = corner, modifier = Modifier.height(height), enabled = enabled, colors = colors, drawStopIndicator = null)
        }
      }
    )
    if (iconRes != 0) {
      // In the track's start, clear of the handle: over the filled part once it reaches there
      val at = (value - range.start) / (range.endInclusive - range.start)
      val scheme = MaterialTheme.colorScheme
      val onFill = if (isCentered) false else at > .2f
      val shown by animateFloatAsState(if (at < .17f) 0f else 1f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramTrackIcon")
      Icon(
        icon(iconRes), contentDescription = null, tint = if (onFill) scheme.onPrimary else scheme.onSecondaryContainer,
        modifier = Modifier.padding(start = 12.dp).size(20.dp).graphicsLayer { alpha = shown }
      )
    }
  }
}

/** A slider whose track is the colors it picks from. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColorTrack(label: String, value: Float, colors: List<Color>, modifier: Modifier, onChange: (Float) -> Unit) {
  val state = remember { SliderState(value, 0, 0f..1f) }
  SideEffect {
    if (state.value != value) {
      state.value = value
    }
  }
  val source = remember { MutableInteractionSource() }
  val change by rememberUpdatedState(onChange)
  val thumbColors = SliderDefaults.colors(thumbColor = Color.White)
  Slider(
    state = state,
    onValueChange = {
      state.value = it
      change(state.value)
    },
    modifier = modifier.height(44.dp).semantics { contentDescription = label },
    interactionSource = source,
    colors = thumbColors,
    thumb = { SliderDefaults.Thumb(interactionSource = source, colors = thumbColors, thumbSize = DpSize(4.dp, 38.dp)) },
    track = {
      // As the thick slider's: a gap on both sides of the handle
      val flipped = LocalLayoutDirection.current == LayoutDirection.Rtl
      val edge = Color.White.copy(alpha = .22f)
      Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val brush = Brush.horizontalGradient(if (flipped) colors.reversed() else colors)
        val at = size.width * (if (flipped) 1f - it.value else it.value)
        val gap = 6.dp.toPx()
        val outer = 8.dp.toPx()
        val inner = 2.dp.toPx()
        val parts = Path()
        val left = at - gap
        val right = at + gap
        if (left > 0f) {
          parts.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, left, size.height, CornerRadius(outer), CornerRadius(inner), CornerRadius(inner), CornerRadius(outer)))
        }
        if (right < size.width) {
          parts.addRoundRect(androidx.compose.ui.geometry.RoundRect(right, 0f, size.width, size.height, CornerRadius(inner), CornerRadius(outer), CornerRadius(outer), CornerRadius(inner)))
        }
        drawPath(parts, brush)
        drawPath(parts, edge, style = Stroke(1.dp.toPx())) // its black end is there too
      }
    }
  )
}

private const val MAX_DEGREES = 45f

/** A dial of degrees to straighten the photo: it is dragged under its mark, a tap on the number takes it back to 0. */
@Composable
private fun Ruler(degrees: Float, modifier: Modifier, act: (Float, Boolean) -> Unit) {
  val view = LocalView.current
  val scheme = MaterialTheme.colorScheme
  val current by rememberUpdatedState(degrees)
  val change by rememberUpdatedState(act)
  var dragged by remember { mutableFloatStateOf(0f) }
  val flipped = LocalLayoutDirection.current == LayoutDirection.Rtl
  val step = with(androidx.compose.ui.platform.LocalDensity.current) { 7.dp.toPx() }
  val name = s(R.string.XgramEditorStraighten)
  Column(
    modifier
      .semantics {
        contentDescription = name
        progressBarRangeInfo = ProgressBarRangeInfo(current, -MAX_DEGREES..MAX_DEGREES)
        setProgress { change(it.coerceIn(-MAX_DEGREES, MAX_DEGREES), true); true }
      }
      .draggable(
        state = rememberDraggableState { delta ->
          dragged = (dragged - (if (flipped) -delta else delta) / step).coerceIn(-MAX_DEGREES, MAX_DEGREES)
          val next = if (abs(dragged) < .6f) 0f else dragged // it rests at 0
          if (next != current) {
            if (next.roundToInt() != current.roundToInt()) XgramHaptics.segmentTick(view)
            change(next, false)
          }
        },
        orientation = Orientation.Horizontal,
        onDragStarted = { dragged = current },
        onDragStopped = { change(current, true) }
      ),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    val isTurned = abs(degrees) >= .05f
    Surface(
      shape = CircleShape, color = if (isTurned) scheme.primary else chipColor(), contentColor = if (isTurned) scheme.onPrimary else scheme.onSurface,
      modifier = Modifier.height(24.dp).clip(CircleShape).clickable(enabled = isTurned) { change(0f, true) }
    ) {
      Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(String.format(java.util.Locale.getDefault(), if (abs(degrees - degrees.roundToInt()) < .05f) "%.0f°" else "%.1f°", degrees), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
      }
    }
    Canvas(Modifier.fillMaxWidth().weight(1f)) {
      val middle = size.width / 2f
      val y = size.height / 2f + 1.dp.toPx()
      for (d in -45..45) {
        val x = middle + (d - degrees) * step * (if (flipped) -1f else 1f)
        if (x < 0f || x > size.width) continue
        val far = 1f - (abs(x - middle) / middle).let { it * it }
        val isLong = d % 5 == 0
        val half = (if (isLong) 9.dp else 5.5.dp).toPx()
        drawLine((if (isLong) scheme.onSurface else scheme.onSurfaceVariant).copy(alpha = far * (if (isLong) 1f else .7f)), Offset(x, y - half), Offset(x, y + half), 2.dp.toPx(), StrokeCap.Round)
      }
      drawLine(scheme.primary, Offset(middle, y - 13.dp.toPx()), Offset(middle, y + 13.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
    }
  }
}
