#pragma once

// Writing a decoded AVFrame into a caller's buffer: RGBA for bitmaps (AnimatedFileDrawable) and tightly packed I420 for
// media3's output buffers. libyuv where it has a path for the format, swscale for the rest.

#include <cstddef>
#include <cstdint>
#include <vector>

#include "../gifvideo/sws_context_holder.h"

struct AVFrame;
struct AVCodecContext;

namespace videoframe {

struct PlanarView {
    const uint8_t *data[3] = {};
    int stride[3] = {};
    int width = 0;
    int height = 0;
};

// Scratch YUV 4:2:0 image reused across frames; the memory only grows.
struct PlanarImage {
    std::vector<uint8_t> memory;
    PlanarView view;

    void allocate(int width, int height, int bytesPerSample);
};

// The YUV to RGB matrix of a video.
enum class YuvMatrix { Bt601, Bt709, Bt2020 };

// The matrix for an AVColorSpace value (BT.601 for unknown ones).
YuvMatrix matrixOf(int avColorSpace);

// Whether the frame uses the full 0-255 range (JPEG range or a YUVJ format) rather than the limited one.
bool isFullRange(const AVFrame *frame);

// What one decoder keeps between frames: the scaling buffers and the swscale context. Not shared between threads.
struct FrameScratch {
    PlanarImage planes[2];
    SwsContextHolder sws;
};

// The frame scaled to width x height as RGBA (Android bitmap order). codec only stands in for a frame without a
// format. Returns false when nothing was written.
bool writeFrameRgba(FrameScratch &scratch, const AVFrame *frame, const AVCodecContext *codec, uint8_t *pixels,
                    int stride, int width, int height);

// I420 planes as RGBA (Android bitmap and RGBA_8888 window order), same size.
bool writeI420Rgba(const PlanarView &src, YuvMatrix matrix, bool fullRange, uint8_t *pixels, int stride);

// Bytes of a tightly packed I420 image: Y stride width, U and V stride (width + 1) / 2.
size_t i420Size(int width, int height);

// The frame as tightly packed I420 into dst, rotated by rotation degrees (0, 90, 180, 270): width and height of the
// result are swapped for 90 and 270. dst must hold i420Size of the result. Keeps the frame's matrix and range.
bool writeFrameI420(FrameScratch &scratch, const AVFrame *frame, int rotation, uint8_t *dst, size_t capacity);

}  // namespace videoframe
