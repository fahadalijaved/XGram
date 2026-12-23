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
import android.graphics.Path;
import android.os.SystemClock;

import androidx.core.graphics.PathParser;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.navigation.ViewController;

import java.util.Calendar;

/**
 * The holidays in Appearance › Festive, next to {@link XgramSnow}: a Santa hat on your own photo (the bottom bar, the side
 * menu) and Christmas colors ({@link XgramColorSource#CHRISTMAS}; without Expressive design, the two Christmas themes of
 * {@link XgramThemePack}). By the phone's own date, 1 December to 7 January: their rows are only there then, and the hat
 * comes off by itself. The colors stay until they're turned off, so their switch stays too while they're on.
 */
public final class XgramFestive {
  private XgramFestive () { }

  // The season

  private static long seasonCheckedAt;
  private static boolean season;

  /** 1 December to 7 January. The date is read once a minute at most (this runs while drawing). Main thread. */
  public static boolean isSeason () {
    final long now = SystemClock.uptimeMillis();
    if (seasonCheckedAt == 0 || now - seasonCheckedAt > 60_000L) {
      seasonCheckedAt = now;
      Calendar today = Calendar.getInstance();
      final int month = today.get(Calendar.MONTH), day = today.get(Calendar.DAY_OF_MONTH);
      season = month == Calendar.DECEMBER || (month == Calendar.JANUARY && day <= 7);
    }
    return season;
  }

  // Christmas colors (Expressive design)

  public static boolean christmasColors () {
    return XgramColorSource.isCustom() && XgramSettings.instance().colorSeed() == XgramColorSource.CHRISTMAS;
  }

  /** The switch is shown in the season, and after it while the colors are still on. */
  public static boolean showsChristmasColors () {
    return XgramColorSource.isAvailable() && (isSeason() || christmasColors());
  }

  /** On: remembers the colors in use and paints the app red, green and gold. Off: back to what was remembered. */
  public static void setChristmasColors (ViewController<?> c, boolean on) {
    if (on == christmasColors()) {
      return;
    }
    XgramSettings settings = XgramSettings.instance();
    if (on) {
      settings.saveColorsBeforeChristmas();
      XgramColorSource.setSeed(c, XgramColorSource.CHRISTMAS, -1);
    } else {
      final int source = settings.colorSourceBeforeChristmas(), seed = settings.colorSeedBeforeChristmas();
      if (source == XgramSettings.COLOR_SOURCE_CUSTOM) {
        XgramColorSource.setSeed(c, seed, -1);
      } else {
        settings.setColorSeed(seed); // Custom picked later starts from the color it had
        XgramColorSource.setSource(c, XgramSettings.COLOR_SOURCE_WALLPAPER);
      }
    }
  }

  // The hat: SamMobile's (SantaHat.kt), drooping to the left. The brim's middle is at (136, 66) and it is 92 wide.

  private static final String
    CONE = "M96,66 C90,56 80,48 66,42 C66,34 70,30 74,28 C96,14 118,2 138,4 C160,6 174,30 178,60 L181,72 Q136,50 92,80 Z",
    SHADE = "M138,4 C160,6 174,30 178,60 L181,72 Q166,62 153,59 C158,34 152,14 138,4 Z",
    BAND = "M90,72 Q136,40 182,64 L182,84 Q136,60 92,92 Z";
  private static final float BRIM_X = 136f, BRIM_Y = 66f, BRIM_WIDTH = 92f, POM_X = 66f, POM_Y = 36f, POM_RADIUS = 14f;
  private static final int RED = 0xffd42a35, RED_SHADE = 0xffa51d29, FUR = 0xffffffff, FUR_EDGE = 0x29000000;
  /** Worn at a tilt, on the right of the head; the brim's width and how far from the middle it sits, in radii of the photo. */
  private static final float TILT = 24f, WIDTH = 1.6f, SEAT = .8f;

  private static Path cone, shade, band;
  private static Paint fill, edge;

  /** Whether your photo wears the hat now: the switch, in the season. Cheap, for onDraw. */
  public static boolean hasHat () {
    return XgramSettings.instance().santaHat() && isSeason();
  }

  /** The hat on a round photo of {@code radius} around ({@code cx}, {@code cy}). It reaches about 1.95 radii above the middle. */
  public static void drawHat (Canvas c, float cx, float cy, float radius) {
    final int save = c.save();
    c.translate(cx, cy);
    c.rotate(TILT);
    c.translate(0f, -radius * SEAT);
    drawHat(c, radius * WIDTH / BRIM_WIDTH);
    c.restoreToCount(save);
  }

  /** A small hat on the corner of a letter: the brim's middle at ({@code x}, {@code y}), {@code width} wide, tilted to the left. */
  public static void drawLetterHat (Canvas c, float x, float y, float width) {
    final int save = c.save();
    c.translate(x, y);
    c.rotate(-14f);
    drawHat(c, width / BRIM_WIDTH);
    c.restoreToCount(save);
  }

  private static void drawHat (Canvas c, float scale) {
    if (cone == null) {
      cone = PathParser.createPathFromPathData(CONE);
      shade = PathParser.createPathFromPathData(SHADE);
      band = PathParser.createPathFromPathData(BAND);
      fill = new Paint(Paint.ANTI_ALIAS_FLAG);
      edge = new Paint(Paint.ANTI_ALIAS_FLAG);
      edge.setStyle(Paint.Style.STROKE);
      edge.setColor(FUR_EDGE);
    }
    c.scale(scale, scale);
    c.translate(-BRIM_X, -BRIM_Y);
    fill.setColor(RED);
    c.drawPath(cone, fill);
    fill.setColor(RED_SHADE);
    c.drawPath(shade, fill);
    // White fur: a thin darker edge, about a pixel, keeps it visible on a light background
    edge.setStrokeWidth(1.2f / Math.max(.01f, scale));
    fill.setColor(FUR);
    c.drawPath(band, fill);
    c.drawPath(band, edge);
    c.drawCircle(POM_X, POM_Y, POM_RADIUS, fill);
    c.drawCircle(POM_X, POM_Y, POM_RADIUS, edge);
  }
}
