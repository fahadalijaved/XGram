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
 * File created on 09/05/2015 at 12:47
 */
package org.thunderdog.challegram.navigation;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.FillingDrawable;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.dialogs.ChatView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.AvatarPlaceholder;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.GlobalCountersListener;
import org.thunderdog.challegram.telegram.TGLegacyManager;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibBadgeCounter;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Drawables;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.ui.EmojiStatusSelectorEmojiPage;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.EmojiStatusHelper;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSet;
import org.thunderdog.challegram.widget.ExpanderView;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.ScrimUtil;
import me.vkryl.android.ViewUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.util.ClickHelper;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.Destroyable;

public class DrawerHeaderView extends View implements Destroyable, GlobalAccountListener, GlobalCountersListener, FactorAnimator.Target, ClickHelper.Delegate, TGLegacyManager.EmojiLoadListener {
  private static final int DRAWER_ALPHA = 90;

  // private final TextPaint namePaint, phonePaint;
  private DoubleImageReceiver receiver;
  private DoubleImageReceiver receiver2;

  private DrawerController parent;

  private final Drawable gradient;
  private final ExpanderView expanderView;
  private final ClickHelper clickHelper;
  private TdlibAccount currentAccount;

  public DrawerHeaderView (Context context, DrawerController parent) {
    super(context);

    this.parent = parent;

    clickHelper = new ClickHelper(this);
    clickHelper.setNoSound(true);

    gradient = ScrimUtil.makeCubicGradientScrimDrawable(0xff000000, 2, Gravity.BOTTOM, false);
    gradient.setAlpha(DRAWER_ALPHA);

    expanderView = new ExpanderView(this);

    /// setTextColor(Theme.getColor(parent.getHeaderTextColorId()));
    this.receiver = new DoubleImageReceiver(this, 1);
    this.receiver2 = new DoubleImageReceiver(this, 1);
    this.receiver2.setAnimationDisabled(true);
    this.receiver.setRadius(0);
    this.receiver2.setRadius(0);

    TdlibAccount account = TdlibManager.instance().currentAccount();
    TdlibManager.instance().global().addAccountListener(this);
    TdlibManager.instance().global().addCountersListener(this);
    updateCounter();
    setUser(account);

    TGLegacyManager.instance().addEmojiListener(this);

    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) { // XGram: with it, the menu's own surface lies under the header too (DrawerContentView)
      ViewUtils.setBackground(this, new FillingDrawable(ColorId.headerBackground) {
        @Override
        protected int getFillingColor () {
          return ColorUtils.compositeColor(super.getFillingColor(), Theme.getColor(ColorId.drawer));
        }
      });
    }
  }

  public boolean onEmojiStatusClick (View v, EmojiStatusHelper emojiStatusHelper) {
    int[] pos = new int[2];
    getLocationOnScreen(pos);
    EmojiStatusSelectorEmojiPage.Wrapper c = new EmojiStatusSelectorEmojiPage.Wrapper(parent.context, currentAccount.tdlib(), parent, new EmojiStatusSelectorEmojiPage.AnimationsEmojiStatusSetDelegate() {
      @Override
      public void onAnimationStart () {
        emojiStatusHelper.setIgnoreDraw(true);
        // emojiStatusHelper.clear();
        invalidate();
      }

      @Override
      public void onAnimationEnd () {
        emojiStatusHelper.setIgnoreDraw(false);
        invalidate();
      }

      @Override
      public int getDestX () {
        return pos[0] + emojiStatusHelper.getLastDrawX() + Screen.dp(12);
      }

      @Override
      public int getDestY () {
        return pos[1] + emojiStatusHelper.getLastDrawY() + Screen.dp(12);
      }
    });
    c.show();
    return false;
  }

  @Override
  public void onEmojiUpdated (boolean isPackSwitch) {
    invalidate();
  }

  private int getTextColor (float factor) {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE);
    }
    return ColorUtils.fromToArgb(ColorUtils.compositeColor(Theme.headerTextColor(), Theme.getColor(ColorId.drawerText)), Theme.getColor(ColorId.white), factor);
  }

  private long getMediaTextComplexColor (float factor) {
    if (factor == 1f) {
      return Theme.newComplexColor(true, ColorId.white);
    } else {
      return Theme.newComplexColor(false, getTextColor(factor));
    }
  }

  // Clicks


  public ExpanderView getExpanderView () {
    return expanderView;
  }

  @Override
  public boolean needClickAt (View view, float x, float y) {
    return y >= getMeasuredHeight() - Screen.dp(54f) || xgramIsPhoto(x, y);
  }

  @Override
  public void onClickAt (View view, float x, float y) {
    if (y >= getMeasuredHeight() - Screen.dp(54f)) {
      ViewUtils.onClick(this);
      parent.setShowAccounts(expanderView.toggleExpanded());
    } else if (xgramIsPhoto(x, y)) {
      ViewUtils.onClick(this);
      parent.xgramOpenMyProfile();
    }
  }

  /** XGram: a tap on the photo opens your profile, where the photo and the name are set. Without Expressive design it fills the header. */
  private boolean xgramIsPhoto (float x, float y) {
    final DisplayInfo info = displayInfoFuture != null ? displayInfoFuture : displayInfo;
    if (info == null || y >= getMeasuredHeight() - Screen.dp(54f)) {
      return false; // the name and the arrow: the accounts
    }
    if (info.avatar != null && !com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return y >= DrawerController.xgramHeaderOffset();
    }
    final int radius = Screen.dp(32f), cy = avatarTop() + radius;
    final int cx = Lang.rtl() ? getMeasuredWidth() - contentLeft() - radius : contentLeft() + radius;
    return Math.abs(x - cx) <= radius && Math.abs(y - cy) <= radius;
  }

  private EmojiStatusHelper findActiveEmojiStatusHelper () {
    return displayInfoFuture != null ? displayInfoFuture.emojiStatusHelper : displayInfo != null ? displayInfo.emojiStatusHelper : null;
  }

  @Override
  public boolean onTouchEvent (MotionEvent event) {
    EmojiStatusHelper emojiStatus = findActiveEmojiStatusHelper();
    return (emojiStatus != null && emojiStatus.onTouchEvent(this, event)) || clickHelper.onTouchEvent(this, event);
  }

  // Other

  @Override
  public void performDestroy () {
    TdlibManager.instance().global().removeAccountListener(this);
    TdlibManager.instance().global().removeCountersListener(this);
    TGLegacyManager.instance().removeEmojiListener(this);
    if (displayInfoFuture != null) {
      displayInfoFuture.performDestroy();
      displayInfoFuture = null;
    }
    if (displayInfo != null) {
      displayInfo.performDestroy();
      displayInfo = null;
    }
  }

  @Override
  public void onTotalUnreadCounterChanged (@NonNull TdApi.ChatList chatList, boolean isReset) {
    updateCounter();
  }

  public void updateCounter () {
    TdlibBadgeCounter counter = TdlibManager.instance().getTotalUnreadBadgeCounter(TdlibManager.instance().currentAccount().id);
    expanderView.setUnreadCount(counter.getCount(), counter.isMuted(), parent.getShowFactor() > 0f);
  }

  @Override
  public void onAccountProfileChanged (TdlibAccount account, TdApi.User profile, boolean isCurrent, boolean isLoaded) {
    if (displayInfo != null && displayInfo.compareTo(account, false)) {
      setUser(account);
    }
  }

  @Override
  public void onAccountProfilePhotoChanged (TdlibAccount account, boolean big, boolean isCurrent) {
    if (displayInfo != null && displayInfo.compareTo(account, false)) {
      setUser(account);
    }
  }

  @Override
  public void onAccountProfileEmojiStatusChanged (TdlibAccount account, boolean isCurrent) {
    if (displayInfo != null && displayInfo.compareTo(account, false)) {
      setUser(account);
    }
  }

  @Override
  public void onAccountSwitched (TdlibAccount newAccount, TdApi.User profile, int reason, TdlibAccount oldAccount) {
    setUser(newAccount);
    updateCounter();
  }

  private static int contentLeft () {
    return Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 28f : 16f); // XGram: the M3 drawer's 28dp keyline
  }

  private static int avatarTop () {
    return Screen.dp(17f) + DrawerController.xgramHeaderOffset();
  }

  private static int lettersTop () {
    return Screen.dp(57f) + DrawerController.xgramHeaderOffset();
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    int bottom = getMeasuredHeight();
    int top = bottom - Screen.dp(72f);
    int right = getMeasuredWidth();
    Rect rect = gradient.getBounds();
    if (rect.top != top || rect.bottom != bottom || rect.right != right) {
      gradient.setBounds(0, top, right, bottom);
    }
  }

  private DisplayInfo displayInfo;

  private static class DisplayInfo implements TextColorSet, Destroyable {
    private final DrawerHeaderView context;
    private final TdlibAccount account;

    private final long userId;
    private final String name, phone;
    private ImageFile avatar, avatarFull;
    private final AvatarPlaceholder avatarPlaceholder;
    private final EmojiStatusHelper emojiStatusHelper;

    @Override
    public void performDestroy () {
      if (emojiStatusHelper != null) {
        emojiStatusHelper.performDestroy();
      }
    }

    private void setAvatar () {
      ImageFile imageFile = account.getAvatarFile(false);
      if (imageFile != null) {
        avatar = ImageFile.copyOf(imageFile);
        avatar.setSize(ChatView.getDefaultAvatarCacheSize());
        avatar.setScaleType(ImageFile.CENTER_CROP);

        ImageFile bigFile = account.getAvatarFile(true);
        bigFile = ImageFile.copyOf(bigFile != null ? bigFile : imageFile);
        avatarFull = bigFile;
        avatarFull.setScaleType(ImageFile.CENTER_CROP);
        int drawerWidth = context.parent.getWidth();
        if (drawerWidth < 512) {
          avatarFull.setSize(drawerWidth);
        }
      } else {
        avatar = avatarFull = null;
      }
    }

    public DisplayInfo (DrawerHeaderView context, TdlibAccount account, @Nullable EmojiStatusHelper statusHelper) {
      this.context = context;
      this.account = account;

      this.emojiStatusHelper = statusHelper;
      if (statusHelper != null) {
        statusHelper.updateEmoji(account, this, R.drawable.baseline_premium_star_24, EmojiStatusHelper.emojiSizeToTextSize(24));
      }

      userId = account.getKnownUserId();
      if (account.hasUserInfo()) {
        name = account.getName();
        if (com.fahadali.xgram.XgramSettings.instance().hidePhone()) {
          // XGram: the privacy option hides the number here too: the @username, or "Hidden" without one.
          String username = account.getUsername();
          phone = !StringUtils.isEmpty(username) ? "@" + username : Lang.getString(R.string.XgramPhoneHidden);
        } else if (Settings.instance().needHidePhoneNumber()) {
          phone = Strings.replaceNumbers(Strings.formatPhone(account.getPhoneNumber()));
        } else {
          phone = Strings.formatPhone(account.getPhoneNumber());
        }
      } else {
        name = Lang.getString(R.string.LoadingUser);
        phone = Lang.getString(R.string.LoadingPhone);
      }
      avatarPlaceholder = new AvatarPlaceholder(32f, account.getAvatarPlaceholderMetadata(), null);
      setAvatar();
    }

    private int trimmedWidth;
    private Text trimmedName, trimmedPhone;

    public void trim (int width) {
      int availWidth = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? width - contentLeft() - Screen.dp(54f + 8f) : width - contentLeft() * 3 - Screen.dp(24); // XGram: the chevron box plus a gap
      if (account.getUser() != null && account.getUser().isPremium) {
        availWidth -= Screen.dp(48);
      }
      if (availWidth <= 0) {
        return;
      }
      if (trimmedWidth == availWidth) {
        return;
      }
      this.trimmedWidth = availWidth;
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        // XGram: name titleMedium ON_SURFACE, phone bodyMedium ON_SURFACE_VARIANT.
        this.trimmedName = new Text.Builder(name, availWidth, com.fahadali.xgram.appearance.XgramM3Profile.flexProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_TITLE_M, false, 16f), this).singleLine().allBold().build();
        this.trimmedPhone = new Text.Builder(phone, availWidth, com.fahadali.xgram.appearance.XgramM3Profile.flexProvider(com.fahadali.xgram.appearance.XgramExpressive.TS_BODY_M, false, 14f), () -> com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT)).singleLine().allBold().build();
        return;
      }
      this.trimmedName = new Text.Builder(name, availWidth, Paints.robotoStyleProvider(15), this).singleLine().allBold().build();
      this.trimmedPhone = new Text.Builder(phone, availWidth, Paints.robotoStyleProvider(13), this).singleLine().allBold().build();
    }

    private static final int FLAG_EQUAL_NUMBERS = 1;
    private static final int FLAG_EQUAL_NAMES = 1 << 1;
    private static final int FLAG_EQUAL_STATUSES = 1 << 2;
    private int equalFlags;

    public void calculateDiff (DisplayInfo info) {
      int flags = 0;
      if (StringUtils.equalsOrBothEmpty(info.phone, this.phone))
        flags |= FLAG_EQUAL_NUMBERS;
      if (StringUtils.equalsOrBothEmpty(info.name, this.name))
        flags |= FLAG_EQUAL_NAMES;
      if (info.account.isPremium() && this.account.isPremium() && info.account.getEmojiStatusCustomEmojiId() == this.account.getEmojiStatusCustomEmojiId())
        flags |= FLAG_EQUAL_STATUSES;
      equalFlags = flags;
    }

    public boolean compareTo (TdlibAccount account, boolean checkUserId) {
      return account.isSameAs(this.account) && (!checkUserId || userId == account.getKnownUserId());
    }

    public static final int DRAW_MODE_REGULAR = 0;
    public static final int DRAW_MODE_IMAGES = 1;
    public static final int DRAW_MODE_TEXTS = 2;

    public void draw (DrawerHeaderView view, Canvas c, DoubleImageReceiver receiver, int viewWidth, int viewHeight, float factor, float avatarFactor, float avatarAlphaFactor, int drawMode, boolean rtl, int equalFlags, boolean drawEqual) {
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        avatarFactor = 0f; // XGram: the photo stays a round avatar on the surface
      }
      int contentLeft = contentLeft();
      final int startRadius = Screen.dp(32f);
      final int startCx = rtl ? viewWidth - contentLeft - startRadius : contentLeft + startRadius;
      final int startCy = avatarTop() + startRadius;

      int targetCx = viewWidth / 2;
      int targetCy = viewHeight / 2;
      int targetRadius = viewWidth / 2 + viewWidth % 2;

      int radius = startRadius + (int) ((float) (targetRadius - startRadius) * avatarFactor);
      int cx = startCx + (int) ((float) (targetCx - startCx) * avatarFactor);
      int cy = startCy + (int) ((float) (targetCy - startCy) * avatarFactor);

      if (drawMode == DRAW_MODE_IMAGES || drawMode == DRAW_MODE_REGULAR) {
        // XGram: Avatar shape
        final com.fahadali.xgram.XgramSettings xgramSettings = com.fahadali.xgram.XgramSettings.instance();
        final float xgramCorners = xgramSettings.avatarRadiusFactor();
        final android.graphics.Path xgramShape = avatarFactor == 0f && xgramSettings.avatarShape() != 0 ? this.xgramShape : null;
        if (xgramShape != null) {
          final RectF bounds = Paints.getRectF();
          bounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
          com.fahadali.xgram.appearance.XgramAvatarShapes.build(com.fahadali.xgram.appearance.XgramAvatarShapes.indexOf(xgramSettings.avatarShape(), userId), bounds, 1f, xgramShape);
        }
        final int cornerRadius = (int) ((float) startRadius * (1f - avatarFactor) * (xgramCorners >= 0f ? xgramCorners : Theme.avatarRadiusDefault()));
        final int avatarAlpha = (int) (255f * avatarAlphaFactor);

        int left = cx - radius;
        int top = cy - radius;
        int right = cx + radius;
        int bottom = cy + radius;

        // XGram: a second circle behind the photo, or a ring around it
        final int xgramIndex = xgramShape != null ? com.fahadali.xgram.appearance.XgramAvatarShapes.indexOf(xgramSettings.avatarShape(), userId) : 0;
        final int xgramExtra = xgramShape != null && com.fahadali.xgram.appearance.XgramAvatarShapes.hasExtra(xgramIndex) ?
          com.fahadali.xgram.appearance.XgramAvatarShapes.beginExtra(c, xgramIndex, left, top, right, bottom, 1f, ColorUtils.alphaColor(avatarAlphaFactor, com.fahadali.xgram.appearance.XgramAvatarShapes.extraColor(xgramIndex))) : -1;
        if (avatar == null) {
          if (avatarPlaceholder != null) {
            if (xgramShape != null) {
              c.drawPath(xgramShape, Paints.fillingPaint(ColorUtils.alphaColor(avatarAlphaFactor, avatarPlaceholder.metadata.accentColor.getPrimaryColor())));
              avatarPlaceholder.draw(c, cx, cy, avatarAlphaFactor, radius, false);
            } else if (radius == cornerRadius) {
              avatarPlaceholder.draw(c, cx, cy, avatarAlphaFactor, radius);
            } else {
              RectF rectF = Paints.getRectF();
              rectF.set(left, top, right, bottom);
              c.drawRoundRect(rectF, cornerRadius, cornerRadius, Paints.fillingPaint(ColorUtils.alphaColor(avatarAlphaFactor, avatarPlaceholder.metadata.accentColor.getPrimaryColor())));
              avatarPlaceholder.draw(c, cx, cy, avatarAlphaFactor, radius, false);
            }
          }
        } else {
          if (avatarAlphaFactor > 0f) {
            receiver.setPaintAlpha(avatarAlphaFactor);
            receiver.setBounds(left, top, right, bottom);
            receiver.setRadius(cornerRadius);
            receiver.xgramSetShape(xgramShape);
            // XGram: Avatars in the theme's colors, but not a photo that fills the header (without Expressive design)
            final int xgramTinted = avatarFactor < 1f && com.fahadali.xgram.appearance.XgramAvatarTint.isOn() ? com.fahadali.xgram.appearance.XgramAvatarTint.begin(c, left, top, right, bottom, 1f - avatarFactor) : -1;
            receiver.draw(c);
            if (xgramTinted != -1) {
              c.restoreToCount(xgramTinted);
            }
            receiver.restorePaintAlpha();
          } else {
            receiver.setRadius(0);
          }
          if (drawMode != DRAW_MODE_IMAGES) {
            if (avatarFactor != 1f) {
              c.save();
              c.clipRect(left, top, right, bottom);
            }
            int alpha = (int) ((float) DRAWER_ALPHA * avatarFactor);
            Drawables.setAlpha(context.gradient, alpha);
            context.gradient.draw(c);
            if (avatarFactor != 1f) {
              c.restore();
            }
          }
        }
        if (xgramExtra != -1) {
          c.restoreToCount(xgramExtra);
        }
        if (avatarFactor <= .5f && com.fahadali.xgram.appearance.XgramFestive.hasHat()) {
          com.fahadali.xgram.appearance.XgramFestive.drawHat(c, cx, cy, radius); // XGram: a Santa hat over the holidays
        }
      }
      int leftPadding = view.getPaddingLeft();
      if (drawMode == DRAW_MODE_TEXTS || drawMode == DRAW_MODE_REGULAR) {
        this.lastAvatarFactor = avatarFactor;
        if (trimmedName != null) {
          com.fahadali.xgram.appearance.XgramRtl.draw(c, trimmedName, contentLeft + leftPadding, Screen.dp(97f) + DrawerController.xgramHeaderOffset(), (equalFlags & FLAG_EQUAL_NAMES) != 0 ? (drawEqual ? 1f : 0f) : factor, null, viewWidth);
        }
        if (trimmedName != null && avatarFactor > .5f && drawEqual && com.fahadali.xgram.appearance.XgramFestive.hasHat()) {
          // XGram: without Expressive design the photo fills the header: the Santa hat is on the name's first letter
          final float letter = rtl ? viewWidth - contentLeft - leftPadding - Screen.dpf(5f) : contentLeft + leftPadding + Screen.dpf(5f);
          com.fahadali.xgram.appearance.XgramFestive.drawLetterHat(c, letter, Screen.dpf(98.5f) + DrawerController.xgramHeaderOffset(), Screen.dpf(15f));
        }
        if (trimmedPhone != null) {
          com.fahadali.xgram.appearance.XgramRtl.draw(c, trimmedPhone, contentLeft + leftPadding, Screen.dp(119f) + DrawerController.xgramHeaderOffset(), (equalFlags & FLAG_EQUAL_NUMBERS) != 0 ? (drawEqual ? 1f : 0f) : factor, null, viewWidth);
        }
        if (emojiStatusHelper != null) {
          emojiStatusHelper.draw(c, rtl ? Screen.dp(16 + 24 * 2) : viewWidth - Screen.dp(88), viewHeight - Screen.dp(18 + 24), (equalFlags & FLAG_EQUAL_STATUSES) != 0 ? (drawEqual ? 1f : 0f) : factor);
        }
        /*c.drawText(trimmedName != null ? trimmedName : name.text, rtl ? (viewWidth - contentLeft - (trimmedName != null ? trimmedNameWidth : nameWidth)) : contentLeft, nameTop, context.namePaint(name.needFakeBold, avatarFactor, (equalFlags & FLAG_EQUAL_NAMES) != 0 ? (drawEqual ? 1f : 0f) : factor));
        c.drawText(trimmedPhone != null ? trimmedPhone : phone, rtl ? (viewWidth - contentLeft - (trimmedPhone != null ? trimmedPhoneWidth : phoneWidth)) : contentLeft, phoneTop, context.phonePaint(avatarFactor, (equalFlags & FLAG_EQUAL_NUMBERS) != 0 ? (drawEqual ? 1f : 0f) : factor));*/
      }
    }

    private final android.graphics.Path xgramShape = new android.graphics.Path(); // XGram
    private float lastAvatarFactor;

    @Override
    public int defaultTextColor () {
      return context.getTextColor(lastAvatarFactor);
    }

    @Override
    public long mediaTextComplexColor () {
      return context.getMediaTextComplexColor(lastAvatarFactor);
    }
  }

  private DisplayInfo displayInfoFuture;
  private float futureFactor;

  private static final long SWITCH_DURATION = 240l;
  public static final long SWITCH_CLOSE_DURATION = 290l;

  private FactorAnimator animator;

  /** XGram: rebuilds the name and phone line, e.g. when the phone number gets hidden. */
  public void xgramRefreshUser () {
    if (currentAccount != null) {
      setUser(currentAccount);
    }
  }

  public synchronized void setUser (final TdlibAccount account) {
    boolean animate = parent.getShowFactor() > 0f && this.displayInfo != null /*&& !displayInfo.compareTo(account, true)*/;

    EmojiStatusHelper emojiStatusHelper;
    if (account.isPremium()) {
      emojiStatusHelper = new EmojiStatusHelper(parent.tdlib, this, null);
      emojiStatusHelper.setClickListener(v ->
        onEmojiStatusClick(v, emojiStatusHelper)
      );
      emojiStatusHelper.setSharedUsageId("account_" + account.id);
    } else {
      emojiStatusHelper = null;
    }

    DisplayInfo info = new DisplayInfo(this, account, emojiStatusHelper);
    info.trim(getMeasuredWidth() - getPaddingLeft() - getPaddingRight());

    currentAccount = account;

    if (account.isPremium()) {

    } else {
      // Cleared in onFactorChangeFinished
    }

    if (this.animator != null) {
      this.animator.cancel();
      applyFuture();
    }

    if (animate) {
      this.displayInfoFuture = info;
      this.displayInfoFuture.calculateDiff(this.displayInfo);
      receiver2.requestFile(info.avatar, info.avatarFull);

      animator = new FactorAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, SWITCH_DURATION);
      animator.animateTo(1f);
    } else {
      DisplayInfo oldDisplayInfo = this.displayInfo;
      this.displayInfo = info;
      receiver.requestFile(info.avatar, info.avatarFull);
      invalidate();
      if (oldDisplayInfo != null) {
        oldDisplayInfo.performDestroy();
      }
    }
  }

  @Override
  protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
    super.onLayout(changed, left, top, right, bottom);
    if (displayInfo != null) {
      displayInfo.trim(getMeasuredWidth() - getPaddingLeft() - getPaddingRight());
    }
  }

  @Override
  public void setPadding (int left, int top, int right, int bottom) {
    boolean changed = getPaddingLeft() != left || getPaddingRight() != right;
    super.setPadding(left, top, right, bottom);
    if (changed && displayInfo != null) {
      displayInfo.trim(getMeasuredWidth() - getPaddingLeft() - getPaddingRight());
    }
  }

  public void onAppear () {
    EmojiStatusHelper helper = findActiveEmojiStatusHelper();
    if (helper != null) {
      helper.onAppear();
    }
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    receiver.attach();
    EmojiStatusHelper helper = findActiveEmojiStatusHelper();
    if (helper != null) {
      helper.attach();
    }
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    receiver.detach();
    EmojiStatusHelper helper = findActiveEmojiStatusHelper();
    if (helper != null) {
      helper.detach();
    }
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    if (futureFactor != factor) {
      futureFactor = factor;
      invalidate();
    }
  }

  private void applyFuture () {
    DisplayInfo oldDisplayInfo = displayInfo;
    displayInfo = displayInfoFuture;
    displayInfoFuture = null;
    DoubleImageReceiver temp = receiver2;
    receiver2 = receiver;
    receiver = temp;
    receiver2.requestFile(null, null);
    if (oldDisplayInfo != null) {
      oldDisplayInfo.performDestroy();
    }
    futureFactor = 0f;
    animator = null;
    invalidate();
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
    if (finalFactor == 1f) {
      applyFuture();
    }
  }

  /** XGram: snow in the header (Appearance › Holiday look): behind the photo and name with Expressive design, over the photo without it. */
  private com.fahadali.xgram.appearance.XgramSnow xgramSnow;

  private void xgramDrawSnow (Canvas c) {
    if (xgramSnow == null) {
      if (!com.fahadali.xgram.XgramSettings.instance().snow()) {
        return;
      }
      xgramSnow = new com.fahadali.xgram.appearance.XgramSnow(this);
    }
    xgramSnow.draw(c, getMeasuredWidth(), getMeasuredHeight(), true, com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ?
      com.fahadali.xgram.appearance.XgramSnow.colorOn(Theme.getColor(ColorId.drawer)) : android.graphics.Color.WHITE);
  }

  @Override
  public void onDraw (Canvas c) {
    boolean rtl = Lang.rtl();
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      com.fahadali.xgram.appearance.XgramSettingsHomeIcons.drawHero(c, getMeasuredWidth(), 1f, rtl); // XGram M3E: as the main Settings page's
      xgramDrawSnow(c);
    }

    /* float darkFactor = Theme.getDarkFactor();
    if (darkFactor > 0f) {
      c.drawColor(U.alphaColor(darkFactor, 0x40000000));
    }*/

    final int viewWidth = getMeasuredWidth();
    final int viewHeight = getMeasuredHeight();
    // int textColor = getTextColor();
    float avatarFactor;
    if (displayInfoFuture == null || displayInfo == null) {
      if (displayInfo != null) {
        avatarFactor = displayInfo.avatar != null ? 1f : 0f;
        displayInfo.draw(this, c, receiver, viewWidth, viewHeight, 1f, avatarFactor, 1f, DisplayInfo.DRAW_MODE_REGULAR, rtl, 0, true);
      } else {
        avatarFactor = 0f;
      }
    } else {
      boolean avatarChanged = (displayInfo.avatar == null) != (displayInfoFuture.avatar == null);
      boolean allowGradient = avatarChanged || displayInfo.avatar == null;

      int drawMode = DisplayInfo.DRAW_MODE_REGULAR;
      if (!allowGradient) {
        displayInfo.draw(this, c, receiver, viewWidth, viewHeight, 1f - futureFactor, 1f, 1f, DisplayInfo.DRAW_MODE_IMAGES, rtl, 0, true);
        displayInfoFuture.draw(this, c, receiver2, viewWidth, viewHeight, futureFactor, 1f, futureFactor, DisplayInfo.DRAW_MODE_IMAGES, rtl, 0, true);
        drawMode = DisplayInfo.DRAW_MODE_TEXTS;
        if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
          gradient.setAlpha(DRAWER_ALPHA);
          gradient.draw(c);
        }
      }

      avatarFactor = displayInfo.avatar != null ? (avatarChanged ? 1f - futureFactor : 1f) : (avatarChanged ? futureFactor : 0f);
      displayInfo.draw(this, c, receiver, viewWidth, viewHeight, 1f - futureFactor, avatarFactor, 1f, drawMode, rtl, displayInfoFuture.equalFlags, false);

      avatarFactor = displayInfoFuture.avatar != null ? (avatarChanged ? futureFactor : 1f) : (avatarChanged ? 1f - futureFactor : 0f);
      displayInfoFuture.draw(this, c, receiver2, viewWidth, viewHeight, futureFactor, avatarFactor, futureFactor, drawMode, rtl, displayInfoFuture.equalFlags, true);
    }

    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramDrawSnow(c);
    }

    expanderView.draw(c, rtl ? Screen.dp(54f) / 2 : viewWidth - Screen.dp(54f) / 2, viewHeight - Screen.dp(54f) / 2, com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT) : getTextColor(avatarFactor));
  }
}
