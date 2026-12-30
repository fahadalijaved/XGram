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
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramListStateView;
import com.fahadali.xgram.appearance.XgramM3Bars;
import com.fahadali.xgram.appearance.XgramTopicFilterChips;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.ChatHeaderView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.ProgressComponentView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.vkryl.core.collection.IntList;

/**
 * Topic list of a forum supergroup, shown when the forum is opened in "view as topics" mode.
 */
public final class ForumTopicsController extends RecyclerViewController<ForumTopicsController.Arguments> implements
  ForumTopicList.Listener, ChatHeaderView.Callback, MoreDelegate, View.OnClickListener, View.OnLongClickListener {

  public static class Arguments {
    public final TdApi.Chat chat;

    public Arguments (TdApi.Chat chat) {
      this.chat = chat;
    }
  }

  private TdApi.Chat chat;
  private ForumTopicList list;
  private ChatHeaderView headerCell;
  private TopicsAdapter adapter;
  private final Map<Integer, TGForumTopic> rows = new HashMap<>();

  public ForumTopicsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramForumTopics;
  }

  @Override
  public long getChatId () {
    return getArgumentsStrict().chat.id;
  }

  @Override
  public CharSequence getName () {
    return chat != null ? tdlib.chatTitle(chat) : Lang.getString(R.string.XgramTopics);
  }

  @Override
  public View getCustomHeaderCell () {
    return headerCell;
  }

  @Override
  protected int getMenuId () {
    return R.id.menu_xgramTopics;
  }

  @Override
  protected int getSearchMenuId () {
    return R.id.menu_clear;
  }

  @Override
  public void fillMenuItems (int id, org.thunderdog.challegram.navigation.HeaderView header, android.widget.LinearLayout menu) {
    if (id == R.id.menu_xgramTopics) {
      if (XgramExpressive.isEnabled()) {
        // XGram M3E: a filled "Done" leaves the reorder mode (shown only then, in the search button's place)
        xgramDoneButton = new com.fahadali.xgram.appearance.XgramR5Lists.PillButton(context());
        xgramDoneButton.setPrimary(true);
        xgramDoneButton.setText(Lang.getString(R.string.XgramR6B2TopicsDone));
        xgramDoneButton.setOnClickListener(v -> {
          if (reorderMode) {
            onMoreItemPressed(R.id.btn_xgramReorderTopics);
          }
        });
        android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f));
        params.gravity = Gravity.CENTER_VERTICAL;
        params.leftMargin = params.rightMargin = Screen.dp(4f);
        xgramDoneButton.setLayoutParams(params);
        addThemeInvalidateListener(xgramDoneButton);
        menu.addView(xgramDoneButton);
      }
      header.addSearchButton(menu, this);
      header.addMoreButton(menu, this);
      xgramSearchButton = menu.findViewById(R.id.menu_btn_search);
      xgramUpdateReorderChrome(false);
    } else if (id == R.id.menu_xgramTopicsSelected) {
      final int color = getSelectHeaderIconColorId();
      header.addButton(menu, R.id.btn_xgramTopicRead, R.drawable.baseline_done_all_24, color, this, Screen.dp(52f));
      header.addButton(menu, R.id.btn_xgramTopicMute, R.drawable.baseline_notifications_off_24, color, this, Screen.dp(52f));
      header.addButton(menu, R.id.btn_xgramTopicClose, R.drawable.baseline_lock_24, color, this, Screen.dp(52f));
      header.addButton(menu, R.id.btn_xgramTopicDelete, R.drawable.baseline_delete_24, color, this, Screen.dp(52f));
      xgramUpdateSelectButtons();
    } else {
      super.fillMenuItems(id, header, menu);
    }
  }

  // Several topics at once, as in the chat list: hold a topic › Select, then tap more. The app bar has the actions.

  private final java.util.LinkedHashSet<Integer> selectedTopics = new java.util.LinkedHashSet<>();

  @Override
  protected int getSelectMenuId () {
    return R.id.menu_xgramTopicsSelected;
  }

  private void toggleSelected (TdApi.ForumTopic topic) {
    final int forumTopicId = topic.info.forumTopicId;
    final boolean selected = selectedTopics.add(forumTopicId);
    if (!selected) {
      selectedTopics.remove(forumTopicId);
    }
    ForumTopicView view = findTopicView(forumTopicId);
    if (view != null) {
      view.xgramSetSelected(selected, true);
    }
    onSelectionChanged();
  }

  private void onSelectionChanged () {
    if (selectedTopics.isEmpty()) {
      closeSelectMode();
    } else if (inSelectMode()) {
      setSelectedCount(selectedTopics.size());
      xgramUpdateSelectButtons();
    } else {
      openSelectMode(selectedTopics.size());
      xgramUpdateSelectButtons();
    }
  }

  /** The selected topics that are still in the list. */
  private List<TdApi.ForumTopic> selection () {
    final List<TdApi.ForumTopic> result = new ArrayList<>(selectedTopics.size());
    if (list != null) {
      for (int i = 0; i < list.size(); i++) {
        TdApi.ForumTopic topic = list.get(i);
        if (selectedTopics.contains(topic.info.forumTopicId)) {
          result.add(topic);
        }
      }
    }
    return result;
  }

  private boolean canClose (TdApi.ForumTopic topic) {
    return !topic.info.isHidden && !tdlib.xgramIsBotForum(chat.id) && (topic.info.isOutgoing || XgramForums.canManageTopics(tdlib, chat.id));
  }

  /** Each action shows while every selected topic can take it; mute and close turn to their opposites when all are. */
  private void xgramUpdateSelectButtons () {
    if (headerView == null || chat == null) {
      return;
    }
    boolean anyUnread = false, allMuted = true, canClose = true, allClosed = true, canDelete = true;
    for (TdApi.ForumTopic topic : selection()) {
      anyUnread |= topic.unreadCount > 0 || topic.unreadMentionCount > 0 || topic.unreadReactionCount > 0 || topic.unreadPollVoteCount > 0;
      allMuted &= XgramForums.isTopicMuted(tdlib, chat.id, topic);
      canClose &= canClose(topic);
      allClosed &= topic.info.isClosed;
      canDelete &= XgramForums.canDeleteTopic(tdlib, chat.id, topic);
    }
    final int menuId = R.id.menu_xgramTopicsSelected;
    headerView.updateButton(menuId, R.id.btn_xgramTopicRead, anyUnread ? View.VISIBLE : View.GONE, 0);
    headerView.updateButton(menuId, R.id.btn_xgramTopicMute, View.VISIBLE, allMuted ? R.drawable.baseline_notifications_24 : R.drawable.baseline_notifications_off_24);
    headerView.updateButton(menuId, R.id.btn_xgramTopicClose, canClose ? View.VISIBLE : View.GONE, allClosed ? R.drawable.baseline_lock_open_24 : R.drawable.baseline_lock_24);
    headerView.updateButton(menuId, R.id.btn_xgramTopicDelete, canDelete ? View.VISIBLE : View.GONE, 0);
  }

  @Override
  public void onMenuItemPressed (int id, View view) {
    final List<TdApi.ForumTopic> topics = inSelectMode() ? selection() : java.util.Collections.emptyList();
    if (topics.isEmpty()) {
      super.onMenuItemPressed(id, view);
      return;
    }
    if (id == R.id.btn_xgramTopicRead) {
      for (TdApi.ForumTopic topic : topics) {
        XgramForums.markTopicAsRead(tdlib, chat.id, topic);
      }
      closeSelectMode();
    } else if (id == R.id.btn_xgramTopicMute) {
      boolean allMuted = true;
      for (TdApi.ForumTopic topic : topics) {
        allMuted &= XgramForums.isTopicMuted(tdlib, chat.id, topic);
      }
      for (TdApi.ForumTopic topic : topics) {
        if (XgramForums.isTopicMuted(tdlib, chat.id, topic) == allMuted) {
          XgramForums.setTopicMuted(tdlib, chat.id, topic, !allMuted);
        }
      }
      closeSelectMode();
    } else if (id == R.id.btn_xgramTopicClose) {
      boolean allClosed = true;
      for (TdApi.ForumTopic topic : topics) {
        allClosed &= topic.info.isClosed;
      }
      for (TdApi.ForumTopic topic : topics) {
        if (topic.info.isClosed == allClosed && canClose(topic)) {
          tdlib.send(new TdApi.ToggleForumTopicIsClosed(chat.id, topic.info.forumTopicId, !allClosed), tdlib.typedOkHandler());
        }
      }
      closeSelectMode();
    } else if (id == R.id.btn_xgramTopicDelete) {
      if (topics.size() == 1) {
        XgramForums.confirmDeleteTopic(this, chat, topics.get(0));
        return;
      }
      showConfirm(Lang.getString(R.string.XgramDeleteTopicsConfirm, String.valueOf(topics.size())), Lang.getString(R.string.XgramDeleteTopics), R.drawable.baseline_delete_24, OptionColor.RED, () -> {
        for (TdApi.ForumTopic topic : topics) {
          if (XgramForums.canDeleteTopic(tdlib, chat.id, topic)) {
            XgramForums.deleteTopic(tdlib, chat.id, topic.info.forumTopicId);
          }
        }
        if (inSelectMode()) {
          closeSelectMode();
        }
      });
    } else {
      super.onMenuItemPressed(id, view);
    }
  }

  @Override
  protected void xgramOnSelectModeClosing () {
    super.xgramOnSelectModeClosing();
    clearSelection(); // the checks leave with the app bar's fade
  }

  @Override
  protected void onEnterSelectMode () {
    super.onEnterSelectMode();
    updateNewTopicButton(true);
  }

  @Override
  public void onLeaveSelectMode () {
    super.onLeaveSelectMode();
    clearSelection();
    updateNewTopicButton(true);
  }

  private void clearSelection () {
    selectedTopics.clear();
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView != null) {
      for (int i = 0; i < recyclerView.getChildCount(); i++) {
        View child = recyclerView.getChildAt(i);
        if (child instanceof ForumTopicView) {
          ((ForumTopicView) child).xgramSetSelected(false, true);
        }
      }
    }
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (inSelectMode()) {
      if (commit) {
        closeSelectMode();
      }
      return true;
    }
    return super.performOnBackPressed(fromTop, commit);
  }

  // XGram M3E: reorder mode. The app bar shows a filled "Done" (the search button steps aside), the pinned topics a
  // trailing drag handle; both spring in and out.

  private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramR5Lists.PillButton xgramDoneButton;
  private @androidx.annotation.Nullable View xgramSearchButton;

  private boolean xgramShowsHandle (@androidx.annotation.Nullable TdApi.ForumTopic topic) {
    return reorderMode && searchResults == null && topic != null && topic.isPinned && !topic.info.isHidden;
  }

  private void xgramUpdateReorderChrome (boolean animated) {
    updateNewTopicButton(animated);
    if (!XgramExpressive.isEnabled()) {
      return;
    }
    final boolean reduce = com.fahadali.xgram.appearance.XgramMotion.reduce();
    if (xgramDoneButton != null) {
      final boolean show = reorderMode;
      xgramDoneButton.animate().cancel();
      if (show && xgramDoneButton.getVisibility() != View.VISIBLE) {
        xgramDoneButton.setVisibility(View.VISIBLE);
        if (animated && !reduce) {
          xgramDoneButton.setAlpha(0f);
          xgramDoneButton.setScaleX(.8f);
          xgramDoneButton.setScaleY(.8f);
          xgramDoneButton.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setInterpolator(com.fahadali.xgram.appearance.XgramAppMotion.spring(XgramExpressive.SPATIAL_FAST))
            .setDuration(com.fahadali.xgram.appearance.XgramAppMotion.springDuration(XgramExpressive.SPATIAL_FAST))
            .start();
        } else {
          xgramDoneButton.setAlpha(1f);
          xgramDoneButton.setScaleX(1f);
          xgramDoneButton.setScaleY(1f);
        }
      } else if (!show) {
        xgramDoneButton.setVisibility(View.GONE);
      }
    }
    if (xgramSearchButton != null) {
      final int visibility = reorderMode ? View.GONE : View.VISIBLE;
      if (xgramSearchButton.getVisibility() != visibility) {
        xgramSearchButton.setVisibility(visibility);
      }
    }
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView != null) {
      for (int i = 0; i < recyclerView.getChildCount(); i++) {
        View child = recyclerView.getChildAt(i);
        if (child instanceof ForumTopicView) {
          ((ForumTopicView) child).xgramSetReorderHandle(xgramShowsHandle(((ForumTopicView) child).getForumTopic()), animated);
        }
      }
    }
  }

  // Search: topics matching the query, from the server. List updates pause meanwhile.

  private @androidx.annotation.Nullable List<TdApi.ForumTopic> searchResults;
  private String searchQuery = "";

  @Override
  protected void onSearchInputChanged (String query) {
    super.onSearchInputChanged(query);
    String trimmed = query.trim();
    if (trimmed.equals(searchQuery)) {
      return;
    }
    searchQuery = trimmed;
    cancelPendingSearch();
    if (trimmed.isEmpty() && !hasTopicFilter()) {
      searchingTopics = false;
      setSearchResults(null);
      if (messageSearch != null) {
        messageSearch.setQuery(""); // with a "From" filter on: everything that person wrote
      }
      return;
    }
    // Only once typing pauses: a request per key ended in FLOOD_WAIT, and only the last query's results are shown.
    scheduleSearch(trimmed, SEARCH_DELAY_MS);
  }

  private static final long SEARCH_DELAY_MS = 350;
  private @androidx.annotation.Nullable Runnable pendingSearch;

  private void scheduleSearch (String query, long delay) {
    cancelPendingSearch();
    Runnable search = () -> {
      pendingSearch = null;
      searchTopics(query, null);
      if (query.equals(searchQuery) && inSearchMode() && !hasTopicFilter()) {
        ensureMessageSearch().setQuery(query);
      }
    };
    pendingSearch = search;
    tdlib.ui().postDelayed(search, delay);
  }

  private void cancelPendingSearch () {
    if (pendingSearch != null) {
      tdlib.ui().removeCallbacks(pendingSearch);
      pendingSearch = null;
    }
  }

  /** @param after the page before this one: with a filter on, its end asks for more (null: the first page). */
  private void searchTopics (String query, @androidx.annotation.Nullable TdApi.ForumTopics after) {
    if (isDestroyed() || !query.equals(searchQuery) || !inSearchMode() || (query.isEmpty() && !hasTopicFilter())) {
      return;
    }
    long floodWait = XgramTopicFlood.waitMs(tdlib);
    if (floodWait > 0) {
      if (after == null) {
        scheduleSearch(query, floodWait);
      }
      return;
    }
    final int state = filterState;
    final long iconId = filterIconId;
    if (after != null) {
      moreFiltered = null;
      setSearchingTopics(true);
    }
    // Closed topics are few, so the server picks them out. Asked for the open ones it leaves most of them out (only General
    // came back in a group where every topic is open): those come from the plain list, without the closed ones.
    tdlib.send(new TdApi.GetForumTopics(chat.id, query, iconId, state == XgramTopicFilterChips.STATE_CLOSED, false,
      after != null ? after.nextOffsetDate : 0, after != null ? after.nextOffsetMessageId : 0, after != null ? after.nextOffsetForumTopicId : 0, 100), (topics, error) -> runOnUiThreadOptional(() -> {
      if (!query.equals(searchQuery) || state != filterState || iconId != filterIconId || !inSearchMode()) {
        return;
      }
      if (after != null) {
        addFilteredTopics(topics, error);
        return;
      }
      if (topics == null) {
        long delay = XgramTopicFlood.onError(tdlib, error, 0);
        if (XgramTopicFlood.waitMs(tdlib) > 0) {
          // Asked to wait: the same query goes again then, the results shown so far stay meanwhile.
          scheduleSearch(query, delay);
          return;
        }
      }
      List<TdApi.ForumTopic> results = new ArrayList<>();
      filteredSeen.clear();
      if (topics != null) {
        for (TdApi.ForumTopic topic : topics.topics) {
          filteredSeen.add(topic.info.forumTopicId);
          if (matchesFilterState(topic)) {
            results.add(XgramForums.normalizeUnread(tdlib, topic));
          }
        }
      }
      searchingTopics = false;
      moreFiltered = hasTopicFilter() && hasMore(topics) && filteredSeen.size() < topics.totalCount ? topics : null;
      setSearchResults(results);
    }));
  }

  // Filters of the topic search, as Telegram's: only open or only closed topics, and only those with one of the icons
  // this group uses most. A row of chips under the search field; they work with or without a text. They look at topics
  // alone, so messages and members step aside while one is on.

  private @androidx.annotation.Nullable XgramTopicFilterChips filterChips;
  /** The chips are there: from the start of the search until it has closed. */
  private boolean filtersShown;
  private int filterState = XgramTopicFilterChips.STATE_ALL;
  private long filterIconId;
  /** A filter was chosen (or the end of its list reached) and its topics are on their way. */
  private boolean searchingTopics;
  /** The last page of a filter's topics, when there are more. */
  private @androidx.annotation.Nullable TdApi.ForumTopics moreFiltered;
  /** Every topic the pages of a filter brought, also those it leaves out: a page with nothing new is the end. */
  private final java.util.Set<Integer> filteredSeen = new java.util.HashSet<>();
  private static final int FILTER_ICONS = 12;
  private static final long FILTER_DELAY_MS = 150;

  private boolean hasTopicFilter () {
    return filterState != XgramTopicFilterChips.STATE_ALL || filterIconId != 0;
  }

  private boolean matchesFilterState (TdApi.ForumTopic topic) {
    return switch (filterState) {
      case XgramTopicFilterChips.STATE_OPEN -> !topic.info.isClosed;
      case XgramTopicFilterChips.STATE_CLOSED -> topic.info.isClosed;
      default -> true;
    };
  }

  private static boolean hasMore (@androidx.annotation.Nullable TdApi.ForumTopics topics) {
    return topics != null && topics.topics.length > 0 && (topics.nextOffsetDate != 0 || topics.nextOffsetMessageId != 0 || topics.nextOffsetForumTopicId != 0);
  }

  private void showFilterChips () {
    final CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView == null || !(recyclerView.getParent() instanceof ViewGroup) || tdlib.xgramIsBotForum(chat.id)) {
      return; // Telegram filters the topics of groups only
    }
    if (filterChips == null) {
      filterChips = new XgramTopicFilterChips(recyclerView.getContext(), tdlib, this::onTopicFilterChanged);
      filterChips.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, XgramTopicFilterChips.height(), Gravity.TOP));
      org.thunderdog.challegram.support.ViewSupport.setThemedBackground(filterChips, XgramExpressive.isEnabled() ? ColorId.headerBackground : ColorId.filling, this);
      addThemeInvalidateListener(filterChips);
      ((ViewGroup) recyclerView.getParent()).addView(filterChips);
      XgramForums.popularIcons(tdlib, chat.id, FILTER_ICONS, stickers -> {
        if (!isDestroyed() && filterChips != null) {
          filterChips.setIcons(stickers);
        }
      });
    }
    filterChips.setVisibility(View.VISIBLE);
    filtersShown = true;
    updateTopBars();
    applyFiltersFactor(getSearchTransformFactor());
  }

  private void hideFilterChips () {
    if (filtersShown) {
      filtersShown = false;
      filterChips.setVisibility(View.GONE);
      getRecyclerView().setTranslationY(0f);
      updateTopBars();
    }
  }

  /** The list makes room for the chips with the search's own fade: at 0 it is where it was without them. */
  private void applyFiltersFactor (float factor) {
    if (filtersShown) {
      final float clamped = Math.max(0f, Math.min(1f, factor));
      filterChips.setAlpha(clamped);
      final CustomRecyclerView recyclerView = getRecyclerView();
      recyclerView.setTranslationY(-XgramTopicFilterChips.height() * (1f - clamped));
      if (recyclerView.getParent() instanceof View) {
        ((View) recyclerView.getParent()).invalidate(); // it draws the list's rounded corners where the list is
      }
    }
  }

  @Override
  protected void applySearchTransformFactor (float factor, boolean isOpening) {
    super.applySearchTransformFactor(factor, isOpening);
    applyFiltersFactor(factor);
  }

  /** The list starts under the join requests and the filters, whichever show. */
  private void updateTopBars () {
    final int requests = requestsWrap != null && requestsWrap.getVisibility() == View.VISIBLE ? requestsBarHeight() : 0;
    org.thunderdog.challegram.tool.Views.setTopMargin(getRecyclerView(), requests + (filtersShown ? XgramTopicFilterChips.height() : 0));
    org.thunderdog.challegram.tool.Views.setTopMargin(filterChips, requests);
  }

  private void onTopicFilterChanged (int state, long iconCustomEmojiId) {
    if (!inSearchMode()) {
      return;
    }
    filterState = state;
    filterIconId = iconCustomEmojiId;
    moreFiltered = null;
    cancelPendingSearch();
    searchingTopics = hasTopicFilter() || !searchQuery.isEmpty();
    if (messageSearch != null) {
      messageSearch.clear();
    }
    if (!searchingTopics) {
      setSearchResults(null);
    } else {
      rebuildSearchItems();
      scheduleSearch(searchQuery, FILTER_DELAY_MS);
    }
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView != null) {
      recyclerView.scrollToPosition(0);
    }
  }

  private void clearTopicFilter () {
    filterState = XgramTopicFilterChips.STATE_ALL;
    filterIconId = 0;
    moreFiltered = null;
    searchingTopics = false;
    if (filterChips != null) {
      filterChips.clear();
    }
  }

  private void setSearchingTopics (boolean searching) {
    if (searchingTopics != searching) {
      searchingTopics = searching;
      rebuildSearchItems();
    }
  }

  private void addFilteredTopics (@androidx.annotation.Nullable TdApi.ForumTopics topics, @androidx.annotation.Nullable TdApi.Error error) {
    if (topics == null) {
      XgramTopicFlood.onError(tdlib, error, 0); // what is there stays
      setSearchingTopics(false);
      return;
    }
    final List<TdApi.ForumTopic> results = new ArrayList<>();
    if (searchResults != null) {
      results.addAll(searchResults);
    }
    boolean added = false;
    for (TdApi.ForumTopic topic : topics.topics) {
      if (filteredSeen.add(topic.info.forumTopicId)) {
        added = true;
        if (matchesFilterState(topic)) {
          results.add(XgramForums.normalizeUnread(tdlib, topic));
        }
      }
    }
    searchingTopics = false;
    moreFiltered = added && hasMore(topics) && filteredSeen.size() < topics.totalCount ? topics : null;
    setSearchResults(results);
  }

  @Override
  protected void onEnterSearchMode () {
    super.onEnterSearchMode();
    updateNewTopicButton(true);
    showFilterChips();
  }

  @Override
  protected void onAfterLeaveSearchMode () {
    super.onAfterLeaveSearchMode();
    hideFilterChips();
    newTopicScrolledAway = false; // it was the results that scrolled
    updateNewTopicButton(true);
  }

  @Override
  protected void onLeaveSearchMode () {
    super.onLeaveSearchMode();
    searchQuery = "";
    cancelPendingSearch();
    clearTopicFilter();
    if (messageSearch != null) {
      messageSearch.clear();
    }
    setSearchResults(null);
  }

  private void setSearchResults (@androidx.annotation.Nullable List<TdApi.ForumTopic> results) {
    if (results == null && messageSearch != null && messageSearch.isActive()) {
      results = new ArrayList<>(); // messages from someone, with no text typed: still the search list
    }
    if (searchResults == null && results == null) {
      return;
    }
    searchResults = results;
    rebuildSearchItems();
    if (results != null && moreFiltered != null && getRecyclerView() != null) {
      getRecyclerView().post(() -> {
        if (!isDestroyed()) {
          checkLoadMore(); // a page that doesn't fill the screen never scrolls
        }
      });
    }
  }

  // XGram: search across the whole group: besides topics, its messages (from every topic, each opening in its topic)
  // and members whose name matches ("Messages from…", which then shows everything that person wrote)

  private @androidx.annotation.Nullable XgramTopicMessageSearch messageSearch;

  private static final int ITEM_TOPIC = 0, ITEM_HEADER = 1, ITEM_FILTER = 2, ITEM_MEMBER = 3, ITEM_MESSAGE = 4;

  private static final class SearchItem {
    final int type;
    final Object data;

    SearchItem (int type, Object data) {
      this.type = type;
      this.data = data;
    }
  }

  private final List<SearchItem> searchItems = new ArrayList<>();

  private XgramTopicMessageSearch ensureMessageSearch () {
    if (messageSearch == null) {
      messageSearch = new XgramTopicMessageSearch(tdlib, chat.id, () -> {
        if (isDestroyed()) {
          return;
        }
        if (searchResults == null && messageSearch.isActive()) {
          searchResults = new ArrayList<>();
        }
        rebuildSearchItems();
      });
    }
    return messageSearch;
  }

  private void rebuildSearchItems () {
    searchItems.clear();
    if (searchResults != null) {
      TdApi.MessageSender sender = messageSearch != null ? messageSearch.getSender() : null;
      if (sender != null) {
        searchItems.add(new SearchItem(ITEM_FILTER, sender));
      } else {
        if (!searchResults.isEmpty()) {
          searchItems.add(new SearchItem(ITEM_HEADER, Lang.getString(R.string.XgramTopicSearchTopics)));
          for (TdApi.ForumTopic topic : searchResults) {
            searchItems.add(new SearchItem(ITEM_TOPIC, topic));
          }
        }
        if (messageSearch != null) {
          for (TdApi.MessageSender member : messageSearch.members) {
            searchItems.add(new SearchItem(ITEM_MEMBER, member));
          }
        }
      }
      if (messageSearch != null && !messageSearch.messages.isEmpty()) {
        searchItems.add(new SearchItem(ITEM_HEADER, Lang.getString(R.string.XgramTopicSearchMessages)));
        for (TdApi.Message message : messageSearch.messages) {
          searchItems.add(new SearchItem(ITEM_MESSAGE, message));
        }
      }
    }
    if (adapter != null) {
      adapter.notifyDataSetChanged();
    }
  }

  private void setSearchSender (@androidx.annotation.Nullable TdApi.MessageSender sender) {
    XgramTopicMessageSearch search = ensureMessageSearch();
    search.setSender(sender);
    if (sender == null && searchQuery.isEmpty()) {
      setSearchResults(null);
    } else {
      search.setQuery(searchQuery);
    }
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView != null) {
      recyclerView.scrollToPosition(0);
    }
  }

  private int visibleCount () {
    return searchResults != null ? searchItems.size() : list != null ? list.size() : 0;
  }

  private int visibleType (int position) {
    return searchResults != null ? searchItems.get(position).type : ITEM_TOPIC;
  }

  private TdApi.ForumTopic visibleTopic (int position) {
    return searchResults != null ? (TdApi.ForumTopic) searchItems.get(position).data : list.get(position);
  }

  // Mentions: like the official app, an @ button jumps to the topic with the next unread mention.

  private org.thunderdog.challegram.widget.CircleButton mentionButton;
  private org.thunderdog.challegram.component.chat.CounterBadgeView mentionCountView;
  private FrameLayout mentionWrap;

  private final org.thunderdog.challegram.telegram.ChatListener mentionListener = new org.thunderdog.challegram.telegram.ChatListener() {
    @Override
    public void onChatUnreadMentionCount (long chatId, int unreadMentionCount, boolean availabilityChanged) {
      runOnUiThreadOptional(() -> updateMentionButton(true));
    }
  };

  // XGram M3E: the topics are one surface container with 28dp top corners on the app bar's layer, as the chat list.
  @Override
  protected FrameLayout createFrameLayout (Context context) {
    if (XgramExpressive.isEnabled()) {
      return new XgramM3Bars.CornerFrameLayout(context);
    }
    return super.createFrameLayout(context);
  }

  @Override
  protected View onCreateView (Context context) {
    View view = super.onCreateView(context);
    if (view instanceof XgramM3Bars.CornerFrameLayout && getRecyclerView() != null) {
      ((XgramM3Bars.CornerFrameLayout) view).setCornerAnchor(getRecyclerView());
      addThemeInvalidateListener(view); // the notches take the new app bar color on a theme switch
      org.thunderdog.challegram.support.ViewSupport.setThemedBackground(getRecyclerView(), ColorId.filling, this);
    }
    if (view instanceof ViewGroup) {
      int padding = Screen.dp(4f);
      mentionWrap = new FrameLayout(context);
      FrameLayout.LayoutParams wrapParams = new FrameLayout.LayoutParams(Screen.dp(48f) + padding * 2 + Screen.dp(24f), Screen.dp(48f) + padding * 2 + Screen.dp(14f), Gravity.RIGHT | Gravity.BOTTOM);
      wrapParams.rightMargin = wrapParams.bottomMargin = Screen.dp(16f) - padding;
      mentionWrap.setLayoutParams(wrapParams);

      mentionButton = new org.thunderdog.challegram.widget.CircleButton(context);
      mentionButton.init(R.drawable.baseline_alternate_email_24, 48f, 4f, ColorId.circleButtonChat, ColorId.circleButtonChatIcon);
      // XGram M3E: the chat's 48dp FAB (CircleButton.XGRAM_CHAT_FAB_DP) in a 56dp view, with its own badge and shape
      // (the avatars' with "Chat buttons match avatar shape"), as in the chat; the wrap's 12dp margins and the 4dp
      // around the container put it 16dp from the edges
      int xgramFabSize = mentionButton.xgramIsChatFab() ? Screen.dp(org.thunderdog.challegram.widget.CircleButton.XGRAM_CHAT_FAB_DP + 8f) : Screen.dp(48f) + padding * 2;
      mentionButton.setLayoutParams(new FrameLayout.LayoutParams(xgramFabSize, xgramFabSize, Gravity.RIGHT | Gravity.BOTTOM));
      mentionButton.setOnClickListener(v -> openNextMention());
      addThemeInvalidateListener(mentionButton);
      mentionWrap.addView(mentionButton);

      mentionCountView = new org.thunderdog.challegram.component.chat.CounterBadgeView(context);
      mentionCountView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));
      addThemeInvalidateListener(mentionCountView);
      mentionWrap.addView(mentionCountView);
      if (mentionButton.xgramIsChatFab()) {
        mentionCountView.setVisibility(View.GONE); // XGram M3E: the FAB draws the badge
        mentionButton.xgramMakeShadowRoom(); // the wrap's 12dp margins move inside it, so its bounds no longer cut the shadow
      }

      ((ViewGroup) view).addView(mentionWrap);
      tdlib.listeners().subscribeToChatUpdates(getArgumentsStrict().chat.id, mentionListener);
      updateMentionButton(false);

      createNewTopicButton(context, (ViewGroup) view);

      createRequestsBar(context, (ViewGroup) view);
    }
    return view;
  }

  // New topic: the button chats have for a new chat, in their place. It steps aside while the list scrolls down, and for
  // a search, a selection and reordering; the mention button sits over it.

  private static final float NEW_TOPIC_SIZE = 56f, FLOATING_MARGIN = 16f, FLOATING_SHADOW = 4f;

  private org.thunderdog.challegram.widget.CircleButton newTopicButton;
  private int mentionWrapMargin; // under the mention button, without the system's bar
  private boolean newTopicScrolledAway;

  private final me.vkryl.android.animator.BoolAnimator newTopicVisible = new me.vkryl.android.animator.BoolAnimator(0, (id, factor, fraction, callee) -> applyNewTopicFactor(factor),
    com.fahadali.xgram.appearance.XgramMotion.interpClamped(XgramExpressive.SPATIAL_FAST, me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR),
    com.fahadali.xgram.appearance.XgramMotion.duration(XgramExpressive.SPATIAL_FAST, 180l));

  private void createNewTopicButton (Context context, ViewGroup parent) {
    final int size = Screen.dp(NEW_TOPIC_SIZE) + Screen.dp(FLOATING_SHADOW) * 2;
    newTopicButton = new org.thunderdog.challegram.widget.CircleButton(context);
    newTopicButton.init(R.drawable.baseline_add_24, NEW_TOPIC_SIZE, FLOATING_SHADOW, ColorId.circleButtonRegular, ColorId.circleButtonRegularIcon);
    newTopicButton.setContentDescription(Lang.getString(R.string.XgramNewTopic));
    final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size, (Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT) | Gravity.BOTTOM); // as the chat list's
    params.leftMargin = params.rightMargin = params.bottomMargin = Screen.dp(FLOATING_MARGIN) - Screen.dp(FLOATING_SHADOW);
    newTopicButton.setLayoutParams(params);
    newTopicButton.setOnClickListener(v -> {
      if (newTopicVisible.getValue()) {
        XgramForums.openTopicEditor(this, chat, null);
      }
    });
    addThemeInvalidateListener(newTopicButton);
    parent.addView(newTopicButton);
    getRecyclerView().addOnScrollListener(new RecyclerView.OnScrollListener() {
      private int distance; // scrolled one way

      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        if (dy == 0) {
          // The rows changed: a list that fits the screen now never scrolls back to the top by itself
          if (newTopicScrolledAway && !recyclerView.canScrollVertically(-1)) {
            newTopicScrolledAway = false;
            recyclerView.post(() -> updateNewTopicButton(true));
          }
          return;
        }
        distance = distance > 0 == dy > 0 ? distance + dy : dy;
        final boolean isAway;
        if (!recyclerView.canScrollVertically(-1)) {
          isAway = false; // at the top
        } else if (Math.abs(distance) > Screen.getTouchSlop()) {
          isAway = distance > 0;
        } else {
          isAway = newTopicScrolledAway;
        }
        if (newTopicScrolledAway != isAway) {
          newTopicScrolledAway = isAway;
          updateNewTopicButton(true);
        }
      }
    });
    mentionWrapMargin = ((ViewGroup.MarginLayoutParams) mentionWrap.getLayoutParams()).bottomMargin;
    updateFloatingInsets();
    updateNewTopicButton(false);
  }

  private void updateNewTopicButton (boolean animated) {
    if (newTopicButton == null || chat == null) {
      return;
    }
    newTopicVisible.setValue(!newTopicScrolledAway && !reorderMode && !inSearchMode() && searchResults == null && !inSelectMode() && XgramForums.canCreateTopics(tdlib, chat), animated);
    applyNewTopicFactor(newTopicVisible.getFloatValue());
  }

  private void applyNewTopicFactor (float factor) {
    if (newTopicButton == null) {
      return;
    }
    newTopicButton.setVisibility(factor > 0f ? View.VISIBLE : View.GONE);
    newTopicButton.setAlpha(factor);
    newTopicButton.setScaleX(.6f + .4f * factor);
    newTopicButton.setScaleY(.6f + .4f * factor);
    if (!Lang.rtl()) { // (there they are on two sides)
      mentionWrap.setTranslationY(-Screen.dp(NEW_TOPIC_SIZE + FLOATING_MARGIN) * factor);
      mentionWrap.setTranslationX(-Screen.dp((NEW_TOPIC_SIZE - 48f) / 2f) * factor); // over its middle
    }
  }

  /** The buttons above the system's bar, and room under the last topic so they never cover it for good. */
  private void updateFloatingInsets () {
    if (newTopicButton == null) {
      return;
    }
    org.thunderdog.challegram.tool.Views.setBottomMargin(newTopicButton, Screen.dp(FLOATING_MARGIN) - Screen.dp(FLOATING_SHADOW) + extraBottomInset);
    org.thunderdog.challegram.tool.Views.setBottomMargin(mentionWrap, mentionWrapMargin + extraBottomInset);
    org.thunderdog.challegram.tool.Views.applyBottomInset(getRecyclerView(), extraBottomInset + (XgramForums.canCreateTopics(tdlib, chat) ? Screen.dp(NEW_TOPIC_SIZE + FLOATING_MARGIN * 2) : 0));
  }

  @Override
  protected void onBottomInsetChanged (int extraBottomInset, int extraBottomInsetWithoutIme, boolean isImeInset) {
    super.onBottomInsetChanged(extraBottomInset, extraBottomInsetWithoutIme, isImeInset);
    updateFloatingInsets();
  }

  // Join requests: the bar Telegram X shows over a group's messages, here over the topics, so admins of forums see them.

  private android.widget.LinearLayout requestsWrap;
  private org.thunderdog.challegram.component.chat.JoinRequestsView requestsView;

  private final org.thunderdog.challegram.telegram.ChatListener requestsListener = new org.thunderdog.challegram.telegram.ChatListener() {
    @Override
    public void onChatPendingJoinRequestsChanged (long chatId, TdApi.ChatJoinRequestsInfo pendingJoinRequests) {
      runOnUiThreadOptional(() -> checkJoinRequests(pendingJoinRequests, true));
    }
  };

  private final org.thunderdog.challegram.telegram.TdlibSettingsManager.DismissRequestsListener requestsDismissListener = new org.thunderdog.challegram.telegram.TdlibSettingsManager.DismissRequestsListener() {
    @Override
    public void onJoinRequestsDismissed (long chatId) {
      onRequestsDismissChanged(chatId);
    }

    @Override
    public void onJoinRequestsRestore (long chatId) {
      onRequestsDismissChanged(chatId);
    }
  };

  private void onRequestsDismissChanged (long chatId) {
    runOnUiThreadOptional(() -> {
      if (chat != null && chat.id == chatId) {
        checkJoinRequests(pendingJoinRequests(), true);
      }
    });
  }

  // XGram M3E: the bar is the chat's join requests card (XgramM3Chat.applyCard: surfaceContainerHigh, 20dp corners,
  // 8dp side margins) on an 8dp band in the app bar color, as the card group over a group's messages, instead of a
  // full-width strip in the list color with a shadow. The topics' rounded container starts under the band.
  private static final float XGRAM_REQUESTS_BAND = 8f;

  private static int requestsBarHeight () {
    return Screen.dp(48f) + (XgramExpressive.isEnabled() ? Screen.dp(XGRAM_REQUESTS_BAND) * 2 : 0);
  }

  private void createRequestsBar (Context context, ViewGroup parent) {
    final boolean xgramCard = XgramExpressive.isEnabled();
    requestsView = new org.thunderdog.challegram.component.chat.JoinRequestsView(context, tdlib);
    requestsView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f)));
    requestsView.setOnClickListener(v -> org.thunderdog.challegram.component.popups.ModernActionedLayout.showJoinRequests(this, chat.id, requestsView.getInfo()));
    requestsView.setOnDismissRunnable(() -> tdlib.settings().dismissRequests(chat.id, requestsView.getInfo()));
    if (xgramCard) {
      com.fahadali.xgram.appearance.XgramM3Chat.applyCard(requestsView);
      addThemeInvalidateListener(requestsView); // the card reads its color while drawing
    } else {
      org.thunderdog.challegram.support.RippleSupport.setSimpleWhiteBackground(requestsView, this);
    }
    org.thunderdog.challegram.tool.Views.setClickable(requestsView);

    requestsWrap = new android.widget.LinearLayout(context);
    requestsWrap.setOrientation(android.widget.LinearLayout.VERTICAL);
    requestsWrap.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    requestsWrap.addView(requestsView);
    if (xgramCard) {
      int band = Screen.dp(XGRAM_REQUESTS_BAND);
      requestsWrap.setPadding(band, band, band, band);
      org.thunderdog.challegram.support.ViewSupport.setThemedBackground(requestsWrap, ColorId.headerBackground, this);
    } else {
      org.thunderdog.challegram.widget.ShadowView shadowView = new org.thunderdog.challegram.widget.ShadowView(context);
      shadowView.setSimpleBottomTransparentShadow(true);
      requestsWrap.addView(shadowView);
    }
    requestsWrap.setVisibility(View.GONE);
    parent.addView(requestsWrap);

    tdlib.listeners().subscribeToChatUpdates(chat.id, requestsListener);
    tdlib.settings().addJoinRequestsDismissListener(requestsDismissListener);
    checkJoinRequests(pendingJoinRequests(), false);
  }

  private TdApi.ChatJoinRequestsInfo pendingJoinRequests () {
    TdApi.Chat current = tdlib.chat(chat.id);
    return current != null ? current.pendingJoinRequests : chat.pendingJoinRequests;
  }

  /** As MessagesController.checkJoinRequests: shown while there are requests the admin hasn't dismissed. */
  private void checkJoinRequests (TdApi.ChatJoinRequestsInfo info, boolean animated) {
    if (requestsWrap == null || chat == null || isDestroyed()) {
      return;
    }
    boolean show = info != null && info.totalCount > 0 && tdlib.canInviteUsers(chat, false) && !tdlib.settings().isRequestsDismissed(chat.id, info);
    if (show) {
      tdlib.settings().restoreRequests(chat.id, true);
      requestsView.setInfo(info, animated);
    }
    if ((requestsWrap.getVisibility() == View.VISIBLE) != show) {
      requestsWrap.setVisibility(show ? View.VISIBLE : View.GONE);
      updateTopBars();
    }
  }

  private void updateMentionButton (boolean animated) {
    if (mentionWrap == null || chat == null) {
      return;
    }
    TdApi.Chat current = tdlib.chat(chat.id);
    int count = current != null ? current.unreadMentionCount : 0;
    mentionCountView.setCounter(count, false, animated);
    mentionButton.xgramSetBadge(count, false, animated);
    mentionWrap.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
  }

  private void openNextMention () {
    long chatId = chat.id;
    tdlib.send(new TdApi.SearchChatMessages(chatId, null, "", null, 0, 0, 1, new TdApi.SearchMessagesFilterUnreadMention()), (found, error) -> runOnUiThreadOptional(() -> {
      if (found != null && found.messages.length > 0) {
        TdApi.Message message = found.messages[0];
        if (message.topicId instanceof TdApi.MessageTopicForum) {
          XgramForums.openTopicLink(this, chatId, (TdApi.MessageTopicForum) message.topicId, message, null);
        } else {
          XgramForums.openTopicLink(this, chatId, new TdApi.MessageTopicForum(XgramForums.GENERAL_TOPIC_ID), message, null);
        }
      } else if (!com.fahadali.xgram.ghost.XgramGhost.dontReadMessages(tdlib, chatId)) {
        // The counter is stale (the mention was deleted): clear it, as the official app does.
        tdlib.send(new TdApi.ReadAllChatMentions(chatId), tdlib.typedOkHandler());
      }
    }));
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    chat = getArgumentsStrict().chat;
    xgramOpenedWithTabs = XgramForums.hasForumTabs(tdlib, chat);

    headerCell = new ChatHeaderView(context, tdlib, this);
    headerCell.setCallback(this);
    headerCell.initWithController(this, true);
    // Room for both header buttons (search and more): the chat header leaves room for one, so long titles ran under search.
    headerCell.setInnerMargins(Screen.dp(56f), Screen.dp(49f) * 2);
    headerCell.xgramHideChatActions(); // as in Telegram: who is typing shows in the topic rows, not over the whole list
    headerCell.setChat(tdlib, chat, null);

    adapter = new TopicsAdapter();
    adapter.setHasStableIds(true);
    recyclerView.setLayoutManager(new LinearLayoutManager(context, RecyclerView.VERTICAL, false));
    // As Telegram X's chat list: rows change in place with no item animator, so counter and order updates never
    // animate on top of a slide in or out; the animator only runs while a pinned topic is dragged.
    // With Expressive design new topics, reorders and removals spring (plain changes redraw in place).
    recyclerView.setItemAnimator(xgramIdleAnimator());
    recyclerView.setAdapter(adapter);
    org.thunderdog.challegram.unsorted.Settings.instance().addChatListModeListener(chatListModeListener);
    if (com.fahadali.xgram.chats.XgramChatListMode.isAnimating()) {
      listenToModeFrames(); // opened while the chat list view springs: the rows follow it to the end
    }
    new ItemTouchHelper(new ReorderCallback()).attachToRecyclerView(recyclerView);
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        checkLoadMore();
      }
    });

    ensureList();
    // Right before the slide starts: lay the rows out now, not on its first frames (that made the slide stutter).
    postOnAnimationReady(() -> {
      org.thunderdog.challegram.navigation.NavigationController navigation = context().navigation();
      if (navigation != null && !isDestroyed()) {
        navigation.xgramPrelayout(this);
      }
    });
  }

  private ForumTopicList ensureList () {
    if (list == null) {
      list = ForumTopicList.obtain(tdlib, getArgumentsStrict().chat.id);
      list.addListener(this);
      if (!list.isLoaded()) {
        list.loadMore();
      } else {
        // A cached list: it missed what happened while nothing showed it (e.g. the app was in the background).
        list.resyncFirstPage();
      }
    }
    return list;
  }

  private boolean xgramFocusedOnce;

  @Override
  public void onFocus () {
    super.onFocus();
    updateFloatingInsets(); // the right to make topics may have changed meanwhile
    updateNewTopicButton(true);
    // Counters may have changed while a topic was open (TDLib doesn't report every topic's unread count). The list
    // was just loaded on the first focus, so that refresh would only add work right after the slide in.
    if (xgramFocusedOnce && list != null && list.isLoaded()) {
      list.refreshOnReturn();
    }
    xgramFocusedOnce = true;
    // The user picked Tabs for this forum (its profile → Topics) while this list was covered: the forum opens in tabs
    // and that chat takes this list's place (MessagesController drops it from under itself once it has slid in)
    if (!xgramOpenedWithTabs) {
      xgramReplaceWithTabs();
    }
  }

  /** The forum shows as tabs for this user now: it opens in tabs and that chat takes this list's place. */
  private void xgramReplaceWithTabs () {
    if (xgramReplacingWithTabs || chat == null || !XgramForums.hasForumTabs(tdlib, chat)) {
      return;
    }
    xgramReplacingWithTabs = true;
    TdlibUi.ChatOpenParameters params = new TdlibUi.ChatOpenParameters().keepStack();
    XgramForums.prepareTabsOpen(tdlib, chat, params);
    tdlib.ui().openChat(this, chat, params);
  }

  /** XGram: this list opened when the forum showed as a list; it is being replaced by the tabs view (see onFocus). */
  private boolean xgramOpenedWithTabs, xgramReplacingWithTabs;

  public boolean xgramReplacingWithTabs () {
    return xgramReplacingWithTabs;
  }

  @Override
  public void onActivityResume () {
    super.onActivityResume();
    // Back from the background with the topics on screen: they missed the same as while a topic was open. (With a
    // topic open, the list refreshes once it is back in front.)
    if (isFocused() && list != null && list.isLoaded()) {
      list.refreshOnReturn();
    }
  }

  private org.thunderdog.challegram.component.attach.CustomItemAnimator dragAnimator;
  /** A pinned topic is being dragged: the drag moves rows and scrolls, the list is left alone meanwhile. */
  private boolean dragging;

  /** Telegram X's chat list animator, only while a pinned topic is dragged. */
  private void setDragging (boolean dragging) {
    this.dragging = dragging;
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView == null) {
      return;
    }
    if (dragging && XgramExpressive.isEnabled()) {
      // XGram M3E: the neighbours slide on the list's spring animator (SPATIAL_DEFAULT), not the 180ms one
      recyclerView.setItemAnimator(xgramIdleAnimator());
    } else if (dragging) {
      if (dragAnimator == null) {
        dragAnimator = new org.thunderdog.challegram.component.attach.CustomItemAnimator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR, 180L);
      }
      recyclerView.setItemAnimator(dragAnimator);
    } else {
      recyclerView.setItemAnimator(xgramIdleAnimator());
    }
  }

  private RecyclerView.ItemAnimator idleAnimator;

  /** Null as in Telegram X's chat list; a permanent spring animator with Expressive design. */
  private RecyclerView.ItemAnimator xgramIdleAnimator () {
    if (idleAnimator == null) {
      idleAnimator = com.fahadali.xgram.appearance.XgramAppMotion.listAnimator();
    }
    return idleAnimator;
  }

  // Slide in once the first page is there (like chats do), unless the forum is already cached.
  @Override
  public boolean needAsynchronousAnimation () {
    return !ensureList().isLoaded();
  }

  // XGram M3E: a first page TDLib has at hand still opens complete; a slower one no longer leaves the tap without
  // feedback for up to half a second: the page slides in with the loading indicator.
  @Override
  public long getAsynchronousAnimationTimeout (boolean fastAnimation) {
    return XgramExpressive.isEnabled() ? XGRAM_ASYNC_TIMEOUT_MS : super.getAsynchronousAnimationTimeout(fastAnimation);
  }

  private static final long XGRAM_ASYNC_TIMEOUT_MS = 150;

  private void checkLoadMore () {
    if (searchResults != null) {
      if (messageSearch != null && !messageSearch.isEndReached() && findLastVisiblePosition() >= adapter.getItemCount() - 5) {
        messageSearch.loadMore();
      } else if (moreFiltered != null && !searchingTopics && findLastVisiblePosition() >= adapter.getItemCount() - 5) {
        getRecyclerView().post(() -> {
          if (moreFiltered != null && !searchingTopics) {
            searchTopics(searchQuery, moreFiltered);
          }
        });
      }
      return;
    }
    if (list != null && list.canLoadMore() && list.isLoaded()) {
      int lastVisible = findLastVisiblePosition();
      if (lastVisible >= adapter.getItemCount() - 5) {
        list.loadMore();
      }
    }
  }

  private TGForumTopic rowFor (TdApi.ForumTopic topic) {
    TGForumTopic row = rows.get(topic.info.forumTopicId);
    if (row == null) {
      row = new TGForumTopic(this, chat.id, topic);
      rows.put(topic.info.forumTopicId, row);
    } else if (row.getTopic() != topic) {
      row.setTopic(topic);
    }
    return row;
  }

  // The chat list view (One line, Two lines, Three lines): the topic rows change with it as the chat list's rows do,
  // springing to the new height on XgramChatListMode's frames (at once with Reduce motion), the old lines fading out.

  private final org.thunderdog.challegram.unsorted.Settings.ChatListModeChangeListener chatListModeListener = newMode -> onChatListModeChanged();
  private boolean modeListening;
  private final com.fahadali.xgram.chats.XgramChatListMode.Listener modeFrameListener = new com.fahadali.xgram.chats.XgramChatListMode.Listener() {
    @Override
    public void onChatListModeFrame () {
      CustomRecyclerView recyclerView = getRecyclerView();
      if (recyclerView != null && recyclerView.getWindowToken() != null) { // off screen: the rows take the final height
        relayoutRows();
      }
    }

    @Override
    public void onChatListModeEnd () {
      onModeEnd();
    }
  };

  private void onChatListModeChanged () {
    if (!org.thunderdog.challegram.tool.UI.inUiThread()) {
      runOnUiThreadOptional(this::onChatListModeChanged);
      return;
    }
    if (isDestroyed()) {
      return;
    }
    for (TGForumTopic row : rows.values()) {
      row.checkListMode(); // keeps the old lines to fade out while the rows spring
    }
    if (com.fahadali.xgram.chats.XgramChatListMode.isAnimating()) {
      listenToModeFrames();
    } else {
      relayoutRows();
    }
  }

  private void listenToModeFrames () {
    if (!modeListening) {
      modeListening = true;
      com.fahadali.xgram.chats.XgramChatListMode.addFrameListener(modeFrameListener);
    }
  }

  private void stopModeFrames () {
    if (modeListening) {
      modeListening = false;
      com.fahadali.xgram.chats.XgramChatListMode.removeFrameListener(modeFrameListener);
    }
  }

  private void onModeEnd () {
    stopModeFrames();
    for (TGForumTopic row : rows.values()) {
      row.endModeTransition();
    }
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView != null) {
      for (int i = 0; i < recyclerView.getChildCount(); i++) {
        View child = recyclerView.getChildAt(i);
        if (child instanceof ForumTopicView) {
          ((ForumTopicView) child).onTopicChanged(); // the new text's custom emoji, asked for again
        }
      }
    }
    relayoutRows();
  }

  /** The rows on screen measure again (RecyclerView skips a child whose specs did not change, its height did). */
  private void relayoutRows () {
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView == null) {
      return;
    }
    for (int i = 0; i < recyclerView.getChildCount(); i++) {
      View child = recyclerView.getChildAt(i);
      if (child instanceof ForumTopicView) {
        child.requestLayout();
        child.invalidate();
      }
    }
  }

  // ForumTopicList.Listener

  @Override
  public void onTopicsLoaded (ForumTopicList list) {
    if (adapter != null && searchResults == null) {
      adapter.notifyDataSetChanged();
      getRecyclerView().post(this::checkLoadMore);
    }
    executeScheduledAnimation();
  }

  @Override
  public void onLoadMoreAvailable (ForumTopicList list) {
    if (adapter != null && searchResults == null) {
      checkLoadMore();
    }
  }

  @Override
  public void onTopicInserted (ForumTopicList list, int index) {
    if (adapter == null || searchResults != null) {
      return;
    }
    if (list.size() == 1) {
      adapter.notifyDataSetChanged();
    } else {
      int[] scroll = captureScroll();
      adapter.notifyItemInserted(index);
      restoreScroll(scroll, -1);
    }
  }

  @Override
  public void onTopicRemoved (ForumTopicList list, int index) {
    if (!selectedTopics.isEmpty()) {
      // deleted meanwhile (here or elsewhere): out of the selection
      final java.util.Set<Integer> present = new java.util.HashSet<>();
      for (TdApi.ForumTopic topic : selection()) {
        present.add(topic.info.forumTopicId);
      }
      if (selectedTopics.retainAll(present)) {
        onSelectionChanged();
      }
    }
    if (adapter == null || searchResults != null) {
      return;
    }
    if (list.size() == 0) {
      adapter.notifyDataSetChanged();
    } else {
      adapter.notifyItemRemoved(index);
    }
  }

  @Override
  public void onTopicMoved (ForumTopicList list, int fromIndex, int toIndex) {
    if (adapter == null || searchResults != null) {
      return;
    }
    int[] scroll = captureScroll();
    adapter.notifyItemMoved(fromIndex, toIndex);
    restoreScroll(scroll, fromIndex);
  }

  /**
   * Where the list is scrolled to before a row moves or comes in: {first visible position, its offset}, or null to
   * leave it to RecyclerView. RecyclerView keeps the first row on screen in place, so a row moving or coming in at the
   * top stayed above the screen, hidden, and moving that first row away scrolled the list along with it.
   */
  @androidx.annotation.Nullable
  private int[] captureScroll () {
    CustomRecyclerView recyclerView = getRecyclerView();
    if (dragging || recyclerView == null || recyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE ||
      !(recyclerView.getLayoutManager() instanceof LinearLayoutManager)) {
      return null;
    }
    if (!recyclerView.canScrollVertically(-1)) {
      return new int[] {0, 0}; // at the top: stays at the top
    }
    if (recyclerView.hasPendingAdapterUpdates()) {
      return null; // the positions on screen are from before the changes still pending
    }
    LinearLayoutManager manager = (LinearLayoutManager) recyclerView.getLayoutManager();
    int first = manager.findFirstVisibleItemPosition();
    View view = first != RecyclerView.NO_POSITION ? manager.findViewByPosition(first) : null;
    return view != null ? new int[] {first, manager.getDecoratedTop(view) - manager.getPaddingTop()} : null;
  }

  /** After the change: at the top, stays there; moving the first row on screen away, keeps the place. */
  private void restoreScroll (@androidx.annotation.Nullable int[] scroll, int movedFrom) {
    if (scroll == null) {
      return;
    }
    boolean atTop = scroll[0] == 0 && scroll[1] == 0;
    if (atTop || movedFrom == scroll[0]) {
      ((LinearLayoutManager) getRecyclerView().getLayoutManager()).scrollToPositionWithOffset(scroll[0], scroll[1]);
    }
  }

  @Override
  public void onTopicChanged (ForumTopicList list, int index) {
    if (adapter == null || searchResults != null) {
      return;
    }
    TdApi.ForumTopic topic = list.get(index);
    TGForumTopic row = rows.get(topic.info.forumTopicId);
    if (row != null) {
      row.setTopic(topic);
    }
    // By topic, not by position: right after a move the view at a position is still the row that was there.
    ForumTopicView view = findTopicView(topic.info.forumTopicId);
    if (view != null) {
      view.onTopicChanged();
    } else {
      adapter.notifyItemChanged(index);
    }
  }

  @androidx.annotation.Nullable
  private ForumTopicView findTopicView (int forumTopicId) {
    CustomRecyclerView recyclerView = getRecyclerView();
    if (recyclerView == null) {
      return null;
    }
    for (int i = 0; i < recyclerView.getChildCount(); i++) {
      View child = recyclerView.getChildAt(i);
      if (child instanceof ForumTopicView) {
        TdApi.ForumTopic shown = ((ForumTopicView) child).getForumTopic();
        if (shown != null && shown.info.forumTopicId == forumTopicId) {
          return (ForumTopicView) child;
        }
      }
    }
    return null;
  }

  // Header

  @Override
  public void onChatHeaderClick () {
    tdlib.ui().openChatProfile(this, chat, null, null);
  }

  @Override
  protected void openMoreMenu () {
    IntList ids = new IntList(2);
    StringList titles = new StringList(2);
    if (XgramForums.canCreateTopics(tdlib, chat)) {
      ids.append(R.id.btn_xgramCreateTopic);
      titles.append(R.string.XgramNewTopic);
    }
    if (reorderMode || (XgramForums.canManageTopics(tdlib, chat.id) && list != null && list.pinnedTopicIds().length > 1)) {
      ids.append(R.id.btn_xgramReorderTopics);
      titles.append(reorderMode ? R.string.XgramReorderTopicsDone : R.string.XgramReorderTopics);
    }
    TdApi.Chat current = tdlib.chat(chat.id);
    if (current != null && (current.unreadCount > 0 || current.unreadMentionCount > 0 || current.unreadReactionCount > 0 || current.unreadPollVoteCount > 0)) {
      ids.append(R.id.btn_xgramMarkAllTopicsRead);
      titles.append(R.string.XgramMarkAllTopicsRead);
    }
    if (com.fahadali.xgram.chats.XgramCommunityController.communityOf(tdlib, chat) != 0) {
      ids.append(R.id.btn_xgramOpenCommunity);
      titles.append(R.string.XgramOpenCommunity);
    }
    if (com.fahadali.xgram.export.XgramExport.canOffer(tdlib, chat)) {
      ids.append(R.id.btn_xgramExportChat); // the whole forum, like Telegram Desktop's export (a topic's ⋮ offers it alone)
      titles.append(R.string.XgramExportChat);
    }
    ids.append(R.id.btn_xgramTopicNotify); // which topics notify you
    titles.append(R.string.XgramTopicNotify);
    ids.append(R.id.btn_xgramTopicsLayout); // XGram: Tabs or List for this user (as the group profile's Topics row)
    titles.append(R.string.XgramTopicsLayoutMenu);
    ids.append(R.id.btn_xgramViewAsMessages);
    titles.append(R.string.XgramViewAsMessages);
    showMore(ids.get(), titles.get(), 0);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramCreateTopic) {
      XgramForums.openTopicEditor(this, chat, null);
    } else if (id == R.id.btn_xgramOpenCommunity) {
      com.fahadali.xgram.chats.XgramCommunityController.open(this, com.fahadali.xgram.chats.XgramCommunityController.communityOf(tdlib, chat));
    } else if (id == R.id.btn_xgramMarkAllTopicsRead) {
      XgramForums.markAllTopicsAsRead(tdlib, chat.id);
    } else if (id == R.id.btn_xgramReorderTopics) {
      reorderMode = !reorderMode;
      if (reorderMode && !com.fahadali.xgram.appearance.XgramSnackbar.show(Lang.getString(R.string.XgramReorderTopicsHint), android.widget.Toast.LENGTH_LONG)) {
        org.thunderdog.challegram.tool.UI.showToast(R.string.XgramReorderTopicsHint, android.widget.Toast.LENGTH_LONG);
      }
      xgramUpdateReorderChrome(true); // XGram M3E
    } else if (id == R.id.btn_xgramExportChat) {
      com.fahadali.xgram.export.XgramExport.prompt(this, chat.id, null);
    } else if (id == R.id.btn_xgramTopicNotify) {
      XgramTopicNotificationsController.open(this, chat.id);
    } else if (id == R.id.btn_xgramTopicsLayout) {
      XgramForums.promptTopicsView(this, chat, this::xgramReplaceWithTabs); // Tabs: the tabs take this list's place now
    } else if (id == R.id.btn_xgramViewAsMessages) {
      if (context().isNavigationBusy()) {
        return;
      }
      tdlib.ui().openChat(this, chat, new TdlibUi.ChatOpenParameters().keepStack().xgramSkipForumRouting().after(chatId -> {
        // Runs once the chat is pushed, before the slide: drop this list only after the chat has focus.
        if (tdlib.xgramIsBotForum(chat.id) || XgramForums.isOwnList(tdlib, chat)) {
          return; // List is kept on this phone: back leads to it again
        }
        tdlib.send(new TdApi.ToggleChatViewAsTopics(chat.id, false), tdlib.typedOkHandler());
        if (!isDestroyed()) {
          org.thunderdog.challegram.navigation.NavigationController nav = context().navigation();
          XgramForums.destroyWhenCovered(this, nav != null ? nav.getCurrentStackItem() : null);
        }
      }));
    }
  }

  // Rows

  @Override
  public void onClick (View v) {
    if (!(v instanceof ForumTopicView)) {
      return;
    }
    TdApi.ForumTopic topic = ((ForumTopicView) v).getForumTopic();
    if (topic != null && inSelectMode()) {
      toggleSelected(topic);
    } else if (topic != null) {
      XgramForums.openTopic(this, chat, topic);
    }
  }

  @Override
  public boolean onLongClick (View v) {
    if (!(v instanceof ForumTopicView)) {
      return false;
    }
    TdApi.ForumTopic topic = ((ForumTopicView) v).getForumTopic();
    if (topic == null || (reorderMode && topic.isPinned)) {
      // In reorder mode a long press on a pinned topic starts dragging it.
      return false;
    }
    if (inSelectMode()) {
      toggleSelected(topic);
      return true;
    }
    showTopicOptions(topic);
    return true;
  }

  // Pinned topics reordering

  private boolean reorderMode, reorderChanged;

  private class ReorderCallback extends ItemTouchHelper.Callback {
    private boolean isPinnedRow (RecyclerView.ViewHolder holder) {
      int position = holder.getBindingAdapterPosition();
      if (list == null || position < 0 || position >= list.size()) {
        return false;
      }
      TdApi.ForumTopic topic = list.get(position);
      // The hidden General stays first whether it is pinned or not, so it can't be dragged or dragged onto.
      return topic.isPinned && !topic.info.isHidden;
    }

    @Override
    public boolean isLongPressDragEnabled () {
      return reorderMode;
    }

    @Override
    public boolean isItemViewSwipeEnabled () {
      return false;
    }

    @Override
    public int getMovementFlags (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
      return reorderMode && searchResults == null && isPinnedRow(viewHolder) ? makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) : 0;
    }

    @Override
    public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
      if (!isPinnedRow(target)) {
        return false;
      }
      boolean moved = list.movePinnedLocally(viewHolder.getBindingAdapterPosition(), target.getBindingAdapterPosition());
      reorderChanged |= moved;
      if (moved) {
        com.fahadali.xgram.XgramHaptics.segmentTick(recyclerView); // a tick on each swap (both looks)
      }
      return moved;
    }

    @Override
    public void onSwiped (@NonNull RecyclerView.ViewHolder viewHolder, int direction) { }

    @Override
    public void onSelectedChanged (@androidx.annotation.Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
      super.onSelectedChanged(viewHolder, actionState);
      if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
        setDragging(true);
        if (viewHolder != null && viewHolder.itemView instanceof ForumTopicView) {
          ((ForumTopicView) viewHolder.itemView).xgramSetDragging(true);
        }
      }
    }

    @Override
    public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
      super.clearView(recyclerView, viewHolder);
      if (viewHolder.itemView instanceof ForumTopicView) {
        ((ForumTopicView) viewHolder.itemView).xgramSetDragging(false);
      }
      recyclerView.post(() -> setDragging(false)); // after the dropped row settles
      if (reorderChanged && list != null) {
        reorderChanged = false;
        final ForumTopicList targetList = list;
        final int[] pinnedIds = targetList.pinnedTopicIds();
        final int reorderVersion = targetList.localReorderVersion();
        // Not tied to this screen: the list stays cached after leaving it, so it must take the answer either way.
        tdlib.send(new TdApi.SetPinnedForumTopics(chat.id, pinnedIds), (ok, error) -> tdlib.ui().post(() -> {
          if (error != null) {
            org.thunderdog.challegram.tool.UI.showError(error);
            // The server kept its order: fetch it to undo the move.
            targetList.resyncFirstPage(true);
          } else {
            // The order the server accepted is the one shown; it sticks until the server says otherwise. A newer
            // drag (still on its way to the server) is left alone.
            targetList.setPinnedOrder(pinnedIds, reorderVersion);
          }
        }));
      }
    }
  }

  private void showTopicOptions (TdApi.ForumTopic topic) {
    // Select: not while searching (another app bar mode) or reordering
    XgramForums.showTopicOptions(this, chat, topic, false, reorderMode || inSearchMode() || searchResults != null ? null : () -> {
      if (!isDestroyed() && !inSearchMode() && !selectedTopics.contains(topic.info.forumTopicId)) {
        toggleSelected(topic);
      }
    });
  }

  @Override
  public void destroy () {
    super.destroy();
    cancelPendingSearch();
    org.thunderdog.challegram.unsorted.Settings.instance().removeChatListModeListener(chatListModeListener);
    stopModeFrames();
    for (TGForumTopic row : rows.values()) {
      row.statusHelper().detachFromAnyChat();
    }
    tdlib.listeners().unsubscribeFromChatUpdates(getArgumentsStrict().chat.id, mentionListener);
    if (requestsView != null) {
      tdlib.listeners().unsubscribeFromChatUpdates(getArgumentsStrict().chat.id, requestsListener);
      tdlib.settings().removeJoinRequestsDismissListener(requestsDismissListener);
      requestsView.performDestroy();
    }
    if (list != null) {
      // The list stays cached for the next visit.
      list.removeListener(this);
      list = null;
    }
    if (headerCell != null) {
      headerCell.performDestroy();
    }
    if (filterChips != null) {
      filterChips.performDestroy();
    }
  }

  // Adapter

  private static final int VIEW_TYPE_TOPIC = 0;
  private static final int VIEW_TYPE_LOADING = 1;
  private static final int VIEW_TYPE_EMPTY = 2;
  private static final int VIEW_TYPE_HEADER = 3, VIEW_TYPE_MEMBER = 4, VIEW_TYPE_MESSAGE = 5;

  private static class Holder extends RecyclerView.ViewHolder {
    Holder (View itemView) {
      super(itemView);
    }
  }

  private class TopicsAdapter extends RecyclerView.Adapter<Holder> {
    private boolean showLoading () {
      if (searchResults != null) {
        return searchingTopics || (messageSearch != null && messageSearch.isLoading());
      }
      return list == null || !list.isLoaded() || !list.isEndReached();
    }

    @Override
    public int getItemCount () {
      if (list == null) {
        return 0;
      }
      int count = visibleCount();
      if (showLoading()) {
        count++;
      } else if (count == 0) {
        count = 1;
      }
      return count;
    }

    @Override
    public long getItemId (int position) {
      if (list != null && position < visibleCount()) {
        if (searchResults != null) {
          SearchItem item = searchItems.get(position);
          switch (item.type) {
            case ITEM_TOPIC: return ((TdApi.ForumTopic) item.data).info.forumTopicId;
            case ITEM_MESSAGE: return 0x4000000000000000L ^ ((TdApi.Message) item.data).id;
            case ITEM_MEMBER: return 0x2000000000000000L ^ tgx.td.Td.getSenderId((TdApi.MessageSender) item.data);
            default: return -100 - item.type - position;
          }
        }
        return visibleTopic(position).info.forumTopicId;
      }
      // Footer rows (loading or empty state) never collide with topic ids, which are positive.
      return -1 - getItemViewType(position);
    }

    @Override
    public int getItemViewType (int position) {
      if (list != null && position < visibleCount()) {
        switch (visibleType(position)) {
          case ITEM_HEADER: case ITEM_FILTER: return VIEW_TYPE_HEADER;
          case ITEM_MEMBER: return VIEW_TYPE_MEMBER;
          case ITEM_MESSAGE: return VIEW_TYPE_MESSAGE;
          default: return VIEW_TYPE_TOPIC;
        }
      }
      return showLoading() ? VIEW_TYPE_LOADING : VIEW_TYPE_EMPTY;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      Context context = parent.getContext();
      switch (viewType) {
        case VIEW_TYPE_HEADER: {
          TextView view = XgramTopicMessageSearch.createHeader(context);
          view.setOnClickListener(v -> setSearchSender(null)); // only the "From" filter is clickable: clears it
          return new Holder(view);
        }
        case VIEW_TYPE_MEMBER: {
          XgramTopicMessageSearch.MemberRow view = new XgramTopicMessageSearch.MemberRow(context);
          view.setOnClickListener(v -> {
            TdApi.MessageSender sender = ((XgramTopicMessageSearch.MemberRow) v).sender;
            if (sender != null) {
              setSearchSender(sender);
            }
          });
          return new Holder(view);
        }
        case VIEW_TYPE_MESSAGE: {
          XgramTopicMessageSearch.MessageRow view = new XgramTopicMessageSearch.MessageRow(context);
          view.setOnClickListener(v -> {
            TdApi.Message message = ((XgramTopicMessageSearch.MessageRow) v).message;
            if (message != null && messageSearch != null) {
              messageSearch.open(ForumTopicsController.this, message);
            }
          });
          return new Holder(view);
        }
        case VIEW_TYPE_TOPIC: {
          ForumTopicView view = new ForumTopicView(context, tdlib);
          view.setOnClickListener(ForumTopicsController.this);
          view.setOnLongClickListener(ForumTopicsController.this);
          addThemeInvalidateListener(view);
          return new Holder(view);
        }
        case VIEW_TYPE_LOADING: {
          if (XgramExpressive.isEnabled()) {
            // XGram M3E: the loading indicator, contained and centred while there are no topics yet, plain as the footer
            XgramListStateView view = new XgramListStateView(context);
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new Holder(view);
          }
          FrameLayout frame = new FrameLayout(context);
          frame.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));
          ProgressComponentView progress = new ProgressComponentView(context);
          progress.initMedium(1f);
          frame.addView(progress, new FrameLayout.LayoutParams(Screen.dp(40f), Screen.dp(40f), Gravity.CENTER));
          return new Holder(frame);
        }
        case VIEW_TYPE_EMPTY:
        default: {
          if (XgramExpressive.isEnabled()) {
            // XGram M3E: the empty state of shared media (icon on a soft burst, headline, supporting text), centred
            XgramListStateView view = new XgramListStateView(context);
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new Holder(view);
          }
          TextView text = new TextView(context);
          text.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(120f)));
          text.setGravity(Gravity.CENTER);
          text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
          text.setTextColor(Theme.textDecentColor());
          addThemeTextDecentColorListener(text);
          text.setText(Lang.getString(R.string.XgramNoTopics));
          return new Holder(text);
        }
      }
    }

    @Override
    public void onBindViewHolder (@NonNull Holder holder, int position) {
      if (holder.itemView instanceof XgramTopicMessageSearch.MessageRow) {
        TdApi.Message message = (TdApi.Message) searchItems.get(position).data;
        ((XgramTopicMessageSearch.MessageRow) holder.itemView).bind(tdlib, message, messageSearch != null ? messageSearch.topicOf(message) : null);
        return;
      }
      if (holder.itemView instanceof XgramTopicMessageSearch.MemberRow) {
        ((XgramTopicMessageSearch.MemberRow) holder.itemView).bind(tdlib, (TdApi.MessageSender) searchItems.get(position).data);
        return;
      }
      if (holder.getItemViewType() == VIEW_TYPE_HEADER) {
        SearchItem item = searchItems.get(position);
        if (item.type == ITEM_FILTER) {
          XgramTopicMessageSearch.bindHeader((TextView) holder.itemView, Lang.getString(R.string.XgramTopicSearchFilter, tdlib.senderName((TdApi.MessageSender) item.data)), true);
        } else {
          XgramTopicMessageSearch.bindHeader((TextView) holder.itemView, (String) item.data, false);
        }
        return;
      }
      if (holder.itemView instanceof ForumTopicView) {
        TdApi.ForumTopic topic = visibleTopic(position);
        ((ForumTopicView) holder.itemView).setTopic(rowFor(topic));
        ((ForumTopicView) holder.itemView).xgramSetReorderHandle(xgramShowsHandle(topic), false); // XGram M3E
        ((ForumTopicView) holder.itemView).xgramSetSelected(selectedTopics.contains(topic.info.forumTopicId), false);
      } else if (holder.itemView instanceof XgramListStateView) {
        XgramListStateView view = (XgramListStateView) holder.itemView;
        boolean alone = visibleCount() == 0;
        if (holder.getItemViewType() == VIEW_TYPE_LOADING) {
          view.setLoading(alone, alone ? 38f : 32f);
        } else if (searchResults != null) {
          view.setEmpty(R.drawable.baseline_search_96, Lang.getString(R.string.NoResultsToShow), Lang.getString(R.string.NoResultsToShowDesc));
        } else {
          view.setEmpty(R.drawable.baseline_forum_96, Lang.getString(R.string.XgramNoTopics), Lang.getString(R.string.XgramNoTopicsHint));
        }
        int height = alone ? ViewGroup.LayoutParams.MATCH_PARENT : Screen.dp(56f);
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null && params.height != height) {
          params.height = height;
          view.setLayoutParams(params);
        }
      }
    }

    @Override
    public void onViewAttachedToWindow (@NonNull Holder holder) {
      if (holder.itemView instanceof ForumTopicView) {
        ((ForumTopicView) holder.itemView).attach();
      }
    }

    @Override
    public void onViewDetachedFromWindow (@NonNull Holder holder) {
      if (holder.itemView instanceof ForumTopicView) {
        ((ForumTopicView) holder.itemView).detach();
      }
    }

    @Override
    public void onViewRecycled (@NonNull Holder holder) {
      if (holder.itemView instanceof ForumTopicView) {
        ((ForumTopicView) holder.itemView).setTopic(null);
      }
    }
  }
}
