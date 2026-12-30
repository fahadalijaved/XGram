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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import me.vkryl.leveldb.LevelDB;
import tgx.td.ChatId;
import tgx.td.ChatPosition;

/**
 * Which chats belong to which community, as far as this device has seen: from groups' full info (communityId), the
 * community's full info and "added to the community" messages (TDLib only lists a community's chats in its full
 * info, which isn't always there). Stored per account, kept in memory for the chat list.
 *
 * The chat list shows one row per community, like the official apps: its "front" chat, the member most recently
 * active in that list, drawn as the community. The other members are left out of the list.
 */
public final class XgramCommunities {
  private XgramCommunities () { }

  public interface Listener {
    /**
     * A chat joined or left a community (chatId), or merging was switched (chatId 0): lists check that community
     * again, and show the chat if it's no longer hidden.
     */
    void onCommunityMembersChanged (Tdlib tdlib, long communityId, long chatId);
  }

  private static final List<Listener> listeners = new CopyOnWriteArrayList<>();
  /** account id → (chat id → community id) */
  private static final Map<Integer, Map<Long, Long>> memberships = new ConcurrentHashMap<>();
  /**
   * account id → (chat id → community id, 0 for none) learned this session from the chat's own full info or a live
   * service message. These win over TDLib's cached community chat list and over old last messages.
   */
  private static final Map<Integer, Map<Long, Long>> confirmed = new ConcurrentHashMap<>();

  /** Per-community merge mode: the global setting, one chat, or separate chats. */
  public static final int MODE_DEFAULT = 0, MODE_ONE_CHAT = 1, MODE_SEPARATE = 2;
  /** account id → (community id → mode), loaded from the store on first use. */
  private static final Map<Integer, Map<Long, Integer>> modes = new ConcurrentHashMap<>();

  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  private static String prefix (Tdlib tdlib) {
    return "xgram_cm_" + tdlib.id() + "_";
  }

  private static Map<Long, Long> map (Tdlib tdlib) {
    Map<Long, Long> map = memberships.get(tdlib.id());
    if (map == null) {
      map = new ConcurrentHashMap<>();
      String prefix = prefix(tdlib);
      for (LevelDB.Entry entry : Settings.instance().pmc().find(prefix)) {
        try {
          long communityId = entry.asLong();
          if (communityId != 0) {
            map.put(Long.parseLong(entry.key().substring(prefix.length())), communityId);
          }
        } catch (Throwable ignored) { }
      }
      Map<Long, Long> existing = memberships.putIfAbsent(tdlib.id(), map);
      if (existing != null) {
        map = existing;
      }
    }
    return map;
  }

  public static void remember (Tdlib tdlib, long chatId, long communityId) {
    if (chatId == 0) {
      return;
    }
    Map<Long, Long> map = map(tdlib);
    Long old = map.get(chatId);
    long oldId = old != null ? old : 0;
    if (oldId == communityId) {
      return;
    }
    String key = prefix(tdlib) + chatId;
    if (communityId == 0) {
      map.remove(chatId);
      Settings.instance().remove(key);
    } else {
      map.put(chatId, communityId);
      Settings.instance().putLong(key, communityId);
    }
    XgramCommunityMute.onMember(tdlib, chatId, oldId, communityId);
    for (Listener listener : listeners) {
      if (oldId != 0) {
        listener.onCommunityMembersChanged(tdlib, oldId, chatId);
      }
      if (communityId != 0) {
        listener.onCommunityMembersChanged(tdlib, communityId, chatId);
      }
    }
  }

  private static Map<Long, Long> confirmedMap (Tdlib tdlib) {
    Map<Long, Long> map = confirmed.get(tdlib.id());
    if (map == null) {
      map = new ConcurrentHashMap<>();
      Map<Long, Long> existing = confirmed.putIfAbsent(tdlib.id(), map);
      if (existing != null) {
        map = existing;
      }
    }
    return map;
  }

  /** What the chat itself (or an answer to a change of ours) says; 0: in no community. Any thread. */
  static void confirm (Tdlib tdlib, long chatId, long communityId) {
    if (chatId != 0) {
      confirmedMap(tdlib).put(chatId, communityId);
      remember(tdlib, chatId, communityId);
    }
  }

  /** The community the chat's own info says it is in (0: none), or null when not known this session. */
  @Nullable
  public static Long confirmedCommunity (Tdlib tdlib, long chatId) {
    return confirmedMap(tdlib).get(chatId);
  }

  public static boolean isConfirmed (Tdlib tdlib, long chatId) {
    return confirmedMap(tdlib).containsKey(chatId);
  }

  /** The community was deleted: its chats are no longer in any community on this device. */
  public static void forgetCommunity (Tdlib tdlib, long communityId) {
    if (communityId == 0) {
      return;
    }
    for (long chatId : chatsOf(tdlib, communityId)) {
      confirm(tdlib, chatId, 0); // what this session learned about the community is gone with it
    }
  }

  /** The account in this slot logged out (its stored keys are removed by XgramAccountData). */
  public static void forgetAccount (int accountId) {
    memberships.remove(accountId);
    confirmed.remove(accountId);
    modes.remove(accountId);
    XgramCommunityMute.forgetAccount(accountId);
    com.fahadali.xgram.XgramAccountData.removeKeys(lookRequested, accountId + "_");
  }

  private static final java.util.Set<String> lookRequested = ConcurrentHashMap.newKeySet();

  /** A merged row needs the community's name and photo, which TDLib doesn't load with the chats: asks once. */
  public static void requestLookIfNeeded (Tdlib tdlib, long communityId) {
    if (communityId == 0 || tdlib.cache().community(communityId) != null || !lookRequested.add(tdlib.id() + "_" + communityId)) {
      return;
    }
    tdlib.send(new TdApi.GetCommunityFullInfo(communityId), (full, error) -> {
      if (full != null) {
        tdlib.cache().xgramOnCommunityFullLoaded(communityId, full);
      }
    });
  }

  /** TDLib thread: the client restarts and forgets its communities. */
  public static void onChatsReset (Tdlib tdlib) {
    XgramCommunityMute.onChatsReset(tdlib);
    com.fahadali.xgram.XgramAccountData.removeKeys(lookRequested, tdlib.id() + "_");
  }

  /** Merging was switched on or off: every account's lists check their communities again. */
  public static void notifyAllAccounts () {
    for (org.thunderdog.challegram.telegram.TdlibAccount account : org.thunderdog.challegram.telegram.TdlibManager.instance()) {
      Tdlib tdlib = account.activeTdlib();
      if (tdlib != null) {
        notifyAllChanged(tdlib);
      }
    }
  }

  /** Merging was switched on or off: every community is checked again. */
  public static void notifyAllChanged (Tdlib tdlib) {
    List<Long> communities = new ArrayList<>();
    for (Long id : map(tdlib).values()) {
      if (!communities.contains(id)) {
        communities.add(id);
      }
    }
    for (Listener listener : listeners) {
      for (long id : communities) {
        listener.onCommunityMembersChanged(tdlib, id, 0);
      }
    }
  }

  public static long communityOf (Tdlib tdlib, long chatId) {
    Long id = map(tdlib).get(chatId);
    return id != null ? id : 0;
  }

  /** The communities you are in, as far as TDLib and this device know them (TDLib has no list of them), by name. */
  public static List<Long> joined (Tdlib tdlib) {
    List<Long> result = new ArrayList<>();
    for (Long id : map(tdlib).values()) {
      if (!result.contains(id) && XgramCommunityManage.isMember(tdlib.cache().community(id))) {
        result.add(id);
      }
    }
    java.util.Collections.sort(result, (a, b) -> XgramCommunityManage.nameOf(tdlib, a).compareToIgnoreCase(XgramCommunityManage.nameOf(tdlib, b)));
    return result;
  }

  /** Chats known to be in the community. */
  public static List<Long> chatsOf (Tdlib tdlib, long communityId) {
    List<Long> chats = new ArrayList<>();
    for (Map.Entry<Long, Long> entry : map(tdlib).entrySet()) {
      if (entry.getValue() == communityId) {
        chats.add(entry.getKey());
      }
    }
    return chats;
  }

  // Merging in the chat list

  public static boolean isMergeEnabled () {
    return com.fahadali.xgram.XgramSettings.instance().mergeCommunities();
  }

  /** Whether this community is shown as one row: its own mode, or the global setting when it has none. */
  public static boolean isMergeEnabled (Tdlib tdlib, long communityId) {
    switch (mergeMode(tdlib, communityId)) {
      case MODE_ONE_CHAT:
        return true;
      case MODE_SEPARATE:
        return false;
      default:
        return isMergeEnabled();
    }
  }

  private static String modePrefix (Tdlib tdlib) {
    return "xgram_cmode_" + tdlib.id() + "_";
  }

  private static Map<Long, Integer> modeMap (Tdlib tdlib) {
    Map<Long, Integer> map = modes.get(tdlib.id());
    if (map == null) {
      map = new ConcurrentHashMap<>();
      String prefix = modePrefix(tdlib);
      for (LevelDB.Entry entry : Settings.instance().pmc().find(prefix)) {
        try {
          int mode = entry.asInt();
          if (mode == MODE_ONE_CHAT || mode == MODE_SEPARATE) {
            map.put(Long.parseLong(entry.key().substring(prefix.length())), mode);
          }
        } catch (Throwable ignored) { }
      }
      Map<Long, Integer> existing = modes.putIfAbsent(tdlib.id(), map);
      if (existing != null) {
        map = existing;
      }
    }
    return map;
  }

  /** {@link #MODE_DEFAULT}, {@link #MODE_ONE_CHAT} or {@link #MODE_SEPARATE}. Any thread. */
  public static int mergeMode (Tdlib tdlib, long communityId) {
    Integer mode = modeMap(tdlib).get(communityId);
    return mode != null ? mode : MODE_DEFAULT;
  }

  /** Stores the mode and makes the lists check the community again (members come back, or merge). */
  public static void setMergeMode (Tdlib tdlib, long communityId, int mode) {
    if (communityId == 0 || mergeMode(tdlib, communityId) == mode) {
      return;
    }
    String key = modePrefix(tdlib) + communityId;
    if (mode == MODE_DEFAULT) {
      modeMap(tdlib).remove(communityId);
      Settings.instance().remove(key);
    } else {
      modeMap(tdlib).put(communityId, mode);
      Settings.instance().putInt(key, mode);
    }
    for (Listener listener : listeners) {
      listener.onCommunityMembersChanged(tdlib, communityId, 0);
    }
  }

  /**
   * The member of the community most recently active in this list (pinned ones first), or 0 when fewer than two
   * members are in the list: then nothing is merged.
   */
  public static long frontChat (Tdlib tdlib, long communityId, TdApi.ChatList chatList) {
    if (communityId == 0 || !isMergeEnabled(tdlib, communityId)) {
      return 0;
    }
    long bestId = 0;
    boolean bestPinned = false;
    long bestOrder = 0;
    int present = 0;
    for (Map.Entry<Long, Long> entry : map(tdlib).entrySet()) {
      if (entry.getValue() != communityId) {
        continue;
      }
      TdApi.Chat chat = tdlib.chat(entry.getKey());
      TdApi.ChatPosition position = chat != null ? ChatPosition.findPosition(chat, chatList) : null;
      if (position == null || position.order == 0 || com.fahadali.xgram.later.XgramLater.isSnoozedPending(tdlib, chat.id)) {
        continue; // XGram Later: a snoozed member is left out, so the community's row never goes with it
      }
      present++;
      if (bestId == 0 || (position.isPinned && !bestPinned) || (position.isPinned == bestPinned && position.order > bestOrder)) {
        bestId = chat.id;
        bestPinned = position.isPinned;
        bestOrder = position.order;
      }
    }
    return present >= 2 ? bestId : 0;
  }

  /** Whether the chat is left out of the list, its community being shown by another member. */
  public static boolean isHidden (Tdlib tdlib, TdApi.Chat chat, TdApi.ChatList chatList) {
    long communityId = communityOf(tdlib, chat.id);
    if (communityId == 0) {
      return false;
    }
    long front = frontChat(tdlib, communityId, chatList);
    return front != 0 && front != chat.id;
  }

  /** The community this row stands for, if the chat is the front of a merged community. */
  public static long mergedCommunity (Tdlib tdlib, long chatId, TdApi.ChatList chatList) {
    long communityId = communityOf(tdlib, chatId);
    return communityId != 0 && frontChat(tdlib, communityId, chatList) == chatId ? communityId : 0;
  }

  /** Members of a merged community present in the list, the front first. */
  public static List<TdApi.Chat> presentMembers (Tdlib tdlib, long communityId, TdApi.ChatList chatList) {
    List<TdApi.Chat> chats = new ArrayList<>();
    for (Map.Entry<Long, Long> entry : map(tdlib).entrySet()) {
      if (entry.getValue() != communityId) {
        continue;
      }
      TdApi.Chat chat = tdlib.chat(entry.getKey());
      TdApi.ChatPosition position = chat != null ? ChatPosition.findPosition(chat, chatList) : null;
      if (position != null && position.order != 0 && !com.fahadali.xgram.later.XgramLater.isSnoozedPending(tdlib, chat.id)) {
        chats.add(chat);
      }
    }
    return chats;
  }

  // Sources of membership

  /** TdlibCache, on every supergroup full info. */
  public static void onSupergroupFull (Tdlib tdlib, long supergroupId, @Nullable TdApi.SupergroupFullInfo full) {
    if (full != null) {
      confirm(tdlib, ChatId.fromSupergroupId(supergroupId), full.communityId);
    }
  }

  /** TdlibCache, on every user full info: a bot's community (TDLib sends 0 for everyone else). */
  public static void onUserFull (Tdlib tdlib, long userId, @Nullable TdApi.UserFullInfo full) {
    if (full != null && (full.communityId != 0 || full.botInfo != null)) {
      confirm(tdlib, ChatId.fromUserId(userId), full.communityId);
    }
  }

  /** A new message (live): "added to / joined from / removed from the community" tells which community the chat is in. */
  public static void onMessage (Tdlib tdlib, @Nullable TdApi.Message message) {
    long communityId = communityFromMessage(message);
    if (communityId != -1) {
      confirm(tdlib, message.chatId, communityId);
    }
  }

  /**
   * A chat's last message, when its row is built. It can be old (an admin may have deleted the later "removed"
   * message), so it never overrides what this session learned from the chat itself.
   */
  public static void onLastMessage (Tdlib tdlib, @Nullable TdApi.Message message) {
    long communityId = communityFromMessage(message);
    if (communityId != -1 && !isConfirmed(tdlib, message.chatId)) {
      remember(tdlib, message.chatId, communityId);
    }
  }

  /** The community a service message puts its chat in, 0 for "removed", -1 for any other message. */
  private static long communityFromMessage (@Nullable TdApi.Message message) {
    if (message == null || message.content == null) {
      return -1;
    }
    switch (message.content.getConstructor()) {
      case TdApi.MessageChatAddedToCommunity.CONSTRUCTOR:
        return ((TdApi.MessageChatAddedToCommunity) message.content).communityId;
      case TdApi.MessageChatJoinFromCommunity.CONSTRUCTOR:
        return ((TdApi.MessageChatJoinFromCommunity) message.content).communityId;
      case TdApi.MessageChatRemovedFromCommunity.CONSTRUCTOR:
        return 0;
    }
    return -1;
  }
}
