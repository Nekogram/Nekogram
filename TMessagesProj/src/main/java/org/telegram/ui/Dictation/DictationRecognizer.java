// [DICTATION] Live speech → text, on the device only: tinyasr (DictationAsr) hears our own capture. No system / network
// speech service is ever used: a language no model knows stays with the route tinyasr has.
//
// tinyasr: our own capture goes through it in the route's languages (it picks between them itself; English always
// among them); until its model is downloaded the capture waits, then is recognized from the start. With Auto-Detect,
// the route starts in the last language tinylid was sure of, and tinylid hears the speech as it grows (as in the
// tinyasr demo: sure at 85% after 1 s of speech, 75% after 2 s, 60% after 5 s): a sure language other than the route's
// replays the whole capture in it (once one is sure, another needs 80%); at the stop, an unconfirmed language gets one
// more verdict on all the speech (unsure: tinyasr picks among the languages tinylid gives ≥ 10%). The sure language is
// saved for the next dictation.
//
// Simulated path (Settings › Design › Dictation › Simulated): a scripted multi-session engine with a recogniser's
// semantics — cumulative partials, a phrase reset inside a session with a last-phrase-only final, formatted finals, a
// no-match session during a pause, restart gaps and a late stale final of the previous session. Its text goes through
// DictationTranscript, which keeps the finalised text across sessions.
//
// `adb logcat -s Dictation` shows the whole sequence.
package org.telegram.ui.Dictation;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

public class DictationRecognizer {

    public interface Listener {
        /** 0..1 input level. */
        void onLevel(float level);
        /** Whole recognised text so far (finalised sessions + current phrase). */
        void onText(String full);
        /** [DICT-DRAFT] {@code full} of which only the first {@code stable} chars are from tinyasr's second pass; the rest
         *  is its streaming pass's and may still change. */
        default void onText(String full, int stable) {
            onText(full);
        }
        /** The language heard (a tag / code), once it's known; null: still detecting. */
        default void onLanguage(String lang) {}
        /** Debugging (DictationAsr.isShowDetected): a verdict of tinylid — {@code probs[i]} of {@code langs[i]}, among
         *  the languages it was given (see asrLidLanguages), on {@code speechMs} of speech. */
        default void onDetected(String[] langs, float[] probs, int speechMs) {}
        /** Recognition ended (user stop, cancel or unrecoverable error). error == null on a normal stop. */
        void onStopped(String full, String error);
    }

    private final Context context;
    private final int currentAccount;
    private final long dialogId;
    private final Listener listener;
    private final boolean simulated;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DictationTranscript transcript = new DictationTranscript();

    private boolean stopRequested;
    private boolean finished;
    private int sessionSeq; // the simulation's sessions

    private ArrayList<String> candidates = new ArrayList<>(); // the language candidates (app, keyboard, device…)

    // our own capture: tinyasr hears all of it
    private DictationAudio audio;

    // tinyasr route (see the header)
    private DictationAsr.Route route;
    private boolean asrRoute;
    private DictationAsr.Session asr;
    private String asrRouteKey;       // model:langs of the currently running `asr` session
    private final HashMap<String, DictationAsr.Session.Snapshot> savedText = new HashMap<>(); // LOW/AVERAGE: cached text per model:langs
    private String asrText = "";
    private int asrEpoch;           // the route's session: a newer one (tinylid switched) drops the older's text
    private boolean asrLid;         // Auto-Detect or several languages picked: tinylid picks the language
    private boolean asrStarted;     // runAsr() has been called (false while waiting for tinylid before downloading)
    private boolean asrLidBusy, asrLidConfirmed, asrLidFinal;
    private int asrLidLastSize, asrLidStep;
    private boolean forceDownload;  // explicit user action (e.g. swipe to dictate): download missing models even with auto-download off

    public void setForceDownload(boolean force) {
        forceDownload = force;
    }

    // device test source

    public DictationRecognizer(Context context, int currentAccount, long dialogId, boolean simulated, Listener listener) {
        this.context = context.getApplicationContext();
        this.currentAccount = currentAccount;
        this.dialogId = dialogId;
        this.simulated = simulated;
        this.listener = listener;
        transcript.setLog(m -> FileLog.d("Dictation: " + m));
    }

    public boolean isSimulated() {
        return simulated;
    }

    // [VOICE-LIVE] an audio source filled by the caller (the voice recorder's tap), used instead of our own capture.
    // Set before start(); the recogniser owns it from then on (stop / cancel / finish stop it). Null = unchanged behaviour.
    private DictationAudio externalAudio;

    public void useExternalAudio(DictationAudio source) {
        externalAudio = source;
    }

    /** [VOICE-FIELD] how far into the audio the current session's feed has read (bytes of 16 kHz PCM16), or -1 */
    public int feedPosition() {
        final DictationAsr.Session a = asr; // tinyasr: how far its session has pushed
        return a != null ? a.position() : -1;
    }

    /**
     * Starts our own capture at once, while the recogniser is still waiting for the voice recorder to let go: it hears
     * the capture from the start, so the first words aren't lost to that wait.
     */
    public void prepareCapture() {
        if (simulated || audio != null || finished) return;
        if (externalAudio != null) { // [VOICE-LIVE] the voice recorder's own PCM: no microphone, no test file
            audio = externalAudio;
            audio.setLevelListener(level -> handler.post(() -> {
                if (!finished) listener.onLevel(level);
            }));
            // tinyasr + tinylid on it, as dictation
            route = DictationAsr.route(DictationLanguages.collect(context, currentAccount, dialogId));
            return;
        }
        route = DictationAsr.route(DictationLanguages.collect(context, currentAccount, dialogId));
        if (route != null) {
            audio = new DictationAudio();
            if (!audio.start(level -> handler.post(() -> {
                if (!finished) listener.onLevel(level);
            }))) {
                FileLog.d("Dictation: own audio capture unavailable");
                audio = null;
            }
        }
    }

    public void start() {
        FileLog.d("Dictation: start " + (simulated ? "SIMULATED" : "real") + " sdk=" + Build.VERSION.SDK_INT + " locale=" + Locale.getDefault()
            + (audio != null ? " (captured " + (audio.size() / (DictationAudio.SAMPLE_RATE * 2 / 1000)) + " ms already)" : ""));
        if (simulated) {
            startSimulation();
        } else {
            if (audio == null) prepareCapture();
            candidates = DictationLanguages.collect(context, currentAccount, dialogId);
            if (route == null) {
                finish("speech recognition unavailable"); // no models
                return;
            }
            if (audio == null) {
                finish("microphone error"); // no capture of our own for tinyasr
                return;
            }
            asrRoute = true;
            startAsr();
        }
    }

    /** Stop listening, deliver the final text. */
    public void stop() {
        if (finished) return;
        stopRequested = true;
        FileLog.d("Dictation: stop requested (session " + sessionSeq + ")");
        if (simulated) {
            simStop();
            return;
        }
        if (asrRoute) {
            stopAsr();
            return;
        }
        finish(null);
    }

    public void cancel() {
        finished = true;
        handler.removeCallbacksAndMessages(null);
        if (asr != null) asr.cancel();
        closeAudio();
    }

    private void finish(String error) {
        if (finished) return;
        finished = true;
        handler.removeCallbacksAndMessages(null);
        if (asr != null) asr.cancel();
        closeAudio();
        final String text = asrRoute ? asrText : transcript.text();
        FileLog.d("Dictation: finish error=" + error + " sessions=" + sessionSeq + " chars=" + text.length());
        listener.onStopped(text, error);
    }

    private void emit() {
        listener.onText(transcript.text());
    }

    // ---------------------------------------------------------------- tinyasr

    private void startAsr() {
        final boolean auto = DictationAsr.isAutoDetect();
        asrLid = DictationAsr.isLidPicking(); // Auto-Detect, or several languages picked: tinylid picks one of them
        if (asrLid) {
            if (forceDownload) {
                DictationLid.ensureManual(context);
            } else {
                DictationLid.ensureForAsr(context);
            }
            if (auto && DictationAsr.isHighPerformance()) {
                final String last = DictationLid.lastLanguage();
                final DictationAsr.Route saved = last != null ? DictationAsr.routeFor(last, route) : null;
                if (saved != null) route = saved;
            } else {
                // LOW/AVERAGE, or languages picked: start in 1 language only (avoid multi-language re-decodes; several
                // picked ones decoded together pick the wrong one — ru heard as uk): keyboard input first, fallback to
                // previous recognized language, then route's first language. Languages picked: routeFor only goes to
                // one of them (null for the rest), and tinyasr never gets more than one (see DictationAsr.routeAmong).
                DictationAsr.Route single = null;
                for (String tag : DictationLanguages.keyboard(context)) {
                    final String lang = Locale.forLanguageTag(tag).getLanguage();
                    if (!TextUtils.isEmpty(lang)) {
                        single = DictationAsr.routeFor(lang, route);
                        if (single != null) break;
                    }
                }
                if (single == null) {
                    final String last = DictationLid.lastLanguage();
                    if (last != null) single = DictationAsr.routeFor(last, route);
                }
                route = single != null ? single : new DictationAsr.Route(route.model, route.first(), route.candidates);
            }
            handler.postDelayed(asrLidTick, LID_PERIOD);
        } else {
            shownLanguage(route.first()); // chosen by hand
        }
        FileLog.d("Dictation: tinyasr route: " + route + " (candidates " + candidates + ", last sure " + DictationLid.lastLanguage() + ")");
        // languages picked: their models were downloaded by hand (else downloading now) — no waiting for tinylid
        if (asrLid && auto && !DictationAsr.isLoaded(route.model) && !DictationAsr.isDownloaded(route.model)) {
            FileLog.d("Dictation: tinyasr: waiting for tinylid before downloading " + route.model.name);
        } else {
            runAsr(route);
        }
    }

    private static String routeKey(DictationAsr.Route r) {
        return r.model.name + ":" + r.langs;
    }

    /** A session on {@code r} recognizing the whole capture; it replaces the current one once its model is ready. */
    private void runAsr(DictationAsr.Route r) {
        runAsr(r, forceDownload);
    }

    private void runAsr(DictationAsr.Route r, boolean force) {
        asrStarted = true;
        final int epoch = ++asrEpoch;
        route = r;
        final String key = routeKey(r);
        DictationAsr.whenReady(r.model, force, ok -> {
            if (finished || epoch != asrEpoch) return;
            if (!ok) {
                finish("speech model download failed");
                return;
            }
            if (asr != null) {
                if (!DictationAsr.isHighPerformance() && asrRouteKey != null) {
                    final DictationAsr.Session.Snapshot snap = asr.snapshot();
                    if (snap != null) {
                        final DictationAsr.Session.Snapshot prev = savedText.get(asrRouteKey);
                        if (prev == null || snap.pos >= prev.pos) {
                            savedText.put(asrRouteKey, snap);
                        }
                    }
                }
                asr.cancel();
            }
            final DictationAsr.Session.Snapshot restore = !DictationAsr.isHighPerformance() ? savedText.get(key) : null;
            asrRouteKey = key;
            asr = new DictationAsr.Session(audio, r, restore, (committed, partial, join, openLen) -> {
                if (finished || epoch != asrEpoch) return;
                asrText = DictationAsr.concat(committed, partial, join);
                if (!asrText.trim().isEmpty()) { // words in it: the language heard — the engine's own switch, else the route's
                    final String heard = asr != null ? asr.heardLanguage() : null;
                    shownLanguage(heard != null ? heard : r.first());
                }
                // [DICT-DRAFT] final: the committed text and the second pass's open words; the streaming tail after them isn't
                final int stable = openLen <= 0 ? committed.length() : DictationAsr.concat(committed, partial.substring(0, openLen), join).length();
                if (!stopRequested) listener.onText(asrText, stable);
            });
            asr.setContext(DictationAsr.contextFor(currentAccount, dialogId, (CharSequence) null));
            if (restore != null) {
                FileLog.d("Dictation: tinyasr: restored " + key + " (" + restore.text.length() + " chars) from "
                    + (restore.pos / (DictationAudio.SAMPLE_RATE * 2 / 1000)) + " ms");
            }
            asr.start(restore != null ? restore.pos : 0); // the whole capture on HIGH, or from saved pos on LOW/AVERAGE
            if (stopRequested) finishAsr();
        });
    }

    /** The language picked from the dictation's language button: tinyasr in it alone from now on (downloading its
     *  model first if needed), the whole capture heard again. */
    public void setLanguage(String lang) {
        if (finished || !asrRoute || audio == null) return;
        final DictationAsr.Model m = DictationAsr.modelOf(lang);
        if (m == null) return;
        asrLid = false;
        handler.removeCallbacks(asrLidTick);
        shownLanguage(lang);
        runAsr(new DictationAsr.Route(m, lang, candidates), true);
    }

    /** Auto-Detect picked from the dictation's language button: tinylid from now on, at once on the whole capture so
     *  far (its steps start over); tinyasr stays in the language it's in until tinylid is sure of another. */
    public void setAutoDetect() {
        if (finished || stopRequested || !asrRoute || audio == null) return;
        asrLid = true;
        asrLidConfirmed = asrLidFinal = false;
        asrLidSure = null;
        asrLidLastProbs = null;
        asrLidLastSize = asrLidStep = asrLidAnsweredMs = asrLidPrevSpeechMs = 0;
        asrLidLastSpeechAt = 0;
        shownLanguage = null; // "Detecting…" on the button: the next language heard or sure is shown again
        if (forceDownload) {
            DictationLid.ensureManual(context);
        } else {
            DictationLid.ensureForAsr(context);
        }
        FileLog.d("Dictation: tinyasr: Auto-Detect picked, tinylid on (route " + route + ")");
        handler.removeCallbacks(asrLidTick);
        handler.post(asrLidTick);
    }

    private String shownLanguage;

    /** The language button's language: once words come, the one they're recognized in (and each switch after). */
    private void shownLanguage(String lang) {
        if (lang == null || DictationLanguages.sameLanguage(lang, shownLanguage)) return;
        shownLanguage = lang;
        listener.onLanguage(lang);
    }

    private void stopAsr() {
        // a language confirmed while recording is heard again on all of it when tinylid's last answer was under 80 %
        // and a second more speech came after it (ru confirmed as uk at 2.5 s, 48 % uk at 5 s, ru 65 % on all 7.7 s)
        final boolean recheck = asrLidConfirmed;
        final DictationLid.Verdict last = DictationLid.verdict(asrLidLastProbs, 0);
        final boolean stale = !recheck || last != null && last.p < DictationLid.SWITCH_CONFIRMED;
        if (asrLid && stale && !asrLidFinal && DictationLid.isReady() && audio != null) {
            // the language wasn't sure while recording (or its confirmation went stale): one verdict on all of it (a short
            // phrase can't wait for more);
            // reuse the last verdict if no new speech arrived since tinylid last ran
            asrLidFinal = true;
            final int epoch = asrEpoch;
            audio.stop();
            final byte[] pcm = audio.copy(0, audio.size());
            final DictationLid.Result applyStop = (probs, ms, speechMs) -> {
                if (finished || epoch != asrEpoch) return;
                detected(probs, speechMs);
                final float minP = Math.min(.6f, DictationLid.minConfidence(speechMs));
                final DictationLid.Verdict v = DictationLid.verdict(probs, minP);
                DictationAsr.Route r = null;
                if (v != null && v.sure) {
                    r = asrStarted ? DictationAsr.routeFor(v.lang, route) : DictationAsr.routeForCaptions(v.lang, route);
                    if (r != null) {
                        if (v.p >= .6f) DictationLid.saveLanguage(v.lang); // the next dictation starts in it
                        shownLanguage(v.lang);
                    }
                } else if (!recheck && v != null && !("other".equals(v.lang) && v.p >= .6f)) { // confirmed: kept
                    r = DictationAsr.routeAmong(DictationLid.languages(), probs, route);
                    if (r != null && !DictationAsr.isHighPerformance() && r.langs.indexOf(',') >= 0) {
                        r = new DictationAsr.Route(r.model, r.first(), r.candidates);
                    }
                    if (r != null) shownLanguage(r.first());
                }
                FileLog.d("Dictation: tinyasr stop" + (recheck ? " (recheck of " + asrLidSure + ")" : "") + ": tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " → " + (r != null ? r : "-"));
                final boolean isOther = v != null && "other".equals(v.lang) && v.p >= .6f;
                if (r != null && (asrStarted || speechMs >= 1000) && (!asrStarted || !(r.model == route.model && r.langs.equals(route.langs)))) {
                    runAsr(r); // finishes once started (stopRequested)
                } else if (!asrStarted && !isOther) {
                    final DictationAsr.Route kb = keyboardFallbackRoute();
                    if (kb != null) {
                        shownLanguage(kb.first());
                        runAsr(kb);
                    } else {
                        finishAsr();
                    }
                } else {
                    finishAsr();
                }
            };
            final int minSpeech = asrStarted ? 500 : 1000;
            if (asrLidLastProbs != null) {
                DictationLid.measureSpeech(pcm, speechMs -> {
                    if (finished || epoch != asrEpoch) return;
                    if (recheck && speechMs - asrLidAnsweredMs < ASR_LID_STALE_MS) { // not stale after all
                        saveConfirmed(last);
                        finishAsr();
                    } else if (speechMs <= asrLidAnsweredMs) {
                        applyStop.done(asrLidLastProbs, 0, asrLidAnsweredMs);
                    } else {
                        DictationLid.predict(pcm, minSpeech, asrLidLanguages(), applyStop);
                    }
                });
            } else {
                DictationLid.predict(pcm, minSpeech, asrLidLanguages(), applyStop);
            }
            return;
        }
        if (recheck) saveConfirmed(last);
        if (!asrStarted) {
            final DictationAsr.Route kb = keyboardFallbackRoute();
            if (kb != null) {
                if (audio != null) audio.stop();
                shownLanguage(kb.first());
                runAsr(kb);
                return;
            }
        }
        finishAsr();
    }

    /** The language confirmed while recording is where the next dictation starts only if tinylid's last answer
     *  ({@code last}) is still that language, at 60 % at least: a confirmation tinylid went back on isn't kept. */
    private void saveConfirmed(DictationLid.Verdict last) {
        if (asrLidSure != null && last != null && asrLidSure.equals(last.lang) && last.p >= .6f) {
            DictationLid.saveLanguage(asrLidSure);
        }
    }

    /** First supported language from the user's keyboard (current active subtype first), or null if none. */
    private DictationAsr.Route keyboardFallbackRoute() {
        for (String tag : DictationLanguages.keyboard(context)) {
            final String lang = Locale.forLanguageTag(tag).getLanguage();
            if (TextUtils.isEmpty(lang)) continue;
            final DictationAsr.Model m = DictationAsr.modelOf(lang);
            if (m != null) return new DictationAsr.Route(m, lang, candidates);
        }
        return null;
    }

    private void finishAsr() {
        if (asr == null) {
            // still downloading: stopped once the models are there (runAsr), the capture ends now
            if (audio != null) audio.stop();
            if (!asrStarted) finish(null); // waited for tinylid and never started a model (e.g. "other" or no speech)
            return;
        }
        asr.finish(() -> finish(null));
    }

    // user 11-14: tinylid answers at 1, 2, 5 and 10 s of speech, and after every pause with new speech since its last answer
    private static final int[] ASR_LID_STEPS = {1000, 2000, 5000, 10000};
    private static final int ASR_LID_PAUSE_GROWTH_MS = 100; // less new speech than this over a tick: a pause
    private static final int ASR_LID_STALE_MS = 1000; // a confirmed language is heard again at stop after this much more speech
    private static final long ASR_LID_SHORT_PAUSE_MS = 2000; // < 1 s speech followed by 2 s silence: run tinylid & start downloading
    private int asrLidPrevSpeechMs, asrLidAnsweredMs;
    private long asrLidLastSpeechAt;
    private float[] asrLidLastProbs;
    private String asrLidSure; // the language tinylid confirmed while recording (saved for the next dictation at stop)

    private final Runnable asrLidTick = new Runnable() {
        @Override
        public void run() {
            if (finished || stopRequested) return;
            handler.postDelayed(this, LID_PERIOD);
            if (asrLidBusy || !DictationLid.isReady()) return;
            final int size = audio.size();
            if (size - asrLidLastSize < LID_MIN_NEW_BYTES) return;
            asrLidLastSize = size;
            asrLidBusy = true;
            final byte[] pcm = audio.copy(0, size);
            DictationLid.measureSpeech(pcm, speechMs -> {
                if (finished || stopRequested) {
                    asrLidBusy = false;
                    return;
                }
                final long now = SystemClock.elapsedRealtime();
                if (speechMs > 0 && (asrLidLastSpeechAt == 0 || speechMs - asrLidPrevSpeechMs >= ASR_LID_PAUSE_GROWTH_MS)) {
                    asrLidLastSpeechAt = now;
                }
                final boolean step = asrLidStep >= 0 && asrLidStep < ASR_LID_STEPS.length && speechMs >= ASR_LID_STEPS[asrLidStep];
                final boolean pause = speechMs >= ASR_LID_STEPS[0] && speechMs - asrLidPrevSpeechMs < ASR_LID_PAUSE_GROWTH_MS
                    && speechMs - asrLidAnsweredMs >= ASR_LID_PAUSE_GROWTH_MS;
                final boolean shortPause = !asrStarted && speechMs > 0 && speechMs < ASR_LID_STEPS[0]
                    && asrLidLastSpeechAt > 0 && now - asrLidLastSpeechAt >= ASR_LID_SHORT_PAUSE_MS
                    && speechMs - asrLidAnsweredMs >= ASR_LID_PAUSE_GROWTH_MS;
                asrLidPrevSpeechMs = speechMs;
                if (!step && !pause && !shortPause) {
                    asrLidBusy = false;
                    return;
                }
                DictationLid.predict(pcm, 0, asrLidLanguages(), (probs, ms, heardMs) -> {
                    asrLidBusy = false;
                    if (probs == null) return;
                    asrLidAnsweredMs = heardMs;
                    asrLidLastProbs = probs;
                    asrLidStep = nextAsrLidStep(heardMs);
                    FileLog.d("Dictation: tinyasr: tinylid " + (shortPause ? "after a short pause" : pause && !step ? "after a pause" : "at a step"));
                    onAsrLid(probs, ms, heardMs, shortPause);
                });
            });
        }
    };

    /** tinylid picks among the candidates (keyboard…) and the languages tinyasr has a route to, not all it knows;
     *  while waiting for tinylid before any model is downloaded, allow all supported server languages. */
    private String asrLidLanguages() {
        if (!asrStarted && DictationAsr.isAutoDetect()) return DictationAsr.allSupportedLidLanguages();
        return DictationAsr.lidLanguages(DictationLid.languages(), route);
    }

    private static int nextAsrLidStep(int speechMs) {
        for (int i = 0; i < ASR_LID_STEPS.length; i++) {
            if (ASR_LID_STEPS[i] > speechMs) return i;
        }
        return ASR_LID_STEPS.length; // no more steps: pauses only
    }

    private void detected(float[] probs, int speechMs) {
        if (probs != null && DictationAsr.isShowDetected()) listener.onDetected(DictationLid.languages(), probs, speechMs);
    }

    private void onAsrLid(float[] probs, long ms, int speechMs, boolean shortPause) {
        if (finished || stopRequested) return;
        detected(probs, speechMs);
        final float minP = shortPause ? Math.min(.6f, DictationLid.minConfidence(speechMs)) : DictationLid.minConfidence(speechMs);
        final DictationLid.Verdict v = DictationLid.verdict(probs, minP);
        FileLog.d("Dictation: tinyasr: tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " (route " + route + ")");
        if (v != null && v.sure) {
            if (!asrStarted && !shortPause && speechMs < 1000) return;
            final DictationAsr.Route r = asrStarted ? DictationAsr.routeFor(v.lang, route) : DictationAsr.routeForCaptions(v.lang, route);
            if (r == null) return; // a language no model knows: tinyasr stays on its route
            // (saved for the next dictation only at stop, if the last answer still says so: see stopAsr)
            if (asrStarted && r.model == route.model && r.langs.equals(route.langs)) {
                asrLidConfirmed = true;
                asrLidSure = v.lang;
                shownLanguage(v.lang);
                return;
            }
            if (asrLidConfirmed && v.p < DictationLid.SWITCH_CONFIRMED) return;
            asrLidConfirmed = true;
            asrLidSure = v.lang;
            shownLanguage(v.lang);
            FileLog.d("Dictation: tinyasr: switching to " + r);
            runAsr(r);
            return;
        }
        if (shortPause && !asrStarted) {
            if (v != null && "other".equals(v.lang) && v.p >= .6f) return;
            DictationAsr.Route r = v != null ? DictationAsr.routeAmong(DictationLid.languages(), probs, route) : null;
            if (r != null && !DictationAsr.isHighPerformance() && r.langs.indexOf(',') >= 0) {
                r = new DictationAsr.Route(r.model, r.first(), r.candidates);
            }
            if (r == null) r = keyboardFallbackRoute();
            if (r != null) {
                shownLanguage(r.first());
                FileLog.d("Dictation: tinyasr: starting after short pause with " + r);
                runAsr(r);
            }
        }
    }

    // ---------------------------------------------------------------- simulation handlers

    private void handlePartial(int id, String text) {
        if (finished) return;
        // after stop: partials still feed the transcript, but never reach the field — only the final (onStopped) writes
        // there, so no late partial lands after the final text
        if (transcript.onPartial(id, text) && !stopRequested) emit();
    }

    private void handleFinal(int id, String text) {
        if (finished) return;
        final boolean current = transcript.isOpen(id);
        FileLog.d("Dictation: session " + id + " final " + DictationTranscript.clip(text) + (current ? "" : " (stale)"));
        if (!current) return;
        if (transcript.onFinal(id, text)) emit();
        if (stopRequested) finish(null);
    }

    /** A session that heard nothing (a pause): it ends with what it has. */
    private void handleNoMatch(int id) {
        if (finished) return;
        final boolean current = transcript.isOpen(id) || id == sessionSeq;
        FileLog.d("Dictation: session " + id + " no match" + (current ? "" : " (stale, ignored)"));
        if (!current) return;
        transcript.endSession(id, "no match");
        emit();
        if (stopRequested) finish(null);
    }

    // ---------------------------------------------------------------- tinylid

    private static final long LID_PERIOD = 700;
    private static final int LID_MIN_NEW_BYTES = DictationAudio.SAMPLE_RATE * 2 / 2;  // 0.5 s more audio per run

    private void closeAudio() {
        if (audio != null) {
            audio.stop();
            audio = null;
        }
    }

    // ---------------------------------------------------------------- simulation

    /**
     * Five sessions, ~64 words. Each line: one session. Within a session, " | " separates phrases the recogniser resets
     * between (Samsung-style partials that only hold the newest phrase). A session marked "!" ends with a last-phrase-only
     * final; "~" = NO_MATCH (pause, nothing recognised); the final is the formatted version of the session.
     */
    private static final String[][] SCRIPT = {
        {"hey guys how are you", "Hey guys, how are you?"},
        {"what do you think about this new feature | I recorded it this morning on my way to the office", "!I recorded it this morning on my way to the office."},
        {"~", ""},
        {"I think dictation looks really nice now and the text keeps every word even when I pause for a while", "I think dictation looks really nice now, and the text keeps every word even when I pause for a while."},
        {"let's test it a bit more | then ship it to everyone this week if nobody finds a problem", "!Then ship it to everyone this week if nobody finds a problem."},
    };

    private int simSession;
    private long simTalkUntil;
    private final Runnable simLevel = new Runnable() {
        @Override
        public void run() {
            if (finished) return;
            final long now = SystemClock.elapsedRealtime();
            final long t = now - simStart;
            float level = 0.04f + 0.03f * (float) Math.sin(t / 90.0);
            if (now < simTalkUntil) {
                // syllable-ish envelope: two incommensurate sines + a little jitter
                level = 0.45f + 0.28f * (float) Math.sin(t / 61.0) * (float) Math.sin(t / 173.0 + 1.3) + 0.12f * (float) Math.random();
            }
            listener.onLevel(Math.max(0f, Math.min(1f, level)));
            handler.postDelayed(this, 50);
        }
    };
    private long simStart;
    private long simClock;

    private void at(long delay, Runnable r) {
        simClock += delay;
        handler.postAtTime(() -> {
            if (!finished) r.run();
        }, SystemClock.uptimeMillis() + simClock);
    }

    private void startSimulation() {
        simStart = SystemClock.elapsedRealtime();
        simClock = 0;
        handler.post(simLevel);
        at(500, () -> {});
        for (int s = 0; s < SCRIPT.length; s++) {
            final int id = s + 1;
            final String body = SCRIPT[s][0];
            final String fin = SCRIPT[s][1];
            at(s == 0 ? 0 : 140, () -> { // restart gap
                sessionSeq = id;
                transcript.beginSession(id);
                FileLog.d("Dictation: session " + id + " start (simulated)");
            });
            if (s == 2) {
                // a late, stale final of session 2 lands right after session 3 started — must be ignored
                at(60, () -> handleFinal(2, "I recorded it this morning on my way to the office."));
            }
            if (body.equals("~")) {
                at(5000, () -> handleNoMatch(id));
                continue;
            }
            for (String phrase : body.split(" \\| ")) {
                final String[] w = phrase.split(" ");
                final StringBuilder sb = new StringBuilder();
                for (int i = 0; i < w.length; i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(w[i]);
                    final String text = sb.toString();
                    // scripted mid-sentence pauses of varied length (0.3 / 0.8 / 1.1 / 1.5 s) to exercise the bars ↔ plane logic
                    final long pause = s == 3 ? (w[i].equals("now") ? 300 : w[i].equals("text") ? 800 : w[i].equals("word") ? 1100 : w[i].equals("pause") ? 1500 : 0) : 0;
                    final long d = pause + 170 + w[i].length() * 24L + (long) (Math.random() * 60);
                    final boolean revise = w[i].equals("feature") || w[i].equals("office");
                    if (revise) {
                        // first guess wrong, revised a beat later
                        final String wrong = text.substring(0, text.length() - w[i].length()) + (w[i].equals("feature") ? "feet" : "offers");
                        at(d, () -> {
                            simTalkUntil = SystemClock.elapsedRealtime() + 400;
                            handlePartial(id, wrong);
                        });
                        at(180, () -> handlePartial(id, text));
                    } else {
                        at(d, () -> {
                            simTalkUntil = SystemClock.elapsedRealtime() + 400;
                            handlePartial(id, text);
                        });
                    }
                }
                at(650, () -> {}); // breath between phrases
            }
            final String f = fin.startsWith("!") ? fin.substring(1) : fin;
            at(900, () -> {
                handleFinal(id, f);
            });
        }
        // a short tail of silence, then stop by itself (the user can stop earlier)
        at(1300, () -> {
            stopRequested = true;
            finish(null);
        });
    }

    private void simStop() {
        // like a real stop: the current phrase is finalised as it is
        handler.removeCallbacksAndMessages(null);
        transcript.endSession(sessionSeq, "stop");
        emit();
        handler.postDelayed(() -> finish(null), 350);
    }

    /** [VOICE-FIELD] the recogniser's own word timings for the text it gave last, 4 ints a word: char start, char end,
     *  start ms, end ms (from the capture's start); null when the engine gives none */
    public int[] wordTimings() {
        final DictationAsr.Session a = asr; // tinyasr: the committed words carry the engine's own times
        return a != null ? a.committedTimings() : null;
    }
}
