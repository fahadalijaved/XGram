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

import android.view.View;
import android.view.animation.Interpolator;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.component.attach.CustomItemAnimator;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

/**
 * App-wide Material 3 Expressive motion outside settings: cached spring interpolators for BoolAnimator /
 * FactorAnimator sites, a drop-in BounceAnimator on springs, spring item animators for lists, the icon button press
 * morph and dialog window motion.
 * Everything returns Telegram X's own values with Expressive design off.
 */
public final class XgramAppMotion {
  private XgramAppMotion () { }

  // Cached spring interpolators (by the token after the Reduce motion mapping), so a site that picks a curve per
  // animation allocates nothing.

  private static final int TOKEN_COUNT = 9;
  private static final Interpolator[] SPRINGS = new Interpolator[TOKEN_COUNT];
  private static final Interpolator[] CLAMPED = new Interpolator[TOKEN_COUNT];
  private static final long[] DURATIONS = new long[TOKEN_COUNT];

  /** The spring of {@code token} as an interpolator (overshooting springs go above 1). Pair with {@link #springDuration}. */
  public static Interpolator spring (int token) {
    int t = XgramMotion.token(token);
    Interpolator i = SPRINGS[t];
    if (i == null) {
      // Built over the settle time itself, not XgramMotion.duration (0 while animations are off), so a curve cached
      // with animations off does not stay a 1 ms jump after they are back on
      i = XgramMotion.interpolator(XgramExpressive.stiffness(t), XgramExpressive.damping(t), 0f, springDuration(t));
      SPRINGS[t] = i;
    }
    return i;
  }

  /** {@link #spring} clamped to [0, 1], for alpha, colors and anything that feeds layout. */
  public static Interpolator springClamped (int token) {
    int t = XgramMotion.token(token);
    Interpolator i = CLAMPED[t];
    if (i == null) {
      final Interpolator s = spring(t);
      i = f -> XgramMotion.clamp01(s.getInterpolation(f));
      CLAMPED[t] = i;
    }
    return i;
  }

  /**
   * Milliseconds until the spring of {@code token} settles. Never 0: the animators scale it by the system animator
   * duration themselves (as they do Telegram X's fixed durations), and a 0 here would leave a ListAnimator built
   * while animations are off without an animator for good.
   */
  public static long springDuration (int token) {
    int t = XgramMotion.token(token);
    long d = DURATIONS[t];
    if (d == 0) {
      d = Math.max(1L, (long) Math.ceil(XgramMotion.settleSeconds(XgramExpressive.stiffness(t), XgramExpressive.damping(t), 0f, XgramMotion.SETTLE_EPS) * 1000f));
      DURATIONS[t] = d;
    }
    return d;
  }

  public static Interpolator interp (int token, Interpolator tgxFallback) {
    return XgramExpressive.isEnabled() ? spring(token) : tgxFallback;
  }

  public static Interpolator interpClamped (int token, Interpolator tgxFallback) {
    return XgramExpressive.isEnabled() ? springClamped(token) : tgxFallback;
  }

  public static long duration (int token, long tgxFallback) {
    return XgramExpressive.isEnabled() ? springDuration(token) : tgxFallback;
  }

  private static final Interpolator[] ARRIVING = new Interpolator[TOKEN_COUNT];
  private static final long[] ARRIVALS = new long[TOKEN_COUNT];

  /**
   * {@link #interpClamped} up to where the spring first gets to its target. Clamped, nothing moves from then on: its
   * settling (374 against 216 ms on SPATIAL_DEFAULT) only holds up what waits for the end, as the keyboard and touches.
   * Pair with {@link #arriveDuration}.
   */
  public static Interpolator interpArrive (int token, Interpolator tgxFallback) {
    if (!XgramExpressive.isEnabled()) {
      return tgxFallback;
    }
    final int t = XgramMotion.token(token);
    Interpolator i = ARRIVING[t];
    if (i == null) {
      // Clamped: the first 4 ms step at the target can already be past it (SPATIAL_FAST: 1.006 at 99 of its 100 ms),
      // which a screen running slightly above 60 or 120 Hz lands on; the play / pause icon threw on it
      final Interpolator s = XgramMotion.interpolator(XgramExpressive.stiffness(t), XgramExpressive.damping(t), 0f, arriveDuration(t, 0));
      i = f -> XgramMotion.clamp01(s.getInterpolation(f));
      ARRIVING[t] = i;
    }
    return i;
  }

  /** Milliseconds until the spring of {@code token} first gets to its target (never 0, as {@link #springDuration}). */
  public static long arriveDuration (int token, long tgxFallback) {
    if (!XgramExpressive.isEnabled()) {
      return tgxFallback;
    }
    final int t = XgramMotion.token(token);
    long d = ARRIVALS[t];
    if (d == 0) {
      final float k = XgramExpressive.stiffness(t), z = XgramExpressive.damping(t);
      final long settled = springDuration(t);
      d = 4;
      while (d < settled && XgramMotion.springValue(k, z, 0f, d / 1000f) < .999f) {
        d += 4;
      }
      ARRIVALS[t] = d = Math.min(d, settled);
    }
    return d;
  }

  /**
   * Puts {@code animator} on {@code token} (clamped or not) before an animateTo; nothing with Expressive design off.
   * Clamped, it is over when the spring first gets there ({@link #interpArrive}): what waits for its end (a window over
   * the screen that takes the touches, the next step) waited for a settling that showed nothing.
   */
  public static void use (@Nullable FactorAnimator animator, int token, boolean clamped) {
    if (animator == null || !XgramExpressive.isEnabled()) {
      return;
    }
    animator.setInterpolator(clamped ? interpArrive(token, null) : spring(token));
    animator.setDuration(clamped ? arriveDuration(token, 0) : springDuration(token));
  }

  /** {@link #use(FactorAnimator, int, boolean)} for a BoolAnimator. */
  public static void use (@Nullable BoolAnimator animator, int token, boolean clamped) {
    if (animator == null || !XgramExpressive.isEnabled()) {
      return;
    }
    animator.setInterpolator(clamped ? interpArrive(token, null) : spring(token));
    animator.setDuration(clamped ? arriveDuration(token, 0) : springDuration(token));
  }

  /**
   * A shown / hidden flag that pops in: vkryl's BounceAnimator (OVERSHOOT 210 ms in, DECELERATE 100 ms out) with
   * Expressive design off; SPATIAL_FAST in (about 9.5% overshoot) and EFFECTS_FAST out with it on.
   * Draw the scale from the raw {@link #getFloatValue()}, and clamp it for alpha and widths.
   */
  public static final class Bounce {
    private final BoolAnimator animator;

    public Bounce (FactorAnimator.Target target) {
      this(0, target);
    }

    public Bounce (int id, FactorAnimator.Target target) {
      this.animator = new BoolAnimator(id, target, AnimatorUtils.OVERSHOOT_INTERPOLATOR, 210L);
    }

    public void setValue (boolean value, boolean animated) {
      if (animated) {
        if (XgramExpressive.isEnabled()) {
          int token = value ? XgramExpressive.SPATIAL_FAST : XgramExpressive.EFFECTS_FAST;
          animator.setInterpolator(value ? spring(token) : springClamped(token));
          animator.setDuration(springDuration(token));
        } else if (value && animator.getFloatValue() == 0f) {
          animator.setInterpolator(AnimatorUtils.OVERSHOOT_INTERPOLATOR);
          animator.setDuration(210L);
        } else {
          animator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
          animator.setDuration(100L);
        }
      }
      animator.setValue(value, animated);
    }

    public float getFloatValue () {
      return animator.getFloatValue();
    }

    public boolean getValue () {
      return animator.getValue();
    }
  }

  // Lists

  /**
   * A spring item animator (XgramMotion.ItemSprings: removals fade, moves and the closing gap spring, additions fade
   * and scale in) whose plain changes redraw in place. Null with Expressive design off, as Telegram X runs these lists.
   */
  @Nullable
  public static RecyclerView.ItemAnimator listAnimator () {
    if (!XgramExpressive.isEnabled()) {
      return null;
    }
    CustomItemAnimator animator = new CustomItemAnimator(AnimatorUtils.DECELERATE_INTERPOLATOR, 180L);
    animator.setSupportsChangeAnimations(false);
    return animator;
  }

  // Icon buttons

  /**
   * The M3 standard icon button press morph (a 40dp state layer whose full corners spring to 8dp on press) as the
   * background of {@code v}, in onSurfaceVariant. The color is checked on every press, so theme switches need no
   * listener. Nothing with Expressive design off.
   */
  public static void iconButton (@Nullable View v) {
    iconButton(v, XgramExpressive.ON_SURFACE_VARIANT);
  }

  /** {@link #iconButton(View)} whose state layer is in the colour role {@code contentRole} (the icon's colour). */
  public static void iconButton (@Nullable View v, int contentRole) {
    if (v == null || !XgramExpressive.isEnabled()) {
      return;
    }
    v.setBackground(ThemedRipple.ofRole(contentRole, null,
      new XgramExpressiveC.PressMorphMask(XgramExpressiveC.ICON_BUTTON_BOX, XgramExpressive.CORNER_FULL, XgramExpressive.CORNER_S)));
  }

  /**
   * {@link #iconButton(View)} for something that is on or off (M3E icon toggle button): while it is on, a 40dp
   * secondaryContainer square with 12dp corners lies behind the icon. {@link #setToggled} says which.
   */
  public static void toggleIconButton (@Nullable View v) {
    if (v == null || !XgramExpressive.isEnabled()) {
      return;
    }
    final ToggleContainer container = new ToggleContainer();
    v.setBackground(ThemedRipple.ofRole(XgramExpressive.ON_SURFACE_VARIANT, container,
      new XgramExpressiveC.PressMorphMask(XgramExpressiveC.ICON_BUTTON_BOX, XgramExpressive.CORNER_M, XgramExpressive.CORNER_S)));
    v.setTag(org.thunderdog.challegram.R.id.xgram_toggle_container, container);
  }

  /** {@code on}: 0 to 1; {@code animated}: on a spring, else at once (the caller animates it itself). */
  public static void setToggled (@Nullable View v, float on, boolean animated) {
    final Object container = v != null ? v.getTag(org.thunderdog.challegram.R.id.xgram_toggle_container) : null;
    if (container instanceof ToggleContainer) {
      ((ToggleContainer) container).set(on, animated && v.isAttachedToWindow());
    }
  }

  private static final class ToggleContainer extends android.graphics.drawable.Drawable {
    private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.RectF rect = new android.graphics.RectF();
    private final XgramExpressive.Spring spring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, 0f, (s, value) -> invalidateSelf()).setThreshold(.005f);

    void set (float on, boolean animated) {
      if (animated) {
        spring.animateTo(on);
      } else {
        spring.setValue(on);
      }
      invalidateSelf();
    }

    @Override
    public void draw (@androidx.annotation.NonNull android.graphics.Canvas c) {
      final float on = Math.max(0f, spring.getValue());
      if (on <= 0f) {
        return;
      }
      final android.graphics.Rect b = getBounds();
      final float half = org.thunderdog.challegram.tool.Screen.dpf(XgramExpressiveC.ICON_BUTTON_BOX) / 2f * (.7f + .3f * on);
      rect.set(b.exactCenterX() - half, b.exactCenterY() - half, b.exactCenterX() + half, b.exactCenterY() + half);
      paint.setColor(XgramExpressive.withAlpha(XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER), Math.min(1f, on)));
      final float corner = org.thunderdog.challegram.tool.Screen.dpf(XgramExpressive.CORNER_M);
      c.drawRoundRect(rect, corner, corner, paint);
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable android.graphics.ColorFilter colorFilter) { }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return android.graphics.PixelFormat.TRANSLUCENT;
    }
  }

  /** {@link #iconButton(View)} that stays a circle under the finger, for a button inside a bar with round ends (the message box). */
  public static void roundIconButton (@Nullable View v) {
    if (v == null || !XgramExpressive.isEnabled()) {
      return;
    }
    v.setBackground(ThemedRipple.ofRole(XgramExpressive.ON_SURFACE_VARIANT, null,
      new XgramExpressiveC.PressMorphMask(XgramExpressiveC.ICON_BUTTON_BOX, XgramExpressive.CORNER_FULL, XgramExpressive.CORNER_FULL)));
  }

  /**
   * A RippleDrawable whose state layer (the content colour at the pressed state-layer opacity) follows the theme: the
   * colour is read again on every state change, so day / night, wallpaper and dynamic colour switches need no listener
   * (a plain RippleDrawable keeps the colour of the theme it was built in: after a switch to dark its press showed the
   * light scheme's colour). The content colour is an M3 role ({@link #ofRole}) or a Telegram X colour id
   * ({@link #ofColorId}, e.g. a text button's own text colour).
   */
  public static final class ThemedRipple extends android.graphics.drawable.RippleDrawable {
    private final int role, colorId;
    private int color;
    /** False while RippleDrawable's constructor runs (the fields above are not set yet). */
    private final boolean ready;

    private ThemedRipple (int role, int colorId, int color, @Nullable android.graphics.drawable.Drawable content, @Nullable android.graphics.drawable.Drawable mask) {
      super(android.content.res.ColorStateList.valueOf(XgramExpressiveC.stateLayerColor(color)), content, mask);
      this.role = role;
      this.colorId = colorId;
      this.color = color;
      this.ready = true;
    }

    /** The state layer in the M3 colour role {@code role}. */
    public static ThemedRipple ofRole (int role, @Nullable android.graphics.drawable.Drawable content, @Nullable android.graphics.drawable.Drawable mask) {
      return new ThemedRipple(role, 0, XgramExpressive.color(role), content, mask);
    }

    /** The state layer in the Telegram X colour {@code colorId} (it follows Theme.getColor). */
    public static ThemedRipple ofColorId (int colorId, @Nullable android.graphics.drawable.Drawable content, @Nullable android.graphics.drawable.Drawable mask) {
      return new ThemedRipple(-1, colorId, org.thunderdog.challegram.theme.Theme.getColor(colorId), content, mask);
    }

    private int currentColor () {
      return role >= 0 ? XgramExpressive.color(role) : org.thunderdog.challegram.theme.Theme.getColor(colorId);
    }

    @Override
    protected boolean onStateChange (@androidx.annotation.NonNull int[] stateSet) {
      if (ready) {
        int now = currentColor();
        if (now != color) {
          color = now;
          setColor(android.content.res.ColorStateList.valueOf(XgramExpressiveC.stateLayerColor(now)));
        }
      }
      return super.onStateChange(stateSet);
    }
  }

  // Dialogs

  /**
   * M3 dialog window motion: scale .85 to 1 with a quick fade on emphasized decelerate (350 ms) in, fade and scale
   * to .95 on emphasized accelerate (150 ms) out. Window animations cannot use springs. Reduce motion: fades only.
   */
  public static void dialogWindow (@Nullable android.app.Dialog dialog) {
    if (dialog == null || !XgramExpressive.isEnabled()) {
      return;
    }
    android.view.Window window = dialog.getWindow();
    if (window != null) {
      window.setWindowAnimations(XgramMotion.reduce() ? org.thunderdog.challegram.R.style.XgramDialogFade : org.thunderdog.challegram.R.style.XgramDialogAnim);
    }
  }
}
