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
 * File created on 25/12/2016
 */
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.GridSpacingItemDecoration;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.mediaview.MediaCellView;
import org.thunderdog.challegram.mediaview.MediaViewController;
import org.thunderdog.challegram.mediaview.MediaViewThumbLocation;
import org.thunderdog.challegram.mediaview.data.MediaItem;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibSender;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.MediaRecyclerView;
import org.thunderdog.challegram.v.RtlGridLayoutManager;
import org.thunderdog.challegram.widget.ForceTouchView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.android.util.ClickHelper;
import me.vkryl.core.collection.IntList;
import tgx.td.Td;
import tgx.td.data.MessageWithProperties;

public class SharedMediaController extends SharedBaseController<MediaItem> implements ClickHelper.Delegate, ForceTouchView.ActionListener {
  public SharedMediaController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  private GridSpacingItemDecoration decoration;
  private int spanCount;

  public SharedMediaController setFilter (TdApi.SearchMessagesFilter filter) {
    this.filter = filter;
    return this;
  }

  @Override
  public CharSequence getName () {
    switch (provideSearchFilter().getConstructor()) {
      case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR:
        return Lang.getString(R.string.TabMedia);
      case TdApi.SearchMessagesFilterVideo.CONSTRUCTOR:
        return Lang.getString(R.string.TabVideo);
      case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
        return Lang.getString(R.string.TabPhoto);
      case TdApi.SearchMessagesFilterAnimation.CONSTRUCTOR:
        return Lang.getString(R.string.TabGifs);
      case TdApi.SearchMessagesFilterVideoNote.CONSTRUCTOR:
        return Lang.getString(Settings.instance().needSeparateMediaTab() ? R.string.TabVideoMessagesLong : R.string.TabVideoMessages);
    }
    return "";
  }

  @DrawableRes
  @Override
  public int getIcon () {
    switch (provideSearchFilter().getConstructor()) {
      case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR:
        return R.drawable.baseline_image_24;
      case TdApi.SearchMessagesFilterVideo.CONSTRUCTOR:
        return R.drawable.baseline_videocam_24;
      case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
        return R.drawable.baseline_camera_alt_24;
      case TdApi.SearchMessagesFilterAnimation.CONSTRUCTOR:
        return R.drawable.deproko_baseline_gif_24;
      case TdApi.SearchMessagesFilterVideoNote.CONSTRUCTOR:
        return R.drawable.deproko_baseline_msg_video_24;
    }
    return 0;
  }

  @Override
  protected boolean supportsMessageContent () {
    return true;
  }

  @Override
  protected boolean needSelectableAnimation () {
    return true;
  }

  @Override
  protected int getLoadColumnCount () {
    return spanCount;
  }

  @Override
  protected void onCreateView (final Context context, final MediaRecyclerView recyclerView, final SettingsAdapter adapter) {
    recyclerView.setMeasureCallback((recyclerView1, width, height) -> {
      final int newSpanCount = xgramColumns(calculateSpanCount(width, height));
      if (spanCount != newSpanCount) {
        xgramSetSpanCount(newSpanCount);
        recyclerView1.post(() -> { // XGram: also resized with two fingers on another tab
          if (!isDestroyed()) {
            onItemsHeightProbablyChanged();
          }
        });
      }
    });
    /*recyclerView.setDrawCallback(new MediaRecyclerView.DrawCallback() {
      @Override
      public void onDraw (Canvas c) {
        int height = calculateItemsHeight();
        c.drawRect(0, 0, recyclerView.getMeasuredWidth(), height, Paints.fillingPaint(0xaaff00ff));
      }
    });*/
    adapter.setClickHelperDelegate(this);
    addThemeInvalidateListener(recyclerView);

    GridLayoutManager.SpanSizeLookup lookup = new GridLayoutManager.SpanSizeLookup() {
      @Override
      public int getSpanSize (int position) {
        int count = adapter.getItems().size();
        return position >= 0 && position < count && adapter.getItems().get(position).getViewType() == ListItem.TYPE_SMALL_MEDIA ? 1 : spanCount;
      }
    };
    lookup.setSpanIndexCacheEnabled(true);

    spanCount = xgramColumns(calculateSpanCount(Screen.currentWidth(), Screen.currentHeight()));
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram: Material 3 Expressive grid: inset 16dp like the list tiles, 2dp gaps, 4dp tiles, 20dp group corners
      xgramGrid = new com.fahadali.xgram.appearance.XgramW2ProfileGrid(ListItem.TYPE_SMALL_MEDIA, parent != null);
    } else {
      decoration = new GridSpacingItemDecoration(spanCount, xgramSpacing(), false, true, true);
      decoration.setNeedDraw(true, ListItem.TYPE_SMALL_MEDIA);
      decoration.setDrawColorId(ColorId.filling);
      decoration.setSpanSizeLookup(lookup);
    }
    GridLayoutManager manager = new RtlGridLayoutManager(context, spanCount);
    manager.setSpanSizeLookup(lookup);
    recyclerView.addItemDecoration(decoration != null ? decoration : xgramGrid);
    recyclerView.setLayoutManager(manager);
    xgramSetupPinch(recyclerView, adapter, manager);
  }

  private @Nullable com.fahadali.xgram.appearance.XgramW2ProfileGrid xgramGrid;

  // XGram: two fingers resize the tiles (com.fahadali.xgram.layout.XgramGridPinch), the same size on every media tab

  private int xgramDefaultColumns;

  private int xgramColumns (int defaultColumns) {
    this.xgramDefaultColumns = defaultColumns;
    return com.fahadali.xgram.layout.XgramGridPinch.columns(defaultColumns, com.fahadali.xgram.XgramSettings.instance().gridColumns(com.fahadali.xgram.XgramSettings.GRID_MEDIA));
  }

  private void xgramSetSpanCount (int spanCount) {
    this.spanCount = spanCount;
    if (decoration != null) {
      decoration.setSpanCount(spanCount);
    } // the Expressive grid reads the span count from the layout manager
    recyclerView.invalidateItemDecorations();
    ((GridLayoutManager) recyclerView.getLayoutManager()).setSpanCount(spanCount);
  }

  private void xgramSetupPinch (final MediaRecyclerView recyclerView, final SettingsAdapter adapter, final GridLayoutManager manager) {
    new com.fahadali.xgram.layout.XgramGridPinch(recyclerView, new com.fahadali.xgram.layout.XgramGridPinch.Host() {
      @Override
      public int getPinchColumns () {
        return spanCount;
      }

      @Override
      public int getPinchDefaultColumns () {
        return xgramDefaultColumns;
      }

      @Override
      public boolean isPinchTile (int position) {
        final List<ListItem> items = adapter.getItems();
        return position >= 0 && position < items.size() && items.get(position).getViewType() == ListItem.TYPE_SMALL_MEDIA;
      }

      @Override
      public void setPinchColumns (int columns, int anchor, int offset) {
        savePinchColumns(columns); // first: the next measure reads it
        if (parent != null && !parent.xgramIsHeaderDocked()) {
          final int scrollY = calculateScrollY(); // the list goes with the header above it: it stays where it is
          xgramSetSpanCount(columns);
          manager.scrollToPositionWithOffset(0, -scrollY);
        } else {
          xgramSetSpanCount(columns);
          manager.scrollToPositionWithOffset(anchor, offset);
        }
      }

      @Override
      public void savePinchColumns (int columns) {
        com.fahadali.xgram.XgramSettings.instance().setGridColumns(com.fahadali.xgram.XgramSettings.GRID_MEDIA, columns - xgramDefaultColumns);
      }

      @Override
      public boolean onPinchLaidOut () {
        onItemsHeightProbablyChanged(); // in a profile the list starts where its header ends
        return parent != null;
      }

      @Override
      public void onPinchStarted () {
        if (parent != null) {
          parent.xgramOnDragSelectStarted(); // the profile list behind the pages stops taking the gesture
        }
      }

      @Override
      public void onPinchFinished () {
        if (recyclerView.getParent() instanceof android.view.ViewGroup) {
          final android.view.ViewGroup pager = (android.view.ViewGroup) recyclerView.getParent();
          for (int i = 0; i < pager.getChildCount(); i++) {
            final View page = pager.getChildAt(i);
            if (page != recyclerView && page instanceof MediaRecyclerView) {
              page.requestLayout(); // the media tabs next to this one read the new size when they are measured
            }
          }
        }
      }
    });
  }

  @Override
  protected void handleLanguageDirectionChange () {
    super.handleLanguageDirectionChange();
    if (recyclerView != null)
      recyclerView.invalidateItemDecorations();
  }

  @Override
  protected int calculateInitialLoadCount () {
    int minSide = Screen.smallestSide();
    int minWidth = minSide / 3;
    int maxItemCount = Math.max(5, Screen.widestSide() / minWidth);
    int itemWidth = Screen.widestSide() / maxItemCount;
    return Screen.calculateLoadingItems(itemWidth, 18);
  }

  /** XGram: Expressive design uses a 2dp grid (Google Photos), Telegram X 3dp. */
  private static int xgramSpacing () {
    return Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 2f : 3f);
  }

  private static int calculateSpanCount (int width, int height) {
    int minSide = Math.min(width, height);
    int minWidth = minSide / 3;
    if (UI.isPortrait() || minWidth == 0) {
      // XGram: about 150dp a tile on a wide page (an unfolded phone in one pane): the previews are 124dp big, and three
      // tiles of 250dp showed them soft
      return Math.max(3, width / Screen.dp(150f));
    } else if (width > height) {
      return Math.max(5, width / minWidth);
    } else {
      return width / minWidth;
    }
  }

  /**
   * XGram: rows of the Expressive grid are a tile tall, plus the 2dp gap above every row but a group's first. The
   * result is the top of the item's own view (its gap is a decoration above it), as the scroll math compares it with
   * the view's top.
   */
  private int xgramCalculateScrollY (int position) {
    final List<ListItem> items = adapter.getItems();
    final int itemCount = items.size();
    final int width = recyclerView.getMeasuredWidth();
    int scrollY = 0;
    int runStart = -1;
    for (int i = 0; i < position && i < itemCount; i++) {
      final int viewType = items.get(i).getViewType();
      if (viewType == ListItem.TYPE_SMALL_MEDIA) {
        final boolean firstRow = i == 0 || items.get(i - 1).getViewType() != ListItem.TYPE_SMALL_MEDIA;
        if (firstRow) {
          runStart = i;
        }
        int remainCount = spanCount - 1;
        while (remainCount > 0 && i + 1 < position && i + 1 < itemCount && items.get(i + 1).getViewType() == ListItem.TYPE_SMALL_MEDIA) {
          i++;
          remainCount--;
        }
        scrollY += com.fahadali.xgram.appearance.XgramW2ProfileGrid.rowHeight(width, spanCount, firstRow);
      } else {
        runStart = -1;
        if (viewType == ListItem.TYPE_SMART_EMPTY || viewType == ListItem.TYPE_SMART_PROGRESS) {
          scrollY += measureBaseItemHeight(viewType);
        } else {
          scrollY += SettingHolder.measureHeightForType(viewType);
        }
      }
    }
    if (runStart >= 0 && spanCount > 0 && position < itemCount && items.get(position).getViewType() == ListItem.TYPE_SMALL_MEDIA) {
      final int indexInRun = position - runStart;
      if (indexInRun >= spanCount && indexInRun % spanCount == 0) {
        scrollY += org.thunderdog.challegram.tool.Screen.dp(com.fahadali.xgram.appearance.XgramW2ProfileGrid.GAP); // the gap above this row
      }
    }
    return scrollY;
  }

  @Override
  protected int calculateScrollY (int position) {
    if (position == 0 || recyclerView == null) {
      return 0;
    }
    if (xgramGrid != null) {
      return xgramCalculateScrollY(position);
    }

    int scrollY = 0;

    List<ListItem> items = adapter.getItems();
    final int itemCount = items.size();

    for (int i = 0; i < position && i < itemCount; i++) {
      ListItem item = items.get(i);
      switch (item.getViewType()) {
        case ListItem.TYPE_SMALL_MEDIA: {
          int width = recyclerView.getMeasuredWidth();
          int maxItemWidth = width / spanCount;
          int spacing = xgramSpacing();

          int remainCount = spanCount - 1;
          while (remainCount > 0 && i < position && i < itemCount) {
            item = items.get(i + 1);
            if (item.getViewType() != ListItem.TYPE_SMALL_MEDIA) {
              break;
            }
            i++;
            remainCount--;
          }

          scrollY += maxItemWidth;
          if (item.getViewType() == ListItem.TYPE_SMALL_MEDIA) { // bottom line
            scrollY -= spacing;
          }

          break;
        }
        case ListItem.TYPE_SHADOW_BOTTOM: {
          scrollY += xgramSpacing() + SettingHolder.measureHeightForType(ListItem.TYPE_SHADOW_BOTTOM);
          break;
        }
        case ListItem.TYPE_SMART_EMPTY:
        case ListItem.TYPE_SMART_PROGRESS: {
          scrollY += measureBaseItemHeight(item.getViewType());
          break;
        }
        default: {
          scrollY += SettingHolder.measureHeightForType(item.getViewType());
          break;
        }
      }
    }

    return scrollY;
  }

  @Override
  protected boolean supportsMessageClearing (MessageWithProperties message) {
    return message.message.content.getConstructor() == TdApi.MessageVideo.CONSTRUCTOR;
  }

  // Data

  private TdApi.SearchMessagesFilter filter;

  @Override
  protected TdApi.SearchMessagesFilter provideSearchFilter () {
    if (filter == null)
      filter = new TdApi.SearchMessagesFilterPhotoAndVideo();
    return filter;
  }

  @Override
  protected MediaItem parseObject (TdApi.Object object) {
    TdApi.Message message = (TdApi.Message) object;
    if (Td.isSecret(message.content)) {
      return null;
    }
    MediaItem item = MediaItem.valueOf(context(), tdlib, message);
    if (item != null) {
      if (item.isVideo() && Config.VIDEO_CLOUD_PLAYBACK_AVAILABLE && (filter.getConstructor() == TdApi.SearchMessagesFilterVideo.CONSTRUCTOR || filter.getConstructor() == TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR)) {
        item.getFileProgress().setHideDownloadedIcon(true);
        item.getFileProgress().setVideoStreaming(true);
      }

      item.setScaleType(ImageFile.CENTER_CROP);
      item.setSize(Screen.dp(124f, 3f));
      item.setNeedSquare(true);
    }
    return item;
  }

  @Override
  protected int provideViewType () {
    return ListItem.TYPE_SMALL_MEDIA;
  }

  private int cachedTotalCount = -1;
  private int cachedPhotosCount, cachedVideosCount;

  @Override
  protected CharSequence buildTotalCount (ArrayList<MediaItem> data) {
    switch (provideSearchFilter().getConstructor()) {
      case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR: {
        int photosCount, videosCount;
        if (cachedTotalCount != data.size()) {
          photosCount = 0;
          videosCount = 0;
          for (MediaItem item : data) {
            if (item.isVideo()) {
              videosCount++;
            } else {
              photosCount++;
            }
          }
          cachedPhotosCount = photosCount;
          cachedVideosCount = videosCount;
          cachedTotalCount = data.size();
        } else {
          photosCount = cachedPhotosCount;
          videosCount = cachedVideosCount;
        }
        return Lang.pluralPhotosAndVideos(photosCount, videosCount);
      }
      case TdApi.SearchMessagesFilterAnimation.CONSTRUCTOR:
        return Lang.pluralBold(R.string.xGIFs, data.size());
      case TdApi.SearchMessagesFilterVideoNote.CONSTRUCTOR:
        return Lang.pluralBold(R.string.xVideoMessages, data.size());
      case TdApi.SearchMessagesFilterVideo.CONSTRUCTOR:
        return Lang.pluralBold(R.string.xVideos, data.size());
      case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
        return Lang.pluralBold(R.string.xPhotos, data.size());
    }
    throw new IllegalStateException("unsupported filter " + provideSearchFilter());
  }

  // Listeners

  @Override
  protected boolean probablyHasEmoji () {
    return false;
  }

  @Override
  protected boolean needsDefaultOnClick () {
    return false;
  }

  @Override
  protected boolean needsDefaultLongPress () {
    return false;
  }

  // Media viewer

  @Override
  protected MediaItem toMediaItem (int index, MediaItem item, @Nullable TdApi.SearchMessagesFilter filter) {
    return MediaItem.copyOf(item);
  }

  // Base touch events

  @Override
  public void onClick (View v) {
    throw new RuntimeException("Stub!");
  }

  @Override
  public boolean needClickAt (View view, float x, float y) {
    return true;
  }

  @Override
  public void onClickAt (View v, float x, float y) {
    ListItem item = (ListItem) v.getTag();
    if (item != null && item.getViewType() == ListItem.TYPE_SMALL_MEDIA) {
      if (adapter.isInSelectMode()) {
        toggleSelected(item);
        return;
      }

      MediaItem mediaItem = (MediaItem) item.getData();
      if (mediaItem.isVideo()) {
        if (mediaItem.isLoaded()) {
          MediaViewController.openFromMedia(this, mediaItem, null, false);
        } else {
          if (!mediaItem.performClick(v, x, y)) {
            MediaViewController.openFromMedia(this, mediaItem, null, false);
          }
        }
      } else if (mediaItem.getType() == MediaItem.TYPE_VIDEO_MESSAGE) {
        if (mediaItem.isLoaded()) {
          tdlib.context().player().playPauseMessage(tdlib, mediaItem.getMessage(), null);
        } else {
          mediaItem.performClick(v);
        }
      } else {
        MediaViewController.openFromMedia(this, mediaItem, filter, false);
      }
    }
  }

  @Override
  public boolean ignoreHapticFeedbackSettings (float x, float y) {
    return Config.FORCE_TOUCH_ENABLED && !adapter.isInSelectMode();
  }

  @Override
  public boolean forceEnableVibration () {
    return Settings.instance().useCustomVibrations();
  }

  @Override
  public boolean needLongPress (float x, float y) {
    return true;
  }

  @Override
  public long getLongPressDuration () {
    return adapter.isInSelectMode() ? ViewConfiguration.getLongPressTimeout() : 250l;
  }

  @Override
  public boolean onLongPressRequestedAt (View v, float x, float y) {
    if (!Config.FORCE_TOUCH_ENABLED || adapter.isInSelectMode()) {
      return super.onLongClick(v);
    }

    ListItem item = (ListItem) v.getTag();
    if (item != null && item.getViewType() == ListItem.TYPE_SMALL_MEDIA) {
      MediaItem mediaItem = (MediaItem) item.getData();
      TdApi.Message message = mediaItem.getMessage();
      if (message == null || Td.isVideoNote(message.content)) {
        return super.onLongClick(v);
      }

      MediaCellView cellView = new MediaCellView(context());
      ForceTouchView.ForceTouchContext context = new ForceTouchView.ForceTouchContext(tdlib, v, cellView, null);

      cellView.setBoundForceTouchContext(context);

      MediaItem mediaItemCopy = MediaItem.copyOf(mediaItem, false);
      if (!mediaItemCopy.isLoaded()) {
        mediaItemCopy.download(true);
      }

      cellView.setMedia(mediaItemCopy);
      // cellView.autoplayIfNeeded();

      IntList ids = new IntList(3);
      IntList icons = new IntList(3);
      StringList strings = new StringList(3);

      TdApi.MessageProperties properties = tdlib.getMessagePropertiesSync(message);

      if (properties.canBeDeletedOnlyForSelf || properties.canBeDeletedForAllUsers) {
        ids.append(R.id.btn_messageDelete);
        icons.append(R.drawable.baseline_delete_24);
        strings.append(R.string.Delete);
      }

      if (alternateParent == null || !alternateParent.inSearchMode()) {
        ids.append(R.id.btn_messageSelect);
        icons.append(R.drawable.baseline_playlist_add_check_24);
        strings.append(R.string.Select);
      }

      if (properties.canBeForwarded) {
        ids.append(R.id.btn_messageShare);
        icons.append(R.drawable.baseline_forward_24);
        strings.append(R.string.Share);
      }

      ids.append(R.id.btn_showInChat);
      icons.append(R.drawable.baseline_visibility_24);
      strings.append(R.string.ShowInChat);

      context.setButtons(this, item, ids.get(), icons.get(), strings.get());

      if (tdlib.isMultiChat(chatId)) {
        TdlibSender sender = new TdlibSender(tdlib, message.chatId, message.senderId);
        String title = sender.isSelf() ? Lang.getString(R.string.FromYou) : sender.getName();
        context.setHeader(title, Lang.getRelativeTimestamp(mediaItemCopy.getSourceDate(), TimeUnit.SECONDS));
        context.setHeaderAvatar(sender.toSender(), null);
      }
      if (parent != null) {
        context.setAllowFullscreen(!parent.inSearchMode());
      } else if (alternateParent != null) {
        context.setAllowFullscreen(!alternateParent.inSearchMode());
      }

      if (this.context.openForceTouch(context)) {
        getRecyclerView().requestDisallowInterceptTouchEvent(true);
        return true;
      } else {
        cellView.performDestroy();
      }
    }

    return false;
  }

  @Override
  public void onLongPressFinish (View view, float x, float y) {
    if (xgramDragSelect == null || !xgramDragSelect.isActive()) {
      // XGram: not when a drag-select took over the gesture (its cancel ends this long press): the release would let
      // the pager and the profile take the drag back
      getRecyclerView().requestDisallowInterceptTouchEvent(false);
    }
    context().closeForceTouch();
  }

  @Override
  protected boolean xgramSupportsDragSelect () {
    return true; // XGram: long press a tile (in select mode, or a round video) and drag to select a range
  }

  @Override
  public void onLongPressMove (View view, MotionEvent e, float x, float y, float startX, float startY) {
    context().processForceTouchMoveEvent(x, y, startX, startY);
  }

  @Override
  public void onForceTouchAction (ForceTouchView.ForceTouchContext context, int actionId, Object arg) {
    if (actionId == R.id.btn_messageDelete) {
      tdlib.ui().showDeleteOptions(this, ((MediaItem) ((ListItem) arg).getData()).getMessage());
    } else if (actionId == R.id.btn_messageSelect) {
      toggleSelected((ListItem) arg);
    } else if (actionId == R.id.btn_messageShare) {
      ShareController c = new ShareController(this.context, tdlib);
      c.setArguments(new ShareController.Args(((MediaItem) ((ListItem) arg).getData()).getMessage()).setAllowCopyLink(true));
      c.show();
    } else if (actionId == R.id.btn_showInChat) {
      TdApi.Message message = ((MediaItem) ((ListItem) arg).getData()).getMessage();
      tdlib.ui().openChat(this, message.chatId, new TdlibUi.ChatOpenParameters().highlightMessage(message).passcodeUnlocked());
    }
  }

  @Override
  public void onAfterForceTouchAction (ForceTouchView.ForceTouchContext context, int actionId, Object arg) { }

  @Override
  protected boolean setThumbLocation (MediaViewThumbLocation location, View view, MediaItem mediaItem) {
    return true;
  }
}
