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

import android.graphics.Color;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * XGram: chat themes (Telegram). A private chat can have a theme that both people see: one of Telegram's emoji
 * themes, or a theme from an upgraded gift. Telegram X kept the chat's theme but never showed it. While such a chat
 * is open, the theme's colors for the current light or dark mode are put over the app theme's outgoing bubble colors
 * ({@link #override}, read by Theme.getColor), and the theme's background shows when the chat has no wallpaper of
 * its own. The chat that applied them owns the override, so another chat closing doesn't take it away.
 */
public final class XgramChatTheme {
  private XgramChatTheme () { }

  private static final class Override {
    final Object owner;
    final int[] ids; // sorted
    final int[] colors;

    Override (Object owner, int[] ids, int[] colors) {
      this.owner = owner;
      this.ids = ids;
      this.colors = colors;
    }
  }

  private static volatile Override current;

  /** The theme's color for colorId while a themed chat is open, or 0 when the app theme's color stays. */
  public static int override (int colorId) {
    final Override o = current;
    if (o == null) {
      return 0;
    }
    final int index = Arrays.binarySearch(o.ids, colorId);
    return index >= 0 ? o.colors[index] : 0;
  }

  /** The chat's theme settings for the current light or dark mode, or null when it has none (or they aren't known yet). */
  @Nullable
  public static TdApi.ThemeSettings settings (Tdlib tdlib, @Nullable TdApi.Chat chat) {
    if (chat == null || chat.theme == null) {
      return null;
    }
    return settings(tdlib, chat.theme, Theme.isDark());
  }

  @Nullable
  public static TdApi.ThemeSettings settings (Tdlib tdlib, TdApi.ChatTheme theme, boolean dark) {
    switch (theme.getConstructor()) {
      case TdApi.ChatThemeEmoji.CONSTRUCTOR: {
        final TdApi.EmojiChatTheme emojiTheme = tdlib.emojiChatTheme(((TdApi.ChatThemeEmoji) theme).name);
        return emojiTheme != null ? (dark ? emojiTheme.darkSettings : emojiTheme.lightSettings) : null;
      }
      case TdApi.ChatThemeGift.CONSTRUCTOR: {
        final TdApi.GiftChatTheme giftTheme = ((TdApi.ChatThemeGift) theme).giftTheme;
        return giftTheme != null ? (dark ? giftTheme.darkSettings : giftTheme.lightSettings) : null;
      }
    }
    return null;
  }

  /** The theme's background, shown when the chat has no wallpaper of its own; null keeps the app's wallpaper. */
  @Nullable
  public static TdApi.Background background (Tdlib tdlib, @Nullable TdApi.Chat chat) {
    final TdApi.ThemeSettings s = settings(tdlib, chat);
    return s != null ? s.background : null;
  }

  /** Puts the chat's theme colors over the app theme's (or takes them away when it has none). True when anything changed. */
  public static boolean apply (Object owner, Tdlib tdlib, @Nullable TdApi.Chat chat, @Nullable com.fahadali.xgram.appearance.XgramChatColors.Scheme wallpaper) {
    final TdApi.ThemeSettings s = settings(tdlib, chat);
    final Override o;
    if (s != null) {
      o = build(owner, s);
    } else if (wallpaper != null && !com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // Message colors from the wallpaper, in the classic look: the outgoing bubbles, and the links, names and lines of the others
      final boolean dark = Theme.isDark();
      final int accent = wallpaper.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY, dark);
      o = withIncoming(build(owner, wallpaper.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY_CONTAINER, dark), accent), accent);
    } else {
      return clear(owner, true);
    }
    final Override old = current;
    current = o;
    return old == null || !Arrays.equals(old.colors, o.colors) || !Arrays.equals(old.ids, o.ids);
  }

  /** Takes the theme colors away, if owner put them (or always, with force). */
  public static boolean clear (Object owner, boolean force) {
    final Override old = current;
    if (old != null && (force || old.owner == owner)) {
      current = null;
      return true;
    }
    return false;
  }

  /** The outgoing bubble color of the theme: its fill's average, or one from its accent when it has no fill. */
  public static int bubbleColor (TdApi.ThemeSettings s) {
    final int fill = fillColor(s.outgoingMessageFill);
    if (fill != 0) {
      return fill;
    }
    final int accent = 0xff000000 | s.accentColor;
    // Telegram's bubbles without a fill are a light (or, at night, dark) tint of the accent
    final boolean dark = s.baseTheme != null && (s.baseTheme.getConstructor() == TdApi.BuiltInThemeNight.CONSTRUCTOR || s.baseTheme.getConstructor() == TdApi.BuiltInThemeTinted.CONSTRUCTOR);
    return blend(accent, dark ? 0xff000000 : 0xffffffff, dark ? .45f : .78f);
  }

  /** A color that stands for the background (for previews), or 0 when it is a photo. */
  public static int backgroundColor (@Nullable TdApi.ThemeSettings s) {
    if (s == null || s.background == null || s.background.type == null) {
      return 0;
    }
    switch (s.background.type.getConstructor()) {
      case TdApi.BackgroundTypeFill.CONSTRUCTOR:
        return fillColor(((TdApi.BackgroundTypeFill) s.background.type).fill);
      case TdApi.BackgroundTypePattern.CONSTRUCTOR:
        return fillColor(((TdApi.BackgroundTypePattern) s.background.type).fill);
    }
    return 0;
  }

  private static int fillColor (@Nullable TdApi.BackgroundFill fill) {
    if (fill == null) {
      return 0;
    }
    switch (fill.getConstructor()) {
      case TdApi.BackgroundFillSolid.CONSTRUCTOR:
        return 0xff000000 | ((TdApi.BackgroundFillSolid) fill).color;
      case TdApi.BackgroundFillGradient.CONSTRUCTOR: {
        final TdApi.BackgroundFillGradient g = (TdApi.BackgroundFillGradient) fill;
        return blend(0xff000000 | g.topColor, 0xff000000 | g.bottomColor, .5f);
      }
      case TdApi.BackgroundFillFreeformGradient.CONSTRUCTOR: {
        final int[] colors = ((TdApi.BackgroundFillFreeformGradient) fill).colors;
        if (colors == null || colors.length == 0) {
          return 0;
        }
        int r = 0, g = 0, b = 0;
        for (int c : colors) {
          r += Color.red(c);
          g += Color.green(c);
          b += Color.blue(c);
        }
        return Color.rgb(r / colors.length, g / colors.length, b / colors.length);
      }
    }
    return 0;
  }

  private static int blend (int a, int b, float t) {
    return Color.rgb(
      Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
      Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
      Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t)
    );
  }

  private static int withAlpha (int color, float alpha) {
    return (Math.round(alpha * 255) << 24) | (color & 0xffffff);
  }

  private static boolean isLight (int color) {
    return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) > 160;
  }

  /** Text that reads on color: near black on light colors, white on dark ones. */
  private static int onColor (int color) {
    return isLight(color) ? 0xff1b1b1f : 0xffffffff;
  }

  private static Override build (Object owner, TdApi.ThemeSettings s) {
    final int bubble = bubbleColor(s);
    return build(owner, bubble, s.hasOutgoingMessageAccentColor ? 0xff000000 | s.outgoingMessageAccentColor : onColor(bubble));
  }

  private static Override build (Object owner, int bubble, int accent) {
    final int on = onColor(bubble);
    // An accent too close to the bubble to read falls back to the text color
    if (isLight(accent) == isLight(bubble) && Math.abs(Color.red(accent) - Color.red(bubble)) + Math.abs(Color.green(accent) - Color.green(bubble)) + Math.abs(Color.blue(accent) - Color.blue(bubble)) < 120) {
      accent = on;
    }
    final int onAccent = onColor(accent);

    final List<int[]> pairs = new ArrayList<>();
    pairs.add(new int[] {ColorId.bubbleOut_background, bubble});
    for (int id : new int[] {ColorId.bubbleOut_text, ColorId.bubbleOut_inlineText, ColorId.bubbleOut_chatNeutralFillingContent, ColorId.bubbleOut_blockQuoteText}) {
      pairs.add(new int[] {id, on});
    }
    for (int id : new int[] {ColorId.bubbleOut_textLink, ColorId.bubbleOut_chatVerticalLine, ColorId.bubbleOut_inlineIcon, ColorId.bubbleOut_inlineOutline,
      ColorId.bubbleOut_waveformActive, ColorId.bubbleOut_file, ColorId.bubbleOut_ticks, ColorId.bubbleOut_ticksRead, ColorId.bubbleOut_messageAuthor,
      ColorId.bubbleOut_fillingPositive, ColorId.bubbleOut_blockQuoteLine, ColorId.bubbleOut_fillingActive}) {
      pairs.add(new int[] {id, accent});
    }
    for (int id : new int[] {ColorId.bubbleOut_fileContent, ColorId.bubbleOut_fillingPositiveContent, ColorId.bubbleOut_fillingActiveContent}) {
      pairs.add(new int[] {id, onAccent});
    }
    pairs.add(new int[] {ColorId.bubbleOut_time, withAlpha(on, .70f)});
    pairs.add(new int[] {ColorId.bubbleOut_progress, withAlpha(on, .70f)});
    pairs.add(new int[] {ColorId.bubbleOut_waveformInactive, withAlpha(on, .30f)});
    pairs.add(new int[] {ColorId.bubbleOut_separator, withAlpha(on, .20f)});
    pairs.add(new int[] {ColorId.bubbleOut_pressed, blend(bubble, on, .12f)});
    pairs.add(new int[] {ColorId.bubbleOut_textLinkPressHighlight, withAlpha(accent, .20f)});

    pairs.sort((a, b) -> Integer.compare(a[0], b[0]));
    final int[] ids = new int[pairs.size()];
    final int[] colors = new int[pairs.size()];
    for (int i = 0; i < ids.length; i++) {
      ids[i] = pairs.get(i)[0];
      colors[i] = pairs.get(i)[1];
    }
    return new Override(owner, ids, colors);
  }

  /** And other people's messages: their links, names, quote lines and voice waves. Their bubbles stay the theme's. */
  private static Override withIncoming (Override o, int accent) {
    final int[] more = {ColorId.bubbleIn_textLink, ColorId.bubbleIn_textLinkPressHighlight, ColorId.bubbleIn_blockQuoteLine, ColorId.messageAuthor, ColorId.messageVerticalLine, ColorId.waveformActive};
    final java.util.TreeMap<Integer, Integer> all = new java.util.TreeMap<>();
    for (int i = 0; i < o.ids.length; i++) {
      all.put(o.ids[i], o.colors[i]);
    }
    for (int id : more) {
      all.put(id, id == ColorId.bubbleIn_textLinkPressHighlight ? withAlpha(accent, .20f) : accent);
    }
    final int[] ids = new int[all.size()], colors = new int[ids.length];
    int i = 0;
    for (java.util.Map.Entry<Integer, Integer> entry : all.entrySet()) {
      ids[i] = entry.getKey();
      colors[i++] = entry.getValue();
    }
    return new Override(o.owner, ids, colors);
  }

  // Picker

  /** Opens the chat theme picker for a private chat: Telegram's themes, then the user's gift themes. */
  public static void showPicker (org.thunderdog.challegram.navigation.ViewController<?> c, long chatId) {
    final Tdlib tdlib = c.tdlib();
    final TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null) {
      return;
    }
    final List<TdApi.EmojiChatTheme> emojiThemes = tdlib.emojiChatThemes();
    if (emojiThemes.isEmpty()) {
      UI.showToast(R.string.XgramChatThemeNone, Toast.LENGTH_SHORT);
      return;
    }
    // Opens at once with Telegram's themes; the user's gift themes join it when they arrive
    final com.fahadali.xgram.compose.XgramChatThemePicker.GiftSink sink = com.fahadali.xgram.compose.XgramChatThemePicker.show(c.context(), Lang.getString(R.string.XgramChatTheme), emojiThemes, currentName(chat.theme), Theme.isDark(),
      (name, isGift) -> set(tdlib, chatId, name, isGift));
    if (sink == null) {
      return;
    }
    tdlib.send(new TdApi.GetGiftChatThemes("", 50), (result, error) -> {
      if (result != null && result.themes != null && result.themes.length > 0) {
        final List<TdApi.GiftChatTheme> giftThemes = Arrays.asList(result.themes);
        UI.post(() -> sink.setGiftThemes(giftThemes));
      }
    });
  }

  @Nullable
  private static String currentName (@Nullable TdApi.ChatTheme theme) {
    if (theme == null) {
      return null;
    }
    switch (theme.getConstructor()) {
      case TdApi.ChatThemeEmoji.CONSTRUCTOR:
        return ((TdApi.ChatThemeEmoji) theme).name;
      case TdApi.ChatThemeGift.CONSTRUCTOR: {
        final TdApi.GiftChatTheme giftTheme = ((TdApi.ChatThemeGift) theme).giftTheme;
        return giftTheme != null && giftTheme.gift != null ? giftTheme.gift.name : null;
      }
    }
    return null;
  }

  /** Sets the chat's theme for both people; a null name takes it away. */
  public static void set (Tdlib tdlib, long chatId, @Nullable String name, boolean isGift) {
    final TdApi.InputChatTheme input = name == null ? null : isGift ? new TdApi.InputChatThemeGift(name) : new TdApi.InputChatThemeEmoji(name);
    tdlib.send(new TdApi.SetChatTheme(chatId, input), (ok, error) -> {
      if (error != null) {
        Log.w("XgramChatTheme", "SetChatTheme: " + error.code + " " + error.message);
        UI.post(() -> UI.showToast(Lang.getString(R.string.XgramChatThemeFailed), Toast.LENGTH_LONG));
      }
    });
  }
}
