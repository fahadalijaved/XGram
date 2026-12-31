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
package com.fahadali.xgram.translate;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A whole article (Instant View, or a message that is one) in another language, with the service picked in Translation.
 *
 * <p>Its texts go together, as many as fit in one request, so an article is a few requests and not one for every paragraph.
 * A paragraph is a tree of bold parts, links and so on: each part travels as a link with a number, which Telegram moves along
 * with its words, and gets its look back afterwards. The other services answer with plain text: there a part is found again
 * by its words. Code, authors, names and what is no text (pictures, buttons, formulas) stay as they are.</p>
 */
public final class XgramArticleTranslator {
  public interface Listener {
    /**
     * Comes after each part, so that a long article can be read while the rest is on its way.
     * @param blocks the article, as far as it is translated; null: nothing is
     * @param isDone nothing more comes: all of it is translated, or there was an {@code error}
     */
    void onTranslated (@Nullable TdApi.PageBlock[] blocks, @Nullable String error, boolean isDone);
  }

  /** So many letters in one request at most. */
  private static final int MAX_LENGTH = 3000;
  /** The first request is short: what is on the screen is there soon. */
  private static final int FIRST_LENGTH = 1000;
  /** Between two texts of a request; nothing in a text looks like it. */
  private static final String GAP = "\n\n";
  /** Never opened: only the number behind it counts. */
  private static final String MARK = "https://example.com/";

  /** Some words that look the same: the nodes around them, outermost first. */
  private static final class Part {
    final String text;
    final List<TdApi.RichText> around;

    Part (String text, List<TdApi.RichText> around) {
      this.text = text;
      this.around = around;
    }

    /** Names, addresses and code mean what they are, in any language. */
    boolean isFixed () {
      for (TdApi.RichText node : around) {
        switch (node.getConstructor()) {
          case TdApi.RichTextFixed.CONSTRUCTOR:
          case TdApi.RichTextMention.CONSTRUCTOR:
          case TdApi.RichTextMentionName.CONSTRUCTOR:
          case TdApi.RichTextHashtag.CONSTRUCTOR:
          case TdApi.RichTextCashtag.CONSTRUCTOR:
          case TdApi.RichTextBotCommand.CONSTRUCTOR:
          case TdApi.RichTextBankCardNumber.CONSTRUCTOR:
          case TdApi.RichTextTonAddress.CONSTRUCTOR:
          case TdApi.RichTextEmailAddress.CONSTRUCTOR:
          case TdApi.RichTextPhoneNumber.CONSTRUCTOR:
            return true;
        }
      }
      return false;
    }
  }

  /** What is translated at once: a paragraph, or what is between two pictures of one. */
  private static final class Piece {
    final List<Part> parts = new ArrayList<>();
    final boolean isRtl; // the language it is translated to is written from right to left
    String text = "", before = "", after = ""; // the spaces around it aren't sent
    @Nullable TdApi.RichText result;

    Piece (boolean isRtl) {
      this.isRtl = isRtl;
    }

    void finish () {
      final StringBuilder b = new StringBuilder();
      for (Part part : parts) {
        b.append(part.text);
      }
      final String all = b.toString();
      int from = 0, to = all.length();
      while (from < to && Character.isWhitespace(all.charAt(from))) {
        from++;
      }
      while (to > from && Character.isWhitespace(all.charAt(to - 1))) {
        to--;
      }
      before = all.substring(0, from);
      after = all.substring(to);
      text = all.substring(from, to);
    }

    boolean hasWords () {
      for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
        if (Character.isLetter(text.codePointAt(i))) {
          return true;
        }
      }
      return false;
    }

    /** Adds itself to a request that is being put together. */
    void addTo (StringBuilder b, List<TdApi.TextEntity> entities, int[] number) {
      final int start = b.length() - before.length();
      int at = 0;
      for (Part part : parts) {
        final int from = Math.max(before.length(), at), to = Math.min(before.length() + text.length(), at + part.text.length());
        if (!part.around.isEmpty() && to > from) {
          entities.add(new TdApi.TextEntity(start + from, to - from, new TdApi.TextEntityTypeTextUrl(MARK + (number[0] + parts.indexOf(part)))));
        }
        at += part.text.length();
      }
      number[0] += parts.size();
      b.append(text);
    }

    /** @param first the number of its first part in the request */
    void setResult (String translated, int offset, TdApi.TextEntity[] entities, int first) {
      final List<TdApi.RichText> out = new ArrayList<>();
      // A paragraph that starts with a name in Latin letters would be laid out from the left: U+200F keeps the order
      final String start = isRtl && startsFromLeft(translated) ? "\u200f" + before : before;
      if (!start.isEmpty()) {
        out.add(new TdApi.RichTextPlain(start));
      }
      int done = 0;
      boolean isMarked = false;
      for (TdApi.TextEntity entity : entities) {
        final int from = entity.offset - offset, to = Math.min(from + entity.length, translated.length());
        if (from < done || to <= from || !(entity.type instanceof TdApi.TextEntityTypeTextUrl)) {
          continue;
        }
        final int index = numberOf(((TdApi.TextEntityTypeTextUrl) entity.type).url) - first;
        if (index < 0 || index >= parts.size()) {
          continue;
        }
        isMarked = true;
        add(out, translated, done, from);
        final Part part = parts.get(index);
        out.add(wrap(part, part.isFixed() ? part.text : translated.substring(from, to)));
        done = to;
      }
      if (!isMarked) {
        // Plain text: all of it in one look, or the parts whose words are still there
        if (parts.size() == 1) {
          out.add(wrap(parts.get(0), translated));
          done = translated.length();
        } else for (Part part : parts) {
          final String words = part.text.trim();
          final int from = part.around.isEmpty() || words.length() < 2 ? -1 : translated.indexOf(words, done);
          if (from != -1) {
            add(out, translated, done, from);
            out.add(wrap(part, words));
            done = from + words.length();
          }
        }
      }
      add(out, translated, done, translated.length());
      if (!after.isEmpty()) {
        out.add(new TdApi.RichTextPlain(after));
      }
      result = out.size() == 1 ? out.get(0) : new TdApi.RichTexts(out.toArray(new TdApi.RichText[0]));
    }

    /** Its first letter is one that is written from the left, though there are others too. */
    private static boolean startsFromLeft (String text) {
      Boolean isFirstLeft = null;
      for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
        final byte direction = Character.getDirectionality(text.codePointAt(i));
        if (direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT || direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
          return isFirstLeft != null;
        }
        if (direction == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
          isFirstLeft = Boolean.TRUE;
        }
      }
      return false;
    }

    private static void add (List<TdApi.RichText> out, String text, int from, int to) {
      if (to > from) {
        out.add(new TdApi.RichTextPlain(text.substring(from, to)));
      }
    }

    private static int numberOf (String url) {
      final int slash = url.lastIndexOf('/');
      try {
        return url.contains("example.com/") ? Integer.parseInt(url.substring(slash + 1)) : -1;
      } catch (NumberFormatException e) {
        return -1;
      }
    }

    private static TdApi.RichText wrap (Part part, String text) {
      TdApi.RichText out = new TdApi.RichTextPlain(text);
      for (int i = part.around.size() - 1; i >= 0; i--) {
        out = withText(part.around.get(i), out);
      }
      return out;
    }
  }

  private final Tdlib tdlib;
  private final TdApi.PageBlock[] blocks;
  private final String toLanguage;
  private final Listener listener;
  private final boolean isRtl;
  /** So many texts in one request at most: fewer once an answer had joined or cut some. */
  private int maxTexts = Integer.MAX_VALUE;
  private final List<Piece> pieces = new ArrayList<>(); // what is sent
  /** For each text of the article what it is made of: pieces, and what stays as it is. */
  private final Map<TdApi.RichText, List<Object>> texts = new IdentityHashMap<>();

  private XgramArticleTranslator (Tdlib tdlib, TdApi.PageBlock[] blocks, String toLanguage, Listener listener) {
    this.tdlib = tdlib;
    this.blocks = blocks;
    this.toLanguage = toLanguage;
    this.listener = listener;
    this.isRtl = isRtl(toLanguage);
  }

  /** Whether {@code language} (a Telegram X language code) is written from right to left. */
  public static boolean isRtl (String language) {
    return android.text.TextUtils.getLayoutDirectionFromLocale(java.util.Locale.forLanguageTag(language.replace('_', '-'))) == android.view.View.LAYOUT_DIRECTION_RTL;
  }

  /** The answer comes on the main thread. */
  @UiThread
  public static void translate (@NonNull Tdlib tdlib, @NonNull TdApi.PageBlock[] blocks, @NonNull String toLanguage, @NonNull Listener listener) {
    final XgramArticleTranslator translator = new XgramArticleTranslator(tdlib, blocks, toLanguage, listener);
    try {
      translator.collect(blocks);
    } catch (Throwable t) {
      Log.e("XGram: can't read the article", t);
      translator.finish(t.getMessage());
      return;
    }
    translator.next(0);
  }

  // Taking it apart

  private static boolean isPart (Object object) {
    return object instanceof TdApi.PageBlock || object instanceof TdApi.PageBlockCaption || object instanceof TdApi.PageBlockListItem || object instanceof TdApi.PageBlockTableCell;
  }

  private static boolean staysAsItIs (Object object) {
    return object instanceof TdApi.PageBlockPreformatted || object instanceof TdApi.PageBlockAuthorDate;
  }

  private void collect (@Nullable Object object) throws IllegalAccessException {
    if (object instanceof TdApi.RichText) {
      final List<Object> out = new ArrayList<>();
      take((TdApi.RichText) object, Collections.emptyList(), out);
      for (Object item : out) {
        if (item instanceof Piece) {
          final Piece piece = (Piece) item;
          piece.finish();
          if (piece.hasWords()) {
            pieces.add(piece);
          }
        }
      }
      texts.put((TdApi.RichText) object, out);
    } else if (object instanceof Object[]) {
      for (Object item : (Object[]) object) {
        collect(item);
      }
    } else if (isPart(object) && !staysAsItIs(object)) {
      for (Field field : object.getClass().getFields()) {
        if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
          collect(field.get(object));
        }
      }
    }
  }

  private void take (@Nullable TdApi.RichText text, List<TdApi.RichText> around, List<Object> out) {
    if (text == null) {
      return;
    }
    if (text instanceof TdApi.RichTexts) {
      for (TdApi.RichText item : ((TdApi.RichTexts) text).texts) {
        take(item, around, out);
      }
      return;
    }
    if (text instanceof TdApi.RichTextPlain) {
      final String words = ((TdApi.RichTextPlain) text).text;
      if (!words.isEmpty()) {
        final Object last = out.isEmpty() ? null : out.get(out.size() - 1);
        final Piece piece = last instanceof Piece ? (Piece) last : new Piece(isRtl);
        if (piece != last) {
          out.add(piece);
        }
        // An empty line inside would look like the gap between two texts
        piece.parts.add(new Part(words.replaceAll("\n\\s*\n", "\n"), around));
      }
      return;
    }
    final TdApi.RichText inner = textOf(text);
    if (inner == null) {
      // A picture, a formula, a button, an anchor: in its place, with the look of what is around it
      TdApi.RichText same = text;
      for (int i = around.size() - 1; i >= 0; i--) {
        same = withText(around.get(i), same);
      }
      out.add(same);
      return;
    }
    final List<TdApi.RichText> more = new ArrayList<>(around);
    more.add(text);
    take(inner, more, out);
  }

  private static @Nullable TdApi.RichText textOf (TdApi.RichText node) {
    try {
      return (TdApi.RichText) node.getClass().getField("text").get(node);
    } catch (Throwable t) {
      return null; // it has none
    }
  }

  private static TdApi.RichText withText (TdApi.RichText node, TdApi.RichText text) {
    try {
      final TdApi.RichText copy = (TdApi.RichText) copyOf(node);
      copy.getClass().getField("text").set(copy, text);
      return copy;
    } catch (Throwable t) {
      return text;
    }
  }

  private static Object copyOf (Object object) throws ReflectiveOperationException {
    final Object copy = object.getClass().getDeclaredConstructor().newInstance();
    for (Field field : object.getClass().getFields()) {
      if (!Modifier.isStatic(field.getModifiers())) {
        field.set(copy, field.get(object));
      }
    }
    return copy;
  }

  // Asking

  /** The pieces from {@code from} on, as many as fit. */
  private void next (int from) {
    if (from >= pieces.size()) {
      finish(null);
      return;
    }
    if (from > 0) {
      show(null, false);
    }
    final int maxLength = from == 0 ? FIRST_LENGTH : MAX_LENGTH;
    final StringBuilder text = new StringBuilder();
    int to = from;
    while (to < pieces.size() && to - from < maxTexts && (to == from || text.length() + pieces.get(to).text.length() <= maxLength)) {
      text.append(to == from ? "" : GAP).append(pieces.get(to).text);
      to++;
    }
    ask(from, to);
  }

  private void ask (int from, int to) {
    final StringBuilder text = new StringBuilder();
    final List<TdApi.TextEntity> entities = new ArrayList<>();
    final int[] number = {0};
    final int[] first = new int[to - from];
    for (int i = from; i < to; i++) {
      if (i > from) {
        text.append(GAP);
      }
      first[i - from] = number[0];
      pieces.get(i).addTo(text, entities, number);
    }
    final long asked = android.os.SystemClock.elapsedRealtime();
    XgramTranslator.translate(tdlib, new TdApi.FormattedText(text.toString(), entities.toArray(new TdApi.TextEntity[0])), null, toLanguage, 0, (result, provider, providerError) -> {
      if (!(result instanceof TdApi.FormattedText)) {
        finish(result instanceof TdApi.Error ? ((TdApi.Error) result).message : "");
        return;
      }
      final TdApi.FormattedText translated = (TdApi.FormattedText) result;
      Log.i("XGram: article, texts %d to %d of %d, %d letters in %d ms", from, to, pieces.size(), text.length(), android.os.SystemClock.elapsedRealtime() - asked);
      if (to - from == 1) {
        pieces.get(from).setResult(translated.text, 0, translated.entities, 0);
        next(to);
        return;
      }
      final List<int[]> found = split(translated.text);
      if (found.size() != to - from) {
        maxTexts = Math.max(1, (to - from) / 2); // it joined or cut some of them: fewer at once, down to one
        ask(from, from + maxTexts);
        return;
      }
      for (int i = from; i < to; i++) {
        final int[] range = found.get(i - from);
        pieces.get(i).setResult(translated.text.substring(range[0], range[1]), range[0], translated.entities, first[i - from]);
      }
      next(to);
    });
  }

  private static List<int[]> split (String text) {
    final List<int[]> out = new ArrayList<>();
    int start = 0;
    final java.util.regex.Matcher gap = java.util.regex.Pattern.compile("\\s*\n[^\\S\n]*\n\\s*").matcher(text);
    while (gap.find()) {
      if (gap.start() > start) {
        out.add(new int[] {start, gap.start()});
      }
      start = gap.end();
    }
    if (start < text.length()) {
      out.add(new int[] {start, text.length()});
    }
    return out;
  }

  // Putting it together again

  private void finish (@Nullable String error) {
    show(error, true);
  }

  private void show (@Nullable String error, boolean isDone) {
    TdApi.PageBlock[] result = null;
    boolean hasAny = false;
    for (Piece piece : pieces) {
      hasAny |= piece.result != null;
    }
    if (hasAny) {
      try {
        result = (TdApi.PageBlock[]) translated(blocks);
      } catch (Throwable t) {
        Log.e("XGram: can't put the article together", t);
        error = t.getMessage();
      }
    }
    final TdApi.PageBlock[] done = result;
    final String message = error;
    UI.post(() -> listener.onTranslated(done, message, isDone));
  }

  private @Nullable Object translated (@Nullable Object object) throws ReflectiveOperationException {
    if (object instanceof TdApi.RichText) {
      final List<Object> made = texts.get(object);
      if (made == null) {
        return object;
      }
      final List<TdApi.RichText> out = new ArrayList<>();
      for (Object item : made) {
        if (item instanceof TdApi.RichText) {
          out.add((TdApi.RichText) item);
          continue;
        }
        final Piece piece = (Piece) item;
        if (piece.result != null) {
          out.add(piece.result);
        } else for (Part part : piece.parts) {
          out.add(Piece.wrap(part, part.text));
        }
      }
      return out.size() == 1 ? out.get(0) : new TdApi.RichTexts(out.toArray(new TdApi.RichText[0]));
    }
    if (object instanceof Object[]) {
      final Object[] array = (Object[]) object;
      final Object[] out = (Object[]) Array.newInstance(object.getClass().getComponentType(), array.length);
      for (int i = 0; i < array.length; i++) {
        out[i] = translated(array[i]);
      }
      return out;
    }
    if (!isPart(object) || staysAsItIs(object)) {
      return object;
    }
    final Object copy = copyOf(object);
    for (Field field : object.getClass().getFields()) {
      if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
        field.set(copy, translated(field.get(object)));
      }
    }
    return copy;
  }

  /** What the message says when only a part, or nothing, could be translated. */
  public static String errorText (@Nullable String error) {
    return error == null || error.isEmpty() ? org.thunderdog.challegram.core.Lang.getString(org.thunderdog.challegram.R.string.XgramArticleNotTranslated) : TD.toErrorString(new TdApi.Error(400, error));
  }
}
