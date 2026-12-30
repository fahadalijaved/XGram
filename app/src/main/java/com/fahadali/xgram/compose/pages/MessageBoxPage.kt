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

import android.text.Spanned
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import com.fahadali.xgram.XgramReorder
import com.fahadali.xgram.XgramSettingDeps
import com.fahadali.xgram.XgramSettings
import com.fahadali.xgram.appearance.XgramR5Lists
import com.fahadali.xgram.chats.XgramForwardOptions
import com.fahadali.xgram.chats.XgramInputButtonsController
import com.fahadali.xgram.chats.XgramShareFavorites
import com.fahadali.xgram.chats.XgramUndoDelete
import com.fahadali.xgram.chats.XgramUndoSend
import com.fahadali.xgram.compose.ChoiceSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramPage
import com.fahadali.xgram.compose.tgx.TgxSpans
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.layout.XgramKeyboard
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.unsorted.Settings

/**
 * Chats and messages > Message box and sending: the message box's buttons and what typing does, then how messages are
 * sent, then Undo send. The same rows as the classic page (XgramSettingsController.buildMessageBox).
 */
@Composable
fun MessageBoxPage() {
  val host = LocalXgramHost.current
  SettingsPage(title = str(R.string.XgramMessageBoxPage), pinnedHeight = MESSAGE_BOX_PREVIEW, pinned = { MessageBoxPreview() }) {
    val settings = XgramSettings.instance()

    header(R.string.XgramMessageBox)
    group {
      val hiddenButtons = XgramInputButtonsController.hiddenCount()
      value(
        R.id.btn_xgramInputButtons, s(R.string.XgramInputButtons),
        if (hiddenButtons > 0) s(R.string.XgramHiddenCount, hiddenButtons) else s(R.string.XgramAllShown)
      ) {
        host.openPage(XgramPage.INPUT_BUTTONS)
      }
      value(
        R.id.btn_xgramAttachTabs, s(R.string.XgramAttachTabs),
        s(if (com.fahadali.xgram.chats.XgramListMenu.ATTACH.hasOrder()) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
      ) {
        host.openPage(XgramPage.ATTACH_TABS)
      }
      switch(R.id.btn_xgramFloatingBox, s(R.string.XgramFloatingBox), s(R.string.XgramFloatingBoxSub), checked = settings.floatingBox()) {
        settings.setFloatingBox(it)
      }
      // Changes the voice and video button, which the buttons above can hide.
      val recordReason = XgramSettingDeps.tapToRecordReason()
      switch(
        R.id.btn_xgramTapToRecord, s(R.string.XgramTapToRecord),
        s(if (recordReason != 0) recordReason else R.string.XgramTapToRecordSub),
        checked = settings.tapToRecord(), enabled = recordReason == 0
      ) {
        settings.setTapToRecord(it)
      }
    }
    description(R.string.XgramTapToRecordInfo)
    group {
      // Enter to send, the only Enter control: Telegram X's Send with Enter is hidden, its old value carried over once
      // (XgramKeyboard.enterToSend). Auto sends when a hardware keyboard is attached.
      val enterToSend = XgramKeyboard.enterToSend()
      value(R.id.btn_xgramEnterToSend, s(R.string.XgramEnterToSend), XgramKeyboard.enterToSendName(enterToSend)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramEnterToSend),
            options = listOf(XgramSettings.ENTER_TO_SEND_AUTO, XgramSettings.ENTER_TO_SEND_ON, XgramSettings.ENTER_TO_SEND_OFF)
              .map { XgramKeyboard.enterToSendName(it) to it },
            selected = enterToSend
          ) { picked ->
            settings.setEnterToSend(picked)
          }
        )
      }
    }
    description(R.string.XgramEnterToSendInfo)
    group {
      switch(R.id.btn_xgramWordEmoji, s(R.string.XgramWordEmoji), s(R.string.XgramWordEmojiSub), checked = settings.wordEmoji()) {
        settings.setWordEmoji(it)
      }
      switch(R.id.btn_xgramMentionComma, s(R.string.XgramMentionComma), s(R.string.XgramMentionCommaSub), checked = settings.mentionComma()) {
        settings.setMentionComma(it)
      }
      // Swipe between emoji categories: a sideways swipe on the emoji panel's grid jumps a category (XgramEmojiCategorySwipe)
      switch(R.id.btn_xgramEmojiCategorySwipe, s(R.string.XgramEmojiCategorySwipe), s(R.string.XgramEmojiCategorySwipeSub), checked = settings.emojiCategorySwipe()) {
        settings.setEmojiCategorySwipe(it)
      }
      // Telegram X's two switches for typing (they were on Media, links and camera)
      switch(R.id.btn_hideChatKeyboard, XgramR5Lists.label(R.string.HideChatKeyboard), checked = Settings.instance().needHideChatKeyboardOnScroll()) {
        Settings.instance().setNeedHideChatKeyboardOnScroll(it)
      }
      switch(R.id.btn_markdown, XgramR5Lists.label(R.string.EditMarkdown), checked = Settings.instance().getNewSetting(Settings.SETTING_FLAG_EDIT_MARKDOWN)) {
        Settings.instance().setNewSetting(Settings.SETTING_FLAG_EDIT_MARKDOWN, it)
      }
    }
    val markdownHint = com.fahadali.xgram.XgramUi.markdownHint(host.controller)
    description(if (markdownHint is Spanned) TgxSpans.styled(markdownHint) else AnnotatedString(markdownHint.toString()), "editMarkdown")

    header(R.string.XgramHeaderSending)
    group {
      switch(R.id.btn_xgramPhotosHd, s(R.string.XgramPhotosHd), s(R.string.XgramPhotosHdSub), checked = settings.photosHd()) {
        settings.setPhotosHd(it)
      }
      // Off: a video without sound is sent as a video (official Telegram); on: as a GIF when short (Telegram X)
      switch(R.id.btn_xgramSilentVideoGif, s(R.string.XgramSilentVideoGif), s(R.string.XgramSilentVideoGifSub), checked = settings.silentVideosAsGifs()) {
        settings.setSilentVideosAsGifs(it)
      }
      // Telegram X's: send several photos and videos as an album, or not, as last time (it was on Media, links and camera)
      switch(R.id.btn_mosaic, XgramR5Lists.label(R.string.RememberAlbumSetting), checked = Settings.instance().rememberAlbumSetting()) {
        Settings.instance().setRememberAlbumSetting(it)
      }
      switch(R.id.btn_xgramNoLinkPreviews, s(R.string.XgramNoLinkPreviews), s(R.string.XgramNoLinkPreviewsSub), checked = settings.noLinkPreviews()) {
        settings.setNoLinkPreviews(it)
      }
      switch(R.id.btn_xgramStayOnSend, s(R.string.XgramStayOnSend), s(R.string.XgramStayOnSendSub), checked = settings.stayOnSend()) {
        settings.setStayOnSend(it)
      }
    }

    // Ask before sending: no header, each row says it
    group {
      switch(R.id.btn_xgramAskSendStickers, s(R.string.XgramAskStickers), s(R.string.XgramAskSub), checked = settings.askSendStickers()) {
        settings.setAskSendStickers(it)
      }
      switch(R.id.btn_xgramAskSendGifs, s(R.string.XgramAskGifs), s(R.string.XgramAskSub), checked = settings.askSendGifs()) {
        settings.setAskSendGifs(it)
      }
      // No question: letting go opens the preview a recording can have (RecordAudioVideoController.finishRecording)
      switch(R.id.btn_xgramAskSendVoice, s(R.string.XgramAskVoice), s(R.string.XgramAskVoiceSub), checked = settings.askSendVoice()) {
        settings.setAskSendVoice(it)
      }
    }

    // No header: the first row is called Undo send
    group {
      // Undo send: how long a message waits; voice and video messages only wait while it is on.
      val delay = settings.undoSendSeconds()
      value(R.id.btn_xgramUndoSend, s(R.string.XgramUndoSend), XgramUndoSend.delayName(delay)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramUndoSend),
            info = s(R.string.XgramUndoSendChoiceInfo),
            options = XgramSettings.UNDO_SEND_SECONDS.map { XgramUndoSend.delayName(it) to it },
            selected = delay
          ) { picked ->
            settings.setUndoSendSeconds(picked)
          }
        )
      }
      // Faded bubbles in the chat, and only the newest waiting: only read while Undo send is on.
      val optionsReason = XgramSettingDeps.undoSendOptionsReason()
      switch(
        R.id.btn_xgramUndoSendBubbles, s(R.string.XgramUndoSendBubbles),
        s(if (optionsReason != 0) optionsReason else R.string.XgramUndoSendBubblesSub),
        checked = settings.undoSendBubbles(), enabled = optionsReason == 0
      ) {
        settings.setUndoSendBubbles(it)
      }
      switch(
        R.id.btn_xgramUndoSendNewest, s(R.string.XgramUndoSendNewest),
        s(if (optionsReason != 0) optionsReason else R.string.XgramUndoSendNewestSub),
        checked = settings.undoSendNewestOnly(), enabled = optionsReason == 0
      ) {
        settings.setUndoSendNewestOnly(it)
      }
      val voiceReason = XgramSettingDeps.undoSendVoiceReason()
      switch(
        R.id.btn_xgramUndoSendVoice, s(R.string.XgramUndoSendVoice),
        s(if (voiceReason != 0) voiceReason else R.string.XgramUndoSendVoiceSub),
        checked = settings.undoSendVoice(), enabled = voiceReason == 0
      ) {
        settings.setUndoSendVoice(it)
      }
    }
    description(R.string.XgramUndoSendInfo)

    header(R.string.XgramHeaderForwardDelete)
    group {
      // Sender in forwards: whether the forward sheet starts with Show sender or Hide sender, or as the last forward did
      val forwardSender = settings.forwardSender()
      value(R.id.btn_xgramForwardSender, s(R.string.XgramFwdSetting), XgramForwardOptions.defaultName(forwardSender)) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramFwdSetting),
            info = s(R.string.XgramFwdSettingInfo),
            options = XgramForwardOptions.DEFAULTS.map { XgramForwardOptions.defaultName(it) to it },
            selected = forwardSender
          ) { picked ->
            settings.setForwardSender(picked)
          }
        )
      }
      // The first chats of the share sheet
      val favorites = XgramShareFavorites.shown(host.tdlib).size
      value(R.id.btn_xgramFavoriteChats, s(R.string.XgramFavoriteChats), if (favorites > 0) Lang.plural(R.string.xChats, favorites.toLong()) else s(R.string.XgramNone)) {
        host.openPage(XgramPage.FAVORITE_CHATS)
      }
      // What holding Send shows in the share sheet, in the user's order
      value(
        R.id.btn_xgramShareOptions, s(R.string.XgramShareOptions),
        s(if (XgramReorder.hasOrder(XgramReorder.SHARE_OPTIONS)) R.string.XgramOrderCustom else R.string.XgramOrderDefault)
      ) {
        host.openPage(XgramPage.SHARE_OPTIONS)
      }
      switch(
        R.id.btn_xgramDeleteForEveryone, s(R.string.XgramDeleteForEveryone), s(R.string.XgramCheckedByDefault),
        checked = settings.deleteForEveryoneByDefault()
      ) {
        settings.setDeleteForEveryoneByDefault(it)
      }
      value(R.id.btn_xgramUndoDelete, s(R.string.XgramUndoDelete), XgramUndoDelete.name(settings.undoDelete()).toString()) {
        host.choose(
          ChoiceSpec(
            title = s(R.string.XgramUndoDelete),
            info = s(R.string.XgramUndoDeleteInfo),
            options = (0..2).map { XgramUndoDelete.name(it).toString() to it },
            selected = settings.undoDelete()
          ) { picked ->
            settings.setUndoDelete(picked)
          }
        )
      }
    }
  }
}
