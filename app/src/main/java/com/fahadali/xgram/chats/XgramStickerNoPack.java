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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibFilesManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicInteger;

import me.vkryl.core.lambda.RunnableData;

/**
 * XGram: a sticker sent without its pack. Telegram keeps the pack with the sticker's file, so the sticker goes as a new
 * file with nothing about a pack: a copy, because TDLib knows its own downloaded file and would send the old one again.
 * Always (Stickers and emoji › Hide the pack of stickers you send), or once from the menu of a held sticker.
 */
public final class XgramStickerNoPack {
  private static final long KEEP_COPIES_MS = 24 * 60 * 60 * 1000L; // long enough for a slow upload or no connection
  private static final AtomicInteger number = new AtomicInteger();

  /** The sticker being sent right now goes without its pack, whatever the setting says. Main thread only. */
  private static boolean once;

  private XgramStickerNoPack () { }

  /** What {@code send} sends goes without its pack. */
  @UiThread
  public static void once (@NonNull Runnable send) {
    once = true;
    try {
      send.run();
    } finally {
      once = false;
    }
  }

  @UiThread
  public static boolean applies (@NonNull TdApi.Sticker sticker) {
    return sticker.setId != 0 && isSticker(sticker) && (once || XgramSettings.instance().stickersWithoutPack());
  }

  /** Whether the menu of a held sticker offers it: not when that is what sending does anyway. */
  public static boolean canOffer (@Nullable TdApi.Sticker sticker) {
    return sticker != null && sticker.setId != 0 && isSticker(sticker) && !XgramSettings.instance().stickersWithoutPack();
  }

  private static boolean isSticker (TdApi.Sticker sticker) {
    return sticker.fullType instanceof TdApi.StickerFullTypeRegular;
  }

  /**
   * {@code after} gets what to send on the main thread, null when the file can't be had: before this returns when the
   * sticker is on the phone already, otherwise once it is downloaded (a list shows only the small picture of still ones).
   */
  @UiThread
  public static void make (@NonNull Tdlib tdlib, @NonNull TdApi.Sticker sticker, @Nullable String emoji, @NonNull RunnableData<TdApi.InputMessageSticker> after) {
    final TdApi.InputMessageSticker now = makeNow(sticker, emoji);
    if (now != null) {
      after.runWithData(now);
      return;
    }
    tdlib.send(new TdApi.DownloadFile(sticker.sticker.id, TdlibFilesManager.PRIORITY_USER_REQUEST_DOWNLOAD, 0, 0, true), (file, error) -> {
      if (error != null) {
        Log.w("XGram: sticker without its pack: %s", TD.toErrorString(error));
      }
      final TdApi.InputMessageSticker content = file != null && TD.isFileLoadedAndExists(file) ? copy(sticker, file.local.path, emoji) : null;
      UI.post(() -> after.runWithData(content));
    });
  }

  @Nullable
  private static TdApi.InputMessageSticker makeNow (@NonNull TdApi.Sticker sticker, @Nullable String emoji) {
    return TD.isFileLoadedAndExists(sticker.sticker) ? copy(sticker, sticker.sticker.local.path, emoji) : null;
  }

  @Nullable
  private static TdApi.InputMessageSticker copy (TdApi.Sticker sticker, String path, @Nullable String emoji) {
    final File folder = new File(AppContext.get().getCacheDir(), "xgram_stickers");
    try {
      if (!folder.isDirectory() && !folder.mkdirs()) {
        throw new IOException("No folder");
      }
      removeOld(folder);
      // The extension is how TDLib tells an animated or a video sticker from a still one
      final File file = new File(folder, System.currentTimeMillis() + "_" + number.incrementAndGet() + extension(sticker));
      try (InputStream in = new FileInputStream(path); OutputStream out = new FileOutputStream(file)) {
        final byte[] buffer = new byte[16 * 1024];
        int count;
        while ((count = in.read(buffer)) != -1) {
          out.write(buffer, 0, count);
        }
      }
      return new TdApi.InputMessageSticker(new TdApi.InputSticker(TD.createInputFile(file.getPath()), null, sticker.width, sticker.height), emoji != null && !emoji.isEmpty() ? emoji : sticker.emoji);
    } catch (Throwable t) {
      Log.w("XGram: cannot copy a sticker", t);
      return null;
    }
  }

  private static void removeOld (File folder) {
    final File[] files = folder.listFiles();
    if (files != null) {
      final long before = System.currentTimeMillis() - KEEP_COPIES_MS;
      for (File file : files) {
        if (file.lastModified() < before && !file.delete()) {
          Log.w("XGram: an old sticker copy stays");
        }
      }
    }
  }

  private static String extension (TdApi.Sticker sticker) {
    return sticker.format instanceof TdApi.StickerFormatTgs ? ".tgs" : sticker.format instanceof TdApi.StickerFormatWebm ? ".webm" : ".webp";
  }
}
