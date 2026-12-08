//! The exported C functions (include/twidget_rust.h). Sessions are numbered: the bridge holds ids, never a Rust
//! pointer, so no handle crosses back. Each entry copies its buffers, catches a panic and answers what a failed call
//! answers.
//!
//! An entry that takes a buffer or a sink is `unsafe`: it reads the bytes and calls the sink as the bridge passes
//! them. Every `TwsBytes` is null or `size` readable bytes, and every `TwsSink` is callable with its context, for the
//! length of the call.

use std::panic::{AssertUnwindSafe, catch_unwind};

use crate::backend::{self, Host, TwsBytes, TwsHost, TwsPlatform, TwsSink};
use crate::render::Control;
use crate::session::{self, Create};
use crate::{flags, install_panic_log, log_error};

fn guarded<T>(failed: T, body: impl FnOnce() -> T) -> T {
    catch_unwind(AssertUnwindSafe(body)).unwrap_or_else(|_| {
        log_error("an entry of the C ABI panicked");
        failed
    })
}

fn with_session(id: i64, body: impl FnOnce(&session::Session)) {
    guarded((), || {
        if let Some(s) = session::get(id) {
            body(&s);
        }
    });
}

/// The process's OS answers, once, before any session.
///
/// # Safety
/// `platform` points to a table whose functions stay callable for the process's life, from any thread.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_init(platform: *const TwsPlatform) {
    install_panic_log();
    // SAFETY: the bridge passes a valid table or null; it is copied.
    if let Some(table) = unsafe { platform.as_ref() } {
        backend::set_platform(*table);
    }
}

/// The bundles under `key`, which `tws_create` names.
///
/// # Safety
/// The buffers are valid for the call (see the module's note).
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_register_resources(key: TwsBytes, sandbox: TwsBytes, validator: TwsBytes, renderer: TwsBytes) {
    // SAFETY: the caller's contract.
    guarded((), || unsafe { session::register_resources(key.to_vec(), sandbox.to_vec(), validator.to_vec(), renderer.to_vec()) });
}

/// What WidgetSandboxNative#create passes, as bytes.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct TwsCreate {
    pub key: TwsBytes,
    pub html: TwsBytes,
    pub theme: TwsBytes,
    pub width: f32,
    pub dpr: f32,
    pub cpu_multiplier: i32,
    pub locale: TwsBytes,
    pub storage: TwsBytes,
    pub sdk: TwsBytes,
    pub stopped_label: TwsBytes,
    pub visible: i32,
}

/// The widget-independent half of the next session's validator of the bundles under `key`, made now.
///
/// # Safety
/// `key` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_prepare(key: TwsBytes) {
    // SAFETY: the caller's contract.
    let key = unsafe { key.to_vec() };
    guarded((), || session::prepare(&key));
}

/// A new session: its id (> 0), or 0 with why into `error`. `host` is the session's; the bridge frees its context
/// when `release` is called, after the session's last call with it (also when this fails).
///
/// # Safety
/// `params` and `host` are null or point to valid structs, whose buffers and `error` are valid for the call;
/// `host`'s callbacks stay callable from any thread until `release`.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_create(params: *const TwsCreate, host: *const TwsHost, error: TwsSink) -> i64 {
    // SAFETY: the caller's contract; both structs are copied.
    let (Some(p), Some(host)) = (unsafe { params.as_ref() }.copied(), unsafe { host.as_ref() }.copied()) else {
        // SAFETY: the caller's contract.
        unsafe { error.put(b"no parameters") };
        return 0;
    };
    // SAFETY: the caller's contract for the buffers of `params`.
    let c = unsafe {
        Create {
            key: p.key.to_vec(),
            html: p.html.to_vec(),
            theme: p.theme.to_vec(),
            width: p.width,
            dpr: p.dpr,
            cpu_multiplier: p.cpu_multiplier,
            locale: p.locale.to_vec(),
            storage: p.storage.to_vec(),
            sdk: p.sdk.to_vec(),
            stopped_label: p.stopped_label.to_vec(),
            visible: p.visible != 0,
        }
    };
    let made = catch_unwind(AssertUnwindSafe(|| session::create(c, Host::new(host))));
    match made {
        Ok(Ok(id)) => id,
        Ok(Err(why)) => {
            // SAFETY: the caller's contract.
            unsafe { error.put(why.as_bytes()) };
            0
        }
        Err(_) => {
            // SAFETY: the caller's contract.
            unsafe { error.put(b"the session panicked while it was built") };
            0
        }
    }
}

/// The session ends: closed and its threads joined before this returns.
#[unsafe(no_mangle)]
pub extern "C" fn tws_destroy(id: i64) {
    guarded((), || session::destroy(id));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_visible(id: i64, visible: i32) {
    with_session(id, |s| s.set_visible(visible != 0));
}

/// # Safety
/// `theme` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_theme(id: i64, theme: TwsBytes) {
    // SAFETY: the caller's contract.
    let theme = unsafe { theme.to_vec() };
    with_session(id, |s| s.set_theme(&theme));
}

/// # Safety
/// `area` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_safe_area(id: i64, area: TwsBytes) {
    // SAFETY: the caller's contract.
    let area = unsafe { area.to_vec() };
    with_session(id, |s| s.set_safe_area(&area));
}

/// # Safety
/// `data` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_data(id: i64, data: TwsBytes) {
    // SAFETY: the caller's contract.
    let data = unsafe { data.to_vec() };
    with_session(id, |s| s.set_data(&data));
}

/// The client's answer to request `request`; `result` counts only with `has_result`.
///
/// # Safety
/// `result` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_answer(id: i64, request: i64, failure: i32, result: TwsBytes, has_result: i32) {
    // SAFETY: the caller's contract.
    let result = (has_result != 0).then(|| unsafe { result.to_vec() });
    with_session(id, |s| s.answer(request, failure, result));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_width(id: i64, width: f32) {
    with_session(id, |s| s.control(Control::Width(width)));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_tick(id: i64, ms: f32, frame: i32, animate: i32, paint: i32) {
    with_session(id, |s| s.control(Control::Tick { ms, frame: frame != 0, animate: animate != 0, paint: paint != 0 }));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_repaint(id: i64) {
    with_session(id, |s| s.control(Control::Repaint));
}

#[unsafe(no_mangle)]
#[allow(clippy::too_many_arguments)]
pub extern "C" fn tws_touch(id: i64, action: i32, x: f32, y: f32, pointer: i32, primary: i32, mouse: i32, modifiers: i32, button: i32) {
    with_session(id, |s| s.control(Control::Touch { action, x, y, pointer, primary: primary != 0, mouse: mouse != 0, modifiers, button }));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_hover(id: i64, action: i32, x: f32, y: f32, modifiers: i32) {
    with_session(id, |s| s.control(Control::Hover { action, x, y, modifiers }));
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_set_conformance(enabled: i32) {
    flags::set_conformance(enabled != 0);
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_set_attack_scan(enabled: i32) {
    flags::set_attack_scan(enabled != 0);
}

/// The debug runners' limits for every new session (JSON), or none for an empty buffer.
///
/// # Safety
/// `json` is valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_set_limits(json: TwsBytes) {
    // SAFETY: the caller's contract.
    let json = unsafe { json.to_vec() };
    guarded((), || session::set_limits(json));
}

/// Trusted code evaluated in the widget's context, its answer into `out` ("closed" for no session). The host
/// harness only.
///
/// # Safety
/// `code` and `out` are valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn tws_probe(id: i64, code: TwsBytes, out: TwsSink) {
    // SAFETY: the caller's contract.
    let code = unsafe { code.to_vec() };
    let answer = guarded(b"closed".to_vec(), || session::get(id).map_or_else(|| b"closed".to_vec(), |s| s.probe(&code)));
    // SAFETY: the caller's contract.
    unsafe { out.put(&answer) };
}

#[unsafe(no_mangle)]
pub extern "C" fn tws_live_sessions() -> i32 {
    guarded(0, || session::live_sessions() as i32)
}

/// The steady clock the renderers read, in seconds.
#[unsafe(no_mangle)]
pub extern "C" fn tws_clock() -> f64 {
    crate::render::clock_s()
}
