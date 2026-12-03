#ifndef TELEGRAM_VOIP_CALL_AUDIO_DEVICE_MODULE_H
#define TELEGRAM_VOIP_CALL_AUDIO_DEVICE_MODULE_H

#include <jni.h>

#include <functional>

#include "api/scoped_refptr.h"
#include "api/audio/audio_device.h"

namespace webrtc {
class TaskQueueFactory;
}

namespace tgvoip {

// The call ADM, chosen per call by org.telegram.messenger.voip.CallAudioDevice (values match its MODE_*).
enum class CallAudioDeviceMode : int {
    // WebRTC sdk JavaAudioDeviceModule, built in Java by CallAudioDevice.createJavaModule().
    Java = 1,
    // WebRTC sdk OpenSL ES ADM.
    OpenSLES = 2,
};

using AudioDeviceModuleFactory = std::function<webrtc::scoped_refptr<webrtc::AudioDeviceModule>(webrtc::TaskQueueFactory *)>;

// Caches the Java class; call on a Java thread before the first call starts.
void InitCallAudioDevice(JNIEnv *env);

// The factory for tgcalls' Descriptor/GroupInstanceDescriptor::createAudioDeviceModule. tgcalls has no ADM of its own
// on Android, so every call needs one; a module that cannot be created falls back to the other one.
AudioDeviceModuleFactory CreateCallAudioDeviceModuleFactory(int mode);

} // namespace tgvoip

#endif // TELEGRAM_VOIP_CALL_AUDIO_DEVICE_MODULE_H
