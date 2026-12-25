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
 * File created on 07/11/2016
 */
package org.thunderdog.challegram.navigation;

import android.content.Context;
import android.view.MotionEvent;

import me.vkryl.android.widget.FrameLayoutFix;

public class DrawerContentView extends FrameLayoutFix {
  // private Object lastInsets;

  public DrawerContentView (Context context) {
    super(context);

    /*if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      setFitsSystemWindows(true);
      setOnApplyWindowInsetsListener(new OnApplyWindowInsetsListener() {
        @RequiresApi(Build.VERSION_CODES.KITKAT_WATCH)
        @Override
        public WindowInsets onApplyWindowInsets (View v, WindowInsets insets) {
          lastInsets = insets;
          setWillNotDraw(insets.getSystemWindowInsetTop() <= 0 && getBackground() == null);
          requestLayout();
          return insets.consumeSystemWindowInsets();
        }
      });
      setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }*/
  }

  // XGram M3E: the side menu's surface under everything in it. With Frosted bars on the chats shine through, blurred

  private boolean xgramHasSurface;
  private @androidx.annotation.Nullable com.fahadali.xgram.appearance.XgramFrost.Panel xgramGlass;
  private final android.graphics.RectF xgramRect = new android.graphics.RectF();

  /** Behind an open menu that is still, the chats are looked at this often: its blur covers most of the screen. */
  private static final long XGRAM_GLASS_CALM = 100L;

  public void xgramDrawSurface () {
    xgramHasSurface = true;
    setWillNotDraw(false);
    if (com.fahadali.xgram.appearance.XgramFrost.isAvailable()) {
      xgramGlass = new com.fahadali.xgram.appearance.XgramFrost.Panel(this).at(out -> {
        out.set(0f, 0f, getWidth(), getHeight());
        return getWidth() > 0 && getVisibility() == VISIBLE;
      }).calm(XGRAM_GLASS_CALM);
    }
  }

  /** How dark the scrim beside the menu is. */
  public void xgramSetShade (float shade) {
    if (xgramGlass != null) {
      xgramGlass.setShade(shade);
    }
  }

  @Override
  protected void onDraw (android.graphics.Canvas c) {
    super.onDraw(c);
    if (xgramHasSurface) {
      final int color = org.thunderdog.challegram.theme.Theme.getColor(org.thunderdog.challegram.theme.ColorId.drawer); // surfaceContainerLow
      xgramRect.set(0f, 0f, getWidth(), getHeight());
      if (xgramGlass == null || !xgramGlass.draw(c, xgramRect, 0f, color)) {
        c.drawRect(xgramRect, org.thunderdog.challegram.tool.Paints.fillingPaint(color));
      }
    }
  }

  @Override
  public boolean onTouchEvent (MotionEvent event) {
    return super.onTouchEvent(event) || event.getAction() == MotionEvent.ACTION_DOWN;
  }

  /*@Override
  protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
    if (!allowDrawContent) {
      return false;
    }
    final int height = getHeight();
    final boolean drawingContent = child != drawerLayout;
    int lastVisibleChild = 0;
    int clipLeft = 0, clipRight = getWidth();

    final int restoreCount = canvas.save();
    if (drawingContent) {
      final int childCount = getChildCount();
      for (int i = 0; i < childCount; i++) {
        final View v = getChildAt(i);
        if (v.getVisibility() == VISIBLE && v != drawerLayout) {
          lastVisibleChild = i;
        }
        if (v == child || v.getVisibility() != VISIBLE || v != drawerLayout || v.getHeight() < height) {
          continue;
        }

        final int vright = v.getRight();
        if (vright > clipLeft) {
          clipLeft = vright;
        }
      }
      if (clipLeft != 0) {
        canvas.clipRect(clipLeft, 0, clipRight, getHeight());
      }
    }
    final boolean result = super.drawChild(canvas, child, drawingTime);
    canvas.restoreToCount(restoreCount);

    if (scrimOpacity > 0 && drawingContent) {
      if (indexOfChild(child) == lastVisibleChild) {
        scrimPaint.setColor((int) (((0x99000000 & 0xff000000) >>> 24) * scrimOpacity) << 24);
        canvas.drawRect(clipLeft, 0, clipRight, getHeight(), scrimPaint);
      }
    } else if (shadowLeft != null) {
      final float alpha = Math.max(0, Math.min(drawerPosition / AndroidUtilities.dp(20), 1.0f));
      if (alpha != 0) {
        shadowLeft.setBounds((int) drawerPosition, child.getTop(), (int) drawerPosition + shadowLeft.getIntrinsicWidth(), child.getBottom());
        shadowLeft.setAlpha((int) (0xff * alpha));
        shadowLeft.draw(canvas);
      }
    }
    return result;
  }*/

  @Override
  public boolean hasOverlappingRendering() {
    return false;
  }
}
