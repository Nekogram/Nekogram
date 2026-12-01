#!/bin/bash
# The tgcalls broadcast testbench for the app's BroadcastController (BroadcastTestbench.java, on a virtual clock),
# compared with the old engine's recorded baseline:
#   TMessagesProj/jni/voip/tests/testbench/run.sh [repetitions] [scenario,...]
# Reports go to $TMPDIR/broadcast-testbench/reports. Only what the controller decides is compared (audio start,
# stalls and latency; every tile's and the stream's frames, stalls and latency): there are no speakers, so tones,
# levels and the handoff are left to the device tests and the coordinator's host test.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../../../.." && pwd)"
SRC="$ROOT/TMessagesProj/src/main/java/org/telegram/messenger/broadcast"
TEST="$ROOT/TMessagesProj/src/test/java/org/telegram/messenger/broadcast"
CLI="$ROOT/TMessagesProj/jni/tgcalls/tools/cli"
OUT="${TMPDIR:-/tmp}/broadcast-testbench"
rm -rf "$OUT"
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" "$SRC/BroadcastController.java" "$SRC/EwmaBandwidthEstimator.java" "$TEST/BroadcastTestbench.java"
java -cp "$OUT/classes" org.telegram.messenger.broadcast.BroadcastTestbench \
    "$ROOT/TMessagesProj/jni/tgcalls/tools/go_sfu/testdata/broadcast" "$OUT/reports" "${1:-5}" "${2:-audio,tiles,unified}"
python3 "$CLI/broadcast_report.py" compare "$CLI/broadcast-baseline" "$OUT/reports" \
    --metrics audio.startMs,audio.stallCount,audio.stallMs,audio.latencyMedianMs,video.
