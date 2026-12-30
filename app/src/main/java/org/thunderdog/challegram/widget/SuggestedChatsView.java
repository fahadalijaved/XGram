/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 19/01/2024
 */
package org.thunderdog.challegram.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.Dimension;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGAvatars;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.PropertyId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextEntity;

import java.util.Arrays;

import me.vkryl.core.lambda.Destroyable;

public final class SuggestedChatsView extends View implements TGAvatars.Callback, AttachDelegate, Destroyable {

  @Dimension(unit = Dimension.DP)
  public static final float DEFAULT_HEIGHT_DP = 36f;

  private final Tdlib tdlib;
  private final TGAvatars avatars;
  private final ComplexReceiver complexReceiver;
  private final Drawable icon;
  /** XGram: the card shows contacts' birthdays (a cake instead of the info icon). */
  private Drawable xgramIcon;
  private final Text text;

  // XGram M3E: a row of the chat list like the ones below it: on their card, the first one's photo where their photos are,
  // two lines where their texts start; who else it is about is in small at the end, before the icon
  private static final float M3_HEIGHT_DP = 56f, M3_PHOTO_DP = 40f;
  private final boolean m3 = XgramExpressive.isEnabled();
  private final @Nullable AvatarReceiver photo;
  private final @Nullable TextPaint titlePaint, subtitlePaint;
  private String title = "", subtitle = "";

  /** The height of the row in dp, in the design that is on. */
  public static float heightDp () {
    return XgramExpressive.isEnabled() ? M3_HEIGHT_DP : DEFAULT_HEIGHT_DP;
  }

  public SuggestedChatsView (Context context, Tdlib tdlib) {
    super(context);
    this.tdlib = tdlib;
    this.complexReceiver = new ComplexReceiver(this);
    this.avatars = new TGAvatars(tdlib, this, this);
    this.icon = Drawables.get(context.getResources(), R.drawable.baseline_info_16);
    this.text = new Text.Builder("", Integer.MAX_VALUE, Paints.robotoStyleProvider(15f), Theme::textAccent2Color)
      .singleLine()
      .build();

    if (m3) {
      photo = new AvatarReceiver(this);
      photo.setAvatarRadiusPropertyIds(PropertyId.AVATAR_RADIUS_CHAT_LIST, PropertyId.AVATAR_RADIUS_CHAT_LIST_FORUM);
      titlePaint = paint(XgramExpressive.TS_TITLE_M);
      subtitlePaint = paint(XgramExpressive.TS_BODY_M);
    } else {
      photo = null;
      titlePaint = subtitlePaint = null;
    }
    setMinimumHeight(Screen.dp(m3 ? M3_HEIGHT_DP : DEFAULT_HEIGHT_DP));
    Views.setClickable(this);
    RippleSupport.setTransparentSelector(this);
  }

  private static TextPaint paint (int textStyle) {
    final TextPaint paint = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    paint.setTypeface(XgramExpressive.typeface(textStyle, false));
    paint.setTextSize(Screen.dp(XgramExpressive.textSizeSp(textStyle)));
    return paint;
  }

  /** M3E: {@code chatIds} are never empty but when the row goes ({@code title} is null then). */
  private void setRow (long[] chatIds, @Nullable String title, @Nullable String subtitle, boolean animated) {
    this.title = title != null ? title : "";
    this.subtitle = subtitle != null ? subtitle : "";
    if (chatIds.length > 0) {
      photo.requestMessageSender(tdlib, tdlib.sender(chatIds[0]), AvatarReceiver.Options.NONE);
    } else {
      photo.clear();
    }
    avatars.setChatIds(chatIds.length > 1 ? Arrays.copyOfRange(chatIds, 1, Math.min(4, chatIds.length)) : null, animated);
    setContentDescription(this.subtitle.isEmpty() ? this.title : this.title + ", " + this.subtitle);
    invalidate();
  }

  public void xgramSetBirthdays (long[] chatIds, String value, String title, String subtitle, boolean animated) {
    if (xgramIcon == null) {
      xgramIcon = Drawables.get(getResources(), R.drawable.baseline_cake_variant_24);
    }
    if (m3) {
      xgramBirthdays = true;
      setRow(chatIds, title, subtitle, animated);
      return;
    }
    avatars.setChatIds(Arrays.copyOf(chatIds, Math.min(3, chatIds.length)), animated);
    text.set(getTextMaxWidth(), value != null ? value : "", null);
    xgramBirthdays = true;
    invalidate();
  }

  private boolean xgramBirthdays;

  public void setChatIds (long[] chatIds, boolean animated) {
    xgramBirthdays = false;
    int chatCount = chatIds.length;
    if (m3) {
      setRow(chatIds, chatCount > 0 ? Lang.plural(R.string.xNewChatsAvailableToJoin, chatCount).replace("**", "") : null, null, animated);
      return;
    }
    avatars.setChatIds(Arrays.copyOf(chatIds, Math.min(3, chatIds.length)), animated);

    if (chatCount > 0) {
      String in = Lang.plural(R.string.xNewChatsAvailableToJoin, chatCount);
      TdApi.FormattedText formattedText = TD.toFormattedText(in, false);
      if (TD.parseMarkdownWithEntities(formattedText) && formattedText.entities.length > 0) {
        TextEntity[] entities = TextEntity.valueOf(tdlib, formattedText, null);
        for (TextEntity entity : entities) {
          if (entity.isBold()) {
            entity.setCustomColorSet(Theme::textLinkColor);
          }
        }
        text.set(getTextMaxWidth(), formattedText.text, entities);
      } else {
        text.set(getTextMaxWidth(), in, null);
      }
    }
  }

  @Override
  protected void onDraw (@NonNull Canvas canvas) {
    int cy = getHeight() / 2;
    if (m3) {
      drawRow(canvas, cy);
      return;
    }
    avatars.draw(canvas, complexReceiver, Screen.dp(7f), cy, Gravity.LEFT, 1f);

    int textX = Math.round(avatars.getAnimatedWidth() + avatars.getAvatarsVisibility() * Screen.dp(7f)) + Screen.dp(7f);
    int textY = cy - text.getLineCenterY();
    text.draw(canvas, textX, textY);

    Drawables.drawCentered(canvas, xgramBirthdays && xgramIcon != null ? xgramIcon : icon, getWidth() - Screen.dp(xgramBirthdays ? 24f : 20f), cy, Paints.getBackgroundIconPorterDuffPaint());
  }

  private void drawRow (Canvas c, int cy) {
    final int mode = Settings.instance().getChatListMode(), width = getWidth();
    final boolean rtl = Lang.rtl();

    final int size = Math.min(Screen.dp(M3_PHOTO_DP), ChatView.getAvatarSize(mode));
    final int start = ChatView.getAvatarLeftFull(mode) - size / 2, left = rtl ? width - start - size : start;
    photo.setBounds(left, cy - size / 2, left + size, cy - size / 2 + size);
    if (photo.needPlaceholder()) {
      photo.drawPlaceholder(c);
    }
    photo.draw(c);

    // The end: the icon, before it who else it is about
    final Drawable icon = xgramBirthdays && xgramIcon != null ? xgramIcon : this.icon;
    int end = Screen.dp(24f); // the middle of the icon: under the times
    Drawables.drawCentered(c, icon, rtl ? end : width - end, cy, Paints.getBackgroundIconPorterDuffPaint());
    end += Screen.dp(12f + 8f);
    avatars.draw(c, complexReceiver, rtl ? end : width - end, cy, rtl ? Gravity.LEFT : Gravity.RIGHT, 1f);
    end += Math.round(avatars.getAnimatedWidth() + avatars.getAvatarsVisibility() * Screen.dp(8f));

    final int textStart = ChatView.getLeftPadding(mode), available = Math.max(0, width - textStart - end);
    if (subtitle.isEmpty()) {
      drawLine(c, title, titlePaint, XgramExpressive.ON_SURFACE, textStart, cy - (titlePaint.ascent() + titlePaint.descent()) / 2f, available, rtl);
    } else {
      drawLine(c, title, titlePaint, XgramExpressive.ON_SURFACE, textStart, cy - Screen.dp(3f), available, rtl);
      drawLine(c, subtitle, subtitlePaint, XgramExpressive.ON_SURFACE_VARIANT, textStart, cy + Screen.dp(17f), available, rtl);
    }
  }

  private void drawLine (Canvas c, String text, TextPaint paint, int colorRole, int start, float baseline, int available, boolean rtl) {
    final String line = TextUtils.ellipsize(text, paint, available, TextUtils.TruncateAt.END).toString();
    paint.setColor(XgramExpressive.color(colorRole));
    c.drawText(line, rtl ? getWidth() - start - paint.measureText(line) : start, baseline, paint);
  }

  @Override
  public void onSizeChanged () {
    if (ViewCompat.isLaidOut(this)) {
      text.changeMaxWidth(getTextMaxWidth());
    }
    invalidate();
  }

  @Override
  protected void onSizeChanged (int width, int height, int oldWidth, int oldHeight) {
    super.onSizeChanged(width, height, oldWidth, oldHeight);
    if (width != oldWidth) {
      text.changeMaxWidth(getTextMaxWidth());
      invalidate();
    }
  }

  @Override
  public void onInvalidateMedia (TGAvatars avatars) {
    avatars.requestFiles(complexReceiver, /* isUpdate */ true, /* neverClear */ false);
  }

  @Override
  public void attach () {
    complexReceiver.attach();
    if (photo != null) {
      photo.attach();
    }
  }

  @Override
  public void detach () {
    complexReceiver.detach();
    if (photo != null) {
      photo.detach();
    }
  }

  @Override
  public void performDestroy () {
    text.performDestroy();
    complexReceiver.performDestroy();
    if (photo != null) {
      photo.destroy();
    }
  }

  private int getTextMaxWidth () {
    if (!ViewCompat.isLaidOut(this)) {
      return Integer.MAX_VALUE;
    }
    return getWidth() - Math.round(avatars.getAnimatedWidth()) - Screen.dp(54);
  }
}
