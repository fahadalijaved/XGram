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
package com.fahadali.xgram.music;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.OverScroller;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramHaptics;
import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;

import java.util.List;

import me.vkryl.core.ColorUtils;

/**
 * Synced lyrics: the line being sung is highlighted and kept at a third of the height (spring scrolling), word by word
 * when the lyrics have word timing. Drag to look around (following resumes a few seconds later), tap a line to play
 * from it. With Expressive design the sung line is headlineMedium in onSurface and the others shrink a little in
 * onSurfaceVariant at reduced alpha; with the classic design it is Telegram X text and light text colors. Under a line can
 * be how it sounds and what it means, smaller ({@link #setExtras}).
 */
public class XgramLyricsView extends View {
  public interface Player {
    /** The playing position of the track the lyrics are for, or -1 when it is not the current track. */
    long position ();
    boolean isPlaying ();
    void seekTo (long positionMillis);
  }

  private static final long FOLLOW_DELAY_MS = 3000;
  private static final long MAX_EXTRAPOLATION_MS = 2000;

  private final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
  private final boolean expressive;
  private final float inactiveScale;
  private final OverScroller scroller;
  private final GestureDetector gestures;
  private final XgramExpressive.Spring scrollSpring;
  private final Path clip = new Path();

  private @Nullable Player player;
  private @Nullable List<XgramLyrics.Line> lines;
  private boolean wordTiming;
  private StaticLayout[] layouts = new StaticLayout[0];
  private final TextPaint extraPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
  private @Nullable CharSequence[] extras; // under each line
  private StaticLayout[] extraLayouts = new StaticLayout[0];
  private float[] active = new float[0];
  private int current = -1;
  private float scrollY;
  private long followAfter;
  private boolean dragging;
  private boolean stoppedFling;

  // A tapped line until the player reports its new position (it does so every so often)
  private static final long SEEK_WAIT_MS = 1000;
  private long seekPosition = -1, seekFromRaw, seekUntil;

  private long baseRaw = Long.MIN_VALUE, baseTime;
  private long position = -1;
  private long lastFrameTime;
  private boolean attached;

  public XgramLyricsView (Context context) {
    super(context);
    this.expressive = XgramExpressive.isEnabled();
    this.inactiveScale = expressive ? .84f : 1f;
    if (expressive) {
      paint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_HEADLINE_M, true));
      paint.setTextSize(Screen.dp(XgramExpressive.textSizeSp(XgramExpressive.TS_HEADLINE_M)));
    } else {
      paint.setTypeface(Fonts.getRobotoMedium());
      paint.setTextSize(Screen.dp(22f));
    }
    if (expressive) {
      extraPaint.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_BODY_L, false));
    } else {
      extraPaint.setTypeface(Fonts.getRobotoRegular());
    }
    extraPaint.setTextSize(Screen.dp(expressive ? 19f : 16f)); // drawn with its line, so it gets smaller with it too
    // Lines fade out at the top and bottom instead of being cut through the letters
    setVerticalFadingEdgeEnabled(true);
    setFadingEdgeLength(Screen.dp(32f));
    this.scroller = new OverScroller(context);
    this.scrollSpring = new XgramExpressive.Spring(expressive ? XgramExpressive.SPATIAL_DEFAULT : XgramExpressive.STD_SPATIAL_DEFAULT, 0f, (s, value) -> {
      scrollY = clampScroll(value);
      invalidate();
    }).setThreshold(.5f);
    this.gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onDown (@NonNull MotionEvent e) {
        stoppedFling = !scroller.isFinished();
        scroller.forceFinished(true);
        return true;
      }

      @Override
      public boolean onScroll (@Nullable MotionEvent e1, @NonNull MotionEvent e2, float dx, float dy) {
        if (!dragging) {
          dragging = true;
          getParent().requestDisallowInterceptTouchEvent(true);
        }
        scrollSpring.cancel();
        followAfter = SystemClock.uptimeMillis() + FOLLOW_DELAY_MS;
        scrollY = clampScroll(scrollY + dy);
        invalidate();
        return true;
      }

      @Override
      public boolean onFling (@Nullable MotionEvent e1, @NonNull MotionEvent e2, float vx, float vy) {
        scrollSpring.cancel();
        followAfter = SystemClock.uptimeMillis() + FOLLOW_DELAY_MS;
        scroller.fling(0, Math.round(scrollY), 0, Math.round(-vy), 0, 0, 0, Math.round(maxScroll()));
        postInvalidateOnAnimation();
        return true;
      }

      @Override
      public boolean onSingleTapUp (@NonNull MotionEvent e) {
        if (stoppedFling) {
          return true; // the tap stopped the scrolling: it isn't for the line that happened to be under it
        }
        int index = lineAt(e.getY());
        if (index != -1 && player != null && lines != null) {
          final long raw = player.position();
          if (raw < 0) {
            return true; // the song isn't in the player any more
          }
          XgramHaptics.tap(XgramLyricsView.this);
          seekPosition = lines.get(index).start;
          seekFromRaw = raw;
          seekUntil = SystemClock.uptimeMillis() + SEEK_WAIT_MS;
          player.seekTo(seekPosition);
          followAfter = 0;
          baseRaw = Long.MIN_VALUE;
          position = seekPosition;
          setCurrent(index);
          return true;
        }
        return false;
      }
    });
  }

  public void setPlayer (@Nullable Player player) {
    this.player = player;
  }

  /** What goes under each line, or null: the line that is sung stays where it is while the others make room. */
  public void setExtras (@Nullable CharSequence[] extras) {
    if (this.extras == null && extras == null) {
      return;
    }
    this.extras = lines != null && extras != null && extras.length == lines.size() ? extras : null;
    if (layouts.length == 0) {
      buildLayouts();
      return;
    }
    int anchor = current >= 0 && followAfter == 0 ? current : lineAt(focusY());
    anchor = Math.max(0, Math.min(layouts.length - 1, anchor));
    final float before = lineTop(anchor, false) - scrollY;
    buildLayouts();
    scrollY = clampScroll(lineTop(anchor, false) - before);
    scrollSpring.setValue(scrollY); // tick() goes on to the sung line from there
    invalidate();
  }

  public void setLines (@Nullable List<XgramLyrics.Line> lines) {
    this.lines = lines;
    this.extras = null;
    this.wordTiming = false;
    if (lines != null) {
      for (XgramLyrics.Line line : lines) {
        if (line.words != null) {
          wordTiming = true;
          break;
        }
      }
    }
    this.current = -1;
    this.followAfter = 0;
    this.baseRaw = Long.MIN_VALUE;
    this.seekPosition = -1;
    scrollSpring.setValue(0f);
    scrollY = 0f;
    buildLayouts();
    tick();
    // Loaded in the middle of the song: at the line being sung from the first frame (they ran down there from the top)
    for (int i = 0; i < active.length; i++) {
      active[i] = i == current ? 1f : 0f;
    }
    scrollSpring.setValue(targetScroll());
    scrollY = scrollSpring.getValue();
  }

  // Layout

  private int padding () {
    return Screen.dp(expressive ? 24f : 20f);
  }

  private int gap () {
    return Screen.dp(expressive ? 20f : 16f);
  }

  private static int extraGap () {
    return Screen.dp(4f);
  }

  private float focusY () {
    return getHeight() * .3f;
  }

  private void buildLayouts () {
    int width = getWidth() - padding() * 2;
    if (lines == null || width <= 0) {
      layouts = extraLayouts = new StaticLayout[0];
      active = new float[0];
      return;
    }
    layouts = new StaticLayout[lines.size()];
    extraLayouts = new StaticLayout[lines.size()];
    float[] oldActive = active;
    active = new float[lines.size()];
    for (int i = 0; i < lines.size(); i++) {
      XgramLyrics.Line line = lines.get(i);
      CharSequence text = line.isBreak() ? "♪" : line.text;
      layouts[i] = new StaticLayout(text, paint, width, Layout.Alignment.ALIGN_NORMAL, 1.1f, 0f, false);
      if (extras != null && extras[i] != null) {
        // On the line's own side, also when it is written the other way
        final boolean opposite = layouts[i].getParagraphDirection(0) != new StaticLayout(extras[i], extraPaint, width, Layout.Alignment.ALIGN_NORMAL, 1.1f, 0f, false).getParagraphDirection(0);
        extraLayouts[i] = new StaticLayout(extras[i], extraPaint, width, opposite ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL, 1.1f, 0f, false);
      }
      active[i] = i < oldActive.length ? oldActive[i] : (i == current ? 1f : 0f);
    }
  }

  @Override
  protected void onSizeChanged (int w, int h, int oldw, int oldh) {
    super.onSizeChanged(w, h, oldw, oldh);
    if (w != oldw) {
      buildLayouts();
    }
    followAfter = 0;
    scrollSpring.setValue(targetScroll());
    scrollY = clampScroll(scrollSpring.getValue());
  }

  private float scaleOf (int i, boolean target) {
    float a = target ? (i == current ? 1f : 0f) : active[i];
    return inactiveScale + (1f - inactiveScale) * a;
  }

  private float lineHeight (int i, boolean target) {
    return (layouts[i].getHeight() + (extraLayouts[i] != null ? extraGap() + extraLayouts[i].getHeight() : 0)) * scaleOf(i, target);
  }

  /** The top of line {@code index} in content coordinates. */
  private float lineTop (int index, boolean target) {
    float y = focusY();
    for (int i = 0; i < index && i < layouts.length; i++) {
      y += lineHeight(i, target) + gap();
    }
    return y;
  }

  private float contentHeight () {
    return lineTop(layouts.length, false) + getHeight() * .6f;
  }

  private float maxScroll () {
    return Math.max(0f, contentHeight() - getHeight());
  }

  private float clampScroll (float value) {
    return Math.max(0f, Math.min(maxScroll(), value));
  }

  private float targetScroll () {
    if (current < 0) {
      return 0f;
    }
    return clampScroll(lineTop(current, true) - focusY());
  }

  private int lineAt (float y) {
    float contentY = y + scrollY;
    float top = focusY();
    for (int i = 0; i < layouts.length; i++) {
      float h = lineHeight(i, false);
      if (contentY >= top - gap() / 2f && contentY < top + h + gap() / 2f) {
        return i;
      }
      top += h + gap();
    }
    return -1;
  }

  // Playback

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    attached = true;
    lastFrameTime = 0;
    tick();
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    attached = false;
    removeCallbacks(ticker);
  }

  private final Runnable ticker = this::tick;

  private void setCurrent (int index) {
    if (current != index) {
      current = index;
      if (SystemClock.uptimeMillis() >= followAfter) {
        scrollSpring.setValue(scrollY);
        scrollSpring.animateTo(targetScroll());
      }
      invalidate();
    }
  }

  private int lineIndexAt (long time) {
    if (lines == null || time < 0) {
      return -1;
    }
    int found = -1;
    for (int i = 0; i < lines.size(); i++) {
      if (lines.get(i).start <= time) {
        found = i;
      } else {
        break;
      }
    }
    return found;
  }

  private void tick () {
    removeCallbacks(ticker);
    if (!attached) {
      return;
    }
    boolean playing = player != null && player.isPlaying();
    long raw = player != null ? player.position() : -1;
    long now = SystemClock.uptimeMillis();
    // A line was tapped: from its start until the player reports the new position (the old one took the highlight and
    // the scrolling back for a moment)
    if (seekPosition != -1) {
      if (raw != seekFromRaw || now >= seekUntil) {
        seekPosition = -1;
      } else {
        raw = seekPosition;
      }
    }
    // The player reports its position every so often: carry it on in between, so words fill smoothly (not while paused:
    // resuming jumped ahead by the pause)
    if (raw != baseRaw || !playing) {
      baseRaw = raw;
      baseTime = now;
    }
    long newPosition = raw < 0 ? -1 : playing ? raw + Math.min(MAX_EXTRAPOLATION_MS, now - baseTime) : raw;
    boolean changed = newPosition != position;
    position = newPosition;
    setCurrent(lineIndexAt(position));

    // Line highlight factors
    float dt = lastFrameTime == 0 ? 0f : Math.min(.1f, (now - lastFrameTime) / 1000f);
    lastFrameTime = now;
    boolean animating = false;
    float step = org.thunderdog.challegram.unsorted.Settings.instance().needReduceMotion() ? 1f : Math.min(1f, dt * 9f);
    for (int i = 0; i < active.length; i++) {
      float target = i == current ? 1f : 0f;
      if (active[i] != target) {
        float next = active[i] + (target - active[i]) * (dt == 0f ? 1f : step);
        if (Math.abs(next - target) < .01f) {
          next = target;
        }
        active[i] = next;
        animating = true;
      }
    }

    // Following the sung line again after the user looked around
    if (!dragging && scroller.isFinished() && now >= followAfter && followAfter != 0) {
      followAfter = 0;
      scrollSpring.setValue(scrollY);
      scrollSpring.animateTo(targetScroll());
    } else if (followAfter == 0 && !scrollSpring.isRunning() && Math.abs(scrollSpring.getTarget() - targetScroll()) > 1f) {
      scrollSpring.setValue(scrollY);
      scrollSpring.animateTo(targetScroll());
    }

    if (changed || animating) {
      invalidate();
    }
    if (playing || animating || followAfter != 0) {
      postOnAnimation(ticker);
    } else {
      postDelayed(ticker, 250);
    }
  }

  // Touch

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    boolean handled = gestures.onTouchEvent(e);
    int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      if (dragging) {
        dragging = false;
        followAfter = SystemClock.uptimeMillis() + FOLLOW_DELAY_MS;
      }
    }
    return handled || super.onTouchEvent(e);
  }

  @Override
  public void computeScroll () {
    if (scroller.computeScrollOffset()) {
      scrollY = clampScroll(scroller.getCurrY());
      followAfter = SystemClock.uptimeMillis() + FOLLOW_DELAY_MS;
      postInvalidateOnAnimation();
    }
  }

  // Drawing

  private int activeColor () {
    return expressive ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text);
  }

  private int inactiveColor () {
    if (expressive) {
      return XgramExpressive.withAlpha(XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT), .5f);
    }
    return ColorUtils.alphaColor(.7f, Theme.getColor(ColorId.textLight));
  }

  @Override
  protected float getTopFadingEdgeStrength () {
    return layouts.length == 0 ? 0f : 1f;
  }

  @Override
  protected float getBottomFadingEdgeStrength () {
    return layouts.length == 0 ? 0f : 1f;
  }

  @Override
  protected void onDraw (Canvas c) {
    if (layouts.length == 0 || lines == null) {
      return;
    }
    final int left = padding();
    final int viewHeight = getHeight();
    final int activeColor = activeColor(), inactiveColor = inactiveColor();
    final int extraColor = expressive ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight);
    float top = focusY() - scrollY;
    for (int i = 0; i < layouts.length; i++) {
      StaticLayout layout = layouts[i];
      float scale = scaleOf(i, false);
      float h = lineHeight(i, false);
      if (top > viewHeight) {
        break;
      }
      if (top + h >= 0) {
        boolean rtl = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT;
        c.save();
        c.translate(left, top);
        c.scale(scale, scale, rtl ? layout.getWidth() : 0, 0);
        XgramLyrics.Line line = lines.get(i);
        if (wordTiming && line.words != null && i == current) {
          // Unsung words dim, sung ones filled up to where the voice is
          paint.setColor(ColorUtils.fromToArgb(inactiveColor, activeColor, .35f * active[i]));
          layout.draw(c);
          if (buildSungClip(layout, line, position)) {
            c.save();
            c.clipPath(clip);
            paint.setColor(activeColor);
            layout.draw(c);
            c.restore();
          }
        } else {
          paint.setColor(ColorUtils.fromToArgb(inactiveColor, activeColor, active[i]));
          layout.draw(c);
        }
        if (extraLayouts[i] != null) {
          c.translate(0, layout.getHeight() + extraGap());
          extraPaint.setColor(ColorUtils.fromToArgb(inactiveColor, extraColor, active[i]));
          extraLayouts[i].draw(c);
        }
        c.restore();
      }
      top += h + gap();
    }
  }

  /** The sung part of {@code line} at {@code time}: whole wrapped lines above, then up to the voice on its line. */
  private boolean buildSungClip (StaticLayout layout, XgramLyrics.Line line, long time) {
    clip.reset();
    XgramLyrics.Word[] words = line.words;
    if (words == null || words.length == 0 || time < words[0].start) {
      return false;
    }
    XgramLyrics.Word word = words[0];
    for (XgramLyrics.Word w : words) {
      if (w.start <= time) {
        word = w;
      } else {
        break;
      }
    }
    int length = layout.getText().length();
    int startChar = Math.min(word.startChar, length);
    int endChar = Math.min(word.endChar, length);
    int row = layout.getLineForOffset(startChar);
    float x0 = layout.getPrimaryHorizontal(startChar);
    float x1;
    if (endChar >= length || layout.getLineForOffset(endChar) != row) {
      boolean rtlRow = layout.getParagraphDirection(row) == Layout.DIR_RIGHT_TO_LEFT;
      x1 = rtlRow ? layout.getLineLeft(row) : layout.getLineRight(row);
    } else {
      x1 = layout.getPrimaryHorizontal(endChar);
    }
    float fraction = word.end > word.start ? Math.max(0f, Math.min(1f, (time - word.start) / (float) (word.end - word.start))) : 1f;
    float cursor = x0 + (x1 - x0) * fraction;
    int width = layout.getWidth();
    for (int r = 0; r < row; r++) {
      clip.addRect(0, layout.getLineTop(r), width, layout.getLineBottom(r), Path.Direction.CW);
    }
    if (x1 >= x0) {
      clip.addRect(0, layout.getLineTop(row), cursor, layout.getLineBottom(row), Path.Direction.CW);
    } else {
      clip.addRect(cursor, layout.getLineTop(row), width, layout.getLineBottom(row), Path.Direction.CW);
    }
    return true;
  }
}
