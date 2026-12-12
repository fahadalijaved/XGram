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
import com.fahadali.xgram.appearance.XgramR5Sheets;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.OptionsLayout;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.util.text.Text;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.StringUtils;
import tgx.td.ChatId;
import tgx.td.MessageId;
import tgx.td.Td;

/**
 * XGram Catch Up: the chat's ⋮ menu › Catch up. The unread messages of the open chat or forum topic (the last ones
 * when nothing is unread) become a numbered transcript, Gemini (the user's own key, as Voice to text) answers with a
 * few points that cite their lines, and a sheet shows them: a tap on a point closes it and jumps to the message it
 * came from. Loading uses getChatHistory / getForumTopicHistory only, so nothing is marked read (ghost mode is safe).
 */
public final class XgramCatchUp {
  private XgramCatchUp () { }

  /** The most messages one recap reads, the page size, and how many are read when nothing is unread. */
  private static final int MAX_MESSAGES = 300, PAGE = 100;

  /** Messages read when nothing is unread (Settings › Chats and messages › Catch up). */
  private static int recent () {
    return XgramSettings.instance().catchUpRecent();
  }
  /** Each message is cut to this many characters in the transcript. */
  private static final int MAX_LINE = 500;

  public static boolean canOffer (Tdlib tdlib, @Nullable TdApi.Chat chat, boolean inThread) {
    return chat != null && !inThread && !ChatId.isSecret(chat.id) && !tdlib.isSelfChat(chat.id);
  }

  /** One part of a recap: the whole chat (forumTopicId 0) or one forum topic, read after [readId]. */
  private static final class Part {
    final int forumTopicId;
    final long readId;
    final int unread;
    @Nullable final String title;

    Part (int forumTopicId, long readId, int unread, @Nullable String title) {
      this.forumTopicId = forumTopicId;
      this.readId = readId;
      this.unread = unread;
      this.title = title;
    }
  }

  /** Where a tapped point goes: the message, in its topic (0 outside forums). */
  private interface Jump {
    void to (long messageId, int forumTopicId);
  }

  /** Inside a chat or a topic: its ⋮ menu. */
  public static void open (MessagesController m) {
    final TdApi.Chat chat = m.getChat();
    if (chat == null) {
      return;
    }
    final Tdlib tdlib = m.tdlib();
    final TdApi.MessageTopic topicId = m.getMessageTopicId();
    final int forumTopicId = topicId instanceof TdApi.MessageTopicForum ? ((TdApi.MessageTopicForum) topicId).forumTopicId : 0;
    final Part part;
    if (forumTopicId != 0) {
      TdApi.ForumTopic topic = m.xgramTopicReadState();
      part = new Part(forumTopicId,
        topic != null ? com.fahadali.xgram.topics.XgramForums.topicReadInboxId(tdlib, chat.id, topic) : chat.lastReadInboxMessageId,
        topic != null ? topic.unreadCount : 0, null);
    } else {
      part = new Part(0, chat.lastReadInboxMessageId, chat.unreadCount, null);
    }
    List<Part> parts = new ArrayList<>();
    parts.add(part);
    run(m, chat, parts, (messageId, topic) -> m.highlightMessage(new MessageId(chat.id, messageId)));
  }

  /** One topic, from the topic list or the tabs (long press on the topic). */
  public static void openTopic (ViewController<?> c, TdApi.Chat chat, TdApi.ForumTopic topic) {
    List<Part> parts = new ArrayList<>();
    parts.add(new Part(topic.info.forumTopicId, com.fahadali.xgram.topics.XgramForums.topicReadInboxId(c.tdlib(), chat.id, topic), topic.unreadCount, null));
    run(c, chat, parts, (messageId, forumTopicId) -> openInTopic(c, chat, messageId, forumTopicId));
  }

  /** The whole forum, from the topic list's ⋮: every topic with unread messages, the busiest first (at most 8). */
  public static void openForum (ViewController<?> c, TdApi.Chat chat, List<TdApi.ForumTopic> topics) {
    List<TdApi.ForumTopic> unread = new ArrayList<>();
    for (TdApi.ForumTopic topic : topics) {
      if (topic != null && topic.unreadCount > 0) {
        unread.add(topic);
      }
    }
    if (unread.isEmpty()) {
      UI.showToast(R.string.XgramCatchUpNothing, android.widget.Toast.LENGTH_SHORT);
      return;
    }
    java.util.Collections.sort(unread, (x, y) -> Integer.compare(y.unreadCount, x.unreadCount));
    List<Part> parts = new ArrayList<>();
    for (int i = 0; i < unread.size() && i < 8; i++) {
      TdApi.ForumTopic topic = unread.get(i);
      parts.add(new Part(topic.info.forumTopicId, com.fahadali.xgram.topics.XgramForums.topicReadInboxId(c.tdlib(), chat.id, topic), topic.unreadCount, topic.info.name));
    }
    run(c, chat, parts, (messageId, forumTopicId) -> openInTopic(c, chat, messageId, forumTopicId));
  }

  private static void openInTopic (ViewController<?> c, TdApi.Chat chat, long messageId, int forumTopicId) {
    org.thunderdog.challegram.telegram.TdlibUi.ChatOpenParameters params = new org.thunderdog.challegram.telegram.TdlibUi.ChatOpenParameters().keepStack();
    if (forumTopicId != 0) {
      params.messageTopicId = new TdApi.MessageTopicForum(forumTopicId);
    }
    params.highlightMessage(org.thunderdog.challegram.component.chat.MessagesManager.HIGHLIGHT_MODE_NORMAL, new MessageId(chat.id, messageId));
    c.tdlib().ui().openChat(c, chat, params);
  }

  /**
   * Gemini Nano on the phone when AICore has it (free, private, offline), else Gemini with the user's key; with
   * neither, starts Nano's download when the phone can run it, or asks for a key.
   */
  private static void run (ViewController<?> c, TdApi.Chat chat, List<Part> parts, Jump jump) {
    XgramCatchUpNano.status(status -> UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      final String key = XgramSettings.instance().geminiKey();
      final int engine = XgramSettings.instance().catchUpEngine();
      if (engine == XgramSettings.CATCHUP_GEMINI) {
        if (!key.isEmpty()) {
          run(c, chat, parts, jump, key);
        } else {
          askForKey(c, () -> run(c, chat, parts, jump));
        }
        return;
      }
      if (engine == XgramSettings.CATCHUP_PHONE) {
        if (status == XgramCatchUpNano.AVAILABLE) {
          run(c, chat, parts, jump, null);
        } else if (status == XgramCatchUpNano.DOWNLOADABLE || status == XgramCatchUpNano.DOWNLOADING) {
          if (status == XgramCatchUpNano.DOWNLOADABLE) {
            XgramCatchUpNano.startDownload();
          }
          UI.showToast(R.string.XgramCatchUpNanoDownloading, android.widget.Toast.LENGTH_LONG);
        } else {
          UI.showToast(R.string.XgramCatchUpNanoUnsupported, android.widget.Toast.LENGTH_LONG);
        }
        return;
      }
      if (status == XgramCatchUpNano.AVAILABLE) {
        run(c, chat, parts, jump, null);
      } else if (!key.isEmpty()) {
        run(c, chat, parts, jump, key);
      } else if (status == XgramCatchUpNano.DOWNLOADABLE || status == XgramCatchUpNano.DOWNLOADING) {
        if (status == XgramCatchUpNano.DOWNLOADABLE) {
          XgramCatchUpNano.startDownload();
        }
        UI.showToast(R.string.XgramCatchUpNanoDownloading, android.widget.Toast.LENGTH_LONG);
      } else {
        askForKey(c, () -> run(c, chat, parts, jump));
      }
    }));
  }

  /** [key]: Gemini with the user's key; null: Gemini Nano on the phone. */
  private static void run (ViewController<?> c, TdApi.Chat chat, List<Part> parts, Jump jump, @Nullable String key) {
    final Tdlib tdlib = c.tdlib();
    final boolean[] cancelled = {false};
    c.context().showProgressDelayed(Lang.getString(R.string.XgramCatchUpWorking), () -> cancelled[0] = true, 150);
    final int perPart = Math.max(40, MAX_MESSAGES / parts.size());
    final List<List<TdApi.Message>> loaded = new ArrayList<>();
    loadParts(tdlib, chat.id, parts, 0, perPart, loaded, () -> {
      if (cancelled[0]) {
        return;
      }
      boolean anyUnread = false;
      for (Part part : parts) {
        anyUnread |= part.unread > 0;
      }
      final List<Long> ids = new ArrayList<>();
      final List<Integer> topicIds = new ArrayList<>();
      StringBuilder transcript = new StringBuilder();
      transcript.append("Chat: ").append(chat.title).append('\n');
      int count = 0;
      for (int i = 0; i < parts.size(); i++) {
        Part part = parts.get(i);
        List<TdApi.Message> messages = new ArrayList<>();
        for (TdApi.Message message : loaded.get(i)) {
          if (part.unread > 0 ? message.id > part.readId : messages.size() < recent()) {
            messages.add(0, message); // TDLib pages newest first: oldest first for the transcript
          }
        }
        if (messages.isEmpty()) {
          continue;
        }
        if (part.title != null) {
          transcript.append("\nTopic: ").append(part.title).append('\n');
        }
        count += messages.size();
        appendTranscript(tdlib, messages, part.forumTopicId, ids, topicIds, transcript);
      }
      if (ids.isEmpty()) {
        finish(c, cancelled, () -> UI.showToast(R.string.XgramCatchUpNothing, android.widget.Toast.LENGTH_SHORT));
        return;
      }
      final boolean wasUnread = anyUnread;
      final int total = count;
      org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up: %d messages from %d parts, %d characters", total, parts.size(), transcript.length());
      final XgramCatchUpGemini.Result onResult = (points, error) -> tdlib.ui().post(() -> {
        if (cancelled[0]) {
          return;
        }
        finish(c, cancelled, () -> {
          if (error != null) {
            org.thunderdog.challegram.Log.w(org.thunderdog.challegram.Log.TAG_MESSAGES_LOADER, "XGram catch up failed: %s", error);
            // A dialog, not a toast: Google's reasons are long and a toast cuts them off
            c.openAlert(R.string.XgramCatchUpTitle, Lang.getString(R.string.XgramCatchUpFailed, error), (dialog, which) -> { });
          } else if (points == null || points.isEmpty()) {
            UI.showToast(R.string.XgramCatchUpNothing, android.widget.Toast.LENGTH_SHORT);
          } else {
            showSheet(c, wasUnread, total, points, ids, topicIds, jump, key == null);
          }
        });
      });
      if (key != null) {
        XgramCatchUpGemini.recap(transcript.toString(), key, XgramSettings.instance().catchUpModel(), onResult);
      } else {
        XgramCatchUpNano.recap(transcript.toString(), onResult);
      }
    });
  }

  private static void loadParts (Tdlib tdlib, long chatId, List<Part> parts, int index, int perPart, List<List<TdApi.Message>> out, Runnable done) {
    if (index >= parts.size()) {
      done.run();
      return;
    }
    Part part = parts.get(index);
    List<TdApi.Message> messages = new ArrayList<>();
    out.add(messages);
    load(tdlib, chatId, part.forumTopicId, 0, part.unread > 0 ? part.readId : Long.MAX_VALUE, Math.min(perPart, MAX_MESSAGES), messages,
      () -> loadParts(tdlib, chatId, parts, index + 1, perPart, out, done));
  }

  private static void finish (ViewController<?> m, boolean[] cancelled, Runnable after) {
    UI.post(() -> {
      if (cancelled[0]) {
        return;
      }
      cancelled[0] = true; // done: a late cancel of the progress changes nothing
      m.context().hideProgress(false);
      if (!m.isDestroyed()) {
        after.run();
      }
    });
  }

  /**
   * Pages back from the newest message until [stopAtId] (or [cap], or the start of the chat). TDLib includes the
   * from-message in each page and often answers with only a few messages (sometimes only that one), so only older
   * messages count as progress, and a few pages without any end the loading instead of asking forever.
   */
  private static void load (Tdlib tdlib, long chatId, int forumTopicId, long fromMessageId, long stopAtId, int cap, List<TdApi.Message> out, Runnable done) {
    load(tdlib, chatId, forumTopicId, fromMessageId, stopAtId, cap, out, done, 0);
  }

  private static void load (Tdlib tdlib, long chatId, int forumTopicId, long fromMessageId, long stopAtId, int cap, List<TdApi.Message> out, Runnable done, int stalls) {
    final int limit = stopAtId == Long.MAX_VALUE ? Math.min(PAGE, recent()) : PAGE;
    TdApi.Function<TdApi.Messages> function = forumTopicId != 0 ?
      new TdApi.GetForumTopicHistory(chatId, forumTopicId, fromMessageId, 0, limit) :
      new TdApi.GetChatHistory(chatId, fromMessageId, 0, limit, false);
    tdlib.send(function, (messages, error) -> {
      long oldest = fromMessageId;
      int added = 0;
      if (messages != null && messages.messages != null) {
        for (TdApi.Message message : messages.messages) {
          if (message == null || (fromMessageId != 0 && message.id >= fromMessageId)) {
            continue;
          }
          out.add(message);
          added++;
          oldest = oldest == 0 ? message.id : Math.min(oldest, message.id);
        }
      }
      final int nextStalls = added == 0 ? stalls + 1 : 0;
      final boolean enough = stopAtId == Long.MAX_VALUE ? out.size() >= recent() : (oldest != 0 && oldest <= stopAtId) || out.size() >= cap;
      if (error != null || enough || nextStalls >= 3 || (added == 0 && (messages == null || messages.totalCount == 0))) {
        done.run();
      } else {
        load(tdlib, chatId, forumTopicId, oldest, stopAtId, cap, out, done, nextStalls);
      }
    });
  }

  /** One line per message, "[n] Name: text"; line n is message ids[n - 1] in topic topicIds[n - 1]. */
  private static void appendTranscript (Tdlib tdlib, List<TdApi.Message> messages, int forumTopicId, List<Long> ids, List<Integer> topicIds, StringBuilder b) {
    final int first = ids.size();
    for (TdApi.Message message : messages) {
      String text = messageText(tdlib, message);
      if (StringUtils.isEmpty(text)) {
        continue;
      }
      ids.add(message.id);
      topicIds.add(forumTopicId);
      int n = ids.size();
      String name = message.isOutgoing ? "You" : tdlib.senderName(message.senderId, true);
      b.append('[').append(n).append("] ").append(StringUtils.isEmpty(name) ? "?" : name);
      if (message.forwardInfo != null) {
        b.append(" (forwarded)");
      }
      if (message.replyTo instanceof TdApi.MessageReplyToMessage) {
        int at = ids.subList(first, ids.size()).indexOf(((TdApi.MessageReplyToMessage) message.replyTo).messageId);
        if (at >= 0) {
          b.append(" (reply to [").append(first + at + 1).append("])");
        }
      }
      b.append(": ").append(text.length() > MAX_LINE ? text.substring(0, MAX_LINE) + "…" : text).append('\n');
    }
  }

  @Nullable
  private static String messageText (Tdlib tdlib, TdApi.Message message) {
    TdApi.MessageContent content = message.content;
    if (content == null) {
      return null;
    }
    TdApi.FormattedText text = Td.textOrCaption(content);
    if (XgramContentText.isDescribed(content)) {
      TdApi.FormattedText described = XgramContentText.describe(tdlib, content);
      if (described != null && !StringUtils.isEmpty(described.text)) {
        return described.text.replace('\n', ' ');
      }
    }
    String kind = kind(content);
    String body = text != null && !StringUtils.isEmpty(text.text) ? text.text.replace('\n', ' ') : null;
    if (kind == null) {
      return body;
    }
    return body != null ? "(" + kind + ") " + body : "(" + kind + ")";
  }

  /** What a media message is, for the model (it reads English labels fine whatever the chat's language). */
  @Nullable
  private static String kind (TdApi.MessageContent content) {
    switch (content.getConstructor()) {
      case TdApi.MessagePhoto.CONSTRUCTOR: return "photo";
      case TdApi.MessageVideo.CONSTRUCTOR: return "video";
      case TdApi.MessageAnimation.CONSTRUCTOR: return "GIF";
      case TdApi.MessageSticker.CONSTRUCTOR: return "sticker " + ((TdApi.MessageSticker) content).sticker.emoji;
      case TdApi.MessageVoiceNote.CONSTRUCTOR: return "voice message";
      case TdApi.MessageVideoNote.CONSTRUCTOR: return "round video";
      case TdApi.MessageAudio.CONSTRUCTOR: return "audio";
      case TdApi.MessageDocument.CONSTRUCTOR: return "file " + ((TdApi.MessageDocument) content).document.fileName;
      case TdApi.MessageLocation.CONSTRUCTOR: return "location";
      case TdApi.MessageContact.CONSTRUCTOR: return "contact";
      case TdApi.MessagePoll.CONSTRUCTOR: {
        TdApi.FormattedText question = ((TdApi.MessagePoll) content).poll.question;
        return "poll: " + (question != null ? question.text : "");
      }
      case TdApi.MessageChatAddMembers.CONSTRUCTOR: return "joined";
      case TdApi.MessageChatJoinByLink.CONSTRUCTOR: return "joined";
      case TdApi.MessageChatDeleteMember.CONSTRUCTOR: return "left";
      case TdApi.MessageText.CONSTRUCTOR: return null;
      default: return null;
    }
  }

  private static void askForKey (ViewController<?> m, Runnable retry) {
    m.showOptions(Lang.getString(R.string.XgramCatchUpNoKey), new int[] {R.id.btn_xgramSpeechGeminiKey, R.id.btn_xgramSpeechGeminiGetKey},
      new String[] {Lang.getString(R.string.XgramCatchUpAddKey), Lang.getString(R.string.XgramSpeechGeminiGetKey)},
      null, new int[] {R.drawable.baseline_vpn_key_24, R.drawable.baseline_open_in_browser_24}, (v, id) -> {
        if (id == R.id.btn_xgramSpeechGeminiKey) {
          m.openInputAlert(Lang.getString(R.string.XgramSpeechGeminiKey), Lang.getString(R.string.XgramSpeechGeminiKeyHint), R.string.Save, R.string.Cancel, null, (inputView, result) -> {
            String key = result.trim();
            if (key.isEmpty()) {
              return false;
            }
            XgramSettings.instance().setGeminiKey(key);
            UI.post(retry, 300);
            return true;
          }, true);
        } else if (id == R.id.btn_xgramSpeechGeminiGetKey) {
          m.tdlib().ui().openUrl(m, "https://aistudio.google.com/apikey", new org.thunderdog.challegram.telegram.TdlibUi.UrlOpenParameters().disableInstantView());
        }
        return true;
      });
  }

  // The sheet

  private static void showSheet (ViewController<?> m, boolean wasUnread, int count, List<XgramCatchUpGemini.Point> points, List<Long> ids, List<Integer> topicIds, Jump jump, boolean onPhone) {
    final boolean m3 = XgramExpressive.isEnabled();
    final String title = Lang.getString(R.string.XgramCatchUpTitle);
    final int maxScrollHeight = Math.round(Screen.currentHeight() * .6f);
    m.showPopup(title, true, Text.LINE_COUNT_UNLIMITED, (popupLayout, optionsLayout) -> {
      final Context context = optionsLayout.getContext();
      LinearLayout content = new LinearLayout(context);
      content.setOrientation(LinearLayout.VERTICAL);
      int contentHeight = 0;

      // What was read: "42 unread messages" or "The last 100 messages"
      TextView about = new TextView(context);
      about.setText(Lang.getString(wasUnread ? R.string.XgramCatchUpAboutUnread : R.string.XgramCatchUpAboutRecent, count));
      about.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      about.setTypeface(Fonts.getRobotoRegular());
      about.setTextColor(m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight));
      about.setPadding(Screen.dp(m3 ? 24f : 16f), 0, Screen.dp(16f), Screen.dp(8f));
      content.addView(about, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      contentHeight += Screen.dp(28f);

      final List<TextView> rows = new ArrayList<>();
      final List<String> texts = new ArrayList<>();
      for (int i = 0; i < points.size(); i++) {
        final XgramCatchUpGemini.Point point = points.get(i);
        final int cited = firstCited(point, ids);
        final long messageId = cited >= 0 ? ids.get(cited) : 0;
        final int citedTopic = cited >= 0 ? topicIds.get(cited) : 0;
        TextView row = new TextView(context);
        row.setText(m3 ? point.text : "• " + point.text);
        row.setTextSize(TypedValue.COMPLEX_UNIT_DIP, m3 ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_L) : 15f);
        row.setTypeface(Fonts.getRobotoRegular());
        row.setLineSpacing(Screen.dp(2f), 1f);
        row.setTextColor(m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text));
        row.setGravity(Gravity.CENTER_VERTICAL | (Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT));
        row.setPadding(Screen.dp(16f), Screen.dp(12f), Screen.dp(16f), Screen.dp(12f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (m3) {
          final int segment = points.size() == 1 ? XgramExpressive.SEGMENT_SINGLE :
            i == 0 ? XgramExpressive.SEGMENT_FIRST :
            i == points.size() - 1 ? XgramExpressive.SEGMENT_LAST : XgramExpressive.SEGMENT_MIDDLE;
          XgramExpressive.MorphDrawable morph = XgramExpressive.attachPressMorph(row,
            XgramExpressive.color(XgramExpressive.SURFACE_BRIGHT), XgramExpressive.CORNER_NONE, XgramExpressive.LIST_PRESSED_CORNER);
          morph.setColorRole(XgramExpressive.SURFACE_BRIGHT);
          morph.setSegment(segment);
          params.leftMargin = params.rightMargin = Screen.dp(XgramExpressive.LIST_INSET);
          params.topMargin = i == 0 ? 0 : Screen.dp(XgramExpressive.LIST_GAP);
        } else {
          RippleSupport.setTransparentSelector(row);
          row.setPadding(Screen.dp(16f), Screen.dp(10f), Screen.dp(16f), Screen.dp(10f));
        }
        if (messageId != 0) {
          row.setOnClickListener(v -> {
            popupLayout.hideWindow(true);
            jump.to(messageId, citedTopic);
          });
        }
        content.addView(row, params);
        rows.add(row);
        texts.add(point.text);
        contentHeight += Screen.dp(64f);
      }

      TextView footer = new TextView(context);
      footer.setText(Lang.getString(onPhone ? R.string.XgramCatchUpFooterNano : R.string.XgramCatchUpFooter));
      footer.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
      footer.setTypeface(Fonts.getRobotoRegular());
      footer.setTextColor(m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight));
      footer.setPadding(Screen.dp(m3 ? 24f : 16f), Screen.dp(12f), Screen.dp(16f), Screen.dp(8f));
      content.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      contentHeight += Screen.dp(56f);

      ScrollView scrollView = new ScrollView(context) {
        @Override
        protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
          int maxHeight = maxScrollHeight;
          if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            maxHeight = Math.min(maxHeight, Math.max(Screen.dp(96f), MeasureSpec.getSize(heightMeasureSpec) - Screen.dp(m3 ? 88f : 108f)));
          }
          super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        }
      };
      scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
      scrollView.setVerticalScrollBarEnabled(!m3);
      scrollView.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      optionsLayout.addView(scrollView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      int totalHeight = Math.min(contentHeight, maxScrollHeight);

      final String copyText = copyText(points);
      // Listen: the phone reads the points out loud, karaoke style (XgramCatchUpReader)
      final TextView[] listenButton = new TextView[1];
      final XgramCatchUpReader reader = new XgramCatchUpReader(context, rows, texts, m3 ? 0 : 2,
        m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text),
        m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink),
        scrollView, state -> {
          if (listenButton[0] != null) {
            listenButton[0].setText(Lang.getString(state == XgramCatchUpReader.READING ? R.string.XgramCatchUpStop : state == XgramCatchUpReader.PREPARING ? R.string.XgramCatchUpPreparing : R.string.XgramCatchUpListen));
          }
        });
      popupLayout.setDismissListener(popup -> reader.release());
      if (m3) {
        TextView copy = XgramR5Sheets.tonalButton(context, Lang.getString(R.string.Copy), null);
        copy.setOnClickListener(v -> {
          popupLayout.hideWindow(true);
          com.fahadali.xgram.appearance.XgramR5SheetsInfo.copy(copyText);
        });
        TextView done = XgramR5Sheets.filledButton(context, Lang.getString(R.string.Done), false, null);
        done.setOnClickListener(v -> popupLayout.hideWindow(true));
        TextView listen = XgramR5Sheets.textButton(context, Lang.getString(R.string.XgramCatchUpListen), XgramExpressive.PRIMARY, null);
        listen.setOnClickListener(v -> reader.toggle());
        listenButton[0] = listen;
        LinearLayout actions = XgramR5Sheets.actionsRow(context, listen, copy, done);
        optionsLayout.addView(actions);
        LinearLayout.LayoutParams actionsParams = (LinearLayout.LayoutParams) actions.getLayoutParams();
        totalHeight += actionsParams.height + actionsParams.bottomMargin;
      } else {
        TextView listen = OptionsLayout.genOptionView(m.context(), R.id.btn_xgramCatchUpListen, Lang.getString(R.string.XgramCatchUpListen), ViewController.OptionColor.NORMAL, R.drawable.baseline_volume_up_24, ViewController.OptionColor.NORMAL, v -> reader.toggle(), m.getThemeListeners(), null);
        RippleSupport.setTransparentSelector(listen);
        listenButton[0] = listen;
        optionsLayout.addView(listen, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(54f)));
        totalHeight += Screen.dp(54f);
        TextView copy = OptionsLayout.genOptionView(m.context(), R.id.btn_copyText, Lang.getString(R.string.Copy), ViewController.OptionColor.NORMAL, R.drawable.baseline_content_copy_24, ViewController.OptionColor.NORMAL, v -> {
          popupLayout.hideWindow(true);
          UI.copyText(copyText, R.string.CopiedText);
        }, m.getThemeListeners(), null);
        RippleSupport.setTransparentSelector(copy);
        optionsLayout.addView(copy, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(54f)));
        totalHeight += Screen.dp(54f);
      }
      return totalHeight;
    }, null);
  }

  /** The index (in ids) of the earliest message the point cites, or -1. */
  private static int firstCited (XgramCatchUpGemini.Point point, List<Long> ids) {
    int best = -1;
    for (int n : point.cites) {
      if (n >= 1 && n <= ids.size() && (best == -1 || ids.get(n - 1) < ids.get(best))) {
        best = n - 1;
      }
    }
    return best;
  }

  private static String copyText (List<XgramCatchUpGemini.Point> points) {
    StringBuilder b = new StringBuilder();
    for (XgramCatchUpGemini.Point point : points) {
      if (b.length() > 0) {
        b.append('\n');
      }
      b.append("• ").append(point.text);
    }
    return b.toString();
  }
}
