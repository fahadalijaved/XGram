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

import androidx.annotation.Nullable;

import com.fahadali.xgram.compose.XgramSettingsPages;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.ui.SettingsController;
import org.thunderdog.challegram.ui.SettingsFoldersController;
import org.thunderdog.challegram.ui.SettingsStickersAndEmojiController;

/**
 * One Settings: rows that open a page from inside another one (Calls and Activity in Notifications, Filters and Saved
 * history in Privacy, Network in Data, Translation in Language, Backup in Advanced, Chat folders in Chat list, Stickers
 * and emoji in Chats and messages), so the main page has one row per group.
 */
public final class XgramSettingsLinks {
  private XgramSettingsLinks () { }

  /** Opens the page of a link row; false when [id] isn't one. */
  public static boolean open (ViewController<?> c, int id) {
    int section;
    if (id == R.id.btn_xgramSectionFilters) {
      section = XgramSettingsController.SECTION_FILTERS;
    } else if (id == R.id.btn_xgramSectionHistory) {
      section = XgramSettingsController.SECTION_HISTORY;
    } else if (id == R.id.btn_xgramSectionActivity) {
      section = XgramSettingsController.SECTION_ACTIVITY;
    } else if (id == R.id.btn_xgramSectionNetwork) {
      section = XgramSettingsController.SECTION_NETWORK;
    } else if (id == R.id.btn_xgramSectionTranslation) {
      section = XgramSettingsController.SECTION_TRANSLATION;
    } else if (id == R.id.btn_xgramSectionBackup) {
      section = XgramSettingsController.SECTION_BACKUP;
    } else if (id == R.id.btn_xgramLogsShare) {
      // The privacy note first, then the file and the share sheet (nothing is uploaded by itself)
      c.showOptions(org.thunderdog.challegram.core.Lang.getString(R.string.XgramLogsShareConfirmText),
        new int[] {R.id.btn_xgramLogsShare, R.id.btn_cancel},
        new String[] {org.thunderdog.challegram.core.Lang.getString(R.string.XgramLogsShareAction), org.thunderdog.challegram.core.Lang.getString(R.string.Cancel)},
        null, new int[] {R.drawable.baseline_share_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
          if (optionId == R.id.btn_xgramLogsShare) {
            XgramLogs.share(c);
          }
          return true;
        });
      return true;
    } else if (id == R.id.btn_xgramLinkCalls) {
      c.tdlib().ui().openCallSettings(c);
      return true;
    } else if (id == R.id.btn_xgramLinkChatOptions) {
      c.navigateTo(com.fahadali.xgram.search.TgxSearchOpen.chatOptions(c.context(), c.tdlib()));
      return true;
    } else if (id == R.id.btn_xgramLinkFolders) {
      c.navigateTo(new SettingsFoldersController(c.context(), c.tdlib()));
      return true;
    } else if (id == R.id.btn_xgramLinkStickers) {
      SettingsController settings = findSettings(c);
      if (settings != null) {
        SettingsStickersAndEmojiController stickers = new SettingsStickersAndEmojiController(c.context(), c.tdlib());
        stickers.setArguments(settings);
        c.navigateTo(stickers);
      }
      return true;
    } else {
      return false;
    }
    c.navigateTo(XgramSettingsPages.open(c.context(), c.tdlib(), section));
    return true;
  }

  /** The Settings page under [c] (Stickers and emoji gets its sticker sets from it), or null. */
  @Nullable
  public static SettingsController findSettings (ViewController<?> c) {
    NavigationController navigation = c.context().navigation();
    if (navigation == null) {
      return null;
    }
    ViewController<?> found = navigation.getStack().findLastById(R.id.controller_settings);
    return found instanceof SettingsController && !found.isDestroyed() ? (SettingsController) found : null;
  }
}
