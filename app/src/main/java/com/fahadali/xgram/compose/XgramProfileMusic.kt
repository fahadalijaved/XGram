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
package com.fahadali.xgram.compose

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import org.thunderdog.challegram.core.Background
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.Strings
import org.thunderdog.challegram.tool.UI

/**
 * XGram: profile music (Telegram). People can put songs on their profile; the profile shows the first one and its row
 * opens them all here, in an M3E dialog: a tap plays a song (downloaded first, then played in the dialog; one at a
 * time, and closing the dialog stops it). On your own list each song has rename and remove buttons. Songs are added
 * from an audio file in any chat (its menu's Add to profile, [add]) or from the phone (with a name and artist to edit).
 */
object XgramProfileMusic {
  /** "Title – Performer" of a song, or its file name. */
  @JvmStatic
  fun name(audio: TdApi.Audio?): String {
    if (audio == null) {
      return ""
    }
    val title = audio.title?.trim().orEmpty()
    val performer = audio.performer?.trim().orEmpty()
    return when {
      title.isNotEmpty() && performer.isNotEmpty() -> "$title – $performer"
      title.isNotEmpty() -> title
      performer.isNotEmpty() -> performer
      else -> audio.fileName.orEmpty()
    }
  }

  /** Adds an audio message's song to the top of your profile music. */
  @JvmStatic
  fun add(tdlib: Tdlib, message: TdApi.Message?) {
    val content = message?.content as? TdApi.MessageAudio ?: return
    val audio = content.audio
    val remoteId = audio.audio?.remote?.id
    if (remoteId.isNullOrEmpty()) {
      UI.showToast(R.string.XgramProfileMusicFailed, Toast.LENGTH_SHORT)
      return
    }
    addInput(tdlib, TdApi.InputAudio(TdApi.InputFileRemote(remoteId), null, audio.duration, audio.title.orEmpty(), audio.performer.orEmpty()))
  }

  private fun addInput(tdlib: Tdlib, input: TdApi.InputAudio) {
    tdlib.send(TdApi.AddProfileAudio(input)) { _, error ->
      UI.post {
        if (error != null) {
          Log.w("XgramProfileMusic", "AddProfileAudio: ${error.code} ${error.message}")
          UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_LONG)
        } else {
          UI.showToast(Lang.getString(R.string.XgramProfileMusicAdded), Toast.LENGTH_SHORT)
        }
      }
    }
  }

  /** Opens a user's profile music (yours: with remove buttons). */
  @JvmStatic
  fun open(c: ViewController<*>, userId: Long) {
    val tdlib = c.tdlib()
    val context: Context = c.context()
    val self = tdlib.isSelfUserId(userId)
    tdlib.send(TdApi.GetUserProfileAudios(userId, 0, 100)) { result, error ->
      UI.post {
        if (error != null || result == null) {
          UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT)
          return@post
        }
        if (result.audios.isEmpty() && !self) {
          UI.showToast(Lang.getString(if (self) R.string.XgramProfileMusicNoneSelf else R.string.XgramProfileMusicNone), Toast.LENGTH_LONG)
          return@post
        }
        val player = Player(tdlib)
        val shown = XgramR5ChatPickers.show(context) { dismiss ->
          Content(tdlib, result.audios.toList(), self, player, dismiss, onAddFromPhone = { addFromPhone(c) }, onEdit = { audio, after -> edit(c, audio, after) })
        }
        if (!shown) {
          player.stop()
        }
      }
    }
  }

  private const val REQUEST_PICK = 10092

  /**
   * Add from phone: the system's file picker for an audio file, copied into the app's cache (TDLib uploads from a
   * path), its title, artist and length read from its tags, then added to the top of your profile music.
   */
  @JvmStatic
  fun addFromPhone(c: ViewController<*>) {
    val activity = c.context()
    val tdlib = c.tdlib()
    val intent = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
    activity.putActivityResultHandler(REQUEST_PICK) { _, resultCode, data ->
      val uri = data?.data
      if (resultCode != Activity.RESULT_OK || uri == null) {
        return@putActivityResultHandler
      }
      Background.instance().post {
        val input = runCatching { readPicked(activity, uri) }.onFailure { Log.w("XgramProfileMusic", "read", it) }.getOrNull()
        UI.post {
          if (input == null) {
            UI.showToast(Lang.getString(R.string.XgramProfileMusicUnreadable), Toast.LENGTH_LONG)
          } else {
            // the name and artist from its tags, to change before it goes on the profile
            showDetails(activity, R.string.XgramProfileMusicAddTitle, R.string.XgramProfileMusicAddSave, input.title, input.performer) { title, performer ->
              input.title = title
              input.performer = performer
              UI.showToast(Lang.getString(R.string.XgramProfileMusicUploading), Toast.LENGTH_SHORT)
              addInput(tdlib, input)
            }
          }
        }
      }
    }
    try {
      activity.startActivityForResult(intent, REQUEST_PICK)
    } catch (t: Throwable) {
      UI.showToast(R.string.NoFilePicker, Toast.LENGTH_SHORT)
    }
  }

  private fun readPicked(context: Context, uri: Uri): TdApi.InputAudio {
    var name = "song"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        cursor.getString(0)?.let { if (it.isNotBlank()) name = it }
      }
    }
    val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val dir = File(context.cacheDir, "xgram_profile_music").apply { mkdirs() }
    dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000L }?.forEach { it.delete() } // older picks
    val file = File(dir, "${System.currentTimeMillis()}_$safeName")
    context.contentResolver.openInputStream(uri).use { input ->
      requireNotNull(input)
      FileOutputStream(file).use { output -> input.copyTo(output) }
    }
    var title = ""
    var performer = ""
    var duration = 0
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(file.absolutePath)
      title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().trim()
      performer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
      duration = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
    } catch (t: Throwable) {
      Log.w("XgramProfileMusic", "tags", t)
    } finally {
      runCatching { retriever.release() }
    }
    if (title.isEmpty()) {
      title = name.substringBeforeLast('.')
    }
    return TdApi.InputAudio(TdApi.InputFileLocal(file.absolutePath), null, duration, title.take(64), performer.take(64))
  }

  /**
   * Rename a song on your profile. Telegram keeps a song's name and artist with its file, so the song goes up again
   * as a new copy with the new ones (from TDLib's downloaded file, copied so it isn't taken for the same file), takes
   * the old one's place in the list, and the old one is removed.
   */
  private fun edit(c: ViewController<*>, audio: TdApi.Audio, afterFileId: Int) {
    val context: Context = c.context()
    val tdlib = c.tdlib()
    showDetails(context, R.string.XgramProfileMusicEdit, R.string.Save, audio.title.orEmpty(), audio.performer.orEmpty()) { title, performer ->
      if (title == audio.title.orEmpty().trim() && performer == audio.performer.orEmpty().trim()) {
        return@showDetails
      }
      UI.showToast(Lang.getString(R.string.XgramProfileMusicSaving), Toast.LENGTH_SHORT)
      val oldFileId = audio.audio.id
      tdlib.send(TdApi.DownloadFile(oldFileId, 32, 0, 0, true)) { file, error ->
        val path = file?.local?.path
        if (error != null || path.isNullOrEmpty() || file.local?.isDownloadingCompleted != true) {
          failed("download", error)
          return@send
        }
        Background.instance().post {
          val copy = runCatching {
            val dir = File(context.cacheDir, "xgram_profile_music").apply { mkdirs() }
            val name = audio.fileName.orEmpty().ifBlank { "song.mp3" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            File(path).copyTo(File(dir, "${System.currentTimeMillis()}_$name"), overwrite = true)
          }.onFailure { Log.w("XgramProfileMusic", "copy", it) }.getOrNull()
          if (copy == null) {
            failed("copy", null)
            return@post
          }
          val input = TdApi.InputAudio(TdApi.InputFileLocal(copy.absolutePath), null, audio.duration, title, performer)
          tdlib.send(TdApi.AddProfileAudio(input)) { _, addError ->
            if (addError != null) {
              failed("add", addError)
              return@send
            }
            tdlib.send(TdApi.RemoveProfileAudio(oldFileId)) { _, _ -> }
            if (afterFileId == 0) {
              UI.post { UI.showToast(Lang.getString(R.string.XgramProfileMusicSaved), Toast.LENGTH_SHORT) }
              return@send
            }
            // the new copy went to the top: back to where the song was
            tdlib.send(TdApi.GetUserProfileAudios(tdlib.myUserId(), 0, 1)) { list, _ ->
              val newId = list?.audios?.firstOrNull()?.audio?.id
              if (newId != null) {
                tdlib.send(TdApi.SetProfileAudioPosition(newId, afterFileId)) { _, _ -> }
              }
              UI.post { UI.showToast(Lang.getString(R.string.XgramProfileMusicSaved), Toast.LENGTH_SHORT) }
            }
          }
        }
      }
    }
  }

  /** Saves a song to the phone's Downloads, named after the song. */
  private fun download(tdlib: Tdlib, audio: TdApi.Audio) {
    UI.showToast(Lang.getString(R.string.XgramProfileMusicDownloading), Toast.LENGTH_SHORT)
    tdlib.send(TdApi.DownloadFile(audio.audio.id, 32, 0, 0, true)) { file, error ->
      val path = file?.local?.path
      if (error != null || path.isNullOrEmpty() || file.local?.isDownloadingCompleted != true) {
        failed("download", error)
        return@send
      }
      val fileName = audio.fileName.orEmpty()
      val extension = fileName.substringAfterLast('.', "").ifEmpty { "mp3" }
      val songName = name(audio).ifBlank { fileName.substringBeforeLast('.') }.ifBlank { "song" }
      val displayName = "$songName.$extension".replace(Regex("[\\\\/:*?\"<>|]"), "_")
      UI.post {
        org.thunderdog.challegram.data.TD.saveToDownloads(File(path), audio.mimeType.orEmpty().ifEmpty { "audio/mpeg" }, displayName)
        UI.showToast(Lang.getString(R.string.XgramProfileMusicDownloaded), Toast.LENGTH_SHORT)
      }
    }
  }

  private fun failed(step: String, error: TdApi.Error?) {
    Log.w("XgramProfileMusic", "$step: ${error?.code} ${error?.message}")
    UI.post { UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_LONG) }
  }

  /** A song's name and artist to edit: [onSave] gets them trimmed (the name can't be empty). */
  private fun showDetails(context: Context, titleRes: Int, saveRes: Int, title: String, performer: String, onSave: (String, String) -> Unit) {
    XgramR5ChatPickers.show(context) { dismiss ->
      DetailsContent(Lang.getString(titleRes), Lang.getString(saveRes), title, performer, dismiss, onSave)
    }
  }

  @Composable
  private fun DetailsContent(heading: String, saveLabel: String, initialTitle: String, initialPerformer: String, dismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf(initialTitle.take(64)) }
    var performer by remember { mutableStateOf(initialPerformer.take(64)) }
    Surface(
      modifier = Modifier
        .widthIn(max = 440.dp)
        .padding(horizontal = 24.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(heading, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
          value = title,
          onValueChange = { if (it.length <= 64) title = it },
          label = { Text(Lang.getString(R.string.XgramProfileMusicSongName)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = performer,
          onValueChange = { if (it.length <= 64) performer = it },
          label = { Text(Lang.getString(R.string.XgramProfileMusicArtist)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
          Spacer(Modifier.weight(1f))
          TextButton(onClick = dismiss) { Text(Lang.getString(R.string.Cancel)) }
          TextButton(enabled = title.isNotBlank(), onClick = {
            dismiss()
            onSave(title.trim(), performer.trim())
          }) { Text(saveLabel) }
        }
      }
    }
  }

  /** One song at a time: downloads it, then plays it; the dialog's state follows [playing] and [loading]. */
  private class Player(val tdlib: Tdlib) {
    var mediaPlayer: MediaPlayer? = null
    val playing = mutableIntStateOf(-1)
    val loading = mutableIntStateOf(-1)
    private var token = 0

    fun toggle(index: Int, audio: TdApi.Audio) {
      if (playing.intValue == index || loading.intValue == index) {
        stop()
        return
      }
      stop()
      val myToken = ++token
      loading.intValue = index
      tdlib.send(TdApi.DownloadFile(audio.audio.id, 32, 0, 0, true)) { file, error ->
        UI.post {
          if (myToken != token) {
            return@post
          }
          loading.intValue = -1
          val path = file?.local?.path
          if (error != null || path.isNullOrEmpty() || file.local?.isDownloadingCompleted != true) {
            UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT)
            return@post
          }
          try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setDataSource(path)
            mp.setOnCompletionListener {
              if (mediaPlayer === it) {
                stop()
              }
            }
            mp.prepare()
            mp.start()
            mediaPlayer = mp
            playing.intValue = index
          } catch (t: Throwable) {
            Log.w("XgramProfileMusic", "play", t)
            UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT)
          }
        }
      }
    }

    fun stop() {
      token++
      mediaPlayer?.let {
        try {
          it.stop()
        } catch (_: Throwable) {
        }
        it.release()
      }
      mediaPlayer = null
      playing.intValue = -1
      loading.intValue = -1
    }
  }

  @Composable
  private fun Content(tdlib: Tdlib, initial: List<TdApi.Audio>, self: Boolean, player: Player, dismiss: () -> Unit, onAddFromPhone: () -> Unit, onEdit: (TdApi.Audio, Int) -> Unit) {
    val audios = remember { mutableStateListOf<TdApi.Audio>().apply { addAll(initial) } }
    val close = {
      player.stop()
      dismiss()
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
      onDispose { player.stop() } // back, or a tap on the scrim
    }
    Surface(
      modifier = Modifier
        .widthIn(max = 440.dp)
        .padding(horizontal = 24.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(Lang.getString(R.string.XgramProfileMusic), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        if (self) {
          Spacer(Modifier.height(4.dp))
          Text(Lang.getString(R.string.XgramProfileMusicHowToAdd), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
        }
        Spacer(Modifier.height(12.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
        ) {
          audios.forEachIndexed { index, audio ->
            Track(index, audio, self, player, onEdit = {
              close()
              onEdit(audio, if (index > 0) audios[index - 1].audio.id else 0)
            }) {
              val fileId = audio.audio.id
              if (player.playing.intValue == index || player.loading.intValue == index) {
                player.stop()
              } else if (player.playing.intValue > index || player.loading.intValue > index) {
                player.stop() // the indexes move: simplest to stop
              }
              audios.removeAt(index)
              tdlib.send(TdApi.RemoveProfileAudio(fileId)) { _, error ->
                if (error != null) {
                  UI.post { UI.showToast(Lang.getString(R.string.XgramProfileMusicFailed), Toast.LENGTH_SHORT) }
                }
              }
              if (audios.isEmpty() && !self) {
                close()
              }
            }
          }
        }
        if (self && audios.isEmpty()) {
          Text(Lang.getString(R.string.XgramProfileMusicEmpty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
        Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          if (self) {
            TextButton(onClick = {
              close()
              onAddFromPhone()
            }) { Text(Lang.getString(R.string.XgramProfileMusicAddFromPhone)) }
          }
          Spacer(Modifier.weight(1f))
          TextButton(onClick = close) { Text(Lang.getString(R.string.Done)) }
        }
      }
    }
  }

  @Composable
  private fun Track(index: Int, audio: TdApi.Audio, self: Boolean, player: Player, onEdit: () -> Unit, onRemove: () -> Unit) {
    val isPlaying = player.playing.intValue == index
    val isLoading = player.loading.intValue == index
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { player.toggle(index, audio) }
        .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      FilledTonalIconButton(onClick = { player.toggle(index, audio) }, shape = CircleShape, modifier = Modifier.size(44.dp)) {
        if (isLoading) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
          Icon(painterResource(if (isPlaying) R.drawable.baseline_pause_24 else R.drawable.baseline_play_arrow_36_white), contentDescription = null, modifier = Modifier.size(24.dp))
        }
      }
      Spacer(Modifier.width(16.dp))
      Column(modifier = Modifier.weight(1f)) {
        val title = audio.title?.trim().orEmpty().ifEmpty { audio.fileName.orEmpty() }
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val performer = audio.performer?.trim().orEmpty()
        val line = listOf(performer, Strings.buildDuration(audio.duration.toLong())).filter { it.isNotEmpty() }.joinToString(" · ")
        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(onClick = { download(player.tdlib, audio) }) {
        Icon(painterResource(R.drawable.baseline_file_download_24), contentDescription = Lang.getString(R.string.XgramProfileMusicDownload), tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (self) {
        IconButton(onClick = onEdit) {
          Icon(painterResource(R.drawable.baseline_edit_24), contentDescription = Lang.getString(R.string.XgramProfileMusicEdit), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onRemove) {
          Icon(painterResource(R.drawable.baseline_remove_circle_24), contentDescription = Lang.getString(R.string.XgramProfileMusicRemove), tint = MaterialTheme.colorScheme.error)
        }
      }
    }
  }
}
