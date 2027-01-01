package com.fahadali.xgram.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Lyrics in Latin letters, for the scripts the app does by itself. */
public class XgramRomanizeTest {
  private static String line (String line) {
    return new XgramRomanize(line, (id, text) -> null).line(line);
  }

  @Test public void koreanAsItIsSaid () {
    assertEquals("seollal", line("설날"));
    assertEquals("silla", line("신라"));
    assertEquals("dongnip", line("독립"));
    assertEquals("gachi", line("같이"));
    assertEquals("jota", line("좋다"));
    assertEquals("chuka", line("축하"));
  }

  @Test public void russianAndUkrainian () {
    assertEquals("Privet", line("Привет"));
    assertEquals("yolka", line("ёлка"));
    assertEquals("holos i misto", line("голос і місто"));
  }

  @Test public void latinAndUnknownLettersGiveNothing () {
    assertNull(line("Hello"));
    assertNull(line("שלום"));
    assertNull(line(""));
  }
}
