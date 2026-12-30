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

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chats picked for something, in the user's order, kept on this phone for each account: Favorite chats, Quiet hours. */
public final class XgramChatPicks {
  private final String prefix;
  private final Map<Integer, long[]> cache = new HashMap<>();

  /** {@code prefix}: of the keys they are kept under. It belongs in XgramAccountData and XgramBackup too. */
  public XgramChatPicks (String prefix) {
    this.prefix = prefix;
  }

  private String key (int accountId) {
    return prefix + accountId + "_ids";
  }

  /** All of them, in order. Any thread; not to be changed. */
  public synchronized long[] ids (int accountId) {
    long[] ids = cache.get(accountId);
    if (ids == null) {
      ids = Settings.instance().getLongArray(key(accountId));
      if (ids == null) {
        ids = new long[0];
      }
      cache.put(accountId, ids);
    }
    return ids;
  }

  private synchronized void save (int accountId, List<Long> list) {
    final long[] ids = new long[list.size()];
    for (int i = 0; i < ids.length; i++) {
      ids[i] = list.get(i);
    }
    cache.put(accountId, ids);
    if (ids.length == 0) {
      Settings.instance().remove(key(accountId));
    } else {
      Settings.instance().putLongArray(key(accountId), ids);
    }
  }

  private List<Long> list (int accountId) {
    final List<Long> list = new ArrayList<>();
    for (long id : ids(accountId)) {
      list.add(id);
    }
    return list;
  }

  /** The keys are gone or new ones came (logout, reset, a restored backup): read again. */
  public synchronized void reload () {
    cache.clear();
  }

  public boolean contains (int accountId, long chatId) {
    if (chatId != 0) {
      for (long id : ids(accountId)) {
        if (id == chatId) {
          return true;
        }
      }
    }
    return false;
  }

  /** A new one comes after the others. */
  public synchronized void set (int accountId, long chatId, boolean isPicked) {
    final List<Long> list = list(accountId);
    final boolean changed = isPicked ? !list.contains(chatId) && list.add(chatId) : list.remove((Long) chatId);
    if (changed) {
      save(accountId, list);
    }
  }

  /** Takes one away; the result puts it back where it was (Undo). */
  public synchronized Runnable remove (int accountId, long chatId) {
    final List<Long> list = list(accountId);
    final int index = list.indexOf(chatId);
    if (index == -1) {
      return () -> { };
    }
    list.remove(index);
    save(accountId, list);
    return () -> putBack(accountId, chatId, index);
  }

  private synchronized void putBack (int accountId, long chatId, int index) {
    final List<Long> list = list(accountId);
    if (!list.contains(chatId)) {
      list.add(Math.min(index, list.size()), chatId);
      save(accountId, list);
    }
  }

  /** The ones to show in the settings: a hidden chat's name stays out of them. */
  public List<Long> shown (Tdlib tdlib) {
    final List<Long> list = list(tdlib.id());
    list.removeIf(id -> XgramHiddenChats.isHidden(tdlib, id));
    return list;
  }

  /** The {@link #shown} ones in a new order ({@code keys}: their ids). The ones left out stay picked, at the end. */
  public synchronized void setOrder (int accountId, List<String> keys) {
    final List<Long> old = list(accountId), list = new ArrayList<>();
    for (String key : keys) {
      final Long id = Long.parseLong(key);
      if (old.remove(id)) {
        list.add(id);
      }
    }
    list.addAll(old);
    save(accountId, list);
  }

  /**
   * TDLib may not have met a chat since the app started: it is read from TDLib's own database (no network). Then
   * {@code after}, on TDLib's thread.
   */
  public void load (Tdlib tdlib, Runnable after) {
    tdlib.runOnTdlibThread(() -> {
      final List<Long> missing = list(tdlib.id());
      missing.removeIf(id -> tdlib.chat(id) != null);
      if (missing.isEmpty()) {
        after.run();
        return;
      }
      final int[] left = {missing.size()};
      for (long id : missing) {
        tdlib.chat(id, chat -> {
          if (--left[0] == 0) {
            after.run();
          }
        });
      }
    });
  }

  // Backup

  public JSONArray exportAccount (int accountId) {
    final JSONArray ids = new JSONArray();
    for (long id : ids(accountId)) {
      ids.put(id);
    }
    return ids;
  }

  /** Replaces the account's chats with a backup's. */
  public void importAccount (int accountId, @Nullable JSONArray ids) {
    final List<Long> list = new ArrayList<>();
    for (int i = 0; ids != null && i < ids.length(); i++) {
      final long id = ids.optLong(i);
      if (id != 0 && !list.contains(id)) {
        list.add(id);
      }
    }
    save(accountId, list);
  }
}
