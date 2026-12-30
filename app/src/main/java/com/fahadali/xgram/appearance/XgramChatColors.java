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

import android.graphics.Bitmap;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;
import androidx.palette.graphics.Palette;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.theme.TGBackground;

/**
 * Colors from the wallpaper (Appearance, Chat style, Wallpaper): the messages of a chat take the colors of the picture,
 * pattern or color behind them, so every chat with a wallpaper of its own has colors of its own. The wallpaper's color is
 * made into a whole Material 3 scheme ({@link XgramColorSource#rolesOf}) and stands in for the app's only while that
 * chat's messages draw ({@link #begin} to {@link #end}): two chats side by side each keep theirs, and nothing around
 * them changes. In the classic look, which has no color roles, it is the outgoing bubbles
 * ({@link com.fahadali.xgram.chats.XgramChatTheme#applyWallpaper}).
 */
public final class XgramChatColors {
  private XgramChatColors () { }

  /** The color roles made of one color, light and dark. */
  public static final class Scheme {
    public final int seed;
    private final int style;
    private final int[][] roles = new int[2][];

    Scheme (int seed, int style) {
      this.seed = seed;
      this.style = style;
    }

    @UiThread
    @ColorInt
    public int color (int role, boolean dark) {
      final int index = dark ? 1 : 0;
      if (roles[index] == null) {
        roles[index] = XgramColorSource.rolesOf(seed, style, dark);
      }
      return XgramAmoled.override(role, roles[index][role], dark);
    }
  }

  private static final LruCache<Long, Scheme> schemes = new LruCache<>(12);

  /** Null when the setting is off, or there is no wallpaper to take a color from ({@code seed} 0). */
  @UiThread
  public static @Nullable Scheme of (int seed) {
    final XgramSettings settings = XgramSettings.instance();
    if (seed == 0 || !settings.wallpaperColors()) {
      return null;
    }
    // The style picked in Appearance > Colors goes for these too; a grey wallpaper makes grey bubbles, not pink ones
    final int style = isGrey(seed) ? XgramSettings.COLOR_STYLE_MONOCHROME : settings.colorStyle();
    final long key = (Math.round(XgramColorSource.contrast() * 100.0) << 40) | ((long) style << 32) | (seed & 0xffffffffL);
    Scheme scheme = schemes.get(key);
    if (scheme == null) {
      schemes.put(key, scheme = new Scheme(seed, style));
    }
    return scheme;
  }

  // While a chat's messages draw

  private static @Nullable Scheme drawing;

  /** Colors come from {@code scheme} until {@link #end}, which gets what this returned. */
  @UiThread
  public static @Nullable Scheme begin (@Nullable Scheme scheme) {
    final Scheme previous = drawing;
    drawing = scheme;
    return previous;
  }

  @UiThread
  public static void end (@Nullable Scheme previous) {
    drawing = previous;
  }

  /** The scheme that colors come from right now; other threads never see it. */
  static @Nullable Scheme current () {
    final Scheme scheme = drawing;
    return scheme != null && Looper.getMainLooper().isCurrentThread() ? scheme : null;
  }

  // The wallpaper's color

  private static final LruCache<String, Integer> pictures = new LruCache<>(32);
  private static final int UNKNOWN = 0x00000001;

  /**
   * The color that stands for the wallpaper, 0 without one or while its picture still loads. A picture's color is worked
   * out once, on another thread; {@code later} runs when it is known.
   */
  @UiThread
  public static int seedOf (@Nullable TGBackground background, ImageReceiver receiver, Runnable later) {
    if (background == null || background.isEmpty()) {
      return 0;
    }
    if (background.isFill() || background.isPattern()) {
      if (background.isFillFreeformGradient() || background.isPatternBackgroundFreeformGradient()) {
        return strongest(background.getFreeformColors());
      }
      if (background.isFillGradient() || background.isPatternBackgroundGradient()) {
        return strongest(new int[] {background.getTopColor(), background.getBottomColor()});
      }
      return background.getBackgroundColor(0) | 0xff000000;
    }
    final ImageFile file = receiver.getCurrentFile();
    final Bitmap bitmap = file != null ? receiver.getCurrentBitmap() : null;
    if (bitmap == null || bitmap.isRecycled()) {
      return 0;
    }
    final String key = file.toString();
    final Integer known = pictures.get(key);
    if (known != null) {
      return known == UNKNOWN ? 0 : known;
    }
    pictures.put(key, UNKNOWN); // on its way
    final Bitmap small;
    try {
      small = Bitmap.createScaledBitmap(bitmap, 48, 48, true); // here: the picture may be recycled meanwhile
    } catch (Throwable t) {
      return 0;
    }
    org.thunderdog.challegram.core.Background.instance().post(() -> {
      final int color = colorOf(small);
      if (color != 0) {
        pictures.put(key, color);
        org.thunderdog.challegram.tool.UI.post(later);
      }
    });
    return 0;
  }

  @WorkerThread
  private static int colorOf (@NonNull Bitmap picture) {
    try {
      final Palette palette = Palette.from(picture).clearFilters().generate();
      final Palette.Swatch dominant = palette.getDominantSwatch();
      // The picture's liveliest color that covers more than a speck of it, or else what most of it is
      final Palette.Swatch[] lively = {palette.getVibrantSwatch(), palette.getDarkVibrantSwatch(), palette.getLightVibrantSwatch(), palette.getMutedSwatch()};
      for (Palette.Swatch swatch : lively) {
        if (swatch != null && swatch.getPopulation() >= picture.getWidth() * picture.getHeight() / 50 && !isGrey(swatch.getRgb())) {
          return swatch.getRgb() | 0xff000000;
        }
      }
      return dominant != null ? dominant.getRgb() | 0xff000000 : 0;
    } catch (Throwable t) {
      return 0;
    }
  }

  private static float chroma (int color) {
    final float[] hct = new float[3];
    androidx.core.graphics.ColorUtils.colorToM3HCT(color | 0xff000000, hct);
    return hct[1];
  }

  private static boolean isGrey (int color) {
    return chroma(color) < 6f;
  }

  private static int strongest (@Nullable int[] colors) {
    int result = 0;
    float best = -1f;
    if (colors != null) {
      for (int color : colors) {
        final float chroma = chroma(color);
        if (chroma > best) {
          best = chroma;
          result = color | 0xff000000;
        }
      }
    }
    return result;
  }
}
