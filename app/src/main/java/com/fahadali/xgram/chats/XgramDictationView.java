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

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

/**
 * Voice typing's look while it listens, over the chat's message box (official Telegram's): a glowing gradient that
 * runs around the field and breathes with the voice, a trash button where the emoji button is, a big glowing send
 * button where the record button is, and above the box a settings button and the language chip. Touches anywhere
 * else go through to the message box (the text can be scrolled and read).
 */
public class XgramDictationView extends View {
  public interface Callback {
    /** The field (its rounded rect), the send button's and the trash button's centres, in this view's coordinates. */
    boolean getGeometry (RectF field, PointF send, PointF trash);
    void onTrash ();
    void onSend ();
    void onSettings ();
  }

  private static final int[] GLOW_COLORS = {0xff7b5cff, 0xff4f8cff, 0xff2fd0ff, 0xffb45cff, 0xffff5ca8, 0xff7b5cff};

  private final Callback callback;
  private final RectF field = new RectF(), tmp = new RectF();
  private final PointF send = new PointF(), trash = new PointF();
  private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Matrix matrix = new Matrix();
  private SweepGradient gradient;
  private float gradientCx = Float.NaN, gradientCy = Float.NaN;
  private final Drawable trashIcon, sendIcon, settingsIcon, languageIcon;

  private float rotation, appear, level, shownLevel;
  private boolean recognizing;
  private String language;
  private final ValueAnimator spin, show;

  private final RectF chip = new RectF();
  private final PointF settings = new PointF();
  private int pressed; // 0 none, 1 trash, 2 send, 3 settings

  public XgramDictationView (Context context, Callback callback) {
    super(context);
    this.callback = callback;
    trashIcon = Drawables.get(getResources(), R.drawable.baseline_delete_24);
    sendIcon = Drawables.get(getResources(), R.drawable.baseline_send_24);
    settingsIcon = Drawables.get(getResources(), R.drawable.baseline_settings_24);
    languageIcon = Drawables.get(getResources(), R.drawable.baseline_language_24);
    stroke.setStyle(Paint.Style.STROKE);
    text.setTypeface(Fonts.getRobotoMedium());
    text.setTextSize(Screen.dp(15f));
    spin = ValueAnimator.ofFloat(0f, 360f);
    spin.setDuration(2600);
    spin.setRepeatCount(ValueAnimator.INFINITE);
    spin.setInterpolator(new LinearInterpolator());
    spin.addUpdateListener(a -> {
      rotation = (float) a.getAnimatedValue();
      shownLevel += (level - shownLevel) * .25f;
      invalidate();
    });
    show = ValueAnimator.ofFloat(0f, 1f);
    show.setDuration(220);
    show.addUpdateListener(a -> {
      appear = (float) a.getAnimatedValue();
      invalidate();
    });
    language = Lang.getString(R.string.XgramDictateDetecting);
  }

  public void start () {
    appear = 0f;
    show.start();
    spin.start();
  }

  public void stopAnimations () {
    spin.cancel();
    show.cancel();
  }

  /** The voice's loudness, 0..1: the glow breathes with it. */
  public void setLevel (float level) {
    this.level = Math.max(0f, Math.min(1f, level));
  }

  public void setRecognizing (boolean recognizing) {
    this.recognizing = recognizing;
    invalidate();
  }

  public void setLanguage (@Nullable String language) {
    this.language = language != null ? language : Lang.getString(R.string.XgramDictateDetecting);
    invalidate();
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    stopAnimations();
  }

  private static int role (int role, int fallback) {
    return XgramExpressive.isEnabled() ? XgramExpressive.color(role) : fallback;
  }

  @Override
  protected void onDraw (Canvas c) {
    if (!callback.getGeometry(field, send, trash)) {
      return;
    }
    final float a = appear;
    final float cornerRadius = Math.min(field.height() / 2f, Screen.dp(24f));

    // The glow: a gradient running around the field, wider and brighter with the voice
    float cx = field.centerX(), cy = field.centerY();
    if (gradient == null || cx != gradientCx || cy != gradientCy) {
      gradient = new SweepGradient(cx, cy, GLOW_COLORS, null);
      gradientCx = cx;
      gradientCy = cy;
    }
    matrix.setRotate(rotation, cx, cy);
    gradient.setLocalMatrix(matrix);
    stroke.setShader(gradient);
    final float breath = recognizing ? .35f : .4f + shownLevel * .6f;
    final float[] widths = {14f, 9f, 5f, 2f};
    final int[] alphas = {(int) (28 * breath), (int) (50 * breath), (int) (90 * breath), 255};
    for (int i = 0; i < widths.length; i++) {
      stroke.setStrokeWidth(Screen.dp(widths[i]) * (i < 3 ? (.6f + shownLevel * .6f) : 1f));
      stroke.setAlpha((int) (alphas[i] * a));
      c.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
    }
    stroke.setShader(null);

    // Trash, where the emoji button is
    final float buttonRadius = Screen.dp(20f);
    fill.setColor(role(XgramExpressive.SURFACE_CONTAINER_HIGH, Theme.fillingColor()));
    fill.setAlpha((int) (255 * a));
    c.drawCircle(trash.x, trash.y, buttonRadius, fill);
    drawIcon(c, trashIcon, trash.x, trash.y, role(XgramExpressive.ON_SURFACE_VARIANT, Theme.iconColor()), a, pressed == 1);

    // The send button: big, primary, glowing
    final float sendRadius = Screen.dp(26f) * (.85f + .15f * a) * (pressed == 2 ? .92f : 1f);
    final int primary = role(XgramExpressive.PRIMARY, Theme.getColor(org.thunderdog.challegram.theme.ColorId.circleButtonRegular));
    for (int i = 3; i >= 1; i--) {
      fill.setColor(primary);
      fill.setAlpha((int) ((recognizing ? 18 : 22 + 30 * shownLevel) * a / i));
      c.drawCircle(send.x, send.y, sendRadius + Screen.dp(5f * i) * (.5f + shownLevel), fill);
    }
    fill.setColor(primary);
    fill.setAlpha((int) (255 * a));
    c.drawCircle(send.x, send.y, sendRadius, fill);
    drawIcon(c, sendIcon, send.x, send.y, role(XgramExpressive.ON_PRIMARY, Color.WHITE), a, false);

    // Above the box: settings and the language chip
    final float rowCy = field.top - Screen.dp(30f);
    final float chipHeight = Screen.dp(40f);
    final boolean rtl = Lang.rtl();
    settings.set(rtl ? getWidth() - field.left - chipHeight / 2f : field.left + chipHeight / 2f, rowCy);
    final int chipFill = role(XgramExpressive.SURFACE_CONTAINER_HIGHEST, Theme.fillingColor());
    final int onChip = role(XgramExpressive.ON_SURFACE, Theme.textAccentColor());
    fill.setColor(chipFill);
    fill.setAlpha((int) (240 * a));
    c.drawCircle(settings.x, settings.y, chipHeight / 2f, fill);
    drawIcon(c, settingsIcon, settings.x, settings.y, onChip, a, pressed == 3);

    final String label = recognizing ? Lang.getString(R.string.XgramDictateRecognizingShort) : language;
    final float labelWidth = text.measureText(label);
    final float chipWidth = Screen.dp(16f + 24f + 8f + 16f) + labelWidth;
    final float chipStart = settings.x + (rtl ? -1 : 1) * (chipHeight / 2f + Screen.dp(8f));
    chip.set(rtl ? chipStart - chipWidth : chipStart, rowCy - chipHeight / 2f, rtl ? chipStart : chipStart + chipWidth, rowCy + chipHeight / 2f);
    c.drawRoundRect(chip, chipHeight / 2f, chipHeight / 2f, fill);
    final float iconCx = rtl ? chip.right - Screen.dp(16f + 12f) : chip.left + Screen.dp(16f + 12f);
    drawIcon(c, languageIcon, iconCx, rowCy, onChip, a, false);
    text.setColor(onChip);
    text.setAlpha((int) (255 * a));
    final float textX = rtl ? iconCx - Screen.dp(12f + 8f) - labelWidth : iconCx + Screen.dp(12f + 8f);
    c.drawText(label, textX, rowCy - (text.descent() + text.ascent()) / 2f, text);
  }

  private void drawIcon (Canvas c, @Nullable Drawable icon, float cx, float cy, int color, float alpha, boolean pressed) {
    if (icon == null) {
      return;
    }
    Paint paint = Paints.getPorterDuffPaint(color);
    paint.setAlpha((int) (255 * alpha * (pressed ? .6f : 1f)));
    Drawables.draw(c, icon, cx - icon.getMinimumWidth() / 2f, cy - icon.getMinimumHeight() / 2f, paint);
    paint.setAlpha(255);
  }

  private int hit (float x, float y) {
    final float r = Screen.dp(26f);
    if (Math.hypot(x - send.x, y - send.y) <= r + Screen.dp(4f)) {
      return 2;
    }
    if (Math.hypot(x - trash.x, y - trash.y) <= r) {
      return 1;
    }
    if (Math.hypot(x - settings.x, y - settings.y) <= r) {
      return 3;
    }
    return 0;
  }

  @SuppressLint("ClickableViewAccessibility")
  @Override
  public boolean onTouchEvent (MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        pressed = hit(e.getX(), e.getY());
        if (pressed == 0) {
          return false; // the message box gets it
        }
        invalidate();
        return true;
      }
      case MotionEvent.ACTION_UP: {
        int was = pressed;
        pressed = 0;
        invalidate();
        if (was != 0 && hit(e.getX(), e.getY()) == was) {
          if (was == 1) {
            callback.onTrash();
          } else if (was == 2) {
            callback.onSend();
          } else {
            callback.onSettings();
          }
        }
        return true;
      }
      case MotionEvent.ACTION_CANCEL: {
        pressed = 0;
        invalidate();
        return true;
      }
    }
    return pressed != 0;
  }
}
