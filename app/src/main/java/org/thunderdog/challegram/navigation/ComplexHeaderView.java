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
 * File created on 09/08/2015 at 22:00
 */
package org.thunderdog.challegram.navigation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.MediaCollectorDelegate;
import org.thunderdog.challegram.component.chat.ChatHeaderView;
import org.thunderdog.challegram.component.sticker.StickerPreviewView;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.mediaview.MediaViewController;
import org.thunderdog.challegram.mediaview.MediaViewDelegate;
import org.thunderdog.challegram.mediaview.MediaViewThumbLocation;
import org.thunderdog.challegram.mediaview.data.MediaItem;
import org.thunderdog.challegram.telegram.TGLegacyManager;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibStatusManager;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.DrawAlgorithms;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Icons;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.PorterDuffPaint;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.SimpleMediaViewController;
import org.thunderdog.challegram.unsorted.Size;
import org.thunderdog.challegram.util.EmojiStatusHelper;
import org.thunderdog.challegram.util.OptionDelegate;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.util.text.TextEntity;
import org.thunderdog.challegram.widget.BaseView;
import org.thunderdog.challegram.widget.EmojiStatusInfoView;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.ArrayList;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ScrimUtil;
import me.vkryl.android.ViewUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.BitwiseUtils;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.CancellableRunnable;
import me.vkryl.core.lambda.Destroyable;
import me.vkryl.core.lambda.Future;

public class ComplexHeaderView extends BaseView implements RtlCheckListener, StickerPreviewView.PreviewCallback, StickerPreviewView.MenuStickerPreviewCallback, StretchyHeaderView, TextChangeDelegate, Destroyable, ColorSwitchPreparator, MediaCollectorDelegate, BaseView.CustomControllerProvider, TdlibStatusManager.HelperTarget, TGLegacyManager.EmojiLoadListener, HeaderView.OffsetChangeListener {
  private static final int FLAG_SHOW_LOCK = 1;
  private static final int FLAG_SHOW_MUTE = 1 << 1;
  private static final int FLAG_SHOW_VERIFY = 1 << 2;
  private static final int FLAG_PHOTO_OPEN_DISABLED = 1 << 4;
  private static final int FLAG_HAD_FULL_EXPAND = 1 << 7;
  private static final int FLAG_IGNORE_CUSTOM_HEIGHT = 1 << 10;
  private static final int FLAG_ALLOW_EMPTY_CLICK = 1 << 11;
  private static final int FLAG_CAUGHT = 1 << 12;
  private static final int FLAG_NEED_ARROW = 1 << 14;
  private static final int FLAG_NO_STATUS = 1 << 15;
  private static final int FLAG_IGNORE_MUTE = 1 << 16;
  private static final int FLAG_RED_HIGHLIGHT = 1 << 17;
  private static final int FLAG_NO_EXPAND = 1 << 18;
  private static final int FLAG_SHOW_SCAM = 1 << 19;
  private static final int FLAG_SHOW_FAKE = 1 << 20;
  private static final int FLAG_ALLOW_TITLE_CLICK = 1 << 21;

  protected float scaleFactor;

  private @NonNull final AvatarReceiver receiver;

  private final EmojiStatusHelper emojiStatusHelper;
  private String title, subtitle, expandedSubtitle;
  private TextEntity[] subtitleEntities;
  private @Nullable Text trimmedTitle, trimmedTitleExpanded, trimmedSubtitle, trimmedSubtitleExpanded;
  private RectF trimmedTitleClickRect = new RectF();
  private RectF emojiStatusClickRect = new RectF();

  private float avatarAllowanceFactor, avatarCollapseFactor;
  private BoolAnimator avatarCollapseAnimator;

  private int flags;

  private final ViewController<?> parent;

  private Drawable arrowDrawable;
  private Drawable topShadow, bottomShadow;

  public ComplexHeaderView (Context context, @NonNull Tdlib tdlib, @Nullable ViewController<?> parent) {
    super(context, tdlib);
    setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    this.parent = parent;
    this.status = new TdlibStatusManager.Helper(UI.getContext(context), tdlib, this, parent);
    setUseDefaultClickListener(false);
    this.receiver = new AvatarReceiver(this);
    this.receiver.setDisplayFullSizeOnlyInFullScreen(true);
    this.emojiStatusHelper = new EmojiStatusHelper(tdlib, this, null);
    setCustomControllerProvider(this);
    TGLegacyManager.instance().addEmojiListener(this);
    setOnEmojiStatusClickListener(null);
  }

  public void setIgnoreDrawEmojiStatus (boolean ignoreDrawEmojiStatus) {
    emojiStatusHelper.setIgnoreDraw(ignoreDrawEmojiStatus);
    invalidate();
  }

  public void setOnEmojiStatusClickListener (View.OnClickListener clickListener) {
    if (clickListener == null) {
      emojiStatusHelper.setClickListener(v -> {
        if (!isCollapsed() && BitwiseUtils.hasFlag(flags, FLAG_ALLOW_TITLE_CLICK)) {
          onTitleClick();
        }
      });
      return;
    }
    emojiStatusHelper.setClickListener(clickListener);
  }

  public int getEmojiStatusLastDrawX () {
    return emojiStatusHelper.getLastDrawX();
  }

  public int getEmojiStatusLastDrawY () {
    return emojiStatusHelper.getLastDrawY();
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    emojiStatusHelper.attach();
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    emojiStatusHelper.detach();
    if (xgramSubtitleF != null) {
      xgramEndSubtitleCrossfade(); // XGram M3E: off screen the new subtitle is simply there
    }
  }

  protected final boolean hasSubtitle () {
    return this.subtitle != null;
  }

  @androidx.annotation.Nullable
  private android.graphics.drawable.Drawable xgramAvatarDrawable;
  private boolean xgramHero;

  /** XGram M3E: a big Material shape behind the open header, the main Settings page's. */
  public void xgramSetHero (boolean hero) {
    if (this.xgramHero != hero) {
      this.xgramHero = hero;
      invalidate();
    }
  }

  // XGram M3E: Your photo across the top (Settings): the photo fills the open header, with the name on it, as the image of
  // Material's collapsing app bar. The texts and the height follow the finger; the photo fades to the bar half way

  /** From here on the photo is there; below it the bar with the small round one. */
  private static final float XGRAM_PHOTO_FROM = .5f;
  private static final float XGRAM_PHOTO_CORNER = 28f, XGRAM_PHOTO_SIDE = 20f, XGRAM_PHOTO_MAX_WIDTH = 600f;

  private boolean xgramPhotoWanted;
  /** Its icons and the scrim under them, white on dark; otherwise the bar's own colors on a light scrim. */
  private boolean xgramPhotoIconsWhite = true;
  private @Nullable com.fahadali.xgram.appearance.XgramMotion.Value xgramPhotoF;
  private final Paint xgramScrimPaint = new Paint();
  private @Nullable android.graphics.Shader xgramScrim, xgramHaze;
  private int xgramScrimHeight, xgramScrimTitleTop, xgramScrimIconsBottom;
  private final android.graphics.Path xgramPhotoPath = new android.graphics.Path();

  public void xgramSetPhotoAcross (boolean wanted) {
    if (this.xgramPhotoWanted != wanted) {
      this.xgramPhotoWanted = wanted;
      xgramResetPhoto();
    }
  }

  public void xgramSetPhotoIconsWhite (boolean white) {
    if (this.xgramPhotoIconsWhite != white) {
      this.xgramPhotoIconsWhite = white;
      this.xgramScrim = null;
      invalidate();
    }
  }

  private void xgramResetPhoto () {
    if (xgramPhotoF != null) {
      xgramPhotoF.setValue(scaleFactor >= XGRAM_PHOTO_FROM ? 1f : 0f);
    }
    if (getMeasuredWidth() > 0) {
      buildLayout();
    }
    invalidate(); // the page colors its buttons itself: it may not be the one in front
  }

  /** The account's photo came, or there is none any more. */
  public void xgramOnPhotoChanged () {
    if (xgramPhotoWanted) {
      xgramResetPhoto();
    }
  }

  /** Not on a wide window: only a strip of the photo would be left. */
  private boolean xgramPhotoAcross () {
    return xgramPhotoWanted && xgramHasBigHeader() && receiver.getRequestedPlaceholder() == null && (getMeasuredWidth() == 0 || getMeasuredWidth() <= Screen.dp(XGRAM_PHOTO_MAX_WIDTH));
  }

  /** 0: the bar with the small round photo, 1: the photo across the header. */
  private float xgramPhotoFactor () {
    if (!xgramPhotoAcross()) {
      return 0f;
    }
    return xgramPhotoF != null ? com.fahadali.xgram.appearance.XgramMotion.clamp01(xgramPhotoF.getValue()) : scaleFactor >= XGRAM_PHOTO_FROM ? 1f : 0f;
  }

  /** How white the buttons over the header are. */
  public float xgramIconsWhiteFactor () {
    return xgramPhotoAcross() && !xgramPhotoIconsWhite ? 0f : getAvatarExpandFactor();
  }

  /** @param byItself not between two pages: only the page in front colors its buttons then */
  private void xgramOnPhotoFactor (boolean byItself) {
    if (avatarExpandListener != null) {
      avatarExpandListener.onAvatarExpandFactorChanged(this, getAvatarExpandFactor(), byItself, avatarAllowanceFactor, avatarCollapseFactor);
    }
    invalidate();
  }

  private boolean xgramWasAcross;

  /** The window got too wide for the photo, or narrow enough: the buttons over it change with it. */
  private void xgramCheckAcross () {
    final boolean isAcross = xgramPhotoAcross();
    if (this.xgramWasAcross != isAcross) {
      this.xgramWasAcross = isAcross;
      post(() -> xgramOnPhotoFactor(true));
    }
  }

  /** The header has a new height: with the finger on the list, or between two pages. */
  private void xgramUpdatePhoto (float fromFactor, float toFactor, boolean byScroll) {
    if (!xgramPhotoWanted) {
      return;
    }
    final boolean isOpen = scaleFactor >= XGRAM_PHOTO_FROM;
    if (xgramPhotoF == null) {
      xgramPhotoF = new com.fahadali.xgram.appearance.XgramMotion.Value(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_DEFAULT, isOpen ? 1f : 0f, (v, value, velocity) -> xgramOnPhotoFactor(true));
    }
    if (byScroll) {
      if (isAttachedToWindow() && getVisibility() == View.VISIBLE && getMeasuredWidth() > 0) {
        if (xgramPhotoF.getTarget() != (isOpen ? 1f : 0f)) {
          xgramPhotoF.animateTo(isOpen ? 1f : 0f);
        }
        return;
      }
      xgramPhotoF.setValue(isOpen ? 1f : 0f);
    } else if ((fromFactor >= XGRAM_PHOTO_FROM) == (toFactor >= XGRAM_PHOTO_FROM) || fromFactor == toFactor) {
      xgramPhotoF.setValue(isOpen ? 1f : 0f);
    } else {
      final float done = MathUtils.clamp((scaleFactor - fromFactor) / (toFactor - fromFactor));
      xgramPhotoF.setValue(toFactor > fromFactor ? done : 1f - done);
    }
    xgramOnPhotoFactor(byScroll);
  }

  private void xgramDrawPhotoAcross (@NonNull Canvas c, float factor) {
    final int width = getMeasuredWidth(), height = calculateHeaderHeight();
    // The small one of the bar first: the photo lies over it as it comes
    if (factor < 1f) {
      xgramPlacePhoto(false);
      if (receiver.needPlaceholder()) {
        receiver.drawPlaceholderRounded(c, receiver.getDisplayRadius(), Theme.headerPlaceholderColor());
      }
      receiver.draw(c);
    }
    if (factor > 0f) {
      final int saveCount = factor < 1f ? c.saveLayerAlpha(0f, 0f, width, height, Math.round(255f * factor)) : c.save();
      final float corner = Screen.dp(XGRAM_PHOTO_CORNER);
      xgramPhotoPath.rewind();
      xgramPhotoPath.addRoundRect(0f, -corner, width, height, corner, corner, android.graphics.Path.Direction.CW);
      c.clipPath(xgramPhotoPath);
      xgramPlacePhoto(true);
      if (receiver.needPlaceholder()) {
        c.drawRect(0f, 0f, width, height, Paints.fillingPaint(Theme.headerPlaceholderColor()));
      }
      receiver.draw(c);
      xgramDrawScrim(c, width, height);
      c.restoreToCount(saveCount);
    }
    xgramPlacePhoto(factor >= .5f); // what a tap, and the photo's own page, start from
  }

  /** Where the line under the name is with the header open. */
  private float xgramOpenSubtitleTop () {
    return calculateHeaderHeight(1f) - Screen.dp(18f) - (trimmedSubtitle != null ? trimmedSubtitle.getHeight() * XGRAM_SUBTITLE_SCALE : 0f);
  }

  /** Where the name is with the header open. */
  private float xgramOpenTitleTop () {
    return xgramOpenSubtitleTop() - Screen.dp(2f) - getTitleHeight();
  }

  private static final float XGRAM_SCRIM_FADE = 80f;
  private static final int XGRAM_SCRIM_STEPS = 32;

  private static float xgramSmooth (float t) {
    t = MathUtils.clamp(t);
    return t * t * (3f - 2f * t);
  }

  /**
   * Under the status bar and the buttons, and under the name, all of its lines: readable on a white photo too. One shade
   * for both: as two over each other they turned the photo gray half way.
   */
  private void xgramDrawScrim (@NonNull Canvas c, int width, int height) {
    if (height <= 0) {
      return;
    }
    final int titleTop = Math.round(MathUtils.fromTo(currentHeaderOffset + Screen.dp(6f), xgramOpenTitleTop(), xgramS()));
    final int iconsBottom = currentHeaderOffset + HeaderView.getSize(false) / 2 + Screen.dp(12f);
    if (xgramScrim == null || xgramScrimHeight != height || xgramScrimTitleTop != titleTop || xgramScrimIconsBottom != iconsBottom) {
      xgramScrimHeight = height;
      xgramScrimTitleTop = titleTop;
      xgramScrimIconsBottom = iconsBottom;
      final float fade = Screen.dp(XGRAM_SCRIM_FADE);
      final int[] scrim = new int[XGRAM_SCRIM_STEPS + 1], haze = new int[XGRAM_SCRIM_STEPS + 1];
      for (int i = 0; i <= XGRAM_SCRIM_STEPS; i++) {
        final float y = height * (float) i / XGRAM_SCRIM_STEPS;
        final float up = 1f - xgramSmooth((y - iconsBottom) / fade);
        final float top = up * MathUtils.fromTo(.58f, .42f, MathUtils.clamp(y / iconsBottom));
        final float bottom = y >= titleTop ? MathUtils.fromTo(.48f, .74f, MathUtils.clamp((y - titleTop) / Math.max(1f, height - titleTop))) : .48f * xgramSmooth(1f - (titleTop - y) / fade);
        scrim[i] = Color.argb(Math.round(255f * (xgramPhotoIconsWhite ? Math.max(top, bottom) : bottom)), 0, 0, 0);
        haze[i] = Color.argb(Math.round(255f * Math.min(1f, top * 1.15f)), 255, 255, 255);
      }
      xgramScrim = new android.graphics.LinearGradient(0f, 0f, 0f, height, scrim, null, android.graphics.Shader.TileMode.CLAMP);
      xgramHaze = xgramPhotoIconsWhite ? null : new android.graphics.LinearGradient(0f, 0f, 0f, height, haze, null, android.graphics.Shader.TileMode.CLAMP);
    }
    xgramScrimPaint.setShader(xgramScrim);
    c.drawRect(0f, 0f, width, height, xgramScrimPaint);
    if (xgramHaze != null) {
      xgramScrimPaint.setShader(xgramHaze);
      c.drawRect(0f, 0f, width, height, xgramScrimPaint);
    }
  }

  private void xgramPlacePhoto (boolean isAcross) {
    final int width = getMeasuredWidth();
    receiver.setDisplayFullSizeOnlyInFullScreen(true);
    receiver.forceFullScreen(isAcross, isAcross ? 1f : 0f);
    if (isAcross) {
      final int top = calculateHeaderHeight() / 2 - width / 2;
      receiver.setBounds(0, top, width, top + width);
    } else {
      final float radius = Screen.dp(getBaseAvatarRadiusDp()), centerY = currentHeaderOffset + HeaderView.getSize(false) / 2;
      float centerX = innerLeftMargin + Screen.dp(4f) + radius;
      if (Lang.rtl()) {
        centerX = width - centerX;
      }
      receiver.setBounds(Math.round(centerX - radius), Math.round(centerY - radius), Math.round(centerX + radius), Math.round(centerY + radius));
    }
  }

  /** XGram: draws this instead of the avatar (null for the avatar again). */
  public void xgramSetAvatarDrawable (@androidx.annotation.Nullable android.graphics.drawable.Drawable drawable) {
    if (this.xgramAvatarDrawable == drawable) {
      return;
    }
    int oldTextMaxWidth = getCheckTextMaxWidth();
    this.xgramAvatarDrawable = drawable;
    layoutTextsIfNeeded(oldTextMaxWidth); // the expand amount (so the text width) can change
    invalidate();
  }

  public void setNoExpand (boolean noExpand) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_NO_EXPAND, noExpand))) {
      if (noExpand) {
        setAvatarAllowanceFactor(0f);
      }
    }
  }

  public void setUseRedHighlight (boolean useRedHighlight) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_RED_HIGHLIGHT, useRedHighlight))) {
      layoutTitle();
      invalidate();
    }
  }

  private void updateTopShadow () {
    if (topShadow != null) {
      topShadow.setBounds(0, 0, getMeasuredWidth(), currentHeaderOffset + (int) ((float) HeaderView.getSize(false)) + Size.getHeaderPlayerSize());
    }
  }

  private int getBottomShadowSize () {
    return (int) ((float) ((Screen.dp(28f) + Screen.dp(5f) + getTitleHeight() + Screen.dp(8f)) + Screen.dp(14f)) * (1f / .9f));
    // return (int) ((float) Screen.dp(78f) + getMultiLineAddition());
  }

  private void updateBottomShadow () {
    if (bottomShadow != null) {
      bottomShadow.setBounds(0, 0, getMeasuredWidth(), getBottomShadowSize());
    }
  }

  private Drawable getTopShadow () {
    if (topShadow == null) {
      topShadow = ScrimUtil.makeCubicGradientScrimDrawable(0x77000000, 2, Gravity.TOP, false);
      updateTopShadow();
    }
    return topShadow;
  }

  private Drawable getBottomShadow () {
    if (bottomShadow == null) {
      bottomShadow = ScrimUtil.makeCubicGradientScrimDrawable(0x66000000, 2, Gravity.BOTTOM, false);
      updateBottomShadow();
    }
    return bottomShadow;
  }

  private void setCollapseAvatar (boolean collapse, boolean animated) {
    boolean curCollapse = avatarCollapseAnimator != null && avatarCollapseAnimator.getValue();
    if (curCollapse != collapse) {
      if (avatarCollapseAnimator == null) {
        avatarCollapseAnimator = new BoolAnimator(0, (id, factor, fraction, callee) -> {
          if (avatarCollapseFactor != factor) {
            int oldTextMaxWidth = getCheckTextMaxWidth();
            avatarCollapseFactor = factor;
            if (avatarExpandListener != null) {
              avatarExpandListener.onAvatarExpandFactorChanged(this, getAvatarExpandFactor(), true, avatarAllowanceFactor, avatarCollapseFactor);
            }
            layoutTextsIfNeeded(oldTextMaxWidth);
            invalidate();
          }
        }, AnimatorUtils.DECELERATE_INTERPOLATOR, 220l, false);
      }
      avatarCollapseAnimator.setValue(collapse, animated && avatarAllowanceFactor != 0f);
    }
  }

  private int currentHeaderOffset;

  @Override
  public void onHeaderOffsetChanged (HeaderView headerView, int newOffset) {
    if (this.currentHeaderOffset != newOffset) {
      this.currentHeaderOffset = newOffset;
      updateTopShadow();
      layoutReceiver();
      invalidate();
    }
  }

  @Override
  public void onEmojiUpdated (boolean isPackSwitch) {
    invalidate();
  }

  @Override
  public void checkRtl () {
    invalidate();
  }

  public void initWithController (ViewController<?> themeProvider, boolean addListener) {
    int colorId = themeProvider.getHeaderTextColorId();
    setTextColor(Theme.getColor(colorId));
    if (addListener) {
      themeProvider.addThemeTextColorListener(this, colorId);
      xgramTitleColorId = colorId;
      xgramTitleAtRest = titleColor;
    }
  }

  public void setNoStatus (boolean noStatus) {
    this.flags = BitwiseUtils.setFlag(flags, FLAG_NO_STATUS, noStatus);
  }

  public void setNeedArrow (boolean needArrow) {
    boolean prevNeedArrow = (flags & FLAG_NEED_ARROW) != 0;
    if (prevNeedArrow != needArrow) {
      if (needArrow && arrowDrawable == null) {
        arrowDrawable = Drawables.get(getResources(), R.drawable.round_keyboard_arrow_right_24);
      }
      this.flags = BitwiseUtils.setFlag(flags, FLAG_NEED_ARROW, needArrow);
      layoutTexts();
      invalidate();
    }
  }

  public void setPhotoOpenDisabled (boolean isDisabled) {
    this.flags = BitwiseUtils.setFlag(this.flags, FLAG_PHOTO_OPEN_DISABLED, isDisabled);
  }

  @Override
  public void performDestroy () {
    pause();
    TGLegacyManager.instance().removeEmojiListener(this);
  }

  public void pause () {
    if (status != null) {
      status.detachFromAnyChat();
    }
    if (receiver != null) {
      receiver.clear();
    }
  }

  // Public utils

  private boolean hasTrimmedText () {
    return xgramTitleStep != 0 || (trimmedTitle != null && trimmedTitle.isEllipsized()) || (trimmedSubtitle != null && trimmedSubtitle.isEllipsized());
  }

  private void setHadFullExpand () {
    int oldTextMaxWidth = getCheckTextMaxWidth();
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_HAD_FULL_EXPAND, true)) && layoutTextsIfNeeded(oldTextMaxWidth)) {
      invalidate();
    }
  }

  private boolean wouldCollapse (float scaleFactor) {
    int headerHeight = calculateHeaderHeight(scaleFactor);
    return
      (headerHeight <= currentHeaderOffset + Size.getHeaderPortraitSize() + Size.getHeaderDrawerSize()) ||
      (headerHeight - Screen.dp(58f) - (int) getMultiLineAddition()) < currentHeaderOffset + HeaderView.getSize(false) * .7f;
  }

  @Override
  public void setScaleFactor (float scaleFactor, float fromFactor, float toScaleFactor, boolean byScroll) {
    if (scaleFactor == 1f) {
      setHadFullExpand();
    }
    if (this.scaleFactor != scaleFactor) {
      int oldTextMaxWidth = getCheckTextMaxWidth();
      this.scaleFactor = scaleFactor;
      if (!BitwiseUtils.hasFlag(flags, FLAG_NO_EXPAND)) {
        if (!byScroll) {
          if (wouldCollapse(fromFactor) == wouldCollapse(toScaleFactor)) {
            setAvatarAllowanceFactor(1f);
            setCollapseAvatar(wouldCollapse(scaleFactor), false);
          } else if (scaleFactor == toScaleFactor || fromFactor == toScaleFactor) {
            setAvatarAllowanceFactor(1f);
            setCollapseAvatar(wouldCollapse(scaleFactor), false);
          } else if (fromFactor < toScaleFactor) {
            float allowance = (scaleFactor - fromFactor) / (toScaleFactor - fromFactor);
            setAvatarAllowanceFactor(allowance);
            setCollapseAvatar(wouldCollapse(toScaleFactor), false);
          } else {
            float allowance = (scaleFactor - toScaleFactor) / (fromFactor - toScaleFactor);
            setAvatarAllowanceFactor(allowance);
            setCollapseAvatar(wouldCollapse(fromFactor), false);
          }
        } else {
          setCollapseAvatar(wouldCollapse(scaleFactor), true);
        }
      }
      layoutTextsIfNeeded(oldTextMaxWidth);
      xgramUpdatePhoto(fromFactor, toScaleFactor, byScroll);
      invalidate();
    }
  }

  public interface AvatarFactorChangeListener {
    void onAvatarExpandFactorChanged (ComplexHeaderView headerView, float expandFactor, boolean byCollapse, float allowanceFactor, float collapseFactor);
  }

  private AvatarFactorChangeListener avatarExpandListener;

  public void setAvatarExpandListener (AvatarFactorChangeListener avatarExpandListener) {
    this.avatarExpandListener = avatarExpandListener;
  }

  public boolean isCollapsed () {
    return avatarCollapseAnimator != null && avatarCollapseAnimator.getValue();
  }

  private void setAvatarAllowanceFactor (float factor) {
    if (this.avatarAllowanceFactor != factor) {
      this.avatarAllowanceFactor = factor;
      if (avatarExpandListener != null) {
        avatarExpandListener.onAvatarExpandFactorChanged(this, getAvatarExpandFactor(), false, avatarAllowanceFactor, avatarCollapseFactor);
      }
      invalidate();
    }
  }

  public float getAvatarExpandFactor () {
    if (xgramAvatarDrawable == null && xgramPhotoAcross()) {
      return xgramPhotoFactor();
    }
    if (xgramAvatarDrawable != null || xgramCentered()) {
      return 0f; // XGram: a topic icon never grows into a full-width photo; Expressive design keeps a big round avatar
    }
    return avatarAllowanceFactor * (1f - avatarCollapseFactor);
  }

  private boolean setFlags (int flags) {
    if (this.flags != flags) {
      this.flags = flags;
      return true;
    }
    return false;
  }

  public void setShowMute (boolean showMute) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_SHOW_MUTE, showMute))) {
      if (xgramBellBelow()) {
        xgramAnimateBell(showMute);
        layoutTexts();
      } else {
        layoutTitle();
      }
      invalidate();
    }
  }

  // XGram: in a chat's bar the muted bell sits in front of the status ("(bell) seen 5 minutes ago") and the name has the
  // first line to itself; next to the call buttons the bell left it a few letters. The profile keeps it after the name.

  private static final float XGRAM_BELL_WIDTH = 15f, XGRAM_BELL_LEFT = 1f, XGRAM_BELL_HEIGHT = 11.5f;

  /** Where the bell's visible part is in its box, in pixels (each icon pack draws it elsewhere, most of them low), and for which box size. */
  private static float xgramGlyphLeft, xgramGlyphCenterY, xgramGlyphHeight;
  private static int xgramGlyphBox;

  private static void xgramMeasureBell (@NonNull Drawable drawable) {
    final int width = drawable.getMinimumWidth(), height = drawable.getMinimumHeight();
    if (xgramGlyphBox == width || width <= 0 || height <= 0) {
      return;
    }
    final android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888);
    Drawables.draw(new Canvas(bitmap), drawable, 0f, 0f, Paints.getPorterDuffPaint(0xff000000));
    final int[] pixels = new int[width * height];
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
    bitmap.recycle();
    int left = width, top = height, bottom = -1;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        if (Color.alpha(pixels[y * width + x]) > 64) {
          left = Math.min(left, x);
          top = Math.min(top, y);
          bottom = Math.max(bottom, y);
        }
      }
    }
    final boolean empty = bottom < 0;
    xgramGlyphLeft = empty ? 0f : left;
    xgramGlyphCenterY = empty ? height / 2f : (top + bottom + 1) / 2f;
    xgramGlyphHeight = empty ? height : bottom + 1 - top;
    xgramGlyphBox = width;
  }

  /** Draws the bell in the middle of the status line's digits and capitals (the middle of the whole line is lower). */
  private void xgramDrawBell (@NonNull Canvas c, float textLeft, float subtitleTop, int color, float alphaFactor) {
    final Drawable drawable = getSparseDrawable(R.drawable.deproko_baseline_notifications_off_24, 0);
    xgramMeasureBell(drawable);
    final android.text.TextPaint textPaint = xgramSubtitleStyleProvider().getTextPaint();
    final android.graphics.Rect digit = Paints.getRect();
    textPaint.getTextBounds("0", 0, 1, digit);
    final float centerY = (int) subtitleTop - textPaint.getFontMetricsInt().ascent + digit.exactCenterY();
    final float scale = Math.min(1f, Screen.dp(XGRAM_BELL_HEIGHT) / xgramGlyphHeight);
    final Paint paint = Paints.getPorterDuffPaint(color);
    final int alpha = paint.getAlpha();
    paint.setAlpha((int) ((float) alpha * alphaFactor));
    final int restore = Views.save(c);
    c.translate(textLeft + Screen.dp(XGRAM_BELL_LEFT), centerY);
    c.scale(scale, scale);
    xgramDrawIcon(c, drawable, -xgramGlyphLeft, -xgramGlyphCenterY, paint);
    Views.restore(c, restore);
    paint.setAlpha(alpha);
  }

  private @Nullable com.fahadali.xgram.appearance.XgramMotion.Value xgramBellF;

  private boolean xgramBellBelow () {
    return this instanceof ChatHeaderView && !StringUtils.isEmpty(subtitle);
  }

  private boolean xgramShowsBell () {
    return (flags & FLAG_SHOW_MUTE) != 0 && (flags & FLAG_IGNORE_MUTE) == 0;
  }

  /** What the bell takes of the status line. */
  private int xgramBellSpace () {
    return xgramBellBelow() && xgramShowsBell() ? Screen.dp(XGRAM_BELL_WIDTH) : 0;
  }

  /** 0..1: how much of the bell shows in the status line (in between only while the chat is muted or unmuted on screen). */
  private float xgramBellFactor () {
    if (!xgramBellBelow()) {
      return 0f;
    }
    if (xgramBellF != null && xgramBellF.isRunning()) {
      return com.fahadali.xgram.appearance.XgramMotion.clamp01(xgramBellF.getValue());
    }
    return xgramShowsBell() ? 1f : 0f;
  }

  private void xgramAnimateBell (boolean show) {
    if (!isAttachedToWindow() || getMeasuredWidth() == 0 || getVisibility() != View.VISIBLE || com.fahadali.xgram.appearance.XgramMotion.reduce()) {
      if (xgramBellF != null) {
        xgramBellF.cancel();
      }
      return;
    }
    if (xgramBellF == null) {
      xgramBellF = new com.fahadali.xgram.appearance.XgramMotion.Value(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_DEFAULT, 0f, (v, value, velocity) -> invalidate())
        .setEndListener(this::invalidate);
    }
    if (!xgramBellF.isRunning()) {
      xgramBellF.setValue(show ? 0f : 1f);
    }
    xgramBellF.animateTo(show ? 1f : 0f);
  }

  public void setShowVerify (boolean showVerify) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_SHOW_VERIFY, showVerify))) {
      layoutTitle();
      invalidate();
    }
  }

  public void setShowScam (boolean showScam) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_SHOW_SCAM, showScam))) {
      layoutTitle();
      invalidate();
    }
  }

  public void setShowFake (boolean showFake) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_SHOW_FAKE, showFake))) {
      layoutTitle();
      invalidate();
    }
  }

  public void setShowLock (boolean showLock) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_SHOW_LOCK, showLock))) {
      layoutTitle();
      invalidate();
    }
  }

  public boolean getShowMute () {
    return (flags & FLAG_SHOW_MUTE) != 0;
  }

  public void setText (@StringRes int titleResId, @StringRes int subtitleResId) {
    setText(Lang.getString(titleResId), Lang.getString(subtitleResId));
  }

  public void setText (String text, CharSequence subtext) {
    final String xgramPrevTitle = this.title, xgramPrevSubtitle = this.subtitle; // XGram M3E: subtitle crossfade
    final Text xgramPrevText = this.trimmedSubtitle, xgramPrevTextExpanded = this.trimmedSubtitleExpanded;
    this.title = text;
    this.subtitle = StringUtils.isEmpty(subtext) ? null : subtext.toString();
    TdApi.TextEntity[] entities = this.subtitle != null ? TD.toEntities(subtext, false) : null;
    this.subtitleEntities = entities != null ? TextEntity.valueOf(tdlib, this.subtitle, entities, null) : null;
    buildLayout();
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramOnSubtitleSet(xgramPrevTitle, xgramPrevSubtitle, xgramPrevText, xgramPrevTextExpanded);
    }
    invalidate();
  }

  // XGram M3E: a changed subtitle (same title, header on screen) crossfades: the old one fades out in place while the
  // new one fades in and rises a few dp, on the EFFECTS_DEFAULT spring (no rise with Reduce motion). Both texts are
  // laid out once on the change; frames only blend them. The connection line (xgramConnectionFactor) still covers both.

  private static final float XGRAM_SUBTITLE_RISE_DP = 6f;

  private @Nullable Text xgramOldSubtitle, xgramOldSubtitleExpanded;
  private @Nullable com.fahadali.xgram.appearance.XgramMotion.Value xgramSubtitleF;
  private boolean xgramSubtitleRise;

  private void xgramOnSubtitleSet (@Nullable String prevTitle, @Nullable String prevSubtitle, @Nullable Text prevText, @Nullable Text prevTextExpanded) {
    if (StringUtils.equalsOrBothEmpty(prevSubtitle, subtitle)) {
      return; // the same subtitle laid out again: a running crossfade carries on
    }
    if (!StringUtils.equalsOrBothEmpty(prevTitle, title) || !isAttachedToWindow() || getMeasuredWidth() == 0 || getVisibility() != View.VISIBLE) {
      xgramEndSubtitleCrossfade(); // another chat or page, or not on screen
      return;
    }
    if (xgramSubtitleF == null) {
      xgramSubtitleF = new com.fahadali.xgram.appearance.XgramMotion.Value(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_DEFAULT, 1f, (v, value, velocity) -> invalidate())
        .setThreshold(.002f)
        .setEndListener(this::xgramReleaseOldSubtitle);
    }
    if (!(xgramSubtitleF.isRunning() && xgramSubtitleF.getValue() < .5f)) {
      // The shown subtitle fades out. (Changed again early in a crossfade, the one before keeps fading out and only
      // the incoming text is swapped, so nothing on screen jumps.)
      xgramOldSubtitle = prevText;
      xgramOldSubtitleExpanded = prevTextExpanded;
      xgramSubtitleF.setValue(0f);
    }
    xgramSubtitleRise = !com.fahadali.xgram.appearance.XgramMotion.reduce();
    xgramSubtitleF.animateTo(1f);
  }

  private void xgramEndSubtitleCrossfade () {
    if (xgramSubtitleF != null) {
      xgramSubtitleF.setValue(1f);
    }
    xgramReleaseOldSubtitle();
  }

  private void xgramReleaseOldSubtitle () {
    xgramOldSubtitle = xgramOldSubtitleExpanded = null;
  }

  /** 0..1: how far the new subtitle has faded in (1 when nothing crossfades, always 1 with Expressive design off). */
  private float xgramSubtitleFactor () {
    return xgramSubtitleF != null ? com.fahadali.xgram.appearance.XgramMotion.clamp01(xgramSubtitleF.getValue()) : 1f;
  }

  /** Draws the outgoing subtitle where it was, at {@code alpha} (already times its fade-out). */
  private void xgramDrawOldSubtitle (@NonNull Canvas c, float left, float top, float alpha, float avatarExpandFactor, boolean centered, float centeredScale) {
    final Text old = xgramOldSubtitle;
    if (old == null || alpha <= 0f) {
      return;
    }
    if (centered) {
      c.save();
      c.translate(left, top);
      c.scale(centeredScale, centeredScale);
      xgramDrawText(c, old, 0, 0, alpha);
      c.restore();
    } else if (xgramOldSubtitleExpanded != null && avatarExpandFactor > 0f) {
      if (avatarExpandFactor < 1f) {
        xgramDrawText(c, old, (int) left, (int) top, alpha * (1f - avatarExpandFactor));
      }
      xgramDrawText(c, xgramOldSubtitleExpanded, (int) left, (int) top, alpha * avatarExpandFactor);
    } else {
      xgramDrawText(c, old, (int) left, (int) top, alpha);
    }
  }

  public void setEmojiStatus (TdApi.User user) {
    emojiStatusHelper.updateEmoji(tdlib, user, getTitleColorSet(), R.drawable.baseline_premium_star_16, 18);
    emojiStatusHelper.invalidateEmojiStatusReceiver(trimmedTitleExpanded, null);
    buildLayout();
    invalidate();
  }

  public void setExpandedSubtitle (CharSequence expandedSubtitleCs) {
    String expandedSubtitle = expandedSubtitleCs != null ? expandedSubtitleCs.toString() : null;
    if ((this.expandedSubtitle == null) != (expandedSubtitle == null) || (expandedSubtitle != null && !expandedSubtitle.equals(this.expandedSubtitle))) {
      this.expandedSubtitle = expandedSubtitle;
      layoutSubtext();
      invalidate();
    }
  }

  public void setTitle (String title) {
    setText(title, subtitle);
  }

  public void setSubtitle (CharSequence subtitle) {
    setText(title, subtitle);
  }

  private int innerLeftMargin, innerRightMargin, innerRightMarginStart = -1;

  private int getInnerRightMargin () {
    return !BitwiseUtils.hasFlag(flags, FLAG_HAD_FULL_EXPAND) && innerRightMarginStart != -1 ? innerRightMarginStart : innerRightMargin;
  }

  public void setInnerRightMarginStart (int rightMarginStart) {
    if (this.innerRightMarginStart != rightMarginStart) {
      int oldTextMaxWidth = getCheckTextMaxWidth();
      this.innerRightMarginStart = rightMarginStart;
      if (layoutTextsIfNeeded(oldTextMaxWidth)) {
        invalidate();
      }
    }
  }

  public void setInnerRightMargin (int rightMargin) {
    setInnerMargins(this.innerLeftMargin, rightMargin);
  }

  public void setInnerMargins (int leftMargin, int rightMargin) {
    if (this.innerLeftMargin != leftMargin) {
      this.innerLeftMargin = leftMargin;
      this.innerRightMargin = rightMargin;
      buildLayout();
    } else if (this.innerRightMargin != rightMargin) {
      int oldTextWidth = getCheckTextMaxWidth();
      this.innerRightMargin = rightMargin;
      if (layoutTextsIfNeeded(oldTextWidth)) {
        invalidate();
      }
    }
  }

  // Position calculation

  // Receiver utils

  private int calculateHeaderHeight () {
    return calculateHeaderHeight(scaleFactor);
  }

  private int calculateHeaderHeight (float scaleFactor) {
    return currentHeaderOffset + HeaderView.getSize(false) + (int) ((HeaderView.getBigSize(false) - HeaderView.getSize(false)) * scaleFactor);
  }

  private float calculateRealScaleFactor () {
    final int startY = Screen.dp(144f) - HeaderView.getSize(false);
    final int currentHeight = calculateHeaderHeight() - currentHeaderOffset - HeaderView.getSize(false);
    if (startY < currentHeight) {
      return 1f;
    }
    return (float) currentHeight / (float) startY;
  }

  // XGram: Material 3 Expressive. Pages whose header can reach the big size (profile, Settings) center a large
  // avatar with the name and subtitle under it (Google Contacts); the collapsed app bar uses Google Sans Flex.

  private static final float XGRAM_TITLE_SCALE = 24f / 22f, XGRAM_SUBTITLE_SCALE = 14f / 12f;

  // XGram M3E: the header row inside the long-press preview card (ForceTouchView): titleMedium name over a bodySmall
  // status, centred on the 40dp avatar of the 56dp row
  private static final float XGRAM_ROW_TITLE_TOP = 9f, XGRAM_ROW_SUBTITLE_TOP = 31f;
  private boolean xgramPreviewRow;

  /** XGram M3E: draws the name and the status in the preview card's header row styles. Set before the texts. */
  public void xgramSetPreviewRow (boolean previewRow) {
    if (this.xgramPreviewRow != previewRow) {
      this.xgramPreviewRow = previewRow;
      if (getMeasuredWidth() > 0) {
        buildLayout();
      }
    }
  }

  private boolean xgramCentered () {
    return xgramHasBigHeader() && !xgramPhotoAcross();
  }

  private boolean xgramHasBigHeader () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !(this instanceof ChatHeaderView) && parent != null &&
      parent.getMaximumHeaderHeight() >= Size.getHeaderBigPortraitSize(true);
  }

  /** XGram M3E: 0..1, how much a connection line (see ChatHeaderView) replaces the subtitle and the typing status. */
  protected float xgramConnectionFactor () {
    return 0f;
  }

  /** XGram M3E: draws the connection line in the subtitle's place; {@code subtitleTop} is the subtitle's top. */
  protected void xgramDrawConnection (@NonNull Canvas c, float left, float subtitleTop, float avatarExpandFactor, int maxWidth) { }

  /** 0 for the collapsed app bar, 1 for the fully expanded header. */
  private float xgramS () {
    return Math.max(0f, Math.min(1f, scaleFactor));
  }

  /**
   * How far the photo is on its way to the middle, and the texts to the side: later than the header grows. On straight
   * lines the photo ran over the name half way. Now the name goes down beside it first, and is below it from there on.
   */
  private float xgramMoveF () {
    final float t = (xgramS() - .26f) / .74f;
    return t <= 0f ? 0f : (float) Math.pow(t, 1.25);
  }

  private boolean xgramWide () {
    return xgramCentered() && xgramS() >= .5f;
  }

  private int xgramWideTextWidth (float scale) {
    return Math.max(0, (int) ((getMeasuredWidth() - Screen.dp(48f)) / scale));
  }

  /**
   * XGram: the other layout of a text that the collapsed bar cuts and the expanded header has room for: the bar's while
   * the header is the wide one ({@link #xgramWide}), and the other way round. Null when both show the same text. Half
   * way they used to be swapped in one frame: a long name jumped sideways and lost its end.
   */
  private @Nullable Text xgramOtherTitle, xgramOtherSubtitle;

  /** 0: the collapsed bar's layout of the texts, 1: the wide one. Around where xgramWide() turns, so nothing shows then. */
  private float xgramWideF () {
    final float f = MathUtils.clamp((xgramS() - .3f) / .4f);
    return f * f * (3f - 2f * f);
  }

  /** The width that {@code current} takes now, between its two layouts. */
  private float xgramTextWidth (@NonNull Text current, @Nullable Text other) {
    if (other == null) {
      return current.getWidth();
    }
    final boolean wide = xgramWide();
    return MathUtils.fromTo((wide ? other : current).getWidth(), (wide ? current : other).getWidth(), xgramWideF());
  }

  /** Draws both layouts from the same start: what they share stays opaque, only the end of the line changes. */
  /** XGram: the canvas is mirrored while the texts are drawn (right to left). */
  protected boolean xgramFlipped;

  protected final void xgramDrawText (@NonNull Canvas c, @NonNull Text text, int x, int y, float alpha) {
    final boolean isTitle = xgramFlipped && (text == trimmedTitle || text == xgramOtherTitle);
    final int saveCount = com.fahadali.xgram.appearance.XgramRtl.unflip(c, xgramFlipped, x, text.getWidth() + (isTitle || text == trimmedTitleExpanded ? getTextOffsetLeft() : 0));
    if (isTitle) {
      // The room for the lock and the badges is on the line's left then (TextPart.makeX), but it is counted already
      x -= getTextOffsetLeft() * 2 + getTextOffsetRight();
    }
    text.draw(c, x, y, null, alpha);
    com.fahadali.xgram.appearance.XgramRtl.restore(c, saveCount);
  }

  private void xgramDrawIcon (@NonNull Canvas c, @NonNull Drawable drawable, float x, float y, @Nullable Paint paint) {
    final int saveCount = com.fahadali.xgram.appearance.XgramRtl.unflip(c, xgramFlipped, x, drawable.getMinimumWidth());
    Drawables.draw(c, drawable, x, y, paint);
    com.fahadali.xgram.appearance.XgramRtl.restore(c, saveCount);
  }

  private void xgramDrawStatus (@NonNull Canvas c, int x, int y, float alpha, float scale) {
    final int saveCount = com.fahadali.xgram.appearance.XgramRtl.unflip(c, xgramFlipped, x, emojiStatusHelper.getWidth() * scale);
    emojiStatusHelper.draw(c, x, y, alpha, scale);
    com.fahadali.xgram.appearance.XgramRtl.restore(c, saveCount);
  }

  private void xgramMirror (@NonNull RectF rect, int viewWidth) {
    if (xgramFlipped) {
      rect.set(viewWidth - rect.right, rect.top, viewWidth - rect.left, rect.bottom);
    }
  }

  private void xgramDrawBoth (@NonNull Canvas c, @NonNull Text current, @NonNull Text other, float alpha) {
    final boolean wide = xgramWide();
    final float f = xgramWideF();
    final float narrowAlpha = Math.min(1f, 2f * (1f - f)), wideAlpha = Math.min(1f, 2f * f);
    if (narrowAlpha > 0f) {
      xgramDrawText(c, wide ? other : current, 0, 0, alpha * narrowAlpha);
    }
    if (wideAlpha > 0f) {
      xgramDrawText(c, wide ? current : other, 0, 0, alpha * wideAlpha);
    }
  }

  private Text xgramBuildTitle (int maxWidth) {
    return xgramBuildTitle(maxWidth, 0);
  }

  // XGram: a name too long for a chat's bar gets smaller in two steps (22, 20, 18; 18, 17, 16 in the classic design)
  // before it is cut
  private static final int XGRAM_TITLE_STEPS = 2;
  private int xgramTitleStep;
  private float xgramTitleDy; // keeps the smaller name in the middle of its line

  private Text xgramBuildTitle (int maxWidth, int step) {
    return new Text.Builder(title, maxWidth - additionalTextEndPadding, xgramTitleStyleProvider(step), getTitleColorSet())
      .lineWidthProvider((lineIndex, y, defaultMaxWidth, lineHeight) -> defaultMaxWidth - getTextOffsetLeft() - getTextOffsetRight())
      .lineMarginProvider((lineIndex, y, defaultMaxWidth, lineHeight) -> lineIndex == 0 ? getTextOffsetLeft() : 0)
      .singleLine()
      .clipTextArea()
      .allBold()
      .build();
  }

  private void layoutReceiver () {
    if (xgramAvatarDrawable == null && xgramPhotoAcross()) {
      xgramPlacePhoto(xgramPhotoFactor() >= .5f);
      return;
    }
    if (xgramCentered()) {
      float s = xgramMoveF();
      float collapsedRadius = Screen.dp(getBaseAvatarRadiusDp());
      float collapsedX = innerLeftMargin + Screen.dp(4f) + collapsedRadius;
      float collapsedY = currentHeaderOffset + HeaderView.getSize(false) / 2;
      float radius = MathUtils.fromTo(collapsedRadius, Screen.dp(52f), s);
      float centerX = MathUtils.fromTo(collapsedX, getMeasuredWidth() / 2f, s);
      float centerY = MathUtils.fromTo(collapsedY, currentHeaderOffset + Screen.dp(108f), s);
      if (Lang.rtl()) {
        centerX = getMeasuredWidth() - centerX; // XGram
      }
      receiver.setDisplayFullSizeOnlyInFullScreen(false);
      receiver.forceFullScreen(false, 0f);
      receiver.setBounds(Math.round(centerX - radius), Math.round(centerY - radius), Math.round(centerX + radius), Math.round(centerY + radius));
      return;
    }
    float baseRadius = Screen.dp(getBaseAvatarRadiusDp());
    float baseCenterX = innerLeftMargin + Screen.dp(4f) + baseRadius;
    float baseCenterY = currentHeaderOffset + HeaderView.getSize(false) / 2;

    float scaleFactor = calculateRealScaleFactor();

    if (scaleFactor != 0f) {
      baseCenterX += -Screen.dp(33f) * scaleFactor;
      baseCenterY += Screen.dp(64f) * scaleFactor;
      baseRadius += Screen.dp(10f) * scaleFactor;
    }

    float expandFactor = getAvatarExpandFactor();
    int viewCenterX = getMeasuredWidth() / 2;
    int viewCenterY = currentHeaderOffset + (calculateHeaderHeight() - currentHeaderOffset) / 2;
    // avatarReceiver.setRadius(Math.round(baseRadius * (1f - expandFactor)));
    receiver.forceFullScreen(expandFactor != 0f, expandFactor);

    baseRadius += (viewCenterX - baseRadius) * expandFactor;
    baseCenterX += (viewCenterX - baseCenterX) * expandFactor;
    baseCenterY += (viewCenterY - baseCenterY) * expandFactor;
    if (Lang.rtl()) {
      baseCenterX = getMeasuredWidth() - baseCenterX; // XGram
    }
    receiver.setBounds(Math.round(baseCenterX - baseRadius), Math.round(baseCenterY - baseRadius), Math.round(baseCenterX + baseRadius), Math.round(baseCenterY + baseRadius));
  }

  // Private utils

  public void setIgnoreCustomHeight () {
    this.flags |= FLAG_IGNORE_CUSTOM_HEIGHT;
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    buildLayout();
  }

  @Override
  protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    if (changed) {
      buildLayout();
    }
  }

  // Layout utils

  private static int getMutePadding () {
    return Screen.dp(1f);
  }

  private void buildLayout () {
    xgramCheckAcross();
    updateTopShadow();
    updateBottomShadow();
    layoutReceiver();
    layoutTexts();
    invalidate();
  }

  private int getCheckTextMaxWidth () {
    return getCurrentScaledTextMaxWidth();
  }

  private boolean layoutTextsIfNeeded (int oldTextMaxWidth) {
    int newTextMaxWidth = getCheckTextMaxWidth();
    if (newTextMaxWidth < oldTextMaxWidth || (newTextMaxWidth > oldTextMaxWidth && hasTrimmedText())) {
      layoutTexts();
      return true;
    }
    return false;
  }

  private void layoutTexts () {
    layoutTitle();
    layoutSubtext();
    layoutChatAction();
  }

  private int getBaseTextMaxWidth () {
    return Math.max(0, getMeasuredWidth() - (innerLeftMargin + getInnerRightMargin()) - Screen.dp(4f) - Screen.dp(getBaseAvatarRadiusDp()) * 2 - Screen.dp(9f));
  }

  private int getScaledTextMaxWidth () {
    return (int) ((float) (getBaseTextMaxWidth() + Screen.dp(11f) + getInnerRightMargin()) / 1.1f);
  }

  private int getCurrentScaledTextMaxWidth () {
    // return getBaseTextMaxWidth() + (int) Math.ceil((float) (getScaledTextMaxWidth() - getBaseTextMaxWidth()) * scaleFactor);
    if (xgramWide()) {
      return xgramWideTextWidth(XGRAM_TITLE_SCALE); // XGram: the centered title has the full width
    }
    return xgramNarrowTextWidth();
  }

  private int xgramNarrowTextWidth () {
    return Math.min(getBaseTextMaxWidth(), getScaledTextMaxWidth());
  }

  private int getExpandedMaxTextWidth () {
    return (int) ((float) (getMeasuredWidth() - Screen.dp(xgramPhotoAcross() ? XGRAM_PHOTO_SIDE : 11f) * 2) / avatarTextScale) - (BitwiseUtils.hasFlag(flags, FLAG_SHOW_VERIFY) ? Screen.dp(20f) : 0);
  }

  /*private int calculateTextMaxWidth (boolean allowScale) {
    float avatarExpandFactor = getAvatarExpandFactor();
    int baseMaxTextWidth = getMeasuredWidth() - (innerLeftMargin + innerRightMargin) - Screen.dp(4f) - Screen.dp(getBaseAvatarRadiusDp()) * 2 - Screen.dp(9f);
    if (scaleFactor != 0f) {
      baseMaxTextWidth += (Screen.dp(11f) + innerRightMargin) * scaleFactor;
    }
    if (avatarExpandFactor != 0f) {
      baseMaxTextWidth += (getExpandedMaxTextWidth() - baseMaxTextWidth) * avatarExpandFactor;
    }
    if (allowScale) {
      float textScaleFactor = U.fromTo(1f + scaleFactor * .1f, avatarTextScale, avatarExpandFactor);
      if (textScaleFactor != 1f) {
        baseMaxTextWidth = (int) Math.ceil((float) baseMaxTextWidth / textScaleFactor);
      }
    }
    return Math.max(0, baseMaxTextWidth);
  }*/

  private static final float DEFAULT_AVATAR_TEXT_SCALE = 1.3f;
  private float avatarTextScale = DEFAULT_AVATAR_TEXT_SCALE;
  private int additionalTextEndPadding;

  private void layoutTitle () {
    xgramOtherTitle = null;
    xgramTitleStep = 0;
    xgramTitleDy = 0f;
    if (StringUtils.isEmpty(title)) {
      trimmedTitle = trimmedTitleExpanded = null;
    } else {
      final boolean showScam = (flags & FLAG_SHOW_SCAM) != 0;
      final boolean showFake = (flags & FLAG_SHOW_FAKE) != 0;

      if (showFake || showScam) {
        additionalTextEndPadding = getOutlinedWidth(Lang.getString(showFake ? R.string.FakeMark : R.string.ScamMark));
      } else {
        additionalTextEndPadding = 0;
      }

      if (emojiStatusHelper.needDrawEmojiStatus()) {
        additionalTextEndPadding += emojiStatusHelper.getWidth();
      }

      avatarTextScale = DEFAULT_AVATAR_TEXT_SCALE;
      trimmedTitle = xgramBuildTitle(getCurrentScaledTextMaxWidth());
      if (this instanceof ChatHeaderView && trimmedTitle.isEllipsized() && getCurrentScaledTextMaxWidth() > 0) {
        final int fullLineHeight = trimmedTitle.getLineHeight(false);
        while (xgramTitleStep < XGRAM_TITLE_STEPS && trimmedTitle.isEllipsized()) {
          trimmedTitle = xgramBuildTitle(getCurrentScaledTextMaxWidth(), ++xgramTitleStep);
        }
        xgramTitleDy = (fullLineHeight - trimmedTitle.getLineHeight(false)) / 2f;
      }
      if (xgramCentered()) { // XGram: see xgramOtherTitle
        if (xgramWide()) {
          final Text narrow = xgramBuildTitle(xgramNarrowTextWidth());
          xgramOtherTitle = narrow.isEllipsized() ? narrow : null;
        } else if (trimmedTitle.isEllipsized()) {
          xgramOtherTitle = xgramBuildTitle(xgramWideTextWidth(XGRAM_TITLE_SCALE));
        }
      }
      trimmedTitleExpanded = null;
      if (trimmedTitle.isEllipsized()) {
        int maxLineCount = 2;
        do {
          trimmedTitleExpanded = new Text.Builder(title, getExpandedMaxTextWidth() - additionalTextEndPadding, xgramTitleStyleProvider(), getTitleColorSet())
            .lineMarginProvider((lineIndex, y, defaultMaxWidth, lineHeight) -> lineIndex == 0 ? getTextOffsetLeft() : 0)
            .maxLineCount(maxLineCount)
            .clipTextArea()
            .allBold()
            .build();
          if (!trimmedTitleExpanded.isEllipsized()) {
            break;
          }
          if (maxLineCount == 2) {
            maxLineCount++;
          }
          avatarTextScale -= .05f;
        } while (true);
      }
      updateBottomShadow();
    }
  }

  private void layoutSubtext () {
    xgramOtherSubtitle = null;
    if (StringUtils.isEmpty(subtitle)) {
      trimmedSubtitle = trimmedSubtitleExpanded = null;
    } else {
      TextColorSet colorSet = this::getSubtitleColor;
      trimmedSubtitle = new Text.Builder(subtitle, xgramWide() ? xgramWideTextWidth(XGRAM_SUBTITLE_SCALE) : Math.max(0, getCurrentScaledTextMaxWidth() - xgramBellSpace()), xgramSubtitleStyleProvider(), colorSet)
        .singleLine()
        .entities(subtitleEntities, null)
        .build();
      if (xgramCentered() && (xgramWide() || trimmedSubtitle.isEllipsized())) { // XGram: see xgramOtherTitle
        final Text other = new Text.Builder(subtitle, xgramWide() ? xgramNarrowTextWidth() : xgramWideTextWidth(XGRAM_SUBTITLE_SCALE), xgramSubtitleStyleProvider(), colorSet)
          .singleLine()
          .entities(subtitleEntities, null)
          .build();
        xgramOtherSubtitle = !xgramWide() || other.isEllipsized() ? other : null;
      }
      if (trimmedSubtitle.isEllipsized() || (expandedSubtitle != null && !expandedSubtitle.equals(subtitle))) {
        trimmedSubtitleExpanded = new Text.Builder(expandedSubtitle != null ? expandedSubtitle : subtitle, getExpandedMaxTextWidth(), xgramSubtitleStyleProvider(), colorSet)
          .singleLine()
          .entities(expandedSubtitle != null ? null /*TODO*/ : subtitleEntities, null)
          .build();
      } else {
        trimmedSubtitleExpanded = null;
      }
    }
  }

  /** XGram: Google Sans Flex titleLarge (22, weight 500) with Expressive design, Telegram X's 18dp bold otherwise. */
  private org.thunderdog.challegram.util.text.TextStyleProvider xgramTitleStyleProvider () {
    return xgramTitleStyleProvider(0);
  }

  private org.thunderdog.challegram.util.text.TextStyleProvider xgramTitleStyleProvider (int step) {
    if (xgramPreviewRow && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramM3Profile.flexProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_TITLE_M, false, com.fahadali.xgram.appearance.XgramExpressive.textSizeSp(com.fahadali.xgram.appearance.XgramExpressive.TS_TITLE_M));
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramM3Profile.flexProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_TITLE_L, true, 22f - 2f * step);
    }
    return Paints.robotoStyleProvider(18 - step);
  }

  /** XGram: labelMedium (12) with Expressive design. */
  private org.thunderdog.challegram.util.text.TextStyleProvider xgramSubtitleStyleProvider () {
    if (xgramPreviewRow && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramM3Profile.flexTextProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_BODY_S, com.fahadali.xgram.appearance.XgramExpressive.textSizeSp(com.fahadali.xgram.appearance.XgramExpressive.TS_BODY_S));
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramM3Profile.flexTextProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_LABEL_M, 12f);
    }
    return Paints.robotoStyleProvider(14);
  }

  private TextColorSet getTitleColorSet () {
    return new TextColorSet() {
      @Override
      public int defaultTextColor () {
        return getTitleColor();
      }

      @Override
      public long mediaTextComplexColor () {
        if (getAvatarExpandFactor() == 1f) {
          return Theme.newComplexColor(true, ColorId.white);
        } else {
          return Theme.newComplexColor(false, getTitleColor());
        }
      }
    };
  }

  private int getTypingColor () {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY);
    }
    float darkness = Theme.getDarkFactor();
    if (darkness == 0f) {
      if (this instanceof ChatHeaderView) {
        return Theme.headerTextColor();
      } else {
        return ColorUtils.color(0xff, (subtitleColor & 0x00ffffff));
      }
    } else if (darkness == 1f) {
      return Theme.chatListActionColor();
    } else {
      return ColorUtils.fromToArgb(this instanceof ChatHeaderView ? Theme.headerTextColor() : ColorUtils.color(0xff, (subtitleColor & 0x00ffffff)), Theme.chatListActionColor(), darkness);
    }
  }

  @Override
  public final void prepareColorChangers (int fromColor, int toColor) { }

  public static int subtitleColor (int headerColor) {
    return ColorUtils.alphaColor(Theme.getSubtitleAlpha(), headerColor);
  }

  private int titleColor = Color.WHITE, subtitleColor = ColorUtils.alphaColor(Theme.getSubtitleAlpha(), Color.WHITE);

  @Override
  public final void setTextColor (int textColor) {
    titleColor = textColor;
    if (xgramTitleColorId != 0 && textColor == Theme.getColor(xgramTitleColorId)) {
      xgramTitleAtRest = textColor; // XGram
    }
    subtitleColor = subtitleColor(textColor);
    invalidate();
  }

  public void setTextColors (int textColor, int subtitleColor) {
    this.titleColor = textColor;
    this.subtitleColor = subtitleColor;
    invalidate();
  }

  private float muteFadeFactor;

  public void setMuteFadeFactor (float factor) {
    if (this.muteFadeFactor != factor) {
      this.muteFadeFactor = factor;
      if (BitwiseUtils.hasFlag(flags, FLAG_SHOW_MUTE) && !BitwiseUtils.hasFlag(flags, FLAG_IGNORE_MUTE)) {
        invalidate();
      }
    }
  }

  // Drawing

  private static final int LOCK_ICON = R.drawable.deproko_baseline_lock_24;

  private int getTextOffsetLeft () {
    return (flags & FLAG_SHOW_LOCK) != 0 ? Screen.dp(16f) : 0;
  }

  public static float getBaseAvatarRadiusDp () {
    return 20.5f;
  }

  public void setIgnoreMute (boolean ignoreMute) {
    if (setFlags(BitwiseUtils.setFlag(flags, FLAG_IGNORE_MUTE, ignoreMute)) && BitwiseUtils.hasFlag(flags, FLAG_SHOW_MUTE)) {
      layoutTexts();
      invalidate();
    }
  }

  private int getTextOffsetRight () {
    int right = 0;
    if ((flags & FLAG_SHOW_VERIFY) != 0) {
      right += Screen.dp(20f);
    }
    if (xgramShowsBell() && !xgramBellBelow()) {
      right += getMutePadding() + Icons.getChatMuteDrawableWidth();
    }
    return right;
  }

  public MediaViewThumbLocation getThumbLocation () {
    MediaViewThumbLocation location = new MediaViewThumbLocation();
    location.set(receiver.getLeft(), receiver.getTop(), receiver.getRight(), receiver.getBottom());
    location.setClip(0, Math.max(-receiver.getTop(), 0), 0, Math.max(0, receiver.getBottom() - calculateHeaderHeight()));
    float radius = receiver.getDisplayRadius();
    location.setColorId(ColorId.headerBackground);
    location.setRoundings(radius, radius, radius, radius);
    return location;
  }

  private static final float VERIFY_ALPHA = .7f;

  private static float invert (float x, int viewWidth, float itemWidth) {
    return Lang.rtl() ? viewWidth - x - itemWidth : x;
  }

  private float getMultiLineAddition () {
    return (trimmedTitleExpanded != null && trimmedTitle != null ? (trimmedTitleExpanded.getHeight() - trimmedTitle.getHeight()) * avatarTextScale : 0);
  }

  private int getTitleHeight () {
    return (int) ((float) (trimmedTitleExpanded != null ? trimmedTitleExpanded.getHeight() : trimmedTitle != null ? trimmedTitle.getHeight() : 0) * avatarTextScale);
  }

  // XGram: the header's own text color, read when it is drawn: a page that was between the two panes while the phone turned
  // dark never heard of it, and its name stayed dark on dark. Not while a transition blends it (the color isn't the one it
  // rests on). 0: the owner sets the color
  private int xgramTitleColorId, xgramTitleAtRest;

  private boolean xgramTitleRests () {
    return xgramTitleColorId != 0 && titleColor == xgramTitleAtRest;
  }

  private int getTitleColor () {
    return ColorUtils.fromToArgb(xgramTitleRests() ? Theme.getColor(xgramTitleColorId) : this.titleColor, Color.WHITE, getAvatarExpandFactor());
  }

  private int getSubtitleColor () {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return ColorUtils.fromToArgb(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT), ColorUtils.alphaColor(Theme.getSubtitleAlpha(), Color.WHITE), getAvatarExpandFactor());
    }
    return ColorUtils.fromToArgb(xgramTitleRests() ? subtitleColor(Theme.getColor(xgramTitleColorId)) : this.subtitleColor, ColorUtils.alphaColor(Theme.getSubtitleAlpha(), Color.WHITE), getAvatarExpandFactor());
  }

  @Override
  @SuppressWarnings("deprecation")
  protected void onDraw (@NonNull Canvas c) {
    TdlibStatusManager.ChatState state = (flags & FLAG_NO_STATUS) != 0 ? null : status.drawingState();
    float statusVisibility = state != null ? state.visibility() : 0f;
    float textAlpha = 1f - statusVisibility;
    int dy = (int) (Screen.dp(12f) * statusVisibility);
    final float xgramConnKeep = 1f - xgramConnectionFactor(); // XGram M3E: the connection line replaces subtitle and typing
    final float xgramSubIn = xgramSubtitleFactor(); // XGram M3E: subtitle crossfade, 1 when none runs
    final int xgramSubRise = xgramSubIn < 1f && xgramSubtitleRise ? Math.round(Screen.dp(XGRAM_SUBTITLE_RISE_DP) * (1f - xgramSubIn)) : 0;
    int viewWidth = getMeasuredWidth();
    final boolean xgramAcross = xgramAvatarDrawable == null && xgramPhotoAcross();
    // XGram: with the photo across the header the texts go with the finger, only the photo fades by itself
    float avatarExpandFactor = xgramAcross ? xgramS() : getAvatarExpandFactor();

    final int saveCount = Views.save(c);
    try {
      c.clipRect(0, 0, getMeasuredWidth(), calculateHeaderHeight());

      final boolean showLock = (flags & FLAG_SHOW_LOCK) != 0;
      final boolean showMute = xgramShowsBell() && !xgramBellBelow(); // XGram: a chat's bar has it in the status line
      final float xgramBell = xgramBellFactor() * (1f - avatarExpandFactor);
      final int xgramBellDx = Math.round(Screen.dp(XGRAM_BELL_WIDTH) * xgramBell); // moves the status line over
      final boolean showVerify = (flags & FLAG_SHOW_VERIFY) != 0;
      final boolean showArrow = (flags & FLAG_NEED_ARROW) != 0;
      final boolean showScam = (flags & FLAG_SHOW_SCAM) != 0;
      final boolean showFake = (flags & FLAG_SHOW_FAKE) != 0;

      final int titleColor = getTitleColor();
      final int subtitleColor = getSubtitleColor();
      final float scaleFactor = calculateRealScaleFactor();
      final boolean xgramM3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      final boolean xgramCentered = xgramM3 && xgramCentered();
      final float xgramS = xgramS();
      final float textScaleFactor = xgramCentered ? MathUtils.fromTo(1f, XGRAM_TITLE_SCALE, xgramS) : MathUtils.fromTo(1f + scaleFactor * .1f, avatarTextScale, avatarExpandFactor);

      layoutReceiver();
      if (xgramHero && xgramM3 && !xgramAcross) {
        com.fahadali.xgram.appearance.XgramSettingsHomeIcons.drawHero(c, viewWidth, xgramS * (1f - avatarExpandFactor), Lang.rtl());
      }
      if (xgramAvatarDrawable != null) {
        // XGram: a forum topic's icon in its profile.
        xgramAvatarDrawable.setBounds(receiver.getLeft(), receiver.getTop(), receiver.getRight(), receiver.getBottom());
        xgramAvatarDrawable.draw(c);
      } else if (xgramAcross) {
        xgramDrawPhotoAcross(c, xgramPhotoFactor());
      } else {
        if (receiver.needPlaceholder()) {
          receiver.drawPlaceholderRounded(c, receiver.getDisplayRadius(), Theme.headerPlaceholderColor());
        }
        receiver.draw(c);
      }
      if (avatarExpandFactor > 0f && receiver.getRequestedPlaceholder() == null && !xgramAcross) {
        getTopShadow().setAlpha((int) (255f * .8f * avatarExpandFactor));
        getTopShadow().draw(c);
      }
      if (avatarExpandFactor > 0f && receiver.getRequestedPlaceholder() == null && !xgramM3) { // XGram: no shadows in Expressive design
        c.save();
        int headerHeight = calculateHeaderHeight();
        int shadowTop = headerHeight - getBottomShadowSize();
        // c.clipRect(0, Math.max(shadowTop, getTopShadow().getBounds().bottom), getMeasuredWidth(), headerHeight);
        c.translate(0, Math.max(shadowTop, getTopShadow().getBounds().bottom - Screen.dp(28f)));
        getBottomShadow().setAlpha((int) (255f * .8f * avatarExpandFactor));
        getBottomShadow().draw(c);
        c.restore();
      }

      // XGram: the texts and icons are placed from the left as before, on a canvas that is mirrored for Urdu, Arabic,
      // Persian and Hebrew; each of them is turned back on its spot (XgramRtl). It ends with the canvas restored below
      xgramFlipped = com.fahadali.xgram.appearance.XgramRtl.flip(c, viewWidth);

      float baseTextLeft = innerLeftMargin + Screen.dp(4f) + Screen.dp(getBaseAvatarRadiusDp()) * 2 + Screen.dp(9f);
      float baseTitleTop = currentHeaderOffset + Screen.dp(xgramM3 ? (xgramPreviewRow ? XGRAM_ROW_TITLE_TOP : 6f) : 7f);
      float baseSubtitleTop = currentHeaderOffset + Screen.dp(xgramM3 ? (xgramPreviewRow ? XGRAM_ROW_SUBTITLE_TOP : 34f) : 30f);
      final float xgramCollapsedTextLeft = baseTextLeft;
      float xgramSubtitleLeft = baseTextLeft, xgramSubtitleScale = 1f;
      if (xgramCentered) {
        // XGram: avatar, title (22 to 24) and subtitle (12 to 14) move to the center as the header expands.
        final int viewW = getMeasuredWidth();
        // the whole block is centred: the lock before the title (its line margin), the title, the emoji status after a
        // 6dp gap (its width is in additionalTextEndPadding, with a scam / fake mark's), the verify and mute icons
        float titleBlock = trimmedTitle != null ? (xgramTextWidth(trimmedTitle, xgramOtherTitle) + getTextOffsetLeft() + getTextOffsetRight() + additionalTextEndPadding +
          (emojiStatusHelper.needDrawEmojiStatus() ? Screen.dp(6f) : 0)) * textScaleFactor : 0f;
        final float xgramMove = xgramMoveF();
        baseTextLeft = MathUtils.fromTo(xgramCollapsedTextLeft, (viewW - titleBlock) / 2f, xgramMove);
        baseTitleTop = MathUtils.fromTo(baseTitleTop, currentHeaderOffset + Screen.dp(168f), xgramS);
        xgramSubtitleScale = MathUtils.fromTo(1f, XGRAM_SUBTITLE_SCALE, xgramS);
        float subtitleWidth = trimmedSubtitle != null ? xgramTextWidth(trimmedSubtitle, xgramOtherSubtitle) * xgramSubtitleScale : 0f;
        xgramSubtitleLeft = MathUtils.fromTo(xgramCollapsedTextLeft, (viewW - subtitleWidth) / 2f, xgramMove);
        baseSubtitleTop = MathUtils.fromTo(baseSubtitleTop, currentHeaderOffset + Screen.dp(202f), xgramS);
      } else if (xgramAcross) {
        // XGram: to the photo's lower left, on straight lines to where they are with the header open
        xgramSubtitleScale = MathUtils.fromTo(1f, XGRAM_SUBTITLE_SCALE, xgramS);
        baseTextLeft = xgramSubtitleLeft = MathUtils.fromTo(baseTextLeft, Screen.dp(XGRAM_PHOTO_SIDE), xgramS);
        baseTitleTop = MathUtils.fromTo(baseTitleTop, xgramOpenTitleTop(), xgramS);
        baseSubtitleTop = MathUtils.fromTo(baseSubtitleTop, xgramOpenSubtitleTop(), xgramS);
      } else if (scaleFactor != 0f) {
        baseTextLeft += -Screen.dp(11f) * scaleFactor;
        baseTitleTop += Screen.dp(62f) * scaleFactor;
        baseSubtitleTop += Screen.dp(68f) * scaleFactor;
      }
      baseTitleTop += xgramTitleDy;
      if (avatarExpandFactor != 0f && !xgramAcross) {
        baseTextLeft += (Screen.dp(11f) - baseTextLeft) * avatarExpandFactor;


        // baseTitleTop += ((calculateHeaderHeight() - Screen.dp(28f) - (trimmedTitleExpanded != null ? trimmedTitleExpanded.getHeight() + trimmedTitleExpanded.getLineHeight(false) : trimmedTitle != null ? trimmedTitle.getHeight() + trimmedTitle.getLineHeight(false) : 0) * avatarTextScale) + (trimmedSubtitleExpanded != null ? trimmedSubtitleExpanded.getHeight() : trimmedTitle != null ? trimmedTitle.getHeight() : 0) - baseTitleTop) * avatarExpandFactor;
        baseTitleTop += ((calculateHeaderHeight() - Screen.dp(28f) - Screen.dp(5f) - getTitleHeight()) - baseTitleTop) * avatarExpandFactor;
        baseSubtitleTop += ((calculateHeaderHeight() - Screen.dp(28f)) - baseSubtitleTop) * avatarExpandFactor;
      }

      if (trimmedTitle != null) {
        c.save();
        c.translate(baseTextLeft, baseTitleTop);
        c.scale(textScaleFactor, textScaleFactor);

        // c.drawRect(0, 0, calculateTextMaxWidth(true), trimmedTitle.getHeight(), Paints.fillingPaint(0xffff0000));

        if (showLock) {
          Drawable drawable = getSparseDrawable(LOCK_ICON, 0);
          xgramDrawIcon(c, drawable, -Screen.dp(5f), trimmedTitle.getHeight() / 2 - drawable.getMinimumHeight() / 2 + Screen.dp(1f), titleColor == Theme.headerTextColor() ? Paints.getHeaderPorterDuffPaint() : Paints.getPorterDuffPaint(titleColor));
        }

        float iconAlpha = 1f - avatarExpandFactor;
        if (trimmedTitleExpanded != null && avatarExpandFactor > 0f) {
          if (avatarExpandFactor < 1f) {
            xgramDrawText(c, trimmedTitle, 0, 0, 1f - avatarExpandFactor);
          }
          xgramDrawText(c, trimmedTitleExpanded, 0, 0, avatarExpandFactor);
          trimmedTitleClickRect.set(0, 0, trimmedTitleExpanded.getWidth(), trimmedTitleExpanded.getHeight());
        } else {
          if (xgramCentered && xgramOtherTitle != null) {
            xgramDrawBoth(c, trimmedTitle, xgramOtherTitle, 1f); // XGram
          } else {
            xgramDrawText(c, trimmedTitle, 0, 0, 1f);
          }
          trimmedTitleClickRect.set(0, 0, trimmedTitle.getWidth(), trimmedTitle.getHeight());
        }

        trimmedTitleClickRect.left *= textScaleFactor;
        trimmedTitleClickRect.top *= textScaleFactor;
        trimmedTitleClickRect.right *= textScaleFactor;
        trimmedTitleClickRect.bottom *= textScaleFactor;
        trimmedTitleClickRect.offset(baseTextLeft, baseTitleTop);
        xgramMirror(trimmedTitleClickRect, viewWidth);
        trimmedTitleClickRect.inset(-Screen.dp(8), -Screen.dp(8));

        final float xgramTitleWidth = xgramTextWidth(trimmedTitle, xgramCentered ? xgramOtherTitle : null);
        float baseIconLeft = xgramTitleWidth
          + (showLock ? Screen.dp(16f) : 0)
          + (emojiStatusHelper.needDrawEmojiStatus() ? emojiStatusHelper.getWidth() + Screen.dp(6) : 0);
        float toIconLeft = trimmedTitleExpanded != null ? trimmedTitleExpanded.getLastLineWidth() : baseIconLeft;
        float iconLeft = baseIconLeft + (toIconLeft - baseIconLeft) * avatarExpandFactor;
        float iconTop = trimmedTitleExpanded != null ? (trimmedTitleExpanded.getHeight() - trimmedTitle.getHeight()) * avatarExpandFactor : 0;
        float iconsAdded = 0;

        if (showVerify) {
          Paint paint = Paints.getPorterDuffPaint(titleColor);
          int alpha = paint.getAlpha();
          paint.setAlpha((int) ((float) alpha * (VERIFY_ALPHA + (1f - VERIFY_ALPHA) * avatarExpandFactor)));
          Drawable drawable = getSparseDrawable(R.drawable.deproko_baseline_verify_24, 0);
          xgramDrawIcon(c, drawable, iconLeft, iconTop + trimmedTitle.getHeight() / 2f - drawable.getMinimumHeight() / 2f, paint);
          paint.setAlpha(alpha);
          iconsAdded += drawable.getMinimumWidth();
        }

        if (showFake || showScam) {
          int baseX = (int) (iconLeft + iconsAdded + Screen.dp(10f));
          int baseY = (int) (iconTop - Screen.dp(1.5f));
          drawOutlinedText(c, Lang.getString(showFake ? R.string.FakeMark : R.string.ScamMark), baseX, baseY, trimmedTitleExpanded != null ? MathUtils.fromTo(trimmedTitle.getLineHeight(), trimmedTitleExpanded.getLineHeight(), avatarExpandFactor) : trimmedTitle.getLineHeight());
          iconsAdded += additionalTextEndPadding;
        }

        if (showMute) {
          float muteAlpha = (1f - this.muteFadeFactor) * iconAlpha;
          Drawable drawable = getSparseDrawable(R.drawable.deproko_baseline_notifications_off_24, 0);
          xgramDrawIcon(c, drawable, baseIconLeft + iconsAdded, trimmedTitle.getHeight() / 2f - drawable.getMinimumHeight() / 2f, xgramM3 ? // XGram: as the bell in the chat list (it was hardly there on black)
            Paints.getPorterDuffPaint(ColorUtils.alphaColor(muteAlpha, com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT))) :
            PorterDuffPaint.get(ColorId.headerText, muteAlpha * .4f));
          iconLeft += drawable.getMinimumWidth();
        }

        c.restore();
        int statusDrawLeft = (int) (baseTextLeft + (xgramTitleWidth + Screen.dp(6)) * textScaleFactor) + (showLock ? Screen.dp(16f) : 0);
        // XGram: the star / emoji status centred on the name's line (it sat at the line's top, above the letters)
        final int xgramStatusSize = emojiStatusHelper.xgramDrawHeight();
        int statusDrawTop = (int) (baseTitleTop + Math.max(0, trimmedTitle.getLineHeight(false) - xgramStatusSize) / 2f * textScaleFactor);
        if (trimmedTitleExpanded != null && avatarExpandFactor > 0f) {
          if (avatarExpandFactor < 1f) {
            xgramDrawStatus(c, statusDrawLeft, statusDrawTop, 1f - avatarExpandFactor, textScaleFactor);
          }
          int statusDrawLeft2 = (int) (baseTextLeft + (trimmedTitleExpanded.getLastLineWidth() + Screen.dp(6)) * textScaleFactor) + (showLock ? Screen.dp(16f) : 0);
          final int xgramLastLine = trimmedTitleExpanded.getLineHeight(trimmedTitleExpanded.getLineCount() - 1);
          int statusDrawTop2 = (int) (baseTitleTop + (trimmedTitleExpanded.getNextLineHeight() - xgramLastLine + Math.max(0, xgramLastLine - xgramStatusSize) / 2f) * textScaleFactor);
          xgramDrawStatus(c, statusDrawLeft2, statusDrawTop2, avatarExpandFactor, textScaleFactor);
        } else {
          xgramDrawStatus(c, statusDrawLeft, statusDrawTop, 1f, textScaleFactor);
        }

        emojiStatusClickRect.set(
          emojiStatusHelper.getLastDrawX(),
          emojiStatusHelper.getLastDrawY(),
          emojiStatusHelper.getLastDrawX() + emojiStatusHelper.getWidth() * textScaleFactor,
          emojiStatusHelper.getLastDrawY() + emojiStatusHelper.getWidth() * textScaleFactor
        );
        xgramMirror(emojiStatusClickRect, viewWidth);
        emojiStatusClickRect.inset(-Screen.dp(8), -Screen.dp(8));
      }

      if (xgramSubIn < 1f && xgramOldSubtitle != null) {
        // XGram M3E: the outgoing subtitle fades out where it was
        final float oldLeft = xgramCentered ? MathUtils.fromTo(xgramCollapsedTextLeft, (getMeasuredWidth() - xgramOldSubtitle.getWidth() * xgramSubtitleScale) / 2f, xgramMoveF()) : baseTextLeft + xgramBellDx;
        xgramDrawOldSubtitle(c, oldLeft, baseSubtitleTop + dy, textAlpha * (1f - xgramSubIn) * xgramConnKeep, avatarExpandFactor, xgramCentered || xgramAcross, xgramSubtitleScale);
      }
      if (trimmedSubtitle != null && (xgramCentered || xgramAcross)) {
        c.save();
        c.translate(xgramSubtitleLeft, baseSubtitleTop + dy + xgramSubRise);
        c.scale(xgramSubtitleScale, xgramSubtitleScale);
        if (xgramOtherSubtitle != null) {
          xgramDrawBoth(c, trimmedSubtitle, xgramOtherSubtitle, textAlpha * xgramSubIn);
        } else {
          xgramDrawText(c, trimmedSubtitle, 0, 0, textAlpha * xgramSubIn);
        }
        c.restore();
      } else if (trimmedSubtitle != null) {
        if (trimmedSubtitleExpanded != null && avatarExpandFactor > 0f) {
          if (avatarExpandFactor < 1f) {
            xgramDrawText(c, trimmedSubtitle, (int) baseTextLeft + xgramBellDx, (int) baseSubtitleTop + dy + xgramSubRise, textAlpha * (1f - avatarExpandFactor) * xgramConnKeep * xgramSubIn);
          }
          xgramDrawText(c, trimmedSubtitleExpanded, (int) baseTextLeft + xgramBellDx, (int) baseSubtitleTop + dy + xgramSubRise, textAlpha * avatarExpandFactor * xgramConnKeep * xgramSubIn);
        } else {
          xgramDrawText(c, trimmedSubtitle, (int) baseTextLeft + xgramBellDx, (int) baseSubtitleTop + dy + xgramSubRise, textAlpha * xgramConnKeep * xgramSubIn);
        }
      }

      if (xgramBell > 0f && trimmedSubtitle != null) {
        // XGram: the bell stays while the status turns into "typing…"; only the connection line takes its place
        xgramDrawBell(c, baseTextLeft, baseSubtitleTop, subtitleColor, xgramBell * xgramConnKeep);
      }

      if (xgramConnKeep < 1f && !xgramCentered && avatarExpandFactor < 1f) {
        xgramDrawConnection(c, baseTextLeft, baseSubtitleTop, avatarExpandFactor, getCurrentScaledTextMaxWidth()); // XGram
      }

      if (showArrow) {
        Drawables.draw(c, arrowDrawable, baseTextLeft + Math.max(trimmedTitle != null ? trimmedTitle.getWidth() : 0, trimmedSubtitle != null ? trimmedSubtitle.getWidth() : 0) + Screen.dp(4f), Size.getHeaderPortraitSize() / 2 - arrowDrawable.getMinimumHeight() / 2, Paints.getPorterDuffPaint(ColorUtils.alphaColor(.25f, titleColor)));
      }

      if (statusVisibility > 0f) {
        Text text = status.drawingText();
        if (text != null) {
          float top = baseSubtitleTop - Screen.dp(13f) * textAlpha;
          int statusTextColor;
          float darkness = Theme.getDarkFactor();
          int knownColorId = 0;
          if (xgramM3) {
            statusTextColor = com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY);
          } else if (darkness == 0f) {
            if (this instanceof ChatHeaderView) {
              statusTextColor = Theme.headerTextColor();
              knownColorId = ColorId.headerText;
            } else {
              statusTextColor = ColorUtils.color(0xff, (subtitleColor & 0x00ffffff));
            }
          } else if (darkness == 1f) {
            statusTextColor = Theme.chatListActionColor();
            knownColorId = ColorId.chatListAction;
          } else {
            statusTextColor = ColorUtils.fromToArgb(this instanceof ChatHeaderView ? Theme.headerTextColor() : ColorUtils.color(0xff, (subtitleColor & 0x00ffffff)), Theme.chatListActionColor(), darkness);
            knownColorId = ColorId.chatListAction;
          }
          float statusLeft = xgramCentered ? MathUtils.fromTo(xgramCollapsedTextLeft, (getMeasuredWidth() - text.getWidth()) / 2f, xgramS) : baseTextLeft + xgramBellDx;
          final int xgramStatusSave = com.fahadali.xgram.appearance.XgramRtl.unflip(c, xgramFlipped, 0, viewWidth); // (it goes to the left by itself then)
          DrawAlgorithms.drawStatus(c, state, xgramFlipped ? viewWidth - statusLeft : statusLeft, top + text.getLineHeight() / 2f, ColorUtils.alphaColor(statusVisibility * xgramConnKeep, statusTextColor), this, statusVisibility == 1f && xgramConnKeep == 1f ? knownColorId : 0);
          com.fahadali.xgram.appearance.XgramRtl.restore(c, xgramStatusSave);
          xgramDrawText(c, text, (int) statusLeft, (int) top, statusVisibility * xgramConnKeep);
        }
      }
    } finally {
      Views.restore(c, saveCount);
    }
  }

  private void drawOutlinedText (Canvas c, String text, int cx, int cy, int height) {
    int additionalPaddingVert = Screen.dp(2f);
    int additionalPadding = Screen.dp(4f);

    Paint textPaint = Paints.getMediumTextPaint(12, getSubtitleColor(), false);
    float textWidth = U.measureText(text, textPaint);

    final int saveCount = com.fahadali.xgram.appearance.XgramRtl.unflip(c, xgramFlipped, cx, textWidth);
    RectF rct = Paints.getRectF();
    rct.set(cx - additionalPadding, cy + additionalPaddingVert, cx + textWidth + additionalPadding, cy + height - additionalPaddingVert);
    c.drawRoundRect(rct, Screen.dp(2f), Screen.dp(2f), Paints.getProgressPaint(getSubtitleColor(), Screen.dp(1.5f)));

    c.drawText(text, cx, cy + Screen.dp(16f), textPaint);
    com.fahadali.xgram.appearance.XgramRtl.restore(c, saveCount);
  }

  private int getOutlinedWidth (String text) {
    return (int) ((Screen.dp(6f) + (Screen.dp(4f) * 2) + U.measureText(text, Paints.getMediumTextPaint(12, getSubtitleColor(), false))));
  }

  private Callback callback;

  public void setPhotoOpenCallback (Callback callback) {
    this.callback = callback;
  }

  private void openComplexPhoto () {
    if (!usesDefaultClickListener()) {
      ViewUtils.onClick(this);
    }
    if (callback != null) {
      callback.performComplexPhotoOpen();
    }
  }

  public void setAllowEmptyClick () {
    flags |= FLAG_ALLOW_EMPTY_CLICK;
  }

  private boolean checkCaught (float x, float y, boolean set) {
    if ((receiver.getRequestedPlaceholder() != null && (flags & FLAG_ALLOW_EMPTY_CLICK) == 0) || callback == null) {
      if (set) {
        flags &= ~FLAG_CAUGHT;
      }
      return false;
    }

    boolean caught = y < calculateHeaderHeight() && receiver.isInsideReceiver(x, y);
    if (set) {
      this.flags = BitwiseUtils.setFlag(this.flags, FLAG_CAUGHT, caught);
    }
    return caught;
  }

  private Future<ViewController.Options> titleOptionsBuilder;
  private OptionDelegate titleOptionsDelegate;

  public void setAllowTitleClick (long chatId) {
    final ViewController.Options.Builder builder = new ViewController.Options.Builder();

    builder.info(Lang.boldify(title));
    builder.maxLineCount(Config.MAX_COPY_TEXT_LINE_COUNT);
    builder.item(new ViewController.OptionItem(R.id.btn_copyText, Lang.getString(R.string.CopyDisplayName), ViewController.OptionColor.NORMAL, R.drawable.baseline_content_copy_24));

    final String username = chatId != 0 ? tdlib.chatUsername(chatId) : null;
    if (!StringUtils.isEmpty(username)) {
      builder.item(new ViewController.OptionItem(R.id.btn_copyUsername, Lang.getString(R.string.CopyUsername), ViewController.OptionColor.NORMAL, R.drawable.baseline_content_copy_24));
    }
    // XGram: a user's or bot's ID too, now that its row sits at the bottom of the profile
    final long userId = chatId != 0 ? tdlib.chatUserId(chatId) : 0;
    if (userId != 0) {
      builder.item(new ViewController.OptionItem(R.id.btn_peer_id_copy, Lang.getString(R.string.XgramCopyUserId), ViewController.OptionColor.NORMAL, R.drawable.baseline_content_copy_24));
    }

    setAllowTitleClick(builder::build, (itemView, id) -> {
      if (id == R.id.btn_copyText) {
        UI.copyText(title, R.string.CopiedDisplayName);
      } else if (id == R.id.btn_copyUsername) {
        UI.copyText('@' + username, R.string.CopiedUsername);
      } else if (id == R.id.btn_peer_id_copy) {
        UI.copyText(Long.toString(userId), R.string.XgramCopiedUserId);
      }
      return true;
    });
  }

  public void setAllowTitleClick (Future<ViewController.Options> titleOptionsBuilder, OptionDelegate titleOptionsDelegate) {
    this.titleOptionsBuilder = titleOptionsBuilder;
    this.titleOptionsDelegate = titleOptionsDelegate;
    this.flags = BitwiseUtils.setFlag(flags, FLAG_ALLOW_TITLE_CLICK, true);
  }

  @Override
  public boolean needLongPress (float x, float y) {
    return super.needLongPress(x, y) || !isCollapsed() && (emojiStatusClickRect.contains(x, y) || BitwiseUtils.hasFlag(flags, FLAG_ALLOW_TITLE_CLICK) && trimmedTitleClickRect.contains(x, y));
  }

  @Override
  public boolean onLongPressRequestedAt (View view, float x, float y) {
    if (!isCollapsed() && emojiStatusClickRect.contains(x, y)) {
      TdApi.Sticker sticker = emojiStatusHelper.getSticker();
      if (sticker == null) {
        return false;
      }

      emojiStatusPreviewObj = new TGStickerObj(tdlib, sticker, null, sticker.fullType);
      ignoreNextStickerChanges = false;
      context().openStickerPreview(tdlib, this, this, emojiStatusPreviewObj, (int) emojiStatusClickRect.centerX(), (int) emojiStatusClickRect.centerY(), (int) emojiStatusClickRect.width(), Screen.currentHeight(), true);
      scheduleButtons();
      return true;
    }

    if (BitwiseUtils.hasFlag(flags, FLAG_ALLOW_TITLE_CLICK) && trimmedTitleClickRect.contains(x, y)) {
      onTitleClick();
      return true;
    }

    return super.onLongPressRequestedAt(view, x, y);
  }

  @Override
  public void onLongPressFinish (View view, float x, float y) {
    super.onLongPressFinish(view, x, y);
    if (!ignoreNextStickerChanges) {
      closePreview();
    }
  }

  @Override
  public void onLongPressCancelled (View view, float x, float y) {
    super.onLongPressCancelled(view, x, y);
    if (!ignoreNextStickerChanges) {
      closePreview();
    }
  }

  @Override
  public boolean needClickAt (View view, float x, float y) {
    return (super.needClickAt(view, x, y) && y < calculateHeaderHeight())
      || !isCollapsed() && (
        BitwiseUtils.hasFlag(flags, FLAG_ALLOW_TITLE_CLICK) && trimmedTitleClickRect.contains(x, y)
        || emojiStatusClickRect.contains(x, y)
      )
      || checkCaught(x, y, false);
  }

  @Override
  public void onClickAt (View view, float x, float y) {
    if (!isCollapsed()) {
      if (emojiStatusClickRect.contains(x, y)) {
        emojiStatusHelper.performClick(view);
        return;
      }

      if (BitwiseUtils.hasFlag(flags, FLAG_ALLOW_TITLE_CLICK) && trimmedTitleClickRect.contains(x, y)) {
        onTitleClick();
        return;
      }
    }

    if ((flags & FLAG_PHOTO_OPEN_DISABLED) == 0) {
      checkCaught(x, y, true);
      if ((flags & FLAG_CAUGHT) != 0) {
        openComplexPhoto();
        flags &= ~FLAG_CAUGHT;
        return;
      }
    }
    super.onClickAt(view, x, y);
  }

  public interface Callback {
    void performComplexPhotoOpen ();
  }

  @Override
  public void modifyMediaArguments (Object cause, MediaViewController.Args args) {
    args.delegate = new MediaViewDelegate() {
      @Override
      public MediaViewThumbLocation getTargetLocation (int indexInStack, MediaItem item) {
        if (indexInStack == 0) {
          return getThumbLocation();
        }
        return null;
      }

      @Override
      public void setMediaItemVisible (int index, MediaItem item, boolean isVisible) {

      }
    };
  }

  // Preview

  @Override
  public boolean needsForceTouch (BaseView v, float x, float y) {
    int bound = Screen.dp(6f);
    return xgramAvatarDrawable == null && (receiver.getRequestedChatPhoto() != null || receiver.getRequestedProfilePhoto() != null || receiver.getRequestedChatPhotoInfo() != null) && x >= receiver.getLeft() - bound && x < receiver.getRight() + bound && y >= receiver.getTop() - bound && y < receiver.getBottom() + bound;
  }

  public AvatarReceiver getAvatarReceiver () {
    return receiver;
  }

  @Override
  public boolean onSlideOff (BaseView v, float x, float y, @Nullable ViewController<?> openPreview) {
    return false;
  }

  @Override
  public ViewController<?> createForceTouchPreview (BaseView v, float x, float y) {
    SimpleMediaViewController.Args args = null;

    TdApi.ProfilePhoto profilePhoto = receiver.getRequestedProfilePhoto();
    TdApi.ChatPhotoInfo chatPhotoInfo = receiver.getRequestedChatPhotoInfo();
    if (profilePhoto != null) {
      args = new SimpleMediaViewController.Args(profilePhoto, receiver.getRequestedUserId());
    } else if (chatPhotoInfo != null) {
      args = new SimpleMediaViewController.Args(chatPhotoInfo, receiver.getRequestedChatId());
    }

    if (args != null) {
      SimpleMediaViewController m = new SimpleMediaViewController(getContext(), tdlib);
      m.setArguments(args);
      return m;
    }
    return null;
  }

  // Typings

  private final TdlibStatusManager.Helper status;

  public void attachChatStatus (long chatId, @Nullable TdApi.MessageTopic messageTopic) {
    status.attachToChat(chatId, messageTopic);
  }

  public void removeChatStatus () {
    status.detachFromAnyChat();
  }

  @Override
  public void layoutChatAction () {
    String chatActionText = status.fullText();
    Text trimmedChatAction;
    if (StringUtils.isEmpty(chatActionText)) {
      trimmedChatAction = null;
    } else {
      int avail = getCurrentScaledTextMaxWidth() - xgramBellSpace();
      if (avail > 0) {
        int width = status.actionIconWidth();
        trimmedChatAction = new Text.Builder(chatActionText, avail, Paints.robotoStyleProvider(14), this::getTypingColor).lineMarginProvider(width > 0 ? (lineIndex, y, defaultMaxWidth, lineHeight) -> lineIndex == 0 ? width : 0 : null).singleLine().build();
      } else {
        trimmedChatAction = null;
      }
    }
    status.setDrawingText(trimmedChatAction);
  }

  @Override
  public void invalidateTypingPart (boolean onlyIcon) {
    // TODO invalidate only specific part
    invalidate();
  }

  @Override
  public boolean canLoop () {
    return true;
  }

  @Override
  public boolean canAnimate () {
    return true;
  }


  private CancellableRunnable scheduledButtons;

  private void cancelScheduledButtons () {
    if (scheduledButtons != null) {
      scheduledButtons.cancel();
      scheduledButtons = null;
    }
  }

  public void scheduleButtons () {
    cancelScheduledButtons();
    scheduledButtons = new CancellableRunnable() {
      @Override
      public void act () {
        openScheduledButtons();
      }
    };
    scheduledButtons.removeOnCancel(UI.getAppHandler());
    UI.post(scheduledButtons, 1000L);
  }

  private void openScheduledButtons () {
    UI.forceVibrate(this, false);
    openStickerMenu();
  }

  private void openStickerMenu () {
    ignoreNextStickerChanges = true;
    context().openStickerMenu(this, emojiStatusPreviewObj);
  }

  public String getTitle () {
    return title;
  }

  private TGStickerObj emojiStatusPreviewObj;
  private boolean ignoreNextStickerChanges;

  private void onTitleClick () {
    if (titleOptionsBuilder == null || titleOptionsDelegate == null) {
      return;
    }

    parent.xgramSheetOnce(); // XGram: stays a sheet with Compact popups (Appearance › Menus): patchOptions changes its OptionsLayout
    final PopupLayout layout = parent.showOptions(titleOptionsBuilder.getValue(), titleOptionsDelegate, null);
    patchOptions(layout, emojiStatusHelper.getSticker());
  }

  private void patchOptions (PopupLayout layout, TdApi.Sticker sticker) {
    if (sticker == null) {
      return;
    }

    OptionsLayout optionsLayout = (OptionsLayout) layout.getChildAt(1);
    optionsLayout.setInfo(null, null, false, Text.LINE_COUNT_UNLIMITED);

    final long[] sets = new long[]{ sticker.setId };

    EmojiStatusInfoView view = new EmojiStatusInfoView(context(), parent, tdlib);
    view.update(sticker.id, sticker.setId, title, new ClickableSpan() {
      @Override
      public void onClick (@NonNull View widget) {
        tdlib.ui().showStickerSets(parent, sets, true, null);
        layout.hideWindow(true);
      }
    }, false);

    optionsLayout.addView(view, 2);
  }

  /* Emoji Status Preview */

  @Override
  public StickerPreviewView.MenuStickerPreviewCallback getMenuStickerPreviewCallback () {
    return ComplexHeaderView.this;
  }

  @Override
  public int getThemedColorId () {
    return ColorId.iconActive;
  }

  @Override
  public void closePreviewIfNeeded () {
    if (ignoreNextStickerChanges) {
      ignoreNextStickerChanges = false;
      closePreview();
    }
  }

  private void closePreview () {
    ignoreNextStickerChanges = false;
    cancelScheduledButtons();
    ((BaseActivity) getContext()).closeStickerPreview();
  }

  @Override
  public void buildMenuStickerPreview (ArrayList<StickerPreviewView.MenuItem> menuItems, @NonNull TGStickerObj sticker) {
    menuItems.add(new StickerPreviewView.MenuItem(
      StickerPreviewView.MenuItem.MENU_ITEM_TEXT,
      com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? com.fahadali.xgram.appearance.XgramR6B6Lists.title(R.string.ViewPackPreview) : Lang.uppercase(Lang.getString(R.string.ViewPackPreview)), // XGram M3E: sentence case
      R.id.btn_view,
      ColorId.textNeutral
    ));
  }

  @Override
  public void onMenuStickerPreviewClick (View v, ViewController<?> context, @NonNull TGStickerObj sticker, @Nullable StickerSmallView stickerSmallView) {
    final int id = v.getId();
    if (id == R.id.btn_view) {
      tdlib.ui().showStickerSet(context, sticker.getStickerSetId(), null);
      closePreviewIfNeeded();
    }
  }
}
