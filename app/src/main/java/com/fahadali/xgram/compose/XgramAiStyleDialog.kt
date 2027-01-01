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

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import com.fahadali.xgram.compose.ui.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang

/**
 * XGram: the user's own instruction for the AI that rewrites a text (AI editor): a name and what the AI should do. Telegram
 * keeps it as a style of the account (XgramAiTools.openOwnStyles).
 */
object XgramAiStyleDialog {
  fun interface SaveCallback {
    fun onSave(name: String, instruction: String)
  }

  /** [style]: the one to edit, null for a new one. [onDelete] only with a style. */
  @JvmStatic
  fun show(context: Context, style: TdApi.TextCompositionStyle?, nameMax: Int, instructionMax: Int, onSave: SaveCallback, onDelete: Runnable?): Boolean {
    return XgramR5ChatPickers.show(context) { dismiss ->
      Content(style, nameMax, instructionMax, dismiss, onSave, onDelete)
    }
  }

  @Composable
  private fun Content(style: TdApi.TextCompositionStyle?, nameMax: Int, instructionMax: Int, dismiss: () -> Unit, onSave: SaveCallback, onDelete: Runnable?) {
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(style?.title.orEmpty()) }
    var instruction by remember { mutableStateOf(style?.prompt.orEmpty()) }
    Surface(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .padding(horizontal = 24.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
      shape = MaterialTheme.shapes.extraLarge,
      color = cs.surfaceContainerHigh
    ) {
      Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
        Text(
          Lang.getString(R.string.XgramAiOwn), style = MaterialTheme.typography.headlineSmall, color = cs.onSurface,
          modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(16.dp))
        Column(
          Modifier
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            instruction, { instruction = it.take(instructionMax) }, label = { Text(Lang.getString(R.string.XgramAiOwnPrompt)) },
            placeholder = { Text(Lang.getString(R.string.XgramAiOwnPromptHint)) }, minLines = 3, maxLines = 8,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            name, { name = it.take(nameMax) }, label = { Text(Lang.getString(R.string.XgramAiOwnName)) },
            placeholder = { Text(Lang.getString(R.string.XgramAiOwnNameHint)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth()
          )
          Text(Lang.getString(R.string.XgramAiOwnInfo), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
          if (onDelete != null) {
            TextButton(onClick = {
              dismiss()
              onDelete.run()
            }) { Text(Lang.getString(R.string.Delete), color = cs.error) }
          }
          Spacer(Modifier.weight(1f))
          TextButton(onClick = dismiss) { Text(Lang.getString(R.string.Cancel)) }
          TextButton(enabled = name.isNotBlank() && instruction.isNotBlank(), onClick = {
            dismiss()
            onSave.onSave(name.trim(), instruction.trim())
          }) { Text(Lang.getString(R.string.Save)) }
        }
      }
    }
  }
}
