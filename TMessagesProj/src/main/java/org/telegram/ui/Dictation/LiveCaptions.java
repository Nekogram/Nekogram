// [DICTATION] Live captions in group calls: each participant's incoming audio (by audio ssrc, from tgcalls) through its
// own tinyasr stream. A stream opens when someone starts speaking and closes after a while of silence, so a call
// of many quiet participants costs nothing; the text comes back sentence by sentence.
//
// Language (with Auto-Detect): each speaker's stream starts in the last language tinylid was sure of for them in this
// call (the user's own: of their last dictation; at first: the call's route). tinylid hears every speech as it grows (at
// 1, 2, 5, 10, 20 s of it, sure at 85 / 75 / 60%); a sure language other than the stream's replays the current sentence
// in it, and becomes that speaker's language (once sure within a speech, another needs 80%). A language whose model
// isn't loaded yet is loaded for the next verdict. A speaker's language has a rating, the speech tinylid was sure is in
// it (up to 30 s): another language takes over only once it was heard for a quarter as long with no verdict for theirs
// in between, so a long Russian speaker isn't moved to Ukrainian by one phrase.
package org.telegram.ui.Dictation;

import android.content.Context;
import android.util.SparseArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.voip.NativeInstance;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class LiveCaptions {

    private static final int SAMPLE_RATE = 16000;
    private static final int POLL_MS = 60;
    private static final int MAX_STREAMS = 4;            // speakers recognized at once
    private static final float VOICE_RMS = 400f;         // PCM16 RMS a chunk needs to count as speech (≈ -38 dBFS)
    private static final long CLOSE_AFTER_SILENCE = 6000; // ms
    private static final long SENTENCE_AFTER_SILENCE = 1600; // ms: ends the sentence when the end-of-turn head doesn't
    private static final int PRE_ROLL = SAMPLE_RATE / 2 * 2; // bytes: the half second before speech starts goes in too
    private static final int MAX_SENTENCE = 180;         // chars: a longer monologue goes on in a new bubble
    private static final int LID_MIN_NEW_BYTES = SAMPLE_RATE / 2 * 2; // 0.5 s more audio before tinylid hears it again
    private static final int LID_MAX_BYTES = SAMPLE_RATE * 2 * 60;      // a speech's audio kept for tinylid at most
    private static final int RATING_MAX = 30000;       // ms of speech a speaker's language rating grows to
    private static final int RATING_SWITCH_SHARE = 4;  // another language needs 1/4 of the rating: 7.5 s against 30 s

    public static final int STATE_LOADING = 0, STATE_READY = 1, STATE_FAILED = 2;
    /** The ssrc the user's own (processed) microphone audio comes under. */
    public static final int SSRC_SELF = 0;

    public interface Listener {
        /** Main thread: sentence {@code id} of the participant with audio {@code ssrc} reads {@code text} (final words
         *  and the open ones after them); {@code ended}: nothing more comes to it. */
        void onCaption(int ssrc, long id, String text, boolean ended);

        /** Main thread: the model is loading (maybe downloading), ready, or unavailable. */
        void onState(int state);

        /** Worker thread: the user's microphone is muted — the audio still captured then (muted speech detection)
         *  is not theirs to caption. */
        boolean isSelfMuted();
    }

    /** The server has speech models (else captions don't exist at all). */
    public static boolean isAvailable() {
        return DictationAsr.isUsable();
    }

    public static boolean isEnabled() {
        return isAvailable() && MessagesController.getGlobalMainSettings().getBoolean("asr_live_captions", false);
    }

    public static void setEnabled(boolean on) {
        MessagesController.getGlobalMainSettings().edit().putBoolean("asr_live_captions", on).apply();
    }

    private final Listener listener;
    private final ConcurrentLinkedQueue<Runnable> lidResults = new ConcurrentLinkedQueue<>(); // to the worker
    private boolean autoDetect;
    private volatile boolean running;
    private Thread thread;
    private long nextId = 1;

    public LiveCaptions(Listener listener) {
        this.listener = listener;
    }

    public void start(Context context, int currentAccount, long dialogId) {
        if (running) return;
        running = true;
        final DictationAsr.Route route = DictationAsr.route(DictationLanguages.collect(context, currentAccount, dialogId));
        autoDetect = DictationAsr.isAutoDetect();
        if (autoDetect) DictationLid.ensureForAsr(context);
        FileLog.d("Dictation: live captions: " + route + (autoDetect ? ", tinylid" : ""));
        listener.onState(STATE_LOADING);
        DictationAsr.whenReady(route.model, ok -> {
            if (!running) return;
            listener.onState(ok ? STATE_READY : STATE_FAILED);
            if (!ok) {
                running = false;
                return;
            }
            NativeInstance.setIncomingAudioCapture(true);
            thread = new Thread(() -> run(route), "LiveCaptions");
            thread.start();
        });
    }

    public void stop() {
        if (!running) return;
        running = false;
        if (thread != null) {
            thread.interrupt();
            thread = null;
        }
        try {
            NativeInstance.setIncomingAudioCapture(false);
        } catch (Throwable ignore) {
        }
    }

    public boolean isRunning() {
        return running;
    }

    // ---------------------------------------------------------------- worker

    /** One participant's speech: the tinyasr stream while they talk, and the sentence its text goes to. */
    private final class Speaker implements DictationAsr.Stream.Listener {
        final int ssrc;
        final byte[] preRoll = new byte[PRE_ROLL];
        int preRollSize;
        DictationAsr.Stream stream;
        long lastVoice;
        long id;
        int from;            // where the current sentence starts in the stream's committed text
        int committedLength;
        boolean settled;     // no open words
        String text = "";    // the current sentence's text as shown

        String lang;         // the last language tinylid was sure of for them (null: the call's route)
        int rating;          // [CAPTIONS-RATING] ms of their speech tinylid was sure is in lang (up to RATING_MAX)
        String rival;        // another language tinylid was sure of since its last verdict for lang
        int rivalRating;     // ms of speech heard as rival; at rating / RATING_SWITCH_SHARE it becomes lang
        int lidCounted;      // ms of this speech already counted in a rating
        final ByteArrayOutputStream speech = new ByteArrayOutputStream();   // this speech (stream) so far, for tinylid
        final ByteArrayOutputStream sentence = new ByteArrayOutputStream(); // the current sentence, for a replay
        int generation;      // the stream's: a verdict on an older one is dropped
        int lidStep;         // tinylid's next step (DictationLid.STEPS), −1: no more this speech
        int lidLastSize;
        boolean lidBusy, lidSure;
        int texts;           // onText calls

        Speaker(int ssrc) {
            this.ssrc = ssrc;
        }

        void opened() {
            generation++;
            speech.reset();
            sentence.reset();
            lidStep = autoDetect ? 0 : -1;
            lidLastSize = 0;
            lidCounted = 0;
            lidSure = false;
        }

        void heard(byte[] pcm, int offset, int length) {
            if (lidStep < 0 || !DictationLid.isReady()) return;
            if (speech.size() > LID_MAX_BYTES) { // that long without 20 s of speech: no verdicts this speech
                lidStep = -1;
                speech.reset();
                sentence.reset();
                return;
            }
            speech.write(pcm, offset, length);
            sentence.write(pcm, offset, length);
        }

        void keepPreRoll(byte[] pcm, int offset, int length) {
            if (length >= PRE_ROLL) {
                System.arraycopy(pcm, offset + length - PRE_ROLL, preRoll, 0, PRE_ROLL);
                preRollSize = PRE_ROLL;
                return;
            }
            final int keep = Math.min(preRollSize, PRE_ROLL - length);
            System.arraycopy(preRoll, preRollSize - keep, preRoll, 0, keep);
            System.arraycopy(pcm, offset, preRoll, keep, length);
            preRollSize = keep + length;
        }

        @Override
        public void onText(String committed, String partial, boolean join) {
            texts++;
            if (from > committed.length()) from = 0;
            committedLength = committed.length();
            settled = partial.isEmpty();
            String c = committed.substring(from).trim();
            if (c.length() > MAX_SENTENCE && partial.isEmpty()) {
                post(id, c, true);
                id = nextId++;
                from = committed.length();
                c = "";
                sentence.reset();
            }
            final String t = DictationAsr.concat(c, partial, join);
            if (!t.equals(text)) {
                text = t;
                post(id, t, false);
            }
        }

        @Override
        public void onEndOfTurn() {
            endSentence();
            from = committedLength = 0; // the stream starts its committed text over
        }

        void endSentence() {
            if (!text.isEmpty()) {
                post(id, text, true);
                text = "";
            }
            id = nextId++;
            sentence.reset();
        }

        /** On the worker: tinylid hears this speech again once it has enough more of it. */
        void checkLanguage() {
            if (lidStep < 0 || lidBusy || stream == null || !DictationLid.isReady()) return;
            final int size = speech.size();
            if (size - lidLastSize < LID_MIN_NEW_BYTES) return;
            lidLastSize = size;
            lidBusy = true;
            final int gen = generation;
            DictationLid.predict(speech.toByteArray(), DictationLid.STEPS[lidStep], (probs, ms, speechMs) -> lidResults.add(() -> {
                lidBusy = false;
                if (gen != generation || stream == null || probs == null) return;
                lidStep = DictationLid.nextStep(speechMs);
                if (lidStep < 0) {
                    speech.reset(); // later verdicts hear (nearly) the same: no more replays this speech
                    sentence.reset();
                }
                onLanguage(DictationLid.verdict(probs, DictationLid.minConfidence(speechMs)), speechMs, ms);
            }));
        }

        private void onLanguage(DictationLid.Verdict v, int speechMs, long ms) {
            final DictationAsr.Route current = stream.route();
            FileLog.d("Dictation: live captions " + ssrc + ": tinylid " + speechMs + " ms speech in " + ms + " ms: " + v + " (" + current + ")");
            if (v == null || !v.sure) return;
            final DictationAsr.Route r = DictationAsr.routeForCaptions(v.lang, current);
            if (r == null) return; // a language no model knows: stay
            final int heard = Math.max(0, speechMs - lidCounted); // the speech this verdict is the first sure one on
            lidCounted = Math.max(lidCounted, speechMs);
            if (r.model == current.model && r.langs.equals(current.langs)) {
                lidSure = true;
                if (!v.lang.equals(lang)) rating = 0; // the stream ran in the call's language, not theirs
                lang = v.lang;
                rating = Math.min(RATING_MAX, rating + heard);
                rival = null;
                rivalRating = 0;
                return;
            }
            if (lidSure && v.p < DictationLid.SWITCH_CONFIRMED) return;
            // [CAPTIONS-RATING] who spoke long in their language doesn't leave it on one verdict (ru heard as uk for a
            // phrase): the other language has to be heard for a quarter as long, with no verdict for theirs in between
            if (!v.lang.equals(rival)) {
                rival = v.lang;
                rivalRating = 0;
            }
            rivalRating = Math.min(RATING_MAX, rivalRating + heard);
            if (rivalRating < rating / RATING_SWITCH_SHARE) {
                FileLog.d("Dictation: live captions " + ssrc + ": staying in " + lang + " (" + rating + " ms), " + rival + " has " + rivalRating + " ms");
                return;
            }
            if (!DictationAsr.isLoaded(r.model)) {
                AndroidUtilities.runOnUIThread(() -> DictationAsr.whenReady(r.model, ok -> {})); // for the next verdict
                return;
            }
            final DictationAsr.Stream replay = DictationAsr.Stream.open(r, this);
            if (replay == null) return;
            lidSure = true;
            lang = v.lang;
            rating = rivalRating;
            rival = null;
            rivalRating = 0;
            FileLog.d("Dictation: live captions " + ssrc + ": replaying " + (sentence.size() / 32) + " ms in " + r);
            stream.discard();
            stream = replay;
            from = committedLength = 0;
            final int before = texts;
            final byte[] pcm = sentence.toByteArray();
            stream.push(pcm, 0, pcm.length);
            if (texts == before && !text.isEmpty()) { // the replay has no text yet: not the old language's text
                text = "";
                post(id, "", false);
            }
        }

        void post(long id, String t, boolean ended) {
            AndroidUtilities.runOnUIThread(() -> {
                if (running) listener.onCaption(ssrc, id, t, ended);
            });
        }
    }

    /** The route {@code s}'s next stream runs on: in their language, when its model is loaded. */
    private DictationAsr.Route routeOf(Speaker s, DictationAsr.Route route) {
        final DictationAsr.Route r = s.lang != null ? DictationAsr.routeForCaptions(s.lang, route) : null;
        return r != null && DictationAsr.isLoaded(r.model) ? r : route;
    }

    private void run(DictationAsr.Route route) {
        DictationAsr.pinToFastCores(); // the streams run here: on the big cores, as tinyasr's own threads (they start from this one)
        final SparseArray<Speaker> speakers = new SparseArray<>();
        int open = 0;
        try {
            while (running) {
                final byte[] data = NativeInstance.readIncomingAudio();
                final long now = System.currentTimeMillis();
                if (data != null) {
                    final ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
                    while (b.remaining() >= 8) {
                        final int ssrc = b.getInt();
                        final int length = b.getInt() * 2;
                        final int offset = b.position();
                        if (length > b.remaining()) break;
                        b.position(offset + length);
                        if (ssrc == SSRC_SELF && listener.isSelfMuted()) continue; // as silence: the stream closes in time

                        Speaker s = speakers.get(ssrc);
                        if (s == null) {
                            s = new Speaker(ssrc);
                            s.id = nextId++;
                            if (ssrc == SSRC_SELF && autoDetect) s.lang = DictationLid.lastLanguage();
                            speakers.put(ssrc, s);
                        }
                        final boolean voice = rms(data, offset, length) >= VOICE_RMS;
                        if (voice) s.lastVoice = now;
                        if (s.stream == null) {
                            if (voice && open < MAX_STREAMS) {
                                s.stream = DictationAsr.Stream.open(routeOf(s, route), s);
                                if (s.stream != null) {
                                    open++;
                                    s.from = s.committedLength = 0;
                                    s.opened();
                                    s.heard(s.preRoll, 0, s.preRollSize);
                                    s.stream.push(s.preRoll, 0, s.preRollSize);
                                    s.preRollSize = 0;
                                }
                            }
                            if (s.stream == null) {
                                s.keepPreRoll(data, offset, length);
                                continue;
                            }
                        }
                        s.heard(data, offset, length);
                        s.stream.push(data, offset, length);
                        s.checkLanguage();
                    }
                }
                Runnable r;
                while ((r = lidResults.poll()) != null) r.run();
                for (int i = 0; i < speakers.size(); i++) {
                    final Speaker s = speakers.valueAt(i);
                    final long quiet = now - s.lastVoice;
                    if (s.stream != null && quiet > CLOSE_AFTER_SILENCE) {
                        s.stream.close();
                        s.stream = null;
                        open--;
                        s.endSentence();
                        s.opened(); // drops a verdict still running on this speech
                    } else if (s.stream != null && quiet > SENTENCE_AFTER_SILENCE && s.settled && !s.text.isEmpty()) {
                        // a pause the end-of-turn head let pass: the next words still go to a new bubble
                        s.endSentence();
                        s.from = s.committedLength;
                    }
                }
                Thread.sleep(POLL_MS);
            }
        } catch (InterruptedException ignore) {
        } catch (Throwable e) {
            FileLog.e("Dictation: live captions", e);
        } finally {
            for (int i = 0; i < speakers.size(); i++) {
                final Speaker s = speakers.valueAt(i);
                if (s.stream != null) {
                    s.stream.close();
                    s.stream = null;
                }
                s.endSentence();
            }
        }
    }

    private static float rms(byte[] pcm, int offset, int length) {
        final int n = length / 2;
        if (n == 0) return 0;
        double sum = 0;
        for (int i = 0; i < n; i++) {
            final int v = (short) ((pcm[offset + i * 2] & 0xFF) | (pcm[offset + i * 2 + 1] << 8));
            sum += (double) v * v;
        }
        return (float) Math.sqrt(sum / n);
    }
}
