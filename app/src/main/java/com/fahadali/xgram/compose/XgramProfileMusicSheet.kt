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
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.fahadali.xgram.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.fahadali.xgram.compose.ui.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.XgramLoading
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import com.fahadali.xgram.compose.ui.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.xdrive.XDriveThumbs
import kotlinx.coroutines.delay
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.player.TGPlayerController
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.Strings
import org.thunderdog.challegram.tool.UI

/** A profile's songs as the sheet reads them: a page at a time, the next one as the end of the list comes near. */
@Stable
internal class XgramProfileSongs(private val tdlib: Tdlib, private val userId: Long) {
  val list = mutableStateListOf<TdApi.Audio>()
  var total by mutableIntStateOf(0)
    private set
  /** The first page is here (or it can't be read: [failed]). */
  var loaded by mutableStateOf(false)
    private set
  var failed by mutableStateOf(false)
    private set
  private var loading = false
  private var end = false

  fun loadMore() {
    if (loading || end) return
    loading = true
    tdlib.send(TdApi.GetUserProfileAudios(userId, list.size, PAGE)) { result, _ ->
      UI.post {
        loading = false
        if (result == null) {
          failed = list.isEmpty()
          end = true
        } else {
          val known = list.mapTo(HashSet()) { it.audio.id } // the lazy list's keys: no song twice
          val fresh = result.audios.filter { known.add(it.audio.id) }
          list.addAll(fresh)
          total = maxOf(result.totalCount, list.size)
          end = fresh.isEmpty() || list.size >= result.totalCount
        }
        loaded = true
      }
    }
  }

  fun remove(audio: TdApi.Audio) {
    if (list.remove(audio)) total = (total - 1).coerceAtLeast(list.size)
  }

  private companion object {
    const val PAGE = 100
  }
}

/** What the sheet's rows and buttons do. */
internal class XgramProfileMusicActions(
  /** Plays [first] in XGram's music player, with the list (in this order) as its playlist. */
  val play: (songs: List<TdApi.Audio>, first: Int) -> Unit,
  /** The player, for the song that is on already. */
  val openPlayer: () -> Unit,
  val save: (TdApi.Audio) -> Unit,
  val addFromPhone: () -> Unit,
  /** Its name and artist; the second one is the file id of the song above it, 0 for the first. */
  val edit: (TdApi.Audio, Int) -> Unit,
  val remove: (TdApi.Audio) -> Unit
)

private val SHEET_SIDE = 16.dp

/**
 * Profile music in a bottom sheet: how many songs and how long they are, Play and Shuffle, then the songs with their
 * covers, the one that plays marked. A tap plays a song with the rest after it; each one's menu saves it to the phone
 * and, on your own profile, renames or removes it. [classic]: plain rows with lines between them, as Telegram X's lists.
 */
@Composable
internal fun XgramProfileMusicSheet(tdlib: Tdlib, owner: String?, songs: XgramProfileSongs, self: Boolean, classic: Boolean, close: (() -> Unit) -> Unit, actions: XgramProfileMusicActions) {
  LaunchedEffect(songs) { songs.loadMore() }
  // What the player has now: it can change from its notification while the sheet is open
  var current by remember { mutableIntStateOf(0) }
  var playing by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    val player = tdlib.context().player()
    while (true) {
      val track = player.currentTrack
      current = (track?.content as? TdApi.MessageAudio)?.audio?.audio?.id ?: 0
      playing = track != null && player.getPlayState(tdlib, track) == TGPlayerController.STATE_PLAYING
      delay(400)
    }
  }
  val listState = rememberLazyListState()
  LaunchedEffect(songs, listState) {
    snapshotFlow { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 12 && songs.loaded }
      .collect { if (it) songs.loadMore() }
  }
  val list = songs.list
  if (classic) {
    ClassicSongs(tdlib, owner, songs, self, listState, current, playing, close, actions)
    return
  }
  LazyColumn(Modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(start = SHEET_SIDE, end = SHEET_SIDE, bottom = 24.dp)) {
    item(key = "head", contentType = "head") {
      Head(owner, songs, self && list.isNotEmpty()) { close(actions.addFromPhone) }
    }
    when {
      !songs.loaded -> item(key = "loading", contentType = "loading") {
        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { XgramLoading(Modifier.size(56.dp)) }
      }
      list.isEmpty() -> item(key = "empty", contentType = "empty") { Nothing(songs.failed, self) { close(actions.addFromPhone) } }
      else -> {
        item(key = "play", contentType = "play") {
          Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tall = Modifier.weight(1f).height(56.dp)
            Button(onClick = { close { actions.play(list.toList(), 0) } }, shapes = ButtonDefaults.shapes(), modifier = tall) {
              ButtonLabel(R.drawable.baseline_play_arrow_36_white, R.string.XgramProfileMusicPlayAll)
            }
            if (list.size > 1) {
              FilledTonalButton(onClick = { close { actions.play(list.shuffled(), 0) } }, shapes = ButtonDefaults.shapes(), modifier = tall) {
                ButtonLabel(R.drawable.round_shuffle_24, R.string.XgramProfileMusicShuffle)
              }
            }
          }
        }
        itemsIndexed(list, key = { _, audio -> audio.audio.id }, contentType = { _, _ -> "song" }) { index, audio ->
          val motion = MaterialTheme.motionScheme
          Song(
            tdlib, audio, first = index == 0, last = index == list.size - 1, current = audio.audio.id == current, playing = playing, self = self,
            onPlay = { close { if (audio.audio.id == current) actions.openPlayer() else actions.play(list.toList(), index) } },
            onSave = { actions.save(audio) },
            onEdit = { close { actions.edit(audio, if (index > 0) list[index - 1].audio.id else 0) } },
            onRemove = {
              songs.remove(audio)
              actions.remove(audio)
            },
            modifier = Modifier.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec()).padding(bottom = 2.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun ButtonLabel(icon: Int, text: Int) {
  Icon(tgxIcon(icon), contentDescription = null, modifier = Modifier.size(24.dp))
  Spacer(Modifier.width(8.dp))
  Text(Lang.getString(text), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The sheet's title, whose songs, how many and how long; on your own, + adds one from the phone. */
@Composable
private fun Head(owner: String?, songs: XgramProfileSongs, canAdd: Boolean, onAdd: () -> Unit) {
  val cs = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(Lang.getString(R.string.XgramProfileMusic), style = MaterialTheme.typography.headlineSmallEmphasized, color = cs.onSurface, modifier = Modifier.semantics { heading() })
      val about = about(owner, songs)
      if (about.isNotEmpty()) {
        Text(about, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (canAdd) {
      FilledTonalIconButton(onClick = onAdd, modifier = Modifier.size(48.dp)) {
        Icon(tgxIcon(R.drawable.baseline_add_24), contentDescription = Lang.getString(R.string.XgramProfileMusicAddFromPhone))
      }
    }
  }
}

/** No songs: on your own profile, how to add one. */
@Composable
private fun Nothing(failed: Boolean, self: Boolean, onAdd: () -> Unit) {
  val cs = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
      Icon(tgxIcon(R.drawable.baseline_music_note_24), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(40.dp))
    }
    Spacer(Modifier.height(20.dp))
    Text(
      emptyText(failed, self),
      style = MaterialTheme.typography.titleMedium, color = cs.onSurface, textAlign = TextAlign.Center
    )
    if (self && !failed) {
      Spacer(Modifier.height(4.dp))
      Text(Lang.getString(R.string.XgramProfileMusicHowToAdd), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
      Spacer(Modifier.height(20.dp))
      Button(onClick = onAdd, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) { ButtonLabel(R.drawable.baseline_add_24, R.string.XgramProfileMusicAddFromPhone) }
    }
  }
}

/** A song: a tile of one card ([first], [last]: its rounded ends), its cover, name, artist and length, and its menu. */
@Composable
private fun Song(
  tdlib: Tdlib, audio: TdApi.Audio, first: Boolean, last: Boolean, current: Boolean, playing: Boolean, self: Boolean,
  onPlay: () -> Unit, onSave: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit, modifier: Modifier
) {
  val cs = MaterialTheme.colorScheme
  val motion = MaterialTheme.motionScheme
  val tile by animateColorAsState(if (current) cs.secondaryContainer else cs.surfaceBright, motion.defaultEffectsSpec(), label = "songTile")
  val shape = when {
    current -> RoundedCornerShape(20.dp)
    else -> RoundedCornerShape(if (first) 20.dp else 4.dp, if (first) 20.dp else 4.dp, if (last) 20.dp else 4.dp, if (last) 20.dp else 4.dp)
  }
  var menu by remember { mutableStateOf(false) }
  Row(
    modifier.fillMaxWidth().clip(shape).background(tile).clickable(role = Role.Button, onClickLabel = Lang.getString(R.string.XgramProfileMusicPlay), onClick = onPlay)
      .heightIn(min = 72.dp).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Cover(tdlib, audio, 52.dp, current, playing)
    Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
      Text(
        title(audio), style = if (current) MaterialTheme.typography.bodyLargeEmphasized else MaterialTheme.typography.bodyLarge,
        color = if (current) cs.onSecondaryContainer else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
      )
      Text(line(audio), style = MaterialTheme.typography.bodyMedium, color = if (current) cs.onSecondaryContainer else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Box {
      IconButton(onClick = { menu = true }) {
        Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = Lang.getString(R.string.XgramProfileMusicMore, title(audio)), tint = if (current) cs.onSecondaryContainer else cs.onSurfaceVariant)
      }
      DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
        val groups = if (self) 2 else 1
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, groups), containerColor = menuContainerColor) {
          MenuItem(0, if (self) 2 else 1, R.drawable.baseline_file_download_24, R.string.XgramProfileMusicDownload) {
            menu = false
            onSave()
          }
          if (self) {
            MenuItem(1, 2, R.drawable.baseline_edit_24, R.string.XgramProfileMusicEdit) {
              menu = false
              onEdit()
            }
          }
        }
        if (self) {
          MenuGroupGap()
          DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2), containerColor = menuContainerColor) {
            MenuItem(0, 1, R.drawable.baseline_remove_circle_24, R.string.XgramProfileMusicRemove, cs.error) {
              menu = false
              onRemove()
            }
          }
        }
      }
    }
  }
}

/** Where a classic list's text starts, beside its icons and covers. */
private val CLASSIC_TEXT = 73.dp

/** The sheet in the classic design. */
@Composable
private fun ClassicSongs(
  tdlib: Tdlib, owner: String?, songs: XgramProfileSongs, self: Boolean, listState: LazyListState, current: Int, playing: Boolean,
  close: (() -> Unit) -> Unit, actions: XgramProfileMusicActions
) {
  val cs = MaterialTheme.colorScheme
  val list = songs.list
  LazyColumn(Modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp)) {
    item(key = "head", contentType = "head") {
      Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp)) {
        Text(Lang.getString(R.string.XgramProfileMusic), style = MaterialTheme.typography.titleLarge, color = cs.onSurface, modifier = Modifier.semantics { heading() })
        val about = about(owner, songs)
        if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    if (!songs.loaded) {
      item(key = "loading", contentType = "loading") {
        Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(Modifier.size(32.dp), color = cs.primary, trackColor = Color.Transparent, strokeWidth = 3.dp)
        }
      }
      return@LazyColumn
    }
    if (list.isEmpty()) {
      item(key = "empty", contentType = "empty") {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 12.dp)) {
          Text(emptyText(songs.failed, self), style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
          if (self && !songs.failed) {
            Text(Lang.getString(R.string.XgramProfileMusicHowToAdd), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
          }
        }
      }
    } else {
      item(key = "play", contentType = "action") {
        ClassicAction(R.drawable.baseline_play_arrow_36_white, R.string.XgramProfileMusicPlayAll) { close { actions.play(list.toList(), 0) } }
      }
      if (list.size > 1) {
        item(key = "shuffle", contentType = "action") {
          ClassicAction(R.drawable.round_shuffle_24, R.string.XgramProfileMusicShuffle) { close { actions.play(list.shuffled(), 0) } }
        }
      }
    }
    if (self && !songs.failed) {
      item(key = "add", contentType = "action") {
        ClassicAction(R.drawable.baseline_add_24, R.string.XgramProfileMusicAddFromPhone) { close(actions.addFromPhone) }
      }
    }
    itemsIndexed(list, key = { _, audio -> audio.audio.id }, contentType = { _, _ -> "song" }) { index, audio ->
      ClassicSong(
        tdlib, audio, first = index == 0, current = audio.audio.id == current, playing = playing, self = self,
        onPlay = { close { if (audio.audio.id == current) actions.openPlayer() else actions.play(list.toList(), index) } },
        onSave = { actions.save(audio) },
        onEdit = { close { actions.edit(audio, if (index > 0) list[index - 1].audio.id else 0) } },
        onRemove = {
          songs.remove(audio)
          actions.remove(audio)
        }
      )
    }
  }
}

@Composable
private fun ClassicAction(icon: Int, text: Int, onClick: () -> Unit) {
  Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(tgxIcon(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(start = 18.dp).size(24.dp))
    Text(Lang.getString(text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = CLASSIC_TEXT - 42.dp))
  }
}

@Composable
private fun ClassicSong(
  tdlib: Tdlib, audio: TdApi.Audio, first: Boolean, current: Boolean, playing: Boolean, self: Boolean,
  onPlay: () -> Unit, onSave: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit
) {
  val cs = MaterialTheme.colorScheme
  var menu by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxWidth()) {
    HorizontalDivider(Modifier.padding(start = if (first) 0.dp else CLASSIC_TEXT), thickness = 1.dp, color = cs.outlineVariant)
    Row(
      Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = Lang.getString(R.string.XgramProfileMusicPlay), onClick = onPlay)
        .heightIn(min = 64.dp).padding(start = 13.dp, end = 5.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Cover(tdlib, audio, 46.dp, current, playing, corner = 4.dp)
      Column(Modifier.weight(1f).padding(start = CLASSIC_TEXT - 59.dp, end = 4.dp)) {
        Text(title(audio), style = MaterialTheme.typography.bodyLarge, color = if (current) cs.primary else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(line(audio), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Box {
        IconButton(onClick = { menu = true }) {
          Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = Lang.getString(R.string.XgramProfileMusicMore, title(audio)), tint = cs.onSecondaryContainer)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = cs.surfaceContainer) {
          ClassicMenuItem(R.drawable.baseline_file_download_24, R.string.XgramProfileMusicDownload) {
            menu = false
            onSave()
          }
          if (self) {
            ClassicMenuItem(R.drawable.baseline_edit_24, R.string.XgramProfileMusicEdit) {
              menu = false
              onEdit()
            }
            ClassicMenuItem(R.drawable.baseline_remove_circle_24, R.string.XgramProfileMusicRemove, red = true) {
              menu = false
              onRemove()
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ClassicMenuItem(icon: Int, text: Int, red: Boolean = false, onClick: () -> Unit) {
  val cs = MaterialTheme.colorScheme
  DropdownMenuItem(
    onClick = onClick,
    text = { Text(Lang.getString(text), style = MaterialTheme.typography.bodyLarge, color = if (red) cs.error else cs.onSurface) },
    leadingIcon = { Icon(tgxIcon(icon), null, tint = if (red) cs.error else cs.onSecondaryContainer) }
  )
}

/** Whose songs, how many and how long they are. */
private fun about(owner: String?, songs: XgramProfileSongs): String {
  val count = songs.total
  val about = ArrayList<String>(3)
  if (!owner.isNullOrBlank()) about.add(owner)
  if (count > 0) {
    about.add(if (count == 1) Lang.getString(R.string.XgramProfileMusicSong) else Lang.getString(R.string.XgramProfileMusicSongs, count))
    // Only once every song is known
    if (songs.list.size == count) about.add(Strings.buildDuration(songs.list.sumOf { it.duration.toLong() }))
  }
  return about.joinToString(" · ")
}

private fun emptyText(failed: Boolean, self: Boolean): String =
  Lang.getString(if (failed) R.string.XgramProfileMusicFailed else if (self) R.string.XgramProfileMusicEmpty else R.string.XgramProfileMusicNone)

/** Its artist and length. */
private fun line(audio: TdApi.Audio): String =
  listOf(audio.performer?.trim().orEmpty(), Strings.buildDuration(audio.duration.toLong())).filter { it.isNotEmpty() }.joinToString(" · ")

private fun title(audio: TdApi.Audio): String = audio.title?.trim().orEmpty().ifEmpty { audio.fileName.orEmpty() }

@Composable
private fun MenuItem(index: Int, count: Int, icon: Int, text: Int, color: Color = Color.Unspecified, onClick: () -> Unit) {
  DropdownMenuItem(
    onClick = onClick,
    text = { Text(Lang.getString(text), color = color) },
    shape = MenuDefaults.itemShape(index, count).shape,
    leadingIcon = { if (color == Color.Unspecified) Icon(tgxIcon(icon), null) else Icon(tgxIcon(icon), null, tint = color) }
  )
}

/** A song's cover, or a note on the accent's container; over the one that is on, bars that move while it plays. */
@Composable
private fun Cover(tdlib: Tdlib, audio: TdApi.Audio, size: Dp, current: Boolean, playing: Boolean, corner: Dp = 14.dp) {
  val cs = MaterialTheme.colorScheme
  val file = audio.albumCoverThumbnail?.takeIf {
    it.format is TdApi.ThumbnailFormatJpeg || it.format is TdApi.ThumbnailFormatPng || it.format is TdApi.ThumbnailFormatWebp
  }?.file
  val preview = remember(audio) { XDriveThumbs.mini(audio.albumCoverMinithumbnail)?.asImageBitmap() }
  var picture by remember(audio) { mutableStateOf(XDriveThumbs.cached(file?.id)?.asImageBitmap()) }
  val shown = remember(audio) { Animatable(if (picture != null) 1f else 0f) }
  LaunchedEffect(audio) {
    if (file != null && picture == null) {
      XDriveThumbs.load(tdlib, file, 240)?.let {
        picture = it.asImageBitmap()
        shown.animateTo(1f, tween(180))
      }
    }
  }
  Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(if (current) cs.primary else cs.secondaryContainer), contentAlignment = Alignment.Center) {
    if (preview != null) Image(preview, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) }
    val bare = preview == null && picture == null
    if (current) {
      if (!bare) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)))
      Bars(if (bare) cs.onPrimary else Color.White, playing)
    } else if (bare) {
      Icon(tgxIcon(R.drawable.baseline_music_note_24), contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(24.dp))
    }
  }
}

/** Three bars that go up and down while the song plays; still when it is paused, or with Reduce motion. */
@Composable
private fun Bars(color: Color, playing: Boolean) {
  val moving = playing && !XgramMotion.reduce()
  Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
    if (moving) {
      val turn = rememberInfiniteTransition(label = "bars")
      for (i in 0 until 3) {
        val height by turn.animateFloat(
          .25f, 1f, infiniteRepeatable(tween(BAR_MS[i], easing = LinearEasing), RepeatMode.Reverse), label = "bar$i"
        )
        // Scaled while it is drawn: nothing is laid out again
        Box(Modifier.width(4.dp).fillMaxHeight().graphicsLayer {
          scaleY = height
          transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
        }.background(color, CircleShape))
      }
    } else {
      for (i in 0 until 3) Box(Modifier.width(4.dp).fillMaxHeight(BAR_STILL[i]).background(color, CircleShape))
    }
  }
}

private val BAR_MS = intArrayOf(420, 560, 350)
private val BAR_STILL = floatArrayOf(.45f, .8f, .6f)
