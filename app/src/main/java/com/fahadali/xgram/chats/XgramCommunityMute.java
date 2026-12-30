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

import androidx.annotation.Nullable;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.StringList;

import org.drinkless.tdlib.TdApi;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import me.vkryl.core.collection.IntList;
import me.vkryl.leveldb.LevelDB;

/**
 * One mute for a whole community. Telegram keeps it with the account: a chat without a choice of its own does what its
 * community says, and only then what all groups or channels do. So it also covers chats that are added later, and TDLib
 * already goes by it for notifications and unread counts; this is XGram's side of it ({@link #defaults}).
 */
public final class XgramCommunityMute {
  private XgramCommunityMute () { }

  /** Per account and community: {@link State#until}, so the bell is right before TDLib has told about the community. */
  public static final String PREFIX = "xgram_cmute_";
  /**
   * Per account and community, "id:until,…": the chats that had a choice of their own and were muted with the rest, and
   * how they were: 0 when turned on, or the time their own mute ends. Id 0 is the community itself, when it was turned on.
   */
  public static final String BEFORE_PREFIX = "xgram_cmutebefore_";

  private static final int FOLLOWS = -1, ON = 0, FOREVER = Integer.MAX_VALUE;
  /** How long an answer from before a change may still come in. */
  private static final int CHANGE_SECONDS = 30;

  private static final class State {
    /** {@link #FOLLOWS}: nothing of its own, {@link #ON}, {@link #FOREVER}, or the time (unix seconds) it's muted until. */
    final int until;
    /** All of it, null until TDLib has told. */
    @Nullable final TdApi.ChatNotificationSettings settings;

    State (int until, @Nullable TdApi.ChatNotificationSettings settings) {
      this.until = until;
      this.settings = settings;
    }

    /** Seconds left, 0 when it is on, {@link #FOLLOWS} when it says nothing or its time is over. */
    int muteFor () {
      if (until == FOREVER) {
        return TdlibUi.MUTE_FOREVER;
      }
      return until <= ON ? until : isOver() ? FOLLOWS : until - now();
    }

    boolean isOver () {
      return until > ON && until != FOREVER && now() >= until;
    }
  }

  /** What was sent to Telegram last. */
  private static final class Change {
    final int until, time = now();
    int retries = 2;

    Change (int until) {
      this.until = until;
    }

    boolean isRecent () {
      return now() - time <= CHANGE_SECONDS;
    }

    boolean isIt (int until) {
      return Integer.signum(until) == Integer.signum(this.until) && Math.abs((long) until - this.until) <= 60;
    }
  }

  private static final class Account {
    final Map<Long, State> states = new ConcurrentHashMap<>();
    final Set<Long> asked = ConcurrentHashMap.newKeySet();
    final Map<Long, Change> changes = new ConcurrentHashMap<>();
  }

  private static final Map<Integer, Account> accounts = new ConcurrentHashMap<>();

  private static int now () {
    return (int) (System.currentTimeMillis() / 1000L);
  }

  private static Account account (Tdlib tdlib) {
    Account account = accounts.get(tdlib.id());
    if (account == null) {
      account = new Account();
      final String prefix = PREFIX + tdlib.id() + "_";
      for (LevelDB.Entry entry : Settings.instance().pmc().find(prefix)) {
        try {
          account.states.put(Long.parseLong(entry.key().substring(prefix.length())), new State(entry.asInt(), null));
        } catch (Throwable ignored) { }
      }
      final Account existing = accounts.putIfAbsent(tdlib.id(), account);
      if (existing != null) {
        account = existing;
      }
    }
    return account;
  }

  /** The account in this slot logged out (its stored keys are removed by XgramAccountData). */
  static void forgetAccount (int accountId) {
    accounts.remove(accountId);
  }

  /** TDLib thread: the client restarts, its communities come again. */
  static void onChatsReset (Tdlib tdlib) {
    final Account account = account(tdlib);
    account.asked.clear();
    account.changes.clear();
    for (Map.Entry<Long, State> entry : account.states.entrySet()) {
      entry.setValue(new State(entry.getValue().until, null));
    }
  }

  /** What a chat without a choice of its own does: what its community says where that says something, else what its kind of chat does. Any thread. */
  public static TdApi.ScopeNotificationSettings defaults (Tdlib tdlib, long chatId, @Nullable TdApi.ScopeNotificationSettings scope) {
    final long communityId = scope != null ? XgramCommunities.communityOf(tdlib, chatId) : 0;
    if (communityId == 0) {
      return scope;
    }
    final Account account = account(tdlib);
    if (account.asked.add(communityId)) {
      reload(tdlib, communityId);
    }
    final State state = account.states.get(communityId);
    if (state == null) {
      return scope;
    }
    if (state.isOver()) { // the timer doesn't run while the phone sleeps
      end(tdlib, communityId, state.settings);
    }
    final int muteFor = state.muteFor();
    final TdApi.ChatNotificationSettings own = state.settings;
    if (muteFor == FOLLOWS && (own == null || (own.useDefaultShowPreview && own.useDefaultDisablePinnedMessageNotifications && own.useDefaultDisableMentionNotifications))) {
      return scope;
    }
    return new TdApi.ScopeNotificationSettings(
      muteFor != FOLLOWS ? muteFor : scope.muteFor,
      scope.soundId,
      own != null && !own.useDefaultShowPreview ? own.showPreview : scope.showPreview,
      scope.useDefaultMuteStories, scope.muteStories, scope.storySoundId, scope.showStoryPoster,
      own != null && !own.useDefaultDisablePinnedMessageNotifications ? own.disablePinnedMessageNotifications : scope.disablePinnedMessageNotifications,
      own != null && !own.useDefaultDisableMentionNotifications ? own.disableMentionNotifications : scope.disableMentionNotifications
    );
  }

  private static int muteFor (Tdlib tdlib, long communityId) {
    final State state = communityId != 0 ? account(tdlib).states.get(communityId) : null;
    return state != null ? state.muteFor() : FOLLOWS;
  }

  public static boolean isMuted (Tdlib tdlib, long communityId) {
    return muteFor(tdlib, communityId) > 0;
  }

  /** Whether it's the chat's community that says if it notifies you, for a chat without a choice of its own. */
  public static boolean decides (Tdlib tdlib, long chatId) {
    return muteFor(tdlib, XgramCommunities.communityOf(tdlib, chatId)) != FOLLOWS;
  }

  /** Muted with its community. */
  public static boolean mutes (Tdlib tdlib, TdApi.Chat chat) {
    return chat.notificationSettings.useDefaultMuteFor && isMuted(tdlib, XgramCommunities.communityOf(tdlib, chat.id));
  }

  /** Nothing of it notifies you: muted as a whole, or chat by chat. */
  static boolean isSilent (Tdlib tdlib, long communityId) {
    return isMuted(tdlib, communityId) || XgramCommunityActions.allMuted(tdlib, XgramCommunityActions.chats(tdlib, communityId));
  }

  /** "Enabled", "Disabled" or how long it's still muted. */
  static String value (Tdlib tdlib, long communityId) {
    final int muteFor = muteFor(tdlib, communityId);
    return TdlibUi.getValueForSettings(muteFor > 0 ? muteFor : isSilent(tdlib, communityId) ? TdlibUi.MUTE_FOREVER : 0);
  }

  // Changes, from here, another device, or a mute that is over

  private static void reload (Tdlib tdlib, long communityId) {
    tdlib.send(new TdApi.GetCommunityFullInfo(communityId), (full, error) -> {
      if (full != null) {
        tdlib.cache().xgramOnCommunityFullLoaded(communityId, full);
      }
    });
  }

  private static int untilOf (TdApi.ChatNotificationSettings settings) {
    return settings.useDefaultMuteFor ? FOLLOWS : settings.muteFor <= 0 ? ON : TD.isMutedForever(settings.muteFor) ? FOREVER : now() + settings.muteFor;
  }

  /** TDLib thread, on every full info of a community. */
  public static void onFull (Tdlib tdlib, long communityId, @Nullable TdApi.CommunityFullInfo full) {
    final TdApi.ChatNotificationSettings settings = full != null ? full.notificationSettings : null;
    if (settings == null) {
      return;
    }
    final Account account = account(tdlib);
    final State old = account.states.get(communityId);
    final int was = old != null ? old.until : FOLLOWS, now = now(), until = untilOf(settings);
    account.asked.add(communityId);
    Change change = account.changes.get(communityId);
    if (change != null && !change.isRecent()) {
      account.changes.remove(communityId, change);
      change = null;
    }
    if (change != null && !change.isIt(until)) {
      if (change.retries-- > 0) {
        send(tdlib, communityId, settings, change, false, null); // an answer from before the change, which TDLib goes by now: once more
        return;
      }
      account.changes.remove(communityId, change);
      change = null;
    }
    if (change == null && until == ON && was > ON && was != FOREVER && now >= was - 5) {
      end(tdlib, communityId, settings);
      return; // and again with how it was before the mute
    }
    account.states.put(communityId, new State(until, settings));
    if (until != was) {
      final String key = PREFIX + tdlib.id() + "_" + communityId;
      if (until == FOLLOWS) {
        Settings.instance().remove(key);
      } else {
        Settings.instance().putInt(key, until);
      }
    }
    if (until > ON && until != FOREVER) {
      // TDLib doesn't tell when the time is over
      tdlib.ui().postDelayed(() -> {
        final State state = account.states.get(communityId);
        if (state != null && state.isOver()) {
          end(tdlib, communityId, state.settings);
        }
      }, (until - now + 1) * 1000L);
    }
    if (Integer.signum(until) != Integer.signum(was)) { // -1, 0 or 1: nothing of its own, on, muted
      for (long chatId : XgramCommunities.chatsOf(tdlib, communityId)) {
        changed(tdlib, chatId);
      }
    }
    if (until <= ON) {
      final Map<Long, Integer> before = before(tdlib, communityId);
      if (!before.isEmpty()) {
        setBefore(tdlib, communityId, null);
        for (Map.Entry<Long, Integer> entry : before.entrySet()) {
          giveBack(tdlib, entry.getKey(), entry.getValue());
        }
      }
    }
  }

  /**
   * The time of the mute is over. TDLib leaves the community turned on then, which would let its channels notify you even
   * when all channels are muted: it goes back to how it was. Any thread.
   */
  private static void end (Tdlib tdlib, long communityId, @Nullable TdApi.ChatNotificationSettings settings) {
    final Change change = account(tdlib).changes.get(communityId);
    if (settings != null && (change == null || !change.isRecent())) { // without them: TDLib tells soon, see onFull
      set(tdlib, communityId, settings, before(tdlib, communityId).containsKey(0L) ? ON : FOLLOWS, false, null);
    }
  }

  /** The chat joined or left a community: what it does without a choice of its own may be different now. Any thread. */
  static void onMember (Tdlib tdlib, long chatId, long oldId, long communityId) {
    if (muteFor(tdlib, oldId) != muteFor(tdlib, communityId)) {
      tdlib.runOnTdlibThread(() -> changed(tdlib, chatId));
    }
    if (oldId != 0) {
      final Map<Long, Integer> before = before(tdlib, oldId);
      final Integer until = before.remove(chatId);
      if (until != null) {
        setBefore(tdlib, oldId, before);
        giveBack(tdlib, chatId, until);
      }
    }
  }

  /** TDLib thread. */
  private static void changed (Tdlib tdlib, long chatId) {
    final TdApi.Chat chat = tdlib.chat(chatId);
    if (chat != null && chat.notificationSettings.useDefaultMuteFor) {
      tdlib.xgramDefaultNotificationsChanged(chat);
    }
  }

  // Muting and unmuting

  /** For how long, or on again. */
  static void showOptions (ViewController<?> context, Tdlib tdlib, long communityId) {
    if (context.isDestroyed()) {
      return;
    }
    final boolean forever = TD.isMutedForever(muteFor(tdlib, communityId));
    final IntList ids = new IntList(5), icons = new IntList(5);
    final StringList strings = new StringList(5);
    TdlibUi.fillMuteOptions(ids, icons, strings, null, isSilent(tdlib, communityId), !forever, !forever, false, false, null, false);
    context.showOptions(Lang.getString(R.string.XgramCommunityMuteInfo), ids.get(), strings.get(), null, icons.get(), (itemView, id) -> {
      final int muteFor = TdlibUi.getMuteDurationForId(id);
      if (muteFor > 0) {
        mute(tdlib, communityId, muteFor);
      } else if (muteFor == TdlibUi.MUTE_ENABLE) {
        unmute(tdlib, communityId);
      }
      return true;
    });
  }

  private interface Edit {
    void edit (TdApi.ChatNotificationSettings settings);
  }

  /** TDLib takes new settings only once it has the community's full info, which it asks for again when that is old. */
  private static void withSettings (Tdlib tdlib, long communityId, Edit edit) {
    final State state = account(tdlib).states.get(communityId);
    if (state != null && state.settings != null) {
      edit.edit(state.settings);
      return;
    }
    tdlib.send(new TdApi.GetCommunityFullInfo(communityId), (full, error) -> {
      if (full == null) {
        XgramCommunityManage.showError(error);
      } else {
        tdlib.cache().xgramOnCommunityFullLoaded(communityId, full);
        edit.edit(full.notificationSettings);
      }
    });
  }

  /** {@code muteFor}: seconds, {@link #ON} or {@link #FOLLOWS}. */
  private static void set (Tdlib tdlib, long communityId, TdApi.ChatNotificationSettings settings, int muteFor, boolean showError, @Nullable Runnable after) {
    final Change change = new Change(muteFor <= ON ? muteFor : TD.isMutedForever(muteFor) ? FOREVER : now() + muteFor);
    account(tdlib).changes.put(communityId, change);
    send(tdlib, communityId, settings, change, showError, after);
  }

  private static void send (Tdlib tdlib, long communityId, TdApi.ChatNotificationSettings settings, Change change, boolean showError, @Nullable Runnable after) {
    final TdApi.ChatNotificationSettings changed = com.fahadali.xgram.topics.XgramForums.copyOf(settings);
    changed.useDefaultMuteFor = change.until == FOLLOWS;
    changed.muteFor = change.until == FOREVER ? TdlibUi.MUTE_FOREVER : change.until > ON ? Math.max(1, change.until - now()) : 0;
    tdlib.send(new TdApi.SetCommunityNotificationSettings(communityId, changed), (ok, error) -> {
      if (error != null) {
        if (showError) { // else the change stays for a while: what nobody asked for isn't tried again at once
          account(tdlib).changes.remove(communityId, change);
          XgramCommunityManage.showError(error);
        }
      } else if (after != null) {
        after.run();
      }
    });
  }

  private static boolean isKindMuted (Tdlib tdlib, TdApi.Chat chat) {
    return tdlib.scopeMuteFor(tdlib.notifications().scope(chat)) > 0;
  }

  /**
   * All of it. A chat with a choice of its own doesn't do what the community says, so it is muted for the same time by
   * itself: when that is over, Telegram turns it on again, on every device.
   */
  private static void mute (Tdlib tdlib, long communityId, int muteFor) {
    withSettings(tdlib, communityId, settings -> {
      if (!settings.useDefaultMuteFor && settings.muteFor == 0) {
        final Map<Long, Integer> before = before(tdlib, communityId);
        before.put(0L, ON);
        setBefore(tdlib, communityId, before);
      }
      set(tdlib, communityId, settings, muteFor, true, () -> {
        for (long chatId : XgramCommunityActions.chats(tdlib, communityId)) {
          final TdApi.Chat known = tdlib.chat(chatId);
          if (known != null && !known.notificationSettings.useDefaultMuteFor) {
            // Asked for: what is known here is how long it was muted for when that was last changed, not how long it still is
            tdlib.send(new TdApi.GetChat(chatId), (chat, error) -> {
              if (chat != null && isMuted(tdlib, communityId)) {
                muteToo(tdlib, communityId, chat, muteFor);
              }
            });
          }
        }
      });
    });
  }

  private static void muteToo (Tdlib tdlib, long communityId, TdApi.Chat chat, int muteFor) {
    final TdApi.ChatNotificationSettings own = chat.notificationSettings;
    final Map<Long, Integer> before = before(tdlib, communityId);
    if (own.useDefaultMuteFor) {
      return;
    }
    if (!before.containsKey(chat.id)) {
      if (TD.isMutedForever(own.muteFor) || own.muteFor >= muteFor) {
        return; // muted for longer by itself: stays so
      }
      before.put(chat.id, own.muteFor > 0 ? now() + own.muteFor : ON);
      setBefore(tdlib, communityId, before);
    }
    setOwn(tdlib, chat, muteFor);
  }

  /** Back to how it was. When that leaves nothing that notifies you, all of it is turned on. */
  static void unmute (Tdlib tdlib, long communityId) {
    withSettings(tdlib, communityId, settings -> {
      final Map<Long, Integer> before = before(tdlib, communityId);
      final boolean wasOn = before.containsKey(0L) || (!settings.useDefaultMuteFor && settings.muteFor == 0);
      final long[] chatIds = XgramCommunityActions.chats(tdlib, communityId);
      final int now = now();
      boolean any = false, needsOn = wasOn;
      for (long chatId : chatIds) {
        final TdApi.Chat chat = tdlib.chat(chatId);
        if (chat != null) {
          final TdApi.ChatNotificationSettings own = chat.notificationSettings;
          final boolean isKindMuted = isKindMuted(tdlib, chat);
          final Integer until = before.get(chatId);
          any |= own.useDefaultMuteFor ? wasOn || !isKindMuted : own.muteFor == 0 || (until != null && until <= now);
          needsOn |= isKindMuted;
        }
      }
      if (any) {
        set(tdlib, communityId, settings, wasOn ? ON : FOLLOWS, true, null); // then onFull gives the chats back
        return;
      }
      setBefore(tdlib, communityId, null);
      set(tdlib, communityId, settings, needsOn ? ON : FOLLOWS, true, () -> {
        for (long chatId : chatIds) {
          final TdApi.Chat chat = tdlib.chat(chatId);
          if (chat != null && !chat.notificationSettings.useDefaultMuteFor && chat.notificationSettings.muteFor > 0) {
            setOwn(tdlib, chat, FOLLOWS);
          }
        }
      });
    });
  }

  /** The chat was muted with its community and isn't anymore: on again, or muted for as long as it was by itself. */
  private static void giveBack (Tdlib tdlib, long chatId, int until) {
    if (chatId == 0) {
      return;
    }
    tdlib.send(new TdApi.GetChat(chatId), (chat, error) -> {
      if (chat != null && !chat.notificationSettings.useDefaultMuteFor && chat.notificationSettings.muteFor > 0) { // else changed meanwhile
        setOwn(tdlib, chat, Math.max(ON, until - now()));
      }
    });
  }

  private static void setOwn (Tdlib tdlib, TdApi.Chat chat, int muteFor) {
    final TdApi.ChatNotificationSettings settings = com.fahadali.xgram.topics.XgramForums.copyOf(chat.notificationSettings);
    settings.useDefaultMuteFor = muteFor == FOLLOWS;
    settings.muteFor = Math.max(0, muteFor);
    tdlib.setChatNotificationSettings(chat.id, settings);
  }

  private static Map<Long, Integer> before (Tdlib tdlib, long communityId) {
    final Map<Long, Integer> result = new LinkedHashMap<>();
    final String value = Settings.instance().getString(BEFORE_PREFIX + tdlib.id() + "_" + communityId, null);
    if (value != null) {
      for (String entry : value.split(",")) {
        final int split = entry.indexOf(':');
        try {
          result.put(Long.parseLong(entry.substring(0, split)), Integer.parseInt(entry.substring(split + 1)));
        } catch (RuntimeException ignored) { }
      }
    }
    return result;
  }

  private static void setBefore (Tdlib tdlib, long communityId, @Nullable Map<Long, Integer> before) {
    final String key = BEFORE_PREFIX + tdlib.id() + "_" + communityId;
    if (before == null || before.isEmpty()) {
      Settings.instance().remove(key);
      return;
    }
    final StringBuilder value = new StringBuilder();
    for (Map.Entry<Long, Integer> entry : before.entrySet()) {
      value.append(value.length() > 0 ? "," : "").append(entry.getKey()).append(':').append(entry.getValue());
    }
    Settings.instance().putString(key, value.toString());
  }
}
