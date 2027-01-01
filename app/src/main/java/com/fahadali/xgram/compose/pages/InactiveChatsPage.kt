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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.appearance.XgramR6B5Pages
import com.fahadali.xgram.chats.XgramInactiveChats
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.MaxPageWidth
import com.fahadali.xgram.compose.ui.rememberPageSettled
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.compose.ui.xgramNoSwipeBack
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.telegram.TdlibUi

private class InactiveChatsState(val host: XgramComposeHost) : XgramInactiveChats.Listener {
  val tdlib: Tdlib = host.tdlib

  /** Null until Telegram has sent the whole chat list. */
  var chats by mutableStateOf<List<XgramInactiveChats.Item>?>(null)
    private set
  private val ticked = mutableStateMapOf<Long, Boolean>()

  var searching by mutableStateOf(false)
  var query by mutableStateOf("")
  /** The chip: only channels, only groups, or both. */
  var channels by mutableStateOf<Boolean?>(null)

  /** "Leaving: 3 of 12", or null. */
  var leaving by mutableStateOf(XgramInactiveChats.leaving(tdlib)?.text())
    private set
  var stopping by mutableStateOf(false)
    private set

  val count: Int
    get() = ticked.size
  val selecting: Boolean
    get() = ticked.isNotEmpty()

  /** Only one kind: no chips. */
  val hasBoth: Boolean by derivedStateOf { chats?.let { list -> list.any { it.isChannel } && list.any { !it.isChannel } } == true }

  val shown: List<XgramInactiveChats.Item> by derivedStateOf {
    val words = if (searching) query.trim() else ""
    val only = channels.takeIf { hasBoth }
    chats.orEmpty().filter { (only == null || it.isChannel == only) && it.matches(tdlib, words) }
  }

  fun load(isOpen: () -> Boolean) {
    XgramInactiveChats.load(tdlib) { found ->
      if (isOpen()) {
        chats = found
        val ids = found.mapTo(HashSet()) { it.chatId }
        ticked.keys.toList().forEach { if (it !in ids) ticked.remove(it) }
      }
    }
  }

  fun isTicked(chatId: Long): Boolean = ticked.containsKey(chatId)

  fun toggle(chatId: Long) {
    if (leaving != null) return
    if (ticked.remove(chatId) == null) ticked[chatId] = true
  }

  fun tickAll(chatIds: List<Long>, isOn: Boolean) {
    if (leaving != null) return
    chatIds.forEach { if (isOn) ticked[it] = true else ticked.remove(it) }
  }

  fun clear() {
    if (leaving == null) ticked.clear()
  }

  fun open(chatId: Long) = tdlib.ui().openChat(host.controller, chatId, TdlibUi.ChatOpenParameters().keepStack())

  fun leave() {
    // In the order of the list
    val ids = chats.orEmpty().map { it.chatId }.filter { isTicked(it) }
    if (ids.isEmpty()) return
    // Everything that is ticked is in sight behind the question
    channels = null
    closeSearch()
    host.confirm(
      ConfirmSpec(
        title = XgramInactiveChats.questionTitle(tdlib, ids), text = XgramInactiveChats.question(tdlib, ids),
        confirm = Lang.getString(R.string.LeaveDoneGroup), destructive = true
      ) { XgramInactiveChats.leave(tdlib, ids) }
    )
  }

  override fun onLeavingChanged(tdlib: Tdlib, goneChatId: Long) {
    if (tdlib !== this.tdlib) return
    if (goneChatId != 0L) {
      ticked.remove(goneChatId)
      chats = chats?.filter { it.chatId != goneChatId }
    }
    val job = XgramInactiveChats.leaving(tdlib)
    leaving = job?.text()
    stopping = job?.isStopping == true
  }

  fun closeSearch() {
    searching = false
    query = ""
  }
}

/**
 * Chat list › Inactive chats: groups and channels nobody has written in for long, the longest silent first. A tap opens one, its
 * box ticks it (and so does a tap once one is ticked, or a long press); the toolbar at the bottom leaves all ticked ones.
 * Classic: XgramInactiveChatsController.
 */
@Composable
fun InactiveChatsPage() {
  val host = LocalXgramHost.current
  val state = remember(host.tdlib) { InactiveChatsState(host) }
  val open = remember(state) { booleanArrayOf(true) }
  DisposableEffect(state) {
    XgramInactiveChats.addListener(state)
    state.onLeavingChanged(state.tdlib, 0)
    onDispose {
      open[0] = false
      XgramInactiveChats.removeListener(state)
    }
  }
  // Again after a visit to a chat: it may have been left there
  val visit = host.version
  LaunchedEffect(state, visit) { state.load { open[0] } }
  // While chats are being left, back closes the page and it goes on
  val ticking = state.selecting && state.leaving == null
  SearchBack(host, state, state.searching || ticking) { if (state.selecting && state.leaving == null) state.clear() else state.closeSearch() }
  val hidesKeyboard = rememberHidesKeyboard(state.searching)
  val cs = MaterialTheme.colorScheme
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      val total = state.chats?.size ?: 0
      SearchTopBar(
        host, str(R.string.XgramInactive), if (total > 0) Lang.plural(R.string.xChats, total.toLong()) else null, str(R.string.XgramKeySearchChats),
        state.searching, state.query, { state.query = it }, { state.closeSearch() }
      ) {
        if (total > 0) {
          IconButton(onClick = { state.searching = true }) { Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = str(R.string.XgramKeySearchChats)) }
        }
      }
      if (state.hasBoth) InactiveChips(state)
      InactiveList(state, Modifier.weight(1f).fillMaxWidth().nestedScroll(hidesKeyboard))
    }
  }
}

@Composable
private fun InactiveChips(state: InactiveChatsState) {
  Row(
    Modifier.fillMaxWidth().xgramNoSwipeBack().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    listOf(true to R.string.Channels, false to R.string.Groups).forEach { (isChannels, title) ->
      val picked = state.channels == isChannels
      FilterChip(
        selected = picked,
        onClick = { state.channels = if (picked) null else isChannels },
        label = { Text(str(title), maxLines = 1) },
        leadingIcon = if (picked) {
          { Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
          null
        }
      )
    }
  }
}

@Composable
private fun InactiveList(state: InactiveChatsState, modifier: Modifier) {
  val motion = MaterialTheme.motionScheme
  val isSettled = rememberPageSettled()
  val appear = motion.defaultEffectsSpec<Float>().takeIf { isSettled }
  val vanish = motion.fastEffectsSpec<Float>().takeIf { isSettled }
  val move = motion.defaultSpatialSpec<IntOffset>().takeIf { isSettled && !XgramMotion.reduce() }
  val list = rememberLazyListState()
  val shown = state.shown
  // Another chip or other words: from the top, in the same frame
  val filter = state.channels to if (state.searching) state.query.trim() else ""
  val first = remember { arrayOf<Any>(filter) }
  if (first[0] != filter) {
    first[0] = filter
    list.requestScrollToItem(0)
  }
  val bottom = with(LocalDensity.current) { state.host.bottomInset.toDp() }
  BoxWithConstraints(modifier) {
    if (shown.isEmpty()) {
      when {
        state.chats == null -> Waiting(null)
        state.chats.isNullOrEmpty() -> EmptyNote(str(R.string.XgramInactiveEmpty), icon = R.drawable.baseline_history_24)
        else -> EmptyNote(str(R.string.NothingFound), icon = R.drawable.baseline_search_24)
      }
    } else {
      val side = ((maxWidth - MaxPageWidth) / 2 + 16.dp).coerceAtLeast(16.dp)
      val ages = shown.groupBy { it.age } // in the order of the list
      LazyColumn(
        state = list,
        // Under the last row there is room for the toolbar
        contentPadding = PaddingValues(start = side, end = side, top = 4.dp, bottom = bottom + 104.dp),
        modifier = Modifier.fillMaxSize()
      ) {
        item(key = "info", contentType = "info") {
          Text(
            str(R.string.XgramInactiveInfo), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.animateItem(appear, move, vanish).padding(horizontal = 8.dp, vertical = 8.dp)
          )
        }
        ages.forEach { (age, chats) ->
          item(key = "age:$age", contentType = "age") { AgeHeader(state, age, chats, Modifier.animateItem(appear, move, vanish)) }
          items(chats.size, key = { chats[it].chatId }, contentType = { "chat" }) { i ->
            InactiveRow(state, chats[i], first = i == 0, last = i == chats.size - 1, modifier = Modifier.animateItem(appear, move, vanish).padding(bottom = 2.dp))
          }
        }
      }
    }
    AnimatedVisibility(
      visible = state.selecting || state.leaving != null,
      modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 16.dp + bottom),
      enter = slideInVertically(motion.defaultSpatialSpec()) { it * 2 } + fadeIn(motion.defaultEffectsSpec()),
      exit = slideOutVertically(motion.defaultEffectsSpec()) { it * 2 } + fadeOut(motion.defaultEffectsSpec())
    ) {
      LeaveToolbar(state, this@BoxWithConstraints.maxWidth - 48.dp)
    }
  }
}

/** How long nobody has written in the chats below it, and a button that ticks them all, or none. */
@Composable
private fun AgeHeader(state: InactiveChatsState, age: Int, chats: List<XgramInactiveChats.Item>, modifier: Modifier) {
  val isAll = chats.all { state.isTicked(it.chatId) }
  Row(modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(
      str(age), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.weight(1f).semantics { heading() }
    )
    TextButton(onClick = { state.tickAll(chats.map { it.chatId }, !isAll) }, enabled = state.leaving == null) {
      Text(str(if (isAll) R.string.XgramXDriveClearSelection else R.string.XgramXDriveSelectAll), maxLines = 1)
    }
  }
}

@Composable
private fun InactiveRow(state: InactiveChatsState, chat: XgramInactiveChats.Item, first: Boolean, last: Boolean, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val keyboard = LocalSoftwareKeyboardController.current
  val title = state.tdlib.chatTitle(chat.chatId) ?: ""
  val isTicked = state.isTicked(chat.chatId)
  val top = if (first) 20.dp else 4.dp
  val bottom = if (last) 20.dp else 4.dp
  Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(if (isTicked) cs.secondaryContainer else cs.surfaceBright)
      .combinedClickable(
        onClickLabel = if (state.selecting) str(R.string.Select) else null,
        onLongClickLabel = str(R.string.Select),
        onLongClick = { state.toggle(chat.chatId) },
        onClick = {
          if (state.selecting) {
            state.toggle(chat.chatId)
          } else {
            keyboard?.hide()
            state.open(chat.chatId)
          }
        }
      )
      .semantics { selected = isTicked }
      .heightIn(min = 72.dp).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    AndroidView(
      factory = { XgramR6B5Pages.AvatarView(it) }, modifier = Modifier.size(48.dp),
      onReset = { it.setChat(null, 0) }, update = { it.setChat(state.tdlib, chat.chatId) }, onRelease = { it.destroy() }
    )
    Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
      Text(title, style = type.bodyLarge, color = if (isTicked) cs.onSecondaryContainer else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(chat.detail(), style = type.bodyMedium, color = if (isTicked) cs.onSecondaryContainer else cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Checkbox(
      checked = isTicked, onCheckedChange = { state.toggle(chat.chatId) }, enabled = state.leaving == null,
      modifier = Modifier.semantics { contentDescription = title }
    )
  }
}

/** How many are ticked and the button that leaves them; then how far it is, with Stop. [maxWidth]: of what is in it. */
@Composable
private fun LeaveToolbar(state: InactiveChatsState, maxWidth: Dp) {
  val cs = MaterialTheme.colorScheme
  // As it was while the toolbar slides away
  var count by remember { mutableStateOf(state.count) }
  if (state.count > 0 && state.count != count) count = state.count
  var progress by remember { mutableStateOf(state.leaving) }
  if (state.leaving != null && state.leaving != progress) progress = state.leaving
  if (state.leaving == null && state.selecting) progress = null
  HorizontalFloatingToolbar(
    expanded = true, colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(), expandedShadowElevation = FloatingToolbarDefaults.ContainerExpandedElevation
  ) {
    // The buttons get the room they need, the text two lines in what is left
    Row(Modifier.widthIn(max = maxWidth), verticalAlignment = Alignment.CenterVertically) {
      val text = progress
      if (text != null) {
        LoadingIndicator(Modifier.size(40.dp), color = cs.onPrimaryContainer)
      } else {
        IconButton(onClick = { state.clear() }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.XgramXDriveClearSelection)) }
      }
      Text(
        text ?: str(R.string.XgramXDriveSelected, count), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false).padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
      )
      if (text != null) {
        TextButton(onClick = { XgramInactiveChats.stop(state.tdlib) }, enabled = !state.stopping, colors = ButtonDefaults.textButtonColors(contentColor = cs.onPrimaryContainer)) {
          Text(str(R.string.PlayStop), maxLines = 1)
        }
      } else {
        Button(onClick = { state.leave() }, colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)) {
          Text(str(R.string.LeaveDoneGroup), maxLines = 1)
        }
      }
    }
  }
}
