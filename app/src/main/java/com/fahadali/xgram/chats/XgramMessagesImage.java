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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.LayoutTransition;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramBubbleShape;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.media.XgramFullScreenDialog;
import com.fahadali.xgram.media.XgramLoadingView;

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
import org.thunderdog.challegram.emoji.CustomEmojiId;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccentColor;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.ui.ShareController;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import me.vkryl.core.FileUtils;
import tgx.td.ChatId;
import tgx.td.Td;

/**
 * Messages as an image (exteraGram): the selected messages drawn as one picture, as bubbles on the chat's wallpaper,
 * to send to a chat as a photo, share or save. Names, times and the text itself can be hidden first.
 *
 * The picture is drawn here, not by capturing the chat's message views: off-screen messages have no view, and the
 * views carry the selection marks. Text, captions, photos, videos (their cover), stickers and a short label for any
 * other content (voice message, file, poll…) are drawn, in the chat's bubble colors and corners, with the senders'
 * photos in groups, who a message is forwarded from, what it answers, custom emoji and the reactions. Hide names hides
 * every one of these that tells who somebody is.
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
    @Nullable String emoji; // a message of one big emoji: drawn as a small sticker, or as this text without its picture
    boolean tinted; // in the text's color
    @Nullable Bitmap bitmap;
  }

  private static final class Item {
    TdApi.Message message;
    int date;
    boolean out;
    long senderKey;
    @Nullable String name;
    int nameColor;
    @Nullable Avatar avatar; // in groups: the sender's photo
    @Nullable String forwardedFrom;
    @Nullable Reply reply;
    @Nullable CharSequence text;
    @Nullable String label;
    final List<Visual> visuals = new ArrayList<>();
    final List<Reaction> reactions = new ArrayList<>();
    boolean sticker;
    String time = "";
  }

  /** A sender's photo, or their initials on their color. */
  private static final class Avatar {
    @Nullable TdApi.File file;
    @Nullable TdApi.Minithumbnail mini;
    String letters = "";
    int color;
    @Nullable Bitmap bitmap;
  }

  /** What a message answers: who wrote it and the quoted part or the whole of it. */
  private static final class Reply {
    @Nullable String name;
    int color; // 0: the bubble's link color
    @Nullable CharSequence text;
    boolean lookUp; // not in the message itself: asked from Telegram
  }

  private static final class Reaction {
    @Nullable String emoji;
    long customEmojiId;
    int count;
    boolean chosen;
  }

  /** The picture of a custom emoji; {@code tinted}: drawn in the text's color. */
  private static final class CustomEmoji {
    final Bitmap bitmap;
    final boolean tinted;

    CustomEmoji (Bitmap bitmap, boolean tinted) {
      this.bitmap = bitmap;
      this.tinted = tinted;
    }

    void draw (Canvas c, float cx, float cy, float size, int color, Paint paint, RectF rect) {
      final float scale = Math.min(size / bitmap.getWidth(), size / bitmap.getHeight());
      final float w = bitmap.getWidth() * scale, h = bitmap.getHeight() * scale;
      rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
      paint.setColorFilter(tinted ? new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) : null);
      c.drawBitmap(bitmap, null, rect, paint);
      paint.setColorFilter(null);
    }
  }

  /** A custom emoji in the text, in place of the plain emoji it stands for. */
  private static final class CustomEmojiSpan extends ReplacementSpan {
    private final CustomEmoji emoji;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();

    CustomEmojiSpan (CustomEmoji emoji) {
      this.emoji = emoji;
    }

    private static float sizeFor (Paint paint) {
      return paint.getTextSize() * 1.25f;
    }

    @Override
    public int getSize (@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
      if (fm != null) {
        paint.getFontMetricsInt(fm); // the line keeps its height
      }
      return (int) Math.ceil(sizeFor(paint));
    }

    @Override
    public void draw (@NonNull Canvas c, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
      final Paint.FontMetrics fm = paint.getFontMetrics();
      final float size = sizeFor(paint);
      emoji.draw(c, x + size / 2f, y + (fm.ascent + fm.descent) / 2f, size, paint.getColor(), bitmapPaint, rect);
    }
  }

  private static final class Colors {
    int bubbleIn, bubbleOut, textIn, textOut, timeIn, timeOut, linkIn, linkOut, dateBack, dateText, authorIn, fallbackBack;
    int lineIn, lineOut; // Bubble outline; 0: none
    float radius, mergeRadius, lastRadius;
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
      setSticker(v, sticker);
    } else if (content instanceof TdApi.MessageAnimatedEmoji) {
      TdApi.MessageAnimatedEmoji message = (TdApi.MessageAnimatedEmoji) content;
      TdApi.Sticker sticker = message.animatedEmoji != null ? message.animatedEmoji.sticker : null;
      if (sticker == null || TextUtils.isEmpty(message.emoji)) {
        return null;
      }
      setSticker(v, sticker);
      v.emoji = message.emoji;
      v.tinted = sticker.fullType instanceof TdApi.StickerFullTypeCustomEmoji && ((TdApi.StickerFullTypeCustomEmoji) sticker.fullType).needsRepainting;
    } else {
      return null;
    }
    if (v.width <= 0 || v.height <= 0) {
      v.width = v.height = 512;
    }
    return v;
  }

  private static void setSticker (Visual v, TdApi.Sticker sticker) {
    v.width = sticker.width;
    v.height = sticker.height;
    if (sticker.format instanceof TdApi.StickerFormatWebp) {
      v.file = sticker.sticker;
    } else if (sticker.thumbnail != null) {
      v.file = sticker.thumbnail.file;
    }
  }

  private static boolean isVisualContent (TdApi.MessageContent content) {
    return content instanceof TdApi.MessagePhoto || content instanceof TdApi.MessageVideo ||
      content instanceof TdApi.MessageAnimation || content instanceof TdApi.MessageSticker || content instanceof TdApi.MessageAnimatedEmoji;
  }

  private static boolean isTextContent (TdApi.MessageContent content) {
    return content instanceof TdApi.MessageText;
  }

  private static List<Item> collect (Tdlib tdlib, List<TGMessage> messages) {
    List<Item> items = new ArrayList<>();
    Map<Long, Avatar> avatars = new HashMap<>();
    for (TGMessage msg : messages) {
      TdApi.Message[] all = msg.getAllMessages();
      if (all == null || all.length == 0) {
        continue;
      }
      TdApi.Message first = all[0];
      long chatId = msg.getChatId();
      Item item = new Item();
      item.message = first;
      item.date = first.date;
      item.out = first.isOutgoing && !first.isChannelPost;
      item.senderKey = senderKey(first.senderId);
      item.time = Lang.time(first.date, TimeUnit.SECONDS);
      if (!item.out && ChatId.isMultiChat(chatId) && !tdlib.isChannel(chatId)) {
        item.name = tdlib.senderName(first, false, false); // who sent it here, not who wrote what they forwarded
        TdlibAccentColor accent = first.senderId != null ? tdlib.senderAccentColor(first.senderId) : null;
        item.nameColor = accent != null ? accent.getNameColor() : 0;
        if (first.senderId != null) {
          item.avatar = avatars.get(item.senderKey);
          if (item.avatar == null) {
            item.avatar = avatarOf(tdlib, first.senderId, item.name, accent);
            avatars.put(item.senderKey, item.avatar);
          }
        }
      }
      if (first.forwardInfo != null) {
        item.forwardedFrom = originName(tdlib, first.forwardInfo.origin);
      }
      item.reply = replyOf(tdlib, msg, first);
      String label = null;
      for (TdApi.Message message : all) {
        if (message.content == null) {
          continue;
        }
        if (item.reactions.isEmpty()) {
          collectReactions(message, item.reactions);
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
            item.sticker = message.content instanceof TdApi.MessageSticker || message.content instanceof TdApi.MessageAnimatedEmoji;
            continue;
          }
          if (message.content instanceof TdApi.MessageAnimatedEmoji && item.text == null) {
            item.text = ((TdApi.MessageAnimatedEmoji) message.content).emoji;
            continue;
          }
        }
        if (label == null && !isTextContent(message.content)) {
          label = previewOf(tdlib, chatId, message);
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

  @Nullable
  private static String previewOf (Tdlib tdlib, long chatId, TdApi.Message message) {
    try {
      return ContentPreview.getChatListPreview(tdlib, chatId, message, false).buildText(true);
    } catch (Throwable ignored) {
      return null;
    }
  }

  private static Avatar avatarOf (Tdlib tdlib, TdApi.MessageSender sender, @Nullable String name, @Nullable TdlibAccentColor accent) {
    Avatar avatar = new Avatar();
    if (sender instanceof TdApi.MessageSenderUser) {
      TdApi.User user = tdlib.cache().user(((TdApi.MessageSenderUser) sender).userId);
      if (user != null) {
        avatar.letters = TD.getLetters(user).text;
        if (user.profilePhoto != null) {
          avatar.file = user.profilePhoto.small;
          avatar.mini = user.profilePhoto.minithumbnail;
        }
      }
    } else if (sender instanceof TdApi.MessageSenderChat) {
      TdApi.Chat chat = tdlib.chat(((TdApi.MessageSenderChat) sender).chatId);
      if (chat != null) {
        avatar.letters = TD.getLetters(chat.title).text;
        if (chat.photo != null) {
          avatar.file = chat.photo.small;
          avatar.mini = chat.photo.minithumbnail;
        }
      }
    }
    if (avatar.letters.isEmpty() && !TextUtils.isEmpty(name)) {
      avatar.letters = TD.getLetters(name).text;
    }
    avatar.color = accent != null ? accent.getPrimaryColor() : 0xff808080;
    return avatar;
  }

  /** Who wrote a forwarded or quoted message, or null. */
  @Nullable
  private static String originName (Tdlib tdlib, @Nullable TdApi.MessageOrigin origin) {
    if (origin instanceof TdApi.MessageOriginUser) {
      return tdlib.cache().userName(((TdApi.MessageOriginUser) origin).senderUserId);
    } else if (origin instanceof TdApi.MessageOriginHiddenUser) {
      return ((TdApi.MessageOriginHiddenUser) origin).senderName;
    } else if (origin instanceof TdApi.MessageOriginChat) {
      return tdlib.chatTitle(((TdApi.MessageOriginChat) origin).senderChatId);
    } else if (origin instanceof TdApi.MessageOriginChannel) {
      return tdlib.chatTitle(((TdApi.MessageOriginChannel) origin).chatId);
    }
    return null;
  }

  @Nullable
  private static Reply replyOf (Tdlib tdlib, TGMessage msg, TdApi.Message message) {
    if (message.replyTo instanceof TdApi.MessageReplyToStory) {
      Reply reply = new Reply();
      reply.name = tdlib.chatTitle(((TdApi.MessageReplyToStory) message.replyTo).storyPosterChatId);
      reply.text = Lang.getString(R.string.XgramStory);
      return reply;
    }
    if (!(message.replyTo instanceof TdApi.MessageReplyToMessage)) {
      return null;
    }
    TdApi.MessageReplyToMessage to = (TdApi.MessageReplyToMessage) message.replyTo;
    Reply reply = new Reply();
    reply.name = to.origin != null ? originName(tdlib, to.origin) : null;
    if (TextUtils.isEmpty(reply.name)) {
      reply.name = msg.getInReplyTo(); // as the chat shows it, once it's loaded there
    }
    TdApi.MessageSender author = msg.getInReplyToSender();
    if (author != null) {
      reply.color = tdlib.senderAccentColor(author).getNameColor();
    }
    if (to.quote != null && to.quote.text != null && !TextUtils.isEmpty(to.quote.text.text)) {
      reply.text = TD.toCharSequence(to.quote.text, TD.TextEntityOption.ALLOW_INTERNAL, false);
    } else if (to.content != null) {
      reply.text = contentText(tdlib, to.chatId, to.content);
    }
    reply.lookUp = TextUtils.isEmpty(reply.name) || TextUtils.isEmpty(reply.text);
    return reply;
  }

  /** The text or caption of a quoted message (spoilers hidden), else what kind of message it is. */
  @Nullable
  private static CharSequence contentText (Tdlib tdlib, long chatId, TdApi.MessageContent content) {
    TdApi.FormattedText text = Td.textOrCaption(content);
    if (text != null && !TextUtils.isEmpty(text.text)) {
      return TD.toCharSequence(text, TD.TextEntityOption.ALLOW_INTERNAL, false);
    }
    return previewOf(tdlib, chatId, TD.newFakeMessage(chatId, null, content));
  }

  private static void collectReactions (TdApi.Message message, List<Reaction> out) {
    TdApi.MessageReactions reactions = message.interactionInfo != null ? message.interactionInfo.reactions : null;
    if (reactions == null || reactions.reactions == null || reactions.areTags) {
      return; // Saved Messages' tags are yours only
    }
    for (TdApi.MessageReaction r : reactions.reactions) {
      Reaction reaction = new Reaction();
      reaction.count = r.totalCount;
      reaction.chosen = r.isChosen;
      if (r.type instanceof TdApi.ReactionTypeEmoji) {
        String emoji = ((TdApi.ReactionTypeEmoji) r.type).emoji;
        reaction.emoji = emoji != null && emoji.length() == 1 ? emoji + "\uFE0F" : emoji; // ❤ and its like in color
      } else if (r.type instanceof TdApi.ReactionTypeCustomEmoji) {
        reaction.customEmojiId = ((TdApi.ReactionTypeCustomEmoji) r.type).customEmojiId;
      } else if (r.type instanceof TdApi.ReactionTypePaid) {
        reaction.emoji = "⭐";
      }
      if (reaction.emoji != null || reaction.customEmojiId != 0) {
        out.add(reaction);
      }
    }
  }

  // Loading (background thread): everything together within a few seconds, then the picture is made of what came

  /** Asks TDLib and waits for the answer until {@code deadline}; null: none, or an error. */
  @Nullable
  private static <T extends TdApi.Object> T ask (Tdlib tdlib, TdApi.Function<T> function, long deadline) {
    long left = deadline - System.currentTimeMillis();
    if (left <= 0) {
      return null;
    }
    final AtomicReference<T> result = new AtomicReference<>();
    final CountDownLatch latch = new CountDownLatch(1);
    tdlib.send(function, (value, error) -> {
      result.set(value);
      latch.countDown();
    });
    try {
      latch.await(left, TimeUnit.MILLISECONDS);
    } catch (InterruptedException ignored) { }
    return result.get();
  }

  /** The file's path once it's on the phone (downloaded if needed), or null. */
  @Nullable
  private static String pathOf (Tdlib tdlib, @Nullable TdApi.File file, long deadline) {
    if (file != null && !(file.local != null && file.local.isDownloadingCompleted) && file.id != 0) {
      TdApi.File downloaded = ask(tdlib, new TdApi.DownloadFile(file.id, 16, 0, 0, true), deadline);
      if (downloaded != null) {
        file = downloaded;
      }
    }
    return file != null && file.local != null && file.local.isDownloadingCompleted && !TextUtils.isEmpty(file.local.path) ? file.local.path : null;
  }

  @Nullable
  private static Bitmap decodeMini (@Nullable TdApi.Minithumbnail mini) {
    if (mini == null || mini.data == null || mini.data.length == 0) {
      return null;
    }
    try {
      return BitmapFactory.decodeByteArray(mini.data, 0, mini.data.length);
    } catch (Throwable ignored) {
      return null;
    }
  }

  /** Downloads what isn't here yet and decodes each picture; looks up what the messages answer; custom emoji. */
  private static Map<Long, CustomEmoji> load (Tdlib tdlib, List<Item> items, int maxSide) {
    final long deadline = System.currentTimeMillis() + 8000;
    // First what is asked for at once: the answered messages are usually on the phone already
    for (Item item : items) {
      Reply reply = item.reply;
      if (reply != null && reply.lookUp) {
        TdApi.Message found = ask(tdlib, new TdApi.GetRepliedMessage(item.message.chatId, item.message.id), Math.min(deadline, System.currentTimeMillis() + 2000));
        if (found != null) {
          if (TextUtils.isEmpty(reply.name)) {
            reply.name = tdlib.senderName(found, false, false);
            if (reply.color == 0 && found.senderId != null) {
              reply.color = tdlib.senderAccentColor(found.senderId).getNameColor();
            }
          }
          if (TextUtils.isEmpty(reply.text) && found.content != null) {
            reply.text = contentText(tdlib, found.chatId, found.content);
          }
        }
        if (TextUtils.isEmpty(reply.text)) {
          item.reply = null; // deleted, or not loaded in time
        }
      }
    }
    Map<Long, CustomEmoji> emoji = loadCustomEmoji(tdlib, items, Math.min(deadline, System.currentTimeMillis() + 4000));
    for (Item item : items) {
      item.text = withCustomEmoji(item.text, emoji);
      if (item.reply != null) {
        item.reply.text = withCustomEmoji(item.reply.text, emoji);
      }
      Avatar avatar = item.avatar;
      if (avatar != null && avatar.bitmap == null && avatar.file != null) {
        String path = pathOf(tdlib, avatar.file, deadline);
        avatar.bitmap = path != null ? decodeFile(path, 160) : null;
        if (avatar.bitmap == null) {
          avatar.bitmap = decodeMini(avatar.mini);
        }
        avatar.file = null; // once per sender
      }
      for (Visual v : item.visuals) {
        String path = pathOf(tdlib, v.file, deadline);
        v.bitmap = path != null ? decodeFile(path, maxSide) : null;
        if (v.bitmap == null) {
          v.bitmap = decodeMini(v.mini);
        }
      }
      if (item.sticker && item.visuals.get(0).emoji != null && item.visuals.get(0).bitmap == null) {
        item.text = item.visuals.get(0).emoji; // no picture of it: the emoji itself
        item.sticker = false;
        item.visuals.clear();
      }
    }
    return emoji;
  }

  private static void collectCustomEmoji (@Nullable CharSequence text, Set<Long> out) {
    if (text instanceof Spanned) {
      for (CustomEmojiId span : ((Spanned) text).getSpans(0, text.length(), CustomEmojiId.class)) {
        out.add(span.customEmojiId);
      }
    }
  }

  private static Map<Long, CustomEmoji> loadCustomEmoji (Tdlib tdlib, List<Item> items, long deadline) {
    Set<Long> ids = new LinkedHashSet<>();
    for (Item item : items) {
      collectCustomEmoji(item.text, ids);
      if (item.reply != null) {
        collectCustomEmoji(item.reply.text, ids);
      }
      for (Reaction reaction : item.reactions) {
        if (reaction.customEmojiId != 0) {
          ids.add(reaction.customEmojiId);
        }
      }
    }
    Map<Long, CustomEmoji> result = new HashMap<>();
    if (ids.isEmpty()) {
      return result;
    }
    long[] array = new long[Math.min(200, ids.size())]; // as many as Telegram gives at once
    int i = 0;
    for (long id : ids) {
      if (i == array.length) {
        break;
      }
      array[i++] = id;
    }
    TdApi.Stickers stickers = ask(tdlib, new TdApi.GetCustomEmojiStickers(array), deadline);
    if (stickers == null || stickers.stickers == null) {
      return result;
    }
    for (TdApi.Sticker sticker : stickers.stickers) {
      if (sticker == null || !(sticker.fullType instanceof TdApi.StickerFullTypeCustomEmoji)) {
        continue;
      }
      TdApi.StickerFullTypeCustomEmoji type = (TdApi.StickerFullTypeCustomEmoji) sticker.fullType;
      // Animated ones: their still picture
      TdApi.File file = sticker.format instanceof TdApi.StickerFormatWebp ? sticker.sticker : sticker.thumbnail != null ? sticker.thumbnail.file : null;
      String path = pathOf(tdlib, file, deadline);
      Bitmap bitmap = path != null ? decodeFile(path, 100) : null;
      if (bitmap != null) {
        result.put(type.customEmojiId, new CustomEmoji(bitmap, type.needsRepainting));
      }
    }
    return result;
  }

  /** The text with the custom emoji that were loaded; the others stay the plain emoji they stand for. */
  @Nullable
  private static CharSequence withCustomEmoji (@Nullable CharSequence text, Map<Long, CustomEmoji> emoji) {
    if (!(text instanceof Spanned) || emoji.isEmpty()) {
      return text;
    }
    CustomEmojiId[] spans = ((Spanned) text).getSpans(0, text.length(), CustomEmojiId.class);
    if (spans.length == 0) {
      return text;
    }
    SpannableString result = new SpannableString(text);
    for (CustomEmojiId span : spans) {
      CustomEmoji found = emoji.get(span.customEmojiId);
      int start = result.getSpanStart(span), end = result.getSpanEnd(span);
      if (found != null && start >= 0 && end > start) {
        result.setSpan(new CustomEmojiSpan(found), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      }
    }
    return result;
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

  private static final float AVATAR_DP = 36f, AVATAR_GAP_DP = 6f;
  private static final float REPLY_PAD_DP = 6f, REPLY_BAR_DP = 3f;
  private static final float REACTION_HEIGHT_DP = 26f, REACTION_PAD_DP = 8f, REACTION_GAP_DP = 5f;

  private static final class Chip {
    Reaction reaction;
    String count = "";
    float x, width, emojiWidth;
    int row;
  }

  private static final class Block {
    Item item;
    boolean dateAbove;
    String dateText;
    boolean groupTop, groupBottom;
    @Nullable StaticLayout layout;
    final List<Chip> chips = new ArrayList<>();
    int bubbleWidth, bubbleHeight;
    int nameHeight, forwardHeight, replyHeight, mediaHeight, labelHeight, textHeight, reactionsHeight, timeHeight;
    boolean replyName, replyText;
    boolean timeInline; // on the last line of the text, or beside the last reactions
    boolean timeOnMedia;
    boolean hideReplyText;
    int top;

    int headHeight () {
      return nameHeight + forwardHeight + replyHeight;
    }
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

  /** One line of text (its spans drawn too, custom emoji among them), cut at {@code width}. */
  private static void drawLine (Canvas c, CharSequence text, TextPaint paint, float x, float top, int width) {
    CharSequence line = oneLine(text);
    line = TextUtils.ellipsize(line, paint, width, TextUtils.TruncateAt.END);
    c.save();
    c.translate(x, top);
    makeLayout(line, paint, width + Screen.dp(2f)).draw(c);
    c.restore();
  }

  /** The text without line breaks: of its spans only the custom emoji stay. */
  private static CharSequence oneLine (CharSequence text) {
    SpannableString line = new SpannableString(text.toString().replace('\n', ' '));
    if (text instanceof Spanned) {
      Spanned from = (Spanned) text;
      for (CustomEmojiSpan span : from.getSpans(0, text.length(), CustomEmojiSpan.class)) {
        line.setSpan(span, from.getSpanStart(span), from.getSpanEnd(span), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      }
    }
    return line;
  }

  private static int lineWidth (CharSequence text, TextPaint paint) {
    return (int) Math.ceil(Layout.getDesiredWidth(oneLine(text), paint));
  }

  private static boolean sameDay (int a, int b) {
    Calendar ca = Calendar.getInstance(), cb = Calendar.getInstance();
    ca.setTimeInMillis(a * 1000L);
    cb.setTimeInMillis(b * 1000L);
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR);
  }

  /** The pens a picture is drawn with. */
  private static final class Pens {
    final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG), name = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG),
      smallBold = new TextPaint(Paint.ANTI_ALIAS_FLAG), time = new TextPaint(Paint.ANTI_ALIAS_FLAG), label = new TextPaint(Paint.ANTI_ALIAS_FLAG),
      date = new TextPaint(Paint.ANTI_ALIAS_FLAG), emoji = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF rect = new RectF();

    Pens () {
      text.setTextSize(Screen.dp(Settings.instance().getChatFontSize()));
      name.setTextSize(Screen.dp(14f));
      name.setTypeface(Typeface.DEFAULT_BOLD);
      small.setTextSize(Screen.dp(13f));
      smallBold.setTextSize(Screen.dp(13f));
      smallBold.setTypeface(Typeface.DEFAULT_BOLD);
      time.setTextSize(Screen.dp(11.5f));
      label.setTextSize(Screen.dp(14f));
      date.setTextSize(Screen.dp(13f));
      date.setTypeface(Typeface.DEFAULT_BOLD);
      emoji.setTextSize(Screen.dp(15f));
    }
  }

  private static int lineHeight (TextPaint paint) {
    return (int) Math.ceil(paint.getFontSpacing());
  }

  /** Lays the reactions out in rows at most {@code maxWidth} wide; returns the widest row. */
  private static float layoutReactions (Block b, Pens pens, Map<Long, CustomEmoji> emoji, float maxWidth) {
    final float pad = Screen.dp(REACTION_PAD_DP), gap = Screen.dp(REACTION_GAP_DP), emojiSize = Screen.dp(18f);
    float x = 0f, widest = 0f;
    int row = 0;
    for (Reaction reaction : b.item.reactions) {
      if (reaction.customEmojiId != 0 && !emoji.containsKey(reaction.customEmojiId)) {
        continue; // its picture isn't here
      }
      Chip chip = new Chip();
      chip.reaction = reaction;
      chip.count = reaction.count > 1 ? Strings.buildCounter(reaction.count) : "";
      chip.emojiWidth = reaction.customEmojiId != 0 ? emojiSize : pens.emoji.measureText(reaction.emoji);
      chip.width = pad * 2 + chip.emojiWidth + (chip.count.isEmpty() ? 0f : Screen.dp(4f) + pens.smallBold.measureText(chip.count));
      if (x > 0f && x + chip.width > maxWidth) {
        x = 0f;
        row++;
      }
      chip.x = x;
      chip.row = row;
      x += chip.width + gap;
      widest = Math.max(widest, x - gap);
      b.chips.add(chip);
    }
    b.reactionsHeight = b.chips.isEmpty() ? 0 : (row + 1) * Screen.dp(REACTION_HEIGHT_DP) + row * Screen.dp(REACTION_GAP_DP);
    return widest;
  }

  private static float lastRowWidth (Block b) {
    Chip last = b.chips.get(b.chips.size() - 1);
    return last.x + last.width;
  }

  /** The picture of {@code items}, {@code width} px wide. Any thread. */
  private static Picture render (List<Item> items, Map<Long, CustomEmoji> emoji, @Nullable Bitmap wallpaper, Colors colors, Options o, int width) {
    final int sidePad = Screen.dp(10f), topPad = Screen.dp(12f);
    final int padH = Screen.dp(10f + XgramBubbleShape.side()), padV = Screen.dp(7f);
    final int groupGap = Screen.dp(2f), gap = Screen.dp(8f);
    final int partGap = Screen.dp(4f), reactionsGap = Screen.dp(6f), timeGap = Screen.dp(8f);
    // In groups the senders' photos go beside their messages, unless the names are hidden
    boolean avatars = false;
    if (!o.hideNames) {
      for (Item item : items) {
        avatars |= item.avatar != null;
      }
    }
    final int gutter = avatars ? Screen.dp(AVATAR_DP + AVATAR_GAP_DP) : 0;
    final int maxBubble = Math.min(Math.round((width - sidePad * 2) * 0.82f), width - sidePad * 2 - gutter - Screen.dp(12f));
    final int maxContent = maxBubble - padH * 2;
    final Pens pens = new Pens();
    final int dateHeight = Screen.dp(26f), dateGap = Screen.dp(8f);
    final int replyInset = Screen.dp(REPLY_PAD_DP + REPLY_BAR_DP), replyPad = Screen.dp(REPLY_PAD_DP);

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

      int contentWidth = 0;
      // Who sent it, who wrote it, what it answers
      if (!o.hideNames && item.name != null && b.groupTop && !item.sticker) {
        b.nameHeight = lineHeight(pens.name) + Screen.dp(2f);
        contentWidth = Math.min(maxContent, lineWidth(item.name, pens.name));
      }
      if (!o.hideNames && !TextUtils.isEmpty(item.forwardedFrom)) {
        b.forwardHeight = lineHeight(pens.small) + Screen.dp(2f);
        contentWidth = Math.max(contentWidth, Math.min(maxContent, lineWidth(forwardedText(item), pens.small)));
      }
      if (item.reply != null) {
        b.replyName = !o.hideNames && !TextUtils.isEmpty(item.reply.name);
        b.replyText = !TextUtils.isEmpty(item.reply.text);
        b.hideReplyText = o.hideText;
        if (b.replyName || b.replyText) {
          int replyWidth = Math.max(b.replyName ? lineWidth(item.reply.name, pens.smallBold) : 0, b.replyText ? lineWidth(item.reply.text, pens.small) : 0);
          b.replyHeight = partGap + replyPad * 2 + (b.replyName ? lineHeight(pens.smallBold) : 0) + (b.replyText ? lineHeight(pens.small) : 0);
          contentWidth = Math.max(contentWidth, Math.min(maxContent, replyWidth + replyInset + replyPad));
        }
      }
      int mediaWidth = 0;
      if (!item.visuals.isEmpty()) {
        if (item.sticker) {
          Visual v = item.visuals.get(0);
          float scale = stickerScale(v);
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
      if (item.label != null) {
        b.labelHeight = lineHeight(pens.label);
        contentWidth = Math.max(contentWidth, Math.min(maxContent, lineWidth(item.label, pens.label)));
      }
      int timeWidth = o.hideTimes ? 0 : (int) Math.ceil(pens.time.measureText(item.time));
      if (item.text != null) {
        StaticLayout layout = makeLayout(item.text, pens.text, maxContent);
        int used = layoutWidth(layout);
        layout = makeLayout(item.text, pens.text, Math.max(used, 1));
        b.layout = layout;
        b.textHeight = layout.getHeight();
        contentWidth = Math.max(contentWidth, used);
      }
      float reactionsWidth = layoutReactions(b, pens, emoji, maxContent);
      if (item.sticker) {
        int head = b.headHeight() > 0 ? b.headHeight() + padV * 2 + partGap : 0;
        b.bubbleWidth = Math.max(Math.max(mediaWidth, (int) Math.ceil(reactionsWidth)), head > 0 ? contentWidth + padH * 2 : 0);
        b.bubbleHeight = head + b.mediaHeight + (timeWidth > 0 ? Screen.dp(22f) : 0) + (b.reactionsHeight > 0 ? partGap + b.reactionsHeight : 0);
      } else {
        contentWidth = Math.max(contentWidth, (int) Math.ceil(reactionsWidth));
        b.timeOnMedia = timeWidth > 0 && b.mediaHeight > 0 && b.labelHeight == 0 && b.textHeight == 0;
        if (timeWidth > 0 && !b.timeOnMedia) {
          float beside = -1f; // what the time may go beside
          if (b.reactionsHeight > 0) {
            beside = lastRowWidth(b);
          } else if (b.layout != null) {
            int lastLine = b.layout.getLineCount() - 1;
            if (b.layout.getParagraphDirection(lastLine) != Layout.DIR_RIGHT_TO_LEFT) {
              beside = b.layout.getLineWidth(lastLine);
            }
          }
          if (beside >= 0f && beside + timeGap + timeWidth <= maxContent) {
            b.timeInline = true;
            contentWidth = Math.max(contentWidth, (int) Math.ceil(beside) + timeGap + timeWidth);
          } else {
            b.timeHeight = lineHeight(pens.time);
            contentWidth = Math.max(contentWidth, timeWidth);
          }
        }
        b.bubbleWidth = Math.max(contentWidth + padH * 2, mediaWidth);
        int h = 0;
        if (b.headHeight() > 0) {
          h += padV + b.headHeight();
        }
        if (b.mediaHeight > 0) {
          h += (h == 0 ? 0 : Screen.dp(6f)) + b.mediaHeight;
        }
        if (b.labelHeight > 0 || b.textHeight > 0 || b.reactionsHeight > 0 || b.timeHeight > 0) {
          h += b.headHeight() > 0 && b.mediaHeight == 0 ? partGap : padV;
          h += b.labelHeight + (b.labelHeight > 0 && b.textHeight > 0 ? partGap : 0) + b.textHeight;
          h += (b.reactionsHeight > 0 && (b.labelHeight > 0 || b.textHeight > 0) ? reactionsGap : 0) + b.reactionsHeight;
          h += b.timeHeight + padV;
        } else if (b.mediaHeight == 0) {
          h += padV;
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

    final Paint fill = pens.fill;
    final RectF rect = new RectF();
    final Path path = new Path();
    final boolean rtlUi = Lang.rtl();

    for (Block b : blocks) {
      Item item = b.item;
      if (b.dateAbove) {
        float dw = pens.date.measureText(b.dateText) + Screen.dp(20f);
        float dt = b.top - dateGap - dateHeight;
        rect.set((width - dw) / 2f, dt, (width + dw) / 2f, dt + dateHeight);
        fill.setColor(colors.dateBack);
        c.drawRoundRect(rect, dateHeight / 2f, dateHeight / 2f, fill);
        pens.date.setColor(colors.dateText);
        Paint.FontMetrics fm = pens.date.getFontMetrics();
        c.drawText(b.dateText, rect.left + Screen.dp(10f), rect.centerY() - (fm.ascent + fm.descent) / 2f, pens.date);
      }

      boolean right = item.out != rtlUi;
      int beside = item.out ? 0 : gutter;
      float left = right ? width - sidePad - beside - b.bubbleWidth : sidePad + beside;
      float top = b.top;
      rect.set(left, top, left + b.bubbleWidth, top + b.bubbleHeight);

      if (beside > 0 && b.groupBottom && item.avatar != null) {
        float r = Screen.dp(AVATAR_DP) / 2f;
        drawAvatar(c, item.avatar, right ? width - sidePad - r : sidePad + r, rect.bottom - r, r, pens);
      }

      int textColor = item.out ? colors.textOut : colors.textIn;
      int timeColor = item.out ? colors.timeOut : colors.timeIn;
      int linkColor = item.out ? colors.linkOut : colors.linkIn;
      int bubbleColor = item.out ? colors.bubbleOut : colors.bubbleIn;

      float big = colors.radius, small = colors.mergeRadius;
      // Corners on the sender's side merge with the bubbles above and below, as in the chat
      float tl = big, tr = big, br = big, bl = big;
      if (right) {
        tr = b.groupTop ? big : small;
        br = b.groupBottom ? colors.lastRadius : small;
      } else {
        tl = b.groupTop ? big : small;
        bl = b.groupBottom ? colors.lastRadius : small;
      }

      if (item.sticker) {
        float cy = top;
        if (b.headHeight() > 0) {
          // What it answers, or who it's from: a small bubble over the sticker
          pens.rect.set(rect.left, cy, rect.right, cy + b.headHeight() + padV * 2);
          fill.setColor(bubbleColor);
          c.drawRoundRect(pens.rect, Math.min(big, Screen.dp(16f)), Math.min(big, Screen.dp(16f)), fill);
          drawHead(c, b, rect.left + padH, cy + padV, b.bubbleWidth - padH * 2, textColor, linkColor, pens, colors, partGap, replyInset, replyPad);
          cy += b.headHeight() + padV * 2 + partGap;
        }
        Visual v = item.visuals.get(0);
        float scale = stickerScale(v);
        float mw = Math.round(v.width * scale);
        RectF media = right ? new RectF(rect.right - mw, cy, rect.right, cy + b.mediaHeight) : new RectF(rect.left, cy, rect.left + mw, cy + b.mediaHeight);
        if (v.bitmap != null) {
          pens.image.setColorFilter(v.tinted ? new PorterDuffColorFilter(textColor, PorterDuff.Mode.SRC_IN) : null);
          c.drawBitmap(v.bitmap, null, media, pens.image);
          pens.image.setColorFilter(null);
        } else {
          fill.setColor(colors.dateBack);
          c.drawRoundRect(media, Screen.dp(12f), Screen.dp(12f), fill);
        }
        cy += b.mediaHeight;
        if (!o.hideTimes) {
          drawTimePill(c, item.time, pens.time, right ? rect.right : rect.left + pens.time.measureText(item.time) + Screen.dp(12f), cy + Screen.dp(20f));
          cy += Screen.dp(22f);
        }
        if (b.reactionsHeight > 0) {
          float x = right ? rect.right - widthOf(b) : rect.left;
          drawReactions(c, b, x, cy + partGap, colors.dateBack, colors.dateText, colors.dateBack, colors.dateText, emoji, pens);
        }
        continue;
      }

      path.reset();
      final int tail = b.groupBottom && XgramSettings.instance().bubbleTail() && XgramBubbleShape.fitsTail(rect.width(), rect.height()) ? (right ? XgramBubbleShape.TAIL_RIGHT : XgramBubbleShape.TAIL_LEFT) : XgramBubbleShape.NO_TAIL;
      XgramBubbleShape.build(path, rect, tl, tr, br, bl, XgramBubbleShape.smooth(), tail);
      fill.setColor(bubbleColor);
      c.drawPath(path, fill);

      c.save();
      c.clipPath(path);
      float cy = top;
      float cx = rect.left + padH;
      int innerWidth = b.bubbleWidth - padH * 2;
      if (b.headHeight() > 0) {
        cy += padV;
        drawHead(c, b, cx, cy, innerWidth, textColor, linkColor, pens, colors, partGap, replyInset, replyPad);
        cy += b.headHeight();
      }
      if (b.mediaHeight > 0) {
        if (cy > top) {
          cy += Screen.dp(6f);
        }
        drawMedia(c, item, rect.left, cy, rect.width(), b.mediaHeight, pens.image, fill, colors);
        cy += b.mediaHeight;
        if (b.timeOnMedia) {
          drawTimePill(c, item.time, pens.time, rect.right - Screen.dp(6f), cy - Screen.dp(6f));
        }
      }
      if (b.labelHeight > 0 || b.textHeight > 0 || b.reactionsHeight > 0 || b.timeHeight > 0) {
        cy += b.headHeight() > 0 && b.mediaHeight == 0 ? partGap : padV;
        if (b.labelHeight > 0) {
          pens.label.setColor(linkColor);
          drawLine(c, item.label, pens.label, cx, cy, innerWidth);
          cy += b.labelHeight + (b.textHeight > 0 ? partGap : 0);
        }
        if (b.layout != null) {
          if (o.hideText) {
            drawTextBars(c, b.layout, cx, cy, textColor, fill);
          } else {
            pens.text.setColor(textColor);
            pens.text.linkColor = linkColor;
            c.save();
            c.translate(cx, cy);
            b.layout.draw(c);
            c.restore();
          }
          cy += b.textHeight;
        }
        if (b.reactionsHeight > 0) {
          cy += b.labelHeight > 0 || b.textHeight > 0 ? reactionsGap : 0;
          drawReactions(c, b, cx, cy, withAlpha(linkColor, .14f), linkColor, linkColor, bubbleColor, emoji, pens);
          cy += b.reactionsHeight;
        }
        if (!o.hideTimes && !b.timeOnMedia) {
          pens.time.setColor(timeColor);
          Paint.FontMetrics fm = pens.time.getFontMetrics();
          float tw = pens.time.measureText(item.time);
          float baseline;
          if (!b.timeInline) {
            baseline = cy - fm.ascent;
          } else if (b.reactionsHeight > 0) {
            baseline = cy - Screen.dp(REACTION_HEIGHT_DP) / 2f - (fm.ascent + fm.descent) / 2f;
          } else {
            baseline = cy - fm.descent;
          }
          c.drawText(item.time, rect.right - padH - tw, baseline, pens.time);
        }
      }
      c.restore();
      final float line = Screen.dpf(XgramBubbleShape.line()) / 2f;
      final int lineColor = item.out ? colors.lineOut : colors.lineIn;
      if (line > 0f && lineColor != 0) { // Bubble outline, inside the edge as in the chat
        final RectF inside = new RectF(rect);
        inside.inset(line, line);
        path.reset();
        XgramBubbleShape.build(path, inside, Math.max(0f, tl - line), Math.max(0f, tr - line), Math.max(0f, br - line), Math.max(0f, bl - line), XgramBubbleShape.smooth(), tail);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(line * 2f);
        fill.setColor(lineColor);
        c.drawPath(path, fill);
        fill.setStyle(Paint.Style.FILL);
      }
    }
    return new Picture(bitmap, cut);
  }

  private static float stickerScale (Visual v) {
    float side = Screen.dp(v.emoji != null ? 96f : 150f);
    return Math.min(side / v.width, side / v.height);
  }

  private static String forwardedText (Item item) {
    return Lang.getString(R.string.ForwardedFromX, item.forwardedFrom);
  }

  private static int withAlpha (int color, float alpha) {
    return (color & 0x00ffffff) | (Math.round(alpha * 255f) << 24);
  }

  private static float widthOf (Block b) {
    float width = 0f;
    for (Chip chip : b.chips) {
      width = Math.max(width, chip.x + chip.width);
    }
    return width;
  }

  /** The sender's name, "Forwarded from…" and the message answered, down from {@code y}. */
  private static void drawHead (Canvas c, Block b, float x, float y, int width, int textColor, int linkColor, Pens pens, Colors colors, int partGap, int replyInset, int replyPad) {
    Item item = b.item;
    if (b.nameHeight > 0) {
      pens.name.setColor(item.nameColor != 0 ? item.nameColor : colors.authorIn);
      drawLine(c, item.name, pens.name, x, y, width);
      y += b.nameHeight;
    }
    if (b.forwardHeight > 0) {
      pens.small.setColor(linkColor);
      drawLine(c, forwardedText(item), pens.small, x, y, width);
      y += b.forwardHeight;
    }
    if (b.replyHeight > 0) {
      Reply reply = item.reply;
      int color = reply.color != 0 && !item.out ? reply.color : linkColor;
      float radius = Screen.dp(6f);
      boolean rtl = Lang.rtl();
      y += partGap;
      RectF rect = pens.rect;
      rect.set(x, y, x + width, y + b.replyHeight - partGap);
      c.save();
      Path clip = new Path();
      clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
      c.clipPath(clip);
      pens.fill.setColor(withAlpha(color, .12f));
      c.drawRect(rect, pens.fill);
      pens.fill.setColor(color);
      if (rtl) {
        c.drawRect(rect.right - Screen.dp(REPLY_BAR_DP), rect.top, rect.right, rect.bottom, pens.fill);
      } else {
        c.drawRect(rect.left, rect.top, rect.left + Screen.dp(REPLY_BAR_DP), rect.bottom, pens.fill);
      }
      c.restore();
      float lineX = rtl ? x + replyPad : x + replyInset;
      int lineWidth = width - replyInset - replyPad;
      y += replyPad;
      if (b.replyName) {
        pens.smallBold.setColor(color);
        drawLine(c, reply.name, pens.smallBold, lineX, y, lineWidth);
        y += lineHeight(pens.smallBold);
      }
      if (b.replyText) {
        if (b.hideReplyText) {
          drawBar(c, lineX, y, Math.min(lineWidth, lineWidth(reply.text, pens.small)), lineHeight(pens.small), textColor, pens.fill);
        } else {
          pens.small.setColor(textColor);
          pens.small.linkColor = linkColor;
          drawLine(c, reply.text, pens.small, lineX, y, lineWidth);
        }
      }
    }
  }

  private static void drawAvatar (Canvas c, Avatar avatar, float cx, float cy, float r, Pens pens) {
    if (avatar.bitmap != null) {
      Path circle = new Path();
      circle.addCircle(cx, cy, r, Path.Direction.CW);
      c.save();
      c.clipPath(circle);
      pens.rect.set(cx - r, cy - r, cx + r, cy + r);
      c.drawBitmap(avatar.bitmap, centerCrop(avatar.bitmap.getWidth(), avatar.bitmap.getHeight(), r * 2, r * 2), pens.rect, pens.image);
      c.restore();
      return;
    }
    pens.fill.setColor(avatar.color);
    c.drawCircle(cx, cy, r, pens.fill);
    pens.name.setColor(0xffffffff);
    Paint.FontMetrics fm = pens.name.getFontMetrics();
    c.drawText(avatar.letters, cx - pens.name.measureText(avatar.letters) / 2f, cy - (fm.ascent + fm.descent) / 2f, pens.name);
  }

  private static void drawReactions (Canvas c, Block b, float x, float y, int back, int content, int chosenBack, int chosenContent, Map<Long, CustomEmoji> emoji, Pens pens) {
    float h = Screen.dp(REACTION_HEIGHT_DP), pad = Screen.dp(REACTION_PAD_DP);
    for (Chip chip : b.chips) {
      float left = x + chip.x, top = y + chip.row * (h + Screen.dp(REACTION_GAP_DP));
      boolean chosen = chip.reaction.chosen;
      int color = chosen ? chosenContent : content;
      pens.rect.set(left, top, left + chip.width, top + h);
      pens.fill.setColor(chosen ? chosenBack : back);
      c.drawRoundRect(pens.rect, h / 2f, h / 2f, pens.fill);
      float cy = top + h / 2f;
      CustomEmoji custom = chip.reaction.customEmojiId != 0 ? emoji.get(chip.reaction.customEmojiId) : null;
      if (custom != null) {
        custom.draw(c, left + pad + chip.emojiWidth / 2f, cy, chip.emojiWidth, color, pens.image, pens.rect);
      } else if (chip.reaction.emoji != null) {
        pens.emoji.setColor(color);
        Paint.FontMetrics fm = pens.emoji.getFontMetrics();
        c.drawText(chip.reaction.emoji, left + pad, cy - (fm.ascent + fm.descent) / 2f, pens.emoji);
      }
      if (!chip.count.isEmpty()) {
        pens.smallBold.setColor(color);
        Paint.FontMetrics fm = pens.smallBold.getFontMetrics();
        c.drawText(chip.count, left + pad + chip.emojiWidth + Screen.dp(4f), cy - (fm.ascent + fm.descent) / 2f, pens.smallBold);
      }
    }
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

  private static void drawTimePill (Canvas c, String time, TextPaint paint, float right, float bottom) {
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
    for (int i = 0; i < layout.getLineCount(); i++) {
      float l = layout.getLineLeft(i), r = layout.getLineRight(i);
      if (r - l >= 1f) {
        drawBar(c, x + l, y + layout.getLineTop(i), r - l, layout.getLineBottom(i) - layout.getLineTop(i), textColor, fill);
      }
    }
  }

  private static void drawBar (Canvas c, float x, float y, float width, float lineHeight, int textColor, Paint fill) {
    fill.setColor(withAlpha(textColor, .25f));
    float h = lineHeight * 0.55f, cy = y + lineHeight / 2f;
    c.drawRoundRect(new RectF(x, cy - h / 2f, x + width, cy + h / 2f), h / 2f, h / 2f, fill);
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
    colors.lineIn = XgramBubbleShape.lineColor(false, colors.textIn);
    colors.lineOut = XgramBubbleShape.lineColor(true, colors.textOut);
    colors.timeIn = Theme.getColor(ColorId.bubbleIn_time);
    colors.timeOut = Theme.getColor(ColorId.bubbleOut_time);
    colors.linkIn = Theme.getColor(ColorId.bubbleIn_textLink);
    colors.linkOut = Theme.getColor(ColorId.bubbleOut_textLink);
    colors.authorIn = Theme.getColor(ColorId.messageAuthor);
    TGMessage any = unique.get(0);
    // A chat without bubbles (channels, or everywhere, as set) has no wallpaper and no colors for these: asking for
    // them stopped the app. The picture has bubbles there too, on the chat's plain background
    final boolean bubbles = any.useBubbles();
    colors.dateBack = bubbles ? any.getBubbleDateBackgroundColor() : Theme.getColor(ColorId.bubble_date_noWallpaper);
    colors.dateText = bubbles ? any.getBubbleDateTextColor() : Theme.getColor(ColorId.bubble_dateText_noWallpaper);
    // As a chat with bubbles and no wallpaper (WallpaperView). chatBackground is a plain chat's: white, under white bubbles
    colors.fallbackBack = me.vkryl.core.ColorUtils.compositeColor(Theme.getColor(ColorId.background), Theme.getColor(ColorId.bubble_chatBackground));
    final float merged = XgramBubbleShape.merged();
    colors.radius = Screen.dp(Theme.getBubbleDefaultRadius());
    colors.mergeRadius = Screen.dp(merged >= 0f ? merged : Theme.getBubbleMergeRadius());
    colors.lastRadius = Screen.dp(XgramBubbleShape.lastOr(Theme.getBubbleDefaultRadius()));

    final Bitmap wallpaper = bubbles ? captureWallpaper(m.wallpaper()) : null;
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

    private XgramFullScreenDialog dialog;
    private PictureView pictureView;
    private TextView status;
    private XgramLoadingView loadingView;
    private final List<View> actions = new ArrayList<>();
    private boolean hideNames, hideTimes, hideText;
    private volatile int generation;
    private boolean cutShown;
    private @Nullable Map<Long, CustomEmoji> emoji; // null: nothing is loaded yet. On the worker's thread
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
      return colorOf(role, classicColorId);
    }

    void open () {
      final int background = c(XgramExpressive.SURFACE, ColorId.background);
      final int onSurface = c(XgramExpressive.ON_SURFACE, ColorId.text);
      dialog = new XgramFullScreenDialog(context, background, !Theme.isDark());
      if (!m3) {
        dialog.setTopBar(Theme.headerColor(), Theme.needLightStatusBar()); // the bar goes on behind the status bar
      }

      LinearLayout root = new LinearLayout(context);
      root.setOrientation(LinearLayout.VERTICAL);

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
      if (m3) {
        XgramAppMotion.iconButton(close, XgramExpressive.ON_SURFACE);
      } else {
        RippleSupport.setTransparentWhiteSelector(close);
      }
      close.setOnClickListener(v -> dialog.close());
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
      pictureView = new PictureView(context, Screen.dp(m3 ? 28f : 8f));
      FrameLayout.LayoutParams imageParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
      holder.addView(pictureView, imageParams);
      scroll.addView(holder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      middle.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      // While it's made (photos may have to download first)
      LinearLayout making = new LinearLayout(context);
      making.setOrientation(LinearLayout.VERTICAL);
      making.setGravity(Gravity.CENTER_HORIZONTAL);
      loadingView = new XgramLoadingView(context, c(XgramExpressive.PRIMARY, ColorId.progress), 0);
      making.addView(loadingView, new LinearLayout.LayoutParams(Screen.dp(XgramLoadingView.SIZE_DP), Screen.dp(XgramLoadingView.SIZE_DP)));
      status = new TextView(context);
      status.setText(Lang.getString(R.string.XgramMsgImageMaking));
      status.setTextColor(c(XgramExpressive.ON_SURFACE_VARIANT, ColorId.textLight));
      status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
      status.setGravity(Gravity.CENTER);
      status.setPadding(Screen.dp(24f), Screen.dp(8f), Screen.dp(24f), 0);
      status.setAlpha(0f);
      status.animate().alpha(1f).setStartDelay(300L).setDuration(150L).start(); // a quick one never says it
      making.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      middle.addView(making, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
      root.addView(middle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

      // Options: filter chips
      HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
      chipsScroll.setHorizontalScrollBarEnabled(false);
      LinearLayout chips = new LinearLayout(context);
      chips.setOrientation(LinearLayout.HORIZONTAL);
      chips.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      if (!XgramMotion.reduce()) {
        // a chip that gets its check mark grows into place, the ones after it move over
        LayoutTransition transition = new LayoutTransition();
        transition.disableTransitionType(LayoutTransition.APPEARING);
        transition.disableTransitionType(LayoutTransition.DISAPPEARING);
        transition.disableTransitionType(LayoutTransition.CHANGE_APPEARING);
        transition.disableTransitionType(LayoutTransition.CHANGE_DISAPPEARING);
        transition.enableTransitionType(LayoutTransition.CHANGING);
        transition.setDuration(LayoutTransition.CHANGING, 180L);
        chips.setLayoutTransition(transition);
      }
      chips.addView(chip(R.string.XgramMsgImageHideNames, () -> hideNames, value -> hideNames = value));
      chips.addView(chip(R.string.XgramMsgImageHideTimes, () -> hideTimes, value -> hideTimes = value));
      chips.addView(chip(R.string.XgramMsgImageHideText, () -> hideText, value -> hideText = value));
      chipsScroll.addView(chips);
      root.addView(chipsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      // Actions
      LinearLayout buttons = new LinearLayout(context);
      buttons.setOrientation(LinearLayout.HORIZONTAL);
      buttons.setPadding(Screen.dp(16f), Screen.dp(4f), Screen.dp(16f), Screen.dp(16f));
      buttons.addView(action(R.string.XgramMsgImageSave, R.drawable.baseline_file_download_24, false, v -> save()), buttonParams(false));
      buttons.addView(action(R.string.Share, R.drawable.baseline_share_24, false, v -> share()), buttonParams(true));
      buttons.addView(action(R.string.XgramMsgImageSend, R.drawable.baseline_send_24, true, v -> sendToChat()), buttonParams(true));
      root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      buttons.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
        com.fahadali.xgram.appearance.XgramSnackbar.setBottomObstruction(v, bottom - top, true)); // "Saved" shows over the buttons, not on them

      dialog.setPage(root);
      dialog.setOnDismissListener(d -> {
        generation++;
        worker.shutdown();
        com.fahadali.xgram.appearance.XgramSnackbar.setBottomObstruction(buttons, 0);
      });
      dialog.show();
      loadingView.setLoading(true);

      cleanOldFiles(dir());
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
      view.setCompoundDrawablePadding(Screen.dp(8f));
      if (m3) {
        view.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
      }
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f)); // 32dp to see, 48dp to touch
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

    private View action (int textRes, int iconRes, boolean filled, View.OnClickListener listener) {
      final View view = button(context, textRes, iconRes, filled, listener);
      actions.add(view);
      return view;
    }

    private void setActionsEnabled (boolean enabled) {
      for (View view : actions) {
        view.setEnabled(enabled);
        // Off, they dim only if it takes a moment: a chip that redraws the picture at once doesn't blink them
        view.animate().alpha(enabled ? 1f : .5f).setStartDelay(enabled ? 0L : 200L).setDuration(120L).start();
      }
    }

    private void redraw () {
      final int gen = ++generation;
      final Options options = new Options(hideNames, hideTimes, hideText);
      setActionsEnabled(false);
      try {
        worker.execute(() -> {
          if (emoji == null) {
            Map<Long, CustomEmoji> found;
            try {
              found = load(tdlib, items, Math.max(width, 512));
            } catch (Throwable t) {
              found = new HashMap<>(); // the picture is made of what is here
            }
            emoji = found;
          }
          if (gen != generation) {
            return; // another chip was tapped meanwhile, or it was closed
          }
          Picture picture;
          try {
            picture = render(items, emoji, wallpaper, colors, options, width);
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
      if (gen != generation || dialog == null || !dialog.isOpen()) {
        if (picture != null && picture.bitmap != current) {
          picture.bitmap.recycle();
        }
        return;
      }
      loadingView.setLoading(false);
      status.animate().cancel();
      if (picture == null) {
        status.setAlpha(1f);
        status.setText(Lang.getString(R.string.XgramMsgImageFailed));
        return;
      }
      if (status.getAlpha() > 0f) {
        status.animate().alpha(0f).setStartDelay(0L).setDuration(120L).start();
      }
      current = picture.bitmap;
      currentFile = null;
      pictureView.setPicture(current);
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
          if (dialog == null || !dialog.isOpen()) {
            return;
          }
          if (gen != generation) {
            return; // a chip changed the picture meanwhile: not the one that was asked for (names hidden since, say)
          }
          setActionsEnabled(true);
          if (result == null) {
            UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
            return;
          }
          currentFile = result;
          callback.onFile(result);
        });
      });
    }

    private void share () {
      withFile(file -> XgramMessagesImage.share(context, file));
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
        dialog.close(() -> {
          ShareController c = new ShareController(context, tdlib);
          c.setArguments(new ShareController.Args(content).xgramSetStory(com.fahadali.xgram.stories.XgramStoryPost.Source.ofPhoto(file)));
          c.show();
        });
      });
    }
  }

  /** The picture, in rounded corners. A new one fades in over the one before it, so a chip never blinks it. */
  private static final class PictureView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private @Nullable Bitmap bitmap, previous;
    private @Nullable ValueAnimator animator;
    private float fade = 1f;

    PictureView (Context context, float radius) {
      super(context);
      setOutlineProvider(new ViewOutlineProvider() {
        @Override
        public void getOutline (View view, Outline outline) {
          outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
        }
      });
      setClipToOutline(true);
    }

    void setPicture (@NonNull Bitmap next) {
      if (animator != null) {
        animator.end();
      }
      if (bitmap == null) {
        setAlpha(0f);
        if (!XgramMotion.reduce()) {
          setScaleX(.96f);
          setScaleY(.96f);
        }
        animate().alpha(1f).setDuration(150L).start();
        final ValueAnimator grow = ValueAnimator.ofFloat(getScaleX(), 1f);
        grow.setDuration(XgramAppMotion.duration(XgramExpressive.SPATIAL_DEFAULT, 200L));
        grow.setInterpolator(XgramAppMotion.interp(XgramExpressive.SPATIAL_DEFAULT, new android.view.animation.DecelerateInterpolator()));
        grow.addUpdateListener(a -> {
          setScaleX((float) a.getAnimatedValue());
          setScaleY((float) a.getAnimatedValue());
        });
        grow.start();
        bitmap = next;
      } else {
        previous = bitmap;
        bitmap = next;
        fade = 0f;
        final ValueAnimator cross = ValueAnimator.ofFloat(0f, 1f);
        cross.setDuration(180L);
        cross.addUpdateListener(a -> {
          fade = (float) a.getAnimatedValue();
          invalidate();
        });
        cross.addListener(new AnimatorListenerAdapter() {
          @Override
          public void onAnimationEnd (Animator animation) {
            animator = null;
            fade = 1f;
            final Bitmap old = previous;
            previous = null;
            invalidate();
            if (old != null) {
              postOnAnimation(old::recycle); // big: not kept until the garbage collector comes
            }
          }
        });
        animator = cross;
        cross.start();
      }
      requestLayout();
      invalidate();
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      if (bitmap == null) {
        setMeasuredDimension(0, 0);
        return;
      }
      final int width = Math.min(MeasureSpec.getSize(widthMeasureSpec), bitmap.getWidth());
      setMeasuredDimension(width, Math.round(width * (bitmap.getHeight() / (float) bitmap.getWidth())));
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      drawPicture(c, bitmap, 1f);
      if (previous != null) {
        drawPicture(c, previous, 1f - fade);
      }
    }

    private void drawPicture (Canvas c, @Nullable Bitmap picture, float alpha) {
      if (picture == null || picture.isRecycled() || alpha <= 0f) {
        return;
      }
      rect.set(0, 0, getWidth(), getWidth() * (picture.getHeight() / (float) picture.getWidth()));
      paint.setAlpha(Math.round(alpha * 255f));
      c.drawBitmap(picture, null, rect, paint);
    }
  }

  // The page's parts, for Screenshot (XgramScreenshot) too

  private static int colorOf (int role, int classicColorId) {
    return XgramExpressive.isEnabled() ? XgramExpressive.color(role) : Theme.getColor(classicColorId);
  }

  static void styleChip (TextView view, boolean selected) {
    final boolean m3 = XgramExpressive.isEnabled();
    final float radius = Screen.dp(m3 ? 8f : 16f);
    final int inset = Screen.dp(8f);
    GradientDrawable back = new GradientDrawable(), mask = new GradientDrawable();
    back.setCornerRadius(radius);
    mask.setCornerRadius(radius);
    mask.setColor(0xffffffff);
    int content;
    if (selected) {
      back.setColor(colorOf(XgramExpressive.SECONDARY_CONTAINER, ColorId.fillingPositive));
      content = colorOf(XgramExpressive.ON_SECONDARY_CONTAINER, ColorId.fillingPositiveContent);
    } else {
      back.setColor(0);
      back.setStroke(Screen.dp(1f), colorOf(XgramExpressive.OUTLINE_VARIANT, ColorId.separator));
      content = colorOf(XgramExpressive.ON_SURFACE_VARIANT, ColorId.text);
    }
    final RippleDrawable background = new RippleDrawable(ColorStateList.valueOf(withAlpha(content, .12f)), new InsetDrawable(back, 0, inset, 0, inset), new InsetDrawable(mask, 0, inset, 0, inset));
    background.setPaddingMode(RippleDrawable.PADDING_MODE_STACK); // or the chip's own insets move the mask in again: a press showed as a band half the chip's height
    view.setBackground(background);
    view.setPadding(Screen.dp(selected ? 8f : 16f), 0, Screen.dp(16f), 0); // after the background, which brings its own
    view.setSelected(selected);
    view.setTextColor(content);
    if (selected) {
      android.graphics.drawable.Drawable check = view.getResources().getDrawable(R.drawable.baseline_check_24).mutate();
      check.setColorFilter(content, PorterDuff.Mode.SRC_IN);
      int size = Screen.dp(18f);
      check.setBounds(0, 0, size, size);
      view.setCompoundDrawables(check, null, null, null);
    } else {
      view.setCompoundDrawables(null, null, null, null);
    }
  }

  static LinearLayout.LayoutParams buttonParams (boolean margin) {
    // Each as wide as its text needs, the rest shared: with equal ones "Send to chat" was cut on a folded phone
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f), 1f);
    if (margin) {
      params.leftMargin = Screen.dp(8f);
    }
    return params;
  }

  /** An icon and a label together in the middle, however wide the button gets. */
  static View button (Context context, int textRes, int iconRes, boolean filled, View.OnClickListener listener) {
    final boolean m3 = XgramExpressive.isEnabled();
    int back, content;
    if (filled) {
      back = colorOf(XgramExpressive.PRIMARY, ColorId.fillingPositive);
      content = colorOf(XgramExpressive.ON_PRIMARY, ColorId.fillingPositiveContent);
    } else {
      back = colorOf(XgramExpressive.SECONDARY_CONTAINER, ColorId.filling);
      content = colorOf(XgramExpressive.ON_SECONDARY_CONTAINER, ColorId.textNeutral);
    }
    LinearLayout view = new LinearLayout(context);
    view.setOrientation(LinearLayout.HORIZONTAL);
    view.setGravity(Gravity.CENTER);
    ImageView icon = new ImageView(context);
    icon.setImageResource(iconRes);
    icon.setColorFilter(content, PorterDuff.Mode.SRC_IN);
    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
    view.addView(icon, new LinearLayout.LayoutParams(Screen.dp(18f), Screen.dp(18f)));
    TextView label = new TextView(context);
    label.setText(Lang.getString(textRes));
    label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
    label.setSingleLine(true);
    label.setEllipsize(TextUtils.TruncateAt.END);
    label.setTypeface(m3 ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false) : Typeface.DEFAULT_BOLD);
    label.setTextColor(content);
    LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    labelParams.setMarginStart(Screen.dp(6f));
    view.addView(label, labelParams);
    if (m3) {
      XgramExpressive.attachPressMorph(view, back, XgramExpressive.CORNER_FULL, XgramExpressive.CORNER_M);
    } else {
      GradientDrawable drawable = new GradientDrawable(), mask = new GradientDrawable();
      drawable.setCornerRadius(Screen.dp(6f));
      drawable.setColor(back);
      mask.setCornerRadius(Screen.dp(6f));
      mask.setColor(0xffffffff);
      view.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(content, .12f)), drawable, mask));
    }
    view.setPadding(Screen.dp(12f), 0, Screen.dp(12f), 0);
    view.setOnClickListener(listener);
    return view;
  }

  /** Pictures shared or sent before, once they are a day old. */
  static void cleanOldFiles (File dir) {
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

  static void share (BaseActivity context, File file) {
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
  }

  static void saveToGallery (BaseActivity context, File source) {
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
