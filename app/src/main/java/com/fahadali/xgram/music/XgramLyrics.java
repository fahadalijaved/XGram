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
package com.fahadali.xgram.music;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.thunderdog.challegram.BuildConfig;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Lyrics for the music player: the song file's own lyrics (ID3 USLT/SYLT) when it is downloaded, otherwise LRCLIB
 * (lrclib.net, free, no key). Only the track's artist, title and duration are sent. Answers, "not found" included,
 * are kept on disk per artist + title + duration.
 */
public final class XgramLyrics {
  private XgramLyrics () { }

  public static final int KIND_NONE = 0, KIND_PLAIN = 1, KIND_SYNCED = 2, KIND_INSTRUMENTAL = 3;

  /** One sung word (or syllable): the characters it covers in its line's text and when it is sung. */
  public static final class Word {
    public final int startChar, endChar;
    public final long start;
    public long end;

    Word (int startChar, int endChar, long start) {
      this.startChar = startChar;
      this.endChar = endChar;
      this.start = start;
    }
  }

  public static final class Line {
    public final long start;
    public long end;
    public final String text;
    /** Word timing from an "enhanced" LRC, or null for line-by-line. */
    public final @Nullable Word[] words;

    Line (long start, String text, @Nullable Word[] words) {
      this.start = start;
      this.text = text;
      this.words = words;
    }

    public boolean isBreak () {
      return text.trim().isEmpty();
    }
  }

  public static final class Result {
    public final int kind;
    public final List<Line> lines;
    public final @Nullable String plain;
    public final boolean fromFile;

    Result (int kind, List<Line> lines, @Nullable String plain, boolean fromFile) {
      this.kind = kind;
      this.lines = lines;
      this.plain = plain;
      this.fromFile = fromFile;
    }

    public boolean hasWordTiming () {
      for (Line line : lines) {
        if (line.words != null) {
          return true;
        }
      }
      return false;
    }

    static Result none () {
      return new Result(KIND_NONE, Collections.emptyList(), null, false);
    }
  }

  public interface Callback {
    /** On the main thread. {@code result} is null when LRCLIB could not be reached (nothing is cached then). */
    void onLyrics (@Nullable Result result);
  }

  /** What the request is for: also the cache key. */
  public static final class Track {
    public final String artist, title;
    public final int duration;
    public final @Nullable String localPath;

    public Track (String artist, String title, int duration, @Nullable String localPath) {
      this.artist = artist;
      this.title = title;
      this.duration = duration;
      this.localPath = localPath;
    }

    public boolean sameSong (@Nullable Track other) {
      return other != null && other.artist.equals(artist) && other.title.equals(title) && other.duration == duration;
    }

    String key () {
      return artist.toLowerCase(Locale.ROOT).trim() + "\n" + title.toLowerCase(Locale.ROOT).trim() + "\n" + duration;
    }
  }

  private static boolean isUnknownArtist (String artist) {
    final String a = artist.toLowerCase(Locale.ROOT).replaceAll("[<>\\[\\]()]", "").trim();
    return a.isEmpty() || a.equals("unknown") || a.equals("unknown artist") || a.equals("various artists") || a.equals("various") || a.equals("artist");
  }

  /** "Alfaaz Hai (Official Video) [320kbps]" → "Alfaaz Hai": the words a lyrics site doesn't have. */
  private static String cleanTitle (String title) {
    String t = title.replace('_', ' ');
    // brackets holding video/audio/quality/lyrics words, and "ft./feat." parts
    t = t.replaceAll("(?i)[\\(\\[][^\\)\\]]*(official|video|audio|lyric|lyrics|kbps|hd|hq|4k|full song|remaster|visuali[sz]er|explicit|ft\\.|feat\\.)[^\\)\\]]*[\\)\\]]", " ");
    t = t.replaceAll("\\s\\|.*$", ""); // "Song | Movie": the part after a bar is the film or album
    t = t.replaceAll("(?i)\\s[-–—]\\s*(lyrical|lyrics?|lyric video|official.*|audio|video song|full song|full video)\\b.*$", "");
    t = t.replaceAll("(?i)\\s(ft|feat|featuring)\\.?\\s.*$", "");
    t = t.replaceAll("(?i)\\b\\d{2,3}\\s?kbps\\b", " ");
    t = t.replaceAll("\\s{2,}", " ").trim();
    t = t.replaceAll("^[\\-–—|:]+|[\\-–—|:]+$", "").trim();
    return t.isEmpty() ? title.trim() : t;
  }

  /** The song's artist and title, from its tags or else its file name ("Artist - Title.mp3"). Null for no title. */
  public static @Nullable Track trackOf (@Nullable TdApi.Audio audio) {
    if (audio == null) {
      return null;
    }
    String title = audio.title != null ? audio.title.trim() : "";
    String artist = audio.performer != null ? audio.performer.trim() : "";
    if (title.isEmpty() && audio.fileName != null) {
      String name = audio.fileName.trim();
      int dot = name.lastIndexOf('.');
      if (dot > 0) {
        name = name.substring(0, dot);
      }
      int dash = name.indexOf(" - ");
      if (dash > 0) {
        if (artist.isEmpty()) {
          artist = name.substring(0, dash).trim();
        }
        title = name.substring(dash + 3).trim();
      } else {
        title = name.replace('_', ' ').trim();
      }
    }
    if (isUnknownArtist(artist)) {
      artist = ""; // "Unknown Artist" made every lookup miss
    }
    title = cleanTitle(title);
    if (artist.isEmpty()) {
      int dash = title.indexOf(" - ");
      if (dash > 0) {
        artist = title.substring(0, dash).trim();
        title = title.substring(dash + 3).trim();
      }
    }
    title = cleanTitle(title);
    if (title.isEmpty()) {
      return null;
    }
    String localPath = null;
    if (audio.audio != null && audio.audio.local != null && audio.audio.local.isDownloadingCompleted) {
      localPath = audio.audio.local.path;
    }
    return new Track(artist, title, Math.max(0, audio.duration), localPath);
  }

  // Loading

  private static final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "XgramLyrics");
    t.setDaemon(true);
    return t;
  });
  private static volatile Handler main;

  private static Handler main () {
    if (main == null) {
      synchronized (XgramLyrics.class) {
        if (main == null) {
          main = new Handler(Looper.getMainLooper());
        }
      }
    }
    return main;
  }

  public static void load (@NonNull Context context, @NonNull Track track, boolean forceNetwork, @NonNull Callback callback) {
    final Context app = context.getApplicationContext();
    executor.execute(() -> {
      Result result;
      try {
        result = loadSync(app, track, forceNetwork);
      } catch (Throwable t) {
        result = null;
      }
      final Result answer = result;
      main().post(() -> callback.onLyrics(answer));
    });
  }

  private static @Nullable Result loadSync (Context context, Track track, boolean forceNetwork) {
    // The file's own lyrics first: they belong to this very recording
    Result fromFile = null;
    if (track.localPath != null) {
      try {
        fromFile = readId3(new File(track.localPath));
      } catch (Throwable ignored) { }
      if (fromFile != null && fromFile.kind == KIND_SYNCED) {
        return fromFile;
      }
    }
    File cacheFile = cacheFile(context, track);
    Result cached = forceNetwork ? null : readCache(cacheFile);
    Result online = cached;
    if (online == null) {
      try {
        JSONObject found = fetch(track);
        writeCache(cacheFile, found);
        online = parseAnswer(found);
      } catch (IOException e) {
        online = null;
      }
    }
    if (online != null && online.kind == KIND_SYNCED) {
      return online;
    }
    if (fromFile != null) {
      return fromFile; // plain lyrics from the file beat plain or no lyrics from LRCLIB
    }
    return online;
  }

  // LRCLIB

  private static final String API = "https://lrclib.net/api/";
  private static final String USER_AGENT = "XGram " + BuildConfig.VERSION_NAME + " (https://github.com/fahadalijaved/XGram)";
  private static volatile OkHttpClient client;

  private static OkHttpClient client () {
    if (client == null) {
      synchronized (XgramLyrics.class) {
        if (client == null) {
          client = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build();
        }
      }
    }
    return client;
  }

  private static String enc (String s) {
    try {
      return URLEncoder.encode(s, "UTF-8");
    } catch (Exception e) {
      return s;
    }
  }

  /** The body for 2xx, null for 404 (and 400: LRCLIB's "not enough to look up"). */
  private static @Nullable String get (String url) throws IOException {
    Request request = new Request.Builder()
      .url(url)
      .header("User-Agent", USER_AGENT)
      .header("Lrclib-Client", USER_AGENT)
      .build();
    try (Response response = client().newCall(request).execute()) {
      int code = response.code();
      if (code == 404 || code == 400) {
        return null;
      }
      if (!response.isSuccessful()) {
        throw new IOException("HTTP " + code);
      }
      ResponseBody body = response.body();
      return body != null ? body.string() : null;
    }
  }

  /** LRCLIB's record for the song, or an empty object when it has none. */
  private static JSONObject fetch (Track track) throws IOException {
    try {
      if (!track.artist.isEmpty() && track.duration > 0) {
        String body = get(API + "get?artist_name=" + enc(track.artist) + "&track_name=" + enc(track.title) + "&duration=" + track.duration);
        if (body != null) {
          JSONObject o = new JSONObject(body);
          if (hasLyrics(o)) {
            return o;
          }
        }
      }
      JSONObject best = null;
      if (!track.artist.isEmpty()) {
        String body = get(API + "search?track_name=" + enc(track.title) + "&artist_name=" + enc(track.artist));
        best = pick(body, track.duration);
      }
      if (best == null) {
        String q = track.artist.isEmpty() ? track.title : track.artist + " " + track.title;
        best = pick(get(API + "search?q=" + enc(q)), track.duration);
      }
      return best != null ? best : new JSONObject();
    } catch (JSONException e) {
      throw new IOException(e);
    }
  }

  private static boolean hasLyrics (JSONObject o) {
    return o.optBoolean("instrumental", false) || !o.optString("syncedLyrics", "").isEmpty() && !o.isNull("syncedLyrics") || !o.optString("plainLyrics", "").isEmpty() && !o.isNull("plainLyrics");
  }

  /** The search hit closest in length (within a few seconds), synced lyrics preferred. */
  private static @Nullable JSONObject pick (@Nullable String body, int duration) throws JSONException {
    if (body == null) {
      return null;
    }
    JSONArray array = new JSONArray(body);
    JSONObject best = null;
    int bestScore = Integer.MAX_VALUE;
    for (int i = 0; i < array.length(); i++) {
      JSONObject o = array.optJSONObject(i);
      if (o == null || !hasLyrics(o)) {
        continue;
      }
      int score;
      if (duration > 0) {
        double d = o.optDouble("duration", 0);
        int diff = (int) Math.round(Math.abs(d - duration));
        if (diff > 4) {
          continue;
        }
        score = diff * 10;
      } else {
        score = i;
      }
      if (o.isNull("syncedLyrics") || o.optString("syncedLyrics", "").isEmpty()) {
        score += 1000;
      }
      if (score < bestScore) {
        best = o;
        bestScore = score;
      }
    }
    return best;
  }

  private static Result parseAnswer (JSONObject o) {
    if (o.optBoolean("instrumental", false)) {
      return new Result(KIND_INSTRUMENTAL, Collections.emptyList(), null, false);
    }
    String synced = o.isNull("syncedLyrics") ? "" : o.optString("syncedLyrics", "");
    if (!synced.isEmpty()) {
      List<Line> lines = parseLrc(synced);
      if (!lines.isEmpty()) {
        return new Result(KIND_SYNCED, lines, null, false);
      }
    }
    String plain = o.isNull("plainLyrics") ? "" : o.optString("plainLyrics", "");
    if (!plain.trim().isEmpty()) {
      return new Result(KIND_PLAIN, Collections.emptyList(), plain.trim(), false);
    }
    return Result.none();
  }

  // Cache

  private static final long NOT_FOUND_TTL = TimeUnit.DAYS.toMillis(3);

  private static File cacheFile (Context context, Track track) {
    File dir = new File(context.getCacheDir(), "xgram_lyrics");
    String name;
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-1");
      byte[] hash = md.digest(track.key().getBytes(StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(hash.length * 2);
      for (byte x : hash) {
        b.append(String.format(Locale.ROOT, "%02x", x & 0xff));
      }
      name = b.toString();
    } catch (Exception e) {
      name = Integer.toHexString(track.key().hashCode());
    }
    return new File(dir, name + ".json");
  }

  private static @Nullable Result readCache (File file) {
    if (!file.exists()) {
      return null;
    }
    try (InputStream in = new FileInputStream(file)) {
      byte[] data = new byte[(int) file.length()];
      int read = 0;
      while (read < data.length) {
        int n = in.read(data, read, data.length - read);
        if (n < 0) {
          break;
        }
        read += n;
      }
      JSONObject o = new JSONObject(new String(data, 0, read, StandardCharsets.UTF_8));
      if (!hasLyrics(o) && System.currentTimeMillis() - file.lastModified() > NOT_FOUND_TTL) {
        return null; // maybe someone added them since
      }
      return parseAnswer(o);
    } catch (Exception e) {
      return null;
    }
  }

  private static void writeCache (File file, JSONObject o) {
    try {
      File dir = file.getParentFile();
      if (dir != null && !dir.exists() && !dir.mkdirs()) {
        return;
      }
      // Only what the player needs
      JSONObject keep = new JSONObject();
      keep.put("instrumental", o.optBoolean("instrumental", false));
      if (!o.isNull("syncedLyrics") && o.has("syncedLyrics")) {
        keep.put("syncedLyrics", o.optString("syncedLyrics", ""));
      }
      if (!o.isNull("plainLyrics") && o.has("plainLyrics")) {
        keep.put("plainLyrics", o.optString("plainLyrics", ""));
      }
      try (FileOutputStream out = new FileOutputStream(file)) {
        out.write(keep.toString().getBytes(StandardCharsets.UTF_8));
      }
    } catch (Exception ignored) { }
  }

  // LRC

  private static final Pattern LINE_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
  private static final Pattern WORD_TIME = Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>");
  private static final Pattern OFFSET = Pattern.compile("^\\s*\\[offset:\\s*([+-]?\\d+)\\s*\\]", Pattern.CASE_INSENSITIVE);

  private static long millis (Matcher m) {
    long minutes = Long.parseLong(m.group(1));
    long seconds = Long.parseLong(m.group(2));
    String fraction = m.group(3);
    long ms = 0;
    if (fraction != null) {
      ms = Long.parseLong(fraction);
      if (fraction.length() == 1) {
        ms *= 100;
      } else if (fraction.length() == 2) {
        ms *= 10;
      }
    }
    return minutes * 60_000L + seconds * 1000L + ms;
  }

  /** True when {@code text} has LRC line times, e.g. "[01:02.50]". */
  public static boolean looksLikeLrc (String text) {
    Matcher m = LINE_TIME.matcher(text);
    int count = 0;
    while (m.find() && count < 3) {
      count++;
    }
    return count >= 2;
  }

  /** Lines in time order; word timing from "enhanced" LRC ({@code <mm:ss.xx>} before each word) when present. */
  public static List<Line> parseLrc (String lrc) {
    long offset = 0;
    List<Line> lines = new ArrayList<>();
    for (String raw : lrc.split("\\r?\\n|\\r")) {
      Matcher off = OFFSET.matcher(raw);
      if (off.find()) {
        try {
          offset = Long.parseLong(off.group(1));
        } catch (NumberFormatException ignored) { }
        continue;
      }
      Matcher m = LINE_TIME.matcher(raw);
      List<Long> times = new ArrayList<>();
      int end = 0;
      while (m.find() && m.start() == end) {
        times.add(millis(m));
        end = m.end();
      }
      if (times.isEmpty()) {
        continue;
      }
      String rest = raw.substring(end);
      for (long time : times) {
        lines.add(parseLine(Math.max(0, time - offset), rest, offset));
      }
    }
    Collections.sort(lines, (a, b) -> Long.compare(a.start, b.start));
    for (int i = 0; i < lines.size(); i++) {
      Line line = lines.get(i);
      long next = i + 1 < lines.size() ? lines.get(i + 1).start : line.start + 6000;
      line.end = Math.max(line.start, next);
      if (line.words != null) {
        for (int w = 0; w < line.words.length; w++) {
          Word word = line.words[w];
          if (word.end <= word.start) {
            long wordEnd = w + 1 < line.words.length ? line.words[w + 1].start : Math.min(line.end, word.start + 1500);
            word.end = Math.max(word.start, wordEnd);
          }
        }
      }
    }
    // Drop leading empty lines (some files start with an empty [00:00.00])
    while (!lines.isEmpty() && lines.get(0).isBreak() && lines.size() > 1 && lines.get(1).start - lines.get(0).start < 3000) {
      lines.remove(0);
    }
    return lines;
  }

  private static Line parseLine (long start, String rest, long offset) {
    Matcher m = WORD_TIME.matcher(rest);
    if (!m.find()) {
      return new Line(start, rest.trim(), null);
    }
    // Enhanced LRC: text before the first tag, then "<time>word" pieces; a tag with no text after it ends the last word.
    StringBuilder text = new StringBuilder();
    List<Word> words = new ArrayList<>();
    String lead = rest.substring(0, m.start());
    text.append(lead.replaceAll("^\\s+", ""));
    m.reset();
    List<long[]> tags = new ArrayList<>();
    while (m.find()) {
      tags.add(new long[] {m.start(), m.end(), Math.max(0, millis(m) - offset)});
    }
    for (int i = 0; i < tags.size(); i++) {
      long[] tag = tags.get(i);
      int pieceEnd = i + 1 < tags.size() ? (int) tags.get(i + 1)[0] : rest.length();
      String piece = rest.substring((int) tag[1], pieceEnd);
      if (text.length() == 0) {
        piece = piece.replaceAll("^\\s+", "");
      }
      if (piece.trim().isEmpty()) {
        if (!words.isEmpty()) {
          Word last = words.get(words.size() - 1);
          if (last.end <= last.start) {
            last.end = tag[2];
          }
        }
        text.append(piece);
        continue;
      }
      int lead0 = 0;
      while (lead0 < piece.length() && Character.isWhitespace(piece.charAt(lead0))) {
        lead0++;
      }
      int trail = piece.length();
      while (trail > lead0 && Character.isWhitespace(piece.charAt(trail - 1))) {
        trail--;
      }
      int base = text.length();
      text.append(piece);
      words.add(new Word(base + lead0, base + trail, tag[2]));
    }
    String s = text.toString();
    int trimmedEnd = s.length();
    while (trimmedEnd > 0 && Character.isWhitespace(s.charAt(trimmedEnd - 1))) {
      trimmedEnd--;
    }
    s = s.substring(0, trimmedEnd);
    List<Word> valid = new ArrayList<>(words.size());
    for (Word w : words) {
      if (w.endChar <= s.length() && w.startChar < w.endChar) {
        valid.add(w);
      }
    }
    return new Line(start, s, valid.isEmpty() ? null : valid.toArray(new Word[0]));
  }

  // ID3v2 (USLT: unsynced or LRC text, SYLT: synced)

  private static final int ID3_MAX_FRAME = 1024 * 1024;

  public static @Nullable Result readId3 (File file) throws IOException {
    if (!file.isFile()) {
      return null;
    }
    try (RandomAccessFile f = new RandomAccessFile(file, "r")) {
      byte[] header = new byte[10];
      if (f.read(header) != 10 || header[0] != 'I' || header[1] != 'D' || header[2] != '3') {
        return null;
      }
      int version = header[3] & 0xff;
      int flags = header[5] & 0xff;
      if (version != 3 && version != 4) {
        return null;
      }
      if ((flags & 0x80) != 0 && version == 3) {
        return null; // whole-tag unsynchronisation (rare): not worth it
      }
      long tagEnd = 10 + synchsafe(header, 6);
      long pos = 10;
      if ((flags & 0x40) != 0) {
        byte[] ext = new byte[4];
        f.seek(pos);
        if (f.read(ext) != 4) {
          return null;
        }
        pos += version == 4 ? synchsafe(ext, 0) : 4 + int32(ext, 0);
      }
      String plain = null;
      List<Line> syncedLines = null;
      byte[] fh = new byte[10];
      while (pos + 10 <= tagEnd) {
        f.seek(pos);
        if (f.read(fh) != 10 || fh[0] == 0) {
          break;
        }
        String id = new String(fh, 0, 4, StandardCharsets.ISO_8859_1);
        long size = version == 4 ? synchsafe(fh, 4) : int32(fh, 4) & 0xffffffffL;
        int formatFlags = fh[9] & 0xff;
        pos += 10;
        if (size <= 0 || pos + size > tagEnd) {
          break;
        }
        boolean isUslt = "USLT".equals(id), isSylt = "SYLT".equals(id);
        if ((isUslt || isSylt) && size <= ID3_MAX_FRAME) {
          boolean skip = version == 4 ? (formatFlags & 0x0c) != 0 : (formatFlags & 0xc0) != 0;
          if (!skip) {
            byte[] data = new byte[(int) size];
            f.seek(pos);
            f.readFully(data);
            int start = 0;
            if (version == 4) {
              if ((formatFlags & 0x02) != 0) {
                data = unsynchronise(data);
              }
              if ((formatFlags & 0x01) != 0) {
                start = 4;
              }
            } else if ((formatFlags & 0x20) != 0) {
              start = 1; // group id
            }
            if (isUslt && plain == null) {
              plain = readUslt(data, start);
            } else if (isSylt && syncedLines == null) {
              syncedLines = readSylt(data, start);
            }
          }
        }
        pos += size;
      }
      if (syncedLines != null && !syncedLines.isEmpty()) {
        return new Result(KIND_SYNCED, syncedLines, null, true);
      }
      if (plain != null && !plain.trim().isEmpty()) {
        if (looksLikeLrc(plain)) {
          List<Line> lines = parseLrc(plain);
          if (!lines.isEmpty()) {
            return new Result(KIND_SYNCED, lines, null, true);
          }
        }
        return new Result(KIND_PLAIN, Collections.emptyList(), plain.trim(), true);
      }
      return null;
    }
  }

  private static long synchsafe (byte[] b, int at) {
    return ((b[at] & 0x7f) << 21) | ((b[at + 1] & 0x7f) << 14) | ((b[at + 2] & 0x7f) << 7) | (b[at + 3] & 0x7f);
  }

  private static int int32 (byte[] b, int at) {
    return ((b[at] & 0xff) << 24) | ((b[at + 1] & 0xff) << 16) | ((b[at + 2] & 0xff) << 8) | (b[at + 3] & 0xff);
  }

  private static byte[] unsynchronise (byte[] data) {
    byte[] out = new byte[data.length];
    int n = 0;
    for (int i = 0; i < data.length; i++) {
      out[n++] = data[i];
      if ((data[i] & 0xff) == 0xff && i + 1 < data.length && data[i + 1] == 0) {
        i++;
      }
    }
    byte[] result = new byte[n];
    System.arraycopy(out, 0, result, 0, n);
    return result;
  }

  private static Charset charset (int encoding) {
    switch (encoding) {
      case 1: return StandardCharsets.UTF_16;
      case 2: return StandardCharsets.UTF_16BE;
      case 3: return StandardCharsets.UTF_8;
      default: return StandardCharsets.ISO_8859_1;
    }
  }

  /** The end of the string starting at {@code from} (the index of its terminator, or the data's end). */
  private static int terminator (byte[] data, int from, int encoding) {
    if (encoding == 1 || encoding == 2) {
      for (int i = from; i + 1 < data.length; i += 2) {
        if (data[i] == 0 && data[i + 1] == 0) {
          return i;
        }
      }
      return data.length;
    }
    for (int i = from; i < data.length; i++) {
      if (data[i] == 0) {
        return i;
      }
    }
    return data.length;
  }

  private static int terminatorLength (int encoding) {
    return encoding == 1 || encoding == 2 ? 2 : 1;
  }

  private static String decode (byte[] data, int from, int to, int encoding) {
    if (to <= from) {
      return "";
    }
    return new String(data, from, to - from, charset(encoding)).replace("\ufeff", "");
  }

  private static @Nullable String readUslt (byte[] data, int at) {
    if (data.length < at + 4) {
      return null;
    }
    int encoding = data[at] & 0xff;
    int p = at + 4; // encoding + language
    int descEnd = terminator(data, p, encoding);
    p = Math.min(data.length, descEnd + terminatorLength(encoding));
    int end = terminator(data, p, encoding);
    return decode(data, p, end, encoding).replace("\r\n", "\n").replace('\r', '\n');
  }

  private static @Nullable List<Line> readSylt (byte[] data, int at) {
    if (data.length < at + 6) {
      return null;
    }
    int encoding = data[at] & 0xff;
    int format = data[at + 4] & 0xff;
    if (format != 2) {
      return null; // MPEG frame timestamps: unusable without the frame rate
    }
    int p = at + 6; // encoding, language, format, content type
    int descEnd = terminator(data, p, encoding);
    p = Math.min(data.length, descEnd + terminatorLength(encoding));
    List<Line> lines = new ArrayList<>();
    while (p < data.length) {
      int end = terminator(data, p, encoding);
      String text = decode(data, p, end, encoding);
      p = end + terminatorLength(encoding);
      if (p + 4 > data.length) {
        break;
      }
      long time = int32(data, p) & 0xffffffffL;
      p += 4;
      text = text.replace("\r", "").replaceAll("^\\n+", "").trim();
      lines.add(new Line(time, text, null));
    }
    Collections.sort(lines, (a, b) -> Long.compare(a.start, b.start));
    for (int i = 0; i < lines.size(); i++) {
      Line line = lines.get(i);
      line.end = i + 1 < lines.size() ? lines.get(i + 1).start : line.start + 6000;
    }
    return lines;
  }
}
