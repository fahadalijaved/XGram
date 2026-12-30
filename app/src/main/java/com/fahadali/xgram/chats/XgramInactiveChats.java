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

import android.content.Context;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramR6B5Pages;
import com.fahadali.xgram.compose.XgramComposeController;
import com.fahadali.xgram.compose.XgramPage;
import com.fahadali.xgram.history.XgramDeleted;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibChatList;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.ChatId;
import tgx.td.ChatPosition;

/**
 * Chat list › Inactive chats: the groups and channels nobody has written in for a month or longer, the longest silent first, to
 * leave many of them at once. Never the user's own, and never a person's chat. Joining one too many offers it ({@link #offer}).
 * Expressive: compose/pages/InactiveChatsPage.kt, classic: {@link XgramInactiveChatsController}.
 */
public final class XgramInactiveChats {
  private XgramInactiveChats () { }

  private static final int DAY = 24 * 60 * 60, MONTH = 31 * DAY;
  private static final String JOB = "xgram_inactive_chats";
  private static final TdApi.ChatList[] SOURCES = {ChatPosition.CHAT_LIST_MAIN, ChatPosition.CHAT_LIST_ARCHIVE};

  public static ViewController<?> page (Context context, Tdlib tdlib) {
    return XgramExpressive.isEnabled() ? XgramComposeController.create(context, tdlib, XgramPage.INACTIVE_CHATS) : new XgramInactiveChatsController(context, tdlib);
  }

  // The list

  /** A group or channel of the list, with the time of its newest message. */
  public static final class Item {
    public final long chatId;
    public final int date;
    public final boolean isChannel;
    /** The header it stands under. */
    public final @StringRes int age;

    Item (long chatId, int date, boolean isChannel, int now) {
      this.chatId = chatId;
      this.date = date;
      this.isChannel = isChannel;
      final int days = (now - date) / DAY;
      this.age = days > 365 ? R.string.XgramInactiveYear : days > 183 ? R.string.XgramInactiveHalf : days > 92 ? R.string.XgramInactiveQuarter : R.string.XgramInactiveMonth;
    }

    /** "Channel · Last message: 3 Mar 2024". */
    public String detail () {
      return Lang.getString(isChannel ? R.string.Channel : R.string.Group) + " · " + Lang.getString(R.string.XgramInactiveLast, XgramR6B5Pages.shortDate(date));
    }

    /** By its name, or one of its usernames typed with the @ or without. */
    public boolean matches (Tdlib tdlib, String words) {
      if (words.isEmpty()) {
        return true;
      }
      final String title = tdlib.chatTitle(chatId);
      if (title != null && StringUtils.containsIgnoreCase(title, words)) {
        return true;
      }
      final String username = tdlib.chatUsername(chatId);
      return !StringUtils.isEmpty(username) && StringUtils.containsIgnoreCase(username, words.startsWith("@") ? words.substring(1) : words);
    }
  }

  /** All of them, archived ones too, the longest silent first; {@code after} on the main thread. Telegram sends the whole chat list first. */
  public static void load (Tdlib tdlib, RunnableData<List<Item>> after) {
    load(tdlib, 0, new ArrayList<>(), new HashSet<>(), after);
  }

  private static void load (Tdlib tdlib, int source, List<Item> found, Set<Long> foundIds, RunnableData<List<Item>> after) {
    if (source == SOURCES.length) {
      found.sort((a, b) -> a.date != b.date ? Integer.compare(a.date, b.date) : Long.compare(a.chatId, b.chatId));
      tdlib.ui().post(() -> {
        found.removeIf(item -> !isInactive(tdlib, tdlib.chat(item.chatId), now(tdlib))); // left or written in while this was read
        after.runWithData(found);
      });
      return;
    }
    final TdlibChatList list = tdlib.chatList(SOURCES[source]);
    list.loadAll(chat -> { }, isFinished -> {
      if (isFinished) {
        list.getChats(null, entries -> {
          final int now = now(tdlib);
          for (TdlibChatList.Entry entry : entries) {
            if (isInactive(tdlib, entry.chat, now) && foundIds.add(entry.chat.id)) {
              found.add(new Item(entry.chat.id, dateOf(entry.chat), tdlib.isChannel(entry.chat.id), now));
            }
          }
          load(tdlib, source + 1, found, foundIds, after);
        });
      }
    });
  }

  private static int now (Tdlib tdlib) {
    return (int) (tdlib.currentTimeMillis() / 1000L);
  }

  /** It is in the list: silent for a month, and one the user can leave. Asked again right before leaving. */
  private static boolean isInactive (Tdlib tdlib, @Nullable TdApi.Chat chat, int now) {
    // With messages that delete themselves, the newest one left says nothing about when somebody last wrote
    if (chat == null || chat.messageAutoDeleteTime > 0 || !canLeave(tdlib, chat)) {
      return false;
    }
    final int date = dateOf(chat);
    return date != 0 && now - date >= MONTH;
  }

  /** When something last happened in it, or 0 while that isn't known: such a chat isn't called inactive. */
  private static int dateOf (TdApi.Chat chat) {
    if (chat.lastMessage != null) {
      return chat.lastMessage.date;
    }
    if (chat.positions != null) {
      for (TdApi.ChatPosition position : chat.positions) {
        if (!position.isPinned && position.order > 0) {
          return (int) (position.order >>> 32); // TDLib puts the date there
        }
      }
    }
    return 0;
  }

  /** A group or channel the user is in and doesn't own. Hidden chats stay hidden. */
  private static boolean canLeave (Tdlib tdlib, TdApi.Chat chat) {
    if (!(chat.type instanceof TdApi.ChatTypeBasicGroup || chat.type instanceof TdApi.ChatTypeSupergroup) || tdlib.isDirectMessagesChat(chat.id)) {
      return false;
    }
    final TdApi.ChatMemberStatus status = tdlib.chatStatus(chat.id);
    return status != null && !(status instanceof TdApi.ChatMemberStatusCreator) && TD.isMember(status, false) && !XgramHiddenChats.isHidden(tdlib, chat.id);
  }

  // Leaving

  public interface Listener {
    /** {@code goneChatId} was left or doesn't belong in the list any more; 0: leaving started, stops or ended. On the main thread. */
    void onLeavingChanged (Tdlib tdlib, long goneChatId);
  }

  /** Chats being left, one after another: it goes on when the page is closed. */
  public static final class Leaving {
    private final List<Long> chatIds;
    private int index, left, failed;
    private boolean isStopped, mustWait;

    Leaving (List<Long> chatIds) {
      this.chatIds = chatIds;
    }

    /** Stop was pressed: the one on its way is the last. */
    public boolean isStopping () {
      return isStopped;
    }

    /** "Leaving: 3 of 12". */
    public String text () {
      return Lang.getString(R.string.XgramInactiveLeaving, Strings.buildCounter(Math.min(index + 1, chatIds.size())), Strings.buildCounter(chatIds.size()));
    }
  }

  // Both on the main thread only
  private static final Map<Integer, Leaving> leaving = new HashMap<>();
  private static final List<Listener> listeners = new ArrayList<>();

  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  @Nullable
  public static Leaving leaving (Tdlib tdlib) {
    return leaving.get(tdlib.id());
  }

  /** The question's headline. */
  public static String questionTitle (Tdlib tdlib, List<Long> chatIds) {
    return Lang.getString(chatIds.size() != 1 ? R.string.XgramInactiveLeaveTitle : tdlib.isChannel(chatIds.get(0)) ? R.string.XgramConfirmLeaveChannel : R.string.XgramConfirmLeaveGroup);
  }

  /** What it says: how many, and what can't be taken back. One chat: its name, and Telegram X's own words. */
  public static String question (Tdlib tdlib, List<Long> chatIds) {
    if (chatIds.size() == 1) {
      final long chatId = chatIds.get(0);
      final boolean isChannel = tdlib.isChannel(chatId);
      final boolean isPublic = !StringUtils.isEmpty(tdlib.chatUsername(chatId));
      final int hint;
      if (tdlib.chatStatus(chatId) instanceof TdApi.ChatMemberStatusAdministrator) {
        hint = isPublic ? R.string.LeaveChatAdminHint : isChannel ? R.string.LeaveAdminNoReturnHintChannel : R.string.LeaveAdminNoReturnHintGroup;
      } else if (isPublic) {
        hint = isChannel ? R.string.LeaveReturnPublicLinkHintChannel : R.string.LeaveReturnPublicLinkHintGroup;
      } else {
        hint = isChannel ? R.string.LeaveNoReturnHintChannel : R.string.LeaveNoReturnHintGroup;
      }
      return tdlib.chatTitle(chatId) + "\n\n" + Lang.getString(hint);
    }
    int privateCount = 0, adminCount = 0;
    for (long chatId : chatIds) {
      if (StringUtils.isEmpty(tdlib.chatUsername(chatId))) {
        privateCount++;
      }
      if (tdlib.chatStatus(chatId) instanceof TdApi.ChatMemberStatusAdministrator) {
        adminCount++;
      }
    }
    final StringBuilder b = new StringBuilder(Lang.getString(R.string.XgramInactiveLeaveText, Strings.buildCounter(chatIds.size())));
    if (privateCount > 0) {
      b.append("\n\n").append(Lang.getString(R.string.XgramInactiveLeavePrivate, Strings.buildCounter(privateCount)));
    }
    if (adminCount > 0) {
      b.append("\n\n").append(Lang.getString(R.string.XgramInactiveLeaveAdmin, Strings.buildCounter(adminCount)));
    }
    return b.toString();
  }

  /** Leaves them, once the user said yes to {@link #question}. */
  public static void leave (Tdlib tdlib, List<Long> chatIds) {
    if (chatIds.isEmpty() || leaving.containsKey(tdlib.id())) {
      return;
    }
    if (tdlib.context().watchDog().isOffline()) {
      UI.showNetworkPrompt();
      return;
    }
    final Leaving job = new Leaving(new ArrayList<>(chatIds));
    leaving.put(tdlib.id(), job);
    tdlib.xgramIncrementJobReferenceCount(JOB); // TDLib stays awake until the last one is left
    notifyListeners(tdlib, 0);
    leaveNext(tdlib, job);
  }

  /** The one on its way is still left, the others stay. */
  public static void stop (Tdlib tdlib) {
    final Leaving job = leaving.get(tdlib.id());
    if (job != null && !job.isStopped) {
      job.isStopped = true;
      notifyListeners(tdlib, 0);
    }
  }

  private static void leaveNext (Tdlib tdlib, Leaving job) {
    // Somebody wrote in it, or it was left on another device: it stays as it is and goes off the list
    while (!job.isStopped && job.index < job.chatIds.size() && !isInactive(tdlib, tdlib.chat(job.chatIds.get(job.index)), now(tdlib))) {
      notifyListeners(tdlib, job.chatIds.get(job.index++));
    }
    if (job.isStopped || job.index >= job.chatIds.size()) {
      leaving.remove(tdlib.id());
      tdlib.xgramDecrementJobReferenceCount(JOB);
      notifyListeners(tdlib, 0);
      showResult(job);
      return;
    }
    final long chatId = job.chatIds.get(job.index);
    tdlib.send(new TdApi.LeaveChat(chatId), (ok, error) -> {
      if (error == null && ChatId.isBasicGroup(chatId)) {
        // Supergroups and channels leave the chat list by themselves
        XgramDeleted.noteSelfClearedChat(tdlib, chatId);
        tdlib.send(new TdApi.DeleteChatHistory(chatId, true, false), tdlib.typedOkHandler());
      }
      UI.post(() -> {
        if (error == null) {
          job.left++;
        } else {
          Log.e("Can't leave chatId:%d: %s", chatId, TD.toErrorString(error));
          if (error.code == 429) {
            job.mustWait = job.isStopped = true;
          } else if (error.code == 401 || error.code == 500) {
            job.isStopped = true; // logged out, or TDLib closed
          } else {
            job.failed++;
          }
        }
        job.index++;
        notifyListeners(tdlib, error == null ? chatId : 0);
        leaveNext(tdlib, job);
      });
    });
  }

  private static void showResult (Leaving job) {
    final StringBuilder b = new StringBuilder();
    if (job.left > 0) {
      b.append(Lang.getString(R.string.XgramInactiveLeft, Strings.buildCounter(job.left)));
    }
    if (job.failed > 0) {
      b.append(b.length() > 0 ? "\n" : "").append(Lang.getString(R.string.XgramInactiveFailed, Strings.buildCounter(job.failed)));
    }
    if (job.mustWait) {
      b.append(b.length() > 0 ? "\n" : "").append(Lang.getString(R.string.XgramInactiveWait));
    }
    if (b.length() > 0) {
      UI.showToast(b, job.failed > 0 || job.mustWait ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
    }
  }

  private static void notifyListeners (Tdlib tdlib, long goneChatId) {
    for (Listener listener : new ArrayList<>(listeners)) {
      listener.onLeavingChanged(tdlib, goneChatId);
    }
  }

  // Too many groups and channels

  /**
   * Joining or creating one failed because the account is in as many as Telegram allows: the way to this list. False: another
   * error. {@code account}: whose error it is, null when the caller doesn't know.
   */
  public static boolean offer (@Nullable Tdlib account, @Nullable TdApi.Object error) {
    if (!(error instanceof TdApi.Error) || !"CHANNELS_TOO_MUCH".equals(((TdApi.Error) error).message)) {
      return false;
    }
    UI.post(() -> {
      final ViewController<?> c = UI.getCurrentStackItem();
      if (c == null || c.isDestroyed() || c.tdlib() == null || (account != null && account != c.tdlib()) || c instanceof XgramInactiveChatsController) {
        UI.showToast(R.string.error_CHANNELS_TOO_MUCH, Toast.LENGTH_LONG);
        return;
      }
      show(c);
    });
    return true;
  }

  private static void show (@NonNull ViewController<?> c) {
    c.xgramShowConfirm(Lang.getString(R.string.XgramInactiveTooManyText), Lang.getString(R.string.XgramInactiveTooMany), null,
      new int[] {R.id.btn_xgramInactive, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramInactiveShow), Lang.getString(R.string.Cancel)},
      new int[] {ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_history_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_xgramInactive) {
          c.navigateTo(page(c.context(), c.tdlib()));
        }
        return true;
      });
  }
}
