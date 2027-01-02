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
package com.fahadali.xgram.widget;

import android.os.SystemClock;
import android.os.PowerManager;
import android.content.IntentFilter;
import android.content.BroadcastReceiver;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramAvatarShapes;
import com.fahadali.xgram.appearance.XgramChoice;
import com.fahadali.xgram.chats.XgramFilters;
import com.fahadali.xgram.chats.XgramHiddenChats;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.MainActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.GlobalCountersListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Passcode;
import org.thunderdog.challegram.unsorted.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.StringUtils;
import tgx.td.ChatId;

/**
 * The home screen widgets: Unread chats and Pinned chats of the account that is open in the app. They show what the
 * chat list knows, and send nothing: no message is marked as read by looking at them. Hidden chats aren't in them, and
 * with a passcode lock they show chats only when the lock allows them in notifications.
 */
public final class XgramWidgets {
  private XgramWidgets () { }

  private static final int MAX_ROWS = 12, MAX_LINES = 5, MAX_COLUMNS = 8;
  private static final int HEADER = 60, ROW = 60, LINE = 92, CELL = 76, AVATAR = 52; // dp, as in the layouts
  private static final int LOW = 140; // no room for the title, a photo and its name

  private static @Nullable Boolean isUsed;

  private static int[] idsOf (Class<?> widget) {
    final Context context = AppContext.get();
    try {
      final AppWidgetManager manager = AppWidgetManager.getInstance(context);
      return manager != null ? manager.getAppWidgetIds(new ComponentName(context, widget)) : new int[0];
    } catch (Throwable t) {
      return new int[0];
    }
  }

  /** Asked on every change of a counter, so it is remembered until a widget comes or goes. */
  private static boolean isUsed () {
    if (isUsed == null) {
      isUsed = idsOf(XgramUnreadWidget.class).length + idsOf(XgramPinnedWidget.class).length > 0;
    }
    return isUsed;
  }

  static void onPlaced () {
    isUsed = null;
  }

  // When

  private static final GlobalCountersListener counters = new GlobalCountersListener() {
    @Override
    public void onUnreadCountersChanged (Tdlib tdlib, @NonNull TdApi.ChatList chatList, int count, boolean isMuted) {
      UI.post(XgramWidgets::onChanged);
    }
  };
  private static final Runnable refresh = () -> refresh(null);

  /** New messages: at most one refresh in this time, and none while the screen is off. */
  private static final long BREAK = 15_000;
  private static long lastRefresh;
  private static boolean isWaiting, isMissed;

  private static void onChanged () {
    if (isWaiting || !isUsed()) {
      return;
    }
    final PowerManager power = (PowerManager) AppContext.get().getSystemService(Context.POWER_SERVICE);
    if (power != null && !power.isInteractive()) {
      isMissed = true; // when it goes on
      return;
    }
    isWaiting = true;
    UI.post(later, Math.max(800, lastRefresh + BREAK - SystemClock.uptimeMillis()));
  }

  private static final Runnable later = () -> {
    if (isWaiting) {
      refresh(null);
    }
  };
  private static boolean isListening;

  /** The app is there: a message that comes or is read changes the widgets. */
  public static void start () {
    if (!isListening) {
      isListening = true;
      TdlibManager.instance().global().addCountersListener(counters);
      AppContext.get().registerReceiver(new BroadcastReceiver() {
        @Override
        public void onReceive (Context context, Intent intent) {
          if (isMissed) {
            refreshSoon();
          }
        }
      }, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }
  }

  /** In a moment: the app is left (what is pinned, read or set may have changed), or the screen goes on. */
  public static void refreshSoon () {
    if (isUsed()) {
      UI.removePendingRunnable(refresh);
      UI.post(refresh, 800);
    }
  }

  /** @param after always called, at the latest after 8 seconds */
  static void refresh (@Nullable Runnable after) {
    isWaiting = isMissed = false;
    lastRefresh = SystemClock.uptimeMillis();
    final Runnable[] done = {after};
    final Runnable finish = () -> UI.post(() -> {
      final Runnable once = done[0];
      done[0] = null;
      if (once != null) {
        once.run();
      }
    });
    if (after != null) {
      UI.post(finish, 8_000);
    }
    final Tdlib tdlib = TdlibManager.instance().current();
    if (tdlib == null || tdlib.isUnauthorized()) {
      note(R.string.XgramWidgetLogin);
      finish.run();
      return;
    }
    if (Passcode.instance().isEnabled() && !Passcode.instance().displayNotifications()) {
      note(R.string.XgramWidgetLocked);
      finish.run();
      return;
    }
    tdlib.awaitInitialization(() -> tdlib.send(new TdApi.GetChats(new TdApi.ChatListMain(), 100), (chats, error) -> Background.instance().post(() -> {
      try {
        if (chats != null) {
          fill(tdlib, tdlib.chats(chats.chatIds));
        }
      } catch (Throwable t) {
        Log.w("XGram: a widget couldn't be filled", t);
      }
      finish.run();
    })));
  }

  // What

  private static void note (int text) {
    final Context context = AppContext.get();
    for (Class<?> widget : new Class<?>[] {XgramUnreadWidget.class, XgramPinnedWidget.class}) {
      for (int id : idsOf(widget)) {
        AppWidgetManager.getInstance(context).updateAppWidget(id, frame(context, widget == XgramUnreadWidget.class, 0, Lang.getString(text)));
      }
    }
  }

  private static void fill (Tdlib tdlib, List<TdApi.Chat> chats) {
    final List<TdApi.Chat> unread = new ArrayList<>(), pinned = new ArrayList<>();
    final boolean withMuted = (Settings.instance().getBadgeFlags() & Settings.BADGE_FLAG_MUTED) != 0; // as the number on the app's icon
    final TdApi.ChatList list = new TdApi.ChatListMain();
    for (TdApi.Chat chat : chats) {
      if (XgramHiddenChats.isHidden(tdlib, chat.id) || com.fahadali.xgram.chats.XgramRequests.isRequest(tdlib, chat)) {
        continue;
      }
      if ((chat.unreadCount > 0 || chat.isMarkedAsUnread) && (withMuted || tdlib.chatNotificationsEnabled(chat))) {
        unread.add(chat);
      }
      if (tdlib.chatPinned(list, chat.id)) {
        pinned.add(chat);
      }
    }
    final Context context = AppContext.get();
    final AppWidgetManager manager = AppWidgetManager.getInstance(context);
    final Map<Long, Bitmap> avatars = new HashMap<>();
    for (int id : idsOf(XgramUnreadWidget.class)) {
      manager.updateAppWidget(id, forSizes(context, manager, id, (width, height) -> unread(context, tdlib, unread, height, avatars)));
    }
    for (int id : idsOf(XgramPinnedWidget.class)) {
      manager.updateAppWidget(id, forSizes(context, manager, id, (width, height) -> pinned(context, tdlib, pinned, width, height, avatars)));
    }
  }

  private interface Size {
    RemoteViews views (int width, int height);
  }

  /** The launcher's sizes in dp: a fold has two, and upright and across differ. */
  private static RemoteViews forSizes (Context context, AppWidgetManager manager, int id, Size size) {
    final Bundle options = manager.getAppWidgetOptions(id);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      final ArrayList<SizeF> sizes = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
      if (sizes != null && !sizes.isEmpty() && sizes.size() <= 4) {
        final Map<SizeF, RemoteViews> views = new HashMap<>();
        for (SizeF one : sizes) {
          views.put(one, size.views((int) one.getWidth(), (int) one.getHeight()));
        }
        return new RemoteViews(views);
      }
    }
    final boolean isUpright = context.getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE;
    final int width = options.getInt(isUpright ? AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250);
    final int height = options.getInt(isUpright ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180);
    return size.views(width > 0 ? width : 250, height > 0 ? height : 180);
  }

  private static RemoteViews frame (Context context, boolean isUnread, int count, @Nullable String note) {
    final RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.xgram_widget);
    views.setTextViewText(R.id.xgram_widget_title, Lang.getString(isUnread ? R.string.XgramWidgetUnread : R.string.XgramWidgetPinned));
    views.setViewVisibility(R.id.xgram_widget_count, count > 0 ? View.VISIBLE : View.GONE);
    views.setTextViewText(R.id.xgram_widget_count, Strings.buildCounter(count));
    views.setViewVisibility(R.id.xgram_widget_note, note != null ? View.VISIBLE : View.GONE);
    views.setTextViewText(R.id.xgram_widget_note, note != null ? note : "");
    views.removeAllViews(R.id.xgram_widget_rows);
    final Intent open = new Intent(context, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    views.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | Intents.mutabilityFlags(false)));
    return views;
  }

  private static PendingIntent open (Context context, Tdlib tdlib, long chatId) {
    final Intent intent = new Intent(context, MainActivity.class);
    Intents.secureIntent(intent, true);
    intent.setAction(Intents.ACTION_OPEN_CHAT + ".widget." + tdlib.id() + "." + chatId); // one intent for each chat
    intent.putExtra("account_id", tdlib.id());
    intent.putExtra("chat_id", chatId);
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | Intents.mutabilityFlags(false));
  }

  private static RemoteViews unread (Context context, Tdlib tdlib, List<TdApi.Chat> chats, int height, Map<Long, Bitmap> avatars) {
    final RemoteViews views = frame(context, true, chats.size(), chats.isEmpty() ? Lang.getString(R.string.XgramWidgetNoUnread) : null);
    final int count = Math.min(chats.size(), Math.max(1, Math.min(MAX_ROWS, (height - HEADER) / ROW)));
    for (int i = 0; i < count; i++) {
      final TdApi.Chat chat = chats.get(i);
      final RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.xgram_widget_chat);
      row.setTextViewText(R.id.xgram_widget_name, tdlib.chatTitle(chat));
      row.setTextViewText(R.id.xgram_widget_text, textOf(tdlib, chat));
      row.setTextViewText(R.id.xgram_widget_time, chat.lastMessage != null ? Lang.timeOrDateShort(chat.lastMessage.date, TimeUnit.SECONDS) : "");
      row.setTextViewText(R.id.xgram_widget_badge, badge(tdlib, chat));
      row.setImageViewBitmap(R.id.xgram_widget_avatar, avatar(tdlib, chat, avatars));
      row.setOnClickPendingIntent(R.id.xgram_widget_row, open(context, tdlib, chat.id));
      views.addView(R.id.xgram_widget_rows, row);
    }
    return views;
  }

  private static RemoteViews pinned (Context context, Tdlib tdlib, List<TdApi.Chat> chats, int width, int height, Map<Long, Bitmap> avatars) {
    final RemoteViews views = frame(context, false, 0, chats.isEmpty() ? Lang.getString(R.string.XgramWidgetNoPinned) : null);
    if (!chats.isEmpty() && height < LOW) {
      views.setViewVisibility(R.id.xgram_widget_header, View.GONE); // the names need the room more than the title does
    }
    final int columns = Math.max(1, Math.min(MAX_COLUMNS, (width - 16) / CELL)), lines = Math.max(1, Math.min(MAX_LINES, (height - HEADER) / LINE));
    for (int line = 0; line < lines && line * columns < chats.size(); line++) {
      final RemoteViews cells = new RemoteViews(context.getPackageName(), R.layout.xgram_widget_line);
      for (int column = 0; column < columns; column++) {
        final RemoteViews cell = new RemoteViews(context.getPackageName(), R.layout.xgram_widget_cell);
        final int index = line * columns + column;
        if (index < chats.size()) {
          final TdApi.Chat chat = chats.get(index);
          cell.setTextViewText(R.id.xgram_widget_name, tdlib.isSelfChat(chat) ? Lang.getString(R.string.SavedMessages) : tdlib.chatTitle(chat));
          cell.setImageViewBitmap(R.id.xgram_widget_avatar, avatar(tdlib, chat, avatars));
          final boolean isUnread = chat.unreadCount > 0 || chat.isMarkedAsUnread;
          cell.setViewVisibility(R.id.xgram_widget_badge, isUnread ? View.VISIBLE : View.GONE);
          cell.setTextViewText(R.id.xgram_widget_badge, isUnread ? badge(tdlib, chat) : "");
          cell.setOnClickPendingIntent(R.id.xgram_widget_cell, open(context, tdlib, chat.id));
        }
        cells.addView(R.id.xgram_widget_line, cell); // (an empty one keeps the width of the others)
      }
      views.addView(R.id.xgram_widget_rows, cells);
    }
    return views;
  }

  private static String badge (Tdlib tdlib, TdApi.Chat chat) {
    final int count = com.fahadali.xgram.topics.XgramForumUnread.badge(tdlib, chat); // as in the chat list
    return count > 0 ? Strings.buildCounter(count) : "\u2022";
  }

  /** The last message as in the chat list; of a secret or locked chat, and where notifications show no text, only that there is one. */
  private static String textOf (Tdlib tdlib, TdApi.Chat chat) {
    final TdApi.Message message = chat.lastMessage;
    if (message == null) {
      return "";
    }
    if (ChatId.isSecret(chat.id) || tdlib.hasPasscode(chat) || !tdlib.notifications().needContentPreview(chat.id, false)) {
      return Lang.getString(R.string.YouHaveNewMessage);
    }
    if (XgramFilters.isHidden(tdlib, message)) {
      return Lang.getString(R.string.XgramHiddenMessage);
    }
    final String text = ContentPreview.getChatListPreview(tdlib, chat.id, message, true).buildText(false).replace('\n', ' ');
    return tdlib.isMultiChat(chat) && !message.isChannelPost && !message.isOutgoing ? tdlib.senderName(message, false, true) + ": " + text : text;
  }

  // Avatars, in the shape they have in the app

  private static @Nullable Bitmap avatar (Tdlib tdlib, TdApi.Chat chat, Map<Long, Bitmap> avatars) {
    Bitmap avatar = avatars.get(chat.id);
    if (avatar == null) {
      final int size = Math.min(160, Math.round(AVATAR * AppContext.get().getResources().getDisplayMetrics().density));
      try {
        avatar = draw(tdlib, chat, size);
        avatars.put(chat.id, avatar);
      } catch (Throwable t) {
        Log.w("XGram: no avatar for a widget", t);
      }
    }
    return avatar;
  }

  private static Bitmap draw (Tdlib tdlib, TdApi.Chat chat, int size) {
    final Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
    final Canvas c = new Canvas(result);
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    final RectF rect = new RectF(0, 0, size, size);
    Bitmap photo = null;
    if (chat.photo != null && !tdlib.isSelfChat(chat)) {
      final TdApi.File file = chat.photo.small;
      if (TD.isFileLoadedAndExists(file)) {
        photo = BitmapFactory.decodeFile(file.local.path);
      } else {
        tdlib.client().send(new TdApi.DownloadFile(file.id, 1, 0, 0, false), tdlib.silentHandler()); // there the next time
      }
    }
    if (photo != null) {
      final BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      final Matrix matrix = new Matrix();
      final float scale = (float) size / Math.min(photo.getWidth(), photo.getHeight());
      matrix.setScale(scale, scale);
      matrix.postTranslate((size - photo.getWidth() * scale) / 2f, (size - photo.getHeight() * scale) / 2f);
      shader.setLocalMatrix(matrix);
      paint.setShader(shader);
    } else {
      paint.setColor(Theme.toColorInt(tdlib.chatAccentColor(chat).getPrimaryComplexColor(), tdlib.settings().globalTheme()));
    }
    final int shape = XgramSettings.instance().avatarShape();
    final float factor = XgramSettings.instance().avatarRadiusFactor();
    if (shape != 0) {
      c.drawPath(XgramAvatarShapes.build(XgramAvatarShapes.indexOf(shape, chat.id), rect), paint);
    } else {
      final float radius = size / 2f * (factor < 0 ? 1f : factor);
      c.drawRoundRect(rect, radius, radius, paint);
    }
    if (photo == null) {
      final Paint letters = new Paint(Paint.ANTI_ALIAS_FLAG);
      letters.setColor(0xffffffff);
      letters.setTypeface(Fonts.getRobotoMedium());
      letters.setTextAlign(Paint.Align.CENTER);
      letters.setTextSize(size * .38f);
      final String text = tdlib.isSelfChat(chat) ? "\u2605" : tdlib.chatLetters(chat).text;
      if (!StringUtils.isEmpty(text)) {
        c.drawText(text, size / 2f, size / 2f - (letters.ascent() + letters.descent()) / 2f, letters);
      }
    }
    return result;
  }

  // Settings, Chat list: put one on the home screen

  public static void add (ViewController<?> c) {
    final String[] names = {Lang.getString(R.string.XgramWidgetUnread), Lang.getString(R.string.XgramWidgetPinned)};
    XgramChoice.show(c, Lang.getString(R.string.XgramWidgetsInfo), names, -1, (view, id) -> {
      final Context context = AppContext.get();
      boolean asked = false;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
          final AppWidgetManager manager = AppWidgetManager.getInstance(context);
          asked = manager.isRequestPinAppWidgetSupported() && manager.requestPinAppWidget(new ComponentName(context, id == 1 ? XgramUnreadWidget.class : XgramPinnedWidget.class), null, null);
        } catch (Throwable t) {
          Log.w("XGram: the launcher takes no widget", t);
        }
      }
      if (!asked) {
        UI.showToast(R.string.XgramWidgetsByHand, Toast.LENGTH_LONG);
      }
      return true;
    });
  }
}
