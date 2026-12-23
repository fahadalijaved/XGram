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

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.XgramComposeController
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.layout.XgramDragDrop
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.U
import org.thunderdog.challegram.core.Background
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.mediaview.MediaViewController
import org.thunderdog.challegram.mediaview.data.MediaItem
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.player.TGPlayerController
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.telegram.TdlibUi
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.ui.ShareController
import java.io.File

/** What XDrive's items and folders do (opening, sharing, deleting, folders, new notes and uploads). UI thread. */
object XDriveActions {
  private const val REQUEST_FILES = 10081
  private const val REQUEST_MEDIA = 10082

  private fun toast(text: String) = UI.showToast(text, Toast.LENGTH_SHORT)

  /**
   * Opens an item as itself: photos and videos in the viewer, music and voice in the player, a note on its page, links,
   * files in an app. [list] is what the page shows, in its order: the viewer swipes through its photos and videos, and
   * the player goes on with its music.
   */
  fun open(host: XgramComposeHost, message: TdApi.Message, list: List<TdApi.Message>) {
    val c = host.controller
    val tdlib = c.tdlib()
    wanted = 0 // a file still coming doesn't open over this
    when (val content = message.content) {
      is TdApi.MessagePhoto, is TdApi.MessageVideo, is TdApi.MessageAnimation, is TdApi.MessageVideoNote -> openViewer(c, message, list)
      is TdApi.MessageAudio -> playSong(tdlib, message, list)
      is TdApi.MessageVoiceNote -> tdlib.context().player().playPauseMessage(tdlib, message, TrackList(list.filter { it.content is TdApi.MessageVoiceNote }))
      is TdApi.MessageText -> {
        val url = XDriveItems.urlOf(message)
        if (url != null && !XDriveItems.isHidden(message) && XDriveItems.isMostlyLink(message)) {
          tdlib.ui().openUrl(c, url, null)
        } else {
          openNote(host, message.id)
        }
      }
      is TdApi.MessageDocument -> if (TD.isSupportedMusic(content.document)) playSong(tdlib, message, list) else openDocument(host, message, content.document, list)
      else -> showInChat(c, message.id)
    }
  }

  /** The note's own page: to read, copy and edit it. */
  fun openNote(host: XgramComposeHost, messageId: Long) {
    host.open(XgramComposeController.about(host.activity, host.tdlib, XgramPage.XDRIVE_NOTE, messageId.toString()))
  }

  /** Plays a song in XGram's player, or pauses it when it is the one playing; the player goes on with the list's others. */
  private fun playSong(tdlib: Tdlib, message: TdApi.Message, list: List<TdApi.Message>) {
    val song = asSong(message) ?: return
    val songs = list.mapNotNull { if (it.id == message.id) song else asSong(it) }
    tdlib.context().player().playPauseMessage(tdlib, song, TrackList(songs))
  }

  /**
   * The message as the player wants it, null when it isn't a song. Songs put into XDrive are files (originals), which the
   * player doesn't know: their message is given to it as a song's, as the play button of such a file in a chat does. It
   * keeps its id, so the player still finds the message itself (show in chat, forward, deleted).
   */
  private fun asSong(message: TdApi.Message): TdApi.Message? = when (val content = message.content) {
    is TdApi.MessageAudio -> message
    is TdApi.MessageDocument -> if (!TD.isSupportedMusic(content.document)) null else
      TD.newFakeMessage(message.chatId, message.senderId, TdApi.MessageAudio(TD.newFakeAudio(content.document), content.caption)).also {
        it.id = message.id
        it.date = message.date
        it.isOutgoing = message.isOutgoing
        it.canBeSaved = message.canBeSaved
        it.sendingState = message.sendingState
      }
    else -> null
  }

  /** The music (or voice messages) of a list, played one after another; nothing else of Saved Messages gets in between. */
  private class TrackList(private val list: List<TdApi.Message>) : TGPlayerController.PlayListBuilder {
    override fun buildPlayList(fromMessage: TdApi.Message): TGPlayerController.PlayList {
      val tracks = list.sortedBy { it.id } // the player wants older ones first
      val at = tracks.indexOfFirst { it.id == fromMessage.id }
      return if (at >= 0) TGPlayerController.PlayList(tracks, at).setReachedEnds(true, true) else TGPlayerController.PlayList(listOf(fromMessage), 0).setReachedEnds(true, true)
    }

    override fun wouldReusePlayList(fromMessage: TdApi.Message, isReverse: Boolean, hasAltered: Boolean, trackList: List<TdApi.Message>?, playListChatId: Long): Boolean =
      !hasAltered && trackList != null && trackList.size == list.size && list.all { mine -> trackList.any { it.id == mine.id && it.chatId == mine.chatId } }
  }

  /** Whether the viewer can show it as it is: files need a preview (or to be here already) for their size. */
  private fun isViewable(message: TdApi.Message): Boolean = when (val content = message.content) {
    is TdApi.MessagePhoto, is TdApi.MessageVideo, is TdApi.MessageAnimation, is TdApi.MessageVideoNote -> true
    is TdApi.MessageDocument -> MediaItem.isMediaDocument(content.document) && content.document.thumbnail != null
    else -> false
  }

  /** How many photos and videos the viewer gets on each side of the one tapped. */
  private const val VIEWER_SIDE = 100

  private fun openViewer(c: ViewController<*>, message: TdApi.Message, list: List<TdApi.Message>) {
    val all = list.filter { it.id == message.id || isViewable(it) }
    val at = all.indexOfFirst { it.id == message.id }
    val near = if (at < 0) listOf(message) else all.subList((at - VIEWER_SIDE).coerceAtLeast(0), (at + VIEWER_SIDE + 1).coerceAtMost(all.size))
    val items = ArrayList<MediaItem>(near.size)
    var index = -1
    for (other in near) {
      val item = MediaItem.valueOf(c.context(), c.tdlib(), other) ?: continue
      if (other.id == message.id) index = items.size
      items.add(item)
    }
    if (index >= 0) MediaViewController.xgramOpenList(c, items, index) else showInChat(c, message.id)
  }

  /** The file last tapped: only that one opens by itself once it is here. */
  private var wanted = 0

  private fun openDocument(host: XgramComposeHost, message: TdApi.Message, document: TdApi.Document, list: List<TdApi.Message>) {
    val c = host.controller
    if (isViewable(message)) {
      openViewer(c, message, list) // it downloads there, with its progress
      return
    }
    val transfers = XDriveTransfers.of(host.tdlib)
    val file = document.document
    if (transfers.downloads.containsKey(file.id)) {
      transfers.stopDownload(file.id) // tapped again while it comes
      return
    }
    wanted = file.id
    transfers.download(file) { loaded ->
      // Not over another page, or after something else was opened
      if (loaded != null && wanted == file.id && !c.isDestroyed && c.isFocused && !c.isPaused) openLoaded(c, message, document, loaded)
    }
  }

  /** A file in another app (Open in…), also one that a tap opens in XGram: a song, a photo. Downloaded first. */
  fun openInApp(host: XgramComposeHost, message: TdApi.Message) {
    val c = host.controller
    val document = (message.content as? TdApi.MessageDocument)?.document ?: return
    val file = document.document
    wanted = file.id
    XDriveTransfers.of(host.tdlib).download(file) { loaded ->
      if (loaded != null && wanted == file.id && !c.isDestroyed && c.isFocused && !c.isPaused) {
        U.openFile(c, document.fileName, File(loaded.local.path), document.mimeType ?: "", 0)
      }
    }
  }

  private fun openLoaded(c: ViewController<*>, message: TdApi.Message, document: TdApi.Document, file: TdApi.File) {
    val tdlib = c.tdlib()
    val mime = document.mimeType ?: ""
    if (mime.startsWith("image/") || mime.startsWith("video/")) {
      Background.instance().post {
        val item = MediaItem.valueOf(c.context(), tdlib, TdApi.Document(document.fileName, mime, document.minithumbnail, document.thumbnail, file), null)
        c.runOnUiThreadOptional {
          if (item != null) {
            item.setSourceMessageId(message.chatId, message.id)
            MediaViewController.xgramOpenList(c, listOf(item), 0)
          } else {
            U.openFile(c, document.fileName, File(file.local.path), mime, 0)
          }
        }
      }
    } else {
      U.openFile(c, document.fileName, File(file.local.path), mime, 0)
    }
  }

  // Paste

  /** What the clipboard has for XDrive, told from its description alone (reading it shows Android's "pasted" note). */
  enum class Clip(val title: Int) {
    PHOTO(R.string.XgramXDrivePastePhoto), VIDEO(R.string.XgramXDrivePasteVideo), FILE(R.string.XgramXDrivePasteFile), TEXT(R.string.XgramXDrivePasteText)
  }

  private fun clipboard(host: XgramComposeHost): ClipboardManager? = host.activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

  fun clip(host: XgramComposeHost): Clip? {
    val description = try { clipboard(host)?.primaryClipDescription } catch (t: Throwable) { null } ?: return null
    val types = (0 until description.mimeTypeCount).map { description.getMimeType(it) ?: "" }
    return when {
      types.any { it.startsWith("image/") } -> Clip.PHOTO
      types.any { it.startsWith("video/") } -> Clip.VIDEO
      types.any { it.isNotEmpty() && (!it.startsWith("text/") || it == ClipDescription.MIMETYPE_TEXT_URILIST) } -> Clip.FILE
      types.any { it.startsWith("text/") } -> Clip.TEXT
      else -> null
    }
  }

  /** What is on the clipboard into XDrive, at once: photos and files as files, a text as a note. */
  fun paste(host: XgramComposeHost, folderId: String?) {
    val clip = try { clipboard(host)?.primaryClip } catch (t: Throwable) { null }
    if (clip == null || clip.itemCount == 0) {
      toast(Lang.getString(R.string.XgramXDrivePasteFailed))
      return
    }
    val uris = ArrayList<Uri>()
    val text = StringBuilder()
    for (i in 0 until clip.itemCount) {
      val item = clip.getItemAt(i)
      if (isFile(item)) {
        uris.add(item.uri)
      } else {
        val words = item.text ?: item.uri?.toString()
        if (!words.isNullOrBlank()) {
          if (text.isNotEmpty()) text.append('\n')
          text.append(words)
        }
      }
    }
    if (uris.isNotEmpty()) receive(host.tdlib, uris, clip.description, clip, folderId)
    if (text.isNotBlank()) sendNote(host.tdlib, text.toString(), folderId)
    if (uris.isEmpty() && text.isBlank()) toast(Lang.getString(R.string.XgramXDrivePasteFailed))
  }

  /** A clip's item with a file behind it, not just words. */
  fun isFile(item: ClipData.Item): Boolean = item.uri != null && ContentResolver.SCHEME_CONTENT.equals(item.uri.scheme, ignoreCase = true)

  /** Pasted or dropped files into XDrive ([holder]: what the right to read them hangs on). */
  fun receive(tdlib: Tdlib, uris: List<Uri>, description: ClipDescription?, holder: Any?, folderId: String?) {
    XgramDragDrop.copyPasted(uris, description, holder) { files ->
      if (files.isEmpty()) toast(Lang.getString(R.string.XgramXDrivePasteFailed))
      for (file in files) {
        if (!TD.xgramRefuseOversize(tdlib, file.name, file.length())) {
          send(tdlib, TdApi.InputMessageDocument(TdApi.InputDocument(TD.createInputFile(file.path), null, true), null), folderId)
        }
      }
    }
  }

  // Copy, and save to the phone

  /**
   * [messages] onto the clipboard: photos, videos and files as themselves (downloaded first when they aren't here), notes
   * as text; only notes: their words together.
   */
  fun copy(host: XgramComposeHost, messages: List<TdApi.Message>) {
    val sorted = messages.sortedBy { it.id }
    val files = sorted.filter { canSaveToPhone(it) }
    if (files.isEmpty()) {
      wordsOf(sorted)?.let { UI.copyText(it, R.string.CopiedText) }
      return
    }
    val uris = HashMap<Long, Uri>()
    var left = files.size
    for (message in files) {
      val file = XDriveItems.fileOf(message)
      val then: (TdApi.File?) -> Unit = { loaded ->
        if (loaded != null) U.contentUriFromFile(File(loaded.local.path))?.let { uris[message.id] = it }
        if (--left == 0) copyFiles(host, sorted, uris)
      }
      if (file != null) XDriveTransfers.of(host.tdlib).download(file, then) else then(null)
    }
  }

  private fun copyFiles(host: XgramComposeHost, messages: List<TdApi.Message>, uris: Map<Long, Uri>) {
    if (uris.isEmpty()) {
      toast(Lang.getString(R.string.XgramXDriveCopyFailed))
      return
    }
    val resolver = host.activity.contentResolver
    val types = LinkedHashSet<String>()
    val items = ArrayList<ClipData.Item>()
    for (message in messages) {
      val uri = uris[message.id]
      if (uri != null) {
        types.add(resolver.getType(uri) ?: "application/octet-stream")
        items.add(ClipData.Item(uri))
      } else if (message.content is TdApi.MessageText) {
        val words = XDriveItems.wordsOf(message) ?: continue
        types.add(ClipDescription.MIMETYPE_TEXT_PLAIN)
        items.add(ClipData.Item(words))
      }
    }
    val clip = ClipData(ClipDescription(Lang.getString(R.string.XgramXDrive), types.toTypedArray()), items[0])
    for (i in 1 until items.size) clip.addItem(items[i])
    try {
      clipboard(host)?.setPrimaryClip(clip)
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(Lang.getString(R.string.XgramXDriveCopied)) // Android 13 and later say so themselves
    } catch (t: Throwable) {
      toast(Lang.getString(R.string.XgramXDriveCopyFailed))
    }
  }

  /** The words of [messages], in the order they were saved, or null: none has any. */
  fun wordsOf(messages: Collection<TdApi.Message>): String? =
    messages.sortedBy { it.id }.mapNotNull { XDriveItems.wordsOf(it) }.takeIf { it.isNotEmpty() }?.joinToString("\n\n")

  fun canSaveToPhone(message: TdApi.Message): Boolean = when (message.content) {
    is TdApi.MessagePhoto, is TdApi.MessageVideo, is TdApi.MessageAnimation, is TdApi.MessageVideoNote, is TdApi.MessageDocument, is TdApi.MessageAudio, is TdApi.MessageVoiceNote -> true
    else -> false
  }

  /** Photos and videos into the gallery, files into Downloads; what isn't on the phone yet is downloaded first. */
  fun saveToPhone(host: XgramComposeHost, messages: List<TdApi.Message>) {
    val tdlib = host.tdlib
    val activity = host.activity
    val list = messages.filter { canSaveToPhone(it) }
    if (list.isEmpty()) {
      toast(Lang.getString(R.string.XgramXDriveNothingToSave))
      return
    }
    val ready = ArrayList<TD.DownloadedFile>()
    var left = list.size
    for (message in list) {
      val file = XDriveItems.fileOf(message)
      val then: (TdApi.File?) -> Unit = { loaded ->
        if (loaded != null) downloaded(tdlib, message, loaded)?.let { ready.add(it) }
        if (--left == 0 && ready.isNotEmpty()) TD.saveFiles(activity, ready)
      }
      if (file != null) XDriveTransfers.of(tdlib).download(file, then) else then(null)
    }
  }

  private fun downloaded(tdlib: Tdlib, message: TdApi.Message, file: TdApi.File): TD.DownloadedFile? = when (val content = message.content) {
    is TdApi.MessagePhoto -> TD.DownloadedFile.valueOfPhoto(tdlib, file, false)
    is TdApi.MessageVideo -> TD.DownloadedFile(tdlib, file, content.video.mimeType, TdApi.FileTypeVideo())
    is TdApi.MessageAnimation -> TD.DownloadedFile(tdlib, file, content.animation.mimeType, TdApi.FileTypeAnimation())
    is TdApi.MessageVideoNote -> TD.DownloadedFile(tdlib, file, "video/mp4", TdApi.FileTypeVideo())
    is TdApi.MessageDocument -> TD.DownloadedFile(tdlib, file, content.document.mimeType, TdApi.FileTypeDocument())
    is TdApi.MessageAudio -> TD.DownloadedFile(tdlib, file, content.audio.mimeType, TdApi.FileTypeAudio())
    is TdApi.MessageVoiceNote -> TD.DownloadedFile(tdlib, file, content.voiceNote.mimeType, TdApi.FileTypeVoiceNote())
    else -> null
  }

  /** The message in Saved Messages itself (past XDrive's routing). */
  fun showInChat(c: ViewController<*>, messageId: Long) {
    val tdlib = c.tdlib()
    val chatId = tdlib.selfChatId()
    val params = TdlibUi.ChatOpenParameters().keepStack().xgramSkipDriveRouting()
    if (messageId != 0L) {
      params.highlightMessage(tgx.td.MessageId(chatId, messageId)).ensureHighlightAvailable()
    }
    tdlib.ui().openChat(c, chatId, params)
  }

  fun share(c: ViewController<*>, messages: List<TdApi.Message>) {
    if (messages.isEmpty()) return
    val share = ShareController(c.context(), c.tdlib())
    share.setArguments(ShareController.Args(messages.sortedBy { it.id }.toTypedArray()))
    share.show()
  }

  fun delete(host: XgramComposeHost, messages: List<TdApi.Message>, after: () -> Unit) {
    if (messages.isEmpty()) return
    val tdlib = host.tdlib
    val text = if (messages.size == 1) Lang.getString(R.string.XgramXDriveDeleteOne) else Lang.getString(R.string.XgramXDriveDeleteMany, Lang.plural(R.string.xMessages, messages.size.toLong()))
    host.confirm(ConfirmSpec(text = text, confirm = Lang.getString(R.string.Delete), destructive = true) {
      tdlib.send(TdApi.DeleteMessages(tdlib.selfChatId(), messages.map { it.id }.toLongArray(), true), Tdlib.ResultHandler<TdApi.Ok> { _, error ->
        if (error != null) UI.post { UI.showError(error) }
      })
      after()
    })
  }

  /** A folder for [messageIds] (one from the list, or a new one): [onChosen] gets its id. */
  fun chooseFolder(host: XgramComposeHost, messageIds: LongArray, onChosen: (String) -> Unit) {
    val index = XDriveIndex.of(host.tdlib)
    index.load {
      val folders = index.folders()
      val newKey = "\u0000new"
      val options = ArrayList<Pair<String, String>>()
      for (folder in folders) options.add(Pair(folder.name, folder.id))
      options.add(Pair(Lang.getString(R.string.XgramXDriveNewFolder) + "…", newKey))
      // Checked only when all of them are in that folder: a choice that is checked does nothing, and a mixed selection
      // still has to be able to go into the folder one of them is in
      val first = messageIds.firstOrNull()?.let { index.folderOf(it) }
      val current = if (first != null && messageIds.all { index.folderOf(it) == first }) first else ""
      host.choose(ChoiceSpec(title = Lang.getString(R.string.XgramXDriveChooseFolder), options = options, selected = current) { id ->
        if (id == newKey) {
          newFolder(host) { folder -> onChosen(folder.id) }
        } else if (index.findFolder(id) != null) {
          onChosen(id)
        }
      })
    }
  }

  fun newFolder(host: XgramComposeHost, after: ((XDriveIndex.Folder) -> Unit)? = null) {
    val index = XDriveIndex.of(host.tdlib)
    index.load { askFolder(host, index, after) }
  }

  private fun askFolder(host: XgramComposeHost, index: XDriveIndex, after: ((XDriveIndex.Folder) -> Unit)?) {
    host.prompt(PromptSpec(title = Lang.getString(R.string.XgramXDriveNewFolder), hint = Lang.getString(R.string.XgramXDriveFolderName), confirm = Lang.getString(R.string.XgramXDriveCreate)) { text ->
      val name = text.trim()
      when {
        name.isEmpty() -> Unit
        index.findFolderByName(name) != null -> toast(Lang.getString(R.string.XgramXDriveFolderExists, name))
        else -> {
          val folder = index.createFolder(name, XDriveIcons.keyForName(name))
          after?.invoke(folder)
        }
      }
    })
  }

  fun renameFolder(host: XgramComposeHost, folder: XDriveIndex.Folder) {
    val index = XDriveIndex.of(host.tdlib)
    host.prompt(PromptSpec(title = Lang.getString(R.string.XgramXDriveRename), hint = Lang.getString(R.string.XgramXDriveFolderName), initial = folder.name) { text ->
      val name = text.trim()
      val existing = if (name.isEmpty()) null else index.findFolderByName(name)
      when {
        name.isEmpty() -> Unit
        existing != null && existing.id != folder.id -> toast(Lang.getString(R.string.XgramXDriveFolderExists, name))
        else -> index.renameFolder(folder.id, name)
      }
    })
  }

  fun deleteFolder(host: XgramComposeHost, folder: XDriveIndex.Folder, after: () -> Unit) {
    host.confirm(ConfirmSpec(text = Lang.getString(R.string.XgramXDriveDeleteFolderConfirm, folder.name), confirm = Lang.getString(R.string.XgramXDriveDeleteFolder), destructive = true) {
      XDriveIndex.of(host.tdlib).deleteFolder(folder.id)
      after()
    })
  }

  /** A new note, on its own page; it goes into [folderId] when one is shown. */
  fun newNote(host: XgramComposeHost, folderId: String?) {
    host.open(XgramComposeController.about(host.activity, host.tdlib, XgramPage.XDRIVE_NOTE, NEW_NOTE + (folderId ?: "")))
  }

  /** The note page's data for a new note, before the id of the folder it goes into (if any). */
  const val NEW_NOTE = "new:"

  /** A text into XDrive (in parts when it is longer than one message can be). */
  fun sendNote(tdlib: Tdlib, text: String, folderId: String?) {
    val content = TdApi.InputMessageText(TdApi.FormattedText(text.trim(), emptyArray()), null, false)
    for (part in TD.explodeText(content, tdlib.maxMessageTextLength())) send(tdlib, part, folderId)
  }

  private fun sendOptions() = TdApi.MessageSendOptions(null, true, false, false, false, 0, false, null, 0, 0, false)

  private fun send(tdlib: Tdlib, content: TdApi.InputMessageContent, folderId: String?) {
    val transfers = XDriveTransfers.of(tdlib)
    tdlib.send(TdApi.SendMessage(tdlib.selfChatId(), null, null, sendOptions(), null, content), Tdlib.ResultHandler<TdApi.Message> { message, error ->
      if (message != null) transfers.onNewMessage(message) // here, before its next update can come
      UI.post {
        if (message == null) {
          if (error != null) UI.showError(error)
        } else if (folderId != null) {
          XDriveIndex.of(tdlib).setFolderWhenSent(longArrayOf(message.id), folderId)
        }
      }
    })
  }

  /**
   * The system's picker for files ([media]: photos and videos); they go to XDrive as files (originals). How far they
   * are shows over the list ([XDriveTransfers]).
   */
  fun upload(host: XgramComposeHost, media: Boolean, folderId: String?) {
    val activity = host.activity
    val tdlib = host.tdlib
    val request = if (media) REQUEST_MEDIA else REQUEST_FILES
    val intent = if (media && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 100)
    } else {
      Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(if (media) "*/*" else "*/*")
        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).also { if (media) it.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*")) }
    }
    activity.putActivityResultHandler(request) { _, resultCode, data ->
      if (resultCode != Activity.RESULT_OK || data == null) return@putActivityResultHandler
      val uris = LinkedHashSet<Uri>()
      data.data?.let { uris.add(it) }
      val clip: ClipData? = data.clipData
      if (clip != null) for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
      if (uris.isEmpty()) return@putActivityResultHandler
      Background.instance().post {
        val contents = uris.map { uri ->
          TdApi.InputMessageDocument(TdApi.InputDocument(TD.createInputFile(uri.toString()), null, true), null)
        }
        UI.post {
          for (content in contents) send(tdlib, content, folderId)
        }
      }
    }
    try {
      activity.startActivityForResult(intent, request)
    } catch (t: Throwable) {
      toast(Lang.getString(R.string.NoFilePicker))
    }
  }
}
