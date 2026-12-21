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

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3Sheets;
import com.fahadali.xgram.login.QrLoginController;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.PopupLayout;
import org.thunderdog.challegram.widget.RootFrameLayout;

import me.vkryl.android.widget.FrameLayoutFix;

/**
 * XGram, as Telegram: a profile's QR code (its t.me link) in a bottom sheet, with Share and Copy link under it. Opened
 * from the username row of a profile.
 */
public final class XgramQrSheet {
  private XgramQrSheet () { }

  private static final float QR_SIZE = 232f, QR_PADDING = 14f, QR_MIN_SIZE = 112f, SHEET_BOTTOM = 20f;

  /**
   * The sheet: at most 640dp wide and centered with Expressive design, as every sheet; its color goes on under the
   * navigation bar, whatever that takes; and in a short window (a phone in landscape) the code gets smaller, so Share
   * and Copy link stay on the screen.
   */
  private static final class Sheet extends LinearLayout implements RootFrameLayout.MarginModifier {
    private final boolean m3;
    View qr;

    Sheet (Context context, boolean m3) {
      super(context);
      this.m3 = m3;
    }

    @Override
    public void setLayoutParams (ViewGroup.LayoutParams params) {
      if (m3) {
        XgramM3Sheets.centerSheet(params);
      }
      super.setLayoutParams(params);
    }

    void setBottomInset (int inset) {
      Views.setPaddingBottom(this, Screen.dp(SHEET_BOTTOM) + inset);
    }

    @Override
    public void onApplyMarginInsets (View child, FrameLayout.LayoutParams params, Rect legacyInsets, Rect insets, Rect insetsWithoutIme) {
      Views.setMargins(params, insets.left, insets.top, insets.right, 0);
      setBottomInset(insetsWithoutIme.bottom);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      if (m3) {
        widthMeasureSpec = XgramM3Sheets.sheetWidthSpec(widthMeasureSpec);
      }
      final int full = Screen.dp(QR_SIZE) + Screen.dp(QR_PADDING) * 2;
      final ViewGroup.LayoutParams qrParams = qr.getLayoutParams();
      qrParams.width = qrParams.height = full;
      super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
      if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
        final int over = getMeasuredHeight() - MeasureSpec.getSize(heightMeasureSpec);
        if (over > 0) {
          qrParams.width = qrParams.height = Math.max(Screen.dp(QR_MIN_SIZE), full - over);
          super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
      }
    }
  }

  public static void show (@NonNull ViewController<?> c, @NonNull String title, @NonNull String link) {
    final Context context = c.context();
    final boolean m3 = XgramExpressive.isEnabled();
    final int surface = m3 ? XgramM3Sheets.sheetColor() : Theme.fillingColor();
    final int onSurface = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();

    final Bitmap bitmap = QrLoginController.encode(link, Screen.dp(QR_SIZE), 0);
    if (bitmap == null) {
      UI.showToast(R.string.Error, android.widget.Toast.LENGTH_SHORT);
      return;
    }

    final Sheet sheet = new Sheet(context, m3);
    sheet.setOrientation(LinearLayout.VERTICAL);
    sheet.setGravity(Gravity.CENTER_HORIZONTAL);
    sheet.setClickable(true);
    final GradientDrawable background = new GradientDrawable();
    final float corner = Screen.dp(m3 ? 28f : 12f);
    background.setCornerRadii(new float[] {corner, corner, corner, corner, 0, 0, 0, 0});
    background.setColor(surface);
    sheet.setBackground(background);
    sheet.setPadding(Screen.dp(24f), Screen.dp(m3 ? 22f : 18f), Screen.dp(24f), 0);
    sheet.setBottomInset(c.context().getRootView().getSystemInsetsWithoutIme().bottom);

    if (m3) {
      // the sheet's drag handle
      View handle = new View(context);
      GradientDrawable handleShape = new GradientDrawable();
      handleShape.setCornerRadius(Screen.dp(2f));
      handleShape.setColor(XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT));
      handle.setBackground(handleShape);
      handle.setAlpha(.4f);
      LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(Screen.dp(32f), Screen.dp(4f));
      handleParams.bottomMargin = Screen.dp(18f);
      sheet.addView(handle, handleParams);
    }

    TextView titleView = new TextView(context);
    titleView.setText(title);
    titleView.setTextColor(onSurface);
    titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20f);
    titleView.setTypeface(Fonts.getRobotoMedium());
    titleView.setGravity(Gravity.CENTER);
    titleView.setSingleLine(true);
    titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    titleParams.bottomMargin = Screen.dp(18f);
    sheet.addView(titleView, titleParams);

    // The code on white whatever the theme (scanners read dark on light)
    ImageView qr = new ImageView(context);
    qr.setImageBitmap(bitmap);
    qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
    GradientDrawable card = new GradientDrawable();
    card.setCornerRadius(Screen.dp(m3 ? 24f : 8f));
    card.setColor(0xffffffff);
    qr.setBackground(card);
    final int padding = Screen.dp(QR_PADDING);
    qr.setPadding(padding, padding, padding, padding);
    final int qrSize = Screen.dp(QR_SIZE) + padding * 2;
    LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(qrSize, qrSize);
    qrParams.bottomMargin = Screen.dp(20f);
    sheet.addView(qr, qrParams);
    sheet.qr = qr;

    final PopupLayout[] popupRef = new PopupLayout[1];
    LinearLayout buttons = new LinearLayout(context);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    buttons.addView(button(context, m3, Lang.getString(R.string.Share), v -> {
      if (popupRef[0] != null) popupRef[0].hideWindow(true);
      Intents.shareText(link);
    }), buttonParams(false));
    buttons.addView(button(context, m3, Lang.getString(R.string.CopyLink), v -> {
      UI.copyText(link, R.string.CopiedLink);
      if (popupRef[0] != null) popupRef[0].hideWindow(true);
    }), buttonParams(true));
    sheet.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    sheet.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
    sheet.measure(View.MeasureSpec.makeMeasureSpec(Screen.currentWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Screen.currentHeight(), View.MeasureSpec.AT_MOST));

    PopupLayout popup = new PopupLayout(context);
    popupRef[0] = popup;
    popup.init(true);
    popup.setNeedRootInsets();
    if (m3) {
      popup.xgramSetSheetDrag(true);
    }
    popup.showSimplePopupView(sheet, sheet.getMeasuredHeight());
  }

  private static LinearLayout.LayoutParams buttonParams (boolean second) {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Screen.dp(48f), 1f);
    if (second) {
      params.leftMargin = Screen.dp(8f);
    }
    return params;
  }

  private static TextView button (Context context, boolean m3, String text, View.OnClickListener onClick) {
    TextView view = new TextView(context);
    view.setText(text);
    view.setGravity(Gravity.CENTER);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    view.setTypeface(Fonts.getRobotoMedium());
    GradientDrawable shape = new GradientDrawable();
    shape.setCornerRadius(Screen.dp(m3 ? 24f : 6f));
    shape.setColor(m3 ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) : Theme.fillingColor());
    if (!m3) {
      shape.setStroke(Screen.dp(1f), Theme.separatorColor());
    }
    view.setTextColor(m3 ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.textAccentColor());
    view.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22808080), shape, null));
    view.setOnClickListener(onClick);
    return view;
  }
}
