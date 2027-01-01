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
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.fahadali.xgram.compose.pages

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.fahadali.xgram.compose.ui.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.chats.XgramChatCalendar
import com.fahadali.xgram.compose.ConfirmCheck
import com.fahadali.xgram.compose.ConfirmSpec
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.XgramComposeHost
import com.fahadali.xgram.compose.ui.isClassic
import com.fahadali.xgram.compose.ui.MaxPageWidth
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.concurrent.TimeUnit
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.core.Lang
import org.thunderdog.challegram.data.TD
import org.thunderdog.challegram.telegram.Tdlib
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.unsorted.AppContext

private val ZONE: ZoneId get() = ZoneId.systemDefault()

private fun dayOf(seconds: Int): LocalDate = Instant.ofEpochSecond(seconds.toLong()).atZone(ZONE).toLocalDate()

private fun startOf(day: LocalDate): Int = day.atStartOfDay(ZONE).toEpochSecond().toInt()

/** Telegram began in August 2013. */
private val FIRST_MONTH: YearMonth = YearMonth.of(2013, 8)

/** One line of the calendar: a month's name with the weekdays under it, or one of its weeks ([monday]: the week's first day). */
private class CalendarRow(val month: YearMonth, val monday: LocalDate?)

@Stable
private class CalendarState(val host: XgramComposeHost, val chatId: Long, openAt: Int) {
  val tdlib: Tdlib = host.tdlib
  val today: LocalDate = LocalDate.now()
  val openMonth: YearMonth = if (openAt != 0) YearMonth.from(dayOf(openAt)) else YearMonth.from(today)

  /** A photo or video of each day that has some. */
  val pictures = mutableStateMapOf<LocalDate, TdApi.Message>()

  /** The chat's first day, once it is known: nothing can be opened before it. */
  var firstDay by mutableStateOf<LocalDate?>(null)
    private set

  /** Pictures are known down to this day. */
  var loadedTo by mutableStateOf<LocalDate?>(null)
    private set
  private var fromMessageId = 0L
  var isLoading by mutableStateOf(false)
    private set
  private var isComplete = false
  private var isClosed = false

  /** Whole days can be deleted here (TDLib: private chats and small groups only). */
  val canDelete: Boolean = XgramChatCalendar.canDeleteDays(tdlib, chatId)
  var selecting by mutableStateOf(false)
    private set
  var from by mutableStateOf<LocalDate?>(null)
    private set
  var to by mutableStateOf<LocalDate?>(null)
    private set
  val dayCount: Int by derivedStateOf { from?.let { ChronoUnit.DAYS.between(it, to ?: it).toInt() + 1 } ?: 0 }

  val firstMonth: YearMonth by derivedStateOf {
    val known = firstDay?.let { YearMonth.from(it) } ?: minOf(openMonth, YearMonth.from(today).minusMonths(11))
    maxOf(FIRST_MONTH, known)
  }

  fun open() {
    // The oldest message: one below the lowest possible ID
    tdlib.send(TdApi.GetChatHistory(chatId, XgramChatCalendar.FIRST_MESSAGE_ID, -1, 2, false), Tdlib.ResultHandler<TdApi.Messages> { result, _ ->
      val date = result?.messages?.filterNotNull()?.minOfOrNull { it.date } ?: 0
      tdlib.ui().post { if (!isClosed && date != 0) firstDay = dayOf(date) }
    })
    load()
  }

  fun close() {
    isClosed = true
  }

  /** [month] is on the screen: its pictures, and those of the month before it. */
  fun want(month: YearMonth) {
    val done = loadedTo ?: return
    if (done >= month.minusMonths(1).atDay(1)) load()
  }

  private fun load() {
    if (isLoading || isComplete) return
    isLoading = true
    tdlib.send(TdApi.GetChatMessageCalendar(chatId, null, TdApi.SearchMessagesFilterPhotoAndVideo(), fromMessageId), Tdlib.ResultHandler<TdApi.MessageCalendar> { result, _ ->
      tdlib.ui().post { if (!isClosed) onLoaded(result?.days ?: emptyArray()) }
    })
  }

  private fun onLoaded(days: Array<TdApi.MessageCalendarDay>) {
    for (day in days) {
      val message = day.message ?: continue
      if (canShow(message)) pictures[dayOf(message.date)] = message
    }
    val last = days.lastOrNull()?.message
    if (last == null || (fromMessageId != 0L && last.id >= fromMessageId)) {
      isComplete = true
    } else {
      fromMessageId = last.id
      loadedTo = dayOf(last.date)
    }
    isLoading = false
  }

  /** Not behind a spoiler, and not one that deletes itself. */
  private fun canShow(message: TdApi.Message): Boolean = message.selfDestructType == null && when (val content = message.content) {
    is TdApi.MessagePhoto -> !content.hasSpoiler
    is TdApi.MessageVideo -> !content.hasSpoiler
    else -> true
  }

  fun isOpen(day: LocalDate): Boolean = day <= today && (firstDay?.let { day >= it } ?: true)

  fun jumpTo(day: LocalDate) = XgramChatCalendar.jump(host.controller, chatId, startOf(day))

  // Picking days

  fun select(day: LocalDate?) {
    selecting = true
    from = day
    to = day
  }

  fun stopSelecting() {
    selecting = false
    from = null
    to = null
  }

  /** The first one, then the last one; after that it starts anew. */
  fun pick(day: LocalDate) {
    val start = from
    if (start == null || start != to) {
      from = day
      to = day
    } else if (day == start) {
      from = null
      to = null
    } else {
      from = minOf(start, day)
      to = maxOf(start, day)
    }
  }

  fun delete() {
    val start = from ?: return
    val end = to ?: start
    val both = if (XgramChatCalendar.canDeleteForBoth(tdlib, chatId)) ConfirmCheck(Lang.getString(R.string.DeleteForUser, tdlib.chatTitle(chatId))) else null
    val name = Lang.getDateRange(startOf(start) + NOON, startOf(end) + NOON, TimeUnit.SECONDS, false)
    host.confirm(
      ConfirmSpec(
        title = Lang.plural(R.string.xDays, dayCount.toLong()).toString(), text = Lang.getString(if (both != null) R.string.XgramCalendarDeleteAsk else R.string.XgramCalendarDeleteAskYou, name),
        confirm = Lang.getString(R.string.Delete), destructive = true, check = both
      ) {
        tdlib.send(TdApi.DeleteChatMessagesByDate(chatId, startOf(start), startOf(end.plusDays(1)) - 1, both?.isOn == true), Tdlib.ResultHandler<TdApi.Ok> { _, error ->
          tdlib.ui().post {
            if (error != null) {
              UI.showError(error)
            } else if (!isClosed) {
              pictures.keys.filter { it in start..end }.forEach { pictures.remove(it) }
              stopSelecting()
            }
          }
        })
      }
    )
  }
}

private const val NOON = 12L * 60 * 60

/**
 * A chat's calendar: every month since its first message, each day with a picture from it. A tap goes to that day in the
 * chat; in private chats and small groups whole days can be picked and deleted. Newest at the bottom, as in the chat.
 */
@Composable
fun ChatCalendarPage() {
  val host = LocalXgramHost.current
  val state = remember(host.tdlib, host.data) {
    val (chatId, date) = (host.data ?: "0:0").split(':').map { it.toLongOrNull() ?: 0L }
    CalendarState(host, chatId, date.toInt())
  }
  DisposableEffect(state) {
    state.open()
    onDispose { state.close() }
  }
  DisposableEffect(state.selecting) {
    if (state.selecting) host.setBackConsumer { state.stopSelecting() }
    onDispose { host.setBackConsumer(null) }
  }
  val cs = MaterialTheme.colorScheme
  Surface(color = cs.surfaceContainer, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      SearchTopBar(
        host,
        if (!state.selecting) str(R.string.XgramCalendar) else if (state.dayCount > 0) Lang.plural(R.string.xDays, state.dayCount.toLong()).toString() else str(R.string.XgramCalendarDelete),
        if (!state.selecting) host.tdlib.chatTitle(state.chatId) else if (state.dayCount == 1) str(R.string.XgramCalendarPickLast) else if (state.dayCount == 0) str(R.string.XgramCalendarPick) else null,
        "", searching = false, query = "", onQuery = {}, onCloseSearch = {}
      ) {
        if (state.selecting) {
          IconButton(onClick = { state.stopSelecting() }) { Icon(tgxIcon(R.drawable.baseline_close_24), contentDescription = str(R.string.Cancel)) }
        } else if (state.canDelete) {
          IconButton(onClick = { state.select(null) }) { Icon(tgxIcon(R.drawable.baseline_delete_24), contentDescription = str(R.string.XgramCalendarDelete)) }
        }
      }
      Months(state, Modifier.weight(1f).fillMaxWidth())
      DeleteBar(state)
    }
  }
}

@Composable
private fun DeleteBar(state: CalendarState) {
  val motion = MaterialTheme.motionScheme
  val cs = MaterialTheme.colorScheme
  AnimatedVisibility(
    state.selecting && state.dayCount > 0, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
  ) {
    Box(
      Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).padding(bottom = with(LocalDensity.current) { state.host.bottomInset.toDp() }),
      contentAlignment = Alignment.Center
    ) {
      Button(
        onClick = { state.delete() }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(56.dp)
      ) { Text(str(R.string.Delete), style = MaterialTheme.typography.titleMedium) }
    }
  }
}

private fun firstWeekday(): DayOfWeek = Calendar.getInstance().firstDayOfWeek.let { DayOfWeek.of(if (it == Calendar.SUNDAY) 7 else it - 1) }

/** From the bottom up: the newest month's last week first. */
private fun rowsOf(newest: YearMonth, oldest: YearMonth, firstWeekday: DayOfWeek): List<CalendarRow> {
  val rows = ArrayList<CalendarRow>()
  var month = newest
  while (month >= oldest) {
    val before = (month.atDay(1).dayOfWeek.value - firstWeekday.value + 7) % 7
    val first = month.atDay(1).minusDays(before.toLong())
    var week = first.plusDays((before + month.lengthOfMonth() - 1) / 7 * 7L)
    while (week >= first) {
      rows.add(CalendarRow(month, week))
      week = week.minusWeeks(1)
    }
    rows.add(CalendarRow(month, null))
    month = month.minusMonths(1)
  }
  return rows
}

@Composable
private fun Months(state: CalendarState, modifier: Modifier) {
  val firstWeekday = remember { firstWeekday() }
  val newest = remember(state) { YearMonth.from(state.today) }
  val rows = remember(state, state.firstMonth) { rowsOf(newest, state.firstMonth, firstWeekday) }
  val list = rememberLazyListState(initialFirstVisibleItemIndex = remember { rows.indexOfFirst { it.month == state.openMonth }.coerceAtLeast(0) })
  val shownMonth by remember(rows) { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { rows.getOrNull(it.index) }?.month } }
  LaunchedEffect(shownMonth, state.loadedTo, state.isLoading) { shownMonth?.let { state.want(it) } }
  val locale = Lang.dateFormatLocale()
  val title = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"), locale) }
  val weekdays = remember(locale) { List(7) { firstWeekday.plus(it.toLong()).getDisplayName(TextStyle.SHORT_STANDALONE, locale) } }
  BoxWithConstraints(modifier) {
    val classic = isClassic // from edge to edge there, and square
    val side = if (classic) 0.dp else ((maxWidth - MaxPageWidth) / 2 + 12.dp).coerceAtLeast(12.dp)
    val bottom = if (state.selecting && state.dayCount > 0) 0.dp else with(LocalDensity.current) { state.host.bottomInset.toDp() }
    LazyColumn(
      state = list, reverseLayout = true, modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.Top, // a young chat's few months start at the top
      contentPadding = PaddingValues(start = side, end = side, top = 4.dp, bottom = bottom + 16.dp)
    ) {
      items(
        rows.size,
        key = { i -> rows[i].let { row -> row.month.toString() + (row.monday?.toEpochDay() ?: "") } },
        contentType = { if (rows[it].monday == null) 0 else 1 }
      ) { i ->
        val row = rows[i]
        val monday = row.monday
        // Each month on a card of its own; from the bottom up, its last week comes first
        val isLastWeek = i == 0 || rows[i - 1].month != row.month
        val top = if (monday == null && !classic) 24.dp else 0.dp
        val end = if (isLastWeek && !classic) 24.dp else 0.dp
        val card = Modifier.fillMaxWidth().padding(bottom = if (isLastWeek && i != 0) 8.dp else 0.dp)
          .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = top, topEnd = top, bottomStart = end, bottomEnd = end))
          .padding(start = 8.dp, end = 8.dp, bottom = if (isLastWeek) 8.dp else 0.dp)
        if (monday == null) {
          MonthTitle(row.month.format(title).replaceFirstChar { it.titlecase(locale) }, weekdays, card)
        } else {
          Row(card) {
            for (d in 0..6) {
              val day = monday.plusDays(d.toLong())
              if (YearMonth.from(day) == row.month) Day(state, day) else Spacer(Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MonthTitle(name: String, weekdays: List<String>, modifier: Modifier) {
  val cs = MaterialTheme.colorScheme
  Column(modifier) {
    Text(name, style = MaterialTheme.typography.titleMedium, color = cs.primary, modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 8.dp).semantics { heading() })
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
      for (weekday in weekdays) {
        Text(weekday, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(bottom = 6.dp))
      }
    }
  }
}

@Composable
private fun RowScope.Day(state: CalendarState, day: LocalDate) {
  val cs = MaterialTheme.colorScheme
  val haptics = LocalHapticFeedback.current
  val picture = state.pictures[day]
  val isOpen = state.isOpen(day)
  val from = state.from
  val to = state.to
  val isEnd = from != null && (day == from || day == to)
  val isBetween = from != null && to != null && from != to && day in from..to
  val shape = if (picture != null) RoundedCornerShape(if (isClassic) 4.dp else 14.dp) else CircleShape
  val fill by animateColorAsState(if (isEnd) cs.primary else cs.primary.copy(alpha = 0f), MaterialTheme.motionScheme.fastEffectsSpec(), label = "xgramDay")
  val name = remember(day) { Lang.dateYearFull(startOf(day) + NOON, TimeUnit.SECONDS) }
  Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
    // The days between the first and the last one, joined
    if (isBetween) {
      Box(
        Modifier.align(if (day == from) Alignment.CenterEnd else if (day == to) Alignment.CenterStart else Alignment.Center)
          .fillMaxWidth(if (day == from || day == to) .5f else 1f).fillMaxHeight().padding(vertical = 3.dp).background(cs.secondaryContainer)
      )
    }
    Box(
      Modifier.fillMaxSize().padding(3.dp).clip(if (isEnd) CircleShape else shape)
        .then(if (day == state.today && !isEnd) Modifier.border(if (picture != null) 2.dp else 1.dp, cs.primary, shape) else Modifier)
        .combinedClickable(
          enabled = isOpen,
          onLongClick = if (state.canDelete) {
            {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              if (state.selecting) state.pick(day) else state.select(day)
            }
          } else {
            null
          },
          onClick = { if (state.selecting) state.pick(day) else state.jumpTo(day) }
        )
        .clearAndSetSemantics {
          contentDescription = name
          role = Role.Button
          if (state.selecting) selected = isEnd || isBetween
        },
      contentAlignment = Alignment.Center
    ) {
      if (picture != null && !isEnd) {
        XDriveThumb(picture, Modifier.fillMaxSize().padding(if (isBetween) 3.dp else 0.dp).clip(shape))
        Box(Modifier.fillMaxSize().padding(if (isBetween) 3.dp else 0.dp).clip(shape).background(Color.Black.copy(alpha = .5f)))
      }
      Box(Modifier.fillMaxSize().background(fill))
      Text(
        day.dayOfMonth.toString(), style = MaterialTheme.typography.bodyLarge, maxLines = 1,
        fontWeight = if (picture != null || isEnd || day == state.today) FontWeight.Bold else FontWeight.Normal,
        color = when {
          isEnd -> cs.onPrimary
          picture != null -> Color.White
          !isOpen -> cs.onSurface.copy(alpha = .38f)
          isBetween -> if (isClassic) cs.onSurface else cs.onSecondaryContainer
          day == state.today -> cs.primary
          else -> cs.onSurface
        }
      )
    }
  }
}
