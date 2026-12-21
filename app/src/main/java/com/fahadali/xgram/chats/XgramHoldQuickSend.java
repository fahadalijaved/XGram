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
import android.graphics.Paint;
import android.graphics.RectF;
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
import com.fahadali.xgram.appearance.XgramMotion;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.core.Media;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.loader.ImageReceiver;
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
  private static final float SELECTED_SCALE = 1.18f;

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
      card.select(index);
      if (index >= 0) {
        XgramHaptics.tick(button);
      }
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

    // it grows from the button
    card.setPivotX(Math.max(0, Math.min(cardWidth, anchorCenterX - (x + shadow))));
    card.setPivotY(cardHeight);
    card.appear();
    return true;
  }

  private void dismiss (boolean animated) {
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
      addView(view);
    }

    void addSticker (Tdlib tdlib, TGStickerObj sticker) {
      StickerCell view = new StickerCell(getContext(), expressive, tdlib, sticker);
      cells.add(view);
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
      for (int i = 0; i < cells.size(); i++) {
        View view = cells.get(i);
        final boolean isSelected = i == index;
        if (view instanceof Selectable && ((Selectable) view).setChosen(isSelected)) {
          animateScale(view, isSelected ? SELECTED_SCALE : 1f);
          view.setTranslationZ(isSelected ? Screen.dp(1f) : 0f); // grows over its neighbours (reordering them laid the panel out again)
        }
      }
    }

    // One spring per cell: a finger sliding over the photos turns it around where it is (each step started a new one,
    // and the old ones went on pulling)
    private final Map<View, XgramExpressive.Spring> springs = new HashMap<>();

    private void animateScale (View view, float scale) {
      if (expressive) {
        // M3E spatial spring (fast, a little bounce); Reduce motion: at once
        XgramExpressive.Spring spring = springs.get(view);
        if (spring == null) {
          spring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, view.getScaleX(), (s, value) -> {
            view.setScaleX(value);
            view.setScaleY(value);
          });
          springs.put(view, spring);
        }
        spring.animateTo(scale);
      } else if (XgramMotion.reduce()) {
        view.setScaleX(scale);
        view.setScaleY(scale);
      } else {
        view.animate().scaleX(scale).scaleY(scale).setDuration(120).setInterpolator(new DecelerateInterpolator()).start();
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

  /** A gallery photo, rounded, with a ring while it is under the finger. */
  private static final class PhotoCell extends View implements Selectable {
    private final boolean expressive;
    private final ImageReceiver receiver;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;
    private boolean chosen;

    PhotoCell (Context context, boolean expressive) {
      super(context);
      this.expressive = expressive;
      this.radius = Screen.dp(expressive ? XgramExpressive.CORNER_M : 4f);
      this.receiver = new ImageReceiver(this, (int) radius);
      ringPaint.setStyle(Paint.Style.STROKE);
      ringPaint.setStrokeWidth(Screen.dp(2.5f));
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
      if (chosen) {
        final float inset = ringPaint.getStrokeWidth() / 2f;
        rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        ringPaint.setColor(expressive ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.iconActive));
        c.drawRoundRect(rect, radius, radius, ringPaint);
      }
    }
  }

  /** A recent sticker (it plays, as in the keyboard), on a tile while it is under the finger. */
  private static final class StickerCell extends FrameLayout implements Selectable {
    private final boolean expressive;
    private final StickerSmallView sticker;
    private final Paint tilePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean chosen;

    StickerCell (Context context, boolean expressive, Tdlib tdlib, TGStickerObj obj) {
      super(context);
      this.expressive = expressive;
      setWillNotDraw(false);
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

    @Override
    protected void onDraw (Canvas c) {
      if (chosen) {
        final float radius = Screen.dp(expressive ? XgramExpressive.CORNER_L : 6f);
        rect.set(0, 0, getWidth(), getHeight());
        tilePaint.setColor(expressive ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) : Theme.getColor(ColorId.fillingPressed));
        c.drawRoundRect(rect, radius, radius, tilePaint);
      }
      super.onDraw(c);
    }
  }
}
