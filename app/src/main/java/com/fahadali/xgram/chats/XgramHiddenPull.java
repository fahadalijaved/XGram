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
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;

import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.core.ColorUtils;

/**
 * Hidden chats' pull: in All chats (once the Archive row is out, so the first pull still reveals the Archive) and in
 * the Archive, pulling the list down from its top shows a pill ("Pull down for hidden chats",
 * then "Release for hidden chats" past the threshold, with a tick); letting go past it asks for the Hidden chats
 * password. Only once the account has hidden chats, so the gesture gives nothing away otherwise.
 */
public final class XgramHiddenPull extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener, FactorAnimator.Target {
  private static final float THRESHOLD_DP = 96f, MAX_DP = 160f;

  private final ViewController<?> context;
  private final RecyclerView list;
  @Nullable private final me.vkryl.core.lambda.FutureBool canStart;
  private float downX, downY, lastY, offset;
  private boolean tracking, pulling, armed;
  private final FactorAnimator back = new FactorAnimator(0, this, me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR, 220L);
  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF();

  private XgramHiddenPull (ViewController<?> context, RecyclerView list, @Nullable me.vkryl.core.lambda.FutureBool canStart) {
    this.context = context;
    this.list = list;
    this.canStart = canStart;
  }

  /** [canStart]: whether a pull may start now (All chats: only once the Archive row shows, so the first pull reveals it). */
  public static void attach (ViewController<?> context, RecyclerView list, @Nullable me.vkryl.core.lambda.FutureBool canStart) {
    XgramHiddenPull pull = new XgramHiddenPull(context, list, canStart);
    list.addOnItemTouchListener(pull);
    list.addItemDecoration(pull);
  }

  private boolean enabled () {
    return XgramHiddenChats.hasAny(context.tdlib());
  }

  @Override
  public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        tracking = enabled() && (canStart == null || canStart.getBoolValue());
        pulling = false;
        downX = e.getX();
        downY = lastY = e.getY();
        return false;
      case MotionEvent.ACTION_MOVE: {
        if (!tracking) {
          return false;
        }
        final float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > Screen.getTouchSlop() && Math.abs(dx) > Math.abs(dy)) {
          tracking = false;
          return false;
        }
        if (dy > Screen.getTouchSlop() && !rv.canScrollVertically(-1)) {
          pulling = true;
          armed = false;
          lastY = e.getY();
          rv.getParent().requestDisallowInterceptTouchEvent(true);
          return true;
        }
        if (dy < -Screen.getTouchSlop()) {
          tracking = false;
        }
        return false;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        tracking = false;
        return false;
    }
    return false;
  }

  @Override
  public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_MOVE: {
        final float dy = e.getY() - lastY;
        lastY = e.getY();
        final float max = Screen.dp(MAX_DP);
        final float resistance = offset < Screen.dp(THRESHOLD_DP) ? .6f : .25f;
        setOffset(Math.max(0f, Math.min(max, offset + dy * resistance)));
        break;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        final boolean open = e.getActionMasked() == MotionEvent.ACTION_UP && armed;
        pulling = false;
        tracking = false;
        back.forceFactor(offset / Screen.dp(MAX_DP));
        back.animateTo(0f);
        if (open) {
          rv.post(() -> XgramHiddenChats.open(context));
        }
        break;
      }
    }
  }

  @Override
  public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }

  private void setOffset (float offset) {
    this.offset = offset;
    final boolean nowArmed = offset >= Screen.dp(THRESHOLD_DP);
    if (pulling && nowArmed != armed) {
      armed = nowArmed;
      if (armed) {
        XgramHaptics.pullArmed(list);
      } else {
        XgramHaptics.gestureThreshold(list, false);
      }
    }
    list.invalidate();
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    if (!pulling) {
      offset = factor * Screen.dp(MAX_DP);
      list.invalidate();
    }
  }

  @Override
  public void onDrawOver (@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
    if (offset <= 0f) {
      return;
    }
    final float progress = Math.min(1f, offset / Screen.dp(THRESHOLD_DP));
    final boolean ready = offset >= Screen.dp(THRESHOLD_DP);
    final String label = Lang.getString(ready ? R.string.XgramHiddenChatsRelease : R.string.XgramHiddenChatsPull);
    text.setTypeface(Fonts.getRobotoMedium());
    text.setTextSize(Screen.dp(14f));
    final boolean m3 = XgramExpressive.isEnabled();
    final int bg = m3 ? XgramExpressive.color(ready ? XgramExpressive.PRIMARY_CONTAINER : XgramExpressive.SECONDARY_CONTAINER) : Theme.getColor(ready ? ColorId.fillingPositive : ColorId.filling);
    final int fg = m3 ? XgramExpressive.color(ready ? XgramExpressive.ON_PRIMARY_CONTAINER : XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ready ? ColorId.fillingPositiveContent : ColorId.text);
    final float textWidth = text.measureText(label);
    final float height = Screen.dp(40f), padding = Screen.dp(20f);
    final float width = textWidth + padding * 2;
    final float cx = parent.getWidth() / 2f;
    final float top = parent.getPaddingTop() - height + Math.min(offset, Screen.dp(THRESHOLD_DP) + Screen.dp(12f)) - Screen.dp(4f);
    rect.set(cx - width / 2f, top, cx + width / 2f, top + height);
    fill.setColor(ColorUtils.alphaColor(progress, bg));
    c.drawRoundRect(rect, height / 2f, height / 2f, fill);
    text.setColor(ColorUtils.alphaColor(progress, fg));
    c.drawText(label, cx - textWidth / 2f, top + height / 2f + Screen.dp(5f), text);
  }
}
