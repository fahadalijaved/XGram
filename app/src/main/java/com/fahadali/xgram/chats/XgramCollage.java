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

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import com.fahadali.xgram.editor.XgramCutoutExport;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.loader.ImageReader;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * "As one picture": the picked photos side by side in one, with their edits (hold Send in the gallery). This has the
 * layouts and the drawing, which the preview (XgramCollageDialog) and the sent picture share.
 */
public final class XgramCollage {
  private XgramCollage () { }

  public static final int MIN_COUNT = 2, MAX_COUNT = 9;

  public static final int SHAPE_SQUARE = 0, SHAPE_TALL = 1, SHAPE_WIDE = 2;

  /** The long side of the sent picture; sending makes it smaller unless photos go in HD. */
  private static final int SIZE = 2560;
  /** The long side of a photo in the preview. */
  private static final int PREVIEW_SIZE = 720;

  private static final float SPACE = .02f, RADIUS = .035f; // parts of the short side
  private static final int LIGHT = 0xffffffff, DARK = 0xff101012;
  private static final int LIGHT_EMPTY = 0xffe3e3e8, DARK_EMPTY = 0xff2b2b30; // a photo that isn't there yet

  /** One photo and the part of it that shows in its frame: 0 is its left or top edge, 1 the right or bottom one. */
  public static final class Place {
    public final ImageFile file;
    @Nullable public final Bitmap bitmap;
    public final float x, y;

    public Place (@NonNull ImageFile file, @Nullable Bitmap bitmap, float x, float y) {
      this.file = file;
      this.bitmap = bitmap;
      this.x = x;
      this.y = y;
    }

    public Place withBitmap (@Nullable Bitmap bitmap) {
      return new Place(file, bitmap, x, y);
    }
  }

  /** What can be chosen about it. */
  public static final class Look {
    public final int shape;
    public final boolean hasSpace, isRound, isDark;

    public Look (int shape, boolean hasSpace, boolean isRound, boolean isDark) {
      this.shape = shape;
      this.hasSpace = hasSpace;
      this.isRound = isRound;
      this.isDark = isDark;
    }
  }

  public interface PictureCallback {
    /** @param bitmap null when it can't be read */
    void onPicture (ImageFile file, @Nullable Bitmap bitmap);
  }

  public interface DoneCallback {
    /** @param file null when it couldn't be made */
    void onDone (@Nullable ImageGalleryFile file);
  }

  /** Several files with a photo among them: the menu has the entry, and {@link #problem} says what is in the way. */
  public static boolean isOffered (@Nullable List<ImageFile> files) {
    if (files == null || files.size() < MIN_COUNT) {
      return false;
    }
    boolean hasPhoto = false;
    for (ImageFile file : files) {
      if (!(file instanceof ImageGalleryFile)) {
        return false;
      }
      hasPhoto |= !((ImageGalleryFile) file).isVideo();
    }
    return hasPhoto;
  }

  /** Two to nine photos, no video among them, and none that disappears after it was seen. Returns the text that says what is wrong, 0 when nothing is. */
  @StringRes
  public static int problem (List<ImageFile> files) {
    for (ImageFile file : files) {
      if (((ImageGalleryFile) file).isVideo()) {
        return R.string.XgramCollageNoVideo;
      }
      if (file.getSelfDestructType() != null) {
        return R.string.XgramCollageNoTimer;
      }
    }
    return files.size() > MAX_COUNT ? R.string.XgramCollageTooMany : 0;
  }

  /** How many characters the photos' captions are too long for one message, when put together as {@link #captions} does. */
  public static int captionOver (List<ImageFile> files, int max) {
    int length = 0;
    for (ImageFile file : files) {
      final TdApi.FormattedText caption = ((ImageGalleryFile) file).getCaption(false, false);
      if (caption != null && caption.text != null && !caption.text.trim().isEmpty()) {
        length += (length > 0 ? 1 : 0) + caption.text.codePointCount(0, caption.text.length());
      }
    }
    return Math.max(0, length - max);
  }

  // Layouts

  /** So many photos in each row, for 2, 3… photos; each is there turned too, as columns. */
  private static final int[][][] ROWS = {
    {{2}},
    {{1, 2}, {2, 1}, {3}},
    {{2, 2}, {1, 3}, {3, 1}, {1, 2, 1}, {4}},
    {{2, 3}, {3, 2}, {1, 2, 2}, {2, 2, 1}, {1, 4}},
    {{3, 3}, {1, 2, 3}, {3, 2, 1}, {2, 4}},
    {{2, 3, 2}, {3, 1, 3}, {1, 3, 3}, {3, 4}},
    {{3, 2, 3}, {2, 3, 3}, {3, 3, 2}, {4, 4}},
    {{3, 3, 3}, {2, 3, 4}, {4, 3, 2}, {1, 4, 4}}
  };

  /** The frames of every layout for {@code count} photos, as parts of the picture (0 to 1). */
  @NonNull
  public static List<RectF[]> layouts (int count) {
    final List<RectF[]> result = new ArrayList<>();
    for (int[] rows : ROWS[Math.max(MIN_COUNT, Math.min(MAX_COUNT, count)) - MIN_COUNT]) {
      final RectF[] frames = frames(rows, count);
      result.add(frames);
      final RectF[] turned = new RectF[frames.length];
      for (int i = 0; i < frames.length; i++) {
        final RectF frame = frames[i];
        turned[i] = new RectF(frame.top, frame.left, frame.bottom, frame.right);
      }
      if (!isSame(frames, turned)) {
        result.add(turned);
      }
    }
    return result;
  }

  private static RectF[] frames (int[] rows, int count) {
    // A row with fewer photos is higher: they are wider, too
    float total = 0f;
    for (int row : rows) {
      total += weight(row);
    }
    final RectF[] frames = new RectF[count];
    int index = 0;
    float top = 0f;
    for (int row : rows) {
      final float bottom = top + weight(row) / total;
      for (int i = 0; i < row; i++) {
        frames[index++] = new RectF((float) i / row, top, (float) (i + 1) / row, bottom);
      }
      top = bottom;
    }
    return frames;
  }

  private static float weight (int row) {
    return (float) Math.pow(row, -.6);
  }

  /** A grid turned is the same grid. */
  private static boolean isSame (RectF[] a, RectF[] b) {
    for (RectF one : a) {
      boolean found = false;
      for (RectF other : b) {
        found |= Math.abs(one.left - other.left) + Math.abs(one.top - other.top) + Math.abs(one.right - other.right) + Math.abs(one.bottom - other.bottom) < .01f;
      }
      if (!found) {
        return false;
      }
    }
    return true;
  }

  /** Width by height. */
  public static float ratio (int shape) {
    return shape == SHAPE_TALL ? .8f : shape == SHAPE_WIDE ? 4f / 3f : 1f;
  }

  /** The frame at this place of the picture, -1: none. */
  public static int frameAt (RectF[] frames, float x, float y) {
    for (int i = 0; i < frames.length; i++) {
      if (frames[i].contains(x, y)) {
        return i;
      }
    }
    return -1;
  }

  private static float space (float width, float height, Look look) {
    return look.hasSpace ? Math.min(width, height) * SPACE : 0f;
  }

  private static void place (RectF out, RectF frame, float width, float height, float space) {
    final float half = space / 2f;
    out.set(
      half + frame.left * (width - space) + half, half + frame.top * (height - space) + half,
      half + frame.right * (width - space) - half, half + frame.bottom * (height - space) - half
    );
  }

  /** {@code place} after its photo was dragged by so much in its frame. */
  @NonNull
  public static Place moved (Place place, RectF frame, Look look, float width, float height, float dx, float dy) {
    if (place.bitmap == null) {
      return place;
    }
    final RectF rect = new RectF();
    place(rect, frame, width, height, space(width, height, look));
    final float scale = Math.max(rect.width() / place.bitmap.getWidth(), rect.height() / place.bitmap.getHeight());
    final float freeX = place.bitmap.getWidth() * scale - rect.width(), freeY = place.bitmap.getHeight() * scale - rect.height();
    return new Place(place.file, place.bitmap,
      freeX < 1f ? place.x : Math.max(0f, Math.min(1f, place.x - dx / freeX)),
      freeY < 1f ? place.y : Math.max(0f, Math.min(1f, place.y - dy / freeY))
    );
  }

  /** The photos, each in its frame. */
  public static void draw (Canvas c, float width, float height, RectF[] frames, List<Place> places, Look look) {
    c.drawColor(look.isDark ? DARK : LIGHT);
    for (int i = 0; i < frames.length && i < places.size(); i++) {
      drawPhoto(c, width, height, frames[i], places.get(i), look);
    }
  }

  private static void drawPhoto (Canvas c, float width, float height, RectF frame, Place place, Look look) {
    final Bitmap bitmap = place.bitmap;
    final RectF rect = new RectF();
    place(rect, frame, width, height, space(width, height, look));
    if (!look.hasSpace) {
      // Neighbours meet on whole pixels: no thin line between them
      rect.set(Math.round(rect.left), Math.round(rect.top), Math.round(rect.right), Math.round(rect.bottom));
    }
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    if (bitmap == null || bitmap.isRecycled()) {
      paint.setColor(look.isDark ? DARK_EMPTY : LIGHT_EMPTY);
    } else {
      final float scale = Math.max(rect.width() / bitmap.getWidth(), rect.height() / bitmap.getHeight());
      final Matrix matrix = new Matrix();
      matrix.setScale(scale, scale);
      matrix.postTranslate(rect.left - (bitmap.getWidth() * scale - rect.width()) * place.x, rect.top - (bitmap.getHeight() * scale - rect.height()) * place.y);
      final BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      shader.setLocalMatrix(matrix);
      paint.setShader(shader);
    }
    if (look.isRound) {
      final float radius = Math.min(width, height) * RADIUS;
      c.drawRoundRect(rect, radius, radius, paint);
    } else {
      c.drawRect(rect, paint);
    }
  }

  // Photos

  /** The photos for the preview, one after another. @return stops it */
  @UiThread
  public static Runnable load (List<ImageFile> files, PictureCallback callback) {
    final AtomicBoolean isStopped = new AtomicBoolean();
    // After what the image reader still has to do: a photo's filters are written there
    ImageReader.instance().post(() -> Background.instance().post(() -> {
      for (ImageFile file : files) {
        if (isStopped.get()) {
          return;
        }
        final Bitmap bitmap = read(file, PREVIEW_SIZE);
        UI.post(() -> {
          if (!isStopped.get()) {
            callback.onPicture(file, bitmap);
          }
        });
      }
    }));
    return () -> isStopped.set(true);
  }

  @WorkerThread
  private static @Nullable Bitmap read (ImageFile file, int size) {
    try {
      return XgramCutoutExport.picture((ImageGalleryFile) file, size);
    } catch (Throwable t) {
      Log.e("XGram: can't read a photo for one picture", t);
      return null;
    }
  }

  /** Draws it in full size into a file to send, with the photos' captions. */
  @UiThread
  public static void make (List<Place> places, RectF[] frames, Look look, DoneCallback callback) {
    final List<Place> all = Collections.unmodifiableList(new ArrayList<>(places));
    ImageReader.instance().post(() -> Background.instance().post(() -> {
      ImageGalleryFile file = null;
      Bitmap picture = null;
      try {
        final float ratio = ratio(look.shape);
        final int width = ratio >= 1f ? SIZE : Math.round(SIZE * ratio), height = ratio >= 1f ? Math.round(SIZE / ratio) : SIZE;
        picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(picture);
        c.drawColor(look.isDark ? DARK : LIGHT);
        for (int i = 0; i < frames.length; i++) {
          final Place place = all.get(i);
          // Twice the frame's long side is enough for a photo of any usual shape to fill it
          final float side = Math.max(frames[i].width() * width, frames[i].height() * height);
          final Bitmap bitmap = read(place.file, Math.min(SIZE, Math.round(side * 2f)));
          if (bitmap == null) {
            throw new IllegalStateException("photo " + i);
          }
          drawPhoto(c, width, height, frames[i], place.withBitmap(bitmap), look);
          bitmap.recycle();
        }
        picture.setHasAlpha(false);
        file = XgramCutoutExport.saveToSend(picture);
        file.setCaption(captions(all));
      } catch (Throwable t) {
        Log.e("XGram: can't make one picture", t);
        file = null;
      } finally {
        if (picture != null) {
          picture.recycle();
        }
      }
      final ImageGalleryFile done = file;
      UI.post(() -> callback.onDone(done));
    }));
  }

  /** Every photo's caption, each on its own line. */
  private static @Nullable TdApi.FormattedText captions (List<Place> places) {
    final StringBuilder text = new StringBuilder();
    final List<TdApi.TextEntity> entities = new ArrayList<>();
    for (Place place : places) {
      final TdApi.FormattedText caption = ((ImageGalleryFile) place.file).getCaption(false, false);
      if (caption == null || caption.text == null || caption.text.trim().isEmpty()) {
        continue;
      }
      if (text.length() > 0) {
        text.append('\n');
      }
      if (caption.entities != null) {
        for (TdApi.TextEntity entity : caption.entities) {
          entities.add(new TdApi.TextEntity(entity.offset + text.length(), entity.length, entity.type));
        }
      }
      text.append(caption.text);
    }
    return text.length() == 0 ? null : new TdApi.FormattedText(text.toString(), entities.toArray(new TdApi.TextEntity[0]));
  }
}
