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
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramIconPack;
import com.fahadali.xgram.appearance.XgramMotion;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;

/**
 * Quick results while typing: the chip above the message box with the answer to what is typed (a sum, a unit or
 * currency conversion, the time in a city). A tap puts the answer in the message box; the cross or a long press hides it until
 * the text changes to another query.
 * <p>
 * Expressive design: a Material 3 suggestion chip in secondaryContainer (labelLarge onSecondaryContainer, an 18dp
 * leading icon, 8dp corners that spring rounder on press, level 2 elevation over the messages). Classic: a rounded
 * filling-colored bubble with a hairline outline, as Telegram X's floating chat buttons.
 */
public final class XgramQuickResultView extends LinearLayout {
  public interface Callback {
    void onUseQuickResult (@NonNull XgramQuickResults.Result result);
    void onDismissQuickResult (@NonNull XgramQuickResults.Result result);
  }

  public static int height () {
    return Screen.dp(XgramExpressive.isEnabled() ? 40f : 36f);
  }

  /** What stays free at the chip's end: the chat's round buttons there (scroll down, mentions). */
  private static final float END_ROOM_DP = 60f;
  /** How long an answer stays while what is typed isn't a query for a moment ("=12*" on the way to "=12*7"). */
  private static final long LINGER_MS = 350L;

  private final boolean expressive;
  private final ImageView icon, close;
  private final TextView label;
  private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG), strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF();

  private @Nullable XgramQuickResults.Result result;
  private @Nullable Callback callback;
  private boolean shown;
  private int lastTextColor, lastIconColor;

  public XgramQuickResultView (Context context) {
    super(context);
    this.expressive = XgramExpressive.isEnabled();
    setId(R.id.xgram_quickResultChip);
    setOrientation(HORIZONTAL);
    setGravity(Gravity.CENTER_VERTICAL);
    setWillNotDraw(expressive); // classic draws its own bubble
    setVisibility(View.GONE);
    setAlpha(0f);

    final boolean rtl = Lang.rtl();

    icon = new ImageView(context);
    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
    LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Screen.dp(18f), Screen.dp(18f));
    if (rtl) {
      iconParams.rightMargin = Screen.dp(expressive ? 8f : 10f);
      iconParams.leftMargin = Screen.dp(8f);
    } else {
      iconParams.leftMargin = Screen.dp(expressive ? 8f : 10f);
      iconParams.rightMargin = Screen.dp(8f);
    }
    icon.setLayoutParams(iconParams);

    label = Views.newTextView(context, 15f, Theme.getColor(ColorId.text), Gravity.CENTER_VERTICAL, 0);
    label.setSingleLine(true);
    label.setEllipsize(TextUtils.TruncateAt.END);
    label.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, 1f)); // a long answer gives way to the cross
    if (expressive) {
      XgramExpressive.applyText(label, XgramExpressive.TS_LABEL_L, false);
    }

    close = new ImageView(context);
    close.setScaleType(ImageView.ScaleType.CENTER);
    close.setImageResource(XgramIconPack.map(R.drawable.baseline_close_18));
    close.setContentDescription(Lang.getString(R.string.XgramQuickResultsHide));
    close.setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT));
    close.setPadding(rtl ? 0 : Screen.dp(10f), 0, rtl ? Screen.dp(10f) : 0, 0); // 48dp to touch, the cross near the chip's end
    Views.setClickable(close);
    close.setOnClickListener(v -> dismiss());

    if (rtl) {
      addView(close);
      addView(label);
      addView(icon);
    } else {
      addView(icon);
      addView(label);
      addView(close);
    }

    setContentDescription(Lang.getString(R.string.XgramQuickResultsUse));
    Views.setClickable(this);
    setOnClickListener(v -> {
      if (result != null && callback != null && shown) {
        callback.onUseQuickResult(result);
      }
    });
    setOnLongClickListener(v -> {
      dismiss();
      return true;
    });

    if (expressive) {
      XgramExpressive.MorphDrawable morph = XgramExpressive.attachPressMorph(this, XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER), XgramExpressive.CORNER_S, XgramExpressive.CORNER_L);
      morph.setColorRole(XgramExpressive.SECONDARY_CONTAINER); // follows theme switches
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        setElevation(Screen.dp(XgramExpressive.ELEVATION_2));
      }
    } else {
      fillPaint.setStyle(Paint.Style.FILL);
      strokePaint.setStyle(Paint.Style.STROKE);
      strokePaint.setStrokeWidth(Math.max(1, Screen.dp(.5f)));
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        setElevation(Screen.dp(1f));
        setOutlineProvider(new android.view.ViewOutlineProvider() {
          @Override
          public void getOutline (View view, android.graphics.Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
          }
        });
      }
    }
    applyColors();
  }

  public void setCallback (@Nullable Callback callback) {
    this.callback = callback;
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) { // not EXACTLY: the chat's RelativeLayout measures again with the width this gave, and the room went off it twice (long answers were cut)
      // In the chat's own width (a pane of an unfolded phone, any orientation), clear of the buttons at its end
      final int size = MeasureSpec.getSize(widthMeasureSpec);
      widthMeasureSpec = MeasureSpec.makeMeasureSpec(Math.max(Math.min(size, Screen.dp(160f)), size - Screen.dp(END_ROOM_DP)), MeasureSpec.AT_MOST);
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
  }

  @Override
  protected void onSizeChanged (int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    // It grows from the message box's corner under it (set as it was shown, before it had a size, it grew from the top)
    setPivotX(0); // on the left in every language (the chat's buttons are on the right)
    setPivotY(h);
  }

  @Nullable
  public XgramQuickResults.Result getResult () {
    return result;
  }

  private final Runnable hideRunnable = () -> setShown(false, true);

  /**
   * Shows {@code result}, or hides the chip for null. {@code linger}: the text may be a query again with the next key,
   * so the chip waits a moment before it goes instead of coming and going with every key.
   */
  public void setResult (@Nullable XgramQuickResults.Result result, boolean animated, boolean linger) {
    removeCallbacks(hideRunnable);
    if (result == null && linger && animated && shown) {
      postDelayed(hideRunnable, LINGER_MS);
      return;
    }
    if (result != null) {
      boolean changed = this.result == null || !this.result.display.equals(result.display) || this.result.kind != result.kind;
      this.result = result;
      if (changed) {
        icon.setImageResource(XgramIconPack.map(iconFor(result.kind)));
        label.setText(result.display);
        setContentDescription(result.kind == XgramQuickResults.KIND_SAID ? result.display : Lang.getString(R.string.XgramQuickResultsUse));
      }
      setShown(true, animated);
    } else {
      setShown(false, animated);
    }
  }

  private static int iconFor (int kind) {
    switch (kind) {
      case XgramQuickResults.KIND_UNIT: return R.drawable.baseline_swap_horiz_18;
      case XgramQuickResults.KIND_TIME: return R.drawable.baseline_schedule_24;
      case XgramQuickResults.KIND_URDU: return R.drawable.baseline_translate_24;
      case XgramQuickResults.KIND_CURRENCY: return R.drawable.baseline_payments_24;
      case XgramQuickResults.KIND_SAID: return R.drawable.baseline_undo_24;
      default: return R.drawable.templarian_baseline_calculator_18;
    }
  }

  private void dismiss () {
    XgramQuickResults.Result result = this.result;
    if (result != null && callback != null && shown) {
      callback.onDismissQuickResult(result);
    }
  }

  private void setShown (boolean shown, boolean animated) {
    if (this.shown == shown) {
      return;
    }
    this.shown = shown;
    animate().cancel();
    if (shown) {
      if (getVisibility() != View.VISIBLE) {
        setAlpha(0f);
        setScale(CLOSED_SCALE);
        setVisibility(View.VISIBLE);
      } // else it's on its way out: it comes back from where it is
      if (animated) {
        final boolean still = XgramMotion.reduce();
        if (still) {
          setScale(1f);
        }
        animate().alpha(1f).setDuration(expressive ? XgramAppMotion.springDuration(XgramExpressive.EFFECTS_DEFAULT) : 150L)
          .setInterpolator(new DecelerateInterpolator()).start();
        animateScale(1f, !still);
      } else {
        cancelScale();
        setAlpha(1f);
        setScale(1f);
      }
    } else if (animated && getVisibility() == View.VISIBLE) {
      animate().alpha(0f).setDuration(120L).setInterpolator(new DecelerateInterpolator()).withEndAction(() -> {
        if (!this.shown) {
          setVisibility(View.GONE);
          this.result = null;
        }
      }).start();
      animateScale(CLOSED_SCALE, !XgramMotion.reduce());
    } else {
      cancelScale();
      setAlpha(0f);
      setVisibility(View.GONE);
      this.result = null;
    }
  }

  private static final float CLOSED_SCALE = .85f;
  private @Nullable ValueAnimator scaleAnimator;

  private void setScale (float scale) {
    setScaleX(scale);
    setScaleY(scale);
  }

  private void cancelScale () {
    if (scaleAnimator != null) {
      scaleAnimator.cancel();
      scaleAnimator = null;
    }
  }

  private void animateScale (float to, boolean move) {
    cancelScale();
    if (!move) {
      return;
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(getScaleX(), to);
    if (to == 1f) {
      animator.setDuration(XgramAppMotion.duration(XgramExpressive.SPATIAL_FAST, 150L));
      animator.setInterpolator(XgramAppMotion.interp(XgramExpressive.SPATIAL_FAST, new DecelerateInterpolator()));
    } else {
      animator.setDuration(120L);
      animator.setInterpolator(new DecelerateInterpolator());
    }
    animator.addUpdateListener(a -> setScale((float) a.getAnimatedValue()));
    scaleAnimator = animator;
    animator.start();
  }

  /** Text and icon colors for the current theme (checked on every draw, changed only when the theme did). */
  private void applyColors () {
    final int textColor = expressive ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.text);
    final int iconColor = expressive ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.textNeutral);
    if (textColor != lastTextColor) {
      lastTextColor = textColor;
      label.setTextColor(textColor);
    }
    if (iconColor != lastIconColor) {
      lastIconColor = iconColor;
      icon.setColorFilter(iconColor);
      close.setColorFilter(expressive ? iconColor : Theme.iconColor());
    }
  }

  @Override
  protected void dispatchDraw (Canvas c) {
    applyColors();
    super.dispatchDraw(c);
  }

  @Override
  protected void onDraw (Canvas c) {
    if (!expressive) {
      final float radius = getHeight() / 2f;
      final float inset = strokePaint.getStrokeWidth() / 2f;
      rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
      fillPaint.setColor(Theme.fillingColor());
      c.drawRoundRect(rect, radius, radius, fillPaint);
      strokePaint.setColor(Theme.separatorColor());
      c.drawRoundRect(rect, radius, radius, strokePaint);
      if (isPressed()) {
        fillPaint.setColor(Theme.getColor(ColorId.fillingPressed));
        c.drawRoundRect(rect, radius, radius, fillPaint);
      }
    }
    super.onDraw(c);
  }

  @Override
  protected void drawableStateChanged () {
    super.drawableStateChanged();
    if (!expressive) {
      invalidate(); // the pressed fill
    }
  }
}
