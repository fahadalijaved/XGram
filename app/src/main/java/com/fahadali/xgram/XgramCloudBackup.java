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
package com.fahadali.xgram;

import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import me.vkryl.leveldb.LevelDB;

/**
 * XGram settings in Saved Messages: one file ("XGram settings.xgram", caption #xgramsettings) that XGram keeps up to
 * date while "Back up to Saved Messages" is on (when the app goes to the background and the settings changed; the
 * same message is replaced, so there is only ever one). After logging in on a phone where XGram never looked yet, it
 * looks for that file and offers to restore it, so a new phone is set up without carrying a settings file around.
 * The setting itself is in the backup, so it stays on after a restore.
 */
public final class XgramCloudBackup {
  private XgramCloudBackup () { }

  public static final String MARKER = "#xgramsettings";
  private static final String FILE_NAME = "XGram settings" + XgramBackupFile.EXTENSION;
  private static final String KEY_HASH = "xgram_cloud_hash_";
  private static final String KEY_MESSAGE = "xgram_cloud_msg_";
  private static final String KEY_CHECKED = "xgram_cloud_checked_";
  private static final String KEY_TIME = "xgram_cloud_time_";

  // When this phone last backed up (shown under Back up now)

  private static final java.util.List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();

  public static void addListener (Runnable listener) {
    listeners.add(listener);
  }

  public static void removeListener (Runnable listener) {
    listeners.remove(listener);
  }

  /** This phone's name ("Galaxy Z Fold6"), or its model. */
  public static String deviceName () {
    try {
      String name = android.provider.Settings.Global.getString(AppContext.get().getContentResolver(), "device_name");
      if (name != null && !name.trim().isEmpty()) {
        return name.trim();
      }
    } catch (Throwable ignored) { }
    return android.os.Build.MODEL;
  }

  /** "Last backup: today at 2:26, from Galaxy Z Fold6", or that this phone hasn't backed up yet. */
  public static String lastBackupText (@Nullable Tdlib tdlib) {
    long time = tdlib != null ? pmc().getLong(KEY_TIME + tdlib.myUserId(), 0) : 0;
    if (time == 0) {
      return Lang.getString(R.string.XgramCloudBackupNever);
    }
    return Lang.getString(R.string.XgramCloudBackupLast, Lang.getRelativeTimestamp(time, java.util.concurrent.TimeUnit.SECONDS), deviceName());
  }

  private static LevelDB pmc () {
    return Settings.instance().pmc();
  }

  // Backing up

  private static volatile boolean busy;

  /** The app went to the background: backs up when it's on and the settings changed. */
  public static void onAppPaused () {
    if (!XgramSettings.instance().cloudBackup()) {
      return;
    }
    Tdlib tdlib = TdlibManager.instance().current();
    if (tdlib != null && tdlib.isAuthorized()) {
      backUp(tdlib, false);
    }
  }

  /** Backs up now; {@code manual} says how it went and sends even when nothing changed. */
  public static void backUp (Tdlib tdlib, boolean manual) {
    if (busy) {
      return;
    }
    busy = true;
    Background.instance().post(() -> {
      final String json;
      try {
        json = XgramBackup.export();
      } catch (Throwable t) {
        Log.w("Cloud backup: export failed", t);
        busy = false;
        return;
      }
      final long userId = tdlib.myUserId();
      final String hash = Integer.toHexString(json.hashCode()) + "_" + json.length();
      if (!manual && hash.equals(pmc().getString(KEY_HASH + userId, null))) {
        busy = false;
        return;
      }
      final File file;
      try {
        File dir = new File(AppContext.get().getCacheDir(), "xgram_cloud_" + System.currentTimeMillis());
        if (!dir.mkdirs()) {
          throw new java.io.IOException("Cannot create " + dir);
        }
        file = new File(dir, FILE_NAME);
        try (OutputStream out = new FileOutputStream(file)) {
          out.write(json.getBytes(StandardCharsets.UTF_8));
        }
      } catch (Throwable t) {
        Log.w("Cloud backup: write failed", t);
        busy = false;
        return;
      }
      final long chatId = tdlib.selfChatId();
      TdApi.InputMessageContent content = new TdApi.InputMessageDocument(
        new TdApi.InputDocument(new TdApi.InputFileLocal(file.getAbsolutePath()), null, true),
        new TdApi.FormattedText(Lang.getString(R.string.XgramCloudBackupCaption, MARKER, deviceName()), null)
      );
      final Runnable send = () -> {
        TdApi.MessageSendOptions options = new TdApi.MessageSendOptions(null, true, true, false, false, 0, false, null, 0, 0, false);
        tdlib.send(new TdApi.SendMessage(chatId, null, null, options, null, content), (message, error) -> done(tdlib, hash, message != null ? message.id : 0, error, manual));
      };
      find(tdlib, existing -> {
        if (existing != null) {
          // the same message, its file replaced; a new one when it can't be edited (too old, say)
          tdlib.send(new TdApi.EditMessageMedia(chatId, existing.id, null, content), (message, error) -> {
            if (error != null) {
              send.run();
            } else {
              done(tdlib, hash, message.id, null, manual);
            }
          });
        } else {
          send.run();
        }
      });
    });
  }

  private static void done (Tdlib tdlib, String hash, long messageId, @Nullable TdApi.Error error, boolean manual) {
    busy = false;
    if (error != null) {
      Log.w("Cloud backup: %s", error.message);
      if (manual) {
        UI.showToast(Lang.getString(R.string.XgramCloudBackupFailed), Toast.LENGTH_LONG);
      }
      return;
    }
    pmc().putString(KEY_HASH + tdlib.myUserId(), hash);
    pmc().putLong(KEY_TIME + tdlib.myUserId(), System.currentTimeMillis() / 1000L);
    UI.post(() -> {
      for (Runnable listener : listeners) {
        listener.run();
      }
    });
    if (messageId != 0) {
      pmc().putLong(KEY_MESSAGE + tdlib.myUserId(), messageId);
    }
    if (manual) {
      UI.showToast(Lang.getString(R.string.XgramCloudBackupDone), Toast.LENGTH_SHORT);
    }
  }

  private interface FoundCallback {
    void onFound (@Nullable TdApi.Message message);
  }

  /** The newest settings file in Saved Messages, or null. */
  private static void find (Tdlib tdlib, FoundCallback callback) {
    long chatId = tdlib.selfChatId();
    tdlib.send(new TdApi.CreatePrivateChat(tdlib.myUserId(), true), (chat, chatError) ->
      tdlib.send(new TdApi.SearchChatMessages(chatId, null, MARKER, null, 0, 0, 10, new TdApi.SearchMessagesFilterDocument()), (found, error) -> {
        TdApi.Message result = null;
        if (found != null) {
          for (TdApi.Message message : found.messages) {
            if (message.content instanceof TdApi.MessageDocument && XgramBackupFile.isBackupName(((TdApi.MessageDocument) message.content).document.fileName)) {
              if (result == null || message.date > result.date || (message.editDate > result.date)) {
                result = message;
              }
            }
          }
        }
        callback.onFound(result);
      })
    );
  }

  // Restoring

  /**
   * Once per account on this phone (after logging in): a settings file in Saved Messages that this phone didn't
   * write is offered for restoring.
   */
  public static void checkRestore (@Nullable ViewController<?> context) {
    if (context == null) {
      return;
    }
    Tdlib tdlib = context.tdlib();
    if (tdlib == null || !tdlib.isAuthorized()) {
      return;
    }
    long userId = tdlib.myUserId();
    if (userId == 0 || pmc().getBoolean(KEY_CHECKED + userId, false)) {
      return;
    }
    pmc().putBoolean(KEY_CHECKED + userId, true);
    if (pmc().getLong(KEY_TIME + userId, 0) != 0) {
      // this phone backed up itself, so the file there is its own (a sent message's id changes once it's delivered,
      // so the id alone doesn't tell)
      return;
    }
    final long ownMessageId = pmc().getLong(KEY_MESSAGE + userId, 0);
    find(tdlib, message -> {
      if (message == null || message.id == ownMessageId) {
        return;
      }
      // One window at a time: after the welcome card and the like
      UI.post(() -> XgramPrompts.whenClear(context, clear -> {
        if (clear) {
          offer(context, tdlib, message);
        } else {
          pmc().remove(KEY_CHECKED + userId); // asked at the next start
        }
      }));
    });
  }

  private static void offer (ViewController<?> context, Tdlib tdlib, TdApi.Message message) {
    if (context.isDestroyed()) {
      return;
    }
    String date = Lang.getRelativeTimestamp(Math.max(message.date, message.editDate), java.util.concurrent.TimeUnit.SECONDS);
    context.showOptions(Lang.getString(R.string.XgramCloudRestoreInfo, date),
      new int[] {R.id.btn_xgramCloudRestore, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramCloudRestore), Lang.getString(R.string.XgramCloudRestoreNotNow)},
      new int[] {ViewController.OptionColor.BLUE, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_cloud_download_24, R.drawable.baseline_cancel_24},
      (itemView, id) -> {
        if (id == R.id.btn_xgramCloudRestore) {
          restore(tdlib, message, true);
        }
        return true;
      });
  }

  /** Restore from Saved Messages (the Backup page's row): the newest settings file there. */
  public static void restoreLatest (Tdlib tdlib) {
    find(tdlib, message -> UI.post(() -> {
      if (message == null) {
        UI.showToast(R.string.XgramCloudRestoreNone, Toast.LENGTH_LONG);
      } else {
        restore(tdlib, message, false);
      }
    }));
  }

  private static void restore (Tdlib tdlib, TdApi.Message message, boolean confirmed) {
    TdApi.Document document = ((TdApi.MessageDocument) message.content).document;
    tdlib.send(new TdApi.DownloadFile(document.document.id, 32, 0, 0, true), (file, error) -> {
      if (file == null || file.local == null || !file.local.isDownloadingCompleted) {
        UI.post(() -> UI.showToast(R.string.XgramCloudBackupFailed, Toast.LENGTH_LONG));
        return;
      }
      // imports and restarts; asks first unless the offer already did
      XgramBackupFile.importFile(new File(file.local.path), document.fileName, confirmed);
    });
  }
}
