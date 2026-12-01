// The listener-audio part decoder against ffmpeg's decode of the same Ogg, and the
// video part reader on parts make_fixtures.py built.

#include "BroadcastListenerAudio.h"
#include "BroadcastPartHeader.h"
#include "BroadcastVideoDecoder.h"
#include "DeviceTestSupport.h"
#include "TestRunner.h"

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <map>

using namespace broadcast_media;
using voip_device_test::readFixture;
using voip_device_test::readFixtureSamples;

namespace {

constexpr size_t kReferenceChannels = 3;

SsrcAudio const *findSsrc(DecodedListenerAudio const &audio, uint32_t ssrc) {
    for (auto const &entry : audio.ssrcs) {
        if (entry.ssrc == ssrc) {
            return &entry;
        }
    }
    return nullptr;
}

struct Comparison {
    size_t off = 0;
    int maxDifference = 0;
};

// `entry` against channel `channel` of the reference at the same positions: how many samples differ by more than 2,
// and the largest difference. Two libopus builds (the app's, the one ffmpeg on the host uses) round a little
// differently, so the match is close rather than exact.
Comparison compareToReference(SsrcAudio const &entry, std::vector<int16_t> const &reference, size_t channel, size_t from, size_t count) {
    Comparison result;
    for (size_t i = 0; i < count; i++) {
        const int expected = reference[(from + i) * kReferenceChannels + channel];
        const int actual = entry.samples[from - entry.startSample + i];
        const int difference = std::abs(expected - actual);
        if (difference > 2) {
            result.off++;
        }
        result.maxDifference = std::max(result.maxDifference, difference);
    }
    return result;
}

void expectCloseToReference(SsrcAudio const &entry, std::vector<int16_t> const &reference, size_t channel, size_t from, size_t count) {
    const auto comparison = compareToReference(entry, reference, channel, from, count);
    std::printf("    ssrc %u vs channel %zu: %zu of %zu off by more than 2, max %d\n", entry.ssrc, channel, comparison.off, count, comparison.maxDifference);
    EXPECT_TRUE(comparison.off * 1000 <= count);
    EXPECT_TRUE(comparison.maxDifference <= 8);
}

} // namespace

TEST(listenerInfoReadsDurationAndVideoChannels) {
    const auto data = readFixture("listener.ogg");
    const auto info = readListenerAudioInfo(data.data(), data.size());
    EXPECT_TRUE(info.has_value());
    if (!info) {
        return;
    }
    EXPECT_EQ(1006, info->durationMs);
    EXPECT_EQ(size_t(2), info->videoChannels.size());
    // ACTIVE_MASK 5: bits 0 and 2 for the two endpoints, as ids 1 and 3
    EXPECT_EQ(1, info->videoChannels.count("endA") ? info->videoChannels.at("endA") : -1);
    EXPECT_EQ(3, info->videoChannels.count("endB") ? info->videoChannels.at("endB") : -1);
}

TEST(listenerPartWithoutChannelMapHasNoDurationAndNoAudio) {
    const auto data = readFixture("listener_nomap.ogg");
    const auto info = readListenerAudioInfo(data.data(), data.size());
    EXPECT_TRUE(info.has_value() && info->durationMs == 0);
    const auto decoded = decodeListenerAudio(data.data(), data.size());
    EXPECT_TRUE(decoded.has_value() && decoded->ssrcs.empty() && decoded->durationMs == 0);
}

TEST(listenerDecodeFollowsTheChannelMapAndMatchesFfmpeg) {
    const auto data = readFixture("listener.ogg");
    const auto reference = readFixtureSamples("listener.ref.s16");
    const size_t frames = reference.size() / kReferenceChannels;
    EXPECT_EQ(size_t(48000), frames);
    const auto decoded = decodeListenerAudio(data.data(), data.size());
    EXPECT_TRUE(decoded.has_value());
    if (!decoded || frames == 0) {
        return;
    }
    EXPECT_EQ(1006, decoded->durationMs);
    EXPECT_EQ(size_t(4), decoded->ssrcs.size());
    const auto first = findSsrc(*decoded, 100);
    const auto second = findSsrc(*decoded, 200);
    const auto third = findSsrc(*decoded, 400);
    const auto replacement = findSsrc(*decoded, 300);
    EXPECT_TRUE(first && second && third && replacement);
    if (!first || !second || !third || !replacement) {
        return;
    }
    // 100 has channel 0 until frame 50, where 300 takes it over
    EXPECT_EQ(size_t(0), first->startSample);
    EXPECT_EQ(size_t(50 * 480), first->samples.size());
    EXPECT_EQ(size_t(50 * 480), replacement->startSample);
    EXPECT_EQ(frames, replacement->startSample + replacement->samples.size());
    EXPECT_EQ(size_t(0), second->startSample);
    EXPECT_EQ(frames, second->samples.size());
    EXPECT_EQ(frames, third->samples.size());

    expectCloseToReference(*first, reference, 0, 0, first->samples.size());
    expectCloseToReference(*replacement, reference, 0, replacement->startSample, replacement->samples.size());
    expectCloseToReference(*second, reference, 1, 0, frames);
    expectCloseToReference(*third, reference, 2, 0, frames);
}

TEST(listenerDecodeIsRepeatable) {
    const auto data = readFixture("listener.ogg");
    const auto a = decodeListenerAudio(data.data(), data.size());
    const auto b = decodeListenerAudio(data.data(), data.size());
    EXPECT_TRUE(a && b);
    if (!a || !b) {
        return;
    }
    EXPECT_EQ(a->ssrcs.size(), b->ssrcs.size());
    bool same = a->ssrcs.size() == b->ssrcs.size();
    for (size_t i = 0; same && i < a->ssrcs.size(); i++) {
        same = a->ssrcs[i].ssrc == b->ssrcs[i].ssrc && a->ssrcs[i].startSample == b->ssrcs[i].startSample && a->ssrcs[i].samples == b->ssrcs[i].samples;
    }
    EXPECT_TRUE(same);
}

TEST(listenerPartWithMoreThanEightChannelsHasNoAudio) {
    const auto data = readFixture("listener_9ch.ogg");
    EXPECT_FALSE(data.empty());
    const auto decoded = decodeListenerAudio(data.data(), data.size());
    EXPECT_TRUE(decoded.has_value() && decoded->ssrcs.empty());
}

TEST(listenerGarbageIsRejected) {
    std::vector<uint8_t> garbage(4096);
    for (size_t i = 0; i < garbage.size(); i++) {
        garbage[i] = (uint8_t)(i * 7919 + 13);
    }
    EXPECT_FALSE(decodeListenerAudio(garbage.data(), garbage.size()).has_value());
    EXPECT_FALSE(readListenerAudioInfo(garbage.data(), garbage.size()).has_value());
    EXPECT_FALSE(decodeListenerAudio(nullptr, 0).has_value());
    // a truncated part decodes what it has, or nothing, without reading past the end
    const auto data = readFixture("listener.ogg");
    const auto truncated = decodeListenerAudio(data.data(), data.size() / 2);
    if (truncated) {
        for (auto const &entry : truncated->ssrcs) {
            EXPECT_TRUE(entry.startSample + entry.samples.size() <= 48000);
        }
    }
}

TEST(partHeaderParses) {
    const auto data = readFixture("video_red.part");
    const auto header = parsePartHeader(data.data(), data.size());
    EXPECT_TRUE(header.has_value());
    if (!header) {
        return;
    }
    EXPECT_EQ(std::string("mp4"), header->container);
    EXPECT_EQ(std::string("endA"), header->endpointId);
    EXPECT_EQ(90, header->rotation);
    // signature 4, "mp4" 4, mask 4, count 4, offset 4, "endA" 8, rotation 4, extra 4
    EXPECT_EQ(size_t(36), header->sliceOffset);
    EXPECT_EQ(data.size() - 36, header->sliceSize);
}

TEST(partHeaderRejectsBadInput) {
    auto data = readFixture("video_red.part");
    EXPECT_FALSE(parsePartHeader(data.data(), 20).has_value());
    EXPECT_FALSE(parsePartHeader(data.data(), 36).has_value());
    data[0] ^= 1;
    EXPECT_FALSE(parsePartHeader(data.data(), data.size()).has_value());
}

TEST(videoPartFramesFollowPlayTime) {
    const auto data = readFixture("video_red.part");
    auto decoder = std::make_shared<VideoDecoder>(false);
    auto part = VideoPart::open(decoder, data.data(), data.size());
    EXPECT_TRUE(part != nullptr);
    if (!part) {
        return;
    }
    EXPECT_EQ(std::string("endA"), part->endpointId());
    auto frame = part->frameAt(0.0);
    EXPECT_TRUE(frame != nullptr);
    if (!frame) {
        return;
    }
    EXPECT_EQ(0, frame->index);
    EXPECT_EQ(320, frame->width);
    EXPECT_EQ(180, frame->height);
    EXPECT_EQ(90, frame->rotation);
    EXPECT_TRUE(frame->pixelBuffer == nullptr);
    // solid red in BT.601 limited range: Y 81, U 90, V 240
    EXPECT_TRUE(std::abs((int)frame->y[0] - 81) <= 3);
    EXPECT_TRUE(std::abs((int)frame->u[0] - 90) <= 3);
    EXPECT_TRUE(std::abs((int)frame->v[0] - 240) <= 3);
    // 25 fps: the frame at 0.5 s is the one at 0.48
    frame = part->frameAt(0.5);
    EXPECT_TRUE(frame && frame->index == 12);
    frame = part->frameAt(0.999);
    EXPECT_TRUE(frame && frame->index == 24);
    frame = part->frameAt(5.0);
    EXPECT_TRUE(frame && frame->index == 24);
}

TEST(videoDecoderKeepsItsCodecAcrossParts) {
    const auto red = readFixture("video_red.part");
    const auto blue = readFixture("video_blue.part");
    auto decoder = std::make_shared<VideoDecoder>(false);
    {
        auto part = VideoPart::open(decoder, red.data(), red.size());
        EXPECT_TRUE(part && part->frameAt(0.9));
    }
    auto part = VideoPart::open(decoder, blue.data(), blue.size());
    const auto frame = part ? part->frameAt(0.2) : nullptr;
    EXPECT_TRUE(frame != nullptr);
    if (frame) {
        // solid blue: Y 41, U 240, V 110
        EXPECT_TRUE(std::abs((int)frame->y[0] - 41) <= 3);
        EXPECT_TRUE(std::abs((int)frame->u[0] - 240) <= 3);
    }
    EXPECT_EQ(1, decoder->codecCreations());
    EXPECT_EQ(0, decoder->skippedFrames());
}

TEST(videoPartWithoutVideoIsRejected) {
    auto data = readFixture("video_red.part");
    // the header with the slice cut short of its moov
    EXPECT_TRUE(VideoPart::open(std::make_shared<VideoDecoder>(false), data.data(), 60) == nullptr);
    auto audio = readFixture("listener.ogg");
    EXPECT_TRUE(VideoPart::open(std::make_shared<VideoDecoder>(false), audio.data(), audio.size()) == nullptr);
}
