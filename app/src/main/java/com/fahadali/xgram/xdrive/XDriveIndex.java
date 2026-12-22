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

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.json.JSONObject;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * XDrive's folders: one small JSON file in Saved Messages ({@link #FILE_NAME}, caption tagged {@link #TAG}) mapping
 * message ids to folders. Telegram doesn't let anyone edit a forward, so tags can't live on the messages themselves;
 * the file is edited in place (EditMessageMedia: no time limit in Saved Messages) and other devices reload it when it
 * changes. One instance per account; UI thread only.
 */
public final class XDriveIndex implements MessageListener {
  public static final String FILE_NAME = "xdrive-folders.json";
  public static final String TAG = "#xdrivefolders";
  private static final long SAVE_DELAY_MS = 1200L, SAVE_RETRY_MS = 60_000L;

  public interface Listener {
    void onIndexChanged ();
  }

  public static final class Folder {
    public final String id;
    public String name;
    /** An emoji the user gave the folder, or null. */
    @Nullable
    public String emoji;
    /** The folder's icon (a key of XDriveIcons), or null: the folder icon. */
    @Nullable
    public String icon;

    Folder (String id, String name, @Nullable String emoji, @Nullable String icon) {
      this.id = id;
      this.name = name;
      this.emoji = emoji;
      this.icon = icon;
    }
  }

  private static final SparseArray<XDriveIndex> indexes = new SparseArray<>();

  public static XDriveIndex of (Tdlib tdlib) {
    XDriveIndex index = indexes.get(tdlib.id());
    if (index == null || index.tdlib != tdlib || index.userId != tdlib.myUserId()) {
      if (index != null) {
        index.release();
      }
      index = new XDriveIndex(tdlib);
      indexes.put(tdlib.id(), index);
    }
    return index;
  }

  /** TDLib thread: the account in this slot logged out. */
  public static void forgetAccount (int accountId) {
    UI.post(() -> {
      XDriveIndex index = indexes.get(accountId);
      if (index != null) {
        indexes.remove(accountId);
        index.release();
      }
      Background.instance().post(() -> {
        File[] files = localDir().listFiles((dir, name) -> name.startsWith("a" + accountId + "_"));
        if (files != null) {
          for (File file : files) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
          }
        }
      });
    });
  }

  private final Tdlib tdlib;
  private final long userId, chatId;
  private final List<Folder> folders = new ArrayList<>();
  private final LinkedHashMap<Long, String> items = new LinkedHashMap<>();
  /** Copies on their way to Saved Messages: the folder they go into once they have their id. */
  private final Map<Long, String> pending = new HashMap<>();
  /** The ids that messages sent lately got, by their temporary ones: a folder picked just after goes to the right one. */
  private final Map<Long, Long> sentAs = new LinkedHashMap<Long, Long>() {
    @Override
    protected boolean removeEldestEntry (Map.Entry<Long, Long> eldest) {
      return size() > 200;
    }
  };
  private final List<Listener> listeners = new ArrayList<>();
  private static final class Waiting {
    final Runnable after;
    final @Nullable Runnable onFailed;

    Waiting (Runnable after, @Nullable Runnable onFailed) {
      this.after = after;
      this.onFailed = onFailed;
    }
  }

  private final List<Waiting> waiting = new ArrayList<>();
  /** The folders are known (from this phone's copy or from the file). Until then nothing is changed and nothing is saved. */
  private boolean loaded;
  /** The file in Saved Messages is being looked for or read. */
  private boolean loading;
  private boolean loadFailed;
  private boolean savePosted, saving, saveAgain, indexSending;
  /** There are changes the file doesn't have yet; kept with this phone's copy, so they are saved after a restart too. */
  private boolean dirty;
  private int changes;
  private long indexMessageId;
  /** The file {@link #folders} and {@link #items} were read from or saved to (its unique id): the same one needs no reading. */
  private @Nullable String indexFileId;
  /** The newest message Organize with AI has read (it is done up to there), 0: never organized. */
  private long organizedUpTo;
  private int counter;

  private XDriveIndex (Tdlib tdlib) {
    this.tdlib = tdlib;
    this.userId = tdlib.myUserId();
    this.chatId = tdlib.selfChatId();
    if (chatId != 0) {
      tdlib.listeners().subscribeToMessageUpdates(chatId, this);
    }
  }

  private void release () {
    if (chatId != 0) {
      tdlib.listeners().unsubscribeFromMessageUpdates(chatId, this);
    }
    listeners.clear();
  }

  public void addListener (Listener listener) {
    if (!listeners.contains(listener)) {
      listeners.add(listener);
    }
  }

  public void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  private void notifyChanged () {
    for (Listener listener : new ArrayList<>(listeners)) {
      listener.onIndexChanged();
    }
  }

  public boolean isLoaded () {
    return loaded;
  }

  /** The folders couldn't be read and this phone has no copy: {@link #load} tries again. */
  public boolean isFailed () {
    return !loaded && loadFailed;
  }

  /** The index message itself (left out of XDrive's lists). */
  public boolean isIndexMessage (long messageId) {
    return messageId != 0 && messageId == indexMessageId;
  }

  public static boolean isIndexDocument (@Nullable TdApi.Message message) {
    return message != null && message.content != null && message.content.getConstructor() == TdApi.MessageDocument.CONSTRUCTOR &&
      FILE_NAME.equals(((TdApi.MessageDocument) message.content).document.fileName);
  }

  // Loading

  /** Reads the index once (later calls run {@code after} at once); when it can't be read, a toast says so. */
  public void load (@Nullable Runnable after) {
    load(after, after == null ? null : () -> UI.showToast(R.string.XgramXDriveLoadFailed, android.widget.Toast.LENGTH_SHORT));
  }

  /**
   * This phone's copy first, at once and offline too, then the file in Saved Messages (another device may have changed
   * it). Without a copy, a file that can't be read is a failure ({@code onFailed}), never "no folders": that was saved
   * over the real ones.
   */
  public void load (@Nullable Runnable after, @Nullable Runnable onFailed) {
    if (loaded) {
      if (after != null) {
        after.run();
      }
      return;
    }
    if (after != null) {
      waiting.add(new Waiting(after, onFailed));
    }
    if (loading || chatId == 0) {
      return;
    }
    loading = true;
    loadFailed = false;
    final File local = localFile();
    Background.instance().post(() -> {
      final String copy = local.exists() ? readFile(local.getPath()) : null;
      UI.post(() -> {
        if (copy != null && readLocal(copy)) {
          opened();
        }
        findAndRead();
      });
    });
  }

  private void opened () {
    loaded = true;
    loadFailed = false;
    List<Waiting> list = new ArrayList<>(waiting);
    waiting.clear();
    for (Waiting one : list) {
      one.after.run();
    }
    notifyChanged();
  }

  private void findAndRead () {
    tdlib.send(new TdApi.SearchChatMessages(chatId, null, TAG, null, 0, 0, 20, new TdApi.SearchMessagesFilterDocument()), (found, error) -> {
      if (found == null) {
        UI.post(this::readFailed);
        return;
      }
      TdApi.Message newest = null;
      for (TdApi.Message message : found.messages) {
        if (message != null && message.isOutgoing && isIndexDocument(message) && (newest == null || message.id > newest.id)) {
          newest = message;
        }
      }
      if (newest == null) {
        UI.post(this::nothingFound);
        return;
      }
      final long messageId = newest.id;
      final TdApi.File file = ((TdApi.MessageDocument) newest.content).document.document;
      UI.post(() -> {
        if (loaded && dirty) {
          // This phone has changes the file doesn't: they go over it
          loading = false;
          indexMessageId = messageId;
          save();
          return;
        }
        if (loaded && messageId == indexMessageId && file.remote.uniqueId.equals(indexFileId)) {
          loading = false; // the copy is that very file
          return;
        }
        tdlib.send(new TdApi.DownloadFile(file.id, 32, 0, 0, true), (downloaded, downloadError) -> {
          final String json = downloaded != null && downloaded.local.isDownloadingCompleted ? readFile(downloaded.local.path) : null;
          UI.post(() -> {
            if (json != null) {
              finishRead(messageId, file.remote.uniqueId, json);
            } else {
              readFailed();
            }
          });
        });
      });
    });
  }

  private void finishRead (long messageId, String fileId, String json) {
    loading = false;
    if (dirty) {
      // Changed meanwhile: what the user did here stays
      indexMessageId = messageId;
      save();
      return;
    }
    if (!parse(json)) {
      // Damaged: that file is left as it is, the next change writes a new one
      indexMessageId = 0;
      indexFileId = null;
      if (!loaded) {
        opened();
      }
      return;
    }
    indexMessageId = messageId;
    indexFileId = fileId;
    writeLocal();
    if (loaded) {
      notifyChanged();
    } else {
      opened();
    }
  }

  /** Saved Messages has no folders file (the search answered). */
  private void nothingFound () {
    loading = false;
    if (!loaded) {
      indexMessageId = 0;
      opened();
      return;
    }
    final long known = indexMessageId;
    if (known == 0) {
      if (dirty) {
        save();
      }
      return;
    }
    // This phone knows one: the search may not have it yet, or it was deleted on another device
    tdlib.send(new TdApi.GetMessage(chatId, known), (message, error) -> UI.post(() -> {
      if (message == null && error != null && error.code == 404 && indexMessageId == known) {
        indexMessageId = 0;
        indexFileId = null;
      }
      if (dirty) {
        save();
      }
    }));
  }

  private void readFailed () {
    loading = false;
    if (loaded) {
      if (dirty) {
        save();
      }
      return; // what this phone has stays
    }
    loadFailed = true;
    List<Waiting> list = new ArrayList<>(waiting);
    waiting.clear();
    for (Waiting one : list) {
      if (one.onFailed != null) {
        one.onFailed.run();
      }
    }
    notifyChanged();
  }

  // This phone's copy: the index as last read or changed, and whether the file in Saved Messages has it

  private static File localDir () {
    return new File(AppContext.get().getFilesDir(), "xdrive");
  }

  private File localFile () {
    return new File(localDir(), "a" + tdlib.id() + "_" + userId + ".json");
  }

  private boolean readLocal (String copy) {
    try {
      JSONObject root = new JSONObject(copy);
      if (!parse(root.getString("index"))) {
        return false;
      }
      indexMessageId = root.optLong("message", 0);
      String fileId = root.optString("file", "");
      indexFileId = fileId.isEmpty() ? null : fileId;
      dirty = root.optBoolean("dirty", false);
      final JSONObject unsent = root.optJSONObject("pending");
      if (unsent != null) {
        for (Iterator<String> keys = unsent.keys(); keys.hasNext(); ) {
          final String key = keys.next();
          pending.putIfAbsent(Long.parseLong(key), unsent.getString(key));
        }
      }
      return true;
    } catch (Throwable t) {
      Log.w("XDrive: this phone's copy of the folders is damaged", t);
      return false;
    }
  }

  private void writeLocal () {
    final String json = toJson();
    if (json == null) {
      return;
    }
    final String copy;
    try {
      copy = new JSONObject().put("index", json).put("message", indexSending ? 0 : indexMessageId).put("file", indexFileId != null ? indexFileId : "").put("dirty", dirty).put("pending", pendingJson()).toString();
    } catch (Throwable t) {
      return;
    }
    final File file = localFile();
    Background.instance().post(() -> {
      File dir = file.getParentFile();
      if (dir == null || (!dir.exists() && !dir.mkdirs())) {
        return;
      }
      File temp = new File(dir, file.getName() + ".tmp");
      try (FileOutputStream out = new FileOutputStream(temp)) {
        out.write(copy.getBytes(StandardCharsets.UTF_8));
        out.getFD().sync();
      } catch (Throwable t) {
        Log.w("XDrive: cannot write this phone's copy of the folders", t);
        return;
      }
      if (!temp.renameTo(file)) {
        Log.w("XDrive: cannot replace this phone's copy of the folders");
      }
    });
  }

  /** The folders of what couldn't be sent yet: only this phone needs them, so they aren't in the file. */
  private JSONObject pendingJson () throws org.json.JSONException {
    final JSONObject map = new JSONObject();
    for (Map.Entry<Long, String> entry : pending.entrySet()) {
      map.put(String.valueOf(entry.getKey()), entry.getValue());
    }
    return map;
  }

  /** {@link #pending} changed. */
  private void pendingChanged () {
    if (loaded) {
      writeLocal(); // never over a copy that wasn't read
    }
    notifyChanged();
  }

  @Nullable
  private static String readFile (String path) {
    try (java.io.FileInputStream in = new java.io.FileInputStream(path)) {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      byte[] buffer = new byte[8192];
      int count;
      while ((count = in.read(buffer)) != -1) {
        out.write(buffer, 0, count);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    } catch (Throwable t) {
      Log.w("XDrive: cannot read the folders file", t);
      return null;
    }
  }

  /** Takes over the folders in {@code json}; false: it is damaged, and what there was stays. */
  private boolean parse (String json) {
    final List<Folder> newFolders = new ArrayList<>();
    final LinkedHashMap<Long, String> newItems = new LinkedHashMap<>();
    final long newOrganizedUpTo;
    try {
      JSONObject root = new JSONObject(json);
      final java.util.HashSet<String> ids = new java.util.HashSet<>();
      JSONArray list = root.getJSONArray("folders");
      for (int i = 0; i < list.length(); i++) {
        JSONObject folder = list.optJSONObject(i);
        if (folder != null && folder.has("id") && folder.has("name")) {
          String emoji = folder.optString("e", "");
          String icon = folder.optString("i", "");
          newFolders.add(new Folder(folder.getString("id"), folder.getString("name"), emoji.isEmpty() ? null : emoji, icon.isEmpty() ? null : icon));
          ids.add(folder.getString("id"));
        }
      }
      newOrganizedUpTo = root.optLong("o", 0);
      JSONObject map = root.getJSONObject("items");
      Iterator<String> keys = map.keys();
      while (keys.hasNext()) {
        String key = keys.next();
        String folderId = map.optString(key, null);
        if (folderId != null && ids.contains(folderId)) {
          try {
            newItems.put(Long.parseLong(key), folderId);
          } catch (NumberFormatException ignored) { }
        }
      }
    } catch (Throwable t) {
      Log.w("XDrive: the folders file is damaged", t);
      return false;
    }
    folders.clear();
    folders.addAll(newFolders);
    items.clear();
    items.putAll(newItems);
    organizedUpTo = Math.max(organizedUpTo, newOrganizedUpTo);
    return true;
  }

  @Nullable
  private String toJson () {
    try {
      JSONObject root = new JSONObject();
      root.put("v", 1);
      if (organizedUpTo != 0) {
        root.put("o", organizedUpTo);
      }
      JSONArray list = new JSONArray();
      for (Folder folder : folders) {
        JSONObject item = new JSONObject().put("id", folder.id).put("name", folder.name);
        if (folder.emoji != null && !folder.emoji.isEmpty()) {
          item.put("e", folder.emoji);
        }
        if (folder.icon != null && !folder.icon.isEmpty()) {
          item.put("i", folder.icon);
        }
        list.put(item);
      }
      root.put("folders", list);
      JSONObject map = new JSONObject();
      for (Map.Entry<Long, String> entry : items.entrySet()) {
        map.put(String.valueOf(entry.getKey()), entry.getValue());
      }
      root.put("items", map);
      return root.toString();
    } catch (Throwable t) {
      Log.w("XDrive: cannot write the folders", t);
      return null; // nothing is saved rather than an empty list
    }
  }

  // Saving: the file replaced in place, a new one when there is none

  private void scheduleSave () {
    if (savePosted) {
      return;
    }
    savePosted = true;
    UI.post(this::save, SAVE_DELAY_MS);
  }

  private void save () {
    savePosted = false;
    if (!loaded) {
      return; // never over folders that weren't read
    }
    if (saving || indexSending || loading) {
      saveAgain = true;
      return;
    }
    final String json = toJson();
    if (json == null) {
      return;
    }
    saving = true;
    saveAgain = false;
    final long editId = indexMessageId;
    final int saved = changes;
    new Thread(() -> {
      File file = writeTemp(json);
      UI.post(() -> {
        if (file == null) {
          saving = false;
          return;
        }
        TdApi.FormattedText caption = new TdApi.FormattedText(Lang.getString(R.string.XgramXDriveIndexCaption) + "\n" + TAG, new TdApi.TextEntity[0]);
        TdApi.InputMessageDocument content = new TdApi.InputMessageDocument(new TdApi.InputDocument(new TdApi.InputFileLocal(file.getPath()), null, true), caption);
        if (editId != 0) {
          tdlib.send(new TdApi.EditMessageMedia(chatId, editId, null, content), (message, error) -> UI.post(() -> {
            saving = false;
            if (error != null) {
              if (isGone(error)) {
                // The file went away (deleted on another device): a new one
                if (indexMessageId == editId) {
                  indexMessageId = 0;
                  indexFileId = null;
                }
                save();
              } else {
                saveLater(error);
              }
              return;
            }
            saved(saved, message);
            afterSave();
          }));
        } else {
          tdlib.send(new TdApi.SendMessage(chatId, null, null, new TdApi.MessageSendOptions(null, true, false, false, false, 0, false, null, 0, 0, false), null, content), (message, error) -> UI.post(() -> {
            saving = false;
            if (message == null) {
              saveLater(error);
              return;
            }
            indexMessageId = message.id;
            indexSending = message.sendingState != null;
            if (indexSending) {
              sendingChanges = saved; // saved once it is sent (onMessageSendSucceeded)
            } else {
              saved(saved, message);
            }
            afterSave();
          }));
        }
      });
    }, "XDriveIndexSave").start();
  }

  /** The changes the file on its way has. */
  private int sendingChanges;

  private void saved (int saved, @Nullable TdApi.Message message) {
    if (message != null && isIndexDocument(message)) {
      indexFileId = ((TdApi.MessageDocument) message.content).document.document.remote.uniqueId;
    }
    if (changes == saved) {
      dirty = false;
    }
    writeLocal();
  }

  private static boolean isGone (TdApi.Error error) {
    final String text = error.message != null ? error.message.toLowerCase(java.util.Locale.ROOT) : "";
    return error.code == 404 || text.contains("message_id_invalid") || text.contains("message not found") || text.contains("can't be edited");
  }

  /** The file couldn't be saved now (this phone's copy has everything): again in a minute, or with the next change or start. */
  private void saveLater (@Nullable TdApi.Error error) {
    if (error != null) {
      UI.showToast(Lang.getString(R.string.XgramXDriveSaveFailed, error.message), android.widget.Toast.LENGTH_SHORT);
    }
    if (!savePosted) {
      savePosted = true;
      UI.post(this::save, SAVE_RETRY_MS);
    }
  }

  private void afterSave () {
    if (saveAgain && !indexSending) {
      saveAgain = false;
      save();
    }
  }

  @Nullable
  private static File writeTemp (String json) {
    try {
      File root = new File(AppContext.get().getCacheDir(), "xdrive");
      File[] old = root.listFiles();
      long now = System.currentTimeMillis();
      if (old != null) {
        for (File dir : old) {
          if (now - dir.lastModified() > 24L * 60 * 60 * 1000) {
            File[] files = dir.listFiles();
            if (files != null) {
              for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
              }
            }
            //noinspection ResultOfMethodCallIgnored
            dir.delete();
          }
        }
      }
      // A directory per save: the file keeps its name (the document's name), TDLib sees a new file each time
      File dir = new File(root, String.valueOf(now));
      if (!dir.exists() && !dir.mkdirs()) {
        return null;
      }
      File file = new File(dir, FILE_NAME);
      try (FileOutputStream out = new FileOutputStream(file)) {
        out.write(json.getBytes(StandardCharsets.UTF_8));
      }
      return file;
    } catch (Throwable t) {
      Log.w("XDrive: cannot write the folders file", t);
      return null;
    }
  }

  // Folders

  public List<Folder> folders () {
    List<Folder> list = new ArrayList<>(folders);
    Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
    return list;
  }

  @Nullable
  public Folder findFolder (String id) {
    for (Folder folder : folders) {
      if (folder.id.equals(id)) {
        return folder;
      }
    }
    return null;
  }

  @Nullable
  public Folder findFolderByName (String name) {
    for (Folder folder : folders) {
      if (folder.name.equalsIgnoreCase(name.trim())) {
        return folder;
      }
    }
    return null;
  }

  public Folder createFolder (String name) {
    return createFolder(name, null);
  }

  public Folder createFolder (String name, @Nullable String icon) {
    Folder folder = new Folder("f" + Long.toString(System.currentTimeMillis(), 36) + (counter++), name.trim(), null, icon);
    folders.add(folder);
    changed();
    return folder;
  }

  /** The folder's look: an icon key, or an emoji the user typed (one replaces the other). */
  public void setLook (String id, @Nullable String icon, @Nullable String emoji) {
    Folder folder = findFolder(id);
    if (folder != null && !(java.util.Objects.equals(folder.icon, icon) && java.util.Objects.equals(folder.emoji, emoji))) {
      folder.icon = icon;
      folder.emoji = emoji;
      changed();
    }
  }

  /** How many messages are in a folder: all of them, by folder id. */
  public Map<String, Integer> counts () {
    Map<String, Integer> counts = new HashMap<>();
    for (String value : items.values()) {
      Integer count = counts.get(value);
      counts.put(value, count == null ? 1 : count + 1);
    }
    return counts;
  }

  /** How many messages are in some folder. */
  public long organizedUpTo () {
    return organizedUpTo;
  }

  /** Organize with AI was applied over everything up to [messageId]. */
  public void setOrganizedUpTo (long messageId) {
    if (messageId > organizedUpTo) {
      organizedUpTo = messageId;
      changed();
    }
  }

  public int sortedCount () {
    return items.size();
  }

  public void renameFolder (String id, String name) {
    Folder folder = findFolder(id);
    if (folder != null && !folder.name.equals(name.trim())) {
      folder.name = name.trim();
      changed();
    }
  }

  /** Puts a deleted folder back as it was (Undo): its id, name, look and messages. */
  public void restoreFolder (String id, String name, @Nullable String emoji, @Nullable String icon, long[] messageIds) {
    if (findFolder(id) != null) {
      return;
    }
    folders.add(new Folder(id, name, emoji, icon));
    for (long messageId : messageIds) {
      items.put(messageId, id);
    }
    changed();
  }

  /** Deletes a folder: its messages stay in XDrive. */
  public void deleteFolder (String id) {
    Folder folder = findFolder(id);
    if (folder == null) {
      return;
    }
    folders.remove(folder);
    items.values().removeIf(id::equals);
    changed();
  }

  @Nullable
  public String folderOf (long messageId) {
    return items.get(messageId);
  }

  /** The messages in a folder, newest first. */
  public long[] messagesIn (String folderId) {
    List<Long> ids = new ArrayList<>();
    for (Map.Entry<Long, String> entry : items.entrySet()) {
      if (folderId.equals(entry.getValue())) {
        ids.add(entry.getKey());
      }
    }
    Collections.sort(ids, Collections.reverseOrder());
    long[] result = new long[ids.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = ids.get(i);
    }
    return result;
  }

  public int count (String folderId) {
    int count = 0;
    for (String value : items.values()) {
      if (folderId.equals(value)) {
        count++;
      }
    }
    return count;
  }

  /** Puts messages into a folder ({@code null}: out of any). A message is in one folder at most. */
  public void setFolder (long[] messageIds, @Nullable String folderId) {
    boolean changed = false;
    for (long id : messageIds) {
      if (id == 0 || id == indexMessageId) {
        continue;
      }
      if (folderId == null) {
        changed |= items.remove(id) != null;
      } else if (!folderId.equals(items.get(id))) {
        items.put(id, folderId);
        changed = true;
      }
    }
    if (changed) {
      changed();
    }
  }

  /**
   * Copies on their way (Save to XDrive), by their temporary ids: they go into the folder once posted ({@code null}: in
   * none), or right away when they are posted by now.
   */
  public void setFolderWhenSent (long[] tempMessageIds, @Nullable String folderId) {
    final List<Long> here = new ArrayList<>();
    boolean waits = false;
    for (long id : tempMessageIds) {
      final Long sent = sentAs.get(id);
      if (sent != null) {
        here.add(sent);
      } else if (id != 0) {
        waits = true;
        if (folderId != null) {
          pending.put(id, folderId);
        } else {
          pending.remove(id);
        }
      }
    }
    if (!here.isEmpty()) {
      final long[] ids = new long[here.size()];
      for (int i = 0; i < ids.length; i++) {
        ids[i] = here.get(i);
      }
      setFolder(ids, folderId);
    }
    if (waits) {
      pendingChanged(); // what is on its way shows in its folder already
    }
  }

  /** The folder of a message that isn't sent yet, or that couldn't be sent. */
  @Nullable
  public String folderWhenSent (long tempMessageId) {
    final String folderId = pending.get(tempMessageId);
    return folderId != null ? folderId : items.get(tempMessageId);
  }

  /** Drops messages that are no longer there (a folder page found them gone). */
  public void forget (List<Long> messageIds) {
    boolean changed = false;
    for (long id : messageIds) {
      changed |= items.remove(id) != null;
    }
    if (changed) {
      changed();
    }
  }

  private void changed () {
    changes++;
    dirty = true;
    writeLocal();
    notifyChanged();
    scheduleSave();
  }

  // Updates of Saved Messages (TDLib thread)

  @Override
  public void onMessageSendSucceeded (TdApi.Message message, long oldMessageId) {
    UI.post(() -> {
      if (oldMessageId == indexMessageId) {
        indexMessageId = message.id;
        indexSending = false;
        saved(sendingChanges, message);
        afterSave();
      }
      sentAs.put(oldMessageId, message.id);
      String folderId = pending.remove(oldMessageId);
      // Put into a folder while it was still being sent: it goes on under its new id
      final String moved = items.remove(oldMessageId);
      if (moved != null) {
        folderId = moved;
      }
      if (folderId != null && findFolder(folderId) != null) {
        items.put(message.id, folderId);
        changed();
      } else if (folderId != null) {
        pendingChanged();
      }
    });
  }

  @Override
  public void onMessageSendFailed (TdApi.Message message, long oldMessageId, TdApi.Error error) {
    UI.post(() -> {
      // Sent again later, it still goes into its folder
      String folderId = pending.remove(oldMessageId);
      if (folderId == null) {
        folderId = items.get(oldMessageId);
      }
      if (folderId != null) {
        pending.put(message.id, folderId);
        pendingChanged();
      }
      if (oldMessageId == indexMessageId) {
        indexMessageId = 0;
        indexSending = false;
        dirty = true;
        writeLocal();
      }
      if (items.remove(oldMessageId) != null) {
        changed();
      }
    });
  }

  @Override
  public void onMessagesDeleted (long chatId, long[] messageIds) {
    UI.post(() -> {
      boolean changed = false, unsent = false;
      for (long id : messageIds) {
        if (id == indexMessageId) {
          indexMessageId = 0; // deleted: the next change writes a new file
          indexFileId = null;
        }
        changed |= items.remove(id) != null;
        unsent |= pending.remove(id) != null;
      }
      if (changed) {
        changed();
      } else if (unsent) {
        pendingChanged();
      }
    });
  }

  @Override
  public void onMessageContentChanged (long chatId, long messageId, TdApi.MessageContent newContent) {
    UI.post(() -> {
      if (messageId == indexMessageId && loaded && !loading && !saving && !savePosted) {
        // Edited on another device: read it again (what there is stays until then)
        loading = true;
        findAndRead();
      }
    });
  }
}
