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
package com.fahadali.xgram.topics;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.component.emoji.AnimatedEmojiDrawable;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.telegram.Tdlib;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.Destroyable;

/**
 * A topic's icon as a view of its own, for rows of a settings page: as in the topic list ({@link ForumTopicView}), bare
 * in Telegram X's design, in a circle with Expressive design.
 */
public final class TopicIconView extends View implements Destroyable {
  private static final float ICON_RATIO = .6f, EMOJI_RATIO = .65f;

  private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  @Nullable private ForumTopicIconDrawable icon;
  @Nullable private AnimatedEmojiDrawable emoji;
  private String name;
  private int color;
  private long emojiId;
  private boolean isGeneral, isAttached;

  public TopicIconView (Context context) {
    super(context);
  }

  public void setTopic (Tdlib tdlib, TdApi.ForumTopicInfo info) {
    final int color = info.icon != null ? info.icon.color : 0;
    if (icon == null || this.color != color || isGeneral != info.isGeneral || !StringUtils.equalsOrBothEmpty(name, info.name)) {
      this.name = info.name;
      this.color = color;
      this.isGeneral = info.isGeneral;
      icon = new ForumTopicIconDrawable(info);
      invalidate();
    }
    final long emojiId = info.icon != null && !info.isGeneral ? info.icon.customEmojiId : 0;
    if (this.emojiId == emojiId) {
      return;
    }
    destroyEmoji();
    this.emojiId = emojiId;
    if (emojiId == 0) {
      return;
    }
    tdlib.emoji().findOrRequest(emojiId, (entry, inPlace) -> {
      final Runnable act = () -> {
        if (this.emojiId != emojiId || emoji != null || entry.value == null) {
          return;
        }
        emoji = new AnimatedEmojiDrawable(this);
        emoji.setSticker(new TGStickerObj(tdlib, entry.value, null, entry.value.fullType), false);
        if (isAttached) {
          emoji.attach();
        }
        invalidate();
      };
      if (inPlace) {
        act.run();
      } else {
        tdlib.ui().post(act);
      }
    });
  }

  private void destroyEmoji () {
    if (emoji != null) {
      emoji.performDestroy();
      emoji = null;
      invalidate();
    }
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    isAttached = true;
    if (emoji != null) {
      emoji.attach();
    }
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    isAttached = false;
    if (emoji != null) {
      emoji.detach();
    }
  }

  @Override
  protected void onDraw (Canvas c) {
    final Drawable drawable = emoji != null ? emoji : icon;
    if (drawable == null) {
      return;
    }
    final int size = Math.min(getWidth(), getHeight());
    int iconSize = size;
    if (XgramExpressive.isEnabled()) {
      if (!isGeneral) { // the General topic's icon draws its own
        circlePaint.setColor(XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGHEST));
        c.drawCircle(getWidth() / 2f, getHeight() / 2f, size / 2f, circlePaint);
        iconSize = Math.round(size * (emoji != null ? EMOJI_RATIO : ICON_RATIO));
      }
    }
    final int left = (getWidth() - iconSize) / 2, top = (getHeight() - iconSize) / 2;
    drawable.setBounds(left, top, left + iconSize, top + iconSize);
    drawable.draw(c);
  }

  @Override
  public void performDestroy () {
    destroyEmoji();
    emojiId = 0;
  }
}
