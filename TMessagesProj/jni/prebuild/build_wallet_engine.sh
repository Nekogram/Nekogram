#!/usr/bin/env bash
# Regenerate Wallet Engine's C++20 UniFFI bindings (prebuild/include/wallet-engine), needed when its API changes.
# The engine's code is in libtgrust.a with the other Rust libraries (build_rust_bundle.sh).
# Uses common.sh overrides: INCLUDE_DIR. Install Rust via rustup; the source's rust-toolchain.toml selects the version.

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"

require_command cargo
require_command rustup

# gram-wallet's Cargo manifest pins its path dependency to this submodule.
ENGINE_DIR="$JNI_DIR/wallet-engine"
if [[ ! -f "$ENGINE_DIR/Cargo.toml" ]]; then
    echo "ERROR: Wallet Engine sources not found: $ENGINE_DIR" >&2
    echo "       Initialize the TMessagesProj/jni/wallet-engine submodule." >&2
    exit 1
fi
ENGINE_DIR="$(cd "$ENGINE_DIR" && pwd)"
ADAPTER_DIR="$JNI_DIR/gram-wallet"
BUILD_DIR="${WALLET_ENGINE_BUILD_DIR:-$SCRIPT_DIR/build/wallet-engine}"
mkdir -p "$BUILD_DIR" "$INCLUDE_DIR/wallet-engine"
BUILD_DIR="$(cd "$BUILD_DIR" && pwd)"
INCLUDE_DIR="$(cd "$INCLUDE_DIR" && pwd)"

# The app adapter links the engine and reexports its UniFFI scaffolding: the bindings are generated from it.
cd "$ADAPTER_DIR"
export RUSTC="$(rustup which rustc)"
export CARGO_BUILD_JOBS="$JOBS"
export CARGO_INCREMENTAL=0

# Use stable virtual paths in Rust objects, as common.sh does for C/C++.
rust_sysroot="$(rustc --print sysroot)"
rust_cargo_home="${CARGO_HOME:-$HOME/.cargo}"
rustflags=(
    "--remap-path-prefix=$ENGINE_DIR=/wallet-engine"
    "--remap-path-prefix=$ADAPTER_DIR=/gram-wallet"
    "--remap-path-prefix=$BUILD_DIR=/wallet-engine-target"
    "--remap-path-prefix=$rust_sysroot=/rust-sysroot"
    "--remap-path-prefix=$rust_cargo_home=/cargo-home"
    "-Cdebuginfo=0"
    "-Crelocation-model=pic"
)
unset RUSTFLAGS
CARGO_ENCODED_RUSTFLAGS="$(IFS=$'\037'; echo "${rustflags[*]}")"
export CARGO_ENCODED_RUSTFLAGS

# Equivalent to `cargo xtask bindings cpp`, with build outputs kept in prebuild.
# The pinned generator reads UniFFI metadata from the matching host library.
case "$host_os" in
    Darwin) host_library=libgram_wallet.dylib ;;
    Linux) host_library=libgram_wallet.so ;;
esac
echo "Generating Wallet Engine C++ bindings with $(rustc --version)"
cargo rustc --manifest-path "$ADAPTER_DIR/Cargo.toml" \
    --target-dir "$BUILD_DIR/host" --locked --release --lib --crate-type cdylib
cargo run --manifest-path "$ENGINE_DIR/bindgen/cpp/bindgen/Cargo.toml" \
    --target-dir "$BUILD_DIR/bindgen" --locked -- \
    --library --out-dir "$BUILD_DIR/bindings" \
    "$BUILD_DIR/host/release/$host_library"

for generated in wallet_engine.hpp wallet_engine.cpp wallet_engine_scaffolding.hpp \
                 gram_wallet.hpp gram_wallet.cpp gram_wallet_scaffolding.hpp; do
    cp "$BUILD_DIR/bindings/$generated" "$INCLUDE_DIR/wallet-engine/$generated"
    chmod 0644 "$INCLUDE_DIR/wallet-engine/$generated"
done

echo "Wallet Engine C++ bindings: $INCLUDE_DIR/wallet-engine"
