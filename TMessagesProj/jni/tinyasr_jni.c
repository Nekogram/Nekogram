// [DICTATION] JNI for tinyasr (speech recognition, with tinypar's paragraphs): org.telegram.ui.Dictation.DictationAsr
#define _GNU_SOURCE
#include <errno.h>
#include <jni.h>
#include <android/log.h>
#include <pthread.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include "tinyasr.h"
#include "opusfile.h"

static double monotonic(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (double) t.tv_sec + (double) t.tv_nsec / 1e9;
}

#define MAX_THREADS 4

static cpu_set_t pin_set;
static int pin_cores, all_cores, threads = 1;
// the cores beside tinyasr's (see read_cores) for tinylid while tinyasr runs (dictation), and its threads there; 0: none
static cpu_set_t beside_set;
static int beside_threads;

/** Once: the cores tinyasr runs on and how many threads it splits its steps over: the big cores only, at most MAX_THREADS
 *  (more is no faster on a phone). Steps wait for their slowest task, so the biggest cluster alone when it has 2 or more
 *  cores (capacity within 90% of the biggest, e.g. the 2 prime cores of a Snapdragon 8 Elite); a single prime core
 *  (1 + 3 + 4) takes the performance cores with it (capacity within 60%). Never the little cores. */
static void read_cores(void) {
    int cap[CPU_SETSIZE], n = 0, max = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max) max = cap[n];
    }
    all_cores = n;
    if (max <= 0) {
        // no cpu_capacity (old kernels like Android 7.0 / 3.18, emulators): don't pin, use online cores up to MAX_THREADS
        long online = sysconf(_SC_NPROCESSORS_ONLN);
        if (online > 1) threads = online < MAX_THREADS ? (int) online : MAX_THREADS;
        return;
    }
    int big = 0;
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max * 9) big++;
    }
    const int pct = big >= 2 ? 9 : 6;
    CPU_ZERO(&pin_set);
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max * pct) {
            CPU_SET(i, &pin_set);
            pin_cores++;
        }
    }
    threads = pin_cores < MAX_THREADS ? pin_cores : MAX_THREADS;
    if (threads < 1) threads = 1;
    // beside them: the cores of at least half the capacity that tinyasr doesn't take (the performance cores of a
    // 2 + 6, not little ones: on those 1 thread wherever the scheduler puts it is as fast), 2 or more of them
    int beside = 0;
    CPU_ZERO(&beside_set);
    for (int i = 0; i < n; i++) {
        if (!CPU_ISSET(i, &pin_set) && cap[i] * 2 >= max) {
            CPU_SET(i, &beside_set);
            beside++;
        }
    }
    beside_threads = beside >= 2 ? (beside < MAX_THREADS ? beside : MAX_THREADS) : 0;
}

static void init_cores(void) {
    static pthread_once_t once = PTHREAD_ONCE_INIT;
    pthread_once(&once, read_cores);
}

/** Keeps the calling thread on the fast cores: inference in short bursts looks like a light load to the scheduler, which
 *  leaves it on a little core, ~4x slower (Cortex-A55 vs A76). tinyasr's own threads start from this thread and inherit
 *  its affinity. No-op on uniform CPUs. */
JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativePinFast(JNIEnv *env, jclass clazz) {
    init_cores();
    if (pin_cores > 0 && pin_cores < all_cores) sched_setaffinity(0, sizeof(pin_set), &pin_set);
}

/** For tinylid_jni.c: how many threads tinylid's parallel predictions use — tinyasr's (the fast cores, at most
 *  MAX_THREADS). */
int dictation_threads(void) {
    init_cores();
    return threads;
}

/** For tinylid_jni.c: the calling thread on tinyasr's fast cores for a while (see nativePinFast); its affinity before
 *  goes to {@code saved}. 0: nothing was changed (uniform CPUs, or the affinity can't be read). */
int dictation_pin_fast(cpu_set_t *saved) {
    init_cores();
    if (pin_cores <= 0 || pin_cores >= all_cores || sched_getaffinity(0, sizeof(*saved), saved) != 0) return 0;
    return sched_setaffinity(0, sizeof(pin_set), &pin_set) == 0;
}

/** For tinylid_jni.c: how many threads tinylid uses beside tinyasr (a dictation's languages: tinyasr has the fast cores
 *  meanwhile), on the cores it doesn't take; 0: none (no such cores: one thread, wherever it runs). */
int dictation_beside_threads(void) {
    init_cores();
    return beside_threads;
}

/** For tinylid_jni.c: the calling thread on the cores beside tinyasr's for a while; as dictation_pin_fast. */
int dictation_pin_beside(cpu_set_t *saved) {
    init_cores();
    if (beside_threads <= 0 || sched_getaffinity(0, sizeof(*saved), saved) != 0) return 0;
    return sched_setaffinity(0, sizeof(beside_set), &beside_set) == 0;
}

/** The recognizer (.tzf) and the VAD (.onnx) files → models, 0 on failure (the reason in the log). paraPath: tinypar's
 *  paragraph model (.tpar, tinyasr 8) bound to them, or null; when it can't be read or bound: 0 too (DictationAsr keeps
 *  a copy with tinypar for voice messages alone, and without it that copy has no use). */
JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeLoad(JNIEnv *env, jclass clazz, jstring asrPath, jstring vadPath, jstring paraPath) {
    const char *asr = asrPath != NULL ? (*env)->GetStringUTFChars(env, asrPath, NULL) : NULL;
    const char *vad = vadPath != NULL ? (*env)->GetStringUTFChars(env, vadPath, NULL) : NULL;
    tinyasr_models *m = NULL;
    char err[256] = {0};
    if (asr != NULL && vad != NULL) {
        m = tinyasr_load_file(asr, vad, err, sizeof(err));
        if (m == NULL) {
            __android_log_print(ANDROID_LOG_ERROR, "Dictation", "tinyasr_load_file: %s", err);
        } else {
            init_cores();
            tinyasr_set_threads(m, (uint32_t) threads); // before any session or file of m runs
            if (paraPath != NULL) {
                const char *para = (*env)->GetStringUTFChars(env, paraPath, NULL);
                if (para == NULL || !tinyasr_set_para_file(m, para, err, sizeof(err))) {
                    __android_log_print(ANDROID_LOG_ERROR, "Dictation", "tinyasr_set_para_file: %s", para == NULL ? "unreadable" : err);
                    tinyasr_free(m);
                    m = NULL;
                }
                if (para != NULL) (*env)->ReleaseStringUTFChars(env, paraPath, para);
            }
            __android_log_print(ANDROID_LOG_DEBUG, "Dictation", "tinyasr: %d thread(s), pinned to %d of %d cores", threads, pin_cores, all_cores);
        }
    }
    if (asr != NULL) (*env)->ReleaseStringUTFChars(env, asrPath, asr);
    if (vad != NULL) (*env)->ReleaseStringUTFChars(env, vadPath, vad);
    return (jlong) (intptr_t) m;
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeFree(JNIEnv *env, jclass clazz, jlong models) {
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

/** The library's version (its API and the model files it reads): what the server's model list is asked for. */
JNIEXPORT jint Java_org_telegram_ui_Dictation_DictationAsr_nativeVersion(JNIEnv *env, jclass clazz) {
    return (jint) tinyasr_version();
}

/** The models' language codes, in the file's order (tinyasr 3: the file names them, "uz-Latn", "uz-Cyrl"…). */
JNIEXPORT jobjectArray Java_org_telegram_ui_Dictation_DictationAsr_nativeLangs(JNIEnv *env, jclass clazz, jlong models) {
    const tinyasr_models *m = (const tinyasr_models *) (intptr_t) models;
    const uint32_t n = tinyasr_lang_count(m);
    jobjectArray out = (*env)->NewObjectArray(env, (jsize) n, (*env)->FindClass(env, "java/lang/String"), NULL);
    if (out == NULL) return NULL;
    for (uint32_t i = 0; i < n; i++) {
        const char *code = tinyasr_lang(m, i);
        if (code == NULL) continue;
        jstring s = (*env)->NewStringUTF(env, code);
        (*env)->SetObjectArrayElement(env, out, (jsize) i, s);
        (*env)->DeleteLocalRef(env, s);
    }
    return out;
}

JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionNew(JNIEnv *env, jclass clazz, jlong models, jstring langs, jstring startLang, jint beam, jboolean lowCpu) {
    const char *l = langs != NULL ? (*env)->GetStringUTFChars(env, langs, NULL) : NULL;
    const char *sl = startLang != NULL ? (*env)->GetStringUTFChars(env, startLang, NULL) : NULL;
    tinyasr_session *s = tinyasr_session_new((const tinyasr_models *) (intptr_t) models, l, sl, monotonic, (uint32_t) beam, lowCpu ? 1 : 0);
    if (l != NULL) (*env)->ReleaseStringUTFChars(env, langs, l);
    if (sl != NULL) (*env)->ReleaseStringUTFChars(env, startLang, sl);
    return (jlong) (intptr_t) s;
}

/** 16 kHz mono PCM16 little-endian [offset, offset + length) of {@code pcm} → the events, JSON. */
JNIEXPORT jstring Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionPush(JNIEnv *env, jclass clazz, jlong session, jbyteArray pcm, jint offset, jint length) {
    const size_t n = (size_t) length / 2;
    float *audio = (float *) malloc(n * sizeof(float) + 1);
    if (audio == NULL) {
        return NULL;
    }
    jbyte *bytes = (*env)->GetByteArrayElements(env, pcm, NULL);
    const uint8_t *p = (const uint8_t *) bytes + offset;
    for (size_t i = 0; i < n; i++) {
        audio[i] = (int16_t) (p[i * 2] | (p[i * 2 + 1] << 8)) / 32768.0f;
    }
    (*env)->ReleaseByteArrayElements(env, pcm, bytes, JNI_ABORT);
    const char *events = tinyasr_session_push((tinyasr_session *) (intptr_t) session, audio, n);
    free(audio);
    return events != NULL ? (*env)->NewStringUTF(env, events) : NULL;
}

JNIEXPORT jstring Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionFinish(JNIEnv *env, jclass clazz, jlong session) {
    const char *events = tinyasr_session_finish((tinyasr_session *) (intptr_t) session);
    return events != NULL ? (*env)->NewStringUTF(env, events) : NULL;
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionSetContext(JNIEnv *env, jclass clazz, jlong session, jstring title, jstring description, jstring caption, jfloat score) {
    if (session == 0) return;
    const char *t = title != NULL ? (*env)->GetStringUTFChars(env, title, NULL) : NULL;
    const char *d = description != NULL ? (*env)->GetStringUTFChars(env, description, NULL) : NULL;
    const char *c = caption != NULL ? (*env)->GetStringUTFChars(env, caption, NULL) : NULL;
    tinyasr_session_set_context((tinyasr_session *) (intptr_t) session, t, d, c, (float) score);
    if (t != NULL) (*env)->ReleaseStringUTFChars(env, title, t);
    if (d != NULL) (*env)->ReleaseStringUTFChars(env, description, d);
    if (c != NULL) (*env)->ReleaseStringUTFChars(env, caption, c);
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionFree(JNIEnv *env, jclass clazz, jlong session) {
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

/** Incremental .ogg (Opus) → 16 kHz mono float stream. Reads the compressed file into memory once and uses
 *  op_open_memory to avoid 32-bit Android ftello/off_t OP_EINVAL (-131) failures, then decodes PCM on demand
 *  in small chunks so transcription starts after the first few seconds and never allocates a full-file PCM buffer.
 *  err[0]: op_open_memory error (< 0), or 1=malloc, 5=GetStringUTFChars, 6=fopen/fread; err[1]: errno; err[2]: 0. */
typedef struct {
    unsigned char *file_buf;
    OggOpusFile *of;
    float acc;
    int phase;
    float raw[5760 * 2];
    int raw_pos;
    int raw_len;
    int eof;
} OpusStream;

JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeDecodeOpen(JNIEnv *env, jclass clazz, jstring oggPath, jintArray errOut) {
    jint err[3] = {0, 0, 0};
    const char *path = oggPath != NULL ? (*env)->GetStringUTFChars(env, oggPath, NULL) : NULL;
    if (path == NULL) {
        err[0] = 5;
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    errno = 0;
    FILE *f = fopen(path, "rb");
    if (f == NULL) {
        err[0] = 6;
        err[1] = errno;
        __android_log_print(ANDROID_LOG_ERROR, "Dictation", "fopen %s failed (errno %d)", path, err[1]);
        (*env)->ReleaseStringUTFChars(env, oggPath, path);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    fseek(f, 0, SEEK_END);
    const long file_len = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (file_len <= 0) {
        err[0] = 6;
        err[1] = errno;
        fclose(f);
        (*env)->ReleaseStringUTFChars(env, oggPath, path);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    unsigned char *file_buf = (unsigned char *) malloc((size_t) file_len);
    if (file_buf == NULL) {
        err[0] = 1;
        err[1] = errno;
        fclose(f);
        (*env)->ReleaseStringUTFChars(env, oggPath, path);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    if (fread(file_buf, 1, (size_t) file_len, f) != (size_t) file_len) {
        err[0] = 6;
        err[1] = errno;
        free(file_buf);
        fclose(f);
        (*env)->ReleaseStringUTFChars(env, oggPath, path);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    fclose(f);
    int error = 0;
    OggOpusFile *of = op_open_memory(file_buf, (size_t) file_len, &error);
    if (of == NULL) {
        err[0] = error != 0 ? error : -1;
        err[1] = errno;
        __android_log_print(ANDROID_LOG_ERROR, "Dictation", "op_open_memory %s (%ld B): %d (errno %d)", path, file_len, err[0], err[1]);
        free(file_buf);
        (*env)->ReleaseStringUTFChars(env, oggPath, path);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    (*env)->ReleaseStringUTFChars(env, oggPath, path);
    OpusStream *s = (OpusStream *) calloc(1, sizeof(OpusStream));
    if (s == NULL) {
        err[0] = 1;
        err[1] = errno;
        op_free(of);
        free(file_buf);
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return 0;
    }
    s->file_buf = file_buf;
    s->of = of;
    if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
    return (jlong) (intptr_t) s;
}

/** Reads up to {@code maxLen} 16 kHz mono floats into {@code dst[offset..]}; returns samples read (0 on EOF, -1 on error). */
JNIEXPORT jint Java_org_telegram_ui_Dictation_DictationAsr_nativeDecodeRead(JNIEnv *env, jclass clazz, jlong handle, jfloatArray dst, jint offset, jint maxLen) {
    OpusStream *s = (OpusStream *) (intptr_t) handle;
    if (s == NULL || dst == NULL || maxLen <= 0) return 0;
    if (s->eof && s->raw_pos >= s->raw_len) return 0;
    float *out = (float *) malloc((size_t) maxLen * sizeof(float));
    if (out == NULL) return -1;
    int count = 0;
    while (count < maxLen) {
        if (s->raw_pos >= s->raw_len) {
            if (s->eof) break;
            const int r = op_read_float_stereo(s->of, s->raw, 5760 * 2);
            if (r <= 0) {
                s->eof = 1;
                break;
            }
            s->raw_pos = 0;
            s->raw_len = r;
        }
        while (s->raw_pos < s->raw_len && count < maxLen) {
            const int i = s->raw_pos++;
            // 48 → 16 kHz: the mean of every 3 samples (a box filter before the decimation; speech is far below 8 kHz)
            s->acc += (s->raw[i * 2] + s->raw[i * 2 + 1]) * .5f;
            if (++s->phase == 3) {
                out[count++] = s->acc / 3.0f;
                s->acc = 0;
                s->phase = 0;
            }
        }
    }
    if (count > 0) {
        (*env)->SetFloatArrayRegion(env, dst, offset, (jsize) count, out);
    }
    free(out);
    return (jint) count;
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeDecodeClose(JNIEnv *env, jclass clazz, jlong handle) {
    OpusStream *s = (OpusStream *) (intptr_t) handle;
    if (s == NULL) return;
    if (s->of != NULL) op_free(s->of);
    free(s->file_buf);
    free(s);
}

JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeFileNew(JNIEnv *env, jclass clazz, jlong models, jstring langs, jint beam) {
    const char *l = langs != NULL ? (*env)->GetStringUTFChars(env, langs, NULL) : NULL;
    tinyasr_file *f = tinyasr_file_new((const tinyasr_models *) (intptr_t) models, l, (uint32_t) beam);
    if (l != NULL) (*env)->ReleaseStringUTFChars(env, langs, l);
    return (jlong) (intptr_t) f;
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeFileSetContext(JNIEnv *env, jclass clazz, jlong file, jstring title, jstring description, jstring caption, jfloat score) {
    if (file == 0) return;
    const char *t = title != NULL ? (*env)->GetStringUTFChars(env, title, NULL) : NULL;
    const char *d = description != NULL ? (*env)->GetStringUTFChars(env, description, NULL) : NULL;
    const char *c = caption != NULL ? (*env)->GetStringUTFChars(env, caption, NULL) : NULL;
    tinyasr_file_set_context((tinyasr_file *) (intptr_t) file, t, d, c, (float) score);
    if (t != NULL) (*env)->ReleaseStringUTFChars(env, title, t);
    if (d != NULL) (*env)->ReleaseStringUTFChars(env, description, d);
    if (c != NULL) (*env)->ReleaseStringUTFChars(env, caption, c);
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeFilePush(JNIEnv *env, jclass clazz, jlong file, jfloatArray pcm, jint offset, jint length) {
    if (file == 0 || pcm == NULL || length <= 0) return;
    float *buf = (float *) malloc((size_t) length * sizeof(float));
    if (buf == NULL) return;
    (*env)->GetFloatArrayRegion(env, pcm, offset, length, buf);
    tinyasr_file_push((tinyasr_file *) (intptr_t) file, buf, (size_t) length);
    free(buf);
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeFileFinish(JNIEnv *env, jclass clazz, jlong file) {
    tinyasr_file_finish((tinyasr_file *) (intptr_t) file);
}

JNIEXPORT jstring Java_org_telegram_ui_Dictation_DictationAsr_nativeFileNext(JNIEnv *env, jclass clazz, jlong file) {
    const char *words = tinyasr_file_next((tinyasr_file *) (intptr_t) file);
    return words != NULL ? (*env)->NewStringUTF(env, words) : NULL;
}

JNIEXPORT jstring Java_org_telegram_ui_Dictation_DictationAsr_nativeFileLang(JNIEnv *env, jclass clazz, jlong file) {
    return (*env)->NewStringUTF(env, tinyasr_file_lang((const tinyasr_file *) (intptr_t) file));
}

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeFileFree(JNIEnv *env, jclass clazz, jlong file) {
    tinyasr_file_free((tinyasr_file *) (intptr_t) file);
}
