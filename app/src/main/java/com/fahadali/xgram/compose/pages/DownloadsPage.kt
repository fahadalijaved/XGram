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

import android.os.SystemClock
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fahadali.xgram.compose.ui.classicLine
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.SelectableDropdownMenuItem
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import com.fahadali.xgram.compose.ui.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.appearance.XgramR6B5Pages
import com.fahadali.xgram.chats.XgramHiddenChats
import com.fahadali.xgram.chats.XgramMessageActions
import com.fahadali.xgram.compose.ConfirmCheck
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.MaxPageWidth
import com.fahadali.xgram.compose.ui.SlideMenuRows
import com.fahadali.xgram.compose.ui.SwipeState
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.rememberPageSettled
import com.fahadali.xgram.compose.ui.rememberSwipeState
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.swipeAway
import com.fahadali.xgram.compose.ui.swipedRow
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.files.XgramDownloads
import com.fahadali.xgram.files.XgramSentFiles
import com.fahadali.xgram.files.XgramUploads
import com.fahadali.xgram.xdrive.XDrive
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveTransfers
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.DownloadsListUpdateListener
import org.thunderdog.challegram.telegram.FileUpdateListener
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.telegram.TdlibManager
import org.thunderdog.challegram.tool.Strings

/** A file on the list. Its numbers change on the main thread, with TDLib's updates. [isSent]: you sent it, it isn't a download. */
@Stable
private class DownloadItem(entry: TdApi.FileDownload, val isSent: Boolean = false) {
  val fileId: Int = entry.fileId
  val key: String = if (isSent) keyOfSent(entry.message.chatId, entry.message.id) else "f:" + entry.fileId
  val message: TdApi.Message = entry.message
  val addDate: Int = entry.addDate

  /** The message's own file, which the player and the viewer look at too; null for one inside a link's preview, until it is read. */
  var file: TdApi.File? = XDriveItems.fileOf(entry.message)?.takeIf { it.id == entry.fileId }
    private set

  var completeDate by mutableIntStateOf(entry.completeDate)
  var isPaused by mutableStateOf(entry.isPaused)
  var loaded by mutableLongStateOf(0L)
    private set
  var size by mutableLongStateOf(0L)
    private set
  /** All of it is on this phone. */
  var isHere by mutableStateOf(entry.completeDate != 0)
    private set

  init {
    file?.let { read(it) }
  }

  val isFinished: Boolean get() = completeDate != 0 || isHere
  val finishDate: Int get() = if (completeDate != 0) completeDate else addDate
  /** It was finished, and the file was cleared from the phone since. What was sent is in its chat all the same. */
  val isGone: Boolean get() = completeDate != 0 && !isHere && !isSent
  /** Its row offers a menu, there is nothing to pause or to go on with. */
  val hasMenu: Boolean get() = isHere || isSent
  val isRunning: Boolean get() = !isFinished && !isPaused
  val progress: Float get() = if (size > 0L) (loaded.toDouble() / size).toFloat().coerceIn(0f, 1f) else 0f

  /** Returns how much came since the last time. */
  fun read(now: TdApi.File): Long {
    val mine = file
    if (mine == null) {
      file = now
    } else if (mine !== now) {
      mine.local = now.local
      mine.remote = now.remote
      mine.size = now.size
      mine.expectedSize = now.expectedSize
    }
    val before = loaded
    loaded = now.local.downloadedSize
    size = maxOf(now.size, now.expectedSize)
    isHere = TD.isFileLoaded(now)
    return (loaded - before).coerceAtLeast(0L)
  }
}

private fun keyOfSent(chatId: Long, messageId: Long): String = "u:$chatId:$messageId"

private const val DAY_SECONDS = 24 * 60 * 60

/** How long something finished can stay on the page, in days; 0: until it is cleared. */
private val KEEP_DAYS = intArrayOf(1, 7, 30, 0)

/** Bytes a second, evened out; 0 while nothing moves. */
@Stable
private class Speed {
  var value by mutableLongStateOf(0L)
    private set

  /** Runs while something is on its way; [moved]: all bytes so far. */
  suspend fun measure(moved: () -> Long) {
    try {
      var before = moved()
      var at = SystemClock.elapsedRealtime()
      while (true) {
        delay(1000)
        val now = SystemClock.elapsedRealtime()
        val total = moved()
        val last = (total - before) * 1000L / (now - at).coerceAtLeast(1L)
        value = if (value == 0L) last else (value * 6 + last * 4) / 10
        before = total
        at = now
      }
    } finally {
      value = 0L
    }
  }
}

@Stable
private class DownloadsState(val host: XgramComposeHost) : DownloadsListUpdateListener, FileUpdateListener, XgramHiddenChats.Listener, XgramUploads.SentListener {
  val tdlib: Tdlib = host.tdlib
  private val items = mutableStateMapOf<Int, DownloadItem>()
  /** What was sent, by its key. */
  private val sent = mutableStateMapOf<String, DownloadItem>()
  private var isClosed = false

  private var isListLoaded by mutableStateOf(false)
  private var isSentLoaded by mutableStateOf(false)
  val isLoaded: Boolean get() = isListLoaded && isSentLoaded

  /** Something finished leaves the page after this many days, 0: it stays until it is cleared. */
  var keepDays by mutableIntStateOf(XgramSettings.instance().transfersDays())
    private set
  /** Its downloaded file leaves the phone then too, not only the page. */
  var deletesFiles by mutableStateOf(XgramSentFiles.deletesAfterDays(tdlib.id()) > 0)
    private set
  private var now by mutableLongStateOf(time())
  var searching by mutableStateOf(false)
  var query by mutableStateOf("")
  /** Goes up when chats are hidden or shown again. */
  private var hiddenChanges by mutableIntStateOf(0)

  val downSpeed = Speed()
  val upSpeed = Speed()
  /** Bytes that came since the page opened. */
  var received = 0L
    private set

  /** The server's, as the dates of the messages and downloads are. */
  private fun time(): Long = tdlib.currentTimeMillis() / 1000L

  private fun isShown(chatId: Long): Boolean = XgramDownloads.isOnPage(tdlib, chatId)

  /** What you are sending. */
  val sending: XgramUploads = XgramUploads.of(tdlib)
  private val allUploads: List<XgramUploads.Upload> by derivedStateOf {
    hiddenChanges
    host.version // a chat may have got a passcode meanwhile
    sending.items.filter { isShown(it.chatId) }
  }
  val runningUploads: List<XgramUploads.Upload> by derivedStateOf { allUploads.filter { it.error == null } }
  val isAnySending: Boolean by derivedStateOf { runningUploads.isNotEmpty() }

  /** Newest first, without the files of hidden and locked chats: their names say what is in them. */
  private val all: List<DownloadItem> by derivedStateOf {
    hiddenChanges
    host.version
    val since = if (keepDays > 0) now - keepDays * DAY_SECONDS else 0L
    (items.values + sent.values).filter { isShown(it.message.chatId) && (!it.isFinished || it.finishDate >= since) }
      .sortedWith(compareByDescending<DownloadItem> { if (it.isFinished && it.completeDate != 0) it.completeDate else it.addDate }.thenByDescending { it.fileId })
  }
  val isEmpty: Boolean by derivedStateOf { all.isEmpty() && allUploads.isEmpty() }
  val allActive: List<DownloadItem> by derivedStateOf { all.filter { !it.isFinished } }
  val isAnyRunning: Boolean by derivedStateOf { allActive.any { it.isRunning } }

  private val words: String get() = if (searching) query.trim() else ""

  private fun isFound(message: TdApi.Message, words: String): Boolean =
    words.isEmpty() || XDriveItems.shownTitle(message).contains(words, ignoreCase = true) || chatOf(message).contains(words, ignoreCase = true)

  private val shown: List<DownloadItem> by derivedStateOf {
    val words = words
    all.filter { isFound(it.message, words) }
  }
  val uploads: List<XgramUploads.Upload> by derivedStateOf {
    val words = words
    allUploads.filter { isFound(it.message, words) }
  }
  val active: List<DownloadItem> by derivedStateOf { shown.filter { !it.isFinished } }
  val finished: List<DownloadItem> by derivedStateOf { shown.filter { it.isFinished } }

  fun chatOf(message: TdApi.Message): String = tdlib.chatTitle(message.chatId) ?: ""

  fun open() {
    tdlib.listeners().subscribeToDownloadsListUpdates(this)
    XgramHiddenChats.addListener(this)
    sending.addSentListener(this)
    load("")
    sending.loadSent({ if (!isClosed) onSent(it) }) { isSentLoaded = true }
  }

  fun close() {
    isClosed = true
    tdlib.listeners().unsubscribeFromDownloadsListUpdates(this)
    XgramHiddenChats.removeListener(this)
    sending.removeSentListener(this)
    items.keys.toList().forEach { tdlib.listeners().removeFileListener(it, this) }
  }

  /** Asks first when files would leave the phone sooner than now. Until they are cleared nothing leaves by itself. */
  fun keepFor(days: Int) {
    if (days == keepDays) return
    if (deletesFiles && days in 1..<keepDays) askToDelete(days) else keepFor(days, deletesFiles && days > 0)
  }

  fun deleteFilesToo(delete: Boolean) {
    if (delete) askToDelete(keepDays) else keepFor(keepDays, false)
  }

  private fun askToDelete(days: Int) = host.confirm(
    ConfirmSpec(
      title = Lang.getString(R.string.XgramTransfersDelete), text = Lang.getString(R.string.XgramTransfersDeleteAsk, Lang.plural(R.string.xDays, days.toLong())),
      confirm = Lang.getString(R.string.Delete), destructive = true
    ) { keepFor(days, true) }
  )

  private fun keepFor(days: Int, delete: Boolean) {
    XgramSettings.instance().setTransfersDays(days)
    XgramSentFiles.setDeletesAfterDays(tdlib.id(), if (delete) days else 0)
    now = time()
    keepDays = days
    deletesFiles = delete
    XgramDownloads.deleteOldFiles(tdlib)
  }

  /** While the page is open, its finished ones get older too. */
  suspend fun watchTime() {
    while (true) {
      now = time()
      delay(60_000L)
    }
  }

  override fun onSent(message: TdApi.Message) {
    val file = XDriveItems.fileOf(message) ?: return
    val item = DownloadItem(TdApi.FileDownload(file.id, message, message.date, message.date, false), isSent = true)
    sent[item.key] = item
  }

  override fun onSentGone(chatId: Long, messageIds: LongArray) = messageIds.forEach { sent.remove(keyOfSent(chatId, it)) }

  fun closeSearch() {
    searching = false
    query = ""
  }

  private fun post(act: () -> Unit) {
    tdlib.ui().post { if (!isClosed) act() }
  }

  private fun load(offset: String) {
    tdlib.send(TdApi.SearchFileDownloads("", false, false, offset, 100), Tdlib.ResultHandler<TdApi.FoundFileDownloads> { result, _ ->
      post {
        result?.files?.forEach { if (it != null) put(it) }
        val next = result?.nextOffset
        if (next.isNullOrEmpty()) isListLoaded = true else load(next)
      }
    })
  }

  private fun put(entry: TdApi.FileDownload) {
    if (entry.message == null) return
    val item = DownloadItem(entry)
    if (item.isGone) return
    if (items.put(item.fileId, item) == null) tdlib.listeners().addFileListener(item.fileId, this)
    if (item.file == null) {
      tdlib.send(TdApi.GetFile(item.fileId), Tdlib.ResultHandler<TdApi.File> { file, _ ->
        if (file != null) post {
          item.read(file)
          if (item.isGone && items[item.fileId] === item) take(item.fileId)
        }
      })
    }
  }

  private fun take(fileId: Int) {
    if (items.remove(fileId) != null) tdlib.listeners().removeFileListener(fileId, this)
  }

  // Updates (TDLib thread)

  override fun updateFileAddedToDownloads(fileDownload: TdApi.FileDownload, counts: TdApi.DownloadedFileCounts) = post { put(fileDownload) }

  override fun updateFileDownload(fileId: Int, completeDate: Int, isPaused: Boolean, counts: TdApi.DownloadedFileCounts) = post {
    items[fileId]?.let {
      it.completeDate = completeDate
      it.isPaused = isPaused
    }
  }

  override fun updateFileRemovedFromDownloads(fileId: Int, counts: TdApi.DownloadedFileCounts) = post { take(fileId) }

  override fun onUpdateFile(updateFile: TdApi.UpdateFile) {
    val file = updateFile.file
    post {
      items[file.id]?.let {
        received += it.read(file)
        if (it.isGone) take(file.id) // TDLib takes it off its list as well
      }
    }
  }

  override fun onHiddenChatsChanged(accountId: Int, chatIds: LongArray) = post { hiddenChanges++ }

  // What the rows do

  fun pause(item: DownloadItem) {
    val file = item.file ?: return
    item.isPaused = true // at once, the update says the same
    stopInXDrive(item)
    XgramDownloads.pause(tdlib, file)
  }

  /** One that XDrive asked for: it knows then that you stopped it, and shows no error. */
  private fun stopInXDrive(item: DownloadItem) {
    if (item.message.chatId == tdlib.selfChatId()) XDriveTransfers.of(tdlib).stopDownload(item.fileId)
  }

  fun resume(item: DownloadItem) {
    val file = item.file ?: return
    item.isPaused = false
    XgramDownloads.resume(tdlib, file)
  }

  fun toggleAll() {
    val pause = isAnyRunning
    allActive.forEach { if (it.isPaused != pause) if (pause) pause(it) else resume(it) }
  }

  fun tap(item: DownloadItem) {
    when {
      item.isSent && !item.isHere -> showInChat(item)
      item.isRunning -> pause(item)
      !item.isHere -> resume(item)
      item.message.content is TdApi.MessageText -> showInChat(item) // a file in a link's preview
      else -> XDriveActions.open(host, item.message, all.filter { it.isHere }.map { it.message })
    }
  }

  fun showInChat(item: DownloadItem) = XDriveActions.showInChat(host.controller, item.message)

  fun showInChat(upload: XgramUploads.Upload) = XDriveActions.showInChat(host.controller, upload.message)

  /** Its message goes with it, and what you wrote under the file: asked first. */
  fun cancel(upload: XgramUploads.Upload) {
    val isFailed = upload.error != null
    host.confirm(
      ConfirmSpec(
        text = Lang.getString(if (isFailed) R.string.XgramUploadsRemoveAsk else R.string.XgramUploadsStopAsk, XDriveItems.shownTitle(upload.message)),
        confirm = Lang.getString(if (isFailed) R.string.XgramXDriveUploadRemove else R.string.XgramXDriveUploadStop), destructive = true
      ) { if (upload in sending.items) sending.cancel(upload) }
    )
  }

  /** Off the list; the file stays on the phone. */
  fun remove(item: DownloadItem) {
    if (item.isSent) {
      sent.remove(item.key)
      sending.forget(item.message)
      return
    }
    if (!item.isFinished) stopInXDrive(item)
    take(item.fileId) // at once, the update says the same
    XgramDownloads.remove(tdlib, item.fileId, item.file, item.isFinished, false)
  }

  fun removeByKey(key: String) {
    (sent[key] ?: items.values.firstOrNull { it.key == key })?.let { remove(it) }
  }

  fun deleteFromPhone(item: DownloadItem) {
    host.confirm(
      ConfirmSpec(text = Lang.getString(R.string.XgramDownloadsDeleteAsk, XDriveItems.shownTitle(item.message)), confirm = Lang.getString(R.string.Delete), destructive = true) {
        deleteNow(item)
      }
    )
  }

  private fun deleteNow(item: DownloadItem) {
    item.file?.let {
      TdlibManager.instance().player().stopPlaybackIfPlayingAnyOf(arrayOf(it))
      host.activity.closeFilePip(arrayOf(it))
    }
    XgramDownloads.remove(tdlib, item.fileId, item.file, item.isFinished, true)
    take(item.fileId) // at once, the update says the same
  }

  fun clearFinished() {
    // Only what is seen here can leave the phone, not what is older than it stays or from hidden chats
    val delete = if (all.any { it.isHere && !it.isSent }) ConfirmCheck(Lang.getString(R.string.XgramTransfersDelete)) else null
    host.confirm(ConfirmSpec(text = Lang.getString(R.string.XgramTransfersClearAsk), confirm = Lang.getString(R.string.Clear), check = delete) {
      if (delete?.isOn == true) all.filter { it.isHere && !it.isSent }.forEach { deleteNow(it) }
      sent.clear()
      sending.forgetAll()
      XgramDownloads.clearFinished(tdlib)
      // One that was paused here and came another way (its video was watched): for TDLib it isn't finished
      items.values.filter { it.isHere && it.completeDate == 0 }.forEach { remove(it) }
    })
  }

  /** A copy for other apps: the gallery, Music, or Downloads (or the folder picked in Data and storage). */
  fun save(item: DownloadItem) {
    TD.getDownloadedFile(tdlib, item.message)?.let { TD.saveFile(host.activity, it) }
  }
}

/**
 * Uploads and downloads. On top what you are sending, with how far it is and what couldn't be sent (XgramUploads). Below it the files,
 * videos and music you tapped to download, from all chats, then what is finished, sent or downloaded, for as long as you like. A tap
 * pauses, goes on or opens; a swipe takes a finished one off the list. TDLib keeps the downloads (XgramDownloads) and goes on after a
 * restart. One page for both designs.
 */
@Composable
fun DownloadsPage() {
  val host = LocalXgramHost.current
  val state = remember(host.tdlib) { DownloadsState(host) }
  DisposableEffect(state) {
    state.open()
    onDispose { state.close() }
  }
  LaunchedEffect(state, state.isAnyRunning) { if (state.isAnyRunning) state.downSpeed.measure { state.received } }
  LaunchedEffect(state, state.isAnySending) { if (state.isAnySending) state.upSpeed.measure { state.sending.bytes } }
  LaunchedEffect(state) { state.watchTime() }
  SearchBack(host, state, state.searching) { state.closeSearch() }
  val hidesKeyboard = rememberHidesKeyboard(state.searching)
  val cs = MaterialTheme.colorScheme
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      SearchTopBar(
        host, str(R.string.XgramTransfers), null, str(R.string.Search),
        state.searching, state.query, { state.query = it }, { state.closeSearch() }
      ) {
        if (!state.isEmpty) IconButton(onClick = { state.searching = true }) { Icon(tgxIcon(R.drawable.baseline_search_24), contentDescription = str(R.string.Search)) }
        KeepButton(state)
      }
      DownloadsList(state, Modifier.weight(1f).fillMaxWidth().nestedScroll(hidesKeyboard))
    }
  }
}

/** For how long finished ones stay on the page. It is there on an empty page too: nothing finished may be new enough. */
@Composable
private fun KeepButton(state: DownloadsState) {
  var menu by remember { mutableStateOf(false) }
  val label = str(R.string.XgramTransfersKeep)
  Box {
    IconButton(onClick = { menu = true }) { Icon(tgxIcon(R.drawable.baseline_history_24), contentDescription = label) }
    DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
      val groups = if (state.keepDays > 0) 2 else 1
      DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, groups), containerColor = menuContainerColor) {
        Text(
          label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.widthIn(max = 260.dp).padding(horizontal = 16.dp, vertical = 10.dp).semantics { heading() }
        )
        KEEP_DAYS.forEachIndexed { i, days ->
          SelectableDropdownMenuItem(
            selected = state.keepDays == days,
            onClick = {
              menu = false
              state.keepFor(days)
            },
            text = { Text(keepName(days)) }, shapes = MenuDefaults.itemShape(i, KEEP_DAYS.size),
            selectedLeadingIcon = { Icon(tgxIcon(R.drawable.baseline_check_24), null) }
          )
        }
      }
      if (groups > 1) {
        MenuGroupGap()
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, groups), containerColor = menuContainerColor) {
          CheckableDropdownMenuItem(
            checked = state.deletesFiles,
            onCheckedChange = {
              menu = false
              state.deleteFilesToo(it)
            },
            text = { Text(str(R.string.XgramTransfersDelete)) }, shapes = MenuDefaults.itemShape(0, 1),
            leadingIcon = { Icon(tgxIcon(R.drawable.baseline_delete_24), null) },
            checkedLeadingIcon = { Icon(tgxIcon(R.drawable.baseline_check_24), null) }
          )
        }
      }
    }
  }
}

@Composable
private fun keepName(days: Int): String {
  str(R.string.XgramTransfersKeepAll) // a language change draws the number anew as well
  return if (days == 0) str(R.string.XgramTransfersKeepAll) else Lang.plural(R.string.xDays, days.toLong())
}

@Composable
private fun DownloadsList(state: DownloadsState, modifier: Modifier) {
  val motion = MaterialTheme.motionScheme
  val isSettled = rememberPageSettled()
  val fadeIn = motion.defaultEffectsSpec<Float>().takeIf { isSettled }
  val fadeOut = motion.fastEffectsSpec<Float>().takeIf { isSettled }
  val move: FiniteAnimationSpec<IntOffset>? = motion.defaultSpatialSpec<IntOffset>().takeIf { isSettled && !XgramMotion.reduce() }
  val list = rememberLazyListState()
  val swipe = rememberSwipeState(state.host) { state.removeByKey(it) }
  val uploads = state.uploads
  val active = state.active
  val finished = state.finished
  val words = if (state.searching) state.query.trim() else ""
  val lastWords = remember { arrayOf(words) }
  if (lastWords[0] != words) {
    lastWords[0] = words
    list.requestScrollToItem(0)
  }
  // The first upload or download brings the card in over the first row: seen when the list is at its top
  val top = uploads.firstOrNull()?.key ?: (active.firstOrNull() ?: finished.firstOrNull())?.key
  remember(top, uploads.isEmpty(), active.isEmpty()) { if (Snapshot.withoutReadObservation { list.firstVisibleItemIndex } == 0) list.requestScrollToItem(0) }
  BoxWithConstraints(modifier) {
    if (state.isEmpty) {
      if (state.isLoaded) {
        EmptyNote(str(R.string.XgramTransfersEmptyText), title = str(R.string.XgramDownloadsEmpty), icon = R.drawable.baseline_file_download_24)
      } else {
        Waiting(null)
      }
      return@BoxWithConstraints
    }
    if (uploads.isEmpty() && active.isEmpty() && finished.isEmpty()) {
      EmptyNote(str(R.string.NothingFound), icon = R.drawable.baseline_search_24)
      return@BoxWithConstraints
    }
    val classic = isClassic
    val side = if (classic) 0.dp else ((maxWidth - MaxPageWidth) / 2 + 16.dp).coerceAtLeast(16.dp)
    val rowGap = if (classic) 0.dp else 2.dp
    val moving: LazyItemScope.() -> Modifier = { Modifier.animateItem(fadeIn, move, fadeOut) }
    fun LazyListScope.title(key: String, text: Int, detail: @Composable () -> String = { "" }, action: @Composable () -> Unit) = item(key = key, contentType = "title") {
      Row(moving().fillMaxWidth().padding(start = if (classic) 16.dp else 8.dp, end = if (classic) 8.dp else 0.dp, top = if (classic) 4.dp else 12.dp, bottom = if (classic) 0.dp else 4.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        val more = detail()
        Text(if (more.isEmpty()) str(text) else str(text) + " · " + more, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).semantics { heading() })
        action()
      }
    }
    // [from]: the first one's place among all rows, for the neighbours of a swiped one
    fun LazyListScope.rows(items: List<DownloadItem>, from: Int) = items(items.size, key = { items[it].key }, contentType = { "row" }) { i ->
      DownloadRow(state, items[i], swipe, from + i, first = i == 0, last = i == items.size - 1, modifier = moving().padding(bottom = rowGap))
    }
    LazyColumn(
      state = list,
      contentPadding = PaddingValues(start = side, end = side, top = 4.dp, bottom = with(LocalDensity.current) { state.host.bottomInset.toDp() } + 16.dp),
      modifier = Modifier.fillMaxSize()
    ) {
      if (uploads.isNotEmpty()) {
        title("uploads", R.string.XgramUploads) { }
        if (words.isEmpty() && state.isAnySending) item(key = "allUploads", contentType = "all") { UploadsCard(state, moving().padding(bottom = 12.dp)) }
        items(uploads.size, key = { uploads[it].key }, contentType = { "upload" }) { i ->
          UploadRow(state, uploads[i], first = i == 0, last = i == uploads.size - 1, modifier = moving().padding(bottom = rowGap))
        }
      }
      if (active.isNotEmpty()) {
        if (uploads.isNotEmpty()) title("downloads", R.string.XgramDownloads) { }
        if (words.isEmpty()) item(key = "all", contentType = "all") { DownloadsCard(state, moving().padding(bottom = 12.dp)) }
        rows(active, 0)
      }
      if (finished.isNotEmpty()) {
        title("finished", R.string.XgramDownloadsFinished, { if (state.keepDays == 0) "" else keepName(state.keepDays) }) {
          if (words.isEmpty()) TextButton(onClick = { state.clearFinished() }) { Text(str(R.string.Clear)) }
        }
        rows(finished, active.size + 5)
      }
    }
  }
}

private val FLAT: (Float) -> Float = { 0f }

/** All downloads on their way together: how far, how fast, and one button to pause or go on with all of them. */
@Composable
private fun DownloadsCard(state: DownloadsState, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  val active = state.allActive
  val isRunning = state.isAnyRunning
  TransfersCard(
    active.size, active.sumOf { it.loaded }, active.sumOf { it.size }, isRunning,
    if (isRunning) str(R.string.XgramDownloadsSpeed, Strings.buildSize(state.downSpeed.value)) else str(R.string.XgramDownloadsPaused),
    cs.primaryContainer, cs.onPrimaryContainer, cs.primary, modifier
  ) {
    FilledIconButton(onClick = { state.toggleAll() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) {
      Icon(
        tgxIcon(if (isRunning) R.drawable.baseline_pause_24 else R.drawable.baseline_file_download_24),
        contentDescription = str(if (isRunning) R.string.XgramDownloadsPauseAll else R.string.XgramDownloadsResumeAll)
      )
    }
  }
}

/** All uploads on their way together. Telegram can't pause an upload: a row's button stops it. */
@Composable
private fun UploadsCard(state: DownloadsState, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  val running = state.runningUploads
  val done = state.sending.done
  val sent = done + running.sumOf { it.sent }
  TransfersCard(
    state.sending.doneCount + running.size, sent, done + running.sumOf { maxOf(it.size, it.sent) }, true,
    if (sent > done) str(R.string.XgramDownloadsSpeed, Strings.buildSize(state.upSpeed.value)) else str(R.string.XgramXDriveUploadWaiting),
    cs.tertiaryContainer, cs.onTertiaryContainer, cs.tertiary, modifier
  ) { }
}

@Composable
private fun TransfersCard(count: Int, moved: Long, size: Long, isRunning: Boolean, detail: String, container: Color, content: Color, accent: Color, modifier: Modifier, button: @Composable () -> Unit) {
  val type = MaterialTheme.typography
  val progress = if (size > 0L) (moved.toDouble() / size).toFloat().coerceIn(0f, 1f) else 0f
  val shown by animateFloatAsState(progress, MaterialTheme.motionScheme.slowEffectsSpec(), label = "transfers")
  Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(if (isClassic) 0.dp else 28.dp)).background(if (isClassic) MaterialTheme.colorScheme.surfaceBright else container).padding(if (isClassic) 16.dp else 20.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
      CircularWavyProgressIndicator(
        progress = { shown.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
        color = accent, trackColor = content.copy(alpha = .16f),
        amplitude = if (isRunning && !XgramMotion.reduce()) WavyProgressIndicatorDefaults.indicatorAmplitude else FLAT
      )
      Text(str(R.string.XgramUpdPercent, (progress * 100f).toInt()), style = type.labelLarge, fontWeight = FontWeight.Bold, color = content, maxLines = 1)
    }
    Column(Modifier.weight(1f).padding(start = 18.dp, end = 12.dp)) {
      Text(Lang.plural(R.string.xFiles, count.toLong()), style = type.titleLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(str(R.string.XgramXDriveUploadOf, Strings.buildSize(moved), Strings.buildSize(size)), style = type.bodyMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(detail, style = type.bodyMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    button()
  }
}

/** Something you are sending: how far it is and the chat it goes to; when it couldn't be sent, why, with Try again. A tap shows it in its chat. */
@Composable
private fun UploadRow(state: DownloadsState, upload: XgramUploads.Upload, first: Boolean, last: Boolean, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val motion = MaterialTheme.motionScheme
  val message = upload.message
  val error = upload.error
  val name = XDriveItems.shownTitle(message)
  val round = if (isClassic) 0.dp else 20.dp
  val edge = if (isClassic) 0.dp else 4.dp
  val top by animateDpAsState(if (first) round else edge, motion.defaultEffectsSpec(), label = "uploadTop")
  val bottom by animateDpAsState(if (last) round else edge, motion.defaultEffectsSpec(), label = "uploadBottom")
  var menu by remember { mutableStateOf(false) }
  var options by remember { mutableStateOf<List<List<RowOption>>>(emptyList()) }
  val slide = remember { SlideMenuRows() }
  val keyboard = LocalSoftwareKeyboardController.current
  val stopLabel = str(if (error != null) R.string.XgramXDriveUploadRemove else R.string.XgramXDriveUploadStop)
  Box(modifier) {
    Row(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(cs.surfaceBright).classicLine(!last, start = 78.dp)
        .combinedClickable(
          onClickLabel = str(R.string.XgramXDriveShowInChat),
          onLongClickLabel = str(R.string.XgramXDriveFolderMenu, name),
          onLongClick = {
            options = uploadOptions(state, upload)
            menu = true
            slide.onOpened()
          },
          onClick = {
            keyboard?.hide()
            state.showInChat(upload)
          }
        )
        .semantics(mergeDescendants = true) { role = Role.Button }
        .heightIn(min = 76.dp).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      XDriveThumb(message, Modifier.size(52.dp).clip(RoundedCornerShape(if (isClassic) 4.dp else 12.dp)))
      Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
        Text(name, style = type.bodyLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (error != null) {
          Text(error, style = type.bodyMedium, color = cs.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(state.chatOf(message), style = type.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
          val how = if (upload.sent > 0L) str(R.string.XgramXDriveUploadOf, Strings.buildSize(upload.sent), Strings.buildSize(upload.size)) else str(R.string.XgramXDriveUploadWaiting)
          Text(listOf(how, state.chatOf(message)).filter { it.isNotEmpty() }.joinToString(" · "), style = type.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
          val shown by animateFloatAsState(upload.progress, motion.slowEffectsSpec(), label = "upload")
          LinearWavyProgressIndicator(
            progress = { shown.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp), color = cs.tertiary,
            amplitude = if (upload.sent == 0L || XgramMotion.reduce()) FLAT else WavyProgressIndicatorDefaults.indicatorAmplitude
          )
        }
      }
      if (error != null && upload.canRetry) {
        IconButton(onClick = { state.sending.retry(upload) }) { Icon(tgxIcon(R.drawable.baseline_replay_24), contentDescription = str(R.string.XgramXDriveRetry), tint = cs.primary) }
      }
      IconButton(onClick = { state.cancel(upload) }) {
        Icon(tgxIcon(if (error != null) R.drawable.baseline_delete_24 else R.drawable.baseline_close_24), contentDescription = stopLabel, tint = cs.onSurfaceVariant)
      }
    }
    RowMenu(options, menu, slide) {
      menu = false
      slide.onClosed()
    }
  }
}

private fun uploadOptions(state: DownloadsState, upload: XgramUploads.Upload): List<List<RowOption>> {
  val isFailed = upload.error != null
  val use = ArrayList<RowOption>()
  use.add(RowOption(R.string.XgramXDriveShowInChat, R.drawable.baseline_chat_bubble_24) { state.showInChat(upload) })
  if (isFailed && upload.canRetry) use.add(RowOption(R.string.XgramXDriveRetry, R.drawable.baseline_replay_24) { state.sending.retry(upload) })
  return listOf(
    use,
    listOf(RowOption(if (isFailed) R.string.XgramXDriveUploadRemove else R.string.XgramXDriveUploadStop, if (isFailed) R.drawable.baseline_delete_24 else R.drawable.baseline_close_24, destructive = true) { state.cancel(upload) })
  )
}

/** A file: its picture and name, how far it is (or its size and when it came) and the chat it is from. */
@Composable
private fun DownloadRow(state: DownloadsState, item: DownloadItem, swipe: SwipeState, index: Int, first: Boolean, last: Boolean, modifier: Modifier) {
  state.host.version // Hide passwords and logins may have changed
  val cs = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  val motion = MaterialTheme.motionScheme
  val message = item.message
  val name = XDriveItems.shownTitle(message)
  val isSwiped = swipe.key == item.key
  val round = if (isClassic) 0.dp else 20.dp
  val edge = if (isClassic) 0.dp else 4.dp
  val top by animateDpAsState(if (first || isSwiped) round else edge, motion.defaultEffectsSpec(), label = "downloadTop")
  val bottom by animateDpAsState(if (last || isSwiped) round else edge, motion.defaultEffectsSpec(), label = "downloadBottom")
  var menu by remember { mutableStateOf(false) }
  /** The menu is at the three dots, not at the held row. */
  var atDots by remember { mutableStateOf(false) }
  var options by remember { mutableStateOf<List<List<RowOption>>>(emptyList()) }
  val slide = remember { SlideMenuRows() }
  val keyboard = LocalSoftwareKeyboardController.current
  val openMenu = { dots: Boolean ->
    options = optionsOf(state, item)
    atDots = dots
    menu = true
  }
  val closeMenu = {
    menu = false
    slide.onClosed()
  }
  val removeLabel = str(if (item.isFinished) R.string.XgramDownloadsRemove else R.string.XgramDownloadsStop)
  Box(modifier.swipeAway(item.key, swipe, isNew = false, onlyFromList = true) { if (item.isFinished) index else -1 }) {
    Row(
      Modifier.swipedRow(item.key, swipe, index).fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(cs.surfaceBright).classicLine(!last, start = 78.dp)
        .combinedClickable(
          onClickLabel = str(if (item.isHere) R.string.Open else if (item.isSent) R.string.XgramXDriveShowInChat else if (item.isRunning) R.string.XgramBizBotPause else R.string.XgramBizBotResume),
          onLongClickLabel = str(R.string.XgramXDriveFolderMenu, name),
          onLongClick = {
            openMenu(false)
            slide.onOpened()
          },
          onClick = {
            if (!swipe.isBusy) {
              keyboard?.hide()
              state.tap(item)
            }
          }
        )
        .semantics(mergeDescendants = true) {
          role = Role.Button
          customActions = listOf(CustomAccessibilityAction(removeLabel) { state.remove(item); true })
        }
        .heightIn(min = 76.dp).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      XDriveThumb(message, Modifier.size(52.dp).clip(RoundedCornerShape(if (isClassic) 4.dp else 12.dp)))
      Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
        Text(name, style = type.bodyLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (item.isFinished) Icon(
            tgxIcon(if (item.isSent) R.drawable.baseline_arrow_upward_24 else R.drawable.baseline_arrow_downward_24), tint = if (item.isSent) cs.tertiary else cs.primary,
            contentDescription = str(if (item.isSent) R.string.XgramUploads else R.string.XgramDownloads), modifier = Modifier.padding(end = 4.dp).size(16.dp)
          )
          Text(detailOf(state, item), style = type.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!item.isFinished) {
          val shown by animateFloatAsState(item.progress, motion.slowEffectsSpec(), label = "download")
          LinearWavyProgressIndicator(
            progress = { shown.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp),
            color = if (item.isPaused) cs.outline else cs.primary,
            amplitude = if (item.isPaused || XgramMotion.reduce()) FLAT else WavyProgressIndicatorDefaults.indicatorAmplitude
          )
        }
      }
      if (item.hasMenu) {
        Box {
          IconButton(onClick = { openMenu(true) }) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveFolderMenu, name), tint = cs.onSurfaceVariant) }
          RowMenu(options, menu && atDots, slide, closeMenu)
        }
      } else {
        IconButton(onClick = { if (item.isRunning) state.pause(item) else state.resume(item) }) {
          Icon(
            tgxIcon(if (item.isRunning) R.drawable.baseline_pause_24 else R.drawable.baseline_file_download_24), tint = cs.primary,
            contentDescription = str(if (item.isRunning) R.string.XgramBizBotPause else R.string.XgramBizBotResume)
          )
        }
      }
    }
    RowMenu(options, menu && !atDots, slide, closeMenu)
  }
}

@Composable
private fun detailOf(state: DownloadsState, item: DownloadItem): String {
  val size = Strings.buildSize(item.size)
  val parts = when {
    item.hasMenu -> listOf(size, XgramR6B5Pages.shortDate(item.finishDate.toLong()))
    item.isPaused -> listOf(str(R.string.XgramDownloadsPaused), str(R.string.XgramXDriveUploadOf, Strings.buildSize(item.loaded), size))
    else -> listOf(str(R.string.XgramXDriveUploadOf, Strings.buildSize(item.loaded), size))
  }
  return (parts + state.chatOf(item.message)).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** What a row's menu offers, as it is when it opens. Protected chats: nothing that takes the file out of XGram. */
private fun optionsOf(state: DownloadsState, item: DownloadItem): List<List<RowOption>> {
  val controller = state.host.controller
  val message = item.message
  val use = ArrayList<RowOption>()
  use.add(RowOption(R.string.XgramXDriveShowInChat, R.drawable.baseline_chat_bubble_24) { state.showInChat(item) })
  if (item.isHere && message.canBeSaved) {
    if (message.content is TdApi.MessageDocument) use.add(RowOption(R.string.OpenInExternalApp, R.drawable.baseline_open_in_browser_24) { XDriveActions.openInApp(state.host, message) })
    val saveTo = when (message.content) {
      is TdApi.MessageVideo, is TdApi.MessageAnimation -> R.string.SaveToGallery
      is TdApi.MessageAudio -> R.string.SaveToMusic
      is TdApi.MessageDocument -> R.string.SaveToDownloads
      else -> 0
    }
    if (saveTo != 0) use.add(RowOption(saveTo, R.drawable.baseline_file_download_24) { state.save(item) })
    use.add(RowOption(R.string.Share, R.drawable.baseline_forward_24) { XDriveActions.share(controller, listOf(message)) })
  }
  // Telegram copies it, the file doesn't have to be here for that
  if (message.canBeSaved && message.chatId != state.tdlib.selfChatId()) {
    use.add(RowOption(R.string.XgramSaveToSaved, XDrive.icon(R.drawable.baseline_bookmark_24)) { XgramMessageActions.saveToSaved(controller, message, longArrayOf(message.id)) })
  }
  val end = ArrayList<RowOption>()
  end.add(RowOption(if (item.isFinished) R.string.XgramDownloadsRemove else R.string.XgramDownloadsStop, R.drawable.baseline_close_24) { state.remove(item) })
  if (item.isHere && !item.isSent) end.add(RowOption(R.string.XgramDownloadsDelete, R.drawable.baseline_delete_24, destructive = true) { state.deleteFromPhone(item) })
  return listOf(use, end)
}
