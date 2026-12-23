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
package com.fahadali.xgram.layout;

/**
 * XGram: how two fingers take a grid of photos from one number of columns to the next ({@link XgramGridPinch} and XDrive's
 * grid), as in official Telegram: a <b>step</b>. While a step is under way both grids are drawn, the old one below and the
 * new one fading in over it ({@link XgramGridPlan}). The fingers move it, and a whole step takes them nearly twice as far
 * apart (or together): one pinch is one step, not a run through every size. Nothing plays by itself until they let go,
 * then the step goes on to its end, or back when it had hardly begun.
 *
 * <p>No Android classes here: the numbers of a step can be drawn and looked at on a computer.
 */
public final class XgramGridZoom {
  public interface Grid {
    /** A step begins: to {@code more} columns (smaller tiles) or to fewer. Returns how many, or 0 when there is no such grid. */
    int onStepStarted (boolean more);

    /** The fingers brought the step to its end: the new grid is the grid. */
    void onStepFinished ();

    /** The fingers went back to where the step began, and further: the old grid is the grid again. */
    void onStepReverted ();
  }

  /**
   * After a step the next one the same way goes on at once, with what the fingers moved past the end of the last. The other
   * way they move this much first (a part of their distance), so fingers that aren't still don't flip the grid.
   */
  private static final float TURN = .03f;
  /** This far back past its beginning a step is given up. */
  private static final float BACK = .2f;
  /** The part of the zoom the tiles follow where there is no other grid. */
  private static final float END_FOLLOW = .12f;
  /** How much further apart the fingers go for a whole step, as a logarithm: 1.8 times, as in official Telegram. */
  private static final float STEP = (float) Math.log(1.8);
  /** From here on a step goes on to its end when the fingers let go. */
  public static final float GOES_ON = .3f;
  /** How far ahead (seconds) the speed of the fingers counts when they let go. */
  private static final float AHEAD = .12f;

  private final Grid grid;

  private boolean stepping;
  private float ratio = STEP; // of the step: to fewer columns the fingers go apart, to more together (below 0)
  private float progress, live = 1f;

  private float base, baseProgress;
  private int lastWay; // of the last step of this pinch: 1 to more columns, -1 to fewer, 0 none yet
  private float velocity, lastProgress;
  private long lastTime;

  public XgramGridZoom (Grid grid) {
    this.grid = grid;
  }

  /** Both grids are drawn, {@link #progress} of the way to the new one. */
  public boolean isStepping () {
    return stepping;
  }

  /** 0: the old grid, 1: the new one. */
  public float progress () {
    return progress;
  }

  public void setProgress (float progress) {
    this.progress = clamp(progress); // a spring goes a little past its end
  }

  /** The zoom of the grid at its smallest or biggest tiles, where the fingers find no other. 1 otherwise. */
  public float live () {
    return live;
  }

  public void setLive (float live) {
    this.live = live;
  }

  /** Two fingers {@code span} apart take the grid where it is. */
  public void take (float span) {
    lastWay = 0;
    hold(span);
  }

  private void hold (float span) {
    base = live != 1f ? span / (float) Math.exp(Math.log(live) / END_FOLLOW) : span;
    baseProgress = lastProgress = progress;
    velocity = 0f;
    lastTime = 0L;
  }

  /** The fingers moved. {@code ready}: the grid of the last call to {@link Grid} is laid out. */
  public void move (float span, long time, boolean ready, int oldColumns) {
    if (stepping) {
      final float now = baseProgress + (float) Math.log(span / base) / ratio;
      if (lastTime != 0L && time > lastTime) {
        velocity += ((now - lastProgress) * 1000f / (time - lastTime) - velocity) * .5f;
      }
      lastProgress = now;
      lastTime = time;
      if (ready && now >= 1f) {
        base *= (float) Math.exp(ratio * (1f - baseProgress)); // where the step ended: the rest belongs to the next one
        lastWay = ratio < 0f ? 1 : -1;
        final float speed = velocity;
        finish();
        grid.onStepFinished();
        velocity = speed;
      } else if (ready && now <= -BACK) {
        lastWay = ratio < 0f ? -1 : 1;
        finish();
        grid.onStepReverted();
        base = span;
      } else {
        progress = clamp(now);
      }
      return;
    }
    if (!ready) {
      return;
    }
    final float zoom = (float) Math.log(span / base);
    final boolean more = zoom < 0f, turned = lastWay == (more ? -1 : 1);
    final float rest = turned ? TURN : 0f;
    if (Math.abs(zoom) <= rest) {
      live = 1f;
      return;
    }
    final int columns = grid.onStepStarted(more);
    if (columns > 0 && columns != oldColumns) {
      stepping = true;
      ratio = more ? -STEP : STEP;
      live = 1f;
      progress = 0f;
      if (lastWay == 0 || turned) {
        hold(span); // from here on
      } else {
        baseProgress = lastProgress = 0f;
        lastTime = 0L;
        progress = clamp(zoom / ratio); // on from the end of the last step
      }
    } else {
      live = (float) Math.exp((zoom + (more ? rest : -rest)) * END_FOLLOW);
    }
  }

  /** The fingers let go in the middle of a step: true when it goes on to the new grid, false when back to the old one. */
  public boolean goesOn () {
    return progress + velocity * AHEAD > GOES_ON;
  }

  /** How fast the step went when the fingers let go (steps a second). */
  public float velocity () {
    return Math.max(-8f, Math.min(8f, velocity));
  }

  /** The step is over, whichever grid stays. */
  public void finish () {
    stepping = false;
    progress = velocity = 0f;
  }

  // What is drawn

  public static float mix (float from, float to, float progress) {
    return from + (to - from) * progress;
  }

  /** How much of the new grid shows over the old one. */
  public static float newAlpha (float progress) {
    return smooth((progress - .1f) / .8f);
  }

  /**
   * How much of the old grid shows below it: all, until the new one nearly covers it. So a photo turns into another
   * without the background coming through. Only what the new grid doesn't cover (the end of a month) is seen to fade.
   */
  public static float oldAlpha (float progress) {
    return 1f - smooth((progress - .8f) / .2f);
  }

  private static float smooth (float x) {
    final float t = clamp(x);
    return t * t * (3f - 2f * t);
  }

  private static float clamp (float x) {
    return Math.max(0f, Math.min(1f, x));
  }
}
