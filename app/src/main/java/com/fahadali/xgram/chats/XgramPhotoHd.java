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
    final boolean hd = !XgramSettings.instance().photosHd();
    for (ImageFile file : files) {
      if (file instanceof ImageGalleryFile && !((ImageGalleryFile) file).isVideo()) {
        ((ImageGalleryFile) file).xgramHd = hd;
      }
    }
  }

  public static HapticMenuHelper.MenuItem menuItem (Runnable send) {
    final boolean hdNow = XgramSettings.instance().photosHd();
    return new HapticMenuHelper.MenuItem(R.id.btn_xgramSendHdToggle, Lang.getString(hdNow ? R.string.XgramSendInSd : R.string.XgramSendInHd), R.drawable.xgram_baseline_hd_24)
      .setOnClickListener((view, parentView, item) -> {
        send.run();
        return true;
      });
  }
}
