#!/usr/bin/env bash
# Build static SQLite for Android.
#
# Expected layout:
#
#   jni/
#     third_party/
#       sqlite/          (git submodule, github.com/sqlite/sqlite at a release tag)
#     prebuild/
#       build_sqlite.sh
#
# Result:
#
#   jni/prebuild/include/sqlite/sqlite3.h
#   jni/prebuild/lib/arm64-v8a/libsqlite.a
#   jni/prebuild/lib/armeabi-v7a/libsqlite.a
#   jni/prebuild/lib/x86_64/libsqlite.a
#   jni/prebuild/lib/x86/libsqlite.a
#
# The submodule holds the canonical sources, which have no sqlite3.c. The
# amalgamation is generated first with SQLite's own build ("make sqlite3.c"),
# which needs only a host C compiler: autosetup builds its bundled jimsh when no
# suitable tclsh is installed. The generated sqlite3.c is then compiled for every
# ABI. build_sqlite/ is a temporary workspace, removed after a successful build.
#
# No SQLITE_* options are set: the library keeps SQLite's default configuration,
# as the in-tree build did. Runtime settings that differ between versions are
# pinned in SqliteWrapper.cpp, not here.
#
# Optional environment overrides:
#   SQLITE_SOURCE_DIR=/path/to/sqlite
#   HOST_CC=cc                      host compiler for the amalgamation step
#   ANDROID_NDK_HOME=/path/to/ndk
#   ANDROID_SDK_ROOT=/path/to/sdk
#   NDK_VERSION=27.2.12479018
#   API=21
#   ABIS="arm64-v8a armeabi-v7a x86_64 x86"
#   JOBS=16

set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/common.sh"

SQLITE_SRC="${SQLITE_SOURCE_DIR:-$SCRIPT_DIR/../third_party/sqlite}"
BUILD_DIR="$SCRIPT_DIR/build/sqlite"
AMALGAMATION_DIR="$BUILD_DIR/amalgamation"
GEN_DIR="$BUILD_DIR/cmake"
HEADER_OUT="$INCLUDE_DIR/sqlite"

require_ndk
require_cmake_ninja
require_command make

[ -f "$SQLITE_SRC/configure" ] && [ -f "$SQLITE_SRC/VERSION" ] || {
    echo "ERROR: SQLite sources not found at $SQLITE_SRC" >&2
    echo "       Run git submodule update --init TMessagesProj/jni/third_party/sqlite," >&2
    echo "       or set SQLITE_SOURCE_DIR." >&2
    exit 1
}
[ -f "$SQLITE_SRC/manifest" ] && [ -f "$SQLITE_SRC/manifest.uuid" ] || {
    echo "ERROR: $SQLITE_SRC has no manifest/manifest.uuid; SQLITE_SOURCE_ID would be wrong" >&2
    exit 1
}

SQLITE_VERSION="$(tr -d '[:space:]' < "$SQLITE_SRC/VERSION")"
HOST_CC="${HOST_CC:-cc}"
require_command "$HOST_CC"

rm -rf "$BUILD_DIR"
mkdir -p "$AMALGAMATION_DIR" "$GEN_DIR"

echo "==> Generating the SQLite $SQLITE_VERSION amalgamation"
(
    cd "$AMALGAMATION_DIR"
    # Host tools only: drop the Android/reproducibility flags from common.sh.
    env -u CFLAGS -u CXXFLAGS -u LDFLAGS CC="$HOST_CC" \
        "$SQLITE_SRC/configure" --disable-tcl > configure.log 2>&1 || {
        cat configure.log >&2
        exit 1
    }
    env -u CFLAGS -u CXXFLAGS -u LDFLAGS make sqlite3.c > make.log 2>&1 || {
        tail -50 make.log >&2
        exit 1
    }
)

for f in sqlite3.c sqlite3.h; do
    [ -f "$AMALGAMATION_DIR/$f" ] || {
        echo "ERROR: $f was not generated" >&2
        exit 1
    }
done

grep -q "^#define SQLITE_VERSION  *\"$SQLITE_VERSION\"" "$AMALGAMATION_DIR/sqlite3.h" || {
    echo "ERROR: generated sqlite3.h does not declare version $SQLITE_VERSION" >&2
    exit 1
}
echo "    $(grep '^#define SQLITE_SOURCE_ID' "$AMALGAMATION_DIR/sqlite3.h")"

cat > "$GEN_DIR/CMakeLists.txt" <<'CMAKE'
cmake_minimum_required(VERSION 3.18)

project(sqlite_static C)

add_library(sqlite STATIC ${SQLITE_AMALGAMATION}/sqlite3.c)

set_target_properties(sqlite PROPERTIES
    POSITION_INDEPENDENT_CODE ON
)

# The same definitions and options the in-tree sqlite target had. Most of the
# definitions mean nothing to SQLite; HAVE_STRCHRNUL=0 does (strchrnul is API 24).
target_compile_definitions(sqlite PRIVATE
    NULL=0
    SOCKLEN_T=socklen_t
    LOCALE_NOT_USED
    ANDROID_NDK
    DISABLE_IMPORTGL
    AVOID_TABLES
    ANDROID_TILE_BASED_DECODE
    HAVE_STRCHRNUL=0
    ANDROID_ARMV6_IDCT
    ANDROID
    _LARGEFILE_SOURCE=1
)

target_compile_options(sqlite PRIVATE
    -std=c11
    -w
    -ffunction-sections
    -fdata-sections
    -fvisibility=hidden
    -fno-strict-aliasing
    -Oz
)
CMAKE

for abi in $ABIS; do
    ABI_BUILD="$BUILD_DIR/$abi"
    ABI_OUT="$(abi_output_dir "$abi")"

    case "$abi" in
        arm64-v8a|armeabi-v7a|x86|x86_64) ;;
        *)
            echo "ERROR: unsupported ABI: $abi" >&2
            exit 1
            ;;
    esac

    echo
    echo "==> Building SQLite $SQLITE_VERSION for $abi (API=$API)"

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
        -DSQLITE_AMALGAMATION="$AMALGAMATION_DIR"

    "$CMAKE_BIN" --build "$ABI_BUILD" --parallel "$JOBS"

    [ -f "$ABI_BUILD/libsqlite.a" ] || {
        echo "ERROR: libsqlite.a was not produced for $abi" >&2
        exit 1
    }

    copy_archive "$ABI_BUILD/libsqlite.a" "$ABI_OUT/libsqlite.a"
    finalize_archive "$ABI_OUT/libsqlite.a"

    echo "==> $ABI_OUT/libsqlite.a"
done

mkdir -p "$HEADER_OUT"
cp "$AMALGAMATION_DIR/sqlite3.h" "$HEADER_OUT/sqlite3.h"
chmod 0644 "$HEADER_OUT/sqlite3.h"

rm -rf "$BUILD_DIR"

echo
echo "SQLite $SQLITE_VERSION static build completed."
echo "  $HEADER_OUT/sqlite3.h"
for abi in $ABIS; do
    echo "  $LIB_DIR/$abi/libsqlite.a"
done
