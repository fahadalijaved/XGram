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
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;

/** Lyrics of the song in the music player; follows the player to the next song. Opened from the player's app bar. */
public class XgramLyricsController extends ViewController<Void> {
  public XgramLyricsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
    setName(R.string.XgramLyrics);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramLyrics;
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  @Override
  public boolean passNameToHeader () {
    return true;
  }

  /** The audio of the player's current track, or null when it plays something else (or nothing). */
  static @Nullable TdApi.Audio audioOf (@Nullable TdApi.Message message) {
    if (message != null && message.content != null && message.content.getConstructor() == TdApi.MessageAudio.CONSTRUCTOR) {
      return ((TdApi.MessageAudio) message.content).audio;
    }
    return null;
  }

  private LinearLayout root;
  private TextView trackView, statusView, sourceView, plainView;
  private LinearLayout chipsRow;
  private View soundChip;
  private ScrollView plainScroll;
  private XgramLyricsView lyricsView;

  private @Nullable TdApi.Message message;
  private @Nullable XgramLyrics.Track track;
  private int requestId;
  private boolean failed;

  private final boolean expressive = XgramExpressive.isEnabled();

  private TGPlayerController player () {
    return tdlib.context().player();
  }

  private TextView newText (Context context, int ts, boolean emphasized, float classicSize, @ColorId int colorId) {
    TextView view = new TextView(context);
    if (expressive) {
      XgramExpressive.applyText(view, ts, emphasized);
    } else {
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, classicSize);
      view.setTypeface(emphasized ? Fonts.getRobotoMedium() : Fonts.getRobotoRegular());
    }
    view.setTextColor(org.thunderdog.challegram.theme.Theme.getColor(colorId));
    addThemeTextColorListener(view, colorId);
    return view;
  }

  @Override
  protected View onCreateView (Context context) {
    // The page is a wrap around the content: the content moves down for the band of the playing song under the app bar
    // (getViewForApplyingOffsets), which covered the song's name and the first lines
    FrameLayoutFix wrap = new FrameLayoutFix(context);
    wrap.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    ViewSupport.setThemedBackground(wrap, expressive ? ColorId.background : ColorId.filling, this);

    root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(0, 0, 0, extraBottomInset);
    wrap.addView(root, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    final int side = Screen.dp(expressive ? 24f : 20f);

    trackView = newText(context, XgramExpressive.TS_TITLE_M, false, 15f, ColorId.textLight);
    trackView.setSingleLine(true);
    trackView.setEllipsize(TextUtils.TruncateAt.END);
    trackView.setPadding(side, Screen.dp(12f), side, Screen.dp(4f));
    root.addView(trackView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    FrameLayout area = new FrameLayout(context);
    root.addView(area, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    lyricsView = new XgramLyricsView(context);
    lyricsView.setPlayer(new XgramLyricsView.Player() {
      @Override
      public long position () {
        TdApi.Message playing = player().getCurrentTrack();
        if (playing == null || message == null || !TGPlayerController.compareTracks(playing, message)) {
          return -1;
        }
        return player().getPlayPosition(tdlib, playing);
      }

      @Override
      public boolean isPlaying () {
        return message != null && player().getPlayState(tdlib, message) == TGPlayerController.STATE_PLAYING;
      }

      @Override
      public void seekTo (long positionMillis) {
        if (message != null) {
          player().seekTrack(message, positionMillis);
          player().playPauseCurrent(true);
        }
      }
    });
    addThemeInvalidateListener(lyricsView);
    area.addView(lyricsView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    plainScroll = new ScrollView(context);
    plainScroll.setVerticalScrollBarEnabled(false);
    plainScroll.setClipToPadding(false);
    plainView = newText(context, XgramExpressive.TS_TITLE_L, false, 18f, ColorId.text);
    plainView.setLineSpacing(Screen.dp(6f), 1f);
    plainView.setTextIsSelectable(true);
    plainView.setPadding(side, Screen.dp(16f), side, Screen.dp(32f));
    plainScroll.addView(plainView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    area.addView(plainScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    statusView = newText(context, XgramExpressive.TS_BODY_L, false, 15f, ColorId.textLight);
    statusView.setGravity(Gravity.CENTER);
    statusView.setPadding(side, Screen.dp(24f), side, Screen.dp(24f));
    statusView.setOnClickListener(v -> {
      if (failed && track != null) {
        load(true);
      }
    });
    area.addView(statusView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    chipsRow = new LinearLayout(context);
    chipsRow.setOrientation(LinearLayout.HORIZONTAL);
    chipsRow.setVisibility(View.GONE);
    chipsRow.addView(newChip(context, R.string.XgramLyricsTranslation, XgramSettings.instance().lyricsTranslation(), side, on -> {
      XgramSettings.instance().setLyricsTranslation(on);
      translate();
      showExtras();
    }));
    chipsRow.addView(soundChip = newChip(context, R.string.XgramLyricsPronunciation, XgramSettings.instance().lyricsPronunciation(), 0, on -> {
      XgramSettings.instance().setLyricsPronunciation(on);
      showExtras();
    }));
    root.addView(chipsRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    sourceView = newText(context, XgramExpressive.TS_LABEL_M, false, 12f, ColorId.textLight);
    sourceView.setPadding(side, Screen.dp(4f), side, Screen.dp(12f));
    root.addView(sourceView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    checkTrack();
    return wrap;
  }

  @Override
  public View getViewForApplyingOffsets () {
    return root;
  }

  @Override
  public boolean supportsBottomInset () {
    return true;
  }

  @Override
  protected void onBottomInsetChanged (int extraBottomInset, int extraBottomInsetWithoutIme, boolean isImeInset) {
    super.onBottomInsetChanged(extraBottomInset, extraBottomInsetWithoutIme, isImeInset);
    if (root != null) {
      root.setPadding(0, 0, 0, extraBottomInset);
    }
  }

  // Following the player

  private final Runnable trackChecker = this::checkTrack;

  private void checkTrack () {
    if (root == null || isDestroyed()) {
      return;
    }
    root.removeCallbacks(trackChecker);
    TdApi.Message playing = player().getCurrentTrack();
    if (playing != null && (message == null || !TGPlayerController.compareTracks(playing, message))) {
      setTrack(playing);
    } else if (playing == null && message == null) {
      showStatus(Lang.getString(R.string.XgramLyricsNoSong));
    }
    root.postDelayed(trackChecker, 500);
  }

  private void setTrack (TdApi.Message playing) {
    this.message = playing;
    TdApi.Audio audio = audioOf(playing);
    XgramLyrics.Track newTrack = XgramLyrics.trackOf(audio);
    if (audio != null && audio.title != null && !audio.title.trim().isEmpty()) {
      String performer = audio.performer != null ? audio.performer.trim() : "";
      trackView.setText(performer.isEmpty() ? audio.title.trim() : audio.title.trim() + " · " + performer);
    } else {
      trackView.setText(newTrack != null ? (newTrack.artist.isEmpty() ? newTrack.title : newTrack.title + " · " + newTrack.artist) : "");
    }
    if (newTrack == null) {
      track = null;
      requestId++;
      showStatus(Lang.getString(R.string.XgramLyricsNoSong));
      return;
    }
    if (newTrack.sameSong(track) && !failed) {
      track = newTrack;
      return; // the same song again (repeat, or the same file in another chat)
    }
    track = newTrack;
    load(false);
  }

  private void load (boolean forceNetwork) {
    final XgramLyrics.Track request = track;
    if (request == null) {
      return;
    }
    final int id = ++requestId;
    failed = false;
    // Lyrics kept on the phone are there in a moment: Loading… only when it takes longer, it flashed between two songs
    showStatus("");
    loadingRequest = id;
    root.postDelayed(() -> {
      if (loadingRequest == id && id == requestId && !isDestroyed()) {
        showStatus(Lang.getString(R.string.XgramLyricsLoading));
      }
    }, 250);
    XgramLyrics.load(context, request, forceNetwork, result -> {
      if (id != requestId || isDestroyed() || root == null) {
        return;
      }
      loadingRequest = 0;
      showResult(result);
    });
  }

  /** The request whose lyrics are awaited, 0 once they came. */
  private int loadingRequest;

  /** Shows the lyrics with a short fade (they popped in). */
  private void appear (View view) {
    view.setAlpha(0f);
    view.setVisibility(View.VISIBLE);
    view.animate()
      .alpha(1f)
      .setInterpolator(com.fahadali.xgram.appearance.XgramAppMotion.interpClamped(XgramExpressive.EFFECTS_DEFAULT, me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR))
      .setDuration(com.fahadali.xgram.appearance.XgramAppMotion.duration(XgramExpressive.EFFECTS_DEFAULT, 180L))
      .start();
  }

  // Under each line: how it sounds and what it means

  private @Nullable XgramLyrics.Result shown;
  private @Nullable List<String> shownLines;
  private @Nullable String[] sounds, meanings;
  private boolean translating;
  private @Nullable CharSequence note; // about the translation, in the place of the source

  private interface ChipListener {
    void onChanged (boolean on);
  }

  /** A switch for what is under the lines: an M3 filter chip, or a word in the accent color with the classic design. */
  private View newChip (Context context, int textRes, boolean on, int start, ChipListener listener) {
    if (expressive) {
      final LinearLayout chip = com.fahadali.xgram.appearance.XgramM3Wheel.newColumnChip(context, textRes, on, listener::onChanged);
      chip.setPaddingRelative(start, 0, Screen.dp(8f), 0);
      chip.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(com.fahadali.xgram.appearance.XgramM3Wheel.CHIP_ROW_HEIGHT)));
      return chip;
    }
    final TextView view = newText(context, XgramExpressive.TS_LABEL_L, true, 15f, on ? ColorId.textNeutral : ColorId.textLight);
    view.setText(Lang.getString(textRes));
    view.setGravity(Gravity.CENTER_VERTICAL);
    view.setPaddingRelative(start != 0 ? start : Screen.dp(10f), 0, Screen.dp(10f), 0);
    view.setSelected(on);
    view.setOnClickListener(v -> {
      final boolean now = !v.isSelected();
      v.setSelected(now);
      final int colorId = now ? ColorId.textNeutral : ColorId.textLight;
      removeThemeListenerByTarget(view);
      view.setTextColor(org.thunderdog.challegram.theme.Theme.getColor(colorId));
      addThemeTextColorListener(view, colorId);
      com.fahadali.xgram.XgramHaptics.toggle(v, now);
      listener.onChanged(now);
    });
    view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f)));
    return view;
  }

  /** Lyrics are shown: their pronunciation is made (it says whether its chip is there), and the translation when it is on. */
  private void prepareExtras (XgramLyrics.Result result) {
    shown = result;
    sounds = meanings = null;
    translating = false;
    note = null;
    final List<String> lines = new ArrayList<>();
    if (result.kind == XgramLyrics.KIND_SYNCED) {
      for (XgramLyrics.Line line : result.lines) {
        lines.add(line.text);
      }
    } else if (result.plain != null) {
      Collections.addAll(lines, result.plain.split("\n", -1));
    }
    shownLines = lines;
    chipsRow.setVisibility(View.VISIBLE);
    soundChip.setVisibility(View.GONE);
    XgramLyricsExtras.pronounce(lines, (made, error) -> {
      if (shownLines == lines && !isDestroyed()) {
        sounds = made;
        soundChip.setVisibility(made != null ? View.VISIBLE : View.GONE);
        showExtras();
      }
    });
    translate();
  }

  private void translate () {
    final List<String> lines = shownLines;
    if (lines == null || !XgramSettings.instance().lyricsTranslation() || meanings != null || translating) {
      return;
    }
    translating = true;
    note = Lang.getString(R.string.XgramLyricsTranslating);
    showSource();
    XgramLyricsExtras.translate(tdlib, lines, (made, error) -> {
      if (shownLines != lines || isDestroyed()) {
        return;
      }
      translating = false;
      meanings = made;
      note = made != null ? null : error != null ? error : Lang.getString(R.string.XgramLyricsSameLanguage);
      showSource();
      showExtras();
    });
  }

  private void showExtras () {
    final XgramLyrics.Result result = shown;
    final List<String> lines = shownLines;
    if (result == null || lines == null) {
      return;
    }
    final String[] sounds = XgramSettings.instance().lyricsPronunciation() ? this.sounds : null;
    final String[] meanings = XgramSettings.instance().lyricsTranslation() ? this.meanings : null;
    showSource();
    if (result.kind == XgramLyrics.KIND_SYNCED) {
      CharSequence[] extras = null;
      if (sounds != null || meanings != null) {
        extras = new CharSequence[lines.size()];
        for (int i = 0; i < extras.length; i++) {
          final String sound = sounds != null ? sounds[i] : null, meaning = meanings != null ? meanings[i] : null;
          extras[i] = sound != null && meaning != null ? sound + "\n" + meaning : sound != null ? sound : meaning;
        }
      }
      lyricsView.setExtras(extras);
      return;
    }
    if (sounds == null && meanings == null) {
      plainView.setText(result.plain);
      return;
    }
    final SpannableStringBuilder text = new SpannableStringBuilder();
    for (int i = 0; i < lines.size(); i++) {
      if (i > 0) {
        text.append('\n');
      }
      text.append(lines.get(i));
      final int from = text.length();
      if (sounds != null && sounds[i] != null) {
        text.append('\n').append(sounds[i]);
      }
      if (meanings != null && meanings[i] != null) {
        text.append('\n').append(meanings[i]);
      }
      if (text.length() > from) {
        text.setSpan(new RelativeSizeSpan(.8f), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new ForegroundColorSpan(org.thunderdog.challegram.theme.Theme.getColor(ColorId.textLight)), from, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      }
    }
    plainView.setText(text);
  }

  private void showStatus (CharSequence text) {
    shown = null;
    shownLines = null;
    chipsRow.setVisibility(View.GONE);
    lyricsView.animate().cancel();
    plainScroll.animate().cancel();
    lyricsView.setLines(null);
    lyricsView.setVisibility(View.GONE);
    plainScroll.setVisibility(View.GONE);
    statusView.setVisibility(View.VISIBLE);
    statusView.setText(text);
    sourceView.setVisibility(View.GONE);
  }

  private void showResult (@Nullable XgramLyrics.Result result) {
    if (result == null) {
      failed = true;
      showStatus(Lang.getString(R.string.XgramLyricsError));
      return;
    }
    switch (result.kind) {
      case XgramLyrics.KIND_SYNCED: {
        statusView.setVisibility(View.GONE);
        plainScroll.setVisibility(View.GONE);
        lyricsView.setLines(result.lines);
        appear(lyricsView);
        prepareExtras(result);
        showSource();
        break;
      }
      case XgramLyrics.KIND_PLAIN: {
        lyricsView.setLines(null);
        lyricsView.setVisibility(View.GONE);
        statusView.setVisibility(View.GONE);
        plainView.setText(result.plain);
        plainScroll.scrollTo(0, 0);
        appear(plainScroll);
        prepareExtras(result);
        showSource();
        break;
      }
      case XgramLyrics.KIND_INSTRUMENTAL:
        showStatus(Lang.getString(R.string.XgramLyricsInstrumental));
        break;
      default:
        showStatus(Lang.getString(R.string.XgramLyricsNotFound));
        break;
    }
  }

  private void showSource () {
    final XgramLyrics.Result result = shown;
    if (result == null) {
      return;
    }
    if (note != null && XgramSettings.instance().lyricsTranslation()) {
      sourceView.setText(note);
      sourceView.setVisibility(View.VISIBLE);
      return;
    }
    final boolean plain = result.kind == XgramLyrics.KIND_PLAIN;
    String source = Lang.getString(result.fromFile ? R.string.XgramLyricsFromFile : R.string.XgramLyricsFromLrclib);
    if (plain) {
      source = source + " · " + Lang.getString(R.string.XgramLyricsNotSynced);
    }
    sourceView.setText(source);
    sourceView.setVisibility(View.VISIBLE);
  }

  @Override
  public void destroy () {
    super.destroy();
    requestId++;
    if (root != null) {
      root.removeCallbacks(trackChecker);
    }
  }
}
