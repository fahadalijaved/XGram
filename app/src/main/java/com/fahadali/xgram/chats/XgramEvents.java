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

import android.content.Intent;
import android.provider.CalendarContract;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramSnackbar;
import com.fahadali.xgram.compose.XgramR5ChatPickers;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.core.lambda.RunnableData;
import me.vkryl.core.lambda.RunnableLong;
import tgx.td.ChatId;
import tgx.td.Td;
import tgx.td.TdConstants;

/**
 * XGram: events in groups. Telegram has none of its own, so an event is a poll everyone can answer, with any app: what it
 * is about is the question, the date (which each reader sees in their own language and time zone), the place and a note
 * are the description, and the options are Going, Maybe and Can't go. The poll shows who answered what, and an answer
 * can be changed. A poll with the calendar sign and a date first in its description is shown as an event.
 */
public final class XgramEvents {
  private XgramEvents () { }

  private static final String DATE_SIGN = "\uD83D\uDCC5 ", PLACE_SIGN = "\uD83D\uDCCD ";
  public static final int TITLE_MAX = TdConstants.MAX_POLL_QUESTION_LENGTH, PLACE_MAX = 128, NOTE_MAX = 600;
  private static final int OPTION_GOING = 0, OPTION_COUNT = 3;

  // Making one

  /** What is written in the form: it stays there until the event is sent, also when the form is closed by a tap beside it. */
  public static final class Draft {
    private final int accountId;
    private final long chatId;
    private final @Nullable TdApi.MessageTopic topicId;
    public String title = "", place = "", note = "";
    /** 0: not chosen yet. */
    public long millis;

    private Draft (int accountId, long chatId, @Nullable TdApi.MessageTopic topicId) {
      this.accountId = accountId;
      this.chatId = chatId;
      this.topicId = topicId;
    }

    public boolean isReady () {
      return !title.trim().isEmpty() && millis != 0;
    }

    boolean isStarted () {
      return !title.trim().isEmpty() || !place.trim().isEmpty() || !note.trim().isEmpty() || millis != 0;
    }
  }

  private static @Nullable Draft unsent;

  /** Main thread. What was written for this chat and not sent, or an empty form. */
  static Draft draft (Tdlib tdlib, long chatId, @Nullable TdApi.MessageTopic topicId) {
    Draft draft = unsent;
    if (draft == null || draft.accountId != tdlib.id() || draft.chatId != chatId || !Td.equalsTo(draft.topicId, topicId)) {
      unsent = draft = new Draft(tdlib.id(), chatId, topicId);
    }
    if (draft.millis <= tdlib.currentTimeMillis()) {
      draft.millis = 0;
    }
    return draft;
  }

  /** Main thread. It was sent, or is not wanted any more. */
  public static void forget (Draft draft) {
    if (unsent == draft) {
      unsent = null;
    }
  }

  /** Groups where you may send polls: everyone sees who is coming, which Telegram has neither in channels nor in private chats. */
  public static boolean canSend (Tdlib tdlib, long chatId) {
    return chatId != 0 && !ChatId.isUserChat(chatId) && !tdlib.isChannel(chatId) && !tdlib.isDirectMessagesChat(chatId) && tdlib.canSendPolls(chatId);
  }

  public static void compose (MessagesController owner, long chatId, @Nullable TdApi.MessageTopic topicId, @Nullable TdApi.InputSuggestedPostInfo suggestedPostInfo, XgramEventController.Callback callback) {
    final Tdlib tdlib = owner.tdlib();
    if (XgramExpressive.isEnabled()) {
      final Draft draft = draft(tdlib, chatId, topicId);
      XgramR5ChatPickers.showEventComposer(owner.context(), draft, onPicked -> pickDate(owner, draft, onPicked), () -> {
        final TdApi.InputMessagePoll poll = newPoll(draft);
        final CharSequence problem = problemOf(tdlib, draft, poll, callback.areScheduledOnly());
        if (problem != null) {
          return problem.toString();
        }
        final RunnableData<TdApi.Message> after = message -> {
          if (message != null) {
            UI.post(() -> forget(draft));
          }
        };
        final TdApi.MessageSendOptions sendOptions = Td.newSendOptions(suggestedPostInfo, false);
        if (callback.areScheduledOnly()) { // the screen of the scheduled messages: when to send it comes next
          tdlib.ui().showScheduleOptions(owner, chatId, false, (modifiedSendOptions, disableMarkdown) -> {
            if (isTooLate(draft, modifiedSendOptions)) {
              UI.showToast(R.string.XgramEventTooLate, Toast.LENGTH_LONG); // what was written is still in the form
            } else {
              callback.onSendEvent(chatId, topicId, poll, modifiedSendOptions, after);
            }
          }, sendOptions, null);
        } else {
          callback.onSendEvent(chatId, topicId, poll, sendOptions, after);
        }
        return null;
      });
      return;
    }
    final XgramEventController c = new XgramEventController(owner.context(), tdlib);
    c.setArguments(new XgramEventController.Args(chatId, topicId, suggestedPostInfo, callback));
    owner.navigateTo(c);
  }

  /** Starts at the date chosen before, or at the next full hour. */
  static void pickDate (ViewController<?> owner, Draft draft, RunnableLong onPicked) {
    long millis = draft.millis;
    if (millis == 0) {
      final Calendar c = Calendar.getInstance();
      c.setTimeInMillis(owner.tdlib().currentTimeMillis());
      c.add(Calendar.HOUR_OF_DAY, 1);
      c.set(Calendar.MINUTE, 0);
      c.set(Calendar.SECOND, 0);
      c.set(Calendar.MILLISECOND, 0);
      millis = c.getTimeInMillis();
    }
    owner.showDateTimePicker(owner.tdlib(), Lang.getString(R.string.XgramEventWhen), R.string.XgramTextDateToday, R.string.XgramTextDateTomorrow, R.string.XgramTextDateFuture, millis, onPicked, null);
  }

  /** Scheduled for a time when the event has begun already. */
  static boolean isTooLate (Draft draft, TdApi.MessageSendOptions sendOptions) {
    return sendOptions.schedulingState instanceof TdApi.MessageSchedulingStateSendAtDate &&
      TimeUnit.SECONDS.toMillis(((TdApi.MessageSchedulingStateSendAtDate) sendOptions.schedulingState).sendDate) >= draft.millis;
  }

  /** Why it can't be sent now; null: it can. */
  static @Nullable CharSequence problemOf (Tdlib tdlib, Draft draft, TdApi.InputMessagePoll poll, boolean isScheduled) {
    if (draft.millis <= tdlib.currentTimeMillis()) {
      return Lang.getString(R.string.XgramR6B1PastTime);
    }
    final CharSequence problem = isScheduled ? null : tdlib.getSlowModeRestrictionText(draft.chatId);
    return problem != null ? problem : tdlib.getRestrictionText(tdlib.chat(draft.chatId), poll);
  }

  /** "Saturday, 2 January 2027 at 19:00", in the order the language of the app has. */
  public static String dateText (long millis) {
    final String date = android.icu.text.DateFormat.getInstanceForSkeleton("yMMMMEEEEd", Lang.dateFormatLocale()).format(new Date(millis));
    return Lang.getString(R.string.XgramTextDateFuture, date, Lang.time(millis, TimeUnit.MILLISECONDS));
  }

  static TdApi.InputMessagePoll newPoll (Draft draft) {
    final String place = oneLine(draft.place), note = draft.note.trim(), date = dateText(draft.millis);
    final StringBuilder b = new StringBuilder(DATE_SIGN).append(date);
    if (!place.isEmpty()) {
      b.append('\n').append(PLACE_SIGN).append(place);
    }
    if (!note.isEmpty()) {
      b.append('\n').append(note);
    }
    final TdApi.TextEntityType type = new TdApi.TextEntityTypeDateTime((int) TimeUnit.MILLISECONDS.toSeconds(draft.millis), new TdApi.DateTimeFormattingTypeAbsolute(new TdApi.DateTimePartPrecisionShort(), new TdApi.DateTimePartPrecisionLong(), true));
    final TdApi.FormattedText description = new TdApi.FormattedText(b.toString(), new TdApi.TextEntity[] {new TdApi.TextEntity(DATE_SIGN.length(), date.length(), type)});
    final List<TdApi.InputPollOption> options = new ArrayList<>(OPTION_COUNT);
    for (int option : new int[] {R.string.XgramEventGoing, R.string.XgramEventMaybe, R.string.XgramEventCant}) {
      options.add(new TdApi.InputPollOption(plain(Lang.getString(option)), null));
    }
    return new TdApi.InputMessagePoll(
      plain(oneLine(draft.title)),
      options.toArray(new TdApi.InputPollOption[0]),
      description,
      null,
      false, // everyone sees who is coming
      false,
      true, // plans change
      false,
      new String[0],
      false,
      false,
      new TdApi.InputPollTypeRegular(false),
      0,
      0,
      false
    );
  }

  /** A pasted text can have several, and in the description a new line ends the place. */
  private static String oneLine (String text) {
    return text.replace('\n', ' ').trim();
  }

  private static TdApi.FormattedText plain (String text) {
    return new TdApi.FormattedText(text, new TdApi.TextEntity[0]);
  }

  // Reading one

  public static final class Event {
    public final String title, place, note;
    public final long millis;

    private Event (String title, long millis, String place, String note) {
      this.title = title;
      this.millis = millis;
      this.place = place;
      this.note = note;
    }

    /** It has not started. */
    public boolean isAhead (Tdlib tdlib) {
      return millis > tdlib.currentTimeMillis();
    }
  }

  private static @Nullable TdApi.TextEntityTypeDateTime dateOf (@Nullable TdApi.MessageContent content) {
    if (!(content instanceof TdApi.MessagePoll)) {
      return null;
    }
    final TdApi.MessagePoll message = (TdApi.MessagePoll) content;
    final TdApi.FormattedText description = message.description;
    if (description == null || description.entities == null || !description.text.startsWith(DATE_SIGN) || message.media != null ||
      message.poll.isAnonymous || message.poll.allowsMultipleAnswers || !message.poll.allowsRevoting || message.poll.options.length != OPTION_COUNT ||
      (message.poll.optionOrder != null && message.poll.optionOrder.length > 0) || !(message.poll.type instanceof TdApi.PollTypeRegular)) {
      return null;
    }
    for (TdApi.TextEntity entity : description.entities) {
      if (entity.offset == DATE_SIGN.length() && entity.type instanceof TdApi.TextEntityTypeDateTime) {
        return (TdApi.TextEntityTypeDateTime) entity.type;
      }
    }
    return null;
  }

  public static boolean isEvent (@Nullable TdApi.MessageContent content) {
    return dateOf(content) != null;
  }

  public static @Nullable Event of (@Nullable TdApi.MessageContent content) {
    final TdApi.TextEntityTypeDateTime date = dateOf(content);
    if (date == null) {
      return null;
    }
    final TdApi.MessagePoll message = (TdApi.MessagePoll) content;
    final String text = message.description.text;
    int end = text.indexOf('\n');
    String rest = end != -1 ? text.substring(end + 1) : "", place = "";
    if (rest.startsWith(PLACE_SIGN)) {
      end = rest.indexOf('\n');
      place = rest.substring(PLACE_SIGN.length(), end != -1 ? end : rest.length());
      rest = end != -1 ? rest.substring(end + 1) : "";
    }
    return new Event(message.poll.question.text, TimeUnit.SECONDS.toMillis(date.unixTime), place.trim(), rest.trim());
  }

  /**
   * The description as it shows in the message: the date is written by the phone of who made the event, here it is said
   * again in the language and the time zone of this one. Any other poll's description as it is.
   */
  public static @Nullable TdApi.FormattedText descriptionToShow (TdApi.MessagePoll message) {
    final TdApi.TextEntityTypeDateTime date = dateOf(message);
    if (date == null) {
      return message.description;
    }
    final TdApi.FormattedText description = message.description;
    int start = DATE_SIGN.length(), end = -1;
    for (TdApi.TextEntity entity : description.entities) {
      if (entity.type == date) {
        end = entity.offset + entity.length;
        break;
      }
    }
    if (end <= start || end > description.text.length()) {
      return description;
    }
    final String text = dateText(TimeUnit.SECONDS.toMillis(date.unixTime));
    final int shift = text.length() - (end - start);
    final List<TdApi.TextEntity> entities = new ArrayList<>(description.entities.length);
    for (TdApi.TextEntity entity : description.entities) {
      if (entity.type == date) {
        entities.add(new TdApi.TextEntity(start, text.length(), date));
      } else if (entity.offset >= end) {
        entities.add(new TdApi.TextEntity(entity.offset + shift, entity.length, entity.type));
      } // nothing else can be in the date's line
    }
    return new TdApi.FormattedText(description.text.substring(0, start) + text + description.text.substring(end), entities.toArray(new TdApi.TextEntity[0]));
  }

  /** The event in this message, when the answer {@code optionId} means going there and it is still ahead. */
  public static @Nullable Event goingTo (Tdlib tdlib, @Nullable TdApi.MessageContent content, int optionId) {
    final Event event = optionId == OPTION_GOING ? of(content) : null;
    return event != null && event.isAhead(tdlib) ? event : null;
  }

  /** Main thread. After Going: the calendar, one tap away. The classic design has no such bar and says where it is. */
  public static void offerCalendar (Event event) {
    if (!XgramSnackbar.show(Lang.getString(R.string.XgramEventYouGo), Toast.LENGTH_LONG, R.drawable.baseline_date_range_24, Lang.getString(R.string.XgramEventCalendar), () -> addToCalendar(event))) {
      UI.showToast(R.string.XgramEventYouGoMenu, Toast.LENGTH_LONG);
    }
  }

  /** The phone's calendar opens with the event filled in; it is saved there, or not. */
  public static void addToCalendar (@NonNull Event event) {
    final BaseActivity activity = UI.getUiContext();
    if (activity == null) {
      return;
    }
    final Intent intent = new Intent(Intent.ACTION_INSERT)
      .setData(CalendarContract.Events.CONTENT_URI)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      .putExtra(CalendarContract.Events.TITLE, event.title)
      .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.millis)
      .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.millis + TimeUnit.HOURS.toMillis(1));
    if (!event.place.isEmpty()) {
      intent.putExtra(CalendarContract.Events.EVENT_LOCATION, event.place);
    }
    if (!event.note.isEmpty()) {
      intent.putExtra(CalendarContract.Events.DESCRIPTION, event.note);
    }
    try {
      activity.startActivity(intent);
    } catch (Throwable t) {
      Log.w("No calendar for the event", t);
      UI.showToast(R.string.XgramEventNoCalendar, Toast.LENGTH_SHORT);
    }
  }
}
