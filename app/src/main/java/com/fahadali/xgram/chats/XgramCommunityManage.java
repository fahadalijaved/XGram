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
import androidx.annotation.StringRes;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;

import java.util.List;

import me.vkryl.core.lambda.RunnableBool;
import tgx.td.ChatId;

/**
 * Managing a community, like the official apps: making one, adding and removing its chats, and banning a person from
 * all of its chats. The pages are {@link XgramCommunityListController} (chats to add, requests, administrators, removed
 * users) and {@link XgramCommunityAdminController} (one administrator's rights).
 */
public final class XgramCommunityManage {
  private XgramCommunityManage () { }

  /** TDLib's "error" for a chat that needs an administrator's approval first: the request was sent. */
  private static final String REQUEST_CREATED = "COMMUNITY_REQUEST_CREATED";
  private static final String TOO_MANY_CHATS = "COMMUNITY_PEERS_TOO_MUCH";

  // What you can do in the community (TDLib checks the same rights)

  @Nullable
  public static TdApi.CommunityAdministratorRights rights (Tdlib tdlib, long communityId) {
    TdApi.Community community = communityId != 0 ? tdlib.cache().community(communityId) : null;
    if (community == null || community.status == null) {
      return null;
    }
    switch (community.status.getConstructor()) {
      case TdApi.CommunityMemberStatusCreator.CONSTRUCTOR:
        return new TdApi.CommunityAdministratorRights(true, true, true, true, true);
      case TdApi.CommunityMemberStatusAdministrator.CONSTRUCTOR:
        return ((TdApi.CommunityMemberStatusAdministrator) community.status).rights;
    }
    return null;
  }

  /** Whether you add chats at once; everyone else sends a request to the administrators. */
  public static boolean canEditChats (Tdlib tdlib, long communityId) {
    TdApi.CommunityAdministratorRights rights = rights(tdlib, communityId);
    if (rights != null && rights.canEditChatList) {
      return true;
    }
    TdApi.Community community = tdlib.cache().community(communityId);
    return community != null && community.permissions != null && community.permissions.canEditChatList;
  }

  public static boolean canHandleRequests (Tdlib tdlib, long communityId) {
    TdApi.CommunityAdministratorRights rights = rights(tdlib, communityId);
    return rights != null && rights.canEditChatList;
  }

  public static boolean canBan (Tdlib tdlib, long communityId) {
    TdApi.CommunityAdministratorRights rights = rights(tdlib, communityId);
    return rights != null && rights.canBanMembers;
  }

  public static boolean canPromote (Tdlib tdlib, long communityId) {
    TdApi.CommunityAdministratorRights rights = rights(tdlib, communityId);
    return rights != null && rights.canPromoteMembers;
  }

  /** Whether you are in the community (its chats can be suggested by any member). */
  public static boolean isMember (@Nullable TdApi.Community community) {
    if (community == null || !community.haveAccess || community.status == null) {
      return false;
    }
    int status = community.status.getConstructor();
    return status != TdApi.CommunityMemberStatusLeft.CONSTRUCTOR && status != TdApi.CommunityMemberStatusBanned.CONSTRUCTOR;
  }

  /** Administrators who edit the chat list, and the owner of the chat itself. */
  public static boolean canRemoveChat (Tdlib tdlib, long communityId, long chatId) {
    return canHandleRequests(tdlib, communityId) || isChatOwner(tdlib, chatId);
  }

  /** The chats a community takes from you: groups and channels you own, and your bots. */
  public static boolean isChatOwner (Tdlib tdlib, long chatId) {
    if (ChatId.isPrivate(chatId)) {
      TdApi.User user = tdlib.chatUser(chatId);
      return org.thunderdog.challegram.data.TD.canEditBot(user);
    }
    TdApi.ChatMemberStatus status = tdlib.chatStatus(chatId);
    return status != null && status.getConstructor() == TdApi.ChatMemberStatusCreator.CONSTRUCTOR;
  }

  public static String nameOf (Tdlib tdlib, long communityId) {
    TdApi.Community community = communityId != 0 ? tdlib.cache().community(communityId) : null;
    return community != null && !community.name.isEmpty() ? community.name : Lang.getString(R.string.XgramCommunity);
  }

  // Small helpers

  static void toast (@StringRes int res) {
    UI.post(() -> {
      if (!com.fahadali.xgram.appearance.XgramSnackbar.show(Lang.getString(res), Toast.LENGTH_SHORT)) {
        UI.showToast(res, Toast.LENGTH_SHORT);
      }
    });
  }

  /** Any thread. */
  static void showError (TdApi.Error error) {
    if (TOO_MANY_CHATS.equals(error.message)) {
      toast(R.string.XgramCommunityFull);
    } else {
      UI.showError(error);
    }
  }

  /** The community's chat list and counts are read again, for every page that shows them. */
  static void reload (Tdlib tdlib, long communityId) {
    tdlib.send(new TdApi.GetCommunityFullInfo(communityId), (full, error) -> {
      if (full != null) {
        tdlib.cache().xgramOnCommunityFullLoaded(communityId, full);
      }
    });
  }

  private static void onChatMoved (Tdlib tdlib, long chatId, long communityId) {
    if (!ChatId.isBasicGroup(chatId)) { // a small group becomes another chat (a supergroup) on its way in
      XgramCommunities.confirm(tdlib, chatId, communityId);
    }
  }

  private static void run (@Nullable Runnable after) {
    if (after != null) {
      UI.post(after);
    }
  }

  // Adding a chat

  /** Asks who sees the chat in the community, then adds it (or sends the request). */
  public static void askAndAdd (ViewController<?> context, long communityId, long chatId, @Nullable Runnable after) {
    final Tdlib tdlib = context.tdlib();
    final boolean atOnce = canEditChats(tdlib, communityId);
    upgradeWarning(context, chatId, () -> {
      final CharSequence info = Lang.getStringBold(atOnce ? R.string.XgramCommunityAddInfo : R.string.XgramCommunityAddRequestInfo, tdlib.chatTitle(chatId), nameOf(tdlib, communityId));
      askVisibility(context, info, atOnce ? R.string.XgramCommunityAdd : R.string.XgramCommunitySendRequest, hidden -> add(tdlib, communityId, chatId, hidden, after));
    });
  }

  /** A small (basic) group becomes a supergroup when it joins a community, which can't be undone: asked first. */
  private static void upgradeWarning (ViewController<?> context, long chatId, Runnable act) {
    if (ChatId.isBasicGroup(chatId)) {
      context.showConfirm(Lang.getMarkdownString(context, R.string.UpgradeChatPrompt), Lang.getString(R.string.Proceed), act);
    } else {
      act.run();
    }
  }

  private static void askVisibility (ViewController<?> context, CharSequence info, @StringRes int saveRes, RunnableBool onPicked) {
    context.showSettings(new SettingsWrapBuilder(R.id.btn_xgramCommunityVisibility)
      .xgramSetHeadline(0, Lang.getString(R.string.XgramCommunityVisibility)) // Expressive design only
      .addHeaderItem(info)
      .setRawItems(new ListItem[] {
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_visible, 0, R.string.XgramCommunityVisibleAll, R.id.btn_xgramCommunityVisibility, true),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_hidden, 0, R.string.XgramCommunityVisibleHidden, R.id.btn_xgramCommunityVisibility, false)
      })
      .setIntDelegate((id, result) -> onPicked.runWithBool(result.get(R.id.btn_xgramCommunityVisibility) == R.id.btn_hidden))
      .setSaveStr(saveRes)
    );
  }

  private static void add (Tdlib tdlib, long communityId, long chatId, boolean hidden, @Nullable Runnable after) {
    tdlib.send(new TdApi.AddCommunityChat(communityId, chatId, hidden), (ok, error) -> {
      if (error != null) {
        if (REQUEST_CREATED.equals(error.message)) {
          toast(R.string.XgramCommunityRequestSent);
          run(after);
        } else {
          showError(error);
        }
        return;
      }
      onChatMoved(tdlib, chatId, communityId);
      reload(tdlib, communityId);
      toast(R.string.XgramCommunityChatAdded);
      run(after);
    });
  }

  /** Your group, channel or bot: into a community you are in, or into a new one. */
  public static void showAddTo (ViewController<?> context, long chatId, @Nullable Runnable after) {
    final Tdlib tdlib = context.tdlib();
    final List<Long> communities = XgramCommunities.joined(tdlib);
    if (communities.isEmpty()) {
      create(context, chatId, after);
      return;
    }
    final int count = communities.size();
    final int[] ids = new int[count + 1];
    final String[] titles = new String[count + 1];
    final int[] colors = new int[count + 1];
    final int[] icons = new int[count + 1];
    for (int i = 0; i < count; i++) {
      ids[i] = i + 1;
      titles[i] = nameOf(tdlib, communities.get(i));
      colors[i] = ViewController.OptionColor.NORMAL;
      icons[i] = R.drawable.baseline_group_24;
    }
    ids[count] = R.id.btn_xgramCommunityNew;
    titles[count] = Lang.getString(R.string.XgramCommunityNew);
    colors[count] = ViewController.OptionColor.NORMAL;
    icons[count] = R.drawable.baseline_add_24;
    context.showOptions(Lang.getString(R.string.XgramCommunityAddToInfo), ids, titles, colors, icons, (itemView, id) -> {
      if (id == R.id.btn_xgramCommunityNew) {
        create(context, chatId, after);
      } else if (id >= 1 && id <= count) {
        askAndAdd(context, communities.get(id - 1), chatId, after);
      }
      return true;
    });
  }

  /** A new community with this chat as its first one, then its page. */
  public static void create (ViewController<?> context, long chatId, @Nullable Runnable after) {
    final Tdlib tdlib = context.tdlib();
    upgradeWarning(context, chatId, () ->
      context.openInputAlert(Lang.getString(R.string.XgramCommunityNew), Lang.getString(R.string.XgramCommunityName), R.string.XgramCommunityCreate, R.string.Cancel, null, (inputView, result) -> {
        final String name = result.trim();
        if (name.isEmpty()) {
          return false;
        }
        tdlib.send(new TdApi.CreateCommunity(name, chatId, false), (created, error) -> {
          if (error != null) {
            showError(error);
            return;
          }
          onChatMoved(tdlib, chatId, created.id);
          reload(tdlib, created.id);
          UI.post(() -> {
            if (after != null) {
              after.run();
            }
            if (!context.isDestroyed()) {
              XgramCommunityController.open(context, created.id);
            }
          });
        });
        return true;
      }, true)
    );
  }

  // Removing a chat

  public static void confirmRemove (ViewController<?> context, long communityId, long chatId, @Nullable Runnable after) {
    final Tdlib tdlib = context.tdlib();
    context.showConfirm(Lang.getStringBold(R.string.XgramCommunityRemoveConfirm, tdlib.chatTitle(chatId), nameOf(tdlib, communityId)), Lang.getString(R.string.XgramCommunityRemoveChat), R.drawable.baseline_remove_circle_24, ViewController.OptionColor.RED, () ->
      tdlib.send(new TdApi.RemoveCommunityChat(communityId, chatId), (ok, error) -> {
        if (error != null) {
          showError(error);
          return;
        }
        XgramCommunities.confirm(tdlib, chatId, 0);
        reload(tdlib, communityId);
        toast(R.string.XgramCommunityChatRemoved);
        run(after);
      })
    );
  }

  // Banning a person from every chat of the community

  /** Says what goes with the person (their own chats leave the community too), then bans. */
  public static void confirmBan (ViewController<?> context, long communityId, TdApi.MessageSender senderId, @Nullable Runnable after) {
    final Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.GetCommunityMemberChats(communityId, senderId), (chats, error) -> UI.post(() -> {
      if (context.isDestroyed()) {
        return;
      }
      final int owned = chats != null ? chats.ownedChatIds.length : 0;
      final String name = tdlib.senderName(senderId);
      final CharSequence info = owned > 0 ?
        Lang.getStringBold(R.string.XgramCommunityBanOwnerInfo, name, nameOf(tdlib, communityId), Lang.plural(R.string.xChats, owned)) :
        Lang.getStringBold(R.string.XgramCommunityBanInfo, name, nameOf(tdlib, communityId));
      context.showConfirm(info, Lang.getString(R.string.XgramCommunityBan), R.drawable.baseline_block_24, ViewController.OptionColor.RED, () ->
        setBanned(tdlib, communityId, senderId, true, after)
      );
    }));
  }

  static void setBanned (Tdlib tdlib, long communityId, TdApi.MessageSender senderId, boolean banned, @Nullable Runnable after) {
    tdlib.send(new TdApi.ToggleCommunityMemberIsBanned(communityId, senderId, banned), (ok, error) -> {
      if (error != null) {
        showError(error);
        return;
      }
      reload(tdlib, communityId);
      toast(banned ? R.string.XgramCommunityBanned : R.string.XgramCommunityUnbanned);
      run(after);
    });
  }

  /** A row that keeps its look, with or without a click. */
  static void setClickable (SettingView view, boolean clickable) {
    view.setIgnoreEnabled(true);
    view.setEnabled(clickable);
  }

  /** The value of a chat's Community row on its edit page. */
  public static String valueFor (Tdlib tdlib, TdApi.Chat chat) {
    long communityId = XgramCommunityController.communityOf(tdlib, chat);
    return communityId != 0 ? nameOf(tdlib, communityId) : Lang.getString(R.string.XgramCommunityNone);
  }

  /** The Community row of a chat's edit page. */
  public static void onChatRowClick (ViewController<?> context, TdApi.Chat chat, Runnable after) {
    final Tdlib tdlib = context.tdlib();
    final long communityId = XgramCommunityController.communityOf(tdlib, chat);
    if (communityId == 0) {
      showAddTo(context, chat.id, after);
      return;
    }
    context.showOptions(nameOf(tdlib, communityId),
      new int[] {R.id.btn_xgramOpenCommunity, R.id.btn_xgramCommunityRemoveChat},
      new String[] {Lang.getString(R.string.XgramOpenCommunity), Lang.getString(R.string.XgramCommunityRemoveChat)},
      new int[] {ViewController.OptionColor.NORMAL, ViewController.OptionColor.RED},
      new int[] {R.drawable.baseline_group_24, R.drawable.baseline_remove_circle_24},
      (itemView, id) -> {
        if (id == R.id.btn_xgramOpenCommunity) {
          XgramCommunityController.open(context, communityId);
        } else if (id == R.id.btn_xgramCommunityRemoveChat) {
          confirmRemove(context, communityId, chat.id, after);
        }
        return true;
      });
  }
}
