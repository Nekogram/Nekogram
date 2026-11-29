#!/usr/bin/env bash

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"
tinylid_dir=${TINYLID_SOURCE_DIR:-"$SCRIPT_DIR/../tinylid"}
tinylid_dir=$(CDPATH= cd -- "$tinylid_dir" && pwd)
manifest="$tinylid_dir/Cargo.toml"
profile=release
features=c-api

if [ ! -f "$manifest" ]; then
  echo "error: tinylid Cargo.toml not found at $manifest" >&2
  echo "run git submodule update --init TMessagesProj/jni/tinylid, or set TINYLID_SOURCE_DIR" >&2
  exit 1
fi

rustup_toolchain=
if command -v rustup >/dev/null 2>&1; then
  rustup_toolchain=${TINYLID_RUST_TOOLCHAIN:-stable}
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

target_dir=${CARGO_TARGET_DIR:-"$tinylid_dir/target/android"}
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
append_rustflag "--remap-path-prefix=$tinylid_dir=/tinylid"
append_rustflag "--remap-path-prefix=$target_dir=/tinylid-target"
append_rustflag "--remap-path-prefix=$rust_sysroot=/rust-sysroot"
append_rustflag "-Cdebuginfo=0"
export CARGO_ENCODED_RUSTFLAGS
export CARGO_INCREMENTAL=0
export SOURCE_DATE_EPOCH=1
export TZ=UTC
export LC_ALL=C

objcopy="$NDK_TOOLCHAIN/bin/llvm-objcopy"
if [ ! -x "$objcopy" ]; then
  echo "error: llvm-objcopy not found at $objcopy (set ANDROID_NDK_HOME)" >&2
  exit 1
fi

echo "Building tinylid Android archives"
echo "  source:    $tinylid_dir"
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

  destination="$(abi_output_dir "$abi")/libtinylid.a"

  echo "Building $abi ($rust_target)"
  run_cargo rustc \
    --manifest-path "$manifest" \
    --locked \
    --profile "$profile" \
    --target "$rust_target" \
    --lib \
    --no-default-features \
    --features "$features" \
    --crate-type staticlib \
    -- \
    -C metadata=tinylid-staticlib

  artifact="$target_dir/$rust_target/$profile/libtinylid.a"
  if [ ! -f "$artifact" ]; then
    echo "error: Cargo did not emit $artifact" >&2
    exit 1
  fi

  mkdir -p "$(dirname "$destination")"
  temporary_archive=$(mktemp "$(dirname "$destination")/.libtinylid.a.XXXXXX")
  cp "$artifact" "$temporary_archive"
  chmod 0644 "$temporary_archive"
  # The no_std C API carries its own (empty) rust_eh_personality, and so does libtlottie.a: weak here, so the
  # linker keeps one instead of failing on a duplicate symbol.
  "$objcopy" --weaken-symbol=rust_eh_personality "$temporary_archive"
  mv -f "$temporary_archive" "$destination"
  temporary_archive=
  finalize_archive "$destination"

  bytes=$(wc -c < "$destination" | tr -d ' ')
  echo "Wrote $destination ($bytes bytes)"
done

echo "All tinylid Android archives are ready."
