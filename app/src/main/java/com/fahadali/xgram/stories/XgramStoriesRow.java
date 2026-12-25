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
package com.fahadali.xgram.stories;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.NestedScrollingParentHelper;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.chats.XgramStories;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.SortedList;
import org.thunderdog.challegram.telegram.StoryList;
import org.thunderdog.challegram.telegram.StoryListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeInvalidateListener;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AvatarView;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.lambda.Destroyable;

/**
 * XGram: the stories row at the top of the chat list, as in Telegram: your own story first ("My story", with a ＋ while
 * you have none up), then everyone with active stories (Telegram's order: unseen first), each photo in a ring that is
 * coloured until you've seen all of that chat's stories. A tap opens the stories; your own with none up posts one.
 * <p>
 * It sits under the app bar, and the pages below move down by what shows of it. It scrolls as if it were the first
 * thing in the list: a finger (or its fling) going up folds it behind the app bar before the list moves, and going down
 * past the list's top brings it back, pixel for pixel ({@link Host}, nested scrolling). Let go half way, it goes on by
 * itself. Folded that way with the list at its top, it stays folded until pulled down again. The list's own jumps and
 * scrolls, another page and chat selection move it on a spring ({@link #check}).
 */
public final class XgramStoriesRow extends HorizontalScrollView implements Destroyable, ThemeInvalidateListener {
  public static int heightPx () {
    return Screen.dp(96f);
  }

  private static final float AVATAR_DP = 56f, RING_GAP_DP = 3f, ITEM_WIDTH_DP = 72f;
  private static final int LOAD_COUNT = 20;

  /** The page under the row. */
  public interface Page {
    /** {@link #scrolledFromTop} while the list's first row is off the screen. */
    int FAR = Integer.MAX_VALUE;

    /** The chat list the row belongs to now, or null: another kind of page, or chats are being selected. */
    @Nullable RecyclerView list ();

    /** How far that list is from its top, in px: 0 at the top, less while the hidden archive is pulled into sight. */
    int scrolledFromTop ();
  }

  private final Tdlib tdlib;
  private final ViewController<?> owner;
  private final View pager;
  private final Host host;
  private final Page page;
  private final LinearLayout row;
  private final XgramExpressive.Spring settle;

  private final List<TdApi.ChatActiveStories> others = new ArrayList<>();
  private @Nullable TdApi.ChatActiveStories mine;
  private boolean destroyed;

  // Kept here: the list holds its listeners weakly
  private final SortedList.ListListener<TdApi.ChatActiveStories> listListener = new SortedList.ListListener<>() {
    @Override
    public void onListChanged (SortedList<TdApi.ChatActiveStories> list) {
      reload();
    }
  };
  private final ChatListener selfListener = new ChatListener() {
    @Override
    public void onChatActiveStoriesChanged (@NonNull TdApi.ChatActiveStories activeStories) {
      UI.post(() -> setMine(activeStories));
    }
  };
  private final StoryListener storyListener = new StoryListener() {
    @Override
    public void onStoryUpdated (@NonNull TdApi.Story story) { }

    @Override
    public void onStoryDeleted (long storySenderChatId, int storyId) {
      if (storySenderChatId == tdlib.selfChatId()) {
        requestMine();
      }
    }

    @Override
    public void onStorySendSucceeded (@NonNull TdApi.Story story, int oldStoryId) {
      requestMine();
    }
  };

  // Show stories off folds the row away (and back on brings it)
  private final XgramSettings.Listener settingsListener = key -> {
    if (XgramSettings.KEY_SHOW_STORIES.equals(key)) {
      UI.post(this::rebuild);
    }
  };

  public XgramStoriesRow (Context context, Tdlib tdlib, ViewController<?> owner, View pager, Host host, Page page) {
    super(context);
    this.tdlib = tdlib;
    this.owner = owner;
    this.pager = pager;
    this.host = host;
    this.page = page;
    this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    this.settle = new XgramExpressive.Spring(XgramExpressive.STD_SPATIAL_FAST, 0f, (s, value) -> applyShown(Math.round(value))).setThreshold(.5f);
    setHorizontalScrollBarEnabled(false);
    setOverScrollMode(OVER_SCROLL_NEVER);
    setFillViewport(true); // a few stories with a right to left language: they start at the right
    setClipToPadding(false);
    setPadding(Screen.dp(8f), 0, Screen.dp(8f), 0);
    setWillNotDraw(false);
    row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, heightPx()));
    applyShown(0);
    host.row = this;

    final long self = tdlib.selfChatId();
    if (self != 0) {
      tdlib.listeners().subscribeToChatUpdates(self, selfListener);
    }
    tdlib.listeners().xgramAddStoryListener(storyListener);
    XgramSettings.instance().addListener(settingsListener);
    tdlib.getStoryList(new TdApi.StoryListMain()).initializeList(null, listListener, items -> UI.post(() -> setOthers(items)), LOAD_COUNT, null);
    requestMine();
  }

  /** Something to show: anyone's stories (yours too), with Show stories on. */
  public boolean hasItems () {
    return XgramSettings.instance().showStories() && (!others.isEmpty() || (mine != null && mine.stories.length > 0));
  }

  // Folding

  private float baseOffset;
  /** What shows of the row, in px: 0 folded, {@link #heightPx()} out. The pager is that much lower. */
  private int shown;
  /** Folded by hand with the list at its top: it stays folded until pulled down again, or the list leaves the top. */
  private boolean folded;
  /** A finger is on the page; a fling of its list goes on (until the list stops). */
  private boolean touching, flinging;
  /** The last way the finger or the fling moved the list (px, down the list &gt; 0), 0 when it didn't. */
  private int lastDy;
  /** The last story went: the photos stay while the row folds. */
  private boolean clearWhenFolded;

  /** The room something above takes (the connection pill): the row and the pager move down by it too. */
  public void setBaseOffset (float offset) {
    if (baseOffset != offset) {
      baseOffset = offset;
      applyShown(shown);
    }
  }

  /** How far the row moves the pager down now (0 while folded). */
  public float getOffsetY () {
    return shown;
  }

  private void applyShown (int px) {
    final int h = heightPx();
    this.shown = Math.max(0, Math.min(h, px));
    setVisibility(shown > 0 ? View.VISIBLE : View.INVISIBLE); // not GONE: no layout pass in the middle of a scroll
    setTranslationY(baseOffset - (h - shown));
    setAlpha(shown / (float) h);
    // the pill's room and the row's add up (each used to set the pager on its own, and the pill going away at start
    // put the list back under the row)
    pager.setTranslationY(baseOffset + shown);
    if (pager.getParent() instanceof View) {
      ((View) pager.getParent()).invalidate(); // the Expressive corners follow the pager's top
    }
    if (shown == 0 && clearWhenFolded) {
      clearWhenFolded = false;
      clearItems();
    }
  }

  private void settleTo (int px, boolean animated) {
    if (animated && shown != px) {
      if (!settle.isRunning()) {
        settle.setValue(shown); // a finger moved it since
        settle.animateTo(px);
      } else if (settle.getTarget() != px) {
        settle.animateTo(px);
      }
    } else {
      settle.setValue(px);
      if (shown != px) {
        applyShown(px);
      }
    }
  }

  /**
   * Out or folded, as the page wants it now: out while its chat list is at its top (unless folded there by hand), away
   * otherwise. Not under a finger or its fling, which move the row themselves: this runs again when they end.
   */
  public void check (boolean animated) {
    if (destroyed || touching) {
      return;
    }
    final RecyclerView list = page.list();
    if (flinging && list != null && list.getScrollState() == RecyclerView.SCROLL_STATE_SETTLING) {
      return;
    }
    flinging = false;
    boolean out = false;
    if (list != null && hasItems()) {
      if (page.scrolledFromTop() > 0) {
        folded = false;
      } else {
        out = !folded;
      }
    }
    settleTo(out ? heightPx() : 0, animated);
  }

  /** Out again if it was folded by hand: the tab of the page shown was tapped (the list goes to its top). */
  public void reveal () {
    folded = false;
    check(true);
  }

  /** Folded, wholly or in part, over a list at its top: a pull down brings it out before anything else starts. */
  public boolean waitsForPull () {
    return hasItems() && page.list() != null && shown < heightPx();
  }

  /** Whether a finger at this point of the window can still scroll the photos back to the first one. */
  public boolean canScrollBackAt (float x, float y) {
    if (shown <= 0 || !canScrollHorizontally(-1)) {
      return false;
    }
    getLocationInWindow(location);
    return x >= location[0] && x < location[0] + getWidth() && y >= location[1] && y < location[1] + getHeight();
  }

  private void onTouchStart () {
    touching = true;
    lastDy = 0;
    settle.cancel(); // the finger holds it where it is
  }

  private void onTouchEnd () {
    touching = false;
    if (!isListFlying()) {
      onScrollEnd();
    }
  }

  private boolean isListFlying () {
    final RecyclerView list = page.list();
    return list != null && list.getScrollState() == RecyclerView.SCROLL_STATE_SETTLING;
  }

  /** {@code list} stopped: the end of a fling, or of a scroll of its own. */
  public void onListIdle (RecyclerView list) {
    if (destroyed || list != page.list()) {
      return;
    }
    list.stopNestedScroll(ViewCompat.TYPE_NON_TOUCH); // a fling stopped from outside (stopScroll) leaves it open
    if (!touching) {
      onScrollEnd();
    }
  }

  private void onScrollEnd () {
    flinging = false;
    if (lastDy != 0 && page.list() != null && page.scrolledFromTop() <= 0) {
      folded = lastDy > 0 && shown < heightPx() * .7f; // on the way down it comes out, on the way up it folds
    }
    lastDy = 0;
    check(true);
  }

  /** The list is about to scroll by {@code dy} (down the list &gt; 0): what the row takes of it first. */
  private int onPreScroll (int dy) {
    if (dy == 0 || !hasItems()) {
      return 0;
    }
    lastDy = dy;
    if (dy > 0 ? shown == 0 : shown == heightPx()) {
      return 0;
    }
    final int distance = page.scrolledFromTop();
    final int by;
    if (dy > 0) {
      // Up: the pulled archive goes back first, then the row folds, then the list scrolls
      by = Math.min(shown, distance < 0 ? dy + distance : dy);
    } else if (distance != Page.FAR) {
      // Down: the list gets to its top, then the row comes out, then the hidden archive
      by = Math.min(heightPx() - shown, -dy - Math.max(0, distance));
    } else {
      by = 0;
    }
    if (by <= 0) {
      return 0;
    }
    settle.cancel();
    applyShown(dy > 0 ? shown - by : shown + by);
    return dy > 0 ? by : -by;
  }

  /**
   * The wrap of the pages and the row. The page's list tells it of each scroll before making it (androidx nested
   * scrolling, a finger's and a fling's) and leaves the pager's own way out of the finger's: the row used to fold on a
   * timer, the list moved under the finger with it, went back to its top for that and brought the row out again.
   */
  public static final class Host extends FrameLayoutFix implements NestedScrollingParent3 {
    private final NestedScrollingParentHelper nested = new NestedScrollingParentHelper(this);
    private @Nullable XgramStoriesRow row;

    public Host (Context context) {
      super(context);
    }

    @Override
    public boolean dispatchTouchEvent (MotionEvent e) {
      final int action = e.getActionMasked();
      if (row != null && action == MotionEvent.ACTION_DOWN) {
        row.onTouchStart();
      }
      final boolean handled = super.dispatchTouchEvent(e);
      // Here, not in onStopNestedScroll: a chat that keeps its long press's gesture leaves the list's touch open
      if (row != null && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || (action == MotionEvent.ACTION_DOWN && !handled))) {
        row.onTouchEnd();
      }
      return handled;
    }

    @Override
    public boolean onStartNestedScroll (@NonNull View child, @NonNull View target, int axes, int type) {
      if (row == null || (axes & ViewCompat.SCROLL_AXIS_VERTICAL) == 0 || target != row.page.list()) {
        return false;
      }
      if (type == ViewCompat.TYPE_NON_TOUCH) {
        row.flinging = true;
      }
      return true;
    }

    @Override
    public void onNestedScrollAccepted (@NonNull View child, @NonNull View target, int axes, int type) {
      nested.onNestedScrollAccepted(child, target, axes, type);
    }

    @Override
    public void onNestedPreScroll (@NonNull View target, int dx, int dy, @NonNull int[] consumed, int type) {
      if (row != null && target == row.page.list()) {
        consumed[1] += row.onPreScroll(dy);
      }
    }

    @Override
    public void onNestedScroll (@NonNull View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed, int type, @NonNull int[] consumed) { }

    @Override
    public void onNestedScroll (@NonNull View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed, int type) { }

    @Override
    public boolean onNestedPreFling (@NonNull View target, float velocityX, float velocityY) {
      return false;
    }

    @Override
    public boolean onNestedFling (@NonNull View target, float velocityX, float velocityY, boolean consumed) {
      return false;
    }

    @Override
    public void onStopNestedScroll (@NonNull View target, int type) {
      nested.onStopNestedScroll(target, type);
      if (type == ViewCompat.TYPE_NON_TOUCH && row != null && !row.touching && !row.isListFlying()) {
        row.onScrollEnd(); // a mouse wheel's step too, which has no scroll state
      }
    }

    @Override
    public int getNestedScrollAxes () {
      return nested.getNestedScrollAxes();
    }
  }

  // Touches: sideways, the photos scroll; up and down, the drag is the list's, as anywhere else on the page

  private final int touchSlop;
  private final int[] location = new int[2];
  private float downRawX, downRawY;
  private boolean dragDecided;
  private @Nullable RecyclerView dragList;

  @Override
  public boolean dispatchTouchEvent (MotionEvent e) {
    final int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_DOWN) {
      downRawX = e.getRawX();
      downRawY = e.getRawY();
      dragDecided = false;
      dragList = null;
    } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
      dragDecided = true; // no drag starts with a second finger down (one already on goes on)
    } else if (action == MotionEvent.ACTION_MOVE && !dragDecided) {
      final float dx = Math.abs(e.getRawX() - downRawX), dy = Math.abs(e.getRawY() - downRawY);
      if (dx > touchSlop && dx >= dy) {
        dragDecided = true;
      } else if (dy > touchSlop) {
        dragDecided = true;
        dragList = page.list();
        if (dragList != null) {
          if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
          }
          final MotionEvent cancel = MotionEvent.obtain(e);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          super.dispatchTouchEvent(cancel); // the photo under the finger is no longer pressed
          cancel.recycle();
          sendToList(dragList, e, MotionEvent.ACTION_DOWN, downRawX, downRawY);
        }
      }
    }
    if (dragList == null) {
      return super.dispatchTouchEvent(e);
    }
    sendToList(dragList, e, e.getAction(), e.getRawX(), e.getRawY());
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      dragList = null;
    }
    return true;
  }

  /** {@code e} as {@code action}, with its first finger at that point of the screen, for the list (which moves meanwhile). */
  private void sendToList (RecyclerView list, MotionEvent e, int action, float rawX, float rawY) {
    list.getLocationOnScreen(location);
    final MotionEvent copy = MotionEvent.obtain(e);
    copy.setAction(action);
    copy.offsetLocation(rawX - location[0] - e.getX(), rawY - location[1] - e.getY());
    list.dispatchTouchEvent(copy);
    copy.recycle();
  }

  private void reload () {
    tdlib.getStoryList(new TdApi.StoryListMain()).getList(null, items -> UI.post(() -> setOthers(items)));
  }

  private void requestMine () {
    final long self = tdlib.selfChatId();
    if (self == 0) {
      return;
    }
    tdlib.send(new TdApi.GetChatActiveStories(self), (stories, error) -> UI.post(() -> setMine(stories)));
  }

  private void setMine (@Nullable TdApi.ChatActiveStories stories) {
    if (destroyed) {
      return;
    }
    this.mine = stories;
    rebuild();
  }

  private void setOthers (List<TdApi.ChatActiveStories> items) {
    if (destroyed) {
      return;
    }
    others.clear();
    final long self = tdlib.selfChatId();
    for (TdApi.ChatActiveStories item : items) {
      if (item.chatId != self && item.stories != null && item.stories.length > 0) {
        others.add(item);
      }
    }
    rebuild();
  }

  /** What the row was built for (chats, names, rings): it is built again, its photos loaded again, only for a change. */
  private @Nullable String shownItems;

  private void rebuild () {
    if (destroyed) {
      return;
    }
    if (!hasItems()) {
      if (shown > 0) {
        clearWhenFolded = true; // it folds away with the photos in it
      } else {
        clearItems();
      }
      check(true);
      return;
    }
    clearWhenFolded = false;
    final boolean rtl = Lang.rtl();
    final long self = tdlib.selfChatId();
    final boolean mineUp = mine != null && mine.stories.length > 0;
    final String mineName = Lang.getString(R.string.XgramStoryMine);
    final StringBuilder items = new StringBuilder().append(rtl).append(mineUp).append(mineUp && hasUnseen(mine)).append(mineName);
    for (TdApi.ChatActiveStories item : others) {
      items.append('\n').append(item.chatId).append(hasUnseen(item)).append(tdlib.chatTitleShort(item.chatId));
    }
    if (!items.toString().equals(shownItems)) {
      scrollToFirst |= row.getChildCount() == 0 || builtRtl != rtl;
      builtRtl = rtl;
      clearItems();
      shownItems = items.toString();
      row.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
      addItem(new Item(getContext(), self, mineName, mineUp, mineUp && hasUnseen(mine), !mineUp), rtl);
      for (TdApi.ChatActiveStories item : others) {
        addItem(new Item(getContext(), item.chatId, tdlib.chatTitleShort(item.chatId), true, hasUnseen(item), false), rtl);
      }
    }
    check(true);
  }

  /** The app lays its views out left to right: with a right to left language the first photo is the last view. */
  private void addItem (Item item, boolean rtl) {
    if (rtl) {
      row.addView(item, 0);
    } else {
      row.addView(item);
    }
  }

  private void clearItems () {
    shownItems = null;
    for (int i = 0; i < row.getChildCount(); i++) {
      View child = row.getChildAt(i);
      if (child instanceof Item) {
        ((Item) child).performDestroy();
      }
    }
    row.removeAllViews();
  }

  /** Just built: My story shows first (at the right end with a right to left language). */
  private boolean scrollToFirst, builtRtl;

  @Override
  protected void onLayout (boolean changed, int l, int t, int r, int b) {
    super.onLayout(changed, l, t, r, b);
    if (scrollToFirst && getWidth() > 0) {
      scrollToFirst = false;
      scrollTo(Lang.rtl() ? Math.max(0, row.getWidth() - (getWidth() - getPaddingLeft() - getPaddingRight())) : 0, 0);
    }
  }

  @Override
  protected void onScrollChanged (int l, int t, int oldl, int oldt) {
    super.onScrollChanged(l, t, oldl, oldt);
    // Near the last photo: the chats Telegram hasn't sent yet
    final int left = Lang.rtl() ? l : row.getWidth() - getWidth() - l;
    if (l != oldl && left < getWidth()) {
      final StoryList list = tdlib.getStoryList(new TdApi.StoryListMain());
      if (list.canLoad()) {
        list.loadMore(LOAD_COUNT, null);
      }
    }
  }

  /** The language or its direction changed. */
  public void onLanguageChanged () {
    rebuild();
  }

  @Override
  public void onThemeInvalidate (boolean isTempUpdate) {
    for (int i = 0; i < row.getChildCount(); i++) {
      View child = row.getChildAt(i);
      if (child instanceof Item) {
        ((Item) child).updateColors();
      }
    }
    invalidate();
  }

  private static boolean hasUnseen (TdApi.ChatActiveStories stories) {
    for (TdApi.StoryInfo info : stories.stories) {
      if (info.storyId > stories.maxReadStoryId) {
        return true;
      }
    }
    return false;
  }

  /** The chats with stories up, in the row's order: yours first (when one is up), then everyone else's. */
  private long[] chatOrder () {
    final boolean mineUp = mine != null && mine.stories != null && mine.stories.length > 0;
    final long[] order = new long[others.size() + (mineUp ? 1 : 0)];
    int i = 0;
    if (mineUp) {
      order[i++] = tdlib.selfChatId();
    }
    for (TdApi.ChatActiveStories item : others) {
      order[i++] = item.chatId;
    }
    return order;
  }

  private void onItemClick (long chatId, boolean hasStories) {
    if (hasStories) {
      XgramStories.open(owner, chatId, chatOrder()); // a sideways swipe goes on through the row's chats
    } else {
      XgramStoryPost.start(owner.context(), tdlib); // your own, none up: post one
    }
  }

  @Override
  public void draw (@NonNull Canvas c) {
    c.drawColor(backgroundColor());
    super.draw(c);
  }

  /** Expressive: on the app bar's layer, above the chat list's rounded container; classic: the chat list's white. */
  private static int backgroundColor () {
    return Theme.getColor(XgramExpressive.isEnabled() ? ColorId.headerBackground : ColorId.filling);
  }

  @Override
  public void performDestroy () {
    destroyed = true;
    final long self = tdlib.selfChatId();
    if (self != 0) {
      tdlib.listeners().unsubscribeFromChatUpdates(self, selfListener);
    }
    tdlib.listeners().xgramRemoveStoryListener(storyListener);
    XgramSettings.instance().removeListener(settingsListener);
    settle.cancel();
    host.row = null;
    clearItems();
    pager.setTranslationY(baseOffset);
  }

  /** One chat: its photo in a ring (coloured while unseen), its name under it; yours gets a ＋ while none is up. */
  private final class Item extends FrameLayout {
    private final AvatarView avatar;
    private final TextView label;
    private final boolean hasStories, unseen, showPlus;

    Item (Context context, long chatId, CharSequence name, boolean hasStories, boolean unseen, boolean showPlus) {
      super(context);
      this.hasStories = hasStories;
      this.unseen = unseen;
      this.showPlus = showPlus;
      setWillNotDraw(false);
      setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(ITEM_WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT));

      avatar = new AvatarView(context);
      final TdApi.Chat chat = tdlib.chat(chatId);
      if (chatId == tdlib.selfChatId()) {
        avatar.setUser(tdlib, tdlib.myUserId(), false); // your photo, not Saved Messages' bookmark
      } else {
        avatar.setChat(tdlib, chat);
      }
      FrameLayout.LayoutParams avatarParams = new FrameLayout.LayoutParams(Screen.dp(AVATAR_DP), Screen.dp(AVATAR_DP), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      avatarParams.topMargin = Screen.dp(10f);
      addView(avatar, avatarParams);

      label = new TextView(context);
      label.setText(name);
      label.setSingleLine(true);
      label.setEllipsize(TextUtils.TruncateAt.END);
      label.setGravity(Gravity.CENTER_HORIZONTAL);
      label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
      if (XgramExpressive.isEnabled()) {
        label.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_M, false));
      }
      FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      labelParams.topMargin = Screen.dp(10f + AVATAR_DP + 6f);
      labelParams.leftMargin = labelParams.rightMargin = Screen.dp(2f);
      addView(label, labelParams);

      updateColors();

      setOnClickListener(v -> onItemClick(chatId, hasStories));
      if (chatId == tdlib.selfChatId()) {
        setOnLongClickListener(v -> {
          XgramStoryPost.start(owner.context(), tdlib);
          return true;
        });
      }
      // the press shows as a circle around the photo
      com.fahadali.xgram.appearance.XgramPillStateLayer.attach(this, (view, outRect) -> {
        final float cx = view.getWidth() / 2f, r = Screen.dp(AVATAR_DP / 2f + RING_GAP_DP + 3f), cy = Screen.dp(10f + AVATAR_DP / 2f);
        outRect.set(cx - r, cy - r, cx + r, cy + r);
        return com.fahadali.xgram.appearance.XgramPillStateLayer.CORNER_FULL;
      });
    }

    void updateColors () {
      label.setTextColor(XgramExpressive.isEnabled() ? XgramExpressive.color(unseen || showPlus ? XgramExpressive.ON_SURFACE : XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(unseen || showPlus ? ColorId.text : ColorId.textLight));
      avatar.invalidate();
      invalidate();
    }

    @Override
    protected void dispatchDraw (Canvas c) {
      super.dispatchDraw(c);
      final float cx = getWidth() / 2f, cy = Screen.dp(10f + AVATAR_DP / 2f);
      final float radius = Screen.dp(AVATAR_DP / 2f + RING_GAP_DP);
      if (hasStories) {
        final int color = unseen ?
          (XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink)) :
          Theme.getColor(ColorId.iconLight);
        final Paint ring = Paints.getProgressPaint(color, Screen.dp(unseen ? 2.5f : 1.5f));
        final int saveCount = c.save();
        c.translate(avatar.getLeft(), avatar.getTop());
        final boolean isDrawn = avatar.xgramDrawRing(c, Screen.dp(RING_GAP_DP), ring); // Avatar shape
        c.restoreToCount(saveCount);
        if (!isDrawn) {
          c.drawCircle(cx, cy, radius, ring);
        }
      }
      if (showPlus) {
        final float r = Screen.dp(10f);
        final float px = cx + Screen.dp(AVATAR_DP / 2f) * 0.7071f, py = cy + Screen.dp(AVATAR_DP / 2f) * 0.7071f;
        c.drawCircle(px, py, r + Screen.dp(2f), Paints.fillingPaint(backgroundColor()));
        c.drawCircle(px, py, r, Paints.fillingPaint(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink)));
        final Paint plus = Paints.getProgressPaint(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.ON_PRIMARY) : 0xffffffff, Screen.dp(2f));
        final float arm = Screen.dp(5f);
        c.drawLine(px - arm, py, px + arm, py, plus);
        c.drawLine(px, py - arm, px, py + arm, plus);
      }
    }

    void performDestroy () {
      avatar.performDestroy();
    }
  }
}
