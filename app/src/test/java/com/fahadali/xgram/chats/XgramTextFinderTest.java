package com.fahadali.xgram.chats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** The dates in a message that can be tapped. Every message here is from Friday, 1 January 2027, 12:00. */
public class XgramTextFinderTest {
  private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Riyadh");
  private static final long SENT = at(1, 1, 12, 0);

  private final XgramTextFinder finder = new XgramTextFinder(Collections.singletonList(Locale.ENGLISH), locale -> new String[] {"today", "tomorrow", null}, false);

  private static long at (int day, int month, int hour, int minute) {
    final Calendar c = Calendar.getInstance(ZONE);
    c.clear();
    c.set(2027, month - 1, day, hour, minute);
    return c.getTimeInMillis();
  }

  private List<XgramTextFinder.Find> find (String text) {
    return finder.find(text, SENT, SENT, ZONE, false);
  }

  private void check (String text, String marked, long millis) {
    final List<XgramTextFinder.Find> finds = find(text);
    assertEquals(text, 1, finds.size());
    final XgramTextFinder.Date date = (XgramTextFinder.Date) finds.get(0);
    assertEquals(marked, text.substring(date.start, date.end));
    assertEquals(text, millis, date.millis);
  }

  @Test public void tomorrowWithATime () {
    check("See you tomorrow at 5 pm, by the lake", "tomorrow at 5 pm", at(2, 1, 17, 0));
    check("tomorrow 17:30", "tomorrow 17:30", at(2, 1, 17, 30));
  }

  @Test public void aBareHourIsInTheAfternoon () {
    check("tomorrow at 5", "tomorrow at 5", at(2, 1, 17, 0));
  }

  @Test public void aWeekdayIsTheNextOne () {
    check("Monday at 10:00", "Monday at 10:00", at(4, 1, 10, 0));
    check("Friday at 10:00", "Friday at 10:00", at(8, 1, 10, 0)); // that hour is over today
  }

  @Test public void romanUrduAndUrdu () {
    check("kal 5 baje milte hain", "kal 5 baje", at(2, 1, 17, 0));
    check("کل 5 بجے ملتے ہیں", "کل 5 بجے", at(2, 1, 17, 0));
  }

  /** Long gaps made the search take seconds, and the chat waited for it. */
  @Test public void gapsAsInTicketsAreFine () {
    check("14 February       5:30 pm", "14 February       5:30 pm", at(14, 2, 17, 30));
    check("tomorrow at    5:30 pm", "tomorrow at    5:30 pm", at(2, 1, 17, 30));
    check("5:30 pm        tomorrow", "5:30 pm        tomorrow", at(2, 1, 17, 30));
    check("Monday -      10:00", "Monday -      10:00", at(4, 1, 10, 0));
    assertEquals(1, find("tracking number:     1234567890123").size());
    assertEquals(1, find("tracking number: \n\n\n1234567890123").size());
  }

  @Test(timeout = 3000) public void aLongGapTakesNoTime () {
    final String gap = new String(new char[1400]).replace('\0', ' ');
    final String lines = gap.replace(' ', '\n');
    for (String start : new String[] {"5:30", "at 5", "tomorrow", "Friday", "14 February", "tracking number"}) {
      find(start + gap + "x");
      find(start + lines + "x");
      find(start + gap + gap + "x");
      find(start + lines + lines + "x");
      find(start + "," + gap + "at" + gap + "x");
    }
  }

  @Test public void aDayAlone () {
    final List<XgramTextFinder.Find> finds = find("The party is on 14 February");
    assertEquals(1, finds.size());
    assertTrue(((XgramTextFinder.Date) finds.get(0)).isAllDay);
    assertEquals(at(14, 2, 0, 0), ((XgramTextFinder.Date) finds.get(0)).millis);
    assertTrue(finder.find("The party is on 14 February", SENT, SENT, ZONE, true).isEmpty()); // only with a time
  }

  @Test public void fromAndTo () {
    final XgramTextFinder.Date date = (XgramTextFinder.Date) find("tomorrow 5:00 to 6:30 pm").get(0);
    assertEquals(at(2, 1, 17, 0), date.millis);
    assertEquals(at(2, 1, 18, 30), date.endMillis);
  }

  @Test public void whatIsNoDateIsLeftAlone () {
    for (String text : new String[] {
      "tomorrow", "I may 5 times", "It costs 12.50 tomorrow", "Born on 3 May 1980", "version 1.2.3", "Call +966 50 123 4567", "1 January 2020 at 10:00", ""
    }) {
      assertTrue(text, find(text).isEmpty());
    }
  }
}
