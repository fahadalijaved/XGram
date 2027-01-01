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

import java.util.Collections;
import com.fahadali.xgram.appearance.XgramAvatarShapes;
import com.fahadali.xgram.XgramSettingDeps;
import androidx.recyclerview.widget.RecyclerView;
import android.view.ViewGroup;
import android.view.VelocityTracker;
import android.view.MotionEvent;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.layout.XgramListTitle;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.ChatFolderStyle;
import tgx.td.ChatPosition;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * The picture on top of Chat folders (Expressive design): the user's own folder tabs as the page's settings make them, with
 * two chats under them, and the tab the chat list starts with as the open one. Drawn over the list, not a Compose part, as
 * the page's list is Telegram X's: its folders are dragged. {@link #row} keeps its place in the list, and like the other
 * pages' pictures it stays at the top when the list goes on. {@link #refresh} after a change.
 */
public final class XgramFoldersPreview extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener {
  private static final float HEIGHT = 164f, TOP = 4f, SIDE = 16f, RADIUS = 28f, TAB_HEIGHT = 36f;
  /** The user's own name above the tabs (Chat list > Title of the chat list), which are in a row under it then. */
  private static final float NAME_HEIGHT = 34f;
  /** The room a window needs for the picture to stay (compose.ui.PINNED_ROOM). */
  private static final float PINNED_ROOM = 450f;

  /** A folder tab as the chat list shows it; {@code name} is empty with only the icon. */
  public static final class Tab {
    public final @DrawableRes int icon;
    public final @Nullable String emoji;
    public final String name;
    public final boolean showsIcon, isOpen;

    Tab (@DrawableRes int icon, @Nullable String emoji, String name, boolean showsIcon, boolean isOpen) {
      this.icon = icon;
      this.emoji = emoji;
      this.name = name;
      this.showsIcon = showsIcon;
      this.isOpen = isOpen;
    }
  }

  private final Tdlib tdlib;
  private final RecyclerView list;
  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final RectF rect = new RectF(), avatar = new RectF();
  private final Path clip = new Path(), shape = new Path();
  private @Nullable View row;
  private @Nullable List<Tab> tabs;
  /** The row's sides, kept for when it is scrolled away. */
  private int left, right;

  /** Before anything else that listens to the list's touches: a hold on the picture is not one on the folder under it. */
  public XgramFoldersPreview (RecyclerView list, Tdlib tdlib) {
    this.tdlib = tdlib;
    this.list = list;
    stroke.setStyle(Paint.Style.STROKE);
    stroke.setStrokeWidth(Screen.dp(1f));
    list.addItemDecoration(this);
    list.addOnItemTouchListener(this);
  }

  /** The picture's place in the list. */
  public View row (Context context) {
    row = new View(context);
    row.setContentDescription(Lang.getString(R.string.XgramFoldersPreview));
    row.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height()));
    return row;
  }

  private int height () {
    return Screen.dp(pictureHeight() + TOP * 2f);
  }

  private float pictureHeight () {
    return hasName() ? HEIGHT + NAME_HEIGHT : HEIGHT;
  }

  /** The name has the bar to itself, and the tabs are under it: not with the tabs at the bottom. */
  private boolean hasName () {
    return XgramSettingDeps.tabsUnderName(tdlib);
  }

  /** The settings are saved in the same tap: read and drawn again right after it. */
  public void refresh () {
    list.postDelayed(() -> {
      tabs = null;
      if (row != null && row.getLayoutParams() != null && row.getLayoutParams().height != height()) { // the tabs moved to the top or the bottom
        row.getLayoutParams().height = height();
        row.requestLayout();
      }
      list.invalidate();
    }, 50);
  }

  /** What the picture takes from the list's top when it stays there; 0 in a low window, where it goes with the list. */
  public int pinnedHeight () {
    return list.getRootView().getHeight() >= Screen.dp(pictureHeight() + PINNED_ROOM) ? height() : 0;
  }

  private boolean isAttached () {
    return row != null && row.getParent() == list;
  }

  /** Where the picture is, from the list's top; its height above it when it isn't in view. */
  private float top () {
    final float top = isAttached() ? row.getTop() + row.getTranslationY() : -height();
    return pinnedHeight() != 0 ? Math.max(0f, top) : top;
  }

  @Override
  public void onDrawOver (@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
    if (isAttached()) {
      left = row.getLeft();
      right = row.getRight();
    }
    final float top = top();
    if (row == null || right <= left || top <= -height()) {
      return;
    }
    if (!isAttached() || row.getTop() < 0) {
      // The rows go on behind it, as under the header
      fill.setColor(Theme.backgroundColor());
      c.drawRect(0f, top, parent.getWidth(), top + height(), fill);
    }
    final int save = c.save();
    c.translate(0f, top);
    draw(c);
    c.restoreToCount(save);
  }

  // A finger on the picture scrolls the page, and a tap on it is not for the row that is under it

  private float lastY;
  private @Nullable VelocityTracker velocity;

  @Override
  public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    if (e.getActionMasked() != MotionEvent.ACTION_DOWN || pinnedHeight() == 0 || (isAttached() && row.getTop() >= 0) || e.getY() >= height()) {
      return false;
    }
    lastY = e.getY();
    rv.stopScroll();
    if (velocity != null) {
      velocity.recycle();
    }
    velocity = VelocityTracker.obtain();
    velocity.addMovement(e);
    return true;
  }

  @Override
  public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
    if (velocity == null) {
      return;
    }
    velocity.addMovement(e);
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_MOVE:
        rv.scrollBy(0, Math.round(lastY - e.getY()));
        lastY = e.getY();
        break;
      case MotionEvent.ACTION_UP:
        velocity.computeCurrentVelocity(1000, rv.getMaxFlingVelocity());
        rv.fling(0, -(int) velocity.getYVelocity());
        // fall through
      case MotionEvent.ACTION_CANCEL:
        velocity.recycle();
        velocity = null;
        break;
    }
  }

  @Override
  public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }

  private static @ColorInt int color (int role) {
    return XgramExpressive.colorFor(role, Theme.isDark());
  }

  /**
   * The tabs as MainController.updatePagerSections has them: All chats and the archive at their places among the folders,
   * All chats as an icon when it is the first one (Show All chats label). Fewer than two: the title Chats, no tabs.
   */
  public static List<Tab> tabs (Tdlib tdlib) {
    final XgramSettings settings = XgramSettings.instance();
    final int account = tdlib.accountId(), style = tdlib.settings().chatFolderStyle();
    if (settings.hideFolders(account)) {
      return Collections.emptyList();
    }
    final TdApi.ChatFolderInfo[] folders = tdlib.chatFolders();
    final List<Integer> ids = new ArrayList<>();
    final List<TdApi.ChatFolderInfo> infos = new ArrayList<>();
    final boolean hasMain = !XgramSettingDeps.allChatsHidden(tdlib) && tdlib.settings().isChatListEnabled(ChatPosition.CHAT_LIST_MAIN);
    final boolean hasArchive = tdlib.settings().isChatListEnabled(ChatPosition.CHAT_LIST_ARCHIVE);
    final int mainAt = Math.max(0, Math.min(tdlib.mainChatListPosition(), folders.length));
    final int archiveAt = Math.max(0, Math.min(tdlib.settings().archiveChatListPosition(), folders.length + 1)); // counts All chats
    int folder = 0;
    for (int slot = 0; slot < folders.length + 2; slot++) {
      if (slot == archiveAt) {
        if (hasArchive) {
          ids.add(XgramSettings.START_FOLDER_ARCHIVE);
          infos.add(null);
        }
      } else if (slot == (mainAt < archiveAt ? mainAt : mainAt + 1)) {
        if (hasMain) {
          ids.add(XgramSettings.START_FOLDER_ALL);
          infos.add(null);
        }
      } else if (folder < folders.length) {
        final TdApi.ChatFolderInfo info = folders[folder++];
        if (tdlib.settings().isChatFolderEnabled(info.id)) {
          ids.add(info.id);
          infos.add(info);
        }
      }
    }
    if (ids.size() < 2) {
      return Collections.emptyList();
    }
    final List<Tab> tabs = new ArrayList<>(ids.size());
    final int open = Math.max(0, ids.indexOf(settings.startFolder(account))); // First tab, and Last opened, are the first here
    for (int i = 0; i < ids.size(); i++) {
      final TdApi.ChatFolderInfo info = infos.get(i);
      final boolean isMain = ids.get(i) == XgramSettings.START_FOLDER_ALL, isOpen = i == open;
      final XgramFolderIcons.Icon icon = info != null ? XgramFolderIcons.resolve(tdlib, info) : null;
      final boolean iconOnly = style == ChatFolderStyle.ICON_ONLY || (style == ChatFolderStyle.ICON_WITH_LABEL_ON_ACTIVE_FOLDER && !isOpen) || (isMain && i == 0 && !settings.allChatsLabel());
      final CharSequence name = icon == null ? Lang.getString(isMain ? R.string.XgramFolderTabAll : R.string.CategoryArchive) : style == ChatFolderStyle.LABEL_ONLY ? TD.toCharSequence(info.name) : icon.label;
      tabs.add(new Tab(
        icon != null ? icon.iconRes : isMain ? R.drawable.baseline_forum_24 : R.drawable.baseline_archive_24, icon != null ? icon.emoji : null,
        iconOnly ? "" : name.toString(), iconOnly || style != ChatFolderStyle.LABEL_ONLY, isOpen
      ));
    }
    return tabs;
  }

  private void icon (@NonNull Canvas c, @DrawableRes int res, float cx, float cy, float size, @ColorInt int color) {
    final @Nullable Drawable drawable = Drawables.get(list.getResources(), res);
    if (drawable == null) {
      return;
    }
    final int save = c.save();
    final float scale = size / drawable.getMinimumWidth();
    c.translate(cx - size / 2f, cy - size / 2f);
    c.scale(scale, scale);
    Drawables.draw(c, drawable, 0, 0, Paints.getPorterDuffPaint(color));
    c.restoreToCount(save);
  }

  private void text (@NonNull Canvas c, String s, float x, float cy, float room, float sp, boolean medium, @ColorInt int color) {
    text.setTypeface(medium ? Fonts.getRobotoMedium() : Fonts.getRobotoRegular());
    text.setTextSize(Screen.dp(sp));
    text.setColor(color);
    c.drawText(TextUtils.ellipsize(s, text, room, TextUtils.TruncateAt.END).toString(), x, cy - (text.ascent() + text.descent()) / 2f, text);
  }

  private float nameWidth (Tab tab) {
    text.setTypeface(Fonts.getRobotoMedium());
    text.setTextSize(Screen.dp(14f));
    return tab.name.isEmpty() ? 0f : Math.min(text.measureText(tab.name), Screen.dp(120f));
  }

  private float width (Tab tab) {
    final boolean showsName = !tab.name.isEmpty();
    return Screen.dp(showsName ? 14f : 11f) * 2f + (tab.showsIcon ? Screen.dp(20f) : 0f) + (tab.showsIcon && showsName ? Screen.dp(7f) : 0f) + nameWidth(tab);
  }

  private void draw (Canvas c) {
    final float left = this.left + Screen.dp(SIDE), right = this.right - Screen.dp(SIDE), radius = Screen.dp(RADIUS);
    rect.set(left, Screen.dp(TOP), right, Screen.dp(TOP + pictureHeight()));
    fill.setColor(color(XgramExpressive.SURFACE));
    c.drawRoundRect(rect, radius, radius, fill);
    stroke.setColor(color(XgramExpressive.OUTLINE_VARIANT));
    c.drawRoundRect(rect, radius, radius, stroke);
    final int save = c.save();
    clip.reset();
    clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
    c.clipPath(clip);

    final float barTop = rect.top + Screen.dp(12f);
    if (tabs == null) {
      tabs = tabs(tdlib);
    }
    final boolean hasName = hasName() && !tabs.isEmpty();
    final float top = hasName() ? barTop + Screen.dp(NAME_HEIGHT) : barTop, cy = (tabs.isEmpty() ? (barTop + top) / 2f : top) + Screen.dp(TAB_HEIGHT) / 2f;
    if (hasName) {
      text(c, XgramListTitle.get(tdlib).toString(), left + Screen.dp(18f), barTop + Screen.dp(TAB_HEIGHT - 8f) / 2f, right - left - Screen.dp(36f), 20f, false, color(XgramExpressive.ON_SURFACE));
    }
    if (tabs.isEmpty()) {
      text(c, XgramListTitle.get(tdlib).toString(), left + Screen.dp(18f), cy, right - left, 20f, false, color(XgramExpressive.ON_SURFACE));
    } else {
      float x = left + Screen.dp(12f);
      if (hasName && XgramSettings.instance().folderTabsCentered()) { // Tabs under the name; more than fit start at the side
        float all = -Screen.dp(4f);
        for (Tab tab : tabs) {
          all += width(tab) + Screen.dp(4f);
        }
        x = Math.max(x, (left + right - all) / 2f);
      }
      for (Tab tab : tabs) {
        final boolean showsName = !tab.name.isEmpty();
        final float pad = Screen.dp(showsName ? 14f : 11f), size = Screen.dp(20f), gap = tab.showsIcon && showsName ? Screen.dp(7f) : 0f;
        final float nameWidth = nameWidth(tab), width = width(tab);
        final boolean isButton = XgramSettings.instance().folderTabButtons();
        final int content = color(!tab.isOpen ? XgramExpressive.ON_SURFACE_VARIANT : isButton ? XgramExpressive.ON_PRIMARY : XgramExpressive.ON_SECONDARY_CONTAINER);
        if (isButton) {
          // A group of buttons: round at its ends, the open one a pill
          final float round = Screen.dp(TAB_HEIGHT) / 2f, small = Screen.dp(8f);
          final float start = tab.isOpen || tab == tabs.get(0) ? round : small, end = tab.isOpen || tab == tabs.get(tabs.size() - 1) ? round : small;
          rect.set(x, top, x + width, top + Screen.dp(TAB_HEIGHT));
          shape.reset();
          shape.addRoundRect(rect, new float[] {start, start, end, end, end, end, start, start}, Path.Direction.CW);
          fill.setColor(color(tab.isOpen ? XgramExpressive.PRIMARY : XgramExpressive.SURFACE_CONTAINER_HIGHEST));
          c.drawPath(shape, fill);
        } else if (tab.isOpen) {
          fill.setColor(color(XgramExpressive.SECONDARY_CONTAINER));
          c.drawRoundRect(x, top, x + width, top + Screen.dp(TAB_HEIGHT), Screen.dp(TAB_HEIGHT) / 2f, Screen.dp(TAB_HEIGHT) / 2f, fill);
        }
        float at = x + pad;
        if (tab.showsIcon) {
          if (tab.emoji != null) {
            text.setTextSize(Screen.dp(17f));
            text(c, tab.emoji, at + (size - text.measureText(tab.emoji)) / 2f, cy, size * 2f, 17f, false, content);
          } else {
            icon(c, tab.icon, at + size / 2f, cy, size, content);
          }
          at += size + gap;
        }
        if (showsName) {
          text(c, tab.name, at, cy, nameWidth + 1f, 14f, true, content);
        }
        x += width + Screen.dp(4f);
      }
    }

    final String[][] chats = {{Lang.getString(R.string.XgramTextIconsName1), Lang.getString(R.string.XgramPreviewAsk)}, {Lang.getString(R.string.XgramTextIconsName2), Lang.getString(R.string.XgramTextIconsText2)}};
    for (int i = 0; i < chats.length; i++) {
      final float y = top + Screen.dp(TAB_HEIGHT + 10f + 25f + 50f * i), r = Screen.dp(19f), cx = left + Screen.dp(16f) + r;
      fill.setColor(color(i == 0 ? XgramExpressive.PRIMARY_CONTAINER : XgramExpressive.TERTIARY_CONTAINER));
      final int corners = XgramSettings.instance().avatarCorners();
      avatar.set(cx - r, y - r, cx + r, y + r);
      if (XgramAvatarShapes.isShape(corners)) {
        XgramAvatarShapes.drawSample(c, XgramAvatarShapes.indexOf(corners, i + 1), avatar, shape, fill);
      } else {
        final float round = r * (corners < 0 ? 1f : corners / 100f);
        c.drawRoundRect(avatar, round, round, fill);
      }
      final String letter = chats[i][0].substring(0, 1);
      text.setTypeface(Fonts.getRobotoMedium());
      text.setTextSize(Screen.dp(16f));
      text(c, letter, cx - text.measureText(letter) / 2f, y, r * 2f, 16f, true, color(i == 0 ? XgramExpressive.ON_PRIMARY_CONTAINER : XgramExpressive.ON_TERTIARY_CONTAINER));
      final float textX = cx + r + Screen.dp(12f), room = right - textX - Screen.dp(16f);
      text(c, chats[i][0], textX, y - Screen.dp(10f), room, 14f, true, color(XgramExpressive.ON_SURFACE));
      text(c, chats[i][1], textX, y + Screen.dp(9f), room, 14f, false, color(XgramExpressive.ON_SURFACE_VARIANT));
    }
    c.restoreToCount(save);
  }
}
