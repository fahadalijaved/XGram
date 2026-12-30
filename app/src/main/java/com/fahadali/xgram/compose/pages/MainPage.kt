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
package com.fahadali.xgram.compose.pages

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.XgramComposeBridge
import com.fahadali.xgram.XgramLogs
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.XgramSettingsPages
import com.fahadali.xgram.compose.ui.GroupScope
import com.fahadali.xgram.compose.ui.IconStyle
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.SettingsSearchPill
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.search.SettingsSearch
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.telegram.TdlibUi
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.util.AppUpdater

private const val URL_BASED_ON = "https://github.com/TGX-Android/Telegram-X"

/**
 * Settings → XGram: search, What's new, the categories (the look and the everyday screens, XGram's own features, the
 * plumbing) and About, whose Version opens App updates.
 */
@Composable
fun MainPage() {
  val host = LocalXgramHost.current
  // About › Version says how updates stand: it follows the updater (not the download's progress)
  val updater = host.activity.appUpdater()
  DisposableEffect(updater) {
    val listener = object : AppUpdater.Listener {
      override fun onAppUpdateStateChanged(state: Int, oldState: Int, isApk: Boolean) {
        host.changed()
      }

      override fun onAppUpdateDownloadProgress(bytesDownloaded: Long, totalBytesToDownload: Long) = Unit
    }
    updater.addListener(listener)
    onDispose { updater.removeListener(listener) }
  }
  SettingsPage(title = str(R.string.XgramSettings)) {
    // Values from Telegram X, worked out once per build of the page, not while rows are drawn.
    val version = XgramComposeBridge.aboutVersionValue(host.activity)

    // Every setting, Telegram X's too: the universal search page, XGram's results first
    item("search") {
      SettingsSearchPill(
        onClick = { host.open(XgramSettingsPages.search(host.activity, host.tdlib, SettingsSearch.ORIGIN_XGRAM)) },
        modifier = Modifier.padding(bottom = 8.dp)
      )
    }

    group {
      link(R.id.btn_xgramGuide, s(R.string.XgramGuide), icon = R.drawable.baseline_explore_24, iconStyle = IconStyle.CIRCLE) {
        mainPageAction(host, R.id.btn_xgramGuide)
      }
      link(R.id.btn_xgramWhatsNew, s(R.string.XgramWhatsNew), icon = R.drawable.baseline_whatshot_24, iconStyle = IconStyle.CIRCLE) {
        mainPageAction(host, R.id.btn_xgramWhatsNew)
      }
    }

    group {
      category(host, R.id.btn_xgramSectionAppearance, R.drawable.baseline_palette_24, R.string.XgramAppearance, s(R.string.XgramAppearanceSummary))
      category(host, R.id.btn_xgramSectionChatList, R.drawable.baseline_forum_24, R.string.XgramChatList, s(R.string.XgramChatListSummary))
      category(host, R.id.btn_xgramSectionChats, R.drawable.baseline_chat_bubble_24, R.string.XgramMessages, s(R.string.XgramMessagesSummary))
      category(
        host, R.id.btn_xgramSectionPrivacy, R.drawable.baseline_ghost_24, R.string.XgramGhostMode,
        XgramSettingDeps.ghostSummary()
      )
    }

    group {
      category(
        host, R.id.btn_xgramSectionActivity, R.drawable.baseline_notifications_active_24, R.string.XgramActivitySection,
        s(R.string.XgramActivitySectionSummary)
      )
      category(host, R.id.btn_xgramSectionQuiet, R.drawable.baseline_notifications_paused_24, R.string.XgramQuiet, s(R.string.XgramQuietPageSub))
      category(host, R.id.btn_xgramSectionKeywords, R.drawable.baseline_search_24, R.string.XgramKeywords, s(R.string.XgramKeywordsPageSub))
      category(host, R.id.btn_xgramSectionCheckIn, R.drawable.baseline_location_on_24, R.string.XgramCheckInHeader, s(R.string.XgramCheckInPageSub))
      category(host, R.id.btn_xgramSectionTranslation, R.drawable.baseline_translate_24, R.string.XgramTranslation, s(R.string.XgramTranslationSummary))
      category(host, R.id.btn_xgramSectionFilters, R.drawable.baseline_filter_variant_remove_24, R.string.XgramFilters, s(R.string.XgramFiltersSummary))
      category(host, R.id.btn_xgramSectionHistory, R.drawable.baseline_history_24, R.string.XgramHistory, s(R.string.XgramHistorySummary))
    }

    group {
      // XGram: Telegram Stars (balance and transactions), like official Telegram's page
      link(R.id.btn_xgramStarsBalance, s(R.string.XgramStars), s(R.string.XgramStarsSummary), R.drawable.baseline_star_24, IconStyle.CIRCLE) {
        host.openPage(XgramPage.STARS)
      }
      // XGram: Telegram Premium in one place (state, gift codes, every Premium setting XGram has, limits)
      link(R.id.btn_xgramPremium, s(R.string.XgramPremium), s(if (host.tdlib.hasPremium()) R.string.XgramPremiumSummaryActive else R.string.XgramPremiumSummaryInactive), R.drawable.baseline_premium_star_24, IconStyle.CIRCLE) {
        host.openPage(XgramPage.PREMIUM)
      }
    }

    group {
      category(host, R.id.btn_xgramSectionBackup, R.drawable.baseline_import_export_24, R.string.XgramBackup, s(R.string.XgramBackupSummary))
    }

    header(R.string.XgramAbout)
    group {
      // A tap opens App updates (also on Telegram X's main Settings page), a long press copies the version
      value(
        R.id.btn_xgramAboutVersion, s(R.string.XgramAboutVersion), version, icon = R.drawable.baseline_info_24,
        longClickLabel = s(R.string.Copy), onLongClick = { UI.copyText(Lang.getAppBuildAndVersion(host.tdlib), R.string.CopiedText) }
      ) {
        mainPageAction(host, R.id.btn_xgramAboutVersion)
      }
      value(R.id.btn_xgramLogsShare, s(R.string.XgramLogsShare), s(R.string.XgramLogsShareInfo), icon = R.drawable.baseline_share_24) {
        mainPageAction(host, R.id.btn_xgramLogsShare)
      }
      value(R.id.btn_xgramAboutBasedOn, s(R.string.XgramAboutBasedOn), "${org.thunderdog.challegram.BuildConfig.TGX_VERSION_NAME} · ${s(R.string.XgramAboutBasedOnInfo)}", icon = R.drawable.baseline_code_24) {
        mainPageAction(host, R.id.btn_xgramAboutBasedOn)
      }
      value(R.id.btn_xgramAboutSupport, s(R.string.XgramAboutSupport), s(R.string.XgramAboutSupportInfo), icon = R.drawable.baseline_favorite_24) {
        mainPageAction(host, R.id.btn_xgramAboutSupport)
      }
    }
    description(R.string.XgramAboutCredits)
    // Debug builds' test switches (the send menu's, Activity's) are in Telegram X's Testing Utilities.
  }
}

/** A category: an icon in a primary container circle and a summary of what is inside. */
private fun GroupScope.category(host: XgramComposeHost, id: Int, @DrawableRes icon: Int, @StringRes title: Int, summary: String) {
  link(id, s(title), summary, icon, IconStyle.CIRCLE) {
    mainPageAction(host, id)
  }
}

/** What a row of the main page does; settings search runs it for main page results too. */
internal fun mainPageAction(host: XgramComposeHost, id: Int) {
  when (id) {
    R.id.btn_xgramGuide -> host.openPage(XgramPage.GUIDE)
    R.id.btn_xgramWhatsNew -> host.openPage(XgramPage.WHATS_NEW)
    R.id.btn_xgramSectionAppearance -> host.openPage(XgramPage.APPEARANCE)
    R.id.btn_xgramSectionChatList -> host.openPage(XgramPage.CHAT_LIST)
    R.id.btn_xgramSectionChats -> host.openPage(XgramPage.MESSAGES)
    R.id.btn_xgramSectionTranslation -> host.openPage(XgramPage.TRANSLATION)
    R.id.btn_xgramSectionActivity -> host.openPage(XgramPage.ACTIVITY)
    R.id.btn_xgramSectionCheckIn -> host.openPage(XgramPage.CHECK_IN)
    R.id.btn_xgramSectionKeywords -> host.openPage(XgramPage.KEYWORDS)
    R.id.btn_xgramSectionQuiet -> host.openPage(XgramPage.QUIET_HOURS)
    R.id.btn_xgramSectionPrivacy -> host.openPage(XgramPage.PRIVACY)
    R.id.btn_xgramSectionFilters -> host.openPage(XgramPage.FILTERS)
    R.id.btn_xgramSectionHistory -> host.openPage(XgramPage.HISTORY)
    R.id.btn_xgramSectionUpdates -> host.openPage(XgramPage.UPDATES)
    R.id.btn_xgramSectionBackup -> host.openPage(XgramPage.BACKUP)
    R.id.btn_xgramAboutVersion -> host.openPage(XgramPage.UPDATES)
    // The privacy note as this page's dialog, then the file and the share sheet (nothing is uploaded by itself)
    R.id.btn_xgramLogsShare -> host.confirm(
      ConfirmSpec(title = s(R.string.XgramLogsShareConfirmTitle), text = s(R.string.XgramLogsShareConfirmText), confirm = s(R.string.XgramLogsShareAction)) {
        XgramLogs.share(host.controller)
      }
    )
    R.id.btn_xgramAboutBasedOn -> host.tdlib.ui().openUrl(host.controller, URL_BASED_ON, TdlibUi.UrlOpenParameters().disableInstantView())
    R.id.btn_xgramAboutSupport -> host.openPage(XgramPage.SUPPORT)
    else -> Unit
  }
}
