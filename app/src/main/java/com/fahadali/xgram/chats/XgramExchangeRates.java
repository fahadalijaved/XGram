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

import android.content.Context;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import org.json.JSONException;
import org.json.JSONObject;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Exchange rates for the currency queries of {@link XgramQuickResults}: one table of about 160 currencies against the
 * US dollar from ExchangeRate-API's open access address (no key, updated once a day; its terms ask for a mention of
 * the source, which is in the setting's description).
 * <p>
 * The whole table is downloaded, so what is being converted is never sent. That happens only once a currency query is
 * typed, at most once a day; the last table stays on disk and is used while there is no internet.
 */
public final class XgramExchangeRates {
  private XgramExchangeRates () { }

  private static final String URL = "https://open.er-api.com/v6/latest/USD";
  private static final long MAX_AGE = TimeUnit.DAYS.toMillis(1);
  /** After a failed download the next one waits this long (every typed character asks for the table). */
  private static final long RETRY_DELAY = TimeUnit.MINUTES.toMillis(1);

  private static final class Table {
    /** Units of a currency for one US dollar, by currency code. */
    final Map<String, Double> rates;
    /** When it was downloaded (wall clock). */
    final long time;

    Table (Map<String, Double> rates, long time) {
      this.rates = rates;
      this.time = time;
    }

    boolean isFresh () {
      long age = System.currentTimeMillis() - time;
      return age >= 0 && age < MAX_AGE;
    }
  }

  // UI thread
  private static @Nullable Table table;
  private static boolean loading;
  private static long lastAttempt;
  private static @Nullable Runnable pending;

  /**
   * {@code amount} of the currency {@code from} in the currency {@code to}, or NaN when there is no table yet or it
   * doesn't have one of them. {@code onLoaded} is called (UI thread) when a table arrives.
   */
  @UiThread
  public static double convert (double amount, @NonNull String from, @NonNull String to, @Nullable Runnable onLoaded) {
    Table table = XgramExchangeRates.table;
    if (table == null || !table.isFresh()) {
      load(onLoaded);
    }
    if (table == null) {
      return Double.NaN;
    }
    Double fromRate = table.rates.get(from), toRate = table.rates.get(to);
    if (fromRate == null || toRate == null) {
      return Double.NaN;
    }
    return amount / fromRate * toRate;
  }

  @UiThread
  private static void load (@Nullable Runnable onLoaded) {
    if (loading) {
      pending = onLoaded; // the message box typed in last
      return;
    }
    long now = SystemClock.elapsedRealtime();
    if (lastAttempt != 0 && now - lastAttempt < RETRY_DELAY) {
      return;
    }
    lastAttempt = now;
    loading = true;
    pending = onLoaded;
    final Context context = AppContext.get();
    final boolean readFile = table == null;
    Thread thread = new Thread(() -> {
      final File file = new File(context.getFilesDir(), "xgram_exchange_rates.json");
      final Table saved = readFile ? read(file) : null;
      final boolean isFresh = saved != null && saved.isFresh();
      if (saved != null) {
        UI.post(() -> {
          setTable(saved);
          if (isFresh) {
            onLoadFinished();
          }
        });
      }
      if (isFresh) {
        return;
      }
      final Table downloaded = download(file);
      UI.post(() -> {
        if (downloaded != null) {
          setTable(downloaded);
        }
        onLoadFinished();
      });
    }, "XgramExchangeRates");
    thread.setPriority(Thread.MIN_PRIORITY);
    thread.start();
  }

  @UiThread
  private static void setTable (@NonNull Table newTable) {
    table = newTable;
    Runnable callback = pending;
    if (callback != null) {
      callback.run();
    }
  }

  @UiThread
  private static void onLoadFinished () {
    loading = false;
    pending = null;
  }

  // Background thread

  @WorkerThread
  private static @Nullable Table read (@NonNull File file) {
    if (!file.isFile()) {
      return null;
    }
    try (InputStream in = new FileInputStream(file)) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int count;
      while ((count = in.read(buffer)) != -1) {
        out.write(buffer, 0, count);
      }
      return parse(new String(out.toByteArray(), StandardCharsets.UTF_8), file.lastModified());
    } catch (IOException | JSONException e) {
      return null;
    }
  }

  @WorkerThread
  private static @Nullable Table download (@NonNull File file) {
    OkHttpClient client = new OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .callTimeout(25, TimeUnit.SECONDS)
      .build();
    String text;
    try (Response response = client.newCall(new Request.Builder().url(URL).build()).execute()) {
      ResponseBody body = response.body();
      if (!response.isSuccessful() || body == null) {
        return null;
      }
      text = body.string();
    } catch (IOException e) {
      return null; // offline: the last table is still used
    }
    Table result;
    try {
      result = parse(text, System.currentTimeMillis());
    } catch (JSONException e) {
      return null;
    }
    // Written aside, then renamed: the last table isn't lost when writing fails
    File temp = new File(file.getPath() + ".tmp");
    boolean written;
    try (OutputStream out = new FileOutputStream(temp)) {
      out.write(text.getBytes(StandardCharsets.UTF_8));
      written = true;
    } catch (IOException e) {
      written = false;
    }
    if (!written || !temp.renameTo(file)) {
      //noinspection ResultOfMethodCallIgnored
      temp.delete();
    }
    return result;
  }

  @WorkerThread
  private static @NonNull Table parse (@NonNull String text, long time) throws JSONException {
    JSONObject rates = new JSONObject(text).getJSONObject("rates");
    Map<String, Double> map = new HashMap<>(rates.length() * 2);
    for (Iterator<String> it = rates.keys(); it.hasNext(); ) {
      String code = it.next();
      double rate = rates.optDouble(code, 0);
      if (rate > 0) { // not for NaN either
        map.put(code, rate);
      }
    }
    if (map.isEmpty()) {
      throw new JSONException("No rates");
    }
    return new Table(map, time);
  }
}
