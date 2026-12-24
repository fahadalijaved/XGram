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

import androidx.annotation.NonNull;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.UI;

/**
 * Hide the time on stickers and GIFs (Appearance; off at first): the time lies on the sticker, the emoji or the GIF and
 * covers a good part of a small one. It fades out five seconds after the message was first on screen, and a tap, a long
 * press or a jump to the message brings it back for another five. One of these per message, made when it is first drawn;
 * which messages it applies to is TGMessage's to say (xgramTimeCanHide). Main thread only.
 */
public final class XgramMediaTime {
  private static final long SHOWN_FOR = 5000L;

  private final TGMessage message;
  private final XgramExpressive.Spring visibility;
  private final Runnable hide;
  private boolean held;

  public XgramMediaTime (@NonNull TGMessage message) {
    this.message = message;
    this.visibility = new XgramExpressive.Spring(XgramExpressive.EFFECTS_DEFAULT, 1f, (s, value) -> message.invalidateParentOrSelf(true)).setThreshold(.004f);
    this.hide = () -> {
      if (!this.message.isDestroyed()) {
        this.visibility.animateTo(0f);
      }
    };
    UI.post(hide, SHOWN_FOR);
  }

  /** The time has to stay for now (the message is selected, for instance): it goes five seconds after that ends. */
  public void hold () {
    if (!held) {
      held = true;
      UI.removePendingRunnable(hide);
      visibility.setValue(1f);
    }
  }

  /** How much of the time shows, 0 to 1. */
  public float visibility () {
    if (held) {
      held = false;
      UI.post(hide, SHOWN_FOR);
    }
    return Math.max(0f, Math.min(1f, visibility.getValue()));
  }

  /** The message was touched or jumped to: its time shows again for a while. */
  public void show () {
    if (held) {
      return;
    }
    UI.removePendingRunnable(hide);
    visibility.animateTo(1f);
    UI.post(hide, SHOWN_FOR);
  }

  public void destroy () {
    UI.removePendingRunnable(hide);
    visibility.cancel();
  }
}
