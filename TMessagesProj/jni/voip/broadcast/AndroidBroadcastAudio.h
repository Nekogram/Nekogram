#ifndef TGCALLS_ANDROID_BROADCAST_AUDIO_H
#define TGCALLS_ANDROID_BROADCAST_AUDIO_H

#include "BroadcastAudioCore.h"

#include <cstddef>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace tgcalls {

// Listener-format broadcast audio for one group call: the shared audio core
// (copied from tgcalls macos/Sources) behind a lock, so its control calls may
// come from the listener session's thread, the media thread and the UI thread.
// render() runs on the audio device's thread without the lock, as the core allows.
class AndroidBroadcastAudio {
public:
    AndroidBroadcastAudio();

    // Device thread: overwrites the call's playout block while active.
    void render(int16_t *samples, size_t frames, size_t channels, uint32_t sampleRate);

    // Any thread. The part's audio duration in ms, or -1 when it is not a listener-audio part.
    static int probe(const uint8_t *data, size_t size);

    // Decodes the part (outside the lock, with a fresh decoder) and queues it as segment timestampMs.
    bool deliver(int64_t timestampMs, const uint8_t *data, size_t size);
    bool play(int64_t timestampMs, int64_t startUs, int32_t offsetMs);
    void setActive(bool active);
    void reset();
    void setVolume(uint32_t ssrc, float gain);
    std::vector<broadcast_audio::Level> takeLevels();
    bool isActive();

private:
    std::mutex _mutex;
    std::unique_ptr<broadcast_audio::Core> _core;
};

} // namespace tgcalls

#endif
