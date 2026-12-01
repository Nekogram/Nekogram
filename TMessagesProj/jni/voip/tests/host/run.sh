#!/bin/sh
# Builds and runs the voip host tests (code that needs no WebRTC) with the
# system compiler: ./TMessagesProj/jni/voip/tests/host/run.sh
set -e

HERE="$(cd "$(dirname "$0")" && pwd)"
VOIP="$(cd "$HERE/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/voip-host-tests"
mkdir -p "$OUT"

CXX="${CXX:-c++}"
FLAGS="-std=c++17 -O1 -g -Wall -Wextra -Werror -fsanitize=address,undefined -fno-omit-frame-pointer"

"$CXX" $FLAGS \
    -I"$HERE/stub" -I"$HERE/../common" -I"$VOIP" \
    "$VOIP/GroupBroadcastCoordinator.cpp" \
    "$HERE/GroupBroadcastCoordinatorTest.cpp" \
    -o "$OUT/group_broadcast_coordinator_test"

"$OUT/group_broadcast_coordinator_test"
