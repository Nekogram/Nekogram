// [VOICE-LIVE] On by default (where the device and the server allow it), with a switch in the speech settings. While a voice recording is
// locked, the speech is also recognised live and shown over the blurred chat, with Edit / Send to turn it into text.
// `adb logcat -s VoiceLive Dictation` shows the tap, the recogniser sessions and the overlay's lifecycle.
package org.telegram.ui.VoiceLive;

import org.telegram.messenger.MessagesController;

public final class VoiceLive {

    static final String TAG = "VoiceLive";

    private VoiceLive() {}

    /** "Live text while recording" in the speech settings: one setting, on by default with Premium and without.
     *  13.3.0 had a "Show text while recording" switch (key "design_voice_live_transcript") that was removed; its stored
     *  value isn't read, so who turned it off then starts with this one on. */
    public static final String ENABLED_KEY = "asr_live_text";

    public static boolean isEnabled() {
        return MessagesController.getGlobalMainSettings().getBoolean(ENABLED_KEY, true);
    }

    public static void setEnabled(boolean on) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(ENABLED_KEY, on).apply();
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

    /** [VOICE-FIELD-SAVE] the paused field's checkbox: the voice is sent with its recognised text as the transcription
     *  (on by default; the last choice is kept) */
    public static final String SAVE_TEXT_KEY = "voice_field_save_text";

    public static boolean isSaveText() {
        return MessagesController.getGlobalMainSettings().getBoolean(SAVE_TEXT_KEY, true);
    }

    public static void setSaveText(boolean on) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(SAVE_TEXT_KEY, on).apply();
    }

    /** On, and the server has speech models: tinyasr (as dictation) needs nothing more. */
    public static boolean isAvailable(long dialogId) {
        return isEnabled() && org.telegram.ui.Dictation.DictationAsr.isUsable();
    }
}
