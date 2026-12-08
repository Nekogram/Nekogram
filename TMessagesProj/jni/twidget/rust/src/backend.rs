//! The bridge's callback tables (include/twidget_rust.h) and the safe wrappers the rest of the crate calls them
//! through: the renderer's platform half (fonts, text, images, canvases), the session's way to Java (signals, the
//! frame clock's state, recorded frames, Intl) and the process's OS answers (thread CPU time, the time zone, the
//! CSPRNG).
//!
//! The bridge's context pointer is given back to it as it came: Rust never dereferences it. The wrappers are `Send`
//! and `Sync` because the bridge promises every callback may be called from any thread (JNI attaches the thread).
//! Every call is an `unsafe` call of the bridge's function with its own context and buffers that live for the call.

use std::ffi::c_void;
use std::sync::OnceLock;

use twidget_renderer::Backend;
use twidget_wire::{CanvasOp, FontMetrics};

use crate::encode;

/// Bytes with their length, borrowed for one call; never NUL-terminated. A null `data` is empty.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwsBytes {
    pub data: *const u8,
    pub size: usize,
}

impl TwsBytes {
    /// A copy of the bytes.
    ///
    /// # Safety
    /// `data` is null, or `size` readable bytes that live until this returns.
    pub(crate) unsafe fn to_vec(self) -> Vec<u8> {
        if self.data.is_null() || self.size == 0 {
            return Vec::new();
        }
        // SAFETY: the caller's contract; the bytes are copied here.
        unsafe { std::slice::from_raw_parts(self.data, self.size) }.to_vec()
    }
}

/// Where an answer of bytes goes: `put` copies them before it returns.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwsSink {
    pub ctx: *mut c_void,
    pub put: Option<unsafe extern "C" fn(ctx: *mut c_void, bytes: *const u8, size: usize)>,
}

impl TwsSink {
    /// Hands `bytes` to the sink, which copies them before it returns.
    ///
    /// # Safety
    /// `put` is null, or a function that may be called now with `ctx`.
    pub(crate) unsafe fn put(&self, bytes: &[u8]) {
        if let Some(put) = self.put {
            // SAFETY: the caller's contract; the bytes live for the call.
            unsafe { put(self.ctx, bytes.as_ptr(), bytes.len()) }
        }
    }
}

/// The renderer's platform half, as twidget-bridge.cpp's AndroidBackend answers it.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwrBackend {
    /// A font for the CSS family list; metrics into `out`: ascent, descent, height, x-height, zero width, em ascent,
    /// em descent. A handle > 0, or 0 for none.
    pub create_font: unsafe extern "C" fn(
        ctx: *mut c_void,
        families: *const u8,
        families_size: usize,
        size: f32,
        weight: i32,
        italic: i32,
        features: *const u8,
        features_size: usize,
        out: *mut f32,
    ) -> i32,
    pub delete_font: unsafe extern "C" fn(ctx: *mut c_void, font: i32),
    pub text_width: unsafe extern "C" fn(ctx: *mut c_void, font: i32, text: *const u8, size: usize) -> f32,
    /// Nonzero when the image was decoded; its size in CSS px into `w` and `h`.
    pub load_image: unsafe extern "C" fn(ctx: *mut c_void, id: i32, url: *const u8, size: usize, w: *mut f32, h: *mut f32) -> i32,
    /// A canvas batch as WidgetCanvas#run's words (little-endian, `size` bytes).
    pub canvas_run: unsafe extern "C" fn(ctx: *mut c_void, id: i32, w: i32, h: i32, words: *const u8, size: usize),
    /// Straight-alpha RGBA of a region into `out` (`w` × `h` × 4 bytes); nonzero when it was read.
    pub canvas_read: unsafe extern "C" fn(ctx: *mut c_void, id: i32, x: i32, y: i32, w: i32, h: i32, out: *mut u8) -> i32,
    pub canvas_release: unsafe extern "C" fn(ctx: *mut c_void, id: i32),
}

/// One session's way to Java (WidgetSandboxBackend), `ctx` its AndroidBackend.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwsHost {
    pub ctx: *mut c_void,
    pub renderer: TwrBackend,
    /// A signal to the client: its kind and its text (WidgetSandboxSession#onSignal).
    pub signal: unsafe extern "C" fn(ctx: *mut c_void, kind: i32, bytes: *const u8, size: usize),
    /// What changed for the client's frame clock: bits, and the delay to the next tick in ms.
    pub state: unsafe extern "C" fn(ctx: *mut c_void, bits: i32, delay: f32),
    /// A layer's content, before the frame that names it.
    pub layer: unsafe extern "C" fn(ctx: *mut c_void, index: i32, version: i32, bytes: *const u8, size: usize),
    /// The text the widget made selectable, before the frame it belongs to.
    pub selectable_text: unsafe extern "C" fn(ctx: *mut c_void, bytes: *const u8, size: usize),
    /// A painted frame: its display list's words, its composition (JSON), the clock it was painted at, its size in
    /// device px, its dpr and the renderer's build counters.
    pub record: unsafe extern "C" fn(
        ctx: *mut c_void,
        list: *const u8,
        list_size: usize,
        composition: *const u8,
        composition_size: usize,
        clock: f64,
        width: i32,
        height: i32,
        dpr: f32,
        parse_ms: f64,
        passes: i32,
        builds: i32,
    ),
    /// The platform's Intl answer to the shim's request (JSON) into `answer`; nothing put: the engine's own.
    pub intl: unsafe extern "C" fn(ctx: *mut c_void, request: *const u8, size: usize, answer: TwsSink),
    /// Once, after the session's last call with `ctx`: the bridge frees it.
    pub release: unsafe extern "C" fn(ctx: *mut c_void),
}

/// What only the OS answers, for every session of the process.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwsPlatform {
    /// CPU seconds the calling thread has run.
    pub thread_cpu_seconds: unsafe extern "C" fn() -> f64,
    /// Seconds east of UTC of the user's time zone at `epoch_seconds`.
    pub time_zone_offset: unsafe extern "C" fn(epoch_seconds: i64) -> i32,
    /// `size` bytes of the system's CSPRNG at `out`.
    pub random: unsafe extern "C" fn(out: *mut u8, size: usize),
}

/// The session's table with its context as an address. Copied freely; valid until the last [`HostCell`] of the
/// session is dropped, which tells the bridge it may free the context.
#[derive(Clone, Copy, Debug)]
pub(crate) struct Host {
    ctx: usize,
    table: TwsHost,
}

// SAFETY: `table` holds only function pointers and the context, which is never dereferenced here; the bridge's
// callbacks may be called from any thread (include/twidget_rust.h), so moving and sharing the table is sound.
unsafe impl Send for Host {}
// SAFETY: as for Send: nothing here is mutated, and every callback may run on any thread concurrently.
unsafe impl Sync for Host {}

impl Host {
    pub(crate) fn new(table: TwsHost) -> Host {
        Host { ctx: table.ctx as usize, table }
    }

    fn ctx(&self) -> *mut c_void {
        self.ctx as *mut c_void
    }

    pub(crate) fn signal(&self, kind: i32, text: &[u8]) {
        // SAFETY: the bridge's callback with its context; the bytes live for the call.
        unsafe { (self.table.signal)(self.ctx(), kind, text.as_ptr(), text.len()) }
    }

    pub(crate) fn state(&self, bits: i32, delay: f32) {
        // SAFETY: a plain call of the bridge's callback with its context.
        unsafe { (self.table.state)(self.ctx(), bits, delay) }
    }

    pub(crate) fn layer(&self, index: i32, version: i32, content: &[u8]) {
        // SAFETY: the bridge's callback with its context; the bytes live for the call.
        unsafe { (self.table.layer)(self.ctx(), index, version, content.as_ptr(), content.len()) }
    }

    pub(crate) fn selectable_text(&self, runs: &[u8]) {
        // SAFETY: the bridge's callback with its context; the bytes live for the call.
        unsafe { (self.table.selectable_text)(self.ctx(), runs.as_ptr(), runs.len()) }
    }

    #[allow(clippy::too_many_arguments)]
    pub(crate) fn record(&self, list: &[u8], composition: &[u8], clock: f64, width: i32, height: i32, dpr: f32, stats: Stats) {
        // SAFETY: the bridge's callback with its context; both buffers live for the call.
        unsafe {
            (self.table.record)(
                self.ctx(),
                list.as_ptr(),
                list.len(),
                composition.as_ptr(),
                composition.len(),
                clock,
                width,
                height,
                dpr,
                stats.parse_ms,
                stats.passes,
                stats.builds,
            )
        }
    }

    /// The platform's answer, empty when it has none.
    pub(crate) fn intl(&self, request: &[u8]) -> Vec<u8> {
        unsafe extern "C" fn put(ctx: *mut c_void, bytes: *const u8, size: usize) {
            if bytes.is_null() || size == 0 {
                return;
            }
            // SAFETY: `ctx` is the Vec this call lent below, alive and not otherwise borrowed during the bridge's call;
            // the bridge passes `size` readable bytes.
            unsafe { (*ctx.cast::<Vec<u8>>()).extend_from_slice(std::slice::from_raw_parts(bytes, size)) }
        }
        let mut answer = Vec::new();
        let sink = TwsSink { ctx: (&raw mut answer).cast(), put: Some(put) };
        // SAFETY: the bridge's callback with its context; the request lives for the call and the sink's context is
        // `answer`, which outlives it; the bridge calls `put` only during this call.
        unsafe { (self.table.intl)(self.ctx(), request.as_ptr(), request.len(), sink) };
        answer
    }

    pub(crate) fn backend(&self) -> CBackend {
        CBackend { ctx: self.ctx, table: self.table.renderer }
    }

    fn release(&self) {
        // SAFETY: called once, by the session's last HostCell, after every other call with this context.
        unsafe { (self.table.release)(self.ctx()) }
    }
}

/// The renderer's build counters a frame carries.
#[derive(Clone, Copy, Debug, Default)]
pub(crate) struct Stats {
    pub parse_ms: f64,
    pub passes: i32,
    pub builds: i32,
}

/// Owns the session's table: the last one dropped releases the bridge's context. Every part of the session that may
/// call Java holds one, so none outlives the context.
#[derive(Debug)]
pub(crate) struct HostCell(Host);

impl HostCell {
    pub(crate) fn new(host: Host) -> HostCell {
        HostCell(host)
    }

    pub(crate) fn host(&self) -> &Host {
        &self.0
    }
}

impl Drop for HostCell {
    fn drop(&mut self) {
        self.0.release();
    }
}

/// The renderer's backend: the session's renderer table with its context. The renderer and its document's
/// container share it (font handles count across both), as the C++'s did.
#[derive(Clone, Copy, Debug)]
pub(crate) struct CBackend {
    ctx: usize,
    table: TwrBackend,
}

// SAFETY: as for Host: function pointers and an address the bridge's callbacks take back from any thread.
unsafe impl Send for CBackend {}
// SAFETY: as for Host.
unsafe impl Sync for CBackend {}

impl CBackend {
    fn ctx(&self) -> *mut c_void {
        self.ctx as *mut c_void
    }
}

impl Backend for CBackend {
    fn create_font(&mut self, families: &[u8], size_px: f32, weight: i32, italic: bool, features: &[u8], out: &mut FontMetrics) -> i32 {
        let mut m = [0f32; 7];
        // SAFETY: the bridge's callback with its context; the strings live for the call and `m` has the seven floats
        // it writes.
        let font = unsafe {
            (self.table.create_font)(
                self.ctx(),
                families.as_ptr(),
                families.len(),
                size_px,
                weight,
                i32::from(italic),
                features.as_ptr(),
                features.len(),
                m.as_mut_ptr(),
            )
        };
        *out =
            FontMetrics { ascent: m[0], descent: m[1], height: m[2], x_height: m[3], zero_width: m[4], em_ascent: m[5], em_descent: m[6] };
        font
    }
    fn delete_font(&mut self, font: i32) {
        // SAFETY: a plain call of the bridge's callback with its context.
        unsafe { (self.table.delete_font)(self.ctx(), font) }
    }
    fn text_width(&mut self, font: i32, text: &[u8]) -> f32 {
        // SAFETY: the bridge's callback with its context; the text lives for the call.
        unsafe { (self.table.text_width)(self.ctx(), font, text.as_ptr(), text.len()) }
    }
    fn load_image(&mut self, id: i32, url: &[u8], w: &mut f32, h: &mut f32) -> bool {
        // SAFETY: the bridge's callback with its context; the URL lives for the call, `w` and `h` are valid for
        // writes.
        unsafe { (self.table.load_image)(self.ctx(), id, url.as_ptr(), url.len(), w, h) != 0 }
    }
    fn canvas_run(&mut self, id: i32, w: i32, h: i32, ops: &[CanvasOp]) {
        let words = encode::canvas_batch(ops);
        // SAFETY: the bridge's callback with its context; the words live for the call.
        unsafe { (self.table.canvas_run)(self.ctx(), id, w, h, words.as_ptr(), words.len()) }
    }
    fn canvas_read(&mut self, id: i32, x: i32, y: i32, w: i32, h: i32, rgba: &mut Vec<u8>) -> bool {
        if w <= 0 || h <= 0 {
            return false;
        }
        let Some(size) = (w as usize).checked_mul(h as usize).and_then(|n| n.checked_mul(4)) else {
            return false;
        };
        let mut buffer = Vec::new();
        if buffer.try_reserve_exact(size).is_err() {
            return false;
        }
        buffer.resize(size, 0u8);
        // SAFETY: the bridge's callback with its context; `buffer` holds the w × h × 4 bytes it writes.
        let ok = unsafe { (self.table.canvas_read)(self.ctx(), id, x, y, w, h, buffer.as_mut_ptr()) != 0 };
        if ok {
            *rgba = buffer;
        }
        ok
    }
    fn canvas_release(&mut self, id: i32) {
        // SAFETY: a plain call of the bridge's callback with its context.
        unsafe { (self.table.canvas_release)(self.ctx(), id) }
    }
}

static PLATFORM: OnceLock<TwsPlatform> = OnceLock::new();

/// The process's OS answers, once; a second table is ignored.
pub(crate) fn set_platform(table: TwsPlatform) {
    let _ = PLATFORM.set(table);
}

/// The sandbox's platform over the bridge's table; none before [`set_platform`].
#[derive(Debug)]
pub(crate) struct OsPlatform(TwsPlatform);

impl OsPlatform {
    pub(crate) fn get() -> Option<OsPlatform> {
        PLATFORM.get().copied().map(OsPlatform)
    }
}

impl twidget_js::Platform for OsPlatform {
    fn thread_cpu_seconds(&self) -> f64 {
        // SAFETY: a plain call of the bridge's function.
        unsafe { (self.0.thread_cpu_seconds)() }
    }
    fn time_zone_offset(&self, epoch_seconds: i64) -> i32 {
        // SAFETY: a plain call of the bridge's function.
        unsafe { (self.0.time_zone_offset)(epoch_seconds) }
    }
    fn random(&self, bytes: &mut [u8]) {
        // SAFETY: the bridge's function fills exactly `bytes.len()` bytes of the buffer it is given.
        unsafe { (self.0.random)(bytes.as_mut_ptr(), bytes.len()) }
    }
}
