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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.widget.PopupLayout;

/**
 * Frosted bars (Appearance, off at first): floating Material 3 Expressive bars, menus and round buttons show what is behind them,
 * blurred, under a thin coat of their own colour, instead of a solid one. What Compose 1.14 brought as
 * {@code Modifier.backdropBlur} and Android 17 QPR2 as {@code RenderNode.setBackdropRenderEffect}, for XGram's views and
 * from Android 12 on.
 * <p>
 * How: before each frame of the window, the views drawn before the bar are recorded into a RenderNode of the bar's own
 * size (and the blur's reach around it), the node is blurred, and the bar draws it cut to its shape. The views' own
 * display lists are reused, so a frame costs drawing that strip once more, and the blur. Nobody can see small details under
 * that much blur, so the strip is recorded at a quarter of its size ({@link #shrinkFor}): a sixteenth of the pixels to paint
 * and to blur. Nothing runs while the screen rests. With the battery saver on the bars are solid.
 */
public final class XgramFrost {
  private XgramFrost () { }

  /**
   * How far the blur reaches, and how much of the bar's colour lies over it: as Android's own blurred panels
   * (surface_effect_1: 54%), the same in light and dark.
   */
  private static final float BLUR_DP = 20f, COAT = .54f;
  /** The same for a menu: rows of text, in red too, over whatever picture is behind it. */
  private static final float MENU_COAT = .76f;
  /** For one that stands out against the page, dark on a light page or light on a dark one: less turned it mid-grey. */
  private static final float INVERSE_COAT = .9f;
  /** For a whole sheet: over a dark picture a light one with less was a grey fog, with dark lines between its cards. */
  private static final float SHEET_COAT = .64f, LIGHT_SHEET_COAT = .76f;

  /** How Android turns a blur's radius into its spread (sigma), so that a smaller picture gets just the same blur. */
  private static final float SIGMA_SCALE = .57735f;

  private static float sigmaOf (float radius) {
    return radius * SIGMA_SCALE + .5f;
  }

  /**
   * How many times smaller what is behind a bar is recorded, for a blur of {@code radius}: as long as the blur still spreads
   * over 4 pixels of the small picture, it can't be told from one of the full size. Hardly any blur (a menu that begins to
   * open): full size.
   */
  private static int shrinkFor (float radius) {
    final float sigma = sigmaOf(radius);
    return radius < 1f ? 1 : sigma >= 16f ? 4 : sigma >= 8f ? 2 : 1;
  }

  private static RenderEffect blurOf (float radius, int shrink) {
    final float r = shrink == 1 ? radius : (sigmaOf(radius) / shrink - .5f) / SIGMA_SCALE;
    return RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP);
  }

  /** For testing ({@code xgram_test_keyboard}): how often glass was recorded, and how long that took. */
  static long testRecords, testNanos;

  /** What was recorded since the last time it was asked. */
  public static String testReport () {
    final String report = testRecords + " panes in " + testNanos / 1000L + " us";
    testRecords = testNanos = 0L;
    return report;
  }

  public static boolean isAvailable () {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && XgramExpressive.isEnabled();
  }

  public static boolean on (Context context) {
    return isAvailable() && XgramSettings.instance().frostedBars() && !isPowerSaving();
  }

  private static long powerCheckedAt;
  private static boolean powerSaving;

  /** Asked every few seconds at most: this runs on every frame. */
  public static boolean isPowerSaving () {
    final long now = SystemClock.uptimeMillis();
    if (powerCheckedAt == 0 || now - powerCheckedAt > 4000L) {
      powerCheckedAt = now;
      boolean saving = false;
      try {
        final PowerManager power = (PowerManager) org.thunderdog.challegram.unsorted.AppContext.get().getSystemService(Context.POWER_SERVICE);
        saving = power != null && power.isPowerSaveMode();
      } catch (Throwable ignored) { }
      powerSaving = saving;
    }
    return powerSaving;
  }

  /**
   * Fades a menu's card in or out ({@code alpha} 0..1). A see-through one is not faded as a whole: the sharp page showed
   * through it next to the blurred one. Its glass is there from the start and comes in by its blur and its colour, from
   * nothing to all of it, and what is on the card fades in on it.
   */
  public static void fade (@NonNull View v, float alpha) {
    fade(v, alpha, 0f);
  }

  /** {@code dim}: how dark the popup's scrim is over the page right now. */
  public static void fade (@NonNull View v, float alpha, float dim) {
    final Panel panel = panelOf(v.getBackground());
    final boolean was = v.getTag(R.id.xgram_frost_fade) != null;
    if (panel != null && panel.isGlass()) {
      if (!was) {
        v.setTag(R.id.xgram_frost_fade, Boolean.TRUE);
      }
      v.setAlpha(alpha > 0f ? 1f : 0f);
      panel.setReveal(alpha);
      panel.setDim(dim);
      fadeContent(v, alpha);
      v.invalidateOutline(); // its shadow comes in with it
      return;
    }
    if (was) {
      v.setTag(R.id.xgram_frost_fade, null);
      if (panel != null) {
        panel.setReveal(1f);
      }
      fadeContent(v, 1f);
      v.invalidateOutline();
    }
    v.setAlpha(alpha);
  }

  /** How much of {@code v} is there while its see-through background comes in: for what the view itself draws on it. */
  public static float reveal (@NonNull View v) {
    final Panel panel = v.getTag(R.id.xgram_frost_fade) != null ? panelOf(v.getBackground()) : null;
    return panel != null ? panel.reveal() : 1f;
  }

  /** {@code v}'s background is see-through now. */
  public static boolean isGlass (@NonNull View v) {
    final Panel panel = panelOf(v.getBackground());
    return panel != null && panel.isGlass();
  }

  /**
   * Whether a popup of {@code activity} belongs among the activity's own views: only there a see-through one has the page
   * behind it. Over a sheet or the media viewer (windows of their own) it would open under them.
   */
  public static boolean opensInPage (@NonNull org.thunderdog.challegram.BaseActivity activity) {
    return on(activity) && !activity.xgramHasWindowPopup(false);
  }

  /**
   * A sheet with Frosted bars on opens among the page's own views, or there is nothing to see through it. Not over the
   * keyboard or a round video in the corner: only a window of its own lies over those.
   */
  public static void openSheetInPage (@NonNull PopupLayout popup, @NonNull org.thunderdog.challegram.BaseActivity activity) {
    if (!activity.isKeyboardVisible() && activity.getRoundVideoController().getPipParentView() == null && opensInPage(activity)) {
      popup.xgramSetSheetInRoot();
    }
  }

  /**
   * The background of a whole sheet, for the view that draws it: with Frosted bars on the page shines through it, and
   * through its cards ({@link #onSheet}).
   */
  public static final class Sheet {
    /** What is behind a sheet that rests is looked at this often: its blur covers much of the screen. */
    private static final long CALM = 100L;

    private final View cards;
    private final @Nullable Panel panel;
    private final RectF place = new RectF();
    private @Nullable Paint footPaint;
    private int footColor;
    private float footBottom, footHeight;

    /** {@code view} draws it; its cards are somewhere in {@code cards}. */
    public Sheet (@NonNull View view, @NonNull View cards) {
      this.cards = cards;
      this.panel = isAvailable() ? new Panel(view).at(out -> {
        out.set(place);
        return !place.isEmpty();
      }).calm(CALM) : null;
    }

    /**
     * Draws {@code shape} ({@code bounds} around it). {@code share}: 1, and down to 0 where the sheet is a full page by
     * now. Its last {@code foot} px are solid at {@code bottom}, where a solid bar goes on. False: the caller draws a
     * solid one.
     */
    public boolean draw (@NonNull Canvas c, @NonNull Path shape, @NonNull RectF bounds, @ColorInt int color, float share, float bottom, float foot) {
      place.set(bounds);
      boolean glass = panel != null && share > 0f;
      if (glass) {
        panel.setSolid(1f - share);
        glass = panel.draw(c, shape, bounds, color);
      }
      if (setSheet(cards, glass ? share : 0f)) {
        invalidateCards(cards, 5);
      }
      if (glass && foot > 0f) {
        if (footPaint == null || footColor != color || footBottom != bottom || footHeight != foot) {
          footColor = color;
          footBottom = bottom;
          footHeight = foot;
          if (footPaint == null) {
            footPaint = new Paint();
          }
          footPaint.setShader(new android.graphics.LinearGradient(0f, bottom - foot, 0f, bottom, color & 0x00ffffff, color, Shader.TileMode.CLAMP));
        }
        c.drawRect(bounds.left, Math.max(bounds.top + Screen.dp(XgramExpressive.CORNER_XL), bottom - foot), bounds.right, bounds.bottom, footPaint);
      }
      return glass;
    }

    private static void invalidateCards (View view, int depth) {
      view.invalidate();
      if (depth > 0 && view instanceof ViewGroup) {
        final ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
          invalidateCards(group.getChildAt(i), depth - 1);
        }
      }
    }
  }

  private static void fadeContent (View v, float alpha) {
    if (v instanceof ViewGroup) {
      final ViewGroup group = (ViewGroup) v;
      for (int i = 0; i < group.getChildCount(); i++) {
        group.getChildAt(i).setAlpha(alpha);
      }
    }
  }

  private static @Nullable java.lang.reflect.Method drawChild;
  private static boolean noDrawChild;

  /**
   * {@code child} as {@code parent} draws it: its finished drawing, made again only when the view has changed. With
   * {@code View.draw} a view draws itself anew each time, so a chat's list did on every frame, and what it found to do
   * while it drew asked for the next frame: no chat ever came to rest with Frosted bars on. False: it can't be had.
   */
  private static boolean drawChild (@NonNull ViewGroup parent, @NonNull View child, @NonNull Canvas c) {
    if (noDrawChild) {
      return false;
    }
    try {
      if (drawChild == null) {
        drawChild = ViewGroup.class.getDeclaredMethod("drawChild", Canvas.class, View.class, long.class); // protected, so part of the SDK
        drawChild.setAccessible(true);
      }
      drawChild.invoke(parent, c, child, parent.getDrawingTime());
      return true;
    } catch (ReflectiveOperationException e) {
      noDrawChild = true;
      return false;
    }
  }

  private static @Nullable Panel panelOf (@Nullable Drawable background) {
    if (background instanceof android.graphics.drawable.InsetDrawable) {
      background = ((android.graphics.drawable.InsetDrawable) background).getDrawable();
    }
    return background instanceof XgramExpressive.MorphDrawable ? ((XgramExpressive.MorphDrawable) background).frost() : null;
  }

  /** A card on a see-through sheet: this much again of its own colour, so that text on it reads as well as in a menu. */
  private static final float TILE_COAT = .45f;

  /**
   * {@code v} is a page on a see-through sheet ({@code share} 1; 0: a solid one, as anywhere): its cards let the sheet
   * shine through ({@link #onSheet}). True when that changed: they have to be drawn again.
   */
  public static boolean setSheet (@NonNull View v, float share) {
    final Object was = v.getTag(R.id.xgram_frost_sheet);
    if (share == (was instanceof Float ? (Float) was : 0f)) {
      return false;
    }
    v.setTag(R.id.xgram_frost_sheet, share > 0f ? share : null);
    return true;
  }

  /** The colour of a card in {@code v}: {@code color} itself, or on a see-through sheet as much of it as lets that be seen. */
  @ColorInt
  public static int onSheet (@Nullable View v, @ColorInt int color) {
    if (!isAvailable()) {
      return color;
    }
    for (int i = 0; v != null && i < 14; i++) {
      final Object share = v.getTag(R.id.xgram_frost_sheet);
      if (share instanceof Float) {
        final float coat = 1f - (1f - TILE_COAT) * (Float) share;
        return XgramExpressive.withAlpha(Panel.overPage(color, XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_LOW), coat), coat);
      }
      v = v.getParent() instanceof View ? (View) v.getParent() : null;
    }
    return color;
  }

  /** {@link #onSheet(View, int)} for a card's background, also one inside a ripple. */
  @ColorInt
  static int onSheet (@NonNull Drawable card, @ColorInt int color) {
    Drawable.Callback in = card.getCallback();
    while (in instanceof Drawable) {
      in = ((Drawable) in).getCallback();
    }
    return in instanceof View ? onSheet((View) in, color) : color;
  }

  /** A view that draws a see-through background itself, under its children: what floats over them has it behind it too. */
  public interface Backdrop {
    void drawBackdrop (@NonNull Canvas c);
  }

  /** Where a background that moves by itself will be in the frame to come, in its view's coordinates. False: it isn't there. */
  public interface Place {
    boolean at (@NonNull RectF out);
  }

  /** A page the bar is drawn into for a while, by hand, while its own view waits elsewhere (XgramNavToolbar.Carried). */
  public interface Host {
    ViewGroup page ();
    /** From the page's coordinates to those of the bar's view, as it is drawn there. */
    void toView (android.graphics.Matrix out);
  }

  /**
   * What lies behind the bars of a page, out of focus already: the light of an opened photo (XgramEditorAmbient). They draw
   * it as it is. Recording and blurring the page for each of them, on every frame in which something moved, took most of
   * the time of those frames.
   */
  public interface Still {
    /** Another number each time there is another picture to draw. 0: there is none, the bars look at the page itself. */
    int version ();
    /** Its {@code part} (in the page's coordinates), for a page of this size. */
    void draw (@NonNull Canvas c, int width, int height, @NonNull RectF part);
  }

  /** For the bars over {@code page}'s content ({@link Panel#overMedia}). Null: they look at what is behind them again. */
  public static void setStill (@NonNull View page, @Nullable Still still) {
    page.setTag(R.id.xgram_frost_still, still);
    page.invalidate();
  }

  /** One bar: its view, and what lies behind it. */
  public static final class Panel implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private final View view;
    /**
     * What the bar draws: a RenderNode (Android 10+; an Object for the class loading of older ones) that holds the blurred
     * one, which is new for every recording. A blurred node is a layer, and one that is recorded again only redraws the
     * part of its layer the renderer counts as changed: while the list scrolled the glass kept an old picture, with a
     * strip of the new one at its edge.
     */
    private @Nullable Object node;
    /** The blurred one of the recording before, and where it lay ({@link #isLayered}). */
    private @Nullable Object last;
    private float lastLeft, lastTop;
    private int lastShrink = 1;
    private @Nullable RenderEffect blur;
    private float blurPx;
    private final RectF box = new RectF(); // the bar, in the view's coordinates, as it was drawn last
    private final int[] viewAt = new int[2];
    private final android.graphics.Matrix pageToView = new android.graphics.Matrix(), screenToView = new android.graphics.Matrix();
    private float recordedLeft, recordedTop; // where the node lies in the view
    private boolean listening, recorded, nothingBehind;
    private @Nullable ViewTreeObserver observer;
    private final Paint coat = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean menu, inside;
    private float reveal = 1f;
    private final RectF recordedBox = new RectF();

    /** How much of the glass is there ({@link #fade}): 0 nothing, the page as it is; 1 all of its blur and colour. */
    public void setReveal (float reveal) {
      final float r = Math.max(0f, Math.min(1f, reveal));
      if (this.reveal != r) {
        this.reveal = r;
        view.invalidate();
      }
    }

    public float reveal () {
      return reveal;
    }

    private float dim;

    /** The scrim around the menu: the page seen through a glass that is only partly there is as dark as the page next to it. */
    public void setDim (float dim) {
      if (this.dim != dim) {
        this.dim = dim;
        view.invalidate();
      }
    }

    private @Nullable Place place;
    private final RectF placed = new RectF();
    private boolean wasPlaced;
    /** Where the view was on the screen, its scale too, as its glass was recorded: a sheet that shrinks with the back gesture moves over what is behind it. */
    private final android.graphics.Matrix viewMatrix = new android.graphics.Matrix(), recordedMatrix = new android.graphics.Matrix();
    private float solid;
    private long calm, recordedAt;
    /** {@link #calm} for one that lies under a sheet. The same as the sheets' own: with another they would wake each other. */
    private static final long CALM_UNDER = 100L;
    private boolean waiting;

    /** A sheet's background: asked for its place before every frame, and drawn again when it moved. */
    public Panel at (@NonNull Place place) {
      this.place = place;
      return this;
    }

    /** What is behind it is looked at again after {@code ms} at the earliest, unless it moves: for a large one, whose blur is work. */
    public Panel calm (long ms) {
      this.calm = ms;
      return this;
    }

    /** 1: as solid as without Frosted bars (a sheet that is a full page by now). */
    public void setSolid (float solid) {
      this.solid = Math.max(0f, Math.min(1f, solid));
    }

    /** The background's place in the frame to come, for one that moves by itself: what is behind it is recorded before it is drawn. */
    public void expect (@NonNull RectF bounds) {
      box.set(bounds);
    }

    /** See-through here and now: Frosted bars are on, and there is something behind it to see (or it isn't known yet). */
    public boolean isGlass () {
      return on(view.getContext()) && !nothingBehind;
    }

    /** A menu's background: more of its colour, for the text on it. */
    public Panel asMenu () {
      this.menu = true;
      return this;
    }

    /** A bar or button that may sit in a popup (the attach sheet's): it lies over the popup's own content, not over the chat behind it. */
    public Panel insidePopup () {
      this.inside = true;
      return this;
    }

    private @Nullable Backdrop behind;

    /** For a part that its view draws itself, over its own children: {@code behind} draws what lies under it, in the view's coordinates. */
    public Panel behind (@NonNull Backdrop behind) {
      this.behind = behind;
      return this;
    }

    /** It isn't drawn for now, though its view is: nothing is recorded, and it starts anew. */
    public void rest () {
      if (!box.isEmpty()) {
        box.setEmpty();
        last = null;
        recorded = nothingBehind = false;
      }
    }

    private @Nullable View over;
    private float overCoat;

    /**
     * On the media viewer or the photo editor, which are dark in every theme: what is drawn before {@code branch} (the bar's
     * view, or one of those it is in) lies behind it, and {@code coat} of its colour over that.
     */
    public Panel overMedia (@NonNull View branch, float coat) {
      this.over = branch;
      this.overCoat = coat;
      return this;
    }

    private @Nullable View under;

    /** For a part next to others in {@code branch}: what is drawn before all of them lies behind it, not the ones beside it. */
    public Panel under (@NonNull View branch) {
      this.under = branch;
      return this;
    }

    private @Nullable View stillPage;
    private final int[] stillAt = new int[2], pageAt = new int[2];
    private int stillVersion;
    private final RectF stillPart = new RectF();

    /** The picture behind it that needs no blur, if its page has one now ({@link #setStill}). */
    private @Nullable Still still () {
      if (over == null) {
        return null;
      }
      if (stillPage == null) {
        for (View v = over; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
          if (v.getTag(R.id.xgram_frost_still) instanceof Still) {
            stillPage = v;
            break;
          }
        }
      }
      final Object still = stillPage != null ? stillPage.getTag(R.id.xgram_frost_still) : null;
      return still instanceof Still && ((Still) still).version() != 0 ? (Still) still : null;
    }

    /** Where the view is in the page of the picture now, in {@link #viewAt}. */
    private void locateInPage () {
      view.getLocationInWindow(viewAt);
      stillPage.getLocationInWindow(pageAt);
      viewAt[0] -= pageAt[0];
      viewAt[1] -= pageAt[1];
    }

    private void drawStill (Canvas c, Path shape, RectF bounds, @ColorInt int color, Still still) {
      nothingBehind = false;
      locateInPage();
      stillAt[0] = viewAt[0];
      stillAt[1] = viewAt[1];
      stillVersion = still.version();
      final int page = page();
      coat.setColor(page);
      c.drawPath(shape, coat);
      final int save = c.save();
      c.clipPath(shape);
      c.translate(-stillAt[0], -stillAt[1]);
      stillPart.set(bounds);
      stillPart.offset(stillAt[0], stillAt[1]);
      still.draw(c, stillPage.getWidth(), stillPage.getHeight(), stillPart);
      c.restoreToCount(save);
      coat.setColor(XgramExpressive.withAlpha(overPage(color, page, overCoat), overCoat));
      c.drawPath(shape, coat);
    }

    /** The colour of the page around it, where nothing is drawn. */
    @ColorInt
    private int page () {
      return over != null ? 0xff000000 : XgramExpressive.color(XgramExpressive.SURFACE) | 0xff000000;
    }

    private boolean withoutScrim;

    /** The dimming between the page and a side menu isn't part of what shines through: with it the menu turned gray. */
    public Panel withoutScrim () {
      this.withoutScrim = true;
      return this;
    }

    private @Nullable Runnable onRedraw;

    /** For a part of a Compose view, which keeps what it has drawn: told when it has to draw again, before the frame is. */
    public Panel onRedraw (@NonNull Runnable onRedraw) {
      this.onRedraw = onRedraw;
      return this;
    }

    private void redraw () {
      view.invalidate();
      if (onRedraw != null) {
        onRedraw.run();
      }
    }

    /** The part of the view it was made for is gone, and the view stays. */
    public void release () {
      view.removeOnAttachStateChangeListener(this);
      view.removeOnLayoutChangeListener(onLayout);
      onRedraw = null;
      onViewDetachedFromWindow(view);
    }

    private final View.OnLayoutChangeListener onLayout;

    public Panel (@NonNull View view) {
      this.view = view;
      view.addOnAttachStateChangeListener(this);
      view.addOnLayoutChangeListener(onLayout = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
        if (behind != null) {
          return; // a small part of its view: where it is, is known once it is drawn
        }
        if (!box.isEmpty() && oldR > oldL && oldB > oldT) {
          // Grown or shrunk (More opens in a menu): its background with it, already in the frame that is recorded now
          box.right += (r - l) - (oldR - oldL);
          box.bottom += (b - t) - (oldB - oldT);
        }
        if (!listening) {
          prepare(r - l, b - t);
        }
      });
    }

    @Override
    public void onViewAttachedToWindow (@NonNull View v) {
      prepare(v.getWidth(), v.getHeight()); // a menu that is used again
    }

    @Override
    public void onViewDetachedFromWindow (@NonNull View v) {
      stop();
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && node != null) {
        ((RenderNode) node).discardDisplayList();
      }
      last = null;
      recorded = nothingBehind = false;
      stillPage = null;
    }

    /** Laid out, or on the screen again: what is behind it is recorded before its first frame, which was a solid one otherwise. */
    private void prepare (int width, int height) {
      if (behind == null && width > 0 && height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && on(view.getContext())) {
        if (box.isEmpty()) {
          box.set(0f, 0f, width, height); // the bar itself says better once it is drawn
        }
        listen();
      }
    }

    private void listen () {
      if (!listening && view.isAttachedToWindow()) {
        listening = true;
        observer = view.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
      }
    }

    private void stop () {
      if (listening) {
        listening = false;
        final ViewTreeObserver live = observer != null && observer.isAlive() ? observer : view.getViewTreeObserver();
        live.removeOnPreDrawListener(this);
        observer = null;
      }
    }

    @Override
    public boolean onPreDraw () {
      if (!on(view.getContext())) {
        stop();
        redraw(); // solid from this frame on
        return true;
      }
      if (org.thunderdog.challegram.widget.RootFrameLayout.xgramIsCovered(view)) {
        return true; // an opened photo lies over it: not drawn, so nothing to look at
      }
      if (place != null) {
        final boolean isPlaced = place.at(placed);
        if (isPlaced != wasPlaced || isPlaced && !placed.equals(box)) {
          wasPlaced = isPlaced;
          if (isPlaced) {
            box.set(placed);
          }
          view.invalidate();
        }
        if (!isPlaced) {
          return true; // not there, or a solid one by now: nothing to look at
        }
      }
      final Still still = still();
      if (still != null) {
        if (recorded) { // it looked at the page until now
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && node != null) {
            ((RenderNode) node).discardDisplayList();
          }
          last = null;
          recorded = false;
        }
        if (!view.isShown() || !isSeen()) {
          return true; // not drawn now: it would ask for the next frame on every frame
        }
        locateInPage();
        final int version = still.version();
        if (viewAt[0] != stillAt[0] || viewAt[1] != stillAt[1] || stillVersion != version) {
          stillAt[0] = viewAt[0]; // asked once for each change
          stillAt[1] = viewAt[1];
          stillVersion = version;
          redraw(); // the picture stays where it is as the bar moves over it
        }
        return true;
      }
      stillVersion = 0;
      final long calm = this.calm > 0L || !recorded ? this.calm : isUnderSheet() ? CALM_UNDER : 0L;
      if (calm > 0L && recorded && recordedBox.contains(box) && SystemClock.uptimeMillis() - recordedAt < calm && !hasMoved()) {
        if (!waiting) {
          waiting = true;
          view.postDelayed(() -> {
            waiting = false;
            view.invalidate();
          }, calm);
        }
        return true;
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !box.isEmpty() && view.isShown() && isSeen()) {
        final float left = recordedLeft, top = recordedTop;
        final boolean had = recorded;
        recorded = record();
        nothingBehind = !recorded;
        // The bar already draws this node, so what was recorded shows without drawing the bar again. (Asking for that on
        // every frame would ask for the next frame too, and the screen would never rest.)
        if (recorded != had || left != recordedLeft || top != recordedTop) {
          redraw();
        }
      }
      return true;
    }

    /**
     * The side menu or a sheet lies over it: nothing scrolls down there, and it is seen dimmed or through their glass. The
     * bar and the round buttons of the page were blurred anew all the same for every frame of the menu above them.
     */
    private boolean isUnderSheet () {
      View v = view;
      while (v.getParent() instanceof ViewGroup) {
        final ViewGroup parent = (ViewGroup) v.getParent();
        if (parent.getId() == R.id.app_container || parent instanceof org.thunderdog.challegram.widget.RootFrameLayout) {
          for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            final View over = parent.getChildAt(i);
            if (over == v) {
              break;
            }
            if (over.getVisibility() == View.VISIBLE && (over instanceof org.thunderdog.challegram.navigation.DrawerContentView || over instanceof PopupLayout && ((PopupLayout) over).xgramIsSheetInRoot())) {
              return true;
            }
          }
        }
        v = parent;
      }
      return false;
    }

    private boolean hasMoved () {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return true;
      }
      viewMatrix.reset();
      view.transformMatrixToGlobal(viewMatrix);
      return !viewMatrix.equals(recordedMatrix);
    }

    /** Not faded, shrunk or moved away, itself or a view around it (a chat's round buttons wait like that): nothing to record then. */
    private boolean isSeen () {
      View v = view;
      for (int i = 0; i < 4 && v != null; i++) {
        if (v.getAlpha() <= 0f || v.getScaleX() <= 0f || v.getScaleY() <= 0f) {
          return false;
        }
        v = v.getParent() instanceof View ? (View) v.getParent() : null;
      }
      // Nor moved out of the window (the attach sheet's bar, once the sheet is pulled up)
      view.getLocationInWindow(viewAt);
      return viewAt[1] + box.top < view.getRootView().getHeight() && viewAt[1] + box.bottom > 0;
    }

    private @Nullable Host host;

    /**
     * The bar is drawn into {@code host}'s page from now on (null: in its own place again). What it was recorded over holds
     * that page, and so would hold the bar: recorded again at once, before anything can be drawn.
     */
    public void setHost (@Nullable Host host) {
      if (this.host != host) {
        this.host = host;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && recorded) {
          recorded = record();
          if (!recorded) {
            ((RenderNode) node).discardDisplayList();
          }
          view.invalidate();
        }
      }
    }

    /**
     * What is behind the bar: the views drawn before it, so the earlier siblings of the bar or of the first of its parents
     * that has some. Never its own branch, which draws this node: a backdrop holding itself crashes the renderer. Drawn
     * into a page ({@link Host}), it is that page's children: the page itself has the bar on it.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private boolean record () {
      if (behind != null) {
        pageToView.reset();
        return record(null, 0, pageToView);
      }
      if (host != null) {
        final ViewGroup page = host.page();
        host.toView(pageToView);
        return page.getWidth() > 0 && record(page, page.getChildCount(), pageToView);
      }
      View branch = over != null ? over : under != null ? under : view;
      // In a menu or a popup: what is behind the popup, not the popup's other parts
      for (ViewParent p = inside || over != null ? null : view.getParent(); p instanceof View; p = p.getParent()) {
        if (p instanceof PopupLayout) {
          branch = (View) p;
          break;
        }
      }
      ViewGroup parent = null;
      int index = -1;
      while (branch.getParent() instanceof ViewGroup) {
        final ViewGroup p = (ViewGroup) branch.getParent();
        final int i = p.indexOfChild(branch);
        if (i > 0) {
          parent = p;
          index = i;
          break;
        }
        branch = p;
      }
      if (parent == null) {
        return false; // a window of its own (a popup over another app's screen): nothing to see through to
      }
      // The whole way from the page to the view, its scale too: as a menu grows open, what is behind it stays where it is on
      // the screen and only more of it shows. (By its place alone, the picture grew along with the menu.)
      pageToView.reset();
      parent.transformMatrixToGlobal(pageToView);
      screenToView.reset();
      view.transformMatrixToLocal(screenToView);
      pageToView.postConcat(screenToView);
      return record(parent, index, pageToView);
    }

    /** The first {@code count} children of {@code parent}; {@code toView}: from its coordinates to the bar's view's. */
    @RequiresApi(Build.VERSION_CODES.S)
    private boolean record (@Nullable ViewGroup parent, int count, android.graphics.Matrix toView) {
      final long started = System.nanoTime();
      if (blur == null || blurPx != Screen.dpf(BLUR_DP)) {
        blurPx = Screen.dpf(BLUR_DP);
        blur = blurOf(blurPx, shrinkFor(blurPx));
      }
      final RenderNode node = new RenderNode("XgramFrost");
      final float strength = blurPx * reveal;
      final int shrink = shrinkFor(strength);
      node.setRenderEffect(reveal >= 1f ? blur : strength < 1f ? null : blurOf(strength, shrink));
      final int reach = (int) Math.ceil(blurPx * 1.5f);
      recordedBox.set(box);
      if (place != null) {
        recordedBox.union(0f, 0f, view.getWidth(), view.getHeight()); // all of it: wherever the sheet goes, it is there already
      }
      recordedAt = SystemClock.uptimeMillis();
      recordedMatrix.reset();
      view.transformMatrixToGlobal(recordedMatrix);
      recordedLeft = (float) Math.floor(recordedBox.left) - reach;
      recordedTop = (float) Math.floor(recordedBox.top) - reach;
      final int width = (int) Math.ceil(recordedBox.width()) + reach * 2 + 1, height = (int) Math.ceil(recordedBox.height()) + reach * 2 + 1;
      final int smallWidth = (width + shrink - 1) / shrink, smallHeight = (height + shrink - 1) / shrink;
      node.setPosition(0, 0, smallWidth, smallHeight);
      final RecordingCanvas canvas = node.beginRecording(smallWidth, smallHeight);
      try {
        canvas.drawColor(page()); // the page's own, where nothing is drawn: nothing below it shows through
        canvas.scale(1f / shrink, 1f / shrink);
        canvas.translate(-recordedLeft, -recordedTop);
        canvas.concat(toView);
        if (behind != null) {
          behind.drawBackdrop(canvas);
        }
        final Drawable background = parent != null ? parent.getBackground() : null;
        if (background != null) {
          background.draw(canvas);
        }
        if (parent instanceof Backdrop) {
          ((Backdrop) parent).drawBackdrop(canvas);
        }
        for (int i = 0; i < count; i++) {
          final View child = parent.getChildAt(i);
          if (child.getVisibility() != View.VISIBLE || child.getAlpha() <= 0f || child.getTransitionAlpha() <= 0f || child.getWidth() == 0 ||
            withoutScrim && child instanceof org.thunderdog.challegram.navigation.OverlayView) {
            continue;
          }
          if (drawChild(parent, child, canvas)) {
            continue; // where it is, as faint as it is
          }
          final float alpha = child.getAlpha() * child.getTransitionAlpha();
          final int save = canvas.save();
          canvas.translate(child.getLeft(), child.getTop());
          canvas.concat(child.getMatrix());
          if (alpha < 1f) {
            canvas.saveLayerAlpha(0f, 0f, child.getWidth(), child.getHeight(), Math.round(255f * alpha)); // as faint as it is on the screen
          }
          child.draw(canvas);
          canvas.restoreToCount(save);
        }
      } finally {
        node.endRecording();
      }
      RenderNode outer = (RenderNode) this.node;
      if (outer == null) {
        this.node = outer = new RenderNode("XgramFrostHolder");
      }
      outer.setPosition(0, 0, width, height);
      final RecordingCanvas holder = outer.beginRecording(width, height);
      final RenderNode last = (RenderNode) this.last;
      if (last != null && last.hasDisplayList() && isLayered()) {
        holder.save();
        holder.translate(lastLeft - recordedLeft, lastTop - recordedTop);
        holder.scale(lastShrink, lastShrink);
        holder.drawRenderNode(last);
        holder.restore();
      }
      holder.scale(shrink, shrink);
      holder.drawRenderNode(node); // the ones before it leave with their layers
      outer.endRecording();
      testRecords++;
      testNanos += System.nanoTime() - started;
      lastShrink = shrink;
      this.last = node;
      lastLeft = recordedLeft;
      lastTop = recordedTop;
      return true;
    }

    /**
     * The view, or one around it, is drawn into a hardware layer (a screen on its way in or out). After a frame that the
     * phone skipped, the renderer may draw that layer before this frame's new blurred node, which is still empty then: the
     * glass was gone for one frame, a flicker. The node before it lies under it there.
     */
    private boolean isLayered () {
      View v = view;
      while (v != null) {
        if (v.getLayerType() == View.LAYER_TYPE_HARDWARE) {
          return true;
        }
        v = v.getParent() instanceof View ? (View) v.getParent() : null;
      }
      return false;
    }

    private static boolean isDark (@ColorInt int color) {
      return androidx.core.graphics.ColorUtils.calculateLuminance(color | 0xff000000) < .4;
    }

    /**
     * The coat that makes a menu over an empty page as light or dark as the solid menu. In {@code color} itself the page
     * mixes in: over a black page a menu went darker than its own colour, and looked solid next to the milky one of the
     * light theme.
     */
    @ColorInt
    private static int overPage (@ColorInt int color, @ColorInt int page, float share) {
      int result = 0xff;
      for (int shift = 16; shift >= 0; shift -= 8) {
        final float c = (color >> shift) & 0xff, p = (page >> shift) & 0xff;
        result = (result << 8) | Math.max(0, Math.min(255, Math.round((c - p * (1f - share)) / share)));
      }
      return result;
    }

    /** {@link #draw(Canvas, Path, RectF, int)} for a rounded rectangle. */
    public boolean draw (@NonNull Canvas c, @NonNull RectF rect, float radius, @ColorInt int color) {
      if (!on(view.getContext())) {
        return false;
      }
      roundRect.reset();
      roundRect.addRoundRect(rect, radius, radius, Path.Direction.CW);
      return draw(c, roundRect, rect, color);
    }

    private final Path roundRect = new Path();

    /**
     * Draws the bar's background: what is behind it blurred, cut to {@code shape} ({@code bounds} around it, both in the
     * view's coordinates), and a coat of {@code color}. False when it is solid here: the caller draws that.
     */
    public boolean draw (@NonNull Canvas c, @NonNull Path shape, @NonNull RectF bounds, @ColorInt int color) {
      if (!on(view.getContext()) || !c.isHardwareAccelerated() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return false;
      }
      box.set(bounds);
      listen();
      final Still still = still();
      if (still != null) {
        drawStill(c, shape, bounds, color, still);
        return true;
      }
      final RenderNode node = (RenderNode) this.node;
      if (!recorded || node == null || !node.hasDisplayList()) {
        // The system drops the picture of a bar that is off the screen. One that comes back (the navigation bar after a scroll)
        // is drawn solid here before it is in sight: said here, or the new picture wouldn't make it draw again and it stayed solid
        recorded = false;
        // What is behind comes with the next frame. Not for one that is folded away or faded out: it is drawn too, and nothing
        // is recorded for it, so it asked again on every frame, and a chat with one never came to rest
        if (!nothingBehind && view.isShown() && isSeen()) {
          view.postInvalidateOnAnimation();
        }
        return false;
      }
      if (!recordedBox.contains(bounds) && isSeen()) {
        view.postInvalidateOnAnimation(); // larger than what was recorded: that comes with the next frame, also when nothing moves any more
      }
      // Under the blur, so that none of the view's shadow shows through: the system draws it under a see-through view too
      final int page = page();
      coat.setColor(page);
      c.drawPath(shape, coat);
      final int save = c.save();
      c.clipPath(shape);
      c.translate(recordedLeft, recordedTop);
      c.drawRenderNode(node);
      c.restoreToCount(save);
      if (dim > 0f && reveal < 1f) {
        coat.setColor(XgramExpressive.withAlpha(0xff000000, dim * (1f - reveal)));
        c.drawPath(shape, coat);
      }
      float share = over != null ? overCoat : isDark(color) != isDark(page) ? INVERSE_COAT : place != null ? (isDark(page) ? SHEET_COAT : LIGHT_SHEET_COAT) : menu ? MENU_COAT : COAT;
      final int over = this.over != null || menu && share == MENU_COAT ? overPage(color, page, share) : color;
      share += (1f - share) * solid;
      coat.setColor(XgramExpressive.withAlpha(over, share * reveal));
      c.drawPath(shape, coat);
      return true;
    }
  }
}
