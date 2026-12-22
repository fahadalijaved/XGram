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
package com.fahadali.xgram.topics;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramR5Chat;
import com.fahadali.xgram.appearance.XgramR6B5Pages;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.data.DoubleTextWrapper;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import tgx.td.Td;

/**
 * The people who wrote to a channel you run, a row each with their last message ({@link XgramChannelInbox}). A tap opens
 * that person's messages, a long press has what can be done with them. Drawn in Compose with Expressive design
 * (TgxPagesLater), as Telegram X rows otherwise.
 */
public final class XgramChannelInboxController extends RecyclerViewController<XgramChannelInboxController.Arguments> implements
  View.OnClickListener, View.OnLongClickListener, XgramChannelInbox.Listener, MoreDelegate {

  public static final class Arguments {
    public final TdApi.Chat chat;

    public Arguments (TdApi.Chat chat) {
      this.chat = chat;
    }
  }

  private static final long REFRESH_DELAY_MS = 100L;
  private static final int PAGE = 50, FIRST_ROWS = 30, FIRST_PAGES = 5;

  private SettingsAdapter adapter;
  private boolean refreshPosted, loading, loadedAll, failed;
  private int pages;
  private final Map<Long, DoubleTextWrapper> rows = new HashMap<>();

  public XgramChannelInboxController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramInbox;
  }

  @Override
  public long getChatId () {
    return getArgumentsStrict().chat.id;
  }

  @Override
  public CharSequence getName () {
    return tdlib.chatTitle(getArgumentsStrict().chat);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this);
    adapter.setOnLongClickListener(this);
    XgramChannelInbox.addListener(this);
    loadMore();
    refresh();
    recyclerView.setAdapter(adapter);
  }

  @Override
  public void destroy () {
    super.destroy();
    XgramChannelInbox.removeListener(this);
  }

  @Override
  public void onFocus () {
    super.onFocus();
    if (failed) {
      loadMore();
    }
  }

  // The list

  /** The first screen by itself, the rest with "Show more". */
  private void loadMore () {
    if (loading || loadedAll) {
      return;
    }
    loading = true;
    failed = false;
    tdlib.send(new TdApi.LoadDirectMessagesChatTopics(getChatId(), PAGE), (ok, error) -> UI.post(() -> {
      loading = false;
      if (isDestroyed()) {
        return;
      }
      pages++;
      if (error != null) {
        loadedAll = error.code == 404;
        failed = !loadedAll;
        if (failed) {
          UI.showError(error);
        }
      } else if (pages < FIRST_PAGES && XgramChannelInbox.topics(tdlib, getChatId()).size() < FIRST_ROWS) {
        loadMore();
      }
      postRefresh();
    }));
  }

  @Override
  public void onChannelTopicChanged (Tdlib tdlib, TdApi.DirectMessagesChatTopic topic) {
    if (tdlib == this.tdlib && topic.chatId == getChatId()) {
      postRefresh();
    }
  }

  private void postRefresh () {
    if (refreshPosted || isDestroyed()) {
      return;
    }
    refreshPosted = true;
    UI.post(() -> {
      refreshPosted = false;
      refresh();
    }, REFRESH_DELAY_MS);
  }

  private void refresh () {
    if (isDestroyed() || adapter == null) {
      return;
    }
    final List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    final List<TdApi.DirectMessagesChatTopic> topics = XgramChannelInbox.topics(tdlib, getChatId());
    if (!topics.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      boolean first = true;
      for (TdApi.DirectMessagesChatTopic topic : topics) {
        if (!first) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        }
        first = false;
        items.add(new ListItem(ListItem.TYPE_CHAT_SMALL, R.id.btn_xgramInboxItem).setData(rowOf(topic)).setLongId(topic.id));
      }
      if (!loadedAll) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramInboxMore, R.drawable.baseline_keyboard_arrow_down_24, loading ? R.string.XgramInboxLoading : R.string.XgramInboxMore));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    } else if (loading) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramInboxLoading));
    } else if (failed) {
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramInboxMore, R.drawable.baseline_keyboard_arrow_down_24, R.string.XgramInboxRetry));
    } else if (XgramExpressive.isEnabled()) {
      items.add(new ListItem(ListItem.TYPE_ICONIZED_EMPTY, 0, R.drawable.baseline_forum_24, R.string.XgramInboxEmpty));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramInboxEmptyHint));
    } else {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getString(R.string.XgramInboxEmpty) + "\n" + Lang.getString(R.string.XgramInboxEmptyHint)));
    }
    adapter.setItems(items, false);
  }

  private DoubleTextWrapper rowOf (TdApi.DirectMessagesChatTopic topic) {
    DoubleTextWrapper row = rows.get(topic.id);
    if (row == null) {
      final TdApi.Chat chat = topic.senderId instanceof TdApi.MessageSenderChat ? tdlib.chat(((TdApi.MessageSenderChat) topic.senderId).chatId) : null;
      if (topic.senderId instanceof TdApi.MessageSenderUser) {
        row = new DoubleTextWrapper(tdlib, ((TdApi.MessageSenderUser) topic.senderId).userId, false);
      } else if (chat != null) {
        row = new DoubleTextWrapper(tdlib, chat, false, false);
      } else {
        row = new DoubleTextWrapper(tdlib, tdlib.senderName(topic.senderId), " ", tdlib.chatPlaceholderMetadata(((TdApi.MessageSenderChat) topic.senderId).chatId, false));
      }
      row.setIgnoreOnline(true);
      rows.put(topic.id, row);
    }
    final String time = xgramTimeOf(topic);
    row.setForcedSubtitle((topic.unreadCount > 0 ? Lang.getString(R.string.XgramInboxNew, xgramUnreadOf(topic)) + " · " : topic.isMarkedAsUnread ? "• " : "") + (time.isEmpty() ? "" : time + " · ") + xgramTextOf(topic));
    return row;
  }

  // Row texts (classic and Compose)

  @Nullable
  public TdApi.DirectMessagesChatTopic xgramTopicOf (ListItem item) {
    return XgramChannelInbox.find(tdlib, getChatId(), item.getLongId());
  }

  public String xgramTitleOf (TdApi.DirectMessagesChatTopic topic) {
    return tdlib.senderName(topic.senderId);
  }

  /** The draft, else the last message ("You: " before the channel's own). */
  public String xgramTextOf (TdApi.DirectMessagesChatTopic topic) {
    String text = "";
    if (topic.draftMessage != null && !Td.isEmpty(topic.draftMessage)) {
      final TdApi.DraftMessageContent content = topic.draftMessage.content;
      text = Lang.getString(R.string.Draft) + (content instanceof TdApi.DraftMessageContentText ? ": " + ((TdApi.DraftMessageContentText) content).text.text : "");
    } else if (topic.lastMessage != null) {
      try {
        text = ContentPreview.getChatListPreview(tdlib, topic.chatId, topic.lastMessage, true).buildText(false);
      } catch (Throwable ignored) { }
      if (topic.lastMessage.isOutgoing) {
        text = Lang.getString(R.string.FromYou) + ": " + text;
      }
    }
    return text.trim().replace('\n', ' ');
  }

  public String xgramTimeOf (TdApi.DirectMessagesChatTopic topic) {
    return topic.lastMessage != null ? XgramR6B5Pages.shortDate(topic.lastMessage.date) : "";
  }

  /** The number of unread messages, "•" when it is only marked as unread, or empty. */
  public String xgramUnreadOf (TdApi.DirectMessagesChatTopic topic) {
    return topic.unreadCount > 0 ? Strings.buildCounter(topic.unreadCount) : topic.isMarkedAsUnread ? "•" : "";
  }

  // Taps

  @Nullable
  private TdApi.DirectMessagesChatTopic topicOf (View v) {
    final Object tag = v.getTag();
    return tag instanceof ListItem && ((ListItem) tag).getId() == R.id.btn_xgramInboxItem ? xgramTopicOf((ListItem) tag) : null;
  }

  @Override
  public void onClick (View v) {
    if (v.getId() == R.id.btn_xgramInboxMore) {
      loadMore();
      refresh();
      return;
    }
    final TdApi.DirectMessagesChatTopic topic = topicOf(v);
    if (topic != null) {
      XgramChannelInbox.openTopic(this, getArgumentsStrict().chat, topic);
    }
  }

  @Override
  public boolean onLongClick (View v) {
    final TdApi.DirectMessagesChatTopic topic = topicOf(v);
    if (topic == null) {
      return false;
    }
    final List<XgramR5Chat.MenuEntry> entries = new ArrayList<>();
    final List<Integer> ids = new ArrayList<>(), colors = new ArrayList<>(), icons = new ArrayList<>();
    final List<String> titles = new ArrayList<>();
    final Map<Integer, Runnable> actions = new HashMap<>();
    final Adder add = (id, title, icon, destructive, run) -> {
      final XgramR5Chat.MenuEntry entry = new XgramR5Chat.MenuEntry(id, Lang.getString(title), icon, () -> {
        if (!isDestroyed()) {
          run.run();
        }
      });
      entries.add(destructive ? entry.destructive() : entry);
      ids.add(id);
      titles.add(Lang.getString(title));
      colors.add(destructive ? OptionColor.RED : OptionColor.NORMAL);
      icons.add(icon);
      actions.put(id, run);
    };
    add.add(R.id.btn_xgramInboxProfile, R.string.OpenProfile, R.drawable.baseline_person_24, false, () -> tdlib.ui().openSenderProfile(this, topic.senderId, null));
    final boolean unread = topic.unreadCount > 0 || topic.isMarkedAsUnread;
    add.add(R.id.btn_xgramInboxRead, unread ? R.string.MarkAsRead : R.string.MarkAsUnread, unread ? R.drawable.baseline_done_all_24 : R.drawable.baseline_mark_chat_unread_24, false, () -> setRead(topic, unread));
    final TdApi.Supergroup supergroup = tdlib.chatToSupergroup(topic.chatId);
    if (topic.canSendUnpaidMessages || (supergroup != null && supergroup.paidMessageStarCount > 0)) {
      add.add(R.id.btn_xgramInboxFree, topic.canSendUnpaidMessages ? R.string.XgramInboxCharge : R.string.XgramInboxFree, R.drawable.baseline_star_24, false,
        () -> tdlib.send(new TdApi.ToggleDirectMessagesChatTopicCanSendUnpaidMessages(topic.chatId, topic.id, !topic.canSendUnpaidMessages, false), tdlib.typedOkHandler()));
    }
    add.add(R.id.btn_xgramInboxDelete, R.string.XgramInboxDelete, R.drawable.baseline_delete_24, true, () -> confirmDelete(topic));
    if (XgramExpressive.isEnabled()) {
      XgramR5Chat.showMenu(v, getThemeListeners(), entries);
      return true;
    }
    ids.add(R.id.btn_cancel);
    titles.add(Lang.getString(R.string.Cancel));
    colors.add(OptionColor.NORMAL);
    icons.add(R.drawable.baseline_cancel_24);
    showOptions(xgramTitleOf(topic), toArray(ids), titles.toArray(new String[0]), toArray(colors), toArray(icons), (itemView, id) -> {
      final Runnable run = actions.get(id);
      if (run != null) {
        run.run();
      }
      return true;
    });
    return true;
  }

  private interface Adder {
    void add (int id, int title, int icon, boolean destructive, Runnable run);
  }

  private static int[] toArray (List<Integer> list) {
    final int[] array = new int[list.size()];
    for (int i = 0; i < array.length; i++) {
      array[i] = list.get(i);
    }
    return array;
  }

  private void setRead (TdApi.DirectMessagesChatTopic topic, boolean read) {
    if (read && topic.unreadCount > 0 && topic.lastMessage != null) {
      tdlib.send(new TdApi.ViewMessages(topic.chatId, new long[] {topic.lastMessage.id}, new TdApi.MessageSourceDirectMessagesChatTopicHistory(), true), tdlib.typedOkHandler());
    }
    if (!read || topic.isMarkedAsUnread) {
      tdlib.send(new TdApi.SetDirectMessagesChatTopicIsMarkedAsUnread(topic.chatId, topic.id, !read), tdlib.typedOkHandler());
    }
  }

  private void confirmDelete (TdApi.DirectMessagesChatTopic topic) {
    showOptions(Lang.getString(R.string.XgramInboxDeleteConfirm, xgramTitleOf(topic)), new int[] {R.id.btn_delete, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramInboxDelete), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.RED, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          tdlib.send(new TdApi.DeleteDirectMessagesChatTopicHistory(topic.chatId, topic.id), tdlib.typedOkHandler());
        }
        return true;
      });
  }

  // Header menu

  @Override
  protected int getMenuId () {
    return isInForceTouchMode() ? 0 : R.id.menu_xgramInbox;
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id == R.id.menu_xgramInbox) {
      header.addMoreButton(menu, this);
    } else {
      super.fillMenuItems(id, header, menu);
    }
  }

  @Override
  protected void openMoreMenu () {
    showMore(new int[] {R.id.btn_xgramInboxMerged}, new String[] {Lang.getString(R.string.XgramInboxMerged)}, 0);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramInboxMerged) {
      XgramChannelInbox.setMerged(tdlib, getChatId(), true);
      tdlib.ui().openChat(this, getArgumentsStrict().chat, new TdlibUi.ChatOpenParameters());
    }
  }
}
