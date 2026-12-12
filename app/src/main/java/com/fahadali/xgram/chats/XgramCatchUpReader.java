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
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.UI;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import me.vkryl.core.ColorUtils;

/**
 * XGram Catch Up's Listen: Gemini's voice (with the user's key) or the phone's text-to-speech reads the points one
 * after another, karaoke style. The point
 * being read stays bright and grows a little while the others fade back; inside it, the words already spoken take the
 * accent color and the word being spoken glows, and the list scrolls along.
 */
final class XgramCatchUpReader extends UtteranceProgressListener {
  static final int IDLE = 0, PREPARING = 1, READING = 2;

  interface Listener {
    void onStateChanged (int state);
  }

  private static final float DIM = .35f, CURRENT_SCALE = 1.02f;
  /** Google's speech engine: the natural voices Maps and Gemini use, when the phone has it. */
  private static final String GOOGLE_TTS = "com.google.android.tts";

  private final Context context;
  private final List<TextView> rows;
  private final List<String> texts;
  /** Characters shown before each text in its row (the classic look's bullet). */
  private final int prefix;
  private final int textColor, accentColor;
  @Nullable private final ScrollView scrollView;
  private final Listener listener;

  @Nullable private TextToSpeech tts;
  @Nullable private XgramCatchUpVoice.Player player;
  /** Bumped on every start and stop, so an answer for an older start is ignored. */
  private int generation;
  private boolean reading;
  private int current = -1;

  XgramCatchUpReader (Context context, List<TextView> rows, List<String> texts, int prefix, int textColor, int accentColor, @Nullable ScrollView scrollView, Listener listener) {
    this.context = context;
    this.rows = rows;
    this.texts = texts;
    this.prefix = prefix;
    this.textColor = textColor;
    this.accentColor = accentColor;
    this.scrollView = scrollView;
    this.listener = listener;
  }

  boolean isReading () {
    return reading;
  }

  void toggle () {
    if (reading) {
      stop();
    } else {
      start();
    }
  }

  private void start () {
    reading = true;
    final int started = ++generation;
    XgramSettings settings = XgramSettings.instance();
    String key = settings.geminiKey();
    int voice = settings.catchUpVoice();
    boolean gemini = voice == XgramSettings.CATCHUP_VOICE_GEMINI || (voice == XgramSettings.CATCHUP_VOICE_AUTO && !key.isEmpty());
    if (gemini && key.isEmpty()) {
      UI.showToast(org.thunderdog.challegram.R.string.XgramCatchUpVoiceNoKey, android.widget.Toast.LENGTH_LONG);
      gemini = false;
    } else if (gemini && XgramCatchUpVoice.allOutOfQuota()) {
      UI.showToast(org.thunderdog.challegram.R.string.XgramCatchUpVoiceQuota, android.widget.Toast.LENGTH_LONG);
      gemini = false;
    }
    if (gemini) {
      listener.onStateChanged(PREPARING);
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < texts.size(); i++) {
        if (i > 0) {
          b.append("\n\n<long pause>\n\n");
        }
        b.append(texts.get(i));
      }
      XgramCatchUpVoice.synthesize(b.toString(), key, settings.catchUpGeminiVoice(), settings.catchUpTtsModel(), settings.catchUpSpeed(), (audio, error) -> UI.post(() -> {
        if (!reading || started != generation) {
          return;
        }
        if (audio == null) {
          UI.showToast(XgramCatchUpVoice.allOutOfQuota() ? error : Lang.getString(org.thunderdog.challegram.R.string.XgramCatchUpVoiceFailed, error), android.widget.Toast.LENGTH_LONG);
          startPhone();
          return;
        }
        playGemini(audio, started);
      }));
      return;
    }
    startPhone();
  }

  // Gemini's voice: one audio for all the points; the pauses in it say where each point starts

  private long[] starts;

  private void playGemini (XgramCatchUpVoice.Audio audio, int started) {
    try {
      player = new XgramCatchUpVoice.Player(audio);
    } catch (Throwable t) {
      UI.showToast(Lang.getString(org.thunderdog.challegram.R.string.XgramCatchUpVoiceFailed, t.getMessage()), android.widget.Toast.LENGTH_LONG);
      startPhone();
      return;
    }
    int[] weights = new int[texts.size()];
    for (int i = 0; i < weights.length; i++) {
      weights[i] = Math.max(1, texts.get(i).length());
    }
    starts = XgramCatchUpVoice.partStarts(audio, texts.size(), weights);
    listener.onStateChanged(READING);
    player.play();
    tick(started);
  }

  private void tick (int started) {
    if (!reading || started != generation || player == null) {
      return;
    }
    long position = player.getPositionMs();
    if (position >= player.getDurationMs()) {
      stop();
      return;
    }
    int index = 0;
    while (index + 1 < starts.length && starts[index + 1] <= position) {
      index++;
    }
    if (index != current) {
      focus(index);
    }
    long from = starts[index];
    long to = index + 1 < starts.length ? starts[index + 1] - 700 : player.getDurationMs() - 300;
    String text = texts.get(index);
    float fraction = to > from ? Math.max(0f, Math.min(1f, (position - from) / (float) (to - from))) : 1f;
    int at = Math.min(text.length(), Math.round(fraction * text.length()));
    int wordStart = at, wordEnd = at;
    while (wordStart > 0 && !Character.isWhitespace(text.charAt(wordStart - 1))) wordStart--;
    while (wordEnd < text.length() && !Character.isWhitespace(text.charAt(wordEnd))) wordEnd++;
    highlight(index, wordStart, wordEnd);
    UI.post(() -> tick(started), 50);
  }

  // The phone's voice

  private void startPhone () {
    listener.onStateChanged(READING);
    if (tts != null) {
      speakAll();
      return;
    }
    TextToSpeech.OnInitListener onInit = status -> UI.post(() -> {
      if (!reading || tts == null) {
        return;
      }
      if (status != TextToSpeech.SUCCESS) {
        UI.showToast(org.thunderdog.challegram.R.string.XgramCatchUpListenFailed, android.widget.Toast.LENGTH_SHORT);
        stop();
        return;
      }
      tts.setOnUtteranceProgressListener(this);
      pickVoice(tts);
      speakAll();
    });
    tts = newSpeech(context, onInit);
  }

  /** The phone's speech engine: Google's when the phone has it (the natural voices Maps uses), else the default. */
  static TextToSpeech newSpeech (Context context, TextToSpeech.OnInitListener onInit) {
    return hasGoogleEngine(context) ? new TextToSpeech(context.getApplicationContext(), onInit, GOOGLE_TTS) : new TextToSpeech(context.getApplicationContext(), onInit);
  }

  private static boolean hasGoogleEngine (Context context) {
    try {
      context.getPackageManager().getPackageInfo(GOOGLE_TTS, 0);
      return true;
    } catch (Throwable t) {
      return false;
    }
  }

  /**
   * The best voice for the phone's language: highest quality, and among equals Google's online voices (the
   * natural-sounding ones), then installed ones. Keeps the engine's default when it lists nothing usable.
   */
  static void pickVoice (@Nullable TextToSpeech tts) {
    if (tts == null) {
      return;
    }
    try {
      Set<Voice> voices = tts.getVoices();
      if (voices == null || voices.isEmpty()) {
        return;
      }
      Locale locale = Locale.getDefault();
      Voice best = null;
      int bestScore = Integer.MIN_VALUE;
      for (Voice voice : voices) {
        Locale l = voice.getLocale();
        if (l == null || !l.getLanguage().equals(locale.getLanguage())) {
          continue;
        }
        Set<String> features = voice.getFeatures();
        if (features != null && features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && !voice.isNetworkConnectionRequired()) {
          continue;
        }
        int score = voice.getQuality() * 10;
        if (voice.isNetworkConnectionRequired()) score += 5;
        if (l.getCountry().equals(locale.getCountry())) score += 3;
        if (voice.getLatency() <= Voice.LATENCY_NORMAL) score += 1;
        if (score > bestScore) {
          bestScore = score;
          best = voice;
        }
      }
      if (best != null) {
        tts.setVoice(best);
        org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: reading with %s (%s, quality %d, online %b)", best.getName(), tts.getDefaultEngine(), best.getQuality(), best.isNetworkConnectionRequired());
      }
    } catch (Throwable t) {
      org.thunderdog.challegram.Log.e(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: no voice list", t);
    }
  }

  private void speakAll () {
    if (tts == null) {
      return;
    }
    int speed = XgramSettings.instance().catchUpSpeed();
    tts.setSpeechRate(speed == XgramSettings.CATCHUP_SPEED_SLOW ? .85f : speed == XgramSettings.CATCHUP_SPEED_FAST ? 1.2f : 1f);
    for (int i = 0; i < texts.size(); i++) {
      Bundle params = new Bundle();
      tts.speak(texts.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, params, "p" + i);
      tts.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, "gap" + i);
    }
  }

  /** Stops reading and puts every row back as it was. */
  void stop () {
    reading = false;
    generation++;
    current = -1;
    if (tts != null) {
      tts.stop();
    }
    if (player != null) {
      player.release();
      player = null;
    }
    for (int i = 0; i < rows.size(); i++) {
      TextView row = rows.get(i);
      row.setText(rowText(i));
      row.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
    }
    listener.onStateChanged(IDLE);
  }

  /** The sheet closed: let go of the speech engine. */
  void release () {
    reading = false;
    generation++;
    if (player != null) {
      player.release();
      player = null;
    }
    if (tts != null) {
      tts.stop();
      tts.shutdown();
      tts = null;
    }
  }

  private String rowText (int index) {
    return prefix > 0 ? "• " + texts.get(index) : texts.get(index);
  }

  private static int indexOf (String utteranceId) {
    if (utteranceId == null || !utteranceId.startsWith("p")) {
      return -1;
    }
    try {
      return Integer.parseInt(utteranceId.substring(1));
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private void focus (int index) {
    current = index;
    for (int i = 0; i < rows.size(); i++) {
      TextView row = rows.get(i);
      boolean isCurrent = i == index;
      if (!isCurrent) {
        row.setText(rowText(i));
      }
      row.animate()
        .alpha(isCurrent ? 1f : DIM)
        .scaleX(isCurrent ? CURRENT_SCALE : 1f)
        .scaleY(isCurrent ? CURRENT_SCALE : 1f)
        .setDuration(260)
        .start();
    }
    if (scrollView != null && index >= 0 && index < rows.size()) {
      View row = rows.get(index);
      int target = Math.max(0, row.getTop() - (scrollView.getHeight() - row.getHeight()) / 3);
      scrollView.smoothScrollTo(0, target);
    }
    highlight(index, 0, 0);
  }

  /** Spoken part [0, end) in the accent color, the word [start, end) glowing, the rest a little faded. */
  private void highlight (int index, int start, int end) {
    if (index < 0 || index >= rows.size()) {
      return;
    }
    String text = rowText(index);
    int from = Math.min(text.length(), start + prefix);
    int to = Math.min(text.length(), end + prefix);
    SpannableString s = new SpannableString(text);
    s.setSpan(new ForegroundColorSpan(ColorUtils.alphaColor(.6f, textColor)), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    if (to > 0) {
      s.setSpan(new ForegroundColorSpan(accentColor), 0, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    if (to > from) {
      s.setSpan(new BackgroundColorSpan(ColorUtils.alphaColor(.22f, accentColor)), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      s.setSpan(new StyleSpan(Typeface.BOLD), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    rows.get(index).setText(s);
  }

  // UtteranceProgressListener (on the speech engine's thread)

  @Override
  public void onStart (String utteranceId) {
    int index = indexOf(utteranceId);
    if (index >= 0) {
      UI.post(() -> {
        if (reading) {
          focus(index);
        }
      });
    }
  }

  @Override
  public void onRangeStart (String utteranceId, int start, int end, int frame) {
    int index = indexOf(utteranceId);
    if (index >= 0) {
      UI.post(() -> {
        if (reading && current == index) {
          highlight(index, start, end);
        }
      });
    }
  }

  @Override
  public void onDone (String utteranceId) {
    int index = indexOf(utteranceId);
    if (index >= 0) {
      UI.post(() -> {
        if (reading && current == index) {
          highlight(index, texts.get(index).length(), texts.get(index).length());
        }
      });
    }
    if (("gap" + (texts.size() - 1)).equals(utteranceId)) {
      UI.post(() -> {
        if (reading) {
          stop();
        }
      });
    }
  }

  @Override
  @SuppressWarnings("deprecation")
  public void onError (String utteranceId) {
    UI.post(() -> {
      if (reading) {
        stop();
      }
    });
  }
}
