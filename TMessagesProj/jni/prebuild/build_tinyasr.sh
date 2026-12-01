#!/usr/bin/env bash

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"
tinyasr_dir=${TINYASR_SOURCE_DIR:-"$SCRIPT_DIR/../tinyasr"}
tinyasr_dir=$(CDPATH= cd -- "$tinyasr_dir" && pwd)
manifest="$tinyasr_dir/Cargo.toml"
profile=release
# c-api on top of the default std: without std (--no-default-features) the library has no threads at all, and
# tinyasr_set_threads / tinyasr_set_parallel_for do nothing (tinyasr_jni.c sets them for the big cores)
features=c-api

if [ ! -f "$manifest" ]; then
  echo "error: tinyasr Cargo.toml not found at $manifest" >&2
  echo "run git submodule update --init TMessagesProj/jni/tinyasr, or set TINYASR_SOURCE_DIR" >&2
  exit 1
fi

rustup_toolchain=
if command -v rustup >/dev/null 2>&1; then
  rustup_toolchain=${TINYASR_RUST_TOOLCHAIN:-stable}
fi

run_cargo() {
  if [ -n "$rustup_toolchain" ]; then
    rustup run "$rustup_toolchain" cargo "$@"
  else
    cargo "$@"
  fi
}

run_rustc() {
  if [ -n "$rustup_toolchain" ]; then
    rustup run "$rustup_toolchain" rustc "$@"
  else
    rustc "$@"
  fi
}

# Cargo otherwise resolves rustc through PATH. That can mix a rustup Cargo with
# a Homebrew/system rustc whose sysroot does not contain the checked targets.
if [ -n "$rustup_toolchain" ]; then
  RUSTC=$(rustup which --toolchain "$rustup_toolchain" rustc)
else
  RUSTC=$(command -v rustc)
fi
export RUSTC

if [ -n "$rustup_toolchain" ]; then
  missing_targets=
  for target in \
    aarch64-linux-android \
    armv7-linux-androideabi \
    i686-linux-android \
    x86_64-linux-android
  do
    if ! rustup target list --toolchain "$rustup_toolchain" --installed | grep -qx "$target"; then
      missing_targets="$missing_targets $target"
    fi
  done
  if [ -n "$missing_targets" ]; then
    echo "error: Rust Android targets are not installed:$missing_targets" >&2
    echo "install them with: rustup target add --toolchain $rustup_toolchain$missing_targets" >&2
    exit 1
  fi
fi

target_dir=${CARGO_TARGET_DIR:-"$tinyasr_dir/target/android"}
mkdir -p "$target_dir"
target_dir=$(CDPATH= cd -- "$target_dir" && pwd)
export CARGO_TARGET_DIR="$target_dir"

# rustc records source, dependency, sysroot, and OUT_DIR paths in object files.
# Give every machine the same virtual paths so those details do not make the
# resulting static archives depend on the checkout location or user account.
rust_sysroot=$(run_rustc --print sysroot)

# Do not inherit per-machine compiler flags. CARGO_ENCODED_RUSTFLAGS takes
# precedence over RUSTFLAGS and, unlike RUSTFLAGS, safely supports spaces in
# paths. Its separator is ASCII unit separator (0x1f).
unset RUSTFLAGS
CARGO_ENCODED_RUSTFLAGS=
append_rustflag() {
  if [ -n "$CARGO_ENCODED_RUSTFLAGS" ]; then
    CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$(printf '\037')"
  fi
  CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$1"
}
append_rustflag "--remap-path-prefix=$tinyasr_dir=/tinyasr"
append_rustflag "--remap-path-prefix=$target_dir=/tinyasr-target"
append_rustflag "--remap-path-prefix=$rust_sysroot=/rust-sysroot"
append_rustflag "-Cdebuginfo=0"
export CARGO_ENCODED_RUSTFLAGS
export CARGO_INCREMENTAL=0
export SOURCE_DATE_EPOCH=1
export TZ=UTC
export LC_ALL=C

objcopy="$NDK_TOOLCHAIN/bin/llvm-objcopy"
lld="$NDK_TOOLCHAIN/bin/ld.lld"
ar="$NDK_TOOLCHAIN/bin/llvm-ar"
for tool in "$objcopy" "$lld" "$ar"; do
  if [ ! -x "$tool" ]; then
    echo "error: $(basename "$tool") not found at $tool (set ANDROID_NDK_HOME)" >&2
    exit 1
  fi
done

echo "Building tinyasr Android archives"
echo "  source:    $tinyasr_dir"
echo "  rustc:     $(run_rustc --version)"
echo "  profile:   $profile"
echo "  features:  $features"
echo "  target dir: $target_dir"

temporary_archive=
cleanup() {
  if [ -n "$temporary_archive" ] && [ -f "$temporary_archive" ]; then
    unlink "$temporary_archive"
  fi
}
trap cleanup EXIT HUP INT TERM

for abi in $ABIS; do
  case "$abi" in
    arm64-v8a) rust_target=aarch64-linux-android ;;
    armeabi-v7a) rust_target=armv7-linux-androideabi ;;
    x86) rust_target=i686-linux-android ;;
    x86_64) rust_target=x86_64-linux-android ;;
    *) echo "error: unsupported ABI: $abi" >&2; exit 1 ;;
  esac

  destination="$(abi_output_dir "$abi")/libtinyasr.a"

  echo "Building $abi ($rust_target)"
  run_cargo rustc \
    --manifest-path "$manifest" \
    --locked \
    --profile "$profile" \
    --target "$rust_target" \
    --lib \
    --features "$features" \
    --crate-type staticlib \
    -- \
    -C metadata=tinyasr-staticlib

  artifact="$target_dir/$rust_target/$profile/libtinyasr.a"
  if [ ! -f "$artifact" ]; then
    echo "error: Cargo did not emit $artifact" >&2
    exit 1
  fi

  mkdir -p "$(dirname "$destination")"
  temporary_archive=$(mktemp "$(dirname "$destination")/.libtinyasr.a.XXXXXX")
  # Every Rust staticlib carries its own copy of core / alloc, and archives from the same rustc (libtinylid.a) name
  # their symbols the same → duplicate symbols. One pre-linked object instead, with only the C API (tinyasr_*) global:
  # the rest (rust_eh_personality too) is local to it and can't clash.
  prelinked="$target_dir/$rust_target/$profile/tinyasr.o"
  "$lld" -r --whole-archive "$artifact" -o "$prelinked"
  "$objcopy" --wildcard --keep-global-symbol='tinyasr_*' "$prelinked"
  unlink "$temporary_archive"
  "$ar" rcD "$temporary_archive" "$prelinked"
  chmod 0644 "$temporary_archive"
  mv -f "$temporary_archive" "$destination"
  temporary_archive=
  finalize_archive "$destination"

  bytes=$(wc -c < "$destination" | tr -d ' ')
  echo "Wrote $destination ($bytes bytes)"
done

mkdir -p "$INCLUDE_DIR/tinyasr"
cp "$tinyasr_dir/include/tinyasr.h" "$INCLUDE_DIR/tinyasr/tinyasr.h"
echo "Wrote $INCLUDE_DIR/tinyasr/tinyasr.h"

echo "All tinyasr Android archives are ready."
