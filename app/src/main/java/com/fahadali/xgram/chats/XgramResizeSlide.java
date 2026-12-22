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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;

import org.thunderdog.challegram.component.chat.MessagesManager;
import org.thunderdog.challegram.data.TGMessage;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ViewUtils;

/**
 * An edited message (more text, a link preview that arrives, a translation) takes its new height in one frame, and the
 * chat jumped with it. The messages around it are held where they were and slide to their new place, and the edited one
 * opens towards them. Only drawing is moved: the layout, the scroll position and the touches are where they end up.
 */
public final class XgramResizeSlide {
  private static final class Moved {
    final View view;
    /** From where it was to its place (0). */
    final float from;
    /** The part of the changed message that isn't open yet, at its top and its bottom. */
    final int hiddenTop, hiddenBottom;

    Moved (View view, float from, int hiddenTop, int hiddenBottom) {
      this.view = view;
      this.from = from;
      this.hiddenTop = hiddenTop;
      this.hiddenBottom = hiddenBottom;
    }
  }

  private final RecyclerView list;
  /** Where each message shows (its top and bottom, px) before the change: until the next layout. */
  private @Nullable IdentityHashMap<TGMessage, int[]> before;
  private final List<TGMessage> changed = new ArrayList<>(2);
  private final List<Moved> moved = new ArrayList<>();
  private @Nullable ValueAnimator animator;

  public XgramResizeSlide (RecyclerView list) {
    this.list = list;
  }

  public boolean isFor (RecyclerView list) {
    return this.list == list;
  }

  private static @Nullable TGMessage messageOf (View view) {
    return view instanceof MessagesManager.MessageProvider ? ((MessagesManager.MessageProvider) view).getMessage() : null;
  }

  private static int hiddenTop (View view) {
    final Rect clip = view.getClipBounds();
    return clip != null ? clip.top : 0;
  }

  private static int hiddenBottom (View view) {
    final Rect clip = view.getClipBounds();
    return clip != null ? Math.max(0, view.getHeight() - clip.bottom) : 0;
  }

  /** Main thread, before the layout: {@code message} has another height now. */
  public void onHeightChange (TGMessage message) {
    if (before != null) {
      if (!changed.contains(message)) {
        changed.add(message); // several in one go
      }
      return;
    }
    if (XgramMotion.reduce() || !list.isAttachedToWindow() || !list.isShown() || list.isInLayout() || list.isAnimating() ||
      list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
      return;
    }
    final IdentityHashMap<TGMessage, int[]> shown = new IdentityHashMap<>();
    for (int i = 0; i < list.getChildCount(); i++) {
      final View view = list.getChildAt(i);
      final TGMessage at = messageOf(view);
      if (at != null) {
        final int offset = Math.round(view.getTranslationY()); // it may still be on its way
        shown.put(at, new int[] {view.getTop() + offset + hiddenTop(view), view.getBottom() + offset - hiddenBottom(view)});
      }
    }
    if (!shown.containsKey(message)) {
      return; // out of sight
    }
    before = shown;
    changed.add(message);
    ViewUtils.runJustBeforeBeingDrawn(list, this::onLaidOut);
    list.invalidate();
  }

  private void onLaidOut () {
    final IdentityHashMap<TGMessage, int[]> shown = before;
    before = null;
    final List<TGMessage> resized = new ArrayList<>(changed);
    changed.clear();
    stop();
    if (shown == null || !list.isAttachedToWindow() || list.isAnimating() || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
      return;
    }
    // Top to bottom, so one that just came into sight goes along with its neighbor
    final List<View> views = new ArrayList<>(list.getChildCount());
    for (int i = 0; i < list.getChildCount(); i++) {
      views.add(list.getChildAt(i));
    }
    java.util.Collections.sort(views, (a, b) -> Integer.compare(a.getTop(), b.getTop()));
    final int count = views.size(), limit = list.getHeight();
    final float[] offsets = new float[count];
    final boolean[] known = new boolean[count];
    boolean any = false;
    for (int i = 0; i < count; i++) {
      final View view = views.get(i);
      final TGMessage message = messageOf(view);
      final int[] was = message != null ? shown.get(message) : null;
      if (was == null) {
        continue;
      }
      known[i] = true;
      if (resized.contains(message)) {
        // It stays in its place; the end that moved away opens
        final int top = Math.max(0, Math.min(view.getHeight(), was[0] - view.getTop()));
        final int bottom = Math.max(0, Math.min(view.getHeight() - top, view.getBottom() - was[1]));
        if (top + bottom > 0 && top + bottom < view.getHeight()) {
          moved.add(new Moved(view, 0f, top, bottom));
          any = true;
        }
      } else {
        offsets[i] = was[0] - view.getTop();
      }
      if (Math.abs(offsets[i]) > limit) {
        moved.clear();
        return; // the chat went somewhere else
      }
    }
    for (int i = 0; i < count; i++) {
      final View view = views.get(i);
      if (!known[i]) {
        offsets[i] = neighborOffset(offsets, known, views, resized, i);
      }
      if (Math.abs(offsets[i]) >= 1f) {
        moved.add(new Moved(view, offsets[i], 0, 0));
        any = true;
      }
    }
    if (!any) {
      return;
    }
    apply(0f);
    final int token = XgramExpressive.STD_SPATIAL_DEFAULT; // no bounce: the messages touch each other
    final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
    animator.setInterpolator(XgramAppMotion.interpClamped(token, AnimatorUtils.DECELERATE_INTERPOLATOR));
    animator.setDuration(XgramAppMotion.duration(token, 200L));
    animator.addUpdateListener(a -> {
      if (this.animator == a) {
        apply((float) a.getAnimatedValue());
      }
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (XgramResizeSlide.this.animator == animation) {
          stop();
        }
      }
    });
    this.animator = animator;
    animator.start();
  }

  /** What came into sight moves as the nearest message on its side of the changed one. */
  private static float neighborOffset (float[] offsets, boolean[] known, List<View> views, List<TGMessage> resized, int index) {
    for (int distance = 1; distance < offsets.length; distance++) {
      for (int side = -1; side <= 1; side += 2) {
        final int i = index + side * distance;
        if (i >= 0 && i < offsets.length && known[i] && !resized.contains(messageOf(views.get(i)))) {
          return offsets[i];
        }
      }
    }
    return 0f;
  }

  private final Rect clip = new Rect();

  private void apply (float done) {
    final float left = 1f - done;
    for (Moved one : moved) {
      if (one.hiddenTop != 0 || one.hiddenBottom != 0) {
        clip.set(0, Math.round(one.hiddenTop * left), one.view.getWidth(), one.view.getHeight() - Math.round(one.hiddenBottom * left));
        one.view.setClipBounds(clip);
      } else {
        one.view.setTranslationY(one.from * left);
      }
    }
  }

  /** Everything is in its place, at once. */
  public void stop () {
    final ValueAnimator animator = this.animator;
    this.animator = null;
    if (animator != null) {
      animator.cancel();
    }
    for (Moved one : moved) {
      one.view.setTranslationY(0f);
      one.view.setClipBounds(null);
    }
    moved.clear();
  }
}
