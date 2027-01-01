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
 * File created on 16/11/2016
 */
package org.thunderdog.challegram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import android.util.SparseIntArray;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGNetworkStats;
import org.thunderdog.challegram.data.TGStorageStatsFast;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.DoubleHeaderView;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.GlobalConnectionListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibFilesManager;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.voip.annotation.DataSavingOption;

import java.util.List;

import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ArrayUtils;

public class SettingsDataController extends RecyclerViewController<SettingsDataController.Args> implements View.OnClickListener, ViewController.SettingsIntDelegate,
  GlobalConnectionListener, Client.ResultHandler, Settings.ProxyChangeListener {
  public static class Args {
    public int mode;
    public Object data;

    public Args (int mode) {
      this.mode = mode;
    }

    public Args setData (Object data) {
      this.data = data;
      return this;
    }
  }

  public SettingsDataController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  // XGram: the universal settings search (com.fahadali.xgram.search)

  /** Network usage on its own: without statistics the page asks TDLib for them when it opens. */
  public static SettingsDataController xgramNetworkUsage (Context context, Tdlib tdlib) {
    SettingsDataController c = new SettingsDataController(context, tdlib);
    c.setArguments(new Args(MODE_STATISTICS));
    return c;
  }

  /** A result for one of the Advanced rows: Advanced opens first, as a tap on it does. */
  @Override
  public boolean xgramSearchReveal (int id) {
    if (id != R.id.btn_showAdvanced || adapter == null || mode != MODE_NONE) {
      return false;
    }
    final int index = adapter.indexOfViewById(R.id.btn_showAdvanced);
    if (index == -1) {
      return false;
    }
    List<ListItem> items = adapter.getItems();
    items.remove(index);
    items.remove(index);
    ListItem[] advancedItems = newAdvancedItems();
    ArrayUtils.ensureCapacity(items, items.size() + advancedItems.length);
    int i = index;
    for (ListItem item : advancedItems) {
      items.add(i++, item);
    }
    adapter.notifyItemRangeRemoved(index, 2);
    adapter.notifyItemRangeInserted(index, advancedItems.length);
    return true;
  }

  @Override
  public void setArguments (Args args) {
    super.setArguments(args);
    this.mode = args.mode;
    switch (mode) {
      case MODE_STATISTICS: {
        networkStats = (TGNetworkStats) args.data;
        break;
      }
    }
  }

  /** XGram: Network usage, which has no picture on top (compose.tgx.TgxComposePages). */
  /** XGram: the chats a row of Save to the gallery by itself is for, or -1. */
  private static int xgramAutoSaveKind (int id) {
    return id == R.id.btn_xgramAutoSavePrivate ? com.fahadali.xgram.files.XgramAutoSave.PRIVATE : id == R.id.btn_xgramAutoSaveGroups ? com.fahadali.xgram.files.XgramAutoSave.GROUPS :
      id == R.id.btn_xgramAutoSaveChannels ? com.fahadali.xgram.files.XgramAutoSave.CHANNELS : -1;
  }

  public boolean xgramIsStatistics () {
    return mode == MODE_STATISTICS;
  }

  private int mode;

  private static final int MODE_NONE = 0;
  private static final int MODE_STATISTICS = 1;

  @Override
  public int getId () {
    return R.id.controller_chatSettings;
  }

  @Override
  public CharSequence getName () {
    return com.fahadali.xgram.appearance.XgramR6B6Lists.title(mode == MODE_STATISTICS ? R.string.NetworkUsage : R.string.DataSettings); // XGram M3E: sentence case
  }

  @Override
  public boolean saveInstanceState (Bundle outState, String keyPrefix) {
    super.saveInstanceState(outState, keyPrefix);
    outState.putInt(keyPrefix + "mode", mode);
    if (mode == MODE_NONE) {
      outState.putBoolean(keyPrefix + "advanced", adapter.indexOfViewById(R.id.btn_showAdvanced) == -1);
    }
    return true;
  }

  private boolean forceOpenAdvanced;

  @Override
  public boolean restoreInstanceState (Bundle in, String keyPrefix) {
    super.restoreInstanceState(in, keyPrefix);
    int mode = in.getInt(keyPrefix + "mode", MODE_NONE);
    forceOpenAdvanced = mode == MODE_NONE && in.getBoolean(keyPrefix + "advanced", false);
    if (mode != MODE_NONE) {
      setArguments(new Args(mode));
    }
    return true;
  }

  @Override
  protected boolean needPersistentScrollPosition () {
    return true;
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  private SettingsAdapter adapter;

  private View headerCell;

  @Override
  public View getCustomHeaderCell () {
    return headerCell;
  }

  @SuppressLint("InflateParams")
  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    this.adapter = new SettingsAdapter(this) {
      @Override
      public void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        final int itemId = item.getId();
        if (itemId == R.id.btn_saveToGallery) { // XGram
          view.getToggler().setRadioEnabled(Settings.instance().needSaveEditedMediaToGallery(), isUpdate);
        } else if (itemId == R.id.btn_dataSaver) {
          final boolean isEnabled = !tdlib.files().isDataSaverEventuallyEnabled();
          if (isUpdate) {
            view.setEnabledAnimated(isEnabled);
          } else {
            view.setEnabled(isEnabled);
          }
          view.getToggler().setRadioEnabled(tdlib.files().isDataSaverActive(), isUpdate);
        } else if (itemId == R.id.btn_dataSaverForce) {
          final boolean overMobile = tdlib.files().isDataSaverEnabledOverMobile();
          final boolean overRoaming = tdlib.files().isDataSaverEnabledOverRoaming();
          final int resource = overMobile && overRoaming ? R.string.WhenUsingMobileDataOrRoaming : overMobile ? R.string.WhenUsingMobileData : overRoaming ? R.string.WhenUsingRoaming : R.string.Never;
          view.setData(resource);

          final boolean isEnabled = tdlib.files().isDataSaverEventuallyEnabled() || !tdlib.files().isDataSaverAlwaysEnabled();
          if (isUpdate) {
            view.setEnabledAnimated(isEnabled);
          } else {
            view.setEnabled(isEnabled);
          }
        } else if (itemId == R.id.btn_proxy) {
          int proxyId = Settings.instance().getEffectiveProxyId();
          if (proxyId != Settings.PROXY_ID_NONE) {
            view.setData(Settings.instance().getProxyName(proxyId));
          } else {
            view.setData(Settings.instance().getAvailableProxyCount() == 0 ? R.string.ProxySetup : R.string.ProxyDisabled);
          }
        } else if (itemId == R.id.btn_inPrivateChats) {
          view.setData(tdlib.files().getDownloadInPrivateChatsList());
          setAutoDownloadToggler(view, TdlibFilesManager.DOWNLOAD_CHAT_PRIVATE, isUpdate);
        } else if (itemId == R.id.btn_inGroupChats) {
          view.setData(tdlib.files().getDownloadInGroupChatsList());
          setAutoDownloadToggler(view, TdlibFilesManager.DOWNLOAD_CHAT_GROUPS, isUpdate);
        } else if (itemId == R.id.btn_inChannelChats) {
          view.setData(tdlib.files().getDownloadInChannelChatsList());
          setAutoDownloadToggler(view, TdlibFilesManager.DOWNLOAD_CHAT_CHANNELS, isUpdate);
        } else if (itemId == R.id.btn_mediaWiFiLimits) {
          view.setData(tdlib.files().getDownloadLimitOverWiFiString());
        } else if (itemId == R.id.btn_mediaMobileLimits) {
          view.setData(tdlib.files().getDownloadLimitOverMobileString());
        } else if (itemId == R.id.btn_mediaRoamingLimits) {
          view.setData(tdlib.files().getDownloadLimitOverRoamingString());
          // Voice
        } else if (itemId == R.id.btn_lessDataForCalls) {
          switch (tdlib.files().getVoipDataSavingOption()) {
            case DataSavingOption.ALWAYS:
              view.setData(R.string.UseLessDataAlways);
              break;
            case DataSavingOption.MOBILE:
              view.setData(R.string.OnMobileNetwork);
              break;
            case DataSavingOption.ROAMING:
              view.setData(R.string.OnRoaming);
              break;
            case DataSavingOption.NEVER:
            default:
              view.setData(R.string.Never);
              break;
          }
          // Storage usage
        } else if (itemId == R.id.btn_storageUsage) {
          view.setData(storageStats != null ? storageStats.isEmpty() ? Lang.getString(R.string.StorageUsageHint) : storageStats.getTotalSizeEntry() : Lang.getString(R.string.Calculating));
          // Data usage
        } else if (itemId == R.id.btn_dataUsageTotal) {
          view.setData(networkStats != null ? networkStats.getTotalEntry() : Lang.getString(R.string.Calculating));
        } else if (itemId == R.id.btn_dataUsageMobile) {
          view.setData(networkStats != null ? networkStats.getMobileEntry() : Lang.getString(R.string.Calculating));
        } else if (itemId == R.id.btn_dataUsageRoaming) {
          view.setData(networkStats != null ? networkStats.getRoamingEntry() : Lang.getString(R.string.Calculating));
        } else if (itemId == R.id.btn_dataUsageWiFi) {
          view.setData(networkStats != null ? networkStats.getWiFiEntry() : Lang.getString(R.string.Calculating));
        } else if (itemId == R.id.btn_dataUsageOther) {
          view.setData(networkStats != null ? networkStats.getOtherEntry() : Lang.getString(R.string.Calculating));
        } else if (itemId == R.id.btn_resetNetworkStats) {
          view.setData(networkStats != null ? networkStats.getDateEntry() : Lang.getString(R.string.LoadingInformation));
        } else if (itemId == R.id.btn_xgramPreferIpv6) { // XGram
          view.getToggler().setRadioEnabled(com.fahadali.xgram.XgramSettings.instance().preferIpv6(), isUpdate);
        } else if (itemId == R.id.btn_xgramSaveFolderFiles) {
          view.setData(com.fahadali.xgram.files.XgramSaveFolder.text(com.fahadali.xgram.files.XgramSaveFolder.FILES));
        } else if (xgramAutoSaveKind(itemId) != -1) {
          view.setData(com.fahadali.xgram.files.XgramAutoSave.nameOf(com.fahadali.xgram.XgramSettings.instance().autoSave(xgramAutoSaveKind(itemId))));
        } else if (itemId == R.id.btn_xgramSaveFolderMedia) {
          view.setData(com.fahadali.xgram.files.XgramSaveFolder.text(com.fahadali.xgram.files.XgramSaveFolder.MEDIA));
        } else if (itemId == R.id.btn_xgramDownloadBoost) {
          view.getToggler().setRadioEnabled(com.fahadali.xgram.XgramSettings.instance().downloadBoost(), isUpdate);
        }
      }

      // XGram: Download boost's strength
      @Override
      protected void onSliderValueChanged (ListItem item, org.thunderdog.challegram.widget.SliderWrapView view, int newValue, int oldValue) {
        if (item.getId() == R.id.btn_xgramDownloadBoostLevel) {
          com.fahadali.xgram.XgramSettings.instance().setDownloadBoostLevel(com.fahadali.xgram.XgramDownloadBoost.LEVEL_LOW + newValue);
          xgramUpdateDownloadBoostInfo();
        }
      }

      @Override
      protected void setSliderValues (ListItem item, org.thunderdog.challegram.widget.SliderWrapView view) {
        super.setSliderValues(item, view);
        // The strength is only read while boost is on: the knob can't be moved and the row is faded until then.
        boolean enabled = item.getId() != R.id.btn_xgramDownloadBoostLevel || com.fahadali.xgram.XgramSettingDeps.downloadBoostLevelEnabled();
        boolean animated = androidx.core.view.ViewCompat.isAttachedToWindow(view);
        view.setEnabled(enabled);
        for (int i = 0; i < view.getChildCount(); i++) {
          View child = view.getChildAt(i);
          if (child instanceof org.thunderdog.challegram.mediaview.SliderView) {
            ((org.thunderdog.challegram.mediaview.SliderView) child).setSlideEnabled(enabled, animated);
          } else {
            child.setAlpha(enabled ? 1f : .5f);
          }
        }
      }

      @Override
      public void modifySettingView (int viewType, SettingView settingView) {
        // Only the Automatic media download rows use this type here.
        if (viewType == ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER && settingView.getToggler() != null) {
          setupAutoDownloadRow(settingView);
        }
      }
    };

    final ListItem[] rawItems;

    if (mode == MODE_STATISTICS) {
      if (tdlib.context().isMultiUser()) {
        DoubleHeaderView headerCell = new DoubleHeaderView(context);
        headerCell.setThemedTextColor(this);
        headerCell.initWithMargin(0, true);
        headerCell.setTitle(getName());
        headerCell.setSubtitle(tdlib.account().getName());
        this.headerCell = headerCell;
      }
      rawItems = new ListItem[] {
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataUsageMobile, R.drawable.baseline_signal_cellular_alt_24, R.string.MobileUsage),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataUsageWiFi, R.drawable.baseline_wifi_24, R.string.WiFiUsage),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataUsageRoaming, R.drawable.baseline_public_24, R.string.RoamingUsage),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_resetNetworkStats, 0, R.string.ResetStatistics).setTextColorId(ColorId.textNegative),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM)
      };
    } else {
      rawItems = new ListItem[] {
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_storageUsage, R.drawable.baseline_data_usage_24, R.string.StorageUsage),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataUsageTotal, R.drawable.baseline_import_export_24, R.string.NetworkUsage),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),

        // XGram: where Save puts things (files.XgramSaveFolder)
        new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramSaveFolders),
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramSaveFolderFiles, 0, R.string.XgramSaveFolderFiles),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramSaveFolderMedia, 0, R.string.XgramSaveFolderMedia),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
        new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramSaveFolderInfo),

        // XGram: photos and videos that save themselves (files.XgramAutoSave)
        new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramAutoSave),
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramAutoSavePrivate, 0, R.string.InPrivateChats),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramAutoSaveGroups, 0, R.string.InGroups),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramAutoSaveChannels, 0, R.string.InChannels),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
        new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramAutoSaveInfo),
        // XGram: Telegram X's Save edited photos, from Tweaks
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_saveToGallery, 0, R.string.SaveOutgoingPhotos),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),

        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_dataSaver, 0, R.string.DataSaver),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataSaverForce, 0, R.string.TurnOnAutomatically),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
        new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.DataSaverDesc),

        new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.Connection),
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_lessDataForCalls, 0, R.string.VoipUseLessData),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_proxy, 0, R.string.Proxy),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramPreferIpv6, 0, R.string.XgramPreferIpv6), // XGram: was on XGram's Network page
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),

        new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.AutomaticMediaDownload),
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_inPrivateChats, 0, R.string.InPrivateChats),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_inGroupChats, 0, R.string.InGroups),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_inChannelChats, 0, R.string.InChannels),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_SETTING, R.id.btn_showAdvanced, 0, R.string.Advanced),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),

        // XGram: Download boost and its strength (they were on XGram's Network page). Not the type of the rows above:
        // modifySettingView makes every row of that type an Automatic media download split row.
        new ListItem(ListItem.TYPE_SHADOW_TOP),
        new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramDownloadBoost, 0, R.string.XgramDownloadBoost),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_SLIDER, R.id.btn_xgramDownloadBoostLevel, 0, R.string.XgramBoostStrength)
          .setSliderInfo(xgramBoostLevelNames(), com.fahadali.xgram.XgramSettings.instance().downloadBoostLevel() - com.fahadali.xgram.XgramDownloadBoost.LEVEL_LOW),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
        new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramDownloadBoostInfo, 0, xgramDownloadBoostInfo(), false),
      };
    }
    this.adapter.setItems(rawItems, false);
    updateOtherUsageRow();
    if (forceOpenAdvanced) {
      List<ListItem> items = adapter.getItems();
      int index = adapter.indexOfViewById(R.id.btn_showAdvanced);
      if (index != -1) {
        items.remove(index);
        items.remove(index);

        ListItem[] advancedItems = newAdvancedItems();

        ArrayUtils.ensureCapacity(items, items.size() + advancedItems.length);
        int i = index;
        for (ListItem item : advancedItems) {
          items.add(i++, item);
        }
      }
    }
    recyclerView.setAdapter(adapter);

    switch (mode) {
      case MODE_NONE: {
        tdlib.client().send(new TdApi.GetStorageStatisticsFast(), this);
        tdlib.client().send(new TdApi.GetNetworkStatistics(), this);

        TdlibManager.instance().global().addConnectionListener(this);
        Settings.instance().addProxyListener(this);
        break;
      }
      case MODE_STATISTICS: {
        if (networkStats == null) {
          tdlib.client().send(new TdApi.GetNetworkStatistics(), this);
        }
        break;
      }
    }
  }

  @Override
  public void destroy () {
    super.destroy();
    if (mode == MODE_NONE) {
      TdlibManager.instance().global().removeConnectionListener(this);
      Settings.instance().removeProxyListener(this);
    }
  }

  private TGStorageStatsFast storageStats;

  public interface StorageStatsFastCallback {
    void onStorageStatsFastLoaded (TGStorageStatsFast stats);
  }

  private StorageStatsFastCallback statsCallback;

  public void setStorageStats (final TGStorageStatsFast stats) {
    if (!isDestroyed()) {
      this.storageStats = stats;
      adapter.updateValuedSettingById(R.id.btn_storageUsage);
      if (statsCallback != null) {
        statsCallback.onStorageStatsFastLoaded(stats);
        statsCallback = null;
      }
    }
  }

  public @Nullable TGStorageStatsFast getStorageStats () {
    return storageStats;
  }

  public void setStorageStatsCallback (StorageStatsFastCallback callback) {
    this.statsCallback = callback;
  }

  private TGNetworkStats networkStats;

  private void setNetworkStats (TGNetworkStats stats) {
    this.networkStats = stats;

    if (mode == MODE_STATISTICS) {
      adapter.updateValuedSettingById(R.id.btn_dataUsageWiFi);
      adapter.updateValuedSettingById(R.id.btn_dataUsageMobile);
      adapter.updateValuedSettingById(R.id.btn_dataUsageRoaming);
      updateOtherUsageRow();
      adapter.updateValuedSettingById(R.id.btn_resetNetworkStats);

      ViewController<?> c = previousStackItem();
      if (c != null) {
        ((SettingsDataController) c).setNetworkStats(stats);
      }
    } else {
      adapter.updateValuedSettingById(R.id.btn_dataUsageTotal);
    }
  }

  // XGram: traffic TDLib counted on other networks (NetworkTypeOther: a network that is neither Wi-Fi nor mobile data,
  // or the app in the background with no network found) gets a row of its own while there is some, rather than being
  // left off the page.
  private void updateOtherUsageRow () {
    if (mode != MODE_STATISTICS || adapter == null) {
      return;
    }
    final boolean show = networkStats != null && networkStats.hasOtherUsage();
    final int index = adapter.indexOfViewById(R.id.btn_dataUsageOther);
    if (show == (index != -1)) {
      if (show) {
        adapter.updateValuedSettingById(R.id.btn_dataUsageOther);
      }
      return;
    }
    final List<ListItem> items = adapter.getItems();
    if (show) {
      final int roamingIndex = adapter.indexOfViewById(R.id.btn_dataUsageRoaming);
      if (roamingIndex == -1) {
        return;
      }
      items.add(roamingIndex + 1, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(roamingIndex + 2, new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_dataUsageOther, R.drawable.baseline_router_24, R.string.XgramNetstatsOtherUsage));
      adapter.notifyItemRangeInserted(roamingIndex + 1, 2);
    } else {
      // The row and the separator above it
      items.remove(index);
      items.remove(index - 1);
      adapter.notifyItemRangeRemoved(index - 1, 2);
    }
  }

  @Override
  public void onProxyConfigurationChanged (int proxyId, @Nullable TdApi.Proxy proxy, String description, boolean isCurrent, boolean isNewAdd) {
    if (isCurrent) {
      adapter.updateValuedSettingById(R.id.btn_proxy);
    }
  }

  @Override
  public void onProxyAvailabilityChanged (boolean isAvailable) { }

  @Override
  public void onProxyAdded (Settings.Proxy proxy, boolean isCurrent) { }

  @Override
  public void onResult (final TdApi.Object object) {
    switch (object.getConstructor()) {
      case TdApi.StorageStatisticsFast.CONSTRUCTOR: {
        final TGStorageStatsFast stats = new TGStorageStatsFast((TdApi.StorageStatisticsFast) object, null);
        tdlib.ui().post(() -> {
          if (!isDestroyed()) {
            setStorageStats(stats);
          }
        });
        break;
      }
      case TdApi.NetworkStatistics.CONSTRUCTOR: {
        final TGNetworkStats stats = new TGNetworkStats((TdApi.NetworkStatistics) object);
        tdlib.ui().post(() -> {
          if (!isDestroyed()) {
            setNetworkStats(stats);
          }
        });
        break;
      }
      /*case TdApi.ProxyEmpty.CONSTRUCTOR:
      case TdApi.ProxySocks5.CONSTRUCTOR: {
        tdlib.ui().post(new Runnable() {
          @Override
          public void run () {
            if (!isDestroyed()) {
              setProxy((TdApi.Proxy) object);
            }
          }
        });
        break;
      }*/
      case TdApi.Error.CONSTRUCTOR: {
        tdlib.ui().post(() -> {
          if (!isDestroyed()) {
            if (storageStats == null) {
              setStorageStats(new TGStorageStatsFast(null, null));
            } else {
              UI.showError(object);
            }
          }
        });
        break;
      }
    }
  }

  @Override
  public void onConnectionStateChanged (Tdlib tdlib, int newState, boolean isCurrent) { }

  @Override
  public void onConnectionTypeChanged (int oldConnectionType, int connectionType) {
    if (!isDestroyed()) {
      adapter.updateValuedSettingById(R.id.btn_dataSaver);
      adapter.updateValuedSettingById(R.id.btn_dataSaverForce);
    }
  }

  @Override
  public void onSystemDataSaverStateChanged (boolean isEnabled) {
    if (!isDestroyed()) {
      adapter.updateValuedSettingById(R.id.btn_dataSaver);
      adapter.updateValuedSettingById(R.id.btn_dataSaverForce);
    }
  }

  @Override
  public void onClick (View v) {
    final int id = v.getId();
    if (com.fahadali.xgram.XgramSettingsLinks.open(this, id)) { // XGram: one Settings
      return;
    }
    // XGram: a tap on an Automatic media download row opens its media types; only its switch toggles.
    final boolean toggleResult = autoDownloadChatType(id) == -1 && adapter.toggleView(v);

    if (id == R.id.btn_resetNetworkStats) {
      showOptions(Lang.getString(R.string.ResetStatsHint), new int[] {R.id.btn_delete, R.id.btn_cancel}, new String[] {Lang.getString(R.string.Reset), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
        if (optionId == R.id.btn_delete) {
          tdlib.client().send(new TdApi.ResetNetworkStatistics(), object -> {
            switch (object.getConstructor()) {
              case TdApi.Ok.CONSTRUCTOR: {
                tdlib.client().send(new TdApi.GetNetworkStatistics(), SettingsDataController.this);
                break;
              }
              case TdApi.Error.CONSTRUCTOR: {
                UI.showError(object);
                break;
              }
            }
          });
        }
        return true;
      });
    } else if (id == R.id.btn_storageUsage) {
      SettingsCacheController cacheController = new SettingsCacheController(context, tdlib);
      cacheController.setArguments(this);
      navigateTo(cacheController);
    } else if (id == R.id.btn_dataUsageTotal) {
      if (networkStats == null) {
        return;
      }
      SettingsDataController c = new SettingsDataController(context, tdlib);
      c.setArguments(new Args(MODE_STATISTICS).setData(networkStats));
      navigateTo(c);
    } else if (id == R.id.btn_dataUsageMobile || id == R.id.btn_dataUsageWiFi || id == R.id.btn_dataUsageRoaming || id == R.id.btn_dataUsageOther) {
      if (networkStats == null) {
        return;
      }

      int type;
      if (id == R.id.btn_dataUsageMobile) {
        type = TGNetworkStats.TYPE_MOBILE;
      } else if (id == R.id.btn_dataUsageRoaming) {
        type = TGNetworkStats.TYPE_ROAMING;
      } else if (id == R.id.btn_dataUsageWiFi) {
        type = TGNetworkStats.TYPE_WIFI;
      } else if (id == R.id.btn_dataUsageOther) {
        type = TGNetworkStats.TYPE_OTHER;
      } else {
        return;
      }

      SettingsNetworkStatsController c = new SettingsNetworkStatsController(context, tdlib);
      c.setArguments(new SettingsNetworkStatsController.Args(type, networkStats));
      navigateTo(c);
    } else if (id == R.id.btn_lessDataForCalls) {
      showSettings(new SettingsWrapBuilder(id).addHeaderItem(new ListItem(ListItem.TYPE_INFO, 0, 0, R.string.UseLessDataForCallsDesc)).setRawItems(new ListItem[] {
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_disabled, 0, R.string.Never, id, tdlib.files().getVoipDataSavingOption() == DataSavingOption.NEVER),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_roaming, 0, R.string.OnRoaming, id, tdlib.files().getVoipDataSavingOption() == DataSavingOption.ROAMING),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_mobile, 0, R.string.OnMobileNetwork, id, tdlib.files().getVoipDataSavingOption() == DataSavingOption.MOBILE),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_always, 0, R.string.UseLessDataAlways, id, tdlib.files().getVoipDataSavingOption() == DataSavingOption.ALWAYS)
      }).setIntDelegate(this));
    } else if (id == R.id.btn_proxy) {
      tdlib.ui().openProxySettings(this, true);
    } else if (id == R.id.btn_saveToGallery) { // XGram: toggled above
      Settings.instance().setSaveEditedMediaToGallery(toggleResult);
    } else if (id == R.id.btn_dataSaver) {
      if (tdlib.files().setDataSaverEnabled(toggleResult)) {
        adapter.updateValuedSettingById(R.id.btn_dataSaverForce);
      }
    } else if (xgramAutoSaveKind(id) != -1) { // XGram: Save to the gallery by itself
      final int kind = xgramAutoSaveKind(id);
      final String[] names = new String[3];
      for (int i = 0; i < names.length; i++) {
        names[i] = com.fahadali.xgram.files.XgramAutoSave.nameOf(i);
      }
      com.fahadali.xgram.appearance.XgramChoice.show(this, Lang.getString(R.string.XgramAutoSaveInfo), names, com.fahadali.xgram.XgramSettings.instance().autoSave(kind), (itemView, optionId) -> {
        com.fahadali.xgram.XgramSettings.instance().setAutoSave(kind, optionId - 1);
        adapter.updateValuedSettingById(id);
        return true;
      });
    } else if (id == R.id.btn_xgramPreferIpv6) { // XGram: toggled above (toggleResult)
      com.fahadali.xgram.XgramSettings.instance().setPreferIpv6(toggleResult);
    } else if (id == R.id.btn_xgramSaveFolderFiles || id == R.id.btn_xgramSaveFolderMedia) {
      final int kind = id == R.id.btn_xgramSaveFolderMedia ? com.fahadali.xgram.files.XgramSaveFolder.MEDIA : com.fahadali.xgram.files.XgramSaveFolder.FILES;
      com.fahadali.xgram.files.XgramSaveFolder.open(this, kind, () -> {
        if (!isDestroyed()) {
          adapter.updateValuedSettingById(id);
        }
      });
    } else if (id == R.id.btn_xgramDownloadBoost) {
      com.fahadali.xgram.XgramSettings.instance().setDownloadBoost(toggleResult);
      xgramUpdateDownloadBoostInfo();
      adapter.updateItem(adapter.indexOfViewById(R.id.btn_xgramDownloadBoostLevel)); // the slider follows the switch
    } else if (id == R.id.btn_dataSaverForce) {
      showSettings(id, new ListItem[] {
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_forceMobile, 0, R.string.WhenUsingMobileData, tdlib.files().isDataSaverEnabledOverMobile()),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_forceRoaming, 0, R.string.WhenUsingRoaming, tdlib.files().isDataSaverEnabledOverRoaming())
      }, this);
    } else if (id == R.id.btn_inPrivateChats || id == R.id.btn_inGroupChats || id == R.id.btn_inChannelChats || id == R.id.btn_mediaMobileLimits || id == R.id.btn_mediaWiFiLimits || id == R.id.btn_mediaRoamingLimits) {
      int flags;
      int sizeOption = 0;
      int size = 0;
      if (id == R.id.btn_inPrivateChats) {
        flags = tdlib.files().getDownloadInPrivateChats();
      } else if (id == R.id.btn_inGroupChats) {
        flags = tdlib.files().getDownloadInGroupChats();
      } else if (id == R.id.btn_inChannelChats) {
        flags = tdlib.files().getDownloadInChannelChats();
      } else if (id == R.id.btn_mediaMobileLimits) {
        flags = tdlib.files().getExcludeOverMobile();
        size = tdlib.files().getDownloadLimitOverMobile();
        sizeOption = R.id.btn_size;
      } else if (id == R.id.btn_mediaWiFiLimits) {
        flags = tdlib.files().getExcludeOverWiFi();
        size = tdlib.files().getDownloadLimitOverWifi();
        sizeOption = R.id.btn_size;
      } else if (id == R.id.btn_mediaRoamingLimits) {
        flags = tdlib.files().getExcludeOverRoaming();
        size = tdlib.files().getDownloadLimitOverRoaming();
        sizeOption = R.id.btn_size;
      } else {
        throw new RuntimeException();
      }

      int currentValue = 0;
      String[] sizeOptions;
      if (sizeOption != 0) {
        sizeOptions = new String[TdlibFilesManager.DOWNLOAD_LIMIT_OPTIONS.length];
        for (int i = 0; i < sizeOptions.length; i++) {
          sizeOptions[i] = TdlibFilesManager.getDownloadLimitString(TdlibFilesManager.DOWNLOAD_LIMIT_OPTIONS[i]);
          if (TdlibFilesManager.DOWNLOAD_LIMIT_OPTIONS[i] == size) {
            currentValue = i;
          }
        }
      } else {
        sizeOptions = null;
      }

      showSettings(new SettingsWrapBuilder(id).setRawItems(new ListItem[] {
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_photos, 0, sizeOption != 0 ? R.string.NoPhotos : R.string.Photos, (flags & TdlibFilesManager.DOWNLOAD_FLAG_PHOTO) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_voice, 0, sizeOption != 0 ? R.string.NoVoiceMessages : R.string.VoiceMessages, (flags & TdlibFilesManager.DOWNLOAD_FLAG_VOICE) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_videoNote, 0, sizeOption != 0 ? R.string.NoVideoMessages : R.string.VideoMessages, (flags & TdlibFilesManager.DOWNLOAD_FLAG_VIDEO_NOTE) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_video, 0, sizeOption != 0 ? R.string.NoVideos : R.string.Videos, (flags & TdlibFilesManager.DOWNLOAD_FLAG_VIDEO) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_file, 0, sizeOption != 0 ? R.string.NoFiles : R.string.Files, (flags & TdlibFilesManager.DOWNLOAD_FLAG_FILE) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_music, 0, sizeOption != 0 ? R.string.NoMusic : R.string.Music, (flags & TdlibFilesManager.DOWNLOAD_FLAG_MUSIC) != 0),
        new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_gif, 0, sizeOption != 0 ? R.string.NoGIFs : R.string.GIFs, (flags & TdlibFilesManager.DOWNLOAD_FLAG_GIF) != 0),
      }).setIntDelegate(this).setSizeOptionId(sizeOption).setSizeValue(currentValue).setSizeValues(sizeOptions).setAllowResize(false));
    } else if (id == R.id.btn_cacheSettings) {
      navigateTo(new SettingsCacheController(context, tdlib));
    } else if (id == R.id.btn_showAdvanced) {
      final int index = adapter.indexOfViewById(R.id.btn_showAdvanced);

      if (index != -1) {
        List<ListItem> items = adapter.getItems();

        items.remove(index);
        items.remove(index);

        ListItem[] advancedItems = newAdvancedItems();

        ArrayUtils.ensureCapacity(items, items.size() + advancedItems.length);
        int i = index;
        for (ListItem item : advancedItems) {
          items.add(i++, item);
        }

        adapter.notifyItemRangeRemoved(index, 2);
        adapter.notifyItemRangeInserted(index, advancedItems.length);
      }
    }
  }

  // XGram: Automatic media download rows as Telegram's split rows. The row opens the media types; the switch after a
  // divider turns the chat type's download off (nothing downloads) or back on (the previous media types, or Telegram X's
  // defaults). The toggler has a click of its own, so the Compose renderer draws the row as an M3 split switch row.

  private static int autoDownloadChatType (int id) {
    if (id == R.id.btn_inPrivateChats) {
      return TdlibFilesManager.DOWNLOAD_CHAT_PRIVATE;
    } else if (id == R.id.btn_inGroupChats) {
      return TdlibFilesManager.DOWNLOAD_CHAT_GROUPS;
    } else if (id == R.id.btn_inChannelChats) {
      return TdlibFilesManager.DOWNLOAD_CHAT_CHANNELS;
    }
    return -1;
  }

  private void setAutoDownloadToggler (SettingView view, int chatType, boolean isUpdate) {
    if (view.getToggler() != null) {
      view.getToggler().setRadioEnabled(tdlib.files().isAutoDownloadEnabled(chatType), isUpdate);
      view.getToggler().setContentDescription(view.getName());
    }
  }

  private void setupAutoDownloadRow (SettingView view) {
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    // From the row's end to the divider: the switch's own view (66dp, M3E 72dp) and a gap before it.
    final int dividerEnd = Screen.dp(expressive ? 80f : 70f);
    // The name and the media types end 17dp before the divider (SettingView adds 17dp to the forced padding).
    view.forcePadding(0, dividerEnd);
    AutoDownloadDivider divider = new AutoDownloadDivider(view.getContext(), dividerEnd, expressive);
    divider.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    view.addView(divider);
    addThemeInvalidateListener(divider);
    view.getToggler().setOnClickListener(v -> toggleAutoDownload(view));
  }

  private void toggleAutoDownload (SettingView view) {
    if (isDestroyed() || !(view.getTag() instanceof ListItem)) {
      return;
    }
    final int id = ((ListItem) view.getTag()).getId();
    final int chatType = autoDownloadChatType(id);
    if (chatType == -1) {
      return;
    }
    final boolean isEnabled = !tdlib.files().isAutoDownloadEnabled(chatType);
    if (tdlib.files().setAutoDownloadEnabled(chatType, isEnabled)) {
      adapter.updateValuedSettingById(id);
    }
  }

  /** The vertical line between an Automatic media download row and its switch (start side in RTL). */
  private static final class AutoDownloadDivider extends View {
    private final int end;
    private final boolean expressive;

    AutoDownloadDivider (Context context, int end, boolean expressive) {
      super(context);
      this.end = end;
      this.expressive = expressive;
      setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw (Canvas c) {
      final int width = Math.max(1, Screen.dp(expressive ? 1f : .5f));
      final int height = Math.min(Screen.dp(32f), getMeasuredHeight());
      final int left = Lang.rtl() ? end - width : getMeasuredWidth() - end;
      final int top = (getMeasuredHeight() - height) / 2;
      final int color = expressive ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.OUTLINE_VARIANT) : Theme.separatorColor();
      c.drawRect(left, top, left + width, top + height, Paints.fillingPaint(color));
    }
  }

  // XGram: Download boost (XgramDownloadBoost)

  private static String[] xgramBoostLevelNames () {
    String[] levels = new String[com.fahadali.xgram.XgramDownloadBoost.LEVEL_NAMES.length];
    for (int i = 0; i < levels.length; i++) {
      levels[i] = Lang.getString(com.fahadali.xgram.XgramDownloadBoost.LEVEL_NAMES[i]);
    }
    return levels;
  }

  /** What the level in effect does (Off when boost is off), then how boost works. */
  private static CharSequence xgramDownloadBoostInfo () {
    return Lang.getString(com.fahadali.xgram.XgramDownloadBoost.description(com.fahadali.xgram.XgramDownloadBoost.level())) + "\n\n" + Lang.getString(R.string.XgramDownloadBoostInfo);
  }

  private void xgramUpdateDownloadBoostInfo () {
    int index = adapter.indexOfViewById(R.id.btn_xgramDownloadBoostInfo);
    if (index != -1) {
      adapter.getItems().get(index).setString(xgramDownloadBoostInfo());
      adapter.updateItem(index);
    }
  }

  private ListItem[] newAdvancedItems () {
    return new ListItem[] {
      new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_mediaMobileLimits, 0, R.string.RestrictOverMobile),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_mediaWiFiLimits, 0, R.string.RestrictOnWiFi),
        new ListItem(ListItem.TYPE_SEPARATOR_FULL),
        new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_mediaRoamingLimits, 0, R.string.RestrictOnRoaming),
        new ListItem(ListItem.TYPE_SHADOW_BOTTOM)
      // new SettingItem(SettingItem.TYPE_DESCRIPTION, 0, 0, R.string.SizeLimitDesc)
    };
  }

  @Override
  public void onApplySettings (@IdRes int id, SparseIntArray result) {
    if (id == R.id.btn_dataSaverForce) {
      final boolean forceMobile = result.get(R.id.btn_forceMobile) != 0;
      final boolean forceRoaming = result.get(R.id.btn_forceRoaming) != 0;

      if (tdlib.files().setDataSaverForcedOptions(forceMobile, forceRoaming)) {
        adapter.updateValuedSettingById(R.id.btn_dataSaver);
        adapter.updateValuedSettingById(id);
      }
    } else if (id == R.id.btn_lessDataForCalls) {
      final int res = result.get(R.id.btn_lessDataForCalls);
      final @DataSavingOption int option =
        res == R.id.btn_always ? DataSavingOption.ALWAYS :
        res == R.id.btn_mobile ? DataSavingOption.MOBILE :
        res == R.id.btn_roaming ? DataSavingOption.ROAMING :
        DataSavingOption.NEVER;

      if (tdlib.files().setVoipDataSavingOption(option)) {
        adapter.updateValuedSettingById(R.id.btn_lessDataForCalls);
      }
    } else if (id == R.id.btn_inPrivateChats || id == R.id.btn_inGroupChats || id == R.id.btn_inChannelChats || id == R.id.btn_mediaMobileLimits || id == R.id.btn_mediaWiFiLimits || id == R.id.btn_mediaRoamingLimits) {
      int size = 0;
      int flags = 0;
      final int itemCount = result.size();
      for (int i = 0; i < itemCount; i++) {
        int key = result.keyAt(i);
        int value = result.valueAt(i);
        if (key == R.id.btn_size) {
          size = TdlibFilesManager.DOWNLOAD_LIMIT_OPTIONS[value];
        } else if (key == R.id.btn_photos) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_PHOTO;
        } else if (key == R.id.btn_voice) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_VOICE;
        } else if (key == R.id.btn_videoNote) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_VIDEO_NOTE;
        } else if (key == R.id.btn_video) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_VIDEO;
        } else if (key == R.id.btn_file) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_FILE;
        } else if (key == R.id.btn_music) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_MUSIC;
        } else if (key == R.id.btn_gif) {
          flags |= TdlibFilesManager.DOWNLOAD_FLAG_GIF;
        }
      }

      boolean changed = false;
      if (id == R.id.btn_inPrivateChats) {
        changed = tdlib.files().setDownloadInPrivateChats(flags);
      } else if (id == R.id.btn_inGroupChats) {
        changed = tdlib.files().setDownloadInGroupChats(flags);
      } else if (id == R.id.btn_inChannelChats) {
        changed = tdlib.files().setDownloadInChannelChats(flags);
      } else if (id == R.id.btn_mediaMobileLimits) {
        changed = tdlib.files().setLimitsOverMobile(flags, size);
      } else if (id == R.id.btn_mediaWiFiLimits) {
        changed = tdlib.files().setLimitsOverWiFi(flags, size);
      } else if (id == R.id.btn_mediaRoamingLimits) {
        changed = tdlib.files().setLimitsOverRoaming(flags, size);
      }

      if (changed) {
        adapter.updateValuedSettingById(id);
      }
    }
  }
}
