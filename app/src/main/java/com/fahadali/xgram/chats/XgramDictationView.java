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
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Build;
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
    /** What sits on top of the message box (the reply, files to send, Undo send), px: the settings and the language go above it. */
    default float getRoomAboveBox () {
      return 0f;
    }
    void onTrash ();
    void onSend ();
    /** While the text is being written: the big button can end that, there are words to keep. */
    boolean canStop ();
    void onSettings ();
    /** "Tidy up" was tapped: on or off from now on. */
    void onTidyChip ();
    /** It was held: its settings. */
    void onTidyChipHold ();
  }

  private static final int[] GLOW_COLORS = {0xff7b5cff, 0xff4f8cff, 0xff2fd0ff, 0xffb45cff, 0xffff5ca8, 0xff7b5cff};

  private final Callback callback;
  private final RectF field = new RectF(), tmp = new RectF();
  private final PointF send = new PointF(), trash = new PointF();
  private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Matrix matrix = new Matrix();
  private SweepGradient gradient;
  private float gradientCx = Float.NaN, gradientCy = Float.NaN;
  private final Drawable trashIcon, sendIcon, doneIcon, stopIcon, settingsIcon, languageIcon, tidyIcon;

  private float rotation, appear, level, shownLevel;
  private boolean recognizing, tidying, tidyIsOn;
  private String language;
  /** Who hears, and with Tidy up who writes. */
  private @Nullable String hearer;
  private String tidyBy = "";
  private final ValueAnimator spin, show;
  /** The bloom: the same gradient, thick and blurred (Android 12+, hardware drawing), flowing around the field. */
  @Nullable private RenderNode bloom;
  private SweepGradient counterGradient;
  private final Matrix counterMatrix = new Matrix();
  private long startTime;

  private final RectF chip = new RectF(), tidyChip = new RectF();
  private final PointF settings = new PointF();
  private int pressed; // 0 none, 1 trash, 2 send, 3 settings, 4 tidy up

  public XgramDictationView (Context context, Callback callback) {
    super(context);
    this.callback = callback;
    trashIcon = Drawables.get(getResources(), R.drawable.baseline_delete_24);
    sendIcon = Drawables.get(getResources(), R.drawable.baseline_send_24);
    doneIcon = Drawables.get(getResources(), R.drawable.baseline_check_24);
    stopIcon = Drawables.get(getResources(), R.drawable.baseline_stop_24);
    settingsIcon = Drawables.get(getResources(), R.drawable.baseline_settings_24);
    tidyIcon = Drawables.get(getResources(), R.drawable.baseline_auto_awesome_24);
    languageIcon = Drawables.get(getResources(), R.drawable.baseline_language_24);
    stroke.setStyle(Paint.Style.STROKE);
    text.setTypeface(Fonts.getRobotoMedium());
    text.setTextSize(Screen.dp(13f));
    spin = ValueAnimator.ofFloat(0f, 360f);
    spin.setDuration(2200);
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
    startTime = android.os.SystemClock.uptimeMillis();
    hearer = XgramDictation.hearerName();
    tidyBy = XgramTidy.by();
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
    this.tidying = false;
    invalidate();
  }

  /**
   * The words are being tidied up, or Gemini has the recording and writes them ([isTidy]: the way they were meant). The big
   * button now stops that, and what is in the box stays as it is.
   */
  public void setWriting (boolean isTidy) {
    recognizing = true;
    tidying = true;
    tidyIsOn = isTidy;
    invalidate();
  }

  /** Which of them can, is known a moment after it began. */
  public void updateTidyBy () {
    tidyBy = XgramTidy.by();
    invalidate();
  }

  public void setLanguage (@Nullable String language) {
    this.language = language != null ? language : Lang.getString(R.string.XgramDictateDetecting);
    invalidate();
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    removeCallbacks(tidyHold);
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

    // The glow: a gradient flowing around the field (two, turning opposite ways, so the colors mix and move), a thin
    // bright line on the edge and a soft blurred bloom around it that swells with the voice and breathes on its own
    float cx = field.centerX(), cy = field.centerY();
    if (gradient == null || cx != gradientCx || cy != gradientCy) {
      gradient = new SweepGradient(cx, cy, GLOW_COLORS, null);
      counterGradient = new SweepGradient(cx, cy, new int[] {0x00000000, 0xff2fd0ff, 0x00000000, 0xffff5ca8, 0x00000000}, null);
      gradientCx = cx;
      gradientCy = cy;
    }
    matrix.setRotate(rotation, cx, cy);
    gradient.setLocalMatrix(matrix);
    counterMatrix.setRotate(-rotation * 1.6f, cx, cy);
    counterGradient.setLocalMatrix(counterMatrix);
    final float t = (android.os.SystemClock.uptimeMillis() - startTime) / 1000f;
    final float breathe = .5f + .5f * (float) Math.sin(t * 2.4f);
    final float energy = recognizing ? .35f + .15f * breathe : .45f + .2f * breathe + shownLevel * .55f;

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && c.isHardwareAccelerated()) {
      if (bloom == null) {
        bloom = new RenderNode("xgramDictationBloom");
        bloom.setRenderEffect(RenderEffect.createBlurEffect(Screen.dp(9f), Screen.dp(9f), Shader.TileMode.DECAL));
      }
      bloom.setPosition(0, 0, getWidth(), getHeight());
      Canvas rc = bloom.beginRecording();
      stroke.setShader(gradient);
      stroke.setStrokeWidth(Screen.dp(6f + 8f * energy));
      stroke.setAlpha((int) (255 * Math.min(1f, .55f + .45f * energy) * a));
      rc.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
      stroke.setShader(counterGradient);
      stroke.setStrokeWidth(Screen.dp(5f + 6f * energy));
      stroke.setAlpha((int) (200 * energy * a));
      rc.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
      // the send button's halo, in the same bloom
      fill.setShader(gradient);
      fill.setAlpha((int) (230 * Math.min(1f, .4f + .6f * energy) * a));
      rc.drawCircle(send.x, send.y, Screen.dp(20f + 4f * energy), fill);
      fill.setShader(null);
      bloom.endRecording();
      c.drawRenderNode(bloom);
    } else {
      stroke.setShader(gradient);
      final float[] widths = {14f, 9f, 5f};
      final int[] alphas = {28, 50, 90};
      for (int i = 0; i < widths.length; i++) {
        stroke.setStrokeWidth(Screen.dp(widths[i]) * (.6f + energy * .6f));
        stroke.setAlpha((int) (alphas[i] * energy * a));
        c.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
      }
    }
    // the edge: bright and thin, both gradients
    stroke.setShader(gradient);
    stroke.setStrokeWidth(Screen.dp(2f));
    stroke.setAlpha((int) (255 * a));
    c.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
    stroke.setShader(counterGradient);
    stroke.setAlpha((int) (160 * a));
    c.drawRoundRect(field, cornerRadius, cornerRadius, stroke);
    stroke.setShader(null);

    // Trash, in the emoji button's place (that one is hidden meanwhile): the icon alone, as the field's other buttons
    if (pressed == 1) {
      fill.setColor(XgramExpressive.withAlpha(role(XgramExpressive.ON_SURFACE_VARIANT, Theme.iconColor()), XgramExpressive.STATE_PRESSED * a));
      c.drawCircle(trash.x, trash.y, Screen.dp(20f), fill);
    }
    drawIcon(c, trashIcon, trash.x, trash.y, role(XgramExpressive.ON_SURFACE_VARIANT, Theme.iconColor()), a, false, 1f);

    // The send button: big, primary, glowing. With Tidy up it is a check: the words wait in the box to be read first
    final boolean tidy = com.fahadali.xgram.XgramSettings.instance().tidySpeech();
    final float sendRadius = Screen.dp(20f) * (.85f + .15f * a) * (pressed == 2 ? .92f : 1f);
    final int primary = role(XgramExpressive.PRIMARY, Theme.getColor(org.thunderdog.challegram.theme.ColorId.circleButtonRegular));
    final boolean disabled = tidying && !callback.canStop();
    fill.setColor(disabled ? role(XgramExpressive.SURFACE_CONTAINER_HIGHEST, Theme.fillingColor()) : primary);
    fill.setAlpha((int) (255 * a));
    c.drawCircle(send.x, send.y, sendRadius, fill);
    drawIcon(c, tidying ? stopIcon : tidy ? doneIcon : sendIcon, send.x, send.y,
      disabled ? role(XgramExpressive.ON_SURFACE, Theme.textAccentColor()) : role(XgramExpressive.ON_PRIMARY, Color.WHITE), disabled ? a * .38f : a, false, .9f);

    // Above the box: settings and the language chip
    final float rowCy = field.top - callback.getRoomAboveBox() - Screen.dp(24f);
    final float chipHeight = Screen.dp(32f);
    final boolean rtl = Lang.rtl();
    settings.set(rtl ? field.right - chipHeight / 2f : field.left + chipHeight / 2f, rowCy);
    final int chipFill = role(XgramExpressive.SURFACE_CONTAINER_HIGHEST, Theme.fillingColor());
    final int onChip = role(XgramExpressive.ON_SURFACE, Theme.textAccentColor());
    fill.setColor(chipFill);
    fill.setAlpha((int) (240 * a));
    c.drawCircle(settings.x, settings.y, chipHeight / 2f, fill);
    drawIcon(c, settingsIcon, settings.x, settings.y, onChip, a, pressed == 3, .75f);

    final String label = tidying && tidyIsOn ? Lang.getString(R.string.XgramTidyWorking) : recognizing ? Lang.getString(R.string.XgramDictateRecognizingShort) : hearer != null ? hearer + " · " + language : language;
    final float labelWidth = text.measureText(label);
    final float chipWidth = Screen.dp(12f + 18f + 6f + 14f) + labelWidth;
    final float chipStart = settings.x + (rtl ? -1 : 1) * (chipHeight / 2f + Screen.dp(8f));
    chip.set(rtl ? chipStart - chipWidth : chipStart, rowCy - chipHeight / 2f, rtl ? chipStart : chipStart + chipWidth, rowCy + chipHeight / 2f);
    c.drawRoundRect(chip, chipHeight / 2f, chipHeight / 2f, fill);
    final float iconCx = rtl ? chip.right - Screen.dp(12f + 9f) : chip.left + Screen.dp(12f + 9f);
    drawIcon(c, tidying && tidyIsOn ? tidyIcon : languageIcon, iconCx, rowCy, onChip, a, false, .75f);
    text.setColor(onChip);
    text.setAlpha((int) (255 * a));
    final float textX = rtl ? iconCx - Screen.dp(9f + 6f) - labelWidth : iconCx + Screen.dp(9f + 6f);
    c.drawText(label, textX, rowCy - (text.descent() + text.ascent()) / 2f, text);

    // Tidy up, on or off, next to the language, and who does it; without that, or any name, where it doesn't fit
    if (tidying) {
      tidyChip.setEmpty();
      return;
    }
    final float tidyStart = rtl ? chip.left - Screen.dp(8f) : chip.right + Screen.dp(8f);
    final float room = rtl ? tidyStart - (send.x - Screen.dp(20f)) : send.x + Screen.dp(20f) - tidyStart;
    final float aroundLabel = Screen.dp(12f + 18f + 6f + 14f);
    String tidyLabel = Lang.getString(R.string.XgramTidyChip);
    if (tidy && aroundLabel + text.measureText(tidyLabel + " · " + tidyBy) <= room) {
      tidyLabel += " · " + tidyBy;
    }
    final float tidyLabelWidth = text.measureText(tidyLabel);
    final float wholeWidth = aroundLabel + tidyLabelWidth;
    final boolean named = wholeWidth <= room;
    final float tidyWidth = named ? wholeWidth : chipHeight;
    tidyChip.set(rtl ? tidyStart - tidyWidth : tidyStart, rowCy - chipHeight / 2f, rtl ? tidyStart : tidyStart + tidyWidth, rowCy + chipHeight / 2f);
    final int onTidy = tidy ? role(XgramExpressive.ON_PRIMARY, Color.WHITE) : onChip;
    fill.setColor(tidy ? primary : chipFill);
    fill.setAlpha((int) ((tidy ? 255 : 240) * a * (pressed == 4 ? .8f : 1f)));
    c.drawRoundRect(tidyChip, chipHeight / 2f, chipHeight / 2f, fill);
    final float tidyIconCx = !named ? tidyChip.centerX() : rtl ? tidyChip.right - Screen.dp(12f + 9f) : tidyChip.left + Screen.dp(12f + 9f);
    drawIcon(c, tidyIcon, tidyIconCx, rowCy, onTidy, a, false, .75f);
    if (named) {
      text.setColor(onTidy);
      text.setAlpha((int) (255 * a));
      c.drawText(tidyLabel, rtl ? tidyIconCx - Screen.dp(9f + 6f) - tidyLabelWidth : tidyIconCx + Screen.dp(9f + 6f), rowCy - (text.descent() + text.ascent()) / 2f, text);
    }
  }

  private void drawIcon (Canvas c, @Nullable Drawable icon, float cx, float cy, int color, float alpha, boolean pressed, float scale) {
    if (icon == null) {
      return;
    }
    Paint paint = Paints.getPorterDuffPaint(color);
    paint.setAlpha((int) (255 * alpha * (pressed ? .6f : 1f)));
    final int save = c.save();
    c.scale(scale, scale, cx, cy);
    Drawables.draw(c, icon, cx - icon.getMinimumWidth() / 2f, cy - icon.getMinimumHeight() / 2f, paint);
    c.restoreToCount(save);
    paint.setAlpha(255);
  }

  private int hit (float x, float y) {
    final float r = Screen.dp(24f); // 48dp targets
    if (Math.hypot(x - send.x, y - send.y) <= r + Screen.dp(2f)) {
      return 2;
    }
    if (Math.hypot(x - trash.x, y - trash.y) <= r) {
      return 1;
    }
    if (Math.hypot(x - settings.x, y - settings.y) <= r) {
      return 3;
    }
    if (!tidyChip.isEmpty() && x >= tidyChip.left - Screen.dp(4f) && x <= tidyChip.right + Screen.dp(4f) && Math.abs(y - tidyChip.centerY()) <= r) {
      return 4;
    }
    return 0;
  }

  private final Runnable tidyHold = () -> {
    if (pressed == 4) {
      pressed = 0;
      invalidate();
      performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
      onTidyHeld();
    }
  };

  private void onTidyHeld () {
    callback.onTidyChipHold();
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
        if (pressed == 4) {
          postDelayed(tidyHold, android.view.ViewConfiguration.getLongPressTimeout());
        }
        invalidate();
        return true;
      }
      case MotionEvent.ACTION_UP: {
        int was = pressed;
        pressed = 0;
        removeCallbacks(tidyHold);
        invalidate();
        if (was != 0 && hit(e.getX(), e.getY()) == was) {
          if (was == 1) {
            callback.onTrash();
          } else if (was == 2) {
            callback.onSend();
          } else if (was == 4) {
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            callback.onTidyChip();
          } else {
            callback.onSettings();
          }
        }
        return true;
      }
      case MotionEvent.ACTION_CANCEL: {
        pressed = 0;
        removeCallbacks(tidyHold);
        invalidate();
        return true;
      }
    }
    return true; // what went down here stays here (a held chip lets go of its press before the finger does)
  }
}
