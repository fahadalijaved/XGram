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

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.component.chat.MediaPreview;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.loader.ComplexReceiver;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.util.DrawableProvider;

import tgx.td.ChatId;
import tgx.td.Td;

/**
 * XGram: the last message's photo or video as a small picture in the chat list, in the place of its icon, like official
 * Telegram, and in the list of a group's topics. Chat list, Photo previews.
 */
public final class XgramChatThumb {
  private static final float SIZE_DP = 20f, GAP_DP = 6f, RADIUS_DP = 4f;

  private final MediaPreview preview;
  private final boolean isVideo;

  private XgramChatThumb (MediaPreview preview, boolean isVideo) {
    this.preview = preview;
    this.isVideo = isVideo;
  }

  public static int size () {
    return Screen.dp(SIZE_DP);
  }

  /** How far the text of the first line moves. */
  public static int slot () {
    return Screen.dp(SIZE_DP) + Screen.dp(GAP_DP);
  }

  /**
   * Null when the row keeps its icon: anything but a photo, video, GIF or round video, and whatever isn't shown before it
   * is opened (view once, spoilers, sensitive content, secret chats). {@code preview} is what the row says: a chat locked
   * with a passcode or a hidden message has another icon there.
   */
  public static @Nullable XgramChatThumb valueOf (@NonNull Tdlib tdlib, @Nullable TdApi.Message message, @NonNull ContentPreview preview) {
    if (message == null || preview.emoji == null || !isMedia(preview.emoji) || ChatId.isSecret(message.chatId) || !XgramSettings.instance().chatListThumbs()) {
      return null;
    }
    final Tdlib.Album album = preview.getAlbum();
    final TdApi.Message shown = album != null && !album.messages.isEmpty() ? album.messages.get(album.messages.size() - 1) : message;
    if (Td.hasRestriction(shown.restrictionInfo, !tdlib.ignoreSensitiveContentRestrictions())) {
      return null;
    }
    final boolean hidden, isVideo;
    if (shown.content instanceof TdApi.MessagePhoto) {
      final TdApi.MessagePhoto photo = (TdApi.MessagePhoto) shown.content;
      hidden = photo.isSecret || photo.hasSpoiler;
      isVideo = false;
    } else if (shown.content instanceof TdApi.MessageVideo) {
      final TdApi.MessageVideo video = (TdApi.MessageVideo) shown.content;
      hidden = video.isSecret || video.hasSpoiler;
      isVideo = true;
    } else if (shown.content instanceof TdApi.MessageAnimation) {
      final TdApi.MessageAnimation animation = (TdApi.MessageAnimation) shown.content;
      hidden = animation.isSecret || animation.hasSpoiler;
      isVideo = false;
    } else if (shown.content instanceof TdApi.MessageVideoNote) {
      hidden = ((TdApi.MessageVideoNote) shown.content).isSecret;
      isVideo = true;
    } else {
      return null;
    }
    final MediaPreview media = hidden ? null : MediaPreview.valueOf(tdlib, shown, null, size(), Screen.dp(RADIUS_DP));
    return media != null ? new XgramChatThumb(media, isVideo) : null;
  }

  private static boolean isMedia (ContentPreview.Emoji emoji) {
    return emoji == ContentPreview.EMOJI_PHOTO || emoji == ContentPreview.EMOJI_VIDEO || emoji == ContentPreview.EMOJI_GIF || emoji == ContentPreview.EMOJI_ROUND_VIDEO ||
      emoji == ContentPreview.EMOJI_ALBUM_PHOTOS || emoji == ContentPreview.EMOJI_ALBUM_VIDEOS || emoji == ContentPreview.EMOJI_ALBUM_MEDIA;
  }

  public void request (@NonNull ComplexReceiver receiver) {
    preview.requestFiles(receiver, false);
  }

  private static Path play;
  private static Paint playPaint, scrimPaint;

  /** UI thread. {@code x}, {@code y}: its top left corner, already mirrored for right to left. */
  public <T extends View & DrawableProvider> void draw (@NonNull T view, @NonNull Canvas c, @NonNull ComplexReceiver receiver, int x, int y, float alpha) {
    preview.draw(view, c, receiver, x, y, alpha);
    if (!isVideo) {
      return;
    }
    if (play == null) {
      final float w = Screen.dp(7f), h = Screen.dp(8f);
      play = new Path(); // its weight in the middle, not its box
      play.moveTo(-w / 3f, -h / 2f);
      play.lineTo(w * 2f / 3f, 0f);
      play.lineTo(-w / 3f, h / 2f);
      play.close();
      playPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
      playPaint.setColor(0xffffffff);
      scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
      scrimPaint.setColor(0xff000000);
    }
    final float half = size() / 2f;
    scrimPaint.setAlpha(Math.round(0x66 * alpha));
    c.drawCircle(x + half, y + half, Screen.dp(7f), scrimPaint);
    playPaint.setAlpha(Math.round(0xff * alpha));
    c.save();
    c.translate(x + half, y + half);
    c.drawPath(play, playPaint);
    c.restore();
  }
}
