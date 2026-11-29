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

import android.util.SparseIntArray;
import android.widget.Toast;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;

import java.util.ArrayList;
import java.util.List;

import tgx.td.ChatId;

/**
 * Unban many at once (Manage group or channel ›  ⋮ › Unban members): every removed member in a list of checkboxes, all
 * ticked (untick who stays out), then they are unbanned one after another; they can join again (or be added back).
 */
public final class XgramBulkUnban {
  private XgramBulkUnban () { }

  private static final int PAGE = 200, MAX = 2000;

  public static boolean canUse (Tdlib tdlib, long chatId) {
    return ChatId.isSupergroup(chatId) && tdlib.canRestrictMembers(chatId);
  }

  public static void show (ViewController<?> c, long chatId) {
    Tdlib tdlib = c.tdlib();
    List<TdApi.ChatMember> members = new ArrayList<>();
    UI.showToast(R.string.XgramUnbanLoading, Toast.LENGTH_SHORT);
    load(tdlib, ChatId.toSupergroupId(chatId), 0, members, () -> UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      if (members.isEmpty()) {
        UI.showToast(R.string.XgramUnbanNone, Toast.LENGTH_SHORT);
        return;
      }
      ListItem[] items = new ListItem[members.size()];
      for (int i = 0; i < items.length; i++) {
        items[i] = new ListItem(ListItem.TYPE_CHECKBOX_OPTION, i + 1, 0, tdlib.senderName(members.get(i).memberId), i + 1, true);
      }
      c.showSettings(new SettingsWrapBuilder(R.id.btn_xgramBulkUnban)
        .addHeaderItem(Lang.getString(R.string.XgramUnbanInfo, members.size()))
        .setRawItems(items)
        .setSaveStr(R.string.XgramUnbanAction)
        .setIntDelegate((id, result) -> {
          List<TdApi.MessageSender> picked = new ArrayList<>();
          for (int i = 0; i < members.size(); i++) {
            if (result.get(i + 1) == i + 1) {
              picked.add(members.get(i).memberId);
            }
          }
          if (!picked.isEmpty()) {
            UI.showToast(Lang.getString(R.string.XgramUnbanning, picked.size()), Toast.LENGTH_SHORT);
            unban(tdlib, chatId, picked, 0, 0);
          }
        }));
    }));
  }

  private static void load (Tdlib tdlib, long supergroupId, int offset, List<TdApi.ChatMember> out, Runnable done) {
    tdlib.send(new TdApi.GetSupergroupMembers(supergroupId, new TdApi.SupergroupMembersFilterBanned(""), offset, PAGE), (result, error) -> {
      if (result == null || result.members.length == 0) {
        done.run();
        return;
      }
      for (TdApi.ChatMember member : result.members) {
        out.add(member);
      }
      if (result.members.length < PAGE || out.size() >= MAX || out.size() >= result.totalCount) {
        done.run();
      } else {
        load(tdlib, supergroupId, out.size(), out, done);
      }
    });
  }

  private static void unban (Tdlib tdlib, long chatId, List<TdApi.MessageSender> senders, int index, int done) {
    if (index >= senders.size()) {
      final int count = done;
      UI.post(() -> UI.showToast(Lang.getString(R.string.XgramUnbanned, count), Toast.LENGTH_SHORT));
      return;
    }
    tdlib.send(new TdApi.SetChatMemberStatus(chatId, senders.get(index), new TdApi.ChatMemberStatusLeft()), (ok, error) -> {
      final int next = done + (error == null ? 1 : 0);
      // One at a time with a short pause, so Telegram doesn't slow the account down
      UI.post(() -> unban(tdlib, chatId, senders, index + 1, next), 250);
    });
  }
}
