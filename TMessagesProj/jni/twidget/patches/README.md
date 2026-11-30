# The widget projects and the changes made to them here

The widget renderer is built from two public Telegram repositories, git submodules in `jni/twidget/` (since
2026-11-07; plain-file copies before), next to the Android bridge (`twidget-bridge.cpp/.h`, `twidget.cmake`).
Both are used exactly at the pinned commits: Telegram changes to them go into the repositories themselves,
and this file lists what earlier patches became there.

| Submodule (`jni/twidget/…`) | Repository | Version |
|---|---|---|
| `widget-sandbox/` | github.com/TelegramMessenger/widget-sandbox | `6623c34`, branch `android/no-quickjs` (2026-11-17: the core can build without QuickJS, `TW_NO_QUICKJS`, which the client does not define; see "The engine" below), on `ae8e800`, branch `android/prepared-validator`: four local commits on `android-dev`'s `733594c`, none on GitHub until pushed (`9ecb718`, branch `android/nova-engine`: the Nova engine, below; `4e9a284`, branch `android/nova-memory-limit`: Nova's limit in allocated bytes; `ae8e800`, 2026-11-17: `TrustedValidator::prepare`, the validator's widget-independent half made ahead of the widget, see Processes, brought over from `2f33bb4` on `v0.6.4` with the engine it runs on as a parameter; `packages/desktop/sandbox`'s C++ only, the bundles are unchanged). `733594c`, branch `android-dev` under them (2026-11-15: the Android client's line, `bot-profile` merged with `tdesktop-fixes` (`a6cf612`: QuickJS `fbc91d8` and the host's fixes: host calls that cannot be copied or are too long fail, a host function that throws stops the widget, no promise jobs after a kill, Intl bounds), plus the QuickJS notes in `docs/changes.md`; not on GitHub until pushed). `fcb001d`, branch `bot-profile` on `v0.6.5` before it (2026-11-14: the bot's profile page, `context.surface`, the device's safe-area layer, `viewportHeight`, the UA layer padding the body on all four sides, conformance `auto/46`–`48`; `v0.6.5` under it: a 1024 nesting-depth cap, deep documents walked with loops. `7281b95`, `v0.6.4` before it (2026-11-11: the QuickJS security release, the pin moves to `b526a81`: five memory-safety fixes reachable from widget JS, use-after-free in `FinalizationRegistry.prototype.unregister()` and in `Map.prototype.clear()` with an iterator value, the `reset_weak_ref()` abort with a WeakRef as a WeakMap value for its own target, out-of-bounds reads in direct eval and in mapped arguments with too many closure variables; the bundles differ only in the version stamp. `c498cef` after `v0.6.3` before it: 2026-11-10: the QuickJS pin moves to `ca3594d`, `await using` only in async functions, bundles unchanged; `v0.6.3` at `7a2ec35` before it: 2026-11-09: QuickJS parser label hardening, failed `new_label()` allocations fail the parse instead of reaching `fd->label_slots[-1]`; the six `corpus/attacks/render-*` widgets for native renderers; the bundles differ only in the version stamp. `v0.6.2` before it: the same for `push_scope()`; `v0.6.1`: the QuickJS security release), unchanged |
| `widget-sandbox/packages/ios/Sources/CQuickJS/quickjs/` | its submodule, github.com/TelegramMessenger/quickjs | `fbc91d8`, fork `tdesktop-fixes` (2026-11-15: Telegram Desktop's engine, a fast forward of `b526a81` by 49 commits, after an external report against 13.2.2: `OP_ret` took its return address from the stack unchecked, so a script could resume inside an operand's bytes and run `get_loc`/`put_loc` past its frame's locals; fixed by `08a83c9`, `db22ea7` (no `new super()`), `b163d1c`, `d86b4b8`, `e9a41e4` and the rest; bytecode format unchanged). `b526a81`, fork `master` before it (2026-11-11: reconciles `b02310a` and `ca3594d` with the five fixes from the fork's `tdesktop-fixes` branch, each with an engine regression test; `ca3594d` before it, 2026-11-10: `await using` in a for-in/of head is a SyntaxError outside async functions, its disposal ran `OP_await` in a normal frame whose exit skipped `close_var_refs()`, a use-after-return from widget script; the interpreter refuses suspending a normal frame; reported against 13.2.1. On top of `b02310a`, 2026-11-09: new_label() allocation failures fail the parse instead of reaching `fd->label_slots[-1]`, with a test, on top of `09bb809`: the same for push_scope() and `fd->scopes[-1]`, on top of `1a402cb`, branch `fixes-backport`, 2026-11-06: memory-safety fixes from quickjs-ng after 0.17.0 on `c24d6b0`, among them the RegExp bytecode use-after-free of the widget RCE report), pinned by widget-sandbox; only its `quickjs.c`, `dtoa.c`, `libregexp.c` and `libunicode.c` are compiled (its own `test262` submodule is `update = none`) |
| `twidget/` | github.com/TelegramMessenger/twidget | `d6eabf2`, branch `bot-profile` on `7249ce7` (2026-11-14: the profile page's `surface` and `deviceSafeArea` messages, `--tg-safe-area-inset-*`, `--tg-viewport-height`, the page's height bounds; not on GitHub until pushed). `7249ce7` before it (2026-11-11: from an external report, root `font-weight: bolder`/`lighter` no longer read a null parent, a paint pass expands at most 10,000 `<use>`, path data must start with a moveto, the CPU filter pass caps infinite or NaN blur radii and shadow offsets. `3e25003` before it: SVG path data after a closepath that is no command ends the path; `M0 0z4` repeated `z` forever and ran the engine out of memory. `4769d72` before it: list markers out of a style's range are decimal, roman past 3999 drew one 'M' per thousand. `8c6d311` before it: var() substitution is capped at 16,384 tokens per declaration, and a layout pass at 100,000 + 50 per element boxes, past which the renderer freezes with its badge: nested var() and nested flex/grid/table boxes ran out of memory or hung the host thread. `f385525` before it: repeating gradients of a zero or tiny period draw their average colour; `repeating-linear-gradient(red 50%, blue 50%)` grew its stops until the engine ran out of memory. On main after the reorganisation (`f083a1f`: `core/`, `litehtml/` at the top), which changed only paths since `db9afca`'s layout fixes) |

What the Android build compiles (`jni/twidget/twidget.cmake`, into `libtwidget.so` alone, not the client library, but for the client's share below): widget-sandbox's C++ core
(`packages/desktop/sandbox`, without `icu_intl.cpp`, Windows' ICU: Android answers Intl from Java) with its QuickJS (`packages/ios/Sources/CQuickJS`), twidget's `core/src` and its litehtml fork
(`litehtml`); `twidget.cmake` generates `tw_ua_stylesheet.h` from widget-sandbox's `profile.json`, as twidget's CMake does. The JS bundles in `assets/WidgetSandbox/WidgetJS` are widget-sandbox's
`packages/desktop/WidgetJS` of the same commit, byte for byte; `manifest.txt` is their SHA-256.

The Java side is in `org.telegram.utils.twidget` (the bridge's `WidgetSandboxNative` and `WidgetSandboxBackend`,
the session and the message, painting, the chat's widget messages in `WidgetMedia`, the debug runners), except what
draws a widget into a View, which stays in `org.telegram.ui.Components`: `RichWidgetBlock` (the chat bubble),
`WidgetInlinePreview` (an inline result) and `WidgetSandboxPlayer` (frames and touches between the two).

## Processes (since 2026-11-07)

A widget's code (its JavaScript in QuickJS; the validator; the TwidgetCore renderer) runs in an isolated process,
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
  and 40–65 ms that `create` no longer waits for. The engine's own context is not made ahead: the sandbox bundle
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
- seccomp (`twidget-seccomp.cpp`, `WidgetEngineService#onCreate`, before any session). Three kinds of rule. Calls
  nothing in an app makes and exploits do end the process: ptrace, perf events, eBPF, io_uring, keyrings, module and
  mount calls, kernel-mode `userfaultfd`, `process_vm_readv`/`writev` on another process (libunwindstack reads its
  own memory so for ANR and crash dumps), another architecture's or x32 numbers. Exec and process creation get EPERM
  (`clone` with any `CLONE_NEW*` flag or without `CLONE_THREAD`; `clone3` ENOSYS, bionic falls back). Calls the
  engine has no use for get EPERM too, so that a system library that tries one fails softly (since 2026-11-17):
  `splice`/`tee`/`vmsplice`, System V IPC, POSIX message queues, kernel AIO, fanotify, pidfd calls, `kcmp`, NUMA
  placement, the new mount API, the clock and host name, `mknod`, serving a socket (`bind`, `listen`, `accept`),
  non-`AF_UNIX` sockets, and `MSG_OOB` in any send or receive.
- `ioctl` goes by a list of commands (since 2026-11-17; it was open, with the reason that ART's GC makes userfaultfd
  ioctls from a signal handler, where a trap kills the process: that only rules out trapping those). It is the widest
  door into the kernel: every driver whose node the device's policy lets an app open takes its commands there, and
  on the Redmi Note 11 (Android 13, patch level 2024-01) the engine's process does open Qualcomm's FastRPC node
  (`/dev/adsprpc-smd`, mode 0664; see the self-test's lines below). Let through, by exact number: binder's
  (`BINDER_WRITE_READ` in both protocol sizes, `VERSION`, `SET_MAX_THREADS`, `THREAD_EXIT`, the idle ones, one-way
  spam detection, the extended error), ashmem's, `TCGETS`, `FIONREAD`, `TIOCOUTQ`, `FIONBIO`, `FIOCLEX`/`FIONCLEX`,
  and incremental-fs's two "is the file all there" queries; userfaultfd's by their type (0xAA), since ART takes new
  ones as kernels get them. Every other command is answered ENOTTY by the filter, what a file that does not know the
  command says, and no driver sees it. Not narrowed: `openat` (its path is in memory: which nodes open is the
  policy's), 32-bit x86's `socketcall` (bionic's only way to sockets there), and what ART itself needs with
  arguments an exploit wants too (`mmap`/`mprotect` with PROT_EXEC for the JIT, `memfd_create`, `futex`, `prctl`).
  The filter is still a list of what is refused, ending in "allow": a list of what is allowed needs audit runs on
  far more devices than the ones here.
- Enforcing since 2026-11-11 (`SECCOMP_ENFORCE`), with no SIGSYS handler or escape hatch that code in the process
  could take over. Before Linux 4.14 there is no `SECCOMP_RET_KILL_PROCESS` (the kernel would kill the one thread and
  leave the engine stuck): there the calls trap, and SIGSYS's default ends the process. Audit (the switch flipped
  back, for a look at what a device's engine calls) traps every refused call, logs it as `TwidgetSeccomp` (an ioctl
  with its command) and redoes it through an escape hatch the filter lets through: a logging layer, not a boundary.
  Calls the system's own app filter refuses as well come back ENOSYS in audit (stacked filters report our trap data).
  Private builds run a self-test at start (`self-test:` lines): an inet socket, exec, `splice`, a send with
  `MSG_OOB`, an ioctl that is not on the list on a file that would answer it, and which of a few vendor nodes open.
  Redmi Note 11, 2026-11-17: `/dev/adsprpc-smd` opens (`/dev/kgsl-3d0` does not) and a FastRPC command to it comes
  back ENOTTY from the filter; `FIOQSIZE` on a procfs file ENOTTY (SELinux's own EACCES in audit); `splice` and a
  send with `MSG_OOB` EPERM. Audit runs of conformance on both engines, the attack corpus and the hostile-client
  check logged no refused call and no ioctl off the list but the self-test's own; enforcing: conformance 68/68 on
  QuickJS and Nova, 133 attacks with none failed on both, the stress ladders canvas-cmds and svg-path at their earlier rates.
- Needs `SECCOMP_FILTER_FLAG_TSYNC` (ART's threads exist before the service starts). A kernel without seccomp or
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
  (`AndroidRenderer#note` in `twidget-bridge.cpp`). Redmi Note 11, stress layout-queries: 16 queries a frame 20.5 →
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
  into the engine process. What the client runs of the same code, widget-sandbox's gesture policy
  (`gesture_policy.cpp`) and twidget's CPU filter pass (`core/src/filters.cpp`), neither of which reads widget code, is
  compiled into the client library as an object library (`twidget_client_sources` in `twidget.cmake`, JNI in
  `jni/twidget/twidget-client.cpp`, Java `WidgetClientNative`). Private builds can run the engine in-process for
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
- TwidgetCore: the `surface` and `deviceSafeArea` messages, `--tg-safe-area-inset-*` and `--tg-viewport-height`, the
  page's ranges (no cap on a side, no corners), a reported height of at least the viewport and at most 4000 px.
- Debug: `WidgetConformanceActivity --es profile auto/46-profile-safe-area.html --es botUsername <bot>` (or `--el bot
  <id>`) shows a pushed test as that bot's profile widget on the real screen over the running app and logs its verdict
  (WidgetConformance); the manifest's taps are made on its targets. The headless run skips these tests.

## The engine: QuickJS

The widget's code and the validator's run on widget-sandbox's QuickJS (the fork above), compiled into
`libtwidget.so` for every ABI. The bundles start from their bytecode (`sandbox-bundle.qbc`, `validator-bundle.qbc`
in the assets and their manifest): the sandbox bundle is evaluated in 6 to 9 ms, against 28 to 55 ms from source.

Nova, the nova-safe JavaScript engine (Rust with `unsafe` forbidden in every engine crate, so a script has no memory
corruption in the engine to turn into code execution), was tried in its place from 2026-11-15 to 2026-11-19: next to
QuickJS first, then alone in the 64-bit builds, then alone in all four. It ran every conformance and attack case, and
went for its speed under the widget CPU limits: a widget that animates by script used up the 300 ms a second quota
and stood still for the rest of each second, where QuickJS has room to spare; in a 32-bit process three conformance
tests ran past the limits. `libtwidget.so` was also twice the size with it (arm64: 11.3 MB against 5.5). Its
libraries, header and build script are out of the client, with the config key, the debug menu's switch and the
runners' `--es engine`. What stays is in the other repositories: widget-sandbox's `QuickJSBackend::Nova`
(`android/nova-engine`, not compiled here) and nova-safe's `android-dev` (the 32-bit port and the counted memory
limit; `203f26fa` has its `main` of 2026-11-18 merged in, whose interpreter is several times faster by its own
benchmark and was not measured on a device before the engine went).

## Updating

1. Check out the new commit in the submodule and stage it: `git -C TMessagesProj/jni/twidget/widget-sandbox checkout
   <tag>`, then `git submodule update --init --recursive TMessagesProj/jni/twidget/widget-sandbox` for the QuickJS
   commit it pins (a fresh clone needs the same command). Ninja rebuilds by the checked-out files' times, which are
   the checkout's own, so no objects go stale (the copies dated by `git archive` once linked old and new code
   together: heap corruption at the first `~WidgetHost`, 2026-10-21 and 2026-10-23).
2. A change Telegram needs goes into the repository first (a branch or `main`, as its owners take it), then step 1.
3. Copy the bundles, regenerate `assets/WidgetSandbox/manifest.txt` (`<sha256> <name>` with one space, which
   `WidgetSandboxResources` splits on: `shasum` writes two), update the table above and the versions in `WidgetStressRunner`.
   New TwidgetCore sources are compiled by name in `twidget.cmake` (widget-sandbox's by a glob). A new or renamed JNI
   callback goes into both backends, `WidgetSandboxBackend` and `WidgetEngineBackend`, and `IWidgetEngineCallback`.

## twidget: no changes

The layout the conformance set (`auto/28-grid-percent-fill`, `29-grid-svg-marks`, `30-svg-fill-box`) and the bot demos'
poll, duel and ticker drew wrong, and a canvas sized by its CSS width alone, were `twidget-layout.patch` here from
2026-10-31 and are in twidget itself since `db9afca` (2026-11-02):
- `render_grid.cpp`: an item across a flexible track has no automatic minimum and grows only the flexible tracks; a
  replaced item with a % width has no minimum; a % height of an item needs this grid's own height, not an ancestor's;
  flexible rows take a share per `fr`, as the columns do.
- `render_block.cpp`: `aspect-ratio` from the width after `max-width` and `min-width`.
- `render_image.cpp`: a % height with nothing to resolve against is the ratio's.
- `transform-box: fill-box` (and `stroke-box`, the same centre) on SVG shapes: `string_id.h`, `style.cpp`,
  `css_properties`, `el_svg.cpp`.
- `renderer.cpp`: a drawn `<canvas>` no longer passes its `width` and `height` attributes to the fork's image, where they
  became its style: with only a CSS width its height stayed at the attribute and the widget's own coordinates missed
  (TwidgetCore's `core_tests.cpp` checks it). The widget case is `tests/canvas-aspect.html` (no number: widget-sandbox's
  `auto/37` is another case), not in widget-sandbox's set yet. A canvas not drawn on yet still has them.

The Telegram changes that used to be `twidget-telegram.patch` are in twidget itself since 2026-10-20
(`3f242e4`…`edfafc8`: line height, right alignment, `var()` in cascade order, out-of-flow children of flex
and grid, collapsed table borders, SVG gradient strokes, rounded dashed/dotted and double borders, the image
placeholder's aspect). The border snapping to device pixels (Telegram `5b74389`) was dropped earlier: the
fork's half-CSS-px widths are what the conformance set measures.

What the bridge implements for `9f68fbc`'s `Backend` (`twidget-bridge.cpp`, `WidgetSandboxBackend`):
- `canvas_run` hands a batch to `WidgetCanvas` as int words (`encodeCanvasOp`), not as `twlite::to_json`: on the Redmi Note 8T
  JSON took most of `receive` on a canvas-drawn widget.
- Display lists (the frame's and layer contents) go to Java in the bridge's binary form (`encodeDisplayList`, read
  by `WidgetDisplayList` as untrusted input: bounds-checked, counts checked before allocating), not as
  `twlite::to_json` (since 2026-11-08). On the Redmi Note 11 `dom-tick/1000` went from 22 to 10.5 ms per frame and
  `svg-path/4000` from 14 to 6 (parse 6 ms → 0.1, serialise 1–2 ms → 0.1). The stress kit's `parse` now covers the
  header only; decoding happens while painting, in `canvas`. Points keep full float precision (JSON rounded to
  hundredths). The composition stays JSON (small), as does the selectable text; `WidgetSandboxSession#dump`
  converts the list back to to_json's keys (`WidgetDisplayList#toJson`).
- `create_font` takes the OpenType features (`tnum=1,zero=1`, from `font-variant-numeric` and
  `font-feature-settings`); `WidgetSandboxBackend#featureSettings` turns them into
  `Paint#setFontFeatureSettings` syntax (`"tnum" 1, "zero" 1`).
- `FontMetrics::em_ascent` / `em_descent` (the OS/2 em box for canvas `textBaseline`) stay 0: Android does
  not expose the OS/2 table, and the core then normalises ascent and descent itself.
- A damaged PNG: twidget's `png_intact_rows` (`src/png.cpp`, compiled) is the same rule as
  `WidgetPng`, which keeps doing it on the Java side, where BitmapFactory refuses such a PNG outright.
- `bg_color` of an outgoing bubble with a gradient: the gradient spans the chat's height and moves under the
  bubble as it scrolls, so `WidgetSandboxTheme` passes the average of its colours (sdk-v1 §5.1).
- The theme's text tokens (`WidgetTheme.text`, v0.1.1) for the UA layer: `WidgetSandboxTheme` passes the chat's
  text size, the message paint's line height and the text's inset in the bubble; `parseTheme` reads them.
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
- The finger rule (v0.3.0, `docs/decisions.md` "User activation"): TwidgetCore marks a finger's or a pen's `pointerdown`
  and compatibility `mousedown` untrusted itself since `710bb77` (the bridge did it before): the gesture counts from the
  release, and a press that becomes the chat's scroll calls nothing. A mouse keeps its press.
- Strict limits (v0.3.0): `WidgetHost` stops the widget at the validator's counted caps and runs the main-thread
  window itself; the bridge scales `mainThreadQuotaMs` with the CPU multiplier as it does `cpuQuotaMs`.
- Heavy boxes (v0.6.0): TwidgetCore counts them before each frame (`src/paint_policy.cpp`) and answers `WidgetHost`'s
  `policy` itself; its `limit` message reaches the host with the renderer's other output (`AndroidRenderer#dispatch`),
  and `WidgetHost` stops the widget. The validator's time (`chargeValidator`) and the bundles' version stamps
  (`bundle_stamp.cpp`, `bundle-mismatch`) are `WidgetHost`'s and `SandboxEngine`'s own: nothing in the bridge.
- Touch text selection (sdk-v1 §5.10): the bridge sends `Renderer::selectable_text_json()` to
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
- The resize anchor (sdk-v1 §2.12, §5.6, v0.1.3): the bridge adds `WidgetDiagnostics::resizeAnchor` to the
  diagnostics (signal 4); `WidgetSandboxSession` puts it on the next recorded frame (`Frame#anchorBottom`) and
  `WidgetSandboxMessage` keeps the shown frame's. `RichWidgetBlock#relayout` keeps the cell's top for `top`
  (`forceUpdate(cell, true, true)`, as "Summarize" does) and leaves `bottom` to the chat, laid out from its
  bottom; while the bubble animates, the frame is clipped to its drawn bounds and moves with the anchored edge
  (`TransitionParams#deltaTop` / `deltaBottom`). The anchor is kept with each cached height (`widget_heights.anchor`,
  database version 181): before its first frame a widget opens on the anchor of its latest cached height.
  Only a cell the list shows keeps its top; one laid out off screen changes height as any message does.
- The payload (`WidgetMedia#inflate`): zlib (RFC 1950) since the server's `gzcompress` switch; gzip (`1f 8b`)
  is still read for messages sent before it.
- Not used: `Renderer::set_resize_tracking` (a guess of which side to keep still; the widget's anchor decides).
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
- Haptics need a touch (v0.2.2): TwidgetCore reports the press's start (`gesture`) but not its end, so the bridge
  posts the framework's `{ type: 'release' }` when the primary pointer goes up or is cancelled.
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
through twidget's shared CPU pass (`core/src/filters.cpp`, `WidgetClientNative#filterPixels` in the client library) on
a bitmap of the content, as twidget's own Android painter does. `backdrop-filter` needs the pixels under
it and stays API 31+ only.

## widget-sandbox: changes waiting for the repository

Four local commits on `android-dev` (`733594c`), each on a branch of its own, in the submodule's checkout and in the
local clone; the pin moves to the repository's commits once they are there:

- `6623c34` (`android/no-quickjs`, the pin): the core builds without QuickJS (`-DTW_QUICKJS=OFF`, or a client that
  defines `TW_NO_QUICKJS` and leaves the QuickJS sources out); the default build is unchanged.
- `9ecb718` (`android/nova-engine`): the Nova engine behind `QuickJSContext`; not compiled in the client (`TW_NOVA_ENGINE` is not defined).
- `4e9a284` (`android/nova-memory-limit`): Nova's memory limit in allocated bytes, the session's plus 3 MB; unused with it.
- `ae8e800` (`android/prepared-validator`): `TrustedValidator::prepare(resources, backend)` makes a validator's thread
  and context with the bundle evaluated ahead of the widget, and the next `TrustedValidator` of the same resources
  and engine takes it over; without a prepared one nothing changes. First written as `2f33bb4` on `v0.6.4` (branch
  `feature/prepared-validator`).

`v0.1.2` has the hidden timers' order in every glue copy, which Telegram carried as
`widget-sandbox-telegram.patch` until `b66576f` (a hidden widget's timers wait at least a second plus a tenth
of their own delay, so `setTimeout` 20, 10, 0 run 0, 10, 20; conformance `auto/15-js-runtime-a`), and the
gesture policy (below). The JS bundles are `v0.6.3`'s, stamped `version=0.6.3 protocol=1 profile=1 sdk=1`: with
bundles of another protocol, profile or sdk the engine refuses to boot (`bundle-mismatch`).

Telegram's earlier change (`holdScripts` / `releaseScripts` in the C++ `SandboxEngine` and `WidgetHost`: a
static first layout with the scripts held back) is not carried onto `v0.1.0`; the chat uses the cached
height or the message's size anchors instead. The Android-only `getrandom` shim
(`WidgetSandboxAndroidCompat.h`) is gone: `v0.1.0` uses `arc4random_buf` on Android itself.
