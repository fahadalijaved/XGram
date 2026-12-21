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
package com.fahadali.xgram.files;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import com.fahadali.xgram.history.XgramMedia;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

import me.vkryl.core.StringUtils;

/**
 * "Save to…" in a downloaded file's menu: Android's own picker asks where the file goes (a folder on the phone, Google
 * Drive, an SFTP server or whatever app offers storage) and under which name, then XGram copies it there. A copy that
 * takes a moment shows how far it is, with Cancel; one that fails says so and leaves no half-written file behind.
 */
public final class XgramSaveTo {
  private XgramSaveTo () { }

  private static final int REQUEST_CREATE = 10121;
  /** A copy that ends sooner shows only its result. */
  private static final long PROGRESS_DELAY = 400, PROGRESS_INTERVAL = 300;
  private static final String ANY_TYPE = "application/octet-stream";

  /** Opens the picker for {@code downloaded}, a file of one of {@code messages} (an album has several). */
  @UiThread
  public static void pick (@NonNull BaseActivity activity, @NonNull TdApi.Message[] messages, @NonNull TD.DownloadedFile downloaded) {
    final File source = new File(downloaded.getPath());
    if (!source.isFile()) {
      UI.showToast(R.string.XgramSaveToGone, Toast.LENGTH_LONG);
      return;
    }
    final String name = nameOf(messages, downloaded.getFileId(), source);
    final Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
      .addCategory(Intent.CATEGORY_OPENABLE)
      .setType(typeOf(name))
      .putExtra(Intent.EXTRA_TITLE, name);
    activity.putActivityResultHandler(REQUEST_CREATE, (requestCode, resultCode, data) -> {
      final Uri target = resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
      if (target != null) {
        new Copy(source, target, name).start();
      }
    });
    try {
      activity.startActivityForResult(intent, REQUEST_CREATE);
    } catch (Throwable t) {
      UI.showToast(R.string.NoFilePicker, Toast.LENGTH_SHORT);
    }
  }

  /** The name it was sent with: the downloaded file's own may have got a number, as in "report (1).pdf". */
  private static String nameOf (@NonNull TdApi.Message[] messages, int fileId, @NonNull File source) {
    for (TdApi.Message message : messages) {
      final XgramMedia.Info info = XgramMedia.infoOf(message.content);
      if (info != null && info.fileId == fileId && !StringUtils.isEmpty(info.fileName)) {
        return info.fileName;
      }
    }
    return source.getName(); // a file of a link preview
  }

  /** The type Android has for the name's extension: with any other one, the picker adds a second extension to the name. */
  private static String typeOf (@NonNull String name) {
    final int dot = name.lastIndexOf('.');
    final String type = dot != -1 ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT)) : null;
    return StringUtils.isEmpty(type) ? ANY_TYPE : type;
  }

  private static final class Copy implements Runnable {
    private final File source;
    private final Uri target;
    private final String name;
    private final long total;

    private volatile long copied;
    private volatile boolean isCanceled;
    // Worker thread
    private boolean isOpened;
    // UI thread
    private boolean isFinished, isProgressShown;

    Copy (File source, Uri target, String name) {
      this.source = source;
      this.target = target;
      this.name = name;
      this.total = source.length();
    }

    @UiThread
    void start () {
      new Thread(this, "XgramSaveTo").start();
      UI.post(this::showProgress, PROGRESS_DELAY);
    }

    @UiThread
    private void showProgress () {
      final BaseActivity activity = UI.getUiContext();
      if (isFinished || isCanceled) {
        return;
      }
      if (activity != null) {
        final int percent = total > 0 ? (int) Math.min(100, copied * 100 / total) : 0;
        isProgressShown = true;
        activity.showProgress(Lang.getString(R.string.XgramSaveToProgress, name, percent, Strings.buildSize(total)), () -> isCanceled = true);
      }
      UI.post(this::showProgress, PROGRESS_INTERVAL);
    }

    @Override
    @WorkerThread
    public void run () {
      final ContentResolver resolver = AppContext.get().getContentResolver();
      final long startTime = SystemClock.elapsedRealtime();
      boolean isSaved = false;
      // Closing the output is part of the copy: a server or a full disk may only say no then
      try (InputStream in = new FileInputStream(source); OutputStream out = open(resolver)) {
        isOpened = true;
        final byte[] buffer = new byte[128 * 1024];
        int count;
        while (!isCanceled && (count = in.read(buffer)) != -1) {
          out.write(buffer, 0, count);
          copied += count;
        }
        out.flush();
        isSaved = copied == total && !isCanceled;
      } catch (Throwable t) {
        isSaved = false;
        Log.w("Save to: failed after %d of %d bytes, %d ms", t, copied, total, SystemClock.elapsedRealtime() - startTime);
      }
      if (!isSaved) {
        deleteTarget(resolver);
      }
      final boolean result = isSaved;
      UI.post(() -> finish(result));
    }

    /** Emptied first ("t"), for a file picked to be replaced; storage that doesn't know that mode gets the plain one. */
    @WorkerThread
    private @NonNull OutputStream open (ContentResolver resolver) throws IOException {
      OutputStream out = null;
      try {
        out = resolver.openOutputStream(target, "wt");
      } catch (IOException | RuntimeException t) {
        Log.w("Save to: no truncating output", t);
      }
      if (out == null) {
        out = resolver.openOutputStream(target, "w");
      }
      if (out == null) {
        throw new IOException("No stream");
      }
      return out;
    }

    /**
     * The picker made the file before the copy started: an unfinished one goes away (where the storage allows it). A
     * file that was there before and couldn't even be opened is left alone.
     */
    @WorkerThread
    private void deleteTarget (ContentResolver resolver) {
      try {
        if (!isOpened) {
          try (Cursor c = resolver.query(target, new String[] {OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0) && c.getLong(0) > 0) {
              return;
            }
          }
        }
        DocumentsContract.deleteDocument(resolver, target);
      } catch (Throwable t) {
        Log.w("Save to: cannot delete the unfinished file", t);
      }
    }

    @UiThread
    private void finish (boolean isSaved) {
      isFinished = true;
      final @Nullable BaseActivity activity = UI.getUiContext();
      if (isProgressShown && activity != null) {
        activity.hideProgress(false);
      }
      if (isSaved) {
        UI.showToast(Lang.getString(R.string.XgramSaveToDone, name), Toast.LENGTH_SHORT);
      } else if (isCanceled) {
        UI.showToast(R.string.XgramSaveToCanceled, Toast.LENGTH_SHORT);
      } else {
        UI.showToast(Lang.getString(source.isFile() ? R.string.XgramSaveToFailed : R.string.XgramSaveToGone, name), Toast.LENGTH_LONG);
      }
    }
  }
}
