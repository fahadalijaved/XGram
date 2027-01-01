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
import org.thunderdog.challegram.theme.ThemeInvalidateListener;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.ColorUtils;
import me.vkryl.core.lambda.Destroyable;
import tgx.td.ChatPosition;

/**
 * The chips of All accounts, under its title: Unread, a filter, and after a line the pages: All and one for each account
 * with its photo. M3 filter chips, as Activity's (XgramActivityChips) and the topic search's (XgramTopicFilterChips):
 * 32dp with 8dp corners in a row that scrolls sideways, each taking taps over the row's whole height. A page's chip fills
 * as the page comes in under the finger, and its check lies on its picture, so it keeps its width. How many chats are
 * unread is on a badge after the name, muted ones too (then it is gray), as the Unread filter shows them; none at 0.
 */
@SuppressLint("ViewConstructor")
public final class XgramAccountChips extends HorizontalScrollView implements Destroyable, ThemeInvalidateListener {
  public interface Listener {
    void onUnreadFilterChanged (boolean onlyUnread);

    /** {@code index}: 0 for all of them, then the accounts in their order. */
    void onPageChosen (int index);
  }

  private static final float ROW_HEIGHT = 48f, CHIP_HEIGHT = 32f, GAP = 8f, SIDE = 16f, LINE_HEIGHT = 20f, VERTICAL = 4f, MAX_WIDTH = 200f;

  /** The row's height in px. */
  public static int height () {
    return Screen.dp(ROW_HEIGHT + VERTICAL * 2);
  }

  private final Listener listener;
  private final LinearLayout row;
  private final XgramM3Sessions.ChipView unread;
  private final FrameLayout unreadWrap;
  private final AllChip all;
  private final FrameLayout allWrap;
  private final View line;
  private final List<AccountChip> accounts = new ArrayList<>();
  private boolean onlyUnread;
  /** Which page is on screen; between two while they move. */
  private float page;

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
    unreadWrap = wrap(unread, v -> {
      onlyUnread = !onlyUnread;
      applyStates();
      listener.onUnreadFilterChanged(onlyUnread);
    });
    line = new View(context) {
      @Override
      protected void onDraw (Canvas c) {
        c.drawColor(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.OUTLINE_VARIANT) : org.thunderdog.challegram.theme.Theme.separatorColor());
      }
    };
    final LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(Math.max(1, Screen.dp(1f)), Screen.dp(LINE_HEIGHT));
    lineParams.setMarginStart(Screen.dp(GAP));
    row.addView(line, lineParams);
    all = new AllChip(context);
    allWrap = wrap(all, v -> listener.onPageChosen(0));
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
        final int index = accounts.size() + 1;
        chip.wrap = wrap(chip, v -> listener.onPageChosen(index));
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

  /** Chats with something unread in the account's chat list, whatever the badge counter counts: what the Unread filter shows. */
  public static int unreadChats (TdlibAccount account) {
    return Math.max(0, account.getCounter(ChatPosition.CHAT_LIST_MAIN).chatCount);
  }

  /** All of them are muted. */
  public static boolean isUnreadMuted (TdlibAccount account) {
    return account.getCounter(ChatPosition.CHAT_LIST_MAIN).chatUnmutedCount <= 0;
  }

  /** What is unread in each account, and in all of them on the Unread chip. */
  public void updateCounts () {
    int total = 0;
    boolean isMuted = true;
    for (AccountChip chip : accounts) {
      final int count = unreadChats(chip.account);
      final boolean isAllMuted = isUnreadMuted(chip.account);
      total += count;
      isMuted &= count == 0 || isAllMuted;
      chip.setCount(count, isAllMuted);
    }
    setCount(unread, Lang.getString(R.string.CategoryUnread), total, isMuted);
  }

  private static void setCount (XgramM3Sessions.ChipView chip, String label, int count, boolean isMuted) {
    final String number = count > 0 ? Strings.buildCounter(count) : null;
    chip.setLabel(label);
    chip.setBadge(number, number != null && isMuted);
    chip.setContentDescription(number != null ? label + ", " + number : label);
  }

  /** Where the pages are, with the finger: 1.5 is halfway between the first account and the second. */
  public void setPage (float page) {
    if (this.page != page) {
      this.page = page;
      applyStates();
    }
  }

  /** The chip of the page that comes to rest, in the middle of the row if it can be. */
  public void reveal (int index, boolean isAnimated) {
    final View chip = index == 0 ? allWrap : index <= accounts.size() ? accounts.get(index - 1).wrap : null;
    if (chip == null || chip.getWidth() == 0) {
      return;
    }
    final int x = index == 0 && !Lang.rtl() ? 0 : chip.getLeft() + chip.getWidth() / 2 - getWidth() / 2;
    if (isAnimated) {
      smoothScrollTo(x, 0);
    } else {
      scrollTo(x, 0);
    }
  }

  private void applyStates () {
    unread.setChecked(onlyUnread, false);
    unreadWrap.setSelected(onlyUnread);
    applyPage(all, allWrap, 0);
    for (int i = 0; i < accounts.size(); i++) {
      applyPage(accounts.get(i), accounts.get(i).wrap, i + 1);
    }
  }

  private void applyPage (XgramM3Sessions.ChipView chip, @Nullable View wrap, int index) {
    final float factor = Math.max(0f, 1f - Math.abs(page - index));
    chip.setPageFactor(factor);
    if (wrap != null) {
      wrap.setSelected(factor > .5f);
    }
  }

  /** The chips' colours are read when drawn: a theme change only repaints them. */
  @Override
  public void onThemeInvalidate (boolean isTempUpdate) {
    unread.invalidate();
    line.invalidate();
    all.invalidate();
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

  /** Every account's chats: an icon where the others have their photo, and the check in its place. */
  private static final class AllChip extends XgramM3Sessions.ChipView {
    @Nullable private final Drawable icon, check;

    AllChip (Context context) {
      super(context, R.string.XgramActivityAll);
      icon = Drawables.get(getResources(), R.drawable.baseline_forum_24);
      check = Drawables.get(getResources(), R.drawable.baseline_check_24);
    }

    @Override
    protected boolean hasPicture () {
      return true;
    }

    @Override
    protected void drawPicture (Canvas c, float checked, float checkScale) {
      draw(c, icon, 1f - checked, 1f);
      draw(c, check, checked, checkScale);
    }

    private void draw (Canvas c, @Nullable Drawable drawable, float alpha, float scale) {
      if (drawable == null || alpha <= 0f || scale <= 0f) {
        return;
      }
      final int size = Screen.dp(PICTURE), start = Screen.dp(PICTURE_START);
      final float cx = (Lang.rtl() ? getWidth() - start - size : start) + size / 2f, cy = getHeight() / 2f;
      scale *= (float) size / drawable.getMinimumWidth();
      final int save = c.save();
      c.scale(scale, scale, cx, cy);
      Drawables.draw(c, drawable, cx - drawable.getMinimumWidth() / 2f, cy - drawable.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(ColorUtils.alphaColor(alpha, getCurrentTextColor())));
      c.restoreToCount(save);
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
