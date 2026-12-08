//! A whole session through the C ABI on the host: the app's own bundles, a backend that answers like Java's in its
//! simplest form, and the client's side as twidget-bridge.cpp drives it (width, ticks, a destroy). The widget boots,
//! renders, reports its height and is recorded; its signals and the context's release come as the client reads them.

use std::ffi::c_void;
use std::sync::Mutex;
use std::time::{Duration, Instant};

use twidget_rust::*;

static SIGNALS: Mutex<Vec<(i32, Vec<u8>)>> = Mutex::new(Vec::new());
static RECORDS: Mutex<Vec<(i32, i32)>> = Mutex::new(Vec::new());
static RELEASED: Mutex<i32> = Mutex::new(0);

unsafe extern "C" fn create_font(
    _: *mut c_void,
    _: *const u8,
    _: usize,
    size: f32,
    _: i32,
    _: i32,
    _: *const u8,
    _: usize,
    out: *mut f32,
) -> i32 {
    let m = [size * 0.8, size * 0.2, size * 1.2, size * 0.5, size * 0.55, 0.0, 0.0];
    // SAFETY: the renderer passes seven floats.
    unsafe { std::ptr::copy_nonoverlapping(m.as_ptr(), out, 7) };
    1
}
unsafe extern "C" fn delete_font(_: *mut c_void, _: i32) {}
unsafe extern "C" fn text_width(_: *mut c_void, _: i32, _: *const u8, size: usize) -> f32 {
    size as f32 * 7.0
}
unsafe extern "C" fn load_image(_: *mut c_void, _: i32, _: *const u8, _: usize, _: *mut f32, _: *mut f32) -> i32 {
    0
}
unsafe extern "C" fn canvas_run(_: *mut c_void, _: i32, _: i32, _: i32, _: *const u8, _: usize) {}
unsafe extern "C" fn canvas_read(_: *mut c_void, _: i32, _: i32, _: i32, _: i32, _: i32, _: *mut u8) -> i32 {
    0
}
unsafe extern "C" fn canvas_release(_: *mut c_void, _: i32) {}

unsafe extern "C" fn signal(_: *mut c_void, kind: i32, bytes: *const u8, size: usize) {
    // SAFETY: the session passes `size` bytes.
    let text = if size == 0 { Vec::new() } else { unsafe { std::slice::from_raw_parts(bytes, size) }.to_vec() };
    SIGNALS.lock().unwrap().push((kind, text));
}
unsafe extern "C" fn state(_: *mut c_void, _: i32, _: f32) {}
unsafe extern "C" fn layer(_: *mut c_void, _: i32, _: i32, _: *const u8, _: usize) {}
unsafe extern "C" fn selectable_text(_: *mut c_void, _: *const u8, _: usize) {}
#[allow(clippy::too_many_arguments)]
unsafe extern "C" fn record(
    _: *mut c_void,
    _: *const u8,
    list_size: usize,
    _: *const u8,
    _: usize,
    _: f64,
    width: i32,
    height: i32,
    _: f32,
    _: f64,
    _: i32,
    _: i32,
) {
    assert!(list_size > 0);
    RECORDS.lock().unwrap().push((width, height));
}
unsafe extern "C" fn intl(_: *mut c_void, _: *const u8, _: usize, _: TwsSink) {}
unsafe extern "C" fn release(_: *mut c_void) {
    *RELEASED.lock().unwrap() += 1;
}

unsafe extern "C" fn thread_cpu_seconds() -> f64 {
    static START: std::sync::OnceLock<Instant> = std::sync::OnceLock::new();
    START.get_or_init(Instant::now).elapsed().as_secs_f64()
}
unsafe extern "C" fn time_zone_offset(_: i64) -> i32 {
    0
}
unsafe extern "C" fn random(out: *mut u8, size: usize) {
    for i in 0..size {
        // SAFETY: the engine passes `size` writable bytes.
        unsafe { *out.add(i) = (i as u8).wrapping_mul(31).wrapping_add(7) };
    }
}

fn bytes(v: &[u8]) -> TwsBytes {
    TwsBytes { data: v.as_ptr(), size: v.len() }
}

unsafe extern "C" fn put(ctx: *mut c_void, data: *const u8, size: usize) {
    // SAFETY: ctx is the test's Vec, data has `size` bytes.
    unsafe { (*ctx.cast::<Vec<u8>>()).extend_from_slice(std::slice::from_raw_parts(data, size)) };
}

fn last_status() -> Option<twidget_json::Json> {
    SIGNALS.lock().unwrap().iter().rev().find(|(k, _)| *k == 4).and_then(|(_, t)| twidget_json::Json::parse(t))
}

#[test]
fn a_widget_boots_renders_and_is_recorded() {
    let assets = concat!(env!("CARGO_MANIFEST_DIR"), "/../../../src/main/assets/WidgetSandbox/WidgetJS/");
    let read = |name: &str| std::fs::read(format!("{assets}{name}")).unwrap();
    let (sandbox, validator, renderer) = (read("sandbox-bundle.js"), read("validator-bundle.js"), read("renderer-bundle.js"));
    let platform = TwsPlatform { thread_cpu_seconds, time_zone_offset, random };
    // SAFETY: the table lives in this frame and its functions for the process.
    unsafe { tws_init(&platform) };
    // SAFETY: the buffers live in this frame.
    unsafe { tws_register_resources(bytes(b"test"), bytes(&sandbox), bytes(&validator), bytes(&renderer)) };

    let host = TwsHost {
        ctx: std::ptr::null_mut(),
        renderer: TwrBackend { create_font, delete_font, text_width, load_image, canvas_run, canvas_read, canvas_release },
        signal,
        state,
        layer,
        selectable_text,
        record,
        intl,
        release,
    };
    let html = br#"<div id="a" style="padding:8px;background:#eef">Hello <b>widget</b></div>
<script>let n=0; const t=setInterval(()=>{document.getElementById('a').textContent='tick '+(++n); if(n>2) clearInterval(t)}, 30);
TelegramWidget.copyText; console.log('booted');</script>"#;
    let sdk = br#"{"data":{"chatData":null,"publicData":null},"context":{"canQuery":false,"chatType":"private"}}"#;
    let params = TwsCreate {
        key: bytes(b"test"),
        html: bytes(html),
        theme: bytes(br##"{"colorScheme":"light","params":{"bg_color":"#ffffff"}}"##),
        width: 320.0,
        dpr: 2.0,
        cpu_multiplier: 1,
        locale: bytes(b"en-US"),
        storage: bytes(b"{}"),
        sdk: bytes(sdk),
        stopped_label: bytes(b"Widget stopped"),
        visible: 1,
    };
    let mut error = Vec::<u8>::new();
    // SAFETY: the structs live in this frame; the callbacks are plain functions.
    let id = unsafe { tws_create(&params, &host, TwsSink { ctx: (&raw mut error).cast(), put: Some(put) }) };
    assert!(id > 0, "create failed: {}", String::from_utf8_lossy(&error));
    assert_eq!(tws_live_sessions(), 1);

    let deadline = Instant::now() + Duration::from_secs(20);
    let mut ms = 0.0f32;
    loop {
        tws_tick(id, ms, 1, 1, 1);
        ms += 16.0;
        std::thread::sleep(Duration::from_millis(16));
        let status = last_status();
        let ready = status.as_ref().is_some_and(|s| s.get("loaded").as_bool(false) && s.get("rendered").as_bool(false))
            && !RECORDS.lock().unwrap().is_empty();
        if ready || Instant::now() > deadline {
            break;
        }
    }
    let status = last_status().expect("no status signal");
    let text = String::from_utf8_lossy(&status.dump()).into_owned();
    assert!(status.get("loaded").as_bool(false), "{text}");
    assert!(status.get("rendered").as_bool(false), "{text}");
    assert_eq!(status.get("dead").as_str(), b"", "{text}");
    assert_eq!(status.get("error").as_str(), b"", "{text}");
    assert!(status.get("height").as_number(0.0) >= 50.0, "{text}");
    assert!(status.get("nodes").as_number(0.0) > 0.0, "{text}");
    assert!(status.get("tasks").as_number(0.0) > 0.0, "{text}");
    // memoryBytes: the engine samples it at most once a second, longer than this widget's work.
    assert!(status.get("boot").as_str().starts_with(b"sandbox bundle eval"), "{text}");
    let records = RECORDS.lock().unwrap().clone();
    assert!(!records.is_empty(), "no frame recorded; {text}");
    assert_eq!(records[0].0, 640, "the frame is the widget's width in device px");

    // The interval's text changes reach the renderer: more frames once it painted them.
    let before = records.len();
    for _ in 0..30 {
        tws_tick(id, ms, 1, 1, 1);
        ms += 16.0;
        std::thread::sleep(Duration::from_millis(16));
    }
    assert!(RECORDS.lock().unwrap().len() > before, "the widget's later changes were not painted");

    // The probe answers from inside the widget.
    let mut answer = Vec::<u8>::new();
    let code = b"document.getElementById('a').textContent";
    // SAFETY: the code and `answer` live in this frame; `put` appends to the Vec it is given.
    unsafe { tws_probe(id, bytes(code), TwsSink { ctx: (&raw mut answer).cast(), put: Some(put) }) };
    assert_eq!(String::from_utf8_lossy(&answer), "tick 3");

    tws_destroy(id);
    assert_eq!(tws_live_sessions(), 0);
    // Every thread that could call the context joined: it is released, once.
    let wait = Instant::now() + Duration::from_secs(5);
    while *RELEASED.lock().unwrap() == 0 && Instant::now() < wait {
        std::thread::sleep(Duration::from_millis(10));
    }
    assert_eq!(*RELEASED.lock().unwrap(), 1);
}
