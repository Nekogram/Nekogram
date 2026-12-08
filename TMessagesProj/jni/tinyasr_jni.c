// [DICTATION] JNI for tinyasr (speech recognition, with tinypar's paragraphs): org.telegram.ui.Dictation.DictationAsr
#define _GNU_SOURCE
#include <errno.h>
#include <jni.h>
#include <android/log.h>
#include <pthread.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>
#include "tinyasr.h"
#include "opusfile.h"

static uint8_t *read_file(JNIEnv *env, jstring path, size_t *len) {
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    FILE *f = fopen(p, "rb");
    (*env)->ReleaseStringUTFChars(env, path, p);
    if (f == NULL) {
        return NULL;
    }
    fseek(f, 0, SEEK_END);
    const long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    uint8_t *buf = n > 0 ? (uint8_t *) malloc((size_t) n) : NULL;
    if (buf != NULL && fread(buf, 1, (size_t) n, f) != (size_t) n) {
        free(buf);
        buf = NULL;
    }
    fclose(f);
    *len = (size_t) n;
    return buf;
}

static double monotonic(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (double) t.tv_sec + (double) t.tv_nsec / 1e9;
}

#define MAX_THREADS 4

static cpu_set_t pin_set;
static int pin_cores, all_cores, threads = 1;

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

/** The recognizer (.tzf) and the VAD (.onnx) files → models, 0 on failure (the reason in the log). paraPath: tinypar's
 *  paragraph model (.tpar, tinyasr 8) bound to them, or null; when it can't be read or bound: 0 too (DictationAsr keeps
 *  a copy with tinypar for voice messages alone, and without it that copy has no use). */
JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeLoad(JNIEnv *env, jclass clazz, jstring asrPath, jstring vadPath, jstring paraPath) {
    size_t asr_len = 0, vad_len = 0;
    uint8_t *asr = read_file(env, asrPath, &asr_len);
    uint8_t *vad = read_file(env, vadPath, &vad_len);
    tinyasr_models *m = NULL;
    char err[256] = {0};
    if (asr != NULL && vad != NULL) {
        m = tinyasr_load(asr, asr_len, vad, vad_len, err, sizeof(err));
        if (m == NULL) {
            __android_log_print(ANDROID_LOG_ERROR, "Dictation", "tinyasr_load: %s", err);
        } else {
            init_cores();
            tinyasr_set_threads(m, (uint32_t) threads); // before any session or file of m runs
            if (paraPath != NULL) {
                size_t para_len = 0;
                uint8_t *para = read_file(env, paraPath, &para_len);
                if (para == NULL || !tinyasr_set_para(m, para, para_len, err, sizeof(err))) {
                    __android_log_print(ANDROID_LOG_ERROR, "Dictation", "tinyasr_set_para: %s", para == NULL ? "unreadable" : err);
                    tinyasr_free(m);
                    m = NULL;
                }
                free(para); // copied by the library
            }
            __android_log_print(ANDROID_LOG_DEBUG, "Dictation", "tinyasr: %d thread(s), pinned to %d of %d cores", threads, pin_cores, all_cores);
        }
    }
    free(asr);
    free(vad);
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

JNIEXPORT void Java_org_telegram_ui_Dictation_DictationAsr_nativeSessionFree(JNIEnv *env, jclass clazz, jlong session) {
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

/** The most samples decoded from one file: 300 MB of floats (DictationAsr.LOCAL_TRANSCRIPTION_MAX_BYTES, ~82 min). */
#define DECODE_MAX_SAMPLES ((size_t) 300 * 1024 * 1024 / sizeof(float))

/** An .ogg (Opus) file → 16 kHz mono floats (malloc'ed, *n samples), NULL when it can't be read or is too long.
 *  Reads into memory first and uses op_open_memory to avoid 32-bit Android ftello/off_t OP_EINVAL (-131) failures.
 *  err[0]: op_open_memory error (< 0), or 1=malloc, 2=too_long, 3=realloc, 4=NewFloatArray, 6=fopen/fread; err[1]: errno; err[2]: last op_read r. */
static float *decode_opus(const char *path, size_t *n, int err[3]) {
    int error = 0;
    errno = 0;
    FILE *f = fopen(path, "rb");
    if (f == NULL) {
        err[0] = 6;
        err[1] = errno;
        __android_log_print(ANDROID_LOG_ERROR, "Dictation", "fopen %s failed (errno %d)", path, err[1]);
        return NULL;
    }
    fseek(f, 0, SEEK_END);
    const long file_len = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (file_len <= 0) {
        err[0] = 6;
        err[1] = errno;
        fclose(f);
        return NULL;
    }
    unsigned char *file_buf = (unsigned char *) malloc((size_t) file_len);
    if (file_buf == NULL) {
        err[0] = 1;
        err[1] = errno;
        fclose(f);
        return NULL;
    }
    if (fread(file_buf, 1, (size_t) file_len, f) != (size_t) file_len) {
        err[0] = 6;
        err[1] = errno;
        free(file_buf);
        fclose(f);
        return NULL;
    }
    fclose(f);
    OggOpusFile *of = op_open_memory(file_buf, (size_t) file_len, &error);
    if (of == NULL) {
        err[0] = error;
        err[1] = errno;
        __android_log_print(ANDROID_LOG_ERROR, "Dictation", "op_open_memory %s (%ld B): %d (errno %d)", path, file_len, error, err[1]);
        free(file_buf);
        return NULL;
    }
    size_t cap = 16000 * 10, len = 0;
    errno = 0;
    float *out = (float *) malloc(cap * sizeof(float));
    if (out == NULL) {
        err[0] = 1;
        err[1] = errno;
        op_free(of);
        free(file_buf);
        return NULL;
    }
    float buf[5760 * 2];
    float acc = 0;
    int phase = 0;
    while (out != NULL) {
        const int r = op_read_float_stereo(of, buf, 5760 * 2);
        err[2] = r;
        if (r <= 0) {
            break;
        }
        for (int i = 0; i < r; i++) {
            // 48 → 16 kHz: the mean of every 3 samples (a box filter before the decimation; speech is far below 8 kHz)
            acc += (buf[i * 2] + buf[i * 2 + 1]) * .5f;
            if (++phase == 3) {
                if (len == DECODE_MAX_SAMPLES) {
                    err[0] = 2;
                    free(out);
                    out = NULL;
                    break;
                }
                if (len == cap) {
                    cap = cap * 2 > DECODE_MAX_SAMPLES ? DECODE_MAX_SAMPLES : cap * 2;
                    errno = 0;
                    float *grown = (float *) realloc(out, cap * sizeof(float));
                    if (grown == NULL) {
                        err[0] = 3;
                        err[1] = errno;
                        free(out);
                        out = NULL;
                        break;
                    }
                    out = grown;
                }
                out[len++] = acc / 3.0f;
                acc = 0;
                phase = 0;
            }
        }
    }
    op_free(of);
    free(file_buf);
    *n = len;
    return out;
}

/** An .ogg (Opus) file → 16 kHz mono floats, null when it can't be read. */
JNIEXPORT jfloatArray Java_org_telegram_ui_Dictation_DictationAsr_nativeDecode(JNIEnv *env, jclass clazz, jstring oggPath, jintArray errOut) {
    jint err[3] = {0, 0, 0};
    const char *p = (*env)->GetStringUTFChars(env, oggPath, NULL);
    if (p == NULL) {
        err[0] = 5;
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return NULL;
    }
    size_t n = 0;
    float *pcm = decode_opus(p, &n, err);
    (*env)->ReleaseStringUTFChars(env, oggPath, p);
    if (pcm == NULL) {
        if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
        return NULL;
    }
    jfloatArray out = (*env)->NewFloatArray(env, (jsize) n);
    if (out != NULL) {
        (*env)->SetFloatArrayRegion(env, out, 0, (jsize) n, pcm);
    } else {
        err[0] = 4;
    }
    if (errOut != NULL) (*env)->SetIntArrayRegion(env, errOut, 0, 3, err);
    free(pcm);
    return out;
}

JNIEXPORT jlong Java_org_telegram_ui_Dictation_DictationAsr_nativeFileNew(JNIEnv *env, jclass clazz, jlong models, jfloatArray pcm, jstring langs, jint beam) {
    const jsize n = (*env)->GetArrayLength(env, pcm);
    jfloat *samples = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (samples == NULL) {
        return 0;
    }
    const char *l = langs != NULL ? (*env)->GetStringUTFChars(env, langs, NULL) : NULL;
    tinyasr_file *f = tinyasr_file_new((const tinyasr_models *) (intptr_t) models, samples, (size_t) n, l, (uint32_t) beam);
    if (l != NULL) (*env)->ReleaseStringUTFChars(env, langs, l);
    (*env)->ReleaseFloatArrayElements(env, pcm, samples, JNI_ABORT);
    return (jlong) (intptr_t) f;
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
