#include "AndroidBroadcastAudio.h"

#include "BroadcastListenerAudio.h"

namespace tgcalls {

// The core's default clock is steady_clock (CLOCK_MONOTONIC on Android), the
// same clock as Java's System.nanoTime(), which the listener controller uses.
AndroidBroadcastAudio::AndroidBroadcastAudio() :
_core(std::make_unique<broadcast_audio::Core>()) {
}

void AndroidBroadcastAudio::render(int16_t *samples, size_t frames, size_t channels, uint32_t sampleRate) {
    _core->render(samples, frames, channels, sampleRate);
}

int AndroidBroadcastAudio::probe(const uint8_t *data, size_t size) {
    const auto info = broadcast_media::readListenerAudioInfo(data, size);
    return info ? info->durationMs : -1;
}

bool AndroidBroadcastAudio::deliver(int64_t timestampMs, const uint8_t *data, size_t size) {
    const auto decoded = broadcast_media::decodeListenerAudio(data, size);
    if (!decoded) {
        return false;
    }
    std::lock_guard<std::mutex> lock(_mutex);
    return broadcast_media::enqueueListenerAudio(*_core, timestampMs, *decoded);
}

bool AndroidBroadcastAudio::play(int64_t timestampMs, int64_t startUs, int32_t offsetMs) {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->play(timestampMs, startUs, offsetMs);
}

void AndroidBroadcastAudio::setActive(bool active) {
    std::lock_guard<std::mutex> lock(_mutex);
    _core->setActive(active);
}

void AndroidBroadcastAudio::reset() {
    std::lock_guard<std::mutex> lock(_mutex);
    _core->reset();
}

void AndroidBroadcastAudio::setVolume(uint32_t ssrc, float gain) {
    std::lock_guard<std::mutex> lock(_mutex);
    _core->setVolume(ssrc, gain);
}

std::vector<broadcast_audio::Level> AndroidBroadcastAudio::takeLevels() {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->takeLevels();
}

bool AndroidBroadcastAudio::isActive() {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->isActive();
}

} // namespace tgcalls
