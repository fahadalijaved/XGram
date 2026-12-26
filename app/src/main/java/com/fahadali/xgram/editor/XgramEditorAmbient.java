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
package com.fahadali.xgram.editor;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * What lies around the photo in the editor with Frosted bars on, in place of plain black: the photo itself, far out of focus
 * and dark, over the whole screen, so that the see-through controls have something to shine through. Made once, a few dozen
 * pixels wide: stretched over the screen it is as smooth as a blur, and costs no more than a colour.
 */
public final class XgramEditorAmbient {
  private static final int SIZE = 48, RADIUS = 8;
  /**
   * How bright it is on average (of 255): a bright photo's is dimmed, so that the photo stays the brightest thing on the
   * screen, and a dark one's keeps its light, or nothing would shine through the controls.
   */
  private static final float LIGHT = 58f, MIN_GAIN = .34f, MAX_GAIN = 1.35f, SATURATION = 1.3f;

  private final int width, height;
  private final BitmapShader shader;
  private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
  private final Matrix matrix = new Matrix();
  private int viewWidth, viewHeight;

  private XgramEditorAmbient (Bitmap bitmap) {
    this.width = bitmap.getWidth();
    this.height = bitmap.getHeight();
    this.shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    paint.setShader(shader);
  }

  /** {@code degrees}: how far the photo is turned on the screen. Null when it can't be made. */
  @Nullable
  public static XgramEditorAmbient of (@Nullable Bitmap photo, int degrees) {
    if (photo == null || photo.isRecycled() || photo.getWidth() < 2 || photo.getHeight() < 2) {
      return null;
    }
    try {
      final float scale = (float) SIZE / Math.max(photo.getWidth(), photo.getHeight());
      final int width = Math.max(2, Math.round(photo.getWidth() * scale)), height = Math.max(2, Math.round(photo.getHeight() * scale));
      // By halves: in one step it would only see a few of the photo's pixels
      Bitmap small = photo;
      while (small.getWidth() > width * 4 && small.getHeight() > height * 4) {
        small = Bitmap.createScaledBitmap(small, small.getWidth() / 2, small.getHeight() / 2, true);
      }
      small = Bitmap.createScaledBitmap(small, width, height, true);
      final int[] pixels = new int[width * height];
      small.getPixels(pixels, 0, width, 0, 0, width, height);
      for (int i = 0; i < 2; i++) {
        blur(pixels, width, height, 1, width);
        blur(pixels, height, width, width, 1);
      }
      float sum = 0f;
      for (int color : pixels) {
        sum += ((color >> 16) & 0xff) * .3f + ((color >> 8) & 0xff) * .59f + (color & 0xff) * .11f;
      }
      final float gain = Math.max(MIN_GAIN, Math.min(MAX_GAIN, LIGHT / Math.max(1f, sum / pixels.length)));
      for (int i = 0; i < pixels.length; i++) {
        final int color = pixels[i];
        final float r = (color >> 16) & 0xff, g = (color >> 8) & 0xff, b = color & 0xff, grey = r * .3f + g * .59f + b * .11f;
        pixels[i] = 0xff000000 | tone(r, grey, gain) << 16 | tone(g, grey, gain) << 8 | tone(b, grey, gain);
      }
      Bitmap result = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
      if (degrees % 360 != 0) {
        final Matrix turn = new Matrix();
        turn.setRotate(degrees);
        result = Bitmap.createBitmap(result, 0, 0, width, height, turn, false);
      }
      return new XgramEditorAmbient(result);
    } catch (Throwable t) {
      return null; // black, as without it
    }
  }

  private static int tone (float c, float grey, float gain) {
    return Math.max(0, Math.min(255, Math.round((grey + (c - grey) * SATURATION) * gain)));
  }

  /** A box blur along one direction: {@code count} pixels {@code step} apart, in {@code lines} lines {@code next} apart. */
  private static void blur (int[] pixels, int count, int lines, int step, int next) {
    final int[] line = new int[count];
    for (int l = 0; l < lines; l++) {
      for (int i = 0; i < count; i++) {
        line[i] = pixels[l * next + i * step];
      }
      for (int i = 0; i < count; i++) {
        int r = 0, g = 0, b = 0;
        for (int d = -RADIUS; d <= RADIUS; d++) {
          final int color = line[Math.max(0, Math.min(count - 1, i + d))];
          r += (color >> 16) & 0xff;
          g += (color >> 8) & 0xff;
          b += color & 0xff;
        }
        final int n = RADIUS * 2 + 1;
        pixels[l * next + i * step] = 0xff000000 | (r / n) << 16 | (g / n) << 8 | (b / n);
      }
    }
  }

  /** Its part inside the rectangle, for a view of this size that covers the screen. */
  public void draw (@NonNull Canvas c, int viewWidth, int viewHeight, float left, float top, float right, float bottom, int alpha) {
    if (viewWidth <= 0 || viewHeight <= 0 || right <= left || bottom <= top || alpha <= 0) {
      return;
    }
    if (this.viewWidth != viewWidth || this.viewHeight != viewHeight) {
      this.viewWidth = viewWidth;
      this.viewHeight = viewHeight;
      // It fills the screen, its middle in the middle
      final float scale = Math.max((float) viewWidth / width, (float) viewHeight / height);
      matrix.setScale(scale, scale);
      matrix.postTranslate((viewWidth - width * scale) / 2f, (viewHeight - height * scale) / 2f);
      shader.setLocalMatrix(matrix);
    }
    paint.setAlpha(Math.min(255, alpha));
    c.drawRect(left, top, right, bottom, paint);
  }

  /**
   * The light of the photo on the page, for the glass of the controls around it ({@link com.fahadali.xgram.appearance.XgramFrost.Still}):
   * they show it instead of blurring what is behind them on every frame. The next photo's fades in over the last one's.
   * Main thread only.
   */
  public static final class Stage implements com.fahadali.xgram.appearance.XgramFrost.Still {
    public interface Source {
      /** The picture on the page now; null: none that is known, the light stays as it is. */
      @Nullable Bitmap photo ();
      @Nullable XgramEditorAmbient light (@NonNull Bitmap photo);
    }

    private static final long FADE = 220L;

    private final View page;
    private final Source source;
    private @Nullable XgramEditorAmbient now, before;
    /** The photo the light is of, or is being made of. */
    private @Nullable java.lang.ref.WeakReference<Bitmap> photo;
    private long since;
    private int version;

    public Stage (@NonNull View page, @NonNull Source source) {
      this.page = page;
      this.source = source;
    }

    /** The light of {@code photo} was made elsewhere (the editor's own, for what lies around the photo). */
    public void set (@Nullable Bitmap photo, @Nullable XgramEditorAmbient ambient) {
      this.photo = photo != null ? new java.lang.ref.WeakReference<>(photo) : null;
      if (now != ambient) {
        before = ambient != null && !com.fahadali.xgram.appearance.XgramMotion.reduce() ? now : null;
        now = ambient;
        since = android.os.SystemClock.uptimeMillis();
        version++;
        page.invalidate();
      }
    }

    /** Asked before each frame: another photo on the page is noticed here, and its light made once this frame is out. */
    private void look () {
      final Bitmap photo = source.photo();
      if (photo == null || this.photo != null && this.photo.get() == photo) {
        return;
      }
      this.photo = new java.lang.ref.WeakReference<>(photo);
      page.post(() -> {
        if (this.photo != null && this.photo.get() == photo) {
          final XgramEditorAmbient light = source.light(photo);
          if (light != null) {
            set(photo, light);
          }
        }
      });
    }

    @Override
    public int version () {
      look();
      if (now == null) {
        return 0;
      }
      if (before != null) { // another picture on each frame, until the new one is all there
        version++;
        if (android.os.SystemClock.uptimeMillis() - since >= FADE) {
          before = null;
        }
        page.postInvalidateOnAnimation();
      }
      return version;
    }

    @Override
    public void draw (@NonNull Canvas c, int width, int height, @NonNull android.graphics.RectF part) {
      if (now == null) {
        return;
      }
      int alpha = 255;
      if (before != null) {
        before.draw(c, width, height, part.left, part.top, part.right, part.bottom, 255);
        alpha = Math.round(255f * Math.min(1f, (android.os.SystemClock.uptimeMillis() - since) / (float) FADE));
      }
      now.draw(c, width, height, part.left, part.top, part.right, part.bottom, alpha);
    }
  }

  /** The whole of it, behind the photo. */
  @SuppressLint("ViewConstructor")
  public static final class Backdrop extends View {
    private @Nullable XgramEditorAmbient ambient;

    public Backdrop (Context context) {
      super(context);
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void set (@Nullable XgramEditorAmbient ambient) {
      this.ambient = ambient;
      invalidate();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (ambient != null) {
        ambient.draw(c, getWidth(), getHeight(), 0f, 0f, getWidth(), getHeight(), 255);
      }
    }

    @Override
    public boolean hasOverlappingRendering () {
      return false;
    }
  }
}
