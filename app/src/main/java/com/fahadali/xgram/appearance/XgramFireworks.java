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

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

/**
 * Fireworks: what {@link XgramSnow} draws in the first week of January. SamMobile's (Snow.kt), sized for an app bar: a
 * rocket climbs from the bottom edge with a short trail and bursts with a flash into sparks that slow down, fall and fade,
 * some of them in two colors. Fixed arrays, nothing allocated per frame. Main thread only.
 */
final class XgramFireworks {
  private static final int ROCKETS = 6, PER_BURST = 42, SPARKS = ROCKETS * PER_BURST;
  private static final float FLASH_SECONDS = .22f, TAIL_SECONDS = .13f, DRAG = 2.7f;

  /** Gold, white, pink, blue and green; deeper on a light bar, where the bright ones can't be seen. */
  private static final int[]
    ON_DARK = {0xffffd66b, 0xffffffff, 0xffff7ab6, 0xff7ad7ff, 0xff8df0a8},
    ON_LIGHT = {0xffd99a00, 0xff7c86a0, 0xffe0457b, 0xff2a7fd8, 0xff1f9a57};

  private final Random random = new Random();
  private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);

  // Rockets, and the flash each leaves; positions in px
  private final float[] rocketX = new float[ROCKETS], rocketY = new float[ROCKETS], rocketSpeed = new float[ROCKETS], burstY = new float[ROCKETS];
  private final float[] flashX = new float[ROCKETS], flashY = new float[ROCKETS], flashAge = new float[ROCKETS];
  private final int[] rocketColor = new int[ROCKETS], flashColor = new int[ROCKETS];
  private final boolean[] flying = new boolean[ROCKETS];

  private final float[] x = new float[SPARKS], y = new float[SPARKS], vx = new float[SPARKS], vy = new float[SPARKS], age = new float[SPARKS], life = new float[SPARKS];
  private final int[] color = new int[SPARKS];
  private final boolean[] lit = new boolean[SPARKS];
  private int nextSpark;
  private float untilLaunch = .2f;

  XgramFireworks () {
    dot.setStyle(Paint.Style.FILL);
    line.setStyle(Paint.Style.STROKE);
    line.setStrokeCap(Paint.Cap.ROUND);
    java.util.Arrays.fill(flashAge, FLASH_SECONDS);
  }

  /** One frame, {@code seconds} after the last, over {@code width} x {@code height} px. {@code strength}: how far it is faded in. */
  void draw (Canvas c, int width, int height, float density, float seconds, float strength, boolean onDark) {
    step(width, height, density, seconds);
    final int[] colors = onDark ? ON_DARK : ON_LIGHT;
    final float size = 1.15f * density;
    final int save = c.save();
    c.clipRect(0, 0, width, height); // the sparks fly on past the bar's edges
    for (int i = 0; i < ROCKETS; i++) {
      if (flashAge[i] < FLASH_SECONDS) {
        final float left = 1f - flashAge[i] / FLASH_SECONDS;
        paint(dot, colors[flashColor[i]], .32f * left * strength);
        c.drawCircle(flashX[i], flashY[i], 13f * density * (1.2f - left * .4f), dot);
      }
      if (flying[i]) {
        paint(line, colors[rocketColor[i]], .45f * strength);
        line.setStrokeWidth(size);
        c.drawLine(rocketX[i], rocketY[i], rocketX[i], rocketY[i] + 11f * density, line);
        paint(dot, colors[rocketColor[i]], .95f * strength);
        c.drawCircle(rocketX[i], rocketY[i], size * 1.1f, dot);
      }
    }
    for (int i = 0; i < SPARKS; i++) {
      if (!lit[i]) {
        continue;
      }
      final float t = age[i] / life[i];
      // Bright for most of its life, then gone quickly, twinkling near the end
      float alpha = t < .55f ? 1f : (1f - t) / .45f;
      if (t > .65f && (i + (int) (age[i] * 20f)) % 3 == 0) {
        alpha *= .5f;
      }
      paint(line, colors[color[i]], alpha * .6f * strength);
      line.setStrokeWidth(size * .9f);
      c.drawLine(x[i], y[i], x[i] - vx[i] * TAIL_SECONDS, y[i] - vy[i] * TAIL_SECONDS, line); // a tail, the way it moves
      paint(dot, colors[color[i]], alpha * .95f * strength);
      c.drawCircle(x[i], y[i], size * (1f - t * .4f), dot);
    }
    c.restoreToCount(save);
  }

  private static void paint (Paint paint, int color, float alpha) {
    paint.setColor(color);
    paint.setAlpha(Math.round(255f * Math.max(0f, Math.min(1f, alpha))));
  }

  private void step (int width, int height, float density, float seconds) {
    untilLaunch -= seconds;
    if (untilLaunch <= 0f) {
      launch(width, height, density);
      // A wide bar (an unfolded phone) gets them a little more often
      untilLaunch = (.45f + .7f * random.nextFloat()) * Math.max(.6f, Math.min(1.2f, 400f * density / width));
    }
    for (int i = 0; i < ROCKETS; i++) {
      if (flashAge[i] < FLASH_SECONDS) {
        flashAge[i] += seconds;
      }
      if (flying[i]) {
        rocketY[i] -= rocketSpeed[i] * seconds;
        if (rocketY[i] <= burstY[i]) {
          flying[i] = false;
          burst(i, height, density);
        }
      }
    }
    final float drag = (float) Math.exp(-DRAG * seconds), gravity = 26f * density * seconds;
    for (int i = 0; i < SPARKS; i++) {
      if (lit[i]) {
        vx[i] *= drag;
        vy[i] = vy[i] * drag + gravity;
        x[i] += vx[i] * seconds;
        y[i] += vy[i] * seconds;
        age[i] += seconds;
        lit[i] = age[i] < life[i];
      }
    }
  }

  private void launch (int width, int height, float density) {
    for (int i = 0; i < ROCKETS; i++) {
      if (!flying[i]) {
        rocketX[i] = width * (.08f + .84f * random.nextFloat());
        rocketY[i] = height + 3f * density;
        burstY[i] = height * (.22f + .34f * random.nextFloat());
        rocketSpeed[i] = (rocketY[i] - burstY[i]) / (.55f + .3f * random.nextFloat());
        rocketColor[i] = random.nextInt(ON_DARK.length);
        flying[i] = true;
        return;
      }
    }
  }

  private void burst (int rocket, int height, float density) {
    // As wide as the bar is high, more or less; a spark goes speed / DRAG before it stops
    final float reach = Math.max(22f * density, Math.min(62f * density, height * .4f)) * (.75f + .5f * random.nextFloat());
    final boolean twoColors = random.nextInt(3) == 0;
    flashX[rocket] = rocketX[rocket];
    flashY[rocket] = rocketY[rocket];
    flashAge[rocket] = 0f;
    flashColor[rocket] = rocketColor[rocket];
    for (int k = 0; k < PER_BURST; k++) {
      final int i = nextSpark;
      nextSpark = (nextSpark + 1) % SPARKS;
      final double angle = 2.0 * Math.PI * k / PER_BURST + random.nextFloat() * .15;
      // Between slow and fast, so a burst fills out like a ball instead of a thin ring
      final float speed = reach * DRAG * (.2f + .8f * (float) Math.sqrt(random.nextFloat()));
      x[i] = rocketX[rocket];
      y[i] = rocketY[rocket];
      vx[i] = (float) Math.cos(angle) * speed;
      vy[i] = (float) Math.sin(angle) * speed;
      age[i] = 0f;
      life[i] = 1.1f + .7f * random.nextFloat();
      color[i] = twoColors && k % 2 == 1 ? (rocketColor[rocket] + 1) % ON_DARK.length : rocketColor[rocket];
      lit[i] = true;
    }
  }
}
