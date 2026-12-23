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
package com.fahadali.xgram.music;

import android.os.Build;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.translate.XgramTranslator;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * XGram: what the lyrics page shows under each line: how it sounds ({@link XgramRomanize}, on the phone) and what it means
 * (the translation service and language of Translation settings; only the words of the song are sent).
 */
final class XgramLyricsExtras {
  private XgramLyricsExtras () { }

  interface Callback {
    /** On the main thread, one text per line, null where there is nothing to show. {@code error}: why there are none. */
    void onLines (@Nullable String[] lines, @Nullable String error);
  }

  // Pronunciation

  private static final Map<String, android.icu.text.Transliterator> converters = new HashMap<>();

  private static @Nullable String convert (String id, String text) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return null;
    }
    synchronized (converters) {
      try {
        android.icu.text.Transliterator converter = converters.get(id);
        if (converter == null) {
          converters.put(id, converter = android.icu.text.Transliterator.getInstance(id));
        }
        return converter.transliterate(text);
      } catch (Throwable t) { // a phone without this one
        Log.w("XGram lyrics: no converter %s", t, id);
        return null;
      }
    }
  }

  /** Null lines when none of them needs it (or can be told): the song is in Latin letters. */
  static void pronounce (@NonNull List<String> lines, @NonNull Callback callback) {
    Background.instance().post(() -> {
      final StringBuilder all = new StringBuilder();
      for (String line : lines) {
        all.append(line).append('\n');
      }
      final String[] out = new String[lines.size()];
      boolean any = false;
      try {
        final XgramRomanize romanize = new XgramRomanize(all.toString(), XgramLyricsExtras::convert);
        for (int i = 0; i < out.length; i++) {
          out[i] = romanize.line(lines.get(i));
          any = any || out[i] != null;
        }
      } catch (Throwable t) {
        Log.w("XGram lyrics: cannot make the pronunciation", t);
        any = false;
      }
      final String[] result = any ? out : null;
      UI.post(() -> callback.onLines(result, null));
    });
  }

  // Translation

  private static final int MAX_LINES = 40, MAX_LENGTH = 2500, MAX_REQUESTS = 20;
  private static final LruCache<String, String[]> translations = new LruCache<>(12);

  /** Null lines and no error when the song is in that language already. */
  static void translate (@NonNull Tdlib tdlib, @NonNull List<String> lines, @NonNull Callback callback) {
    final String language = Lang.getDefaultLanguageToTranslateV2(null);
    if (language == null || language.isEmpty()) {
      callback.onLines(null, null);
      return;
    }
    final StringBuilder all = new StringBuilder();
    for (String line : lines) {
      all.append(line).append('\n');
    }
    final String key = XgramTranslator.providerFor(0) + ":" + language + ":" + all;
    final String[] known = translations.get(key);
    if (known != null) {
      callback.onLines(known, null);
      return;
    }
    // A chorus is sent once. A few verses at a time, a line of the song a line of the text
    final LinkedHashSet<String> different = new LinkedHashSet<>();
    for (String line : lines) {
      if (hasLetters(line)) {
        different.add(line.trim());
      }
    }
    final ArrayList<List<String>> parts = new ArrayList<>();
    List<String> part = new ArrayList<>();
    int length = 0;
    for (String line : different) {
      if (!part.isEmpty() && (part.size() >= MAX_LINES || length + line.length() > MAX_LENGTH)) {
        parts.add(part);
        part = new ArrayList<>();
        length = 0;
      }
      part.add(line);
      length += line.length() + 1;
    }
    if (!part.isEmpty()) {
      parts.add(part);
    }
    new Job(tdlib, language, parts, (meanings, error) -> {
      if (meanings == null) {
        callback.onLines(null, error);
        return;
      }
      final String[] out = new String[lines.size()];
      boolean any = false;
      for (int i = 0; i < out.length; i++) {
        final String line = lines.get(i).trim(), meaning = meanings.get(line);
        out[i] = meaning != null && !meaning.isEmpty() && !meaning.equalsIgnoreCase(line) ? meaning : null;
        any = any || out[i] != null;
      }
      if (any) {
        translations.put(key, out);
      }
      callback.onLines(any ? out : null, null);
    }).next();
  }

  private static boolean hasLetters (String line) {
    for (int i = 0; i < line.length(); i++) {
      if (Character.isLetter(line.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  private interface JobCallback {
    void onDone (@Nullable Map<String, String> meanings, @Nullable String error);
  }

  /** One part after the other. A service that gives back another number of lines gets that part again in two halves. */
  private static final class Job {
    private final Tdlib tdlib;
    private final String language;
    private final ArrayList<List<String>> parts;
    private final JobCallback callback;
    private final Map<String, String> meanings = new HashMap<>();
    private int requests;

    Job (Tdlib tdlib, String language, ArrayList<List<String>> parts, JobCallback callback) {
      this.tdlib = tdlib;
      this.language = language;
      this.parts = parts;
      this.callback = callback;
    }

    void next () {
      if (parts.isEmpty() || requests >= MAX_REQUESTS) {
        callback.onDone(meanings, null); // (what is still missing then stays without a translation)
        return;
      }
      final List<String> part = parts.remove(0);
      final StringBuilder text = new StringBuilder();
      for (String line : part) {
        if (text.length() > 0) {
          text.append('\n');
        }
        text.append(line);
      }
      requests++;
      XgramTranslator.translate(tdlib, new TdApi.FormattedText(text.toString(), new TdApi.TextEntity[0]), null, language, 0, (result, provider, providerError) -> UI.post(() -> {
        if (!(result instanceof TdApi.FormattedText)) {
          if (meanings.isEmpty()) {
            callback.onDone(null, result instanceof TdApi.Error ? ((TdApi.Error) result).message : null);
          } else {
            callback.onDone(meanings, null);
          }
          return;
        }
        final String answer = ((TdApi.FormattedText) result).text.trim();
        final List<String> translated = new ArrayList<>();
        for (String line : answer.split("\n")) {
          if (!line.trim().isEmpty()) {
            translated.add(line.trim());
          }
        }
        if (translated.size() == part.size()) {
          for (int i = 0; i < part.size(); i++) {
            meanings.put(part.get(i), translated.get(i));
          }
        } else if (part.size() == 1) {
          meanings.put(part.get(0), answer.replace('\n', ' '));
        } else {
          final int half = part.size() / 2;
          parts.add(0, new ArrayList<>(part.subList(half, part.size())));
          parts.add(0, new ArrayList<>(part.subList(0, half)));
        }
        next();
      }));
    }
  }
}
