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
import android.view.View;
import android.widget.Toast;

import com.fahadali.xgram.history.XgramMedia;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.collection.IntList;

/**
 * Saved by chat (From chats with XDrive) in the classic design: Saved Messages grouped by the chat they were saved from, as in
 * official Telegram. Expressive has its own page (compose/pages/SavedChatsPage.kt), {@link XgramSavedTopics#page} opens the right one.
 * Pinned ones come first, in a group of their own. A long press shows what was saved from that chat ({@link XgramSavedPeek}),
 * or a menu without previews; both pin, move a pinned one up or down, export that topic (chat export, Only this topic) and
 * delete what was saved from that chat.
 */
public final class XgramSavedTopicsController extends RecyclerViewController<Void> implements View.OnClickListener, View.OnLongClickListener, XgramSavedTopics.Listener {
  private SettingsAdapter adapter;
  private boolean loading = true;

  public XgramSavedTopicsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramSavedTopics;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramSavedByChat);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this);
    rebuild();
    recyclerView.setAdapter(adapter);
    XgramSavedTopics.addListener(this);
    XgramSavedTopics.loadAll(tdlib, () -> {
      if (!isDestroyed()) {
        loading = false;
        rebuild();
      }
    });
  }

  @Override
  public void onSavedTopicsChanged (Tdlib tdlib) {
    if (tdlib == this.tdlib && !isDestroyed() && !loading) {
      rebuild();
    }
  }

  private void rebuild () {
    List<TdApi.SavedMessagesTopic> topics = new ArrayList<>(XgramSavedTopics.list(tdlib));
    if (!words.isEmpty()) {
      topics.removeIf(topic -> !matches(topic));
    }
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    if (topics.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, loading ? R.string.LoadingInformation : words.isEmpty() ? R.string.XgramSavedByChatEmpty : R.string.NothingFound));
    } else {
      final boolean anyPinned = topics.get(0).isPinned; // pinned ones come first
      if (anyPinned) {
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramSavedPinned));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      boolean inPinned = anyPinned;
      for (TdApi.SavedMessagesTopic topic : topics) {
        if (inPinned && !topic.isPinned) {
          inPinned = false;
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramSavedOther));
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        }
        items.add(new ListItem(ListItem.TYPE_CHAT_SMALL, R.id.btn_xgramSavedTopic).setData(XgramSavedTopics.wrapper(tdlib, topic, preview(topic.lastMessage))).setLongId(topic.id));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    adapter.setItems(items, false);
  }

  // Search

  private String words = "";

  /** By the chat's name, one of its usernames, or the newest thing saved from it. */
  private boolean matches (TdApi.SavedMessagesTopic topic) {
    final String what = words.toLowerCase(java.util.Locale.getDefault());
    if (XgramSavedTopics.title(tdlib, topic).toLowerCase(java.util.Locale.getDefault()).contains(what) ||
      preview(topic.lastMessage).toLowerCase(java.util.Locale.getDefault()).contains(what)) {
      return true;
    }
    if (!(topic.type instanceof TdApi.SavedMessagesTopicTypeSavedFromChat)) {
      return false;
    }
    final TdApi.Usernames usernames = tdlib.chatUsernames(((TdApi.SavedMessagesTopicTypeSavedFromChat) topic.type).chatId);
    if (usernames != null) {
      final String username = what.startsWith("@") ? what.substring(1) : what;
      for (String active : usernames.activeUsernames) {
        if (active.toLowerCase(java.util.Locale.ROOT).contains(username)) {
          return true;
        }
      }
    }
    return false;
  }

  @Override
  protected int getMenuId () {
    return R.id.menu_search;
  }

  @Override
  protected int getSearchMenuId () {
    return R.id.menu_clear;
  }

  @Override
  protected void onSearchInputChanged (String query) {
    super.onSearchInputChanged(query);
    search(query.trim());
  }

  @Override
  protected void onLeaveSearchMode () {
    super.onLeaveSearchMode();
    search("");
  }

  private void search (String words) {
    if (!this.words.equals(words)) {
      this.words = words;
      rebuild();
    }
  }

  private static String preview (TdApi.Message message) {
    if (message == null) {
      return "";
    }
    TdApi.FormattedText text = XgramMedia.formattedTextOf(message.content);
    return text != null && !text.text.isEmpty() ? text.text.replace('\n', ' ') : Lang.getString(R.string.XgramBookmarkMedia);
  }

  @Override
  public void onClick (View v) {
    Object tag = v.getTag();
    if (!(tag instanceof ListItem) || ((ListItem) tag).getId() != R.id.btn_xgramSavedTopic) {
      return;
    }
    long savedMessagesTopicId = ((ListItem) tag).getLongId();
    ViewController<?> c = XgramSavedTopics.topicPage(context, tdlib, savedMessagesTopicId);
    if (c != null) {
      navigateTo(c);
    }
  }

  /** The topic's own view has no ⋮ (a search preview), so everything about a topic is here. */
  @Override
  public boolean onLongClick (View v) {
    Object tag = v.getTag();
    if (!(tag instanceof ListItem) || ((ListItem) tag).getId() != R.id.btn_xgramSavedTopic) {
      return false;
    }
    final long savedMessagesTopicId = ((ListItem) tag).getLongId();
    final TdApi.SavedMessagesTopic topic = XgramSavedTopics.find(tdlib, savedMessagesTopicId);
    if (topic == null) {
      return false;
    }
    final int[] location = org.thunderdog.challegram.tool.Views.getLocationOnScreen(v);
    if (XgramSavedPeek.open(this, v, location[1] + v.getHeight() / 2, topic, com.fahadali.xgram.appearance.XgramR6B5Pages.shortDate(topic.lastMessage != null ? topic.lastMessage.date : 0), true, id -> act(topic, id))) {
      return true;
    }
    final IntList ids = new IntList(5);
    final StringList titles = new StringList(5);
    final IntList colors = new IntList(5);
    final IntList icons = new IntList(5);
    for (org.thunderdog.challegram.widget.BaseView.ActionItem item : XgramSavedPeek.actions(tdlib, topic, true)) {
      ids.append(item.id);
      titles.append(item.title);
      colors.append(item.id == R.id.btn_xgramSavedDelete ? OptionColor.RED : OptionColor.NORMAL);
      icons.append(item.iconRes);
    }
    showOptions(XgramSavedTopics.title(tdlib, topic), ids.get(), titles.get(), colors.get(), icons.get(), (itemView, id) -> {
      act(topic, id);
      return true;
    });
    return true;
  }

  private void act (TdApi.SavedMessagesTopic topic, int id) {
    if (id == R.id.btn_xgramSavedPin) {
      XgramSavedTopics.setPinned(tdlib, topic.id, !topic.isPinned, max -> UI.showToast(Lang.getString(R.string.XgramSavedPinLimit, Integer.toString(max)), Toast.LENGTH_LONG));
    } else if (id == R.id.btn_xgramSavedUp || id == R.id.btn_xgramSavedDown) {
      XgramSavedTopics.movePinned(tdlib, topic.id, id == R.id.btn_xgramSavedUp);
    } else if (id == R.id.btn_xgramExportChat) {
      com.fahadali.xgram.export.XgramExport.prompt(this, tdlib.selfChatId(), new TdApi.MessageTopicSavedMessages(topic.id));
    } else if (id == R.id.btn_xgramSavedDelete) {
      confirmDelete(topic);
    }
  }

  /** Everything saved from one chat, for good and on every device: asked first, and XDrive's files are named. */
  private void confirmDelete (TdApi.SavedMessagesTopic topic) {
    showOptions(XgramSavedTopics.deleteQuestion(tdlib, topic), new int[] {R.id.btn_delete, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramInboxDelete), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.RED, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          XgramSavedTopics.delete(tdlib, topic.id);
        }
        return true;
      });
  }

  @Override
  public void destroy () {
    super.destroy();
    XgramSavedTopics.removeListener(this);
  }
}
