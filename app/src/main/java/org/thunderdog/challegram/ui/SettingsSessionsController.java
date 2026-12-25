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
 * File created on 17/11/2016
 */
package org.thunderdog.challegram.ui;

import android.content.Context;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.view.View;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.collection.LongSparseArray;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.component.user.RemoveHelper;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.SessionListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.PorterDuffColorId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.camera.CameraController;
import org.thunderdog.challegram.unsorted.SessionIconKt;
import org.thunderdog.challegram.util.OptionDelegate;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.AvatarView;
import org.thunderdog.challegram.widget.ProgressComponentView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.ArrayUtils;
import me.vkryl.core.DateUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.collection.IntList;
import me.vkryl.core.lambda.RunnableInt;
import tgx.td.Td;

public class SettingsSessionsController extends RecyclerViewController<Void> implements View.OnClickListener, OptionDelegate, CameraController.QrCodeListener, SessionListener {
  public SettingsSessionsController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_sessions;
  }

  private Tdlib.SessionsInfo sessions;
  private int inactiveSessionTtlDays;

  private void setSessions (Tdlib.SessionsInfo sessions) {
    this.sessions = sessions;
    this.inactiveSessionTtlDays = sessions.inactiveSessionTtlDays;
  }

  private SettingsAdapter adapter;

  /** XGram M3E: errorContainer circle of "Terminate all other sessions". */
  private final com.fahadali.xgram.appearance.XgramM3Sessions.ErrorIconModifier xgramErrorIcon = new com.fahadali.xgram.appearance.XgramM3Sessions.ErrorIconModifier(R.drawable.baseline_cancel_24, com.fahadali.xgram.appearance.XgramM3Sessions.ICON_TOP_COMPACT);

  private void buildCells () {
    if (sessions == null || sessions.currentSession == null) {
      return;
    }

    ArrayList<ListItem> items = new ArrayList<>();
    // XGram M3E: sentence case headers and rows, every row of the first group with a leading icon
    final boolean xgramM3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();

    if (tdlib.allowQrLoginCamera()) {
      ListItem qrItem = new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_qrLogin, R.drawable.xt3000_baseline_qrcode_scan_24, R.string.ScanQR);
      if (!xgramM3) {
        qrItem.setTextColorId(ColorId.textNeutral);
      }
      items.add(qrItem);
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
    }

    items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_sessionTtl, xgramM3 ? R.drawable.baseline_auto_delete_24 : 0, R.string.SessionTerminateTtl));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    // XGram M3E: the sentence-case labels only replace Telegram X's bundled English (a translation keeps its own)
    if (xgramM3) {
      items.add(new ListItem(items.isEmpty() ? ListItem.TYPE_HEADER_PADDED : ListItem.TYPE_HEADER, 0, 0, com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.ThisDevice, R.string.XgramM3eR4preSbThisDevice)));
    } else {
    items.add(new ListItem(items.isEmpty() ? ListItem.TYPE_HEADER_PADDED : ListItem.TYPE_HEADER, 0, 0, R.string.ThisDevice));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(new ListItem(ListItem.TYPE_SESSION, R.id.btn_currentSession, 0, 0));

    if (sessions.onlyCurrent) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_SESSIONS_EMPTY));
    } else {
      items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      if (xgramM3) {
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_terminateAllSessions, R.drawable.baseline_cancel_24, 0, com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.TerminateAllSessions, R.string.XgramM3eR4preSbTerminateAll), 0, false).setTextColorId(ColorId.textNegative));
      } else {
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_terminateAllSessions, R.drawable.baseline_cancel_24, R.string.TerminateAllSessions).setTextColorId(ColorId.textNegative));
      }
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

      boolean first = true;

      // Incomplete login attempts
      for (TdApi.Session session : sessions.incompleteLoginAttempts) {
        if (first) {
          if (xgramM3) {
            items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.SessionsIncompleteTitle, R.string.XgramM3eR4preSbIncomplete)));
          } else {
          items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.SessionsIncompleteTitle));
          }
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));

          first = false;
        } else {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        }
        items.add(new ListItem(ListItem.TYPE_SESSION, R.id.btn_session, 0, 0).setLongId(session.id).setData(session));
      }
      if (!first) {
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
        items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.SessionsIncompleteInfo));

        first = true;
      }

      // Other sessions
      for (TdApi.Session session : sessions.otherActiveSessions) {
        if (first) {
          final int headerRes = sessions.incompleteLoginAttempts.length > 0 ? R.string.ActiveDevices : R.string.OtherDevices;
          if (xgramM3) {
            final int sentenceRes = sessions.incompleteLoginAttempts.length > 0 ? R.string.XgramM3eR4preSbActiveDevices : R.string.XgramM3eR4preSbOtherDevices;
            items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, com.fahadali.xgram.appearance.XgramR5Lists.sentence(headerRes, sentenceRes)));
          } else {
          items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, headerRes));
          }
          items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));

          first = false;
        } else {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        }
        items.add(new ListItem(ListItem.TYPE_SESSION, R.id.btn_session, 0, 0).setLongId(session.id).setData(session));
      }
      if (!first) {
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      }
    }

    adapter.setItems(items, false);
    executeScheduledAnimation();
  }

  private void clearSessionList () {
    if (sessions == null || sessions.onlyCurrent) {
      return;
    }
    List<ListItem> items = adapter.getItems();

    int index = -1;
    final int itemCount = items.size();
    for (int i = 0; i < itemCount; i++) {
      if (items.get(i).getViewType() == ListItem.TYPE_SEPARATOR_FULL) {
        index = i;
        break;
      }
    }

    if (index != -1) {
      for (int i = itemCount - 1; i >= index; i--) {
        items.remove(i);
      }
      adapter.notifyItemRangeRemoved(index, itemCount - index);

      index = items.size();
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_SESSIONS_EMPTY));
      adapter.notifyItemRangeInserted(index, 2);
    }

    sessions = new Tdlib.SessionsInfo(new TdApi.Sessions(new TdApi.Session[] {sessions.currentSession}, sessions.inactiveSessionTtlDays));
  }

  @Override
  public void onInactiveSessionTtlChanged (Tdlib tdlib, int ttlDays) {
    runOnUiThreadOptional(() -> {
      inactiveSessionTtlDays = ttlDays;
      adapter.updateValuedSettingById(R.id.btn_sessionTtl);
    });
  }

  private static CharSequence getTitle (TdApi.Session session) {
    return session.deviceModel;
  }

  private static CharSequence getAppName (TdApi.Session session) {
    return getAppName(session, null, null, null);
  }

  private static CharSequence getAppName (TdApi.Session session, Lang.SpanCreator commonCreator, Lang.SpanCreator mainCreator, Lang.SpanCreator versionCreator) {
    return Lang.wrap(Strings.concat(" ",
      Lang.wrap(!StringUtils.isEmpty(session.applicationName) ? session.applicationName : "App #" + session.apiId, mainCreator),
      Lang.wrap(session.applicationVersion, versionCreator)
    ), commonCreator);
  }

  private static CharSequence getSubtext (TdApi.Session session, boolean isFull) {
    SpannableStringBuilder b = new SpannableStringBuilder();

    Lang.SpanCreator commonCreator = isFull ? Lang.boldCreator() : null;
    Lang.SpanCreator mainCreator = null;
    Lang.SpanCreator versionCreator = isFull ? Lang.codeCreator() : null;

    if (isFull) {
      b.append(Lang.getString(R.string.session_Device, commonCreator, getTitle(session)));
    }

    if (b.length() > 0) {
      b.append('\n');
    }
    CharSequence appNameAndVersion = getAppName(session, commonCreator, mainCreator, versionCreator);
    if (isFull) {
      b.append(Lang.getCharSequence(R.string.session_App, appNameAndVersion));
    } else {
      b.append(appNameAndVersion);
    }

    CharSequence platformAndVersion = Lang.wrap(Strings.concat(" ",
      Lang.wrap(session.platform, mainCreator),
      Lang.wrap(session.systemVersion, versionCreator)
    ), commonCreator);
    if (!StringUtils.isEmpty(platformAndVersion)) {
      if (b.length() > 0) {
        b.append('\n');
      }
      if (isFull) {
        b.append(Lang.getCharSequence(R.string.session_System, platformAndVersion));
      } else {
        b.append(platformAndVersion);
      }
    }

    if (isFull || session.isCurrent) {
      b.append('\n').append(Lang.getString(R.string.SessionLogInDate, versionCreator, Lang.getTimestamp(session.logInDate, TimeUnit.SECONDS)));
    }

    if (isFull) {
      b.append('\n').append(Lang.getString(R.string.SessionLastActiveDate, versionCreator, Lang.getTimestamp(session.lastActiveDate, TimeUnit.SECONDS)));
      if (!StringUtils.isEmpty(session.ipAddress) || !StringUtils.isEmpty(session.location)) {
        b.append('\n').append(Strings.concatIpLocation(Lang.codify(session.ipAddress), session.location));
      }
    }
    return b;
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    this.adapter = new SettingsAdapter(this) {
      @Override
      public void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (item.getViewType() == ListItem.TYPE_VALUED_SETTING_COMPACT) {
          // XGram M3E: the labels start where the page's other rows have theirs
          view.forcePadding(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 73f : 63f), 0);
        }
        @PorterDuffColorId int iconColorId = item.getTextColorId(ColorId.NONE);
        if (iconColorId == ColorId.textNegative) {
          iconColorId = ColorId.iconNegative;
        }
        view.setIconColorId(iconColorId);
        final int itemId = item.getId();
        // XGram M3E: the error row's icon sits in an errorContainer circle (SettingView rows are recycled: only this one)
        if (itemId == R.id.btn_terminateAllSessions && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
          view.addDrawModifier(xgramErrorIcon, false);
        } else {
          view.removeDrawModifier(xgramErrorIcon);
        }
        if (itemId == R.id.btn_terminateAllSessions) {
          view.setData(R.string.ClearOtherSessionsHelp);
        } else if (itemId == R.id.btn_qrLogin) {
          view.setData(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.ScanQRLogInInfo, R.string.XgramScanQrInfo) : Lang.getStringSecure(R.string.ScanQRLogInInfo));
        } else if (itemId == R.id.btn_sessionTtl) {
          view.setData(Lang.getDuration((int) TimeUnit.DAYS.toSeconds(inactiveSessionTtlDays)));
        }
      }

      @Override
      protected void setSession (ListItem item, int position, RelativeLayout parent, boolean isUpdate, TextView timeView, TextView titleView, TextView subtextView, TextView locationView, ProgressComponentView progressView, AvatarView avatarView, ImageView iconView, TextView secretStateView, TextView callsStateView) {
        final int itemId = item.getId();
        if (itemId == R.id.btn_currentSession) {
          parent.setTag(sessions.currentSession);
          timeView.setText("");
          titleView.setText(getTitle(sessions.currentSession));
          subtextView.setText(getAppName(sessions.currentSession));
          if (!StringUtils.isEmpty(sessions.currentSession.ipAddress) || !StringUtils.isEmpty(sessions.currentSession.location)) {
            locationView.setText(Strings.concatIpLocation(sessions.currentSession.ipAddress, sessions.currentSession.location));
          } else {
            locationView.setText(Lang.getString(R.string.SessionUnknown));
          }
          progressView.forceFactor(0f);
          if (com.fahadali.xgram.appearance.XgramM3Sessions.isRow(parent)) {
            // XGram M3E: secondaryContainer tile, platform icon, filter chips
            com.fahadali.xgram.appearance.XgramM3Sessions.bindRow(parent, sessions.currentSession, true, false);
            return;
          }
          iconView.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_device_android_x_24));
          secretStateView.setVisibility(sessions.currentSession.canAcceptSecretChats ? View.VISIBLE : View.GONE);
          callsStateView.setVisibility(sessions.currentSession.canAcceptCalls ? View.VISIBLE : View.GONE);
          callsStateView.setPadding(sessions.currentSession.canAcceptSecretChats ? 0 : Screen.dp(48f), 0, 0, 0);
        } else if (itemId == R.id.btn_session) {
          TdApi.Session session = (TdApi.Session) item.getData();
          parent.setTag(session);
          String date = Lang.timeOrDateShort(session.lastActiveDate, TimeUnit.SECONDS);
          if (!DateUtils.isToday(session.lastActiveDate, TimeUnit.SECONDS)) {
            date += " " + Lang.time(session.lastActiveDate, TimeUnit.SECONDS);
          }
          timeView.setText(date);
          titleView.setText(getTitle(session));
          subtextView.setText(getAppName(session));
          if (!StringUtils.isEmpty(session.ipAddress) || !StringUtils.isEmpty(session.location)) {
            locationView.setText(Strings.concatIpLocation(session.ipAddress, session.location));
          } else {
            locationView.setText(Lang.getString(R.string.SessionUnknown));
          }

          final boolean inProgress = terminatingSessions != null && terminatingSessions.get(session.id) != null;
          parent.setEnabled(!inProgress);
          if (isUpdate) {
            progressView.animateFactor(inProgress ? 1f : 0f);
          } else {
            progressView.forceFactor(inProgress ? 1f : 0f);
          }
          if (com.fahadali.xgram.appearance.XgramM3Sessions.isRow(parent)) {
            com.fahadali.xgram.appearance.XgramM3Sessions.bindRow(parent, session, false, inProgress); // XGram M3E
            return;
          }
          iconView.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(SessionIconKt.asIcon(session)));
          secretStateView.setVisibility((session.canAcceptSecretChats && !session.isPasswordPending) ? View.VISIBLE : View.GONE);
          callsStateView.setVisibility((session.canAcceptCalls && !session.isPasswordPending) ? View.VISIBLE : View.GONE);
          callsStateView.setPadding(session.canAcceptSecretChats ? 0 : Screen.dp(48f), 0, 0, 0);
        }
      }
    };
    if (sessions != null) {
      buildCells();
    }

    if (getArguments() == null) {
      RemoveHelper.attach(recyclerView, new RemoveHelper.Callback() {
        @Override
        public boolean canRemove (RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, int position) {
          if (position < 0 || position >= adapter.getItems().size()) {
            return false;
          }

          ListItem item = adapter.getItems().get(position);
          return item.getId() == R.id.btn_session && !terminatingAll && (terminatingSessions == null || terminatingSessions.get(item.getLongId()) == null);
        }

        @Override
        public void onRemove (RecyclerView.ViewHolder viewHolder) {
          killSession((TdApi.Session) viewHolder.itemView.getTag(), false);
        }
      });
    }

    if (getArguments() == null) {
      requestActiveSessions();
    }

    recyclerView.setAdapter(adapter);
    tdlib.listeners().subscribeToSessionUpdates(this);
  }

  @Override
  public void onSessionListChanged (Tdlib tdlib, boolean isWeakGuess) {
    requestActiveSessions();
  }

  @Override
  public void onSessionCreatedViaQrCode (Tdlib tdlib, TdApi.Session session) {
    runOnUiThreadOptional(() -> {
      if (indexOfSession(session.id) != -1)
        return;
      TdApi.Session[] newSessions = new TdApi.Session[sessions.allSessions.length + 1];
      System.arraycopy(sessions.allSessions, 0, newSessions, 0, sessions.allSessions.length);
      newSessions[sessions.allSessions.length] = session;
      Td.sort(newSessions);
      this.sessions = new Tdlib.SessionsInfo(new TdApi.Sessions(newSessions, sessions.inactiveSessionTtlDays));
      buildCells();
      final CharSequence authorized = Lang.getStringSecure(session.isPasswordPending ? R.string.ScanQRAuthorizedToastPasswordPending : R.string.ScanQRAuthorizedToast, Lang.boldCreator(), session.applicationName);
      if (com.fahadali.xgram.appearance.XgramSnackbar.show(authorized, Toast.LENGTH_LONG)) {
        return; // XGram M3E: an M3 snackbar instead of the toast
      }
      UI.showCustomToast(authorized, Toast.LENGTH_LONG, 0);
    });
  }

  @Override
  public void onSessionTerminated (Tdlib tdlib, TdApi.Session session) {
    runOnUiThreadOptional(() -> {
      if (terminatingSessions != null) {
        terminatingSessions.remove(session.id);
      }
      removeSessionFromList(session);
    });
  }

  @Override
  public void onAllOtherSessionsTerminated (Tdlib tdlib, TdApi.Session currentSession) {
    runOnUiThreadOptional(() -> {
      if (terminatingSessions != null) {
        terminatingSessions.clear();
      }
      terminatingAll = false;
      clearSessionList();
      if (sessions != null) {
        for (TdApi.Session session : sessions.allSessions) {
          updateSessionById(session.id);
        }
      }
    });
  }

  private void requestActiveSessions () {
    tdlib.getSessions(false, sessionsInfo -> {
      if (sessionsInfo != null) {
        runOnUiThreadOptional(() -> {
          setSessions(sessionsInfo);
          buildCells();
        });
      }
    });
  }

  private boolean terminatingAll;

  private void terminateOtherSessions () {
    if (sessions == null || sessions.onlyCurrent || terminatingAll) {
      return;
    }
    terminatingAll = true;

    if (terminatingSessions == null) {
      terminatingSessions = new LongSparseArray<>();
    }
    for (TdApi.Session session : sessions.allSessions) {
      if (!session.isCurrent) {
        terminatingSessions.put(session.id, session);
        updateSessionById(session.id);
      }
    }

    tdlib.terminateAllOtherSessions(sessions.currentSession, error -> {
      if (error != null) {
        UI.showError(error); // TODO tooltip?
      }
    });
  }

  @Override
  public boolean needAsynchronousAnimation () {
    return sessions == null;
  }

  @Override
  public long getAsynchronousAnimationTimeout (boolean fastAnimation) {
    return 400l;
  }

  private LongSparseArray<TdApi.Session> terminatingSessions;

  private void updateSessionById (long id) {
    int adapterPosition = indexOfSessionInAdapter(id);
    if (adapterPosition != -1) {
      adapter.updateSessionByPosition(adapterPosition);
    }
  }

  private void terminateSession (final TdApi.Session session) {
    if (terminatingSessions == null) {
      terminatingSessions = new LongSparseArray<>();
    } else if (terminatingSessions.get(session.id) != null) {
      return;
    }

    terminatingSessions.put(session.id, session);

    final int adapterPosition = indexOfSessionInAdapter(session.id);
    if (adapterPosition != -1) {
      adapter.updateSessionByPosition(adapterPosition);
    }

    tdlib.terminateSession(session, error -> {
      if (error != null) {
        if (terminatingSessions != null) {
          runOnUiThreadOptional(() -> {
            terminatingSessions.remove(session.id);

            int newAdapterPosition = indexOfSessionInAdapter(session.id);
            if (newAdapterPosition != -1) {
              adapter.updateSessionByPosition(newAdapterPosition);
            }
          });
        }

        UI.showError(error); // TODO tooltip?
      }
    });
  }

  private int indexOfSessionInAdapter (long sessionId) {
    int index = indexOfSession(sessionId);
    return index != -1 ? adapter.indexOfViewByData(sessions.allSessions[index]) : -1;
  }

  private int indexOfSession (long sessionId) {
    int i = 0;
    for (TdApi.Session check : sessions.allSessions) {
      if (check.id == sessionId) {
        return i;
      }
      i++;
    }
    return -1;
  }

  private void removeSessionFromList (TdApi.Session session) {
    if (sessions == null || sessions.onlyCurrent)
      return;
    if (sessions.allSessions.length == 1) {
      clearSessionList();
      return;
    }

    int index = indexOfSession(session.id);
    if (index == -1) {
      return;
    }

    TdApi.Session[] newSessions = ArrayUtils.removeElement(sessions.allSessions, index, new TdApi.Session[sessions.allSessions.length - 1]);
    this.sessions = new Tdlib.SessionsInfo(new TdApi.Sessions(newSessions, sessions.inactiveSessionTtlDays));

    final int itemIndex = adapter.indexOfViewByData(session);
    if (itemIndex == -1)
      return;

    boolean first = adapter.getItems().get(itemIndex - 1).getViewType() == ListItem.TYPE_SHADOW_TOP;
    boolean last = adapter.getItems().get(itemIndex + 1).getViewType() == ListItem.TYPE_SHADOW_BOTTOM;
    if (first && last) { // section removed
      int count = 4;
      if (itemIndex + 2 < adapter.getItems().size() && adapter.getItems().get(itemIndex + 2).getViewType() == ListItem.TYPE_DESCRIPTION)
        count++;
      adapter.removeRange(itemIndex - 1 /*shadow*/ - 1 /*title*/, count);
    } else if (first) {
      adapter.removeRange(itemIndex, 2);
    } else {
      adapter.removeRange(itemIndex - 1, 2);
    }
  }

  private TdApi.Session sessionToTerminate;

  private void killSession (final TdApi.Session session, boolean alert) {
    showOptions(Strings.concat("\n\n", Lang.boldify(Lang.getString(session.isPasswordPending ? R.string.TerminateIncompleteSessionQuestion : R.string.TerminateSessionQuestion)), getSubtext(session, true)), new int[]{R.id.btn_terminateSession, R.id.btn_cancel, R.id.btn_copyText}, new String[]{Lang.getString(session.isPasswordPending ? R.string.TerminateIncompleteSession : R.string.TerminateSession), Lang.getString(R.string.Cancel), Lang.getString(R.string.Copy)}, new int[]{OptionColor.RED, OptionColor.NORMAL, OptionColor.NORMAL}, new int[]{R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24, R.drawable.baseline_content_copy_24}, (itemView, id) -> {
      if (id == R.id.btn_terminateSession) {
        terminateSession(session);
      } else if (id == R.id.btn_copyText) {
        UI.copyText(getSubtext(session, true), R.string.CopiedText);
      }
      return true;
    });
    /*if (alert) {

    } else {
      sessionToTerminate = session;
      showOptions(null, new int[] {R.id.btn_terminateSession, R.id.btn_cancel}, new String[] {Lang.getString(R.string.TerminateSession), Lang.getString(R.string.Cancel)}, new int[] {OPTION_COLOR_RED, OPTION_COLOR_NORMAL}, new int[] {R.drawable.baseline_remove_circle_24, R.drawable.baseline_cancel_24});
    }*/
  }

  @Override
  public boolean onOptionItemPressed (View optionItemView, int id) {
    if (id == R.id.btn_terminateSession && sessionToTerminate != null) {
      terminateSession(sessionToTerminate);
      sessionToTerminate = null;
    }
    return true;
  }

  // XGram M3E: "Terminate old sessions if inactive for" as an M3 sheet of radio rows; the current value is checked (a
  // value none of the presets is checks Custom, which shows it). Custom stays the input dialog.

  private void xgramShowSessionTtl () {
    final int[] ids = {R.id.btn_terminateIn1w, R.id.btn_terminateIn1m, R.id.btn_terminateIn3m, R.id.btn_terminateIn6m, R.id.btn_terminateInCustom};
    final int[] days = {7, 31, 31 * 3, 31 * 6, 0};
    int checkedId = R.id.btn_terminateInCustom;
    for (int i = 0; i < days.length; i++) {
      if (days[i] != 0 && days[i] == inactiveSessionTtlDays) {
        checkedId = ids[i];
        break;
      }
    }
    final String customLabel = checkedId == R.id.btn_terminateInCustom && inactiveSessionTtlDays > 0 ?
      Lang.getString(R.string.XgramR5ListsCustomDays, Lang.getDuration((int) TimeUnit.DAYS.toSeconds(inactiveSessionTtlDays))) :
      Lang.getString(R.string.SessionTerminatesCustom);
    final CharSequence[] labels = {
      Lang.plural(R.string.SessionTerminatesInWeeks, 1),
      Lang.plural(R.string.SessionTerminatesInMonths, 1),
      Lang.plural(R.string.SessionTerminatesInMonths, 3),
      Lang.plural(R.string.SessionTerminatesInMonths, 6),
      customLabel
    };
    ListItem[] items = new ListItem[ids.length];
    for (int i = 0; i < ids.length; i++) {
      items[i] = new ListItem(ListItem.TYPE_RADIO_OPTION, ids[i], 0, labels[i], R.id.btn_sessionTtl, ids[i] == checkedId);
    }
    // One tap applies the choice and closes the sheet (as Telegram X's options did): no Cancel / Save footer
    showSettings(new org.thunderdog.challegram.navigation.SettingsWrapBuilder(R.id.btn_sessionTtl)
      .setDisableFooter(true)
      .addHeaderItem(Lang.getString(R.string.SessionTerminateTtl))
      .setRawItems(items)
      .setOnSettingItemClick((view, settingsId, item, doneButton, adapter, window) -> {
        if (window != null) {
          window.hideWindow(true);
        }
        final int selectedId = item.getId();
        if (selectedId == R.id.btn_terminateInCustom) {
          openInputAlert(com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.SessionTerminatesCustomAlertTitle, R.string.XgramR5ListsNumberOfDays), Lang.getString(R.string.SessionTerminatesCustomAlertHint), R.string.Done, R.string.Cancel, String.valueOf(inactiveSessionTtlDays), (inputView, value) -> {
            int data = StringUtils.parseInt(value, -1);
            if (data < 1 || data > 366)
              return false;
            tdlib.setInactiveSessionTtl(data, err -> { });
            return true;
          }, true).getEditText().setInputType(InputType.TYPE_CLASS_NUMBER);
          return;
        }
        for (int i = 0; i < ids.length; i++) {
          if (ids[i] == selectedId && days[i] != 0) {
            if (days[i] != inactiveSessionTtlDays) {
              tdlib.setInactiveSessionTtl(days[i], err -> { });
            }
            break;
          }
        }
      }));
  }

  // XGram M3E: the "Secret chats" and "Calls" filter chips of a session tile toggle the setting in place

  private void xgramToggleSession (TdApi.Session session, boolean secretChats) {
    if (sessions == null || session.isPasswordPending || terminatingAll || (terminatingSessions != null && terminatingSessions.get(session.id) != null)) {
      return;
    }
    final boolean value = !(secretChats ? session.canAcceptSecretChats : session.canAcceptCalls);
    xgramSetSessionAccepts(session, secretChats, value);
    TdApi.Function<TdApi.Ok> function = secretChats ?
      new TdApi.ToggleSessionCanAcceptSecretChats(session.id, value) :
      new TdApi.ToggleSessionCanAcceptCalls(session.id, value);
    tdlib.send(function, (ok, error) -> {
      if (error != null) {
        // TDLib callbacks arrive off the main thread
        runOnUiThreadOptional(() -> {
          xgramSetSessionAccepts(session, secretChats, !value);
          UI.showError(error);
        });
      }
    });
  }

  private void xgramSetSessionAccepts (TdApi.Session session, boolean secretChats, boolean value) {
    if (secretChats) {
      session.canAcceptSecretChats = value;
    } else {
      session.canAcceptCalls = value;
    }
    if (sessions == null || adapter == null) {
      return;
    }
    final boolean current = session.isCurrent;
    final int position = current ? adapter.indexOfViewById(R.id.btn_currentSession) : indexOfSessionInAdapter(session.id);
    if (position == -1) {
      return;
    }
    RecyclerView recyclerView = getRecyclerView();
    View view = recyclerView != null && recyclerView.getLayoutManager() != null ? recyclerView.getLayoutManager().findViewByPosition(position) : null;
    if (view instanceof RelativeLayout && view.getTag() == session && com.fahadali.xgram.appearance.XgramM3Sessions.isRow(view)) {
      // in place, so the chip changes without the row being rebound
      final boolean inProgress = !current && terminatingSessions != null && terminatingSessions.get(session.id) != null;
      com.fahadali.xgram.appearance.XgramM3Sessions.bindRow((RelativeLayout) view, session, current, inProgress);
    } else {
      adapter.updateSessionByPosition(position);
    }
  }

  @Override
  public void onClick (View v) {
    final int viewId = v.getId();
    if (viewId == R.id.session_secret || viewId == R.id.session_calls) {
      Object tag = v.getParent() instanceof View ? ((View) v.getParent()).getTag() : null;
      if (tag instanceof TdApi.Session) {
        xgramToggleSession((TdApi.Session) tag, viewId == R.id.session_secret);
      }
    } else if (viewId == R.id.btn_terminateAllSessions) {
      showOptions(Lang.getString(R.string.AreYouSureSessions), new int[] {R.id.btn_terminateAllSessions, R.id.btn_cancel}, new String[] {com.fahadali.xgram.appearance.XgramR5Lists.sentence(R.string.TerminateAllSessions, R.string.XgramM3eR4preSbTerminateAll), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_terminateAllSessions) {
          terminateOtherSessions();
        }
        return true;
      });
    } else if (viewId == R.id.btn_qrLogin) {
      openInAppCamera(new CameraOpenOptions().anchor(v).noTrace(true).allowSystem(false).optionalMicrophone(true).mode(CameraController.MODE_QR).qrCodeListener(this));
    } else if (viewId == R.id.btn_sessionTtl && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramShowSessionTtl(); // XGram M3E: a sheet of radio rows with the current value checked
    } else if (viewId == R.id.btn_sessionTtl) {
      IntList ids = new IntList(4);
      StringList strings = new StringList(4);

      RunnableInt act = (days) -> {
        if (days == 0) return;
        tdlib.setInactiveSessionTtl(days, err -> {
        });
      };

      ids.append(R.id.btn_terminateIn1w);
      strings.append(Lang.plural(R.string.SessionTerminatesInWeeks, 1));

      ids.append(R.id.btn_terminateIn1m);
      strings.append(Lang.plural(R.string.SessionTerminatesInMonths, 1));

      ids.append(R.id.btn_terminateIn3m);
      strings.append(Lang.plural(R.string.SessionTerminatesInMonths, 3));

      ids.append(R.id.btn_terminateIn6m);
      strings.append(Lang.plural(R.string.SessionTerminatesInMonths, 6));

      ids.append(R.id.btn_terminateInCustom);
      strings.append(Lang.getString(R.string.SessionTerminatesCustom));

      showOptions(null, ids.get(), strings.get(), null, null, (optionItemView, id) -> {
        int days = 0;

        if (id == R.id.btn_terminateIn1w) {
          days = 7;
        } else if (id == R.id.btn_terminateIn1m) {
          days = 31;
        } else if (id == R.id.btn_terminateIn3m) {
          days = 31 * 3;
        } else if (id == R.id.btn_terminateIn6m) {
          days = 31 * 6;
        } else if (id == R.id.btn_terminateInCustom) {
          openInputAlert(Lang.getString(R.string.SessionTerminatesCustomAlertTitle), Lang.getString(R.string.SessionTerminatesCustomAlertHint), R.string.Done, R.string.Cancel, String.valueOf(inactiveSessionTtlDays), (inputView, result) -> {
            int data = StringUtils.parseInt(result, -1);
            if (data < 1 || data > 366)
              return false;

            act.runWithInt(data);
            return true;
          }, true).getEditText().setInputType(InputType.TYPE_CLASS_NUMBER);
          return true;
        }

        act.runWithInt(days);
        return true;
      });
    } else if (viewId == R.id.btn_currentSession || viewId == R.id.btn_session) {
      Object tag = v.getTag();
      if (tag instanceof TdApi.Session) {
        TdApi.Session session = (TdApi.Session) tag;
        EditSessionController esc = new EditSessionController(context, tdlib);
        esc.setArguments(new EditSessionController.Args(session, sessions.inactiveSessionTtlDays, () -> terminateSession(session), (newSession) -> {
          if (newSession.isCurrent) {
            sessions.currentSession.canAcceptSecretChats = newSession.canAcceptSecretChats;
            sessions.currentSession.canAcceptCalls = newSession.canAcceptCalls;
            adapter.updateValuedSettingById(R.id.btn_currentSession);
          } else {
            int index = indexOfSession(newSession.id);
            if (index != -1) {
              TdApi.Session listed = sessions.allSessions[index];
              listed.canAcceptSecretChats = newSession.canAcceptSecretChats;
              listed.canAcceptCalls = newSession.canAcceptCalls;
              updateSessionById(newSession.id);
            }
          }
        }));
        context.navigation().navigateTo(esc);
      }
    }
  }

  @Override
  public void destroy () {
    super.destroy();
    tdlib.listeners().unsubscribeFromSessionUpdates(this);
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.Devices);
  }

  @Override
  public void onQrCodeScanned (String qrCode) {
    if (!qrCode.startsWith("tg://")) return;
    tdlib().client().send(new TdApi.GetInternalLinkType(qrCode), result -> {
      if (result.getConstructor() == TdApi.InternalLinkTypeQrCodeAuthentication.CONSTRUCTOR) {
        tdlib.confirmQrCodeAuthentication(qrCode, null, UI::showError);
      }
    });
  }
}
