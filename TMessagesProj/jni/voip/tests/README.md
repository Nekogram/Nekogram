# voip native tests

Tests for the broadcast playback code in `jni/voip` (listener and RTMP playback moved
out of tgcalls). Neither suite is part of the Gradle build.

## Host (macOS, no WebRTC)

```
TMessagesProj/jni/voip/tests/host/run.sh
```

`GroupBroadcastCoordinator`, the listener-to-speaker handoff, on a manual clock, against
the rules of tgcalls' `GroupInstanceCustomImpl` (66a4591; the same in 545f5ae, which the
app used before). Built with the system compiler and ASan/UBSan; `stub/` replaces
`rtc_base/logging.h`.

## Device (arm64 over adb)

```
python3 TMessagesProj/jni/voip/tests/device/run.py [--serial emulator-5554]
```

Needs an arm64-v8a build of the app first: the tests compile with the flags the app
uses for `broadcast/BroadcastAudioCore.cpp` (from that build's `compile_commands.json`)
and link against its static libraries and `jni/prebuild` FFmpeg/Opus. Fixtures are made
on the Mac by `make_fixtures.py` (ffmpeg with libopus and libx264, and `say`).

- `BroadcastAudioCoreTest`: the audio core on the sample axis (play start, offset,
  seams between segments, bursty device pulls, resync, mixing, volume, other device
  rates), no allocation in `render`, and the levels and voice detection update by
  update against a verbatim copy of the old engine's `SparseVad`.
- `BroadcastDecoderTest`: listener parts (channel map, video channels, parts without a
  map or with 9 channels) against ffmpeg's libopus decode of the same Ogg, and video
  parts (header, frames by play time, codec reuse).
- `BroadcastCapturedPartsTest`: parts saved from a live broadcast, passed with
  `--captured <dir>` (files `<timestampMs>_<videoChannel>_<videoQuality>.part`, channel 0
  for audio): every audio part decodes within its duration, and each video channel plays
  its parts in order through one decoder without skipped frames. Skipped without
  `--captured`; captured parts are not kept in the repository.

The app's FFmpeg decodes Opus only through libopus, whose FFmpeg wrapper reorders more
than two channels from Vorbis order whatever the mapping family says (3 channels: 1 and
2 swap). The old engine decoded through the same library, so `TG_META` channel ids
have always meant channels in that order on Android.

## Testbench (JVM, the controller against the old engine's baseline)

```
TMessagesProj/jni/voip/tests/testbench/run.sh [repetitions] [scenario,...]
```

`BroadcastTestbench` (in `src/test`) plays tgcalls' broadcast testbench scenarios (`tools/cli`, "The broadcast
testbench": audio, tiles, unified × wifi, lte, poor-lte, 3g, step-down × with and without
`notready-burst@8,resync@14,join-missing@18`) with the real `BroadcastController` on a virtual clock, against a
port of go_sfu's emulated server (availability, window, link profiles, scripted events, fixture part sizes in its
slice order), and writes schema-1 reports that `broadcast_report.py compare` holds to the recorded baseline. The
players are models of the audio core and of `RtmpStreamPlayer`'s ExoPlayer; there are no speakers, so only what the
controller decides is compared (start, stalls, latency, frames), not tones, levels or the handoff.
