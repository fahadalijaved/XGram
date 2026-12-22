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
package com.fahadali.xgram.xdrive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.fahadali.xgram.history.XgramMedia
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.MessageListener
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.Strings
import org.thunderdog.challegram.tool.UI

/** What an item of XDrive is, by its message's content. */
enum class XDriveKind { PHOTO, VIDEO, GIF, FILE, MUSIC, VOICE, LINK, NOTE, OTHER }

/** What XDrive lists: everything, or one kind (the chips under the search bar). */
enum class XDriveView(val title: Int) {
  ALL(R.string.XgramXDriveAll),
  MEDIA(R.string.XgramXDriveMedia),
  FILES(R.string.XgramXDriveFiles),
  LINKS(R.string.XgramXDriveLinks),
  NOTES(R.string.XgramXDriveNotes),
  AUDIO(R.string.XgramXDriveAudio);

  /**
   * The server's filters that together hold this kind; none: read the history (ALL, NOTES) and keep what fits. Photos
   * and videos uploaded as files (XDrive's own uploads are) are documents to the server, so Media reads those too.
   */
  fun filters(): List<TdApi.SearchMessagesFilter> = when (this) {
    MEDIA -> listOf(TdApi.SearchMessagesFilterPhotoAndVideo(), TdApi.SearchMessagesFilterAnimation(), TdApi.SearchMessagesFilterVideoNote(), TdApi.SearchMessagesFilterDocument())
    FILES -> listOf(TdApi.SearchMessagesFilterDocument())
    LINKS -> listOf(TdApi.SearchMessagesFilterUrl())
    AUDIO -> listOf(TdApi.SearchMessagesFilterAudio(), TdApi.SearchMessagesFilterVoiceNote())
    ALL, NOTES -> emptyList()
  }

  fun accepts(message: TdApi.Message): Boolean {
    val kind = XDriveItems.kindOf(message)
    return when (this) {
      ALL -> true
      MEDIA -> kind == XDriveKind.PHOTO || kind == XDriveKind.VIDEO || kind == XDriveKind.GIF
      FILES -> message.content is TdApi.MessageDocument
      LINKS -> kind == XDriveKind.LINK
      NOTES -> kind == XDriveKind.NOTE
      AUDIO -> kind == XDriveKind.MUSIC || kind == XDriveKind.VOICE
    }
  }
}

/** Where a list comes from: all of XDrive, one folder, or what is in no folder. */
sealed class XDriveScope {
  object Everything : XDriveScope()
  object Unsorted : XDriveScope()
  data class InFolder(val folderId: String) : XDriveScope()
}

object XDriveItems {
  fun kindOf(message: TdApi.Message): XDriveKind = when (val c = message.content) {
    is TdApi.MessagePhoto -> XDriveKind.PHOTO
    is TdApi.MessageVideo, is TdApi.MessageVideoNote -> XDriveKind.VIDEO
    is TdApi.MessageAnimation -> XDriveKind.GIF
    is TdApi.MessageDocument -> when {
      c.document.mimeType.startsWith("image/") -> XDriveKind.PHOTO
      c.document.mimeType.startsWith("video/") -> XDriveKind.VIDEO
      else -> XDriveKind.FILE
    }
    is TdApi.MessageAudio -> XDriveKind.MUSIC
    is TdApi.MessageVoiceNote -> XDriveKind.VOICE
    is TdApi.MessageText -> if (urlOf(message) != null) XDriveKind.LINK else XDriveKind.NOTE
    else -> XDriveKind.OTHER
  }

  /** The first link of a text (an entity or the link preview's). */
  fun urlOf(message: TdApi.Message): String? {
    val text = (message.content as? TdApi.MessageText) ?: return null
    text.linkPreview?.url?.takeIf { it.isNotEmpty() }?.let { return it }
    for (entity in text.text.entities ?: emptyArray()) {
      when (val type = entity.type) {
        is TdApi.TextEntityTypeTextUrl -> return type.url
        is TdApi.TextEntityTypeUrl -> return text.text.text.substring(entity.offset, (entity.offset + entity.length).coerceAtMost(text.text.text.length))
      }
    }
    return null
  }

  /** The item's headline: a file's name, a link's title, a text's first line, or what it is. */
  fun title(message: TdApi.Message): String {
    when (val c = message.content) {
      is TdApi.MessageDocument -> if (c.document.fileName.isNotEmpty()) return c.document.fileName
      is TdApi.MessageAudio -> {
        val a = c.audio
        if (a.title.isNotEmpty()) return if (a.performer.isNotEmpty()) "${a.performer} – ${a.title}" else a.title
        if (a.fileName.isNotEmpty()) return a.fileName
      }
      is TdApi.MessageText -> {
        c.linkPreview?.let { p -> if (p.title.isNotEmpty()) return p.title }
      }
      else -> Unit
    }
    val text = XgramMedia.formattedTextOf(message.content)?.text?.trim()
    if (!text.isNullOrEmpty()) {
      val line = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: text
      return if (line.length > 140) line.substring(0, 140) + "…" else line
    }
    return when (kindOf(message)) {
      XDriveKind.PHOTO -> Lang.getString(R.string.Photo)
      XDriveKind.VIDEO -> Lang.getString(R.string.Video)
      XDriveKind.GIF -> Lang.getString(R.string.Gif)
      XDriveKind.VOICE -> Lang.getString(R.string.XgramXDriveVoiceOne)
      XDriveKind.MUSIC -> Lang.getString(R.string.Audio)
      else -> Lang.getString(R.string.File)
    }
  }

  /** The supporting line: size, the link's site, a note's next line, and the date. */
  fun subtitle(message: TdApi.Message): String {
    val date = com.fahadali.xgram.appearance.XgramR6B5Pages.shortDate(message.date.toLong())
    val detail: String? = when (val c = message.content) {
      is TdApi.MessageDocument -> Strings.buildSize(c.document.document.size)
      is TdApi.MessageAudio -> Strings.buildSize(c.audio.audio.size)
      is TdApi.MessageVideo -> Strings.buildSize(c.video.video.size)
      is TdApi.MessageVoiceNote -> Strings.buildDuration(c.voiceNote.duration.toLong())
      is TdApi.MessageText -> urlOf(message)?.let { hostOf(it) } ?: c.text.text.trim().lineSequence().drop(1).firstOrNull { it.isNotBlank() }?.trim()?.take(100)
      else -> null
    }
    return if (detail.isNullOrEmpty()) date else if (date.isEmpty()) detail else "$detail · $date"
  }

  private fun hostOf(url: String): String = try {
    android.net.Uri.parse(if (url.contains("://")) url else "https://$url").host?.removePrefix("www.") ?: url
  } catch (t: Throwable) {
    url
  }

  /** Text, caption and file name, for a search inside a folder. */
  fun matches(message: TdApi.Message, query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    if (title(message).lowercase().contains(q)) return true
    val text = XgramMedia.formattedTextOf(message.content)?.text
    return text != null && text.lowercase().contains(q)
  }

  /** The thumbnail file (decodable) and the tiny inline preview of an item, either may be missing. */
  fun thumbOf(message: TdApi.Message): Pair<TdApi.File?, TdApi.Minithumbnail?> {
    fun usable(t: TdApi.Thumbnail?): TdApi.File? = t?.takeIf {
      it.format is TdApi.ThumbnailFormatJpeg || it.format is TdApi.ThumbnailFormatPng || it.format is TdApi.ThumbnailFormatWebp
    }?.file
    return when (val c = message.content) {
      is TdApi.MessagePhoto -> {
        val sizes = c.photo.sizes
        val pick = sizes.filter { it.width >= 200 }.minByOrNull { it.width } ?: sizes.maxByOrNull { it.width }
        Pair(pick?.photo, c.photo.minithumbnail)
      }
      is TdApi.MessageVideo -> Pair(usable(c.video.thumbnail), c.video.minithumbnail)
      is TdApi.MessageVideoNote -> Pair(usable(c.videoNote.thumbnail), c.videoNote.minithumbnail)
      is TdApi.MessageAnimation -> Pair(usable(c.animation.thumbnail), c.animation.minithumbnail)
      is TdApi.MessageDocument -> Pair(usable(c.document.thumbnail), c.document.minithumbnail)
      is TdApi.MessageAudio -> Pair(usable(c.audio.albumCoverThumbnail), c.audio.albumCoverMinithumbnail)
      is TdApi.MessageText -> {
        val photo = (c.linkPreview?.type as? TdApi.LinkPreviewTypePhoto)?.photo
        if (photo != null) {
          val pick = photo.sizes.filter { it.width >= 100 }.minByOrNull { it.width } ?: photo.sizes.maxByOrNull { it.width }
          Pair(pick?.photo, photo.minithumbnail)
        } else {
          Pair(null, null)
        }
      }
      else -> Pair(null, null)
    }
  }

  /** The item's main file (to download and open), null for texts. */
  fun fileOf(message: TdApi.Message): TdApi.File? = when (val c = message.content) {
    is TdApi.MessageDocument -> c.document.document
    is TdApi.MessagePhoto -> c.photo.sizes.maxByOrNull { it.width }?.photo
    is TdApi.MessageVideo -> c.video.video
    is TdApi.MessageAnimation -> c.animation.animation
    is TdApi.MessageAudio -> c.audio.audio
    is TdApi.MessageVoiceNote -> c.voiceNote.voice
    is TdApi.MessageVideoNote -> c.videoNote.video
    else -> null
  }
}

/** Decoded thumbnails, shared by every XDrive list (a few MB at most). */
object XDriveThumbs {
  private val cache = object : LruCache<Int, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
  }
  private val minis = LruCache<String, Bitmap>(200)

  fun cached(fileId: Int?): Bitmap? = if (fileId == null || fileId == 0) null else cache.get(fileId)

  fun mini(mini: TdApi.Minithumbnail?): Bitmap? {
    if (mini == null || mini.data == null || mini.data.isEmpty()) return null
    val key = "${mini.width}x${mini.height}:${mini.data.contentHashCode()}"
    minis.get(key)?.let { return it }
    return try {
      BitmapFactory.decodeByteArray(mini.data, 0, mini.data.size)?.also { minis.put(key, it) }
    } catch (t: Throwable) {
      null
    }
  }

  /** Downloads (if needed) and decodes a thumbnail file, at most [maxSize] pixels on its longer side. */
  suspend fun load(tdlib: Tdlib, file: TdApi.File, maxSize: Int): Bitmap? {
    cached(file.id)?.let { return it }
    val path = if (file.local.isDownloadingCompleted && file.local.path.isNotEmpty()) file.local.path else download(tdlib, file.id, 1)
    if (path.isNullOrEmpty()) return null
    val bitmap = withContext(Dispatchers.IO) { decode(path, maxSize) } ?: return null
    cache.put(file.id, bitmap)
    return bitmap
  }

  suspend fun download(tdlib: Tdlib, fileId: Int, priority: Int): String? = suspendCancellableCoroutine { cont ->
    tdlib.send(TdApi.DownloadFile(fileId, priority, 0, 0, true), Tdlib.ResultHandler<TdApi.File> { result, _ ->
      if (cont.isActive) {
        cont.resume(if (result != null && result.local.isDownloadingCompleted) result.local.path else null)
      }
    })
  }

  private fun decode(path: String, maxSize: Int): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSize || bounds.outHeight / (sample * 2) >= maxSize) {
      sample *= 2
    }
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
  } catch (t: Throwable) {
    null
  }
}

/** How many items [XDriveFeed.loadAll] reads at most. */
private const val LOAD_ALL_MAX = 4000

/** Messages asked for in one search page, and in one page of a folder (the server gives at most 100 by id). */
private const val SEARCH_PAGE = 50
private const val FOLDER_PAGE = 100

/**
 * One XDrive list (a view, a scope, a search): pages of messages from TDLib, newest first. The server filters by kind
 * and searches; a folder's items come from the index. Changes in Saved Messages reload it. UI thread.
 */
class XDriveFeed(
  private val tdlib: Tdlib,
  val view: XDriveView,
  val scope: XDriveScope,
  val query: String
) : MessageListener {
  val items = mutableStateListOf<TdApi.Message>()
  /** Goes up whenever [items] changes (an edit replaces an item without changing the size). */
  val version = mutableIntStateOf(0)
  val loading = mutableStateOf(false)
  val reachedEnd = mutableStateOf(false)
  /**
   * Every item has been read once (to the end, or as many as [loadAll] reads), so a sort by name or size can show the
   * whole list at once. A refresh keeps it (the list stays while it reads again); a reload starts over.
   */
  val readAll = mutableStateOf(false)
  /** The list couldn't be read and there is nothing to show: a note with Retry ([reload]). */
  val failed = mutableStateOf(false)

  private val chatId = tdlib.selfChatId()
  private val index = XDriveIndex.of(tdlib)
  private val seen = HashSet<Long>()
  private var fromId = 0L
  private var generation = 0
  private var reloadPosted = false
  private var attached = false
  /** A refresh is under way: its first page replaces the list (no empty list, no jump), later pages add on. */
  private var replacing = false
  /** Read on until the end (sorting by name or size needs every item). */
  private var loadingAll = false

  /** One of the view's filters, read page by page on its own; [loadSearch] puts them together by date. */
  private class Cursor(val filter: TdApi.SearchMessagesFilter?) {
    var from = 0L
    var end = false
    /** Everything newer than this has been read. */
    var reached = Long.MAX_VALUE
    /** Read, but older than what another filter has reached: shown once that one gets there, so nothing jumps in above. */
    val waiting = ArrayList<TdApi.Message>()
  }
  private var cursors = newCursors()
  private fun newCursors(): List<Cursor> = view.filters().map { Cursor(it) }.ifEmpty { listOf(Cursor(null)) }

  /** A folder's paging: the oldest id asked for (0: none yet), and every id asked for, shown or not. */
  private var folderFrom = 0L
  private val folderRead = HashSet<Long>()

  private fun rewind() {
    fromId = 0
    seen.clear()
    cursors = newCursors()
    folderFrom = 0
    folderRead.clear()
  }

  fun attach() {
    if (!attached && chatId != 0L) {
      attached = true
      tdlib.listeners().subscribeToMessageUpdates(chatId, this)
    }
    if (items.isEmpty() && !loading.value && !reachedEnd.value) {
      loadMore()
    }
  }

  fun detach() {
    if (attached) {
      attached = false
      tdlib.listeners().unsubscribeFromMessageUpdates(chatId, this)
    }
    generation++
  }

  fun reload() {
    generation++
    items.clear()
    rewind()
    replacing = false
    reachedEnd.value = false
    readAll.value = false
    failed.value = false
    loading.value = false
    loadMore()
  }

  /** Reads the list again without emptying it first: what is shown stays until the new first page replaces it. */
  fun refresh() {
    if (items.isEmpty()) {
      reload()
      return
    }
    generation++
    rewind()
    replacing = true
    reachedEnd.value = false
    loading.value = false
    loadMore()
  }

  /** The folders changed: what no longer belongs here leaves at once (animated); new arrivals come with a refresh. */
  fun indexChanged() {
    if (scope is XDriveScope.Everything) return
    val gone = items.filter { !keep(it) }
    if (gone.isNotEmpty()) {
      items.removeAll(gone)
      // Put back (Undo), they are read again
      gone.forEach { folderRead.remove(it.id) }
      version.intValue++
    }
    when (scope) {
      is XDriveScope.InFolder -> {
        // Older ones come with the next pages
        val low = if (reachedEnd.value) Long.MIN_VALUE else folderFrom
        if (index.messagesIn(scope.folderId).any { it >= low && !folderRead.contains(it) }) refresh()
      }
      XDriveScope.Unsorted -> scheduleReload()
      XDriveScope.Everything -> Unit
    }
  }

  /** Reads every page (up to a few thousand items), for a sort by name or size; [stopLoadingAll] goes back to paging. */
  fun loadAll() {
    loadingAll = true
    loadMore()
  }

  fun stopLoadingAll() {
    loadingAll = false
  }

  private fun keep(message: TdApi.Message): Boolean {
    if (message.sendingState is TdApi.MessageSendingStateFailed) return false
    if (index.isIndexMessage(message.id) || XDriveIndex.isIndexDocument(message)) return false
    val kind = XDriveItems.kindOf(message)
    if (kind == XDriveKind.OTHER) {
      // Only things worth keeping (no service messages): in Everything
      val c = message.content
      val keepable = c is TdApi.MessageSticker || c is TdApi.MessageLocation || c is TdApi.MessageVenue || c is TdApi.MessageContact || c is TdApi.MessagePoll
      if (view != XDriveView.ALL || !keepable) return false
    }
    if (!view.accepts(message)) return false
    when (scope) {
      XDriveScope.Unsorted -> if (index.folderOf(message.id) != null) return false
      is XDriveScope.InFolder -> if (index.folderOf(message.id) != scope.folderId) return false
      XDriveScope.Everything -> Unit
    }
    return true
  }

  fun loadMore() {
    if (loading.value || reachedEnd.value || chatId == 0L) return
    loading.value = true
    val gen = generation
    when {
      scope is XDriveScope.InFolder -> loadFolder(gen, scope.folderId)
      view.filters().isNotEmpty() || query.isNotBlank() -> loadSearch(gen)
      else -> loadHistory(gen, 0)
    }
  }

  /** A page couldn't be read (offline, say): what is shown stays, and the next refresh tries again. */
  private fun pageFailed(gen: Int) {
    if (gen != generation) return
    replacing = false
    items.forEach { seen.add(it.id) }
    failed.value = items.isEmpty()
    loading.value = false
    reachedEnd.value = true
    readAll.value = true
  }

  /** A page arrived: [added] what it keeps, [coveredDownTo] the oldest message it read (kept or not). */
  private fun done(gen: Int, added: List<TdApi.Message>, end: Boolean, coveredDownTo: Long = added.minOfOrNull { it.id } ?: Long.MAX_VALUE) {
    if (gen != generation) return
    if (replacing) {
      // One change: the old list becomes the new first page (items that stay keep their place, animateItem moves them)
      replacing = false
      val fresh = added.distinctBy { it.id }
      val byId = fresh.associateBy { it.id }
      // What the new page read (all of it at the end, else down to its oldest message) is replaced; older items stay
      val oldest = if (end) Long.MIN_VALUE else coveredDownTo
      items.removeAll { it.id >= oldest && !byId.containsKey(it.id) }
      for (i in fresh.indices) {
        val at = items.indexOfFirst { it.id == fresh[i].id }
        when {
          at == -1 -> items.add(i.coerceAtMost(items.size), fresh[i])
          at != i -> {
            items.removeAt(at)
            items.add(i.coerceAtMost(items.size), fresh[i])
          }
          else -> items[i] = fresh[i]
        }
      }
      seen.clear()
      items.forEach { seen.add(it.id) }
    } else {
      // Newest first: an item that turns up late (taken out of a folder, say) goes where its date puts it
      for (message in added) {
        if (!seen.add(message.id)) continue
        val last = items.lastOrNull()
        if (last == null || last.id > message.id) {
          items.add(message)
        } else {
          val at = items.indexOfFirst { it.id < message.id }
          items.add(if (at < 0) items.size else at, message)
        }
      }
    }
    version.intValue++
    failed.value = false
    loading.value = false
    reachedEnd.value = end
    if (end || items.size >= LOAD_ALL_MAX) readAll.value = true
    if (loadingAll && !end && items.size < LOAD_ALL_MAX) UI.post { if (gen == generation && loadingAll) loadMore() }
  }

  /**
   * A server search: by kind, by words, or both. Every filter that isn't ahead reads its next page; what all of them
   * have reached is shown, newest first.
   */
  private fun loadSearch(gen: Int) {
    val asked = cursors.filter { !it.end && it.waiting.size < SEARCH_PAGE }
    if (asked.isEmpty()) {
      done(gen, emptyList(), true)
      return
    }
    var left = asked.size
    var error = false
    for (cursor in asked) {
      tdlib.send(TdApi.SearchChatMessages(chatId, null, query.trim(), null, cursor.from, 0, SEARCH_PAGE, cursor.filter), Tdlib.ResultHandler<TdApi.FoundChatMessages> { found, _ ->
        UI.post {
          if (gen != generation) return@post
          if (found == null) {
            error = true
          } else {
            val page = found.messages.filterNotNull()
            page.filterTo(cursor.waiting) { keep(it) }
            cursor.from = found.nextFromMessageId
            cursor.end = found.nextFromMessageId == 0L
            cursor.reached = page.minOfOrNull { it.id } ?: found.nextFromMessageId
          }
          if (--left == 0) {
            if (error) pageFailed(gen) else searched(gen)
          }
        }
      })
    }
  }

  private fun searched(gen: Int) {
    val reached = cursors.filter { !it.end }.maxOfOrNull { it.reached } ?: Long.MIN_VALUE
    val ready = ArrayList<TdApi.Message>()
    for (cursor in cursors) {
      ready.addAll(cursor.waiting.filter { it.id >= reached })
      cursor.waiting.removeAll { it.id >= reached }
    }
    ready.sortByDescending { it.id }
    done(gen, ready, cursors.all { it.end }, reached)
    // Few of a page fit this view: read on until there is a screenful
    if (gen == generation && !reachedEnd.value && items.size < 30 && ready.size < 10) loadMore()
  }

  /** The history, newest first, keeping what fits (everything, notes, unsorted). */
  private fun loadHistory(gen: Int, depth: Int) {
    tdlib.send(TdApi.GetChatHistory(chatId, fromId, 0, 100, false), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
      UI.post {
        if (gen != generation) return@post
        if (result == null) {
          pageFailed(gen)
          return@post
        }
        val messages = result.messages.filterNotNull()
        var oldest = fromId
        var fresh = 0
        val kept = ArrayList<TdApi.Message>()
        for (message in messages) {
          if (message.id == fromId) continue
          fresh++
          if (oldest == 0L || message.id < oldest) oldest = message.id
          if (!seen.contains(message.id) && keep(message)) kept.add(message)
        }
        fromId = oldest
        val end = fresh == 0
        done(gen, kept, end, oldest)
        if (!end && kept.size < 15 && depth < 20) {
          loading.value = true
          loadHistory(gen, depth + 1)
        }
      }
    })
  }

  /** A folder: its messages by id from the index, a page at a time (deleted ones are dropped from it). */
  private fun loadFolder(gen: Int, folderId: String) {
    index.load {
      if (gen != generation) return@load
      val rest = index.messagesIn(folderId).filter { folderFrom == 0L || it < folderFrom }
      if (rest.isEmpty()) {
        done(gen, emptyList(), true)
        return@load
      }
      val ids = rest.take(FOLDER_PAGE).toLongArray()
      tdlib.send(TdApi.GetMessages(chatId, ids), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
        UI.post {
          if (gen != generation) return@post
          val found = result?.messages
          if (found == null || found.size != ids.size) {
            pageFailed(gen)
            return@post
          }
          folderFrom = ids.last()
          val missing = ArrayList<Long>()
          val list = ArrayList<TdApi.Message>()
          for (i in ids.indices) {
            folderRead.add(ids[i])
            val message = found[i]
            if (message == null) {
              missing.add(ids[i])
            } else if (keep(message) && XDriveItems.matches(message, query)) {
              list.add(message)
            }
          }
          done(gen, list, rest.size <= ids.size, ids.last())
          if (missing.isNotEmpty()) index.forget(missing)
          // A search in the folder keeps few of a page: read on until there is a screenful
          if (gen == generation && !reachedEnd.value && items.size < 30) loadMore()
        }
      })
    }
  }

  private fun scheduleReload() {
    if (reloadPosted) return
    reloadPosted = true
    UI.post({
      reloadPosted = false
      if (attached) refresh()
    }, 600)
  }

  // Saved Messages changed (TDLib thread)

  override fun onNewMessage(message: TdApi.Message) {
    if (message.sendingState == null) UI.post { if (attached) scheduleReload() }
  }

  override fun onMessageSendSucceeded(message: TdApi.Message, oldMessageId: Long) {
    UI.post { if (attached) scheduleReload() }
  }

  override fun onMessagesDeleted(chatId: Long, messageIds: LongArray) {
    UI.post {
      if (!attached) return@post
      val ids = messageIds.toHashSet()
      if (items.removeAll { ids.contains(it.id) }) version.intValue++
    }
  }

  override fun onMessageContentChanged(chatId: Long, messageId: Long, newContent: TdApi.MessageContent) {
    UI.post { if (attached && items.any { it.id == messageId }) scheduleReload() }
  }
}
