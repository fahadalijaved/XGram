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
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.DoubleTextWrapper;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.CheckBoxView;
import org.thunderdog.challegram.widget.SmallChatView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Inactive chats in the classic design: a tap ticks a chat, holding it opens it, the round button leaves the ticked ones,
 * and stops it while it does.
 * Expressive has its own page (compose/pages/InactiveChatsPage.kt), {@link XgramInactiveChats#page} opens the right one.
 */
public final class XgramInactiveChatsController extends RecyclerViewController<Void> implements View.OnClickListener, View.OnLongClickListener, XgramInactiveChats.Listener {
  private SettingsAdapter adapter;
  private @Nullable List<XgramInactiveChats.Item> chats; // null: still loading
  private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
  private String words = "";
  private int doneIcon;

  public XgramInactiveChatsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramInactiveChats;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramInactive);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void modifyChatView (ListItem item, SmallChatView chatView, @Nullable CheckBoxView checkBox, boolean isUpdate) {
        if (checkBox != null) {
          checkBox.setChecked(selected.contains(item.getLongId()), isUpdate);
        }
      }
    };
    rebuild();
    recyclerView.setAdapter(adapter);
    XgramInactiveChats.addListener(this);
    load();
  }

  private void load () {
    XgramInactiveChats.load(tdlib, found -> {
      if (!isDestroyed()) {
        chats = found;
        final Set<Long> ids = new HashSet<>();
        for (XgramInactiveChats.Item chat : found) {
          ids.add(chat.chatId);
        }
        selected.retainAll(ids);
        rebuild();
        updateDone();
      }
    });
  }

  private boolean wasLeft;

  @Override
  public void onBlur () {
    super.onBlur();
    wasLeft = true;
  }

  @Override
  public void onFocus () {
    super.onFocus();
    if (wasLeft) {
      wasLeft = false;
      load(); // one may have been left, or written in, from its own page
    }
  }

  private void rebuild () {
    final List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getString(R.string.XgramInactiveInfo) + " " + Lang.getString(R.string.XgramInactiveHold), false));
    final List<XgramInactiveChats.Item> shown = shown();
    if (shown.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, chats == null ? R.string.LoadingInformation : words.isEmpty() ? R.string.XgramInactiveEmpty : R.string.NothingFound));
    }
    int age = 0;
    for (XgramInactiveChats.Item chat : shown) {
      if (chat.age != age) {
        if (age != 0) {
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        }
        age = chat.age;
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, age));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      }
      final TdApi.Chat tdChat = tdlib.chat(chat.chatId);
      if (tdChat != null) {
        final DoubleTextWrapper wrapper = new DoubleTextWrapper(tdlib, tdChat, false, true);
        wrapper.setAdminSignVisible(false, false);
        wrapper.setForcedSubtitle(chat.detail());
        items.add(new ListItem(ListItem.TYPE_CHAT_SMALL_SELECTABLE, R.id.btn_xgramInactiveChat).setData(wrapper).setLongId(chat.chatId));
      }
    }
    if (age != 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      // Room for the round button (56dp and 16dp around it): it would cover the last checkbox
      items.add(new ListItem(ListItem.TYPE_PADDING).setHeight(Screen.dp(56f) + Screen.dp(16f) * 2));
    }
    adapter.setItems(items, false);
  }

  private List<XgramInactiveChats.Item> shown () {
    final List<XgramInactiveChats.Item> shown = new ArrayList<>();
    if (chats != null) {
      for (XgramInactiveChats.Item chat : chats) {
        if (chat.matches(tdlib, words)) {
          shown.add(chat);
        }
      }
    }
    return shown;
  }

  // Search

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

  // Selecting and leaving

  @Override
  public void onClick (View v) {
    if (v.getId() != R.id.btn_xgramInactiveChat || !(v.getTag() instanceof ListItem) || XgramInactiveChats.leaving(tdlib) != null) {
      return;
    }
    final long chatId = ((ListItem) v.getTag()).getLongId();
    final boolean isSelected = selected.add(chatId) || !selected.remove(chatId);
    if (v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 1 && ((ViewGroup) v).getChildAt(1) instanceof CheckBoxView) {
      ((CheckBoxView) ((ViewGroup) v).getChildAt(1)).setChecked(isSelected, true);
    }
    updateDone();
  }

  @Override
  public boolean onLongClick (View v) {
    if (v.getId() != R.id.btn_xgramInactiveChat || !(v.getTag() instanceof ListItem)) {
      return false;
    }
    tdlib.ui().openChat(this, ((ListItem) v.getTag()).getLongId(), new TdlibUi.ChatOpenParameters().keepStack());
    return true;
  }

  private void updateDone () {
    final boolean isLeaving = XgramInactiveChats.leaving(tdlib) != null;
    final int icon = isLeaving ? R.drawable.baseline_close_24 : R.drawable.baseline_delete_24; // while leaving it stops
    if (doneIcon == 0 && selected.isEmpty() && !isLeaving) {
      return;
    }
    if (doneIcon != icon) {
      doneIcon = icon;
      setDoneIcon(icon);
    }
    setDoneVisible(!selected.isEmpty() || isLeaving, true);
  }

  @Override
  protected void onDoneClick () {
    if (XgramInactiveChats.leaving(tdlib) != null) {
      XgramInactiveChats.stop(tdlib);
      return;
    }
    if (selected.isEmpty()) {
      return;
    }
    if (inSearchMode()) {
      closeSearchMode(null); // everything that is ticked is in sight
    }
    final List<Long> chatIds = new ArrayList<>(selected);
    showOptions(XgramInactiveChats.questionTitle(tdlib, chatIds) + "\n\n" + XgramInactiveChats.question(tdlib, chatIds), new int[] {R.id.btn_delete, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.LeaveDoneGroup), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.RED, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          XgramInactiveChats.leave(tdlib, chatIds);
        }
        return true;
      });
  }

  @Override
  public void onLeavingChanged (Tdlib tdlib, long goneChatId) {
    if (tdlib != this.tdlib || isDestroyed()) {
      return;
    }
    if (goneChatId != 0 && chats != null) {
      selected.remove(goneChatId);
      chats.removeIf(chat -> chat.chatId == goneChatId);
      rebuild();
    }
    updateDone();
  }

  @Override
  public void destroy () {
    super.destroy();
    XgramInactiveChats.removeListener(this);
  }
}
