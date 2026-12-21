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
 * File created on 12/06/2024
 */

package org.thunderdog.challegram.widget;

import android.content.Context;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.RelativeLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.tool.Keyboard;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.BitwiseUtils;
import me.vkryl.core.lambda.RunnableFloat;

public class KeyboardFrameLayout extends FrameLayoutFix implements ViewTreeObserver.OnPreDrawListener, FactorAnimator.Target {

  private static final int FLAG_VISIBLE = 1;
  private static final int FLAG_HIDE_BY_DETACH_VIEW = 1 << 1;
  private int flags;

  public final @NonNull KeyboardFrameLayoutContent contentView;
  private ViewGroup parentViewForAttachedMode;
  private ViewGroup parentViewForDetachedMode;


    public KeyboardFrameLayout (@NonNull Context context) {
    super(context);

    contentView = new KeyboardFrameLayoutContent(context);
    contentView.setKeyboardView(this);
    addContentViewToSelf();
  }

  public void setParentView (ViewGroup parentViewForAttachedMode, ViewGroup parentViewForDetachedMode, ViewGroup parentViewForFreezeRender) {
    this.parentViewForAttachedMode = parentViewForAttachedMode;
    this.parentViewForDetachedMode = parentViewForDetachedMode;

    parentViewForFreezeRender.addOnAttachStateChangeListener(freezeRenderAttachListener);
    if (parentViewForFreezeRender.getWindowToken() != null) {
      parentViewForFreezeRender.getViewTreeObserver().addOnPreDrawListener(this);
    }
  }

  private final View.OnAttachStateChangeListener freezeRenderAttachListener =
    new View.OnAttachStateChangeListener() {
      @Override
      public void onViewAttachedToWindow (@NonNull View view) {
        view.getViewTreeObserver().addOnPreDrawListener(KeyboardFrameLayout.this);
      }

      @Override
      public void onViewDetachedFromWindow (@NonNull View view) {
        view.getViewTreeObserver().removeOnPreDrawListener(KeyboardFrameLayout.this);
      }
    };

  public void useHideByDetachView () {
    this.flags = BitwiseUtils.setFlag(flags, FLAG_HIDE_BY_DETACH_VIEW, true);
  }

  public void rebuildLayout () {
    // Nothing to do?
  }

  public void setVisible (boolean visible) {
    final boolean oldVisible = BitwiseUtils.hasFlag(flags, FLAG_VISIBLE);
    if (oldVisible != visible) {
      flags = BitwiseUtils.setFlag(flags, FLAG_VISIBLE, visible);
      setVisibleImpl(visible);
      requestLayout();
    }
  }

  private void setVisibleImpl (boolean visible) {
    if (BitwiseUtils.hasFlag(flags, FLAG_HIDE_BY_DETACH_VIEW)) {
      if (visible) {
        final ViewParent parent = getParent();
        if (parent != null) {
          ((ViewGroup) parent).removeView(this);
        }
        parentViewForAttachedMode.addView(this);
      } else {
        parentViewForAttachedMode.removeView(this);
        parentViewForAttachedMode.requestLayout();
      }
    } else {
      setVisibility(visible ? VISIBLE : GONE);
    }
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(getKeyboardHeight() + xgramDragRoom, MeasureSpec.EXACTLY));
  }

  private static final int STATE_NONE = 0;
  private static final int STATE_AWAITING_SHOW = 1;
  private static final int STATE_AWAITING_HIDE = 2;

  private int keyboardState;

  public void showKeyboard (android.widget.EditText input) {
    keyboardState = STATE_AWAITING_SHOW;
    Keyboard.show(input);
  }

  public void hideKeyboard (android.widget.EditText input) {
    keyboardState = STATE_AWAITING_HIDE;
    Keyboard.hide(input);
  }

  public void onKeyboardStateChanged (boolean visible) {
    if (keyboardState == STATE_AWAITING_SHOW && visible) {
      framesDropped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N ? 45 : 55;
    } else if (keyboardState == STATE_AWAITING_HIDE && !visible) {
      keyboardState = STATE_NONE;
    }
    contentView.setKeyboardVisible(visible);
    contentView.requestLayout();
  }

  private int framesDropped;

  @Override
  public boolean onPreDraw () {
    if (keyboardState == STATE_AWAITING_SHOW || keyboardState == STATE_AWAITING_HIDE) {
      if (++framesDropped >= 60) {
        framesDropped = 0;
        keyboardState = STATE_NONE;
        return true;
      }
      return false;
    }

    return true;
  }



  /* * */

  private static final int ANIMATOR_ADDITIONAL_HEIGHT = 0;

  private final FactorAnimator offset = new FactorAnimator(ANIMATOR_ADDITIONAL_HEIGHT, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 1000L);
  private Runnable afterAnimationFinish;

  private RunnableFloat updateTranslationListener;

  public void setUpdateTranslationListener (RunnableFloat updateTranslationListener) {
    this.updateTranslationListener = updateTranslationListener;
  }

  public void requestAdditionalHeight (int height, @Nullable Runnable doAfter) {
    offset.setDuration(300L); // XGram: Telegram's 300 ms for the panel growing to the whole chat (was 1 s)
    offset.setInterpolator(org.thunderdog.challegram.charts.CubicBezierInterpolator.EASE_OUT_QUINT);
    setContentAdditionalHeight(height, false);
    afterAnimationFinish = doAfter;
    offset.animateTo(height);
  }

  private void removeContentView () {
    final ViewParent parent = contentView.getParent();
    if (parent != null) {
      ((ViewGroup) parent).removeView(contentView);
    }
  }

  private void addContentViewToSelf () {
    if (contentView.getParent() == this) {
      return; // XGram: it's there: taken out and put back, its lists start over
    }
    removeContentView();

    contentView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    addView(contentView);
  }

  private int extraBottomInset, extraBottomInsetWithoutIme;

  public void setExtraBottomInset (int extraBottomInset, int extraBottomInsetWithoutIme) {
    if (this.extraBottomInset != extraBottomInset || this.extraBottomInsetWithoutIme != extraBottomInsetWithoutIme) {
      this.extraBottomInset = extraBottomInset;
      this.extraBottomInsetWithoutIme = extraBottomInsetWithoutIme;
      ViewGroup.LayoutParams layoutParams = contentView.getLayoutParams();
      if (layoutParams.height != ViewGroup.LayoutParams.MATCH_PARENT) {
        layoutParams.height = getKeyboardHeight();
        contentView.setLayoutParams(layoutParams);
      }
      contentView.emojiLayout.setExtraBottomInset(extraBottomInset, extraBottomInsetWithoutIme);
      requestLayout();
    }
  }

  private int getKeyboardHeight () {
    return Keyboard.getSize() + extraBottomInset;
  }

  /** XGram: how tall the panel is in its place (not pulled up over the chat). */
  public int xgramPanelHeight () {
    return getKeyboardHeight();
  }

  /** XGram: the panel is as tall as it was going to be at once (it goes away, or something takes its place). */
  public void xgramEndAdditionalHeight () {
    if (offset.isAnimating()) {
      offset.forceFactor(offset.getToFactor());
    }
  }

  /**
   * XGram: how far the chat is moved down now (px): one pulled up over the chat is no longer in the message box's row
   * (addContentViewToParent), so it moves by itself.
   */
  public void xgramSetSlide (float slide) {
    if (this.xgramSlide != slide) {
      this.xgramSlide = slide;
      applyContentTranslation();
    }
  }

  private float xgramSlide;

  // XGram: the panel under the finger that pulls it up over the chat, or back down (MessagesController.xgramOnPanelDrag).
  // On its way up from its place it's laid out as tall as it can get, its end below the screen, and only moves from there:
  // it changes its parent (addContentViewToParent) once the finger let go, not under it.

  private int xgramDragRoom;
  private boolean xgramDragging;

  /** How much taller than its place the panel is laid out in it while it's pulled up (px). */
  public void xgramSetDragRoom (int room) {
    if (this.xgramDragRoom != room) {
      this.xgramDragRoom = room;
      requestLayout();
      applyContentTranslation();
    }
  }

  /** The panel grows or goes back to its place by itself now. */
  public boolean xgramIsResizing () {
    return offset.isAnimating();
  }

  /** The panel {@code offset} px over its place. */
  public void xgramDragTo (float offset) {
    xgramDragging = true; // not the end of an animation (onFactorChangeFinished)
    this.offset.forceFactor(offset);
    xgramDragging = false;
  }

  /** XGram: the room for the navigation bar in the panel's height. */
  int xgramBottomInset () {
    return extraBottomInset;
  }

  private void addContentViewToParent () {
    if (contentView.getParent() == parentViewForDetachedMode) {
      return; // XGram: at the end of its way up too: taken out and put back, its stickers blinked
    }
    removeContentView();

    if (parentViewForDetachedMode instanceof RelativeLayout) {
      RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, getKeyboardHeight());
      params.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
      contentView.setLayoutParams(params);
    } else {
      contentView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.BOTTOM));
    }

    parentViewForDetachedMode.addView(contentView);
  }

  private void setContentAdditionalHeight (int additionalHeight, boolean isFinal) {
    final int oldAdditionalHeight = contentView.getAdditionalHeight();

    if (additionalHeight != oldAdditionalHeight || isFinal) {
      if (additionalHeight > oldAdditionalHeight || isFinal) {
        contentView.setAdditionalHeight(additionalHeight);
        if (additionalHeight > 0) {
          addContentViewToParent();
          contentView.setAllowCustomHeight(true);
        } else {
          if (isFinal) {
            contentView.setAllowCustomHeight(false);
            addContentViewToSelf();
          }
        }
        contentView.requestLayout();
      }
      checkContentTranslationY();
    }
  }

  private void checkContentTranslationY () {
    final float offset = getLayoutTranslationOffset();
    applyContentTranslation();
    if (updateTranslationListener != null) {
      updateTranslationListener.runWithFloat(-offset);
    }
  }

  private void applyContentTranslation () {
    final float offset = getLayoutTranslationOffset();
    final boolean detached = contentView.getParent() != this; // else it moves with the message box's row
    contentView.setTranslationY(detached ? contentView.getAdditionalHeight() - offset + xgramSlide : 0f);
    contentView.emojiLayout.xgramSetHiddenBottom(Math.max(0f, (detached ? contentView.getAdditionalHeight() : xgramDragRoom) - offset));
  }

  public float getLayoutTranslationOffset () {
    return offset.getFactor();
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    if (id == ANIMATOR_ADDITIONAL_HEIGHT) {
      checkContentTranslationY();
    }
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
    if (id == ANIMATOR_ADDITIONAL_HEIGHT && !xgramDragging) {
      int height = (int) finalFactor;
      setContentAdditionalHeight(height, true);
      if (afterAnimationFinish != null) {
        afterAnimationFinish.run();
      }
    }
  }
}
