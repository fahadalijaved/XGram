/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 25/12/2018
 */
package org.thunderdog.challegram.telegram;

import android.content.Context;
import android.os.Build;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.app.NotificationManagerCompat;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.TDLib;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Passcode;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.vkryl.core.util.FilteredIterator;
import tgx.td.ChatId;

public class TdlibNotificationHelper implements Iterable<TdlibNotificationGroup> {
  private final TdlibNotificationManager context;
  private final Tdlib tdlib;
  private final int baseNotificationId;

  private final TdlibNotificationStyleDelegate style;

  TdlibNotificationHelper (TdlibNotificationManager context, Tdlib tdlib) {
    this.context = context;
    this.tdlib = tdlib;
    this.baseNotificationId = TdlibNotificationManager.calculateBaseNotificationId(tdlib);
    this.style = new TdlibNotificationStyle(this, tdlib);
  }

  public TdlibNotificationManager context () {
    return context;
  }

  // API

  private final ArrayList<TdlibNotification> notifications = new ArrayList<>();
  private final Map<Integer, TdlibNotificationGroup> groups = new HashMap<>();

  @Nullable
  private TdlibNotificationGroup findNotificationGroup (int groupId) {
    return groups.get(groupId);
  }

  private int indexOfNotification (int notificationId) {
    int i = 0;
    for (TdlibNotification notification : notifications) {
      if (notification.getId() == notificationId)
        return i;
      i++;
    }
    return -1;
  }

  private static boolean accept (TdApi.NotificationGroupType type) {
    if (Config.FORCE_DISABLE_NOTIFICATIONS) {
      // Ignore all notifications in experimental builds
      return false;
    }
    switch (type.getConstructor()) {
      case TdApi.NotificationGroupTypeMessages.CONSTRUCTOR:
      case TdApi.NotificationGroupTypeMentions.CONSTRUCTOR:
      case TdApi.NotificationGroupTypeSecretChat.CONSTRUCTOR: {
        return true;
      }
      case TdApi.NotificationGroupTypeCalls.CONSTRUCTOR:
        break;
    }
    return false;
  }

  public void onTdlibRestart () { // This update means soon updateActiveNotifications will arrive
    // notifications.clear();
    // groups.clear();
  }

  private void hideUnknownNotification (NotificationManagerCompat manager, String tag, int notificationId, boolean isSummary, TdlibNotificationExtras extras) {
    manager.cancel(
      tag,
      notificationId
    );
  }

  @AnyThread
  public boolean isUnknownGroup (int groupId) {
    try {
      return !groups.containsKey(groupId);
    } catch (Throwable ignored) { }
    return true;
  }

  public void removeNotificationGroup (TdlibNotificationExtras extras) {
    xgramRestoreTopicGroup(extras.notificationGroupId);
    TdlibNotificationGroup group = findNotificationGroup(extras.notificationGroupId);
    if (group != null && !group.isEmpty() && com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())) {
      com.fahadali.xgram.topics.XgramTopicNotifications.remove(tdlib, group, extras.maxNotificationId); // XGram: TDLib doesn't know it
    } else if (group != null && !group.isEmpty()) {
      tdlib.client().send(new TdApi.RemoveNotificationGroup(extras.notificationGroupId, extras.maxNotificationId), tdlib.silentHandler());
    } else {
      xgramSaveTopicGroup(extras.notificationGroupId); // nothing of it is left
      String notificationTag = TdlibNotificationManager.getMessageNotificationTag(extras.accountId, extras.category);
      int notificationId = getNotificationIdForGroup(extras.notificationGroupId);
      NotificationManagerCompat manager = manager();
      hideUnknownNotification(manager, notificationTag, notificationId, false, extras);
      if (!hasVisibleNotifications(extras.category)) {
        int baseNotificationId = getBaseNotificationId(extras.category);
        hideUnknownNotification(manager, notificationTag, baseNotificationId, true, extras);
      }
    }
  }

  public void abortCancelableOperations () {
    Context context = AppContext.get();
    style.cancelPendingMediaPreviewDownloads(context, this);
  }

  public void restoreState (TdApi.UpdateActiveNotifications update) {
    this.notifications.clear();
    this.groups.values().removeIf(group -> !com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())); // XGram: TDLib only tells about its own
    for (TdlibNotificationGroup group : groups.values()) {
      notifications.addAll(group.notifications());
    }

    boolean needRebuild = false;
    for (TdApi.NotificationGroup rawGroup : update.groups) {
      if (accept(rawGroup.type)) {
        TdlibNotificationGroup group = new TdlibNotificationGroup(tdlib, rawGroup);
        if (!group.isEmpty()) {
          groups.put(rawGroup.id, group);
          notifications.addAll(group.notifications());
          needRebuild = needRebuild || (!group.isEmpty() && !group.isHidden());
        }
      }
    }
    xgramRestoreTopicGroups();
    for (TdlibNotificationGroup group : groups.values()) { // XGram: after the phone was restarted they are shown again, as TDLib's are
      needRebuild = needRebuild || (com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId()) && !group.isEmpty() && !group.isHidden());
    }
    if (!notifications.isEmpty()) {
      Collections.sort(notifications);
      tdlib.context().setHavePendingNotifications(tdlib.id(), true);
    }
    if (needRebuild) {
      if (!haveRebuilt || Settings.instance().needNotificationAppVersionUpdate(tdlib.id())) {
        haveRebuilt = true;
        rebuild();
      }
    }
    retainIcons();
  }

  private boolean haveRebuilt;

  public void updateGroup (TdApi.UpdateNotificationGroup update) {
    if (!accept(update.type) || xgramHold(update))
      return;
    if (!xgramRestoreTopicGroup(update.notificationGroupId) && update.totalCount >= 0) {
      final com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved = com.fahadali.xgram.topics.XgramTopicNotifications.saved(tdlib, update.notificationGroupId);
      update.totalCount += saved != null ? saved.totalCount : 0; // the older ones are at least counted
    }
    xgramDropHiddenNotifications(update);
    xgramCompleteTopicGroup(update);
    updateGroupImpl(update);
    xgramSaveTopicGroup(update.notificationGroupId);
  }

  // XGram: chat id to what came for it while Telegram is asked whether somebody new is a request (XgramRequests)
  private final Map<Long, List<TdApi.UpdateNotificationGroup>> xgramHeld = new HashMap<>();
  private static final long XGRAM_HOLD_MS = 3000;

  private boolean xgramHold (TdApi.UpdateNotificationGroup update) {
    final long chatId = update.chatId;
    List<TdApi.UpdateNotificationGroup> held = xgramHeld.get(chatId);
    if (held == null) {
      if (update.addedNotifications == null || update.addedNotifications.length == 0 || !com.fahadali.xgram.chats.XgramRequests.isUndecided(tdlib, chatId)) {
        return false;
      }
      final List<TdApi.UpdateNotificationGroup> updates = held = new ArrayList<>();
      xgramHeld.put(chatId, updates);
      final Runnable release = () -> {
        if (xgramHeld.remove(chatId, updates)) {
          com.fahadali.xgram.chats.XgramRequests.stopWaiting(tdlib, chatId);
          for (TdApi.UpdateNotificationGroup it : updates) {
            updateGroup(it); // dropped there if it is one
          }
          if (xgramHeld.isEmpty() && !xgramWhenNoneHeld.isEmpty()) {
            final List<Runnable> waiting = new ArrayList<>(xgramWhenNoneHeld);
            xgramWhenNoneHeld.clear();
            for (Runnable act : waiting) {
              act.run();
            }
          }
        }
      };
      tdlib.giveNetwork("somebody new writes"); // an app woken by a push has none, and Telegram is asked
      com.fahadali.xgram.chats.XgramRequests.findOut(tdlib, chatId, () -> tdlib.notifications().xgramPost(release, 0));
      tdlib.notifications().xgramPost(release, XGRAM_HOLD_MS); // no answer: it is shown
    }
    held.add(update);
    return true;
  }

  private final List<Runnable> xgramWhenNoneHeld = new ArrayList<>();

  /** XGram: now, or when what is held back is shown: a push isn't done before, or the phone sleeps over it. */
  void xgramWhenNoneHeld (Runnable act) {
    if (xgramHeld.isEmpty()) {
      act.run();
    } else {
      xgramWhenNoneHeld.add(act);
    }
  }

  /** XGram: a message was edited while its notification is held back. */
  private void xgramEditHeld (TdApi.UpdateNotification update) {
    for (List<TdApi.UpdateNotificationGroup> updates : xgramHeld.values()) {
      for (TdApi.UpdateNotificationGroup it : updates) {
        for (int i = 0; it.notificationGroupId == update.notificationGroupId && it.addedNotifications != null && i < it.addedNotifications.length; i++) {
          if (it.addedNotifications[i].id == update.notification.id) {
            it.addedNotifications[i] = update.notification;
          }
        }
      }
    }
  }

  private void updateGroupImpl (TdApi.UpdateNotificationGroup update) {
    boolean isSilent = update.notificationSoundId == 0;
    if (!isSilent && update.notificationSettingsChatId != 0 && ChatId.isUserChat(update.notificationSettingsChatId) && tdlib.settings().needMuteNonContacts()) {
      TdApi.User user = tdlib.chatUser(update.notificationSettingsChatId);
      if (user != null && !user.isContact) {
        TDLib.Tag.notifications("Making notification from chatId=%d silent, because of user preferences for %d", update.chatId, update.notificationSettingsChatId);
        isSilent = true;
      }
    }
    TdlibNotificationGroup group = findNotificationGroup(update.notificationGroupId);
    if (group != null) {
      List<TdlibNotification> addedNotifications, removedNotifications;
      if (update.addedNotifications != null && update.addedNotifications.length > 0) {
        addedNotifications = new ArrayList<>(update.addedNotifications.length);
      } else {
        addedNotifications = null;
      }
      if (update.removedNotificationIds != null && update.removedNotificationIds.length > 0) {
        removedNotifications = new ArrayList<>(update.removedNotificationIds.length);
      } else {
        removedNotifications = null;
      }

      int oldTotalCount = group.getTotalCount();

      int visualChangeCount = group.updateGroup(update, addedNotifications, removedNotifications);

      if (removedNotifications != null && !removedNotifications.isEmpty()) {
        notifications.removeAll(removedNotifications);
      }

      if (addedNotifications != null && !addedNotifications.isEmpty()) {
        notifications.addAll(addedNotifications);
        Collections.sort(notifications);
      }

      if (visualChangeCount == 0) // Nothing visually changed
        return;

      if (group.isEmpty() || tdlib.isUnauthorized()) {
        groups.remove(group.getId());
        // Log.i("Finally hiding notification group %d", group.getId());
        hideNotificationGroup(group);
        return;
      }

      if (oldTotalCount == update.totalCount && isSilent) {
        boolean hasVisualChange = false;
        if (addedNotifications != null) {
          for (TdlibNotification notification : addedNotifications) {
            if (!notification.isHidden()) {
              hasVisualChange = true;
            }
          }
        }
        if (!hasVisualChange && removedNotifications != null) {
          for (TdlibNotification notification : removedNotifications) {
            if (!notification.isHidden()) {
              hasVisualChange = true;
            }
          }
        }
        if (!hasVisualChange) {
          // nothing changed visually, ignoring update
          return;
        }
      }
      if (!allowNotificationPreview() && isSilent) {
        // nothing changed visually, ignoring update
        return;
      }
    } else {
      if (update.removedNotificationIds != null && update.removedNotificationIds.length > 0) {
        for (int notificationId : update.removedNotificationIds) {
          int i = indexOfNotification(notificationId);
          if (i != -1) {
            notifications.remove(i);
          }
        }
      }
      if (update.addedNotifications == null || update.addedNotifications.length == 0 || tdlib.isUnauthorized())
        return;
      group = new TdlibNotificationGroup(tdlib, update);
      if (group.isEmpty())
        return;
      groups.put(update.notificationGroupId, group);
      notifications.addAll(group.notifications());
      Collections.sort(notifications);
    }
    boolean needNotification = !isSilent &&
      !com.fahadali.xgram.alerts.XgramQuietHours.silences(tdlib, update.chatId, update.notificationSettingsChatId) && // XGram
      context.allowNotificationSound(update.chatId);
    onGroupChanged(group, needNotification, update.notificationSettingsChatId, null);
  }

  public void editNotification (TdApi.UpdateNotification update) {
    xgramEditHeld(update);
    TdlibNotificationGroup group = findNotificationGroup(update.notificationGroupId);
    if (group != null) {
      TdlibNotification editedNotification = group.updateNotification(update.notification);
      if (editedNotification != null) {
        int i = indexOfNotification(update.notification.id);
        if (i == -1)
          throw new IllegalStateException("Notification not found in the global list");
        notifications.set(i, editedNotification);
        onGroupChanged(group, false, 0, editedNotification);
      }
    }
  }

  private void onGroupChanged (TdlibNotificationGroup group, boolean needNotification, long notificationSettingsChatId, @Nullable TdlibNotification edited) {
    if (!needNotification && group.isHidden()) {
      if (edited != null) {
        edited.markAsEdited(true);
        if (edited.isHidden())
          return;
      } else {
        return;
      }
    } else if (edited != null) {
      edited.markAsEdited(false);
    }
    group.markAsVisible();
    displayNotificationGroup(group, needNotification, notificationSettingsChatId);
  }

  public void onNotificationChannelGroupReset (long accountUserId) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      if (context.resetChannelCache(accountUserId)) {
        rebuild();
      }
    }
  }

  // Getters

  public NotificationManagerCompat manager () {
    return NotificationManagerCompat.from(UI.getContext());
  }

  public Tdlib tdlib () {
    return tdlib;
  }

  public String tag (int category) {
    return TdlibNotificationManager.getMessageNotificationTag(tdlib.accountId(), category);
  }

  public int getBaseNotificationId (int category) {
    return baseNotificationId + category;
  }

  public int getNotificationIdForGroup (int groupId) {
    int offset = TdlibNotificationGroup.MAX_CATEGORY + 1 + groupId;
    int available = Integer.MAX_VALUE - baseNotificationId;
    if (offset >= available) {
      return 1 + offset;
    } else {
      return baseNotificationId + offset;
    }
  }

  public boolean isEmpty () {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      long accountUserId = tdlib.myUserId(true);
      // Only channels made already: this makes none, e.g. when the data of an account that logs
      // out is dropped and its channels are deleted
      TdlibNotificationChannelGroup channelGroup = context.getExistingChannelCache();
      if (accountUserId != 0 && channelGroup != null) {
        try {
          for (TdlibNotificationGroup group : this) {
            if (channelGroup.getChannel(group, false) != null)
              return false;
          }
          return true;
        } catch (TdlibNotificationChannelGroup.ChannelCreationFailureException e) {
          TDLib.Tag.notifications("Unable to create some notification channels for userId %d:\n%s",
            accountUserId,
            Log.toString(e)
          );
          tdlib.settings().trackNotificationChannelProblem(e, 0);
        }
      }
    }
    return !iterator().hasNext();
  }

  // Grouped notification

  @Nullable
  public TdlibNotificationGroup findGroup (int groupId) {
    TdlibNotificationGroup group = groups.get(groupId);
    return group != null && !group.isEmpty() && !group.isHidden() ? group : null;
  }

  @RequiresApi(Build.VERSION_CODES.O)
  public String findCommonChannelId (int category) throws TdlibNotificationChannelGroup.ChannelCreationFailureException {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      TdlibNotificationChannelGroup channelGroup = context.getChannelCache();
      android.app.NotificationChannel channel = null;
      List<TdlibNotification> notifications = lastNotifications(category, true);
      if (notifications != null && !notifications.isEmpty()) {
        for (int i = notifications.size() - 1; i >= 0; i--) {
          channel = (android.app.NotificationChannel) channelGroup.getChannel(notifications.get(i).group(), false);
          if (channel != null)
            break;
        }
      }
      if (channel == null) {
        notifications = lastNotifications(category, false);
        if (notifications != null && !notifications.isEmpty()) {
          for (int i = notifications.size() - 1; i >= 0; i--) {
            channel = (android.app.NotificationChannel) channelGroup.getChannel(notifications.get(i).group(), false);
            if (channel != null)
              break;
          }
          if (channel == null) {
            channel = (android.app.NotificationChannel) channelGroup.getChannel(notifications.get(notifications.size() - 1).group(), true);
          }
        }
      }
      return channel != null ? channel.getId() : null;
    }
    return null;
  }

  public List<TdlibNotification> lastNotifications (int category, boolean onlyVisible) {
    ArrayList<TdlibNotification> notifications = null;
    if (onlyVisible) {
      for (TdlibNotificationGroup group : this) {
        if (group.matchesCategory(category)) {
          if (notifications == null)
            notifications = new ArrayList<>(groups.size());
          notifications.add(group.lastNotification());
        }
      }
    } else if (!groups.isEmpty()) {
      notifications = new ArrayList<>(groups.size());
      for (TdlibNotificationGroup group : groups.values()) {
        if (group.matchesCategory(category)) {
          notifications.add(group.lastNotification());
        }
      }
    }
    if (notifications != null) {
      Collections.sort(notifications);
      notifications.trimToSize();
    }
    return notifications;
  }

  public boolean allowNotificationPreview () {
    return !Passcode.instance().isLocked() || Passcode.instance().displayNotifications();
  }

  public int getTotalCount (int category) {
    int totalCount = 0;
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.matchesCategory(category))
        totalCount += group.getTotalCount();
    }
    return totalCount;
  }

  public boolean hasVisibleNotifications (int category) {
    for (TdlibNotificationGroup group : this) {
      if (group.matchesCategory(category))
        return true;
    }
    return false;
  }

  public List<TdlibNotification> getVisibleNotifications (int category) {
    List<TdlibNotification> notifications = new ArrayList<>(this.notifications.size());
    for (TdlibNotification notification : this.notifications) {
      TdlibNotificationGroup group = notification.group();
      if (group.matchesCategory(category) && !group.isHidden() && !notification.isHidden()) {
        notifications.add(notification);
      }
    }
    return notifications;
  }

  public int calculateMessageCount (int category) {
    int totalCount = 0;
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.matchesCategory(category))
        totalCount += group.visualSize();
    }
    return totalCount;
  }

  public int calculateChatsCount (int category) {
    Set<Long> chatIds = new HashSet<>(groups.size());
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.matchesCategory(category))
        chatIds.add(group.getChatId());
    }
    return chatIds.size();
  }

  @NonNull
  @Override
  public Iterator<TdlibNotificationGroup> iterator () {
    return new FilteredIterator<>(groups.values(), item -> !item.isEmpty() && !item.isHidden());
  }

  public void onHideAll (int category) {
    for (TdlibNotificationGroup group : this) {
      if (group.matchesCategory(category))
        group.markAsHidden(TdlibNotificationGroup.HIDE_REASON_GLOBAL);
    }
    retainIcons();
  }

  public void onHide (TdlibNotificationExtras extras) {
    xgramRestoreTopicGroup(extras.notificationGroupId);
    TdlibNotificationGroup group = groups.get(extras.notificationGroupId);
    if (group != null) {
      group.markAsHidden(TdlibNotificationGroup.HIDE_REASON_DEFAULT);
    } else {
      tdlib.settings().setNotificationGroupData(extras.notificationGroupId, extras.maxNotificationId, 0);
    }
    retainIcons();
  }

  public void onDropNotificationData (boolean hideAll) {
    boolean update = false;
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.dropNotificationData()) {
        update = true;
      }
    }
    if (hideAll) {
      for (TdlibNotificationGroup group : this) {
        group.markAsHidden(TdlibNotificationGroup.HIDE_REASON_DATA_DROP);
        hideNotificationGroup(group);
      }
      groups.clear();
      notifications.clear();
      for (com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved : com.fahadali.xgram.topics.XgramTopicNotifications.savedOf(tdlib, 0)) {
        com.fahadali.xgram.topics.XgramTopicNotifications.save(tdlib, saved.groupId, null);
      }
    }
    tdlib.settings().deleteHiddenNotificationIds();
    if (!hideAll && update) {
      rebuild();
    }
    retainIcons();
  }

  public long findSingleChatId () {
    if (!groups.isEmpty()) {
      long singleChatId = 0;
      for (TdlibNotificationGroup group : groups.values()) {
        long chatId = group.getChatId();
        if (singleChatId == 0)
          singleChatId = chatId;
        else if (singleChatId != chatId)
          return 0;
      }
      return singleChatId;
    }
    return 0;
  }

  public long findSingleMessageId (long chatId) {
    TdlibNotificationGroup oldestGroup = null;
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.getChatId() == chatId) {
        if (oldestGroup == null || oldestGroup.firstNotificationId() > group.firstNotificationId()) {
          oldestGroup = group;
        }
      }
    }
    return oldestGroup != null ? oldestGroup.findTargetMessageId() : 0;
  }

  public boolean needPreview (@NonNull TdlibNotificationGroup group) {
    return context.isShowPreviewEnabled(group.getChatId(), group.isMention());
  }

  public boolean needContentPreview (@NonNull TdlibNotificationGroup group) {
    return context.needContentPreview(group.getChatId(), group.isMention());
  }

  public boolean needContentPreview (@NonNull TdlibNotificationGroup group, @Nullable TdlibNotification notification) {
    return notification != null && needContentPreview(group) && notification.needContentPreview();
  }

  // Impl

  private void displayNotificationGroup (@NonNull TdlibNotificationGroup group, boolean needNotification, long notificationSettingsChatId) {
    Context context = AppContext.get();
    int badgeCount = tdlib.getUnreadBadgeCount();
    boolean allowPreview = allowNotificationPreview();
    TdlibNotificationSettings settings = needNotification && !group.isHidden() ? new TdlibNotificationSettings(tdlib, notificationSettingsChatId, group) : null;
    style.displayNotificationGroup(context, this, badgeCount, allowPreview, group, settings);
    tdlib.context().setHavePendingNotifications(tdlib.id(), true);
    retainIcons();
  }

  private void hideNotificationGroup (@NonNull TdlibNotificationGroup group) {
    Context context = AppContext.get();
    int badgeCount = tdlib.getUnreadBadgeCount();
    boolean allowPreview = allowNotificationPreview();
    style.hideNotificationGroup(context, this, badgeCount, allowPreview, group);
    tdlib.context().setHavePendingNotifications(tdlib.id(), !isEmpty());
    retainIcons();
  }

  private void rebuild (@Nullable TdApi.NotificationSettingsScope scope, long specificChatId, int specificGroupId) {
    final boolean haveNotifications = !isEmpty();
    if (haveNotifications) {
      Context context = AppContext.get();
      int badgeCount = tdlib.getUnreadBadgeCount();
      boolean allowPreview = allowNotificationPreview();
      style.rebuildNotificationsSilently(context, this, badgeCount, allowPreview, scope, specificChatId, specificGroupId);
    }
    tdlib.context().setHavePendingNotifications(tdlib.id(), haveNotifications);
    retainIcons();
  }

  public void rebuild () {
    rebuild(null, 0, 0);
  }

  public void rebuild (TdApi.NotificationSettingsScope scope) {
    rebuild(scope, 0, 0);
  }

  public void rebuildChat (long specificChatId) {
    rebuild(null, specificChatId, 0);
  }

  public void rebuildGroup (int groupId) {
    rebuild(null, 0, groupId);
  }

  /**
   * XGram: messages hidden by filters or from shadow-banned people don't notify, and neither do messages in a muted
   * forum topic (TDLib only looks at the chat's mute state). For a topic turned on inside a muted forum TDLib never
   * creates a notification: XgramTopicNotifications does.
   */
  private void xgramDropHiddenNotifications (TdApi.UpdateNotificationGroup update) {
    if (update.addedNotifications == null || update.addedNotifications.length == 0) {
      return;
    }
    List<TdApi.Notification> kept = null;
    for (int i = 0; i < update.addedNotifications.length; i++) {
      TdApi.Notification notification = update.addedNotifications[i];
      boolean hidden = com.fahadali.xgram.chats.XgramHiddenChats.isHidden(tdlib, update.chatId) || com.fahadali.xgram.chats.XgramRequests.isRequest(tdlib, update.chatId); // XGram: hidden chats and requests stay quiet
      if (hidden) {
        // nothing more to check
      } else if (notification.type instanceof TdApi.NotificationTypeNewMessage) {
        TdApi.Message message = ((TdApi.NotificationTypeNewMessage) notification.type).message;
        hidden = com.fahadali.xgram.chats.XgramFilters.isHidden(tdlib, message) ||
          com.fahadali.xgram.topics.XgramTopicMute.isMutedMessage(tdlib, message) ||
          com.fahadali.xgram.later.XgramLater.shouldDropNotification(tdlib, message); // XGram: a snoozed chat stays quiet
      } else if (notification.type instanceof TdApi.NotificationTypeNewPushMessage) {
        // XGram Later: built from a push while XGram wasn't running: a snoozed chat stays quiet there too
        hidden = com.fahadali.xgram.later.XgramLater.shouldDropPush(tdlib, update.chatId, (TdApi.NotificationTypeNewPushMessage) notification.type, update.type instanceof TdApi.NotificationGroupTypeMentions);
      }
      if (hidden) {
        if (kept == null) {
          kept = new ArrayList<>();
          for (int j = 0; j < i; j++) {
            kept.add(update.addedNotifications[j]);
          }
        }
        tdlib.client().send(new TdApi.RemoveNotification(update.notificationGroupId, notification.id), tdlib.silentHandler());
      } else if (kept != null) {
        kept.add(notification);
      }
    }
    if (kept != null) {
      if (update.totalCount > 0) { // else the older ones would ring again for a message that isn't shown
        update.totalCount = Math.max(kept.size(), update.totalCount - (update.addedNotifications.length - kept.size()));
      }
      if (kept.isEmpty()) {
        update.notificationSoundId = 0;
      }
      update.addedNotifications = kept.toArray(new TdApi.Notification[0]);
    }
  }

  public void xgramRemoveChatNotifications (long chatId) {
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.getChatId() == chatId) {
        // RemoveNotificationGroup only dismisses on this device, nothing is marked as read.
        if (com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())) {
          continue;
        }
        tdlib.client().send(new TdApi.RemoveNotificationGroup(group.getId(), group.maxNotificationId()), tdlib.silentHandler());
      }
    }
    xgramRemoveOwnNotifications(chatId, Long.MAX_VALUE);
  }

  public void xgramRemoveTopicNotifications (long chatId, TdApi.MessageTopic topicId, long readUpToMessageId, boolean onlyOwn) {
    for (TdlibNotificationGroup group : groups.values()) {
      if (onlyOwn || group.getChatId() != chatId || com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())) {
        continue;
      }
      for (TdlibNotification notification : group.notifications()) {
        TdApi.Message message = notification.findMessage();
        if (message != null && message.id <= readUpToMessageId && message.topicId != null && tgx.td.Td.equalsTo(message.topicId, topicId)) {
          tdlib.client().send(new TdApi.RemoveNotification(group.getId(), notification.getId()), tdlib.silentHandler());
        }
      }
    }
    if (topicId instanceof TdApi.MessageTopicForum) {
      xgramTakeOwn(com.fahadali.xgram.topics.XgramTopicNotifications.groupId(chatId, ((TdApi.MessageTopicForum) topicId).forumTopicId), id -> id <= readUpToMessageId, true);
    }
  }

  // XGram: what TDLib does for its own groups, for those of a topic turned on in a muted group (XgramTopicNotifications)

  public void xgramRemoveOwnNotifications (long chatId, long readUpToMessageId) {
    for (com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved : com.fahadali.xgram.topics.XgramTopicNotifications.savedOf(tdlib, chatId)) {
      xgramTakeOwn(saved.groupId, id -> id <= readUpToMessageId, true);
    }
  }

  /** Takes away the notifications of these messages; {@code andOlder}: and all before them that are only counted. */
  private void xgramTakeOwn (int groupId, java.util.function.LongPredicate isGone, boolean andOlder) {
    xgramTakeOwn(groupId, isGone, andOlder, 3);
  }

  private void xgramTakeOwn (int groupId, java.util.function.LongPredicate isGone, boolean andOlder, int attempts) {
    final com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved = com.fahadali.xgram.topics.XgramTopicNotifications.saved(tdlib, groupId);
    if (saved == null) {
      return;
    }
    int gone = 0;
    for (long messageId : saved.messageIds) {
      if (isGone.test(messageId)) {
        gone++;
      }
    }
    if (gone == 0) {
      return;
    }
    if (gone == saved.messageIds.length && !groups.containsKey(groupId)) {
      xgramCancelLeftover(saved);
      return;
    }
    if (!xgramRestoreTopicGroup(groupId)) {
      if (attempts > 1) {
        context.xgramPost(() -> xgramTakeOwn(groupId, isGone, andOlder, attempts - 1), 3000);
      }
      return;
    }
    final TdlibNotificationGroup group = findNotificationGroup(groupId);
    if (group != null) {
      final me.vkryl.core.collection.IntList ids = new me.vkryl.core.collection.IntList(gone);
      for (TdlibNotification notification : group.notifications()) {
        if (isGone.test(notification.findMessageId())) {
          ids.append(notification.getId());
        }
      }
      com.fahadali.xgram.topics.XgramTopicNotifications.remove(tdlib, group, ids.get(), andOlder);
    }
  }

  /** How many the group has now; the oldest go when there are too many. What {@code totalCount} says before this: XgramTopicNotifications. */
  private void xgramCompleteTopicGroup (TdApi.UpdateNotificationGroup update) {
    if (!com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(update.notificationGroupId)) {
      return;
    }
    final boolean andOlder = update.totalCount < 0;
    final TdlibNotificationGroup group = findNotificationGroup(update.notificationGroupId);
    final int added = update.addedNotifications != null ? update.addedNotifications.length : 0;
    final int more = Math.max(0, update.totalCount) + added; // new ones that are only counted too
    if (group == null) {
      update.totalCount = more;
      return;
    }
    final Set<Integer> removed = new HashSet<>();
    for (int id : update.removedNotificationIds) {
      removed.add(id);
    }
    final List<Integer> left = new ArrayList<>(group.notifications().size());
    for (TdlibNotification notification : group.notifications()) {
      if (!removed.contains(notification.getId())) {
        left.add(notification.getId());
      }
    }
    final int gone = group.notifications().size() - left.size();
    update.totalCount = (left.isEmpty() ? 0 : andOlder ? left.size() : Math.max(left.size(), group.getTotalCount() - gone)) + more;
    final int tooMany = Math.min(left.size(), left.size() + added - com.fahadali.xgram.topics.XgramTopicNotifications.GROUP_SIZE);
    if (tooMany > 0) {
      removed.addAll(left.subList(0, tooMany)); // in the order they came
      final int[] ids = new int[removed.size()];
      int i = 0;
      for (int id : removed) {
        ids[i++] = id;
      }
      update.removedNotificationIds = ids;
    }
  }

  /** Still shown from before the app was closed: the group is here again, with its messages. False: TDLib is busy, the next time. */
  private boolean xgramRestoreTopicGroup (int groupId) {
    if (!com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(groupId) || groups.containsKey(groupId) || tdlib.isUnauthorized()) {
      return true;
    }
    final com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved = com.fahadali.xgram.topics.XgramTopicNotifications.saved(tdlib, groupId);
    if (saved == null) {
      return true;
    }
    final boolean showPreview = context.isShowPreviewEnabled(saved.chatId, false);
    final java.util.concurrent.atomic.AtomicReferenceArray<TdApi.Message> messages = new java.util.concurrent.atomic.AtomicReferenceArray<>(saved.ids.length);
    final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(saved.ids.length);
    tdlib.awaitInitialization(() -> {
      for (int i = 0; i < saved.messageIds.length; i++) { // all at once: each answer waits for what TDLib tells before it
        final int index = i;
        tdlib.send(new TdApi.GetMessageLocally(saved.chatId, saved.messageIds[i]), (message, error) -> {
          messages.set(index, message);
          latch.countDown();
        });
      }
    });
    try {
      if (!latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS)) {
        return false;
      }
    } catch (InterruptedException e) {
      return false;
    }
    if (tdlib.isUnauthorized()) {
      return true;
    }
    final List<TdApi.Notification> found = new ArrayList<>(saved.ids.length);
    for (int i = 0; i < saved.ids.length; i++) {
      final TdApi.Message message = messages.get(i);
      if (message != null) {
        found.add(new TdApi.Notification(saved.ids[i], message.date, false, new TdApi.NotificationTypeNewMessage(message, showPreview)));
      }
    }
    if (found.isEmpty()) {
      xgramCancelLeftover(saved);
      return true;
    }
    final TdlibNotificationGroup group = new TdlibNotificationGroup(tdlib, new TdApi.UpdateNotificationGroup(groupId, new TdApi.NotificationGroupTypeMessages(), saved.chatId, saved.chatId, 0,
      Math.max(found.size(), saved.totalCount - (saved.ids.length - found.size())), found.toArray(new TdApi.Notification[0]), new int[0]));
    groups.put(groupId, group);
    notifications.addAll(group.notifications());
    Collections.sort(notifications);
    xgramSaveTopicGroup(groupId);
    return true;
  }

  private void xgramRestoreTopicGroups () {
    for (com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved : com.fahadali.xgram.topics.XgramTopicNotifications.savedOf(tdlib, 0)) {
      if (!xgramRestoreTopicGroup(saved.groupId)) {
        return;
      }
    }
  }

  private void xgramSaveTopicGroup (int groupId) {
    if (com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(groupId)) {
      com.fahadali.xgram.topics.XgramTopicNotifications.save(tdlib, groupId, findNotificationGroup(groupId));
    }
  }

  /** Still shown from before the app was closed, and all of it was read, deleted or muted since. */
  private void xgramCancelLeftover (com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved) {
    com.fahadali.xgram.topics.XgramTopicNotifications.save(tdlib, saved.groupId, null);
    tdlib.settings().setNotificationGroupData(saved.groupId, 0, 0);
    final TdlibNotificationGroup group = new TdlibNotificationGroup(tdlib, new TdApi.UpdateNotificationGroup(saved.groupId, new TdApi.NotificationGroupTypeMessages(), saved.chatId, saved.chatId, 0, 0, null, null));
    final int category = group.getCategory();
    final NotificationManagerCompat manager = manager();
    manager.cancel(tag(category), getNotificationIdForGroup(saved.groupId));
    if (!hasVisibleNotifications(category)) {
      manager.cancel(tag(category), getBaseNotificationId(category));
    }
  }

  public void xgramOnTopicMessagesDeleted (long chatId, long[] messageIds) {
    for (com.fahadali.xgram.topics.XgramTopicNotifications.Saved saved : com.fahadali.xgram.topics.XgramTopicNotifications.savedOf(tdlib, chatId)) {
      xgramTakeOwn(saved.groupId, id -> java.util.Arrays.binarySearch(messageIds, id) >= 0, false); // sorted by Tdlib
    }
  }

  public void xgramOnTopicMessageChanged (long chatId, long messageId, TdApi.MessageContent content) {
    for (TdlibNotificationGroup group : groups.values()) {
      if (group.getChatId() == chatId && com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())) {
        for (TdlibNotification notification : group.notifications()) {
          final TdApi.Message message = notification.findMessage();
          if (message != null && message.id == messageId) {
            // Only another text is worth it: votes on a poll or a link's preview come this way too
            final TdApi.FormattedText before = com.fahadali.xgram.history.XgramMedia.formattedTextOf(message.content), now = com.fahadali.xgram.history.XgramMedia.formattedTextOf(content);
            final boolean isEdited = !(before != null ? before.text : "").equals(now != null ? now.text : "");
            message.content = content;
            if (isEdited) {
              editNotification(new TdApi.UpdateNotification(group.getId(), new TdApi.Notification(
                notification.getId(), notification.getDate(), notification.isVisuallySilent(), new TdApi.NotificationTypeNewMessage(message, true)
              )));
            }
            return;
          }
        }
      }
    }
  }

  private void retainIcons () {
    // Muted groups keep their icons while mentions or pinned messages can still come there
    if (!Config.REUSE_NOTIFICATION_ICONS) {
      return;
    }
    final Set<Long> chatIds = new HashSet<>();
    for (TdlibNotificationGroup group : this) {
      final long chatId = group.getChatId();
      if (canNotify(chatId) || com.fahadali.xgram.topics.XgramTopicNotifications.isOwn(group.getId())) {
        chatIds.add(chatId);
      }
    }
    tdlib.context().notificationIcons().retainChats(tdlib.id(), chatIds);
  }

  private boolean canNotify (long chatId) {
    return tdlib.chatNotificationsEnabled(chatId) || (tdlib.isMultiChat(chatId) && !(
      context.areMentionsDisabled(chatId) && context.arePinnedMessagesDisabled(chatId)
    ));
  }

  public void onChatOpened (long chatId) {
    if (ChatId.isSecret(chatId)) {
      for (TdlibNotificationGroup group : groups.values()) {
        if (group.getChatId() == chatId) {
          for (TdlibNotification notification : group.notifications()) {
            if (notification.isNewSecretChat()) {
              tdlib.client().send(new TdApi.RemoveNotification(group.getId(), notification.getId()), tdlib.silentHandler());
            }
          }
          break;
        }
      }
    }
  }
}
