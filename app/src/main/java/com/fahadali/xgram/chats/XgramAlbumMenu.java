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

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.appearance.XgramCompactMenu;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.core.Media;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.lambda.RunnableData;

/**
 * XGram: the albums of the attach menu's gallery as a Material 3 Expressive menu under its title: each album with its
 * newest picture and how many it holds, the one that shows now with a check, the folders in a group of their own. The
 * classic design keeps Telegram X's list.
 */
public final class XgramAlbumMenu {
  private XgramAlbumMenu () { }

  /** {@code title}: what the menu opens under. False: it can't open here, Telegram X's list does. */
  public static boolean show (@NonNull ViewController<?> c, @NonNull View title, @NonNull Media.Gallery gallery, @Nullable Media.GalleryBucket current, @NonNull RunnableData<Media.GalleryBucket> onPick) {
    final ViewController.Options.Builder b = new ViewController.Options.Builder();
    final List<Picture> pictures = new ArrayList<>();
    boolean inFolders = false;
    for (int i = 0; i < gallery.getBucketCount(); i++) {
      final Media.GalleryBucket album = gallery.getBucketForIndex(i);
      final boolean isFolder = album.getPriority() < Media.GalleryBucket.PRIORITY_ALL_FAVES;
      if (isFolder && !inFolders && i > 0) {
        b.item(ViewController.OptionItem.SEPARATOR);
      }
      inFolders = isFolder;
      final ViewController.OptionItem item = new ViewController.OptionItem.Builder().id(i + 1).name(album.getName()).build(); // 0 is a separator's
      final Picture picture = new Picture(album);
      pictures.add(picture);
      item.xgramLeading = picture;
      item.xgramTrailing = current != null && current.getId() == album.getId() ? XgramChoice.check() : new Count(album.size());
      b.item(item);
    }
    final PopupLayout popup = XgramCompactMenu.showDropDown(c, title, b.build(), (itemView, id) -> {
      if (id > 0 && id <= gallery.getBucketCount()) {
        onPick.runWithData(gallery.getBucketForIndex(id - 1));
      }
      return true;
    });
    if (popup == null) {
      return false;
    }
    popup.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override
      public void onViewAttachedToWindow (@NonNull View v) { }

      @Override
      public void onViewDetachedFromWindow (@NonNull View v) {
        for (Picture picture : pictures) {
          picture.destroy();
        }
      }
    });
    return true;
  }

  /** An album's newest picture, with round corners. */
  private static final class Picture extends Drawable {
    private final ImageReceiver receiver = new ImageReceiver(null, 0);
    private final Path clip = new Path();

    Picture (Media.GalleryBucket album) {
      receiver.setUpdateListener(r -> invalidateSelf());
      receiver.requestFile(album.getPreviewImage());
    }

    void destroy () {
      receiver.destroy();
    }

    @Override
    protected void onBoundsChange (@NonNull Rect bounds) {
      receiver.setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom);
      clip.rewind();
      clip.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, Screen.dp(XgramExpressive.CORNER_S), Screen.dp(XgramExpressive.CORNER_S), Path.Direction.CW);
    }

    @Override
    public void draw (@NonNull Canvas c) {
      if (receiver.needPlaceholder()) {
        c.drawPath(clip, Paints.fillingPaint(XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGHEST)));
      }
      c.save();
      c.clipPath(clip);
      receiver.draw(c);
      c.restore();
    }

    @Override
    public int getIntrinsicWidth () {
      return Screen.dp(36f);
    }

    @Override
    public int getIntrinsicHeight () {
      return Screen.dp(36f);
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) { }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }

  /** How many pictures and videos an album holds, at the end of its row. */
  private static final class Count extends Drawable {
    private final String text;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final int width;

    Count (int count) {
      text = Strings.buildCounter(count);
      paint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
      paint.setTextSize(Screen.dp(XgramExpressive.textSizeSp(XgramExpressive.TS_LABEL_L)));
      width = (int) Math.ceil(paint.measureText(text));
    }

    @Override
    public void draw (@NonNull Canvas c) {
      final Rect bounds = getBounds();
      paint.setColor(XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT));
      c.drawText(text, bounds.left, bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2f, paint);
    }

    @Override
    public int getIntrinsicWidth () {
      return width;
    }

    @Override
    public int getIntrinsicHeight () {
      return Screen.dp(24f);
    }

    @Override
    public void setAlpha (int alpha) { }

    @Override
    public void setColorFilter (@Nullable ColorFilter colorFilter) { }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity () {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
