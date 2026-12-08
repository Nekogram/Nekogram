# org.webrtc in Telegram

The `:TMessagesProj_Modules:webrtc` module (`TMessagesProj_Modules/webrtc`) holds the Java side of the WebRTC Android SDK and of jni_zero; their
native side is built into TMessagesProj's libtmessages (JNI binds by class name, so the module split costs nothing). R8
keep rules are the module's `consumer-rules.pro`.

`org.webrtc` here is the WebRTC Android SDK's Java sources of the `TMessagesProj/jni/voip/webrtc` submodule (M159), as
they are, except:

- **Five patches**, each marked `// Telegram:` (search for it after an update and apply them again):
  - `Camera2Session`: capture session errors (`IllegalStateException`, `SecurityException`) are reported instead of crashing the camera thread;
  - `SurfaceTextureHelper.updateTexImage`: an abandoned `SurfaceTexture` while the helper is released;
  - `YuvConverter.convert`: a lost GL context;
  - `AndroidVideoDecoder.copyI420Buffer`: a decoder reporting a layout its buffer does not hold;
  - `HardwareVideoEncoder.encodeTextureBuffer`: makes its EGL surface current for every frame. Group calls send simulcast
    through tgcalls' `SimulcastEncoderAdapter`, which runs one hardware encoder per layer on the same thread; without it
    only the encoder initialized last stays bound, the others swap an unbound surface and their layers get no frames.
- **Generated sources** (the GN build generates them, Telegram commits them):
  - `*Jni.java` and `org/jni_zero/GEN_JNI.java`: jni_zero, `jni/voip/tools/gen_webrtc_jni.sh`;
  - `Priority`, `NetworkPreference`, `VideoFrameBufferType`: `java_cpp_enum` from `api/priority.h`, `rtc_base/network_constants.h`,
    `api/video/video_frame_buffer.h`.

Everything Telegram adds lives in its own packages: the call renderers with the blurred background and frame snapshots in
`org.telegram.messenger.voip.render`, camera rotation by the device orientation in `voip.CameraRotationObserver`, the guarded
screen capturer in `voip.ScreenCapturer`.

## Updating

1. Copy every `.java` file under the submodule's `sdk/android/api`, `sdk/android/src/java` and `rtc_base/java` (tests excluded)
   into this package, keeping their subpackages.
2. Apply the five patches again.
3. Run `jni/voip/tools/gen_webrtc_jni.sh` and regenerate the three enums if their headers changed.
