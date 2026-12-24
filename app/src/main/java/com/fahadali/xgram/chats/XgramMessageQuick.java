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
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMenuParts;

import org.thunderdog.challegram.R;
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
 * What is used most in the menu of a message, side by side above the other options: Reply, Share, Pin, Edit and Copy, in
 * the user's order (Message menu). The sheet has them as buttons with their names under the icons, the popup as icons.
 */
public final class XgramMessageQuick {
  private XgramMessageQuick () { }

  /** A row with a single button saves nothing: the options stay as they are then. */
  private static final int MIN_BUTTONS = 2;

  /** The options that go in the row, taken from a menu already filtered (XgramMessageMenu.filter); null: no row. */
  private static @Nullable List<ViewController.OptionItem> pick (@Nullable ViewController.OptionItem[] items) {
    if (items == null || !XgramMessageMenu.showsIcons()) {
      return null;
    }
    boolean hasCopy = false;
    for (ViewController.OptionItem item : items) {
      if (item != null && item.id == R.id.btn_messageCopy) {
        hasCopy = true;
        break;
      }
    }
    final List<ViewController.OptionItem> quick = new ArrayList<>(5);
    for (ViewController.OptionItem item : items) {
      if (item == null || item.icon == 0 || item.name == null) {
        continue;
      }
      final int id = item.id;
      if (id == R.id.btn_messageReply || id == R.id.btn_messageShare || id == R.id.btn_messageEdit ||
        id == R.id.btn_messagePin || id == R.id.btn_messageUnpin || id == R.id.btn_messageCopy ||
        (id == R.id.btn_messageCopyLink && !hasCopy)) { // a message without text: its link is what there is to copy
        quick.add(item);
      }
    }
    // Something must be left under the row
    return quick.size() >= MIN_BUTTONS && quick.size() < items.length ? quick : null;
  }

  private static ViewController.OptionItem[] without (ViewController.OptionItem[] items, List<ViewController.OptionItem> quick, @Nullable ViewController.OptionItem first) {
    final List<ViewController.OptionItem> rest = new ArrayList<>(items.length);
    if (first != null) {
      rest.add(first);
    }
    for (ViewController.OptionItem item : items) {
      if (!quick.contains(item)) {
        rest.add(item);
      }
    }
    return rest.toArray(new ViewController.OptionItem[0]);
  }

  /** The sheet's options with the row as the first of them ({@code R.id.btn_xgramMessageQuick}). */
  public static @Nullable ViewController.Options apply (@Nullable ViewController.Options options) {
    final List<ViewController.OptionItem> quick = options != null ? pick(options.items) : null;
    if (quick == null) {
      return options;
    }
    final ViewController.OptionItem row = new ViewController.OptionItem(R.id.btn_xgramMessageQuick, "", ViewController.OptionColor.NORMAL, 0);
    row.xgramQuick = quick.toArray(new ViewController.OptionItem[0]);
    final ViewController.Options result = new ViewController.Options(options.info, options.title, options.subtitle, without(options.items, quick, row), options.maxLineCount);
    result.xgramMore = options.xgramMore;
    return result;
  }

  /** The popup's card: its icons at the top ({@link #parts}) and the options left for its rows. */
  public static final class Popup {
    public final ViewController.OptionItem[] rows;
    public final @Nullable XgramMenuParts parts;

    Popup (ViewController.OptionItem[] rows, @Nullable XgramMenuParts parts) {
      this.rows = rows;
      this.parts = parts;
    }
  }

  public static @NonNull Popup popup (@NonNull ViewController.OptionItem[] items) {
    final List<ViewController.OptionItem> quick = pick(items);
    if (quick == null) {
      return new Popup(items, null);
    }
    final int[] ids = new int[quick.size()], icons = new int[quick.size()];
    final String[] titles = new String[quick.size()];
    for (int i = 0; i < ids.length; i++) {
      final ViewController.OptionItem item = quick.get(i);
      ids[i] = item.id;
      icons[i] = item.icon;
      titles[i] = item.name.toString();
    }
    return new Popup(without(items, quick, null), new XgramMenuParts(ids, titles, icons));
  }

  /**
   * The sheet's row: a connected button group (Material 3 Expressive), an icon over a name on each, as tall as the
   * options under it. Every button is a view of its own, so TalkBack reads and presses them one by one.
   */
  public static final class Row extends LinearLayout {
    private static final float GAP = 2f, ICON_GAP = 2f, LABEL_SIZE = 12f, LABEL_MIN_SIZE = 10f, LABEL_LINE = 16f, SIDE = 4f;

    private final View.OnClickListener onClick;
    private final boolean expressive;
    private final List<TextView> buttons = new ArrayList<>(5);
    private int ink;

    public Row (Context context, View.OnClickListener onClick) {
      super(context);
      this.onClick = onClick;
      this.expressive = XgramExpressive.isEnabled();
      setOrientation(HORIZONTAL);
      setLayoutDirection(org.thunderdog.challegram.core.Lang.rtl() ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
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
          final float start = i == 0 ? XgramExpressive.CORNER_FULL : XgramExpressive.CORNER_S;
          final float end = i == count - 1 ? XgramExpressive.CORNER_FULL : XgramExpressive.CORNER_S;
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
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        // A long name (other languages) gets smaller before it is cut
        final int room = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        if (room > 0) {
          float size = LABEL_SIZE;
          final android.text.TextPaint paint = new android.text.TextPaint(getPaint());
          for (; size > LABEL_MIN_SIZE; size -= .5f) {
            paint.setTextSize(Screen.dp(size));
            if (paint.measureText(getText(), 0, getText().length()) <= room) {
              break;
            }
          }
          if (getTextSize() != Screen.dp(size)) {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, Screen.dp(size));
          }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
      }

      @Override
      public void onInitializeAccessibilityNodeInfo (AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Button.class.getName());
      }
    }
  }
}
