// Parts captured from a live broadcast (run.py --captured <dir>): files named
// <timestampMs>_<videoChannel>_<videoQuality>.part, channel 0 for listener audio. Skipped when
// none were pushed. They are not kept in the repository (a broadcast's video shows whatever was
// on screen).

#include "BroadcastListenerAudio.h"
#include "BroadcastPartHeader.h"
#include "BroadcastVideoDecoder.h"
#include "DeviceTestSupport.h"
#include "TestRunner.h"

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <dirent.h>
#include <map>
#include <set>
#include <string>
#include <vector>

using namespace broadcast_media;
using voip_device_test::readFixture;

namespace {

struct CapturedPart {
    int64_t timestampMs = 0;
    int videoChannel = 0;
    int videoQuality = 0;
    std::string name;
};

std::vector<CapturedPart> capturedParts() {
    std::vector<CapturedPart> result;
    DIR *dir = opendir((voip_device_test::fixturesDir() + "/captured").c_str());
    if (!dir) {
        return result;
    }
    while (dirent *entry = readdir(dir)) {
        CapturedPart part;
        long long timestamp = 0;
        if (std::sscanf(entry->d_name, "%lld_%d_%d.part", &timestamp, &part.videoChannel, &part.videoQuality) == 3) {
            part.timestampMs = timestamp;
            part.name = std::string("captured/") + entry->d_name;
            result.push_back(part);
        }
    }
    closedir(dir);
    std::sort(result.begin(), result.end(), [](CapturedPart const &a, CapturedPart const &b) {
        return a.timestampMs < b.timestampMs;
    });
    return result;
}

double millisecondsSince(std::chrono::steady_clock::time_point start) {
    return std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - start).count();
}

} // namespace

TEST(capturedListenerAudioPartsDecode) {
    std::map<int64_t, ListenerAudioInfo> infos;
    int parts = 0;
    int withAudio = 0;
    std::set<uint32_t> ssrcs;
    double slowest = 0.0;
    for (auto const &part : capturedParts()) {
        if (part.videoChannel != 0) {
            continue;
        }
        parts++;
        const auto data = readFixture(part.name);
        const auto info = readListenerAudioInfo(data.data(), data.size());
        EXPECT_TRUE(info.has_value());
        const auto start = std::chrono::steady_clock::now();
        const auto decoded = decodeListenerAudio(data.data(), data.size());
        slowest = std::max(slowest, millisecondsSince(start));
        EXPECT_TRUE(decoded.has_value());
        if (!info || !decoded) {
            std::printf("    %s: unreadable\n", part.name.c_str());
            continue;
        }
        infos[part.timestampMs] = *info;
        EXPECT_EQ(info->durationMs, decoded->durationMs);
        // a part is one second; its audio never runs past its duration
        EXPECT_TRUE(decoded->durationMs <= 1100);
        for (auto const &entry : decoded->ssrcs) {
            ssrcs.insert(entry.ssrc);
            EXPECT_TRUE(entry.startSample + entry.samples.size() <= (size_t)decoded->durationMs * 48 + 960);
        }
        if (!decoded->ssrcs.empty()) {
            withAudio++;
        }
    }
    std::printf("    %d audio parts, %d with speakers, %zu ssrcs, slowest decode %.1f ms\n", parts, withAudio, ssrcs.size(), slowest);
}

TEST(capturedVideoPartsPlayInOrder) {
    // the endpoints each audio part names, to check video headers against
    std::map<int64_t, std::set<std::string>> endpointsAt;
    for (auto const &part : capturedParts()) {
        if (part.videoChannel == 0) {
            const auto data = readFixture(part.name);
            if (const auto info = readListenerAudioInfo(data.data(), data.size())) {
                for (auto const &entry : info->videoChannels) {
                    endpointsAt[part.timestampMs].insert(entry.first);
                }
            }
        }
    }
    // one decoder per channel and quality, its parts played in segment order, as the app does
    std::map<std::pair<int, int>, std::shared_ptr<VideoDecoder>> decoders;
    std::map<std::pair<int, int>, int> frameCounts;
    double slowest = 0.0;
    for (auto const &part : capturedParts()) {
        if (part.videoChannel == 0) {
            continue;
        }
        const auto key = std::make_pair(part.videoChannel, part.videoQuality);
        auto &decoder = decoders[key];
        if (!decoder) {
            decoder = std::make_shared<VideoDecoder>(false);
        }
        const auto data = readFixture(part.name);
        const auto header = parsePartHeader(data.data(), data.size());
        EXPECT_TRUE(header.has_value());
        const auto start = std::chrono::steady_clock::now();
        auto video = VideoPart::open(decoder, data.data(), data.size());
        EXPECT_TRUE(video != nullptr);
        if (!header || !video) {
            std::printf("    %s: unreadable\n", part.name.c_str());
            continue;
        }
        const auto endpoints = endpointsAt.find(part.timestampMs);
        if (endpoints != endpointsAt.end()) {
            EXPECT_TRUE(endpoints->second.count(video->endpointId()) == 1);
        }
        // walk the part at 100 fps: indices never go back, sizes stay the same
        int lastIndex = -1;
        int width = 0;
        int height = 0;
        bool consistent = true;
        for (int step = 0; step <= 100; step++) {
            const auto frame = video->frameAt(step / 100.0);
            if (!frame) {
                consistent = false;
                break;
            }
            consistent = consistent && frame->index >= lastIndex && frame->pixelBuffer == nullptr;
            consistent = consistent && frame->y.size() >= (size_t)frame->width * frame->height;
            if (width == 0) {
                width = frame->width;
                height = frame->height;
            }
            consistent = consistent && frame->width == width && frame->height == height;
            lastIndex = frame->index;
        }
        slowest = std::max(slowest, millisecondsSince(start));
        EXPECT_TRUE(consistent);
        frameCounts[key] += lastIndex + 1;
    }
    for (auto const &entry : decoders) {
        std::printf("    channel %d quality %d: %d frames, %d codec creations, %d skipped\n", entry.first.first, entry.first.second,
                    frameCounts[entry.first], entry.second->codecCreations(), entry.second->skippedFrames());
        EXPECT_EQ(0, entry.second->skippedFrames());
    }
    std::printf("    slowest part %.1f ms\n", slowest);
}
