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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAccountChips;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3Sheets;
import com.fahadali.xgram.appearance.XgramOptionDrawables;
import com.fahadali.xgram.chats.XgramCrossAccountForward;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.PopupLayout;
import org.thunderdog.challegram.widget.RootFrameLayout;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.Destroyable;

/**
 * The accounts in one sheet, in both designs: a tap switches, Add account is the last row, and Edit brings a handle to
 * drag each account to its place and a button to log it out. The sheet stays where it is meanwhile.
 */
public final class XgramAccountsSheet implements GlobalAccountListener {
  private static final float ROW_HEIGHT = 72f, PHOTO = 44f, SIDE = 16f, BUTTON = 48f;

  /** {@code edit}: with the handles and Log out from the start (Manage accounts). False: not possible now. */
  public static boolean show (@NonNull ViewController<?> c, boolean edit) {
    if (c.isDestroyed() || TdlibManager.instance().getActiveAccounts().isEmpty()) {
      return false;
    }
    new XgramAccountsSheet(c, edit).show();
    return true;
  }

  private final ViewController<?> c;
  private final Context context;
  private final boolean m3 = XgramExpressive.isEnabled();
  private final List<TdlibAccount> accounts = new ArrayList<>(TdlibManager.instance().getActiveAccounts());
  private final Adapter adapter = new Adapter();
  private final ItemTouchHelper dragHelper = new ItemTouchHelper(new Drag());
  private final PopupLayout popup;
  private boolean isEditing, isDragging;
  private TextView title, editButton;
  private RecyclerView list;
  private final List<Photo> photos = new ArrayList<>();

  private XgramAccountsSheet (ViewController<?> c, boolean edit) {
    this.c = c;
    this.context = c.context();
    this.isEditing = edit;
    this.popup = new PopupLayout(context);
  }

  private int textColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
  }

  private int quietColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.textDecentColor();
  }

  private int accentColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(org.thunderdog.challegram.theme.ColorId.textNeutral);
  }

  private int dangerColor () {
    return m3 ? XgramExpressive.color(XgramExpressive.ERROR) : Theme.getColor(org.thunderdog.challegram.theme.ColorId.textNegative);
  }

  private void text (TextView view, int style, float classicSize, boolean isMedium) {
    if (m3) {
      XgramExpressive.applyText(view, style, false);
    } else {
      view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, classicSize);
      view.setTypeface(isMedium ? Fonts.getRobotoMedium() : Fonts.getRobotoRegular());
    }
    view.setSingleLine(true);
    view.setEllipsize(TextUtils.TruncateAt.END);
  }

  // The sheet: as every sheet at most 640dp wide, its color on under the navigation bar, and the list scrolls if it must

  private final class Sheet extends LinearLayout implements RootFrameLayout.MarginModifier, Destroyable {
    Sheet (Context context) {
      super(context);
    }

    @Override
    public void setLayoutParams (ViewGroup.LayoutParams params) {
      if (m3) {
        XgramM3Sheets.centerSheet(params);
      }
      super.setLayoutParams(params);
    }

    @Override
    public void onApplyMarginInsets (View child, FrameLayout.LayoutParams params, Rect legacyInsets, Rect insets, Rect insetsWithoutIme) {
      Views.setMargins(params, insets.left, insets.top, insets.right, 0);
      Views.setPaddingBottom(this, Screen.dp(8f) + insetsWithoutIme.bottom);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      super.onMeasure(m3 ? XgramM3Sheets.sheetWidthSpec(widthMeasureSpec) : widthMeasureSpec, heightMeasureSpec);
    }

    /** The sheet is gone. */
    @Override
    public void performDestroy () {
      for (Photo photo : photos) { // those of rows out of sight too
        photo.performDestroy();
      }
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      TdlibManager.instance().global().addAccountListener(XgramAccountsSheet.this);
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      TdlibManager.instance().global().removeAccountListener(XgramAccountsSheet.this);
    }
  }

  private void show () {
    final Sheet sheet = new Sheet(context);
    sheet.setOrientation(LinearLayout.VERTICAL);
    sheet.setLayoutDirection(Lang.rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
    sheet.setClickable(true);
    final GradientDrawable background = new GradientDrawable();
    final float corner = m3 ? Screen.dp(28f) : 0f;
    background.setCornerRadii(new float[] {corner, corner, corner, corner, 0, 0, 0, 0});
    background.setColor(m3 ? XgramM3Sheets.sheetColor() : Theme.fillingColor());
    sheet.setBackground(background);
    sheet.setPadding(0, Screen.dp(m3 ? 22f : 8f), 0, Screen.dp(8f) + c.context().getRootView().getSystemInsetsWithoutIme().bottom);

    if (m3) {
      final View handle = new View(context);
      final GradientDrawable shape = new GradientDrawable();
      shape.setCornerRadius(Screen.dp(2f));
      shape.setColor(XgramExpressive.withAlpha(quietColor(), .4f));
      handle.setBackground(shape);
      final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Screen.dp(32f), Screen.dp(4f));
      params.gravity = Gravity.CENTER_HORIZONTAL;
      params.bottomMargin = Screen.dp(10f);
      sheet.addView(handle, params);
    }

    final LinearLayout header = new LinearLayout(context);
    header.setGravity(Gravity.CENTER_VERTICAL);
    title = new TextView(context);
    text(title, XgramExpressive.TS_TITLE_L, 20f, true);
    title.setTextColor(textColor());
    header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    editButton = new TextView(context);
    text(editButton, XgramExpressive.TS_LABEL_L, 15f, true);
    editButton.setTextColor(accentColor());
    editButton.setGravity(Gravity.CENTER);
    editButton.setMinWidth(Screen.dp(BUTTON));
    editButton.setPadding(Screen.dp(12f), 0, Screen.dp(12f), 0);
    editButton.setBackground(ripple(24f));
    editButton.setOnClickListener(v -> setEditing(!isEditing));
    header.addView(editButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(BUTTON)));
    header.setPaddingRelative(Screen.dp(24f), 0, Screen.dp(12f), 0);
    sheet.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

    list = new RecyclerView(context);
    list.setLayoutManager(new LinearLayoutManager(context));
    list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
    list.setItemViewCacheSize(0); // a row that comes back is bound again: with or without the handles, as Edit says
    list.setAdapter(adapter);
    dragHelper.attachToRecyclerView(list);
    sheet.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    updateHeader();

    sheet.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
    sheet.measure(View.MeasureSpec.makeMeasureSpec(Screen.currentWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Screen.currentHeight(), View.MeasureSpec.AT_MOST));
    popup.init(true);
    popup.setNeedRootInsets();
    if (m3) {
      popup.xgramSetSheetDrag(true);
    }
    popup.showSimplePopupView(sheet, sheet.getMeasuredHeight());
  }

  private android.graphics.drawable.Drawable ripple (float cornerDp) {
    final GradientDrawable mask = new GradientDrawable();
    mask.setCornerRadius(Screen.dp(cornerDp));
    mask.setColor(0xff000000);
    return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(XgramExpressive.withAlpha(quietColor(), .12f)), null, mask);
  }

  private void setEditing (boolean isEditing) {
    if (this.isEditing != isEditing) {
      this.isEditing = isEditing;
      updateHeader();
      for (int i = 0; i < list.getChildCount(); i++) {
        if (list.getChildAt(i) instanceof Row) {
          ((Row) list.getChildAt(i)).updateMode();
        }
      }
    }
  }

  private void updateHeader () {
    title.setText(Lang.getString(isEditing ? R.string.XgramNavAccountsManage : R.string.XgramNavSwitchAccount));
    editButton.setText(Lang.getString(isEditing ? R.string.Done : R.string.edit));
  }

  // What the rows do

  private void choose (TdlibAccount account) {
    if (isEditing || isDragging || popup.isWindowHidden()) {
      return; // beside the handle or Log out: nothing, not another account
    }
    if (account.id != account.context().preferredAccountId()) {
      account.context().changePreferredAccountId(account.id, TdlibManager.SWITCH_REASON_USER_CLICK);
    }
    popup.hideWindow(true);
  }

  private void add () {
    if (!isDragging && !popup.isWindowHidden()) {
      popup.hideWindow(true);
      if (!c.isDestroyed()) {
        c.context().currentTdlib().ui().addAccount(c.context(), true, false);
      }
    }
  }

  private void logOut (TdlibAccount account) {
    if (!isDragging && !popup.isWindowHidden()) {
      popup.hideWindow(true);
      if (!c.isDestroyed()) {
        TdlibUi.removeAccount(c, account); // asks first
      }
    }
  }

  /** The list as it is on the sheet now, kept. */
  private void saveOrder (TdlibAccount moved) {
    final TdlibManager manager = TdlibManager.instance();
    final int from = manager.getActiveAccounts().indexOf(moved), to = accounts.indexOf(moved);
    if (from != -1 && to != -1 && to < manager.getActiveAccounts().size() && from != to) {
      manager.moveAccount(from, to);
      manager.saveAccountOrders();
    }
  }

  private boolean moveBy (TdlibAccount account, int step) {
    final int from = accounts.indexOf(account), to = from + step;
    if (from == -1 || to < 0 || to >= accounts.size()) {
      return false;
    }
    accounts.add(to, accounts.remove(from));
    adapter.notifyItemMoved(from, to);
    saveOrder(account);
    return true;
  }

  private final class Drag extends ItemTouchHelper.Callback {
    private @Nullable TdlibAccount moved;

    @Override
    public boolean isLongPressDragEnabled () {
      return false; // by the handle
    }

    @Override
    public boolean isItemViewSwipeEnabled () {
      return false;
    }

    @Override
    public int getMovementFlags (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder) {
      return isEditing && holder.itemView instanceof Row && ((Row) holder.itemView).account != null ? makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) : 0;
    }

    @Override
    public boolean onMove (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder, @NonNull RecyclerView.ViewHolder target) {
      final int from = holder.getBindingAdapterPosition(), to = target.getBindingAdapterPosition();
      if (from < 0 || to < 0 || from >= accounts.size() || to >= accounts.size()) {
        return false; // Add account stays the last
      }
      moved = accounts.remove(from);
      accounts.add(to, moved);
      adapter.notifyItemMoved(from, to);
      return true;
    }

    @Override
    public void onSelectedChanged (@Nullable RecyclerView.ViewHolder holder, int state) {
      super.onSelectedChanged(holder, state);
      if (state == ItemTouchHelper.ACTION_STATE_DRAG && holder != null) {
        isDragging = true;
        ((Row) holder.itemView).setLifted(true);
      }
    }

    @Override
    public void clearView (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder) {
      super.clearView(rv, holder);
      isDragging = false;
      ((Row) holder.itemView).setLifted(false);
      final TdlibAccount account = moved;
      moved = null;
      if (account != null) {
        saveOrder(account);
      }
      sync();
    }

    @Override
    public void onSwiped (@NonNull RecyclerView.ViewHolder holder, int direction) { }
  }

  // The accounts change while the sheet is there

  @SuppressLint("NotifyDataSetChanged")
  private void sync () {
    UI.post(() -> {
      if (isDragging || popup.isWindowHidden()) {
        return;
      }
      final List<TdlibAccount> now = new ArrayList<>(TdlibManager.instance().getActiveAccounts());
      if (!now.equals(accounts)) {
        accounts.clear();
        accounts.addAll(now);
      }
      if (!list.isComputingLayout()) {
        adapter.notifyDataSetChanged();
      }
    });
  }

  @Override
  public void onActiveAccountRemoved (TdlibAccount account, int position) {
    sync();
  }

  @Override
  public void onActiveAccountAdded (TdlibAccount account, int position) {
    sync();
  }

  @Override
  public void onAccountProfileChanged (TdlibAccount account, TdApi.User profile, boolean isCurrent, boolean isLoaded) {
    sync();
  }

  @Override
  public void onAccountProfilePhotoChanged (TdlibAccount account, boolean big, boolean isCurrent) {
    if (!big) {
      sync();
    }
  }

  // The rows

  private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    @Override
    public int getItemCount () {
      return accounts.size() + 1; // and Add account
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      final Row row = new Row(context);
      final RecyclerView.ViewHolder holder = new RecyclerView.ViewHolder(row) { };
      row.setHolder(holder);
      return holder;
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position) {
      ((Row) holder.itemView).bind(position < accounts.size() ? accounts.get(position) : null);
    }
  }

  /** The account's photo in the avatars' own shape; the plus of Add account. */
  private final class Photo extends View implements Destroyable {
    private final AvatarReceiver receiver = new AvatarReceiver(this);
    private final android.graphics.drawable.Drawable plus = org.thunderdog.challegram.tool.Drawables.get(getResources(), R.drawable.baseline_add_24);
    private boolean hasAccount;

    Photo (Context context) {
      super(context);
    }

    void set (@Nullable TdlibAccount account) {
      hasAccount = account != null;
      if (account != null) {
        receiver.requestAccount(account.tdlib(), account.id, AvatarReceiver.Options.NONE);
      } else {
        receiver.clear();
      }
      invalidate();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      receiver.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      receiver.detach();
    }

    @Override
    public void performDestroy () {
      receiver.destroy();
    }

    @Override
    protected void onDraw (@NonNull Canvas c) {
      if (hasAccount) {
        receiver.setBounds(0, 0, getWidth(), getHeight());
        if (receiver.needPlaceholder()) {
          receiver.drawPlaceholder(c);
        }
        receiver.draw(c);
      } else if (plus != null) {
        org.thunderdog.challegram.tool.Drawables.draw(c, plus, (getWidth() - plus.getMinimumWidth()) / 2f, (getHeight() - plus.getMinimumHeight()) / 2f, org.thunderdog.challegram.tool.Paints.getPorterDuffPaint(accentColor()));
      }
    }
  }

  private final class Row extends FrameLayout {
    private final LinearLayout content;
    private final Photo photo;
    private final TextView name, info;
    private final ImageView state, logOut, handle;
    private final GradientDrawable container = new GradientDrawable();
    private RecyclerView.ViewHolder holder;
    private int moveUp = View.NO_ID, moveDown = View.NO_ID;
    @Nullable TdlibAccount account;

    Row (Context context) {
      super(context);
      setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(ROW_HEIGHT)));
      content = new LinearLayout(context);
      content.setGravity(Gravity.CENTER_VERTICAL);
      content.setPaddingRelative(Screen.dp(SIDE), 0, Screen.dp(4f), 0);
      container.setCornerRadius(Screen.dp(m3 ? XgramExpressive.CORNER_L : 0f));
      content.setBackground(container);
      content.setForeground(ripple(m3 ? XgramExpressive.CORNER_L : 0f));
      final LayoutParams contentParams = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      if (m3) {
        contentParams.setMargins(Screen.dp(8f), Screen.dp(2f), Screen.dp(8f), Screen.dp(2f));
      }
      addView(content, contentParams);

      photo = new Photo(context);
      photos.add(photo);
      content.addView(photo, new LinearLayout.LayoutParams(Screen.dp(PHOTO), Screen.dp(PHOTO)));
      final LinearLayout texts = new LinearLayout(context);
      texts.setOrientation(LinearLayout.VERTICAL);
      name = new TextView(context);
      text(name, XgramExpressive.TS_BODY_L, 16f, true);
      texts.addView(name);
      info = new TextView(context);
      text(info, XgramExpressive.TS_BODY_M, 14f, false);
      info.setTextDirection(View.TEXT_DIRECTION_LTR); // a phone number or a username
      texts.addView(info);
      final LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      textParams.setMarginStart(Screen.dp(16f));
      textParams.setMarginEnd(Screen.dp(8f));
      content.addView(texts, textParams);

      state = button(0);
      state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      logOut = button(R.drawable.baseline_logout_24);
      logOut.setBackground(ripple(24f));
      logOut.setColorFilter(dangerColor());
      logOut.setOnClickListener(v -> {
        if (account != null) {
          logOut(account);
        }
      });
      handle = button(R.drawable.baseline_drag_handle_24);
      handle.setColorFilter(quietColor());
      handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // Move up and Move down instead
      handle.setOnTouchListener((v, e) -> {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && isEditing && accounts.size() > 1) {
          dragHelper.startDrag(holder);
          return true;
        }
        return false;
      });
      content.setOnClickListener(v -> {
        if (account != null) {
          choose(account);
        } else {
          add();
        }
      });
    }

    private ImageView button (@DrawableRes int icon) {
      final ImageView view = new ImageView(getContext());
      view.setScaleType(ImageView.ScaleType.CENTER);
      if (icon != 0) {
        view.setImageResource(icon);
      }
      content.addView(view, new LinearLayout.LayoutParams(Screen.dp(BUTTON), Screen.dp(BUTTON)));
      return view;
    }

    void setHolder (RecyclerView.ViewHolder holder) {
      this.holder = holder;
    }

    void setLifted (boolean isLifted) {
      setElevation(isLifted ? Screen.dp(3f) : 0f);
      updateContainer(isLifted);
    }

    private boolean isCurrent () {
      return account != null && account.id == account.context().preferredAccountId();
    }

    private void updateContainer (boolean isLifted) {
      container.setColor(m3 && isCurrent() ? XgramExpressive.color(XgramExpressive.SECONDARY_CONTAINER) :
        isLifted ? m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGHEST) : Theme.fillingColor() : 0);
    }

    void bind (@Nullable TdlibAccount account) {
      this.account = account;
      photo.set(account);
      if (account == null) {
        name.setText(Lang.getString(R.string.XgramNavRailAddAccount));
        name.setTextColor(accentColor());
        info.setVisibility(View.GONE);
      } else {
        final String accountName = XgramCrossAccountForward.accountName(account), about = about(account);
        name.setText(Lang.getDebugString(accountName, account.isDebug()));
        final boolean onContainer = m3 && isCurrent();
        name.setTextColor(onContainer ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : textColor());
        info.setText(about);
        info.setTextColor(onContainer ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : quietColor());
        info.setVisibility(about.isEmpty() ? View.GONE : View.VISIBLE);
        logOut.setContentDescription(Lang.getString(R.string.LogOut) + ", " + accountName);
      }
      updateContainer(false);
      updateMode();
    }

    /** Its username, or its phone number unless that is hidden (Privacy and security › This device). */
    private String about (TdlibAccount account) {
      final String username = account.getUsername();
      if (!StringUtils.isEmpty(username)) {
        return "@" + username;
      }
      final String phone = XgramSettings.instance().hidePhone() ? null : account.getPhoneNumber();
      return StringUtils.isEmpty(phone) ? "" : Strings.formatPhone(phone);
    }

    void updateMode () {
      final boolean isEditing = XgramAccountsSheet.this.isEditing && account != null;
      logOut.setVisibility(isEditing ? View.VISIBLE : View.GONE);
      handle.setVisibility(isEditing && accounts.size() > 1 ? View.VISIBLE : View.GONE);
      final int unread = account != null && !isCurrent() ? XgramAccountChips.unreadChats(account) : 0;
      if (isEditing || account == null || (!isCurrent() && unread == 0)) {
        state.setVisibility(View.GONE);
      } else if (isCurrent()) {
        state.setVisibility(View.VISIBLE);
        state.setImageResource(R.drawable.baseline_check_24);
        state.setColorFilter(m3 ? XgramExpressive.color(XgramExpressive.ON_SECONDARY_CONTAINER) : accentColor());
      } else {
        state.setVisibility(View.VISIBLE);
        state.clearColorFilter();
        state.setImageDrawable(XgramOptionDrawables.unreadBadge(getContext(), unread, XgramAccountChips.isUnreadMuted(account)));
      }
      content.setClickable(!isEditing);
      content.setSelected(isCurrent());
      content.setContentDescription(account == null ? name.getText() : unread > 0 ? name.getText() + ", " + Lang.getString(R.string.CategoryUnread) + " " + unread : name.getText());
      ViewCompat.removeAccessibilityAction(content, moveUp);
      ViewCompat.removeAccessibilityAction(content, moveDown);
      moveUp = moveDown = View.NO_ID;
      if (isEditing && accounts.size() > 1) {
        final TdlibAccount account = this.account;
        moveUp = ViewCompat.addAccessibilityAction(content, Lang.getString(R.string.XgramComposeMoveUp), (view, arguments) -> moveBy(account, -1));
        moveDown = ViewCompat.addAccessibilityAction(content, Lang.getString(R.string.XgramComposeMoveDown), (view, arguments) -> moveBy(account, 1));
      }
    }
  }
}
