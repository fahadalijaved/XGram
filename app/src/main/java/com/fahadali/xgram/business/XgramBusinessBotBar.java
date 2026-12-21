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
package com.fahadali.xgram.business;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramAppMotion;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramIconPack;
import com.fahadali.xgram.appearance.XgramM3Chat;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.AvatarView;

import java.util.ArrayList;

import me.vkryl.core.StringUtils;
import me.vkryl.core.collection.IntList;
import me.vkryl.core.lambda.Destroyable;

/**
 * The bar of a chat that the bot connected to Telegram Business works in, as in official Telegram: the bot, whether it
 * answers, may read or is paused here, Pause or Resume, and a menu to manage the bot or remove it from the chat. One of
 * the bars under the chat's header (MessagesController's CollapseListView), which gives it its card with Expressive
 * design.
 */
public final class XgramBusinessBotBar extends LinearLayout implements Destroyable {
  public static int height () {
    return Screen.dp(XgramExpressive.isEnabled() ? 56f : 48f); // a two line item
  }

  private final ViewController<?> controller;
  // Made for the first bot shown: few chats have one, and every chat has the (empty) bar
  private AvatarView avatar;
  private TextView name, status, toggle;

  private long chatId;
  private @Nullable TdApi.BusinessBotManageBar bar;
  /** Pause, Resume or Remove was sent: the button waits for the answer. */
  private boolean isBusy;

  public XgramBusinessBotBar (Context context, @NonNull ViewController<?> controller) {
    super(context);
    this.controller = controller;
    setOrientation(HORIZONTAL);
    setGravity(Gravity.CENTER_VERTICAL);
    setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height()));
    RippleSupport.setSimpleWhiteBackground(this, controller);
    Views.setClickable(this);
    setOnClickListener(v -> showOptions());
  }

  private void build () {
    final Context context = getContext();
    final boolean expressive = XgramExpressive.isEnabled(), rtl = Lang.rtl();

    avatar = new AvatarView(context);
    avatar.setLettersSizeDp(13f);
    final LayoutParams avatarParams = new LayoutParams(Screen.dp(32f), Screen.dp(32f));
    final int lead = Screen.dp(expressive ? 16f : 12f), gap = Screen.dp(12f);
    avatarParams.setMargins(rtl ? gap : lead, 0, rtl ? lead : gap, 0);
    avatar.setLayoutParams(avatarParams);
    controller.addThemeInvalidateListener(avatar);

    final int textGravity = (rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL;
    name = Views.newTextView(context, 15f, Theme.getColor(ColorId.text), textGravity, Views.TEXT_FLAG_BOLD);
    status = Views.newTextView(context, 13f, Theme.getColor(ColorId.textLight), textGravity, 0);
    if (expressive) {
      XgramExpressive.applyText(name, XgramExpressive.TS_LABEL_L, false);
      XgramExpressive.applyText(status, XgramExpressive.TS_BODY_S, false);
    }
    controller.addThemeTextColorListener(name, ColorId.text);
    controller.addThemeTextColorListener(status, ColorId.textLight);
    final LinearLayout texts = new LinearLayout(context);
    texts.setOrientation(VERTICAL);
    for (TextView line : new TextView[] {name, status}) {
      line.setSingleLine(true);
      line.setEllipsize(TextUtils.TruncateAt.END);
      line.setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      texts.addView(line);
    }
    texts.setLayoutParams(new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    // As the buttons of the other bars (TopBarView): a text button
    toggle = Views.newTextView(context, 15f, Theme.getColor(ColorId.textNeutral), Gravity.CENTER, Views.TEXT_FLAG_BOLD | Views.TEXT_FLAG_HORIZONTAL_PADDING);
    toggle.setSingleLine(true);
    controller.addThemeTextColorListener(toggle, ColorId.textNeutral);
    if (expressive) {
      XgramM3Chat.setThemedTextButtonBackground(toggle, ColorId.textNeutral);
      XgramExpressive.applyText(toggle, XgramExpressive.TS_LABEL_L, false);
    } else {
      toggle.setBackgroundResource(R.drawable.bg_btn_header);
    }
    toggle.setLayoutParams(new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, expressive ? Screen.dp(40f) : ViewGroup.LayoutParams.MATCH_PARENT));
    Views.setClickable(toggle);
    toggle.setOnClickListener(v -> togglePaused());

    final ImageView more = new ImageView(context);
    more.setScaleType(ImageView.ScaleType.CENTER);
    more.setImageResource(XgramIconPack.map(R.drawable.baseline_more_vert_24));
    more.setColorFilter(Theme.iconColor());
    controller.addThemeFilterListener(more, ColorId.icon);
    more.setContentDescription(Lang.getString(R.string.XgramBizBotOptions));
    if (expressive) {
      XgramAppMotion.iconButton(more);
    } else {
      more.setBackgroundResource(R.drawable.bg_btn_header);
    }
    more.setLayoutParams(new LayoutParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT));
    Views.setClickable(more);
    more.setOnClickListener(v -> showOptions());

    final View[] views = {avatar, texts, toggle, more};
    for (int i = 0; i < views.length; i++) {
      addView(views[rtl ? views.length - 1 - i : i]);
    }
  }

  /** The chat and its bot; the bar is only shown while there is one. */
  public void setBot (Tdlib tdlib, long chatId, @NonNull TdApi.BusinessBotManageBar bar) {
    if (avatar == null) {
      build();
    }
    this.chatId = chatId;
    this.bar = bar;
    avatar.setUser(tdlib, bar.botUserId, false);
    name.setText(tdlib.cache().userName(bar.botUserId));
    status.setText(Lang.getString(bar.isBotPaused ? R.string.XgramBizBotPaused : bar.canBotReply ? R.string.XgramBizBotAnswers : R.string.XgramBizBotReads));
    final String action = Lang.getString(bar.isBotPaused ? R.string.XgramBizBotResume : R.string.XgramBizBotPause);
    if (XgramExpressive.isEnabled()) {
      toggle.setText(action);
    } else {
      Views.setMediumText(toggle, Lang.uppercase(action));
    }
    setBusy(false);
  }

  private void setBusy (boolean isBusy) {
    this.isBusy = isBusy;
    toggle.setAlpha(isBusy ? .5f : 1f);
  }

  /** The bar changes by itself once Telegram has the answer (updateChatBusinessBotManageBar). */
  private void send (TdApi.Function<TdApi.Ok> function) {
    if (isBusy) {
      return;
    }
    setBusy(true);
    controller.tdlib().send(function, (ok, error) -> UI.post(() -> {
      setBusy(false);
      if (error != null) {
        UI.showError(error);
      }
    }));
  }

  private void togglePaused () {
    if (bar != null) {
      send(new TdApi.ToggleBusinessConnectedBotChatIsPaused(chatId, !bar.isBotPaused));
    }
  }

  private void showOptions () {
    final TdApi.BusinessBotManageBar bar = this.bar;
    if (bar == null) {
      return;
    }
    final IntList ids = new IntList(3), colors = new IntList(3), icons = new IntList(3);
    final ArrayList<String> titles = new ArrayList<>(3);
    if (!StringUtils.isEmpty(bar.manageUrl)) {
      ids.append(R.id.btn_xgramBizBotManage);
      titles.add(Lang.getString(R.string.XgramBizBotManage));
      colors.append(ViewController.OptionColor.NORMAL);
      icons.append(R.drawable.baseline_settings_24);
    }
    ids.append(R.id.btn_xgramBizBotRemove);
    titles.add(Lang.getString(R.string.XgramBizBotRemove));
    colors.append(ViewController.OptionColor.RED);
    icons.append(R.drawable.baseline_block_24);
    ids.append(R.id.btn_cancel);
    titles.add(Lang.getString(R.string.Cancel));
    colors.append(ViewController.OptionColor.NORMAL);
    icons.append(R.drawable.baseline_cancel_24);
    final long chatId = this.chatId;
    controller.showOptions(name.getText(), ids.get(), titles.toArray(new String[0]), colors.get(), icons.get(), (itemView, id) -> {
      if (id == R.id.btn_xgramBizBotManage) {
        controller.tdlib().ui().openUrl(controller, bar.manageUrl, new TdlibUi.UrlOpenParameters().disableInstantView());
      } else if (id == R.id.btn_xgramBizBotRemove) {
        confirmRemove(chatId);
      }
      return true;
    });
  }

  private void confirmRemove (long chatId) {
    controller.showConfirm(
      Lang.getString(R.string.XgramBizBotRemoveInfo, name.getText()), Lang.getString(R.string.XgramBizBotRemove),
      R.drawable.baseline_block_24, ViewController.OptionColor.RED,
      () -> send(new TdApi.RemoveBusinessConnectedBotFromChat(chatId))
    );
  }

  @Override
  public void performDestroy () {
    if (avatar != null) {
      avatar.performDestroy();
    }
  }
}
