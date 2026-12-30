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
package com.fahadali.xgram.layout;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;

import tgx.td.Td;

/**
 * What the chat list's bar says (Settings > Chat list > Title): "Chats", or who is signed in, by name or by username.
 * Only instead of the plain "Chats": a folder, the archive, a filter and Calls keep their own names.
 */
public final class XgramListTitle {
  private XgramListTitle () { }

  public static final int CHATS = 0, NAME = 1, USERNAME = 2;
  public static final int[] MODES = {CHATS, NAME, USERNAME};

  public static @StringRes int nameOf (int mode) {
    switch (mode) {
      case NAME: return R.string.XgramListTitleName;
      case USERNAME: return R.string.XgramListTitleUsername;
      default: return R.string.Chats;
    }
  }

  public static CharSequence get (@Nullable Tdlib tdlib) {
    final CharSequence own = own(tdlib, XgramSettings.instance().listTitle());
    return own != null ? own : Lang.getString(R.string.Chats);
  }

  /** The user's name or username; without a username the name; null: "Chats". */
  public static @Nullable CharSequence own (@Nullable Tdlib tdlib, int mode) {
    if (mode == CHATS || tdlib == null) {
      return null;
    }
    final TdApi.User user = tdlib.myUser();
    if (user == null) {
      return null; // signing in: the name follows (onMyUserUpdated)
    }
    if (mode == USERNAME) {
      final String username = user.usernames != null ? Td.primaryUsername(user.usernames) : null;
      if (username != null && !username.isEmpty()) {
        return "@" + username;
      }
    }
    final String name = ((user.firstName != null ? user.firstName : "") + " " + (user.lastName != null ? user.lastName : "")).trim();
    return name.isEmpty() ? null : name;
  }
}
