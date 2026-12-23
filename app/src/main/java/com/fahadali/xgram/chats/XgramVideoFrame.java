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
package com.fahadali.xgram.chats;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.tool.UI;

import java.io.File;
import java.io.FileOutputStream;

import me.vkryl.core.FileUtils;

/**
 * XGram: the frame of a video or GIF that is on the screen, as a photo: ⋮ in the media viewer › Copy this frame, Save this
 * frame (exteraGram's idea). It is the frame that showed when ⋮ was tapped, at the video's own size, without the controls.
 * Only where the video itself may be saved.
 */
public final class XgramVideoFrame {
  private XgramVideoFrame () { }

  private static final String DIR = "xgram_frame"; // in provider_paths.xml
  private static final int QUALITY = 95;

  /** To the clipboard, as a photo other apps and chats can paste. */
  public static void copy (@NonNull Bitmap frame) {
    Background.instance().post(() -> {
      final File file = write(frame);
      final Uri uri = file != null ? U.contentUriFromFile(file) : null;
      UI.post(() -> {
        final ClipboardManager clipboard = (ClipboardManager) UI.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (uri == null || clipboard == null) {
          UI.showToast(R.string.XgramFrameFailed, Toast.LENGTH_SHORT);
          return;
        }
        clipboard.setPrimaryClip(ClipData.newUri(UI.getContext().getContentResolver(), "image", uri));
        if (Build.VERSION.SDK_INT < 33) { // Android 13+ shows its own confirmation
          UI.showToast(R.string.XgramFrameCopied, Toast.LENGTH_SHORT);
        }
      });
    });
  }

  /** To the gallery, next to the other saved photos. */
  public static void save (@NonNull BaseActivity context, @NonNull Bitmap frame) {
    Background.instance().post(() -> {
      final File file = write(frame);
      UI.post(() -> {
        if (file != null) {
          U.copyToGallery(context, file.getPath(), U.TYPE_PHOTO); // asks for the permission where one is needed, and says it is saved
        } else {
          UI.showToast(R.string.XgramFrameFailed, Toast.LENGTH_SHORT);
        }
      });
    });
  }

  /** The frame as a file. The ones before it go, but the last: it may still be on the clipboard. */
  private static @Nullable File write (Bitmap frame) {
    final File dir = new File(UI.getContext().getFilesDir(), DIR);
    if (!FileUtils.createDirectory(dir)) {
      return null;
    }
    final File[] before = dir.listFiles();
    if (before != null) {
      File last = null;
      for (File file : before) {
        if (last == null || file.lastModified() > last.lastModified()) {
          last = file;
        }
      }
      for (File file : before) {
        if (file != last && !file.delete()) {
          Log.w("XGram: cannot delete an old video frame");
        }
      }
    }
    final File file = new File(dir, "frame_" + System.currentTimeMillis() + ".jpg");
    try (FileOutputStream out = new FileOutputStream(file)) {
      if (frame.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) {
        return file;
      }
    } catch (Throwable t) {
      Log.w("XGram: cannot write a video frame", t);
    }
    return null;
  }
}
