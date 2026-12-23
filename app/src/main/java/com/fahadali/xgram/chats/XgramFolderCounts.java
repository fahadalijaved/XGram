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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * XGram: numbers on folder tabs that never got one. TDLib counts a folder's unread chats only once it knows every chat the
 * folder can have in it: all of the main list and, for a folder with chats picked by hand, all of the archive too
 * (DialogFilter::get_folder_ids, MessagesManager::update_list_last_dialog_date). Until then it says nothing, and the tab
 * looked like everything in it was read. Nothing else loads the archive to its end, so this does, after the app has
 * started. TDLib keeps the counts, so later launches have them right away.
 */
public final class XgramFolderCounts {
  private XgramFolderCounts () { }

  private static final long DELAY_MS = 5000; // the first screen of chats comes first
  private static final Set<Integer> working = ConcurrentHashMap.newKeySet();

  /** {@code chatLists}: the lists that have a tab. */
  public static void ensure (@NonNull Tdlib tdlib, @NonNull List<TdApi.ChatList> chatLists) {
    if (findMissing(tdlib, chatLists, 0) == -1 || !working.add(tdlib.id())) {
      return;
    }
    final List<TdApi.ChatList> lists = new ArrayList<>(chatLists);
    tdlib.awaitInitialization(() -> UI.post(() -> next(tdlib, lists, 0), DELAY_MS)); // TDLib has sent the counts it kept by then
  }

  /** One list after the other: when a folder with chats picked by hand is done, the others have their numbers too. */
  private static void next (Tdlib tdlib, List<TdApi.ChatList> lists, int from) {
    final int index = tdlib.isUnauthorized() ? -1 : findMissing(tdlib, lists, from);
    if (index == -1) {
      working.remove(tdlib.id());
      return;
    }
    Log.w("XGram: a folder has no unread count yet, loading its chats");
    tdlib.getAllChats(lists.get(index), chat -> { }, isFinal -> {
      if (isFinal) {
        UI.post(() -> next(tdlib, lists, index + 1));
      }
    }, false);
  }

  private static int findMissing (Tdlib tdlib, @Nullable List<TdApi.ChatList> lists, int from) {
    for (int i = from; lists != null && i < lists.size(); i++) {
      final TdApi.ChatList list = lists.get(i);
      if (TD.isChatListFolder(list) && tdlib.getCounter(list).totalChatCount == -1) { // no updateUnreadChatCount so far
        return i;
      }
    }
    return -1;
  }
}
