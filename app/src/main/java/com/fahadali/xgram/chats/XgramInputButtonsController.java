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

import com.fahadali.xgram.XgramSettings;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayList;
import java.util.List;

/** Settings → XGram → Chats and messages → Message box and sending → Message box buttons: which buttons the message box shows. Open chats update at once. */
public final class XgramInputButtonsController extends RecyclerViewController<Void> implements View.OnClickListener {
  // XGram: public for the Compose Message box buttons page (xgram-m3e)
  public static final String[] KEYS = {XgramSettings.INPUT_BUTTON_COMMANDS, XgramSettings.INPUT_BUTTON_SCHEDULED, XgramSettings.INPUT_BUTTON_DICTATE, XgramSettings.INPUT_BUTTON_CAMERA, XgramSettings.INPUT_BUTTON_VOICE};
  public static final int[] NAMES = {R.string.XgramInputCommands, R.string.XgramInputScheduled, R.string.XgramDictateHold, R.string.XgramInputCamera, R.string.XgramInputVoice};
  public static final int[] ICONS = {R.drawable.deproko_baseline_bots_command_26, R.drawable.baseline_date_range_24, R.drawable.baseline_mic_24, R.drawable.deproko_baseline_camera_26, R.drawable.deproko_baseline_msg_voice_24};

  private SettingsAdapter adapter;

  public XgramInputButtonsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramInputButtons;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramInputButtons);
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        Object data = item.getData();
        if (item.getId() == R.id.btn_xgramInputAttachTyping) {
          view.setData(item.getCharSequenceValue());
          view.getToggler().setRadioEnabled(XgramSettings.instance().inputAttachWhileTyping(), isUpdate);
        } else if (item.getId() == R.id.btn_xgramQuickResults) {
          view.setData(item.getCharSequenceValue());
          view.getToggler().setRadioEnabled(XgramSettings.instance().quickResults(), isUpdate);
        } else if (item.getId() == R.id.btn_xgramUrduToUrdu) {
          view.setData(item.getCharSequenceValue());
          view.getToggler().setRadioEnabled(XgramSettings.instance().urduToUrdu(), isUpdate);
        } else if (item.getId() == R.id.btn_xgramUrduToRoman) {
          view.setData(item.getCharSequenceValue());
          view.getToggler().setRadioEnabled(XgramSettings.instance().urduToRoman(), isUpdate);
        } else if (item.getId() == R.id.btn_xgramQuickResultsHelp) {
          view.setData(item.getCharSequenceValue());
        } else if (item.getId() == R.id.btn_xgramHoldQuickSend) {
          view.setData(item.getCharSequenceValue());
          view.getToggler().setRadioEnabled(XgramSettings.instance().holdQuickSend(), isUpdate);
        } else if (data instanceof String) {
          view.getToggler().setRadioEnabled(isShown((String) data, tdlib.hasPremium()), isUpdate);
        }
      }
    };
    adapter.setItems(buildItems(), false);
    recyclerView.setAdapter(adapter);
  }

  /** Rows of this page. The settings search indexes these too. */
  public static List<ListItem> buildItems () {
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramInputButtonsInfo));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    for (int i = 0; i < KEYS.length; i++) {
      if (i > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
      }
      items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramInputButton, ICONS[i], NAMES[i]).setData(KEYS[i]));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    // The note is about the buttons above (commands, camera, scheduled), so it stays under them
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramInputButtonsNote));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramInputAttachTyping, R.drawable.deproko_baseline_attach_26, R.string.XgramInputAttachTyping)
      .setStringValue(Lang.getString(R.string.XgramInputAttachTypingInfo)));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramQuickResults, R.drawable.baseline_auto_awesome_24, R.string.XgramQuickResults)
      .setStringValue(Lang.getString(R.string.XgramQuickResultsInfo)));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramQuickResultsHelp, R.drawable.baseline_help_24, R.string.XgramQuickHelp)
      .setStringValue(Lang.getString(R.string.XgramQuickHelpSub)));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramHoldQuickSend, R.drawable.baseline_gesture_24, R.string.XgramHoldQuickSend)
      .setStringValue(Lang.getString(R.string.XgramHoldQuickSendInfo)));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    // Urdu in Latin letters and back
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramUrduHeader));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramUrduToUrdu, 0, R.string.XgramUrduToUrdu)
      .setStringValue(Lang.getString(R.string.XgramUrduToUrduSub)));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramUrduToRoman, 0, R.string.XgramUrduToRoman)
      .setStringValue(Lang.getString(R.string.XgramUrduToRomanSub)));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramUrduInfo));
    // Message box size
    final int size = XgramSettings.instance().composerSize();
    items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramComposerSize));
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_xgramComposerSizeCompact, 0, R.string.XgramComposerSizeCompact, R.id.btn_xgramComposerSize, size == XgramSettings.COMPOSER_COMPACT));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_xgramComposerSizeComfortable, 0, R.string.XgramComposerSizeComfortable, R.id.btn_xgramComposerSize, size == XgramSettings.COMPOSER_COMFORTABLE));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_xgramComposerSizeLarge, 0, R.string.XgramComposerSizeLarge, R.id.btn_xgramComposerSize, size == XgramSettings.COMPOSER_LARGE));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramComposerSizeInfo));
    return items;
  }

  /** Whether the switch of one of the {@link #KEYS} is on. */
  public static boolean isShown (String key, boolean hasPremium) {
    final XgramSettings settings = XgramSettings.instance();
    return XgramSettings.INPUT_BUTTON_DICTATE.equals(key) ? settings.holdToDictate(hasPremium) : !settings.inputButtonHidden(key);
  }

  /** Its switch was tapped. Voice typing without anybody who hears it: what it needs first. */
  public static void setShown (Tdlib tdlib, String key, boolean shown) {
    XgramSettings.instance().setInputButtonHidden(key, !shown);
    if (shown && XgramSettings.INPUT_BUTTON_DICTATE.equals(key) && !XgramDictation.canHear(tdlib)) {
      UI.showToast(R.string.XgramDictateNeeds, android.widget.Toast.LENGTH_LONG);
    }
  }

  /** How many buttons are hidden (Settings → XGram → Messages shows it). */
  public static int hiddenCount () {
    int count = 0;
    for (String key : KEYS) {
      if (XgramSettings.instance().inputButtonHidden(key)) {
        count++;
      }
    }
    return count;
  }

  @Override
  public void onClick (View v) {
    Object tag = v.getTag();
    final int id = v.getId();
    if (id == R.id.btn_xgramComposerSizeCompact || id == R.id.btn_xgramComposerSizeComfortable || id == R.id.btn_xgramComposerSizeLarge) {
      adapter.processToggle(v);
      XgramSettings.instance().setComposerSize(id == R.id.btn_xgramComposerSizeLarge ? XgramSettings.COMPOSER_LARGE : id == R.id.btn_xgramComposerSizeComfortable ? XgramSettings.COMPOSER_COMFORTABLE : XgramSettings.COMPOSER_COMPACT);
      return;
    }
    if (v.getId() == R.id.btn_xgramInputAttachTyping) {
      XgramSettings.instance().setInputAttachWhileTyping(adapter.toggleView(v));
      return;
    }
    if (v.getId() == R.id.btn_xgramQuickResults) {
      XgramSettings.instance().setQuickResults(adapter.toggleView(v));
      return;
    }
    if (v.getId() == R.id.btn_xgramUrduToUrdu) {
      XgramSettings.instance().setUrduToUrdu(adapter.toggleView(v));
      XgramUrduText.prepare();
      return;
    }
    if (v.getId() == R.id.btn_xgramUrduToRoman) {
      XgramSettings.instance().setUrduToRoman(adapter.toggleView(v));
      XgramUrduText.prepare();
      return;
    }
    if (v.getId() == R.id.btn_xgramQuickResultsHelp) {
      navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.QUICK_RESULTS));
      return;
    }
    if (v.getId() == R.id.btn_xgramHoldQuickSend) {
      XgramSettings.instance().setHoldQuickSend(adapter.toggleView(v));
      return;
    }
    if (v.getId() == R.id.btn_xgramInputButton && tag instanceof ListItem && ((ListItem) tag).getData() instanceof String) {
      String key = (String) ((ListItem) tag).getData();
      setShown(tdlib, key, adapter.toggleView(v));
    }
  }
}
