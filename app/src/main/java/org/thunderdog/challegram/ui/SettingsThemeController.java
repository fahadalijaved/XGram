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
 * File created on 14/01/2017
 */
package org.thunderdog.challegram.ui;

import android.app.TimePickerDialog;
import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.util.SparseIntArray;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.luckycatlabs.sunrisesunset.SunriseSunsetCalculator;

import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.user.RemoveHelper;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.config.Device;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.helper.LocationHelper;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeCustom;
import org.thunderdog.challegram.theme.ThemeDelegate;
import org.thunderdog.challegram.theme.ThemeId;
import org.thunderdog.challegram.theme.ThemeInfo;
import org.thunderdog.challegram.theme.ThemeManager;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.AppUpdater;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.RadioView;
import org.thunderdog.challegram.widget.SliderWrapView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TimeZone;

import me.vkryl.core.BitwiseUtils;
import me.vkryl.core.DateUtils;
import me.vkryl.core.MathUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.collection.IntList;

public class SettingsThemeController extends RecyclerViewController<SettingsThemeController.Args> implements View.OnClickListener, ViewController.SettingsIntDelegate, SliderWrapView.RealTimeChangeListener, View.OnLongClickListener, AppUpdater.Listener {
  public SettingsThemeController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_themeSettings;
  }

  public static final int MODE_THEMES = 0;
  public static final int MODE_INTERFACE_OPTIONS = 1;
  public static final int MODE_CAMERA_SETTINGS = 2;
  /** XGram: one Settings: Media, links and camera: Tweaks' chat items with XGram's playback, music and link settings, from Chats and messages. */
  public static final int MODE_XGRAM_CHAT_OPTIONS = 3;
  /** XGram: Voice and video messages, from Media, links and camera: how they play and are recorded. */
  public static final int MODE_XGRAM_VOICE_OPTIONS = 4;

  public static class Args {
    private final int mode;

    public Args (int mode) {
      this.mode = mode;
    }
  }

  private int mode = MODE_THEMES;

  /** XGram: this is Media, links and camera (the picture on top of it, compose.tgx.TgxComposePages). */
  public boolean xgramIsChatOptions () {
    return mode == MODE_XGRAM_CHAT_OPTIONS;
  }

  public boolean xgramIsVoiceOptions () {
    return mode == MODE_XGRAM_VOICE_OPTIONS;
  }

  @Override
  public void setArguments (Args args) {
    super.setArguments(args);
    this.mode = args.mode;
  }

  @Override
  public CharSequence getName () {
    return com.fahadali.xgram.appearance.XgramR6B6Lists.title(mode == MODE_XGRAM_VOICE_OPTIONS ? R.string.XgramHeaderVoiceVideo : mode == MODE_CAMERA_SETTINGS ? R.string.CameraSettings : mode == MODE_INTERFACE_OPTIONS ? R.string.XgramMainAdvanced /* XGram: one Settings: Advanced */ : mode == MODE_XGRAM_CHAT_OPTIONS ? R.string.XgramChatOptions : R.string.Themes);
  }

  private SettingsAdapter adapter;

  private int currentNightMode = Settings.NIGHT_MODE_NONE;
  private int currentNightPercentage;
  private boolean lightSensorAvailable;
  private float maxSensorValue;
  private LocationHelper locationHelper;

  private List<ThemeInfo> builtinThemes;
  private List<ThemeInfo> installedThemes;
  private List<ThemeInfo> myThemes;

  private final Comparator<ThemeInfo> themeComparator = (a, b) -> a.isInstalled() != b.isInstalled() ? (a.isInstalled() ? -1 : 1) : Integer.compare(a.getId(), b.getId());

  @Override
  public void destroy () {
    super.destroy();
    cancelLocationRequest();
    context().appUpdater().removeListener(this);
  }

  private void cancelLocationRequest () {
    if (locationHelper != null) {
      locationHelper.cancel();
      locationHelper = null;
    }
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    adapter = new SettingsAdapter(this) {
      @Override
      protected void setValuedSetting (ListItem item, SettingView v, boolean isUpdate) {
        v.setDrawModifier(item.getDrawModifier());
        final int itemId = item.getId();
        if (xgramBindMediaRow(itemId, v, isUpdate)) { // XGram: its rows on Media, links and camera
          return;
        }
        if (itemId == R.id.btn_theme) {
          v.setName(item.getString()); // FIXME in {@link SettingsAdapter#updateValuedItemByPosition}?
          RadioView view = v.findRadioView();
          if (view != null)
            view.setChecked(item.isSelected(), isUpdate);
        } else if (itemId == R.id.btn_xgramSettingsClassic) {
          v.getToggler().setRadioEnabled(com.fahadali.xgram.XgramSettings.instance().classicSettingsLayout(), isUpdate); // XGram
        } else if (itemId == R.id.btn_autoplayGIFs) {
          v.getToggler().setRadioEnabled(Settings.instance().needAutoplayGIFs(), isUpdate);
        } else if (itemId == R.id.btn_cameraSetting) {
          v.getToggler().setRadioEnabled(Settings.instance().getNewSetting(item.getLongId()) != item.getBoolValue(), isUpdate);
        } else if (itemId == R.id.btn_xgramCameraVideo4k) {
          v.getToggler().setRadioEnabled(com.fahadali.xgram.XgramSettings.instance().cameraVideo4k(), isUpdate);
        } else if (itemId == R.id.btn_xgramCameraVideo60) {
          v.getToggler().setRadioEnabled(com.fahadali.xgram.XgramSettings.instance().cameraVideo60(), isUpdate);
        } else if (itemId == R.id.btn_cameraRatio) {
          int ratioMode = Settings.instance().getCameraAspectRatioMode();
          switch (ratioMode) {
            case Settings.CAMERA_RATIO_1_1:
              v.setData("1:1");
              break;
            case Settings.CAMERA_RATIO_4_3:
              v.setData("4:3");
              break;
            case Settings.CAMERA_RATIO_FULL_SCREEN:
              v.setData(R.string.CameraRatioFull);
              break;
            case Settings.CAMERA_RATIO_16_9:
            default:
              v.setData("16:9");
              break;
          }
        } else if (itemId == R.id.btn_cameraVolume) {
          switch (Settings.instance().getCameraVolumeControl()) {
            case Settings.CAMERA_VOLUME_CONTROL_SHOOT:
              v.setData(R.string.CameraVolumeShoot);
              break;
            case Settings.CAMERA_VOLUME_CONTROL_ZOOM:
              v.setData(R.string.CameraVolumeZoom);
              break;
            case Settings.CAMERA_VOLUME_CONTROL_NONE:
              v.setData(R.string.CameraVolumeNone);
              break;
          }
        } else if (itemId == R.id.btn_cameraType) {
          if (Config.CAMERA_X_AVAILABLE) {
            int type = Settings.instance().getCameraType();
            switch (type) {
              case Settings.CAMERA_TYPE_LEGACY:
                v.setData(R.string.CameraTypeLegacy);
                break;
              case Settings.CAMERA_TYPE_SYSTEM:
                v.setData(R.string.CameraTypeSystem);
                break;
              case Settings.CAMERA_TYPE_X:
                v.setData(R.string.XgramCameraTypeX);
                break;
            }
          } else {
            v.getToggler().setRadioEnabled(Settings.instance().getCameraType() == Settings.CAMERA_TYPE_SYSTEM, isUpdate);
          }
        } else if (itemId == R.id.btn_secret_batmanTransitions) {
          v.getToggler().setRadioEnabled(Settings.instance().getNewSetting(Settings.SETTING_FLAG_BATMAN_POLL_TRANSITIONS), isUpdate);
        } else if (itemId == R.id.btn_autoNightModeScheduled_location) {
          if (isUpdate) {
            v.setEnabledAnimated(locationHelper == null);
          } else {
            v.setEnabled(locationHelper == null);
          }
          v.setName(locationHelper == null ? R.string.AutoNightModeScheduledByLocation : R.string.AutoNightModeScheduledByLocationProgress);
          v.invalidate();
        } else if (itemId == R.id.btn_earpieceMode || itemId == R.id.btn_earpieceModeVideo) {
          switch (Settings.instance().getEarpieceMode(item.getId() == R.id.btn_earpieceModeVideo)) {
            case Settings.EARPIECE_MODE_ALWAYS:
              v.setData(R.string.EarpieceModeAlways);
              break;
            case Settings.EARPIECE_MODE_PROXIMITY:
              v.setData(R.string.EarpieceModeProximity);
              break;
            case Settings.EARPIECE_MODE_NEVER:
              v.setData(R.string.EarpieceModeNever);
              break;
          }
        } else if (itemId == R.id.btn_forceExoPlayerExtensions) {
          v.getToggler().setRadioEnabled(Settings.instance().getNewSetting(Settings.SETTING_FLAG_FORCE_EXO_PLAYER_EXTENSIONS), isUpdate);
        } else if (itemId == R.id.btn_audioCompression) {
          v.getToggler().setRadioEnabled(!Settings.instance().getNewSetting(Settings.SETTING_FLAG_NO_AUDIO_COMPRESSION), isUpdate);
        } else if (itemId == R.id.btn_sizeUnit) {
          v.setData(Settings.instance().getNewSetting(Settings.SETTING_FLAG_USE_METRIC_FILE_SIZE_UNITS) ? R.string.SizeUnitMetric : R.string.SizeUnitBinary);
        } else if (itemId == R.id.btn_instantViewMode) {
          switch (Settings.instance().getInstantViewMode()) {
            case Settings.INSTANT_VIEW_MODE_ALL:
              v.setData(R.string.AutoInstantViewAll);
              break;
            case Settings.INSTANT_VIEW_MODE_INTERNAL:
              v.setData(R.string.AutoInstantViewTelegram);
              break;
            case Settings.INSTANT_VIEW_MODE_NONE:
              v.setData(R.string.AutoInstantViewNone);
              break;
          }
        } else if (itemId == R.id.btn_hqRounds) {
          v.getToggler().setRadioEnabled(Settings.instance().needHqRoundVideos(), isUpdate);
        } else if (itemId == R.id.btn_rearRounds) {
          v.getToggler().setRadioEnabled(Settings.instance().startRoundWithRear(), isUpdate);
        } else if (itemId == R.id.btn_autoNightModeScheduled_timeOff || itemId == R.id.btn_autoNightModeScheduled_timeOn) {
          int time = v.getId() == R.id.btn_autoNightModeScheduled_timeOn ? Settings.instance().getNightModeScheduleOn() : Settings.instance().getNightModeScheduleOff();
          v.setData(U.timeToString(time));
        } else if (itemId == R.id.btn_systemEmoji) {
          v.getToggler().setRadioEnabled(Settings.instance().useSystemEmoji(), isUpdate);
        } else if (itemId == R.id.btn_customVibrations) {
          v.getToggler().setRadioEnabled(Settings.instance().useCustomVibrations(), isUpdate);
        } else if (itemId == R.id.btn_useInAppBrowser) {
          v.getToggler().setRadioEnabled(Settings.instance().useInAppBrowser(), isUpdate);
        } else if (itemId == R.id.btn_switchRtl) {
          v.getToggler().setRadioEnabled(Lang.rtl(), isUpdate);
        } else if (itemId == R.id.btn_sendByEnter) {
          v.getToggler().setRadioEnabled(Settings.instance().needSendByEnter(), isUpdate);
        } else if (itemId == R.id.btn_toggleNewSetting || itemId == R.id.btn_wrapCodeBlocks) {
          updateSettingView(v, item, isUpdate);
        } else if (itemId == R.id.btn_updateAutomatically) {
          int mode = Settings.instance().getAutoUpdateMode();
          v.getToggler().setRadioEnabled(mode != Settings.AUTO_UPDATE_MODE_NEVER, isUpdate);
          switch (mode) {
            case Settings.AUTO_UPDATE_MODE_NEVER:
              v.setData(R.string.AutoUpdateNever);
              break;
            case Settings.AUTO_UPDATE_MODE_ALWAYS:
              v.setData(R.string.AutoUpdateAlways);
              break;
            case Settings.AUTO_UPDATE_MODE_WIFI_ONLY:
              v.setData(R.string.AutoUpdateWiFi);
              break;
            case Settings.AUTO_UPDATE_MODE_PROMPT:
              v.setData(R.string.AutoUpdatePrompt);
              break;
          }
        } else if (itemId == R.id.btn_checkUpdates) {
          switch (context().appUpdater().state()) {
            case AppUpdater.State.NONE: {
              v.setEnabledAnimated(true, isUpdate);
              v.setName(R.string.CheckForUpdates);
              break;
            }
            case AppUpdater.State.CHECKING: {
              v.setEnabledAnimated(false, isUpdate);
              v.setName(R.string.CheckingForUpdates);
              break;
            }
            case AppUpdater.State.AVAILABLE: {
              v.setEnabledAnimated(true, isUpdate);
              long bytesToDownload = context().appUpdater().totalBytesToDownload() - context().appUpdater().bytesDownloaded();
              if (bytesToDownload > 0) {
                v.setName(Lang.getStringBold(R.string.DownloadUpdateSize, Strings.buildSize(bytesToDownload)));
              } else {
                v.setName(R.string.DownloadUpdate);
              }
              break;
            }
            case AppUpdater.State.DOWNLOADING: {
              v.setEnabledAnimated(false, isUpdate);
              v.setName(Lang.getDownloadProgress(context().appUpdater().bytesDownloaded(), context().appUpdater().totalBytesToDownload(), true));
              break;
            }
            case AppUpdater.State.READY_TO_INSTALL: {
              v.setEnabledAnimated(true, isUpdate);
              v.setName(R.string.InstallUpdate);
              break;
            }
          }
        }
      }
    };

    ArrayList<ListItem> items = new ArrayList<>();

    if (mode == MODE_THEMES) {
      adapter.setOnLongClickListener(this);

      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));

      // XGram: one Settings: this page is the color theme and night mode only, opened from Appearance. Bubbles, wallpaper,
      // icon pack and message style are on XGram's Appearance page, Chat list view on its Chat list page, in both designs
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.ColorTheme));

      this.builtinThemes = ThemeManager.instance().getBuiltinThemes();
      addThemeGroup(items, builtinThemes, false);

      List<ThemeInfo> customThemes = Settings.instance().getCustomThemes();
      Collections.sort(customThemes, themeComparator);
      this.installedThemes = new ArrayList<>();
      this.myThemes = new ArrayList<>();
      for (ThemeInfo theme : customThemes) {
        if (theme.isInstalled()) {
          installedThemes.add(theme);
        } else {
          myThemes.add(theme);
        }
      }

      addThemeGroup(items, installedThemes, false);
      addThemeGroup(items, myThemes, true);

      lightSensorAvailable = false;
      maxSensorValue = SensorManager.LIGHT_CLOUDY / 5;
      try {
        SensorManager sensorManager = (SensorManager) UI.getContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
          Sensor sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
          lightSensorAvailable = sensor != null;
          if (lightSensorAvailable) {
            lightSensorAvailable = (maxSensorValue = Math.min(maxSensorValue, sensor.getMaximumRange())) > 0f;
            if (lightSensorAvailable) {
              maxSensorValue = Math.max(maxSensorValue, Settings.MAX_NIGHT_LUX_DEFAULT * 1.5f);
            }
          }
        }
      } catch (Throwable t) {
        Log.i("Cannot access light sensor", t);
      }

      currentNightMode = Settings.instance().getNightMode();
      float value = maxSensorValue != 0f ? MathUtils.clamp(Settings.instance().getMaxNightLux() / maxSensorValue) : 0f;
      currentNightPercentage = (int) (100f * value);

      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.AutoNightMode));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_autoNightModeNone, 0, R.string.AutoNightDisabled, R.id.btn_autoNightMode, currentNightMode == Settings.NIGHT_MODE_NONE));
      if (Settings.NIGHT_MODE_DEFAULT == Settings.NIGHT_MODE_SYSTEM || (currentNightMode == Settings.NIGHT_MODE_SYSTEM || context().hasSystemNightMode())) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_autoNightModeSystem, 0, Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? R.string.AutoNightSystemQ : R.string.AutoNightSystem, R.id.btn_autoNightMode, currentNightMode == Settings.NIGHT_MODE_SYSTEM));
      }

      if (lightSensorAvailable) {
        adapter.setSliderChangeListener(this);
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_autoNightModeAuto, 0, R.string.AutoNightAutomatic, R.id.btn_autoNightMode, currentNightMode == Settings.NIGHT_MODE_AUTO));
      }

      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_autoNightModeScheduled, 0, R.string.AutoNightScheduled, R.id.btn_autoNightMode, currentNightMode == Settings.NIGHT_MODE_SCHEDULED));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

      switch (currentNightMode) {
        case Settings.NIGHT_MODE_NONE: {
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_autoNightMode_description, 0, lightSensorAvailable ? R.string.AutoNightModeDescription : R.string.AutoNightModeDescriptionScheduled));
          break;
        }
        case Settings.NIGHT_MODE_SYSTEM: {
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_autoNightMode_description, 0, Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? R.string.AutoNightModeDescriptionSystemQ : R.string.AutoNightModeDescriptionSystem));
          break;
        }
        case Settings.NIGHT_MODE_AUTO: {
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
          items.add(newBrightnessItem());
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_autoNightMode_description, 0, Lang.getString(R.string.AutoNightModeDescriptionAuto, currentNightPercentage), false));
          break;
        }
        case Settings.NIGHT_MODE_SCHEDULED: {
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
          items.add(newScheduleItem(true));
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(newScheduleItem(false));
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(newScheduleLocationItem());
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_autoNightMode_description, 0, Lang.getString(R.string.AutoNightModeDescriptionScheduled), false));
          break;
        }
      }

      RemoveHelper.attach(recyclerView, new RemoveHelper.Callback() {
        @Override
        public boolean canRemove (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, int position) {
          ListItem item = (ListItem) viewHolder.itemView.getTag();
          return item != null && item.getId() == R.id.btn_theme && ((ThemeInfo) item.getData()).isCustom();
        }

        @Override
        public void onRemove (RecyclerView.ViewHolder viewHolder) {
          ThemeInfo theme = (ThemeInfo) ((ListItem) viewHolder.itemView.getTag()).getData();
          tdlib.ui().showDeleteThemeConfirm(SettingsThemeController.this, theme, () -> deleteTheme(theme, true));
        }
      });
    } else if (mode == MODE_XGRAM_VOICE_OPTIONS) { // XGram
      // Telegram X's Playback through earpiece, for each kind of message; the camera rows are the video messages'
      items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderPlayback));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_earpieceMode, 0, R.string.XgramEarpieceVoice));
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_earpieceModeVideo, 0, R.string.XgramEarpieceVideo));
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramSkipSilence, 0, R.string.XgramSkipSilence));
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramReadAloudSetting, 0, R.string.XgramReadAloudSetting));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

      // The voice messages' two, then the video messages'
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderRecording));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramVoiceHq, 0, R.string.XgramVoiceHq));
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramVoiceNoiseFilter, 0, R.string.XgramVoiceNoiseFilter));
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_rearRounds, 0, R.string.UseRearRoundVideos));
      if (!Device.NEED_HQ_ROUND_VIDEOS && Config.ROUND_VIDEOS_RECORD_SUPPORTED) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_hqRounds, 0, R.string.UseHqRoundVideos));
      }
      if (com.fahadali.xgram.camera.XgramRoundWide.isSupported(context)) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramRoundWide, 0, R.string.XgramRoundWide));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    } else if (mode == MODE_INTERFACE_OPTIONS || mode == MODE_XGRAM_CHAT_OPTIONS) {
      // XGram: one Settings: Telegram X's Tweaks in two pages: the chat items (media, links, voice and video messages,
      // camera) open from Chats and messages, with XGram's own; Advanced keeps the technical ones
      final boolean xgramChatPart = mode == MODE_XGRAM_CHAT_OPTIONS;
      if (xgramChatPart) {
        // Playback: Autoplay GIFs decides whether videos in the chat start by themselves too (the note says so)
        items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET_SMALL));
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderPlayback));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_autoplayGIFs, 0, R.string.AutoplayGifs));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramInlineVideo, 0, R.string.XgramInlineVideo));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramInlineVideoStart, 0, R.string.XgramInlineVideoStart));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_xgramInlineVideoInfo, 0, com.fahadali.xgram.XgramSettingDeps.inlineVideoInfo()));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramVideoAutoHide, 0, R.string.XgramVideoAutoHide));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramVideoAutoHideInfo));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramVideoQualityWifi, 0, R.string.XgramQualityWifi));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramVideoQualityMobile, 0, R.string.XgramQualityMobile));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramQualityInfo));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramSpoilerNoBlur, 0, R.string.XgramSpoilerNoBlur));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramKeepScreenOn, 0, R.string.XgramKeepScreenOn));
        // XGram: Display sensitive content and Ignore content restrictions are on Privacy and Security › This device
        if (Settings.instance().getNewSetting(Settings.SETTING_FLAG_EXPLICIT_DICE)) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleNewSetting, 0, R.string.UseExplicitDice).setLongId(Settings.SETTING_FLAG_EXPLICIT_DICE));
        }
        if (!Config.AUTOMATIC_CODE_WRAPPING) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(
            ListItem.TYPE_RADIO_SETTING,
            R.id.btn_wrapCodeBlocks,
            0,
            R.string.WrapCodeBlocks
          ).setLongId(Settings.SETTING_FLAG_WRAP_CODE_BLOCKS));
        }
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        // XGram: the words in photos, for the search in a chat
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, com.fahadali.xgram.files.XgramPdf.isSupported() ? R.string.XgramHeaderPicturesFiles : R.string.XgramHeaderPictures));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramPictureText, 0, R.string.XgramPictureText));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramPictureTextInfo));

        // XGram: files that open in XGram itself
        if (com.fahadali.xgram.files.XgramPdf.isSupported()) {
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
          items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramPdf, 0, R.string.XgramPdf));
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramPdfInfo));
        }

        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramVoiceVideo, 0, R.string.XgramHeaderVoiceVideo));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderMusic));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramPlayerLyrics, 0, R.string.XgramPlayerLyrics));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramPlayerLyricsInfo));

        // Links: how they open, then what XGram does to the ones you send
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderLinks));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        if (Config.IN_APP_BROWSER_AVAILABLE) {
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_useInAppBrowser, 0, R.string.UseInAppBrowser, Settings.instance().useInAppBrowser()));
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        }
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_instantViewMode, 0, R.string.AutoInstantView));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleNewSetting, 0, R.string.OpenEmbed).setLongId(Settings.SETTING_FLAG_NO_EMBEDS).setBoolValue(true));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.getMarkdownString(this, R.string.OpenEmbedDesc), false));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramMusicLinks, 0, R.string.XgramMusicLinks));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramCleanLinks, 0, R.string.XgramCleanLinks));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramFixLinkPreviews, 0, R.string.XgramFixLinkPreviews));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramFixLinkPreviewsInfo));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT_WITH_TOGGLER, R.id.btn_xgramTextFinds, 0, R.string.XgramFinds));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramFindsInfo));

        // XGram: Prompt before calling is on Notifications and sounds › Calls. No Send with Enter: XGram's Enter to send is
        // what Enter does; Hide keyboard on chat scroll, Edit Markdown and Remember media grouping are with it on Message box
        // and sending. Swipe actions and Separate photo and video tabs are on Chats and messages, Chat Previews on Chat list
        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.XgramHeaderCamera));
        if (Config.CUSTOM_CAMERA_AVAILABLE) {
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
          if (Config.CAMERA_X_AVAILABLE) {
            items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_cameraType, 0, R.string.CameraType));
          } else {
            items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_cameraType, 0, R.string.CameraUseSystem));
          }
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_cameraSetting, 0, R.string.CameraKeepMedia).setLongId(Settings.SETTING_FLAG_CAMERA_KEEP_DISCARDED_MEDIA));
          boolean hasSettings = Settings.instance().getCameraType() != Settings.CAMERA_TYPE_SYSTEM;
          if (hasSettings) {
            List<ListItem> cameraSettings = getCameraSettings(Settings.instance().getCameraType());
            items.addAll(cameraSettings);
          }
          items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
          if (hasSettings) {
            items.add(newCameraFlipInfoItem());
          }
        }

      } else {
        // XGram: no Custom Vibrations: all it did was FLAG_IGNORE_GLOBAL_SETTING, which Android 13+ ignores for apps. XGram's
        // Haptic feedback (Settings › XGram › Appearance) turns every haptic on or off.
        // XGram: one Settings: Reduce Motion and Use System Fonts moved to Appearance, in both designs
        if (Lang.rtl() || Lang.getLanguageDirection() != Lang.LANGUAGE_DIRECTION_LTR) {
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_switchRtl, 0, R.string.RtlLayout));
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        }
        /*if (Config.ALLOW_SYSTEM_EMOJI) {
          items.add(new SettingItem(SettingItem.TYPE_SEPARATOR_FULL));
          items.add(new SettingItem(SettingItem.TYPE_RADIO_SETTING, R.id.btn_systemEmoji, 0, R.string.AndroidEmoji));
        }*/
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_sizeUnit, 0, R.string.SizeUnit));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.Other));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_forceExoPlayerExtensions, 0, R.string.ForceBuiltinDecoding));
        if (Config.HLS_VIDEO_ENABLED) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleNewSetting, 0, R.string.DisableHlsVideo).setLongId(Settings.SETTING_FLAG_FORCE_DISABLE_HLS_VIDEO));
        }
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_audioCompression, 0, R.string.CompressAudio));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

        // XGram: one Settings: Advanced (this page) has Backup and reset
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramSectionBackup, R.drawable.baseline_import_export_24, R.string.XgramBackup));
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_xgramLogsShare, R.drawable.baseline_share_24, R.string.XgramLogsShare));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        // XGram: Settings layout: Classic, Telegram X's list with the XGram settings page, for those who liked it
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramSettingsClassic, 0, R.string.XgramSettingsClassic));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramSettingsClassicInfo));

        com.fahadali.xgram.XgramLogs.testerLevel(tdlib, testerLevel -> runOnUiThreadOptional(() -> {
          boolean needBatman = testerLevel >= Tdlib.TesterLevel.MIN_LEVEL_FOR_BATMAN_EFFECT || Settings.instance().getNewSetting(Settings.SETTING_FLAG_BATMAN_POLL_TRANSITIONS);
          int index = adapter.indexOfViewById(R.id.btn_secret_batmanTransitions);
          boolean hasBatman = index != -1;
          if (needBatman != hasBatman) {
            if (needBatman) {
              index = adapter.indexOfViewByIdReverse(R.id.btn_forceExoPlayerExtensions); // XGram: the group's first row (Use System Fonts is on Appearance)
              if (index != -1) {
                adapter.getItems().addAll(index, Arrays.asList(
                  new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_secret_batmanTransitions, 0, R.string.BatmanTransitions),
                  new ListItem(ListItem.TYPE_SEPARATOR_FULL)
                ));
                adapter.notifyItemRangeInserted(index, 2);
              }
            } else {
              adapter.removeRange(index, 2);
            }
          }
        }));
      }
    } else if (mode == MODE_CAMERA_SETTINGS) {
      // TODO
    } else {
      throw new IllegalArgumentException("mode == " + mode);
    }

    adapter.setItems(items, true);
    recyclerView.setAdapter(adapter);

    tdlib.wallpaper().getBackgrounds(null, Theme.isDark());
  }

  /** XGram: Camera X's video choices (stabilisation is on wherever the camera has it); right after the photo ratio. */
  private static List<ListItem> xgramCameraVideoSettings () {
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCameraVideo4k, 0, R.string.XgramCameraVideo4k));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_xgramCameraVideo60, 0, R.string.XgramCameraVideo60));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    return items;
  }

  private static List<ListItem> getCameraSettings (int cameraType) {
    List<ListItem> items = new ArrayList<>();
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_cameraSetting, 0, R.string.CameraGrid).setLongId(Settings.SETTING_FLAG_CAMERA_SHOW_GRID));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_cameraVolume, 0, R.string.CameraVolume));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_cameraRatio, 0, R.string.CameraRatio));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    if (cameraType == Settings.CAMERA_TYPE_X) {
      items.addAll(xgramCameraVideoSettings());
    }
    items.add(new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_cameraSetting, 0, R.string.CameraFlip).setLongId(Settings.SETTING_FLAG_CAMERA_NO_FLIP).setBoolValue(true));
    return items;
  }

  @Override
  public void onAppUpdateStateChanged (int state, int oldState, boolean isApk) {
    if (oldState == AppUpdater.State.CHECKING && state == AppUpdater.State.NONE) {
      // Slight delay
      runOnUiThread(() ->
        adapter.updateValuedSettingById(R.id.btn_checkUpdates),
        250
      );
    } else {
      adapter.updateValuedSettingById(R.id.btn_checkUpdates);
    }
  }

  @Override
  public void onAppUpdateDownloadProgress (long bytesDownloaded, long totalBytesToDownload) {
    adapter.updateValuedSettingById(R.id.btn_checkUpdates);
  }

  private static ListItem newCameraFlipInfoItem () {
    return new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.CameraFlipInfo);
  }

  public void updateSelectedIconPack () {
    if (adapter != null)
      adapter.updateValuedSettingById(R.id.btn_icon);
  }

  private static ListItem newItem (ThemeInfo theme) {
    int themeId = theme.getId();
    ListItem item;
    boolean isCustom = ThemeManager.isCustomTheme(themeId);
    ThemeDelegate currentTheme = ThemeManager.instance().currentTheme();
    boolean isCurrent = currentTheme.getId() == theme.getId();
    if (isCustom) {
      item = new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_theme, 0, theme.getName(), false);
    } else {
      item = new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_theme, 0, ThemeManager.getBuiltinThemeName(themeId));
    }
    if (isCurrent && isCustom && !theme.hasLoadedTheme()) {
      theme.setLoadedTheme((ThemeCustom) currentTheme);
    }
    item.setData(theme);
    item.setIntValue(themeId);
    item.setSelected(isCurrent);
    item.setRadioColorId(Theme.getCircleColorId(isCustom ? theme.parentThemeId() : themeId));
    return item;
  }

  @Override
  public boolean saveInstanceState (Bundle outState, String keyPrefix) {
    super.saveInstanceState(outState, keyPrefix);
    outState.putInt(keyPrefix + "mode", mode);
    return true;
  }

  @Override
  public boolean restoreInstanceState (Bundle in, String keyPrefix) {
    super.restoreInstanceState(in, keyPrefix);
    this.mode = in.getInt(keyPrefix + "mode", MODE_THEMES);
    return true;
  }

  @Override
  protected boolean needPersistentScrollPosition () {
    return true;
  }

  private void setThemeSelected (@ThemeId int themeId, boolean selected) {
    int index = findThemeCell(themeId);
    if (index != -1) {
      ListItem item = adapter.getItems().get(index);
      if (item.isSelected() != selected) {
        item.setSelected(selected);
        adapter.updateValuedSettingByPosition(index);
      }
    }
  }

  @Override
  public void onThemeChanged (ThemeDelegate fromTheme, ThemeDelegate toTheme) {
    setThemeSelected(fromTheme.getId(), false);
    setThemeSelected(toTheme.getId(), true);
    ThemeInfo newTheme = findThemeInfo(toTheme);
    if (newTheme != null && currentTheme != newTheme) {
      currentTheme = newTheme;
      if (createThemeItem != null && createThemeItem.setStringIfChanged(Lang.getStringBold(R.string.ThemeCreateInfo, currentTheme.getName()))) {
        adapter.updateValuedSettingByPosition(adapter.indexOfView(createThemeItem));
      }
    }
  }

  private ListItem newBrightnessItem () {
    return new ListItem(ListItem.TYPE_SLIDER_BRIGHTNESS).setIntValue(Float.floatToIntBits(maxSensorValue)).setSliderInfo(null, Float.floatToIntBits(Settings.instance().getMaxNightLux()));
  }

  private static ListItem newScheduleItem (boolean isTurnOn) {
    if (isTurnOn) {
      return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_autoNightModeScheduled_timeOn, 0, R.string.AutoNightModeScheduledTurnOn);
    } else {
      return new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_autoNightModeScheduled_timeOff, 0, R.string.AutoNightModeScheduledTurnOff);
    }
  }

  private static ListItem newScheduleLocationItem () {
    return new ListItem(ListItem.TYPE_SETTING, R.id.btn_autoNightModeScheduled_location);
  }

  private static List<ListItem> newAutoUpdateConfigurationItems () {
    return Arrays.asList(
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleNewSetting, 0, R.string.InstallBetas).setLongId(Settings.SETTING_FLAG_DOWNLOAD_BETAS),
      new ListItem(ListItem.TYPE_SEPARATOR_FULL),
      new ListItem(ListItem.TYPE_SETTING, R.id.btn_checkUpdates, 0, R.string.CheckForUpdates)
    );
  }

  @Override
  public void onThemeAutoNightModeChanged (int autoNightMode) {
    setCurrentNightMode(autoNightMode, false);
  }

  public void setCurrentNightMode (int autoNightMode, boolean byUserRequest) {
    if (this.currentNightMode != autoNightMode) {
      int oldNightMode = this.currentNightMode;
      this.currentNightMode = autoNightMode;
      int newResultId;
      switch (autoNightMode) {
        case Settings.NIGHT_MODE_NONE:
          newResultId = R.id.btn_autoNightModeNone;
          break;
        case Settings.NIGHT_MODE_AUTO:
          newResultId = R.id.btn_autoNightModeAuto;
          break;
        case Settings.NIGHT_MODE_SCHEDULED:
          newResultId = R.id.btn_autoNightModeScheduled;
          break;
        case Settings.NIGHT_MODE_SYSTEM:
          newResultId = R.id.btn_autoNightModeSystem;
          break;
        default:
          throw new IllegalArgumentException("autoNightMode == " + autoNightMode);
      }
      adapter.setIntResult(R.id.btn_autoNightMode, newResultId);

      List<ListItem> items = adapter.getItems();
      int descriptionPosition = items.size() - 1;
      ListItem descriptionItem = items.get(descriptionPosition);
      boolean descriptionChanged = false;
      switch (autoNightMode) {
        case Settings.NIGHT_MODE_NONE:
          descriptionChanged = lightSensorAvailable || oldNightMode != Settings.NIGHT_MODE_SCHEDULED;
          if (descriptionChanged) {
            descriptionChanged = descriptionItem.setStringIfChanged(lightSensorAvailable ? R.string.AutoNightModeDescription : R.string.AutoNightModeDescriptionScheduled);
          }
          break;
        case Settings.NIGHT_MODE_SYSTEM:
          descriptionChanged = descriptionItem.setStringIfChanged(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? R.string.AutoNightModeDescriptionSystemQ : R.string.AutoNightModeDescriptionSystem);
          break;
        case Settings.NIGHT_MODE_AUTO:
          descriptionChanged = descriptionItem.setStringIfChanged(Lang.getString(R.string.AutoNightModeDescriptionAuto, currentNightPercentage));
          break;
        case Settings.NIGHT_MODE_SCHEDULED:
          descriptionChanged = lightSensorAvailable || oldNightMode != Settings.NIGHT_MODE_NONE;
          if (descriptionChanged) {
            descriptionChanged = descriptionItem.setStringIfChanged(R.string.AutoNightModeDescriptionScheduled);
          }
          break;
      }
      if (descriptionChanged) {
        adapter.notifyItemChanged(descriptionPosition);
      }
      if (autoNightMode == Settings.NIGHT_MODE_NONE || autoNightMode == Settings.NIGHT_MODE_SYSTEM) {
        int itemCount = oldNightMode == Settings.NIGHT_MODE_NONE || oldNightMode == Settings.NIGHT_MODE_SYSTEM ? 0 : oldNightMode == Settings.NIGHT_MODE_SCHEDULED ? 5 + 2 : 1 + 2;
        if (itemCount > 0) {
          adapter.removeRange(descriptionPosition - itemCount, itemCount);
        }
      } else if (oldNightMode == Settings.NIGHT_MODE_NONE || oldNightMode == Settings.NIGHT_MODE_SYSTEM) {
        int index = descriptionPosition;
        items.add(index++, new ListItem(ListItem.TYPE_SHADOW_TOP));
        switch (autoNightMode) {
          case Settings.NIGHT_MODE_AUTO:
            items.add(index++, newBrightnessItem());
            break;
          case Settings.NIGHT_MODE_SCHEDULED:
            items.add(index++, newScheduleItem(true));
            items.add(index++, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
            items.add(index++, newScheduleItem(false));
            items.add(index++, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
            items.add(index++, newScheduleLocationItem());
            break;
        }
        items.add(index++, new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        adapter.notifyItemRangeInserted(descriptionPosition, index - descriptionPosition);
      } else if (oldNightMode == Settings.NIGHT_MODE_SCHEDULED) {
        int centerPosition = descriptionPosition - 5;
        items.set(centerPosition, newBrightnessItem());
        adapter.notifyItemChanged(centerPosition);
        adapter.removeRange(centerPosition + 1, 3);
        adapter.removeItem(centerPosition - 1);
      } else if (oldNightMode == Settings.NIGHT_MODE_AUTO) {
        int adjustPosition = descriptionPosition - 2;
        items.set(adjustPosition, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        adapter.notifyItemChanged(adjustPosition);
        items.add(adjustPosition, newScheduleItem(true));
        adapter.notifyItemInserted(adjustPosition);
        adjustPosition += 2;
        items.add(adjustPosition, newScheduleLocationItem());
        items.add(adjustPosition, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(adjustPosition, newScheduleItem(false));
        adapter.notifyItemRangeInserted(adjustPosition, 3);
      }
      if ((autoNightMode != Settings.NIGHT_MODE_NONE && autoNightMode != Settings.NIGHT_MODE_SCHEDULED) && byUserRequest) {
        ((LinearLayoutManager) getRecyclerView().getLayoutManager()).scrollToPositionWithOffset(items.size() - 1, 0);
      }
    }
  }

  /*private boolean canChooseWallpaper;

  private void setCanChooseWallpaper (boolean canChooseWallpaper) {
    if (this.canChooseWallpaper != canChooseWallpaper) {
      this.canChooseWallpaper = canChooseWallpaper;
      if (canChooseWallpaper) {
        int i = adapter.indexOfViewById(R.id.btn_forcePlainChannels);
        if (i != -1) {
          adapter.getItems().add(i + 1, new SettingItem(SettingItem.TYPE_SETTING, R.id.btn_chatBackground, 0, R.string.Wallpaper));
          adapter.getItems().add(i + 1, new SettingItem(SettingItem.TYPE_SEPARATOR_FULL));
          adapter.notifyItemRangeInserted(i + 1, 2);
        }
      } else {
        int i = adapter.indexOfViewById(R.id.btn_chatBackground);
        if (i != -1) {
          adapter.removeRange(i - 1, 2);
        }
      }
    }
  }*/

  @Override
  public void onNewValue (SliderWrapView wrapView, float value, float valueMax, int valueIndex, boolean isFinished) {
    if (Settings.instance().setNightModeMaxLux(value * valueMax, isFinished)) {
      int newPercentage = (int) (value * 100);
      if (currentNightPercentage != newPercentage) {
        currentNightPercentage = newPercentage;
        int i = adapter.indexOfViewByIdReverse(R.id.btn_autoNightMode_description);
        if (i != -1) {
          adapter.getItems().get(i).setString(Lang.getString(R.string.AutoNightModeDescriptionAuto, currentNightPercentage));
          adapter.updateValuedSettingByPosition(i);
        }
      }
      context().checkNightMode();
    }
  }

  @Override
  public void onClick (View v) {
    final int viewId = v.getId();
    if (com.fahadali.xgram.XgramSettingsLinks.open(this, viewId)) { // XGram: one Settings
      return;
    }
    if (xgramClickMediaRow(viewId, v)) { // XGram: its rows on Media, links and camera
      return;
    }
    if (viewId == R.id.btn_xgramSettingsClassic) { // XGram: the main Settings page changes when it shows again
      com.fahadali.xgram.XgramSettings.instance().setClassicSettingsLayout(adapter.toggleView(v));
      return;
    }
    if (viewId == R.id.btn_earpieceMode) {
      showEarpieceOptions(false);
    } else if (viewId == R.id.btn_earpieceModeVideo) {
      showEarpieceOptions(true);
    } else if (viewId == R.id.btn_autoplayGIFs) {
      Settings.instance().setAutoplayGIFs(adapter.toggleView(v));
      xgramUpdateInlineVideoInfo(); // XGram: videos in the chat follow it
    } else if (viewId == R.id.btn_cameraSetting) {
      ListItem item = ((ListItem) v.getTag());
      Settings.instance().setNewSetting(item.getLongId(), item.getBoolValue() != adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramCameraVideo4k) {
      com.fahadali.xgram.XgramSettings.instance().setCameraVideo4k(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramCameraVideo60) {
      com.fahadali.xgram.XgramSettings.instance().setCameraVideo60(adapter.toggleView(v));
    } else if (viewId == R.id.btn_cameraRatio) {
      showOptions(Lang.boldify(Lang.getString(R.string.CameraRatio)), new int[] {
        R.id.btn_cameraRatio_16_9,
        R.id.btn_cameraRatio_4_3,
        // R.id.btn_cameraRatio_1_1,
        R.id.btn_cameraRatio_fullScreen
      }, new String[] {
        "16:9",
        "4:3",
        // "1:1",
        Lang.getString(R.string.CameraRatioFull)
      }, null, new int[] {
        R.drawable.baseline_crop_16_9_24,
        R.drawable.baseline_crop_3_2_24,
        // R.drawable.baseline_crop_square_24,
        R.drawable.baseline_crop_free_24
      }, (optionView, optionId) -> {
        int cameraRatio;
        if (optionId == R.id.btn_cameraRatio_1_1) {
          cameraRatio = Settings.CAMERA_RATIO_1_1;
        } else if (optionId == R.id.btn_cameraRatio_4_3) {
          cameraRatio = Settings.CAMERA_RATIO_4_3;
        } else if (optionId == R.id.btn_cameraRatio_fullScreen) {
          cameraRatio = Settings.CAMERA_RATIO_FULL_SCREEN;
        } else {
          cameraRatio = Settings.CAMERA_RATIO_16_9;
        }
        Settings.instance().setCameraAspectRatioMode(cameraRatio);
        adapter.updateValuedSettingById(R.id.btn_cameraRatio);
        return true;
      });
    } else if (viewId == R.id.btn_cameraVolume) {
      showOptions(Lang.boldify(Lang.getString(R.string.CameraVolume)), new int[] {
        R.id.btn_cameraVolumeShoot,
        R.id.btn_cameraVolumeZoom,
        R.id.btn_cameraVolumeNone
      }, new String[] {
        Lang.getString(R.string.CameraVolumeShoot),
        Lang.getString(R.string.CameraVolumeZoom),
        Lang.getString(R.string.CameraVolumeNone),
      }, null, new int[] {
        R.drawable.baseline_camera_enhance_24,
        R.drawable.baseline_zoom_in_24,
        R.drawable.baseline_volume_up_24
      }, (optionView, optionId) -> {
        int cameraControlType;
        if (optionId == R.id.btn_cameraVolumeShoot) {
          cameraControlType = Settings.CAMERA_VOLUME_CONTROL_SHOOT;
        } else if (optionId == R.id.btn_cameraVolumeZoom) {
          cameraControlType = Settings.CAMERA_VOLUME_CONTROL_ZOOM;
        } else {
          cameraControlType = Settings.CAMERA_VOLUME_CONTROL_NONE;
        }
        Settings.instance().setCameraVolumeControl(cameraControlType);
        adapter.updateValuedSettingById(R.id.btn_cameraVolume);
        return true;
      });
    } else if (viewId == R.id.btn_cameraType) {
      if (Config.CAMERA_X_AVAILABLE) {
        int type = Settings.instance().getCameraType();
        showSettings(R.id.btn_cameraType, new ListItem[] {
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_cameraTypeX, 0, R.string.XgramCameraTypeX, R.id.btn_cameraType, type == Settings.CAMERA_TYPE_X),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_cameraTypeLegacy, 0, R.string.CameraTypeLegacy, R.id.btn_cameraType, type == Settings.CAMERA_TYPE_LEGACY),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_cameraTypeSystem, 0, R.string.CameraTypeSystem, R.id.btn_cameraType, type == Settings.CAMERA_TYPE_SYSTEM),
        }, (id, result) -> {
          int cameraType = result.get(R.id.btn_cameraType);
          if (cameraType == R.id.btn_cameraTypeX) {
            cameraType = Settings.CAMERA_TYPE_X;
          } else if (cameraType == R.id.btn_cameraTypeLegacy) {
            cameraType = Settings.CAMERA_TYPE_LEGACY;
          } else if (cameraType == R.id.btn_cameraTypeSystem) {
            cameraType = Settings.CAMERA_TYPE_SYSTEM;
          } else {
            cameraType = Settings.CAMERA_TYPE_DEFAULT;
          }
          int prevCameraType = Settings.instance().getCameraType();
          Settings.instance().setCameraType(cameraType);
          if (cameraType != Settings.CAMERA_TYPE_SYSTEM) {
            context.checkCameraApi();
          }
          if (prevCameraType != cameraType && (prevCameraType == Settings.CAMERA_TYPE_SYSTEM || cameraType == Settings.CAMERA_TYPE_SYSTEM)) {
            int index = adapter.indexOfViewById(R.id.btn_cameraType);
            if (index != -1) {
              index += 2; // + separator + keep discarded media
              if (prevCameraType == Settings.CAMERA_TYPE_SYSTEM) {
                List<ListItem> items = getCameraSettings(cameraType);
                adapter.getItems().addAll(index + 1, items);
                adapter.notifyItemRangeInserted(index + 1, items.size());
                adapter.addItem(index + 1 + items.size() + 1, newCameraFlipInfoItem());
              } else {
                adapter.removeRange(index + 1, getCameraSettings(prevCameraType).size()); // XGram: more rows with Camera X's video choices
                adapter.removeItem(index + 2);
              }
            }
          }
          if (prevCameraType != cameraType && prevCameraType != Settings.CAMERA_TYPE_SYSTEM && cameraType != Settings.CAMERA_TYPE_SYSTEM) {
            // XGram: Camera X's video choices come and go with it
            int ratio = adapter.indexOfViewById(R.id.btn_cameraRatio);
            if (ratio != -1) {
              List<ListItem> items = xgramCameraVideoSettings();
              int at = ratio + 2; // + separator
              if (cameraType == Settings.CAMERA_TYPE_X) {
                adapter.getItems().addAll(at, items);
                adapter.notifyItemRangeInserted(at, items.size());
              } else {
                adapter.removeRange(at, items.size());
              }
            }
          }
          adapter.updateValuedSettingById(R.id.btn_cameraType);
        });
      } else {
        Settings.instance().setCameraType(adapter.toggleView(v) ? Settings.CAMERA_TYPE_SYSTEM : Settings.CAMERA_TYPE_LEGACY);
      }
    } else if (viewId == R.id.btn_hqRounds) {
      Settings.instance().setNeedHqRoundVideos(adapter.toggleView(v));
      adapter.updateValuedSettingById(R.id.btn_xgramRoundWide); // XGram: what it says depends on the quality
    } else if (viewId == R.id.btn_rearRounds) {
      Settings.instance().setStartRoundWithRear(adapter.toggleView(v));
    } else if (viewId == R.id.btn_autoNightModeScheduled_location) {
      if (locationHelper == null) {
        locationHelper = LocationHelper.requestLocation(context, 10000, true, true, (errorCode, location) -> {
          if (locationHelper == null) {
            return;
          }
          locationHelper = null;
          adapter.updateValuedSettingById(R.id.btn_autoNightModeScheduled_location);
          if (Settings.instance().getNightMode() != Settings.NIGHT_MODE_SCHEDULED) {
            return;
          }
          if (errorCode != LocationHelper.ERROR_CODE_NONE) {
            UI.showToast(R.string.DetectLocationError, Toast.LENGTH_SHORT);
          } else {
            Calendar sunrise = SunriseSunsetCalculator.getSunrise(location.getLatitude(), location.getLongitude(), TimeZone.getDefault(), DateUtils.getNowCalendar(), 0);
            Calendar sunset = SunriseSunsetCalculator.getSunset(location.getLatitude(), location.getLongitude(), TimeZone.getDefault(), DateUtils.getNowCalendar(), 0);

            if (sunrise == null || sunset == null) {
              context.tooltipManager()
                .builder(v)
                .icon(R.drawable.baseline_info_24)
                .show(tdlib, R.string.AutoNightModeScheduledByLocationPolarNight);
              return;
            }

            int startHour = sunset.get(Calendar.HOUR_OF_DAY);
            int startMinute = sunset.get(Calendar.MINUTE);

            int endHour = sunrise.get(Calendar.HOUR_OF_DAY);
            int endMinute = sunrise.get(Calendar.MINUTE);

            UI.showToast(R.string.Done, Toast.LENGTH_SHORT);

            if (Settings.instance().setNightModeSchedule(BitwiseUtils.mergeLong(BitwiseUtils.mergeTimeToInt(startHour, startMinute, 0), BitwiseUtils.mergeTimeToInt(endHour, endMinute, 0)))) {
              adapter.updateValuedSettingById(R.id.btn_autoNightModeScheduled_timeOff);
              adapter.updateValuedSettingById(R.id.btn_autoNightModeScheduled_timeOn);
            }
          }
        });
        adapter.updateValuedSettingById(R.id.btn_autoNightModeScheduled_location);
      }
    } else if (viewId == R.id.btn_autoNightModeNone || viewId == R.id.btn_autoNightModeAuto || viewId == R.id.btn_autoNightModeScheduled || viewId == R.id.btn_autoNightModeSystem) {
      if (adapter.processToggle(v)) {
        int value = adapter.getCheckIntResults().get(R.id.btn_autoNightMode);
        int newMode;
        if (value == R.id.btn_autoNightModeNone) {
          newMode = Settings.NIGHT_MODE_NONE;
        } else if (value == R.id.btn_autoNightModeAuto) {
          newMode = Settings.NIGHT_MODE_AUTO;
        } else if (value == R.id.btn_autoNightModeScheduled) {
          newMode = Settings.NIGHT_MODE_SCHEDULED;
        } else if (value == R.id.btn_autoNightModeSystem) {
          newMode = Settings.NIGHT_MODE_SYSTEM;
        } else {
          return;
        }
        setCurrentNightMode(newMode, true);
        Settings.instance().setAutoNightMode(newMode);
      }
    } else if (viewId == R.id.btn_autoNightModeScheduled_timeOn || viewId == R.id.btn_autoNightModeScheduled_timeOff) {
      final int id = v.getId();
      final boolean isOn = id == R.id.btn_autoNightModeScheduled_timeOn;
      final int time = isOn ? Settings.instance().getNightModeScheduleOn() : Settings.instance().getNightModeScheduleOff();

      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && com.fahadali.xgram.compose.XgramR5ChatPickers.showTimePicker(context(),
        Lang.getString(isOn ? R.string.XgramR5ChatNightFrom : R.string.XgramR5ChatNightTo),
        BitwiseUtils.splitIntToHour(time), BitwiseUtils.splitIntToMinute(time), !UI.needAmPm(), (hourOfDay, minute) -> {
          // XGram M3E: the Compose material3 time picker (dial, or the time input fields)
          final int newTime = BitwiseUtils.mergeTimeToInt(hourOfDay, minute, 0);
          if (time != newTime) {
            Settings.instance().setNightModeSchedule(newTime, isOn);
            adapter.updateValuedSettingById(id);
          }
        })) {
        return;
      }

      TimePickerDialog timePickerDialog = new TimePickerDialog(context(), Theme.dialogTheme(), (view, hourOfDay, minute) -> {
        final int newTime = BitwiseUtils.mergeTimeToInt(hourOfDay, minute, 0);
        if (time != newTime) {
          Settings.instance().setNightModeSchedule(newTime, isOn);
          adapter.updateValuedSettingById(id);
        }
      }, BitwiseUtils.splitIntToHour(time), BitwiseUtils.splitIntToMinute(time), !UI.needAmPm());
      ViewSupport.showTimePicker(timePickerDialog);
    } else if (viewId == R.id.btn_forceExoPlayerExtensions) {
      Settings.instance().setNewSetting(Settings.SETTING_FLAG_FORCE_EXO_PLAYER_EXTENSIONS, adapter.toggleView(v));
    } else if (viewId == R.id.btn_audioCompression) {
      Settings.instance().setNewSetting(Settings.SETTING_FLAG_NO_AUDIO_COMPRESSION, !adapter.toggleView(v));
    } else if (viewId == R.id.btn_sizeUnit) {
      boolean isMetric = Settings.instance().getNewSetting(Settings.SETTING_FLAG_USE_METRIC_FILE_SIZE_UNITS);
      showSettings(new SettingsWrapBuilder(R.id.btn_sizeUnit).setRawItems(new ListItem[] {
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_sizeUnitMetric, 0, R.string.SizeUnitMetric, R.id.btn_sizeUnit, isMetric),
        new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_sizeUnitBinary, 0, R.string.SizeUnitBinary, R.id.btn_sizeUnit, !isMetric),
      }).setIntDelegate((id, result) -> {
        boolean nowMetric = result.get(R.id.btn_sizeUnit) == R.id.btn_sizeUnitMetric;
        Settings.instance().setNewSetting(Settings.SETTING_FLAG_USE_METRIC_FILE_SIZE_UNITS, nowMetric);
        adapter.updateValuedSettingById(R.id.btn_sizeUnit);
      }).setAllowResize(false)); //.setHeaderItem(new SettingItem(SettingItem.TYPE_INFO, 0, 0, UI.getString(R.string.MarkdownHint), false))
    } else if (viewId == R.id.btn_secret_batmanTransitions) {
      Settings.instance().setNewSetting(Settings.SETTING_FLAG_BATMAN_POLL_TRANSITIONS, adapter.toggleView(v));
    } else if (viewId == R.id.btn_instantViewMode) {
      showInstantViewOptions();
    } else if (viewId == R.id.btn_systemEmoji) {
      Settings.instance().setUseSystemEmoji(adapter.toggleView(v));
    } else if (viewId == R.id.btn_customVibrations) {
      Settings.instance().setUseCustomVibrations(adapter.toggleView(v));
    } else if (viewId == R.id.btn_useInAppBrowser) {
      Settings.instance().setUseInAppBrowser(adapter.toggleView(v));
    } else if (viewId == R.id.btn_switchRtl) {
      Settings.instance().setNeedRtl(Lang.packId(), adapter.toggleView(v));
    } else if (viewId == R.id.btn_sendByEnter) {
      Settings.instance().setNeedSendByEnter(adapter.toggleView(v));
    } else if (viewId == R.id.btn_toggleNewSetting || viewId == R.id.btn_wrapCodeBlocks) {
      handleSettingClick(v, adapter);
    } else if (viewId == R.id.btn_subscribeToBeta) {
      tdlib.ui().subscribeToBeta(this);
    } else if (viewId == R.id.btn_checkUpdates) {
      switch (context().appUpdater().state()) {
        case AppUpdater.State.NONE: {
          context().appUpdater().checkForUpdates();
          break;
        }
        case AppUpdater.State.CHECKING:
        case AppUpdater.State.DOWNLOADING: {
          // Do nothing.
          break;
        }
        case AppUpdater.State.AVAILABLE: {
          context().appUpdater().downloadUpdate();
          break;
        }
        case AppUpdater.State.READY_TO_INSTALL: {
          context().appUpdater().installUpdate();
          break;
        }
      }
    } else if (viewId == R.id.btn_updateAutomatically) {
      showUpdateOptions();
    } else if (viewId == R.id.btn_xgramVoiceVideo) {
      navigateTo(com.fahadali.xgram.search.TgxSearchOpen.voiceOptions(context, tdlib));
    } else if (viewId == R.id.btn_previewChat) {
      MessagesController controller = new MessagesController(context, tdlib);
      controller.setArguments(new MessagesController.Arguments(MessagesController.PREVIEW_MODE_NONE, null, null));
      navigateTo(controller);
    } else if (viewId == R.id.btn_theme) {
      ListItem item = (ListItem) v.getTag();
      int themeId = item.getIntValue();
      if (ThemeManager.instance().isCurrentTheme(themeId)) {
        ThemeInfo theme = (ThemeInfo) item.getData();
        if (!theme.isInstalled() && theme.isCustom())
          editTheme(theme, false);
        else if (theme.isCustom())
          showThemeOptions(item);
      } else {
        final ThemeDelegate target = getTheme(item);
        Runnable apply = () -> ThemeManager.instance().changeGlobalTheme(tdlib, target, false, null);
        if (ThemeManager.isCustomTheme(themeId) && !com.fahadali.xgram.appearance.XgramThemePack.isPackTheme(themeId)) {
          // XGram: a Telegram X custom theme with Expressive design on: offer to turn Expressive design off first
          com.fahadali.xgram.appearance.XgramThemeGate.confirm(this, apply);
        } else {
          apply.run();
        }
      }
    } else if (viewId == R.id.btn_themeCreate) {
      createNewTheme(currentTheme);
    }
  }

  // XGram: Media, links and camera: XGram's own rows (playback, music, links; they were on XGram's Chats and messages page)

  /** Shows the value of one of XGram's rows; false when {@code itemId} isn't one. */
  private boolean xgramBindMediaRow (int itemId, SettingView v, boolean isUpdate) {
    final com.fahadali.xgram.XgramSettings settings = com.fahadali.xgram.XgramSettings.instance();
    if (itemId == R.id.btn_xgramInlineVideo) {
      v.setData(R.string.XgramInlineVideoSub);
      v.getToggler().setRadioEnabled(settings.inlineVideo(), isUpdate);
    } else if (itemId == R.id.btn_xgramInlineVideoStart) {
      v.setData(settings.inlineVideoStart() == com.fahadali.xgram.XgramSettings.INLINE_VIDEO_START_TAP ? R.string.XgramInlineVideoStartTap : R.string.XgramInlineVideoStartAuto);
      v.setEnabledAnimated(com.fahadali.xgram.XgramSettingDeps.inlineVideoStartEnabled(), isUpdate); // only read for videos played in the message
    } else if (itemId == R.id.btn_xgramVideoAutoHide) {
      v.setData(R.string.XgramVideoAutoHideSub);
      v.getToggler().setRadioEnabled(settings.videoAutoHide(), isUpdate);
    } else if (itemId == R.id.btn_xgramSpoilerNoBlur) {
      v.setData(R.string.XgramSpoilerNoBlurSub);
      v.getToggler().setRadioEnabled(settings.spoilerNoBlur(), isUpdate);
    } else if (itemId == R.id.btn_xgramKeepScreenOn) {
      v.setData(xgramKeepScreenOnName(settings.keepScreenOn()));
    } else if (itemId == R.id.btn_xgramPictureText) {
      v.setData(R.string.XgramPictureTextSub);
      v.getToggler().setRadioEnabled(settings.pictureText(), isUpdate);
    } else if (itemId == R.id.btn_xgramRoundWide) {
      v.setData(com.fahadali.xgram.camera.XgramRoundWide.needsHq(context) ? R.string.XgramRoundWideNeedsHq : R.string.XgramRoundWideSub);
      v.getToggler().setRadioEnabled(settings.roundWide(), isUpdate);
    } else if (itemId == R.id.btn_xgramPdf) {
      v.setData(R.string.XgramPdfSub);
      v.getToggler().setRadioEnabled(settings.pdfFiles(), isUpdate);
    } else if (itemId == R.id.btn_xgramReadAloudSetting) {
      v.setData(R.string.XgramReadAloudSettingSub);
      v.getToggler().setRadioEnabled(settings.readAloud(), isUpdate);
    } else if (itemId == R.id.btn_xgramSkipSilence) {
      v.setData(R.string.XgramSkipSilenceSub);
      v.getToggler().setRadioEnabled(settings.skipSilence(), isUpdate);
    } else if (itemId == R.id.btn_xgramVoiceHq) {
      v.setData(R.string.XgramVoiceHqSub);
      v.getToggler().setRadioEnabled(settings.voiceHq(), isUpdate);
    } else if (itemId == R.id.btn_xgramVoiceNoiseFilter) {
      v.setData(R.string.XgramVoiceNoiseFilterSub);
      v.getToggler().setRadioEnabled(settings.voiceNoiseFilter(), isUpdate);
    } else if (itemId == R.id.btn_xgramPlayerLyrics) {
      v.setData(R.string.XgramPlayerLyricsSub);
      v.getToggler().setRadioEnabled(settings.playerLyrics(), isUpdate);
    } else if (itemId == R.id.btn_xgramVideoQualityWifi) {
      v.setData(com.fahadali.xgram.media.XgramVideoQuality.name(settings.videoQualityWifi()));
    } else if (itemId == R.id.btn_xgramVideoQualityMobile) {
      v.setData(com.fahadali.xgram.media.XgramVideoQuality.name(settings.videoQualityMobile()));
    } else if (itemId == R.id.btn_xgramMusicLinks) {
      v.setData(com.fahadali.xgram.chats.XgramMusicLinks.currentName());
    } else if (itemId == R.id.btn_xgramCleanLinks) {
      v.setData(R.string.XgramCleanLinksSub);
      v.getToggler().setRadioEnabled(settings.cleanLinks(), isUpdate);
    } else if (itemId == R.id.btn_xgramTextFinds) {
      v.setData(R.string.XgramFindsSub);
      v.getToggler().setRadioEnabled(settings.textFinds(), isUpdate);
    } else if (itemId == R.id.btn_xgramFixLinkPreviews) {
      v.setData(R.string.XgramFixLinkPreviewsSub);
      v.getToggler().setRadioEnabled(settings.fixLinkPreviews(), isUpdate);
    } else {
      return false;
    }
    return true;
  }

  /** A tap on one of XGram's rows; false when {@code viewId} isn't one. */
  private boolean xgramClickMediaRow (int viewId, View v) {
    final com.fahadali.xgram.XgramSettings settings = com.fahadali.xgram.XgramSettings.instance();
    if (viewId == R.id.btn_xgramInlineVideo) {
      settings.setInlineVideo(adapter.toggleView(v));
      // Open chats are rebuilt too: whether a video message gets the player is decided when the message is made.
      com.fahadali.xgram.chats.XgramInlineVideo.postSettingChanged();
      adapter.updateValuedSettingById(R.id.btn_xgramInlineVideoStart);
      xgramUpdateInlineVideoInfo();
    } else if (viewId == R.id.btn_xgramInlineVideoStart) {
      if (com.fahadali.xgram.XgramSettingDeps.inlineVideoStartEnabled()) {
        final int[] modes = {com.fahadali.xgram.XgramSettings.INLINE_VIDEO_START_AUTO, com.fahadali.xgram.XgramSettings.INLINE_VIDEO_START_TAP};
        final String[] titles = {Lang.getString(R.string.XgramInlineVideoStartAuto), Lang.getString(R.string.XgramInlineVideoStartTap)};
        showOptions(null, new int[] {1, 2}, titles, null, null, (itemView, optionId) -> {
          if (optionId >= 1 && optionId <= modes.length) {
            settings.setInlineVideoStart(modes[optionId - 1]);
            adapter.updateValuedSettingById(R.id.btn_xgramInlineVideoStart);
            xgramUpdateInlineVideoInfo();
          }
          return true;
        });
      }
    } else if (viewId == R.id.btn_xgramVideoAutoHide) {
      settings.setVideoAutoHide(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramSpoilerNoBlur) {
      settings.setSpoilerNoBlur(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramKeepScreenOn) {
      xgramShowKeepScreenOnOptions();
    } else if (viewId == R.id.btn_xgramRoundWide) {
      settings.setRoundWide(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramPdf) {
      settings.setPdfFiles(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramPictureText) {
      settings.setPictureText(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramReadAloudSetting) {
      settings.setReadAloud(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramSkipSilence) {
      settings.setSkipSilence(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramVoiceHq) {
      settings.setVoiceHq(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramVoiceNoiseFilter) {
      settings.setVoiceNoiseFilter(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramPlayerLyrics) {
      settings.setPlayerLyrics(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramVideoQualityWifi || viewId == R.id.btn_xgramVideoQualityMobile) {
      final boolean isWifi = viewId == R.id.btn_xgramVideoQualityWifi;
      final com.fahadali.xgram.XgramSettings quality = com.fahadali.xgram.XgramSettings.instance();
      final String[] names = new String[com.fahadali.xgram.media.XgramVideoQuality.COUNT];
      for (int i = 0; i < names.length; i++) {
        names[i] = com.fahadali.xgram.media.XgramVideoQuality.name(i);
      }
      com.fahadali.xgram.appearance.XgramChoice.show(this, Lang.getString(isWifi ? R.string.XgramQualityWifi : R.string.XgramQualityMobile), names, isWifi ? quality.videoQualityWifi() : quality.videoQualityMobile(), (itemView, optionId) -> {
        if (isWifi) {
          quality.setVideoQualityWifi(optionId - 1);
        } else {
          quality.setVideoQualityMobile(optionId - 1);
        }
        adapter.updateValuedSettingById(viewId);
        return true;
      });
    } else if (viewId == R.id.btn_xgramMusicLinks) {
      com.fahadali.xgram.chats.XgramMusicLinks.pick(this, choice -> adapter.updateValuedSettingById(R.id.btn_xgramMusicLinks));
    } else if (viewId == R.id.btn_xgramTextFinds) {
      settings.setTextFinds(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramCleanLinks) {
      settings.setCleanLinks(adapter.toggleView(v));
    } else if (viewId == R.id.btn_xgramFixLinkPreviews) {
      settings.setFixLinkPreviews(adapter.toggleView(v));
    } else {
      return false;
    }
    return true;
  }

  /** The note under Start playing: what it does, or that Autoplay GIFs keeps videos from starting by themselves. */
  private void xgramUpdateInlineVideoInfo () {
    int index = adapter.indexOfViewById(R.id.btn_xgramInlineVideoInfo);
    if (index != -1 && adapter.getItems().get(index).setStringIfChanged(com.fahadali.xgram.XgramSettingDeps.inlineVideoInfo())) {
      adapter.updateItem(index);
    }
  }

  private static int xgramKeepScreenOnName (int mode) {
    switch (mode) {
      case com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_CHATS: return R.string.XgramKeepScreenOnChats;
      case com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_ALWAYS: return R.string.XgramKeepScreenOnAlways;
      case com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_OFF:
      default: return R.string.XgramKeepScreenOnOff;
    }
  }

  /** Keep screen on: while a chat is open, or while XGram is (media watched in the chat without opening it). */
  private void xgramShowKeepScreenOnOptions () {
    final int[] modes = {
      com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_OFF, com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_CHATS,
      com.fahadali.xgram.XgramSettings.KEEP_SCREEN_ON_ALWAYS
    };
    final int current = com.fahadali.xgram.XgramSettings.instance().keepScreenOn();
    ListItem[] options = new ListItem[modes.length];
    for (int i = 0; i < modes.length; i++) {
      // Option ids: the index + 1; the group is the row's id
      options[i] = new ListItem(ListItem.TYPE_RADIO_OPTION, i + 1, 0, xgramKeepScreenOnName(modes[i]), R.id.btn_xgramKeepScreenOn, modes[i] == current);
    }
    showSettings(new SettingsWrapBuilder(R.id.btn_xgramKeepScreenOn)
      .addHeaderItem(Lang.getString(R.string.XgramKeepScreenOnInfo))
      .setRawItems(options)
      .setIntDelegate((id, result) -> {
        int picked = result.get(R.id.btn_xgramKeepScreenOn);
        if (picked >= 1 && picked <= modes.length) {
          com.fahadali.xgram.XgramSettings.instance().setKeepScreenOn(modes[picked - 1]); // applies at once
          adapter.updateValuedSettingById(R.id.btn_xgramKeepScreenOn);
        }
      }));
  }

  private String newThemeName (String name, boolean copy) {
    int attempt = 2;
    if (copy) {
      name = Lang.getString(R.string.FileNameCopy, name);
      attempt = 1;
    }
    do {
      String nameAttempt = attempt == 1 ? name : Lang.getString(R.string.FileNameDuplicate, name, attempt);
      boolean found = false;
      for (ThemeInfo theme : installedThemes) {
        if (theme.getName().equals(nameAttempt)) {
          found = true;
          attempt++;
          break;
        }
      }
      if (found)
        continue;
      for (ThemeInfo theme : myThemes) {
        if (theme.getName().equals(nameAttempt)) {
          found = true;
          attempt++;
          break;
        }
      }
      if (!found) {
        return nameAttempt;
      }
    } while (true);
  }

  private void showUpdateOptions () {
    int autoUpdateMode = Settings.instance().getAutoUpdateMode();
    showSettings(new SettingsWrapBuilder(R.id.btn_updateAutomatically).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_updateAutomaticallyPrompt, 0, R.string.AutoUpdatePrompt, R.id.btn_updateAutomatically, autoUpdateMode == Settings.AUTO_UPDATE_MODE_PROMPT),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_updateAutomaticallyAlways, 0, R.string.AutoUpdateAlways, R.id.btn_updateAutomatically, autoUpdateMode == Settings.AUTO_UPDATE_MODE_ALWAYS),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_updateAutomaticallyWiFi, 0, R.string.AutoUpdateWiFi, R.id.btn_updateAutomatically, autoUpdateMode == Settings.AUTO_UPDATE_MODE_WIFI_ONLY),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_updateAutomaticallyNever, 0, R.string.AutoUpdateNever, R.id.btn_updateAutomatically, autoUpdateMode == Settings.AUTO_UPDATE_MODE_NEVER),
    }).setAllowResize(false).setIntDelegate((id, result) -> {
      int newAutoUpdateMode = Settings.instance().getAutoUpdateMode();
      int autoUpdateResultId = result.get(R.id.btn_updateAutomatically);
      boolean shouldChangeUi = (newAutoUpdateMode == Settings.AUTO_UPDATE_MODE_NEVER && autoUpdateResultId != R.id.btn_updateAutomaticallyNever) || (newAutoUpdateMode != Settings.AUTO_UPDATE_MODE_NEVER && autoUpdateResultId == R.id.btn_updateAutomaticallyNever);
      if (autoUpdateResultId == R.id.btn_updateAutomaticallyAlways) {
        newAutoUpdateMode = Settings.AUTO_UPDATE_MODE_ALWAYS;
      } else if (autoUpdateResultId == R.id.btn_updateAutomaticallyWiFi) {
        newAutoUpdateMode = Settings.AUTO_UPDATE_MODE_WIFI_ONLY;
      } else if (autoUpdateResultId == R.id.btn_updateAutomaticallyPrompt) {
        newAutoUpdateMode = Settings.AUTO_UPDATE_MODE_PROMPT;
      } else if (autoUpdateResultId == R.id.btn_updateAutomaticallyNever) {
        newAutoUpdateMode = Settings.AUTO_UPDATE_MODE_NEVER;
      }
      Settings.instance().setAutoUpdateMode(newAutoUpdateMode);
      adapter.updateValuedSettingById(R.id.btn_updateAutomatically);

      int index = adapter.indexOfViewById(R.id.btn_updateAutomatically);
      if (shouldChangeUi && index != -1) {
        if (newAutoUpdateMode == Settings.AUTO_UPDATE_MODE_NEVER) {
          adapter.removeRange(index + 1, 4);
        } else {
          adapter.addItems(index + 1, newAutoUpdateConfigurationItems().toArray(new ListItem[0]));
        }
      }
    }));
  }

  private void showThemeOptions (ListItem item) {
    int themeId = item.getIntValue();

    boolean isCustom = ThemeManager.isCustomTheme(themeId);
    int customThemeId = ThemeManager.resolveCustomThemeId(themeId);
    boolean canEdit = isCustom && Settings.instance().hasThemeOwnership(customThemeId);
    boolean isCurrent = ThemeManager.instance().isCurrentTheme(themeId);
    int size = isCustom ? (isCurrent ? 3 : 4) : 1;
    IntList ids = new IntList(size);
    IntList icons = new IntList(size);
    StringList strings = new StringList(size);
    IntList colors = new IntList(size);
    CharSequence info = null;

    if (isCustom) {
      if (canEdit) {
        info = Lang.getStringBold(R.string.ThemeEditInfo, item.getString());

        ids.append(R.id.btn_edit);
        icons.append(R.drawable.baseline_edit_24);
        strings.append(R.string.ThemeEdit);
        colors.append(OptionColor.NORMAL);

        ids.append(R.id.btn_share);
        icons.append(R.drawable.baseline_forward_24);
        strings.append(Settings.instance().canEditAuthor(customThemeId) ? R.string.ThemeExport : R.string.Share);
        colors.append(OptionColor.NORMAL);

        if (!isCurrent) {
          ids.append(R.id.btn_new);
          icons.append(R.drawable.baseline_content_copy_24);
          strings.append(R.string.ThemeCopy);
          colors.append(OptionColor.NORMAL);
        }
      } else {
        info = Lang.getStringBold(R.string.ThemeCreateInfo, item.getString());

        ids.append(R.id.btn_new);
        icons.append(R.drawable.baseline_edit_24);
        strings.append(R.string.ThemeCreate);
        colors.append(OptionColor.NORMAL);

        ids.append(R.id.btn_share);
        icons.append(R.drawable.baseline_forward_24);
        strings.append(R.string.Share);
        colors.append(OptionColor.NORMAL);
      }

      ids.append(R.id.btn_delete);
      icons.append(R.drawable.baseline_delete_forever_24);
      strings.append(R.string.ThemeRemove);
      colors.append(OptionColor.RED);
    } else {
      info = Lang.getStringBold(R.string.ThemeCreateInfo, item.getString());
      ids.append(R.id.btn_new);
      icons.append(R.drawable.baseline_create_24);
      strings.append(R.string.ThemeCreate);
      colors.append(OptionColor.NORMAL);

      if (BuildConfig.DEBUG) {
        ids.append(R.id.btn_share);
        icons.append(R.drawable.baseline_forward_24);
        strings.append(R.string.Share);
        colors.append(OptionColor.NORMAL);
      }
    }

    showOptions(info, ids.get(), strings.get(), colors.get(), icons.get(), (itemView, id) -> {
      if (id == R.id.btn_edit) {
        editTheme((ThemeInfo) item.getData(), false);
      } else if (id == R.id.btn_share) {
        ThemeInfo theme = (ThemeInfo) item.getData();
        tdlib.ui().exportTheme(this, theme, !theme.hasParent(), false);
      } else if (id == R.id.btn_delete) {
        ThemeInfo theme = (ThemeInfo) item.getData();
        tdlib.ui().showDeleteThemeConfirm(this, theme, () -> deleteTheme(theme, true));
      } else if (id == R.id.btn_new) {
        ThemeInfo theme = (ThemeInfo) item.getData();
        createNewTheme(theme);
      }
      return true;
    });
  }

  private void createNewTheme (ThemeInfo theme) {
    if (theme == null)
      return;
    boolean isCustom = theme.isCustom();
    openInputAlert(Lang.getString(R.string.ThemeCreateTitle), Lang.getString(R.string.ThemeName), R.string.ThemeCreateConfirm, R.string.Cancel, newThemeName(theme.getName(), isCustom), (inputView, themeName) -> {
      themeName = themeName.trim();
      if (StringUtils.isEmpty(themeName))
        return false;
      int parentThemeId = isCustom ? theme.parentThemeId() : theme.getId();
      int newThemeId = ThemeManager.instance().newCustomTheme(themeName, parentThemeId, isCustom ? theme.getId() : 0);
      if (newThemeId == ThemeId.NONE)
        return false;
      ThemeInfo newTheme = new ThemeInfo(newThemeId, themeName, theme.getWallpaper(), parentThemeId, isCustom ? theme.getFlags() | Settings.THEME_FLAG_COPY : 0);
      if (theme.isCustom()) {
        newTheme.copyTheme((ThemeCustom) theme.getTheme());
      }
      tdlib.ui().postDelayed(() -> {
        if (!isDestroyed()) {
          editTheme(newTheme, true);
        }
      }, 150);
      return true;
    }, true);
  }

  @Override
  public boolean onLongClick (View v) {
    if (v.getId() == R.id.btn_theme) {
      ListItem item = (ListItem) v.getTag();
      showThemeOptions(item);
      return true;
    }
    return false;
  }

  private ThemeDelegate getTheme (ListItem item) {
    ThemeInfo theme = (ThemeInfo) item.getData();
    return theme.getTheme();
  }

  @Override
  public void onFocus () {
    super.onFocus();
    context().checkNightMode();
  }

  private void editTheme (ThemeInfo theme, boolean add) {
    if (isDestroyed())
      return;
    if (!ThemeManager.instance().isCurrentTheme(theme.getId())) {
      ThemeManager.instance().changeGlobalTheme(tdlib, theme.getTheme(), true, () -> editTheme(theme, add));
      return;
    }
    ThemeController c = new ThemeController(context, tdlib);
    c.setArguments(new ThemeController.Args(theme, add ? () -> addTheme(theme) : null, this));
    navigateTo(c);
  }

  public void updateTheme (ThemeInfo theme) {
    if (!isDestroyed() && adapter != null) {
      int i = adapter.indexOfViewByData(theme);
      if (i != -1) {
        adapter.getItems().get(i).setString(theme.getName());
        adapter.updateValuedSettingByPosition(i);
      }
    }
  }

  private ThemeInfo currentTheme;
  private ListItem createThemeItem;

  private ThemeInfo findThemeInfo (ThemeDelegate delegate) {
    int id = delegate.getId();
    if (ThemeManager.isCustomTheme(id)) {
      if (installedThemes != null) {
        for (ThemeInfo theme : installedThemes) {
          if (id == theme.getId())
            return theme;
        }
      }
      if (myThemes != null) {
        for (ThemeInfo theme : myThemes) {
          if (id == theme.getId())
            return theme;
        }
      }
    } else {
      if (builtinThemes != null) {
        for (ThemeInfo theme : builtinThemes) {
          if (id == theme.getId())
            return theme;
        }
      }
    }
    return null;
  }

  private void addThemeGroup (List<ListItem> items, List<ThemeInfo> themes, boolean areCustom) {
    if (themes.isEmpty() && !areCustom)
      return;
    boolean first = true;
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP, 0));
    boolean addedAccent = false;
    for (ThemeInfo theme : themes) {
      boolean isAccent = theme.isAccent();
      if (isAccent && addedAccent)
        continue;
      if (ThemeManager.instance().isCurrentTheme(theme.getId()))
        currentTheme = theme;
      if (first) {
        first = false;
      } else {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      if (isAccent) {
        // TODO special accent switcher
        items.add(newItem(theme));
        // addedAccent = true;
      } else {
        items.add(newItem(theme));
      }
    }
    if (areCustom) {
      if (!first)
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_themeCreate, 0, R.string.ThemeCreate));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    if (areCustom) {
      items.add(createThemeItem = new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_themeCreateInfo));
      if (currentTheme != null) {
        createThemeItem.setString(Lang.getStringBold(R.string.ThemeCreateInfo, currentTheme.getName()));
      }
    }

  }

  private int findThemeCell (@ThemeId int themeId) {
    int i = adapter.indexOfViewById(R.id.btn_theme);
    if (i != -1) {
      int maxCount = adapter.getItemCount();
      for (; i < maxCount; i++) {
        ListItem item = adapter.getItems().get(i);
        if (item.getId() == R.id.btn_theme && item.getIntValue() == themeId) {
          return i;
        }
      }
    }
    return -1;
  }

  private void addTheme (ThemeInfo theme) {
    if (theme == null)
      throw new IllegalArgumentException();
    int index = adapter.indexOfViewById(R.id.btn_themeCreate);
    if (index == -1)
      throw new IllegalArgumentException();
    index -= myThemes.size() * 2;
    if (theme.isInstalled()) {
      installedThemes.add(0, theme);
      index--; // top shadow of my themes
      if (installedThemes.isEmpty()) {
        adapter.getItems().add(index, new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        adapter.getItems().add(index, newItem(theme));
        adapter.getItems().add(index, new ListItem(ListItem.TYPE_SHADOW_TOP));
        adapter.notifyItemRangeInserted(index, 3);
      } else {
        index -= installedThemes.size() * 2;
        adapter.getItems().add(index, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        adapter.getItems().add(index, newItem(theme));
        adapter.notifyItemRangeInserted(index, 2);
      }
    } else {
      myThemes.add(0, theme);
      adapter.getItems().add(index, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      adapter.getItems().add(index, newItem(theme));
      adapter.notifyItemRangeInserted(index, 2);
    }
  }

  public void deleteTheme (ThemeInfo theme, boolean animated) {
    if (!isDestroyed()) {
      RecyclerView.ItemAnimator animator = animated ? null : getRecyclerView().getItemAnimator();
      if (!animated && animator != null) {
        getRecyclerView().setItemAnimator(null);
      }
      if (theme.isInstalled()) {
        int dataIndex = installedThemes.indexOf(theme);
        if (dataIndex == -1)
          return;
        int index = adapter.indexOfViewByData(theme);
        installedThemes.remove(dataIndex);
        if (installedThemes.isEmpty()) {
          adapter.removeRange(index - 1, 3);
        } else if (dataIndex == 0) {
          adapter.removeRange(index, 2);
        } else {
          adapter.removeRange(index - 1, 2);
        }
      } else {
        int dataIndex = myThemes.indexOf(theme);
        if (dataIndex == -1)
          return;
        myThemes.remove(dataIndex);
        int index = adapter.indexOfViewByData(theme);
        if (index != -1)
          adapter.removeRange(index, 2);
      }

      if (!animated && animator != null) {
        tdlib.ui().postDelayed(() -> getRecyclerView().setItemAnimator(animator), 100);
      }
    }
  }

  private void showEarpieceOptions (boolean isVideo) {
    int earpieceMode = Settings.instance().getEarpieceMode(isVideo);
    int settingId = isVideo ? R.id.btn_earpieceModeVideo : R.id.btn_earpieceMode;
    ListItem item1 = new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_earpieceMode_never, 0, R.string.EarpieceModeNever, settingId, earpieceMode == Settings.EARPIECE_MODE_NEVER);
    ListItem item2 = new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_earpieceMode_proximity, 0, R.string.EarpieceModeProximity, settingId, earpieceMode == Settings.EARPIECE_MODE_PROXIMITY);
    ListItem[] items = isVideo ? new ListItem[] {item1, item2} : new ListItem[] {
      item1, item2, new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_earpieceMode_always, 0, R.string.EarpieceModeAlways, settingId, earpieceMode == Settings.EARPIECE_MODE_ALWAYS)
    };
    showSettings(new SettingsWrapBuilder(settingId).setRawItems(items).setAllowResize(false).setIntDelegate((id, result) -> {
      int newMode = earpieceMode;
      final int resultId = result.get(settingId);
      if (resultId == R.id.btn_earpieceMode_never) {
        newMode = Settings.EARPIECE_MODE_NEVER;
      } else if (resultId == R.id.btn_earpieceMode_proximity) {
        newMode = Settings.EARPIECE_MODE_PROXIMITY;
      } else if (resultId == R.id.btn_earpieceMode_always) {
        newMode = Settings.EARPIECE_MODE_ALWAYS;
      }
      Settings.instance().setEarpieceMode(isVideo, newMode);
      adapter.updateValuedSettingById(settingId);
    }));
  }

  private void showInstantViewOptions () {
    int instantViewOption = Settings.instance().getInstantViewMode();
    showSettings(new SettingsWrapBuilder(R.id.btn_instantViewMode).setRawItems(new ListItem[] {
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_instantViewModeAll, 0, R.string.AutoInstantViewAll, R.id.btn_instantViewMode, instantViewOption == Settings.INSTANT_VIEW_MODE_ALL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_instantViewModeTelegram, 0, R.string.AutoInstantViewTelegram, R.id.btn_instantViewMode, instantViewOption == Settings.INSTANT_VIEW_MODE_INTERNAL),
      new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_instantViewModeNone, 0, R.string.AutoInstantViewNone, R.id.btn_instantViewMode, instantViewOption == Settings.INSTANT_VIEW_MODE_NONE),
    }).setAllowResize(false).addHeaderItem(Lang.getString(R.string.AutoInstantViewDesc)).setIntDelegate((id, result) -> {
      int newInstantViewMode = Settings.instance().getInstantViewMode();
      int instantViewResult = result.get(R.id.btn_instantViewMode);
      if (instantViewResult == R.id.btn_instantViewModeNone) {
        newInstantViewMode = Settings.INSTANT_VIEW_MODE_NONE;
      } else if (instantViewResult == R.id.btn_instantViewModeTelegram) {
        newInstantViewMode = Settings.INSTANT_VIEW_MODE_INTERNAL;
      } else if (instantViewResult == R.id.btn_instantViewModeAll) {
        newInstantViewMode = Settings.INSTANT_VIEW_MODE_ALL;
      }
      Settings.instance().setInstantViewMode(newInstantViewMode);
      adapter.updateValuedSettingById(R.id.btn_instantViewMode);
    }));
  }

  /*private void showMarkdownOptions () {
    int markdownOption = Settings.instance().getMarkdownMode();
    showSettings(new SettingsWrapBuilder(R.id.btn_markdown).setRawItems(new SettingItem[]{
      new SettingItem(SettingItem.TYPE_RADIO_OPTION, R.id.btn_markdownEnabled, 0, R.string.MarkdownEnabled, R.id.btn_markdown, markdownOption == Settings.MARKDOWN_MODE_ENABLED),
      new SettingItem(SettingItem.TYPE_RADIO_OPTION, R.id.btn_markdownTextOnly, 0, R.string.MarkdownTextOnly, R.id.btn_markdown, markdownOption == Settings.MARKDOWN_MODE_TEXT_ONLY),
      new SettingItem(SettingItem.TYPE_RADIO_OPTION, R.id.btn_markdownDisabled, 0, R.string.MarkdownDisabled, R.id.btn_markdown, markdownOption == Settings.MARKDOWN_MODE_DISABLED),
    }).setIntDelegate((id, result) -> {
      int markdownOption1 = Settings.instance().getMarkdownMode();
      int markdownResult = result.get(R.id.btn_markdown);
      switch (markdownResult) {
        case R.id.btn_markdownEnabled:
          markdownOption1 = Settings.MARKDOWN_MODE_ENABLED;
          break;
        case R.id.btn_markdownTextOnly:
          markdownOption1 = Settings.MARKDOWN_MODE_TEXT_ONLY;
          break;
        case R.id.btn_markdownDisabled:
          markdownOption1 = Settings.MARKDOWN_MODE_DISABLED;
          break;
      }
      Settings.instance().setMarkdownMode(markdownOption1);
      adapter.updateValuedSettingById(R.id.btn_markdown);
    }).setAllowResize(false).setHeaderItem(new SettingItem(SettingItem.TYPE_INFO, 0, 0, Lang.getString(R.string.MarkdownHint), false)));
  }*/

  /*private void showLuxCalibration () {
    String[] maxLuxValues = new String[TGSettingsManager.MAX_NIGHT_LUX.length];
    int i = 0;
    for (float maxNightLux : TGSettingsManager.MAX_NIGHT_LUX) {
      maxLuxValues[i] = Strings.toString(maxNightLux);
      i++;
    }
    String[] luxMultiplyValues = new String[TGSettingsManager.MAX_NIGHT_LUX_MULTIPLIES.length];
    i = 0;
    for (float luxMultiply : TGSettingsManager.MAX_NIGHT_LUX_MULTIPLIES) {
      luxMultiplyValues[i] = Strings.toString(luxMultiply);
      i++;
    }

    int maxLuxIndex = U.indexOf(TGSettingsManager.MAX_NIGHT_LUX, TGSettingsManager.instance().getMaxNightLuxRaw());
    int luxMultiplyIndex = U.indexOf(TGSettingsManager.MAX_NIGHT_LUX_MULTIPLIES, TGSettingsManager.instance().getMaxNightLuxMultiply());
    currentSettings = showSettings(new SettingsWrapBuilder(R.id.btn_maxNightLux)
      .setHeaderItem(new SettingItem(SettingItem.TYPE_INFO, R.id.btn_currentLux, 0, getCurrentLuxStr(), false))
      .setRawItems(new SettingItem[]{
        new SettingItem(SettingItem.TYPE_SLIDER, R.id.btn_lux, 0, R.string.MaxLux, true).setSliderInfo(maxLuxValues, maxLuxIndex),
        new SettingItem(SettingItem.TYPE_SLIDER, R.id.btn_luxMultiply, 0, R.string.Multiply, true).setSliderInfo(luxMultiplyValues, luxMultiplyIndex)
      }).setCancelStr(R.string.Reset).setCancelColorId(ColorId.textNegativeAction).setSaveStr(R.string.Done).setDismissListener(new PopupLayout.PopupDismissListener() {
        @Override
        public void onPopupDismiss (PopupLayout popup) {
          UI.getContext(getContext()).removeLuxListener(SettingsThemeController.this);
        }
      }).setOnActionButtonClick(new SettingsWrap.OnActionButtonClick() {
        @Override
        public boolean onActionButtonClick (SettingsWrap wrap, View view, boolean isCancel) {
          if (isCancel) {
            setMaxNightLux(TGSettingsManager.MAX_NIGHT_LUX_DEFAULT, TGSettingsManager.MAX_NIGHT_LUX_MULTIPLY_DEFAULT);
          }
          return false;
        }
      }));
    if (currentSettings != null) {
      currentSettings.adapter.setSliderChangeListener(new SliderWrapView.RealTimeChangeListener() {
        @Override
        public void onNewValue (SliderWrapView wrapView, int newValue) {
          SettingItem item = (SettingItem) wrapView.getTag();
          switch (item.getId()) {
            case R.id.btn_lux: {
              setMaxNightLux(TGSettingsManager.MAX_NIGHT_LUX[newValue], TGSettingsManager.instance().getMaxNightLuxMultiply());
              break;
            }
            case R.id.btn_luxMultiply: {
              setMaxNightLux(TGSettingsManager.instance().getMaxNightLuxRaw(), TGSettingsManager.MAX_NIGHT_LUX_MULTIPLIES[newValue]);
              break;
            }
          }
        }
      });
      UI.getContext(getContext()).addLuxListener(this);
    }
  }

  private void setMaxNightLux (float lux, float multiply) {
    if (TGSettingsManager.instance().setMaxNightLux(lux, multiply)) {
      UI.getContext(getContext()).checkNightMode();
      adapter.updateValuedSettingById(R.id.btn_maxNightLux);
      updateCurrentLux();
    }
  }

  private String getCurrentLuxStr () {
    float currentLux = UI.getContext(getContext()).getLastLuxValue();
    float maxLux = TGSettingsManager.instance().getMaxNightLux();
    StringBuilder b = new StringBuilder();
    b.append(Strings.toString(maxLux));
    b.append(' ');
    b.append(maxLux < currentLux ? '<' : currentLux == maxLux ? '=' : '>');
    b.append(' ');
    b.append(Strings.toString(currentLux));
    return UI.getString(R.string.AdjustNightLuxDesc, b.toString(), UI.getString(currentLux <= maxLux ? R.string.LuxDark : R.string.LuxBright).toLowerCase());
  }*/

  @Override
  public void onApplySettings (@IdRes int id, SparseIntArray result) {
    if (id == R.id.theme_chat) {
      final int chatStyleId = result.get(R.id.theme_chat, R.id.theme_chat_modern);
      final int newChatStyle;
      if (chatStyleId == R.id.theme_chat_modern) {
        newChatStyle = ThemeManager.CHAT_STYLE_MODERN;
      } else if (chatStyleId == R.id.theme_chat_classic) {
        newChatStyle = ThemeManager.CHAT_STYLE_BUBBLES;
      } else {
        return;
      }
      tdlib.settings().setChatStyle(newChatStyle);
      adapter.updateValuedSettingById(R.id.theme_chat);
    }
  }
}
