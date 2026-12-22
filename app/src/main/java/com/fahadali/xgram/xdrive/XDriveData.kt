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

  /** A text to open in its browser rather than to read: a link, with a few words around it at most. */
  fun isMostlyLink(message: TdApi.Message): Boolean {
    val text = (message.content as? TdApi.MessageText)?.text ?: return false
    if (urlOf(message) == null) return false
    var links = 0
    for (entity in text.entities ?: emptyArray()) {
      if (entity.type is TdApi.TextEntityTypeUrl || entity.type is TdApi.TextEntityTypeTextUrl) links += entity.length
    }
    return text.text.length - links <= 100
  }

  /** The words of a text or a caption, null when there are none. */
  fun wordsOf(message: TdApi.Message): String? = XgramMedia.formattedTextOf(message.content)?.text?.takeIf { it.isNotBlank() }

  /** A password, a login, a recovery code: its words stay hidden in the lists (XDrive's settings), a tap shows them. */
  fun isHidden(message: TdApi.Message): Boolean =
    message.content is TdApi.MessageText && com.fahadali.xgram.XgramSettings.instance().xdriveHideSecrets() && XDriveRules.looksSecret(wordsOf(message) ?: "")

  /** [title] as the lists show it: never the words of a hidden one ([isHidden]). */
  fun shownTitle(message: TdApi.Message): String = if (isHidden(message)) Lang.getString(R.string.XgramXDriveHidden) else title(message)

  /** [subtitle] as the lists show it. */
  fun shownSubtitle(message: TdApi.Message): String =
    if (isHidden(message)) Lang.getString(R.string.XgramXDriveHiddenInfo, com.fahadali.xgram.appearance.XgramR6B5Pages.shortDate(message.date.toLong())) else subtitle(message)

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

/** How many messages [XDriveFeed.loadAll] reads at most. */
private const val LOAD_ALL_MAX = 10000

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
  /** Something to show, or known to be empty; it stays so while the list is read again. */
  val settled = mutableStateOf(false)
  /** The last page couldn't be read: a note with Retry ([retry]), under what there is. */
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

  /** Read, but in a folder this list doesn't show (or in none): it comes back at once when that changes (Undo). */
  private val elsewhere = HashMap<Long, TdApi.Message>()
  /** Messages read, shown or not. */
  private var read = 0

  /** One of the view's filters, read page by page on its own; [loadSearch] puts them together by date. */
  private class Cursor(val filter: TdApi.SearchMessagesFilter?) {
    var from = 0L
    var end = false
    /** Its last page couldn't be read: the others go on without it until [retry]. */
    var failed = false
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
    read = 0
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

  /** Reads on after a page that couldn't be read. */
  fun retry() {
    failed.value = false
    reachedEnd.value = false
    cursors.forEach { it.failed = false }
    loadMore()
  }

  /** Reads the list again: what is shown stays until the new first page replaces it. */
  fun refresh() {
    generation++
    rewind()
    replacing = true
    reachedEnd.value = false
    loading.value = false
    loadMore()
  }

  private fun insert(message: TdApi.Message) {
    // Newest first
    val at = items.indexOfFirst { it.id < message.id }
    items.add(if (at < 0) items.size else at, message)
    seen.add(message.id)
  }

  /** The folders changed: what no longer belongs here leaves at once, what does again comes back at once. */
  fun indexChanged() {
    if (scope is XDriveScope.Everything) return
    val gone = items.filter { !inScope(it) }
    val back = elsewhere.values.filter { inScope(it) }
    if (gone.isNotEmpty()) {
      items.removeAll(gone)
      gone.forEach { elsewhere[it.id] = it }
    }
    back.forEach {
      elsewhere.remove(it.id)
      if (items.none { shown -> shown.id == it.id }) insert(it)
    }
    if (gone.isNotEmpty() || back.isNotEmpty()) version.intValue++
    if (scope is XDriveScope.InFolder && index.isLoaded) {
      if (folderFrom == 0L) {
        loadMore() // the folders are known now
        return
      }
      // Put in here from somewhere else; older ones come with the next pages
      val low = if (reachedEnd.value) Long.MIN_VALUE else folderFrom
      val added = index.messagesIn(scope.folderId).filter { it >= low && folderRead.add(it) }
      if (added.isNotEmpty()) loadAdded(added)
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

  /** Belongs in the list; what only its folder keeps out is remembered ([elsewhere]). */
  private fun keep(message: TdApi.Message): Boolean {
    if (!fits(message)) return false
    if (inScope(message)) return true
    elsewhere[message.id] = message
    return false
  }

  private fun inScope(message: TdApi.Message): Boolean = when (scope) {
    XDriveScope.Everything -> true
    XDriveScope.Unsorted -> index.folderOf(message.id) == null
    is XDriveScope.InFolder -> index.folderOf(message.id) == scope.folderId
  }

  private fun fits(message: TdApi.Message): Boolean {
    if (message.sendingState != null) return false // on its way, or it couldn't be sent: over the list (XDriveTransfers)
    if (index.isIndexMessage(message.id) || XDriveIndex.isIndexDocument(message)) return false
    val kind = XDriveItems.kindOf(message)
    if (kind == XDriveKind.OTHER) {
      // Only things worth keeping (no service messages): in Everything
      val c = message.content
      val keepable = c is TdApi.MessageSticker || c is TdApi.MessageLocation || c is TdApi.MessageVenue || c is TdApi.MessageContact || c is TdApi.MessagePoll
      if (view != XDriveView.ALL || !keepable) return false
    }
    return view.accepts(message)
  }

  fun loadMore() {
    if (loading.value || reachedEnd.value || chatId == 0L) return
    if (scope is XDriveScope.InFolder && !index.isLoaded) return // once the folders are known (indexChanged)
    loading.value = true
    val gen = generation
    when {
      scope is XDriveScope.InFolder -> loadFolder(gen, scope.folderId)
      view.filters().isNotEmpty() || query.isNotBlank() -> loadSearch(gen)
      else -> loadHistory(gen, 0)
    }
  }

  /** A page couldn't be read (offline, say): what is shown stays, with a way to try again. */
  private fun pageFailed(gen: Int) {
    if (gen != generation) return
    replacing = false
    items.forEach { seen.add(it.id) }
    failed.value = true
    settled.value = true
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
    if (end || items.isNotEmpty()) settled.value = true
    if (end || read >= LOAD_ALL_MAX) readAll.value = true
    if (loadingAll && !end && read < LOAD_ALL_MAX) UI.post { if (gen == generation && loadingAll) loadMore() }
  }

  /**
   * A server search: by kind, by words, or both. Every filter that isn't ahead reads its next page; what all of them
   * have reached is shown, newest first.
   */
  private fun loadSearch(gen: Int) {
    val asked = cursors.filter { !it.end && !it.failed && it.waiting.size < SEARCH_PAGE }
    if (asked.isEmpty()) {
      done(gen, emptyList(), true)
      return
    }
    var left = asked.size
    for (cursor in asked) {
      tdlib.send(TdApi.SearchChatMessages(chatId, null, query.trim(), null, cursor.from, 0, SEARCH_PAGE, cursor.filter), Tdlib.ResultHandler<TdApi.FoundChatMessages> { found, _ ->
        UI.post {
          if (gen != generation) return@post
          if (found == null) {
            cursor.failed = true
          } else {
            val page = found.messages.filterNotNull()
            read += page.size
            page.filterTo(cursor.waiting) { keep(it) }
            cursor.from = found.nextFromMessageId
            cursor.end = found.nextFromMessageId == 0L
            cursor.reached = page.minOfOrNull { it.id } ?: found.nextFromMessageId
          }
          if (--left == 0) {
            if (cursors.all { it.end || it.failed } && cursors.none { it.end }) pageFailed(gen) else searched(gen)
          }
        }
      })
    }
  }

  private fun searched(gen: Int) {
    if (replacing && cursors.any { it.failed }) {
      pageFailed(gen) // half a list doesn't take the place of a whole one
      return
    }
    // One that couldn't be read doesn't hold the others back: what it has comes in by its date after a retry
    val reached = cursors.filter { !it.end && !it.failed }.maxOfOrNull { it.reached } ?: Long.MIN_VALUE
    val ready = ArrayList<TdApi.Message>()
    for (cursor in cursors) {
      ready.addAll(cursor.waiting.filter { it.id >= reached })
      cursor.waiting.removeAll { it.id >= reached }
    }
    ready.sortByDescending { it.id }
    val broken = cursors.any { it.failed }
    done(gen, ready, cursors.all { it.end || it.failed }, reached)
    if (broken) failed.value = true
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
        read += messages.size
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
    val rest = index.messagesIn(folderId).filter { folderFrom == 0L || it < folderFrom }
    if (rest.isEmpty()) {
      if (folderFrom == 0L) folderFrom = Long.MAX_VALUE // an empty one was read too
      done(gen, emptyList(), true)
      return
    }
    val ids = rest.take(FOLDER_PAGE)
    readIds(gen, ids) { list ->
      folderFrom = ids.last()
      folderRead.addAll(ids)
      read += ids.size
      done(gen, list, rest.size <= ids.size, ids.last())
      // A search in the folder keeps few of a page: read on until there is a screenful
      if (gen == generation && !reachedEnd.value && items.size < 30) loadMore()
    }
  }

  /** Items put into the folder while it is open. */
  private fun loadAdded(ids: List<Long>) {
    val gen = generation
    for (chunk in ids.chunked(FOLDER_PAGE)) {
      readIds(gen, chunk, whenFailed = { folderRead.removeAll(chunk.toSet()) }) { list ->
        val fresh = list.filter { message -> items.none { it.id == message.id } }
        fresh.forEach { insert(it) }
        if (fresh.isNotEmpty()) {
          settled.value = true
          version.intValue++
        }
      }
    }
  }

  private fun readIds(gen: Int, ids: List<Long>, whenFailed: () -> Unit = { pageFailed(gen) }, then: (List<TdApi.Message>) -> Unit) {
    tdlib.send(TdApi.GetMessages(chatId, ids.toLongArray()), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
      UI.post {
        if (gen != generation) return@post
        val found = result?.messages
        if (found == null || found.size != ids.size) {
          whenFailed()
          return@post
        }
        val missing = ids.indices.filter { found[it] == null }.map { ids[it] }
        then(found.filterNotNull().filter { keep(it) && XDriveItems.matches(it, query) })
        if (missing.isNotEmpty()) index.forget(missing)
      }
    })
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
    UI.post {
      if (!attached) return@post
      // In its place as its upload leaves the top; the reload brings whatever else came
      if (query.isEmpty() && settled.value && items.none { it.id == message.id } && keep(message)) {
        insert(message)
        version.intValue++
      }
      scheduleReload()
    }
  }

  override fun onMessagesDeleted(chatId: Long, messageIds: LongArray) {
    UI.post {
      if (!attached) return@post
      val ids = messageIds.toHashSet()
      ids.forEach { elsewhere.remove(it) }
      if (items.removeAll { ids.contains(it.id) }) version.intValue++
    }
  }

  override fun onMessageContentChanged(chatId: Long, messageId: Long, newContent: TdApi.MessageContent) {
    UI.post { if (attached && items.any { it.id == messageId }) scheduleReload() }
  }
}
