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
import android.database.Cursor;
import android.database.CursorWrapper;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3Preview;
import com.fahadali.xgram.appearance.XgramMotion;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.core.Media;
import org.thunderdog.challegram.filegen.PhotoGenerationInfo;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.gif.GifActor;
import org.thunderdog.challegram.loader.gif.GifFile;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.telegram.RightId;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.widget.BaseRootLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import tgx.td.Td;

/**
 * Hold to send recent (an idea from exteraGram): hold the attach button and the latest photos of the gallery show in a
 * small panel above it; hold the emoji button and the recent stickers do. Without lifting the finger, slide onto one
 * (it grows, with a tick) and let go to send it; let go anywhere else to cancel. A quick tap still opens the attach
 * menu or the emoji keyboard, and a quick swipe up from the attach button still opens the camera (BaseRootLayout): the
 * panel takes the gesture only once the hold is reached and there is something to show.
 * <p>
 * The cells are too small to tell similar screenshots apart, so staying on one opens it large, as 3D Touch did: it
 * keeps growing under the finger while the others and the chat step back, with ticks that get stronger, and then pops
 * open next to the panel. Letting go still sends it; sliding on shows the next one large at once, and sliding off the
 * panel closes the preview.
 * <p>
 * It stays out of the way (the buttons act as before) when Message box buttons › Hold to send recent is off, while a
 * message is edited, in previews, where photos (or stickers) can't be sent, or without access to the gallery. Sending
 * goes through the chat's own paths (the attach sheet's for a photo, the sticker keyboard's for a sticker), so slow
 * mode, restrictions, scheduled chats, silent sending and the reply all work as usual.
 * <p>
 * Expressive design: a surfaceContainerHigh card with 20dp corners and level 3 elevation that springs up from the
 * button, a labelLarge title, 12dp photo corners, a primary ring (photos) or a secondaryContainer tile (stickers) under
 * the finger, which springs larger. Classic: a filling-colored rounded popup with a hairline outline, as Telegram X's
 * menus.
 */
public final class XgramHoldQuickSend implements View.OnTouchListener, View.OnAttachStateChangeListener {
  public static final int KIND_PHOTOS = 0, KIND_STICKERS = 1;

  private static final int MAX_ITEMS = 12, MAX_COLUMNS = 6;
  // The one under the finger grows and the others step back: no ring or tile, whose shape and color never fitted them all
  private static final float SELECTED_SCALE = 1.22f, OTHERS_ALPHA = .6f;
  // Staying on one: after the delay it is pressed deeper and deeper (0 to 1 over the time), then its preview opens
  private static final long PRESS_DELAY = 250L, PRESS_TIME = 850L, PREVIEW_SWITCH_DELAY = 70L;
  private static final int PRESS_TICKS = 4;
  private static final float DEPTH_GROW = .25f, DEPTH_RECEDE = .08f, DEPTH_SCRIM = .6f;

  /** Lets {@code button} (the attach or the emoji button of {@code c}) take a hold. Its click stays as it is. */
  public static void attach (@NonNull MessagesController c, @Nullable View button, int kind) {
    if (button == null) {
      return;
    }
    XgramHoldQuickSend holder = new XgramHoldQuickSend(c, button, kind);
    button.setOnTouchListener(holder);
    button.addOnAttachStateChangeListener(holder);
  }

  private final MessagesController c;
  private final View button;
  private final int kind;
  private final Runnable holdRunnable = this::onHoldReached;

  private boolean tracking, holdReached, loaded, active;
  private float downX, downY, lastX, lastY;
  private int loadGeneration;
  private final List<ImageGalleryFile> photos = new ArrayList<>();
  private final List<TGStickerObj> stickers = new ArrayList<>();

  private @Nullable PopupWindow window;
  private @Nullable Card card;
  private int selected = -1;

  // The large preview of the cell the finger stays on, in a window of its own next to the panel
  private final Runnable pressFrame = this::onPressFrame, previewSwitch = this::showPreview;
  private long pressStart;
  private int pressTicks;
  private final Rect previewArea = new Rect(); // in the window; empty: no room for one
  private int previewGravity;
  private @Nullable PopupWindow previewWindow;
  private @Nullable FrameLayout previewFrame;
  private @Nullable Preview preview;
  private int previewIndex = -1;
  private @Nullable Scrim scrim;

  private XgramHoldQuickSend (MessagesController c, View button, int kind) {
    this.c = c;
    this.button = button;
    this.kind = kind;
  }

  // Gesture

  @Override
  public boolean onTouch (View v, MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        stopTracking();
        active = false;
        dismiss(false);
        if (!applies()) {
          return false;
        }
        tracking = true;
        downX = lastX = e.getRawX();
        downY = lastY = e.getRawY();
        startLoading();
        button.postDelayed(holdRunnable, ViewConfiguration.getLongPressTimeout());
        return false;
      }
      case MotionEvent.ACTION_MOVE: {
        lastX = e.getRawX();
        lastY = e.getRawY();
        if (active) {
          updateSelection(lastX, lastY);
          return true;
        }
        if (tracking) {
          final float slop = Screen.getTouchSlopBig();
          if (Math.abs(lastX - downX) > slop || Math.abs(lastY - downY) > slop) {
            stopTracking(); // a swipe (the camera, a back swipe), not a hold
          }
        }
        return false;
      }
      case MotionEvent.ACTION_UP: {
        if (active) {
          lastX = e.getRawX();
          lastY = e.getRawY();
          updateSelection(lastX, lastY);
          final int index = selected;
          finish(index);
          return true;
        }
        stopTracking();
        return false;
      }
      case MotionEvent.ACTION_CANCEL: {
        if (active) {
          finish(-1);
          return true;
        }
        stopTracking();
        return false;
      }
      default: {
        return active; // a second finger changes nothing while the panel shows
      }
    }
  }

  @Override
  public void onViewAttachedToWindow (@NonNull View v) { }

  @Override
  public void onViewDetachedFromWindow (@NonNull View v) {
    stopTracking();
    active = false;
    dismiss(false);
  }

  private boolean applies () {
    if (!XgramSettings.instance().holdQuickSend() || c.isDestroyed() || c.getChat() == null) {
      return false;
    }
    if (c.inPreviewMode() || c.isInForceTouchMode() || c.isEditingMessage() || !c.canWriteMessages()) {
      return false;
    }
    if (button.getVisibility() != View.VISIBLE || button.getAlpha() == 0f) {
      return false;
    }
    if (kind == KIND_PHOTOS) {
      return c.hasSendMessagePermission(RightId.SEND_PHOTOS);
    }
    return c.hasSendMessagePermission(RightId.SEND_OTHER_MESSAGES);
  }

  private void stopTracking () {
    tracking = false;
    holdReached = false;
    button.removeCallbacks(holdRunnable);
  }

  private void onHoldReached () {
    if (!tracking) {
      return;
    }
    holdReached = true;
    if (loaded) {
      activate();
    }
  }

  private void onLoaded (int generation) {
    if (generation != loadGeneration) {
      return;
    }
    loaded = true;
    if (tracking && holdReached && !active) {
      activate();
    }
  }

  private int itemCount () {
    return kind == KIND_PHOTOS ? photos.size() : stickers.size();
  }

  /** The hold took: the button lets go of the touch (no click, no camera drag) and the panel shows. */
  private void activate () {
    if (!tracking || itemCount() == 0 || !applies()) {
      stopTracking(); // nothing to show: the button keeps the touch, a release is a normal tap
      return;
    }
    button.removeCallbacks(holdRunnable);
    tracking = false;
    active = true;

    final long now = SystemClock.uptimeMillis();
    MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
    button.onTouchEvent(cancel); // its press, ripple and pending click end here
    cancel.recycle();
    ViewParent parent = button.getParent();
    if (parent != null) {
      parent.requestDisallowInterceptTouchEvent(true); // no back swipe, list scroll or keyboard slide takes it now
    }
    BaseActivity activity = UI.getContext(button.getContext());
    if (activity != null && activity.getRootView() instanceof BaseRootLayout) {
      ((BaseRootLayout) activity.getRootView()).xgramCancelVerticalDrag();
    }

    XgramHaptics.longPress(button);
    if (!show()) {
      active = false;
      return;
    }
    updateSelection(lastX, lastY);
  }

  private void finish (int index) {
    active = false;
    stopTracking();
    if (index >= 0 && !c.isDestroyed()) {
      if (kind == KIND_PHOTOS && index < photos.size()) {
        sendPhoto(photos.get(index));
      } else if (kind == KIND_STICKERS && index < stickers.size()) {
        sendSticker(stickers.get(index));
      }
    }
    dismiss(true);
  }

  // Loading

  private void startLoading () {
    final int generation = ++loadGeneration;
    loaded = false;
    photos.clear();
    stickers.clear();
    if (kind == KIND_PHOTOS) {
      Media.instance().post(() -> {
        final List<ImageGalleryFile> result = loadRecentPhotos();
        UI.post(() -> {
          if (generation == loadGeneration) {
            photos.clear();
            photos.addAll(result);
          }
          onLoaded(generation);
        });
      });
    } else {
      final Tdlib tdlib = c.tdlib();
      tdlib.send(new TdApi.GetRecentStickers(false), (result, error) -> UI.post(() -> {
        if (generation == loadGeneration && result != null) {
          stickers.clear();
          for (TdApi.Sticker sticker : result.stickers) {
            if (stickers.size() >= MAX_ITEMS) {
              break;
            }
            if (sticker == null || sticker.sticker == null || sticker.fullType instanceof TdApi.StickerFullTypeCustomEmoji) {
              continue;
            }
            stickers.add(new TGStickerObj(tdlib, sticker, null, sticker.fullType));
          }
        }
        onLoaded(generation);
      }));
    }
  }

  /** The newest photos of the gallery (Telegram X's own gallery reading); empty without access. On Media's thread. */
  private static List<ImageGalleryFile> loadRecentPhotos () {
    final List<ImageGalleryFile> result = new ArrayList<>();
    Cursor cursor = Media.instance().getGalleryCursor(0, false); // newest first; null without access
    if (cursor == null) {
      return result;
    }
    try {
      // only the first rows: parsing a whole gallery checks every file
      Media.Gallery gallery = Media.instance().parseGallery(new FirstRows(cursor, MAX_ITEMS * 2), true, ImageFile.CENTER_CROP);
      if (gallery != null) {
        for (ImageFile file : gallery.getAllImages()) {
          if (file instanceof ImageGalleryFile && !((ImageGalleryFile) file).isVideo()) {
            result.add((ImageGalleryFile) file);
            if (result.size() >= MAX_ITEMS) {
              break;
            }
          }
        }
      }
    } catch (Throwable ignored) {
      result.clear();
    }
    Media.closeCursor(cursor);
    return result;
  }

  /** A cursor that ends after its first {@code limit} rows. */
  private static final class FirstRows extends CursorWrapper {
    private final int limit;

    FirstRows (Cursor cursor, int limit) {
      super(cursor);
      this.limit = limit;
    }

    @Override
    public int getCount () {
      return Math.min(super.getCount(), limit);
    }

    @Override
    public boolean moveToNext () {
      return getPosition() + 1 < limit && super.moveToNext();
    }
  }

  // Sending (the chat's own paths)

  private void sendPhoto (@NonNull ImageGalleryFile file) {
    if (c.showSlowModeRestriction(button, null) || c.showRestriction(button, RightId.SEND_PHOTOS)) {
      return;
    }
    c.pickDateOrProceed(Td.newSendOptions(), (sendOptions, disableMarkdown) ->
      c.sendPhotosAndVideosCompressed(new ImageGalleryFile[] {file}, false, sendOptions, false, false, false, false)
    );
  }

  private void sendSticker (@NonNull TGStickerObj sticker) {
    c.onSendSticker(button, sticker, Td.newSendOptions()); // the sticker keyboard's path: restrictions, slow mode, scheduling
  }

  // Selection

  private void updateSelection (float rawX, float rawY) {
    final Card card = this.card;
    if (card == null) {
      return;
    }
    final int index = card.findCellAt(rawX, rawY);
    if (index != selected) {
      selected = index;
      stopPress();
      card.select(index);
      if (index >= 0) {
        XgramHaptics.tick(button);
      }
      if (index >= 0 && previewWindow != null) {
        button.postDelayed(previewSwitch, PREVIEW_SWITCH_DELAY); // not for every one a quick slide passes
        return;
      }
      closePreview(true);
      if (scrim != null) {
        scrim.fadeTo(0f);
      }
      if (index >= 0 && !previewArea.isEmpty()) {
        pressStart = SystemClock.uptimeMillis() + PRESS_DELAY;
        pressTicks = 0;
        button.postDelayed(pressFrame, PRESS_DELAY);
      }
    }
  }

  // Preview

  private void stopPress () {
    button.removeCallbacks(pressFrame);
    button.removeCallbacks(previewSwitch);
  }

  /** The finger stays: deeper with every frame. Timed here, not by an animator: those end at once with animations off. */
  private void onPressFrame () {
    final Card card = this.card;
    if (!active || card == null || selected < 0) {
      return;
    }
    final float depth = (SystemClock.uptimeMillis() - pressStart) / (float) PRESS_TIME;
    if (depth >= 1f) {
      showPreview();
      return;
    }
    if (depth > 0f) {
      if (!XgramMotion.reduce()) {
        card.setDepth(selected, depth);
      }
      if (scrim == null) {
        scrim = Scrim.over(button.getRootView());
      }
      if (scrim != null) {
        scrim.set(DEPTH_SCRIM * depth);
      }
      final int ticks = (int) (depth * PRESS_TICKS);
      if (ticks > pressTicks) {
        pressTicks = ticks;
        XgramHaptics.pullStep(button, depth);
      }
    }
    button.postOnAnimation(pressFrame);
  }

  /** Opens the preview of the cell under the finger, or shows it in the open one. */
  private void showPreview () {
    final Card card = this.card;
    final int index = selected;
    if (!active || card == null || index < 0 || index >= itemCount() || button.getWindowToken() == null) {
      return;
    }
    final Context context = button.getContext();
    final int slack = Screen.dp(14f); // room for the shadow, as the panel's
    final boolean opens = previewWindow == null;
    if (!opens && previewIndex == index) {
      return; // slid off it and back before the other one showed
    }
    if (opens) {
      FrameLayout frame = new FrameLayout(context);
      frame.setClipChildren(false);
      frame.setClipToPadding(false);
      final int top = Math.max(0, previewArea.top - slack), left = Math.max(0, previewArea.left - slack);
      final int right = Math.min(button.getRootView().getWidth(), previewArea.right + slack);
      frame.setPadding(previewArea.left - left, previewArea.top - top, right - previewArea.right, slack);
      PopupWindow window = new PopupWindow(frame, right - left, previewArea.bottom + slack - top, false);
      window.setTouchable(false);
      window.setFocusable(false);
      window.setOutsideTouchable(false);
      window.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
      window.setAnimationStyle(0);
      window.setBackgroundDrawable(null);
      try {
        window.showAtLocation(button, Gravity.LEFT | Gravity.TOP, left, top);
      } catch (Throwable t) {
        card.releaseDepth();
        if (scrim != null) {
          scrim.fadeTo(0f);
        }
        return;
      }
      previewWindow = window;
      previewFrame = frame;
      XgramHaptics.pullArmed(button);
    }
    final Preview last = preview;
    final Preview next = kind == KIND_PHOTOS ?
      new PhotoPreview(context, photos.get(index), previewArea.width(), previewArea.height()) :
      new StickerPreview(context, stickers.get(index), previewArea.width(), previewArea.height());
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(next.contentWidth, next.contentHeight, previewGravity);
    previewFrame.addView(next, params);
    preview = next;
    previewIndex = index;
    // Out of the cell it came from
    final Rect bounds = new Rect();
    Gravity.apply(previewGravity, next.contentWidth, next.contentHeight, previewArea, bounds);
    final View cell = card.cells.get(index);
    final int[] location = new int[2];
    card.getLocationOnScreen(location);
    final int[] window = new int[2];
    button.getLocationOnScreen(window);
    final int[] inWindow = new int[2];
    button.getLocationInWindow(inWindow);
    final float cellX = location[0] - window[0] + inWindow[0] + (cell.getLeft() + cell.getRight()) / 2f;
    final float cellY = location[1] - window[1] + inWindow[1] + (cell.getTop() + cell.getBottom()) / 2f;
    next.setPivotX(Math.max(0f, Math.min(bounds.width(), cellX - bounds.left)));
    next.setPivotY(Math.max(0f, Math.min(bounds.height(), cellY - bounds.top)));
    next.appear(opens ? .7f : .94f);
    if (last != null) {
      last.disappear(() -> removePreview(last));
    }
    card.releaseDepth();
    if (scrim == null) {
      scrim = Scrim.over(button.getRootView());
    }
    if (scrim != null) {
      scrim.fadeTo(1f);
    }
  }

  private static void removePreview (Preview preview) {
    preview.release();
    if (preview.getParent() instanceof ViewGroup) {
      ((ViewGroup) preview.getParent()).removeView(preview);
    }
  }

  private void closePreview (boolean animated) {
    final PopupWindow window = previewWindow;
    final FrameLayout frame = previewFrame;
    final Preview preview = this.preview;
    previewWindow = null;
    previewFrame = null;
    this.preview = null;
    previewIndex = -1;
    if (window == null) {
      return;
    }
    final Runnable end = () -> {
      if (frame != null) {
        for (int i = 0; i < frame.getChildCount(); i++) {
          ((Preview) frame.getChildAt(i)).release(); // also one still fading out
        }
      }
      dismissSafely(window);
    };
    if (animated && preview != null) {
      preview.disappear(end);
    } else {
      end.run();
    }
  }

  // Panel

  private boolean show () {
    final View root = button.getRootView();
    if (root == null || button.getWindowToken() == null) {
      return false;
    }
    final Context context = button.getContext();
    final boolean expressive = XgramExpressive.isEnabled();
    final int count = itemCount();

    final int margin = Screen.dp(12f);
    final int pad = Screen.dp(expressive ? 12f : 10f);
    final int gap = Screen.dp(expressive ? 6f : 4f);
    final int columns = Math.min(count, MAX_COLUMNS);
    final int rows = (count + columns - 1) / columns;
    final int available = root.getWidth() - margin * 2;
    final int cell = Math.max(Screen.dp(36f), Math.min(Screen.dp(64f), (available - pad * 2 - gap * (columns - 1)) / columns));

    final Card card = new Card(context, expressive, kind, pad, gap, cell, columns);
    if (kind == KIND_PHOTOS) {
      for (ImageGalleryFile file : photos) {
        card.addPhoto(file);
      }
    } else {
      for (TGStickerObj sticker : stickers) {
        card.addSticker(c.tdlib(), sticker);
      }
    }
    final int cardWidth = pad * 2 + columns * cell + (columns - 1) * gap;
    final int cardHeight = card.titleHeight() + pad + rows * cell + (rows - 1) * gap;
    final int shadow = Screen.dp(14f); // room for the elevation shadow and the grown cell

    FrameLayout frame = new FrameLayout(context);
    frame.setClipChildren(false);
    frame.setClipToPadding(false);
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(cardWidth, cardHeight);
    params.leftMargin = params.rightMargin = params.topMargin = params.bottomMargin = shadow;
    frame.addView(card, params);

    final int windowWidth = cardWidth + shadow * 2, windowHeight = cardHeight + shadow * 2;
    final int[] location = new int[2];
    button.getLocationInWindow(location);
    final int anchorCenterX = location[0] + button.getWidth() / 2;
    int x = anchorCenterX - windowWidth / 2;
    x = Math.max(margin - shadow, Math.min(root.getWidth() - margin + shadow - windowWidth, x));
    final int y = Math.max(0, location[1] - windowHeight + shadow - Screen.dp(4f));

    PopupWindow window = new PopupWindow(frame, windowWidth, windowHeight, false);
    window.setTouchable(false); // the button keeps the finger; the panel only shows
    window.setFocusable(false);
    window.setOutsideTouchable(false);
    window.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
    window.setAnimationStyle(0);
    window.setBackgroundDrawable(null);
    try {
      window.showAtLocation(button, Gravity.LEFT | Gravity.TOP, x, y);
    } catch (Throwable t) {
      card.release();
      return false;
    }
    this.window = window;
    this.card = card;
    this.selected = -1;
    findPreviewArea(root, x + shadow, y + shadow, cardWidth, cardHeight, margin);

    // it grows from the button
    card.setPivotX(Math.max(0, Math.min(cardWidth, anchorCenterX - (x + shadow))));
    card.setPivotY(cardHeight);
    card.appear();
    return true;
  }

  /** Where a preview fits: above the panel, or beside it where that is too low (a phone on its side). */
  private void findPreviewArea (View root, int cardLeft, int cardTop, int cardWidth, int cardHeight, int margin) {
    final int top = HeaderView.getTopOffset() + Screen.dp(8f), gap = Screen.dp(12f);
    final int above = cardTop - gap - top;
    final int leftSide = cardLeft - gap - margin, rightSide = root.getWidth() - margin - (cardLeft + cardWidth + gap);
    final int beside = Math.min(Math.max(leftSide, rightSide), cardTop + cardHeight - top);
    if (above >= Screen.dp(200f) || above >= beside) {
      final int width = Math.min(root.getWidth() - margin * 2, Math.max(cardWidth, Screen.dp(480f)));
      final int left = Math.max(margin, Math.min(root.getWidth() - margin - width, cardLeft + (cardWidth - width) / 2));
      previewArea.set(left, top, left + width, cardTop - gap);
      previewGravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    } else if (leftSide >= rightSide) {
      previewArea.set(margin, top, cardLeft - gap, cardTop + cardHeight);
      previewGravity = Gravity.BOTTOM | Gravity.RIGHT;
    } else {
      previewArea.set(cardLeft + cardWidth + gap, top, root.getWidth() - margin, cardTop + cardHeight);
      previewGravity = Gravity.BOTTOM | Gravity.LEFT;
    }
    if (previewArea.width() < Screen.dp(96f) || previewArea.height() < Screen.dp(96f)) {
      previewArea.setEmpty(); // no larger than a cell
    }
  }

  private void dismiss (boolean animated) {
    stopPress();
    closePreview(animated);
    if (scrim != null) {
      scrim.close(animated);
      scrim = null;
    }
    final PopupWindow window = this.window;
    final Card card = this.card;
    this.window = null;
    this.card = null;
    this.selected = -1;
    if (window == null) {
      return;
    }
    if (card == null || !animated) {
      if (card != null) {
        card.release();
      }
      dismissSafely(window);
      return;
    }
    card.disappear(() -> {
      card.release();
      dismissSafely(window);
    });
  }

  private static void dismissSafely (PopupWindow window) {
    try {
      window.dismiss();
    } catch (Throwable ignored) { }
  }

  /** The panel: a title over a grid of recent photos or stickers; the cell under the finger is selected. */
  private static final class Card extends ViewGroup {
    private final boolean expressive;
    private final int pad, gap, cell, columns;
    private final TextView title;
    private final List<View> cells = new ArrayList<>();
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int[] location = new int[2];

    Card (Context context, boolean expressive, int kind, int pad, int gap, int cell, int columns) {
      super(context);
      this.expressive = expressive;
      this.pad = pad;
      this.gap = gap;
      this.cell = cell;
      this.columns = columns;
      setClipChildren(false);
      setClipToPadding(false);
      setWillNotDraw(expressive); // classic draws its hairline outline

      final String label = Lang.getString(kind == KIND_PHOTOS ? R.string.XgramHoldQuickSendPhotos : R.string.XgramHoldQuickSendStickers);
      title = Views.newTextView(context, 13f, expressive ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight), Gravity.CENTER_VERTICAL | (Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT), 0);
      title.setSingleLine(true);
      title.setEllipsize(TextUtils.TruncateAt.END);
      title.setText(label);
      if (expressive) {
        XgramExpressive.applyText(title, XgramExpressive.TS_LABEL_L, false);
        title.setTextColor(XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT));
      }
      addView(title);
      setContentDescription(label);

      GradientDrawable background = new GradientDrawable();
      background.setShape(GradientDrawable.RECTANGLE);
      if (expressive) {
        background.setColor(XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH));
        background.setCornerRadius(Screen.dp(XgramExpressive.CORNER_L_INC));
      } else {
        background.setColor(Theme.fillingColor());
        background.setCornerRadius(Screen.dp(8f));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(1, Screen.dp(.5f)));
      }
      setBackground(background);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        setElevation(Screen.dp(expressive ? XgramExpressive.ELEVATION_3 : 4f));
      }
    }

    int titleHeight () {
      return Screen.dp(expressive ? 40f : 34f);
    }

    void addPhoto (ImageGalleryFile file) {
      PhotoCell view = new PhotoCell(getContext(), expressive);
      view.setFile(file);
      cells.add(view);
      addSpring();
      addView(view);
    }

    void addSticker (Tdlib tdlib, TGStickerObj sticker) {
      StickerCell view = new StickerCell(getContext(), expressive, tdlib, sticker);
      cells.add(view);
      addSpring();
      addView(view);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int width = MeasureSpec.getSize(widthMeasureSpec);
      final int height = MeasureSpec.getSize(heightMeasureSpec);
      title.measure(MeasureSpec.makeMeasureSpec(Math.max(0, width - pad * 2), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(titleHeight(), MeasureSpec.EXACTLY));
      final int spec = MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY);
      for (View view : cells) {
        view.measure(spec, spec);
      }
      setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout (boolean changed, int l, int t, int r, int b) {
      final int width = r - l;
      title.layout(pad, 0, width - pad, titleHeight());
      final boolean rtl = Lang.rtl();
      for (int i = 0; i < cells.size(); i++) {
        final int column = i % columns, row = i / columns;
        final int left = rtl ? width - pad - (column + 1) * cell - column * gap : pad + column * (cell + gap);
        final int top = titleHeight() + row * (cell + gap);
        View view = cells.get(i);
        view.layout(left, top, left + cell, top + cell);
        view.setPivotX(cell / 2f);
        view.setPivotY(cell / 2f);
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      super.onDraw(c);
      if (!expressive) {
        final float inset = strokePaint.getStrokeWidth() / 2f;
        final float radius = Screen.dp(8f);
        rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        strokePaint.setColor(Theme.separatorColor());
        c.drawRoundRect(rect, radius, radius, strokePaint);
      }
    }

    /** The cell at the screen point (a cell's share of the gaps around it counts), or -1. */
    int findCellAt (float rawX, float rawY) {
      getLocationOnScreen(location);
      final float x = rawX - location[0], y = rawY - location[1];
      final float half = gap / 2f;
      for (int i = 0; i < cells.size(); i++) {
        View view = cells.get(i);
        if (x >= view.getLeft() - half && x < view.getRight() + half && y >= view.getTop() - half && y < view.getBottom() + half) {
          return i;
        }
      }
      return -1;
    }

    void select (int index) {
      foldDepth();
      for (int i = 0; i < cells.size(); i++) {
        View view = cells.get(i);
        final boolean isSelected = i == index;
        animateScale(i, isSelected ? SELECTED_SCALE : 1f);
        if (view instanceof Selectable && ((Selectable) view).setChosen(isSelected)) {
          // Grows over its neighbours (reordering them laid the panel out again); a photo has a shadow there
          view.setTranslationZ(isSelected ? Screen.dp(view instanceof PhotoCell ? 8f : 1f) : 0f);
        }
        animateAlpha(view, index == -1 || isSelected ? 1f : OTHERS_ALPHA);
      }
    }

    private final Map<View, Float> alphas = new HashMap<>();

    private void animateAlpha (View view, float alpha) {
      final Float now = alphas.put(view, alpha);
      if ((now != null ? now : 1f) != alpha) { // (a fade, so it stays with Reduce motion)
        view.animate().alpha(alpha).setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
      }
    }

    // One spring per cell: a finger sliding over the photos turns it around where it is (each step started a new one,
    // and the old ones went on pulling). M3E's fast spatial spring with a little bounce, the plain one in the classic
    // design; at once with Reduce motion
    private final List<XgramExpressive.Spring> springs = new ArrayList<>();
    private float depth;
    private int depthIndex = -1;

    private void addSpring () {
      final int index = springs.size();
      springs.add(new XgramExpressive.Spring(expressive ? XgramExpressive.SPATIAL_FAST : XgramExpressive.STD_SPATIAL_FAST, 1f, (s, value) -> applyScale(index)));
    }

    private void animateScale (int index, float scale) {
      springs.get(index).animateTo(scale);
    }

    private float scaleOf (int index) {
      return springs.get(index).getValue() * (depth == 0f ? 1f : index == depthIndex ? 1f + DEPTH_GROW * depth : 1f - DEPTH_RECEDE * depth);
    }

    private void applyScale (int index) {
      final float scale = scaleOf(index);
      View view = cells.get(index);
      view.setScaleX(scale);
      view.setScaleY(scale);
    }

    /** The finger stays on the cell at {@code index}: it comes closer and the others go further away. */
    void setDepth (int index, float depth) {
      this.depthIndex = index;
      this.depth = depth;
      for (int i = 0; i < cells.size(); i++) {
        applyScale(i);
      }
    }

    /** The springs go on from the sizes the depth left the cells at. */
    private void foldDepth () {
      if (depth == 0f) {
        return;
      }
      for (int i = 0; i < springs.size(); i++) {
        springs.get(i).setValue(scaleOf(i));
      }
      depth = 0f;
      depthIndex = -1;
    }

    /** The preview opened: the cells spring back to where they were before the finger stayed. */
    void releaseDepth () {
      final int index = depthIndex;
      if (depth != 0f) {
        foldDepth();
        for (int i = 0; i < springs.size(); i++) {
          animateScale(i, i == index ? SELECTED_SCALE : 1f);
        }
      }
    }

    private @Nullable XgramExpressive.Spring appearSpring;

    void appear () {
      setAlpha(0f);
      if (XgramMotion.reduce()) {
        animate().alpha(1f).setDuration(120).start();
      } else if (expressive) {
        setScaleX(.8f);
        setScaleY(.8f);
        animate().alpha(1f).setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
        appearSpring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, .8f, (s, value) -> {
          setScaleX(value);
          setScaleY(value);
        });
        appearSpring.animateTo(1f);
      } else {
        setTranslationY(Screen.dp(8f));
        animate().alpha(1f).translationY(0f).setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
      }
    }

    void disappear (Runnable after) {
      animate().cancel();
      if (appearSpring != null) {
        appearSpring.cancel(); // let go while it still grows: it shrinks from there, nothing pulls it back
        appearSpring = null;
      }
      final float scale = expressive && !XgramMotion.reduce() ? getScaleX() * .92f : getScaleX();
      animate().alpha(0f).scaleX(scale).scaleY(scale)
        .setDuration(expressive ? 100 : 120).setInterpolator(new DecelerateInterpolator())
        .withEndAction(after).start();
    }

    /** Lets go of the images and stickers. */
    void release () {
      for (XgramExpressive.Spring spring : springs) {
        spring.cancel();
      }
      for (View view : cells) {
        if (view instanceof Selectable) {
          ((Selectable) view).release();
        }
      }
    }
  }

  private interface Selectable {
    /** True if it changed. */
    boolean setChosen (boolean chosen);

    void release ();
  }

  /** A gallery photo, rounded. */
  private static final class PhotoCell extends View implements Selectable {
    private final ImageReceiver receiver;
    private boolean chosen;

    PhotoCell (Context context, boolean expressive) {
      super(context);
      final float radius = Screen.dp(expressive ? XgramExpressive.CORNER_M : 4f);
      // Cut by the view: the receiver leaves the corners of gallery photos square. Its outline is the shadow's too
      this.receiver = new ImageReceiver(this, 0);
      setOutlineProvider(new android.view.ViewOutlineProvider() {
        @Override
        public void getOutline (View view, android.graphics.Outline outline) {
          outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
        }
      });
      setClipToOutline(true);
    }

    void setFile (ImageGalleryFile file) {
      receiver.requestFile(file);
    }

    @Override
    public boolean setChosen (boolean chosen) {
      if (this.chosen != chosen) {
        this.chosen = chosen;
        invalidate();
        return true;
      }
      return false;
    }

    @Override
    public void release () {
      receiver.requestFile(null);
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
    protected void onDraw (Canvas c) {
      receiver.setBounds(0, 0, getWidth(), getHeight());
      if (receiver.needPlaceholder()) {
        receiver.drawPlaceholder(c);
      }
      receiver.draw(c);
    }
  }

  /** A recent sticker (it plays, as in the keyboard). */
  private static final class StickerCell extends FrameLayout implements Selectable {
    private final StickerSmallView sticker;
    private boolean chosen;

    StickerCell (Context context, boolean expressive, Tdlib tdlib, TGStickerObj obj) {
      super(context);
      sticker = new StickerSmallView(context, Screen.dp(4f));
      sticker.init(tdlib);
      sticker.setSticker(obj);
      sticker.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      sticker.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      addView(sticker);
    }

    @Override
    public boolean onInterceptTouchEvent (MotionEvent ev) {
      return true; // the panel takes no touches; the sticker's own preview never opens from it
    }

    @Override
    public boolean setChosen (boolean chosen) {
      if (this.chosen != chosen) {
        this.chosen = chosen;
        invalidate();
        return true;
      }
      return false;
    }

    @Override
    public void release () {
      sticker.setSticker(null);
      sticker.performDestroy();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      sticker.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      sticker.detach();
    }
  }

  /** The chat steps back under the panel: a scrim over the window's content, below the panel's and the preview's own windows. */
  private static final class Scrim extends Drawable {
    private final ViewGroup root;
    private final XgramExpressive.Spring spring;
    private float amount;

    @Nullable
    static Scrim over (@Nullable View root) {
      return root instanceof ViewGroup ? new Scrim((ViewGroup) root) : null;
    }

    private Scrim (ViewGroup root) {
      this.root = root;
      this.spring = new XgramExpressive.Spring(XgramExpressive.EFFECTS_DEFAULT, 0f, (s, value) -> show(value)).setThreshold(.004f);
      setBounds(0, 0, root.getWidth(), root.getHeight());
      root.getOverlay().add(this);
    }

    private void show (float amount) {
      this.amount = Math.max(0f, Math.min(1f, amount));
      invalidateSelf();
    }

    void set (float amount) {
      spring.setValue(amount);
      show(amount);
    }

    void fadeTo (float amount) {
      spring.animateTo(amount);
    }

    void close (boolean animated) {
      if (animated && amount > 0f) {
        spring.setEndListener(() -> root.getOverlay().remove(this));
        spring.animateTo(0f);
      } else {
        spring.cancel();
        root.getOverlay().remove(this);
      }
    }

    @Override
    public void draw (@NonNull Canvas c) {
      if (amount > 0f) {
        c.drawColor(XgramExpressive.withAlpha(0xff000000, XgramM3Preview.SCRIM_ALPHA * amount));
      }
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

  /** A cell's content, large. */
  private abstract static class Preview extends View {
    protected int contentWidth, contentHeight;
    private @Nullable XgramExpressive.Spring spring;

    Preview (Context context) {
      super(context);
    }

    /** As large as fits into {@code maxWidth} x {@code maxHeight}. */
    protected final void fit (float width, float height, int maxWidth, int maxHeight) {
      final float scale = Math.min(maxWidth / width, maxHeight / height);
      contentWidth = Math.max(1, Math.round(width * scale));
      contentHeight = Math.max(1, Math.round(height * scale));
    }

    final void appear (float from) {
      setAlpha(0f);
      animate().alpha(1f).setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
      if (!XgramMotion.reduce()) {
        setScaleX(from);
        setScaleY(from);
        spring = new XgramExpressive.Spring(XgramExpressive.isEnabled() ? XgramExpressive.SPATIAL_DEFAULT : XgramExpressive.STD_SPATIAL_DEFAULT, from, (s, value) -> {
          setScaleX(value);
          setScaleY(value);
        });
        spring.animateTo(1f);
      }
    }

    final void disappear (Runnable after) {
      if (spring != null) {
        spring.cancel();
      }
      animate().cancel();
      final float scale = XgramMotion.reduce() ? getScaleX() : getScaleX() * .94f;
      animate().alpha(0f).scaleX(scale).scaleY(scale).setDuration(110).setInterpolator(new DecelerateInterpolator()).withEndAction(after).start();
    }

    /** Lets go of the images; more than once is fine. */
    void release () {
      if (spring != null) {
        spring.cancel();
      }
    }
  }

  private static final class PhotoPreview extends Preview {
    private final ImageReceiver thumb, image;

    PhotoPreview (Context context, ImageGalleryFile file, int maxWidth, int maxHeight) {
      super(context);
      final boolean expressive = XgramExpressive.isEnabled();
      final float width = Math.max(0, file.getWidth()), height = Math.max(0, file.getHeight());
      if (width == 0f || height == 0f) {
        fit(1f, 1f, maxWidth, maxHeight);
      } else {
        // A very long one (a scrolling screenshot) is cut, or it would be a thin line
        final float ratio = Math.max(1f / 3f, Math.min(3f, width / height));
        fit(ratio, 1f, maxWidth, maxHeight);
      }
      final float radius = Screen.dp(expressive ? XgramExpressive.CORNER_XL : 8f);
      setOutlineProvider(new android.view.ViewOutlineProvider() {
        @Override
        public void getOutline (View view, android.graphics.Outline outline) {
          outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Math.min(radius, Math.min(view.getWidth(), view.getHeight()) / 4f));
        }
      });
      setClipToOutline(true);
      setElevation(Screen.dp(XgramExpressive.ELEVATION_3));
      setBackgroundColor(expressive ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.fillingColor()); // behind a see-through picture

      // The cell's own picture at once, then a sharp one over it (as the photo viewer)
      ImageGalleryFile small = new ImageGalleryFile(file);
      small.setScaleType(ImageFile.CENTER_CROP);
      thumb = new ImageReceiver(this, 0);
      thumb.requestFile(small);
      ImageGalleryFile large = new ImageGalleryFile(file);
      large.setScaleType(ImageFile.CENTER_CROP);
      large.setNeedThumb(false);
      large.setSize(Math.min(PhotoGenerationInfo.SIZE_LIMIT, Math.max(contentWidth, contentHeight)));
      large.setNoCache();
      large.setForceArgb8888();
      large.setNeedHiRes();
      image = new ImageReceiver(this, 0);
      image.requestFile(large);
    }

    @Override
    void release () {
      super.release();
      thumb.destroy();
      image.destroy();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      thumb.attach();
      image.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      thumb.detach();
      image.detach();
    }

    @Override
    protected void onDraw (Canvas c) {
      if (image.needPlaceholder()) {
        thumb.setBounds(0, 0, getWidth(), getHeight());
        thumb.draw(c);
      }
      image.setBounds(0, 0, getWidth(), getHeight());
      image.draw(c);
    }
  }

  /** The sticker as Telegram X's own preview shows it: it plays, and everything else stands still meanwhile. */
  private static final class StickerPreview extends Preview {
    private final TGStickerObj sticker;
    private final ImageReceiver thumb, image;
    private final GifReceiver animation;
    private @Nullable GifFile frozenFor;

    StickerPreview (Context context, TGStickerObj sticker, int maxWidth, int maxHeight) {
      super(context);
      this.sticker = sticker;
      final int max = Math.min(Screen.dp(200f), Math.min(maxWidth, maxHeight));
      final int width = sticker.getWidth(), height = sticker.getHeight();
      if (width <= 0 || height <= 0) {
        fit(1f, 1f, max, max); // TDLib gives video stickers without sizes in their files 0x0
      } else {
        fit(width, height, max, max);
      }
      thumb = new ImageReceiver(this, 0);
      thumb.requestFile(sticker.getImage());
      image = new ImageReceiver(this, 0);
      image.requestFile(sticker.getFullImage());
      animation = new GifReceiver(this);
      if (sticker.isAnimated()) {
        frozenFor = sticker.getFullAnimation();
        if (frozenFor != null) {
          GifActor.addFreezeReason(frozenFor, true);
        }
        animation.requestFile(frozenFor);
      }
    }

    @Override
    void release () {
      super.release();
      thumb.destroy();
      image.destroy();
      animation.destroy();
      if (frozenFor != null) {
        GifActor.addFreezeReason(frozenFor, false);
        frozenFor = null;
      }
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      thumb.attach();
      image.attach();
      animation.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      thumb.detach();
      image.detach();
      animation.detach();
    }

    @Override
    protected void onDraw (Canvas c) {
      final int width = getWidth(), height = getHeight();
      thumb.setBounds(0, 0, width, height);
      if (sticker.isAnimated()) {
        animation.setBounds(0, 0, width, height);
        if (animation.needPlaceholder()) {
          thumb.draw(c);
        } else {
          animation.draw(c);
        }
      } else {
        image.setBounds(0, 0, width, height);
        if (image.needPlaceholder()) {
          thumb.draw(c);
        }
        image.draw(c);
      }
    }
  }
}
