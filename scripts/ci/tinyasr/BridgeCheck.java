package com.fahadali.xgram.chats;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Checks app/jni/tinyasr/tinyasr_jni.c in the runner's Java, the way the app will use it:
 * BridgeCheck [library] [packs folder] [an Urdu clip, raw 16-bit samples]
 */
public final class BridgeCheck {
  private static void check (boolean ok, String what) {
    System.out.println((ok ? "ok      " : "FAILED  ") + what);
    if (!ok) {
      System.exit(1);
    }
  }

  public static void main (String[] args) throws Exception {
    System.load(Path.of(args[0]).toAbsolutePath().toString());
    final String packs = args[1] + "/";
    final byte[] bytes = Files.readAllBytes(Path.of(args[2]));
    final short[] pcm = new short[bytes.length / 2];
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);

    check(XgramTinyAsr.version() == 10, "version " + XgramTinyAsr.version());
    final int threads = XgramTinyAsr.pinToFastCores();
    check(threads >= 1 && threads <= 4, "threads " + threads);

    final String[] error = new String[1];
    check(XgramTinyAsr.load(packs + "silero_vad.onnx", packs + "silero_vad.onnx", null, 1, error) == 0 && error[0] != null, "not a pack: " + error[0]);
    error[0] = null;
    check(XgramTinyAsr.load(packs + "missing", packs + "silero_vad.onnx", null, 1, error) == 0 && error[0] != null, "a missing file: " + error[0]);

    final byte[] lid = Files.readAllBytes(Path.of(packs + "tinylid.bin")), vad = Files.readAllBytes(Path.of(packs + "silero_vad.onnx"));
    check(XgramTinyAsr.loadDetector(vad, vad, 1) == 0, "not a detector");
    final long detector = XgramTinyAsr.loadDetector(lid, vad, 2);
    check(detector != 0, "detector");
    final float[] sure = new float[1];
    final String language = XgramTinyAsr.detect(detector, pcm, pcm.length, "en,hi,mr,ur", sure);
    check("ur".equals(language), "language " + language + " " + sure[0]);
    check(XgramTinyAsr.detect(detector, new short[32000], 32000, "en,ur", sure) == null, "no speech in silence");
    XgramTinyAsr.freeDetector(detector);

    final long models = XgramTinyAsr.load(packs + "hi-mr-ur.tzf", packs + "silero_vad.onnx", packs + "tinypar.tpar", 2, error);
    check(models != 0, "pack with " + XgramTinyAsr.languages(models));
    error[0] = null;
    check(XgramTinyAsr.open(models, "hi,ur", 0, error) == 0 && error[0] != null, "two languages: " + error[0]);

    final long file = XgramTinyAsr.open(models, language, 0, error);
    check(file != 0, "opened");
    XgramTinyAsr.expect(file, "فہد|عائشہ".getBytes(StandardCharsets.UTF_8), 1.3f);
    final StringBuilder json = new StringBuilder();
    for (int at = 0; at <= pcm.length; at += 8000) {
      final short[] chunk = Arrays.copyOfRange(pcm, at, Math.min(pcm.length, at + 8000));
      XgramTinyAsr.push(file, chunk, chunk.length);
      if (at + 8000 > pcm.length) {
        XgramTinyAsr.finish(file);
      }
      for (byte[] words; (words = XgramTinyAsr.next(file)) != null; ) {
        json.append(new String(words, StandardCharsets.UTF_8));
      }
    }
    check(json.indexOf("\"text\"") != -1 && json.indexOf("\"start\"") != -1, "words: " + json);
    check(XgramTinyAsr.position(file) > 0, "position " + XgramTinyAsr.position(file));
    XgramTinyAsr.close(file);
    XgramTinyAsr.free(models);
    // a handle that failed to load is 0 everywhere, and nothing may crash on it
    XgramTinyAsr.free(0);
    XgramTinyAsr.close(0);
    XgramTinyAsr.push(0, pcm, 10);
    XgramTinyAsr.expect(0, new byte[0], 1.3f);
    check(XgramTinyAsr.next(0) == null && XgramTinyAsr.open(0, "ur", 0, null) == 0, "empty handles");
  }
}
