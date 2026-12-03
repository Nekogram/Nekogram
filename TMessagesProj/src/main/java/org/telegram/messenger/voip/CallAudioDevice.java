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

/**
 * The audio device module (ADM) of calls: which one a call uses, and the controls the app needs from it.
 *
 * <ul>
 * <li>{@link #MODE_JAVA}: the WebRTC sdk {@link JavaAudioDeviceModule} (AudioRecord + AudioTrack). The default, and
 *     the only one for media playout (live stories, RTMP streams): it plays by {@link AudioAttributes}, while the
 *     OpenSL ES module always plays on the voice call stream.</li>
 * <li>{@link #MODE_OPENSLES}: the WebRTC sdk OpenSL ES ADM.</li>
 * </ul>
 * A group screen sharing instance has no ADM: its audio comes through addExternalAudioSamples. tgcalls creates no ADM
 * on Android: native code (CallAudioDeviceModule.cpp) builds the call's one by the mode, and a module that cannot be
 * created falls back to the other one. The app talks to the ADM only through this class.
 */
public final class CallAudioDevice {

    // the values must match CallAudioDeviceModule.h
    public static final int MODE_JAVA = 1;
    public static final int MODE_OPENSLES = 2;

    // AppGlobalConfig.callAudioDevice values; "auto" takes OpenSL ES on devices with low-latency audio, any other
    // value (the old "legacy" too) is java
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
        if (NAME_OPENSLES.equals(name)) {
            mode = MODE_OPENSLES;
        } else if (NAME_AUTO.equals(name)) {
            mode = hasLowLatencyAudio() ? MODE_OPENSLES : MODE_JAVA;
        } else {
            mode = MODE_JAVA;
        }
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("CallAudioDevice: " + name + " -> " + modeToString(mode));
        }
        return prepare(mode);
    }

    /** The ADM for media playout (live stories, RTMP streams), whatever the config says. */
    public static int getMediaMode() {
        return prepare(MODE_JAVA);
    }

    private static int prepare(int mode) {
        // the sdk ADMs look the application context up through it
        ContextUtils.initialize(ApplicationLoader.applicationContext);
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
            case MODE_OPENSLES: return NAME_OPENSLES;
            default: return NAME_JAVA;
        }
    }

    // Same check as the sdk uses to prefer OpenSL ES.
    private static boolean hasLowLatencyAudio() {
        final Context context = ApplicationLoader.applicationContext;
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY);
    }

    // ---- controls: the Java module of the current call takes them now, a new one at creation

    public static void setSpeakerMute(boolean mute) {
        speakerMuted = mute;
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
    }

    /** The own microphone as recorded, or null to stop. */
    public static void setOnRecordedSamples(SamplesCallback callback) {
        samplesCallback = callback;
    }

    // ---- the sdk Java module, created by native code (CallAudioDeviceModule.cpp) on a tgcalls thread

    /**
     * Builds a {@link JavaAudioDeviceModule} and returns its native {@code webrtc::AudioDeviceModule*} with one
     * reference that belongs to the caller; 0 on failure (native code then falls back to the OpenSL ES module).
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
