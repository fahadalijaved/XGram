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
package com.fahadali.xgram.appearance;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.fahadali.xgram.chats.XgramCrossAccountForward;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibBadgeCounter;
import org.thunderdog.challegram.theme.ThemeInvalidateListener;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.ColorUtils;
import me.vkryl.core.lambda.Destroyable;

/**
 * The filters of All accounts, under its title: Unread, then one for each account with its photo (one or none). M3
 * filter chips, as Activity's (XgramActivityChips) and the topic search's (XgramTopicFilterChips): 32dp with 8dp corners
 * in a row that scrolls sideways, each taking taps over the row's whole height. A chosen account's check lies on its
 * photo, so the chip keeps its width. Tapping a chosen chip takes the filter away again. What is unread is on a
 * badge after the name, by the side menu's own count, none at 0.
 */
@SuppressLint("ViewConstructor")
public final class XgramAccountChips extends HorizontalScrollView implements Destroyable, ThemeInvalidateListener {
  public interface Listener {
    /** {@code onlyAccountId}: {@link TdlibAccount#NO_ID} for all of them. */
    void onAccountFilterChanged (boolean onlyUnread, int onlyAccountId);
  }

  private static final float ROW_HEIGHT = 48f, CHIP_HEIGHT = 32f, GAP = 8f, SIDE = 16f, VERTICAL = 4f, MAX_WIDTH = 200f;

  /** The row's height in px. */
  public static int height () {
    return Screen.dp(ROW_HEIGHT + VERTICAL * 2);
  }

  private final Listener listener;
  private final LinearLayout row;
  private final XgramM3Sessions.ChipView unread;
  private final FrameLayout unreadWrap;
  private final List<AccountChip> accounts = new ArrayList<>();
  private boolean onlyUnread;
  private int onlyAccountId = TdlibAccount.NO_ID;

  public XgramAccountChips (Context context, Listener listener) {
    super(context);
    this.listener = listener;
    setHorizontalScrollBarEnabled(false);
    setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
    setClipToPadding(false);
    final int direction = Lang.rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
    setLayoutDirection(direction);
    row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setLayoutDirection(direction);
    row.setPadding(Screen.dp(SIDE), Screen.dp(VERTICAL), Screen.dp(SIDE), Screen.dp(VERTICAL));
    unread = new XgramM3Sessions.ChipView(context, R.string.CategoryUnread);
    unreadWrap = wrap(unread, v -> choose(!onlyUnread, onlyAccountId));
    addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
    applyStates();
  }

  /** The chip in a 48dp tall wrap that takes its taps and passes its pressed state to it (its state layer shows). */
  private FrameLayout wrap (View chip, View.OnClickListener onClick) {
    final FrameLayout wrap = new FrameLayout(getContext());
    chip.setClickable(false);
    chip.setFocusable(false);
    chip.setDuplicateParentStateEnabled(true);
    wrap.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(CHIP_HEIGHT), Gravity.CENTER_VERTICAL));
    wrap.setOnClickListener(onClick);
    wrap.setFocusable(true);
    final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(ROW_HEIGHT));
    if (row.getChildCount() > 0) {
      params.setMarginStart(Screen.dp(GAP));
    }
    row.addView(wrap, params);
    return wrap;
  }

  /** The accounts in the side menu's order. The ones that stay keep their chips. */
  public void setAccounts (List<TdlibAccount> now) {
    boolean isSame = accounts.size() == now.size();
    for (int i = 0; isSame && i < now.size(); i++) {
      isSame = accounts.get(i).account.id == now.get(i).id;
    }
    if (!isSame) {
      for (AccountChip chip : accounts) {
        row.removeView(chip.wrap);
        chip.performDestroy();
      }
      accounts.clear();
      for (TdlibAccount account : now) {
        final AccountChip chip = new AccountChip(getContext(), account);
        chip.wrap = wrap(chip, v -> choose(onlyUnread, onlyAccountId == account.id ? TdlibAccount.NO_ID : account.id));
        accounts.add(chip);
      }
      applyStates();
      updateCounts();
    }
  }

  /** The names and photos as they are now. */
  public void updateLooks () {
    for (AccountChip chip : accounts) {
      chip.updateLook();
    }
  }

  /** What is unread in each account, and in all of them on the Unread chip. */
  public void updateCounts () {
    int total = 0;
    boolean isMuted = true;
    for (AccountChip chip : accounts) {
      final TdlibBadgeCounter badge = chip.account.getUnreadBadge();
      final int count = Math.max(0, badge.getCount());
      total += count;
      isMuted &= count == 0 || badge.isMuted();
      chip.setCount(count, badge.isMuted());
    }
    setCount(unread, Lang.getString(R.string.CategoryUnread), total, isMuted);
  }

  private static void setCount (XgramM3Sessions.ChipView chip, String label, int count, boolean isMuted) {
    final String number = count > 0 ? Strings.buildCounter(count) : null;
    chip.setLabel(label);
    chip.setBadge(number, number != null && isMuted);
    chip.setContentDescription(number != null ? label + ", " + number : label);
  }

  /** Without telling the listener: the chosen account may have been logged out. */
  public void setFilter (boolean onlyUnread, int onlyAccountId) {
    this.onlyUnread = onlyUnread;
    this.onlyAccountId = onlyAccountId;
    applyStates();
  }

  private void choose (boolean onlyUnread, int onlyAccountId) {
    setFilter(onlyUnread, onlyAccountId);
    listener.onAccountFilterChanged(onlyUnread, onlyAccountId);
  }

  private void applyStates () {
    unread.setChecked(onlyUnread, false);
    unreadWrap.setSelected(onlyUnread);
    for (AccountChip chip : accounts) {
      final boolean isOn = chip.account.id == onlyAccountId;
      chip.setChecked(isOn, false);
      if (chip.wrap != null) {
        chip.wrap.setSelected(isOn);
      }
    }
  }

  /** The chips' colours are read when drawn: a theme change only repaints them. */
  @Override
  public void onThemeInvalidate (boolean isTempUpdate) {
    unread.invalidate();
    for (AccountChip chip : accounts) {
      chip.invalidate();
    }
  }

  @Override
  public void performDestroy () {
    for (AccountChip chip : accounts) {
      chip.performDestroy();
    }
  }

  private static final class AccountChip extends XgramM3Sessions.ChipView implements Destroyable {
    private static final float CHECK = 16f, SHADE = .5f;

    final TdlibAccount account;
    @Nullable FrameLayout wrap;
    private final AvatarReceiver photo;
    @Nullable private final Drawable check;
    private final RectF shade = new RectF();
    private int count;
    private boolean isMuted;

    AccountChip (Context context, TdlibAccount account) {
      super(context, XgramCrossAccountForward.accountName(account));
      this.account = account;
      photo = new AvatarReceiver(this);
      check = Drawables.get(getResources(), R.drawable.baseline_check_18);
      setMaxWidth(Screen.dp(MAX_WIDTH));
      setEllipsize(TextUtils.TruncateAt.END);
      updateLook();
    }

    void setCount (int count, boolean isMuted) {
      this.count = count;
      this.isMuted = isMuted;
      XgramAccountChips.setCount(this, XgramCrossAccountForward.accountName(account), count, isMuted);
    }

    void updateLook () {
      setCount(count, isMuted);
      photo.requestAccount(account.tdlib(), account.id, AvatarReceiver.Options.NONE);
    }

    @Override
    protected boolean hasPicture () {
      return true;
    }

    @Override
    protected void drawPicture (Canvas c, float checked, float checkScale) {
      final int size = Screen.dp(PICTURE), start = Screen.dp(PICTURE_START);
      final int left = Lang.rtl() ? getWidth() - start - size : start, top = (getHeight() - size) / 2;
      photo.setBounds(left, top, left + size, top + size);
      if (photo.needPlaceholder()) {
        photo.drawPlaceholder(c);
      }
      photo.draw(c);
      if (checked > 0f) {
        final float cx = left + size / 2f, cy = top + size / 2f;
        final float radius = photo.getDisplayRadius(); // the avatars' own corners (Appearance)
        shade.set(left, top, left + size, top + size);
        c.drawRoundRect(shade, radius, radius, Paints.fillingPaint(ColorUtils.alphaColor(SHADE * checked, 0xff000000)));
        if (check != null && checkScale > 0f) {
          final float scale = Screen.dpf(CHECK) / check.getMinimumWidth() * checkScale;
          final int save = c.save();
          c.scale(scale, scale, cx, cy);
          Drawables.draw(c, check, cx - check.getMinimumWidth() / 2f, cy - check.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(ColorUtils.alphaColor(checked, 0xffffffff)));
          c.restoreToCount(save);
        }
      }
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      photo.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      photo.detach();
    }

    @Override
    public void performDestroy () {
      photo.destroy();
    }
  }
}
