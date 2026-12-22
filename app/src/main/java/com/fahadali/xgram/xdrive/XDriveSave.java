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
package com.fahadali.xgram.xdrive;

import android.util.SparseArray;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.activity.XgramActivityUndoBar;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramSnackbar;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.List;

/**
 * Save with XDrive on: at once, without a question. A message with a clear topic (receipts, code, places… the rules
 * Organize uses) goes into that folder while Sort new saves is on, anything else in none; the message that says so has
 * a button to pick the folder (another one, a new one, or none).
 */
public final class XDriveSave {
  private XDriveSave () { }

  public interface Saver {
    /** Copies the messages to Saved Messages; {@code onCopies} gets the copies (their temporary ids), null on error. */
    void save (Callback onCopies);
  }

  public interface Callback {
    void onCopies (@Nullable TdApi.Messages copies);
  }

  public interface FolderCallback {
    /** The folder picked, or null for none. */
    void onFolder (@Nullable XDriveIndex.Folder folder);
  }

  public static void save (ViewController<?> c, TdApi.Message source, Saver saver) {
    final Tdlib tdlib = c.tdlib();
    final XDriveIndex index = XDriveIndex.of(tdlib);
    index.load(() -> {
      final int before = index.folders().size();
      final XDriveIndex.Folder folder = topicFolder(index, source);
      copyInto(c, index, saver, folder, index.folders().size() > before);
    }, () -> copyInto(c, index, saver, null, false)); // the folders can't be read now: saved all the same, in none
  }

  /** The folder of the message's topic (made when there is none yet) while Sort new saves is on, else null. */
  @Nullable
  private static XDriveIndex.Folder topicFolder (XDriveIndex index, TdApi.Message source) {
    if (!XgramSettings.instance().xdriveAutoSort()) {
      return null;
    }
    final XDriveTopic topic = XDriveRules.INSTANCE.topicOf(source, XDriveItems.INSTANCE.kindOf(source));
    if (topic == null) {
      return null;
    }
    final String name = Lang.getString(topic.getTitle());
    final XDriveIndex.Folder folder = index.findFolderByName(name);
    return folder != null ? folder : index.createFolder(name, topic.getIcon());
  }

  private static void copyInto (ViewController<?> c, XDriveIndex index, Saver saver, @Nullable XDriveIndex.Folder folder, boolean isNewFolder) {
    saver.save(copies -> UI.post(() -> {
      if (copies == null) {
        // The saver showed the error; a folder made for this alone goes again
        if (isNewFolder && folder != null && index.count(folder.id) == 0) {
          index.deleteFolder(folder.id);
        }
        return;
      }
      final long[] ids = new long[copies.messages != null ? copies.messages.length : 0];
      for (int i = 0; i < ids.length; i++) {
        ids[i] = copies.messages[i] != null ? copies.messages[i].id : 0;
      }
      if (folder != null) {
        index.setFolderWhenSent(ids, folder.id);
      }
      saved(c, index, ids, folder, isNewFolder);
    }));
  }

  /**
   * A share into XDrive from another app. Expressive design sends it at once and offers the folder after ({@link #shared});
   * the classic one, whose main screen has no such bar, asks first.
   */
  public static void share (ViewController<?> c, FolderCallback callback) {
    final XDriveIndex index = XDriveIndex.of(c.tdlib());
    index.load(() -> {
      if (c.isDestroyed()) {
        return;
      }
      if (XgramExpressive.isEnabled() || index.folders().isEmpty()) {
        callback.onFolder(null);
      } else {
        showFolders(c, Lang.getString(R.string.XgramXDriveSaveWhere), null, Lang.getString(R.string.XgramXDriveSaveUnsorted), R.drawable.baseline_bookmark_24, callback);
      }
    }, () -> {
      if (!c.isDestroyed()) {
        callback.onFolder(null);
      }
    });
  }

  /** After {@link #share}: the sent messages (their temporary ids) go into {@code folder} once posted. */
  public static void shared (ViewController<?> c, long[] tempIds, @Nullable XDriveIndex.Folder folder) {
    final XDriveIndex index = XDriveIndex.of(c.tdlib());
    if (folder != null) {
      index.setFolderWhenSent(tempIds, folder.id);
    }
    saved(c, index, tempIds, folder, false);
  }

  /** "Saved to XDrive" (in which folder), with a button for the folder. */
  private static void saved (ViewController<?> c, XDriveIndex index, long[] ids, @Nullable XDriveIndex.Folder folder, boolean isNewFolder) {
    final String text = folder != null ? Lang.getString(R.string.XgramXDriveSavedIn, folder.name) : Lang.getString(R.string.XgramSavedToSaved);
    final String action = Lang.getString(folder != null ? R.string.XgramXDriveSaveChange : R.string.XgramXDriveSaveFolder);
    final Runnable pick = () -> {
      if (c.isDestroyed() || !index.isLoaded()) {
        return;
      }
      showFolders(c, Lang.getString(R.string.XgramXDriveChooseFolder), folder != null ? folder.id : null,
        folder != null ? Lang.getString(R.string.XgramXDriveSaveUnsorted) : null, R.drawable.baseline_bookmark_24, picked -> {
          index.setFolderWhenSent(ids, picked != null ? picked.id : null);
          if (isNewFolder && (picked == null || !picked.id.equals(folder.id)) && index.count(folder.id) == 0) {
            index.deleteFolder(folder.id); // made for this save alone
          }
          UI.showToast(picked != null ? Lang.getString(R.string.XgramXDriveMovedTo, picked.name) : Lang.getString(R.string.XgramXDriveTakenOut), Toast.LENGTH_SHORT);
        });
    };
    if (XgramExpressive.isEnabled() ? XgramSnackbar.show(text, Toast.LENGTH_LONG, R.drawable.baseline_cloud_24, action, pick) : showClassic(c, text, action, pick)) {
      return;
    }
    UI.showToast(text, Toast.LENGTH_SHORT);
  }

  private static boolean showClassic (ViewController<?> c, String text, String action, Runnable onAction) {
    if (c.isDestroyed() || !(c instanceof MessagesController)) {
      return false;
    }
    return new XgramActivityUndoBar(c).show(text, action, onAction, 0, ((MessagesController) c).xgramMessageBoxHeight());
  }

  /**
   * The folders to pick from, each with its icon, a new one, and a way out of them ({@code none}, null: not offered).
   * Nothing runs when it is dismissed, nor for the folder it is in already ({@code current}).
   */
  static void showFolders (ViewController<?> c, @NonNull String title, @Nullable String current, @Nullable String none, int noneIcon, FolderCallback callback) {
    final XDriveIndex index = XDriveIndex.of(c.tdlib());
    final List<XDriveIndex.Folder> folders = index.folders();
    final int count = folders.size() + 1 + (none != null ? 1 : 0);
    final int[] ids = new int[count], colors = new int[count], icons = new int[count];
    final String[] titles = new String[count];
    final SparseArray<XDriveIndex.Folder> byId = new SparseArray<>();
    int i = 0;
    for (XDriveIndex.Folder folder : folders) {
      ids[i] = 1000 + i;
      titles[i] = folder.emoji != null ? folder.emoji + " " + folder.name : folder.name;
      colors[i] = ViewController.OptionColor.NORMAL;
      icons[i] = folder.id.equals(current) ? R.drawable.baseline_check_24 : XDriveIcons.INSTANCE.drawableOf(folder.icon);
      byId.put(ids[i], folder);
      i++;
    }
    ids[i] = R.id.btn_xgramXDriveNewFolder;
    titles[i] = Lang.getString(R.string.XgramXDriveNewFolder);
    colors[i] = ViewController.OptionColor.NORMAL;
    icons[i] = R.drawable.baseline_create_new_folder_24;
    i++;
    if (none != null) {
      ids[i] = R.id.btn_xgramXDriveSaveUnsorted;
      titles[i] = none;
      colors[i] = ViewController.OptionColor.NORMAL;
      icons[i] = noneIcon;
    }
    c.showOptions(title, ids, titles, colors, icons, (itemView, optionId) -> {
      if (optionId == R.id.btn_xgramXDriveNewFolder) {
        c.openInputAlert(Lang.getString(R.string.XgramXDriveNewFolder), Lang.getString(R.string.XgramXDriveFolderName), R.string.XgramXDriveCreate, R.string.Cancel, null, (inputView, result) -> {
          final String name = result.trim();
          if (name.isEmpty()) {
            return false;
          }
          final XDriveIndex.Folder folder = index.findFolderByName(name);
          callback.onFolder(folder != null ? folder : index.createFolder(name, XDriveIcons.INSTANCE.keyForName(name)));
          return true;
        }, true);
      } else if (optionId == R.id.btn_xgramXDriveSaveUnsorted) {
        callback.onFolder(null);
      } else {
        final XDriveIndex.Folder folder = byId.get(optionId);
        if (folder != null && !folder.id.equals(current)) {
          callback.onFolder(folder);
        }
      }
      return true;
    });
  }
}
