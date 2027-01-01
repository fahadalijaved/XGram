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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.fahadali.xgram.compose.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import com.fahadali.xgram.compose.ui.BarSurface
import com.fahadali.xgram.compose.ui.ClassicBarTitle
import com.fahadali.xgram.compose.ui.barHeight
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import com.fahadali.xgram.compose.ui.DropdownMenuPopup
import com.fahadali.xgram.compose.ui.MenuGroupGap
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.fahadali.xgram.compose.ui.BackArrow
import com.fahadali.xgram.compose.ui.XgramLoading
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.MaxPageWidth
import com.fahadali.xgram.compose.ui.menuContainerColor
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.xdrive.XDriveActions
import com.fahadali.xgram.xdrive.XDriveIndex
import com.fahadali.xgram.xdrive.XDriveNotes
import kotlin.math.roundToInt
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.MessageListener
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI

/**
 * One note of XDrive (the page's data: its message id), to read, copy and edit; or a new one ([XDriveActions.NEW_NOTE]
 * and the folder it goes into). Nothing is saved until Save, and leaving with changes asks first.
 */
@Composable
fun XDriveNotePage() {
  val host = LocalXgramHost.current
  val data = host.data ?: return
  if (data.startsWith(XDriveActions.NEW_NOTE)) {
    NewNote(host, data.substring(XDriveActions.NEW_NOTE.length).takeIf { it.isNotEmpty() })
  } else {
    val id = data.toLongOrNull() ?: return
    SavedNote(host, id)
  }
}

@Composable
private fun NewNote(host: XgramComposeHost, folderId: String?) {
  val folder = remember { folderId?.let { XDriveIndex.of(host.tdlib).findFolder(it)?.name } }
  Editor(
    host, title = str(R.string.XgramXDriveNewNote), subtitle = folder, initial = "", max = Int.MAX_VALUE, busy = false,
    onClose = { host.back() },
    onSave = { text ->
      XDriveActions.sendNote(host.tdlib, text, folderId)
      host.back()
    }
  )
}

@Composable
private fun SavedNote(host: XgramComposeHost, messageId: Long) {
  val tdlib = host.tdlib
  val chatId = tdlib.selfChatId()
  var message by remember { mutableStateOf<TdApi.Message?>(null) }
  var gone by remember { mutableStateOf(false) }
  var canEdit by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf(false) }
  var busy by remember { mutableStateOf(false) }
  val read = {
    tdlib.send(TdApi.GetMessage(chatId, messageId), Tdlib.ResultHandler<TdApi.Message> { result, _ ->
      UI.post {
        if (result != null) {
          message = result
        } else if (message == null) {
          gone = true
        }
      }
    })
    tdlib.getMessageProperties(chatId, messageId) { properties -> UI.post { canEdit = properties.canBeEdited } }
  }
  // Held here: the listener lists don't
  val listener = remember {
    object : MessageListener {
      override fun onMessageContentChanged(chatId: Long, messageId: Long, newContent: TdApi.MessageContent) {
        if (messageId == host.data?.toLongOrNull()) UI.post { read() }
      }

      override fun onMessagesDeleted(chatId: Long, messageIds: LongArray) {
        if (messageIds.any { it == host.data?.toLongOrNull() }) UI.post { gone = true }
      }
    }
  }
  DisposableEffect(messageId) {
    tdlib.listeners().subscribeToMessageUpdates(chatId, listener)
    read()
    onDispose { tdlib.listeners().unsubscribeFromMessageUpdates(chatId, listener) }
  }
  val text = (message?.content as? TdApi.MessageText)?.text
  val motion = MaterialTheme.motionScheme
  AnimatedContent(
    editing && text != null, // deleted elsewhere meanwhile: what was typed stays, to copy
    transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
    label = "xdriveNote"
  ) { edit ->
    val shown = message
    if (edit && shown != null && text != null) {
      Editor(
        host, title = str(R.string.XgramXDriveNoteEdit), subtitle = null, initial = text.text, max = tdlib.maxMessageTextLength(), busy = busy,
        onClose = { editing = false },
        onSave = { value ->
          busy = true
          XDriveNotes.edit(tdlib, shown, value) { edited, error ->
            busy = false
            if (edited != null) {
              message = edited
              editing = false
            } else {
              UI.showToast(Lang.getString(R.string.XgramXDriveNoteFailed, error ?: ""), android.widget.Toast.LENGTH_LONG)
            }
          }
        }
      )
    } else {
      Reader(host, shown, gone, canEdit) { editing = true }
    }
  }
}

/** The page's frame: its bar and, under it, one card that scrolls, clear of the keyboard. */
@Composable
private fun NoteFrame(host: XgramComposeHost, bar: @Composable RowScope.() -> Unit, content: @Composable () -> Unit) {
  val cs = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val top = with(density) { host.topInset.toDp() }
  val bottom = with(density) { host.bottomInset.toDp() }
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      BarSurface {
        Row(
          Modifier.fillMaxWidth().onGloballyPositioned { host.reportAppBarBottom(it.boundsInRoot().bottom.roundToInt()) }
            .padding(top = top).height(barHeight(64.dp)).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically
        ) { bar() }
      }
      Box(Modifier.fillMaxSize().padding(bottom = bottom), contentAlignment = Alignment.TopCenter) { content() }
    }
  }
}

@Composable
private fun NoteTitle(title: String, subtitle: String?, modifier: Modifier) {
  if (isClassic) {
    ClassicBarTitle(title, subtitle, modifier)
    return
  }
  Column(modifier.padding(horizontal = 8.dp)) {
    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    if (subtitle != null) {
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

/** The paper of a note: a card, or in the classic design the whole width, as Telegram X's rows. */
private val CARD: Shape
  @Composable get() = if (isClassic) RectangleShape else RoundedCornerShape(28.dp)

@Composable
private fun Modifier.noteSides(): Modifier = if (isClassic) padding(bottom = 16.dp) else padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)

@Composable
private fun Modifier.noteWidth(): Modifier = if (isClassic) this else widthIn(max = MaxPageWidth)

@Composable
private fun Reader(host: XgramComposeHost, message: TdApi.Message?, gone: Boolean, canEdit: Boolean, onEdit: () -> Unit) {
  val cs = MaterialTheme.colorScheme
  val controller = host.controller
  val text = (message?.content as? TdApi.MessageText)?.text
  val index = XDriveIndex.of(host.tdlib)
  host.version // a move to another folder shows when the sheet closes
  val subtitle = message?.let {
    val date = com.fahadali.xgram.appearance.XgramR6B5Pages.shortDate(it.date.toLong())
    val folder = index.folderOf(it.id)?.let { id -> index.findFolder(id) }?.name
    if (folder != null) "$date · $folder" else date
  }
  var menu by remember { mutableStateOf(false) }
  NoteFrame(host, bar = {
    IconButton(onClick = { host.back() }) { BackArrow(str(R.string.XgramXDriveBack)) }
    NoteTitle(str(R.string.XgramXDriveNote), subtitle, Modifier.weight(1f))
    if (message != null && text != null && !gone) {
      IconButton(onClick = { UI.copyText(text.text, R.string.CopiedText) }) { Icon(tgxIcon(R.drawable.baseline_content_copy_24), contentDescription = str(R.string.Copy)) }
      if (canEdit) {
        IconButton(onClick = onEdit) { Icon(tgxIcon(R.drawable.baseline_edit_24), contentDescription = str(R.string.XgramXDriveNoteEdit)) }
      }
      Box {
        IconButton(onClick = { menu = true }) { Icon(tgxIcon(R.drawable.baseline_more_vert_24), contentDescription = str(R.string.XgramXDriveMore)) }
        DropdownMenuPopup(expanded = menu, onDismissRequest = { menu = false }) {
          DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2), containerColor = menuContainerColor) {
            NoteAction(0, 3, R.drawable.baseline_folder_24, str(R.string.XgramXDriveMoveTo)) {
              menu = false
              XDriveActions.chooseFolder(host, longArrayOf(message.id)) { id ->
                index.setFolder(longArrayOf(message.id), id)
                host.changed()
              }
            }
            NoteAction(1, 3, R.drawable.baseline_forward_24, str(R.string.Share)) {
              menu = false
              XDriveActions.share(controller, listOf(message))
            }
            NoteAction(2, 3, R.drawable.baseline_chat_bubble_24, str(R.string.XgramXDriveShowInChat)) {
              menu = false
              XDriveActions.showInChat(controller, message.id)
            }
          }
          MenuGroupGap()
          DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2), containerColor = menuContainerColor) {
            NoteAction(0, 1, R.drawable.baseline_delete_24, str(R.string.Delete), cs.error) {
              menu = false
              XDriveActions.delete(host, listOf(message)) { host.back() }
            }
          }
        }
      }
    }
  }) {
    when {
      gone -> EmptyNote(str(R.string.XgramXDriveNoteGone))
      text == null -> if (message == null) XgramLoading(Modifier.padding(top = 96.dp).size(64.dp))
      else -> Column(Modifier.noteWidth().fillMaxWidth().verticalScroll(rememberScrollState()).noteSides()) {
        SelectionContainer {
          Text(
            rememberNoteText(host, text), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().clip(CARD).background(cs.surfaceBright).heightIn(min = 96.dp).padding(20.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun NoteAction(index: Int, count: Int, icon: Int, title: String, color: Color = Color.Unspecified, onClick: () -> Unit) {
  DropdownMenuItem(
    onClick = onClick,
    text = { Text(title, color = color) },
    shape = MenuDefaults.itemShape(index, count).shape,
    leadingIcon = { if (color == Color.Unspecified) Icon(tgxIcon(icon), null) else Icon(tgxIcon(icon), null, tint = color) }
  )
}

/** The note's text with its styles and links, as in the chat. */
@Composable
private fun rememberNoteText(host: XgramComposeHost, text: TdApi.FormattedText): AnnotatedString {
  val link = MaterialTheme.colorScheme.primary
  val code = MaterialTheme.colorScheme.surfaceContainerHighest
  return remember(text, link, code) {
    val styles = TextLinkStyles(SpanStyle(color = link))
    buildAnnotatedString {
      append(text.text)
      for (entity in text.entities ?: emptyArray()) {
        val start = entity.offset
        val end = (start + entity.length).coerceAtMost(text.text.length)
        if (start < 0 || end <= start) continue
        val words = text.text.substring(start, end)
        val url = when (val type = entity.type) {
          is TdApi.TextEntityTypeUrl -> words
          is TdApi.TextEntityTypeTextUrl -> type.url
          is TdApi.TextEntityTypeEmailAddress -> "mailto:$words"
          is TdApi.TextEntityTypePhoneNumber -> "tel:$words"
          else -> null
        }
        if (url != null) {
          val listener = object : LinkInteractionListener {
            override fun onClick(link: LinkAnnotation) {
              host.tdlib.ui().openUrl(host.controller, url, null)
            }
          }
          addLink(LinkAnnotation.Clickable("note", styles, listener), start, end)
          continue
        }
        when (entity.type) {
          is TdApi.TextEntityTypeBold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
          is TdApi.TextEntityTypeItalic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
          is TdApi.TextEntityTypeUnderline -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
          is TdApi.TextEntityTypeStrikethrough -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, end)
          is TdApi.TextEntityTypeCode, is TdApi.TextEntityTypePre, is TdApi.TextEntityTypePreCode -> addStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = code), start, end)
          else -> Unit
        }
      }
    }
  }
}

/** Writing: Save at the end of the bar; back asks when something would be lost. */
@Composable
private fun Editor(
  host: XgramComposeHost, title: String, subtitle: String?, initial: String, max: Int, busy: Boolean, onClose: () -> Unit, onSave: (String) -> Unit
) {
  val cs = MaterialTheme.colorScheme
  val keyboard = LocalSoftwareKeyboardController.current
  val focus = remember { FocusRequester() }
  var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
  val changed = value.text != initial
  val over = value.text.codePointCount(0, value.text.length) - max
  val close = {
    if (changed && value.text.isNotBlank()) {
      host.confirm(ConfirmSpec(text = Lang.getString(R.string.XgramXDriveNoteLeave), confirm = Lang.getString(R.string.Discard), destructive = true) {
        keyboard?.hide()
        onClose()
      })
    } else {
      keyboard?.hide()
      onClose()
    }
  }
  val currentClose by rememberUpdatedState(close)
  DisposableEffect(Unit) {
    host.setBackConsumer { currentClose() }
    host.noSwipeBack(focus, NO_SWIPE_ANYWHERE)
    onDispose {
      host.setBackConsumer(null)
      host.noSwipeBack(focus, null)
    }
  }
  LaunchedEffect(Unit) {
    runCatching { focus.requestFocus() }
    keyboard?.show()
  }
  NoteFrame(host, bar = {
    IconButton(onClick = close) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.Cancel)) }
    NoteTitle(title, subtitle, Modifier.weight(1f))
    val save = {
      keyboard?.hide()
      onSave(value.text.trim())
    }
    val canSave = !busy && changed && value.text.isNotBlank() && over <= 0
    if (isClassic) {
      // Telegram X's own pages are finished with a check in the bar
      IconButton(onClick = save, enabled = canSave) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onSurface, strokeWidth = 2.dp)
        else Icon(tgxIcon(R.drawable.baseline_check_24), contentDescription = str(R.string.Save))
      }
    } else Button(onClick = save, enabled = canSave, modifier = Modifier.padding(end = 12.dp)) {
      if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(str(R.string.Save))
    }
  }) {
    Column(Modifier.noteWidth().fillMaxWidth().verticalScroll(rememberScrollState()).noteSides()) {
      Box(Modifier.fillMaxWidth().clip(CARD).background(cs.surfaceBright).padding(20.dp)) {
        if (value.text.isEmpty()) Text(str(R.string.XgramXDriveNoteHint), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        BasicTextField(
          value = value,
          onValueChange = { value = it },
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
          cursorBrush = SolidColor(cs.primary),
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
          modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).focusRequester(focus)
        )
      }
      if (over > 0) {
        Text(str(R.string.XgramXDriveNoteLong, over), style = MaterialTheme.typography.bodyMedium, color = cs.error, modifier = Modifier.padding(start = 20.dp, top = 8.dp))
      }
    }
  }
}
