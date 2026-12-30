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
package com.fahadali.xgram.alerts;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;

import androidx.annotation.AnyThread;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.chats.XgramFilters;
import com.fahadali.xgram.chats.XgramHiddenChats;
import com.fahadali.xgram.history.XgramMedia;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.MainActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Passcode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keyword alerts: a notification when a new message in a muted chat has one of the user's words (Notifications and
 * sounds › Keyword alerts). A chat that notifies anyway isn't repeated. Telegram only tells XGram about messages of muted
 * chats while XGram is running, so the settings page says that alerts can come late.
 */
public final class XgramKeywordAlerts implements MessageListener {
  private static final String TAG = "XgramKeywords";
  private static final String CHANNEL = "xgram_keywords_v1", NOTIFICATION_TAG = "xgram_keyword";
  /** Older than this when it arrives (after days offline): too late to alert. */
  private static final long MAX_AGE_SECONDS = 24 * 60 * 60;
  /** Many at once (XGram was just opened) make one sound. */
  private static final long SOUND_GAP_MS = 4000L;

  private final Tdlib tdlib;

  private XgramKeywordAlerts (Tdlib tdlib) {
    this.tdlib = tdlib;
  }

  /** TDLib's listener lists hold their listeners weakly: kept for as long as the process lives, as a Tdlib is. */
  private static final List<XgramKeywordAlerts> attached = new ArrayList<>();

  /** Called once for every account when its {@link Tdlib} is created (its cache does not exist yet). */
  @AnyThread
  public static void attach (Tdlib tdlib) {
    try {
      XgramKeywordAlerts alerts = new XgramKeywordAlerts(tdlib);
      synchronized (attached) {
        attached.add(alerts);
      }
      tdlib.listeners().subscribeForGlobalUpdates(alerts);
    } catch (Throwable t) {
      Log.e(TAG, "Cannot attach", t);
    }
  }

  // The words

  private static volatile @Nullable Pattern pattern;
  private static volatile boolean compiled;

  /** The words or their switch changed (XgramSettings). */
  public static void onWordsChanged () {
    compiled = false;
  }

  @Nullable
  private static Pattern pattern () {
    if (!compiled) {
      final XgramSettings settings = XgramSettings.instance();
      pattern = settings.keywordAlerts() ? compile(settings.keywords()) : null;
      compiled = true;
    }
    return pattern;
  }

  /** Whole words in any case ("sale" isn't in "wholesale"); in scripts written without spaces, anywhere in the text. */
  @Nullable
  static Pattern compile (List<String> words) {
    final StringBuilder b = new StringBuilder();
    for (String word : words) {
      if (word.isEmpty()) {
        continue;
      }
      if (b.length() > 0) {
        b.append('|');
      }
      final boolean spaced = !hasUnspacedScript(word);
      if (spaced && Character.isLetterOrDigit(word.codePointAt(0))) {
        b.append("(?<![\\p{L}\\p{N}])");
      }
      b.append(Pattern.quote(word));
      if (spaced && Character.isLetterOrDigit(word.codePointBefore(word.length()))) {
        b.append("(?![\\p{L}\\p{N}])");
      }
    }
    return b.length() == 0 ? null : Pattern.compile(b.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  }

  private static boolean hasUnspacedScript (String word) {
    for (int i = 0; i < word.length(); ) {
      final int cp = word.codePointAt(i);
      final Character.UnicodeScript script = Character.UnicodeScript.of(cp);
      if (script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA || script == Character.UnicodeScript.KATAKANA ||
        script == Character.UnicodeScript.THAI || script == Character.UnicodeScript.LAO || script == Character.UnicodeScript.KHMER || script == Character.UnicodeScript.MYANMAR) {
        return true;
      }
      i += Character.charCount(cp);
    }
    return false;
  }

  // Messages (TDLib thread): nothing here may throw into TDLib's updates

  @Override
  public void onNewMessage (TdApi.Message message) {
    try {
      final Pattern words = pattern();
      if (words != null) {
        check(message, words);
      }
    } catch (Throwable t) {
      Log.e(TAG, "Cannot check a message", t);
    }
  }

  private void check (TdApi.Message message, Pattern words) {
    if (message.isOutgoing || message.sendingState != null || message.schedulingState != null || message.date <= 0 ||
      tdlib.currentTimeMillis() / 1000L - message.date > MAX_AGE_SECONDS) {
      return;
    }
    final TdApi.FormattedText text = XgramMedia.formattedTextOf(message.content);
    if (text == null || text.text == null || text.text.isEmpty()) {
      return;
    }
    final Matcher matcher = words.matcher(text.text);
    if (!matcher.find()) {
      return;
    }
    final TdApi.Chat chat = tdlib.chat(message.chatId);
    if (chat == null || chat.type instanceof TdApi.ChatTypeSecret || tdlib.isSelfChat(message.chatId) || tdlib.chatNotificationsEnabled(chat) ||
      com.fahadali.xgram.topics.XgramTopicNotifications.notifies(tdlib, message) || message.containsUnreadMention || tdlib.isChatOpen(message.chatId) || (message.isChannelPost && !XgramSettings.instance().keywordChannels()) ||
      XgramHiddenChats.isHidden(tdlib, message.chatId) || XgramFilters.isHidden(tdlib, message)) {
      return;
    }
    final String word = matcher.group();
    final int start = matcher.start();
    UI.post(() -> {
      try {
        post(message, chat, word, excerpt(text.text, start));
      } catch (Throwable t) {
        Log.w(TAG, "Cannot post an alert", t);
      }
    });
  }

  /** The text around the word, on one line: the start of a long message may not have it. */
  static String excerpt (String text, int at) {
    int from = 0;
    if (at > 60) {
      from = text.lastIndexOf(' ', at - 30) + 1;
      if (from <= 0 || at - from > 80) {
        from = at - 30;
        if (Character.isLowSurrogate(text.charAt(from))) {
          from--;
        }
      }
    }
    int to = Math.min(text.length(), from + 400);
    if (to < text.length() && Character.isLowSurrogate(text.charAt(to))) {
      to--;
    }
    return (from > 0 ? "…" : "") + text.substring(from, to).trim().replace('\n', ' ') + (to < text.length() ? "…" : "");
  }

  // The notification: one per chat, the newest match

  private static long lastSoundAt;

  private void post (TdApi.Message message, TdApi.Chat chat, String word, String excerpt) {
    final Context ctx = org.thunderdog.challegram.unsorted.AppContext.get();
    ensureChannel(ctx);
    final NotificationManagerCompat manager = NotificationManagerCompat.from(ctx);
    if (!manager.areNotificationsEnabled()) {
      return;
    }
    final boolean locked = passcodeHides();
    final boolean preview = !locked && !chat.hasProtectedContent && tdlib.notifications().needContentPreview(message.chatId, false);
    final int id = (tdlib.id() + ":" + message.chatId).hashCode();
    final String title = locked ? Lang.getString(R.string.XgramKeywords) : Lang.getString(R.string.XgramKeywordsNotifTitle, word, tdlib.chatTitle(message.chatId));
    final String sender = message.isChannelPost || chat.type instanceof TdApi.ChatTypePrivate ? null : tdlib.senderName(message.senderId, true);
    final String text = !preview ? Lang.getString(R.string.XgramKeywordsNotifHidden) : sender != null && !sender.isEmpty() ? sender + ": " + excerpt : excerpt;

    final Intent intent = new Intent(ctx, MainActivity.class);
    Intents.secureIntent(intent, true);
    intent.setAction(Intents.ACTION_OPEN_CHAT + ".keyword." + id);
    intent.putExtra("account_id", tdlib.id());
    intent.putExtra("chat_id", message.chatId);
    intent.putExtra("message_id", message.id);
    if (message.topicId instanceof TdApi.MessageTopicForum) {
      intent.putExtra(com.fahadali.xgram.topics.XgramForums.EXTRA_NOTIFICATION_TOPIC_ID, ((TdApi.MessageTopicForum) message.topicId).forumTopicId);
    }
    final long now = SystemClock.elapsedRealtime();
    final boolean silent = (lastSoundAt != 0 && now - lastSoundAt < SOUND_GAP_MS) || XgramQuietHours.silences(tdlib, message.chatId, message.chatId);
    if (!silent) {
      lastSoundAt = now;
    }
    final NotificationCompat.Builder b = builder(ctx, message.date * 1000L)
      .setContentTitle(title)
      .setContentText(text)
      .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
      .setSubText(Lang.getString(R.string.XgramKeywords))
      .setSilent(silent)
      .setContentIntent(PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT | Intents.mutabilityFlags(false)))
      .setPublicVersion(builder(ctx, message.date * 1000L)
        .setContentTitle(Lang.getString(R.string.XgramKeywords))
        .setContentText(Lang.getString(R.string.XgramKeywordsNotifHidden))
        .build());
    try {
      manager.notify(NOTIFICATION_TAG, id, b.build());
    } catch (SecurityException e) {
      Log.w(TAG, "Notifications aren't allowed", e);
    }
  }

  private static NotificationCompat.Builder builder (Context ctx, long when) {
    return new NotificationCompat.Builder(ctx, CHANNEL)
      .setSmallIcon(XgramSettings.notificationSmallIcon())
      .setCategory(NotificationCompat.CATEGORY_MESSAGE)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setWhen(when)
      .setShowWhen(true)
      .setAutoCancel(true)
      .setColor(Theme.getColor(ColorId.notification));
  }

  private static boolean passcodeHides () {
    try {
      final Passcode passcode = Passcode.instance();
      return passcode.isLocked() && !passcode.displayNotifications();
    } catch (Throwable t) {
      return true;
    }
  }

  private static void ensureChannel (Context ctx) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return;
    }
    final NotificationManager manager = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
    if (manager != null && manager.getNotificationChannel(CHANNEL) == null) {
      final NotificationChannel channel = new NotificationChannel(CHANNEL, Lang.getString(R.string.XgramKeywords), NotificationManager.IMPORTANCE_HIGH);
      channel.setDescription(Lang.getString(R.string.XgramKeywordsChannelInfo));
      channel.enableVibration(true);
      manager.createNotificationChannel(channel);
    }
  }

  /** The alerts' sound and vibration: Android's settings of their channel (the app's before Android 8). */
  public static void openSoundSettings (Context ctx) {
    ensureChannel(ctx);
    final Intent intent;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      intent = new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
      intent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.getPackageName());
      intent.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL);
    } else {
      intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.getPackageName(), null));
    }
    try {
      if (!(ctx instanceof android.app.Activity)) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      }
      ctx.startActivity(intent);
    } catch (Throwable t) {
      Log.w(TAG, "Cannot open the settings", t);
    }
  }
}
