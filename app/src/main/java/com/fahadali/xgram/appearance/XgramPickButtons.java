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
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;

import com.fahadali.xgram.editor.XgramEditorPanel;

import org.thunderdog.challegram.tool.Screen;

/**
 * The top of a photo or video opened from the attach menu, with Expressive design: who it goes to on the left, on the right
 * how many are picked and whether this one is, Material 3 Expressive's connected buttons. 48dp high, at the places of the
 * photo editor's own top bar, on the same glass ({@link XgramFrost}). Main thread only.
 */
public final class XgramPickButtons {
  private XgramPickButtons () { }

  public static final float SIZE = 48f, EDGE = 16f, GAP = 4f;
  private static final float INNER = 10f, PRESSED = 14f;

  /** The row's top under the status bar ({@code topOffset}). */
  public static int top (int topOffset) {
    return topOffset + Screen.dp((XgramEditorPanel.TOP - SIZE) / 2f);
  }

  /** {@code part} from the right: 0 the check, 1 the count beside it. */
  public static void place (@NonNull FrameLayout.LayoutParams lp, int part, int topOffset) {
    lp.height = Screen.dp(SIZE);
    if (part == 0) {
      lp.width = Screen.dp(SIZE);
    }
    lp.rightMargin = Screen.dp(EDGE + part * (SIZE + GAP));
    lp.topMargin = top(topOffset);
  }

  /** What a part is drawn on: glass, or the dark scheme's surface; an own shape on its left and right side. */
  public static final class Surface {
    private final XgramFrost.Panel frost;
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float[] corners = new float[8];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** {@code first}: what is drawn before it lies behind the glass, the photo and not the buttons beside it. */
    public Surface (@NonNull View view, @NonNull View first) {
      this.frost = new XgramFrost.Panel(view).overMedia(first, .56f).calm(60L);
    }

    /** {@code over}: a color on top of the glass (0: none). The path stays the clip for what is drawn on it. */
    public Path draw (@NonNull Canvas c, float left, float right, float height, float leftCorner, float rightCorner, @ColorInt int over) {
      rect.set(left, 0f, right, height);
      corners[0] = corners[1] = corners[6] = corners[7] = leftCorner;
      corners[2] = corners[3] = corners[4] = corners[5] = rightCorner;
      path.rewind();
      path.addRoundRect(rect, corners, Path.Direction.CW);
      final int color = XgramM3MediaChrome.onMedia(XgramExpressive.SURFACE_CONTAINER_HIGH);
      if ((over >>> 24) != 0xff && !frost.draw(c, path, rect, color)) {
        paint.setColor(XgramExpressive.withAlpha(color, .9f));
        c.drawPath(path, paint);
      }
      if ((over >>> 24) != 0) {
        paint.setColor(over);
        c.drawPath(path, paint);
      }
      return path;
    }
  }

  /**
   * The check: a ring on glass, filled with the primary color once the photo is picked. Beside the count ({@code joined} 1)
   * its left corners are small until it is picked; while pressed all of them are.
   */
  public static void drawCheck (@NonNull Canvas c, @NonNull Surface surface, float size, float checked, float joined, float pressed) {
    final float full = size / 2f;
    float left = lerp(full, Screen.dpf(INNER), joined);
    left = lerp(lerp(left, full, checked), Screen.dpf(PRESSED), pressed);
    surface.draw(c, 0f, size, size, left, lerp(full, Screen.dpf(PRESSED), pressed), XgramExpressive.withAlpha(XgramM3MediaChrome.onMedia(XgramExpressive.PRIMARY), checked));
    if (checked < 1f) {
      ring.setStrokeWidth(Screen.dpf(2f));
      ring.setColor(XgramM3MediaChrome.white(1f - checked));
      c.drawCircle(full, full, Screen.dpf(10f) * (1f - .4f * checked), ring);
    }
    final float box = Screen.dpf(26f);
    XgramM3Controls.drawCheckMark(c, full - box / 2f, full - box / 2f, box, checked, XgramM3MediaChrome.onMedia(XgramExpressive.ON_PRIMARY), Screen.dp(2.5f));
  }

  private static final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
  static {
    ring.setStyle(Paint.Style.STROKE);
  }

  /** The count's button from {@code left} to {@code right}; its path clips the numerals as they roll. */
  public static Path drawCount (@NonNull Canvas c, @NonNull Surface surface, float left, float right, float size, float pressed) {
    return surface.draw(c, left, right, size, lerp(size / 2f, Screen.dpf(PRESSED), pressed), lerp(Screen.dpf(INNER), Screen.dpf(PRESSED), pressed), 0);
  }

  private static float lerp (float a, float b, float f) {
    return a + (b - a) * f;
  }

  /** The press of one part: its corners tighten on the fast spring and let go again. */
  public static final class Press implements me.vkryl.android.animator.FactorAnimator.Target {
    private final View view;
    private final me.vkryl.android.animator.BoolAnimator animator;
    private float factor;

    public Press (@NonNull View view) {
      this.view = view;
      this.animator = new me.vkryl.android.animator.BoolAnimator(0, this, me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR, 180L);
    }

    public void set (boolean pressed) {
      if (animator.getValue() != pressed) {
        XgramAppMotion.use(animator, XgramExpressive.SPATIAL_FAST, true);
        animator.setValue(pressed, view.isAttachedToWindow() && !XgramMotion.reduce());
      }
    }

    public float get () {
      return Math.max(0f, Math.min(1f, factor));
    }

    @Override
    public void onFactorChanged (int id, float factor, float fraction, me.vkryl.android.animator.FactorAnimator callee) {
      this.factor = factor;
      view.invalidate();
    }

    @Override
    public void onFactorChangeFinished (int id, float finalFactor, me.vkryl.android.animator.FactorAnimator callee) { }
  }
}
