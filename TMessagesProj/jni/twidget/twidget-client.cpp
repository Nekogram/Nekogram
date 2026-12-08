// What the client process needs of the widget engine's code, so the client never loads libtwidget.so: that library,
// the JavaScript engine and the renderer, is mapped only into the isolated engine process (WidgetEngineService) and the
// debug runners' in-process engine. Two pieces, neither of which reads widget code: widget-sandbox's gesture policy and
// twidget's CPU filter pass, both in Rust (jni/twidget/client, in the client's libtgrust.a; twidget_client.h); and the
// file gate's stat (WidgetFileGate), for the engine process, which looks at no path itself. This file is the JNI.
// Java: org.telegram.utils.twidget.WidgetClientNative, resolved by name (Java_* is exported, exports.map).
#include "twidget_client.h"

#include <android/bitmap.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/stat.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <cerrno>

#include <cstdint>

namespace {
// The most pixels the CPU pass takes: it works in three float copies of the bitmap, 48 bytes a pixel. The painter
// sends at most half of this (WidgetSandboxPainter MAX_CPU_FILTER_PIXELS, with rounding to spare).
constexpr uint64_t kMaxFilterPixels = 8u * 1024 * 1024;
// No more steps than a display list's filter has (WidgetDisplayList MAX_FILTERS).
constexpr jsize kMaxFilterSteps = 64;
} // namespace

// The gesture arbiter for the chat's recognizers over a widget (WidgetGestureArbiter): one per player, on the UI
// thread, by its id; the verdict's bits as twidget_client.h has them.
extern "C" JNIEXPORT jlong JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterCreate(JNIEnv *, jclass) {
    return twc_arbiter_create();
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterDestroy(JNIEnv *, jclass,
                                                                                                    jlong h) {
    twc_arbiter_destroy(h);
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterDown(
    JNIEnv *, jclass, jlong h, jdouble t, jdouble x, jdouble y, jboolean claimX, jboolean claimY, jboolean hold,
    jboolean mouse, jint button) {
    return twc_arbiter_down(h, t, x, y, claimX, claimY, hold, mouse, button);
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterMove(JNIEnv *, jclass,
                                                                                                 jlong h, jdouble t,
                                                                                                 jdouble x, jdouble y) {
    return twc_arbiter_move(h, t, x, y);
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterTick(JNIEnv *, jclass,
                                                                                                 jlong h, jdouble t) {
    return twc_arbiter_tick(h, t);
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterUp(JNIEnv *, jclass,
                                                                                               jlong h, jdouble t,
                                                                                               jdouble x, jdouble y) {
    return twc_arbiter_up(h, t, x, y);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterCancel(JNIEnv *, jclass,
                                                                                                   jlong h) {
    twc_arbiter_cancel(h);
}
extern "C" JNIEXPORT jdouble JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterHoldDeadline(JNIEnv *,
                                                                                                           jclass,
                                                                                                           jlong h) {
    return twc_arbiter_hold_deadline(h);
}

// CSS filters where RenderEffect is missing (before API 31) or the canvas is a bitmap's: a FilterPush's filters
// (kind, amount, x, y, ARGB as parallel arrays of one length) over an ARGB_8888 bitmap's premultiplied pixels, in
// place. `scale`: the bitmap's px per CSS px. Out of memory for the pass leaves the pixels as they were: the content
// is drawn unfiltered.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_filterPixels(
    JNIEnv *e, jclass, jobject bitmap, jintArray kinds, jfloatArray amounts, jfloatArray xs, jfloatArray ys,
    jintArray colors, jfloat scale) {
    if (!bitmap || !kinds || !amounts || !xs || !ys || !colors)
        return;
    jsize n = e->GetArrayLength(kinds);
    if (n <= 0 || n > kMaxFilterSteps || e->GetArrayLength(amounts) != n || e->GetArrayLength(xs) != n ||
        e->GetArrayLength(ys) != n || e->GetArrayLength(colors) != n)
        return;
    jint kind[kMaxFilterSteps], color[kMaxFilterSteps];
    jfloat amount[kMaxFilterSteps], x[kMaxFilterSteps], y[kMaxFilterSteps];
    e->GetIntArrayRegion(kinds, 0, n, kind);
    e->GetIntArrayRegion(colors, 0, n, color);
    e->GetFloatArrayRegion(amounts, 0, n, amount);
    e->GetFloatArrayRegion(xs, 0, n, x);
    e->GetFloatArrayRegion(ys, 0, n, y);
    AndroidBitmapInfo info;
    void *pixels = nullptr;
    if (AndroidBitmap_getInfo(e, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || uint64_t(info.width) * info.height > kMaxFilterPixels)
        return;
    if (AndroidBitmap_lockPixels(e, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS)
        return;
    twc_filter_pixels(static_cast<uint8_t *>(pixels), int32_t(info.width), int32_t(info.height), info.stride, kind,
                      amount, x, y, color, size_t(n), scale);
    AndroidBitmap_unlockPixels(e, bitmap);
}

// WidgetFileGate: the status of a file it allows, as the engine's call wants it (kind 0: the struct of newfstatat, or
// fstatat64 on a 32-bit ABI, which is bionic's struct stat; 1: statx's). The engine process is this app's, the same
// ABI. Null and `error[0]` set when the call fails.
extern "C" JNIEXPORT jbyteArray JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_statPath(JNIEnv *env, jclass,
        jstring path, jint kind, jint flags, jint mask, jintArray error) {
    const char *chars = env->GetStringUTFChars(path, nullptr);
    if (!chars) return nullptr;
    // Only the flag that says not to follow the last link; the gate has resolved the path.
    int at = flags & AT_SYMLINK_NOFOLLOW;
    union {
        struct stat st;
        struct statx sx;
    } out = {};
    long result;
    size_t size;
    if (kind == 1) {
        result = syscall(__NR_statx, AT_FDCWD, chars, at, static_cast<unsigned>(mask), &out.sx);
        size = sizeof(out.sx);
    } else {
        result = fstatat(AT_FDCWD, chars, &out.st, at);
        size = sizeof(out.st);
    }
    int failure = result != 0 ? errno : 0;
    env->ReleaseStringUTFChars(path, chars);
    if (failure) {
        jint code = failure;
        env->SetIntArrayRegion(error, 0, 1, &code);
        return nullptr;
    }
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(size));
    if (bytes) env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(size), reinterpret_cast<const jbyte *>(&out));
    return bytes;
}
