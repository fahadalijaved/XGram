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
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.collection.LongSparseArray;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.activity.XgramActivityUndoBar;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramSnackbar;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.MessagesHolder;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.unsorted.AppContext;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import me.vkryl.core.ArrayUtils;

/**
 * Undo after deleting (Chats and messages, Message box and sending): a deleted or left chat, a cleared history and,
 * if wanted, deleted messages wait a few seconds with an Undo before Telegram is told. A chat leaves the list at once,
 * messages fade until they go. Nothing is lost by the wait: leaving the app, or deleting something else, does it right
 * away, and if the app is killed meanwhile, nothing was deleted.
 */
public final class XgramUndoDelete {
  private XgramUndoDelete () { }

  public static final int OFF = 0, CHATS = 1, MESSAGES_TOO = 2;

  private static final long WAIT_MS = 5000L;
  /** What was deleted stays out of sight until Telegram's own update has taken it away; after an error it is back. */
  private static final long SETTLE_MS = 4000L;
  private static final float FADED = .35f;

  private static final class Pending {
    final Tdlib tdlib;
    /** Gone from the chat lists meanwhile. */
    final long[] chatIds;
    /** Faded in their chats meanwhile. */
    final @Nullable LongSparseArray<long[]> messages;
    final Runnable act;
    boolean isOver;

    Pending (Tdlib tdlib, long[] chatIds, @Nullable LongSparseArray<long[]> messages, Runnable act) {
      this.tdlib = tdlib;
      this.chatIds = chatIds;
      this.messages = messages;
      this.act = act;
    }
  }

  private static final List<Pending> hidden = new CopyOnWriteArrayList<>();
  private static @Nullable Pending waiting;
  private static @Nullable Runnable due;
  private static @Nullable XgramActivityUndoBar classicBar;
  /** A field: UI keeps its listeners weakly. */
  private static final UI.StateListener STATE = state -> {
    if (state != UI.State.RESUMED) {
      finish();
    }
  };
  private static boolean hasStateListener;

  public static String name (int mode) {
    return Lang.getString(mode == MESSAGES_TOO ? R.string.XgramUndoDeleteAll : mode == CHATS ? R.string.XgramUndoDeleteChats : R.string.XgramUndoDeleteOff);
  }

  /** Any thread. */
  public static boolean isHidden (Tdlib tdlib, long chatId) {
    for (Pending pending : hidden) {
      if (pending.tdlib == tdlib && ArrayUtils.contains(pending.chatIds, chatId)) {
        return true;
      }
    }
    return false;
  }

  /** Deletes or leaves chats: they leave the list now, {@code act} runs after the wait. */
  public static void chats (Tdlib tdlib, long[] chatIds, CharSequence text, Runnable act) {
    UI.post(() -> hold(new Pending(tdlib, chatIds, null, act), CHATS, text));
  }

  /** Clears a history: the chat stays in the list. */
  public static void history (Tdlib tdlib, Runnable act) {
    UI.post(() -> hold(new Pending(tdlib, new long[0], null, act), CHATS, Lang.getString(R.string.XgramUndoDeleteHistory)));
  }

  public static void messages (Tdlib tdlib, LongSparseArray<long[]> messages, Runnable act) {
    int count = 0;
    for (int i = 0; i < messages.size(); i++) {
      count += messages.valueAt(i).length;
    }
    final CharSequence text = count == 1 ? Lang.getString(R.string.XgramUndoDeleteMessage) : Lang.getString(R.string.XgramUndoDeleteMessages, count);
    UI.post(() -> hold(new Pending(tdlib, new long[0], messages, act), MESSAGES_TOO, text));
  }

  @UiThread
  private static void hold (Pending pending, int mode, CharSequence text) {
    finish(); // only the last one can be undone
    if (XgramSettings.instance().undoDelete() < mode || UI.getUiState() != UI.State.RESUMED) {
      pending.act.run();
      return;
    }
    if (!hasStateListener) {
      hasStateListener = true;
      UI.addStateListener(STATE);
    }
    waiting = pending;
    hidden.add(pending);
    show(pending);
    // Once the question's sheet is gone, and the chat with it: the bar belongs to the screen that is there then
    UI.post(() -> {
      if (waiting != pending) {
        return;
      }
      if (!showBar(text, () -> undo(pending))) {
        finish();
        return;
      }
      UI.post(due = () -> {
        if (waiting == pending) {
          finish();
        }
      }, waitMillis());
    }, 260L);
  }

  /** 5 seconds, or longer when accessibility asks for more time to act; the bar does the same. */
  private static long waitMillis () {
    final AccessibilityManager manager = (AccessibilityManager) AppContext.get().getSystemService(Context.ACCESSIBILITY_SERVICE);
    return manager == null ? WAIT_MS : manager.getRecommendedTimeoutMillis((int) WAIT_MS,
      AccessibilityManager.FLAG_CONTENT_TEXT | AccessibilityManager.FLAG_CONTENT_ICONS | AccessibilityManager.FLAG_CONTENT_CONTROLS);
  }

  @UiThread
  private static boolean showBar (CharSequence text, Runnable undo) {
    if (XgramExpressive.isEnabled()) {
      return XgramSnackbar.showUndo(text, undo);
    }
    final ViewController<?> c = UI.getCurrentStackItem();
    if (classicBar != null) {
      classicBar.destroy();
    }
    classicBar = c != null ? new XgramActivityUndoBar(c, () -> classicBar = null) : null;
    return classicBar != null && classicBar.show(text.toString(), Lang.getString(R.string.XgramR5SheetsUndo), undo, c.xgramBottomInset(),
      c instanceof MessagesController ? ((MessagesController) c).xgramMessageBoxHeight() : 0);
  }

  @UiThread
  private static void undo (Pending pending) {
    if (waiting != pending || pending.isOver) {
      UI.showToast(R.string.XgramUndoDeleteLate, Toast.LENGTH_SHORT);
      return;
    }
    waiting = null;
    pending.isOver = true;
    if (due != null) {
      UI.cancel(due);
    }
    hidden.remove(pending);
    show(pending);
  }

  /** What still waits is done now. */
  @UiThread
  private static void finish () {
    final Pending pending = waiting;
    if (pending == null) {
      return;
    }
    waiting = null;
    pending.isOver = true;
    if (due != null) {
      UI.cancel(due);
    }
    pending.act.run();
    UI.post(() -> {
      hidden.remove(pending);
      show(pending);
    }, SETTLE_MS);
  }

  @UiThread
  private static void show (Pending pending) {
    if (pending.chatIds.length > 0) {
      XgramHiddenChats.notifyChanged(pending.tdlib, pending.chatIds);
    }
    if (pending.messages == null) {
      return;
    }
    final ViewController<?> c = UI.getCurrentStackItem();
    final RecyclerView list = c instanceof MessagesController ? ((MessagesController) c).getMessagesView() : null;
    if (list == null) {
      return;
    }
    for (int i = 0; i < list.getChildCount(); i++) {
      final View view = list.getChildAt(i);
      final MessageView messageView = MessagesHolder.findMessageView(view);
      final TGMessage message = messageView != null ? messageView.getMessage() : null;
      if (message != null) {
        final float alpha = isFaded(message) ? FADED : 1f;
        if (view.getAlpha() != alpha) {
          view.animate().alpha(alpha).setDuration(150L);
        }
      }
    }
  }

  private static boolean isFaded (TGMessage message) {
    for (Pending pending : hidden) {
      final long[] ids = pending.messages != null && pending.tdlib == message.tdlib() ? pending.messages.get(message.getChatId()) : null;
      if (ids != null) {
        for (long id : ids) {
          if (message.isDescendantOrSelf(id)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  /** A row of a chat shows this message now. */
  @UiThread
  public static void bind (View view, TGMessage message) {
    final float alpha = !hidden.isEmpty() && isFaded(message) ? FADED : 1f;
    if (view.getAlpha() != alpha && (alpha != 1f || view.getAlpha() == FADED)) {
      view.setAlpha(alpha);
    }
  }
}
