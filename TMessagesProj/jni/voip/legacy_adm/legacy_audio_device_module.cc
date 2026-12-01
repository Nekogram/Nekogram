#include "legacy_adm/legacy_audio_device_module.h"

#include <memory>
#include <utility>

#include "api/make_ref_counted.h"
#include "legacy_adm/audio_device_template.h"
#include "legacy_adm/audio_manager.h"
#include "legacy_adm/audio_merged_screen_record_jni.h"
#include "legacy_adm/audio_record_jni.h"
#include "legacy_adm/audio_screen_record_jni.h"
#include "legacy_adm/audio_track_jni.h"
#include "legacy_adm/legacy_jvm_android.h"
#include "legacy_adm/opensles_player.h"
#include "legacy_adm/opensles_recorder.h"
#include "modules/audio_device/audio_device_impl.h"
#include "rtc_base/logging.h"

namespace webrtc {
namespace legacy_adm {

namespace {

// The audio manager must outlive the platform device made from it, so it is held by a base that is constructed
// before (and destroyed after) AudioDeviceModuleImpl.
struct AudioManagerHolder {
    explicit AudioManagerHolder(std::unique_ptr<AudioManager> manager) : audio_manager(std::move(manager)) {
    }

    const std::unique_ptr<AudioManager> audio_manager;
};

class LegacyAudioDeviceModule : private AudioManagerHolder, public AudioDeviceModuleImpl {
public:
    LegacyAudioDeviceModule(const Environment &env, AudioLayer layer, std::unique_ptr<AudioManager> manager, std::unique_ptr<AudioDeviceGeneric> device)
        : AudioManagerHolder(std::move(manager)), AudioDeviceModuleImpl(env, layer, std::move(device), false) {
    }
};

LegacyAudioLayer ResolveDefault(AudioManager *audio_manager) {
    // as the module did inside WebRTC: OpenSL ES where the device has low latency paths, Java audio otherwise
    // (AAudio was never built into the app)
    if (audio_manager->IsLowLatencyPlayoutSupported() && audio_manager->IsLowLatencyRecordSupported()) {
        return LegacyAudioLayer::OpenSLESAudio;
    }
    if (audio_manager->IsLowLatencyPlayoutSupported()) {
        return LegacyAudioLayer::JavaInputAndOpenSLESOutputAudio;
    }
    return LegacyAudioLayer::JavaAudio;
}

AudioDeviceModule::AudioLayer ToWebRtcLayer(LegacyAudioLayer layer) {
    switch (layer) {
        case LegacyAudioLayer::OpenSLESAudio:
            return AudioDeviceModule::kAndroidOpenSLESAudio;
        case LegacyAudioLayer::JavaInputAndOpenSLESOutputAudio:
            return AudioDeviceModule::kAndroidJavaInputAndOpenSLESOutputAudio;
        default:
            return AudioDeviceModule::kAndroidJavaAudio;
    }
}

}  // namespace

scoped_refptr<AudioDeviceModule> CreateLegacyAudioDeviceModule(const Environment &env, LegacyAudioLayer layer) {
    if (!JVM::GetInstance()) {
        RTC_LOG(LS_ERROR) << "legacy ADM: JVM is not initialized";
        return nullptr;
    }
    // the platform device keeps a pointer to the manager; the module owns both
    auto holder = std::make_unique<AudioManager>();
    AudioManager *audio_manager = holder.get();
    if (layer == LegacyAudioLayer::PlatformDefault) {
        layer = ResolveDefault(audio_manager);
    }
    const AudioDeviceModule::AudioLayer webrtc_layer = ToWebRtcLayer(layer);
    std::unique_ptr<AudioDeviceGeneric> device;
    switch (layer) {
        case LegacyAudioLayer::OpenSLESAudio:
            device = std::make_unique<AudioDeviceTemplate<OpenSLESRecorder, OpenSLESPlayer>>(webrtc_layer, audio_manager);
            break;
        case LegacyAudioLayer::JavaInputAndOpenSLESOutputAudio:
            device = std::make_unique<AudioDeviceTemplate<AudioRecordJni, OpenSLESPlayer>>(webrtc_layer, audio_manager);
            break;
        case LegacyAudioLayer::ScreenAudio:
            device = std::make_unique<AudioDeviceTemplate<AudioScreenRecordJni, AudioTrackJni>>(webrtc_layer, audio_manager);
            break;
        case LegacyAudioLayer::MergedScreenAudio:
            device = std::make_unique<AudioDeviceTemplate<AudioMergedScreenRecordJni, AudioTrackJni>>(webrtc_layer, audio_manager);
            break;
        case LegacyAudioLayer::JavaAudio:
        default:
            device = std::make_unique<AudioDeviceTemplate<AudioRecordJni, AudioTrackJni>>(webrtc_layer, audio_manager);
            break;
    }
    auto module = make_ref_counted<LegacyAudioDeviceModule>(env, webrtc_layer, std::move(holder), std::move(device));
    if (module->CheckPlatform() == -1 || module->AttachAudioBuffer() == -1) {
        return nullptr;
    }
    RTC_LOG(LS_INFO) << "legacy ADM: created, layer " << static_cast<int>(layer);
    return module;
}

void InitializeLegacyAudioDevice(JavaVM *jvm) {
    JVM::Initialize(jvm);
}

}  // namespace legacy_adm
}  // namespace webrtc
