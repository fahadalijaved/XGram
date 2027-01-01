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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.fahadali.xgram.compose.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.ClassicBarTitle
import com.fahadali.xgram.compose.ui.barHeight
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.fahadali.xgram.XgramSettingsController
import com.fahadali.xgram.chats.XgramSavedTopics
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.XgramSettingsPages
import com.fahadali.xgram.compose.theme.LocalClassic
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.FrostPage
import com.fahadali.xgram.compose.ui.frostSource
import com.fahadali.xgram.compose.ui.frosted
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.rememberFrostPage
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.compose.ui.xgramNoSwipeBack
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveIndex
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveView
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/** Every state of the top bar is this high, so nothing under it moves when it changes. */
private val BAR_HEIGHT = 72.dp

/**
 * XDrive: Saved Messages as a drive, on one page: the search bar, the kinds as chips, then the folders and what is in
 * none of them. A folder is a page of its own ([XDriveFolderPage]), opened and left as every other page. A long press
 * selects an item, and carries it onto a folder as the finger moves.
 */
@Composable
fun XDrivePage() = XDriveScreen(null)

/** One folder of XDrive (the page's data is its id). */
@Composable
fun XDriveFolderPage() = XDriveScreen(LocalXgramHost.current.data)

@Composable
private fun XDriveScreen(folderId: String?) {
  val host = LocalXgramHost.current
  val scope = rememberCoroutineScope()
  val state = remember(host.tdlib, folderId) { XDriveState(host.tdlib, host, scope, folderId) }
  DisposableEffect(state) {
    val listener = XDriveIndex.Listener { state.indexChanged() }
    state.index.addListener(listener)
    // What it knows already shows with the first frame; the rest comes through the listener
    if (state.index.isLoaded) state.indexChanged() else state.index.load(null)
    state.transfers.refresh()
    onDispose {
      state.index.removeListener(listener)
      state.dispose()
    }
  }
  if (folderId != null) {
    // Its folder is gone: the page closes (once it is on top, if something is open over it)
    LaunchedEffect(state.gone, host.version) { if (state.gone && host.controller.isFocused) host.back() }
  } else {
    val notice = XDriveNotice.pending
    LaunchedEffect(notice) {
      if (notice != null && notice.tdlib === state.tdlib) {
        XDriveNotice.pending = null
        state.undoable(notice.text, notice.undo)
      }
    }
  }

  // Back: the menu, the selection, the search; then the page
  val backAction = state.backAction()
  val currentBack by rememberUpdatedState(backAction)
  val inPage = backAction != null
  DisposableEffect(inPage) {
    if (inPage) {
      host.setBackConsumer { currentBack?.invoke() }
      host.noSwipeBack(state, NO_SWIPE_ANYWHERE)
    }
    onDispose {
      host.setBackConsumer(null)
      host.noSwipeBack(state, null)
    }
  }

  val motion = MaterialTheme.motionScheme
  val cs = MaterialTheme.colorScheme
  val classic = isClassic
  val keyboard = LocalSoftwareKeyboardController.current
  val hidesKeyboard = remember(state, keyboard) {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (state.searching && source == NestedScrollSource.UserInput && available.y != 0f) keyboard?.hide()
        return Offset.Zero
      }
    }
  }
  // The system's bar, not the keyboard: the button and the toolbar stay where they are as it comes and goes
  val bottomInset = with(LocalDensity.current) { host.navigationInset.toDp() }

  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    // Photos and files pasted into the message box, from the keyboard too, or dropped on the page from another app
    val receiver = remember(state) {
      Modifier.contentReceiver { content ->
        val uris = ArrayList<android.net.Uri>()
        val rest = content.consume { item ->
          val isFile = XDriveActions.isFile(item)
          if (isFile) uris.add(item.uri)
          isFile
        }
        if (uris.isNotEmpty()) state.receive(uris, content.clipMetadata.clipDescription, content)
        rest // words go into the message box as usual
      }
    }
    val frost = rememberFrostPage() // Frosted bars: what floats over the list lets it shine through
    Box(Modifier.fillMaxSize().then(receiver).onPlaced { state.root = it }) {
      Column(Modifier.fillMaxSize()) {
        TopBar(state, Modifier.onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) })
        if (folderId == null && !classic) KindChips(state)
        XDriveList(state, Modifier.weight(1f).fillMaxWidth().nestedScroll(hidesKeyboard).frostSource(frost, cs.surfaceContainer))
      }

      // The message box, as a chat's: a note is written and saved right here
      val composing = !state.selecting && !state.searching && !state.gone
      // With the cursor in it, it and its button go up with the keyboard. Read as they are laid out, so they are above it in
      // the frame it comes in (XgramComposeRoot.layOutNow), and they come down with it, not before it
      LaunchedEffect(state.writing) {
        if (state.writing) {
          state.boxUp = true
        } else {
          withTimeoutOrNull(700) { snapshotFlow { host.bottomInset <= host.navigationInset }.first { it } }
          state.boxUp = false
        }
      }
      // The classic message box is as wide as the page: the button stands on it
      val boxHeight = state.boxHeight
      val boxRoom = { if (composing && (state.writing || state.boxUp)) host.bottomInset else host.navigationInset }
      AnimatedVisibility(
        visible = composing,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.defaultEffectsSpec()) { it } + fadeOut(motion.defaultEffectsSpec())
      ) {
        if (classic) ClassicNoteBox(state, boxRoom) { boxHeight.intValue = it } else NoteBox(state, boxRoom, frost)
      }

      // New: a note, photos and videos, files, a folder (into the folder shown); a scrim under it while open
      AnimatedVisibility(state.fabOpen && !classic, enter = fadeIn(motion.defaultEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
        Box(Modifier.fillMaxSize().background(cs.scrim.copy(alpha = .32f)).plainClick { state.fabOpen = false })
      }
      if (classic) ClassicNewMenu(
        state,
        Modifier.align(Alignment.BottomEnd).bottomRoom { boxHeight.intValue }.padding(16.dp).animateFloatingActionButton(visible = composing, alignment = Alignment.BottomEnd)
      ) else NewMenu(
        state,
        Modifier.align(Alignment.BottomEnd).bottomRoom(boxRoom).animateFloatingActionButton(visible = composing, alignment = Alignment.BottomEnd)
      )

      // The selection's toolbar, once the finger is up: a drag that goes on brings the folders instead
      AnimatedVisibility(
        visible = state.selecting && !state.drag.active,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (classic) 0.dp else 16.dp + bottomInset),
        enter = slideInVertically(motion.defaultSpatialSpec()) { it * 2 } + fadeIn(motion.defaultEffectsSpec()),
        exit = slideOutVertically(motion.defaultEffectsSpec()) { it * 2 } + fadeOut(motion.defaultEffectsSpec())
      ) {
        SelectionToolbar(state, frost, bottomInset)
      }

      // Above the button or the toolbar, whichever is there
      SnackbarHost(state.snackbar, Modifier.align(Alignment.BottomCenter).bottomRoom { if (classic && composing) boxHeight.intValue else boxRoom() }.padding(bottom = if (classic && !composing) 64.dp else 88.dp))

      // While dragging: the folders to drop on, and the items under the finger
      AnimatedVisibility(
        visible = state.drag.moved,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(motion.defaultSpatialSpec()) { it },
        exit = slideOutVertically(motion.defaultEffectsSpec()) { it }
      ) {
        DropDock(state, bottomInset, frost)
      }
      DragGhost(state)

      val picking = state.iconPicker?.let { state.index.findFolder(it) }
      if (picking != null) {
        IconSheet(state, picking)
      }
    }
  }
}

private enum class Bar { MAIN, SEARCH, SELECT }

/** The top: back and the search bar (a folder: its name, and search as a button), or the selection. */
@Composable
private fun TopBar(state: XDriveState, modifier: Modifier) {
  val motion = MaterialTheme.motionScheme
  val top = with(LocalDensity.current) { state.host.topInset.toDp() }
  val classic = isClassic
  val bar = when {
    state.selecting -> Bar.SELECT
    state.searching && (classic || state.folderId != null) -> Bar.SEARCH
    else -> Bar.MAIN
  }
  BarSurface { Column(modifier.fillMaxWidth()) { AnimatedContent(
    targetState = bar,
    modifier = Modifier.fillMaxWidth().padding(top = top).height(barHeight(BAR_HEIGHT)),
    transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
    label = "xdriveTopBar"
  ) { shown ->
    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      when {
        shown == Bar.SELECT -> SelectionBar(state)
        shown == Bar.MAIN && state.folderId != null -> FolderBar(state, state.folderId)
        shown == Bar.MAIN && classic -> ClassicMainBar(state)
        else -> SearchBar(state)
      }
    }
  }
    if (classic && state.folderId == null) ClassicTabs(state)
  } }
}

/** XDrive's top in the classic design: its name, search as a button, the menu. */
@Composable
private fun ClassicMainBar(state: XDriveState) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    if (state.host.canGoBack) BackButton { state.host.back() }
    ClassicBarTitle(str(R.string.XgramXDrive), null, Modifier.weight(1f))
    IconButton(onClick = { state.openSearch() }) { Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = str(R.string.XgramXDriveSearch)) }
    MainMenu(state)
  }
}

/** The kinds in the classic design: tabs in the bar, as Telegram X's own; the first one is the folders and the rest. */
@Composable
private fun ClassicTabs(state: XDriveState) {
  val classic = LocalClassic.current ?: return
  val motion = MaterialTheme.motionScheme
  Row(Modifier.fillMaxWidth().xgramNoSwipeBack().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp).selectableGroup()) {
    XDriveView.entries.forEach { view ->
      val picked = state.kind == view
      val color by animateColorAsState(if (picked) classic.tabText else classic.tabTextInactive, motion.defaultEffectsSpec(), label = "tabText")
      val line by animateFloatAsState(if (picked) 1f else 0f, motion.defaultEffectsSpec(), label = "tabLine")
      Box(
        Modifier.height(48.dp).selectable(selected = picked, role = Role.Tab) { if (!picked) state.pickKind(view) }
          .drawBehind {
            val height = 2.dp.toPx()
            val side = 12.dp.toPx()
            drawRect(classic.tab, Offset(side, size.height - height), Size(size.width - side * 2f, height), alpha = line)
          }
          .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(str(view.title).uppercase(Lang.locale()), style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
      }
    }
  }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
  IconButton(onClick = onClick) { BackArrow(str(R.string.XgramXDriveBack)) }
}

/** The search bar, where the search is typed as well: it doesn't move or change its size when tapped. */
@Composable
private fun SearchBar(state: XDriveState) {
  val host = state.host
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val keyboard = LocalSoftwareKeyboardController.current
  val focus = remember { FocusRequester() }
  val searching = state.searching
  val classic = isClassic
  if (searching || host.canGoBack) {
    BackButton { if (searching) state.closeSearch() else host.back() }
  } else {
    Spacer(Modifier.width(12.dp))
  }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(
      Modifier.weight(1f).height(56.dp).background(cs.surfaceContainerHigh, CircleShape)
        .then(if (searching) Modifier else Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = str(R.string.XgramXDriveSearch)) { state.openSearch() })
        .padding(start = if (classic) 4.dp else 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (!classic) Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = null, tint = cs.onSurfaceVariant)
      Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (!searching || state.query.isEmpty()) {
          val folder = state.folderId?.let { state.folder(it) }?.name
          Text(
            if (folder != null) str(R.string.XgramXDriveSearchIn, folder) else str(R.string.XgramXDriveSearch),
            style = type.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
          )
        }
        if (searching) {
          BasicTextField(
            value = state.query,
            onValueChange = { state.query = it },
            singleLine = true,
            textStyle = type.bodyLarge.copy(color = cs.onSurface),
            cursorBrush = SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
          )
          LaunchedEffect(Unit) {
            // Not when it comes back from a selection made in its results
            if (state.query.isEmpty()) {
              focus.requestFocus()
              keyboard?.show()
            }
          }
        }
      }
      if (searching && state.query.isNotEmpty()) {
        IconButton(onClick = { state.query = "" }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.Clear), tint = cs.onSurfaceVariant) }
      }
    }
    if (state.folderId == null && !classic) MainMenu(state) else if (!classic) Spacer(Modifier.width(12.dp))
  }
}

/** XDrive's menu: sort it into folders, what was saved from each chat, see it as the chat it is, its settings. */
@Composable
private fun MainMenu(state: XDriveState) {
  val host = state.host
  var menu by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { menu = true }) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveMore)) }
    DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2), containerColor = menuContainerColor) {
        DropdownMenuItem(
          onClick = {
            menu = false
            host.openPage(XgramPage.XDRIVE_ORGANIZE)
          },
          text = { Text(str(R.string.XgramXDriveOrganize)) },
          shape = MenuDefaults.itemShape(0, 3).shape,
          leadingIcon = { Icon(tgxIcon(R.drawable.baseline_auto_awesome_24), null) }
        )
        DropdownMenuItem(
          onClick = {
            menu = false
            host.open(XgramSavedTopics.page(host.activity, host.tdlib))
          },
          text = { Text(str(R.string.XgramXDriveFromChats)) },
          shape = MenuDefaults.itemShape(1, 3).shape,
          leadingIcon = { Icon(tgxIcon(R.drawable.baseline_forum_24), null) }
        )
        DropdownMenuItem(
          onClick = {
            menu = false
            XDriveActions.showInChat(host.controller, 0)
          },
          text = { Text(str(R.string.XgramXDriveOpenChat)) },
          shape = MenuDefaults.itemShape(2, 3).shape,
          leadingIcon = { Icon(tgxIcon(R.drawable.baseline_chat_bubble_24), null) }
        )
      }
      MenuGroupGap()
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2), containerColor = menuContainerColor) {
        DropdownMenuItem(
          onClick = {
            menu = false
            host.open(XgramSettingsPages.open(host.activity, host.tdlib, XgramSettingsController.SECTION_XDRIVE))
          },
          text = { Text(str(R.string.XgramXDriveSettings)) },
          shape = MenuDefaults.itemShape(0, 1).shape,
          leadingIcon = { Icon(tgxIcon(R.drawable.baseline_settings_24), null) }
        )
      }
    }
  }
}

/** A folder's top: back, its name, how many are in it and their size, search, its options. */
@Composable
private fun FolderBar(state: XDriveState, id: String) {
  val cs = MaterialTheme.colorScheme
  // Deleted, it closes showing what it was
  var last by remember { mutableStateOf<XDriveFolderItem?>(null) }
  val found = state.folder(id)
  if (found != null && found != last) last = found
  val folder = found ?: last
  var menu by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    BackButton { state.host.back() }
    if (isClassic) ClassicBarTitle(folder?.name ?: "", folder?.let { itemsAndSize(it.count, it.size) }, Modifier.weight(1f))
    else Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
      Text(folder?.name ?: "", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
      if (folder != null) {
        Text(itemsAndSize(folder.count, folder.size), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    IconButton(onClick = { state.openSearch() }) {
      Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = str(R.string.XgramXDriveSearchIn, folder?.name ?: ""))
    }
    if (folder != null) {
      Box {
        IconButton(onClick = { menu = true }, enabled = !state.gone) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveFolderMenu, folder.name)) }
        FolderMenu(state, folder, menu && !state.gone) { menu = false }
      }
    }
  }
}

/** The top while selecting: clear, how many (announced as it changes), select all. */
@Composable
private fun SelectionBar(state: XDriveState) {
  // The count stays as it was while the bar fades away
  var count by remember { mutableStateOf(state.selected.size) }
  val now = state.selected.size
  if (now > 0 && now != count) count = now
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = { state.clearSelection() }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.XgramXDriveClearSelection)) }
    if (isClassic) ClassicBarTitle(str(R.string.XgramXDriveSelected, count), null, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
    else Text(
      str(R.string.XgramXDriveSelected, count), style = MaterialTheme.typography.titleLarge, maxLines = 1,
      modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }
    )
    IconButton(onClick = { state.selectAll() }) { Icon(tgxIcon(R.drawable.baseline_done_all_24), contentDescription = str(R.string.XgramXDriveSelectAll)) }
  }
}

/** The kinds: one picked shows all of XDrive's, in folders or not; picked again, or none: the folders and the rest. */
@Composable
private fun KindChips(state: XDriveState) {
  Row(
    Modifier.fillMaxWidth().xgramNoSwipeBack().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    XDriveView.entries.forEach { view ->
      if (view != XDriveView.ALL) {
        val picked = state.kind == view
        FilterChip(
          selected = picked,
          onClick = { state.pickKind(view) },
          label = { Text(str(view.title), maxLines = 1) },
          leadingIcon = if (picked) {
            { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
          } else {
            null
          }
        )
      }
    }
  }
}

/** As padding at the bottom, [px] read while it is laid out: a change is there in the same frame, without composing anything. */
private fun Modifier.bottomRoom(px: () -> Int): Modifier = layout { measurable, constraints ->
  val room = px().coerceAtLeast(0)
  val placeable = measurable.measure(constraints.offset(vertical = -room))
  layout(placeable.width, constraints.constrainHeight(placeable.height + room)) { placeable.place(0, 0) }
}

/**
 * The message box at the bottom of XDrive and its folders, next to +: what is typed becomes a note, saved with the button
 * that comes in at its end ([XDriveState.sendNote]). The list fades out under it.
 */
@Composable
private fun NoteBox(state: XDriveState, bottomRoom: () -> Int, frost: FrostPage?) {
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val motion = MaterialTheme.motionScheme
  val folder = state.folderId?.let { state.folder(it) }?.name
  val hint = if (folder != null) str(R.string.XgramXDriveWriteIn, folder) else str(R.string.XgramXDriveWrite)
  DisposableEffect(state) { onDispose { state.writing = false } }
  LaunchedEffect(state) { snapshotFlow { state.note.text.toString() }.collect { XDriveDrafts.put(state.tdlib, state.folderId, it) } }
  Box(
    // Solid from the box's top (24dp down), whatever its height: what is under it showed beside it, next to the button. With
    // Frosted bars the list goes on under the box, as a chat does, and only fades a little towards the edge
    Modifier.fillMaxWidth().background(
      if (frost != null) Brush.verticalGradient(listOf(cs.surfaceContainer.copy(alpha = 0f), cs.surfaceContainer.copy(alpha = .7f)))
      else Brush.verticalGradient(listOf(cs.surfaceContainer.copy(alpha = 0f), cs.surfaceContainer), startY = 0f, endY = with(LocalDensity.current) { 24.dp.toPx() })
    )
      .bottomRoom(bottomRoom)
      .padding(start = 16.dp, end = 80.dp, top = 24.dp, bottom = 16.dp)
  ) {
    Row(Modifier.fillMaxWidth().frosted(frost, RoundedCornerShape(28.dp), cs.surfaceContainerHighest).heightIn(min = 56.dp), verticalAlignment = Alignment.Bottom) {
      BasicTextField(
        state = state.note,
        textStyle = type.bodyLarge.copy(color = cs.onSurface),
        cursorBrush = SolidColor(cs.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
        modifier = Modifier.weight(1f).xgramNoSwipeBack().onFocusChanged {
          state.writing = it.isFocused
          if (it.isFocused) state.fabOpen = false
        },
        decorator = { field ->
          Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (state.note.text.isEmpty()) Text(hint, style = type.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            field()
          }
        }
      )
      AnimatedVisibility(
        state.note.text.isNotBlank(),
        enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.fastSpatialSpec()),
        exit = scaleOut(motion.fastEffectsSpec()) + fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastEffectsSpec())
      ) {
        FilledIconButton(onClick = { state.sendNote() }, modifier = Modifier.padding(end = 6.dp, bottom = 6.dp).size(44.dp)) {
          Icon(tgxIcon(R.drawable.baseline_send_24), contentDescription = str(R.string.XgramXDriveSend), modifier = Modifier.size(22.dp))
        }
      }
    }
  }
}

/** The message box in the classic design: as wide as the page, on a line, as the one of Telegram X's chats. */
@Composable
private fun ClassicNoteBox(state: XDriveState, bottomRoom: () -> Int, onHeight: (Int) -> Unit) {
  val classic = LocalClassic.current ?: return
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val motion = MaterialTheme.motionScheme
  val folder = state.folderId?.let { state.folder(it) }?.name
  val hint = if (folder != null) str(R.string.XgramXDriveWriteIn, folder) else str(R.string.XgramXDriveWrite)
  DisposableEffect(state) { onDispose { state.writing = false } }
  LaunchedEffect(state) { snapshotFlow { state.note.text.toString() }.collect { XDriveDrafts.put(state.tdlib, state.folderId, it) } }
  Row(
    Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }.background(cs.surfaceBright)
      .drawBehind { drawRect(cs.outlineVariant, size = Size(size.width, 1f)) }
      .plainClick { } // a tap beside the words is not for a row under it
      .bottomRoom(bottomRoom),
    verticalAlignment = Alignment.Bottom
  ) {
    BasicTextField(
      state = state.note,
      textStyle = type.bodyLarge.copy(color = cs.onSurface),
      cursorBrush = SolidColor(cs.primary),
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
      modifier = Modifier.weight(1f).xgramNoSwipeBack().onFocusChanged {
        state.writing = it.isFocused
        if (it.isFocused) state.fabOpen = false
      },
      decorator = { field ->
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), contentAlignment = Alignment.CenterStart) {
          if (state.note.text.isEmpty()) Text(hint, style = type.bodyLarge, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
          field()
        }
      }
    )
    AnimatedVisibility(state.note.text.isNotBlank(), enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
      IconButton(onClick = { state.sendNote() }) { Icon(tgxIcon(R.drawable.baseline_send_24), contentDescription = str(R.string.XgramXDriveSend), tint = classic.send) }
    }
  }
}

/** The round button in the classic design; what it adds is a menu over it. */
@Composable
private fun ClassicNewMenu(state: XDriveState, modifier: Modifier) {
  val classic = LocalClassic.current ?: return
  val focus = LocalFocusManager.current
  Box(modifier) {
    FloatingActionButton(
      onClick = {
        focus.clearFocus()
        state.fabOpen = true
      },
      shape = CircleShape, containerColor = classic.button, contentColor = classic.buttonIcon
    ) { Icon(tgxIcon(R.drawable.baseline_add_24), contentDescription = str(R.string.XgramXDriveNew)) }
    DropdownMenuPopup(expanded = state.fabOpen, onDismissRequest = { state.fabOpen = false }) {
      val choices = newChoices(state)
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1), containerColor = menuContainerColor) {
        choices.forEachIndexed { i, (icon, title, add) ->
          DropdownMenuItem(
            onClick = {
              state.fabOpen = false
              add()
            },
            text = { Text(str(title)) },
            shape = MenuDefaults.itemShape(i, choices.size).shape,
            leadingIcon = { Icon(tgxIcon(icon), null) }
          )
        }
      }
    }
  }
}

/** What + offers, as it is when it opens: what was copied, a note, photos and videos, files, a folder (not inside one). */
@Composable
private fun newChoices(state: XDriveState): List<Triple<Int, Int, () -> Unit>> = remember(state) {
  val host = state.host
  val folderId = state.folderId
  val list = ArrayList<Triple<Int, Int, () -> Unit>>()
  XDriveActions.clip(host)?.let { list.add(Triple(R.drawable.baseline_content_copy_24, it.title) { state.paste() }) }
  list.add(Triple(R.drawable.baseline_format_text_24, R.string.XgramXDriveNewNote) { XDriveActions.newNote(host, folderId) })
  list.add(Triple(R.drawable.baseline_image_24, R.string.XgramXDriveUploadMedia) { XDriveActions.upload(host, true, folderId) })
  list.add(Triple(R.drawable.baseline_insert_drive_file_24, R.string.XgramXDriveUploadFiles) { XDriveActions.upload(host, false, folderId) })
  if (folderId == null) list.add(Triple(R.drawable.baseline_create_new_folder_24, R.string.XgramXDriveNewFolder) { XDriveActions.newFolder(host) })
  list
}

/** Expressive's FAB menu: the + turns into ×, the choices rise above it. */
@Composable
private fun NewMenu(state: XDriveState, modifier: Modifier) {
  val host = state.host
  val focus = LocalFocusManager.current
  val folderId = state.folderId
  FloatingActionButtonMenu(
    expanded = state.fabOpen,
    modifier = modifier,
    button = {
      ToggleFloatingActionButton(checked = state.fabOpen, onCheckedChange = {
        if (it) focus.clearFocus() // the keyboard makes room for the choices
        state.fabOpen = it
      }) {
        val progress = checkedProgress
        Icon(
          tgxIcon(if (progress > 0.5f) R.drawable.baseline_close_24 else R.drawable.baseline_add_24),
          contentDescription = str(if (state.fabOpen) R.string.XgramXDriveCloseMenu else R.string.XgramXDriveNew),
          modifier = Modifier.animateIcon({ checkedProgress })
        )
      }
    }
  ) {
    // What was copied, named by what it is: one tap and it is here
    val clip = remember(state.fabOpen) { if (state.fabOpen) XDriveActions.clip(host) else null }
    var shownClip by remember { mutableStateOf(clip) } // it stays while the menu closes
    if (state.fabOpen) shownClip = clip
    shownClip?.let {
      FloatingActionButtonMenuItem(
        onClick = {
          state.fabOpen = false
          state.paste()
        },
        icon = { Icon(tgxIcon(R.drawable.baseline_content_copy_24), contentDescription = null) },
        text = { Text(str(it.title)) }
      )
    }
    FloatingActionButtonMenuItem(
      onClick = {
        state.fabOpen = false
        XDriveActions.newNote(host, folderId)
      },
      icon = { Icon(tgxIcon(R.drawable.baseline_format_text_24), contentDescription = null) },
      text = { Text(str(R.string.XgramXDriveNewNote)) }
    )
    FloatingActionButtonMenuItem(
      onClick = {
        state.fabOpen = false
        XDriveActions.upload(host, true, folderId)
      },
      icon = { Icon(tgxIcon(R.drawable.baseline_image_24), contentDescription = null) },
      text = { Text(str(R.string.XgramXDriveUploadMedia)) }
    )
    FloatingActionButtonMenuItem(
      onClick = {
        state.fabOpen = false
        XDriveActions.upload(host, false, folderId)
      },
      icon = { Icon(tgxIcon(R.drawable.baseline_insert_drive_file_24), contentDescription = null) },
      text = { Text(str(R.string.XgramXDriveUploadFiles)) }
    )
    if (folderId == null) {
      FloatingActionButtonMenuItem(
        onClick = {
          state.fabOpen = false
          XDriveActions.newFolder(host)
        },
        icon = { Icon(tgxIcon(R.drawable.baseline_create_new_folder_24), contentDescription = null) },
        text = { Text(str(R.string.XgramXDriveNewFolder)) }
      )
    }
  }
}

/**
 * What a selection can do: into a folder (with Undo), copy its words, onto the phone, share, delete; the rest (out of its
 * folder, show in the chat) by name in its menu.
 */
@Composable
private fun SelectionToolbar(state: XDriveState, frost: FrostPage?, bottomInset: Dp) {
  val host = state.host
  val controller = host.controller
  // As it was while the toolbar slides away
  var list by remember { mutableStateOf(state.selected.values.sortedByDescending { it.id }) }
  val now = state.selected.values.sortedByDescending { it.id }
  if (now.isNotEmpty() && now != list) list = now
  val inFolder = remember(list, state.indexVersion) { list.any { state.index.folderOf(it.id) != null } }
  val hasWords = remember(list) { list.any { XDriveItems.wordsOf(it) != null } }
  val hasFiles = remember(list) { list.any { XDriveActions.canSaveToPhone(it) } }
  var menu by remember { mutableStateOf(false) }
  val actions: @Composable RowScope.() -> Unit = {
    IconButton(onClick = { state.chooseFolderFor(list) }) {
      Icon(tgxIcon(R.drawable.baseline_folder_24), contentDescription = str(R.string.XgramXDriveMoveTo))
    }
    // These two come and go with the selection: the toolbar widens and narrows with them
    AnimatedVisibility(hasWords || hasFiles) {
      IconButton(onClick = {
        XDriveActions.copy(host, list)
        state.clearSelection()
      }) {
        Icon(tgxIcon(R.drawable.baseline_content_copy_24), contentDescription = str(R.string.Copy))
      }
    }
    AnimatedVisibility(hasFiles) {
      IconButton(onClick = {
        XDriveActions.saveToPhone(host, list)
        state.clearSelection()
      }) {
        Icon(tgxIcon(R.drawable.baseline_file_download_24), contentDescription = str(R.string.XgramXDriveSaveToPhone))
      }
    }
    IconButton(onClick = {
      XDriveActions.share(controller, list)
      state.clearSelection()
    }) {
      Icon(tgxIcon(R.drawable.baseline_forward_24), contentDescription = str(R.string.Share))
    }
    IconButton(onClick = { XDriveActions.delete(host, list) { state.clearSelection() } }) {
      Icon(tgxIcon(R.drawable.baseline_delete_24), contentDescription = str(R.string.Delete))
    }
    AnimatedVisibility(inFolder || list.size == 1) {
      Box {
        IconButton(onClick = { menu = true }) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveMore)) }
        DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
          val file = list.singleOrNull()?.takeIf { it.content is TdApi.MessageDocument }
          val count = (if (inFolder) 1 else 0) + (if (file != null) 1 else 0) + (if (list.size == 1) 1 else 0)
          DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1), containerColor = menuContainerColor) {
            if (inFolder) {
              DropdownMenuItem(
                onClick = {
                  menu = false
                  state.move(list, null)
                },
                text = { Text(str(R.string.XgramXDriveRemoveFromFolder)) },
                shape = MenuDefaults.itemShape(0, count).shape,
                leadingIcon = { Icon(tgxIcon(R.drawable.baseline_archive_24), null) }
              )
            }
            if (file != null) {
              // A tap opens songs, photos and videos in XGram; this is the way to another app
              DropdownMenuItem(
                onClick = {
                  menu = false
                  state.clearSelection()
                  XDriveActions.openInApp(host, file)
                },
                text = { Text(str(R.string.OpenInExternalApp)) },
                shape = MenuDefaults.itemShape(if (inFolder) 1 else 0, count).shape,
                leadingIcon = { Icon(tgxIcon(R.drawable.baseline_open_in_browser_24), null) }
              )
            }
            if (list.size == 1) {
              DropdownMenuItem(
                onClick = {
                  menu = false
                  val id = list[0].id
                  state.clearSelection()
                  XDriveActions.showInChat(controller, id)
                },
                text = { Text(str(R.string.XgramXDriveShowInChat)) },
                shape = MenuDefaults.itemShape(count - 1, count).shape,
                leadingIcon = { Icon(tgxIcon(R.drawable.baseline_chat_bubble_24), null) }
              )
            }
          }
        }
      }
    }
  }
  if (isClassic) {
    // From edge to edge at the bottom, where the message box was
    val line = MaterialTheme.colorScheme.outlineVariant
    CompositionLocalProvider(LocalContentColor provides (LocalClassic.current?.icon ?: LocalContentColor.current)) {
      Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceBright).drawBehind { drawRect(line, size = Size(size.width, 1f)) }
          .plainClick { }.padding(bottom = bottomInset).height(56.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically, content = actions
      )
    }
    return
  }
  val colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
  HorizontalFloatingToolbar(
    expanded = true,
    colors = if (frost != null) FloatingToolbarDefaults.vibrantFloatingToolbarColors(toolbarContainerColor = Color.Transparent) else colors,
    expandedShadowElevation = if (frost != null) 0.dp else FloatingToolbarDefaults.ContainerExpandedElevation,
    modifier = if (frost != null) Modifier.frosted(frost, CircleShape, MaterialTheme.colorScheme.primaryContainer) else Modifier,
    content = actions
  )
}
