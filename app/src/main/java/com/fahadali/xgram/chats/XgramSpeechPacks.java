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

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The language packs of TinyASR ({@link XgramTinySpeech}): picked in Voice to text › Offline languages, downloaded once
 * from Telegram's page on huggingface.co at a fixed revision, and only used when their SHA-256 is the one written here.
 */
public final class XgramSpeechPacks {
  private XgramSpeechPacks () { }

  private static final String ADDRESS = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/7a22af6ecb5b28aab96afb92be6b528b079a4d7d/models/";

  static final class Pack {
    /** Its name once unpacked; the download is this with .gz. */
    final String name;
    final long size;
    final String hash;

    Pack (String name, long size, String hash) {
      this.name = name;
      this.size = size;
      this.hash = hash;
    }

    List<String> languages () {
      return Arrays.asList(name.substring(0, name.indexOf('.')).split("-"));
    }

    File file () {
      return new File(folder(), name);
    }
  }

  /** What every language needs: which parts are speech, where a paragraph ends, and which language it is. */
  static final Pack VOICE = new Pack("silero_vad.onnx", 1936861L, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13"),
    PARAGRAPHS = new Pack("tinypar.tpar", 714826L, "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50"),
    DETECTOR = new Pack("tinylid.bin", 3877996L, "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876");
  private static final Pack[] COMMON = {VOICE, PARAGRAPHS, DETECTOR};

  /** A language in two packs is taken from the first, unless the other is on the phone already. */
  private static final Pack[] PACKS = {
    new Pack("en-ru-uk.tzf", 33400935L, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
    new Pack("en-es-it-pt.tzf", 32201841L, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
    new Pack("hi-mr-ur.tzf", 31845582L, "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed"),
    new Pack("ar.tzf", 31288180L, "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
    new Pack("fa.tzf", 35815690L, "88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
    new Pack("bn.tzf", 35834382L, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791"),
    new Pack("am.tzf", 36730123L, "51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827"),
    new Pack("be.tzf", 36771925L, "550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744"),
    new Pack("bg-sr-hr-bs-sl-mk.tzf", 36792910L, "5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
    new Pack("el.tzf", 35845004L, "d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
    new Pack("en-fa.tzf", 30111631L, "026ec5da9f9eede7619f2c18e1fe2766a389dd6368f998572d2edc7cb9e36411"),
    new Pack("en-km.tzf", 30127841L, "3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590"),
    new Pack("fr-de.tzf", 32274593L, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226"),
    new Pack("gu-bn-pa-si-or-as.tzf", 38290793L, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d"),
    new Pack("he.tzf", 37799563L, "dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365"),
    new Pack("hu-fi-et.tzf", 37774766L, "1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353"),
    new Pack("id-ms.tzf", 31307736L, "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac"),
    new Pack("ja.tzf", 38764152L, "a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7"),
    new Pack("ka-hy.tzf", 36813389L, "28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b"),
    new Pack("kk-ky.tzf", 37766858L, "9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12"),
    new Pack("ko.tzf", 37771646L, "90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0"),
    new Pack("ku.tzf", 36787158L, "142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8"),
    new Pack("lt-lv.tzf", 36807639L, "908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991"),
    new Pack("mn.tzf", 36715471L, "4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295"),
    new Pack("my.tzf", 35838550L, "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"),
    new Pack("nl-sv-no-da-is-af.tzf", 38278216L, "f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234"),
    new Pack("pl-cs-sk.tzf", 31813763L, "66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd"),
    new Pack("ro-sq.tzf", 36809390L, "3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91"),
    new Pack("ta-te-kn-ml.tzf", 38749394L, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
    new Pack("tg.tzf", 36742394L, "362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69"),
    new Pack("th-lo.tzf", 36804870L, "0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8"),
    new Pack("tk.tzf", 36778359L, "17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967"),
    new Pack("tr-az.tzf", 31313496L, "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78"),
    new Pack("tt-ba.tzf", 37754681L, "3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052"),
    new Pack("uz.tzf", 34192838L, "28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546"),
    new Pack("vi.tzf", 36794068L, "57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"),
    new Pack("yue.tzf", 39728127L, "8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e"),
    new Pack("zh.tzf", 37248428L, "533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59")
  };

  static File folder () {
    return new File(AppContext.get().getFilesDir(), "speech");
  }

  // Which languages

  private static Set<String> picked () {
    final Set<String> picked = new LinkedHashSet<>();
    for (String code : Settings.instance().getString(XgramSettings.KEY_SPEECH_LANGUAGES, "").split(",")) {
      if (!code.isEmpty()) {
        picked.add(code);
      }
    }
    return picked;
  }

  private static void save (Set<String> picked) {
    Settings.instance().putString(XgramSettings.KEY_SPEECH_LANGUAGES, android.text.TextUtils.join(",", picked));
  }

  /** The language's own name for the user. */
  public static String nameOf (String code) {
    final String fixed = "no".equals(code) ? "nb" : code;
    final java.util.Locale language = new java.util.Locale(fixed);
    final String name = language.getDisplayLanguage(new java.util.Locale(XgramAutoTranslate.base(XgramAutoTranslate.appLanguage())));
    return name.isEmpty() || name.equals(fixed) ? XgramAutoTranslate.languageName(fixed) : Character.toUpperCase(name.charAt(0)) + name.substring(1);
  }

  /** Every language there is: the app's, the phone's, English and Urdu first, the others by their names. */
  public static List<String> all () {
    final Set<String> all = new LinkedHashSet<>();
    for (Pack pack : PACKS) {
      all.addAll(pack.languages());
    }
    final List<String> sorted = new ArrayList<>(all);
    final List<String> first = new ArrayList<>(picked());
    first.addAll(Arrays.asList(XgramAutoTranslate.base(XgramAutoTranslate.appLanguage()), java.util.Locale.getDefault().getLanguage(), "en", "ur"));
    final java.text.Collator collator = java.text.Collator.getInstance();
    java.util.Collections.sort(sorted, (a, b) -> {
      final int x = first.contains(a) ? first.indexOf(a) : first.size(), y = first.contains(b) ? first.indexOf(b) : first.size();
      return x != y ? Integer.compare(x, y) : collator.compare(nameOf(a), nameOf(b));
    });
    return sorted;
  }

  /** The pack for the language: one that is on the phone (or on its way for another language), else the better one. */
  static Pack packOf (String code) {
    Pack best = null;
    for (Pack pack : PACKS) {
      if (pack.languages().contains(code)) {
        if (progress.containsKey(pack.name) || pack.file().exists()) {
          return pack;
        }
        if (best == null) {
          best = pack;
        }
      }
    }
    return best;
  }

  private static boolean hasCommon () {
    for (Pack pack : COMMON) {
      if (!pack.file().exists()) {
        return false;
      }
    }
    return true;
  }

  private static boolean isHere (String code) {
    final Pack pack = packOf(code);
    return pack != null && pack.file().exists() && hasCommon();
  }

  /** The picked languages that can be heard now. */
  static List<String> ready () {
    final List<String> ready = new ArrayList<>();
    for (String code : picked()) {
      if (isHere(code)) {
        ready.add(code);
      }
    }
    return ready;
  }

  /** Nothing else is picked: what TinyASR heard is English, Urdu or Hindi, and no word of another language. */
  public static boolean areUrduAndEnglish () {
    final Set<String> picked = picked();
    return !picked.isEmpty() && Arrays.asList("en", "ur", "hi").containsAll(picked);
  }

  public static boolean hasAny () {
    return isLoadingAny() || !ready().isEmpty();
  }

  public static boolean isLoading (String code) {
    final Pack pack = packOf(code);
    return pack != null && progress.containsKey(pack.name) && picked().contains(code);
  }

  public static boolean isLoadingAny () {
    return !progress.isEmpty();
  }

  public static boolean isOn (String code) {
    return picked().contains(code) && (isLoading(code) || isHere(code));
  }

  /** The line under a language: how big, how far, or that it is here. */
  public static String stateOf (String code) {
    final Pack pack = packOf(code);
    if (pack == null) {
      return "";
    }
    if (isLoading(code)) {
      final Integer percent = progress.get(pack.name);
      return Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechPackLoading, Integer.toString(percent != null ? percent : 0));
    }
    if (isOn(code)) {
      return Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechPackHere, org.thunderdog.challegram.tool.Strings.buildSize(pack.file().length()));
    }
    if (failed.contains(code)) {
      return Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechPackFailed);
    }
    long size = pack.file().exists() ? 0 : pack.size;
    for (Pack common : COMMON) {
      size += common.file().exists() ? 0 : common.size;
    }
    return size == 0 ? Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechPackHere, org.thunderdog.challegram.tool.Strings.buildSize(pack.file().length())) :
      Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechPackSize, org.thunderdog.challegram.tool.Strings.buildSize(size));
  }

  /** The names of the languages that are on, for the row that opens the list. */
  public static String summary () {
    final StringBuilder names = new StringBuilder();
    for (String code : picked()) {
      if (isOn(code)) {
        names.append(names.length() > 0 ? Lang.getConcatSeparator() : "").append(nameOf(code));
      }
    }
    return names.length() > 0 ? names.toString() : Lang.getString(org.thunderdog.challegram.R.string.XgramSpeechLanguagesNone);
  }

  /** Main thread. On: its pack is downloaded if it isn't here. Off: the pack goes, unless another language is in it. */
  public static void set (String code, boolean on) {
    final Set<String> picked = picked();
    final Pack pack = packOf(code);
    if (pack == null) {
      return;
    }
    failed.remove(code);
    if (on) {
      picked.add(code);
      save(picked);
      if (!isHere(code)) {
        download(pack);
      }
    } else {
      picked.remove(code);
      save(picked);
      boolean isNeeded = false, isAnyNeeded = false;
      for (String other : picked) {
        isNeeded = isNeeded || pack.languages().contains(other);
        isAnyNeeded = true;
      }
      if (!isNeeded) {
        progress.remove(pack.name); // a download under way stops
        runs.remove(pack.name);
        delete(pack);
      }
      if (!isAnyNeeded) {
        for (Pack common : COMMON) {
          delete(common);
        }
      }
    }
    changed();
  }

  private static void delete (Pack pack) {
    final File file = pack.file();
    if (file.exists() && !file.delete()) {
      Log.w("XGram: a speech pack can't be deleted");
    }
  }

  // Downloads

  /** Percent by pack, while it is downloading. */
  private static final Map<String, Integer> progress = new ConcurrentHashMap<>();
  /** The download of each pack that counts: turned off and on again, the one before it is over. */
  private static final Map<String, Object> runs = new ConcurrentHashMap<>();
  private static final Set<String> failed = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
  private static final List<Runnable> listeners = new CopyOnWriteArrayList<>();
  private static @Nullable ExecutorService loader;

  public static void addListener (Runnable listener) {
    listeners.add(listener);
  }

  public static void removeListener (Runnable listener) {
    listeners.remove(listener);
  }

  private static void changed () {
    for (Runnable listener : listeners) {
      UI.post(listener);
    }
  }

  private static void download (Pack pack) {
    if (progress.containsKey(pack.name)) {
      return;
    }
    progress.put(pack.name, 0);
    final Object run = new Object();
    runs.put(pack.name, run);
    if (loader == null) {
      loader = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "XgramSpeechPacks");
        thread.setDaemon(true);
        return thread;
      });
    }
    loader.execute(() -> {
      boolean ok = true;
      final List<Pack> files = new ArrayList<>(Arrays.asList(COMMON));
      files.add(pack);
      long total = 0, before = 0;
      for (Pack file : files) {
        total += file.file().exists() ? 0 : file.size;
      }
      for (Pack file : files) {
        if (ok && !file.file().exists()) {
          ok = runs.get(pack.name) == run && load(file, pack, run, before, total);
          before += file.size;
        }
      }
      final boolean isDone = ok;
      UI.post(() -> {
        if (!runs.remove(pack.name, run)) {
          return;
        }
        progress.remove(pack.name);
        if (!isDone) {
          final Set<String> picked = picked();
          for (String code : pack.languages()) {
            if (picked.remove(code)) {
              failed.add(code);
            }
          }
          save(picked);
        }
        changed();
      });
    });
  }

  /** Counts and hashes what comes in. */
  private static final class Counted extends FilterInputStream {
    final MessageDigest digest;
    final Pack pack;
    final Object run;
    final long before, total;
    long count;
    int percent;

    Counted (InputStream in, MessageDigest digest, Pack pack, Object run, long before, long total) {
      super(in);
      this.digest = digest;
      this.pack = pack;
      this.run = run;
      this.before = before;
      this.total = total;
    }

    @Override
    public int read () throws IOException {
      final byte[] one = new byte[1];
      return read(one, 0, 1) == 1 ? one[0] & 0xff : -1;
    }

    @Override
    public int read (byte[] b, int off, int len) throws IOException {
      if (runs.get(pack.name) != run) {
        throw new IOException("stopped");
      }
      final int read = super.read(b, off, len);
      if (read > 0) {
        digest.update(b, off, read);
        count += read;
        final int now = (int) Math.min(99, (before + count) * 100 / Math.max(1, total));
        if (now != percent) {
          percent = now;
          if (progress.replace(pack.name, now) != null) {
            changed();
          }
        }
      }
      return read;
    }
  }

  /** @param pack the one [file] is downloaded for */
  private static boolean load (Pack file, Pack pack, Object run, long before, long total) {
    final File folder = folder(), part = new File(folder, file.name + ".part");
    if (!folder.isDirectory() && !folder.mkdirs()) {
      return false;
    }
    final OkHttpClient client = new OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build();
    final Request request = new Request.Builder().url(ADDRESS + file.name + ".gz").header("Accept-Encoding", "identity").build();
    try (Response response = client.newCall(request).execute()) {
      final ResponseBody body = response.body();
      if (!response.isSuccessful() || body == null) {
        throw new IOException("HTTP " + response.code());
      }
      final MessageDigest digest = MessageDigest.getInstance("SHA-256");
      final Counted counted = new Counted(body.byteStream(), digest, pack, run, before, total);
      final byte[] buffer = new byte[64 * 1024];
      try (InputStream in = new GZIPInputStream(counted, buffer.length); OutputStream out = new FileOutputStream(part)) {
        for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
          out.write(buffer, 0, read);
        }
        while (counted.read(buffer, 0, buffer.length) != -1) { } // (the hash is of the whole file)
      }
      final StringBuilder hash = new StringBuilder(64);
      for (byte b : digest.digest()) {
        hash.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
      }
      if (!file.hash.contentEquals(hash)) {
        throw new IOException("another file than expected");
      }
      return part.renameTo(file.file());
    } catch (Throwable t) {
      Log.w("XGram: a speech pack didn't download", t);
      return false;
    } finally {
      if (part.exists() && !part.delete()) {
        Log.w("XGram: a part of a speech pack stays");
      }
    }
  }
}
