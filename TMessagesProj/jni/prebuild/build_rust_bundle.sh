#!/usr/bin/env bash
# Every Rust library of libtmessages (tlottie, tinyasr with tinylid in it, Wallet Engine through gram-wallet, the MTProto
# engine, the widgets' client share in twidget/client over the twidget and widget-sandbox submodules, the libprisma
# code highlighter) as one static archive per ABI, libtgrust.a: one copy of core / alloc / std under all of them, one
# toolchain (jni/rust-bundle/rust-toolchain.toml), LTO across the libraries.
#
#   ./build_rust_bundle.sh        (ABIS="arm64-v8a" for one ABI)
#
# It also copies the C headers CMake reads from prebuild/include (tinyasr's and tinylid's, the MTProto engine; tlottie's
# and libprisma's are read from their checkouts). The Wallet Engine C++ bindings come from build_wallet_engine.sh,
# needed only when Wallet Engine's API changes. The Android targets of the pinned toolchain must be installed
# (rustup target add).

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"
bundle_dir=$(CDPATH= cd -- "$SCRIPT_DIR/../rust-bundle" && pwd)
jni_dir=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
profile=release

for source in tlottie tinyasr wallet-engine gram-wallet mtproto-engine/crates/mtproto-ffi twidget/client \
    twidget/twidget/rust/crates/filters twidget/widget-sandbox/packages/rust/crates/gesture third_party/libprisma/rust; do
  if [ ! -f "$jni_dir/$source/Cargo.toml" ]; then
    echo "error: $source not found in $jni_dir (git submodule update --init)" >&2
    exit 1
  fi
done
if ! command -v cargo >/dev/null 2>&1 || ! command -v rustup >/dev/null 2>&1; then
  echo "error: cargo and rustup are needed (rust-bundle/rust-toolchain.toml picks the toolchain)" >&2
  exit 1
fi

# rustup resolves the bundle's pinned toolchain in its directory; the libraries' own rust-toolchain.toml files do
# not apply to path dependencies.
cd "$bundle_dir"
RUSTC=$(rustup which rustc)
export RUSTC
toolchain=$(rustup show active-toolchain | cut -d' ' -f1)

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
installed_targets=$(rustup target list --toolchain "$toolchain" --installed)
for abi in $ABIS; do
  target=$(rust_target_of "$abi")
  if ! printf '%s\n' "$installed_targets" | grep -qx "$target"; then
    missing_targets="$missing_targets $target"
  fi
done
if [ -n "$missing_targets" ]; then
  echo "error: Rust Android targets are not installed:$missing_targets" >&2
  echo "install them with: rustup target add --toolchain $toolchain$missing_targets" >&2
  exit 1
fi

target_dir=${CARGO_TARGET_DIR:-"$bundle_dir/target"}
mkdir -p "$target_dir"
target_dir=$(CDPATH= cd -- "$target_dir" && pwd)
export CARGO_TARGET_DIR="$target_dir"

objcopy="$NDK_TOOLCHAIN/bin/llvm-objcopy"
lld="$NDK_TOOLCHAIN/bin/ld.lld"
ar="$NDK_TOOLCHAIN/bin/llvm-ar"
for tool in "$objcopy" "$lld" "$ar"; do
  if [ ! -x "$tool" ]; then
    echo "error: $(basename "$tool") not found at $tool (set ANDROID_NDK_HOME)" >&2
    exit 1
  fi
done

rust_sysroot=$("$RUSTC" --print sysroot)
rust_cargo_home="${CARGO_HOME:-$HOME/.cargo}"
export CARGO_INCREMENTAL=0
export SOURCE_DATE_EPOCH=1
export TZ=UTC
export LC_ALL=C

echo "Building the Rust bundle Android archives"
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
  destination="$(abi_output_dir "$abi")/libtgrust.a"

  # Virtual paths in the objects, so the archives do not depend on the checkout location or the user account.
  # aes_armv8: the aes crate's ARMv8 Crypto Extensions (every arm64 Android device has them, and the crate checks
  # at run time); without it AES runs in software, about 15 times slower.
  unset RUSTFLAGS
  CARGO_ENCODED_RUSTFLAGS=
  append_rustflag() {
    if [ -n "$CARGO_ENCODED_RUSTFLAGS" ]; then
      CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$(printf '\037')"
    fi
    CARGO_ENCODED_RUSTFLAGS="$CARGO_ENCODED_RUSTFLAGS$1"
  }
  append_rustflag "--remap-path-prefix=$jni_dir=/jni"
  append_rustflag "--remap-path-prefix=$target_dir=/rust-bundle-target"
  append_rustflag "--remap-path-prefix=$rust_sysroot=/rust-sysroot"
  append_rustflag "--remap-path-prefix=$rust_cargo_home=/cargo-home"
  append_rustflag "-Cdebuginfo=0"
  # The Rust code keeps its unwind tables (.eh_frame): panics abort, so nothing unwinds through it, but crash reports
  # and profilers walk the stack with them. RUST_UNWIND_TABLES=no drops them (about 340 KB on arm64) at the cost
  # of stacks that stop at the first Rust frame.
  if [ "${RUST_UNWIND_TABLES:-yes}" = no ]; then
    append_rustflag "-Cforce-unwind-tables=no"
  fi
  if [ "$abi" = arm64-v8a ]; then
    append_rustflag "--cfg"
    append_rustflag "aes_armv8"
  fi
  if [ "$abi" = armeabi-v7a ]; then
    append_rustflag "-Ctarget-feature=+neon"
  fi
  export CARGO_ENCODED_RUSTFLAGS

  # Crates with C or assembly parts (cc-rs) use the NDK's clang for the ABI.
  case "$abi" in
    armeabi-v7a) clang_triple=armv7a-linux-androideabi ;;
    *) clang_triple=$rust_target ;;
  esac
  clang="$NDK_TOOLCHAIN/bin/${clang_triple}${API}-clang"
  target_env=$(printf '%s' "$rust_target" | tr '-' '_')
  target_key=$(printf '%s' "$rust_target" | tr '[:lower:]-' '[:upper:]_')
  export "CC_$target_env=$clang"
  export "CXX_$target_env=$clang++"
  export "AR_$target_env=$ar"
  export "CARGO_TARGET_${target_key}_LINKER=$clang"

  echo "Building $abi ($rust_target)"
  cargo build --lib --locked --profile "$profile" --target "$rust_target"

  artifact="$target_dir/$rust_target/$profile/libtgrust.a"
  if [ ! -f "$artifact" ]; then
    echo "error: Cargo did not emit $artifact" >&2
    exit 1
  fi

  # One pre-linked object with only the libraries' C APIs global: the standard library, the allocator shims and
  # compiler-builtins (which define libm names such as trunc) stay local to it and cannot bind to, or be bound
  # by, anything else in libtmessages.
  prelinked="$target_dir/$rust_target/$profile/tgrust.o"
  "$lld" -r --whole-archive "$artifact" -o "$prelinked"
  "$objcopy" --wildcard \
    --keep-global-symbol='tlottie_*' \
    --keep-global-symbol='tinyasr_*' \
    --keep-global-symbol='tinylid_*' \
    --keep-global-symbol='mt_*' \
    --keep-global-symbol='twc_*' \
    --keep-global-symbol='prisma_*' \
    --keep-global-symbol='uniffi_*' \
    --keep-global-symbol='UNIFFI_*' \
    --keep-global-symbol='ffi_wallet_*' \
    --keep-global-symbol='ffi_gram_*' \
    "$prelinked"
  # The precompiled standard library brings its unwind tables in its bitcode whatever the flag above says: drop
  # the section itself (nothing in the object refers to it).
  if [ "${RUST_UNWIND_TABLES:-yes}" = no ]; then
    "$objcopy" --remove-section=.eh_frame --remove-section=.rela.eh_frame "$prelinked"
  fi

  mkdir -p "$(dirname "$destination")"
  temporary_archive=$(mktemp "$(dirname "$destination")/.libtgrust.a.XXXXXX")
  unlink "$temporary_archive"
  "$ar" rcD "$temporary_archive" "$prelinked"
  chmod 0644 "$temporary_archive"
  mv -f "$temporary_archive" "$destination"
  temporary_archive=
  finalize_archive "$destination"

  bytes=$(wc -c < "$destination" | tr -d ' ')
  echo "Wrote $destination ($bytes bytes)"

  # The libraries' own archives of earlier builds are not linked any more.
  for old in libtlottie.a libtinyasr.a libtinylid.a libwallet_engine.a libmtproto_engine.a; do
    rm -f "$(abi_output_dir "$abi")/$old"
  done
done

# RUST_BUNDLE_COMMITS: per ABI, the toolchain and the commit of every library in its archive ("-dirty" with local
# changes). A run may build some of the ABIs, and the others keep their lines.
source_commit() {
  local commit
  commit=$(git -C "$jni_dir/$1" rev-parse --short=12 HEAD 2>/dev/null || echo unknown)
  if [ -n "$(git -C "$jni_dir/$1" status --porcelain --untracked-files=no 2>/dev/null)" ]; then
    commit="$commit-dirty"
  fi
  printf '%s' "$commit"
}
sources="rustc=$("$RUSTC" --version | cut -d' ' -f2)"
for source in tlottie tinyasr wallet-engine mtproto-engine twidget/twidget twidget/widget-sandbox \
    third_party/libprisma; do
  name=${source#twidget/}
  sources="$sources ${name#third_party/}=$(source_commit "$source")"
done
record="$INCLUDE_DIR/RUST_BUNDLE_COMMITS"
mkdir -p "$INCLUDE_DIR"
touch "$record"
for abi in $ABIS; do
  { grep -v "^$abi " "$record" || true; printf '%s %s\n' "$abi" "$sources"; } | sort > "$record.tmp"
  mv -f "$record.tmp" "$record"
done
echo "Wrote $record"

mkdir -p "$INCLUDE_DIR/tinyasr" "$INCLUDE_DIR/mtproto_engine"
cp "$jni_dir/tinyasr/include/tinyasr.h" "$INCLUDE_DIR/tinyasr/tinyasr.h"
cp "$jni_dir/tinyasr/include/tinylid.h" "$INCLUDE_DIR/tinyasr/tinylid.h"
cp "$jni_dir/mtproto-engine/crates/mtproto-ffi/include/mtproto_engine.h" "$INCLUDE_DIR/mtproto_engine/mtproto_engine.h"
chmod 0644 "$INCLUDE_DIR/tinyasr/tinyasr.h" "$INCLUDE_DIR/tinyasr/tinylid.h" "$INCLUDE_DIR/mtproto_engine/mtproto_engine.h"
echo "Wrote $INCLUDE_DIR/tinyasr/tinyasr.h, $INCLUDE_DIR/tinyasr/tinylid.h, $INCLUDE_DIR/mtproto_engine/mtproto_engine.h"

echo "All Rust bundle Android archives are ready."
