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
package com.fahadali.xgram.media;

import android.content.Context;
import android.net.ConnectivityManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionParameters;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;

import java.util.TreeSet;

import tgx.td.data.HlsVideo;

/**
 * How sharp a video is while it streams. Telegram keeps a long video in several sizes and the player moves between them as
 * fast as the internet is. Here the user decides: a default for Wi-Fi and one for mobile data (Media, links and camera), and
 * for the video on the screen its own (⋮ > Quality). A video that is on the phone already plays as it is.
 */
public final class XgramVideoQuality {
  private XgramVideoQuality () { }

  /** Quality of the settings, by their place in the list. */
  public static final int AUTO = 0, BEST = 1;
  private static final int[] LIMITS = {0, Integer.MAX_VALUE, 720, 480, 360};
  public static final int COUNT = LIMITS.length;

  public static String name (int quality) {
    return quality == AUTO ? Lang.getString(R.string.XgramQualityAuto) : quality == BEST ? Lang.getString(R.string.XgramQualityBest) : sizeName(LIMITS[quality]);
  }

  public static String sizeName (int size) {
    return Lang.getString(R.string.XgramQualityUpTo, Integer.toString(size));
  }

  private static boolean isMobile () {
    final ConnectivityManager manager = (ConnectivityManager) org.thunderdog.challegram.unsorted.AppContext.get().getSystemService(Context.CONNECTIVITY_SERVICE);
    return manager != null && manager.isActiveNetworkMetered();
  }

  /** The video whose quality was picked in its menu, and which: 0 automatic, or the size. */
  private static @Nullable String pickedFor;
  private static int picked;

  private static String keyOf (HlsVideo video) {
    return video.video.video.remote.uniqueId;
  }

  private static int sizeOf (TdApi.AlternativeVideo video) {
    return Math.min(video.width, video.height);
  }

  /** What there is to choose from, the best one first. */
  public static int[] sizes (@NonNull HlsVideo video) {
    final TreeSet<Integer> sizes = new TreeSet<>(java.util.Collections.reverseOrder());
    for (TdApi.AlternativeVideo alternative : video.alternativeVideos) {
      if (sizeOf(alternative) > 0) {
        sizes.add(sizeOf(alternative));
      }
    }
    final int[] out = new int[sizes.size()];
    int i = 0;
    for (int size : sizes) {
      out[i++] = size;
    }
    return out;
  }

  /** The size it was picked to have, 0: automatic, -1: nothing was picked for this video. */
  public static int pickedFor (@NonNull HlsVideo video) {
    return keyOf(video).equals(pickedFor) ? picked : -1;
  }

  public static void pick (@NonNull HlsVideo video, int size) {
    pickedFor = keyOf(video);
    picked = size;
  }

  /** What the menu says next to Quality. */
  public static String currentName (@NonNull HlsVideo video) {
    final int size = pickedFor(video);
    return size > 0 ? size + "p" : size == 0 ? name(AUTO) : name(standard());
  }

  private static int standard () {
    return isMobile() ? XgramSettings.instance().videoQualityMobile() : XgramSettings.instance().videoQualityWifi();
  }

  /** Before the video is given to the player, and again when the user picks another quality. Null: it doesn't stream. */
  public static void apply (@NonNull Player player, @Nullable HlsVideo video) {
    final int size = video != null ? pickedFor(video) : 0;
    final int limit = video == null ? 0 : size >= 0 ? size : LIMITS[standard()];
    // A picked size stays, and so does the best one; up to a size it may go lower while the internet is slow
    final boolean stays = size > 0 || limit == Integer.MAX_VALUE;
    int width = Integer.MAX_VALUE, height = Integer.MAX_VALUE;
    if (video != null && limit > 0 && limit != Integer.MAX_VALUE) {
      width = height = 1;
      for (TdApi.AlternativeVideo alternative : video.alternativeVideos) {
        if (sizeOf(alternative) <= limit) {
          width = Math.max(width, alternative.width);
          height = Math.max(height, alternative.height);
        }
      }
    }
    final TrackSelectionParameters before = player.getTrackSelectionParameters();
    final TrackSelectionParameters after = before.buildUpon().setMaxVideoSize(width, height).setForceHighestSupportedBitrate(stays).build();
    if (!after.equals(before)) {
      player.setTrackSelectionParameters(after);
    }
  }
}
