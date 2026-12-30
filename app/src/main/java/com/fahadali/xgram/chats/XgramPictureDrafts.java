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

import android.Manifest;
import android.content.pm.PackageManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.history.XgramMedia;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.vkryl.leveldb.LevelDB;
import tgx.td.ChatId;
import tgx.td.Td;

/**
 * XGram: the photos and videos that wait in the chats' message boxes ({@link XgramPicturesBar}), the part of a draft that
 * Telegram doesn't keep. They stay on this phone when XGram closes: where each picture is, its edits and its caption, not
 * the picture itself. The chat list and the Drafts page show them.
 */
public final class XgramPictureDrafts {
  private XgramPictureDrafts () { }

  /** What waits in one message box. Its files are the main thread's; the chat list only reads the counts. */
  static final class Waiting {
    final ArrayList<ImageGalleryFile> files = new ArrayList<>();
    boolean asAlbum = true, spoiler;

    /** The picture that has the message box's text as its caption for now; what it was lent, and its own caption. */
    @Nullable ImageGalleryFile borrower;
    @Nullable TdApi.FormattedText lent, own;

    /** Text that comes with them and isn't in the message box yet: the attach window was open when XGram closed. */
    @Nullable TdApi.FormattedText text;
    boolean textWasBox;
    /** From the attach window that is still open: its HD switch, for those of it that weren't told themselves. */
    private @Nullable Boolean hd;
    private final List<ImageGalleryFile> picked = new ArrayList<>();
    /** Captions they get, see {@link #add}. */
    private final Map<ImageGalleryFile, TdApi.FormattedText> captions = new HashMap<>();

    /** Kept by an earlier run and not read yet. */
    private @Nullable JSONObject saved;
    private int photos, videos, date;
  }

  private static final String PREFIX = "xgram_waiting_pictures_";

  /** Account, chat, topic and "scheduled": its message box. Guards itself, {@link #LOADED} and the counts. */
  private static final Map<String, Waiting> WAITING = new HashMap<>();
  private static final Set<Integer> LOADED = new HashSet<>();

  static String key (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topic, boolean scheduled) {
    return tdlib.id() + ":" + chatId + (topic != null ? ":" + topic.toString().replaceAll("\\s+", "") : "") + (scheduled ? ":s" : "");
  }

  /** The message boxes with an attach window that is open while the app is in the background: {@link #keepPicked} wrote more than waits. */
  private static final Set<String> PICKED = new HashSet<>();

  private static LevelDB pmc () {
    return Settings.instance().pmc();
  }

  // Files that are needed only by what waits: adjusted pictures and cut-outs

  private static final long OWN = 1L << 60;
  private static long lastOwn;

  public static synchronized long newOwnId () {
    return lastOwn = Math.max(lastOwn + 1, OWN + System.currentTimeMillis() * 1000L);
  }

  /** Not a photo's number in the gallery. */
  public static boolean isOwnId (long id) {
    return id >= OWN;
  }

  private static File ownDir () {
    return new File(AppContext.get().getFilesDir(), "xgram_waiting");
  }

  public static File ownFile (long id, String extension) {
    final File dir = ownDir();
    dir.mkdirs();
    return new File(dir, id + "." + extension);
  }

  private static boolean isCleaned;

  /** Files of pictures that were sent or taken out two weeks ago; what was sent last may still be on its way. */
  private static void clean () {
    if (isCleaned) {
      return;
    }
    isCleaned = true;
    Background.instance().post(() -> {
      try {
        final File[] files = ownDir().listFiles();
        if (files == null || files.length == 0) {
          return;
        }
        final StringBuilder kept = new StringBuilder();
        for (LevelDB.Entry entry : pmc().find(PREFIX)) {
          kept.append(entry.asString());
        }
        for (File file : files) {
          final String name = file.getName();
          if (System.currentTimeMillis() - file.lastModified() > 14L * 24 * 60 * 60 * 1000 && kept.indexOf(name.substring(0, Math.max(0, name.indexOf('.')))) == -1) {
            file.delete();
          }
        }
      } catch (Throwable t) {
        Log.w("Couldn't clean up after the pictures that waited", t);
      }
    });
  }

  // What an earlier run kept

  /** Reads which chats of this account have pictures (the pictures themselves once their chat opens). */
  private static void load (Tdlib tdlib) {
    if (!LOADED.add(tdlib.id())) {
      return;
    }
    final long userId = tdlib.myUserId(true);
    final List<String> gone = new ArrayList<>();
    try {
      for (LevelDB.Entry entry : pmc().find(PREFIX + tdlib.id() + ":")) {
        final String key = entry.key().substring(PREFIX.length());
        if (WAITING.containsKey(key)) {
          continue;
        }
        final Waiting waiting = parse(entry.asString());
        final long owner = waiting != null ? waiting.saved.optLong("user") : 0;
        if (waiting == null || (owner != 0 && userId != 0 && owner != userId)) {
          gone.add(entry.key()); // not readable, or another account was here before
        } else {
          WAITING.put(key, waiting);
        }
      }
    } catch (Throwable t) {
      Log.w("Couldn't read the pictures that wait", t);
    }
    for (String key : gone) {
      pmc().remove(key);
    }
    clean();
  }

  private static @Nullable Waiting parse (String kept) {
    try {
      final JSONObject saved = new JSONObject(kept);
      final Waiting waiting = new Waiting();
      waiting.saved = saved;
      waiting.photos = saved.optInt("photos");
      waiting.videos = saved.optInt("videos");
      waiting.date = saved.optInt("date");
      return waiting.photos + waiting.videos > 0 ? waiting : null;
    } catch (JSONException e) {
      return null;
    }
  }

  private static void read (Waiting waiting) {
    final JSONObject saved = waiting.saved;
    if (saved == null) {
      return;
    }
    waiting.saved = null;
    waiting.asAlbum = saved.optBoolean("album", true);
    waiting.spoiler = saved.optBoolean("spoiler");
    if (saved.has("text")) {
      waiting.text = text(saved, "text");
      waiting.textWasBox = saved.optBoolean("wasBox");
    }
    final JSONArray files = saved.optJSONArray("files");
    for (int i = 0; files != null && i < files.length(); i++) {
      final JSONObject saw = files.optJSONObject(i);
      final ImageGalleryFile file = saw != null ? ImageGalleryFile.xgramRestore(saw) : null;
      if (file != null) {
        file.setCaption(text(saw, "caption"));
        file.xgramOwnFilters();
        waiting.files.add(file);
      }
    }
  }

  private static void put (JSONObject to, String name, @Nullable TdApi.FormattedText text) throws JSONException {
    if (!Td.isEmpty(text)) {
      to.put(name, text.text).put(name + "Look", XgramMedia.encodeEntities(text.entities));
    }
  }

  private static TdApi.FormattedText text (JSONObject from, String name) {
    final String text = from.optString(name);
    return new TdApi.FormattedText(text, XgramMedia.decodeEntities(from.optString(name + "Look"), text.length()));
  }

  // The message box

  /** What waits in this message box, null: nothing. Pictures that were deleted from the phone meanwhile are gone. */
  @Nullable
  static Waiting get (Tdlib tdlib, String key) {
    final Waiting waiting;
    synchronized (WAITING) {
      load(tdlib);
      waiting = WAITING.get(key);
    }
    if (waiting == null) {
      return null;
    }
    read(waiting);
    boolean changed = waiting.photos + waiting.videos != waiting.files.size();
    for (int i = waiting.files.size() - 1; i >= 0; i--) {
      final ImageGalleryFile file = waiting.files.get(i);
      final String path = file.xgramSvg != null ? file.xgramSvg : file.getFilePath();
      if (path != null && path.startsWith("/") && !new File(path).exists() && maySee(file, path)) {
        waiting.files.remove(i);
        changed = true;
      }
    }
    if (changed || waiting.files.isEmpty()) {
      keep(tdlib, key, waiting);
    }
    return waiting.files.isEmpty() ? null : waiting;
  }

  /** Without access to the gallery every picture of it looks deleted: they stay until it is back. */
  private static boolean maySee (ImageGalleryFile file, String path) {
    return U.isPrivateFile(path) || AppContext.get().checkSelfPermission(file.isVideo() ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
  }

  static boolean has (Tdlib tdlib, String key) {
    return get(tdlib, key) != null;
  }

  /** {@code waiting} is what waits in this message box now, also after a restart; without files, nothing does. */
  static void keep (Tdlib tdlib, String key, Waiting waiting) {
    int videos = 0;
    for (ImageGalleryFile file : waiting.files) {
      if (file.isVideo()) {
        videos++;
      }
    }
    final int photos = waiting.files.size() - videos;
    final boolean changed;
    synchronized (WAITING) {
      load(tdlib);
      final Waiting old = WAITING.get(key);
      changed = old != null ? old != waiting || waiting.photos != photos || waiting.videos != videos : !waiting.files.isEmpty();
      if (changed) {
        waiting.date = (int) (System.currentTimeMillis() / 1000L);
      }
      waiting.photos = photos;
      waiting.videos = videos;
      if (waiting.files.isEmpty()) {
        WAITING.remove(key);
      } else {
        WAITING.put(key, waiting);
      }
    }
    if (!PICKED.contains(key)) {
      write(tdlib, key, waiting);
    } // else once the attach window is in front again
    if (changed) {
      tdlib.listeners().xgramNotifyPicturesWaiting(chatIdOf(key));
    }
  }

  private static void write (Tdlib tdlib, String key, Waiting waiting) {
    if (waiting.files.isEmpty()) {
      pmc().remove(PREFIX + key);
      return;
    }
    try {
      final JSONObject o = new JSONObject();
      o.put("user", tdlib.myUserId(true)).put("date", waiting.date).put("photos", waiting.photos).put("videos", waiting.videos);
      o.put("album", waiting.asAlbum).put("spoiler", waiting.spoiler);
      if (waiting.text != null) {
        put(o, "text", waiting.text);
        o.put("wasBox", waiting.textWasBox);
      }
      final JSONArray files = new JSONArray();
      for (ImageGalleryFile file : waiting.files) {
        final JSONObject saw = file.xgramSave();
        if (waiting.hd != null && !saw.has("hd") && waiting.picked.contains(file)) {
          saw.put("hd", waiting.hd.booleanValue());
        }
        final TdApi.FormattedText caption = waiting.captions.get(file);
        put(saw, "caption", caption != null ? caption : file == waiting.borrower ? waiting.own : file.getCaption(false, false));
        files.put(saw);
      }
      pmc().putString(PREFIX + key, o.put("files", files).toString());
    } catch (Throwable t) {
      Log.w("Couldn't keep the pictures that wait", t);
    }
  }

  /** A message box, also when its screen is gone. */
  public static final class Box {
    private final Tdlib tdlib;
    private final String key;

    public Box (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topic, boolean scheduled) {
      this.tdlib = tdlib;
      this.key = key(tdlib, chatId, topic, scheduled);
    }
  }

  /**
   * The attach window is open and the app goes to the background, where Android may close it: what is picked there would come
   * back in this message box, with {@code text}, after what waits in it. Nothing changes while XGram runs on;
   * {@link #forgetPicked} once it is in front again.
   */
  public static void keepPicked (Box box, List<ImageGalleryFile> picked, boolean asAlbum, boolean spoiler, @Nullable Boolean hd,
                                 @Nullable TdApi.FormattedText text, boolean textWasBox) {
    final Waiting now = get(box.tdlib, box.key), then = new Waiting();
    if (now != null) {
      then.files.addAll(now.files);
    }
    if (text != null) {
      then.borrower = picked.get(0); // the caption field's text is its caption meanwhile
    }
    for (ImageGalleryFile file : picked) {
      file.xgramOnEdited(); // the editor may be open on it
    }
    addTo(then, picked);
    then.picked.addAll(picked);
    then.hd = hd;
    then.asAlbum = asAlbum;
    then.spoiler = spoiler || (now != null && now.spoiler);
    then.text = text;
    then.textWasBox = textWasBox;
    then.date = (int) (System.currentTimeMillis() / 1000L);
    for (ImageGalleryFile file : then.files) {
      if (file.isVideo()) {
        then.videos++;
      } else {
        then.photos++;
      }
    }
    PICKED.add(box.key);
    write(box.tdlib, box.key, then);
  }

  /** The attach window went with its screen, not with XGram: what {@link #keepPicked} kept waits in the message box now. */
  public static void adoptPicked (Box box) {
    PICKED.remove(box.key);
    synchronized (WAITING) {
      load(box.tdlib);
      final String kept = pmc().getString(PREFIX + box.key, null);
      final Waiting waiting = kept != null ? parse(kept) : null;
      if (waiting == null) {
        return;
      }
      WAITING.put(box.key, waiting);
    }
    box.tdlib.listeners().xgramNotifyPicturesWaiting(chatIdOf(box.key));
  }

  /** What is kept is what waits in the message box again, without what was picked in the attach window. */
  public static void forgetPicked (Box box) {
    PICKED.remove(box.key);
    final Waiting now = get(box.tdlib, box.key);
    write(box.tdlib, box.key, now != null ? now : new Waiting());
  }

  /**
   * Adds {@code files} at the end. One that waits already stays where it is, with what was done to it now, or as it was when
   * nothing was. True: one of those changed.
   */
  static boolean add (Waiting waiting, List<ImageGalleryFile> files) {
    final boolean changed = addTo(waiting, files);
    for (Map.Entry<ImageGalleryFile, TdApi.FormattedText> caption : waiting.captions.entrySet()) {
      caption.getKey().setCaption(caption.getValue());
    }
    waiting.captions.clear();
    for (ImageGalleryFile file : files) {
      file.xgramOnEdited();
      file.xgramOwnFilters();
    }
    return changed;
  }

  /** {@link #add} that leaves the pictures themselves alone: their captions are in {@link Waiting#captions}. */
  private static boolean addTo (Waiting waiting, List<ImageGalleryFile> files) {
    boolean changed = false;
    for (ImageGalleryFile file : files) {
      int index = -1;
      for (int i = 0; i < waiting.files.size() && index == -1; i++) {
        final ImageGalleryFile old = waiting.files.get(i);
        if (old == file || (old.getFilePath() != null && old.getFilePath().equals(file.getFilePath()))) {
          index = i;
        }
      }
      if (index == -1) {
        waiting.files.add(file);
        continue;
      }
      final ImageGalleryFile old = waiting.files.get(index);
      if (old == file) {
        continue;
      }
      final TdApi.FormattedText before = old.getCaption(false, false), now = file == waiting.borrower ? null : file.getCaption(false, false);
      if (file.xgramIsEdited()) {
        waiting.files.set(index, file);
        if (Td.isEmpty(Td.trim(now)) && !Td.isEmpty(before)) {
          waiting.captions.put(file, before);
        }
        changed = true;
      } else if (!Td.isEmpty(Td.trim(now))) {
        waiting.captions.put(old, now);
        changed = true;
      }
    }
    return changed;
  }

  // The chat list and the Drafts page

  private static long chatIdOf (String key) {
    final String[] parts = key.split(":", 3);
    return Long.parseLong(parts[1]);
  }

  private static String key (Tdlib tdlib, long chatId) {
    return tdlib.id() + ":" + chatId;
  }

  private static @Nullable Waiting find (Tdlib tdlib, long chatId) {
    load(tdlib);
    return WAITING.isEmpty() ? null : WAITING.get(key(tdlib, chatId));
  }

  /** Whether pictures wait in the chat's own message box (not a topic's, nor the one of its scheduled messages). */
  public static boolean isWaiting (Tdlib tdlib, long chatId) {
    synchronized (WAITING) {
      return find(tdlib, chatId) != null;
    }
  }

  /** "Photo", "3 videos"; null: none wait in the chat's own message box. */
  @Nullable
  public static String label (Tdlib tdlib, long chatId) {
    final int photos, videos;
    synchronized (WAITING) {
      final Waiting waiting = find(tdlib, chatId);
      if (waiting == null) {
        return null;
      }
      photos = waiting.photos;
      videos = waiting.videos;
    }
    if (photos + videos == 1) {
      return Lang.getString(videos == 1 ? R.string.ChatContentVideo : R.string.ChatContentPhoto);
    }
    return Lang.plural(videos == 0 ? R.string.xPhotos : photos == 0 ? R.string.xVideos : R.string.xMedia, photos + videos);
  }

  /** The chat list's small icon for {@link #label}. */
  public static int icon (Tdlib tdlib, long chatId) {
    synchronized (WAITING) {
      final Waiting waiting = find(tdlib, chatId);
      return waiting == null ? 0 : waiting.photos + waiting.videos > 1 ? R.drawable.baseline_collections_16 : waiting.videos == 1 ? R.drawable.baseline_videocam_16 : R.drawable.baseline_camera_alt_16;
    }
  }

  /** When the last picture came, in seconds. */
  public static int date (Tdlib tdlib, long chatId) {
    synchronized (WAITING) {
      final Waiting waiting = find(tdlib, chatId);
      return waiting != null ? waiting.date : 0;
    }
  }

  /** The pictures of the chat's own message box go. The returned puts them back (Undo). */
  @NonNull
  public static Runnable delete (Tdlib tdlib, long chatId) {
    final String key = key(tdlib, chatId);
    final Waiting waiting = get(tdlib, key);
    if (waiting == null) {
      return () -> { };
    }
    keep(tdlib, key, new Waiting());
    return () -> {
      if (!has(tdlib, key)) {
        keep(tdlib, key, waiting);
      }
    };
  }

  /** Every picture that waits, but those of secret chats: as Telegram deletes all drafts. */
  public static void deleteAll (Tdlib tdlib) {
    final List<String> keys = new ArrayList<>();
    synchronized (WAITING) {
      load(tdlib);
      for (String key : WAITING.keySet()) {
        if (key.startsWith(tdlib.id() + ":") && !ChatId.isSecret(chatIdOf(key))) {
          keys.add(key);
        }
      }
    }
    for (String key : keys) {
      keep(tdlib, key, new Waiting());
    }
  }

  /** The account is gone from this phone. */
  public static void forgetAccount (int accountId) {
    final String start = accountId + ":";
    synchronized (WAITING) {
      WAITING.keySet().removeIf(key -> key.startsWith(start));
      LOADED.remove(accountId);
      final List<String> keys = new ArrayList<>();
      for (LevelDB.Entry entry : pmc().find(PREFIX + start)) {
        keys.add(entry.key());
      }
      for (String key : keys) {
        pmc().remove(key);
      }
    }
  }
}
