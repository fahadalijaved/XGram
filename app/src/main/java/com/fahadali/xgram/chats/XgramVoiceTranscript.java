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
import android.text.method.ScrollingMovementMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramFrost;
import com.fahadali.xgram.appearance.XgramM3Chat;
import com.fahadali.xgram.appearance.XgramM3Preview;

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
 * the words in the message box instead of the voice, "Send as text" sends them instead. With Tidy up what you say the card
 * has them the way they were meant, heard and written as in voice typing (XgramDictation).
 */
public final class XgramVoiceTranscript extends LinearLayout {
  public interface Host {
    @Nullable Tdlib tdlib ();
    /** The recording as a file that can be read, or null when there is none. */
    @Nullable TdApi.File recordFile ();
    /** Recorded for a secret chat: it is only heard on this phone. */
    boolean isSecret ();
    /** @param said the exact words, when [text] was tidied up or needs none of it; null: it wasn't yet */
    void useText (String text, @Nullable String said, boolean send);
    /** From below the bars on top of the chat to the recording's row, without the round buttons: how tall the card can get. */
    int room ();
    /** It came, grew or went: the round buttons stand above it. */
    void onCardChanged ();
  }

  private final Host host;
  private final TextView chip, text, edit, sendText, again;
  /** The words, or why there are none. Either it or the chip shows, never both. */
  private final LinearLayout card;
  private final LinearLayout actions;
  private final boolean m3 = XgramExpressive.isEnabled();
  /** The colours without Expressive design; its own drawables ask for theirs. */
  private final @Nullable GradientDrawable cardBackground, chipBackground;
  private String result = "";
  /** The exact words, once [result] is what they were meant to be. */
  private @Nullable String said;
  /** Whoever hears it for Gemini, Gemini, or whoever else tidies up. */
  private @Nullable XgramTinySpeech.Live live;
  private @Nullable XgramGeminiSpeech.Task writing;
  private @Nullable XgramTidy.Task tidying;
  /** It was asked for this recording and had no answer. */
  private boolean isWithoutGemini;
  private boolean running;
  private int generation;
  /** Transcribe what I record: once for each recording, and only a tap on the button says why it didn't work. */
  private boolean startedByItself, isByItself;

  /** Room for the shadows around the card and the button: a view's children are cut off at its edges. */
  private static final float SHADOW_ROOM = 12f;
  /** From the card to the recording's row and to the round buttons above it. */
  public static final float GAP = 8f;
  /** The height of the recording's row, and how far its field is from the top of it (with Expressive design). */
  private static final float ROW_HEIGHT = 49f, ROW_INSET = 4.5f;

  /** @param overlay everything of the recording: what lies behind it shines through the card, not its own (empty) background */
  public XgramVoiceTranscript (Context context, View overlay, Host host) {
    super(context);
    this.host = host;
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_HORIZONTAL);
    setPadding(0, Screen.dp(SHADOW_ROOM), 0, Screen.dp(SHADOW_ROOM));
    setClipToPadding(false);

    text = new TextView(context);
    if (m3) {
      XgramExpressive.applyText(text, XgramExpressive.TS_BODY_L, false);
    } else {
      text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    }
    text.setPadding(Screen.dp(CARD_PADDING), Screen.dp(16f), Screen.dp(CARD_PADDING), Screen.dp(4f));
    text.setMovementMethod(new ScrollingMovementMethod()); // a long one, in the room there is
    text.setClickable(false);
    text.setLongClickable(false);
    text.setFocusable(false);
    text.setVerticalFadingEdgeEnabled(true);
    text.setFadingEdgeLength(Screen.dp(16f));

    edit = action(context);
    sendText = action(context);
    again = action(context);
    actions = new LinearLayout(context);
    actions.setOrientation(HORIZONTAL);
    // The label of the last one ends where the text above it does
    actions.setPadding(Screen.dp(CARD_PADDING - ACTION_PADDING), 0, Screen.dp(CARD_PADDING - ACTION_PADDING), Screen.dp(8f));
    updateLabels();

    card = new LinearLayout(context);
    card.setOrientation(VERTICAL);
    card.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    card.addView(actions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    card.setVisibility(GONE);
    card.setOnTouchListener((v, e) -> true); // beside its buttons too: not the message behind it
    card.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> host.onCardChanged()); // it came or grew
    // As wide as the row under it with its button, like the bars on top of the chat: the round buttons make way
    final LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    cardParams.leftMargin = cardParams.rightMargin = Screen.dp(8f);
    cardParams.bottomMargin = Screen.dp(m3 ? GAP - ROW_INSET : GAP);
    addView(card, cardParams);

    chip = new TextView(context);
    if (m3) {
      XgramExpressive.applyText(chip, XgramExpressive.TS_LABEL_L, false);
    } else {
      chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      chip.setTypeface(Fonts.getRobotoMedium());
    }
    chip.setText(Lang.getString(R.string.XgramVoiceTranscribe));
    chip.setGravity(Gravity.CENTER);
    chip.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    chip.setOnClickListener(v -> {
      if (running) {
        isByItself = false; // asked for now: also why, when there are no words
      } else {
        start();
      }
    });
    final LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(36f));
    chipParams.bottomMargin = Screen.dp(m3 ? 25f : 10f); // in one line with the round button that records on
    addView(chip, chipParams);

    if (m3) {
      cardBackground = chipBackground = null;
      card.setBackground(floating(card, overlay, XgramM3Preview.CARD_CORNER));
      final XgramExpressive.MorphDrawable pill = floating(chip, overlay, XgramExpressive.CORNER_FULL);
      chip.setBackground(XgramAppMotion.ThemedRipple.ofRole(XgramExpressive.ON_SURFACE, pill, pill.newMask()));
    } else {
      cardBackground = new GradientDrawable();
      cardBackground.setCornerRadius(Screen.dp(12f));
      card.setBackground(cardBackground);
      chipBackground = new GradientDrawable();
      chipBackground.setCornerRadius(Screen.dp(18f));
      chip.setBackground(chipBackground);
    }
    card.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    chip.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    updateColors();

    edit.setOnClickListener(v -> host.useText(result, said, false));
    sendText.setOnClickListener(v -> host.useText(result, said, true));
    again.setOnClickListener(v -> start());
  }

  private static final float CARD_PADDING = 20f, ACTION_PADDING = 12f;

  /** As the menus and the bars over a chat: frosted when Frosted bars is on, the colour of a floating surface otherwise. */
  private static XgramExpressive.MorphDrawable floating (View v, View overlay, float corner) {
    final XgramExpressive.MorphDrawable background = new XgramExpressive.MorphDrawable(0, corner, Float.NaN);
    background.setFloatingColorRole(XgramExpressive.SURFACE_CONTAINER_HIGH);
    background.setFrostedUnder(v, overlay);
    background.setHost(v);
    return background;
  }

  /** The theme changed, or the design's look: the overlay lives as long as the app's screen. */
  public void updateColors () {
    final int onCard = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
    final int accent = m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink);
    text.setTextColor(onCard);
    chip.setTextColor(onCard);
    for (TextView action : new TextView[] {edit, sendText, again}) {
      action.setTextColor(accent);
    }
    if (cardBackground != null && chipBackground != null) {
      cardBackground.setColor(Theme.fillingColor());
      chipBackground.setColor(Theme.fillingColor());
    }
    card.invalidate();
    chip.invalidate();
  }

  /** What is frosted has no shadow, as the bars on top of the chat; a solid one needs it over a bubble of its own colour. */
  private void updateShadows () {
    final boolean isGlass = m3 && XgramFrost.on(getContext());
    card.setElevation(isGlass ? 0f : Screen.dp(3f));
    chip.setElevation(isGlass ? 0f : Screen.dp(2f));
  }

  /** In the language of now, whose direction may be another one too. */
  private void updateLabels () {
    edit.setText(Lang.getString(R.string.XgramVoiceTextEdit));
    sendText.setText(Lang.getString(R.string.XgramVoiceTextSend));
    again.setText(Lang.getString(R.string.XgramVoiceTranscribe));
    final boolean rtl = Lang.rtl();
    actions.setGravity(rtl ? Gravity.LEFT : Gravity.RIGHT);
    if (actions.getChildCount() == 0 || actions.getChildAt(1) != (rtl ? sendText : edit)) {
      actions.removeAllViews();
      actions.addView(again);
      actions.addView(rtl ? sendText : edit);
      actions.addView(rtl ? edit : sendText);
    }
  }

  private TextView action (Context context) {
    TextView view = new TextView(context);
    if (m3) {
      XgramExpressive.applyText(view, XgramExpressive.TS_LABEL_L, false);
      XgramM3Chat.setTextButtonBackgroundRole(view, XgramExpressive.PRIMARY);
    } else {
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      view.setTypeface(Fonts.getRobotoMedium());
      view.setBackgroundResource(R.drawable.bg_btn_header);
    }
    view.setGravity(Gravity.CENTER);
    view.setPadding(Screen.dp(ACTION_PADDING), 0, Screen.dp(ACTION_PADDING), 0);
    view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(40f)));
    return view;
  }

  // The card

  /** The words come in as Material's own surfaces do: the fade on an effects spring, the way up on a spatial one. */
  private final XgramExpressive.Spring fade = new XgramExpressive.Spring(XgramExpressive.EFFECTS_DEFAULT, 1f, (s, value) -> applyFade(value));
  private final XgramExpressive.Spring rise = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 1f, (s, value) -> applyRise(value));

  private void applyFade (float value) {
    XgramFrost.fade(card, Math.max(0f, Math.min(1f, value)));
  }

  private void applyRise (float value) {
    card.setTranslationY((1f - value) * Screen.dp(GAP)); // not over the row under it
  }

  /** Whether the card shows: the round buttons are above it then. */
  public boolean hasCard () {
    return card.getVisibility() == VISIBLE;
  }

  /** Where it begins, in this view's coordinates. */
  public int cardTop () {
    return card.getTop();
  }

  private void showCard (boolean isDone, boolean hasFailed) {
    edit.setVisibility(hasFailed ? GONE : VISIBLE);
    sendText.setVisibility(hasFailed ? GONE : VISIBLE);
    again.setVisibility(hasFailed ? VISIBLE : GONE);
    again.setText(Lang.getString(R.string.XgramVoiceTranscribe));
    again.setEnabled(true);
    for (TextView action : new TextView[] {edit, sendText}) { // while it still listens they are there already: the card doesn't jump at the end
      action.setEnabled(isDone);
      action.setAlpha(isDone ? 1f : .38f);
    }
    if (hasCard()) {
      return;
    }
    updateLabels();
    chip.setVisibility(GONE);
    card.setVisibility(VISIBLE);
    updateRoom();
    updateShadows();
    fade.setValue(0f);
    applyFade(0f);
    fade.animateTo(1f);
    rise.setValue(0f);
    applyRise(0f);
    rise.animateTo(1f);
  }

  /** The words are there and are being tidied up. They can be edited already: that goes on in the message box. */
  private void showTidying () {
    text.setText(result);
    showCard(false, false);
    edit.setEnabled(true);
    edit.setAlpha(1f);
    again.setText(Lang.getString(R.string.XgramTidyWorking));
    again.setEnabled(false);
    again.setVisibility(VISIBLE);
    text.post(() -> scrollText(false));
  }

  /** As many lines as there is room for above the row, two at least: it is less with the keyboard, or once the phone is turned. */
  public void updateRoom () {
    final int line = text.getLineHeight();
    if (hasCard() && line > 0) {
      final int lines = Math.max(2, Math.min(8, (host.room() - Screen.dp(76f)) / line));
      if (text.getMaxLines() != lines) {
        text.setMaxLines(lines);
      }
    }
  }

  /** While it listens, the newest words are in sight; the whole text begins at its beginning. */
  private void scrollText (boolean toEnd) {
    final int hidden = text.getLayout() != null ? text.getLayout().getHeight() - (text.getHeight() - text.getTotalPaddingTop() - text.getTotalPaddingBottom()) : 0;
    text.scrollTo(0, toEnd ? Math.max(0, hidden) : 0);
  }

  private void showChip (int label) {
    chip.setText(Lang.getString(label));
    chip.setVisibility(VISIBLE);
    updateShadows();
    if (hasCard()) {
      card.setVisibility(GONE);
      host.onCardChanged();
    }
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

  private boolean isStopped;

  /** It goes, or records on: nothing more is heard or tapped, and what it shows stays until it is out of sight ({@link #reset}). */
  public void stop () {
    if (!isStopped) {
      isStopped = true;
      generation++;
      running = false;
      stopWork();
    }
  }

  @Override
  public boolean dispatchTouchEvent (MotionEvent e) {
    return isStopped || super.dispatchTouchEvent(e);
  }

  /** Back to the chip (a new recording, or the preview closed). */
  public void reset () {
    isStopped = false;
    generation++;
    running = startedByItself = isByItself = false;
    result = "";
    said = null;
    stopWork();
    showChip(R.string.XgramVoiceTranscribe);
  }

  /** The recording is there and its row is in place. */
  public void onReady () {
    if (startedByItself || isStopped || running || hasCard() || !XgramSettings.instance().transcribeOwn() || host.recordFile() == null) {
      return;
    }
    final int engine = XgramSettings.instance().speechEngine();
    if (engine == XgramSettings.SPEECH_TINY && !XgramTinySpeech.isReady()) {
      return; // no language yet: the button says so
    }
    startedByItself = true;
    start();
    isByItself = running;
  }

  private void start () {
    final Tdlib tdlib = host.tdlib();
    final TdApi.File file = host.recordFile();
    if (running || tdlib == null || file == null) {
      return;
    }
    running = true;
    result = "";
    said = null;
    isWithoutGemini = false;
    stopWork();
    showChip(R.string.XgramVoiceTranscribing); // in place of why it didn't work the last time
    if (mayTidy() && XgramTidy.asksGemini()) {
      XgramGeminiSpeech.warmUp();
    }
    if (mayTidy() && XgramTidy.phoneHearsFirst()) {
      XgramDictation.logStart("recording", "TinyASR");
      hearForGemini(tdlib, file);
    } else if (mayTidy() && XgramTidy.hearsItself()) {
      XgramDictation.logStart("recording", "Gemini");
      if (XgramTidy.isGeminiInstead()) {
        UI.showToast(R.string.XgramTidyFirstOff, Toast.LENGTH_LONG);
      }
      askGemini(tdlib, file, null);
    } else {
      final List<Integer> engines = engines(tdlib, host.isSecret());
      XgramDictation.logStart("recording", "engines " + engines);
      hear(tdlib, file, engines, 0, null);
    }
  }

  // Tidy up what you say

  /** What is said in a secret chat stays on this phone. */
  private boolean mayTidy () {
    final XgramSettings settings = XgramSettings.instance();
    return settings.tidySpeech() && (!host.isSecret() || settings.tidyEngine() == XgramSettings.TIDY_XGRAM);
  }

  private void stopWork () {
    if (live != null) {
      live.isOver = true;
      live = null;
    }
    if (writing != null) {
      writing.cancel();
      writing = null;
    }
    if (tidying != null) {
      tidying.cancel();
      tidying = null;
    }
  }

  /** Your phone listens first: its words show while it does, and Gemini writes them the way they were meant. */
  private void hearForGemini (Tdlib tdlib, TdApi.File file) {
    final int gen = ++generation;
    final List<XgramTinySpeech.Heard> heard = new ArrayList<>();
    live = new XgramTinySpeech.Live(tdlib, true);
    final long started = android.os.SystemClock.elapsedRealtime();
    final XgramTinySpeech.Live whole = live;
    final XgramTinySpeech.RecordingListener listener = new XgramTinySpeech.RecordingListener() {
      @Override
      public void onHeard (List<XgramTinySpeech.Heard> phrases) {
        heard.addAll(phrases);
      }

      @Override
      public void onText (String found, boolean done) {
        if (gen != generation) {
          return;
        }
        result = found.trim();
        if (!result.isEmpty() && !done) {
          text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_NONE);
          text.setText(result);
          showCard(false, false);
          text.post(() -> scrollText(true));
        }
        if (done) {
          live = null;
          final List<XgramTinySpeech.Heard> all = XgramDictation.forGemini(heard);
          XgramDictation.log(XgramDictation.phrases(all) + ", all heard after " + (android.os.SystemClock.elapsedRealtime() - started) + " ms");
          if (all.isEmpty()) {
            fail(Lang.getString(R.string.XgramVoiceTextNone));
          } else if (XgramTidy.isClean(all)) {
            XgramDictation.log("nothing to tidy up, Gemini wasn't asked");
            finish(result, result);
          } else {
            askGemini(tdlib, file, all);
          }
        }
      }

      @Override
      public void onError (String message) {
        if (gen == generation) {
          live = null;
          result = "";
          showChip(R.string.XgramVoiceTranscribing);
          hear(tdlib, file, engines(tdlib, host.isSecret()), 0, message);
        }
      }
    };
    final XgramHearAhead ahead = XgramHearAhead.of(tdlib, file.local.path, true);
    if (ahead != null) { // most of it is heard by now
      ahead.listen(listener, () -> {
        if (gen == generation) {
          XgramTinySpeech.hearRecording(tdlib, file, whole, listener);
        }
      });
    } else {
      XgramTinySpeech.hearRecording(tdlib, file, whole, listener);
    }
  }

  /** @param heard what this phone heard; null: Gemini hears the recording itself */
  private void askGemini (Tdlib tdlib, TdApi.File file, @Nullable List<XgramTinySpeech.Heard> heard) {
    final int gen = ++generation;
    if (!result.isEmpty()) {
      showTidying();
    }
    final XgramSettings settings = XgramSettings.instance();
    final boolean goesAlong = heard != null && XgramTidy.needsRecording(heard);
    final XgramGeminiSpeech.Written written = (exact, meant, error) -> UI.post(() -> {
      if (gen != generation) {
        return;
      }
      final boolean hadRecording = writing != null && writing.getHadRecording();
      writing = null;
      final XgramDictation.Answer answer = new XgramDictation.Answer(heard, hadRecording, result, true, exact, meant, error);
      if (answer.written != null) {
        finish(answer.written, answer.said);
        return;
      }
      if (answer.isNobody) { // this phone's words, if there are any, are better than none
        if (result.isEmpty()) {
          fail(Lang.getString(R.string.XgramVoiceTextNone));
        } else {
          finish(result, null);
        }
        return;
      }
      isWithoutGemini = true;
      if (!result.isEmpty()) {
        tidyUp(tdlib, answer.error);
        return;
      }
      final List<Integer> engines = engines(tdlib, host.isSecret());
      engines.remove(Integer.valueOf(XgramSettings.SPEECH_GEMINI));
      if (engines.isEmpty()) {
        fail(answer.error);
      } else {
        showChip(R.string.XgramVoiceTranscribing); // not half of Gemini's
        hear(tdlib, file, engines, 0, answer.error);
      }
    });
    writing = heard != null ? XgramGeminiSpeech.writeHeard(heard, goesAlong ? file.local.path : null, settings.geminiKey(), settings.speechGeminiModel(), soFar -> UI.post(() -> {
      if (gen == generation) {
        showWriting(soFar);
      }
    }), written) : XgramGeminiSpeech.write(file.local.path, settings.geminiKey(), settings.speechGeminiModel(), true, written);
  }

  private void showWriting (String soFar) {
    text.setText(XgramTidy.flowing(result, soFar));
    if (!hasCard()) { // Gemini has the first words of it
      showCard(false, false);
    }
  }

  /** The words of another engine, or those Gemini had no answer for ([reason]). */
  private void tidyUp (Tdlib tdlib, @Nullable String reason) {
    final String words = result;
    if (isWithoutGemini && XgramSettings.instance().tidyEngine() == XgramSettings.TIDY_GEMINI) {
      UI.showToast(Lang.getString(R.string.XgramDictateWithoutGemini, reason), Toast.LENGTH_LONG);
      finish(words, null);
      return;
    }
    final int gen = ++generation;
    running = true;
    showTidying();
    tidying = XgramTidy.start(tdlib, words, isWithoutGemini, soFar -> {
      if (gen == generation) {
        showWriting(soFar);
      }
    }, (tidied, error) -> {
      if (gen != generation) {
        return;
      }
      tidying = null;
      if (tidied == null) {
        UI.showToast(Lang.getString(R.string.XgramTidyFailed, error), Toast.LENGTH_LONG);
      }
      finish(tidied != null ? tidied : words, tidied != null ? words : null);
    });
  }

  private void finish (String words, @Nullable String exact) {
    generation++; // nothing more comes
    running = false;
    result = words;
    said = exact;
    text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    text.setText(words);
    showCard(true, false);
    text.post(() -> scrollText(false));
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
        if (done) {
          generation++; // nothing more comes, also not the time limit
          running = false;
          if (result.isEmpty()) {
            fail(Lang.getString(R.string.XgramVoiceTextNone));
            return;
          }
          if (mayTidy()) {
            tidyUp(tdlib, failure);
            return;
          }
        }
        if (!result.isEmpty()) {
          // TalkBack reads it once, when all of it is there
          text.setAccessibilityLiveRegion(done ? ACCESSIBILITY_LIVE_REGION_POLITE : ACCESSIBILITY_LIVE_REGION_NONE);
          text.setText(result);
          showCard(done, false);
          text.post(() -> scrollText(!done));
        }
      }

      @Override
      public void onError (String message) {
        if (gen != generation) {
          return;
        }
        final String reason = failure != null ? failure : message;
        if (at + 1 < engines.size()) {
          result = "";
          showChip(R.string.XgramVoiceTranscribing);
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
        XgramGeminiSpeech.transcribe(file.local.path, "audio/ogg", settings.geminiKey(), settings.speechGeminiModel(), settings.writeLatin(), (found, error) -> UI.post(() -> {
          if (found != null) {
            listener.onText(found, true);
          } else {
            listener.onError(error != null ? error : Lang.getString(R.string.XgramTranscriptFailed));
          }
        }));
        break;
      }
      case XgramSettings.SPEECH_TINY: {
        final XgramHearAhead ahead = XgramHearAhead.of(tdlib, file.local.path, false);
        if (ahead != null) { // most of it is heard by now
          ahead.listen(new XgramTinySpeech.RecordingListener() {
            @Override
            public void onHeard (List<XgramTinySpeech.Heard> phrases) { }

            @Override
            public void onText (String found, boolean done) {
              listener.onText(found, done);
            }

            @Override
            public void onError (String message) {
              listener.onError(message);
            }
          }, () -> {
            if (gen == generation) {
              XgramTinySpeech.transcribe(tdlib, file, listener);
            }
          });
        } else {
          XgramTinySpeech.transcribe(tdlib, file, listener);
        }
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

  /** The reason, with the button to try again. */
  private void fail (String message) {
    generation++;
    running = false;
    result = "";
    said = null;
    if (isByItself) {
      isByItself = false;
      showChip(R.string.XgramVoiceTranscribe);
      return;
    }
    text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    text.setText(message);
    showCard(true, true);
    text.post(() -> scrollText(false));
  }

  public static FrameLayout.LayoutParams layoutParams () {
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
    params.bottomMargin = Screen.dp(ROW_HEIGHT - SHADOW_ROOM);
    return params;
  }
}
