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
package com.fahadali.xgram;

import com.fahadali.xgram.chats.XgramFilters;
import com.fahadali.xgram.chats.XgramLocalNames;
import com.fahadali.xgram.ghost.XgramGhost;
import com.fahadali.xgram.ghost.XgramLastSeen;
import com.fahadali.xgram.ghost.XgramLocalRead;
import com.fahadali.xgram.history.XgramDeleted;
import com.fahadali.xgram.history.XgramHistory;

import org.thunderdog.challegram.unsorted.Settings;

import java.util.Collection;
import java.util.Iterator;

import me.vkryl.leveldb.LevelDB;

/**
 * XGram data kept per account slot. Telegram X gives a logged out slot to the next login, so everything an account
 * left behind (saved deleted messages, local names, last seen, local reads, bans, bookmarks…) is erased on logout.
 */
public final class XgramAccountData {
  private XgramAccountData () { }

  private static final String[] PREFIXES = {
    "xgram_bm_", "xgram_sb_", "xgram_ln_", "xgram_ghost_ex_", "xgram_ls_", "xgram_lr_", "xgram_tab_", "xgram_tabs_side_",
    "xgram_cm_", "xgram_cmode_", com.fahadali.xgram.chats.XgramCommunityMute.PREFIX, com.fahadali.xgram.chats.XgramCommunityMute.BEFORE_PREFIX, com.fahadali.xgram.topics.XgramTopicMute.PREFIX, com.fahadali.xgram.topics.XgramTopicNotifications.PREFIX, com.fahadali.xgram.chats.XgramAutoTranslate.KEY_PREFIX,
    // Undo send: waiting messages (journal), "your message is back" hints, chats where messages don't wait
    "xgram_usq_", "xgram_usqh_", XgramSettings.KEY_UNDO_SEND_EXCLUDE,
    com.fahadali.xgram.later.XgramLaterRecord.PREFIX, // Later
    com.fahadali.xgram.chats.XgramLocalArchive.PREFIX, // Archive on this phone
    com.fahadali.xgram.chats.XgramShareFavorites.PREFIX, // Favorite chats
    com.fahadali.xgram.alerts.XgramQuietHours.PREFIX, // Quiet hours: who gets through
    com.fahadali.xgram.files.XgramSentFiles.PREFIX, // Uploads and downloads: what was sent
    com.fahadali.xgram.chats.XgramHiddenChats.PREFIX, com.fahadali.xgram.chats.XgramHiddenChats.PIN_PREFIX, // Hidden chats
    com.fahadali.xgram.topics.XgramChannelInbox.KEY_MERGED_PREFIX, // Messages to a channel shown in one chat
    com.fahadali.xgram.chats.XgramLocalTime.PREFIX, // Local time set for someone
    com.fahadali.xgram.chats.XgramLivePeople.PREFIX, // Live locations: the chats somebody shares in
    com.fahadali.xgram.chats.XgramRequests.PREFIX, // Requests: who waits there and who was taken in
    "xgram_ci_", // Check In's live state (com.fahadali.xgram.checkin)
    XgramSettings.KEY_START_FOLDER_PREFIX // Start folder: the choice and the tab open last
  };

  /** TDLib thread: the account in this slot logged out. */
  public static void eraseAccount (int accountId) {
    try {
      // Undo send first: from here on it writes nothing of this account, so its erased journal stays erased.
      com.fahadali.xgram.chats.XgramUndoSend.forgetAccount(accountId);
      // Before the keys go: Check In reads its record to stop tracking and say the alert is still scheduled.
      com.fahadali.xgram.checkin.XgramCheckIn.forgetAccount(accountId);
      String suffix = accountId + "_";
      LevelDB pmc = Settings.instance().pmc();
      for (String prefix : PREFIXES) {
        pmc.removeByPrefix(prefix + suffix);
      }
      pmc.remove(XgramSettings.hideFoldersKey(accountId));
      pmc.remove(XgramSettings.hideAllChatsKey(accountId));
      XgramLocalNames.forgetAccount(accountId);
      XgramLastSeen.forgetAccount(accountId);
      XgramGhost.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramAutoTranslate.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramPictureText.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramPictureDrafts.forgetAccount(accountId);
      XgramFilters.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramLocalArchive.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramHiddenChats.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramLivePeople.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramRequests.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramShareFavorites.reload();
      com.fahadali.xgram.alerts.XgramQuietHours.PICKS.reload();
      com.fahadali.xgram.files.XgramSentFiles.forgetAccount(accountId);
      XgramDeleted.forgetAccount(accountId);
      XgramLocalRead.forgetAccount(accountId);
      com.fahadali.xgram.topics.XgramForumUnread.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramUnreadTotals.forgetAccount(accountId);
      com.fahadali.xgram.topics.XgramTopicMute.forgetAccount(accountId);
      com.fahadali.xgram.topics.XgramChannelInbox.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramAiTools.forgetAccount(accountId);
      com.fahadali.xgram.chats.XgramCommunities.forgetAccount(accountId);
      com.fahadali.xgram.later.XgramLater.forgetAccount(accountId); // Later: its notifications and alarm too
      XgramHistory.instance().clearAccount(accountId);
      com.fahadali.xgram.activity.XgramActivity.forgetAccount(accountId); // its own store, not prefixed settings
      com.fahadali.xgram.xdrive.XDriveIndex.forgetAccount(accountId); // XGram XDrive: its folders in memory
      com.fahadali.xgram.xdrive.XDriveOrganizeRun.forgetAccount(accountId); // and Organize with AI, if it runs
    } catch (Throwable t) {
      android.util.Log.e("XGram", "Cannot erase account data", t);
    }
  }

  /** Removes the keys of a cache that start with {@code prefix}. */
  public static void removeKeys (Collection<String> keys, String prefix) {
    Iterator<String> it = keys.iterator();
    while (it.hasNext()) {
      if (it.next().startsWith(prefix)) {
        it.remove();
      }
    }
  }
}
