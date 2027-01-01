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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.fahadali.xgram.compose.ui.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.EmptyShape
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.itemSide
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.update.XgramUpdates
import org.thunderdog.challegram.R
import org.thunderdog.challegram.config.Device
import org.thunderdog.challegram.telegram.TdlibUi
import org.thunderdog.challegram.unsorted.Settings

private const val DEVELOPER = "https://github.com/fahadalijaved/"
private const val GITHUB = DEVELOPER + "XGram"
private const val PLAY = "https://play.google.com/store/apps/details?id="

/**
 * About > Support XGram, the same in both looks: what helps it without money, and the developer's other apps, those for
 * Samsung phones only there. Nothing here asks for a donation.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SupportPage() {
  val host = LocalXgramHost.current
  fun open(url: String) = host.tdlib.ui().openUrl(host.controller, url, TdlibUi.UrlOpenParameters().disableInstantView())
  SettingsPage(title = str(R.string.XgramAboutSupport)) {
    item("hero") {
      Column(
        Modifier.fillMaxWidth().padding(horizontal = itemSide, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        val scheme = MaterialTheme.colorScheme
        if (isClassic) EmptyShape(R.drawable.baseline_favorite_24) else Box(Modifier.size(112.dp).background(scheme.primaryContainer, MaterialShapes.Cookie12Sided.toShape()), contentAlignment = Alignment.Center) {
          Icon(tgxIcon(R.drawable.baseline_favorite_24), contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(48.dp))
        }
        Text(s(R.string.XgramSupportInfo), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
      }
    }
    group("support") {
      link(R.id.btn_xgramSupportStar, s(R.string.XgramSupportStar), s(R.string.XgramSupportStarSub), icon = R.drawable.baseline_star_24) { open(GITHUB) }
      link(R.id.btn_xgramSupportShare, s(R.string.XgramSupportShare), s(R.string.XgramSupportShareSub), icon = R.drawable.baseline_share_arrow_24) {
        val text = s(R.string.XgramSupportShareText, "https://t.me/" + XgramUpdates.NEWS_CHANNEL)
        host.tdlib.ui().shareUrl(host.controller, "https://t.me/" + XgramUpdates.NEWS_CHANNEL, text, text, null)
      }
      link(R.id.btn_xgramSupportNews, s(R.string.XgramSupportNews), s(R.string.XgramSupportNewsSub), icon = R.drawable.baseline_bullhorn_24) { open("https://t.me/" + XgramUpdates.NEWS_CHANNEL) }
      link(R.id.btn_xgramSupportTranslate, s(R.string.XgramSupportTranslate), s(R.string.XgramSupportTranslateSub), icon = R.drawable.baseline_translate_24) { open("https://t.me/" + XgramUpdates.STABLE_GROUP) }
    }
    // The two on Google Play first, then those on GitHub (the owner's order)
    val isSamsung = Device.IS_SAMSUNG || Settings.instance().pmc().getBoolean("xgram_test_samsung", false) // the second: to see them on another phone, written there by hand
    header(R.string.XgramSupportApps)
    group("apps") {
      if (isSamsung) {
        link(R.id.btn_xgramSupportCsc, "SamCSC Changer", s(R.string.XgramSupportCscSub), icon = R.drawable.baseline_public_24) { open(PLAY + "com.fahadali.samcsc") }
        link(R.id.btn_xgramSupportKey, "SamKey", s(R.string.XgramSupportKeySub), icon = R.drawable.baseline_vpn_key_24) { open(PLAY + "com.fahadali.samsungdecrypter") }
        link(R.id.btn_xgramSupportOneOs, "OneOS", s(R.string.XgramSupportOneOsSub), icon = R.drawable.baseline_layers_24) { open(DEVELOPER + "OneOS") }
        link(R.id.btn_xgramSupportFonts, "SamFonts", s(R.string.XgramSupportFontsSub), icon = R.drawable.baseline_format_text_24) { open(DEVELOPER + "SamFonts") }
      }
      link(R.id.btn_xgramSupportLumora, "Lumora", s(R.string.XgramSupportLumoraSub), icon = R.drawable.baseline_movie_24) { open(DEVELOPER + "Lumora") }
    }
    description(if (isSamsung) R.string.XgramSupportAppsInfo else R.string.XgramSupportAppsInfoGitHub)
  }
}
