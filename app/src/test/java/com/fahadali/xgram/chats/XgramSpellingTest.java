package com.fahadali.xgram.chats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.fahadali.xgram.TestFiles;

import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** My words: names and special words are written the way the owner of the phone writes them, other words are left alone. */
public class XgramSpellingTest {
  private XgramSpelling spelling;

  private static XgramSpelling make () throws IOException {
    final XgramSpelling spelling = new XgramSpelling();
    spelling.setLists(new XgramHindi(TestFiles.asset("xgram_hindi.txt")), new XgramUrdu(TestFiles.asset("xgram_roman_urdu.txt")));
    return spelling;
  }

  private static XgramSpelling.Entry entry (String text, String... heard) {
    final XgramSpelling.Entry entry = new XgramSpelling.Entry(text);
    Collections.addAll(entry.heard, heard);
    return entry;
  }

  @Before public void setUp () throws IOException {
    spelling = make();
  }

  private void check (String said, String written) {
    assertEquals(written, spelling.write(said, true));
  }

  @Test public void ownWordsAreWrittenTheOwnWay () {
    spelling.setEntries(Arrays.asList(entry("XGram", "XPRAM"), entry("TinyASR", "tiny years are"), entry("Noor")));
    check("First test of tiny years are. Using XPRAM.", "First test of TinyASR. Using XGram.");
    check("xgram's new, x gram and Tiny ASR", "XGram's new, XGram and TinyASR");
    check("noor aur main", "Noor aur main");
  }

  @Test public void linksNamesAndOtherWordsStay () {
    spelling.setEntries(Arrays.asList(entry("XGram"), entry("Noor")));
    check("Go to t.me/xgram or @xgram", "Go to t.me/xgram or @xgram");
    check("There is no or yes.", "There is no or yes.");
  }

  @Test public void spacesAndLinesStay () {
    spelling.setEntries(Collections.singletonList(entry("XGram", "XPRAM")));
    check("  Two  spaces\nand xpram", "  Two  spaces\nand XGram");
  }

  @Test public void romanUrduIsNotMixedUpWithEnglish () {
    spelling.setEntries(Arrays.asList(entry("may"), entry("isme")));
    check("Main ghar mein hoon. The main road.", "Main ghar may hoon. The main road.");
  }

  @Test public void aChangedNameIsLearnedAndAChangedThoughtIsNot () {
    final List<XgramSpelling.Fix> fixes = spelling.fixes("Using XPRAM now.", "Using XGram now.", Collections.emptySet());
    assertEquals(1, fixes.size());
    assertEquals("XPRAM", fixes.get(0).heard);
    assertEquals("XGram", fixes.get(0).text);
    assertTrue(fixes.get(0).isSure);
    assertTrue(spelling.fixes("I will come at five", "I will come at six", Collections.emptySet()).isEmpty());
    assertTrue(spelling.fixes("Let us go home", "I never said that at all", Collections.emptySet()).isEmpty());
  }

  @Test public void aContactsNameIsRecognized () {
    final List<XgramSpelling.Fix> fixes = spelling.fixes("call for head now", "call Fahad now", new HashSet<>(Collections.singletonList("fahad")));
    assertEquals(1, fixes.size());
    assertEquals("Fahad", fixes.get(0).text);
  }

  @Test public void whatItLearnedIsTheSameAfterARestart () throws IOException {
    for (int i = 0; i < 3; i++) {
      spelling.count("mujhy nhi pata yaar");
      spelling.count("nhi bhai, kia hua");
    }
    final String saved = spelling.save();
    final XgramSpelling again = make();
    again.load(saved);
    assertEquals(saved, again.save());
    assertEquals(spelling.write("Mujhe nahi pata", true), again.write("Mujhe nahi pata", true));
  }
}
