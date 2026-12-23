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
 * XGram: how two fingers zoom a grid of photos from one number of columns to the next ({@link XgramGridPinch} and XDrive's
 * grid), as in Google Photos and Apple's Photos: a <b>step</b>. While a step is under way both grids are drawn, the old one
 * below and the new one fading in over it, zoomed so their tiles are the same size and lie on each other all the way.
 * The fingers move the step, tile for tile: a photo gets as much bigger as the fingers go apart. Nothing plays by itself
 * until they let go, then the step goes on to the nearer grid.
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
  private static final float END_FOLLOW = .22f;
  /** How far ahead (seconds) the speed of the fingers counts when they let go. */
  private static final float AHEAD = .12f;

  private final Grid grid;

  private boolean stepping;
  private float ratio = 1f; // of the step: how much bigger its tiles get, as a logarithm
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

  /** The tiles of both grids are known. */
  public void setSizes (float oldSize, float newSize) {
    if (oldSize > 0f && newSize > 0f && oldSize != newSize) {
      final float ratio = (float) Math.log(newSize / oldSize);
      if (ratio > 0f == this.ratio > 0f) {
        this.ratio = ratio;
      }
    }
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
      ratio = (float) Math.log(oldColumns / (float) columns);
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
    return progress + velocity * AHEAD > .5f;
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

  /** The size of both grids' tiles. */
  public static float size (float oldSize, float newSize, float progress) {
    return oldSize * (float) Math.pow(newSize / oldSize, progress);
  }

  public static float mix (float from, float to, float progress) {
    return from + (to - from) * progress;
  }

  /**
   * How much of the new grid shows: nothing for the first part of the way (its photos load meanwhile), all of it for the
   * last. Fingers that stop on the way rest on one clean grid then, not on two that show through each other.
   */
  public static float newAlpha (float progress) {
    return smooth((progress - .28f) / .44f);
  }

  /**
   * How much of the new grid shows where the old one never was: past its edges, which move in from the screen's as its tiles
   * get smaller. Nearly at once, or the background would show there.
   */
  public static float edgeAlpha (float progress) {
    return smooth(progress / .2f);
  }

  /**
   * How much of the old grid shows below it: all, until the new one nearly covers it. So a photo turns into another
   * without the background coming through. Only what the new grid doesn't cover (the end of a month) is seen to fade.
   */
  public static float oldAlpha (float progress) {
    return 1f - smooth((progress - .72f) / .28f);
  }

  private static float smooth (float x) {
    final float t = clamp(x);
    return t * t * (3f - 2f * t);
  }

  private static float clamp (float x) {
    return Math.max(0f, Math.min(1f, x));
  }
}
