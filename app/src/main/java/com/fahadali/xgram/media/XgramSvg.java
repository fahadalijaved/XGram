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
package com.fahadali.xgram.media;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.caverock.androidsvg.RenderOptions;
import com.caverock.androidsvg.SVG;
import com.davemorrissey.labs.subscaleview.ImageSource;
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3MediaChrome;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/**
 * XGram: previews for .svg files sent as documents (idea from exteraGram).
 *
 * The SVG is drawn with AndroidSVG off the main thread into a PNG in the cache folder (keyed by the file's
 * unique id): a small one (1024 px longest side) for the file's thumbnail in chats and Shared media › Files,
 * and a bigger one (2048 px) for the full-screen view. Both are drawn on white, like a browser shows an SVG,
 * so black icons stay visible in the dark theme.
 *
 * Safety: no external file resolver is set (images, fonts and stylesheets an SVG links to are never fetched),
 * internal XML entities are off (no entity expansion bombs), files over 5 MB (or 16 MB once un-gzipped) are
 * skipped, and anything that goes wrong (bad XML, huge sizes, out of memory, deep nesting) just leaves the
 * regular file look.
 */
public final class XgramSvg {
  private static final String TAG = "XgramSvg";

  private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
  private static final long MAX_XML_BYTES = 16L * 1024 * 1024;
  private static final int PREVIEW_MAX_SIDE = 1024;
  private static final int VIEW_MAX_SIDE = 2048;
  /** Used when the SVG has neither a size nor a viewBox. */
  private static final float FALLBACK_SIDE = 512f;

  private XgramSvg () { }

  public interface Callback {
    /** Runs on the main thread; {@code png} is null when the SVG couldn't be drawn. */
    void onRendered (@Nullable File png);
  }

  // Which files are SVGs

  public static boolean isSvg (@Nullable TdApi.Document doc) {
    if (doc == null || doc.document == null) {
      return false;
    }
    if (doc.mimeType != null) {
      String mime = doc.mimeType.toLowerCase(Locale.ROOT);
      if (mime.equals("image/svg+xml") || mime.equals("image/svg")) {
        return true;
      }
    }
    if (doc.fileName != null) {
      String name = doc.fileName.toLowerCase(Locale.ROOT);
      return name.endsWith(".svg") || name.endsWith(".svgz");
    }
    return false;
  }

  /** The file is downloaded, so its picture can be drawn (or already is). */
  public static boolean canRender (@Nullable TdApi.File file) {
    return file != null && TD.isFileLoaded(file) && file.size <= MAX_FILE_BYTES;
  }

  // Cache

  private static File cacheDir () {
    File dir = new File(UI.getContext().getCacheDir(), "xgram_svg");
    if (!dir.exists()) {
      //noinspection ResultOfMethodCallIgnored
      dir.mkdirs();
    }
    return dir;
  }

  private static String key (@NonNull TdApi.File file) {
    String uniqueId = file.remote != null ? file.remote.uniqueId : null;
    if (!TextUtils.isEmpty(uniqueId)) {
      StringBuilder b = new StringBuilder(uniqueId.length());
      for (int i = 0; i < uniqueId.length(); i++) {
        char c = uniqueId.charAt(i);
        b.append((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_' ? c : '_');
      }
      return "u" + b;
    }
    String path = file.local != null ? file.local.path : "";
    return "l" + Integer.toHexString(path.hashCode()) + "_" + file.size;
  }

  private static File target (@NonNull TdApi.File file, boolean full) {
    return new File(cacheDir(), key(file) + (full ? "_view.png" : ".png"));
  }

  /** The thumbnail PNG, when it was already drawn. */
  public static @Nullable File cachedPreview (@Nullable TdApi.File file) {
    if (!canRender(file)) {
      return null;
    }
    File png = target(file, false);
    return png.isFile() && png.length() > 0 ? png : null;
  }

  // Rendering

  private static ExecutorService executor;
  private static final Map<String, List<Callback>> pending = new HashMap<>();
  private static final Set<String> failed = new HashSet<>();

  private static synchronized ExecutorService executor () {
    if (executor == null) {
      executor = Executors.newSingleThreadExecutor(runnable -> {
        // a big stack: deeply nested groups recurse in the renderer
        Thread thread = new Thread(null, runnable, "XgramSvg", 4L * 1024 * 1024);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
      });
    }
    return executor;
  }

  public static void renderPreview (@NonNull TdApi.File file, @NonNull Callback callback) {
    render(file, false, callback);
  }

  public static void renderFull (@NonNull TdApi.File file, @NonNull Callback callback) {
    render(file, true, callback);
  }

  private static void render (@NonNull TdApi.File file, boolean full, @NonNull Callback callback) {
    if (!canRender(file)) {
      UI.post(() -> callback.onRendered(null));
      return;
    }
    final File out = target(file, full);
    final String name = out.getName();
    if (out.isFile() && out.length() > 0) {
      UI.post(() -> callback.onRendered(out));
      return;
    }
    final String path = file.local.path;
    synchronized (pending) {
      if (failed.contains(name)) {
        UI.post(() -> callback.onRendered(null));
        return;
      }
      List<Callback> waiting = pending.get(name);
      if (waiting != null) {
        waiting.add(callback);
        return;
      }
      waiting = new ArrayList<>();
      waiting.add(callback);
      pending.put(name, waiting);
    }
    executor().execute(() -> {
      final boolean ok = renderToPng(path, out, full ? VIEW_MAX_SIDE : PREVIEW_MAX_SIDE);
      final List<Callback> callbacks;
      synchronized (pending) {
        callbacks = pending.remove(name);
        if (!ok) {
          failed.add(name);
        }
      }
      if (callbacks != null) {
        final File result = ok ? out : null;
        UI.post(() -> {
          for (Callback c : callbacks) {
            c.onRendered(result);
          }
        });
      }
    });
  }

  private static boolean securityApplied;

  private static boolean renderToPng (String path, File out, int maxSide) {
    File in = new File(path);
    long length = in.length();
    if (length <= 0 || length > MAX_FILE_BYTES) {
      return false;
    }
    Bitmap bitmap = null;
    File tmp = new File(out.getPath() + ".tmp");
    try {
      if (!securityApplied) {
        // nobody else in the app uses AndroidSVG: never resolve external files, no internal entities
        SVG.deregisterExternalFileResolver();
        SVG.setInternalEntitiesEnabled(false);
        securityApplied = true;
      }
      SVG svg;
      try (InputStream raw = new BufferedInputStream(new FileInputStream(in))) {
        raw.mark(2);
        int b1 = raw.read(), b2 = raw.read();
        raw.reset();
        InputStream stream = (b1 == 0x1f && b2 == 0x8b) ? new GZIPInputStream(raw) : raw; // .svgz
        svg = SVG.getFromInputStream(new LimitedInputStream(stream, MAX_XML_BYTES));
      }
      if (svg == null) {
        return false;
      }

      float docWidth = svg.getDocumentWidth(), docHeight = svg.getDocumentHeight();
      RectF viewBox = svg.getDocumentViewBox();
      if ((viewBox == null || viewBox.width() <= 0 || viewBox.height() <= 0) && docWidth > 0 && docHeight > 0) {
        svg.setDocumentViewBox(0, 0, docWidth, docHeight);
        viewBox = new RectF(0, 0, docWidth, docHeight);
      }
      float aspectWidth, aspectHeight;
      if (docWidth > 0 && docHeight > 0) {
        aspectWidth = docWidth;
        aspectHeight = docHeight;
      } else if (viewBox != null && viewBox.width() > 0 && viewBox.height() > 0) {
        aspectWidth = viewBox.width();
        aspectHeight = viewBox.height();
      } else {
        aspectWidth = aspectHeight = FALLBACK_SIDE;
      }
      if (!(aspectWidth > 0 && aspectHeight > 0) || Float.isInfinite(aspectWidth) || Float.isInfinite(aspectHeight)) {
        return false;
      }
      boolean scalable = viewBox != null && viewBox.width() > 0 && viewBox.height() > 0;
      // vectors scale cleanly, so small icons are drawn up to the full size too
      float scale = scalable ? maxSide / Math.max(aspectWidth, aspectHeight) : Math.min(1f, maxSide / Math.max(aspectWidth, aspectHeight));
      int width = Math.max(1, Math.min(maxSide, Math.round(aspectWidth * scale)));
      int height = Math.max(1, Math.min(maxSide, Math.round(aspectHeight * scale)));
      if (scalable) {
        svg.setDocumentWidth("100%");
        svg.setDocumentHeight("100%");
      }

      bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(bitmap);
      canvas.drawColor(Color.WHITE);
      svg.renderToCanvas(canvas, RenderOptions.create().viewPort(0, 0, width, height));

      try (OutputStream os = new FileOutputStream(tmp)) {
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, os)) {
          return false;
        }
      }
      if (!tmp.renameTo(out)) {
        return false;
      }
      return true;
    } catch (Throwable t) {
      Log.w(TAG, "Couldn't draw an SVG", t);
      return false;
    } finally {
      if (bitmap != null) {
        bitmap.recycle();
      }
      if (tmp.exists()) {
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
      }
    }
  }

  private static final class LimitedInputStream extends FilterInputStream {
    private long left;

    LimitedInputStream (InputStream in, long limit) {
      super(in);
      this.left = limit;
    }

    private void take (long count) throws IOException {
      if (count > 0) {
        left -= count;
        if (left < 0) {
          throw new IOException("SVG is too big");
        }
      }
    }

    @Override
    public int read () throws IOException {
      int b = super.read();
      if (b != -1) {
        take(1);
      }
      return b;
    }

    @Override
    public int read (byte[] b, int off, int len) throws IOException {
      int count = super.read(b, off, len);
      take(count);
      return count;
    }

    @Override
    public boolean markSupported () {
      return false;
    }
  }

  // Full-screen view

  /**
   * Shows the SVG full screen (pinch and double-tap to zoom). {@code openElsewhere} opens the file in another app:
   * the "Open in…" button, and the fallback when the SVG can't be drawn.
   */
  public static void open (@NonNull Context context, @NonNull TdApi.File file, @Nullable String fileName, @NonNull Runnable openElsewhere) {
    if (!canRender(file)) {
      openElsewhere.run();
      return;
    }
    final XgramFullScreenDialog dialog = new XgramFullScreenDialog(context, Color.BLACK, false);

    LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);

    // App bar: close, the file's name, open in another app (as in the photo viewer: white on black)
    LinearLayout bar = new LinearLayout(context);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(Screen.dp(4f), 0, Screen.dp(4f), 0);
    ImageView close = barButton(context, R.drawable.baseline_close_24, R.string.XgramStoryClose);
    close.setOnClickListener(v -> dialog.close());
    bar.addView(close, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));
    TextView title = new TextView(context);
    title.setText(!TextUtils.isEmpty(fileName) ? fileName : "SVG");
    title.setTextColor(Color.WHITE);
    title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f);
    if (XgramExpressive.isEnabled()) {
      XgramExpressive.applyText(title, XgramExpressive.TS_TITLE_M, false);
      title.setTextColor(Color.WHITE);
    } else {
      title.setTypeface(Fonts.getRobotoMedium());
    }
    title.setSingleLine(true);
    title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    titleParams.leftMargin = Screen.dp(12f);
    titleParams.rightMargin = Screen.dp(8f);
    bar.addView(title, titleParams);
    ImageView openIn = barButton(context, R.drawable.baseline_open_in_browser_24, R.string.OpenInExternalApp);
    openIn.setOnClickListener(v -> dialog.close(openElsewhere));
    bar.addView(openIn, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));
    root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

    FrameLayout middle = new FrameLayout(context);
    final SubsamplingScaleImageView imageView = new SubsamplingScaleImageView(context);
    imageView.setMinimumScaleType(SubsamplingScaleImageView.SCALE_TYPE_CENTER_INSIDE);
    imageView.setMaxScale(8f);
    imageView.setAlpha(0f);
    middle.addView(imageView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    final XgramLoadingView loadingView = new XgramLoadingView(context, XgramExpressive.isEnabled() ? XgramM3MediaChrome.onMedia(XgramExpressive.PRIMARY) : Color.WHITE, 0);
    middle.addView(loadingView, new FrameLayout.LayoutParams(Screen.dp(XgramLoadingView.SIZE_DP), Screen.dp(XgramLoadingView.SIZE_DP), Gravity.CENTER));
    root.addView(middle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    imageView.setOnImageEventListener(new SubsamplingScaleImageView.DefaultOnImageEventListener() {
      @Override
      public void onReady () {
        setZoomSteps(imageView);
        loadingView.setLoading(false);
        imageView.animate().alpha(1f).setDuration(150L).start();
      }

      @Override
      public void onImageLoadError (Exception e) {
        if (dialog.isOpen()) {
          UI.showToast(R.string.XgramSvgCantShow, Toast.LENGTH_SHORT);
          dialog.close(openElsewhere);
        }
      }
    });
    // Rotated, folded or resized: the whole picture again (it kept the old window's scale), with its zoom steps
    imageView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
      if (oldRight > oldLeft && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) {
        imageView.post(() -> {
          if (imageView.isReady()) {
            setZoomSteps(imageView);
            imageView.resetScaleAndCenter();
          }
        });
      }
    });

    dialog.setPage(root);
    dialog.setOnDismissListener(d -> imageView.recycle());
    dialog.show();
    loadingView.setLoading(true);

    renderFull(file, png -> {
      if (!dialog.isOpen()) {
        return;
      }
      if (png != null) {
        imageView.setImage(ImageSource.uri(Uri.fromFile(png)));
      } else {
        UI.showToast(R.string.XgramSvgCantShow, Toast.LENGTH_SHORT);
        dialog.close(openElsewhere);
      }
    });
  }

  /** Double-tap goes 2.5 times closer than the whole picture, on any screen (on a wide one 1:1 hardly zoomed at all). */
  private static void setZoomSteps (SubsamplingScaleImageView imageView) {
    final float min = imageView.getMinScale();
    imageView.setMaxScale(Math.max(8f, min * 4f));
    imageView.setDoubleTapZoomScale(min * 2.5f);
  }

  private static ImageView barButton (Context context, int icon, int description) {
    final ImageView view = new ImageView(context);
    view.setImageResource(icon);
    view.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setContentDescription(Lang.getString(description));
    if (XgramExpressive.isEnabled()) {
      XgramM3MediaChrome.iconButton(view);
    } else {
      RippleSupport.setTransparentWhiteSelector(view);
    }
    return view;
  }
}
