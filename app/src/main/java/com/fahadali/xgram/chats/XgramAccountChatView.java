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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;

import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.widget.AttachDelegate;

import java.util.function.BooleanSupplier;

import me.vkryl.core.lambda.Destroyable;

/** A row of All accounts: the chat list's own row, with the photo of the account it belongs to at the foot of the chat's photo. */
@SuppressLint("ViewConstructor")
final class XgramAccountChatView extends ChatView implements AttachDelegate, Destroyable {
  private static final float MARK = .5f, MARK_MIN = 22f; // of the chat's photo: whose chat it is has to be seen at a glance

  private final AvatarReceiver mark;
  private final TdlibAccount account;
  private final BooleanSupplier isMarkShown;

  /** {@code isMarkShown}: not while the list is of one account only. */
  XgramAccountChatView (Context context, Tdlib tdlib, TdlibAccount account, BooleanSupplier isMarkShown) {
    super(context, tdlib);
    this.isMarkShown = isMarkShown;
    mark = new AvatarReceiver(this);
    this.account = account;
    requestMark();
  }

  /** The account's photo as it is now. */
  void requestMark () {
    mark.requestAccount(tdlib, account.id, AvatarReceiver.Options.NONE);
  }

  /** The clock of scheduled messages: its place is the mark's. */
  @Override
  protected float xgramScheduleDegrees () {
    return isMarkShown.getAsBoolean() ? 225f : super.xgramScheduleDegrees();
  }

  @Override
  public void attach () {
    super.attach();
    mark.attach();
  }

  @Override
  public void detach () {
    super.detach();
    mark.detach();
  }

  /** Recycled: the row stays with the page. */
  @Override
  public void performDestroy () {
    setChat(null);
  }

  @Override
  public CharSequence getContentDescription () {
    final CharSequence text = super.getContentDescription();
    final String accountName = XgramCrossAccountForward.accountName(account);
    return text != null ? text + ", " + accountName : accountName;
  }

  @Override
  protected void onDraw (Canvas c) {
    super.onDraw(c);
    if (getChat() == null || !isMarkShown.getAsBoolean()) {
      return;
    }
    // The online dot has the other corner, from right to left too
    final Receiver photo = getAvatarReceiver();
    final int size = Math.max(Screen.dp(MARK_MIN), Math.round(photo.getWidth() * MARK)), out = Screen.dp(4f);
    final int ring = Screen.dp(2f); // and never cut by the row's edge
    final int left = Math.max(ring, photo.getLeft() - out), top = Math.min(getMeasuredHeight() - ring, photo.getBottom() + out) - size;
    c.drawCircle(left + size / 2f, top + size / 2f, size / 2f + ring, Paints.fillingPaint(xgramRingColor));
    mark.setBounds(left, top, left + size, top + size);
    if (mark.needPlaceholder()) {
      mark.drawPlaceholder(c);
    }
    mark.draw(c);
  }
}
