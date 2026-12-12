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

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.util.HapticMenuHelper;

import java.util.List;

/**
 * HD photos: Settings › Chats and messages › Send photos in HD sends photos up to 2560 px instead of 1280. The send
 * button's long-press menu (gallery and media viewer) sends one batch the other way: "Send in HD" when the setting is
 * off, "Send in standard quality" when it's on. The choice rides on each ImageGalleryFile (xgramHd) and
 * PhotoGenerationInfo.xgramForMessage turns it into the photo's size limit.
 */
public final class XgramPhotoHd {
  private XgramPhotoHd () { }

  /**
   * The attach sheet's HD switch (MediaLayout): every photo picked while it's open goes this way unless its own HD button
   * says otherwise; null = the setting. Cleared when the sheet closes.
   */
  public static volatile @Nullable Boolean sheetHd;

  /** Whether this photo goes in HD: its own button, else the sheet's switch, else the setting. */
  public static boolean isHd (ImageGalleryFile file) {
    if (file.xgramHd != null) {
      return file.xgramHd;
    }
    final Boolean sheet = sheetHd;
    return sheet != null ? sheet : XgramSettings.instance().photosHd();
  }

  /** True when every gallery photo of the batch goes in HD (videos don't count). */
  public static boolean allHd (@Nullable List<? extends ImageFile> files) {
    boolean any = false;
    if (files != null) {
      for (ImageFile file : files) {
        if (file instanceof ImageGalleryFile && !((ImageGalleryFile) file).isVideo()) {
          if (!isHd((ImageGalleryFile) file)) {
            return false;
          }
          any = true;
        }
      }
    }
    return any;
  }

  /** The sheet's switch: all selected photos (and the ones picked after) one way; their own buttons follow it. */
  public static void setSheetHd (boolean hd, @Nullable List<? extends ImageFile> selected) {
    sheetHd = hd;
    if (selected != null) {
      for (ImageFile file : selected) {
        if (file instanceof ImageGalleryFile) {
          ((ImageGalleryFile) file).xgramHd = null;
        }
      }
    }
  }

  /** True when the batch has at least one photo from the gallery (videos and found web images have no HD choice). */
  public static boolean hasPhotos (@Nullable List<? extends ImageFile> files) {
    if (files == null) {
      return false;
    }
    for (ImageFile file : files) {
      if (file instanceof ImageGalleryFile && !((ImageGalleryFile) file).isVideo()) {
        return true;
      }
    }
    return false;
  }

  /** Marks the batch's photos the other way than the setting. */
  public static void flip (@Nullable List<? extends ImageFile> files) {
    if (files == null) {
      return;
    }
    final boolean hd = !allHd(files);
    for (ImageFile file : files) {
      if (file instanceof ImageGalleryFile && !((ImageGalleryFile) file).isVideo()) {
        ((ImageGalleryFile) file).xgramHd = hd;
      }
    }
  }

  public static HapticMenuHelper.MenuItem menuItem (Runnable send) {
    final boolean hdNow = XgramSettings.instance().photosHd() && (sheetHd == null || sheetHd);
    return new HapticMenuHelper.MenuItem(R.id.btn_xgramSendHdToggle, Lang.getString(hdNow ? R.string.XgramSendInSd : R.string.XgramSendInHd), R.drawable.xgram_baseline_hd_24)
      .setOnClickListener((view, parentView, item) -> {
        send.run();
        return true;
      });
  }
}
