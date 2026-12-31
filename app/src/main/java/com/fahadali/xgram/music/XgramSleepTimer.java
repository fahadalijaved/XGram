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
package com.fahadali.xgram.music;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.chats.XgramWebMusic;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.UI;

/**
 * Sleep timer (the music player's menu): what plays is paused after a while, or where the song ends. It pauses as the
 * button does, so the song goes on where it stopped. It lives as long as the app does; the playing music keeps that alive.
 */
public final class XgramSleepTimer {
  private XgramSleepTimer () { }

  private static final int[] MINUTES = {10, 20, 30, 45, 60, 90};
  /** How often it looks: near the end of a song often enough that the next one isn't heard. */
  private static final long LOOK_FAR = 1000, LOOK_NEAR = 60, NEAR = 1500, END = 150;

  private static final Handler handler = new Handler(Looper.getMainLooper());
  private static final Runnable check = XgramSleepTimer::check;
  private static long until;
  private static boolean isEndOfSong;
  private static @Nullable Runnable listener;

  public static boolean isOn () {
    return until != 0 || isEndOfSong;
  }

  /** Told when it is set, changed or done; the player's page while it is open. */
  public static void setListener (@Nullable Runnable value) {
    listener = value;
  }

  private static void set (long untilTime, boolean endOfSong) {
    until = untilTime;
    isEndOfSong = endOfSong;
    handler.removeCallbacks(check);
    if (isOn()) {
      handler.post(check);
    }
    if (listener != null) {
      listener.run();
    }
  }

  private static void check () {
    long next = LOOK_FAR;
    if (until != 0) {
      final long left = until - SystemClock.elapsedRealtime();
      if (left <= 0) {
        stop();
        return;
      }
      next = Math.min(left, LOOK_FAR);
    } else if (isEndOfSong) {
      final long left = TdlibManager.instance().audio().xgramLeftMs();
      if (left >= 0 && left <= END) {
        stop();
        return;
      }
      if (left >= 0 && left <= NEAR) {
        next = LOOK_NEAR;
      }
    }
    handler.postDelayed(check, next);
  }

  private static void stop () {
    set(0, false);
    TdlibManager.instance().player().playPauseCurrent(false);
    if (XgramWebMusic.isPlaying()) {
      XgramWebMusic.playPause();
    }
  }

  /** The menu's line: what is left while it is on. */
  public static String label () {
    if (isEndOfSong) {
      return Lang.getString(R.string.XgramSleepTimerOn, Lang.getString(R.string.XgramSleepEnd));
    }
    if (until != 0) {
      return Lang.getString(R.string.XgramSleepTimerOn, Lang.getDuration((int) (Math.max(0, until - SystemClock.elapsedRealtime()) / 1000)));
    }
    return Lang.getString(R.string.XgramSleepTimer);
  }

  /** @param button of the app bar, which the list opens at */
  public static void pick (@NonNull ViewController<?> c, @Nullable View button) {
    final String[] titles = new String[MINUTES.length + (isOn() ? 2 : 1)];
    for (int i = 0; i < MINUTES.length; i++) {
      titles[i] = Lang.plural(R.string.xMinutes, MINUTES[i]);
    }
    titles[MINUTES.length] = Lang.getString(R.string.XgramSleepEnd);
    if (isOn()) {
      titles[MINUTES.length + 1] = Lang.getString(R.string.XgramSleepOff);
    }
    XgramChoice.show(c, button, isOn() ? label() : Lang.getString(R.string.XgramSleepInfo), titles, isEndOfSong ? MINUTES.length : -1, (view, id) -> {
      final int index = id - 1;
      if (index < MINUTES.length) {
        set(SystemClock.elapsedRealtime() + MINUTES[index] * 60_000L, false);
        UI.showToast(Lang.getString(R.string.XgramSleepSet, titles[index]), Toast.LENGTH_SHORT);
      } else if (index == MINUTES.length) {
        set(0, true);
        UI.showToast(R.string.XgramSleepSetEnd, Toast.LENGTH_SHORT);
      } else {
        set(0, false);
      }
      return true;
    });
  }
}
