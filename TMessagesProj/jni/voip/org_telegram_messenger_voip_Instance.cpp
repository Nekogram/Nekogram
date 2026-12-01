#include "org_telegram_messenger_voip_Instance.h"

#include <jni.h>
#include <sdk/android/native_api/video/wrapper.h>
#include <VideoCapturerInterface.h>
#include <platform/android/AndroidInterface.h>
#include <platform/android/AndroidContext.h>
#include <rtc_base/ssl_adapter.h>
#include <rtc_base/thread.h>
#include <rtc_base/time_utils.h>
#include <modules/utility/include/jvm_android.h>
#include <sdk/android/native_api/base/init.h>
#include <voip/webrtc/media/base/media_constants.h>
#include <tgnet/FileLog.h>
#include <tgcalls/tgcalls/group/GroupInstanceCustomImpl.h>
#include <tgcalls/tgcalls/group/GroupInstanceReferenceImpl.h>
#include "GroupBroadcastCoordinator.h"
#include "broadcast/AndroidBroadcastAudio.h"
#include "broadcast/AndroidBroadcastVideo.h"
#include "broadcast/BroadcastListenerAudio.h"

#include <memory>
#include <utility>
#include <map>
#include <mutex>
#include <atomic>
#include <algorithm>
#include <cstring>

#include "pc/video_track.h"
#include "sdk/android/native_api/jni/jvm.h"
#include "modules/audio_device/include/audio_device_data_observer.h"
#include "tgcalls/VideoCaptureInterface.h"
#include "tgcalls/AudioFrame.h"
#include "tgcalls/v2/InstanceV2Impl.h"
#include "tgcalls/v2/InstanceV2ReferenceImpl.h"

#include "e2e_api.h"
#include "CallAudioDeviceModule.h"
#include "legacy_adm/legacy_audio_device_module.h"

using namespace tgcalls;

const auto RegisterTagV2_4_0_1 = Register<InstanceV2Impl>();
const auto RegisterTagV2_4_1_2 = Register<InstanceV2ReferenceImpl>();

// Renders the broadcast listener's audio over the call's playout, for the engine that has no onPlayoutFrame.
class PlayoutFrameObserver : public webrtc::AudioDeviceDataObserver {
public:
    explicit PlayoutFrameObserver(std::shared_ptr<AndroidBroadcastAudio> broadcastAudio) : _broadcastAudio(std::move(broadcastAudio)) {
    }

    void OnCaptureData(const void *, const size_t, const size_t, const size_t, const uint32_t) override {
    }

    void OnRenderData(const void *audio_samples, const size_t num_samples, const size_t bytes_per_sample, const size_t num_channels, const uint32_t samples_per_sec) override {
        if (bytes_per_sample != num_channels * sizeof(int16_t) || samples_per_sec % 100 != 0) {
            return;
        }
        // the observer sees the buffer the device is about to play, so the core can write into it
        _broadcastAudio->render(static_cast<int16_t *>(const_cast<void *>(audio_samples)), num_samples, num_channels, samples_per_sec);
    }

private:
    const std::shared_ptr<AndroidBroadcastAudio> _broadcastAudio;
};

// The coordinator's tick and clock on the call's media thread.
class RtcThreadBroadcastScheduler final : public GroupBroadcastScheduler {
public:
    explicit RtcThreadBroadcastScheduler(webrtc::Thread *thread) : _thread(thread) {
    }

    void postDelayed(std::function<void()> task, int delayMs) override {
        _thread->PostDelayedTask(std::move(task), webrtc::TimeDelta::Millis(delayMs));
    }

    int64_t nowMs() override {
        return webrtc::TimeMillis();
    }

private:
    webrtc::Thread *_thread;
};

jclass TrafficStatsClass;
jclass FingerprintClass;
jclass FinalStateClass;
jclass NativeInstanceClass;
jmethodID FinalStateInitMethod;

JavaVM* sharedJVM;

extern "C" {
int tgvoipOnJNILoad(JavaVM *vm, JNIEnv *env) {
    env->GetJavaVM(&sharedJVM);
    return JNI_TRUE;
}
}

namespace {
    std::mutex videoCapturePlatformContextsMutex;
    std::map<tgcalls::VideoCaptureInterface *, std::shared_ptr<PlatformContext>> videoCapturePlatformContexts;
    // tgcalls keeps a capture's preview sink weakly; this keeps it alive across camera switches.
    std::map<tgcalls::VideoCaptureInterface *, std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>>> videoCaptureSinks;

    void registerVideoCapturePlatformContext(
            tgcalls::VideoCaptureInterface *videoCapture,
            std::shared_ptr<PlatformContext> platformContext,
            std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> sink) {
        if (videoCapture == nullptr || platformContext == nullptr) {
            return;
        }

        std::lock_guard<std::mutex> lock(videoCapturePlatformContextsMutex);
        videoCapturePlatformContexts[videoCapture] = std::move(platformContext);
        videoCaptureSinks[videoCapture] = std::move(sink);
    }

    std::shared_ptr<PlatformContext> getVideoCapturePlatformContext(
            tgcalls::VideoCaptureInterface *videoCapture) {
        if (videoCapture == nullptr) {
            return nullptr;
        }

        std::lock_guard<std::mutex> lock(videoCapturePlatformContextsMutex);

        auto it = videoCapturePlatformContexts.find(videoCapture);
        if (it == videoCapturePlatformContexts.end()) {
            return nullptr;
        }

        return it->second;
    }

    void unregisterVideoCapturePlatformContext(
            tgcalls::VideoCaptureInterface *videoCapture) {
        if (videoCapture == nullptr) {
            return;
        }

        std::lock_guard<std::mutex> lock(videoCapturePlatformContextsMutex);
        videoCapturePlatformContexts.erase(videoCapture);
        videoCaptureSinks.erase(videoCapture);
    }
}

namespace tgvoip{
    namespace jni{

        inline JNIEnv *GetEnv() {
            JNIEnv *env = nullptr;
            sharedJVM->GetEnv((void **) &env, JNI_VERSION_1_6);
            return env;
        }

        inline void DoWithJNI(std::function<void(JNIEnv*)> f){
            JNIEnv *env=GetEnv();
            bool didAttach=false;
            if(!env){
                sharedJVM->AttachCurrentThread(&env, NULL);
                didAttach=true;
            }

            f(env);

            if(didAttach){
                sharedJVM->DetachCurrentThread();
            }
        }

        inline std::string JavaStringToStdString(JNIEnv* env, jstring jstr){
            if(!jstr)
                return "";
            const char* jchars=env->GetStringUTFChars(jstr, NULL);
            std::string str(jchars);
            env->ReleaseStringUTFChars(jstr, jchars);
            return str;
        }
    }
}

class RequestMediaChannelDescriptionTaskJava : public RequestMediaChannelDescriptionTask {
public:
    RequestMediaChannelDescriptionTaskJava(std::shared_ptr<PlatformContext> platformContext,
                                           std::function<void(std::vector<MediaChannelDescription> &&)> callback) :
        _platformContext(std::move(platformContext)),
        _callback(std::move(callback)) {
    }

    void call(JNIEnv *env, jobjectArray audioSsrcs) {
        std::vector<MediaChannelDescription> descriptions;

        jclass clz = env->FindClass("org/telegram/messenger/voip/VoIPService$RequestedParticipant");
        jsize size = env->GetArrayLength(audioSsrcs);
        for (int i = 0; i < size; i++) {
            auto obj = env->GetObjectArrayElement(audioSsrcs, i);
            MediaChannelDescription description;
            description.type = MediaChannelDescription::Type::Audio;
            description.audioSsrc = (int) env->GetIntField(obj, env->GetFieldID(clz,"audioSsrc", "I"));
            description.userId = (long) env->GetLongField(obj, env->GetFieldID(clz,"userId", "J"));
            descriptions.push_back(description);
        }
        _callback(std::move<>(descriptions));
    }

private:
    void cancel() override {
        /*tgvoip::jni::DoWithJNI([&](JNIEnv *env) {
            jobject globalRef = ((AndroidContext *) _platformContext.get())->getJavaInstance();
            env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onCancelRequestMediaChannelDescription", "(J)V"), _timestamp);
        });*/
    }

    std::shared_ptr<PlatformContext> _platformContext;
    std::function<void(std::vector<MediaChannelDescription> &&)> _callback;
};

class JavaObject {
private:
    JNIEnv *env;
    jobject obj;
    jclass clazz;

public:
    JavaObject(JNIEnv *env, jobject obj) : JavaObject(env, obj, env->GetObjectClass(obj)) {
    }

    JavaObject(JNIEnv *env, jobject obj, jclass clazz) {
        this->env = env;
        this->obj = obj;
        this->clazz = clazz;
    }

    jint getIntField(const char *name) {
        return env->GetIntField(obj, env->GetFieldID(clazz, name, "I"));
    }

    jlong getLongField(const char *name) {
        return env->GetLongField(obj, env->GetFieldID(clazz, name, "J"));
    }

    jboolean getBooleanField(const char *name) {
        return env->GetBooleanField(obj, env->GetFieldID(clazz, name, "Z"));
    }

    jdouble getDoubleField(const char *name) {
        return env->GetDoubleField(obj, env->GetFieldID(clazz, name, "D"));
    }

    jbyteArray getByteArrayField(const char *name) {
        return (jbyteArray) env->GetObjectField(obj, env->GetFieldID(clazz, name, "[B"));
    }

    jintArray getIntArrayField(const char *name) {
        return (jintArray) env->GetObjectField(obj, env->GetFieldID(clazz, name, "[I"));
    }

    jstring getStringField(const char *name) {
        return (jstring) env->GetObjectField(obj, env->GetFieldID(clazz, name, "Ljava/lang/String;"));
    }

    jobjectArray getObjectArrayField(const char *name) {
        return (jobjectArray) env->GetObjectField(obj, env->GetFieldID(clazz, name, "[Ljava/lang/Object;"));
    }
};

struct SetVideoSink {
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> sink;
    VideoChannelDescription::Quality quality;
    long userId;
    std::string endpointId;
    std::vector<MediaSsrcGroup> ssrcGroups;
};

// Live captions: incoming audio of each participant (by audio ssrc), 16 kHz mono, until Java reads it
namespace {
struct IncomingAudioCapture {
    std::atomic<bool> enabled{false};
    std::mutex mutex;
    std::map<uint32_t, std::vector<int16_t>> buffers;
};
IncomingAudioCapture incomingAudioCapture;
constexpr size_t kIncomingAudioMaxSamples = 16000 * 8; // a reader that stalls keeps only the latest 8 s

void onIncomingAudioFrame(uint32_t ssrc, const AudioFrame &frame) {
    if (!incomingAudioCapture.enabled.load(std::memory_order_relaxed) || frame.audio_samples == nullptr || frame.samples_per_sec == 0 || frame.num_channels == 0) {
        return;
    }
    const size_t channels = frame.num_channels;
    const size_t n = frame.num_samples;
    const double step = frame.samples_per_sec / 16000.0;
    const size_t out = (size_t) (n / step);
    std::lock_guard<std::mutex> lock(incomingAudioCapture.mutex);
    std::vector<int16_t> &buffer = incomingAudioCapture.buffers[ssrc];
    for (size_t i = 0; i < out; i++) {
        // the mean of the samples this output one covers (a box filter before the decimation), all channels mixed
        const size_t from = (size_t) (i * step), to = std::min(n, std::max(from + 1, (size_t) ((i + 1) * step)));
        int32_t sum = 0;
        for (size_t j = from; j < to; j++) {
            for (size_t c = 0; c < channels; c++) {
                sum += frame.audio_samples[j * channels + c];
            }
        }
        buffer.push_back((int16_t) (sum / (int32_t) ((to - from) * channels)));
    }
    if (buffer.size() > kIncomingAudioMaxSamples) {
        buffer.erase(buffer.begin(), buffer.begin() + (buffer.size() - kIncomingAudioMaxSamples));
    }
}
}

struct InstanceHolder {
    std::unique_ptr<Instance> nativeInstance;
    std::unique_ptr<GroupInstanceInterface> groupNativeInstance;
    std::shared_ptr<tgcalls::VideoCaptureInterface> _videoCapture;
    std::shared_ptr<tgcalls::VideoCaptureInterface> _screenVideoCapture;
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> _sink;
    std::shared_ptr<PlatformContext> _platformContext;
    std::map<std::string, SetVideoSink> remoteGroupSinks;
    std::shared_ptr<long> conferenceCallId;
    std::shared_ptr<GroupBroadcastCoordinator> broadcastCoordinator;
    // Listener-format broadcast audio, played through this call's own audio device.
    std::shared_ptr<AndroidBroadcastAudio> broadcastAudio;
    // Listener-format broadcast video, into the sinks the call UI registered per endpoint.
    std::shared_ptr<AndroidBroadcastVideo> broadcastVideo;
    GroupConnectionMode engineConnectionMode = GroupConnectionMode::GroupConnectionModeNone;
    // tgcalls keeps the local preview sink weakly; these keep it alive across camera switches.
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> _videoCaptureSink;
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> _screenVideoCaptureSink;
    bool useScreencast = false;
};

jlong getInstanceHolderId(JNIEnv *env, jobject obj) {
    return env->GetLongField(obj, env->GetFieldID(NativeInstanceClass, "nativePtr", "J"));
}

InstanceHolder *getInstanceHolder(JNIEnv *env, jobject obj) {
    return reinterpret_cast<InstanceHolder *>(getInstanceHolderId(env, obj));
}

jint throwNewJavaException(JNIEnv *env, const char *className, const char *message) {
    return env->ThrowNew(env->FindClass(className), message);
}

jint throwNewJavaIllegalArgumentException(JNIEnv *env, const char *message) {
    return throwNewJavaException(env, "java/lang/IllegalStateException", message);
}

jbyteArray copyVectorToJavaByteArray(JNIEnv *env, const std::vector<uint8_t> &bytes) {
    unsigned int size = bytes.size();
    jbyteArray bytesArray = env->NewByteArray(size);
    env->SetByteArrayRegion(bytesArray, 0, size, (jbyte *) bytes.data());
    return bytesArray;
}

void readPersistentState(const char *filePath, PersistentState &persistentState) {
    FILE *persistentStateFile = fopen(filePath, "r");
    if (persistentStateFile) {
        fseek(persistentStateFile, 0, SEEK_END);
        auto len = static_cast<size_t>(ftell(persistentStateFile));
        fseek(persistentStateFile, 0, SEEK_SET);
        if (len < 1024 * 512 && len > 0) {
            auto *buffer = static_cast<uint8_t *>(malloc(len));
            fread(buffer, 1, len, persistentStateFile);
            persistentState.value = std::vector<uint8_t>(buffer, buffer + len);
            free(buffer);
        }
        fclose(persistentStateFile);
    }
}

// Opus DRED: libopus's neural weights blob (OpusDredWeights.java, checked there; tgcalls checks that it parses), or null.
// A path names one blob for good, so calls running at the same time share one copy: libopus reads the models in
// place, and every encoder and decoder of a call keeps the blob alive.
std::shared_ptr<const std::vector<uint8_t>> loadOpusDnnWeights(JNIEnv *env, jstring path) {
    if (!path) {
        return nullptr;
    }
    const std::string filePath = tgvoip::jni::JavaStringToStdString(env, path);
    if (filePath.empty()) {
        return nullptr;
    }
    static std::mutex mutex;
    static std::string cachedPath;
    static std::weak_ptr<const std::vector<uint8_t>> cached;
    std::lock_guard<std::mutex> lock(mutex);
    if (filePath == cachedPath) {
        if (auto weights = cached.lock()) {
            return weights;
        }
    }
    FILE *file = fopen(filePath.c_str(), "rb");
    if (!file) {
        DEBUG_E("Opus DRED: cannot open the weights");
        return nullptr;
    }
    std::vector<uint8_t> data;
    fseek(file, 0, SEEK_END);
    const long size = ftell(file);
    fseek(file, 0, SEEK_SET);
    if (size > 0 && size < 16 * 1024 * 1024) {
        data.resize(static_cast<size_t>(size));
        if (fread(data.data(), 1, data.size(), file) != data.size()) {
            data.clear();
        }
    }
    fclose(file);
    if (data.empty()) {
        DEBUG_E("Opus DRED: cannot read the weights");
        return nullptr;
    }
    auto weights = std::make_shared<const std::vector<uint8_t>>(std::move(data));
    cachedPath = filePath;
    cached = weights;
    return weights;
}

void savePersistentState(const char *filePath, const PersistentState &persistentState) {
    FILE *persistentStateFile = fopen(filePath, "w");
    if (persistentStateFile) {
        fwrite(persistentState.value.data(), 1, persistentState.value.size(), persistentStateFile);
        fclose(persistentStateFile);
    }
}

NetworkType parseNetworkType(jint networkType) {
    switch (networkType) {
        case org_telegram_messenger_voip_Instance_NET_TYPE_GPRS:
            return NetworkType::Gprs;
        case org_telegram_messenger_voip_Instance_NET_TYPE_EDGE:
            return NetworkType::Edge;
        case org_telegram_messenger_voip_Instance_NET_TYPE_3G:
            return NetworkType::ThirdGeneration;
        case org_telegram_messenger_voip_Instance_NET_TYPE_HSPA:
            return NetworkType::Hspa;
        case org_telegram_messenger_voip_Instance_NET_TYPE_LTE:
            return NetworkType::Lte;
        case org_telegram_messenger_voip_Instance_NET_TYPE_WIFI:
            return NetworkType::WiFi;
        case org_telegram_messenger_voip_Instance_NET_TYPE_ETHERNET:
            return NetworkType::Ethernet;
        case org_telegram_messenger_voip_Instance_NET_TYPE_OTHER_HIGH_SPEED:
            return NetworkType::OtherHighSpeed;
        case org_telegram_messenger_voip_Instance_NET_TYPE_OTHER_LOW_SPEED:
            return NetworkType::OtherLowSpeed;
        case org_telegram_messenger_voip_Instance_NET_TYPE_DIALUP:
            return NetworkType::Dialup;
        case org_telegram_messenger_voip_Instance_NET_TYPE_OTHER_MOBILE:
            return NetworkType::OtherMobile;
        default:
            return NetworkType::Unknown;
    }
}

DataSaving parseDataSaving(JNIEnv *env, jint dataSaving) {
    switch (dataSaving) {
        case org_telegram_messenger_voip_Instance_DATA_SAVING_NEVER:
            return DataSaving::Never;
        case org_telegram_messenger_voip_Instance_DATA_SAVING_MOBILE:
            return DataSaving::Mobile;
        case org_telegram_messenger_voip_Instance_DATA_SAVING_ALWAYS:
            return DataSaving::Always;
        case org_telegram_messenger_voip_Instance_DATA_SAVING_ROAMING:
            throwNewJavaIllegalArgumentException(env, "DATA_SAVING_ROAMING is not supported");
            return DataSaving::Never;
        default:
            throwNewJavaIllegalArgumentException(env, "Unknown data saving constant: " + dataSaving);
            return DataSaving::Never;
    }
}

EndpointType parseEndpointType(JNIEnv *env, jint endpointType) {
    switch (endpointType) {
        case org_telegram_messenger_voip_Instance_ENDPOINT_TYPE_INET:
            return EndpointType::Inet;
        case org_telegram_messenger_voip_Instance_ENDPOINT_TYPE_LAN:
            return EndpointType::Lan;
        case org_telegram_messenger_voip_Instance_ENDPOINT_TYPE_TCP_RELAY:
            return EndpointType::TcpRelay;
        case org_telegram_messenger_voip_Instance_ENDPOINT_TYPE_UDP_RELAY:
            return EndpointType::UdpRelay;
        default:
            throwNewJavaIllegalArgumentException(env, std::string("Unknown endpoint type: ").append(std::to_string(endpointType)).c_str());
            return EndpointType::UdpRelay;
    }
}

jint asJavaState(const State &state) {
    switch (state) {
        case State::WaitInit:
            return org_telegram_messenger_voip_Instance_STATE_WAIT_INIT;
        case State::WaitInitAck:
            return org_telegram_messenger_voip_Instance_STATE_WAIT_INIT_ACK;
        case State::Established:
            return org_telegram_messenger_voip_Instance_STATE_ESTABLISHED;
        case State::Failed:
            return org_telegram_messenger_voip_Instance_STATE_FAILED;
        case State::Reconnecting:
            return org_telegram_messenger_voip_Instance_STATE_RECONNECTING;
    }
}

jobject asJavaTrafficStats(JNIEnv *env, const TrafficStats &trafficStats) {
    jmethodID initMethodId = env->GetMethodID(TrafficStatsClass, "<init>", "(JJJJ)V");
    return env->NewObject(TrafficStatsClass, initMethodId, (jlong) trafficStats.bytesSentWifi, (jlong) trafficStats.bytesReceivedWifi, (jlong) trafficStats.bytesSentMobile, (jlong) trafficStats.bytesReceivedMobile);
}

jobject asJavaFinalState(JNIEnv *env, const FinalState &finalState) {
    jbyteArray persistentState = copyVectorToJavaByteArray(env, finalState.persistentState.value);
    jstring debugLog = env->NewStringUTF(finalState.debugLog.c_str());
    jobject trafficStats = asJavaTrafficStats(env, finalState.trafficStats);
    auto isRatingSuggested = static_cast<jboolean>(finalState.isRatingSuggested);
    return env->NewObject(FinalStateClass, FinalStateInitMethod, persistentState, debugLog, trafficStats, isRatingSuggested);
}

jobject asJavaFingerprint(JNIEnv *env, const std::string& hash, const std::string& setup, const std::string& fingerprint) {
    jstring hashStr = env->NewStringUTF(hash.c_str());
    jstring setupStr = env->NewStringUTF(setup.c_str());
    jstring fingerprintStr = env->NewStringUTF(fingerprint.c_str());
    jmethodID initMethodId = env->GetMethodID(FingerprintClass, "<init>", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    return env->NewObject(FingerprintClass, initMethodId, hashStr, setupStr, fingerprintStr);
}

extern "C" {

bool webrtcLoaded = false;

void initWebRTC(JNIEnv *env) {
    if (webrtcLoaded) {
        return;
    }
    JavaVM* vm;
    env->GetJavaVM(&vm);
    webrtc::InitAndroid(vm);
    webrtc::JVM::Initialize(vm);
    webrtc::legacy_adm::InitializeLegacyAudioDevice(vm);
    webrtc::InitializeSSL();
    tgvoip::InitCallAudioDevice(env);
    webrtcLoaded = true;

    DEBUG_REF("NativeInstanceClass");
    NativeInstanceClass = static_cast<jclass>(env->NewGlobalRef(env->FindClass("org/telegram/messenger/voip/NativeInstance")));
    DEBUG_REF("TrafficStatsClass");
    TrafficStatsClass = static_cast<jclass>(env->NewGlobalRef(env->FindClass("org/telegram/messenger/voip/Instance$TrafficStats")));
    DEBUG_REF("FingerprintClass");
    FingerprintClass = static_cast<jclass>(env->NewGlobalRef(env->FindClass("org/telegram/messenger/voip/Instance$Fingerprint")));
    DEBUG_REF("FinalStateClass");
    FinalStateClass = static_cast<jclass>(env->NewGlobalRef(env->FindClass("org/telegram/messenger/voip/Instance$FinalState")));
    FinalStateInitMethod = env->GetMethodID(FinalStateClass, "<init>", "([BLjava/lang/String;Lorg/telegram/messenger/voip/Instance$TrafficStats;Z)V");
}

extern "C"
JNIEXPORT jlong JNICALL Java_org_telegram_messenger_voip_NativeInstance_makeGroupNativeInstance(JNIEnv *env, jclass clazz, jobject instanceObj, jstring logFilePath, jboolean highQuality, jlong videoCapturer, jboolean screencast, jboolean noiseSupression, jboolean conference, jint audioDeviceMode, jboolean referenceEngine, jstring opusDnnWeightsPath, jint dredFixedPacketLossPercent, jboolean dredReceiveEnabled) {
    initWebRTC(env);

    std::shared_ptr<VideoCaptureInterface> videoCapture;
    if (videoCapturer) {
        auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
        videoCapture = *captureHolder;
    }

    std::function<std::vector<uint8_t>(const std::vector<uint8_t>&, int64_t, bool, int32_t)> e2eEncryptDecrypt;
    std::shared_ptr<long> conferenceCallIdPtr = nullptr;
    if (conference) {
        conferenceCallIdPtr = std::make_shared<long>();
        e2eEncryptDecrypt = [conferenceCallIdPtr](const std::vector<uint8_t>& input, int64_t userId, bool encrypt, int32_t unencrypted_prefix_size) {
            long call_id = *conferenceCallIdPtr;
//            DEBUG_D("[tde2e] e2eEncryptDecrypt hit with %d bytes, encrypt=%d, call_id=%ld, user_id=%lld, unencrypted_prefix_size=%d", input.size(), encrypt, call_id, userId, unencrypted_prefix_size);
            if (encrypt) {
                auto result = tde2e_api::call_encrypt(call_id, 0, std::string_view{ (const char*) input.data(), input.size() }, unencrypted_prefix_size);
                if (result.is_ok()) {
                    return std::vector<uint8_t>(result.value().begin(), result.value().end());
                } else {
                    DEBUG_D("[tde2e] e2eEncryptDecrypt failed: err %s", result.error().message.c_str());
                }
            } else {
                auto result = tde2e_api::call_decrypt(call_id, userId, 0, std::string_view{ (const char*) input.data(), input.size() });
                if (result.is_ok()) {
                    return std::vector<uint8_t>(result.value().begin(), result.value().end());
                } else {
                    DEBUG_D("[tde2e] e2eEncryptDecrypt failed: err %s", result.error().message.c_str());
                }
            }
            return std::vector<uint8_t>{};
        };
    }

    std::shared_ptr<PlatformContext> platformContext;
    if (videoCapture) {
        platformContext = getVideoCapturePlatformContext(videoCapture.get());
        if (!platformContext) {
            throwNewJavaIllegalArgumentException(env, "PlatformContext not found for VideoCaptureInterface");
            return 0;
        }
        static_cast<AndroidContext *>(platformContext.get())->setJavaGroupInstance(env, instanceObj);
    } else {
        platformContext = std::make_shared<AndroidContext>(env, nullptr, instanceObj, screencast);
    }

    std::shared_ptr<AndroidBroadcastAudio> broadcastAudio = screencast ? nullptr : std::make_shared<AndroidBroadcastAudio>();
    std::shared_ptr<AndroidBroadcastVideo> broadcastVideo = screencast ? nullptr : std::make_shared<AndroidBroadcastVideo>();

    GroupBroadcastCoordinator::Callbacks coordinatorCallbacks;
    coordinatorCallbacks.networkStateUpdated = [platformContext](GroupBroadcastCoordinator::NetworkState state) {
        tgvoip::jni::DoWithJNI([platformContext, state](JNIEnv *env) {
            jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaGroupInstance();
            env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onNetworkStateUpdated", "(ZZ)V"), state.isConnected, state.isTransitioningFromBroadcastToRtc);
        });
    };
    // The app's player runs while the coordinator says broadcast plays; a listener
    // session (Java) feeds the audio core, which overwrites the call's playout.
    const auto notifyBroadcastState = [platformContext](bool playing, bool isUnified) {
        tgvoip::jni::DoWithJNI([platformContext, playing, isUnified](JNIEnv *env) {
            jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaGroupInstance();
            env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onBroadcastStateChanged", "(ZZ)V"), playing, isUnified);
        });
    };
    coordinatorCallbacks.broadcastStarted = [broadcastAudio, notifyBroadcastState](bool isUnified) {
        if (broadcastAudio && !isUnified) {
            broadcastAudio->reset();
            broadcastAudio->setActive(true);
        }
        notifyBroadcastState(true, isUnified);
    };
    coordinatorCallbacks.broadcastStopped = [broadcastAudio, broadcastVideo, notifyBroadcastState]() {
        if (broadcastVideo) {
            broadcastVideo->reset();
        }
        if (broadcastAudio) {
            // a stopped player can leave a play in the core that a new session would reach
            broadcastAudio->setActive(false);
            broadcastAudio->reset();
        }
        notifyBroadcastState(false, false);
    };
    auto broadcastCoordinator = std::make_shared<GroupBroadcastCoordinator>(std::make_shared<RtcThreadBroadcastScheduler>(StaticThreads::getMediaThread()), std::move(coordinatorCallbacks));

    GroupInstanceDescriptor descriptor = {
            .threads = StaticThreads::getThreads(),
            .config = {
                    .need_log = true,
                    .logPath = {tgvoip::jni::JavaStringToStdString(env, logFilePath)},
            },
            .networkStateUpdated = [broadcastCoordinator](GroupNetworkState state) {
                broadcastCoordinator->onEngineNetworkState(state.isConnected);
            },
            .audioLevelsUpdated = [platformContext, broadcastAudio](GroupLevelsUpdate const &update) {
                // broadcast levels join the engine's own tick, which the UI reads as a full snapshot
                std::vector<broadcast_audio::Level> broadcastLevels;
                if (broadcastAudio && broadcastAudio->isActive()) {
                    broadcastLevels = broadcastAudio->takeLevels();
                }
                tgvoip::jni::DoWithJNI([platformContext, update, broadcastLevels](JNIEnv *env) {
                    const unsigned int engineSize = update.updates.size();
                    const unsigned int size = engineSize + broadcastLevels.size();
                    jintArray intArray = env->NewIntArray(size);
                    jfloatArray floatArray = env->NewFloatArray(size);
                    jbooleanArray boolArray = env->NewBooleanArray(size);

                    std::vector<jint> intFill(size);
                    std::vector<jfloat> floatFill(size);
                    std::vector<jboolean> boolFill(size);
                    for (int a = 0; a < engineSize; a++) {
                        intFill[a] = update.updates[a].ssrc;
                        floatFill[a] = update.updates[a].value.isMuted ? 0 : update.updates[a].value.level;
                        boolFill[a] = !update.updates[a].value.isMuted && update.updates[a].value.voice;
                    }
                    for (int a = 0; a < broadcastLevels.size(); a++) {
                        intFill[engineSize + a] = (jint) broadcastLevels[a].ssrc;
                        floatFill[engineSize + a] = broadcastLevels[a].level;
                        boolFill[engineSize + a] = broadcastLevels[a].voice;
                    }
                    env->SetIntArrayRegion(intArray, 0, size, intFill.data());
                    env->SetFloatArrayRegion(floatArray, 0, size, floatFill.data());
                    env->SetBooleanArrayRegion(boolArray, 0, size, boolFill.data());

                    jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaGroupInstance();
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onAudioLevelsUpdated", "([I[F[Z)V"), intArray, floatArray, boolArray);
                    env->DeleteLocalRef(intArray);
                    env->DeleteLocalRef(floatArray);
                    env->DeleteLocalRef(boolArray);
                });
            },
            .videoCapture = videoCapture,
            .videoContentType = screencast ? VideoContentType::Screencast : VideoContentType::Generic,
            .initialEnableNoiseSuppression = (bool) noiseSupression,
            .e2eEncryptDecrypt = e2eEncryptDecrypt,
            .isConference = (bool) conference,
    };
    // a screencast's audio is the app audio it is handed (addExternalAudioSamples), tgcalls records it itself
    if (!screencast) {
        auto factory = tgvoip::CreateCallAudioDeviceModuleFactory(audioDeviceMode);
        if (referenceEngine) {
            // the reference engine hands no playout frames to onPlayoutFrame, and the broadcast listener's audio is
            // rendered over the call's playout there: observe the module itself
            factory = [factory, broadcastAudio](webrtc::TaskQueueFactory *taskQueueFactory) -> webrtc::scoped_refptr<webrtc::AudioDeviceModule> {
                auto module = factory(taskQueueFactory);
                if (!module || !broadcastAudio) {
                    return module;
                }
                return webrtc::CreateAudioDeviceWithDataObserver(module, std::make_unique<PlayoutFrameObserver>(broadcastAudio));
            };
        }
        descriptor.createAudioDeviceModule = std::move(factory);
        // Opus DRED: a screen share's instance takes none (it records the app audio, as on iOS)
        descriptor.opusDnnWeights = loadOpusDnnWeights(env, opusDnnWeightsPath);
        descriptor.dredFixedPacketLossPercent = dredFixedPacketLossPercent;
        descriptor.dredReceiveEnabled = dredReceiveEnabled;
    }
    if (!screencast) {
        descriptor.onAudioFrame = onIncomingAudioFrame;
        descriptor.onPlayoutFrame = [broadcastAudio](int16_t *samples, size_t frames, size_t channels, uint32_t sampleRate) {
            broadcastAudio->render(samples, frames, channels, sampleRate);
        };
        descriptor.requestMediaChannelDescriptions = [platformContext](std::vector<uint32_t> const &ssrcs, std::function<void(std::vector<MediaChannelDescription> &&)> callback) -> std::shared_ptr<RequestMediaChannelDescriptionTask> {
            std::shared_ptr<RequestMediaChannelDescriptionTaskJava> task = std::make_shared<RequestMediaChannelDescriptionTaskJava>(platformContext, callback);
            ((AndroidContext *) platformContext.get())->descriptionTasks.push_back(task);
            tgvoip::jni::DoWithJNI([platformContext, ssrcs, task](JNIEnv *env) {
                unsigned int size = ssrcs.size();
                jintArray intArray = env->NewIntArray(size);

                jint intFill[size];
                for (int a = 0; a < size; a++) {
                    intFill[a] = ssrcs[a];
                }
                env->SetIntArrayRegion(intArray, 0, size, intFill);

                jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaGroupInstance();
                env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onParticipantDescriptionsRequired", "(J[I)V"), (jlong) task.get(), intArray);
                env->DeleteLocalRef(intArray);
            });
            return task;
        };
    }

    auto *holder = new InstanceHolder;
    // the PeerConnection engine by default; the custom one stays selectable by the server config for a rollback
    DEBUG_D("group call engine: %s", referenceEngine ? "reference" : "custom");
    if (referenceEngine) {
        holder->groupNativeInstance = std::make_unique<GroupInstanceReferenceImpl>(std::move(descriptor));
    } else {
        holder->groupNativeInstance = std::make_unique<GroupInstanceCustomImpl>(std::move(descriptor));
    }
    holder->_platformContext = platformContext;
    holder->_videoCapture = videoCapture;
    holder->conferenceCallId = std::move(conferenceCallIdPtr);
    holder->broadcastCoordinator = broadcastCoordinator;
    holder->broadcastAudio = broadcastAudio;
    holder->broadcastVideo = broadcastVideo;
    StaticThreads::getMediaThread()->PostTask([broadcastCoordinator] {
        broadcastCoordinator->start();
    });
    return reinterpret_cast<jlong>(holder);
}

extern "C" JNIEXPORT jbyteArray JNICALL Java_org_telegram_messenger_voip_GroupCallMessagesController_groupCallMessageDecryptImpl(
    JNIEnv *env, jclass clazz,
    jlong callId,
    jlong userId,
    jbyteArray encrypted
) {
    jsize length = env->GetArrayLength(encrypted);
    std::vector<uint8_t> data(length);
    env->GetByteArrayRegion(encrypted, 0, length, reinterpret_cast<jbyte*>(data.data()));

    auto result = tde2e_api::call_decrypt(
        callId,
        userId,
        0,
        std::string_view{ (const char*) data.data(), data.size() }
    );

    if (result.is_ok()) {
        auto str = result.value();

        jbyteArray byteArray = env->NewByteArray(str.size());
        if (byteArray == nullptr) {
            return nullptr;
        }
        env->SetByteArrayRegion(byteArray, 0, str.size(), reinterpret_cast<const jbyte*>(str.data()));
        return byteArray;
    } else {
        DEBUG_D("[tde2e] e2eEncryptDecrypt failed: err %s", result.error().message.c_str());
        return nullptr;
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL Java_org_telegram_messenger_voip_GroupCallMessagesController_groupCallMessageEncryptImpl(
        JNIEnv *env, jclass clazz,
        jlong callId,
        jbyteArray decrypted
) {
    jsize length = env->GetArrayLength(decrypted);
    std::vector<uint8_t> data(length);
    env->GetByteArrayRegion(decrypted, 0, length, reinterpret_cast<jbyte*>(data.data()));

    auto result = tde2e_api::call_encrypt(callId, 0, std::string_view{ (const char*) data.data(), data.size() }, 0);
    if (result.is_ok()) {
        auto str = result.value();

        jbyteArray byteArray = env->NewByteArray(str.size());
        if (byteArray == nullptr) {
            return nullptr;
        }
        env->SetByteArrayRegion(byteArray, 0, str.size(), reinterpret_cast<const jbyte*>(str.data()));
        return byteArray;
    } else {
        DEBUG_D("[tde2e] e2eEncryptDecrypt failed: err %s", result.error().message.c_str());
        return nullptr;
    }
}

// Broadcast is the engine's none plus the app's player. Entering it must not
// pass the engine through none again: none regenerates the ssrcs, and the
// call joined with the current ones.
static void setGroupCallMode(InstanceHolder *instance, GroupCallMode mode, bool keepBroadcastIfWasEnabled, bool isUnifiedBroadcast) {
    GroupConnectionMode engineMode = mode == GroupCallMode::Rtc ? GroupConnectionMode::GroupConnectionModeRtc : GroupConnectionMode::GroupConnectionModeNone;
    if (mode != GroupCallMode::Broadcast || instance->engineConnectionMode != engineMode) {
        instance->groupNativeInstance->setConnectionMode(engineMode);
        instance->engineConnectionMode = engineMode;
    }
    auto coordinator = instance->broadcastCoordinator;
    StaticThreads::getMediaThread()->PostTask([coordinator, mode, keepBroadcastIfWasEnabled, isUnifiedBroadcast] {
        coordinator->setMode(mode, keepBroadcastIfWasEnabled, isUnifiedBroadcast);
    });
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setJoinResponsePayload(JNIEnv *env, jobject obj, jstring payload) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    setGroupCallMode(instance, GroupCallMode::Rtc, true, false);
    instance->groupNativeInstance->setJoinResponsePayload(tgvoip::jni::JavaStringToStdString(env, payload));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_prepareForStream(JNIEnv *env, jobject obj, jboolean isRtmpStream) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    setGroupCallMode(instance, GroupCallMode::Broadcast, true, isRtmpStream);
}

void onEmitJoinPayload(const std::shared_ptr<PlatformContext>& platformContext, const GroupJoinPayload& payload) {
    JNIEnv *env = webrtc::AttachCurrentThreadIfNeeded();
    jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaGroupInstance();
    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onEmitJoinPayload", "(Ljava/lang/String;I)V"), env->NewStringUTF(payload.json.c_str()), (jint) payload.audioSsrc);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_resetGroupInstance(JNIEnv *env, jobject obj, jboolean set, jboolean disconnect) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    if (set) {
        setGroupCallMode(instance, GroupCallMode::None, !disconnect, false);
    }
    std::shared_ptr<PlatformContext> platformContext = instance->_platformContext;
    instance->groupNativeInstance->emitJoinPayload([platformContext](const GroupJoinPayload& payload) {
        onEmitJoinPayload(platformContext, payload);
    });
}

void broadcastRequestedSinks(InstanceHolder *instance) {
    std::vector<VideoChannelDescription> descriptions;
    for (auto & remoteGroupSink : instance->remoteGroupSinks) {
        VideoChannelDescription description;
        description.endpointId = remoteGroupSink.second.endpointId;
        description.ssrcGroups = remoteGroupSink.second.ssrcGroups;
        description.maxQuality = remoteGroupSink.second.quality;
        description.userId = remoteGroupSink.second.userId;
        descriptions.push_back(std::move(description));
    }
    instance->groupNativeInstance->setRequestedVideoChannels(std::move(descriptions));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setNoiseSuppressionEnabled(JNIEnv *env, jobject obj, jboolean enabled) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    instance->groupNativeInstance->setIsNoiseSuppressionEnabled(enabled);
}


extern "C"
JNIEXPORT jlong JNICALL Java_org_telegram_messenger_voip_NativeInstance_addIncomingVideoOutputNative(JNIEnv *env, jobject obj, jint quality, jstring endpointId, jobjectArray ssrcGroups, jobject remoteSink, jlong userId) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return 0;
    }
    SetVideoSink sink;
    std::string endpointIdStr = tgvoip::jni::JavaStringToStdString(env, endpointId);
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> ptr = webrtc::JavaToNativeVideoSink(env, remoteSink);
    sink.sink = ptr;
    sink.endpointId = endpointIdStr;
    if (ssrcGroups) {
        for (int i = 0, size = env->GetArrayLength(ssrcGroups); i < size; i++) {
            JavaObject javaObject(env, env->GetObjectArrayElement(ssrcGroups, i));
            MediaSsrcGroup ssrcGroup;
            ssrcGroup.semantics = tgvoip::jni::JavaStringToStdString(env, javaObject.getStringField("semantics"));
            jintArray ssrcsArray = javaObject.getIntArrayField("ssrcs");
            jint *elements = env->GetIntArrayElements(ssrcsArray, nullptr);
            for (int j = 0, size2 = env->GetArrayLength(ssrcsArray); j < size2; j++) {
                ssrcGroup.ssrcs.push_back(elements[j]);
            }
            env->ReleaseIntArrayElements(ssrcsArray, elements, JNI_ABORT);
            sink.ssrcGroups.push_back(std::move(ssrcGroup));
        }
    }
    sink.quality = (VideoChannelDescription::Quality) quality;
    sink.userId = userId;
    if (instance->broadcastVideo) {
        instance->broadcastVideo->setSink(endpointIdStr, ptr);
    }
    instance->remoteGroupSinks[endpointIdStr] = std::move(sink);
    broadcastRequestedSinks(instance);
    instance->groupNativeInstance->addIncomingVideoOutput(endpointIdStr, ptr);
    return reinterpret_cast<intptr_t>(ptr.get());
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_removeIncomingVideoOutputNative(JNIEnv *env, jobject obj, jlong nativeRemoteSink) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    if (nativeRemoteSink == 0) {
        instance->remoteGroupSinks.clear();
        if (instance->broadcastVideo) {
            instance->broadcastVideo->clearSinks();
        }
    } else {
        for (auto iter = instance->remoteGroupSinks.begin(); iter != instance->remoteGroupSinks.end(); iter++) {
            if (reinterpret_cast<intptr_t>(iter->second.sink.get()) == nativeRemoteSink) {
                if (instance->broadcastVideo) {
                    instance->broadcastVideo->removeSink(iter->first);
                }
                instance->remoteGroupSinks.erase(iter);
                break;
            }
        }
    }
    broadcastRequestedSinks(instance);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setVideoEndpointQuality(JNIEnv *env, jobject obj, jstring endpointId, jint quality) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    broadcastRequestedSinks(instance);
    auto sink = instance->remoteGroupSinks.find(tgvoip::jni::JavaStringToStdString(env, endpointId));
    if (sink == instance->remoteGroupSinks.end()) {
        return;
    }
    sink->second.quality = (VideoChannelDescription::Quality) quality;
    broadcastRequestedSinks(instance);
}

// IPv4 first, then the same server over IPv6 when the connection has one, as iOS
// does. Both entries keep the same id: it travels on the wire as
// reflector-<id>-<tag>.reflector and the peer matches on it.
static void pushRtcServerWithIpv6(std::vector<RtcServer> &rtcServers, RtcServer &&rtcServer, std::string const &ipv6) {
    if (ipv6.empty()) {
        rtcServers.push_back(std::move(rtcServer));
        return;
    }
    RtcServer rtcServerV6 = rtcServer;
    rtcServerV6.host = ipv6;
    rtcServers.push_back(std::move(rtcServer));
    rtcServers.push_back(std::move(rtcServerV6));
}

extern "C"
JNIEXPORT jlong JNICALL Java_org_telegram_messenger_voip_NativeInstance_makeNativeInstance(
    JNIEnv *env, jclass clazz,
    jstring version,
    jobject instanceObj,
    jobject config,
    jstring persistentStateFilePath,
    jobjectArray endpoints,
    jobject proxyClass,
    jint networkType,
    jobject encryptionKey,
    jobject remoteSink,
    jlong videoCapturer,
    jfloat aspectRatio,
    jint audioDeviceMode,
    jstring opusDnnWeightsPath
) {
    initWebRTC(env);

    JavaObject configObject(env, config);
    JavaObject encryptionKeyObject(env, encryptionKey);
    std::string v = tgvoip::jni::JavaStringToStdString(env, version);

    jbyteArray valueByteArray = encryptionKeyObject.getByteArrayField("value");
    auto *valueBytes = (uint8_t *) env->GetByteArrayElements(valueByteArray, nullptr);
    auto encryptionKeyValue = std::make_shared<std::array<uint8_t, 256>>();
    memcpy(encryptionKeyValue->data(), valueBytes, 256);
    env->ReleaseByteArrayElements(valueByteArray, (jbyte *) valueBytes, JNI_ABORT);

    std::shared_ptr<VideoCaptureInterface> videoCapture;
    if (videoCapturer) {
        auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
        videoCapture = *captureHolder;
    }

    std::shared_ptr<PlatformContext> platformContext;
    if (videoCapture) {
        platformContext = getVideoCapturePlatformContext(videoCapture.get());
        if (!platformContext) {
            throwNewJavaIllegalArgumentException(env, "PlatformContext not found for VideoCaptureInterface");
            return 0;
        }
        static_cast<AndroidContext *>(platformContext.get())->setJavaPeerInstance(env, instanceObj);
    } else {
        platformContext = std::make_shared<AndroidContext>(env, instanceObj, nullptr, false);
    }

    Descriptor descriptor = {
            .config = Config{
                    .initializationTimeout = configObject.getDoubleField("initializationTimeout"),
                    .receiveTimeout = configObject.getDoubleField("receiveTimeout"),
                    .dataSaving = parseDataSaving(env, configObject.getIntField("dataSaving")),
                    .enableP2P = configObject.getBooleanField("enableP2p") == JNI_TRUE,
                    .enableStunMarking = configObject.getBooleanField("enableSm") == JNI_TRUE,
                    .enableAEC = configObject.getBooleanField("enableAec") == JNI_TRUE,
                    .enableNS = configObject.getBooleanField("enableNs") == JNI_TRUE,
                    .enableAGC = configObject.getBooleanField("enableAgc") == JNI_TRUE,
                    .enableVolumeControl = true,
                    .logPath = {tgvoip::jni::JavaStringToStdString(env, configObject.getStringField("logPath"))},
                    .statsLogPath = {tgvoip::jni::JavaStringToStdString(env, configObject.getStringField("statsLogPath"))},
                    .maxApiLayer = configObject.getIntField("maxApiLayer"),
                    .enableHighBitrateVideo = true,
                    .preferredVideoCodecs = {webrtc::kVp9CodecName},
                    .customParameters = tgvoip::jni::JavaStringToStdString(env, configObject.getStringField("customParameters"))
            },
            .encryptionKey = EncryptionKey(
                    std::move(encryptionKeyValue),
                    encryptionKeyObject.getBooleanField("isOutgoing") == JNI_TRUE),
            .videoCapture =  videoCapture,
            .stateUpdated = [platformContext](State state) {
                jint javaState = asJavaState(state);
                jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaPeerInstance();
                tgvoip::jni::DoWithJNI([globalRef, javaState](JNIEnv *env) {
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onStateUpdated", "(I)V"), javaState);
                });
            },
            .signalBarsUpdated = [platformContext](int count) {
                jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaPeerInstance();
                tgvoip::jni::DoWithJNI([globalRef, count](JNIEnv *env) {
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onSignalBarsUpdated", "(I)V"), count);
                });
            },
            .audioLevelUpdated = [platformContext](float audioLevel) {
                tgvoip::jni::DoWithJNI([platformContext, audioLevel](JNIEnv *env) {
                    jintArray intArray = nullptr;
                    jfloatArray floatArray = env->NewFloatArray(2);
                    jbooleanArray boolArray = nullptr;

                    jfloat floatFill[2];
                    floatFill[0] = 0;
                    floatFill[1] = audioLevel;
                    env->SetFloatArrayRegion(floatArray, 0, 2, floatFill);

                    jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaPeerInstance();
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onAudioLevelsUpdated", "([I[F[Z)V"), intArray, floatArray, boolArray);
                    env->DeleteLocalRef(floatArray);
                });
            },
            .remoteMediaStateUpdated = [platformContext](AudioState audioState, VideoState videoState) {
                jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaPeerInstance();
                tgvoip::jni::DoWithJNI([globalRef, audioState, videoState](JNIEnv *env) {
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onRemoteMediaStateUpdated", "(II)V"), (jint) audioState, (jint )videoState);
                });
            },
            .signalingDataEmitted = [platformContext](const std::vector<uint8_t> &data) {
                jobject globalRef = ((AndroidContext *) platformContext.get())->getJavaPeerInstance();
                tgvoip::jni::DoWithJNI([globalRef, data](JNIEnv *env) {
                    jbyteArray arr = copyVectorToJavaByteArray(env, data);
                    env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onSignalingData", "([B)V"), arr);
                    env->DeleteLocalRef(arr);
                });
            },
    };
    descriptor.version = v;
    descriptor.createAudioDeviceModule = tgvoip::CreateCallAudioDeviceModuleFactory(audioDeviceMode);
    // Opus DRED (InstanceV2ReferenceImpl only), unless the call's custom parameters say "audio_dred": false
    descriptor.opusDnnWeights = loadOpusDnnWeights(env, opusDnnWeightsPath);

    for (int i = 0, size = env->GetArrayLength(endpoints); i < size; i++) {
        JavaObject endpointObject(env, env->GetObjectArrayElement(endpoints, i));
        bool isRtc = endpointObject.getBooleanField("isRtc");
        if (isRtc) {
            RtcServer rtcServer;
            rtcServer.id = static_cast<uint8_t>(endpointObject.getIntField("reflectorId"));
            rtcServer.host = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv4"));
            rtcServer.port = static_cast<uint16_t>(endpointObject.getIntField("port"));
            rtcServer.login = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("username"));
            rtcServer.password = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("password"));
            rtcServer.isTurn = endpointObject.getBooleanField("turn");
            pushRtcServerWithIpv6(descriptor.rtcServers, std::move(rtcServer), tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv6")));
        } else {
            RtcServer rtcServer;
            rtcServer.id = static_cast<uint8_t>(endpointObject.getIntField("reflectorId"));
            rtcServer.host = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv4"));
            rtcServer.port = static_cast<uint16_t>(endpointObject.getIntField("port"));
            rtcServer.login = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("username"));
            rtcServer.password = tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("password"));
            rtcServer.isTurn = true;
            rtcServer.isTcp = endpointObject.getBooleanField("tcp");
            pushRtcServerWithIpv6(descriptor.rtcServers, std::move(rtcServer), tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv6")));

            Endpoint endpoint;
            endpoint.endpointId = endpointObject.getLongField("id");
            endpoint.host = EndpointHost{tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv4")), tgvoip::jni::JavaStringToStdString(env, endpointObject.getStringField("ipv6"))};
            endpoint.port = static_cast<uint16_t>(endpointObject.getIntField("port"));
            endpoint.type = parseEndpointType(env, endpointObject.getIntField("type"));
            jbyteArray peerTag = endpointObject.getByteArrayField("peerTag");
            if (peerTag && env->GetArrayLength(peerTag)) {
                jbyte *peerTagBytes = env->GetByteArrayElements(peerTag, nullptr);
                memcpy(endpoint.peerTag, peerTagBytes, 16);
                env->ReleaseByteArrayElements(peerTag, peerTagBytes, JNI_ABORT);
            }
           descriptor.endpoints.push_back(std::move(endpoint));
        }
    }

    if (!env->IsSameObject(proxyClass, nullptr)) {
        JavaObject proxyObject(env, proxyClass);
        descriptor.proxy = std::make_unique<Proxy>();
        descriptor.proxy->host = tgvoip::jni::JavaStringToStdString(env, proxyObject.getStringField("host"));
        descriptor.proxy->port = static_cast<uint16_t>(proxyObject.getIntField("port"));
        descriptor.proxy->login = tgvoip::jni::JavaStringToStdString(env, proxyObject.getStringField("login"));
        descriptor.proxy->password = tgvoip::jni::JavaStringToStdString(env, proxyObject.getStringField("password"));
    }

    readPersistentState(tgvoip::jni::JavaStringToStdString(env, persistentStateFilePath).c_str(), descriptor.persistentState);

    auto *holder = new InstanceHolder;
    holder->nativeInstance = tgcalls::Meta::Create(v, std::move(descriptor));
    holder->_videoCapture = videoCapture;
    holder->_platformContext = platformContext;
    holder->_sink = webrtc::JavaToNativeVideoSink(env, remoteSink);
    holder->nativeInstance->setIncomingVideoOutput(holder->_sink);
    holder->nativeInstance->setNetworkType(parseNetworkType(networkType));
    holder->nativeInstance->setRequestedVideoAspect(aspectRatio);
    return reinterpret_cast<jlong>(holder);
}
extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setGlobalServerConfig(JNIEnv *env, jobject obj, jstring serverConfigJson) {
    // SetLegacyGlobalServerConfig(tgvoip::jni::JavaStringToStdString(env, serverConfigJson));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setBufferSize(JNIEnv *env, jobject obj, jint size) {
    //tgvoip::audio::AudioOutputOpenSLES::nativeBufferSize = (unsigned int) size;
    //tgvoip::audio::AudioInputOpenSLES::nativeBufferSize = (unsigned int) size;
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setNetworkType(JNIEnv *env, jobject obj, jint networkType) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return;
    }
    instance->nativeInstance->setNetworkType(parseNetworkType(networkType));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setMuteMicrophone(JNIEnv *env, jobject obj, jboolean muteMicrophone) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->nativeInstance != nullptr) {
        instance->nativeInstance->setMuteMicrophone(muteMicrophone);
    } else if (instance->groupNativeInstance != nullptr) {
        instance->groupNativeInstance->setIsMuted(muteMicrophone);
    }
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setVolume(JNIEnv *env, jobject obj, jint ssrc, jdouble volume) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance != nullptr) {
        instance->groupNativeInstance->setVolume(ssrc, volume);
        if (instance->broadcastAudio) {
            // volumes reach the audio core at once, playing or not
            instance->broadcastAudio->setVolume((uint32_t) ssrc, (float) volume);
        }
    }
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setAudioOutputGainControlEnabled(JNIEnv *env, jobject obj, jboolean enabled) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return;
    }
    instance->nativeInstance->setAudioOutputGainControlEnabled(enabled);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setEchoCancellationStrength(JNIEnv *env, jobject obj, jint strength) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return;
    }
    instance->nativeInstance->setEchoCancellationStrength(strength);
}

extern "C"
JNIEXPORT jstring JNICALL Java_org_telegram_messenger_voip_NativeInstance_getLastError(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return nullptr;
    }
    return env->NewStringUTF(instance->nativeInstance->getLastError().c_str());
}

extern "C"
JNIEXPORT jstring JNICALL Java_org_telegram_messenger_voip_NativeInstance_getDebugInfo(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return nullptr;
    }
    return env->NewStringUTF(instance->nativeInstance->getDebugInfo().c_str());
}

extern "C"
JNIEXPORT jlong JNICALL Java_org_telegram_messenger_voip_NativeInstance_getPreferredRelayId(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return 0;
    }
    return instance->nativeInstance->getPreferredRelayId();
}

extern "C"
JNIEXPORT jobject JNICALL Java_org_telegram_messenger_voip_NativeInstance_getTrafficStats(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return nullptr;
    }
    return asJavaTrafficStats(env, instance->nativeInstance->getTrafficStats());
}

extern "C"
JNIEXPORT jbyteArray JNICALL Java_org_telegram_messenger_voip_NativeInstance_getPersistentState(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return nullptr;
    }
    return copyVectorToJavaByteArray(env, instance->nativeInstance->getPersistentState().value);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_stopNative(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return;
    }
    instance->nativeInstance->stop([instance](const FinalState& finalState) {
        JNIEnv *env = webrtc::AttachCurrentThreadIfNeeded();
        jobject globalRef = ((AndroidContext *) instance->_platformContext.get())->getJavaPeerInstance();
        const std::string &path = tgvoip::jni::JavaStringToStdString(env, JavaObject(env, globalRef).getStringField("persistentStateFilePath"));
        savePersistentState(path.c_str(), finalState.persistentState);
        env->CallVoidMethod(globalRef, env->GetMethodID(NativeInstanceClass, "onStop", "(Lorg/telegram/messenger/voip/Instance$FinalState;)V"), asJavaFinalState(env, finalState));
        delete instance;
    });
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_stopGroupNative(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    instance->broadcastCoordinator->stop();
    if (instance->broadcastVideo) {
        instance->broadcastVideo->stop();
    }
    instance->groupNativeInstance->stop(nullptr);
    instance->groupNativeInstance.reset();
    delete instance;
}

// "<durationMs>" then "\n<endpointId>=<channel>" per mapped endpoint; null when not a listener-audio part.
extern "C"
JNIEXPORT jstring JNICALL Java_org_telegram_messenger_voip_NativeInstance_probeListenerAudio(JNIEnv *env, jclass clazz, jbyteArray data, jint length) {
    jbyte *bytes = env->GetByteArrayElements(data, nullptr);
    const auto info = broadcast_media::readListenerAudioInfo((const uint8_t *) bytes, (size_t) length);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (!info) {
        return nullptr;
    }
    std::string result = std::to_string(info->durationMs);
    for (const auto &it : info->videoChannels) {
        result += "\n" + it.first + "=" + std::to_string(it.second);
    }
    return env->NewStringUTF(result.c_str());
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_deliverListenerVideo(JNIEnv *env, jobject obj, jlong timestampMs, jbyteArray data, jint length) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || !instance->broadcastVideo || length <= 0) {
        return;
    }
    std::vector<uint8_t> copy((size_t) length);
    env->GetByteArrayRegion(data, 0, length, (jbyte *) copy.data());
    instance->broadcastVideo->deliver(timestampMs, std::move(copy));
}

extern "C"
JNIEXPORT jboolean JNICALL Java_org_telegram_messenger_voip_NativeInstance_deliverListenerAudio(JNIEnv *env, jobject obj, jlong timestampMs, jbyteArray data, jint length) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || !instance->broadcastAudio) {
        return JNI_FALSE;
    }
    jbyte *bytes = env->GetByteArrayElements(data, nullptr);
    const bool result = instance->broadcastAudio->deliver(timestampMs, (const uint8_t *) bytes, (size_t) length);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return result ? JNI_TRUE : JNI_FALSE;
}

extern "C"
JNIEXPORT jboolean JNICALL Java_org_telegram_messenger_voip_NativeInstance_playListenerAudio(JNIEnv *env, jobject obj, jlong timestampMs, jlong startUs, jint offsetMs) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || !instance->broadcastAudio) {
        return JNI_FALSE;
    }
    if (instance->broadcastVideo) {
        // video follows the audio's plays, so picture and sound change segment together
        instance->broadcastVideo->play(timestampMs, startUs, offsetMs);
    }
    return instance->broadcastAudio->play(timestampMs, startUs, offsetMs) ? JNI_TRUE : JNI_FALSE;
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_onMediaDescriptionAvailable(JNIEnv *env, jobject obj, jlong taskPtr, jobjectArray arr) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        return;
    }
    auto task = reinterpret_cast<RequestMediaChannelDescriptionTaskJava *>(taskPtr);
    task->call(env, arr);
    auto context = (AndroidContext *) instance->_platformContext.get();
    for (auto iter = context->descriptionTasks.begin(); iter != context->descriptionTasks.end(); iter++) {
        if (reinterpret_cast<intptr_t>(iter->get()) == taskPtr) {
            context->descriptionTasks.erase(iter);
            break;
        }
    }
}

extern "C"
JNIEXPORT jlong JNICALL Java_org_telegram_messenger_voip_NativeInstance_createVideoCapturer(JNIEnv *env, jclass clazz, jobject localSink, jint type) {
    initWebRTC(env);

    const bool screencast = type != 0 && type != 1;
    auto platformContext = std::make_shared<AndroidContext>(env, nullptr, nullptr, screencast);

    std::unique_ptr<VideoCaptureInterface> capture;
    if (!screencast) {
        capture = tgcalls::VideoCaptureInterface::Create(StaticThreads::getThreads(), type == 1 ? "front" : "back", false, platformContext);
    } else {
        capture = tgcalls::VideoCaptureInterface::Create(StaticThreads::getThreads(), "screen", true, platformContext);
    }
    if (!capture) {
        return 0;
    }

    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> localVideoSink = webrtc::JavaToNativeVideoSink(env, localSink);
    capture->setOutput(localVideoSink);
    capture->setState(VideoState::Active);

    auto holder = new std::shared_ptr<tgcalls::VideoCaptureInterface>(std::move(capture));
    registerVideoCapturePlatformContext(holder->get(), platformContext, std::move(localVideoSink));
    return reinterpret_cast<jlong>(holder);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_activateVideoCapturer(JNIEnv *env, jobject obj, jlong videoCapturer) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->nativeInstance) {
        instance->nativeInstance->setVideoCapture(nullptr);
    } else if (instance->groupNativeInstance) {
        instance->groupNativeInstance->setVideoSource(nullptr);
    }
    auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
    auto capturer = *captureHolder;
    capturer->setState(VideoState::Active);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_clearVideoCapturer(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->nativeInstance) {
        instance->nativeInstance->setVideoCapture(nullptr);
        if (instance->_screenVideoCapture != nullptr) {
            instance->_screenVideoCapture = nullptr;
        }
        if (instance->_videoCapture != nullptr) {
            instance->_videoCapture = nullptr;
        }
    } else if (instance->groupNativeInstance) {
        instance->groupNativeInstance->setVideoSource(nullptr);
    }
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_destroyVideoCapturer(JNIEnv *env, jclass clazz, jlong videoCapturer) {
    DEBUG_D("destroyVideoCapturer");
    if (videoCapturer == 0) {
        return;
    }
    auto* holder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
    unregisterVideoCapturePlatformContext(holder->get());
    delete holder;
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_switchCameraCapturer(JNIEnv *env, jclass clazz, jlong videoCapturer, jboolean front) {
    auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
    auto capturer = *captureHolder;
    capturer->switchToDevice(front ? "front" : "back", false);
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setVideoStateCapturer(JNIEnv *env, jclass clazz, jlong videoCapturer, jint videoState) {
    auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
    auto capturer = *captureHolder;
    capturer->setState(static_cast<VideoState>(videoState));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_switchCamera(JNIEnv *env, jobject obj, jboolean front) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->_videoCapture == nullptr) {
        return;
    }
    instance->_videoCapture->switchToDevice(front ? "front" : "back", false);
}

extern "C"
JNIEXPORT jboolean JNICALL Java_org_telegram_messenger_voip_NativeInstance_hasVideoCapturer(JNIEnv *env, jobject obj) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->_videoCapture == nullptr) {
        return JNI_FALSE;
    }
    return JNI_TRUE;
}

extern "C"
JNIEXPORT void Java_org_telegram_messenger_voip_NativeInstance_setVideoState(JNIEnv *env, jobject obj, jint state) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    std::shared_ptr<tgcalls::VideoCaptureInterface> capturer = instance->useScreencast ? instance->_screenVideoCapture : instance->_videoCapture;
    if (capturer == nullptr) {
        return;
    }
    capturer->setState(static_cast<VideoState>(state));
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setupOutgoingVideo(JNIEnv *env, jobject obj, jobject localSink, jint type) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    std::shared_ptr<tgcalls::VideoCaptureInterface> capturer;
    if (type == 0 || type == 1) {
        if (instance->_videoCapture == nullptr) {
            instance->_videoCapture = tgcalls::VideoCaptureInterface::Create(StaticThreads::getThreads(), type == 1 ? "front" : "back", false, std::make_shared<AndroidContext>(env, nullptr, nullptr, false));
        }
        capturer = instance->_videoCapture;
        instance->useScreencast = false;
    } else {
        if (instance->_screenVideoCapture == nullptr) {
            instance->_screenVideoCapture = tgcalls::VideoCaptureInterface::Create(StaticThreads::getThreads(), "screen", true, std::make_shared<AndroidContext>(env, nullptr, nullptr, true));
        }
        capturer = instance->_screenVideoCapture;
        instance->useScreencast = true;
    }
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> localVideoSink = webrtc::JavaToNativeVideoSink(env, localSink);
    capturer->setOutput(localVideoSink);
    if (instance->useScreencast) {
        instance->_screenVideoCaptureSink = std::move(localVideoSink);
    } else {
        instance->_videoCaptureSink = std::move(localVideoSink);
    }
    capturer->setState(VideoState::Active);
    if (instance->nativeInstance) {
        instance->nativeInstance->setVideoCapture(capturer);
    } else if (instance->groupNativeInstance) {
        instance->groupNativeInstance->setVideoCapture(capturer);
    }
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setupOutgoingVideoCreated(JNIEnv *env, jobject obj, jlong videoCapturer) {
    if (videoCapturer == 0) {
        return;
    }
    auto* captureHolder = reinterpret_cast<std::shared_ptr<tgcalls::VideoCaptureInterface>*>(videoCapturer);
    auto sharedCapture = *captureHolder;

    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->_videoCapture == nullptr) {
        instance->_videoCapture = sharedCapture;
    }
    instance->_videoCapture->setState(VideoState::Active);
    if (instance->nativeInstance) {
        instance->nativeInstance->setVideoCapture(instance->_videoCapture);
        instance->useScreencast = false;
    } else if (instance->groupNativeInstance) {
        instance->groupNativeInstance->setVideoCapture(instance->_videoCapture);
    }
}

extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_onSignalingDataReceive(JNIEnv *env, jobject obj, jbyteArray value) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance == nullptr || instance->nativeInstance == nullptr) {
        return;
    }

    auto *valueBytes = (uint8_t *) env->GetByteArrayElements(value, nullptr);
    const size_t size = env->GetArrayLength(value);
    auto array = std::vector<uint8_t>(size);
    memcpy(&array[0], valueBytes, size);
    instance->nativeInstance->receiveSignalingData(array);
    env->ReleaseByteArrayElements(value, (jbyte *) valueBytes, JNI_ABORT);
}

}
extern "C"
JNIEXPORT void JNICALL
Java_org_telegram_messenger_voip_NativeInstance_setConferenceCallId(JNIEnv *env, jobject obj,
                                                                    jlong call_id) {
    InstanceHolder *instance = getInstanceHolder(env, obj);
    if (instance->groupNativeInstance == nullptr) {
        DEBUG_D("setConferenceCallId failed, instance doesn't contain groupNativeInstance");
        return;
    }
    DEBUG_D("setConferenceCallId %d", call_id);
    *instance->conferenceCallId = (long) call_id;
}

extern "C"
JNIEXPORT jobjectArray JNICALL
Java_org_telegram_messenger_voip_NativeInstance_getAllVersions(JNIEnv* env, jclass clazz) {
    std::vector<std::string> v = tgcalls::Meta::Versions();
    jclass stringClass = env->FindClass("java/lang/String");
    if (!stringClass) {
        return nullptr;
    }
    jobjectArray result = env->NewObjectArray(v.size(), stringClass, nullptr);
    if (!result) {
        return nullptr;
    }
    for (size_t i = 0; i < v.size(); ++i) {
        jstring str = env->NewStringUTF(v[i].c_str());
        env->SetObjectArrayElement(result, i, str);
        env->DeleteLocalRef(str);
    }
    return result;
}
extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_setIncomingAudioCaptureNative(JNIEnv *env, jclass clazz, jboolean enabled) {
    incomingAudioCapture.enabled = enabled;
    std::lock_guard<std::mutex> lock(incomingAudioCapture.mutex);
    incomingAudioCapture.buffers.clear();
}

/** The own microphone's PCM16 block (as recorded, before the call's audio processing), kept under ssrc 0. */
extern "C"
JNIEXPORT void JNICALL Java_org_telegram_messenger_voip_NativeInstance_pushOwnAudio(JNIEnv *env, jclass clazz, jbyteArray data, jint sampleRate, jint channels) {
    if (!incomingAudioCapture.enabled.load(std::memory_order_relaxed) || data == nullptr || sampleRate <= 0 || channels <= 0) {
        return;
    }
    const jsize length = env->GetArrayLength(data);
    jbyte *bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) {
        return;
    }
    AudioFrame frame;
    frame.audio_samples = (const int16_t *) bytes;
    frame.num_samples = (size_t) length / 2 / channels;
    frame.bytes_per_sample = 2;
    frame.num_channels = (size_t) channels;
    frame.samples_per_sec = (uint32_t) sampleRate;
    frame.elapsed_time_ms = 0;
    frame.ntp_time_ms = 0;
    onIncomingAudioFrame(0, frame);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
}

/** The incoming audio captured since the last call: [ssrc int32, samples int32, PCM16 × samples] per participant
 *  (little-endian), null when there is none. */
extern "C"
JNIEXPORT jbyteArray JNICALL Java_org_telegram_messenger_voip_NativeInstance_readIncomingAudio(JNIEnv *env, jclass clazz) {
    std::vector<uint8_t> packed;
    {
        std::lock_guard<std::mutex> lock(incomingAudioCapture.mutex);
        for (auto &it : incomingAudioCapture.buffers) {
            if (it.second.empty()) {
                continue;
            }
            const uint32_t header[2] = { it.first, (uint32_t) it.second.size() };
            const size_t at = packed.size();
            packed.resize(at + sizeof(header) + it.second.size() * 2);
            memcpy(packed.data() + at, header, sizeof(header));
            memcpy(packed.data() + at + sizeof(header), it.second.data(), it.second.size() * 2);
            it.second.clear();
        }
    }
    if (packed.empty()) {
        return nullptr;
    }
    jbyteArray result = env->NewByteArray((jsize) packed.size());
    env->SetByteArrayRegion(result, 0, (jsize) packed.size(), (const jbyte *) packed.data());
    return result;
}
