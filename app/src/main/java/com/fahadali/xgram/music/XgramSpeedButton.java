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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramPopupBounds;
import com.fahadali.xgram.appearance.XgramR5Calls;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.PlaybackSpeedLayout;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.concurrent.TimeUnit;

import me.vkryl.android.widget.FrameLayoutFix;

/**
 * The speed of the song in its player (Expressive), between the two times: a tap goes on to the next speed, holding it
 * opens all of them. The bar over the chats has it for voice and video messages only.
 */
@SuppressLint("ViewConstructor")
public final class XgramSpeedButton extends View implements TGPlayerController.TrackChangeListener {
  private static final float WIDTH = 72f, HEIGHT = 40f, CHIP = 32f, CHIP_PADDING = 12f; // the chip is at the top of it: the seek bar is above

  private final ViewController<?> controller;
  private final XgramExpressive.Spring press;
  private String text;
  private int speed;

  public XgramSpeedButton (Context context, ViewController<?> controller) {
    super(context);
    this.controller = controller;
    press = new XgramExpressive.Spring(XgramExpressive.EFFECTS_FAST, 0f, (s, value) -> invalidate());
    setLayoutParams(FrameLayoutFix.newParams(Screen.dp(WIDTH), Screen.dp(HEIGHT), Gravity.TOP | Gravity.LEFT));
    setOnClickListener(v -> next());
    setOnLongClickListener(v -> {
      openMenu();
      return true;
    });
    setSpeed(TdlibManager.instance().player().getSpeed());
  }

  private void setSpeed (int speed) {
    if (this.text == null || this.speed != speed) {
      this.speed = speed;
      this.text = PlaybackSpeedLayout.getSpeedText(speed) + "×";
      setContentDescription(Lang.getString(R.string.PlaybackSpeed) + ", " + text);
      invalidate();
    }
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    TdlibManager.instance().player().addTrackChangeListener(this);
    setSpeed(TdlibManager.instance().player().getSpeed());
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    TdlibManager.instance().player().removeTrackChangeListener(this);
  }

  @Override
  public void onTrackChanged (Tdlib tdlib, @Nullable TdApi.Message newTrack, int fileId, int state, float progress, boolean byUser) { }

  @Override
  public void onPlaybackSpeedChanged (int newSpeed) {
    UI.execute(() -> setSpeed(newSpeed));
  }

  @Override
  public void setPressed (boolean pressed) {
    super.setPressed(pressed);
    if (press != null) {
      press.animateTo(pressed ? 1f : 0f);
    }
  }

  @Override
  public CharSequence getAccessibilityClassName () {
    return android.widget.Button.class.getName();
  }

  @Override
  protected void onDraw (@NonNull Canvas c) {
    final boolean other = speed != TGPlayerController.PLAY_SPEED_NORMAL;
    final int content = XgramExpressive.color(other ? XgramExpressive.ON_SECONDARY_CONTAINER : XgramExpressive.ON_SURFACE_VARIANT);
    final float cx = getMeasuredWidth() / 2f, cy = Screen.dp(CHIP) / 2f;
    final float textWidth = XgramR5Calls.measurePaint(XgramExpressive.TS_LABEL_M).measureText(text);
    final float half = textWidth / 2f + Screen.dp(CHIP_PADDING), halfHeight = Screen.dp(CHIP) / 2f;
    final float corner = Screen.dp(XgramExpressive.CORNER_S);
    if (other) {
      XgramR5Calls.drawRoundRect(c, cx - half, cy - halfHeight, cx + half, cy + halfHeight, corner, XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER));
    } else {
      XgramR5Calls.drawOutline(c, cx - half, cy - halfHeight, cx + half, cy + halfHeight, corner, XgramExpressive.color(XgramExpressive.OUTLINE_VARIANT));
    }
    final float pressed = Math.max(0f, Math.min(1f, press.getValue()));
    if (pressed > 0f) {
      XgramR5Calls.drawRoundRect(c, cx - half, cy - halfHeight, cx + half, cy + halfHeight, corner, XgramExpressive.withAlpha(content, XgramExpressive.STATE_PRESSED * pressed));
    }
    final TextPaint paint = XgramR5Calls.labelMediumPaint(content);
    c.drawText(text, cx - textWidth / 2f, XgramR5Calls.baseline(paint, cy), paint);
  }

  /** 1×, 1.5×, 2× and around, as in the bar over the chats. */
  private void next () {
    final int speed = TdlibManager.instance().player().getSpeed();
    final int next = speed < 100 ? 100 : speed < 150 ? 150 : speed < 200 ? 200 : 100;
    TdlibManager.instance().player().setPlaybackSpeed(next);
    UI.hapticVibrate(this, false);
    CharSequence hint = Lang.getString(next == 150 ? R.string.PlaybackSpeedHintAudio150 : next == 200 ? R.string.PlaybackSpeedHintAudio200 : R.string.PlaybackSpeedHintAudio100);
    if (Settings.instance().needTutorial(Settings.TUTORIAL_PLAYBACK_SPEED_HOLD)) {
      hint = Lang.getString(R.string.PlaybackSpeedHintTemplate, hint, Lang.getString(R.string.PlaybackSpeedHintHold));
    }
    ((BaseActivity) getContext()).tooltipManager().builder(this).maxWidth(300).show(null, hint).hideDelayed(3000, TimeUnit.MILLISECONDS);
  }

  private void openMenu () {
    Settings.instance().markTutorialAsComplete(Settings.TUTORIAL_PLAYBACK_SPEED_HOLD);
    showMenu(controller, this);
  }

  /** All the speeds, over {@code button}, or where Telegram X opens them without one (the classic player's menu). */
  public static void showMenu (ViewController<?> controller, @Nullable View anchor) {
    final PopupLayout popup = new PopupLayout(controller.context());
    final PlaybackSpeedLayout menu = new PlaybackSpeedLayout(controller.context());
    menu.init(null, (newSpeed, needClose) -> {
      TdlibManager.instance().player().setPlaybackSpeed(newSpeed);
      if (needClose) {
        popup.hideWindow(true);
      }
    }, TdlibManager.instance().player().getSpeed());
    // Over the button, kept within the window
    menu.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
      if (anchor == null || !(v.getParent() instanceof ViewGroup) || anchor.getWindowToken() == null) {
        return;
      }
      final Rect button = XgramPopupBounds.boundsOnScreen(anchor, new Rect());
      final ViewGroup parent = (ViewGroup) v.getParent();
      final int[] at = new int[2];
      parent.getLocationOnScreen(at);
      final int width = right - left, height = bottom - top;
      final float x = Math.max(0f, Math.min(parent.getMeasuredWidth() - width, button.centerX() - at[0] - width / 2f));
      final float y = Math.max(0f, Math.min(Math.max(HeaderView.getTopOffset(), button.top - at[1] - height), parent.getMeasuredHeight() - height));
      v.setTranslationX(x - left);
      v.setTranslationY(y - top);
      v.setPivotX(button.centerX() - at[0] - x);
      v.setPivotY(Math.max(0f, Math.min(height, button.centerY() - at[1] - y)));
    });
    popup.init(true);
    popup.setNeedRootInsets();
    popup.setOverlayStatusBar(true);
    // The finger that holds the button may slide on: it doesn't take the page back
    final NavigationController navigation = controller.navigationController();
    if (navigation != null) {
      navigation.lockSwipeNavigation();
      popup.setDismissListener(new PopupLayout.DismissListener() {
        @Override
        public void onPopupDismissPrepare (PopupLayout popup) {
          navigation.unlockSwipeNavigation();
        }

        @Override
        public void onPopupDismiss (PopupLayout popup) { }
      });
    }
    popup.showMoreView(menu);
  }
}
