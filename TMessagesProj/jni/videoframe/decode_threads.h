#pragma once

#include <algorithm>
#include <cstdint>

extern "C" {
#include <libavutil/cpu.h>
}

namespace videoframe {

// Frame threads for decoding a video of width x height: one per two million pixels, at most half the cores minus one,
// so several decoders at once leave cores to the UI. Each thread delays output by a frame and keeps its own frame
// buffers, so small videos stay single-threaded. An unknown size gets the most allowed.
inline int decodeThreads(int width, int height) {
    const int maxThreads = std::max(1, av_cpu_count() / 2 - 1);
    if (width <= 0 || height <= 0) {
        return maxThreads;
    }
    const int64_t pixels = (int64_t) width * height;
    return (int) std::clamp<int64_t>(pixels / 2000000, 1, maxThreads);
}

}  // namespace videoframe
