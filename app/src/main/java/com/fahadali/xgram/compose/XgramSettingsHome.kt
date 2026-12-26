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

import android.content.Context
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramFrost
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.appearance.XgramSettingsHomeIcons as Icons
import com.fahadali.xgram.compose.theme.XgramM3Theme
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.editor.MorphBox
import com.fahadali.xgram.ghost.XgramGhost
import kotlinx.coroutines.flow.collectLatest
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.theme.Theme
import org.thunderdog.challegram.unsorted.Settings

/** How far the cards' big shapes turn with the page, and how softly: about a second until they rest. */
private const val TURN_PER_DP = .16f
private const val SPIN_OUT_STIFFNESS = 26f

/**
 * The Material 3 Expressive parts of the main Settings page, two rows of its list: the quick switches at the top, and with
 * Appearance › Settings page › Cards the sections as cards ([XgramSettings.settingsHome]); with List they stay rows, whose
 * icons get Material's shapes ([XgramSettingsHomeIcons]). Only the theme's own colors: its primary, secondary and tertiary
 * containers. The big shapes on the cards turn with the page and spin out softly once it rests ([spin]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
class XgramSettingsHome(private val context: Context, private val tdlib: Tdlib, private val host: Host) {
  interface Host {
    /** Opens the page the row with this id opens; it grows out of [from] (in the window), whose corners are [corner] px. */
    fun openSection(id: Int, from: RectF, corner: Float)

    /** Why notifications don't work, null: they do. */
    fun notificationProblem(): CharSequence?

    /** A switch changed something that is seen at once: the bars, the chat list. */
    fun onSwitched()
  }

  private val owner = XgramComposeOwner()
  private var version by mutableIntStateOf(0)
  private var colors by mutableIntStateOf(0)
  private var isDark by mutableStateOf(Theme.isDark())
  private var scroll by mutableFloatStateOf(0f)
  /** The big shapes' turn, in degrees: it trails the page's scroll, one spring for all of them, read as they are drawn. */
  private val spin = Animatable(0f)

  val switches: View by lazy(LazyThreadSafetyMode.NONE) { newView(R.id.btn_xgramSettingsSwitches) { Switches() } }
  val cards: View by lazy(LazyThreadSafetyMode.NONE) { newView(R.id.btn_xgramSettingsCards) { Cards() } }

  init {
    owner.moveTo(Lifecycle.State.RESUMED)
  }

  private fun newView(viewId: Int, content: @Composable () -> Unit): View {
    XgramComposeFlags.ensure()
    return ComposeView(context).apply {
      id = viewId
      layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner.lifecycle))
      setViewTreeLifecycleOwner(owner)
      setViewTreeViewModelStoreOwner(owner)
      setViewTreeSavedStateRegistryOwner(owner)
      setContent {
        val isRtl = remember(version) { Lang.rtl() }
        CompositionLocalProvider(LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
          XgramM3Theme(dark = isDark, themeVersion = colors) { content() }
        }
      }
    }
  }

  /** Something shown here may have changed: a setting, a problem, the language. */
  fun refresh() {
    version++
  }

  /** The theme's colors changed; not at each step on the way ([areTemp]) from one theme to another. */
  fun onColors(areTemp: Boolean) {
    isDark = Theme.isDark()
    if (!areTemp) {
      colors++
    }
  }

  fun scrolledTo(px: Int) {
    scroll = px / context.resources.displayMetrics.density
  }

  fun destroy() = owner.destroy()

  // The quick switches

  private class Quick(val icon: Int, val name: Int, val isOn: Boolean, val page: Int, val set: (Boolean) -> Unit)

  private fun quick(): List<Quick> {
    val settings = XgramSettings.instance()
    val list = mutableListOf(
      Quick(R.drawable.baseline_ghost_24, R.string.XgramQuickGhost, settings.isAnyGhostEnabled, R.id.btn_xgramMainGhost) {
        settings.setGhostModeEnabled(it)
        XgramGhost.applyOnlineState()
      }
    )
    if (XgramFrost.isAvailable()) {
      list += Quick(R.drawable.baseline_layers_24, R.string.XgramQuickFrost, settings.frostedBars(), R.id.btn_xgramSectionAppearance) { settings.setFrostedBars(it) }
    }
    if (settings.settingsHome() == XgramSettings.SETTINGS_HOME_LIST) {
      return list // the list keeps to one row of switches
    }
    list += Quick(R.drawable.baseline_data_usage_24, R.string.XgramQuickDataSaver, tdlib.files().isDataSaverAlwaysEnabled, R.id.btn_chatSettings) { tdlib.files().setDataSaverEnabled(it) }
    if (Settings.instance().chatFoldersEnabled()) {
      list += Quick(R.drawable.baseline_folder_24, R.string.XgramQuickFolderTabs, !settings.hideFolders(tdlib.accountId()), R.id.btn_chatFolders) { settings.setHideFolders(tdlib.accountId(), !it) }
    }
    return list
  }

  @Composable
  private fun Switches() {
    val now = version
    val list = remember(now) { quick() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val isNarrow = maxWidth < 350.dp // a pane, a small phone: the names stay on one line
      Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(2).forEach { pair ->
          Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { QuickSwitch(it, isNarrow, Modifier.weight(1f).fillMaxHeight()) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
          }
        }
      }
    }
  }

  /** Square with round corners while it is off, a full pill once it is on, tighter while pressed; its icon's shape follows. */
  @Composable
  private fun QuickSwitch(quick: Quick, isNarrow: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 12.dp else if (quick.isOn) 32.dp else 20.dp, motion.fastSpatialSpec(), label = "xgramQuickCorner")
    val container by animateColorAsState(if (quick.isOn) scheme.primary else scheme.surfaceBright, motion.fastEffectsSpec(), label = "xgramQuick")
    val content by animateColorAsState(if (quick.isOn) scheme.onPrimary else scheme.onSurface, motion.fastEffectsSpec(), label = "xgramQuickText")
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val view = LocalView.current
    val state = s(if (quick.isOn) R.string.XgramBusinessOn else R.string.XgramMainOff)
    val bounds = remember { RectF() }
    val density = LocalDensity.current
    Row(
      modifier
        .heightIn(min = 64.dp)
        .onGloballyPositioned { bounds.set(it.boundsInWindow().toAndroidRectF()) }
        .clip(shape)
        .background(container)
        .combinedClickable(
          interactionSource = source, indication = LocalIndication.current, role = Role.Switch,
          onLongClickLabel = s(R.string.XgramQuickOpen), onLongClick = { host.openSection(quick.page, bounds, with(density) { 28.dp.toPx() }) }
        ) {
          quick.set(!quick.isOn)
          XgramHaptics.segmentTick(view)
          refresh()
          host.onSwitched()
        }
        .semantics { toggleableState = ToggleableState(quick.isOn) }
        .padding(start = if (isNarrow) 10.dp else 12.dp, top = 8.dp, end = if (isNarrow) 6.dp else 12.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (isNarrow) 8.dp else 10.dp)
    ) {
      val iconColor by animateColorAsState(if (quick.isOn) scheme.onPrimary.copy(alpha = .16f) else scheme.secondaryContainer, motion.fastEffectsSpec(), label = "xgramQuickIcon")
      // The icon jumps once when the switch flips
      val jump = remember { Animatable(1f) }
      val jumpSpec = motion.fastSpatialSpec<Float>()
      var shown by remember { mutableStateOf(quick.isOn) }
      LaunchedEffect(quick.isOn) {
        if (shown != quick.isOn) {
          shown = quick.isOn
          if (!XgramMotion.reduce()) {
            jump.snapTo(.6f)
            jump.animateTo(1f, jumpSpec)
          }
        }
      }
      MorphBox(MaterialShapes.Circle, MaterialShapes.Cookie9Sided, quick.isOn, iconColor, Modifier.size(if (isNarrow) 34.dp else 40.dp)) {
        Icon(tgxIcon(quick.icon), contentDescription = null, tint = if (quick.isOn) content else scheme.onSecondaryContainer, modifier = Modifier.size(if (isNarrow) 20.dp else 22.dp).graphicsLayer { scaleX = jump.value; scaleY = jump.value })
      }
      Column(Modifier.weight(1f)) {
        Text(s(quick.name), style = MaterialTheme.typography.titleSmall, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(state, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = .8f), maxLines = 1, modifier = Modifier.clearAndSetSemantics { }) // the switch says it
      }
    }
  }

  // The cards

  @Composable
  private fun Cards() {
    val now = version
    val problem = remember(now) { host.notificationProblem()?.toString() }
    if (!XgramMotion.reduce()) {
      LaunchedEffect(Unit) {
        snapshotFlow { scroll }.collectLatest { spin.animateTo(it * TURN_PER_DP, spring(Spring.DampingRatioNoBouncy, SPIN_OUT_STIFFNESS)) }
      }
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Pair(196.dp) {
        SectionCard(R.id.btn_xgramSectionAppearance, R.drawable.baseline_palette_24, s(R.string.XgramAppearance), Icons.APPEARANCE, Modifier.weight(1f).fillMaxHeight(), sub = s(R.string.XgramCardAppearanceSub)) { ThemeDots() }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SectionCard(
            R.id.btn_notificationSettings, if (problem != null) R.drawable.baseline_notification_important_24 else R.drawable.baseline_notifications_24, s(R.string.XgramCardNotifications),
            Icons.NOTIFICATIONS, Modifier.fillMaxWidth().heightIn(min = 94.dp), sub = problem, isError = problem != null, isNatural = true // as tall as its text; Privacy has the rest
          )
          SectionCard(R.id.btn_privacySettings, R.drawable.baseline_lock_24, s(R.string.XgramCardPrivacy), Icons.PRIVACY, Modifier.fillMaxWidth().weight(1f))
        }
      }
      SectionCard(R.id.btn_xgramSectionChats, R.drawable.baseline_chat_bubble_24, s(R.string.XgramMessages), Icons.CHATS, Modifier.fillMaxWidth().heightIn(min = 96.dp))
      Pair(94.dp) {
        SectionCard(R.id.btn_xgramSectionChatList, R.drawable.baseline_forum_24, s(R.string.XgramChatList), Icons.CHAT_LIST, Modifier.weight(1f).fillMaxHeight())
        if (Settings.instance().chatFoldersEnabled()) SectionCard(R.id.btn_chatFolders, R.drawable.baseline_folder_copy_24, s(R.string.XgramCardFolders), Icons.FOLDERS, Modifier.weight(1f).fillMaxHeight())
      }
      Pair(94.dp) {
        SectionCard(R.id.btn_chatSettings, R.drawable.baseline_data_usage_24, s(R.string.XgramCardData), Icons.DATA, Modifier.weight(1f).fillMaxHeight())
        SectionCard(R.id.btn_languageSettings, R.drawable.baseline_language_24, s(R.string.XgramCardLanguage), Icons.LANGUAGE, Modifier.weight(1f).fillMaxHeight())
      }
      SectionCard(R.id.btn_tweakSettings, R.drawable.baseline_extension_24, s(R.string.XgramMainAdvanced), Icons.ADVANCED, Modifier.fillMaxWidth().heightIn(min = 88.dp))
    }
  }

  @Composable
  private fun Pair(height: Dp, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).heightIn(min = height), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
  }

  @Composable
  private fun ThemeDots() {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
      listOf(scheme.primary, scheme.secondary, scheme.tertiary).forEach {
        Box(Modifier.size(26.dp).background(scheme.tertiaryContainer, CircleShape).padding(2.dp).background(it, CircleShape))
      }
    }
  }

  @Composable
  private fun SectionCard(id: Int, @DrawableRes icon: Int, title: String, look: Int, modifier: Modifier, sub: String? = null, isError: Boolean = false, isNatural: Boolean = false, middle: (@Composable () -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val tone = if (isError) Icons.ERROR else Icons.tone(look)
    val container = when (tone) { Icons.PRIMARY -> scheme.primaryContainer; Icons.SECONDARY -> scheme.secondaryContainer; Icons.TERTIARY -> scheme.tertiaryContainer; else -> scheme.errorContainer }
    val content = when (tone) { Icons.PRIMARY -> scheme.onPrimaryContainer; Icons.SECONDARY -> scheme.onSecondaryContainer; Icons.TERTIARY -> scheme.onTertiaryContainer; else -> scheme.onErrorContainer }
    val still = XgramMotion.reduce()
    val tint = lerp(container, content, .14f)
    val backdrop = lerp(container, content, .1f)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // Squeezed while pressed, springs back
    val scale by animateFloatAsState(if (pressed) .95f else 1f, motion.fastSpatialSpec(), label = "xgramCard")
    val corner by animateDpAsState(if (pressed) 18.dp else 28.dp, motion.fastSpatialSpec(), label = "xgramCardCorner")
    val turn by animateFloatAsState(if (pressed) 24f else 0f, motion.defaultSpatialSpec(), label = "xgramCardTurn")
    val shape = Icons.shape(look).toShape()
    val view = LocalView.current
    val bounds = remember { RectF() }
    val density = LocalDensity.current
    Box(
      modifier
        .onGloballyPositioned { bounds.set(it.boundsInWindow().toAndroidRectF()) } // before it is squeezed
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
        .background(container)
        .drawWithCache {
          // The big shape, half out of the upper corner, where no text is; it never makes the card taller. It turns with
          // the page and under the finger
          val d = 116.dp.toPx()
          val outline = shape.createOutline(Size(d, d), layoutDirection, this)
          val x = if (layoutDirection == LayoutDirection.Rtl) -d * .4f else size.width - d * .6f
          val y = -d * .38f
          onDrawBehind {
            translate(x, y) {
              rotate(if (still) 0f else spin.value + turn, Offset(d / 2f, d / 2f)) { drawOutline(outline, backdrop) }
            }
          }
        }
        .combinedClickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button) {
          XgramHaptics.tick(view)
          host.openSection(id, bounds, with(density) { 28.dp.toPx() })
        }
    ) {
      Column(Modifier.fillMaxWidth().then(if (isNatural) Modifier else Modifier.fillMaxHeight()).padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(40.dp).background(tint, shape), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(icon), contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        }
        if (middle != null) {
          middle()
        }
        Column(Modifier.padding(top = 8.dp)) {
          Text(title, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
          if (!sub.isNullOrEmpty()) {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (isError) content else content.copy(alpha = .8f), maxLines = if (isError) 3 else 2, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}
