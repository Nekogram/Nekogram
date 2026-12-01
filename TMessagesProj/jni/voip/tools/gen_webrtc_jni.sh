#!/usr/bin/env bash
# Generates the jni_zero glue for the WebRTC Java SDK copy in TMessagesProj_Modules/webrtc/src/main/java/org/webrtc.
#
# Outputs:
#   TMessagesProj/jni/voip/webrtc_jni_generated/sdk/android/generated_*/X_jni.h (+ X_shared_jni.h)
#   TMessagesProj/jni/voip/webrtc_jni_generated/rtc_base/base_java_jni/Logging_jni.h
#       -> add TMessagesProj/jni/voip/webrtc_jni_generated as an include dir.
#   TMessagesProj/jni/voip/third_party/jni_zero/{generate_jni,system_jni,system_jni_unchecked_exceptions}/X_jni.h
#       -> resolved through the include dir that already makes "third_party/jni_zero/jni_zero.h" work.
#   TMessagesProj_Modules/webrtc/src/main/java/org/webrtc/**/XJni.java, org/jni_zero/XJni.java: the @NativeMethods proxies.
#   TMessagesProj_Modules/webrtc/src/main/java/org/jni_zero/GEN_JNI.java: every Java->native method of the app's jni_zero
#       classes; native symbols are Java_org_jni_1zero_GEN_1JNI_<pkg>_1<Class>_1<method>.
#
# Mode: per-file headers, no JNI multiplexing, no hashed names, safe pointers on and private @CalledByNative
# allowed (as jni_zero.gni does for generate_jni), the target lists and namespaces of webrtc's sdk/android/BUILD.gn, rtc_base/BUILD.gn and
# jni_zero's BUILD.gn. Generated Java has @javax.annotation.processing.Generated stripped (not in android.jar).
#
# Env (all optional): JNI_ZERO_DIR (chromium third_party/jni_zero matching the WebRTC revision; downloaded by
# default), ANDROID_JAR, JAVAP.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VOIP_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
PROJ_DIR="$(cd "$VOIP_DIR/../.." && pwd)"
JAVA_ROOT="$PROJ_DIR/../TMessagesProj_Modules/webrtc/src/main/java"
OUT_DIR="$VOIP_DIR/webrtc_jni_generated"
JNI_ZERO_OUT="$VOIP_DIR/third_party/jni_zero"

# jni_zero is Chromium's src/third_party/jni_zero at the chromium_revision the WebRTC submodule's DEPS pins; without
# JNI_ZERO_DIR it is downloaded once into a cache keyed by that revision.
if [ -z "${JNI_ZERO_DIR:-}" ]; then
  CHROMIUM_REVISION="$(sed -n "s/^ *'chromium_revision': '\([0-9a-f]*\)',.*/\1/p" "$VOIP_DIR/webrtc/DEPS" | head -1)"
  if [ -z "$CHROMIUM_REVISION" ]; then
    echo "chromium_revision not found in $VOIP_DIR/webrtc/DEPS, set JNI_ZERO_DIR" >&2
    exit 1
  fi
  JNI_ZERO_DIR="${XDG_CACHE_HOME:-$HOME/.cache}/telegram-jni-zero/$CHROMIUM_REVISION"
  if [ ! -f "$JNI_ZERO_DIR/jni_zero.py" ]; then
    mkdir -p "$JNI_ZERO_DIR"
    echo "downloading jni_zero at chromium $CHROMIUM_REVISION" >&2
    curl -sfL "https://chromium.googlesource.com/chromium/src/+archive/$CHROMIUM_REVISION/third_party/jni_zero.tar.gz" | tar -xz -C "$JNI_ZERO_DIR"
  fi
fi
if [ ! -f "$JNI_ZERO_DIR/jni_zero.py" ]; then
  echo "jni_zero not found at JNI_ZERO_DIR=$JNI_ZERO_DIR" >&2
  exit 1
fi

if [ -z "${ANDROID_JAR:-}" ]; then
  SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
  ANDROID_JAR="$(ls -d "$SDK_DIR"/platforms/android-*/android.jar 2>/dev/null | sort -t- -k2 -n | tail -1)"
fi
if [ ! -f "${ANDROID_JAR:-}" ]; then
  echo "android.jar not found, set ANDROID_JAR" >&2
  exit 1
fi
if [ -z "${JAVAP:-}" ]; then
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javap" ]; then
    JAVAP="$JAVA_HOME/bin/javap"
  else
    JAVAP="$(command -v javap)"
  fi
fi

PYTHON="${PYTHON:-python3}"
WORK="$(mktemp -d "${TMPDIR:-/tmp}/gen_webrtc_jni.XXXXXX")"
trap 'rm -rf "$WORK"' EXIT

JZ=("$PYTHON" "$JNI_ZERO_DIR/jni_zero.py")
INCLUDE_PREFIX="third_party/jni_zero/"
CATALOGS=()
GENERATED_JAVA="$WORK/java"
mkdir -p "$GENERATED_JAVA"

# from_source <out dir> <namespace or ""> <java files relative to JAVA_ROOT...>
from_source() {
  local out="$1" ns="$2"
  shift 2
  local name
  name="$(basename "$out")"
  rm -rf "$out"
  mkdir -p "$out"
  local catalogs_file="$WORK/$name.catalogs.json"
  "$PYTHON" -c 'import json,sys; print(json.dumps(sys.argv[1:]))' ${CATALOGS[@]+"${CATALOGS[@]}"} > "$catalogs_file"
  local args=(from-source
    --output-dir "$out"
    --enable-safe-pointers
    --allow-private-called-by-natives
    --include-path-prefix "$INCLUDE_PREFIX"
    --type-catalogs-file "$catalogs_file"
    --srcjar-path "$WORK/$name.srcjar"
    --placeholder-srcjar-path "$WORK/$name.placeholder.srcjar"
    --output-type-catalog "$WORK/$name.type_catalog.json")
  if [ -n "$ns" ]; then
    args+=("--namespace=$ns")
  fi
  local f base
  for f in "$@"; do
    base="$(basename "$f" .java)"
    args+=(--shared-header-name "${base}_shared_jni.h" --unshared-header-name "${base}_jni.h")
  done
  for f in "$@"; do
    args+=("--input-file=$JAVA_ROOT/$f")
  done
  "${JZ[@]}" "${args[@]}"
  CATALOGS+=("$WORK/$name.type_catalog.json")
  # Keep the proxies (XJni.java), drop the placeholder GEN_JNI: the real one comes from generate-final.
  # A target without @NativeMethods (only @CalledByNative) gives an empty srcjar.
  local entries
  entries="$("$PYTHON" -c 'import sys,zipfile; print("\n".join(zipfile.ZipFile(sys.argv[1]).namelist()))' "$WORK/$name.srcjar")"
  if printf '%s\n' "$entries" | grep -v '^org/jni_zero/GEN_JNI.java$' | grep -q .; then
    (cd "$GENERATED_JAVA" && unzip -o -q "$WORK/$name.srcjar" -x 'org/jni_zero/GEN_JNI.java')
  fi
}

# from_jar <out dir> <extra flag or ""> <classes...>
from_jar() {
  local out="$1" extra="$2"
  shift 2
  rm -rf "$out"
  mkdir -p "$out"
  local args=(from-jar --output-dir "$out" --include-path-prefix "$INCLUDE_PREFIX"
    --jar-file "$ANDROID_JAR" --javap "$JAVAP")
  if [ -n "$extra" ]; then
    args+=("$extra")
  fi
  local c base
  for c in "$@"; do
    base="$(basename "$c" .class)"
    base="${base//\$/__}"
    args+=(--shared-header-name "${base}_shared_jni.h" --unshared-header-name "${base}_jni.h")
  done
  for c in "$@"; do
    args+=("--input-file=$c")
  done
  "${JZ[@]}" "${args[@]}"
}

W=org/webrtc
SDK="$OUT_DIR/sdk/android"
rm -rf "$OUT_DIR"

# ---- jni_zero itself (third_party/jni_zero/BUILD.gn)
from_source "$JNI_ZERO_OUT/generate_jni" "" \
  org/jni_zero/CommonApis.java org/jni_zero/JniPtrImpl.java org/jni_zero/JniRawPtrImpl.java \
  org/jni_zero/JniUniquePtrImpl.java org/jni_zero/JniZero.java
from_jar "$JNI_ZERO_OUT/system_jni" "" \
  android/os/Process.class java/lang/Boolean.class java/lang/Integer.class java/lang/Float.class \
  java/lang/Double.class java/lang/Long.class java/lang/Object.class java/lang/Runnable.class \
  java/lang/Runtime.class java/lang/Throwable.class java/util/Arrays.class java/util/Collection.class \
  java/util/List.class java/util/Map.class
from_jar "$JNI_ZERO_OUT/system_jni_unchecked_exceptions" "--unchecked-exceptions" \
  java/lang/ClassLoader.class java/nio/ByteBuffer.class

# ---- rtc_base/BUILD.gn
from_source "$OUT_DIR/rtc_base/base_java_jni" "webrtc::jni" $W/Logging.java

# ---- sdk/android/BUILD.gn
from_jar "$SDK/generated_external_classes_jni" "" \
  java/lang/Integer.class java/lang/Double.class java/lang/Long.class java/lang/Iterable.class \
  java/util/Iterator.class java/lang/Boolean.class java/math/BigInteger.class java/util/Map.class \
  java/util/LinkedHashMap.class java/util/ArrayList.class java/lang/Enum.class

from_source "$SDK/generated_environment_jni" "webrtc::jni" $W/Environment.java
from_source "$SDK/generated_metrics_jni" "webrtc::jni" $W/Metrics.java
from_source "$SDK/generated_base_jni" "webrtc::jni" \
  $W/NetworkChangeDetector.java $W/NetworkMonitor.java $W/RefCounted.java $W/Histogram.java $W/JniCommon.java
from_source "$SDK/generated_video_jni" "webrtc::jni" \
  $W/EncodedImage.java $W/JavaI420Buffer.java $W/TimestampAligner.java $W/VideoCodecInfo.java \
  $W/VideoCodecStatus.java $W/VideoDecoder.java $W/VideoDecoderFactory.java $W/VideoDecoderFallback.java \
  $W/VideoEncoder.java $W/VideoEncoderFactory.java $W/VideoEncoderFallback.java $W/VideoFrame.java \
  $W/VideoSink.java $W/VideoTrack.java $W/YuvHelper.java $W/H264Utils.java $W/NV12Buffer.java \
  $W/NV21Buffer.java $W/NativeAndroidVideoTrackSource.java $W/NativeCapturerObserver.java \
  $W/VideoDecoderWrapper.java $W/VideoEncoderWrapper.java $W/WrappedNativeI420Buffer.java
from_source "$SDK/generated_video_egl_jni" "webrtc::jni" $W/EglBase10Impl.java
from_source "$SDK/generated_libvpx_vp8_jni" "webrtc::jni" $W/LibvpxVp8Decoder.java $W/LibvpxVp8Encoder.java
from_source "$SDK/generated_libvpx_vp9_jni" "webrtc::jni" $W/LibvpxVp9Decoder.java $W/LibvpxVp9Encoder.java
from_source "$SDK/generated_libaom_av1_encoder_jni" "webrtc::jni" $W/LibaomAv1Encoder.java
from_source "$SDK/generated_dav1d_jni" "webrtc::jni" $W/Dav1dDecoder.java
from_source "$SDK/generated_software_video_decoder_factory_jni" "webrtc::jni" $W/SoftwareVideoDecoderFactory.java
from_source "$SDK/generated_software_video_encoder_factory_jni" "webrtc::jni" $W/SoftwareVideoEncoderFactory.java
from_source "$SDK/generated_rtcerror_jni" "webrtc::jni" $W/RtcError.java
from_source "$SDK/generated_peerconnection_jni" "webrtc::jni" \
  $W/AddIceObserver.java $W/AudioTrack.java $W/CallSessionFileRotatingLogSink.java \
  $W/CandidatePairChangeEvent.java $W/CryptoOptions.java $W/DataChannel.java $W/DtlsFingerprint.java \
  $W/DtmfSender.java $W/IceCandidate.java $W/IceCandidateErrorEvent.java $W/MediaConstraints.java \
  $W/MediaSource.java $W/MediaStream.java $W/MediaStreamTrack.java $W/PeerConnection.java \
  $W/PeerConnectionFactory.java $W/RTCStats.java $W/RTCStatsCollectorCallback.java $W/RTCStatsReport.java \
  $W/RtcCertificatePem.java $W/RtpCapabilities.java $W/RtpParameters.java $W/RtpReceiver.java \
  $W/RtpSender.java $W/RtpTransceiver.java $W/SSLCertificateVerifier.java $W/SdpObserver.java \
  $W/SessionDescription.java $W/StatsObserver.java $W/StatsReport.java $W/TurnCustomizer.java
from_source "$SDK/generated_java_audio_jni" "webrtc::jni" $W/audio/JavaAudioDeviceModule.java
from_source "$SDK/generated_builtin_audio_codecs_jni" "webrtc::jni" \
  $W/BuiltinAudioDecoderFactoryFactory.java $W/BuiltinAudioEncoderFactoryFactory.java
from_source "$SDK/generated_native_api_jni" "webrtc::jni" \
  $W/ApplicationContextProvider.java $W/JniHelper.java $W/WebRtcClassLoader.java
from_source "$SDK/generated_logging_jni" "" $W/JNILogging.java
from_source "$SDK/generated_audio_device_module_base_jni" "webrtc::jni" $W/audio/WebRtcAudioManager.java
from_source "$SDK/generated_java_audio_device_module_native_jni" "webrtc::jni" \
  $W/audio/WebRtcAudioRecord.java $W/audio/WebRtcAudioTrack.java

# Every @NativeMethods interface needs its XJni.java to compile, also the ones no header above covers.
LEFT=()
while IFS= read -r f; do
  base="${f%.java}"
  if [ ! -f "$GENERATED_JAVA/${base}Jni.java" ]; then
    LEFT+=("$f")
  fi
done < <(cd "$JAVA_ROOT" && grep -rl --include='*.java' '@NativeMethods' org/webrtc org/jni_zero | grep -v '/NativeMethods.java$' | sort)
if [ ${#LEFT[@]} -gt 0 ]; then
  echo "no BUILD.gn target, headers not used by native code: ${LEFT[*]}"
  from_source "$WORK/unused_jni" "webrtc::jni" "${LEFT[@]}"
fi

# ---- GEN_JNI.java: the natives of all Java files above (generate_final_jni without registration).
(cd "$JAVA_ROOT" && find org/webrtc org/jni_zero -name '*.java' ! -name 'GEN_JNI.java' | sort \
  | sed "s|^|$JAVA_ROOT/|") > "$WORK/java_sources.txt"
# Proxies of the previous run must not be parsed as sources.
grep -v -f <(cd "$JAVA_ROOT" && grep -rl --include='*Jni.java' 'generated by //third_party/jni_zero/jni_zero.py' org \
  | sed "s|^|$JAVA_ROOT/|; s|$|\$|") "$WORK/java_sources.txt" > "$WORK/java_sources_clean.txt" || true
"$PYTHON" -c 'import json,sys; print(json.dumps([{"java_files": open(sys.argv[1]).read().split()}]))' \
  "$WORK/java_sources_clean.txt" > "$WORK/java_sources.json"
"${JZ[@]}" generate-final \
  --srcjar-path "$WORK/final.srcjar" \
  --java-sources-file "$WORK/java_sources.json" \
  --enable-safe-pointers \
  --include-path-prefix "$INCLUDE_PREFIX"
(cd "$GENERATED_JAVA" && unzip -o -q "$WORK/final.srcjar" 'org/jni_zero/GEN_JNI.java')

# ---- Install the Java side: replace proxies of the previous run.
(cd "$JAVA_ROOT" && grep -rl --include='*.java' 'generated by //third_party/jni_zero/jni_zero.py' org/webrtc org/jni_zero \
  | xargs rm -f) || true
(cd "$GENERATED_JAVA" && find . -name '*.java' | sort) | while IFS= read -r f; do
  f="${f#./}"
  mkdir -p "$JAVA_ROOT/$(dirname "$f")"
  # @Generated lives in java.compiler, which the Android compile classpath does not have.
  sed -e '/^import javax\.annotation\.processing\.Generated;$/d' -e '/^@Generated("JNI Zero")$/d' \
    "$GENERATED_JAVA/$f" > "$JAVA_ROOT/$f"
done

echo "headers: $OUT_DIR, $JNI_ZERO_OUT/{generate_jni,system_jni,system_jni_unchecked_exceptions}"
echo "java: $(find "$GENERATED_JAVA" -name '*.java' | wc -l | tr -d ' ') files into $JAVA_ROOT"
