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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.LinearWavyProgressIndicator
import com.fahadali.xgram.compose.ui.XgramLoading
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.ui.MaxPageWidth
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.layout.XgramGridPinch
import com.fahadali.xgram.xdrive.XDrive
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveFeed
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveOrganizer
import com.fahadali.xgram.xdrive.XDriveScope
import com.fahadali.xgram.xdrive.XDriveTransfers
import com.fahadali.xgram.xdrive.XDriveView
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/** Rows of folders shown before "Show all". */
private const val FOLDER_ROWS = 3

/** The same in the classic design, where each is a row of its own. */
private const val CLASSIC_FOLDERS = 5

/** How long the last list stays while the next one is read, at most; and how long a wait is before it shows. */
private const val HOLD_MS = 400L
private const val LATE_MS = 300L

/** Things in no folder before XDrive offers to sort them. */
private const val HINT_FROM = 8

/** What the list shows. Two with the same [key] are the same place (a search as it is typed): it changes without a fade. */
private data class Listing(val feed: XDriveFeed, val sort: XDriveSort, val grid: Boolean) {
  val key: String
    get() = if (feed.query.isNotEmpty()) "search:" + feed.view.name else feed.view.name + ":" + sort.name + ":" + grid

  /** Its items can show, or it is known to be empty; by name or size once every item is read, so it is sorted once. */
  fun ready(): Boolean = feed.settled.value && (sort == XDriveSort.DATE || feed.readAll.value)
}

/**
 * XDrive's one list: a kind's items or the search's, else the page's own ([XDriveState.home]). Changing what it shows
 * fades from the one to the other once the new one is read, never through an empty page.
 */
@Composable
internal fun XDriveList(state: XDriveState, modifier: Modifier = Modifier) {
  // The search follows the typing a moment later
  var query by remember { mutableStateOf("") }
  LaunchedEffect(state.query) {
    if (state.query.isNotBlank()) delay(300)
    query = state.query.trim()
  }
  val kind = state.kind
  val plain = kind == XDriveView.ALL && query.isEmpty()
  val scope = if (plain || state.folderId != null) state.home else XDriveScope.Everything
  val feed = remember(state, kind, scope, query) { state.feed(kind, scope, query) }
  val media = kind == XDriveView.MEDIA
  // Media is a gallery by month; a search comes newest first
  val wanted = Listing(feed, if (media || query.isNotEmpty()) XDriveSort.DATE else XDriveLook.sort, media || (XDriveLook.grid && query.isEmpty()))
  LaunchedEffect(wanted) {
    if (wanted.sort != XDriveSort.DATE) feed.loadAll() else feed.stopLoadingAll()
  }
  var shown by remember { mutableStateOf(wanted) }
  // The folders over the items show right away, whatever the items still wait for
  val folders = state.folderId == null && plain
  LaunchedEffect(wanted) {
    if (shown != wanted) {
      withTimeoutOrNull(HOLD_MS) { snapshotFlow { wanted.ready() || (folders && state.folders.isNotEmpty()) }.first { it } }
      if (shown.feed === wanted.feed) {
        // Rows to tiles and back stay where they are; another order starts at its top
        state.forgetGrid(wanted.key)
        if (shown.sort == wanted.sort) state.grid(wanted.key, like = shown.key)
      }
      shown = wanted
    }
  }
  val motion = MaterialTheme.motionScheme
  AnimatedContent(
    targetState = shown,
    modifier = modifier,
    transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
    contentKey = { it.key },
    label = "xdriveList"
  ) { listing ->
    ListingContent(state, listing, current = listing == shown)
  }
}

@Composable
private fun ListingContent(state: XDriveState, listing: Listing, current: Boolean) {
  val feed = listing.feed
  val withFolders = state.folderId == null && feed.scope == XDriveScope.Unsorted && feed.query.isEmpty()
  // Searched: the folders of that name, over what was found in them all
  val folders = when {
    withFolders -> state.folders
    state.folderId == null && feed.query.isNotEmpty() -> state.foldersNamed(feed.query)
    else -> emptyList<XDriveFolderItem>()
  }
  val uploads = if (feed.query.isEmpty() && feed.view == XDriveView.ALL) state.uploads else emptyList<XDriveTransfers.Upload>()
  val listed = listing.ready()
  val version = feed.version.intValue
  val list = remember(feed, version, listing.sort, listed, state.host.version) {
    when {
      !listed -> emptyList<TdApi.Message>()
      listing.sort == XDriveSort.NAME -> feed.items.map { it to XDriveItems.shownTitle(it).lowercase() }.sortedBy { it.second }.map { it.first }
      listing.sort == XDriveSort.SIZE -> feed.items.sortedByDescending { XDriveItems.fileOf(it)?.size ?: 0L }
      else -> feed.items.toList()
    }
  }
  if (current && state.selectingAll) {
    LaunchedEffect(feed) { feed.loadAll() }
    LaunchedEffect(list, feed.readAll.value) { state.selectListed(list, feed.readAll.value) }
  }
  // Nothing here to scroll yet: it reads on by itself until there is, or to the end
  LaunchedEffect(feed) {
    snapshotFlow { feed.items.isEmpty() && !feed.loading.value && !feed.reachedEnd.value && (feed.scope !is XDriveScope.InFolder || state.indexLoaded) }
      .collect { if (it) feed.loadMore() }
  }
  val needsFolders = withFolders || feed.scope is XDriveScope.InFolder
  val ready = (!needsFolders || state.indexLoaded) && (listed || folders.isNotEmpty() || uploads.isNotEmpty())
  // Read while its page was already open: it fades in, at once
  val shown = remember { Animatable(if (ready) 1f else 0f) }
  val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
  LaunchedEffect(ready) { if (ready) shown.animateTo(1f, fade) else shown.snapTo(0f) }
  val reading = if (listing.sort != XDriveSort.DATE) str(R.string.XgramXDriveReadingNow, itemCount(feed.items.size)) else null
  when {
    needsFolders && state.indexFailed -> LoadFailed { state.index.load(null) }
    !ready -> Waiting(reading)
    feed.failed.value && list.isEmpty() && folders.isEmpty() && uploads.isEmpty() -> LoadFailed { feed.retry() }
    list.isEmpty() && folders.isEmpty() && uploads.isEmpty() -> Empty(state, feed)
    else -> Items(state, listing, list, folders, uploads, withFolders, listed, reading, Modifier.graphicsLayer { alpha = shown.value })
  }
}

/** The list couldn't be read, and there is nothing to show instead. */
@Composable
private fun LoadFailed(onRetry: () -> Unit) {
  EmptyNote(str(R.string.XgramXDriveLoadFailed)) {
    FilledTonalButton(onClick = onRetry) { Text(str(R.string.XgramXDriveRetry)) }
  }
}

/** Reads on while the end of the list is near: after a scroll, and after a page that brought too little. */
@Composable
private fun LoadMore(feed: XDriveFeed, grid: LazyGridState) {
  LaunchedEffect(feed, grid) {
    snapshotFlow {
      val info = grid.layoutInfo
      val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      last >= info.totalItemsCount - 24 && !feed.loading.value && !feed.reachedEnd.value
    }.collect { if (it) feed.loadMore() }
  }
}

@Composable
private fun Items(
  state: XDriveState, listing: Listing, list: List<TdApi.Message>, folders: List<XDriveFolderItem>, uploads: List<XDriveTransfers.Upload>, withFolders: Boolean,
  listed: Boolean, reading: String?, modifier: Modifier
) {
  val feed = listing.feed
  val controller = state.host.controller
  val currentList by rememberUpdatedState(list)
  val media = feed.view == XDriveView.MEDIA
  val searched = feed.query.isNotEmpty()
  val grid = state.grid(listing.key)
  LoadMore(feed, grid)
  if (searched) {
    // Another search starts at its top, in the same frame as its results
    remember(feed) { grid.requestScrollToItem(0) }
  }
  // Two fingers resize the tiles
  val view = LocalView.current
  val zoomScope = rememberCoroutineScope()
  val zoom = remember(grid, view) { XDriveGridZoom(grid, view, zoomScope) }
  DisposableEffect(zoom) { onDispose { zoom.leave() } }
  // As the settings pages' lists: out quickly, in and into place on the theme's springs, no moves with Reduce motion. While
  // two fingers resize the tiles, they move them
  val fadeIn = MaterialTheme.motionScheme.defaultEffectsSpec<Float>().takeUnless { zoom.active }
  val fadeOut = MaterialTheme.motionScheme.fastEffectsSpec<Float>().takeUnless { zoom.active }
  val move = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>().takeUnless { zoom.active || XgramMotion.reduce() }
  val entries: List<Any> = remember(list, media) { if (media) byMonth(list) else list }
  val keyboard = LocalSoftwareKeyboardController.current
  val open: (TdApi.Message) -> Unit = {
    keyboard?.hide()
    XDriveActions.open(state.host, it, currentList)
  }
  val organizer = state.organizer
  val strip = withFolders && (organizer.running || organizer.phase == XDriveOrganizer.Phase.REVIEW ||
    (folders.isEmpty() && !state.hintClosed && list.size >= HINT_FROM && state.index.organizedUpTo() == 0L))
  // It comes in over the first row: seen when the list is at its top, instead of right above it
  remember(strip) { if (strip && Snapshot.withoutReadObservation { grid.firstVisibleItemIndex } == 0) grid.requestScrollToItem(0) }
  // The same for a new upload: what was just picked shows
  val newest = uploads.firstOrNull()?.key
  LaunchedEffect(newest) { if (newest != null && grid.firstVisibleItemIndex <= 3) grid.requestScrollToItem(0) }
  // Clear of the button, and of the message box under it in the classic design
  val classic = isClassic
  val bottom = with(LocalDensity.current) { if (classic) maxOf(state.host.bottomInset, state.boxHeight.intValue).toDp() + 88.dp else state.host.bottomInset.toDp() + 96.dp }
  BoxWithConstraints(modifier.fillMaxSize()) {
    // Folder tiles, item tiles and rows in one grid: its columns are what both kinds of tiles divide into
    // Rows are as wide as the settings pages' at most, in the middle; tiles take the whole width
    val side = if (classic) 0.dp else if (listing.grid) 12.dp else ((maxWidth - MaxPageWidth) / 2 + 12.dp).coerceAtLeast(12.dp)
    val room = maxWidth - side * 2
    val folderColumns = if (classic) 1 else (room / 176.dp).toInt().coerceIn(2, 4)
    // Two fingers resize the tiles: the window's columns and how many more or less
    val defaultColumns = (room / 112.dp).toInt().coerceIn(3, 8)
    var resized by remember { mutableIntStateOf(XgramSettings.instance().gridColumns(XgramSettings.GRID_DRIVE)) }
    val cellColumns = XgramGridPinch.columns(defaultColumns, resized)
    val inset = with(LocalDensity.current) { side.toPx() }
    val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val columns = lcm(folderColumns, cellColumns)
    val firstFolders = if (classic) CLASSIC_FOLDERS else folderColumns * FOLDER_ROWS
    val foldable = folders.size > firstFolders + 1
    val shownFolders = if (foldable && !state.allFolders) folders.take(firstFolders) else folders
    // The items below before the tiles: one each, but the uploads and folders
    val before = listOf(strip, !media && !searched, foldable, shownFolders.isNotEmpty() && list.isNotEmpty()).count { it } + uploads.size + shownFolders.size
    SideEffect {
      zoom.defaultColumns = defaultColumns
      zoom.inset = inset
      zoom.firstItem = before
      zoom.tileAt = { entries.getOrNull(it - before) is TdApi.Message }
      zoom.spec = settle
      zoom.shown = { XgramGridPinch.columns(defaultColumns, resized) }
      zoom.resize = {
        resized = it - defaultColumns
        XgramSettings.instance().setGridColumns(XgramSettings.GRID_DRIVE, resized)
      }
    }
    val rowGap = if (classic) Modifier else Modifier.padding(start = 4.dp, end = 4.dp, bottom = 2.dp)
    LazyVerticalGrid(
      columns = GridCells.Fixed(columns),
      state = grid,
      contentPadding = PaddingValues(start = side, end = side, top = if (classic) 0.dp else 4.dp, bottom = bottom),
      modifier = Modifier.fillMaxSize().then(
        if (listing.grid) zoom.modifier else Modifier
      )
    ) {
      if (strip) {
        item(key = "organize", span = { GridItemSpan(maxLineSpan) }, contentType = "organize") {
          OrganizeStrip(state, Modifier.animateItem(fadeIn, move, fadeOut))
        }
      }
      items(uploads.size, key = { "u:" + uploads[it].key }, span = { GridItemSpan(maxLineSpan) }, contentType = { "upload" }) { i ->
        UploadRow(state, uploads[i], first = i == 0, last = i == uploads.size - 1, modifier = Modifier.animateItem(fadeIn, move, fadeOut).then(rowGap))
      }
      if (!media && !searched) {
        item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") { ListHead(Modifier.animateItem(fadeIn, move, fadeOut)) }
      }
      items(shownFolders, key = { "f:" + it.id }, span = { GridItemSpan(columns / folderColumns) }, contentType = { "folder" }) { folder ->
        FolderTile(
          state, folder, onClick = { XDrive.openFolder(controller, folder.id) },
          modifier = Modifier.animateItem(fadeIn, move, fadeOut).padding(if (classic) 0.dp else 4.dp), last = folder === shownFolders.last()
        )
      }
      if (foldable) {
        item(key = "allFolders", span = { GridItemSpan(maxLineSpan) }, contentType = "all") {
          Box(Modifier.animateItem(fadeIn, move, fadeOut).fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = {
              if (state.allFolders) grid.requestScrollToItem(0) // the folders kept are at the top
              state.allFolders = !state.allFolders
            }) {
              Text(if (state.allFolders) str(R.string.XgramXDriveFewerFolders) else str(R.string.XgramXDriveAllFolders, folders.size))
            }
          }
        }
      }
      if (shownFolders.isNotEmpty() && list.isNotEmpty()) {
        item(key = "gap", span = { GridItemSpan(maxLineSpan) }, contentType = "gap") { Spacer(Modifier.animateItem(fadeIn, move, fadeOut).height(8.dp)) }
      }
      if (listing.grid) {
        for (entry in entries) {
          when (entry) {
            is Month -> item(key = "m:" + entry.key, span = { GridItemSpan(maxLineSpan) }, contentType = MONTH) {
              Text(
                entry.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.animateItem(fadeIn, move, fadeOut).padding(start = 8.dp, top = 16.dp, bottom = 8.dp).semantics { heading() }
              )
            }
            is TdApi.Message -> item(key = entry.id, span = { GridItemSpan(columns / cellColumns) }, contentType = TILE) {
              XDriveCell(state, entry, onOpen = { open(entry) }, modifier = Modifier.animateItem(fadeIn, move, fadeOut).padding(if (classic) 1.dp else 2.dp))
            }
          }
        }
      } else {
        items(list.size, key = { list[it].id }, span = { GridItemSpan(maxLineSpan) }, contentType = { "row" }) { i ->
          val message = list[i]
          XDriveRow(
            state, message, first = i == 0, last = i == list.size - 1,
            folder = if (feed.scope == XDriveScope.Everything) state.folderNameOf(message) else null,
            onOpen = { open(message) },
            modifier = Modifier.animateItem(fadeIn, move, fadeOut).then(rowGap)
          )
        }
      }
      if (!listed) {
        // The folders are there; what is in none is still being read
        item(key = "reading", span = { GridItemSpan(maxLineSpan) }, contentType = "reading") { Waiting(reading, 24.dp) }
      } else if (feed.failed.value) {
        item(key = "failed", span = { GridItemSpan(maxLineSpan) }, contentType = "failed") {
          Row(Modifier.animateItem(fadeIn, move, fadeOut).fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.XgramXDriveMoreFailed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { feed.retry() }) { Text(str(R.string.XgramXDriveRetry)) }
          }
        }
      }
    }
  }
}

private fun lcm(a: Int, b: Int): Int {
  var x = a
  var y = b
  while (y != 0) {
    val rest = x % y
    x = y
    y = rest
  }
  return a / x * b
}

/** The order (a menu) and rows or tiles, for the folders and the items under it. */
@Composable
private fun ListHead(modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  var menu by remember { mutableStateOf(false) }
  Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Box {
      TextButton(onClick = { menu = true }, colors = ButtonDefaults.textButtonColors(contentColor = cs.onSurfaceVariant), contentPadding = PaddingValues(horizontal = 12.dp)) {
        Icon(tgxIcon(R.drawable.baseline_sort_24), contentDescription = str(R.string.XgramXDriveSort), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(str(XDriveLook.sort.title))
      }
      DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
        val all = XDriveSort.entries
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1), containerColor = menuContainerColor) {
          all.forEachIndexed { i, sort ->
            val chosen = sort == XDriveLook.sort
            CheckableDropdownMenuItem(
              chosen,
              {
                menu = false
                XDriveLook.sort = sort
              },
              { Text(str(sort.title)) },
              MenuDefaults.itemShape(i, all.size),
              leadingIcon = { if (chosen) Icon(tgxIcon(R.drawable.baseline_check_24), null) else Spacer(Modifier.size(24.dp)) }
            )
          }
        }
      }
    }
    Spacer(Modifier.weight(1f))
    IconButton(onClick = { XDriveLook.grid = !XDriveLook.grid }) {
      Icon(
        tgxIcon(if (XDriveLook.grid) R.drawable.baseline_view_list_24 else R.drawable.baseline_grid_view_24), tint = cs.onSurfaceVariant,
        contentDescription = str(if (XDriveLook.grid) R.string.XgramXDriveViewList else R.string.XgramXDriveViewGrid)
      )
    }
  }
}

/**
 * Organize with AI over the list, only when it matters: while it sorts (how far it is), when its folders wait to be
 * looked through, and once as a hint while there are things but no folders. Otherwise it is in the ⋮ menu.
 */
@Composable
private fun OrganizeStrip(state: XDriveState, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  val organizer = state.organizer
  val hint = !organizer.running && organizer.phase != XDriveOrganizer.Phase.REVIEW
  val open = { state.host.openPage(XgramPage.XDRIVE_ORGANIZE) }
  Column(
    modifier.fillMaxWidth().padding(if (isClassic) 0.dp else 4.dp).clip(RoundedCornerShape(if (isClassic) 0.dp else 20.dp)).background(if (isClassic) cs.surfaceBright else cs.secondaryContainer)
      .clickable(role = Role.Button, onClick = open).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
  ) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), contentDescription = null, tint = cs.onSecondaryContainer)
      Text(
        when {
          hint -> str(R.string.XgramXDriveOrganizeHint)
          organizer.running -> organizeStatus(organizer)
          else -> str(R.string.XgramXDriveReadyToReview)
        },
        style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer, maxLines = 3, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
      )
      if (hint) {
        IconButton(onClick = { state.closeHint() }) {
          Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.XgramXDriveClose), tint = cs.onSecondaryContainer)
        }
      } else {
        TextButton(onClick = open) {
          Text(str(if (organizer.phase == XDriveOrganizer.Phase.REVIEW || organizer.phase == XDriveOrganizer.Phase.CONSENT) R.string.XgramXDriveReview else R.string.XgramXDriveOpenItem))
        }
      }
    }
    if (organizer.running && organizer.phase != XDriveOrganizer.Phase.CONSENT) {
      val progress = organizeProgress(organizer)
      val bar = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 8.dp)
      if (progress != null) LinearWavyProgressIndicator(progress = { progress }, modifier = bar) else LinearWavyProgressIndicator(modifier = bar)
    }
  }
}

/** Nothing here: why, and in a folder what can fill it. */
@Composable
private fun Empty(state: XDriveState, feed: XDriveFeed) {
  when {
    feed.query.isNotEmpty() -> EmptyNote(str(R.string.XgramXDriveNoResults))
    state.folderId != null -> EmptyNote(str(R.string.XgramXDriveFolderEmptyInfo), title = str(R.string.XgramXDriveFolderEmpty)) {
      Button(onClick = { XDriveActions.upload(state.host, false, state.folderId) }) { Text(str(R.string.XgramXDriveUploadFiles)) }
    }
    feed.view == XDriveView.ALL -> EmptyNote(str(R.string.XgramXDriveStartInfo), title = str(R.string.XgramXDriveStart))
    else -> EmptyNote(str(R.string.XgramXDriveEmpty))
  }
}

/** A wait long enough to notice (a quick read never flashes it): Expressive's loading indicator, and how far it is. */
@Composable
internal fun Waiting(text: String?, top: Dp = 96.dp) {
  var late by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(LATE_MS)
    late = true
  }
  AnimatedVisibility(late, enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())) {
    Column(Modifier.fillMaxWidth().padding(top = top), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
      XgramLoading(Modifier.size(64.dp))
      if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

private class Month(val title: String, val key: Int)

/** Month titles ("October 2026") between the items, newest first. */
private fun byMonth(items: List<TdApi.Message>): List<Any> {
  val result = ArrayList<Any>(items.size + 12)
  val calendar = Calendar.getInstance()
  val format = java.text.SimpleDateFormat("LLLL yyyy", Lang.locale())
  var last = -1
  for (message in items) {
    calendar.timeInMillis = message.date * 1000L
    val key = calendar.get(Calendar.YEAR) * 12 + calendar.get(Calendar.MONTH)
    if (key != last) {
      last = key
      result.add(Month(format.format(calendar.time), key))
    }
    result.add(message)
  }
  return result
}
