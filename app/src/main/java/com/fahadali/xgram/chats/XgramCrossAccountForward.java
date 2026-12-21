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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.LongSparseArray;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramIconPack;
import com.fahadali.xgram.appearance.XgramM3Sheets;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.navigation.MenuMoreWrap;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ShareController;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import me.vkryl.core.StringUtils;
import tgx.td.Td;

/**
 * Forward to another account (exteraless): the share sheet of a forward shows the account's photo in its header when
 * more than one account is logged in; a tap lists the other accounts, and picking one reopens the sheet with that
 * account's chats. Another account can't forward account A's messages (a different session), so there they are sent
 * again as new messages: text as text, media re-uploaded from the file account A downloads first (a file that can't be
 * downloaded is left out), captions and formatting kept, albums sent as albums. Protected content stays put unless
 * Save protected content is on.
 */
public final class XgramCrossAccountForward implements ShareController.ShareProviderDelegate {

  // The accounts

  /** Logged in accounts other than {@code accountId}, in the drawer's order. */
  public static List<TdlibAccount> otherAccounts (int accountId) {
    final ArrayList<TdlibAccount> result = new ArrayList<>();
    final ArrayList<TdlibAccount> accounts = TdlibManager.instance().getActiveAccounts();
    if (accounts == null) {
      return result;
    }
    for (TdlibAccount account : accounts) {
      if (account != null && account.id != accountId && !account.isUnauthorized()) {
        result.add(account);
      }
    }
    return result;
  }

  public static boolean hasOtherAccounts (@Nullable Tdlib tdlib) {
    return tdlib != null && !otherAccounts(tdlib.id()).isEmpty();
  }

  public static String accountName (@NonNull TdlibAccount account) {
    final String name = account.getLongName();
    return !StringUtils.isEmpty(name) ? name : account.getName();
  }

  // The sheet

  /**
   * Opens the share sheet on {@code accountId}: the plain forward sheet when it is the messages' own account, else the
   * sheet that sends copies from there.
   */
  public static void open (@NonNull ViewController<?> from, int accountId, @NonNull Tdlib source, @NonNull TdApi.Message[] messages, boolean removeCaptions, long messageThreadId, @Nullable Runnable after) {
    final ShareController c;
    if (accountId == source.id()) {
      c = new ShareController(from.context(), source);
      c.setArguments(new ShareController.Args(messages).setMessageThreadId(messageThreadId).setAfter(after));
    } else {
      final Tdlib target = TdlibManager.instance().account(accountId).tdlib();
      final XgramCrossAccountForward delegate = new XgramCrossAccountForward(source, target, messages, removeCaptions);
      c = new ShareController(from.context(), target);
      c.setArguments(new ShareController.Args(delegate).setAfter(after).xgramSetCrossAccount(delegate));
    }
    c.show();
  }

  /** The account's photo for the sheet's header: a tap lists the other accounts. */
  public static View newAccountButton (@NonNull Context context, @NonNull Tdlib tdlib, @NonNull View.OnClickListener onClick) {
    final AccountButton button = new AccountButton(context, tdlib.id());
    button.setOnClickListener(onClick);
    return button;
  }

  /** The other accounts, anchored at the sheet's header: {@code onPick} gets the picked one. */
  public static void showAccountMenu (@NonNull ViewController<?> c, @NonNull View headerView, int currentAccountId, @NonNull PickListener onPick) {
    final List<TdlibAccount> accounts = otherAccounts(currentAccountId);
    if (accounts.isEmpty()) {
      return;
    }
    final MenuMoreWrap menu = new MenuMoreWrap(c.context(), true);
    menu.init(c.getThemeListeners(), null);
    final ArrayList<AvatarIcon> icons = new ArrayList<>(accounts.size());
    for (TdlibAccount account : accounts) {
      final int accountId = account.id;
      final AvatarIcon icon = new AvatarIcon();
      final View itemView = menu.addItem(View.NO_ID, accountName(account), 0, icon, v -> {
        final PopupLayout popup = PopupLayout.parentOf(v);
        if (popup != null) {
          popup.hideWindow(true);
        }
        onPick.onAccountPicked(accountId);
      });
      icon.bind(itemView, accountId);
      icons.add(icon);
    }
    menu.setAnchorMode(MenuMoreWrap.ANCHOR_MODE_RIGHT);
    menu.xgramSetAnchorView(headerView, 0);
    menu.setTranslationY(headerView.getTranslationY());
    final PopupLayout popupLayout = new PopupLayout(c.context());
    popupLayout.init(!org.thunderdog.challegram.unsorted.Settings.instance().useEdgeToEdge());
    popupLayout.setNeedRootInsets();
    popupLayout.setOverlayStatusBar(true);
    popupLayout.setDismissListener(popup -> {
      for (AvatarIcon icon : icons) {
        icon.destroy();
      }
    });
    popupLayout.showMoreView(menu);
  }

  public interface PickListener {
    void onAccountPicked (int accountId);
  }

  /** The header's account photo: 32dp with Expressive design (an M3 app bar's trailing avatar), 28dp classic, with a swap badge. */
  private static final class AccountButton extends View {
    private final AvatarReceiver receiver;
    private final Drawable swapIcon;

    AccountButton (Context context, int accountId) {
      super(context);
      receiver = new AvatarReceiver(this);
      receiver.requestAccount(null, accountId, AvatarReceiver.Options.NONE);
      final boolean expressive = XgramExpressive.isEnabled();
      swapIcon = Drawables.get(getResources(), expressive ? XgramIconPack.map(R.drawable.baseline_swap_horiz_18) : R.drawable.baseline_swap_horiz_18);
      setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(49f), ViewGroup.LayoutParams.MATCH_PARENT));
      setBackgroundResource(R.drawable.bg_btn_header);
      setContentDescription(Lang.getString(R.string.XgramCrossAccountSwitch));
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      receiver.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      receiver.detach();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      super.onDraw(c);
      final boolean expressive = XgramExpressive.isEnabled();
      final int size = Screen.dp(expressive ? 32f : 28f);
      final int cx = getMeasuredWidth() / 2, cy = getMeasuredHeight() / 2;
      receiver.setBounds(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
      if (receiver.needPlaceholder()) {
        receiver.drawPlaceholder(c);
      }
      receiver.draw(c);
      // The swap badge at the photo's bottom end, cut out of it by a ring in the sheet's color
      final float badgeRadius = Screen.dp(8f);
      final float bx = cx + size / 2f - badgeRadius / 2f, by = cy + size / 2f - badgeRadius / 2f;
      final int ringColor = expressive ? XgramM3Sheets.sheetColor() : Theme.fillingColor();
      final int badgeColor = expressive ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) : Theme.getColor(ColorId.fillingPositive);
      final int iconColor = expressive ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.fillingPositiveContent);
      c.drawCircle(bx, by, badgeRadius + Screen.dp(1.5f), Paints.fillingPaint(ringColor));
      c.drawCircle(bx, by, badgeRadius, Paints.fillingPaint(badgeColor));
      if (swapIcon != null) {
        final float scale = (badgeRadius * 2f - Screen.dp(3f)) / Math.max(1, swapIcon.getMinimumWidth());
        c.save();
        c.scale(scale, scale, bx, by);
        Drawables.draw(c, swapIcon, bx - swapIcon.getMinimumWidth() / 2f, by - swapIcon.getMinimumHeight() / 2f, Paints.getPorterDuffPaint(iconColor));
        c.restore();
      }
    }
  }

  /** An account's photo as a menu item's icon: the menu tints icons, a photo keeps its colors. */
  private static final class AvatarIcon extends Drawable {
    private @Nullable AvatarReceiver receiver;

    void bind (View view, int accountId) {
      receiver = new AvatarReceiver(view);
      receiver.requestAccount(null, accountId, AvatarReceiver.Options.NONE);
    }

    void destroy () {
      if (receiver != null) {
        receiver.destroy();
      }
    }

    @Override
    public void draw (@NonNull Canvas c) {
      if (receiver == null) {
        return;
      }
      final Rect bounds = getBounds();
      receiver.setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom);
      if (receiver.needPlaceholder()) {
        receiver.drawPlaceholder(c);
      }
      receiver.draw(c);
    }

    @Override
    public int getIntrinsicWidth () {
      return Screen.dp(XgramExpressive.isEnabled() ? 24f : 28f);
    }

    @Override
    public int getIntrinsicHeight () {
      return getIntrinsicWidth();
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) { }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }

  // Sending, as the delegate of the other account's sheet

  public final Tdlib source, target;
  public final TdApi.Message[] messages;
  public final boolean removeCaptions;

  private final LongSparseArray<TdApi.MessageTopic> topics = new LongSparseArray<>();
  private final ArrayList<Target> targets = new ArrayList<>();
  private boolean scheduled;

  private static final class Target {
    final long chatId;
    final @Nullable TdApi.MessageTopic topicId;
    final TdApi.MessageSendOptions options;

    Target (long chatId, @Nullable TdApi.MessageTopic topicId, TdApi.MessageSendOptions options) {
      this.chatId = chatId;
      this.topicId = topicId;
      this.options = options;
    }
  }

  private XgramCrossAccountForward (Tdlib source, Tdlib target, TdApi.Message[] messages, boolean removeCaptions) {
    this.source = source;
    this.target = target;
    this.messages = messages;
    this.removeCaptions = removeCaptions;
  }

  /** The topic picked for a forum in the sheet (null: General), set before the chat's sends are made. */
  public void setTopic (long chatId, @Nullable TdApi.MessageTopic topicId) {
    topics.put(chatId, topicId);
  }

  @Override
  public CharSequence generateErrorMessageForChat (long chatId) {
    final TdApi.Chat chat = target.chat(chatId);
    if (chat == null) {
      return null;
    }
    for (TdApi.Message message : messages) {
      final TdApi.InputMessageContent probe = restrictionProbe(message.content);
      if (probe != null) {
        final CharSequence text = target.getRestrictionText(chat, probe);
        if (text != null) {
          return text;
        }
      }
    }
    return null;
  }

  @Override
  public void generateFunctionsForChat (long chatId, TdApi.Chat chat, TdApi.MessageSendOptions sendOptions, ArrayList<TdApi.Function<?>> functions) {
    // Nothing to send right away: the files are downloaded on the messages' account first, then every chat gets them
    targets.add(new Target(chatId, topics.get(chatId), sendOptions));
    if (!scheduled) {
      scheduled = true;
      UI.post(this::start);
    }
  }

  private static boolean canCopy (TdApi.Message message) {
    return message.canBeSaved || XgramSettings.instance().saveProtected();
  }

  private void start () {
    final int count = messages.length;
    final String[] paths = new String[count];
    final boolean[] failed = new boolean[count];
    final AtomicInteger pending = new AtomicInteger(1);
    final Runnable onDone = () -> {
      if (pending.decrementAndGet() == 0) {
        send(paths, failed);
      }
    };
    int downloads = 0;
    for (int i = 0; i < count; i++) {
      final TdApi.Message message = messages[i];
      if (!canCopy(message)) {
        failed[i] = true;
        continue;
      }
      final TdApi.File file = fileOf(message.content);
      if (file == null) {
        continue;
      }
      if (TD.isFileLoadedAndExists(file)) {
        paths[i] = file.local.path;
        continue;
      }
      if (!file.local.canBeDownloaded && !file.local.isDownloadingCompleted) {
        failed[i] = true;
        continue;
      }
      downloads++;
      pending.incrementAndGet();
      final int index = i;
      source.client().send(new TdApi.DownloadFile(file.id, 16, 0, 0, true), result -> {
        if (result instanceof TdApi.File && ((TdApi.File) result).local.isDownloadingCompleted && !StringUtils.isEmpty(((TdApi.File) result).local.path)) {
          paths[index] = ((TdApi.File) result).local.path;
        } else {
          failed[index] = true;
        }
        onDone.run();
      });
    }
    if (downloads > 0) {
      UI.showToast(Lang.getString(R.string.XgramCrossAccountPreparing, accountName(target.account())), Toast.LENGTH_SHORT);
    }
    onDone.run();
  }

  /** Sends the copies to every chat picked, in order: an album's messages together. */
  private void send (String[] paths, boolean[] failed) {
    final int count = messages.length;
    final TdApi.InputMessageContent[] contents = new TdApi.InputMessageContent[count];
    final TdApi.FormattedText[] separateCaptions = new TdApi.FormattedText[count];
    int skipped = 0;
    for (int i = 0; i < count; i++) {
      if (failed[i]) {
        skipped++;
        continue;
      }
      final TdApi.Message message = messages[i];
      final TdApi.File file = fileOf(message.content);
      if (file != null && StringUtils.isEmpty(paths[i])) {
        skipped++;
        continue;
      }
      final boolean isText = message.content instanceof TdApi.MessageText;
      TdApi.FormattedText caption = removeCaptions && !isText ? null : sanitize(Td.textOrCaption(message.content));
      if (caption != null && Td.isEmpty(caption)) {
        caption = null;
      }
      if (caption != null && !isText && caption.text.codePointCount(0, caption.text.length()) > target.maxCaptionLength()) {
        // Too long for a caption on this account: the media goes without it, the text right after it
        separateCaptions[i] = caption;
        caption = null;
      }
      contents[i] = inputContent(message.content, paths[i], caption);
      if (contents[i] == null) {
        separateCaptions[i] = null;
        skipped++;
      }
    }

    final ArrayList<TdApi.Function<?>> functions = new ArrayList<>();
    for (Target t : targets) {
      int i = 0;
      while (i < count) {
        final long albumId = messages[i].mediaAlbumId;
        int end = i + 1;
        if (albumId != 0) {
          while (end < count && messages[end].mediaAlbumId == albumId && messages[end].chatId == messages[i].chatId) {
            end++;
          }
        }
        final ArrayList<TdApi.InputMessageContent> group = new ArrayList<>();
        final ArrayList<TdApi.FormattedText> groupCaptions = new ArrayList<>();
        for (int j = i; j < end; j++) {
          if (contents[j] != null) {
            group.add(contents[j]);
            if (separateCaptions[j] != null) {
              groupCaptions.add(separateCaptions[j]);
            }
          }
        }
        if (group.size() > 1 && group.size() <= 10) {
          functions.add(new TdApi.SendMessageAlbum(t.chatId, t.topicId, null, t.options, group.toArray(new TdApi.InputMessageContent[0])));
        } else {
          for (TdApi.InputMessageContent content : group) {
            functions.addAll(TD.sendMessageText(t.chatId, t.topicId, null, t.options, content, target.maxMessageTextLength()));
          }
        }
        for (TdApi.FormattedText text : groupCaptions) {
          functions.addAll(TD.sendMessageText(t.chatId, t.topicId, null, t.options, new TdApi.InputMessageText(text, XgramSettings.defaultLinkPreviewOptions(), false), target.maxMessageTextLength()));
        }
        i = end;
      }
    }

    final String accountName = accountName(target.account());
    if (functions.isEmpty()) {
      UI.showToast(Lang.getString(R.string.XgramCrossAccountNothing, accountName), Toast.LENGTH_LONG);
      return;
    }
    target.runOnTdlibThread(() -> {
      for (TdApi.Function<?> function : functions) {
        target.client().send(function, target.messageHandler());
      }
    });
    final String where = targets.size() == 1 ? target.chatTitle(targets.get(0).chatId) : null;
    final String text;
    if (where != null) {
      text = skipped > 0 ? Lang.getString(R.string.XgramCrossAccountSentSkipped, where, accountName, skipped) : Lang.getString(R.string.XgramCrossAccountSent, where, accountName);
    } else {
      text = skipped > 0 ? Lang.getString(R.string.XgramCrossAccountSentChatsSkipped, targets.size(), accountName, skipped) : Lang.getString(R.string.XgramCrossAccountSentChats, targets.size(), accountName);
    }
    UI.showToast(text, skipped > 0 ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
  }

  /**
   * The text with what only makes sense on the messages' account left out: name mentions of people the other account
   * doesn't know (sending them would fail). Bold, links, spoilers, custom emoji and the rest stay.
   */
  private @Nullable TdApi.FormattedText sanitize (@Nullable TdApi.FormattedText text) {
    if (text == null || text.entities == null || text.entities.length == 0) {
      return text;
    }
    final ArrayList<TdApi.TextEntity> entities = new ArrayList<>(text.entities.length);
    for (TdApi.TextEntity entity : text.entities) {
      if (entity.type instanceof TdApi.TextEntityTypeMentionName && target.cache().user(((TdApi.TextEntityTypeMentionName) entity.type).userId) == null) {
        continue;
      }
      entities.add(entity);
    }
    return new TdApi.FormattedText(text.text, entities.toArray(new TdApi.TextEntity[0]));
  }

  /** The file a message's content is sent with, or null for content without one. */
  private static @Nullable TdApi.File fileOf (@Nullable TdApi.MessageContent content) {
    if (content == null) {
      return null;
    }
    if (content instanceof TdApi.MessagePhoto) {
      final TdApi.PhotoSize size = biggest(((TdApi.MessagePhoto) content).photo);
      return size != null ? size.photo : null;
    } else if (content instanceof TdApi.MessageVideo) {
      return ((TdApi.MessageVideo) content).video.video;
    } else if (content instanceof TdApi.MessageAnimation) {
      return ((TdApi.MessageAnimation) content).animation.animation;
    } else if (content instanceof TdApi.MessageAudio) {
      return ((TdApi.MessageAudio) content).audio.audio;
    } else if (content instanceof TdApi.MessageDocument) {
      return ((TdApi.MessageDocument) content).document.document;
    } else if (content instanceof TdApi.MessageVoiceNote) {
      return ((TdApi.MessageVoiceNote) content).voiceNote.voice;
    } else if (content instanceof TdApi.MessageVideoNote) {
      return ((TdApi.MessageVideoNote) content).videoNote.video;
    } else if (content instanceof TdApi.MessageSticker) {
      return ((TdApi.MessageSticker) content).sticker.sticker;
    }
    return null;
  }

  private static @Nullable TdApi.PhotoSize biggest (@Nullable TdApi.Photo photo) {
    if (photo == null || photo.sizes == null) {
      return null;
    }
    TdApi.PhotoSize best = null;
    for (TdApi.PhotoSize size : photo.sizes) {
      if (size != null && size.photo != null && (best == null || (long) size.width * size.height > (long) best.width * best.height)) {
        best = size;
      }
    }
    return best;
  }

  /** The new message's content: the file from {@code path}, the caption given (null: none). Null when it can't be sent again. */
  private static @Nullable TdApi.InputMessageContent inputContent (@NonNull TdApi.MessageContent content, @Nullable String path, @Nullable TdApi.FormattedText caption) {
    final TdApi.InputFile file = path != null ? new TdApi.InputFileLocal(path) : null;
    switch (content.getConstructor()) {
      case TdApi.MessageText.CONSTRUCTOR: {
        final TdApi.MessageText text = (TdApi.MessageText) content;
        if (caption == null) {
          return null; // an empty text
        }
        return new TdApi.InputMessageText(caption, text.linkPreviewOptions != null ? text.linkPreviewOptions : XgramSettings.defaultLinkPreviewOptions(), false);
      }
      case TdApi.MessagePhoto.CONSTRUCTOR: {
        final TdApi.MessagePhoto photo = (TdApi.MessagePhoto) content;
        final TdApi.PhotoSize size = biggest(photo.photo);
        if (file == null || size == null) {
          return null;
        }
        return new TdApi.InputMessagePhoto(new TdApi.InputPhoto(file, null, null, null, size.width, size.height), caption, photo.showCaptionAboveMedia, null, photo.hasSpoiler);
      }
      case TdApi.MessageVideo.CONSTRUCTOR: {
        final TdApi.MessageVideo video = (TdApi.MessageVideo) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageVideo(new TdApi.InputVideo(file, null, null, 0, null, video.video.duration, video.video.width, video.video.height, video.video.supportsStreaming), caption, video.showCaptionAboveMedia, null, video.hasSpoiler);
      }
      case TdApi.MessageAnimation.CONSTRUCTOR: {
        final TdApi.MessageAnimation animation = (TdApi.MessageAnimation) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageAnimation(new TdApi.InputAnimation(file, null, null, animation.animation.duration, animation.animation.width, animation.animation.height), caption, animation.showCaptionAboveMedia, animation.hasSpoiler);
      }
      case TdApi.MessageAudio.CONSTRUCTOR: {
        final TdApi.MessageAudio audio = (TdApi.MessageAudio) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageAudio(new TdApi.InputAudio(file, null, audio.audio.duration, audio.audio.title, audio.audio.performer), caption);
      }
      case TdApi.MessageDocument.CONSTRUCTOR: {
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageDocument(new TdApi.InputDocument(file, null, true), caption);
      }
      case TdApi.MessageVoiceNote.CONSTRUCTOR: {
        final TdApi.MessageVoiceNote voice = (TdApi.MessageVoiceNote) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageVoiceNote(new TdApi.InputVoiceNote(file, voice.voiceNote.duration, voice.voiceNote.waveform), caption, null);
      }
      case TdApi.MessageVideoNote.CONSTRUCTOR: {
        final TdApi.MessageVideoNote videoNote = (TdApi.MessageVideoNote) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageVideoNote(new TdApi.InputVideoNote(file, null, videoNote.videoNote.duration, videoNote.videoNote.length), null);
      }
      case TdApi.MessageSticker.CONSTRUCTOR: {
        final TdApi.MessageSticker sticker = (TdApi.MessageSticker) content;
        if (file == null) {
          return null;
        }
        return new TdApi.InputMessageSticker(new TdApi.InputSticker(file, null, sticker.sticker.width, sticker.sticker.height), sticker.sticker.emoji);
      }
      case TdApi.MessageLocation.CONSTRUCTOR:
        return new TdApi.InputMessageLocation(((TdApi.MessageLocation) content).location);
      case TdApi.MessageVenue.CONSTRUCTOR:
        return new TdApi.InputMessageVenue(((TdApi.MessageVenue) content).venue);
      case TdApi.MessageContact.CONSTRUCTOR:
        return new TdApi.InputMessageContact(((TdApi.MessageContact) content).contact);
      case TdApi.MessageDice.CONSTRUCTOR:
        return new TdApi.InputMessageDice(((TdApi.MessageDice) content).emoji, false);
    }
    return null;
  }

  /** An empty content of the kind a message is sent again as, to check the chat's permissions for it. */
  private static @Nullable TdApi.InputMessageContent restrictionProbe (@Nullable TdApi.MessageContent content) {
    if (content == null) {
      return null;
    }
    switch (content.getConstructor()) {
      case TdApi.MessageText.CONSTRUCTOR:
        return new TdApi.InputMessageText();
      case TdApi.MessagePhoto.CONSTRUCTOR:
        return new TdApi.InputMessagePhoto();
      case TdApi.MessageVideo.CONSTRUCTOR:
        return new TdApi.InputMessageVideo();
      case TdApi.MessageAnimation.CONSTRUCTOR:
        return new TdApi.InputMessageAnimation();
      case TdApi.MessageAudio.CONSTRUCTOR:
        return new TdApi.InputMessageAudio();
      case TdApi.MessageDocument.CONSTRUCTOR:
        return new TdApi.InputMessageDocument();
      case TdApi.MessageVoiceNote.CONSTRUCTOR:
        return new TdApi.InputMessageVoiceNote();
      case TdApi.MessageVideoNote.CONSTRUCTOR:
        return new TdApi.InputMessageVideoNote();
      case TdApi.MessageSticker.CONSTRUCTOR:
        return new TdApi.InputMessageSticker();
      case TdApi.MessageLocation.CONSTRUCTOR:
        return new TdApi.InputMessageLocation();
      case TdApi.MessageVenue.CONSTRUCTOR:
        return new TdApi.InputMessageVenue();
      case TdApi.MessageContact.CONSTRUCTOR:
        return new TdApi.InputMessageContact();
      case TdApi.MessageDice.CONSTRUCTOR:
        return new TdApi.InputMessageDice(((TdApi.MessageDice) content).emoji, false);
    }
    return null;
  }
}
