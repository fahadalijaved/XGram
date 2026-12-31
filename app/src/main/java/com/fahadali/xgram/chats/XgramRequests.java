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

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.later.XgramLater;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.ChatFilter;
import org.thunderdog.challegram.telegram.ChatListListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibChatList;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ChatsController;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableBool;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.ChatId;
import tgx.td.ChatPosition;

/**
 * Message requests (Settings › Privacy › Who can see and reach you, off at first): when somebody you don't know writes
 * first, their chat waits in Requests, a row at the top of the chats, instead of the chat list and the folders. It makes
 * no sound, isn't in the badges, and they aren't told that you read it until you answer or accept.
 *
 * Who that is, Telegram says: it is the chat that shows Block, Add contact and a cross at its top. Such a chat waits
 * until you take it in: you answer, tap Accept or the cross, pin or archive it, or add them, on any device. Which chats
 * wait and which were taken in is kept on the phone, as the lists and the notifications need it before Telegram's own
 * list is loaded.
 */
public final class XgramRequests {
  private XgramRequests () { }

  /** account_chat: true, taken in; false, waits (XgramAccountData removes them). account_done: the old chats were looked through. */
  public static final String PREFIX = "xgram_rq_";
  private static final String DONE = "done";

  /** The filter of the Requests page: the one list that shows them. */
  public static final class Filter implements ChatFilter {
    private final Tdlib tdlib;

    Filter (Tdlib tdlib) {
      this.tdlib = tdlib;
    }

    @Override
    public boolean accept (TdApi.Chat chat) {
      return isRequest(tdlib, chat);
    }

    @Override
    public int getEmptyStringRes () {
      return R.string.XgramRequestsEmpty;
    }
  }

  // What is kept

  private static Map<Integer, Map<Long, Boolean>> accounts;

  /** The account's chats: taken in (true) or waiting (false). */
  private static synchronized Map<Long, Boolean> states (int accountId) {
    if (accounts == null) {
      accounts = new HashMap<>();
      for (me.vkryl.leveldb.LevelDB.Entry entry : Settings.instance().pmc().find(PREFIX)) {
        final String[] parts = entry.key().substring(PREFIX.length()).split("_", 2);
        if (parts.length == 2 && !DONE.equals(parts[1])) {
          accounts.computeIfAbsent(StringUtils.parseInt(parts[0]), id -> new ConcurrentHashMap<>()).put(StringUtils.parseLong(parts[1]), entry.asBoolean());
        }
      }
    }
    return accounts.computeIfAbsent(accountId, id -> new ConcurrentHashMap<>());
  }

  private static String key (int accountId, Object of) {
    return PREFIX + accountId + "_" + of;
  }

  public static void forgetAccount (int accountId) {
    states(accountId).clear();
    looking.remove(accountId); // it ends by itself
    final String prefix = key(accountId, "");
    for (Set<String> keys : java.util.Arrays.asList(foundOut, asked, deciding, waitsForAnswer.keySet())) {
      keys.removeIf(key -> key.startsWith(prefix));
    }
  }

  private static boolean set (Tdlib tdlib, long chatId, boolean takenIn) {
    final Boolean old = states(tdlib.id()).put(chatId, takenIn);
    if (old != null && old == takenIn) {
      return false;
    }
    Settings.instance().putBoolean(key(tdlib.id(), chatId), takenIn);
    return true;
  }

  // Which chats

  private static boolean isOn () {
    return XgramSettings.instance().messageRequests();
  }

  /** A person who isn't in your contacts. Not their secret chats: those are never asked about. */
  private static boolean isStranger (Tdlib tdlib, TdApi.Chat chat) {
    if (!(chat.type instanceof TdApi.ChatTypePrivate) || tdlib.isSelfChat(chat.id) || tdlib.isServiceNotificationsChat(chat.id)) {
      return false;
    }
    final TdApi.User user = tdlib.chatUser(chat);
    return user != null && !user.isContact && !user.isSupport && user.type instanceof TdApi.UserTypeRegular;
  }

  private static boolean hasBar (TdApi.Chat chat) {
    return chat.actionBar instanceof TdApi.ChatActionBarReportAddBlock;
  }

  /** The chat waits in Requests. */
  public static boolean isRequest (Tdlib tdlib, @Nullable TdApi.Chat chat) {
    return chat != null && isOn() && Boolean.FALSE.equals(states(tdlib.id()).get(chat.id)) && isStranger(tdlib, chat);
  }

  public static boolean isRequest (Tdlib tdlib, long chatId) {
    return chatId != 0 && isOn() && isRequest(tdlib, tdlib.chat(chatId));
  }

  /** Somebody new, a moment before it is known whether their chat is a request: its first notification is held back until then. */
  public static boolean isUndecided (Tdlib tdlib, long chatId) {
    final TdApi.Chat chat = chatId != 0 && isOn() && !states(tdlib.id()).containsKey(chatId) && !foundOut.contains(key(tdlib.id(), chatId)) ? tdlib.chat(chatId) : null;
    return chat != null && isStranger(tdlib, chat) && (hasBar(chat) || (chat.actionBar == null && chat.lastReadInboxMessageId == 0 && chat.lastReadOutboxMessageId == 0));
  }

  private static final Set<String> foundOut = ConcurrentHashMap.newKeySet();

  /** What to run once it is decided about a chat. */
  private static final Map<String, Runnable> waitsForAnswer = new ConcurrentHashMap<>();

  /**
   * Asks Telegram about somebody new, once: with the profile comes the bar. {@code after} runs when it is decided; it
   * doesn't without a bar, which can also come after the answer (a profile you have seen before is only refreshed then).
   */
  public static void findOut (Tdlib tdlib, long chatId, Runnable after) {
    final String key = key(tdlib.id(), chatId);
    foundOut.add(key);
    waitsForAnswer.put(key, after);
    tdlib.send(new TdApi.GetUserFullInfo(ChatId.toUserId(chatId)), (info, error) -> {
      final TdApi.Chat chat = tdlib.chat(chatId);
      if (error != null || states(tdlib.id()).containsKey(chatId)) {
        answered(key);
      } else if (chat != null && hasBar(chat)) {
        decideNow(tdlib, chat);
      }
    });
  }

  private static void answered (String key) {
    final Runnable after = waitsForAnswer.remove(key);
    if (after != null) {
      after.run();
    }
  }

  /** Nobody waits for the answer any more. */
  public static void stopWaiting (Tdlib tdlib, long chatId) {
    waitsForAnswer.remove(key(tdlib.id(), chatId));
  }

  /** The chats that wait, as far as TDLib has them; the others are asked for and come with a notifyChanged. TDLib's thread. */
  static List<TdApi.Chat> waiting (Tdlib tdlib) {
    final List<TdApi.Chat> chats = new ArrayList<>();
    if (isOn()) {
      for (Map.Entry<Long, Boolean> entry : states(tdlib.id()).entrySet()) {
        if (!entry.getValue()) {
          final TdApi.Chat chat = tdlib.chat(entry.getKey());
          if (chat == null) {
            load(tdlib, entry.getKey());
          } else if (isRequest(tdlib, chat)) {
            chats.add(chat);
          }
        }
      }
    }
    return chats;
  }

  private static final Set<String> asked = ConcurrentHashMap.newKeySet();

  private static void load (Tdlib tdlib, long chatId) {
    if (asked.add(key(tdlib.id(), chatId))) {
      tdlib.send(new TdApi.GetChat(chatId), (chat, error) -> {
        asked.remove(key(tdlib.id(), chatId)); // without it the next look asks again
        if (error == null && tdlib.chat(chatId) != null) {
          changed(tdlib, chatId);
        }
      });
    }
  }

  // How it changes (TDLib's thread)

  private static void changed (Tdlib tdlib, long... chatIds) {
    XgramHiddenChats.notifyChanged(tdlib, chatIds);
    XgramUnreadTotals.onRequestsChanged(tdlib);
  }

  private static void takeIn (Tdlib tdlib, TdApi.Chat chat) {
    if (set(tdlib, chat.id, true)) {
      if (chat.lastMessage != null && chat.blockList == null && tdlib.isChatOpen(chat.id) && !com.fahadali.xgram.ghost.XgramGhost.dontReadMessages(tdlib, chat.id)) {
        com.fahadali.xgram.ghost.XgramGhost.readUpTo(tdlib, chat.lastMessage, chat.lastMessage.id); // you have it in front of you
      }
      changed(tdlib, chat.id);
      tdlib.xgramRefreshActionBar(chat); // without Accept
    }
  }

  private static void letWait (Tdlib tdlib, TdApi.Chat chat) {
    if (set(tdlib, chat.id, false)) {
      tdlib.notifications().xgramRemoveChatNotifications(chat.id);
      changed(tdlib, chat.id);
      tdlib.xgramRefreshActionBar(chat); // with Accept
    }
  }

  private static boolean isPutAway (TdApi.ChatPosition position) {
    return position.isPinned || (position.list instanceof TdApi.ChatListArchive && position.order != 0);
  }

  private static final Set<String> deciding = ConcurrentHashMap.newKeySet();

  /** Decides about a chat nothing is known of yet, once it is there with a message: TDLib tells about the chat first, then its message and place. */
  private static void decideIfNew (Tdlib tdlib, TdApi.Chat chat) {
    // While the old chats are looked through they come here all at once: there it is one after the other
    if (chat.lastMessage != null && !looking.containsKey(tdlib.id())) {
      decideNow(tdlib, chat);
    }
  }

  private static void decideNow (Tdlib tdlib, TdApi.Chat chat) {
    final String key = key(tdlib.id(), chat.id);
    if (hasBar(chat) && !states(tdlib.id()).containsKey(chat.id) && isStranger(tdlib, chat) && deciding.add(key)) {
      decide(tdlib, chat, false, isKnown -> {
        deciding.remove(key);
        answered(key);
      });
    }
  }

  /**
   * A chat with the bar: a request, unless you pinned or archived it or have written there. {@code isOneOfMany}: Telegram
   * is only asked about the last when they have read something. {@code after} gets false when asking again may help.
   */
  private static void decide (Tdlib tdlib, TdApi.Chat chat, boolean isOneOfMany, @Nullable RunnableBool after) {
    boolean isTakenIn = chat.lastMessage != null && chat.lastMessage.isOutgoing && !chat.lastMessage.isFromOffline;
    if (chat.positions != null) {
      for (TdApi.ChatPosition position : chat.positions) {
        isTakenIn |= isPutAway(position);
      }
    }
    if (isTakenIn || (isOneOfMany && chat.lastReadOutboxMessageId == 0)) {
      if (isTakenIn) {
        takeIn(tdlib, chat);
      } else {
        letWait(tdlib, chat);
      }
      if (after != null) {
        after.runWithBool(true);
      }
      return;
    }
    tdlib.send(new TdApi.SearchChatMessages(chat.id, null, null, new TdApi.MessageSenderUser(tdlib.myUserId()), 0, 0, 1, null), (found, error) -> {
      if (error == null && isOn() && !Boolean.TRUE.equals(states(tdlib.id()).get(chat.id))) {
        if (found.messages.length > 0) {
          takeIn(tdlib, chat);
        } else {
          letWait(tdlib, chat);
        }
      }
      if (after != null) {
        after.runWithBool(error == null || error.code == 400);
      }
    });
  }

  /** The chat came from TDLib. */
  public static void onChat (Tdlib tdlib, TdApi.Chat chat) {
    if (isOn() && isStranger(tdlib, chat)) {
      final Boolean state = states(tdlib.id()).get(chat.id);
      if (state == null) {
        decideIfNew(tdlib, chat);
      } else if (!state && !hasBar(chat) && chat.blockList == null) {
        takeIn(tdlib, chat); // accepted somewhere else in the meantime
      }
    }
  }

  /** The chat's bar changed ({@code old} is the one before). It also goes when you block them: that isn't taking them in. */
  public static void onActionBarChanged (Tdlib tdlib, TdApi.Chat chat, @Nullable TdApi.ChatActionBar old) {
    if (!isOn() || !(chat.type instanceof TdApi.ChatTypePrivate)) {
      return;
    }
    final Boolean state = states(tdlib.id()).get(chat.id);
    if (hasBar(chat)) {
      decideIfNew(tdlib, chat);
    } else if (old instanceof TdApi.ChatActionBarReportAddBlock && chat.blockList == null && !Boolean.TRUE.equals(state)) {
      takeIn(tdlib, chat);
    }
  }

  /** You wrote there, here or on another device (not a greeting or away message sent for you). */
  public static void onOutgoing (Tdlib tdlib, TdApi.Message message) {
    if (!isOn() || message.isFromOffline || !ChatId.isPrivate(message.chatId) || Boolean.TRUE.equals(states(tdlib.id()).get(message.chatId))) {
      return;
    }
    final TdApi.Chat chat = tdlib.chat(message.chatId);
    if (chat != null && isStranger(tdlib, chat) && (hasBar(chat) || chat.lastReadOutboxMessageId == 0 || states(tdlib.id()).containsKey(chat.id))) {
      takeIn(tdlib, chat);
    }
  }

  /** The chat's place in the lists or its last message is known, or changed. */
  public static void onPositions (Tdlib tdlib, long chatId, TdApi.ChatPosition... positions) {
    final Boolean state = isOn() ? states(tdlib.id()).get(chatId) : Boolean.TRUE;
    final TdApi.Chat chat = state == null || !state ? tdlib.chat(chatId) : null;
    if (chat == null || positions == null || !isStranger(tdlib, chat)) {
      return;
    }
    if (state == null) {
      decideIfNew(tdlib, chat);
      return;
    }
    boolean isTakenIn = chat.lastMessage != null && chat.lastMessage.isOutgoing && !chat.lastMessage.isFromOffline; // from another device, while this one was away
    for (TdApi.ChatPosition position : positions) {
      isTakenIn |= isPutAway(position);
    }
    if (isTakenIn) {
      takeIn(tdlib, chat);
    }
  }

  // The switch

  private static final Map<Integer, Look> looking = new ConcurrentHashMap<>();
  private static final String JOB = "xgram_requests";

  /** Once after the switch went on: the chats that are there already, all of them, so that none is hidden without a row. */
  private static void lookThrough (Tdlib tdlib) {
    if (isOn() && !Settings.instance().getBoolean(key(tdlib.id(), DONE), false)) {
      final Look look = new Look(tdlib);
      if (looking.putIfAbsent(tdlib.id(), look) == null) {
        look.start();
      }
    }
  }

  private static final class Look {
    private final Tdlib tdlib;
    private final ArrayDeque<TdApi.Chat> chats = new ArrayDeque<>();
    private final Set<Long> seen = new HashSet<>();
    private boolean allKnown = true;

    Look (Tdlib tdlib) {
      this.tdlib = tdlib;
    }

    void start () {
      tdlib.xgramIncrementJobReferenceCount(JOB); // TDLib stays awake until the end
      // Both call back after every part, with true at the end or when it goes no further
      tdlib.getAllChats(ChatPosition.CHAT_LIST_ARCHIVE, chat -> { }, isArchiveOver -> {
        if (isArchiveOver) {
          tdlib.getAllChats(ChatPosition.CHAT_LIST_MAIN, chat -> { }, isMainOver -> {
            if (isMainOver) {
              next();
            }
          }, false);
        }
      }, false);
    }

    /** Also those that came meanwhile. */
    private boolean findMore () {
      for (TdApi.ChatList chatList : new TdApi.ChatList[] {ChatPosition.CHAT_LIST_ARCHIVE, ChatPosition.CHAT_LIST_MAIN}) {
        tdlib.chatList(chatList).getChats(chat -> isStranger(tdlib, chat) && !Boolean.TRUE.equals(states(tdlib.id()).get(chat.id)) && seen.add(chat.id), entries -> {
          for (TdlibChatList.Entry entry : entries) {
            chats.add(entry.chat);
          }
        });
      }
      return !chats.isEmpty();
    }

    /** TDLib's thread. */
    private void next () {
      while (isOn() && looking.get(tdlib.id()) == this && (!chats.isEmpty() || findMore())) {
        final TdApi.Chat chat = chats.poll();
        if (hasBar(chat)) {
          // one after the other: each may ask Telegram
          decide(tdlib, chat, true, isKnown -> {
            allKnown &= isKnown;
            tdlib.postOnTdlibThread(this::next);
          });
          return;
        } else if (chat.blockList == null && Boolean.FALSE.equals(states(tdlib.id()).get(chat.id))) {
          takeIn(tdlib, chat);
        }
      }
      // offline the lists end early: then it is looked through again the next time
      if (looking.remove(tdlib.id(), this) && isOn() && allKnown && tdlib.chatList(ChatPosition.CHAT_LIST_ARCHIVE).isEndReached() && tdlib.chatList(ChatPosition.CHAT_LIST_MAIN).isEndReached()) {
        Settings.instance().putBoolean(key(tdlib.id(), DONE), true);
      }
      tdlib.xgramDecrementJobReferenceCount(JOB);
    }
  }

  /** The switch was turned: the chats that wait leave the lists or come back, in every account. */
  public static void onSwitched () {
    final boolean isOn = isOn();
    for (TdlibAccount account : TdlibManager.instance()) {
      if (!isOn) {
        Settings.instance().remove(key(account.id, DONE)); // it is looked at again next time
      }
      final Tdlib tdlib = account.activeTdlib();
      if (tdlib != null) {
        tdlib.runOnTdlibThread(() -> onSwitched(tdlib, isOn));
      }
    }
  }

  private static void onSwitched (Tdlib tdlib, boolean isOn) {
    final List<Long> ids = new ArrayList<>();
    for (Map.Entry<Long, Boolean> entry : states(tdlib.id()).entrySet()) {
      if (!entry.getValue()) {
        ids.add(entry.getKey());
      }
    }
    if (!ids.isEmpty()) {
      final long[] chatIds = new long[ids.size()];
      for (int i = 0; i < chatIds.length; i++) {
        chatIds[i] = ids.get(i);
        if (isOn) {
          tdlib.notifications().xgramRemoveChatNotifications(chatIds[i]);
        }
      }
      changed(tdlib, chatIds);
    }
    lookThrough(tdlib);
  }

  /** "Accept": the bar goes on Telegram's side, and the chat moves to the others. The other person isn't told. */
  public static void accept (Tdlib tdlib, long chatId) {
    tdlib.send(new TdApi.RemoveChatActionBar(chatId), (ok, error) -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      final TdApi.Chat chat = tdlib.chat(chatId);
      if (chat != null) {
        takeIn(tdlib, chat);
      }
      UI.showToast(R.string.XgramRequestAccepted, Toast.LENGTH_SHORT);
    });
  }

  /** The Requests page. */
  public static void open (ViewController<?> context) {
    final ChatsController c = new ChatsController(context.context(), context.tdlib());
    c.setArguments(new ChatsController.Arguments(new Filter(context.tdlib())));
    context.context().navigation().navigateTo(c); // the app's: a chat list on the main screen has none of its own
  }

  // The row at the top of the chats

  /** Keeps what the row shows while a chat list is there. */
  public static final class Watcher implements ChatListListener, XgramHiddenChats.Listener, XgramSettings.Listener {
    private final Tdlib tdlib;
    private final TdlibChatList list;
    private final RunnableData<XgramLater.RowState> after;
    private final Set<Long> shown = new HashSet<>();
    private XgramLater.RowState state;

    /** {@code after}, on TDLib's thread: the row's new look, null without requests. */
    public Watcher (Tdlib tdlib, RunnableData<XgramLater.RowState> after) {
      this.tdlib = tdlib;
      this.list = tdlib.chatList(ChatPosition.CHAT_LIST_MAIN);
      this.after = after;
    }

    public void start () {
      list.subscribeToUpdates(this);
      XgramHiddenChats.addListener(this);
      XgramSettings.instance().addListener(this);
      prepare();
      refresh();
    }

    public void stop () {
      list.unsubscribeFromUpdates(this);
      XgramHiddenChats.removeListener(this);
      XgramSettings.instance().removeListener(this);
    }

    private void prepare () {
      if (isOn()) {
        list.loadAtLeast(null, 20, null); // without All chats on the screen nobody else does, and a new chat isn't heard of
        lookThrough(tdlib);
      }
    }

    /** Any thread. */
    public void refresh () {
      tdlib.runOnTdlibThread(this::refreshNow);
    }

    private void refreshNow () {
      final List<TdApi.Chat> chats = new ArrayList<>();
      for (TdApi.Chat chat : waiting(tdlib)) {
        if (isListed(chat) && !XgramHiddenChats.isHidden(tdlib, chat.id) && !XgramUndoDelete.isHidden(tdlib, chat.id) && !XgramLater.isChatHidden(tdlib, chat)) {
          chats.add(chat);
        }
      }
      chats.sort((a, b) -> Integer.compare(b.lastMessage != null ? b.lastMessage.date : 0, a.lastMessage != null ? a.lastMessage.date : 0));
      show(chats);
    }

    /** Not one you deleted; a cleared one stays, as in a chat list. */
    private static boolean isListed (TdApi.Chat chat) {
      if (chat.lastMessage != null) {
        return true;
      }
      if (chat.positions != null) {
        for (TdApi.ChatPosition position : chat.positions) {
          if (position.order != 0) {
            return true;
          }
        }
      }
      return false;
    }

    private void show (List<TdApi.Chat> chats) {
      shown.clear();
      final long[] chatIds = new long[chats.size()];
      final StringBuilder titles = new StringBuilder();
      boolean isUnread = false;
      for (int i = 0; i < chatIds.length; i++) {
        final TdApi.Chat chat = chats.get(i);
        chatIds[i] = chat.id;
        shown.add(chat.id);
        isUnread |= chat.unreadCount > 0 || chat.isMarkedAsUnread;
        if (i < 2) {
          titles.append(i > 0 ? ", " : "").append(tdlib.chatTitle(chat));
        }
      }
      if (chatIds.length > 2) {
        titles.append(" +").append(chatIds.length - 2);
      }
      final XgramLater.RowState now = chatIds.length > 0 ? new XgramLater.RowState(chatIds.length, isUnread, titles.toString(), 0, chatIds) : null;
      if (now != null ? !now.equals(state) : state != null) {
        state = now;
        after.runWithData(now);
      }
    }

    private void check (TdApi.Chat chat) {
      if (shown.contains(chat.id) || isRequest(tdlib, chat)) {
        refresh();
      }
    }

    @Override
    public void onChatChanged (TdlibChatList chatList, TdApi.Chat chat, int index, Tdlib.ChatChange changeInfo) {
      check(chat);
    }

    @Override
    public void onChatAdded (TdlibChatList chatList, TdApi.Chat chat, int atIndex, Tdlib.ChatChange changeInfo) {
      check(chat);
    }

    @Override
    public void onChatRemoved (TdlibChatList chatList, TdApi.Chat chat, int fromIndex, Tdlib.ChatChange changeInfo) {
      check(chat);
    }

    @Override
    public void onChatMoved (TdlibChatList chatList, TdApi.Chat chat, int fromIndex, int toIndex, Tdlib.ChatChange changeInfo) {
      check(chat);
    }

    @Override
    public void onChatListItemChanged (TdlibChatList chatList, TdApi.Chat chat, @ItemChangeType int changeType) {
      check(chat);
    }

    @Override
    public void onHiddenChatsChanged (int accountId, long[] chatIds) {
      if (accountId == tdlib.id()) {
        refresh();
      }
    }

    @Override
    public void onXgramSettingChanged (String key) {
      if (XgramSettings.KEY_MESSAGE_REQUESTS.equals(key)) {
        prepare();
        refresh();
      }
    }
  }
}
