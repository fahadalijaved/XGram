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

import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.chat.WallpaperView;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccentColor;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.ui.ShareController;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.FileUtils;
import tgx.td.ChatId;
import tgx.td.Td;

/**
 * Messages as an image (exteraGram): the selected messages drawn as one picture, as bubbles on the chat's wallpaper,
 * to send to a chat as a photo, share or save. Names, times and the text itself can be hidden first.
 *
 * The picture is drawn here, not by capturing the chat's message views: off-screen messages have no view, and the
 * views carry the selection marks. Text, captions, photos, videos (their cover), stickers and a short label for any
 * other content (voice message, file, poll…) are drawn, in the chat's bubble colors and corners.
 */
public final class XgramMessagesImage {
  private XgramMessagesImage () { }

  /** At most this many messages go in one picture. */
  public static final int MAX_MESSAGES = 30;
  /** Telegram photos may be up to 10000 px wide and tall together: the picture stays under it. */
  private static final int MAX_HEIGHT_PX = 8000;
  private static final String DIR = "xgram_msg_image";

  /** Whether the message may become part of a picture: its content may be saved, not a secret chat or an ad. */
  public static boolean canUse (@Nullable TGMessage msg) {
    return msg != null && !msg.isSponsoredMessage() && msg.canBeSaved() && !ChatId.isSecret(msg.getChatId());
  }

  /** Whether all of these may become a picture. */
  public static boolean canUse (@Nullable List<TGMessage> messages) {
    if (messages == null || messages.isEmpty()) {
      return false;
    }
    for (TGMessage msg : messages) {
      if (!canUse(msg)) {
        return false;
      }
    }
    return true;
  }

  // Data

  private static final class Visual {
    @Nullable TdApi.File file;
    @Nullable TdApi.Minithumbnail mini;
    int width, height;
    boolean video;
    @Nullable Bitmap bitmap;
  }

  private static final class Item {
    int date;
    boolean out;
    long senderKey;
    @Nullable String name;
    int nameColor;
    @Nullable CharSequence text;
    @Nullable String label;
    final List<Visual> visuals = new ArrayList<>();
    boolean sticker;
    String time = "";
  }

  private static final class Colors {
    int bubbleIn, bubbleOut, textIn, textOut, timeIn, timeOut, linkIn, linkOut, dateBack, dateText, authorIn, fallbackBack;
    float radius, mergeRadius;
  }

  private static final class Options {
    final boolean hideNames, hideTimes, hideText;

    Options (boolean hideNames, boolean hideTimes, boolean hideText) {
      this.hideNames = hideNames;
      this.hideTimes = hideTimes;
      this.hideText = hideText;
    }
  }

  private static long senderKey (@Nullable TdApi.MessageSender sender) {
    if (sender instanceof TdApi.MessageSenderUser) {
      return ((TdApi.MessageSenderUser) sender).userId;
    } else if (sender instanceof TdApi.MessageSenderChat) {
      return ((TdApi.MessageSenderChat) sender).chatId;
    }
    return 0;
  }

  @Nullable
  private static Visual visualOf (TdApi.MessageContent content) {
    Visual v = new Visual();
    if (content instanceof TdApi.MessagePhoto) {
      TdApi.MessagePhoto photo = (TdApi.MessagePhoto) content;
      if (photo.photo == null) {
        return null;
      }
      v.mini = photo.photo.minithumbnail;
      TdApi.PhotoSize best = null;
      for (TdApi.PhotoSize size : photo.photo.sizes) {
        if (best == null || (Math.max(size.width, size.height) <= 1280 && size.width > best.width)) {
          best = size;
        }
      }
      if (best != null) {
        v.width = best.width;
        v.height = best.height;
        if (!photo.hasSpoiler && !photo.isSecret) {
          v.file = best.photo;
        }
      }
      if (photo.isSecret) {
        return null;
      }
    } else if (content instanceof TdApi.MessageVideo) {
      TdApi.MessageVideo video = (TdApi.MessageVideo) content;
      if (video.isSecret || video.video == null) {
        return null;
      }
      v.video = true;
      v.mini = video.video.minithumbnail;
      v.width = video.video.width;
      v.height = video.video.height;
      if (!video.hasSpoiler && video.video.thumbnail != null) {
        v.file = video.video.thumbnail.file;
      }
    } else if (content instanceof TdApi.MessageAnimation) {
      TdApi.MessageAnimation animation = (TdApi.MessageAnimation) content;
      if (animation.isSecret || animation.animation == null) {
        return null;
      }
      v.mini = animation.animation.minithumbnail;
      v.width = animation.animation.width;
      v.height = animation.animation.height;
      if (!animation.hasSpoiler && animation.animation.thumbnail != null) {
        v.file = animation.animation.thumbnail.file;
      }
    } else if (content instanceof TdApi.MessageSticker) {
      TdApi.Sticker sticker = ((TdApi.MessageSticker) content).sticker;
      if (sticker == null) {
        return null;
      }
      v.width = sticker.width;
      v.height = sticker.height;
      if (sticker.format instanceof TdApi.StickerFormatWebp) {
        v.file = sticker.sticker;
      } else if (sticker.thumbnail != null) {
        v.file = sticker.thumbnail.file;
      }
    } else {
      return null;
    }
    if (v.width <= 0 || v.height <= 0) {
      v.width = v.height = 512;
    }
    return v;
  }

  private static boolean isVisualContent (TdApi.MessageContent content) {
    return content instanceof TdApi.MessagePhoto || content instanceof TdApi.MessageVideo ||
      content instanceof TdApi.MessageAnimation || content instanceof TdApi.MessageSticker;
  }

  private static boolean isTextContent (TdApi.MessageContent content) {
    return content instanceof TdApi.MessageText;
  }

  private static List<Item> collect (Tdlib tdlib, List<TGMessage> messages) {
    List<Item> items = new ArrayList<>();
    for (TGMessage msg : messages) {
      TdApi.Message[] all = msg.getAllMessages();
      if (all == null || all.length == 0) {
        continue;
      }
      TdApi.Message first = all[0];
      long chatId = msg.getChatId();
      Item item = new Item();
      item.date = first.date;
      item.out = first.isOutgoing && !first.isChannelPost;
      item.senderKey = senderKey(first.senderId);
      item.time = Lang.time(first.date, TimeUnit.SECONDS);
      if (!item.out && ChatId.isMultiChat(chatId) && !tdlib.isChannel(chatId)) {
        item.name = tdlib.messageAuthor(first);
        TdlibAccentColor accent = first.senderId != null ? tdlib.senderAccentColor(first.senderId) : null;
        item.nameColor = accent != null ? accent.getNameColor() : 0;
      }
      String label = null;
      for (TdApi.Message message : all) {
        if (message.content == null) {
          continue;
        }
        if (item.text == null) {
          TdApi.FormattedText text = Td.textOrCaption(message.content);
          if (text != null && !TextUtils.isEmpty(text.text)) {
            item.text = TD.toCharSequence(text, TD.TextEntityOption.ALLOW_INTERNAL, false); // spoilers stay hidden
          }
        }
        if (isVisualContent(message.content)) {
          Visual visual = visualOf(message.content);
          if (visual != null) {
            item.visuals.add(visual);
            item.sticker = message.content instanceof TdApi.MessageSticker;
            continue;
          }
        }
        if (label == null && !isTextContent(message.content)) {
          try {
            label = ContentPreview.getChatListPreview(tdlib, chatId, message, false).buildText(true);
          } catch (Throwable ignored) {
            label = null;
          }
          if (label != null && item.text != null && label.contentEquals(item.text)) {
            label = null; // the preview of a captioned file is its caption
          }
        }
      }
      if (item.visuals.size() > 4) {
        item.visuals.subList(4, item.visuals.size()).clear(); // an album: its first four
      }
      if (item.sticker && item.visuals.size() == 1) {
        item.text = null;
      } else {
        item.sticker = false;
      }
      item.label = label;
      if (item.text == null && item.label == null && item.visuals.isEmpty()) {
        continue;
      }
      items.add(item);
    }
    return items;
  }

  /** Downloads what isn't here yet (up to a few seconds in all) and decodes each picture. Background thread. */
  private static void loadVisuals (Tdlib tdlib, List<Item> items, int maxSide) {
    long deadline = System.currentTimeMillis() + 8000;
    for (Item item : items) {
      for (Visual v : item.visuals) {
        TdApi.File file = v.file;
        if (file != null && !(file.local != null && file.local.isDownloadingCompleted) && file.id != 0) {
          long left = deadline - System.currentTimeMillis();
          if (left > 0) {
            final TdApi.File[] result = {null};
            final CountDownLatch latch = new CountDownLatch(1);
            tdlib.send(new TdApi.DownloadFile(file.id, 16, 0, 0, true), (downloaded, error) -> {
              result[0] = downloaded;
              latch.countDown();
            });
            try {
              latch.await(left, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) { }
            if (result[0] != null) {
              file = result[0];
            }
          }
        }
        Bitmap bitmap = null;
        if (file != null && file.local != null && file.local.isDownloadingCompleted && !TextUtils.isEmpty(file.local.path)) {
          bitmap = decodeFile(file.local.path, maxSide);
        }
        if (bitmap == null && v.mini != null && v.mini.data != null && v.mini.data.length > 0) {
          try {
            bitmap = BitmapFactory.decodeByteArray(v.mini.data, 0, v.mini.data.length);
          } catch (Throwable ignored) { }
        }
        v.bitmap = bitmap;
      }
    }
  }

  @Nullable
  private static Bitmap decodeFile (String path, int maxSide) {
    try {
      BitmapFactory.Options bounds = new BitmapFactory.Options();
      bounds.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(path, bounds);
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return null;
      }
      int sample = 1;
      while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) {
        sample *= 2;
      }
      BitmapFactory.Options options = new BitmapFactory.Options();
      options.inSampleSize = sample;
      return BitmapFactory.decodeFile(path, options);
    } catch (Throwable t) {
      return null;
    }
  }

  // Drawing

  private static final class Block {
    Item item;
    boolean dateAbove;
    String dateText;
    boolean groupTop, groupBottom;
    @Nullable StaticLayout layout;
    int bubbleWidth, bubbleHeight;
    int nameHeight, mediaHeight, labelHeight, textHeight, timeHeight;
    boolean timeInline;
    int top;
  }

  private static final class Picture {
    final Bitmap bitmap;
    final int cut;

    Picture (Bitmap bitmap, int cut) {
      this.bitmap = bitmap;
      this.cut = cut;
    }
  }

  private static StaticLayout makeLayout (CharSequence text, TextPaint paint, int width) {
    width = Math.max(1, width);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .build();
    }
    //noinspection deprecation
    return new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
  }

  private static int layoutWidth (StaticLayout layout) {
    float max = 0;
    for (int i = 0; i < layout.getLineCount(); i++) {
      max = Math.max(max, layout.getLineWidth(i));
    }
    return (int) Math.ceil(max);
  }

  private static boolean sameDay (int a, int b) {
    Calendar ca = Calendar.getInstance(), cb = Calendar.getInstance();
    ca.setTimeInMillis(a * 1000L);
    cb.setTimeInMillis(b * 1000L);
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
  }

  /** The picture of {@code items}, {@code width} px wide. Any thread. */
  private static Picture render (List<Item> items, @Nullable Bitmap wallpaper, Colors colors, Options o, int width) {
    final int sidePad = Screen.dp(10f), topPad = Screen.dp(12f);
    final int padH = Screen.dp(10f), padV = Screen.dp(7f);
    final int groupGap = Screen.dp(2f), gap = Screen.dp(8f);
    final int maxBubble = Math.round((width - sidePad * 2) * 0.82f);
    final int maxContent = maxBubble - padH * 2;
    final int stickerSide = Screen.dp(150f);

    final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    textPaint.setTextSize(Screen.dp(Settings.instance().getChatFontSize()));
    final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    namePaint.setTextSize(Screen.dp(14f));
    namePaint.setTypeface(Typeface.DEFAULT_BOLD);
    final TextPaint timePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    timePaint.setTextSize(Screen.dp(11.5f));
    final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    labelPaint.setTextSize(Screen.dp(14f));
    final TextPaint datePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    datePaint.setTextSize(Screen.dp(13f));
    datePaint.setTypeface(Typeface.DEFAULT_BOLD);
    final int dateHeight = Screen.dp(26f), dateGap = Screen.dp(8f);

    // Measure
    List<Block> blocks = new ArrayList<>();
    int y = topPad;
    int cut = 0;
    Block previous = null;
    for (int i = 0; i < items.size(); i++) {
      Item item = items.get(i);
      Block b = new Block();
      b.item = item;
      b.dateAbove = !o.hideTimes && (previous == null || !sameDay(previous.item.date, item.date));
      if (b.dateAbove) {
        b.dateText = Lang.getDate(item.date, TimeUnit.SECONDS);
      }
      b.groupTop = previous == null || b.dateAbove || previous.item.out != item.out || previous.item.senderKey != item.senderKey;
      boolean showName = !o.hideNames && item.name != null && b.groupTop && !item.sticker;

      int contentWidth = 0;
      if (showName) {
        b.nameHeight = (int) Math.ceil(namePaint.getFontSpacing()) + Screen.dp(2f);
        contentWidth = Math.min(maxContent, (int) Math.ceil(namePaint.measureText(item.name)));
      }
      int mediaWidth = 0;
      if (!item.visuals.isEmpty()) {
        if (item.sticker) {
          Visual v = item.visuals.get(0);
          float scale = Math.min(stickerSide / (float) v.width, stickerSide / (float) v.height);
          mediaWidth = Math.round(v.width * scale);
          b.mediaHeight = Math.round(v.height * scale);
        } else if (item.visuals.size() == 1) {
          Visual v = item.visuals.get(0);
          mediaWidth = maxBubble;
          b.mediaHeight = Math.min(Math.round(maxBubble * (v.height / (float) v.width)), Math.round(maxBubble * 1.25f));
          b.mediaHeight = Math.max(b.mediaHeight, Screen.dp(80f));
        } else {
          mediaWidth = maxBubble;
          int rows = (item.visuals.size() + 1) / 2;
          b.mediaHeight = rows * (maxBubble / 2);
        }
      }
      int labelWidth = 0;
      if (item.label != null) {
        b.labelHeight = (int) Math.ceil(labelPaint.getFontSpacing());
        labelWidth = Math.min(maxContent, (int) Math.ceil(labelPaint.measureText(item.label)));
        contentWidth = Math.max(contentWidth, labelWidth);
      }
      int timeWidth = o.hideTimes ? 0 : (int) Math.ceil(timePaint.measureText(item.time));
      int timeGap = Screen.dp(8f);
      if (item.text != null) {
        StaticLayout layout = makeLayout(item.text, textPaint, maxContent);
        int used = layoutWidth(layout);
        layout = makeLayout(item.text, textPaint, Math.max(used, 1));
        b.layout = layout;
        b.textHeight = layout.getHeight();
        contentWidth = Math.max(contentWidth, used);
        if (timeWidth > 0) {
          float last = layout.getLineWidth(layout.getLineCount() - 1);
          boolean rtl = layout.getParagraphDirection(layout.getLineCount() - 1) == Layout.DIR_RIGHT_TO_LEFT;
          if (!rtl && last + timeGap + timeWidth <= maxContent) {
            b.timeInline = true;
            contentWidth = Math.max(contentWidth, (int) Math.ceil(last) + timeGap + timeWidth);
          }
        }
      }
      if (timeWidth > 0 && !b.timeInline && !item.sticker) {
        b.timeHeight = (int) Math.ceil(timePaint.getFontSpacing());
        contentWidth = Math.max(contentWidth, timeWidth);
      }
      if (item.sticker) {
        b.bubbleWidth = mediaWidth;
        b.bubbleHeight = b.mediaHeight + (timeWidth > 0 ? Screen.dp(22f) : 0);
      } else {
        b.bubbleWidth = Math.max(contentWidth + padH * 2, mediaWidth);
        boolean onlyMedia = b.mediaHeight > 0 && b.nameHeight == 0 && b.labelHeight == 0 && b.textHeight == 0;
        int h = 0;
        if (b.nameHeight > 0) {
          h += padV + b.nameHeight;
        }
        if (b.mediaHeight > 0) {
          h += (h == 0 ? 0 : Screen.dp(4f)) + b.mediaHeight;
        }
        if (b.labelHeight > 0 || b.textHeight > 0 || b.timeHeight > 0) {
          h += padV;
          h += b.labelHeight + (b.labelHeight > 0 && b.textHeight > 0 ? Screen.dp(4f) : 0) + b.textHeight;
          if (onlyMedia) {
            // the time goes over the media
          } else {
            h += b.timeHeight;
          }
          h += padV;
        } else if (b.mediaHeight == 0) {
          h += padV * 2;
        }
        if (onlyMedia && timeWidth > 0) {
          h -= padV * 2 + b.timeHeight; // the time pill sits on the photo
          b.timeHeight = 0;
        }
        b.bubbleHeight = h;
      }

      int add = (previous == null ? 0 : (b.groupTop ? gap : groupGap)) + (b.dateAbove ? dateHeight + dateGap + (previous == null ? 0 : gap) : 0) + b.bubbleHeight;
      if (y + add + topPad > MAX_HEIGHT_PX && !blocks.isEmpty()) {
        cut = items.size() - i;
        break;
      }
      y += add;
      b.top = y - b.bubbleHeight;
      if (previous != null) {
        previous.groupBottom = b.groupTop;
      }
      blocks.add(b);
      previous = b;
    }
    if (previous != null) {
      previous.groupBottom = true;
    }
    final int height = Math.max(y + topPad, Screen.dp(80f));

    // Draw
    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bitmap);
    drawWallpaper(c, wallpaper, colors.fallbackBack, width, height);

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF rect = new RectF();
    final Path path = new Path();
    final boolean rtlUi = Lang.rtl();

    for (Block b : blocks) {
      Item item = b.item;
      if (b.dateAbove) {
        float dw = datePaint.measureText(b.dateText) + Screen.dp(20f);
        float dt = b.top - dateGap - dateHeight;
        rect.set((width - dw) / 2f, dt, (width + dw) / 2f, dt + dateHeight);
        fill.setColor(colors.dateBack);
        c.drawRoundRect(rect, dateHeight / 2f, dateHeight / 2f, fill);
        datePaint.setColor(colors.dateText);
        Paint.FontMetrics fm = datePaint.getFontMetrics();
        c.drawText(b.dateText, rect.left + Screen.dp(10f), rect.centerY() - (fm.ascent + fm.descent) / 2f, datePaint);
      }

      boolean right = item.out != rtlUi;
      float left = right ? width - sidePad - b.bubbleWidth : sidePad;
      float top = b.top;
      rect.set(left, top, left + b.bubbleWidth, top + b.bubbleHeight);

      int textColor = item.out ? colors.textOut : colors.textIn;
      int timeColor = item.out ? colors.timeOut : colors.timeIn;
      int linkColor = item.out ? colors.linkOut : colors.linkIn;

      float big = colors.radius, small = colors.mergeRadius;
      // Corners on the sender's side merge with the bubbles above and below, as in the chat
      float tl = big, tr = big, br = big, bl = big;
      if (right) {
        tr = b.groupTop ? big : small;
        br = b.groupBottom ? big : small;
      } else {
        tl = b.groupTop ? big : small;
        bl = b.groupBottom ? big : small;
      }
      path.reset();
      path.addRoundRect(rect, new float[] {tl, tl, tr, tr, br, br, bl, bl}, Path.Direction.CW);

      if (item.sticker) {
        Visual v = item.visuals.get(0);
        RectF media = new RectF(rect.left, rect.top, rect.left + b.bubbleWidth, rect.top + b.mediaHeight);
        if (v.bitmap != null) {
          c.drawBitmap(v.bitmap, null, media, image);
        } else {
          fill.setColor(colors.dateBack);
          c.drawRoundRect(media, Screen.dp(12f), Screen.dp(12f), fill);
        }
        if (!o.hideTimes) {
          drawTimePill(c, item.time, timePaint, right ? rect.right : rect.left + timePaint.measureText(item.time) + Screen.dp(12f), rect.bottom - Screen.dp(2f), colors);
        }
        continue;
      }

      fill.setColor(item.out ? colors.bubbleOut : colors.bubbleIn);
      c.drawPath(path, fill);

      c.save();
      c.clipPath(path);
      float cy = top;
      float cx = rect.left + padH;
      if (b.nameHeight > 0) {
        cy += padV;
        namePaint.setColor(item.nameColor != 0 ? item.nameColor : colors.authorIn);
        CharSequence name = TextUtils.ellipsize(item.name, namePaint, rect.width() - padH * 2, TextUtils.TruncateAt.END);
        c.drawText(name, 0, name.length(), cx, cy - namePaint.getFontMetrics().ascent, namePaint);
        cy += b.nameHeight;
      }
      if (b.mediaHeight > 0) {
        if (cy > top) {
          cy += Screen.dp(4f);
        }
        drawMedia(c, item, rect.left, cy, rect.width(), b.mediaHeight, image, fill, colors);
        cy += b.mediaHeight;
        if (b.labelHeight == 0 && b.textHeight == 0 && b.timeHeight == 0 && !o.hideTimes) {
          drawTimePill(c, item.time, timePaint, rect.right - Screen.dp(6f), rect.bottom - Screen.dp(6f), colors);
        }
      }
      if (b.labelHeight > 0 || b.textHeight > 0 || b.timeHeight > 0) {
        cy += padV;
        if (b.labelHeight > 0) {
          labelPaint.setColor(linkColor);
          CharSequence label = TextUtils.ellipsize(item.label, labelPaint, rect.width() - padH * 2, TextUtils.TruncateAt.END);
          c.drawText(label, 0, label.length(), cx, cy - labelPaint.getFontMetrics().ascent, labelPaint);
          cy += b.labelHeight + (b.textHeight > 0 ? Screen.dp(4f) : 0);
        }
        if (b.layout != null) {
          if (o.hideText) {
            drawTextBars(c, b.layout, cx, cy, textColor, fill);
          } else {
            textPaint.setColor(textColor);
            textPaint.linkColor = linkColor;
            c.save();
            c.translate(cx, cy);
            b.layout.draw(c);
            c.restore();
          }
          cy += b.textHeight;
        }
        if (!o.hideTimes) {
          timePaint.setColor(timeColor);
          float tw = timePaint.measureText(item.time);
          float baseline = b.timeInline ? cy - timePaint.getFontMetrics().descent : cy - timePaint.getFontMetrics().ascent;
          c.drawText(item.time, rect.right - padH - tw, baseline, timePaint);
        }
      }
      c.restore();
    }
    return new Picture(bitmap, cut);
  }

  private static void drawWallpaper (Canvas c, @Nullable Bitmap wallpaper, int fallback, int width, int height) {
    c.drawColor(fallback);
    if (wallpaper == null || wallpaper.isRecycled() || wallpaper.getWidth() == 0) {
      return;
    }
    // Scaled to the picture's width; a taller picture continues it mirrored, so there is no seam
    float scale = width / (float) wallpaper.getWidth();
    BitmapShader shader = new BitmapShader(wallpaper, Shader.TileMode.CLAMP, Shader.TileMode.MIRROR);
    Matrix matrix = new Matrix();
    matrix.setScale(scale, scale);
    shader.setLocalMatrix(matrix);
    Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    paint.setShader(shader);
    c.drawRect(0, 0, width, height, paint);
  }

  private static void drawMedia (Canvas c, Item item, float left, float top, float width, float height, Paint image, Paint fill, Colors colors) {
    int count = item.visuals.size();
    int columns = count == 1 ? 1 : 2;
    int rows = (count + columns - 1) / columns;
    float cellW = width / columns, cellH = height / rows;
    float spacing = count > 1 ? Screen.dp(1f) : 0;
    for (int i = 0; i < count; i++) {
      Visual v = item.visuals.get(i);
      int col = i % columns, row = i / columns;
      float l = left + col * cellW, t = top + row * cellH;
      float cw = cellW, ch = cellH;
      if (count == 3 && i == 2) {
        cw = width; // the third one fills the last row
      }
      RectF dst = new RectF(l + (col > 0 ? spacing : 0), t + (row > 0 ? spacing : 0), l + cw, t + ch);
      if (v.bitmap != null) {
        Rect src = centerCrop(v.bitmap.getWidth(), v.bitmap.getHeight(), dst.width(), dst.height());
        c.drawBitmap(v.bitmap, src, dst, image);
      } else {
        fill.setColor(colors.dateBack);
        c.drawRect(dst, fill);
      }
      if (v.video) {
        float r = Screen.dp(22f);
        fill.setColor(0x80000000);
        c.drawCircle(dst.centerX(), dst.centerY(), r, fill);
        Path play = new Path();
        float s = Screen.dp(8f);
        play.moveTo(dst.centerX() - s * 0.7f, dst.centerY() - s);
        play.lineTo(dst.centerX() + s, dst.centerY());
        play.lineTo(dst.centerX() - s * 0.7f, dst.centerY() + s);
        play.close();
        fill.setColor(0xffffffff);
        c.drawPath(play, fill);
      }
    }
  }

  private static Rect centerCrop (int bw, int bh, float dw, float dh) {
    float scale = Math.max(dw / bw, dh / bh);
    int sw = Math.max(1, Math.round(dw / scale)), sh = Math.max(1, Math.round(dh / scale));
    int sl = (bw - sw) / 2, st = (bh - sh) / 2;
    return new Rect(sl, st, sl + sw, st + sh);
  }

  private static void drawTimePill (Canvas c, String time, TextPaint paint, float right, float bottom, Colors colors) {
    float tw = paint.measureText(time);
    float h = Screen.dp(20f);
    RectF pill = new RectF(right - tw - Screen.dp(12f), bottom - h, right, bottom);
    Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    fill.setColor(0x66000000);
    c.drawRoundRect(pill, h / 2f, h / 2f, fill);
    paint.setColor(0xffffffff);
    Paint.FontMetrics fm = paint.getFontMetrics();
    c.drawText(time, pill.left + Screen.dp(6f), pill.centerY() - (fm.ascent + fm.descent) / 2f, paint);
  }

  /** Hide text: each line becomes a soft bar of its length, so nothing of the text can be read. */
  private static void drawTextBars (Canvas c, StaticLayout layout, float x, float y, int textColor, Paint fill) {
    fill.setColor((textColor & 0x00ffffff) | 0x40000000);
    RectF bar = new RectF();
    for (int i = 0; i < layout.getLineCount(); i++) {
      float l = layout.getLineLeft(i), r = layout.getLineRight(i);
      if (r - l < 1f) {
        continue;
      }
      int lineTop = layout.getLineTop(i), lineBottom = layout.getLineBottom(i);
      float h = (lineBottom - lineTop) * 0.55f;
      float cy = (lineTop + lineBottom) / 2f;
      bar.set(x + l, y + cy - h / 2f, x + r, y + cy + h / 2f);
      c.drawRoundRect(bar, h / 2f, h / 2f, fill);
    }
  }

  // Screen

  /** Opens the preview of {@code messages} (in any order) as one picture. */
  public static void show (@NonNull MessagesController m, @NonNull List<TGMessage> messages) {
    if (!canUse(messages)) {
      UI.showToast(R.string.XgramMsgImageNotAllowed, Toast.LENGTH_SHORT);
      return;
    }
    final BaseActivity context = m.context();
    final Tdlib tdlib = m.tdlib();

    // Each message once (an album's photos share one), oldest first
    List<TGMessage> unique = new ArrayList<>();
    Set<TGMessage> seen = new HashSet<>();
    for (TGMessage msg : messages) {
      if (msg != null && seen.add(msg)) {
        unique.add(msg);
      }
    }
    Collections.sort(unique, (a, b) -> Long.compare(a.getSmallestId(), b.getSmallestId()));
    int skipped = 0;
    if (unique.size() > MAX_MESSAGES) {
      skipped = unique.size() - MAX_MESSAGES;
      unique = new ArrayList<>(unique.subList(0, MAX_MESSAGES));
    }
    final List<Item> items = collect(tdlib, unique);
    if (items.isEmpty()) {
      UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
      return;
    }
    final int skippedBefore = skipped;

    final Colors colors = new Colors();
    colors.bubbleIn = Theme.getColor(ColorId.bubbleIn_background);
    colors.bubbleOut = Theme.getColor(ColorId.bubbleOut_background);
    colors.textIn = Theme.getColor(ColorId.bubbleIn_text);
    colors.textOut = Theme.getColor(ColorId.bubbleOut_text);
    colors.timeIn = Theme.getColor(ColorId.bubbleIn_time);
    colors.timeOut = Theme.getColor(ColorId.bubbleOut_time);
    colors.linkIn = Theme.getColor(ColorId.bubbleIn_textLink);
    colors.linkOut = Theme.getColor(ColorId.bubbleOut_textLink);
    colors.authorIn = Theme.getColor(ColorId.messageAuthor);
    TGMessage any = unique.get(0);
    colors.dateBack = any.getBubbleDateBackgroundColor();
    colors.dateText = any.getBubbleDateTextColor();
    colors.fallbackBack = Theme.getColor(ColorId.chatBackground);
    final boolean m3 = XgramExpressive.isEnabled();
    colors.radius = Screen.dp(m3 ? com.fahadali.xgram.appearance.XgramM3Chat.bubbleRadius() : Theme.getBubbleDefaultRadius());
    colors.mergeRadius = Screen.dp(m3 ? com.fahadali.xgram.appearance.XgramM3Chat.bubbleMergeRadius() : Theme.getBubbleMergeRadius());

    final Bitmap wallpaper = captureWallpaper(m.wallpaper());
    final int width = Math.min(Screen.dp(400f), Math.max(Screen.dp(300f), Screen.currentWidth()));

    new Preview(context, tdlib, items, wallpaper, colors, width, skippedBefore).open();
  }

  @Nullable
  private static Bitmap captureWallpaper (@Nullable WallpaperView view) {
    if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
      return null;
    }
    try {
      float scale = Math.min(1f, Screen.dp(400f) / (float) view.getWidth());
      Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(view.getWidth() * scale)), Math.max(1, Math.round(view.getHeight() * scale)), Bitmap.Config.ARGB_8888);
      Canvas c = new Canvas(bitmap);
      c.scale(scale, scale);
      view.draw(c);
      return bitmap;
    } catch (Throwable t) {
      return null; // e.g. a hardware bitmap in the wallpaper: the theme's chat background instead
    }
  }

  private static final class Preview {
    private final BaseActivity context;
    private final Tdlib tdlib;
    private final List<Item> items;
    private final @Nullable Bitmap wallpaper;
    private final Colors colors;
    private final int width;
    private final int skippedBefore;
    private final boolean m3 = XgramExpressive.isEnabled();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private Dialog dialog;
    private ImageView imageView;
    private TextView status;
    private final List<View> actions = new ArrayList<>();
    private boolean hideNames, hideTimes, hideText;
    private int generation;
    private boolean loaded, cutShown;
    private @Nullable Bitmap current;
    private @Nullable File currentFile;

    Preview (BaseActivity context, Tdlib tdlib, List<Item> items, @Nullable Bitmap wallpaper, Colors colors, int width, int skippedBefore) {
      this.context = context;
      this.tdlib = tdlib;
      this.items = items;
      this.wallpaper = wallpaper;
      this.colors = colors;
      this.width = width;
      this.skippedBefore = skippedBefore;
    }

    private int c (int role, int classicColorId) {
      return m3 ? XgramExpressive.color(role) : Theme.getColor(classicColorId);
    }

    void open () {
      dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
      dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
      final int background = c(XgramExpressive.SURFACE, ColorId.background);
      final int onSurface = c(XgramExpressive.ON_SURFACE, ColorId.text);

      LinearLayout root = new LinearLayout(context);
      root.setOrientation(LinearLayout.VERTICAL);
      root.setBackgroundColor(background);
      root.setFitsSystemWindows(true);

      // App bar: close and the title
      LinearLayout bar = new LinearLayout(context);
      bar.setOrientation(LinearLayout.HORIZONTAL);
      bar.setGravity(Gravity.CENTER_VERTICAL);
      bar.setPadding(Screen.dp(4f), 0, Screen.dp(16f), 0);
      if (!m3) {
        bar.setBackgroundColor(Theme.headerColor());
      }
      final int barContent = m3 ? onSurface : Theme.getColor(ColorId.headerText);
      ImageView close = new ImageView(context);
      close.setImageResource(R.drawable.baseline_close_24);
      close.setColorFilter(barContent, PorterDuff.Mode.SRC_IN);
      close.setScaleType(ImageView.ScaleType.CENTER);
      close.setContentDescription(Lang.getString(R.string.Cancel));
      close.setOnClickListener(v -> dialog.dismiss());
      bar.addView(close, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));
      TextView title = new TextView(context);
      title.setText(Lang.getString(R.string.XgramMsgImageTitle));
      title.setTextColor(barContent);
      title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, m3 ? 22f : 19f);
      title.setSingleLine(true);
      title.setEllipsize(TextUtils.TruncateAt.END);
      if (m3) {
        title.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_TITLE_L, false));
      } else {
        title.setTypeface(Typeface.DEFAULT_BOLD);
      }
      LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      titleParams.leftMargin = Screen.dp(12f);
      bar.addView(title, titleParams);
      root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(m3 ? 64f : 56f)));

      // The picture
      FrameLayout middle = new FrameLayout(context);
      ScrollView scroll = new ScrollView(context);
      scroll.setFillViewport(true);
      FrameLayout holder = new FrameLayout(context);
      holder.setPadding(Screen.dp(16f), Screen.dp(8f), Screen.dp(16f), Screen.dp(8f));
      imageView = new ImageView(context);
      imageView.setAdjustViewBounds(true);
      imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
      GradientDrawable frame = new GradientDrawable();
      frame.setCornerRadius(Screen.dp(m3 ? 28f : 8f));
      frame.setColor(c(XgramExpressive.SURFACE_CONTAINER, ColorId.filling));
      imageView.setBackground(frame);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        imageView.setClipToOutline(true);
      }
      FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
      holder.addView(imageView, imageParams);
      scroll.addView(holder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      middle.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      status = new TextView(context);
      status.setText(Lang.getString(R.string.XgramMsgImageMaking));
      status.setTextColor(c(XgramExpressive.ON_SURFACE_VARIANT, ColorId.textLight));
      status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
      middle.addView(status, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
      root.addView(middle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

      // Options: filter chips
      HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
      chipsScroll.setHorizontalScrollBarEnabled(false);
      LinearLayout chips = new LinearLayout(context);
      chips.setOrientation(LinearLayout.HORIZONTAL);
      chips.setPadding(Screen.dp(16f), Screen.dp(8f), Screen.dp(16f), Screen.dp(4f));
      chips.addView(chip(R.string.XgramMsgImageHideNames, () -> hideNames, value -> hideNames = value));
      chips.addView(chip(R.string.XgramMsgImageHideTimes, () -> hideTimes, value -> hideTimes = value));
      chips.addView(chip(R.string.XgramMsgImageHideText, () -> hideText, value -> hideText = value));
      chipsScroll.addView(chips);
      root.addView(chipsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      // Actions
      LinearLayout buttons = new LinearLayout(context);
      buttons.setOrientation(LinearLayout.HORIZONTAL);
      buttons.setPadding(Screen.dp(16f), Screen.dp(8f), Screen.dp(16f), Screen.dp(16f));
      buttons.addView(button(R.string.XgramMsgImageSave, R.drawable.baseline_file_download_24, false, v -> save()), buttonParams(false, 1f));
      buttons.addView(button(R.string.Share, R.drawable.baseline_share_24, false, v -> share()), buttonParams(true, 1f));
      buttons.addView(button(R.string.XgramMsgImageSend, R.drawable.baseline_send_24, true, v -> sendToChat()), buttonParams(true, 1.6f)); // the longest label: it was cut on a phone
      root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      setActionsEnabled(false);

      dialog.setContentView(root);
      dialog.setOnDismissListener(d -> {
        generation++;
        worker.shutdown();
      });
      dialog.show();
      if (dialog.getWindow() != null) {
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      }

      cleanOldFiles();
      redraw();
    }

    private interface Getter {
      boolean get ();
    }

    private interface Setter {
      void set (boolean value);
    }

    private TextView chip (int textRes, Getter getter, Setter setter) {
      TextView view = new TextView(context);
      view.setText(Lang.getString(textRes));
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      view.setGravity(Gravity.CENTER);
      view.setSingleLine(true);
      view.setMinHeight(Screen.dp(32f));
      view.setCompoundDrawablePadding(Screen.dp(8f));
      if (m3) {
        view.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
      }
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(32f));
      params.rightMargin = Screen.dp(8f);
      view.setLayoutParams(params);
      Runnable style = () -> styleChip(view, getter.get());
      style.run();
      view.setOnClickListener(v -> {
        setter.set(!getter.get());
        style.run();
        redraw();
      });
      return view;
    }

    private void styleChip (TextView view, boolean selected) {
      GradientDrawable back = new GradientDrawable();
      back.setCornerRadius(Screen.dp(m3 ? 8f : 16f));
      int content;
      if (selected) {
        back.setColor(c(XgramExpressive.SECONDARY_CONTAINER, ColorId.fillingPositive));
        content = c(XgramExpressive.ON_SECONDARY_CONTAINER, ColorId.fillingPositiveContent);
        view.setPadding(Screen.dp(8f), 0, Screen.dp(16f), 0);
      } else {
        back.setColor(0);
        back.setStroke(Screen.dp(1f), c(XgramExpressive.OUTLINE_VARIANT, ColorId.separator));
        content = c(XgramExpressive.ON_SURFACE_VARIANT, ColorId.text);
        view.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      }
      view.setBackground(back);
      view.setTextColor(content);
      if (selected) {
        android.graphics.drawable.Drawable check = context.getResources().getDrawable(R.drawable.baseline_check_24).mutate();
        check.setColorFilter(content, PorterDuff.Mode.SRC_IN);
        int size = Screen.dp(18f);
        check.setBounds(0, 0, size, size);
        view.setCompoundDrawables(check, null, null, null);
      } else {
        view.setCompoundDrawables(null, null, null, null);
      }
    }

    private LinearLayout.LayoutParams buttonParams (boolean margin, float weight) {
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Screen.dp(m3 ? 48f : 44f), weight);
      if (margin) {
        params.leftMargin = Screen.dp(8f);
      }
      return params;
    }

    private TextView button (int textRes, int iconRes, boolean filled, View.OnClickListener listener) {
      TextView view = new TextView(context) {
        // The icon and the label centered together: the icon stayed at the button's edge, far from its label on a wide screen
        @Override
        protected void onDraw (Canvas c) {
          final Layout layout = getLayout();
          final int content = layout != null && layout.getLineCount() > 0 ? getCompoundPaddingLeft() - getPaddingLeft() + (int) Math.ceil(layout.getLineWidth(0)) : 0;
          final float dx = content > 0 ? Math.max(0f, (getWidth() - content) / 2f - getPaddingLeft()) : 0f;
          c.save();
          c.translate(dx, 0f);
          super.onDraw(c);
          c.restore();
        }
      };
      view.setText(Lang.getString(textRes));
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      view.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
      view.setSingleLine(true);
      view.setEllipsize(TextUtils.TruncateAt.END);
      view.setPadding(Screen.dp(8f), 0, Screen.dp(8f), 0);
      view.setCompoundDrawablePadding(Screen.dp(6f));
      if (m3) {
        view.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
      } else {
        view.setTypeface(Typeface.DEFAULT_BOLD);
      }
      int back, content;
      if (filled) {
        back = c(XgramExpressive.PRIMARY, ColorId.fillingPositive);
        content = c(XgramExpressive.ON_PRIMARY, ColorId.fillingPositiveContent);
      } else {
        back = c(XgramExpressive.SECONDARY_CONTAINER, ColorId.filling);
        content = c(XgramExpressive.ON_SECONDARY_CONTAINER, ColorId.textNeutral);
      }
      GradientDrawable drawable = new GradientDrawable();
      drawable.setCornerRadius(Screen.dp(m3 ? 24f : 6f));
      drawable.setColor(back);
      view.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(XgramExpressive.withAlpha(content, .12f)), drawable, null));
      view.setTextColor(content);
      android.graphics.drawable.Drawable icon = context.getResources().getDrawable(iconRes).mutate();
      icon.setColorFilter(content, PorterDuff.Mode.SRC_IN);
      int size = Screen.dp(18f);
      icon.setBounds(0, 0, size, size);
      view.setCompoundDrawables(icon, null, null, null);
      view.setOnClickListener(listener);
      actions.add(view);
      return view;
    }

    private void setActionsEnabled (boolean enabled) {
      for (View view : actions) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .5f);
      }
    }

    private void redraw () {
      final int gen = ++generation;
      final Options options = new Options(hideNames, hideTimes, hideText);
      setActionsEnabled(false);
      try {
        worker.execute(() -> {
          if (!loaded) {
            loadVisuals(tdlib, items, Math.max(width, 512));
            loaded = true;
          }
          Picture picture;
          try {
            picture = render(items, wallpaper, colors, options, width);
          } catch (Throwable t) {
            picture = null;
          }
          final Picture result = picture;
          UI.post(() -> onRendered(gen, result));
        });
      } catch (Throwable ignored) {
        // closed
      }
    }

    private void onRendered (int gen, @Nullable Picture picture) {
      if (gen != generation || dialog == null || !dialog.isShowing()) {
        if (picture != null && picture.bitmap != current) {
          picture.bitmap.recycle();
        }
        return;
      }
      if (picture == null) {
        status.setVisibility(View.VISIBLE);
        status.setText(Lang.getString(R.string.XgramMsgImageFailed));
        return;
      }
      status.setVisibility(View.GONE);
      Bitmap old = current;
      current = picture.bitmap;
      currentFile = null;
      imageView.setImageBitmap(current);
      if (old != null && old != current) {
        old.recycle();
      }
      setActionsEnabled(true);
      int cut = picture.cut + skippedBefore;
      if (cut > 0 && !cutShown) {
        cutShown = true;
        UI.showToast(Lang.getString(R.string.XgramMsgImageCut, items.size() + skippedBefore - cut), Toast.LENGTH_LONG);
      }
    }

    private File dir () {
      return new File(context.getFilesDir(), DIR);
    }

    private void cleanOldFiles () {
      final File dir = dir();
      Background.instance().post(() -> {
        File[] files = dir.listFiles();
        if (files == null) {
          return;
        }
        long old = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1);
        for (File file : files) {
          if (file.lastModified() < old) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
          }
        }
      });
    }

    private interface FileCallback {
      void onFile (@NonNull File file);
    }

    /** The current picture as a PNG file (written once per picture). */
    private void withFile (FileCallback callback) {
      final Bitmap bitmap = current;
      if (bitmap == null || bitmap.isRecycled()) {
        return;
      }
      if (currentFile != null && currentFile.exists()) {
        callback.onFile(currentFile);
        return;
      }
      setActionsEnabled(false);
      final int gen = generation;
      final File dir = dir();
      worker.execute(() -> {
        File file = null;
        try {
          if (dir.isDirectory() || dir.mkdirs()) {
            File out = new File(dir, "messages_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream stream = new FileOutputStream(out)) {
              if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                file = out;
              }
            }
          }
        } catch (Throwable ignored) {
          file = null;
        }
        final File result = file;
        UI.post(() -> {
          if (dialog == null || !dialog.isShowing()) {
            return;
          }
          setActionsEnabled(true);
          if (result == null) {
            UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
            return;
          }
          if (gen == generation) {
            currentFile = result;
          }
          callback.onFile(result);
        });
      });
    }

    private void share () {
      withFile(file -> {
        Uri uri = U.contentUriFromFile(file);
        if (uri == null) {
          UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
          return;
        }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("image/png");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.setClipData(ClipData.newRawUri("", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
          context.startActivity(Intent.createChooser(intent, Lang.getString(R.string.Share)));
        } catch (Throwable t) {
          UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
        }
      });
    }

    private void save () {
      withFile(file -> saveToGallery(context, file));
    }

    private void sendToChat () {
      final Bitmap bitmap = current;
      if (bitmap == null) {
        return;
      }
      final int w = bitmap.getWidth(), h = bitmap.getHeight();
      withFile(file -> {
        TdApi.InputMessagePhoto content = new TdApi.InputMessagePhoto(new TdApi.InputPhoto(TD.createInputFile(file.getPath()), null, null, null, w, h), null, false, null, false);
        dialog.dismiss();
        ShareController c = new ShareController(context, tdlib);
        c.setArguments(new ShareController.Args(content));
        c.show();
      });
    }
  }

  private static void saveToGallery (BaseActivity context, File source) {
    if (context.permissions().requestWriteExternalStorage(org.thunderdog.challegram.util.Permissions.WriteType.GALLERY, granted -> {
      if (granted) {
        saveToGallery(context, source);
      }
    })) {
      return;
    }
    Background.instance().post(() -> {
      boolean saved = false;
      try {
        File target = U.generateMediaPath(false, "png");
        if (target != null && FileUtils.copy(source, target)) {
          U.addToGallery(target);
          saved = true;
        }
      } catch (Throwable ignored) { }
      UI.showToast(saved ? R.string.PhotoHasBeenSavedToGallery : R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
    });
  }
}
