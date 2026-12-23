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
package com.fahadali.xgram.search

import android.content.res.Resources
import android.net.Uri
import org.thunderdog.challegram.Log
import org.thunderdog.challegram.R
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.tool.UI
import java.util.Locale

/**
 * Links to a setting, to show somebody where it is: https://t.me/XgramApps?s=GhostMode. XGram opens the setting's page
 * and points at its row, as a result of the settings search does (nothing is changed or run); every other Telegram app
 * opens XGram News, the channel the link is of. Any setting the search finds has one: hold a row of an XGram page, or a
 * result of the search (Telegram X's settings too).
 *
 * The name in a link has to mean the same in every build: a row of XGram's goes by its id's name (the numbers in
 * [SearchEntry.key] change), and what tells it apart from others with that id; the others by their key.
 */
object SettingsLinks {
  /** XGram News, and the group (links were first planned with it). */
  private const val CHANNEL = "XgramApps"
  private const val GROUP = "XGramTD"
  private const val PARAMETER = "s"
  private const val ID_PREFIX = "btn_xgram"

  private fun nameOf(resources: Resources, entry: SearchEntry): String? {
    val hit = (entry.target as? SearchTarget.Xgram)?.hit
    if (hit == null || !entry.key[0].isDigit()) {
      // "t:settings/privacy", "x:navbar/style". Pages by their number ("x:page/3") are only the search's shortcuts
      return if (entry.key.startsWith("x:page/")) null else entry.key.removePrefix("t:")
    }
    val id = try {
      resources.getResourceEntryName(hit.id)
    } catch (_: Resources.NotFoundException) {
      return null
    }
    val name = if (id.length > ID_PREFIX.length && id.startsWith(ID_PREFIX)) id.substring(ID_PREFIX.length) else id
    return if (hit.key.isNullOrEmpty()) name else name + "." + hit.key
  }

  private fun copy(name: String): Boolean {
    UI.copyText("https://t.me/$CHANNEL?$PARAMETER=" + Uri.encode(name, "/:"), R.string.XgramSettingLinkCopied)
    return true
  }

  /** A result of the settings search was held. */
  @JvmStatic
  fun copy(from: ViewController<*>, entry: SearchEntry): Boolean {
    val name = nameOf(from.context().resources, entry) ?: return false
    return copy(name)
  }

  /** The row with [id] and [key] of an XGram page was held. False when the search doesn't know it: it has no link. */
  @JvmStatic
  fun copy(from: ViewController<*>, id: Int, key: String?): Boolean {
    if (id == 0 || from.isDestroyed) {
      return false
    }
    val entry = entries(from).firstOrNull {
      val hit = (it.target as? SearchTarget.Xgram)?.hit
      hit != null && hit.id == id && (hit.key ?: "") == (key ?: "")
    } ?: return false
    return copy(from, entry)
  }

  /** The setting [url] is a link to, or null for any other link. */
  @JvmStatic
  fun parse(url: String?): String? {
    if (url.isNullOrEmpty() || url.indexOf("$PARAMETER=") == -1) {
      return null
    }
    return try {
      val scheme = url.substringBefore("://", "").lowercase(Locale.ROOT)
      val uri = Uri.parse(if (scheme.isEmpty()) "https://$url" else url)
      val host = uri.host?.lowercase(Locale.ROOT)
      val chat = when {
        scheme == "tg" && host == "resolve" -> uri.getQueryParameter("domain")
        (scheme.isEmpty() || scheme == "http" || scheme == "https") && (host == "t.me" || host == "telegram.me" || host == "telegram.dog") ->
          uri.pathSegments.singleOrNull()
        else -> null
      }
      if (chat.equals(CHANNEL, ignoreCase = true) || chat.equals(GROUP, ignoreCase = true)) {
        uri.getQueryParameter(PARAMETER)?.takeIf { it.isNotBlank() }
      } else {
        null
      }
    } catch (t: Throwable) {
      Log.w("setting link: cannot read it", t)
      null
    }
  }

  /** Opens the setting [name] of a link over [from]. One this build doesn't have, or doesn't show now, is said so. */
  @JvmStatic
  fun open(from: ViewController<*>, name: String) {
    if (from.isDestroyed) {
      return
    }
    val resources = from.context().resources
    val entry = entries(from).firstOrNull { nameOf(resources, it).equals(name, ignoreCase = true) }
    if (entry != null) {
      SettingsSearchOpen.open(from, entry, false)
    } else {
      UI.showToast(R.string.XgramSettingLinkUnknown, android.widget.Toast.LENGTH_LONG)
    }
  }

  private fun entries(from: ViewController<*>): List<SearchEntry> = try {
    SettingsSearchEngine.build(from, SettingsSearch.ORIGIN_SETTINGS).entries
  } catch (t: Throwable) {
    Log.e("setting link: cannot read the settings", t)
    emptyList()
  }
}
