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
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.Build;
import android.os.Bundle;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import java.util.List;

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
  private static final int TRASH = 1, SEND = 2, SETTINGS = 3, TIDY = 4, STATUS = 5; // the last one only for TalkBack
  private int pressed; // one of them, or 0
  /** What the two chips say. */
  private String label = "", tidyLabel = "";
  private final Buttons buttons;
  private float buttonsAt, buttonsEnd;

  public XgramDictationView (Context context, Callback callback) {
    super(context);
    this.callback = callback;
    setKeepScreenOn(true); // the screen going dark would end it in the middle of a sentence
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
    buttons = new Buttons();
    androidx.core.view.ViewCompat.setAccessibilityDelegate(this, buttons);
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
    buttons.invalidateRoot();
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
    buttons.invalidateRoot();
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
    final boolean expressive = XgramExpressive.isEnabled();
    final float cornerRadius = Math.min(field.height() / 2f, Screen.dp(expressive ? 24f : 4f));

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
    if (pressed == TRASH) {
      fill.setColor(XgramExpressive.withAlpha(role(XgramExpressive.ON_SURFACE_VARIANT, Theme.iconColor()), XgramExpressive.STATE_PRESSED * a));
      c.drawCircle(trash.x, trash.y, Screen.dp(20f), fill);
    }
    drawIcon(c, trashIcon, trash.x, trash.y, role(XgramExpressive.ON_SURFACE_VARIANT, Theme.iconColor()), a, false, 1f);

    // The send button: big, primary, glowing. With Tidy up it is a check: the words wait in the box to be read first
    final boolean tidy = com.fahadali.xgram.XgramSettings.instance().tidySpeech();
    final float sendRadius = Screen.dp(20f) * (.85f + .15f * a) * (pressed == SEND ? .92f : 1f);
    final int primary = role(XgramExpressive.PRIMARY, Theme.getColor(org.thunderdog.challegram.theme.ColorId.circleButtonRegular));
    final boolean disabled = tidying && !callback.canStop();
    fill.setColor(disabled ? role(XgramExpressive.SURFACE_CONTAINER_HIGHEST, Theme.fillingColor()) : primary);
    fill.setAlpha((int) (255 * a));
    c.drawCircle(send.x, send.y, sendRadius, fill);
    drawIcon(c, tidying ? stopIcon : tidy ? doneIcon : sendIcon, send.x, send.y,
      disabled ? role(XgramExpressive.ON_SURFACE, Theme.textAccentColor()) : role(XgramExpressive.ON_PRIMARY, Color.WHITE), disabled ? a * .38f : a, false, .9f);

    // Above the box: settings and the language chip
    final float rowCy = field.top - callback.getRoomAboveBox() - Screen.dp(24f);
    final float chipHeight = Screen.dp(32f), chipCorner = expressive ? chipHeight / 2f : Screen.dp(4f);
    final boolean rtl = Lang.rtl();
    settings.set(rtl ? field.right - chipHeight / 2f : field.left + chipHeight / 2f, rowCy);
    final int chipFill = role(XgramExpressive.SURFACE_CONTAINER_HIGHEST, Theme.fillingColor());
    final int onChip = role(XgramExpressive.ON_SURFACE, Theme.textAccentColor());
    fill.setColor(chipFill);
    fill.setAlpha((int) (240 * a));
    c.drawRoundRect(settings.x - chipHeight / 2f, settings.y - chipHeight / 2f, settings.x + chipHeight / 2f, settings.y + chipHeight / 2f, chipCorner, chipCorner, fill);
    drawIcon(c, settingsIcon, settings.x, settings.y, onChip, a, pressed == SETTINGS, .75f);

    label = tidying && tidyIsOn ? Lang.getString(R.string.XgramTidyWorking) : recognizing ? Lang.getString(R.string.XgramDictateRecognizingShort) : hearer != null ? hearer + " · " + language : language;
    final float labelWidth = text.measureText(label);
    final float chipWidth = Screen.dp(12f + 18f + 6f + 14f) + labelWidth;
    final float chipStart = settings.x + (rtl ? -1 : 1) * (chipHeight / 2f + Screen.dp(8f));
    chip.set(rtl ? chipStart - chipWidth : chipStart, rowCy - chipHeight / 2f, rtl ? chipStart : chipStart + chipWidth, rowCy + chipHeight / 2f);
    c.drawRoundRect(chip, chipCorner, chipCorner, fill);
    final float iconCx = rtl ? chip.right - Screen.dp(12f + 9f) : chip.left + Screen.dp(12f + 9f);
    drawIcon(c, tidying && tidyIsOn ? tidyIcon : languageIcon, iconCx, rowCy, onChip, a, false, .75f);
    text.setColor(onChip);
    text.setAlpha((int) (255 * a));
    final float textX = rtl ? iconCx - Screen.dp(9f + 6f) - labelWidth : iconCx + Screen.dp(9f + 6f);
    c.drawText(label, textX, rowCy - (text.descent() + text.ascent()) / 2f, text);

    // Tidy up, on or off, next to the language, and who does it; without that, or any name, where it doesn't fit
    if (tidying) {
      tidyChip.setEmpty();
      updateButtons(chip.right);
      return;
    }
    final float tidyStart = rtl ? chip.left - Screen.dp(8f) : chip.right + Screen.dp(8f);
    final float room = rtl ? tidyStart - (send.x - Screen.dp(20f)) : send.x + Screen.dp(20f) - tidyStart;
    final float aroundLabel = Screen.dp(12f + 18f + 6f + 14f);
    tidyLabel = Lang.getString(R.string.XgramTidyChip);
    if (tidy && aroundLabel + text.measureText(tidyLabel + " · " + tidyBy) <= room) {
      tidyLabel += " · " + tidyBy;
    }
    final float tidyLabelWidth = text.measureText(tidyLabel);
    final float wholeWidth = aroundLabel + tidyLabelWidth;
    final boolean named = wholeWidth <= room;
    final float tidyWidth = named ? wholeWidth : chipHeight;
    tidyChip.set(rtl ? tidyStart - tidyWidth : tidyStart, rowCy - chipHeight / 2f, rtl ? tidyStart : tidyStart + tidyWidth, rowCy + chipHeight / 2f);
    updateButtons(rtl ? tidyChip.left : tidyChip.right);
    final int onTidy = tidy ? role(XgramExpressive.ON_PRIMARY, Color.WHITE) : onChip;
    fill.setColor(tidy ? primary : chipFill);
    fill.setAlpha((int) ((tidy ? 255 : 240) * a * (pressed == TIDY ? .8f : 1f)));
    c.drawRoundRect(tidyChip, chipCorner, chipCorner, fill);
    final float tidyIconCx = !named ? tidyChip.centerX() : rtl ? tidyChip.right - Screen.dp(12f + 9f) : tidyChip.left + Screen.dp(12f + 9f);
    drawIcon(c, tidyIcon, tidyIconCx, rowCy, onTidy, a, false, .75f);
    if (named) {
      text.setColor(onTidy);
      text.setAlpha((int) (255 * a));
      c.drawText(tidyLabel, rtl ? tidyIconCx - Screen.dp(9f + 6f) - tidyLabelWidth : tidyIconCx + Screen.dp(9f + 6f), rowCy - (text.descent() + text.ascent()) / 2f, text);
    }
  }

  /** The box grew, or a chip did: TalkBack has to look again where they are. */
  private void updateButtons (float end) {
    if (buttonsAt != send.y - settings.y || buttonsEnd != end) {
      buttonsAt = send.y - settings.y;
      buttonsEnd = end;
      post(buttons::invalidateRoot);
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
      return SEND;
    }
    if (Math.hypot(x - trash.x, y - trash.y) <= r) {
      return TRASH;
    }
    if (Math.hypot(x - settings.x, y - settings.y) <= r) {
      return SETTINGS;
    }
    if (!tidyChip.isEmpty() && x >= tidyChip.left - Screen.dp(4f) && x <= tidyChip.right + Screen.dp(4f) && Math.abs(y - tidyChip.centerY()) <= r) {
      return TIDY;
    }
    return 0;
  }

  private void press (int button) {
    switch (button) {
      case TRASH:
        callback.onTrash();
        break;
      case SEND:
        callback.onSend();
        break;
      case SETTINGS:
        callback.onSettings();
        break;
      case TIDY:
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        callback.onTidyChip();
        buttons.invalidateRoot();
        break;
    }
  }

  /** The buttons are only drawn: this is how TalkBack finds them. */
  private final class Buttons extends ExploreByTouchHelper {
    private final Rect bounds = new Rect();

    Buttons () {
      super(XgramDictationView.this);
    }

    /** Where it is, as big as it can be tapped. */
    private boolean find (int button) {
      final float r = Screen.dp(24f);
      switch (button) {
        case TRASH:
          around(trash, r);
          break;
        case SEND:
          around(send, r);
          break;
        case SETTINGS:
          around(settings, r);
          break;
        case TIDY:
        case STATUS: {
          final RectF at = button == TIDY ? tidyChip : chip;
          if (at.isEmpty()) {
            bounds.setEmpty();
            return false;
          }
          bounds.set((int) at.left, (int) (at.centerY() - r), (int) at.right, (int) (at.centerY() + r));
          break;
        }
        default:
          bounds.setEmpty();
          break;
      }
      return !bounds.isEmpty() && !field.isEmpty();
    }

    private void around (PointF center, float r) {
      bounds.set((int) (center.x - r), (int) (center.y - r), (int) (center.x + r), (int) (center.y + r));
    }

    @Override
    protected int getVirtualViewAt (float x, float y) {
      final int button = hit(x, y);
      return button != 0 && !field.isEmpty() ? button : find(STATUS) && bounds.contains((int) x, (int) y) ? STATUS : INVALID_ID;
    }

    @Override
    protected void getVisibleVirtualViews (List<Integer> ids) {
      for (int button : new int[] {SEND, TRASH, SETTINGS, STATUS, TIDY}) {
        if (find(button)) {
          ids.add(button);
        }
      }
    }

    @Override
    protected void onPopulateNodeForVirtualView (int button, @NonNull AccessibilityNodeInfoCompat node) {
      find(button);
      //noinspection deprecation
      node.setBoundsInParent(bounds);
      final boolean tidy = com.fahadali.xgram.XgramSettings.instance().tidySpeech();
      if (button == STATUS) {
        node.setClassName("android.widget.TextView");
        node.setContentDescription(label);
        return;
      }
      node.setClassName(button == TIDY ? "android.widget.ToggleButton" : "android.widget.Button");
      node.setContentDescription(button == TRASH ? Lang.getString(R.string.Discard)
        : button == SEND ? Lang.getString(tidying ? R.string.PlayStop : tidy ? R.string.Done : R.string.Send)
        : button == SETTINGS ? Lang.getString(R.string.Settings)
        : tidyLabel);
      final boolean isEnabled = button != SEND || !tidying || callback.canStop();
      node.setEnabled(isEnabled);
      if (isEnabled) {
        node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK);
      }
      if (button == TIDY) {
        node.setCheckable(true);
        node.setChecked(tidy);
        node.addAction(new AccessibilityNodeInfoCompat.AccessibilityActionCompat(AccessibilityNodeInfoCompat.ACTION_LONG_CLICK, Lang.getString(R.string.Settings)));
      }
    }

    @Override
    protected boolean onPerformActionForVirtualView (int button, int action, @Nullable Bundle arguments) {
      if (!find(button) || button == STATUS) {
        return false;
      }
      if (action == AccessibilityNodeInfoCompat.ACTION_LONG_CLICK && button == TIDY) {
        onTidyHeld();
        return true;
      }
      if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || (button == SEND && tidying && !callback.canStop())) {
        return false;
      }
      sendEventForVirtualView(button, AccessibilityEvent.TYPE_VIEW_CLICKED);
      press(button);
      return true;
    }
  }

  @Override
  protected boolean dispatchHoverEvent (MotionEvent e) {
    return buttons.dispatchHoverEvent(e) || super.dispatchHoverEvent(e);
  }

  private final Runnable tidyHold = () -> {
    if (pressed == TIDY) {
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
        if (pressed == TIDY) {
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
          press(was);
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
