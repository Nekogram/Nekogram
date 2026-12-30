# tgnet and the MTProto engine

tgnet runs its sessions on Telegram's MTProto engine in Rust (`jni/mtproto-engine`, the engine of the iOS and macOS
apps). tgnet has no sockets, handshakes or MTProto containers of its own.

- **Files:** `EngineHost.{h,cpp}` (the process-wide engine, event trampoline, shared state types),
  `ConnectionsManagerEngine.cpp` (everything `ConnectionsManager` does with the engine's sessions).
- **Start failure:** nothing else can carry a session, so when the engine does not start (`mt_engine_create` fails, or
  the archive's ABI is not the header's) the app aborts with that reason (`ConnectionsManager::initEngine`).
- **`tgnet.dat`:** the format of the versions that had their own sockets. Their temporary keys, salts and session ids are
  read past and written empty, so permanent keys survive an update and a downgrade.

## What stays in tgnet, what the engine does

tgnet keeps everything above a session: the request queue and its admission (datacenter choice, authorization
export/import, the per-type caps, `DownloadRequestBudget`), the datacenter table with its permanent keys in
`tgnet.dat`, and the error policy of `processRequestResult` (303 migration, 401 logout, flood and premium flood waits,
500 backoff, integrity checks).

The engine carries the sessions: one per datacenter and connection type with its number, the home datacenter's Generic
one in the main role. It owns message ids, containers, acks, salts, pings, reconnection, temporary keys (PFS,
`pfs_lifetime` 24 h), `invokeWithLayer`/`initConnection`, gzip, reCAPTCHA (`VerificationRequired`) and
`rpc_drop_answer` on cancel.

| Part | How it works |
|---|---|
| `processRequestQueue` | admission, then `mt_session_send`; a request keeps `engineRequestId` while the engine holds it |
| rpc_result | `Completed` / `Failed` events → `processRequestResult` (303 handled first, `TEMP_KEY_ROTATED` sent again at once, the engine's local terminal errors reach the caller) |
| permanent key | a key-only engine session per datacenter (`engineMakeAuthKey`); the key goes to `tgnet.dat`. CDN keys use the RSA key of `help.getCdnConfig` |
| temporary keys | made by the engine; one bound key per address class (datacenter, media or not) is shared with the class's sessions and kept in `tgnet_engine.dat` |
| `invokeAfterMsg` chains | `invoke_after` + `DelegateRetryDecisions` on chained requests, so a retried head keeps the chain waiting |
| push connection (`token_type` 7) | the engine's session id is its own, so the home main session stays connected (offline) in tgnet's sleep when the push connection is enabled; an update then wakes tgnet like an internal push (at most every 30 s) |
| `getInitFlags` | `mt_set_init_connection_flags` (an addition to the engine, see below) |
| proxy check (`TL_ping` on a Proxy connection) | a short session through the proxy sending `help.getConfig`; the reported time is the request's own |

Backup addresses: when the home main session (before login, the home key maker) has heard nothing from the server for
20 s with the network up and no proxy (5 s for a blocked client), tgnet asks Java for them
(`onRequestNewServerIpAndPort` → DNS-over-HTTPS → `applyDnsConfig`); a key exchange uses the Temp addresses that
brings.

A permanent key made less than a minute ago goes into a new session after it is made (`mt_session_set_auth_key`), so
the engine gives it its 60 s immunity: binds the server refuses while it takes the key in are retried, not reported
as `PermanentKeyInvalid` (which logs the home account out, or remakes a foreign datacenter's key).

Addresses: each address on its own port, 443 and 5222, static addresses first through a
proxy and last otherwise, the two families alternating with the strategy's first; the address a session of the class
last connected to goes first (`AddressResult`), forgotten on another network or proxy. The engine races the next address
when the first has not connected in a second, and (an addition, below) gives up a racer that has not connected in two
for the next one, so a family or port that swallows connects costs seconds, not the 12 s connect timeout.

Sleep: a request sent in the last 30 s keeps the account's sessions awake (pausing a session closes its connection);
an older one does not, so a network that answers nothing (Doze) lets tgnet sleep, and the engine sends the request
again when the session is resumed.

## Building the engine

The engine is built with the other Rust libraries of libtmessages into one archive by
`jni/prebuild/build_rust_bundle.sh` (crate `jni/rust-bundle`: one toolchain, one copy of the standard library, `--cfg
aes_armv8` on arm64), pre-linked with only the libraries' C APIs global (`prebuild/lib/<abi>/libtgrust.a`; header in
`prebuild/include/mtproto_engine/`, the engine commit per ABI in `prebuild/include/RUST_BUNDLE_COMMITS`). About 1.4 MB
of code and data in arm64's `libtmessages.so`.

The submodule is pinned to a commit of the branch `android/dev`: upstream plus
`mt_set_init_connection_flags` (a new function, no layout change, ABI 5) and the stalled racer rotation in
`session_runtime.rs` (`RACE_STALL_AFTER`; a racer whose connect fails at once marks its address too), and Chrome's
ClientHello for fake TLS (`HelloProfile` in `transport/tls.rs`, see below). bionic has `getifaddrs` only from API 24, so
`EngineHost.cpp` resolves it from libc at run time.

## Fake TLS (`ee` secrets)

On Android the engine sends the ClientHello of Chrome for Android, elsewhere Safari's (`HelloProfile::for_platform`). The
profile repeats Chrome 159: permuted extensions, GREASE (in `signature_algorithms` too), ML-KEM key share, ALPS, ECH
GREASE and the trust anchor identifiers of Chrome Root Store 45. A new Chrome may change any of these, the trust anchor
list with every root store update: compare with a hello captured from the current Chrome
(`--host-resolver-rules="MAP * 127.0.0.1:<port>"` and a listener that stores the first record) and update the template.

## Checking it

On a test-server account, with `adb logcat -s tgnet`:

- `engine session … main`, then `engine connection state 1 -> 3`;
- `engine loaded N temporary keys` and `shared temporary key` on later launches.

Flows checked on emulators (API 23 and 28): login with PHONE_MIGRATE, registration, 2FA, logout and login, remote
session termination, messages, invokeAfter order, groups, albums, stickers, secret chats with files, calls, uploads and
downloads up to 100 MB (md5-checked) through network loss, Wi-Fi/mobile switches, cancel/resume and app kill, parallel
transfers on several accounts while switching between them, clock jumps both ways, Doze, background sleep and wake,
SOCKS5 and MTProxy (with a wrong secret too) and proxy checks.

## Not done

- 32-bit builds link but have not run on a device.
- The engine's HTTP and Telegram Web transports (`mt_session_set_transport`, `mt_session_use_telegram_web`) and its
  route memory are not used; tgnet's sessions stay on TCP.
- The engine does not report MTProxy's -444, so nothing posts the "proxy is not configured correctly" alert
  (`NotificationCenter.needShowAlert`, reason 3).
