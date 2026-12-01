// What the client process needs of the widget engine's code, compiled into the client library (libtmessages) so the
// client never loads libtwidget.so: that library, the JavaScript engine and the renderer, is mapped only into the isolated engine
// process (WidgetEngineService) and the debug runners' in-process engine. Two pieces, neither of which reads widget
// code: widget-sandbox's gesture policy (gesture_policy.cpp) and twidget's CPU filter pass (core/src/filters.cpp);
// and the file gate's stat (WidgetFileGate), for the engine process, which looks at no path itself.
// Java: org.telegram.utils.twidget.WidgetClientNative, resolved by name (Java_* is exported, exports.map).
#include "filters.h"
#include "twidget/gesture_policy.h"

#include <android/bitmap.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/stat.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <unistd.h>
#include <cerrno>

#include <cstdint>
#include <optional>
#include <vector>

// widget-sandbox's gesture policy (twidget/gesture_policy.h) for the chat's recognizers over a widget
// (WidgetGestureArbiter): one arbiter per player, on the UI thread. A verdict crosses as bits: owner (0-1),
// gesture (2-4), cancel (5), the bubble's action + 1 (6-8), the widget's event + 1 (9-10), edge (11); -1 for
// no press.
namespace {
jint verdictBits(const twidget::GestureVerdict &v) {
    return jint(int(v.owner) | int(v.gesture) << 2 | (v.cancel ? 1 : 0) << 5 | (v.action ? int(*v.action) + 1 : 0) << 6 |
                (v.event ? int(*v.event) + 1 : 0) << 9 | (v.edge ? 1 : 0) << 11);
}
jint verdictBits(const std::optional<twidget::GestureVerdict> &v) { return v ? verdictBits(*v) : -1; }
twidget::GestureArbiter *arbiterOf(jlong h) { return reinterpret_cast<twidget::GestureArbiter *>(h); }

// A C++ exception that leaves a JNI function ends the process (std::terminate): this is the client's own, and what
// throws here is an allocation, whose size a display list from the engine may have chosen. `body`'s result, or
// `failed` when it threw.
template <class T, class Body> T guarded(T failed, Body body) noexcept {
    try {
        return body();
    } catch (...) {
        return failed;
    }
}
template <class Body> void guarded(Body body) noexcept {
    try {
        body();
    } catch (...) {
    }
}

// The most pixels the CPU pass takes: it works in three float copies of the bitmap, 48 bytes a pixel. The painter
// sends at most half of this (WidgetSandboxPainter MAX_CPU_FILTER_PIXELS, with rounding to spare).
constexpr uint64_t kMaxFilterPixels = 8u * 1024 * 1024;
} // namespace

extern "C" JNIEXPORT jlong JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterCreate(JNIEnv *, jclass) {
    return guarded(jlong(0), [] { return reinterpret_cast<jlong>(new twidget::GestureArbiter()); });
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterDestroy(JNIEnv *, jclass,
                                                                                                    jlong h) {
    delete arbiterOf(h);
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterDown(
    JNIEnv *, jclass, jlong h, jdouble t, jdouble x, jdouble y, jboolean claimX, jboolean claimY, jboolean hold,
    jboolean mouse, jint button) {
    if (!h)
        return -1;
    twidget::WidgetGestureClaim claim;
    claim.x = claimX;
    claim.y = claimY;
    claim.hold = hold;
    return guarded(jint(-1), [&] {
        return verdictBits(arbiterOf(h)->down(t, x, y, claim, mouse ? twidget::PointerKind::Mouse : twidget::PointerKind::Touch, button));
    });
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterMove(JNIEnv *, jclass,
                                                                                                 jlong h, jdouble t,
                                                                                                 jdouble x, jdouble y) {
    if (!h)
        return -1;
    return guarded(jint(-1), [&] { return verdictBits(arbiterOf(h)->move(t, x, y)); });
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterTick(JNIEnv *, jclass,
                                                                                                 jlong h, jdouble t) {
    if (!h)
        return -1;
    return guarded(jint(-1), [&] { return verdictBits(arbiterOf(h)->tick(t)); });
}
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterUp(JNIEnv *, jclass,
                                                                                               jlong h, jdouble t,
                                                                                               jdouble x, jdouble y) {
    if (!h)
        return -1;
    return guarded(jint(-1), [&] { return verdictBits(arbiterOf(h)->up(t, x, y)); });
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterCancel(JNIEnv *, jclass,
                                                                                                   jlong h) {
    if (!h)
        return;
    guarded([&] { arbiterOf(h)->cancel(); });
}
extern "C" JNIEXPORT jdouble JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_arbiterHoldDeadline(JNIEnv *,
                                                                                                           jclass,
                                                                                                           jlong h) {
    if (!h)
        return -1;
    return guarded(jdouble(-1), [&]() -> jdouble {
        auto deadline = arbiterOf(h)->holdDeadline();
        return deadline ? *deadline : -1;
    });
}

// CSS filters where RenderEffect is missing (before API 31) or the canvas is a bitmap's: a FilterPush's filters
// (display_list.h's Filter: kind, amount, x, y, ARGB, as parallel arrays of one length) over an ARGB_8888 bitmap's
// premultiplied pixels, in place. `scale`: the bitmap's px per CSS px.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetClientNative_filterPixels(
    JNIEnv *e, jclass, jobject bitmap, jintArray kinds, jfloatArray amounts, jfloatArray xs, jfloatArray ys,
    jintArray colors, jfloat scale) {
    if (!bitmap || !kinds || !amounts || !xs || !ys || !colors)
        return;
    jsize n = e->GetArrayLength(kinds);
    // No more steps than a display list's filter has (WidgetDisplayList MAX_FILTERS).
    if (n <= 0 || n > 64 || e->GetArrayLength(amounts) != n || e->GetArrayLength(xs) != n ||
        e->GetArrayLength(ys) != n || e->GetArrayLength(colors) != n)
        return;
    twlite::Filters steps;
    bool read = guarded(false, [&] {
        std::vector<jint> kind(n), color(n);
        std::vector<jfloat> amount(n), x(n), y(n);
        e->GetIntArrayRegion(kinds, 0, n, kind.data());
        e->GetIntArrayRegion(colors, 0, n, color.data());
        e->GetFloatArrayRegion(amounts, 0, n, amount.data());
        e->GetFloatArrayRegion(xs, 0, n, x.data());
        e->GetFloatArrayRegion(ys, 0, n, y.data());
        for (jsize k = 0; k < n; k++) {
            if (kind[k] < 0 || kind[k] > int(twlite::Filter::DropShadow))
                continue;
            twlite::Filter step;
            step.kind = twlite::Filter::Kind(kind[k]);
            step.amount = amount[k];
            step.x = x[k];
            step.y = y[k];
            auto argb = uint32_t(color[k]);
            step.color = twlite::Color{uint8_t(argb >> 16), uint8_t(argb >> 8), uint8_t(argb), uint8_t(argb >> 24)};
            steps.push_back(step);
        }
        return true;
    });
    AndroidBitmapInfo info;
    void *pixels = nullptr;
    if (!read || steps.empty() || AndroidBitmap_getInfo(e, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || uint64_t(info.width) * info.height > kMaxFilterPixels)
        return;
    if (AndroidBitmap_lockPixels(e, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS)
        return;
    // Out of memory in the pass leaves the pixels as they were (it writes them back at its end): the content is
    // drawn unfiltered, and the lock is given back either way.
    guarded([&] {
        twlite::filter_pixels(static_cast<uint8_t *>(pixels), int(info.width), int(info.height), info.stride, false,
                              steps, scale);
    });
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
