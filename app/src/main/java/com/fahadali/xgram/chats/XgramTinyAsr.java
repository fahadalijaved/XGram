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

/**
 * tinyasr, speech to text on the phone without a server (app/jni/tinyasr/tinyasr_jni.c, libxgramasr.so), used by
 * XgramTinySpeech only. A pack recognizes one language at a time and never guesses it: detect() picks it first. Everything here takes
 * long: call it from one background thread, and use a handle from one thread at a time.
 */
final class XgramTinyAsr {
  private XgramTinyAsr () { }

  /** What push() and detect() take: mono, 16-bit. */
  static final int SAMPLE_RATE = 16000;

  static native int version ();
  static native int pinToFastCores ();

  static native long load (String pack, String vad, String paragraphs, int threads, String[] error);
  static native String languages (long models);
  static native void free (long models);

  static native long open (long models, String language, int beam, String[] error);
  static native void expect (long file, byte[] words, float score);
  static native void push (long file, short[] pcm, int count);
  static native void finish (long file);
  static native byte[] next (long file);
  static native float position (long file);
  static native void close (long file);

  static native long loadDetector (byte[] model, byte[] vad, int threads);
  static native String detect (long detector, short[] pcm, int count, String candidates, float[] probability);
  static native void freeDetector (long detector);
}
