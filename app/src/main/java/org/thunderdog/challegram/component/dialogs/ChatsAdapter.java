/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 26/04/2015 at 12:55
 */
package org.thunderdog.challegram.component.dialogs;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGChat;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.ui.ChatsController;
import org.thunderdog.challegram.v.ChatsRecyclerView;
import org.thunderdog.challegram.widget.SuggestedChatsView;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

import me.vkryl.core.ArrayUtils;
import tgx.td.ChatPosition;

public class ChatsAdapter extends RecyclerView.Adapter<ChatsViewHolder> {

  private static final int ARCHIVE_INDEX = 0;

  private final ChatsController context;

  private final ArrayList<TGChat> chats;
  private int totalRes = R.string.xChats;

  private final LinearLayoutManager layoutManager;

  public ChatsAdapter (ChatsController context, LinearLayoutManager layoutManager) {
    this.context = context;
    this.layoutManager = layoutManager;
    this.chats = new ArrayList<>();
  }

  public void checkChatListMode () {
    for (TGChat chat : chats) {
      chat.checkChatListMode();
    }
  }

  /** XGram: the chat list view finished changing (XgramChatListMode): the rows let go of their old lines. */
  public void xgramEndModeTransition () {
    for (TGChat chat : chats) {
      chat.xgramEndModeTransition();
    }
  }

  public ArrayList<TGChat> getChats () {
    return chats;
  }

  public void setTotalRes (@StringRes int totalRes) {
    this.totalRes = totalRes;
  }

  @NonNull
  @Override
  public ChatsViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
    return ChatsViewHolder.create(context.context(), context.tdlib(), viewType, context.isInForceTouchMode() ? null : context, context, context);
  }

  private long[] suggestedChatIds = ArrayUtils.EMPTY_LONGS;

  public void setSuggestedChatIds (long[] chatIds) {
    chatIds = chatIds != null ? chatIds : ArrayUtils.EMPTY_LONGS;
    boolean had = hasSuggestedChats();
    boolean changed = !Arrays.equals(suggestedChatIds, chatIds);
    this.suggestedChatIds = chatIds;
    xgramNotifySuggestion(had, changed);
  }

  private void xgramNotifySuggestion (boolean had, boolean changed) {
    boolean has = hasSuggestedChats();
    if (!had && has) {
      notifyItemInserted(0);
    } else if (had && !has) {
      notifyItemRemoved(0);
    } else if (has && changed) {
      notifyItemChanged(0);
    }
  }

  // XGram: contacts' birthdays (Telegram's close birthdays), on the card the folder's new chats use when it has none

  private long[] xgramBirthdayChatIds = ArrayUtils.EMPTY_LONGS;
  private String xgramBirthdayText, xgramBirthdayTitle, xgramBirthdaySubtitle;

  /** {@code text}: the classic design's one line; {@code title} and {@code subtitle}: the two lines with Expressive design. */
  public void xgramSetBirthdays (long[] chatIds, @Nullable String text, @Nullable String title, @Nullable String subtitle) {
    chatIds = chatIds != null ? chatIds : ArrayUtils.EMPTY_LONGS;
    boolean had = hasSuggestedChats();
    boolean changed = !Arrays.equals(xgramBirthdayChatIds, chatIds) || !me.vkryl.core.StringUtils.equalsOrBothEmpty(xgramBirthdayText, text) || !me.vkryl.core.StringUtils.equalsOrBothEmpty(xgramBirthdaySubtitle, subtitle);
    this.xgramBirthdayChatIds = chatIds;
    this.xgramBirthdayText = text;
    this.xgramBirthdayTitle = title;
    this.xgramBirthdaySubtitle = subtitle;
    xgramNotifySuggestion(had, changed && suggestedChatIds.length == 0);
  }

  public boolean xgramShowsBirthdays () {
    return suggestedChatIds.length == 0 && xgramBirthdayChatIds.length > 0;
  }

  public long[] getSuggestedChatIds () {
    return suggestedChatIds;
  }

  private boolean needArchive, hasArchive;

  public void setNeedArchive (boolean needArchive) {
    if (this.needArchive != needArchive) {
      this.needArchive = needArchive;
      checkArchive();
    }
  }

  public boolean hasArchive () {
    return hasArchive;
  }

  public void checkArchive () {
    boolean hasArchive = this.needArchive && context.isInitialLoadFinished() && (chats.size() - (this.hasArchive ? 1 : 0)) > 0;
    if (this.hasArchive != hasArchive) {
      this.hasArchive = hasArchive;
      if (hasArchive) {
        chats.add(ARCHIVE_INDEX, newArchive());
        notifyChatAppeared(-1, getItemPositionByChatIndex(ARCHIVE_INDEX));
        xgramRebindSnoozedRow(); // XGram Later: its divider under the archive
      } else {
        chats.remove(ARCHIVE_INDEX);
        if (xgramShowsSnoozedRow() && chats.isEmpty()) {
          notifyDataSetChanged(); // XGram Later: the info row went too, the Snoozed row stays
        } else if (chats.isEmpty()) {
          xgramNotifyLastChatRemoved();
        } else {
          notifyItemRemoved(hasSuggestedChats() ? 1 : 0); // XGram Later: where the archive was (the Snoozed row may follow it)
          xgramRebindSnoozedRow(); // XGram Later: no divider without the archive above it
        }
      }
      invalidateAttachedItemDecorations();
    }
  }

  private TGChat newArchive () {
    return new TGChat(context, context.tdlib().chatList(ChatPosition.CHAT_LIST_ARCHIVE), true);
  }

  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    ArchiveUpdate.ALL,
    ArchiveUpdate.COUNTER,
    ArchiveUpdate.MESSAGE
  })
  public @interface ArchiveUpdate {
    int
      NONE = 0,
      ALL = 1,
      COUNTER = 1 << 1,
      MESSAGE = 1 << 2;
  }

  public int updateArchive (int reason) {
    if (this.hasArchive) {
      TGChat chat = getChatAt(ARCHIVE_INDEX);
      if (chat != null && chat.isArchive()) {
        switch (reason) {
          case ArchiveUpdate.COUNTER:
            chat.onArchiveCounterChanged();
            break;
          case ArchiveUpdate.MESSAGE:
            chat.onArchiveMessageChanged();
            break;
          case ArchiveUpdate.ALL:
          default:
            chat.onArchiveChanged();
            break;
        }
        return getItemPositionByChatIndex(ARCHIVE_INDEX);
      }
    }
    return -1;
  }

  @Override
  public void onViewRecycled (ChatsViewHolder holder) {
    if (holder.getItemViewType() == VIEW_TYPE_CHAT) {
      ((ChatView) holder.itemView).setChat(null);
    } else if (holder.getItemViewType() == VIEW_TYPE_SUGGESTED_CHATS) {
      ((SuggestedChatsView) holder.itemView).setChatIds(ArrayUtils.EMPTY_LONGS, false);
    } else if (holder.getItemViewType() == VIEW_TYPE_XGRAM_SNOOZED) {
      ((com.fahadali.xgram.later.XgramChatRows) holder.itemView).clear();
    }
  }

  @Override
  public void onBindViewHolder (@NonNull ChatsViewHolder holder, int position) {
    int viewType = getItemViewType(position);
    switch (viewType) {
      case VIEW_TYPE_CHAT: {
        TGChat currentChat = getChatByItemPosition(position);
        TGChat nextChat = getChatByItemPosition(position + 1);
        holder.setChat(currentChat, false, nextChat != null && currentChat.isPinnedOrSpecial() && !nextChat.isPinnedOrSpecial(), context.isChatSelected(currentChat));
        // XGram: the hidden archive's pull, drawn over the archive's row
        ((ChatView) holder.itemView).xgramSetArchivePull(currentChat != null && currentChat.isArchive() ? context.xgramArchivePull() : null);
        break;
      }
      case VIEW_TYPE_INFO: {
        if (!context.isEndReached()) {
          holder.setInfo(null);
        } else if (chats.size() == 0) {
          holder.setEmpty(R.string.NoChats);
        } else {
          holder.setInfo(Lang.pluralBold(totalRes != 0 ? totalRes : R.string.xChats, hasArchive ? chats.size() - 1 : chats.size()));
        }
        break;
      }
      case VIEW_TYPE_EMPTY: {
        if (holder.itemView instanceof com.fahadali.xgram.appearance.XgramListStateView) {
          // XGram M3E: blank until the end is reached (ChatsController shows the loading indicator), then the chats glyph
          // on a soft burst and "You have no chats"
          com.fahadali.xgram.appearance.XgramListStateView stateView = (com.fahadali.xgram.appearance.XgramListStateView) holder.itemView;
          if (context.isEndReached()) {
            com.fahadali.xgram.appearance.XgramR5Lists.bindEmpty(stateView, R.drawable.baseline_forum_96, Lang.getString(R.string.NoChats)); // as JoinedUsersView
          } else {
            stateView.setNone();
          }
          break;
        }
        ((TextView) holder.itemView).setText(context.isEndReached() ? Lang.getString(R.string.NoChats) : "");
        break;
      }
      case VIEW_TYPE_SUGGESTED_CHATS: {
        if (xgramShowsBirthdays()) {
          holder.xgramSetBirthdays(xgramBirthdayChatIds, xgramBirthdayText, xgramBirthdayTitle, xgramBirthdaySubtitle);
        } else {
          holder.setChatIds(suggestedChatIds);
        }
        break;
      }
      case VIEW_TYPE_XGRAM_SNOOZED: {
        // XGram Later: in the archive's group, unless it is pulled up out of sight, waiting above the top or being pulled
        ((com.fahadali.xgram.later.XgramChatRows) holder.itemView).setStates(xgramRequests, xgramSnoozed, hasArchive && !context.xgramArchiveCollapsed() && !context.xgramArchiveHiddenNow());
        break;
      }
    }
  }

  @Override
  public void onViewAttachedToWindow (ChatsViewHolder holder) {
    final int viewType = holder.getItemViewType();
    switch (viewType) {
      case VIEW_TYPE_CHAT: {
        ((ChatView) holder.itemView).attach();
        break;
      }
      case VIEW_TYPE_INFO: {
        break;
      }
      case VIEW_TYPE_SUGGESTED_CHATS: {
        ((SuggestedChatsView) holder.itemView).attach();
        break;
      }
    }
  }

  @Override
  public void onViewDetachedFromWindow (ChatsViewHolder holder) {
    final int viewType = holder.getItemViewType();
    switch (viewType) {
      case VIEW_TYPE_CHAT: {
        ((ChatView) holder.itemView).detach();
        break;
      }
      case VIEW_TYPE_INFO: {
        break;
      }
      case VIEW_TYPE_SUGGESTED_CHATS: {
        ((SuggestedChatsView) holder.itemView).detach();
        break;
      }
    }
  }

  @Override
  public int getItemCount () {
    return com.fahadali.xgram.later.XgramLaterUi.itemCount(hasSuggestedChats() ? 1 : 0, xgramShowsSnoozedRow() ? 1 : 0, chats.size()); // XGram Later: the Snoozed row
  }

  public int getChatCount () {
    return chats.size();
  }

  public boolean hasChats () {
    return !chats.isEmpty();
  }

  public boolean hasSuggestedChats () {
    return suggestedChatIds.length > 0 || xgramBirthdayChatIds.length > 0;
  }

  @IntDef({VIEW_TYPE_CHAT, VIEW_TYPE_INFO, VIEW_TYPE_EMPTY, VIEW_TYPE_SUGGESTED_CHATS, VIEW_TYPE_XGRAM_SNOOZED})
  public @interface ViewType {
  }

  public static final int VIEW_TYPE_CHAT = 0;
  public static final int VIEW_TYPE_INFO = 1;
  public static final int VIEW_TYPE_EMPTY = 2;
  public static final int VIEW_TYPE_SUGGESTED_CHATS = 3;
  /** XGram Later: the Snoozed row, right under the archive (or first), and the Requests row above it, in one item. */
  public static final int VIEW_TYPE_XGRAM_SNOOZED = 4;

  @Override
  public int getItemViewType (int position) {
    if (hasSuggestedChats() && position == 0) {
      return VIEW_TYPE_SUGGESTED_CHATS;
    }
    if (xgramShowsSnoozedRow() && position == xgramSnoozedRowPosition()) {
      return VIEW_TYPE_XGRAM_SNOOZED;
    }
    if (hasChats()) {
      int chatIndex = getChatIndexByItemPosition(position);
      if (chatIndex >= 0 && chatIndex < chats.size()) {
        return VIEW_TYPE_CHAT;
      }
      if (chatIndex == chats.size()) {
        return VIEW_TYPE_INFO;
      }
      throw new IllegalArgumentException("position = " + position);
    }
    return VIEW_TYPE_EMPTY;
  }

  public void updateInfo () {
    if (hasChats()) {
      notifyItemChanged(getInfoItemPosition());
    }
  }

  private TGChat getChatAt (int index) {
    return index >= 0 && index < chats.size() ? chats.get(index) : null;
  }

  public int getFirstChatItemPosition () {
    return hasChats() ? getItemPositionByChatIndex(0) : -1;
  }

  public int getLastChatItemPosition () {
    return hasChats() ? getItemPositionByChatIndex(getChatCount() - 1) : -1;
  }

  public int getArchiveItemPosition () {
    return hasChats() && hasArchive() ? getItemPositionByChatIndex(ARCHIVE_INDEX) : -1;
  }

  public int getInfoItemPosition () {
    return hasChats() ? getItemPositionByChatIndex(getChatCount()) : -1;
  }

  public int getItemPositionByChatIndex (int chatIndex) {
    return com.fahadali.xgram.later.XgramLaterUi.positionOfChatIndex(chatIndex, hasSuggestedChats() ? 1 : 0, hasArchive ? 1 : 0, xgramShowsSnoozedRow() ? 1 : 0); // XGram Later: the Snoozed row
  }

  public int getChatIndexByItemPosition (int itemPosition) {
    if (itemPosition == RecyclerView.NO_POSITION) {
      return -1;
    }
    return com.fahadali.xgram.later.XgramLaterUi.chatIndexOfPosition(itemPosition, hasSuggestedChats() ? 1 : 0, hasArchive ? 1 : 0, xgramShowsSnoozedRow() ? 1 : 0); // XGram Later
  }

  // XGram Later: the Snoozed row (one per list), under the archive and in its group

  @Nullable
  private com.fahadali.xgram.later.XgramLater.RowState xgramSnoozed;
  /** XGram: Requests, above the Snoozed row and in the same item of the list. */
  @Nullable
  private com.fahadali.xgram.later.XgramLater.RowState xgramRequests;

  /** The item with the Snoozed row, the Requests row or both. */
  public boolean xgramShowsSnoozedRow () {
    return xgramSnoozed != null || xgramRequests != null;
  }

  public int xgramRowsHeight () {
    return com.fahadali.xgram.later.XgramChatRows.height(xgramRequests != null, xgramSnoozed != null);
  }

  /** The row's adapter position, or -1. */
  public int xgramSnoozedRowPosition () {
    return com.fahadali.xgram.later.XgramLaterUi.rowPosition(hasSuggestedChats() ? 1 : 0, hasArchive ? 1 : 0, xgramShowsSnoozedRow() ? 1 : 0);
  }

  /** Shows, updates or removes the Snoozed and the Requests row (null: none). */
  public void xgramSetRows (@Nullable com.fahadali.xgram.later.XgramLater.RowState requests, @Nullable com.fahadali.xgram.later.XgramLater.RowState state) {
    final boolean had = xgramShowsSnoozedRow(), has = state != null || requests != null;
    if (!had && !has) {
      return;
    }
    final boolean isSame = java.util.Objects.equals(xgramSnoozed, state) && java.util.Objects.equals(xgramRequests, requests);
    final int position = (hasSuggestedChats() ? 1 : 0) + (hasArchive ? 1 : 0);
    xgramSnoozed = state;
    xgramRequests = requests;
    if (isSame) {
      return; // the same look, its chats may have changed order
    }
    if (!had) {
      if (layoutManager.findFirstVisibleItemPosition() == position) {
        // The list rests at the row's place (no archive above it): the layout would keep the old first item at the top
        // and put the row above the screen, so the row takes the first slot instead
        notifyChatAppeared(-1, position);
      } else {
        notifyItemInserted(position);
      }
    } else if (!has) {
      notifyItemRemoved(position);
    } else {
      notifyItemChanged(position);
    }
    invalidateAttachedItemDecorations();
  }

  /** XGram Later: the Snoozed row bound again (its divider follows the archive above it). */
  public void xgramRebindSnoozedRow () {
    if (xgramShowsSnoozedRow()) {
      notifyItemChanged(xgramSnoozedRowPosition());
    }
  }

  /** The bell of a chat's row came or went. Returns its position or -1. */
  public int xgramRefreshLaterRow (long chatId) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).xgramRefreshLater()) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int findChatItemPosition (long chatId) {
    return getItemPositionByChatIndex(indexOfChat(chatId));
  }

  public TGChat getChatByItemPosition (int itemPosition) {
    int index = getChatIndexByItemPosition(itemPosition);
    return index != -1 ? getChatAt(index) : null;
  }

  private int indexOfChat (long chatId) {
    if (chatId == 0)
      return -1;
    int i = 0;
    for (TGChat chat : chats) {
      if (chat.getChatId() == chatId) {
        return i;
      }
      i++;
    }
    return -1;
  }

  private int indexOfSecretChat (int secretChatId) {
    int i = 0;
    for (TGChat chat : chats) {
      if (chat.isSecretChat() && chat.getSecretChatId() == secretChatId) {
        return i;
      }
      i++;
    }
    return -1;
  }

  public void addMore (TGChat[] data) {
    if (data.length == 0)
      return;
    final boolean xgramWasEmpty = chats.isEmpty(); // XGram Later
    int addedItemCount = 0;
    int atIndex = chats.size();
    TGChat lastChat = getChatAt(atIndex - 1);
    if (atIndex == 0 && needArchive) {
      chats.ensureCapacity(atIndex + data.length + 1);
      chats.add(newArchive());
      this.hasArchive = true;
      addedItemCount++;
    } else {
      chats.ensureCapacity(atIndex + data.length);
    }
    TGChat firstAddedItem = null;
    for (TGChat chat : data) {
      Long id = chat.getChatId();
      if (presentChatIds.add(id)) {
        firstAddedItem = chat;
        chats.add(chat);
        addedItemCount++;
      }
    }
    if (addedItemCount > 0 && xgramWasEmpty && xgramShowsSnoozedRow()) {
      notifyDataSetChanged(); // XGram Later: the first chats (and the archive) come around the Snoozed row
    } else if (addedItemCount > 0) {
      int positionStart = getItemPositionByChatIndex(atIndex);
      notifyItemRangeInserted(positionStart, addedItemCount + (xgramWasEmpty ? 1 : 0)); // XGram: the info row comes with the first chats
      if (firstAddedItem != null && lastChat != null && lastChat.isPinnedOrSpecial() != firstAddedItem.isPinnedOrSpecial()) {
        notifyItemChanged(positionStart - 1);
      }
    }
  }

  public int updateMessageInteractionInfo (long chatId, long messageId, @Nullable TdApi.MessageInteractionInfo interactionInfo) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateMessageInteractionInfo(chatId, messageId, interactionInfo)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateMessageContent (long chatId, long messageId, TdApi.MessageContent newContent) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateMessageContent(chatId, messageId, newContent)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateMessagesDeleted (long chatId, long[] messageIds) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateMessagesDeleted(chatId, messageIds)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  /** XGram: the row of a merged community, after one of its chats changed. Returns its position or -1. */
  public int xgramRefreshCommunityRow (long chatId) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).xgramRefreshCommunity()) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatReadInbox (long chatId, final long lastReadInboxMessageId, final int unreadCount) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatReadInbox(chatId, lastReadInboxMessageId, unreadCount)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatUnreadReactionCount (long chatId, int unreadReactionCount) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatUnreadReactionCount(chatId, unreadReactionCount)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  /** XGram: new votes on your polls, or none any more. */
  public int xgramUpdateUnreadPollVotes (long chatId) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).xgramUpdateUnreadPollVotes(chatId)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatUnreadMentionCount (long chatId, int unreadMentionCount) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatUnreadMentionCount(chatId, unreadMentionCount)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatHasScheduledMessages (long chatId, boolean hasScheduledMessages) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatHasScheduledMessages(chatId, hasScheduledMessages)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatDraftMessage (long chatId, TdApi.DraftMessage draftMessage) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateDraftMessage(chatId, draftMessage)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatReadOutbox (long chatId, final long lastReadOutboxMessageId) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatReadOutbox(chatId, lastReadOutboxMessageId)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public void updateUser (ChatsRecyclerView recyclerView, TdApi.User user) {
    int i = 0;
    for (TGChat chat : chats) {
      if (chat.updateUser(user) || chat.checkOnline()) {
        recyclerView.invalidateViewAt(getItemPositionByChatIndex(i));
      }
      i++;
    }
  }

  public int updateUserStatus (long userId, int startIndex) {
    if (startIndex == 0) {
      int index = 0;
      for (TGChat chat : chats) {
        if (chat.getChatUserId() == userId && chat.checkOnline())
          return getItemPositionByChatIndex(index);
        index++;
      }
    } else {
      for (int index = startIndex; index < chats.size(); index++) {
        TGChat chat = chats.get(index);
        if (chat.getChatUserId() == userId && chat.checkOnline()) {
          return getItemPositionByChatIndex(index);
        }
      }
    }
    return -1;
  }

  public int updateChatTitle (long chatId, String title) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatTitle(chatId, title)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatPermissions (long chatId, TdApi.ChatPermissions permissions) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatPermissions(chatId, permissions)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatClientData (long chatId, String clientData) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatClientData(chatId, clientData)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatMarkedAsUnread (long chatId, boolean isMarkedAsUnread) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateMarkedAsUnread(chatId, isMarkedAsUnread)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatTopMessage (long chatId, TdApi.Message topMessage) {
    int index = indexOfChat(chatId);
    if (index != -1) {
      chats.get(index).updateTopMessage(chatId, topMessage);
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public boolean canDragPinnedChats () {
    return !context.isFiltered() && getHeaderChatCount(false, null) >= 2;
  }

  public int getPinnedChatCount (boolean secret) {
    int count = 0;
    for (TGChat chat : chats) {
      if (chat.isPinned()) {
        if (secret == chat.isSecretChat())
          count++;
        continue;
      }
      if (chat.isArchive() || chat.isPinnedOrSpecial())
        continue;
      break;
    }
    return count;
  }

  public int getHeaderChatCount (boolean includeSponsor, @Nullable ArrayList<Long> pinnedChatIds) {
    int count = 0;
    for (TGChat chat : chats) {
      if (chat.isArchive() || chat.isPinnedOrSpecial()) {
        count++;
        if (chat.isPinned() && pinnedChatIds != null)
          pinnedChatIds.add(chat.getChatId());
      } else {
        break;
      }
    }
    return count;
  }

  public void movePinnedChat (int fromPosition, int toPosition) {
    TGChat fromChat = getChatByItemPosition(fromPosition);
    TGChat toChat = getChatByItemPosition(toPosition);
    if (fromChat == null || !fromChat.isPinned() || toChat == null || !toChat.isPinned()) {
      return;
    }
    ArrayList<Long> chatIds = new ArrayList<>();
    int promotedCount = getHeaderChatCount(true, chatIds);
    promotedCount -= chatIds.size();
    int fromIndex = getChatIndexByItemPosition(fromPosition);
    int toIndex = getChatIndexByItemPosition(toPosition);
    ArrayUtils.move(chatIds, fromIndex - promotedCount, toIndex - promotedCount);
    context.tdlib().send(new TdApi.SetPinnedChats(context.chatList(), ArrayUtils.asArray(chatIds)), context.tdlib().typedOkHandler());
  }

  public void savePinnedChats () { }

  public int refreshLastMessage (long chatId, long messageId, boolean needRebuild) {
    int index = indexOfChat(chatId);
    if (index != -1) {
      TGChat chat = chats.get(index);
      if (chat.checkLastMessageId(messageId)) {
        if (needRebuild) {
          chat.setText();
        }
        return getItemPositionByChatIndex(index);
      }
    }
    return -1;
  }

  public int updateMessageSendSucceeded (TdApi.Message message, long oldMessageId) {
    int index = indexOfChat(message.chatId);
    if (index != -1 && chats.get(index).updateMessageSendSucceeded(message, oldMessageId)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public static final Comparator<TGChat> CHAT_COMPARATOR = (o1, o2) -> {
    long order1 = o1.getChatOrder();
    long order2 = o2.getChatOrder();

    long id1 = o1.getChatId();
    long id2 = o2.getChatId();

    return order1 != order2 ? Long.compare(order2, order1) : Long.compare(id2, id1);
  };

  public static final int ORDER_REMAIN_SCROLL = 0x01;
  public static final int ORDER_INVALIDATE_DECORATIONS = 0x02;

  private final Set<Long> presentChatIds = new HashSet<>();

  private void addChat (int atIndex, TGChat chat) {
    Long id = chat.getChatId();
    if (atIndex == -1) {
      chats.add(chat);
    } else {
      chats.add(atIndex, chat);
    }
    if (!presentChatIds.add(id)) {
      throw new IllegalStateException("Chat is already present in the list");
    }
  }

  private TGChat removeChat (int fromIndex) {
    TGChat removedChat = chats.remove(fromIndex);
    presentChatIds.remove(removedChat.getChatId());
    return removedChat;
  }

  /**
   * XGram: the last chat (or the archive) left the list, and the info row under it leaves with it. Both have to be
   * reported: with the rows' animations (Expressive design) the list lays the old rows out once more, and a row the
   * adapter no longer has crashed it ("Invalid view holder adapter position").
   */
  private void xgramNotifyLastChatRemoved () {
    notifyItemRangeRemoved(hasSuggestedChats() ? 1 : 0, 2);
  }

  private boolean needShadowDecoration (TGChat a, TGChat b) {
    return a != null && b != null && (a.isArchive() != b.isArchive() || a.isPinnedOrSpecial() != b.isPinnedOrSpecial());
  }

  public int removeChatById (TdApi.Chat chat, int fromIndex, Tdlib.ChatChange changeInfo) {
    final int chatIndex = hasArchive ? fromIndex + 1 : fromIndex;
    if (chatIndex != -1) {
      TGChat removedChat = removeChat(chatIndex);
      if (removedChat.getChatId() != chat.id)
        throw new IllegalStateException();

      TGChat prevChat = getChatAt(chatIndex - 1);
      TGChat nextChat = getChatAt(chatIndex);

      boolean invalidateDecorations = changeInfo.metadataChanged() ||
        needShadowDecoration(prevChat, removedChat) ||
        needShadowDecoration(nextChat, removedChat);

      removedChat.updateChatPosition(chat.id, changeInfo.position, changeInfo.sourceChanged(), changeInfo.pinStateChanged());
      if (chats.isEmpty() && xgramShowsSnoozedRow()) {
        notifyDataSetChanged(); // XGram Later: the info row went too, the Snoozed row stays
      } else if (chats.isEmpty()) {
        xgramNotifyLastChatRemoved();
      } else {
        notifyItemRemoved(getItemPositionByChatIndex(chatIndex));
        notifyItemChanged(getInfoItemPosition());
      }
      context.checkListState();
      return invalidateDecorations || needShadowDecoration(prevChat, nextChat) ? ORDER_INVALIDATE_DECORATIONS : 0;
    }
    return 0;
  }

  public int moveChat (TdApi.Chat chat, int fromIndex, int toIndex, Tdlib.ChatChange changeInfo) {
    TGChat parsedChat;
    if (hasArchive) {
      fromIndex++;
      toIndex++;
    }
    parsedChat = chats.remove(fromIndex);

    boolean invalidateDecorations = changeInfo.metadataChanged() ||
      needShadowDecoration(getChatAt(fromIndex - 1), parsedChat) ||
      needShadowDecoration(getChatAt(fromIndex), parsedChat) ||
      needShadowDecoration(getChatAt(fromIndex - 1), getChatAt(fromIndex)) ||
      needShadowDecoration(getChatAt(toIndex), getChatAt(toIndex - 1));

    parsedChat.updateChatPosition(chat.id, changeInfo.position, changeInfo.sourceChanged(), changeInfo.pinStateChanged());

    chats.add(toIndex, parsedChat);
    if (!invalidateDecorations) {
      invalidateDecorations = needShadowDecoration(getChatAt(toIndex - 1), parsedChat) ||
        needShadowDecoration(getChatAt(toIndex + 1), parsedChat);
    }
    int flags = invalidateDecorations ? ORDER_INVALIDATE_DECORATIONS : 0;
    if (fromIndex != toIndex) {
      flags |= ORDER_REMAIN_SCROLL;
      int fromPosition = getItemPositionByChatIndex(fromIndex);
      int toPosition = getItemPositionByChatIndex(toIndex);
      notifyChatAppeared(fromPosition, toPosition);
    }
    return flags;
  }

  public int addChat (TdApi.Chat chat, int atIndex, Tdlib.ChatChange changeInfo) {
    TGChat newChat = new TGChat(context.getParentOrSelf(), context.chatList(), chat, false);
    newChat.xgramSetMergeCommunities(context.xgramMergesCommunities()); // XGram
    int index = hasArchive ? atIndex + 1 : atIndex;
    newChat.makeMeasures();
    int flags = changeInfo.metadataChanged() ? ORDER_INVALIDATE_DECORATIONS : 0;
    final boolean xgramWasEmpty = chats.isEmpty(); // XGram Later
    addChat(index, newChat);
    if (xgramWasEmpty && xgramShowsSnoozedRow()) {
      notifyDataSetChanged(); // XGram Later: the first chat (and the info row) come around the Snoozed row
    } else {
      notifyChatAppeared(-1, getItemPositionByChatIndex(index));
      if (xgramWasEmpty) {
        notifyItemInserted(getInfoItemPosition()); // XGram: the info row comes with the first chat
      } else {
        notifyItemChanged(getInfoItemPosition());
      }
    }
    context.checkListState();
    return flags;
  }

  public int updateChat (TdApi.Chat chat, int index, Tdlib.ChatChange changeInfo) {
    final int chatIndex = hasArchive ? index + 1 : index;
    TGChat parsedChat = chats.get(chatIndex);
    if (parsedChat.getChatId() != chat.id)
      throw new IllegalStateException();
    parsedChat.updateChatPosition(chat.id, changeInfo.position, changeInfo.sourceChanged(), changeInfo.pinStateChanged());
    return changeInfo.metadataChanged() ? ORDER_INVALIDATE_DECORATIONS : 0;
  }

  public int updateChatPhoto (long chatId, TdApi.ChatPhotoInfo photo) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatPhoto(chatId, photo)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public int updateChatSettings (long chatId, final TdApi.ChatNotificationSettings settings) {
    int index = indexOfChat(chatId);
    if (index != -1 && chats.get(index).updateChatSettings(chatId, settings)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public void updateNotificationSettings (TdApi.NotificationSettingsScope scope, TdApi.ScopeNotificationSettings settings) {

  }

  public int updateSecretChat (TdApi.SecretChat secretChat) {
    int index = indexOfSecretChat(secretChat.id);
    if (index != -1 && chats.get(index).updateSecretChat(secretChat)) {
      return getItemPositionByChatIndex(index);
    }
    return -1;
  }

  public void updateRelativeDate () {
    for (TGChat chat : chats) {
      chat.updateDate();
    }
  }

  public void updateLocale (boolean forceText) {
    for (TGChat chat : chats) {
      chat.updateLocale(forceText);
    }
    xgramRebindSnoozedRow(); // XGram Later: its texts in the new language
    notifyLastItemChanged(); // XGram: "5 chats" as well
  }

  public TGChat getLastChat () {
    return chats.size() > 0 ? chats.get(chats.size() - 1) : null;
  }

  // Adapter state

  private void notifyChatAppeared (int fromPosition, int toPosition) {
    int firstItem = layoutManager.findFirstVisibleItemPosition();
    int offset;
    if (firstItem != -1) {
      View v = layoutManager.findViewByPosition(firstItem);
      offset = v != null ? layoutManager.getDecoratedTop(v) : 0;
    } else {
      offset = 0;
    }
    if (fromPosition == -1) {
      notifyItemInserted(toPosition);
    } else {
      notifyItemMoved(fromPosition, toPosition);
    }
    if (firstItem != -1) {
      layoutManager.scrollToPositionWithOffset(firstItem, offset);
    }
  }

  public void notifyAllChanged () {
    notifyItemRangeChanged(0, getItemCount());
  }

  public void notifyLastItemChanged () {
    int itemCount = getItemCount();
    if (itemCount > 0) {
      notifyItemChanged(itemCount - 1);
    }
  }

  // Search mode

  private ArrayList<RecyclerView> attachedToRecyclers;

  @Override
  public void onAttachedToRecyclerView (@NonNull RecyclerView recyclerView) {
    if (attachedToRecyclers == null) {
      attachedToRecyclers = new ArrayList<>();
    }
    attachedToRecyclers.add(recyclerView);
  }

  @Override
  public void onDetachedFromRecyclerView (@NonNull RecyclerView recyclerView) {
    if (attachedToRecyclers != null) {
      attachedToRecyclers.remove(recyclerView);
    }
  }

  public void invalidateAttachedItemDecorations () {
    if (attachedToRecyclers != null) {
      for (RecyclerView view : attachedToRecyclers) {
        view.invalidateItemDecorations();
      }
    }
  }
}
