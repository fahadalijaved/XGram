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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.PopupLayout;

import com.fahadali.xgram.XgramReorder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.core.MathUtils;

/**
 * Holding an option in an open menu makes the menu itself editable, where it is: every option with a handle to drag it by
 * and an eye to hide it or bring it back, in three parts: the menu, under More, hidden. Done shows the menu again as it
 * was arranged; Back or a tap outside only closes it. Everything goes to the same settings the menu's page has (Settings ›
 * Chats and messages › Chat menu, Message menu), so the two always agree.
 * <p>
 * The menu's card (or sheet) stays where it is and grows into the editor: the editor is a popup of its own that starts as
 * the menu's picture in the menu's place. In both designs.
 */
public final class XgramMenuEditor {
  private XgramMenuEditor () { }

  /**
   * {@link #BUTTONS}: the options that are buttons at the top of the menu, {@link #SWITCHES}: the side menu's, below its
   * line. Both move only among themselves, under More or out of the menu.
   */
  public static final int IN_MENU = 0, UNDER_MORE = 1, HIDDEN = 2, SWITCHES = 3, BUTTONS = 4;

  /** The dim behind the editor: it comes in, it is there from the start (the menu had one), or the menu's own stays. */
  public static final int DIM_IN = 0, DIM_KEEP = 1, DIM_NONE = 2;

  public static final class Item {
    public final String key;
    public final CharSequence name;
    public final @DrawableRes int icon;
    public final boolean canMore, canHide;
    /** Where it is when nobody moved it away: {@link #IN_MENU}, {@link #BUTTONS}, {@link #SWITCHES}, or More for what is only there. */
    public final int home;
    public int place;
    /** Red in the menu: it deletes, blocks or leaves. */
    boolean red;
    private int wasPlace, wasIndex;
    /** What more there is to say about it ({@link #setChoices}), and which of these it is. */
    private @Nullable CharSequence[] choices;
    public int choice;
    private boolean isOpen;

    /** {@code place}: {@link #IN_MENU} stands for {@code home}. */
    public Item (String key, CharSequence name, @DrawableRes int icon, int home, int place, boolean canMore, boolean canHide) {
      this.home = home;
      this.key = key;
      this.name = name;
      this.icon = icon;
      this.place = place == IN_MENU ? home : place;
      this.canMore = canMore;
      this.canHide = canHide;
    }

    public Item setRed (boolean red) {
      this.red = red;
      return this;
    }

    /** A list that folds out under the option, to pick one of {@code choices} from: where or how it shows. */
    public Item setChoices (int choice, CharSequence... choices) {
      this.choice = choice;
      this.choices = choices;
      return this;
    }

    public boolean hasChoices () {
      return choices != null;
    }

    /** The user moved it into or out of More, or brought it back from hidden. */
    public boolean changedPart () {
      return place != wasPlace;
    }
  }

  /** What a menu lets the user arrange, and where that is kept. */
  public interface Model {
    /** The options that apply where the menu was opened, in the user's order, each with its place. */
    @NonNull List<Item> items ();

    /** Whether the menu has a More to put options under. */
    boolean hasMore ();

    /** Whether switches are a part of their own ({@link #SWITCHES}). */
    default boolean hasSwitches () {
      return false;
    }

    /**
     * What it arranges, when that is on the screen itself (the bottom bar): the editor stays clear above it, nothing dims
     * it, and every change is saved, and so shown there, at once.
     */
    default @Nullable View beside () {
      return null;
    }

    default @StringRes int title () {
      return R.string.XgramMenuEditTitle;
    }

    /** A part's name where the usual one doesn't fit; 0: the usual one. */
    default @StringRes int partName (int place) {
      return 0;
    }

    default @StringRes int resetName (boolean again) {
      return again ? R.string.XgramMenuEditResetAgain : R.string.XgramMenuEditReset;
    }

    /** What to do with a part while nothing is in it. */
    default @StringRes int emptyHint (int place) {
      return place == HIDDEN ? R.string.XgramMenuEditEmptyHidden : R.string.XgramMenuEditEmpty;
    }

    /** The editor is there ({@code true}), or gone again. */
    default void onArranging (boolean isArranging) { }

    /** Why {@code item} can't go to {@code place} now, as short text; 0: it can. */
    default @StringRes int refusal (@NonNull Item item, int place, @NonNull List<Item> items) {
      return 0;
    }

    void save (@NonNull List<Item> items);

    void reset ();

    /** Opens the menu again. */
    void reopen ();
  }

  /** What was moved goes into the menu's list ({@link XgramReorder}); {@code full} is that list as it is now, with every key. */
  public static void saveOrder (String list, List<String> full, String[] defaultKeys, List<Item> items) {
    final List<List<String>> parts = new ArrayList<>();
    final Map<String, Integer> was = new HashMap<>();
    for (int place : new int[] {BUTTONS, IN_MENU, SWITCHES, UNDER_MORE}) { // hidden ones keep their place for when they are back
      final List<String> part = new ArrayList<>();
      for (Item item : items) {
        if (item.place == place) {
          part.add(item.key);
          if (item.wasPlace == place) {
            was.put(item.key, item.wasIndex);
          }
        }
      }
      parts.add(part);
    }
    XgramReorder.saveMoved(list, full, defaultKeys, parts, was);
  }

  // Holding

  /**
   * Hears a hold anywhere on a menu, whatever its rows do with touches: give it every touch from dispatchTouchEvent. A
   * moment before the rows' own long press, so no tooltip comes up with it.
   */
  public static final class Hold {
    private final View view;
    private final Runnable onHold;
    private final Runnable timer = this::fire;
    private float startX, startY;
    private boolean fired;

    public Hold (@NonNull View view, @NonNull Runnable onHold) {
      this.view = view;
      this.onHold = onHold;
    }

    private void fire () {
      if (view.getWindowToken() != null) {
        fired = true;
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        onHold.run();
      }
    }

    /** True while the touch belongs to the hold: nothing under it gets the rest of it. */
    public boolean onTouch (@NonNull MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          fired = false;
          startX = e.getX();
          startY = e.getY();
          view.removeCallbacks(timer);
          view.postDelayed(timer, Math.max(200, ViewConfiguration.getLongPressTimeout() - 50));
          break;
        case MotionEvent.ACTION_MOVE:
          if (Math.max(Math.abs(e.getX() - startX), Math.abs(e.getY() - startY)) > Screen.getTouchSlop()) {
            view.removeCallbacks(timer);
          }
          break;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          view.removeCallbacks(timer);
          break;
      }
      return fired;
    }

    /** What the menu's rows get when the hold takes the touch. */
    public static MotionEvent newCancel () {
      final long now = SystemClock.uptimeMillis();
      return MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
    }
  }

  // Opening

  /** Whether {@code view} is an open editor's: it closes when the screen under it changes, as the menu it came from. */
  public static boolean isEditor (@Nullable View view) {
    return view instanceof Root;
  }

  /** {@link #open(View, Rect, boolean, int, Model)} for a card whose sides are {@code insetX} inside {@code menu}. */
  public static boolean open (@NonNull View menu, int insetX, boolean sheet, int dim, @NonNull Model model) {
    return open(menu, new Rect(insetX, 0, menu.getWidth() - insetX, menu.getHeight()), sheet, dim, model);
  }

  /** Turns the open menu, the part {@code visible} of {@code menu}, into the editor. {@code sheet}: it is a bottom sheet; {@code dim}: DIM_*. */
  public static boolean open (@NonNull View menu, @NonNull Rect visible, boolean sheet, int dim, @NonNull Model model) {
    final BaseActivity activity = UI.getContext(menu.getContext());
    if (activity == null || activity.isFinishing() || visible.width() <= 0 || visible.height() <= 0) {
      return false;
    }
    final List<Item> items = model.items();
    if (items.size() < 2) {
      return false;
    }
    final PopupLayout menuPopup = PopupLayout.parentOf(menu);
    final View beside = model.beside();
    if (beside != null) {
      dim = DIM_NONE;
      if (sheet) { // it covers what is arranged: the editor comes out of that instead, as the sheet goes
        menu = beside;
        visible = new Rect(0, 0, beside.getWidth(), beside.getHeight());
        sheet = false;
        if (visible.isEmpty()) {
          return false;
        }
      }
    }
    final int[] at = new int[2];
    menu.getLocationInWindow(at);
    final Rect from = new Rect(visible);
    from.offset(at[0], at[1]);

    final PopupLayout popup = new PopupLayout(activity);
    if (activity.xgramHasWindowPopup(false)) {
      popup.init(true); // over the menu's own window
      popup.setNeedFullScreen(true);
    } else {
      popup.init(false);
      popup.setNeedRootInsets();
      popup.setOverlayStatusBar(true);
    }
    popup.setHideBackground(true); // the root draws the dim
    popup.setDismissOtherPopUps(false); // the menu goes once the editor is there
    final Root root = new Root(activity, popup, model, items, from, sheet, dim, picture(menu, visible, sheet));
    popup.setDismissListener(new PopupLayout.DismissListener() {
      @Override
      public void onPopupDismissPrepare (PopupLayout p) {
        root.save();
      }

      @Override
      public void onPopupDismiss (PopupLayout p) {
        root.save(); // also when it went without closing
        root.release();
        if (root.reopen) {
          root.reopen = false;
          UI.post(model::reopen);
        }
      }
    });
    popup.showAnimatedPopupView(root, new PopupLayout.AnimatedPopupProvider() {
      @Override
      public void prepareShowAnimation () { }

      @Override
      public void launchShowAnimation (PopupLayout p) {
        if (menuPopup != null) {
          // Its picture is in its place now. Not right here: this runs while the window lays its views out, and a view
          // taken out then crashed it when another one came after (1838465); before the first drawing nobody sees both
          androidx.core.view.OneShotPreDrawListener.add(root, () -> menuPopup.hideWindow(false));
        }
        root.animateTo(1f, () -> {
          p.setRevealFactor(1f);
          p.onCustomShowComplete();
        });
      }

      @Override
      public boolean launchHideAnimation (PopupLayout p, FactorAnimator originalAnimator) {
        if (!p.hadCompletelyShown()) {
          p.onCustomShowComplete();
        }
        root.close(p::onCustomHideAnimationComplete);
        return true;
      }
    });
    return true;
  }

  /** A card's comes without its background: the editor's own is there from the start, see-through too with Frosted bars on. */
  private static @Nullable Bitmap picture (View menu, Rect visible, boolean sheet) {
    final android.graphics.drawable.Drawable background = sheet ? null : menu.getBackground();
    if (background != null) {
      background.setAlpha(0);
    }
    try {
      final Bitmap bitmap = Bitmap.createBitmap(visible.width(), visible.height(), Bitmap.Config.ARGB_8888);
      final Canvas c = new Canvas(bitmap);
      c.translate(-visible.left, -visible.top);
      menu.draw(c);
      return bitmap;
    } catch (Throwable t) {
      Log.w("XGram: no picture of the menu", t); // it starts empty then
      return null;
    } finally {
      if (background != null) {
        background.setAlpha(255);
      }
    }
  }

  // Colors of both designs

  private static boolean m3 () {
    return XgramExpressive.isEnabled();
  }

  private static int surface (boolean sheet) {
    return !m3() ? (sheet ? Theme.fillingColor() : Theme.headerFloatBackgroundColor()) :
      sheet ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_LOW) : XgramExpressive.color(XgramAmoled.floatingRole(XgramExpressive.SURFACE_CONTAINER));
  }

  private static int textColor () {
    return m3() ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
  }

  private static int subColor () {
    return m3() ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.textDecentColor();
  }

  private static int iconColor () {
    return m3() ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.iconColor();
  }

  private static int accentColor () {
    return m3() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textNeutral);
  }

  private static int errorColor () {
    return m3() ? XgramExpressive.color(XgramExpressive.ERROR) : Theme.getColor(ColorId.textNegative);
  }

  private static void style (TextView v, int ts, boolean emphasized, float classicDp) {
    if (m3()) {
      XgramExpressive.applyText(v, ts, emphasized);
    } else {
      v.setTypeface(emphasized ? Fonts.getRobotoMedium() : Fonts.getRobotoRegular());
      v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, classicDp);
    }
  }

  private static void styleButton (View v) {
    if (m3()) {
      XgramAppMotion.iconButton(v);
    } else {
      RippleSupport.setTransparentSelector(v);
    }
    Views.setClickable(v);
  }

  // The window: a dim, and the card on it

  private static final float MAX_WIDTH = 400f, MIN_WIDTH = 360f, EDGE = 8f, DIM = .32f;

  @SuppressLint("ViewConstructor")
  private static final class Root extends FrameLayout {
    private final PopupLayout popup;
    private final Rect from; // the menu, in the window
    private final boolean sheet;
    private final int dim;
    private final Model model;
    private final Card card;
    private final XgramExpressive.Spring spring;
    private @Nullable Runnable onOpen;
    /** {@link Model#beside()}, and its place following it (the bar unfolds, or gets lower). */
    private final @Nullable View beside;
    private final OnLayoutChangeListener besideMoved = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
      if (t != oldT || b != oldB) {
        post(this::requestLayout);
      }
    };
    private float open, closed;
    private boolean closing, reopened;
    boolean reopen;

    Root (BaseActivity activity, PopupLayout popup, Model model, List<Item> items, Rect from, boolean sheet, int dim, @Nullable Bitmap picture) {
      super(activity);
      this.dim = dim;
      this.model = model;
      this.popup = popup;
      this.from = from;
      this.sheet = sheet;
      this.beside = model.beside();
      if (beside != null) {
        beside.addOnLayoutChangeListener(besideMoved);
      }
      model.onArranging(true);
      setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      setWillNotDraw(false);
      setClipChildren(false);
      this.card = new Card(activity, this, model, items, sheet, picture);
      addView(card);
      this.spring = new XgramExpressive.Spring(m3() ? XgramExpressive.SPATIAL_DEFAULT : XgramExpressive.STD_SPATIAL_DEFAULT, 0f, (s, value) -> setOpen(value));
      this.spring.setThreshold(.002f);
    }

    void animateTo (float to, Runnable after) {
      this.onOpen = after;
      if (XgramMotion.reduce()) {
        spring.setValue(to);
        setOpen(to);
      } else {
        spring.animateTo(to);
      }
      // The popup takes touches from now on, not only once the spring rests
      postDelayed(this::opened, 160L);
    }

    private void opened () {
      final Runnable action = onOpen;
      onOpen = null;
      if (action != null && !closing) {
        action.run();
      }
    }

    void close (Runnable after) {
      closing = true;
      onOpen = null;
      // With the menu coming back over it, the dim goes as slowly as the menu's own comes in: no flash in between
      final boolean toMenu = reopened && dim == DIM_KEEP;
      final android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
      final long duration = XgramMotion.reduce() ? 0L : toMenu ? 260L : 120L;
      animator.setDuration(duration);
      animator.addUpdateListener(a -> {
        closed = a.getAnimatedFraction();
        card.setShown(1f - Math.min(1f, closed * duration / 120f), dim == DIM_NONE ? 0f : DIM * (1f - closed)); // the card first
        invalidate();
      });
      animator.addListener(new android.animation.AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (android.animation.Animator animation) {
          after.run();
        }
      });
      animator.start();
    }

    void save () {
      card.save();
    }

    void release () {
      card.release();
      if (beside != null) {
        beside.removeOnLayoutChangeListener(besideMoved);
      }
      model.onArranging(false);
    }

    private void setOpen (float value) {
      if (!closing) {
        this.open = value;
        card.setOpen(value);
        invalidate();
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (dim != DIM_NONE) {
        c.drawColor(XgramExpressive.withAlpha(0xff000000, DIM * (dim == DIM_KEEP ? 1f : MathUtils.clamp(open)) * (1f - closed)));
      }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent (MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_UP && !closing) {
        popup.hideWindow(true); // a tap beside the card
      }
      return true;
    }

    private final int[] at = new int[2];
    private int safeTop, safeBottom;

    private void measureSafeArea () {
      final androidx.core.graphics.Insets insets = systemBars();
      safeTop = insets.top;
      safeBottom = insets.bottom;
      // The window may already leave them out
      getLocationInWindow(at);
      final View window = getRootView();
      safeTop = Math.max(0, safeTop - at[1]);
      safeBottom = Math.max(0, safeBottom - Math.max(0, window.getHeight() - at[1] - getMeasuredHeight()));
      if (beside != null && beside.getWindowToken() != null) {
        final int top = at[1];
        beside.getLocationInWindow(at);
        safeBottom = Math.max(safeBottom, getMeasuredHeight() - (at[1] - top)); // up to the bar it arranges
      }
    }

    private androidx.core.graphics.Insets systemBars () {
      final androidx.core.view.WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(this);
      return insets != null ? insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() | androidx.core.view.WindowInsetsCompat.Type.displayCutout() | androidx.core.view.WindowInsetsCompat.Type.ime()) : androidx.core.graphics.Insets.NONE;
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int width = MeasureSpec.getSize(widthMeasureSpec), height = MeasureSpec.getSize(heightMeasureSpec);
      setMeasuredDimension(width, height);
      measureSafeArea();
      final int edge = Screen.dp(EDGE);
      final int cardWidth = sheet ? Math.min(from.width(), width) : Math.min(width - edge * 2, Math.max(Screen.dp(MIN_WIDTH), Math.min(Screen.dp(MAX_WIDTH), from.width())));
      final int room = height - safeTop - edge - (sheet ? 0 : safeBottom + edge);
      card.setBottomRoom(sheet ? safeBottom : 0);
      card.measure(MeasureSpec.makeMeasureSpec(cardWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, sheet ? Math.min(room, Math.round(height * .85f)) : room), MeasureSpec.AT_MOST));
    }

    @Override
    protected void onLayout (boolean changed, int l, int t, int r, int b) {
      getLocationInWindow(at);
      final int width = r - l, height = b - t, edge = Screen.dp(EDGE);
      final int cardWidth = card.getMeasuredWidth(), cardHeight = card.getMeasuredHeight();
      final int fromLeft = from.left - at[0], fromRight = from.right - at[0], fromTop = from.top - at[1];
      int left, top;
      if (sheet) {
        left = Math.max(0, Math.min(fromLeft, width - cardWidth));
        top = height - cardHeight;
      } else {
        // The side of the menu that is nearer to its side of the window stays where it is
        left = fromLeft > width - fromRight ? fromRight - cardWidth : fromLeft;
        left = Math.max(edge, Math.min(left, width - edge - cardWidth));
        top = Math.max(safeTop + edge, Math.min(fromTop, height - safeBottom - edge - cardHeight));
      }
      card.layout(left, top, left + cardWidth, top + cardHeight);
      card.setFrom(fromLeft - left, fromTop - top, fromRight - left, from.bottom - at[1] - top);
    }

    void done () {
      if (closing || reopened) {
        return;
      }
      save();
      final BaseActivity activity = UI.getContext(getContext());
      if (dim == DIM_KEEP && activity != null && !activity.isActivityBusyWithSomething()) {
        reopened = true;
        model.reopen(); // over the editor, which goes as it comes in
      } else {
        reopen = true;
      }
      popup.hideWindow(true);
    }

    /** Unfolded, folded or turned: the place it grew from is gone. What was arranged is saved as it closes. */
    @Override
    protected void onSizeChanged (int w, int h, int oldw, int oldh) {
      super.onSizeChanged(w, h, oldw, oldh);
      if (oldw != 0 && w != oldw && !closing) {
        post(() -> popup.hideWindow(true));
      }
    }
  }

  // The card: grows from the menu's bounds to its own, the menu's picture fading into the list

  @SuppressLint("ViewConstructor")
  private static final class Card extends LinearLayout {
    private final Root root;
    private final Model model;
    private final boolean sheet;
    private final Adapter adapter;
    private final RecyclerView list;
    private @Nullable Bitmap picture;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), picturePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF from = new RectF(), now = new RectF();
    private final Path clip = new Path();
    private final float[] radii = new float[8];
    private final @Nullable XgramFrost.Panel frost;
    private float open;
    private int bottomRoom; // the navigation bar under a sheet

    Card (Context context, Root root, Model model, List<Item> items, boolean sheet, @Nullable Bitmap picture) {
      super(context);
      this.root = root;
      this.model = model;
      this.sheet = sheet;
      this.picture = picture;
      this.frost = m3() && !sheet ? new XgramFrost.Panel(this).asMenu() : null;
      setOrientation(VERTICAL);
      setWillNotDraw(false);
      setElevation(Screen.dp(XgramExpressive.ELEVATION_3));
      setOutlineProvider(new ViewOutlineProvider() {
        @Override
        public void getOutline (View view, Outline outline) {
          place();
          outline.setRoundRect(Math.round(now.left), Math.round(now.top), Math.round(now.right), Math.round(now.bottom) + (sheet ? Screen.dp(40f) : 0), radius());
          outline.setAlpha(shown);
        }
      });

      final LinearLayout top = new LinearLayout(context);
      top.setGravity(Gravity.CENTER_VERTICAL);
      final boolean rtl = Lang.rtl();
      final TextView title = new TextView(context);
      style(title, XgramExpressive.TS_TITLE_M, true, 16f);
      title.setTextColor(textColor());
      title.setText(Lang.getString(model.title()));
      title.setSingleLine(true);
      title.setEllipsize(TextUtils.TruncateAt.END);
      title.setGravity(Gravity.CENTER_VERTICAL | Lang.gravity());
      title.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      final TextView done = new TextView(context);
      style(done, XgramExpressive.TS_LABEL_L, true, 15f);
      done.setTextColor(m3() ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : accentColor());
      done.setText(Lang.getString(R.string.Done));
      done.setGravity(Gravity.CENTER);
      done.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      if (m3()) {
        final GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(Screen.dp(20f));
        pill.setColor(XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER));
        done.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(XgramExpressive.withAlpha(XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER), XgramExpressive.STATE_PRESSED)), pill, null));
      } else {
        RippleSupport.setTransparentSelector(done);
      }
      Views.setClickable(done);
      done.setOnClickListener(v -> root.done());
      final LayoutParams titleParams = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
      final LayoutParams doneParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(40f));
      if (rtl) {
        doneParams.leftMargin = Screen.dp(12f);
        top.addView(done, doneParams);
        top.addView(title, titleParams);
      } else {
        doneParams.rightMargin = Screen.dp(12f);
        top.addView(title, titleParams);
        top.addView(done, doneParams);
      }
      addView(top, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

      list = new RecyclerView(context);
      list.setLayoutManager(new LinearLayoutManager(context));
      list.setOverScrollMode(OVER_SCROLL_NEVER);
      list.setVerticalFadingEdgeEnabled(true);
      list.setFadingEdgeLength(Screen.dp(16f));
      list.addItemDecoration(new RecyclerView.ItemDecoration() {
        @Override
        public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
          // The room under the last row is a part of the list, so the fade is at the card's edge
          outRect.set(0, 0, 0, parent.getChildAdapterPosition(view) == state.getItemCount() - 1 ? Screen.dp(8f) + bottomRoom : 0);
        }
      });
      final DefaultItemAnimator animator = m3() ? null : new DefaultItemAnimator();
      list.setItemAnimator(m3() ? XgramAppMotion.listAnimator() : animator);
      adapter = new Adapter(context, model, list);
      adapter.setItems(items);
      list.setAdapter(adapter);
      addView(list, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void save () {
      adapter.save();
    }

    void release () {
      picture = null;
    }

    void setBottomRoom (int px) {
      if (bottomRoom != px) {
        bottomRoom = px;
        list.invalidateItemDecorations();
      }
    }

    void setFrom (float left, float top, float right, float bottom) {
      from.set(left, top, right, bottom);
      invalidateOutline();
      invalidate();
    }

    private float shown = 1f;

    /** 1 until it closes, then down to 0: glass goes by its blur and its colour, as a menu's (XgramFrost.fade). */
    void setShown (float shown, float dim) {
      this.shown = shown;
      if (frost != null && frost.isGlass()) {
        frost.setReveal(shown);
        frost.setDim(dim);
        invalidateOutline();
        invalidate();
      } else {
        setAlpha(shown);
      }
    }

    void setOpen (float open) {
      this.open = open;
      if (open >= .9f) {
        picture = null;
      }
      if (frost != null) {
        place();
        frost.expect(now);
      }
      invalidateOutline();
      invalidate();
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int max = MeasureSpec.getSize(heightMeasureSpec);
      final int width = MeasureSpec.getSize(widthMeasureSpec);
      getChildAt(0).measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(Screen.dp(56f), MeasureSpec.EXACTLY));
      list.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(Math.max(0, max - Screen.dp(56f)), MeasureSpec.AT_MOST));
      setMeasuredDimension(width, Screen.dp(56f) + list.getMeasuredHeight());
    }

    private float radius () {
      return Screen.dpf(!m3() ? (sheet ? 0f : 3f) : sheet ? XgramExpressive.CORNER_XL : XgramExpressive.CORNER_L + (XgramExpressive.CORNER_XL - XgramExpressive.CORNER_L) * MathUtils.clamp(open));
    }

    private void place () {
      final float w = getWidth(), h = getHeight();
      now.set(from.left * (1f - open), from.top * (1f - open), from.right + (w - from.right) * open, from.bottom + (h - from.bottom) * open);
    }

    @Override
    public void draw (Canvas c) {
      place();
      final float r = radius();
      radii[0] = radii[1] = radii[2] = radii[3] = r;
      radii[4] = radii[5] = radii[6] = radii[7] = sheet ? 0f : r;
      clip.rewind();
      clip.addRoundRect(now, radii, Path.Direction.CW);
      if (frost == null || !frost.draw(c, clip, now, surface(sheet))) {
        paint.setColor(surface(sheet));
        c.drawPath(clip, paint);
      }
      final int save = c.save();
      c.clipPath(clip);
      final Bitmap picture = this.picture;
      final float visible = MathUtils.clamp((open - .15f) / .5f) * (getAlpha() < 1f ? 1f : shown);
      if (visible > 0f) {
        final int content = visible < 1f ? c.saveLayerAlpha(0f, Math.min(0f, now.top), getWidth(), Math.max(getHeight(), now.bottom), Math.round(255f * visible)) : c.save();
        c.translate(0f, now.top); // the title stays at the card's top edge
        super.draw(c);
        c.restoreToCount(content);
      }
      if (picture != null && !picture.isRecycled()) {
        picturePaint.setAlpha(Math.round(255f * (1f - MathUtils.clamp(open / .4f))));
        c.drawBitmap(picture, now.left, now.top, picturePaint);
      }
      c.restoreToCount(save);
    }
  }

  /** {@code name} with a few quieter words after it. */
  private static CharSequence withNote (CharSequence name, CharSequence note) {
    final android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(name);
    final int start = text.length();
    text.append("  ").append(note);
    text.setSpan(new org.thunderdog.challegram.util.CustomTypefaceSpan(m3() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_M, false) : Fonts.getRobotoRegular(), 0), start, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    text.setSpan(new android.text.style.ForegroundColorSpan(subColor()), start, text.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return text;
  }

  private static ImageView button (Context context, @DrawableRes int icon, CharSequence description) {
    final ImageView view = new ImageView(context);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageResource(XgramIconPack.map(icon));
    view.setColorFilter(Paints.getColorFilter(iconColor()));
    view.setContentDescription(description);
    styleButton(view);
    return view;
  }

  // The list: the options, and a line where More and Hidden start

  private static final int TYPE_ITEM = 0, TYPE_SECTION = 1, TYPE_RESET = 2;
  /** The last row: it forgets everything the user arranged in this menu. */
  private static final Object RESET = new Object();

  private static final class Holder extends RecyclerView.ViewHolder {
    Holder (View itemView) {
      super(itemView);
    }
  }

  private static final class Adapter extends RecyclerView.Adapter<Holder> {
    private final Context context;
    private final Model model;
    private final RecyclerView list;
    /** {@link Item}s, an Integer for where each part starts (not the first one, when that is the menu's rows), and {@link #RESET}. */
    private final List<Object> rows = new ArrayList<>();
    private final ItemTouchHelper touch;
    boolean changed;
    private final Runnable saveNow = this::save;

    Adapter (Context context, Model model, RecyclerView list) {
      this.context = context;
      this.model = model;
      this.list = list;
      this.touch = new ItemTouchHelper(new ItemTouchHelper.Callback() {
        @Override
        public int getMovementFlags (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
          return makeMovementFlags(holder.getItemViewType() == TYPE_ITEM ? ItemTouchHelper.UP | ItemTouchHelper.DOWN : 0, 0);
        }

        @Override
        public boolean canDropOver (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder current, @NonNull RecyclerView.ViewHolder target) {
          final int fromAt = current.getBindingAdapterPosition(), toAt = target.getBindingAdapterPosition();
          return fromAt != RecyclerView.NO_POSITION && toAt != RecyclerView.NO_POSITION && canMove(fromAt, toAt);
        }

        @Override
        public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder, @NonNull RecyclerView.ViewHolder target) {
          final int fromAt = holder.getBindingAdapterPosition(), toAt = target.getBindingAdapterPosition();
          if (fromAt == RecyclerView.NO_POSITION || toAt == RecyclerView.NO_POSITION || !canMove(fromAt, toAt)) {
            return false;
          }
          move(fromAt, toAt);
          holder.itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
          return true;
        }

        @Override
        public void onSwiped (@NonNull RecyclerView.ViewHolder holder, int direction) { }

        @Override
        public void onSelectedChanged (@Nullable RecyclerView.ViewHolder holder, int actionState) {
          super.onSelectedChanged(holder, actionState);
          if (holder != null && holder.itemView instanceof Row) {
            holder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            ((Row) holder.itemView).setLifted(true);
          }
        }

        @Override
        public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
          super.clearView(recyclerView, holder);
          if (holder.itemView instanceof Row) {
            ((Row) holder.itemView).setLifted(false);
          }
        }
      });
      touch.attachToRecyclerView(list);
    }

    @SuppressLint("NotifyDataSetChanged")
    void setItems (List<Item> items) {
      rows.clear();
      boolean hasButtons = false;
      for (int i = 0; i < items.size(); i++) {
        final Item item = items.get(i);
        item.wasPlace = item.place;
        item.wasIndex = i;
        hasButtons |= item.home == BUTTONS;
      }
      if (hasButtons) {
        rows.add(BUTTONS);
        add(items, BUTTONS);
        rows.add(IN_MENU);
      }
      add(items, IN_MENU);
      if (model.hasSwitches()) {
        rows.add(SWITCHES);
        add(items, SWITCHES);
      }
      if (model.hasMore()) {
        rows.add(UNDER_MORE);
        add(items, UNDER_MORE);
      }
      rows.add(HIDDEN);
      add(items, HIDDEN);
      rows.add(RESET);
      notifyDataSetChanged();
    }

    private void add (List<Item> items, int place) {
      for (Item item : items) {
        if (item.place == place || (place == item.home && item.place == UNDER_MORE && !model.hasMore())) {
          rows.add(item);
        }
      }
    }

    void save () {
      if (changed) {
        changed = false;
        final List<Item> items = items();
        model.save(items);
        for (int i = 0; i < items.size(); i++) { // the next change counts from here
          final Item item = items.get(i);
          item.wasPlace = item.place;
          item.wasIndex = i;
        }
      }
    }

    /** The options in the list's order. */
    private List<Item> items () {
      final List<Item> items = new ArrayList<>(rows.size());
      for (Object row : rows) {
        if (row instanceof Item) {
          items.add((Item) row);
        }
      }
      return items;
    }

    private CharSequence placeName (int place) {
      final int own = model.partName(place);
      return own != 0 ? Lang.getString(own) : XgramMenuEditor.placeName(place);
    }

    /** The part of the list the row before {@code position} is in, or starts. */
    private int placeAt (int position, int skip) {
      int place = IN_MENU;
      for (int i = 0; i < position && i < rows.size(); i++) {
        if (i != skip && rows.get(i) instanceof Integer) {
          place = (Integer) rows.get(i);
        }
      }
      return place;
    }

    private int placeAfterMove (int fromAt, int toAt) {
      return placeAt(toAt > fromAt ? toAt + 1 : toAt, fromAt);
    }

    private boolean canMove (int fromAt, int toAt) {
      if (!(rows.get(fromAt) instanceof Item) || rows.get(toAt) == RESET || (toAt == 0 && !(rows.get(0) instanceof Item))) {
        return false;
      }
      final Item item = (Item) rows.get(fromAt);
      final int place = placeAfterMove(fromAt, toAt);
      return (place == item.home || (place == UNDER_MORE ? item.canMore : place == HIDDEN && item.canHide)) &&
        (place == item.place || model.refusal(item, place, items()) == 0);
    }

    /** A part's name, and what to do with it while nothing is in it. */
    private void bindSection (TextView view, int position) {
      final int part = (Integer) rows.get(position);
      final CharSequence name = placeName(part);
      final boolean empty = position + 1 >= rows.size() || !(rows.get(position + 1) instanceof Item);
      final CharSequence text = empty ? withNote(name, Lang.getString(model.emptyHint(part))) : name;
      if (!text.toString().contentEquals(view.getText())) {
        view.setText(text);
      }
    }

    private void updateSections () {
      for (int i = 0; i < rows.size(); i++) {
        if (rows.get(i) instanceof Integer) {
          notifyItemChanged(i, HIDDEN); // with a payload: the same view, no fade
        }
      }
    }

    private void move (int fromAt, int toAt) {
      final Item item = (Item) rows.get(fromAt);
      item.place = placeAfterMove(fromAt, toAt);
      rows.remove(fromAt);
      rows.add(toAt, item);
      changed = true;
      notifyItemMoved(fromAt, toAt);
      final RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(toAt);
      final View view = holder != null ? holder.itemView : list.findViewWithTag(item);
      if (view instanceof Row) {
        ((Row) view).sync();
      }
      updateSections();
      if (model.beside() != null) {
        list.removeCallbacks(saveNow);
        list.postDelayed(saveNow, 60L); // once for the rows a quick drag crosses
      }
    }

    /** The eye: out of the menu, or back at its end, above what deletes or leaves there. */
    void toggleHidden (Item item) {
      final int fromAt = rows.indexOf(item);
      if (fromAt == -1) {
        return;
      }
      final int refusal = model.refusal(item, item.place != HIDDEN ? HIDDEN : item.home, items());
      if (refusal != 0) {
        UI.showToast(refusal, android.widget.Toast.LENGTH_SHORT);
        return;
      }
      int toAt;
      if (item.place != HIDDEN) {
        if (!item.canHide) {
          return;
        }
        toAt = rows.indexOf((Object) HIDDEN); // the row that leaves makes this the first place after the line
      } else {
        toAt = rows.indexOf((Object) item.home) + 1; // 0: the menu's rows come first and have no line above them
        final int start = toAt;
        while (toAt < rows.size() && rows.get(toAt) instanceof Item) {
          toAt++;
        }
        while (!item.red && toAt > start && ((Item) rows.get(toAt - 1)).red) {
          toAt--;
        }
      }
      moveInPlace(fromAt, toAt);
    }

    /** Folds the choices of an option out, or in again. */
    void toggleOpen (Item item) {
      final int at = rows.indexOf(item);
      if (at != -1 && item.choices != null) {
        item.isOpen = !item.isOpen;
        notifyItemChanged(at, HIDDEN); // with a payload: the same view, and the rows below make room
        if (item.isOpen) {
          androidx.core.view.OneShotPreDrawListener.add(list, () -> { // laid out by then: all of it in sight, also from the end of a long list
            final View view = list.findViewWithTag(item);
            final int below = view != null ? view.getBottom() - (list.getHeight() - Screen.dp(16f)) : 0;
            if (below > 0) {
              list.smoothScrollBy(0, below);
            }
          });
        }
      }
    }

    void choose (Item item, int choice) {
      if (item.choice != choice) {
        item.choice = choice;
        changed = true;
        final View view = list.findViewWithTag(item);
        if (view instanceof Row) {
          ((Row) view).sync();
        }
        if (model.beside() != null) {
          save();
        }
      }
    }

    /** One place up or down, for TalkBack. */
    boolean step (Item item, int by) {
      final int fromAt = rows.indexOf(item), toAt = fromAt + by;
      if (fromAt == -1 || toAt < 0 || toAt >= rows.size() || !canMove(fromAt, toAt)) {
        return false;
      }
      moveInPlace(fromAt, toAt);
      return true;
    }

    /** A move that isn't a drag: the list stays where it is, also when its first row is the one that goes. */
    private void moveInPlace (int fromAt, int toAt) {
      final LinearLayoutManager manager = (LinearLayoutManager) list.getLayoutManager();
      final int first = manager != null ? manager.findFirstVisibleItemPosition() : RecyclerView.NO_POSITION;
      final View view = first != RecyclerView.NO_POSITION ? manager.findViewByPosition(first) : null;
      final int offset = view != null ? view.getTop() - list.getPaddingTop() : 0;
      move(fromAt, toAt);
      if (view != null) {
        manager.scrollToPositionWithOffset(first, offset);
      }
      final Object item = rows.get(toAt);
      if (item instanceof Item) {
        list.announceForAccessibility(((Item) item).name + ", " + placeName(((Item) item).place));
      }
    }

    @Override
    public int getItemViewType (int position) {
      final Object row = rows.get(position);
      return row instanceof Item ? TYPE_ITEM : row == RESET ? TYPE_RESET : TYPE_SECTION;
    }

    @Override
    public int getItemCount () {
      return rows.size();
    }

    @SuppressLint("ClickableViewAccessibility")
    @NonNull
    @Override
    public Holder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      if (viewType == TYPE_RESET) {
        final ResetRow row = new ResetRow(context, model);
        row.setOnClickListener(v -> {
          if (row.tapped()) {
            model.reset();
            changed = false;
            setItems(model.items());
          }
        });
        return new Holder(row);
      }
      if (viewType == TYPE_SECTION) {
        final TextView view = new TextView(context);
        style(view, XgramExpressive.TS_LABEL_L, true, 14f);
        view.setTextColor(accentColor());
        view.setGravity(Gravity.CENTER_VERTICAL | Lang.gravity());
        view.setPadding(Screen.dp(16f), Screen.dp(4f), Screen.dp(16f), 0);
        view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(40f)));
        return new Holder(view);
      }
      final Row row = new Row(context, this);
      final Holder holder = new Holder(row);
      row.handle.setOnTouchListener((v, e) -> {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
          touch.startDrag(holder);
        }
        return false;
      });
      return holder;
    }

    @Override
    public void onBindViewHolder (@NonNull Holder holder, int position) {
      final Object row = rows.get(position);
      if (row instanceof Item) {
        ((Row) holder.itemView).bind((Item) row);
      } else if (row == RESET) {
        ((ResetRow) holder.itemView).rest();
      } else {
        bindSection((TextView) holder.itemView, position);
        ViewCompat.setAccessibilityHeading(holder.itemView, true);
      }
    }
  }

  private static CharSequence placeName (int place) {
    return Lang.getString(place == UNDER_MORE ? R.string.XgramMenuUnderMore : place == SWITCHES ? R.string.XgramMenuEditSwitches : place == BUTTONS ? R.string.XgramMenuEditButtons :
      place == HIDDEN ? R.string.XgramMenuEditHidden : R.string.XgramMenuInMenu);
  }

  /** "Reset this menu": asks in its own place, a second tap does it. */
  @SuppressLint("ViewConstructor")
  private static final class ResetRow extends LinearLayout {
    private final ImageView icon;
    private final TextView name;
    private final Model model;
    private boolean asked;
    private final Runnable rest = this::rest;

    ResetRow (Context context, Model model) {
      super(context);
      this.model = model;
      setGravity(Gravity.CENTER_VERTICAL);
      setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f)));
      icon = new ImageView(context);
      icon.setScaleType(ImageView.ScaleType.CENTER);
      icon.setImageResource(XgramIconPack.map(R.drawable.baseline_replay_24));
      name = new TextView(context);
      style(name, XgramExpressive.TS_BODY_L, false, 16f);
      name.setSingleLine(true);
      name.setEllipsize(TextUtils.TruncateAt.END);
      name.setGravity(Gravity.CENTER_VERTICAL | Lang.gravity());
      final LayoutParams iconParams = new LayoutParams(Screen.dp(52f), ViewGroup.LayoutParams.MATCH_PARENT), nameParams = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
      if (Lang.rtl()) {
        nameParams.leftMargin = Screen.dp(16f);
        addView(name, nameParams);
        addView(icon, iconParams);
      } else {
        nameParams.rightMargin = Screen.dp(16f);
        addView(icon, iconParams);
        addView(name, nameParams);
      }
      RippleSupport.setTransparentSelector(this);
      Views.setClickable(this);
      rest();
    }

    void rest () {
      asked = false;
      removeCallbacks(rest);
      apply(model.resetName(false), subColor());
    }

    private void apply (@StringRes int text, int color) {
      name.setText(Lang.getString(text));
      name.setTextColor(color);
      icon.setColorFilter(Paints.getColorFilter(color));
    }

    /** True for the tap that means it. */
    boolean tapped () {
      if (asked) {
        rest();
        return true;
      }
      asked = true;
      apply(model.resetName(true), errorColor());
      postDelayed(rest, 4000L);
      return false;
    }
  }

  @SuppressLint("ViewConstructor")
  private static final class Row extends LinearLayout {
    private final Adapter adapter;
    /** The option itself, and its choices below it while they are folded out. */
    private final LinearLayout line, choices;
    private final ImageView arrow;
    private final ImageView icon;
    private final TextView name;
    private final ImageView eye;
    final ImageView handle;
    private @Nullable Item item;

    Row (Context context, Adapter adapter) {
      super(context);
      this.adapter = adapter;
      setOrientation(VERTICAL);
      setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      line = new LinearLayout(context);
      line.setGravity(Gravity.CENTER_VERTICAL);
      addView(line, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f)));
      choices = new LinearLayout(context);
      choices.setOrientation(VERTICAL);
      choices.setVisibility(GONE);
      addView(choices, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      icon = new ImageView(context);
      icon.setScaleType(ImageView.ScaleType.CENTER);
      icon.setColorFilter(Paints.getColorFilter(iconColor()));
      name = new TextView(context);
      style(name, XgramExpressive.TS_BODY_L, false, 16f);
      name.setTextColor(textColor());
      name.setSingleLine(true);
      name.setEllipsize(TextUtils.TruncateAt.END);
      name.setGravity(Gravity.CENTER_VERTICAL | Lang.gravity());
      arrow = button(context, R.drawable.baseline_keyboard_arrow_down_24, "");
      arrow.setVisibility(GONE);
      arrow.setOnClickListener(v -> toggleOpen());
      eye = button(context, R.drawable.baseline_visibility_24, "");
      eye.setOnClickListener(v -> {
        if (item != null) {
          adapter.toggleHidden(item);
        }
      });
      handle = new ImageView(context);
      handle.setScaleType(ImageView.ScaleType.CENTER);
      handle.setImageResource(XgramIconPack.map(R.drawable.baseline_drag_handle_24));
      handle.setColorFilter(Paints.getColorFilter(iconColor()));
      handle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // TalkBack has Move up and Move down
      final LayoutParams iconParams = new LayoutParams(Screen.dp(52f), ViewGroup.LayoutParams.MATCH_PARENT), nameParams = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
        arrowParams = new LayoutParams(Screen.dp(48f), Screen.dp(48f)), eyeParams = new LayoutParams(Screen.dp(48f), Screen.dp(48f)), handleParams = new LayoutParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT);
      if (Lang.rtl()) {
        line.addView(handle, handleParams);
        line.addView(eye, eyeParams);
        line.addView(arrow, arrowParams);
        line.addView(name, nameParams);
        line.addView(icon, iconParams);
      } else {
        line.addView(icon, iconParams);
        line.addView(name, nameParams);
        line.addView(arrow, arrowParams);
        line.addView(eye, eyeParams);
        line.addView(handle, handleParams);
      }
      ViewCompat.addAccessibilityAction(this, Lang.getString(R.string.XgramMenuEditUp), (v, args) -> item != null && adapter.step(item, -1));
      ViewCompat.addAccessibilityAction(this, Lang.getString(R.string.XgramMenuEditDown), (v, args) -> item != null && adapter.step(item, 1));
    }

    void bind (Item item) {
      final boolean isNew = this.item != item;
      this.item = item;
      setTag(item);
      if (isNew) {
        icon.setImageResource(item.icon != 0 ? XgramIconPack.map(item.icon) : 0);
        name.setText(item.name);
        name.setOnClickListener(item.choices != null ? v -> toggleOpen() : null);
        name.setClickable(item.choices != null);
        name.setImportantForAccessibility(item.choices != null ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_AUTO); // the arrow says it
        choices.removeAllViews();
        for (int i = 0; item.choices != null && i < item.choices.length; i++) {
          choices.addView(choice(item, i), new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f)));
        }
        turnTo = isOpen() ? 1f : 0f;
        turn.setValue(turnTo);
        turnArrow(turnTo);
      }
      sync();
    }

    private final XgramExpressive.Spring turn = new XgramExpressive.Spring(XgramExpressive.SPATIAL_FAST, 0f, (s, value) -> turnArrow(value));

    private float turnTo;

    private void turnArrow (float value) {
      arrow.setRotation(180f * value);
      choices.setAlpha(MathUtils.clamp((value - .4f) / .6f)); // once the rows below are out of the way
    }

    private void toggleOpen () {
      if (item != null) {
        adapter.toggleOpen(item);
      }
    }

    private boolean isOpen () {
      return item != null && item.choices != null && item.isOpen && item.place != HIDDEN;
    }

    /** One of the choices: a tick before the one it is, the words where the option's name begins. */
    private View choice (Item item, int index) {
      final Context context = getContext();
      final LinearLayout row = new LinearLayout(context);
      row.setGravity(Gravity.CENTER_VERTICAL);
      final ImageView tick = new ImageView(context);
      tick.setScaleType(ImageView.ScaleType.CENTER);
      tick.setImageResource(XgramIconPack.map(R.drawable.baseline_check_24));
      tick.setColorFilter(Paints.getColorFilter(accentColor()));
      final TextView label = new TextView(context);
      style(label, XgramExpressive.TS_BODY_L, false, 16f);
      label.setTextColor(textColor());
      label.setSingleLine(true);
      label.setEllipsize(TextUtils.TruncateAt.END);
      label.setGravity(Gravity.CENTER_VERTICAL | Lang.gravity());
      label.setText(item.choices != null ? item.choices[index] : null);
      final LayoutParams tickParams = new LayoutParams(Screen.dp(52f), ViewGroup.LayoutParams.MATCH_PARENT), labelParams = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
      if (Lang.rtl()) {
        labelParams.leftMargin = Screen.dp(16f);
        row.addView(label, labelParams);
        row.addView(tick, tickParams);
      } else {
        labelParams.rightMargin = Screen.dp(16f);
        row.addView(tick, tickParams);
        row.addView(label, labelParams);
      }
      RippleSupport.setTransparentSelector(row);
      Views.setClickable(row);
      row.setOnClickListener(v -> adapter.choose(item, index));
      row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
        @Override
        public void onInitializeAccessibilityNodeInfo (@NonNull View host, @NonNull android.view.accessibility.AccessibilityNodeInfo info) {
          super.onInitializeAccessibilityNodeInfo(host, info);
          info.setClassName("android.widget.RadioButton");
          info.setCheckable(true);
          info.setChecked(item.choice == index);
        }
      });
      return row;
    }

    /** The row says where its option is now. */
    void sync () {
      if (item == null) {
        return;
      }
      final boolean hidden = item.place == HIDDEN;
      icon.setColorFilter(Paints.getColorFilter(item.red ? errorColor() : iconColor()));
      name.setTextColor(item.red ? errorColor() : textColor());
      icon.setAlpha(hidden ? .6f : 1f);
      name.setAlpha(hidden ? .6f : 1f);
      eye.setImageResource(XgramIconPack.map(hidden ? R.drawable.baseline_eye_off_24 : R.drawable.baseline_visibility_24));
      eye.setVisibility(item.canHide ? VISIBLE : INVISIBLE);
      eye.setContentDescription(Lang.getString(hidden ? adapter.model.beside() != null ? R.string.XgramMenuEditShowHere : R.string.XgramMenuEditShow : R.string.XgramMenuEditHide, item.name));
      final boolean isOpen = isOpen();
      arrow.setVisibility(item.choices != null && !hidden ? VISIBLE : GONE);
      if (item.choices != null) {
        arrow.setContentDescription(item.name + ", " + item.choices[item.choice]);
        choices.setVisibility(isOpen ? VISIBLE : GONE);
        for (int i = 0; i < choices.getChildCount(); i++) {
          ((ViewGroup) choices.getChildAt(i)).getChildAt(Lang.rtl() ? 1 : 0).setVisibility(i == item.choice ? VISIBLE : INVISIBLE);
        }
        final float to = isOpen ? 1f : 0f;
        if (turnTo != to) {
          turnTo = to;
          turn.animateTo(to);
        }
      }
      ViewCompat.setStateDescription(this, item.place != item.home ? adapter.placeName(item.place) : null);
    }

    /** In the hand: on a surface of its own. */
    void setLifted (boolean lifted) {
      if (lifted) {
        final GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(Screen.dp(m3() ? XgramExpressive.CORNER_L : 0f));
        // Material's dragged layer on the card's own color. (A higher surface was no lighter than the card in the black theme.)
        shape.setColor(androidx.core.graphics.ColorUtils.compositeColors(XgramExpressive.withAlpha(textColor(), m3() ? .16f : .08f), surface(false) | 0xff000000));
        setBackground(m3() ? new android.graphics.drawable.InsetDrawable(shape, Screen.dp(8f), 0, Screen.dp(8f), 0) : shape);
      } else {
        setBackground(null);
      }
      setPadding(0, 0, 0, 0); // an inset background leaves its insets as padding
      setElevation(lifted ? Screen.dp(XgramExpressive.ELEVATION_3) : 0f);
    }
  }
}
