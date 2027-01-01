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

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.material3.isInputValid
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramAmoled
import com.fahadali.xgram.appearance.XgramAppMotion
import com.fahadali.xgram.appearance.XgramExpressive
import com.fahadali.xgram.appearance.XgramIconPack
import com.fahadali.xgram.appearance.XgramMotion
import com.fahadali.xgram.chats.XgramEvents
import com.fahadali.xgram.compose.theme.ClassicShapes
import com.fahadali.xgram.compose.theme.XgramClassicTheme
import com.fahadali.xgram.compose.theme.XgramM3Theme
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.theme.Theme
import java.util.Calendar
import java.util.TimeZone

/**
 * XGram M3E round 5: the chat's calendar and clock pickers as Compose material3 dialogs (Expressive design only; with
 * it off Telegram X keeps the platform DatePickerDialog and TimePickerDialog, ViewSupport.showDatePicker and
 * showTimePicker). Each dialog is a platform [Dialog] window holding a ComposeView with its own lifecycle
 * ([XgramComposeOwner]), so the M3 dialog window motion ([XgramAppMotion.dialogWindow]) and the 32% scrim apply:
 * a surfaceContainerHigh container with 28dp corners (the card step with Pure black, [XgramM3Theme]), and
 * sentence-case text buttons at the end.
 *
 * Round 6 (batch 1): the birthday date-input dialog ([showBirthdayPicker]) and the date then time dialog of the
 * schedule, restrict / ban until, invite link expiry and emoji status pickers ([showDateTimePicker]), which replace
 * Telegram X's wheels with Expressive design on.
 */
object XgramR5ChatPickers {
  /** A picked day: [month] is 0-based (Calendar.MONTH), as Telegram X's date picker callbacks. */
  fun interface DateCallback {
    fun onDatePicked(year: Int, month: Int, dayOfMonth: Int)
  }

  fun interface TimeCallback {
    fun onTimePicked(hourOfDay: Int, minute: Int)
  }

  /** The M3 date picker's width: seven 48dp days and 12dp on both sides (DatePickerModalTokens.ContainerWidth). */
  private val DATE_PICKER_WIDTH = 360.dp

  private const val SCRIM = .32f

  /** True inside a dialog drawn with the Pure black dark scheme: floating surfaces (menus) take the chip step. */
  private val LocalPureBlack = staticCompositionLocalOf { false }

  /** UTC midnight of the local day of [localMillis]: the M3 date picker counts days in UTC. */
  private fun utcDay(localMillis: Long): Long {
    val local = Calendar.getInstance()
    local.timeInMillis = localMillis
    return utcDay(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
  }

  private fun utcDay(year: Int, month: Int, dayOfMonth: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    utc.clear()
    utc.set(year, month, dayOfMonth, 0, 0, 0)
    return utc.timeInMillis
  }

  private fun yearOf(localMillis: Long): Int {
    val local = Calendar.getInstance()
    local.timeInMillis = localMillis
    return local.get(Calendar.YEAR)
  }

  /**
   * Jump to date: a Compose material3 date picker limited to [minMillis]..[maxMillis] (local time), opening on
   * [initialMillis], with "Beginning" (when [onBeginning] is set), "Cancel" and "Go". Returns false when it could not
   * be shown (the caller then shows Telegram X's). Main thread.
   */
  @JvmStatic
  fun showDatePicker(
    context: Context,
    initialMillis: Long,
    minMillis: Long,
    maxMillis: Long,
    onPick: DateCallback,
    onBeginning: Runnable?
  ): Boolean {
    return showDatePicker(context, initialMillis, minMillis, maxMillis, onPick,
      Lang.getString(R.string.Beginning), onBeginning, Lang.getString(R.string.XgramR5ChatGo))
  }

  /**
   * The same date picker with its own texts: [neutralLabel] for the start button (shown when [onNeutral] is set) and
   * [confirmLabel] for the confirm button (chat export's From / To: "Beginning" or "Today", and "OK").
   */
  @JvmStatic
  fun showDatePicker(
    context: Context,
    initialMillis: Long,
    minMillis: Long,
    maxMillis: Long,
    onPick: DateCallback,
    neutralLabel: String,
    onNeutral: Runnable?,
    confirmLabel: String
  ): Boolean {
    if (!XgramExpressive.isEnabled()) {
      return false
    }
    val minDay = utcDay(Math.min(minMillis, maxMillis))
    val maxDay = utcDay(maxMillis)
    val initialDay = utcDay(Math.max(minMillis, Math.min(maxMillis, initialMillis))).coerceIn(minDay, maxDay)
    val years = yearOf(Math.min(minMillis, maxMillis))..yearOf(maxMillis)
    return show(context) { dismiss ->
      DatePickerContent(initialDay, minDay, maxDay, years, if (onNeutral != null) neutralLabel else null, confirmLabel, dismiss,
        onGo = { utcMillis ->
          val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
          utc.timeInMillis = utcMillis
          onPick.onDatePicked(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
        },
        onBeginning = { onNeutral?.run() })
    }
  }

  /**
   * A time: two number wheels, with a button to the clock and to typing it in, a labelMedium [title], "Cancel" and
   * "OK". Returns false when it could not be shown. Main thread.
   */
  @JvmStatic
  fun showTimePicker(context: Context, title: String?, hourOfDay: Int, minute: Int, is24Hour: Boolean, onPick: TimeCallback): Boolean {
    if (!XgramExpressive.isEnabled()) {
      return false
    }
    return show(context) { dismiss ->
      TimePickerContent(title, hourOfDay, minute, is24Hour, dismiss) { h, m -> onPick.onTimePicked(h, m) }
    }
  }

  fun interface ChecklistCallback {
    fun onChecklist(title: String, tasks: Array<String>, othersCanAddTasks: Boolean, othersCanMarkTasksAsDone: Boolean)
  }

  /**
   * XGram: a new checklist (Telegram Premium): a title, tasks (a new empty row comes when the last one gets text, up to
   * [maxTasks]) and whether others may add tasks and tick them. The classic design has a page: chats/XgramChecklistController.
   */
  @JvmStatic
  fun showChecklistComposer(context: Context, maxTasks: Int, titleMax: Int, taskMax: Int, onSend: ChecklistCallback): Boolean {
    return show(context) { dismiss ->
      ChecklistContent(maxTasks, titleMax, taskMax, dismiss) { title, tasks, add, mark -> onSend.onChecklist(title, tasks, add, mark) }
    }
  }

  @Composable
  private fun ChecklistContent(maxTasks: Int, titleMax: Int, taskMax: Int, dismiss: () -> Unit, onSend: (String, Array<String>, Boolean, Boolean) -> Unit) {
    var title by remember { mutableStateOf("") }
    val tasks = remember { mutableStateListOf("", "") }
    var othersAdd by remember { mutableStateOf(true) }
    var othersMark by remember { mutableStateOf(true) }
    val canSend = title.isNotBlank() && tasks.any { it.isNotBlank() }
    Surface(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .padding(horizontal = 16.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(Lang.getString(R.string.XgramChecklistNew), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Column(
          modifier = Modifier
            .heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
        ) {
          OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= titleMax) title = it },
            label = { Text(Lang.getString(R.string.XgramChecklistTitle)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          Spacer(modifier = Modifier.height(12.dp))
          tasks.forEachIndexed { index, task ->
            OutlinedTextField(
              value = task,
              onValueChange = { value ->
                if (value.length <= taskMax) {
                  tasks[index] = value
                  if (index == tasks.lastIndex && value.isNotEmpty() && tasks.size < maxTasks) {
                    tasks.add("") // the next task's row
                  }
                }
              },
              label = { Text(Lang.getString(R.string.XgramChecklistTaskNumber, index + 1)) },
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(Lang.getString(R.string.XgramChecklistOthersAdd), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Switch(checked = othersAdd, onCheckedChange = { othersAdd = it })
          }
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(Lang.getString(R.string.XgramChecklistOthersMark), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Switch(checked = othersMark, onCheckedChange = { othersMark = it })
          }
        }
        DialogButtons(neutral = null) {
          TextButton(onClick = dismiss) {
            Text(Lang.getString(R.string.Cancel))
          }
          TextButton(enabled = canSend, onClick = {
            dismiss()
            onSend(title.trim(), tasks.map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray(), othersAdd, othersMark)
          }) {
            Text(Lang.getString(R.string.Send))
          }
        }
      }
    }
  }

  fun interface EventDatePicker {
    fun pick(onPicked: me.vkryl.core.lambda.RunnableLong)
  }

  fun interface EventCallback {
    /** Sends it; what is in the way otherwise, to show under the fields. */
    fun send(): String?
  }

  /**
   * XGram: a new event for a group ([XgramEvents]): what, when, where and a note. Everything goes into [draft] as it is
   * written, so nothing is lost by a tap beside the dialog. The classic design has a page: chats/XgramEventController.
   */
  @JvmStatic
  fun showEventComposer(context: Context, draft: XgramEvents.Draft, picker: EventDatePicker, onSend: EventCallback): Boolean {
    return show(context) { dismiss -> EventContent(draft, picker, dismiss, onSend) }
  }

  @Composable
  private fun EventContent(draft: XgramEvents.Draft, picker: EventDatePicker, dismiss: () -> Unit, onSend: EventCallback) {
    var title by remember { mutableStateOf(draft.title) }
    var millis by remember { mutableStateOf(draft.millis) }
    var place by remember { mutableStateOf(draft.place) }
    var note by remember { mutableStateOf(draft.note) }
    var problem by remember { mutableStateOf<String?>(null) }
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    Surface(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .padding(horizontal = 16.dp)
        .consumeTaps(),
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          // scrolls with the fields: with the keyboard open on a small phone they need its room
          Text(Lang.getString(R.string.XgramEventNew), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = 8.dp))
          OutlinedTextField(
            value = title,
            onValueChange = {
              title = it.take(XgramEvents.TITLE_MAX)
              draft.title = title
            },
            label = { Text(Lang.getString(R.string.XgramChecklistTitle)) },
            singleLine = true,
            keyboardOptions = sentences,
            modifier = Modifier.fillMaxWidth()
          )
          val focus = LocalFocusManager.current
          EventDateField(if (millis != 0L) XgramEvents.dateText(millis) else "") {
            focus.clearFocus()
            picker.pick { picked ->
              millis = picked
              draft.millis = picked
              problem = null
            }
          }
          OutlinedTextField(
            value = place,
            onValueChange = {
              place = it.take(XgramEvents.PLACE_MAX)
              draft.place = place
            },
            label = { Text(Lang.getString(R.string.XgramEventPlace)) },
            singleLine = true,
            keyboardOptions = sentences,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = note,
            onValueChange = {
              note = it.take(XgramEvents.NOTE_MAX)
              draft.note = note
            },
            label = { Text(Lang.getString(R.string.XgramEventNote)) },
            maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth()
          )
          Text(
            text = Lang.getString(R.string.XgramEventInfo),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
          )
        }
        problem?.let { // under the fields, in sight wherever they are scrolled to
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
              .padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
              .semantics { liveRegion = LiveRegionMode.Polite } // TalkBack says why nothing was sent
          )
        }
        DialogButtons(neutral = null) {
          TextButton(
            onClick = {
              XgramEvents.forget(draft) // a tap beside the dialog keeps it
              dismiss()
            },
            shapes = ButtonDefaults.shapes()
          ) {
            Text(Lang.getString(R.string.Cancel))
          }
          Button(
            onClick = {
              problem = onSend.send()
              if (problem == null) dismiss()
            },
            shapes = ButtonDefaults.shapes(),
            enabled = title.isNotBlank() && millis != 0L,
            contentPadding = ButtonDefaults.SmallContentPadding
          ) {
            Text(Lang.getString(R.string.Send))
          }
        }
      }
    }
  }

  /** A field that is not written in: a tap anywhere on it opens the date and time picker. */
  @Composable
  private fun EventDateField(text: String, onClick: () -> Unit) {
    val label = Lang.getString(R.string.XgramEventWhen)
    Box {
      OutlinedTextField(
        value = text,
        onValueChange = { },
        readOnly = true,
        label = { Text(label) },
        trailingIcon = { Icon(painterResource(R.drawable.baseline_date_range_24), contentDescription = null) },
        modifier = Modifier
          .fillMaxWidth()
          .focusProperties { canFocus = false }
          .clearAndSetSemantics { }
      )
      Box(
        modifier = Modifier
          .matchParentSize()
          .padding(top = 8.dp) // the label's half above the outline
          .clip(MaterialTheme.shapes.extraSmall)
          .clickable(role = Role.Button, onClick = onClick)
          .semantics { contentDescription = if (text.isEmpty()) label else "$label, $text" }
      )
    }
  }

  fun interface EffectCallback {
    fun onEffectPicked(effectId: Long)
  }

  /**
   * XGram: message effects (Telegram): the effects that can be sent, as a grid of their emoji in an M3E dialog; a tap
   * picks one and closes it. Expressive only (Telegram X's option list stands in without it).
   */
  @JvmStatic
  fun showEffectPicker(context: Context, title: String, effects: List<org.drinkless.tdlib.TdApi.MessageEffect>, onPick: EffectCallback): Boolean {
    if (!XgramExpressive.isEnabled()) {
      return false
    }
    return show(context) { dismiss ->
      EffectPickerContent(title, effects, dismiss) { onPick.onEffectPicked(it) }
    }
  }

  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  private fun EffectPickerContent(title: String, effects: List<org.drinkless.tdlib.TdApi.MessageEffect>, dismiss: () -> Unit, onPick: (Long) -> Unit) {
    Surface(
      modifier = Modifier
        .widthIn(max = 420.dp)
        .padding(horizontal = 24.dp)
        // taps between the emoji stay in the dialog instead of reaching the scrim behind it
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        FlowRow(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          effects.forEach { effect ->
            Box(
              modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .clickable {
                  dismiss()
                  onPick(effect.id)
                },
              contentAlignment = Alignment.Center
            ) {
              Text(effect.emoji, fontSize = 30.sp)
            }
          }
        }
        DialogButtons(neutral = null) {
          TextButton(onClick = dismiss) {
            Text(Lang.getString(R.string.Cancel))
          }
        }
      }
    }
  }

  /**
   * A dialog window with [content] centred over the 32% scrim; a tap on the scrim or back dismisses it. [forceDark]
   * draws it with the dark scheme whatever the app theme (the media viewer's forced night theme). The window resizes
   * for the keyboard, so a dialog with text fields stays centred above it. It is edge to edge ([XgramDialogWindow]):
   * transparent system bars over the dimmed app, the dialog inside the safe area.
   */
  /**
   * A modal bottom sheet over a Telegram X page, up to 90% of the window tall. [content] gets a way to close it: the
   * sheet slides away first, then what it is given runs (nothing, when the sheet was closed otherwise meanwhile).
   */
  internal fun showSheet(context: Context, classic: Boolean = !XgramExpressive.isEnabled(), content: @Composable (close: (after: () -> Unit) -> Unit) -> Unit): Boolean =
    show(context, sheet = true, classic = classic) { dismiss ->
      val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      val scope = rememberCoroutineScope()
      val close: (() -> Unit) -> Unit = { after ->
        scope.launch { state.hide() }.invokeOnCompletion { stopped ->
          dismiss()
          if (stopped == null) after()
        }
      }
      if (classic) {
        // Telegram X's own sheets: square, without a handle, in the window's color
        ModalBottomSheet(onDismissRequest = dismiss, sheetState = state, shape = RectangleShape, containerColor = MaterialTheme.colorScheme.surface, dragHandle = null) { content(close) }
      } else {
        ModalBottomSheet(onDismissRequest = dismiss, sheetState = state) { content(close) }
      }
    }

  /**
   * [sheet]: the content is a sheet with a scrim and a motion of its own; the window under it stays clear. [classic]: in
   * the colors and shapes of the classic design ([XgramClassicTheme]), which is what the app is in unless told otherwise. Not
   * forced dark over a light theme: that one has no dark colors.
   */
  internal fun show(context: Context, forceDark: Boolean = false, sheet: Boolean = false, classic: Boolean = !XgramExpressive.isEnabled(), content: @Composable (dismiss: () -> Unit) -> Unit): Boolean {
    return try {
      val owner = XgramComposeOwner()
      val dialog = Dialog(context)
      dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
      val dismiss: () -> Unit = {
        if (dialog.isShowing) {
          dialog.dismiss()
        }
      }
      val dark = forceDark || Theme.isDark()
      val pureBlack = dark && XgramAmoled.isEnabled()
      XgramComposeFlags.ensure()
      val view = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(owner.lifecycle))
        setViewTreeLifecycleOwner(owner)
        setViewTreeViewModelStoreOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setContent {
          XgramM3Theme(dark = dark, themeVersion = 0) {
            CompositionLocalProvider(LocalPureBlack provides pureBlack) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = dismiss)
                  .windowInsetsPadding(WindowInsets.safeDrawing), // the window is edge to edge: clear of the bars and the keyboard
                contentAlignment = Alignment.Center
              ) {
                if (classic && dark == Theme.isDark()) XgramClassicTheme(dark) { content(dismiss) }
                else if (classic) MaterialTheme(shapes = ClassicShapes) { content(dismiss) } // dark over a photo, in a light theme: only the corners
                else content(dismiss)
              }
            }
          }
        }
      }
      dialog.setContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
      dialog.setCanceledOnTouchOutside(true)
      dialog.window?.let { window ->
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (sheet) {
          window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        } else {
          window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
          window.setDimAmount(SCRIM)
        }
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // Transparent system bars over the dimmed app, not an opaque black navigation bar
        XgramDialogWindow.edgeToEdge(window, context, dark)
      }
      if (!sheet) {
        XgramAppMotion.dialogWindow(dialog)
      }
      dialog.setOnDismissListener { owner.destroy() }
      owner.moveTo(Lifecycle.State.RESUMED)
      dialog.show()
      // Hidden while the call screen shows over the lock screen, as the AlertDialogs (BaseActivity.modifyAlert)
      org.thunderdog.challegram.BaseActivity.xgramTrackDialog(context, dialog)
      true
    } catch (t: Throwable) {
      android.util.Log.e("XGram", "Compose picker failed", t)
      false
    }
  }

  /** The dialog's buttons: an optional neutral one at the start, then the others at the end, 8dp apart. */
  @Composable
  private fun DialogButtons(neutral: (@Composable () -> Unit)?, buttons: @Composable () -> Unit) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (neutral != null) {
        neutral()
      }
      Spacer(Modifier.weight(1f))
      Row(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        buttons()
      }
    }
  }

  @Composable
  private fun DatePickerContent(
    initialDay: Long,
    minDay: Long,
    maxDay: Long,
    years: IntRange,
    neutralLabel: String?,
    confirmLabel: String,
    dismiss: () -> Unit,
    onGo: (Long) -> Unit,
    onBeginning: () -> Unit
  ) {
    val selectable = remember(minDay, maxDay, years) {
      object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in minDay..maxDay
        override fun isSelectableYear(year: Int): Boolean = year in years
      }
    }
    val state = rememberDatePickerState(
      initialSelectedDateMillis = initialDay,
      initialDisplayedMonthMillis = initialDay,
      yearRange = years,
      initialDisplayMode = DisplayMode.Picker,
      selectableDates = selectable
    )
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    // The picker is 360dp wide: on a narrower window (the cover screen with a large display size) it scales down
    // instead of cutting the week's last day.
    BoxWithConstraints(contentAlignment = Alignment.Center) {
      val scale = if (maxWidth < DATE_PICKER_WIDTH) maxWidth / DATE_PICKER_WIDTH else 1f
      Surface(
        modifier = Modifier
          .requiredWidth(DATE_PICKER_WIDTH)
          .wrapContentHeight()
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
          },
        shape = MaterialTheme.shapes.extraLarge,
        color = container
      ) {
        Column {
          DatePicker(
            state = state,
            colors = DatePickerDefaults.colors(containerColor = container),
            showModeToggle = true
          )
          DialogButtons(
            neutral = if (neutralLabel != null) {
              {
                TextButton(onClick = {
                  dismiss()
                  onBeginning()
                }) {
                  Text(neutralLabel)
                }
              }
            } else null
          ) {
            TextButton(onClick = dismiss) {
              Text(Lang.getString(R.string.Cancel))
            }
            TextButton(
              onClick = {
                val picked = state.selectedDateMillis
                dismiss()
                if (picked != null) {
                  onGo(picked)
                }
              },
              enabled = state.selectedDateMillis != null
            ) {
              Text(confirmLabel)
            }
          }
        }
      }
    }
  }

  /**
   * The hour and the minute, in Material 3 Expressive's shapes: two number wheels (material3 1.6), the clock, or typed
   * in ([XgramSettings.timePickerMode]).
   */
  @Composable
  private fun TimeFields(state: TimePickerState, mode: Int, clockLayout: TimePickerLayoutType) {
    val shapes = TimePickerDefaults.shapes()
    val effects = effectsSpec<Float>()
    AnimatedContent(
      targetState = mode,
      transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) using SizeTransform(clip = false) },
      contentAlignment = Alignment.TopCenter,
      label = "xgramTimeMode"
    ) { shown ->
      Box(modifier = Modifier.padding(bottom = 16.dp)) {
        when (shown) {
          XgramSettings.TIME_PICKER_CLOCK -> TimePicker(state = state, shapes = shapes, layoutType = clockLayout)
          XgramSettings.TIME_PICKER_KEYBOARD -> TimeInput(state = state, shapes = shapes)
          else -> TimeWheels(state)
        }
      }
    }
  }

  /** How many numbers a flick on a wheel can pass. */
  private const val FLING_HOURS = 6
  private const val FLING_MINUTES = 20

  /**
   * material3's TimeScroll (two [ScrollField]s and AM/PM), made here because its flicks go one number at a time, and a
   * flick of its hours stops halfway: it scrolls to each hour that passes by.
   */
  @Composable
  private fun TimeWheels(state: TimePickerState) {
    val hours = if (state.is24hour) 24 else 12
    val hourState = rememberScrollFieldState(hours, remember { hourOption(state) })
    val minuteState = rememberScrollFieldState(60, remember { state.minute })
    LaunchedEffect(hourState.selectedOption) {
      val option = hourState.selectedOption
      var step = option - hourOption(state)
      if (step != 0) {
        if (!state.is24hour) {
          // The shorter way around: from 11 on to 12 is an hour later, so AM turns into PM (and back)
          step = if (step > 6) step - 12 else if (step < -6) step + 12 else step
        }
        state.hour = if (state.is24hour) option else Math.floorMod(state.hour + step, 24)
      }
    }
    LaunchedEffect(minuteState.selectedOption) {
      state.minute = minuteState.selectedOption
    }
    // Set from outside (a time already passed moves to the earliest one left): the wheels follow, never under a finger
    LaunchedEffect(state.hour, hourState.isScrollInProgress) {
      if (!hourState.isScrollInProgress && hourState.selectedOption != hourOption(state)) {
        hourState.scrollToOption(hourOption(state))
      }
    }
    LaunchedEffect(state.minute, minuteState.isScrollInProgress) {
      if (!minuteState.isScrollInProgress && minuteState.selectedOption != state.minute) {
        minuteState.scrollToOption(state.minute)
      }
    }
    Row {
      // Hours before minutes, in every language, as the library's
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        ScrollField(
          state = hourState,
          contentDescription = Lang.getString(R.string.XgramTimeHour),
          modifier = Modifier.size(width = 100.dp, height = 120.dp),
          fieldAccessibilityDescription = { index -> (if (state.is24hour) index else index + 1).toString() },
          flingBehavior = ScrollFieldDefaults.flingBehavior(hourState, maxFlingItems = FLING_HOURS),
          field = { index, selected, enabled ->
            ScrollFieldDefaults.Item(index = if (state.is24hour) index else index + 1, selected = selected, enabled = enabled)
          }
        )
        Box(modifier = Modifier.size(width = 16.dp, height = 120.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
          Text(":", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        ScrollField(
          state = minuteState,
          contentDescription = Lang.getString(R.string.XgramTimeMinute),
          modifier = Modifier.size(width = 100.dp, height = 120.dp),
          fieldAccessibilityDescription = { index -> index.toString() },
          flingBehavior = ScrollFieldDefaults.flingBehavior(minuteState, maxFlingItems = FLING_MINUTES)
        )
      }
      if (!state.is24hour) {
        val names = remember { java.text.DateFormatSymbols.getInstance().amPmStrings }
        val pm = state.hour >= 12
        Column(
          modifier = Modifier.padding(start = 8.dp).selectableGroup(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          HalfOfDay(names[0], !pm) { if (state.hour >= 12) state.hour -= 12 }
          HalfOfDay(names[1], pm) { if (state.hour < 12) state.hour += 12 }
        }
      }
    }
  }

  /** The place of the hour on its wheel: 0 to 23, or 1 to 12 with AM and PM. */
  private fun hourOption(state: TimePickerState): Int = if (state.is24hour) state.hour else (state.hour + 11) % 12

  /** AM or PM next to the wheels: a circle, a rounded square once chosen (the library's own, which is private). */
  @Composable
  private fun HalfOfDay(name: String, chosen: Boolean, onChoose: () -> Unit) {
    ToggleButton(
      checked = chosen,
      onCheckedChange = { onChoose() },
      modifier = Modifier.size(56.dp).semantics { role = Role.RadioButton },
      shapes = ToggleButtonShapes(CircleShape, RoundedCornerShape(12.dp), RoundedCornerShape(12.dp)),
      colors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
      ),
      contentPadding = PaddingValues(0.dp)
    ) {
      Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
  }

  /** The dialog's [title] and, at the end, how the time is asked for: wheels, the clock, or typing. The last one is kept. */
  @Composable
  private fun TimeTitle(title: String, mode: Int, onMode: (Int) -> Unit) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 12.dp)
      )
      Row(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        TimeMode(XgramSettings.TIME_PICKER_WHEELS, mode, R.drawable.xgram_time_wheels_24, R.string.XgramR5ChatTimeWheels, ButtonGroupDefaults.connectedLeadingButtonShapes(), onMode)
        TimeMode(XgramSettings.TIME_PICKER_CLOCK, mode, R.drawable.baseline_schedule_24, R.string.XgramR5ChatTimeDial, ButtonGroupDefaults.connectedMiddleButtonShapes(), onMode)
        TimeMode(XgramSettings.TIME_PICKER_KEYBOARD, mode, R.drawable.baseline_keyboard_24, R.string.XgramR5ChatTimeTypeIn, ButtonGroupDefaults.connectedTrailingButtonShapes(), onMode)
      }
    }
  }

  @Composable
  private fun TimeMode(mode: Int, current: Int, icon: Int, name: Int, shapes: ToggleButtonShapes, onMode: (Int) -> Unit) {
    ToggleButton(
      checked = mode == current,
      onCheckedChange = {
        if (mode != current) {
          XgramSettings.instance().setTimePickerMode(mode)
          onMode(mode)
        }
      },
      modifier = Modifier.size(width = 48.dp, height = 40.dp).semantics { role = Role.RadioButton },
      shapes = shapes,
      colors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
      ),
      contentPadding = PaddingValues(0.dp)
    ) {
      Icon(painter = painterResource(XgramIconPack.map(icon)), contentDescription = Lang.getString(name), modifier = Modifier.size(20.dp))
    }
  }

  /** A time typed in that doesn't exist (minute 75) can't be confirmed: the field is red then. */
  private fun canConfirm(state: TimePickerState, mode: Int): Boolean = mode != XgramSettings.TIME_PICKER_KEYBOARD || state.isInputValid

  @Composable
  private fun TimePickerContent(
    title: String?,
    hourOfDay: Int,
    minute: Int,
    is24Hour: Boolean,
    dismiss: () -> Unit,
    onPick: (Int, Int) -> Unit
  ) {
    val state = rememberTimePickerState(initialHour = hourOfDay, initialMinute = minute, is24Hour = is24Hour)
    var mode by rememberSaveable { mutableStateOf(XgramSettings.instance().timePickerMode()) }
    Surface(
      modifier = Modifier.wrapContentHeight(),
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(
        // As wide as the wheels need; the clock next to its numbers (a phone on its side) needs more
        modifier = Modifier.widthIn(max = if (mode == XgramSettings.TIME_PICKER_CLOCK && TimePickerDefaults.layoutType() == TimePickerLayoutType.Horizontal) 560.dp else 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        TimeTitle(title ?: Lang.getString(R.string.XgramR5ChatSelectTime), mode) { mode = it }
        Box(modifier = Modifier.padding(horizontal = 24.dp)) {
          TimeFields(state, mode, TimePickerDefaults.layoutType())
        }
        DialogButtons(neutral = null) {
          TextButton(onClick = dismiss) {
            Text(Lang.getString(R.string.Cancel))
          }
          TextButton(enabled = canConfirm(state, mode), onClick = {
            val h = state.hour
            val m = state.minute
            dismiss()
            onPick(h, m)
          }) {
            Text(Lang.getString(R.string.OK))
          }
        }
      }
    }
  }

  // Round 6: motion of the dialogs' step changes (Reduce motion: no animation)

  @Composable
  private fun <T> effectsSpec(): FiniteAnimationSpec<T> =
    if (XgramMotion.reduce()) snap() else MaterialTheme.motionScheme.defaultEffectsSpec()

  /** Swallows taps on the dialog's container, so only the scrim around it dismisses. */
  @Composable
  private fun Modifier.consumeTaps(): Modifier =
    this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})

  // Round 6: date, then time (schedule message, restrict / ban until, invite link expiry, emoji status until)

  /** A label for the confirm button of [showDateTimePicker] for the picked moment ("Send today at 10:00"). */
  fun interface MomentLabel {
    fun label(millis: Long): String
  }

  fun interface MomentCallback {
    fun onPicked(millis: Long)
  }

  /**
   * The M3 date picker (today to [maxDays] days ahead) and then, in the same dialog, the M3 time picker (dial, with the
   * toggle to the input fields), with [title] above both. The confirm button says [label] of the picked moment and
   * keeps it up to date; a moment that has already passed shows a snackbar and moves the clock to the earliest time
   * left. [nowMillis] is the server time (Tdlib.currentTimeMillis); [forceDark] uses the dark scheme (media viewer);
   * [startMillis] is the moment it opens at (0, or one that has passed: two minutes from now).
   * Returns false when the dialog could not be shown: the caller then shows Telegram X's wheel. Main thread.
   */
  @JvmStatic
  fun showDateTimePicker(
    context: Context,
    title: String?,
    nowMillis: Long,
    maxDays: Int,
    is24Hour: Boolean,
    forceDark: Boolean,
    label: MomentLabel,
    startMillis: Long = 0L,
    onPick: MomentCallback
  ): Boolean {
    if (!XgramExpressive.isEnabled()) {
      return false
    }
    val offset = nowMillis - System.currentTimeMillis()
    val max = Calendar.getInstance()
    max.timeInMillis = nowMillis
    max.add(Calendar.DAY_OF_MONTH, Math.max(1, maxDays))
    val minDay = utcDay(nowMillis)
    val maxDay = utcDay(max.timeInMillis)
    val years = yearOf(nowMillis)..yearOf(max.timeInMillis)
    return show(context, forceDark) { dismiss ->
      DateTimeContent(title, minDay, maxDay, years, offset, startMillis, is24Hour, label, dismiss) { millis -> onPick.onPicked(millis) }
    }
  }

  /** The local moment of the UTC day [utcDayMillis] (the date picker's selection) at [hour]:[minute]. */
  private fun momentOf(utcDayMillis: Long, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    utc.timeInMillis = utcDayMillis
    val local = Calendar.getInstance()
    local.clear()
    local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), hour, minute, 0)
    return local.timeInMillis
  }

  @Composable
  private fun DateTimeContent(
    title: String?,
    minDay: Long,
    maxDay: Long,
    years: IntRange,
    offset: Long,
    startMillis: Long,
    is24Hour: Boolean,
    label: MomentLabel,
    dismiss: () -> Unit,
    onPick: (Long) -> Unit
  ) {
    val startDay = if (startMillis != 0L) utcDay(startMillis).coerceIn(minDay, maxDay) else minDay
    val selectable = remember(minDay, maxDay, years) {
      object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in minDay..maxDay
        override fun isSelectableYear(year: Int): Boolean = year in years
      }
    }
    val dateState = rememberDatePickerState(
      initialSelectedDateMillis = startDay,
      initialDisplayedMonthMillis = startDay,
      yearRange = years,
      initialDisplayMode = DisplayMode.Picker,
      selectableDates = selectable
    )
    // The clock opens at the time asked for, or two minutes ahead, as Telegram X's wheels
    val start = remember {
      val c = Calendar.getInstance()
      c.timeInMillis = System.currentTimeMillis() + offset
      c.add(Calendar.MINUTE, 2)
      if (startMillis > c.timeInMillis) c.timeInMillis = startMillis
      c
    }
    val timeState = rememberTimePickerState(
      initialHour = start.get(Calendar.HOUR_OF_DAY),
      initialMinute = start.get(Calendar.MINUTE),
      is24Hour = is24Hour
    )
    var timeStep by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(XgramSettings.instance().timePickerMode()) }
    var pastAt by remember { mutableStateOf(-1) } // the time set in place of one already passed: the error goes when it changes
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val effects = effectsSpec<Float>()
    BoxWithConstraints(contentAlignment = Alignment.Center) {
      val scale = if (maxWidth < DATE_PICKER_WIDTH) maxWidth / DATE_PICKER_WIDTH else 1f
      Surface(
        modifier = Modifier
          .requiredWidth(DATE_PICKER_WIDTH)
          .wrapContentHeight()
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
          }
          .consumeTaps(),
        shape = MaterialTheme.shapes.extraLarge,
        color = container
      ) {
        AnimatedContent(
          targetState = timeStep,
          transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) using SizeTransform(clip = false) },
          label = "xgramDateTimeStep"
        ) { onTime ->
          if (!onTime) {
            Column {
              DatePicker(
                state = dateState,
                colors = DatePickerDefaults.colors(containerColor = container),
                title = if (title != null) {
                  {
                    Text(
                      text = title,
                      modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                } else null,
                showModeToggle = true
              )
              DialogButtons(neutral = null) {
                TextButton(onClick = dismiss, shapes = ButtonDefaults.shapes()) {
                  Text(Lang.getString(R.string.Cancel))
                }
                Button(
                  onClick = {
                    pastAt = -1
                    timeStep = true
                  },
                  shapes = ButtonDefaults.shapes(),
                  enabled = dateState.selectedDateMillis != null,
                  contentPadding = ButtonDefaults.SmallContentPadding
                ) {
                  Text(Lang.getString(R.string.XgramR6B1Next))
                }
              }
            }
          } else {
            val day = dateState.selectedDateMillis ?: minDay
            val moment = momentOf(day, timeState.hour, timeState.minute)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              TimeTitle(title ?: Lang.getString(R.string.XgramR6B1SelectTime), mode) { mode = it }
              Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                TimeFields(timeState, mode, TimePickerLayoutType.Vertical)
              }
              if (pastAt == timeState.hour * 60 + timeState.minute) {
                Text(
                  text = Lang.getString(R.string.XgramR6B1PastTime),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
                )
              }
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Back and the confirm button share one end-aligned row, where the button is the
                // only weighted child and can take all the width Back leaves
                Row(
                  modifier = Modifier.weight(1f),
                  horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  TextButton(onClick = { timeStep = false }, shapes = ButtonDefaults.shapes()) {
                    Text(Lang.getString(R.string.XgramR6B1Back))
                  }
                  Spacer(Modifier.width(8.dp))
                  Button(
                    onClick = {
                      val now = System.currentTimeMillis() + offset
                      val picked = momentOf(dateState.selectedDateMillis ?: minDay, timeState.hour, timeState.minute)
                      if (picked > now) {
                        dismiss()
                        onPick(picked)
                      } else {
                        // Already passed: the inline error shows and the clock moves to the earliest time left
                        val earliest = Calendar.getInstance()
                        earliest.timeInMillis = now
                        earliest.add(Calendar.MINUTE, 2)
                        if (utcDay(earliest.timeInMillis) == (dateState.selectedDateMillis ?: minDay)) {
                          timeState.hour = earliest.get(Calendar.HOUR_OF_DAY)
                          timeState.minute = earliest.get(Calendar.MINUTE)
                          pastAt = timeState.hour * 60 + timeState.minute
                        } else {
                          // Two minutes from now is already tomorrow: back to the calendar
                          timeStep = false
                        }
                      }
                    },
                    enabled = canConfirm(timeState, mode),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = ButtonDefaults.SmallContentPadding
                  ) {
                    Text(label.label(moment), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Round 6: birthday

  /** The result of a birthday request: null closes the dialog, an error message keeps it open and shows it. Main thread. */
  fun interface BirthdayResult {
    fun done(error: String?)
  }

  fun interface BirthdaySave {
    /** [month] is 1-based (TdApi.Birthdate), [year] 0 when it was left empty. Call [result] when the request ends. */
    fun onSave(day: Int, month: Int, year: Int, result: BirthdayResult)
  }

  fun interface BirthdayRemove {
    fun onRemove(result: BirthdayResult)
  }

  /** The earliest birth year Telegram X's picker offers. */
  private const val MIN_BIRTH_YEAR = 1875

  /**
   * The birthday as an M3 date-input dialog: a filled "Month" dropdown, then the filled numeric "Day" and optional
   * "Year" fields, with errors for a day the month doesn't have, 29 February of a common year, a year out of range or a
   * date in the future. Save (or the keyboard's Done) asks to confirm, as Telegram X does (there is a time frame before
   * the date can change again), then runs [onSave]; "Remove birthday" ([onRemove], when [canRemove]) sits at the
   * start. [day] and [month] (1-based) may be 0 for empty fields, [year] 0 for none. Returns false when it could not
   * be shown (the caller then shows Telegram X's wheel). Main thread.
   */
  @JvmStatic
  fun showBirthdayPicker(
    context: Context,
    day: Int,
    month: Int,
    year: Int,
    canRemove: Boolean,
    onSave: BirthdaySave,
    onRemove: BirthdayRemove?
  ): Boolean {
    if (!XgramExpressive.isEnabled()) {
      return false
    }
    return show(context) { dismiss ->
      BirthdayContent(day, month, year, canRemove && onRemove != null, dismiss, onSave, onRemove)
    }
  }

  /**
   * Suggest a birthday to someone else (Telegram's SuggestUserBirthdate): the same date input, titled "Suggest a
   * birthday", sent with "Suggest" without the confirmation step (they choose whether to use it). Shown in either design.
   */
  @JvmStatic
  fun showBirthdaySuggest(context: Context, name: String, onSave: BirthdaySave): Boolean {
    return show(context) { dismiss ->
      BirthdayContent(0, 0, 0, false, dismiss, onSave, null, suggestTo = name)
    }
  }

  /** Stand-alone month names ("October", not the genitive form some languages use in dates), capitalized. */
  private fun monthNames(): Array<String> {
    val locale = Lang.locale()
    var names: Array<String>? = null
    try {
      names = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        android.icu.text.DateFormatSymbols.getInstance(locale)
          .getMonths(android.icu.text.DateFormatSymbols.STANDALONE, android.icu.text.DateFormatSymbols.WIDE)
      } else {
        java.text.DateFormatSymbols.getInstance(locale).months
      }
    } catch (ignored: Throwable) { }
    val raw: Array<String> = if (names != null && names.size >= 12) names else Lang.getMonths(locale)
    return Array(12) { i ->
      val name = if (i < raw.size) raw[i] else (i + 1).toString()
      if (name.isNotEmpty() && name[0].isLowerCase()) name.substring(0, 1).uppercase(locale) + name.substring(1) else name
    }
  }

  /** Days in [month] (1-based) of [year]; with no year, of a leap year, so 29 February stays possible. */
  private fun daysIn(month: Int, year: Int): Int {
    val c = Calendar.getInstance()
    c.clear()
    c.set(if (year > 0) year else 2024, month - 1, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  @Composable
  private fun BirthdayContent(
    initialDay: Int,
    initialMonth: Int,
    initialYear: Int,
    canRemove: Boolean,
    dismiss: () -> Unit,
    onSave: BirthdaySave,
    onRemove: BirthdayRemove?,
    suggestTo: String? = null
  ) {
    val months = remember { monthNames() }
    val today = remember { Calendar.getInstance() }
    val thisYear = today.get(Calendar.YEAR)
    val thisMonth = today.get(Calendar.MONTH) + 1
    val thisDay = today.get(Calendar.DAY_OF_MONTH)

    var month by remember { mutableStateOf(if (initialMonth in 1..12) initialMonth else 0) }
    var dayText by remember { mutableStateOf(if (initialDay in 1..31) initialDay.toString() else "") }
    var yearText by remember { mutableStateOf(if (initialYear in MIN_BIRTH_YEAR..thisYear) initialYear.toString() else "") }
    var monthExpanded by remember { mutableStateOf(false) }
    var dayFocused by remember { mutableStateOf(false) }
    var yearFocused by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val day = dayText.toIntOrNull() ?: 0
    val year = yearText.toIntOrNull() ?: 0
    val yearInRange = yearText.length == 4 && year in MIN_BIRTH_YEAR..thisYear
    val yearValid = yearText.isEmpty() || yearInRange
    val maxDay = if (month == 0) 31 else daysIn(month, if (yearInRange) year else 0)
    val dayValid = day in 1..maxDay
    val notLeap = month == 2 && day == 29 && yearInRange && maxDay < 29
    val future = yearInRange && month != 0 && dayValid &&
      (year > thisYear || (year == thisYear && (month > thisMonth || (month == thisMonth && day > thisDay))))
    val canSave = month != 0 && dayValid && yearValid && !future && !busy

    val dayError = dayText.isNotEmpty() && !dayValid && (notLeap || dayText.length >= 2 || !dayFocused)
    val yearError = future || (yearText.isNotEmpty() && !yearValid && (yearText.length >= 4 || !yearFocused))
    val dayMessage = when {
      !dayError -> ""
      notLeap -> Lang.getString(R.string.XgramR6B1BirthdayNotLeap, year)
      else -> Lang.getString(R.string.XgramR6B1BirthdayDayRange, maxDay)
    }
    val yearMessage = when {
      future -> Lang.getString(R.string.XgramR6B1BirthdayFuture)
      yearError -> Lang.getString(R.string.XgramR6B1BirthdayYearRange, MIN_BIRTH_YEAR, thisYear)
      else -> Lang.getString(R.string.XgramR6B1Optional)
    }

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val save: () -> Unit = {
      busy = true
      error = null
      onSave.onSave(day, month, if (yearInRange) year else 0) { failure ->
        busy = false
        if (failure == null) {
          dismiss()
        } else {
          error = failure
        }
      }
    }
    val toConfirm: () -> Unit = {
      if (canSave) {
        focusManager.clearFocus()
        keyboard?.hide()
        error = null
        if (suggestTo != null) {
          save() // a suggestion: nothing to confirm
        } else {
          confirming = true
        }
      }
    }
    val effects = effectsSpec<Float>()
    val menuColor = if (LocalPureBlack.current) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer

    Surface(
      modifier = Modifier
        .padding(24.dp)
        .widthIn(min = 280.dp, max = 400.dp)
        .fillMaxWidth()
        .wrapContentHeight()
        .consumeTaps(),
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
      Column(modifier = Modifier.padding(top = 24.dp)) {
        Text(
          text = if (suggestTo != null) Lang.getString(R.string.XgramBirthdaySuggestTitle, suggestTo) else Lang.getString(R.string.BirthdayPopupTitle),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
          targetState = confirming,
          transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) using SizeTransform(clip = false) },
          label = "xgramBirthdayStep"
        ) { onConfirm ->
          if (!onConfirm) {
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
              ExposedDropdownMenuBox(
                expanded = monthExpanded,
                onExpandedChange = { if (!busy) monthExpanded = it }
              ) {
                TextField(
                  value = if (month in 1..12) months[month - 1] else "",
                  onValueChange = { },
                  readOnly = true,
                  singleLine = true,
                  enabled = !busy,
                  label = { Text(Lang.getString(R.string.XgramR6B1BirthdayMonth)) },
                  trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                  colors = ExposedDropdownMenuDefaults.textFieldColors(),
                  modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                )
                ExposedDropdownMenu(
                  expanded = monthExpanded,
                  onDismissRequest = { monthExpanded = false },
                  containerColor = menuColor
                ) {
                  months.forEachIndexed { index, name ->
                    DropdownMenuItem(
                      text = { Text(name) },
                      onClick = {
                        month = index + 1
                        monthExpanded = false
                      },
                      contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                  }
                }
              }
              Spacer(Modifier.height(8.dp))
              Row {
                TextField(
                  value = dayText,
                  onValueChange = { value -> dayText = value.filter { it in '0'..'9' }.take(2) },
                  singleLine = true,
                  enabled = !busy,
                  label = { Text(Lang.getString(R.string.XgramR6B1BirthdayDay)) },
                  isError = dayError,
                  supportingText = { Text(dayMessage, maxLines = 2) },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                  modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { dayFocused = it.isFocused }
                )
                Spacer(Modifier.width(8.dp))
                TextField(
                  value = yearText,
                  onValueChange = { value -> yearText = value.filter { it in '0'..'9' }.take(4) },
                  singleLine = true,
                  enabled = !busy,
                  label = { Text(Lang.getString(R.string.XgramR6B1BirthdayYear)) },
                  isError = yearError,
                  supportingText = { Text(yearMessage, maxLines = 2) },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                  keyboardActions = KeyboardActions(onDone = { toConfirm() }),
                  modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { yearFocused = it.isFocused }
                )
              }
            }
          } else {
            val warning = remember(day, month, year) { birthdayWarning(day, month, if (yearInRange) year else 0) }
            Text(
              text = warning,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
            )
          }
        }
        val message = error
        if (message != null) {
          Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 24.dp, end = 24.dp, top = 8.dp)
          )
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (canRemove && !confirming && onRemove != null) {
            // The Remove slot is the only weighted child: it takes all the width Cancel and Save leave
            Box(Modifier.weight(1f)) {
              TextButton(
                onClick = {
                  busy = true
                  error = null
                  onRemove.onRemove { failure ->
                    busy = false
                    if (failure == null) {
                      dismiss()
                    } else {
                      error = failure
                    }
                  }
                },
                enabled = !busy,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
              ) {
                Text(Lang.getString(R.string.XgramM3eR4preSbRemoveBirthday), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          } else {
            Spacer(Modifier.weight(1f))
          }
          TextButton(
            onClick = {
              if (confirming) {
                confirming = false
                error = null
              } else {
                dismiss()
              }
            },
            enabled = !busy,
            shapes = ButtonDefaults.shapes()
          ) {
            Text(Lang.getString(if (confirming) R.string.XgramR6B1Back else R.string.Cancel))
          }
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = {
              if (!confirming) {
                toConfirm()
              } else {
                save()
              }
            },
            enabled = canSave,
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.SmallContentPadding
          ) {
            Text(Lang.getString(if (suggestTo != null) R.string.XgramBirthdaySuggestButton else if (confirming) R.string.SetBirthdateOk else R.string.Save))
          }
        }
      }
    }
  }

  /** Telegram X's "Set birthdate to %1$s? There's a time frame…" with the date in medium weight. */
  private fun birthdayWarning(day: Int, month: Int, year: Int): AnnotatedString {
    val date = Lang.getBirthdate(TdApi.Birthdate(day, month, year), false, true).toString()
    val text = Lang.getString(R.string.SetBirthdateWarning, date)
    val start = text.indexOf(date)
    return buildAnnotatedString {
      append(text)
      if (start >= 0) {
        addStyle(SpanStyle(fontWeight = FontWeight.Medium), start, start + date.length)
      }
    }
  }
}
