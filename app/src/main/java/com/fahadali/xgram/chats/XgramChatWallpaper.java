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

import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.TGBackground;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;

/**
 * A chat's own wallpaper (its ⋮ menu or its profile's > Set wallpaper), and whether its messages take the colors of what
 * is behind them. Telegram keeps a wallpaper for a chat with a person, on all devices and with Premium for both people.
 * Every other chat (groups, channels, bots, Saved Messages), and a photo of the user's own in any chat, has it on this
 * phone only.
 */
public final class XgramChatWallpaper {
  private XgramChatWallpaper () { }

  // By Telegram user, not by account slot: the slot goes to somebody else after a log out
  private static final String PREFIX = "xgram_cwp_", COLORS_PREFIX = "xgram_cwc_";
  private static final int COLORS_ON = 1, COLORS_OFF = 2;

  private static @Nullable String key (String prefix, Tdlib tdlib, long chatId) {
    final long userId = chatId != 0 ? tdlib.myUserId(true) : 0;
    return userId != 0 ? prefix + userId + "_" + chatId : null;
  }

  /** Telegram itself can keep this chat's wallpaper. */
  public static boolean isTelegrams (Tdlib tdlib, long chatId) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    return chat != null && tdlib.chatUserId(chatId) != 0 && !tdlib.isSelfChat(chatId) && !tdlib.isBotChat(chatId) &&
      !tdlib.isServiceNotificationsChat(chatId) && !tdlib.chatUserDeleted(chat);
  }

  // On this phone

  /** The one picked on this phone, or null. A photo that was deleted since counts as none. */
  public static @Nullable TGBackground own (Tdlib tdlib, long chatId) {
    final String key = key(PREFIX, tdlib, chatId);
    if (key == null || !Settings.instance().getBoolean(key, false)) {
      return null;
    }
    final TGBackground wallpaper = TGBackground.restore(tdlib, key);
    return wallpaper != null && wallpaper.isCustom() && !new File(wallpaper.getCustomPath()).exists() ? null : wallpaper;
  }

  @UiThread
  public static void set (Tdlib tdlib, long chatId, TGBackground wallpaper) {
    final String key = key(PREFIX, tdlib, chatId);
    if (key != null) {
      wallpaper.save(key);
      Settings.instance().putBoolean(key, true);
      tdlib.listeners().xgramChatWallpaperChanged(chatId);
    }
  }

  @UiThread
  public static void forget (Tdlib tdlib, long chatId) {
    final String key = key(PREFIX, tdlib, chatId);
    if (key != null && Settings.instance().containsKey(key)) {
      Settings.instance().remove(key);
      Settings.instance().removeByPrefix(key + "_", null);
      tdlib.listeners().xgramChatWallpaperChanged(chatId);
    }
  }

  // What the chat shows

  /** What this chat shows instead of the app's wallpaper: the one of this phone, Telegram's or its theme's; null: the app's. */
  public static @Nullable TGBackground shown (Tdlib tdlib, long chatId) {
    final TGBackground own = own(tdlib, chatId);
    if (own != null) {
      return own;
    }
    final TdApi.Chat chat = chatId != 0 ? tdlib.chat(chatId) : null;
    final TdApi.ChatBackground background = chat != null ? chat.background : null;
    if (background != null && background.background != null && !(background.background.type instanceof TdApi.BackgroundTypeChatTheme)) {
      return new TGBackground(tdlib, background.background);
    }
    final TdApi.Background themeBackground = XgramChatTheme.background(tdlib, chat);
    return themeBackground != null ? new TGBackground(tdlib, themeBackground) : null;
  }

  // Message colors from the wallpaper

  /** This chat's own choice, or without one what Chat style says. */
  public static boolean colors (Tdlib tdlib, long chatId) {
    final String key = key(COLORS_PREFIX, tdlib, chatId);
    final int choice = key != null ? Settings.instance().getInt(key, 0) : 0;
    return choice != 0 ? choice == COLORS_ON : XgramSettings.instance().wallpaperColors();
  }

  @UiThread
  public static void setColors (Tdlib tdlib, long chatId, boolean on) {
    final String key = key(COLORS_PREFIX, tdlib, chatId);
    if (key == null) {
      return;
    }
    if (on == XgramSettings.instance().wallpaperColors()) {
      Settings.instance().remove(key);
    } else {
      Settings.instance().putInt(key, on ? COLORS_ON : COLORS_OFF);
    }
    tdlib.listeners().xgramChatWallpaperChanged(chatId);
  }

  // The menus

  /** Something to take back: a wallpaper of this phone, or one Telegram keeps for a chat with a person. */
  public static boolean canReset (Tdlib tdlib, long chatId) {
    final String key = key(PREFIX, tdlib, chatId), colorsKey = key(COLORS_PREFIX, tdlib, chatId);
    return key != null && (Settings.instance().containsKey(key) || Settings.instance().containsKey(colorsKey) || hasTelegrams(tdlib, chatId));
  }

  private static boolean hasTelegrams (Tdlib tdlib, long chatId) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    return chat != null && chat.background != null && isTelegrams(tdlib, chatId);
  }

  /** The wallpaper screen, for this chat. */
  public static void open (ViewController<?> c, long chatId) {
    final MessagesController.Arguments args = new MessagesController.Arguments(MessagesController.PREVIEW_MODE_WALLPAPER, null, null);
    args.xgramWallpaperChatId = chatId;
    final MessagesController wallpapers = new MessagesController(c.context(), c.tdlib());
    wallpapers.setArguments(args);
    c.navigateTo(wallpapers);
  }

  public static void askReset (ViewController<?> c, long chatId) {
    final Tdlib tdlib = c.tdlib();
    c.showConfirm(Lang.getString(R.string.XgramChatWallpaperResetInfo), Lang.getString(R.string.XgramChatWallpaperReset), () -> {
      final String colorsKey = key(COLORS_PREFIX, tdlib, chatId);
      if (colorsKey != null) {
        Settings.instance().remove(colorsKey);
      }
      forget(tdlib, chatId);
      tdlib.listeners().xgramChatWallpaperChanged(chatId);
      if (hasTelegrams(tdlib, chatId)) {
        tdlib.send(new TdApi.DeleteChatBackground(chatId, false), (ok, error) -> {
          if (error != null) {
            UI.post(() -> UI.showToast(R.string.XgramChatWallpaperFailed, Toast.LENGTH_LONG));
          }
        });
      }
    });
  }
}
