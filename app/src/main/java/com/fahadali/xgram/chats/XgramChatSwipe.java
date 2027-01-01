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

import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.appearance.XgramSnackbar;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGChat;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.ChatsController;
import org.thunderdog.challegram.widget.ViewPager;

import me.vkryl.core.ColorUtils;
import tgx.td.ChatPosition;

/**
 * Settings › Chat list › Swipe a chat left: what a swipe on a chat's row does. As it always was (the next folder, or the
 * next tab of the bar) unless the user picks an action. With an action the row comes along with the finger and the action
 * grows out of the gap behind it. With Expressive design the row is held at first: it follows slowly and its neighbours
 * lean along, until it comes loose (a click under the finger, the action takes its strong color) and they spring back.
 */
public final class XgramChatSwipe extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener, RecyclerView.OnChildAttachStateChangeListener {
  /** Stored: only add numbers. */
  public static final int FOLDERS = 0, ARCHIVE = 1, READ = 2, PIN = 3, MUTE = 4, DELETE = 5;
  public static final int[] ACTIONS = {FOLDERS, ARCHIVE, READ, PIN, MUTE, DELETE};

  public static String name (int action) {
    switch (action) {
      case ARCHIVE: return Lang.getString(R.string.XgramChatSwipeArchive);
      case READ: return Lang.getString(R.string.XgramChatSwipeRead);
      case PIN: return Lang.getString(R.string.XgramChatSwipePin);
      case MUTE: return Lang.getString(R.string.XgramChatSwipeMute);
      case DELETE: return Lang.getString(R.string.XgramChatSwipeDelete);
      default: return Lang.getString(R.string.XgramChatSwipeFolders);
    }
  }

  /** The classic design's picker (the Compose page has its own). */
  public static void showPicker (ViewController<?> c, @Nullable Runnable after) {
    final String[] names = new String[ACTIONS.length];
    for (int i = 0; i < ACTIONS.length; i++) {
      names[i] = name(ACTIONS[i]);
    }
    XgramChoice.show(c, Lang.getString(R.string.XgramChatSwipeInfo), names, XgramChoice.indexOf(ACTIONS, XgramSettings.instance().chatSwipe()), (itemView, optionId) -> {
      if (optionId > 0 && optionId <= ACTIONS.length) {
        XgramSettings.instance().setChatSwipe(ACTIONS[optionId - 1]);
        if (after != null) {
          after.run();
        }
      }
      return true;
    });
  }

  // Dragged that far the row comes loose (and holds on again only well before that)
  private static final float LOOSE_DP = 84f, HOLD_DP = 60f;
  /** A flick lets it go earlier. */
  private static final float FLICK_DP = 40f, FLICK_VELOCITY_DP = 900f;
  /** How far the held row follows the finger, and its neighbours the row. */
  private static final float HELD = .62f, NEAR = .22f, FAR = .07f;
  /** An archived chat that is still there after this long comes back (the server said no). */
  private static final long LEAVE_TIMEOUT_MS = 2000L;

  /** {@code c}: a chat list, or All accounts, whose rows each have their own account. */
  public static void attach (ViewController<?> c, RecyclerView list) {
    final XgramChatSwipe swipe = new XgramChatSwipe(c, list);
    list.addOnItemTouchListener(swipe);
    list.addOnChildAttachStateChangeListener(swipe);
    list.addItemDecoration(swipe);
  }

  private final ViewController<?> c;
  private final RecyclerView list;

  private @Nullable ChatView candidate, row;
  private Tdlib tdlib; // the row's account
  private long chatId;
  private int action;
  private @DrawableRes int icon;
  private @Nullable Drawable drawable;
  private @Nullable VelocityTracker velocity;
  private float downX, downY, dragged;
  private boolean dragging, loose, leaving;

  /** The row's way once the finger is off it, in px. */
  private final XgramExpressive.Spring way;
  /** 0: held, 1: loose. */
  private final XgramExpressive.Spring free;
  private final Runnable comeBack = () -> {
    if (row != null && leaving) {
      leaving = false;
      way().animateTo(0f);
    }
  };

  private XgramChatSwipe (ViewController<?> c, RecyclerView list) {
    this.c = c;
    this.list = list;
    this.way = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 0f, (s, value) -> move()).setThreshold(.5f).setEndListener(() -> {
      if (!dragging && !leaving) {
        reset();
      }
    });
    this.free = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, 0f, (s, value) -> move());
  }

  private XgramExpressive.Spring way () {
    return way;
  }

  /** The side the row goes to: 1 right, -1 left (the way the next folder comes from). */
  private static int side () {
    return Lang.rtl() ? 1 : -1;
  }

  private TdApi.ChatList chatList () {
    return c instanceof ChatsController ? ((ChatsController) c).chatList() : ChatPosition.CHAT_LIST_MAIN;
  }

  // What the swipe does for a chat; false: nothing, the swipe is the folders' as always

  private boolean prepare (@NonNull ChatView view) {
    final TGChat item = view.getChat();
    final Tdlib tdlib = view.tdlib();
    final int action = XgramSettings.instance().chatSwipe();
    if (action == FOLDERS || item == null || item.isArchive() || item.xgramCommunityId() != 0 || c.inSelectMode() || c.getParentOrSelf().inSelectMode()) { // a folder's page: Main has the selection
      return false;
    }
    final long chatId = item.getChatId();
    final TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null) {
      return false;
    }
    final int icon;
    switch (action) {
      case ARCHIVE:
        if (!tdlib.canArchiveOrUnarchiveChat(chat) && !XgramLocalArchive.canArchiveLocally(tdlib, chat)) {
          return false;
        }
        icon = XgramLocalArchive.chatArchived(tdlib, chat) ? R.drawable.baseline_unarchive_24 : R.drawable.baseline_archive_24;
        break;
      case READ: {
        final boolean canRead = tdlib.canMarkAsRead(chat);
        if (canRead && chat.unreadCount != 0 && tdlib.hasPasscode(chat)) {
          return false; // as in the chat's menu
        }
        icon = canRead ? Config.ICON_MARK_AS_READ : Config.ICON_MARK_AS_UNREAD;
        break;
      }
      case PIN: {
        final TdApi.ChatPosition position = ChatPosition.findPosition(chat, chatList());
        if (position == null) {
          return false;
        }
        icon = position.isPinned ? R.drawable.deproko_baseline_pin_undo_24 : R.drawable.deproko_baseline_pin_24;
        break;
      }
      case MUTE:
        if (tdlib.isSelfChat(chatId) || tdlib.scopeNotificationSettings(chatId) == null) {
          return false;
        }
        icon = tdlib.chatNotificationsEnabled(chatId) ? R.drawable.baseline_notifications_off_24 : R.drawable.baseline_notifications_24;
        break;
      case DELETE:
        icon = R.drawable.baseline_delete_24;
        break;
      default:
        return false;
    }
    this.action = action;
    this.icon = icon;
    this.chatId = chatId;
    this.tdlib = tdlib;
    return true;
  }

  /** Archived out of this list: the row goes on instead of coming back. */
  private boolean leavesList () {
    return action == ARCHIVE && !TD.isChatListFolder(chatList());
  }

  private void perform () {
    final Tdlib tdlib = this.tdlib;
    final TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null) {
      return;
    }
    final long chatId = this.chatId;
    final TdApi.ChatList chatList = chatList();
    switch (action) {
      case ARCHIVE: {
        final boolean unarchive = XgramLocalArchive.chatArchived(tdlib, chat);
        run(tdlib, chatList, chatId, unarchive ? R.id.btn_unarchiveChat : R.id.btn_archiveChat);
        if (leavesList()) { // in a folder Telegram X says it itself
          final String text = Lang.getString(unarchive ? R.string.XgramChatSwipeUnarchived : R.string.XgramChatSwipeArchived);
          if (!XgramSnackbar.showUndo(text, () -> run(tdlib, chatList, chatId, unarchive ? R.id.btn_archiveChat : R.id.btn_unarchiveChat))) {
            UI.showToast(text, Toast.LENGTH_SHORT);
          }
        }
        break;
      }
      case READ:
        run(tdlib, chatList, chatId, tdlib.canMarkAsRead(chat) ? R.id.btn_markChatAsRead : R.id.btn_markChatAsUnread);
        break;
      case PIN: {
        final TdApi.ChatPosition position = ChatPosition.findPosition(chat, chatList);
        if (position != null) {
          run(tdlib, chatList, chatId, position.isPinned ? R.id.btn_unpinChat : R.id.btn_pinChat);
        }
        break;
      }
      case MUTE:
        tdlib.setMuteFor(chatId, tdlib.chatNotificationsEnabled(chatId) ? TdlibUi.MUTE_FOREVER : 0);
        break;
      case DELETE:
        tdlib.ui().showDeleteChatConfirm(c, chatId); // asks first, as always
        break;
    }
  }

  private void run (Tdlib tdlib, TdApi.ChatList chatList, long chatId, int actionId) {
    final ViewController<?> on = c.isDestroyed() ? UI.getCurrentStackItem() : c; // Undo is there longer than All accounts may be
    if (on != null) {
      tdlib.ui().processChatAction(on, chatList, chatId, null, new TdApi.MessageSourceChatList(), actionId, null);
    }
  }

  // Touches

  @Override
  public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        candidate = null;
        final View view = rv.findChildViewUnder(e.getX(), e.getY());
        if (view instanceof ChatView && XgramSettings.instance().chatSwipe() != FOLDERS) {
          if (leaving) { // the row before it is still on its way out: nothing happens, but it isn't the pager's swipe either
            reserve(rv);
            return false;
          }
          if (row != null) {
            reset(); // caught on its way back
          }
          if (prepare((ChatView) view)) {
            candidate = (ChatView) view;
            downX = e.getX();
            downY = e.getY();
            if (velocity == null) {
              velocity = VelocityTracker.obtain();
            } else {
              velocity.clear();
            }
            velocity.addMovement(e);
            reserve(rv);
          }
        }
        return false;
      }
      case MotionEvent.ACTION_POINTER_DOWN:
        candidate = null;
        return false;
      case MotionEvent.ACTION_MOVE: {
        if (candidate == null) {
          return false;
        }
        velocity.addMovement(e);
        final float dx = (e.getX() - downX) * side(), dy = Math.abs(e.getY() - downY);
        final float slop = Screen.getTouchSlop();
        if (dx < -slop || (dy > slop && dy > Math.abs(dx)) || rv.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
          candidate = null;
          return false;
        }
        if (dx > slop && dx > dy * 1.3f) {
          row = candidate;
          candidate = null;
          dragging = true;
          loose = false;
          free.setValue(0f);
          dragged = dx - slop;
          drawable = Drawables.get(icon);
          rv.getParent().requestDisallowInterceptTouchEvent(true);
          move();
          return true;
        }
        return false;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        candidate = null;
        return false;
    }
    return false;
  }

  /** The folders' pager, and the bar's next tab, leave this gesture alone when it goes to the row's side. */
  private static void reserve (RecyclerView rv) {
    final ViewPager pager = Views.findAncestor(rv, ViewPager.class, false);
    if (pager != null) {
      pager.xgramReserveSwipe(side());
    }
  }

  @Override
  public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    if (!dragging) {
      return;
    }
    if (velocity != null) {
      velocity.addMovement(e);
    }
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_MOVE:
        dragged = Math.max(0f, (e.getX() - downX) * side() - Screen.getTouchSlop());
        setLoose(dragged >= Screen.dp(loose ? HOLD_DP : LOOSE_DP));
        move();
        break;
      case MotionEvent.ACTION_UP: {
        float speed = 0f;
        if (velocity != null) {
          velocity.computeCurrentVelocity(1000);
          speed = velocity.getXVelocity() * side();
        }
        if (loose ? speed < -Screen.dp(FLICK_VELOCITY_DP) : speed > Screen.dp(FLICK_VELOCITY_DP) && dragged >= Screen.dp(FLICK_DP)) {
          setLoose(!loose); // thrown back, or thrown away
        }
        release(loose, speed);
        break;
      }
      case MotionEvent.ACTION_POINTER_DOWN: // a second finger: where the first one is can't be told apart any more
      case MotionEvent.ACTION_CANCEL:
        release(false, 0f);
        break;
    }
  }

  @Override
  public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }

  private void setLoose (boolean loose) {
    if (this.loose != loose) {
      this.loose = loose;
      XgramHaptics.gestureThreshold(list, loose);
      free.animateTo(loose ? 1f : 0f);
    }
  }

  private void release (boolean act, float speed) {
    final float from = shown();
    dragging = false;
    if (row == null) {
      return;
    }
    way.setValue(from);
    if (act && leavesList()) {
      leaving = true;
      way.setToken(XgramExpressive.EFFECTS_DEFAULT); // no bounce at the edge
      way.animateTo(list.getWidth(), Math.max(0f, speed));
      list.postDelayed(comeBack, LEAVE_TIMEOUT_MS);
    } else {
      if (!act) {
        free.animateTo(0f);
      }
      way.setToken(XgramExpressive.SPATIAL_DEFAULT);
      way.animateTo(0f);
    }
    if (act) {
      perform();
    }
  }

  private void reset () {
    list.removeCallbacks(comeBack);
    dragging = loose = leaving = false;
    dragged = 0f;
    way.setValue(0f);
    free.setValue(0f);
    row = null;
    for (int i = 0; i < list.getChildCount(); i++) {
      final View view = list.getChildAt(i);
      if (view instanceof ChatView) {
        view.setTranslationX(0f);
      }
    }
    list.invalidate();
  }

  @Override
  public void onChildViewAttachedToWindow (@NonNull View view) { }

  @Override
  public void onChildViewDetachedFromWindow (@NonNull View view) {
    if (view == candidate) {
      candidate = null;
    }
    if (view == row) {
      view.setTranslationX(0f);
      reset();
    } else if (row != null && view instanceof ChatView) {
      view.setTranslationX(0f);
    }
  }

  // The rows

  /** How far the row is from its place, in px. */
  private float shown () {
    if (!dragging) {
      return way.getValue();
    }
    return isExpressive() ? dragged * (HELD + (1f - HELD) * free.getValue()) : dragged;
  }

  private static boolean isExpressive () {
    return XgramExpressive.isEnabled() && !XgramMotion.reduce();
  }

  private void move () {
    final ChatView row = this.row;
    if (row == null) {
      return;
    }
    final float shown = shown();
    final float lean = isExpressive() && !leaving ? shown * (1f - free.getValue()) : 0f;
    final int place = list.getChildAdapterPosition(row);
    for (int i = 0; i < list.getChildCount(); i++) {
      final View view = list.getChildAt(i);
      if (view == row) {
        view.setTranslationX(shown * side());
      } else if (view instanceof ChatView) {
        final int other = list.getChildAdapterPosition(view);
        final int distance = place != RecyclerView.NO_POSITION && other != RecyclerView.NO_POSITION ? Math.abs(other - place) : 0;
        view.setTranslationX(lean * (distance == 1 ? NEAR : distance == 2 ? FAR : 0f) * side());
      }
    }
    list.invalidate();
  }

  private final RectF rect = new RectF();

  @Override
  public void onDraw (@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
    final ChatView row = this.row;
    if (row == null) {
      return;
    }
    if (row.getChatId() != chatId) {
      parent.post(() -> {
        if (this.row == row && row.getChatId() != chatId) {
          reset(); // the list gave the row to another chat
        }
      });
      return;
    }
    final float shown = shown(), alpha = row.getAlpha();
    if (shown <= 0f || alpha <= 0f) {
      return;
    }
    final float top = row.getTop() + row.getTranslationY(), bottom = top + row.getHeight();
    final boolean toLeft = side() < 0;
    final int width = parent.getWidth();
    final float free = this.free.getValue(), part = XgramMotion.clamp01(free);
    if (XgramExpressive.isEnabled()) {
      // The row is a card of its own while it is away from its place
      final float inset = Screen.dp(3f), corner = Screen.dp(28f);
      rect.set(toLeft ? -shown - corner : shown, top + inset, toLeft ? width - shown : width + shown + corner, bottom - inset);
      canvas.drawRoundRect(rect, corner, corner, Paints.fillingPaint(XgramExpressive.withAlpha(XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGHEST), XgramMotion.clamp01(shown / Screen.dp(20f)) * alpha)));
      final float gap = Screen.dp(8f), w = shown - gap * 2;
      if (w <= 0f) {
        return;
      }
      // The action: squeezed out of the gap, then as tall as the row and square-shouldered once it is loose
      final float full = bottom - top - inset * 2, h = Math.min(full, full * (.7f + .3f * free)), middle = (top + bottom) / 2f;
      rect.set(toLeft ? width - gap - w : gap, middle - h / 2f, toLeft ? width - gap : gap + w, middle + h / 2f);
      final float pill = Math.min(w, h) / 2f, radius = Math.min(pill, pill + (Screen.dp(20f) - pill) * part);
      final boolean danger = action == DELETE;
      canvas.drawRoundRect(rect, radius, radius, Paints.fillingPaint(XgramExpressive.withAlpha(ColorUtils.fromToArgb(
        XgramExpressive.color(danger ? XgramExpressive.ERROR_CONTAINER : XgramExpressive.SECONDARY_CONTAINER),
        XgramExpressive.color(danger ? XgramExpressive.ERROR : XgramExpressive.PRIMARY), part), alpha)));
      final float seen = XgramMotion.clamp01((w - Screen.dp(20f)) / Screen.dp(20f));
      if (seen > 0f && drawable != null) {
        drawIcon(canvas, drawable, rect.centerX(), middle, seen * (.85f + .25f * free), XgramExpressive.withAlpha(ColorUtils.fromToArgb(
          XgramExpressive.color(danger ? XgramExpressive.ON_ERROR_CONTAINER : XgramExpressive.ON_SECONDARY_CONTAINER),
          XgramExpressive.color(danger ? XgramExpressive.ON_ERROR : XgramExpressive.ON_PRIMARY), part), seen * alpha));
      }
    } else {
      rect.set(toLeft ? width - shown : 0f, top, toLeft ? width : shown, bottom);
      canvas.drawRect(rect, Paints.fillingPaint(XgramExpressive.withAlpha(ColorUtils.fromToArgb(Theme.getColor(ColorId.background), Theme.getColor(action == DELETE ? ColorId.fillingNegative : ColorId.fillingPositive), part), alpha)));
      if (drawable != null) {
        canvas.save();
        canvas.clipRect(rect);
        final float x = Screen.dp(36f);
        drawIcon(canvas, drawable, toLeft ? width - x : x, (top + bottom) / 2f, .9f + .1f * free, XgramExpressive.withAlpha(ColorUtils.fromToArgb(Theme.getColor(ColorId.icon), action == DELETE ? 0xffffffff : Theme.getColor(ColorId.fillingPositiveContent), part), alpha));
        canvas.restore();
      }
    }
  }

  private static void drawIcon (Canvas canvas, Drawable drawable, float x, float y, float scale, int color) {
    canvas.save();
    canvas.scale(scale, scale, x, y);
    Drawables.draw(canvas, drawable, x - drawable.getMinimumWidth() / 2f, y - drawable.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(color));
    canvas.restore();
  }
}
