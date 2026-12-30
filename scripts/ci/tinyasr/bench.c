// Measures tinyasr on the runner through its C API: the same library the app gets, linked into a program that needs no
// Android around it. One JSON object per line on stdout. Clips are raw 16 kHz mono 16-bit samples.
//
//   bench asr    <pack.tzf> <vad.onnx> <tinypar.tpar or -> <threads> <beam> <list>   list: "language<TAB>file" per line,
//                then, if there are any, "<TAB>score<TAB>name|name": words it should expect
//   bench lid    <tinylid.bin> <vad.onnx> <threads> <candidates or -> <list>
//   bench errors <pack.tzf> <vad.onnx>                                               what it says to a wrong language
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "tinyasr.h"
#include "tinylid.h"

static double now(void) {
  struct timespec t;
  clock_gettime(CLOCK_MONOTONIC, &t);
  return (double) t.tv_sec + (double) t.tv_nsec / 1e9;
}

/** A line of /proc/self/status in KB: VmRSS (memory now) or VmHWM (the most so far). */
static long memory(const char *key) {
  FILE *f = fopen("/proc/self/status", "r");
  if (f == NULL) return -1;
  char line[256];
  long kb = -1;
  while (fgets(line, sizeof(line), f) != NULL) {
    if (strncmp(line, key, strlen(key)) == 0) {
      kb = strtol(line + strlen(key) + 1, NULL, 10);
      break;
    }
  }
  fclose(f);
  return kb;
}

static uint8_t *read_file(const char *path, size_t *size) {
  FILE *f = fopen(path, "rb");
  if (f == NULL) {
    fprintf(stderr, "can't open %s\n", path);
    exit(1);
  }
  fseek(f, 0, SEEK_END);
  const long n = ftell(f);
  fseek(f, 0, SEEK_SET);
  uint8_t *b = malloc((size_t) n + 1);
  if (b == NULL || fread(b, 1, (size_t) n, f) != (size_t) n) {
    fprintf(stderr, "can't read %s\n", path);
    exit(1);
  }
  fclose(f);
  *size = (size_t) n;
  return b;
}

static float *read_audio(const char *path, size_t *count) {
  size_t size;
  uint8_t *b = read_file(path, &size);
  *count = size / 2;
  float *pcm = malloc((*count + 1) * sizeof(float));
  for (size_t i = 0; i < *count; i++) pcm[i] = (float) (int16_t) (b[i * 2] | b[i * 2 + 1] << 8) / 32768.0f;
  free(b);
  return pcm;
}

static int run_asr(char **a) {
  char err[512] = {0};
  const long before = memory("VmRSS");
  double t = now();
  tinyasr_models *m = tinyasr_load_file(a[0], a[1], err, sizeof(err));
  if (m == NULL || (strcmp(a[2], "-") != 0 && !tinyasr_set_para_file(m, a[2], err, sizeof(err)))) {
    fprintf(stderr, "load: %s\n", err);
    return 1;
  }
  tinyasr_set_threads(m, (uint32_t) atoi(a[3]));
  printf("{\"load\":%.4f,\"before_kb\":%ld,\"loaded_kb\":%ld,\"load_peak_kb\":%ld,\"version\":%u,\"languages\":\"", now() - t, before, memory("VmRSS"), memory("VmHWM"), tinyasr_version());
  for (uint32_t i = 0; i < tinyasr_lang_count(m); i++) printf("%s%s", i > 0 ? "," : "", tinyasr_lang(m, i));
  printf("\"}\n");

  FILE *list = fopen(a[5], "r");
  if (list == NULL) return 1;
  char line[8192];
  while (fgets(line, sizeof(line), list) != NULL) {
    line[strcspn(line, "\r\n")] = 0;
    char *path = strchr(line, '\t');
    if (path == NULL) continue;
    *path++ = 0;
    char *score = strchr(path, '\t'), *names = NULL;
    if (score != NULL) {
      *score++ = 0;
      names = strchr(score, '\t');
      if (names == NULL) return 1;
      *names++ = 0;
      for (char *c = names; *c != 0; c++) if (*c == '|') *c = '\n';
    }
    size_t n;
    float *pcm = read_audio(path, &n);
    t = now();
    tinyasr_file *f = tinyasr_file_new(m, line, (uint32_t) atoi(a[4]), err, sizeof(err));
    if (f == NULL) {
      fprintf(stderr, "%s: %s\n", path, err);
      return 1;
    }
    if (names != NULL) tinyasr_file_set_context(f, NULL, NULL, names, (float) atof(score));
    printf("{\"file\":\"%s\",\"language\":\"%s\",\"audio\":%.3f,\"pieces\":[", path, line, (double) n / 16000.0);
    double first = -1;
    int count = 0;
    // in half-second chunks, as the app's decoder will hand them over
    for (size_t at = 0; at <= n;) {
      const size_t step = n - at < 8000 ? n - at : 8000;
      if (step == 0) {
        tinyasr_file_finish(f);
      } else {
        tinyasr_file_push(f, pcm + at, step);
      }
      for (const char *words; (words = tinyasr_file_next(f)) != NULL;) {
        if (first < 0) first = now() - t;
        printf("%s%s", count++ > 0 ? "," : "", words);
      }
      if (step == 0) break;
      at += step;
    }
    printf("],\"time\":%.4f,\"first\":%.4f,\"peak_kb\":%ld}\n", now() - t, first, memory("VmHWM"));
    tinyasr_file_free(f);
    free(pcm);
  }
  fclose(list);
  const long used = memory("VmRSS");
  tinyasr_free(m);
  printf("{\"end\":true,\"used_kb\":%ld,\"peak_kb\":%ld,\"freed_kb\":%ld}\n", used, memory("VmHWM"), memory("VmRSS"));
  return 0;
}

static int run_lid(char **a) {
  size_t size, vad_size;
  uint8_t *b = read_file(a[0], &size), *vad = read_file(a[1], &vad_size);
  const long before = memory("VmRSS");
  double t = now();
  TinylidModel *m = tinylid_load(b, size);
  if (m == NULL || tinylid_set_vad(m, vad, vad_size) != 0) return 1;
  tinylid_set_threads(m, (uint32_t) atoi(a[2]));
  printf("{\"load\":%.4f,\"before_kb\":%ld,\"loaded_kb\":%ld,\"count\":%u}\n", now() - t, before, memory("VmRSS"), tinylid_num_languages(m));
  const char *candidates = strcmp(a[3], "-") == 0 ? NULL : a[3];
  FILE *list = fopen(a[4], "r");
  if (list == NULL) return 1;
  char line[1024];
  while (fgets(line, sizeof(line), list) != NULL) {
    line[strcspn(line, "\r\n")] = 0;
    char *path = strchr(line, '\t');
    if (path == NULL) continue;
    path++;
    size_t n;
    float *pcm = read_audio(path, &n);
    char code[32] = {0};
    float p = 0;
    t = now();
    const int r = tinylid_detect(m, pcm, n, candidates, code, sizeof(code), &p);
    printf("{\"file\":\"%s\",\"result\":%d,\"code\":\"%s\",\"p\":%.4f,\"audio\":%.3f,\"time\":%.4f}\n", path, r, code, p, (double) n / 16000.0, now() - t);
    free(pcm);
  }
  fclose(list);
  printf("{\"end\":true,\"peak_kb\":%ld}\n", memory("VmHWM"));
  return 0;
}

static int run_errors(char **a) {
  char err[512] = {0};
  tinyasr_models *m = tinyasr_load_file(a[0], a[1], err, sizeof(err));
  if (m == NULL) return 1;
  const char *asked[] = {NULL, "", "hi,ur", "fr"};
  for (int i = 0; i < 4; i++) {
    err[0] = 0;
    tinyasr_file *f = tinyasr_file_new(m, asked[i], 0, err, sizeof(err));
    printf("{\"language\":\"%s\",\"accepted\":%s,\"error\":\"%s\"}\n", asked[i] != NULL ? asked[i] : "(none)", f != NULL ? "true" : "false", err);
    tinyasr_file_free(f);
  }
  tinyasr_free(m);
  // a cut-off pack must be refused, not crash
  size_t size, vad_size;
  uint8_t *b = read_file(a[0], &size), *vad = read_file(a[1], &vad_size);
  const size_t cuts[] = {0, 100, size / 2, size - 10};
  for (int i = 0; i < 4; i++) {
    err[0] = 0;
    m = tinyasr_load(b, cuts[i], vad, vad_size, err, sizeof(err));
    printf("{\"cut\":%zu,\"accepted\":%s,\"error\":\"%s\"}\n", cuts[i], m != NULL ? "true" : "false", err);
    tinyasr_free(m);
  }
  return 0;
}

int main(int argc, char **argv) {
  if (argc == 8 && strcmp(argv[1], "asr") == 0) return run_asr(argv + 2);
  if (argc == 7 && strcmp(argv[1], "lid") == 0) return run_lid(argv + 2);
  if (argc == 4 && strcmp(argv[1], "errors") == 0) return run_errors(argv + 2);
  fprintf(stderr, "see the top of bench.c\n");
  return 2;
}
