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

import android.view.View;

import androidx.annotation.Nullable;

import com.fahadali.xgram.miniapps.XgramMiniApps;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDelegate;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.ArrayList;
import java.util.List;

/**
 * Attachment menu bots (wallets, shops, games…): the bots you added show up next to Poll in the attach sheet and open
 * as mini apps for the chat; t.me/bot?startattach links add the bot first (after asking) and open it.
 */
public final class XgramAttachBots {
  private XgramAttachBots () { }

  /** The added bots that can be opened in this chat. */
  public static List<TdApi.AttachmentMenuBot> forChat (Tdlib tdlib, long chatId) {
    List<TdApi.AttachmentMenuBot> list = new ArrayList<>();
    TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null) {
      return list;
    }
    for (TdApi.AttachmentMenuBot bot : tdlib.xgramAttachmentMenuBots()) {
      if (bot.isAdded && bot.showInAttachmentMenu && supports(tdlib, chat, bot)) {
        list.add(bot);
      }
    }
    return list;
  }

  private static boolean supports (Tdlib tdlib, TdApi.Chat chat, TdApi.AttachmentMenuBot bot) {
    switch (chat.type.getConstructor()) {
      case TdApi.ChatTypePrivate.CONSTRUCTOR: {
        if (tdlib.isSelfChat(chat)) {
          return bot.supportsSelfChat;
        }
        long userId = ((TdApi.ChatTypePrivate) chat.type).userId;
        if (userId == bot.botUserId) {
          return true;
        }
        return tdlib.isBotChat(chat) ? bot.supportsBotChats : bot.supportsUserChats;
      }
      case TdApi.ChatTypeBasicGroup.CONSTRUCTOR:
        return bot.supportsGroupChats;
      case TdApi.ChatTypeSupergroup.CONSTRUCTOR:
        return ((TdApi.ChatTypeSupergroup) chat.type).isChannel ? bot.supportsChannelChats : bot.supportsGroupChats;
      default:
        return false; // secret chats
    }
  }

  /** The rows above the poll form in the attach sheet: an event (groups), a checklist (Premium) and the bots you added to the attachment menu. */
  public static void addRows (MessagesController owner, List<ListItem> items) {
    final List<ListItem> rows = new ArrayList<>();
    if (owner.xgramCanSendEvent()) {
      rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramNewEvent, R.drawable.baseline_date_range_24, R.string.XgramEvent));
    }
    if (owner.xgramCanSendChecklist()) {
      rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramNewChecklist, R.drawable.baseline_playlist_add_check_24, R.string.XgramChecklist));
    }
    for (TdApi.AttachmentMenuBot bot : forChat(owner.tdlib(), owner.getChatId())) {
      rows.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramAttachBot, R.drawable.deproko_baseline_bots_24, bot.name, false).setData(bot));
    }
    if (rows.isEmpty()) {
      return;
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP)); // a card; in the classic design the sheet's own edge is right there
    }
    for (int i = 0; i < rows.size(); i++) {
      if (i > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
      }
      items.add(rows.get(i));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
  }

  /** Opens what the row is for; null: it is none of {@link #addRows}. */
  public static @androidx.annotation.Nullable Runnable actionOf (MessagesController owner, View row) {
    if (row.getId() == R.id.btn_xgramNewEvent) {
      return owner::xgramComposeEvent;
    }
    if (row.getId() == R.id.btn_xgramNewChecklist) {
      return owner::xgramComposeChecklist;
    }
    final Object item = row.getTag();
    if (row.getId() == R.id.btn_xgramAttachBot && item instanceof ListItem && ((ListItem) item).getData() instanceof TdApi.AttachmentMenuBot) {
      final long botUserId = ((TdApi.AttachmentMenuBot) ((ListItem) item).getData()).botUserId;
      return () -> XgramMiniApps.openAttachMenuBot(owner, owner.getChatId(), owner.getMessageTopicId(), botUserId, "");
    }
    return null;
  }

  /** t.me/bot?startattach (and ?attach=bot) links. */
  public static void openLink (TdlibDelegate delegate, TdApi.InternalLinkTypeAttachmentMenuBot link) {
    final ViewController<?> context = delegate instanceof ViewController ? (ViewController<?>) delegate : UI.getCurrentStackItem();
    if (context == null) {
      return;
    }
    final Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.SearchPublicChat(link.botUsername), (chat, error) -> {
      long botUserId = chat != null && chat.type instanceof TdApi.ChatTypePrivate ? ((TdApi.ChatTypePrivate) chat.type).userId : 0;
      if (botUserId == 0) {
        tdlib.ui().post(() -> UI.showError(error));
        return;
      }
      tdlib.send(new TdApi.GetAttachmentMenuBot(botUserId), (bot, botError) -> tdlib.ui().post(() -> {
        if (bot == null) {
          UI.showError(botError);
          return;
        }
        // the current chat when the link asks for it and the bot can open there; the chat with the bot otherwise
        long current = context.getChatId();
        TdApi.Chat currentChat = current != 0 ? tdlib.chat(current) : null;
        final long chatId = link.targetChat instanceof TdApi.TargetChatCurrent && currentChat != null && supports(tdlib, currentChat, bot) ? current : chat.id;
        final TdApi.MessageTopic topic = chatId == current && context instanceof MessagesController ? ((MessagesController) context).getMessageTopicId() : null;
        Runnable open = () -> XgramMiniApps.openAttachMenuBot(context, chatId, topic, bot.botUserId, link.url);
        if (bot.isAdded) {
          open.run();
          return;
        }
        String info = Lang.getString(bot.requestWriteAccess ? R.string.XgramAttachBotAddWrite : R.string.XgramAttachBotAdd, bot.name);
        context.showOptions(info, new int[] {R.id.btn_done, R.id.btn_cancel},
          new String[] {Lang.getString(R.string.XgramAttachBotAddButton), Lang.getString(R.string.Cancel)}, null,
          new int[] {R.drawable.baseline_add_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
            if (optionId == R.id.btn_done) {
              tdlib.send(new TdApi.ToggleBotIsAddedToAttachmentMenu(bot.botUserId, true, bot.requestWriteAccess), (ok, addError) -> tdlib.ui().post(() -> {
                if (addError != null) {
                  UI.showError(addError);
                } else {
                  open.run();
                }
              }));
            }
            return true;
          });
      }));
    });
  }
}
