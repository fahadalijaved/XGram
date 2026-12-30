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

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.RightId;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ChatsController;

import java.util.List;

/**
 * Favorite chats: the first ones in the share sheet, right after Saved Messages, in the user's order. Added and removed by
 * holding a chat there, or in Message box and sending. Kept on this phone for each account.
 */
public final class XgramShareFavorites {
  private XgramShareFavorites () { }

  public static final String PREFIX = "xgram_sf_";

  private static final XgramChatPicks PICKS = new XgramChatPicks(PREFIX);

  /** All of them, in order. Any thread; not to be changed. */
  public static long[] ids (int accountId) {
    return PICKS.ids(accountId);
  }

  /** The keys are gone or new ones came (logout, reset, a restored backup): read again. */
  public static void reload () {
    PICKS.reload();
  }

  public static boolean isFavorite (Tdlib tdlib, long chatId) {
    return PICKS.contains(tdlib.id(), chatId);
  }

  /** A new favorite comes after the others. */
  public static void setFavorite (Tdlib tdlib, long chatId, boolean isFavorite) {
    PICKS.set(tdlib.id(), chatId, isFavorite);
  }

  /** Takes a favorite away; the result puts it back where it was (Undo). */
  public static Runnable remove (Tdlib tdlib, long chatId) {
    return PICKS.remove(tdlib.id(), chatId);
  }

  /** The ones to show in the settings: a hidden chat's name stays out of them. */
  public static List<Long> shown (Tdlib tdlib) {
    return PICKS.shown(tdlib);
  }

  /** The {@link #shown} ones in a new order ({@code keys}: their ids). The ones left out keep being favorites, at the end. */
  public static void setOrder (Tdlib tdlib, List<String> keys) {
    PICKS.setOrder(tdlib.id(), keys);
  }

  /** Something can be sent there now (as ShareController.accept: the share sheet lists no other chats). */
  public static boolean canShareTo (Tdlib tdlib, @Nullable TdApi.Chat chat) {
    if (chat == null || !tdlib.chatAvailable(chat)) {
      return false;
    }
    final Tdlib.RestrictionStatus status = tdlib.getRestrictionStatus(chat, RightId.SEND_BASIC_MESSAGES);
    return status == null || !status.isGlobal() || tdlib.canSendSendSomeMedia(chat, true);
  }

  /** Chats TDLib hasn't met yet are read from its database; then {@code after}, on TDLib's thread. */
  public static void load (Tdlib tdlib, Runnable after) {
    PICKS.load(tdlib, after);
  }

  // Rows of the settings pages

  /** {@code isLoaded}: after {@link #load}, so a chat that isn't there now can't be opened any more. */
  public static String title (Tdlib tdlib, long chatId, boolean isLoaded) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    return chat != null ? tdlib.chatTitle(chat) : isLoaded ? Lang.getString(R.string.XgramFavoriteChatsGone) : "…";
  }

  /** Why a favorite isn't in the share sheet now, or null. */
  @Nullable
  public static String note (Tdlib tdlib, long chatId) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    return chat != null && !canShareTo(tdlib, chat) ? Lang.getString(R.string.YouCantSendMessages) : null;
  }

  @DrawableRes
  public static int icon (Tdlib tdlib, long chatId) {
    return tdlib.isChannel(chatId) ? R.drawable.baseline_bullhorn_24 : tdlib.isMultiChat(chatId) ? R.drawable.baseline_group_24 : tdlib.isBotChat(chatId) ? R.drawable.deproko_baseline_bots_24 : R.drawable.baseline_person_24;
  }

  /** Add a chat: the chat list to pick it from. {@code onAdded} on the main thread. */
  public static void pick (ViewController<?> context, Runnable onAdded) {
    final Tdlib tdlib = context.tdlib();
    final ChatsController picker = new ChatsController(context.context(), tdlib);
    picker.setArguments(new ChatsController.Arguments(new ChatsController.PickerDelegate() {
      @Override
      public boolean onChatPicked (TdApi.Chat chat, Runnable onDone) {
        if (tdlib.isSelfChat(chat)) {
          UI.showToast(R.string.XgramFavoriteChatsSaved, Toast.LENGTH_SHORT);
          return false;
        }
        if (!canShareTo(tdlib, chat)) {
          UI.showToast(R.string.YouCantSendMessages, Toast.LENGTH_SHORT);
          return false;
        }
        setFavorite(tdlib, chat.id, true);
        onAdded.run();
        picker.navigateBack();
        return false; // true would open the chat
      }

      @Override
      public int getTitleStringRes () {
        return R.string.XgramFavoriteChatsAdd;
      }
    }));
    context.navigateTo(picker);
  }

  // Backup

  public static JSONArray exportAccount (int accountId) {
    return PICKS.exportAccount(accountId);
  }

  /** Replaces the account's favorites with a backup's. */
  public static void importAccount (int accountId, @Nullable JSONArray ids) {
    PICKS.importAccount(accountId, ids);
  }
}
