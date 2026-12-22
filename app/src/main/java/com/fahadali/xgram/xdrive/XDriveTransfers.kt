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

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.FileUpdateListener
import org.thunderdog.challegram.telegram.MessageListener
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI

/**
 * What is on its way: the items being sent to XDrive (how far each is, and the ones that failed, until they are sent
 * again or removed) and the files being downloaded from it. One per account, kept while the app runs. Main thread.
 */
@Stable
class XDriveTransfers private constructor(private val tdlib: Tdlib) : MessageListener, FileUpdateListener {
  /** An item on its way to XDrive. */
  @Stable
  class Upload(message: TdApi.Message) {
    /** Stays the same while the message's id changes (it failed, it is sent again). */
    val key: Long = message.id
    var message by mutableStateOf(message)
      internal set
    /** 0..1, or below 0: nothing sent yet, or no telling. */
    var progress by mutableFloatStateOf(-1f)
      internal set
    /** Why it failed, or null: it is still going. */
    var error by mutableStateOf<String?>(null)
      internal set
    val id: Long get() = message.id
    val canRetry: Boolean get() = (message.sendingState as? TdApi.MessageSendingStateFailed)?.canRetry == true
  }

  /** A file being downloaded from XDrive. */
  @Stable
  class Download(val fileId: Int) {
    var progress by mutableFloatStateOf(0f)
      internal set
    var loaded by mutableLongStateOf(0L)
      internal set
    internal var cancelled = false
    internal val waiting = ArrayList<(TdApi.File?) -> Unit>()
  }

  /** Newest first. */
  val uploads = mutableStateListOf<Upload>()
  /** By file id. */
  val downloads = mutableStateMapOf<Int, Download>()

  /** Sent a moment ago, not shown as waiting yet. */
  private val settling = java.util.Collections.synchronizedSet(HashSet<Long>())

  private val chatId = tdlib.selfChatId()

  init {
    if (chatId != 0L) tdlib.listeners().subscribeToMessageUpdates(chatId, this)
  }

  /** Those already on their way when XDrive opens (begun in the chat, or before the app was closed). */
  fun refresh() {
    if (chatId == 0L) return
    val found = Tdlib.ResultHandler<TdApi.FoundChatMessages> { result, _ -> UI.post { result?.messages?.forEach { if (it != null) add(it) } } }
    tdlib.send(TdApi.SearchChatMessages(chatId, null, "", null, 0, 0, 100, TdApi.SearchMessagesFilterFailedToSend()), found)
    tdlib.send(TdApi.GetChatHistory(chatId, 0, 0, 50, true), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
      UI.post { result?.messages?.forEach { if (it != null && it.sendingState != null) add(it) } }
    })
  }

  private fun find(messageId: Long): Upload? = uploads.firstOrNull { it.id == messageId }

  private fun add(message: TdApi.Message) {
    if (message.sendingState == null || XDriveIndex.isIndexDocument(message) || find(message.id) != null) return
    val upload = Upload(message)
    (message.sendingState as? TdApi.MessageSendingStateFailed)?.let { upload.error = TD.toErrorString(it.error) }
    val at = uploads.indexOfFirst { it.id < message.id }
    uploads.add(if (at < 0) uploads.size else at, upload)
    XDriveItems.fileOf(message)?.let { file ->
      follow(upload, file)
      tdlib.listeners().addFileListener(file.id, this)
    }
  }

  private fun remove(upload: Upload) {
    uploads.remove(upload)
    XDriveItems.fileOf(upload.message)?.let { file ->
      if (!downloads.containsKey(file.id) && uploads.none { XDriveItems.fileOf(it.message)?.id == file.id }) tdlib.listeners().removeFileListener(file.id, this)
    }
  }

  private fun follow(upload: Upload, file: TdApi.File) {
    val size = maxOf(file.size, file.expectedSize)
    val sent = file.remote?.uploadedSize ?: 0L
    upload.progress = if (size > 0 && sent > 0) (sent.toFloat() / size).coerceIn(0f, 1f) else -1f
  }

  /** Stops it, or removes one that failed. */
  fun cancel(upload: Upload) {
    tdlib.send(TdApi.DeleteMessages(chatId, longArrayOf(upload.id), true), Tdlib.ResultHandler<TdApi.Ok> { _, error ->
      if (error != null) UI.post { UI.showError(error) }
    })
  }

  /** Sends one that failed again, into the folder it was meant for. */
  fun retry(upload: Upload) {
    val index = XDriveIndex.of(tdlib)
    val folder = index.folderWhenSent(upload.id)
    tdlib.send(TdApi.ResendMessages(chatId, longArrayOf(upload.id), null, 0), Tdlib.ResultHandler<TdApi.Messages> { result, error ->
      result?.messages?.forEach { if (it != null) onNewMessage(it) }
      UI.post {
        val sent = result?.messages?.firstOrNull()
        if (sent != null) {
          if (folder != null) index.setFolderWhenSent(longArrayOf(sent.id), folder)
        } else {
          UI.showToast(if (error != null) TD.toErrorString(error) else Lang.getString(R.string.XgramXDriveUploadFailed, XDriveItems.shownTitle(upload.message)), android.widget.Toast.LENGTH_SHORT)
        }
      }
    })
  }

  /** Downloads [file]; [then] gets it once it is here, or null when it failed (the error was shown) or was stopped. */
  fun download(file: TdApi.File, then: (TdApi.File?) -> Unit) {
    if (file.local.isDownloadingCompleted && file.local.path.isNotEmpty()) {
      then(file)
      return
    }
    downloads[file.id]?.let {
      it.waiting.add(then)
      return
    }
    val download = Download(file.id)
    download.waiting.add(then)
    downloads[file.id] = download
    tdlib.listeners().addFileListener(file.id, this)
    tdlib.send(TdApi.DownloadFile(file.id, 32, 0, 0, true), Tdlib.ResultHandler<TdApi.File> { result, error ->
      UI.post {
        downloads.remove(file.id)
        if (uploads.none { XDriveItems.fileOf(it.message)?.id == file.id }) tdlib.listeners().removeFileListener(file.id, this)
        val done = result?.takeIf { it.local.isDownloadingCompleted }
        if (done != null) {
          // The lists keep the message as it was read: the next tap opens it at once
          file.local = done.local
          file.remote = done.remote
          file.size = done.size
          file.expectedSize = done.expectedSize
        } else if (error != null && !download.cancelled) {
          UI.showError(error)
        }
        download.waiting.forEach { it(done) }
      }
    })
  }

  fun stopDownload(fileId: Int) {
    val download = downloads[fileId] ?: return
    download.cancelled = true
    tdlib.send(TdApi.CancelDownloadFile(fileId, false), Tdlib.ResultHandler<TdApi.Ok> { _, _ -> })
  }

  // Updates (TDLib thread)

  override fun onUpdateFile(updateFile: TdApi.UpdateFile) {
    val file = updateFile.file
    UI.post {
      uploads.forEach { if (it.error == null && XDriveItems.fileOf(it.message)?.id == file.id) follow(it, file) }
      downloads[file.id]?.let {
        val size = maxOf(file.size, file.expectedSize)
        it.loaded = file.local.downloadedSize
        it.progress = if (size > 0) (file.local.downloadedSize.toFloat() / size).coerceIn(0f, 1f) else 0f
      }
    }
  }

  /** Also called with what a send returns: Telegram X tells its listeners about new messages only once they are sent. */
  override fun onNewMessage(message: TdApi.Message) {
    if (message.sendingState == null) return
    val file = XDriveItems.fileOf(message)
    if (file != null && file.remote?.isUploadingCompleted != true) {
      UI.post { add(message) }
    } else {
      // Nothing to upload (a note, a copy): there in a moment, and shown as waiting only when it isn't
      val id = message.id
      settling.add(id)
      UI.post({ if (settling.remove(id)) add(message) }, SETTLE_MS)
    }
  }

  override fun onMessageSendSucceeded(message: TdApi.Message, oldMessageId: Long) {
    settling.remove(oldMessageId)
    UI.post { find(oldMessageId)?.let { remove(it) } }
  }

  override fun onMessageSendFailed(message: TdApi.Message, oldMessageId: Long, error: TdApi.Error) {
    settling.remove(oldMessageId)
    UI.post {
      if (XDriveIndex.isIndexDocument(message)) return@post
      val upload = find(oldMessageId)
      if (upload != null) {
        upload.message = message
        upload.error = TD.toErrorString(error)
      } else {
        add(message)
      }
      UI.showToast(Lang.getString(R.string.XgramXDriveUploadFailed, XDriveItems.shownTitle(message)), android.widget.Toast.LENGTH_LONG)
    }
  }

  override fun onMessagesDeleted(chatId: Long, messageIds: LongArray) {
    messageIds.forEach { settling.remove(it) }
    UI.post { messageIds.forEach { id -> find(id)?.let { remove(it) } } }
  }

  private fun release() {
    if (chatId != 0L) tdlib.listeners().unsubscribeFromMessageUpdates(chatId, this)
  }

  companion object {
    private const val SETTLE_MS = 1500L
    private val all = HashMap<Int, XDriveTransfers>()

    @JvmStatic
    fun of(tdlib: Tdlib): XDriveTransfers {
      val known = all[tdlib.id()]
      if (known != null && known.tdlib === tdlib && known.chatId == tdlib.selfChatId()) return known
      known?.release()
      return XDriveTransfers(tdlib).also { all[tdlib.id()] = it }
    }
  }
}
