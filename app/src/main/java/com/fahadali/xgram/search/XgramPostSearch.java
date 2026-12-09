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
package com.fahadali.xgram.search;

import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.HashtagController;

import me.vkryl.core.StringUtils;

/**
 * Public posts: the chat search's query looked up in posts from public channels (Telegram's post search). Telegram
 * gives a few free searches a day (counted on its servers); XGram says how many are left and never pays with Stars.
 * The search runs once, when the globe is tapped, so typing doesn't use up the free searches.
 */
public final class XgramPostSearch {
  private XgramPostSearch () { }

  public static void open (ViewController<?> context, @Nullable String query) {
    final String q = query != null ? query.trim() : "";
    if (StringUtils.isEmpty(q)) {
      UI.showToast(R.string.XgramPostSearchType, Toast.LENGTH_SHORT);
      return;
    }
    context.context().navigation().navigateTo(HashtagController.xgramCreatePostSearch(context.context(), context.tdlib(), q));
  }

  /** From the search's first page: how many free searches are left, or when the next one comes. */
  public static void onLimits (Tdlib tdlib, @Nullable TdApi.PublicPostSearchLimits limits, boolean exceeded) {
    if (exceeded) {
      final int seconds = limits != null ? limits.nextFreeQueryIn : 0;
      UI.post(() -> UI.showToast(seconds > 0 ?
        Lang.getString(R.string.XgramPostSearchExceeded, duration(seconds)) :
        Lang.getString(R.string.XgramPostSearchExceededSoon), Toast.LENGTH_LONG));
      return;
    }
    if (limits != null && !tdlib.hasPremium() && limits.dailyFreeQueryCount > 0) {
      final int left = limits.remainingFreeQueryCount, total = limits.dailyFreeQueryCount;
      UI.post(() -> UI.showToast(Lang.getString(R.string.XgramPostSearchLeft, left, total), Toast.LENGTH_SHORT));
    }
  }

  private static String duration (int seconds) {
    final int hours = seconds / 3600, minutes = Math.max(1, (seconds % 3600 + 59) / 60);
    return hours > 0 ? Lang.getString(R.string.XgramPostSearchHoursMinutes, hours, minutes % 60) : Lang.getString(R.string.XgramPostSearchMinutes, minutes);
  }
}
