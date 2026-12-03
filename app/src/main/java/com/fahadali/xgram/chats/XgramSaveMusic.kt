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
package com.fahadali.xgram.chats

import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import android.widget.Toast
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.BaseActivity
import org.thunderdog.challegram.R
import org.thunderdog.challegram.U
import org.thunderdog.challegram.core.Background
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.util.Permissions
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

/**
 * XGram: Save to Music for a song (the music player's menu, profile music's download button). Telegram keeps a song's
 * name and artist beside its file, and the file itself often has none (profile songs are named by a number), so music
 * apps showed a number and "Unknown artist". The copy in Music is named "Artist - Song", and an MP3 without a song
 * name in its own tags gets an ID3 tag with the name and artist.
 */
object XgramSaveMusic {
  private const val TAG = "XgramSaveMusic"

  @JvmStatic
  fun save(context: BaseActivity, tdlib: Tdlib, audio: TdApi.Audio) {
    if (context.permissions().requestWriteExternalStorage(Permissions.WriteType.DOWNLOADS) { granted ->
        if (granted) {
          save(context, tdlib, audio)
        }
      }) {
      return
    }
    val local = audio.audio.local
    if (local == null || !local.isDownloadingCompleted) {
      UI.showToast(Lang.getString(R.string.XgramProfileMusicDownloading), Toast.LENGTH_SHORT)
    }
    tdlib.send(TdApi.DownloadFile(audio.audio.id, 32, 0, 0, true)) { file, error ->
      val path = file?.local?.path
      if (error != null || path.isNullOrEmpty() || file.local?.isDownloadingCompleted != true) {
        Log.w(TAG, "download: ${error?.code} ${error?.message}")
        UI.post { UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT) }
        return@send
      }
      Background.instance().post {
        val saved = runCatching { write(File(path), audio) }.onFailure { Log.w(TAG, "save", it) }.getOrNull()
        UI.post {
          if (saved != null) {
            UI.showToast(Lang.getString(R.string.DownloadedToPath, saved.path), Toast.LENGTH_LONG)
          } else {
            UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT)
          }
        }
      }
    }
  }

  private fun write(source: File, audio: TdApi.Audio): File {
    val title = audio.title?.trim().orEmpty()
    val performer = audio.performer?.trim().orEmpty()
    val fileName = audio.fileName?.trim().orEmpty()
    var extension = fileName.substringAfterLast('.', "").lowercase()
    if (extension.isEmpty() || extension.length > 5) {
      extension = when (audio.mimeType) {
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/ogg" -> "ogg"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/wav", "audio/x-wav" -> "wav"
        else -> "mp3"
      }
    }
    val base = when {
      title.isNotEmpty() && performer.isNotEmpty() -> "$performer - $title"
      title.isNotEmpty() -> title
      fileName.isNotEmpty() -> fileName.substringBeforeLast('.')
      else -> "Song"
    }.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").take(120)
    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    dir.mkdirs()
    val dest = U.newFile(dir, base, extension)
    val tag = if (extension == "mp3" && title.isNotEmpty()) id3(title, performer) else null
    FileInputStream(source).use { input ->
      FileOutputStream(dest).use { output ->
        if (tag != null && !hasTitle(source)) {
          output.write(tag)
          skipId3(input) // the file's own tag had no song name: the new one replaces it
        }
        input.copyTo(output)
      }
    }
    MediaScannerConnection.scanFile(org.thunderdog.challegram.unsorted.AppContext.get(), arrayOf(dest.absolutePath), null, null)
    return dest
  }

  /** Whether the MP3's ID3v2 tag already names the song (then it is kept as it is). */
  private fun hasTitle(file: File): Boolean {
    FileInputStream(file).use { input ->
      val size = id3Size(input) ?: return false
      val tag = ByteArray(minOf(size, 1 shl 20))
      var read = 0
      while (read < tag.size) {
        val n = input.read(tag, read, tag.size - read)
        if (n <= 0) break
        read += n
      }
      val tit2 = "TIT2".toByteArray()
      for (i in 0..read - 4) {
        if (tag[i] == tit2[0] && tag[i + 1] == tit2[1] && tag[i + 2] == tit2[2] && tag[i + 3] == tit2[3]) {
          return true
        }
      }
      return false
    }
  }

  /** Reads a 10-byte ID3v2 header; the size of the tag after it, or null when there is none (the stream is then off). */
  private fun id3Size(input: InputStream): Int? {
    val header = ByteArray(10)
    if (input.read(header) != 10 || header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
      return null
    }
    var size = 0
    for (i in 6..9) {
      size = (size shl 7) or (header[i].toInt() and 0x7f)
    }
    if (header[5].toInt() and 0x10 != 0) {
      size += 10 // footer
    }
    return size
  }

  /** Moves past the file's ID3v2 tag, if it starts with one. */
  private fun skipId3(input: FileInputStream) {
    val channel = input.channel
    val start = channel.position()
    val size = id3Size(input)
    if (size == null) {
      channel.position(start)
    } else {
      channel.position(start + 10 + size)
    }
  }

  /** An ID3v2.3 tag with the song name and artist (UTF-16 text). */
  private fun id3(title: String, performer: String): ByteArray {
    val frames = ByteArrayOutputStream()
    frame(frames, "TIT2", title)
    if (performer.isNotEmpty()) {
      frame(frames, "TPE1", performer)
    }
    val body = frames.toByteArray()
    val size = body.size
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0))
    out.write(byteArrayOf(((size shr 21) and 0x7f).toByte(), ((size shr 14) and 0x7f).toByte(), ((size shr 7) and 0x7f).toByte(), (size and 0x7f).toByte()))
    out.write(body)
    return out.toByteArray()
  }

  private fun frame(out: ByteArrayOutputStream, id: String, text: String) {
    val content = ByteArrayOutputStream()
    content.write(1) // UTF-16 with a byte order mark
    content.write(0xFF)
    content.write(0xFE)
    content.write(text.toByteArray(Charsets.UTF_16LE))
    content.write(0)
    content.write(0)
    val bytes = content.toByteArray()
    out.write(id.toByteArray(Charsets.US_ASCII))
    val n = bytes.size
    out.write(byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte()))
    out.write(byteArrayOf(0, 0))
    out.write(bytes)
  }
}
