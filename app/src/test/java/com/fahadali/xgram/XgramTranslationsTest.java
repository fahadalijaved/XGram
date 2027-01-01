package com.fahadali.xgram;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;
import org.w3c.dom.NodeList;

import java.io.BufferedReader;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/** The app's own translations: a text with other placeholders than the English one shows wrong, or stops the app. */
public class XgramTranslationsTest {
  private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[sd]");
  private static final Map<String, String> english = new HashMap<>();
  private static File[] languages;

  @BeforeClass public static void read () throws Exception {
    final DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
    for (File file : TestFiles.main("res/values").listFiles((dir, name) -> name.endsWith(".xml"))) {
      final NodeList strings = builder.parse(file).getElementsByTagName("string");
      for (int i = 0; i < strings.getLength(); i++) {
        english.put(strings.item(i).getAttributes().getNamedItem("name").getNodeValue(), strings.item(i).getTextContent());
      }
    }
    languages = TestFiles.main("assets/xgram_lang").listFiles((dir, name) -> name.endsWith(".txt"));
  }

  private static List<String> placeholders (String text) {
    final List<String> found = new ArrayList<>();
    final Matcher m = PLACEHOLDER.matcher(text);
    while (m.find()) {
      found.add(m.group());
    }
    Collections.sort(found);
    return found;
  }

  @Test public void everyTextFitsTheEnglishOne () throws Exception {
    assertEquals(33, languages.length);
    for (File file : languages) {
      final Map<String, String> texts = new HashMap<>();
      try (BufferedReader reader = new BufferedReader(TestFiles.asset("xgram_lang/" + file.getName()))) {
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
          if (line.isEmpty()) {
            continue;
          }
          final int tab = line.indexOf('\t');
          assertTrue(file.getName() + ": " + line, tab > 0);
          final String name = line.substring(0, tab), text = line.substring(tab + 1), where = file.getName() + ", " + name;
          assertTrue(where + " is empty", !text.trim().isEmpty());
          assertTrue(where + " is there twice", texts.put(name, text) == null);
          assertNotNull(where + " is no text of the app", english.get(name));
          assertEquals(where, placeholders(english.get(name)), placeholders(text));
        }
      }
      assertTrue(file.getName() + " has only " + texts.size(), texts.size() > 5000);
    }
  }
}
