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

import org.thunderdog.challegram.theme.ThemeManager;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramAmoled;
import org.thunderdog.challegram.theme.Theme;
import android.graphics.Matrix;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramFrost;

import org.thunderdog.challegram.tool.Screen;

/**
 * Message box and sending › Floating message box: the field and the reply above it lie on the messages, which go on under
 * them, without the bar behind (MessagesController.xgramIsBoxFloating). This draws one of those parts.
 */
public final class XgramFloatingBox {
  private XgramFloatingBox () { }

  private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static final Paint flatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private static final Path line = new Path();
  private static final RectF lineRect = new RectF();
  private static final Matrix lineMatrix = new Matrix();
  private static int shadowRadius;

  /**
   * {@code shape} in {@code color} with a thin outline (a bubble of the same colour may lie under it, and on black no shadow
   * shows) and a small shadow, or in a light theme the soft one of {@link Shadow}, which is drawn behind it; with Frosted bars
   * on, the messages under it shine through.
   *
   * @param joinTop    how far it has grown together with the part above it (0..1): no shadow on that one
   * @param joinBottom another part goes on right below, and draws the line between the two
   */
  public static void draw (@NonNull Context context, @NonNull Canvas c, @NonNull Path shape, @NonNull RectF bounds, @ColorInt int color, @Nullable XgramFrost.Panel frost, float joinTop, boolean joinBottom) {
    final int saved = c.save();
    final float around = Screen.dp(12f);
    c.clipRect(bounds.left - around, bounds.top - around * (1f - joinTop), bounds.right + around, bounds.bottom + (joinBottom ? 0f : around));
    drawSurface(context, c, shape, bounds, color, frost);
    final float width = Math.max(1, Screen.dp(1f)), half = width / 2f;
    lineRect.set(bounds.left + half, bounds.top + half, bounds.right - half, joinBottom ? bounds.bottom + width : bounds.bottom - half);
    if (lineRect.width() > 0f && lineRect.height() > 0f && lineMatrix.setRectToRect(bounds, lineRect, Matrix.ScaleToFit.FILL)) {
      shape.transform(lineMatrix, line);
      linePaint.setStyle(Paint.Style.STROKE);
      linePaint.setStrokeWidth(width);
      linePaint.setColor((Theme.textAccentColor() & 0xffffff) | (outlineAlpha() << 24));
      c.drawPath(line, linePaint);
    }
    c.restoreToCount(saved);
  }

  /** The floating bar's at the bottom of the main screen: the two look the same. */
  public static @ColorInt int color () {
    return !XgramExpressive.isEnabled() ? Theme.fillingColor() :
      XgramExpressive.color(XgramAmoled.floatingRole(ThemeManager.instance().isCurrentThemeDark() ? XgramExpressive.SURFACE_CONTAINER_HIGH : XgramExpressive.SURFACE_CONTAINER_LOWEST));
  }

  /** In a light theme the shadow does most of it, on black only the outline shows. */
  private static int outlineAlpha () {
    return ThemeManager.instance().isCurrentThemeDark() ? 0x24 : 0x0f; // 14%, 6%
  }

  private static void drawSurface (@NonNull Context context, @NonNull Canvas c, @NonNull Path shape, @NonNull RectF bounds, @ColorInt int color, @Nullable XgramFrost.Panel frost) {
    final int radius = Screen.dp(5f);
    if (shadowRadius != radius && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) { // below, shadows only work in software
      shadowRadius = radius;
      paint.setShadowLayer(radius, 0f, Screen.dp(1f), 0x24000000);
    }
    final Paint paint = hasSoftShadow() ? flatPaint : XgramFloatingBox.paint;
    paint.setColor(color | 0xff000000);
    if (frost != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && XgramFrost.on(context)) {
      // The shadow only goes around it: under a see-through part it would darken the middle
      final int save = c.save();
      c.clipOutPath(shape);
      c.drawPath(shape, paint);
      c.restoreToCount(save);
      if (frost.draw(c, shape, bounds, color)) {
        return;
      }
    }
    c.drawPath(shape, paint);
  }

  /** White on a nearly white chat: in a light theme only a real shadow lifts it off (the owner's choice of three, 28 Dec 2026). */
  private static boolean hasSoftShadow () {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !ThemeManager.instance().isCurrentThemeDark();
  }

  /**
   * The soft shadow of a floating box in a light theme: a wide faint one and a small one close to the edge. In a view of its
   * own between the messages and the box, as large as the chat: the box's own views end 4.5dp away from it, and cut it off
   * there. One for the field and the reply above it together, so nothing shows where the two meet.
   */
  public static final class Shadow extends View implements ViewTreeObserver.OnPreDrawListener {
    /** Where the box will be in the frame to come. */
    public interface Source {
      /** The box in the coordinates of this view's parent. Returns the radius of its corners, or 0 when nothing floats. */
      float at (@NonNull RectF out);
    }

    private static final float WIDE_SIGMA = 8f, WIDE_DOWN = 4f, CLOSE_SIGMA = 2f, CLOSE_DOWN = 1f; // dp
    private static final int WIDE_COLOR = 0x26000000, CLOSE_COLOR = 0x21000000; // 15%, 13%

    private final Source source;
    private final RectF box = new RectF(), next = new RectF();
    private final Path shape = new Path();
    private final Paint wide = new Paint(Paint.ANTI_ALIAS_FLAG), close = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float radius, density;
    private @Nullable ViewTreeObserver observer;

    public Shadow (@NonNull Context context, @NonNull Source source) {
      super(context);
      this.source = source;
      wide.setColor(WIDE_COLOR);
      close.setColor(CLOSE_COLOR);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** The box in this view's coordinates. Returns the radius of its corners, or 0 when nothing floats. */
    public float boxAt (@NonNull RectF out) {
      final float r = source.at(out);
      out.offset(-getLeft(), -getTop());
      return r;
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      observer = getViewTreeObserver();
      observer.addOnPreDrawListener(this);
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      final ViewTreeObserver live = observer != null && observer.isAlive() ? observer : getViewTreeObserver();
      live.removeOnPreDrawListener(this);
      observer = null;
    }

    /** Before each frame, as the box moves with the keyboard, grows with its text and makes room for the send button. */
    @Override
    public boolean onPreDraw () {
      final float r = hasSoftShadow() ? source.at(next) : 0f;
      if (r > 0f) {
        next.offset(-getLeft(), -getTop());
      }
      if (radius != r || r > 0f && !box.equals(next)) { // only when it changed: this asks for the frame after it, too
        radius = r;
        box.set(next);
        invalidate();
      }
      return true;
    }

    private static BlurMaskFilter blur (float sigmaDp) {
      return new BlurMaskFilter(Math.max(1f, (Screen.dpf(sigmaDp) - .5f) / .57735f), BlurMaskFilter.Blur.NORMAL); // how Android turns a radius into a sigma
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (radius <= 0f || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        return;
      }
      if (density != Screen.density()) {
        density = Screen.density();
        wide.setMaskFilter(blur(WIDE_SIGMA));
        close.setMaskFilter(blur(CLOSE_SIGMA));
      }
      // Not under the box itself: with Frosted bars on it would show through it. A little of it is, so that no light edge is left
      final float in = Screen.dpf(.5f);
      shape.rewind();
      shape.addRoundRect(box.left + in, box.top + in, box.right - in, box.bottom - in, Math.max(0f, radius - in), Math.max(0f, radius - in), Path.Direction.CW);
      final int save = c.save();
      c.clipOutPath(shape);
      c.translate(0f, Screen.dpf(WIDE_DOWN));
      c.drawRoundRect(box, radius, radius, wide);
      c.translate(0f, Screen.dpf(CLOSE_DOWN) - Screen.dpf(WIDE_DOWN));
      c.drawRoundRect(box, radius, radius, close);
      c.restoreToCount(save);
    }
  }
}
