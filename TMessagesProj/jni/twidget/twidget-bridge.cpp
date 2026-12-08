// Android binding only: JNI. The widget's engine end (widget-sandbox's hosted runtime: the sandbox engine on Nova, the
// trusted validator, the served host's glue; twidget's renderer) is the Rust library behind twidget_rust.h
// (jni/twidget/rust). This file hands it Java's bytes and answers its callbacks from Java (WidgetSandboxBackend), and
// gives it the OS's clocks, time zone and CSPRNG.
#include "twidget-bridge.h"
#include "twidget_rust.h"
#include <atomic>
#include <cstring>
#include <ctime>
#include <jni.h>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <unordered_map>
#ifdef __ANDROID__
#include <android/log.h>
#include <sys/resource.h>
#include <unistd.h>
#endif
#include <stdlib.h>

namespace {
// Debug: the attack runner (WidgetAttackRunner) hears of every URL that could reach the network (signal 10).
std::atomic<bool> attackScan{false};

JavaVM *vm = nullptr;

struct ThreadEnv {
    JNIEnv *env = nullptr;
    bool attached = false;
    ThreadEnv() {
        if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
#ifdef __ANDROID__
            attached = vm->AttachCurrentThread(&env, nullptr) == JNI_OK;
#else
            attached = vm->AttachCurrentThread(reinterpret_cast<void **>(&env), nullptr) == JNI_OK;
#endif
        }
    }
    ~ThreadEnv() {
        if (attached)
            vm->DetachCurrentThread();
    }
};
JNIEnv *env() {
    thread_local ThreadEnv thread;
    return thread.env;
}

std::string bytes(JNIEnv *e, jbyteArray value) {
    if (!value)
        return {};
    std::string result(e->GetArrayLength(value), '\0');
    e->GetByteArrayRegion(value, 0, result.size(), reinterpret_cast<jbyte *>(result.data()));
    return result;
}
jbyteArray bytes(JNIEnv *e, const uint8_t *data, size_t size) {
    jbyteArray result = e->NewByteArray(jsize(size));
    if (result && size)
        e->SetByteArrayRegion(result, 0, jsize(size), reinterpret_cast<const jbyte *>(data));
    return result;
}
jbyteArray bytes(JNIEnv *e, const std::string &value) {
    return bytes(e, reinterpret_cast<const uint8_t *>(value.data()), value.size());
}
TwsBytes view(const std::string &value) { return TwsBytes{reinterpret_cast<const uint8_t *>(value.data()), value.size()}; }
void check(JNIEnv *e) {
    if (!e->ExceptionCheck())
        return;
    e->ExceptionDescribe();
    e->ExceptionClear();
    throw std::runtime_error("Android widget callback failed");
}
// A callback's body: a Java exception (or any C++ one) becomes the failed answer and is logged; it must not unwind
// into Rust.
template <class T, class F> T guarded(T failed, F body) {
    try {
        return body();
    } catch (const std::exception &error) {
#ifdef __ANDROID__
        __android_log_print(ANDROID_LOG_WARN, "WidgetSandbox", "widget callback failed: %s", error.what());
#endif
    } catch (...) {
    }
    return failed;
}
TwsSink stringSink(std::string &into) {
    return TwsSink{&into, [](void *ctx, const uint8_t *data, size_t size) {
                       static_cast<std::string *>(ctx)->append(reinterpret_cast<const char *>(data), size);
                   }};
}

// One session's Java side (WidgetSandboxBackend): the renderer's fonts, text widths, data: images and canvas bitmaps,
// and the session's signals, frame clock, frames and Intl. Owned by the Rust session through its TwsHost context,
// freed when it releases it.
class AndroidBackend final {
  public:
    AndroidBackend(JNIEnv *e, jobject value) : object_(e->NewGlobalRef(value)) {
        jclass type = e->GetObjectClass(value);
        font_ = e->GetMethodID(type, "createFont", "([BFIZ[B)[F");
        delete_ = e->GetMethodID(type, "deleteFont", "(I)V");
        width_ = e->GetMethodID(type, "textWidth", "(I[B)F");
        image_ = e->GetMethodID(type, "loadImage", "(I[B)[F");
        record_ = e->GetMethodID(type, "record", "([B[BDIIFFII)V");
        signal_ = e->GetMethodID(type, "signal", "(I[B)V");
        state_ = e->GetMethodID(type, "state", "(IF)V");
        intl_ = e->GetMethodID(type, "formatIntl", "([B)[B");
        canvas_run_ = e->GetMethodID(type, "canvasRun", "(III[I)V");
        canvas_read_ = e->GetMethodID(type, "canvasRead", "(IIIII)[B");
        canvas_release_ = e->GetMethodID(type, "canvasRelease", "(I)V");
        layer_ = e->GetMethodID(type, "recordLayer", "(II[B)V");
        text_ = e->GetMethodID(type, "selectableText", "([B)V");
        e->DeleteLocalRef(type);
        check(e);
    }
    ~AndroidBackend() { env()->DeleteGlobalRef(object_); }
#ifdef WIDGET_SANDBOX_TESTING
    jobject test_object(JNIEnv *e) { return e->NewLocalRef(object_); }
#endif

    // The table the Rust session calls, `holder` (a heap shared_ptr to this backend) its context.
    static TwsHost table(std::shared_ptr<AndroidBackend> *holder) {
        TwsHost t{};
        t.ctx = holder;
        t.renderer.create_font = [](void *ctx, const uint8_t *families, size_t families_size, float size, int32_t weight,
                                    int32_t italic, const uint8_t *features, size_t features_size, float *out) -> int32_t {
            return guarded(0, [&] {
                return of(ctx).create_font(std::string(reinterpret_cast<const char *>(families), families_size), size,
                                           weight, italic != 0,
                                           std::string(reinterpret_cast<const char *>(features), features_size), out);
            });
        };
        t.renderer.delete_font = [](void *ctx, int32_t font) { of(ctx).delete_font(font); };
        t.renderer.text_width = [](void *ctx, int32_t font, const uint8_t *text, size_t size) -> float {
            return guarded(0.f, [&] { return of(ctx).text_width(font, std::string(reinterpret_cast<const char *>(text), size)); });
        };
        t.renderer.load_image = [](void *ctx, int32_t id, const uint8_t *url, size_t size, float *w, float *h) -> int32_t {
            return guarded(0, [&] {
                return int32_t(of(ctx).load_image(id, std::string(reinterpret_cast<const char *>(url), size), *w, *h));
            });
        };
        t.renderer.canvas_run = [](void *ctx, int32_t id, int32_t w, int32_t h, const uint8_t *words, size_t size) {
            guarded(0, [&] {
                of(ctx).canvas_run(id, w, h, words, size);
                return 0;
            });
        };
        t.renderer.canvas_read = [](void *ctx, int32_t id, int32_t x, int32_t y, int32_t w, int32_t h, uint8_t *out) -> int32_t {
            return guarded(0, [&] { return int32_t(of(ctx).canvas_read(id, x, y, w, h, out)); });
        };
        t.renderer.canvas_release = [](void *ctx, int32_t id) { of(ctx).canvas_release(id); };
        t.signal = [](void *ctx, int32_t kind, const uint8_t *data, size_t size) {
            guarded(0, [&] {
                of(ctx).signal(kind, data, size);
                return 0;
            });
        };
        t.state = [](void *ctx, int32_t bits, float delay) {
            guarded(0, [&] {
                of(ctx).state(bits, delay);
                return 0;
            });
        };
        t.layer = [](void *ctx, int32_t index, int32_t version, const uint8_t *data, size_t size) {
            guarded(0, [&] {
                of(ctx).layer(index, version, data, size);
                return 0;
            });
        };
        t.selectable_text = [](void *ctx, const uint8_t *data, size_t size) {
            guarded(0, [&] {
                of(ctx).selectable_text(data, size);
                return 0;
            });
        };
        t.record = [](void *ctx, const uint8_t *list, size_t list_size, const uint8_t *composition, size_t composition_size,
                      double clock, int32_t width, int32_t height, float dpr, double parse_ms, int32_t passes, int32_t builds) {
            guarded(0, [&] {
                of(ctx).record(list, list_size, composition, composition_size, clock, width, height, dpr, parse_ms, passes,
                               builds);
                return 0;
            });
        };
        t.intl = [](void *ctx, const uint8_t *request, size_t size, TwsSink answer) {
            guarded(0, [&] {
                std::string value = of(ctx).intl(request, size);
                if (!value.empty() && answer.put)
                    answer.put(answer.ctx, reinterpret_cast<const uint8_t *>(value.data()), value.size());
                return 0;
            });
        };
        t.release = [](void *ctx) { delete static_cast<std::shared_ptr<AndroidBackend> *>(ctx); };
        return t;
    }

  private:
    static AndroidBackend &of(void *ctx) { return **static_cast<std::shared_ptr<AndroidBackend> *>(ctx); }

    // Metrics into out[7]: ascent, descent, height, x-height, zero width, and the em box Java does not read (0, 0).
    int create_font(const std::string &families, float size, int weight, bool italic, const std::string &features,
                    float *out) {
        auto *e = env();
        auto text = bytes(e, families);
        // OpenType features as `tag=value` pairs (`tnum=1,zero=1`), empty for the font's defaults.
        auto settings = bytes(e, features);
        auto values = static_cast<jfloatArray>(
            e->CallObjectMethod(object_, font_, text, size, weight, jboolean(italic), settings));
        e->DeleteLocalRef(text);
        e->DeleteLocalRef(settings);
        check(e);
        if (!values)
            return 0;
        jfloat data[6] = {};
        e->GetFloatArrayRegion(values, 0, 6, data);
        e->DeleteLocalRef(values);
        for (int i = 0; i < 5; i++)
            out[i] = data[i + 1];
        out[5] = out[6] = 0;
        return int(data[0]);
    }
    void delete_font(int id) {
        auto *e = env();
        e->CallVoidMethod(object_, delete_, id);
        // Called from document destructors: never let an exception escape.
        if (e->ExceptionCheck()) {
            e->ExceptionDescribe();
            e->ExceptionClear();
        }
    }
    float text_width(int id, const std::string &value) {
        auto *e = env();
        auto text = bytes(e, value);
        float result = e->CallFloatMethod(object_, width_, id, text);
        e->DeleteLocalRef(text);
        check(e);
        return result;
    }
    bool load_image(int id, const std::string &url, float &w, float &h) {
        // The backend loads data: URLs only; with the validator in front no other may come here.
        if (attackScan && url.rfind("data:", 0) != 0) {
            std::string leak = "renderer asked for " + url.substr(0, 160);
            signal(10, reinterpret_cast<const uint8_t *>(leak.data()), leak.size());
        }
        auto *e = env();
        auto text = bytes(e, url);
        auto values = static_cast<jfloatArray>(e->CallObjectMethod(object_, image_, id, text));
        e->DeleteLocalRef(text);
        check(e);
        if (!values)
            return false;
        jfloat data[2] = {};
        e->GetFloatArrayRegion(values, 0, 2, data);
        e->DeleteLocalRef(values);
        w = data[0];
        h = data[1];
        return w > 0 && h > 0;
    }
    // A canvas batch as the Rust renderer encoded it (WidgetCanvas#run's little-endian words).
    void canvas_run(int id, int w, int h, const uint8_t *words, size_t size) {
        auto *e = env();
        auto data = e->NewIntArray(jsize(size / 4));
        if (!data) {
            check(e);
            return;
        }
        e->SetIntArrayRegion(data, 0, jsize(size / 4), reinterpret_cast<const jint *>(words));
        e->CallVoidMethod(object_, canvas_run_, id, w, h, data);
        e->DeleteLocalRef(data);
        check(e);
    }
    bool canvas_read(int id, int x, int y, int w, int h, uint8_t *rgba) {
        auto *e = env();
        auto data = static_cast<jbyteArray>(e->CallObjectMethod(object_, canvas_read_, id, x, y, w, h));
        check(e);
        if (!data)
            return false;
        size_t size = e->GetArrayLength(data);
        bool ok = w > 0 && h > 0 && size == size_t(w) * size_t(h) * 4;
        if (ok)
            e->GetByteArrayRegion(data, 0, size, reinterpret_cast<jbyte *>(rgba));
        e->DeleteLocalRef(data);
        return ok;
    }
    void canvas_release(int id) {
        auto *e = env();
        e->CallVoidMethod(object_, canvas_release_, id);
        // Called while the document is torn down: never let an exception escape.
        if (e->ExceptionCheck()) {
            e->ExceptionDescribe();
            e->ExceptionClear();
        }
    }
    void signal(int kind, const uint8_t *data, size_t size) {
        auto *e = env();
        auto text = bytes(e, data, size);
        e->CallVoidMethod(object_, signal_, kind, text);
        e->DeleteLocalRef(text);
        check(e);
    }
    // What changed for the client's frame clock: bits, and the delay to the next tick, ms. Flags only, so the isolated
    // engine sends it one way and never waits for the client.
    void state(int bits, float delay) {
        auto *e = env();
        e->CallVoidMethod(object_, state_, bits, delay);
        check(e);
    }
    // The text the widget made selectable, before the frame it belongs to.
    void selectable_text(const uint8_t *data, size_t size) {
        auto *e = env();
        auto text = bytes(e, data, size);
        e->CallVoidMethod(object_, text_, text);
        e->DeleteLocalRef(text);
        check(e);
    }
    // A layer's content, recorded by the backend before the frame that names it.
    void layer(int index, int version, const uint8_t *data, size_t size) {
        auto *e = env();
        auto text = bytes(e, data, size);
        e->CallVoidMethod(object_, layer_, index, version, text);
        e->DeleteLocalRef(text);
        check(e);
    }
    void record(const uint8_t *list, size_t list_size, const uint8_t *composition, size_t composition_size, double clock,
                int w, int h, float dpr, double parse_ms, int passes, int builds) {
        auto *e = env();
        auto text = bytes(e, list, list_size);
        auto layers = bytes(e, composition, composition_size);
        e->CallVoidMethod(object_, record_, text, layers, clock, w, h, dpr, float(parse_ms), passes, builds);
        e->DeleteLocalRef(text);
        e->DeleteLocalRef(layers);
        check(e);
    }
    // Android ICU through Java; empty when it cannot answer (API < 24, ListFormatter < 26).
    std::string intl(const uint8_t *request, size_t size) {
        auto *e = env();
        auto text = bytes(e, request, size);
        auto result = static_cast<jbyteArray>(e->CallObjectMethod(object_, intl_, text));
        e->DeleteLocalRef(text);
        check(e);
        auto value = bytes(e, result);
        if (result)
            e->DeleteLocalRef(result);
        return value;
    }

    jobject object_;
    jmethodID font_, delete_, width_, image_, record_, signal_, state_, intl_, canvas_run_, canvas_read_, canvas_release_, text_,
        layer_;
};

#ifdef WIDGET_SANDBOX_TESTING
// The host harness reads a session's backend object.
std::mutex backendsMutex;
std::unordered_map<jlong, std::weak_ptr<AndroidBackend>> backends;
#endif

// The OS's answers for the engine: the calling thread's CPU time, the user's time zone at an instant (daylight saving
// time included, what QuickJS read from localtime_r), the CSPRNG.
const TwsPlatform platform = {
    []() -> double {
        timespec t{};
        clock_gettime(CLOCK_THREAD_CPUTIME_ID, &t);
        return double(t.tv_sec) + double(t.tv_nsec) / 1e9;
    },
    [](int64_t epochSeconds) -> int32_t {
        time_t t = time_t(epochSeconds);
        struct tm local{};
        if (!localtime_r(&t, &local))
            return 0;
        return int32_t(local.tm_gmtoff);
    },
    [](uint8_t *out, size_t size) { arc4random_buf(out, size); },
};
} // namespace

// The bundles as bytes under `key`, which create then names: the isolated process (WidgetEngineService) reads them from
// the APK's assets and has no files of its own to put them in.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_registerResources(
    JNIEnv *e, jclass, jbyteArray key, jbyteArray sandbox, jbyteArray validator, jbyteArray renderer) {
    auto k = bytes(e, key), s = bytes(e, sandbox), v = bytes(e, validator), r = bytes(e, renderer);
    tws_register_resources(view(k), view(s), view(v), view(r));
}

// A process kept ready for a widget makes the widget-independent half of its validator now; the next session of these
// bundles takes it.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_prepare(JNIEnv *e, jclass,
                                                                                               jbyteArray key) {
    auto value = bytes(e, key);
    tws_prepare(view(value));
}

extern "C" JNIEXPORT jlong JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_create(
    JNIEnv *e, jclass, jbyteArray path, jbyteArray html, jbyteArray theme, jfloat width, jfloat dpr,
    jint cpuMultiplier, jbyteArray locale, jbyteArray storage, jbyteArray sdk, jbyteArray stoppedLabel,
    jboolean visible, jobject backend) {
    // The session's threads are made in this call and take this thread's priority. In the isolated engine that is the
    // caller's, carried over by binder: the client starts sessions from a background thread (nice 10), and the
    // widget's JavaScript, its layout and its frames then all ran at nice 10, behind everything else on the phone.
    struct Priority {
        int before = getpriority(PRIO_PROCESS, 0);
        Priority() {
            if (before > 0)
                setpriority(PRIO_PROCESS, 0, 0);
        }
        ~Priority() {
            if (before > 0)
                setpriority(PRIO_PROCESS, 0, before);
        }
    } priority;
    std::shared_ptr<AndroidBackend> owner;
    try {
        owner = std::make_shared<AndroidBackend>(e, backend);
    } catch (const std::exception &error) {
        jclass type = e->FindClass("java/lang/IllegalStateException");
        e->ThrowNew(type, error.what());
        e->DeleteLocalRef(type);
        return 0;
    }
    std::string key = bytes(e, path), markup = bytes(e, html), themeJson = bytes(e, theme), localeText = bytes(e, locale),
                storageJson = bytes(e, storage), sdkJson = bytes(e, sdk), label = bytes(e, stoppedLabel);
    TwsCreate params{};
    params.key = view(key);
    params.html = view(markup);
    params.theme = view(themeJson);
    params.width = width;
    params.dpr = dpr;
    params.cpu_multiplier = cpuMultiplier;
    params.locale = view(localeText);
    params.storage = view(storageJson);
    params.sdk = view(sdkJson);
    params.stopped_label = view(label);
    params.visible = visible ? 1 : 0;
    // The session owns the backend from here: it frees the holder (release) after its last call, also when it fails.
    auto *holder = new std::shared_ptr<AndroidBackend>(owner);
    TwsHost host = AndroidBackend::table(holder);
    std::string error;
    int64_t id = tws_create(&params, &host, stringSink(error));
    if (id <= 0) {
        jclass type = e->FindClass("java/lang/IllegalStateException");
        e->ThrowNew(type, error.empty() ? "the widget session could not be made" : error.c_str());
        e->DeleteLocalRef(type);
        return 0;
    }
#ifdef WIDGET_SANDBOX_TESTING
    {
        std::lock_guard lock(backendsMutex);
        backends[jlong(id)] = owner;
    }
#endif
    return jlong(id);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_destroy(JNIEnv *, jclass, jlong id) {
    tws_destroy(id);
#ifdef WIDGET_SANDBOX_TESTING
    std::lock_guard lock(backendsMutex);
    backends.erase(id);
#endif
}
extern "C" JNIEXPORT void JNICALL
Java_org_telegram_utils_twidget_WidgetSandboxNative_visible(JNIEnv *, jclass, jlong id, jboolean visible) {
    tws_visible(id, visible ? 1 : 0);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_theme(JNIEnv *e, jclass, jlong id,
                                                                                            jbyteArray theme) {
    auto value = bytes(e, theme);
    tws_theme(id, view(value));
}
// What the client draws over the widget changed with the bubble's layout (docs/sdk-v1.md §2.17): the content inset, or
// on a profile page {"content":{…},"device":{…},"viewportHeight":h}. Never per frame.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_safeArea(JNIEnv *e, jclass,
                                                                                               jlong id, jbyteArray area) {
    auto value = bytes(e, area);
    tws_safe_area(id, view(value));
}
// The widget's state changed (updateMessageWidgetData, a polled public_data): the full state, `data` of the sdk JSON.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_data(JNIEnv *e, jclass, jlong id,
                                                                                           jbyteArray data) {
    auto value = bytes(e, data);
    tws_data(id, view(value));
}
// The client's answer to request or wallet call `request` (signal 12, 19): `failure` 0 answered (`result`, null for
// none), 1 timeout, 2 rate limited, 3 failed; a wallet call's also 4 rejected, 5 bad request. Once; an unknown or
// answered id is ignored.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_answerRequest(
    JNIEnv *e, jclass, jlong id, jlong request, jint failure, jbyteArray result) {
    auto value = bytes(e, result);
    tws_answer(id, request, failure, view(value), result ? 1 : 0);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_width(JNIEnv *, jclass, jlong id,
                                                                                            jfloat width) {
    tws_width(id, width);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_tick(
    JNIEnv *, jclass, jlong id, jfloat ms, jboolean frame, jboolean animate, jboolean paint) {
    tws_tick(id, ms, frame ? 1 : 0, animate ? 1 : 0, paint ? 1 : 0);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_repaint(JNIEnv *, jclass, jlong id) {
    tws_repaint(id);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_touch(
    JNIEnv *, jclass, jlong id, jint action, jfloat x, jfloat y, jint pointer, jboolean primary, jboolean mouse,
    jint modifiers, jint button) {
    tws_touch(id, action, x, y, pointer, primary ? 1 : 0, mouse ? 1 : 0, modifiers, button);
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_hover(
    JNIEnv *, jclass, jlong id, jint action, jfloat x, jfloat y, jint modifiers) {
    tws_hover(id, action, x, y, modifiers);
}
// Debug: the conformance runner (WidgetConformanceRunner) reads each widget's `data-conformance` verdict.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_conformance(JNIEnv *, jclass,
                                                                                                  jboolean enabled) {
    tws_set_conformance(enabled ? 1 : 0);
}
// Debug (the stress kit's measure pass): limits every new session takes instead of the defaults, as JSON.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_limits(JNIEnv *e, jclass,
                                                                                              jbyteArray json) {
    auto value = json ? bytes(e, json) : std::string();
    tws_set_limits(view(value));
}
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetSandboxNative_attackScan(JNIEnv *, jclass,
                                                                                                 jboolean enabled) {
    attackScan = enabled;
    tws_set_attack_scan(enabled ? 1 : 0);
}

#ifdef WIDGET_SANDBOX_TESTING
extern "C" JNIEXPORT jobject JNICALL
Java_org_telegram_ui_Components_WidgetSandboxTestNative_backend(JNIEnv *e, jclass, jlong id) {
    std::lock_guard lock(backendsMutex);
    auto it = backends.find(id);
    auto backend = it == backends.end() ? nullptr : it->second.lock();
    return backend ? backend->test_object(e) : nullptr;
}
// Host harness only; Android release builds expose no arbitrary JS evaluation API.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_telegram_ui_Components_WidgetSandboxTestNative_probe(JNIEnv *e, jclass, jlong id, jbyteArray code) {
    auto value = bytes(e, code);
    std::string answer;
    tws_probe(id, view(value), stringSink(answer));
    return bytes(e, answer);
}
extern "C" JNIEXPORT jint JNICALL
Java_org_telegram_ui_Components_WidgetSandboxTestNative_liveSessions(JNIEnv *, jclass) {
    return tws_live_sessions();
}
#endif

extern "C" bool registerTwidgetNatives(JNIEnv *e) {
    if (!e || e->GetJavaVM(&vm) != JNI_OK)
        return false;
    tws_init(&platform);
    jclass type = e->FindClass("org/telegram/utils/twidget/WidgetSandboxNative");
    if (!type)
        return false;
#define BIND(name, signature)                                                                                \
    {                                                                                                        \
        const_cast<char *>(#name), const_cast<char *>(signature),                                            \
            reinterpret_cast<void *>(Java_org_telegram_utils_twidget_WidgetSandboxNative_##name)             \
    }
    const JNINativeMethod methods[] = {
        BIND(create, "([B[B[BFFI[B[B[B[BZLjava/lang/Object;)J"),
        BIND(registerResources, "([B[B[B[B)V"),
        BIND(prepare, "([B)V"),
        BIND(destroy, "(J)V"),
        BIND(visible, "(JZ)V"),
        BIND(theme, "(J[B)V"),
        BIND(width, "(JF)V"),
        BIND(data, "(J[B)V"),
        BIND(safeArea, "(J[B)V"),
        BIND(answerRequest, "(JJI[B)V"),
        BIND(repaint, "(J)V"),
        BIND(tick, "(JFZZZ)V"),
        BIND(touch, "(JIFFIZZII)V"),
        BIND(hover, "(JIFFI)V"),
        BIND(conformance, "(Z)V"),
        BIND(attackScan, "(Z)V")};
#undef BIND
    int status = e->RegisterNatives(type, methods, sizeof(methods) / sizeof(methods[0]));
    e->DeleteLocalRef(type);
    return status == JNI_OK;
}
