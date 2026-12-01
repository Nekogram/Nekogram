#ifndef TG_LEGACY_ADM_LEGACY_AUDIO_DEVICE_MODULE_H_
#define TG_LEGACY_ADM_LEGACY_AUDIO_DEVICE_MODULE_H_

#include <jni.h>

#include "api/audio/audio_device.h"
#include "api/environment/environment.h"
#include "api/scoped_refptr.h"

namespace webrtc {
namespace legacy_adm {

// The audio layers of the legacy module. The first values match AudioDeviceModule::AudioLayer.
enum class LegacyAudioLayer {
    PlatformDefault,
    JavaAudio,
    OpenSLESAudio,
    JavaInputAndOpenSLESOutputAudio,
    // the screen (MediaProjection playback capture) as the recorder
    ScreenAudio,
    // the screen mixed with the microphone as the recorder
    MergedScreenAudio,
};

// Telegram's own Android audio device (org.webrtc.voiceengine on the Java side), the one the app used with
// WebRTC M123 inside modules/audio_device/android. WebRTC removed that module; it lives here so that a server
// config can switch calls back to it. Null if the layer cannot be created or initialised.
scoped_refptr<AudioDeviceModule> CreateLegacyAudioDeviceModule(const Environment &env, LegacyAudioLayer layer);

// JNI_OnLoad: the legacy module's JVM helper and the Java classes it looks up.
void InitializeLegacyAudioDevice(JavaVM *jvm);

}  // namespace legacy_adm
}  // namespace webrtc

#endif  // TG_LEGACY_ADM_LEGACY_AUDIO_DEVICE_MODULE_H_
