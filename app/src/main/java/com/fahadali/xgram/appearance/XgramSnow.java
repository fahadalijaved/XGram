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
import android.graphics.Color;
import android.graphics.Paint;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.ColorInt;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.Random;

/**
 * Snow in December (Appearance › Holiday look, off by default; the idea is exteraGram's): flakes falling in the chat list's app bar, behind its title
 * and buttons, and in the side menu's header. Drawn straight on the view's own canvas: small dots far away,
 * six-armed flakes with twigs near, each swaying, faded in at the top and out before the bottom edge.
 * <p>
 * From 1 to 7 January it is fireworks instead ({@link XgramFireworks}, XgramFestive.isNewYear).
 * <p>
 * One instance per view. The view is redrawn about 40 times a second, only while it is drawn at all: {@link #draw} asks
 * for the next frame itself, so a hidden view, a closed side menu or a screen in the background stops the snow, and the
 * next draw starts it again. None with Reduce motion or the phone's battery saver. Main thread only.
 */
public final class XgramSnow {
  private static final long FRAME_MS = 24L, FIREWORKS_FRAME_MS = 14L;
  /** The longest step a flake takes at once, after a pause. */
  private static final long MAX_STEP_MS = 64L;
  private static final long FADE_IN_MS = 700L, FADE_OUT_MS = 160L;
  /** One flake per this many square dp, between the two counts. */
  private static final float DP2_PER_FLAKE = 1100f;
  private static final int MIN_FLAKES = 14, MAX_FLAKES = 90;

  /** A snowflake of radius 1 as line ends (x0, y0, x1, y1...): three lines through the middle, two twigs on each of the six arms. */
  private static final float[] FLAKE = new float[(3 + 12) * 4];

  static {
    int n = 0;
    for (int i = 0; i < 3; i++) {
      final double arm = Math.PI * i / 3.0;
      FLAKE[n++] = (float) -Math.cos(arm);
      FLAKE[n++] = (float) -Math.sin(arm);
      FLAKE[n++] = (float) Math.cos(arm);
      FLAKE[n++] = (float) Math.sin(arm);
    }
    for (int i = 0; i < 6; i++) {
      final double arm = Math.PI * i / 3.0;
      final double x = Math.cos(arm) * .52, y = Math.sin(arm) * .52;
      for (int side = -1; side <= 1; side += 2) {
        FLAKE[n++] = (float) x;
        FLAKE[n++] = (float) y;
        FLAKE[n++] = (float) (x + Math.cos(arm + side * Math.PI / 3.6) * .4);
        FLAKE[n++] = (float) (y + Math.sin(arm + side * Math.PI / 3.6) * .4);
      }
    }
  }

  private static final class Flake {
    /** 0..1 of the width and the height. */
    float x, y;
    /** Radius in dp, dp per second, sway in dp, sway and turn speed in radians per second. */
    float radius, speed, sway, swaySpeed, phase, turn;
    float alpha;
    boolean star;
  }

  private final View host;
  private final Random random = new Random();
  private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final float[] lines = new float[FLAKE.length];
  private Flake[] flakes = new Flake[0];
  private XgramFireworks fireworks;
  private float shown;
  private long lastFrame;
  private boolean scheduled;
  private final Runnable nextFrame;

  public XgramSnow (View host) {
    this.host = host;
    this.nextFrame = () -> {
      scheduled = false;
      host.invalidate();
    };
    dot.setStyle(Paint.Style.FILL);
    line.setStyle(Paint.Style.STROKE);
    line.setStrokeCap(Paint.Cap.ROUND);
  }

  /** Whether snow falls (or fireworks go up) now: the switch, the date, Reduce motion and the battery saver. */
  public static boolean isFalling (Context context) {
    return XgramSettings.instance().snow() && XgramFestive.isSeason() && !Settings.instance().needReduceMotion() && !isPowerSaving(context);
  }

  private static long powerCheckedAt;
  private static boolean powerSaving;

  /** The battery saver, asked every few seconds at most (this runs on every frame). */
  private static boolean isPowerSaving (Context context) {
    final long now = SystemClock.uptimeMillis();
    if (powerCheckedAt == 0 || now - powerCheckedAt > 4000L) {
      powerCheckedAt = now;
      boolean saving = false;
      try {
        PowerManager power = (PowerManager) context.getApplicationContext().getSystemService(Context.POWER_SERVICE);
        saving = power != null && power.isPowerSaveMode();
      } catch (Throwable ignored) { }
      powerSaving = saving;
    }
    return powerSaving;
  }

  /** White on dark backgrounds; on light ones the accent color, as white can't be seen there. */
  @ColorInt
  public static int colorOn (@ColorInt int background) {
    if (androidx.core.graphics.ColorUtils.calculateLuminance(background | 0xff000000) < .4) {
      return Color.WHITE;
    }
    return XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.iconActive);
  }

  /**
   * Draws the flakes over {@code width} x {@code height} from the canvas's origin and asks the view for the next frame.
   *
   * @param show false fades the snow out (the screen is changing)
   */
  public void draw (Canvas c, int width, int height, boolean show, @ColorInt int color) {
    show = show && isFalling(host.getContext());
    if ((!show && shown <= 0f) || width <= 0 || height <= 0) {
      lastFrame = 0;
      return;
    }
    final long now = SystemClock.uptimeMillis();
    final long passed = lastFrame == 0 ? 0 : Math.max(0, now - lastFrame);
    lastFrame = now;
    shown = Math.max(0f, Math.min(1f, shown + (show ? passed / (float) FADE_IN_MS : -passed / (float) FADE_OUT_MS)));

    final float density = Screen.density();
    final float seconds = Math.min(MAX_STEP_MS, passed) / 1000f;
    if (XgramFestive.isNewYear()) {
      if (fireworks == null) {
        fireworks = new XgramFireworks();
      }
      fireworks.draw(c, width, height, density, seconds, shown, color == Color.WHITE);
      requestFrame(FIREWORKS_FRAME_MS);
      return;
    }
    ensureFlakes(width / density, height / density);

    final double time = now / 1000.0;
    // Accent-colored flakes on a light bar are a little fainter than white ones on a dark bar
    final float strength = shown * (color == Color.WHITE ? .85f : .55f);
    dot.setColor(color);
    line.setColor(color);
    for (Flake flake : flakes) {
      flake.y += flake.speed * density * seconds / height;
      if (flake.y > 1f) {
        reset(flake);
        flake.y = 0f;
      }
      final float fade = Math.min(1f, flake.y / .12f) * Math.min(1f, (1f - flake.y) / .35f);
      final int alpha = (int) (255f * strength * flake.alpha * fade);
      if (alpha <= 2) {
        continue;
      }
      final float x = flake.x * width + (float) Math.sin(time * flake.swaySpeed + flake.phase) * flake.sway * density;
      final float y = flake.y * height;
      final float radius = flake.radius * density;
      if (!flake.star) {
        dot.setAlpha(alpha);
        c.drawCircle(x, y, radius, dot);
        continue;
      }
      line.setAlpha(alpha);
      line.setStrokeWidth(Math.max(1f, radius * .15f));
      final double angle = flake.phase + time * flake.turn;
      final float cos = (float) Math.cos(angle) * radius, sin = (float) Math.sin(angle) * radius;
      for (int i = 0; i < lines.length; i += 2) {
        lines[i] = x + FLAKE[i] * cos - FLAKE[i + 1] * sin;
        lines[i + 1] = y + FLAKE[i] * sin + FLAKE[i + 1] * cos;
      }
      c.drawLines(lines, line);
    }

    requestFrame(FRAME_MS);
  }

  private void requestFrame (long delay) {
    if (!scheduled) {
      scheduled = true;
      host.postDelayed(nextFrame, delay);
    }
  }

  private void ensureFlakes (float widthDp, float heightDp) {
    final int count = Math.max(MIN_FLAKES, Math.min(MAX_FLAKES, Math.round(widthDp * heightDp / DP2_PER_FLAKE)));
    if (flakes.length == count) {
      return;
    }
    final Flake[] result = new Flake[count];
    for (int i = 0; i < count; i++) {
      if (i < flakes.length) {
        result[i] = flakes[i];
      } else {
        result[i] = new Flake();
        reset(result[i]);
        result[i].y = random.nextFloat(); // already falling when it first shows
      }
    }
    flakes = result;
  }

  /** A new flake: the nearer it is, the bigger, faster and clearer. */
  private void reset (Flake flake) {
    final float near = random.nextFloat() * random.nextFloat(); // mostly far
    flake.x = random.nextFloat();
    flake.star = near > .4f;
    flake.radius = flake.star ? 2.6f + 3.6f * near : .7f + 2.6f * near;
    flake.speed = 9f + 20f * near + 4f * random.nextFloat();
    flake.sway = 2f + 5f * random.nextFloat();
    flake.swaySpeed = .5f + .9f * random.nextFloat();
    flake.phase = (float) (random.nextFloat() * Math.PI * 2.0);
    flake.turn = (random.nextFloat() - .5f) * 1.1f;
    flake.alpha = .4f + .6f * Math.min(1f, near * 1.6f);
  }
}
