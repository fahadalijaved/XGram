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
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fahadali.xgram.files.XgramStickerZip;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGStickerSetInfo;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.ui.ShareController;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.DoubleTextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import me.vkryl.core.collection.IntList;

/**
 * XGram: several sticker or emoji packs at once: share their links, archive (or restore) them, remove them, or save each
 * as a ZIP. A page of its own, opened from the packs' list where it is now: there a long press already moves a pack.
 */
public final class XgramPacksSelectController extends RecyclerViewController<XgramPacksSelectController.Args> implements View.OnClickListener, MoreDelegate {
  private static final int ARCHIVED_PAGE = 100;

  public static final class Args {
    final TdApi.StickerType type;
    final boolean isArchived;
    private long startSetId;
    private int startTop;

    public Args (TdApi.StickerType type, boolean isArchived) {
      this.type = type;
      this.isArchived = isArchived;
    }

    /** Opens with this pack {@code top} px below the app bar. */
    public void startAt (long setId, int top) {
      this.startSetId = setId;
      this.startTop = top;
    }
  }

  private SettingsAdapter adapter;
  /** Null until loaded. */
  private @Nullable List<TGStickerSetInfo> sets;
  private final Set<Long> selected = new LinkedHashSet<>();
  /** The packs are being archived, restored or removed, one after another. */
  private boolean isChanging;

  public XgramPacksSelectController (Context context, Tdlib tdlib) {
    super(context, tdlib);
    setName(R.string.XgramPacksSelect);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramPacksSelect;
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  @Override
  public boolean passNameToHeader () {
    return true; // the title counts what is selected
  }

  @Override
  public boolean xgramAllowsLargeTitle () {
    return false; // the count has to stay in sight
  }

  // App bar

  @Override
  protected int getMenuId () {
    return R.id.menu_xgramPacksSelect;
  }

  @Override
  protected boolean allowMenuReuse () {
    return false; // the buttons depend on the list this page was opened from
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id != R.id.menu_xgramPacksSelect) {
      super.fillMenuItems(id, header, menu);
      return;
    }
    final int visibility = canAct() ? View.VISIBLE : View.GONE;
    final int color = getHeaderIconColorId();
    header.addButton(menu, R.id.btn_xgramPacksArchive, isArchived() ? R.drawable.baseline_unarchive_24 : R.drawable.baseline_archive_24, color, this, Screen.dp(49f)).setVisibility(visibility);
    header.addButton(menu, R.id.btn_xgramPacksDelete, R.drawable.baseline_delete_24, color, this, Screen.dp(49f)).setVisibility(visibility);
    header.addMoreButton(menu, this).setVisibility(hasPacks() ? View.VISIBLE : View.GONE);
  }

  private void updateAppBar () {
    setName(selected.isEmpty() ? Lang.getString(R.string.XgramPacksSelect) : String.valueOf(selected.size()));
    if (headerView != null) {
      final int visibility = canAct() ? View.VISIBLE : View.GONE;
      headerView.updateButton(R.id.menu_xgramPacksSelect, R.id.btn_xgramPacksArchive, visibility, 0);
      headerView.updateButton(R.id.menu_xgramPacksSelect, R.id.btn_xgramPacksDelete, visibility, 0);
      headerView.updateButton(R.id.menu_xgramPacksSelect, R.id.menu_btn_more, hasPacks() ? View.VISIBLE : View.GONE, 0);
    }
  }

  private boolean canAct () {
    return !selected.isEmpty() && !isChanging;
  }

  private boolean hasPacks () {
    return sets != null && !sets.isEmpty() && !isChanging;
  }

  private boolean isArchived () {
    return getArgumentsStrict().isArchived;
  }

  private boolean isEmoji () {
    return getArgumentsStrict().type instanceof TdApi.StickerTypeCustomEmoji;
  }

  private boolean isMasks () {
    return getArgumentsStrict().type instanceof TdApi.StickerTypeMask;
  }

  @Override
  public void onMenuItemPressed (int id, View view) {
    if (id == R.id.btn_xgramPacksArchive) {
      if (isArchived()) {
        change(true, false);
      } else {
        showConfirm(Lang.getString(isMasks() ? R.string.XgramPacksArchiveMasksConfirm : R.string.XgramPacksArchiveConfirm, count(selected.size())), Lang.getString(R.string.ArchiveStickerSetAction), R.drawable.baseline_archive_24, OptionColor.NORMAL, () -> change(false, true));
      }
    } else if (id == R.id.btn_xgramPacksDelete) {
      showConfirm(Lang.getString(R.string.XgramPacksDeleteConfirm, count(selected.size())), Lang.getString(R.string.RemoveStickerSetAction), R.drawable.baseline_delete_24, OptionColor.RED, () -> change(false, false));
    } else {
      super.onMenuItemPressed(id, view);
    }
  }

  @Override
  protected void openMoreMenu () {
    if (!hasPacks()) {
      return;
    }
    final IntList ids = new IntList(3);
    final StringList titles = new StringList(3);
    if (canAct()) {
      ids.append(R.id.btn_xgramPacksShare);
      titles.append(R.string.XgramPacksShare);
      ids.append(R.id.btn_xgramPacksZip);
      titles.append(R.string.XgramStickerZip);
    }
    ids.append(R.id.btn_xgramPacksAll);
    titles.append(isAllSelected() ? R.string.XgramPacksNone : R.string.XgramPacksAll);
    showMore(ids.get(), titles.get(), 0);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (!hasPacks()) {
      return;
    }
    if (id == R.id.btn_xgramPacksShare) {
      share();
    } else if (id == R.id.btn_xgramPacksZip) {
      final List<TdApi.StickerSetInfo> packs = selection();
      final long[] setIds = new long[packs.size()];
      for (int i = 0; i < setIds.length; i++) {
        setIds[i] = packs.get(i).id;
      }
      XgramStickerZip.start(tdlib, setIds, isEmoji(), () -> { });
    } else if (id == R.id.btn_xgramPacksAll) {
      if (isAllSelected()) {
        selected.clear();
      } else {
        for (TGStickerSetInfo set : sets) {
          selected.add(set.getId());
        }
      }
      updateChecks();
      updateAppBar();
    }
  }

  private boolean isAllSelected () {
    return sets != null && selected.size() == sets.size();
  }

  /** "3 sticker packs". */
  private CharSequence count (int count) {
    return Lang.plural(isEmoji() ? R.string.xEmojiPacks : R.string.xStickerPacks, count);
  }

  /** The selected packs in the list's order. */
  private List<TdApi.StickerSetInfo> selection () {
    final List<TdApi.StickerSetInfo> result = new ArrayList<>(selected.size());
    if (sets != null) {
      for (TGStickerSetInfo set : sets) {
        if (selected.contains(set.getId()) && set.getInfo() != null) {
          result.add(set.getInfo());
        }
      }
    }
    return result;
  }

  // Actions

  private void share () {
    final StringBuilder links = new StringBuilder();
    for (TdApi.StickerSetInfo set : selection()) {
      if (links.length() > 0) {
        links.append('\n');
      }
      links.append(XgramStickerPacks.link(set));
    }
    if (links.length() > 0) {
      final ShareController c = new ShareController(context, tdlib);
      c.setArguments(new ShareController.Args(links.toString()));
      c.show();
    }
  }

  private void change (boolean isInstalled, boolean isArchived) {
    final List<TdApi.StickerSetInfo> packs = selection();
    if (packs.isEmpty() || isChanging) {
      return;
    }
    isChanging = true;
    updateAppBar();
    changeNext(packs, 0, isInstalled, isArchived);
  }

  /** One at a time, so Telegram doesn't refuse a long list as a flood. It goes on when the page is closed meanwhile. */
  private void changeNext (List<TdApi.StickerSetInfo> packs, int index, boolean isInstalled, boolean isArchived) {
    if (index == packs.size()) {
      onChanged(index, isInstalled, isArchived);
      return;
    }
    final TdApi.StickerSetInfo set = packs.get(index);
    tdlib.send(new TdApi.ChangeStickerSet(set.id, isInstalled, isArchived), (ok, error) -> UI.post(() -> {
      if (error != null) {
        UI.showError(error);
        onChanged(index, isInstalled, isArchived); // what was done before it
        return;
      }
      // As the pack's own sheet does, for the lists under this page
      set.isInstalled = isInstalled;
      set.isArchived = isArchived;
      if (isInstalled) {
        tdlib.listeners().notifyStickerSetInstalled(set);
      } else if (isArchived) {
        tdlib.listeners().notifyStickerSetArchived(set);
      } else {
        tdlib.listeners().notifyStickerSetRemoved(set);
      }
      removeRow(set.id);
      changeNext(packs, index + 1, isInstalled, isArchived);
    }));
  }

  private void onChanged (int count, boolean isInstalled, boolean isArchived) {
    isChanging = false;
    if (count > 0) {
      UI.showToast(Lang.getString(isInstalled ? R.string.XgramPacksRestored : isArchived ? R.string.XgramPacksArchived : R.string.XgramPacksRemoved, count(count)), Toast.LENGTH_SHORT);
    }
    if (!isDestroyed()) {
      updateAppBar();
    }
  }

  private void removeRow (long setId) {
    if (isDestroyed() || sets == null) {
      return;
    }
    selected.remove(setId);
    for (int i = 0; i < sets.size(); i++) {
      if (sets.get(i).getId() == setId) {
        sets.remove(i);
        break;
      }
    }
    if (sets.isEmpty()) {
      buildItems();
    } else {
      adapter.removeItemByLongId(setId);
    }
    updateAppBar();
  }

  // List

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setStickerSet (ListItem item, int position, DoubleTextView group, boolean isArchived, boolean isUpdate) {
        final TGStickerSetInfo set = findSet(item.getLongId());
        if (set != null) {
          group.setStickerSet(set, null);
          group.xgramSetCheck(selected.contains(set.getId()), isUpdate);
        }
      }
    };
    buildItems();
    recyclerView.setAdapter(adapter);
    if (isArchived()) {
      loadArchived(0, new ArrayList<>());
    } else {
      tdlib.send(new TdApi.GetInstalledStickerSets(getArgumentsStrict().type), (result, error) -> runOnUiThreadOptional(() -> {
        if (error != null) {
          UI.showError(error);
        }
        final List<TdApi.StickerSetInfo> infos = new ArrayList<>();
        if (result != null) {
          for (TdApi.StickerSetInfo info : result.sets) {
            if (!info.isArchived) {
              infos.add(info);
            }
          }
        }
        setSets(infos);
      }));
    }
  }

  /** Every archived pack, so Select all means all of them. */
  private void loadArchived (long offsetSetId, List<TdApi.StickerSetInfo> loaded) {
    tdlib.send(new TdApi.GetArchivedStickerSets(getArgumentsStrict().type, offsetSetId, ARCHIVED_PAGE), (result, error) -> runOnUiThreadOptional(() -> {
      if (error != null) {
        UI.showError(error);
      }
      boolean hasNew = false;
      if (result != null) {
        for (TdApi.StickerSetInfo info : result.sets) {
          if (info.id != offsetSetId && info.isArchived) {
            loaded.add(info);
            hasNew = true;
          }
        }
      }
      if (hasNew && loaded.size() < result.totalCount) {
        loadArchived(loaded.get(loaded.size() - 1).id, loaded);
      } else {
        setSets(loaded);
      }
    }));
  }

  private void setSets (List<TdApi.StickerSetInfo> infos) {
    final ArrayList<TGStickerSetInfo> sets = new ArrayList<>(infos.size());
    for (TdApi.StickerSetInfo info : infos) {
      final TGStickerSetInfo set = new TGStickerSetInfo(tdlib, info);
      set.setBoundList(sets);
      sets.add(set);
    }
    this.sets = sets;
    buildItems();
    updateAppBar();
    final Args args = getArgumentsStrict();
    final int position = args.startSetId != 0 ? adapter.indexOfViewByLongId(args.startSetId) : RecyclerView.NO_POSITION;
    // From the top the hint above the packs shows; further down the list stays where it was
    if (position != RecyclerView.NO_POSITION && !sets.isEmpty() && sets.get(0).getId() != args.startSetId && getRecyclerView() != null) {
      ((LinearLayoutManager) getRecyclerView().getLayoutManager()).scrollToPositionWithOffset(position, args.startTop);
    }
  }

  private void buildItems () {
    final List<ListItem> items = new ArrayList<>();
    if (sets == null) {
      items.add(new ListItem(ListItem.TYPE_PROGRESS));
    } else if (sets.isEmpty()) {
      items.add(new ListItem(ListItem.TYPE_EMPTY, 0, 0, isArchived() ?
        Lang.getString(isEmoji() ? R.string.ArchivedEmojiInfo : R.string.ArchivedStickersInfo, String.valueOf(tdlib.getInstalledStickerSetLimit())) :
        Lang.getString(isMasks() ? R.string.NoMasks : R.string.NoStickerSets), false));
    } else {
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, isArchived() ? R.string.XgramPacksSelectInfoArchived : R.string.XgramPacksSelectInfo));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      for (TGStickerSetInfo set : sets) {
        items.add(new ListItem(ListItem.TYPE_STICKER_SET, R.id.btn_stickerSetInfo, 0, 0).setLongId(set.getId()));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    adapter.setItems(items, false);
  }

  private @Nullable TGStickerSetInfo findSet (long setId) {
    if (sets != null) {
      for (TGStickerSetInfo set : sets) {
        if (set.getId() == setId) {
          return set;
        }
      }
    }
    return null;
  }

  private void updateChecks () {
    final RecyclerView recyclerView = getRecyclerView();
    for (int i = 0; recyclerView != null && i < recyclerView.getChildCount(); i++) {
      final View view = recyclerView.getChildAt(i);
      if (view instanceof DoubleTextView && view.getTag() instanceof ListItem) {
        ((DoubleTextView) view).xgramSetCheck(selected.contains(((ListItem) view.getTag()).getLongId()), true);
      }
    }
  }

  @Override
  public void onClick (@NonNull View v) {
    if (v.getId() != R.id.btn_stickerSetInfo || isChanging || !(v instanceof DoubleTextView)) {
      return;
    }
    final long setId = ((ListItem) v.getTag()).getLongId();
    final boolean isSelected = selected.add(setId);
    if (!isSelected) {
      selected.remove(setId);
    }
    ((DoubleTextView) v).xgramSetCheck(isSelected, true);
    updateAppBar();
  }
}
