// [DICTATION] Settings › Design › "Dictation": On (tinyasr, default) / Simulated (scripted partial results). No Off.
package org.telegram.ui.Dictation;

import android.content.Context;

import org.telegram.messenger.MessagesController;

public final class Dictation {

    public static final String KEY = "design_dictation_mode";

    public static final int MODE_OFF = 0;
    public static final int MODE_ON = 1;
    public static final int MODE_SIMULATED = 2;

    private Dictation() {}

    public static int getMode() {
        return MessagesController.getGlobalMainSettings().getInt(KEY, MODE_ON) == MODE_SIMULATED ? MODE_SIMULATED : MODE_ON;
    }

    public static void setMode(int mode) {
        MessagesController.getGlobalMainSettings().edit().putInt(KEY, mode).apply();
    }

    /** Dictation runs on tinyasr: only when the server has its models. */
    /**
     * [DICT-HOLD] Voice messages are forbidden here: the mic can become a hold-to-dictate button when a model exists for
     * the keyboard's languages (downloaded or to download). English counts only when it is the keyboard's only language
     * (it's in most keyboards next to the language actually spoken).
     */
    public static boolean canReplaceVoice(Context context) {
        if (context == null || !DictationAsr.isSupported()) return false;
        final java.util.ArrayList<String> langs = new java.util.ArrayList<>();
        for (String tag : DictationLanguages.keyboard(context)) {
            final String l = java.util.Locale.forLanguageTag(tag).getLanguage();
            if (!android.text.TextUtils.isEmpty(l) && !langs.contains(l)) langs.add(l);
        }
        if (langs.size() > 1) langs.remove("en");
        for (String l : langs) {
            if (DictationAsr.modelOf(l) != null) return true;
        }
        return false;
    }

    /** [DICT-HOLD] the server's model list, asked for when it isn't known yet ({@link DictationAsr#addListener} hears it) */
    public static void refreshModels() {
        if (!DictationModels.hasModels()) DictationModels.refresh();
    }

    /** Shown whenever the server has speech models (even with auto-download off and no models downloaded yet: swiping to
     *  dictation is an explicit user action that downloads the needed model). */
    public static boolean isEnabled() {
        return DictationAsr.isSupported();
    }

    public static boolean isSimulated() {
        return getMode() == MODE_SIMULATED;
    }

    public static String modeTitle() {
        switch (getMode()) {
            case MODE_SIMULATED: return "Simulated";
            default: return "On";
        }
    }
}
