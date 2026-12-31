/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 26/12/2016
 */
package org.thunderdog.challegram.component.sharedmedia;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.loader.Receiver;
import org.thunderdog.challegram.loader.gif.GifReceiver;
import org.thunderdog.challegram.mediaview.data.MediaItem;
import org.thunderdog.challegram.telegram.TdlibMessageViewer;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.DrawAlgorithms;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.util.SelectableItemDelegate;
import org.thunderdog.challegram.widget.FileProgressComponent;
import org.thunderdog.challegram.widget.SimplestCheckBox;
import org.thunderdog.challegram.widget.SparseDrawableView;

import java.util.concurrent.TimeUnit;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.util.ClickHelper;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.lambda.Destroyable;

public class MediaSmallView extends SparseDrawableView implements Destroyable, FactorAnimator.Target, SelectableItemDelegate, TdlibUi.MessageProvider {
  private final ImageReceiver miniThumbnail;
  private final ImageReceiver preview, imageReceiver;
  private final GifReceiver gifReceiver;

  private FileProgressComponent.SimpleListener listener;
  private final BoolAnimator downloadedAnimator = new BoolAnimator(1, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 230l);

  public MediaSmallView (Context context) {
    super(context);

    this.miniThumbnail = new ImageReceiver(this, 0);
    this.preview = new ImageReceiver(this, 0);
    this.imageReceiver = new ImageReceiver(this, 0);
    this.gifReceiver = new GifReceiver(this);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram: Material 3 Expressive 4dp tiles, as in the attach gallery
      final float radius = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XS);
      this.miniThumbnail.setRadius(radius);
      this.preview.setRadius(radius);
      this.imageReceiver.setRadius(radius);
      this.gifReceiver.setRadius(radius);
    }
    this.xgramSharp = new com.fahadali.xgram.layout.XgramSharpTile(this, com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XS) : 0f);
  }

  // XGram: the photo at the size of a tile made bigger with two fingers
  private final com.fahadali.xgram.layout.XgramSharpTile xgramSharp;

  private void xgramUpdateSharp () {
    final boolean photo = item != null && item.isPhoto() && item.isLoaded() && !item.hasSpoiler() && item.getTargetGifFile() == null;
    xgramSharp.update(photo ? item.getTargetImageFile(false) : null, getMeasuredWidth());
  }

  public void setListener (FileProgressComponent.SimpleListener listener) {
    this.listener = listener;
  }

  @Override
  public void performDestroy () {
    setItem(null);
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    //noinspection SuspiciousNameCombination
    super.onMeasure(widthMeasureSpec, widthMeasureSpec);
    layoutReceivers();
  }

  private void layoutReceivers () {
    int width = getMeasuredWidth();
    int height = getMeasuredHeight();

    miniThumbnail.setBounds(0, 0, width, height);
    preview.setBounds(0, 0, width, height);
    imageReceiver.setBounds(0, 0, width, height);
    gifReceiver.setBounds(0, 0, width, height);
    xgramUpdateSharp(); // XGram
  }

  private MediaItem item;

  public void setItem (@Nullable MediaItem item) {
    if (this.item != null) {
      this.item.detachFromView(this);
      if (this.item.isLoading() && (item == null || this.item.getFileId() != item.getFileId()) && this.item.isPhoto()) {
        this.item.pauseAbandonedDownload();
      }
    }
    this.item = item;
    if (xgramPress != null) {
      xgramPress.setValue(0f); // XGram: a rebound tile is not pressed
    }
    if (item != null) {
      miniThumbnail.requestFile(item.getMiniThumbnail());
      if (item.hasSpoiler()) {
        imageReceiver.clear();
        gifReceiver.clear();
        preview.requestFile(item.getBlurredPreviewImageFile());
      } else {
        preview.requestFile(item.isLoaded() && item.getTargetGifFile() == null ? null : item.getPreviewImageFile());
        imageReceiver.requestFile(item.isLoaded() ? item.getTargetImageFile(false) : null);
        gifReceiver.requestFile(item.isLoaded() ? item.getTargetGifFile() : null);
      }
      downloadedAnimator.setValue(item.isLoaded(), false);
      item.attachToView(this);
      item.setSimpleListener(listener);
      item.download(false);
      setText(item.isVideo() && !item.isGifType() ? Strings.buildDuration(item.getVideoDuration(false, TimeUnit.SECONDS)) : null);
    } else {
      miniThumbnail.requestFile(null);
      preview.requestFile(null);
      imageReceiver.requestFile(null);
      gifReceiver.requestFile(null);
    }
    xgramUpdateSharp(); // XGram
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    if (helper != null && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramTrackPress(e); // XGram: M3 pressed state layer
    }
    return helper != null && helper.onTouchEvent(this, e);
  }

  // XGram: Material 3 pressed state layer on a tile: onSurface at 10% in the tile's 4dp shape, faded in and out on
  // the fast effects spring. A scroll (the list cancels the touch) or a move past the touch slop drops it.

  private @Nullable com.fahadali.xgram.appearance.XgramExpressive.Spring xgramPress;
  private float xgramDownX, xgramDownY;
  private int xgramTouchSlop = -1;

  private void xgramSetPressed (boolean pressed) {
    if (xgramPress == null) {
      if (!pressed) {
        return;
      }
      xgramPress = new com.fahadali.xgram.appearance.XgramExpressive.Spring(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_FAST, 0f, (s, value) -> invalidate());
    }
    xgramPress.animateTo(pressed ? 1f : 0f);
  }

  private void xgramTrackPress (MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        xgramDownX = e.getX();
        xgramDownY = e.getY();
        xgramSetPressed(true);
        break;
      }
      case MotionEvent.ACTION_MOVE: {
        if (xgramTouchSlop < 0) {
          xgramTouchSlop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        }
        if (Math.abs(e.getX() - xgramDownX) > xgramTouchSlop || Math.abs(e.getY() - xgramDownY) > xgramTouchSlop) {
          xgramSetPressed(false);
        }
        break;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        xgramSetPressed(false);
        break;
      }
    }
  }

  private void xgramDrawPressLayer (Canvas c, float radius) {
    final float factor = xgramPress != null ? Math.max(0f, Math.min(1f, xgramPress.getValue())) : 0f;
    if (factor <= 0f) {
      return;
    }
    RectF rect = Paints.getRectF();
    rect.set(0, 0, getMeasuredWidth(), getMeasuredHeight());
    final int color = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE);
    c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(color, com.fahadali.xgram.appearance.XgramExpressive.STATE_PRESSED * factor)));
  }

  private float selectableFactor;

  public void setSelectionFactor (float selectableFactor, float selectionFactor) {
    if (this.selectableFactor != selectableFactor) {
      this.selectableFactor = selectableFactor;
      forceSelectionFactor(selectionFactor);
      invalidate();
    } else {
      forceSelectionFactor(selectionFactor);
    }
  }

  public void setSelectableFactor (float factor) {
    if (this.selectableFactor != factor) {
      this.selectableFactor = factor;
      invalidate();
    }
  }

  private float selectionFactor;
  private FactorAnimator animator;

  public void forceSelectionFactor (float factor) {
    if (animator != null) {
      animator.forceFactor(factor);
    }
    setSelectionFactor(factor);
  }

  public void animateFactor (float factor) {
    if (animator == null) {
      animator = new FactorAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 180l, selectionFactor);
    }
    animator.animateTo(factor);
  }

  @Override
  public void setIsItemSelected (boolean isSelected, int selectionIndex) {
    animateFactor(isSelected ? 1f : 0f);
  }

  private void setSelectionFactor (float factor) {
    if (this.selectionFactor != factor) {
      this.selectionFactor = factor;
      invalidate();
    }
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    if (id == 1) {
      invalidate();
    } else {
      setSelectionFactor(factor);
    }
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) { }

  private boolean isAttached = true;

  public void attach () {
    if (!isAttached) {
      isAttached = true;
      gifReceiver.attach();
      imageReceiver.attach();
      miniThumbnail.attach();
      preview.attach();
      xgramSharp.attach(); // XGram
    }
  }

  public void detach () {
    if (isAttached) {
      isAttached = false;
      gifReceiver.detach();
      imageReceiver.detach();
      miniThumbnail.detach();
      preview.detach();
      xgramSharp.detach(); // XGram
    }
  }

  public void invalidateContent (MediaItem item) {
    if (this.item == item) {
      this.imageReceiver.requestFile(item != null && !item.hasSpoiler() ? item.getTargetImage() : null);
      this.gifReceiver.requestFile(item != null && !item.hasSpoiler() ? item.getTargetGifFile() : null);
      xgramUpdateSharp(); // XGram
    }
  }

  // Duration width

  private String text;
  private int textWidth;

  private void setText (String text) {
    if (this.text == null && text == null) {
      return;
    }
    if (text == null) {
      this.text = null;
      this.textWidth = 0;
      return;
    }
    if (this.text == null || !this.text.equals(text)) {
      this.text = text;
      this.textWidth = (int) U.measureText(text, Paints.whiteMediumPaint(12f, false, true));
    }
  }

  // Event listener

  private static final float SCALE = .24f;

  private Receiver findTargetReceiver () {
    return item == null ? null : imageReceiver.getCurrentFile() != null ? imageReceiver : gifReceiver;
  }

  @Override
  protected void onDraw (Canvas c) {
    if (item == null) {
      return;
    }

    final float selectionFactor = this.selectionFactor * this.selectableFactor;
    final boolean xgramM3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    final float xgramRadius = xgramM3 ? Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XS) : 0f;

    final boolean saved = selectionFactor != 0f;
    if (saved) {
      if (xgramM3) {
        // XGram: a selected tile sits on a secondaryContainer tile with the same 4dp corners
        RectF tile = Paints.getRectF();
        tile.set(preview.getLeft(), preview.getTop(), preview.getRight(), preview.getBottom());
        c.drawRoundRect(tile, xgramRadius, xgramRadius, Paints.fillingPaint(ColorUtils.alphaColor(selectionFactor, com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER))));
      } else {
        c.drawRect(preview.getLeft(), preview.getTop(), preview.getRight(), preview.getBottom(), Paints.fillingPaint(Theme.chatSelectionColor()));
      }
      c.save();
      final float scale = 1f - (selectionFactor * SCALE);
      c.scale(scale, scale, preview.centerX(), preview.centerY());
    }

    Receiver receiver = findTargetReceiver();
    final boolean scaled = receiver == gifReceiver && item != null && item.getType() == MediaItem.TYPE_VIDEO_MESSAGE;
    if (scaled) {
      c.save();
      c.clipRect(receiver.getLeft(), receiver.getTop(), receiver.getRight(), receiver.getBottom());
      float scale = (float) Math.sqrt(2);
      c.scale(scale, scale, getMeasuredWidth() / 2, getMeasuredHeight() / 2);
    }
    if (receiver.needPlaceholder()) {
      if (preview.needPlaceholder()) {
        if (miniThumbnail.needPlaceholder()) {
          if (xgramM3) {
            miniThumbnail.drawPlaceholderRounded(c, xgramRadius, com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGHEST)); // XGram
          } else {
            miniThumbnail.drawPlaceholder(c);
          }
        }
        miniThumbnail.draw(c);
      }
      preview.draw(c);
    }
    receiver.draw(c);
    xgramSharp.draw(c); // XGram
    if (scaled) {
      c.restore();
    }

    if (item.hasSpoiler()) {
      DrawAlgorithms.drawRoundRect(c, xgramRadius, preview.getLeft(), preview.getTop(), preview.getRight(), preview.getBottom(), Paints.fillingPaint(Theme.getColor(ColorId.spoilerMediaOverlay)));
      DrawAlgorithms.drawParticles(c, xgramRadius, preview.getLeft(), preview.getTop(), preview.getRight(), preview.getBottom(), 1f);
    }

    boolean isStreamingUI = item.isVideo() && Config.VIDEO_CLOUD_PLAYBACK_AVAILABLE;

    // XGram: in the Expressive grid the duration chip starts 6dp in from the tile's top start corner, clear of the
    // group's 16dp outer corner (XgramW2ProfileGrid paints outside it), on every tile so the chips line up
    int textLeft = receiver.getLeft() + Screen.dp(xgramM3 ? 9f : 7f);
    int textTop = receiver.getTop() + Screen.dp(xgramM3 ? 8f : 5f);

    // XGram: on tiles smaller than four in a row on a phone the length and the buttons shrink with the tile, or they lay on each other
    final float xgramScale = text != null && isStreamingUI ? Math.min(1f, getMeasuredWidth() / (float) Screen.dp(81f)) : 1f;
    final int xgramSize = Math.round(getMeasuredWidth() / xgramScale); // a tile is square
    if (xgramScale != 1f) {
      c.save();
      c.scale(xgramScale, xgramScale);
    }

    if (text != null) {
      float dlFactor = 1f - downloadedAnimator.getFloatValue();

      RectF rectF = Paints.getRectF();
      rectF.set(
        textLeft - Screen.dp(3f),
        textTop - Screen.dp(2f),
        textLeft + textWidth + Screen.dp(3f),
        textTop + Screen.dp(15f)
      );

      final int xgramScrim = xgramM3 ? 0x80000000 : 0x4c000000; // XGram: the M3 on-media scrim
      c.drawRoundRect(rectF, Screen.dp(4f), Screen.dp(4f), Paints.fillingPaint(xgramScrim));
      c.drawText(text, textLeft, textTop + Screen.dp(11f), Paints.whiteMediumPaint(12f, false, false)); // TODO

      item.getFileProgress().setDownloadedIconRes(FileProgressComponent.PLAY_ICON);
      item.getFileProgress().setPausedIconRes(R.drawable.baseline_cloud_download_16);

      if (isStreamingUI) {
        // XGram: the download button has the bottom end corner to itself, clear of the play button, and is tapped anywhere in that
        // corner. It was the start of the chip: under the play button, and as small as the chip
        final int xgramDisk = Screen.dp(24f), xgramEnd = xgramSize - Screen.dp(5f);
        if (!xgramM3 && dlFactor > 0f) {
          c.drawCircle(xgramEnd - xgramDisk / 2f, xgramEnd - xgramDisk / 2f, xgramDisk / 2f, Paints.fillingPaint(ColorUtils.alphaColor(dlFactor, xgramScrim)));
        }
        item.getFileProgress().xgramSetCornerDisk(xgramEnd - xgramDisk, xgramEnd - xgramDisk, xgramEnd, xgramEnd);
        item.getFileProgress().setVideoStreamingProgressHidden(false);
        rectF.set(getMeasuredWidth() * .58f, getMeasuredHeight() * .58f, getMeasuredWidth(), getMeasuredHeight()); // where the finger is, so of the tile as it is
        item.getFileProgress().setVideoStreamingOptions(false, false, FileProgressComponent.STREAMING_UI_MODE_EXTRA_SMALL, rectF, downloadedAnimator);
        rectF.set(xgramEnd - xgramDisk, xgramEnd - xgramDisk, xgramEnd, xgramEnd);
        item.getFileProgress().setVideoStreamingClippingRect(rectF);
      }
    }

    if (item.isVideo() || item.isGif() || item.getType() == MediaItem.TYPE_VIDEO_MESSAGE) {
      item.drawComponents(this, c, 0, 0, xgramSize, xgramSize);
    }

    if (xgramScale != 1f) {
      c.restore();
    }

    if (saved) {
      c.restore();
    }

    if (xgramM3) {
      xgramDrawPressLayer(c, xgramRadius);
    }

    if (this.selectableFactor != 0f) {
      final int centerX = receiver.centerX() + (int) ((float) receiver.getWidth() * (1f - SCALE)) / 2;
      final int centerY = receiver.centerY() - (int) ((float) receiver.getHeight() * (1f - SCALE)) / 2;
      final int radius = Screen.dp(9f + 2f * selectionFactor);

      // XGram: the ring cuts the check out of the selected tile's secondaryContainer
      final int toColor = xgramM3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : ColorUtils.compositeColor(Theme.fillingColor(), Theme.chatSelectionColor());
      c.drawCircle(centerX, centerY, radius, Paints.getOuterCheckPaint(ColorUtils.alphaColor(selectableFactor, ColorUtils.fromToArgb(0xffffffff, toColor, selectionFactor))));

      if (selectionFactor != 0f) {
        SimplestCheckBox.draw(c, centerX, centerY, selectionFactor, null);
      }
    }
  }

  // Click

  private ClickHelper helper;

  public void initWithClickDelegate (ClickHelper.Delegate delegate) {
    helper = new ClickHelper(delegate);
  }

  // MessageProvider


  @Override
  public TdApi.Message getVisibleMessage () {
    return item != null ? item.getMessage() : null;
  }

  @Override
  public int getVisibleMessageFlags () {
    Receiver receiver = findTargetReceiver();
    if (item.hasSpoiler() || receiver == null || receiver.needPlaceholder()) {
      return TdlibMessageViewer.Flags.NO_SCREENSHOT_NOTIFICATION;
    }
    return 0;
  }
}
