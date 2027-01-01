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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

/**
 * The top spacer of the emoji, sticker and GIF pages (MediaStickersAdapter TYPE_KEYBOARD_TOP, MediaGifsAdapter's header)
 * with Telegram's search field at its bottom, under the panel's tabs: it scrolls away with the page. A tap starts the
 * search in the message box (EmojiLayout.Listener.xgramOnEmojiSearch, onSearchRequested). The sticker page has a round
 * button beside it that makes a sticker from a picture (XgramStickerMaker).
 */
public final class XgramEmojiSearchSpacer extends View {
  /** The room it adds to the spacer. */
  public static final float ROW_DP = 52f;
  private static final float PILL_DP = 40f, SIDE_DP = 12f, BOTTOM_DP = 6f;

  private final RectF pill = new RectF();
  private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final Drawable icon = Drawables.get(R.drawable.baseline_search_24);
  private final String hint;
  private boolean hasButton;

  /** The field, with {@code onMake} the round button at its end. */
  public static View create (Context context, @androidx.annotation.StringRes int hintRes, Runnable onSearch, @Nullable Runnable onMake) {
    final XgramEmojiSearchSpacer field = new XgramEmojiSearchSpacer(context, hintRes, onSearch);
    if (onMake == null) {
      return field;
    }
    field.hasButton = true;
    final FrameLayout wrap = new FrameLayout(context);
    wrap.addView(field, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    final MakeButton button = new MakeButton(context, onMake);
    wrap.addView(button, new FrameLayout.LayoutParams(Screen.dp(PILL_DP + SIDE_DP + GAP_DP), Screen.dp(ROW_DP), android.view.Gravity.BOTTOM | (Lang.rtl() ? android.view.Gravity.LEFT : android.view.Gravity.RIGHT)));
    return wrap;
  }

  /** The space between the field and the button. */
  private static final float GAP_DP = 8f;

  private static final class MakeButton extends View {
    private final Drawable icon = Drawables.get(R.drawable.xgram_make_sticker_24);

    MakeButton (Context context, Runnable onMake) {
      super(context);
      setOnClickListener(v -> {
        com.fahadali.xgram.XgramHaptics.tap(v);
        onMake.run();
      });
      setContentDescription(Lang.getString(R.string.XgramStickerMake));
      org.thunderdog.challegram.tool.Views.setClickable(this);
    }

    @Override
    public CharSequence getAccessibilityClassName () {
      return android.widget.Button.class.getName();
    }

    @Override
    protected void drawableStateChanged () {
      super.drawableStateChanged();
      invalidate();
    }

    @Override
    protected void onDraw (Canvas c) {
      final boolean m3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      final float radius = Screen.dp(PILL_DP) / 2f;
      final float x = Lang.rtl() ? Screen.dp(SIDE_DP) + radius : getWidth() - Screen.dp(SIDE_DP) - radius;
      final float y = getHeight() - Screen.dp(BOTTOM_DP) - radius;
      final int fill = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : Theme.getColor(ColorId.background);
      final int content = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.icon);
      c.drawCircle(x, y, radius, Paints.fillingPaint(isPressed() ? androidx.core.graphics.ColorUtils.blendARGB(fill, content, .1f) : fill));
      Drawables.draw(c, icon, x - icon.getMinimumWidth() / 2f, y - icon.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(content));
    }
  }

  public XgramEmojiSearchSpacer (Context context, @androidx.annotation.StringRes int hintRes, Runnable onSearch) {
    super(context);
    hint = Lang.getString(hintRes);
    textPaint.setTypeface(Fonts.getRobotoRegular());
    textPaint.setTextSize(Screen.sp(16f));
    setOnClickListener(v -> onSearch.run());
    setContentDescription(hint);
  }

  @Override
  protected void onDraw (Canvas c) {
    final boolean m3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    final float bottom = getHeight() - Screen.dp(BOTTOM_DP);
    pill.set(Screen.dp(SIDE_DP), bottom - Screen.dp(PILL_DP), getWidth() - Screen.dp(SIDE_DP), bottom);
    if (hasButton) {
      final float room = Screen.dp(PILL_DP) + Screen.dp(GAP_DP);
      if (Lang.rtl()) {
        pill.left += room;
      } else {
        pill.right -= room;
      }
    }
    final int fill = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.background);
    final int content = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textPlaceholder);
    final float radius = m3 ? pill.height() / 2f : Screen.dp(4f);
    c.drawRoundRect(pill, radius, radius, Paints.fillingPaint(fill));
    final boolean rtl = Lang.rtl();
    final float iconX = rtl ? pill.right - Screen.dp(12f) - icon.getMinimumWidth() : pill.left + Screen.dp(12f);
    Drawables.draw(c, icon, iconX, pill.centerY() - icon.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(content)); // the hint's colour (PorterDuffPaint only takes icon colour ids)
    textPaint.setColor(content);
    final float textWidth = textPaint.measureText(hint);
    final float textX = rtl ? iconX - Screen.dp(12f) - textWidth : iconX + icon.getMinimumWidth() + Screen.dp(12f);
    final Paint.FontMetrics metrics = textPaint.getFontMetrics();
    c.drawText(hint, textX, pill.centerY() - (metrics.ascent + metrics.descent) / 2f, textPaint);
  }
}
