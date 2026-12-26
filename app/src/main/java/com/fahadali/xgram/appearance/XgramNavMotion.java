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
package com.fahadali.xgram.appearance;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.RoundedCorner;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.navigation.FloatingButton;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.theme.ThemeManager;
import org.thunderdog.challegram.tool.Screen;

/**
 * Screen transitions of the navigation stack with Expressive design:
 * <ul>
 *   <li>Push / pop: Material shared axis X (96dp slide, a crossfade over the first half) on SPATIAL_DEFAULT.</li>
 *   <li>A page that opens from a card ({@link Grow}): Material's container transform, on the same spring. The page grows out
 *   of the card, Back and both back gestures take it back in. The app bar stays the previous screen's all along, cut out
 *   where the page is; a page whose title is in the app bar has a snapshot of it on itself.</li>
 *   <li>System back gesture: the predictive back card (closing screen shrinks to .9 with rounded corners and
 *   follows the finger's height; after commit the card slides off the screen).</li>
 *   <li>Swipe back anywhere: the same card that follows the finger.</li>
 *   <li>Pull to the next channel: on a forward fade push, the old chat's messages lift and fade and the next chat's
 *   rise in, with the bars cross-fading in place ({@link #beginPullNext}).</li>
 * </ul>
 * In the card modes the live app bar shows the previous screen from the first frame, stationary and at full colour
 * (as Google Messages and Contacts do); the previous screen waits under it at full size behind a light scrim that
 * never covers the bar. The closing screen's app bar is a snapshot drawn on the closing card, and the live bar is cut
 * out where the card is, so the card stays above it. Nothing swaps when the gesture ends. NavigationController feeds
 * the raw factor and calls {@link #end(boolean)} on every finish path.
 * <p>
 * The shared floating button belongs to the closing screen in the card modes: it keeps its look and moves, shrinks and
 * fades with the card. The app bar's switch to the previous screen gives the button that screen's state (hidden when it
 * has none); the button takes it when the gesture commits and goes back as it was when it is cancelled (see
 * FloatingButton#xgramCardBegin).
 */
public final class XgramNavMotion {
  public static final int MODE_NONE = 0, MODE_SHARED_AXIS = 1, MODE_CARD_SYSTEM = 2, MODE_CARD_FINGER = 3;
  /** Pull to the next channel: the old messages lift and fade, the next channel's rise in (Telegram's vertical move). */
  public static final int MODE_PULL_NEXT = 4;

  public static final float SHARED_AXIS_DP = 96f, MIN_SCALE = .9f, EDGE_GAP_DP = 8f, SHRINK_TRAVEL = .4f;
  public static final float FADE_THRESHOLD = .35f;
  /** Swipe back anywhere commits past a third of the width (the card is fully formed at 40% of travel). */
  public static final float FINGER_COMMIT = .33f;
  /** Release spring of back gestures (SPATIAL_DEFAULT). */
  public static final float RELEASE_K = 380f, RELEASE_Z = .8f;
  /** Scrim over the previous screen's content (never over its app bar). */
  public static final float SCRIM_LIGHT = .12f, SCRIM_DARK = .36f;

  private static final Interpolator BACK = new PathInterpolator(.1f, .1f, 0f, 1f);
  private static final Interpolator DECELERATE = new DecelerateInterpolator();

  // Shared axis X numbers, also for the top app bar. p: 0..1 progress of the transition (raw, may overshoot).

  /** Alpha of the screen that leaves. */
  public static float outAlpha (float p) {
    return 1f - XgramMotion.clamp01(p / FADE_THRESHOLD);
  }

  /** Alpha of the screen that comes in. */
  public static float inAlpha (float p) {
    return XgramMotion.clamp01((p - FADE_THRESHOLD) / (1f - FADE_THRESHOLD));
  }

  /**
   * The two screens of a push or a pop trade places in one short crossfade as they slide, over the first
   * {@link #SCREEN_FADE} of the way (about 80 ms, as Android's own activity transition). They used to fade through like
   * the titles: the old screen was gone before the new one began to show, and the whole window blinked to the page colour
   * in between. The titles keep {@link #outAlpha}: two of them over each other would be unreadable.
   */
  public static final float SCREEN_FADE = .5f;

  /** Alpha of the screen that comes in; the one that leaves has the rest. */
  public static float screenInAlpha (float p) {
    final float t = XgramMotion.clamp01(p / SCREEN_FADE);
    return t * t * (3f - 2f * t); // eases at both ends
  }

  /**
   * Alpha of the tab screen that comes in on a tab switch (a fade-through in place; the one that leaves keeps
   * {@link #outAlpha}). It starts while the other is still going, so the page is never empty in between.
   */
  public static float throughInAlpha (float p) {
    final float t = XgramMotion.clamp01((p - .12f) / .6f);
    return t * t * (3f - 2f * t);
  }

  /** translationX of the screen that leaves; e = +1 when new screens come from the right (LTR). */
  public static float outOffset (float p, boolean forward, int e, float distancePx) {
    return (forward ? -1f : 1f) * e * distancePx * p;
  }

  /** translationX of the screen that comes in. */
  public static float inOffset (float p, boolean forward, int e, float distancePx) {
    return (forward ? 1f : -1f) * e * distancePx * (1f - p);
  }

  // Pull to the next channel. t: 0..1 linear time of the move; every alpha runs on t, the travel on pullPos(t).

  public static final long PULL_NEXT_MS = 300L, PULL_NEXT_REDUCED_MS = 200L;
  public static final float PULL_TITLE_SHIFT_DP = 8f, PULL_TITLE_SCALE = .9f;

  private static final Interpolator PULL_POS = new PathInterpolator(.2f, 0f, 0f, 1f);

  /** Position of the lists (M3 standard easing). */
  public static float pullPos (float t) {
    return PULL_POS.getInterpolation(XgramMotion.clamp01(t));
  }

  /** Old chat's messages: gone by half time. */
  public static float pullOutAlpha (float t) {
    return 1f - XgramMotion.clamp01(t / .5f);
  }

  /** Next chat's messages. */
  public static float pullInAlpha (float t) {
    return XgramMotion.clamp01((t - .1f) / .6f);
  }

  /** Next chat's bars and buttons: fully in before the old ones start to leave, so a shared bar never thins out. */
  public static float pullChromeIn (float t) {
    return XgramMotion.clamp01(t / .4f);
  }

  /** Old chat's bars and buttons. */
  public static float pullChromeOut (float t) {
    return 1f - XgramMotion.clamp01((t - .4f) / .4f);
  }

  /** A chat screen that takes part in the pull move. Lift is in px, > 0 draws the messages higher. */
  public interface PullScreen {
    void xgramPullBegin (boolean entering);
    /**
     * edgeTop, edgeBottom: in the screen's own coordinates (px), the one line both chats' top bars and the one line both
     * chats' bottom bars (message box, Mute bar) end at in this frame. The next chat's messages draw only between them,
     * the old chat's bars only outside them, so a message is never drawn over a bar.
     */
    void xgramPullFrame (float lift, float listAlpha, float chromeAlpha, float wallpaperAlpha, float edgeTop, float edgeBottom);
    void xgramPullEnd ();
    /** Where the screen's top bars end now (px, its own coordinates): the pinned bar's backing, the topic tabs. */
    float xgramPullCoverTop ();
    /** Where the screen's bottom bars start now (px, its own coordinates): the message box with its bars, or the Mute bar. */
    float xgramPullCoverBottom ();
    /** False while the chat holds work Back would ask about first (an unsaved edit, picked files): it stays under the next one. */
    boolean xgramPullCanReplace ();
  }

  public static float sharedAxisDistance () {
    return Screen.dpf(SHARED_AXIS_DP);
  }

  /** The card a page opens from, and goes back into. */
  public static final class Grow {
    final RectF rect;
    final float corner;
    final int windowWidth;

    /** {@code rect}: in the window, as it lies there now. */
    public Grow (@NonNull RectF rect, float corner, int windowWidth) {
      this.rect = new RectF(rect);
      this.corner = corner;
      this.windowWidth = windowWidth;
    }

    /** False once the window has another width: the card lies elsewhere. */
    public boolean fits (int windowWidth) {
      return this.windowWidth == windowWidth && !rect.isEmpty();
    }
  }

  /** The page shows over the first part of its way out of the card, over the card itself. */
  private static final float GROW_FADE = .28f;

  private @Nullable Grow nextGrow;
  private boolean growing;
  /** The card of a back gesture ends in {@link #growFrom} instead of leaving the screen; from {@link #closeFrom}. */
  private boolean closesIntoCard;
  private final RectF growFrom = new RectF(), closeFrom = new RectF();
  private float growCorner, closeCorner;

  /** For the next transition: the page grows out of this card, or goes back into it. Null: none. */
  public void setGrow (@Nullable Grow grow, boolean pageHasOwnBar) {
    this.nextGrow = grow;
    this.growHasOwnBar = pageHasOwnBar;
  }

  private boolean growHasOwnBar, growOpenedClip;

  public boolean isGrowing () {
    return active && growing;
  }

  /** Whose app bar shows while a page grows or shrinks: 1 the previous screen's, 0 the page's own (it is there). */
  public float growBar (float factor) {
    return forward && factor == 0f ? 0f : 1f;
  }

  // State

  private static final class Saved {
    float alpha = 1f, scaleX = 1f, scaleY = 1f, translationX, translationY, pivotX, pivotY;
    boolean pivotSet, clipToOutline;
    ViewOutlineProvider outlineProvider;
  }

  private static final class CardOutline extends ViewOutlineProvider {
    final Rect rect = new Rect();
    float radius;

    @Override
    public void getOutline (View view, Outline outline) {
      outline.setRoundRect(rect, radius);
    }
  }

  /** Scrim over the entering screen's content, from the bottom of the app bar down. */
  private static final class EnteringOverlay extends Drawable {
    private final Paint scrimPaint = new Paint();
    private float scrim;

    void setScrim (float scrim) {
      if (this.scrim != scrim) {
        this.scrim = scrim;
        invalidateSelf();
      }
    }

    @Override
    public void draw (@NonNull Canvas c) {
      if (scrim > 0f) {
        scrimPaint.setColor(XgramExpressive.withAlpha(0xff000000, scrim));
        c.drawRect(getBounds(), scrimPaint);
      }
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) { }

    @Override
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }

  /** The closing screen's app bar, drawn on the closing card so it shrinks and fades with it. */
  private static class ClosingHeader extends Drawable {
    private final Picture picture;
    private final float x, y;

    ClosingHeader (Picture picture, float x, float y) {
      this.picture = picture;
      this.x = x;
      this.y = y;
    }

    @Override
    public void draw (@NonNull Canvas c) {
      int save = c.save();
      c.translate(x, y);
      c.drawPicture(picture);
      c.restoreToCount(save);
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) { }

    @Override
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }

  private final ViewGroup rootView, contentWrapper;
  private final HeaderView headerView;
  private final @Nullable FloatingButton floatingButton;
  private final ColorDrawable backdrop;

  private boolean active, released, commit;
  private int mode = MODE_NONE;
  private boolean forward;
  private @Nullable View leftWrap, rightWrap;
  private float width, height, distance, edgeGap, radius, scrimMax;
  private int e = 1;
  private float touchStartY, touchY;
  private float p0, closingScale0, closingX0, closingY0, scrim0;
  private float rightTx, leftTx;
  private boolean clipChildrenWas = true;
  private @Nullable Rect leftTopClip;
  private boolean headerMoved;
  private float headerTranslation0;
  private float headerX, headerY;
  // Pull to the next channel: the two chat screens and how far their messages travel (px)
  private @Nullable PullScreen pullLeft, pullRight;
  private float pullTravel;

  private final Saved leftSaved = new Saved(), rightSaved = new Saved();
  private final CardOutline rightOutline = new CardOutline();
  private final Path cardHole = new Path();
  private final RectF cardRect = new RectF();
  private @Nullable EnteringOverlay overlay;
  private @Nullable ClosingHeader closingHeader;

  public XgramNavMotion (@NonNull ViewGroup rootView, @NonNull ViewGroup contentWrapper, @NonNull HeaderView headerView, @Nullable FloatingButton floatingButton) {
    this.rootView = rootView;
    this.contentWrapper = contentWrapper;
    this.headerView = headerView;
    this.floatingButton = floatingButton;
    this.backdrop = new ColorDrawable(0);
    if (contentWrapper.getBackground() == null) {
      // Transparent (draws nothing) until a transition shows the surface behind the screens.
      contentWrapper.setBackground(backdrop);
    }
  }

  public boolean isActive () {
    return active;
  }

  /**
   * The colour behind the screens during a fade-through that NavigationController runs itself (a tab switch of the
   * floating navigation toolbar): the incoming page's colour, so only the content fades; 0 when it ends. Left alone
   * while a shared axis or a card owns the backdrop.
   */
  public void setFadeBackdrop (int color) {
    if (active) {
      return;
    }
    if (color == 0) {
      backdrop.setColor(0);
    } else {
      backdrop.setColor(Color.alpha(color) == 255 ? color : XgramExpressive.color(XgramExpressive.SURFACE) | 0xff000000);
    }
  }

  /**
   * XGram M3E: hears where the predictive back card is, so a view above the screens (the floating navigation toolbar,
   * com.fahadali.xgram.layout.XgramNavToolbar) cuts it out of itself as the app bar does.
   */
  public interface CardHoleListener {
    /** {@code rectInRoot}: the card in the navigation's root view (reused: copy it), null once the card is gone. */
    void onCardHole (@Nullable RectF rectInRoot, float radius, float alpha);
  }

  private @Nullable CardHoleListener cardHoleListener;
  private final RectF cardRectInRoot = new RectF();

  public void setCardHoleListener (@Nullable CardHoleListener listener) {
    this.cardHoleListener = listener;
  }

  public boolean isCard () {
    return active && (mode == MODE_CARD_SYSTEM || mode == MODE_CARD_FINGER);
  }

  /** The scrim goes over what was put on the previous screen since the gesture began (the navigation toolbar). */
  public void raiseScrim () {
    if (active && overlay != null && leftWrap != null) {
      leftWrap.getOverlay().remove(overlay);
      leftWrap.getOverlay().add(overlay);
    }
  }

  public boolean isReleased () {
    return released;
  }

  public int getMode () {
    return active ? mode : MODE_NONE;
  }

  /** translationX of the closing (right) screen, for onTranslationChanged and overlays that follow it. */
  public float getRightTx () {
    return rightTx;
  }

  public float getLeftTx () {
    return leftTx;
  }

  public void setTouchY (float y) {
    this.touchY = y;
  }

  /**
   * Starts a transition between {@code left} (the previous screen) and {@code right}. Returns false when this mode
   * cannot run here, so Telegram X's own transition runs. Call at the end of prepareFactorAnimation.
   */
  public boolean begin (int mode, @NonNull View left, @NonNull View right, boolean forward, boolean rtl, boolean fromRightEdge, float touchY, int leftBarBottom) {
    if (active) {
      headerMoved = false; // A stale transition: the app bar was just prepared for this one, leave it.
      end(false);
    }
    landed = false;
    final Grow grow = nextGrow;
    nextGrow = null;
    if (mode == MODE_NONE || !XgramExpressive.isEnabled()) {
      return false;
    }
    float w = rootView.getMeasuredWidth(), h = rootView.getMeasuredHeight();
    if (w <= 0f || h <= 0f) {
      return false;
    }
    boolean card = mode == MODE_CARD_SYSTEM || mode == MODE_CARD_FINGER;
    if (card) {
      if (XgramMotion.reduce()) {
        return false;
      }
      if (containsSurfaceView(right) || containsSurfaceView(left)) {
        // A SurfaceView cannot be clipped to the card: slide and fade it with the gesture instead.
        mode = MODE_SHARED_AXIS;
        card = false;
      }
    }
    try {
      this.mode = mode;
      this.forward = forward;
      this.leftWrap = left;
      this.rightWrap = right;
      this.width = w;
      this.height = h;
      this.distance = Screen.dpf(SHARED_AXIS_DP);
      this.edgeGap = Screen.dpf(EDGE_GAP_DP);
      this.e = mode == MODE_CARD_SYSTEM ? (fromRightEdge ? -1 : 1) : (rtl ? -1 : 1);
      this.scrimMax = ThemeManager.instance().isCurrentThemeDark() ? SCRIM_DARK : SCRIM_LIGHT;
      this.touchStartY = this.touchY = touchY;
      this.released = false;
      this.commit = false;
      this.rightTx = this.leftTx = 0f;
      this.headerMoved = false;
      this.headerTranslation0 = headerView.getTranslation();
      save(left, leftSaved);
      save(right, rightSaved);
      int surface = XgramExpressive.color(XgramExpressive.SURFACE) | 0xff000000;
      if (!card) {
        backdrop.setColor(surface);
        this.growing = grow != null && mode == MODE_SHARED_AXIS && !XgramMotion.reduce() && !containsSurfaceView(right);
        if (growing) {
          prepareGrow(left, right, grow);
        }
      } else {
        this.radius = cornerRadius();
        this.closesIntoCard = grow != null;
        if (closesIntoCard) {
          setGrowFrom(grow);
        }
        if (floatingButton != null) {
          floatingButton.xgramCardBegin(); // the closing screen's button, as it is now
        }
        int[] leftPos = positionInRoot(left), rightPos = positionInRoot(right), headerPos = positionInRoot(headerView);
        this.headerX = headerPos[0];
        this.headerY = headerPos[1];

        // The closing screen's app bar (as it is now) goes on the closing card.
        Picture closingBar = snapshotHeader();
        if (closingBar != null) {
          ClosingHeader closingHeader = new ClosingHeader(closingBar, headerPos[0] - rightPos[0], headerPos[1] - rightPos[1]);
          closingHeader.setBounds(-rightPos[0], -rightPos[1], Math.round(w) - rightPos[0], Math.round(h) - rightPos[1]);
          right.getOverlay().add(closingHeader);
          this.closingHeader = closingHeader;
        }

        // The live app bar shows the previous screen right away, untransformed.
        headerView.setTranslation(1f);
        headerMoved = true;
        if (floatingButton != null) {
          // The app bar just gave the button the previous screen's state: kept for the end, the closing one goes on the card.
          floatingButton.xgramCardHold();
        }
        int barColor = headerView.getFilling().getColor();
        // Shows through the fading card under the bar: the bar's own colour, not a darkened surface. Over the hidden
        // root of two panes (clipped to nothing) it stays clear, so the "Select a chat" underlay is revealed by the card
        // instead of popping in when the gesture ends.
        Rect leftClip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2 ? left.getClipBounds() : null;
        boolean leftHidden = leftClip != null && leftClip.isEmpty();
        backdrop.setColor(leftHidden ? 0 : Color.alpha(barColor) == 255 ? barColor : surface);

        // The previous screen waits at rest under the bar (no Telegram X preview offset, no scale).
        transform(left, 1f, 0f, 0f);
        EnteringOverlay overlay = new EnteringOverlay();
        int barBottom = Math.round(headerY) + headerView.getFilling().getBottom();
        int overlayTop = Math.max(0, barBottom) - leftPos[1];
        if (leftBarBottom > overlayTop) {
          overlayTop = leftBarBottom; // an XGram Compose page's own app bar is taller than the header: no dim edge across it
        }
        overlay.setBounds(-leftPos[0], overlayTop, Math.round(w) - leftPos[0], Math.round(h) - leftPos[1]);
        left.getOverlay().add(overlay);
        this.overlay = overlay;

        // The closing app bar snapshot sits above the closing screen's own bounds: no clip, no hardware layer.
        clipChildrenWas = contentWrapper.getClipChildren();
        contentWrapper.setClipChildren(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2 && left.getClipBounds() == null) {
          // Only the closing screen draws outside its bounds. The previous one stays cut at its top edge as at rest, so
          // list rows scrolled under the bar never show through the card. When the fading card's offscreen layer (the
          // size of the screen) cuts off the bar snapshot on commit, the bar area shows the backdrop, which is the bar's
          // own colour, while the live bar fades in (size-independent bounds: the Fold may unfold).
          final int far = 1 << 20;
          leftTopClip = new Rect(-far, 0, far, far);
          left.setClipBounds(leftTopClip);
        }
        dropHardwareLayer(right);
        right.post(() -> {
          if (this.active && this.rightWrap == right) {
            dropHardwareLayer(right);
            dropHardwareLayer(left);
          }
        });

        prepareCard(right, rightOutline, radius);
      }
      this.active = true;
      if (card) {
        apply(0f);
      } else {
        apply(forward ? 1f : 0f);
      }
      return true;
    } catch (Throwable t) {
      Log.w(t);
      this.active = true;
      end(false);
      return false;
    }
  }

  /**
   * Starts the pull to the next channel on a forward fade push: {@code left} is the chat it was pulled from, {@code right}
   * the next one. Both screens stay at full alpha; each one lifts and fades its own parts ({@link PullScreen}). Returns
   * false when it cannot run here, so Telegram X's fade runs. Call at the end of prepareFactorAnimation.
   */
  public boolean beginPullNext (@NonNull View left, @NonNull View right, @Nullable PullScreen leftScreen, @Nullable PullScreen rightScreen) {
    if (active) {
      headerMoved = false; // A stale transition: the app bar was just prepared for this one, leave it.
      end(false);
    }
    if (!XgramExpressive.isEnabled() || leftScreen == null || rightScreen == null) {
      return false;
    }
    float w = rootView.getMeasuredWidth(), h = rootView.getMeasuredHeight();
    if (w <= 0f || h <= 0f) {
      return false;
    }
    try {
      this.mode = MODE_PULL_NEXT;
      this.forward = true;
      this.leftWrap = left;
      this.rightWrap = right;
      this.width = w;
      this.height = h;
      this.released = false;
      this.commit = false;
      this.rightTx = this.leftTx = 0f;
      this.headerMoved = false;
      this.headerTranslation0 = headerView.getTranslation();
      // The fade push prepared the new screen at 0, and the last setFactor(0) changes nothing (same factor): saved at 0,
      // end() would leave the next chat invisible. Both are saved at full alpha.
      left.setAlpha(1f);
      right.setAlpha(1f);
      save(left, leftSaved);
      save(right, rightSaved);
      backdrop.setColor(0); // the old chat covers the whole window until it is removed
      // The lists change every frame: a layer would be redrawn every frame anyway
      dropHardwareLayer(left);
      dropHardwareLayer(right);
      this.pullTravel = XgramMotion.reduce() ? 0f : h / 3f; // Reduce motion: a crossfade in place
      this.pullLeft = leftScreen;
      this.pullRight = rightScreen;
      leftScreen.xgramPullBegin(false);
      rightScreen.xgramPullBegin(true);
      this.active = true;
      apply(1f); // frame 0: the old chat as it is, nothing of the next one
      return true;
    } catch (Throwable t) {
      Log.w(t);
      this.active = true;
      end(false);
      right.setAlpha(0f); // Telegram X's fade runs instead, from its own start
      return false;
    }
  }

  /** Raw (unclamped) navigation factor: 0 = right screen in place, 1 = right screen gone. */
  public void apply (float factor) {
    if (!active) {
      return;
    }
    switch (mode) {
      case MODE_SHARED_AXIS:
        applySharedAxis(forward ? 1f - factor : factor);
        break;
      case MODE_PULL_NEXT:
        applyPullNext(XgramMotion.clamp01(1f - factor)); // a forward push only: 1 - factor is the move's time
        break;
      case MODE_CARD_SYSTEM:
        applySystemGesture(XgramMotion.clamp01(factor), touchY - touchStartY);
        break;
      case MODE_CARD_FINGER:
        applyFinger(factor);
        break;
    }
  }

  /** The finger is lifted (or the system committed / cancelled) at factor {@code p0}; {@link #applyRelease} follows. */
  public void release (boolean commit, float p0) {
    if (!active) {
      return;
    }
    this.released = true;
    this.commit = commit;
    this.p0 = XgramMotion.clamp01(p0);
    if (rightWrap != null) {
      closingScale0 = rightWrap.getScaleX();
      closingX0 = rightWrap.getTranslationX();
      closingY0 = rightWrap.getTranslationY();
      final float left = width / 2f * (1f - closingScale0) + closingX0, top = height / 2f * (1f - closingScale0) + closingY0;
      closeFrom.set(left, top, left + width * closingScale0, top + height * closingScale0);
      closeCorner = radius * closingScale0;
    }
    scrim0 = overlay != null ? overlay.scrim : 0f;
  }

  /** c: 0..1 (spring, may overshoot) of the release animation. */
  public void applyRelease (float c) {
    if (!active || !released) {
      return;
    }
    if (commit && closesIntoCard && isCard()) {
      applyIntoCard(c);
      return;
    }
    float f = commit ? p0 + (1f - p0) * c : p0 * (1f - c);
    switch (mode) {
      case MODE_SHARED_AXIS:
        applySharedAxis(forward ? 1f - f : f);
        break;
      case MODE_CARD_FINGER:
        applyFinger(f);
        break;
      case MODE_CARD_SYSTEM:
        if (commit) {
          applySystemCommit(c);
        } else {
          applySystemGesture(XgramMotion.clamp01(f), (touchY - touchStartY) * XgramMotion.clamp01(1f - c));
        }
        break;
    }
  }

  // Geometry

  private void setGrowFrom (Grow grow) {
    final int[] location = new int[2];
    rootView.getLocationInWindow(location);
    growFrom.set(grow.rect);
    growFrom.offset(-location[0], -location[1]);
    growCorner = grow.corner;
  }

  private void prepareGrow (View left, View page, Grow grow) {
    setGrowFrom(grow);
    radius = cornerRadius();
    growOpenedClip = false;
    if (!growHasOwnBar) {
      // Its title and buttons are in the shared app bar: as they are once it is there, they go along on the page
      if (forward) {
        headerView.setTranslation(0f);
      }
      final Picture bar = snapshotHeader();
      if (bar != null) {
        // Where the bar is, whenever it is drawn: on the way in the page isn't laid out yet, and moves below the bar then
        final int[] at = positionInRoot(headerView);
        final ClosingHeader drawn = new ClosingHeader(bar, 0f, 0f) {
          @Override
          public void draw (@NonNull Canvas c) {
            final int[] pos = positionInRoot(page);
            final int save = c.save();
            c.translate(at[0] - pos[0], at[1] - pos[1]);
            super.draw(c);
            c.restoreToCount(save);
          }
        };
        drawn.setBounds(-Math.round(width), -Math.round(height), Math.round(width) * 2, Math.round(height) * 2);
        page.getOverlay().add(drawn);
        closingHeader = drawn;
        // It lies above the page's own bounds: no clip and no layer for the page, as for the card of a back gesture; the
        // screen behind stays cut at its top edge
        growOpenedClip = true;
        clipChildrenWas = contentWrapper.getClipChildren();
        contentWrapper.setClipChildren(false);
        if (left.getClipBounds() == null) {
          final int far = 1 << 20;
          leftTopClip = new Rect(-far, 0, far, far);
          left.setClipBounds(leftTopClip);
        }
        dropHardwareLayer(page);
        page.post(() -> {
          if (this.active && this.rightWrap == page) {
            dropHardwareLayer(page);
          }
        });
      }
    }
    final int[] headerPos = positionInRoot(headerView);
    headerX = headerPos[0];
    headerY = headerPos[1];
    headerView.setTranslation(1f); // the previous screen's bar from the first frame on
    page.setOutlineProvider(rightOutline);
    page.setClipToOutline(true);
  }

  /** {@code q}: 0 in the card, 1 the whole page. As wide as the card has become, cut off where the card ends. */
  private void applyGrow (float q) {
    q = XgramMotion.clamp01(q);
    if (!forward && q <= .08f) {
      land();
    }
    if (rightWrap != null) {
      final float w = growFrom.width() + (width - growFrom.width()) * q, h = growFrom.height() + (height - growFrom.height()) * q;
      final float scale = w / width, x = growFrom.left * (1f - q), y = growFrom.top * (1f - q);
      final int[] pos = positionInRoot(rightWrap);
      rightWrap.setPivotX(-pos[0]); // the root's corner: the page is scaled and moved in the root's coordinates
      rightWrap.setPivotY(-pos[1]);
      transform(rightWrap, scale, x, y);
      rightOutline.rect.set(-pos[0], -pos[1], Math.round(width) - pos[0], Math.round(h / scale) - pos[1]);
      rightOutline.radius = (growCorner + (radius - growCorner) * q) / scale;
      rightWrap.invalidateOutline();
      final float alpha = growAlpha(q);
      rightWrap.setAlpha(alpha);
      cutBar(x, y, w, h, growCorner + (radius - growCorner) * q, alpha);
    }
    if (leftWrap != null) {
      leftWrap.setTranslationX(0f);
      leftWrap.setAlpha(1f);
    }
    rightTx = leftTx = 0f;
  }

  private boolean landed;

  /** The page is back in its card: a tick, as the one the card gave when it was opened. Just before the spring's last bit, which isn't seen. */
  private void land () {
    if (!landed) {
      landed = true;
      com.fahadali.xgram.XgramHaptics.tick(contentWrapper);
    }
  }

  private static float growAlpha (float q) {
    final float t = XgramMotion.clamp01(q / GROW_FADE);
    return t * t * (3f - 2f * t);
  }

  /** The app bar has a hole where the page is (in the root), as deep as the page shows. */
  private void cutBar (float x, float y, float w, float h, float corner, float alpha) {
    cardRect.set(x - headerX, y - headerY, x - headerX + w, y - headerY + h);
    cardHole.rewind();
    cardHole.addRoundRect(cardRect, corner, corner, Path.Direction.CW);
    headerView.xgramSetCardHole(cardHole, alpha);
  }

  /** A back gesture let go: its card goes on into the card the page came from. {@code c}: 0..1. */
  private void applyIntoCard (float c) {
    c = XgramMotion.clamp01(c);
    if (c >= .92f) {
      land();
    }
    if (rightWrap == null) {
      return;
    }
    final float left = closeFrom.left + (growFrom.left - closeFrom.left) * c, top = closeFrom.top + (growFrom.top - closeFrom.top) * c;
    final float w = closeFrom.width() + (growFrom.width() - closeFrom.width()) * c, h = closeFrom.height() + (growFrom.height() - closeFrom.height()) * c;
    final float scale = w / width, alpha = growAlpha(1f - c), corner = closeCorner + (growCorner - closeCorner) * c;
    final float x = left - width / 2f * (1f - scale), y = top - height / 2f * (1f - scale); // its pivot is the screen's centre
    transform(rightWrap, scale, x, y);
    final int[] pos = positionInRoot(rightWrap);
    rightOutline.rect.set(-pos[0], -pos[1], Math.round(width) - pos[0], Math.round(h / scale) - pos[1]);
    rightOutline.radius = corner / scale;
    rightWrap.invalidateOutline();
    rightWrap.setAlpha(rightSaved.alpha * alpha);
    cutBar(left, top, w, h, corner, alpha);
    if (cardHoleListener != null) {
      cardRectInRoot.set(left, top, left + w, top + h);
      cardHoleListener.onCardHole(cardRectInRoot, corner, alpha);
    }
    if (floatingButton != null) {
      floatingButton.xgramCardTransform(width / 2f, height / 2f, scale, x, y, alpha);
    }
    setEntering(scrim0 * (1f - c));
    rightTx = x;
  }

  private void applySharedAxis (float p) {
    if (growing) {
      applyGrow(forward ? p : 1f - p);
      return;
    }
    View in = forward ? rightWrap : leftWrap;
    View out = forward ? leftWrap : rightWrap;
    float inX = inOffset(p, forward, e, distance), outX = outOffset(p, forward, e, distance);
    if (in != null) {
      in.setTranslationX(inX);
      in.setAlpha(screenInAlpha(p));
    }
    if (out != null) {
      out.setTranslationX(outX);
      out.setAlpha(1f - screenInAlpha(p));
    }
    rightTx = forward ? inX : outX;
    leftTx = forward ? outX : inX;
  }

  /** t: 0..1 linear time. The old messages lift and fade, the next ones rise from lower; the wallpaper is the old one's. */
  private void applyPullNext (float t) {
    float pos = pullPos(t);
    if (pullLeft == null || pullRight == null || leftWrap == null || rightWrap == null) {
      return;
    }
    // One edge for both chats' bars, moving with the messages from where the old chat's end to where the next chat's do
    // (a pinned bar or a reply bar only one of them has recedes). Both screens are children of the same parent: the
    // lines are carried in its coordinates. The next chat is not laid out yet on the first frame: the old lines hold.
    final float leftY = leftWrap.getTop() + leftWrap.getTranslationY(), rightY = rightWrap.getTop() + rightWrap.getTranslationY();
    final float oldTop = leftY + pullLeft.xgramPullCoverTop(), oldBottom = leftY + pullLeft.xgramPullCoverBottom();
    float newTop = oldTop, newBottom = oldBottom;
    if (rightWrap.getHeight() > 0) {
      newTop = rightY + pullRight.xgramPullCoverTop();
      newBottom = rightY + pullRight.xgramPullCoverBottom();
    }
    final float edgeTop = oldTop + (newTop - oldTop) * pos, edgeBottom = oldBottom + (newBottom - oldBottom) * pos;
    pullLeft.xgramPullFrame(pullTravel * pos, pullOutAlpha(t), pullChromeOut(t), 1f, edgeTop - leftY, edgeBottom - leftY);
    pullRight.xgramPullFrame(-pullTravel * (1f - pos), pullInAlpha(t), pullChromeIn(t), 0f, edgeTop - rightY, edgeBottom - rightY);
  }

  private void applySystemGesture (float p, float dy) {
    float back = BACK.getInterpolation(p);
    float closingScale = 1f - (1f - MIN_SCALE) * back;
    float closingX = e * back * Math.max(0f, .05f * width - edgeGap);
    float maxY = Math.max(0f, (1f - closingScale) * height / 2f - edgeGap);
    float closingY = Math.signum(dy) * maxY * DECELERATE.getInterpolation(Math.min(1f, Math.abs(dy) / (height / 2f)));
    setClosing(closingScale, closingX, closingY, 1f);
    setEntering(scrimMax);
  }

  /**
   * On out of the screen, as a swipe's card. It used to fade out over 96dp of travel: after a quick gesture, which has
   * hardly moved the card, that was a cut, with the screen below half showing through for a frame or two.
   */
  private void applySystemCommit (float c) {
    float cc = XgramMotion.clamp01(c);
    setClosing(closingScale0, closingX0 + (e * width - closingX0) * c, closingY0, 1f);
    setEntering(scrim0 * (1f - cc));
  }

  private void applyFinger (float f) {
    float fc = XgramMotion.clamp01(f);
    // With the finger: BACK is for the system's gesture, whose progress is slow to start. On a finger's travel it had the
    // page at 96% before the finger was 3% of the way: it jumped away from under it.
    float closingScale = 1f - (1f - MIN_SCALE) * DECELERATE.getInterpolation(XgramMotion.clamp01(f / SHRINK_TRAVEL));
    float closingX = e * Math.max(f, -.02f) * width;
    setClosing(closingScale, closingX, 0f, 1f);
    setEntering(scrimMax * (1f - fc));
  }

  private void setClosing (float scale, float x, float y, float alpha) {
    if (rightWrap != null) {
      transform(rightWrap, scale, x, y);
      rightWrap.setAlpha(rightSaved.alpha * alpha);
    }
    // The live app bar (the previous screen's) is cut out where the card is and shows through it as it fades.
    float left = width / 2f * (1f - scale) + x - headerX, top = height / 2f * (1f - scale) + y - headerY;
    cardRect.set(left, top, left + width * scale, top + height * scale);
    float r = radius * scale;
    cardHole.rewind();
    cardHole.addRoundRect(cardRect, r, r, Path.Direction.CW);
    headerView.xgramSetCardHole(cardHole, alpha);
    if (cardHoleListener != null) {
      cardRectInRoot.set(cardRect);
      cardRectInRoot.offset(headerX, headerY); // in the root, not the app bar
      cardHoleListener.onCardHole(cardRectInRoot, r, alpha);
    }
    if (floatingButton != null) {
      // On the card: same pivot (the screen centre, see prepareCard), scale, offset and alpha.
      floatingButton.xgramCardTransform(width / 2f, height / 2f, scale, x, y, alpha);
    }
    rightTx = x;
  }

  private void setEntering (float scrim) {
    if (overlay != null) {
      overlay.setScrim(scrim);
    }
    leftTx = 0f;
  }

  private static void transform (View v, float scale, float x, float y) {
    v.setScaleX(scale);
    v.setScaleY(scale);
    v.setTranslationX(x);
    v.setTranslationY(y);
  }

  // Setup and cleanup

  private int[] positionInRoot (View v) {
    int x = 0, y = 0;
    View cur = v;
    while (cur != null && cur != rootView) {
      x += cur.getLeft();
      y += cur.getTop();
      ViewParent parent = cur.getParent();
      cur = parent instanceof View ? (View) parent : null;
    }
    return new int[] {x, y};
  }

  /** Card pivot at the screen centre and an outline of the whole screen, so every part transforms as one card. */
  private void prepareCard (View v, CardOutline outline, float cornerRadius) {
    int[] pos = positionInRoot(v);
    v.setPivotX(width / 2f - pos[0]);
    v.setPivotY(height / 2f - pos[1]);
    outline.rect.set(-pos[0], -pos[1], Math.round(width) - pos[0], Math.round(height) - pos[1]);
    outline.radius = cornerRadius;
    v.setOutlineProvider(outline);
    v.setClipToOutline(true);
    v.invalidateOutline();
  }

  private static void dropHardwareLayer (View v) {
    if (v.getLayerType() == View.LAYER_TYPE_HARDWARE) {
      v.setLayerType(View.LAYER_TYPE_NONE, null);
    }
  }

  /** The app bar as it is drawn now. */
  @Nullable
  private Picture snapshotHeader () {
    int w = headerView.getWidth(), h = headerView.getHeight();
    if (w <= 0 || h <= 0) {
      return null;
    }
    try {
      Picture picture = new Picture();
      Canvas c = picture.beginRecording(w, h);
      headerView.draw(c);
      picture.endRecording();
      return picture;
    } catch (Throwable t) {
      Log.w(t);
      return null;
    }
  }

  private float cornerRadius () {
    float fallback = Screen.dpf(XgramExpressive.CORNER_XL);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      try {
        WindowInsets insets = rootView.getRootWindowInsets();
        View window = rootView.getRootView();
        int[] location = new int[2];
        rootView.getLocationInWindow(location);
        if (insets != null && window != null && location[0] == 0 && rootView.getWidth() >= window.getWidth()) {
          RoundedCorner corner = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT);
          if (corner != null && corner.getRadius() > 0) {
            return corner.getRadius();
          }
        }
      } catch (Throwable ignored) { }
    }
    return fallback;
  }

  private static boolean containsSurfaceView (View v) {
    if (v instanceof SurfaceView) {
      return v.getVisibility() == View.VISIBLE;
    }
    if (v instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) v;
      for (int i = 0; i < group.getChildCount(); i++) {
        if (containsSurfaceView(group.getChildAt(i))) {
          return true;
        }
      }
    }
    return false;
  }

  private static void save (View v, Saved s) {
    s.alpha = v.getAlpha();
    s.scaleX = v.getScaleX();
    s.scaleY = v.getScaleY();
    s.translationX = v.getTranslationX();
    s.translationY = v.getTranslationY();
    s.pivotSet = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && v.isPivotSet();
    s.pivotX = v.getPivotX();
    s.pivotY = v.getPivotY();
    s.outlineProvider = v.getOutlineProvider();
    s.clipToOutline = v.getClipToOutline();
  }

  private static void restore (View v, Saved s, boolean card) {
    v.setAlpha(s.alpha);
    v.setScaleX(s.scaleX);
    v.setScaleY(s.scaleY);
    v.setTranslationX(0f);
    v.setTranslationY(0f);
    if (card) {
      if (s.pivotSet) {
        v.setPivotX(s.pivotX);
        v.setPivotY(s.pivotY);
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        v.resetPivot();
      }
      v.setOutlineProvider(s.outlineProvider);
      v.setClipToOutline(s.clipToOutline);
      v.invalidateOutline();
    }
  }

  private static void endPull (@Nullable PullScreen screen) {
    if (screen != null) {
      try {
        screen.xgramPullEnd();
      } catch (Throwable t) {
        Log.w(t);
      }
    }
  }

  /** Same as {@code end(false)}. */
  public void end () {
    end(false);
  }

  /**
   * Puts every view back (screens at rest, translation 0). Safe to call on every finish path.
   * {@code navigated}: the previous screen became current, so the app bar keeps showing it; otherwise the app bar goes
   * back to the closing screen (the card is back at full size over it, so this does not show).
   */
  public void end (boolean navigated) {
    if (!active) {
      return;
    }
    active = false;
    boolean card = mode == MODE_CARD_SYSTEM || mode == MODE_CARD_FINGER;
    if (mode == MODE_PULL_NEXT) {
      // The chat screens put their own parts back (lift, alphas, the held scroll button) before the screens are restored
      endPull(pullLeft);
      endPull(pullRight);
    }
    pullLeft = pullRight = null;
    try {
      if (growing) {
        headerView.xgramSetCardHole(null, 0f);
        if (growOpenedClip) {
          if (leftTopClip != null && leftWrap != null && leftTopClip.equals(leftWrap.getClipBounds())) {
            leftWrap.setClipBounds(null);
          }
          if (contentWrapper.getClipChildren() != clipChildrenWas) {
            contentWrapper.setClipChildren(clipChildrenWas);
          }
        }
      }
      if (card) {
        if (leftTopClip != null && leftWrap != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2 && leftTopClip.equals(leftWrap.getClipBounds())) {
          leftWrap.setClipBounds(null); // left alone when two panes clipped it meanwhile
        }
        headerView.xgramSetCardHole(null, 0f);
        if (cardHoleListener != null) {
          cardHoleListener.onCardHole(null, 0f, 0f);
        }
        if (headerMoved && !navigated) {
          headerView.setTranslation(headerTranslation0);
        }
      }
      if (leftWrap != null) {
        if (overlay != null) {
          leftWrap.getOverlay().remove(overlay);
        }
        restore(leftWrap, leftSaved, false);
      }
      if (rightWrap != null) {
        if (closingHeader != null) {
          rightWrap.getOverlay().remove(closingHeader);
        }
        restore(rightWrap, rightSaved, card || growing);
      }
      if (card) {
        if (floatingButton != null) {
          // Navigated: the previous screen's state from the app bar (hidden when it has no button); otherwise as before.
          floatingButton.xgramCardEnd(navigated);
        }
        if (contentWrapper.getClipChildren() != clipChildrenWas) {
          contentWrapper.setClipChildren(clipChildrenWas);
        }
      }
    } catch (Throwable t) {
      Log.w(t);
    }
    backdrop.setColor(0);
    overlay = null;
    closingHeader = null;
    leftTopClip = null;
    headerMoved = false;
    leftWrap = rightWrap = null;
    growing = closesIntoCard = growOpenedClip = false;
    released = false;
    commit = false;
    mode = MODE_NONE;
    rightTx = leftTx = 0f;
  }
}
