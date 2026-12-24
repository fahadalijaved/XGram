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

import androidx.annotation.NonNull;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.UI;

import me.vkryl.core.lambda.RunnableBool;

/**
 * Windows that open by themselves come one at a time: after the first sign-in the welcome card, Telegram X's question
 * about syncing, a settings backup found in Saved Messages and the full-screen calls prompt all opened on top of each
 * other (the calls prompt has always waited its turn: XgramFullScreenCalls).
 */
public final class XgramPrompts {
  private XgramPrompts () { }

  /** Longer than the welcome card takes to open, which goes first. */
  private static final long DELAY_MS = 1500L;
  /** About ten minutes: a card read for a while, or the user in a chat meanwhile. */
  private static final int TRIES = 400;

  /** Whether {@code c} is what the user sees: in front, with no popup, sheet or dialog over it. */
  public static boolean isClear (@NonNull ViewController<?> c) {
    final BaseActivity context = c.context();
    return c.isFocused() && context.getActivityState() == UI.State.RESUMED && !context.isPasscodeShowing() && !context.isNavigationBusy() &&
      context.getCurrentPopupWindow() == null && !context.xgramAnyDialogShowing();
  }

  /** Runs {@code act} with true once {@link #isClear}, or with false when that takes too long or {@code c} is gone. */
  public static void whenClear (@NonNull ViewController<?> c, @NonNull RunnableBool act) {
    UI.post(() -> attempt(c, act, TRIES), DELAY_MS);
  }

  private static void attempt (ViewController<?> c, RunnableBool act, int left) {
    if (c.isDestroyed() || left <= 0) {
      act.runWithBool(false);
    } else if (isClear(c)) {
      act.runWithBool(true);
    } else {
      UI.post(() -> attempt(c, act, left - 1), DELAY_MS);
    }
  }
}
