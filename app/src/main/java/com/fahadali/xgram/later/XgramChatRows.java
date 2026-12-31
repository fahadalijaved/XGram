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
package com.fahadali.xgram.later;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Screen;

/**
 * XGram's rows between the Archive and the chats: Requests (XgramRequests) and Snoozed (Later), one under the other, in
 * one item of the list. Its height is the only thing the list has to know about them.
 */
public final class XgramChatRows extends LinearLayout {
  private final XgramSnoozedRowView requests, snoozed;

  public XgramChatRows (Context context, @Nullable ViewController<?> themeProvider, OnClickListener onClick, OnLongClickListener onSnoozedLongClick) {
    super(context);
    setOrientation(VERTICAL);
    requests = new XgramSnoozedRowView(context, themeProvider, true);
    snoozed = new XgramSnoozedRowView(context, themeProvider, false);
    requests.setOnClickListener(onClick);
    snoozed.setOnClickListener(onClick);
    snoozed.setOnLongClickListener(onSnoozedLongClick);
    for (XgramSnoozedRowView row : new XgramSnoozedRowView[] {requests, snoozed}) {
      row.setVisibility(View.GONE);
      addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, XgramSnoozedRowView.measureHeight()));
      if (themeProvider != null) {
        themeProvider.addThemeInvalidateListener(row);
      }
    }
  }

  public static int height (boolean hasRequests, boolean hasSnoozed) {
    return Screen.dp(XgramSnoozedRowView.ROW_HEIGHT_DP) * ((hasRequests ? 1 : 0) + (hasSnoozed ? 1 : 0));
  }

  /** {@code dividerAbove}: under the Archive's row, in its group. */
  public void setStates (@Nullable XgramLater.RowState requestsState, @Nullable XgramLater.RowState snoozedState, boolean dividerAbove) {
    requests.setDividerAbove(dividerAbove, false);
    snoozed.setDividerAbove(dividerAbove || requestsState != null, requestsState != null);
    set(requests, requestsState);
    set(snoozed, snoozedState);
  }

  private static void set (XgramSnoozedRowView row, @Nullable XgramLater.RowState state) {
    row.setState(state, row.getVisibility() == View.VISIBLE);
    row.setVisibility(state != null ? View.VISIBLE : View.GONE);
  }

  public void clear () {
    setStates(null, null, false);
  }
}
