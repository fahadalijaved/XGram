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
 * File created on 12/05/2015 at 12:27
 */
package org.thunderdog.challegram.loader;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.filegen.PhotoGenerationInfo;
import org.thunderdog.challegram.filegen.VideoGenerationInfo;
import org.thunderdog.challegram.mediaview.crop.CropState;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.BitwiseUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.StringUtils;
import tgx.td.Td;

public class ImageGalleryFile extends ImageFile implements Comparable<ImageGalleryFile> {
  private static int CURRENT_ID = ImageFile.GALLERY_START_ID;

  /** XGram: this send in HD (true) or standard quality (false), null = Settings › Chats and messages › Send photos in HD. */
  public Boolean xgramHd;

  /** XGram: the path of the SVG that this picture is drawn from (XgramSvg.drawForGallery), or null: a photo as any other. */
  public String xgramSvg;
  /** XGram: opened to make a sticker of it (XgramStickerMaker): Send offers that first, with or without a cut-out. */
  public boolean xgramForSticker;

  private static final int FLAG_NEED_THUMB = 0x01;
  private static final int FLAG_IS_VIDEO = 0x02;
  private static final int FLAG_MUTE_VIDEO = 0x04;
  private static final int FLAG_FROM_CAMERA = 0x08;
  private static final int FLAG_UNREADY = 0x10;

  private final long id;
  private final Long idObj;
  private final long dateTaken;

  private final int width, height;
  private final long bucketId;

  private int flags;

  private int postRotate;

  private long startTimeUs = -1, endTimeUs = -1, totalDurationUs = -1;
  private double videoWidth, videoHeight;
  private long videoBitrate;
  private int videoFrameRate;

  private boolean isFavorite;

  public ImageGalleryFile (long imageId, String path, long dateTaken, int width, int height, long bucketId, boolean needThumb) {
    super(null, TD.newFile(CURRENT_ID--, Integer.toString(CURRENT_ID), path, 1));
    this.id = imageId;
    this.idObj = imageId;
    this.dateTaken = dateTaken;
    this.width = width;
    this.height = height;
    this.bucketId = bucketId;
    this.flags = needThumb ? FLAG_NEED_THUMB : 0;
  }

  public ImageGalleryFile (ImageGalleryFile source) {
    super(null, source.file);
    this.id = source.id;
    this.idObj = source.idObj;
    this.dateTaken = source.dateTaken;
    this.width = source.width;
    this.height = source.height;
    this.bucketId = source.bucketId;
    this.flags = source.flags;
    this.rotation = source.rotation;
    this.postRotate = source.postRotate;
    this.startTimeUs = source.startTimeUs;
    this.endTimeUs = source.endTimeUs;
    this.totalDurationUs = source.totalDurationUs;
    this.videoWidth = source.videoWidth;
    this.videoHeight = source.videoHeight;
    this.videoBitrate = source.videoBitrate;
    this.videoFrameRate = source.videoFrameRate;
    this.duration = source.duration;
    this.mimeType = source.mimeType;
    // this.caption = source.caption;
    this.isFavorite = source.isFavorite;
    this.xgramSvg = source.xgramSvg;
    this.xgramForSticker = source.xgramForSticker;
    setSize(source.getSize());
  }

  public void setFavorite (boolean favorite) {
    isFavorite = favorite;
  }

  public boolean isFavorite () {
    return isFavorite;
  }

  @Override
  public int compareTo (ImageGalleryFile o) {
    long t1 = getDateTaken();
    long t2 = o.getDateTaken();
    if (t1 != t2)
      return Long.compare(t2, t1);
    return Long.compare(o.getGalleryId(), getGalleryId());
  }

  public int rotateBy90Degrees () {
    this.postRotate = MathUtils.modulo(postRotate - 90, 360);
    return postRotate;
  }

  public void setPostRotate (int rotate) {
    this.postRotate = rotate;
  }

  public int getPostRotate () {
    return postRotate;
  }

  public long getStartTimeUs () {
    return startTimeUs;
  }

  public long getEndTimeUs () {
    return endTimeUs;
  }

  public long getTotalDurationUs () {
    return totalDurationUs;
  }

  public boolean hasTrim () {
    return startTimeUs != -1 && totalDurationUs != -1;
  }

  public boolean hasCrop () {
    CropState cropState = getCropState();
    return cropState != null && !cropState.isEmpty();
  }

  public boolean setVideoInformation (long totalDurationUs, double width, double height, int frameRate, long bitrate) {
    if (this.totalDurationUs != totalDurationUs || this.videoWidth != width || this.videoHeight != height || this.videoFrameRate != frameRate || this.videoBitrate != bitrate) {
      this.totalDurationUs = totalDurationUs;
      this.videoWidth = width;
      this.videoHeight = height;
      this.videoFrameRate = frameRate;
      this.videoBitrate = bitrate;
      return true;
    }
    return false;
  }

  public double getVideoWidth () {
    return videoWidth;
  }

  public double getVideoHeight () {
    return videoHeight;
  }

  public long getVideoBitrate () {
    return videoBitrate;
  }

  public int getVideoFrameRate () {
    return videoFrameRate;
  }

  public boolean setTrim (long startTimeUs, long endTimeUs, long totalDurationUs) {
    if (this.startTimeUs != startTimeUs || this.endTimeUs != endTimeUs || this.totalDurationUs != totalDurationUs) {
      this.startTimeUs = startTimeUs;
      this.endTimeUs = endTimeUs;
      this.totalDurationUs = totalDurationUs;
      notifyChanged();
      return true;
    }
    return false;
  }

  public boolean toggleMuteVideo () {
    flags ^= FLAG_MUTE_VIDEO;
    return shouldMuteVideo();
  }

  public void setFromCamera () {
    flags |= FLAG_FROM_CAMERA;
  }

  public boolean isFromCamera () {
    return (flags & FLAG_FROM_CAMERA) != 0;
  }

  public void setReady () {
    flags &= ~FLAG_UNREADY;
  }

  public boolean isReady () {
    return (flags & FLAG_UNREADY) == 0;
  }

  public boolean shouldMuteVideo () {
    return (flags & FLAG_MUTE_VIDEO) != 0;
  }

  @Override
  public int getId () {
    return getFilePath().hashCode();
  }

  public boolean needThumb () {
    return (flags & FLAG_NEED_THUMB) != 0;
  }

  public void setNeedThumb (boolean needThumb) {
    this.flags = BitwiseUtils.setFlag(this.flags, FLAG_NEED_THUMB, needThumb);
  }

  public long getDateTaken () {
    return dateTaken;
  }

  public boolean canSendAsFile () {
    if (getSelfDestructType() != null)
      return false;
    if (isVideo()) {
      return VideoGenerationInfo.canSendInOriginalQuality(this);
    } else {
      return PhotoGenerationInfo.isEmpty(this);
    }
  }

  @Override
  public boolean isProbablyRotated () {
    return true;
  }

  @Override
  public int getVisualRotation () {
    return MathUtils.modulo(rotation + postRotate, 360);
  }

  public boolean isVideo () {
    return (flags & FLAG_IS_VIDEO) != 0;
  }

  private long duration;
  private String mimeType;

  public void setIsVideo (long duration, String mimeType) {
    this.flags |= FLAG_IS_VIDEO;
    this.duration = duration;
    this.mimeType = mimeType;
  }

  private TdApi.FormattedText caption;

  public void setCaption (TdApi.FormattedText text) {
    if (Td.isEmpty(text)) {
      this.caption = null;
    } else {
      this.caption = text;
    }
  }

  public boolean canDisableMarkdown () {
    TdApi.FormattedText markdown = getCaption(true, true);
    TdApi.FormattedText noMarkdown = getCaption(true, false);
    return !Td.equalsTo(markdown, noMarkdown, true);
  }

  public boolean hasCaption () {
    return !Td.isEmpty(caption);
  }

  public TdApi.FormattedText getCaption (boolean obtain, boolean parseMarkdown) {
    if (obtain) {
      if (Td.isEmpty(caption)) {
        return null;
      }
      TdApi.FormattedText result = new TdApi.FormattedText(caption.text, caption.entities);
      if (parseMarkdown)
        Td.parseMarkdown(result);
      return result;
    }
    return caption;
  }

  public String getVideoMimeType () {
    return mimeType;
  }

  public int getVideoDuration (boolean trimmed) {
    return (int) getVideoDuration(trimmed, TimeUnit.SECONDS);
  }

  public long getVideoDuration (boolean trimmed, TimeUnit unit) {
    if (trimmed && hasTrim()) {
      if (endTimeUs == -1) {
        return unit.convert(
          TimeUnit.MILLISECONDS.toMicros(duration) - startTimeUs,
          TimeUnit.MICROSECONDS
        );
      } else {
        return unit.convert(endTimeUs - startTimeUs, TimeUnit.MICROSECONDS);
      }
    }
    return unit.convert(duration, TimeUnit.MILLISECONDS);
  }

  public long getGalleryId () {
    return id;
  }

  public int getWidth () {
    // 0, 90, 180, 270
    return U.isRotated(getVisualRotation()) ? height : width;
  }

  public int getWidthCropRotated () {
    return U.isRotated(getVisualRotationWithCropRotation()) ? height : width;
  }

  public int getHeightCropRotated () {
    return U.isRotated(getVisualRotationWithCropRotation()) ? width : height;
  }

  public int getHeight () {
    return U.isRotated(getVisualRotation()) ? width : height;
  }

  public void getOutputSize (int[] out) {
    int outWidth, outHeight;
    CropState cropState = getCropState();
    if (cropState == null || cropState.isEmpty()) {
      outWidth = getWidth();
      outHeight = getHeight();
    } else {
      if (U.isRotated(getVisualRotation() + cropState.getRotateBy())) {
        outWidth = height;
        outHeight = width;
      } else {
        outWidth = width;
        outHeight = height;
      }
      if (!cropState.isRegionEmpty()) {
        double width = cropState.getRegionWidth();
        double height = cropState.getRegionHeight();

        outWidth *= width;
        outHeight *= height;
      }
    }

    float scale = Math.min((float) PhotoGenerationInfo.SIZE_LIMIT / outWidth, (float) PhotoGenerationInfo.SIZE_LIMIT / outHeight);
    if (scale < 1.0f) {
      outWidth *= scale;
      outHeight *= scale;
    }

    out[0] = outWidth;
    out[1] = outHeight;
  }

  public boolean isScreenshot () {
    String path = getFile().local.path;
    if (!StringUtils.isEmpty(path)) {
      String name = U.getFileName(path);
      return U.isScreenshotFolder(name);
    }
    return false;
  }

  @Override
  protected String buildImageKey () {
    return file.local.path + "?" + (startTimeUs > 0 ? startTimeUs : "") + (needThumb() ? "thumb" + id : "");
  }

  public int getVisualRotationWithCropRotation () {
    CropState cropState = getCropState();
    if (cropState != null) {
      return MathUtils.modulo(getVisualRotation() + cropState.getRotateBy(), 360);
    } else {
      return getVisualRotation();
    }
  }

  @Override
  public byte getType () {
    return TYPE_GALLERY;
  }

  // XGram: a picture that waits in the message box is kept when the app closes (XgramPictureDrafts): where it is, and what
  // was done to it. Its caption isn't in here

  /** The drawing as it was kept last: a big one is a file of its own, written once. */
  private String xgramSavedPaint;
  /** The same for its cut-out: the number of its file. */
  private long xgramSavedCutout;

  @Override
  public boolean setPaintState (org.thunderdog.challegram.mediaview.paint.PaintState state) {
    xgramOnEdited();
    return super.setPaintState(state);
  }

  /** The photo editor is done: the drawing may have changed in place. */
  public void xgramOnEdited () {
    xgramSavedPaint = null;
    xgramSavedCutout = 0;
  }

  /** Cropped, turned, adjusted, drawn on, cut out or shortened. */
  public boolean xgramIsEdited () {
    final CropState crop = getCropState();
    final org.thunderdog.challegram.mediaview.data.FiltersState filters = getFiltersState();
    final org.thunderdog.challegram.mediaview.paint.PaintState paint = getPaintState();
    return postRotate != 0 || hasTrim() || (crop != null && !crop.isEmpty()) || (filters != null && !filters.isEmpty()) || (paint != null && !paint.isEmpty());
  }

  private long xgramFiltersId;

  /** The number of the file its adjusted picture is in: the gallery's, until it has one of its own. */
  public long xgramFiltersId () {
    return xgramFiltersId != 0 ? xgramFiltersId : id;
  }

  /** It waits in a message box from now on: its adjusted picture is a file of its own, whatever another chat makes of the same photo. */
  public void xgramOwnFilters () {
    if (xgramFiltersId != 0) {
      return;
    }
    final org.thunderdog.challegram.mediaview.data.FiltersState filters = getFiltersState();
    if (filters != null && com.fahadali.xgram.chats.XgramPictureDrafts.isOwnId(filters.getSessionId())) {
      xgramFiltersId = filters.getSessionId(); // it came back
      return;
    }
    xgramFiltersId = com.fahadali.xgram.chats.XgramPictureDrafts.newOwnId();
    if (filters != null && !filters.isEmpty()) {
      final String from = ImageFilteredFile.getPath(filters);
      final org.thunderdog.challegram.mediaview.data.FiltersState own = new org.thunderdog.challegram.mediaview.data.FiltersState(filters);
      own.setSessionId(filters.isPrivateSession(), xgramFiltersId);
      setFiltersState(own);
      final String to = ImageFilteredFile.getPath(own);
      ImageReader.instance().post(() -> { // where it is written and removed, so in turn
        try {
          java.nio.file.Files.copy(new File(from).toPath(), new File(to).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable t) {
          org.thunderdog.challegram.Log.w("Couldn't keep the adjusted picture", t);
        }
      });
    }
  }

  public org.json.JSONObject xgramSave () throws org.json.JSONException {
    final org.json.JSONObject o = new org.json.JSONObject();
    o.put("id", id).put("path", file.local.path).put("date", dateTaken).put("width", width).put("height", height).put("bucket", bucketId);
    o.put("flags", flags & ~FLAG_UNREADY).put("size", getSize()).put("rotation", rotation).put("turned", postRotate).put("favorite", isFavorite);
    if (isVideo()) {
      o.put("duration", duration).put("mime", mimeType);
      o.put("start", startTimeUs).put("end", endTimeUs).put("total", totalDurationUs);
      o.put("videoWidth", videoWidth).put("videoHeight", videoHeight).put("bitrate", videoBitrate).put("fps", videoFrameRate);
    }
    if (xgramHd != null) {
      o.put("hd", xgramHd.booleanValue());
    }
    if (xgramSvg != null) {
      o.put("svg", xgramSvg);
    }
    final TdApi.MessageSelfDestructType ttl = getSelfDestructType();
    if (ttl != null) {
      o.put("ttl", ttl instanceof TdApi.MessageSelfDestructTypeTimer ? ((TdApi.MessageSelfDestructTypeTimer) ttl).selfDestructTime : 0);
    }
    final CropState crop = getCropState();
    if (crop != null && !crop.isEmpty()) {
      o.put("crop", org.thunderdog.challegram.mediaview.crop.CropStateParser.toParsableString(crop));
    }
    final org.thunderdog.challegram.mediaview.data.FiltersState filters = getFiltersState();
    if (filters != null && !filters.isEmpty()) {
      o.put("filters", filters.toString()).put("filtersId", filters.getSessionId()).put("filtersPrivate", filters.isPrivateSession());
    }
    final org.thunderdog.challegram.mediaview.paint.PaintState paint = getPaintState();
    if (paint != null && !paint.isEmpty()) {
      if (xgramSavedPaint == null) {
        xgramSavedPaint = paint.saveAndSerializeToString();
      }
      o.put("paint", xgramSavedPaint);
      if (paint.hasCutout()) {
        if (xgramSavedCutout == 0) {
          final long own = com.fahadali.xgram.chats.XgramPictureDrafts.newOwnId();
          try {
            java.nio.file.Files.write(com.fahadali.xgram.chats.XgramPictureDrafts.ownFile(own, "cut").toPath(), paint.getCutout().save());
            xgramSavedCutout = own;
          } catch (Throwable t) {
            org.thunderdog.challegram.Log.w("Couldn't keep the cut-out", t);
          }
        }
        o.put("cutout", xgramSavedCutout);
      }
    }
    return o;
  }

  public static @androidx.annotation.Nullable ImageGalleryFile xgramRestore (org.json.JSONObject o) {
    final String path = o.optString("path");
    if (StringUtils.isEmpty(path)) {
      return null;
    }
    final ImageGalleryFile file = new ImageGalleryFile(o.optLong("id"), path, o.optLong("date"), o.optInt("width"), o.optInt("height"), o.optLong("bucket"), false);
    file.flags = o.optInt("flags");
    file.setScaleType(CENTER_CROP);
    file.setSize(o.optInt("size"));
    file.rotation = o.optInt("rotation");
    file.postRotate = o.optInt("turned");
    file.isFavorite = o.optBoolean("favorite");
    if (file.isVideo()) {
      file.duration = o.optLong("duration");
      file.mimeType = o.has("mime") ? o.optString("mime") : null;
      file.startTimeUs = o.optLong("start", -1);
      file.endTimeUs = o.optLong("end", -1);
      file.totalDurationUs = o.optLong("total", -1);
      file.videoWidth = o.optDouble("videoWidth", 0);
      file.videoHeight = o.optDouble("videoHeight", 0);
      file.videoBitrate = o.optLong("bitrate");
      file.videoFrameRate = o.optInt("fps");
    }
    if (o.has("hd")) {
      file.xgramHd = o.optBoolean("hd");
    }
    if (o.has("svg")) {
      file.xgramSvg = o.optString("svg");
    }
    if (o.has("ttl")) {
      final int ttl = o.optInt("ttl");
      file.setSelfDestructType(ttl > 0 ? new TdApi.MessageSelfDestructTypeTimer(ttl) : new TdApi.MessageSelfDestructTypeImmediately());
    }
    if (o.has("crop")) {
      file.setCropState(org.thunderdog.challegram.mediaview.crop.CropStateParser.parse(o.optString("crop")));
    }
    if (o.has("filters")) {
      final org.thunderdog.challegram.mediaview.data.FiltersState filters = org.thunderdog.challegram.mediaview.data.FiltersState.xgramParse(o.optString("filters"));
      filters.setSessionId(o.optBoolean("filtersPrivate"), o.optLong("filtersId"));
      if (new File(ImageFilteredFile.getPath(filters)).exists()) { // the picture they made; Android may have cleared it
        file.setFiltersState(filters);
      }
    }
    if (o.has("paint")) {
      org.thunderdog.challegram.mediaview.paint.PaintState paint = org.thunderdog.challegram.mediaview.paint.PaintState.parse(o.optString("paint"));
      if (o.has("cutout")) { // its background is gone on purpose: without the cut-out the picture doesn't come back either
        com.fahadali.xgram.editor.XgramCutout cutout = null;
        try {
          cutout = com.fahadali.xgram.editor.XgramCutout.restore(java.nio.file.Files.readAllBytes(com.fahadali.xgram.chats.XgramPictureDrafts.ownFile(o.optLong("cutout"), "cut").toPath()));
        } catch (Throwable t) {
          org.thunderdog.challegram.Log.w("Couldn't read the cut-out", t);
        }
        if (cutout == null) {
          return null;
        }
        paint = paint != null ? new org.thunderdog.challegram.mediaview.paint.PaintState(paint) : new org.thunderdog.challegram.mediaview.paint.PaintState();
        paint.xgramSetCutout(cutout);
      }
      if (paint != null) {
        file.setPaintState(paint);
        file.xgramSavedPaint = o.optString("paint");
        file.xgramSavedCutout = o.optLong("cutout");
      }
    }
    return file;
  }

  private List<File> copies;

  public void trackCopy (File copy) {
    if (copies == null)
      copies = new ArrayList<>();
    copies.add(copy);
  }

  public List<File> copies () {
    return copies;
  }
}
