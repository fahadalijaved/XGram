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

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.chats.XgramHiddenChats;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibFilesManager;

import java.util.HashSet;
import java.util.Set;

import tgx.td.ChatId;

/**
 * Data and storage › Save to the gallery by itself: a photo or video of a chat that has just been downloaded, by itself
 * or because you tapped it, is saved as its Save does it (into the gallery, or the folder picked for photos and videos).
 * Never from secret, hidden or locked chats, never what a chat doesn't let you save, never your own or what deletes itself.
 */
public final class XgramAutoSave {
  public static final int PRIVATE = 0, GROUPS = 1, CHANNELS = 2;
  public static final int OFF = 0, PHOTOS = 1, ALL = 2;

  private XgramAutoSave () { }

  public static String nameOf (int what) {
    return Lang.getString(what == ALL ? R.string.XgramAutoSaveAll : what == PHOTOS ? R.string.XgramAutoSavePhotos : R.string.Off);
  }

  private static final Set<String> saved = new HashSet<>();

  /** A message's file is on the phone now, and wasn't a moment ago. {@code fileType}: TdlibFilesManager.DOWNLOAD_FLAG_*. */
  public static void onDownloaded (Tdlib tdlib, @Nullable TdApi.File file, int fileType, long chatId, long messageId) {
    final boolean isPhoto = fileType == TdlibFilesManager.DOWNLOAD_FLAG_PHOTO;
    if ((!isPhoto && fileType != TdlibFilesManager.DOWNLOAD_FLAG_VIDEO) || file == null || chatId == 0 || messageId == 0 || !XgramSettings.instance().autoSaves()) {
      return;
    }
    final TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null || chat.hasProtectedContent || ChatId.isSecret(chatId) || XgramHiddenChats.isHidden(tdlib, chatId) || tdlib.hasPasscode(chatId)) {
      return;
    }
    final int kind = tdlib.isChannel(chatId) ? CHANNELS : ChatId.isPrivate(chatId) ? PRIVATE : GROUPS;
    final int what = XgramSettings.instance().autoSave(kind);
    if (what == OFF || (what == PHOTOS && !isPhoto)) {
      return;
    }
    tdlib.send(new TdApi.GetMessageLocally(chatId, messageId), (message, error) -> {
      if (message == null || message.isOutgoing || !message.canBeSaved || message.selfDestructType != null || message.sendingState != null) {
        return;
      }
      final TD.DownloadedFile downloaded = TD.getDownloadedFile(tdlib, message);
      if (downloaded == null) {
        return; // a smaller size of the photo: the big one comes when it's opened
      }
      synchronized (saved) {
        if (!saved.add(chatId + "_" + messageId)) {
          return;
        }
      }
      Background.instance().post(() -> TD.xgramSaveQuietly(downloaded));
    });
  }
}
