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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.chats.XgramFeedController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/**
 * Feed settings (the tune button in the Feed, or a long press on the Feed tab): the interests For you recommends by,
 * as chips, each tap saved at once; which channels Following shows (all joined ones or those of some chat folders); and
 * the channels hidden from For you with "Not interested", to bring back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedInterestsPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  var categories by remember { mutableStateOf<Array<TdApi.NewsfeedInterestCategory>?>(null) }
  var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
  val known = XgramFeedController.settingsOf(tdlib)
  var folderIds by remember(known) { mutableStateOf(known?.chatFolderIds?.toSet() ?: emptySet()) }
  var withoutArchived by remember(known) { mutableStateOf(known?.excludeArchivedChats ?: false) }
  var hidden by remember { mutableStateOf<List<Long>>(emptyList()) }
  LaunchedEffect(tdlib) {
    tdlib.send(TdApi.GetNewsfeedHiddenChats("", "", 100)) { result, _ ->
      UI.post { if (result != null) hidden = result.chats.map { it.chatId } }
    }
  }
  LaunchedEffect(host.version) {
    tdlib.send(TdApi.GetNewsfeedInterestCategories()) { result, error ->
      UI.post {
        if (error != null) {
          UI.showError(error)
          categories = emptyArray()
        } else {
          categories = result.categories
          selected = result.selectedCategoryIds.toSet()
        }
      }
    }
  }

  SettingsPage(title = str(R.string.XgramFeedSettings)) {
    header(R.string.XgramFeedInterests)
    val list = categories
    when {
      list == null -> loading()
      list.isEmpty() -> description(R.string.XgramFeedNoInterests)
      else -> group("interests") {
        custom("chips", R.id.btn_xgramFeedInterests) { shapes ->
          val cs = MaterialTheme.colorScheme
          Box(Modifier.fillMaxWidth().clip(shapes.shape).background(cs.surfaceBright).padding(horizontal = 16.dp, vertical = 16.dp)) {
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              list.forEach { category ->
                val on = selected.contains(category.id)
                val label = if (category.emoji.isNullOrEmpty()) category.title else category.emoji + " " + category.title
                Box(
                  Modifier
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .background(if (on) cs.primary else cs.secondaryContainer)
                    .toggleable(value = on, role = Role.Checkbox) { now ->
                      val next = if (now) selected + category.id else selected - category.id
                      selected = next
                      tdlib.send(TdApi.SetNewsfeedInterestCategories(next.toIntArray())) { _, error ->
                        UI.post {
                          if (error != null) {
                            UI.showError(error)
                          } else {
                            XgramFeedController.onInterestsChanged(tdlib)
                          }
                        }
                      }
                    }
                    .padding(horizontal = 16.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    label,
                    color = if (on) cs.onPrimary else cs.onSecondaryContainer,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            }
          }
        }
      }
    }
    description(R.string.XgramFeedInterestsHint)

    // Following: every joined channel, or the channels of some chat folders. Telegram keeps it with the account
    if (known != null) {
      val folders = tdlib.chatFolders()
      val save = { ids: Set<Int>, noArchive: Boolean ->
        folderIds = ids
        withoutArchived = noArchive
        XgramFeedController.setSources(tdlib, noArchive, ids.toIntArray())
      }
      header(R.string.XgramFeedFolders)
      if (folders.isNotEmpty()) {
        group("folders") {
          checkbox(R.id.btn_xgramFeedInterests, s(R.string.XgramFeedFoldersAll), checked = folderIds.isEmpty(), key = "folder0") { save(emptySet(), withoutArchived) }
          folders.forEach { info ->
            checkbox(R.id.btn_xgramFeedInterests, info.name.text.text, checked = folderIds.contains(info.id), key = "folder" + info.id) { on ->
              save(if (on) folderIds + info.id else folderIds - info.id, withoutArchived)
            }
          }
        }
      }
      group("archived") {
        switch(R.id.btn_xgramFeedInterests, s(R.string.XgramFeedNoArchived), checked = withoutArchived, key = "archived") { save(folderIds, it) }
      }
      description(R.string.XgramFeedFoldersInfo)
    }

    // "Not interested" hides a channel from For you until it is brought back here
    if (hidden.isNotEmpty()) {
      header(R.string.XgramFeedHidden)
      group("hidden") {
        hidden.forEach { chatId ->
          action(R.id.btn_xgramFeedInterests, tdlib.chatTitle(chatId), icon = R.drawable.baseline_visibility_24, key = "hidden$chatId") {
            hidden = hidden - chatId
            XgramFeedController.showChannelAgain(tdlib, chatId)
          }
        }
      }
      description(R.string.XgramFeedHiddenInfo)
    }
  }
}
