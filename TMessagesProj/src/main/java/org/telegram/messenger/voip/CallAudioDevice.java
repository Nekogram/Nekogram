package org.telegram.messenger.voip;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.text.TextUtils;

import androidx.annotation.Keep;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.webrtc.ContextUtils;
import org.webrtc.JniCommon;
import org.webrtc.audio.JavaAudioDeviceModule;
import org.webrtc.voiceengine.WebRtcAudioRecord;
import org.webrtc.voiceengine.WebRtcAudioTrack;

/**
 * The audio device module (ADM) of calls: which one a call uses, and the controls the app needs from it.
 *
 * <ul>
 * <li>{@link #MODE_LEGACY}: Telegram's own module with {@code org.webrtc.voiceengine}, moved out of WebRTC into
 *     {@code jni/voip/legacy_adm}. The rollback target (server value "legacy"); group screen sharing and live
 *     stories always use it (screen audio, stream type).</li>
 * <li>{@link #MODE_JAVA}: the WebRTC sdk {@link JavaAudioDeviceModule} (AudioRecord + AudioTrack). The default.</li>
 * <li>{@link #MODE_OPENSLES}: the WebRTC sdk OpenSL ES ADM.</li>
 * </ul>
 * tgcalls creates no ADM on Android: native code (CallAudioDeviceModule.cpp) builds the call's one by the mode, and an
 * sdk module that cannot be created falls back to the legacy one. The app talks to the ADM only through this class: the
 * legacy statics stay here and leave together with the legacy module.
 */
public final class CallAudioDevice {

    // the values must match CallAudioDeviceModule.h
    public static final int MODE_LEGACY = 0;
    public static final int MODE_JAVA = 1;
    public static final int MODE_OPENSLES = 2;

    // AppGlobalConfig.callAudioDevice values; "auto" picks the sdk ADM the way the legacy module picks its layers
    public static final String NAME_LEGACY = "legacy";
    public static final String NAME_JAVA = "java";
    public static final String NAME_OPENSLES = "opensles";
    public static final String NAME_AUTO = "auto";

    /** Debug override of the config value (debug settings), empty = server value. */
    public static final String DEBUG_OVERRIDE_KEY = "dbg_call_audio_device";

    public interface SamplesCallback {
        void onSamples(byte[] data, int sampleRate, int channels);
    }

    private static volatile boolean speakerMuted;
    private static volatile int playoutUsage = AudioAttributes.USAGE_VOICE_COMMUNICATION;
    private static volatile SamplesCallback samplesCallback;
    private static volatile JavaAudioDeviceModule javaModule;

    private CallAudioDevice() {
    }

    /** The ADM for a new call of this account. */
    public static int getMode(int account) {
        final String name = getModeName(account);
        final int mode;
        if (NAME_JAVA.equals(name)) {
            mode = MODE_JAVA;
        } else if (NAME_OPENSLES.equals(name)) {
            mode = MODE_OPENSLES;
        } else if (NAME_AUTO.equals(name)) {
            mode = hasLowLatencyAudio() ? MODE_OPENSLES : MODE_JAVA;
        } else {
            mode = MODE_LEGACY;
        }
        if (mode != MODE_LEGACY) {
            // the sdk ADMs look the application context up through it
            ContextUtils.initialize(ApplicationLoader.applicationContext);
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("CallAudioDevice: " + name + " -> " + modeToString(mode));
        }
        return mode;
    }

    /** The configured value (debug override first), as in AppGlobalConfig. */
    public static String getModeName(int account) {
        final String override = getDebugOverride();
        if (!TextUtils.isEmpty(override)) {
            return override;
        }
        final String value = MessagesController.getInstance(account).config.callAudioDevice.get();
        return TextUtils.isEmpty(value) ? NAME_JAVA : value;
    }

    public static String getDebugOverride() {
        return MessagesController.getGlobalMainSettings().getString(DEBUG_OVERRIDE_KEY, "");
    }

    public static void setDebugOverride(String value) {
        final SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
        if (TextUtils.isEmpty(value)) {
            editor.remove(DEBUG_OVERRIDE_KEY);
        } else {
            editor.putString(DEBUG_OVERRIDE_KEY, value);
        }
        editor.apply();
    }

    public static String modeToString(int mode) {
        switch (mode) {
            case MODE_JAVA: return NAME_JAVA;
            case MODE_OPENSLES: return NAME_OPENSLES;
            default: return NAME_LEGACY;
        }
    }

    // Same check as the legacy module and the sdk use to prefer OpenSL ES.
    private static boolean hasLowLatencyAudio() {
        final Context context = ApplicationLoader.applicationContext;
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY);
    }

    // ---- controls: the legacy statics as before, plus the sdk module of the current call

    public static void setSpeakerMute(boolean mute) {
        speakerMuted = mute;
        WebRtcAudioTrack.setSpeakerMute(mute);
        final JavaAudioDeviceModule module = javaModule;
        if (module != null) {
            module.setSpeakerMute(mute);
        }
    }

    public static boolean isSpeakerMuted() {
        return speakerMuted;
    }

    /** Usage of the call playout; the sdk module takes it when the call creates it. */
    public static void setPlayoutUsage(int usage) {
        playoutUsage = usage;
        WebRtcAudioTrack.setAudioTrackUsageAttribute(usage);
    }

    /** Legacy module only: the sdk one plays by its {@link AudioAttributes}. */
    public static void setPlayoutStreamType(int streamType) {
        WebRtcAudioTrack.setAudioStreamType(streamType);
    }

    /** The own microphone as recorded, or null to stop. */
    public static void setOnRecordedSamples(SamplesCallback callback) {
        samplesCallback = callback;
        WebRtcAudioRecord.setOnAudioSamplesReady(callback == null ? null : samples -> callback.onSamples(samples.getData(), samples.getSampleRate(), samples.getChannelCount()));
    }

    // ---- the sdk Java module, created by native code (CallAudioDeviceModule.cpp) on a tgcalls thread

    /**
     * Builds a {@link JavaAudioDeviceModule} and returns its native {@code webrtc::AudioDeviceModule*} with one
     * reference that belongs to the caller; 0 on failure (native code then falls back to the legacy module).
     *
     * @param webrtcEnvRef non-owning {@code const webrtc::Environment*} of the call, alive during this call
     *     (the module copies what it needs from it)
     */
    @Keep
    static long createJavaModule(long webrtcEnvRef) {
        if (webrtcEnvRef == 0) {
            return 0;
        }
        try {
            final boolean effects = !SharedConfig.disableVoiceAudioEffects;
            final JavaAudioDeviceModule module = JavaAudioDeviceModule.builder(ApplicationLoader.applicationContext)
                .setUseHardwareAcousticEchoCanceler(effects && JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
                .setUseHardwareNoiseSuppressor(effects && JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(playoutUsage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
                .setSamplesReadyCallback(samples -> {
                    final SamplesCallback callback = samplesCallback;
                    if (callback != null) {
                        callback.onSamples(samples.getData(), samples.getSampleRate(), samples.getChannelCount());
                    }
                })
                .setAudioRecordErrorCallback(new JavaAudioDeviceModule.AudioRecordErrorCallback() {
                    @Override
                    public void onWebRtcAudioRecordInitError(String errorMessage) {
                        FileLog.e("CallAudioDevice record init: " + errorMessage);
                    }

                    @Override
                    public void onWebRtcAudioRecordStartError(JavaAudioDeviceModule.AudioRecordStartErrorCode errorCode, String errorMessage) {
                        FileLog.e("CallAudioDevice record start: " + errorCode + " " + errorMessage);
                    }

                    @Override
                    public void onWebRtcAudioRecordError(String errorMessage) {
                        FileLog.e("CallAudioDevice record: " + errorMessage);
                    }
                })
                .setAudioTrackErrorCallback(new JavaAudioDeviceModule.AudioTrackErrorCallback() {
                    @Override
                    public void onWebRtcAudioTrackInitError(String errorMessage) {
                        FileLog.e("CallAudioDevice track init: " + errorMessage);
                    }

                    @Override
                    public void onWebRtcAudioTrackStartError(JavaAudioDeviceModule.AudioTrackStartErrorCode errorCode, String errorMessage) {
                        FileLog.e("CallAudioDevice track start: " + errorCode + " " + errorMessage);
                    }

                    @Override
                    public void onWebRtcAudioTrackError(String errorMessage) {
                        FileLog.e("CallAudioDevice track: " + errorMessage);
                    }
                })
                .createAudioDeviceModule();
            module.setSpeakerMute(speakerMuted);
            final long pointer = module.getNative(webrtcEnvRef);
            if (pointer == 0) {
                module.release();
                return 0;
            }
            // hand one reference to the caller, drop the module's own: the native side owns the ADM from here on,
            // the Java object keeps working for the mute calls (they only touch its AudioTrack/AudioRecord)
            JniCommon.nativeAddRef(pointer);
            module.release();
            javaModule = module;
            return pointer;
        } catch (Throwable e) {
            FileLog.e(e);
            return 0;
        }
    }
}
