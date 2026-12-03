#!/usr/bin/env bash
# The Nova JavaScript engine for HTML widgets (jni/twidget): nova-safe (the submodule jni/twidget/nova), a
# JavaScript engine in Rust whose engine crates forbid `unsafe`, as the static library of its C interface crate
# nova_embed_ffi, one per ABI, with the header. libtwidget.so links it when it is there (twidget.cmake) and runs a
# widget on it when the session asks for the "nova" engine; QuickJS stays the default.
#
#   ./build_nova.sh        (NOVA_SOURCE_DIR=<another checkout of nova-safe>, ABIS="arm64-v8a" for one ABI)
#
# All four ABIs. The 32-bit ones (armeabi-v7a, x86) are built with integer overflow checks: there a size computed
# from a script's number can pass 2^32, and a wrapped size must stop the engine (a panic the C interface catches),
# not go on as a small one.
#
# The checkout's rust-toolchain.toml picks the Rust toolchain (rustup); its Android targets must be installed.

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"
nova_dir=${NOVA_SOURCE_DIR:-"$SCRIPT_DIR/../twidget/nova"}
if [ ! -f "$nova_dir/nova_embed_ffi/Cargo.toml" ]; then
  echo "error: nova_embed_ffi not found in $nova_dir" >&2
  echo "set NOVA_SOURCE_DIR to a checkout of nova-safe" >&2
  exit 1
fi
nova_dir=$(CDPATH= cd -- "$nova_dir" && pwd)
profile=release

if ! command -v cargo >/dev/null 2>&1 || ! command -v rustup >/dev/null 2>&1; then
  echo "error: cargo and rustup are needed (the checkout's rust-toolchain.toml picks the toolchain)" >&2
  exit 1
fi

# Everything below runs in the checkout, where rustup resolves its pinned toolchain.
cd "$nova_dir"
RUSTC=$(rustup which rustc)
export RUSTC

rust_target_of() {
  case "$1" in
    arm64-v8a) echo aarch64-linux-android ;;
    armeabi-v7a) echo armv7-linux-androideabi ;;
    x86) echo i686-linux-android ;;
    x86_64) echo x86_64-linux-android ;;
    *) echo "error: unsupported ABI: $1" >&2; return 1 ;;
  esac
}

missing_targets=
installed_targets=$(rustup target list --installed)
for abi in $ABIS; do
  target=$(rust_target_of "$abi")
  if ! printf '%s\n' "$installed_targets" | grep -qx "$target"; then
    missing_targets="$missing_targets $target"
  fi
done
if [ -n "$missing_targets" ]; then
  echo "error: Rust Android targets are not installed:$missing_targets" >&2
  echo "install them with: (cd $nova_dir && rustup target add$missing_targets)" >&2
  exit 1
fi

target_dir=${CARGO_TARGET_DIR:-"$nova_dir/target/android"}
mkdir -p "$target_dir"
target_dir=$(CDPATH= cd -- "$target_dir" && pwd)
export CARGO_TARGET_DIR="$target_dir"

# rustc records source, dependency and sysroot paths in object files. Give every machine the same virtual paths
# so the archives do not depend on the checkout location or the user account (as build_rust_bundle.sh does).
rust_sysroot=$("$RUSTC" --print sysroot)
unset RUSTFLAGS
CARGO_ENCODED_RUSTFLAGS=
append_rustflag() {
  if [ -n "$CARGO_ENCODED_RUSTFLAGS" ]; then
    CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$(printf '\037')"
  fi
  CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$1"
}
append_rustflag "--remap-path-prefix=$nova_dir=/nova"
append_rustflag "--remap-path-prefix=$target_dir=/nova-target"
append_rustflag "--remap-path-prefix=$rust_sysroot=/rust-sysroot"
append_rustflag "-Cdebuginfo=0"
export CARGO_ENCODED_RUSTFLAGS
export CARGO_INCREMENTAL=0
export SOURCE_DATE_EPOCH=1
export TZ=UTC
export LC_ALL=C

# "nova_embed <version> (nova <commit>)", what a widget's engine names itself with.
commit=$(git rev-parse --short=12 HEAD 2>/dev/null || echo unknown)
if [ -n "$(git status --porcelain -- nova_vm nova_embed nova_embed_ffi small_string wtf8 regress nova_vm_derive Cargo.toml Cargo.lock 2>/dev/null)" ]; then
  commit="$commit-dirty"
fi
export NOVA_EMBED_COMMIT="$commit"

echo "Building Nova Android archives"
echo "  source:     $nova_dir ($commit)"
echo "  rustc:      $("$RUSTC" --version)"
echo "  profile:    $profile"
echo "  target dir: $target_dir"

temporary_archive=
cleanup() {
  if [ -n "$temporary_archive" ] && [ -f "$temporary_archive" ]; then
    unlink "$temporary_archive"
  fi
}
trap cleanup EXIT HUP INT TERM

for abi in $ABIS; do
  rust_target=$(rust_target_of "$abi")
  case "$abi" in
    armeabi-v7a|x86) overflow_checks=true ;;
    *) overflow_checks=false ;;
  esac

  destination="$(abi_output_dir "$abi")/libnova_embed_ffi.a"

  echo "Building $abi ($rust_target)"
  # `cargo rustc --crate-type staticlib`, not `cargo build`: the crate is an rlib too (its tests), and cargo applies
  # the profile's fat LTO only when the static library is the one output. Without it the archive is four times the
  # size and the engine slower.
  CARGO_PROFILE_RELEASE_OVERFLOW_CHECKS=$overflow_checks \
    cargo rustc --package nova_embed_ffi --lib --locked --profile "$profile" --target "$rust_target" --crate-type staticlib

  artifact="$target_dir/$rust_target/$profile/libnova_embed_ffi.a"
  if [ ! -f "$artifact" ]; then
    echo "error: Cargo did not emit $artifact" >&2
    exit 1
  fi

  mkdir -p "$(dirname "$destination")"
  temporary_archive=$(mktemp "$(dirname "$destination")/.libnova_embed_ffi.a.XXXXXX")
  cp "$artifact" "$temporary_archive"
  chmod 0644 "$temporary_archive"
  mv -f "$temporary_archive" "$destination"
  temporary_archive=
  # Rust's standard library comes with its debug info: without it the archive is a quarter of the size.
  finalize_archive "$destination"

  bytes=$(wc -c < "$destination" | tr -d ' ')
  echo "Wrote $destination ($bytes bytes)"
done

mkdir -p "$INCLUDE_DIR/nova"
cp "$nova_dir/nova_embed_ffi/include/nova_engine.h" "$INCLUDE_DIR/nova/nova_engine.h"
# NOVA_COMMIT has one line per ABI, "<abi> <commit>": a run may build some of the ABIs, and the others keep theirs.
record="$INCLUDE_DIR/nova/NOVA_COMMIT"
touch "$record"
for abi in $ABIS; do
  { grep -v "^$abi " "$record" || true; printf '%s %s\n' "$abi" "$commit"; } | sort > "$record.tmp"
  mv -f "$record.tmp" "$record"
done
echo "Wrote $INCLUDE_DIR/nova/nova_engine.h (nova $commit)"

echo "All Nova Android archives are ready."
