cmake_minimum_required(VERSION 3.6.0)

# This file is included into jni/CMakeLists.txt, so it shares that directory's CMAKE_CXX_FLAGS, which apply to every
# target there: flags for the voip targets only go in their target_compile_options, never in CMAKE_*_FLAGS.
# The voip targets get C++20 from their CXX_STANDARD (end of file).
# WebRTC and tgcalls C++ are compiled without LTO, which would make the link much longer; their C files are in LTO.
set(VOIP_NO_LTO $<$<COMPILE_LANGUAGE:CXX>:-fno-lto>)

include(${CMAKE_CURRENT_LIST_DIR}/webrtc_sources.cmake)

# WebRTC includes its dependencies at their Chromium checkout paths (third_party/opus/src/include/opus.h, ...):
# map those paths onto the app's own copies instead of patching the sources
set(WEBRTC_SHIMS ${CMAKE_BINARY_DIR}/webrtc_shims/third_party)
file(MAKE_DIRECTORY ${WEBRTC_SHIMS}/opus ${WEBRTC_SHIMS}/libvpx/source ${WEBRTC_SHIMS}/openh264 ${WEBRTC_SHIMS}/libyuv ${WEBRTC_SHIMS}/dav1d ${WEBRTC_SHIMS}/sframe)
foreach(shim
        "opus/src|third_party/xiph/opus"
        "libvpx/source/libvpx|third_party/libvpx"
        "openh264/src|third_party/openh264"
        "dav1d/libdav1d|third_party/dav1d"
        "libsrtp|third_party/libsrtp"
        "sframe/src|third_party/sframe"
        "pffft|third_party/pffft"
        "rnnoise|third_party/rnnoise"
        "jni_zero|voip/third_party/jni_zero"
        "crc32c|voip/third_party/crc32c")
    string(REPLACE "|" ";" shim_parts ${shim})
    list(GET shim_parts 0 shim_link)
    list(GET shim_parts 1 shim_target)
    if (NOT EXISTS ${WEBRTC_SHIMS}/${shim_link})
        file(CREATE_LINK ${CMAKE_HOME_DIRECTORY}/${shim_target} ${WEBRTC_SHIMS}/${shim_link} SYMBOLIC)
    endif()
endforeach()

#openh264 (prebuilt static library)
add_library(openh264 STATIC IMPORTED)
set_target_properties(openh264 PROPERTIES
        IMPORTED_LOCATION ${CMAKE_HOME_DIRECTORY}/prebuild/lib/${ANDROID_ABI}/libopenh264.a)

#rnnoise
add_library(rnnoise STATIC
        voip/rnnoise/src/celt_lpc.c
        voip/rnnoise/src/denoise.c
        voip/rnnoise/src/kiss_fft.c
        voip/rnnoise/src/pitch.c
        voip/rnnoise/src/rnn_data.c
        voip/rnnoise/src/rnn_reader.c
        voip/rnnoise/src/rnn_reader.c
        voip/rnnoise/src/rnn.c)
target_compile_options(rnnoise PRIVATE
        -Wall -finline-functions -fno-strict-aliasing -frtti -Wno-unknown-pragmas -funroll-loops -fexceptions -fno-math-errno)
set_target_properties(rnnoise PROPERTIES
        ANDROID_ARM_MODE arm)
target_compile_definitions(rnnoise PRIVATE
        HAVE_PTHREAD __STDC_LIMIT_MACROS BSD=1 USE_KISS_FFT NULL=0 SOCKLEN_T=socklen_t LOCALE_NOT_USED _LARGEFILE_SOURCE=1 _FILE_OFFSET_BITS=64 restrict= __EMX__ OPUS_BUILD USE_ALLOCA HAVE_LRINT HAVE_LRINTF
        _celt_autocorr=rnnoise__celt_autocorr
        celt_fir=rnnoise_celt_fir
        celt_iir=rnnoise_celt_iir
        _celt_lpc=rnnoise__celt_lpc
        celt_pitch_xcorr=rnnoise_celt_pitch_xcorr
        compute_band_corr=rnnoise_compute_band_corr
        compute_band_energy=rnnoise_compute_band_energy
        compute_dense=rnnoise_compute_dense
        compute_gru=rnnoise_compute_gru
        compute_rnn=rnnoise_compute_rnn
        interp_band_gain=rnnoise_interp_band_gain
        opus_fft_alloc=rnnoise_opus_fft_alloc
        opus_fft_alloc_arch_c=rnnoise_opus_fft_alloc_arch_c
        opus_fft_alloc_twiddles=rnnoise_opus_fft_alloc_twiddles
        opus_fft_c=rnnoise_opus_fft_c
        opus_fft_free=rnnoise_opus_fft_free
        opus_fft_free_arch_c=rnnoise_opus_fft_free_arch_c
        opus_fft_impl=rnnoise_opus_fft_impl
        opus_ifft_c=rnnoise_opus_ifft_c
        pitch_downsample=rnnoise_pitch_downsample
        pitch_filter=rnnoise_pitch_filter
        pitch_search=rnnoise_pitch_search
        remove_doubling=rnnoise_remove_doubling)
target_compile_definitions(rnnoise PUBLIC
        WEBRTC_HAVE_DCSCTP RTC_DISABLE_TRACE_EVENTS WEBRTC_OPUS_SUPPORT_120MS_PTIME=1 BWE_TEST_LOGGING_COMPILE_TIME_ENABLE=0 ABSL_ALLOCATOR_NOTHROW=1 RTC_ENABLE_VP9 RTC_ENABLE_H265 WEBRTC_POSIX WEBRTC_LINUX WEBRTC_ANDROID WEBRTC_USE_H264 NDEBUG WEBRTC_HAVE_SCTP WEBRTC_APM_DEBUG_DUMP=0 WEBRTC_OPUS_VARIABLE_COMPLEXITY=0 HAVE_NETINET_IN_H)
target_include_directories(rnnoise PUBLIC
        voip/rnnoise/include)

#libsrtp (chromium/deps/libsrtp cd5d177, the revision WebRTC M159 pins)
add_library(srtp STATIC
        third_party/libsrtp/crypto/cipher/aes_gcm_ossl.c
        third_party/libsrtp/crypto/cipher/aes_icm_ossl.c
        third_party/libsrtp/crypto/cipher/cipher.c
        third_party/libsrtp/crypto/cipher/cipher_test_cases.c
        third_party/libsrtp/crypto/cipher/null_cipher.c
        third_party/libsrtp/crypto/hash/auth.c
        third_party/libsrtp/crypto/hash/auth_test_cases.c
        third_party/libsrtp/crypto/hash/hmac_ossl.c
        third_party/libsrtp/crypto/hash/null_auth.c
        third_party/libsrtp/crypto/kernel/alloc.c
        third_party/libsrtp/crypto/kernel/crypto_kernel.c
        third_party/libsrtp/crypto/kernel/err.c
        third_party/libsrtp/crypto/kernel/key.c
        third_party/libsrtp/crypto/math/datatypes.c
        third_party/libsrtp/crypto/replay/rdb.c
        third_party/libsrtp/crypto/replay/rdbx.c
        third_party/libsrtp/srtp/srtp.c)
target_compile_definitions(srtp PRIVATE
        PACKAGE_VERSION="2.6.0" PACKAGE_STRING="libsrtp2 2.6.0" HAVE_CONFIG_H OPENSSL GCM
        HAVE_STDLIB_H HAVE_STRING_H HAVE_STDINT_H HAVE_INTTYPES_H HAVE_INT16_T HAVE_INT32_T HAVE_INT8_T
        HAVE_UINT16_T HAVE_UINT32_T HAVE_UINT64_T HAVE_UINT8_T HAVE_ARPA_INET_H HAVE_NETINET_IN_H HAVE_SYS_TYPES_H HAVE_UNISTD_H)
target_compile_definitions(srtp PUBLIC LIBSRTP_HAVE_CRYPTEX)
target_include_directories(srtp PUBLIC
        third_party/libsrtp
        third_party/libsrtp/config
        third_party/libsrtp/include
        third_party/libsrtp/crypto/include)
target_include_directories(srtp PRIVATE third_party/boringssl/include)

#sframe (the cisco/sframe submodule at the revision WebRTC M159 pins; WebRTC's RtpSender/RtpReceiver link it).
#Its headers include <namespace.h>, which its own CMake generates from cmake/namespace.h.in (Chromium ships one
#with the same content); WebRTC reaches the headers at third_party/sframe/src/include (the shim above).
set(SFRAME_CXX_NAMESPACE sframe)
configure_file(${CMAKE_HOME_DIRECTORY}/third_party/sframe/cmake/namespace.h.in ${CMAKE_BINARY_DIR}/sframe_generated/namespace.h @ONLY)
add_library(sframe STATIC
        third_party/sframe/src/crypto.cpp
        third_party/sframe/src/crypto_boringssl.cpp
        third_party/sframe/src/header.cpp
        third_party/sframe/src/result.cpp
        third_party/sframe/src/sframe.cpp)
set_target_properties(sframe PROPERTIES CXX_STANDARD 20 CXX_STANDARD_REQUIRED ON)
target_compile_options(sframe PRIVATE ${VOIP_NO_LTO})
target_compile_definitions(sframe PRIVATE BORINGSSL)
target_include_directories(sframe PUBLIC ${CMAKE_BINARY_DIR}/sframe_generated third_party/sframe/include)
target_include_directories(sframe PRIVATE third_party/boringssl/include)

#tgcalls_tp
add_library(tgcalls_tp STATIC
        third_party/rnnoise/src/rnn_vad_weights.cc
        third_party/pffft/src/fftpack.c
        third_party/pffft/src/pffft.c
)
target_compile_options(tgcalls_tp PRIVATE
        -finline-functions -ffast-math ${VOIP_NO_LTO})
set_target_properties(tgcalls_tp PROPERTIES
        ANDROID_ARM_MODE arm)
target_compile_definitions(tgcalls_tp PUBLIC
        WEBRTC_HAVE_DCSCTP RTC_DISABLE_TRACE_EVENTS WEBRTC_OPUS_SUPPORT_120MS_PTIME=1 BWE_TEST_LOGGING_COMPILE_TIME_ENABLE=0 ABSL_ALLOCATOR_NOTHROW=1 HAVE_PTHREAD RTC_ENABLE_VP9 RTC_ENABLE_H265 WEBRTC_POSIX WEBRTC_LINUX WEBRTC_ANDROID WEBRTC_USE_H264 NDEBUG WEBRTC_HAVE_SCTP WEBRTC_APM_DEBUG_DUMP=0 WEBRTC_OPUS_VARIABLE_COMPLEXITY=0 HAVE_NETINET_IN_H HAVE_WEBRTC_VIDEO __ANDROID__ TGVOIP_NO_DSP)
target_include_directories(tgcalls_tp PUBLIC
        ./
        voip
        third_party/absl
        third_party
)
target_link_libraries(tgcalls_tp PUBLIC srtp)

#tgcalls+webrtc
add_library(tgcalls STATIC
        voip/webrtc/net/dcsctp/packet/crc32c.cc
        voip/third_party/crc32c/src/crc32c_portable.cc
        voip/third_party/crc32c/src/crc32c.cc
        voip/third_party/jni_zero/common_apis.cc
        voip/third_party/jni_zero/default_conversions.cc
        voip/third_party/jni_zero/java_refs.cc
        voip/third_party/jni_zero/jni_zero.cc
        voip/third_party/jni_zero/logging.cc
        ${TGCALLS_SOURCES}
        ${WEBRTC_SOURCES}
)
target_compile_options(tgcalls PRIVATE
        -Wall -finline-functions -ffast-math ${VOIP_NO_LTO})
set_target_properties(tgcalls PROPERTIES
        ANDROID_ARM_MODE arm)
target_compile_definitions(tgcalls PUBLIC
        WEBRTC_HAVE_DCSCTP RTC_DISABLE_TRACE_EVENTS WEBRTC_OPUS_SUPPORT_120MS_PTIME=1 BWE_TEST_LOGGING_COMPILE_TIME_ENABLE=0 ABSL_ALLOCATOR_NOTHROW=1 WEBRTC_NS_FLOAT WEBRTC_WITHOUT_RUST WEBRTC_INCLUDE_INTERNAL_AUDIO_DEVICE HAVE_PTHREAD RTC_ENABLE_VP9 RTC_ENABLE_H265 WEBRTC_POSIX WEBRTC_LINUX WEBRTC_ANDROID WEBRTC_USE_H264 NDEBUG WEBRTC_HAVE_SCTP WEBRTC_APM_DEBUG_DUMP=0 WEBRTC_OPUS_VARIABLE_COMPLEXITY=0 HAVE_NETINET_IN_H HAVE_WEBRTC_VIDEO)
# Opus DRED (tgcalls group/GroupOpusDred.h): the WebRTC fork's DRED patch and libopus built with DRED
# (prebuild/build_opus.sh); a call still gets DRED only with the weights blob the app passes.
target_compile_definitions(tgcalls PRIVATE TGCALLS_ENABLE_OPUS_DRED=1)
# AV1 is received (MediaCodec where the device decodes it in hardware, else dav1d) and never sent: no SVT-AV1 here.
# voipandroid does not link tgcalls and needs the same flags: its AndroidInterface has to override the AV1 factories in
# every build that has them.
set(TGCALLS_AV1_DEFINITIONS TGCALLS_ENABLE_AV1=1 TGCALLS_AV1_DECODE_ONLY=1)
target_compile_definitions(tgcalls PRIVATE ${TGCALLS_AV1_DEFINITIONS})
target_include_directories(tgcalls PUBLIC
        ./
        voip
        tgcalls
        tgcalls/tgcalls
        third_party/boringssl/include
        openssl/include
        voip/rnnoise/include
        voip/webrtc
        third_party/absl
        third_party/xiph/opus/include
        third_party/xiph/opus/silk
        third_party/xiph/opus/silk/float
        third_party/xiph/opus/celt
        third_party/xiph/opus
        third_party/libyuv/include
        third_party
        prebuild/include/${ANDROID_ABI}
        third_party/ffmpeg
        third_party/libvpx
        third_party/dav1d/include
        voip/third_party/crc32c/src/include
        voip/third_party/jni_zero
        voip/webrtc_jni_generated
        voip/webrtc_generated
        ${CMAKE_BINARY_DIR}/webrtc_shims)

if (${ANDROID_ABI} STREQUAL "armeabi-v7a")
    target_sources(tgcalls PRIVATE
            voip/webrtc/common_audio/signal_processing/filter_ar_fast_q12_armv7.S)
    target_compile_definitions(tgcalls PUBLIC
            WEBRTC_ARCH_ARM WEBRTC_ARCH_ARM_V7 WEBRTC_HAS_NEON)
elseif(${ANDROID_ABI} STREQUAL "arm64-v8a")
    target_sources(tgcalls PRIVATE
            voip/webrtc/common_audio/signal_processing/filter_ar_fast_q12.c)
    target_compile_definitions(tgcalls PUBLIC
            WEBRTC_ARCH_ARM64 WEBRTC_HAS_NEON)
else()
    target_sources(tgcalls PRIVATE
            voip/webrtc/common_audio/signal_processing/filter_ar_fast_q12.c)
    # WEBRTC_ENABLE_AVX2 lets rtc_base/cpu_info detect AVX2, so the *_avx2 files below are picked at run time
    target_compile_definitions(tgcalls PUBLIC
            HAVE_SSE2 WEBRTC_ENABLE_AVX2)
endif()

if (${ANDROID_ABI} STREQUAL "armeabi-v7a" OR ${ANDROID_ABI} STREQUAL "arm64-v8a")
    target_sources(tgcalls PRIVATE
            voip/webrtc/common_audio/fir_filter_neon.cc
            voip/webrtc/common_audio/signal_processing/cross_correlation_neon.c
            voip/webrtc/common_audio/signal_processing/downsample_fast_neon.c
            voip/webrtc/common_audio/signal_processing/min_max_operations_neon.c
            voip/webrtc/common_audio/resampler/sinc_resampler_neon.cc
            voip/webrtc/common_audio/third_party/ooura/fft_size_128/ooura_fft_neon.cc)
else()
    target_sources(tgcalls PRIVATE
            voip/webrtc/common_audio/fir_filter_sse.cc
            voip/webrtc/common_audio/resampler/sinc_resampler_sse.cc
            voip/webrtc/common_audio/third_party/ooura/fft_size_128/ooura_fft_sse2.cc)
    # WebRTC picks these at run time by the CPU's features, so only these files are built for AVX2
    set(WEBRTC_AVX2_SOURCES
            voip/webrtc/common_audio/fir_filter_avx2.cc
            voip/webrtc/common_audio/resampler/sinc_resampler_avx2.cc
            voip/webrtc/modules/audio_processing/aec3/adaptive_fir_filter_avx2.cc
            voip/webrtc/modules/audio_processing/aec3/adaptive_fir_filter_erl_avx2.cc
            voip/webrtc/modules/audio_processing/aec3/fft_data_avx2.cc
            voip/webrtc/modules/audio_processing/aec3/matched_filter_avx2.cc
            voip/webrtc/modules/audio_processing/aec3/vector_math_avx2.cc
            voip/webrtc/modules/audio_processing/agc2/rnn_vad/vector_math_avx2.cc)
    target_sources(tgcalls PRIVATE ${WEBRTC_AVX2_SOURCES})
    set_source_files_properties(${WEBRTC_AVX2_SOURCES} PROPERTIES COMPILE_OPTIONS "-mavx2;-mfma")
endif()

#voipandroid
add_library(voipandroid STATIC
        tgcalls/tgcalls/platform/android/AndroidInterface.cpp
        tgcalls/tgcalls/platform/android/VideoCameraCapturer.cpp
        tgcalls/tgcalls/platform/android/AndroidContext.cpp
        tgcalls/tgcalls/platform/android/VideoCapturerInterfaceImpl.cpp
        voip/org_telegram_messenger_voip_Instance.cpp
        voip/GroupBroadcastCoordinator.cpp
        voip/broadcast/BroadcastAudioClock.cpp
        voip/broadcast/BroadcastAudioCore.cpp
        voip/broadcast/BroadcastAudioLevels.cpp
        voip/broadcast/BroadcastListenerAudio.cpp
        voip/broadcast/BroadcastMediaIO.cpp
        voip/broadcast/AndroidBroadcastAudio.cpp
        voip/broadcast/BroadcastVideoDecoder.cpp
        voip/broadcast/BroadcastPartHeader.cpp
        voip/broadcast/AndroidBroadcastVideo.cpp
        voip/CallAudioDeviceModule.cpp
        ${WEBRTC_ANDROID_SDK_SOURCES}
)
target_compile_options(voipandroid PRIVATE
        -Wall -finline-functions -ffast-math -fexceptions ${VOIP_NO_LTO})
set_target_properties(voipandroid PROPERTIES
        ANDROID_ARM_MODE arm)
target_compile_definitions(voipandroid PUBLIC
        WEBRTC_HAVE_DCSCTP RTC_DISABLE_TRACE_EVENTS WEBRTC_OPUS_SUPPORT_120MS_PTIME=1 BWE_TEST_LOGGING_COMPILE_TIME_ENABLE=0 ABSL_ALLOCATOR_NOTHROW=1 WEBRTC_NS_FLOAT WEBRTC_WITHOUT_RUST WEBRTC_INCLUDE_INTERNAL_AUDIO_DEVICE HAVE_PTHREAD RTC_ENABLE_VP9 RTC_ENABLE_H265 WEBRTC_POSIX WEBRTC_LINUX WEBRTC_ANDROID WEBRTC_USE_H264 NDEBUG WEBRTC_HAVE_SCTP WEBRTC_APM_DEBUG_DUMP=0 WEBRTC_OPUS_VARIABLE_COMPLEXITY=0 HAVE_NETINET_IN_H HAVE_WEBRTC_VIDEO)
target_compile_definitions(voipandroid PRIVATE ${TGCALLS_AV1_DEFINITIONS})
target_include_directories(voipandroid PUBLIC
        ./
        voip
        tgcalls
        tgcalls/tgcalls
        rlottie/src/lottie
        third_party/boringssl/include
        openssl/include
        voip/webrtc
        voip/webrtc_jni_generated
        voip/webrtc_generated
        ${CMAKE_BINARY_DIR}/webrtc_shims
        third_party/xiph/opus/include
        third_party/xiph/opus/silk
        third_party/xiph/opus/silk/float
        third_party/xiph/opus/celt
        third_party/xiph/opus
        third_party/libyuv/include
        third_party/absl
        third_party
        prebuild/include/${ANDROID_ABI}
        third_party/ffmpeg
        td/tde2e
        td/tde2e/td/e2e
)

if (${ANDROID_ABI} STREQUAL "armeabi-v7a")
    target_compile_definitions(voipandroid PUBLIC
            WEBRTC_ARCH_ARM WEBRTC_ARCH_ARM_V7 WEBRTC_HAS_NEON)
elseif(${ANDROID_ABI} STREQUAL "arm64-v8a")
    target_compile_definitions(voipandroid PUBLIC
            WEBRTC_ARCH_ARM64 WEBRTC_HAS_NEON)
elseif(${ANDROID_ABI} STREQUAL "x86")
    target_compile_definitions(voipandroid PUBLIC
            HAVE_SSE2)
elseif(${ANDROID_ABI} STREQUAL "x86_64")
    target_compile_definitions(voipandroid PUBLIC
            HAVE_SSE2)
endif()

# WebRTC M159 and tgcalls are C++20 (the project default is 17)
set_target_properties(tgcalls_tp tgcalls voipandroid PROPERTIES CXX_STANDARD 20 CXX_STANDARD_REQUIRED ON CXX_EXTENSIONS OFF)
target_link_libraries(tgcalls PUBLIC srtp sframe)
target_link_libraries(voipandroid PUBLIC srtp)
