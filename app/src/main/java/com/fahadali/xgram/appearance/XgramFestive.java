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

import androidx.annotation.StringRes;
import androidx.core.graphics.PathParser;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;

import java.util.Calendar;

/**
 * The holidays in Appearance › Holiday look, by the phone's own date, as in SamMobile. Christmas (December): snow
 * ({@link XgramSnow}), a Santa hat on your own photo (the bottom bar, the side menu) and Christmas colors
 * ({@link XgramColorSource#CHRISTMAS}). New Year (1 to 7 January) takes over the same three switches: fireworks
 * ({@link XgramFireworks}), a party hat, gold and midnight blue. From 8 January all of it is gone, the rows too, and the
 * colors are those from before ({@link #tidy}). Without Expressive design the colors are themes to pick instead
 * ({@link XgramThemePack#festiveKeys}).
 */
public final class XgramFestive {
  private XgramFestive () { }

  // The season

  public static final int NONE = 0, CHRISTMAS = 1, NEW_YEAR = 2;

  /** {@link #setPreview}: go by the date. */
  public static final int PREVIEW_OFF = -1;

  private static volatile long checkedAt;
  private static volatile int holiday, preview = PREVIEW_OFF;

  /** {@link #CHRISTMAS} in December, {@link #NEW_YEAR} from 1 to 7 January. The date is read once a minute at most (this runs while drawing). */
  public static int holiday () {
    final int preview = XgramFestive.preview;
    if (preview != PREVIEW_OFF) {
      return preview;
    }
    final long now = SystemClock.uptimeMillis(), checkedAt = XgramFestive.checkedAt;
    if (checkedAt == 0 || now - checkedAt > 60_000L) {
      Calendar today = Calendar.getInstance();
      final int month = today.get(Calendar.MONTH), day = today.get(Calendar.DAY_OF_MONTH);
      holiday = month == Calendar.DECEMBER ? CHRISTMAS : month == Calendar.JANUARY && day <= 7 ? NEW_YEAR : NONE;
      XgramFestive.checkedAt = now;
    }
    return holiday;
  }

  public static boolean isSeason () {
    return holiday() != NONE;
  }

  public static boolean isNewYear () {
    return holiday() == NEW_YEAR;
  }

  /**
   * Testing utilities › Holiday preview: as if it were {@link #CHRISTMAS}, {@link #NEW_YEAR} or after them ({@link #NONE}),
   * until XGram is closed or {@link #PREVIEW_OFF}. Repaints at once.
   */
  public static void setPreview (ViewController<?> c, int holiday) {
    if (holiday == NONE && preview != NONE) {
      colorsBeforePreview = christmasColors(); // tidy() turns them off for good, as on 8 January
    }
    final boolean colorsBack = holiday != NONE && preview == NONE && colorsBeforePreview;
    preview = holiday;
    checkedAt = 0;
    XgramExpressive.checkSystemSeed(c.context());
    if (colorsBack && isSeason() && XgramColorSource.isAvailable()) {
      setChristmasColors(c, true);
    }
    com.fahadali.xgram.XgramUi.invalidateAll(c.context());
  }

  private static boolean colorsBeforePreview;

  /**
   * A new day began while XGram is open (DateManager): the holiday it may start or end shows everywhere at once, colors
   * included, instead of the next time XGram is opened. Main thread.
   */
  public static void onNewDay () {
    checkedAt = 0; // whether the holiday changed isn't checked: a redraw since midnight may have read the new one already
    final org.thunderdog.challegram.BaseActivity activity = org.thunderdog.challegram.tool.UI.getUiContext();
    if (activity != null) {
      XgramMaterialYou.checkWallpaper(activity); // tidy(), the colors and, when in use, the Material You themes
      com.fahadali.xgram.XgramUi.invalidateAll(activity);
    }
  }

  public static int preview () {
    return preview;
  }

  /**
   * After the holidays: all of it off, so that next December doesn't start with half of it, and the colors from before
   * Christmas colors were turned on. Called when XGram starts and each time it
   * comes back, before the colors are looked at (XgramExpressive.checkSystemSeed, which repaints if they changed).
   */
  static void tidy () {
    checkedAt = 0; // a new day may have begun
    if (isSeason()) {
      return;
    }
    XgramSettings settings = XgramSettings.instance();
    if (preview == PREVIEW_OFF) {
      if (settings.snow()) {
        settings.setSnow(false);
      }
      if (settings.santaHat()) {
        settings.setSantaHat(false);
      }
    }
    if (settings.colorSeed() == XgramColorSource.CHRISTMAS) {
      final int source = settings.colorSource();
      settings.restoreColorBeforeChristmas();
      if (source == XgramSettings.COLOR_SOURCE_CUSTOM) {
        settings.setColorSource(settings.colorSourceBeforeChristmas());
      }
    }
  }

  // Holiday look: one switch for the three, which are listed under it while any is on. Not there outside the holidays.

  public static boolean anyOn () {
    XgramSettings settings = XgramSettings.instance();
    return settings.snow() || settings.santaHat() || christmasColors();
  }

  /** Snow or fireworks, the hat and (with Expressive design) the colors, all at once. */
  public static void setAll (ViewController<?> c, boolean on) {
    XgramSettings settings = XgramSettings.instance();
    settings.setSnow(on);
    settings.setSantaHat(on);
    if (XgramColorSource.isAvailable()) {
      setChristmasColors(c, on);
    }
    com.fahadali.xgram.XgramUi.invalidateAll(c.context());
  }

  // The rows' texts, as the holiday goes

  @StringRes
  public static int showerName () {
    return isNewYear() ? R.string.XgramFireworks : R.string.XgramSnow;
  }

  @StringRes
  public static int showerInfo () {
    return isNewYear() ? R.string.XgramFireworksSub : R.string.XgramSnowSub;
  }

  @StringRes
  public static int showerNote () {
    return isNewYear() ? R.string.XgramFireworksInfo : R.string.XgramSnowInfo;
  }

  @StringRes
  public static int hatName () {
    return isNewYear() ? R.string.XgramPartyHat : R.string.XgramSantaHat;
  }

  @StringRes
  public static int hatInfo () {
    return isNewYear() ? R.string.XgramPartyHatSub : R.string.XgramSantaHatSub;
  }

  @StringRes
  public static int colorsName () {
    return isNewYear() ? R.string.XgramNewYearColors : R.string.XgramChristmasColors;
  }

  @StringRes
  public static int colorsInfo () {
    return isNewYear() ? R.string.XgramNewYearColorsSub : R.string.XgramChristmasColorsSub;
  }

  @StringRes
  public static int themesName () {
    return isNewYear() ? R.string.XgramNewYearThemes : R.string.XgramChristmasThemes;
  }

  @StringRes
  public static int holidayName () {
    return isNewYear() ? R.string.XgramNewYear : R.string.XgramChristmas;
  }

  // Christmas colors (Expressive design)

  public static boolean christmasColors () {
    return XgramColorSource.isCustom() && XgramSettings.instance().colorSeed() == XgramColorSource.CHRISTMAS;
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
      if (settings.colorSourceBeforeChristmas() == XgramSettings.COLOR_SOURCE_CUSTOM) {
        XgramColorSource.setSeed(c, settings.colorSeedBeforeChristmas(), settings.colorStyleBeforeChristmas());
      } else {
        XgramColorSource.setSource(c, XgramSettings.COLOR_SOURCE_WALLPAPER); // puts the picked color back too, for later
      }
    }
  }

  // The hats: SamMobile's (SantaHat.kt), the Santa hat drooping to the left and New Year's blue cone with gold dots, in the
  // same place. The brim's middle is at (136, 66) and it is 92 wide.

  private static final String
    CONE = "M96,66 C90,56 80,48 66,42 C66,34 70,30 74,28 C96,14 118,2 138,4 C160,6 174,30 178,60 L181,72 Q136,50 92,80 Z",
    SHADE = "M138,4 C160,6 174,30 178,60 L181,72 Q166,62 153,59 C158,34 152,14 138,4 Z",
    BAND = "M90,72 Q136,40 182,64 L182,84 Q136,60 92,92 Z";
  private static final float BRIM_X = 136f, BRIM_Y = 66f, BRIM_WIDTH = 92f, POM_X = 66f, POM_Y = 36f, POM_RADIUS = 14f;
  private static final int RED = 0xffd42a35, RED_SHADE = 0xffa51d29, FUR = 0xffffffff, FUR_EDGE = 0x29000000;
  /** Worn at a tilt, on the right of the head; the brim's width and how far from the middle it sits, in radii of the photo. */
  private static final float TILT = 24f, WIDTH = 1.6f, SEAT = .8f;

  private static final String
    PARTY_CONE = "M98,66 L118,2 L172,58 L176,70 Q136,52 97,78 Z",
    PARTY_SHADE = "M118,2 L172,58 L176,70 Q163,62 148,61 Z",
    PARTY_TRIM = "M92,71 Q136,42 179,61 L180,75 Q136,59 95,86 Z";
  private static final int PARTY_BLUE = 0xff3550d6, PARTY_BLUE_SHADE = 0xff2a3fae, PARTY_GOLD = 0xfff5c542;
  /** Dots on the cone, then the bobble on its tip: x, y, radius. */
  private static final float[] PARTY_DOTS = {121f, 26f, 5f, 112f, 48f, 5f, 141f, 44f, 5.5f, 118f, 2f, 11f};

  private static Path cone, shade, band, partyCone, partyShade, partyTrim;
  private static Paint fill, edge;

  /** Whether your photo wears a hat now: the switch, over the holidays. Cheap, for onDraw. */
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
      partyCone = PathParser.createPathFromPathData(PARTY_CONE);
      partyShade = PathParser.createPathFromPathData(PARTY_SHADE);
      partyTrim = PathParser.createPathFromPathData(PARTY_TRIM);
      fill = new Paint(Paint.ANTI_ALIAS_FLAG);
      edge = new Paint(Paint.ANTI_ALIAS_FLAG);
      edge.setStyle(Paint.Style.STROKE);
      edge.setColor(FUR_EDGE);
    }
    c.scale(scale, scale);
    c.translate(-BRIM_X, -BRIM_Y);
    if (isNewYear()) {
      fill.setColor(PARTY_BLUE);
      c.drawPath(partyCone, fill);
      fill.setColor(PARTY_BLUE_SHADE);
      c.drawPath(partyShade, fill);
      fill.setColor(PARTY_GOLD);
      c.drawPath(partyTrim, fill);
      for (int i = 0; i < PARTY_DOTS.length; i += 3) {
        c.drawCircle(PARTY_DOTS[i], PARTY_DOTS[i + 1], PARTY_DOTS[i + 2], fill);
      }
      return;
    }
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
