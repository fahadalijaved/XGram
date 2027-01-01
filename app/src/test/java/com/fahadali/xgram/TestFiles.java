package com.fahadali.xgram;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** The app's own files, for tests that run without Android: from the app folder (Gradle) or the one above it. */
public final class TestFiles {
  private TestFiles () { }

  public static File main (String path) {
    final File file = new File("src/main/" + path);
    return file.exists() ? file : new File("app/src/main/" + path);
  }

  public static Reader asset (String name) throws IOException {
    return new BufferedReader(new InputStreamReader(new FileInputStream(main("assets/" + name)), StandardCharsets.UTF_8));
  }
}
