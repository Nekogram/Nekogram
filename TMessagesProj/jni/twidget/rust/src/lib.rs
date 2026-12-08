//! The Rust half of libtwidget.so: one widget session of the engine process end to end in safe Rust (widget-sandbox's
//! hosted runtime: the sandbox engine on Nova, the trusted validator, the served host's glue; twidget's renderer on
//! the litehtml port), behind the C ABI twidget-bridge.cpp calls (include/twidget_rust.h). The bridge keeps JNI: it
//! hands Java's bytes in and takes the session's calls out through callback tables.
//!
//! This crate holds the library's `unsafe`, only for the C ABI: reading the bridge's buffers, calling its callbacks
//! with their context, the tables' `Send`/`Sync`, the exported symbols. Everything past the tables is safe Rust. The
//! other `unsafe` linked is nova_meter's allocator.
//!
//! Every entry catches a panic: a session that panicked keeps running as far as it can and the entry answers its
//! failure; a panic never unwinds into C++.

#![deny(unsafe_op_in_unsafe_fn)]

mod backend;
#[doc(hidden)]
pub mod encode;
mod ffi;
mod render;
mod scan;
mod session;

pub use backend::{TwrBackend, TwsBytes, TwsHost, TwsPlatform, TwsSink};
pub use ffi::*;

/// The library's allocator: nova-safe's metering allocator, on which `twidget_js` counts each widget engine's bytes
/// for its memory limit. Its `unsafe` is nova_meter's (audited in nova-safe).
#[global_allocator]
static METERED: nova_meter::Metered = nova_meter::Metered;

/// The debug runners' switches, process-wide as the client sets them.
pub(crate) mod flags {
    use std::sync::atomic::{AtomicBool, Ordering};

    static CONFORMANCE: AtomicBool = AtomicBool::new(false);
    static ATTACK_SCAN: AtomicBool = AtomicBool::new(false);

    /// The conformance runner reads each widget's `data-conformance` verdict (signals 9, 16, 17, 18) and the
    /// diagnostics go to logcat.
    pub(crate) fn conformance() -> bool {
        CONFORMANCE.load(Ordering::Relaxed)
    }
    pub(crate) fn set_conformance(on: bool) {
        CONFORMANCE.store(on, Ordering::Relaxed);
    }

    /// The attack runner hears of every URL that could reach the network (signal 10).
    pub(crate) fn attack_scan() -> bool {
        ATTACK_SCAN.load(Ordering::Relaxed)
    }
    pub(crate) fn set_attack_scan(on: bool) {
        ATTACK_SCAN.store(on, Ordering::Relaxed);
    }
}

#[cfg(target_os = "android")]
fn android_log(priority: i32, tag: &std::ffi::CStr, text: &str) {
    unsafe extern "C" {
        fn __android_log_write(prio: i32, tag: *const std::ffi::c_char, text: *const std::ffi::c_char) -> i32;
    }
    let mut bytes: Vec<u8> = text.bytes().filter(|&b| b != 0).collect();
    bytes.push(0);
    // SAFETY: both strings are NUL-terminated and live for the call.
    unsafe {
        __android_log_write(priority, tag.as_ptr(), bytes.as_ptr().cast());
    }
}

#[cfg(not(target_os = "android"))]
fn android_log(_priority: i32, tag: &std::ffi::CStr, text: &str) {
    eprintln!("{}: {text}", tag.to_string_lossy());
}

/// An error line in logcat (TwidgetRust).
pub(crate) fn log_error(text: &str) {
    android_log(6, c"TwidgetRust", text);
}

/// The debug runs' diagnostic lines (WidgetEngine), where the runners' scripts read them.
pub(crate) fn log_info(text: &str) {
    android_log(4, c"WidgetEngine", text);
}

/// Panics are logged before they unwind to the entry that catches them.
pub(crate) fn install_panic_log() {
    static ONCE: std::sync::Once = std::sync::Once::new();
    ONCE.call_once(|| {
        let previous = std::panic::take_hook();
        std::panic::set_hook(Box::new(move |info| {
            log_error(&format!("panic: {info}"));
            previous(info);
        }));
    });
}
