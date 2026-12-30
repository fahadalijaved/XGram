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
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramR5Chat;
import com.fahadali.xgram.appearance.XgramR6B5Pages;
import com.fahadali.xgram.appearance.XgramSnackbar;
import com.fahadali.xgram.later.XgramLaterTimes;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tgx.td.Td;

/**
 * Drafts and scheduled: every chat's scheduled messages, the next one to go out first, then every draft, newest first. A
 * tap opens the chat (at the scheduled message), a long press has the item's actions. Drawn in Compose with Expressive
 * design (TgxPagesLater), as Telegram X rows otherwise. Hidden chats aren't listed. Drafts of a group's topics aren't
 * either: Telegram only tells about those once the group is open.
 */
public final class XgramDraftsController extends RecyclerViewController<Void> implements View.OnClickListener, View.OnLongClickListener, ChatListener, MessageListener, MoreDelegate {
  /** One row: a draft ([messages] empty; [draft] null when only pictures wait), or a scheduled message (an album is one row). */
  public static final class Row {
    public final long chatId;
    final List<TdApi.Message> messages;
    final @Nullable TdApi.DraftMessage draft;

    Row (long chatId, List<TdApi.Message> messages, @Nullable TdApi.DraftMessage draft) {
      this.chatId = chatId;
      this.messages = messages;
      this.draft = draft;
    }

    boolean isDraft () {
      return messages.isEmpty();
    }

    long[] messageIds () {
      long[] ids = new long[messages.size()];
      for (int i = 0; i < ids.length; i++) {
        ids[i] = messages.get(i).id;
      }
      return ids;
    }
  }

  private static final long REFRESH_DELAY_MS = 250L;

  private SettingsAdapter adapter;
  private boolean focusedOnce, refreshPosted;
  /** The chat lists still being read: chats further down may have more. */
  private int listsLoading;
  private final Map<Long, List<TdApi.Message>> scheduled = new HashMap<>();
  /** Chats whose scheduled messages have to be read (again), one after another. */
  private final ArrayDeque<Long> queue = new ArrayDeque<>();
  private final Set<Long> stale = new HashSet<>();
  private boolean reading;

  public XgramDraftsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramDrafts;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramDrafts);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (item.getData() instanceof Row) {
          final Row row = (Row) item.getData();
          final String time = xgramTrailingOf(row), text = xgramSubtitleOf(row);
          view.setName(xgramTitleOf(row));
          view.setData(time.isEmpty() ? text : time + " · " + text);
        }
      }
    };
    adapter.setOnLongClickListener(this);
    listsLoading = 2;
    refresh();
    recyclerView.setAdapter(adapter);
    tdlib.listeners().subscribeForGlobalUpdates(this);
    // Every chat, not only those the chat list has shown so far: TDLib has them on the phone
    loadAll(new TdApi.ChatListMain());
    loadAll(new TdApi.ChatListArchive());
  }

  private void loadAll (TdApi.ChatList list) {
    tdlib.chatList(list).loadAll(chat -> { }, isFinal -> UI.post(() -> {
      if (isDestroyed()) {
        return;
      }
      if (isFinal) {
        listsLoading--;
      }
      postRefresh();
    }));
  }

  @Override
  public void destroy () {
    super.destroy();
    tdlib.listeners().unsubscribeFromGlobalUpdates(this);
    queue.clear();
  }

  @Override
  public void onFocus () {
    super.onFocus();
    if (!focusedOnce) {
      focusedOnce = true;
    } else {
      stale.addAll(scheduled.keySet()); // something may have been changed or sent in the chat
      refresh();
    }
  }

  // Updates (TDLib thread)

  @Override
  public void onChatDraftMessageChanged (long chatId, @Nullable TdApi.DraftMessage draftMessage) {
    postRefresh();
  }

  @Override
  public void onXgramPicturesWaitingChanged (long chatId) {
    postRefresh();
  }

  @Override
  public void onChatHasScheduledMessagesChanged (long chatId, boolean hasScheduledMessages) {
    onScheduledChanged(chatId, true);
  }

  @Override
  public void onMessagesDeleted (long chatId, long[] messageIds) {
    onScheduledChanged(chatId, false); // sent, or deleted
  }

  private void onScheduledChanged (long chatId, boolean always) {
    UI.post(() -> {
      if (always || scheduled.containsKey(chatId)) {
        stale.add(chatId);
        postRefresh();
      }
    });
  }

  private void postRefresh () {
    UI.post(() -> {
      if (refreshPosted || isDestroyed()) {
        return;
      }
      refreshPosted = true;
      UI.post(() -> {
        refreshPosted = false;
        refresh();
      }, REFRESH_DELAY_MS);
    });
  }

  // The list

  private int dateOf (Row row) {
    return Math.max(row.draft != null ? row.draft.date : 0, XgramPictureDrafts.date(tdlib, row.chatId));
  }

  private static boolean hasDraft (TdApi.Chat chat) {
    if (chat.draftMessage == null || chat.draftMessage.content == null) {
      return false;
    }
    return !(chat.draftMessage.content instanceof TdApi.DraftMessageContentText) || !Td.isEmpty(((TdApi.DraftMessageContentText) chat.draftMessage.content).text);
  }

  private void refresh () {
    if (isDestroyed() || adapter == null) {
      return;
    }
    final List<Row> drafts = new ArrayList<>();
    final Set<Long> withScheduled = new HashSet<>();
    for (TdApi.Chat chat : tdlib.xgramFindChats(chat -> chat.hasScheduledMessages || hasDraft(chat) || XgramPictureDrafts.isWaiting(tdlib, chat.id))) {
      if (XgramHiddenChats.isHidden(tdlib, chat.id)) {
        continue;
      }
      if (hasDraft(chat)) {
        drafts.add(new Row(chat.id, Collections.emptyList(), chat.draftMessage));
      } else if (XgramPictureDrafts.isWaiting(tdlib, chat.id)) {
        drafts.add(new Row(chat.id, Collections.emptyList(), null));
      }
      if (chat.hasScheduledMessages) {
        withScheduled.add(chat.id);
        if ((!scheduled.containsKey(chat.id) || stale.contains(chat.id)) && !queue.contains(chat.id)) {
          queue.add(chat.id);
        }
        stale.remove(chat.id);
      }
    }
    scheduled.keySet().retainAll(withScheduled);
    final Map<Long, Integer> dates = new HashMap<>();
    for (Row row : drafts) {
      dates.put(row.chatId, dateOf(row));
    }
    Collections.sort(drafts, (a, b) -> Integer.compare(dates.get(b.chatId), dates.get(a.chatId)));
    show(scheduledRows(), drafts);
    readNext();
  }

  private void readNext () {
    if (reading || isDestroyed()) {
      return;
    }
    final Long chatId = queue.poll();
    if (chatId == null) {
      return;
    }
    reading = true;
    tdlib.send(new TdApi.GetChatScheduledMessages(chatId), (result, error) -> UI.post(() -> {
      reading = false;
      if (isDestroyed()) {
        return;
      }
      if (result != null) {
        List<TdApi.Message> messages = new ArrayList<>();
        for (TdApi.Message message : result.messages) {
          if (message != null && message.schedulingState != null) {
            messages.add(message);
          }
        }
        scheduled.put(chatId, messages);
      } else if (!scheduled.containsKey(chatId)) {
        scheduled.put(chatId, Collections.emptyList()); // read again when the page comes back
      }
      if (queue.isEmpty()) {
        postRefresh();
      }
      readNext();
    }));
  }

  private static int sendDate (TdApi.Message message) {
    if (message.schedulingState instanceof TdApi.MessageSchedulingStateSendAtDate) {
      return ((TdApi.MessageSchedulingStateSendAtDate) message.schedulingState).sendDate;
    }
    return Integer.MAX_VALUE; // when they come online, or once its video is ready: after everything with a time
  }

  private List<Row> scheduledRows () {
    final List<Row> rows = new ArrayList<>();
    for (Map.Entry<Long, List<TdApi.Message>> entry : scheduled.entrySet()) {
      final Map<Long, Row> albums = new HashMap<>();
      for (TdApi.Message message : entry.getValue()) {
        Row album = message.mediaAlbumId != 0 ? albums.get(message.mediaAlbumId) : null;
        if (album != null) {
          album.messages.add(message);
          continue;
        }
        Row row = new Row(entry.getKey(), new ArrayList<>(Collections.singletonList(message)), null);
        rows.add(row);
        if (message.mediaAlbumId != 0) {
          albums.put(message.mediaAlbumId, row);
        }
      }
    }
    Collections.sort(rows, (a, b) -> Integer.compare(sendDate(a.messages.get(0)), sendDate(b.messages.get(0))));
    return rows;
  }

  private void show (List<Row> scheduledRows, List<Row> drafts) {
    final List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    addSection(items, scheduledRows, R.string.XgramDraftsScheduled, R.drawable.baseline_schedule_24);
    addSection(items, drafts, R.string.XgramDraftsHeader, R.drawable.baseline_edit_24);
    if (scheduledRows.isEmpty() && drafts.isEmpty()) {
      if (listsLoading > 0 || !queue.isEmpty() || reading) {
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramDraftsLooking));
      } else if (XgramExpressive.isEnabled()) {
        items.add(new ListItem(ListItem.TYPE_ICONIZED_EMPTY, 0, R.drawable.baseline_edit_24, R.string.XgramDraftsEmpty));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION_CENTERED, 0, 0, R.string.XgramDraftsEmptyHint));
      } else {
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getString(R.string.XgramDraftsEmpty) + "\n" + Lang.getString(R.string.XgramDraftsEmptyHint)));
      }
    }
    adapter.setItems(items, false);
  }

  private static void addSection (List<ListItem> items, List<Row> rows, int header, int icon) {
    if (rows.isEmpty()) {
      return;
    }
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, header));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    boolean first = true;
    for (Row row : rows) {
      if (!first) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      first = false;
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramDraftsItem, icon, "", false).setData(row).setLongId(row.chatId));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
  }

  // Row texts (classic and Compose)

  public CharSequence xgramTitleOf (Row row) {
    return tdlib.chatTitle(row.chatId);
  }

  public String xgramSubtitleOf (Row row) {
    String text;
    if (row.isDraft()) {
      TdApi.DraftMessageContent content = row.draft != null ? row.draft.content : null;
      if (content == null) {
        text = "";
      } else if (content instanceof TdApi.DraftMessageContentText) {
        text = ((TdApi.DraftMessageContentText) content).text.text;
      } else {
        text = Lang.getString(content instanceof TdApi.DraftMessageContentVoiceNote ? R.string.XgramDraftsVoice : R.string.XgramDraftsVideo);
      }
      final String pictures = XgramPictureDrafts.label(tdlib, row.chatId);
      if (pictures != null) {
        text = pictures + (text.trim().isEmpty() ? "" : " · " + text);
      }
    } else {
      final TdApi.Message message = row.messages.get(0);
      try {
        text = ContentPreview.getChatListPreview(tdlib, message.chatId, message, true).buildText(false);
      } catch (Throwable t) {
        text = "";
      }
      if (row.messages.size() > 1) {
        text = Lang.getString(R.string.XgramDraftsAlbum, row.messages.size()) + (text.isEmpty() ? "" : " · " + text);
      }
    }
    return text.trim().replace('\n', ' ');
  }

  /** When it goes out, or when the draft was written. */
  public String xgramTrailingOf (Row row) {
    if (row.isDraft()) {
      return XgramR6B5Pages.shortDate(dateOf(row));
    }
    final TdApi.MessageSchedulingState state = row.messages.get(0).schedulingState;
    if (state instanceof TdApi.MessageSchedulingStateSendAtDate) {
      return XgramLaterTimes.formatWake(((TdApi.MessageSchedulingStateSendAtDate) state).sendDate * 1000L);
    }
    return Lang.getString(state instanceof TdApi.MessageSchedulingStateSendWhenOnline ? R.string.XgramDraftsOnline : R.string.XgramDraftsProcessing);
  }

  // Taps

  @Nullable
  private static Row rowOf (View v) {
    Object data = v.getTag() instanceof ListItem ? ((ListItem) v.getTag()).getData() : null;
    return data instanceof Row ? (Row) data : null;
  }

  @Override
  public void onClick (View v) {
    final Row row = rowOf(v);
    if (row != null) {
      open(row);
    }
  }

  private void open (Row row) {
    if (row.isDraft()) {
      tdlib.ui().openChat(this, row.chatId, new TdlibUi.ChatOpenParameters().keepStack());
    } else {
      tdlib.ui().openScheduledMessage(this, row.messages.get(0));
    }
  }

  @Override
  public boolean onLongClick (View v) {
    final Row row = rowOf(v);
    if (row == null) {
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
    add.add(R.id.btn_xgramDraftsOpen, R.string.XgramDraftsOpen, R.drawable.baseline_forum_24, false, () -> open(row));
    if (row.isDraft()) {
      add.add(R.id.btn_xgramDraftsDelete, R.string.XgramDraftsDeleteDraft, R.drawable.baseline_delete_24, true, () -> deleteDraft(row));
    } else {
      add.add(R.id.btn_xgramDraftsSendNow, R.string.XgramDraftsSendNow, R.drawable.baseline_send_24, false, () -> setState(row, null));
      add.add(R.id.btn_xgramDraftsTime, R.string.XgramDraftsChangeTime, R.drawable.baseline_schedule_24, false, () -> changeTime(row));
      add.add(R.id.btn_xgramDraftsDelete, R.string.XgramDraftsDeleteScheduled, R.drawable.baseline_delete_24, true, () -> confirmDelete(row));
    }
    if (XgramExpressive.isEnabled()) {
      XgramR5Chat.showMenu(v, getThemeListeners(), entries);
      return true;
    }
    ids.add(R.id.btn_cancel);
    titles.add(Lang.getString(R.string.Cancel));
    colors.add(OptionColor.NORMAL);
    icons.add(R.drawable.baseline_cancel_24);
    showOptions(xgramTitleOf(row), toArray(ids), titles.toArray(new String[0]), toArray(colors), toArray(icons), (itemView, id) -> {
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

  /** Sends it now ({@code state} null), or at another time. */
  private void setState (Row row, @Nullable TdApi.MessageSchedulingState state) {
    for (TdApi.Message message : row.messages) {
      tdlib.send(new TdApi.EditMessageSchedulingState(message.chatId, message.id, state), (ok, error) -> {
        if (error != null) {
          UI.showError(error);
        }
        onScheduledChanged(row.chatId, true);
      });
    }
  }

  private void changeTime (Row row) {
    final TdApi.MessageSchedulingState old = row.messages.get(0).schedulingState;
    tdlib.ui().showScheduleOptions(this, row.chatId, false, (sendOptions, disableMarkdown) -> {
      TdApi.MessageSchedulingState state = sendOptions.schedulingState;
      if (state == null) {
        return;
      }
      if (state instanceof TdApi.MessageSchedulingStateSendAtDate && ((TdApi.MessageSchedulingStateSendAtDate) state).repeatPeriod == 0 &&
        old instanceof TdApi.MessageSchedulingStateSendAtDate && ((TdApi.MessageSchedulingStateSendAtDate) old).repeatPeriod > 0) {
        // A repeating message keeps repeating, as in the chat
        state = new TdApi.MessageSchedulingStateSendAtDate(((TdApi.MessageSchedulingStateSendAtDate) state).sendDate, ((TdApi.MessageSchedulingStateSendAtDate) old).repeatPeriod);
      }
      setState(row, state);
    }, null, null);
  }

  private void confirmDelete (Row row) {
    showOptions(Lang.getString(R.string.XgramDraftsDeleteScheduledConfirm), new int[] {R.id.btn_delete, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramDraftsDeleteScheduled), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.RED, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          tdlib.send(new TdApi.DeleteMessages(row.chatId, row.messageIds(), true), (ok, error) -> {
            if (error != null) {
              UI.showError(error);
            }
            onScheduledChanged(row.chatId, true);
          });
        }
        return true;
      });
  }

  /** Deleted with Undo; without Expressive design (no Undo there) it asks first. */
  private void deleteDraft (Row row) {
    if (!XgramExpressive.isEnabled()) {
      showOptions(Lang.getString(R.string.XgramDraftsDeleteDraftConfirm), new int[] {R.id.btn_delete, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.XgramDraftsDeleteDraft), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL},
        new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
          if (id == R.id.btn_delete) {
            delete(row);
          }
          return true;
        });
      return;
    }
    final Runnable picturesBack = delete(row);
    if (!XgramSnackbar.showUndo(Lang.getString(R.string.XgramDraftsDeleted), () -> {
      if (row.draft != null) {
        setDraft(row.chatId, row.draft);
      }
      picturesBack.run();
    })) {
      UI.showToast(R.string.XgramDraftsDeleted, Toast.LENGTH_SHORT);
    }
  }

  /** The draft's text and its pictures. Returns what puts the pictures back. */
  private Runnable delete (Row row) {
    if (row.draft != null) {
      setDraft(row.chatId, null);
    }
    return XgramPictureDrafts.delete(tdlib, row.chatId);
  }

  private void setDraft (long chatId, @Nullable TdApi.DraftMessage draft) {
    tdlib.send(new TdApi.SetChatDraftMessage(chatId, null, draft), (ok, error) -> {
      if (error != null) {
        UI.showError(error);
      }
      postRefresh();
    });
  }

  // Header menu

  @Override
  protected int getMenuId () {
    return isInForceTouchMode() ? 0 : R.id.menu_xgramDrafts;
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id == R.id.menu_xgramDrafts) {
      header.addMoreButton(menu, this);
    } else {
      super.fillMenuItems(id, header, menu);
    }
  }

  @Override
  protected void openMoreMenu () {
    showMore(new int[] {R.id.btn_xgramDraftsDeleteAll}, new String[] {Lang.getString(R.string.XgramDraftsDeleteAll)}, 0);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramDraftsDeleteAll) {
      showOptions(Lang.getString(R.string.XgramDraftsDeleteAllConfirm), new int[] {R.id.btn_delete, R.id.btn_cancel},
        new String[] {Lang.getString(R.string.XgramDraftsDeleteAll), Lang.getString(R.string.Cancel)},
        new int[] {OptionColor.RED, OptionColor.NORMAL},
        new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_delete) {
            // Only the drafts listed here: a hidden chat's stay, as nothing here says it has one
            for (ListItem item : adapter.getItems()) {
              if (item.getData() instanceof Row && ((Row) item.getData()).isDraft()) {
                delete((Row) item.getData());
              }
            }
          }
          return true;
        });
    }
  }
}
