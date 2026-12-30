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
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * As Telegram's voice-to-text while recording (VoiceLive), in XGram's voice preview: "Transcribe" turns the recording
 * into text with the engine picked in Voice to text, as the voice messages of a chat (XgramSpeech); then "Edit" puts
 * the words in the message box instead of the voice, "Send as text" sends them instead.
 */
public final class XgramVoiceTranscript extends LinearLayout {
  public interface Host {
    @Nullable Tdlib tdlib ();
    /** The recording as a file that can be read, or null when there is none. */
    @Nullable TdApi.File recordFile ();
    /** Recorded for a secret chat: it is only heard on this phone. */
    boolean isSecret ();
    void useText (String text, boolean send);
  }

  private final Host host;
  private final TextView chip, text, edit, sendText;
  private final LinearLayout actions;
  private String result = "";
  private boolean running;
  private int generation;

  public XgramVoiceTranscript (Context context, Host host) {
    super(context);
    this.host = host;
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_HORIZONTAL);
    final boolean m3 = XgramExpressive.isEnabled();
    final int card = m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.fillingColor();
    final int onCard = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
    final int accent = m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink);

    text = new TextView(context);
    text.setTextColor(onCard);
    text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    text.setMaxLines(8);
    text.setPadding(Screen.dp(16f), Screen.dp(12f), Screen.dp(16f), Screen.dp(6f));
    actions = new LinearLayout(context);
    actions.setOrientation(HORIZONTAL);
    actions.setGravity(Gravity.END);
    edit = action(context, R.string.XgramVoiceTextEdit, accent);
    sendText = action(context, R.string.XgramVoiceTextSend, accent);
    actions.addView(edit);
    actions.addView(sendText);
    LinearLayout cardView = new LinearLayout(context);
    cardView.setOrientation(VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(card);
    bg.setCornerRadius(Screen.dp(m3 ? 20f : 12f));
    cardView.setBackground(bg);
    cardView.setElevation(Screen.dp(3f));
    cardView.addView(text);
    cardView.addView(actions);
    cardView.setVisibility(GONE);
    LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    // The round buttons of the recording stand on the right in every language: they were over the card's own buttons
    cardParams.leftMargin = Screen.dp(8f);
    cardParams.rightMargin = Screen.dp(m3 ? 72f : 62f);
    cardParams.gravity = Gravity.LEFT; // centered, a column moves it by the difference of its margins as well: out of the screen on the left
    addView(cardView, cardParams);

    chip = new TextView(context);
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
    chip.setTextColor(onCard);
    chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    chip.setTypeface(Fonts.getRobotoMedium());
    chip.setGravity(Gravity.CENTER);
    chip.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    GradientDrawable chipBg = new GradientDrawable();
    chipBg.setColor(card);
    chipBg.setCornerRadius(Screen.dp(18f));
    chip.setBackground(chipBg);
    chip.setElevation(Screen.dp(2f));
    chip.setOnClickListener(v -> start());
    final LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(36f));
    chipParams.topMargin = Screen.dp(8f);
    chipParams.bottomMargin = m3 ? Screen.dp(15f) : 0; // in one line with the round button that records on
    addView(chip, chipParams);

    edit.setOnClickListener(v -> host.useText(result, false));
    sendText.setOnClickListener(v -> host.useText(result, true));
  }

  private static TextView action (Context context, int res, int color) {
    TextView view = new TextView(context);
    view.setText(Lang.getString(res));
    view.setTextColor(color);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    view.setTypeface(Fonts.getRobotoMedium());
    view.setGravity(Gravity.CENTER);
    view.setPadding(Screen.dp(14f), 0, Screen.dp(14f), 0);
    view.setBackgroundResource(R.drawable.bg_btn_header);
    view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(44f)));
    return view;
  }

  public static boolean isSupported () {
    final XgramSettings settings = XgramSettings.instance();
    final int engine = settings.speechEngine();
    return (engine != XgramSettings.SPEECH_AUTO && engine != XgramSettings.SPEECH_PHONE) || !settings.geminiKey().isEmpty() || XgramLocalSpeech.isSupported() || XgramTinySpeech.isReady();
  }

  /** The picked engine, or each that can in turn: as XgramSpeech does, and only on the phone for a secret chat. */
  private static List<Integer> engines (Tdlib tdlib, boolean isSecret) {
    final XgramSettings settings = XgramSettings.instance();
    final int engine = settings.speechEngine();
    final List<Integer> engines = new ArrayList<>();
    if (engine == XgramSettings.SPEECH_TINY || engine == XgramSettings.SPEECH_PHONE) {
      engines.add(engine);
      return engines;
    }
    if (!isSecret) {
      if (engine == XgramSettings.SPEECH_GEMINI) {
        engines.add(engine);
        return engines;
      }
      if (engine == XgramSettings.SPEECH_TELEGRAM || tdlib.hasPremium()) {
        engines.add(XgramSettings.SPEECH_TELEGRAM);
      }
      if (engine == XgramSettings.SPEECH_AUTO && !settings.geminiKey().isEmpty()) {
        engines.add(XgramSettings.SPEECH_GEMINI);
      }
    }
    // Telegram turns down longer recordings: then the phone, also when Telegram was picked
    if (XgramTinySpeech.isReady()) {
      engines.add(XgramSettings.SPEECH_TINY);
    }
    if (engines.isEmpty() || XgramLocalSpeech.isSupported()) {
      engines.add(XgramSettings.SPEECH_PHONE);
    }
    return engines;
  }

  /** Back to the chip (a new recording, or the preview closed). */
  public void reset () {
    generation++;
    running = false;
    result = "";
    getChildAt(0).setVisibility(GONE);
    chip.setVisibility(VISIBLE);
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
  }

  private void start () {
    final Tdlib tdlib = host.tdlib();
    final TdApi.File file = host.recordFile();
    if (running || tdlib == null || file == null) {
      return;
    }
    running = true;
    getChildAt(0).setVisibility(GONE); // why it didn't work the last time
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribing));
    hear(tdlib, file, engines(tdlib, host.isSecret()), 0, null);
  }

  /** Telegram's answer comes within this, or the next one is asked. */
  private static final long TELEGRAM_TIMEOUT_MS = 20_000;

  /** @param failure why the first one didn't work: that is what the user reads when none of them does */
  private void hear (Tdlib tdlib, TdApi.File file, List<Integer> engines, int at, @Nullable String failure) {
    final int gen = ++generation; // what the one before still says comes too late
    final XgramLocalSpeech.Listener listener = new XgramLocalSpeech.Listener() {
      @Override
      public void onText (String found, boolean done) {
        if (gen != generation) {
          return;
        }
        result = found != null ? found.trim() : "";
        getChildAt(0).setVisibility(VISIBLE);
        text.setText(result.isEmpty() ? Lang.getString(R.string.XgramVoiceTranscribing) : result);
        actions.setVisibility(done && !result.isEmpty() ? VISIBLE : GONE);
        if (done) {
          generation++; // nothing more comes, also not the time limit
          running = false;
          chip.setVisibility(GONE);
          if (result.isEmpty()) {
            fail(Lang.getString(R.string.XgramVoiceTextNone));
          }
        }
      }

      @Override
      public void onError (String message) {
        if (gen != generation) {
          return;
        }
        final String reason = failure != null ? failure : message;
        if (at + 1 < engines.size()) {
          getChildAt(0).setVisibility(GONE);
          hear(tdlib, file, engines, at + 1, reason);
        } else {
          fail(reason);
        }
      }
    };
    switch (engines.get(at)) {
      case XgramSettings.SPEECH_TELEGRAM: {
        withTelegram(tdlib, file.local.path, listener);
        postDelayed(() -> listener.onError(Lang.getString(R.string.XgramTranscriptFailed)), TELEGRAM_TIMEOUT_MS); // does nothing once it answered
        break;
      }
      case XgramSettings.SPEECH_GEMINI: {
        final XgramSettings settings = XgramSettings.instance();
        if (settings.geminiKey().isEmpty()) {
          listener.onError(Lang.getString(R.string.XgramSpeechGeminiNoKey));
          break;
        }
        XgramGeminiSpeech.transcribe(file.local.path, "audio/ogg", settings.geminiKey(), settings.speechGeminiModel(), (found, error) -> UI.post(() -> {
          if (found != null) {
            listener.onText(found, true);
          } else {
            listener.onError(error != null ? error : Lang.getString(R.string.XgramTranscriptFailed));
          }
        }));
        break;
      }
      case XgramSettings.SPEECH_TINY: {
        XgramTinySpeech.transcribe(tdlib, file, listener);
        break;
      }
      default: {
        XgramLocalSpeech.transcribe(tdlib, file, listener);
        break;
      }
    }
  }

  /** TDLib knows the recording's own file as the one that may be sent: this gets a copy. */
  private static void withTelegram (Tdlib tdlib, String path, XgramLocalSpeech.Listener listener) {
    Background.instance().post(() -> {
      File copy = null;
      try {
        copy = File.createTempFile("xgram_transcribe", ".ogg", AppContext.get().getCacheDir());
        Files.copy(new File(path).toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException | RuntimeException e) {
        if (copy != null) {
          copy.delete();
        }
        UI.post(() -> listener.onError(Lang.getString(R.string.XgramTranscriptFailed)));
        return;
      }
      final File sent = copy;
      tdlib.send(new TdApi.RecognizeSpeechInFile(new TdApi.InputFileLocal(sent.getPath()), 0), (result, error) -> UI.post(() -> {
        sent.delete();
        if (result != null && result.text != null) {
          listener.onText(result.text, true);
        } else {
          listener.onError(error == null || "MSG_VOICE_TOO_LONG".equals(error.message) ? Lang.getString(R.string.XgramTranscriptFailed) : TD.toErrorString(error));
        }
      }));
    });
  }

  /** The reason has room above the button, which is there to try again. */
  private void fail (String message) {
    generation++;
    running = false;
    result = "";
    text.setText(message);
    actions.setVisibility(GONE);
    getChildAt(0).setVisibility(VISIBLE);
    chip.setVisibility(VISIBLE);
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
  }

  public static FrameLayout.LayoutParams layoutParams () {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
    params.bottomMargin = Screen.dp(49f + 10f);
    return params;
  }

  @SuppressWarnings("unused")
  private View card () {
    return getChildAt(0);
  }
}
