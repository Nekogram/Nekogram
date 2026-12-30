#include "frame_writer.h"

#include <cstring>

#include <libyuv.h>

#include "../gifvideo/trace.h"

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavutil/frame.h>
#include <libavutil/macros.h>
#include <libavutil/mem.h>
#include <libswscale/swscale.h>
}

namespace videoframe {

void PlanarImage::allocate(int width, int height, int bytesPerSample) {
    int chromaWidth = (width + 1) / 2, chromaHeight = (height + 1) / 2;
    size_t lumaSize = (size_t) width * height * bytesPerSample;
    size_t chromaSize = (size_t) chromaWidth * chromaHeight * bytesPerSample;
    if (memory.size() < lumaSize + 2 * chromaSize) {
        memory.resize(lumaSize + 2 * chromaSize);
    }
    view.data[0] = memory.data();
    view.data[1] = view.data[0] + lumaSize;
    view.data[2] = view.data[1] + chromaSize;
    view.stride[0] = width;
    view.stride[1] = view.stride[2] = chromaWidth;
    view.width = width;
    view.height = height;
}

YuvMatrix matrixOf(int avColorSpace) {
    switch (avColorSpace) {
        case AVCOL_SPC_BT709:
            return YuvMatrix::Bt709;
        case AVCOL_SPC_BT2020_NCL:
        case AVCOL_SPC_BT2020_CL:
            return YuvMatrix::Bt2020;
        default:
            return YuvMatrix::Bt601;
    }
}

bool isFullRange(const AVFrame *frame) {
    return frame->color_range == AVCOL_RANGE_JPEG || frame->format == AV_PIX_FMT_YUVJ420P ||
           frame->format == AV_PIX_FMT_YUVJ422P || frame->format == AV_PIX_FMT_YUVJ444P;
}

namespace {

// Pixels are RGBA in memory. libyuv's ARGB functions write BGRA, so they are called with the U and V planes swapped
// together with the matching kYvu* constants (that is how libyuv's own *ToABGR functions are built).
const libyuv::YuvConstants *yvuConstants(YuvMatrix matrix, bool fullRange) {
    switch (matrix) {
        case YuvMatrix::Bt709:
            return fullRange ? &libyuv::kYvuF709Constants : &libyuv::kYvuH709Constants;
        case YuvMatrix::Bt2020:
            return fullRange ? &libyuv::kYvuV2020Constants : &libyuv::kYvu2020Constants;
        case YuvMatrix::Bt601:
        default:
            return fullRange ? &libyuv::kYvuJPEGConstants : &libyuv::kYvuI601Constants;
    }
}

const libyuv::YuvConstants *yvuConstants(const AVFrame *frame) {
    return yvuConstants(matrixOf(frame->colorspace), isFullRange(frame));
}

PlanarView frameView(const AVFrame *frame, int bytesPerSample) {
    PlanarView view;
    for (int i = 0; i < 3; i++) {
        view.data[i] = frame->data[i];
        view.stride[i] = frame->linesize[i] / bytesPerSample;
    }
    view.width = frame->width;
    view.height = frame->height;
    return view;
}

void scalePlanar(const PlanarView &src, PlanarImage &dst, int width, int height, libyuv::FilterMode filter, bool wide) {
    dst.allocate(width, height, wide ? 2 : 1);
    const PlanarView &out = dst.view;
    if (wide) {
        libyuv::I420Scale_16(
            (const uint16_t *) src.data[0], src.stride[0],
            (const uint16_t *) src.data[1], src.stride[1],
            (const uint16_t *) src.data[2], src.stride[2],
            src.width, src.height,
            (uint16_t *) out.data[0], out.stride[0],
            (uint16_t *) out.data[1], out.stride[1],
            (uint16_t *) out.data[2], out.stride[2],
            width, height, filter
        );
    } else {
        libyuv::I420Scale(
            src.data[0], src.stride[0],
            src.data[1], src.stride[1],
            src.data[2], src.stride[2],
            src.width, src.height,
            (uint8_t *) out.data[0], out.stride[0],
            (uint8_t *) out.data[1], out.stride[1],
            (uint8_t *) out.data[2], out.stride[2],
            width, height, filter
        );
    }
}

// Scales a YUV 4:2:0 image to width x height in the scratch buffers. libyuv's box filter is fast only for exact 2x and
// 4x reductions, and its bilinear filter skips source pixels below half size, so larger reductions first box-reduce
// by powers of two and finish with bilinear. 16-bit images reduce in 2x steps: the 4x 16-bit box has no fast path.
PlanarView scaleToSize(FrameScratch &scratch, PlanarView src, int width, int height, bool wide) {
    ScopedTrace trace("frame scale");
    int next = 0;
    while (src.width / 2 >= width && src.height / 2 >= height) {
        int step = !wide && src.width / 4 >= width && src.height / 4 >= height ? 4 : 2;
        PlanarImage &out = scratch.planes[next];
        next ^= 1;
        scalePlanar(src, out, src.width / step, src.height / step, libyuv::kFilterBox, wide);
        src = out.view;
    }
    if (src.width != width || src.height != height) {
        PlanarImage &out = scratch.planes[next];
        scalePlanar(src, out, width, height, libyuv::kFilterBilinear, wide);
        src = out.view;
    }
    return src;
}

// Writes the frame scaled to width x height as RGBA. Returns false for the formats and cases left to swscale.
bool writeRgbaWithLibyuv(FrameScratch &scratch, const AVFrame *frame, uint8_t *pixels, int stride, int width,
                         int height) {
    const bool scaled = frame->width != width || frame->height != height;
    switch (frame->format) {
        case AV_PIX_FMT_YUV420P:
        case AV_PIX_FMT_YUVJ420P: {
            PlanarView src = frameView(frame, 1);
            if (scaled) {
                src = scaleToSize(scratch, src, width, height, false);
            }
            return writeI420Rgba(src, matrixOf(frame->colorspace), isFullRange(frame), pixels, stride);
        }
        case AV_PIX_FMT_YUV420P10LE: {
            PlanarView src = frameView(frame, 2);
            if (scaled) {
                src = scaleToSize(scratch, src, width, height, true);
            }
            libyuv::I010ToARGBMatrix(
                (const uint16_t *) src.data[0], src.stride[0],
                (const uint16_t *) src.data[2], src.stride[2],
                (const uint16_t *) src.data[1], src.stride[1],
                pixels, stride,
                yvuConstants(frame),
                width, height
            );
            return true;
        }
        case AV_PIX_FMT_YUV422P:
        case AV_PIX_FMT_YUVJ422P:
            if (scaled) {
                return false;
            }
            libyuv::I422ToARGBMatrix(
                frame->data[0], frame->linesize[0],
                frame->data[2], frame->linesize[2],
                frame->data[1], frame->linesize[1],
                pixels, stride,
                yvuConstants(frame),
                width, height
            );
            return true;
        case AV_PIX_FMT_YUV444P:
        case AV_PIX_FMT_YUVJ444P:
            if (scaled) {
                return false;
            }
            libyuv::I444ToARGBMatrix(
                frame->data[0], frame->linesize[0],
                frame->data[2], frame->linesize[2],
                frame->data[1], frame->linesize[1],
                pixels, stride,
                yvuConstants(frame),
                width, height
            );
            return true;
        case AV_PIX_FMT_YUVA420P:
            if (scaled) {
                return false;
            }
            libyuv::I420AlphaToARGBMatrix(
                frame->data[0], frame->linesize[0],
                frame->data[2], frame->linesize[2],
                frame->data[1], frame->linesize[1],
                frame->data[3], frame->linesize[3],
                pixels, stride,
                &libyuv::kYvuI601Constants,
                width, height,
                1
            );
            return true;
        case AV_PIX_FMT_BGRA:
            if (scaled) {
                return false;
            }
            libyuv::ABGRToARGB(
                frame->data[0], frame->linesize[0],
                pixels, stride,
                width, height
            );
            return true;
        default:
            return false;
    }
}

// Formats and scaled cases libyuv does not handle here.
bool writeRgbaWithSws(FrameScratch &scratch, const AVFrame *frame, const AVCodecContext *codec, uint8_t *pixels,
                      int stride, int width, int height) {
    SwsContext *sws = nullptr;
    if (frame->format > AV_PIX_FMT_NONE && frame->format < AV_PIX_FMT_NB && frame->format != AV_PIX_FMT_YUVA420P) {
        sws = scratch.sws.get(frame->width, frame->height, (AVPixelFormat) frame->format, width, height, AV_PIX_FMT_RGBA);
    } else if (codec != nullptr && codec->pix_fmt > AV_PIX_FMT_NONE && codec->pix_fmt < AV_PIX_FMT_NB &&
               frame->format != AV_PIX_FMT_YUVA420P) {
        sws = scratch.sws.get(codec->width, codec->height, codec->pix_fmt, width, height, AV_PIX_FMT_RGBA);
    }
    if (sws == nullptr) {
        return false;
    }

    if (((intptr_t) pixels) % 16 == 0) {
        uint8_t *dstData[1] = {pixels};
        int dstStride[1] = {stride};
        sws_scale(sws, frame->data, frame->linesize, 0, frame->height, dstData, dstStride);
        return true;
    }

    // swscale wants 16-byte aligned rows: convert into an aligned buffer and copy.
    int alignedStride = FFALIGN(width * 4, 16);
    int bufferSize = alignedStride * height;
    uint8_t *aligned = (uint8_t *) av_malloc(bufferSize);
    if (aligned == nullptr) {
        return false;
    }
    uint8_t *dstData[1] = {aligned};
    int dstStride[1] = {alignedStride};
    sws_scale(sws, frame->data, frame->linesize, 0, frame->height, dstData, dstStride);
    if (alignedStride == stride) {
        memcpy(pixels, aligned, bufferSize);
    } else {
        const uint8_t *src = aligned;
        uint8_t *dst = pixels;
        int rowBytes = width * 4;
        for (int i = 0; i < height; i++) {
            memcpy(dst, src, rowBytes);
            src += alignedStride;
            dst += stride;
        }
    }
    av_free(aligned);
    return true;
}

libyuv::RotationMode rotationMode(int degrees) {
    switch (degrees) {
        case 90:
            return libyuv::kRotate90;
        case 180:
            return libyuv::kRotate180;
        case 270:
            return libyuv::kRotate270;
        default:
            return libyuv::kRotate0;
    }
}

const int *swsCoefficients(AVColorSpace colorSpace) {
    switch (colorSpace) {
        case AVCOL_SPC_BT709:
            return sws_getCoefficients(SWS_CS_ITU709);
        case AVCOL_SPC_BT2020_NCL:
        case AVCOL_SPC_BT2020_CL:
            return sws_getCoefficients(SWS_CS_BT2020);
        default:
            return sws_getCoefficients(SWS_CS_ITU601);
    }
}

// Any format libyuv has no I420 path for, through swscale into a new frame, keeping the frame's matrix and range.
AVFrame *convertWithSws(FrameScratch &scratch, const AVFrame *frame) {
    SwsContext *sws = scratch.sws.get(frame->width, frame->height, (AVPixelFormat) frame->format,
                                      frame->width, frame->height, AV_PIX_FMT_YUV420P);
    if (sws == nullptr) {
        return nullptr;
    }
    const int range = frame->color_range == AVCOL_RANGE_JPEG ? 1 : 0;
    const int *coefficients = swsCoefficients(frame->colorspace);
    if (sws_setColorspaceDetails(sws, coefficients, range, coefficients, range, 0, 1 << 16, 1 << 16) < 0) {
        return nullptr;
    }
    AVFrame *converted = av_frame_alloc();
    if (converted == nullptr) {
        return nullptr;
    }
    converted->format = AV_PIX_FMT_YUV420P;
    converted->width = frame->width;
    converted->height = frame->height;
    if (av_frame_get_buffer(converted, 0) < 0 ||
        sws_scale(sws, frame->data, frame->linesize, 0, frame->height, converted->data, converted->linesize) <= 0) {
        av_frame_free(&converted);
        return nullptr;
    }
    return converted;
}

}  // namespace

bool writeFrameRgba(FrameScratch &scratch, const AVFrame *frame, const AVCodecContext *codec, uint8_t *pixels,
                    int stride, int width, int height) {
    {
        ScopedTrace trace("frame to rgba");
        if (writeRgbaWithLibyuv(scratch, frame, pixels, stride, width, height)) {
            return true;
        }
    }
    ScopedTrace trace("frame to rgba sws");
    return writeRgbaWithSws(scratch, frame, codec, pixels, stride, width, height);
}

bool writeI420Rgba(const PlanarView &src, YuvMatrix matrix, bool fullRange, uint8_t *pixels, int stride) {
    return libyuv::I420ToARGBMatrix(
        src.data[0], src.stride[0],
        src.data[2], src.stride[2],
        src.data[1], src.stride[1],
        pixels, stride,
        yvuConstants(matrix, fullRange),
        src.width, src.height
    ) == 0;
}

size_t i420Size(int width, int height) {
    return (size_t) width * height + 2 * (size_t) ((width + 1) / 2) * ((height + 1) / 2);
}

bool writeFrameI420(FrameScratch &scratch, const AVFrame *frame, int rotation, uint8_t *dst, size_t capacity) {
    ScopedTrace trace("frame to i420");
    if (frame->width <= 0 || frame->height <= 0) {
        return false;
    }
    const libyuv::RotationMode rotate = rotationMode(rotation);
    const bool swap = rotate == libyuv::kRotate90 || rotate == libyuv::kRotate270;
    const int width = swap ? frame->height : frame->width;
    const int height = swap ? frame->width : frame->height;
    if (dst == nullptr || capacity < i420Size(width, height)) {
        return false;
    }
    const int strideY = width, strideUv = (width + 1) / 2;
    uint8_t *y = dst;
    uint8_t *u = y + (size_t) strideY * height;
    uint8_t *v = u + (size_t) strideUv * ((height + 1) / 2);

    PlanarView src = frameView(frame, 1);
    AVFrame *converted = nullptr;
    if (frame->format == AV_PIX_FMT_YUV420P10LE) {
        // 10-bit to 8-bit with libyuv: straight into dst, or into scratch when a rotation follows.
        PlanarView wide = frameView(frame, 2);
        if (rotate == libyuv::kRotate0) {
            return libyuv::I010ToI420((const uint16_t *) wide.data[0], wide.stride[0],
                                      (const uint16_t *) wide.data[1], wide.stride[1],
                                      (const uint16_t *) wide.data[2], wide.stride[2],
                                      y, strideY, u, strideUv, v, strideUv, frame->width, frame->height) == 0;
        }
        PlanarImage &narrow = scratch.planes[0];
        narrow.allocate(frame->width, frame->height, 1);
        if (libyuv::I010ToI420((const uint16_t *) wide.data[0], wide.stride[0],
                               (const uint16_t *) wide.data[1], wide.stride[1],
                               (const uint16_t *) wide.data[2], wide.stride[2],
                               (uint8_t *) narrow.view.data[0], narrow.view.stride[0],
                               (uint8_t *) narrow.view.data[1], narrow.view.stride[1],
                               (uint8_t *) narrow.view.data[2], narrow.view.stride[2],
                               frame->width, frame->height) != 0) {
            return false;
        }
        src = narrow.view;
    } else if (frame->format != AV_PIX_FMT_YUV420P && frame->format != AV_PIX_FMT_YUVJ420P) {
        converted = convertWithSws(scratch, frame);
        if (converted == nullptr) {
            return false;
        }
        src = frameView(converted, 1);
    }
    int result = libyuv::I420Rotate(src.data[0], src.stride[0], src.data[1], src.stride[1], src.data[2], src.stride[2],
                                    y, strideY, u, strideUv, v, strideUv, frame->width, frame->height, rotate);
    av_frame_free(&converted);
    return result == 0;
}

}  // namespace videoframe
