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
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.appearance.XgramAvatarShapes;
import com.fahadali.xgram.stories.XgramStoriesRow;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.MessagePreviewView;
import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.VoiceVideoButtonView;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.data.TGChat;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.data.TGMessageService;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.navigation.ComplexHeaderView;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.widget.AvatarView;
import org.thunderdog.challegram.widget.CollapseListView;
import org.thunderdog.challegram.widget.SendButton;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the names, the photos and the messages are on the screen, for {@link XgramScreenshot}. Each row and message is
 * drawn once more, into nothing: the photos ({@link AvatarReceiver}) and texts ({@link Text}) it draws tell their place,
 * so rows that come later are covered too. What floats over the lists (the cards at the top of a chat, the message box,
 * buttons, the bar at the bottom) is cut out of what lies under it. Main thread only.
 */
public final class XgramShotRegions {
  public static final int NAMES = 0, PHOTOS = 1, MESSAGES = 2;

  static final class Region {
    final int kind;
    final RectF rect;
    final float radius;
    final int photoShape; // of XgramAvatarShapes, -1: round corners
    final Path shape = new Path(); // what is seen of it
    @Nullable float[] corners; // a bubble's, each with its own radius
    boolean isOn;
    float shown; // 0: as it is, 1: blurred

    Region (int kind, RectF rect, float radius) {
      this(kind, rect, radius, -1);
    }

    Region (int kind, RectF rect, float radius, int photoShape) {
      this.kind = kind;
      this.rect = rect;
      this.radius = radius;
      this.photoShape = photoShape;
    }

    void offset (float x, float y) {
      rect.offset(x, y);
      shape.offset(x, y);
    }
  }

  private static @Nullable XgramShotRegions current;

  private final List<Region> regions = new ArrayList<>();
  private final List<Rect> bars = new ArrayList<>(); // the app bars, which lie over the lists
  private final List<Path> covers = new ArrayList<>(); // what floats over what is found from now on
  private @Nullable RectF messageBar; // the message box and its panels, until it is known whether the box floats
  private final Outline outline = new Outline();
  private int listDepth;
  private final Rect visible = new Rect();
  private final int[] location = new int[2];

  // The view that is being drawn
  private @Nullable Canvas canvas;
  private @Nullable TGChat chat;
  private @Nullable TGMessage message;
  private boolean onlyNames, onlyMessage, hadText;
  private final List<Region> found = new ArrayList<>();
  private final RectF body = new RectF();
  private final RectF title = new RectF(); // a chat's, in its row
  private float bodyRadius, senderBottom;
  private @Nullable float[] bodyCorners;

  private XgramShotRegions () { }

  static List<Region> collect (@NonNull View root) {
    final XgramShotRegions work = new XgramShotRegions();
    work.walk(root, false);
    return work.regions;
  }

  // What the views draw

  public static void onText (Canvas c, Text text, int startX, int endX, int startY) {
    final XgramShotRegions work = current;
    if (work != null && work.canvas == c) {
      work.text(text, startX, endX, startY);
    }
  }

  public static void onPhoto (Canvas c, AvatarReceiver photo) {
    final XgramShotRegions work = current;
    if (work != null && work.canvas == c && photo.getWidth() >= Screen.dp(12f)) {
      add(work.found, new Region(PHOTOS, work.map(photo.getLeft(), photo.getTop(), photo.getRight(), photo.getBottom()), photo.getDisplayRadius(), photo.getDisplayRadius() > 0f ? photo.xgramShapeNow() : -1));
    }
  }

  private void text (Text text, int startX, int endX, int startY) {
    final int width = text.getWidth() + text.xgramLineMargin(), height = text.getHeight(); // up to where the last word ends
    if (width <= 0 || height <= 0 || isCounter(text.getText())) {
      return;
    }
    final float pad = Screen.dp(2f);
    final RectF rect = map((startX == endX ? startX : Math.min(startX, endX - width)) - pad, startY - pad, Math.max(endX, startX + width) + pad, startY + height + pad);
    if (text.xgramIsCentered() && endX - startX > width) {
      final float center = (startX + endX) / 2f;
      rect.set(map(center - width / 2f - pad, startY - pad, center + width / 2f + pad, startY + height + pad));
    }
    for (Region region : found) {
      if (region.kind == PHOTOS && region.rect.contains(rect.centerX(), rect.centerY())) {
        return; // the letters in place of a photo go with it
      }
    }
    if (message != null && message.xgramIsSender(text)) {
      senderBottom = Math.max(senderBottom, rect.bottom);
    }
    final boolean isName;
    if (onlyNames) {
      isName = true;
    } else if (onlyMessage) {
      isName = false;
    } else if (chat != null) {
      isName = text == chat.getTitle() || text == chat.getPrefix() || rect.centerY() < title.bottom; // on the name's line: the emoji status
      if (text == chat.getTitle()) {
        title.set(rect);
      }
    } else if (message != null) {
      isName = message instanceof TGMessageService || message.xgramIsName(text);
      if (!isName) {
        return; // the whole bubble instead
      }
    } else {
      isName = !hadText; // the first line of a row
    }
    hadText = true;
    if (isName) {
      add(found, new Region(NAMES, rect, Screen.dp(6f)));
    } else if (body.isEmpty()) {
      body.set(rect);
    } else {
      body.union(rect);
    }
  }

  private static boolean isCounter (@Nullable String text) {
    if (TextUtils.isEmpty(text) || text.length() > 6) {
      return TextUtils.isEmpty(text);
    }
    boolean hasDigit = false;
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i);
      if (Character.isDigit(c)) {
        hasDigit = true;
      } else if (".,+KMkm@ ".indexOf(c) == -1) {
        return false;
      }
    }
    return hasDigit;
  }

  private RectF map (float left, float top, float right, float bottom) {
    final RectF rect = new RectF(left, top, right, bottom);
    //noinspection deprecation: a picture's canvas knows its matrix
    canvas.getMatrix().mapRect(rect);
    return rect;
  }

  private static void add (List<Region> to, Region region) {
    for (Region other : to) {
      if (other.kind == region.kind && other.rect.contains(region.rect)) {
        return; // a text drawn twice (its two layouts), a photo and what stands for it
      }
    }
    to.add(region);
  }

  // The views

  private void walk (View view, boolean isInBar) {
    if (view.getVisibility() != View.VISIBLE || view.getAlpha() < .05f || view.getWidth() <= 0 || view.getHeight() <= 0 || !view.getGlobalVisibleRect(visible)) {
      return;
    }
    if (view instanceof MessageView) {
      message(((MessageView) view));
      return;
    }
    if (view instanceof AvatarView) {
      begin();
      found.add(new Region(PHOTOS, new RectF(0, 0, view.getWidth(), view.getHeight()), view.getWidth() / 2f));
      finish(view, isInBar);
      return;
    }
    if (view instanceof XgramStoriesRow) {
      stories((ViewGroup) view);
      return;
    }
    if (view instanceof ViewGroup) {
      final boolean isBar = view instanceof HeaderView;
      if (isBar) {
        view.getLocationInWindow(location);
        bars.add(new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + Math.round(((HeaderView) view).getCurrentHeight())));
      }
      if (view instanceof CollapseListView) { // the cards at the top of a chat
        final Path cards = new Path();
        ((CollapseListView) view).xgramAddCover(cards);
        cover(view, cards);
      }
      final ViewGroup group = (ViewGroup) view;
      final boolean isList = view instanceof RecyclerView;
      if (isList) {
        listDepth++;
      }
      // From the top one down: the app bar is known before what lies under it
      for (int i = group.getChildCount() - 1; i >= 0; i--) {
        final View child = group.getChildAt(i);
        if (child != null) {
          walk(child, isInBar || isBar);
        }
      }
      if (isList) {
        listDepth--;
      }
      if (view.getId() == R.id.msg_bottom && view.getGlobalVisibleRect(visible)) {
        messageBar = new RectF(visible);
      } else if (!isBar) {
        floating(view);
      }
      return;
    }
    if (view instanceof TextView) {
      if (view instanceof EditText && ((TextView) view).length() > 0) {
        begin();
        body.set(0, 0, view.getWidth(), view.getHeight());
        finish(view, isInBar);
      }
      return;
    }
    if (view instanceof SendButton || view instanceof VoiceVideoButtonView) { // the round button beside the box
      final Rect button = view instanceof SendButton ? ((SendButton) view).xgramVisibleBounds() : ((VoiceVideoButtonView) view).xgramVisibleBounds();
      if (button != null) {
        final Path path = new Path();
        path.addOval(new RectF(button), Path.Direction.CW);
        cover(view, path);
      }
      return;
    }
    if (view instanceof XgramFloatingBox.Shadow) { // it knows the box, and lies between it and the messages
      final RectF box = new RectF();
      final float radius = ((XgramFloatingBox.Shadow) view).boxAt(box);
      if (radius > 0f) {
        final Path path = new Path();
        path.addRoundRect(box, radius, radius, Path.Direction.CW);
        cover(view, path);
        messageBar = null;
      }
      return;
    }
    if (view.getClass().getClassLoader() != XgramShotRegions.class.getClassLoader()) { // not by its name: a release build has short ones
      floating(view);
      return;
    }
    begin();
    onlyNames = view instanceof ComplexHeaderView;
    onlyMessage = view instanceof MessagePreviewView;
    chat = view instanceof ChatView ? ((ChatView) view).getChat() : null;
    draw(view);
    if (!body.isEmpty() && !title.isEmpty()) { // with the small picture before the text
      body.left = Math.min(body.left, title.left);
      body.right = Math.max(body.right, title.right);
    }
    boolean hasPhoto = onlyMessage;
    for (Region region : found) {
      hasPhoto |= region.kind == PHOTOS;
    }
    if (hasPhoto || chat != null || onlyNames) { // a button or a separator has none
      finish(view, isInBar);
    }
    floating(view);
  }

  // What lies over the lists

  /** @param shape in the coordinates of {@code view}, changed here */
  private void cover (View view, Path shape) {
    if (!shape.isEmpty()) {
      view.getLocationInWindow(location);
      shape.offset(location[0], location[1]);
      covers.add(shape);
    }
  }

  /** A button or a bar with a shadow, once all in it is known. */
  private void floating (View view) {
    final ViewOutlineProvider provider = view.getOutlineProvider();
    if (listDepth > 0 || view.getElevation() <= 0f || provider == null || view.getAlpha() < .5f || view.getScaleX() < .5f || view.getHeight() > Screen.dp(160f) ||
      (provider == ViewOutlineProvider.BACKGROUND && view.getBackground() == null)) {
      return;
    }
    outline.setEmpty();
    provider.getOutline(view, outline);
    if (outline.getRect(visible) && !visible.isEmpty()) {
      final float radius = Math.max(0f, outline.getRadius());
      final Path path = new Path();
      path.addRoundRect(new RectF(visible), radius, radius, Path.Direction.CW);
      cover(view, path);
    }
  }

  private void stories (ViewGroup row) {
    for (int i = 0; i < row.getChildCount(); i++) {
      final View child = row.getChildAt(i);
      if (child instanceof ViewGroup) {
        stories((ViewGroup) child);
      } else if (child.getVisibility() == View.VISIBLE && child.getGlobalVisibleRect(visible)) {
        begin();
        if (child instanceof TextView) {
          found.add(new Region(NAMES, new RectF(0, 0, child.getWidth(), child.getHeight()), Screen.dp(6f)));
        } else if (child instanceof AvatarView) {
          found.add(new Region(PHOTOS, new RectF(0, 0, child.getWidth(), child.getHeight()), child.getWidth() / 2f));
        }
        finish(child, false);
      }
    }
  }

  private void message (MessageView view) {
    final TGMessage of = view.getMessage();
    if (of == null) {
      return;
    }
    if (messageBar != null) { // the box is a bar of its own
      final Path path = new Path();
      path.addRect(messageBar, Path.Direction.CW);
      covers.add(path);
      messageBar = null;
    }
    begin();
    message = of;
    draw(view);
    if (!(of instanceof TGMessageService)) {
      bodyRadius = of.xgramContentRect(body);
      final float[] corners = new float[8];
      bodyCorners = of.xgramContentCorners(corners) ? corners : null;
      if (senderBottom > body.top) { // the sender is a name of its own
        body.top = senderBottom;
        if (bodyCorners != null) {
          for (int i = 0; i < 4; i++) {
            corners[i] = Math.min(corners[i], Screen.dp(4f));
          }
        }
      }
      if (body.height() <= 0f) {
        body.setEmpty();
      }
    }
    finish(view, false);
  }

  private void begin () {
    found.clear();
    body.setEmpty();
    title.setEmpty();
    bodyRadius = Screen.dp(10f);
    bodyCorners = null;
    senderBottom = 0f;
    chat = null;
    message = null;
    onlyNames = onlyMessage = hadText = false;
  }

  private void draw (View view) {
    final Picture nothing = new Picture();
    canvas = nothing.beginRecording(view.getWidth(), view.getHeight());
    current = this;
    try {
      view.draw(canvas);
    } catch (Throwable ignored) {
      // what it had drawn until then is known
    } finally {
      current = null;
      canvas = null;
      try {
        nothing.endRecording();
      } catch (Throwable ignored) { }
    }
  }

  private void finish (View view, boolean isInBar) {
    if (!body.isEmpty()) {
      final Region region = new Region(MESSAGES, new RectF(body), bodyRadius);
      region.corners = bodyCorners;
      found.add(region);
    }
    if (!view.getGlobalVisibleRect(visible)) {
      return;
    }
    view.getLocationInWindow(location);
    for (Region region : found) {
      final RectF rect = region.rect;
      rect.offset(location[0], location[1]);
      final RectF all = new RectF(rect);
      if (!rect.intersect(visible.left, visible.top, visible.right, visible.bottom)) {
        continue;
      }
      if (!isInBar) {
        for (Rect bar : bars) {
          if (rect.left < bar.right && rect.right > bar.left && rect.top < bar.bottom && rect.bottom > bar.top) {
            rect.top = bar.bottom;
          }
        }
      }
      if (rect.width() < Screen.dp(4f) || rect.height() < Screen.dp(4f)) {
        continue;
      }
      final Path shape = region.shape;
      if (region.photoShape >= 0) {
        shape.set(XgramAvatarShapes.build(region.photoShape, all));
      } else if (region.corners != null) {
        shape.addRoundRect(all, region.corners, Path.Direction.CW);
      } else {
        shape.addRoundRect(all, region.radius, region.radius, Path.Direction.CW);
      }
      if (!rect.equals(all)) { // a row that is half out of the list
        final Path seen = new Path();
        seen.addRect(rect, Path.Direction.CW);
        shape.op(seen, Path.Op.INTERSECT);
      }
      if (!isInBar) {
        for (Path cover : covers) {
          shape.op(cover, Path.Op.DIFFERENCE);
        }
      }
      if (!shape.isEmpty()) {
        regions.add(region);
      }
    }
  }
}
