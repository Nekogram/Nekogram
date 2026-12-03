package org.telegram.ui.Stories.recorder;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Dictation.DictationAsr;
import org.telegram.ui.Dictation.DictationController;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Captions of a video, made on the device: the video's audio is decoded to 16 kHz mono, tinylid hears which language is
 * spoken there ({@link #isAvailable}: one a speech model has), and — once asked for ({@link #start}) — tinyasr turns it
 * into text with word timings, cut into short segments shown one at a time. The speech is recognized in chunks, where
 * the video is first ({@link #setPosition}), so captions come where they're watched, whatever the video's length.
 * Nothing here knows of an editor: a player can use it the same way.
 */
public class StoryCaptions {

    /** One caption: shown from {@code start} to {@code end} (ms of the video). */
    public static class Segment {
        public long start, end;
        public CharSequence text;
        public int[] words; // 4 ints a word: char start, char end (in text), start ms, end ms (of the video)
        public boolean edited; // by the user: the recognizer doesn't touch its text anymore
    }

    public interface Listener {
        /** The model is being downloaded ({@code read} of {@code total} bytes so far), or not anymore. */
        void onDownload(boolean downloading, long read, long total);
        /** The segments so far (the same list, updated); {@code done}: all of them. */
        void onSegments(ArrayList<Segment> segments, boolean done);
        void onFailed();
    }

    private static final String TAG = "Dictation";
    private static final long MAX_DURATION_MS = 10 * 60 * 1000L; // of one decode
    private static final long RANGE_SLACK_MS = 500;
    // the language is heard in the beginning only (fast: the button shows a second after the editor opens); with no
    // speech there, in a longer beginning
    private static final long[] DETECT_MS = {30_000, 90_000};
    // The speech is recognized a chunk at a time, the chunk the video is at first (then the ones after it, then the
    // rest): the captions of what is being watched come in a couple of seconds, however long the video, and follow a
    // seek. Chunks are cut where it's quietest near every CHUNK_MS (at a pause, if there's one), and each is recognized
    // with OVERLAP_MS of the audio beyond its cuts: a word at a cut is heard whole by both chunks, and kept by the one
    // its middle is in — never recognized from half of it.
    private static final long CHUNK_MS = 30_000, CUT_SEARCH_MS = 2_000, OVERLAP_MS = 1_500;
    private static final int MAX_SEGMENT_CHARS = 36;
    private static final long MAX_WORD_GAP_MS = 700;
    private static final long SEGMENT_TAIL_MS = 300;

    /** Where the video's audio is read from. */
    public interface Source {
        /** What tells this video from another (for what was heard of it before). */
        String key();
        /** Gives {@code extractor} the video; returns what to close when it's done with (or null). */
        java.io.Closeable open(MediaExtractor extractor) throws java.io.IOException;
    }

    /** A video that is all on the device. */
    public static Source fromFile(File file) {
        final String path = file.getAbsolutePath();
        return new Source() {
            @Override
            public String key() {
                return path + "|" + file.length() + "|" + file.lastModified();
            }

            @Override
            public java.io.Closeable open(MediaExtractor extractor) throws java.io.IOException {
                extractor.setDataSource(path);
                return null;
            }
        };
    }

    /**
     * A video being streamed (a tg:// uri of FileStreamLoadOperation, as the player is given): read through the
     * loader, which downloads the parts asked for — the index and the chunks recognized, not the whole video. Null: not
     * such a uri.
     */
    public static Source fromStream(android.net.Uri uri) {
        final Long size = uri == null ? null : org.telegram.messenger.Utilities.parseLong(uri.getQueryParameter("size"));
        if (size == null || size <= 0) return null;
        return new Source() {
            @Override
            public String key() {
                return "tg|" + uri.getQueryParameter("id") + "|" + size;
            }

            @Override
            public java.io.Closeable open(MediaExtractor extractor) throws java.io.IOException {
                final StreamSource source = new StreamSource(uri, size);
                extractor.setDataSource(source);
                return source;
            }
        };
    }

    private static final class StreamSource extends android.media.MediaDataSource {
        private final android.net.Uri uri;
        private final long size;
        private volatile org.telegram.messenger.FileStreamLoadOperation operation;
        private long position = -1;
        private volatile boolean closed;

        StreamSource(android.net.Uri uri, long size) {
            this.uri = uri;
            this.size = size;
        }

        @Override
        public synchronized int readAt(long at, byte[] buffer, int offset, int length) throws java.io.IOException {
            if (closed) throw new java.io.IOException("closed");
            if (at >= size) return -1;
            if (length == 0) return 0;
            if (operation == null || at != position) { // somewhere else: the loader from there
                final org.telegram.messenger.FileStreamLoadOperation old = operation;
                operation = null;
                if (old != null) old.close();
                final org.telegram.messenger.FileStreamLoadOperation op = new org.telegram.messenger.FileStreamLoadOperation();
                op.open(new androidx.media3.datasource.DataSpec(uri, at, androidx.media3.common.C.LENGTH_UNSET));
                operation = op;
                position = at;
            }
            final int read = operation.read(buffer, offset, length); // waits for the part to be downloaded
            if (closed) throw new java.io.IOException("closed");
            if (read <= 0) return read == 0 ? 0 : -1;
            position += read;
            return read;
        }

        @Override
        public long getSize() {
            return size;
        }

        @Override
        public void close() {
            closed = true;
            final org.telegram.messenger.FileStreamLoadOperation op = operation; // not under the lock: a read may be waiting in it
            if (op != null) {
                try {
                    op.close();
                } catch (Throwable ignore) {}
            }
        }
    }

    // what the decodes going on read from: closed with this (a read waiting for a download ends then)
    private final java.util.Set<java.io.Closeable> activeSources = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    public interface Position {
        /** The video's position now, ms. */
        long get();
    }

    private static final class Chunk {
        String text; // null: nothing recognized (yet)
        int[] words; // 4 ints a word: char start, char end (in text), start ms, end ms (of the video)
        boolean done;
    }

    // the last video heard: the editor is reopened on the same file more than once
    private static String cacheKey;
    private static DictationAsr.Route cacheRoute;

    private final String key;
    private final Source file;
    private int lookahead = -1;
    private final Runnable onAvailable;
    private DictationAsr.Route route;
    private int generation;
    private boolean destroyed;

    private final java.util.TreeMap<Integer, Chunk> chunks = new java.util.TreeMap<>();
    private final java.util.HashMap<Integer, Long> cuts = new java.util.HashMap<>(); // where chunk i begins, ms
    private long fileEnd = Long.MAX_VALUE; // where the audio ends, once a decode has run into it
    private long rangeStart, rangeEnd;
    private Position position;
    private boolean started, busy, anyRecognized, reportedDone;

    private final ArrayList<Segment> segments = new ArrayList<>();
    private Listener listener;
    private Measurer measurer;
    private float maxLineWidth;
    private Runnable cancel;
    private Runnable progressListener;

    /**
     * Starts hearing the language of {@code file} from {@code startMs} to {@code endMs} (the part that is kept);
     * {@code onAvailable} (main thread) once captions can be made of it.
     */
    public StoryCaptions(File file, long startMs, long endMs, Runnable onAvailable) {
        this(fromFile(file), startMs, endMs, onAvailable);
    }

    public StoryCaptions(Source file, long startMs, long endMs, Runnable onAvailable) {
        this.file = file;
        this.onAvailable = onAvailable;
        this.rangeStart = startMs;
        this.rangeEnd = endMs;
        this.key = file.key() + "|" + startMs;
        if (key.equals(cacheKey)) {
            route = cacheRoute;
            return;
        }
        new Thread(() -> {
            DictationAsr.Route r = null;
            try {
                final long[] offset = {startMs};
                for (long window : DETECT_MS) {
                    final boolean whole = endMs > startMs && endMs <= startMs + window + RANGE_SLACK_MS;
                    final long t0 = android.os.SystemClock.elapsedRealtime();
                    final float[] samples = decode(file, startMs, whole ? endMs : startMs + window, offset);
                    float peak = 0;
                    for (int i = 0; samples != null && i < samples.length; i += 7) peak = Math.max(peak, Math.abs(samples[i]));
                    Log.d(TAG, "captions: " + (samples == null ? "no audio" : samples.length / 16 + " ms of audio (peak " + Math.round(peak * 100) + "%)") + " from " + startMs + " ms, decoded in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
                    if (samples == null || destroyed) break;
                    r = DictationAsr.detectRoute(samples);
                    // nothing more to hear: that was all of it, or the file ended before the window did
                    if (r != null || whole || samples.length / 16 < window - 2000) break;
                }
                Log.d(TAG, "captions: " + (r != null ? "can be made, " + r : "can't be made (no speech in a language with a model)"));
            } catch (Throwable e) {
                Log.e(TAG, "captions: can't hear the video", e);
                FileLog.e(e);
            }
            final DictationAsr.Route finalRoute = r;
            AndroidUtilities.runOnUIThread(() -> {
                if (finalRoute != null) {
                    // only what was heard is remembered: a "no" may be of a file that wasn't all there yet
                    cacheKey = key;
                    cacheRoute = finalRoute;
                }
                if (destroyed) return;
                route = finalRoute;
                if (finalRoute != null && this.onAvailable != null) this.onAvailable.run();
            });
        }, "StoryCaptions").start();
    }

    /** Speech in a language a speech model knows was heard in the video. */
    public boolean isAvailable() {
        return route != null;
    }

    /** The heard language's model is on the device: captions can start with no download. */
    public boolean isModelReady() {
        return route != null && (DictationAsr.isLoaded(route.model) || DictationAsr.isDownloaded(route.model));
    }

    /** The heard language's name, in the app's language. */
    public String languageName() {
        return route == null ? "" : DictationController.languageName(route.first());
    }

    public boolean isStarted() {
        return started;
    }

    /**
     * Only the chunk the video is in and this many after it are recognized (a player: an hour of video isn't captioned
     * for the minute watched); −1, as at first: all of the part kept (an editor: the captions go into the video).
     */
    public void setLookahead(int chunks) {
        lookahead = chunks;
    }

    /** Where the video is: its captions are made first (and again after a seek). */
    public void setPosition(Position position) {
        this.position = position;
    }

    /**
     * Recognizes the video's speech (the model downloading first if it isn't here), a chunk at a time: where the video
     * is first, then the rest from {@code startMs} to {@code endMs} (the part that is kept; an end of 0: to the end).
     * What was recognized before a {@link #stop} is kept.
     */
    public void start(long startMs, long endMs, Listener listener) {
        this.listener = listener;
        if (!isAvailable()) return;
        rangeStart = startMs;
        rangeEnd = endMs;
        started = true;
        reportedDone = false;
        if (!segments.isEmpty()) listener.onSegments(segments, false);
        pump();
    }

    private static int chunkOf(long ms) {
        return (int) (Math.max(0, ms) / CHUNK_MS);
    }

    private boolean isDone(int index) {
        final Chunk c = chunks.get(index);
        return c != null && c.done || index * CHUNK_MS >= fileEnd;
    }

    /**
     * The captions at {@code ms} of the video aren't made yet (they will be: this asks for them). For the "…" shown
     * in their place.
     */
    public boolean isPendingAt(long ms) {
        if (!started || destroyed || isDone(chunkOf(ms))) return false;
        pump();
        return true;
    }

    /** The next chunk, if none is being recognized: the one the video is at, else the first one left of the part kept. */
    private void pump() {
        if (!started || busy || destroyed || route == null) return;
        final int first = chunkOf(rangeStart);
        final int last = rangeEnd > rangeStart ? chunkOf(rangeEnd - 1) : fileEnd != Long.MAX_VALUE ? chunkOf(fileEnd - 1) : Integer.MAX_VALUE;
        final int at = chunkOf(position != null ? position.get() : rangeStart);
        int pick = -1;
        if (!isDone(at)) {
            pick = at;
        } else if (lookahead >= 0) {
            for (int i = at + 1; i <= at + lookahead && pick < 0; ++i) {
                if (i * CHUNK_MS >= fileEnd) break;
                if (!isDone(i)) pick = i;
            }
            if (pick < 0) return; // enough for now: more when the video gets there
        } else {
            for (int i = Math.max(first, at); i <= last && pick < 0; ++i) { // on from where the video is
                if (i * CHUNK_MS >= fileEnd) break;
                if (!isDone(i)) pick = i;
            }
            for (int i = first; i < at && i <= last && pick < 0; ++i) {
                if (!isDone(i)) pick = i;
            }
        }
        if (pick < 0) {
            if (!reportedDone && listener != null) {
                reportedDone = true;
                listener.onSegments(segments, true);
            }
            return;
        }
        recognize(pick);
    }

    /** Where it's quietest in {@code samples} (16 kHz) between {@code from} and {@code to} (indices): a place to cut. */
    private static int quietest(float[] samples, int from, int to) {
        final int frame = 1600, hop = 800; // 100 ms every 50 ms
        from = Math.max(0, from);
        to = Math.min(samples.length, to);
        int best = Math.max(0, Math.min(samples.length, (from + to) / 2));
        double bestEnergy = Double.MAX_VALUE;
        for (int i = from; i + frame <= to; i += hop) {
            double e = 0;
            for (int k = i; k < i + frame; ++k) e += samples[k] * samples[k];
            if (e < bestEnergy) {
                bestEnergy = e;
                best = i + frame / 2;
            }
        }
        return best;
    }

    private void recognize(int index) {
        busy = true;
        final int g = generation;
        final long nominalStart = index * CHUNK_MS, nominalEnd = nominalStart + CHUNK_MS;
        final Long knownStart = cuts.get(index), knownEnd = cuts.get(index + 1);
        new Thread(() -> {
            float[] samples = null;
            final long[] offset = {nominalStart};
            final long from = Math.max(0, nominalStart - CUT_SEARCH_MS - OVERLAP_MS), to = nominalEnd + CUT_SEARCH_MS + OVERLAP_MS;
            try {
                samples = decode(file, from, to, offset);
            } catch (Throwable e) {
                Log.e(TAG, "captions: can't hear the video", e);
            }
            // the chunk: from its cut to the next one's, each where it's quietest near the nominal time (the same for
            // the chunks on both sides of it, whichever is made first)
            long start = nominalStart, end = nominalEnd, audioEnd = Long.MAX_VALUE, sliceStart = nominalStart;
            float[] slice = null;
            if (samples != null) {
                final long decodedFrom = offset[0], decodedTo = decodedFrom + samples.length / 16;
                if (decodedTo < to - 1000) audioEnd = decodedTo; // the file ended
                start = index == 0 ? decodedFrom : knownStart != null ? knownStart
                    : decodedFrom + quietest(samples, (int) (nominalStart - CUT_SEARCH_MS - decodedFrom) * 16, (int) (nominalStart + CUT_SEARCH_MS - decodedFrom) * 16) / 16;
                end = audioEnd <= nominalEnd + CUT_SEARCH_MS ? audioEnd : knownEnd != null ? knownEnd
                    : decodedFrom + quietest(samples, (int) (nominalEnd - CUT_SEARCH_MS - decodedFrom) * 16, (int) (nominalEnd + CUT_SEARCH_MS - decodedFrom) * 16) / 16;
                start = Math.max(decodedFrom, Math.min(decodedTo, start));
                end = Math.max(start, Math.min(decodedTo, end));
                // what is recognized: the chunk and the overlap on both sides of it
                final int a = (int) Math.max(0, Math.min(samples.length, (start - OVERLAP_MS - decodedFrom) * 16)), b = (int) Math.max(a, Math.min(samples.length, (end + OVERLAP_MS - decodedFrom) * 16));
                sliceStart = decodedFrom + a / 16;
                if (end - start >= 100) slice = Arrays.copyOfRange(samples, a, b);
            }
            final float[] pcm = slice;
            final long chunkStart = start, chunkEnd = end, pcmStart = sliceStart, finalAudioEnd = samples == null ? from : audioEnd;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || g != generation) return;
                if (finalAudioEnd != Long.MAX_VALUE) fileEnd = Math.min(fileEnd, Math.max(finalAudioEnd, 1));
                final Chunk chunk = new Chunk();
                chunks.put(index, chunk);
                if (pcm == null) { // nothing there (past the end, or no audio at all)
                    chunk.done = true;
                    busy = false;
                    if (index == 0 && fileEnd <= 1 && !anyRecognized && listener != null) {
                        started = false;
                        listener.onFailed();
                        return;
                    }
                    pump();
                    return;
                }
                cuts.put(index, chunkStart);
                if (chunkEnd < fileEnd) cuts.put(index + 1, chunkEnd);
                // the words kept: those whose middle is between the cuts (the first chunk's from the start, the last one's to the end)
                transcribe(chunk, pcm, pcmStart, index == 0 ? Long.MIN_VALUE : chunkStart, chunkEnd >= fileEnd ? Long.MAX_VALUE : chunkEnd, g);
            });
        }, "StoryCaptions").start();
    }

    /**
     * {@code pcm} (beginning at {@code offset} ms of the video) → {@code chunk}: the words whose middle is from
     * {@code keepFrom} to {@code keepTo} (ms of the video) — the rest are the overlap's, the chunks next to it have them.
     */
    private void transcribe(Chunk chunk, float[] pcm, long offset, long keepFrom, long keepTo, int g) {
        final DictationAsr.Model model = route.model;
        if (listener != null && progressListener == null && !DictationAsr.isLoaded(model) && !DictationAsr.isDownloaded(model)) {
            final long[] bytes = new long[2];
            progressListener = () -> {
                if (this.listener == null || progressListener == null) return;
                if (DictationAsr.isDownloading(model)) {
                    DictationAsr.missingProgress(bytes); // the model and what it needs beside it (the VAD)
                    this.listener.onDownload(true, bytes[0], bytes[1]);
                } else if (DictationAsr.isDownloaded(model)) {
                    stopProgress(); // loading it now: a moment
                }
            };
            DictationAsr.addListener(progressListener);
        }
        final Runnable progress = progressListener;
        cancel = DictationAsr.transcribe(pcm, route, (text, words, done) -> {
            if (destroyed || g != generation) return;
            stopProgress();
            if (text == null) { // the model couldn't be had, or the recognition failed
                cancel = null;
                busy = false;
                if (!anyRecognized) {
                    started = false;
                    if (listener != null) listener.onFailed();
                    return;
                }
                chunk.done = true;
                pump();
                return;
            }
            anyRecognized = true;
            // the words between the cuts, as a text of their own, their times the video's
            final StringBuilder kept = new StringBuilder();
            final int[] keptWords = new int[words == null ? 0 : words.length];
            int n = 0, previous = -1;
            for (int i = 0; words != null && i + 3 < words.length; i += 4) {
                final long middle = offset + (words[i + 2] + words[i + 3]) / 2;
                if (middle < keepFrom || middle >= keepTo || words[i] < 0 || words[i + 1] > text.length() || words[i] >= words[i + 1]) continue;
                if (kept.length() > 0) {
                    // what was between it and the word before it (a space, or nothing: a Khmer syllable), if that was kept too
                    kept.append(previous == i - 4 && words[i - 3] <= words[i] ? text.substring(words[i - 3], words[i]) : " ");
                }
                keptWords[n++] = kept.length();
                kept.append(text, words[i], words[i + 1]);
                keptWords[n++] = kept.length();
                keptWords[n++] = (int) (offset + words[i + 2]);
                keptWords[n++] = (int) (offset + words[i + 3]);
                previous = i;
            }
            chunk.text = kept.toString();
            chunk.words = Arrays.copyOf(keptWords, n);
            if (done) {
                chunk.done = true;
                cancel = null;
                busy = false;
            }
            rebuild();
            if (done) pump();
        });
        if (progress != null && progress == progressListener) progress.run(); // the download has begun: its size
    }

    /** All the chunks' words, in the video's order, as one text → the segments. */
    private void rebuild() {
        final StringBuilder text = new StringBuilder();
        int count = 0;
        for (Chunk c : chunks.values()) {
            if (c.words != null) count += c.words.length;
        }
        final int[] words = new int[count];
        int n = 0;
        for (Chunk c : chunks.values()) {
            if (c.text == null || c.words == null || c.words.length == 0) continue;
            if (text.length() > 0) text.append(' ');
            final int base = text.length();
            text.append(c.text);
            for (int i = 0; i + 3 < c.words.length; i += 4) {
                words[n++] = base + c.words[i];
                words[n++] = base + c.words[i + 1];
                words[n++] = c.words[i + 2];
                words[n++] = c.words[i + 3];
            }
        }
        build(segments, text.toString(), n == words.length ? words : Arrays.copyOf(words, n), 0, measurer, maxLineWidth);
        if (listener != null) listener.onSegments(segments, false);
    }

    private void stopProgress() {
        if (progressListener == null) return;
        DictationAsr.removeListener(progressListener);
        progressListener = null;
        if (listener != null) listener.onDownload(false, 0, 0);
    }

    /** Stops the recognition (the captions made so far stay, and the chunks they came from). */
    public void stop() {
        generation++;
        if (cancel != null) {
            cancel.run();
            cancel = null;
        }
        // the chunk that was being recognized: again next time
        for (java.util.Iterator<Chunk> it = chunks.values().iterator(); it.hasNext();) {
            if (!it.next().done) it.remove();
        }
        busy = false;
        started = false;
        stopProgress();
        listener = null;
    }

    public void destroy() {
        destroyed = true;
        stop();
        final java.io.Closeable[] sources;
        synchronized (activeSources) {
            sources = activeSources.toArray(new java.io.Closeable[0]);
        }
        for (java.io.Closeable source : sources) {
            try {
                source.close();
            } catch (Throwable ignore) {}
        }
    }

    // ---------------------------------------------------------------- segments

    private static boolean endsSentence(CharSequence word) {
        if (word.length() == 0) return false;
        final char c = word.charAt(word.length() - 1);
        return c == '.' || c == '!' || c == '?' || c == '…' || c == '。' || c == '！' || c == '？' || c == '۔';
    }

    /** How wide a piece of text is as the captions draw it. */
    public interface Measurer {
        float width(CharSequence text);
    }

    /** Captions are one line each: no wider than {@code maxWidth} as {@code measurer} measures them. */
    public void setLine(Measurer measurer, float maxWidth) {
        this.measurer = measurer;
        this.maxLineWidth = maxWidth;
    }

    private static boolean endsClause(CharSequence word) {
        if (word.length() == 0) return false;
        final char c = word.charAt(word.length() - 1);
        return c == ',' || c == ';' || c == ':' || c == '—' || c == '–' || c == '،' || c == '、' || c == '，';
    }

    /**
     * {@code text} and its word timings (4 ints a word: char start, char end, start ms, end ms) → {@code out}, one line
     * each (see {@link #setLine}; without a measurer: {@link #MAX_SEGMENT_CHARS} characters):
     * <br>1. the words are cut into phrases at pauses and sentence ends;
     * <br>2. a phrase of a word or two joins the phrase next to it when together they fit a line (never across a pause);
     * <br>3. a phrase too long for a line is cut into as few lines as it takes, of about the same width, rather after a
     * comma or a short pause, and never leaving a word alone when it can be helped;
     * <br>4. a one-word line left ("Okay.") joins the line before or after it when it fits there.
     * <br>Segments already in {@code out} are kept (by their start), so a segment being shown or edited stays the same
     * object; an edited one keeps its text. The timings count from {@code offset} (ms of the video).
     */
    static void build(ArrayList<Segment> out, String text, int[] words, long offset, Measurer measurer, float maxWidth) {
        final ArrayList<Segment> old = new ArrayList<>(out);
        out.clear();
        if (text == null || words == null) return;
        final int n = words.length / 4;
        if (n == 0) return;
        final float max = measurer != null && maxWidth > 0 ? maxWidth : MAX_SEGMENT_CHARS;
        // prefix[i]: the width of the words before word i with what's between them, sep[i]: what's before word i
        final float[] prefix = new float[n + 1], sep = new float[n];
        for (int i = 0; i < n; ++i) {
            final int cs = words[i * 4], ce = words[i * 4 + 1];
            if (i > 0) {
                final int pe = words[i * 4 - 3];
                sep[i] = pe >= cs ? 0 : measurer != null ? measurer.width(text.subSequence(pe, cs)) : cs - pe;
            }
            prefix[i + 1] = prefix[i] + sep[i] + (measurer != null ? measurer.width(text.subSequence(cs, ce)) : ce - cs);
        }

        // 1. phrases
        final ArrayList<int[]> phrases = new ArrayList<>();
        for (int i = 0, from = 0; i < n; ++i) {
            if (i == n - 1 || gap(words, i) > MAX_WORD_GAP_MS || endsSentence(text.subSequence(words[i * 4], words[i * 4 + 1]))) {
                phrases.add(new int[] {from, i});
                from = i + 1;
            }
        }
        // 2. no word or two alone
        for (int k = 0; k < phrases.size(); ++k) {
            final int[] p = phrases.get(k);
            if (p[1] - p[0] > 1) continue;
            final int[] prev = k > 0 ? phrases.get(k - 1) : null, next = k + 1 < phrases.size() ? phrases.get(k + 1) : null;
            final boolean toPrev = prev != null && gap(words, prev[1]) <= MAX_WORD_GAP_MS && width(prefix, sep, prev[0], p[1]) <= max;
            final boolean toNext = next != null && gap(words, p[1]) <= MAX_WORD_GAP_MS && width(prefix, sep, p[0], next[1]) <= max;
            if (toPrev && (!toNext || gap(words, prev[1]) <= gap(words, p[1]))) {
                prev[1] = p[1];
                phrases.remove(k);
                k = Math.max(-1, k - 2); // the phrase it joined, again
            } else if (toNext) {
                next[0] = p[0];
                phrases.remove(k);
                k = Math.max(-1, k - 1);
            }
        }
        // 3. lines
        final ArrayList<int[]> lines = new ArrayList<>();
        for (int[] p : phrases) {
            if (p[0] == p[1] || width(prefix, sep, p[0], p[1]) <= max) {
                lines.add(p);
            } else {
                split(lines, text, words, prefix, sep, p[0], p[1], max);
            }
        }
        // 4. a word still alone ("Okay.") goes on the line before or after it when it fits there
        for (int k = 0; k < lines.size(); ++k) {
            final int[] l = lines.get(k);
            if (l[0] != l[1]) continue;
            final int[] prev = k > 0 ? lines.get(k - 1) : null, next = k + 1 < lines.size() ? lines.get(k + 1) : null;
            final boolean toPrev = prev != null && gap(words, prev[1]) <= MAX_WORD_GAP_MS && width(prefix, sep, prev[0], l[1]) <= max;
            final boolean toNext = next != null && gap(words, l[1]) <= MAX_WORD_GAP_MS && width(prefix, sep, l[0], next[1]) <= max;
            if (toPrev && (!toNext || gap(words, prev[1]) <= gap(words, l[1]))) {
                prev[1] = l[1];
                lines.remove(k--);
            } else if (toNext) {
                next[0] = l[0];
                lines.remove(k--);
            }
        }

        for (int[] line : lines) {
            final int first = line[0], last = line[1];
            final long start = offset + words[first * 4 + 2];
            Segment s = null;
            for (int k = 0; k < old.size(); ++k) {
                if (old.get(k).start == start) {
                    s = old.get(k);
                    break;
                }
            }
            if (s == null) {
                s = new Segment();
                s.start = start;
            }
            s.end = offset + words[last * 4 + 3] + SEGMENT_TAIL_MS;
            if (!s.edited) {
                final String t = text.substring(words[first * 4], words[last * 4 + 1]);
                if (s.text == null || !t.contentEquals(s.text)) s.text = t;
                final int[] w = new int[(last - first + 1) * 4];
                for (int k = first; k <= last; ++k) {
                    w[(k - first) * 4] = words[k * 4] - words[first * 4];
                    w[(k - first) * 4 + 1] = words[k * 4 + 1] - words[first * 4];
                    w[(k - first) * 4 + 2] = (int) (offset + words[k * 4 + 2]);
                    w[(k - first) * 4 + 3] = (int) (offset + words[k * 4 + 3]);
                }
                s.words = w;
            }
            out.add(s);
        }
        for (int k = 0; k + 1 < out.size(); ++k) { // one at a time: never into the next one
            out.get(k).end = Math.max(out.get(k).start, Math.min(out.get(k).end, out.get(k + 1).start));
        }
    }

    /** The pause after word {@code i}, ms. */
    private static long gap(int[] words, int i) {
        return words[(i + 1) * 4 + 2] - words[i * 4 + 3];
    }

    /** The width of words {@code from}..{@code to} on one line. */
    private static float width(float[] prefix, float[] sep, int from, int to) {
        return prefix[to + 1] - prefix[from] - sep[from];
    }

    /**
     * Words {@code from}..{@code to} (too wide for a line) → the fewest lines that fit, chosen among all the ways to cut
     * them for lines of about the same width, cut rather after a comma or where the speaker paused, with no line of a
     * single word unless nothing else fits.
     */
    private static void split(ArrayList<int[]> lines, String text, int[] words, float[] prefix, float[] sep, int from, int to, float max) {
        final int m = to - from + 1;
        final float total = width(prefix, sep, from, to);
        // what cutting after word from + j - 1 is worth (negative: a good place)
        final float[] cut = new float[m + 1];
        for (int j = 1; j < m; ++j) {
            final int w = from + j - 1;
            if (endsClause(text.subSequence(words[w * 4], words[w * 4 + 1]))) cut[j] -= .3f;
            cut[j] -= .3f * Math.min(500, Math.max(0, gap(words, w))) / 500f;
        }
        for (int parts = Math.max(2, (int) Math.ceil(total / max)); parts <= m; ++parts) {
            final float target = total / parts;
            // cost[p][j]: the best way to put the first j words on p lines; back[p][j]: where its last line begins
            final float[][] cost = new float[parts + 1][m + 1];
            final int[][] back = new int[parts + 1][m + 1];
            for (float[] row : cost) Arrays.fill(row, Float.MAX_VALUE);
            cost[0][0] = 0;
            for (int p = 1; p <= parts; ++p) {
                for (int j = p; j <= m - (parts - p); ++j) {
                    for (int i = p - 1; i < j; ++i) { // the line: words i..j-1
                        if (cost[p - 1][i] == Float.MAX_VALUE) continue;
                        final float w = width(prefix, sep, from + i, from + j - 1);
                        if (w > max && j - i > 1) continue;
                        final float d = (w - target) / max;
                        float c = cost[p - 1][i] + d * d + cut[j];
                        if (j - i == 1 && m > parts) c += 1f; // a word alone
                        if (c < cost[p][j]) {
                            cost[p][j] = c;
                            back[p][j] = i;
                        }
                    }
                }
            }
            if (cost[parts][m] == Float.MAX_VALUE) continue; // not in so few lines
            final int at = lines.size();
            for (int p = parts, j = m; p >= 1; --p) {
                final int i = back[p][j];
                lines.add(at, new int[] {from + i, from + j - 1});
                j = i;
            }
            return;
        }
        for (int i = from; i <= to; ++i) lines.add(new int[] {i, i});
    }

    /**
     * The words of an edited caption: {@code text}'s (split at spaces) with the times of the words before the edit when
     * there are as many, else spread evenly over the caption's time.
     */
    public static int[] retime(CharSequence text, Segment segment) {
        final ArrayList<Integer> ranges = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= text.length(); ++i) {
            final boolean space = i == text.length() || Character.isWhitespace(text.charAt(i));
            if (!space && start < 0) {
                start = i;
            } else if (space && start >= 0) {
                ranges.add(start);
                ranges.add(i);
                start = -1;
            }
        }
        final int n = ranges.size() / 2;
        final int[] old = segment.words;
        final boolean same = old != null && old.length == n * 4;
        final long from = old != null && old.length >= 4 ? old[2] : segment.start;
        final long to = Math.max(from, old != null && old.length >= 4 ? old[old.length - 1] : segment.end);
        final int[] words = new int[n * 4];
        for (int i = 0; i < n; ++i) {
            words[i * 4] = ranges.get(i * 2);
            words[i * 4 + 1] = ranges.get(i * 2 + 1);
            words[i * 4 + 2] = same ? old[i * 4 + 2] : (int) (from + (to - from) * i / n);
            words[i * 4 + 3] = same ? old[i * 4 + 3] : (int) (from + (to - from) * (i + 1) / n);
        }
        return words;
    }

    // ---------------------------------------------------------------- audio

    /**
     * On a background thread: {@code file}'s first audio track from {@code startMs} to {@code endMs} (at most
     * {@link #MAX_DURATION_MS} of it) as 16 kHz mono samples, {@code offset[0]}: where they begin (ms); null: no audio.
     */
    private float[] decode(Source file, long startMs, long endMs, long[] offset) throws Exception {
        return decode(file, startMs, endMs, offset, this);
    }

    /**
     * A video's audio (a round video message, say) → 16 kHz mono floats, the first {@link #MAX_DURATION_MS} of it; null
     * when it has no audio. On a background thread.
     */
    public static float[] decodeAudio(File file) throws Exception {
        return decode(fromFile(file), 0, 0, new long[1], null);
    }

    /** {@code owner}: its sources are closed when it's destroyed (a read waiting for a download ends then). */
    private static float[] decode(Source file, long startMs, long endMs, long[] offset, StoryCaptions owner) throws Exception {
        final long startUs = Math.max(0, startMs) * 1000;
        final long endUs = (endMs <= startMs ? startMs + MAX_DURATION_MS : Math.min(endMs, startMs + MAX_DURATION_MS)) * 1000;
        final MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        java.io.Closeable source = null;
        try {
            source = file.open(extractor);
            if (owner != null && source != null) {
                owner.activeSources.add(source);
                if (owner.destroyed) source.close();
            }
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                final MediaFormat f = extractor.getTrackFormat(i);
                final String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    extractor.selectTrack(i);
                    format = f;
                    break;
                }
            }
            if (format == null) return null;
            if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            int rate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            float[] out = new float[16000 * 30];
            int count = 0;
            long firstUs = -1;
            double pos = 0; // in the current buffer's frames
            boolean inputDone = false, outputDone = false;
            while (!outputDone) {
                if (!inputDone) {
                    final int in = codec.dequeueInputBuffer(5000);
                    if (in >= 0) {
                        final int size = extractor.readSampleData(codec.getInputBuffer(in), 0);
                        if (size < 0 || extractor.getSampleTime() > endUs) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                final int index = codec.dequeueOutputBuffer(info, 5000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    final MediaFormat f = codec.getOutputFormat(); // what is really decoded (HE-AAC doubles the rate)
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else if (index >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                    if (info.size > 0 && info.presentationTimeUs + 100_000 >= startUs) {
                        if (firstUs < 0) {
                            firstUs = info.presentationTimeUs; // the captions' times count from here
                            offset[0] = firstUs / 1000;
                        }
                        final ByteBuffer buffer = codec.getOutputBuffer(index);
                        buffer.position(info.offset);
                        buffer.limit(info.offset + info.size);
                        final ShortBuffer samples = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        final int frames = samples.remaining() / Math.max(1, channels);
                        final double step = rate / 16000.0;
                        final int needed = count + (int) (frames / step) + 2;
                        if (needed > (MAX_DURATION_MS + 5000) * 16) outputDone = true;
                        if (out.length < needed) out = Arrays.copyOf(out, Math.max(needed, out.length * 2));
                        while (pos < frames) {
                            // a box filter over what one output sample covers: no aliasing
                            final int i0 = (int) pos, i1 = Math.max(i0 + 1, Math.min(frames, (int) (pos + step)));
                            int sum = 0;
                            for (int i = i0; i < i1; i++) {
                                for (int c = 0; c < channels; c++) sum += samples.get(i * channels + c);
                            }
                            out[count++] = sum / (float) ((i1 - i0) * channels) / 32768f;
                            pos += step;
                        }
                        pos -= frames;
                    }
                    codec.releaseOutputBuffer(index, false);
                }
            }
            return count == 0 ? null : Arrays.copyOf(out, count);
        } finally {
            try {
                if (codec != null) {
                    codec.stop();
                    codec.release();
                }
            } catch (Throwable ignore) {}
            extractor.release();
            if (source != null) {
                if (owner != null) owner.activeSources.remove(source);
                try {
                    source.close();
                } catch (Throwable ignore) {}
            }
        }
    }
}
