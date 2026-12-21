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
import android.content.res.Configuration;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;

/**
 * App size (Appearance): all of XGram smaller or bigger (text, icons, rows, bars), like Android's Display size for
 * XGram alone. Telegram X draws through Screen.dp, which multiplies by {@link #scale}; views, layouts and Compose read
 * the activity's density, which {@link #override} changes. Telegram X keeps measured sizes for the whole process, so a
 * new size applies after a restart, and the scale is read once.
 */
public final class XgramAppSize {
  private XgramAppSize () { }

  public static final int DEFAULT = 100;
  public static final int[] SIZES = {80, 85, 90, 95, 100, 110, 120};

  private static volatile float scale;

  /** A size as both Appearance pages show it: "110%", "100% (default)". */
  public static String name (int percent) {
    final String value = percent + "%";
    return percent == DEFAULT ? Lang.getString(R.string.XgramAppSizeDefault, value) : value;
  }

  public static boolean isValid (int percent) {
    for (int size : SIZES) {
      if (size == percent) {
        return true;
      }
    }
    return false;
  }

  /** The running process's scale: 1 for the default size. */
  public static float scale () {
    float value = scale;
    if (value == 0f) {
      int percent = DEFAULT;
      try {
        percent = XgramSettings.instance().appSize();
      } catch (Throwable ignored) { }
      value = percent / 100f;
      scale = value;
    }
    return value;
  }

  /** For an activity's attachBaseContext: its density at the app size, or null at the default size. */
  @Nullable
  public static Configuration override (Context base) {
    float scale = scale();
    if (scale == 1f) {
      return null;
    }
    int densityDpi = base.getResources().getConfiguration().densityDpi;
    if (densityDpi <= 0) {
      return null;
    }
    Configuration config = new Configuration();
    config.densityDpi = Math.max(1, Math.round(densityDpi * scale));
    return config;
  }
}
