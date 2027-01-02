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
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.util.LanguageDetector;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import me.vkryl.core.StringUtils;
import tgx.td.MessageId;
import tgx.td.Td;

/**
 * Reads a message with the phone's own voice (its text to speech), in the message's language; a translated message as
 * it is shown. Not in secret chats, whose text would go to another app, nor in hidden ones. Everything on the main thread.
 */
public final class XgramReadAloud {
  private XgramReadAloud () { }

  private static final int MAX_PIECE = 400;

  private static @Nullable TextToSpeech voice;
  private static @Nullable String current; // the message that is read, or about to be
  private static @Nullable MessagesController chat; // where it is: a card on top says so, with a stop button
  private static @Nullable MessageId currentId;
  private static int turn, left;

  private static String key (TGMessage message) {
    return message.tdlib().id() + "_" + message.getChatId() + "_" + message.getId();
  }

  private static @Nullable String textOf (TGMessage message) {
    final TdApi.FormattedText translated = message.isTranslated() ? message.getTranslatedText() : null;
    final TdApi.FormattedText text = !Td.isEmpty(translated) ? translated : Td.textOrCaption(message.getMessage().content);
    if (Td.isEmpty(text)) {
      return null;
    }
    final String words = text.text.replaceAll("https?://\\S+", " ").trim(); // nobody wants to hear an address
    return words.isEmpty() ? null : words;
  }

  public static boolean canRead (TGMessage message) {
    return XgramSettings.instance().readAloud() && !message.isSecretChat() && !message.isSponsoredMessage() && !XgramHiddenChats.isHidden(message.tdlib(), message.getChatId()) && textOf(message) != null;
  }

  /** The message of this chat that is read aloud now. */
  public static @Nullable MessageId readingIn (MessagesController controller) {
    return current != null && chat == controller ? currentId : null;
  }

  private static void updateCard () {
    final MessagesController controller = chat;
    if (current == null) {
      chat = null;
      currentId = null;
    }
    if (controller != null) {
      controller.xgramUpdateReadBar();
    }
  }

  public static boolean isReading (TGMessage message) {
    return key(message).equals(current);
  }

  /** The menu's option: reads the message, or stops when it is the one that is read. */
  public static void toggle (TGMessage message) {
    if (isReading(message)) {
      stop();
      return;
    }
    stop();
    final String text = textOf(message);
    if (text == null) {
      return;
    }
    current = key(message);
    chat = message.messagesController();
    currentId = message.toMessageId();
    updateCard();
    final int now = ++turn;
    LanguageDetector.detectLanguage(AppContext.get(), text, language -> UI.post(() -> prepare(text, language, now)), error -> UI.post(() -> prepare(text, null, now)));
  }

  private static void prepare (String text, @Nullable String language, int now) {
    if (now != turn) {
      return; // stopped meanwhile
    }
    // Urdu in Latin letters is read by the Urdu voice
    final String urdu = language == null || language.endsWith("-Latn") || "und".equals(language) ? XgramUrduText.inUrdu(text) : null;
    final String words = urdu != null ? urdu : text;
    final Locale locale = urdu != null ? new Locale("ur") : StringUtils.isEmpty(language) || "und".equals(language) ? Locale.getDefault() : Locale.forLanguageTag(language);
    if (voice != null) {
      speak(words, locale, now);
      return;
    }
    start(words, locale, now, isInstalled(GOOGLE) ? GOOGLE : null);
  }

  /** Google's voices sound the least like a robot and know the most languages; without them, the phone's own choice. */
  private static final String GOOGLE = "com.google.android.tts";
  private static @Nullable String engine;

  private static boolean isInstalled (String engine) {
    try {
      for (ResolveInfo service : AppContext.get().getPackageManager().queryIntentServices(new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)) {
        if (engine.equals(service.serviceInfo.packageName)) {
          return true;
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: which voices are there?", t);
    }
    return false;
  }

  private static void start (String words, Locale locale, int now, @Nullable String engine) {
    final TextToSpeech[] made = new TextToSpeech[1];
    made[0] = new TextToSpeech(AppContext.get(), status -> UI.post(() -> {
      if (status != TextToSpeech.SUCCESS) {
        made[0].shutdown();
        if (now == turn) {
          if (engine != null) {
            start(words, locale, now, null);
          } else {
            fail(Lang.getString(R.string.XgramReadAloudFailed));
          }
        }
        return;
      }
      if (voice == null) {
        voice = made[0];
        XgramReadAloud.engine = engine;
      } else if (voice != made[0]) {
        made[0].shutdown();
      }
      if (now == turn) {
        speak(words, locale, now);
      } else if (current == null) { // stopped before the voice was there
        UI.removePendingRunnable(release);
        UI.post(release, KEEP);
      }
    }), engine);
  }

  /** The best voice of the language that is on the phone: one that needs the network would send the text away. */
  private static void pickVoice (TextToSpeech tts, Locale locale) {
    try {
      final Voice own = tts.getVoice(); // for this language, as chosen in the phone's settings
      Voice best = own != null && !own.isNetworkConnectionRequired() ? own : null;
      for (Voice voice : tts.getVoices()) {
        final Locale language = voice.getLocale();
        if (voice.isNetworkConnectionRequired() || !locale.getLanguage().equals(language.getLanguage()) || own != null && !own.getLocale().getCountry().equals(language.getCountry())) {
          continue;
        }
        if (voice.getFeatures() != null && voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) {
          continue;
        }
        if (best == null || voice.getQuality() > best.getQuality()) {
          best = voice;
        }
      }
      if (best != null && !best.equals(own)) {
        tts.setVoice(best);
      }
    } catch (Throwable t) {
      Log.w("XGram: no better voice", t);
    }
  }

  private static void speak (String words, Locale locale, int now) {
    final TextToSpeech voice = XgramReadAloud.voice;
    if (voice == null) {
      return;
    }
    try {
      if (voice.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
        if (engine != null) {
          // Google's doesn't have this language (yet): the phone's own voice may
          voice.shutdown();
          XgramReadAloud.voice = null;
          start(words, locale, now, null);
          return;
        }
        fail(Lang.getString(R.string.XgramReadAloudNoVoice, XgramAutoTranslate.languageName(locale.getLanguage())));
        return;
      }
      pickVoice(voice, locale);
      voice.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
      voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        @Override
        public void onStart (String id) { }

        @Override
        public void onDone (String id) {
          UI.post(() -> {
            if (now == turn && --left <= 0) {
              stop();
            }
          });
        }

        @Override
        public void onError (String id) {
          UI.post(() -> {
            if (now == turn) {
              fail(Lang.getString(R.string.XgramReadAloudFailed));
            }
          });
        }
      });
      if (!takeFocus()) {
        stop(); // a call
        return;
      }
      final List<String> pieces = pieces(words, locale);
      left = pieces.size();
      for (int i = 0; i < pieces.size(); i++) {
        if (voice.speak(pieces.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, now + "_" + i) != TextToSpeech.SUCCESS) {
          fail(Lang.getString(R.string.XgramReadAloudFailed));
          return;
        }
      }
    } catch (Throwable t) {
      Log.w("XGram: read aloud", t);
      fail(Lang.getString(R.string.XgramReadAloudFailed));
    }
  }

  /** Sentences, so a long post starts at once: the engine makes a piece's sound before it says it. */
  private static List<String> pieces (String text, Locale locale) {
    final List<String> pieces = new ArrayList<>();
    final BreakIterator sentences = BreakIterator.getSentenceInstance(locale);
    sentences.setText(text);
    int start = sentences.first();
    for (int end = sentences.next(); end != BreakIterator.DONE; start = end, end = sentences.next()) {
      String sentence = text.substring(start, end).trim();
      while (sentence.length() > MAX_PIECE) {
        final int space = sentence.lastIndexOf(' ', MAX_PIECE);
        final int cut = space > 0 ? space : MAX_PIECE;
        pieces.add(sentence.substring(0, cut));
        sentence = sentence.substring(cut).trim();
      }
      if (!sentence.isEmpty()) {
        pieces.add(sentence);
      }
    }
    return pieces;
  }

  private static void fail (String text) {
    stop();
    UI.showToast(text, Toast.LENGTH_LONG);
  }

  /** The chat was left, or something else plays. */
  public static void stop () {
    turn++;
    if (current != null) {
      current = null;
      updateCard();
      if (voice != null) {
        voice.stop();
        UI.removePendingRunnable(release);
        UI.post(release, KEEP);
      }
      final AudioManager manager = (AudioManager) AppContext.get().getSystemService(Context.AUDIO_SERVICE);
      if (manager != null) {
        manager.abandonAudioFocus(onFocus);
      }
    }
  }

  /** The phone's voice stays ready for the next message for a minute. */
  private static final long KEEP = 60_000;
  private static final Runnable release = () -> {
    if (voice != null && current == null) {
      voice.shutdown();
      voice = null;
    }
  };

  /** Music and voice messages, here or in another app, take the focus back: then it stops. */
  private static final AudioManager.OnAudioFocusChangeListener onFocus = change -> {
    if (change < 0) {
      UI.post(XgramReadAloud::stop);
    }
  };

  private static boolean takeFocus () {
    final AudioManager manager = (AudioManager) AppContext.get().getSystemService(Context.AUDIO_SERVICE);
    return manager == null || manager.requestAudioFocus(onFocus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
  }
}
