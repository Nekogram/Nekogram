#!/usr/bin/env bash
# Build static libopus for Android.
#
# Expected layout:
#
#   jni/
#     third_party/
#       xiph/
#         opus/
#     prebuild/
#       build_opus.sh
#
# Result:
#
#   jni/prebuild/lib/arm64-v8a/libopus.a
#   jni/prebuild/lib/armeabi-v7a/libopus.a
#   jni/prebuild/lib/x86_64/libopus.a
#   jni/prebuild/lib/x86/libopus.a
#
# build_opus/ is used as temporary workspace and is removed after a successful
# build. Sources are never copied.
#
# Float build with DRED (Deep REDundancy) for calls: libopus rejects DRED in a
# fixed-point build. The neural weights stay out of the library
# (USE_WEIGHTS_FILE, about 2 MB): the app loads the blob at call start and hands
# it to tgcalls (Opus DRED in tgcalls). Without the blob libopus behaves as a
# plain float 1.6.1 build: no DRED, no neural concealment.
#
# The models' sources (dnn/*_data.c/h) are not in opus's git tree: like opus's
# autogen.sh, this script downloads the model archive autogen.sh pins (sha256
# checked) into prebuild/build/opus-model/, never into the source tree. The
# release tarball ships the same files.
#
# Why an explicit source list instead of opus's own CMake:
# opus's CMake defines OPUS_ARM_MAY_HAVE_NEON / OPUS_ARM_PRESUME_NEON, which
# make the code reference celt_pitch_xcorr_neon -- a symbol provided only by
# celt/arm/celt_pitch_xcorr_arm.s. Instead, this build enables only the NEON
# intrinsic sources/macros, avoiding the asm-only symbol while still retaining
# NEON acceleration. x86 builds use the plain C paths.
#
# Optional environment overrides:
#   OPUS_SOURCE_DIR=/path/to/opus
#   ANDROID_NDK_HOME=/path/to/ndk
#   ANDROID_SDK_ROOT=/path/to/sdk
#   NDK_VERSION=27.2.12479018
#   API=21
#   ABIS="arm64-v8a armeabi-v7a x86_64 x86"
#   JOBS=16

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"

OPUS_SRC="${OPUS_SOURCE_DIR:-$SCRIPT_DIR/../third_party/xiph/opus}"
BUILD_DIR="$SCRIPT_DIR/build/opus"
GEN_DIR="$BUILD_DIR/cmake"

require_ndk
require_cmake_ninja
require_command awk
require_command curl
require_command shasum
require_command tar

# Extract a make-style:
#
#   VAR = a \
#         b \
#         c
#
# list from one of Opus's *.mk files.
mkvar() {
    awk -v v="$2" '
        $0 ~ "^"v"[ \t]*=" {
            f=1
            sub("^"v"[ \t]*=[ \t]*","")
        }
        f {
            cont = sub(/\\[ \t]*$/,"")
            gsub(/^[ \t]+|[ \t]+$/,"")
            if ($0 != "") print $0
            if (!cont) exit
        }
    ' "$1"
}

# Convert newline-separated relative source paths into a semicolon-separated
# list of absolute paths suitable for passing to CMake.
# Generated model sources (*_data.c) come from the model archive instead.
to_cmake_list() {
    local out="" f
    while IFS= read -r f; do
        [ -z "$f" ] && continue
        case "$f" in
            dnn/*_data.c) out="$out;$MODEL_DIR/$f" ;;
            *) out="$out;$OPUS_SRC/$f" ;;
        esac
    done
    echo "${out#;}"
}

OPUS_MK="$OPUS_SRC/opus_sources.mk"
CELT_MK="$OPUS_SRC/celt_sources.mk"
SILK_MK="$OPUS_SRC/silk_sources.mk"
LPCNET_MK="$OPUS_SRC/lpcnet_sources.mk"

for m in "$OPUS_MK" "$CELT_MK" "$SILK_MK" "$LPCNET_MK"; do
    [ -f "$m" ] || {
        echo "ERROR: missing $m" >&2
        echo "       Set OPUS_SOURCE_DIR if the source tree is elsewhere." >&2
        exit 1
    }
done

# The model archive opus's autogen.sh pins for this source tree.
MODEL_SHA="$(sed -n 's/^dnn\/download_model.sh "\([0-9a-f]*\)".*/\1/p' "$OPUS_SRC/autogen.sh")"
[ -n "$MODEL_SHA" ] || { echo "ERROR: no model hash in $OPUS_SRC/autogen.sh" >&2; exit 1; }
MODEL_DIR="$SCRIPT_DIR/build/opus-model/$MODEL_SHA"
if [ ! -f "$MODEL_DIR/dnn/dred_rdovae_enc_data.c" ]; then
    mkdir -p "$MODEL_DIR"
    MODEL_TAR="$MODEL_DIR/opus_data-$MODEL_SHA.tar.gz"
    curl -fsSL -o "$MODEL_TAR" "https://media.xiph.org/opus/models/opus_data-$MODEL_SHA.tar.gz"
    [ "$(shasum -a 256 "$MODEL_TAR" | awk '{print $1}')" = "$MODEL_SHA" ] || {
        echo "ERROR: checksum mismatch for $MODEL_TAR" >&2
        rm -f "$MODEL_TAR"
        exit 1
    }
    # extracted aside and moved in whole, so an interrupted run leaves no half model behind
    rm -rf "$MODEL_DIR/extract"
    mkdir -p "$MODEL_DIR/extract"
    tar -xzf "$MODEL_TAR" -C "$MODEL_DIR/extract"
    rm -rf "$MODEL_DIR/dnn"
    mv "$MODEL_DIR/extract/dnn" "$MODEL_DIR/dnn"
    rm -rf "$MODEL_DIR/extract"
fi

BASE_LIST="$({
    mkvar "$OPUS_MK" OPUS_SOURCES
    mkvar "$OPUS_MK" OPUS_SOURCES_FLOAT
    mkvar "$CELT_MK" CELT_SOURCES
    mkvar "$SILK_MK" SILK_SOURCES
    mkvar "$SILK_MK" SILK_SOURCES_FLOAT
    mkvar "$LPCNET_MK" DEEP_PLC_SOURCES
    mkvar "$LPCNET_MK" DRED_SOURCES
} | to_cmake_list)"

NEON_LIST="$({
    mkvar "$CELT_MK" CELT_SOURCES_ARM_NEON_INTR
    mkvar "$SILK_MK" SILK_SOURCES_ARM_NEON_INTR
    mkvar "$LPCNET_MK" DNN_SOURCES_NEON
} | to_cmake_list)"

INCLUDES="$OPUS_SRC;$OPUS_SRC/include;$OPUS_SRC/celt;$OPUS_SRC/silk;$OPUS_SRC/silk/float;$OPUS_SRC/dnn;$MODEL_DIR/dnn"

BASE_DEFS="OPUS_BUILD;USE_ALLOCA;restrict=;LOCALE_NOT_USED;HAVE_LRINT;HAVE_LRINTF;ENABLE_DEEP_PLC;ENABLE_DRED;USE_WEIGHTS_FILE;DISABLE_DEBUG_FLOAT"

# Enable only intrinsic NEON support: no plain NEON macros, no RTCD and no
# hand-written ARM assembly dependency.
NEON_DEFS="OPUS_ARM_MAY_HAVE_NEON_INTR;OPUS_ARM_PRESUME_NEON_INTR"

rm -rf "$BUILD_DIR"
mkdir -p "$GEN_DIR"

cat > "$GEN_DIR/CMakeLists.txt" <<'CMAKE'
cmake_minimum_required(VERSION 3.18)

project(opus_static C)

add_library(opus STATIC ${OPUS_SOURCES})

set_target_properties(opus PROPERTIES
    POSITION_INDEPENDENT_CODE ON
)

target_compile_definitions(opus PRIVATE
    ${OPUS_DEFS}
)

target_include_directories(opus PRIVATE
    ${OPUS_INCLUDES}
)

target_compile_options(opus PRIVATE
    -std=c11
    -O2
    -g0
    -funroll-loops
    -fno-strict-aliasing
    -fno-math-errno
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
    -w
)
CMAKE

for abi in $ABIS; do
    ABI_BUILD="$BUILD_DIR/$abi"
    ABI_OUT="$(abi_output_dir "$abi")"

    srcs="$BASE_LIST"
    defs="$BASE_DEFS"
    extra=()

    case "$abi" in
        arm64-v8a)
            srcs="$BASE_LIST;$NEON_LIST"
            defs="$BASE_DEFS;$NEON_DEFS"
            ;;
        armeabi-v7a)
            srcs="$BASE_LIST;$NEON_LIST"
            defs="$BASE_DEFS;$NEON_DEFS"
            extra+=(-DANDROID_ARM_NEON=ON)
            ;;
        x86|x86_64)
            ;;
        *)
            echo "ERROR: unsupported ABI: $abi" >&2
            exit 1
            ;;
    esac

    echo
    echo "==> Building Opus for $abi (API=$API)"

    "$CMAKE_BIN" \
        -S "$GEN_DIR" \
        -B "$ABI_BUILD" \
        -G Ninja \
        -DCMAKE_MAKE_PROGRAM="$NINJA_BIN" \
        -DCMAKE_TOOLCHAIN_FILE="$TOOLCHAIN_FILE" \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_C_FLAGS="$CMAKE_REPRO_C_FLAGS" \
        -DANDROID_ABI="$abi" \
        -DANDROID_PLATFORM="android-$API" \
        ${extra[@]+"${extra[@]}"} \
        -DOPUS_SOURCES="$srcs" \
        -DOPUS_DEFS="$defs" \
        -DOPUS_INCLUDES="$INCLUDES"

    "$CMAKE_BIN" --build "$ABI_BUILD" --parallel "$JOBS"

    [ -f "$ABI_BUILD/libopus.a" ] || {
        echo "ERROR: libopus.a was not produced for $abi" >&2
        exit 1
    }

    copy_archive "$ABI_BUILD/libopus.a" "$ABI_OUT/libopus.a"
    finalize_archive "$ABI_OUT/libopus.a"

    echo "==> $ABI_OUT/libopus.a"
done

rm -rf "$BUILD_DIR"

echo
echo "Opus static build completed."
for abi in $ABIS; do
    echo "  $LIB_DIR/$abi/libopus.a"
done
