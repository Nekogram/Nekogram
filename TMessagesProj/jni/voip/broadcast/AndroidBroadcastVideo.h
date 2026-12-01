#ifndef TGCALLS_ANDROID_BROADCAST_VIDEO_H
#define TGCALLS_ANDROID_BROADCAST_VIDEO_H

#include "api/video/video_frame.h"
#include "api/video/video_sink_interface.h"
#include "rtc_base/thread.h"

#include <cstdint>
#include <deque>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace rtc {
class Thread;
}

namespace broadcast_media {
class VideoDecoder;
class VideoPart;
}

namespace tgcalls {

// Listener-format broadcast video for one group call. Each endpoint has its own
// decoder (tgcalls' portable BroadcastVideoDecoder) on one worker thread, which
// is the decoder's serial queue. The tiles follow the listener controller's
// plays, the same ones the audio core gets, so picture and sound change segment
// together; frames go to the sinks the call UI registered for the endpoints.
class AndroidBroadcastVideo : public std::enable_shared_from_this<AndroidBroadcastVideo> {
public:
    AndroidBroadcastVideo();
    ~AndroidBroadcastVideo();

    // Any thread.
    void setSink(std::string const &endpointId, std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> sink);
    void removeSink(std::string const &endpointId);
    void clearSinks();

    // Any thread. The part is opened on the worker; a part delivered again for the
    // same segment and endpoint (a higher quality) replaces the earlier one.
    void deliver(int64_t timestampMs, std::vector<uint8_t> &&data);
    void play(int64_t timestampMs, int64_t startUs, int32_t offsetMs);
    // Drops every part and play; the decoders go with their endpoints.
    void reset();
    // Stops the worker; call before the last reference goes away.
    void stop();

private:
    struct Play {
        int64_t timestampMs = 0;
        int64_t startUs = 0;
        int32_t offsetMs = 0;
    };

    struct Endpoint {
        std::shared_ptr<broadcast_media::VideoDecoder> decoder;
        std::map<int64_t, std::unique_ptr<broadcast_media::VideoPart>> parts;
        int64_t shownTimestampMs = -1;
        int shownIndex = -1;
    };

    void post(std::function<void(AndroidBroadcastVideo &)> task);
    void ensureTicking();
    void tick();
    std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>> sinkFor(std::string const &endpointId);

    std::unique_ptr<webrtc::Thread> _thread;
    std::mutex _sinksMutex;
    std::map<std::string, std::shared_ptr<webrtc::VideoSinkInterface<webrtc::VideoFrame>>> _sinks;

    // Worker thread only.
    std::map<std::string, Endpoint> _endpoints;
    std::deque<Play> _plays;
    bool _ticking = false;
};

} // namespace tgcalls

#endif
