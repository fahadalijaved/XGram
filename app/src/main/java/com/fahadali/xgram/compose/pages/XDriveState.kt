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
package com.fahadali.xgram.compose.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveFeed
import com.fahadali.xgram.xdrive.XDriveIcons
import com.fahadali.xgram.xdrive.XDriveIndex
import com.fahadali.xgram.xdrive.XDriveItems
import com.fahadali.xgram.xdrive.XDriveOrganizeRun
import com.fahadali.xgram.xdrive.XDriveOrganizer
import com.fahadali.xgram.xdrive.XDriveScope
import com.fahadali.xgram.xdrive.XDriveTransfers
import com.fahadali.xgram.xdrive.XDriveView
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.Strings

/** Drop targets that are not a folder: a new folder, out of any folder. */
internal const val DROP_NEW = "\u0000new"
internal const val DROP_OUT = "\u0000out"

/** The order of XDrive's lists, and of the folders over them. */
internal enum class XDriveSort(val title: Int) {
  DATE(R.string.XgramXDriveSortDate), NAME(R.string.XgramXDriveSortName), SIZE(R.string.XgramXDriveSortSize)
}

/** How XDrive's lists look: one choice for XDrive and every folder, kept. */
internal object XDriveLook {
  private var sortState by mutableStateOf(XDriveSort.entries.getOrElse(XgramSettings.instance().xdriveSort()) { XDriveSort.DATE })
  private var gridState by mutableStateOf(XgramSettings.instance().xdriveGrid())

  var sort: XDriveSort
    get() = sortState
    set(value) {
      sortState = value
      XgramSettings.instance().setXdriveSort(value.ordinal)
    }

  /** Items as tiles instead of rows. */
  var grid: Boolean
    get() = gridState
    set(value) {
      gridState = value
      XgramSettings.instance().setXdriveGrid(value)
    }
}

/** What was typed in XDrive's message box and in its folders', and not sent, while the app runs. */
internal object XDriveDrafts {
  private val drafts = HashMap<String, String>()
  private fun key(tdlib: Tdlib, folderId: String?) = "${tdlib.id()}:${tdlib.myUserId()}:${folderId ?: ""}"

  fun get(tdlib: Tdlib, folderId: String?): String = drafts[key(tdlib, folderId)] ?: ""

  fun put(tdlib: Tdlib, folderId: String?, text: String) {
    if (text.isEmpty()) drafts.remove(key(tdlib, folderId)) else drafts[key(tdlib, folderId)] = text
  }
}

/** A message with Undo from a page that is closing (a folder deleted from its own page), for the page under it. */
internal class XDriveNotice(val tdlib: Tdlib, val text: String, val undo: () -> Unit) {
  companion object {
    var pending by mutableStateOf<XDriveNotice?>(null)
  }
}

/** "1 item", "12 items". */
internal fun itemCount(count: Int): String =
  Lang.getString(if (count == 1) R.string.XgramXDriveItemsOne else R.string.XgramXDriveItemsMany, count)

/** "12 items · 340 MB" (the size once known and above zero). */
internal fun itemsAndSize(count: Int, size: Long?): String =
  if (size != null && size > 0L) itemCount(count) + " · " + Strings.buildSize(size) else itemCount(count)

/** A folder as it is drawn: a copy, so a new name or count redraws it (the index changes its own object in place). */
@Immutable
internal data class XDriveFolderItem(val id: String, val name: String, val emoji: String?, val icon: Int, val count: Int, val size: Long?, val newest: Long)

/**
 * A drag of items onto a folder: it starts with a long press on an item (which selects it and takes the whole
 * selection along) and shows its ghost once the finger moves. Positions are in the page's root coordinates.
 */
@Stable
internal class XDriveDrag {
  var items by mutableStateOf<List<TdApi.Message>>(emptyList())
  var active by mutableStateOf(false)
  var moved by mutableStateOf(false)
  var position by mutableStateOf(Offset.Zero)
  /** The drop key under the finger (a folder id, [DROP_NEW], [DROP_OUT]). */
  var hovered by mutableStateOf<String?>(null)
  /** The target under the finger (its own key: one folder can be a tile and a dock chip at once). */
  var hoveredTarget by mutableStateOf<String?>(null)
  private var start = Offset.Zero

  /** What floats under the finger, and after it is let go until it has gone where it was dropped ([leaving] at 1). */
  var ghost by mutableStateOf<List<TdApi.Message>>(emptyList())
  val leaving = Animatable(0f)
  /** Where the ghost goes: the middle of the folder it was dropped on, or null: it fades where it is. */
  var dropAt by mutableStateOf<Offset?>(null)
  var leavingJob: Job? = null

  class Target(var bounds: Rect, val drop: String, val dock: Boolean)

  /** Every drop target on screen by its own key ("dock:<id>", "tile:<id>"), kept as they lay out. */
  val targets = HashMap<String, Target>()

  fun begin(items: List<TdApi.Message>, at: Offset) {
    leavingJob?.cancel()
    leavingJob = null
    ghost = emptyList()
    this.items = items
    start = at
    position = at
    moved = false
    hovered = null
    hoveredTarget = null
    active = true
  }

  /** The target at [p]: over the dock only its chips count (it lies on top of the tiles). */
  private fun hit(p: Offset, dockArea: Rect?): Map.Entry<String, Target>? {
    val dock = dockArea != null && dockArea.contains(p)
    return targets.entries.firstOrNull { it.value.dock == dock && it.value.bounds.contains(p) }
  }

  /** Moves the ghost; true when it went over another target (a haptic tick). */
  fun moveBy(delta: Offset, slop: Float, dockArea: Rect?): Boolean {
    position += delta
    if (!moved && (abs(position.x - start.x) > slop || abs(position.y - start.y) > slop)) {
      moved = true
      ghost = items
    }
    if (!moved) return false
    val hit = hit(position, dockArea)
    if (hit?.key != hoveredTarget) {
      hoveredTarget = hit?.key
      hovered = hit?.value?.drop
      return hit != null
    }
    return false
  }

  fun end() {
    active = false
    moved = false
    hovered = null
    hoveredTarget = null
    items = emptyList()
  }
}

/** The file sizes of what is in folders, read once per account (the server gives them with the messages) and summed. */
@Stable
internal class XDriveSizes private constructor(private val tdlib: Tdlib) {
  private val sizeOf = HashMap<Long, Long>()
  private val asked = HashSet<Long>()
  val folders = mutableStateMapOf<String, Long>()

  /** Reads the sizes still unknown, then sums them per folder (on each index change). */
  fun update(index: XDriveIndex) {
    val chatId = tdlib.selfChatId()
    if (!index.isLoaded || chatId == 0L) return
    val missing = ArrayList<Long>()
    for (folder in index.folders()) {
      for (id in index.messagesIn(folder.id)) {
        if (id != 0L && asked.add(id)) missing.add(id)
      }
    }
    sum(index)
    for (chunk in missing.chunked(100)) {
      tdlib.send(TdApi.GetMessages(chatId, chunk.toLongArray()), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
        tdlib.ui().post {
          if (result == null) {
            asked.removeAll(chunk.toSet())
          } else {
            result.messages.forEach { message ->
              if (message != null) sizeOf[message.id] = XDriveItems.fileOf(message)?.size ?: 0L
            }
            sum(index)
          }
        }
      })
    }
  }

  private fun sum(index: XDriveIndex) {
    val sums = HashMap<String, Long>()
    for (folder in index.folders()) {
      sums[folder.id] = index.messagesIn(folder.id).sumOf { sizeOf[it] ?: 0L }
    }
    folders.keys.retainAll(sums.keys)
    for ((id, size) in sums) if (folders[id] != size) folders[id] = size
  }

  companion object {
    private val all = HashMap<Int, XDriveSizes>()

    fun of(tdlib: Tdlib): XDriveSizes {
      val known = all[tdlib.id()]
      return if (known != null && known.tdlib === tdlib) known else XDriveSizes(tdlib).also { all[tdlib.id()] = it }
    }
  }
}

/**
 * What one page of XDrive keeps while it is open: XDrive itself ([folderId] null), or a folder. The kind picked, the
 * search, the selection, the drag, and its lists with their scroll positions. Main thread.
 */
@Stable
internal class XDriveState(val tdlib: Tdlib, val host: XgramComposeHost, val scope: CoroutineScope, val folderId: String?) {
  val index: XDriveIndex = XDriveIndex.of(tdlib)
  val organizer: XDriveOrganizer = XDriveOrganizeRun.of(tdlib)
  private val sizes = XDriveSizes.of(tdlib)
  val transfers: XDriveTransfers = XDriveTransfers.of(tdlib)

  /** How high the classic design's message box is, in px, the room under it included: what stands on it reads this. */
  val boxHeight = mutableIntStateOf(0)

  /** Goes up with every change of the folders: what reads the index in a composable reads this first. */
  var indexVersion by mutableIntStateOf(0)
    private set

  /** With no kind picked and nothing searched: the folder's items, or what is in no folder (under the folders). */
  val home: XDriveScope = if (folderId != null) XDriveScope.InFolder(folderId) else XDriveScope.Unsorted

  var kind by mutableStateOf(XDriveView.ALL)
  var searching by mutableStateOf(false)
  var query by mutableStateOf("")
  /** Every folder shows, not just the first rows of them. */
  var allFolders by mutableStateOf(false)
  var fabOpen by mutableStateOf(false)
  /** What is typed in the message box; kept while the page is closed, as a chat's draft ([XDriveDrafts]). */
  val note = TextFieldState(XDriveDrafts.get(tdlib, folderId))
  /** The message box has the cursor: it goes up with the keyboard. */
  var writing by mutableStateOf(false)
  /** It is above the keyboard still, on its way down after the cursor has gone. */
  var boxUp by mutableStateOf(false)
  /** The folder whose icon is being picked (the sheet), or null. */
  var iconPicker by mutableStateOf<String?>(null)
  /** Organize's hint over an XDrive without folders was closed. */
  var hintClosed by mutableStateOf(XgramSettings.instance().xdriveHintClosed())
    private set

  val selected = mutableStateMapOf<Long, TdApi.Message>()
  val selecting: Boolean get() = selected.isNotEmpty()

  val drag = XDriveDrag()
  /** Where the dock is while it shows, in root coordinates: drops there go only to its chips. */
  var dockBounds: Rect? = null
  var root: LayoutCoordinates? = null
  val snackbar = SnackbarHostState()

  /** Select all was tapped: what the list still reads is selected as it comes, until something is picked by hand. */
  var selectingAll by mutableStateOf(false)
    private set

  private val feeds = LinkedHashMap<String, XDriveFeed>()
  private val grids = HashMap<String, LazyGridState>()

  /** The folders as they are drawn, in the lists' order; by date, the one something was saved to last is first. */
  val folders: List<XDriveFolderItem> by derivedStateOf {
    indexVersion
    if (!index.isLoaded) {
      emptyList<XDriveFolderItem>()
    } else {
      val list = index.folders().map { itemOf(it) }
      when (XDriveLook.sort) {
        // An empty one was just made: first, not lost at the end
        XDriveSort.DATE -> list.sortedByDescending { if (it.count == 0) Long.MAX_VALUE else it.newest }
        XDriveSort.NAME -> list
        XDriveSort.SIZE -> list.sortedByDescending { it.size ?: 0L }
      }
    }
  }

  /** On its way here, or not sent: into this folder; on XDrive's own page, all of them. */
  val uploads: List<XDriveTransfers.Upload> by derivedStateOf {
    indexVersion
    transfers.uploads.filter { folderId == null || index.folderWhenSent(it.id) == folderId }
  }

  /** The folder an upload goes into, by name, where the page doesn't say it. */
  fun folderNameOf(upload: XDriveTransfers.Upload): String? {
    indexVersion
    return if (folderId != null) null else index.folderWhenSent(upload.id)?.let { index.findFolder(it) }?.name
  }

  /** The folders whose name has [words] in it (the search). */
  fun foldersNamed(words: String): List<XDriveFolderItem> = folders.filter { it.name.contains(words, ignoreCase = true) }

  val indexLoaded: Boolean by derivedStateOf {
    indexVersion
    index.isLoaded
  }

  /** The folders couldn't be read, and this phone has no copy of them. */
  val indexFailed: Boolean by derivedStateOf {
    indexVersion
    index.isFailed
  }

  private fun itemOf(folder: XDriveIndex.Folder): XDriveFolderItem {
    val ids = index.messagesIn(folder.id)
    return XDriveFolderItem(folder.id, folder.name, folder.emoji, XDriveIcons.drawableOf(folder.icon), ids.size, sizes.folders[folder.id], ids.firstOrNull() ?: 0L)
  }

  fun folder(id: String): XDriveFolderItem? {
    indexVersion
    return index.findFolder(id)?.let { itemOf(it) }
  }

  fun folderNameOf(message: TdApi.Message): String? {
    indexVersion
    return index.folderOf(message.id)?.let { index.findFolder(it) }?.name
  }

  /** One of the page's lists, made once and kept (attached) while the page is open; of the searches only the last few. */
  fun feed(view: XDriveView, scope: XDriveScope, query: String = ""): XDriveFeed {
    val key = view.name + "|" + scopeKey(scope) + "|" + query
    feeds[key]?.let { return it }
    if (query.isNotEmpty()) {
      val searches = feeds.keys.filter { !it.endsWith("|") }
      if (searches.size >= 4) searches.take(searches.size - 3).forEach { feeds.remove(it)?.detach() }
    }
    return XDriveFeed(tdlib, view, scope, query).also {
      feeds[key] = it
      it.attach()
    }
  }

  /** A list's scroll position; one seen for the first time starts where [like] is (the same items as rows or as tiles). */
  fun grid(key: String, like: String? = null): LazyGridState = grids.getOrPut(key) {
    like?.let { grids[it] }?.let { LazyGridState(it.firstVisibleItemIndex, 0) } ?: LazyGridState()
  }

  fun forgetGrid(key: String) {
    grids.remove(key)
  }

  /** The page's folder was deleted (here, or on another device): the page closes, showing what it showed. */
  var gone by mutableStateOf(false)
    private set

  fun indexChanged() {
    if (folderId != null && index.isLoaded && index.findFolder(folderId) == null) {
      gone = true
      return
    }
    indexVersion++
    feeds.values.forEach { it.indexChanged() }
    sizes.update(index)
  }

  fun dispose() {
    feeds.values.forEach { it.detach() }
    feeds.clear()
  }

  fun clearSelection() {
    selectingAll = false
    selected.clear()
  }

  fun toggle(message: TdApi.Message) {
    selectingAll = false
    if (selected.containsKey(message.id)) selected.remove(message.id) else selected[message.id] = message
  }

  fun selectAll() {
    selectingAll = true
  }

  /** [list] is what the list on screen has read so far, [all] of it or not yet. */
  fun selectListed(list: List<TdApi.Message>, all: Boolean) {
    for (message in list) if (!selected.containsKey(message.id)) selected[message.id] = message
    if (all) selectingAll = false
  }

  fun pickKind(view: XDriveView) {
    clearSelection()
    kind = if (kind == view) XDriveView.ALL else view
  }

  fun openSearch() {
    clearSelection()
    fabOpen = false
    query = ""
    searching = true
  }

  fun closeSearch() {
    clearSelection()
    searching = false
    query = ""
  }

  fun closeHint() {
    hintClosed = true
    XgramSettings.instance().setXdriveHintClosed()
  }

  /** What back closes in the page now, or null: the page itself. */
  fun backAction(): (() -> Unit)? = when {
    fabOpen -> { { fabOpen = false } }
    selecting -> { { clearSelection() } }
    searching -> { { closeSearch() } }
    else -> null
  }

  /** Into [folderId] (null: out of any folder), with Undo; the selection is cleared. */
  fun move(messages: List<TdApi.Message>, folderId: String?) {
    if (messages.isEmpty()) return
    val before = messages.associate { it.id to index.folderOf(it.id) }
    index.setFolder(messages.map { it.id }.toLongArray(), folderId)
    clearSelection()
    val name = folderId?.let { index.findFolder(it)?.name }
    val text = if (name != null) Lang.getString(R.string.XgramXDriveMovedTo, name) else Lang.getString(R.string.XgramXDriveTakenOut)
    undoable(text) {
      before.entries.groupBy({ it.value }, { it.key }).forEach { (folder, ids) -> index.setFolder(ids.toLongArray(), folder) }
    }
  }

  /** The folder chooser for [messages] (the toolbar, TalkBack's Move to folder), then [move] with Undo. */
  fun chooseFolderFor(messages: List<TdApi.Message>) {
    if (messages.isEmpty()) return
    XDriveActions.chooseFolder(host, messages.map { it.id }.toLongArray()) { id -> move(messages, id) }
  }

  fun dropOn(key: String, messages: List<TdApi.Message>) {
    when (key) {
      DROP_OUT -> move(messages, null)
      DROP_NEW -> newFolderFor(messages)
      else -> move(messages, key)
    }
  }

  /** A new folder (its name asked), then [messages] into it. */
  private fun newFolderFor(messages: List<TdApi.Message>) {
    host.prompt(PromptSpec(title = Lang.getString(R.string.XgramXDriveNewFolder), hint = Lang.getString(R.string.XgramXDriveFolderName), confirm = Lang.getString(R.string.XgramXDriveCreate)) { text ->
      val name = text.trim()
      if (name.isNotEmpty()) {
        val folder = index.findFolderByName(name) ?: index.createFolder(name, XDriveIcons.keyForName(name))
        move(messages, folder.id)
      }
    })
  }

  /** Deletes a folder after asking (its items stay in XDrive), with Undo; from its own page, that page closes. */
  fun deleteFolder(id: String) {
    val folder = index.findFolder(id) ?: return
    val ids = index.messagesIn(id)
    val name = folder.name
    val emoji = folder.emoji
    val icon = folder.icon
    XDriveActions.deleteFolder(host, folder) {
      val text = Lang.getString(R.string.XgramXDriveFolderDeleted, name)
      val undo = { index.restoreFolder(id, name, emoji, icon, ids) }
      if (id == folderId) {
        XDriveNotice.pending = XDriveNotice(tdlib, text, undo) // [gone] closes the page
      } else {
        undoable(text, undo)
      }
    }
  }

  /** Saves what is in the message box: into the folder shown, else into none. */
  fun sendNote() {
    val text = note.text.toString()
    if (text.isBlank()) return
    if (kind != XDriveView.NOTES) kind = XDriveView.ALL // where it shows
    XDriveActions.sendNote(tdlib, text, folderId)
    note.clearText()
  }

  /** What is on the clipboard, saved into the page shown. */
  fun paste() {
    showSaved()
    XDriveActions.paste(host, folderId)
  }

  /** Files pasted into the message box or dropped on the page. */
  fun receive(uris: List<android.net.Uri>, description: android.content.ClipDescription?, holder: Any?) {
    showSaved()
    XDriveActions.receive(tdlib, uris, description, holder, folderId)
  }

  /** The list where what is saved now shows. */
  private fun showSaved() {
    if (searching) closeSearch()
    kind = XDriveView.ALL
  }

  fun undoable(text: String, undo: () -> Unit) {
    scope.launch {
      snackbar.currentSnackbarData?.dismiss()
      val result = snackbar.showSnackbar(text, actionLabel = Lang.getString(R.string.XgramXDriveUndo), duration = SnackbarDuration.Short)
      if (result == SnackbarResult.ActionPerformed) undo()
    }
  }

  companion object {
    fun scopeKey(scope: XDriveScope): String = when (scope) {
      XDriveScope.Everything -> "all"
      XDriveScope.Unsorted -> "unsorted"
      is XDriveScope.InFolder -> "f:" + scope.folderId
    }
  }
}
