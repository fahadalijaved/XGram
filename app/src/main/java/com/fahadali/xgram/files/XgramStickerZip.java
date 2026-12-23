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

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibFilesManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * XGram: Save as ZIP in a sticker pack's ⋮: every sticker or custom emoji of the pack as the file Telegram has (still ones
 * .webp, animated ones .tgs, video ones .webm), numbered in the pack's order, in one ZIP in Downloads. How far it is shows
 * with Cancel, which leaves nothing behind. One pack at a time.
 */
public final class XgramStickerZip {
  private static final String ZIP_TYPE = "application/zip";
  private static final int AHEAD = 6; // downloads asked for while one is waited for
  private static final long WAIT_SLICE_MS = 250, STALL_MS = 60_000L; // (connected time without an answer)

  /** Main thread only. */
  private static @Nullable XgramStickerZip current;

  private final Tdlib tdlib;
  private final long setId;
  private volatile boolean isCanceled;
  // Main thread
  private boolean isFinished;
  private @Nullable BaseActivity progressActivity;
  private final BaseActivity.ProgressPopupListener progressListener = this::cancel;

  private XgramStickerZip (Tdlib tdlib, long setId) {
    this.tdlib = tdlib;
    this.setId = setId;
  }

  /** {@code hideSheet} closes the pack's sheet, so the progress under it shows. */
  @UiThread
  public static void start (@NonNull Tdlib tdlib, @NonNull TdApi.StickerSetInfo info, @NonNull Runnable hideSheet) {
    if (current != null) {
      UI.showToast(R.string.XgramStickerZipBusy, Toast.LENGTH_SHORT);
      return;
    }
    final XgramStickerZip zip = current = new XgramStickerZip(tdlib, info.id);
    hideSheet.run();
    zip.showProgress(Lang.getString(R.string.XgramStickerZipStarting));
    new Thread(zip::work, "XgramStickerZip").start();
  }

  @UiThread
  private void showProgress (String text) {
    if (isCanceled || isFinished) {
      return;
    }
    final BaseActivity activity = progressActivity != null ? progressActivity : UI.getUiContext();
    if (activity == null || activity.isFinishing()) {
      return;
    }
    progressActivity = activity;
    activity.showProgress(text, progressListener); // shown already: only the text changes
  }

  @UiThread
  private void cancel () {
    isCanceled = true;
    progressActivity = null;
  }

  @UiThread
  private void finish (@Nullable CharSequence message) {
    isFinished = true;
    if (current == this) {
      current = null;
    }
    if (progressActivity != null) {
      progressActivity.hideProgress(false);
      progressActivity = null;
    }
    if (message != null && !isCanceled) {
      UI.showToast(message, Toast.LENGTH_LONG);
    }
  }

  // Worker thread

  @WorkerThread
  private void work () {
    String message;
    try {
      message = make();
    } catch (Throwable t) {
      Log.w("XGram: cannot save a sticker pack as ZIP", t);
      message = Lang.getString(R.string.XgramStickerZipFailed);
    }
    final String result = message;
    UI.post(() -> finish(result));
  }

  /** What to say at the end, null when it was canceled. */
  @WorkerThread
  private @Nullable String make () throws IOException {
    final TdApi.StickerSet set = call(new TdApi.GetStickerSet(setId));
    if (isCanceled) {
      return null;
    }
    if (set == null || set.stickers.length == 0) {
      return Lang.getString(R.string.XgramStickerZipFailed);
    }
    final String name = fileName(set);
    final ContentResolver resolver = AppContext.get().getContentResolver();
    final boolean toStore = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
    final File file = toStore ? null : new File(AppContext.get().getCacheDir(), "xgram_stickers.zip");
    final Uri target = toStore ? newDownload(resolver, name) : null;
    int saved = 0;
    boolean isDone = false;
    try {
      final OutputStream out = target != null ? resolver.openOutputStream(target) : new FileOutputStream(file);
      if (out == null) {
        throw new IOException("No stream");
      }
      try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out))) {
        zip.setLevel(Deflater.NO_COMPRESSION); // they are compressed already
        saved = writeAll(set, zip);
        if (saved == 0) {
          zip.putNextEntry(new ZipEntry("empty")); // (older Android can't close a ZIP with nothing in it; it is deleted)
          zip.closeEntry();
        }
      }
      isDone = saved > 0 && !isCanceled;
    } finally {
      if (target != null) {
        if (isDone) {
          final ContentValues values = new ContentValues();
          values.put(MediaStore.MediaColumns.IS_PENDING, 0);
          resolver.update(target, values, null, null);
        } else {
          resolver.delete(target, null, null);
        }
      }
    }
    if (isCanceled) {
      return null;
    }
    if (!isDone) {
      return Lang.getString(R.string.XgramStickerZipFailed);
    }
    if (saved < set.stickers.length) {
      saveOnOldAndroid(file, name);
      return Lang.getString(R.string.XgramStickerZipPartly, name, saved, set.stickers.length);
    }
    return saveOnOldAndroid(file, name) ? null : Lang.getString(R.string.XgramStickerZipDone, name);
  }

  /** Android 9 and older: it may ask for a permission first, and Android's own notification says when the file is there. */
  private static boolean saveOnOldAndroid (@Nullable File file, String name) {
    if (file == null) {
      return false;
    }
    UI.post(() -> TD.saveToDownloads(file, ZIP_TYPE, name));
    return true;
  }

  @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
  private static Uri newDownload (ContentResolver resolver, String name) throws IOException {
    final ContentValues values = new ContentValues();
    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
    values.put(MediaStore.MediaColumns.MIME_TYPE, ZIP_TYPE);
    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
    values.put(MediaStore.MediaColumns.IS_PENDING, 1); // other apps see it once it is whole
    final Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
    if (uri == null) {
      throw new IOException("No place in Downloads");
    }
    return uri;
  }

  /** How many went in. */
  @WorkerThread
  private int writeAll (TdApi.StickerSet set, ZipOutputStream zip) throws IOException {
    final TdApi.Sticker[] stickers = set.stickers;
    final String number = "%0" + Math.max(2, Integer.toString(stickers.length).length()) + "d";
    final byte[] buffer = new byte[64 * 1024];
    int saved = 0, asked = 0;
    for (int i = 0; i < stickers.length && !isCanceled; i++) {
      final int position = i + 1;
      UI.post(() -> showProgress(Lang.getString(R.string.XgramStickerZipProgress, position, stickers.length)));
      for (; asked < Math.min(stickers.length, i + 1 + AHEAD); asked++) {
        if (asked > i) {
          tdlib.send(new TdApi.DownloadFile(stickers[asked].sticker.id, TdlibFilesManager.PRIORITY_USER_REQUEST_SHARE, 0, 0, false), (ok, error) -> { });
        }
      }
      final TdApi.File downloaded = call(new TdApi.DownloadFile(stickers[i].sticker.id, TdlibFilesManager.PRIORITY_USER_REQUEST_SHARE, 0, 0, true));
      if (isCanceled || downloaded == null || !TD.isFileLoadedAndExists(downloaded)) {
        continue; // told at the end
      }
      // Read first: a file that can't be read leaves no half entry behind
      try (InputStream in = new FileInputStream(downloaded.local.path)) {
        zip.putNextEntry(new ZipEntry(String.format(Locale.US, number, position) + extension(stickers[i])));
        int count;
        while ((count = in.read(buffer)) != -1) {
          zip.write(buffer, 0, count);
        }
        zip.closeEntry();
        saved++;
      }
    }
    return saved;
  }

  private static String extension (TdApi.Sticker sticker) {
    return sticker.format instanceof TdApi.StickerFormatTgs ? ".tgs" : sticker.format instanceof TdApi.StickerFormatWebm ? ".webm" : ".webp";
  }

  /** The pack's title, without what a file's name can't have. */
  private static String fileName (TdApi.StickerSet set) {
    String name = set.title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").trim();
    if (name.length() > 80) {
      name = name.substring(0, Character.isHighSurrogate(name.charAt(79)) ? 79 : 80).trim();
    }
    if (name.isEmpty() || name.startsWith(".")) {
      name = set.name;
    }
    return name + ".zip";
  }

  /** Waits for TDLib's answer: null for an error, a cancel, or none for a minute while connected. */
  @Nullable
  @WorkerThread
  private <T extends TdApi.Object> T call (TdApi.Function<T> function) {
    final CountDownLatch latch = new CountDownLatch(1);
    final AtomicReference<T> answer = new AtomicReference<>();
    tdlib.send(function, (result, error) -> {
      if (error != null) {
        Log.w("XGram: sticker pack as ZIP: %s", TD.toErrorString(error));
      }
      answer.set(result);
      latch.countDown();
    });
    long waited = 0;
    try {
      while (!latch.await(WAIT_SLICE_MS, TimeUnit.MILLISECONDS)) {
        if (isCanceled || tdlib.isConnected() && (waited += WAIT_SLICE_MS) >= STALL_MS) {
          return null;
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
    return answer.get();
  }
}
