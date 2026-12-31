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

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramMotion;
import com.fahadali.xgram.media.XgramFullScreenDialog;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ShareController;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Screenshot, in the menu of the chat list and of a chat: a picture of the screen with the names, photos and messages
 * blurred that you choose. A chip is for all of a kind, a tap for one of them, a finger drawn over anything blurs it.
 * What is blurred can't be read out of the picture again: there is only a color for every {@link #BLOCK_DP} dp, a
 * little off, and nothing else is kept in it.
 */
public final class XgramScreenshot {
  private static final String DIR = "xgram_msg_image"; // shared files of Messages as an image, cleaned with them
  private static final float BLOCK_DP = 18f;

  private XgramScreenshot () { }

  /** Whether the screen may be captured now (a secret or protected chat and the passcode can say no). */
  public static boolean isPossible (@Nullable BaseActivity context) {
    return context != null && context.getWindow() != null && (context.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0;
  }

  /** Once the menu it was opened from is gone. */
  public static void start (@Nullable BaseActivity context, Tdlib tdlib) {
    if (context == null) {
      return;
    }
    if (!isPossible(context)) {
      UI.showToast(R.string.XgramShotOff, Toast.LENGTH_SHORT);
      return;
    }
    whenClear(context, tdlib, 0);
  }

  private static void whenClear (BaseActivity context, Tdlib tdlib, int attempt) {
    final boolean isBusy = context.getCurrentPopupWindow() != null || (context.getDrawer() != null && (context.getDrawer().isVisible() || context.getDrawer().isAnimating()));
    if (isBusy && attempt < 30) {
      UI.post(() -> whenClear(context, tdlib, attempt + 1), 50L);
      return;
    }
    final View decor = context.getWindow().getDecorView();
    decor.postOnAnimation(() -> decor.postOnAnimation(() -> capture(context, tdlib, decor))); // the frame without it is on the screen
  }

  private static void capture (BaseActivity context, Tdlib tdlib, View decor) {
    if (context.isFinishing() || decor.getWidth() <= 0 || decor.getHeight() <= 0 || !decor.isAttachedToWindow()) {
      return;
    }
    try {
      final Bitmap picture = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
      final List<XgramShotRegions.Region> regions = XgramShotRegions.collect(decor);
      PixelCopy.request(context.getWindow(), picture, result -> {
        if (result != PixelCopy.SUCCESS || context.isFinishing()) {
          UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
          return;
        }
        // The status bar is not in it, only the empty room behind it; nor the system's three buttons and the veil under them
        final WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
        final Insets bars = insets != null ? insets.getInsets(WindowInsetsCompat.Type.statusBars()) : Insets.NONE;
        final int top = bars.top > 0 && bars.top < picture.getHeight() / 4 ? bars.top : 0;
        final Insets taps = insets != null ? insets.getInsets(WindowInsetsCompat.Type.tappableElement()) : Insets.NONE; // 0 with gestures
        final int bottom = taps.bottom > 0 && taps.bottom < picture.getHeight() / 8 ? taps.bottom : 0;
        Bitmap cropped = picture;
        if (top > 0 || bottom > 0) {
          cropped = Bitmap.createBitmap(picture, 0, top, picture.getWidth(), picture.getHeight() - top - bottom);
        }
        if (top > 0) {
          for (XgramShotRegions.Region region : regions) {
            region.offset(0, -top);
          }
        }
        new Page(context, tdlib, cropped, regions).open();
      }, new Handler(Looper.getMainLooper()));
    } catch (Throwable t) {
      Log.w(t);
      UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
    }
  }

  /**
   * The picture with nothing left to read in it: one color for each block (the average of all of it, by halves), a
   * little off by chance, then made smooth.
   */
  private static Bitmap blurred (Bitmap picture) {
    final int block = Math.max(8, Screen.dp(BLOCK_DP));
    final int width = Math.max(2, picture.getWidth() / block), height = Math.max(2, picture.getHeight() / block);
    Bitmap small = picture;
    while (small.getWidth() / 2 > width && small.getHeight() / 2 > height) {
      small = Bitmap.createScaledBitmap(small, small.getWidth() / 2, small.getHeight() / 2, true);
    }
    small = Bitmap.createScaledBitmap(small, width, height, true).copy(Bitmap.Config.ARGB_8888, true);
    final int[] colors = new int[width * height];
    small.getPixels(colors, 0, width, 0, 0, width, height);
    final Random random = new java.security.SecureRandom();
    for (int i = 0; i < colors.length; i++) {
      final int off = random.nextInt(9) - 4;
      colors[i] = 0xff000000 | clamp((colors[i] >> 16 & 0xff) + off) << 16 | clamp((colors[i] >> 8 & 0xff) + off) << 8 | clamp((colors[i] & 0xff) + off);
    }
    small.setPixels(colors, 0, width, 0, 0, width, height);
    for (int i = 0; i < 3; i++) {
      small = Bitmap.createScaledBitmap(small, small.getWidth() * 2, small.getHeight() * 2, true);
    }
    return small;
  }

  private static int clamp (int value) {
    return value < 0 ? 0 : Math.min(value, 255);
  }

  /** The place of a finger over the picture, in the picture's pixels. */
  private static final class Stroke {
    final Path path = new Path();
    final List<float[]> points = new ArrayList<>();
    final float width;

    Stroke (float x, float y, float width) {
      this.width = width;
      path.moveTo(x, y);
      path.lineTo(x + .1f, y); // a tap is a dot
      points.add(new float[] {x, y});
    }

    void lineTo (float x, float y) {
      final float[] last = points.get(points.size() - 1);
      path.quadTo(last[0], last[1], (last[0] + x) / 2f, (last[1] + y) / 2f);
      points.add(new float[] {x, y});
    }

    boolean contains (float x, float y) {
      float[] from = points.get(0);
      for (float[] to : points) {
        final float dx = to[0] - from[0], dy = to[1] - from[1], length = dx * dx + dy * dy;
        final float t = length == 0f ? 0f : Math.max(0f, Math.min(1f, ((x - from[0]) * dx + (y - from[1]) * dy) / length));
        if (Math.hypot(x - from[0] - t * dx, y - from[1] - t * dy) <= width / 2f) {
          return true;
        }
        from = to;
      }
      return false;
    }
  }

  /** The picture's layers: as it was captured, and over it what is blurred. */
  private static void drawBlur (Canvas c, List<XgramShotRegions.Region> regions, List<Stroke> strokes, Paint fill, Paint line, boolean isFinal) {
    for (XgramShotRegions.Region region : regions) {
      final float shown = isFinal ? (region.isOn ? 1f : 0f) : region.shown;
      if (shown > 0f) {
        fill.setAlpha(Math.round(255f * shown));
        c.drawPath(region.shape, fill);
      }
    }
    for (Stroke stroke : strokes) {
      line.setStrokeWidth(stroke.width);
      c.drawPath(stroke.path, line);
    }
  }

  private static Paint[] paints (Bitmap picture, Bitmap blurred) {
    final BitmapShader shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    final Matrix matrix = new Matrix();
    matrix.setScale(picture.getWidth() / (float) blurred.getWidth(), picture.getHeight() / (float) blurred.getHeight());
    shader.setLocalMatrix(matrix);
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    fill.setShader(shader);
    final Paint line = new Paint(fill);
    line.setStyle(Paint.Style.STROKE);
    line.setStrokeCap(Paint.Cap.ROUND);
    line.setStrokeJoin(Paint.Join.ROUND);
    return new Paint[] {fill, line};
  }

  private static final class Page {
    private final BaseActivity context;
    private final Tdlib tdlib;
    private final Bitmap picture, blurred;
    private final List<XgramShotRegions.Region> regions;
    private final List<Stroke> strokes = new ArrayList<>();
    private final TextView[] chips = new TextView[3];
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final boolean m3 = XgramExpressive.isEnabled();

    private XgramFullScreenDialog dialog;
    private ShotView view;
    private int version, fileVersion = -1; // of what is blurred, and of the file made last
    private boolean isWriting;
    private @Nullable File file;

    Page (BaseActivity context, Tdlib tdlib, Bitmap picture, List<XgramShotRegions.Region> regions) {
      this.context = context;
      this.tdlib = tdlib;
      this.picture = picture;
      this.blurred = blurred(picture);
      this.regions = regions;
      final int kinds = XgramSettings.instance().screenshotBlur();
      for (XgramShotRegions.Region region : regions) {
        region.isOn = (kinds & 1 << region.kind) != 0;
        region.shown = region.isOn ? 1f : 0f;
      }
    }

    void open () {
      final int background = m3 ? XgramExpressive.color(XgramExpressive.SURFACE) : Theme.getColor(ColorId.background);
      final int barContent = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.headerText);
      dialog = new XgramFullScreenDialog(context, background, !Theme.isDark());
      if (!m3) {
        dialog.setTopBar(Theme.headerColor(), Theme.needLightStatusBar());
      }
      final LinearLayout root = new LinearLayout(context);
      root.setOrientation(LinearLayout.VERTICAL);

      final LinearLayout bar = new LinearLayout(context);
      bar.setGravity(Gravity.CENTER_VERTICAL);
      bar.setPadding(Screen.dp(4f), 0, Screen.dp(16f), 0);
      if (!m3) {
        bar.setBackgroundColor(Theme.headerColor());
      }
      final ImageView close = new ImageView(context);
      close.setImageResource(R.drawable.baseline_close_24);
      close.setColorFilter(barContent, PorterDuff.Mode.SRC_IN);
      close.setScaleType(ImageView.ScaleType.CENTER);
      close.setContentDescription(Lang.getString(R.string.Cancel));
      if (m3) {
        XgramAppMotion.iconButton(close, XgramExpressive.ON_SURFACE);
      } else {
        RippleSupport.setTransparentWhiteSelector(close);
      }
      close.setOnClickListener(v -> dialog.close());
      bar.addView(close, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));
      final TextView title = new TextView(context);
      title.setText(Lang.getString(R.string.XgramShot));
      title.setTextColor(barContent);
      title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, m3 ? 22f : 19f);
      title.setSingleLine(true);
      title.setEllipsize(TextUtils.TruncateAt.END);
      title.setTypeface(m3 ? XgramExpressive.typeface(XgramExpressive.TS_TITLE_L, false) : Typeface.DEFAULT_BOLD);
      final LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      titleParams.setMarginStart(Screen.dp(12f));
      bar.addView(title, titleParams);
      root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(m3 ? 64f : 56f)));

      final FrameLayout middle = new FrameLayout(context);
      middle.setPadding(Screen.dp(16f), Screen.dp(m3 ? 4f : 12f), Screen.dp(16f), Screen.dp(8f));
      view = new ShotView(context);
      middle.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
      root.addView(middle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

      final TextView hint = new TextView(context);
      hint.setText(Lang.getString(R.string.XgramShotHint));
      hint.setTextColor(m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight));
      hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      if (m3) {
        hint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_BODY_M, false));
      }
      hint.setGravity(Gravity.CENTER);
      hint.setPadding(Screen.dp(24f), 0, Screen.dp(24f), Screen.dp(4f));
      root.addView(hint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      final HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
      chipsScroll.setHorizontalScrollBarEnabled(false);
      chipsScroll.setFillViewport(true);
      final LinearLayout chipsRow = new LinearLayout(context);
      chipsRow.setGravity(Gravity.CENTER_HORIZONTAL);
      chipsRow.setPadding(Screen.dp(16f), 0, Screen.dp(8f), 0);
      addChip(chipsRow, XgramShotRegions.NAMES, R.string.XgramShotNames);
      addChip(chipsRow, XgramShotRegions.PHOTOS, R.string.XgramShotPhotos);
      addChip(chipsRow, XgramShotRegions.MESSAGES, R.string.XgramShotMessages);
      chipsScroll.addView(chipsRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      root.addView(chipsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

      final LinearLayout buttons = new LinearLayout(context);
      buttons.setPadding(Screen.dp(16f), Screen.dp(4f), Screen.dp(16f), Screen.dp(16f));
      buttons.addView(XgramMessagesImage.button(context, R.string.XgramMsgImageSave, R.drawable.baseline_file_download_24, false, v -> withFile(file -> XgramMessagesImage.saveToGallery(context, file))), XgramMessagesImage.buttonParams(false));
      buttons.addView(XgramMessagesImage.button(context, R.string.Share, R.drawable.baseline_share_24, false, v -> withFile(file -> XgramMessagesImage.share(context, file))), XgramMessagesImage.buttonParams(true));
      buttons.addView(XgramMessagesImage.button(context, R.string.XgramMsgImageSend, R.drawable.baseline_send_24, true, v -> withFile(this::sendToChat)), XgramMessagesImage.buttonParams(true));
      root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      buttons.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
        com.fahadali.xgram.appearance.XgramSnackbar.setBottomObstruction(v, bottom - top, true));

      dialog.setPage(root);
      dialog.setOnDismissListener(d -> {
        worker.shutdown();
        com.fahadali.xgram.appearance.XgramSnackbar.setBottomObstruction(buttons, 0);
      });
      dialog.show();
      XgramMessagesImage.cleanOldFiles(new File(context.getFilesDir(), DIR));
    }

    // Chips: all of a kind

    private void addChip (LinearLayout row, int kind, int textRes) {
      boolean hasAny = false;
      for (XgramShotRegions.Region region : regions) {
        hasAny |= region.kind == kind;
      }
      if (!hasAny) {
        return; // nothing of it on this screen
      }
      final TextView chip = new TextView(context);
      chip.setText(Lang.getString(textRes));
      chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f);
      chip.setGravity(Gravity.CENTER);
      chip.setSingleLine(true);
      chip.setCompoundDrawablePadding(Screen.dp(8f));
      if (m3) {
        chip.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
      }
      final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f));
      params.setMarginEnd(Screen.dp(8f));
      chips[kind] = chip;
      XgramMessagesImage.styleChip(chip, isAllOn(kind));
      chip.setOnClickListener(v -> {
        final boolean isOn = !isAllOn(kind);
        for (XgramShotRegions.Region region : regions) {
          if (region.kind == kind) {
            region.isOn = isOn;
          }
        }
        final XgramSettings settings = XgramSettings.instance();
        settings.setScreenshotBlur(isOn ? settings.screenshotBlur() | 1 << kind : settings.screenshotBlur() & ~(1 << kind));
        changed();
      });
      row.addView(chip, params);
    }

    private boolean isAllOn (int kind) {
      boolean hasAny = false;
      for (XgramShotRegions.Region region : regions) {
        if (region.kind == kind) {
          if (!region.isOn) {
            return false;
          }
          hasAny = true;
        }
      }
      return hasAny;
    }

    private void changed () {
      version++;
      for (int kind = 0; kind < chips.length; kind++) {
        if (chips[kind] != null && chips[kind].isSelected() != isAllOn(kind)) {
          XgramMessagesImage.styleChip(chips[kind], !chips[kind].isSelected());
        }
      }
      view.fade();
    }

    // The file

    private interface FileCallback {
      void onFile (@NonNull File file);
    }

    private void withFile (FileCallback callback) {
      if (isWriting) {
        return;
      }
      if (file != null && fileVersion == version && file.exists()) {
        callback.onFile(file);
        return;
      }
      isWriting = true;
      final int now = version;
      // As it is on the screen now, whatever is tapped meanwhile
      final Bitmap result = picture.copy(Bitmap.Config.ARGB_8888, true);
      final Paint[] paints = paints(picture, blurred);
      drawBlur(new Canvas(result), regions, strokes, paints[0], paints[1], true);
      worker.execute(() -> {
        File written = null;
        try {
          final File dir = new File(context.getFilesDir(), DIR);
          if (dir.isDirectory() || dir.mkdirs()) {
            final File out = new File(dir, "screenshot_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream stream = new FileOutputStream(out)) {
              if (result.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                written = out;
              }
            }
          }
        } catch (Throwable t) {
          written = null;
        }
        result.recycle();
        final File done = written;
        UI.post(() -> {
          isWriting = false;
          if (!dialog.isOpen()) {
            return;
          }
          if (done == null) {
            UI.showToast(R.string.XgramMsgImageFailed, Toast.LENGTH_SHORT);
            return;
          }
          file = done;
          fileVersion = now;
          callback.onFile(done);
        });
      });
    }

    private void sendToChat (File file) {
      final TdApi.InputMessagePhoto content = new TdApi.InputMessagePhoto(new TdApi.InputPhoto(TD.createInputFile(file.getPath()), null, null, null, picture.getWidth(), picture.getHeight()), null, false, null, false);
      dialog.close(() -> {
        final ShareController c = new ShareController(context, tdlib);
        c.setArguments(new ShareController.Args(content).xgramSetStory(com.fahadali.xgram.stories.XgramStoryPost.Source.ofPhoto(file)));
        c.show();
      });
    }

    /** All of the picture, however big the screen is, in rounded corners. */
    private final class ShotView extends View {
      private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
      private final Paint[] paints = paints(picture, blurred);
      private final Path corners = new Path(), edge = new Path();
      private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
      private final float slop;
      private float downX, downY;
      private @Nullable Stroke drawing;
      private boolean isTouched;
      private @Nullable ValueAnimator animator;

      ShotView (Context context) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setContentDescription(Lang.getString(R.string.XgramShotHint));
      }

      @Override
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        final float scale = Math.min(1f, Math.min(MeasureSpec.getSize(widthMeasureSpec) / (float) picture.getWidth(), MeasureSpec.getSize(heightMeasureSpec) / (float) picture.getHeight()));
        setMeasuredDimension(Math.max(1, Math.round(picture.getWidth() * scale)), Math.max(1, Math.round(picture.getHeight() * scale)));
      }

      private float scale () {
        return getWidth() / (float) picture.getWidth();
      }

      @Override
      protected void onSizeChanged (int width, int height, int oldWidth, int oldHeight) {
        final float radius = Screen.dp(m3 ? 20f : 8f);
        corners.reset();
        corners.addRoundRect(new RectF(0, 0, width, height), radius, radius, Path.Direction.CW);
        // A line around it: the picture's buttons aren't this page's own
        final float line = Math.max(1f, Screen.dpf(1f)), half = line / 2f;
        edge.reset();
        edge.addRoundRect(new RectF(half, half, width - half, height - half), radius - half, radius - half, Path.Direction.CW);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(line);
        edgePaint.setColor(m3 ? XgramExpressive.color(XgramExpressive.OUTLINE_VARIANT) : Theme.getColor(ColorId.separator));
      }

      @Override
      protected void onDraw (@NonNull Canvas c) {
        c.save();
        c.clipPath(corners);
        c.scale(scale(), scale());
        c.drawBitmap(picture, 0, 0, base);
        drawBlur(c, regions, strokes, paints[0], paints[1], false);
        c.restore();
        c.drawPath(edge, edgePaint);
      }

      void fade () {
        if (animator != null) {
          animator.cancel();
        }
        final float[] from = new float[regions.size()];
        for (int i = 0; i < from.length; i++) {
          from[i] = regions.get(i).shown;
        }
        final ValueAnimator fade = ValueAnimator.ofFloat(0f, 1f);
        fade.setDuration(XgramMotion.reduce() ? 0L : 180L);
        fade.addUpdateListener(a -> {
          final float f = (float) a.getAnimatedValue();
          for (int i = 0; i < from.length; i++) {
            final XgramShotRegions.Region region = regions.get(i);
            region.shown = from[i] + ((region.isOn ? 1f : 0f) - from[i]) * f;
          }
          invalidate();
        });
        animator = fade;
        fade.start();
      }

      @SuppressLint("ClickableViewAccessibility")
      @Override
      public boolean onTouchEvent (MotionEvent e) {
        final float x = e.getX() / scale(), y = e.getY() / scale();
        switch (e.getActionMasked()) {
          case MotionEvent.ACTION_DOWN: {
            downX = x;
            downY = y;
            isTouched = true;
            drawing = null;
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
          }
          case MotionEvent.ACTION_MOVE: {
            if (!isTouched) {
              return true;
            }
            if (drawing == null && Math.hypot(x - downX, y - downY) * scale() > slop) {
              strokes.add(drawing = new Stroke(downX, downY, fingerWidth()));
            }
            if (drawing != null) {
              for (int i = 0; i < e.getHistorySize(); i++) {
                drawing.lineTo(e.getHistoricalX(i) / scale(), e.getHistoricalY(i) / scale());
              }
              drawing.lineTo(x, y);
              version++;
              invalidate();
            }
            return true;
          }
          case MotionEvent.ACTION_UP: {
            if (isTouched && drawing == null) {
              tap(x, y);
            }
            isTouched = false;
            drawing = null;
            return true;
          }
          case MotionEvent.ACTION_CANCEL: {
            if (drawing != null) { // the back gesture took the finger
              strokes.remove(drawing);
              version++;
              invalidate();
            }
            isTouched = false;
            drawing = null;
            return true;
          }
        }
        return super.onTouchEvent(e);
      }

      private float fingerWidth () {
        return Screen.dp(24f) / scale();
      }

      private void tap (float x, float y) {
        performClick();
        for (int i = strokes.size() - 1; i >= 0; i--) {
          if (strokes.get(i).contains(x, y)) {
            strokes.remove(i);
            changed();
            return;
          }
        }
        // The smallest thing there: a name in a bubble, not the bubble
        XgramShotRegions.Region hit = null;
        for (XgramShotRegions.Region region : regions) {
          if (region.rect.contains(x, y) && region.rect.top < picture.getHeight() && (hit == null || area(region) < area(hit))) {
            hit = region;
          }
        }
        if (hit != null) {
          hit.isOn = !hit.isOn;
        } else {
          strokes.add(new Stroke(x, y, fingerWidth()));
        }
        changed();
      }

      private float area (XgramShotRegions.Region region) {
        return region.rect.width() * region.rect.height();
      }

      @Override
      public boolean performClick () {
        return super.performClick();
      }
    }
  }
}
