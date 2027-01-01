package com.fahadali.xgram.chats;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Tidying up what was said: ums, repeats and corrections go, and everything else stays as it was. */
public class XgramTidyRulesTest {
  private static final List<String> OURS = Arrays.asList("en", "ur");

  private static void check (String said, String tidy) {
    assertEquals(tidy, XgramTidyRules.tidy(said, OURS));
  }

  @Test public void correctionReplacesWhatWasSaid () {
    check("Let's meet at 5. No, at 6. Let's finalize six, okay?", "Let's meet at 6. Let's finalize six, okay?");
  }

  @Test public void umsGo () {
    check("Um, I think we should go.", "I think we should go.");
    check("Well, uh, I want to go home.", "Well, I want to go home.");
  }

  @Test public void ordinaryTextStays () {
    for (String text : new String[] {
      "I will come to the office tomorrow.", "There is no or yes.", "No other setting is involved.",
      "Main ghar mein hoon.", "Mujhe nahi pata, to phir kya karna hai?", "https://t.me/xgram"
    }) {
      check(text, text);
    }
  }

  @Test public void wordsOfOtherLanguagesAreNotUms () {
    for (String text : new String[] {"Um acht kommt er nach Hause.", "Er kommt morgen um fünf."}) {
      assertEquals(text, XgramTidyRules.tidy(text, Collections.singletonList("de")));
    }
  }

  @Test public void nothingIsLostWhenThereIsOnlyAnUm () {
    check("Um", "Um");
    check("", "");
  }

  @Test public void textsWithoutSpacesKeepEveryLetter () {
    for (String text : new String[] {"我明天去办公室。", "明日オフィスに行きます。", "พรุ่งนี้ฉันจะไปทำงาน"}) {
      assertEquals(text, XgramTidyRules.tidy(text, Collections.emptyList()));
    }
  }
}
