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
package com.fahadali.xgram.topics;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.widget.AvatarView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Searching a topics group's messages across all its topics: by text, by who sent them, or both. Each result knows
 * its topic, so it opens there at the message. Also finds the group's members matching the text ("Messages from…").
 */
public final class XgramTopicMessageSearch {
  public interface Callback {
    void onSearchChanged ();
  }

  private static final int PAGE = 40;

  private final Tdlib tdlib;
  private final long chatId;
  private final Callback callback;

  private String query = "";
  private @Nullable TdApi.MessageSender sender;
  private int generation;

  public final List<TdApi.Message> messages = new ArrayList<>();
  public final List<TdApi.MessageSender> members = new ArrayList<>();
  private long nextFromMessageId;
  private boolean loading, endReached = true;
  private final Map<Integer, TdApi.ForumTopicInfo> topics = new HashMap<>();
  private final Set<Integer> requestedTopics = new HashSet<>();

  public XgramTopicMessageSearch (Tdlib tdlib, long chatId, Callback callback) {
    this.tdlib = tdlib;
    this.chatId = chatId;
    this.callback = callback;
  }

  public boolean isActive () {
    return !query.isEmpty() || sender != null;
  }

  public boolean isLoading () {
    return loading;
  }

  public boolean isEndReached () {
    return endReached;
  }

  public @Nullable TdApi.MessageSender getSender () {
    return sender;
  }

  public void setQuery (String query) {
    this.query = query != null ? query.trim() : "";
    restart();
  }

  public void setSender (@Nullable TdApi.MessageSender sender) {
    this.sender = sender;
    restart();
  }

  public void clear () {
    query = "";
    sender = null;
    restart();
  }

  private void restart () {
    generation++;
    messages.clear();
    members.clear();
    nextFromMessageId = 0;
    loading = false;
    endReached = !isActive();
    if (isActive()) {
      loadMore();
      if (sender == null) {
        searchMembers();
      }
    }
    callback.onSearchChanged();
  }

  /** "@name" looks for that person only; plain text looks for it in messages, and for members named so too. */
  private String textQuery () {
    return query.startsWith("@") ? "" : query;
  }

  public void loadMore () {
    if (loading || endReached) {
      return;
    }
    if (sender == null && textQuery().isEmpty()) {
      endReached = true; // only "@…" typed: the people come first, their messages once one is picked
      return;
    }
    loading = true;
    final int gen = generation;
    tdlib.send(new TdApi.SearchChatMessages(chatId, null, textQuery(), sender, nextFromMessageId, 0, PAGE, null), (found, error) -> tdlib.ui().post(() -> {
      if (gen != generation) {
        return;
      }
      loading = false;
      if (found == null) {
        endReached = true;
      } else {
        for (TdApi.Message message : found.messages) {
          messages.add(message);
          requestTopic(message);
        }
        nextFromMessageId = found.nextFromMessageId;
        endReached = found.nextFromMessageId == 0 || found.messages.length == 0;
      }
      callback.onSearchChanged();
    }));
  }

  private void searchMembers () {
    String name = query.startsWith("@") ? query.substring(1) : query;
    if (name.isEmpty()) {
      return;
    }
    final int gen = generation;
    tdlib.send(new TdApi.SearchChatMembers(chatId, name, 5, null), (result, error) -> tdlib.ui().post(() -> {
      if (gen != generation || result == null) {
        return;
      }
      for (TdApi.ChatMember member : result.members) {
        members.add(member.memberId);
      }
      if (!members.isEmpty()) {
        callback.onSearchChanged();
      }
    }));
  }

  public static int topicIdOf (TdApi.Message message) {
    return message.topicId instanceof TdApi.MessageTopicForum ? ((TdApi.MessageTopicForum) message.topicId).forumTopicId : 0;
  }

  private void requestTopic (TdApi.Message message) {
    int topicId = topicIdOf(message);
    if (topicId == 0 || !requestedTopics.add(topicId)) {
      return;
    }
    tdlib.send(new TdApi.GetForumTopic(chatId, topicId), (topic, error) -> tdlib.ui().post(() -> {
      if (topic != null) {
        topics.put(topicId, topic.info);
        callback.onSearchChanged();
      }
    }));
  }

  public @Nullable TdApi.ForumTopicInfo topicOf (TdApi.Message message) {
    return topics.get(topicIdOf(message));
  }

  /** Opens the message's topic at the message. */
  public void open (ViewController<?> context, TdApi.Message message) {
    if (message.topicId instanceof TdApi.MessageTopicForum) {
      XgramForums.openTopicLink(context, message.chatId, (TdApi.MessageTopicForum) message.topicId, message, null);
    } else {
      tdlib.ui().openMessage(context, message, null);
    }
  }

  // Rows

  /** A found message: the sender's avatar, their name, the topic it's in, when, and the text. */
  public static final class MessageRow extends LinearLayout {
    private final AvatarView avatar;
    private final TextView name, topic, date, text;
    public @Nullable TdApi.Message message;

    public MessageRow (Context context) {
      super(context);
      setOrientation(HORIZONTAL);
      setGravity(Gravity.CENTER_VERTICAL);
      setPadding(Screen.dp(16f), Screen.dp(10f), Screen.dp(16f), Screen.dp(10f));
      setMinimumHeight(Screen.dp(72f));
      Views.setClickable(this);
      RippleSupport.setTransparentSelector(this);

      avatar = new AvatarView(context);
      LayoutParams avatarParams = new LayoutParams(Screen.dp(44f), Screen.dp(44f));
      avatarParams.setMarginEnd(Screen.dp(14f));
      addView(avatar, avatarParams);

      LinearLayout column = new LinearLayout(context);
      column.setOrientation(VERTICAL);
      addView(column, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

      LinearLayout top = new LinearLayout(context);
      top.setOrientation(HORIZONTAL);
      top.setGravity(Gravity.CENTER_VERTICAL);
      column.addView(top, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      name = line(context, 16f, true);
      top.addView(name, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      date = line(context, 13f, false);
      LayoutParams dateParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      dateParams.setMarginStart(Screen.dp(8f));
      top.addView(date, dateParams);

      topic = line(context, 12f, true);
      topic.setPadding(Screen.dp(8f), Screen.dp(2f), Screen.dp(8f), Screen.dp(2f));
      topic.setCompoundDrawablePadding(Screen.dp(4f));
      LayoutParams topicParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      topicParams.topMargin = Screen.dp(3f);
      column.addView(topic, topicParams);

      text = line(context, 15f, false);
      text.setMaxLines(2);
      text.setSingleLine(false);
      LayoutParams textParams = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      textParams.topMargin = Screen.dp(3f);
      column.addView(text, textParams);
      setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static TextView line (Context context, float size, boolean medium) {
      TextView view = new TextView(context);
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
      view.setSingleLine(true);
      view.setEllipsize(TextUtils.TruncateAt.END);
      view.setTypeface(medium ? Fonts.getRobotoMedium() : Fonts.getRobotoRegular());
      return view;
    }

    public void bind (Tdlib tdlib, TdApi.Message message, @Nullable TdApi.ForumTopicInfo topicInfo) {
      this.message = message;
      avatar.setMessageSender(tdlib, message.senderId);
      name.setText(tdlib.senderName(message, false, false));
      name.setTextColor(Theme.textAccentColor());
      date.setText(Lang.getTimestamp(message.date, TimeUnit.SECONDS));
      date.setTextColor(Theme.textDecentColor());
      ContentPreview preview = ContentPreview.getChatListPreview(tdlib, message.chatId, message, false);
      text.setText(preview.buildText(false));
      text.setTextColor(Theme.textDecentColor());

      int topicColor = topicInfo != null && topicInfo.icon != null && topicInfo.icon.color != 0 ? (0xff000000 | topicInfo.icon.color) : Theme.getColor(ColorId.textNeutral);
      String topicName = topicInfo != null ? (topicInfo.isGeneral && topicInfo.name.isEmpty() ? Lang.getString(R.string.XgramGeneralTopic) : topicInfo.name) :
        XgramTopicMessageSearch.topicIdOf(message) <= 1 ? Lang.getString(R.string.XgramGeneralTopic) : "…";
      topic.setText(topicName);
      topic.setTextColor(topicColor);
      GradientDrawable chip = new GradientDrawable();
      chip.setCornerRadius(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 8f : 4f));
      chip.setColor((topicColor & 0x00ffffff) | 0x24000000);
      topic.setBackground(chip);
      Drawable icon = ContextCompat.getDrawable(getContext(), R.drawable.baseline_forum_24);
      if (icon != null) {
        icon = icon.mutate();
        icon.setTint(topicColor);
        icon.setBounds(0, 0, Screen.dp(14f), Screen.dp(14f));
        topic.setCompoundDrawablesRelative(icon, null, null, null);
      }
    }
  }

  /** "Messages from <person>": a group member whose name matches the text. */
  public static final class MemberRow extends LinearLayout {
    private final AvatarView avatar;
    private final TextView title;
    public @Nullable TdApi.MessageSender sender;

    public MemberRow (Context context) {
      super(context);
      setOrientation(HORIZONTAL);
      setGravity(Gravity.CENTER_VERTICAL);
      setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      Views.setClickable(this);
      RippleSupport.setTransparentSelector(this);
      avatar = new AvatarView(context);
      LayoutParams avatarParams = new LayoutParams(Screen.dp(36f), Screen.dp(36f));
      avatarParams.setMarginEnd(Screen.dp(18f));
      addView(avatar, avatarParams);
      title = MessageRow.line(context, 16f, false);
      addView(title, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));
    }

    public void bind (Tdlib tdlib, TdApi.MessageSender sender) {
      this.sender = sender;
      avatar.setMessageSender(tdlib, sender);
      title.setText(Lang.getString(R.string.XgramTopicSearchFrom, tdlib.senderName(sender)));
      title.setTextColor(Theme.textAccentColor());
    }
  }

  /** A section title ("Topics", "Messages"), or the active "From: <person>" filter with a way to clear it. */
  public static TextView createHeader (Context context) {
    TextView view = new TextView(context);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    view.setTypeface(Fonts.getRobotoMedium());
    view.setGravity(Gravity.CENTER_VERTICAL);
    view.setPadding(Screen.dp(16f), Screen.dp(16f), Screen.dp(16f), Screen.dp(6f));
    view.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    return view;
  }

  public static void bindHeader (TextView view, String text, boolean filter) {
    view.setText(text);
    view.setTextColor(Theme.getColor(ColorId.textNeutral));
    if (filter) {
      Drawable close = ContextCompat.getDrawable(view.getContext(), R.drawable.baseline_close_24);
      if (close != null) {
        close = close.mutate();
        close.setTint(Theme.getColor(ColorId.icon));
      }
      view.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, close, null);
      Views.setClickable(view);
      RippleSupport.setTransparentSelector(view);
    } else {
      view.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null);
      view.setClickable(false);
      view.setBackground(null);
    }
  }
}
