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
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import androidx.annotation.RequiresApi;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.mediaview.SliderView;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.widget.NoScrollTextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.reference.ReferenceList;

/**
 * What messages look like (AyuGram, exteraGram): sticker and emoji sizes and the bubbles ({@link XgramBubbleShape}). In the
 * classic look the rows sit under Telegram X's text size slider on Chat style; with Expressive design
 * {@link com.fahadali.xgram.compose.XgramChatStylePanel} has the controls.
 */
public final class XgramChatLook {
  private XgramChatLook () { }

  /** Even steps of 10%, so every stop moves the preview by the same amount. */
  public static final int[] STICKER_SCALES = {50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 160, 170, 180, 190, 200};
  /** 0: emoji stay text-sized inside the bubble (Telegram X's "Big emoji" off); then even steps of 25%. */
  public static final int[] EMOJI_SCALES = {0, 50, 75, 100, 125, 150, 175, 200, 225, 250, 275, 300};
  /** In dp. */
  public static final int[] BUBBLE_RADII = {0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28};

  private static final int VALUE_PERCENT = 0, VALUE_RADIUS = 1, VALUE_EMOJI = 2, VALUE_SHAPE = 3, VALUE_LINE = 4, VALUE_LINE_COLOR = 5;

  /** Bubble shape: a ready shape with other corners, or another tail. */
  private static final int SHAPE_OWN = -1;

  /** A chat that is open while Chat style changes how messages look: under it, or beside it on a large screen. */
  public interface Listener {
    void onChatLookChanged ();
  }

  private static final ReferenceList<Listener> listeners = new ReferenceList<>();
  private static @Nullable Listener changing;
  private static final Runnable notifyListeners = () -> {
    for (Listener listener : listeners) {
      if (listener != changing) {
        listener.onChatLookChanged();
      }
    }
    changing = null;
  };

  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  /** @param by has changed already. The others follow when the finger rests: they lay out all of their messages again. */
  public static void onChanged (Listener by) {
    changing = by;
    UI.removePendingRunnable(notifyListeners);
    UI.post(notifyListeners, 300L);
  }

  private interface IntCallback {
    void run (int value);
  }

  private interface IntSetting {
    int get ();
    void set (int value);
  }

  /**
   * @param rebuild relayouts the preview messages
   * @param reload loads them again (needed when emoji-only messages switch between bubble and big emoji)
   */
  public static void addRows (ViewController<?> c, LinearLayout bottomWrap, Runnable rebuild, Runnable reload) {
    XgramSettings settings = XgramSettings.instance();
    Context context = c.context();
    addSlider(c, bottomWrap, R.string.XgramStickerSize, STICKER_SCALES, new IntSetting() {
      @Override public int get () { return settings.stickerScale(); }
      @Override public void set (int value) { settings.setStickerScale(value); }
    }, VALUE_PERCENT, rebuild);
    addSlider(c, bottomWrap, R.string.XgramEmojiSize, EMOJI_SCALES, new IntSetting() {
      @Override
      public int get () {
        return emojiScale();
      }

      @Override
      public void set (int value) {
        if (setEmojiScale(value)) {
          reload.run();
        }
      }
    }, VALUE_EMOJI, rebuild);

    // A shape sets all of the rows below it (Theme: back to the theme's corners), and each of them can change it afterwards
    final List<Runnable> shapeRows = new ArrayList<>();
    final Runnable onShape = () -> {
      for (Runnable row : shapeRows) {
        row.run();
      }
      rebuild.run();
    };
    shapeRows.add(addSlider(c, bottomWrap, R.string.XgramBubbleShape, XgramBubbleShape.WITH_THEME, new IntSetting() {
      @Override public int get () { return XgramBubbleShape.isOwn() ? SHAPE_OWN : settings.bubbleShape(); }
      @Override public void set (int value) { XgramBubbleShape.pick(value); }
    }, VALUE_SHAPE, onShape));
    shapeRows.add(addSlider(c, bottomWrap, R.string.XgramBubbleCorners, BUBBLE_RADII, new IntSetting() {
      @Override public int get () { return Math.round(XgramBubbleShape.radius()); }
      @Override public void set (int value) { settings.setBubbleRadius(value); }
    }, VALUE_RADIUS, onShape));
    shapeRows.add(addSlider(c, bottomWrap, R.string.XgramBubbleMergedCorners, BUBBLE_RADII, new IntSetting() {
      @Override public int get () { return Math.round(XgramBubbleShape.merged()); }
      @Override public void set (int value) { settings.setBubbleMergeRadius(value); }
    }, VALUE_RADIUS, onShape));

    SettingView tail = new SettingView(context, c.tdlib());
    tail.setId(R.id.btn_xgramBubbleTail);
    tail.setType(SettingView.TYPE_RADIO);
    tail.setName(R.string.XgramBubbleTail);
    tail.getToggler().setRadioEnabled(settings.bubbleTail(), false);
    tail.addThemeListeners(c);
    tail.setOnClickListener(v -> {
      settings.setBubbleTail(tail.getToggler().toggle(true));
      onShape.run(); // the shape is the user's own now, or a ready one again
    });
    tail.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(52f)));
    bottomWrap.addView(tail);
    shapeRows.add(() -> tail.getToggler().setRadioEnabled(settings.bubbleTail(), true));

    // The outline: its width, and its color on everyone else's bubbles and on yours. Each of them can turn it on or off
    final Runnable[] lineRows = new Runnable[3];
    final IntCallback onLine = changed -> {
      for (int i = 0; i < lineRows.length; i++) {
        if (i != changed) { // that one is under the finger
          lineRows[i].run();
        }
      }
    };
    lineRows[0] = addSlider(c, bottomWrap, R.string.XgramBubbleOutline, XgramBubbleShape.LINES, new IntSetting() {
      @Override public int get () { return settings.bubbleLine(); }
      @Override
      public void set (int value) {
        XgramBubbleShape.pickLine(value);
        onLine.run(0);
      }
    }, VALUE_LINE, rebuild);
    for (int side = 0; side < 2; side++) {
      final boolean isOutgoing = side == 1;
      final int row = 1 + side;
      lineRows[row] = addSlider(c, bottomWrap, isOutgoing ? R.string.XgramBubbleLineOut : R.string.XgramBubbleLineIn, XgramBubbleShape.LINE_COLORS_CLASSIC, new IntSetting() {
        @Override
        public int get () {
          final int color = XgramBubbleShape.pickedLineColor(isOutgoing);
          return color == XgramBubbleShape.LINE_SECOND || color == XgramBubbleShape.LINE_THIRD ? XgramBubbleShape.LINE_ACCENT : color; // Expressive has more of them
        }

        @Override
        public void set (int value) {
          XgramBubbleShape.pickLineColor(isOutgoing, value);
          onLine.run(row);
        }
      }, VALUE_LINE_COLOR, rebuild);
    }

    // The outgoing bubbles take the wallpaper's color, each chat its own
    SettingView colors = new SettingView(context, c.tdlib());
    colors.setId(R.id.btn_xgramWallpaperColors);
    colors.setType(SettingView.TYPE_RADIO);
    colors.setName(R.string.XgramWallpaperColorsLong);
    colors.getToggler().setRadioEnabled(settings.wallpaperColors(), false);
    colors.addThemeListeners(c);
    colors.setOnClickListener(v -> {
      settings.setWallpaperColors(colors.getToggler().toggle(true));
      rebuild.run();
    });
    colors.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(52f)));
    bottomWrap.addView(colors);

    // The sender's avatar next to the last message of a group (Telegram, Google Messages) instead of the first
    SettingView avatar = new SettingView(context, c.tdlib());
    avatar.setId(R.id.btn_xgramAvatarAtLast);
    avatar.setType(SettingView.TYPE_RADIO);
    avatar.setName(R.string.XgramAvatarAtLast);
    avatar.getToggler().setRadioEnabled(settings.avatarAtLastMessage(), false);
    avatar.addThemeListeners(c);
    avatar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(52f)));
    bottomWrap.addView(avatar);

    // A small avatar before the sender's name inside the bubble: no avatar column, bubbles start at the edge.
    // One place at a time: turning one on turns the other off.
    SettingView inline = new SettingView(context, c.tdlib());
    inline.setId(R.id.btn_xgramAvatarInline);
    inline.setType(SettingView.TYPE_RADIO);
    inline.setName(R.string.XgramAvatarInline);
    inline.getToggler().setRadioEnabled(settings.avatarInline(), false);
    inline.addThemeListeners(c);
    inline.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(52f)));
    bottomWrap.addView(inline);

    avatar.setOnClickListener(v -> {
      boolean on = avatar.getToggler().toggle(true);
      settings.setAvatarAtLastMessage(on);
      if (on && settings.avatarInline()) {
        settings.setAvatarInline(false);
        inline.getToggler().setRadioEnabled(false, true);
      }
      rebuild.run();
    });
    inline.setOnClickListener(v -> {
      boolean on = inline.getToggler().toggle(true);
      settings.setAvatarInline(on);
      if (on && settings.avatarAtLastMessage()) {
        settings.setAvatarAtLastMessage(false);
        avatar.getToggler().setRadioEnabled(false, true);
      }
      rebuild.run();
    });
  }

  /** One of {@link #EMOJI_SCALES}. */
  public static int emojiScale () {
    return Settings.instance().useBigEmoji() ? XgramSettings.instance().emojiScale() : 0;
  }

  /** True when the messages have to be made again: emoji alone in a message go into a bubble, or out of it. */
  public static boolean setEmojiScale (int value) {
    final boolean big = value != 0;
    if (big) {
      XgramSettings.instance().setEmojiScale(value);
    }
    if (big != Settings.instance().useBigEmoji()) {
      Settings.instance().setUseBigEmoji(big); // the same switch as Settings → Stickers and emoji → Big emoji
      return true;
    }
    return false;
  }

  public static String percent (int value) {
    return valueText(value, VALUE_PERCENT);
  }

  public static String radiusText (int value) {
    return valueText(value, VALUE_RADIUS);
  }

  /** @param value one of {@link XgramBubbleShape#LINES} */
  public static String lineText (int value) {
    return valueText(value, VALUE_LINE);
  }

  public static String emojiText (int value) {
    return valueText(value, VALUE_EMOJI);
  }

  private static int indexOf (int[] values, int value) {
    int best = 0;
    for (int i = 0; i < values.length; i++) {
      if (Math.abs(values[i] - value) < Math.abs(values[best] - value)) {
        best = i;
      }
    }
    return best;
  }

  private static String valueText (int value, int kind) {
    switch (kind) {
      case VALUE_RADIUS:
        return value < 0 ? Lang.getString(R.string.XgramLookTheme) : Lang.getString(R.string.XgramLookDp, value);
      case VALUE_SHAPE:
        return Lang.getString(value == SHAPE_OWN ? R.string.XgramBubbleOwn : XgramBubbleShape.nameOf(value));
      case VALUE_LINE_COLOR:
        return Lang.getString(XgramBubbleShape.nameOfLine(value));
      case VALUE_LINE:
        if (value == 0) {
          return Lang.getString(R.string.XgramStateOff);
        }
        return value % 10 == 0 ? Lang.getString(R.string.XgramLookDp, value / 10) : Lang.getString(R.string.XgramLookDpPart, String.format(Lang.locale(), "%.1f", value / 10f));
      case VALUE_EMOJI:
        if (value == 0) {
          return Lang.getString(R.string.XgramLookEmojiInBubble);
        }
        return Lang.getString(R.string.XgramLookPercent, value);
      default:
        return Lang.getString(R.string.XgramLookPercent, value);
    }
  }

  /** Returns what shows the setting again after another row changed it. */
  private static Runnable addSlider (ViewController<?> c, LinearLayout bottomWrap, int titleRes, int[] values, IntSetting setting, int kind, Runnable rebuild) {
    Context context = c.context();
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.VERTICAL);
    row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    ViewSupport.setThemedBackground(row, ColorId.filling, c);

    // Title on the start side, the value on the end side.
    FrameLayoutFix labels = new FrameLayoutFix(context);
    labels.setPadding(Screen.dp(20f), Screen.dp(12f), Screen.dp(20f), 0);
    TextView title = new NoScrollTextView(context);
    title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    title.setTextColor(Theme.textAccentColor());
    c.addThemeTextAccentColorListener(title);
    title.setText(Lang.getString(titleRes));
    labels.addView(title, FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Lang.gravity()));
    TextView value = new NoScrollTextView(context);
    value.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    value.setTypeface(Fonts.getRobotoMedium());
    value.setTextColor(Theme.getColor(ColorId.textLink));
    c.addThemeTextColorListener(value, ColorId.textLink);
    value.setText(valueText(setting.get(), kind));
    labels.addView(value, FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, (Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL));
    row.addView(labels, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    SliderView slider = new SliderView(context);
    c.addThemeInvalidateListener(slider);
    slider.setSlideEnabled(true, false);
    slider.xgramSetTouchAnywhere(true); // a tap or drag anywhere on the track, and the preview follows it live
    slider.setValueCount(values.length);
    slider.setValue((float) indexOf(values, setting.get()) / (float) (values.length - 1));
    slider.setListener(new SliderView.Listener() {
      @Override
      public void onSetStateChanged (SliderView view, boolean isSetting) {
        if (!isSetting) {
          int index = Math.round(view.getValue() * (float) (values.length - 1));
          view.animateValue((float) index / (float) (values.length - 1));
        }
      }

      @Override
      public void onValueChanged (SliderView view, float factor) {
        int newValue = values[Math.round(factor * (float) (values.length - 1))];
        if (newValue != setting.get()) {
          setting.set(newValue);
          value.setText(valueText(newValue, kind));
          rebuild.run();
        }
      }

      @Override
      public boolean allowSliderChanges (SliderView view) {
        return true;
      }
    });
    slider.setForceBackgroundColorId(ColorId.sliderInactive);
    slider.setColorId(ColorId.sliderActive, false);
    // Well inside the screen, and the system back gesture leaves the slider alone.
    slider.setPadding(Screen.dp(28f), 0, Screen.dp(28f), 0);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      slider.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
        v.setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, right - left, bottom - top)))
      );
    }
    row.addView(slider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(40f)));

    bottomWrap.addView(row);
    return () -> {
      final int index = indexOf(values, setting.get());
      value.setText(valueText(setting.get(), kind));
      if (index != Math.round(slider.getValue() * (float) (values.length - 1))) { // not the one under the finger
        slider.setValue((float) index / (float) (values.length - 1));
      }
    };
  }

  // Bubble shape

  /** Bubbles differ from what Telegram X's prebaked corner shadows fit. */
  public static boolean hasCustomShape (boolean tail) {
    XgramSettings settings = XgramSettings.instance();
    return tail || XgramBubbleShape.current() != XgramBubbleShape.NONE || settings.bubbleRadius() >= 0 || settings.bubbleMergeRadius() >= 0;
  }

  private static Paint shadowPaint;

  /** A soft shadow around the bubble's own path, drawn outside it only. Call under the path's lock. */
  @RequiresApi(Build.VERSION_CODES.P)
  public static void drawShadow (Canvas c, Path bubblePath, float factor) {
    if (shadowPaint == null) {
      shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
      shadowPaint.setStyle(Paint.Style.FILL);
      shadowPaint.setColor(0xff000000);
    }
    shadowPaint.setShadowLayer(Screen.dp(1.5f), 0, Screen.dp(.5f), ColorUtils.alphaColor(Math.min(1f, factor) * .2f, 0xff000000));
    int save = c.save();
    c.clipOutPath(bubblePath);
    c.drawPath(bubblePath, shadowPaint);
    c.restoreToCount(save);
  }
}
