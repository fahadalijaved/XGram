/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 23/04/2015 at 17:36
 */
package org.thunderdog.challegram.navigation;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AnimationUtils;

import androidx.activity.BackEventCompat;
import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.appearance.XgramNavMotion;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.support.SimpleShapeDrawable;
import org.thunderdog.challegram.theme.ColorState;
import org.thunderdog.challegram.theme.ThemeChangeListener;
import org.thunderdog.challegram.theme.ThemeListenerList;
import org.thunderdog.challegram.theme.ThemeManager;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.unsorted.Size;
import org.thunderdog.challegram.widget.ShadowView;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.annotation.MadeByLLM;
import me.vkryl.core.MathUtils;
import me.vkryl.core.lambda.Future;

public class NavigationController implements Future<View>, ThemeChangeListener, Lang.Listener, SystemBackEventListener {
  static final boolean DROP_SHADOW_ENABLED = true;
  static final boolean USE_PREVIEW_FADE = true;
  static final boolean USE_LAYOUT_LIMITS = false;

  static final int SLOW_HARD_TRANSITION_DURATION = 500;
  static final int HARD_TRANSITION_DURATION = 400; // 400; //400

  static final int MINIMUM_DROP_DURATION = 60; //60
  static final int MAXIMUM_DROP_DURATION = 200; //200

  static final int MINIMUM_VERTICAL_DROP_DURATION = 160;
  static final int MAXIMUM_VERTICAL_DROP_DURATION = 300;

  static final float PREVIEW_FADED_FACTOR       = .92f;
  static final float PREVIEW_FADE_CHANGE_FACTOR = .08f;

  static final boolean USE_PREVIEW_TRANSLATION = true;

  private NavigationProcessor processor;

  private RootLayout rootView;
  private NavigationLayout contentWrapper;
  private HeaderView headerView;
  private ShadowView shadowView, shadowTop;
  private View fadeView;
  private FloatingButton floatingButton;

  private boolean isAnimating;

  private ArrayList<ViewController<?>> childWrappers;
  private final Context context;

  public NavigationController (Context context) {
    this.context = context;
    processor = new NavigationProcessor(this);
  }

  public Context getContext () {
    return context;
  }

 /* @Override
  public void onActivityPause () {
    if (childWrappers != null) {
      for (ViewController c : childWrappers) {
        c.onActivityPause();
      }
    }
  }

  @Override
  public void onActivityResume () {
    if (childWrappers != null) {
      for (ViewController c : childWrappers) {
        c.onActivityResume();
      }
    }
  }

  @Override
  public void onActivityDestroy () {
    if (childWrappers != null) {
      for (ViewController c : childWrappers) {
        c.onActivityDestroy();
      }
    }
  }

  @Override
  public void onActivityPermissionResult (int code, boolean granted) {
    if (childWrappers != null) {
      for (ViewController c : childWrappers) {
        c.onActivityPermissionResult(code, granted);
      }
    }
  }*/

  public void onFocus () {
    ViewController<?> c = getStack().getCurrent();
    if (c != null) {
      c.onFocus();
    }
  }

  public void onBlur () {
    ViewController<?> c = getStack().getCurrent();
    if (c != null) {
      c.onBlur();
    }
  }

  public void onPrepareToShow () {
    ViewController<?> c = getStack().getCurrent();
    if (c != null) {
      c.onPrepareToShow();
    }
  }

  public NavigationStack getStack () {
    return processor.getStack();
  }

  public int getStackSize () {
    return processor.getStackSize();
  }

  public @Nullable ViewController<?> getCurrentStackItem () {
    return getStack().getCurrent();
  }

  public @Nullable ViewController<?> getPreviousStackItem () {
    return getStack().getPrevious();
  }

  public boolean isAnimating () {
    return isAnimating;
  }

  public boolean isAnimatingWithEffect () {
    return isAnimating && translationMode != TRANSLATION_NONE;
  }

  public boolean isAnimatingBackward () {
    return isAnimating && !translatingForward && lastTranslation != 0f && lastTranslation != 1f && animatorRunning;
  }

  public boolean isEmpty () {
    return processor.getStack().size() == 0;
  }

  public HeaderView getHeaderView () {
    return headerView;
  }

  /**
   * XGram: measures and lays out a controller's view as the content wrapper will, before it is added and slides in.
   * Its rows (views, text layouts) are then built before the animation starts instead of during its first frames.
   */
  public boolean xgramPrelayout (@NonNull ViewController<?> controller) {
    View view = controller.getValue();
    ViewGroup.LayoutParams params = view.getLayoutParams();
    if (contentWrapper == null || view.getParent() != null || params == null || params.width != ViewGroup.LayoutParams.MATCH_PARENT || params.height != ViewGroup.LayoutParams.MATCH_PARENT) {
      return false;
    }
    int left = contentWrapper.getPaddingLeft(), top = contentWrapper.getPaddingTop();
    int width = contentWrapper.getMeasuredWidth() - left - contentWrapper.getPaddingRight();
    int height = contentWrapper.getMeasuredHeight() - top - contentWrapper.getPaddingBottom();
    if (params instanceof ViewGroup.MarginLayoutParams) {
      ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
      left += margins.leftMargin;
      top += margins.topMargin;
      width -= margins.leftMargin + margins.rightMargin;
      height -= margins.topMargin + margins.bottomMargin;
    }
    if (width <= 0 || height <= 0) {
      return false;
    }
    // XGram, frame drops: the inset attach would give it (a list's bottom padding, or the view's padding), so the
    // first frame does not lay it out again; attach then finds the same values and changes nothing
    applyBottomInset(controller);
    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
    view.layout(left, top, left + width, top + height);
    return true;
  }

  public void setShadowsVisibility (int visibility) {
    shadowTop.setVisibility(visibility);
    shadowView.setVisibility(visibility);
  }

  public FloatingButton getFloatingButton () {
    return floatingButton;
  }

  public void showFadeView () {
    if (fadeView.getParent() != null) {
      contentWrapper.removeView(fadeView);
    }
    fadeView.setVisibility(View.VISIBLE);
    contentWrapper.addView(fadeView, 1);
  }

  public void removeFadeView () {
    if (USE_PREVIEW_FADE) {
      fadeView.setVisibility(View.GONE);
      contentWrapper.removeView(fadeView);
    }
  }

  protected final void clearChildWrappers () {
    if (childWrappers != null) {
      childWrappers.clear();
      childWrappers = null;
    }
  }

  public void addChildWrapper (ViewController<?> controller) {
    if (childWrappers == null) {
      childWrappers = new ArrayList<>();
    }
    childWrappers.add(controller);

    controller.applyPlayerOffset(currentPlayerFactor, currentPlayerOffset);
    if (controller.usePopupMode()) {
      if (controller.preventRootInteractions()) {
        rootView.addView(controller.getValue(), 0);
      } else {
        rootView.addView(controller.getValue(), rootView.getChildCount() - 2);
      }
    } else {
      contentWrapper.addView(controller.getValue());
    }
    controller.attachNavigationController(this);
    syncKeyboardState(controller); // @MadeByLLM("opus-5.5")
    controller.onPrepareToShow();
    controller.onAttachStateChanged(this, true);
    checkDisallowScreenshots();
  }

  public void addChildWrapper (ViewController<?> controller, int index) {
    if (childWrappers == null) {
      childWrappers = new ArrayList<>();
    }
    childWrappers.add(index, controller);

    if (controller.usePopupMode()) {
      rootView.addView(controller.getValue(), 0);
    } else {
      contentWrapper.addView(controller.getValue(), index);
    }
    controller.attachNavigationController(this);
    syncKeyboardState(controller); // @MadeByLLM("opus-5.5")
    controller.onPrepareToShow();
    controller.onAttachStateChanged(this, true);
    checkDisallowScreenshots();
  }

  @MadeByLLM(value = "opus-5.5", ref = "stale-keyboard-state-fix")
  private void syncKeyboardState (ViewController<?> controller) {
    if (controller.getKeyboardState() && !UI.getContext(context).isKeyboardVisible()) {
      controller.onKeyboardStateChanged(false);
    }
  }

  public void removeChildWrapper (ViewController<?> controller) {
    if (controller == null)
      throw new NullPointerException();

    if (childWrappers != null) {
      childWrappers.remove(controller);
    }

    if (controller.usePopupMode()) {
      rootView.removeView(controller.getValue());
    } else {
      contentWrapper.removeView(controller.getValue());
    }
    controller.onCleanAfterHide();
    // XGram: a screen still in the stack is only covered (by the screen above, or a toolbar tab screen) and comes back as it was:
    // it keeps its bottom inset, so re-attaching it at the start of a swipe back does not lay its list out again
    // (attach applies the current inset, so a change made meanwhile still lands once; a popped screen goes back to 0)
    controller.xgramKeepInsetOnDetach = getStack().indexOf(controller) != -1;
    controller.detachNavigationController();
    controller.onAttachStateChanged(this, false);
    checkDisallowScreenshots();
  }

  public void removeChildren () {
    if (childWrappers != null) {
      for (int i = childWrappers.size() - 1; i >= 0; i--) {
        removeChildWrapper(childWrappers.get(i));
      }
    }

    contentWrapper.removeAllViews();
    checkDisallowScreenshots();
  }

  public void onKeyboardStateChanged (boolean visible) {
    if (childWrappers != null) {
      for (ViewController<?> c : childWrappers) {
        c.onKeyboardStateChanged(visible);
      }
    }
  }

  private void checkDisallowScreenshots () {
    UI.getContext(context).checkDisallowScreenshots();
  }

  public int getId () {
    return R.id.controller_navigation;
  }

  private View wrap;
  private boolean isAttachedToWindow;

  @Override
  public View getValue () {
    if (wrap == null) {
      wrap = onCreateView(context);
      wrap.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow (View v) {
          isAttachedToWindow = true;
        }

        @Override
        public void onViewDetachedFromWindow (View v) {
          isAttachedToWindow = false;
          // TODO force end animations?
        }
      });
      wrap.setTag(this);
      ThemeManager.instance().addThemeListener(this);
    }
    return wrap;
  }

  public boolean shouldDisallowScreenshots () {
    if (childWrappers != null) {
      for (ViewController<?> controller : childWrappers) {
        if (controller.shouldDisallowScreenshots()) {
          return true;
        }
      }
    }
    return false;
  }

  protected View onCreateView (Context context) {
    rootView = new RootLayout(context);
    rootView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    rootView.setId(R.id.nav_root);

    if (DROP_SHADOW_ENABLED) {
      FrameLayoutFix.LayoutParams params;

      params = FrameLayoutFix.newParams(Size.getNavigationShadowSize(), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.LEFT);
      params.setMargins(0, HeaderView.getSize(true), 0, 0);

      shadowView = new ShadowView(context);
      shadowView.setLayoutParams(params);
      checkShadowDirection();
      if (needRtl()) {
        shadowView.setSimpleRightShadow(false);
      } else {
        shadowView.setSimpleLeftShadow(false);
      }
      shadowView.setVisibility(View.GONE);

      params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Size.getNavigationShadowvertSize(), Gravity.TOP);

      shadowTop = new ShadowView(context);
      shadowTop.setSimpleTopShadow(true);
      shadowTop.setVisibility(View.GONE);
      shadowTop.setLayoutParams(params);
    }

    if (USE_PREVIEW_FADE) {
      // XGram, frame drops: one opaque black rect, so its alpha goes on the paint (same pixels) and HWUI never builds
      // a full-window layer for it (no explicit layer either, see setLayerType)
      fadeView = new View(context) {
        @Override
        public boolean hasOverlappingRendering () {
          return false;
        }
      };
      fadeView.setBackgroundColor(0xff000000);
      fadeView.setVisibility(View.GONE);
      fadeView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    contentWrapper = new NavigationLayout(context);
    contentWrapper.setController(this);
    contentWrapper.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    contentWrapper.setId(R.id.nav_wrapper);
    contentWrapper.setClipToPadding(false); // XGram: Compose pages reach up under the header (XgramComposeRoot)

    headerView = new HeaderView(context);
    headerView.initWithController(this);
    headerView.setId(R.id.nav_header);

    rootView.addView(contentWrapper);

    if (DROP_SHADOW_ENABLED) {
      rootView.addView(shadowView);
      rootView.addView(shadowTop);
    }

    rootView.addView(headerView);

    floatingButton = new FloatingButton(context);
    floatingButton.setOnClickListener(v -> {
      ViewController<?> c = processor.getStack().getCurrent();
      if (c != null) {
        c.onFloatingButtonPressed();
      }
    });
    rootView.addView(floatingButton);

    if (XgramExpressive.isEnabled()) {
      xgramNav = new XgramNavMotion(rootView, contentWrapper, headerView, floatingButton);
    }

    Lang.addLanguageListener(this);

    return rootView;
  }

  // XGram: Expressive design screen transitions (shared axis, predictive back card), see XgramNavMotion.

  private @Nullable XgramNavMotion xgramNav;
  private int xgramRequestedMode = XgramNavMotion.MODE_NONE;
  private float xgramTouchY;

  // XGram, frame drops: the horizontal slide's layers. A push or a Back (animateNavigate) sets the layer of the screen
  // that comes in at once (Expressive: both, as today) and starts the motion after the still frame that lays that
  // screen out and builds its layer; a finger or system swipe with Expressive off draws both screens directly
  // (no full-window layer allocated and filled in its first frames).

  /** XGram, frame drops: false brings back Telegram X's posted layers on both screens (A/B in traces). */
  static final boolean XGRAM_SLIDE_LAYERS_V2 = true;
  private boolean xgramProgrammatic, xgramGateStart;
  private final ArrayList<View> xgramPrebuild = new ArrayList<>();

  /** XGram, frame drops: sets {@code c}'s hardware layer now (not posted), to be built before the motion starts. */
  private void xgramLayerNow (@Nullable ViewController<?> c) {
    if (c == null || !c.allowLayerTypeChanges()) {
      return;
    }
    com.fahadali.xgram.layout.XgramTwoPane twoPane = ((BaseActivity) context).xgramTwoPane();
    if (twoPane != null && twoPane.isHiddenRoot(c)) {
      return; // clipped to nothing: its layer would be built for nothing
    }
    View v = c.getValue();
    v.setLayerType(View.LAYER_TYPE_HARDWARE, Views.getLayerPaint());
    xgramPrebuild.add(v);
  }

  /** XGram, frame drops: the frame that lays out the screen coming in, and builds its layer, stays still; the motion starts after it. */
  private void xgramStartAfterLayers (View entering, List<View> layered, ValueAnimator animator) {
    final boolean[] started = new boolean[1];
    final ViewTreeObserver.OnPreDrawListener[] listener = new ViewTreeObserver.OnPreDrawListener[1];
    final Runnable start = () -> {
      if (started[0]) {
        return;
      }
      started[0] = true;
      ViewTreeObserver observer = rootView.getViewTreeObserver();
      if (observer.isAlive()) {
        observer.removeOnPreDrawListener(listener[0]);
      }
      animator.start();
      if (isDestroyed || !isAttachedToWindow) {
        animator.end();
      }
    };
    listener[0] = () -> {
      if (started[0]) {
        return true;
      }
      if (entering.getWidth() == 0) {
        return true; // not laid out yet: the next frame (the fallback below still starts it)
      }
      for (View v : layered) {
        if (v.getLayerType() == View.LAYER_TYPE_HARDWARE && v.getWindowToken() != null && v.getWidth() > 0 && v.getHeight() > 0) {
          try {
            v.buildLayer(); // recorded and rendered now, while it waits offscreen (or under the other screen)
          } catch (Throwable t) {
            Log.w(t);
          }
        }
      }
      start.run(); // the next frame is the motion's fraction 0, the one after it a normal step
      UI.cancel(start);
      return true;
    };
    rootView.getViewTreeObserver().addOnPreDrawListener(listener[0]);
    rootView.invalidate();
    UI.post(start, 250); // never stuck when no frame comes (window hidden, screen off)
  }

  // XGram M3E: the floating navigation toolbar of narrow windows (com.fahadali.xgram.layout.XgramNavToolbar) lives
  // above the screens: it follows their transitions, its tab screens keep room for it, it hears the insets.

  /** The floating navigation toolbar above the screens. Main thread only. */
  public interface XgramBarListener {
    /** How the screens move: {@link #onXgramTransitionBegin}'s kind. */
    int KIND_NONE = 0, KIND_SHARED_AXIS = 1, KIND_CARD = 2, KIND_FADE = 3, KIND_SLIDE = 4, KIND_VERTICAL = 5;

    /** A transition between {@code left} (the lower screen) and {@code right} starts (a push, a pop, a back gesture). */
    void onXgramTransitionBegin (ViewController<?> left, ViewController<?> right, boolean forward, int kind);

    /** A frame of the transition: the screens moved. */
    void onXgramNavigationFrame ();

    /** The transition ended, before the stack is updated: {@code navigated} false when a back gesture was cancelled. */
    void onXgramTransitionEnd (boolean navigated);

    void onXgramInsets (int bottomInset, int bottomInsetWithoutIme);

    /** Extra bottom room for the lists of {@code c} (a tab screen keeps its last row clear of the toolbar), in px. */
    int xgramBottomRoom (ViewController<?> c);

    /** {@code c} is the new account's chat list of a switch the toolbar started (the photo swipe). */
    default boolean xgramIsSwitchRoot (ViewController<?> c) {
      return false;
    }
  }

  private @Nullable XgramBarListener xgramBarListener;

  public void xgramSetBarListener (@Nullable XgramBarListener listener) {
    this.xgramBarListener = listener;
    if (xgramNav != null) {
      // The predictive back card is cut out of the toolbar as it is out of the app bar
      xgramNav.setCardHoleListener(listener instanceof XgramNavMotion.CardHoleListener ? (XgramNavMotion.CardHoleListener) listener : null);
    }
  }

  /** The navigation bar's inset under the screens (the keyboard left out), in px. */
  public int xgramBottomInsetWithoutIme () {
    return bottomInsetWithoutIme;
  }

  /** The screens on display take their bottom insets again (the toolbar's room came or went). */
  public void xgramReapplyBottomInsets () {
    if (childWrappers != null) {
      for (int i = childWrappers.size() - 1; i >= 0; i--) {
        applyBottomInset(childWrappers.get(i));
      }
    }
  }

  /**
   * Destroys a screen kept alive off the stack (a warm tab screen of the toolbar) as the stack destroys its own. One
   * still on the stack is left to the stack.
   */
  public void xgramDestroyDetached (@NonNull ViewController<?> c) {
    if (c.isDestroyed() || getStack().indexOf(c) != -1) {
      return;
    }
    c.attachNavigationController(this);
    c.destroy();
    c.detachNavigationController();
  }

  // XGram, frame drops: a popped screen is destroyed right after the transition's final frame, not inside its end
  // callback (that made the last step of a back, often 10-15 px on a fling, come a frame late). Anything that
  // navigates, or takes the pooled chat screen (MainActivity#getMessagesController), destroys what waits first, so
  // the order against the next navigation stays Telegram X's.

  /** XGram, frame drops: false destroys a popped screen inside the end callback again, as Telegram X does. */
  static final boolean XGRAM_DEFER_POP_DESTROY = true;
  private static final ArrayList<ViewController<?>> xgramPendingDestroy = new ArrayList<>();
  private static final ArrayList<NavigationController> xgramPendingNav = new ArrayList<>();
  private static boolean xgramFlushPosted;

  /** XGram, frame drops: destroys {@code c} (popped, off the stack) once the current frame is drawn. Main thread. */
  void xgramDestroyAfterFrame (@NonNull ViewController<?> c) {
    xgramPendingDestroy.add(c);
    xgramPendingNav.add(this);
    if (!xgramFlushPosted) {
      xgramFlushPosted = true;
      UI.post(NavigationController::xgramFlushPendingDestroys); // queued from the end callback: runs after this frame's traversal
    }
  }

  /** XGram, frame drops: destroys the popped screens that wait for it now. Main thread. Static: two-pane has two NavigationControllers. */
  public static void xgramFlushPendingDestroys () {
    xgramFlushPosted = false;
    while (!xgramPendingDestroy.isEmpty()) {
      NavigationController navigation = xgramPendingNav.remove(0);
      ViewController<?> c = xgramPendingDestroy.remove(0);
      navigation.xgramDestroyDetached(c); // skips one destroyed meanwhile or back in the stack
    }
  }

  // A tab switch of the toolbar: a tab screen fading in right above the chat list (from it or from another tab
  // screen), or Back from one to the chat list. The screen shows at once (no wait for its data: a warm one has it),
  // the switch is one short fade-through (EFFECTS_FAST, the pill's morph starts in the same frame; instant with Reduce
  // motion) and the app bar takes the new screen's height at the crossover instead of growing to it, so the big
  // header of Settings and of the profile is there at rest (no drop-down).

  private boolean xgramTabSwitch;

  /** {@code right} is a tab screen and {@code left} another one or the chat list at the root. */
  private boolean xgramIsTabSwitch (@Nullable ViewController<?> left, @Nullable ViewController<?> right) {
    if (xgramNav == null || left == null || right == null) {
      return false;
    }
    if (!right.xgramIsBarTab()) {
      // XGram: the photo swipe's account switch from a tab screen (its new chat list is no tab yet): the same quick
      // fade-through as a tab switch, not Telegram X's slow fade with the tall profile header shrinking frame by frame
      return left.xgramIsBarTab() && xgramBarListener != null && xgramBarListener.xgramIsSwitchRoot(right);
    }
    return left.xgramIsBarTab() || left == getStack().get(0);
  }

  /**
   * The toolbar opens a tab screen (a fade rebase right above the chat list), or Back returns to one (from a screen
   * pushed over it): it is live already, or its rows fill in on screen, so it never waits for its data.
   */
  /** XGram: the next chat opened before this time slides in at once, its messages filling in (Reply in another chat). */
  public static long xgramNoWaitUntil;

  private boolean xgramSkipsWait (ViewController<?> controller, int mode) {
    if (xgramNoWaitUntil != 0 && controller.getId() == org.thunderdog.challegram.R.id.controller_messages && (mode & MODE_BACKWARD) != MODE_BACKWARD) {
      boolean skip = android.os.SystemClock.uptimeMillis() < xgramNoWaitUntil;
      xgramNoWaitUntil = 0;
      if (skip) {
        return true;
      }
    }
    if (xgramNav == null || !controller.xgramIsBarTab()) {
      return false;
    }
    return ((mode & MODE_REBASE) == MODE_REBASE && (mode & MODE_FADE) == MODE_FADE) || (mode & MODE_BACKWARD) == MODE_BACKWARD;
  }

  private void xgramSetTabSwitch (boolean on, int backdropColor) {
    boolean was = xgramTabSwitch;
    xgramTabSwitch = on;
    if (headerView != null) {
      headerView.xgramSetFadeThrough(on);
    }
    if (xgramNav != null && (on || was)) {
      xgramNav.setFadeBackdrop(on ? backdropColor : 0); // the page colour shows between the two screens
    }
  }

  // XGram: the pull to the next channel (MessagesController, at the bottom of a channel or topic). The next chat is
  // pushed with XgramNavMotion.MODE_PULL_NEXT (Telegram X's fade with Expressive off), and the chat it was pulled from
  // leaves the stack when the push ends, so Back goes where it went before. Only a push flagged by
  // ViewController#xgramPullTransitionOnce takes these paths.

  /** The pull to the next channel's move runs. */
  private boolean xgramPullRunning () {
    return xgramNav != null && xgramNav.isActive() && xgramNav.getMode() == XgramNavMotion.MODE_PULL_NEXT;
  }

  /** The chat {@code left} was pulled from leaves the stack, under the next chat that has focus now. */
  private void xgramReplaceCovered (@Nullable ViewController<?> left) {
    final XgramNavMotion.PullScreen screen = left != null ? left.xgramPullNextScreen() : null;
    if (screen == null) {
      return; // not a chat screen, or a topic its next topic replaced already (XgramForums.replaceTopicScreensBelow)
    }
    if (!screen.xgramPullCanReplace()) {
      return; // an unsaved edit or picked files: it stays under the next chat, so Back reaches it and asks first
    }
    NavigationStack stack = getStack();
    int index = stack.indexOf(left);
    if (index != -1 && index < stack.getCurrentIndex() && stack.remove(index) != null) {
      if (XGRAM_DEFER_POP_DESTROY) {
        xgramDestroyAfterFrame(left); // as a popped screen: after the final frame (taking the pooled chat screen flushes it first)
      } else {
        xgramDestroyDetached(left);
      }
    }
  }

  private int xgramBarKind () {
    if (xgramPullRunning()) {
      return XgramBarListener.KIND_FADE; // the pull to the next channel is a fade push between two chats
    }
    if (xgramNav != null && xgramNav.isActive()) {
      return xgramNav.isCard() ? XgramBarListener.KIND_CARD : XgramBarListener.KIND_SHARED_AXIS;
    }
    switch (translationMode) {
      case TRANSLATION_FADE:
        return XgramBarListener.KIND_FADE;
      case TRANSLATION_HORIZONTAL:
        return XgramBarListener.KIND_SLIDE;
      case TRANSLATION_VERTICAL:
        return XgramBarListener.KIND_VERTICAL;
      default:
        return XgramBarListener.KIND_NONE;
    }
  }

  private void xgramBegin (int mode, ViewController<?> left, ViewController<?> right, boolean forward, int direction, int predictiveGestureMode) {
    final boolean pull = mode == XgramNavMotion.MODE_PULL_NEXT; // the pull to the next channel runs on a forward fade push
    if (xgramNav == null || mode == XgramNavMotion.MODE_NONE || (pull ? direction != TRANSLATION_FADE || !forward : direction != TRANSLATION_HORIZONTAL) || left.usePopupMode() || right.usePopupMode()) {
      return;
    }
    if (pull) {
      if (!xgramNav.beginPullNext(leftWrap, rightWrap, left.xgramPullNextScreen(), right.xgramPullNextScreen())) {
        return;
      }
    }
    xgramNav.setGrow(pull ? null : left.xgramGrowSource(right, forward && mode == XgramNavMotion.MODE_SHARED_AXIS), right.xgramDrawsOwnAppBar()); // XGram: Settings' cards
    if (!pull && !xgramNav.begin(mode, leftWrap, rightWrap, forward, needRtl(), predictiveGestureMode == PredictiveGesture.BACK_FROM_RIGHT_EDGE, xgramTouchY, left.xgramAppBarBottom())) {
      return;
    }
    headerView.xgramSetSharedAxis(xgramNav.getMode() == XgramNavMotion.MODE_SHARED_AXIS); // XGram: the app bar title follows the same axis
    final boolean pullAxis = xgramNav.getMode() == XgramNavMotion.MODE_PULL_NEXT;
    headerView.xgramSetPullAxis(pullAxis); // XGram: the pull to the next channel's titles cross-slide upward with the messages
    if (pullAxis) {
      headerView.setTranslation(1f); // the move's first frame: the next title waits lower and smaller, at 0
    }
    if (USE_PREVIEW_FADE && fadeView != null) {
      fadeView.setAlpha(0f);
    }
    if (DROP_SHADOW_ENABLED && shadowView != null) {
      shadowView.setVisibility(View.GONE);
    }
  }

  private void xgramSetFactor (float rawFactor) {
    if (!xgramNav.isReleased()) {
      xgramNav.apply(rawFactor);
    }
    float factor = MathUtils.clamp(rawFactor);
    this.translationFactor = factor;
    this.lastTranslation = translationMode == TRANSLATION_VERTICAL ? Math.round(currentHeight * factor) : currentWidth * factor;
    if (xgramNav.isGrowing()) {
      headerView.setTranslation(xgramNav.growBar(factor));
    } else if (xgramNav.getMode() == XgramNavMotion.MODE_SHARED_AXIS || xgramNav.getMode() == XgramNavMotion.MODE_PULL_NEXT) {
      headerView.setTranslation(factor);
    }
    if (currentRight != null) {
      currentRight.onTranslationChanged(xgramNav.getRightTx());
    }
    if (currentLeft != null) {
      currentLeft.onTranslationChanged(xgramNav.getLeftTx());
    }
    updateHackyViews();
  }

  private void xgramEnd (int finishMode) {
    if (headerView != null) {
      headerView.xgramSetSharedAxis(false);
      headerView.xgramSetPullAxis(false); // the pull to the next channel's titles rest in place (no-op when it didn't run)
    }
    if (xgramTabSwitch) {
      xgramSetTabSwitch(false, 0); // XGram M3E: the tab switch's fade-through is over
    }
    if (xgramNav != null && xgramNav.isActive()) {
      boolean card = xgramNav.isCard(), grew = xgramNav.isGrowing();
      xgramNav.end(finishMode == FINISH_NAVIGATION); // XGram: the app bar already shows the previous screen during a back card
      if (card && finishMode == FINISH_NAVIGATION) {
        headerView.setTranslation(1f);
      } else if (grew) {
        headerView.setTranslation(getFactor() < .5f ? 0f : 1f); // the bar of the screen that is there now
      }
    }
    if (xgramBarListener != null) {
      xgramBarListener.onXgramTransitionEnd(finishMode == FINISH_NAVIGATION); // XGram M3E: every finish path
    }
  }

  /** Release of a back gesture on the SPATIAL_DEFAULT spring with the finger's velocity (px/s towards the target). */
  private void xgramRelease (boolean commit, float velocity) {
    final float startFactor = getFactor();
    final float distance = commit ? 1f - startFactor : startFactor;
    xgramNav.release(commit, startFactor);
    float v0 = distance > .001f && currentWidth > 0f ? (velocity / currentWidth) / distance : 0f;
    v0 = Math.max(-25f, Math.min(25f, v0));
    final boolean leaves = commit && xgramNav.isCard();
    if (leaves && xgramNav.getMode() == XgramNavMotion.MODE_CARD_SYSTEM) {
      v0 = Math.max(v0, 3f); // the system tells no speed, and the finger was moving: no pause before the card goes
    }
    // A card that leaves is off the screen when the spring gets there: the screen below takes touches from then on, not
    // after the spring has settled out of sight
    long duration = leaves ? XgramMotion.arrival(XgramNavMotion.RELEASE_K, XgramNavMotion.RELEASE_Z, v0) : Math.min(900L, XgramMotion.duration(XgramNavMotion.RELEASE_K, XgramNavMotion.RELEASE_Z, v0, .005f));
    ValueAnimator animator = AnimatorUtils.simpleValueAnimator();
    animator.setInterpolator(XgramMotion.interpolator(XgramNavMotion.RELEASE_K, XgramNavMotion.RELEASE_Z, v0, duration));
    animator.setDuration(duration);
    animator.addUpdateListener(animation -> {
      float c = AnimatorUtils.getFraction(animation);
      xgramNav.applyRelease(c);
      setFactor(commit ? startFactor + distance * c : startFactor - startFactor * c);
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        finishTransaction(commit ? FINISH_NAVIGATION : FINISH_PREVIEW);
      }
    });
    animator.start();
  }

  /**
   * After a navigation finishes (pushed, popped, swipe back committed or cancelled): the shared floating button never
   * stays on a screen that has none. The app bar's switch hides it on every normal path; this is the backstop for the
   * paths that skip the switch. Expressive design only.
   */
  private void xgramCheckFloatingButton () {
    if (xgramNav == null || floatingButton == null) {
      return;
    }
    ViewController<?> current = getStack().getCurrent();
    if (current == null || (!current.inCustomMode() && current.getFloatingButtonId() == 0)) {
      floatingButton.xgramHideIfShown();
    }
  }

  /** Part of the width past which a swipe back commits. */
  public float xgramDropFactor () {
    return xgramNav != null && xgramNav.getMode() == XgramNavMotion.MODE_CARD_FINGER ? XgramNavMotion.FINGER_COMMIT : Size.NAVIGATION_DROP_FACTOR;
  }

  public void addViewUnderHeader (View view) {
    rootView.addView(view, rootView.indexOfChild(headerView));
  }

  private ThemeListenerList themeListeners;

  public ThemeListenerList getThemeListeners () {
    if (themeListeners == null) {
      themeListeners = new ThemeListenerList();
    }
    return themeListeners;
  }

  @Override
  public boolean needsTempUpdates () {
    return true;
  }

  @Override
  public void onThemeColorsChanged (boolean areTemp, ColorState state) {
    ViewController<?> c;
    if (isAnimating && ((translatingForward && translationFactor == 1f) || (!translatingForward && translationFactor == 0f))) {
      c = getPreviousStackItem();
    } else {
      c = getCurrentStackItem();
    }
    if (c != null) {
      headerView.resetColors(c, null);
    }
    if (themeListeners != null) {
      themeListeners.onThemeColorsChanged(areTemp);
    }
  }

  private boolean isDestroyed;

  public boolean isDestroyed () {
    return isDestroyed;
  }

  public void reuse () {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    getStack().clear(this);
    clearChildWrappers();
  }

  public void destroy () {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    isDestroyed = true;
    ThemeManager.instance().removeThemeListener(this);
    getStack().clear(this);
    clearChildWrappers();
    Lang.removeLanguageListener(this);
    if (headerView != null)
      headerView.performDestroy();
    if (contentWrapper != null)
      contentWrapper.performDestroy();
    if (floatingButton != null)
      floatingButton.performDestroy();
  }

  // Single

  public void insertController (ViewController<?> controller, int index) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (!isAnimating && controller != null) {
      processor.insertController(controller, index);
    }
  }

  public void initController (ViewController<?> with) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (!isAnimating && with != null) {
      NavigationStack stack = getStack();

      with.postOnAnimationExecute(() ->
        with.addOneShotFocusListener(with.context()::markActivityReady)
      );

      with.getValue();

      stack.clear(this);
      stack.push(with, true);

      removeChildren();
      addChildWrapper(with);
      processor.callFocusDelayed(with);
      getHeaderView().setTitle(with);

      if (with.usePopupMode()) {
        with.applyCustomHeaderAnimations(1f);
      }
    }
  }

  public final void setController (ViewController<?> controller) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (!isAnimating && controller != null) {
      if (getStack().isEmpty()) {
        initController(controller);
      } else {
        processor.setController(controller);
      }
    }
  }

  public ViewController<?> getPendingController () {
    return processor.getFutureRebaseController();
  }

  public void setControllerAnimated (ViewController<?> controller, boolean asForward, boolean saveFirst) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (controller != null) {
      clearStackLock();
      if (getStack().isEmpty()) {
        initController(controller);
      } else {
        processor.setControllerAnimated(controller, asForward, saveFirst);
      }
    }
  }

  void rebaseStack (final ViewController<?> item, boolean asForward, final boolean saveFirst) {
    if (asForward) {
      navigate(item, saveFirst ? MODE_REBASE | MODE_ARG_SAVE_FIRST : MODE_REBASE);
    } else {
      navigate(item, saveFirst ? MODE_REBASE | MODE_ARG_SAVE_FIRST | MODE_FADE : MODE_REBASE | MODE_FADE);
    }
  }

  // Pairs

  public boolean passBackPressToActivity (boolean fromTop) {
    ViewController<?> c = getStack().getCurrent();
    return c != null && c.needPassBackPressToActivity(fromTop);
  }

  public @BackPressMode int performOnBackPressed (boolean fromTop, boolean commit) {
    if (headerView.inSelectMode()) {
      if (commit) {
        headerView.closeSelectMode(true, true);
      }
      return BackPressMode.CUSTOM_ACTION_PERFORMED;
    }
    ViewController<?> c = getStack().getCurrent();
    if (headerView.inSearchMode()) {
      if (c != null && c.closeSearchModeByBackPress(fromTop, commit)) {
        return BackPressMode.CUSTOM_ACTION_PERFORMED;
      }
      if (commit) {
        headerView.closeSearchMode(true, null); // delayed: (c != null && c.inChatSearchMode())
      }
      return BackPressMode.CUSTOM_ACTION_PERFORMED;
    }
    /*if (headerView.inCustomMode()) {
      headerView.closeCustomMode();
      return true;
    }*/
    if (c != null) {
      if (c.performOnBackPressed(fromTop, commit)) {
        return BackPressMode.CUSTOM_ACTION_PERFORMED;
      }
      if (getStackSize() > 1) {
        if (commit) {
          navigateBack();
        }
        return BackPressMode.NAVIGATE_BACK_IN_STACK;
      }
    }
    return BackPressMode.SYSTEM_ACTION_REQUIRED;
  }

  private boolean isCurrentControllerAnimating () {
    ViewController<?> c = getStack().getCurrent();
    return c != null && c.isTransforming();
  }

  final void hideContextualPopups () {
    UI.getContext(context).hideContextualPopups(true);
    DrawerController c = UI.getDrawer(context);
    if (c != null) {
      c.close(0f, null);
    }
  }

  private void clearStackLock () {
    if (getStack().isLocked()) {
      getStack().setIsLocked(false);
    }
  }

  public final boolean navigateTo (ViewController<?> controller) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (!isAnimating && getStackSize() > 0 && controller != null && !isCurrentControllerAnimating()) {
      isAnimating = true;
      UI.getContext(context).notifyBackPressAvailabilityChanged();
      clearStackLock();
      processor.navigateTo(controller);
      return true;
    } else {
      return false;
    }
  }

  public final boolean navigateBack () {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (!isAnimating && getStack().getCurrentIndex() > 0 && !isCurrentControllerAnimating()) {
      processor.navigateBack();
      return true;
    } else {
      return false;
    }
  }

  private static final int TRANSLATION_HORIZONTAL = 1;
  private static final int TRANSLATION_VERTICAL = 2;
  private static final int TRANSLATION_FADE = 3;
  private static final int TRANSLATION_NONE = 4;

  private int translationMode;
  private boolean translatingForward;
  private float fromHeaderHeight;
  private float currentWidth, currentHeight, currentPrevWidth;
  private float lastTranslation, lastHeaderFactor;
  private ViewController<?> currentLeft, currentRight;
  private View leftWrap, rightWrap;

  private void preventPopupMode (ViewController<?> current) {
    if (!current.preventRootInteractions()) {
      rootView.removeView(current.getValue());
      rootView.addView(current.getValue(), 0);
    }
    headerView.getFilling().setCollapsed(false);
  }

  private void applyPopupMode (ViewController<?> current) {
    if (!current.preventRootInteractions()) {
      rootView.removeView(current.getValue());
      rootView.addView(current.getValue(), rootView.getChildCount() - 2);
    }
    headerView.getFilling().setCollapsed(true);
  }

  private float currentPlayerFactor;
  private float currentPlayerOffset;

  protected boolean applyPlayerOffset (float factor, float top) {
    if (currentPlayerFactor != factor) {
      currentPlayerFactor = factor;
      currentPlayerOffset = top;
      if (childWrappers != null) {
        for (ViewController<?> c : childWrappers) {
          c.applyPlayerOffset(factor, top);
        }
      }
      return true;
    }
    return false;
  }

  private void prepareHeaderAnimation (ViewController<?> left, ViewController<?> right, boolean forward, int direction, boolean forceRtl) {
    lastHeaderFactor = forward ? 1f : 0f;
    headerView.openPreview(left, right, forward, direction, lastHeaderFactor, forceRtl);

    if (!forward && right.usePopupMode()) {
      fromHeaderHeight = left.getHeaderHeight();
    } else {
      fromHeaderHeight = headerView.getCurrentHeight();
    }
  }

  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    PredictiveGesture.NONE,
    PredictiveGesture.BACK_FROM_LEFT_EDGE,
    PredictiveGesture.BACK_FROM_RIGHT_EDGE
  })
  public @interface PredictiveGesture {
    int
      NONE = 0,
      BACK_FROM_LEFT_EDGE = 1,
      BACK_FROM_RIGHT_EDGE = 2;
  }

  public void prepareFactorAnimation (ViewController<?> left, ViewController<?> right, boolean forward, int direction, @PredictiveGesture int predictiveGestureMode) {
    preventLayout();
    // XGram, frame drops: the layers are chosen below, once the direction is final
    final boolean xgramProgrammaticNow = xgramProgrammatic;
    xgramProgrammatic = false;
    xgramGateStart = false;
    xgramPrebuild.clear();

    boolean forceRtl = false;

    if (predictiveGestureMode != PredictiveGesture.NONE && direction != TRANSLATION_VERTICAL) {
      if (Settings.instance().needReduceMotion()) {
        direction = TRANSLATION_FADE;
      } else if (direction == TRANSLATION_HORIZONTAL && predictiveGestureMode == PredictiveGesture.BACK_FROM_RIGHT_EDGE) {
        forceRtl = !Settings.instance().getNewSetting(Settings.SETTING_FLAG_FORCE_DEFAULT_ANIMATION_FOR_RIGHT_SWIPE_EDGE);
      }
    }

    if (xgramPager) {
      forceRtl = xgramPagerMirror; // XGram M3E: the tab pager's target comes in from the side its tab is on
    }

    if (forceRtlAnimation != forceRtl) {
      forceRtlAnimation = forceRtl;
      checkShadowDirection();
    }

    // XGram, frame drops: a push or a Back sets its layers now and builds them in a still frame before the motion; a
    // finger or system swipe with Expressive off has no screen layers (both screens drawn directly), nor has the
    // Expressive back card (a layer is the size of its screen and cuts off the closing app bar drawn above it). The rest
    // (fades, sheets, popups) keeps Telegram X's posted layers on both screens.
    final boolean xgramHorizontal = XGRAM_SLIDE_LAYERS_V2 && direction == TRANSLATION_HORIZONTAL && !left.usePopupMode() && !right.usePopupMode();
    final boolean xgramSync = xgramHorizontal && xgramProgrammaticNow;
    final boolean xgramCard = xgramNav != null && (xgramRequestedMode == XgramNavMotion.MODE_CARD_SYSTEM || xgramRequestedMode == XgramNavMotion.MODE_CARD_FINGER);
    final boolean xgramNoScreenLayers = xgramHorizontal && (xgramNav == null || xgramCard);
    // XGram: nor has the pull to the next channel (each chat fades its own parts and its list changes every frame)
    final boolean xgramPullNoLayers = xgramNav != null && xgramRequestedMode == XgramNavMotion.MODE_PULL_NEXT;
    if (Views.HARDWARE_LAYER_ENABLED) {
      boolean posted = !(xgramSync || xgramNoScreenLayers || xgramPullNoLayers);
      setLayerType(View.LAYER_TYPE_HARDWARE, posted ? left : null, posted ? right : null); // the floating button keeps its posted layer
    }

    if (forward) {
      right.applyPlayerOffset(currentPlayerFactor, currentPlayerOffset);
      addChildWrapper(right);
      if (left.usePopupMode()) {
        preventPopupMode(left);
      }
    } else {
      left.applyPlayerOffset(currentPlayerFactor, currentPlayerOffset);
      addChildWrapper(left, 0);
    }

    if (Views.HARDWARE_LAYER_ENABLED && xgramSync) {
      if (xgramNav == null) {
        xgramLayerNow(forward ? right : left); // Expressive off: only the screen that comes in; the one on display is drawn directly
      } else {
        xgramLayerNow(left); // Expressive shared axis: today's two layers, set now instead of posted
        xgramLayerNow(right);
      }
    }
    xgramGateStart = xgramSync;

    if (USE_PREVIEW_FADE) {
      if (direction != TRANSLATION_FADE && direction != TRANSLATION_NONE && !left.usePopupMode()) {
        showFadeView();
      }
    }

    translationFactor = forward ? 1f : 0f;

    currentLeft = left;
    currentRight = right;
    leftWrap = left.getValue();
    rightWrap = right.getValue();
    translationMode = direction;
    translatingForward = forward;

    if (rootView.getMeasuredHeight() != 0) {
      currentWidth = rootView.getMeasuredWidth();
      currentHeight = rootView.getMeasuredHeight();
    } else {
      // No layout yet, e.g. under the passcode since the start of the activity
      DisplayMetrics metrics = context.getResources().getDisplayMetrics();
      currentWidth = metrics.widthPixels;
      currentHeight = metrics.heightPixels;
    }
    currentPrevWidth = -(currentWidth / Size.NAVIGATION_PREVIEW_TRANSLATE_FACTOR);

    if (forward) {
      currentLeft.onBlur();

      switch (translationMode) {
        case TRANSLATION_NONE: {
          lastTranslation = 0;
          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(0f);
          rightWrap.setTranslationY(0f);
          rightWrap.setAlpha(1f);
          leftWrap.setAlpha(1f);
          headerView.getFilling().setRestorePixels(false, 0f, 0);
          break;
        }
        case TRANSLATION_FADE: {
          lastTranslation = 0;
          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(0f);
          rightWrap.setTranslationY(0f);
          rightWrap.setAlpha(0f);
          headerView.getFilling().setRestorePixels(false, 0f, 0);
          break;
        }
        case TRANSLATION_VERTICAL: {
          lastTranslation = currentHeight;

          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(0f);
          rightWrap.setTranslationY(currentHeight);

          headerView.getFilling().setRestorePixels(false, 0f, 0);

          if (USE_PREVIEW_FADE) {
            if (!left.usePopupMode()) {
              fadeView.setAlpha(0f);
              fadeView.setVisibility(View.VISIBLE);
            }
          }

          if (DROP_SHADOW_ENABLED) {
            shadowTop.setTranslationY(currentHeight - Size.getNavigationShadowvertSize());
            shadowTop.setAlpha(1f);
            shadowTop.setVisibility(right.useDropShadow() ? View.VISIBLE : View.GONE);
          }

          break;
        }
        case TRANSLATION_HORIZONTAL: {
          lastTranslation = currentWidth;
          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(currentWidth);
          rightWrap.setTranslationY(0f);
          rightWrap.setAlpha(1f);

          headerView.getFilling().setRestorePixels(left.usePopupMode(), 0f, left.getPopupRestoreColor());

          if (USE_PREVIEW_FADE) {
            if (!left.usePopupMode()) {
              fadeView.setAlpha(0f);
              fadeView.setVisibility(View.VISIBLE);
            }
          }

          if (DROP_SHADOW_ENABLED) {
            shadowView.setTranslationX(currentWidth - Size.getNavigationShadowSize());
            shadowView.setAlpha(PREVIEW_FADED_FACTOR);
            shadowView.setVisibility(View.VISIBLE);
          }

          break;
        }
      }
    } else {
      lastTranslation = 0f;
      currentRight.onBlur();

      leftWrap.setVisibility(View.VISIBLE);

      switch (translationMode) {
        case TRANSLATION_NONE: {
          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(0f);
          rightWrap.setTranslationY(0f);
          rightWrap.setAlpha(1f);
          leftWrap.setAlpha(1f);

          headerView.getFilling().setRestorePixels(false, 0f, 0);

          break;
        }
        case TRANSLATION_FADE: {
          leftWrap.setTranslationX(0f);
          rightWrap.setTranslationX(0f);
          rightWrap.setTranslationY(0f);

          headerView.getFilling().setRestorePixels(false, 0f, 0);
          break;
        }
        case TRANSLATION_VERTICAL: {
          rightWrap.setTranslationY(0f);
          rightWrap.setTranslationX(0f);
          leftWrap.setTranslationX(0f);
          leftWrap.setTranslationY(0f);

          headerView.getFilling().setRestorePixels(false, 0f, 0);

          if (USE_PREVIEW_FADE) {
            if (!left.usePopupMode()) {
              fadeView.setAlpha(PREVIEW_FADE_CHANGE_FACTOR);
              fadeView.setVisibility(View.VISIBLE);
            }
          }

          if (DROP_SHADOW_ENABLED) {
            shadowTop.setAlpha(1f);
            shadowTop.setTranslationY(-Size.getNavigationShadowvertSize());
            shadowTop.setVisibility(right.useDropShadow() ? View.VISIBLE : View.GONE);
          }

          break;
        }
        case TRANSLATION_HORIZONTAL: {
          rightWrap.setTranslationX(0f);
          if (USE_PREVIEW_TRANSLATION) {
            leftWrap.setTranslationX(currentPrevWidth);
          } else {
            leftWrap.setTranslationX(0f);
          }
          leftWrap.setAlpha(1f);

          headerView.getFilling().setRestorePixels(left.usePopupMode(), -currentPrevWidth, left.getPopupRestoreColor());

          if (USE_PREVIEW_FADE) {
            if (!left.usePopupMode()) {
              fadeView.setAlpha(PREVIEW_FADE_CHANGE_FACTOR);
              fadeView.setVisibility(View.VISIBLE);
            }
          }

          if (DROP_SHADOW_ENABLED) {
            shadowView.setAlpha(1f);
            shadowView.setTranslationX(-Size.getNavigationShadowSize());
            shadowView.setVisibility(View.VISIBLE);
          }

          break;
        }
      }
    }

    prepareHeaderAnimation(left, right, forward, direction, forceRtlAnimation);

    layoutIfRequested();
    onAfterShow();

    preventNextLayouts(forward ? 1 : 2);

    int xgramMode = xgramRequestedMode;
    xgramRequestedMode = XgramNavMotion.MODE_NONE;
    xgramBegin(xgramMode, left, right, forward, direction, predictiveGestureMode);
    if (xgramBarListener != null) {
      xgramBarListener.onXgramTransitionBegin(left, right, forward, xgramBarKind()); // XGram M3E: the toolbar follows
    }
  }

  private void onAfterShow () {
    if (childWrappers != null) {
      int size = childWrappers.size();
      for (int i = size - 1; i >= 0; i--) {
        childWrappers.get(i).onAfterShow();
      }
    }
  }

  void navigate (final ViewController<?> controller, int mode) {
    hideContextualPopups();

    final boolean forward = (mode & MODE_BACKWARD) != MODE_BACKWARD;
    // XGram: the pull to the next channel, a plain push only. Taken on every navigation, so it never outlives one.
    final boolean xgramPull = controller.xgramTakePullTransition() && forward && (mode & (MODE_FADE | MODE_REBASE)) == 0;
    final boolean fastAnimation;
    int direction;

    if ((mode & MODE_FADE) == MODE_FADE) {
      direction = TRANSLATION_FADE;
      fastAnimation = false;
    } else {
      if (forward) {
        fastAnimation = controller.forceFastAnimation() && !xgramPull; // XGram: the pull's move has its own timing
        direction = xgramPull ? TRANSLATION_FADE : fastAnimation || controller.forceFadeMode() ? TRANSLATION_FADE : controller.usePopupMode() ? TRANSLATION_VERTICAL : TRANSLATION_HORIZONTAL;
      } else {
        ViewController<?> current = getStack().getCurrent();
        fastAnimation = controller.forceFastAnimation();
        direction = fastAnimation || current == null || current.forceFadeMode() ? TRANSLATION_FADE : current.usePopupMode() ? TRANSLATION_VERTICAL : TRANSLATION_HORIZONTAL;
      }
      if (Settings.instance().needReduceMotion() && (direction == TRANSLATION_HORIZONTAL)) {
        direction = TRANSLATION_FADE;
      }
    }

    int rebase = 0;

    if ((mode & MODE_REBASE) == MODE_REBASE) {
      rebase = MODE_REBASE;
      if ((mode & MODE_ARG_SAVE_FIRST) == MODE_ARG_SAVE_FIRST) {
        rebase |= MODE_ARG_SAVE_FIRST;
      }
    }

    if (USE_ASYNC_IN_STEP_2 || !controller.needAsynchronousAnimation() || !isAttachedToWindow || xgramSkipsWait(controller, mode)) { // XGram M3E: a tab screen shows at once
      controller.executeAnimationReadyListeners();
      animateNavigate(controller, direction, forward, rebase, fastAnimation, xgramPull);
    } else {
      final int directionFinal = direction;
      final int rebaseFinal = rebase;
      final long timeout = controller.getAsynchronousAnimationTimeout(fastAnimation);
      controller.scheduleAnimation(new Runnable() {
        @Override
        public void run () {
          if (controller.getScheduledAnimation() == this) {
            controller.resetScheduledAnimation();
            if (isDestroyed) {
              controller.destroy();
            } else {
              controller.executeAnimationReadyListeners();
              animateNavigate(controller, directionFinal, forward, rebaseFinal, fastAnimation, xgramPull);
            }
          }
        }
      }, timeout);
    }
  }

  static final int MODE_BACKWARD = 0x01;
  static final int MODE_FORWARD = 0x02;
  static final int MODE_REBASE = 0x04;
  static final int MODE_FADE = 0x08;
  static final int MODE_ARG_SAVE_FIRST = 0x10;

  private boolean animatorRunning;

  private static final boolean USE_ASYNC_IN_STEP_2 = false;

  void animateNavigate (final ViewController<?> controller, int direction, final boolean forward, final int rebase, final boolean fastAnimation, final boolean xgramPull) {
    final ViewController<?> left, right;

    if (forward) {
      left = getStack().getPrevious();
      right = controller;
    } else {
      left = controller;
      right = getStack().getCurrent();
    }
    // XGram: the pull to the next channel moves the two chat screens itself, when both can take part
    final boolean xgramPullMotion = xgramPull && xgramNav != null && rebase == 0 && left != null && left.xgramPullNextScreen() != null && right.xgramPullNextScreen() != null;
    xgramRequestedMode = xgramNav == null ? XgramNavMotion.MODE_NONE : xgramPullMotion ? XgramNavMotion.MODE_PULL_NEXT : XgramNavMotion.MODE_SHARED_AXIS;
    // XGram M3E: a tab switch of the floating navigation toolbar fades through (set before the app bar's preview opens)
    final boolean xgramThrough = direction == TRANSLATION_FADE && xgramIsTabSwitch(left, right);
    xgramSetTabSwitch(xgramThrough, xgramThrough ? (forward ? right : left).xgramBarBandColor() : 0);
    xgramProgrammatic = true; // XGram, frame drops: a push or a Back (layers set now, the motion starts after they are built)
    prepareFactorAnimation(left, right, forward, direction, PredictiveGesture.NONE);

    final boolean[] isDone = new boolean[1];
    Runnable onDone = () -> {
      if (forward) {
        xgramEnd(FINISH_NAVIGATION);
      }
      setFactor(forward ? 0f : 1f);
      isDone[0] = true;
      if (forward) {
        removeFadeView();
        if (rebase != 0) {
          headerView.applyPreview(controller);
          processor.rebaseStack(controller, (rebase & MODE_ARG_SAVE_FIRST) == MODE_ARG_SAVE_FIRST);
        } else {
          headerView.applyPreview(getStack().getCurrent());
          processor.setNextAsCurrent();
          if (xgramPull) {
            xgramReplaceCovered(left); // XGram: the chat pulled from leaves the stack: Back skips it
          }
        }
        if (xgramThrough && left != null && !left.isDestroyed()) {
          left.getValue().setAlpha(1f); // XGram M3E: the fade-through took the screen it left (kept, or the chat list) to 0
        }
        completeNextLayout();
        if (Views.HARDWARE_LAYER_ENABLED) {
          setLayerType(View.LAYER_TYPE_NONE, left, right);
        }
        updateHackyViews();
        xgramCheckFloatingButton();
      } else {
        finishTransaction(FINISH_NAVIGATION);
      }
    };

    if (!isAttachedToWindow) {
      xgramGateStart = false; // XGram, frame drops: nothing to build, the end below posts the layers' removal
      xgramPrebuild.clear();
      onDone.run();
      return;
    }

    final ValueAnimator animator;

    this.animatorRunning = true;

    animator = AnimatorUtils.simpleValueAnimator();
    if (forward) {
      animator.addUpdateListener(animation -> {
        if (!isDone[0]) {
          setFactor(1f - AnimatorUtils.getFraction(animation));
        }
      });
    } else {
      animator.addUpdateListener(animation -> {
        if (!isDone[0]) {
          setFactor(AnimatorUtils.getFraction(animation));
        }
      });
    }

    if (xgramPullRunning()) {
      // XGram: the pull to the next channel runs on linear time (each part has its own curve, XgramNavMotion). The frame
      // that lays out the next chat stays still (at 0 it draws nothing), standing in for Telegram's short start delay.
      animator.setDuration(XgramMotion.reduce() ? XgramNavMotion.PULL_NEXT_REDUCED_MS : XgramNavMotion.PULL_NEXT_MS);
      animator.setInterpolator(AnimatorUtils.LINEAR_INTERPOLATOR);
      xgramGateStart = true;
    } else if (xgramNav != null && !Config.DEBUG_NAV_ANIM && direction != TRANSLATION_NONE) {
      // Shared axis (and Telegram X's slide when it cannot run) on SPATIAL_DEFAULT, sheets on STD_SPATIAL_DEFAULT, fades on EFFECTS.
      int token;
      if (direction == TRANSLATION_FADE) {
        token = fastAnimation || xgramThrough ? XgramExpressive.EFFECTS_FAST : XgramExpressive.EFFECTS_DEFAULT;
      } else if (direction == TRANSLATION_VERTICAL) {
        token = XgramExpressive.STD_SPATIAL_DEFAULT;
      } else {
        token = xgramNav.getMode() == XgramNavMotion.MODE_SHARED_AXIS ? XgramExpressive.SPATIAL_DEFAULT : XgramExpressive.STD_SPATIAL_DEFAULT;
      }
      // XGram M3E: a tab switch is instant with Reduce motion
      animator.setDuration(xgramThrough && Settings.instance().needReduceMotion() ? 0L : XgramMotion.duration(token));
      animator.setInterpolator(XgramMotion.interpolator(token));
    } else switch (direction) {
      case TRANSLATION_FADE: {
        animator.setDuration(Config.DEBUG_NAV_ANIM ? 1000l : fastAnimation ? 120l : 180l);
        animator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
        break;
      }
      case TRANSLATION_VERTICAL: {
        animator.setDuration(forward ? HARD_TRANSITION_DURATION : SLOW_HARD_TRANSITION_DURATION);
        animator.setInterpolator(AnimatorUtils.NAVIGATION_INTERPOLATOR);
        break;
      }
      case TRANSLATION_HORIZONTAL: {
        animator.setDuration(HARD_TRANSITION_DURATION);
        animator.setInterpolator(AnimatorUtils.NAVIGATION_INTERPOLATOR);
        break;
      }
    }

    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        onDone.run();
      }
    });

    if (!fastAnimation) {
      // XGram: no wait with Expressive design (the music player, the intro, a map): the motion starts after the first layout
      // as it is, and Back seemed to do nothing for that long
      final long xgramPopupDelay = xgramNav != null ? 0L : 120L;
      if (forward) {
        animator.setStartDelay(left != null && left.usePopupMode() ? xgramPopupDelay : controller.getStartDelay(true));
      } else {
        animator.setStartDelay(right != null && right.usePopupMode() ? xgramPopupDelay : controller.getStartDelay(false));
      }
    }

    if (USE_ASYNC_IN_STEP_2 && forward && right.needAsynchronousAnimation()) {
      final long timeout = right.getAsynchronousAnimationTimeout(fastAnimation);
      controller.scheduleAnimation(new Runnable() {
        @Override
        public void run () {
          if (controller.getScheduledAnimation() == this) {
            controller.resetScheduledAnimation();
            AnimatorUtils.startAnimator(right.getValue(), animator);
          }
        }
      }, timeout);
    } else if (xgramGateStart) {
      // XGram, frame drops: the first layout of the screen coming in and its layer build happen in a still frame
      xgramGateStart = false;
      ArrayList<View> layered = new ArrayList<>(xgramPrebuild);
      xgramPrebuild.clear();
      xgramStartAfterLayers(forward ? right.getValue() : left.getValue(), layered, animator);
    } else {
      AnimatorUtils.startAnimator(forward ? right.getValue() : left.getValue(), animator);
    }
  }

  // Anim

  void setIsAnimating (boolean animating) {
    if (isAnimating != animating) {
      isAnimating = animating;
      ((BaseActivity) context).notifyBackPressAvailabilityChanged();
      ((BaseActivity) context).setIsKeyboardBlocked(animating);
      UI.getContext(context).setOrientationLockFlagEnabled(BaseActivity.ORIENTATION_FLAG_NAVIGATING, animating);
      if (actionMode != null) {
        ((android.view.ActionMode) actionMode).finish();
      }
      if (!animating) {
        processor.checkRebaseMessage();
        if (headerView != null && com.fahadali.xgram.XgramSettings.instance().snow()) {
          headerView.invalidate(); // XGram: back on the chat list, its snow starts again
        }
      }
    }
  }

  private void clearPreview () {
    setFactor(0f);

    headerView.clearPreview();

    removeChildWrapper(currentLeft);

    if (DROP_SHADOW_ENABLED) {
      switch (translationMode) {
        case TRANSLATION_HORIZONTAL: {
          shadowView.setVisibility(View.GONE);
          break;
        }
        case TRANSLATION_VERTICAL: {
          shadowTop.setVisibility(View.GONE);
          break;
        }
      }
    }

    if (USE_PREVIEW_FADE) {
      if (!currentLeft.usePopupMode()) {
        removeFadeView();
      }
    }

    currentRight.onFocus();
    headerView.getFilling().setRestorePixels(false, 0f, 0); // XGram

    currentLeft = null;
    currentRight = null;

    leftWrap = null;
    rightWrap = null;
  }

  boolean openPreview (float y) {
    return openPreviewImpl(y, false, PredictiveGesture.NONE);
  }

  public boolean forcePreviewPreviouewItem () {
    return openPreviewImpl(0, true, PredictiveGesture.NONE);
  }

  public void closePreviousPreviewItem () {
    closePreview(0f);
  }

  private boolean forceRtlAnimation;

  private boolean needRtl () {
    return forceRtlAnimation || Lang.rtl();
  }

  private boolean shadowIsRtl;
  private void checkShadowDirection () {
    boolean rtl = needRtl();
    if (shadowView != null && shadowIsRtl != rtl) {
      shadowIsRtl = rtl;
      if (rtl) {
        shadowView.setSimpleRightShadow(false);
      } else {
        shadowView.setSimpleLeftShadow(false);
      }
    }
  }

  private boolean openPreviewImpl (float y, boolean force, int predictiveGestureMode) {
    xgramFlushPendingDestroys(); // XGram: popped screens waiting for their destroy go first
    if (getStack().getCurrentIndex() <= 0) {
      processor.clearAnimation();
      return false;
    }

    if (isAnimating) {
      return false;
    }

    final ViewController<?> right = getStack().getCurrent();

    if (right == null) {
      return false;
    }

    setIsAnimating(true);

    if (right.usePopupMode()) {
      prepareFactorAnimation(getStack().getPrevious(), right, false, force ? TRANSLATION_NONE : TRANSLATION_VERTICAL, predictiveGestureMode);
    } else {
      if (xgramNav != null && !force) {
        xgramRequestedMode = predictiveGestureMode != PredictiveGesture.NONE ? XgramNavMotion.MODE_CARD_SYSTEM : XgramNavMotion.MODE_CARD_FINGER;
        xgramTouchY = y;
      }
      prepareFactorAnimation(getStack().getPrevious(), right, false, force ? TRANSLATION_NONE : TRANSLATION_HORIZONTAL, predictiveGestureMode);
    }

    return true;
  }

  void closePreview (float velocity) {
    if (isAnimating && getStack().getCurrentIndex() > 0) {
      if (lastTranslation == 0f || translationMode == TRANSLATION_NONE) {
        forceClosePreview();
        return;
      }

      if (translationMode == TRANSLATION_VERTICAL) {
        translationFactor = lastTranslation / currentHeight;
      } else {
        translationFactor = lastTranslation / currentWidth;
      }

      if (xgramNav != null && xgramNav.isActive()) {
        xgramRelease(false, velocity);
        return;
      }

      ValueAnimator animator;

      final float startFactor = getFactor();
      animator = AnimatorUtils.simpleValueAnimator();
      animator.addUpdateListener(animation -> setFactor(startFactor - startFactor * AnimatorUtils.getFraction(animation)));
      animator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
      animator.addListener(new AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (Animator animation) {
          finishTransaction(FINISH_PREVIEW);
        }
      });

      if (translationMode == TRANSLATION_VERTICAL) {
        animator.setDuration(calculateDropDuration(lastTranslation, velocity, MAXIMUM_VERTICAL_DROP_DURATION, MINIMUM_VERTICAL_DROP_DURATION));
      } else {
        animator.setDuration(calculateDropDuration(lastTranslation, velocity, MAXIMUM_DROP_DURATION, MINIMUM_DROP_DURATION));
      }
      startDrop(animator);
    }
  }

  private long lastMoveTime;

  private void startDrop (ValueAnimator animator) {
    // An animator's first frame repeats its start, so the drop counts from the last move
    final long now = AnimationUtils.currentAnimationTimeMillis();
    final float frame = 1000f / Math.max(Screen.refreshRate(), 30f);
    final long startTime = now - lastMoveTime <= frame ? lastMoveTime : now;
    final float scale = U.getAnimationScale(context);
    animator.start();
    if (scale <= 0f) {
      return;
    }
    animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
      @Override
      public void onAnimationUpdate (@NonNull ValueAnimator animation) {
        animation.removeUpdateListener(this);
        long playTime = AnimationUtils.currentAnimationTimeMillis() - startTime;
        if (playTime <= 0 || animation.getAnimatedFraction() >= 1f) {
          return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
          // From Android 5.1 play times don't include the scale of animators
          playTime = (long) (playTime / scale);
        }
        animation.setCurrentPlayTime(playTime);
      }
    });
  }

  private int swipeNavigationLocked = 0;

  public void lockSwipeNavigation () {
    this.swipeNavigationLocked += 1;
  }

  public void unlockSwipeNavigation () {
    if (swipeNavigationLocked > 0) {
      this.swipeNavigationLocked -= 1;
    }
  }

  public boolean swipeNavigationEnabled () {
    return swipeNavigationLocked == 0;
  }

  void forceClosePreview () {
    finishTransaction(FINISH_PREVIEW_FORCE);
  }

  public void preventNextLayouts (int limit) {
    if (USE_LAYOUT_LIMITS) {
      rootView.preventNextLayouts(limit);
      headerView.preventNextLayouts(limit);
      contentWrapper.preventNextLayouts(limit);
    }
  }

  public void completeNextLayout () {
    if (USE_LAYOUT_LIMITS) {
      rootView.completeNextLayout();
      headerView.completeNextLayout();
      contentWrapper.completeNextLayout();
    }
  }

  public void preventLayout () {
    rootView.preventLayout();
    headerView.preventLayout();
    contentWrapper.preventLayout();
  }

  public void setLayerType (final int type, final ViewController<?> left, final ViewController<?> right) {
    // XGram, frame drops: no layers for shadowView, fadeView and shadowTop: each draws one primitive whose alpha goes
    // on its paint (hasOverlappingRendering false), the same pixels without a layer allocated and filled per transition
    if (floatingButton != null && !SimpleShapeDrawable.USE_SOFTWARE_SHADOW) {
      Views.setLayerType(floatingButton, type == View.LAYER_TYPE_HARDWARE && SimpleShapeDrawable.USE_SOFTWARE_SHADOW ? View.LAYER_TYPE_SOFTWARE : type);
    }
    if (left != null && left.allowLayerTypeChanges()) {
      xgramScreenLayer(left.getNavigationLayerView(), type);
    }
    if (right != null && right.allowLayerTypeChanges()) {
      xgramScreenLayer(right.getNavigationLayerView(), type);
    }
  }

  /**
   * XGram, frame drops: a screen that is already detached (the one a push covered: setNextAsCurrent, rebaseStack) drops
   * its layer now. It is not drawn, so nothing changes on screen; a post would wait in its run queue until it is attached
   * again and then strip the layer a Back sets on it (xgramLayerNow), so it would come in without one.
   */
  private static void xgramScreenLayer (View v, int type) {
    if (type == View.LAYER_TYPE_NONE && !v.isAttachedToWindow()) {
      v.setLayerType(View.LAYER_TYPE_NONE, Views.getLayerPaint());
    } else {
      Views.setLayerType(v, type);
    }
  }

  public void layoutIfRequested () {
    rootView.layoutIfRequested();
    headerView.layoutIfRequested();
    contentWrapper.layoutIfRequested();
  }

  public void cancelLayout () {
    rootView.cancelLayout();
    headerView.cancelLayout();
    contentWrapper.cancelLayout();
  }

  private static final int FINISH_NAVIGATION = 1;
  private static final int FINISH_PREVIEW = 2;
  private static final int FINISH_PREVIEW_FORCE = 3;

  private void finishTransaction (int mode) {
    // XGram M3E: a tab switch's fade-through left one of its screens at 0 (a warm tab screen is shown again later)
    final ViewController<?> xgramThroughLeft = xgramTabSwitch ? currentLeft : null, xgramThroughRight = xgramTabSwitch ? currentRight : null;
    xgramEnd(mode);
    completeNextLayout();

    preventLayout();
    ViewController<?> current = getStack().getPrevious();
    removeFadeView();

    if (Views.HARDWARE_LAYER_ENABLED) {
      setLayerType(View.LAYER_TYPE_NONE, currentLeft, currentRight);
    }

    switch (mode) {
      case FINISH_NAVIGATION: {
        headerView.applyPreview(current);
        if (current != null && current.usePopupMode()) {
          applyPopupMode(current);
        }
        processor.setPrevAsCurrent();
        break;
      }
      case FINISH_PREVIEW: {
        headerView.clearPreview();
        final ViewController<?> previous = getStack().getCurrent();
        if (previous != null) {
          previous.onFocus();
        }
        processor.removePrevious(current);
        break;
      }
      case FINISH_PREVIEW_FORCE: {
        clearPreview();
        processor.removePrevious(current);
        break;
      }
    }
    if (xgramThroughLeft != null && !xgramThroughLeft.isDestroyed()) {
      xgramThroughLeft.getValue().setAlpha(1f);
    }
    if (xgramThroughRight != null && !xgramThroughRight.isDestroyed()) {
      xgramThroughRight.getValue().setAlpha(1f);
    }

    layoutIfRequested();
    headerView.getFilling().setRestorePixels(false, 0f, 0); // XGram: from the music player to its lyrics, the strip stayed and cut the mini player short

    currentLeft = null;
    currentRight = null;

    leftWrap = null;
    rightWrap = null;

    updateHackyViews();
    xgramCheckFloatingButton();
  }

  // XGram M3E: the floating navigation toolbar's tab pager (XgramNavToolbar#beginTabDrag): a finger drags from one tab's
  // screen to the next one's, the two side by side as the chat list's pages, the app bar following (Telegram X's
  // horizontal header transition, no Expressive card or shared axis); released, it settles on either one as the pager
  // does. To a tab screen it is a push, rebased as a tab switch's (the stack becomes [chat list, tab screen]); back to the
  // chat list below the tab screen it is a pop. The target comes in from the side its tab is on.

  private boolean xgramPager, xgramPagerForward, xgramPagerMirror;
  private float xgramPagerProgress;
  @Nullable private ViewController<?> xgramPagerTarget;
  @Nullable private ValueAnimator xgramPagerAnimator;

  /**
   * Starts a tab drag to {@code target}: a tab screen to push, or the chat list right below the screen on top (a pop).
   * {@code toRight}: its tab is right of the current one. False: not now (nothing changed).
   */
  public boolean xgramBeginTabDrag (@NonNull ViewController<?> target, boolean toRight) {
    xgramFlushPendingDestroys(); // popped screens waiting for their destroy go first
    if (isAnimating || isDestroyed || xgramPager || target.isDestroyed() || rootView.getMeasuredWidth() <= 0) {
      return false;
    }
    final NavigationStack stack = getStack();
    final ViewController<?> current = stack.getCurrent();
    if (current == null || current == target || current.usePopupMode() || target.usePopupMode()) {
      return false;
    }
    final boolean back = stack.getPrevious() == target;
    if (!back && stack.indexOf(target) != -1) {
      return false;
    }
    hideContextualPopups();
    clearStackLock();
    setIsAnimating(true);
    xgramPager = true;
    xgramPagerForward = !back;
    xgramPagerMirror = back ? toRight : !toRight; // a push comes in from the right, a pop from the left: mirrored to the tab's side
    xgramPagerTarget = target;
    xgramPagerProgress = 0f;
    xgramRequestedMode = XgramNavMotion.MODE_NONE;
    target.getValue();
    if (back) {
      prepareFactorAnimation(target, current, false, TRANSLATION_HORIZONTAL, PredictiveGesture.NONE);
    } else {
      stack.push(target, true); // as a tab switch pushes it: rebased with the chat list kept once it lands
      prepareFactorAnimation(current, target, true, TRANSLATION_HORIZONTAL, PredictiveGesture.NONE);
    }
    translationFactor = -1f; // the pager's own places now (the preparation put a back preview's offset on the screen below)
    xgramPagerApply(0f);
    return true;
  }

  /** The finger moved: {@code progress} of the way to the target (0 as it was, 1 the target on screen). */
  public void xgramSetTabDragProgress (float progress) {
    if (xgramPager && xgramPagerAnimator == null) {
      xgramPagerApply(progress);
    }
  }

  /**
   * XGram: Glide pulled past the bar's first or last tab: the tab screen on top gives way by {@code px}, over its own page
   * colour. 0: in place. Nothing while screens move (the move places them).
   */
  public void xgramPullTab (float px, int pageColor) {
    final ViewController<?> current = getStack().getCurrent();
    if (isAnimating || isDestroyed || current == null) {
      return;
    }
    if (xgramNav != null) {
      xgramNav.setFadeBackdrop(px != 0f ? pageColor : 0);
    }
    current.getValue().setTranslationX(px);
  }

  /** XGram: the back card's scrim over the navigation toolbar too, which is drawn on the previous screen now. */
  public void xgramRaiseBackScrim () {
    if (xgramNav != null) {
      xgramNav.raiseScrim();
    }
  }

  /** How far the tab drag is (0 none, or not dragging), for the toolbar's pill. */
  public float xgramTabDragProgress () {
    return xgramPager ? xgramPagerProgress : 0f;
  }

  /** Released: settles on the target ({@code commit}) or back, {@code velocity} (px/s) shortening the settle. */
  public void xgramEndTabDrag (boolean commit, float velocity) {
    if (!xgramPager || xgramPagerAnimator != null) {
      return;
    }
    final float distance = Math.abs((commit ? 1f : 0f) - xgramPagerProgress) * currentWidth;
    xgramSettleTabDrag(commit, calculateDropDuration(distance, Math.abs(velocity), MAXIMUM_DROP_DURATION + 80, MINIMUM_DROP_DURATION + 60), AnimatorUtils.DECELERATE_INTERPOLATOR, false);
  }

  /** A tap on a tab with Glide on: from {@link #xgramBeginTabDrag} all the way to the target with no finger, on a spring. */
  public void xgramGlideTabDrag () {
    if (xgramPager && xgramPagerAnimator == null) {
      xgramSettleTabDrag(true, XgramMotion.duration(XgramExpressive.STD_SPATIAL_DEFAULT), XgramMotion.interpolator(XgramExpressive.STD_SPATIAL_DEFAULT), true);
    }
  }

  /** {@code afterLayout}: the target may be a screen just made; the motion starts once it is laid out. */
  private void xgramSettleTabDrag (boolean commit, long duration, android.view.animation.Interpolator interpolator, boolean afterLayout) {
    final float from = xgramPagerProgress, to = commit ? 1f : 0f;
    if (from == to || !isAttachedToWindow) {
      xgramPagerApply(to);
      xgramFinishTabDrag(commit);
      return;
    }
    final ValueAnimator animator = AnimatorUtils.simpleValueAnimator();
    animator.addUpdateListener(animation -> xgramPagerApply(from + (to - from) * AnimatorUtils.getFraction(animation)));
    animator.setInterpolator(interpolator);
    animator.setDuration(duration);
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        xgramFinishTabDrag(commit);
      }
    });
    xgramPagerAnimator = animator;
    if (afterLayout && xgramPagerTarget != null) {
      AnimatorUtils.startAnimator(xgramPagerTarget.getValue(), animator);
    } else {
      animator.start();
    }
  }

  private void xgramPagerApply (float progress) {
    xgramPagerProgress = MathUtils.clamp(progress);
    setFactor(xgramPagerForward ? 1f - xgramPagerProgress : xgramPagerProgress);
  }

  private void xgramFinishTabDrag (boolean commit) {
    xgramPagerAnimator = null;
    if (!xgramPager) {
      return;
    }
    final ViewController<?> target = xgramPagerTarget;
    final boolean forward = xgramPagerForward;
    xgramPagerTarget = null;
    if (!forward) {
      // A pop: Telegram X's swipe back's ends (the screen on top leaves, or the chat list goes back under it)
      final ViewController<?> top = currentRight;
      finishTransaction(commit ? FINISH_NAVIGATION : FINISH_PREVIEW);
      if (!commit && top != null && !top.isDestroyed()) {
        top.getValue().setTranslationX(0f);
      }
    } else if (commit) {
      // As a tab switch lands: rebased, the chat list kept below the new tab screen
      xgramEnd(FINISH_NAVIGATION);
      removeFadeView();
      headerView.applyPreview(target);
      processor.rebaseStack(target, true);
      completeNextLayout();
      if (Views.HARDWARE_LAYER_ENABLED) {
        setLayerType(View.LAYER_TYPE_NONE, currentLeft, currentRight);
      }
      updateHackyViews();
      xgramCheckFloatingButton();
    } else {
      // Back where it started: the target leaves the stack and the screen, the screen on top as it was
      final ViewController<?> from = currentLeft;
      xgramEnd(FINISH_PREVIEW);
      completeNextLayout();
      removeFadeView();
      if (Views.HARDWARE_LAYER_ENABLED) {
        setLayerType(View.LAYER_TYPE_NONE, currentLeft, currentRight);
      }
      // Off the stack first: the app bar restores itself from the screen on top (the one that stays)
      if (target != null && getStack().getCurrent() == target) {
        getStack().removeLast();
      }
      headerView.clearPreview();
      if (target != null) {
        removeChildWrapper(target);
        if (!target.isDestroyed() && !target.xgramKeepsWarm()) {
          xgramDestroyAfterFrame(target);
        }
      }
      if (from != null && !from.isDestroyed()) {
        from.getValue().setTranslationX(0f);
        from.onFocus();
      }
      currentLeft = null;
      currentRight = null;
      leftWrap = null;
      rightWrap = null;
      processor.clearAnimationDelayed();
      updateHackyViews();
      xgramCheckFloatingButton();
    }
    xgramPager = false;
  }

  void applyPreview (float velocity) {
    if (isAnimating && getStack().getCurrentIndex() > 0) {
      if (translationMode == TRANSLATION_VERTICAL) {
        translationFactor = lastTranslation / currentHeight;
      } else {
        translationFactor = lastTranslation / currentWidth;
      }

      if (xgramNav != null && xgramNav.isActive()) {
        xgramRelease(true, velocity);
        return;
      }

      ValueAnimator animator;

      final float startFactor = getFactor();
      final float diffFactor = 1f - startFactor;
      animator = AnimatorUtils.simpleValueAnimator();
      animator.addUpdateListener(animation -> setFactor(startFactor + diffFactor * AnimatorUtils.getFraction(animation)));
      animator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
      animator.addListener(new AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (Animator animation) {
          finishTransaction(FINISH_NAVIGATION);
        }
      });

      if (translationMode == TRANSLATION_VERTICAL) {
        animator.setDuration(calculateDropDuration(currentHeight - lastTranslation, velocity, MAXIMUM_VERTICAL_DROP_DURATION, MINIMUM_VERTICAL_DROP_DURATION));
      } else {
        animator.setDuration(calculateDropDuration(currentWidth - lastTranslation, velocity, MAXIMUM_DROP_DURATION, MINIMUM_DROP_DURATION));
      }
      startDrop(animator);
    }
  }

  private float translationFactor;

  public void setFactor (float factor) {
    if (this.translationFactor == factor) return;

    if (xgramNav != null && xgramNav.isActive()) {
      xgramSetFactor(factor);
      return;
    }

    factor = MathUtils.clamp(factor);

    this.translationFactor = factor;

    float px;
    if (translationMode == TRANSLATION_VERTICAL) {
      px = Math.round(currentHeight * factor);
    } else {
      px = currentWidth * factor;
    }

    lastTranslation = px;

    switch (translationMode) {
      case TRANSLATION_FADE: {
        headerView.setTranslation(factor);
        if (xgramTabSwitch) {
          // XGram M3E: fade-through: the screen that leaves is gone by FADE_THRESHOLD, the new one comes in as it goes
          float p = translatingForward ? 1f - factor : factor;
          float outAlpha = XgramNavMotion.outAlpha(p), inAlpha = XgramNavMotion.throughInAlpha(p);
          leftWrap.setAlpha(translatingForward ? outAlpha : inAlpha);
          rightWrap.setAlpha(translatingForward ? inAlpha : outAlpha);
        } else {
          rightWrap.setAlpha(1f - factor);
        }

        break;
      }
      case TRANSLATION_HORIZONTAL: {
        headerView.setTranslation(factor);
        if (xgramPager) {
          // XGram M3E: the tab pager: the two screens side by side, as the chat list's pages (no parallax, no dim)
          final float leftTx = px - currentWidth;
          final boolean mirror = needRtl();
          rightWrap.setTranslationX(mirror ? -px : px);
          currentRight.onTranslationChanged(mirror ? -px : px);
          leftWrap.setTranslationX(mirror ? -leftTx : leftTx);
          currentLeft.onTranslationChanged(mirror ? -leftTx : leftTx);
          if (USE_PREVIEW_FADE) {
            fadeView.setAlpha(0f);
          }
          if (DROP_SHADOW_ENABLED) {
            shadowView.setAlpha(0f);
          }
          break;
        }
        factor = 1f - factor;

        float px2 = factor * currentPrevWidth;

        if (needRtl()) {
          rightWrap.setTranslationX(-px);
          currentRight.onTranslationChanged(-px);

          if (USE_PREVIEW_TRANSLATION) {
            currentLeft.getValue().setTranslationX(-px2);
            currentLeft.onTranslationChanged(-px2);
          }
        } else {
          rightWrap.setTranslationX(px);
          currentRight.onTranslationChanged(px);

          if (USE_PREVIEW_TRANSLATION) {
            currentLeft.getValue().setTranslationX(px2);
            currentLeft.onTranslationChanged(px2);
          }
        }

        if (currentLeft.usePopupMode()) {
          headerView.getFilling().restorePixels(-px2);
        }

        if (USE_PREVIEW_FADE) {
          if (!currentLeft.usePopupMode()) {
            fadeView.setAlpha(factor * PREVIEW_FADE_CHANGE_FACTOR);
          }
        }

        if (DROP_SHADOW_ENABLED) {
          //noinspection ResourceType
          shadowView.setTranslationX(needRtl() ? -px + currentWidth : px - Size.getNavigationShadowSize());
          shadowView.setAlpha(.65f + .45f * factor);
        }


        break;
      }
      case TRANSLATION_VERTICAL: {
        rightWrap.setTranslationY(px);

        if (USE_PREVIEW_FADE) {
          if (!currentLeft.usePopupMode()) {
            fadeView.setAlpha((1f - factor) * PREVIEW_FADE_CHANGE_FACTOR);
          }
        }

        if (DROP_SHADOW_ENABLED) {
          shadowTop.setTranslationY(px - Size.getNavigationShadowvertSize());
          shadowTop.setAlpha(1f);
        }

        headerView.getFilling().collapseFilling(px);
        if (px < fromHeaderHeight + HeaderView.getTopOffset()) {
          if (currentRight.getPopupRestoreColor() == 0xff000000) { // FIXME: 01/09/15 find out why really this line appears
            leftWrap.setAlpha(0f);
          }
          headerView.setTranslation(lastHeaderFactor = px / (fromHeaderHeight + HeaderView.getTopOffset()));
        } else if (lastHeaderFactor != 1f) {
          leftWrap.setAlpha(1f);
          lastHeaderFactor = 1f;
          headerView.setTranslation(1f);
        }

        // currentRight.applyCustomAnimations(1f - factor);

        break;
      }
    }

    updateHackyViews();
  }

  private void updateHackyViews () {
    ((BaseActivity) context).updateHackyOverlaysPositions();
    if (xgramBarListener != null) {
      xgramBarListener.onXgramNavigationFrame(); // XGram M3E: the toolbar moves with its tab screen
    }
  }

  public int getTotalTranslate () {
    return rootView.getMeasuredWidth();
  }

  public int getHorizontalTranslate () {
    if (xgramNav != null && xgramNav.isActive()) {
      return (int) xgramNav.getRightTx();
    }
    if (isAnimating && translationMode == TRANSLATION_HORIZONTAL) {
      return (int) ((float) rootView.getMeasuredWidth() * translationFactor);
    }
    return 0;
  }

  public float getFadeAlpha () {
    return isAnimating && translationMode == TRANSLATION_FADE ? 1f - lastTranslation : 1f;
  }

  public float getFactor () {
    return translationFactor;
  }

  final void translatePreview (float px) {
    if (isAnimating) {
      lastMoveTime = AnimationUtils.currentAnimationTimeMillis();
      if (needRtl() && translationMode == TRANSLATION_HORIZONTAL) {
        setFactor(-px / currentWidth);
      } else {
        setFactor(px / currentWidth);
      }
    }
  }

  @Override
  public boolean onSystemBackStarted (@NonNull BackEventCompat backEvent) {
    ViewController<?> xgramCurrent = getCurrentStackItem();
    if (xgramCurrent != null && xgramCurrent.xgramIsBarTab()) {
      return false; // XGram M3E: a tab screen of the floating navigation toolbar fades back to the chat list (no card)
    }
    if (swipeNavigationEnabled()) {
      if (openPreviewImpl(backEvent.getTouchY(), false, backEvent.getSwipeEdge() == BackEventCompat.EDGE_RIGHT ? PredictiveGesture.BACK_FROM_RIGHT_EDGE : PredictiveGesture.BACK_FROM_LEFT_EDGE)) {
        setFactor(backEvent.getProgress());
        return true;
      }
    }
    return false;
  }

  @Override
  public void onSystemBackProgressed (@NonNull BackEventCompat backEvent) {
    if (xgramPullRunning()) {
      return; // XGram: the pull to the next channel is a push: no back gesture drives it
    }
    if (isAnimating) {
      lastMoveTime = AnimationUtils.currentAnimationTimeMillis();
      if (xgramNav != null && xgramNav.isActive() && !xgramNav.isReleased()) {
        xgramNav.setTouchY(backEvent.getTouchY());
        xgramNav.apply(backEvent.getProgress());
      }
      setFactor(backEvent.getProgress());
    }
  }

  @Override
  public void onSystemBackCancelled () {
    if (xgramPullRunning()) {
      return; // XGram: see onSystemBackProgressed
    }
    if (isAnimating) {
      closePreview(0f);
    }
  }

  @Override
  public boolean onSystemBackPressed () {
    if (xgramPullRunning()) {
      return true; // XGram: Back during the pull to the next channel's move is ignored
    }
    if (isAnimating) {
      applyPreview(0f);
      return true;
    }
    return false;
  }

  public final void configurationChanged (Configuration newConfig) {
    for (ViewController<?> controller : getStack().getAll()) {
      controller.onConfigurationChanged(newConfig);
    }
  }

  private Object actionMode;

  public void setActionMode (Object mode) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
      actionMode = mode;
    }
  }

  /*// Instance state

  private static final String KEY_STACK_SIZE = "_n_sz_";
  private static final String KEY_STACK_ITEM_ID = "_n_sid_";

  public void saveInstanceState (Bundle out) {
    NavigationStack stack = getStack();
    int stackSize = stack.size();

    out.putInt(KEY_STACK_SIZE, stackSize);

    if (stackSize > 1) {
      for (int i = 0; i < stackSize; i++) {
        ViewController c;
        c = stack.get(i);
        if (c == null) {
          throw new RuntimeException("Error saving stack: stack.get is null");
        }
        out.putInt(KEY_STACK_ITEM_ID + i, c.getId());
        c.onSaveInstanceState(i, out);
      }
    }
  }

  public int restoreStackSize (Bundle in) {
    return in.getInt(KEY_STACK_SIZE, 0);
  }

  public int restoreStackItemId (Bundle in, int id) {
    return in.getInt(KEY_STACK_ITEM_ID + id, 0);
  }

  public boolean restoreStackItem (int id, ViewController c, Bundle in) {
    return c.onRestoreInstanceState(id, in);
  }*/

  // Utils

  public static int calculateDropDuration (float length, float velocity, int max, int min) {
    return velocity <= 0 ? max : Math.min(Math.max(Math.round(length / (velocity / 1000f)), min), max);
  }

  // Language handling

  /*@Override
  public void onRtlChange (boolean isRtl) {
    for (ViewController controller : getStack().getAll()) {
      controller.onRtlChange(isRtl);
    }
    if (shadowView != null) {
      if (isRtl) {
        shadowView.setSimpleRightShadow(false);
      } else {
        shadowView.setSimpleLeftShadow(false);
      }
    }
    DrawerController drawer = UI.getDrawer(context);
    if (drawer != null) {
      drawer.onRtlChange(isRtl);
    }
  }*/

  @Override
  public void onLanguagePackEvent (int event, int arg1) {
    boolean directionChanged = Lang.hasDirectionChanged(event, arg1);

    if (directionChanged) {
      if (Views.setGravity(floatingButton, Gravity.TOP | (Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT)))
        Views.updateLayoutParams(floatingButton);
      checkShadowDirection();
    }

    if (headerView != null) {
      headerView.onLanguagePackEvent(event, arg1);
    }
    // TODO more
  }

  private int bottomInset, bottomInsetWithoutIme;

  public void applyBottomInset (ViewController<?> controller) {
    if (controller.supportsBottomInset()) {
      // XGram M3E: a tab screen of the floating navigation toolbar keeps its last row clear of it (not while the
      // keyboard is up: the toolbar steps aside then)
      int room = xgramBarListener != null ? xgramBarListener.xgramBottomRoom(controller) : 0;
      if (room <= 0) {
        controller.setBottomInset(bottomInset, bottomInsetWithoutIme);
      } else if (bottomInset > bottomInsetWithoutIme) {
        controller.setBottomInset(bottomInset, bottomInsetWithoutIme + room);
      } else {
        controller.setBottomInset(bottomInset + room, bottomInsetWithoutIme + room);
      }
    } else {
      View view = controller.getValue();
      Views.setPaddingBottom(view, bottomInset);
    }
  }

  private void setBottomInset (int bottomInset, int bottomInsetWithoutIme) {
    if (this.bottomInset != bottomInset || this.bottomInsetWithoutIme != bottomInsetWithoutIme) {
      this.bottomInset = bottomInset;
      this.bottomInsetWithoutIme = bottomInsetWithoutIme;
      if (xgramBarListener != null) {
        xgramBarListener.onXgramInsets(bottomInset, bottomInsetWithoutIme); // XGram M3E: before the screens take them
      }
      if (childWrappers != null) {
        for (ViewController<?> controller : childWrappers) {
          applyBottomInset(controller);
        }
      }
    }
  }

  public void dispatchSystemInsets (View child, ViewGroup.MarginLayoutParams layoutParams, Rect legacyInsets, Rect systemInsets, Rect systemInsetWithoutIme) {
    Views.setMargins(layoutParams, legacyInsets.left, legacyInsets.top, legacyInsets.right, 0);
    setBottomInset(systemInsets.bottom, systemInsetWithoutIme.bottom);
  }
}
