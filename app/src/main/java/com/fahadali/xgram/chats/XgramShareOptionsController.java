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

import com.fahadali.xgram.XgramReorder;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.util.HapticMenuHelper;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Chats and messages → Share sheet options: the order of the options holding Send shows in the share sheet (forwarding
 * messages, sharing a file, a link…). Telegram X's order by default.
 */
public final class XgramShareOptionsController extends RecyclerViewController<Void> implements View.OnClickListener {
  // Public for the Compose page (ShareOptionsPage)
  public static final String[] KEYS = {"online", "schedule", "silent", "open", "more"};
  public static final int[] NAMES = {R.string.SendOnceOnline, R.string.SendSchedule, R.string.SendNoSound, R.string.SendAndOpen, R.string.MoreForwardOptions};
  public static final int[] ICONS = {R.drawable.baseline_visibility_24, R.drawable.baseline_date_range_24, R.drawable.baseline_notifications_off_24, R.drawable.baseline_forward_24, R.drawable.baseline_more_horiz_24};

  @Nullable
  private static String keyOfId (int id) {
    if (id == R.id.btn_sendOnceOnline) {
      return "online";
    } else if (id == R.id.btn_sendScheduled) {
      return "schedule"; // Set a reminder in Saved Messages
    } else if (id == R.id.btn_sendNoSound) {
      return "silent";
    } else if (id == R.id.btn_sendAndOpen) {
      return "open";
    } else if (id == R.id.btn_settings) {
      return "more";
    }
    return null;
  }

  /** From ShareController: puts the options of its Send button in the user's order. */
  public static void order (@Nullable List<HapticMenuHelper.MenuItem> items) {
    if (items != null) {
      XgramReorder.sort(XgramReorder.SHARE_OPTIONS, items, item -> keyOfId(item.id));
    }
  }

  private SettingsAdapter adapter;
  private XgramReorder.Ui reorder;

  public XgramShareOptionsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramShareOptions;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramShareOptions);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (reorder != null) {
          reorder.bind(item, view);
        }
      }
    };
    adapter.setItems(buildItems(), false);
    recyclerView.setAdapter(adapter);
    reorder = new XgramReorder.Ui(recyclerView, adapter, XgramReorder.SHARE_OPTIONS, item -> item.getId() == R.id.btn_xgramShareOption ? (String) item.getData() : null, null, null);
  }

  /** Rows of this page. The settings search indexes these too. */
  public static List<ListItem> buildItems () {
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramShareOptionsInfo));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    for (String key : XgramReorder.ordered(XgramReorder.SHARE_OPTIONS, KEYS)) {
      for (int i = 0; i < KEYS.length; i++) {
        if (KEYS[i].equals(key)) {
          items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramShareOption, ICONS[i], NAMES[i]).setData(key));
          break;
        }
      }
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramResetOrder, R.drawable.baseline_replay_24, R.string.XgramResetOrder));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    return items;
  }

  @Override
  public void onClick (View v) {
    if (v.getId() == R.id.btn_xgramResetOrder) {
      XgramReorder.reset(XgramReorder.SHARE_OPTIONS);
      adapter.setItems(buildItems(), false);
    }
  }
}
