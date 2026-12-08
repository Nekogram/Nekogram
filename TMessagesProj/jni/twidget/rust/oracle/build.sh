#!/usr/bin/env bash
# Builds the encoders' oracle (encode_oracle.cpp) for the host into oracle/build/encode_oracle; then
#   TWIDGET_RUST_ENCODE_ORACLE=$PWD/oracle/build/encode_oracle cargo test --release
set -Eeuo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
core="$here/../../twidget/core/src"
mkdir -p "$here/build"
"${CXX:-c++}" -std=c++20 -O2 -ffp-contract=off -I"$core" "$here/encode_oracle.cpp" "$core/wire.cpp" -o "$here/build/encode_oracle"
echo "$here/build/encode_oracle"
