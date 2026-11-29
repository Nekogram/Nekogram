// [DICTATION] Settings › Design › "Dictation": On (tinyasr, default) / Simulated (scripted partial results). No Off.
package org.telegram.ui.Dictation;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.os.SystemClock;
import android.speech.SpeechRecognizer;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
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

    public static boolean isEnabled() {
        return DictationAsr.isUsable();
    }

    private static boolean available;
    private static long availableCheckedAt;

    /**
     * "Fallback to Google" needs a (network) speech recognition service on the device (most phones have Google's; some
     * ROMs, Huawei phones and emulators have none). Cached for a minute: it's asked while the record button draws.
     */
    public static boolean isAvailable() {
        final long now = SystemClock.elapsedRealtime();
        if (availableCheckedAt == 0 || now - availableCheckedAt > 60_000) {
            availableCheckedAt = now;
            boolean a = false;
            try {
                a = SpeechRecognizer.isRecognitionAvailable(ApplicationLoader.applicationContext);
            } catch (Throwable ignore) {}
            available = a;
        }
        return available && supportProbe >= 0;
    }

    // An installed recognition service isn't necessarily a working one (phones without Google services can carry a
    // vendor's or a leftover one that never returns text). On API 33+ the services are asked which languages they
    // support when a voice recording starts: none at all (or only real errors) → no dictation. A service that can't
    // answer the question (ERROR_CANNOT_CHECK_SUPPORT) gets the benefit of the doubt. Once per app run.
    private static int supportProbe; // 0 = not known (yet), 1 = some service supports a language, -1 = none does
    private static boolean probing;

    public static void probeSupport(Context context) {
        if (Build.VERSION.SDK_INT < 33 || supportProbe != 0 || probing) return;
        final Context app = context.getApplicationContext();
        AndroidUtilities.runOnUIThread(() -> probeNow(app));
    }

    @androidx.annotation.RequiresApi(33)
    private static void probeNow(Context app) {
        if (supportProbe != 0 || probing) return;
        final java.util.ArrayList<SpeechRecognizer> recognizers = new java.util.ArrayList<>();
        try {
            if (SpeechRecognizer.isRecognitionAvailable(app)) recognizers.add(SpeechRecognizer.createSpeechRecognizer(app));
        } catch (Throwable ignore) {}
        if (recognizers.isEmpty()) {
            supportProbe = -1;
            Log.d("Dictation", "support probe: no recognition service");
            return;
        }
        probing = true;
        final int[] left = {recognizers.size()};
        final boolean[] supported = {false}, done = {false};
        final Runnable finish = () -> {
            if (done[0]) return;
            done[0] = true;
            probing = false;
            for (SpeechRecognizer r : recognizers) {
                try {
                    r.destroy();
                } catch (Throwable ignore) {}
            }
        };
        // no answer in time: leave it unknown (the basic check stands)
        AndroidUtilities.runOnUIThread(() -> {
            if (!done[0]) Log.d("Dictation", "support probe: no answer");
            finish.run();
        }, 3000);
        for (SpeechRecognizer r : recognizers) {
            final Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            final boolean[] once = {false};
            final Runnable answered = () -> {
                if (once[0]) return; // a service may report its error more than once
                once[0] = true;
                if (done[0] || --left[0] > 0) return;
                supportProbe = supported[0] ? 1 : -1;
                Log.d("Dictation", "support probe: " + (supported[0] ? "ok" : "no service supports any language → no dictation"));
                finish.run();
            };
            try {
                r.checkRecognitionSupport(intent, app.getMainExecutor(), new android.speech.RecognitionSupportCallback() {
                    @Override
                    public void onSupportResult(@androidx.annotation.NonNull android.speech.RecognitionSupport s) {
                        Log.d("Dictation", "support probe: installed=" + s.getInstalledOnDeviceLanguages().size() + " pending=" + s.getPendingOnDeviceLanguages().size()
                            + " onDevice=" + s.getSupportedOnDeviceLanguages().size() + " online=" + s.getOnlineLanguages().size());
                        if (!s.getInstalledOnDeviceLanguages().isEmpty() || !s.getPendingOnDeviceLanguages().isEmpty()
                            || !s.getSupportedOnDeviceLanguages().isEmpty() || !s.getOnlineLanguages().isEmpty()) {
                            supported[0] = true;
                        }
                        answered.run();
                    }

                    @Override
                    public void onError(int error) {
                        Log.d("Dictation", "support probe: error " + error);
                        // CANNOT_CHECK_SUPPORT: the service just doesn't answer this question (Google's default one) — not
                        // a sign that it can't transcribe
                        if (error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT) supported[0] = true;
                        answered.run();
                    }
                });
            } catch (Throwable e) {
                answered.run();
            }
        }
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
