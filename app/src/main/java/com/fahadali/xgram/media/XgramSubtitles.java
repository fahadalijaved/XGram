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
package com.fahadali.xgram.media;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.vkryl.core.StringUtils;

/**
 * Subtitles for a video in the viewer (⋮ > Add subtitles), from a file (SRT, VTT, ASS and SSA) or made on this phone from
 * what is said in it ({@link #make}). They are kept for the video on this phone, so they are there when it is opened again,
 * and can come earlier or later when they don't match it.
 */
public final class XgramSubtitles {
  private XgramSubtitles () { }

  private static final int REQUEST_FILE = 10151;
  private static final int MAX_SIZE = 8 * 1024 * 1024;
  /** The videos whose subtitles are kept; the ones opened longest ago go. */
  private static final int MAX_KEPT = 40;
  private static final int FORMAT = 1;
  public static final int STEP = 500;

  /** What is said, from when to when, in milliseconds. */
  private static final class Cue {
    final long start, end;
    final String text;

    Cue (long start, long end, String text) {
      this.start = start;
      this.end = end;
      this.text = text;
    }
  }

  public static final class Track {
    public final String name;
    private volatile Cue[] cues; // by their start; more come while they are made
    /** How much later they come than the file says. */
    private volatile int shift;

    Track (String name, Cue[] cues, int shift) {
      this.name = name;
      this.cues = cues;
      this.shift = shift;
    }

    /** What shows at {@code time}, null: nothing. */
    public @Nullable String at (long time) {
      final long t = time - shift;
      String result = null;
      for (Cue cue : cues) {
        if (cue.start > t) {
          break;
        }
        if (t < cue.end && !cue.text.equals(result)) {
          result = result == null ? cue.text : result + "\n" + cue.text;
        }
      }
      return result;
    }

    public int shift () {
      return shift;
    }

    private void add (Cue cue) {
      final Cue[] more = Arrays.copyOf(cues, cues.length + 1);
      more[more.length - 1] = cue;
      cues = more;
    }
  }

  // Kept for a video

  /** The tracks read since the app started, by video; a null one: it has none. On the UI thread. */
  private static final Map<String, Track> tracks = new HashMap<>();

  private static @Nullable String keyOf (@Nullable TdApi.File file) {
    final String id = file != null && file.remote != null ? file.remote.uniqueId : null;
    return StringUtils.isEmpty(id) ? null : id;
  }

  public static boolean canHave (@Nullable TdApi.File file) {
    return keyOf(file) != null;
  }

  public interface Callback {
    void onSubtitles (@Nullable Track track);
  }

  /** Gives the subtitles kept for the video, at once when they were read before. */
  @UiThread
  public static void get (@Nullable TdApi.File file, @NonNull Callback callback) {
    final String key = keyOf(file);
    if (key == null || tracks.containsKey(key)) {
      callback.onSubtitles(key != null ? tracks.get(key) : null);
      return;
    }
    Background.instance().post(() -> {
      final Track track = read(key);
      UI.post(() -> {
        if (!tracks.containsKey(key)) {
          tracks.put(key, track);
        }
        callback.onSubtitles(tracks.get(key));
      });
    });
  }

  @UiThread
  public static void remove (@NonNull TdApi.File file) {
    final Making making = makings.remove(keyOf(file));
    if (making != null) {
      making.isStopped = true;
    }
    put(keyOf(file), null);
  }

  // Made on this phone

  private static final class Making {
    volatile boolean isStopped;
    volatile long heardTo;
  }

  private static final Map<String, Making> makings = new HashMap<>();

  /** They are being made: until where the video was heard, in milliseconds; -1: they aren't. */
  @UiThread
  public static long madeTo (@NonNull TdApi.File file) {
    final Making making = makings.get(keyOf(file));
    return making != null ? making.heardTo : -1;
  }

  /**
   * TinyASR hears the video (Voice to text › Offline languages) and its words show while it goes on. It goes on when the
   * video is closed, until the end or {@link #remove}.
   */
  @UiThread
  public static void make (@NonNull org.thunderdog.challegram.telegram.Tdlib tdlib, @NonNull TdApi.File file, @NonNull Runnable onChanged) {
    final String key = keyOf(file);
    if (key == null || makings.containsKey(key)) {
      return;
    }
    final Making making = new Making();
    final Track track = new Track(Lang.getString(R.string.XgramSubtitlesMade), new Cue[0], 0);
    makings.put(key, making);
    tracks.put(key, track);
    onChanged.run();
    UI.showToast(R.string.XgramSubtitlesStarted, Toast.LENGTH_SHORT);
    com.fahadali.xgram.chats.XgramTinySpeech.subtitles(tdlib, file, new com.fahadali.xgram.chats.XgramTinySpeech.SubtitlesListener() {
      @Override
      public void onLine (long start, long end, String text) {
        track.add(new Cue(start, end, text));
      }

      @Override
      public void onHeard (long until) {
        making.heardTo = until;
      }

      @Override
      public boolean isStopped () {
        return making.isStopped;
      }

      @Override
      public void onDone (@Nullable String error) {
        if (making.isStopped) {
          return;
        }
        makings.remove(key);
        if (track.cues.length > 0) {
          put(key, track); // also when something went wrong at the end: they are right until there
        } else {
          tracks.put(key, null);
          onChanged.run();
        }
        if (error != null) {
          UI.showToast(error, Toast.LENGTH_LONG);
        } else if (track.cues.length == 0) {
          UI.showToast(R.string.XgramSubtitlesNobody, Toast.LENGTH_SHORT);
        }
      }
    });
  }

  /** @return how much later they come now */
  @UiThread
  public static int move (@NonNull TdApi.File file, @NonNull Track track, int by) {
    track.shift += by;
    put(keyOf(file), track);
    return track.shift;
  }

  @UiThread
  private static void put (@Nullable String key, @Nullable Track track) {
    if (key != null) {
      tracks.put(key, track);
      Background.instance().post(() -> write(key, track));
    }
  }

  private static File folder () {
    return new File(AppContext.get().getFilesDir(), "xgram_subtitles");
  }

  /** The video's id has letters, digits, - and _ only. */
  private static File fileOf (String key) {
    return new File(folder(), key.replaceAll("[^A-Za-z0-9_-]", "_"));
  }

  @WorkerThread
  private static @Nullable Track read (String key) {
    final File file = fileOf(key);
    if (!file.isFile()) {
      return null;
    }
    try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
      if (in.readInt() != FORMAT) {
        return null;
      }
      final String name = in.readUTF();
      final int shift = in.readInt();
      final Cue[] cues = new Cue[in.readInt()];
      for (int i = 0; i < cues.length; i++) {
        cues[i] = new Cue(in.readLong(), in.readLong(), in.readUTF());
      }
      //noinspection ResultOfMethodCallIgnored
      file.setLastModified(System.currentTimeMillis());
      return new Track(name, cues, shift);
    } catch (Throwable t) {
      Log.w("Subtitles: cannot read the kept ones", t);
      return null;
    }
  }

  @WorkerThread
  private static void write (String key, @Nullable Track track) {
    final File file = fileOf(key);
    if (track == null) {
      if (file.exists() && !file.delete()) {
        Log.w("Subtitles: cannot delete the kept ones");
      }
      return;
    }
    final File folder = folder(), unfinished = new File(folder, "unfinished");
    if (!folder.isDirectory() && !folder.mkdirs()) {
      return;
    }
    try {
      try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(unfinished)))) {
        out.writeInt(FORMAT);
        out.writeUTF(track.name);
        out.writeInt(track.shift);
        out.writeInt(track.cues.length);
        for (Cue cue : track.cues) {
          out.writeLong(cue.start);
          out.writeLong(cue.end);
          out.writeUTF(cue.text);
        }
      }
      if (!unfinished.renameTo(file)) {
        throw new IOException("Cannot rename");
      }
      final File[] kept = folder.listFiles();
      if (kept != null && kept.length > MAX_KEPT) {
        final Map<File, Long> times = new HashMap<>(); // read once: they must not change while sorting
        for (File one : kept) {
          times.put(one, one.lastModified());
        }
        Arrays.sort(kept, (a, b) -> Long.compare(times.get(a), times.get(b)));
        for (int i = 0; i < kept.length - MAX_KEPT; i++) {
          //noinspection ResultOfMethodCallIgnored
          kept[i].delete();
        }
      }
    } catch (Throwable t) {
      Log.w("Subtitles: cannot keep them", t);
    }
  }

  // Picking

  @UiThread
  public static void pick (@NonNull BaseActivity activity, @NonNull TdApi.File video, @NonNull Runnable onPicked) {
    final String key = keyOf(video);
    // Few apps know a type for these files: all of them can be picked
    final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
    activity.putActivityResultHandler(REQUEST_FILE, (requestCode, resultCode, data) -> {
      final Uri uri = resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
      if (uri == null || key == null) {
        return;
      }
      Background.instance().post(() -> {
        final ContentResolver resolver = AppContext.get().getContentResolver();
        final String name = nameOf(resolver, uri);
        Cue[] cues = null;
        try {
          cues = parse(decode(load(resolver, uri)));
        } catch (Throwable t) {
          Log.w("Subtitles: cannot read the file", t);
        }
        if (cues == null || cues.length == 0) {
          UI.showToast(Lang.getString(R.string.XgramSubtitlesNone, name), Toast.LENGTH_LONG);
          return;
        }
        final Track track = new Track(name, cues, 0);
        UI.post(() -> {
          final Making making = makings.remove(key); // the picked file counts, not those being made
          if (making != null) {
            making.isStopped = true;
          }
          put(key, track);
          onPicked.run();
        });
      });
    });
    try {
      activity.startActivityForResult(intent, REQUEST_FILE);
    } catch (Throwable t) {
      UI.showToast(R.string.NoFilePicker, Toast.LENGTH_SHORT);
    }
  }

  private static String nameOf (ContentResolver resolver, Uri uri) {
    try (Cursor c = resolver.query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      final String name = c != null && c.moveToFirst() ? c.getString(0) : null;
      if (!StringUtils.isEmpty(name)) {
        return name;
      }
    } catch (Throwable t) {
      Log.w("Subtitles: no name", t);
    }
    return Lang.getString(R.string.XgramSubtitles);
  }

  private static byte[] load (ContentResolver resolver, Uri uri) throws IOException {
    try (InputStream in = resolver.openInputStream(uri)) {
      if (in == null) {
        throw new IOException("No stream");
      }
      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      final byte[] buffer = new byte[64 * 1024];
      int count;
      while ((count = in.read(buffer)) != -1) {
        out.write(buffer, 0, count);
        if (out.size() > MAX_SIZE) {
          throw new IOException("Too large for subtitles"); // a video picked by mistake
        }
      }
      return out.toByteArray();
    }
  }

  // Reading

  /** UTF-8 and UTF-16; an older file is in the letters of its time, which its language's, or else the phone's, tells. */
  static String decode (byte[] data) {
    final int n = data.length;
    if (n >= 3 && data[0] == (byte) 0xef && data[1] == (byte) 0xbb && data[2] == (byte) 0xbf) {
      return new String(data, 3, n - 3, StandardCharsets.UTF_8);
    }
    if (n >= 2 && data[0] == (byte) 0xff && data[1] == (byte) 0xfe) {
      return new String(data, 2, n - 2, StandardCharsets.UTF_16LE);
    }
    if (n >= 2 && data[0] == (byte) 0xfe && data[1] == (byte) 0xff) {
      return new String(data, 2, n - 2, StandardCharsets.UTF_16BE);
    }
    try {
      return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
    } catch (CharacterCodingException e) {
      return new String(data, oldCharset());
    }
  }

  private static Charset oldCharset () {
    final String name;
    switch (Locale.getDefault().getLanguage()) {
      case "ar": case "ur": case "fa": case "ps":
        name = "windows-1256";
        break;
      case "ru": case "uk": case "be": case "bg": case "sr": case "mk": case "kk":
        name = "windows-1251";
        break;
      case "pl": case "cs": case "sk": case "hu": case "ro": case "hr": case "sl":
        name = "windows-1250";
        break;
      case "el":
        name = "windows-1253";
        break;
      case "tr": case "az":
        name = "windows-1254";
        break;
      case "he": case "iw":
        name = "windows-1255";
        break;
      case "vi":
        name = "windows-1258";
        break;
      case "zh":
        name = "GB18030";
        break;
      case "ja":
        name = "Shift_JIS";
        break;
      case "ko":
        name = "EUC-KR";
        break;
      default:
        name = "windows-1252";
        break;
    }
    try {
      return Charset.forName(name);
    } catch (Throwable t) {
      return StandardCharsets.ISO_8859_1;
    }
  }

  /** "00:01:02,500 --> 00:01:04,000", in VTT also without the hours and with settings after it. */
  private static final Pattern TIMES = Pattern.compile("^\\s*(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{1,2})[,.:](\\d{1,3})\\s*-+>\\s*(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{1,2})[,.:](\\d{1,3}).*$");
  private static final Pattern NUMBER = Pattern.compile("^\\s*\\d+\\s*$");
  private static final Pattern ASS_TIME = Pattern.compile("^\\s*(\\d+):(\\d{1,2}):(\\d{1,2})[.:,](\\d{1,3})\\s*$");
  private static final Pattern TAGS = Pattern.compile("</?[A-Za-z][^<>]*>|<\\d[\\d:.]*>|\\{\\\\[^{}]*\\}");

  static Cue[] parse (String text) {
    final String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    final List<Cue> cues = new ArrayList<>();
    boolean isAss = false, isVtt = false;
    for (String line : lines) {
      final String s = line.trim();
      if (!s.isEmpty()) {
        isVtt = s.startsWith("WEBVTT");
        isAss = s.startsWith("["); // [Script Info]
        break;
      }
    }
    if (isAss) {
      parseAss(lines, cues);
    } else {
      parseTimed(lines, isVtt, cues);
    }
    Collections.sort(cues, (a, b) -> Long.compare(a.start, b.start)); // stable: lines of one moment stay in order
    return cues.toArray(new Cue[0]);
  }

  private static void parseTimed (String[] lines, boolean isVtt, List<Cue> out) {
    int i = 0;
    while (i < lines.length) {
      final Matcher m = TIMES.matcher(lines[i++]);
      if (!m.matches()) {
        continue;
      }
      final long start = time(m.group(1), m.group(2), m.group(3), m.group(4)), end = time(m.group(5), m.group(6), m.group(7), m.group(8));
      final List<String> said = new ArrayList<>();
      while (i < lines.length && !TIMES.matcher(lines[i]).matches()) {
        if (isVtt && lines[i].trim().isEmpty()) {
          break; // what follows may be a note or a style
        }
        said.add(lines[i++]);
      }
      // In SRT an empty line may be a part of it, so it ends at the next times, and the number over those isn't said
      if (!isVtt && i < lines.length) {
        int last = said.size() - 1;
        if (last >= 0 && NUMBER.matcher(said.get(last)).matches() && (last == 0 || said.get(last - 1).trim().isEmpty())) {
          said.remove(last);
        }
      }
      add(out, start, end, join(said));
    }
  }

  private static void parseAss (String[] lines, List<Cue> out) {
    int startAt = 1, endAt = 2, textAt = 9; // as in nearly every file
    boolean inEvents = false;
    for (String line : lines) {
      final String s = line.trim();
      if (s.startsWith("[")) {
        inEvents = s.equalsIgnoreCase("[Events]");
      } else if (inEvents && s.regionMatches(true, 0, "Format:", 0, 7)) {
        final String[] fields = s.substring(7).split(",");
        for (int i = 0; i < fields.length; i++) {
          final String field = fields[i].trim().toLowerCase(Locale.ROOT);
          if (field.equals("start")) {
            startAt = i;
          } else if (field.equals("end")) {
            endAt = i;
          } else if (field.equals("text")) {
            textAt = i;
          }
        }
      } else if (inEvents && s.regionMatches(true, 0, "Dialogue:", 0, 9)) {
        final String[] fields = s.substring(9).split(",", textAt + 1); // the text is last and may have commas
        if (fields.length <= Math.max(textAt, Math.max(startAt, endAt))) {
          continue;
        }
        final Matcher start = ASS_TIME.matcher(fields[startAt]), end = ASS_TIME.matcher(fields[endAt]);
        final String text = fields[textAt];
        if (start.matches() && end.matches() && !text.matches(".*\\\\p[1-9].*")) { // \p: a drawing
          add(out, time(start.group(1), start.group(2), start.group(3), start.group(4)), time(end.group(1), end.group(2), end.group(3), end.group(4)),
            text.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "));
        }
      }
    }
  }

  private static long time (@Nullable String hours, String minutes, String seconds, String fraction) {
    final int part = Integer.parseInt(fraction);
    final long ms = fraction.length() == 1 ? part * 100L : fraction.length() == 2 ? part * 10L : part;
    return ((hours != null ? Long.parseLong(hours) : 0L) * 60L + Long.parseLong(minutes)) * 60_000L + Long.parseLong(seconds) * 1000L + ms;
  }

  private static String join (List<String> lines) {
    final StringBuilder b = new StringBuilder();
    for (String line : lines) {
      b.append(line).append('\n');
    }
    return b.toString();
  }

  private static void add (List<Cue> out, long start, long end, String raw) {
    final StringBuilder b = new StringBuilder();
    for (String line : TAGS.matcher(raw).replaceAll("").split("\n")) {
      final String s = line.replace("&nbsp;", " ").replace("&lrm;", "").replace("&rlm;", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim();
      if (!s.isEmpty()) {
        b.append(b.length() > 0 ? "\n" : "").append(s);
      }
    }
    // Kept with writeUTF, which takes 64 KB; nobody reads that much at once either
    if (end > start && b.length() > 0) {
      out.add(new Cue(start, end, b.length() > 2000 ? b.substring(0, 2000) : b.toString()));
    }
  }

  // Drawing

  /** Draws what is said over a video: white on a dark, see-through card, at the bottom in the middle. */
  public static final class Painter {
    private final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF card = new RectF();
    private @Nullable StaticLayout layout;
    private String layoutText;
    private int layoutWidth;

    public Painter () {
      paint.setColor(0xffffffff);
      paint.setTypeface(Fonts.getRobotoMedium());
      back.setColor(0xa6000000);
    }

    /**
     * @param videoWidth of the picture on the screen; larger text on a larger one
     * @param bottom where the card ends
     */
    @SuppressWarnings("deprecation")
    public void draw (Canvas c, String text, int viewWidth, int videoWidth, int bottom) {
      final float size = Math.max(Screen.sp(16f), Math.min(Screen.sp(24f), videoWidth * .04f));
      // A tall video in a wide window: the lines may be wider than it
      final int width = Math.min(viewWidth, Math.max(videoWidth, Screen.dp(360f))) - Screen.dp(48f);
      if (width <= 0) {
        return;
      }
      if (layout == null || layoutWidth != width || paint.getTextSize() != size || !text.equals(layoutText)) {
        paint.setTextSize(size);
        layout = new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
        layoutText = text;
        layoutWidth = width;
      }
      float widest = 0f;
      for (int i = 0; i < layout.getLineCount(); i++) {
        widest = Math.max(widest, layout.getLineWidth(i));
      }
      final float padH = Screen.dp(10f), padV = Screen.dp(5f), centerX = viewWidth / 2f, radius = Screen.dp(10f);
      final float top = bottom - layout.getHeight() - padV * 2f;
      card.set(centerX - widest / 2f - padH, top, centerX + widest / 2f + padH, bottom);
      c.drawRoundRect(card, radius, radius, back);
      c.save();
      c.translate(centerX - width / 2f, top + padV);
      layout.draw(c);
      c.restore();
    }
  }
}
