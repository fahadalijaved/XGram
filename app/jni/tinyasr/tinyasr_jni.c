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

// The bridge between com.fahadali.xgram.chats.XgramTinyAsr and tinyasr (speech to text on the phone) with its tinylid
// (which language is spoken). Built into its own libxgramasr.so by scripts/ci/tinyasr/build.sh.
//
// Audio comes in as 16 kHz mono 16-bit samples. Recognized words go out as UTF-8 bytes, not as a Java string:
// NewStringUTF takes modified UTF-8 and aborts the app on characters outside the basic plane.

#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "tinyasr.h"
#include "tinylid.h"

#define JNI(ret, name) JNIEXPORT ret JNICALL Java_com_fahadali_xgram_chats_XgramTinyAsr_##name
#define PTR(type, handle) ((type *) (intptr_t) (handle))
#define PIECE 4096

static void put_error(JNIEnv *env, jobjectArray error, const char *text) {
  if (error == NULL || (*env)->GetArrayLength(env, error) < 1) return;
  jstring s = (*env)->NewStringUTF(env, text);
  if (s != NULL) (*env)->SetObjectArrayElement(env, error, 0, s);
}

static const char *chars(JNIEnv *env, jstring s) {
  return s != NULL ? (*env)->GetStringUTFChars(env, s, NULL) : NULL;
}

static void release(JNIEnv *env, jstring s, const char *c) {
  if (c != NULL) (*env)->ReleaseStringUTFChars(env, s, c);
}

JNI(jint, version)(JNIEnv *env, jclass clazz) {
  return (jint) tinyasr_version();
}

/** Keeps the calling thread (and the threads tinyasr starts from it) on the fast cores: short bursts of work otherwise
 *  end up on the slow ones. Returns how many threads are worth using there: 1 to 4. */
JNI(jint, pinToFastCores)(JNIEnv *env, jclass clazz) {
  int capacity[CPU_SETSIZE], count = 0, max = 0;
  for (; count < CPU_SETSIZE; count++) {
    char path[64];
    snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", count);
    FILE *f = fopen(path, "r");
    if (f == NULL) break;
    if (fscanf(f, "%d", &capacity[count]) != 1) capacity[count] = 0;
    fclose(f);
    if (capacity[count] > max) max = capacity[count];
  }
  if (max <= 0) return 1;
  // a single biggest core takes the performance cores with it; two or more are enough by themselves
  int biggest = 0, fast = 0;
  for (int i = 0; i < count; i++) if (capacity[i] * 10 >= max * 9) biggest++;
  const int share = biggest >= 2 ? 9 : 6;
  cpu_set_t set;
  CPU_ZERO(&set);
  for (int i = 0; i < count; i++) {
    if (capacity[i] * 10 >= max * share) {
      CPU_SET(i, &set);
      fast++;
    }
  }
  if (fast < count) sched_setaffinity(0, sizeof(set), &set);
  return fast < 1 ? 1 : fast > 4 ? 4 : fast;
}

/** The unpacked files of a language pack, the VAD and (or null) the paragraph model. 0 when it fails, error[0] says why. */
JNI(jlong, load)(JNIEnv *env, jclass clazz, jstring pack, jstring vad, jstring paragraphs, jint threads, jobjectArray error) {
  char err[256] = {0};
  const char *p = chars(env, pack), *v = chars(env, vad), *g = chars(env, paragraphs);
  tinyasr_models *m = p != NULL && v != NULL ? tinyasr_load_file(p, v, err, sizeof(err)) : NULL;
  if (m != NULL) {
    if (threads > 1) tinyasr_set_threads(m, (uint32_t) threads);
    if (g != NULL && !tinyasr_set_para_file(m, g, err, sizeof(err))) {
      tinyasr_free(m);
      m = NULL;
    }
  }
  release(env, pack, p);
  release(env, vad, v);
  release(env, paragraphs, g);
  if (m == NULL) put_error(env, error, err);
  return (jlong) (intptr_t) m;
}

/** The languages of the pack, separated by commas ("hi,mr,ur"). */
JNI(jstring, languages)(JNIEnv *env, jclass clazz, jlong models) {
  char out[512] = {0};
  const tinyasr_models *m = PTR(const tinyasr_models, models);
  for (uint32_t i = 0; i < tinyasr_lang_count(m); i++) {
    const char *code = tinyasr_lang(m, i);
    if (code == NULL || strlen(out) + strlen(code) + 2 > sizeof(out)) break;
    if (i > 0) strcat(out, ",");
    strcat(out, code);
  }
  return (*env)->NewStringUTF(env, out);
}

JNI(void, free)(JNIEnv *env, jclass clazz, jlong models) {
  tinyasr_free(PTR(tinyasr_models, models));
}

/** Starts a recording in exactly one language of the pack. beam 0: the default (4), 1: fastest. */
JNI(jlong, open)(JNIEnv *env, jclass clazz, jlong models, jstring language, jint beam, jobjectArray error) {
  char err[512] = {0};
  const char *l = chars(env, language);
  tinyasr_file *f = tinyasr_file_new(PTR(const tinyasr_models, models), l, beam > 0 ? (uint32_t) beam : 0, err, sizeof(err));
  release(env, language, l);
  if (f == NULL) put_error(env, error, err);
  return (jlong) (intptr_t) f;
}

/** Words to expect (names of people), as UTF-8 and separated by "|": right after open(). A higher score wants them more. */
JNI(void, expect)(JNIEnv *env, jclass clazz, jlong file, jbyteArray words, jfloat score) {
  if (file == 0 || words == NULL) return;
  const jsize n = (*env)->GetArrayLength(env, words);
  char *text = (char *) malloc((size_t) n + 1);
  if (text == NULL) return;
  (*env)->GetByteArrayRegion(env, words, 0, n, (jbyte *) text);
  text[n] = 0;
  tinyasr_file_set_context(PTR(tinyasr_file, file), NULL, NULL, text, score);
  free(text);
}

JNI(void, push)(JNIEnv *env, jclass clazz, jlong file, jshortArray pcm, jint count) {
  const jsize length = (*env)->GetArrayLength(env, pcm);
  if (count > length) count = length;
  jshort in[PIECE];
  float out[PIECE];
  for (jint at = 0; at < count; at += PIECE) {
    const jint n = count - at < PIECE ? count - at : PIECE;
    (*env)->GetShortArrayRegion(env, pcm, at, n, in);
    for (jint i = 0; i < n; i++) out[i] = (float) in[i] / 32768.0f;
    tinyasr_file_push(PTR(tinyasr_file, file), out, (size_t) n);
  }
}

JNI(void, finish)(JNIEnv *env, jclass clazz, jlong file) {
  tinyasr_file_finish(PTR(tinyasr_file, file));
}

/** The next words as UTF-8 JSON, [{"text","start","end"[,"join"]}], times in seconds; null: push more, or it's over. */
JNI(jbyteArray, next)(JNIEnv *env, jclass clazz, jlong file) {
  const char *words = tinyasr_file_next(PTR(tinyasr_file, file));
  if (words == NULL) return NULL;
  const jsize n = (jsize) strlen(words);
  jbyteArray out = (*env)->NewByteArray(env, n);
  if (out != NULL) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *) words);
  return out;
}

JNI(jfloat, position)(JNIEnv *env, jclass clazz, jlong file) {
  return tinyasr_file_position(PTR(const tinyasr_file, file));
}

JNI(void, close)(JNIEnv *env, jclass clazz, jlong file) {
  tinyasr_file_free(PTR(tinyasr_file, file));
}

/** tinylid with the VAD, so it hears speech only. 0 when a file isn't what it should be. */
JNI(jlong, loadDetector)(JNIEnv *env, jclass clazz, jbyteArray model, jbyteArray vad, jint threads) {
  jbyte *b = (*env)->GetByteArrayElements(env, model, NULL);
  if (b == NULL) return 0;
  TinylidModel *m = tinylid_load((const uint8_t *) b, (size_t) (*env)->GetArrayLength(env, model));
  (*env)->ReleaseByteArrayElements(env, model, b, JNI_ABORT);
  if (m == NULL) return 0;
  b = (*env)->GetByteArrayElements(env, vad, NULL);
  const int32_t r = b != NULL ? tinylid_set_vad(m, (const uint8_t *) b, (size_t) (*env)->GetArrayLength(env, vad)) : -1;
  if (b != NULL) (*env)->ReleaseByteArrayElements(env, vad, b, JNI_ABORT);
  if (r != 0) {
    tinylid_free(m);
    return 0;
  }
  if (threads > 1) tinylid_set_threads(m, (uint32_t) threads);
  return (jlong) (intptr_t) m;
}

/** Which of the candidates ("en,ur"; null: every language it knows) is spoken, probability[0] says how sure it is among
 *  them; null: no speech. The likeliest candidate comes back even when the speech is in none of them. */
JNI(jstring, detect)(JNIEnv *env, jclass clazz, jlong detector, jshortArray pcm, jint count, jstring candidates, jfloatArray probability) {
  const jsize length = (*env)->GetArrayLength(env, pcm);
  if (count > length) count = length;
  if (count <= 0) return NULL;
  float *audio = (float *) malloc((size_t) count * sizeof(float));
  if (audio == NULL) return NULL;
  jshort in[PIECE];
  for (jint at = 0; at < count; at += PIECE) {
    const jint n = count - at < PIECE ? count - at : PIECE;
    (*env)->GetShortArrayRegion(env, pcm, at, n, in);
    for (jint i = 0; i < n; i++) audio[at + i] = (float) in[i] / 32768.0f;
  }
  const char *c = chars(env, candidates);
  char code[32] = {0};
  float p = 0;
  const int32_t r = tinylid_detect(PTR(const TinylidModel, detector), audio, (size_t) count, c, code, sizeof(code), &p);
  release(env, candidates, c);
  free(audio);
  if (r != 1) return NULL;
  if (probability != NULL) (*env)->SetFloatArrayRegion(env, probability, 0, 1, &p);
  return (*env)->NewStringUTF(env, code);
}

JNI(void, freeDetector)(JNIEnv *env, jclass clazz, jlong detector) {
  tinylid_free(PTR(TinylidModel, detector));
}
