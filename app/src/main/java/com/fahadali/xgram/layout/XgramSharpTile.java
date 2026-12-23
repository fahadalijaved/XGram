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
package com.fahadali.xgram.layout;

import android.graphics.Canvas;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;

/**
 * XGram: a shared media tile's photo, sharp once two fingers made the tiles bigger ({@link XgramGridPinch}). The grid
 * decodes its photos for the default tile, so a bigger one drew them soft. This one decodes the same file again at the
 * tile's size and is drawn over the small one when it is there (nothing flashes while it loads). Tiles of about the
 * default size or smaller never ask for it.
 */
public final class XgramSharpTile {
  /** Up to this much bigger than the decoded photo, it is left as it was. */
  private static final float ENOUGH = 1.3f;

  private final View view;
  private final float radius;
  @Nullable private ImageReceiver receiver;
  @Nullable private ImageFile source;
  private int size;
  private boolean attached = true;

  public XgramSharpTile (@NonNull View view, float radius) {
    this.view = view;
    this.radius = radius;
  }

  /** The tile shows {@code source} (null: nothing to sharpen) at {@code width}. */
  public void update (@Nullable ImageFile source, int width) {
    if (source == null || source.getClass() != ImageFile.class || source.getSize() <= 0 || width <= source.getSize() * ENOUGH) {
      clear();
      return;
    }
    if (receiver == null) {
      receiver = new ImageReceiver(view, 0);
      receiver.setAnimationDisabled(true);
      if (radius > 0f) {
        receiver.setRadius(radius);
      }
      if (!attached) {
        receiver.detach();
      }
    }
    receiver.setBounds(0, 0, width, width);
    if (this.source != source || this.size != width) {
      this.source = source;
      this.size = width;
      final ImageFile file = ImageFile.copyOf(source); // its size is a part of its key: the small one stays as it is
      file.setSize(width);
      file.setScaleType(source.getScaleType());
      file.setDecodeSquare(source.needDecodeSquare());
      receiver.requestFile(file);
    }
  }

  public void clear () {
    if (source != null) {
      source = null;
      size = 0;
      if (receiver != null) {
        receiver.requestFile(null);
      }
    }
  }

  public void attach () {
    attached = true;
    if (receiver != null) {
      receiver.attach();
    }
  }

  public void detach () {
    attached = false;
    if (receiver != null) {
      receiver.detach();
    }
  }

  /** Over the small photo, in the same place. */
  public void draw (Canvas c) {
    if (source != null && receiver != null && !receiver.needPlaceholder()) {
      receiver.draw(c);
    }
  }
}
