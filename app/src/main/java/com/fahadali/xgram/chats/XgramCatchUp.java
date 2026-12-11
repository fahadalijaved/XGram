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
  private static final int MAX_MESSAGES = 300, PAGE = 100, RECENT = 100;
  /** Each message is cut to this many characters in the transcript. */
  private static final int MAX_LINE = 500;

  public static boolean canOffer (Tdlib tdlib, @Nullable TdApi.Chat chat, boolean inThread) {
    return chat != null && !inThread && !ChatId.isSecret(chat.id) && !tdlib.isSelfChat(chat.id);
  }

  public static void open (MessagesController m) {
    final TdApi.Chat chat = m.getChat();
    if (chat == null) {
      return;
    }
    final String key = XgramSettings.instance().geminiKey();
    if (key.isEmpty()) {
      askForKey(m);
      return;
    }
    final Tdlib tdlib = m.tdlib();
    final TdApi.MessageTopic topicId = m.getMessageTopicId();
    final int forumTopicId = topicId instanceof TdApi.MessageTopicForum ? ((TdApi.MessageTopicForum) topicId).forumTopicId : 0;
    final long readId;
    final int unread;
    if (forumTopicId != 0) {
      TdApi.ForumTopic topic = m.xgramTopicReadState();
      readId = topic != null ? com.fahadali.xgram.topics.XgramForums.topicReadInboxId(tdlib, chat.id, topic) : chat.lastReadInboxMessageId;
      unread = topic != null ? topic.unreadCount : 0;
    } else {
      readId = chat.lastReadInboxMessageId;
      unread = chat.unreadCount;
    }
    final boolean[] cancelled = {false};
    m.context().showProgressDelayed(Lang.getString(R.string.XgramCatchUpWorking), () -> cancelled[0] = true, 150);
    final List<TdApi.Message> collected = new ArrayList<>();
    load(tdlib, chat.id, forumTopicId, 0, unread > 0 ? readId : Long.MAX_VALUE, collected, () -> {
      if (cancelled[0]) {
        return;
      }
      // Newest first from TDLib: keep the unread ones (or the last RECENT), oldest first for the transcript
      List<TdApi.Message> messages = new ArrayList<>();
      for (TdApi.Message message : collected) {
        if (unread > 0 ? message.id > readId : messages.size() < RECENT) {
          messages.add(0, message);
        }
      }
      if (messages.isEmpty()) {
        finish(m, cancelled, () -> UI.showToast(R.string.XgramCatchUpNothing, android.widget.Toast.LENGTH_SHORT));
        return;
      }
      final List<Long> ids = new ArrayList<>();
      final String transcript = transcript(tdlib, chat, messages, ids);
      XgramCatchUpGemini.recap(transcript, key, (points, error) -> tdlib.ui().post(() -> {
        if (cancelled[0]) {
          return;
        }
        finish(m, cancelled, () -> {
          if (error != null) {
            UI.showToast(Lang.getString(R.string.XgramCatchUpFailed, error), android.widget.Toast.LENGTH_LONG);
          } else if (points == null || points.isEmpty()) {
            UI.showToast(R.string.XgramCatchUpNothing, android.widget.Toast.LENGTH_SHORT);
          } else {
            showSheet(m, chat.id, unread > 0, messages.size(), points, ids);
          }
        });
      }));
    });
  }

  private static void finish (MessagesController m, boolean[] cancelled, Runnable after) {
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

  /** Pages back from the newest message until [stopAtId] (or MAX_MESSAGES, or the start of the chat). */
  private static void load (Tdlib tdlib, long chatId, int forumTopicId, long fromMessageId, long stopAtId, List<TdApi.Message> out, Runnable done) {
    final int limit = stopAtId == Long.MAX_VALUE ? RECENT : PAGE;
    TdApi.Function<TdApi.Messages> function = forumTopicId != 0 ?
      new TdApi.GetForumTopicHistory(chatId, forumTopicId, fromMessageId, 0, limit) :
      new TdApi.GetChatHistory(chatId, fromMessageId, 0, limit, false);
    tdlib.send(function, (messages, error) -> {
      long oldest = 0;
      boolean reachedEnd = true;
      if (messages != null && messages.messages != null) {
        for (TdApi.Message message : messages.messages) {
          if (message == null) {
            continue;
          }
          out.add(message);
          oldest = oldest == 0 ? message.id : Math.min(oldest, message.id);
          reachedEnd = false;
        }
      }
      final boolean enough = stopAtId == Long.MAX_VALUE ? out.size() >= RECENT : (oldest != 0 && oldest <= stopAtId) || out.size() >= MAX_MESSAGES;
      if (reachedEnd || enough || error != null) {
        done.run();
      } else {
        load(tdlib, chatId, forumTopicId, oldest, stopAtId, out, done);
      }
    });
  }

  /** One line per message, "[n] Name: text"; [ids] gets each line's message id (line n is ids[n - 1]). */
  private static String transcript (Tdlib tdlib, TdApi.Chat chat, List<TdApi.Message> messages, List<Long> ids) {
    StringBuilder b = new StringBuilder();
    b.append("Chat: ").append(chat.title).append('\n');
    for (TdApi.Message message : messages) {
      String text = messageText(tdlib, message);
      if (StringUtils.isEmpty(text)) {
        continue;
      }
      ids.add(message.id);
      int n = ids.size();
      String name = message.isOutgoing ? "You" : tdlib.senderName(message.senderId, true);
      b.append('[').append(n).append("] ").append(StringUtils.isEmpty(name) ? "?" : name);
      if (message.forwardInfo != null) {
        b.append(" (forwarded)");
      }
      if (message.replyTo instanceof TdApi.MessageReplyToMessage) {
        int at = ids.indexOf(((TdApi.MessageReplyToMessage) message.replyTo).messageId);
        if (at >= 0) {
          b.append(" (reply to [").append(at + 1).append("])");
        }
      }
      b.append(": ").append(text.length() > MAX_LINE ? text.substring(0, MAX_LINE) + "…" : text).append('\n');
    }
    return b.toString();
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

  private static void askForKey (MessagesController m) {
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
            UI.post(() -> open(m), 300);
            return true;
          }, true);
        } else if (id == R.id.btn_xgramSpeechGeminiGetKey) {
          m.tdlib().ui().openUrl(m, "https://aistudio.google.com/apikey", new org.thunderdog.challegram.telegram.TdlibUi.UrlOpenParameters().disableInstantView());
        }
        return true;
      });
  }

  // The sheet

  private static void showSheet (MessagesController m, long chatId, boolean wasUnread, int count, List<XgramCatchUpGemini.Point> points, List<Long> ids) {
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

      for (int i = 0; i < points.size(); i++) {
        final XgramCatchUpGemini.Point point = points.get(i);
        final long messageId = firstCited(point, ids);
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
            m.highlightMessage(new MessageId(chatId, messageId));
          });
        }
        content.addView(row, params);
        contentHeight += Screen.dp(64f);
      }

      TextView footer = new TextView(context);
      footer.setText(Lang.getString(R.string.XgramCatchUpFooter));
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
            maxHeight = Math.min(maxHeight, Math.max(Screen.dp(96f), MeasureSpec.getSize(heightMeasureSpec) - Screen.dp(m3 ? 88f : 54f)));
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
      if (m3) {
        TextView copy = XgramR5Sheets.tonalButton(context, Lang.getString(R.string.Copy), null);
        copy.setOnClickListener(v -> {
          popupLayout.hideWindow(true);
          com.fahadali.xgram.appearance.XgramR5SheetsInfo.copy(copyText);
        });
        TextView done = XgramR5Sheets.filledButton(context, Lang.getString(R.string.Done), false, null);
        done.setOnClickListener(v -> popupLayout.hideWindow(true));
        LinearLayout actions = XgramR5Sheets.actionsRow(context, null, copy, done);
        optionsLayout.addView(actions);
        LinearLayout.LayoutParams actionsParams = (LinearLayout.LayoutParams) actions.getLayoutParams();
        totalHeight += actionsParams.height + actionsParams.bottomMargin;
      } else {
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

  private static long firstCited (XgramCatchUpGemini.Point point, List<Long> ids) {
    long best = 0;
    for (int n : point.cites) {
      if (n >= 1 && n <= ids.size()) {
        long id = ids.get(n - 1);
        best = best == 0 ? id : Math.min(best, id);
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
