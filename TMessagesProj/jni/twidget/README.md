# Widgets in the Android client

A widget's engine end (its JavaScript, the trusted validator, the renderer) is built from three public Telegram
repositories, git submodules in `jni/twidget/` (since 2026-11-07; plain-file copies before), next to the Android
bridge (`twidget-bridge.cpp/.h`, `twidget.cmake`) and the Rust crate that joins them (`rust/`). Telegram changes to
them go into the repositories themselves, on the branches below; nothing is patched here.

| Submodule (`jni/twidget/…`) | Repository | Version |
|---|---|---|
| `widget-sandbox/` | github.com/TelegramMessenger/widget-sandbox | `e4601ae`, branch `android/rust`: the Android line (`8cc0758`: `v0.6.5`, the bot's profile page `fcb001d`, the shim's and validator's `bd1a606`, `efa0076`, `8cc0758`) with `packages/rust`, the desktop core's Rust port from John Preston's `tdesktop-fixes` `e0b6a03` (`0ea30aa`), and the Android commits on it: `5a1182f` the C++ `BasicIntl` as the crate `twidget_intl`; `02b4e6d` Nova's bundle room (`4e9a284`) and the height an in-process host reports; `29c8fd7` `prepare` (`ae8e800`); `297e9a0` John Preston's `e0b6a03` (escaped CSS names decoded before the sanitizer reads them) with the Android validator bundle; `e4601ae` the profile page in the Rust core. Its C++ (`packages/desktop`) and its QuickJS submodule are not compiled. |
| `nova-safe/` | github.com/TelegramMessenger/nova-safe | `a0d05eaa`, branch `tdesktop-perf` (the metering allocator as its own crate, `nova_meter`, which widget-sandbox's Rust core counts each engine on): the Nova engine, the only one since 2026-11-24; see "The engine: Nova". Its own submodule `tests/test262` is not needed here. |
| `twidget/` | github.com/TelegramMessenger/twidget | `6c0228c`, branch `android/rust`: John Preston's `fix-tdesktop` `949af67` (the whole renderer ported to safe Rust in `rust/`) with the profile page's `surface`, device edges and viewport (`d615463`, the C++ `d6eabf2`, and its Rust port `6c0228c`). Its C++ (`core/src`, `litehtml`) is not compiled but for the client's share below. |

What the Android build compiles (`jni/CMakeLists.txt` and `jni/twidget/twidget.cmake`, into `libtwidget.so` alone, not the client library, but
for the client's share below): the JNI bridge (`twidget-bridge.cpp`, `twidget-onload.cpp`), the seccomp filter (`twidget-seccomp.cpp`) and
ONE Rust static library, `prebuild/lib/<abi>/libtwidget_rust.a`: widget-sandbox's core, twidget's renderer and Nova
(see "The engine end in Rust"). The JS bundles in `assets/WidgetSandbox/WidgetJS` are widget-sandbox's
`packages/android/widget-sandbox/src/main/assets/WidgetJS` of the same commit (the `.js` only), byte for byte;
`manifest.txt` is their SHA-256.

The Java side is in `org.telegram.utils.twidget` (the bridge's `WidgetSandboxNative` and `WidgetSandboxBackend`,
the session and the message, painting, the chat's widget messages in `WidgetMedia`, the debug runners), except what
draws a widget into a View, which stays in `org.telegram.ui.Components`: `RichWidgetBlock` (the chat bubble),
`WidgetInlinePreview` (an inline result) and `WidgetSandboxPlayer` (frames and touches between the two).

## Processes (since 2026-11-07)

A widget's code (its JavaScript in Nova; the validator; twidget's renderer) runs in an isolated process,
`WidgetEngineService` (`android:isolatedProcess`, `:widgets`): no permissions, no network (no `inet` group), no access
to the app's files, SELinux `isolated_app`; on every Android widgets run on (6+). A process is bound with
`BIND_IMPORTANT`, so it runs in the client's scheduling group (top-app with the chat on screen; in `foreground` a weak
phone kept it on slow cores). It loads only `libtwidget.so` and the bundles from the APK's assets
(`WidgetSandboxNative#registerResources`); `ApplicationLoader` starts nothing of the client there.

- A process per widget (since 2026-11-13, Android 10+, `WidgetRemoteEngine`): each session gets a process of its own
  (`Context#bindIsolatedService`, an instance name each) while there are fewer than `widgets_processes` of them (the
  app config, 6 by default, 8 at most; 1 is one process for every widget, as before). Code that breaks out of one
  widget's engine then finds no other widget's state, callbacks or wallet, and a widget that crashes or hangs its
  process takes no other down. One process more is kept started and warm (the spare) while the app is in the
  foreground, so a session does not wait for a process; the next spare starts 250 ms after one is taken. When widget
  messages come in (`WidgetMedia`'s new entry, `WidgetRemoteEngine#expect`) up to three more spares start ahead of
  their sessions, and go after 4 s unused. A process a bot's widget left is kept 5 s for that bot's next widget (a
  chat scrolled through one bot's widgets reuses it) and never gets another bot's. Before Android 10, on low-RAM
  devices and with `widgets_processes` 1 every widget runs in one process: it keeps the app's accounts, messages and
  keys from widget code, not one widget from another (a widget that broke out of its engine can there act as any
  other: its requests, its wallet window, its storage, its bubble).
- No process runs two owners' widgets (since 2026-11-17; an owner is a bot on one account,
  `WidgetSandboxSession#processKey`: one bot's process no longer spans the user's accounts). Before, at the cap a
  widget joined "its bot's process, else the least loaded", so a bot that posted seven small widgets had the next
  bot's widget in a process of its own. Now at the cap (`WidgetRemoteEngine#acquire`): a widget joins its own bot's
  process; a bot that has none takes a process whose widgets are all off screen (kept running or being measured;
  they are unloaded as ones scrolled far away are and start when shown), else one from a bot that holds several
  (its widgets there start again at once in its other process); neither counts as a death
  (`WidgetSandboxSession.Listener#onEngineEvicted`). When each process shows a different bot's widget the new one
  waits for a process, 10 s at most, and then fails rather than share. `WidgetConformanceActivity --ez pool true`
  (`WidgetPoolCheck`) walks through these cases with three processes and reads every session's process back.
- The app zygote (`WidgetEngineService.Forked`, `android:useAppZygote`, `WidgetEnginePreload`): the processes are
  forked from a zygote of the app's own that has `libtwidget.so` and the bundles loaded, so a process starts with
  them (no 36 ms of reading bundles, 20 ms from fork to `onCreate` instead of 37) and the processes share those
  pages. No widget code runs in the zygote. Where it does not come up the client binds the plain service.
- What a process kept ready does ahead of its widget (`IWidgetEngine#warmup`): the bundles (from the app zygote: none
  to read), the process's first fonts, and the widget-independent half of the validator, its thread and its context
  with the bundle evaluated (`TrustedValidator::prepare`, widget-sandbox `ae8e800`, on the engine the client's sessions ask for): 32 ms there,
  and 40–65 ms that `create` no longer waits for. Since 2026-12-04 in the Rust core (`TrustedValidator::prepare`,
  widget-sandbox `android/rust`), on the same resources object the session's runtime gets. The engine's own context is not made ahead: the sandbox bundle
  reads the clock while it is evaluated (the origin of the widget's `performance.now()`), so one evaluated early
  would start the widget's clock early (22–26 ms left there, for a change in the bundle).
- Numbers, Redmi Note 11, 2026-11-13 (`WidgetConformanceActivity --ez boot true`, the stress kit's dom-static/100, ms
  from the session's start to the engine's session, the first frame and the frame of the loaded widget; medians).
  Before, one warm process: 68 / 82 / 128; after, a process per widget from the spare: 29 / 44 / 104 (dom-static/1000:
  308 → 285 to the loaded frame). Four widgets at once: before 178–195 to the loaded frame; after 113–119 when they
  were announced 300 ms ahead (`expect`), and unannounced 132 for the first and ~255 for the rest, which wait ~110 ms
  for a process. No process at all: 305 before, 253 after. One process for every widget (`--ei processes 1`): 77 /
  85 / 137. Memory with four sessions: one process 74 MB PSS; four processes 18–29 MB each, a spare 10.7 MB, the
  zygote 5 MB: about 5–7 MB a process over the sessions' own.
- Priority: a session's threads are made in the engine's `create` call and take its thread's priority, which
  binder carries over from the caller. The client starts sessions from a background thread, so the widget's
  JavaScript, layout and frames all ran at nice 10, and so did the client's recording of their frames (the
  recorder's call carries its priority back). `create` in `twidget-bridge.cpp` now makes them at nice 0.

- Start: the app binds a process 3 s after `postInitApplication` (`WidgetRemoteEngine#prewarm`; `IWidgetEngine#warmup`
  loads the bundles and makes the process's first fonts, which on MIUI costs a refused call to Settings and a logged
  stack trace once a process), so a widget's first frame does not wait for the process. It is kept while the app is
  in the foreground: 30 s after the app left the screen the processes without sessions are let go, and the return
  starts one again. An idle engine takes no CPU. Low-RAM devices and the kill switch keep the lazy start (first
  widget, 30 s idle unbind).
- Death: the client gives the binding up (`WidgetRemoteEngine#lost`) and binds afresh, never waiting for the system to
  bring the service back: on One UI and MIUI 14 it never did for an isolated process, so after the engine was killed
  in the background no widget started ("Widget engine did not start") until the app restarted (a Galaxy A24 on 7297,
  reproduced with `am crash`). The log gets the system's reason for the exit (`ApplicationExitInfo`, Android 11).
  Before Android 10 every binding is to the one service, and a bind made while the system still takes the process
  of the last one down is left without a process and without a word, so a start waits a second after a live process
  was let go (`settledAt`).
- A process that stops answering is given up like a dead one: `create` not answered in 15 s, or a tick of a shown
  widget not answered in 15 s (`WidgetSandboxSession`'s tick watch; not in the debug runs that lift the quotas).
  Unbound, the system kills an isolated process at once. The engine ends itself when its native heap passes 400 MB
  (`WidgetEngineService.Memory`, looked at twice a second while sessions run): bound as important, the system would
  kill other apps first (a repeating gradient once took 3.9 GB and the launcher).
- seccomp (`twidget-seccomp.cpp`, `WidgetEngineService#filter`, at the first bind, before any session). A list of
  the allowed calls: every call not on it gets ENOSYS, not a kill, so that a call some vendor's library makes on a
  device the list was not tried on fails the way a call an older kernel lacks does (bionic, Rust's std and most
  libraries fall back). The list (since 2026-11-24) is what the engine processes call once the filter is on, found by
  tracing every call they made (conformance, the attack corpus, the stress kit, the hostile client, the pool and boot
  runners, on both engines, on Android 6, 9, 13 and 16), and checked by running the same enforcing: a call refused in
  a way ART does not survive is on it. From Android 10, on arm64, 30 calls with any arguments and 10 with some: memory
  (`munmap`, `mremap` for ART's compacting GC, `membarrier`), the process's own descriptors (`read`, `write`, `close`,
  `lseek`, `fstat`, `pread64`), waiting and time, the process's own identity and priority (ART aborts without
  `getpriority`), signals; no call that takes a path (the file broker below). Some kinds only where needed:
  before Android 10 (`getdents64`, `pselect6`, `recvmsg`, ashmem's ioctls, `newfstatat`/`statx` and `openat` to read),
  in private builds (`writev`: the log is
  a way out that is not the client's), in a process that starts threads (`set_robust_list`, `set_tid_address`).
  Before the filter: the bundles read, the time zone loaded, the log connected (no `socket`/`connect` after).
- Threads. Every engine process may start threads under the filter (since 2026-12-03): `clone` with bionic's thread
  flags exactly, nothing else. The Rust sessions start theirs as they need them. The client puts no more than
  `SESSIONS_PER_PROCESS` (4) sessions in a process of one widget's (`EngineProcess#full`). The process ends itself
  when unbound (`exitNow`).
- The file broker (since 2026-11-24, Android 10+). The process opens no file and looks at none by its path itself:
  `openat`, `newfstatat` (`fstatat64`) and `statx` trap (SIGSYS, a data value of their own), and the handler has the
  broker thread (`widget-files`, started before the filter) ask the client's `WidgetFileGate` over binder through
  libbinder_ndk (no Java there: the thread waiting in the handler may hold what ART needs). The gate, in the client,
  resolves the path (links, `..`) and lets through a regular file under the font directories (fonts.xml's on AOSP and
  whatever `SystemFonts` names, `/data/fonts/files` for updated fonts) and the time zone data's files: the file opened
  read-only, its descriptor in the reply (libbinder's `fcntl(F_DUPFD_CLOEXEC)` is the one fcntl allowed), or its stat
  (newfstatat's struct or statx's, made in the client: HWUI ends the process when statx of an updated font fails).
  Any other path gets EACCES: `/proc`, `/sys`, `/dev`, the app's files, a relative path. Code that escapes can call
  the gate too and gets the same fonts. Before the gate comes (`IWidgetEngine#files`, the client's first call after
  the bind) a call waits for it up to 3 s. A stat of a descriptor (an empty path with `AT_EMPTY_PATH`) is answered in
  the process from `fstat`. Seen refused on the devices, with nothing failing: `/sys/devices/system/cpu(/possible)`
  (bionic's CPU count), stats of `/system`, `/system_ext`, `/apex/com.android.art`, `/proc/cpuinfo`.
- Rules on arguments. `openat` never to write (`O_WRONLY`, `O_RDWR`, `O_CREAT`, `O_TRUNC`, `O_APPEND`, `O_TMPFILE`:
  EPERM; `/proc/self/mem` would write past the next rule); before Android 10 it opens to read by itself, with
  `O_RDWR` let through (ART names its mappings through `/dev/ashmem` and fails its new threads without it), and
  which files open is SELinux's isolated_app (no file of the app's, no shared storage). `mmap`/`mprotect` with PROT_EXEC: EPERM from Android 10
  (before, ART's JIT flips its code cache with `mprotect`). `tgkill` to this process only; `kill` is off the list
  (the memory watcher ends the process by `exit_group`). `prctl`: a thread's or a mapping's name only. `futex`: on the
  process's own futexes wait, wake, their bitset forms and requeue, and a wait on a shared one (bionic's wait for a
  system property); before Android 10 also a shared wake and requeue (ART's); no priority-inheritance operation,
  `FUTEX_WAKE_OP` or shared wake from 10 (ENOSYS). `madvise`: `MADV_DONTNEED` and `MADV_FREE` only (EINVAL). Both
  lists are what audit runs on Android 6, 9, 13 and 16 saw. `clone3`
  ENOSYS (bionic falls back). `userfaultfd` with user-mode faults only. Calls nothing in an app makes and exploits do
  end the process: ptrace, perf events, eBPF, io_uring, keyrings, module and mount calls, `process_vm_*` on another
  process, another architecture's numbers. Exec and process creation get EPERM. Calls the engine has no use for but a
  system library might make (`splice`, System V IPC, message queues, kernel AIO, serving a socket, ...) get EPERM.
- `ioctl` goes by a list of commands: binder's `BINDER_WRITE_READ` (both protocol sizes) and `BINDER_THREAD_EXIT`,
  before Android 10 ashmem's `SET_NAME`/`SET_SIZE` and `RNDGETENTCNT`, and userfaultfd's by their type (0xAA, ART
  takes new ones as kernels get them). Every other command is answered ENOTTY by the filter, and no driver sees it:
  on the Redmi Note 11 the engine's process does open Qualcomm's FastRPC node (`/dev/adsprpc-smd`). Not narrowed:
  32-bit x86's `socketcall` (bionic's only way to sockets there).
- Checked enforcing (2026-11-24): Redmi Note 11 (Android 13) and the Pixel 10 Pro Fold emulator (Android 16)
  conformance 68/68, 134 attacks with none failed, the hostile client 27/0 and the pool 6/0 on both engines, the
  Fold's stress kit (127 widgets); the Android 9 emulator 66-67/68 (`06-text-fonts-a` as before the filter, one timing
  limit), 120 attacks, hostile 27/0; Android 6 66/68 (as before), 120 attacks, hostile 27/0. The same with the file
  broker, on the Redmi (updated emoji font from `/data/fonts` included) and the Fold. Landlock is there on the Fold's
  kernel (6.12, ABI 6) and not on the 4.x ones; it restricts only the thread that asks, and ART's threads exist before
  the filter, so it is not used: the broker narrows the paths on every kernel. 32-bit ARM checked on the Redmi Note 11 with the v7a build (2026-12-04: conformance 68/68, 134 attacks, no SIGSYS;
  the broker stats a descriptor with `fstat64` there). Not tried: x86 processes; their entries are there by their
  headers and bionic's sources.
- Enforcing since 2026-11-11 (`SECCOMP_ENFORCE`), with no escape hatch that code in the process could take over; from
  Android 10 the SIGSYS handler is there for the file broker only (any other SIGSYS goes to the handler before it, as
  without it; code that takes the handler over gets no more than the gate gives). Before Linux 4.14 there is no `SECCOMP_RET_KILL_PROCESS` (the kernel would kill the one thread and
  leave the engine stuck): there the calls trap, and SIGSYS's default ends the process. Audit (the switch flipped
  back, for a look at what a device's engine calls) traps every refused call, logs it as `TwidgetSeccomp` (an ioctl
  with its command) and redoes it through an escape hatch the filter lets through: a logging layer, not a boundary.
  Calls the system's own app filter refuses as well come back ENOSYS in audit (stacked filters report our trap data).
  Audit is the tool for a device the list has not been tried on: `WidgetEngineService.SECCOMP_AUDIT_PRIVATE = true`
  puts private builds in audit (release builds always enforce); run widgets and the debug runner, then
  `adb logcat -d | grep -a "TwidgetSeccomp.*audit:"`. One line per syscall number (`audit: name (nr), what enforce
  would do, xN`; "not on the list: ENOSYS" is a miss of the list) and per ioctl command. Empty but for the
  self-test's own calls means the list holds there. A call made from a thread with SIGSYS blocked (inside a signal
  handler) ends the process in audit, so a crash with "seccomp" in its tombstone in an audit build is such a miss
  too; enforcing, the same call just gets ENOSYS.
  Private builds run a self-test after the filter (`self-test:` lines): calls off the list (`capset`,
  `personality`, `uname`, `pipe2`, a socket: "refused (ENOSYS), process alive"), calls on the list made directly
  ("18 calls on the list work", or the ones that failed), the rules on arguments (a file opened to write and
  `/proc/self/mem` opened to read and write EPERM, executable memory EPERM from Android 10, `tgkill` to another
  process, a `prctl` option off the list), the app's
  places (its data directory, its shared-storage directory, `/sdcard`: none opens), an ioctl off the list, and which
  of a few vendor nodes open.
- Needs `SECCOMP_FILTER_FLAG_TSYNC` (ART's threads exist before the filter). A kernel without seccomp or
  TSYNC (ENOSYS, EINVAL: some Android 6/7 devices, the ones with the oldest kernels and no system filter either) gets
  no widgets (since 2026-11-17; before, the engine ran there unfiltered): the process stays up, refuses every session
  (`WidgetEngineService#NO_FILTER`), and the client stops starting engines until the app restarts
  (`WidgetRemoteEngine#unsupported`; `--ez noFilter true` plays that kernel on any device). Any other failure ends
  the engine process (2026-11-15, after an external report: the "installed" flag was set before the filter was on,
  so a second call reported success).

- The client (`WidgetRemoteEngine`) creates sessions over `IWidgetEngine` (AIDL, oneway after `create`) and gets each
  session's calls back over `IWidgetEngineCallback`, synchronously, so frames keep their order and the engine waits for
  the painter as it did in-process. The frame clock's flags are the exception (`state`, one way, since 2026-11-13):
  "the widget wants a frame", "the document changed", "the tick is handled" and "the next tick is due in N ms" were
  four synchronous signals a frame from the engine's host thread, the thread that also answers the widget's layout
  queries, each a round trip to the client. Now the bits of one piece of work (a tick, a batch of ops, a touch) go
  together in one call the engine does not wait for, and "changed" goes once per paint, not once per batch or move
  (`rust/src/render.rs`). Redmi Note 11, stress layout-queries: 16 queries a frame 20.5 →
  24.6 fps (1.81 → 1.43 ms a query), 64 a frame 8.5 → 9.7 fps. The engine's backend (`WidgetEngineBackend`) answers layout itself (text widths,
  decoded images, Intl) and sends the client what it paints with: fonts by their parameters, images as premultiplied
  ARGB_8888 bytes (never a parcelled `Bitmap`, whose ashmem size the sender declares), canvas batches, display lists (in 256 KB parts above that; only those large calls share a lock,
  so the host thread's signals never wait for the recorder's frame, which serialised every tick behind the client's
  draw). Font metrics come back from the
  client's `defineFont`, so layout and painting use one font. MIUI's `Typeface.create` reads a font setting from
  `Settings`, which an isolated process is refused: there the engine makes no fonts and asks the client for each
  width (`textWidth`, cached per font). Painting (RenderNodes,
  canvases, filters, layers) stays in the client, as do requests, actions, storage and the gesture arbiter.
- What comes back is untrusted: `WidgetGate` keeps the user- and bot-facing part of the engine's policy in the client,
  never stricter than it (links and `copyText` one per delivered press, requests with `can_query` one in flight, as a
  press's or under `background_query`, wallet calls by a press or the grant, haptics at 10 a second, the engine's sizes
  and link rules); `WidgetSandboxBackend` caps fonts, layers, display ops, canvas batches and frames per second.
  A compromised engine can call from many threads at once and send anything (2026-11-11, from an external report):
  every callback runs in `WidgetRemoteEngine.Client#guard`, which turns any Throwable, Errors too, into
  IllegalStateException (an Error out of onTransact ends the process); a canvas batch's counts are checked against
  what is left of it (`WidgetCanvas#need`); `canvasRead` holds the canvas's monitor and another canvas is drawn from
  its snapshot, so no call recycles a bitmap another reads; the frame state (layers, contents, the selectable text)
  is under `recordLock`; JSON from the engine (frames, text runs, signals) nests 32 deep at most before org.json sees
  it, and has none of `'`, `/` or `#` outside a "…" string (2026-11-17: org.json reads '…' strings and comments too,
  so `#"` and a line break hid any nesting from the count; a storage commit was then parsed on the UI thread, where
  a StackOverflowError ends the app; it is parsed on the engine's call now). The painter does not trust the engine's paint limit (16 heavy boxes, 2 with backdrop-filter): a frame draws at
  most 16 nested filters, 64 in all and 8 backdrops (`WidgetSandboxPainter`; filters nested 2,000 deep overflowed the
  RenderThread's stack in hwui's prepareTree recursion, 10,000 backdrops after 10,000 fills recorded gigabytes of
  native memory), and a frame's layer lists wait in at most 16 MB. Private builds check all of it on a live session:
  `WidgetConformanceActivity --ez hostileClient true` (`WidgetHostileClientCheck`, 27 sections, which draws its crafted frames
  through the RenderThread). Since 2026-11-17 a frame's cost is the client's to bound as well (`WidgetSandboxPainter`,
  `WidgetSandboxBackend#layers`, `WidgetFrameNode`, `WidgetCanvas`): 1 MB of text drawn a frame (20 times the strict
  document limit; one 8 MB string in 200,000 commands was shaped each time); filter and backdrop nodes cut to what
  of them shows, within `max(64 MB, two frames)` of textures a frame; 32 nested opacity groups and 64 frame areas of
  them; 256 layers, 1,024 keys a track and 2 x 4096² px of layer nodes in a composition; a software snapshot or a
  frame's own layer of at most 4096² px; the CPU filter (before Android 12) on at most 4 MP, larger boxes at a lower
  resolution, and no C++ exception leaves its JNI functions; a canvas batch's shadows within 2^30 scratch pixels
  and a 1,024 px radius; the canvas and image budgets taken under one lock. The engine's calls that take work run a few at a time, 4 of one session and 12 of all
  (`WidgetRemoteEngine.Client#guard`); more are refused at once, so an engine that calls from every thread it has
  cannot hold the client's binder threads, which the system needs to reach the app (the check's `flood`). A session
  sends at most 1,000 signals a second (2,000 at once) of 1 MB each; storage commits that wait for the UI thread
  keep the last one of an area, and the frame clock's answers one post (2026-11-17: each of them was a post to UI).
- A process that dies (a crash, the system) ends its sessions (`WidgetSandboxSession#onEngineDied`); a shown widget
  starts again through its block, twice a minute at most (`WidgetSandboxMessage#onEngineDied`). The client process
  lives on. A process is unbound 30 s after its last session.
- The client never loads `libtwidget.so` (since 2026-11-09): the JavaScript engine, the validator and the renderer are mapped only
  into the engine process. What the client runs of the same code, widget-sandbox's gesture policy (`twidget_gesture`)
  and twidget's CPU filter pass (`twidget_filters`), neither of which reads widget code, is the Rust crate
  `jni/twidget/client` (C ABI `twidget_client.h`, ids for arbiters) in the client's Rust bundle (`libtgrust.a`,
  `prebuild/build_rust_bundle.sh`); its JNI is `jni/twidget/twidget-client.cpp` (`twidget_client_sources` in
  `twidget.cmake`, Java `WidgetClientNative`). The pass takes its memory fallibly: out of it, the content is drawn
  unfiltered rather than the bundle's abort ending the app. Private builds can run the engine in-process for
  comparisons (`WidgetConformanceActivity --ez inProcess true`), which loads `libtwidget.so` into the client at that
  session's create; every other build always isolates. The activity asks its caller for `android.permission.DUMP`
  (since 2026-11-17): adb's shell has it, an installed app cannot, so no app on a tester's phone can switch the
  isolation off with an intent.

## The bot's profile page (since 2026-11-14)

widget-sandbox `bot-profile` (docs/integration.md, "The bot's profile page"; sdk-v1.md §2.19, §5.15): a bot may show its
widget full screen on its profile, `userFull.bot_profile_widget`.
- `BotProfileWidgetActivity` (a fragment of its own, SimpleActionBar on glass) is the bot's profile while the server
  sets a widget: `BotProfileWidgetPage` (the widget the width of the screen and at least its height in a `ScrollView`,
  the Start / Open App / Open Chat button over it) under the glass header (back, a glass pill with the name and the
  username, the menu). "View Info" opens ProfileActivity. Entry points: the chat header (`ChatAvatarContainer`),
  ChatActivity's profile openings, bots in the dialogs search, `tg://resolve?…&profile`; everything else still opens
  ProfileActivity (`BotProfileWidgetActivity.of` / `profileOf`).
- Opened from the bot's chat header it grows out of it (`onCustomTransitionAnimation`): the chat's title pill
  (`ActionBar#getCenterGlassRect`) narrows into the page's, the chat's avatar and status give way to the username, the
  name moves and scales between the two sizes, and the page opens out of the pill to the whole screen (an outline
  towards the display's corner radius); closing runs it back. It starts on the widget's first loaded frame (up to
  350 ms), its costly first frame (a hardware layer, the glass's first capture) is drawn standing still, the glass sees
  the page only where it is. The status bar icons follow the page's top (PixelCopy).
- `WidgetMedia` runs it as an `Entry` with `profile` set (url `tg-widget:profile/<account>/<bot>/<payload>/<flags>`: a
  change of the widget or its flags is a new host): `context.surface` profile, the server's flags as they are, no chat
  type; storage in `widget_state` as (bot, 0); requests through `bots.getProfileWidgetQueryAnswer`, the shared state
  polled with `bots.getProfileWidgetPublicData`; `updateBotProfileWidget` replaces the cached widget and re-posts
  `userInfoDidLoad`, `updateBotProfileWidgetData` goes to the page through `setData`.
- `WidgetSandboxMessage#setPageGeometry`: the device's edges (system bars and cutout), the chrome inside them (header
  56, button 72 dp) and the viewport, in the sdk JSON at create (`safeArea`, `contentSafeArea`, `viewportHeight`) and
  later through the bridge's `safeArea` call as `{content, device, viewportHeight}`.
- The Rust engine (widget-sandbox `e4601ae`, twidget `6c0228c`, `rust/src/session.rs`): the `surface` and `deviceSafeArea` messages, `--tg-safe-area-inset-*` and `--tg-viewport-height`, the
  page's ranges (no cap on a side, no corners), a reported height of at least the viewport and at most 4000 px.
- Debug: `WidgetConformanceActivity --es profile auto/46-profile-safe-area.html --es botUsername <bot>` (or `--el bot
  <id>`) shows a pushed test as that bot's profile widget on the real screen over the running app and logs its verdict
  (WidgetConformance); the manifest's taps are made on its targets. The headless run skips these tests.

## The engine end in Rust (since 2026-12-04)

Telegram Desktop's author ported everything the desktop widget helper runs to safe Rust (twidget `rust/PLAN.md`,
branches `js-sandbox-rust` and `fix-tdesktop` in twidget, `js-sandbox-rust` and `tdesktop-fixes` in widget-sandbox):
the litehtml fork and Gumbo, TwidgetCore's renderer, the sandbox glue, the helper; each stage compared output for
output with the C++, the helper Rust-only on Windows, Linux and macOS since 2026-11-22. The Android engine process
runs it whole: the renderer since 2026-12-03, the sandbox glue (engine, validator, served host) since 2026-12-04.

- `jni/twidget/rust` (crate `twidget_rust`): one widget session per id behind the C ABI `include/twidget_rust.h`.
  `src/session.rs` drives widget-sandbox's `SandboxHostedRuntime` in process (its `HostedRuntime` calls are the
  client's inputs) and is its sink: the widget's diagnostics kept as the C++ `WidgetHost` kept them, and the client's
  signals with the same payloads (4 the status JSON, 5 actions re-checked by `sdk_policy`, 8 storage, 12/19 requests
  and wallet calls numbered by the runtime, 13, 14, 10 the attack scan of every validated batch). `src/render.rs`
  is the C++ `AndroidRenderer` ported: twidget's renderer behind `twidget_host::Renderer` on the glue's host thread,
  the client's width, ticks, touches, mouse and repaint as the hosted platform's messages (which the runtime delivers
  on that thread in order), the frame clock's bits, the recorder thread, the gesture claim (signal 3), the conformance
  and stress reports. Intl: Android ICU through Java, else `twidget_intl::BasicIntl`. The library's allocator is
  `nova_meter::Metered`, on which the engine counts each widget's memory.
- `unsafe`: only this crate's C ABI (`src/backend.rs`, `src/ffi.rs`: the bridge's buffers and callbacks, the tables'
  `Send`/`Sync`, the exported symbols, the logcat call) and nova_meter's allocator (15, audited in nova-safe). Every
  other crate linked forbids it, widget-sandbox's and twidget's and Nova's engine crates. Nova's C interface
  (`nova_embed_ffi`, ~126 `unsafe`) is no longer linked: the sandbox crates call `nova_embed`.
- `twidget-bridge.cpp` is JNI only: Java's bytes in (`tws_*`), the session's calls back into `WidgetSandboxBackend`
  (a table with the backend as its context, freed when the session releases it after its last call), and the OS's
  thread CPU time, time zone and CSPRNG. Sessions start their threads as they need them (the seccomp filter allows
  thread starts in every engine process): `reserveThreads` is gone.
- widget-sandbox's Android-only commits in the Rust core (see the table): the profile page (`fcb001d`), Nova's 3 MB
  bundle room (`4e9a284`), the height report; the shim's and validator's (`bd1a606`, `efa0076`, `8cc0758`) are in the bundles, which
  the Rust engine evaluates as the C++ did; the threads started ahead (`61f0e3e`) and the QuickJS switch (`6623c34`)
  are not needed; `prepare` (`ae8e800`) is ported too. Checks: `cargo test` in `jni/twidget/rust`
  (`tests/session.rs` runs a whole session through the C ABI on the app's bundles), widget-sandbox's
  `engine/tests/profile.rs`, `host/tests/profile.rs` and its oracles against this line's C++ (all alike but two
  upstream changes this line's C++ predates: bundles read from a directory with CRLF line ends, and the
  `NOT_ALLOWED` failure of a client-mode engine; neither reaches Android).
- The two binary forms Java reads (WidgetDisplayList's words and WidgetCanvas#run's) are `src/encode.rs`, ports of
  the bridge's C++ encoders; `tests/encode_oracle.rs` compares them byte for byte with those encoders as they were
  (`oracle/encode_oracle.cpp`, built by `oracle/build.sh`) on 20,000 generated lists and batches. The composition's
  JSON is twidget's `twidget_encode::composition_json`, compared there with `encode.cpp`.
- `jni/prebuild/build_twidget_rust.sh` builds `prebuild/lib/<abi>/libtwidget_rust.a` for the four ABIs (32-bit with
  integer overflow checks, the toolchain from `jni/twidget/rust/rust-toolchain.toml`, 1.99.1) and copies
  `twidget_rust.h` to `prebuild/include/twidget_rust/`, whose `COMMITS` names the sources of each ABI's library.
  The sandbox crates find Nova at `jni/twidget/nova-safe`, the submodule's own folder (widget-sandbox's manifests
  look for it beside `widget-sandbox` under that name).
- twidget's Android-only commits: the profile page's `surface`/`deviceSafeArea` (`d6eabf2`) is ported to Rust too;
  the image caps (`21f54c1`) and the scripted layer's clip (`3b6c9b1`) are in John Preston's branch already.
- Against Telegram Desktop: the renderer is `fix-tdesktop` plus the profile page; the sandbox's Rust core is
  `tdesktop-fixes` plus the commits in the table. The JS bundles are the Android line's (`v0.6.5` with the profile
  page and the shim's and validator's commits, plus `e0b6a03`), not `tdesktop-fixes`'s. Desktop runs the same core in
  a helper process over its hosting stream; here `SandboxHostedRuntime` runs inside the isolated engine process,
  called directly.

## The engine: Nova

The widget's code and the validator's run on Nova, the only JavaScript engine of every ABI since 2026-11-24: nova-safe
(github.com/TelegramMessenger/nova-safe), a JavaScript engine in Rust with `unsafe` forbidden in every engine crate,
so a script has no memory corruption in the engine to turn into code execution. QuickJS is in no build.

- The source is the submodule `jni/twidget/nova-safe`, on nova-safe's branch `tdesktop-perf` (`a0d05eaa`): the
  interpreter's optimisations (its `safe/PERF.md` has Nova at 1.23 times QuickJS's time over its benchmark, on a
  Mac) on top of the 32-bit port, the memory limit counted by the library's allocator and the embedding changes
  this client needed. It is linked through `libtwidget_rust.a`, by `nova_embed`, its safe embedding API, which
  widget-sandbox's Rust core calls.
- No bytecode: Nova compiles each bundle once a process (`.qbc` files were QuickJS's).
- A panic in Nova or the renderer ends that widget's script or renderer, not the process (`panic = "unwind"`): the
  engine's `catch_unwind` marks it dead and the other widgets of the process run on.

## Updating

1. Check out the new commit in the submodule and stage it: `git -C TMessagesProj/jni/twidget/widget-sandbox checkout
   <commit>` (twidget, nova-safe the same). widget-sandbox's own QuickJS submodule is not needed.
2. A change Telegram needs goes into the repository first (a branch of the Android line or `main`, as its owners
   take it), then step 1.
3. A change to twidget's `rust/`, widget-sandbox's `packages/rust`, Nova or `jni/twidget/rust` takes
   `jni/prebuild/build_twidget_rust.sh` (all four ABIs; `COMMITS` records what each was built from). Each set of
   archives adds ~29 MB to the repository's history, so they are committed once a piece of work is done, not with
   every change.
4. New bundles: copy widget-sandbox's Android `.js` bundles, regenerate `assets/WidgetSandbox/manifest.txt`
   (`<sha256> <name>` with one space, which `WidgetSandboxResources` splits on: `shasum` writes two), update the table
   above and the versions in `WidgetStressRunner`.
5. A new or renamed JNI callback goes into both backends, `WidgetSandboxBackend` and `WidgetEngineBackend`, and
   `IWidgetEngineCallback`.

## The client's side of the engine

What the engine's platform half does (the renderer's `Backend` in `rust/src/backend.rs`, the bridge's table,
`WidgetSandboxBackend`):
- `canvas_run` hands a batch to `WidgetCanvas` as int words (`rust/src/encode.rs`), not as JSON: on the Redmi Note 8T
  JSON took most of `receive` on a canvas-drawn widget.
- Display lists (the frame's and layer contents) go to Java in a binary form (`rust/src/encode.rs`, read
  by `WidgetDisplayList` as untrusted input: bounds-checked, counts checked before allocating), not as
  JSON (since 2026-11-08). On the Redmi Note 11 `dom-tick/1000` went from 22 to 10.5 ms per frame and
  `svg-path/4000` from 14 to 6 (parse 6 ms → 0.1, serialise 1–2 ms → 0.1). The stress kit's `parse` now covers the
  header only; decoding happens while painting, in `canvas`. Points keep full float precision (JSON rounded to
  hundredths). The composition stays JSON (small), as does the selectable text; `WidgetSandboxSession#dump`
  converts the list back to to_json's keys (`WidgetDisplayList#toJson`).
- `create_font` takes the OpenType features (`tnum=1,zero=1`, from `font-variant-numeric` and
  `font-feature-settings`); `WidgetSandboxBackend#featureSettings` turns them into
  `Paint#setFontFeatureSettings` syntax (`"tnum" 1, "zero" 1`).
- `FontMetrics::em_ascent` / `em_descent` (the OS/2 em box for canvas `textBaseline`) stay 0: Android does
  not expose the OS/2 table, and the core then normalises ascent and descent itself.
- A damaged PNG: twidget's `png` crate keeps the intact rows by the same rule as `WidgetPng`, which keeps doing it
  on the Java side, where BitmapFactory refuses such a PNG outright.
- `bg_color` of an outgoing bubble with a gradient: the gradient spans the chat's height and moves under the
  bubble as it scrolls, so `WidgetSandboxTheme` passes the average of its colours (sdk-v1 §5.1).
- The theme's text tokens (`WidgetTheme.text`, v0.1.1) for the UA layer: `WidgetSandboxTheme` passes the chat's
  text size, the message paint's line height and the text's inset in the bubble; `rust/src/session.rs` reads them.
- Who gets a press (sdk-v1 §5.5, v0.1.2; v0.1.3: vertical drags are always the chat's, `y` is always false): the
  host's `onGesture` claim (`x`, `hold` from `touch-action`)
  goes to the player (signal 3), which feeds it with the press to widget-sandbox's own C++ `GestureArbiter`
  through the bridge (`WidgetGestureArbiter`, no Java copy of the policy). A verdict for the bubble ends the
  press for the widget (`touch` action 3, `pointercancel`) and frees the chat's recognizers: the list scroll,
  swipe-to-reply (`ChatActivity`'s list keeps tracking a swipe while the widget may still give it), the
  message menu: a hold over the widget opens it at the policy's 500 ms from the arbiter's verdict
  (`ChatMessageCell#onWidgetHold`, with the widget's `pointercancel`); the cell's own long press, on the system's
  timeout, skips presses over the widget (`ChatMessageCell#onLongPress`). A double tap over the widget is the
  widget's (`ChatActivity#hasDoubleTap` is false for it); the renderer sends the widget its `dblclick` and
  `contextmenu` itself. The conformance runner's touches go through the same arbiter as a bubble.
  The chat list hands a cell a copy of each DOWN first (`RecyclerListView`: no down time, no tool type); the
  player sends the widget the DOWN of the real event that follows.
- A mouse (Chromebook, DeX, a tablet's mouse): its presses go to the arbiter and the renderer as a mouse's
  (`MotionEvent#getToolType`, the secondary button, the modifier keys): its drags and holds are the widget's, the
  list never pans or swipes under it, a right click opens the menu or the widget's `contextmenu`. Hover events
  (`ChatMessageCell#onHoverEvent` → `RichWidgetBlock#onHoverEvent`) give the widget `:hover` and the over/out
  events, and the renderer's CSS cursor (signal 11) becomes the cell's `PointerIcon` (API 24). No keyboard and no
  wheel: both are out of profile 1 (D4, D3a).
- The finger rule (v0.3.0, `docs/decisions.md` "User activation"): twidget's renderer marks a finger's or a pen's
  `pointerdown` and compatibility `mousedown` untrusted itself: the gesture counts from the release, and a press that
  becomes the chat's scroll calls nothing. A mouse keeps its press.
- Strict limits (v0.3.0): the hosted runtime stops the widget at the validator's counted caps and runs the
  main-thread window itself; `rust/src/session.rs` scales `mainThreadQuotaMs` with the CPU multiplier as it does
  `cpuQuotaMs`.
- Heavy boxes (v0.6.0): twidget's renderer counts them before each frame and answers the host's `policy` itself; its
  `limit` message reaches the runtime with the renderer's other output (`rust/src/render.rs`), which stops the widget.
  The validator's time and the bundles' version stamps (`bundle-mismatch`) are the runtime's own.
- Touch text selection (sdk-v1 §5.10): `rust/src/render.rs` sends the renderer's selectable text to
  `WidgetSandboxBackend#selectableText` after a layout that changes it; `WidgetText` turns it into
  `android.text.Layout`s that `RichWidgetBlock` hands to the chat's `TextSelectionHelper`. The renderer's
  own mouse selection is not used on Android. A run's matrix (where its transforms and layer show it) is
  applied when it only moves and scales; a turned or skewed run is selected where layout put it.
- The time over the widget (v0.4.0, sdk-v1 §2.17, §5.12): with no caption below the widget (none, or shown above it,
  `invert_media`), a bubble (not the compact incoming layout) and no reactions row, `ChatMessageCell` draws the time
  over the widget's bottom right corner on the backing it draws over a photo, 6 dp inside the widget's edges; the
  bubble has no time line and ends 2 dp under the widget, whose bottom corner away from the tail follows the bubble's.
  An incoming message's backing is 6 dp inside the widget's right edge; an outgoing one's sits as over a photo (the
  ticks over media keep to the cell's width). The band (23 dp: the backing and the 6 dp under it) and the corner (6 dp,
  the backing: the time, its padding, an outgoing message's ticks; 4 dp before it), rounded up to whole CSS px, go to
  the host as `contentSafeArea`: at creation in the sdk JSON of
  `WidgetSandboxNative#create`, from the layout's estimate (`RichWidgetBlock#estimateSafeArea`: the cell's own time text,
  `ChatMessageCell#timeString`, and a channel post's views), so a widget measured off screen already has the band in its height; then the cell's own numbers on its layout
  (`WidgetSandboxNative#safeArea` → `setContentSafeArea`, only when they change). The right corner in a right-to-left
  interface too: the chat draws the time on the right there as well. Taps on the time stay the bubble's as before.
  The conformance runner passes a test's `safeArea` (auto/36, visual/17).
- Debug: `WidgetSandboxNative#conformance` makes every session report its `data-conformance` attribute
  (signal 9) for `WidgetConformanceRunner`, and the engine process logs each of the widget's diagnostics and uncaught
  errors once (`WidgetEngine: diag cpu-throttled: …`, `error: …`). A widget the host stops in an ordinary test ends the
  test at once with the reason ("stopped · CPU limit exceeded … · running · pass 2"); before 2026-11-18 the runner
  waited out its 40 s and reported the last verdict alone.
- The resize anchor (sdk-v1 §2.12, §5.6, v0.1.3): `rust/src/session.rs` adds `resizeAnchor` to the status
  (signal 4); `WidgetSandboxSession` puts it on the next recorded frame (`Frame#anchorBottom`) and
  `WidgetSandboxMessage` keeps the shown frame's. `RichWidgetBlock#relayout` keeps the cell's top for `top`
  (`forceUpdate(cell, true, true)`, as "Summarize" does) and leaves `bottom` to the chat, laid out from its
  bottom; while the bubble animates, the frame is clipped to its drawn bounds and moves with the anchored edge
  (`TransitionParams#deltaTop` / `deltaBottom`). The anchor is kept with each cached height (`widget_heights.anchor`,
  database version 181): before its first frame a widget opens on the anchor of its latest cached height.
  Only a cell the list shows keeps its top; one laid out off screen changes height as any message does.
- The payload (`WidgetMedia#inflate`): zlib (RFC 1950) since the server's `gzcompress` switch; gzip (`1f 8b`)
  is still read for messages sent before it.
- The widget's state and requests (sdk-v1 §5.11, v0.2.0): `WidgetMedia` passes each message's `chat_data` /
  `public_data` as `data` and the server's flags as `context` (`is_copy`, `can_query`, `background_query` as they are;
  the chat type, none for a copy; the account as `viewer` only with `can_query`; `preview` for an inline result) in the
  sdk JSON of `WidgetSandboxNative#create`. `updateMessageWidgetData` (the account's pts sequence; a supergroup's state
  comes with the usual post edit) is stored with the message (`MessagesStorage#updateMessageWidgetData`) and reaches the
  live widget through `WidgetSandboxNative#data` (`setData`). Requests (signal 12) go out as
  `messages.getBotWidgetQueryAnswer` and come back through `answerRequest`: `WIDGET_RESPONSE_TIMEOUT` a timeout,
  `FLOOD_WAIT` rate limited, anything else (and 30 s without an answer) failed. `copyText` (signal 13) copies and shows
  the text (the system shows it on Android 13+). `watchPublicData` (signal 14): one poll per shared widget (`widget_id`)
  with a watching widget on screen, `messages.getWidgetPublicData` with the last hash at the server's period (30 s
  before the first answer, 5–3600 s); a new value goes to every widget of that id and is stored. The network marker
  (`RichWidgetBlock`): a globe at the widget's top trailing corner where the message has `can_query`, explained on a
  tap; none in a private chat with a bot (`WidgetMedia#showsNetworkMarker`). Inline results (`botInlineMessageWidget`) are previews (`WidgetInlinePreview` in `ContextLinkCell`, no input)
  and are sent as widgets; a forwarded widget keeps its header (drop_author does not apply).
- Haptics need a touch (v0.2.2): the renderer reports the press's start (`gesture`) but not its end, so
  `rust/src/render.rs` posts the framework's `{ type: 'release' }` when the primary pointer goes up or is cancelled.
- The wallet (v0.5.0, sdk-v1 §2.18, §5.13; the server's API as agreed in `2e575a7`): `context.wallet` where the
  widget may ask its bot and `config.walletAvailable` (the country) allows it. A request with `{ wallet: true }` goes out
  as `widgetQueryTypeData` with `with_wallet`. A wallet call (`onWallet`, signal 19) opens `GramWalletWidget`, the
  wallet's own window: the bot of the message in its header (`via_bot_id`, else the author or the forward's author,
  a bot; otherwise `badRequest`), taps ignored for its first 0.7 s, the preview's fee, "Top up" (onramp) while the
  wallet holds less than the transaction. On confirmation the transfer goes out by `wallet.sendTransfer` and the
  message's normalised hash (TEP-467, `WalletMessageHash`: the server's `msg_hash` is its plain hash) goes to the bot as
  `widgetQueryTypeSentTransaction`, in base64 (the server refuses hex with `WIDGET_MSG_HASH_INVALID` and gives the bot
  hex itself); `signData` is signed for `bot<bot_id>` (a
  throwaway TON Connect session for the engine: it takes no part in the signature) and goes as
  `widgetQueryTypeSignData`; both with the device's wallet (`userWallet`: the address, the balance, the key and the
  contract's StateInit, TON Connect's `walletStateInit`). The window closed or declined answers `rejected` (4), the
  wallet's refusal `badRequest` (5). A plain request on a server without the query types yet
  (`INPUT_METHOD_INVALID` / `INPUT_CONSTRUCTOR_INVALID`) goes again in its earlier form
  (`TL_messages_getBotWidgetQueryAnswer_layer233`), and the account keeps that form until the app restarts; a wallet
  query fails there.

`FilterPush`/`FilterPop` and `Backdrop` (`filter`, `backdrop-filter`) are drawn by the Java painter
(`WidgetSandboxPainter`): on API 31+ on a hardware canvas through `RenderEffect`; otherwise `filter` goes
through twidget's shared CPU pass (`twidget_filters`, `WidgetClientNative#filterPixels` in the client library) on
a bitmap of the content, as twidget's own Android painter does. `backdrop-filter` needs the pixels under
it and stays API 31+ only.
