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
package com.fahadali.xgram.push;

import android.annotation.TargetApi;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.checkin.XgramCheckIn;

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.service.LiveLocationService;
import org.thunderdog.challegram.service.TGCallService;
import org.thunderdog.challegram.tool.UI;

import java.util.Collections;

/**
 * Android's Live Updates (Android 16 and newer): what you started and what ends by itself stays at the top of the screen
 * and on the lock screen while it runs, with its time or percent. Samsung's Now Bar takes only the apps on Samsung's own
 * list, or every app's with Developer options > Live notifications for all apps (seen working on One UI 9). Only a
 * call, the live location, Check In, a chat export and a long upload: Android's rules leave out messages and everything
 * other people start.
 */
public final class XgramLiveUpdates {
  private XgramLiveUpdates () { }

  /** An upload that takes longer than this shows: a photo is gone before anybody looks. */
  public static final long UPLOAD_AFTER_MS = 8000;

  public static boolean isAvailable () {
    return Build.VERSION.SDK_INT >= 36;
  }

  public static boolean isOn () {
    return isAvailable() && XgramSettings.instance().liveUpdates();
  }

  @TargetApi(36)
  private static boolean isAllowed (Context context) {
    try {
      final NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
      return manager == null || manager.canPostPromotedNotifications();
    } catch (Throwable t) {
      return true; // a phone maker's own Android without it
    }
  }

  /** A call and the live location. {@code until}: when it ends, for the time left (0: it has a running time, or no end). */
  public static void show (Notification.Builder b, long until) {
    if (!isOn()) {
      return;
    }
    b.setOngoing(true);
    final android.os.Bundle extras = new android.os.Bundle();
    extras.putBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING, true); // its setter is newer than Android 16
    b.addExtras(extras);
    if (until > System.currentTimeMillis()) {
      b.setWhen(until).setShowWhen(true);
    }
  }

  public static void show (NotificationCompat.Builder b) {
    if (isOn()) {
      b.setOngoing(true).setRequestPromotedOngoing(true);
    }
  }

  /** With a bar and its percent. {@code progress}: of 1000, or below 0 when nobody knows. */
  public static void showProgress (NotificationCompat.Builder b, int progress) {
    if (!isOn()) {
      return;
    }
    show(b);
    final NotificationCompat.ProgressStyle style = new NotificationCompat.ProgressStyle()
      .setProgressSegments(Collections.singletonList(new NotificationCompat.ProgressStyle.Segment(1000)));
    if (progress < 0) {
      style.setProgressIndeterminate(true);
    } else {
      style.setProgress(Math.min(1000, progress));
      b.setShortCriticalText((Math.min(1000, progress) / 10) + "%");
    }
    b.setStyle(style);
  }

  // The switch, on How notifications arrive

  public static String subtitle (Context context) {
    if (!isOn()) {
      return Lang.getString(R.string.XgramMainOff);
    }
    return Lang.getString(isAllowed(context) ? R.string.XgramLiveUpdatesOn : R.string.XgramLiveUpdatesBlocked);
  }

  /** A tap on the switch. While Android's own switch for it is off, that one is shown. Returns whether it changed. */
  public static boolean toggle (Context context) {
    if (isOn() && !isAllowed(context) && openSystemSwitch(context)) {
      return false;
    }
    final boolean on = !isOn();
    XgramSettings.instance().setLiveUpdates(on);
    if (on && !isAllowed(context)) {
      openSystemSwitch(context);
    }
    refresh();
    return true;
  }

  private static boolean openSystemSwitch (Context context) {
    final Intent intent = new Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
      .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
    try {
      context.startActivity(intent);
      return true;
    } catch (ActivityNotFoundException | SecurityException e) {
      Log.w("XGram: no page for live updates on this phone", e);
    }
    return false;
  }

  /** What runs right now follows the switch at once. An upload and an export say something new every second anyway. */
  private static void refresh () {
    UI.post(() -> {
      final TGCallService call = TGCallService.currentInstance();
      if (call != null) {
        call.xgramRefreshNotification();
      }
      LiveLocationService.xgramRefreshNotification();
    });
    XgramCheckIn.refreshNotification();
  }
}
