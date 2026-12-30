package org.telegram.ui.Stories.recorder;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Dictation.DictationAsr;
import org.telegram.ui.Dictation.DictationLid;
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

    private static final long MAX_DURATION_MS = 10 * 60 * 1000L; // of one decode
    private static final long RANGE_SLACK_MS = 500;
    // the language is heard in the beginning only (fast: the button shows a second after the editor opens); with no
    // speech there, in a longer beginning
    private static final long[] DETECT_MS = {30_000, 90_000};
    // With no speech there either (an hour's video may open with minutes of music or titles), Silero VAD looks for it
    // further on: PROBE_MS of the audio every PROBE_STEP_MS (every PROBE_STEP_FAR_MS past PROBE_NEAR_MS), and the
    // language is heard in the chunk of the first probe with PROBE_SPEECH_MS of speech in it — a few probes a minute,
    // not the whole video. A streamed video is looked through only STREAM_SEARCH_MS on: each probe downloads its part.
    private static final long PROBE_MS = 3_000, PROBE_SPEECH_MS = 1_000;
    private static final long PROBE_STEP_MS = 15_000, PROBE_STEP_FAR_MS = 45_000, PROBE_NEAR_MS = 5 * 60_000;
    private static final long STREAM_SEARCH_MS = 5 * 60_000;
    // tinylid unsure of the language (a few seconds of speech, singing): heard again further on, up to MAX_UNSURE more
    // times, until it's sure; then its first guess (not remembered with the video: heard again next time)
    private static final int MAX_UNSURE = 3;
    // The speech is recognized a chunk at a time, the chunk the video is at first (then the ones after it, then the
    // rest): the captions of what is being watched come in a couple of seconds, however long the video, and follow a
    // seek. Chunks are cut where it's quietest near every CHUNK_MS (at a pause, if there's one), and each is recognized
    // with OVERLAP_MS of the audio beyond its cuts: a word at a cut is heard whole by both chunks, and kept by the one
    // its middle is in — never recognized from half of it.
    private static final long CHUNK_MS = 30_000, CUT_SEARCH_MS = 2_000, OVERLAP_MS = 1_500;
    private static final int MAX_SEGMENT_CHARS = 36;
    private static final long MAX_WORD_GAP_MS = 700;
    private static final long SEGMENT_TAIL_MS = 300;
    private static final long MAX_JOINED_MS = 7000; // phrases sharing a caption (see setLines): shown at most so long

    /** Where the video's audio is read from. */
    public interface Source {
        /** What tells this video from another (for what was heard of it before). */
        String key();
        /** Gives {@code extractor} the video; returns what to close when it's done with (or null). */
        java.io.Closeable open(MediaExtractor extractor) throws java.io.IOException;
        /** Read as it downloads: a part read is a part downloaded. */
        default boolean streamed() {
            return false;
        }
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

            @Override
            public boolean streamed() {
                return true;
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

    /**
     * A player's chunk of captions as it's kept between openings of its video (see {@link #setStore}): made once, shown
     * again with nothing decoded or recognized.
     */
    public static final class Kept {
        public int chunk;
        public String route; // what it was recognized with (see keptRoute): another language's or model's isn't shown
        public long from = -1, to = -1; // its cuts (ms of the video): the chunks next to it are cut there too; −1: none
        public long audioEnd = -1; // where the audio ends, if it was found out; −1: not known
        public String text;
        public int[] words; // as Chunk's
    }

    /** Where a player's captions are kept (see {@link #setStore}). Main thread. */
    public interface Store {
        /** {@code done} (main thread): every chunk kept of the video (of any route). */
        void load(org.telegram.messenger.Utilities.Callback<ArrayList<Kept>> done);
        void save(Kept chunk);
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
    private DictationAsr.Context context;

    /** Context biasing text (chat title, description/bio, video caption) passed to tinyasr. */
    public void setContext(DictationAsr.Context context) {
        this.context = context;
    }
    private int generation;
    private boolean destroyed;

    // A player (see the player's constructor): what is heard is where the video is. Its language is heard in the chunk
    // the video is at (then the next ones, if there's no speech there), and that audio is recognized next, not decoded
    // again; a chunk the video has left (a seek) is dropped, not finished first.
    private final boolean player;
    private Heard onHeard;
    // audio decoded and not recognized yet (the chunk the language was heard in): chunk → its audio
    private final java.util.HashMap<Integer, Decoded> decoded = new java.util.HashMap<>();
    // the chunk being decoded or recognized (a player: dropped when the video leaves it), −1: none
    private int job = -1;
    private boolean jobDetects;
    private java.util.concurrent.atomic.AtomicBoolean jobAbort; // the decode going on: set, it stops
    private final java.util.concurrent.atomic.AtomicBoolean searchAbort = new java.util.concurrent.atomic.AtomicBoolean(); // findSpeech's decodes
    // the captions kept of the video (see setStore): nothing is recognized until they're read, then they're its chunks
    private Store store;
    private ArrayList<Kept> kept;
    private boolean keptRead = true;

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
    private int lines = 1;
    private Runnable cancel;
    private Runnable progressListener;

    /**
     * Starts hearing the language of {@code file} from {@code startMs} to {@code endMs} (the part that is kept);
     * {@code onAvailable} (main thread) once captions can be made of it.
     */
    public StoryCaptions(File file, long startMs, long endMs, Runnable onAvailable) {
        this(fromFile(file), startMs, endMs, onAvailable);
    }

    /** What was heard in a player's video (see {@link #StoryCaptions(Source, Position, String, Heard, Runnable)}). */
    public interface Heard {
        /** {@code heard}: the languages ("ru,uk"), or "-" and the language no model has ("-fr"); kept with the video. */
        void onHeard(String heard);
    }

    /**
     * A player's video, where it is ({@code position}): its language is heard there, unless it was before ({@code heard}:
     * what {@code onHeard} said of it then); {@code onAvailable} (main thread) once captions can be made of it.
     */
    public StoryCaptions(Source file, Position position, String heard, Heard onHeard, Runnable onAvailable) {
        this.file = file;
        this.onAvailable = onAvailable;
        this.onHeard = onHeard;
        this.position = position;
        this.player = true;
        this.lookahead = 1;
        this.key = file.key() + "|0";
        if (heard != null) {
            final boolean[] known = new boolean[1];
            final DictationAsr.Route r = DictationAsr.routeHeard(heard, known);
            if (known[0]) {
                FileLog.d("Dictation: captions: heard before, " + heard + " → " + (r != null ? r : "no model"));
                if (r != null) available(r);
                return;
            }
        }
        if (key.equals(cacheKey)) {
            available(cacheRoute);
            return;
        }
        detect(chunkOf(position.get()), 0);
    }

    /** What was heard in videos is forgotten ("Delete all local transcriptions"): each is heard again. */
    public static void forgetHeard() {
        cacheKey = null;
        cacheRoute = null;
    }

    /**
     * A player, right after the constructor: its captions are kept in {@code store} a chunk at a time, as they're made,
     * and those kept before are its captions now (no chunk of them is decoded or recognized again).
     */
    public void setStore(Store store) {
        this.store = store;
        keptRead = false;
        final long t0 = android.os.SystemClock.elapsedRealtime();
        store.load(list -> {
            if (destroyed || this.store != store) return;
            FileLog.d("Dictation: captions: " + list.size() + " chunks kept, read in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
            kept = list;
            keptRead = true;
            applyKept();
            pump();
        });
    }

    /** What chunks are kept with: their captions are of this route (its languages' variants too), and these chunks
     *  (another one's, or another variant's, are made again). */
    private String keptRoute() {
        return "1/" + CHUNK_MS + "/" + OVERLAP_MS + "/" + route.recognized();
    }

    /** The chunks kept of the video, once it's read and the route is known: its chunks (those not made since). */
    private void applyKept() {
        if (kept == null || route == null) return;
        final String r = keptRoute();
        int n = 0;
        for (Kept k : kept) {
            if (!r.equals(k.route) || chunks.containsKey(k.chunk)) continue; // (nothing is recognized before this)
            decoded.remove(k.chunk); // the language's audio: not needed
            final Chunk c = new Chunk();
            c.text = k.text;
            c.words = k.words;
            c.done = true;
            chunks.put(k.chunk, c);
            if (k.from >= 0) cuts.put(k.chunk, k.from);
            if (k.to >= 0) cuts.put(k.chunk + 1, k.to);
            if (k.audioEnd >= 0) fileEnd = Math.min(fileEnd, Math.max(k.audioEnd, 1));
            if (k.text != null) anyRecognized = true;
            n++;
        }
        kept = null;
        if (n > 0) rebuild();
    }

    /** On the main thread, after the constructor: captions can be made with {@code r}. */
    private void available(DictationAsr.Route r) {
        AndroidUtilities.runOnUIThread(() -> {
            if (destroyed) return;
            route = r;
            applyKept();
            if (onAvailable != null) onAvailable.run();
        });
    }

    /**
     * A player's video: its language, heard in chunk {@code index} (where the video is), whose audio is then kept for
     * its captions; with no speech there, in the next one (twice at most), as in the beginning of an editor's video.
     */
    private void detect(int index, int attempt) {
        job = index;
        jobDetects = true;
        final long t0 = android.os.SystemClock.elapsedRealtime();
        decodeChunk(index, (d, aborted) -> {
            final String[] heard = new String[1];
            final boolean[] sure = new boolean[1];
            DictationAsr.Route r = null;
            if (!aborted && d != null && d.samples != null) {
                final long t1 = android.os.SystemClock.elapsedRealtime();
                try {
                    r = DictationAsr.detectRoute(d.samples, heard, sure);
                } catch (Throwable e) {
                    FileLog.e("Dictation: captions: can't hear the video", e);
                }
                FileLog.d("Dictation: captions: chunk " + index + " heard in " + (android.os.SystemClock.elapsedRealtime() - t1) + " ms (decoded in " + (t1 - t0) + " ms): " + (r != null ? r + (sure[0] ? "" : ", unsure") : heard[0] != null ? heard[0] : "no verdict"));
            }
            final DictationAsr.Route route = r;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) return;
                if (job == index && jobDetects) job = -1;
                if (aborted) { // the video moved on before it was heard: where it is now
                    detect(chunkOf(position.get()), attempt);
                    return;
                }
                if (route != null && !sure[0] && attempt == 0) {
                    // a guess: more of the speech, further on, may be sure of it (else the guess it is)
                    final Guess guess = new Guess(index, d, route);
                    searchSpeech(d.to, guess, () -> heard(index, d, route, null));
                } else if (route != null || heard[0] != null) {
                    heard(index, d, route, heard[0]);
                } else if (attempt < DETECT_MS.length && d != null && d.samples != null && d.samples.length / 16 >= d.to - d.from - 2000) {
                    // no speech here (an intro): further on, where Silero VAD hears it (else the next chunk)
                    if (attempt == 0) searchSpeech(d.to, null, () -> detect(index + 1, attempt + 1));
                    else detect(index + 1, attempt + 1);
                }
            });
        });
    }

    /** A language tinylid wasn't sure of, and where: what captions are made in if it's never sure. */
    private static final class Guess {
        final int index;
        final Decoded d;
        final DictationAsr.Route route;

        Guess(int index, Decoded d, DictationAsr.Route route) {
            this.index = index;
            this.d = d;
            this.route = route;
        }
    }

    /** On the main thread: a player's video heard in chunk {@code index} ({@code d}: its audio) — {@code route}, or (null)
     *  {@code heard}, a language no model has: not heard again; {@code heard} null with a route: a guess, not
     *  remembered (heard again next time). */
    private void heard(int index, Decoded d, DictationAsr.Route route, String heard) {
        if (destroyed || this.route != null) return;
        if (route != null) {
            if (heard != null) {
                cacheKey = key;
                cacheRoute = route;
            }
            this.route = route;
            applyKept();
            if (d != null && d.samples != null && !isDone(index)) decoded.put(index, d);
            if (heard != null && onHeard != null) onHeard.onHeard(heard);
            if (onAvailable != null) onAvailable.run();
        } else if (heard != null && onHeard != null) {
            onHeard.onHeard(heard);
        }
    }

    /**
     * A player's video with no speech where it was heard, or with a language tinylid wasn't sure of ({@code guess}): from
     * {@code fromMs} on, heard in the chunk Silero VAD first hears speech in, and on past it while tinylid gives no
     * verdict there or isn't sure ({@link #MAX_UNSURE}); with none, the guess. {@code noVad}: without Silero VAD (no
     * speech model downloaded yet), on the main thread.
     */
    private void searchSpeech(long fromMs, Guess first, Runnable noVad) {
        new Thread(() -> {
            long from = fromMs;
            Guess guess = first;
            int unsure = 0;
            try {
                while (!destroyed) {
                    final long at = findSpeech(from, 0);
                    if (at < 0) {
                        final Guess g = guess;
                        if (g != null) AndroidUtilities.runOnUIThread(() -> heard(g.index, g.d, g.route, null));
                        else if (at == -2) AndroidUtilities.runOnUIThread(() -> {
                            if (!destroyed) noVad.run();
                        });
                        return;
                    }
                    final int index = chunkOf(at);
                    final Decoded d = new Decoded();
                    d.from = Math.max(0, index * CHUNK_MS - CUT_SEARCH_MS - OVERLAP_MS);
                    d.to = (index + 1) * CHUNK_MS + CUT_SEARCH_MS + OVERLAP_MS;
                    final long[] offset = {index * CHUNK_MS};
                    final long t0 = android.os.SystemClock.elapsedRealtime();
                    d.samples = decodeHalves(file, d.from, d.to, offset, searchAbort);
                    d.offset = offset[0];
                    if (d.samples == null || destroyed) return;
                    final long t1 = android.os.SystemClock.elapsedRealtime();
                    final String[] heard = new String[1];
                    final boolean[] sure = new boolean[1];
                    final DictationAsr.Route r = DictationAsr.detectRoute(d.samples, heard, sure);
                    FileLog.d("Dictation: captions: chunk " + index + " heard in " + (android.os.SystemClock.elapsedRealtime() - t1) + " ms (decoded in " + (t1 - t0) + " ms): " + (r != null ? r + (sure[0] ? "" : ", unsure") : heard[0] != null ? heard[0] : "no verdict"));
                    if (r != null && !sure[0]) {
                        if (guess == null) guess = new Guess(index, d, r);
                        if (++unsure >= MAX_UNSURE) {
                            final Guess g = guess;
                            AndroidUtilities.runOnUIThread(() -> heard(g.index, g.d, g.route, null));
                            return;
                        }
                    } else if (r != null || heard[0] != null) {
                        AndroidUtilities.runOnUIThread(() -> heard(index, d, r, heard[0]));
                        return;
                    }
                    from = d.to; // speech, but too little or unsure: further on
                }
            } catch (Throwable e) {
                FileLog.e("Dictation: captions: can't look for speech", e);
            }
        }, "StoryCaptions").start();
    }

    /**
     * On a background thread: where Silero VAD first hears speech in the video from {@code fromMs} on (to {@code toMs},
     * 0: the end), probing as {@link #PROBE_MS} says — where that probe begins, ms of the video; −1: none (to the end,
     * or as far as a streamed video is looked through), −2: no Silero VAD here (no speech model downloaded yet).
     */
    private long findSpeech(long fromMs, long toMs) throws Exception {
        final long end = Math.min(toMs > fromMs ? toMs : Long.MAX_VALUE, file.streamed() ? fromMs + STREAM_SEARCH_MS : Long.MAX_VALUE);
        final long t0 = android.os.SystemClock.elapsedRealtime();
        int probes = 0;
        for (long t = fromMs; t < end && !destroyed; t += t - fromMs < PROBE_NEAR_MS ? PROBE_STEP_MS : PROBE_STEP_FAR_MS) {
            final long[] offset = {t};
            final float[] samples = decode(file, t, Math.min(t + PROBE_MS, end), offset, this, searchAbort);
            probes++;
            if (samples == null) break; // the audio ended
            final int ms = DictationLid.speechMs(samples, 0, samples.length);
            if (ms < 0) {
                FileLog.d("Dictation: captions: no Silero VAD to look for speech with");
                return -2;
            }
            if (ms >= PROBE_SPEECH_MS) {
                FileLog.d("Dictation: captions: speech at " + offset[0] + " ms (" + ms + " ms of it), found by " + probes + " probes from " + fromMs + " ms in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
                return offset[0];
            }
        }
        FileLog.d("Dictation: captions: no speech from " + fromMs + " ms, " + probes + " probes in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
        return -1;
    }

    public StoryCaptions(Source file, long startMs, long endMs, Runnable onAvailable) {
        this.player = false;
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
                boolean further = false; // no speech in the beginning, and there's more of the video
                final boolean[] sure = new boolean[1];
                DictationAsr.Route guess = null; // a language tinylid wasn't sure of: if it's never sure
                int unsure = 0;
                for (long window : DETECT_MS) {
                    final boolean whole = endMs > startMs && endMs <= startMs + window + RANGE_SLACK_MS;
                    final long t0 = android.os.SystemClock.elapsedRealtime();
                    final float[] samples = decode(file, startMs, whole ? endMs : startMs + window, offset);
                    float peak = 0;
                    for (int i = 0; samples != null && i < samples.length; i += 7) peak = Math.max(peak, Math.abs(samples[i]));
                    FileLog.d("Dictation: captions: " + (samples == null ? "no audio" : samples.length / 16 + " ms of audio (peak " + Math.round(peak * 100) + "%)") + " from " + startMs + " ms, decoded in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
                    if (samples == null || destroyed) break;
                    r = DictationAsr.detectRoute(samples, null, sure);
                    if (r != null && !sure[0]) { // a guess: more of the speech may be sure of it
                        if (guess == null) guess = r;
                        r = null;
                        unsure++;
                    }
                    // nothing more to hear: that was all of it, or the file ended before the window did
                    if (r != null || whole || samples.length / 16 < window - 2000) break;
                    further = window == DETECT_MS[DETECT_MS.length - 1];
                }
                // further on, where Silero VAD hears speech (in the part kept), while what's heard there gives no verdict
                long from = startMs + DETECT_MS[DETECT_MS.length - 1];
                while (further && r == null && unsure < MAX_UNSURE && !destroyed) {
                    final long at = findSpeech(from, endMs);
                    if (at < 0) break;
                    final long to = endMs > startMs ? Math.min(endMs, at + CHUNK_MS) : at + CHUNK_MS;
                    final float[] samples = decode(file, at, to, new long[] {at}, this, searchAbort);
                    if (samples == null || destroyed) break;
                    r = DictationAsr.detectRoute(samples, null, sure);
                    if (r != null && !sure[0]) {
                        if (guess == null) guess = r;
                        r = null;
                        unsure++;
                    }
                    from = to;
                }
                if (r == null) r = guess;
                FileLog.d("Dictation: captions: " + (r != null ? "can be made, " + r : "can't be made (no speech in a language with a model)"));
            } catch (Throwable e) {
                FileLog.e("Dictation: captions: can't hear the video", e);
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
        if (!started || busy || destroyed || route == null || !keptRead) return;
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

    /** The audio of chunk {@code index}: from {@link #CUT_SEARCH_MS} + {@link #OVERLAP_MS} before it to as much after it. */
    private static final class Decoded {
        float[] samples; // 16 kHz mono; null: none (past the end, no audio)
        long from, to; // asked for, ms of the video
        long offset; // where samples begin, ms of the video
    }

    private interface DecodedCallback {
        /** On the decoding thread; {@code aborted}: the video left the chunk first (a player). */
        void run(Decoded d, boolean aborted);
    }

    /** Decodes chunk {@code index} (or takes its audio decoded before) on a thread of its own. */
    private void decodeChunk(int index, DecodedCallback done) {
        final Decoded kept = decoded.remove(index);
        final java.util.concurrent.atomic.AtomicBoolean abort = new java.util.concurrent.atomic.AtomicBoolean();
        jobAbort = kept != null ? null : abort;
        if (player) {
            AndroidUtilities.cancelRunOnUIThread(watch);
            AndroidUtilities.runOnUIThread(watch, WATCH_MS);
        }
        final long nominalStart = index * CHUNK_MS, nominalEnd = nominalStart + CHUNK_MS;
        new Thread(() -> {
            if (kept != null) {
                done.run(kept, false);
                return;
            }
            final Decoded d = new Decoded();
            d.from = Math.max(0, nominalStart - CUT_SEARCH_MS - OVERLAP_MS);
            d.to = nominalEnd + CUT_SEARCH_MS + OVERLAP_MS;
            final long[] offset = {nominalStart};
            final long t0 = android.os.SystemClock.elapsedRealtime();
            try {
                d.samples = decodeHalves(file, d.from, d.to, offset, abort);
            } catch (Throwable e) {
                FileLog.e("Dictation: captions: can't hear the video", e);
            }
            d.offset = offset[0];
            FileLog.d("Dictation: captions: chunk " + index + (abort.get() ? " dropped while decoding" : ", " + (d.samples == null ? 0 : d.samples.length / 16) + " ms of audio decoded in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms"));
            done.run(d, abort.get());
        }, "StoryCaptions").start();
    }

    private static final long SPLICE_MS = 200; // a part after the first is decoded from this much before where it's joined
    private static final long MIN_PART_MS = 5_000;
    private static final int PARTS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));

    /**
     * {@link #decode} of {@code from}..{@code to} in parts at once (an extractor and a decoder each, on threads of their
     * own), joined end to end: a fraction of the time of one decode. A part after the first starts {@link #SPLICE_MS}
     * early, so what a decoder makes of the frame it starts on (no frame before it to overlap with) is not kept.
     */
    private float[] decodeHalves(Source file, long from, long to, long[] offset, java.util.concurrent.atomic.AtomicBoolean abort) throws Exception {
        final int parts = (int) Math.max(1, Math.min(PARTS, (to - from) / MIN_PART_MS));
        if (parts < 2) return decode(file, from, to, offset, this, abort);
        final long[] joins = new long[parts + 1]; // part i: joins[i]..joins[i + 1]
        for (int i = 0; i <= parts; ++i) joins[i] = from + (to - from) * i / parts;
        final float[][] out = new float[parts][];
        final long[][] offsets = new long[parts][];
        final Thread[] threads = new Thread[parts];
        for (int i = 1; i < parts; ++i) {
            final int p = i;
            offsets[p] = new long[] {joins[p]};
            threads[p] = new Thread(() -> {
                try {
                    out[p] = decode(file, joins[p] - SPLICE_MS, joins[p + 1], offsets[p], this, abort);
                } catch (Throwable e) {
                    FileLog.e("Dictation: captions: can't hear the video", e);
                }
            }, "StoryCaptions");
            threads[p].start();
        }
        offsets[0] = offset;
        try {
            out[0] = decode(file, from, joins[1], offset, this, abort);
        } finally {
            for (int i = 1; i < parts; ++i) threads[i].join();
        }
        if (out[0] == null) return null; // no audio
        // each part from its join to the next one's (the last one: all of it), where the audio has them
        int length = 0;
        final int[] a = new int[parts], b = new int[parts];
        for (int i = 0; i < parts; ++i) {
            final float[] o = out[i];
            if (o == null) break; // the audio ends before it
            a[i] = i == 0 ? 0 : (int) ((joins[i] - offsets[i][0]) * 16);
            b[i] = i == parts - 1 || out[i + 1] == null ? o.length : (int) ((joins[i + 1] - offsets[i][0]) * 16);
            if (a[i] < 0 || a[i] > o.length || b[i] < a[i] || (b[i] > o.length && i < parts - 1 && out[i + 1] != null)) {
                return decode(file, from, to, offset, this, abort); // not where they were asked for: at once, then
            }
            b[i] = Math.min(b[i], o.length);
            length += b[i] - a[i];
        }
        final float[] joined = new float[length];
        int at = 0;
        for (int i = 0; i < parts && out[i] != null; ++i) {
            System.arraycopy(out[i], a[i], joined, at, b[i] - a[i]);
            at += b[i] - a[i];
        }
        return joined;
    }

    private static final long WATCH_MS = 100;
    /** A player: while a chunk is decoded or recognized, whether the video is still where it's needed (else: dropped). */
    private final Runnable watch = new Runnable() {
        @Override
        public void run() {
            if (destroyed || position == null || job < 0) return;
            final int at = chunkOf(position.get());
            final boolean needed = jobDetects ? job == at : job >= at && job <= at + Math.max(0, lookahead);
            if (needed) {
                AndroidUtilities.runOnUIThread(this, WATCH_MS);
                return;
            }
            FileLog.d("Dictation: captions: chunk " + job + " dropped, the video is in " + at);
            if (jobAbort != null) {
                jobAbort.set(true); // the decode ends, and its callback goes on from where the video is
                jobAbort = null;
            } else if (jobDetects || cancel == null) { // between the decode and the recognition: in a moment
                AndroidUtilities.runOnUIThread(this, WATCH_MS);
            } else { // being recognized: its words so far go too
                cancel.run();
                cancel = null;
                final Chunk c = chunks.get(job);
                if (c != null && !c.done) chunks.remove(job);
                job = -1;
                busy = false;
                rebuild();
                pump();
            }
        }
    };

    private void recognize(int index) {
        busy = true;
        job = index;
        jobDetects = false;
        // the model loads while the first seconds of audio are decoded (not after it), if it's here
        if (!DictationAsr.isLoaded(route.model) && DictationAsr.isDownloaded(route.model)) DictationAsr.whenReady(route.model, ok -> {});
        final int g = generation;
        final long nominalStart = index * CHUNK_MS, nominalEnd = nominalStart + CHUNK_MS;
        final Long knownStart = cuts.get(index), knownEnd = cuts.get(index + 1);
        final Decoded kept = decoded.remove(index);
        if (kept != null) {
            final float[] samples = kept.samples;
            final long from = kept.from, to = kept.to;
            long start = nominalStart, end = nominalEnd, audioEnd = Long.MAX_VALUE, sliceStart = nominalStart;
            float[] slice = null;
            if (samples != null) {
                final long decodedFrom = kept.offset, decodedTo = decodedFrom + samples.length / 16;
                if (decodedTo < to - 1000) audioEnd = decodedTo;
                start = index == 0 ? decodedFrom : knownStart != null ? knownStart
                    : decodedFrom + quietest(samples, (int) (nominalStart - CUT_SEARCH_MS - decodedFrom) * 16, (int) (nominalStart + CUT_SEARCH_MS - decodedFrom) * 16) / 16;
                end = audioEnd <= nominalEnd + CUT_SEARCH_MS ? audioEnd : knownEnd != null ? knownEnd
                    : decodedFrom + quietest(samples, (int) (nominalEnd - CUT_SEARCH_MS - decodedFrom) * 16, (int) (nominalEnd + CUT_SEARCH_MS - decodedFrom) * 16) / 16;
                start = Math.max(decodedFrom, Math.min(decodedTo, start));
                end = Math.max(start, Math.min(decodedTo, end));
                final int a = (int) Math.max(0, Math.min(samples.length, (start - OVERLAP_MS - decodedFrom) * 16)), b = (int) Math.max(a, Math.min(samples.length, (end + OVERLAP_MS - decodedFrom) * 16));
                sliceStart = decodedFrom + a / 16;
                if (end - start >= 100) slice = Arrays.copyOfRange(samples, a, b);
            }
            finishDecodeSetup(index, slice, null, start, new long[] {end}, new long[] {samples == null ? from : audioEnd}, sliceStart, null, g);
            return;
        }
        // Stream decode: decode only the first ~5 s to locate chunkStart, then stream the rest of the 30 s window
        // directly into tinyasr_file_push while decoding so captions appear without waiting for a full-window decode.
        final java.util.concurrent.atomic.AtomicBoolean abort = new java.util.concurrent.atomic.AtomicBoolean();
        jobAbort = abort;
        if (player) {
            AndroidUtilities.cancelRunOnUIThread(watch);
            AndroidUtilities.runOnUIThread(watch, WATCH_MS);
        }
        final long from = Math.max(0, nominalStart - CUT_SEARCH_MS - OVERLAP_MS);
        final long to = nominalEnd + CUT_SEARCH_MS + OVERLAP_MS;
        new Thread(() -> {
            final long t0 = android.os.SystemClock.elapsedRealtime();
            AudioDecoder dec = null;
            try {
                dec = new AudioDecoder(file, from, to, this, abort);
                if (!dec.hasAudio()) {
                    dec.close();
                    dec = null;
                }
            } catch (Throwable e) {
                FileLog.e("Dictation: captions: can't hear the video", e);
                if (dec != null) dec.close();
                dec = null;
            }
            if (dec == null || abort.get()) {
                if (dec != null) dec.close();
                final boolean aborted = abort.get();
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || g != generation) return;
                    if (aborted) {
                        if (job == index) job = -1;
                        busy = false;
                        pump();
                        return;
                    }
                    finishDecodeSetup(index, null, null, nominalStart, new long[] {nominalEnd}, new long[] {from}, nominalStart, null, g);
                });
                return;
            }
            // Read only the initial prefix needed to establish chunkStart (5 s for chunk 0, or up to nominalStart + CUT_SEARCH_MS).
            final int initSamples = index == 0 ? 16000 * 5
                : (int) Math.max(16000 * 5, ((knownStart != null ? knownStart : nominalStart + CUT_SEARCH_MS) - from + 1000) * 16);
            float[] initBuf = new float[initSamples];
            int initLen = 0;
            boolean initEof = false;
            try {
                while (!abort.get() && initLen < initSamples) {
                    final int r = dec.read(initBuf, initLen, initSamples - initLen);
                    if (r <= 0) {
                        initEof = true;
                        break;
                    }
                    initLen += r;
                }
            } catch (Throwable e) {
                FileLog.e("Dictation: captions: initial chunk decode failed", e);
                initEof = true;
            }
            if (abort.get()) {
                dec.close();
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || g != generation) return;
                    if (job == index) job = -1;
                    busy = false;
                    pump();
                });
                return;
            }
            if (initLen == 0) {
                dec.close();
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || g != generation) return;
                    finishDecodeSetup(index, null, null, nominalStart, new long[] {nominalEnd}, new long[] {from}, nominalStart, null, g);
                });
                return;
            }
            final long decodedFrom = dec.offsetMs();
            final long initTo = decodedFrom + initLen / 16;
            long start = index == 0 ? decodedFrom : knownStart != null ? knownStart
                : decodedFrom + quietest(initBuf, (int) (nominalStart - CUT_SEARCH_MS - decodedFrom) * 16, Math.min(initLen, (int) (nominalStart + CUT_SEARCH_MS - decodedFrom) * 16)) / 16;
            start = Math.max(decodedFrom, Math.min(initTo, start));
            final int a = (int) Math.max(0, Math.min(initLen, (start - OVERLAP_MS - decodedFrom) * 16));
            final long sliceStart = decodedFrom + a / 16;
            final long[] chunkEndRef = {knownEnd != null ? knownEnd : nominalEnd + CUT_SEARCH_MS};
            final long[] audioEndRef = {Long.MAX_VALUE};
            if (initEof) {
                dec.close();
                if (initTo < to - 1000) audioEndRef[0] = initTo;
                long end = audioEndRef[0] <= nominalEnd + CUT_SEARCH_MS ? audioEndRef[0]
                    : knownEnd != null ? knownEnd
                    : decodedFrom + quietest(initBuf, (int) (nominalEnd - CUT_SEARCH_MS - decodedFrom) * 16, Math.min(initLen, (int) (nominalEnd + CUT_SEARCH_MS - decodedFrom) * 16)) / 16;
                end = Math.max(start, Math.min(initTo, end));
                chunkEndRef[0] = end;
                final int b = (int) Math.max(a, Math.min(initLen, (end + OVERLAP_MS - decodedFrom) * 16));
                final float[] slice = end - start >= 100 ? Arrays.copyOfRange(initBuf, a, b) : null;
                FileLog.d("Dictation: captions: chunk " + index + ", " + initLen / 16 + " ms decoded (short) in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms");
                final long finalStart = start;
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || g != generation) return;
                    finishDecodeSetup(index, slice, null, finalStart, chunkEndRef, audioEndRef, sliceStart, null, g);
                });
                return;
            }
            FileLog.d("Dictation: captions: chunk " + index + ", initial " + initLen / 16 + " ms ready in " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms (streaming rest)");
            final float[] initialSlice = Arrays.copyOfRange(initBuf, a, initLen);
            final long finalStart = start;
            final AudioDecoder finalDec = dec;
            final DictationAsr.AudioSource chunkStream = new ChunkAudioStream(finalDec, initialSlice, sliceStart, finalStart, nominalEnd, knownEnd, to, chunkEndRef, audioEndRef, abort);
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed || g != generation) {
                    chunkStream.close();
                    return;
                }
                finishDecodeSetup(index, null, chunkStream, finalStart, chunkEndRef, audioEndRef, sliceStart, abort, g);
            });
        }, "StoryCaptions").start();
    }

    /** Streams an already-decoded initial slice followed by incremental reads from {@link AudioDecoder},
     *  locating the quietest cut near {@code nominalEnd} as the tail decodes and stopping at {@code chunkEnd + OVERLAP_MS}. */
    private static final class ChunkAudioStream implements DictationAsr.AudioSource {
        private final AudioDecoder dec;
        private float[] initial;
        private int initPos;
        private final long sliceStart, chunkStart, nominalEnd, to;
        private final Long knownEnd;
        private final long[] chunkEndRef, audioEndRef;
        private final java.util.concurrent.atomic.AtomicBoolean abort;
        private long emittedSamples;
        private final float[] endSearch;
        private final long endSearchStartMs;
        private int endSearchFilled;
        private boolean endComputed;
        private long maxEmitSamples = Long.MAX_VALUE;

        ChunkAudioStream(AudioDecoder dec, float[] initial, long sliceStart, long chunkStart, long nominalEnd, Long knownEnd, long to,
                         long[] chunkEndRef, long[] audioEndRef, java.util.concurrent.atomic.AtomicBoolean abort) {
            this.dec = dec;
            this.initial = initial;
            this.sliceStart = sliceStart;
            this.chunkStart = chunkStart;
            this.nominalEnd = nominalEnd;
            this.knownEnd = knownEnd;
            this.to = to;
            this.chunkEndRef = chunkEndRef;
            this.audioEndRef = audioEndRef;
            this.abort = abort;
            this.endSearchStartMs = nominalEnd - CUT_SEARCH_MS;
            this.endSearch = knownEnd == null ? new float[(int) (CUT_SEARCH_MS * 2 * 16)] : null;
            if (knownEnd != null) {
                endComputed = true;
                maxEmitSamples = Math.max(0, (knownEnd + OVERLAP_MS - sliceStart) * 16);
            }
        }

        private void observe(float[] buf, int off, int len) {
            if (endSearch == null || endComputed) return;
            final long bufStartSample = emittedSamples;
            final long searchStartSample = (endSearchStartMs - sliceStart) * 16;
            final long searchEndSample = searchStartSample + endSearch.length;
            final long overlapStart = Math.max(bufStartSample, searchStartSample);
            final long overlapEnd = Math.min(bufStartSample + len, searchEndSample);
            if (overlapEnd > overlapStart) {
                final int srcOff = off + (int) (overlapStart - bufStartSample);
                final int dstOff = (int) (overlapStart - searchStartSample);
                final int n = (int) (overlapEnd - overlapStart);
                System.arraycopy(buf, srcOff, endSearch, dstOff, n);
                endSearchFilled = Math.max(endSearchFilled, dstOff + n);
            }
            if (bufStartSample + len >= searchEndSample) {
                finalizeEnd(false);
            }
        }

        private void finalizeEnd(boolean eof) {
            if (endComputed) return;
            endComputed = true;
            final long decodedTo = sliceStart + emittedSamples / 16;
            if (eof && decodedTo < to - 1000) audioEndRef[0] = decodedTo;
            long end;
            if (audioEndRef[0] <= nominalEnd + CUT_SEARCH_MS) {
                end = audioEndRef[0];
            } else if (knownEnd != null) {
                end = knownEnd;
            } else if (endSearch != null && endSearchFilled > 0) {
                end = endSearchStartMs + quietest(endSearch, 0, endSearchFilled) / 16;
            } else {
                end = nominalEnd;
            }
            end = Math.max(chunkStart, Math.min(decodedTo, end));
            chunkEndRef[0] = end;
            maxEmitSamples = Math.max(0, (end + OVERLAP_MS - sliceStart) * 16);
        }

        @Override
        public int read(float[] out, int off, int len) throws Exception {
            if (abort != null && abort.get()) return 0;
            if (emittedSamples >= maxEmitSamples) return 0;
            final int cap = (int) Math.min(len, maxEmitSamples - emittedSamples);
            if (initial != null && initPos < initial.length) {
                final int take = Math.min(cap, initial.length - initPos);
                System.arraycopy(initial, initPos, out, off, take);
                initPos += take;
                if (initPos >= initial.length) initial = null;
                observe(out, off, take);
                emittedSamples += take;
                return take;
            }
            final int r = dec.read(out, off, cap);
            if (r <= 0) {
                finalizeEnd(true);
                return 0;
            }
            observe(out, off, r);
            emittedSamples += r;
            if (emittedSamples > maxEmitSamples) {
                final int trim = (int) (emittedSamples - maxEmitSamples);
                emittedSamples = maxEmitSamples;
                return Math.max(0, r - trim);
            }
            return r;
        }

        @Override
        public void close() {
            dec.close();
        }
    }

    private void finishDecodeSetup(int index, float[] pcm, DictationAsr.AudioSource stream, long chunkStart, long[] chunkEndRef, long[] audioEndRef, long pcmStart,
                                   java.util.concurrent.atomic.AtomicBoolean abort, int g) {
        jobAbort = null;
        if (audioEndRef[0] != Long.MAX_VALUE) fileEnd = Math.min(fileEnd, Math.max(audioEndRef[0], 1));
        final Chunk chunk = new Chunk();
        chunks.put(index, chunk);
        if (pcm == null && stream == null) { // nothing there (past the end, or no audio at all)
            chunk.done = true;
            busy = false;
            if (job == index) job = -1;
            if (index == 0 && fileEnd <= 1 && !anyRecognized && listener != null) {
                started = false;
                listener.onFailed();
                return;
            }
            pump();
            return;
        }
        cuts.put(index, chunkStart);
        if (stream == null && chunkEndRef[0] < fileEnd) cuts.put(index + 1, chunkEndRef[0]);
        // the words kept: those whose middle is between the cuts (the first chunk's from the start, the last one's to the end)
        transcribe(index, chunk, pcm, stream, pcmStart, index == 0 ? Long.MIN_VALUE : chunkStart, chunkEndRef, audioEndRef, abort, g);
    }

    /**
     * {@code pcm} or {@code stream} (beginning at {@code offset} ms of the video) → {@code chunk}: the words whose
     * middle is from {@code keepFrom} to {@code chunkEndRef[0]} (ms of the video) — the rest are the overlap's, the
     * chunks next to it have them.
     */
    private void transcribe(int index, Chunk chunk, float[] pcm, DictationAsr.AudioSource stream, long offset, long keepFrom, long[] chunkEndRef, long[] audioEndRef,
                            java.util.concurrent.atomic.AtomicBoolean abort, int g) {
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
        final DictationAsr.FileListener cb = (text, words, done) -> {
            if (destroyed || g != generation) return;
            stopProgress();
            if (audioEndRef[0] != Long.MAX_VALUE) fileEnd = Math.min(fileEnd, Math.max(audioEndRef[0], 1));
            if (text == null) { // the model couldn't be had, or the recognition failed
                cancel = null;
                jobAbort = null;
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
            final long keepTo = chunkEndRef[0] >= fileEnd ? Long.MAX_VALUE : chunkEndRef[0];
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
                if (chunkEndRef[0] < fileEnd) cuts.put(index + 1, chunkEndRef[0]);
                chunk.done = true;
                cancel = null;
                jobAbort = null;
                busy = false;
                job = -1;
                keep(index, chunk);
            }
            rebuild();
            if (done) pump();
        };
        final Runnable asrCancel = stream != null ? DictationAsr.transcribe(stream, route, context, cb) : DictationAsr.transcribe(pcm, route, context, cb);
        cancel = () -> {
            if (abort != null) abort.set(true);
            asrCancel.run();
        };
        if (progress != null && progress == progressListener) progress.run(); // the download has begun: its size
    }

    /** A player: chunk {@code index}, made, kept (see {@link #setStore}). */
    private void keep(int index, Chunk chunk) {
        if (store == null) return;
        final Kept k = new Kept();
        k.chunk = index;
        k.route = keptRoute();
        final Long from = cuts.get(index), to = cuts.get(index + 1);
        k.from = from != null ? from : -1;
        k.to = to != null ? to : -1;
        k.audioEnd = fileEnd != Long.MAX_VALUE ? fileEnd : -1;
        k.text = chunk.text;
        k.words = chunk.words;
        store.save(k);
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
        // several lines: what fits in them, with room for where the lines break (a word doesn't go across)
        build(segments, text.toString(), n == words.length ? words : Arrays.copyOf(words, n), 0, measurer, lines > 1 ? maxLineWidth * lines * .9f : maxLineWidth, lines > 1);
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
        if (jobAbort != null && !jobDetects) { // a decode for the captions (not the language's)
            jobAbort.set(true);
            jobAbort = null;
        }
        if (!jobDetects) job = -1;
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
        store = null;
        if (jobAbort != null) jobAbort.set(true);
        searchAbort.set(true);
        AndroidUtilities.cancelRunOnUIThread(watch);
        decoded.clear();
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
        setLines(measurer, maxWidth, 1);
    }

    /**
     * Captions of up to {@code lines} lines (wrapped where the text view breaks them), each no wider than
     * {@code lineWidth}: more than one, and the phrases said one after another (a short sentence and the next one) share
     * a caption while they fit. A change re-cuts the captions made so far.
     */
    public void setLines(Measurer measurer, float lineWidth, int lines) {
        final boolean changed = this.measurer != null && (lineWidth != maxLineWidth || lines != this.lines);
        this.measurer = measurer;
        this.maxLineWidth = lineWidth;
        this.lines = Math.max(1, lines);
        if (changed && !chunks.isEmpty()) rebuild();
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
    static void build(ArrayList<Segment> out, String text, int[] words, long offset, Measurer measurer, float maxWidth, boolean join) {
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
        // 2b. several lines: phrases said one after another share a caption while it fits and isn't too long to read
        for (int k = 0; join && k + 1 < phrases.size(); ) {
            final int[] p = phrases.get(k), next = phrases.get(k + 1);
            if (gap(words, p[1]) <= MAX_WORD_GAP_MS && width(prefix, sep, p[0], next[1]) <= max
                && words[next[1] * 4 + 3] - words[p[0] * 4 + 2] <= MAX_JOINED_MS) {
                p[1] = next[1];
                phrases.remove(k + 1);
            } else {
                k++;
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
        return decode(file, startMs, endMs, offset, this, null);
    }

    /**
     * Opens an incremental 16 kHz mono decoder over {@code file}'s first audio track (e.g. a round video message),
     * or returns null when the file has no audio track. On a background thread.
     */
    public static DictationAsr.AudioSource openAudio(File file) throws Exception {
        final AudioDecoder dec = new AudioDecoder(fromFile(file), 0, 0, null, null);
        if (!dec.hasAudio()) {
            dec.close();
            return null;
        }
        return dec;
    }

    /**
     * Incremental {@link MediaExtractor} + {@link MediaCodec} decoder yielding 16 kHz mono floats in bounded chunks.
     * When {@code endMs <= startMs}, decodes to the end of the audio track without a duration cap.
     */
    private static final class AudioDecoder implements DictationAsr.AudioSource {
        private final MediaExtractor extractor = new MediaExtractor();
        private final MediaCodec codec;
        private final java.io.Closeable source;
        private final StoryCaptions owner;
        private final java.util.concurrent.atomic.AtomicBoolean abort;
        private final long startUs, endUs;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private int rate, channels;
        private long firstUs = -1;
        private final long startMs;
        private double pos;
        private boolean inputDone, outputDone, closed;
        private float[] pending = new float[0];
        private int pendingPos, pendingLen;

        AudioDecoder(Source file, long startMs, long endMs, StoryCaptions owner, java.util.concurrent.atomic.AtomicBoolean abort) throws Exception {
            this.owner = owner;
            this.abort = abort;
            this.startMs = Math.max(0, startMs);
            this.startUs = this.startMs * 1000L;
            this.endUs = endMs > startMs ? endMs * 1000L : Long.MAX_VALUE;
            java.io.Closeable opened = null;
            MediaCodec dec = null;
            try {
                opened = file.open(extractor);
                if (owner != null && opened != null) {
                    owner.activeSources.add(opened);
                    if (owner.destroyed) opened.close();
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
                if (format != null) {
                    if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    dec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
                    dec.configure(format, null, null, 0);
                    dec.start();
                    rate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
                    channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
                }
            } catch (Throwable e) {
                try {
                    if (dec != null) {
                        dec.stop();
                        dec.release();
                    }
                } catch (Throwable ignore) {}
                extractor.release();
                if (opened != null) {
                    if (owner != null) owner.activeSources.remove(opened);
                    try {
                        opened.close();
                    } catch (Throwable ignore) {}
                }
                throw e;
            }
            this.source = opened;
            this.codec = dec;
            if (dec == null) outputDone = true;
        }

        boolean hasAudio() {
            return codec != null;
        }

        long offsetMs() {
            return firstUs >= 0 ? firstUs / 1000L : startMs;
        }

        @Override
        public int read(float[] out, int off, int len) {
            if (closed || codec == null || len <= 0) return 0;
            int count = 0;
            if (pendingPos < pendingLen) {
                final int take = Math.min(len, pendingLen - pendingPos);
                System.arraycopy(pending, pendingPos, out, off, take);
                pendingPos += take;
                count += take;
                if (pendingPos >= pendingLen) pendingPos = pendingLen = 0;
            }
            while (count < len && !outputDone) {
                if (abort != null && abort.get()) return count;
                if (!inputDone) {
                    final int in = codec.dequeueInputBuffer(5000);
                    if (in >= 0) {
                        final int size = extractor.readSampleData(codec.getInputBuffer(in), 0);
                        if (size < 0 || (endUs != Long.MAX_VALUE && extractor.getSampleTime() > endUs)) {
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
                        if (firstUs < 0) firstUs = info.presentationTimeUs;
                        final ByteBuffer buffer = codec.getOutputBuffer(index);
                        buffer.position(info.offset);
                        buffer.limit(info.offset + info.size);
                        final ShortBuffer samples = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        final int ch = Math.max(1, channels);
                        final int frames = samples.remaining() / ch;
                        final double step = rate / 16000.0;
                        while (pos < frames) {
                            // a box filter over what one output sample covers: no aliasing
                            final int i0 = (int) pos, i1 = Math.max(i0 + 1, Math.min(frames, (int) (pos + step)));
                            int sum = 0;
                            for (int i = i0; i < i1; i++) {
                                for (int c = 0; c < ch; c++) sum += samples.get(i * ch + c);
                            }
                            final float sample = sum / (float) ((i1 - i0) * ch) / 32768f;
                            if (count < len) {
                                out[off + count++] = sample;
                            } else {
                                if (pendingLen == pending.length) {
                                    pending = Arrays.copyOf(pending, Math.max(2048, pending.length * 2));
                                }
                                pending[pendingLen++] = sample;
                            }
                            pos += step;
                        }
                        pos -= frames;
                    }
                    codec.releaseOutputBuffer(index, false);
                }
            }
            return count;
        }

        @Override
        public synchronized void close() {
            if (closed) return;
            closed = true;
            try {
                if (codec != null) {
                    codec.stop();
                    codec.release();
                }
            } catch (Throwable ignore) {}
            try {
                extractor.release();
            } catch (Throwable ignore) {}
            if (source != null) {
                if (owner != null) owner.activeSources.remove(source);
                try {
                    source.close();
                } catch (Throwable ignore) {}
            }
        }
    }

    /**
     * {@code owner}: its sources are closed when it's destroyed (a read waiting for a download ends then); {@code abort}:
     * set, the decode stops (null comes back).
     */
    private static float[] decode(Source file, long startMs, long endMs, long[] offset, StoryCaptions owner, java.util.concurrent.atomic.AtomicBoolean abort) throws Exception {
        final long cappedEndMs = endMs <= startMs ? startMs + MAX_DURATION_MS : Math.min(endMs, startMs + MAX_DURATION_MS);
        final int maxSamples = (int) ((MAX_DURATION_MS + 5000) * 16);
        try (AudioDecoder dec = new AudioDecoder(file, startMs, cappedEndMs, owner, abort)) {
            if (!dec.hasAudio()) return null;
            float[] out = new float[16000 * 30];
            int count = 0;
            while (count < maxSamples) {
                if (abort != null && abort.get()) return null;
                if (out.length - count < 16000) {
                    out = Arrays.copyOf(out, Math.min(maxSamples, Math.max(out.length * 2, count + 16000)));
                }
                final int r = dec.read(out, count, Math.min(16000 * 5, out.length - count));
                if (r <= 0) break;
                count += r;
            }
            if (abort != null && abort.get()) return null;
            if (count == 0) return null;
            offset[0] = dec.offsetMs();
            return Arrays.copyOf(out, count);
        }
    }
}
