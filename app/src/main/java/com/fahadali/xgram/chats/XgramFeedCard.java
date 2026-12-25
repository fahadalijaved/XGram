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
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.graphics.shapes.RoundedPolygon;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramPickButtons;
import com.fahadali.xgram.appearance.XgramShapes;

import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import java.util.List;

/**
 * A post of the Feed's short view with Expressive design, one of three cards:
 * <ul>
 *   <li>{@link #LEAD}: a big picture with the words under it. An album is Material's carousel: a large, a medium and a small
 *   picture that trade sizes as they are swiped ({@link #carousel}).</li>
 *   <li>{@link #ROW}: the words, and the picture beside them.</li>
 *   <li>{@link #NOTE}: a short text without a picture, larger, in one of the theme's containers with one of Material's shapes
 *   in its corner. Tone and shape are the channel's own, the same each time.</li>
 * </ul>
 * Only measures and draws; the view ({@link XgramFeedController}) has the receivers and the touches. Main thread only.
 */
final class XgramFeedCard {
  static final int ROW = 0, LEAD = 1, NOTE = 2;
  /** A text no longer than this can be a {@link #NOTE}. */
  static final int NOTE_LENGTH = 220;

  /** Between the card and the screen, between two cards, and inside a card. */
  private static final float SIDE = 12f, GAP = 8f, INSET = 16f, PICTURE_INSET = 8f;
  private static final float THUMB = 92f, AVATAR = 28f, NAME_LINE = 28f, PICTURE_CORNER = 20f, STRIP = 220f, STRIP_GAP = 6f;
  private static final RoundedPolygon[] SHAPES = {XgramShapes.COOKIE_9, XgramShapes.CLOVER_4, XgramShapes.FLOWER, XgramShapes.SUNNY, XgramShapes.COOKIE_6, XgramShapes.SOFT_BURST, XgramShapes.PENTAGON, XgramShapes.COOKIE_12};
  private static final int[] CONTAINERS = {XgramExpressive.PRIMARY_CONTAINER, XgramExpressive.SECONDARY_CONTAINER, XgramExpressive.TERTIARY_CONTAINER};
  private static final int[] CONTENTS = {XgramExpressive.ON_PRIMARY_CONTAINER, XgramExpressive.ON_SECONDARY_CONTAINER, XgramExpressive.ON_TERTIARY_CONTAINER};

  private static final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG),
    headPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), badgePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

  private final View view;
  final XgramPickButtons.Press press;
  private int kind, tone, shape;
  private String name = "", age = "";
  private String headline = "", text = "";
  private boolean hasPicture, isVideo;
  private float ratio;
  private int pictures;
  private String duration = "";
  private int width = -1, height;
  private @Nullable StaticLayout headLayout, textLayout;

  private final RectF rect = new RectF();
  private final Path path = new Path(), shapePath = new Path();
  private final Matrix matrix = new Matrix();

  XgramFeedCard (View view) {
    this.view = view;
    this.press = new XgramPickButtons.Press(view);
  }

  /** {@code raw}: the post's words with their line breaks; {@code isLead}: this picture may be big. */
  /** The carousel's pictures: width, height, width... */
  private int[] sizes = new int[0];

  void set (long chatId, String name, String age, String raw, boolean hasPicture, boolean isLead, boolean isVideo, String duration, int pictures, int pictureWidth, int pictureHeight, int[] sizes) {
    this.sizes = sizes;
    this.name = name != null ? name : "";
    this.age = age;
    this.hasPicture = hasPicture;
    this.isVideo = isVideo;
    this.duration = duration != null ? duration : "";
    this.pictures = pictures;
    this.ratio = pictureWidth > 0 && pictureHeight > 0 ? (float) pictureHeight / pictureWidth : .6f;
    final String words = raw != null ? raw.trim() : "";
    this.kind = hasPicture ? (isLead || pictures > 1 ? LEAD : ROW) : !words.isEmpty() && words.length() <= NOTE_LENGTH ? NOTE : ROW;
    final int seed = (int) (Math.abs(chatId) % 9973);
    this.tone = seed % 3;
    this.shape = seed / 3 % SHAPES.length;
    if (kind == NOTE) {
      headline = flat(words);
      text = "";
    } else {
      final int cut = headlineEnd(words);
      headline = flat(words.substring(0, cut));
      text = flat(words.substring(cut));
      if (text.isEmpty() && headline.length() > 90) { // one long sentence: no headline
        text = headline;
        headline = "";
      }
    }
    width = -1;
  }

  int kind () {
    return kind;
  }

  boolean isCarousel () {
    return kind == LEAD && pictures > 1;
  }

  private static String flat (String s) {
    return s.trim().replaceAll("\\s*\\n+\\s*", "  ");
  }

  /** The first line, or the first sentence of a long one; 0 when neither is short enough for a headline. */
  private static int headlineEnd (String s) {
    final int max = 120;
    int line = s.indexOf('\n');
    if (line < 0) {
      line = s.length();
    }
    if (line >= 3 && line <= max) {
      return line;
    }
    for (int i = 12; i < Math.min(max, line) - 1; i++) {
      final char c = s.charAt(i);
      if ((c == '.' || c == '!' || c == '?' || c == '…' || c == '؟' || c == '。') && Character.isWhitespace(s.charAt(i + 1))) {
        return i + 1;
      }
    }
    return 0;
  }

  // Size

  private static void preparePaints () {
    namePaint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, true));
    namePaint.setTextSize(Screen.dp(14f));
    metaPaint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_BODY_S, false));
    metaPaint.setTextSize(Screen.dp(12.5f));
    textPaint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_BODY_M, false));
    textPaint.setTextSize(Screen.dp(14.5f));
    badgePaint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_M, true));
    badgePaint.setTextSize(Screen.dp(11.5f));
    badgePaint.setColor(0xffffffff);
  }

  /** A note is all headline: medium weight, or a whole card of it would shout. */
  private void prepareHeadline () {
    headPaint.setTypeface(XgramExpressive.typeface(kind == NOTE ? XgramExpressive.TS_TITLE_M : XgramExpressive.TS_TITLE_L, kind != NOTE));
    headPaint.setTextSize(Screen.dp(kind == LEAD ? 20f : kind == NOTE ? 18f : 16f));
  }

  private static StaticLayout layout (String s, TextPaint paint, int width, int lines, float spacing) {
    return StaticLayout.Builder.obtain(s, 0, s.length(), paint, Math.max(1, width))
      .setAlignment(Layout.Alignment.ALIGN_NORMAL)
      .setLineSpacing(Screen.dp(spacing), 1f)
      .setMaxLines(lines)
      .setEllipsize(TextUtils.TruncateAt.END)
      .build();
  }

  /** A card is no wider than this on a wide page without two panes: lines longer than that are hard to read. */
  private static final float MAX_WIDTH = 600f;

  /** From the page's edge to a card, px: the margin, or what centers a card that is as wide as it gets. */
  static int side (int pageWidth) {
    return Math.max(Screen.dp(SIDE), (pageWidth - Screen.dp(MAX_WIDTH)) / 2);
  }

  private int textWidth () {
    int w = width - (side(width) + Screen.dp(INSET)) * 2;
    if (kind == ROW && hasPicture) {
      w -= Screen.dp(THUMB) + Screen.dp(14f) - Screen.dp(4f); // the picture sits 4dp further out than the words
    }
    return w;
  }

  private int pictureHeight () {
    if (kind != LEAD) {
      return 0;
    }
    if (isCarousel()) {
      return Screen.dp(STRIP);
    }
    final int w = width - (side(width) + Screen.dp(PICTURE_INSET)) * 2;
    return Math.max(Screen.dp(160f), Math.min(Screen.dp(280f), Math.round(w * ratio)));
  }

  int measure (int newWidth) {
    if (width == newWidth) {
      return height;
    }
    width = newWidth;
    preparePaints();
    prepareHeadline();
    final int w = textWidth();
    headLayout = headline.isEmpty() ? null : layout(headline, headPaint, w, kind == NOTE ? 7 : 2, kind == NOTE ? 2f : 0f);
    final int headLines = headLayout != null ? headLayout.getLineCount() : 0;
    textLayout = text.isEmpty() ? null : layout(text, textPaint, w, kind == LEAD ? 2 : headLines == 0 ? 4 : headLines == 1 ? 3 : 2, 1f);
    int words = Screen.dp(NAME_LINE) + (headLayout != null ? Screen.dp(8f) + headLayout.getHeight() : 0) + (textLayout != null ? Screen.dp(headLayout != null ? 3f : 8f) + textLayout.getHeight() : 0);
    int content = Screen.dp(14f) + words + Screen.dp(16f);
    if (kind == LEAD) {
      content += Screen.dp(PICTURE_INSET) + pictureHeight();
    } else if (hasPicture) {
      content = Math.max(content, Screen.dp(12f) * 2 + Screen.dp(THUMB));
    }
    height = content + Screen.dp(GAP);
    return height;
  }

  // Drawing

  private int x (float left, float w) {
    return Math.round(Lang.rtl() ? width - left - w : left);
  }

  /** {@code scroll}: how many pictures the carousel has moved. */
  void draw (Canvas c, AvatarReceiver avatar, ImageReceiver picture, List<ImageReceiver> strip, @NonNull List<String> durations, float scroll) {
    preparePaints();
    final float pressed = press.get();
    final int side = side(width), top = Screen.dp(GAP) / 2, bottom = height - (Screen.dp(GAP) - top);
    final boolean isNote = kind == NOTE;
    final int fill = isNote ? XgramExpressive.color(CONTAINERS[tone]) : Theme.fillingColor();
    final int strong = isNote ? XgramExpressive.color(CONTENTS[tone]) : Theme.getColor(ColorId.text);
    final int soft = isNote ? XgramExpressive.withAlpha(strong, .78f) : Theme.getColor(ColorId.textLight);

    c.save();
    if (pressed > 0f) {
      final float s = 1f - .03f * pressed;
      c.scale(s, s, width / 2f, (top + bottom) / 2f);
    }
    rect.set(side, top, width - side, bottom);
    final float corner = Screen.dpf(XgramExpressive.CORNER_XL) - Screen.dpf(10f) * pressed;
    path.rewind();
    path.addRoundRect(rect, corner, corner, Path.Direction.CW);
    c.drawPath(path, Paints.fillingPaint(fill));
    if (isNote) {
      c.save();
      c.clipPath(path);
      final float d = Screen.dpf(132f);
      XgramShapes.toPath(SHAPES[shape], shapePath);
      XgramShapes.fit(shapePath, Lang.rtl() ? side + d * .1f : width - side - d * .1f, top + d * .12f, d, 18f + 24f * pressed, matrix);
      c.drawPath(shapePath, Paints.fillingPaint(XgramExpressive.withAlpha(strong, .1f)));
      c.restore();
    }

    int y = top;
    if (kind == LEAD) {
      final int inset = side + Screen.dp(PICTURE_INSET), h = pictureHeight();
      y += Screen.dp(PICTURE_INSET);
      if (isCarousel()) {
        carousel(c, strip, durations, inset, y, width - inset * 2, h, scroll);
      } else {
        picture(c, picture, inset, y, width - inset * 2, h, Screen.dpf(PICTURE_CORNER));
        badge(c, duration, inset, y, width - inset * 2, h, false);
      }
      y += h;
    } else if (hasPicture) {
      final int size = Screen.dp(THUMB), px = x(width - side - Screen.dp(INSET - 4f) - size, size), py = top + Screen.dp(12f);
      picture(c, picture, px, py, size, size, Screen.dpf(PICTURE_CORNER));
      badge(c, duration, px, py, size, size, true);
    }

    // Who and when
    y += Screen.dp(14f);
    final int left = side + Screen.dp(INSET), w = textWidth(), size = Screen.dp(AVATAR), line = Screen.dp(NAME_LINE);
    final int ax = x(left, size), ay = y + (line - size) / 2;
    avatar.setBounds(ax, ay, ax + size, ay + size);
    avatar.draw(c);
    final int nameLeft = left + size + Screen.dp(10f);
    final float ageWidth = metaPaint.measureText(age), baseline = y + line / 2f - (namePaint.ascent() + namePaint.descent()) / 2f;
    namePaint.setColor(strong);
    metaPaint.setColor(soft);
    final CharSequence shown = TextUtils.ellipsize(name, namePaint, Math.max(0, left + w - nameLeft - ageWidth - Screen.dp(8f)), TextUtils.TruncateAt.END);
    final float nameWidth = namePaint.measureText(shown, 0, shown.length());
    c.drawText(shown, 0, shown.length(), x(nameLeft, nameWidth), baseline, namePaint);
    c.drawText(age, x(nameLeft + nameWidth + Screen.dp(8f), ageWidth), baseline, metaPaint);
    y += line;

    // The words
    if (headLayout != null) {
      y += Screen.dp(8f);
      prepareHeadline();
      headPaint.setColor(strong);
      words(c, headLayout, left, y, w);
      y += headLayout.getHeight();
    }
    if (textLayout != null) {
      y += Screen.dp(headLayout != null ? 3f : 8f);
      textPaint.setColor(headLayout != null ? soft : strong);
      words(c, textLayout, left, y, w);
    }
    c.restore();
  }

  private void words (Canvas c, StaticLayout layout, int left, int y, int w) {
    c.save();
    c.translate(x(left, w), y);
    layout.draw(c);
    c.restore();
  }

  private final RectF box = new RectF();
  private final Path mask = new Path();

  /** The picture, cut to {@code corner}; a tile of its place until it is there. */
  private void picture (Canvas c, ImageReceiver receiver, int left, int top, int w, int h, float corner) {
    box.set(left, top, left + w, top + h);
    receiver.setRadius(0);
    place(receiver, left, top, w, h, ratio);
    c.save();
    mask.rewind();
    mask.addRoundRect(box, corner, corner, Path.Direction.CW);
    c.clipPath(mask);
    if (receiver.needPlaceholder()) {
      c.drawRect(box, Paints.fillingPaint(Theme.getColor(ColorId.placeholder)));
    }
    receiver.draw(c);
    c.restore();
    if (isVideo && kind == LEAD) {
      play(c, box.centerX(), box.centerY());
    }
  }

  /** Of a picture taller than its place, this much of what doesn't fit is cut off at the top: faces are up there. */
  private static final float CUT_ABOVE = .18f;

  /** The whole picture around its place (the caller clips to that). {@code ratio}: its height by its width. */
  private static void place (ImageReceiver receiver, int left, int top, int w, int h, float ratio) {
    final int rest = Math.max(0, Math.round(w * ratio) - h), above = Math.round(rest * CUT_ABOVE);
    receiver.setBounds(left, top - above, left + w, top + h + rest - above);
  }

  private final Path playPath = new Path();

  private void play (Canvas c, float cx, float cy) {
    c.drawCircle(cx, cy, Screen.dpf(26f), Paints.fillingPaint(0x73000000));
    final float s = Screen.dpf(9.5f);
    playPath.rewind();
    playPath.moveTo(cx - s * .7f, cy - s);
    playPath.lineTo(cx + s, cy);
    playPath.lineTo(cx - s * .7f, cy + s);
    playPath.close();
    c.drawPath(playPath, Paints.fillingPaint(0xffffffff));
  }

  private void badge (Canvas c, String label, float left, float top, float w, float h, boolean isSmall) {
    if (TextUtils.isEmpty(label)) {
      return;
    }
    final float inset = Screen.dpf(isSmall ? 6f : 10f), bh = Screen.dpf(isSmall ? 20f : 24f), bw = badgePaint.measureText(label) + Screen.dpf(isSmall ? 12f : 16f);
    box.set(left + w - inset - bw, top + h - inset - bh, left + w - inset, top + h - inset);
    c.drawRoundRect(box, bh / 2f, bh / 2f, Paints.fillingPaint(0x8c000000));
    c.drawText(label, box.centerX() - badgePaint.measureText(label) / 2f, box.centerY() - (badgePaint.ascent() + badgePaint.descent()) / 2f, badgePaint);
  }

  // The carousel (Material's multi-browse): the pictures fill the card's width, one large, one medium, one small. Swiping
  // hands the sizes on from one to the next; at the end the last one is the large one. A picture isn't squeezed by it: it
  // keeps its size and shows through a narrower window.

  /** The widths of {@code n} pictures at {@code scroll}, into {@code out}; their sum with the gaps is always {@code w}. */
  static void carouselWidths (float[] out, int n, float w, float gap, float medium, float small, float scroll) {
    java.util.Arrays.fill(out, 0, n, 0f);
    if (n <= 0) {
      return;
    }
    if (n == 1) {
      out[0] = w;
      return;
    }
    scroll = Math.max(0f, Math.min(n - 1, scroll));
    if (n == 2) {
      final float large = w - gap - medium;
      out[0] = large + (medium - large) * scroll;
      out[1] = medium + (large - medium) * scroll;
      return;
    }
    final float large = w - gap * 2f - medium - small;
    if (scroll <= n - 3) {
      final int i = Math.min((int) scroll, n - 3);
      final float t = scroll - i;
      out[i] = large * (1f - t);
      out[i + 1] = medium + (large - medium) * t;
      out[i + 2] = small + (medium - small) * t;
      if (i + 3 < n) {
        out[i + 3] = small * t;
      }
    } else {
      final float u = scroll - (n - 3), t = u <= 1f ? u : u - 1f;
      final int a = n - 3;
      if (u <= 1f) { // large, medium, small -> medium, large, small
        out[a] = large + (medium - large) * t;
        out[a + 1] = medium + (large - medium) * t;
        out[a + 2] = small;
      } else { // -> small, medium, large
        out[a] = medium + (small - medium) * t;
        out[a + 1] = large + (medium - large) * t;
        out[a + 2] = small + (large - small) * t;
      }
    }
  }

  private float[] widths = new float[0];

  private void carousel (Canvas c, List<ImageReceiver> strip, List<String> durations, int left, int top, int w, int h, float scroll) {
    final int n = Math.min(Math.min(pictures, strip.size()), durations.size());
    if (widths.length < n) {
      widths = new float[n];
    }
    final float gap = Screen.dpf(STRIP_GAP), medium = Screen.dpf(84f), small = Screen.dpf(36f);
    carouselWidths(widths, n, w, gap, medium, small, scroll);
    final float full = n > 2 ? w - gap * 2f - medium - small : w - gap - medium;
    float sum = 0f;
    int seen = 0;
    for (int i = 0; i < n; i++) {
      if (widths[i] > .5f) {
        sum += widths[i];
        seen++;
      }
    }
    // One picture on its way out and one on its way in: their gaps open and close with them
    final float space = seen > 1 ? Math.max(0f, w - sum) / (seen - 1) : 0f;
    float at = 0f;
    for (int i = 0; i < n; i++) {
      final float pw = widths[i];
      if (pw <= .5f) {
        continue;
      }
      final float px = Lang.rtl() ? left + w - at - pw : left + at, corner = Math.min(Screen.dpf(PICTURE_CORNER), pw / 2f);
      at += pw + space;
      final ImageReceiver receiver = strip.get(i);
      box.set(px, top, px + pw, top + h);
      c.save();
      mask.rewind();
      mask.addRoundRect(box, corner, corner, Path.Direction.CW);
      c.clipPath(mask);
      final int ix = Math.round(px + pw / 2f - full / 2f);
      receiver.setRadius(0);
      final int iw = i * 2 + 1 < sizes.length ? sizes[i * 2] : 0;
      place(receiver, ix, top, Math.round(full), h, iw > 0 ? (float) sizes[i * 2 + 1] / iw : 0f);
      if (receiver.needPlaceholder()) {
        c.drawRect(box, Paints.fillingPaint(Theme.getColor(ColorId.placeholder)));
      }
      receiver.draw(c);
      c.restore();
      if (pw > full * .8f) {
        badge(c, durations.get(i), px, top, pw, h, false);
      }
    }
  }

  /** How far a finger moves for one picture. */
  float carouselStep () {
    return Math.max(1f, (width - (side(width) + Screen.dp(PICTURE_INSET)) * 2) * .62f);
  }

  boolean isOnCarousel (float y) {
    final int top = Screen.dp(GAP) / 2 + Screen.dp(PICTURE_INSET);
    return isCarousel() && y >= top && y <= top + pictureHeight();
  }
}
