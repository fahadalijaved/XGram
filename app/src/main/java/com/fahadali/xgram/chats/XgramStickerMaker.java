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

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import com.fahadali.xgram.compose.XgramStickerMakerDialog;
import com.fahadali.xgram.editor.XgramCutout;
import com.fahadali.xgram.editor.XgramCutoutExport;
import com.google.android.gms.common.moduleinstall.InstallStatusListener;
import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;

import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.mediaview.paint.PaintState;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.unsorted.AppContext;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.Collections;

/**
 * A sticker from a picture, right from the sticker panel (the button beside Search stickers): pick a picture, and who or
 * what is in it is cut out on the phone (ML Kit; Google Play services downloads the finder once), or the picture is
 * rounded or made a circle. The preview is XgramStickerMakerDialog; this reads, cuts and draws. Edit opens the photo
 * editor with the cut-out as it is, to go on by hand.
 */
public final class XgramStickerMaker {
  private XgramStickerMaker () { }

  public static final int SHAPE_CUT = 0, SHAPE_ROUNDED = 1, SHAPE_CIRCLE = 2;

  /** What is known of who or what is in the picture. */
  public static final int CUT_WORKING = 0, CUT_DOWNLOADING = 1, CUT_READY = 2, CUT_NOTHING = 3, CUT_UNAVAILABLE = 4;

  private static final int REQUEST_PICK = 0x5719;
  private static final int SOURCE_SIZE = 1280, SIZE = 512;
  private static final float MARGIN = 8f, EDGE = 11f; // px of the sticker
  private static final long DOWNLOAD_TIMEOUT = 90_000;

  /** The picked picture, upright, and what the cut-out removes of it (0 kept, 255 removed; null until it's known). */
  public static final class Source {
    final Bitmap photo;
    private @Nullable byte[] removed;
    private @Nullable Rect subject;

    Source (Bitmap photo) {
      this.photo = photo;
    }

    synchronized void set (byte[] removed, Rect subject) {
      this.removed = removed;
      this.subject = subject;
    }

    private synchronized @Nullable byte[] removed () {
      return removed;
    }

    private synchronized @Nullable Rect subject () {
      return subject;
    }
  }

  public interface CutListener {
    @UiThread void onCut (int state);
  }

  public interface FileCallback {
    @UiThread void onFile (@Nullable File file, int width, int height);
  }

  /** The button in the sticker panel of {@code m}. */
  @UiThread
  public static void start (@NonNull MessagesController m) {
    final BaseActivity activity = m.context();
    activity.putActivityResultHandler(REQUEST_PICK, (requestCode, resultCode, data) -> {
      final Uri uri = resultCode == Activity.RESULT_OK && data != null ? pickedOf(data) : null;
      if (uri != null) {
        Background.instance().post(() -> {
          final Bitmap photo = read(activity, uri);
          UI.post(() -> {
            if (photo == null) {
              UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
            } else if (!m.isDestroyed()) {
              XgramStickerMakerDialog.show(m, new Source(photo));
            }
          });
        });
      }
    });
    try {
      activity.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQUEST_PICK);
    } catch (Throwable t) {
      UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
    }
  }

  private static @Nullable Uri pickedOf (Intent data) {
    final ClipData clip = data.getClipData();
    return data.getData() != null ? data.getData() : clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).getUri() : null;
  }

  @WorkerThread
  private static @Nullable Bitmap read (Activity activity, Uri uri) {
    try {
      return ImageDecoder.decodeBitmap(ImageDecoder.createSource(activity.getContentResolver(), uri), (decoder, info, source) -> {
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        final int width = info.getSize().getWidth(), height = info.getSize().getHeight();
        final float scale = Math.min(1f, (float) SOURCE_SIZE / Math.max(width, height));
        decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
      });
    } catch (Throwable t) {
      Log.w("XGram: the sticker's picture can't be read", t);
      return null;
    }
  }

  // Who or what is in the picture

  /** Finds it on the phone; {@code listener} hears how it goes until READY, NOTHING or UNAVAILABLE. What it returns stops it. */
  @UiThread
  public static Runnable findSubject (@NonNull Source source, @NonNull CutListener listener) {
    final Search search = new Search(source, listener);
    search.run(false);
    return search::stop;
  }

  private static final class Search {
    private final Source source;
    private final CutListener listener;
    private @Nullable SubjectSegmenter segmenter;
    private @Nullable InstallStatusListener installing;
    private final Runnable tooLong = () -> finish(CUT_UNAVAILABLE);
    private boolean isDone;

    Search (Source source, CutListener listener) {
      this.source = source;
      this.listener = listener;
    }

    void run (boolean isRetry) {
      if (isDone) {
        return;
      }
      try {
        if (segmenter == null) {
          segmenter = SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build());
        }
        segmenter.process(InputImage.fromBitmap(source.photo, 0))
          .addOnSuccessListener(result -> read(result))
          .addOnFailureListener(error -> {
            if (!isRetry && error instanceof MlKitException && ((MlKitException) error).getErrorCode() == MlKitException.UNAVAILABLE) {
              download();
            } else {
              Log.w("XGram: nothing cut out", error);
              finish(CUT_UNAVAILABLE);
            }
          });
      } catch (Throwable t) {
        Log.w("XGram: nothing cut out", t);
        finish(CUT_UNAVAILABLE);
      }
    }

    /** Google Play services doesn't have the finder yet. */
    private void download () {
      if (isDone || segmenter == null) {
        return;
      }
      listener.onCut(CUT_DOWNLOADING);
      UI.post(tooLong, DOWNLOAD_TIMEOUT);
      try {
        installing = update -> {
          final int state = update.getInstallState();
          if (state == ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED) {
            UI.post(this::downloaded);
          } else if (state == ModuleInstallStatusUpdate.InstallState.STATE_FAILED || state == ModuleInstallStatusUpdate.InstallState.STATE_CANCELED) {
            UI.post(() -> finish(CUT_UNAVAILABLE));
          }
        };
        ModuleInstall.getClient(AppContext.get()).installModules(ModuleInstallRequest.newBuilder().addApi(segmenter).setListener(installing).build())
          .addOnSuccessListener(response -> {
            if (response.areModulesAlreadyInstalled()) {
              downloaded();
            }
          })
          .addOnFailureListener(error -> {
            Log.w("XGram: no finder for cut-outs", error);
            finish(CUT_UNAVAILABLE);
          });
      } catch (Throwable t) {
        Log.w("XGram: no finder for cut-outs", t);
        finish(CUT_UNAVAILABLE);
      }
    }

    private void downloaded () {
      if (!isDone && installing != null) {
        stopListening();
        UI.cancel(tooLong);
        listener.onCut(CUT_WORKING);
        run(true);
      }
    }

    private void read (SubjectSegmentationResult result) {
      final FloatBuffer mask = result.getForegroundConfidenceMask();
      if (isDone || mask == null) {
        finish(CUT_NOTHING);
        return;
      }
      mask.rewind();
      final float[] sure = new float[mask.remaining()]; // a copy: the finder's own goes with it
      mask.get(sure);
      Background.instance().post(() -> {
        final boolean found = keep(source, sure);
        UI.post(() -> finish(found ? CUT_READY : CUT_NOTHING));
      });
    }

    private void finish (int state) {
      if (!isDone) {
        stop();
        listener.onCut(state);
      }
    }

    private void stopListening () {
      if (installing != null) {
        ModuleInstall.getClient(AppContext.get()).unregisterListener(installing);
        installing = null;
      }
    }

    void stop () {
      isDone = true;
      UI.cancel(tooLong);
      stopListening();
      if (segmenter != null) {
        segmenter.close();
        segmenter = null;
      }
    }
  }

  /** What isn't surely in front is removed, with a soft step between; false when next to nothing would be left. */
  @WorkerThread
  private static boolean keep (Source source, float[] sure) {
    final int width = source.photo.getWidth(), height = source.photo.getHeight();
    if (sure.length < width * height) {
      return false;
    }
    final byte[] removed = new byte[width * height];
    int left = width, top = height, right = -1, bottom = -1, count = 0;
    for (int y = 0, i = 0; y < height; y++) {
      for (int x = 0; x < width; x++, i++) {
        final float part = Math.max(0f, Math.min(1f, (sure[i] - .35f) / .3f));
        removed[i] = (byte) (255 - Math.round(part * 255f));
        if (part >= .5f) {
          left = Math.min(left, x);
          right = Math.max(right, x);
          top = Math.min(top, y);
          bottom = Math.max(bottom, y);
          count++;
        }
      }
    }
    if (count < width * height / 400) {
      return false;
    }
    source.set(removed, new Rect(left, top, right + 1, bottom + 1));
    return true;
  }

  // The sticker

  /** The sticker as it will be sent: 512 px on its long side, transparent around it. Null when it can't be made (nothing cut out yet). */
  @WorkerThread
  public static @Nullable Bitmap make (@NonNull Source source, int shape, boolean whiteEdge) {
    try {
      return shape == SHAPE_CUT ? makeCut(source, whiteEdge) : makeShape(source, shape == SHAPE_CIRCLE, whiteEdge);
    } catch (Throwable t) {
      Log.w("XGram: no sticker made", t);
      return null;
    }
  }

  private static @Nullable Bitmap makeCut (Source source, boolean whiteEdge) {
    final byte[] removed = source.removed();
    final Rect subject = source.subject();
    if (removed == null || subject == null) {
      return null;
    }
    final Rect part = new Rect(subject);
    part.inset(-2, -2); // the soft pixels around it
    if (!part.intersect(0, 0, source.photo.getWidth(), source.photo.getHeight())) {
      return null;
    }
    final int width = part.width(), height = part.height();
    final int[] pixels = new int[width * height];
    source.photo.getPixels(pixels, 0, width, part.left, part.top, width, height);
    for (int y = 0, i = 0; y < height; y++) {
      int from = (part.top + y) * source.photo.getWidth() + part.left;
      for (int x = 0; x < width; x++, i++, from++) {
        final int alpha = Color.alpha(pixels[i]) * (255 - (removed[from] & 0xff)) / 255;
        pixels[i] = (pixels[i] & 0xffffff) | (alpha << 24);
      }
    }
    final Bitmap cut = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    final float space = MARGIN + (whiteEdge ? EDGE : 0f);
    final float scale = (SIZE - space * 2f) / Math.max(width, height);
    final int outWidth = Math.min(SIZE, Math.round(width * scale + space * 2f)), outHeight = Math.min(SIZE, Math.round(height * scale + space * 2f));
    final Bitmap content = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
    final Matrix matrix = new Matrix();
    matrix.setScale(scale, scale);
    matrix.postTranslate(space, space);
    new Canvas(content).drawBitmap(smaller(cut, scale, matrix), matrix, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
    if (!whiteEdge) {
      return content;
    }
    // the white edge: its shape in white all around, then the picture on it
    final Bitmap sticker = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
    final Canvas c = new Canvas(sticker);
    final Paint white = new Paint(Paint.FILTER_BITMAP_FLAG);
    white.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
    for (int ring = 2; ring >= 1; ring--) {
      final float radius = EDGE * ring / 2f;
      for (int i = 0; i < 36; i++) {
        final double angle = Math.PI * 2 * i / 36;
        c.drawBitmap(content, (float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius, white);
      }
    }
    c.drawBitmap(content, 0, 0, null);
    content.recycle();
    return sticker;
  }

  /** Halved while the sticker is less than half as big, so that a big shrink stays smooth; {@code matrix} is made to fit. */
  private static Bitmap smaller (Bitmap bitmap, float scale, Matrix matrix) {
    Bitmap current = bitmap;
    while (scale < .5f && current.getWidth() > 1 && current.getHeight() > 1) {
      final int width = current.getWidth() / 2, height = current.getHeight() / 2;
      matrix.preScale((float) current.getWidth() / width, (float) current.getHeight() / height);
      current = Bitmap.createScaledBitmap(current, width, height, true);
      scale *= 2f;
    }
    return current;
  }

  private static Bitmap makeShape (Source source, boolean circle, boolean whiteEdge) {
    final int width = source.photo.getWidth(), height = source.photo.getHeight();
    final RectF part = new RectF(0, 0, width, height);
    if (circle) {
      // the square around who or what is in it, from the head down when it is bigger
      final float side = Math.min(width, height);
      final Rect subject = source.subject();
      final float middleX = subject != null ? subject.exactCenterX() : width / 2f;
      final float left = Math.max(0f, Math.min(width - side, middleX - side / 2f));
      final float wanted = subject == null ? (height - side) / 2f : subject.height() > side * .9f ? subject.top - side * .06f : subject.exactCenterY() - side / 2f;
      final float top = Math.max(0f, Math.min(height - side, wanted));
      part.set(left, top, left + side, top + side);
    }
    final float edge = whiteEdge ? EDGE : 0f;
    final float scale = (SIZE - edge * 2f) / Math.max(part.width(), part.height());
    final int outWidth = Math.max(1, Math.min(SIZE, Math.round(part.width() * scale + edge * 2f))), outHeight = Math.max(1, Math.min(SIZE, Math.round(part.height() * scale + edge * 2f)));
    final Bitmap sticker = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
    final Canvas c = new Canvas(sticker);
    final RectF inside = new RectF(edge, edge, outWidth - edge, outHeight - edge);
    final float radius = circle ? inside.width() / 2f : Math.min(inside.width(), inside.height()) * .14f;
    if (whiteEdge) {
      final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
      white.setColor(Color.WHITE);
      c.drawRoundRect(0, 0, outWidth, outHeight, radius + edge, radius + edge, white);
    }
    final Matrix matrix = new Matrix();
    matrix.setTranslate(-part.left, -part.top);
    matrix.postScale(scale, scale);
    matrix.postTranslate(edge, edge);
    final Bitmap picture = smaller(source.photo, scale, matrix);
    final BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    shader.setLocalMatrix(matrix);
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    paint.setShader(shader);
    c.drawRoundRect(inside, radius, radius, paint);
    return sticker;
  }

  /** {@code sticker} as a file to send or to put in a pack. */
  @UiThread
  public static void save (@NonNull Bitmap sticker, @NonNull FileCallback callback) {
    Background.instance().post(() -> {
      File file = null;
      try {
        file = XgramCutoutExport.saveSticker(sticker);
      } catch (Throwable t) {
        Log.w("XGram: the sticker isn't saved", t);
      }
      final File saved = file;
      UI.post(() -> {
        if (saved == null) {
          UI.showToast(R.string.XgramStickerMakeFailed, Toast.LENGTH_SHORT);
        }
        callback.onFile(saved, sticker.getWidth(), sticker.getHeight());
      });
    });
  }

  @UiThread
  public static void addToPack (@NonNull MessagesController m, @NonNull File file) {
    if (!m.isDestroyed()) {
      XgramStickerPacks.addFiles(m, Collections.singletonList(file));
    }
  }

  /** The photo editor with the picture, cut out as it is with {@code shape} SHAPE_CUT; its Send makes it a sticker. */
  @UiThread
  public static void edit (@NonNull MessagesController m, @NonNull Source source, int shape) {
    Background.instance().post(() -> {
      ImageGalleryFile photo = null;
      try {
        photo = XgramCutoutExport.savePhotoToEdit(source.photo);
        photo.xgramForSticker = true;
        final byte[] removed = shape == SHAPE_CUT ? source.removed() : null;
        if (removed != null) {
          final PaintState state = new PaintState();
          state.xgramSetCutout(XgramCutout.of(source.photo.getWidth(), source.photo.getHeight(), removed));
          photo.setPaintState(state);
        }
      } catch (Throwable t) {
        Log.w("XGram: the sticker's picture isn't saved", t);
      }
      final ImageGalleryFile file = photo;
      UI.post(() -> {
        if (file == null) {
          UI.showToast(R.string.XgramStickerMakeFailed, Toast.LENGTH_SHORT);
        } else if (!m.isDestroyed()) {
          com.fahadali.xgram.layout.XgramDragDrop.openInEditor(m, file);
        }
      });
    });
  }
}
