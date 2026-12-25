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

import androidx.annotation.StringRes;
import androidx.graphics.shapes.Morph;
import androidx.graphics.shapes.RoundedPolygon;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;

/**
 * Appearance › Loading shapes: the shapes the loading indicator and pull to refresh turn into, one after another. The first
 * set is Material's own; the others are made of Material's shapes too ({@link XgramShapes}). Main thread only.
 */
public final class XgramLoadingShapes {
  private XgramLoadingShapes () { }

  private static final RoundedPolygon[][] SETS = {
    XgramShapes.loadingSequence(),
    {XgramShapes.FLOWER, XgramShapes.CLOVER_4, XgramShapes.SUNNY, XgramShapes.CLOVER_8, XgramShapes.PUFFY},
    {XgramShapes.COOKIE_4, XgramShapes.COOKIE_6, XgramShapes.COOKIE_7, XgramShapes.COOKIE_9, XgramShapes.COOKIE_12},
    {XgramShapes.HEART, XgramShapes.PUFFY_DIAMOND, XgramShapes.HEART, XgramShapes.CLOVER_4},
    {XgramShapes.SOFT_BURST, XgramShapes.BURST, XgramShapes.VERY_SUNNY, XgramShapes.SOFT_BOOM},
    {XgramShapes.CIRCLE, XgramShapes.SQUARE, XgramShapes.PENTAGON, XgramShapes.DIAMOND, XgramShapes.TRIANGLE, XgramShapes.GEM},
    {XgramShapes.GHOSTISH, XgramShapes.CIRCLE, XgramShapes.BUN, XgramShapes.ARCH}
  };
  private static final int[] NAMES = {
    R.string.XgramLoadingMaterial, R.string.XgramLoadingFlowers, R.string.XgramLoadingCookies, R.string.XgramLoadingHearts,
    R.string.XgramLoadingStars, R.string.XgramLoadingGeometry, R.string.XgramLoadingGhosts
  };

  private static final Morph[][] MORPHS = new Morph[SETS.length][];
  private static final float[] SCALES = new float[SETS.length];

  public static int count () {
    return SETS.length;
  }

  @StringRes
  public static int name (int set) {
    return NAMES[clamp(set)];
  }

  public static int current () {
    return clamp(XgramSettings.instance().loadingShapes());
  }

  private static int clamp (int set) {
    return set >= 0 && set < SETS.length ? set : 0;
  }

  /** For Compose's indicator. */
  public static RoundedPolygon[] polygons (int set) {
    return SETS[clamp(set)];
  }

  static Morph[] morphs (int set) {
    set = clamp(set);
    if (set == 0) {
      return XgramShapes.loadingMorphs();
    }
    if (MORPHS[set] == null) {
      final RoundedPolygon[] shapes = SETS[set];
      final Morph[] morphs = new Morph[shapes.length];
      for (int i = 0; i < shapes.length; i++) {
        morphs[i] = new Morph(shapes[i], shapes[(i + 1) % shapes.length]);
      }
      MORPHS[set] = morphs;
    }
    return MORPHS[set];
  }

  /** How much they shrink so that none grows out of its box as it turns. */
  static float scale (int set) {
    set = clamp(set);
    if (SCALES[set] == 0f) {
      SCALES[set] = XgramShapes.scaleFactor(SETS[set]);
    }
    return SCALES[set];
  }
}
