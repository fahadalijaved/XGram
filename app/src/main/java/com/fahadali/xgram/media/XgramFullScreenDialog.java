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
package com.fahadali.xgram.media;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.activity.BackEventCompat;
import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import java.lang.ref.WeakReference;

/**
 * A full-screen page in a window of its own, over any screen (placing a story's photo, Messages as an image, an SVG):
 * <ul>
 *   <li>edge to edge, its content clear of the status and navigation bars and the camera cutout, in any orientation and
 *   on both screens of a foldable;</li>
 *   <li>it opens growing into place on the app's spring and closes shrinking away; the system back gesture shrinks it
 *   under the finger first. Reduce motion: fades only;</li>
 *   <li>it hides under the passcode screen, can't be captured when the app can't, and goes with the activity.</li>
 * </ul>
 */
public class XgramFullScreenDialog extends ComponentDialog implements BaseActivity.ActivityListener, BaseActivity.PasscodeListener {
  private static final float CLOSED_SCALE = .92f, BACK_SCALE = .1f, CORNER_DP = 28f;

  private final @Nullable BaseActivity activity;
  private final boolean lightBars;
  private boolean lightStatusBar;
  private @Nullable Paint topPaint;
  private final FrameLayout window; // the page, and the messages over it
  private final FrameLayout page;

  private boolean open, closing;
  private @Nullable ValueAnimator animator;
  private float factor; // 0: closed, 1: in place
  private float backProgress; // of the system back gesture
  private float closeFromFactor = 1f, closeFromAlpha = 1f;
  private float corner;
  private @Nullable Runnable afterClose;

  /** {@code lightBars}: dark icons in the status and navigation bars (a light {@code background}). */
  public XgramFullScreenDialog (@NonNull Context context, @ColorInt int background, boolean lightBars) {
    super(context, android.R.style.Theme_Translucent_NoTitleBar);
    this.activity = UI.getContext(context);
    this.lightBars = this.lightStatusBar = lightBars;
    this.window = new FrameLayout(context);
    this.page = new FrameLayout(context) {
      @Override
      protected void dispatchDraw (@NonNull Canvas c) {
        if (topPaint != null && getPaddingTop() > 0) {
          c.drawRect(0, 0, getWidth(), getPaddingTop(), topPaint);
        }
        super.dispatchDraw(c);
      }
    };
    page.setBackgroundColor(background);
    page.setClickable(true); // nothing under it is touched
    page.setAlpha(0f);
    page.setOutlineProvider(new ViewOutlineProvider() {
      @Override
      public void getOutline (View view, Outline outline) {
        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
      }
    });
    ViewCompat.setOnApplyWindowInsetsListener(page, (view, insets) -> {
      final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
      view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    getOnBackPressedDispatcher().addCallback(new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackProgressed (@NonNull BackEventCompat backEvent) {
        if (!closing && !XgramMotion.reduce()) {
          backProgress = XgramMotion.BACK_GESTURE.getInterpolation(backEvent.getProgress());
          applyMotion();
        }
      }

      @Override
      public void handleOnBackCancelled () {
        if (!closing) {
          settleBack();
        }
      }

      @Override
      public void handleOnBackPressed () {
        onBack();
      }
    });
  }

  /** The page, laid out inside the bars. */
  public void setPage (@NonNull View content) {
    page.removeAllViews();
    page.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    if (page.getParent() == null) {
      window.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      setContentView(window, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }
  }

  private static @Nullable WeakReference<XgramFullScreenDialog> shown;

  /**
   * Where a snackbar goes while such a page is on screen: over the page, in its window (in the activity's it would be
   * hidden under it). Null when there is none, or it's on its way out.
   */
  public static @Nullable FrameLayout messageParent () {
    final XgramFullScreenDialog dialog = shown != null ? shown.get() : null;
    return dialog != null && dialog.isOpen() && dialog.isShowing() && dialog.window.isAttachedToWindow() && dialog.window.getWidth() > 0 ? dialog.window : null;
  }

  /** Another color behind the status bar (an app bar's that goes on under it), with dark icons on it when {@code light}. */
  public void setTopBar (@ColorInt int color, boolean light) {
    topPaint = new Paint();
    topPaint.setColor(color);
    lightStatusBar = light;
    page.invalidate();
  }

  /** On screen (or hidden under the passcode) and not on its way out: what is loaded for it is still wanted. */
  public final boolean isOpen () {
    return open && !closing;
  }

  /** Back was pressed: closes. */
  protected void onBack () {
    close();
  }

  // Showing

  @Override
  public void show () {
    if (open) {
      super.show(); // hidden before: back again
      return;
    }
    if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
      return;
    }
    final Window w = getWindow();
    if (w != null) {
      w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
      w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      w.setWindowAnimations(0); // the page animates itself
      w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
      if ((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
        w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
      }
      applyBars(w);
    }
    try {
      super.show();
    } catch (WindowManager.BadTokenException e) {
      return; // the activity went away meanwhile
    }
    open = true;
    shown = new WeakReference<>(this);
    BaseActivity.xgramTrackDialog(activity, this);
    activity.addActivityListener(this);
    activity.addPasscodeListener(this);
    setOnKeyListener((dialog, keyCode, event) -> activity.silenceRingingByVolumeKey(event));
    page.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override
      public boolean onPreDraw () {
        page.getViewTreeObserver().removeOnPreDrawListener(this);
        launchShow(); // once it's laid out: the first frames aren't lost to it
        return true;
      }
    });
    if (activity.isPasscodeShowing()) {
      hide();
    }
  }

  @SuppressWarnings("deprecation")
  private void applyBars (@NonNull Window w) {
    WindowCompat.setDecorFitsSystemWindows(w, false);
    w.setStatusBarColor(Color.TRANSPARENT);
    w.setNavigationBarColor(Color.TRANSPARENT);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      final WindowManager.LayoutParams params = w.getAttributes();
      params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      w.setAttributes(params);
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      w.setNavigationBarContrastEnforced(false);
    }
    final WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(w, w.getDecorView());
    controller.setAppearanceLightStatusBars(lightStatusBar);
    controller.setAppearanceLightNavigationBars(lightBars);
  }

  private void launchShow () {
    if (closing || !open) {
      return;
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(factor, 1f);
    if (XgramExpressive.isEnabled()) {
      XgramMotion.applySpring(animator, XgramExpressive.SPATIAL_DEFAULT, 0f, 700L);
    } else {
      animator.setDuration(220L);
      animator.setInterpolator(new DecelerateInterpolator(1.5f));
    }
    start(animator, null);
  }

  private void settleBack () {
    final ValueAnimator animator = ValueAnimator.ofFloat(backProgress, 0f);
    animator.setDuration(XgramAppMotion.duration(XgramExpressive.SPATIAL_FAST, 180L));
    animator.setInterpolator(XgramAppMotion.interpClamped(XgramExpressive.SPATIAL_FAST, new DecelerateInterpolator()));
    animator.addUpdateListener(a -> {
      if (!closing) {
        backProgress = (float) a.getAnimatedValue();
        applyMotion();
      }
    });
    animator.start();
  }

  /** Closes the page (animated). */
  public void close () {
    close(null);
  }

  /** Closes the page (animated); {@code after} runs once it's gone. */
  public void close (@Nullable Runnable after) {
    if (after != null) {
      afterClose = after;
    }
    if (closing) {
      return;
    }
    if (!open) {
      runAfterClose();
      return;
    }
    closing = true;
    closeFromFactor = Math.max(.001f, factor);
    closeFromAlpha = page.getAlpha();
    final ValueAnimator animator = ValueAnimator.ofFloat(factor, 0f);
    animator.setDuration(XgramAppMotion.duration(XgramExpressive.EFFECTS_DEFAULT, 160L));
    animator.setInterpolator(XgramAppMotion.interpClamped(XgramExpressive.EFFECTS_DEFAULT, new DecelerateInterpolator()));
    start(animator, this::dismiss);
  }

  private void start (@NonNull ValueAnimator next, @Nullable Runnable onEnd) {
    if (animator != null) {
      animator.cancel();
    }
    animator = next;
    next.addUpdateListener(a -> {
      if (animator == a) {
        factor = (float) a.getAnimatedValue();
        applyMotion();
      }
    });
    next.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (animator == animation) {
          animator = null;
          if (onEnd != null) {
            onEnd.run();
          }
        }
      }
    });
    next.start();
  }

  private void applyMotion () {
    page.setAlpha(closing ? closeFromAlpha * XgramMotion.clamp01(factor / closeFromFactor) : XgramMotion.clamp01(factor * 2.5f));
    final float grown = XgramMotion.reduce() ? 1f : factor;
    final float scale = XgramMotion.lerp(CLOSED_SCALE, 1f, grown) * (1f - BACK_SCALE * backProgress);
    page.setScaleX(scale);
    page.setScaleY(scale);
    final float corner = (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Screen.dp(CORNER_DP) : 0f) * XgramMotion.clamp01(Math.max(1f - grown, backProgress));
    if (this.corner != corner) {
      this.corner = corner;
      page.setClipToOutline(corner > 0f);
      page.invalidateOutline();
    }
  }

  @Override
  protected void onStop () {
    super.onStop();
    if (!open) {
      return;
    }
    open = false;
    closing = true;
    if (animator != null) {
      final ValueAnimator running = animator;
      animator = null;
      running.cancel();
    }
    if (activity != null) {
      activity.removeActivityListener(this);
      activity.removePasscodeListener(this);
    }
    UI.post(this::runAfterClose);
  }

  private void runAfterClose () {
    final Runnable after = afterClose;
    afterClose = null;
    if (after != null) {
      after.run();
    }
  }

  // The activity

  @Override
  public void onPasscodeShowing (BaseActivity context, boolean isShowing) {
    if (open) {
      if (isShowing) {
        hide();
      } else {
        super.show();
      }
    }
  }

  @Override
  public void onActivityPause () { }

  @Override
  public void onActivityResume () { }

  @Override
  public void onActivityDestroy () {
    if (open) {
      afterClose = null;
      dismiss(); // its window would leak
    }
  }

  @Override
  public void onActivityPermissionResult (int code, boolean granted) { }
}
