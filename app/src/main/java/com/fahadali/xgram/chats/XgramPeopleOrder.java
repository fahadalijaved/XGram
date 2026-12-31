package com.fahadali.xgram.chats;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.data.TGUser;

import java.util.Arrays;

/**
 * The people to pick from (a new chat, a call, a new group) as the Contacts page has them: online first, then by when
 * they were last online, then by name; bots and deleted accounts at the end. Each one's time and name are read once, before
 * sorting: a status that changes meanwhile would break the sort.
 */
public final class XgramPeopleOrder {
  private XgramPeopleOrder () { }

  private static final int DAY = 24 * 60 * 60;
  private static final int BOT = -1, DELETED = -2, UNKNOWN = -3;

  private static final class Person {
    private final TGUser user;
    private final int lastOnline;
    private final String name;

    private Person (@Nullable TGUser user, int now) {
      this.user = user;
      this.lastOnline = lastOnline(user != null ? user.getTdUser() : null, now);
      this.name = user != null ? user.getSortingKey() : "";
    }
  }

  private static int lastOnline (@Nullable TdApi.User user, int now) {
    if (user == null) {
      return UNKNOWN;
    }
    if (user.type.getConstructor() == TdApi.UserTypeDeleted.CONSTRUCTOR) {
      return DELETED;
    }
    if (user.type.getConstructor() == TdApi.UserTypeBot.CONSTRUCTOR) {
      return BOT;
    }
    final TdApi.UserStatus status = user.status;
    switch (status.getConstructor()) {
      case TdApi.UserStatusOnline.CONSTRUCTOR:
        return Integer.MAX_VALUE;
      case TdApi.UserStatusOffline.CONSTRUCTOR:
        return ((TdApi.UserStatusOffline) status).wasOnline;
      // Who hides the time: where the Contacts page has them (TD#getLastSeen)
      case TdApi.UserStatusRecently.CONSTRUCTOR:
        return now - 3 * DAY;
      case TdApi.UserStatusLastWeek.CONSTRUCTOR:
        return now - 6 * DAY;
      case TdApi.UserStatusLastMonth.CONSTRUCTOR:
        return now - 14 * DAY;
      default:
        return 0;
    }
  }

  /** Sorts {@code users} in place. */
  public static void byLastOnline (TGUser[] users) {
    final int now = (int) (System.currentTimeMillis() / 1000L);
    final Person[] people = new Person[users.length];
    for (int i = 0; i < users.length; i++) {
      people[i] = new Person(users[i], now);
    }
    Arrays.sort(people, (a, b) -> a.lastOnline != b.lastOnline ? Integer.compare(b.lastOnline, a.lastOnline) : a.name.compareTo(b.name));
    for (int i = 0; i < users.length; i++) {
      users[i] = people[i].user;
    }
  }
}
