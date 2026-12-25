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
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import me.vkryl.core.MathUtils;

/**
 * Rows of a menu that fold open and shut in place under a row with an arrow (MenuMoreWrap.xgramSetParts). The menu grows
 * and shrinks with them on the expressive spatial spring, the rows come in as it opens, and the arrow turns over.
 */
public final class XgramMenuFold extends LinearLayout {
  private final XgramExpressive.Spring spring;
  private final Arrow arrow;
  private boolean open;
  private int fullHeight;
  private @Nullable Runnable onOpened;

  /** {@code arrow}: the icon of the row that opens it (pointing down), drawn by {@link #arrow()}. */
  public XgramMenuFold (Context context, @NonNull Drawable arrow) {
    super(context);
    setOrientation(VERTICAL);
    this.arrow = new Arrow(arrow);
    this.spring = new XgramExpressive.Spring(XgramExpressive.SPATIAL_DEFAULT, 0f, (s, value) -> apply()).setThreshold(.002f);
    this.spring.setEndListener(() -> {
      if (open && onOpened != null) {
        onOpened.run();
      }
    });
    apply();
  }

  /** The arrow at the end of the row above, which turns with the fold. */
  public Drawable arrow () {
    return arrow;
  }

  public boolean isOpen () {
    return open;
  }

  /** Runs each time it has opened (to scroll it into sight). */
  public void setOnOpened (@Nullable Runnable onOpened) {
    this.onOpened = onOpened;
  }

  public void setOpen (boolean open, boolean animated) {
    this.open = open;
    if (animated && isAttachedToWindow()) {
      spring.animateTo(open ? 1f : 0f);
    } else {
      spring.setValue(open ? 1f : 0f);
      apply();
    }
  }

  /** How far it is open right now: 0 closed, 1 open. */
  public float openFactor () {
    return factor();
  }

  private float factor () {
    return MathUtils.clamp(spring.getValue());
  }

  private void apply () {
    final float factor = factor();
    arrow.turn(factor);
    final boolean closed = factor == 0f && !open;
    setImportantForAccessibility(closed ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    final float alpha = MathUtils.clamp((factor - .15f) / .85f);
    for (int i = 0; i < getChildCount(); i++) {
      getChildAt(i).setAlpha(alpha);
    }
    requestLayout();
  }

  /**
   * The height it needs, px: all its rows, also while they close. The menu's room is measured by it, and that only gets
   * smaller again once they are gone (with the first frame of closing, the menu jumped).
   */
  public int targetHeight () {
    if (!open && factor() == 0f) {
      return 0;
    }
    int height = 0;
    for (int i = 0; i < getChildCount(); i++) {
      final View row = getChildAt(i);
      if (row.getVisibility() != GONE && row.getLayoutParams() != null) {
        height += Math.max(0, row.getLayoutParams().height);
      }
    }
    return height;
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
    fullHeight = getMeasuredHeight();
    setMeasuredDimension(getMeasuredWidth(), Math.round(fullHeight * factor()));
  }

  @Override
  protected void dispatchDraw (Canvas canvas) {
    if (getHeight() < fullHeight) {
      canvas.save();
      canvas.clipRect(0, 0, getWidth(), getHeight());
      super.dispatchDraw(canvas);
      canvas.restore();
    } else {
      super.dispatchDraw(canvas);
    }
  }

  /** An icon that turns by half as the fold opens. */
  public static final class Arrow extends Drawable {
    private final Drawable icon;
    private float turned;

    public Arrow (Drawable icon) {
      this.icon = icon;
    }

    public void turn (float factor) {
      if (turned != factor) {
        turned = factor;
        invalidateSelf();
      }
    }

    @Override
    public void draw (@NonNull Canvas c) {
      icon.setBounds(getBounds());
      c.save();
      c.rotate(180f * turned, getBounds().exactCenterX(), getBounds().exactCenterY());
      icon.draw(c);
      c.restore();
    }

    @Override
    public int getIntrinsicWidth () {
      return icon.getIntrinsicWidth();
    }

    @Override
    public int getIntrinsicHeight () {
      return icon.getIntrinsicHeight();
    }

    @Override
    public void setAlpha (int alpha) {
      icon.setAlpha(alpha);
    }

    @Override
    public void setColorFilter (@Nullable ColorFilter filter) {
      icon.setColorFilter(filter);
      invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
