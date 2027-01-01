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

package com.fahadali.xgram.compose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.PromptSpec
import com.fahadali.xgram.compose.xgramListState
import kotlinx.coroutines.launch
import org.thunderdog.challegram.R

/** The host's sheet or dialog, if any. Sheets and dialogs are windows of their own and handle back themselves. */
@Composable
fun XgramDialogSlot() {
  val host = LocalXgramHost.current
  val current = host.dialog
  // Keyed: a dialog that opens the next one (a chat link's message, then its title) must not hand it its own state, the
  // text typed so far
  key(current) {
    when (current) {
      is ChoiceSpec<*> -> ChoiceSheet(current) { host.dismissDialog() }
      is ConfirmSpec -> ConfirmDialog(current) { host.dismissDialog() }
      is PromptSpec -> PromptDialog(current) { host.dismissDialog() }
      else -> Unit
    }
  }
}

/** A choice with more options than this (time zones) is a lazy list that opens at the selected one. */
private const val LONG_CHOICE = 20

/** A modal bottom sheet with one choice: a tap selects, the sheet slides away, then the choice is applied. */
@Composable
fun ChoiceSheet(spec: ChoiceSpec<*>, onDismiss: () -> Unit) {
  val host = LocalXgramHost.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val labels = spec.labels
  val selectedIndex = spec.selectedIndex
  val long = labels.size > LONG_CHOICE
  val option: @Composable (Int) -> Unit = { index ->
    SettingsRadioRow(
      title = labels[index],
      subtitle = spec.subtitles.getOrNull(index),
      selected = index == selectedIndex,
      shapes = ListItemDefaults.segmentedShapes(index = index, count = labels.size),
      fontFamily = spec.fonts.getOrNull(index)
    ) {
      scope.launch { sheetState.hide() }.invokeOnCompletion {
        onDismiss()
        if (index != selectedIndex) {
          spec.pick(index)
          host.changed()
        }
      }
    }
  }
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .then(if (long) Modifier else Modifier.verticalScroll(rememberScrollState()))
        .padding(start = 16.dp, end = 16.dp, bottom = if (long) 0.dp else 24.dp)
    ) {
      // 16dp in, at the tiles' edge, as the View sheets' titles (OptionsLayout)
      Text(
        spec.title,
        modifier = Modifier.padding(bottom = 8.dp),
        style = MaterialTheme.typography.titleLarge
      )
      val info = spec.info
      if (info != null) {
        Text(
          info,
          modifier = Modifier.padding(bottom = 16.dp),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (long) {
        val listState = remember { xgramListState((selectedIndex - 2).coerceAtLeast(0)) }
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
          state = listState,
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
          items(labels.size) { index -> option(index) }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
          labels.indices.forEach { index -> option(index) }
        }
      }
    }
  }
}

@Composable
fun ConfirmDialog(spec: ConfirmSpec, onDismiss: () -> Unit) {
  val host = LocalXgramHost.current
  val cs = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(
        onClick = {
          onDismiss()
          spec.onConfirm()
          host.changed()
        },
        colors = if (spec.destructive || spec.check?.isOn == true) ButtonDefaults.textButtonColors(contentColor = cs.error) else ButtonDefaults.textButtonColors()
      ) {
        Text(spec.confirm)
      }
    },
    dismissButton = {
      TextButton(onClick = {
        onDismiss()
        spec.onOther()
      }) {
        Text(spec.other ?: str(R.string.Cancel))
      }
    },
    title = spec.title?.let { title -> { Text(title) } },
    text = {
      val check = spec.check
      if (check == null) {
        Text(spec.text)
      } else {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          Text(spec.text)
          Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.medium).toggleable(check.isOn, role = Role.Checkbox) { check.isOn = it }.heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Checkbox(checked = check.isOn, onCheckedChange = null, modifier = Modifier.padding(horizontal = 12.dp))
            Text(check.text, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface, modifier = Modifier.weight(1f))
          }
        }
      }
    }
  )
}

@Composable
fun PromptDialog(spec: PromptSpec, onDismiss: () -> Unit) {
  val host = LocalXgramHost.current
  var value by remember { mutableStateOf(TextFieldValue(spec.initial, TextRange(spec.initial.length))) }
  val focusRequester = remember { FocusRequester() }
  val done = {
    onDismiss()
    spec.onDone(value.text)
    host.changed()
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(onClick = done) {
        Text(spec.confirm)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(str(R.string.Cancel))
      }
    },
    title = { Text(spec.title) },
    text = {
      val keyboard = LocalSoftwareKeyboardController.current
      OutlinedTextField(
        value = value,
        onValueChange = { if (!spec.number || it.text.all { c -> c.isDigit() }) value = it },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        placeholder = spec.hint?.let { hint -> { Text(hint) } },
        singleLine = !spec.multiLine,
        maxLines = if (spec.multiLine) 8 else 1,
        keyboardOptions = KeyboardOptions(
          keyboardType = if (spec.number) KeyboardType.Number else KeyboardType.Unspecified,
          imeAction = if (spec.multiLine) ImeAction.Default else ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { done() })
      )
      // In the dialog's own composition, so the field is attached when this runs.
      LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
      }
    }
  )
}
