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
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.DoubleTextWrapper;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.ui.EditBaseController;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.SettingsAdapter;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;

/** What an administrator of a community may do: one switch for each right, saved with the check button. */
public final class XgramCommunityAdminController extends EditBaseController<XgramCommunityAdminController.Args> implements View.OnClickListener {
  public static final class Args {
    public final long communityId, userId;
    /** The rights they have now, or null for a new administrator. */
    @Nullable public final TdApi.CommunityAdministratorRights rights;
    public final Runnable onChanged;

    public Args (long communityId, long userId, @Nullable TdApi.CommunityAdministratorRights rights, Runnable onChanged) {
      this.communityId = communityId;
      this.userId = userId;
      this.rights = rights;
      this.onChanged = onChanged;
    }
  }

  private SettingsAdapter adapter;
  private boolean changeInfo, editChats, promote, ban;

  public XgramCommunityAdminController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public void setArguments (Args args) {
    super.setArguments(args);
    if (args.rights != null) {
      changeInfo = args.rights.canChangeInfo;
      editChats = args.rights.canEditChatList;
      promote = args.rights.canPromoteMembers;
      ban = args.rights.canBanMembers;
    } else {
      // A new one: everything you can give, but not making others administrators (as for groups)
      TdApi.CommunityAdministratorRights mine = XgramCommunityManage.rights(tdlib, args.communityId);
      changeInfo = mine != null && mine.canChangeInfo;
      editChats = mine != null && mine.canEditChatList;
      ban = mine != null && mine.canBanMembers;
    }
  }

  @Override
  public int getId () {
    return R.id.controller_xgramCommunityAdmin;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(isNew() ? R.string.XgramCommunityAddAdmin : R.string.XgramCommunityAdminRights);
  }

  private boolean isNew () {
    return getArgumentsStrict().rights == null;
  }

  private boolean hasChanges () {
    TdApi.CommunityAdministratorRights rights = getArgumentsStrict().rights;
    return rights == null || changeInfo != rights.canChangeInfo || editChats != rights.canEditChatList || promote != rights.canPromoteMembers || ban != rights.canBanMembers;
  }

  /** You can only give (or take) what you have yourself. */
  private boolean canGive (int id) {
    TdApi.CommunityAdministratorRights mine = XgramCommunityManage.rights(tdlib, getArgumentsStrict().communityId);
    if (mine == null) {
      return false;
    }
    if (id == R.id.btn_xgramCommunityRightInfo) {
      return mine.canChangeInfo;
    } else if (id == R.id.btn_xgramCommunityRightChats) {
      return mine.canEditChatList;
    } else if (id == R.id.btn_xgramCommunityRightBan) {
      return mine.canBanMembers;
    }
    return mine.canPromoteMembers;
  }

  private boolean valueOf (int id) {
    if (id == R.id.btn_xgramCommunityRightInfo) {
      return changeInfo;
    } else if (id == R.id.btn_xgramCommunityRightChats) {
      return editChats;
    } else if (id == R.id.btn_xgramCommunityRightBan) {
      return ban;
    }
    return promote;
  }

  @Override
  protected int getRecyclerBackgroundColorId () {
    return ColorId.background;
  }

  @Override
  protected void onCreateView (Context context, FrameLayoutFix contentView, RecyclerView recyclerView) {
    setDoneIcon(R.drawable.baseline_check_24);
    setInstantDoneVisible(hasChanges());
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        final int id = item.getId();
        if (id == R.id.btn_xgramCommunityDemote) {
          view.setIconColorId(ColorId.textNegative);
          return;
        }
        view.setIconColorId(ColorId.icon);
        if (view.getToggler() != null) {
          view.getToggler().setRadioEnabled(valueOf(id), isUpdate);
          XgramCommunityManage.setClickable(view, canGive(id));
        }
      }
    };
    final List<ListItem> items = new ArrayList<>();
    final DoubleTextWrapper wrapper = new DoubleTextWrapper(tdlib, getArgumentsStrict().userId, false);
    final CharSequence subtitle = XgramCommunityManage.nameOf(tdlib, getArgumentsStrict().communityId);
    wrapper.setForcedSubtitle(subtitle);
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    ListItem userItem = new ListItem(ListItem.TYPE_CHAT_SMALL, R.id.btn_xgramCommunityRow).setData(wrapper);
    if (XgramExpressive.isEnabled()) {
      userItem.setStringValue(subtitle);
    }
    items.add(userItem);
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramCommunityRightsHeader));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCommunityRightInfo, R.drawable.baseline_edit_24, R.string.XgramCommunityRightInfo));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCommunityRightChats, R.drawable.baseline_group_24, R.string.XgramCommunityRightChats));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCommunityRightBan, R.drawable.baseline_block_24, R.string.XgramCommunityRightBan));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCommunityRightPromote, R.drawable.baseline_stars_24, R.string.XgramCommunityRightPromote));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramCommunityRightsInfo));

    if (!isNew()) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramCommunityDemote, R.drawable.baseline_remove_circle_24, R.string.XgramCommunityDemote).setTextColorId(ColorId.textNegative));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    adapter.setItems(items, false);
    recyclerView.setAdapter(adapter);
  }

  @Override
  public void onClick (View v) {
    final int id = v.getId();
    if (isDoneInProgress()) {
      return;
    }
    if (id == R.id.btn_xgramCommunityRow) {
      tdlib.ui().openPrivateProfile(this, getArgumentsStrict().userId, null);
    } else if (id == R.id.btn_xgramCommunityDemote) {
      final Args args = getArgumentsStrict();
      showConfirm(Lang.getStringBold(R.string.XgramCommunityDemoteConfirm, tdlib.cache().userName(args.userId), XgramCommunityManage.nameOf(tdlib, args.communityId)), Lang.getString(R.string.XgramCommunityDemote), R.drawable.baseline_remove_circle_24, OptionColor.RED, () -> save(null));
    } else if (canGive(id)) {
      final boolean value = adapter.toggleView(v);
      if (id == R.id.btn_xgramCommunityRightInfo) {
        changeInfo = value;
      } else if (id == R.id.btn_xgramCommunityRightChats) {
        editChats = value;
      } else if (id == R.id.btn_xgramCommunityRightBan) {
        ban = value;
      } else if (id == R.id.btn_xgramCommunityRightPromote) {
        promote = value;
      }
      adapter.updateValuedSettingById(id);
      setDoneVisible(hasChanges());
    }
  }

  @Override
  protected boolean onDoneClick () {
    if (!isDoneInProgress()) {
      save(new TdApi.CommunityAdministratorRights(true, changeInfo, editChats, promote, ban));
    }
    return true;
  }

  /** null: no administrator any more. */
  private void save (@Nullable TdApi.CommunityAdministratorRights rights) {
    final Args args = getArgumentsStrict();
    setDoneInProgress(true);
    tdlib.send(new TdApi.SetCommunityMemberAdministratorRights(args.communityId, args.userId, rights), (ok, error) -> {
      if (error != null) {
        XgramCommunityManage.showError(error);
        runOnUiThreadOptional(() -> setDoneInProgress(false));
        return;
      }
      XgramCommunityManage.reload(tdlib, args.communityId);
      runOnUiThreadOptional(() -> {
        args.onChanged.run();
        NavigationController navigation = navigationController();
        if (navigation == null || navigation.getCurrentStackItem() != this || !navigateBack()) {
          setDoneInProgress(false);
        }
      });
    });
  }
}
