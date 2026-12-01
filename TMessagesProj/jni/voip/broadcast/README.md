# Broadcast audio (listener format)

Copied unchanged from tgcalls `macos/Sources/BroadcastAudio` and `macos/Sources/BroadcastMedia`
at tgcalls dde0004. Keep them byte-identical to the macOS copies so they can move into a shared
tgcalls directory later; Android-only code goes in separate files.

Exception: BroadcastVideoDecoder.{h,cpp} carry `#if defined(__APPLE__)` guards around CoreVideo
(hardware frames); everything else in them is the macOS code. The guards are worth sending back
to tgcalls when the files move into a shared directory.
