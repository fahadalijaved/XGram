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

import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI

/** Editing a note: the message is edited in place (Saved Messages have no time limit), with the styles the edit left alone. */
object XDriveNotes {
  /** Main thread; so is [done]: the edited message, or why it wasn't. */
  fun edit(tdlib: Tdlib, message: TdApi.Message, text: String, done: (TdApi.Message?, String?) -> Unit) {
    val content = message.content as? TdApi.MessageText
    if (content == null) {
      done(null, null)
      return
    }
    val edited = TdApi.InputMessageText(TdApi.FormattedText(text, keepStyles(content.text, text)), content.linkPreviewOptions, false)
    tdlib.send(TdApi.EditMessageText(message.chatId, message.id, null, edited), Tdlib.ResultHandler<TdApi.Message> { result, error ->
      UI.post { done(result, if (error != null) TD.toErrorString(error) else null) }
    })
  }

  /**
   * The styles of [old] in [text]: what the two share at their start and end keeps its styles; one around the whole
   * change stretches over it; one the change cuts into, or replaces whole, goes. Links, mentions and numbers are found again by Telegram.
   */
  fun keepStyles(old: TdApi.FormattedText, text: String): Array<TdApi.TextEntity> {
    val before = old.text
    val shorter = minOf(before.length, text.length)
    var start = 0
    while (start < shorter && before[start] == text[start]) start++
    var end = 0
    while (end < shorter - start && before[before.length - 1 - end] == text[text.length - 1 - end]) end++
    val oldEnd = before.length - end
    val delta = text.length - before.length
    val kept = ArrayList<TdApi.TextEntity>()
    for (entity in old.entities ?: emptyArray()) {
      if (!isStyle(entity.type)) continue
      val from = entity.offset
      val to = entity.offset + entity.length
      when {
        to <= start -> kept.add(entity)
        from >= oldEnd -> kept.add(TdApi.TextEntity(from + delta, entity.length, entity.type))
        from <= start && to >= oldEnd && (from < start || to > oldEnd) && entity.type !is TdApi.TextEntityTypeCustomEmoji && entity.type !is TdApi.TextEntityTypeDateTime && entity.length + delta > 0 ->
          kept.add(TdApi.TextEntity(from, entity.length + delta, entity.type))
      }
    }
    return kept.toTypedArray()
  }

  private fun isStyle(type: TdApi.TextEntityType): Boolean = when (type) {
    is TdApi.TextEntityTypeBold, is TdApi.TextEntityTypeItalic, is TdApi.TextEntityTypeUnderline, is TdApi.TextEntityTypeStrikethrough,
    is TdApi.TextEntityTypeSpoiler, is TdApi.TextEntityTypeCode, is TdApi.TextEntityTypePre, is TdApi.TextEntityTypePreCode,
    is TdApi.TextEntityTypeBlockQuote, is TdApi.TextEntityTypeExpandableBlockQuote, is TdApi.TextEntityTypeTextUrl,
    is TdApi.TextEntityTypeMentionName, is TdApi.TextEntityTypeCustomEmoji, is TdApi.TextEntityTypeDateTime -> true
    else -> false
  }
}
