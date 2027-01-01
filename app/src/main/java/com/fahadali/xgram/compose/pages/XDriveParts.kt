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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.boxColor
import com.fahadali.xgram.compose.ui.classicLine
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import com.fahadali.xgram.compose.ui.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.fahadali.xgram.compose.ui.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.XgramHaptics
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.ui.FrostPage
import com.fahadali.xgram.compose.ui.SlideMenuRows
import com.fahadali.xgram.compose.ui.frosted
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveIcons
import com.fahadali.xgram.xdrive.XDriveIndex
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveKind
import com.fahadali.xgram.xdrive.XDriveThumbs
import com.fahadali.xgram.xdrive.XDriveTransfers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.tool.Strings

/** Everywhere in the window: the drag's (and in-page states') way to keep Telegram X's swipe-back off. */
internal val NO_SWIPE_ANYWHERE: () -> android.graphics.Rect? = {
  android.graphics.Rect(Int.MIN_VALUE / 2, Int.MIN_VALUE / 2, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2)
}

/**
 * An item's touch: a tap opens it (or toggles it while selecting); a long press selects it and, as the finger moves,
 * drags the selection onto a folder. TalkBack and Switch Access get the same through actions: Select, Move to folder.
 */
@Composable
internal fun Modifier.xdriveItem(state: XDriveState, message: TdApi.Message, describe: String? = null, onOpen: () -> Unit): Modifier {
  val haptic = LocalView.current // XgramHaptics: the Haptic feedback switch, ticks spaced out
  val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
  val isSelected = state.selected.containsKey(message.id)
  val selectLabel = str(if (isSelected) R.string.XgramXDriveDeselect else R.string.XgramXDriveSelect)
  val moveLabel = str(R.string.XgramXDriveMoveTo)
  val openLabel = str(R.string.XgramXDriveOpenItem)
  return this
    .onPlaced { coordinates[0] = it }
    .semantics(mergeDescendants = true) {
      selected = isSelected
      if (describe != null) contentDescription = describe
      onLongClick(selectLabel) {
        state.toggle(message)
        true
      }
      customActions = listOf(
        CustomAccessibilityAction(moveLabel) {
          state.chooseFolderFor(if (isSelected) state.selected.values.toList() else listOf(message))
          true
        }
      )
    }
    .combinedClickable(onClickLabel = if (state.selecting) selectLabel else openLabel, onClick = { if (state.selecting) state.toggle(message) else onOpen() })
    .pointerInput(message.id) {
      detectDragGesturesAfterLongPress(
        onDragStart = { offset ->
          XgramHaptics.longPress(haptic)
          if (!state.selected.containsKey(message.id)) state.selected[message.id] = message
          val root = state.root
          val local = coordinates[0]
          val at = if (root != null && local != null && local.isAttached && root.isAttached) root.localPositionOf(local, offset) else offset
          state.drag.begin(state.selected.values.sortedByDescending { it.id }, at)
          state.host.noSwipeBack(state.drag, NO_SWIPE_ANYWHERE)
        },
        onDrag = { change, amount ->
          change.consume()
          if (state.drag.moveBy(amount, viewConfiguration.touchSlop, state.dockBounds)) XgramHaptics.segmentTick(haptic)
        },
        onDragEnd = { finishDrag(state, haptic, true) },
        onDragCancel = { finishDrag(state, haptic, false) }
      )
    }
}

private fun finishDrag(state: XDriveState, haptic: android.view.View, drop: Boolean) {
  val drag = state.drag
  val target = if (drop && drag.moved) drag.hovered else null
  val items = drag.items
  drag.dropAt = if (target != null) drag.targets[drag.hoveredTarget]?.bounds?.center else null
  drag.end()
  state.host.noSwipeBack(drag, null)
  if (drag.ghost.isNotEmpty()) {
    // Into the folder it was dropped on, or fading where it was let go
    drag.leavingJob = state.scope.launch {
      drag.leaving.snapTo(0f)
      drag.leaving.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
      drag.ghost = emptyList()
    }
  }
  if (target != null && items.isNotEmpty()) {
    XgramHaptics.confirm(haptic)
    state.dropOn(target, items)
  }
}

/** A drop target: registers where it is under its own [targetKey] while on screen; drops go to [dropKey]. */
@Composable
internal fun Modifier.xdriveDropTarget(state: XDriveState, targetKey: String, dropKey: String, dock: Boolean = false): Modifier {
  DisposableEffect(targetKey, dropKey) {
    onDispose { state.drag.targets.remove(targetKey) }
  }
  return this.onGloballyPositioned { c ->
    val root = state.root
    if (root != null && root.isAttached && c.isAttached) {
      val rect = root.localBoundingBoxOf(c, clipBounds = true)
      val target = state.drag.targets[targetKey]
      if (target != null && target.drop == dropKey) target.bounds = rect else state.drag.targets[targetKey] = XDriveDrag.Target(rect, dropKey, dock)
    }
  }
}

/** The thumbnail of an item, faded in over its tiny preview, or its kind's icon on a tile. */
@Composable
internal fun XDriveThumb(message: TdApi.Message, modifier: Modifier, iconSize: Int = 24) {
  val tdlib = LocalXgramHost.current.tdlib
  val (file, mini) = remember(message.id, message.content) { XDriveItems.thumbOf(message) }
  val preview = remember(message.id, file?.id) { XDriveThumbs.mini(mini)?.asImageBitmap() }
  var picture by remember(message.id, file?.id) { mutableStateOf(XDriveThumbs.cached(file?.id)?.asImageBitmap()) }
  val shown = remember(message.id, file?.id) { Animatable(if (picture != null) 1f else 0f) }
  val hidden = remember(message.id, message.content, LocalXgramHost.current.version) { XDriveItems.isHidden(message) }
  LaunchedEffect(message.id, file?.id) {
    if (file != null && picture == null) {
      XDriveThumbs.load(tdlib, file, 360)?.let {
        picture = it.asImageBitmap()
        shown.animateTo(1f, tween(180))
      }
    }
  }
  val cs = MaterialTheme.colorScheme
  Box(modifier.background(boxColor), contentAlignment = Alignment.Center) {
    if (preview != null) {
      Image(preview, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else if (picture == null) {
      val kind = XDriveItems.kindOf(message)
      if (hidden) {
        Icon(tgxIcon(R.drawable.baseline_vpn_key_24), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(iconSize.dp))
      } else if (kind == XDriveKind.FILE) {
        Text(extensionOf(message), color = cs.onSecondaryContainer, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
      } else {
        Icon(tgxIcon(iconOf(kind)), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(iconSize.dp))
      }
    }
    picture?.let {
      Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown.value })
    }
  }
}

/** A file's extension, for its badge ("PDF", "ZIP"). */
internal fun extensionOf(message: TdApi.Message): String {
  val name = (message.content as? TdApi.MessageDocument)?.document?.fileName ?: return "FILE"
  val dot = name.lastIndexOf('.')
  return if (dot in 1 until name.length - 1 && name.length - dot <= 6) name.substring(dot + 1).uppercase() else "FILE"
}

internal fun iconOf(kind: XDriveKind): Int = when (kind) {
  XDriveKind.PHOTO -> R.drawable.baseline_image_24
  XDriveKind.VIDEO -> R.drawable.baseline_videocam_24
  XDriveKind.GIF -> R.drawable.deproko_baseline_gif_24
  XDriveKind.FILE -> R.drawable.baseline_insert_drive_file_24
  XDriveKind.MUSIC -> R.drawable.baseline_music_note_24
  XDriveKind.VOICE -> R.drawable.baseline_mic_24
  XDriveKind.LINK -> R.drawable.baseline_link_24
  XDriveKind.NOTE -> R.drawable.baseline_format_text_24
  XDriveKind.OTHER -> R.drawable.baseline_cloud_24
}

/** What TalkBack says for a tile: its kind (or name) and date. */
internal fun describe(message: TdApi.Message): String {
  val kind = when (XDriveItems.kindOf(message)) {
    XDriveKind.PHOTO -> Lang.getString(R.string.XgramXDriveKindPhoto)
    XDriveKind.VIDEO -> Lang.getString(R.string.XgramXDriveKindVideo)
    XDriveKind.GIF -> Lang.getString(R.string.XgramXDriveKindGif)
    else -> XDriveItems.shownTitle(message)
  }
  return kind + ", " + XDriveItems.shownSubtitle(message)
}

/**
 * An item as a row of one card ([first], [last]: its rounded ends): the picture, the name, then its size or site, the
 * date and, where folders mix, the folder it is in. A selected row rounds off and tints.
 */
@Composable
internal fun XDriveRow(state: XDriveState, message: TdApi.Message, first: Boolean, last: Boolean, folder: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
  state.host.version // Hide passwords and logins may have changed
  val isSelected = state.selected.containsKey(message.id)
  val cs = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val container by animateColorAsState(if (isSelected) cs.secondaryContainer else cs.surfaceBright, motion.defaultEffectsSpec(), label = "rowContainer")
  val round = if (isClassic) 0.dp else 20.dp
  val edge = if (isClassic) 0.dp else 4.dp
  val top by animateDpAsState(if (first || isSelected) round else edge, motion.defaultEffectsSpec(), label = "rowTop")
  val bottom by animateDpAsState(if (last || isSelected) round else edge, motion.defaultEffectsSpec(), label = "rowBottom")
  Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(container).classicLine(!last, start = 74.dp)
      .xdriveItem(state, message, onOpen = onOpen).heightIn(min = 72.dp).padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    val download = downloadOf(state, message)
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(if (isClassic) 4.dp else 12.dp))) {
      XDriveThumb(message, Modifier.fillMaxSize())
      Downloading(download)
      RowCheck(isSelected)
    }
    Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
      Text(XDriveItems.shownTitle(message), style = MaterialTheme.typography.bodyLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      val size = XDriveItems.fileOf(message)?.size ?: 0L
      val detail = if (download != null && size > 0L) str(R.string.XgramXDriveUploadOf, Strings.buildSize(download.loaded), Strings.buildSize(size)) else XDriveItems.shownSubtitle(message)
      Text(
        if (folder != null) "$detail · $folder" else detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/** The download of an item's file while it comes, or null. */
@Composable
private fun downloadOf(state: XDriveState, message: TdApi.Message): XDriveTransfers.Download? =
  XDriveItems.fileOf(message)?.let { state.transfers.downloads[it.id] }

/** Over a thumbnail while its file is downloaded: how far it is, around a stop sign (a tap on the item stops it). */
@Composable
private fun Downloading(download: XDriveTransfers.Download?) {
  val motion = MaterialTheme.motionScheme
  // As it was while it fades away
  var last by remember { mutableStateOf<XDriveTransfers.Download?>(null) }
  if (download != null && download !== last) last = download
  AnimatedVisibility(download != null, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
    val progress by animateFloatAsState(last?.progress ?: 0f, motion.slowEffectsSpec(), label = "download")
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .92f)), contentAlignment = Alignment.Center) {
      if (progress > 0f) {
        CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
      } else {
        CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
      }
      Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.XgramXDriveDownloadStop), tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(16.dp))
    }
  }
}

/**
 * Something on its way to XDrive, over the list: how far it is and a way to stop it; when it couldn't be sent, why, with
 * Try again. A row of one card with the others ([first], [last]).
 */
@Composable
internal fun UploadRow(state: XDriveState, upload: XDriveTransfers.Upload, first: Boolean, last: Boolean, modifier: Modifier = Modifier) {
  val cs = MaterialTheme.colorScheme
  val message = upload.message
  val error = upload.error
  val top = if (isClassic) 0.dp else if (first) 20.dp else 4.dp
  val bottom = if (isClassic) 0.dp else if (last) 20.dp else 4.dp
  Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(cs.surfaceBright).classicLine(!last, start = 74.dp).heightIn(min = 72.dp).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    XDriveThumb(message, Modifier.size(48.dp).clip(RoundedCornerShape(if (isClassic) 4.dp else 12.dp)))
    Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
      Text(XDriveItems.shownTitle(message), style = MaterialTheme.typography.bodyLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (error != null) {
        Text(error, style = MaterialTheme.typography.bodyMedium, color = cs.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
      } else {
        val size = XDriveItems.fileOf(message)?.let { maxOf(it.size, it.expectedSize) } ?: 0L
        val progress = upload.progress
        val detail = if (progress >= 0f && size > 0L) str(R.string.XgramXDriveUploadOf, Strings.buildSize((size * progress).toLong()), Strings.buildSize(size)) else str(R.string.XgramXDriveUploadWaiting)
        val folder = state.folderNameOf(upload)
        Text(
          if (folder != null) "$detail · $folder" else detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
          maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val shown by animateFloatAsState(progress.coerceAtLeast(0f), MaterialTheme.motionScheme.slowEffectsSpec(), label = "upload")
        val bar = Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp)
        if (progress >= 0f) LinearWavyProgressIndicator(progress = { shown }, modifier = bar) else LinearWavyProgressIndicator(modifier = bar)
      }
    }
    if (error != null && upload.canRetry) {
      TextButton(onClick = { state.transfers.retry(upload) }) { Text(str(R.string.XgramXDriveRetry)) }
    }
    IconButton(onClick = { state.transfers.cancel(upload) }) {
      Icon(
        tgxIcon(if (error != null) R.drawable.baseline_delete_24 else R.drawable.baseline_close_24), tint = cs.onSurfaceVariant,
        contentDescription = str(if (error != null) R.string.XgramXDriveUploadRemove else R.string.XgramXDriveUploadStop)
      )
    }
  }
}

/** The check over a selected row's thumbnail (outside the row's scope, for the plain AnimatedVisibility). */
@Composable
private fun RowCheck(visible: Boolean) {
  val motion = MaterialTheme.motionScheme
  AnimatedVisibility(visible, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
    }
  }
}

/**
 * A tile of a grid: a photo, video or GIF square (it shrinks and rounds when selected, a check on it), or anything
 * else as its kind's tile with the name along its bottom.
 */
@Composable
internal fun XDriveCell(state: XDriveState, message: TdApi.Message, onOpen: () -> Unit, modifier: Modifier = Modifier) {
  state.host.version // Hide passwords and logins may have changed
  val isSelected = state.selected.containsKey(message.id)
  val motion = MaterialTheme.motionScheme
  val scale by animateFloatAsState(if (isSelected) 0.86f else 1f, motion.fastSpatialSpec(), label = "cellScale")
  val corner by animateDpAsState(if (isClassic) 0.dp else if (isSelected) 24.dp else 8.dp, motion.fastSpatialSpec(), label = "cellCorner")
  val kind = XDriveItems.kindOf(message)
  val visual = kind == XDriveKind.PHOTO || kind == XDriveKind.VIDEO || kind == XDriveKind.GIF
  Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(if (isClassic) 0.dp else 12.dp)).background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)) {
    Box(Modifier.fillMaxSize().scale(scale).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).xdriveItem(state, message, describe(message), onOpen)) {
      XDriveThumb(message, Modifier.fillMaxSize(), iconSize = if (visual) 24 else 32)
      if (kind == XDriveKind.VIDEO || kind == XDriveKind.GIF) {
        Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(22.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(if (kind == XDriveKind.GIF) R.drawable.deproko_baseline_gif_24 else R.drawable.baseline_play_arrow_36_white), contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
      }
      if (!visual) {
        Text(
          XDriveItems.shownTitle(message), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceBright.copy(alpha = .92f)).padding(horizontal = 6.dp, vertical = 4.dp)
        )
      }
      Downloading(downloadOf(state, message))
    }
    AnimatedVisibility(isSelected, modifier = Modifier.align(Alignment.TopStart).padding(4.dp), enter = scaleIn(motion.fastSpatialSpec()), exit = scaleOut(motion.fastSpatialSpec())) {
      Box(Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
        Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
      }
    }
  }
}

/** A folder's badge: its icon (or the user's emoji) on a tonal circle, the same for every folder. */
@Composable
internal fun FolderBadge(emoji: String?, icon: Int, size: Dp) {
  val cs = MaterialTheme.colorScheme
  val density = LocalDensity.current
  Box(Modifier.size(size).clip(CircleShape).background(boxColor), contentAlignment = Alignment.Center) {
    if (emoji != null) {
      // Sized in dp, not sp: the emoji stays inside its badge at any font size
      Text(emoji, fontSize = with(density) { (size * 0.46f).toSp() })
    } else {
      Icon(tgxIcon(icon), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(size * 0.52f))
    }
  }
}

/**
 * A folder: its badge, its name on up to two lines, how many are in it. A long press opens its options. Dropping on it
 * puts the dragged items in: while a drag is over it, it takes the accent color and grows a little.
 */
@Composable
internal fun FolderTile(state: XDriveState, folder: XDriveFolderItem, onClick: () -> Unit, modifier: Modifier = Modifier, last: Boolean = true) {
  val classic = isClassic
  val motion = MaterialTheme.motionScheme
  val cs = MaterialTheme.colorScheme
  val targetKey = "tile:" + folder.id
  val hovered = state.drag.hoveredTarget == targetKey
  var menu by remember { mutableStateOf(false) }
  val slide = remember { SlideMenuRows() }
  val scale by animateFloatAsState(if (hovered && !classic) 1.04f else 1f, motion.fastSpatialSpec(), label = "tileScale")
  val color by animateColorAsState(if (hovered) cs.primaryContainer else cs.surfaceBright, motion.defaultEffectsSpec(), label = "tileColor")
  val content by animateColorAsState(if (hovered) cs.onPrimaryContainer else cs.onSurface, motion.defaultEffectsSpec(), label = "tileContent")
  Box(modifier.xdriveDropTarget(state, targetKey, folder.id)) {
    Row(
      Modifier.fillMaxWidth()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .clip(RoundedCornerShape(if (classic) 0.dp else 20.dp)).background(color).classicLine(!last, start = 74.dp)
        .combinedClickable(
          onLongClickLabel = str(R.string.XgramXDriveFolderMenu, folder.name),
          onLongClick = {
            menu = true
            slide.onOpened()
          },
          onClick = onClick
        )
        .semantics(mergeDescendants = true) { role = Role.Button }
        .heightIn(min = if (classic) 72.dp else 76.dp).padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // As wide as the files' pictures in the classic design, where both are rows
      FolderBadge(folder.emoji, folder.icon, if (classic) 48.dp else 36.dp)
      Column(Modifier.weight(1f).padding(start = if (classic) 14.dp else 10.dp)) {
        Text(folder.name, style = if (classic) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleSmall, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(itemCount(folder.count), style = if (classic) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, color = if (hovered) content else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    FolderMenu(state, folder, menu, slide) {
      menu = false
      slide.onClosed()
    }
  }
}

/**
 * A folder's options: rename and its icon, then delete on its own (Expressive's grouped menu). [slide]: the finger that held
 * the folder goes on to a row.
 */
@Composable
internal fun FolderMenu(state: XDriveState, folder: XDriveFolderItem, expanded: Boolean, slide: SlideMenuRows = remember { SlideMenuRows() }, onDismiss: () -> Unit) {
  val error = MaterialTheme.colorScheme.error
  DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2), containerColor = menuContainerColor) {
      val rename = slide.row {
        onDismiss()
        state.index.findFolder(folder.id)?.let { XDriveActions.renameFolder(state.host, it) }
      }
      DropdownMenuItem(
        onClick = { rename.onClick() },
        modifier = rename.modifier,
        interactionSource = rename.interactions,
        text = { Text(str(R.string.XgramXDriveRename)) },
        shape = MenuDefaults.itemShape(0, 2).shape,
        leadingIcon = { Icon(tgxIcon(R.drawable.baseline_edit_24), null) }
      )
      val icon = slide.row {
        onDismiss()
        state.iconPicker = folder.id
      }
      DropdownMenuItem(
        onClick = { icon.onClick() },
        modifier = icon.modifier,
        interactionSource = icon.interactions,
        text = { Text(str(R.string.XgramXDriveFolderIcon)) },
        shape = MenuDefaults.itemShape(1, 2).shape,
        leadingIcon = { Icon(tgxIcon(folder.icon), null) }
      )
    }
    MenuGroupGap()
    DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2), containerColor = menuContainerColor) {
      val delete = slide.row {
        onDismiss()
        state.deleteFolder(folder.id)
      }
      DropdownMenuItem(
        onClick = { delete.onClick() },
        modifier = delete.modifier,
        interactionSource = delete.interactions,
        text = { Text(str(R.string.XgramXDriveDeleteFolder), color = error) },
        shape = MenuDefaults.itemShape(0, 1).shape,
        leadingIcon = { Icon(tgxIcon(R.drawable.baseline_delete_24), null, tint = error) }
      )
    }
  }
}

/**
 * The dragged items under the finger: the first one's picture, tilted, with how many there are; let go, it shrinks into
 * the folder it was dropped on. Placed in physical coordinates (from the left, in right-to-left too), as the drag's
 * position is.
 */
@Composable
internal fun BoxScope.DragGhost(state: XDriveState) {
  val drag = state.drag
  val items = drag.ghost
  if (items.isEmpty()) return
  val motion = MaterialTheme.motionScheme
  val lift by animateFloatAsState(if (drag.hovered != null) 0.8f else 1f, motion.fastSpatialSpec(), label = "ghostLift")
  val half = with(LocalDensity.current) { 36.dp.toPx() }
  Box(
    Modifier
      .align(AbsoluteAlignment.TopLeft)
      .absoluteOffset {
        val gone = if (drag.active) 0f else drag.leaving.value
        // Above the finger while dragged; onto the middle of the folder as it goes in
        val from = drag.position - Offset(half, half * 1.6f)
        val to = drag.dropAt?.let { it - Offset(half, half) } ?: from
        IntOffset((from.x + (to.x - from.x) * gone).toInt(), (from.y + (to.y - from.y) * gone).toInt())
      }
      .graphicsLayer {
        val gone = if (drag.active) 0f else drag.leaving.value
        val s = lift * (1f - (if (drag.dropAt != null) 0.7f else 0.1f) * gone)
        scaleX = s
        scaleY = s
        rotationZ = -6f * (1f - gone)
        alpha = 0.95f * (1f - gone * gone)
      }
  ) {
    Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 12.dp, tonalElevation = 2.dp, modifier = Modifier.size(72.dp)) {
      XDriveThumb(items[0], Modifier.fillMaxSize(), iconSize = 28)
    }
    if (items.size > 1) {
      Box(
        Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
      ) {
        Text(items.size.toString(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/** One chip of the drop dock: a folder, a new folder or out of the folder; it grows while a drag hovers it. */
@Composable
internal fun DropChip(state: XDriveState, key: String, label: String, emoji: String?, icon: Int) {
  val motion = MaterialTheme.motionScheme
  val targetKey = "dock:$key"
  val hovered = state.drag.hoveredTarget == targetKey
  val scale by animateFloatAsState(if (hovered) 1.1f else 1f, motion.fastSpatialSpec(), label = "chipScale")
  val color by animateColorAsState(if (hovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer, motion.fastEffectsSpec(), label = "chipColor")
  val content by animateColorAsState(if (hovered) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer, motion.fastEffectsSpec(), label = "chipContent")
  Row(
    Modifier.xdriveDropTarget(state, targetKey, key, dock = true).scale(scale).heightIn(min = 44.dp).clip(CircleShape).background(color).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (emoji != null) {
      Text(emoji, fontSize = 18.sp)
    } else {
      Icon(tgxIcon(icon), contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
    }
    Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
  }
}

private val DOCK_BELOW = 40.dp

/**
 * Rises while a drag runs: a new folder, out of the folder, then every folder as a chip to drop on, in up to two rows
 * that scroll sideways (by themselves while the finger rests near an edge).
 */
@Composable
internal fun DropDock(state: XDriveState, bottomInset: Dp, frost: FrostPage?) {
  val folders = state.folders
  // Kept as it was while the dock slides away: the drag has no items by then
  val inFolder = remember { state.drag.items.any { state.index.folderOf(it.id) != null } }
  val grid = rememberLazyGridState()
  val density = LocalDensity.current
  val keys = remember(folders, inFolder) {
    val list = ArrayList<Pair<String, XDriveFolderItem?>>()
    list.add(DROP_NEW to null)
    if (inFolder) list.add(DROP_OUT to null)
    folders.forEach { if (it.id != state.folderId) list.add(it.id to it) }
    list
  }
  val rows = if (keys.size > 5) 2 else 1
  // The finger's position is physical; right-to-left, the chips' start is on the right, so a step's sign turns
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  LaunchedEffect(state.drag.moved, rtl) {
    val edge = with(density) { 56.dp.toPx() }
    val toward = if (rtl) -1f else 1f
    while (state.drag.moved) {
      val area = state.dockBounds
      val p = state.drag.position
      if (area != null && area.contains(p)) {
        val step = when {
          p.x < area.left + edge -> -18f * toward
          p.x > area.right - edge -> 18f * toward
          else -> 0f
        }
        if (step != 0f && grid.scrollBy(step) != 0f) {
          delay(16)
          // The chips moved under the resting finger: what it is over now
          state.drag.moveBy(Offset.Zero, 0f, state.dockBounds)
          continue
        }
      }
      delay(16)
    }
  }
  val round = if (isClassic) 0.dp else 32.dp
  Surface(
    shape = RoundedCornerShape(topStart = round, topEnd = round),
    color = if (frost != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation = if (frost != null) 0.dp else 12.dp,
    // It reaches below the screen: its spring rises past its place, and no gap may open under it
    modifier = Modifier.fillMaxWidth().offset(y = DOCK_BELOW).onGloballyPositioned { c ->
      val root = state.root
      if (root != null && root.isAttached && c.isAttached) state.dockBounds = root.localBoundingBoxOf(c, clipBounds = false)
    }.then(if (frost != null) Modifier.frosted(frost, RoundedCornerShape(topStart = round, topEnd = round), MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
  ) {
    Column(Modifier.padding(top = 18.dp, bottom = 18.dp + bottomInset + DOCK_BELOW)) {
      Text(str(R.string.XgramXDriveDropHere), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, bottom = 12.dp))
      LazyHorizontalGrid(
        rows = GridCells.Fixed(rows),
        state = grid,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().height(if (rows == 2) 104.dp else 48.dp)
      ) {
        items(keys.size, key = { keys[it].first }) { i ->
          val (key, folder) = keys[i]
          when {
            key == DROP_NEW -> DropChip(state, DROP_NEW, str(R.string.XgramXDriveNewFolder), null, R.drawable.baseline_create_new_folder_24)
            key == DROP_OUT -> DropChip(state, DROP_OUT, str(R.string.XgramXDriveOutOfFolder), null, R.drawable.baseline_archive_24)
            folder != null -> DropChip(state, key, folder.name, folder.emoji, folder.icon)
          }
        }
      }
    }
  }
}

@Composable
internal fun EmptyNote(text: String, modifier: Modifier = Modifier, title: String? = null, icon: Int = R.drawable.baseline_cloud_24, actions: @Composable () -> Unit = {}) {
  Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    if (isClassic) Icon(tgxIcon(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(56.dp))
    else Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
    }
    Spacer(Modifier.height(16.dp))
    if (title != null) {
      Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
      Spacer(Modifier.height(4.dp))
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    actions()
  }
}

/** The folder icon picker: Material icons (named for TalkBack) in shapes, the chosen one filled; or an emoji instead. */
@Composable
internal fun IconSheet(state: XDriveState, folder: XDriveIndex.Folder) {
  val c = MaterialTheme.colorScheme
  val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val close: (() -> Unit) -> Unit = { after ->
    scope.launch { sheet.hide() }.invokeOnCompletion {
      state.iconPicker = null
      after()
    }
  }
  ModalBottomSheet(onDismissRequest = { state.iconPicker = null }, sheetState = sheet) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
      Text(str(R.string.XgramXDriveFolderIcon), style = MaterialTheme.typography.titleLarge)
      Text(folder.name, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp))
      val current = if (folder.emoji == null) folder.icon ?: "folder" else null
      LazyVerticalGrid(
        columns = GridCells.Adaptive(64.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
      ) {
        items(XDriveIcons.ALL.size, key = { XDriveIcons.ALL[it].first }) { i ->
          val (key, res) = XDriveIcons.ALL[i]
          val chosen = key == current
          val label = XDriveIcons.LABELS[key]?.let { str(it) } ?: key
          Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Box(
              Modifier.size(56.dp).clip(if (chosen) MaterialShapes.Cookie9Sided.toShape() else if (isClassic) CircleShape else RoundedCornerShape(18.dp))
                .background(if (chosen) c.primary else c.surfaceContainerHigh)
                .selectable(selected = chosen, role = Role.RadioButton) {
                  close { state.index.setLook(folder.id, if (key == "folder") null else key, null) }
                }
                .semantics { contentDescription = label },
              contentAlignment = Alignment.Center
            ) {
              Icon(tgxIcon(res), contentDescription = null, tint = if (chosen) c.onPrimary else c.onSurfaceVariant)
            }
          }
        }
      }
      TextButton(onClick = { close { askEmoji(state, folder) } }, modifier = Modifier.padding(top = 12.dp)) {
        Text(str(R.string.XgramXDriveUseEmoji))
      }
    }
  }
}

private fun askEmoji(state: XDriveState, folder: XDriveIndex.Folder) {
  state.host.prompt(PromptSpec(title = Lang.getString(R.string.XgramXDriveFolderEmoji), hint = Lang.getString(R.string.XgramXDriveFolderEmojiHint), initial = folder.emoji ?: "") { text ->
    val value = text.trim()
    var end = 0
    while (end < value.length) {
      val cp = value.codePointAt(end)
      if (Character.isLetterOrDigit(cp) || Character.isWhitespace(cp)) break
      end += Character.charCount(cp)
    }
    val emoji = value.substring(0, end).takeIf { it.isNotEmpty() }
    if (emoji != null) state.index.setLook(folder.id, null, emoji)
  })
}

/** Clickable without a ripple (scrims). */
internal fun Modifier.plainClick(onClick: () -> Unit): Modifier = this.clickable(interactionSource = null, indication = null, onClick = onClick)
