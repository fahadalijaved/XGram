package com.fahadali.xgram.layout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** Pinching the photo grid: the months stay one under the other, and both ends are the real layouts. */
public class XgramGridPlanTest {
  private static final float WIDTH = 1080f, DATE = 100f;

  /** A date, 10 photos, a date, 7 photos. */
  private static final XgramGridPlan.Items ITEMS = new XgramGridPlan.Items() {
    @Override public int count () {
      return 19;
    }

    @Override public boolean isTile (int position) {
      return position != 0 && position != 11;
    }
  };

  private static XgramGridPlan.Shot shot (int columns) {
    final float pitch = WIDTH / columns;
    final XgramGridPlan.Shot shot = new XgramGridPlan.Shot(columns, pitch, ITEMS);
    float top = 0f;
    int column = 0;
    for (int i = 0; i < ITEMS.count(); i++) {
      if (!ITEMS.isTile(i)) {
        top += column > 0 ? pitch : 0f;
        column = 0;
        shot.add(i, top, DATE);
        top += DATE;
        continue;
      }
      shot.add(i, top, pitch);
      if (++column == columns) {
        column = 0;
        top += pitch;
      }
    }
    return shot;
  }

  @Test public void blocksNeverOverlapOrComeApart () {
    for (int[] columns : new int[][] {{3, 4}, {4, 3}, {3, 5}, {5, 2}}) {
      final XgramGridPlan plan = XgramGridPlan.of(shot(columns[0]), shot(columns[1]), 2000f, 500f);
      assertNotNull(plan);
      final List<XgramGridPlan.Block> blocks = plan.blocks();
      assertEquals(4, blocks.size());
      for (float progress = 0f; progress <= 1f; progress += .1f) {
        for (int i = 1; i < blocks.size(); i++) {
          assertEquals(blocks.get(i - 1).top(progress) + blocks.get(i - 1).height(progress), blocks.get(i).top(progress), .05f);
        }
      }
    }
  }

  @Test public void itBeginsAndEndsAsTheGridsAre () {
    final XgramGridPlan plan = XgramGridPlan.of(shot(3), shot(4), 2000f, 500f);
    assertEquals(1f, plan.oldScale(0f), .001f);
    assertEquals(1f, plan.newScale(1f), .001f);
    assertEquals(4 * WIDTH / 3, plan.blockOf(1).height(0f), .05f); // 10 photos: 4 rows of 3
    assertEquals(3 * WIDTH / 4, plan.blockOf(1).height(1f), .05f); // and 3 rows of 4
  }

  @Test public void everyPhotoHasItsMonth () {
    final XgramGridPlan plan = XgramGridPlan.of(shot(3), shot(4), 2000f, 500f);
    for (int i = 0; i < ITEMS.count(); i++) {
      assertTrue(plan.blockOf(i).has(i));
      assertEquals(ITEMS.isTile(i), plan.blockOf(i).isTiles());
    }
    assertNull(plan.blockOf(19));
  }

  @Test public void nothingInCommonGivesNoPlan () {
    assertNull(XgramGridPlan.of(shot(3), new XgramGridPlan.Shot(4, WIDTH / 4, ITEMS), 2000f, 500f));
  }
}
