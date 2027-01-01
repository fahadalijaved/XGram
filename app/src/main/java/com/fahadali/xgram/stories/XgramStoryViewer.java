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
package com.fahadali.xgram.stories;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.text.InputType;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3MediaChrome;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.chats.XgramStories;
import com.fahadali.xgram.ghost.XgramGhost;
import com.fahadali.xgram.media.XgramLoadingView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageFileLocal;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDataSource;
import org.thunderdog.challegram.telegram.TdlibFilesManager;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AvatarView;
import org.thunderdog.challegram.widget.EmojiTextView;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.concurrent.TimeUnit;

import me.vkryl.android.animator.FactorAnimator;

/**
 * XGram: the story viewer, as in official Telegram: full screen on black, a bar per story of the chat at the top (the
 * current one filling: photos for 6 seconds, videos as they play), the chat's photo, name and the story's time under
 * them, ✕ and ⋮. A tap on the left goes back, anywhere else forward; holding pauses; a sideways swipe goes to the
 * previous or next chat with stories (the order of the stories row), a swipe down closes. At the bottom the caption,
 * and Reply privately… with ❤ for someone else's story, or who saw it for your own.
 * <p>
 * It grows out of the photo it was opened from (the stories row, the chat list) and goes back into the shown chat's one;
 * the next person's stories come in beside the shown ones, under the finger. Reduce motion: fades only.
 * <p>
 * Each story is marked as seen once it's on screen (OpenStory, CloseStory when it leaves), unless ghost mode hides
 * views or you chose to look without being seen (Ghost mode › Ask before viewing stories).
 * <p>
 * Shown like Telegram X's own full-screen viewers (the media viewer, view-once media): a popup over the activity, so
 * back closes it and nothing in the navigation stack changes.
 */
public final class XgramStoryViewer extends ViewController<Void> implements PopupLayout.AnimatedPopupProvider, PopupLayout.TouchSectionProvider {

  private static final long PHOTO_DURATION_MS = 6000L;
  private static final long HOLD_DELAY_MS = 200L;
  private static final int CAPTION_LINES = 3;
  /** Between two chats' pages while one gives way to the other. */
  private static final float PAGE_GAP_DP = 12f;
  /** The header and the reply bar are as wide as the story, but at least this wide (a story in a short window is narrow). */
  private static final float MIN_CHROME_WIDTH_DP = 340f;

  /**
   * Opens the viewer at {@code chatId}'s stories ({@code stories}; null: not loaded yet, it loads them itself);
   * {@code order} is every chat to swipe through (null: only this one).
   */
  public static void open (ViewController<?> c, @Nullable long[] order, long chatId, @Nullable TdApi.ChatActiveStories active, @Nullable TdApi.Story[] stories) {
    if (stories != null && stories.length == 0) {
      UI.showToast(R.string.XgramStoriesNone, Toast.LENGTH_SHORT);
      return;
    }
    if (isShowing(c)) {
      return; // a second tap while the first one opened it
    }
    long[] ids = order;
    int start = -1;
    if (ids != null) {
      for (int i = 0; i < ids.length; i++) {
        if (ids[i] == chatId) {
          start = i;
          break;
        }
      }
    }
    if (start == -1) {
      ids = new long[] {chatId};
      start = 0;
    }
    final Entry[] entries = new Entry[ids.length];
    for (int i = 0; i < ids.length; i++) {
      entries[i] = new Entry(ids[i]);
    }
    entries[start].active = active;
    entries[start].stories = stories;
    final XgramStoryViewer viewer = new XgramStoryViewer(c.context(), c.tdlib(), c, entries, start, order != null);
    viewer.show();
  }

  /** Whether a story viewer is open over {@code c}'s activity. */
  public static boolean isShowing (ViewController<?> c) {
    final PopupLayout popup = c.context().getCurrentPopupWindow();
    return popup != null && popup.getBoundController() instanceof XgramStoryViewer && !popup.isWindowHidden();
  }

  /** One chat with stories: loaded when the viewer gets to it. */
  private static final class Entry {
    final long chatId;
    @Nullable TdApi.ChatActiveStories active;
    @Nullable TdApi.Story[] stories;
    boolean loading;
    int index = -1;

    Entry (long chatId) {
      this.chatId = chatId;
    }

    /** The story to show: the one it was left at, or the first one not seen yet; null while there is none. */
    @Nullable TdApi.Story story () {
      if (stories == null || stories.length == 0) {
        return null;
      }
      if (index < 0 || index >= stories.length) {
        index = firstIndex(this);
      }
      return stories[index];
    }
  }

  private final ViewController<?> opener;
  private final Entry[] entries;
  /** Opened from the stories row (it goes back into it), not from a chat's photo in the list. */
  private final boolean fromRow;
  private int chatIndex;
  private int lastDirection = 1;

  private XgramStoryViewer (Context context, Tdlib tdlib, ViewController<?> opener, Entry[] entries, int startIndex, boolean fromRow) {
    super(context, tdlib);
    this.opener = opener;
    this.entries = entries;
    this.chatIndex = startIndex;
    this.fromRow = fromRow;
  }

  @Override
  public int getId () {
    return 0;
  }

  // Views

  private PopupLayout popupView;
  private RootView rootView;
  private Page page; // the chat shown
  private @Nullable Page side; // the neighbour a sideways swipe brings in (kept for the next one)

  private static boolean xgram () {
    return XgramExpressive.isEnabled();
  }

  private static int white (float alpha) {
    return XgramM3MediaChrome.white(alpha);
  }

  @Override
  protected View onCreateView (Context context) {
    popupView = new PopupLayout(context);
    popupView.setOverlayStatusBar(true);
    popupView.setTouchProvider(this);
    popupView.setNeedRootInsets();
    popupView.init(true);
    popupView.setIgnoreAllInsets(true);
    popupView.setBoundController(this);
    popupView.setDisableCancelOnTouchDown(true);
    popupView.setActivityListener(new BaseActivity.ActivityListener() {
      @Override
      public void onActivityPause () {
        activityPaused = true;
        syncPlayer();
      }

      @Override
      public void onActivityResume () {
        activityPaused = false;
        lastTickTime = 0;
        syncPlayer();
      }

      @Override
      public void onActivityDestroy () { }

      @Override
      public void onActivityPermissionResult (int code, boolean granted) { }
    });

    rootView = new RootView(context);
    rootView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    page = new Page(context);
    rootView.addView(page.view);
    return rootView;
  }

  private static FrameLayout.LayoutParams fill () {
    return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
  }

  /** One chat's stories on screen: the story in its 9:16 card, the header over its top, the caption and the reply bar. */
  private final class Page {
    final FrameLayout view, card;
    final MediaView mediaView;
    final VideoFrame videoFrame;
    final TextureView textureView;
    final TextView unsupportedView, nameView, timeView, replyView, viewsView;
    final View dimView;
    final XgramLoadingView loadingView;
    final LinearLayout headerBox, bottomBox, actionsRow;
    final BarsView barsView;
    final AvatarView avatarView;
    final CaptionScroll captionScroll;
    final EmojiTextView captionView;
    final ImageView heartView;

    boolean unsupported, captionExpanded;

    // The shape it shows in while it opens or closes (the photo's circle to the whole page), in its own coordinates
    private final Rect clip = new Rect();
    private float clipRadius;

    Page (Context context) {
      view = new FrameLayout(context);
      view.setLayoutParams(fill());
      view.setOutlineProvider(new ViewOutlineProvider() {
        @Override
        public void getOutline (View v, Outline outline) {
          outline.setRoundRect(clip, clipRadius);
        }
      });

      // The story, in a card with rounded corners
      card = new FrameLayout(context);
      card.setOutlineProvider(new ViewOutlineProvider() {
        @Override
        public void getOutline (View v, Outline outline) {
          outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Screen.dp(12f));
        }
      });
      card.setClipToOutline(true);
      card.setBackgroundColor(0xff000000); // around a photo of another shape, also while the page is pulled down over the chats
      view.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

      mediaView = new MediaView(context);
      card.addView(mediaView, fill());

      videoFrame = new VideoFrame(context);
      textureView = new TextureView(context);
      textureView.setAlpha(0f);
      videoFrame.addView(textureView, fill());
      card.addView(videoFrame, fill());

      unsupportedView = new TextView(context);
      unsupportedView.setText(Lang.getString(R.string.XgramStoryUnsupported));
      unsupportedView.setTextColor(white(.8f));
      unsupportedView.setGravity(Gravity.CENTER);
      unsupportedView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
      unsupportedView.setPadding(Screen.dp(32f), 0, Screen.dp(32f), 0);
      unsupportedView.setVisibility(View.GONE);
      card.addView(unsupportedView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

      // Behind the header, so its white text reads on a white photo too
      final View topShade = new View(context);
      topShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x99000000, 0x73000000, 0x40000000, 0x00000000}));
      card.addView(topShade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(120f), Gravity.TOP));

      // Behind a long caption while it's open
      dimView = new View(context);
      dimView.setBackgroundColor(0x99000000);
      dimView.setAlpha(0f);
      card.addView(dimView, fill());

      loadingView = new XgramLoadingView(context, xgram() ? XgramM3MediaChrome.onMedia(XgramExpressive.ON_PRIMARY_CONTAINER) : 0xffffffff, xgram() ? XgramM3MediaChrome.onMedia(XgramExpressive.PRIMARY_CONTAINER) : 0);
      card.addView(loadingView, new FrameLayout.LayoutParams(Screen.dp(XgramLoadingView.SIZE_DP), Screen.dp(XgramLoadingView.SIZE_DP), Gravity.CENTER));

      // Top: the bars, then the chat and the buttons
      headerBox = new LinearLayout(context);
      headerBox.setOrientation(LinearLayout.VERTICAL);
      view.addView(headerBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

      barsView = new BarsView(context);
      headerBox.addView(barsView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(6f)));

      final LinearLayout headerRow = new LinearLayout(context);
      headerRow.setOrientation(LinearLayout.HORIZONTAL);
      headerRow.setGravity(Gravity.CENTER_VERTICAL);
      headerRow.setPadding(Screen.dp(12f), 0, Screen.dp(4f), Screen.dp(8f));
      headerBox.addView(headerRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

      final LinearLayout chatBox = new LinearLayout(context);
      chatBox.setOrientation(LinearLayout.HORIZONTAL);
      chatBox.setGravity(Gravity.CENTER_VERTICAL);
      chatBox.setOnClickListener(v -> openCurrentChat());
      headerRow.addView(chatBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

      avatarView = new AvatarView(context);
      chatBox.addView(avatarView, new LinearLayout.LayoutParams(Screen.dp(36f), Screen.dp(36f)));

      final LinearLayout namesBox = new LinearLayout(context);
      namesBox.setOrientation(LinearLayout.VERTICAL);
      final LinearLayout.LayoutParams namesParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      namesParams.leftMargin = Screen.dp(10f);
      chatBox.addView(namesBox, namesParams);

      nameView = newText(context, 0xffffffff, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_TITLE_S) : 15f,
        xgram() ? XgramExpressive.typeface(XgramExpressive.TS_TITLE_S, true) : Fonts.getRobotoMedium());
      namesBox.addView(nameView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      timeView = newText(context, white(.85f), xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_S) : 13f,
        xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_S, false) : Fonts.getRobotoRegular());
      namesBox.addView(timeView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      final ImageView moreButton = newIconButton(context, R.drawable.baseline_more_vert_24, R.string.XgramStoryMore);
      moreButton.setOnClickListener(v -> showMenu());
      headerRow.addView(moreButton, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));

      final ImageView closeButton = newIconButton(context, R.drawable.baseline_close_24, R.string.XgramStoryClose);
      closeButton.setOnClickListener(v -> close());
      headerRow.addView(closeButton, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));

      // Bottom: the caption, then Reply privately… and ❤ (someone else's) or who saw it (yours), over a shade
      bottomBox = new LinearLayout(context);
      bottomBox.setOrientation(LinearLayout.VERTICAL);
      bottomBox.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xb3000000, 0xa6000000, 0x73000000, 0x00000000}));
      view.addView(bottomBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

      captionView = new EmojiTextView(context);
      captionView.setTextColor(0xffffffff);
      captionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_L) : 15f);
      captionView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_L, false) : Fonts.getRobotoRegular());
      captionView.setShadowLayer(Screen.dp(2f), 0f, Screen.dp(.5f), 0x80000000);
      captionView.setMaxLines(CAPTION_LINES);
      captionView.setEllipsize(TextUtils.TruncateAt.END);
      captionView.setPadding(Screen.dp(16f), Screen.dp(8f), Screen.dp(16f), Screen.dp(8f));
      captionView.setOnClickListener(v -> toggleCaption());
      captionView.setClickable(false);
      captionView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> updateCaptionClickable());
      captionScroll = new CaptionScroll(context);
      captionScroll.addView(captionView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      final LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      captionParams.topMargin = Screen.dp(48f); // the shade's room above the text
      bottomBox.addView(captionScroll, captionParams);

      actionsRow = new LinearLayout(context);
      actionsRow.setOrientation(LinearLayout.HORIZONTAL);
      actionsRow.setGravity(Gravity.CENTER_VERTICAL);
      actionsRow.setPadding(Screen.dp(12f), Screen.dp(4f), Screen.dp(8f), Screen.dp(4f));
      bottomBox.addView(actionsRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      replyView = new TextView(context);
      replyView.setText(Lang.getString(R.string.XgramStoryReplyPrivately));
      replyView.setSingleLine(true);
      replyView.setEllipsize(TextUtils.TruncateAt.END);
      replyView.setGravity(Gravity.CENTER_VERTICAL);
      replyView.setTextColor(white(.8f));
      replyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_L) : 15f);
      replyView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_L, false) : Fonts.getRobotoRegular());
      replyView.setPadding(Screen.dp(18f), 0, Screen.dp(18f), 0);
      replyView.setBackground(newPill());
      replyView.setOnClickListener(v -> reply());
      actionsRow.addView(replyView, new LinearLayout.LayoutParams(0, Screen.dp(48f), 1f));

      heartView = newIconButton(context, R.drawable.baseline_favorite_24, R.string.XgramStoryReact);
      heartView.setOnClickListener(v -> toggleReaction());
      final LinearLayout.LayoutParams heartParams = new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f));
      heartParams.leftMargin = Screen.dp(8f);
      actionsRow.addView(heartView, heartParams);

      viewsView = new TextView(context);
      viewsView.setSingleLine(true);
      viewsView.setGravity(Gravity.CENTER_VERTICAL);
      viewsView.setTextColor(0xffffffff);
      viewsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_LABEL_L) : 14f);
      viewsView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false) : Fonts.getRobotoMedium());
      viewsView.setPadding(Screen.dp(14f), 0, Screen.dp(18f), 0);
      viewsView.setCompoundDrawablePadding(Screen.dp(8f));
      final android.graphics.drawable.Drawable eye = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.baseline_visibility_24);
      if (eye != null) {
        final android.graphics.drawable.Drawable tinted = eye.mutate();
        tinted.setColorFilter(new android.graphics.PorterDuffColorFilter(0xffffffff, android.graphics.PorterDuff.Mode.SRC_IN));
        viewsView.setCompoundDrawablesWithIntrinsicBounds(tinted, null, null, null);
      }
      viewsView.setBackground(newPill());
      viewsView.setOnClickListener(v -> showViewers());
      actionsRow.addView(viewsView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f)));
    }

    private TextView newText (Context context, int color, float size, Typeface typeface) {
      final TextView text = new TextView(context);
      text.setSingleLine(true);
      text.setEllipsize(TextUtils.TruncateAt.END);
      text.setTextColor(color);
      text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
      text.setTypeface(typeface);
      text.setShadowLayer(Screen.dp(2f), 0f, Screen.dp(.5f), 0x80000000);
      return text;
    }

    // What it shows

    void bindChat (long chatId) {
      if (chatId == tdlib.selfChatId()) {
        avatarView.setUser(tdlib, tdlib.myUserId(), false); // your photo, not Saved Messages' bookmark
        nameView.setText(tdlib.chatTitle(chatId, false, false));
      } else {
        avatarView.setChat(tdlib, tdlib.chat(chatId));
        nameView.setText(tdlib.chatTitle(chatId));
      }
    }

    /** Its stories aren't here yet: the chat's photo and name, and that they're loading. */
    void bindLoading (Entry entry) {
      bindChat(entry.chatId);
      mediaView.request(null, null, false);
      hideVideo();
      unsupported = false;
      unsupportedView.setVisibility(View.GONE);
      final TdApi.ChatActiveStories known = entry.active != null ? entry.active : tdlib.chatActiveStories(entry.chatId);
      barsView.set(known != null && known.stories != null ? known.stories.length : 0, 0, 0f);
      timeView.setText("");
      bottomBox.setVisibility(View.INVISIBLE);
      setCaptionExpanded(false, false);
      loadingView.setLoading(true);
    }

    /** {@code sameChat}: the picture before it stays until this one has something to show, not a black blink. */
    void bindStory (Entry entry, TdApi.Story story, boolean sameChat) {
      bindChat(entry.chatId);
      barsView.set(entry.stories != null ? entry.stories.length : 0, entry.index, 0f);
      timeView.setText(Lang.getRelativeTimestamp(story.date, TimeUnit.SECONDS));
      loadingView.setLoading(false);
      bindMedia(story, sameChat);
      bindBottom(entry, story);
    }

    private void bindMedia (TdApi.Story story, boolean sameChat) {
      hideVideo();
      unsupported = false;
      final TdApi.StoryContent content = story.content;
      final TdApi.Photo photo = photoOf(content);
      final TdApi.StoryVideo video = videoOf(content);
      if (photo != null) {
        final ImageFile preview = photo.minithumbnail != null ? new ImageFileLocal(photo.minithumbnail) : null;
        if (preview != null) {
          preview.setScaleType(ImageFile.FIT_CENTER);
        }
        ImageFile full = null;
        final TdApi.PhotoSize biggest = biggest(photo.sizes);
        if (biggest != null) {
          full = new ImageFile(tdlib, biggest.photo);
          full.setScaleType(ImageFile.FIT_CENTER);
          full.setNoBlur();
          full.setNeedCancellation(true);
          full.setSize(Math.min(2560, Math.max(biggest.width, biggest.height))); // full size (a story is 1080x1920): the 1024px cap made it soft
        }
        mediaView.request(preview, full, sameChat);
      } else if (video != null) {
        final ImageFile preview = video.minithumbnail != null ? new ImageFileLocal(video.minithumbnail) : null;
        if (preview != null) {
          preview.setScaleType(ImageFile.FIT_CENTER);
        }
        final ImageFile thumb = video.thumbnail != null ? TD.toImageFile(tdlib, video.thumbnail) : null;
        if (thumb != null) {
          thumb.setScaleType(ImageFile.FIT_CENTER);
        }
        mediaView.request(preview, thumb, sameChat);
        videoFrame.setVideoSize(video.width, video.height);
      } else {
        mediaView.request(null, null, false);
        unsupported = true;
      }
      unsupportedView.setVisibility(unsupported ? View.VISIBLE : View.GONE);
    }

    private void hideVideo () {
      textureView.animate().cancel();
      textureView.setAlpha(0f);
    }

    private void bindBottom (Entry entry, TdApi.Story story) {
      bottomBox.setVisibility(View.VISIBLE);
      final CharSequence caption = story.caption != null && !TextUtils.isEmpty(story.caption.text) ? TD.toDisplayCharSequence(story.caption) : null;
      setCaptionExpanded(false, false);
      captionView.setText(caption);
      captionScroll.setVisibility(TextUtils.isEmpty(caption) ? View.GONE : View.VISIBLE);

      final boolean own = isOwn(entry, story);
      replyView.setVisibility(!own && story.canBeReplied ? View.VISIBLE : View.GONE);
      heartView.setVisibility(!own ? View.VISIBLE : View.GONE);
      updateHeart(story);
      if (own) {
        final int views = story.interactionInfo != null ? story.interactionInfo.viewCount : 0;
        viewsView.setText(views > 0 ? Lang.getString(R.string.XgramStoryViewersTitle, views) : Lang.getString(R.string.XgramStoryNoViewers));
        viewsView.setEnabled(story.canGetInteractions);
        viewsView.setVisibility(View.VISIBLE);
      } else {
        viewsView.setVisibility(View.GONE);
      }
      actionsRow.setVisibility(replyView.getVisibility() == View.VISIBLE || heartView.getVisibility() == View.VISIBLE || viewsView.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
    }

    void updateHeart (TdApi.Story story) {
      final boolean reacted = story.chosenReactionType != null;
      final int color = reacted ? (xgram() ? XgramM3MediaChrome.onMedia(XgramExpressive.ERROR) : 0xffff4b5c) : white(.85f);
      heartView.setColorFilter(color);
      heartView.setContentDescription(Lang.getString(reacted ? R.string.XgramStoryUnreact : R.string.XgramStoryReact));
    }

    /** The heart pops as it's tapped. */
    void popHeart () {
      if (XgramMotion.reduce()) {
        return;
      }
      heartView.animate().cancel();
      heartView.setScaleX(.7f);
      heartView.setScaleY(.7f);
      heartView.animate().scaleX(1f).scaleY(1f)
        .setDuration(XgramAppMotion.duration(XgramExpressive.SPATIAL_FAST, 210L))
        .setInterpolator(XgramAppMotion.interp(XgramExpressive.SPATIAL_FAST, new OvershootInterpolator()))
        .start();
    }

    void setCaptionExpanded (boolean expanded, boolean animated) {
      if (captionExpanded != expanded) {
        captionExpanded = expanded;
        captionView.setMaxLines(expanded ? Integer.MAX_VALUE : CAPTION_LINES);
        captionScroll.setExpanded(expanded);
        captionScroll.scrollTo(0, 0);
        if (animated) {
          captionView.setAlpha(.3f);
          captionView.animate().alpha(1f).setDuration(180L).start();
        }
      }
      dimView.animate().cancel();
      if (!animated) {
        captionView.animate().cancel();
        captionView.setAlpha(1f);
      }
      if (animated) {
        dimView.animate().alpha(expanded ? 1f : 0f).setDuration(180L).start();
      } else {
        dimView.setAlpha(expanded ? 1f : 0f);
      }
    }

    /** Tapping the caption does something only when there's more of it to see: else the tap goes to the next story. */
    private void updateCaptionClickable () {
      boolean more = captionExpanded;
      final Layout layout = captionView.getLayout();
      if (!more && layout != null) {
        final int lines = layout.getLineCount();
        more = lines > CAPTION_LINES || (lines > 0 && layout.getEllipsisCount(lines - 1) > 0);
      }
      if (captionView.isClickable() != more) {
        captionView.setClickable(more);
      }
    }

    /** Nothing of a story in it (it waits beside the shown one). */
    void clear () {
      mediaView.request(null, null, false);
      hideVideo();
      loadingView.setLoading(false);
    }

    void destroy () {
      view.animate().cancel();
      mediaView.destroy();
      avatarView.performDestroy();
      captionView.performDestroy();
    }

    // Where it is

    /**
     * As in Telegram: the story in a 9:16 card with rounded corners right under the status bar (the header over its
     * top), the reply bar under it; the header and the bar are as wide as the card where that is narrower than the
     * window (unfolded, sideways), not stretched over the whole of it.
     */
    void layoutIn (int width, int height, int top, int bottom) {
      if (width <= 0 || height <= 0) {
        return;
      }
      final int room = Math.max(1, height - top - bottom);
      int boxHeight = Math.round(width * 16f / 9f), boxWidth = width;
      if (boxHeight > room) {
        boxHeight = room;
        boxWidth = Math.round(room * 9f / 16f);
      }
      final int chromeWidth = Math.min(width, Math.max(boxWidth, Screen.dp(MIN_CHROME_WIDTH_DP)));
      place(card, boxWidth, boxHeight, top);
      place(headerBox, chromeWidth, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
      place(bottomBox, chromeWidth, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
      captionScroll.setMaxHeight(Math.round(room * .5f));
      if (headerBox.getPaddingTop() != top + Screen.dp(6f)) {
        headerBox.setPadding(0, top + Screen.dp(6f), 0, 0);
      }
      if (bottomBox.getPaddingBottom() != bottom + Screen.dp(8f)) {
        bottomBox.setPadding(0, 0, 0, bottom + Screen.dp(8f));
      }
    }

    private void place (View v, int width, int height, int topMargin) {
      final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) v.getLayoutParams();
      if (params.width != width || params.height != height || params.topMargin != topMargin) {
        params.width = width;
        params.height = height;
        params.topMargin = topMargin;
        v.forceLayout();
        view.forceLayout(); // measured right after (called while the viewer measures)
      }
    }

    void setClip (int left, int top, int right, int bottom, float radius) {
      clip.set(left, top, right, bottom);
      clipRadius = radius;
      view.setClipToOutline(true);
      view.invalidateOutline();
    }

    void clearClip () {
      if (view.getClipToOutline()) {
        view.setClipToOutline(false);
      }
    }
  }

  private static @Nullable TdApi.Photo photoOf (@Nullable TdApi.StoryContent content) {
    return content instanceof TdApi.StoryContentPhoto ? ((TdApi.StoryContentPhoto) content).photo : null;
  }

  private static @Nullable TdApi.StoryVideo videoOf (@Nullable TdApi.StoryContent content) {
    final TdApi.StoryVideo video = content instanceof TdApi.StoryContentVideo ? ((TdApi.StoryContentVideo) content).video : null;
    return video != null && video.video != null ? video : null;
  }

  private static ImageView newIconButton (Context context, int icon, int description) {
    final ImageView view = new ImageView(context);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageResource(icon);
    view.setColorFilter(0xffffffff);
    view.setContentDescription(Lang.getString(description));
    if (xgram()) {
      XgramM3MediaChrome.iconButton(view);
    } else {
      RippleSupport.setTransparentWhiteSelector(view);
    }
    return view;
  }

  private static android.graphics.drawable.Drawable newPill () {
    final GradientDrawable pill = new GradientDrawable(), mask = new GradientDrawable();
    pill.setCornerRadius(Screen.dp(xgram() ? 24f : 6f));
    mask.setCornerRadius(Screen.dp(xgram() ? 24f : 6f));
    mask.setColor(0xffffffff);
    if (xgram()) {
      pill.setColor(white(.16f)); // M3E: a filled, fully rounded field on media
    } else {
      pill.setColor(0x00000000);
      pill.setStroke(Math.max(1, Screen.dp(1f)), white(.45f));
    }
    return new RippleDrawable(ColorStateList.valueOf(white(.2f)), pill, mask);
  }

  // Showing and hiding

  private boolean shown, closing, activityPaused;
  private @Nullable ValueAnimator revealAnimator;
  private float reveal; // 0: closed (in the photo it opened from), 1: open
  private @Nullable RectF source; // that photo, in the viewer's coordinates
  private float dragX, dragY; // how far the finger took the page

  private void show () {
    getValue();
    popupView.showAnimatedPopupView(rootView, this);
  }

  /** Closes the viewer (animated). */
  public void close () {
    if (!closing && popupView != null) {
      popupView.hideWindow(true);
    }
  }

  @Override
  public void prepareShowAnimation () {
    setReveal(0f);
    setChat(chatIndex, 1);
  }

  @Override
  public void launchShowAnimation (PopupLayout popup) {
    source = findSource();
    animateReveal(1f, 0f, () -> {
      if (!closing && !isDestroyed()) {
        shown = true;
        lastTickTime = 0;
        popupView.onCustomShowComplete();
        syncPlayer();
      }
    });
    scheduleTick();
  }

  @Override
  public boolean launchHideAnimation (PopupLayout popup, FactorAnimator originalAnimatorIgnored) {
    closing = true;
    shown = false;
    syncPlayer();
    final float velocity = closeVelocity;
    closeVelocity = 0f;
    dropSpring.cancel();
    pagerSpring.cancel();
    if (switching) {
      finishSwitch(); // it closes into the photo of the chat it was going to
    }
    hideSide();
    if (!closeInPlace) {
      if (dragX == 0f && dragY == 0f) {
        scrollRowTo(currentChatId()); // unseen while the viewer covers it
      }
      source = findSource();
    } else {
      source = null;
    }
    animateReveal(0f, velocity, () -> {
      if (!isDestroyed()) {
        popupView.onCustomHideAnimationComplete();
      }
    });
    return true;
  }

  private void animateReveal (float to, float velocity, Runnable after) {
    if (revealAnimator != null) {
      final ValueAnimator running = revealAnimator;
      revealAnimator = null;
      running.cancel();
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(reveal, to);
    if (XgramMotion.reduce()) {
      animator.setDuration(150L); // a fade
    } else if (xgram()) {
      XgramMotion.applySpring(animator, to == 1f ? XgramExpressive.SPATIAL_DEFAULT : XgramExpressive.STD_SPATIAL_DEFAULT, velocity, 600L);
    } else {
      animator.setDuration(to == 1f ? 240L : 200L);
      animator.setInterpolator(new DecelerateInterpolator(1.5f));
    }
    animator.addUpdateListener(a -> {
      if (revealAnimator == a) {
        setReveal((float) a.getAnimatedValue());
      }
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (revealAnimator == animation) {
          revealAnimator = null;
          after.run();
        }
      }
    });
    revealAnimator = animator;
    animator.start();
  }

  private void setReveal (float reveal) {
    this.reveal = reveal;
    applyPlace();
    context().setPhotoRevealFactor(XgramMotion.clamp01(reveal));
  }

  /** How much of the black behind the page shows: it goes as the viewer closes, and as the page is pulled down. */
  private float backgroundAlpha () {
    final int height = rootView.getHeight();
    final float pulled = height > 0 ? Math.min(1f, Math.max(0f, dragY) / (height * .6f)) : 0f;
    return XgramMotion.clamp01(reveal) * (1f - pulled);
  }

  private float cardCenterX (Page p) {
    return p.card.getLeft() + p.card.getWidth() / 2f;
  }

  private float cardCenterY (Page p) {
    return p.card.getTop() + p.card.getHeight() / 2f;
  }

  /**
   * Puts the page where the finger and the opening or closing have it. Open, it rests or follows the finger; closed, it
   * is the photo it opens from: the story's card at the photo's size, in its circle. In between, everything goes
   * straight from one to the other (view properties and an outline only: nothing is laid out or drawn again).
   */
  private void applyPlace () {
    final Page page = this.page;
    if (page == null) {
      return;
    }
    final View view = page.view;
    final int width = view.getWidth(), height = view.getHeight(), cardWidth = page.card.getWidth();
    final float cx = cardCenterX(page), cy = cardCenterY(page);
    final float pulled = height > 0 ? Math.min(1f, Math.max(0f, dragY) / height) : 0f;
    float x = dragX, y = dragY, scale = 1f - .2f * pulled, alpha = 1f;
    boolean clipped = false;
    if (reveal != 1f) {
      final float f = XgramMotion.clamp01(reveal);
      if (source != null && cardWidth > 0 && !XgramMotion.reduce()) {
        scale = XgramMotion.lerp(source.width() / cardWidth, scale, reveal);
        x = XgramMotion.lerp(source.centerX() - cx, x, reveal);
        y = XgramMotion.lerp(source.centerY() - cy, y, reveal);
        alpha = Math.min(1f, f / .3f); // the photo under it gives way to the story
        if (f < 1f) {
          final float radius = cardWidth / 2f;
          page.setClip(
            Math.round(XgramMotion.lerp(cx - radius, 0f, f)), Math.round(XgramMotion.lerp(cy - radius, 0f, f)),
            Math.round(XgramMotion.lerp(cx + radius, width, f)), Math.round(XgramMotion.lerp(cy + radius, height, f)),
            radius * (1f - f)
          );
          clipped = true;
        }
      } else {
        alpha = f;
        if (!XgramMotion.reduce()) {
          scale *= XgramMotion.lerp(.92f, 1f, reveal);
          if (closing && dragY > 0f) {
            y += height * .25f * (1f - f); // thrown down: it goes on down
          }
        }
      }
    }
    if (!clipped) {
      page.clearClip();
    }
    view.setPivotX(cx);
    view.setPivotY(cy);
    view.setTranslationX(x);
    view.setTranslationY(y);
    view.setScaleX(scale);
    view.setScaleY(scale);
    view.setAlpha(alpha);
    if (side != null && sideIndex != -1) {
      side.view.setTranslationX(dragX + sideDirection * pageStep());
    }
    applyChrome();
    rootView.invalidate(); // the black behind
    if (!isDestroyed()) {
      // White status bar icons over the black, the screen's own once it's mostly gone
      context().xgramSetLightStatusBarOverride(backgroundAlpha() > .5f ? Boolean.FALSE : null);
    }
  }

  private float chrome = 1f; // holding a story hides the header and the bar
  private @Nullable ValueAnimator chromeAnimator;

  private void applyChrome () {
    final float pulled = XgramMotion.clamp01(Math.max(0f, dragY) / Screen.dp(120f));
    page.headerBox.setAlpha(chrome);
    page.bottomBox.setAlpha(chrome * (1f - pulled)); // the bar stays behind as the story is pulled away
  }

  private void setChromeVisible (boolean visible) {
    if (chromeAnimator != null) {
      chromeAnimator.cancel();
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(chrome, visible ? 1f : 0f);
    animator.setDuration(150L);
    animator.addUpdateListener(a -> {
      chrome = (float) a.getAnimatedValue();
      applyChrome();
    });
    chromeAnimator = animator;
    animator.start();
  }

  // The photo it opens from

  private long currentChatId () {
    final Entry entry = currentEntry();
    return entry != null ? entry.chatId : 0;
  }

  /**
   * The photo of the shown chat on the screen under the viewer: in the stories row, or in the chat's row of the list it
   * was opened from. Null when there is none in sight (another way in, a chat that isn't on screen, Reduce motion).
   */
  private @Nullable RectF findSource () {
    final long chatId = currentChatId();
    if (chatId == 0 || opener.isDestroyed() || XgramMotion.reduce()) {
      return null;
    }
    final View root = opener.getValue();
    if (!root.isShown()) {
      return null;
    }
    final Rect visible = new Rect();
    final int[] location = new int[2];
    rootView.getLocationInWindow(location);
    final int left = location[0], top = location[1];
    final RectF photo = new RectF();
    final AvatarView avatar = fromRow || chatId == tdlib.selfChatId() ? findRowPhoto(root, chatId) : null;
    if (avatar != null) {
      if (!avatar.isShown() || avatar.getWidth() == 0 || !avatar.getGlobalVisibleRect(visible) || visible.width() < avatar.getWidth() * .8f || visible.height() < avatar.getHeight() * .8f) {
        return null;
      }
      avatar.getLocationInWindow(location);
      photo.set(0, 0, avatar.getWidth(), avatar.getHeight());
    } else {
      final ChatView row = fromRow ? null : findChatRow(root, chatId);
      if (row == null || !row.isShown() || !row.getGlobalVisibleRect(visible)) {
        return null;
      }
      final Receiver receiver = row.getAvatarReceiver();
      row.getLocationInWindow(location);
      photo.set(receiver.getLeft(), receiver.getTop(), receiver.getRight(), receiver.getBottom());
      if (photo.isEmpty() || visible.height() < row.getHeight() * .8f) {
        return null; // half under a bar
      }
    }
    photo.offset(location[0] - left, location[1] - top);
    return photo;
  }

  private static @Nullable <T extends View> T findView (@Nullable View view, Class<T> type) {
    if (view == null || view.getVisibility() != View.VISIBLE) {
      return null;
    }
    if (type.isInstance(view)) {
      return type.cast(view);
    }
    if (view instanceof ViewGroup) {
      final ViewGroup group = (ViewGroup) view;
      for (int i = group.getChildCount() - 1; i >= 0; i--) {
        final T found = findView(group.getChildAt(i), type);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private @Nullable AvatarView findRowPhoto (@Nullable View root, long chatId) {
    final XgramStoriesRow row = findView(root, XgramStoriesRow.class);
    final View items = row != null && row.getChildCount() > 0 ? row.getChildAt(0) : null;
    if (items instanceof ViewGroup) {
      final long userId = chatId == tdlib.selfChatId() ? tdlib.myUserId() : 0;
      for (int i = 0; i < ((ViewGroup) items).getChildCount(); i++) {
        final AvatarView avatar = findView(((ViewGroup) items).getChildAt(i), AvatarView.class);
        if (avatar != null && (userId != 0 ? avatar.getUserId() == userId : avatar.getChatId() == chatId)) {
          return avatar;
        }
      }
    }
    return null;
  }

  private static @Nullable ChatView findChatRow (@Nullable View view, long chatId) {
    if (view == null || view.getVisibility() != View.VISIBLE) {
      return null;
    }
    if (view instanceof ChatView) {
      return ((ChatView) view).getChatId() == chatId ? (ChatView) view : null;
    }
    if (view instanceof ViewGroup) {
      final ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        final ChatView found = findChatRow(group.getChildAt(i), chatId);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  /** The stories row follows the viewer: the shown chat's photo is in sight there when it closes. */
  private void scrollRowTo (long chatId) {
    if (!fromRow || opener.isDestroyed()) {
      return;
    }
    final View root = opener.getValue();
    final XgramStoriesRow row = findView(root, XgramStoriesRow.class);
    final AvatarView avatar = row != null ? findRowPhoto(root, chatId) : null;
    if (avatar == null || !(avatar.getParent() instanceof View)) {
      return;
    }
    final View item = (View) avatar.getParent();
    if (item.getLeft() < row.getScrollX() || item.getRight() > row.getScrollX() + row.getWidth() - Screen.dp(16f)) {
      row.scrollTo(Math.max(0, item.getLeft() + item.getWidth() / 2 - row.getWidth() / 2), 0);
    }
  }

  @Override
  public boolean shouldTouchOutside (float x, float y) {
    return false;
  }

  @Override
  public void destroy () {
    super.destroy();
    closing = true;
    if (rootView != null) {
      rootView.removeCallbacks(ticker);
      rootView.removeCallbacks(holdRunnable);
    }
    if (revealAnimator != null) {
      final ValueAnimator running = revealAnimator;
      revealAnimator = null;
      running.cancel();
    }
    if (chromeAnimator != null) {
      chromeAnimator.cancel();
      chromeAnimator = null;
    }
    dropSpring.cancel();
    pagerSpring.cancel();
    if (velocityTracker != null) {
      velocityTracker.recycle();
      velocityTracker = null;
    }
    closeOpenedStory();
    if (player != null) {
      player.removeListener(playerListener);
      player.release();
      player = null;
    }
    if (page != null) {
      page.destroy();
    }
    if (side != null) {
      side.destroy();
    }
    context().setPhotoRevealFactor(0f);
    context().xgramSetLightStatusBarOverride(null);
  }

  // Chats and stories

  private boolean anyShown; // a story was on screen

  private @Nullable Entry currentEntry () {
    return chatIndex >= 0 && chatIndex < entries.length ? entries[chatIndex] : null;
  }

  private @Nullable TdApi.Story currentStory () {
    final Entry entry = currentEntry();
    if (entry == null || entry.stories == null || entry.index < 0 || entry.index >= entry.stories.length) {
      return null;
    }
    return entry.stories[entry.index];
  }

  private boolean isOwn (Entry entry, TdApi.Story story) {
    return story.canBeDeleted || entry.chatId == tdlib.selfChatId();
  }

  /** Shows a chat in the page as it is, with no motion (opening, its stories loaded, the one before deleted). */
  private void setChat (int index, int direction) {
    if (index < 0 || index >= entries.length) {
      close();
      return;
    }
    closeOpenedStory();
    chatIndex = index;
    lastDirection = direction;
    final Entry entry = entries[index];
    if (entry.stories == null) {
      // Not loaded yet: the chat's photo and name over black until its stories come
      stopVideo();
      page.bindLoading(entry);
      load(entry);
      return;
    }
    final TdApi.Story story = entry.story();
    if (story == null) {
      skipEmpty(direction);
      return;
    }
    stopVideo();
    page.bindStory(entry, story, false);
    startStory(story);
    loadNeighbours();
  }

  private void skipEmpty (int direction) {
    final int target = neighbour(direction);
    if (target != -1) {
      setChat(target, direction);
    } else if (direction < 0 && neighbour(1) != -1) {
      setChat(neighbour(1), 1);
    } else {
      if (!anyShown && !closing) {
        // Opened before its stories were loaded, and there are none to show
        final Entry entry = currentEntry();
        final boolean expected = entry != null && entry.active != null && entry.active.stories != null && entry.active.stories.length > 0;
        UI.showToast(expected ? R.string.XgramStoriesLoadError : R.string.XgramStoriesNone, Toast.LENGTH_SHORT);
      }
      close();
    }
  }

  /** The next ({@code 1}) or previous ({@code -1}) chat with something to show (or not known yet), or -1. */
  private int neighbour (int direction) {
    for (int i = chatIndex + direction; i >= 0 && i < entries.length; i += direction) {
      if (entries[i].stories == null || entries[i].stories.length > 0) {
        return i;
      }
    }
    return -1;
  }

  private void load (Entry entry) {
    if (entry.loading || entry.stories != null) {
      return;
    }
    entry.loading = true;
    XgramStories.fetch(tdlib, entry.chatId, (active, stories) -> {
      entry.loading = false;
      if (isDestroyed()) {
        return;
      }
      if (active != null) {
        entry.active = active;
      }
      entry.stories = stories;
      if (closing) {
        return;
      }
      if (currentEntry() == entry) {
        setChat(chatIndex, lastDirection);
      } else {
        final TdApi.Story first = entry.story();
        if (first != null) {
          preload(first);
          if (side != null && sideIndex != -1 && entries[sideIndex] == entry) {
            side.bindStory(entry, first, false); // it was swiped in before its stories came
          }
        }
      }
    });
  }

  /** The stories of the chats on both sides, ahead of time: they are there as they're swiped in. */
  private void loadNeighbours () {
    final int next = neighbour(1), previous = neighbour(-1);
    if (next != -1) {
      load(entries[next]);
    }
    if (previous != -1) {
      load(entries[previous]);
    }
  }

  /** Downloads the story's picture ahead of time. */
  private void preload (@Nullable TdApi.Story story) {
    final TdApi.Photo photo = story != null ? photoOf(story.content) : null;
    final TdApi.StoryVideo video = story != null ? videoOf(story.content) : null;
    final TdApi.PhotoSize size = photo != null ? biggest(photo.sizes) : null;
    final TdApi.File file = size != null ? size.photo : video != null && video.thumbnail != null ? video.thumbnail.file : null;
    if (file != null && !TD.isFileLoaded(file)) {
      tdlib.send(new TdApi.DownloadFile(file.id, TdlibFilesManager.PRIORITY_IMAGE - 1, 0, 0, false), (loading, error) -> { });
    }
  }

  /** The first story not seen yet, else the first. */
  private static int firstIndex (Entry entry) {
    if (entry.stories == null || entry.active == null) {
      return 0;
    }
    for (int i = 0; i < entry.stories.length; i++) {
      if (entry.stories[i].id > entry.active.maxReadStoryId) {
        return i;
      }
    }
    return 0;
  }

  /** Another story of the same chat. */
  private void displayStory () {
    final Entry entry = currentEntry();
    final TdApi.Story story = currentStory();
    if (entry == null || story == null) {
      return;
    }
    stopVideo();
    page.bindStory(entry, story, true);
    startStory(story);
  }

  /** The story in the page is the one on screen now: its clock runs, its video plays, it will be marked as seen. */
  private void startStory (TdApi.Story story) {
    closeOpenedStory();
    photoElapsedMs = 0;
    lastTickTime = 0;
    videoFailed = false;
    final TdApi.StoryVideo video = videoOf(story.content);
    if (video != null) {
      playVideo(video);
    }
    seenPending = true; // marked once it's on screen, uncovered (tick)
    anyShown = true;
    final Entry entry = currentEntry();
    if (entry != null && entry.stories != null && entry.index + 1 < entry.stories.length) {
      preload(entry.stories[entry.index + 1]);
    }
  }

  private void next () {
    final Entry entry = currentEntry();
    if (entry != null && entry.stories != null && entry.index + 1 < entry.stories.length) {
      entry.index++;
      displayStory();
    } else {
      switchChat(1);
    }
  }

  private void previous () {
    final Entry entry = currentEntry();
    if (entry != null && entry.stories != null && entry.index > 0) {
      entry.index--;
      displayStory();
    } else if (neighbour(-1) != -1) {
      switchChat(-1);
    } else {
      restartStory();
    }
  }

  private void restartStory () {
    photoElapsedMs = 0;
    lastTickTime = 0;
    if (player != null && videoActive) {
      player.seekTo(0);
    }
  }

  // From one chat to another: the neighbour's page comes in beside the shown one, both under the finger, then on a spring

  private int sideIndex = -1, sideDirection;
  private boolean switching; // the neighbour is on its way in: it will be the shown one

  private float pageStep () {
    return rootView.getWidth() + Screen.dp(PAGE_GAP_DP);
  }

  /** Puts the neighbour in {@code direction} beside the shown chat; false when there is none. */
  private boolean showSide (int direction) {
    final int index = neighbour(direction);
    if (index == -1) {
      hideSide();
      return false;
    }
    if (sideIndex == index) {
      return true;
    }
    if (side == null) {
      side = new Page(rootView.getContext());
      rootView.addView(side.view);
    }
    sideIndex = index;
    sideDirection = direction;
    final Entry entry = entries[index];
    final TdApi.Story story = entry.story();
    if (story != null) {
      side.bindStory(entry, story, false);
    } else {
      side.bindLoading(entry);
      load(entry);
    }
    resetPlace(side);
    side.view.setVisibility(View.VISIBLE);
    return true;
  }

  private void hideSide () {
    if (side != null && sideIndex != -1) {
      side.view.setVisibility(View.INVISIBLE);
      side.clear();
    }
    sideIndex = -1;
  }

  private void resetPlace (Page p) {
    p.clearClip();
    p.view.setTranslationX(0f);
    p.view.setTranslationY(0f);
    p.view.setScaleX(1f);
    p.view.setScaleY(1f);
    p.view.setAlpha(1f);
    p.headerBox.setAlpha(1f);
    p.bottomBox.setAlpha(1f);
  }

  private final XgramMotion.Value pagerSpring = new XgramMotion.Value(XgramMotion.SHEET_SNAP_K, XgramMotion.SHEET_SNAP_Z, 0f, (v, value, velocity) -> {
    dragX = value;
    applyPlace();
  }).setThreshold(1f).setEndListener(this::onPagerSettled);

  private final XgramMotion.Value dropSpring = new XgramMotion.Value(XgramMotion.SHEET_SNAP_K, XgramMotion.SHEET_SNAP_Z, 0f, (v, value, velocity) -> {
    dragY = value;
    applyPlace();
  }).setThreshold(1f).setEndListener(() -> {
    dragY = 0f;
    lastTickTime = 0;
    applyPlace();
  });

  /** Goes on to the neighbour ({@code commit}) or back, with the finger's speed. */
  private void settlePager (boolean commit, float velocity) {
    switching = commit;
    final float target = commit ? -sideDirection * pageStep() : 0f;
    if (XgramMotion.reduce()) {
      pagerSpring.setValue(target);
      dragX = target;
      onPagerSettled();
      return;
    }
    pagerSpring.setValue(dragX);
    pagerSpring.animateTo(target, velocity);
  }

  private void onPagerSettled () {
    if (closing || isDestroyed()) {
      return;
    }
    if (switching) {
      finishSwitch();
    } else {
      dragX = 0f;
      hideSide();
      lastTickTime = 0;
      applyPlace();
    }
  }

  /** The neighbour's page is the shown one now; the one it replaced waits for the next swipe. */
  private void finishSwitch () {
    pagerSpring.cancel();
    switching = false;
    final Page next = side;
    final int index = sideIndex;
    if (next == null || index == -1) {
      dragX = 0f;
      applyPlace();
      return;
    }
    closeOpenedStory();
    stopVideo();
    side = page;
    page = next;
    side.view.setVisibility(View.INVISIBLE);
    side.setCaptionExpanded(false, false);
    side.clear();
    chatIndex = index;
    lastDirection = sideDirection;
    sideIndex = -1;
    dragX = 0f;
    lastTickTime = 0;
    applyPlace();
    if (closing) {
      return;
    }
    scrollRowTo(currentChatId());
    final TdApi.Story story = entries[index].story();
    if (story != null) {
      startStory(story);
      loadNeighbours();
    } else {
      setChat(index, lastDirection); // still loading, or nothing to show there
    }
  }

  /** The next ({@code 1}) or previous ({@code -1}) chat, sliding; past the last one closes. */
  private void switchChat (int direction) {
    if (switching || closing) {
      return;
    }
    if (showSide(direction)) {
      applyPlace();
      settlePager(true, 0f);
      syncPlayer();
    } else if (direction > 0) {
      close();
    }
  }

  // Seen, as official Telegram counts a view: once a story is on screen. Ghost mode's "Don't mark stories as seen", or
  // looking without being seen, sends nothing

  private @Nullable Boolean secret; // null: not asked yet
  private boolean seenPending;
  private long openedChatId;
  private int openedStoryId;

  private void onStoryShown (Entry entry, TdApi.Story story) {
    if (Boolean.TRUE.equals(secret) || XgramGhost.dontReadStories(tdlib)) {
      return;
    }
    if (secret == null && needsAsk(entry, story)) {
      askGhost();
      return;
    }
    markOpened(entry.chatId, story.id);
  }

  private boolean needsAsk (Entry entry, TdApi.Story story) {
    return XgramSettings.instance().ghostAskStories() && !isOwn(entry, story) && !tdlib.isSelfChat(entry.chatId) &&
      (entry.active == null || story.id > entry.active.maxReadStoryId);
  }

  // XGram: Ghost mode › Ask before viewing stories (AyuGram): when views are sent, offer to look without being seen
  private void askGhost () {
    showOptions(Lang.getString(R.string.XgramStoryGhostAsk), new int[] {R.id.btn_xgramStoryGhost, R.id.btn_xgramStoryNormal},
      new String[] {Lang.getString(R.string.XgramStoryGhostSecret), Lang.getString(R.string.XgramStoryGhostNormal)}, null,
      new int[] {R.drawable.baseline_ghost_24, R.drawable.baseline_visibility_24}, (itemView, id) -> {
        secret = id == R.id.btn_xgramStoryGhost;
        final Entry entry = currentEntry();
        final TdApi.Story story = currentStory();
        if (!secret && entry != null && story != null && !isDestroyed()) {
          markOpened(entry.chatId, story.id);
        }
        return true;
      });
  }

  private void markOpened (long chatId, int storyId) {
    if (openedStoryId == storyId && openedChatId == chatId) {
      return;
    }
    closeOpenedStory();
    openedChatId = chatId;
    openedStoryId = storyId;
    tdlib.send(new TdApi.OpenStory(chatId, storyId), (ok, error) -> { });
  }

  private void closeOpenedStory () {
    if (openedStoryId != 0) {
      final long chatId = openedChatId;
      final int storyId = openedStoryId;
      openedChatId = 0;
      openedStoryId = 0;
      tdlib.send(new TdApi.CloseStory(chatId, storyId), (ok, error) -> { });
    }
  }

  // Media

  private @Nullable ExoPlayer player;
  private @Nullable TextureView playerTexture; // the page the player draws in
  private boolean videoActive, videoFailed, videoVisible;
  private long videoDurationMs;
  private int videoToken;

  private final Player.Listener playerListener = new Player.Listener() {
    @Override
    public void onPlaybackStateChanged (int playbackState) {
      if (playbackState == Player.STATE_ENDED && videoActive) {
        final int token = videoToken;
        UI.post(() -> {
          if (token == videoToken && videoActive && !isDestroyed() && !closing) {
            next();
          }
        });
      }
    }

    @Override
    public void onRenderedFirstFrame () {
      if (videoActive && playerTexture != null) {
        videoVisible = true;
        playerTexture.animate().alpha(1f).setDuration(120L).start(); // over its blurry preview
      }
    }

    @Override
    public void onPlayerError (@NonNull PlaybackException error) {
      if (videoActive) {
        videoFailed = true; // the bar then runs on the clock, over the preview
        photoElapsedMs = 0;
      }
    }
  };

  private static @Nullable TdApi.PhotoSize biggest (@Nullable TdApi.PhotoSize[] sizes) {
    if (sizes == null) {
      return null;
    }
    TdApi.PhotoSize result = null;
    for (TdApi.PhotoSize size : sizes) {
      if (size == null || size.photo == null) {
        continue;
      }
      if (result == null || (long) size.width * size.height > (long) result.width * result.height) {
        result = size;
      }
    }
    return result;
  }

  private void playVideo (TdApi.StoryVideo video) {
    if (player == null) {
      player = U.newExoPlayer(context(), true);
      TdlibManager.instance().player().proximityManager().modifyExoPlayer(player, C.AUDIO_CONTENT_TYPE_MOVIE);
      player.addListener(playerListener);
      player.setVolume(1f);
    }
    videoToken++;
    videoActive = true;
    videoVisible = false;
    videoDurationMs = Math.max(0L, Math.round(video.duration * 1000d));
    if (playerTexture != page.textureView) {
      playerTexture = page.textureView;
      player.setVideoTextureView(playerTexture);
    }
    player.setMediaSource(U.newMediaSource(tdlib.id(), video.video, TdlibFilesManager.PRIORITY_STREAMING_VIDEO, TdlibDataSource.Flag.OPTIMIZE_CHUNKS, videoDurationMs));
    player.prepare();
    player.setPlayWhenReady(!isPausedNow());
    TdlibManager.instance().player().pauseWithReason(TGPlayerController.PAUSE_REASON_OPEN_VIDEO); // the music stops, as for any video
  }

  private void stopVideo () {
    videoToken++;
    if (player != null && videoActive) {
      player.stop();
      player.clearMediaItems();
    }
    videoActive = false;
    videoVisible = false;
    if (playerTexture != null) {
      playerTexture.animate().cancel();
      playerTexture.setAlpha(0f);
    }
  }

  private void syncPlayer () {
    if (player != null && videoActive) {
      final boolean play = !isPausedNow();
      if (player.getPlayWhenReady() != play) {
        player.setPlayWhenReady(play);
      }
    }
  }

  // Progress

  private long photoElapsedMs, lastTickTime;
  private boolean tickScheduled;
  private final Runnable ticker = () -> {
    tickScheduled = false;
    tick();
  };

  private void scheduleTick () {
    if (!tickScheduled && rootView != null && !isDestroyed()) {
      tickScheduled = true;
      rootView.postOnAnimation(ticker);
    }
  }

  /** Something is over the story: a menu or a list (popups), or a window of its own (the reply's dialog, the notifications). */
  private boolean isCovered () {
    return context().getCurrentPopupWindow() != popupView || !rootView.hasWindowFocus();
  }

  private boolean isPausedNow () {
    final Entry entry = currentEntry();
    return !shown || closing || activityPaused || holding || dragMode != DRAG_NONE || switching || dragX != 0f || dragY != 0f ||
      page.captionExpanded || isCovered() || entry == null || entry.stories == null;
  }

  private void tick () {
    if (isDestroyed() || closing) {
      return;
    }
    final long now = SystemClock.uptimeMillis();
    final long delta = lastTickTime == 0 ? 0 : Math.min(100L, Math.max(0L, now - lastTickTime));
    lastTickTime = now;
    final boolean paused = isPausedNow();
    syncPlayer();
    final TdApi.Story story = currentStory();
    if (story != null && seenPending && shown && !switching && !isCovered()) {
      seenPending = false;
      final Entry entry = currentEntry();
      if (entry != null) {
        onStoryShown(entry, story);
      }
    }
    if (story != null) {
      page.loadingView.setLoading(!isMediaReady());
      float progress;
      if (videoActive && !videoFailed && player != null) {
        long duration = player.getDuration();
        if (duration == C.TIME_UNSET || duration <= 0) {
          duration = videoDurationMs;
        }
        final long position = player.getCurrentPosition();
        progress = duration > 0 ? Math.max(0f, Math.min(1f, (float) position / (float) duration)) : 0f;
      } else {
        final long duration = videoActive ? Math.max(videoDurationMs, PHOTO_DURATION_MS) : PHOTO_DURATION_MS;
        if (!paused && isMediaReady()) {
          photoElapsedMs += delta;
        }
        progress = Math.min(1f, (float) photoElapsedMs / (float) duration);
        if (progress >= 1f) {
          page.barsView.setProgress(1f);
          photoElapsedMs = 0;
          next();
          scheduleTick();
          return;
        }
      }
      page.barsView.setProgress(progress);
    }
    scheduleTick();
  }

  /** What the story shows is here (the full photo, the playing video), not only its blurry preview. */
  private boolean isMediaReady () {
    if (page.unsupported || videoFailed) {
      return true;
    }
    if (videoActive) {
      return videoVisible && player != null && player.getPlaybackState() != Player.STATE_BUFFERING;
    }
    return page.mediaView.isReady();
  }

  // Bottom

  private void toggleCaption () {
    page.setCaptionExpanded(!page.captionExpanded, true);
    lastTickTime = 0;
    syncPlayer();
  }

  private void toggleReaction () {
    final TdApi.Story story = currentStory();
    if (story == null) {
      return;
    }
    final TdApi.ReactionType before = story.chosenReactionType;
    final boolean remove = before != null;
    // Shown at once; put back if Telegram says no
    story.chosenReactionType = remove ? null : new TdApi.ReactionTypeEmoji("❤");
    page.updateHeart(story);
    page.popHeart();
    XgramHaptics.tap(page.heartView);
    tdlib.send(new TdApi.SetStoryReaction(story.posterChatId, story.id, remove ? null : new TdApi.ReactionTypeEmoji("❤"), true), (ok, error) -> UI.post(() -> {
      if (error != null) {
        story.chosenReactionType = before;
        if (!isDestroyed() && currentStory() == story) {
          page.updateHeart(story);
        }
        UI.showError(error);
      }
    }));
  }

  private void reply () {
    final TdApi.Story story = currentStory();
    if (story == null || !story.canBeReplied) {
      return;
    }
    final org.thunderdog.challegram.widget.MaterialEditTextGroup input = openInputAlert(Lang.getString(R.string.XgramStoryReply), Lang.getString(R.string.XgramStoryReplyPrivately), R.string.Send, R.string.Cancel, null, (inputView, result) -> {
      final String text = result.trim();
      if (text.isEmpty()) {
        return false;
      }
      tdlib.send(new TdApi.SendMessage(story.posterChatId, null, new TdApi.InputMessageReplyToStory(story.posterChatId, story.id), null, null,
        new TdApi.InputMessageText(new TdApi.FormattedText(text, new TdApi.TextEntity[0]), null, false)), (message, error) -> UI.post(() -> {
        if (error != null) {
          UI.showError(error);
        } else {
          UI.showToast(R.string.XgramStoryReplySent, Toast.LENGTH_SHORT);
        }
      }));
      return true;
    }, true);
    if (input != null) {
      input.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
    }
  }

  private void showViewers () {
    final TdApi.Story story = currentStory();
    if (story == null || !story.canGetInteractions) {
      return;
    }
    XgramStories.showViewers(this, story, opener, this::leaveForChat);
  }

  /** A chat opens on the screen under the viewer: it fades away over it. */
  private void leaveForChat () {
    if (popupView == null || closing) {
      return;
    }
    if (shown) {
      closeInPlace = true;
      close();
    } else {
      closing = true;
      popupView.hideWindow(false); // still opening: the chat waits for popups that are on their way in
    }
  }

  private void openCurrentChat () {
    final Entry entry = currentEntry();
    if (entry == null || entry.chatId == tdlib.selfChatId() || opener.isDestroyed()) {
      return;
    }
    final long chatId = entry.chatId;
    leaveForChat();
    tdlib.ui().openChat(opener, chatId, null);
  }

  private void showMenu () {
    final Entry entry = currentEntry();
    final TdApi.Story story = currentStory();
    if (entry == null || story == null) {
      return;
    }
    final boolean own = isOwn(entry, story);
    final java.util.ArrayList<Integer> ids = new java.util.ArrayList<>();
    final java.util.ArrayList<String> titles = new java.util.ArrayList<>();
    final java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
    final java.util.ArrayList<Integer> icons = new java.util.ArrayList<>();
    if (!own && entry.chatId != tdlib.selfChatId()) {
      ids.add(R.id.btn_xgramStoryOpenChat);
      titles.add(Lang.getString(R.string.XgramStoryOpenChat));
      colors.add(ViewController.OptionColor.NORMAL);
      icons.add(R.drawable.baseline_chat_bubble_24);
    }
    if (story.canGetInteractions) {
      final int views = story.interactionInfo != null ? story.interactionInfo.viewCount : 0;
      ids.add(R.id.btn_xgramStoryViewers);
      titles.add(Lang.getString(R.string.XgramStoryViewers, views));
      colors.add(ViewController.OptionColor.NORMAL);
      icons.add(R.drawable.baseline_visibility_24);
    }
    if (story.canBeDeleted) {
      ids.add(R.id.btn_xgramStoryDelete);
      titles.add(Lang.getString(R.string.XgramStoryDelete));
      colors.add(ViewController.OptionColor.RED);
      icons.add(R.drawable.baseline_delete_24);
    }
    if (ids.isEmpty()) {
      return;
    }
    final int[] idsArray = new int[ids.size()];
    final String[] titlesArray = new String[titles.size()];
    final int[] colorsArray = new int[colors.size()];
    final int[] iconsArray = new int[icons.size()];
    for (int i = 0; i < idsArray.length; i++) {
      idsArray[i] = ids.get(i);
      titlesArray[i] = titles.get(i);
      colorsArray[i] = colors.get(i);
      iconsArray[i] = icons.get(i);
    }
    showOptions(null, idsArray, titlesArray, colorsArray, iconsArray, (itemView, id) -> {
      if (isDestroyed() || currentStory() != story) {
        return true;
      }
      if (id == R.id.btn_xgramStoryOpenChat) {
        openCurrentChat();
      } else if (id == R.id.btn_xgramStoryViewers) {
        showViewers();
      } else if (id == R.id.btn_xgramStoryDelete) {
        confirmDelete(story);
      }
      return true;
    });
  }

  private void confirmDelete (TdApi.Story story) {
    showConfirm(Lang.getString(R.string.XgramStoryDeleteConfirm), Lang.getString(R.string.Delete), R.drawable.baseline_delete_24, ViewController.OptionColor.RED, () ->
      tdlib.send(new TdApi.DeleteStory(story.posterChatId, story.id), (ok, error) -> UI.post(() -> {
        if (error != null) {
          UI.showError(error);
          return;
        }
        UI.showToast(R.string.XgramStoryDeleted, Toast.LENGTH_SHORT);
        if (!isDestroyed() && !closing) {
          onStoryDeleted(story);
        }
      })));
  }

  private void onStoryDeleted (TdApi.Story story) {
    for (Entry entry : entries) {
      if (entry.stories == null) {
        continue;
      }
      int at = -1;
      for (int i = 0; i < entry.stories.length; i++) {
        if (entry.stories[i] == story || (entry.stories[i].id == story.id && entry.stories[i].posterChatId == story.posterChatId)) {
          at = i;
          break;
        }
      }
      if (at == -1) {
        continue;
      }
      final TdApi.Story[] left = new TdApi.Story[entry.stories.length - 1];
      for (int i = 0, j = 0; i < entry.stories.length; i++) {
        if (i != at) {
          left[j++] = entry.stories[i];
        }
      }
      entry.stories = left;
      if (entry.index >= left.length) {
        entry.index = left.length - 1;
      }
      if (entry == currentEntry()) {
        if (openedStoryId == story.id) {
          openedStoryId = 0; // it's gone: nothing to close
          openedChatId = 0;
        }
        if (left.length == 0) {
          skipEmpty(1);
        } else {
          displayStory();
        }
      }
      break;
    }
  }

  // Touch: taps go back or forward, holding pauses, swipes change the chat or close

  private static final int DRAG_NONE = 0, DRAG_HORIZONTAL = 1, DRAG_DOWN = 2;
  private int dragMode = DRAG_NONE;
  private boolean holding, tracking;
  private boolean childTouched; // a button or the caption has the touch: holding it doesn't pause
  private boolean moved; // the finger went somewhere: letting go is no tap
  private float downX, downY, dragFromX, dragFromY;
  private float closeVelocity; // of the finger that threw the page down, for the closing (progress per second)
  private boolean closeInPlace; // it fades where it is (the chat opens over the list), not into a photo
  private @Nullable VelocityTracker velocityTracker;

  private final Runnable holdRunnable = () -> {
    if (tracking && !childTouched && !moved && dragMode == DRAG_NONE && !closing) {
      holding = true;
      setChromeVisible(false);
      syncPlayer();
    }
  };

  private void startGesture (MotionEvent e) {
    if (switching) {
      finishSwitch(); // a tap or swipe before the last one ended: that one is done now
    }
    // caught while it moves: it stays under the finger
    pagerSpring.cancel();
    dropSpring.cancel();
    tracking = true;
    moved = false;
    childTouched = true; // until the touch comes to the viewer itself
    dragMode = DRAG_NONE;
    downX = e.getX();
    downY = e.getY();
    if (velocityTracker != null) {
      velocityTracker.recycle();
    }
    velocityTracker = VelocityTracker.obtain();
    velocityTracker.addMovement(e);
    rootView.removeCallbacks(holdRunnable);
    rootView.postDelayed(holdRunnable, HOLD_DELAY_MS);
  }

  private boolean checkDragStart (MotionEvent e) {
    if (!tracking || dragMode != DRAG_NONE || closing) {
      return false;
    }
    final float dx = e.getX() - downX, dy = e.getY() - downY;
    final float slop = ViewConfiguration.get(rootView.getContext()).getScaledTouchSlop();
    if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
      moved = true;
      rootView.removeCallbacks(holdRunnable);
    }
    if (dragY == 0f && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
      dragMode = DRAG_HORIZONTAL;
    } else if (dragX == 0f && dy > slop && dy > Math.abs(dx) && !page.captionScroll.scrollsDownAt(rootView, downX, downY)) {
      dragMode = DRAG_DOWN;
      scrollRowTo(currentChatId());
    } else {
      return false;
    }
    downX = e.getX();
    downY = e.getY();
    dragFromX = dragX;
    dragFromY = dragY;
    syncPlayer();
    return true;
  }

  private void onDrag (MotionEvent e) {
    final float dx = e.getX() - downX, dy = e.getY() - downY;
    if (dragMode == DRAG_HORIZONTAL) {
      final float x = dragFromX + dx;
      final boolean hasNeighbour = x != 0f && showSide(x < 0f ? 1 : -1);
      dragX = hasNeighbour ? x : x * .3f;
    } else if (dragMode == DRAG_DOWN) {
      dragY = Math.max(0f, dragFromY + dy);
    }
    applyPlace();
  }

  /** The finger the gesture follows lifted, others stay: it goes on with the next one, from where the page is. */
  private void onPointerUp (MotionEvent e) {
    if (e.getActionIndex() == 0 && e.getPointerCount() > 1) {
      downX += e.getX(1) - e.getX(0);
      downY += e.getY(1) - e.getY(0);
    }
  }

  private void endGesture (MotionEvent e, boolean cancelled) {
    rootView.removeCallbacks(holdRunnable);
    float vx = 0f, vy = 0f;
    if (velocityTracker != null) {
      velocityTracker.addMovement(e);
      velocityTracker.computeCurrentVelocity(1000);
      vx = velocityTracker.getXVelocity();
      vy = velocityTracker.getYVelocity();
      velocityTracker.recycle();
      velocityTracker = null;
    }
    final int mode = dragMode;
    final boolean wasHolding = holding;
    tracking = false;
    dragMode = DRAG_NONE;
    if (holding) {
      holding = false;
      setChromeVisible(true);
    }
    lastTickTime = 0;
    final float fling = Screen.dp(600f);
    if (mode == DRAG_HORIZONTAL) {
      final int direction = dragX < 0f ? 1 : -1;
      final float towards = -direction * vx; // the finger's speed the way the page went
      final boolean hasNeighbour = sideIndex != -1 && sideDirection == direction;
      final float share = Math.abs(dragX) / Math.max(1f, rootView.getWidth()) / (hasNeighbour ? 1f : .3f);
      final boolean commit = !cancelled && dragX != 0f && (towards > fling || (share > .25f && towards > -fling));
      if (commit && !hasNeighbour && direction == 1) {
        close(); // past the last chat
      } else {
        settlePager(commit && hasNeighbour, vx);
      }
    } else if (mode == DRAG_DOWN) {
      if (!cancelled && (vy > fling || (dragY > rootView.getHeight() / 5f && vy > -fling))) {
        closeVelocity = XgramMotion.progressVelocity(Math.max(0f, vy), Math.max(1, rootView.getHeight()), 1f);
        close();
      } else {
        settleDrop(vy);
      }
    } else if (dragX != 0f) {
      settlePager(false, 0f); // it was caught on its way back
    } else if (dragY != 0f) {
      settleDrop(0f);
    } else if (!cancelled && !moved && !wasHolding && !closing) {
      if (page.captionExpanded) {
        toggleCaption(); // a tap beside a long caption closes it
      } else if (e.getX() < rootView.getWidth() * .3f) {
        // A tap: the left part goes back, the rest forward
        previous();
      } else {
        next();
      }
    }
    syncPlayer();
  }

  /** Not pulled far enough: the page goes back up. */
  private void settleDrop (float velocity) {
    if (XgramMotion.reduce()) {
      dropSpring.setValue(0f);
      dragY = 0f;
      applyPlace();
      return;
    }
    dropSpring.setValue(dragY);
    dropSpring.animateTo(0f, velocity);
  }

  // Views

  /** The black, the gestures, and the room the system bars take (the popup ignores insets). */
  private final class RootView extends FrameLayout {
    private int windowHeight;
    private final int[] location = new int[2];

    RootView (Context context) {
      super(context);
      setWillNotDraw(false);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      layoutPages(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
      super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private void layoutPages (int width, int height) {
      int top = 0, bottom = 0;
      boolean known = false;
      if (popupView != null && popupView.hasWindowInsets()) {
        final Rect bars = popupView.getSystemInsetsWithoutIme();
        top = bars.top;
        bottom = bars.bottom;
        known = true;
      }
      if (!known) {
        final WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(this);
        if (insets != null) {
          final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          top = bars.top;
          bottom = bars.bottom;
          known = true;
        }
      }
      if (!known || top == 0) {
        top = Math.max(top, Screen.getStatusBarHeight());
      }
      // Only the part of each bar this view is under
      windowHeight = getRootView() != null ? getRootView().getHeight() : 0;
      if (ViewCompat.isAttachedToWindow(this)) {
        getLocationInWindow(location);
      } else {
        location[0] = location[1] = 0;
      }
      final int y = location[1];
      if (windowHeight > 0 && getHeight() > 0 && y + getHeight() >= windowHeight) {
        // The window's own height is still the old one while it's folded, unfolded or turned: this view goes to its bottom
        windowHeight = y + height;
      }
      top = Math.max(0, top - y);
      if (windowHeight > 0 && height > 0) {
        bottom = Math.max(0, y + height - (windowHeight - bottom));
      }
      if (page != null) {
        page.layoutIn(width, height, top, bottom);
      }
      if (side != null) {
        side.layoutIn(width, height, top, bottom);
      }
    }

    @Override
    protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
      super.onLayout(changed, left, top, right, bottom);
      final View root = getRootView();
      if (root != null && root.getHeight() > 0 && windowHeight != 0 && root.getHeight() != windowHeight) {
        windowHeight = 0; // once
        post(this::requestLayout); // the bars' room again, for the window as it is now
      }
      if (changed) {
        applyPlace();
      }
    }

    @Override
    protected void dispatchDraw (Canvas canvas) {
      final int alpha = (int) (255 * backgroundAlpha());
      if (alpha > 0) {
        canvas.drawColor(Color.argb(alpha, 0, 0, 0));
      }
      super.dispatchDraw(canvas);
    }

    @Override
    public boolean onInterceptTouchEvent (MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          if (closing) {
            return true;
          }
          startGesture(e);
          return dragX != 0f || dragY != 0f; // caught on its way: nothing in it is tapped
        case MotionEvent.ACTION_MOVE:
          if (velocityTracker != null) {
            velocityTracker.addMovement(e);
          }
          return checkDragStart(e);
        case MotionEvent.ACTION_POINTER_UP:
          onPointerUp(e);
          return false;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          // A child (a button) had the touch
          removeCallbacks(holdRunnable);
          tracking = false;
          lastTickTime = 0;
          return false;
      }
      return false;
    }

    @Override
    public boolean onTouchEvent (MotionEvent e) {
      if (closing) {
        return true;
      }
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          if (!tracking) {
            startGesture(e);
          }
          childTouched = false;
          return true;
        case MotionEvent.ACTION_MOVE:
          if (velocityTracker != null) {
            velocityTracker.addMovement(e);
          }
          if (dragMode == DRAG_NONE) {
            checkDragStart(e);
          }
          if (dragMode != DRAG_NONE) {
            onDrag(e);
          }
          return true;
        case MotionEvent.ACTION_POINTER_UP:
          onPointerUp(e);
          return true;
        case MotionEvent.ACTION_UP:
          if (tracking) {
            endGesture(e, false);
          }
          return true;
        case MotionEvent.ACTION_CANCEL:
          if (tracking) {
            endGesture(e, true);
          }
          return true;
      }
      return true;
    }
  }

  /** A long caption, opened: it scrolls in at most half of the story, the reply bar stays in place under it. */
  private static final class CaptionScroll extends ScrollView {
    private final int[] location = new int[2];
    private boolean expanded;
    private int maxHeight;

    CaptionScroll (Context context) {
      super(context);
      setVerticalScrollBarEnabled(false);
      setOverScrollMode(OVER_SCROLL_NEVER);
    }

    void setExpanded (boolean expanded) {
      if (this.expanded != expanded) {
        this.expanded = expanded;
        requestLayout();
      }
    }

    void setMaxHeight (int maxHeight) {
      if (this.maxHeight != maxHeight) {
        this.maxHeight = maxHeight;
        if (expanded) {
          requestLayout();
        }
      }
    }

    /** Whether a finger that went down at the point (in {@code from}'s coordinates) scrolls the caption back down. */
    boolean scrollsDownAt (View from, float x, float y) {
      if (!expanded || !isShown() || !canScrollVertically(-1)) {
        return false;
      }
      from.getLocationInWindow(location);
      final float windowX = x + location[0], windowY = y + location[1];
      getLocationInWindow(location);
      return windowX >= location[0] && windowX < location[0] + getWidth() && windowY >= location[1] && windowY < location[1] + getHeight();
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      if (expanded && maxHeight > 0) {
        final int size = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED ? maxHeight : Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
        heightMeasureSpec = MeasureSpec.makeMeasureSpec(size, MeasureSpec.AT_MOST);
      }
      super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    public boolean onInterceptTouchEvent (MotionEvent e) {
      return expanded && super.onInterceptTouchEvent(e);
    }

    @Override
    public boolean onTouchEvent (MotionEvent e) {
      return expanded && super.onTouchEvent(e);
    }
  }

  /**
   * The photo (or a video's preview), fitted, over black. The picture before it stays under it until it has something to
   * show of its own (a moment at most), so going from one story to the next doesn't blink black.
   */
  private static final class MediaView extends View {
    private static final long KEEP_OLD_MS = 250L;

    private DoubleImageReceiver receiver, old;
    private boolean oldShown;
    private final Runnable dropOld = this::dropOld;

    MediaView (Context context) {
      super(context);
      receiver = new DoubleImageReceiver(this, 0);
      old = new DoubleImageReceiver(this, 0);
    }

    void request (@Nullable ImageFile preview, @Nullable ImageFile full, boolean keepOld) {
      removeCallbacks(dropOld);
      if (keepOld && !receiver.needPlaceholder()) {
        final DoubleImageReceiver shown = receiver;
        receiver = old;
        old = shown;
        oldShown = true;
        postDelayed(dropOld, KEEP_OLD_MS); // it isn't this story's: not for long
      } else {
        dropOld();
      }
      layoutReceivers();
      receiver.requestFile(preview, full);
      invalidate();
    }

    private void dropOld () {
      removeCallbacks(dropOld);
      if (oldShown) {
        oldShown = false;
        invalidate();
      }
      old.clear();
    }

    /** The full picture is here, not only its preview. */
    boolean isReady () {
      return receiver.getImageReceiver().isLoaded();
    }

    void destroy () {
      removeCallbacks(dropOld);
      receiver.destroy();
      old.destroy();
    }

    private void layoutReceivers () {
      receiver.setBounds(0, 0, getWidth(), getHeight());
      old.setBounds(0, 0, getWidth(), getHeight());
    }

    @Override
    protected void onSizeChanged (int w, int h, int oldw, int oldh) {
      super.onSizeChanged(w, h, oldw, oldh);
      layoutReceivers();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      receiver.attach();
      old.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      receiver.detach();
      old.detach();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (oldShown) {
        old.draw(c);
        if (!receiver.needPlaceholder()) {
          removeCallbacks(dropOld);
          post(dropOld); // covered
        }
      }
      receiver.draw(c);
    }
  }

  /** Holds the video's view at the video's own shape, fitted and centred. */
  private static final class VideoFrame extends FrameLayout {
    private int videoWidth, videoHeight;

    VideoFrame (Context context) {
      super(context);
    }

    void setVideoSize (int width, int height) {
      if (this.videoWidth != width || this.videoHeight != height) {
        this.videoWidth = width;
        this.videoHeight = height;
        requestLayout();
      }
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int width = MeasureSpec.getSize(widthMeasureSpec), height = MeasureSpec.getSize(heightMeasureSpec);
      setMeasuredDimension(width, height);
      int childWidth = width, childHeight = height;
      if (videoWidth > 0 && videoHeight > 0 && width > 0 && height > 0) {
        final float scale = Math.min((float) width / videoWidth, (float) height / videoHeight);
        childWidth = Math.max(1, Math.round(videoWidth * scale));
        childHeight = Math.max(1, Math.round(videoHeight * scale));
      }
      for (int i = 0; i < getChildCount(); i++) {
        getChildAt(i).measure(MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY));
      }
    }

    @Override
    protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
      final int width = right - left, height = bottom - top;
      for (int i = 0; i < getChildCount(); i++) {
        final View child = getChildAt(i);
        final int cl = (width - child.getMeasuredWidth()) / 2, ct = (height - child.getMeasuredHeight()) / 2;
        child.layout(cl, ct, cl + child.getMeasuredWidth(), ct + child.getMeasuredHeight());
      }
    }
  }

  /** A bar per story: the ones seen full, the current one filling. */
  private static final class BarsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int count, index;
    private float progress;

    BarsView (Context context) {
      super(context);
    }

    void set (int count, int index, float progress) {
      this.count = count;
      this.index = index;
      this.progress = progress;
      invalidate();
    }

    void setProgress (float progress) {
      if (this.progress != progress) {
        this.progress = progress;
        invalidate();
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (count <= 0) {
        return;
      }
      final boolean expressive = xgram();
      final float side = Screen.dp(8f);
      // With many stories the gaps shrink with the bars, so they stay there (they took all the room, and no bar showed)
      final float gap = Math.min(Screen.dp(expressive ? 4f : 3f), (getWidth() - side * 2) / count * .4f);
      final float thickness = Screen.dp(expressive ? 3f : 2f);
      final float top = (getHeight() - thickness) / 2f;
      final float segment = (getWidth() - side * 2 - gap * (count - 1)) / count;
      if (segment <= 0) {
        return;
      }
      final float radius = thickness / 2f;
      final int track = white(expressive ? XgramM3MediaChrome.TRACK_INACTIVE_ALPHA : .35f);
      for (int i = 0; i < count; i++) {
        final float left = side + i * (segment + gap);
        rect.set(left, top, left + segment, top + thickness);
        paint.setColor(track);
        c.drawRoundRect(rect, radius, radius, paint);
        final float fill = i < index ? 1f : i == index ? progress : 0f;
        if (fill > 0f) {
          rect.set(left, top, left + Math.max(Math.min(thickness, segment), segment * fill), top + thickness);
          paint.setColor(0xffffffff);
          c.drawRoundRect(rect, radius, radius, paint);
        }
      }
    }
  }
}
