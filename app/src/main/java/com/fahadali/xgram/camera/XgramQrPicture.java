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
package com.fahadali.xgram.camera;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.UI;

import java.io.InputStream;

/**
 * XGram: the QR scanner's second button, a code from a picture on the phone. Its Telegram link opens as if it was tapped.
 * Never a login code: the scanner in Devices confirms those without asking, so a picture sent by a stranger would let them
 * into the account. Those stay for the camera, on a screen in front of the person.
 */
public final class XgramQrPicture {
  private XgramQrPicture () { }

  private static final int REQUEST_PICK = 10131;
  private static final int MAX_SIDE = 2560;

  /** {@code scanner}: the camera, open as a QR scanner. It closes when the picture has a link to open. */
  public static void pick (@NonNull BaseActivity activity, @NonNull ViewController<?> scanner) {
    activity.putActivityResultHandler(REQUEST_PICK, (requestCode, resultCode, data) -> {
      final Uri uri = resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
      if (uri != null) {
        Background.instance().post(() -> {
          final String text = read(activity, uri);
          UI.post(() -> onRead(activity, scanner, text));
        });
      }
    });
    final Intent anyPicker = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
    try {
      activity.startActivityForResult(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ? new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*") : anyPicker, REQUEST_PICK);
    } catch (Throwable t) {
      try {
        activity.startActivityForResult(anyPicker, REQUEST_PICK);
      } catch (Throwable t2) {
        activity.putActivityResultHandler(REQUEST_PICK, null);
        UI.showToast(R.string.XgramQrPictureNone, Toast.LENGTH_SHORT);
      }
    }
  }

  private static @Nullable String read (BaseActivity activity, Uri uri) {
    Bitmap bitmap = null;
    try {
      final BitmapFactory.Options options = new BitmapFactory.Options();
      options.inJustDecodeBounds = true;
      try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
        BitmapFactory.decodeStream(in, null, options);
      }
      options.inJustDecodeBounds = false;
      options.inSampleSize = 1;
      while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_SIDE) {
        options.inSampleSize *= 2;
      }
      try (InputStream in = activity.getContentResolver().openInputStream(uri)) {
        bitmap = BitmapFactory.decodeStream(in, null, options);
      }
      if (bitmap == null) {
        return null;
      }
      final int width = bitmap.getWidth(), height = bitmap.getHeight();
      final int[] pixels = new int[width * height];
      bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
      return XgramQrReader.read(pixels, width, height);
    } catch (Throwable t) { // also a picture too big for the memory
      Log.w("XGram: cannot read a QR code from the picture", t);
      return null;
    } finally {
      if (bitmap != null) {
        bitmap.recycle();
      }
    }
  }

  private static void onRead (BaseActivity activity, ViewController<?> scanner, @Nullable String text) {
    if (scanner.isDestroyed() || activity.isFinishing()) {
      return;
    }
    if (text == null) {
      UI.showToast(R.string.XgramQrPictureNone, Toast.LENGTH_LONG);
      return;
    }
    final ViewController<?> under = UI.getCurrentStackItem(activity); // the page the scanner was opened from
    if (under == null || under.tdlib() == null) {
      return;
    }
    under.tdlib().send(new TdApi.GetInternalLinkType(text), (type, error) -> UI.post(() -> {
      if (scanner.isDestroyed() || under.isDestroyed()) {
        return;
      }
      if (type == null || type.getConstructor() == TdApi.InternalLinkTypeUnknownDeepLink.CONSTRUCTOR) {
        UI.showToast(R.string.XgramQrPictureOther, Toast.LENGTH_LONG);
      } else if (type.getConstructor() == TdApi.InternalLinkTypeQrCodeAuthentication.CONSTRUCTOR) {
        scanner.openOkAlert(Lang.getString(R.string.XgramQrPictureLogin), Lang.getString(R.string.XgramQrPictureLoginInfo));
      } else {
        activity.closeCameraByBackPress();
        UI.post(() -> {
          if (!under.isDestroyed()) {
            under.tdlib().ui().openUrl(under, text, null);
          }
        }, 300L);
      }
    }));
  }
}
