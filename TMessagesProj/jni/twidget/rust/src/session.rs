//! One widget session of the engine process: widget-sandbox's hosted runtime (the sandbox engine on Nova, the
//! trusted validator, the served host's glue) with the Android renderer, and what the client hears of it. The
//! runtime's calls to its host arrive at [`AndroidSink`], which keeps the widget's diagnostics as the C++
//! WidgetHost kept them and turns them into the client's signals (WidgetSandboxSession#onSignal) with the same
//! payloads.

use std::collections::{BTreeMap, HashMap};
use std::sync::atomic::{AtomicBool, AtomicI64, Ordering};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError, Weak};

use twidget_bundle_stamp::SandboxResources;
use twidget_engine::{
    QueryAnswer, SandboxConfig, SandboxHostedStart, SandboxStats, WidgetButtonTokens, WidgetContentSafeArea, WidgetSafeArea,
    WidgetTextTokens, WidgetTheme,
};
use twidget_host::{HostedPlatform, HostedRendererFactory, Renderer as HostRenderer, SandboxHostedRuntime};
use twidget_intl::BasicIntl;
use twidget_js::Platform;
use twidget_json::Json;
use twidget_sdk_policy::{
    self as sdk, DEFAULT_RESIZE_ANCHOR, WidgetContext, WidgetData, WidgetRequestFailure, WidgetStorage, WidgetSurface, WidgetViewer,
};
use twidget_server::coding::decode_wallet;
use twidget_server::{HostedRuntime, SandboxRemoteOutcome, SandboxRemoteSink};

use crate::backend::{Host, HostCell, OsPlatform};
use crate::render::{AndroidRenderer, Control};
use crate::{flags, log_info, scan};

/// How the hosted runtime reports a widget it could not build (its engine, validator or renderer).
const NOT_BUILT: &[u8] = b"the widget could not be built in the engine process: ";

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(PoisonError::into_inner)
}

// ---- The client's inputs, as WidgetMedia and WidgetSandboxTheme build them ----

/// {"colorScheme","params":{key:"#rrggbb"},"button":{...},"text":{...}} (docs/sdk-v1.md §2.3, §2.4).
pub(crate) fn parse_theme(json: &[u8]) -> WidgetTheme {
    let mut theme = WidgetTheme::default();
    let Some(value) = Json::parse(json) else {
        return theme;
    };
    theme.color_scheme = if value.get("colorScheme").as_str() == b"dark" { b"dark".to_vec() } else { b"light".to_vec() };
    for (key, color) in value.get("params").obj() {
        if color.is_string() {
            theme.params.insert(key.clone(), color.as_str().to_vec());
        }
    }
    let button = value.get("button");
    let text = |key: &str| button.get(key).is_string().then(|| button.get(key).as_str().to_vec());
    let number = |key: &str| button.get(key).is_number().then(|| button.get(key).as_number(0.0));
    theme.button = WidgetButtonTokens {
        bg: text("bg"),
        text: text("text"),
        radius: text("radius"),
        font: text("font"),
        padding: text("padding"),
        height: text("height"),
        pressed_opacity: number("pressedOpacity"),
        disabled_opacity: number("disabledOpacity"),
    };
    let tokens = value.get("text");
    theme.text = WidgetTextTokens {
        font_size: tokens.get("fontSize").is_number().then(|| tokens.get("fontSize").as_number(0.0)),
        line_height: tokens.get("lineHeight").is_number().then(|| tokens.get("lineHeight").as_number(0.0)),
        padding: tokens.get("padding").is_string().then(|| tokens.get("padding").as_str().to_vec()),
    };
    theme
}

/// {"chatData","publicData"}; absent or null fields are none.
fn parse_data(value: &Json) -> WidgetData {
    let text = |key: &str| value.get(key).is_string().then(|| value.get(key).as_str().to_vec());
    WidgetData { chat_data: text("chatData"), public_data: text("publicData") }
}

/// {"isCopy","canQuery","backgroundQuery","chatType","viewer":{"id","firstName","lastName","username","isPremium"},
/// "preview","wallet","surface"}; absent or null fields are none.
fn parse_context(value: &Json) -> WidgetContext {
    let mut context = WidgetContext {
        is_copy: value.get("isCopy").as_bool(false),
        can_query: value.get("canQuery").as_bool(false),
        background_query: value.get("backgroundQuery").as_bool(false),
        preview: value.get("preview").as_bool(false),
        // Gram Wallet for this user (docs/sdk-v1.md §5.13): the widget gets TelegramWidget.wallet where it may ask.
        wallet: value.get("wallet").as_bool(false),
        ..WidgetContext::default()
    };
    if value.get("chatType").is_string() {
        context.chat_type = value.get("chatType").as_str().to_vec();
    }
    // The bot's profile page (docs/sdk-v1.md §2.19): no chat there, the glue drops a chat type itself.
    if value.get("surface").as_str() == b"profile" {
        context.surface = WidgetSurface::Profile;
    }
    let viewer = value.get("viewer");
    if viewer.get("id").is_number() {
        let text = |key: &str| viewer.get(key).is_string().then(|| viewer.get(key).as_str().to_vec());
        context.viewer = Some(WidgetViewer {
            id: viewer.get("id").as_number(0.0) as i64,
            first_name: text("firstName"),
            last_name: text("lastName"),
            username: text("username"),
            is_premium: viewer.get("isPremium").as_bool(false),
        });
    }
    context
}

/// {"top","right","bottom","left","cornerLeft","cornerRight"} in CSS px (docs/sdk-v1.md §2.17); a missing one is 0.
fn parse_safe_area(value: &Json) -> WidgetContentSafeArea {
    let get = |key: &str| {
        if value.get(key).is_number() { value.get(key).as_number(0.0) } else { 0.0 }
    };
    WidgetContentSafeArea {
        top: get("top"),
        right: get("right"),
        bottom: get("bottom"),
        left: get("left"),
        corner_left: get("cornerLeft"),
        corner_right: get("cornerRight"),
    }
}

/// {"top","right","bottom","left"} in CSS px, the device's edges (docs/sdk-v1.md §2.17); a missing one is 0.
fn parse_device_safe_area(value: &Json) -> WidgetSafeArea {
    let get = |key: &str| {
        if value.get(key).is_number() { value.get(key).as_number(0.0) } else { 0.0 }
    };
    WidgetSafeArea { top: get("top"), right: get("right"), bottom: get("bottom"), left: get("left") }
}

/// {"local":{k:v},"session":{k:v}} as WidgetSandboxStorage keeps it.
fn parse_storage(json: &[u8]) -> WidgetStorage {
    let mut storage = WidgetStorage::default();
    let Some(value) = Json::parse(json) else {
        return storage;
    };
    for (key, v) in value.get("local").obj() {
        storage.local.insert(key.clone(), v.as_str().to_vec());
    }
    for (key, v) in value.get("session").obj() {
        storage.session.insert(key.clone(), v.as_str().to_vec());
    }
    storage
}

// ---- The process's state: the bundles, the debug runners' limits, the live sessions ----

static RESOURCES: OnceLock<Mutex<HashMap<Vec<u8>, Arc<SandboxResources>>>> = OnceLock::new();

fn resources_map() -> &'static Mutex<HashMap<Vec<u8>, Arc<SandboxResources>>> {
    RESOURCES.get_or_init(|| Mutex::new(HashMap::new()))
}

/// The bundles as bytes under `key`, which `create` then names: the isolated process reads them from the APK's
/// assets and has no files of its own to put them in. Nova compiles each bundle once a process.
pub(crate) fn register_resources(key: Vec<u8>, sandbox: Vec<u8>, validator: Vec<u8>, renderer: Vec<u8>) {
    let value = Arc::new(SandboxResources { sandbox_bundle: sandbox, validator_bundle: validator, renderer_bundle: renderer });
    lock(resources_map()).insert(key, value);
}

/// The bundles registered under `key`, else read from the directory `key` names (the private builds' in-process
/// engine of the debug runners, which has the app's files), kept under it.
fn resources(key: &[u8]) -> Option<Arc<SandboxResources>> {
    let mut map = lock(resources_map());
    if let Some(found) = map.get(key) {
        return Some(Arc::clone(found));
    }
    let dir = std::str::from_utf8(key).ok().filter(|k| k.starts_with('/'))?;
    let read = Arc::new(SandboxResources::from_directory(dir).ok()?);
    map.insert(key.to_vec(), Arc::clone(&read));
    Some(read)
}

/// A process kept ready for a widget makes the widget-independent half of its validator now (its thread, its context
/// with the bundle evaluated: most of what `create` otherwise waits for); the next session of these bundles takes it.
/// The engine's own context is not made ahead: the sandbox bundle reads the clock while it is evaluated (the origin of
/// the widget's performance.now()), so a context evaluated early would start the widget's clock early.
pub(crate) fn prepare(key: &[u8]) {
    if let (Some(resources), Some(os)) = (resources(key), OsPlatform::get()) {
        twidget_engine::TrustedValidator::prepare(resources, Arc::new(os));
    }
}

/// Debug (the stress kit's measure pass, packages/stress/CLIENTS.md): limits every new session takes instead of the
/// defaults, as JSON {"policy","cpuQuotaMs","cpuQuotaWindowMs","mainThreadQuotaMs","maxTimers","memoryLimitBytes"}.
static LIMITS: Mutex<Vec<u8>> = Mutex::new(Vec::new());

pub(crate) fn set_limits(json: Vec<u8>) {
    *lock(&LIMITS) = json;
}

static SESSIONS: OnceLock<Mutex<HashMap<i64, Arc<Session>>>> = OnceLock::new();
static NEXT_ID: AtomicI64 = AtomicI64::new(1);

fn sessions() -> &'static Mutex<HashMap<i64, Arc<Session>>> {
    SESSIONS.get_or_init(|| Mutex::new(HashMap::new()))
}

pub(crate) fn get(id: i64) -> Option<Arc<Session>> {
    lock(sessions()).get(&id).cloned()
}

pub(crate) fn live_sessions() -> usize {
    lock(sessions()).len()
}

/// The session `id` ends: closed, its threads joined, on the calling thread. A call into it that another thread is in
/// the middle of (they only post) ends first.
pub(crate) fn destroy(id: i64) {
    let Some(mut session) = lock(sessions()).remove(&id) else {
        return;
    };
    session.runtime.close();
    loop {
        match Arc::try_unwrap(session) {
            Ok(last) => return drop(last),
            Err(shared) => {
                session = shared;
                std::thread::yield_now();
            }
        }
    }
}

// ---- A session ----

/// What `create` takes, as WidgetSandboxNative#create passes it.
pub(crate) struct Create {
    pub key: Vec<u8>,
    pub html: Vec<u8>,
    pub theme: Vec<u8>,
    pub width: f32,
    pub dpr: f32,
    pub cpu_multiplier: i32,
    pub locale: Vec<u8>,
    pub storage: Vec<u8>,
    pub sdk: Vec<u8>,
    pub stopped_label: Vec<u8>,
    pub visible: bool,
}

pub(crate) struct Session {
    runtime: Arc<SandboxHostedRuntime>,
    sink: Arc<AndroidSink>,
}

impl Drop for Session {
    fn drop(&mut self) {
        // Dropping the runtime closes it and joins the served host's threads; its renderer goes after them.
        self.runtime.close();
    }
}

/// The config the widget boots with: the client's options, its CPU multiplier and the debug runners' limits.
fn config(c: &Create, sdk_json: Option<&Json>) -> (SandboxConfig, f64) {
    let mut config = SandboxConfig {
        // The widget's first task runs as shown or hidden from the start: a hidden widget's timers wait at least a
        // second and its frames not at all, so a shown one must not boot hidden.
        visible: c.visible,
        inner_width: f64::from(c.width),
        device_pixel_ratio: f64::from(c.dpr),
        features: vec![b"webAnimations".to_vec()],
        locale: c.locale.clone(),
        storage: parse_storage(&c.storage),
        ..SandboxConfig::default()
    };
    let mut viewport_height = 0.0;
    if let Some(value) = sdk_json {
        config.data = parse_data(value.get("data"));
        config.context = parse_context(value.get("context"));
        // The client's time over the widget's corner at boot, so the first height already has its band.
        config.content_safe_area = parse_safe_area(value.get("contentSafeArea"));
        // A profile page (context.surface): the device's edges and the whole area edge to edge, before the first
        // render.
        config.safe_area = parse_device_safe_area(value.get("safeArea"));
        if value.get("viewportHeight").is_number() {
            viewport_height = value.get("viewportHeight").as_number(0.0);
        }
    }
    let multiplier = f64::from(c.cpu_multiplier);
    config.cpu_limit_ms *= multiplier;
    config.cpu_quota_ms *= multiplier;
    config.main_thread_quota_ms *= multiplier;
    if let Some(l) = Json::parse(&*lock(&LIMITS)).filter(Json::is_object) {
        if l.get("policy").is_string() {
            config.policy = l.get("policy").as_str().to_vec();
        }
        for (key, field) in [
            ("cpuQuotaMs", &mut config.cpu_quota_ms),
            ("cpuQuotaWindowMs", &mut config.cpu_quota_window_ms),
            ("mainThreadQuotaMs", &mut config.main_thread_quota_ms),
        ] {
            if l.get(key).is_number() {
                *field = l.get(key).as_number(0.0);
            }
        }
        if l.get("maxTimers").is_number() {
            config.max_timers = l.get("maxTimers").as_int(config.max_timers);
        }
        if l.get("memoryLimitBytes").is_number() {
            config.memory_limit_bytes = l.get("memoryLimitBytes").as_number(0.0) as usize;
        }
    }
    (config, viewport_height)
}

/// Builds and starts a session; its id, or why it could not be built.
pub(crate) fn create(c: Create, host: Host) -> Result<i64, String> {
    // First: from here on every way out releases the bridge's context.
    let cell = Arc::new(HostCell::new(host));
    let Some(os) = OsPlatform::get() else {
        return Err("the engine process gave no platform (tws_init)".to_string());
    };
    let platform: Arc<dyn Platform> = Arc::new(os);
    let Some(resources) = resources(&c.key) else {
        return Err("no bundles were registered under this key".to_string());
    };
    let sdk_json = Json::parse(&c.sdk);
    let (config, viewport_height) = config(&c, sdk_json.as_ref());
    let preview = config.context.preview;
    let start = SandboxHostedStart {
        theme: parse_theme(&c.theme),
        stopped_label: c.stopped_label.clone(),
        // The attack runner scans every batch the validator passed (signal 10).
        validated_ops: flags::attack_scan(),
        viewport_height,
    };
    let sink = Arc::new(AndroidSink::new(Arc::clone(&cell)));
    let dpr = f64::from(c.dpr);
    let for_renderer = Arc::clone(&cell);
    let factory: HostedRendererFactory = Arc::new(move |_, theme: &[u8], width: f64, platform: Arc<HostedPlatform>| {
        let renderer = AndroidRenderer::new(Arc::clone(&for_renderer), width, dpr, theme == b"dark", preview, &platform)?;
        Ok(Some(Box::new(renderer) as Box<dyn HostRenderer>))
    });
    let runtime = Arc::new(SandboxHostedRuntime::new(Arc::clone(&sink) as Arc<dyn SandboxRemoteSink>, resources, Some(factory), platform));
    let _ = sink.runtime.set(Arc::downgrade(&runtime));
    runtime.start(&c.html, config, start);
    sink.creating.store(false, Ordering::SeqCst);
    if let Some(failure) = lock(&sink.state).build_failure.take() {
        return Err(String::from_utf8_lossy(&failure).into_owned());
    }
    let id = NEXT_ID.fetch_add(1, Ordering::SeqCst);
    lock(sessions()).insert(id, Arc::new(Session { runtime, sink }));
    Ok(id)
}

impl Session {
    pub(crate) fn set_visible(&self, visible: bool) {
        self.runtime.set_visible(visible);
    }

    /// The chat's theme changed. A widget whose engine died keeps its renderer, which the runtime no longer
    /// re-themes: its last frame follows the scheme and the variables, as the C++ host's renderer did.
    pub(crate) fn set_theme(&self, json: &[u8]) {
        let theme = parse_theme(json);
        if self.sink.dead() {
            let dark = theme.color_scheme == b"dark";
            let mut body = Json::object();
            body.set("colorScheme", if dark { "dark" } else { "light" })
                .set("params", sdk::theme_params_json(&sdk::check_theme_params_map(&theme.params)))
                .set("button", theme.button.json())
                .set("text", theme.text.json());
            let mut message = Json::object();
            message.set("type", "theme").set("theme", body);
            self.control(Control::Theme { dark, message: message.dump() });
        }
        self.runtime.theme(theme);
    }

    /// What the client draws over the widget changed with the bubble's layout: the content inset alone, or on a
    /// profile page {"content":{…},"device":{…},"viewportHeight":h} on a rotation or a window resize. Never per frame.
    pub(crate) fn set_safe_area(&self, json: &[u8]) {
        let Some(v) = Json::parse(json) else { return };
        if v.get("content").is_object() || v.get("device").is_object() || v.get("viewportHeight").is_number() {
            if v.get("viewportHeight").is_number() {
                let viewport = v.get("viewportHeight").as_number(0.0);
                if viewport >= 0.0 {
                    self.runtime.viewport_height(viewport);
                }
            }
            self.runtime.safe_area(parse_device_safe_area(v.get("device")));
            self.runtime.content_safe_area(parse_safe_area(v.get("content")));
            return;
        }
        self.runtime.content_safe_area(parse_safe_area(&v));
    }

    /// The widget's state changed (updateMessageWidgetData, a polled public_data): the full state.
    pub(crate) fn set_data(&self, json: &[u8]) {
        if let Some(value) = Json::parse(json) {
            self.runtime.set_data(parse_data(&value));
        }
    }

    /// The client's answer to request or wallet call `request` (signals 12, 19): `failure` 0 answered (`result`, none
    /// for none), 1 timeout, 2 rate limited, 3 failed; a wallet call's also 4 rejected, 5 bad request. Once; an
    /// unknown or answered id is ignored.
    pub(crate) fn answer(&self, request: i64, failure: i32, result: Option<Vec<u8>>) {
        let outcome = match failure {
            1 => SandboxRemoteOutcome::Failure(WidgetRequestFailure::Timeout),
            2 => SandboxRemoteOutcome::Failure(WidgetRequestFailure::RateLimited),
            3 => SandboxRemoteOutcome::Failure(WidgetRequestFailure::Failed),
            4 => SandboxRemoteOutcome::Failure(WidgetRequestFailure::Rejected),
            5 => SandboxRemoteOutcome::Failure(WidgetRequestFailure::BadRequest),
            _ => SandboxRemoteOutcome::Answer(result),
        };
        self.runtime.answer(request, &outcome);
    }

    /// The client's input for the renderer, on the glue's host thread in order.
    pub(crate) fn control(&self, control: Control) {
        self.runtime.platform(&control.encode());
    }

    /// Trusted code evaluated in the widget's context (the host harness only).
    pub(crate) fn probe(&self, code: &[u8]) -> Vec<u8> {
        self.runtime.probe(code)
    }
}

// ---- What the runtime tells its host ----

/// The widget's diagnostics as the C++ WidgetHost kept them (WidgetDiagnostics), as far as the client reads them.
#[derive(Default)]
struct Diagnostics {
    diags: BTreeMap<Vec<u8>, Vec<Vec<u8>>>,
    stats: SandboxStats,
    nodes: i32,
    loaded: bool,
    rendered: bool,
    dead: Option<Vec<u8>>,
    last_error: Option<Vec<u8>>,
    tasks_at_error: i32,
    height: f64,
    resize_anchor: Vec<u8>,
    watches_public_data: bool,
    /// Debug runs: the diagnostics already in logcat per kind, the last error logged, whether the boot was.
    logged: BTreeMap<Vec<u8>, usize>,
    logged_error: Vec<u8>,
    boot_logged: bool,
    /// The death of a widget the runtime could not build, while `create` waits for it.
    build_failure: Option<Vec<u8>>,
}

pub(crate) struct AndroidSink {
    host: Arc<HostCell>,
    intl: BasicIntl,
    state: Mutex<Diagnostics>,
    creating: AtomicBool,
    /// The session's runtime, for the calls this sink must settle itself.
    runtime: OnceLock<Weak<SandboxHostedRuntime>>,
}

impl AndroidSink {
    fn new(host: Arc<HostCell>) -> AndroidSink {
        let mut d = Diagnostics { resize_anchor: DEFAULT_RESIZE_ANCHOR.as_bytes().to_vec(), ..Diagnostics::default() };
        // The engine names itself, as the C++ glue's Nova did.
        let engine = format!("nova-safe {} (widget-sandbox's Rust engine end)", option_env!("NOVA_EMBED_COMMIT").unwrap_or("unknown"));
        d.diags.insert(b"engine".to_vec(), vec![engine.into_bytes()]);
        d.boot_logged = !flags::conformance();
        AndroidSink { host, intl: BasicIntl, state: Mutex::new(d), creating: AtomicBool::new(true), runtime: OnceLock::new() }
    }

    fn dead(&self) -> bool {
        lock(&self.state).dead.is_some()
    }

    fn signal(&self, kind: i32, text: &[u8]) {
        self.host.host().signal(kind, text);
    }

    /// The client's view of the widget changed: signal 4 with what WidgetSandboxSession reads, and in debug runs every
    /// new diagnostic in logcat once.
    fn changed(&self, mut d: MutexGuard<'_, Diagnostics>) {
        if flags::conformance() {
            let d = &mut *d;
            for (kind, details) in &d.diags {
                let seen = d.logged.entry(kind.clone()).or_insert(0);
                for detail in &details[(*seen).min(details.len())..] {
                    log_info(&format!(
                        "diag {}: {}",
                        String::from_utf8_lossy(kind),
                        String::from_utf8_lossy(&detail[..detail.len().min(400)])
                    ));
                }
                *seen = details.len();
            }
            let error = d.last_error.clone().unwrap_or_default();
            if !error.is_empty() && error != d.logged_error {
                log_info(&format!("error: {}", String::from_utf8_lossy(&error[..error.len().min(400)])));
            }
            d.logged_error = error;
        }
        // Debug runs: how long the engine's own bundle took, once.
        if !d.boot_logged
            && let Some(boot) = d.diags.get(&b"boot"[..]).and_then(|v| v.first())
        {
            log_info(&format!("boot: {}", String::from_utf8_lossy(boot)));
            d.boot_logged = true;
        }
        let last = |kind: &[u8]| d.diags.get(kind).and_then(|v| v.last()).cloned();
        let mut j = Json::object();
        j.set("loaded", d.loaded).set("rendered", d.rendered).set("nodes", d.nodes).set("jsMs", d.stats.js_ms).set("tasks", d.stats.tasks);
        j.set("queries", d.stats.queries).set("queryMs", d.stats.query_ms).set("throttled", d.stats.throttled_tasks);
        // What the quotas count besides the widget's own JavaScript, and the engine's last word on a deferral.
        j.set("validatorMs", d.stats.validator_ms);
        if let Some(held) = last(b"cpu-throttled") {
            j.set("throttle", held);
        }
        j.set("memoryBytes", d.stats.memory_bytes as f64).set("height", d.height);
        // The edge that stays put when the height changes (docs/sdk-v1.md §2.12): set before the size it anchors.
        j.set("resizeAnchor", d.resize_anchor.as_slice());
        j.set("dead", d.dead.clone().unwrap_or_default()).set("error", d.last_error.clone().unwrap_or_default());
        if let Some(engine) = last(b"engine") {
            j.set("engine", engine);
        }
        // How the sandbox bundle was evaluated and how long it took.
        if let Some(boot) = last(b"boot") {
            j.set("boot", boot);
        }
        if let Some((kind, details)) = d.diags.iter().next_back() {
            j.set("diagnostic", [kind.as_slice(), b": ", details.last().map_or(&[][..], Vec::as_slice)].concat());
        }
        // Under the lock: the engine's thread and the glue's both report here, and the client must get the snapshots
        // in the order they were taken (a later one never overwritten by an earlier, a death never by a status).
        self.signal(4, &j.dump());
        drop(d);
    }
}

impl SandboxRemoteSink for AndroidSink {
    // The served host's glue answers the engine's render calls itself: these reach no hosted sink.
    fn remote_task_started(&self) {}
    fn remote_task_completed(&self) {}
    fn remote_ops(&self, _json: &[u8]) {}
    fn remote_query(&self, _json: &[u8]) -> QueryAnswer {
        QueryAnswer { json: b"{\"error\":\"dead\"}".to_vec(), binary: None, platform_seconds: 0.0 }
    }
    fn remote_listen(&self, _json: &[u8]) {}
    fn remote_prevent_default(&self, _json: &[u8]) {}
    fn remote_anim(&self, _json: &[u8]) {}
    fn remote_requests_frame(&self) {}

    /// Android ICU through Java; what it cannot answer (API < 24, ListFormatter < 26) the engine's own BasicIntl
    /// formats, English-style, rather than leaving the widget without a value.
    fn remote_intl(&self, request_json: &[u8]) -> Vec<u8> {
        let answer = self.host.host().intl(request_json);
        if !answer.is_empty() {
            return answer;
        }
        Json::parse(request_json).map(|request| self.intl.format(&request)).unwrap_or_default()
    }

    fn remote_log(&self, level: &[u8], text: &[u8]) {
        let mut d = lock(&self.state);
        if level == b"error" && text.starts_with(b"Uncaught ") {
            d.last_error = Some(text.to_vec());
            d.tasks_at_error = d.stats.tasks;
        }
        self.changed(d);
    }

    fn remote_diag(&self, kind: &[u8], detail: &[u8]) {
        let mut d = lock(&self.state);
        let entry = d.diags.entry(kind.to_vec()).or_default();
        if entry.len() < 50 {
            entry.push(detail.to_vec());
        }
        self.changed(d);
    }

    /// What the widget asks the client to do, checked again as the engine checked it (docs/sdk-v1.md §5.2, §5.3): the
    /// engine forwards only the calls that passed, an action once.
    fn remote_bridge(&self, method: &[u8], args_json: &[u8]) {
        let args = Json::parse(args_json).unwrap_or_else(Json::array);
        if let Some(action) = sdk::check_bridge_call(&Json::from(method), &args).and_then(|call| call.action) {
            self.signal(5, &action.to_json().dump());
        }
        self.changed(lock(&self.state));
    }

    /// TelegramWidget.copyText on a tap: the client copies it and shows it (signal 13).
    fn remote_copy_text(&self, text: &[u8]) {
        self.signal(13, text);
    }

    /// A request to the bot, checked (docs/sdk-v1.md §5.11): the client answers it with
    /// messages.getBotWidgetQueryAnswer through `answer` (signal 12, {"id","data","wallet"}).
    fn remote_request(&self, id: i64, data: &[u8], wallet: bool) {
        let mut j = Json::object();
        j.set("id", id as f64).set("data", data).set("wallet", wallet);
        self.signal(12, &j.dump());
    }

    /// A wallet call, checked (docs/sdk-v1.md §5.13; only with context.wallet): signal 19,
    /// {"id","call":{"method","transaction"|"payload","data"}}, TON Connect's field names.
    fn remote_wallet(&self, id: i64, payload: &[u8]) {
        if let Some(call) = decode_wallet(payload) {
            let mut j = Json::object();
            j.set("id", id as f64).set("call", call.to_json());
            self.signal(19, &j.dump());
        } else if let Some(runtime) = self.runtime.get().and_then(Weak::upgrade) {
            // Not one the client can show: it fails, so the widget's promise settles.
            runtime.answer(id, &SandboxRemoteOutcome::Failure(WidgetRequestFailure::Failed));
        }
    }

    /// The new full content of a Web Storage area (docs/sdk-v1.md §5.4): signal 8, {"area","values"}.
    fn remote_storage(&self, commit_json: &[u8]) {
        if let Some(commit) = Json::parse(commit_json) {
            for area in ["local", "session"] {
                if let Some(values) = commit.find(area).filter(|v| v.is_object()) {
                    let mut j = Json::object();
                    j.set("area", area).set("values", values.clone());
                    self.signal(8, &j.dump());
                }
            }
        }
        self.changed(lock(&self.state));
    }

    fn remote_resize_anchor(&self, edge: &[u8]) {
        let mut d = lock(&self.state);
        if d.resize_anchor == edge {
            return;
        }
        d.resize_anchor = edge.to_vec();
        self.changed(d);
    }

    /// TelegramWidget.watchPublicData() / unwatchPublicData(): poll a shared widget's public_data while on (signal 14),
    /// on a change only.
    fn remote_watches_public_data(&self, on: bool) {
        let mut d = lock(&self.state);
        if d.watches_public_data == on {
            return;
        }
        d.watches_public_data = on;
        self.signal(14, if on { b"1" } else { b"0" });
        self.changed(d);
    }

    fn remote_loaded(&self) {
        let mut d = lock(&self.state);
        d.loaded = true;
        self.changed(d);
    }

    fn remote_stats(&self, stats: &SandboxStats) {
        let mut d = lock(&self.state);
        d.stats = *stats;
        if d.last_error.is_some() && stats.tasks > d.tasks_at_error + 1 {
            d.last_error = None;
        }
        self.changed(d);
    }

    fn remote_died(&self, reason: &[u8]) {
        let mut d = lock(&self.state);
        // A widget that could not be built fails its `create`, as the C++ host's constructor threw.
        if self.creating.load(Ordering::SeqCst)
            && let Some(failure) = reason.strip_prefix(NOT_BUILT)
        {
            d.build_failure = Some(failure.to_vec());
            return;
        }
        if d.dead.is_some() {
            return;
        }
        d.dead = Some(reason.to_vec());
        self.changed(d);
    }

    fn remote_disconnected(&self) {}

    fn remote_validated_ops(&self, json: &[u8]) {
        for leak in scan::scan_ops(json) {
            self.signal(10, &[&b"ops "[..], &leak].concat());
        }
    }

    fn remote_rendered(&self) {
        let mut d = lock(&self.state);
        if d.rendered {
            return;
        }
        d.rendered = true;
        self.changed(d);
    }

    /// Kept for the next status, as the C++ host kept it: no signal of its own.
    fn remote_nodes(&self, nodes: i64) {
        lock(&self.state).nodes = nodes.clamp(0, i64::from(i32::MAX)) as i32;
    }

    fn remote_height(&self, height: f64) {
        let mut d = lock(&self.state);
        d.height = height;
        self.changed(d);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_theme_takes_strings_and_numbers_where_the_cpp_did() {
        let theme = parse_theme(
            br##"{"colorScheme":"dark","params":{"bg_color":"#112233","bad":5},"button":{"bg":"#fff","pressedOpacity":0.5,"radius":3},"text":{"fontSize":15,"padding":"4px"}}"##,
        );
        assert_eq!(theme.color_scheme, b"dark");
        assert_eq!(theme.params.len(), 1);
        assert_eq!(theme.button.bg.as_deref(), Some(&b"#fff"[..]));
        assert_eq!(theme.button.pressed_opacity, Some(0.5));
        assert_eq!(theme.button.radius, None);
        assert_eq!(theme.text.font_size, Some(15.0));
        assert_eq!(theme.text.padding.as_deref(), Some(&b"4px"[..]));
        assert_eq!(parse_theme(b"{\"colorScheme\":\"DARK\"}").color_scheme, b"light");
    }

    #[test]
    fn the_context_reads_the_profile_page_and_the_viewer() {
        let value =
            Json::parse(br#"{"canQuery":true,"chatType":"group","surface":"profile","viewer":{"id":42,"firstName":"A","isPremium":true}}"#)
                .unwrap();
        let c = parse_context(&value);
        assert!(c.can_query && !c.is_copy);
        assert_eq!(c.surface, WidgetSurface::Profile);
        assert_eq!(c.chat_type, b"group");
        let viewer = c.viewer.unwrap();
        assert_eq!((viewer.id, viewer.first_name.as_deref(), viewer.is_premium), (42, Some(&b"A"[..]), true));
    }

    #[test]
    fn the_limits_override_the_multiplied_quotas() {
        let c = Create {
            key: Vec::new(),
            html: Vec::new(),
            theme: Vec::new(),
            width: 320.0,
            dpr: 2.0,
            cpu_multiplier: 3,
            locale: b"de-DE".to_vec(),
            storage: br#"{"local":{"a":"1"}}"#.to_vec(),
            sdk: Vec::new(),
            stopped_label: Vec::new(),
            visible: false,
        };
        set_limits(br#"{"policy":"compat","cpuQuotaMs":10000,"memoryLimitBytes":67108864}"#.to_vec());
        let (config, viewport) = config(&c, Some(&Json::parse(br#"{"viewportHeight":812.5,"safeArea":{"top":44}}"#).unwrap()));
        set_limits(Vec::new());
        assert_eq!(config.cpu_limit_ms, 1500.0);
        assert_eq!(config.cpu_quota_ms, 10000.0);
        assert_eq!(config.main_thread_quota_ms, 300.0);
        assert_eq!(config.memory_limit_bytes, 64 << 20);
        assert_eq!(config.policy, b"compat");
        assert_eq!(config.storage.local.get(&b"a"[..]).map(Vec::as_slice), Some(&b"1"[..]));
        assert_eq!((config.inner_width, config.device_pixel_ratio, config.visible), (320.0, 2.0, false));
        assert_eq!(config.safe_area.top, 44.0);
        assert_eq!(viewport, 812.5);
    }
}
