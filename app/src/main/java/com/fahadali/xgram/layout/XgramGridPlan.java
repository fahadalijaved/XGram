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

import java.util.ArrayList;

/**
 * XGram: how a grid of photos with dates between them goes from one number of columns to another, drawn as both grids at
 * once ({@link XgramGridZoom}). As in official Telegram the tiles of both have the same size and place all the way and the
 * first column stays at its side; a photo turns into the one that takes its place.
 *
 * <p>Official Telegram has one long grid. Here every month is a grid of its own, and each gets another height. So the list
 * is taken apart into <b>blocks</b>, a date or the tiles of a month, and every block goes from its old place to its new one
 * by itself: they stay one under the other, and a date is there once. In a month one row holds on to its place, and the
 * others lie above and below it: the first when it can be seen (the last rows fold up or unfold then), the last when only
 * that can, and in the middle of a long month the one under the fingers.
 *
 * <p>No Android classes here: it can be drawn and checked on a computer.
 */
public final class XgramGridPlan {
  public interface Items {
    int count ();

    /** The item is a tile, not a date or anything else as wide as the list. */
    boolean isTile (int position);
  }

  /** What a layout shows: its blocks from top to bottom, also the parts of them outside the screen. */
  public static final class Shot {
    public final int columns;
    /** From one tile to the next: a tile and the gap. */
    public final float pitch;
    /** From one row to the next: the same but for a part of a pixel, which would add up over the rows. Measured. */
    private float rowPitch;
    /** The tiles that are laid out. */
    private int first = Integer.MAX_VALUE, last = -1;
    private final ArrayList<Block> blocks = new ArrayList<>();
    private final Items items;

    public Shot (int columns, float pitch, Items items) {
      this.columns = columns;
      this.pitch = pitch;
      this.items = items;
    }

    /** The items the layout shows, in their order. */
    public void add (int position, float top, float height) {
      if (!items.isTile(position)) {
        blocks.add(new Block(position, 0, top, height));
        return;
      }
      first = Math.min(first, position);
      last = Math.max(last, position);
      final Block before = blocks.isEmpty() ? null : blocks.get(blocks.size() - 1);
      if (before != null && before.has(position)) {
        before.lastRow = (position - before.start) / columns;
        before.lastTop = top;
        return;
      }
      int start = position, end = position + 1;
      while (start > 0 && items.isTile(start - 1)) {
        start--;
      }
      final int count = items.count();
      while (end < count && items.isTile(end)) {
        end++;
      }
      final Block block = new Block(start, end - start, top, 0f);
      block.firstRow = block.lastRow = (position - start) / columns;
      block.firstTop = block.lastTop = top;
      blocks.add(block);
    }

    /** Everything is added: the rows are measured, and with them where every month begins and ends. */
    private void measure () {
      rowPitch = pitch;
      int most = 0;
      for (Block block : blocks) {
        final int rows = block.lastRow - block.firstRow;
        if (block.isTiles() && rows > most) {
          most = rows;
          rowPitch = (block.lastTop - block.firstTop) / rows;
        }
      }
      for (Block block : blocks) {
        if (block.isTiles()) {
          block.oldTop = block.newTop = block.firstTop - block.firstRow * rowPitch;
          block.oldHeight = block.newHeight = rows(block.count, columns) * rowPitch;
        }
      }
    }
  }

  /** A date (no tiles) or the tiles between two of them. */
  public static final class Block {
    public final int start, count;
    private float oldTop, oldHeight, newTop, newHeight;
    private boolean inOld, inNew;
    private int oldRow, newRow; // the rows of the old and the new grid that lie on each other
    private int firstRow, lastRow; // that are laid out, while it is measured
    private float firstTop, lastTop;

    private Block (int start, int count, float top, float height) {
      this.start = start;
      this.count = count;
      this.oldTop = this.newTop = top;
      this.oldHeight = this.newHeight = height;
    }

    public boolean has (int position) {
      return position == start || position > start && position < start + count;
    }

    public boolean isTiles () {
      return count > 0;
    }

    /** The new layout has it: a date that only the old one had leaves with its picture. */
    public boolean isInNew () {
      return inNew;
    }

    public boolean isInOld () {
      return inOld;
    }

    public float oldTop () {
      return oldTop;
    }

    public float newTop () {
      return newTop;
    }

    public float top (float progress) {
      return XgramGridZoom.mix(oldTop, newTop, progress);
    }

    public float height (float progress) {
      return XgramGridZoom.mix(oldHeight, newHeight, progress);
    }
  }

  private static int rows (int count, int columns) {
    return (count + columns - 1) / columns;
  }

  private final Shot from, to;
  private final ArrayList<Block> blocks = new ArrayList<>();

  private XgramGridPlan (Shot from, Shot to) {
    this.from = from;
    this.to = to;
  }

  /**
   * Null when the two have nothing in common: the new grid is there at once then. {@code height}: of the list, {@code focus}:
   * where the fingers are in it.
   */
  public static XgramGridPlan of (Shot from, Shot to, float height, float focus) {
    from.measure();
    to.measure();
    final XgramGridPlan plan = new XgramGridPlan(from, to);
    if (!plan.merge()) {
      return null;
    }
    for (Block block : plan.blocks) {
      if (block.isTiles()) {
        plan.hold(block, height, focus);
      }
    }
    return plan;
  }

  /** Which rows of the block's two grids lie on each other. */
  private void hold (Block block, float height, float focus) {
    if (block.oldTop >= 0f || block.newTop >= 0f) {
      return; // the first
    }
    final int oldRows = rows(block.count, from.columns), newRows = rows(block.count, to.columns);
    if (block.oldTop + block.oldHeight <= height || block.newTop + block.newHeight <= height) {
      block.oldRow = oldRows;
      block.newRow = newRows;
      return;
    }
    block.oldRow = Math.max(0, Math.min(oldRows - 1, (int) ((focus - block.oldTop) / from.rowPitch)));
    block.newRow = Math.max(0, Math.min(newRows - 1, Math.round((block.oldTop + block.oldRow * from.rowPitch - block.newTop) / to.rowPitch)));
  }

  private boolean merge () {
    int i = 0, j = 0, common = -1;
    while (i < from.blocks.size() || j < to.blocks.size()) {
      final Block a = i < from.blocks.size() ? from.blocks.get(i) : null, b = j < to.blocks.size() ? to.blocks.get(j) : null;
      final boolean old = a != null && (b == null || a.start <= b.start), young = b != null && (a == null || b.start <= a.start);
      final Block source = old ? a : b;
      final Block block = new Block(source.start, source.count, source.oldTop, source.oldHeight);
      block.inOld = old;
      block.inNew = young;
      if (young) {
        block.newTop = b.newTop;
        block.newHeight = b.newHeight;
      }
      if (block.isTiles()) {
        block.oldHeight = rows(block.count, from.columns) * from.rowPitch;
        block.newHeight = rows(block.count, to.columns) * to.rowPitch;
      }
      if (old && young && (common == -1 || block.isTiles() && !blocks.get(common).isTiles())) {
        common = blocks.size();
      }
      blocks.add(block);
      i += old ? 1 : 0;
      j += young ? 1 : 0;
    }
    if (common == -1) {
      return false;
    }
    // A block that only one of the two shows is outside the screen in the other: as far from the next one as there
    for (int n = common + 1; n < blocks.size(); n++) {
      final Block block = blocks.get(n), above = blocks.get(n - 1);
      if (!block.inOld) {
        block.oldTop = above.oldTop + above.oldHeight + (block.newTop - above.newTop - above.newHeight);
      } else if (!block.inNew) {
        block.newTop = above.newTop + above.newHeight + (block.oldTop - above.oldTop - above.oldHeight);
      }
    }
    for (int n = common - 1; n >= 0; n--) {
      final Block block = blocks.get(n), below = blocks.get(n + 1);
      if (!block.inOld) {
        block.oldTop = below.oldTop - (below.newTop - block.newTop - block.newHeight) - block.oldHeight;
      } else if (!block.inNew) {
        block.newTop = below.newTop - (below.oldTop - block.oldTop - block.oldHeight) - block.newHeight;
      }
    }
    return true;
  }

  public ArrayList<Block> blocks () {
    return blocks;
  }

  public Block blockOf (int position) {
    for (Block block : blocks) {
      if (block.has(position)) {
        return block;
      }
    }
    return null;
  }

  /** From one tile to the next, in both grids. */
  public float pitch (float progress) {
    return XgramGridZoom.mix(from.pitch, to.pitch, progress);
  }

  /** From one row to the next. */
  public float rowPitch (float progress) {
    return XgramGridZoom.mix(from.rowPitch, to.rowPitch, progress);
  }

  /** How big the old grid's tiles are drawn: as wide, and as high ({@link #oldScaleY}: a part of a pixel different). */
  public float oldScale (float progress) {
    return pitch(progress) / from.pitch;
  }

  public float oldScaleY (float progress) {
    return rowPitch(progress) / from.rowPitch;
  }

  public float newScale (float progress) {
    return pitch(progress) / to.pitch;
  }

  public float newScaleY (float progress) {
    return rowPitch(progress) / to.rowPitch;
  }

  /** Where the rows lie on each other. */
  private float held (Block block, float progress) {
    return XgramGridZoom.mix(block.oldTop + block.oldRow * from.rowPitch, block.newTop + block.newRow * to.rowPitch, progress);
  }

  /** Where the first row of the old grid in {@code block} goes: the block's own top, or outside of it. */
  public float oldGridTop (Block block, float progress) {
    return held(block, progress) - block.oldRow * rowPitch(progress);
  }

  public float newGridTop (Block block, float progress) {
    return held(block, progress) - block.newRow * rowPitch(progress);
  }

  /** The part of the block that has rows of the old grid: from here to {@link #oldBottom}. */
  public float oldTop (Block block, float progress) {
    return Math.max(block.top(progress), oldGridTop(block, progress));
  }

  public float oldBottom (Block block, float progress) {
    return Math.min(block.top(progress) + block.height(progress), oldGridTop(block, progress) + rows(block.count, from.columns) * rowPitch(progress));
  }

  public float newTop (Block block, float progress) {
    return Math.max(block.top(progress), newGridTop(block, progress));
  }

  public float newBottom (Block block, float progress) {
    return Math.min(block.top(progress) + block.height(progress), newGridTop(block, progress) + rows(block.count, to.columns) * rowPitch(progress));
  }

  public int oldColumns () {
    return from.columns;
  }

  /** The rows of {@code block} the old layout had: the first, and the one after the last. */
  public int oldFirstRow (Block block) {
    return Math.max(0, from.first - block.start) / from.columns;
  }

  public int oldEndRow (Block block) {
    return Math.max(0, Math.min(block.count, from.last + 1 - block.start) + from.columns - 1) / from.columns;
  }

  /**
   * Whether the new tile at {@code position} comes in where the old grid never was: past its last column or row, or from
   * outside the screen. It is simply there. One over an old photo, or over an empty place at the end of a month, fades in.
   */
  public boolean isBeyondOld (Block block, int position) {
    final int index = position - block.start, row = index / to.columns - block.newRow + block.oldRow, column = index % to.columns;
    if (column >= from.columns || row < 0 || row >= rows(block.count, from.columns)) {
      return true;
    }
    final int old = block.start + row * from.columns + column;
    return old < block.start + block.count && (old < from.first || old > from.last);
  }
}
