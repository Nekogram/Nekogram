// [VOICE-LIVE] Settings › Voice Messages › "Show text while recording" (default ON since 11-13). While a voice recording is
// locked, the speech is also recognised live and shown over the blurred chat, with Edit / Send to turn it into text.
// `adb logcat -s VoiceLive Dictation` shows the tap, the recogniser sessions and the overlay's lifecycle.
package org.telegram.ui.VoiceLive;

import android.os.Build;

import org.telegram.messenger.MessagesController;

public final class VoiceLive {

    public static final String KEY = "design_voice_live_transcript";
    static final String TAG = "VoiceLive";

    private VoiceLive() {}

    /** The user's switch (default on). */
    public static boolean isEnabled() {
        return MessagesController.getGlobalMainSettings().getBoolean(KEY, true); // user 11-13: on by default in AnimPort (the switch in Voice Messages turns it off)
    }

    /** [VOICE-FIELD] user 11-13: a second look, kept beside the first — the text grows in a glass field above the recording
     *  bar (glow while listening), crops with the trimmed audio, continues on resume, Enhance as the dictation does.
     *  On = this field look (default), off = the transcript over the blurred chat. */
    public static final String FIELD_KEY = "design_voice_live_field";

    public static boolean isFieldMode() {
        return MessagesController.getGlobalMainSettings().getBoolean(FIELD_KEY, true);
    }

    public static void setFieldMode(boolean on) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(FIELD_KEY, on).apply();
    }

    public static void setEnabled(boolean on) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(KEY, on).apply();
    }

    /** On, the server has speech models, and the device can do it: tinyasr (as dictation) needs nothing more; the
     *  system recogniser fallback needs API 33+ (it's fed through EXTRA_AUDIO_SOURCE) with a recognition service. */
    public static boolean isAvailable() {
        return isEnabled() && org.telegram.ui.Dictation.DictationAsr.isUsable() && (!org.telegram.ui.Dictation.DictationAsr.isGoogleFallback()
            || Build.VERSION.SDK_INT >= 33 && org.telegram.ui.Dictation.Dictation.isAvailable());
    }
}
