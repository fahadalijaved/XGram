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
package com.fahadali.xgram;

import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;

import org.thunderdog.challegram.unsorted.Settings;

/**
 * For testing, off unless {@code xgram_test_frames} is set: writes down which view asks for a new frame, and from where. A
 * page on which nothing moves has to come to rest, or it costs battery and slows down all that lies over it.
 */
public final class XgramFrames {
  private XgramFrames () { }

  private static final int MAX_A_SECOND = 12;

  private static int state; // 0: not asked yet, 1: off, 2: on
  private static long second;
  private static int count;

  public static void onInvalidated (@NonNull View target) {
    if (state == 0) {
      state = Settings.instance().pmc().getBoolean("xgram_test_frames", false) ? 2 : 1;
    }
    if (state != 2) {
      return;
    }
    final long now = SystemClock.uptimeMillis() / 1000L;
    if (second != now) {
      second = now;
      count = 0;
    }
    if (++count <= MAX_A_SECOND) {
      final StringBuilder b = new StringBuilder("frame asked by ").append(target.getClass().getName());
      final StackTraceElement[] stack = new Throwable().getStackTrace();
      for (int i = 2; i < stack.length && i < 22; i++) {
        b.append(" < ").append(stack[i].getClassName()).append('.').append(stack[i].getMethodName()).append(':').append(stack[i].getLineNumber());
      }
      android.util.Log.i("XgramFrames", b.toString());
    }
  }
}
