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
package com.fahadali.xgram.chats;

import android.text.SpannableStringBuilder;

import androidx.annotation.NonNull;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.data.TD;

import java.util.Collections;
import java.util.List;

import tgx.td.Td;

/**
 * Where in the message box dictated words go: what stands before and after them stays, with its formatting. An empty place
 * has nothing around it.
 */
public final class XgramDictationPlace {
  private static final TdApi.FormattedText NOTHING = new TdApi.FormattedText("", new TdApi.TextEntity[0]);

  private final TdApi.FormattedText before, after;
  private final List<String> languages;

  private XgramDictationPlace (TdApi.FormattedText before, TdApi.FormattedText after, List<String> languages) {
    this.before = before;
    this.after = after;
    this.languages = languages;
  }

  public static XgramDictationPlace empty () {
    return new XgramDictationPlace(NOTHING, NOTHING, Collections.emptyList());
  }

  /** In [all] at the [cursor], but not inside a word, a quote or code; -1: at the end. */
  public static XgramDictationPlace at (TdApi.FormattedText all, int cursor) {
    final String text = all.text;
    int at = cursor < 0 || cursor > text.length() ? text.length() : cursor;
    while (at > 0 && at < text.length() && (Character.isLowSurrogate(text.charAt(at)) || isInsideWord(text, at))) {
      at++;
    }
    if (all.entities != null) {
      for (TdApi.TextEntity entity : all.entities) {
        if (entity.offset < at && at < entity.offset + entity.length && isBlock(entity.type)) {
          at = text.length();
        }
      }
    }
    if (text.substring(at).trim().isEmpty()) {
      at = text.length();
    }
    return split(all, at, XgramSettings.instance().speechEngine() == XgramSettings.SPEECH_TINY ? XgramSpeechPacks.ready() : Collections.emptyList());
  }

  /** Something was typed into [shown], all there was with the words in it; [now] is all there is. They go on where they ended, or after what was typed there. */
  public XgramDictationPlace typed (TdApi.FormattedText now, TdApi.FormattedText shown, int cursor) {
    return split(now, XgramTidyRules.wordsEnd(now.text, shown.text, after.text.length(), cursor), languages);
  }

  /** The words don't begin the message. */
  public boolean isAfterText () {
    return !before.text.trim().isEmpty();
  }

  private static XgramDictationPlace split (TdApi.FormattedText all, int at, List<String> languages) {
    final int length = all.text.length();
    return new XgramDictationPlace(at == 0 ? NOTHING : at == length ? all : Td.substring(all, 0, at), at == length ? NOTHING : at == 0 ? all : Td.substring(all, at, length), languages);
  }

  private static boolean isInsideWord (String text, int at) {
    final int last = text.codePointBefore(at), next = text.codePointAt(at);
    return XgramTidyRules.isInWord(last) && XgramTidyRules.isInWord(next) && !XgramTidyRules.isWithoutSpaces(last) && !XgramTidyRules.isWithoutSpaces(next);
  }

  private static boolean isBlock (TdApi.TextEntityType type) {
    switch (type.getConstructor()) {
      case TdApi.TextEntityTypeBlockQuote.CONSTRUCTOR:
      case TdApi.TextEntityTypeExpandableBlockQuote.CONSTRUCTOR:
      case TdApi.TextEntityTypePre.CONSTRUCTOR:
      case TdApi.TextEntityTypePreCode.CONSTRUCTOR:
      case TdApi.TextEntityTypeCode.CONSTRUCTOR:
        return true;
      default:
        return false;
    }
  }

  /** All that is in the box with these [words] in it; "": without any. */
  @NonNull
  public CharSequence with (String words) {
    return around(XgramTidyRules.fit(words, before.text, after.text, languages));
  }

  /** [all], the plain text of what {@link #with} gave, with the formatting around the words. */
  @NonNull
  public CharSequence formatted (String all) {
    return isIn(all) ? around(all.substring(before.text.length(), all.length() - after.text.length())) : all;
  }

  private CharSequence around (String words) {
    if (isPlain(before) && isPlain(after)) {
      return before.text + words + after.text;
    }
    return new SpannableStringBuilder(TD.toCharSequence(before)).append(words).append(TD.toCharSequence(after));
  }

  private static boolean isPlain (TdApi.FormattedText text) {
    return text.entities == null || text.entities.length == 0;
  }

  /** [text] begins and ends with what is around the words. */
  public boolean isIn (String text) {
    return text.length() >= before.text.length() + after.text.length() && text.startsWith(before.text) && text.endsWith(after.text);
  }

  /** How much of the text comes after the words. */
  public int lengthAfter () {
    return after.text.length();
  }

  /** Some of the words in [now], all there is, are bold, a link or a custom emoji. */
  public boolean hasFormatting (TdApi.FormattedText now) {
    if (now.entities != null) {
      for (TdApi.TextEntity entity : now.entities) {
        if (entity.offset + entity.length > before.text.length() && entity.offset < now.text.length() - after.text.length()) {
          return true;
        }
      }
    }
    return false;
  }
}
