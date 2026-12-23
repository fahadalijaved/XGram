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
package org.thunderdog.challegram.data;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.util.DrawableProvider;
import org.thunderdog.challegram.util.text.FormattedText;
import org.thunderdog.challegram.util.text.Text;

import me.vkryl.android.util.ClickHelper;
import me.vkryl.core.ColorUtils;

/** XGram: a row of buttons inside a rich message, in its bubble (measures: official Telegram's RichButtonRowBlock). */
final class XgramPageBlockButtons extends PageBlock implements ClickHelper.Delegate {
  private static final float GAP = 7f, EXTRA_HEIGHT = 18f, MARGIN_TOP = 4f, MARGIN_BOTTOM = 6f, PADDING = 12f;

  private final TdApi.InlineButton[] buttons;
  private final Text[] texts;
  private final RectF rect = new RectF();
  private final ClickHelper clickHelper = new ClickHelper(this);
  private int buttonWidth, buttonHeight;

  XgramPageBlockButtons (ViewController<?> context, TGMessageRichMessage.ButtonRow row, int quoteLevel) {
    super(context, row, quoteLevel);
    this.buttons = row.buttons;
    this.texts = new Text[buttons.length];
  }

  @Override
  public int getRelatedViewType () {
    return ListItem.TYPE_PAGE_BLOCK;
  }

  private static int inset () {
    return Screen.dp(PageBlockRichText.TEXT_HORIZONTAL_OFFSET);
  }

  @Override
  protected int computeHeight (View view, int width) {
    if (buttons.length == 0) {
      return 0;
    }
    buttonWidth = (width - inset() * 2 - Screen.dp(GAP) * (buttons.length - 1)) / buttons.length;
    buttonHeight = TGMessage.xgramTextStyleProvider(0).getTextSizeInPixels() + Screen.dp(EXTRA_HEIGHT);
    for (int i = 0; i < buttons.length; i++) {
      final FormattedText text = FormattedText.parseRichText(context, buttons[i].text, null);
      final int color = contentColor(buttons[i]), maxWidth = buttonWidth - Screen.dp(PADDING) * 2;
      texts[i] = text != null && maxWidth > 0 ? new Text.Builder(text.text, maxWidth, TGMessage.xgramTextStyleProvider(-1), () -> color).singleLine().allBold().build() : null;
    }
    return Screen.dp(MARGIN_TOP) + buttonHeight + Screen.dp(MARGIN_BOTTOM);
  }

  @Override
  protected int getContentTop () {
    return Screen.dp(MARGIN_TOP);
  }

  @Override
  protected int getContentHeight () {
    return buttonHeight;
  }

  private static boolean isLink (TdApi.InlineButton button) {
    return button.style instanceof TdApi.ButtonStyleLink;
  }

  /** 0 for a link: only its text. */
  private static int backgroundColor (TdApi.InlineButton button) {
    if (isLink(button)) {
      return 0;
    }
    final boolean expressive = XgramExpressive.isEnabled();
    if (button.style instanceof TdApi.ButtonStyleDanger) {
      return expressive ? XgramExpressive.color(XgramExpressive.ERROR) : Theme.getColor(ColorId.fillingNegative);
    }
    if (button.style instanceof TdApi.ButtonStylePrimary) {
      return expressive ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.fillingPositive);
    }
    if (button.style instanceof TdApi.ButtonStyleSuccess) {
      return expressive ? XgramExpressive.color(XgramExpressive.TERTIARY) : Theme.getColor(ColorId.fillingPositive);
    }
    return expressive ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) : ColorUtils.alphaColor(.12f, Theme.getColor(ColorId.textLink));
  }

  private static int contentColor (TdApi.InlineButton button) {
    final boolean expressive = XgramExpressive.isEnabled();
    if (!isLink(button)) {
      if (button.style instanceof TdApi.ButtonStyleDanger) {
        return expressive ? XgramExpressive.color(XgramExpressive.ON_ERROR) : 0xffffffff;
      }
      if (button.style instanceof TdApi.ButtonStylePrimary) {
        return expressive ? XgramExpressive.color(XgramExpressive.ON_PRIMARY) : Theme.getColor(ColorId.fillingPositiveContent);
      }
      if (button.style instanceof TdApi.ButtonStyleSuccess) {
        return expressive ? XgramExpressive.color(XgramExpressive.ON_TERTIARY) : Theme.getColor(ColorId.fillingPositiveContent);
      }
      if (expressive) {
        return XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER);
      }
    }
    return Theme.getColor(ColorId.textLink);
  }

  @Override
  protected <T extends View & DrawableProvider> void drawInternal (T view, Canvas c, Receiver preview, Receiver receiver, @Nullable ComplexReceiver iconReceiver) {
    final float radius = XgramExpressive.isEnabled() ? buttonHeight / 2f : Screen.dp(8f);
    for (int i = 0; i < buttons.length; i++) {
      final int left = inset() + (buttonWidth + Screen.dp(GAP)) * i, top = getContentTop();
      final int background = backgroundColor(buttons[i]);
      if (background != 0) {
        rect.set(left, top, left + buttonWidth, top + buttonHeight);
        c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(background));
      }
      final Text text = texts[i];
      if (text != null) {
        text.draw(c, left + (buttonWidth - text.getWidth()) / 2, top + (buttonHeight - text.getHeight()) / 2);
      }
    }
  }

  // Taps

  private int buttonAt (float x, float y) {
    if (y < getContentTop() || y >= getContentTop() + buttonHeight) {
      return -1;
    }
    for (int i = 0; i < buttons.length; i++) {
      final int left = inset() + (buttonWidth + Screen.dp(GAP)) * i;
      if (x >= left && x < left + buttonWidth) {
        return buttons[i].type != null ? i : -1;
      }
    }
    return -1;
  }

  @Override
  public boolean needClickAt (View view, float x, float y) {
    return buttonAt(x, y) != -1;
  }

  @Override
  public void onClickAt (View view, float x, float y) {
    final int index = buttonAt(x, y);
    if (index != -1 && xgramBubble != null) {
      xgramBubble.onButton.runWithData(buttons[index]);
    }
  }

  @Override
  protected boolean handleTouchEvent (View view, MotionEvent e) {
    return clickHelper.onTouchEvent(view, e);
  }
}
