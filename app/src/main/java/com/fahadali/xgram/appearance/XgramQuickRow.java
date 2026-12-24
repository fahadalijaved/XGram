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
package com.fahadali.xgram.appearance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * The most used options of a menu side by side at the top of its sheet: a connected button group (Material 3
 * Expressive), an icon over a name on each, as tall as the options under it. Every button is a view of its own, so
 * TalkBack reads and presses them one by one. A menu that opens as a card has them as icons ({@link #parts}).
 */
public final class XgramQuickRow extends LinearLayout {
  private static final float GAP = 2f, ICON_GAP = 2f, LABEL_SIZE = 12f, LABEL_MIN_SIZE = 10f, LABEL_LINE = 16f, SIDE = 4f;

  private final View.OnClickListener onClick;
  private final boolean expressive;
  private final List<TextView> buttons = new ArrayList<>(5);
  private int ink;

  public XgramQuickRow (Context context, View.OnClickListener onClick) {
    super(context);
    this.onClick = onClick;
    this.expressive = XgramExpressive.isEnabled();
    setOrientation(HORIZONTAL);
    setLayoutDirection(Lang.rtl() ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
    setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(heightDp())));
    if (!expressive) {
      setPadding(Screen.dp(4f), 0, Screen.dp(4f), 0);
    }
  }

  private float heightDp () {
    return expressive ? 56f : 54f; // the options' own height: the sheet counts the row as one of them
  }

  public void setItems (@NonNull ViewController.OptionItem[] items) {
    removeAllViews();
    buttons.clear();
    final int count = items.length;
    for (int i = 0; i < count; i++) {
      final ViewController.OptionItem item = items[i];
      final TextView button = new Button(getContext());
      button.setId(item.id);
      button.setText(item.name);
      final Drawable icon = Drawables.get(getResources(), item.icon);
      button.setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null);
      button.setPadding(Screen.dp(SIDE), Screen.dp((heightDp() - 24f - ICON_GAP - LABEL_LINE) / 2f), Screen.dp(SIDE), 0);
      if (expressive) {
        final XgramExpressive.MorphDrawable morph = XgramExpressive.attachPressMorph(button, XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER), XgramExpressive.CORNER_S, XgramExpressive.CORNER_L);
        morph.setColorRole(XgramExpressive.SECONDARY_CONTAINER);
        // The outer corners of the tiles under it, not full ones: a full corner cut into the name of the last button
        final float start = i == 0 ? XgramExpressive.LIST_OUTER_CORNER : XgramExpressive.CORNER_S;
        final float end = i == count - 1 ? XgramExpressive.LIST_OUTER_CORNER : XgramExpressive.CORNER_S;
        morph.setCorners(start, end, end, start);
      } else {
        RippleSupport.setTransparentSelector(button);
      }
      button.setOnClickListener(onClick);
      final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
      if (i > 0 && expressive) {
        params.setMarginStart(Screen.dp(GAP));
      }
      addView(button, params);
      buttons.add(button);
    }
    ink = 0;
    updateColors();
  }

  private void updateColors () {
    final int color = expressive ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.icon);
    if (ink == color) {
      return;
    }
    ink = color;
    for (TextView button : buttons) {
      button.setTextColor(expressive ? color : Theme.getColor(ColorId.text));
      final Drawable icon = button.getCompoundDrawables()[1];
      if (icon != null) {
        icon.setColorFilter(Paints.getColorFilter(color));
      }
    }
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    // Names too long for their buttons (other languages) get smaller before they are cut: all of them, in one size
    final int count = buttons.size();
    final int width = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight() - (expressive ? Screen.dp(GAP) * (count - 1) : 0);
    if (count > 0 && width > 0) {
      final int room = width / count - Screen.dp(SIDE) * 2;
      final TextPaint paint = new TextPaint(buttons.get(0).getPaint());
      float size = LABEL_SIZE;
      for (; size > LABEL_MIN_SIZE; size -= .5f) {
        paint.setTextSize(Screen.dp(size));
        float longest = 0f;
        for (TextView button : buttons) {
          longest = Math.max(longest, paint.measureText(button.getText(), 0, button.getText().length()));
        }
        if (longest <= room) {
          break;
        }
      }
      for (TextView button : buttons) {
        if (button.getTextSize() != Screen.dp(size)) {
          button.setTextSize(TypedValue.COMPLEX_UNIT_PX, Screen.dp(size));
        }
      }
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
  }

  @Override
  protected void dispatchDraw (@NonNull Canvas canvas) {
    updateColors(); // the theme may have changed under the open sheet
    super.dispatchDraw(canvas);
  }

  private static final class Button extends TextView {
    Button (Context context) {
      super(context);
      setTypeface(XgramExpressive.isEnabled() ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_M, false) : Fonts.getRobotoRegular());
      setTextSize(TypedValue.COMPLEX_UNIT_DIP, LABEL_SIZE);
      setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      setIncludeFontPadding(false);
      setCompoundDrawablePadding(Screen.dp(ICON_GAP));
      setSingleLine(true);
      setEllipsize(TextUtils.TruncateAt.END);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo (AccessibilityNodeInfo info) {
      super.onInitializeAccessibilityNodeInfo(info);
      info.setClassName(android.widget.Button.class.getName());
    }
  }

  /** The same options as the icons at the top of a card (MenuMoreWrap.xgramSetParts). */
  public static @NonNull XgramMenuParts parts (@NonNull ViewController.OptionItem[] items) {
    final int[] ids = new int[items.length], icons = new int[items.length];
    final String[] titles = new String[items.length];
    for (int i = 0; i < items.length; i++) {
      ids[i] = items[i].id;
      icons[i] = items[i].icon;
      titles[i] = items[i].name.toString();
    }
    return new XgramMenuParts(ids, titles, icons);
  }
}
