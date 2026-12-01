-keep class org.webrtc.* { *; }
-keep class org.webrtc.audio.* { *; }
# jni_zero: native code binds Java_org_jni_1zero_GEN_1JNI_* symbols and looks up the runtime classes by name.
-keep class org.jni_zero.** { *; }
