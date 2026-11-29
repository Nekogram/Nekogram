// [DICTATION] Live speech → text, continuous across many recogniser sessions.
//
// Real path: tinyasr (below). Only with "Fallback to Google" on, a language tinyasr doesn't know goes to the system's
// (network) speech service: Android SpeechRecognizer with partial results, never the on-device one (EXTRA_PREFER_OFFLINE
// off), restarted right after every utterance so it keeps listening until the user stops. Every startListening() is a
// numbered SESSION with its own listener object; callbacks of an older session (late onResults after a restart, onError
// of a destroyed instance, onResults after onError) are dropped. All text goes through DictationTranscript, which keeps
// the finalised text and survives recognisers whose partials reset to the newest phrase.
//
// Simulated path (Settings › Design › Dictation › Simulated): a scripted multi-session engine that drives the SAME handlers
// with real-recogniser semantics — cumulative partials, a phrase reset inside a session with a last-phrase-only final,
// formatted finals, a NO_MATCH session during a pause, restart gaps and a late stale final of the previous session.
//
// Language (network fallback): candidates come from DictationLanguages (the server's for the chat, else app, keyboard,
// device, phone number); the first one is used. The network recogniser reports no language: on API 33+ (our own
// capture, DictationAudio keeps the whole recording) tinylid re-routes the session — the session heard in the wrong
// language is dropped and its audio is transcribed again, from where that session began, in tinylid's language.
//
// tinylid (DictationLid): every ~0.7 s it hears the current session's SPEECH (pauses cut out, as in its demo); from 2 s
// of speech on, when it is confident among the candidates that the current language is wrong, it re-routes the session
// like above.
//
// tinyasr (DictationAsr): unless the speech settings send this dictation to the system's service ("Fallback to Google",
// for a language tinyasr doesn't know), none of the network path runs — our own capture goes through tinyasr in the route's
// languages (it picks between them itself; English always among them); until its model is downloaded the capture waits,
// then is recognized from the start. With Auto-Detect, the route starts in the last language tinylid was sure of, and
// tinylid hears the speech as it grows (as in the tinyasr demo: sure at 85% after 1 s of speech, 75% after 2 s, 60%
// after 5 s): a sure language other than the route's replays the whole capture in it (once one is sure, another needs
// 80%); at the stop, an unconfirmed language gets one more verdict on all the speech (unsure: tinyasr picks among the
// languages tinylid gives ≥ 10%). The sure language is saved for the next dictation.
//
// `adb logcat -s Dictation` shows the whole session sequence.
package org.telegram.ui.Dictation;

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_aicompose;

import java.util.ArrayList;
import java.util.Locale;

public class DictationRecognizer {

    private static final String TAG = "Dictation";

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

    private SpeechRecognizer recognizer;
    private boolean stopRequested;
    private boolean finished;
    private int sessionSeq;
    private int disconnectRetries, quickNoMatch;
    private int langAttempt; // 0 = device tag, 1 = recogniser default (no extra), 2 = en-US
    private long sessionStartTime, lastSessionEnd;

    // language routing (see the header)
    private ArrayList<String> candidates = new ArrayList<>();
    private String lang;               // the current session's language tag; null = the recogniser's default
    private int languageSwitches;
    private int discardedSession = -1; // dropped for a language switch: its late callbacks are ignored

    // API 33+: our own capture feeds every session, so a session can start from any earlier point of the recording
    private DictationAudio audio;
    private DictationAudio.Feed feed;
    private int sessionAudioFrom;
    private int replayFrom = -1;

    // tinyasr route (see the header)
    private DictationAsr.Route route;
    private boolean asrRoute;
    private DictationAsr.Session asr;
    private String asrText = "";
    private int asrEpoch;           // the route's session: a newer one (tinylid switched) drops the older's text
    private boolean asrLid;         // Auto-Detect: tinylid picks the language
    private boolean asrLidBusy, asrLidConfirmed, asrLidFinal;
    private int asrLidLastSize, asrLidStep;

    // device test source

    public DictationRecognizer(Context context, int currentAccount, long dialogId, boolean simulated, Listener listener) {
        this.context = context.getApplicationContext();
        this.currentAccount = currentAccount;
        this.dialogId = dialogId;
        this.simulated = simulated;
        this.listener = listener;
        transcript.setLog(m -> Log.d(TAG, m));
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
        if (a != null) return a.position();
        final DictationAudio.Feed f = feed;
        return f != null ? f.position() : -1;
    }

    /**
     * Starts our own capture at once, while the recognisers are still waiting for the voice recorder to let go: the first
     * session replays from the start, so the first words aren't lost to that wait.
     */
    public void prepareCapture() {
        if (simulated || audio != null || finished) return;
        if (externalAudio != null) { // [VOICE-LIVE] the voice recorder's own PCM: no microphone, no test file
            audio = externalAudio;
            audio.setLevelListener(level -> handler.post(() -> {
                if (!finished) listener.onLevel(level);
            }));
            // tinyasr + tinylid on it, as dictation; the system recogniser (EXTRA_AUDIO_SOURCE) only as the fallback
            route = DictationAsr.route(DictationLanguages.collect(context, currentAccount, dialogId), true);
            return;
        }
        route = DictationAsr.route(DictationLanguages.collect(context, currentAccount, dialogId), true);
        if (Build.VERSION.SDK_INT >= 33 || route != null) {
            audio = new DictationAudio();
            if (!audio.start(level -> handler.post(() -> {
                if (!finished) listener.onLevel(level);
            }))) {
                Log.d(TAG, "own audio capture unavailable → the recogniser's microphone");
                audio = null;
            }
        }
    }

    public void start() {
        Log.d(TAG, "start " + (simulated ? "SIMULATED" : "real") + " sdk=" + Build.VERSION.SDK_INT + " locale=" + Locale.getDefault()
            + (audio != null ? " (captured " + (audio.size() / (DictationAudio.SAMPLE_RATE * 2 / 1000)) + " ms already)" : ""));
        if (simulated) {
            startSimulation();
        } else {
            if (audio == null) prepareCapture();
            candidates = DictationLanguages.collect(context, currentAccount, dialogId);
            asrRoute = route != null && audio != null;
            if (asrRoute) {
                startAsr();
                return;
            }
            if (route != null) {
                finish("microphone error"); // no capture of our own for tinyasr
                return;
            }
            if (!DictationAsr.isGoogleFallback()) {
                finish("speech recognition unavailable"); // no models, and the system's service isn't allowed
                return;
            }
            if (audio != null) {
                DictationLid.preload(context);
                handler.postDelayed(lidTick, LID_PERIOD);
            }
            Log.d(TAG, "language candidates " + candidates);
            useLanguage(candidates.isEmpty() ? null : candidates.get(0), "start");
            startSession();
        }
    }

    /** Stop listening, deliver the final text. */
    public void stop() {
        if (finished) return;
        stopRequested = true;
        Log.d(TAG, "stop requested (session " + sessionSeq + ")");
        if (simulated) {
            simStop();
            return;
        }
        if (asrRoute) {
            stopAsr();
            return;
        }
        if (transcript.sessionEmpty()) {
            // the session just restarted and heard nothing: no final will come worth waiting for
            Log.d(TAG, "stop: current session is empty → finish now");
            transcript.endSession(sessionSeq, "stop-empty");
            finish(null);
            return;
        }
        try {
            if (recognizer != null) recognizer.stopListening();
        } catch (Exception e) {
            Log.e(TAG, "stopListening", e);
        }
        // the final onResults normally lands within a few hundred ms; don't hang on it
        handler.postDelayed(() -> {
            Log.d(TAG, "stop: no final within 1.6 s, keeping the partial");
            transcript.endSession(sessionSeq, "stop-timeout");
            finish(null);
        }, 1600);
    }

    public void cancel() {
        finished = true;
        handler.removeCallbacksAndMessages(null);
        if (asr != null) asr.cancel();
        destroyRecognizer();
        closeAudio();
    }

    private void finish(String error) {
        if (finished) return;
        finished = true;
        handler.removeCallbacksAndMessages(null);
        if (asr != null) asr.cancel();
        destroyRecognizer();
        closeAudio();
        if (cleaningRequest >= 0) ConnectionsManager.getInstance(currentAccount).cancelRequest(cleaningRequest, true);
        final String text = asrRoute ? asrText : shown(transcript.text());
        Log.d(TAG, "finish error=" + error + " sessions=" + sessionSeq + " chars=" + text.length());
        listener.onStopped(text, error);
    }

    private void emit() {
        listener.onText(shown(transcript.text()));
        scheduleNetworkEnhance();
    }

    // ---------------------------------------------------------------- tinyasr

    private void startAsr() {
        asrLid = DictationAsr.isAutoDetect();
        if (asrLid) {
            DictationLid.ensureForAsr(context);
            final String last = DictationLid.lastLanguage();
            final DictationAsr.Route saved = last != null ? DictationAsr.routeFor(last, route) : null;
            if (saved != null) route = saved;
            handler.postDelayed(asrLidTick, LID_PERIOD);
        } else {
            shownLanguage(route.first()); // chosen by hand
        }
        Log.d(TAG, "tinyasr route: " + route + " (candidates " + candidates + ", last sure " + DictationLid.lastLanguage() + ")");
        runAsr(route);
    }

    /** A session on {@code r} recognizing the whole capture; it replaces the current one once its model is ready. */
    private void runAsr(DictationAsr.Route r) {
        final int epoch = ++asrEpoch;
        route = r;
        DictationAsr.whenReady(r.model, ok -> {
            if (finished || epoch != asrEpoch) return;
            if (!ok) {
                finish("speech model download failed");
                return;
            }
            if (asr != null) asr.cancel();
            asr = new DictationAsr.Session(audio, r, (committed, partial, join, openLen) -> {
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
            asr.start(0); // the whole capture, also what was heard while the models were loading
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
        runAsr(new DictationAsr.Route(m, lang, candidates));
    }

    private String shownLanguage;

    /** The language button's language: once words come, the one they're recognized in (and each switch after). */
    private void shownLanguage(String lang) {
        if (lang == null || DictationLanguages.sameLanguage(lang, shownLanguage)) return;
        shownLanguage = lang;
        listener.onLanguage(lang);
    }

    private void stopAsr() {
        if (asrLid && !asrLidConfirmed && !asrLidFinal && DictationLid.isReady() && audio != null) {
            // the language wasn't sure while recording: one verdict on all of it (a short phrase can't wait for more)
            asrLidFinal = true;
            final int epoch = asrEpoch;
            audio.stop();
            DictationLid.predict(audio.copy(0, audio.size()), 500, (probs, ms, speechMs) -> {
                if (finished || epoch != asrEpoch) return;
                final float minP = Math.min(.6f, DictationLid.minConfidence(speechMs));
                final DictationLid.Verdict v = DictationLid.verdict(probs, minP);
                // a language no model knows (or a sure "other"): Google hears all of it, if there's a keyboard language
                if (v != null && (v.sure || "other".equals(v.lang) && v.p >= minP) && ("other".equals(v.lang) || DictationAsr.routeFor(v.lang, route) == null)) {
                    Log.d(TAG, "tinyasr stop: tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " → Google?");
                    googleAfterStop = true;
                    if (handOverToGoogle(v.lang)) {
                        // the feed ends with the capture (stopped above): sessions go on until Google has heard it all;
                        // never longer than the capture itself and 10 s more
                        final long capturedMs = audio != null ? audio.size() / (DictationAudio.SAMPLE_RATE * 2 / 1000) : 0;
                        handler.postDelayed(() -> {
                            if (!finished) finish(null);
                        }, capturedMs + 10_000);
                        return;
                    }
                    googleAfterStop = false;
                }
                DictationAsr.Route r = null;
                if (v != null && v.sure) {
                    r = DictationAsr.routeFor(v.lang, route);
                    if (r != null) {
                        DictationLid.saveLanguage(v.lang);
                        shownLanguage(v.lang);
                    }
                } else if (v != null) {
                    r = DictationAsr.routeAmong(DictationLid.languages(), probs, route);
                    if (r != null) shownLanguage(r.first());
                }
                Log.d(TAG, "tinyasr stop: tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " → " + (r != null ? r : "-"));
                if (r != null && !(r.model == route.model && r.langs.equals(route.langs))) {
                    runAsr(r); // finishes once started (stopRequested)
                } else {
                    finishAsr();
                }
            });
            return;
        }
        finishAsr();
    }

    /**
     * user 11-14: tinylid is sure the speech is in a language no downloaded model knows ({@code lid}: its code, or
     * "other"). With "Fallback to Google" the system recogniser takes over, hearing the capture again from its start —
     * in one of the language candidates (app / keyboard / device) only: the one tinylid named, else the first candidate
     * no model knows. Google's service can't detect a language itself (it refuses its language-ID extras), so without
     * such a candidate tinyasr stays. Needs API 33+ to be fed our own capture.
     * @return handed over
     */
    private boolean handOverToGoogle(String lid) {
        if (!DictationAsr.isGoogleFallback() || !Dictation.isAvailable() || Build.VERSION.SDK_INT < 33 || audio == null) return false;
        // user 11-14: every candidate no model knows; Google detects among them (the one tinylid named first)
        final ArrayList<String> uncovered = new ArrayList<>();
        for (String c : candidates) {
            if (DictationAsr.routeFor(baseCode(c), route) == null) uncovered.add(c);
        }
        if (uncovered.isEmpty()) return false;
        final String named = lid != null && !"other".equals(lid) ? DictationLanguages.match(uncovered, lid) : null;
        if (named != null) {
            uncovered.remove(named);
            uncovered.add(0, named);
        }
        final String tag = uncovered.get(0);
        googleDetect = uncovered.size() > 1 ? uncovered : null;
        Log.d(TAG, "tinyasr → Google in " + tag + (googleDetect != null ? " detecting among " + googleDetect : "") + " (tinylid: " + lid + ", no model for it)");
        asrEpoch++; // the tinyasr session's late text is dropped
        if (asr != null) {
            asr.cancel();
            asr = null;
        }
        handler.removeCallbacks(asrLidTick);
        asrRoute = false;
        asrText = "";
        listener.onText("", 0); // the words heard in the wrong language go; Google's come in their place
        shownLanguage(tag);
        useLanguage(tag, "tinylid: no model");
        replayFrom = 0;
        lidFrom = 0;
        startSession();
        return true;
    }

    /** handed over to Google after the stop: it goes on over the whole capture (a session ends at each pause) */
    private boolean googleAfterStop;

    /** after the stop, Google hasn't heard all of the capture yet (handed over from tinyasr at the stop) */
    private boolean moreCaptured() {
        return googleAfterStop && feed != null && audio != null && feed.position() < audio.size() - DictationAudio.SAMPLE_RATE * 2 / 10;
    }

    /** the languages Google may detect among after a hand-over (API 34+), or null: {@link #lang} alone */
    private ArrayList<String> googleDetect;

    /** "zh-CN" → "zh" (tinyasr's models are keyed by the base language) */
    private static String baseCode(String tag) {
        return Locale.forLanguageTag(tag.replace('_', '-')).getLanguage();
    }

    private void finishAsr() {
        if (asr == null) {
            // still downloading: stopped once the models are there (runAsr), the capture ends now
            if (audio != null) audio.stop();
            return;
        }
        asr.finish(() -> finish(null));
    }

    // user 11-14: tinylid answers at 1, 2, 5 and 10 s of speech, and after every pause with new speech since its last answer
    private static final int[] ASR_LID_STEPS = {1000, 2000, 5000, 10000};
    private static final int ASR_LID_PAUSE_GROWTH_MS = 100; // less new speech than this over a tick: a pause
    private int asrLidPrevSpeechMs, asrLidAnsweredMs;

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
                final boolean step = asrLidStep >= 0 && asrLidStep < ASR_LID_STEPS.length && speechMs >= ASR_LID_STEPS[asrLidStep];
                final boolean pause = speechMs >= ASR_LID_STEPS[0] && speechMs - asrLidPrevSpeechMs < ASR_LID_PAUSE_GROWTH_MS
                    && speechMs - asrLidAnsweredMs >= ASR_LID_PAUSE_GROWTH_MS;
                asrLidPrevSpeechMs = speechMs;
                if (!step && !pause) {
                    asrLidBusy = false;
                    return;
                }
                DictationLid.predict(pcm, 0, (probs, ms, heardMs) -> {
                    asrLidBusy = false;
                    if (probs == null) return;
                    asrLidAnsweredMs = heardMs;
                    asrLidStep = nextAsrLidStep(heardMs);
                    Log.d(TAG, "tinyasr: tinylid " + (pause && !step ? "after a pause" : "at a step"));
                    onAsrLid(probs, ms, heardMs);
                });
            });
        }
    };

    private static int nextAsrLidStep(int speechMs) {
        for (int i = 0; i < ASR_LID_STEPS.length; i++) {
            if (ASR_LID_STEPS[i] > speechMs) return i;
        }
        return ASR_LID_STEPS.length; // no more steps: pauses only
    }

    private void onAsrLid(float[] probs, long ms, int speechMs) {
        if (finished || stopRequested) return;
        final DictationLid.Verdict v = DictationLid.verdict(probs, DictationLid.minConfidence(speechMs));
        Log.d(TAG, "tinyasr: tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " (route " + route + ")");
        // "other" is never a sure verdict (no language to switch to), but as sure a "other" means: not ours — Google's
        if (v != null && !v.sure && "other".equals(v.lang) && v.p >= DictationLid.minConfidence(speechMs)) {
            handOverToGoogle(v.lang);
            return;
        }
        if (v == null || !v.sure) return;
        final DictationAsr.Route r = DictationAsr.routeFor(v.lang, route);
        if (r == null) { // a language no model knows: Google's recogniser in a keyboard language, else stay
            handOverToGoogle(v.lang);
            return;
        }
        if (r.model == route.model && r.langs.equals(route.langs)) {
            asrLidConfirmed = true;
            DictationLid.saveLanguage(v.lang);
            shownLanguage(v.lang);
            return;
        }
        if (asrLidConfirmed && v.p < DictationLid.SWITCH_CONFIRMED) return;
        asrLidConfirmed = true;
        DictationLid.saveLanguage(v.lang);
        shownLanguage(v.lang);
        Log.d(TAG, "tinyasr: switching to " + r);
        runAsr(r);
    }

    // ---------------------------------------------------------------- network text cleanup
    //
    // The network recogniser returns no punctuation (formatting is offline-only). While it runs, once the text has not
    // changed for 2 s, the stretch not cleaned yet goes through messages.composeMessageWithAI with the "voice" tone
    // (punctuation, filler words, repetitions); the result is shown in its place. Each stretch goes once: they are
    // anchored in the recogniser's own text, and a stretch the recogniser revises afterwards is shown as it is again.

    private static final long NETWORK_ENHANCE_PAUSE = 2000;

    private static class Cleaned {
        final int from;
        final String original, cleaned;

        Cleaned(int from, String original, String cleaned) {
            this.from = from;
            this.original = original;
            this.cleaned = cleaned;
        }
    }

    private final ArrayList<Cleaned> cleaned = new ArrayList<>();
    private int cleanedUpTo;       // in the recogniser's text: everything before is cleaned or not to be cleaned
    private boolean cleaningBusy, networkMode;
    private int cleaningRequest = -1;

    /** The recogniser's text with the cleaned stretches in place of their originals (where they still match). */
    private String shown(String raw) {
        if (cleaned.isEmpty()) return raw;
        final StringBuilder out = new StringBuilder();
        int pos = 0;
        for (Cleaned c : cleaned) {
            if (c.from < pos || !raw.startsWith(c.original, c.from)) continue;
            out.append(raw, pos, c.from).append(c.cleaned);
            pos = c.from + c.original.length();
        }
        return out.append(raw, Math.min(pos, raw.length()), raw.length()).toString();
    }

    private final Runnable networkEnhance = this::networkEnhance;

    private void scheduleNetworkEnhance() {
        handler.removeCallbacks(networkEnhance);
        if (networkMode && !finished && !stopRequested) handler.postDelayed(networkEnhance, NETWORK_ENHANCE_PAUSE);
    }

    private void networkEnhance() {
        if (finished || stopRequested || !networkMode || cleaningBusy) return;
        final String raw = transcript.text();
        if (cleanedUpTo >= raw.length()) return;
        final int from = cleanedUpTo;
        final String piece = raw.substring(from);
        final String core = piece.trim();
        if (core.split("\\s+").length < 2) return;
        final int lead = piece.indexOf(core);
        final String leading = piece.substring(0, lead), trailing = piece.substring(lead + core.length());
        final TLRPC.TL_messages_composeMessageWithAI req = new TLRPC.TL_messages_composeMessageWithAI();
        req.text = new TLRPC.TL_textWithEntities();
        req.text.text = core;
        req.tone = TL_aicompose.InputAiComposeTone.fromDefault("voice");
        cleaningBusy = true;
        final long t0 = SystemClock.elapsedRealtime();
        Log.d(TAG, "clean (voice) " + core.length() + " chars from " + from + ": " + DictationTranscript.clip(core));
        cleaningRequest = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            cleaningBusy = false;
            cleaningRequest = -1;
            if (finished) return;
            if (res == null || res.result_text == null || TextUtils.isEmpty(res.result_text.text)) {
                Log.d(TAG, "clean failed: " + (err != null ? err.text : null));
                return;
            }
            Log.d(TAG, "clean done in " + (SystemClock.elapsedRealtime() - t0) + " ms: " + DictationTranscript.clip(res.result_text.text));
            // only if the recogniser hasn't changed that stretch meanwhile
            if (!transcript.text().startsWith(piece, from)) return;
            cleaned.add(new Cleaned(from, piece, leading + res.result_text.text.trim() + trailing));
            cleanedUpTo = from + piece.length();
            emit();
        });
    }

    /** A session starts: with our own capture, the network recogniser's text from here on gets cleaned. */
    private void onRouteForCleaning() {
        final boolean network = audio != null;
        if (network == networkMode) return;
        networkMode = network;
        handler.removeCallbacks(networkEnhance);
        // text produced so far came from the other recogniser (or was cleaned already): not this mode's to clean
        cleanedUpTo = Math.max(cleanedUpTo, network ? transcript.committedText().length() : transcript.text().length());
    }

    // ---------------------------------------------------------------- shared handlers (real + simulated)

    private void handlePartial(int id, String text) {
        if (finished) return;
        // after stop: partials still feed the transcript (a timeout keeps the newest), but never reach the field —
        // only the final (onStopped) writes there, so no late partial lands after the final text
        if (transcript.onPartial(id, text) && !stopRequested) emit();
        if (text != null && !text.trim().isEmpty()) shownLanguage(lang);
    }

    /** Drops this session and hears its audio again from where it began, in {@code tag}. */
    private void reroute(int id, String tag, String why) {
        if (externalAudio != null) { // [VOICE-LIVE] the live transcript keeps its start language
            Log.d(TAG, "live transcript: no switch to " + tag + " (" + why + ")");
            return;
        }
        useLanguage(tag, why);
        shownLanguage(tag);
        replayFrom = sessionAudioFrom;
        lidFrom = sessionAudioFrom;
        lidEpoch++;
        stretchSpeechMs = 0;
        lockLogged = false;
        lidAgree = 0;
        lidAgreeLanguage = null;
        discardedSession = id;
        // no emit: the field keeps showing this session's text until the replay's first result replaces it (no blink)
        transcript.discardSession(id);
        destroyRecognizer();
        handler.post(() -> {
            if (!finished && !stopRequested && sessionSeq == id) startSession();
        });
    }

    private void handleFinal(int id, String text) {
        if (finished || id == discardedSession) return;
        final boolean current = transcript.isOpen(id);
        Log.d(TAG, "session " + id + " onResults " + DictationTranscript.clip(text) + (current ? "" : " (stale)"));
        if (!current) return;
        if (transcript.onFinal(id, text)) emit();
        lastSessionEnd = SystemClock.elapsedRealtime();
        if (stopRequested && !moreCaptured()) {
            finish(null);
        } else {
            restart(id, 0);
        }
    }

    private void handleSegment(int id, String text) {
        if (finished) return;
        Log.d(TAG, "session " + id + " segment " + DictationTranscript.clip(text));
        if (transcript.onSegment(id, text)) emit();
    }

    /** @return true when handled as a quiet end that should simply restart */
    private void handleError(int id, int error) {
        if (finished || id == discardedSession) return;
        final boolean current = transcript.isOpen(id) || id == sessionSeq;
        Log.d(TAG, "session " + id + " onError " + error + " (" + errorName(error) + ")" + (current ? "" : " (stale, ignored)") + " stop=" + stopRequested
            + " after " + (SystemClock.elapsedRealtime() - sessionStartTime) + " ms");
        if (!current) return;
        if (transcript.sessionEmpty() && SystemClock.elapsedRealtime() - sessionStartTime < 1000
            && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            replayFrom = sessionAudioFrom; // failed before hearing anything (BUSY…): the retry starts at the same audio
        }
        transcript.endSession(id, "error " + error);
        emit();
        lastSessionEnd = SystemClock.elapsedRealtime();
        if (stopRequested && !moreCaptured()) {
            finish(null);
            return;
        }
        if (simulated) {
            return; // the script restarts by itself
        }
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            // silence: keep listening (the user stops explicitly). A recogniser that bounces NO_MATCH instantly gets a short,
            // growing back-off so it can't spin (and beep) in a tight loop.
            final boolean instant = SystemClock.elapsedRealtime() - sessionStartTime < 1000;
            quickNoMatch = instant ? quickNoMatch + 1 : 0;
            restart(id, instant ? Math.min(1000, 120L * quickNoMatch) : 0);
            return;
        }
        if (error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED && disconnectRetries < 4) {
            // the service was still tearing down — fresh instance after a beat
            disconnectRetries++;
            destroyRecognizer();
            restart(id, 300);
            return;
        }
        if ((error == 12 || error == 13) && langAttempt < 2) {
            // LANGUAGE_NOT_SUPPORTED / UNAVAILABLE → the recogniser's default language, then en-US
            langAttempt++;
            destroyRecognizer();
            restart(id, 60);
            return;
        }
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
            destroyRecognizer();
            restart(id, 250);
            return;
        }
        finish(errorText(error));
    }

    private void restart(int fromSession, long delay) {
        if (finished || stopRequested && !moreCaptured() || simulated) return; // the simulation script opens its own sessions
        handler.postDelayed(() -> {
            if (finished || stopRequested && !moreCaptured() || sessionSeq != fromSession) return;
            startSession();
        }, delay);
    }

    // ---------------------------------------------------------------- real recogniser

    private String languageTag() {
        if (langAttempt == 0) {
            return lang;
        }
        return langAttempt == 2 ? "en-US" : null;
    }

    // ---------------------------------------------------------------- language routing

    private void useLanguage(String tag, String why) {
        langAttempt = 0;
        lang = tag;
        Log.d(TAG, "language " + tag + " (" + why + ")");
    }

    // ---------------------------------------------------------------- tinylid

    private static final long LID_PERIOD = 700;
    private static final int LID_MIN_SPEECH_MS = 2000;
    private static final int LID_MIN_NEW_BYTES = DictationAudio.SAMPLE_RATE * 2 / 2;  // 0.5 s more audio per run
    private static final int LID_MAX_BYTES = DictationAudio.SAMPLE_RATE * 2 * 30;     // the model sees 30 s at most
    private boolean lidBusy;
    // tinylid hears the current language's stretch: from the dictation's start, or from where the last re-route replayed
    private int lidFrom, lidEpoch, lidLastSize;
    private String lidConfirmed; // the language tinylid switched to, this dictation
    private int lidAgree;        // consecutive strong verdicts for lidAgreeLanguage
    private int stretchSpeechMs; // speech (pauses cut) heard in the current language since it was chosen

    private static final int SWITCH_LOCK_SPEECH_MS = 5000;
    private boolean lockLogged;

    /**
     * After 5 s of speech in the current language, the language stays: switching then would throw away (and replay) a
     * lot of text over a late, doubtful verdict. Speech time only: pauses don't count (the tinylid demo's measure).
     */
    private boolean languageLocked() {
        final int ms = stretchSpeechMs; // speech only, measured every ~0.7 s (without our own audio there's nothing to replay)
        if (ms < SWITCH_LOCK_SPEECH_MS) return false;
        if (!lockLogged) {
            lockLogged = true;
            Log.d(TAG, "language locked: " + ms + " ms of speech in " + lang);
        }
        return true;
    }
    private String lidAgreeLanguage;

    private final Runnable lidTick = new Runnable() {
        @Override
        public void run() {
            if (finished) return;
            handler.postDelayed(this, LID_PERIOD);
            if (lidBusy || stopRequested || audio == null) return;
            final int epoch = lidEpoch;
            final int size = audio.size();
            if (size - lidLastSize < LID_MIN_NEW_BYTES) return;
            lidLastSize = size;
            lidBusy = true;
            final int from = Math.max(lidFrom, size - LID_MAX_BYTES);
            if (!DictationLid.isReady() || !DictationLid.hasConfusablePair(candidates) || languageSwitches >= 3) {
                // no tinylid here: only the speech time, for the switch lock
                DictationLid.measureSpeech(audio.copy(from, size), speechMs -> {
                    lidBusy = false;
                    if (epoch == lidEpoch) stretchSpeechMs = speechMs;
                });
                return;
            }
            DictationLid.predict(audio.copy(from, size), LID_MIN_SPEECH_MS, (probs, ms, speechMs) -> {
                lidBusy = false;
                if (epoch == lidEpoch) stretchSpeechMs = speechMs;
                if (probs != null) onLid(epoch, probs, ms, speechMs);
            });
        }
    };

    private void onLid(int epoch, float[] probs, long ms, int speechMs) {
        final int id = sessionSeq;
        if (finished || stopRequested || epoch != lidEpoch || discardedSession == id) return;
        final String[] langs = DictationLid.languages();
        int top = 0;
        for (int i = 1; i < probs.length; i++) if (probs[i] > probs[top]) top = i;
        // narrowed to the candidates
        float sum = 0, best = 0;
        String bestTag = null;
        final StringBuilder log = new StringBuilder();
        for (String c : candidates) {
            float p = 0;
            for (int i = 0; i < langs.length; i++) {
                if (DictationLanguages.sameLanguage(langs[i], c)) p += probs[i];
            }
            sum += p;
            if (p > best) {
                best = p;
                bestTag = c;
            }
            log.append(' ').append(c).append('=').append(String.format(Locale.US, "%.2f", p));
        }
        final float share = sum > 0 ? best / sum : 0;
        Log.d(TAG, "session " + id + " tinylid " + speechMs + " ms speech in " + ms + " ms: top " + langs[top]
            + String.format(Locale.US, " %.2f", probs[top]) + " |" + log + " → " + bestTag + String.format(Locale.US, " %.2f", share) + " current=" + lang);
        if (bestTag == null || "nospeech".equals(langs[top]) || "other".equals(langs[top]) || sum < .3f) return;
        float raw = 0;
        for (int i = 0; i < langs.length; i++) {
            if (DictationLanguages.sameLanguage(langs[i], bestTag)) raw += probs[i];
        }
        // the share among the candidates alone isn't enough (English heard as "yi .4, ru .2" made Russian .89 of the
        // three): the language itself has to be likely, more so against text that already showed the current language
        final boolean strong = !DictationLanguages.sameLanguage(bestTag, lang) && share >= .8f && raw >= .6f;
        lidAgree = strong && DictationLanguages.sameLanguage(bestTag, lidAgreeLanguage) ? lidAgree + 1 : strong ? 1 : 0;
        lidAgreeLanguage = strong ? bestTag : null;
        if (lidAgree < 2) return;
        // confident over 2 s of speech that the recogniser's language is wrong: tinylid's language, and it holds
        if (languageLocked()) return;
        lidConfirmed = bestTag;
        languageSwitches++;
        reroute(id, bestTag, "tinylid");
    }

    /** The system's default (network) recogniser; the on-device one is never used. */
    private boolean ensureRecognizer() {
        if (recognizer != null) {
            return true; // reuse: restarting an existing instance is much faster than a new bind
        }
        try {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context);
            }
        } catch (Exception e) {
            Log.e(TAG, "create recognizer", e);
            recognizer = null;
        }
        return recognizer != null;
    }

    private void startSession() {
        if (finished) return;
        if (!ensureRecognizer()) {
            finish("speech recognition unavailable on this device");
            return;
        }
        final int id = ++sessionSeq;
        transcript.beginSession(id);
        onRouteForCleaning();
        sessionStartTime = SystemClock.elapsedRealtime();
        Log.d(TAG, "session " + id + " start lang=" + languageTag()
            + (lastSessionEnd > 0 ? " gap=" + (sessionStartTime - lastSessionEnd) + "ms" : ""));
        recognizer.setRecognitionListener(new SessionListener(id));
        final Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        final String lang = languageTag();
        if (lang != null) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        }
        intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        // after a hand-over from tinyasr: Google detects among the keyboard languages no model knows (a refusal retries
        // without it: langAttempt > 0)
        if (googleDetect != null && langAttempt == 0 && Build.VERSION.SDK_INT >= 34) {
            intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true);
            intent.putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, googleDetect);
            intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED);
            intent.putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, googleDetect);
        }
        if (audio != null) {
            // from where the previous feed stopped (no gap between sessions), or a replay after a language switch
            final int from = replayFrom >= 0 ? replayFrom : feed != null ? feed.position() : 0;
            replayFrom = -1;
            if (feed != null) feed.close();
            feed = audio.feed(from, true);
            sessionAudioFrom = from;
            if (feed != null) {
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, feed.source());
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, DictationAudio.SAMPLE_RATE);
                Log.d(TAG, "session " + (sessionSeq) + " audio from " + (from * 1000L / (DictationAudio.SAMPLE_RATE * 2)) + " ms"
                    + " (captured " + (audio.size() * 1000L / (DictationAudio.SAMPLE_RATE * 2)) + " ms)");
            }
        }
        // the network recogniser formats nothing and detects no language: Google's service refuses both online, the public
        // extras and its private ones alike (com.google.recognition.extra.ENABLE_TEXT_FORMATTING, …extras.ENABLE_LANG_ID)
        if (audio == null) {
            // the recogniser's own microphone: long sessions, every restart is a gap
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000);
        }
        // our own audio: restarts are gapless, so a session ends at each pause
        if (Build.VERSION.SDK_INT >= 33) {
            intent.putExtra(RecognizerIntent.EXTRA_HIDE_PARTIAL_TRAILING_PUNCTUATION, false);
            intent.putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, false);
        }
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            Log.e(TAG, "startListening", e);
            finish("speech recognition failed to start");
        }
    }

    /** One listener per session: everything it receives is tagged with its id. */
    private class SessionListener implements RecognitionListener {
        final int id;
        long lastPartialLog;

        SessionListener(int id) {
            this.id = id;
        }

        @Override public void onReadyForSpeech(Bundle params) {
            disconnectRetries = 0;
            Log.d(TAG, "session " + id + " ready in " + (SystemClock.elapsedRealtime() - sessionStartTime) + " ms");
        }
        @Override public void onBeginningOfSpeech() {
            quickNoMatch = 0;
            Log.d(TAG, "session " + id + " speech begins");
        }
        @Override public void onRmsChanged(float rmsdB) {
            if (id != sessionSeq || finished || audio != null) return;
            // typical range −2 … 10 dB
            listener.onLevel(Math.max(0f, Math.min(1f, (rmsdB + 2f) / 12f)));
        }
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEndOfSpeech() {
            Log.d(TAG, "session " + id + " end of speech");
        }
        @Override public void onError(int error) {
            handleError(id, error);
        }
        @Override public void onResults(Bundle results) {
            handleFinal(id, best(results));
        }
        @Override public void onPartialResults(Bundle partialResults) {
            final String b = best(partialResults);
            if (b == null) return;
            final long now = SystemClock.elapsedRealtime();
            if (now - lastPartialLog > 400 || id != sessionSeq) {
                lastPartialLog = now;
                Log.d(TAG, "session " + id + " partial " + DictationTranscript.clip(b) + (id != sessionSeq ? " (stale)" : ""));
            }
            handlePartial(id, b);
        }
        @Override public void onSegmentResults(Bundle segmentResults) {
            handleSegment(id, best(segmentResults));
        }
        @Override public void onEndOfSegmentedSession() {
            Log.d(TAG, "session " + id + " end of segmented session");
            handleFinal(id, "");
        }
        @Override public void onEvent(int eventType, Bundle params) {}
    }

    private static String best(Bundle b) {
        if (b == null) return null;
        final ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty()) return null;
        return list.get(0);
    }

    private static String errorName(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "NETWORK_TIMEOUT";
            case SpeechRecognizer.ERROR_NETWORK: return "NETWORK";
            case SpeechRecognizer.ERROR_AUDIO: return "AUDIO";
            case SpeechRecognizer.ERROR_SERVER: return "SERVER";
            case SpeechRecognizer.ERROR_CLIENT: return "CLIENT";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "SPEECH_TIMEOUT";
            case SpeechRecognizer.ERROR_NO_MATCH: return "NO_MATCH";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "BUSY";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "PERMISSIONS";
            case 10: return "TOO_MANY_REQUESTS";
            case 11: return "SERVER_DISCONNECTED";
            case 12: return "LANGUAGE_NOT_SUPPORTED";
            case 13: return "LANGUAGE_UNAVAILABLE";
            default: return "?";
        }
    }

    private static String errorText(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: return "microphone error";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "no connection for speech recognition";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "microphone permission needed";
            case 12:
            case 13: return "speech recognition language unavailable";
            default: return "speech recognition stopped (" + error + ")";
        }
    }

    private void destroyRecognizer() {
        if (recognizer != null) {
            try {
                recognizer.cancel();
            } catch (Exception ignore) {}
            try {
                recognizer.destroy();
            } catch (Exception ignore) {}
            recognizer = null;
        }
    }

    private void closeAudio() {
        if (feed != null) {
            feed.close();
            feed = null;
        }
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
                Log.d(TAG, "session " + id + " start (simulated)");
            });
            if (s == 2) {
                // a late, stale final of session 2 lands right after session 3 started — must be ignored
                at(60, () -> handleFinal(2, "I recorded it this morning on my way to the office."));
            }
            if (body.equals("~")) {
                at(5000, () -> handleError(id, SpeechRecognizer.ERROR_NO_MATCH));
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
