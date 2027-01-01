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
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAccountChips;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramListStateView;
import com.fahadali.xgram.appearance.XgramM3Bars;
import com.fahadali.xgram.layout.XgramNavToolbar;
import com.fahadali.xgram.later.XgramLater;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGChat;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.ChatListListener;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.GlobalCountersListener;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.NotificationSettingsListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibChatList;
import org.thunderdog.challegram.telegram.TdlibContext;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingHolder;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.ListItemDiffUtilCallback;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.BaseView;
import org.thunderdog.challegram.widget.ForceTouchView;
import org.thunderdog.challegram.widget.SeparatorView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.collection.IntList;
import me.vkryl.core.collection.LongSet;
import tgx.td.ChatPosition;

/**
 * All accounts (side menu, with two accounts or more): the chats of every account in one list, the newest first, each
 * with its account's photo. Chips above it leave the unread ones or one account. A chat opens in its own account, and
 * Back leads here again. Swipes and the menu of a held chat are the chat list's, in the chat's account, and the search
 * looks in all of them.
 *
 * What a chat list leaves out isn't here either: the archive, hidden and snoozed chats, and those that wait in Requests.
 */
public final class XgramAllAccountsController extends RecyclerViewController<Void> implements View.OnClickListener, View.OnLongClickListener, BaseView.ActionListProvider, MoreDelegate, GlobalAccountListener, GlobalCountersListener, XgramHiddenChats.Listener, XgramLater.Listener {
  private static final int TYPE_LOADING = 1, TYPE_EMPTY = 2, TYPE_CHAT = 16; // and the account's id: a row belongs to one account
  private static final int PAGE = 60, SEARCH_LIMIT = 50;
  private static final long REFRESH_DELAY_MS = 200L, SEARCH_DELAY_MS = 300L, HIDDEN_REFRESH_DELAY_MS = 2000L, PATIENCE_MS = 2500L;
  /** notifyItemChanged payload: the item animator keeps the bound view instead of fading a new one in. */
  private static final Object REBIND = new Object();

  /** Whether the list says more than the account's own: with two accounts. */
  public static boolean isAvailable () {
    return XgramCrossAccountForward.otherAccounts(TdlibAccount.NO_ID).size() > 1;
  }

  /** A chat as the lists last had it, any account. */
  private static final class Entry {
    final Account account;
    final long chatId, order;

    Entry (Account account, long chatId, long order) {
      this.account = account;
      this.chatId = chatId;
      this.order = order;
    }
  }

  private SettingsAdapter adapter;
  private final Map<Integer, Account> accounts = new HashMap<>();
  private final List<Integer> accountIds = new ArrayList<>(); // the side menu's order
  private int limit = PAGE;
  /** Rows were left out for now: there is more to show, or to load. */
  private boolean hasMore;
  private boolean isBuilt;

  // The chips
  @Nullable private XgramAccountChips chips;
  private boolean onlyUnread;
  private int onlyAccountId = TdlibAccount.NO_ID;

  /** What is searched for; empty: nothing, the list is shown. */
  private String words = "";

  public XgramAllAccountsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramAllAccounts;
  }

  @Override
  public boolean xgramShowsOtherAccounts () {
    return true;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramAllAccounts);
  }

  // The chat list's look: the title in the bar, the chips under it on the bar's color, then one container with the chats

  @Override
  public boolean xgramAllowsLargeTitle () {
    return false;
  }

  @Override
  protected int getRecyclerBackground () {
    return XgramExpressive.isEnabled() ? ColorId.headerBackground : ColorId.filling;
  }

  @Override
  protected FrameLayout createFrameLayout (Context context) {
    return XgramExpressive.isEnabled() ? new XgramM3Bars.CornerFrameLayout(context) : super.createFrameLayout(context);
  }

  @Override
  protected View onCreateView (Context context) {
    final View view = super.onCreateView(context);
    final RecyclerView list = getRecyclerView();
    ViewSupport.setThemedBackground(list, ColorId.filling, this);
    if (view instanceof XgramM3Bars.CornerFrameLayout) {
      ((XgramM3Bars.CornerFrameLayout) view).setCornerAnchor(list);
      addThemeInvalidateListener(view); // the corners take the new app bar color on a theme switch
    }
    chips = new XgramAccountChips(context, this::setFilter);
    chips.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, XgramAccountChips.height(), Gravity.TOP));
    ViewSupport.setThemedBackground(chips, XgramExpressive.isEnabled() ? ColorId.headerBackground : ColorId.filling, this);
    addThemeInvalidateListener(chips);
    ((ViewGroup) view).addView(chips);
    Views.setTopMargin(list, XgramAccountChips.height());
    updateChips();
    return view;
  }

  /** The band of a playing song or a call moves the chips down with the list, not over them. */
  @Override
  protected boolean applyPlayerOffset (float factor, float top) {
    final boolean applied = super.applyPlayerOffset(factor, top);
    if (chips != null) {
      chips.setTranslationY(top);
    }
    return applied;
  }

  /** A swipe on the chips scrolls them back first. */
  @Override
  public boolean canSlideBackFrom (NavigationController navigationController, float x, float y) {
    if (chips != null) {
      final int top = Views.getLocationInWindow(chips)[1];
      if (y >= top && y < top + chips.getHeight() && chips.canScrollHorizontally(Lang.rtl() ? 1 : -1)) {
        return false;
      }
    }
    return super.canSlideBackFrom(navigationController, x, y);
  }

  private void updateChips () {
    if (chips != null) {
      final List<TdlibAccount> infos = new ArrayList<>();
      for (Integer accountId : accountIds) {
        infos.add(accounts.get(accountId).info);
      }
      chips.setAccounts(infos);
      chips.setFilter(onlyUnread, onlyAccountId);
    }
  }

  /** Expressive design: the chat list's hairline gap between rows, and its lines if they are on (Chat list). */
  private final class RowDecoration extends RecyclerView.ItemDecoration {
    private boolean isRow (int position) {
      return position >= 0 && position < adapter.getItemCount() && adapter.getItems().get(position).getId() == R.id.btn_xgramAllAccountsChat;
    }

    @Override
    public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
      outRect.set(0, 0, 0, view instanceof ChatView ? Screen.separatorSize() : 0);
    }

    @Override
    public void onDrawOver (@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
      if (!XgramSettings.instance().listLines()) {
        return;
      }
      final int color = XgramExpressive.color(XgramExpressive.OUTLINE_VARIANT), size = Math.max(1, Screen.dp(1f));
      for (int i = 0; i < parent.getChildCount(); i++) {
        final View view = parent.getChildAt(i);
        final int position = parent.getChildAdapterPosition(view);
        if (view instanceof ChatView && position != RecyclerView.NO_POSITION && isRow(position + 1)) {
          // As the chat list draws it: from where the text starts to 16dp before the end, in the gap of the rows
          final int start = ((ChatView) view).xgramSeparatorLeft(), end = Screen.dp(16f), width = view.getMeasuredWidth();
          final int top = view.getBottom() + Math.round(view.getTranslationY()) - (size - Screen.separatorSize()) / 2;
          c.drawRect(Lang.rtl() ? end : start, top, width - (Lang.rtl() ? start : end), top + size, Paints.fillingPaint(ColorUtils.alphaColor(MathUtils.clamp(view.getAlpha()), color)));
        }
      }
    }
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected SettingHolder initCustom (ViewGroup parent, int customViewType) {
        if (customViewType >= TYPE_CHAT) {
          final TdlibAccount account = TdlibManager.instance().account(customViewType - TYPE_CHAT);
          final XgramAccountChatView view = new XgramAccountChatView(parent.getContext(), account.tdlib(), account, () -> onlyAccountId == TdlibAccount.NO_ID);
          view.setOnClickListener(XgramAllAccountsController.this);
          view.setOnLongClickListener(XgramAllAccountsController.this);
          view.setPreviewActionListProvider(XgramAllAccountsController.this);
          addThemeInvalidateListener(view);
          return new SettingHolder(view);
        }
        final XgramListStateView view = new XgramListStateView(parent.getContext());
        view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(customViewType == TYPE_LOADING ? 240f : 320f)));
        if (customViewType == TYPE_LOADING) {
          view.setLoading(true, 38f);
        }
        return new SettingHolder(view);
      }

      @Override
      protected void setSeparatorOptions (ListItem item, int position, SeparatorView separatorView) {
        separatorView.setOffsets(XgramCommunityController.separatorLeft(), 0); // the rows' text start, as the chat list's
      }

      @Override
      protected void modifyCustom (SettingHolder holder, int position, ListItem item, int customViewType, View view, boolean isUpdate) {
        if (customViewType >= TYPE_CHAT) {
          ((XgramAccountChatView) view).requestMark();
          ((ChatView) view).setChat(((Entry) item.getData()).account.rowOf(item.getLongId()));
        } else if (customViewType == TYPE_EMPTY) {
          ((XgramListStateView) view).setEmpty(!words.isEmpty() ? R.drawable.baseline_search_24 : onlyUnread ? R.drawable.baseline_check_circle_24 : R.drawable.baseline_forum_24, null, Lang.getString(emptyText()));
        }
      }
    };
    recyclerView.setAdapter(adapter);
    if (XgramExpressive.isEnabled()) {
      XgramExpressive.detachListDecoration(recyclerView); // no cards: one container with the rows in it, as the chat list
      recyclerView.addItemDecoration(new RowDecoration(), 0);
    }
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView list, int dx, int dy) {
        final LinearLayoutManager manager = (LinearLayoutManager) list.getLayoutManager();
        if (hasMore && dy > 0 && manager != null && manager.findLastVisibleItemPosition() >= adapter.getItemCount() - 24) {
          loadMore();
        }
      }
    });
    if (!isInForceTouchMode()) {
      XgramChatSwipe.attach(this, recyclerView); // Settings › Chat list › Swipe a chat left
    }
    TdlibManager.instance().global().addAccountListener(this);
    TdlibManager.instance().global().addCountersListener(this);
    XgramHiddenChats.addListener(this);
    XgramLater.addListener(this);
    Settings.instance().addChatListModeListener(modeListener);
    syncAccounts();
    build();
  }

  @Override
  public void destroy () {
    super.destroy();
    TdlibManager.instance().global().removeAccountListener(this);
    TdlibManager.instance().global().removeCountersListener(this);
    XgramHiddenChats.removeListener(this);
    XgramLater.removeListener(this);
    Settings.instance().removeChatListModeListener(modeListener);
    for (Account account : accounts.values()) {
      account.stop();
    }
    accounts.clear();
    if (chips != null) {
      chips.performDestroy();
    }
  }

  @Override
  public void onFocus () {
    super.onFocus();
    if (!isInForceTouchMode()) {
      // Back from a chat of another account: this page's own account is the one in use again, as in a chat
      TdlibManager.instance().changePreferredAccountId(tdlib.id(), TdlibManager.SWITCH_REASON_CHAT_FOCUS);
      for (Account account : accounts.values()) {
        account.refreshIfWaiting(); // what changed under the chat, at once
      }
    }
  }

  // Slides in once the chats are there, as a chat list does; a slow answer holds it only a moment

  @Override
  public boolean needAsynchronousAnimation () {
    return !isBuilt;
  }

  @Override
  public long getAsynchronousAnimationTimeout (boolean fastAnimation) {
    return XgramExpressive.isEnabled() ? 150L : super.getAsynchronousAnimationTimeout(fastAnimation);
  }

  // The accounts

  /** One account's part of the list. Its chats come on its own TDLib thread; everything else is on the UI thread. */
  private final class Account implements ChatListListener, ChatListener, MessageListener, NotificationSettingsListener {
    final TdlibAccount info;
    final Tdlib tdlib;
    final TdlibChatList list;

    /** The chats to show; those older than {@link #complete} may still lack some between them. */
    List<Entry> entries = Collections.emptyList();
    long complete = Long.MAX_VALUE;
    boolean isLoaded, isAtEnd;
    /** What was asked for last isn't there yet. {@link #isLate}: it took too long, so nobody waits for it. */
    boolean isPending, isLate;
    private int loads;

    /** What the search found here, and whether more may still come. Answers to an earlier search are dropped. */
    List<Entry> results = Collections.emptyList();
    boolean isSearching;
    private int searches;

    private final Map<Long, TGChat> rows = new HashMap<>();
    /** Chats whose row is out of date (any thread). */
    private final Set<Long> dirty = ConcurrentHashMap.newKeySet();
    private volatile boolean isAllDirty;
    private final AtomicBoolean refreshPosted = new AtomicBoolean();
    private boolean isStopped;

    Account (TdlibAccount info) {
      this.info = info;
      this.tdlib = info.tdlib();
      this.list = tdlib.chatList(ChatPosition.CHAT_LIST_MAIN);
    }

    void start () {
      tdlib.incrementUiReferenceCount(); // stays awake while the page is there
      list.subscribeToUpdates(this);
      tdlib.listeners().subscribeForGlobalUpdates(this);
      load();
      collect(0); // what the app knows already, if Telegram takes long
    }

    void stop () {
      if (!isStopped) {
        isStopped = true;
        list.unsubscribeFromUpdates(this);
        tdlib.listeners().unsubscribeFromGlobalUpdates(this);
        for (TGChat row : rows.values()) {
          row.performDestroy();
        }
        rows.clear();
        tdlib.decrementUiReferenceCount();
      }
    }

    void load () {
      final boolean isForUnread = onlyUnread;
      final int load = ++loads;
      if (!isPending) {
        isPending = true;
        isLate = false;
      }
      tdlib.awaitInitialization(() -> list.loadAtLeast(chat -> isShown(chat, isForUnread), limit, () -> collect(load)));
      if (!isLate) {
        UI.post(() -> {
          if (!isStopped && isPending && !isLate) {
            isLate = true;
            build();
          }
        }, PATIENCE_MS);
      }
    }

    /** Whether its chats can be shown among the others'. */
    boolean isReady () {
      return isLoaded || isLate;
    }

    private boolean isShown (TdApi.Chat chat, boolean isForUnread) {
      if (isForUnread && !tdlib.canMarkAsRead(chat) && chat.unreadMentionCount == 0 && chat.unreadReactionCount == 0) {
        return false;
      }
      if (XgramSettings.instance().hideProxyChannel()) {
        final TdApi.ChatPosition position = ChatPosition.findPosition(chat, ChatPosition.CHAT_LIST_MAIN);
        if (position != null && position.source instanceof TdApi.ChatSourceMtprotoProxy) {
          return false;
        }
      }
      return !XgramHiddenChats.isHidden(tdlib, chat.id) && !XgramUndoDelete.isHidden(tdlib, chat.id) && !XgramLocalArchive.isArchived(tdlib, chat.id) &&
        !XgramLater.isChatHidden(tdlib, chat) && !XgramRequests.isRequest(tdlib, chat);
    }

    /** The list itself has only what is in Chats; the search finds archived chats too, and keeps what was deleted or left. */
    private boolean isFound (TdApi.Chat chat, boolean isForUnread) {
      return isShown(chat, isForUnread) && !tdlib.chatArchived(chat) && tdlib.chatAvailable(chat);
    }

    /** Newest first: Telegram's own order, a pinned chat by its last message. */
    private long orderOf (TdApi.Chat chat, @Nullable TdApi.ChatPosition position) {
      if (position != null && !position.isPinned && position.order != 0) {
        return position.order;
      }
      return (long) Math.max(chat.lastMessage != null ? chat.lastMessage.date : 0, chat.draftMessage != null ? chat.draftMessage.date : 0) << 32;
    }

    /** Any thread. {@code load}: that load is done, or can't be done now. 0: none, only what is there. */
    void collect (int load) {
      list.getChats(null, all -> {
        final boolean isForUnread = onlyUnread;
        final List<Entry> found = new ArrayList<>();
        long oldest = Long.MAX_VALUE;
        for (TdlibChatList.Entry entry : all) {
          final TdApi.ChatPosition position = ChatPosition.findPosition(entry.chat, ChatPosition.CHAT_LIST_MAIN);
          final long order = orderOf(entry.chat, position);
          if (position != null && !position.isPinned) {
            oldest = Math.min(oldest, order);
          }
          if (isShown(entry.chat, isForUnread)) {
            found.add(new Entry(this, entry.chat.id, order));
          }
        }
        final boolean isEnd = list.isEndReached();
        final long isCompleteFrom = isEnd ? 0 : oldest;
        UI.post(() -> {
          if (isStopped || isForUnread != onlyUnread) {
            return; // the chip was tapped meanwhile: its own answer comes
          }
          if (load != 0) {
            isLoaded = true;
            if (load == loads) {
              isPending = isLate = false;
            }
          }
          entries = found;
          complete = isCompleteFrom;
          isAtEnd = isEnd;
          build();
        });
      });
    }

    /** By name: first what the app knows, then what Telegram's server finds among this account's chats. */
    void search () {
      final int search = ++searches;
      final String query = words;
      isSearching = !query.isEmpty();
      if (!isSearching) {
        results = Collections.emptyList();
      } else {
        UI.post(() -> {
          if (!isStopped && search == searches && isSearching) { // no connection: a late answer still comes in
            isSearching = false;
            build();
          }
        }, PATIENCE_MS);
        // (what the word before found stays until there is an answer: no empty list between two letters)
        tdlib.send(new TdApi.SearchChats(query, null, SEARCH_LIMIT), (known, error) -> {
          final long[] chatIds = known != null ? known.chatIds : new long[0];
          onFound(search, chatIds, true);
          UI.post(() -> {
            if (!isStopped && search == searches) { // the server is asked once the typing rests
              searchOnServer(search, query, chatIds);
            }
          }, SEARCH_DELAY_MS);
        });
      }
    }

    private void searchOnServer (int search, String query, long[] known) {
      tdlib.send(new TdApi.SearchChatsOnServer(query, null, SEARCH_LIMIT), (more, error) -> {
        final LongSet all = new LongSet();
        for (long chatId : known) {
          all.add(chatId);
        }
        if (more != null) {
          for (long chatId : more.chatIds) {
            all.add(chatId);
          }
        }
        onFound(search, all.toArray(), false);
      });
    }

    private void onFound (int search, long[] chatIds, boolean isMore) {
      final boolean isForUnread = onlyUnread;
      final List<Entry> found = new ArrayList<>(chatIds.length);
      for (long chatId : chatIds) {
        final TdApi.Chat chat = tdlib.chat(chatId);
        if (chat != null && isFound(chat, isForUnread)) {
          found.add(new Entry(this, chatId, orderOf(chat, ChatPosition.findPosition(chat, ChatPosition.CHAT_LIST_MAIN))));
        }
      }
      UI.post(() -> {
        if (!isStopped && search == searches) {
          results = found;
          isSearching = isMore;
          build();
        }
      });
    }

    @Nullable
    TGChat rowOf (long chatId) {
      TGChat row = rows.get(chatId);
      if (row == null) {
        final TdApi.Chat chat = tdlib.chat(chatId);
        if (chat != null && !isStopped) {
          row = new TGChat(XgramAllAccountsController.this, tdlib, ChatPosition.CHAT_LIST_MAIN, chat, true);
          rows.put(chatId, row);
        }
      }
      return row;
    }

    /** Lets go of the rows that are out of date or gone; {@code changed} gets those. */
    void retire (Set<Entry> present, List<TGChat> retired, Set<TGChat> changed) {
      final boolean isAll = isAllDirty;
      isAllDirty = false;
      final Set<Long> chatIds = new HashSet<>();
      for (Entry entry : present) {
        if (entry.account == this) {
          chatIds.add(entry.chatId);
        }
      }
      for (Long chatId : new ArrayList<>(rows.keySet())) {
        final boolean isDirty = dirty.remove(chatId);
        if (isAll || isDirty || !chatIds.contains(chatId)) {
          final TGChat row = rows.remove(chatId);
          retired.add(row);
          changed.add(row);
        }
      }
      dirty.retainAll(chatIds); // marks for chats without a row: it is made from the chat as it is then
    }

    // Updates, any thread

    private void refresh () {
      if (refreshPosted.compareAndSet(false, true)) {
        UI.post(this::refreshIfWaiting, isBuilt && !isFocused() ? HIDDEN_REFRESH_DELAY_MS : REFRESH_DELAY_MS); // calmly under a chat
      }
    }

    void refreshIfWaiting () {
      if (refreshPosted.getAndSet(false) && !isStopped) {
        collect(0);
      }
    }

    private void mark (long chatId) {
      dirty.add(chatId);
      refresh();
    }

    void markAll () {
      isAllDirty = true;
      refresh();
    }

    @Override
    public void onChatListChanged (TdlibChatList chatList, @ChangeFlags int changeFlags) {
      refresh();
    }

    @Override
    public void onChatChanged (TdlibChatList chatList, TdApi.Chat chat, int index, Tdlib.ChatChange changeInfo) {
      mark(chat.id);
    }

    @Override
    public void onChatMoved (TdlibChatList chatList, TdApi.Chat chat, int fromIndex, int toIndex, Tdlib.ChatChange changeInfo) {
      mark(chat.id);
    }

    @Override
    public void onChatListItemChanged (TdlibChatList chatList, TdApi.Chat chat, @ItemChangeType int changeType) {
      mark(chat.id);
    }

    // A pinned chat keeps its place, so the list itself says nothing about these

    @Override
    public void onChatTopMessageChanged (long chatId, @Nullable TdApi.Message topMessage) {
      mark(chatId);
    }

    @Override
    public void onChatDraftMessageChanged (long chatId, @Nullable TdApi.DraftMessage draftMessage) {
      mark(chatId);
    }

    @Override
    public void onChatTitleChanged (long chatId, String title) {
      mark(chatId);
    }

    @Override
    public void onChatClientDataChanged (long chatId, @Nullable String clientData) {
      mark(chatId); // a passcode hides its text
    }

    @Override
    public void onChatBlockListChanged (long chatId, @Nullable TdApi.BlockList blockList) {
      mark(chatId);
    }

    @Override
    public void onChatReadInbox (long chatId, long lastReadInboxMessageId, int unreadCount, boolean availabilityChanged) {
      mark(chatId);
    }

    @Override
    public void onChatReadOutbox (long chatId, long lastReadOutboxMessageId) {
      mark(chatId);
    }

    @Override
    public void onChatMarkedAsUnread (long chatId, boolean isMarkedAsUnread) {
      mark(chatId);
    }

    @Override
    public void onChatUnreadMentionCount (long chatId, int unreadMentionCount, boolean availabilityChanged) {
      mark(chatId);
    }

    @Override
    public void onChatUnreadReactionCount (long chatId, int unreadReactionCount, boolean availabilityChanged) {
      mark(chatId);
    }

    @Override
    public void onChatUnreadPollVoteCount (long chatId, int unreadPollVoteCount, boolean availabilityChanged) {
      mark(chatId);
    }

    @Override
    public void onChatPhotoChanged (long chatId, @Nullable TdApi.ChatPhotoInfo photo) {
      mark(chatId);
    }

    @Override
    public void onChatEmojiStatusChanged (long chatId, @Nullable TdApi.EmojiStatus emojiStatus) {
      mark(chatId);
    }

    @Override
    public void onChatVideoChatChanged (long chatId, TdApi.VideoChat videoChat) {
      mark(chatId);
    }

    @Override
    public void onChatHasScheduledMessagesChanged (long chatId, boolean hasScheduledMessages) {
      mark(chatId);
    }

    @Override
    public void onChatDefaultDisableNotifications (long chatId, boolean defaultDisableNotifications) {
      mark(chatId);
    }

    @Override
    public void onXgramPicturesWaitingChanged (long chatId) {
      mark(chatId);
    }

    @Override
    public void onNotificationSettingsChanged (long chatId, TdApi.ChatNotificationSettings settings) {
      mark(chatId);
    }

    @Override
    public void onNotificationSettingsChanged (TdApi.NotificationSettingsScope scope, TdApi.ScopeNotificationSettings settings) {
      markAll();
    }

    @Override
    public void onNotificationGlobalSettingsChanged () {
      markAll();
    }

    // Only the last message shows in a row

    private void markIfLast (long chatId, long messageId) {
      final TdApi.Chat chat = tdlib.chat(chatId);
      if (chat != null && chat.lastMessage != null && chat.lastMessage.id == messageId) {
        mark(chatId);
      }
    }

    @Override
    public void onMessageSendSucceeded (TdApi.Message message, long oldMessageId) {
      mark(message.chatId);
    }

    @Override
    public void onMessageSendFailed (TdApi.Message message, long oldMessageId, TdApi.Error error) {
      mark(message.chatId);
    }

    @Override
    public void onMessageContentChanged (long chatId, long messageId, TdApi.MessageContent newContent) {
      markIfLast(chatId, messageId);
    }

    @Override
    public void onMessageEdited (long chatId, long messageId, int editDate, @Nullable TdApi.ReplyMarkup replyMarkup) {
      markIfLast(chatId, messageId);
    }

    @Override
    public void onMessageInteractionInfoChanged (long chatId, long messageId, @Nullable TdApi.MessageInteractionInfo interactionInfo) {
      markIfLast(chatId, messageId);
    }
  }

  private void syncAccounts () {
    final List<TdlibAccount> now = XgramCrossAccountForward.otherAccounts(TdlibAccount.NO_ID);
    accountIds.clear();
    for (TdlibAccount info : now) {
      accountIds.add(info.id);
      if (!accounts.containsKey(info.id)) {
        final Account account = new Account(info);
        accounts.put(info.id, account);
        account.start();
        account.search(); // added while something is searched for
      }
    }
    for (Integer accountId : new ArrayList<>(accounts.keySet())) {
      if (!accountIds.contains(accountId)) {
        accounts.remove(accountId).stop();
        if (onlyAccountId == accountId) {
          onlyAccountId = TdlibAccount.NO_ID;
        }
      }
    }
  }

  private void onAccountsChanged () {
    runOnUiThreadOptional(() -> {
      syncAccounts();
      build();
      updateChips();
    });
  }

  @Override
  public void onActiveAccountRemoved (TdlibAccount account, int position) {
    onAccountsChanged();
  }

  @Override
  public void onActiveAccountAdded (TdlibAccount account, int position) {
    onAccountsChanged();
  }

  @Override
  public void onActiveAccountMoved (TdlibAccount account, int fromPosition, int toPosition) {
    onAccountsChanged();
  }

  @Override
  public void onAccountProfileChanged (TdlibAccount account, TdApi.User profile, boolean isCurrent, boolean isLoaded) {
    onAccountLookChanged(account);
  }

  @Override
  public void onAccountProfilePhotoChanged (TdlibAccount account, boolean big, boolean isCurrent) {
    if (!big) {
      onAccountLookChanged(account);
    }
  }

  /** Its photo or name, on the chips and the rows. */
  private void onAccountLookChanged (TdlibAccount account) {
    runOnUiThreadOptional(() -> {
      if (chips != null) {
        chips.updateLooks();
      }
      final RecyclerView list = getRecyclerView();
      for (int i = 0; list != null && i < list.getChildCount(); i++) {
        if (list.getChildAt(i) instanceof XgramAccountChatView) {
          ((XgramAccountChatView) list.getChildAt(i)).requestMark();
        }
      }
    });
  }

  private void refresh (int accountId) {
    runOnUiThreadOptional(() -> {
      final Account account = accounts.get(accountId);
      if (account != null) {
        account.refresh();
      }
    });
  }

  @Override
  public void onHiddenChatsChanged (int accountId, long[] chatIds) {
    refresh(accountId);
  }

  @Override
  public void onLaterChanged (int accountId, long[] chatIds, int events) {
    runOnUiThreadOptional(() -> {
      final Account account = accounts.get(accountId);
      if (account != null) {
        account.markAll(); // the bell on the row too
      }
    });
  }

  // What is unread, on the chips

  @Override
  public void onUnreadCountersChanged (Tdlib tdlib, @NonNull TdApi.ChatList chatList, int count, boolean isMuted) {
    updateCounts();
  }

  @Override
  public void onBadgeSettingsChanged () {
    updateCounts();
  }

  private void updateCounts () {
    runOnUiThreadOptional(() -> {
      if (chips != null) {
        chips.updateCounts();
      }
    });
  }

  private final Settings.ChatListModeChangeListener modeListener = newMode -> runOnUiThreadOptional(() -> {
    for (Account account : accounts.values()) {
      account.markAll(); // one, two or three lines
    }
  });

  // The list

  private List<Account> shownAccounts () {
    final List<Account> shown = new ArrayList<>();
    for (Integer accountId : accountIds) {
      if (onlyAccountId == TdlibAccount.NO_ID || onlyAccountId == accountId) {
        shown.add(accounts.get(accountId));
      }
    }
    return shown;
  }

  private void loadMore () {
    hasMore = false; // until they are there
    limit += PAGE;
    for (Account account : shownAccounts()) {
      if (account.isAtEnd) {
        account.collect(0);
      } else {
        account.load();
      }
    }
  }

  private int emptyText () {
    return !words.isEmpty() ? R.string.NothingFound : onlyUnread ? R.string.NoUnreadChats : R.string.NoChats;
  }

  private void build () {
    if (adapter == null || isDestroyed()) {
      return;
    }
    final List<ListItem> items = new ArrayList<>();
    boolean isReady = true, isMore = false, isPending = false, isWaiting = false;
    long complete = 0; // from here on no account lacks a chat
    final List<Entry> entries = new ArrayList<>();
    for (Account account : shownAccounts()) {
      isPending |= account.isPending;
      isWaiting |= account.isPending && !account.isLate;
      isMore |= !account.isAtEnd;
      if (!account.isReady()) {
        isReady = false;
        continue;
      }
      entries.addAll(account.entries);
      if (!account.isAtEnd && (account.isPending ? !account.isLate : account.entries.size() >= limit)) {
        complete = Math.max(complete, account.complete); // one that couldn't load as much holds nobody up
      }
    }
    if (!isReady && !isBuilt) {
      entries.clear(); // all of them at once; one that is added later comes in when it has its chats
    }
    Collections.sort(entries, (a, b) -> Long.compare(b.order, a.order));
    int count = 0;
    while (count < entries.size() && count < limit && entries.get(count).order >= complete) {
      count++;
    }
    isMore |= count < entries.size();
    List<Entry> shown = entries.subList(0, count);
    if (!words.isEmpty()) { // the search, whatever the list itself has loaded
      shown = new ArrayList<>();
      isPending = isMore = false;
      for (Account account : shownAccounts()) {
        for (Entry entry : account.results) {
          final TdApi.Chat chat = account.tdlib.chat(entry.chatId);
          if (chat != null && account.isFound(chat, onlyUnread)) { // hidden, archived, deleted, left or read since
            shown.add(entry);
          }
        }
        isPending |= account.isSearching;
      }
      Collections.sort(shown, (a, b) -> Long.compare(b.order, a.order));
    }

    if (!shown.isEmpty()) {
      final boolean needSeparators = !XgramExpressive.isEnabled(); // Expressive: RowDecoration
      for (int i = 0; i < shown.size(); i++) {
        final Entry entry = shown.get(i);
        if (i > 0 && needSeparators) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR).setLongId(entry.chatId).setData(entry));
        }
        items.add(new ListItem(ListItem.TYPE_CUSTOM - (TYPE_CHAT + entry.account.info.id), R.id.btn_xgramAllAccountsChat).setLongId(entry.chatId).setData(entry));
      }
    } else if (isPending) { // Unread: it still looks further down
      items.add(XgramExpressive.isEnabled() ? new ListItem(ListItem.TYPE_CUSTOM - TYPE_LOADING) : new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.LoadingMessageSeen));
    } else {
      items.add(XgramExpressive.isEnabled() ? new ListItem(ListItem.TYPE_CUSTOM - TYPE_EMPTY, 0, 0, emptyText()) : new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, emptyText()));
    }
    hasMore = isMore && !isWaiting;

    final Set<Entry> present = new HashSet<>(shown);
    final List<TGChat> retired = new ArrayList<>();
    final Set<TGChat> changed = new HashSet<>();
    for (Account account : accounts.values()) {
      account.retire(present, retired, changed);
    }
    final Set<Long> changedChats = new HashSet<>();
    for (TGChat row : changed) {
      changedChats.add(row.getChatId());
    }
    if (adapter.getItems().isEmpty()) {
      adapter.setItems(items, false);
    } else {
      final List<ListItem> old = new ArrayList<>(adapter.getItems());
      final DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new ListItemDiffUtilCallback(old, items) {
        @Override
        public boolean areItemsTheSame (ListItem a, ListItem b) {
          return a.getViewType() == b.getViewType() && a.getId() == b.getId() && a.getLongId() == b.getLongId() && a.getStringResource() == b.getStringResource() &&
            (a.getData() == null) == (b.getData() == null) && (a.getData() == null || ((Entry) a.getData()).account == ((Entry) b.getData()).account);
        }

        @Override
        public boolean areContentsTheSame (ListItem a, ListItem b) {
          return a.getId() != R.id.btn_xgramAllAccountsChat || !changedChats.contains(a.getLongId());
        }

        @Override
        public Object getChangePayload (int oldItemPosition, int newItemPosition) {
          return REBIND;
        }
      });
      adapter.getItems().clear();
      adapter.getItems().addAll(items);
      diff.dispatchUpdatesTo(adapter);
    }
    for (TGChat row : retired) {
      row.performDestroy();
    }
    if (isReady) {
      isBuilt = true;
      executeScheduledAnimation(); // the chats are in: start the slide if it was waiting for them
    }
  }

  private void setFilter (boolean onlyUnread, int onlyAccountId) {
    final boolean isUnreadChanged = this.onlyUnread != onlyUnread;
    this.onlyUnread = onlyUnread;
    this.onlyAccountId = onlyAccountId;
    limit = PAGE;
    if (isUnreadChanged) {
      for (Account account : accounts.values()) {
        account.load();
        account.collect(0); // what is there at once, what is further down when it is loaded
      }
    } else {
      build();
      for (Account account : shownAccounts()) {
        account.load();
      }
    }
    final RecyclerView list = getRecyclerView();
    for (int i = 0; i < list.getChildCount(); i++) {
      list.getChildAt(i).invalidate(); // the account's photo comes or goes
    }
    list.scrollToPosition(0);
    if (!words.isEmpty() && isUnreadChanged) {
      for (Account account : accounts.values()) {
        account.search();
      }
    }
  }

  // Taps

  @Nullable
  private static Entry entryOf (View v) {
    return v.getTag() instanceof ListItem && ((ListItem) v.getTag()).getData() instanceof Entry ? (Entry) ((ListItem) v.getTag()).getData() : null;
  }

  @Override
  public void onClick (View v) {
    final Entry entry = entryOf(v);
    if (entry != null) {
      final Tdlib owner = entry.account.tdlib;
      // Its own account, from there on: Telegram X follows the chat in front (TdlibUi, MessagesController.onFocus)
      owner.ui().openChat(owner == tdlib ? this : new TdlibContext(context, owner), entry.chatId, new TdlibUi.ChatOpenParameters().keepStack());
    }
  }

  // Holding a chat: the chat list's own menus, in the chat's account

  private static final TdApi.MessageSource SOURCE = new TdApi.MessageSourceChatList();

  @Override
  public boolean onLongClick (View v) {
    final Entry entry = entryOf(v);
    if (entry == null || isInForceTouchMode()) {
      return false;
    }
    entry.account.tdlib.ui().showChatOptions(this, ChatPosition.CHAT_LIST_MAIN, entry.chatId, null, SOURCE, false, false, null);
    return true;
  }

  @Override
  public ForceTouchView.ActionListener onCreateActions (View v, ForceTouchView.ForceTouchContext context, IntList ids, IntList icons, StringList strings, ViewController<?> target) {
    final Entry entry = entryOf(v);
    return entry != null ? entry.account.tdlib.ui().createSimpleChatActions(this, ChatPosition.CHAT_LIST_MAIN, entry.chatId, null, SOURCE, ids, icons, strings, true, false, false, null) : null;
  }

  // The app bar: search, and everything read

  @Override
  protected int getMenuId () {
    return isInForceTouchMode() ? 0 : R.id.menu_xgramAllAccounts;
  }

  @Override
  protected int getSearchMenuId () {
    return R.id.menu_clear;
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id == R.id.menu_xgramAllAccounts) {
      header.addSearchButton(menu, this);
      header.addMoreButton(menu, this);
    } else {
      super.fillMenuItems(id, header, menu);
    }
  }

  @Override
  protected void openMoreMenu () {
    showMore(new int[] {R.id.btn_xgramAllAccountsRead, R.id.btn_xgramNavManageAccounts}, new String[] {Lang.getString(R.string.ReadAllChats), Lang.getString(R.string.XgramNavAccountsManage)}, 0);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramAllAccountsRead) {
      readAll();
    } else if (id == R.id.btn_xgramNavManageAccounts) {
      XgramNavToolbar.showManageAccounts(this);
    }
  }

  /** Every chat of the accounts that are shown, once it is confirmed: their names say which. */
  private void readAll () {
    final List<Account> shown = shownAccounts();
    final StringBuilder names = new StringBuilder();
    for (Account account : shown) {
      names.append(names.length() > 0 ? ", " : "").append(XgramCrossAccountForward.accountName(account.info));
    }
    showOptions(Lang.getString(R.string.ReadAllChatsInfo) + "\n\n" + names, new int[] {R.id.btn_xgramAllAccountsRead, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.ReadAllChats), Lang.getString(R.string.Cancel)}, null, new int[] {Config.ICON_MARK_AS_READ, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_xgramAllAccountsRead) {
          final AtomicInteger left = new AtomicInteger(shown.size()), read = new AtomicInteger();
          for (Account account : shown) {
            account.tdlib.readAllChats(ChatPosition.CHAT_LIST_MAIN, count -> {
              read.addAndGet(count);
              if (left.decrementAndGet() == 0) {
                UI.showToast(Lang.plural(R.string.ReadAllChatsDone, read.get()), Toast.LENGTH_SHORT);
              }
            });
          }
        }
        return true;
      });
  }

  // Search, in every account at once (or in the chosen one)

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
      for (Account account : accounts.values()) {
        account.search();
      }
      build();
      getRecyclerView().scrollToPosition(0);
    }
  }
}
