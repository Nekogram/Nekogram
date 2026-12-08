// The encoders' oracle: the display list and canvas batch words twidget-bridge.cpp wrote for the C++ renderer (its
// encoders as they were, verbatim, from the client's history before the Rust renderer), on lists and batches given in
// twidget's wire form (core/src/wire.cpp decodes them). tests/encode_oracle.rs compares the Rust encoders with it.
//
// stdin: records, a tag ('L' a list, 'B' a batch), a u32 length, the wire bytes. stdout: per record a status (1, or 0
// when the wire bytes did not decode), a u32 length and the words.
#include "display_list.h"
#include "wire.h"
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <iostream>
#include <string>
#include <string_view>
#include <unordered_map>
#include <vector>

using jint = int32_t;

// A canvas batch for WidgetCanvas#run as int words, floats by their bits, in place of twlite::to_json: JSON took most of
// a canvas batch on a weak phone. One op: its kind, its clips (but Reset and PutImage), then by kind, as written here.
void putFloat(std::vector<jint> &out, float value) {
    jint bits;
    std::memcpy(&bits, &value, sizeof(bits));
    out.push_back(bits);
}

jint argbOf(const twlite::Color &c) {
    return jint((uint32_t(c.a) << 24) | (uint32_t(c.r) << 16) | (uint32_t(c.g) << 8) | c.b);
}

void putGeometry(std::vector<jint> &out, const twlite::Geometry &path) {
    out.push_back(jint(path.ops.size()));
    out.push_back(jint(path.points.size()));
    for (auto op : path.ops)
        out.push_back(jint(op));
    for (float point : path.points)
        putFloat(out, point);
}

// Bytes, little-endian in each word, after their count.
void putBytes(std::vector<jint> &out, const uint8_t *bytes, size_t size) {
    out.push_back(jint(size));
    size_t at = out.size();
    out.resize(at + (size + 3) / 4, 0);
    if (size)
        std::memcpy(out.data() + at, bytes, size);
}

void encodeCanvasOp(std::vector<jint> &out, const twlite::CanvasOp &op) {
    using Op = twlite::CanvasOp;
    out.push_back(jint(op.kind));
    if (op.kind == Op::Reset)
        return;
    if (op.kind == Op::PutImage) {
        putFloat(out, op.dx);
        putFloat(out, op.dy);
        out.push_back(op.w);
        out.push_back(op.h);
        putBytes(out, op.rgba ? op.rgba->data() : nullptr, op.rgba ? op.rgba->size() : 0);
        return;
    }
    out.push_back(op.clips ? jint(op.clips->size()) : 0);
    if (op.clips) {
        for (const auto &clip : *op.clips) {
            putGeometry(out, clip.path);
            out.push_back(clip.evenodd);
        }
    }
    if (op.kind == Op::Fill || op.kind == Op::Stroke || op.kind == Op::Clear)
        putGeometry(out, op.path);
    if (op.kind == Op::Clear)
        return;
    out.push_back(op.evenodd);
    for (float value : op.matrix)
        putFloat(out, value);
    putFloat(out, op.alpha);
    out.push_back(jint(op.composite));
    out.push_back(op.has_shadow());
    if (op.has_shadow()) {
        out.push_back(argbOf(op.shadow_color));
        putFloat(out, op.shadow_x);
        putFloat(out, op.shadow_y);
        putFloat(out, op.shadow_blur);
    }
    if (op.kind == Op::Fill || op.kind == Op::Stroke || op.kind == Op::Text) {
        out.push_back(jint(op.paint.kind));
        if (op.paint.kind == twlite::CanvasPaint::Solid) {
            out.push_back(argbOf(op.paint.color));
        } else {
            for (float value : op.paint.args)
                putFloat(out, value);
            out.push_back(jint(op.paint.stops.size()));
            for (const auto &stop : op.paint.stops) {
                putFloat(out, stop.offset);
                out.push_back(argbOf(stop.color));
            }
        }
    }
    if (op.kind == Op::Text) {
        out.push_back(op.font);
        putBytes(out, reinterpret_cast<const uint8_t *>(op.text.data()), op.text.size());
        for (float value : {op.x, op.y, op.scale_x, op.text_dx})
            putFloat(out, value);
        out.push_back(op.stroke_text);
    }
    if (op.kind == Op::Stroke || (op.kind == Op::Text && op.stroke_text)) {
        putFloat(out, op.line_width);
        out.push_back(op.line_cap);
        out.push_back(op.line_join);
        putFloat(out, op.miter_limit);
        out.push_back(jint(op.dashes.size()));
        for (float dash : op.dashes)
            putFloat(out, dash);
        putFloat(out, op.dash_offset);
    }
    if (op.kind == Op::Image) {
        out.push_back(op.canvas);
        out.push_back(op.image);
        for (float value : {op.sx, op.sy, op.sw, op.sh, op.dx, op.dy, op.dw, op.dh})
            putFloat(out, value);
        out.push_back(op.smoothing);
    }
}

// A display list for WidgetDisplayList (Java) as little-endian int words, floats by their bits, in place of
// twlite::to_json: the frame's JSON and its parse in Java cost more than the frame itself on a weak phone. Keep in step
// with WidgetDisplayList, which reads it as untrusted input.
//   header: 'TWDL', version 1, command count, flags (1: a Backdrop), word offset of the string table
//   command: kind | present << 8 (1 rect, 2 radii, 4 clip); [rect 4f] [radii 8f] [clip 4f]; then by kind:
//     FillRect, FillEllipse: argb · StrokeRect, StrokeEllipse: argb, width · Text: argb, font, x, y, string
//     Image: canvas (0/1), id · Linear, Radial, Conic: ax, ay, bx, by, stops · ClipPush: has path, [path]
//     Path: has path, [path, svg] · GroupPush: matrix 6f, opacity, hidden · Shadow: argb, ax, ay, bx, by, inset
//     FilterPush, Backdrop: filters · the pops: nothing
//   stops: n, n × (offset, argb) · filters: n, n × (kind, amount, x, y, argb)
//   path: op count, point count, ops a byte each (four to a word), points, evenodd
//   svg: flags (1 fill, 2 stroke); fill: gradient kind, then argb (0) or 7f and stops (1 linear, 2 radial);
//     stroke: argb, gradient kind [7f, stops], width, cap, join, miter, dash count, dashes, dash offset
//   string table: count, then each string as its byte length and UTF-8 bytes, padded to a word
std::string encodeDisplayList(const twlite::DisplayList &list) {
    using twlite::Cmd;
    std::vector<jint> out;
    out.reserve(list.size() * 10 + 8);
    out.insert(out.end(), {jint(0x4C445754), 1, jint(list.size()), 0, 0});
    std::vector<const std::string *> strings;
    std::unordered_map<std::string_view, jint> known;
    bool backdrop = false;
    auto stops = [&](const std::vector<twlite::Stop> &list) {
        out.push_back(jint(list.size()));
        for (const auto &stop : list) {
            putFloat(out, stop.offset);
            out.push_back(argbOf(stop.color));
        }
    };
    auto geometry = [&](const twlite::Path &path) {
        out.push_back(jint(path.ops.size()));
        out.push_back(jint(path.points.size()));
        size_t at = out.size();
        out.resize(at + (path.ops.size() + 3) / 4, 0);
        auto *bytes = reinterpret_cast<uint8_t *>(out.data() + at);
        for (size_t i = 0; i < path.ops.size(); i++)
            bytes[i] = uint8_t(path.ops[i]);
        for (float point : path.points)
            putFloat(out, point);
        out.push_back(path.evenodd);
    };
    auto gradient = [&](int kind, const float *args, const std::vector<twlite::Stop> &list) {
        out.push_back(kind);
        for (int i = 0; i < 7; i++)
            putFloat(out, args[i]);
        stops(list);
    };
    for (const auto &c : list) {
        bool rect = c.kind != Cmd::ClipPop && c.kind != Cmd::GroupPop && c.kind != Cmd::FilterPop &&
                    c.kind != Cmd::Text && c.kind != Cmd::Path;
        bool radii = c.radii.any();
        out.push_back(jint(int(c.kind) | ((rect ? 1 : 0) | (radii ? 2 : 0) | (c.has_clip ? 4 : 0)) << 8));
        if (rect)
            for (float v : {c.rect.x, c.rect.y, c.rect.w, c.rect.h})
                putFloat(out, v);
        if (radii)
            for (float v : {c.radii.tlx, c.radii.tly, c.radii.trx, c.radii.try_, c.radii.brx, c.radii.bry, c.radii.blx,
                            c.radii.bly})
                putFloat(out, v);
        if (c.has_clip)
            for (float v : {c.clip.x, c.clip.y, c.clip.w, c.clip.h})
                putFloat(out, v);
        switch (c.kind) {
        case Cmd::FillRect:
        case Cmd::FillEllipse:
            out.push_back(argbOf(c.color));
            break;
        case Cmd::StrokeRect:
        case Cmd::StrokeEllipse:
            out.push_back(argbOf(c.color));
            putFloat(out, c.width);
            break;
        case Cmd::Text: {
            out.push_back(argbOf(c.color));
            out.push_back(c.font);
            putFloat(out, c.x);
            putFloat(out, c.y);
            auto found = known.find(c.text);
            if (found == known.end()) {
                found = known.emplace(std::string_view(c.text), jint(strings.size())).first;
                strings.push_back(&c.text);
            }
            out.push_back(found->second);
            break;
        }
        case Cmd::Image:
            out.push_back(c.canvas ? 1 : 0);
            out.push_back(c.canvas ? c.canvas : c.image);
            break;
        case Cmd::Linear:
        case Cmd::Radial:
        case Cmd::Conic:
            for (float v : {c.ax, c.ay, c.bx, c.by})
                putFloat(out, v);
            stops(c.stops);
            break;
        case Cmd::ClipPush:
            out.push_back(c.path ? 1 : 0);
            if (c.path)
                geometry(*c.path);
            break;
        case Cmd::Path: {
            out.push_back(c.path ? 1 : 0);
            if (!c.path)
                break;
            const twlite::Path &p = *c.path;
            geometry(p);
            out.push_back((p.fill ? 1 : 0) | (p.stroke ? 2 : 0));
            if (p.fill) {
                if (p.gradient != 0 && p.stops.size() >= 2) {
                    const float args[] = {p.x1, p.y1, p.x2, p.y2, p.r, p.fx, p.fy};
                    gradient(p.gradient, args, p.stops);
                } else {
                    out.push_back(0);
                    out.push_back(argbOf(p.fill_color));
                }
            }
            if (p.stroke) {
                out.push_back(argbOf(p.stroke_color));
                if (p.stroke_gradient != 0 && p.stroke_stops.size() >= 2)
                    gradient(p.stroke_gradient, p.sg, p.stroke_stops);
                else
                    out.push_back(0);
                putFloat(out, p.stroke_width);
                out.push_back(p.line_cap);
                out.push_back(p.line_join);
                putFloat(out, p.miter_limit);
                out.push_back(jint(p.dashes.size()));
                for (float dash : p.dashes)
                    putFloat(out, dash);
                putFloat(out, p.dash_offset);
            }
            break;
        }
        case Cmd::GroupPush:
            for (float v : c.matrix)
                putFloat(out, v);
            putFloat(out, c.opacity);
            out.push_back(c.hidden);
            break;
        case Cmd::Shadow:
            out.push_back(argbOf(c.color));
            for (float v : {c.ax, c.ay, c.bx, c.by})
                putFloat(out, v);
            out.push_back(c.inset);
            break;
        case Cmd::FilterPush:
        case Cmd::Backdrop:
            backdrop |= c.kind == Cmd::Backdrop;
            out.push_back(c.filter ? jint(c.filter->size()) : 0);
            if (c.filter) {
                for (const auto &f : *c.filter) {
                    out.push_back(jint(f.kind));
                    putFloat(out, f.amount);
                    putFloat(out, f.x);
                    putFloat(out, f.y);
                    out.push_back(argbOf(f.color));
                }
            }
            break;
        case Cmd::ClipPop:
        case Cmd::GroupPop:
        case Cmd::FilterPop:
            break;
        }
    }
    out[3] = backdrop ? 1 : 0;
    out[4] = jint(out.size());
    out.push_back(jint(strings.size()));
    for (const std::string *text : strings)
        putBytes(out, reinterpret_cast<const uint8_t *>(text->data()), text->size());
    return std::string(reinterpret_cast<const char *>(out.data()), out.size() * sizeof(jint));
}

static bool read_exact(void *data, size_t size) { return std::fread(data, 1, size, stdin) == size; }
static void put(uint8_t status, const std::string &bytes) {
    uint32_t size = uint32_t(bytes.size());
    std::fwrite(&status, 1, 1, stdout);
    std::fwrite(&size, 4, 1, stdout);
    std::fwrite(bytes.data(), 1, bytes.size(), stdout);
}

int main() {
    twlite::wire::Caps caps;
    for (;;) {
        uint8_t tag;
        uint32_t size;
        if (!read_exact(&tag, 1) || !read_exact(&size, 4))
            break;
        std::string bytes(size, '\0');
        if (size && !read_exact(bytes.data(), size))
            return 2;
        if (tag == 'L') {
            twlite::DisplayList list;
            if (!twlite::wire::decode(bytes, caps, list)) {
                put(0, {});
                continue;
            }
            put(1, encodeDisplayList(list));
        } else {
            std::vector<twlite::CanvasOp> ops;
            if (!twlite::wire::decode(bytes, caps, ops)) {
                put(0, {});
                continue;
            }
            std::vector<jint> words;
            for (const auto &op : ops)
                encodeCanvasOp(words, op);
            put(1, std::string(reinterpret_cast<const char *>(words.data()), words.size() * sizeof(jint)));
        }
    }
    std::fflush(stdout);
    return 0;
}
