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
package com.fahadali.xgram.compose.tgx

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.fahadali.xgram.chats.XgramDraftsController
import com.fahadali.xgram.compose.pages.TOPIC_NOTIFICATIONS_PREVIEW
import com.fahadali.xgram.compose.pages.TopicNotificationsPreview
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.later.XgramLaterController
import com.fahadali.xgram.topics.TopicIconView
import com.fahadali.xgram.topics.XgramChannelInboxController
import com.fahadali.xgram.topics.XgramForums
import com.fahadali.xgram.topics.XgramTopicNotificationsController
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.component.base.SettingView
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.DoubleTextWrapper
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.ui.ListItem

/** A topic's icon as the topic list has it. */
@Composable
internal fun TgxTopicIcon(tdlib: Tdlib, info: TdApi.ForumTopicInfo, size: Dp) {
  AndroidView(
    factory = { context -> TopicIconView(context) },
    modifier = Modifier.size(size),
    update = { view -> view.setTopic(tdlib, info) },
    onRelease = { view -> view.performDestroy() }
  )
}

/**
 * Later (XGram): each item is a chat row: the chat's avatar, its title, what the item is about on up to two lines (a
 * shimmer while the message's text loads) and at the end its time or a badge chip: Due in tertiaryContainer, Replied in
 * secondaryContainer, Deleted and Unavailable in errorContainer. Headers, the status rows and the Done link keep the
 * generic mapping. A long press opens the M3 menu (the controller).
 */
internal object TgxPagesLater {
  val pages: Map<Class<*>, TgxPageHints> = mapOf(
    XgramLaterController::class.java to Later,
    XgramDraftsController::class.java to Drafts,
    XgramChannelInboxController::class.java to Inbox,
    XgramTopicNotificationsController::class.java to TopicNotifications,
  )

  /** Topic notifications: a row per topic with its icon, whether it notifies you, and a bell. */
  private object TopicNotifications : TgxPageHints {
    override fun picture(c: ViewController<*>): TgxPicture = TgxPicture(TOPIC_NOTIFICATIONS_PREVIEW) { TopicNotificationsPreview() }

    /** Of which group. */
    override fun largeSubtitle(c: ViewController<*>): CharSequence? = (c as? XgramTopicNotificationsController)?.xgramChatTitle()

    override fun kind(item: ListItem, view: View): TgxRowKind? = if (item.id == R.id.btn_xgramTopicNotifyRow) TgxRowKind.CHAT else null

    override fun leading(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val topic = (c as? XgramTopicNotificationsController)?.xgramTopicOf(item) ?: return null
      val tdlib = c.tdlib()
      val info = topic.info
      return { TgxTopicIcon(tdlib, info, 40.dp) }
    }

    override fun text(c: ViewController<*>, item: ListItem, view: View): TgxRowText? {
      val page = c as? XgramTopicNotificationsController ?: return null
      val topic = page.xgramTopicOf(item) ?: return null
      return TgxRowText(XgramForums.topicTitle(topic.info), page.xgramStateOf(topic))
    }

    override fun trailing(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val page = c as? XgramTopicNotificationsController ?: return null
      val isOn = page.xgramIsOn(page.xgramTopicOf(item) ?: return null)
      return {
        Icon(
          tgxIcon(if (isOn) R.drawable.baseline_notifications_active_24 else R.drawable.baseline_notifications_off_24), contentDescription = null, // the row says it
          tint = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }

  /** Messages to a channel you run: a chat row per person, with their photo, the last message, its time and what is unread. */
  private object Inbox : TgxPageHints {
    override fun largeSubtitle(c: ViewController<*>): CharSequence = Lang.getString(R.string.XgramInboxSubtitle)

    override fun kind(item: ListItem, view: View): TgxRowKind? = if (item.id == R.id.btn_xgramInboxItem) TgxRowKind.CHAT else null

    override fun leading(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val wrapper = item.data as? DoubleTextWrapper ?: return null
      return { TgxChatAvatar { avatar -> avatar.setWrapper(wrapper) } }
    }

    override fun text(c: ViewController<*>, item: ListItem, view: View): TgxRowText? {
      val page = c as? XgramChannelInboxController ?: return null
      val topic = page.xgramTopicOf(item) ?: return null
      return TgxRowText(page.xgramTitleOf(topic), page.xgramTextOf(topic), subtitleLines = 2)
    }

    override fun trailing(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val page = c as? XgramChannelInboxController ?: return null
      val topic = page.xgramTopicOf(item) ?: return null
      val time = page.xgramTimeOf(topic)
      val unread = page.xgramUnreadOf(topic)
      return {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (time.isNotEmpty()) TgxTrailingLabel(time)
          if (unread.isNotEmpty()) TgxBadge(unread, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        }
      }
    }
  }

  /** Drafts and scheduled: a chat row each, the text on up to two lines, when it goes out (or was written) at the end. */
  private object Drafts : TgxPageHints {
    override fun kind(item: ListItem, view: View): TgxRowKind? =
      if (item.id == R.id.btn_xgramDraftsItem && item.data is XgramDraftsController.Row && view is SettingView) TgxRowKind.CHAT else null

    override fun leading(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val row = item.data as? XgramDraftsController.Row ?: return null
      val tdlib = c.tdlib()
      val chatId = row.chatId
      return { TgxChatAvatar { avatar -> avatar.setChat(tdlib, chatId) } }
    }

    override fun text(c: ViewController<*>, item: ListItem, view: View): TgxRowText? {
      val page = c as? XgramDraftsController ?: return null
      val row = item.data as? XgramDraftsController.Row ?: return null
      return TgxRowText(page.xgramTitleOf(row), page.xgramSubtitleOf(row), subtitleLines = 2)
    }

    override fun trailing(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val page = c as? XgramDraftsController ?: return null
      val row = item.data as? XgramDraftsController.Row ?: return null
      val time = page.xgramTrailingOf(row)
      return if (time.isEmpty()) null else ({ TgxTrailingLabel(time) })
    }
  }

  private object Later : TgxPageHints {
    override fun kind(item: ListItem, view: View): TgxRowKind? =
      if (item.id == R.id.btn_xgramLaterItem && item.data is XgramLaterController.Row && view is SettingView) TgxRowKind.CHAT else null

    override fun leading(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val row = item.data as? XgramLaterController.Row ?: return null
      val tdlib = c.tdlib()
      val chatId = row.record.chatId
      return { TgxChatAvatar { avatar -> avatar.setChat(tdlib, chatId) } }
    }

    override fun text(c: ViewController<*>, item: ListItem, view: View): TgxRowText? {
      val page = c as? XgramLaterController ?: return null
      val row = item.data as? XgramLaterController.Row ?: return null
      val loading = page.xgramIsLoading(row)
      return TgxRowText(page.xgramTitleOf(row), page.xgramSubtitleOf(row), subtitleLines = 2, loading = loading)
    }

    override fun trailing(c: ViewController<*>, item: ListItem, view: View): (@Composable () -> Unit)? {
      val page = c as? XgramLaterController ?: return null
      val row = item.data as? XgramLaterController.Row ?: return null
      val badge = page.xgramBadgeOf(row)
      if (badge != XgramLaterController.BADGE_NONE) {
        val label = XgramLaterController.badgeText(badge)
        if (badge == XgramLaterController.BADGE_DUE) {
          return { TgxBadge(label, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) }
        }
        if (badge == XgramLaterController.BADGE_REPLIED) {
          return { TgxBadge(label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        return { TgxBadge(label, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) }
      }
      val time = page.xgramTrailingOf(row) ?: return null
      if (time.isEmpty()) {
        return null
      }
      return { TgxTrailingLabel(time) }
    }
  }
}
