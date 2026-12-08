//! The widget's renderer as the served host sees it (twidget_host's `Renderer`): twidget's Rust renderer on the
//! document engine, driven on the glue's host thread, with the Android client's frame clock and its recorder. The
//! client's own input (width, ticks, touches, the mouse, a repaint) comes as the hosted platform's messages
//! ([`Control`]), which the runtime delivers on that same thread in order, so every renderer call runs there, as the
//! C++ AndroidRenderer's did.
//!
//! What the renderer sends the host (its messages, its diagnostics) goes out only after its lock is released: the
//! host may call the renderer back from inside (the `ready` that flushes the theme and the safe areas into `send`).

use std::collections::HashMap;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{Receiver, Sender, channel};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError, Weak};
use std::thread::JoinHandle;
use std::time::Instant;

use twidget_compositor::{Composition, Layer};
use twidget_document::{DocumentEngine, Process};
use twidget_host::{HostedPlatform, Renderer as HostRenderer, RendererLink};
use twidget_json::Json;
use twidget_renderer::{Clock, Renderer};
use twidget_wire::DisplayList;

use crate::backend::{HostCell, Stats};
use crate::{encode, flags};

type Document = Renderer<DocumentEngine<crate::backend::CBackend>, crate::backend::CBackend>;

/// What changed for the client's frame clock (WidgetSandboxSession#onWorkerState): the bits of one piece of work go
/// out together when it ends, in one call.
const FRAME_WANTED: i32 = 1;
const DIRTY: i32 = 2;
const TICK_DONE: i32 = 4;
const SCHEDULE: i32 = 8;

/// The process's steady clock in seconds, from the first time anything asks: what the renderers read and what a
/// frame is stamped with (Java offsets its layer tracks by it).
pub(crate) fn clock_s() -> f64 {
    static START: OnceLock<Instant> = OnceLock::new();
    START.get_or_init(Instant::now).elapsed().as_secs_f64()
}

fn now_ms() -> f64 {
    clock_s() * 1000.0
}

#[derive(Debug)]
struct SteadyClock;

impl Clock for SteadyClock {
    fn now_ms(&mut self) -> f64 {
        now_ms()
    }
}

/// What litehtml keeps once per process (the name table, the declaration cache): one for every renderer.
fn process() -> Arc<Process> {
    static PROCESS: OnceLock<Arc<Process>> = OnceLock::new();
    Arc::clone(PROCESS.get_or_init(|| Arc::new(Process::default())))
}

/// The client's input for the renderer, as the hosted platform carries it: a kind byte, then little-endian fields.
#[derive(Clone, Debug, PartialEq)]
pub(crate) enum Control {
    Width(f32),
    Tick {
        ms: f32,
        frame: bool,
        animate: bool,
        paint: bool,
    },
    Repaint,
    /// A mouse sends no touch events; `modifiers` bit0 alt, bit1 ctrl, bit2 meta, bit3 shift; `button` 2 the secondary.
    Touch {
        action: i32,
        x: f32,
        y: f32,
        pointer: i32,
        primary: bool,
        mouse: bool,
        modifiers: i32,
        button: i32,
    },
    /// A mouse over the widget with no button down (0) or leaving it (1).
    Hover {
        action: i32,
        x: f32,
        y: f32,
        modifiers: i32,
    },
    /// The chat's theme for a renderer whose engine died (the runtime re-themes only a live widget): the scheme and
    /// the theme message with the variables.
    Theme {
        dark: bool,
        message: Vec<u8>,
    },
}

impl Control {
    pub(crate) fn encode(&self) -> Vec<u8> {
        let mut out = Vec::with_capacity(32);
        if let Control::Theme { dark, message } = self {
            out.push(6);
            out.push(u8::from(*dark));
            out.extend_from_slice(message);
            return out;
        }
        let f = |out: &mut Vec<u8>, v: f32| out.extend_from_slice(&v.to_le_bytes());
        let i = |out: &mut Vec<u8>, v: i32| out.extend_from_slice(&v.to_le_bytes());
        match *self {
            Control::Theme { .. } => {}
            Control::Width(width) => {
                out.push(1);
                f(&mut out, width);
            }
            Control::Tick { ms, frame, animate, paint } => {
                out.push(2);
                f(&mut out, ms);
                out.extend_from_slice(&[u8::from(frame), u8::from(animate), u8::from(paint)]);
            }
            Control::Repaint => out.push(3),
            Control::Touch { action, x, y, pointer, primary, mouse, modifiers, button } => {
                out.push(4);
                i(&mut out, action);
                f(&mut out, x);
                f(&mut out, y);
                i(&mut out, pointer);
                out.extend_from_slice(&[u8::from(primary), u8::from(mouse)]);
                i(&mut out, modifiers);
                i(&mut out, button);
            }
            Control::Hover { action, x, y, modifiers } => {
                out.push(5);
                i(&mut out, action);
                f(&mut out, x);
                f(&mut out, y);
                i(&mut out, modifiers);
            }
        }
        out
    }

    pub(crate) fn decode(bytes: &[u8]) -> Option<Control> {
        struct Reader<'a>(&'a [u8]);
        impl Reader<'_> {
            fn take<const N: usize>(&mut self) -> Option<[u8; N]> {
                let (head, rest) = self.0.split_first_chunk::<N>()?;
                self.0 = rest;
                Some(*head)
            }
            fn f(&mut self) -> Option<f32> {
                self.take::<4>().map(f32::from_le_bytes)
            }
            fn i(&mut self) -> Option<i32> {
                self.take::<4>().map(i32::from_le_bytes)
            }
            fn b(&mut self) -> Option<bool> {
                self.take::<1>().map(|[v]| v != 0)
            }
        }
        let (&kind, rest) = bytes.split_first()?;
        let mut r = Reader(rest);
        let control = match kind {
            1 => Control::Width(r.f()?),
            2 => Control::Tick { ms: r.f()?, frame: r.b()?, animate: r.b()?, paint: r.b()? },
            3 => Control::Repaint,
            4 => Control::Touch {
                action: r.i()?,
                x: r.f()?,
                y: r.f()?,
                pointer: r.i()?,
                primary: r.b()?,
                mouse: r.b()?,
                modifiers: r.i()?,
                button: r.i()?,
            },
            5 => Control::Hover { action: r.i()?, x: r.f()?, y: r.f()?, modifiers: r.i()? },
            6 => {
                let dark = r.b()?;
                let message = std::mem::take(&mut r.0).to_vec();
                Control::Theme { dark, message }
            }
            _ => return None,
        };
        r.0.is_empty().then_some(control)
    }
}

/// What the renderer's work sends the host, in order, once its lock is released.
#[derive(Default)]
struct Out(Vec<Emit>);

enum Emit {
    Message(Vec<u8>),
    Diag(&'static [u8], Vec<u8>),
}

impl Out {
    fn message(&mut self, json: Vec<u8>) {
        self.0.push(Emit::Message(json));
    }
    fn diag(&mut self, kind: &'static [u8], detail: Vec<u8>) {
        self.0.push(Emit::Diag(kind, detail));
    }
}

/// A painted frame on its way to Java (WidgetSandboxBackend#record): the list, the layers it names with the contents
/// that changed, the selectable text when it changed.
struct Job {
    list: DisplayList,
    composition: Composition,
    changed: Vec<usize>,
    text: Option<Vec<u8>>,
    clock: f64,
    width: i32,
    height: i32,
    dpr: f32,
    stats: Stats,
    work: Option<Json>,
}

/// What the renderer shares with its recorder thread.
struct Shared {
    host: Arc<HostCell>,
    link: OnceLock<RendererLink>,
    destroyed: AtomicBool,
    recording: AtomicBool,
    paint_waiting: AtomicBool,
}

impl Shared {
    fn diag(&self, kind: &[u8], detail: &[u8]) {
        if let Some(link) = self.link.get() {
            link.diag(kind, detail);
        }
    }
}

/// The host thread's: the renderer, and the frame clock's and the stress runner's bookkeeping.
struct State {
    doc: Document,
    /// Each layer's content version as the last frame handed it out: unchanged contents are not copied again.
    layer_versions: HashMap<i64, u64>,
    broken: bool,
    text_layouts: u64,
    last_text: Vec<u8>,
    cursor: Vec<u8>,
    scheduled: f64,
    /// The bits waiting for the end of the host thread's work, how deep in it, and whether the client knows the
    /// document is dirty.
    pending: i32,
    turns: i32,
    dirty_sent: bool,
    /// The native work since the last recorded frame, ms (the stress runner's breakdown).
    receive_ms: f64,
    animate_ms: f64,
    /// The frame pipeline since the last recorded frame: ticks, rAF frames sent to the widget, and how long the widget
    /// took from a frame to the ops it answered with.
    frame_sent_at: f64,
    ops_latency_ms: f64,
    ticks: i32,
    frames_sent: i32,
    ops_latencies: i32,
    frozen: bool,
    repaint_needed: bool,
}

struct Inner {
    shared: Arc<Shared>,
    /// A preview gets no input, so the client claims every press itself.
    preview: bool,
    state: Mutex<State>,
    recorder: Mutex<Option<(Sender<Job>, JoinHandle<()>)>>,
}

/// The renderer the served host owns; the hosted platform's observer reaches it weakly.
pub(crate) struct AndroidRenderer(Arc<Inner>);

impl AndroidRenderer {
    /// A renderer for a widget `width` CSS px wide at `dpr`, in the dark theme when `dark`, listening to the client's
    /// input on `platform`.
    pub(crate) fn new(
        host: Arc<HostCell>,
        width: f64,
        dpr: f64,
        dark: bool,
        preview: bool,
        platform: &HostedPlatform,
    ) -> Result<AndroidRenderer, String> {
        let backend = host.host().backend();
        let made = catch_unwind(AssertUnwindSafe(|| {
            let engine = DocumentEngine::new(process(), backend);
            let mut doc = Renderer::new(width, dpr, dark, engine, backend, Some(Box::new(SteadyClock)));
            // Transform and opacity animations become RenderNode layers the UI thread plays without native work.
            doc.set_compositing(true);
            doc
        }));
        let Ok(doc) = made else {
            return Err("the renderer could not be made".to_string());
        };
        let shared = Arc::new(Shared {
            host,
            link: OnceLock::new(),
            destroyed: AtomicBool::new(false),
            recording: AtomicBool::new(false),
            paint_waiting: AtomicBool::new(false),
        });
        let (sender, jobs) = channel::<Job>();
        let for_recorder = Arc::clone(&shared);
        let recorder = std::thread::Builder::new()
            .name("widget-record".to_string())
            .spawn(move || record_loop(&for_recorder, jobs))
            .map_err(|e| format!("the renderer's recorder thread could not start: {e}"))?;
        let inner = Arc::new(Inner {
            shared,
            preview,
            state: Mutex::new(State {
                doc,
                layer_versions: HashMap::new(),
                broken: false,
                text_layouts: u64::MAX,
                last_text: b"[]".to_vec(),
                cursor: b"auto".to_vec(),
                scheduled: -1.0,
                pending: 0,
                turns: 0,
                dirty_sent: false,
                receive_ms: 0.0,
                animate_ms: 0.0,
                frame_sent_at: 0.0,
                ops_latency_ms: 0.0,
                ticks: 0,
                frames_sent: 0,
                ops_latencies: 0,
                frozen: false,
                repaint_needed: false,
            }),
            recorder: Mutex::new(Some((sender, recorder))),
        });
        let weak: Weak<Inner> = Arc::downgrade(&inner);
        platform.set_on_message(move |message| {
            if let (Some(inner), Some(control)) = (weak.upgrade(), Control::decode(message)) {
                inner.control(control);
            }
        });
        Ok(AndroidRenderer(inner))
    }
}

impl HostRenderer for AndroidRenderer {
    fn connect(&self, link: RendererLink) {
        let _ = self.0.shared.link.set(link);
    }
    fn load(&self) {
        self.0.turn(0, |inner, st, out| {
            out.message(b"{\"type\":\"ready\"}".to_vec());
            inner.dirty(st);
        });
    }
    fn send(&self, json: &[u8]) {
        self.0.turn(0, |inner, st, out| inner.receive(st, out, json));
    }
    fn set_theme(&self, theme: &[u8]) {
        self.0.turn(0, |inner, st, out| {
            let mut messages = Vec::new();
            st.doc.set_theme(theme == b"dark", &mut messages);
            inner.dispatch(out, messages);
            inner.dirty(st);
        });
    }
    fn set_width(&self, width: f64) {
        self.0.set_width(width);
    }
    fn destroy(&self) {
        self.0.shared.destroyed.store(true, Ordering::SeqCst);
    }
}

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

impl Inner {
    /// One piece of the host thread's work: `body` under the lock unless the renderer failed or went, what it sent
    /// to the host afterwards (unlocked), `always` noted either way, and the frame clock's bits flushed when the
    /// outermost piece ends.
    fn turn(&self, always: i32, body: impl FnOnce(&Inner, &mut State, &mut Out)) {
        self.turn_then(always, body, |_| {});
    }

    /// `turn` with `then` run after the body's messages went out and before this piece ends: a piece nested in it
    /// flushes nothing, the outermost one flushes once.
    fn turn_then(&self, always: i32, body: impl FnOnce(&Inner, &mut State, &mut Out), then: impl FnOnce(&Inner)) {
        let mut out = Out::default();
        {
            let mut st = lock(&self.state);
            st.turns += 1;
            if !st.broken && !self.shared.destroyed.load(Ordering::SeqCst) {
                let st = &mut *st;
                if catch_unwind(AssertUnwindSafe(|| body(self, st, &mut out))).is_err() {
                    // A renderer that panicked is not used again; reported once, and the work in hand stops there.
                    st.broken = true;
                    out.diag(b"android-renderer", b"the renderer failed and stopped".to_vec());
                }
            }
        }
        for emit in out.0 {
            match emit {
                Emit::Message(json) => {
                    if let Some(link) = self.shared.link.get() {
                        link.message(&json);
                    }
                }
                Emit::Diag(kind, detail) => self.shared.diag(kind, &detail),
            }
        }
        then(self);
        let mut st = lock(&self.state);
        if always != 0 {
            st.pending |= always;
        }
        st.turns -= 1;
        if st.turns == 0 {
            self.flush(&mut st);
        }
    }

    fn control(&self, control: Control) {
        match control {
            Control::Width(width) => self.set_width(f64::from(width)),
            Control::Tick { ms, frame, animate, paint } => self.tick(ms, frame, animate, paint),
            Control::Repaint => self.turn(0, |inner, st, _| {
                // The UI lost its display lists: layers are recorded again too.
                st.repaint_needed = true;
                st.layer_versions.clear();
                inner.note(st, DIRTY);
            }),
            Control::Touch { action, x, y, pointer, primary, mouse, modifiers, button } => self.turn(0, |inner, st, out| {
                // TwidgetCore keeps the finger rule itself: a finger's pointerdown and mousedown are untrusted, a
                // mouse keeps its press.
                let messages = st.doc.touch(action, f64::from(x), f64::from(y), pointer, primary, mouse, modifiers, button);
                inner.dispatch(out, messages);
                // The primary press ended: the host's haptic gate counts its 5 s after a touch from here, as the
                // framework's renderer core reports it; TwidgetCore sends only the press's start (`gesture`).
                if primary && (action == 2 || action == 3) {
                    out.message(b"{\"type\":\"release\"}".to_vec());
                }
                if mouse {
                    inner.cursor(st);
                }
                inner.dirty(st);
            }),
            Control::Theme { dark, message } => self.turn(0, |inner, st, out| {
                let mut messages = Vec::new();
                st.doc.set_theme(dark, &mut messages);
                inner.dispatch(out, messages);
                inner.receive(st, out, &message);
            }),
            Control::Hover { action, x, y, modifiers } => self.turn(0, |inner, st, out| {
                let messages = st.doc.hover(action, f64::from(x), f64::from(y), modifiers);
                inner.dispatch(out, messages);
                inner.cursor(st);
                inner.dirty(st);
            }),
        }
    }

    fn set_width(&self, width: f64) {
        self.turn(0, |inner, st, out| {
            let mut messages = Vec::new();
            st.doc.set_width(width, &mut messages);
            inner.dispatch(out, messages);
            inner.dirty(st);
        });
    }

    fn receive(&self, st: &mut State, out: &mut Out, json: &[u8]) {
        let Some(message) = Json::parse(json) else {
            return;
        };
        let kind = message.get("type").as_str();
        if kind == b"requestFrame" {
            self.note(st, FRAME_WANTED);
            return;
        }
        if kind == b"frozen" {
            st.frozen = true;
        }
        if flags::conformance() {
            self.report_conformance(&message);
        }
        let started = now_ms();
        if st.frame_sent_at > 0.0 && !message.get("ops").arr().is_empty() {
            st.ops_latency_ms += started - st.frame_sent_at;
            st.ops_latencies += 1;
            st.frame_sent_at = 0.0;
        }
        let messages = st.doc.receive(&message);
        self.dispatch(out, messages);
        st.receive_ms += now_ms() - started;
        self.dirty(st);
    }

    /// The conformance set's widgets publish their verdict in the root's `data-conformance` attribute: every new value
    /// goes to the client as signal 9. The stress kit's widgets publish `data-stress` the same way (signal 16), and
    /// its runner counts the validated ops of every batch (signal 17).
    fn report_conformance(&self, message: &Json) {
        let host = self.shared.host.host();
        let ops = message.get("ops").arr();
        if !ops.is_empty() {
            host.signal(17, ops.len().to_string().as_bytes());
        }
        for op in ops {
            for (name, kind) in [(&b"data-conformance"[..], 9), (&b"data-stress"[..], 16)] {
                let mut value = None;
                if op.get("name").as_str() == name {
                    value = op.find("value");
                } else if let Some(attrs) = op.find("attrs") {
                    for kv in attrs.arr() {
                        if kv.at(0).as_str() == name {
                            value = Some(kv.at(1));
                        }
                    }
                }
                if let Some(value) = value.filter(|v| v.is_string()) {
                    host.signal(kind, value.as_str());
                }
            }
        }
    }

    fn tick(&self, ms: f32, frame: bool, animate: bool, paint: bool) {
        // The frame goes to the widget before this thread animates and paints, so its rAF callbacks run meanwhile;
        // the whole tick is one piece of work for the frame clock.
        self.turn_then(
            TICK_DONE,
            |_, st, out| {
                // The client's tick that paints is on its way no more: the next change tells it again.
                if paint {
                    st.dirty_sent = false;
                }
                st.ticks += 1;
                if frame && !st.frozen {
                    st.frame_sent_at = now_ms();
                    st.frames_sent += 1;
                    let mut msg = Json::object();
                    msg.set("type", "frame").set("time", f64::from(ms));
                    out.message(msg.dump());
                }
            },
            |inner| inner.animate_and_paint(animate, paint),
        );
    }

    fn animate_and_paint(&self, animate: bool, paint: bool) {
        self.turn(0, |inner, st, out| {
            if animate {
                let started = now_ms();
                let messages = st.doc.tick();
                inner.dispatch(out, messages);
                st.animate_ms += now_ms() - started;
                inner.dirty(st);
            }
            if !paint || (!st.doc.dirty() && !st.repaint_needed) {
                return;
            }
            // One frame is recorded at a time: while the recorder works, this one waits (it asks for the tick that
            // paints it when it is done). The host thread meanwhile receives the widget's next ops.
            if inner.shared.recording.load(Ordering::SeqCst) {
                inner.shared.paint_waiting.store(true, Ordering::SeqCst);
                return;
            }
            let paint_started = now_ms();
            let mut job = inner.paint(st);
            let paint_ms = now_ms() - paint_started;
            // The selectable text changes only with a layout; it goes out when it differs.
            let layouts = st.doc.layouts();
            if layouts != st.text_layouts {
                st.text_layouts = layouts;
                let text = st.doc.selectable_text_json();
                if text != st.last_text {
                    st.last_text = text.clone();
                    job.text = Some(text);
                }
            }
            if flags::conformance() {
                let mut work = Json::object();
                work.set("receive", st.receive_ms)
                    .set("animate", st.animate_ms)
                    .set("paint", paint_ms)
                    .set("ticks", f64::from(st.ticks))
                    .set("framesSent", f64::from(st.frames_sent))
                    .set("opsLatency", if st.ops_latencies > 0 { st.ops_latency_ms / f64::from(st.ops_latencies) } else { -1.0 });
                job.work = Some(work);
            }
            st.receive_ms = 0.0;
            st.animate_ms = 0.0;
            st.ops_latency_ms = 0.0;
            st.ticks = 0;
            st.frames_sent = 0;
            st.ops_latencies = 0;
            inner.shared.recording.store(true, Ordering::SeqCst);
            let sent = lock(&inner.recorder).as_ref().is_some_and(|(sender, _)| sender.send(job).is_ok());
            if !sent {
                inner.shared.recording.store(false, Ordering::SeqCst);
            }
            st.repaint_needed = false;
        });
    }

    /// Paints the document: the list, and the composition with each layer's content only when it changed since the
    /// last frame (all of them after a repaint).
    fn paint(&self, st: &mut State) -> Job {
        let list = st.doc.paint();
        let source = st.doc.composition();
        let mut composition = Composition { layers: Vec::with_capacity(source.layers.len()), version: source.version };
        let mut changed = Vec::new();
        let mut versions = HashMap::with_capacity(source.layers.len());
        for (i, layer) in source.layers.iter().enumerate() {
            versions.insert(layer.id, layer.content_version);
            let fresh = st.layer_versions.get(&layer.id) != Some(&layer.content_version);
            let content = if fresh {
                changed.push(i);
                layer.content.clone()
            } else {
                DisplayList::new()
            };
            composition.layers.push(Layer {
                id: layer.id,
                bounds: layer.bounds,
                content_version: layer.content_version,
                content,
                raster_scale: layer.raster_scale,
                has_clip: layer.has_clip,
                clip: layer.clip,
                clip_radii: layer.clip_radii,
                track_version: layer.track_version,
                track: layer.track.clone(),
                parent: layer.parent,
            });
        }
        st.layer_versions = versions;
        let s = st.doc.stats();
        Job {
            list,
            composition,
            changed,
            text: None,
            clock: clock_s(),
            width: st.doc.px_width() as i32,
            height: st.doc.px_height() as i32,
            dpr: st.doc.dpr() as f32,
            stats: Stats { parse_ms: s.parse_ms, passes: s.passes, builds: s.builds },
            work: None,
        }
    }

    fn note(&self, st: &mut State, bits: i32) {
        st.pending |= bits;
        if st.turns == 0 {
            self.flush(st);
        }
    }

    fn flush(&self, st: &mut State) {
        let bits = std::mem::take(&mut st.pending);
        if bits == 0 || self.shared.destroyed.load(Ordering::SeqCst) {
            return;
        }
        if bits & DIRTY != 0 {
            st.dirty_sent = true;
        }
        self.shared.host.host().state(bits, st.scheduled as f32);
    }

    /// Once per paint: the client keeps the flag until its tick that paints, so the batches and moves between two
    /// frames do not each cross the process boundary.
    fn dirty(&self, st: &mut State) {
        if st.doc.dirty() && !st.dirty_sent {
            self.note(st, DIRTY);
        }
        self.schedule(st);
    }

    /// Tells the View when the next tick is due: every frame, after a delay, or never.
    fn schedule(&self, st: &mut State) {
        let delay = if st.doc.wants_tick() {
            0.0
        } else {
            let next = st.doc.next_tick_in();
            if next.is_finite() { (next * 1000.0).max(1.0) } else { -1.0 }
        };
        if delay == st.scheduled && delay != 0.0 {
            return;
        }
        if delay == 0.0 && st.scheduled == 0.0 {
            return;
        }
        st.scheduled = delay;
        self.note(st, SCHEDULE);
    }

    /// The CSS cursor where the mouse is, to the View when it changes (signal 11).
    fn cursor(&self, st: &mut State) {
        let now = st.doc.cursor();
        if now == st.cursor {
            return;
        }
        self.shared.host.host().signal(11, &now);
        st.cursor = now;
    }

    /// The renderer's messages for the host. A gesture claim also goes to the client now (signal 3): the served
    /// host's glue keeps the press for its own gates and has no observer for the claim.
    fn dispatch(&self, out: &mut Out, messages: Vec<Json>) {
        for message in messages {
            let kind = message.get("type").as_str();
            if kind == b"violation" {
                out.diag(b"renderer-violation", message.get("detail").as_str().to_vec());
            } else if kind == b"gesture" && !self.preview {
                // The renderer core sends x and hold; vertical drags are the chat's, so the claim's `y` is false
                // whatever a renderer sends. Anything missing or not a boolean is false.
                let mut claim = Json::object();
                claim.set("x", message.get("x").as_bool(false)).set("y", false).set("hold", message.get("hold").as_bool(false));
                self.shared.host.host().signal(3, &claim.dump());
            }
            out.message(message.dump());
        }
    }
}

impl Drop for Inner {
    fn drop(&mut self) {
        self.shared.destroyed.store(true, Ordering::SeqCst);
        // The recorder finishes its job and stops before the renderer and the backend it uses go.
        if let Some((sender, thread)) = lock(&self.recorder).take() {
            drop(sender);
            let _ = thread.join();
        }
    }
}

/// The recorder thread: serialises each frame and records it into a RenderNode in Java, so the host thread is free
/// for the widget's next ops meanwhile.
fn record_loop(shared: &Shared, jobs: Receiver<Job>) {
    while let Ok(job) = jobs.recv() {
        if !shared.destroyed.load(Ordering::SeqCst)
            && let Err(why) = catch_unwind(AssertUnwindSafe(|| record(shared, job))).unwrap_or(Err("the recorder panicked"))
        {
            shared.diag(b"android-renderer", why.as_bytes());
        }
        shared.recording.store(false, Ordering::SeqCst);
        // A frame painted while this one was recording waited for it: ask for the tick that paints it (straight to the
        // client: the host thread's turn is not this thread's).
        if shared.paint_waiting.swap(false, Ordering::SeqCst) && !shared.destroyed.load(Ordering::SeqCst) {
            shared.host.host().state(DIRTY, 0.0);
        }
    }
}

fn record(shared: &Shared, mut job: Job) -> Result<(), &'static str> {
    let host = shared.host.host();
    let mut serialize_ms = 0.0;
    for &i in &job.changed {
        let layer = &job.composition.layers[i];
        let started = now_ms();
        let content = encode::display_list(&layer.content);
        serialize_ms += now_ms() - started;
        host.layer(i as i32, layer.content_version as i32, &content);
    }
    if let Some(text) = &job.text {
        host.selectable_text(text);
    }
    let started = now_ms();
    let list = encode::display_list(&job.list);
    let composition = twidget_encode::composition_json(&job.composition);
    serialize_ms += now_ms() - started;
    if let Some(work) = job.work.as_mut() {
        work.set("serialize", serialize_ms);
        host.signal(18, &work.dump());
    }
    host.record(&list, &composition, job.clock, job.width, job.height, job.dpr, job.stats);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::Control;

    #[test]
    fn controls_round_trip() {
        let all = [
            Control::Width(320.5),
            Control::Tick { ms: 16.7, frame: true, animate: false, paint: true },
            Control::Repaint,
            Control::Touch { action: 2, x: 1.5, y: -3.0, pointer: 7, primary: true, mouse: false, modifiers: 9, button: 2 },
            Control::Hover { action: 1, x: 0.0, y: 40.25, modifiers: 0 },
        ];
        for control in all {
            assert_eq!(Control::decode(&control.encode()), Some(control.clone()));
        }
        let theme = Control::Theme { dark: true, message: b"{\"type\":\"theme\"}".to_vec() };
        assert_eq!(Control::decode(&theme.encode()), Some(theme));
        assert_eq!(Control::decode(&[]), None);
        assert_eq!(Control::decode(&[9]), None);
        assert_eq!(Control::decode(&[1, 0, 0]), None);
        let mut long = Control::Repaint.encode();
        long.push(0);
        assert_eq!(Control::decode(&long), None);
    }
}
