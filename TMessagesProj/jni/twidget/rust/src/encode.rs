//! The two binary forms Java reads of a frame (as twidget-bridge.cpp wrote them for the C++ renderer, word for word):
//! a display list for WidgetDisplayList and a canvas batch for WidgetCanvas#run. Little-endian 32-bit words, floats by
//! their bits. Java reads both as untrusted input; keep them in step with it.

use std::collections::HashMap;
use twidget_wire::{CanvasOp, Cmd, Color, Geometry, OpKind, PaintKind, Path, Stop};

/// Words, written as little-endian bytes.
#[derive(Debug, Default)]
pub struct Words {
    pub bytes: Vec<u8>,
}

impl Words {
    fn int(&mut self, value: i32) {
        self.bytes.extend_from_slice(&value.to_le_bytes());
    }
    fn uint(&mut self, value: u32) {
        self.bytes.extend_from_slice(&value.to_le_bytes());
    }
    fn count(&mut self, value: usize) {
        self.int(value as i32);
    }
    fn bool(&mut self, value: bool) {
        self.int(i32::from(value));
    }
    fn float(&mut self, value: f32) {
        self.uint(value.to_bits());
    }
    fn floats(&mut self, values: &[f32]) {
        for &v in values {
            self.float(v);
        }
    }
    /// Bytes after their count, padded with zeros to a word.
    fn bytes(&mut self, value: &[u8]) {
        self.count(value.len());
        self.bytes.extend_from_slice(value);
        let pad = (4 - value.len() % 4) % 4;
        self.bytes.extend(std::iter::repeat_n(0u8, pad));
    }
    fn len(&self) -> usize {
        self.bytes.len() / 4
    }
    fn set(&mut self, index: usize, value: i32) {
        self.bytes[index * 4..index * 4 + 4].copy_from_slice(&value.to_le_bytes());
    }
}

/// `v > 0` as IEEE 754 answers it (+0 < v <= +inf; never a NaN), on the bits: `Radii::any`'s eight comparisons ORed,
/// written with floats, are folded by LLVM in a release build into one that a signaling NaN in any corner makes false,
/// where the C++ (and a debug build) takes the other corners.
fn positive(v: f32) -> bool {
    let bits = v.to_bits();
    bits != 0 && bits <= 0x7F80_0000
}

fn any_radius(r: &twidget_wire::Radii) -> bool {
    [r.tlx, r.tly, r.trx, r.try_, r.brx, r.bry, r.blx, r.bly].into_iter().any(positive)
}

fn argb(c: &Color) -> u32 {
    (u32::from(c.a) << 24) | (u32::from(c.r) << 16) | (u32::from(c.g) << 8) | u32::from(c.b)
}

fn stops(out: &mut Words, list: &[Stop]) {
    out.count(list.len());
    for stop in list {
        out.float(stop.offset);
        out.uint(argb(&stop.color));
    }
}

/// A canvas geometry: op count, point count, every op a word, the points.
fn canvas_geometry(out: &mut Words, path: &Geometry) {
    out.count(path.ops.len());
    out.count(path.points.len());
    for op in &path.ops {
        out.int(i32::from(op.as_u8()));
    }
    out.floats(&path.points);
}

/// One canvas op: its kind, its clips (but Reset and PutImage), then by kind.
pub fn canvas_op(out: &mut Words, op: &CanvasOp) {
    out.int(i32::from(op.kind.as_u8()));
    if op.kind == OpKind::Reset {
        return;
    }
    if op.kind == OpKind::PutImage {
        out.float(op.dx);
        out.float(op.dy);
        out.int(op.w);
        out.int(op.h);
        out.bytes(op.rgba.as_deref().map_or(&[][..], |p| &p[..]));
        return;
    }
    match &op.clips {
        Some(clips) => {
            out.count(clips.len());
            for clip in clips.iter() {
                canvas_geometry(out, &clip.path);
                out.bool(clip.evenodd);
            }
        }
        None => out.int(0),
    }
    if matches!(op.kind, OpKind::Fill | OpKind::Stroke | OpKind::Clear) {
        canvas_geometry(out, &op.path);
    }
    if op.kind == OpKind::Clear {
        return;
    }
    out.bool(op.evenodd);
    out.floats(&op.matrix);
    out.float(op.alpha);
    out.int(i32::from(op.composite.as_u8()));
    out.bool(op.has_shadow());
    if op.has_shadow() {
        out.uint(argb(&op.shadow_color));
        out.float(op.shadow_x);
        out.float(op.shadow_y);
        out.float(op.shadow_blur);
    }
    if matches!(op.kind, OpKind::Fill | OpKind::Stroke | OpKind::Text) {
        out.int(i32::from(op.paint.kind.as_u8()));
        if op.paint.kind == PaintKind::Solid {
            out.uint(argb(&op.paint.color));
        } else {
            out.floats(&op.paint.args);
            stops(out, &op.paint.stops);
        }
    }
    if op.kind == OpKind::Text {
        out.int(op.font);
        out.bytes(&op.text);
        out.floats(&[op.x, op.y, op.scale_x, op.text_dx]);
        out.bool(op.stroke_text);
    }
    if op.kind == OpKind::Stroke || (op.kind == OpKind::Text && op.stroke_text) {
        out.float(op.line_width);
        out.int(op.line_cap);
        out.int(op.line_join);
        out.float(op.miter_limit);
        out.count(op.dashes.len());
        out.floats(&op.dashes);
        out.float(op.dash_offset);
    }
    if op.kind == OpKind::Image {
        out.int(op.canvas);
        out.int(op.image);
        out.floats(&[op.sx, op.sy, op.sw, op.sh, op.dx, op.dy, op.dw, op.dh]);
        out.bool(op.smoothing);
    }
}

pub fn canvas_batch(ops: &[CanvasOp]) -> Vec<u8> {
    let mut out = Words::default();
    for op in ops {
        canvas_op(&mut out, op);
    }
    out.bytes
}

/// A display list path: op count, point count, the ops a byte each (four to a word), the points, evenodd.
fn list_geometry(out: &mut Words, path: &Path) {
    out.count(path.ops.len());
    out.count(path.points.len());
    let ops: Vec<u8> = path.ops.iter().map(|op| op.as_u8()).collect();
    out.bytes.extend_from_slice(&ops);
    let pad = (4 - ops.len() % 4) % 4;
    out.bytes.extend(std::iter::repeat_n(0u8, pad));
    out.floats(&path.points);
    out.bool(path.evenodd);
}

fn gradient(out: &mut Words, kind: i32, args: &[f32; 7], list: &[Stop]) {
    out.int(kind);
    out.floats(args);
    stops(out, list);
}

/// A display list for WidgetDisplayList:
///   header: 'TWDL', version 1, command count, flags (1: a Backdrop), word offset of the string table
///   command: kind | present << 8 (1 rect, 2 radii, 4 clip); [rect 4f] [radii 8f] [clip 4f]; then by kind
///   (twidget-bridge.cpp has the table); string table: count, then each string as its byte length and bytes.
pub fn display_list(list: &[twidget_wire::Command]) -> Vec<u8> {
    let mut out = Words { bytes: Vec::with_capacity(list.len() * 40 + 32) };
    for word in [0x4C44_5754, 1, list.len() as i32, 0, 0] {
        out.int(word);
    }
    let mut strings: Vec<&[u8]> = Vec::new();
    let mut known: HashMap<&[u8], i32> = HashMap::new();
    let mut backdrop = false;
    for c in list {
        let rect = !matches!(c.kind, Cmd::ClipPop | Cmd::GroupPop | Cmd::FilterPop | Cmd::Text | Cmd::Path);
        let radii = any_radius(&c.radii);
        let present = i32::from(rect) | (i32::from(radii) << 1) | (i32::from(c.has_clip) << 2);
        out.int(i32::from(c.kind.as_u8()) | (present << 8));
        if rect {
            out.floats(&[c.rect.x, c.rect.y, c.rect.w, c.rect.h]);
        }
        if radii {
            let r = &c.radii;
            out.floats(&[r.tlx, r.tly, r.trx, r.try_, r.brx, r.bry, r.blx, r.bly]);
        }
        if c.has_clip {
            out.floats(&[c.clip.x, c.clip.y, c.clip.w, c.clip.h]);
        }
        match c.kind {
            Cmd::FillRect | Cmd::FillEllipse => out.uint(argb(&c.color)),
            Cmd::StrokeRect | Cmd::StrokeEllipse => {
                out.uint(argb(&c.color));
                out.float(c.width);
            }
            Cmd::Text => {
                out.uint(argb(&c.color));
                out.int(c.font);
                out.float(c.x);
                out.float(c.y);
                let next = strings.len() as i32;
                let index = *known.entry(&c.text[..]).or_insert_with(|| {
                    strings.push(&c.text[..]);
                    next
                });
                out.int(index);
            }
            Cmd::Image => {
                out.bool(c.canvas != 0);
                out.int(if c.canvas != 0 { c.canvas } else { c.image });
            }
            Cmd::Linear | Cmd::Radial | Cmd::Conic => {
                out.floats(&[c.ax, c.ay, c.bx, c.by]);
                stops(&mut out, &c.stops);
            }
            Cmd::ClipPush => {
                out.bool(c.path.is_some());
                if let Some(p) = &c.path {
                    list_geometry(&mut out, p);
                }
            }
            Cmd::Path => {
                out.bool(c.path.is_some());
                let Some(p) = &c.path else { continue };
                list_geometry(&mut out, p);
                out.int(i32::from(p.fill) | (i32::from(p.stroke) << 1));
                if p.fill {
                    if p.gradient != 0 && p.stops.len() >= 2 {
                        gradient(&mut out, p.gradient, &[p.x1, p.y1, p.x2, p.y2, p.r, p.fx, p.fy], &p.stops);
                    } else {
                        out.int(0);
                        out.uint(argb(&p.fill_color));
                    }
                }
                if p.stroke {
                    out.uint(argb(&p.stroke_color));
                    if p.stroke_gradient != 0 && p.stroke_stops.len() >= 2 {
                        gradient(&mut out, p.stroke_gradient, &p.sg, &p.stroke_stops);
                    } else {
                        out.int(0);
                    }
                    out.float(p.stroke_width);
                    out.int(p.line_cap);
                    out.int(p.line_join);
                    out.float(p.miter_limit);
                    out.count(p.dashes.len());
                    out.floats(&p.dashes);
                    out.float(p.dash_offset);
                }
            }
            Cmd::GroupPush => {
                out.floats(&c.matrix);
                out.float(c.opacity);
                out.bool(c.hidden);
            }
            Cmd::Shadow => {
                out.uint(argb(&c.color));
                out.floats(&[c.ax, c.ay, c.bx, c.by]);
                out.bool(c.inset);
            }
            Cmd::FilterPush | Cmd::Backdrop => {
                backdrop |= c.kind == Cmd::Backdrop;
                match &c.filter {
                    Some(filters) => {
                        out.count(filters.len());
                        for f in filters.iter() {
                            out.int(i32::from(f.kind.as_u8()));
                            out.float(f.amount);
                            out.float(f.x);
                            out.float(f.y);
                            out.uint(argb(&f.color));
                        }
                    }
                    None => out.int(0),
                }
            }
            Cmd::ClipPop | Cmd::GroupPop | Cmd::FilterPop => {}
        }
    }
    out.set(3, i32::from(backdrop));
    let table = out.len() as i32;
    out.set(4, table);
    out.count(strings.len());
    for text in strings {
        out.bytes(text);
    }
    out.bytes
}
