// [VOICE-LIVE] Live transcript of a locked voice recording.
//
//   recording starts  → BUFFERING: the recorder's PCM is tapped (VoiceLiveTap), 48 → 16 kHz, kept in a DictationAudio
//                       (no recogniser yet, nothing leaves the device)
//   recording locked  → LIVE: a DictationRecognizer is fed that audio from the very start of the recording (the replay
//                       catches up with the live edge), the overlay shows the text over the blurred chat
//   send / cancel / pause / leave / background → everything torn down, the overlay fades out; the voice goes on as usual
//   Edit / Send in the overlay → the voice is cancelled and the text goes to the field / is sent as a text message
//
// ChatActivityEnterView only provides the Host; a 250 ms watchdog runs while BUFFERING / LIVE so a missed state change can
// never leave the tap or the overlay behind.
package org.telegram.ui.VoiceLive;

import android.content.Context;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.VoiceLiveTap;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Dictation.DictationAudio;
import org.telegram.ui.Dictation.DictationRecognizer;
import org.telegram.ui.Components.LayoutHelper;

import java.nio.ByteBuffer;

public class VoiceLiveController implements DictationRecognizer.Listener, VoiceLiveTap.Sink, VoiceLiveOverlay.Delegate {

    /** [TRIM-BUBBLE-FIELD] the field shown over the composer, or null */
    public VoiceFieldOverlay getFieldOverlay() {
        return fieldOverlay;
    }

    public interface Host {
        /** The chat's content view: the overlay becomes its child. */
        ViewGroup getRoot();
        /** The root's child that holds the composer: the overlay goes right below it (the composer and the recording
         *  controls stay sharp and live above the blur). */
        View getComposerChild();
        /** The input island's top in the root's coordinates (the overlay's island never goes below it). */
        float getInputTopInRoot();
        /** A voice (not video) recording is running and not paused, the chat is in the foreground. */
        boolean isRecordingVoice();
        boolean isRecordLocked();
        int getAccentColor();
        /** [CARET-SEND] the send circle's own fill (lighter than the accent in Day) */
        default int getCaretColor() { return getAccentColor(); }
        int getCurrentAccount();
        long getDialogId();
        Theme.ResourcesProvider getResourcesProvider();
        /** Cancel the voice now; after {@code delayMs} put {@code text} into the field (appended after a space when it
         *  isn't empty), keyboard up. */
        void applyEdit(String text, long delayMs);
        /** Cancel the voice now; after {@code delayMs} send {@code text} as a text message through the composer's send path. */
        void applySend(String text, long delayMs);
        /** [VOICE-FIELD-SEND-PREVIEW] the composer's send preview for {@code text}; {@code handOff} runs right before
         *  it is sent from there (the voice and the field go) */
        default void showSendPreview(String text, Runnable handOff, VoiceFieldOverlay field) {}
        /** the composer's picked message effect as an emoji, or null */
        default android.graphics.drawable.Drawable getEffectEmoji() { return null; }
        /** [VOICE-LIVE-FLY] the message field's text area in the root's coordinates; false when there's none */
        boolean getFieldTextRect(android.graphics.RectF out);
        float getFieldTextSize();
        /** [VOICE-LIVE-AI] the AI styles as the chat's ⋮ menu growing out of the overlay's Edit pill; {@code onPick} gets
         *  the chosen style's token */
        void showAiStylesMenu(VoiceLiveOverlay overlay, org.telegram.messenger.Utilities.Callback<Object> onPick);
        /** like {@link #applyEdit}, then the field's AI styles take over and apply {@code style} right away */
        void applyEditWithStyle(String text, long delayMs, Object style);
        /** [VOICE-LIVE-REVIEW] pause the voice recording (it becomes the usual paused preview: listen / send / delete) */
        void pauseRecording();
        /** the pause / mic pill's centre in the root's coordinates, or -1 */
        default float getPauseCenterYInRoot() { return -1; }
        /** the recording or its paused preview still exists */
        boolean hasVoiceDraft();
        /** the style's icon (custom emoji / Ai glyph / emoji), or null */
        default android.graphics.drawable.Drawable styleIcon(Object style) { return null; }
        /** the style's display name */
        default String styleTitle(Object style) { return null; }
        /** runs the AI style on {@code src}; {@code done} gets the result (null on failure) on the UI thread */
        void runAiStyle(Object style, String src, org.telegram.messenger.Utilities.Callback<String> done);

        // ---- [VOICE-FIELD]
        /** the voice is paused into its preview (or about to be): the field look keeps its text for it */
        default boolean isVoicePaused() { return false; }
        /** the field's frame in the root's coordinates: left / right / bottom; false = not placeable now */
        default boolean getFieldFrame(android.graphics.RectF out, boolean paused) { return false; }
        /** the composer island's glass for a view of the root */
        default org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable createGlass(View owner) { return null; }
        /** [VOICE-FIELD-COVER] a menu / dialog / sheet is over the chat */
        default boolean isChatCovered() { return false; }
        default float getScrimDim() { return 0f; }
        /** the preview's trim window: {left 0..1, right 0..1, trimming 0/1}; false = no preview timeline */
        default boolean getTrim(float[] out) { return false; }
        /** the AI style "Enhance" (the dictation's first style) */
        default Object enhanceStyle() { return null; }
        /** [VOICE-FIELD] the field's Enhance pill is offered (secret chats: not) */
        default boolean enhanceAllowed() { return true; }
        /** [VOICE-FIELD-SAVE] the voice can carry its text as a transcription (not secret chats / listen-once voices) */
        default boolean canSaveTranscription() { return true; }
        /** [VOICE-LIVE-LANG] the language menu growing out of the overlay's language pill: {@code names}, a ✓ on
         *  {@code checked}; {@code onPick} gets the index */
        void showLanguageMenu(VoiceLiveOverlay overlay, java.util.List<CharSequence> names, int checked, java.util.List<LangVariants> variants, org.telegram.messenger.Utilities.Callback<Integer> onPick);
        /** the speech recognition settings */
        void openSpeechSettings();
        /** [VOICE-FIELD-LANG] the language menu grown out of the field's language pill */
        default void showFieldLanguageMenu(VoiceFieldOverlay f, java.util.List<CharSequence> names, int checked, java.util.List<LangVariants> variants, org.telegram.messenger.Utilities.Callback<Integer> onPick, Runnable onSettings) {}
        /** [VOICE-FIELD] the mic / once pills rise so the mic's centre is at {@code centerYInRoot} (k = how far, 0..1);
         *  NaN = back in place */
        default void setFieldMicLine(float centerYInRoot, float k) {}
        default void setFieldMicFade(float a) {}
        /** [VOICE-FIELD] the island glyphs' colour (the resume mic's), 0 = the label colour; {@link #fieldIconPlus} = added */
        default int fieldIconColor() { return 0; }
        default boolean fieldIconPlus() { return false; }
        /** [VOICE-FIELD] the AI styles menu out of the field's Enhance pill */
        default void showFieldStylesMenu(VoiceFieldOverlay field, org.telegram.messenger.Utilities.Callback<Object> onPick) {}
    }

    private static final int IDLE = 0, BUFFERING = 1, LIVE = 2, REVIEW = 3, PAUSED = 4;
    private static boolean selfTested;

    private final Context context;
    private final Host host;
    private int state = IDLE;
    private DictationAudio audio;
    private VoiceLiveResampler resampler;
    private DictationRecognizer recognizer;
    private VoiceLiveOverlay overlay;
    private String text = "";
    private boolean recognizerDone;
    private long preparedAt, liveAt;

    // tap stats (recorder thread writes, UI thread reads for the log)
    private volatile long tapBytesIn, tapBytesOut;
    private volatile int tapChunks, tapRate, tapSource;
    private volatile boolean tapWarnedRate;

    public VoiceLiveController(Context context, Host host) {
        this.context = context;
        this.host = host;
    }

    /** the transcript over the blurred chat is up (the composer's pills take its frosted look) */
    public boolean isLive() {
        return (state == LIVE || state == REVIEW) && !field;
    }

    /** [VOICE-FIELD] the field look is running (listening or paused): only the voice's end closes it */
    public boolean isFieldActive() {
        return field && (state == LIVE || state == PAUSED);
    }

    public boolean isReview() {
        return state == REVIEW;
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-SAVE] the text saved with the voice
    // the paused field's round checkbox (on by default): the voice goes with the recognised (and edited) text as its
    // transcription, each word that can still be matched to the recording with its time

    public static final class Transcription {
        public final String text;
        /** pairs: offset (UTF-16 units in {@link #text}), time (ms from the start of the sent audio) */
        public final int[] timestamps;
        Transcription(String text, int[] timestamps) {
            this.text = text;
            this.timestamps = timestamps;
        }
    }

    private static final int MAX_TRANSCRIPTION_LENGTH = 8192, MAX_TRANSCRIPTION_TIMESTAMPS = 2048;

    /** the paused voice's text to send as its transcription, or null (unchecked / nothing heard / too long);
     *  {@code leftMs} = where the sent audio starts on the recording (the trim), {@code rightMs} = where it ends, or -1 */
    public Transcription fieldTranscription(long leftMs, long rightMs) {
        if (!field || state != PAUSED || !VoiceLive.isSaveText()) return null;
        final String full = editView != null && editView.getText() != null ? editView.getText().toString() : text;
        return makeTranscription(full, leftMs, rightMs);
    }

    private Transcription makeTranscription(String full, long leftMs, long rightMs) {
        final String t = full == null ? "" : full.trim();
        if (t.isEmpty() || t.length() > MAX_TRANSCRIPTION_LENGTH) return null;
        int[] stamps = null;
        try {
            stamps = transcriptionTimestamps(t, Math.max(0, leftMs), rightMs);
        } catch (Exception e) {
            FileLog.e(e);
        }
        FileLog.d("VoiceLive: field: the voice goes with its text (" + t.length() + " chars, " + (stamps == null ? 0 : stamps.length / 2) + " timestamps)");
        return new Transcription(t, stamps);
    }

    // [VOICE-FIELD-SAVE] user 12-15: sent straight from the locked recording (never paused, so the checkbox — on by
    // default — was never shown): the voice still goes with its text. The recogniser is let finish on its own (its last
    // words) while the recorder finishes the file, at most SEND_FINAL_WAIT_MS; the field itself is disposed meanwhile.
    private static final long SEND_FINAL_WAIT_MS = 1200;
    private DictationRecognizer sendFinishing;
    private org.telegram.messenger.Utilities.Callback<Transcription> sendDone;
    private final Runnable sendTimeout = () -> deliverSendTranscription(true);

    /** the live field's voice is being sent from the recorder: {@code done} gets its text (or null: unchecked, nothing
     *  heard, too long), once, on the UI thread — at once, or when the recogniser's last words are in. False: no live
     *  field, {@code done} is never called. */
    public boolean liveTranscriptionForSend(org.telegram.messenger.Utilities.Callback<Transcription> done) {
        if (!field || state != LIVE) return false;
        if (sendDone != null) deliverSendTranscription(true); // a previous send still waiting: it goes as it is
        if (!VoiceLive.isSaveText()) {
            done.run(null);
            return true;
        }
        final boolean edited = editView != null || frozen != null; // edited / styled live: what is shown is what goes
        if (edited || recognizer == null) {
            final String full = editView != null && editView.getText() != null ? editView.getText().toString() : text;
            done.run(makeTranscription(full, 0, -1));
            return true;
        }
        final DictationRecognizer r = recognizer;
        recognizer = null;
        VoiceLiveTap.clearSink(this);
        if (audio != null) audio.stop(); // the feed runs dry: the recogniser finalises what it has
        sendFinishing = r;
        sendDone = done;
        r.stop();
        AndroidUtilities.runOnUIThread(sendTimeout, SEND_FINAL_WAIT_MS);
        FileLog.d("VoiceLive: field: sent while listening, waiting for the last words");
        return true;
    }

    private void deliverSendTranscription(boolean timedOut) {
        AndroidUtilities.cancelRunOnUIThread(sendTimeout);
        final org.telegram.messenger.Utilities.Callback<Transcription> done = sendDone;
        final DictationRecognizer f = sendFinishing;
        sendDone = null;
        sendFinishing = null;
        if (done == null) return;
        if (timedOut && f != null) {
            FileLog.d("VoiceLive: field: the last words didn't come in time, sent with what was heard");
            f.cancel();
        }
        commitSession();
        final StringBuilder b = new StringBuilder();
        for (Word w : words) {
            if (b.length() > 0) b.append(' ');
            b.append(w.w);
        }
        done.run(makeTranscription(b.toString(), 0, -1));
    }

    private static String wordKey(String w) {
        final StringBuilder b = new StringBuilder(w.length());
        for (int i = 0; i < w.length(); ) {
            final int c = w.codePointAt(i);
            if (Character.isLetterOrDigit(c)) b.appendCodePoint(Character.toLowerCase(c));
            i += Character.charCount(c);
        }
        return b.length() == 0 ? w : b.toString();
    }

    /** the words of {@code t} matched to the recognised ones (the longest common run of words, in order: an edit or a
     *  style keeps the times of the words it left alone) */
    private int[] transcriptionTimestamps(String t, long leftMs, long rightMs) {
        final java.util.ArrayList<Word> all = allWords();
        final boolean[] cut = cutFlags(all);
        final java.util.ArrayList<String> keys = new java.util.ArrayList<>();
        final java.util.ArrayList<Long> times = new java.util.ArrayList<>();
        long prevEnd = 0;
        for (int i = 0; i < all.size(); i++) {
            final Word w = all.get(i);
            final long start = w.st >= 0 ? w.st : Math.max(prevEnd, w.ms - 900);
            prevEnd = w.ms;
            if (cut[i]) continue;
            keys.add(wordKey(w.w));
            times.add(start);
        }
        final java.util.ArrayList<String> tok = new java.util.ArrayList<>();
        final java.util.ArrayList<Integer> offs = new java.util.ArrayList<>();
        for (int i = 0; i < t.length(); ) {
            while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++;
            int j = i;
            while (j < t.length() && !Character.isWhitespace(t.charAt(j))) j++;
            if (j > i) {
                tok.add(wordKey(t.substring(i, j)));
                offs.add(i);
            }
            i = j;
        }
        final int n = tok.size(), m = keys.size();
        if (n == 0 || m == 0 || (long) n * m > 4_000_000L) return null;
        final int[] match = new int[n]; // the recognised word each word of the text is, or -1
        java.util.Arrays.fill(match, -1);
        final short[][] lcs = new short[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = tok.get(i).equals(keys.get(j)) ? (short) (lcs[i + 1][j + 1] + 1) : (short) Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        for (int i = 0, j = 0; i < n && j < m; ) {
            if (tok.get(i).equals(keys.get(j))) match[i++] = j++;
            else if (lcs[i + 1][j] >= lcs[i][j + 1]) i++;
            else j++;
        }
        final java.util.ArrayList<Integer> out = new java.util.ArrayList<>();
        long lastTime = -1;
        for (int i = 0; i < n; i++) {
            if (match[i] < 0) continue;
            long time = times.get(match[i]) - leftMs;
            if (rightMs > leftMs) time = Math.min(time, rightMs - leftMs);
            time = Math.max(0, time);
            if (time < lastTime) continue; // times only go forward with the text
            lastTime = time;
            out.add(offs.get(i));
            out.add((int) time);
        }
        if (out.isEmpty()) return null;
        final int count = out.size() / 2, step = (count + MAX_TRANSCRIPTION_TIMESTAMPS - 1) / MAX_TRANSCRIPTION_TIMESTAMPS;
        final int[] res = new int[((count + step - 1) / step) * 2];
        for (int i = 0, k = 0; i < count; i += step) {
            res[k++] = out.get(i * 2);
            res[k++] = out.get(i * 2 + 1);
        }
        return res;
    }

    /** [VOICE-LIVE-REVIEW] user 11-13: a style picked while recording — the voice pauses (listen / send it / edit / send
     *  the text), recognition stops, and the text is restyled in place with the stardust rebuild */
    private String beforeStyle;

    @Override
    public void onRevertClick() {
        if (state != REVIEW || overlay == null || beforeStyle == null) return;
        FileLog.d("VoiceLive: review: back to the text before the style");
        text = beforeStyle;
        beforeStyle = null;
        overlay.setStyleIcon(null);
        overlay.setStyleLabel(null);
        overlay.rebuildTo(text);
    }

    private void enterReview(Object style) {
        final String src = text.trim();
        if (src.isEmpty() || overlay == null) return;
        AndroidUtilities.cancelRunOnUIThread(watchdog);
        AndroidUtilities.cancelRunOnUIThread(tapCheck);
        stopAudio();
        state = REVIEW;
        FileLog.d("VoiceLive: review: voice paused, restyling " + src.length() + " chars");
        overlay.setListening(false);
        host.pauseRecording();
        if (beforeStyle == null) beforeStyle = src; // the dictated original, kept through re-styles
        overlay.setStyleLabel(host.styleTitle(style));
        overlay.setStyleIcon(host.styleIcon(style));
        overlay.setReview(true);
        overlay.setBusy(true);
        host.runAiStyle(style, beforeStyle, result -> { // every style works on the dictated original
            if (state != REVIEW || overlay == null) return;
            overlay.setBusy(false);
            if (result != null && !result.trim().isEmpty()) {
                text = result;
                overlay.rebuildTo(result);
            }
        });
        AndroidUtilities.runOnUIThread(reviewWatch, 400);
    }

    /** the review ends when the voice draft is gone (sent, deleted, resumed into a new recording) */
    private final Runnable reviewWatch = new Runnable() {
        @Override
        public void run() {
            if (state != REVIEW) return;
            if (!host.hasVoiceDraft()) {
                dispose("draft gone");
                return;
            }
            AndroidUtilities.runOnUIThread(this, 300);
        }
    };

    // ---------------------------------------------------------------- state

    /** Re-evaluates what should run now (cheap; call it on every recording state change). */
    public void sync() {
        if (state == REVIEW) return; // [VOICE-LIVE-REVIEW] the paused draft keeps the layer
        if (state == IDLE && VoiceLive.isFieldMode() && !host.isRecordingVoice() && host.hasVoiceDraft()) {
            final Snap snap = SAVED.get(snapKey());
            if (snap != null) { // [VOICE-FIELD-KEEP] back in the chat with the paused voice: its text comes back too
                restorePaused(snap);
                return;
            }
        }
        if (state == PAUSED) { // [VOICE-FIELD] the paused preview: resumed → listening again; gone → the end
            if (host.isRecordingVoice()) resumeField();
            else if (!host.hasVoiceDraft()) dispose("draft gone");
            return;
        }
        if (!VoiceLive.isAvailable(host.getDialogId())) {
            if (state != IDLE) dispose("unavailable");
            return;
        }
        if (!host.isRecordingVoice()) {
            if (field && state == LIVE && host.isVoicePaused() && host.hasVoiceDraft()) {
                enterPaused();
                return;
            }
            if (state != IDLE) dispose("not recording");
            return;
        }
        if (state == IDLE) prepare();
        if (state == BUFFERING && host.isRecordLocked()) goLive();
    }

    private void prepare() {
        if (!selfTested) {
            selfTested = true;
            FileLog.d("VoiceLive: resampler self-test (expect 1000Hz≈0dB, 12000Hz<-50dB): " + VoiceLiveResampler.selfTest());
        }
        audio = DictationAudio.external();
        resampler = new VoiceLiveResampler();
        tapBytesIn = tapBytesOut = 0;
        tapChunks = 0;
        tapRate = 0;
        tapSource = 0;
        tapWarnedRate = false;
        text = "";
        recognizerDone = false;
        if (sendDone != null) deliverSendTranscription(true); // [VOICE-FIELD-SAVE] the sent voice's words, before they're cleared
        field = VoiceLive.isFieldMode();
        words.clear();
        sess.clear();
        segBaseMs = 0;
        trimL = 0;
        trimR = 1;
        trimming = false;
        preparedAt = SystemClock.elapsedRealtime();
        state = BUFFERING;
        VoiceLiveTap.setSink(this);
        AndroidUtilities.cancelRunOnUIThread(watchdog);
        AndroidUtilities.runOnUIThread(watchdog, 250);
        FileLog.d("VoiceLive: buffering: recorder tap on");
    }

    private void goLive() {
        state = LIVE;
        fieldLanguage = null; // a new voice: heard afresh (or the single picked language, below)
        liveAt = SystemClock.elapsedRealtime();
        FileLog.d("VoiceLive: locked → live: buffered " + (audio.size() * 1000L / (DictationAudio.SAMPLE_RATE * 2)) + " ms, chunks=" + tapChunks
            + " rate=" + tapRate + " source=" + sourceName(tapSource) + " (" + (liveAt - preparedAt) + " ms since start)");
        startRecognizer();
        if (field) showField(); else showOverlay();
        if (overlay != null) overlay.setDetected(detected); // the overlays are made after the recogniser started
        if (fieldOverlay != null) fieldOverlay.setDetected(detected);
        // languages picked by hand: the recogniser named its language already, inside startRecognizer() — before the
        // field was shown, which starts the pill afresh ("Detecting…"); it doesn't say the same language twice
        if (fieldOverlay != null && field && fieldLanguage != null) fieldOverlay.setLanguage(fieldLanguage);
        applySingleLanguage();
        org.telegram.ui.Dictation.DictationAsr.removeListener(downloadsChanged);
        org.telegram.ui.Dictation.DictationAsr.addListener(downloadsChanged);
        updatePlaceholder();
        AndroidUtilities.runOnUIThread(tapCheck, 1500);
    }

    /** routes one recogniser's callbacks (a paused one may still deliver its final words after a new one started) */
    private final class SessionListener implements DictationRecognizer.Listener {
        DictationRecognizer r;

        @Override public void onLevel(float level) { if (r == recognizer) VoiceLiveController.this.onLevel(level); }
        @Override public void onText(String full) { onSessionText(r, full, -1); }
        @Override public void onText(String full, int stable) { onSessionText(r, full, stable); } // [VOICE-LIVE-STABLE]
        @Override public void onLanguage(String lang) { if (r == recognizer) VoiceLiveController.this.onLanguage(lang); } // [VOICE-LIVE-LANG]
        @Override public void onDetected(String[] langs, float[] probs, int speechMs) { // debugging: tinylid's verdict
            if (r != recognizer) return;
            detected = org.telegram.ui.Dictation.DictationController.detectedLines(langs, probs, speechMs);
            if (overlay != null) overlay.setDetected(detected);
            if (fieldOverlay != null) fieldOverlay.setDetected(detected);
        }
        @Override public void onStopped(String full, String error) { onSessionStopped(r, full, error); }
    }

    private String[] detected; // debugging (the speech settings' "Show Detected Languages"): tinylid's last verdict

    private void startRecognizer() {
        detected = org.telegram.ui.Dictation.DictationAsr.isShowDetected() ? org.telegram.ui.Dictation.DictationController.NO_VERDICT : null;
        if (overlay != null) overlay.setDetected(detected);
        if (fieldOverlay != null) fieldOverlay.setDetected(detected);
        final SessionListener l = new SessionListener();
        final DictationRecognizer r = new DictationRecognizer(context, host.getCurrentAccount(), host.getDialogId(), false, l);
        l.r = r;
        recognizer = r;
        r.useExternalAudio(audio);
        r.start();
    }

    // ---------------------------------------------------------------- [VOICE-FIELD] words on the recording's timeline

    /** a recognised word and where it ends on the recording's timeline (ms; an estimate: when the recogniser had read
     *  that far, minus its usual delay) */
    private static final class Word {
        String w;
        long ms;
        long st = -1; // [VOICE-FIELD] the engine's own start (ms on the recording's timeline), -1 = estimated word
        Word(String w, long ms) { this.w = w; this.ms = ms; }
    }

    private static final long REC_DELAY_MS = 350;
    private static final int BYTES_PER_MS = DictationAudio.SAMPLE_RATE * 2 / 1000;

    private boolean field;
    private VoiceFieldOverlay fieldOverlay;
    private final java.util.ArrayList<Word> words = new java.util.ArrayList<>(); // earlier segments (trim applied)
    private final java.util.ArrayList<Word> sess = new java.util.ArrayList<>();  // the running recogniser's words
    private long segBaseMs, totalMs; // where the current segment starts / the whole length when paused
    private float trimL = 0, trimR = 1;
    private float dragL0 = 0, dragR0 = 1; // the trim window when the current handle drag started
    private boolean trimming;
    private DictationRecognizer finishing; // paused: the recogniser delivering its final words

    private void onSessionText(DictationRecognizer from, String full, int stable) {
        if (from != null && from == sendFinishing) { // [VOICE-FIELD-SAVE] sent: the words only, the field is gone
            updateSession(from, full);
            return;
        }
        if (from != recognizer && from != finishing) return;
        if (!field) {
            onText(full, stable);
            return;
        }
        if (state != LIVE && state != PAUSED) return;
        updateSession(from, full);
        pushWords();
    }

    private void onSessionStopped(DictationRecognizer from, String full, String error) {
        if (from != null && from == sendFinishing) { // [VOICE-FIELD-SAVE] sent while listening: its last words are in
            if (full != null && !full.isEmpty()) updateSession(from, full);
            FileLog.d("VoiceLive: field: sent voice's last words in" + (error != null ? " error=" + error : ""));
            deliverSendTranscription(false);
            return;
        }
        if (!field) {
            if (from == recognizer) onStopped(full, error);
            return;
        }
        if (from == finishing) {
            finishing = null;
            if (full != null && !full.isEmpty()) updateSession(from, full);
            commitSession();
            FileLog.d("VoiceLive: field: final words in (" + words.size() + " words)");
            pushWords();
            return;
        }
        if (from != recognizer) return;
        FileLog.d("VoiceLive: field: recogniser ended by itself error=" + error);
        if (full != null && !full.isEmpty()) updateSession(from, full);
        recognizer = null;
        VoiceLiveTap.clearSink(this);
        audio = null;
        resampler = null;
        commitSession();
        pushWords();
    }

    /** the running session's text → its words, each new one timed by how far the recogniser has read */
    private void updateSession(DictationRecognizer from, String full) {
        final String[] tok = full == null ? new String[0] : full.trim().split("\\s+");
        int n = 0;
        for (String t : tok) if (!t.isEmpty()) n++;
        final int pos = from.feedPosition();
        final long readMs = pos >= 0 ? pos / BYTES_PER_MS : (audio != null ? audio.size() / BYTES_PER_MS : 0);
        final long nowMs = segBaseMs + Math.max(0, readMs - REC_DELAY_MS);
        final int kept = Math.min(sess.size(), n);
        final long prevMs = kept > 0 ? sess.get(kept - 1).ms : (words.isEmpty() ? segBaseMs : Math.max(segBaseMs, words.get(words.size() - 1).ms));
        final int fresh = n - kept;
        while (sess.size() > n) sess.remove(sess.size() - 1);
        int k = 0, idx = 0;
        for (String t : tok) {
            if (t.isEmpty()) continue;
            if (idx < kept) {
                sess.get(idx).w = t; // a revision keeps the word's place in time
            } else {
                k++;
                final long ms = Math.max(prevMs, prevMs + (Math.max(nowMs, prevMs) - prevMs) * k / Math.max(1, fresh));
                sess.add(new Word(t, ms));
            }
            idx++;
        }
        // user 11-14: the trim cut by guessed times (when the recogniser had read that far, minus a fixed delay) and its
        // latency drifts — words went on the wrong side. The engine's own timings, where it gives them (committed words):
        final int[] tm = from.wordTimings();
        if (tm != null && tm.length >= 4 && full != null) {
            int p = 0, ti = 0;
            idx = 0;
            for (String t : tok) {
                if (t.isEmpty()) continue;
                final int a = full.indexOf(t, p);
                if (a < 0) break;
                final int b = a + t.length();
                p = b;
                long st = -1, en = -1;
                while (ti + 3 < tm.length && tm[ti + 1] <= b) {
                    if (tm[ti] >= a) {
                        if (st < 0) st = tm[ti + 2];
                        en = tm[ti + 3];
                    }
                    ti += 4;
                }
                if (en >= 0 && idx < sess.size()) {
                    final Word w = sess.get(idx);
                    w.ms = segBaseMs + en;
                    w.st = segBaseMs + Math.max(0, st);
                }
                idx++;
            }
        }
    }

    private void commitSession() {
        words.addAll(sess);
        sess.clear();
    }

    /** which words fall outside the trim window [trimL, trimR] of the paused recording */
    private boolean[] cutFlags(java.util.ArrayList<Word> all) {
        return cutFlags(all, trimL, trimR);
    }

    private boolean[] cutFlags(java.util.ArrayList<Word> all, float tl, float tr) {
        final boolean[] cut = new boolean[all.size()];
        if (state != PAUSED || totalMs <= 0 || tl <= .001f && tr >= .999f) return cut;
        final long l = (long) (tl * totalMs), r = (long) (tr * totalMs);
        long prevEnd = 0;
        for (int i = 0; i < all.size(); i++) {
            final long end = all.get(i).ms;
            // a word lives in (previous word's end, its end]: kept when most of it is inside the window (with the
            // engine's timing: exactly its own span)
            final long start = all.get(i).st >= 0 ? all.get(i).st : Math.max(prevEnd, end - 900);
            final long mid = (start + end) / 2;
            cut[i] = mid < l || mid > r;
            prevEnd = end;
        }
        return cut;
    }

    private java.util.ArrayList<Word> allWords() {
        final java.util.ArrayList<Word> all = new java.util.ArrayList<>(words.size() + sess.size());
        all.addAll(words);
        all.addAll(sess);
        return all;
    }

    private void pushWords() {
        final java.util.ArrayList<Word> all = allWords();
        if (editView != null) { // [VOICE-FIELD-EDIT] edited in place: new words go on at the end, the edits stay
            pushToEdit(all);
            return;
        }
        if (frozen != null) { // [VOICE-FIELD-STYLE] styled / edited: the trim leaves it alone, later words go on after it
            if (frozenBase > all.size()) frozenBase = all.size();
            final java.util.ArrayList<String> list = new java.util.ArrayList<>();
            list.add(frozen);
            final StringBuilder b = new StringBuilder(frozen);
            for (int i = frozenBase; i < all.size(); i++) {
                list.add(all.get(i).w);
                b.append(' ').append(all.get(i).w);
            }
            text = b.toString();
            if (fieldOverlay != null) fieldOverlay.setWords(list, null, false);
            return;
        }
        final boolean[] cut = cutFlags(all);
        // user 11-14: while a handle is dragged only the words THIS drag cuts are shown marked; what was cut before the
        // drag (e.g. the start, by the other handle) stays hidden — it came back marked and vanished again on release
        final boolean[] cut0 = trimming ? cutFlags(all, dragL0, dragR0) : null;
        final StringBuilder b = new StringBuilder();
        final java.util.ArrayList<String> list = new java.util.ArrayList<>(all.size());
        final boolean[] shownCut = new boolean[all.size()];
        int n = 0;
        for (int i = 0; i < all.size(); i++) {
            if (cut0 != null && cut0[i] && cut[i]) continue;
            list.add(all.get(i).w);
            shownCut[n++] = cut[i];
            if (cut[i]) continue;
            if (b.length() > 0) b.append(' ');
            b.append(all.get(i).w);
        }
        text = b.toString();
        if (fieldOverlay != null) fieldOverlay.setWords(list, java.util.Arrays.copyOf(shownCut, n), trimming);
    }

    private void showField() {
        final ViewGroup root = host.getRoot();
        if (root == null) return;
        if (fieldOverlay == null) {
            fieldOverlay = new VoiceFieldOverlay(context, host.getResourcesProvider(), new VoiceFieldOverlay.Delegate() {
                private final int[] a = new int[2], b = new int[2];
                @Override public boolean getFieldFrame(android.graphics.RectF out, boolean paused) {
                    if (fieldOverlay == null || !host.getFieldFrame(out, paused)) return false;
                    fieldOverlay.getLocationInWindow(a);
                    root.getLocationInWindow(b);
                    out.offset(b[0] - a[0], b[1] - a[1]);
                    return true;
                }
                @Override public org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable createGlass(View owner) { return host.createGlass(owner); }
                @Override public boolean isCovered() { return host.isChatCovered(); } // [VOICE-FIELD-COVER]
                @Override public float getTextSize() { return host.getFieldTextSize(); }
                @Override public float getEditContentHeight() {
                    final org.telegram.ui.Components.EditTextBoldCursor et = editView;
                    if (et == null) return -1;
                    return et.getLayout() != null ? et.getLayout().getHeight() : 0;
                }
                @Override public void onTextArea(float l, float t, float r, float b) { placeEdit(l, t, r, b); }
                @Override public float getScrimDim() { return host.getScrimDim(); }
                @Override public void onTextDim(float d) { // [VOICE-FIELD-SCRIM] the text darkens with its field
                    if (editView == null || Math.abs(d - editDim) < .002f) return;
                    editDim = d;
                    if (d <= .002f) {
                        editView.setLayerType(android.view.View.LAYER_TYPE_NONE, null);
                        return;
                    }
                    final int k = Math.round(255 * (1f - d));
                    final android.graphics.Paint lp = new android.graphics.Paint();
                    lp.setColorFilter(new android.graphics.LightingColorFilter(android.graphics.Color.rgb(k, k, k), 0));
                    editView.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, lp);
                }
                @Override public void onTextAlpha(float a) { // [VOICE-FIELD-SAVE] checkbox off: the edited text at 35 % too
                    if (editView != null && Math.abs(editView.getAlpha() - a) > .002f) editView.setAlpha(a);
                }
                @Override public void onMicFade(float a) { host.setFieldMicFade(a); }
                @Override public void onMicLine(float cy, float k) {
                    final boolean leaving = fieldOverlay != null && !fieldOverlay.isShown2(); // [VF-MIC-LEAVE] the exit keeps the line
                    if (Float.isNaN(cy) || fieldOverlay == null || state == IDLE && !leaving) {
                        host.setFieldMicLine(Float.NaN, 0);
                        return;
                    }
                    fieldOverlay.getLocationInWindow(a);
                    root.getLocationInWindow(b);
                    host.setFieldMicLine(cy + a[1] - b[1], k);
                }
                @Override public void onRevert() { fieldRevert(); }
                @Override public int getIconColor() { return host.fieldIconColor(); }
                @Override public boolean hasLanguagePill() { return fieldHasLanguages(); }
                @Override public boolean hasEnhance() { return host.enhanceAllowed(); }
                @Override public void onLanguageClick() { fieldLanguageClick(); }
                @Override public void onSpeechSettingsClick() { fieldSpeechSettings(); }
                @Override public boolean isIconPlus() { return host.fieldIconPlus(); }
                @Override public void onStylesMenu() {
                    if (fieldOverlay == null || text.trim().isEmpty()) return;
                    host.showFieldStylesMenu(fieldOverlay, style -> fieldStyle(style));
                }
                @Override public void onSendText() { fieldSend(); }
                @Override public boolean isSaveText() { return VoiceLive.isSaveText(); }
                @Override public boolean canSaveText() { return host.canSaveTranscription(); }
                @Override public void onSaveTextToggle() {
                    VoiceLive.setSaveText(!VoiceLive.isSaveText());
                    if (fieldOverlay != null) fieldOverlay.invalidate();
                }
                @Override public void onSendLongPress() { fieldSendPreview(); }
                @Override public android.graphics.drawable.Drawable getEffectEmoji() { return host.getEffectEmoji(); }
                @Override public void onEnhance() { fieldEnhance(); }
                @Override public void onFieldTap() { fieldEdit(); }
                @Override public void onHidden() {
                    if (fieldOverlay != null) AndroidUtilities.removeFromParent(fieldOverlay);
                }
            });
        }
        final View composer = host.getComposerChild();
        if (fieldOverlay.getParent() != root) {
            AndroidUtilities.removeFromParent(fieldOverlay);
            final int index = composer != null && composer.getParent() == root ? root.indexOfChild(composer) : -1;
            // right below the composer: its big send circle / pills stay above the field
            if (index >= 0) root.addView(fieldOverlay, index, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            else root.addView(fieldOverlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
        fieldOverlay.updateColors();
        fieldOverlay.setPaused(false);
        fieldOverlay.setListening(true);
        pushWords();
        fieldOverlay.show();
        FileLog.d("VoiceLive: field shown");
    }

    /** the voice paused into its preview: listening ends (the recogniser delivers its last words), the field stays */
    private void enterPaused() {
        state = PAUSED;
        AndroidUtilities.cancelRunOnUIThread(tapCheck);
        final long segMs = audio != null ? audio.size() / BYTES_PER_MS : 0;
        totalMs = segBaseMs + segMs;
        VoiceLiveTap.clearSink(this);
        if (recognizer != null) {
            finishing = recognizer;
            recognizer = null;
            if (audio != null) audio.stop(); // the feed runs dry: the recogniser finalises what it has
            finishing.stop();
        } else {
            commitSession();
        }
        audio = null;
        resampler = null;
        trimL = 0;
        trimR = 1;
        trimming = false;
        FileLog.d("VoiceLive: field: paused at " + totalMs + " ms, " + (words.size() + sess.size()) + " words");
        if (fieldOverlay != null) {
            fieldOverlay.setListening(false);
            fieldOverlay.setPaused(true);
        }
        pushWords();
        AndroidUtilities.cancelRunOnUIThread(trimPoll);
        AndroidUtilities.runOnUIThread(trimPoll, 50);
    }

    private final float[] trimTmp = new float[3];

    /** paused: follows the preview's trim handles (highlight while dragging, the words leave on release) */
    private final Runnable trimPoll = new Runnable() {
        @Override
        public void run() {
            if (state != PAUSED) return;
            if (host.getTrim(trimTmp)) {
                final float l = trimTmp[0], r = trimTmp[1];
                final boolean t = trimTmp[2] > .5f;
                if (Math.abs(l - trimL) > .0005f || Math.abs(r - trimR) > .0005f || t != trimming) {
                    if (t && !trimming) { // a drag starts: the window it starts from
                        dragL0 = trimL;
                        dragR0 = trimR;
                    }
                    if (t != trimming) FileLog.d("VoiceLive: field: trim " + (t ? "drag" : "release") + " l=" + l + " r=" + r + " total=" + totalMs + " frozen=" + (frozen != null));
                    trimL = l;
                    trimR = r;
                    trimming = t;
                    pushWords();
                    if (!t) {
                        int c = 0;
                        for (boolean b : cutFlags(allWords())) if (b) c++;
                        FileLog.d("VoiceLive: field: trim applied, " + c + " of " + allWords().size() + " words cut, text " + text.length() + " chars");
                    }
                }
            }
            AndroidUtilities.runOnUIThread(this, 50);
        }
    };

    /** the recording resumed (after a trim, the cut words are gone for good): a new recogniser continues the text */
    private void resumeField() {
        AndroidUtilities.cancelRunOnUIThread(trimPoll);
        if (finishing != null) { // its final never came in time: what it had is what counts
            final DictationRecognizer f = finishing;
            finishing = null;
            f.cancel();
            commitSession();
        }
        commitSession();
        final long l = (long) (trimL * totalMs), r = (long) (trimR * totalMs);
        if (totalMs > 0 && (trimL > .001f || trimR < .999f)) {
            final boolean[] cut = cutFlags(words);
            final java.util.ArrayList<Word> kept = new java.util.ArrayList<>();
            for (int i = 0; i < words.size(); i++) {
                if (cut[i]) continue;
                final Word w = words.get(i);
                w.ms = Math.max(0, w.ms - l);
                if (w.st >= 0) w.st = Math.max(0, w.st - l);
                kept.add(w);
            }
            words.clear();
            words.addAll(kept);
            segBaseMs = Math.max(0, r - l);
            FileLog.d("VoiceLive: field: resumed after a trim " + l + ".." + r + " ms, " + words.size() + " words kept");
        } else {
            segBaseMs = totalMs;
            FileLog.d("VoiceLive: field: resumed at " + segBaseMs + " ms");
        }
        trimL = 0;
        trimR = 1;
        trimming = false;
        if (frozen != null) frozenBase = words.size(); // styled / edited: the new speech goes on after it
        if (editView != null) { // edited: the trim doesn't touch the text; the new speech starts a fresh tail
            editWordsBase = lastAllSize = words.size();
            tailStart = editView.length();
            lastTail = "";
        }
        audio = DictationAudio.external();
        resampler = new VoiceLiveResampler();
        VoiceLiveTap.setSink(this);
        state = LIVE;
        startRecognizer();
        if (fieldOverlay != null) {
            fieldOverlay.setPaused(false);
            fieldOverlay.setListening(true);
        }
        applySingleLanguage(); // the settings (⚙ pauses) may have picked one meanwhile
        org.telegram.ui.Dictation.DictationAsr.removeListener(downloadsChanged);
        org.telegram.ui.Dictation.DictationAsr.addListener(downloadsChanged);
        updatePlaceholder();
        pushWords();
        AndroidUtilities.cancelRunOnUIThread(watchdog);
        AndroidUtilities.runOnUIThread(watchdog, 250);
    }

    /** [VOICE-FIELD] the text moves into the composer: the field stays until it has landed there (from the preview the
     *  voice is deleted first, ~420 ms), then fades — no empty "Message" moment in between */
    private void handOff(String reason) {
        final boolean fromPreview = state == PAUSED;
        dispose(reason, false);
        final VoiceFieldOverlay f = fieldOverlay;
        if (f == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (state == IDLE && fieldOverlay == f) f.hide();
        }, fromPreview ? 470 : 60);
    }

    private void fieldSend() {
        final String t = text.trim();
        if (t.isEmpty()) return;
        FileLog.d("VoiceLive: field: send " + t.length() + " chars as text");
        dispose("field send", true);
        host.applySend(t, 0);
    }

    /** long press on the field's send button: the text in the composer's send preview (effects, schedule, silent) */
    private void fieldSendPreview() {
        final String t = text.trim();
        if (t.isEmpty() || state != PAUSED) return;
        host.showSendPreview(t, () -> handOff("field send preview"), fieldOverlay);
    }

    private void fieldEdit() {
        startEditing(); // user 11-14: a tap edits right in the field (recording or paused), the keyboard comes up
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-EDIT] editing in place

    private org.telegram.ui.Components.EditTextBoldCursor editView;
    private int editWordsBase; // words already in the edit text; later ones form the live tail
    private int tailStart;
    private float editDim;
    private String lastTail = "";
    private int lastAllSize;

    private void startEditing() {
        if (fieldOverlay == null || state == IDLE) return;
        final ViewGroup root = host.getRoot();
        if (root == null) return;
        if (editView != null) {
            editView.requestFocus();
            AndroidUtilities.showKeyboard(editView);
            return;
        }
        final Theme.ResourcesProvider rp = host.getResourcesProvider();
        // [VF-EDIT-NO-BOUNCE] user 11-25: a manual line break jolted the text up a line and back — the edit text scrolled to
        // the caret while the field was still its old height, then the scroll was clamped back as the field grew. While
        // the whole text fits the field (≤ MAX_LINES) the edit never scrolls: the lines ride the field's growing edge.
        final org.telegram.ui.Components.EditTextBoldCursor et = new org.telegram.ui.Components.EditTextBoldCursor(context) {
            @Override
            public void scrollTo(int x, int y) {
                final android.text.Layout l = getLayout();
                final VoiceFieldOverlay f = fieldOverlay;
                if (y != 0 && l != null && f != null) {
                    final float m = f.getMaxTextHeight();
                    if (m > 0 && l.getHeight() <= m + 1) y = 0;
                }
                super.scrollTo(x, y);
            }
        };
        et.setBackground(null);
        et.setPadding(0, 0, 0, 0);
        et.setIncludeFontPadding(false);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, host.getFieldTextSize());
        et.setTextColor(Theme.getColor(Theme.key_chat_messagePanelText, rp));
        et.setCursorColor(host.getCaretColor()); // user 11-25: the caret = the send button's colour
        // [VOICE-FIELD-EDIT-SELECTION] the selection and its handles in the accent, as the composer's (they were grey)
        org.telegram.ui.ActionBar.ThemeBind.highlightColor(et, Theme.key_chat_inTextSelectionHighlight, rp);
        org.telegram.ui.ActionBar.ThemeBind.editHandlesColor(et, Theme.key_chat_TextSelectionCursor, rp);
        et.setCursorSize(AndroidUtilities.dp(20));
        et.setCursorWidth(2f);
        et.setGravity(android.view.Gravity.TOP | android.view.Gravity.LEFT);
        // user 11-25: the edited (paused) text was cut by a hard line at the field's edges — the same 18 dp fade as the
        // drawn text's
        et.setVerticalFadingEdgeEnabled(true);
        et.setFadingEdgeLength(AndroidUtilities.dp(18));
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        et.setText(text);
        et.setSelection(et.length());
        editWordsBase = lastAllSize = allWords().size();
        tailStart = et.length();
        lastTail = "";
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                text = s.toString();
                if (fieldOverlay != null) fieldOverlay.invalidate();
            }
        });
        final int index = fieldOverlay.getParent() == root ? root.indexOfChild(fieldOverlay) + 1 : root.getChildCount();
        root.addView(et, index, new android.widget.FrameLayout.LayoutParams(1, 1, android.view.Gravity.TOP | android.view.Gravity.LEFT));
        editView = et;
        et.requestFocus();
        AndroidUtilities.runOnUIThread(() -> { if (editView == et) AndroidUtilities.showKeyboard(et); }, 50);
        FileLog.d("VoiceLive: field: editing in place (" + text.length() + " chars, recording " + (state == LIVE ? "on" : "paused") + ")");
        fieldOverlay.invalidate();
    }

    /** the recogniser's words after the ones the edit started with → the live tail at the end of the edit text, replaced
     *  as the recogniser revises it; once the user has typed after it (or into it), it's theirs and a new tail starts */
    private void pushToEdit(java.util.ArrayList<Word> all) {
        final android.text.Editable e = editView.getText();
        if (e == null) return;
        final boolean tailIntact = tailStart >= 0 && tailStart + lastTail.length() == e.length()
            && e.toString().substring(tailStart).equals(lastTail);
        if (!tailIntact) {
            // edited at / after the tail: what was there is theirs now; the words that arrived since (this update)
            // start a fresh tail (they were lost when the freeze took the new count)
            editWordsBase = Math.min(lastAllSize, all.size());
            tailStart = e.length();
            lastTail = "";
        }
        if (editWordsBase > all.size()) editWordsBase = all.size();
        lastAllSize = all.size();
        final StringBuilder b = new StringBuilder();
        for (int i = editWordsBase; i < all.size(); i++) {
            if (b.length() > 0) b.append(' ');
            b.append(all.get(i).w);
        }
        if (b.length() == 0 && lastTail.isEmpty()) return;
        final boolean needSpace = b.length() > 0 && tailStart > 0 && !Character.isWhitespace(e.charAt(tailStart - 1));
        final String tail = b.length() == 0 ? "" : (needSpace ? " " : "") + b;
        if (tail.equals(lastTail)) return;
        e.replace(tailStart, e.length(), tail);
        lastTail = tail;
    }

    /** the edit view sits in the field's text area (the field draws the glass / glow / buttons around it) */
    private void placeEdit(float l, float t, float r, float bottom) {
        final android.view.View et = editView;
        if (et == null || fieldOverlay == null) return;
        final int w = Math.max(1, Math.round(r - l)), h = Math.max(1, Math.round(bottom - t));
        final android.view.ViewGroup.LayoutParams lp = et.getLayoutParams();
        if (lp != null && (lp.width != w || lp.height != h)) {
            lp.width = w;
            lp.height = h;
            et.setLayoutParams(lp);
        }
        // [VOICE-FIELD-EDIT-CLIP] user 11-16: the root doesn't clip its children — an edit text taller than the field's text
        // area drew its other lines outside the field (keyboard open); the edit view is clipped to its own box
        final android.graphics.Rect cb = et.getClipBounds();
        if (cb == null || cb.width() != w || cb.height() != h || cb.left != 0 || cb.top != 0) et.setClipBounds(new android.graphics.Rect(0, 0, w, h));
        // by window positions: the root lays its children out its own way (the keyboard moves things), so the edit view's
        // own left / top can't be assumed — it goes exactly where the field's text area is on screen
        fieldOverlay.getLocationInWindow(locA);
        et.getLocationInWindow(locB);
        final float baseX = locB[0] - et.getTranslationX(), baseY = locB[1] - et.getTranslationY();
        et.setTranslationX(locA[0] + l - baseX);
        et.setTranslationY(locA[1] + t - baseY);
    }

    private final int[] locA = new int[2], locB = new int[2];

    private void endEditing(boolean keepTextInField) {
        final org.telegram.ui.Components.EditTextBoldCursor et = editView;
        if (et == null) return;
        editView = null;
        text = et.getText() == null ? text : et.getText().toString();
        frozen = text.trim(); // [VOICE-FIELD-STYLE] the edit stays as it is (no trim, later words after it)
        frozenBase = allWords().size();
        if (keepTextInField && fieldOverlay != null) { // the field shows the edited text while it fades
            final java.util.ArrayList<String> one = new java.util.ArrayList<>();
            one.add(text);
            fieldOverlay.setWords(one, null, false);
        }
        if (et.hasFocus()) AndroidUtilities.hideKeyboard(et);
        AndroidUtilities.removeFromParent(et);
    }

    private void fieldStyle(Object style) {
        fieldRestyle(style);
    }

    private void fieldEnhance() {
        if (!host.enhanceAllowed()) return;
        fieldRestyle(host.enhanceStyle());
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-STYLE] styles in place
    // user 11-14: Enhance / a style no longer drops the voice — the field's text is restyled in place (the voice stays to
    // listen / send / resume). A styled (or hand-edited) text is "frozen": a trim no longer touches it until ↶; words
    // recorded later go on after it.

    private String frozen;          // the field's text when it no longer follows the words (styled / edited), else null
    private int frozenBase;         // words already inside it; later ones are its tail
    private String styleSrc;        // the text every style works on (the one before the first style)
    private boolean styleSrcFrozen; // that text was itself frozen (edited) — ↶ returns to it, not to the words
    private boolean styling;

    private void fieldRestyle(Object style) {
        if (style == null || styling || fieldOverlay == null) return;
        if (editView != null) {
            endEditing(false); // the edit becomes the frozen text below
        }
        if (styleSrc == null) {
            styleSrc = text.trim();
            styleSrcFrozen = frozen != null;
        }
        final String src = styleSrc;
        if (src.isEmpty()) return;
        styling = true;
        fieldOverlay.setBusy(true);
        FileLog.d("VoiceLive: field: style " + host.styleTitle(style) + " in place on " + src.length() + " chars");
        final long busyFrom = android.os.SystemClock.uptimeMillis();
        host.runAiStyle(style, src, result0 -> {
            // the thinking shows for at least 1.2 s (as the first VTT), then flows straight into the rebuild
            final long wait = Math.max(0, busyFrom + 1200 - android.os.SystemClock.uptimeMillis());
            AndroidUtilities.runOnUIThread(() -> {
            final String result = result0;
            styling = false;
            if (state == IDLE) {
                if (fieldOverlay != null) fieldOverlay.setBusy(false);
                return;
            }
            if (result == null || result.trim().isEmpty()) {
                FileLog.d("VoiceLive: field: style failed");
                if (fieldOverlay != null) fieldOverlay.setBusy(false);
                return;
            }
            frozen = result.trim();
            frozenBase = allWords().size();
            if (fieldOverlay != null) {
                fieldOverlay.setRevertShown(true);
                fieldOverlay.setRebuildNext(true); // the first VTT's rebuild (old text → stardust → new text)
            }
            pushWords(); // (still busy here: the old text is snapshotted with its thinking shimmer, as the first VTT)
            if (fieldOverlay != null) {
                fieldOverlay.setRebuildNext(false);
                fieldOverlay.setBusy(false);
            }
            }, wait);
        });
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-LANG] the language pill
    // (wired to the on-device engine's languages where it exists: merge/voice-live; here no pill)

    private boolean fieldHasLanguages() {
        return org.telegram.ui.Dictation.DictationAsr.isUsable() && org.telegram.ui.Dictation.DictationAsr.languages().length > 0;
    }

    /** the language menu (as the full-screen look's), grown out of the field's language pill */
    private void fieldLanguageClick() {
        if (fieldOverlay == null || state != LIVE && state != PAUSED) return; // paused: the pick is heard from the resume on
        final String[] langs = org.telegram.ui.Dictation.DictationAsr.languages();
        final java.util.ArrayList<CharSequence> names = new java.util.ArrayList<>();
        names.add(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextAutoDetect));
        final boolean auto = org.telegram.ui.Dictation.DictationAsr.isAutoDetect();
        int checked = auto ? 0 : -1;
        for (int i = 0; i < langs.length; i++) {
            names.add(org.telegram.ui.Dictation.DictationController.languageName(langs[i])); // [ASR-VARIANTS] a variant, if any, goes under it (LangVariants.subtitle)
            if (!auto && checked < 0 && org.telegram.ui.Dictation.DictationAsr.isLanguageEnabled(langs[i])) checked = i + 1;
        }
        final org.telegram.messenger.Utilities.Callback<Integer> onPick = i -> {
            if (i == 0) {
                org.telegram.ui.Dictation.DictationAsr.setAutoDetect(true);
                return;
            }
            final String lang = langs[i - 1];
            final org.telegram.ui.Dictation.DictationAsr.Model m = org.telegram.ui.Dictation.DictationAsr.modelOf(lang);
            final boolean needsDownload = m != null && !org.telegram.ui.Dictation.DictationAsr.isDownloaded(m);
            org.telegram.ui.Dictation.DictationAsr.selectLanguage(lang);
            org.telegram.ui.Dictation.DictationAsr.download(m, lang);
            if (needsDownload && state == LIVE && editView == null && frozen == null) {
                // the running session's words in the old language go at once ("Downloading models…"), the re-heard
                // text in the new one comes after; words of earlier sessions (before a resume) aren't heard again, so stay
                sess.clear();
                pushWords();
            }
            fieldLanguage = org.telegram.ui.Dictation.DictationController.shownName(lang);
            if (fieldOverlay != null) fieldOverlay.setLanguage(fieldLanguage);
            if (state == LIVE && recognizer != null) recognizer.setLanguage(lang); // the recording so far is heard again in it
            updatePlaceholder();
        };
        host.showFieldLanguageMenu(fieldOverlay, names, checked, variants(langs, auto, onPick), onPick, this::fieldSpeechSettings); // Settings is the menu's last item too
    }

    /** ⚙: the voice pauses into its preview (the field with it), the speech settings open */
    private void fieldSpeechSettings() {
        if (state == PAUSED) { // already the paused preview: the settings right away
            sync();
            host.openSpeechSettings();
            return;
        }
        if (state != LIVE) return;
        host.pauseRecording();
        // the settings open once the field is paused: leaving the chat then keeps its text (opened at once, the field was
        // still listening and the text was lost)
        AndroidUtilities.runOnUIThread(() -> {
            sync();
            host.openSpeechSettings();
        }, 300);
    }

    private void fieldRevert() {
        if (styleSrc == null || styling) return;
        FileLog.d("VoiceLive: field: back to the text before the style");
        if (styleSrcFrozen) {
            frozen = styleSrc;
            frozenBase = allWords().size();
        } else {
            frozen = null; // the words again: the trim crops them
        }
        styleSrc = null;
        if (fieldOverlay != null) {
            fieldOverlay.setRevertShown(false);
            fieldOverlay.setRebuildNext(true);
        }
        pushWords();
        if (fieldOverlay != null) fieldOverlay.setRebuildNext(false);
    }

    /** Self-check: a live session must be receiving the recorder's audio. */
    private final Runnable tapCheck = () -> {
        if (state != LIVE) return;
        if (tapChunks == 0) {
            FileLog.w("VoiceLive: SELF-CHECK FAILED: no PCM from the recorder tap 1.5 s after lock (neither MediaController nor AudioCapture fed it)");
        } else {
            FileLog.d("VoiceLive: self-check ok: chunks=" + tapChunks + " in=" + tapBytesIn + "B out=" + tapBytesOut + "B (ratio "
                + (tapBytesOut > 0 ? String.format(java.util.Locale.US, "%.2f", (double) tapBytesIn / tapBytesOut) : "-") + ", expect 3.00 at 48 kHz)"
                + " source=" + sourceName(tapSource));
        }
    };

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (state == IDLE) return;
            sync();
            if (state != IDLE) AndroidUtilities.runOnUIThread(this, 250);
        }
    };

    /** Everything off; the overlay fades out. Safe to call any time. */
    public void dispose(String reason) {
        dispose(reason, true);
    }

    // ---------------------------------------------------------------- [VOICE-FIELD-KEEP]
    // user 11-14: leaving the chat (or the app) with a paused voice lost its text, and the island glyphs fell back to
    // their plain strength. The paused field's state is kept per chat while its voice draft lives and comes back with it.

    private static final class Snap {
        final java.util.ArrayList<Word> words = new java.util.ArrayList<>();
        long totalMs;
        float trimL, trimR;
        String frozen, styleSrc;
        int frozenBase;
        boolean styleSrcFrozen;
        String language; // the pill's language (detected or picked)
    }

    private static final java.util.HashMap<String, Snap> SAVED = new java.util.HashMap<>();

    private String snapKey() {
        return host.getCurrentAccount() + ":" + host.getDialogId();
    }

    private static Word copyWord(Word w) {
        final Word c = new Word(w.w, w.ms);
        c.st = w.st;
        return c;
    }

    private void saveSnap() {
        final Snap sn = new Snap();
        for (Word w : words) sn.words.add(copyWord(w));
        for (Word w : sess) sn.words.add(copyWord(w));
        sn.totalMs = totalMs;
        sn.trimL = trimL;
        sn.trimR = trimR;
        sn.frozen = frozen;
        sn.frozenBase = frozenBase;
        sn.styleSrc = styleSrc;
        sn.styleSrcFrozen = styleSrcFrozen;
        sn.language = fieldLanguage;
        SAVED.put(snapKey(), sn);
        FileLog.d("VoiceLive: field: kept for the chat (" + sn.words.size() + " words" + (frozen != null ? ", styled / edited" : "") + ")");
    }

    private void restorePaused(Snap sn) {
        field = true;
        words.clear();
        for (Word w : sn.words) words.add(copyWord(w));
        sess.clear();
        totalMs = sn.totalMs;
        frozen = sn.frozen;
        frozenBase = Math.min(sn.frozenBase, words.size());
        styleSrc = sn.styleSrc;
        styleSrcFrozen = sn.styleSrcFrozen;
        fieldLanguage = sn.language;
        state = PAUSED;
        trimL = 0;
        trimR = 1;
        trimming = false;
        // a trim made before leaving: when the restored preview no longer shows it (the draft kept only the cut audio),
        // the cut words go for good and the timeline shifts, as on a resume after a trim
        final boolean hadTrim = sn.trimL > .001f || sn.trimR < .999f;
        final boolean showsTrim = host.getTrim(trimTmp) && (trimTmp[0] > .001f || trimTmp[1] < .999f);
        if (hadTrim && !showsTrim && totalMs > 0) {
            trimL = sn.trimL;
            trimR = sn.trimR;
            final boolean[] cut = cutFlags(words);
            final long l = (long) (trimL * totalMs), r = (long) (trimR * totalMs);
            final java.util.ArrayList<Word> kept = new java.util.ArrayList<>();
            for (int i = 0; i < words.size(); i++) {
                if (cut[i]) continue;
                final Word w = words.get(i);
                w.ms = Math.max(0, w.ms - l);
                if (w.st >= 0) w.st = Math.max(0, w.st - l);
                kept.add(w);
            }
            words.clear();
            words.addAll(kept);
            totalMs = Math.max(0, r - l);
            trimL = 0;
            trimR = 1;
        } else if (showsTrim) {
            trimL = trimTmp[0];
            trimR = trimTmp[1];
        }
        FileLog.d("VoiceLive: field: back with the chat (" + words.size() + " words, " + totalMs + " ms)");
        showField();
        if (fieldOverlay != null) {
            fieldOverlay.setListening(false);
            fieldOverlay.setPaused(true);
            fieldOverlay.setRevertShown(styleSrc != null);
            fieldOverlay.showNow(); // no entrance: it was there when the chat was left
            // showNow() starts the pill as a new voice ("Detecting…"): the language it had comes back (a single one
            // picked in the settings meanwhile wins)
            fieldOverlay.setLanguage(fieldLanguage);
            applySingleLanguage();
        }
        pushWords();
        AndroidUtilities.cancelRunOnUIThread(trimPoll);
        AndroidUtilities.runOnUIThread(trimPoll, 50);
        AndroidUtilities.cancelRunOnUIThread(watchdog);
        AndroidUtilities.runOnUIThread(watchdog, 250); // resumed / sent / deleted: sync() takes it from here
    }

    private void dispose(String reason, boolean hideOverlay) {
        if (state == IDLE && overlay == null && fieldOverlay == null) return;
        final boolean keep = field && state == PAUSED && host.hasVoiceDraft() && ("chat paused".equals(reason) || "destroy".equals(reason));
        if (field && state != IDLE && !keep) SAVED.remove(snapKey()); // the voice is gone / sent / a new one: forget
        if (state != IDLE) {
            FileLog.d("VoiceLive: dispose (" + reason + ") state=" + (state == LIVE ? "live" : state == REVIEW ? "review" : state == PAUSED ? "paused" : "buffering") + " chars=" + text.length()
                + " chunks=" + tapChunks);
        }
        state = IDLE;
        beforeStyle = null;
        AndroidUtilities.cancelRunOnUIThread(trimPoll);
        if (finishing != null) {
            finishing.cancel();
            finishing = null;
        }
        endEditing(true);
        if (keep) {
            if (finishing == null) commitSession();
            saveSnap();
        }
        frozen = null;
        styleSrc = null;
        styling = false;
        // [VF-MIC-LEAVE] the field's exit drives the line (and resets it when it's gone); without an exit: at once
        if (!(hideOverlay && fieldOverlay != null && fieldOverlay.isShown2())) host.setFieldMicLine(Float.NaN, 0);
        if (hideOverlay && fieldOverlay != null) fieldOverlay.hide();
        AndroidUtilities.cancelRunOnUIThread(reviewWatch);
        org.telegram.ui.Dictation.DictationAsr.removeListener(downloadsChanged);
        AndroidUtilities.cancelRunOnUIThread(watchdog);
        AndroidUtilities.cancelRunOnUIThread(tapCheck);
        stopAudio();
        if (hideOverlay && overlay != null) overlay.hide();
    }

    private void stopAudio() {
        VoiceLiveTap.clearSink(this);
        if (recognizer != null) {
            recognizer.cancel(); // stops the external audio too
            recognizer = null;
        }
        if (audio != null) {
            audio.stop();
            audio = null;
        }
        resampler = null;
    }

    public void onDestroy() {
        dispose("destroy");
        if (overlay != null) {
            AndroidUtilities.removeFromParent(overlay);
            overlay = null;
        }
        if (fieldOverlay != null) {
            AndroidUtilities.removeFromParent(fieldOverlay);
            fieldOverlay = null;
        }
    }

    // ---------------------------------------------------------------- tap (recorder thread)

    @Override
    public void onPcm(ByteBuffer buf, int len, int sampleRate, int source) {
        final DictationAudio a = audio;
        final VoiceLiveResampler r = resampler;
        if (a == null || r == null) return;
        tapRate = sampleRate;
        tapSource = source;
        tapChunks++;
        tapBytesIn += len;
        final int n = r.process(buf, len, sampleRate);
        if (r.factor() <= 0) {
            if (!tapWarnedRate) {
                tapWarnedRate = true;
                FileLog.w("VoiceLive: recorder rate " + sampleRate + " Hz isn't a multiple of 16 kHz: no transcript");
            }
            return;
        }
        if (n > 0) {
            tapBytesOut += n;
            a.push(r.output(), n);
        }
    }

    private static String sourceName(int s) {
        return s == VoiceLiveTap.SOURCE_V2 ? "AudioRecorderV2" : "none";
    }

    // ---------------------------------------------------------------- recogniser (UI thread)

    @Override
    public void onLevel(float level) {
        if (state != LIVE) return;
        if (field) {
            if (fieldOverlay != null) fieldOverlay.setLevel(level);
        } else if (overlay != null) overlay.setLevel(level);
    }

    @Override
    public void onText(String full) {
        onText(full, -1);
    }

    @Override
    public void onText(String full, int stable) {
        if (state != LIVE) return;
        text = full == null ? "" : full;
        if (overlay != null) overlay.setText(text, stable); // [VOICE-LIVE-STABLE] the streaming tail at half colour
    }

    @Override
    public void onLanguage(String lang) {
        final String name = lang == null ? null : org.telegram.ui.Dictation.DictationController.shownName(lang);
        if (overlay != null && state == LIVE) overlay.setLanguage(name);
        if (fieldOverlay != null && field && state == LIVE) { // [VOICE-FIELD-LANG]
            fieldLanguage = name;
            fieldOverlay.setLanguage(name);
        }
    }

    // ---------------------------------------------------------------- [VOICE-LIVE-LANG] language pill, model downloads

    /** the field pill's language — detected or picked — kept here (the pill is reset when the field is shown again)
     *  and with the paused voice when the chat is left */
    private String fieldLanguage;

    /** one language picked (here or in the settings): its name on the pill, no "Detecting…" */
    private void applySingleLanguage() {
        final String single = org.telegram.ui.Dictation.DictationAsr.singleLanguage();
        if (single == null) return;
        final String name = org.telegram.ui.Dictation.DictationController.shownName(single);
        if (overlay != null) overlay.setLanguage(name);
        if (fieldOverlay != null && field) {
            fieldLanguage = name;
            fieldOverlay.setLanguage(name);
        }
    }

    private final Runnable downloadsChanged = () -> {
        if (state == LIVE) updatePlaceholder();
    };

    /** "Listening…", or — while a model this recording needs is still downloading — "Downloading models… 0 / 32MB" */
    private void updatePlaceholder() {
        final long[] p = new long[2];
        final String ph = !org.telegram.ui.Dictation.DictationAsr.missingProgress(p) ? null
            : org.telegram.messenger.LocaleController.formatString(org.telegram.messenger.R.string.SpeechToTextDownloadingModels, Math.round(p[0] / 1048576.0), Math.max(1, Math.round(p[1] / 1048576.0)));
        if (overlay != null) overlay.setPlaceholder(ph);
        if (fieldOverlay != null && field) fieldOverlay.setPlaceholder(ph); // [VOICE-FIELD-LANG]
    }

    @Override
    public void onLanguageClick() {
        if (overlay == null || state != LIVE) return;
        final String[] langs = org.telegram.ui.Dictation.DictationAsr.languages();
        final java.util.ArrayList<CharSequence> names = new java.util.ArrayList<>();
        names.add(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextAutoDetect));
        final boolean auto = org.telegram.ui.Dictation.DictationAsr.isAutoDetect();
        int checked = auto ? 0 : -1;
        for (int i = 0; i < langs.length; i++) {
            names.add(org.telegram.ui.Dictation.DictationController.languageName(langs[i])); // [ASR-VARIANTS] a variant, if any, goes under it (LangVariants.subtitle)
            if (!auto && checked < 0 && org.telegram.ui.Dictation.DictationAsr.isLanguageEnabled(langs[i])) checked = i + 1;
        }
        final org.telegram.messenger.Utilities.Callback<Integer> onPick = i -> {
            if (i == 0) {
                org.telegram.ui.Dictation.DictationAsr.setAutoDetect(true);
                return;
            }
            final String lang = langs[i - 1];
            // the language alone from now on (as in the settings), its model downloading if it isn't there; the
            // recording so far is heard again in it
            final org.telegram.ui.Dictation.DictationAsr.Model m = org.telegram.ui.Dictation.DictationAsr.modelOf(lang);
            final boolean needsDownload = m != null && !org.telegram.ui.Dictation.DictationAsr.isDownloaded(m);
            org.telegram.ui.Dictation.DictationAsr.selectLanguage(lang);
            org.telegram.ui.Dictation.DictationAsr.download(m, lang);
            if (needsDownload && state == LIVE && overlay != null) {
                // the old language's text is dropped right away: "Downloading model…", then the re-heard text in the new one
                text = "";
                overlay.restartText();
            }
            if (overlay != null) overlay.setLanguage(org.telegram.ui.Dictation.DictationController.shownName(lang));
            if (state == LIVE && recognizer != null) recognizer.setLanguage(lang);
            updatePlaceholder();
        };
        host.showLanguageMenu(overlay, names, checked, variants(langs, auto, onPick), onPick);
    }

    /** [ASR-VARIANTS] A language row's variants: the one in use (its label, under the language's name: "Latin"), their
     *  names ("Uzbek (Latin)"…), the one ticked (-1: none), and picking one by its index. */
    public static final class LangVariants {
        public final CharSequence subtitle;
        public final java.util.List<CharSequence> names;
        public final int checked;
        public final org.telegram.messenger.Utilities.Callback<Integer> onPick;

        LangVariants(CharSequence subtitle, java.util.List<CharSequence> names, int checked, org.telegram.messenger.Utilities.Callback<Integer> onPick) {
            this.subtitle = subtitle;
            this.names = names;
            this.checked = checked;
            this.onPick = onPick;
        }
    }

    /** [ASR-VARIANTS] The variants of each language menu row (row 0, Auto-Detect, and a language with one: null); the one in
     *  use ticked when its language is the one picked; picking one makes it its language's and picks the row. */
    private static java.util.List<LangVariants> variants(String[] langs, boolean auto, org.telegram.messenger.Utilities.Callback<Integer> onPick) {
        final java.util.ArrayList<LangVariants> out = new java.util.ArrayList<>();
        out.add(null);
        for (int i = 0; i < langs.length; i++) {
            final String lang = langs[i];
            final int row = i + 1;
            final org.telegram.ui.Dictation.DictationAsr.Model m = org.telegram.ui.Dictation.DictationAsr.modelOf(lang);
            final String[] v = m != null ? m.variants(lang) : new String[0];
            if (v.length < 2) {
                out.add(null);
                continue;
            }
            final String current = org.telegram.ui.Dictation.DictationAsr.variant(m, lang);
            final java.util.ArrayList<CharSequence> names = new java.util.ArrayList<>();
            int checked = -1;
            for (int j = 0; j < v.length; j++) {
                names.add(org.telegram.ui.Dictation.DictationController.variantFullName(v[j]));
                if (!auto && org.telegram.ui.Dictation.DictationAsr.isLanguageEnabled(lang) && v[j].equals(current)) checked = j;
            }
            out.add(new LangVariants(org.telegram.ui.Dictation.DictationController.variantName(current), names, checked, j -> {
                org.telegram.ui.Dictation.DictationAsr.setVariant(lang, v[j]);
                onPick.run(row);
            }));
        }
        return out;
    }

    @Override
    public void onSettingsClick() {
        if (state != LIVE) return;
        host.pauseRecording(); // the voice is kept as the usual paused preview
        host.openSpeechSettings();
    }

    @Override
    public void onStopped(String full, String error) {
        if (state != LIVE) return;
        if (full != null && !full.isEmpty()) text = full;
        recognizerDone = true;
        FileLog.d("VoiceLive: recogniser ended error=" + error + " chars=" + text.length() + " (the voice recording goes on)");
        recognizer = null; // finished by itself: it has already released the external audio
        VoiceLiveTap.clearSink(this);
        audio = null;
        resampler = null;
        if (TextUtils.isEmpty(text.trim())) {
            // nothing heard and nothing more to come: the overlay would only be in the way of the voice message
            if (overlay != null) overlay.hide();
        } else if (overlay != null) {
            overlay.setText(text);
            overlay.setListening(false);
        }
    }

    // ---------------------------------------------------------------- overlay

    private void showOverlay() {
        final ViewGroup root = host.getRoot();
        if (root == null) return;
        if (overlay == null) {
            overlay = new VoiceLiveOverlay(context, host.getResourcesProvider(), this);
        }
        final View composer = host.getComposerChild();
        int index = composer != null && composer.getParent() == root ? root.indexOfChild(composer) : -1;
        if (overlay.getParent() != root || index >= 0 && root.indexOfChild(overlay) != index - 1) {
            AndroidUtilities.removeFromParent(overlay);
            index = composer != null && composer.getParent() == root ? root.indexOfChild(composer) : -1;
            if (index >= 0) {
                root.addView(overlay, index, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, android.view.Gravity.BOTTOM));
            } else {
                root.addView(overlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, android.view.Gravity.BOTTOM));
                FileLog.w("VoiceLive: composer isn't a direct child of the root: overlay on top");
            }
        }
        overlay.setAccent(host.getAccentColor());
        overlay.show();
        FileLog.d("VoiceLive: overlay shown at index " + root.indexOfChild(overlay) + "/" + root.getChildCount());
    }

    @Override
    public void onEditClick() {
        final String t = text.trim();
        if (t.isEmpty()) return;
        FileLog.d("VoiceLive: Edit: " + t.length() + " chars → field");
        host.applyEdit(t, flyToField("edit"));
    }

    @Override
    public void onSendClick() {
        final String t = text.trim();
        if (t.isEmpty()) return;
        FileLog.d("VoiceLive: Send: " + t.length() + " chars as text");
        host.applySend(t, flyToField("send"));
    }

    @Override
    public void onEditMenuClick(android.graphics.RectF anchor) {
        if (text.trim().isEmpty() || overlay == null) return;
        // user 11-13: the chat's ⋮ menu code — it grows out of the Edit pill's own glass, folds back on an outside tap
        host.showAiStylesMenu(overlay, style -> {
            if (text.trim().isEmpty()) return;
            enterReview(style); // pause + restyle here, nothing sent / moved yet
        });
    }

    /** [VOICE-LIVE-FLY] stops listening and sends the transcript flying into the message field; returns when the field
     *  should take the text (the overlay cross-fades into it), 0 when it can't fly */
    private static final boolean FLY = false; // user 11-13: the flight looked off — back to the instant hand-over (code kept)

    private long flyToField(String reason) {
        if (!FLY) {
            dispose(reason, true);
            return 0;
        }
        final android.graphics.RectF field = new android.graphics.RectF();
        final boolean can = overlay != null && host.getFieldTextRect(field);
        dispose(reason, !can);
        if (!can) return 0;
        return overlay.flyTo(field, host.getFieldTextSize());
    }

    @Override
    public float getInputTop() {
        return host.getInputTopInRoot();
    }

    @Override
    public float getPauseCenterY() {
        return host.getPauseCenterYInRoot();
    }

    @Override
    public void onHidden() {
        if (overlay != null) {
            AndroidUtilities.removeFromParent(overlay);
            FileLog.d("VoiceLive: overlay removed");
        }
    }
}
