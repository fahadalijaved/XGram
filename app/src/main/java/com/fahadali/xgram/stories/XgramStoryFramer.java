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
package com.fahadali.xgram.stories;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3MediaChrome;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.media.XgramFullScreenDialog;
import com.fahadali.xgram.media.XgramLoadingView;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import java.io.File;
import java.io.FileOutputStream;

/**
 * XGram: before a photo story is posted, the photo is placed in the story's 9:16 frame as in Telegram: pinch to zoom,
 * drag to move, double-tap to switch between the whole photo and filling the frame. What's left of the frame shows the
 * photo blurred and dimmed. Next renders the 1080x1920 story exactly as framed.
 */
final class XgramStoryFramer {
  interface Callback {
    /** The framed story (a JPEG path), or null when it couldn't be saved. Not called when it was cancelled. */
    void onFramed (@Nullable String path);
  }

  static final int OUT_W = 1080, OUT_H = 1920;

  /** How long the framer stays over the page that opens under it, so the screen before it doesn't show in between. */
  private static final long COVER_MS = 250L;

  private XgramStoryFramer () { }

  /** {@code photo} is decoded already (up to about twice the frame's size, for zooming in); the framer frees it. */
  static void show (@NonNull Context context, @NonNull Bitmap photo, @NonNull File outDir, @NonNull Callback callback) {
    final XgramFullScreenDialog dialog = new XgramFullScreenDialog(context, 0xff000000, false);

    final FrameLayout root = new FrameLayout(context);

    final FrameView frameView = new FrameView(context, photo);
    final FrameLayout.LayoutParams frameParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    frameParams.bottomMargin = Screen.dp(72f);
    frameParams.topMargin = Screen.dp(4f);
    root.addView(frameView, frameParams);

    final XgramLoadingView loadingView = new XgramLoadingView(context,
      XgramM3MediaChrome.onMedia(XgramExpressive.ON_PRIMARY_CONTAINER), XgramM3MediaChrome.onMedia(XgramExpressive.PRIMARY_CONTAINER));
    final FrameLayout.LayoutParams loadingParams = new FrameLayout.LayoutParams(Screen.dp(XgramLoadingView.SIZE_DP), Screen.dp(XgramLoadingView.SIZE_DP), Gravity.CENTER);
    loadingParams.bottomMargin = Screen.dp(68f);
    root.addView(loadingView, loadingParams);

    final LinearLayout bar = new LinearLayout(context);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(72f), Gravity.BOTTOM));

    final TextView cancel = button(context, Lang.getString(R.string.Cancel), false);
    final TextView fill = button(context, Lang.getString(R.string.XgramStoryFill), false);
    final TextView next = button(context, Lang.getString(R.string.XgramStoryNext), true);
    bar.addView(cancel);
    View space = new View(context);
    bar.addView(space, new LinearLayout.LayoutParams(0, 1, 1f));
    bar.addView(fill);
    LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    nextParams.leftMargin = Screen.dp(8f);
    bar.addView(next, nextParams);

    final Runnable updateFill = () -> fill.setText(Lang.getString(frameView.isFilling() ? R.string.XgramStoryFit : R.string.XgramStoryFill));
    updateFill.run();
    if (!frameView.canFill()) {
      fill.setVisibility(View.GONE); // the photo is the frame's shape already: nothing to switch
    }
    frameView.onModeChanged = updateFill;
    fill.setOnClickListener(v -> frameView.toggle());
    cancel.setOnClickListener(v -> dialog.close());
    final boolean[] rendering = new boolean[1];
    next.setOnClickListener(v -> {
      if (rendering[0] || !dialog.isOpen()) {
        return;
      }
      rendering[0] = true;
      frameView.lock();
      loadingView.setLoading(true);
      for (View view : new View[] {fill, next}) {
        view.setEnabled(false);
        view.animate().alpha(.5f).setDuration(120L).start();
      }
      final Matrix matrix = frameView.outputMatrix();
      new Thread(() -> {
        final String path = render(photo, matrix, outDir);
        UI.post(() -> {
          rendering[0] = false;
          if (!dialog.isOpen()) {
            photo.recycle(); // cancelled meanwhile
            return;
          }
          loadingView.setLoading(false);
          if (path == null) {
            dialog.close();
            callback.onFramed(null);
            return;
          }
          callback.onFramed(path);
          root.postDelayed(dialog::close, COVER_MS);
        });
      }, "XgramStoryFrame").start();
    });
    dialog.setOnDismissListener(d -> {
      if (!rendering[0]) {
        photo.recycle();
      }
    });

    dialog.setPage(root);
    dialog.show();
    if (!dialog.isOpen()) {
      photo.recycle(); // the activity is going away
    }
  }

  private static TextView button (Context context, CharSequence text, boolean filled) {
    final TextView view = new TextView(context);
    view.setText(text);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    view.setGravity(Gravity.CENTER);
    view.setSingleLine(true);
    view.setMinHeight(Screen.dp(48f));
    view.setPadding(Screen.dp(20f), 0, Screen.dp(20f), 0);
    if (XgramExpressive.isEnabled()) {
      // Over black whatever the theme: the dark scheme's roles
      XgramExpressive.applyText(view, XgramExpressive.TS_LABEL_L, false);
      view.setTextColor(filled ? XgramM3MediaChrome.onMedia(XgramExpressive.ON_PRIMARY) : 0xffffffff);
      XgramExpressive.attachPressMorph(view, filled ? XgramM3MediaChrome.onMedia(XgramExpressive.PRIMARY) : XgramM3MediaChrome.white(.16f), XgramExpressive.CORNER_FULL, XgramExpressive.CORNER_M);
    } else {
      view.setTextColor(0xffffffff);
      final GradientDrawable shape = new GradientDrawable(), mask = new GradientDrawable();
      shape.setCornerRadius(Screen.dp(24f));
      shape.setColor(filled ? 0xff5fa8f0 : 0x33ffffff);
      mask.setCornerRadius(Screen.dp(24f));
      mask.setColor(0xffffffff);
      view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), shape, mask));
    }
    return view;
  }

  /** The story as framed: the photo blurred and dimmed behind, the photo where it was placed, 1080x1920. */
  @Nullable
  private static String render (Bitmap photo, Matrix matrix, File outDir) {
    try {
      final Bitmap frame = Bitmap.createBitmap(OUT_W, OUT_H, Bitmap.Config.ARGB_8888);
      final Canvas canvas = new Canvas(frame);
      final Bitmap backdrop = newBackdrop(photo);
      drawBackdrop(canvas, backdrop, new RectF(0f, 0f, OUT_W, OUT_H), new RectF(), newBackdropPaint());
      if (backdrop != photo) {
        backdrop.recycle();
      }
      canvas.drawBitmap(photo, matrix, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
      if (!outDir.isDirectory() && !outDir.mkdirs()) {
        return null;
      }
      final File file = new File(outDir, "story_" + System.currentTimeMillis() + ".jpg");
      try (FileOutputStream out = new FileOutputStream(file)) {
        frame.compress(Bitmap.CompressFormat.JPEG, 97, out);
      }
      frame.recycle();
      return file.getAbsolutePath();
    } catch (Throwable t) {
      return null;
    }
  }

  /** The photo drawn tiny: stretched over the frame, it's the blurred backdrop. */
  private static Bitmap newBackdrop (Bitmap photo) {
    final float pw = photo.getWidth(), ph = photo.getHeight();
    final float cover = Math.max(OUT_W / pw, OUT_H / ph);
    return Bitmap.createScaledBitmap(photo, Math.max(1, Math.round(pw * cover / 24f)), Math.max(1, Math.round(ph * cover / 24f)), true);
  }

  private static Paint newBackdropPaint () {
    final ColorMatrix dim = new ColorMatrix();
    dim.setScale(0.55f, 0.55f, 0.55f, 1f);
    final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    paint.setColorFilter(new ColorMatrixColorFilter(dim));
    return paint;
  }

  /** The backdrop filling {@code frame}, dimmed ({@code out} is scratch). */
  private static void drawBackdrop (Canvas canvas, Bitmap backdrop, RectF frame, RectF out, Paint paint) {
    final float cover = Math.max(frame.width() / backdrop.getWidth(), frame.height() / backdrop.getHeight());
    final float w = backdrop.getWidth() * cover, h = backdrop.getHeight() * cover;
    out.set(frame.centerX() - w / 2f, frame.centerY() - h / 2f, frame.centerX() + w / 2f, frame.centerY() + h / 2f);
    canvas.drawBitmap(backdrop, null, out, paint);
  }

  /**
   * The 9:16 frame with the photo in it, moved and zoomed by touch. The placement is kept relative to the frame (sizes
   * and offsets in frame widths), so it stays as it was when the frame changes its size: the phone turned, folded or
   * unfolded while the photo is being placed.
   */
  private static final class FrameView extends View {
    private static final float FRAME_H = 16f / 9f; // in frame widths
    /** At least this share of the photo (or of the frame) stays in the frame once let go. */
    private static final float KEEP_IN = .3f;

    private final Bitmap photo, backdrop;
    private final Paint backdropPaint = newBackdropPaint();
    private final RectF backdropRect = new RectF();
    private final Matrix matrix = new Matrix(); // photo → frame (frame's own coordinates)
    private final RectF frame = new RectF();
    private final Path clip = new Path();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private final float aspect; // the photo's height over its width
    private float size, offsetX, offsetY; // the photo's width, and its centre from the frame's centre, in frame widths
    private boolean filling, locked;
    private float lastX, lastY, lastFocusX, lastFocusY;
    private boolean dragging;
    private @Nullable ValueAnimator animator;
    @Nullable Runnable onModeChanged;

    FrameView (Context context, Bitmap photo) {
      super(context);
      this.photo = photo;
      this.backdrop = newBackdrop(photo);
      this.aspect = photo.getHeight() / (float) photo.getWidth();
      // Portrait photos fill the frame; wider ones start whole (double-tap or Fill to crop)
      this.filling = photo.getHeight() >= photo.getWidth();
      this.size = filling ? fillSize() : fitSize();
      scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
        @Override
        public boolean onScaleBegin (@NonNull ScaleGestureDetector detector) {
          lastFocusX = detector.getFocusX();
          lastFocusY = detector.getFocusY();
          return !frame.isEmpty();
        }

        @Override
        public boolean onScale (@NonNull ScaleGestureDetector detector) {
          final float w = frame.width();
          final float focusX = (detector.getFocusX() - frame.centerX()) / w, focusY = (detector.getFocusY() - frame.centerY()) / w;
          // The photo follows both fingers: it moves with the point between them and grows around it
          offsetX += (detector.getFocusX() - lastFocusX) / w;
          offsetY += (detector.getFocusY() - lastFocusY) / w;
          lastFocusX = detector.getFocusX();
          lastFocusY = detector.getFocusY();
          final float to = Math.max(fitSize() * .5f, Math.min(fillSize() * 5f, size * detector.getScaleFactor()));
          final float factor = to / size;
          size = to;
          offsetX = focusX + (offsetX - focusX) * factor;
          offsetY = focusY + (offsetY - focusY) * factor;
          updateMatrix();
          return true;
        }
      });
      scaleDetector.setQuickScaleEnabled(false); // a double tap switches Fill and Fit
      gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
        @Override
        public boolean onDoubleTap (@NonNull MotionEvent e) {
          toggle();
          return true;
        }
      });
    }

    private float fitSize () {
      return Math.min(1f, FRAME_H / aspect);
    }

    private float fillSize () {
      return Math.max(1f, FRAME_H / aspect);
    }

    boolean isFilling () {
      return filling;
    }

    /** Whether the whole photo and the filled frame differ. */
    boolean canFill () {
      return fillSize() / fitSize() > 1.01f;
    }

    void toggle () {
      if (locked) {
        return;
      }
      filling = !filling;
      animateTo(filling ? fillSize() : fitSize(), 0f, 0f);
      if (onModeChanged != null) {
        onModeChanged.run();
      }
    }

    /** The photo stays where it is from now on (where it was going, if it moves): the story is being made of it. */
    void lock () {
      if (animator != null) {
        animator.end();
      }
      locked = true;
    }

    private void animateTo (float toSize, float toX, float toY) {
      cancelAnimator();
      if (XgramMotion.reduce() || frame.isEmpty()) {
        size = toSize;
        offsetX = toX;
        offsetY = toY;
        updateMatrix();
        return;
      }
      final float fromSize = size, fromX = offsetX, fromY = offsetY;
      final ValueAnimator next = ValueAnimator.ofFloat(0f, 1f);
      if (XgramExpressive.isEnabled()) {
        XgramMotion.applySpring(next, XgramExpressive.SPATIAL_DEFAULT, 0f, 700L);
      } else {
        next.setDuration(200L);
        next.setInterpolator(new DecelerateInterpolator(1.5f));
      }
      next.addUpdateListener(a -> {
        final float f = (float) a.getAnimatedValue();
        size = Math.max(.01f, XgramMotion.lerp(fromSize, toSize, f));
        offsetX = XgramMotion.lerp(fromX, toX, f);
        offsetY = XgramMotion.lerp(fromY, toY, f);
        updateMatrix();
      });
      next.addListener(new AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (Animator animation) {
          if (animator == animation) {
            animator = null;
          }
        }
      });
      animator = next;
      next.start();
    }

    private void cancelAnimator () {
      final ValueAnimator running = animator;
      animator = null;
      if (running != null) {
        running.cancel();
      }
    }

    /** Let go nearly out of the frame, the photo comes back enough to be found again. */
    private void settle () {
      final float height = size * aspect;
      final float maxX = (size + 1f) / 2f - Math.min(size, 1f) * KEEP_IN;
      final float maxY = (height + FRAME_H) / 2f - Math.min(height, FRAME_H) * KEEP_IN;
      final float toX = Math.max(-maxX, Math.min(maxX, offsetX)), toY = Math.max(-maxY, Math.min(maxY, offsetY));
      if (toX != offsetX || toY != offsetY) {
        animateTo(size, toX, toY);
      }
    }

    private void updateMatrix () {
      final float w = frame.width();
      if (w <= 0f) {
        return;
      }
      final float scale = size * w / photo.getWidth();
      matrix.reset();
      matrix.postScale(scale, scale);
      matrix.postTranslate(w / 2f + offsetX * w - photo.getWidth() * scale / 2f, frame.height() / 2f + offsetY * w - photo.getHeight() * scale / 2f);
      invalidate();
    }

    /** The placement in the 1080x1920 story. */
    Matrix outputMatrix () {
      final Matrix out = new Matrix(matrix);
      final float s = frame.width() > 0 ? OUT_W / frame.width() : 1f;
      out.postScale(s, s);
      return out;
    }

    @Override
    protected void onSizeChanged (int w, int h, int oldw, int oldh) {
      super.onSizeChanged(w, h, oldw, oldh);
      final float pad = Screen.dp(8f);
      float fw = w - pad * 2, fh = fw * FRAME_H;
      if (fh > h - pad * 2) {
        fh = h - pad * 2;
        fw = fh / FRAME_H;
      }
      fw = Math.max(1f, fw);
      fh = Math.max(1f, fh);
      frame.set((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f);
      clip.reset();
      clip.addRoundRect(frame, Screen.dp(16f), Screen.dp(16f), Path.Direction.CW);
      updateMatrix();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (frame.isEmpty() || photo.isRecycled()) {
        return;
      }
      c.save();
      c.clipPath(clip);
      drawBackdrop(c, backdrop, frame, backdropRect, backdropPaint);
      c.translate(frame.left, frame.top);
      c.drawBitmap(photo, matrix, paint);
      c.restore();
    }

    @Override
    public boolean onTouchEvent (MotionEvent e) {
      if (locked) {
        return true;
      }
      final int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        cancelAnimator(); // caught while it moves
      }
      scaleDetector.onTouchEvent(e);
      gestureDetector.onTouchEvent(e);
      switch (action) {
        case MotionEvent.ACTION_DOWN:
          lastX = e.getX();
          lastY = e.getY();
          dragging = true;
          break;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_POINTER_UP:
          dragging = false; // a second finger: the pinch moves it; picks up again from the next single-finger move
          break;
        case MotionEvent.ACTION_MOVE:
          if (animator != null || frame.isEmpty()) {
            dragging = false; // a double tap switches Fill and Fit: the finger still down doesn't fight it
          } else if (e.getPointerCount() == 1 && !scaleDetector.isInProgress()) {
            if (!dragging) {
              lastX = e.getX();
              lastY = e.getY();
              dragging = true;
            }
            offsetX += (e.getX() - lastX) / frame.width();
            offsetY += (e.getY() - lastY) / frame.width();
            lastX = e.getX();
            lastY = e.getY();
            updateMatrix();
          }
          break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          dragging = false;
          if (animator == null) {
            settle();
          }
          break;
      }
      return true;
    }
  }
}
