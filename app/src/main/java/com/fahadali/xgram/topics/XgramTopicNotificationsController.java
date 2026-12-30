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
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.DoubleHeaderView;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.NotificationSettingsListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import me.vkryl.core.collection.IntList;

/**
 * Topic notifications: all topics of a group and whether they notify you, first those with a setting of their own. A tap
 * turns a topic on (also while the group is muted, see {@link XgramTopicNotifications}), mutes it for a while or
 * forever, or lets it do the same as the group again. From the group's notification settings and the topic list's menu.
 */
public final class XgramTopicNotificationsController extends RecyclerViewController<Long> implements View.OnClickListener, ChatListener, NotificationSettingsListener {
  private static final int PAGE_SIZE = 100, MAX_PAGES = 20;
  private static final long REBUILD_DELAY_MS = 100;

  private SettingsAdapter adapter;
  /** As Telegram sorts them: pinned, then by the last message. */
  private final Map<Integer, TdApi.ForumTopic> topics = new LinkedHashMap<>();
  private boolean isLoaded, isFailed;

  private final Runnable rebuild = () -> {
    if (!isDestroyed()) {
      buildItems();
    }
  };

  public XgramTopicNotificationsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  public static void open (ViewController<?> context, long chatId) {
    final XgramTopicNotificationsController c = new XgramTopicNotificationsController(context.context(), context.tdlib());
    c.setArguments(chatId);
    if (com.fahadali.xgram.layout.XgramTwoPane.replacesRightPane(context)) {
      com.fahadali.xgram.layout.XgramTwoPane.showOnRight(context, c); // two panes: replace, don't stack
      return;
    }
    NavigationController navigation = context.navigationController();
    if (navigation == null) {
      navigation = context.context().navigation();
    }
    if (navigation != null) {
      navigation.navigateTo(c);
    }
  }

  private long chatId () {
    final Long id = getArguments();
    return id != null ? id : 0;
  }

  @Override
  public int getId () {
    return R.id.controller_xgramTopicNotifications;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramTopicNotify);
  }

  /** Of which group: under the title, and in the picture (TgxPagesLater, TopicNotificationsPreview). */
  public String xgramChatTitle () {
    return tdlib.chatTitle(chatId());
  }

  /** Classic design: the group under the title, as on its own notification settings. */
  private @Nullable DoubleHeaderView headerCell;

  @Override
  public View getCustomHeaderCell () {
    return headerCell;
  }

  @Override
  public void onChatTitleChanged (long chatId, String title) {
    runOnUiThreadOptional(() -> {
      if (headerCell != null) {
        headerCell.setSubtitle(xgramChatTitle());
      }
      rebuildSoon();
    });
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    if (!XgramExpressive.isEnabled()) {
      headerCell = new DoubleHeaderView(context);
      headerCell.setThemedTextColor(this);
      headerCell.initWithMargin(Screen.dp(49f), true);
      headerCell.setTitle(getName());
      headerCell.setSubtitle(xgramChatTitle());
    }
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        final TdApi.ForumTopic topic = xgramTopicOf(item);
        if (topic != null) {
          view.setName(XgramForums.topicTitle(topic.info));
          view.setData(xgramStateOf(topic));
          if (!XgramExpressive.isEnabled()) {
            setTopicIcon(view, topic);
          }
        }
      }
    };
    final ForumTopicList known = ForumTopicList.obtain(tdlib, chatId());
    for (int i = 0; known.isLoaded() && i < known.size(); i++) { // from the topic list: there at once, and again with the rest
      final TdApi.ForumTopic topic = known.get(i);
      topics.put(topic.info.forumTopicId, new TdApi.ForumTopic(topic.info, topic.lastMessage, topic.order, topic.isPinned, topic.unreadCount,
        topic.lastReadInboxMessageId, topic.lastReadOutboxMessageId, topic.unreadMentionCount, topic.unreadReactionCount, topic.unreadPollVoteCount,
        topic.notificationSettings, topic.draftMessage));
    }
    buildItems();
    recyclerView.setAdapter(adapter);
    tdlib.listeners().subscribeToChatUpdates(chatId(), this);
    tdlib.listeners().subscribeToSettingsUpdates(this);
    load(0, 0, 0, 0);
  }

  /** The row's own icon only keeps the place: the topic's is a view on top of it. */
  private void setTopicIcon (SettingView view, TdApi.ForumTopic topic) {
    view.setIconColorId(ColorId.icon);
    view.setIconAlpha(0f);
    TopicIconView iconView = null;
    for (int i = 0; i < view.getChildCount() && iconView == null; i++) {
      if (view.getChildAt(i) instanceof TopicIconView) {
        iconView = (TopicIconView) view.getChildAt(i);
      }
    }
    final int gravity = Gravity.CENTER_VERTICAL | (Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT);
    if (iconView == null) {
      iconView = new TopicIconView(context());
      final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(Screen.dp(28f), Screen.dp(28f), gravity);
      params.leftMargin = params.rightMargin = Screen.dp(16f);
      iconView.setLayoutParams(params);
      view.addView(iconView);
    } else {
      org.thunderdog.challegram.tool.Views.setGravity(iconView, gravity);
    }
    iconView.setTopic(tdlib, topic.info);
  }

  @Override
  public void destroy () {
    super.destroy();
    tdlib.listeners().unsubscribeFromChatUpdates(chatId(), this);
    tdlib.listeners().unsubscribeFromSettingsUpdates(this);
    tdlib.ui().removeCallbacks(rebuild);
  }

  // The topics

  private void load (int offsetDate, long offsetMessageId, int offsetTopicId, int page) {
    final long waitMs = XgramTopicFlood.waitMs(tdlib);
    if (waitMs > 0) {
      loadLater(offsetDate, offsetMessageId, offsetTopicId, page, waitMs);
      return;
    }
    tdlib.send(new TdApi.GetForumTopics(chatId(), "", 0, false, false, offsetDate, offsetMessageId, offsetTopicId, PAGE_SIZE), (result, error) -> runOnUiThreadOptional(() -> {
      if (error != null) {
        final long delayMs = XgramTopicFlood.onError(tdlib, error, 0);
        if (error.code == 429) {
          loadLater(offsetDate, offsetMessageId, offsetTopicId, page, delayMs);
          return;
        }
        isLoaded = isFailed = true;
        buildItems();
        UI.showError(error);
        return;
      }
      for (TdApi.ForumTopic topic : result.topics) {
        XgramTopicMute.onSettings(tdlib, chatId(), topic);
        topics.put(topic.info.forumTopicId, topic);
      }
      final boolean hasMore = result.topics.length > 0 && page + 1 < MAX_PAGES &&
        (result.nextOffsetDate != 0 || result.nextOffsetMessageId != 0 || result.nextOffsetForumTopicId != 0);
      isLoaded = !hasMore;
      buildItems();
      if (hasMore) {
        load(result.nextOffsetDate, result.nextOffsetMessageId, result.nextOffsetForumTopicId, page + 1);
      }
    }));
  }

  private void loadLater (int offsetDate, long offsetMessageId, int offsetTopicId, int page, long delayMs) {
    tdlib.ui().postDelayed(() -> {
      if (!isDestroyed()) {
        load(offsetDate, offsetMessageId, offsetTopicId, page);
      }
    }, Math.max(1000L, delayMs));
  }

  @Override
  public void onForumTopicUpdated (TdApi.UpdateForumTopic update) {
    if (update.chatId == chatId()) {
      runOnUiThreadOptional(() -> {
        final TdApi.ForumTopic topic = topics.get(update.forumTopicId);
        if (topic != null) {
          topic.notificationSettings = update.notificationSettings;
          rebuildSoon();
        }
      });
    }
  }

  @Override
  public void onForumTopicInfoChanged (TdApi.ForumTopicInfo info) {
    if (info.chatId == chatId()) {
      runOnUiThreadOptional(() -> {
        final TdApi.ForumTopic topic = topics.get(info.forumTopicId);
        if (topic != null) {
          topic.info = info;
          rebuildSoon();
        }
      });
    }
  }

  @Override
  public void onNotificationSettingsChanged (TdApi.NotificationSettingsScope scope, TdApi.ScopeNotificationSettings settings) {
    runOnUiThreadOptional(this::rebuildSoon);
  }

  @Override
  public void onNotificationSettingsChanged (long chatId, TdApi.ChatNotificationSettings settings) {
    if (chatId == chatId()) {
      runOnUiThreadOptional(this::rebuildSoon);
    }
  }

  private void rebuildSoon () {
    tdlib.ui().removeCallbacks(rebuild);
    tdlib.ui().postDelayed(rebuild, REBUILD_DELAY_MS);
  }

  // Rows

  private static boolean isOwn (TdApi.ForumTopic topic) {
    return topic.notificationSettings != null && !topic.notificationSettings.useDefaultMuteFor;
  }

  private void buildItems () {
    final List<TdApi.ForumTopic> own = new ArrayList<>(), same = new ArrayList<>();
    for (TdApi.ForumTopic topic : topics.values()) {
      (isOwn(topic) ? own : same).add(topic);
    }
    final List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramTopicNotifyInfo));
    if (!own.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramTopicNotifyOwn));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      addRows(items, own);
      if (isLoaded) { // it resets all of them
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramTopicNotifyReset, R.drawable.baseline_undo_24, R.string.XgramTopicNotifyReset));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    if (!same.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramTopicNotifySameHeader));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      addRows(items, same);
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    if (!isLoaded) {
      items.add(XgramExpressive.isEnabled() ? new ListItem(ListItem.TYPE_PROGRESS) : new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.LoadingInformation));
    } else if (topics.isEmpty() && !isFailed) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramNoTopics));
    }
    adapter.setItems(items, false);
  }

  private static void addRows (List<ListItem> items, List<TdApi.ForumTopic> topics) {
    boolean isFirst = true;
    for (TdApi.ForumTopic topic : topics) {
      if (!isFirst) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      isFirst = false;
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramTopicNotifyRow, R.drawable.baseline_forum_24, "", false).setLongId(topic.info.forumTopicId));
    }
  }

  // Also read by the Compose rows and the page's picture (TgxPagesLater, TopicNotificationsPreview)

  @Nullable
  public TdApi.ForumTopic xgramTopicOf (ListItem item) {
    return item.getId() == R.id.btn_xgramTopicNotifyRow ? topics.get((int) item.getLongId()) : null;
  }

  public boolean xgramIsOn (TdApi.ForumTopic topic) {
    return isOwn(topic) ? XgramTopicMute.muteFor(tdlib, chatId(), topic.info.forumTopicId) == 0 : tdlib.chatNotificationsEnabled(chatId());
  }

  /** "On", "Muted" or when it is on again. */
  public String xgramStateOf (TdApi.ForumTopic topic) {
    if (xgramIsOn(topic)) {
      return Lang.getString(R.string.XgramTopicNotificationsOn);
    }
    final int muteFor = isOwn(topic) ? XgramTopicMute.muteFor(tdlib, chatId(), topic.info.forumTopicId) : 0;
    return muteFor > 0 && !TD.isMutedForever(muteFor) ? TdlibUi.getValueForSettings(muteFor) : Lang.getString(R.string.XgramTopicMuted);
  }

  /** For the picture: a topic with a setting of its own and one that does the same as the group, as far as there are any. */
  public List<TdApi.ForumTopic> xgramExamples () {
    TdApi.ForumTopic own = null, same = null;
    for (TdApi.ForumTopic topic : topics.values()) {
      if (isOwn(topic)) {
        own = own != null ? own : topic;
      } else {
        same = same != null ? same : topic;
      }
    }
    final List<TdApi.ForumTopic> result = new ArrayList<>(2);
    if (own != null) {
      result.add(own);
    }
    if (same != null) {
      result.add(same);
    }
    return result;
  }

  // Taps

  @Override
  public void onClick (View v) {
    final Object tag = v.getTag();
    if (!(tag instanceof ListItem)) {
      return;
    }
    final TdApi.ForumTopic topic = xgramTopicOf((ListItem) tag);
    if (topic != null) {
      showOptions(topic);
    } else if (v.getId() == R.id.btn_xgramTopicNotifyReset) {
      showConfirm(Lang.getString(R.string.XgramTopicNotifyResetAsk), Lang.getString(R.string.XgramTopicNotifyReset), R.drawable.baseline_undo_24, OptionColor.NORMAL, () -> {
        for (TdApi.ForumTopic each : new ArrayList<>(topics.values())) {
          if (isOwn(each)) {
            reset(each);
          }
        }
        buildItems();
      });
    }
  }

  private void showOptions (TdApi.ForumTopic topic) {
    final boolean isOwn = isOwn(topic), isOn = xgramIsOn(topic);
    final boolean isForever = isOwn && TD.isMutedForever(XgramTopicMute.muteFor(tdlib, chatId(), topic.info.forumTopicId));
    final boolean canMute = (isOwn || isOn) && !isForever; // one that is muted with the group is turned on, or stays so
    final IntList ids = new IntList(6), icons = new IntList(6);
    final StringList strings = new StringList(6);
    TdlibUi.fillMuteOptions(ids, icons, strings, null, !isOn, canMute, canMute, false, false, null, false);
    if (isOwn) {
      ids.append(R.id.btn_menu_resetToDefault);
      icons.append(R.drawable.baseline_undo_24);
      strings.append(Lang.getString(R.string.XgramTopicNotifySame, Lang.lowercase(Lang.getString(tdlib.chatNotificationsEnabled(chatId()) ? R.string.XgramTopicNotificationsOn : R.string.XgramTopicMuted))));
    }
    showOptions(XgramForums.topicTitle(topic.info), ids.get(), strings.get(), null, icons.get(), (itemView, id) -> {
      if (id == R.id.btn_menu_resetToDefault) {
        reset(topic);
      } else {
        final int muteFor = TdlibUi.getMuteDurationForId(id);
        XgramForums.setTopicMuteFor(tdlib, chatId(), topic, muteFor);
        topic.notificationSettings = XgramForums.copyOf(topic.notificationSettings);
        topic.notificationSettings.useDefaultMuteFor = false;
        topic.notificationSettings.muteFor = muteFor;
      }
      buildItems();
      return true;
    });
  }

  private void reset (TdApi.ForumTopic topic) {
    XgramForums.resetTopicMute(tdlib, chatId(), topic);
    topic.notificationSettings = XgramForums.copyOf(topic.notificationSettings);
    topic.notificationSettings.useDefaultMuteFor = true;
    topic.notificationSettings.muteFor = 0;
  }
}
