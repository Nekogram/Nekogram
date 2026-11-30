// [DICTATION] Our own microphone capture for the recogniser (API 33+, EXTRA_AUDIO_SOURCE): 16 kHz mono PCM16, kept from
// the start of the dictation so a session can be fed from any earlier point — a language switch re-transcribes the
// audio heard in the wrong language, and a restart continues exactly where the previous session's feed ended (no gap).
package org.telegram.ui.Dictation;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.OutputStream;
import java.util.Arrays;

public class DictationAudio {

    private static final String TAG = "Dictation";
    public static final int SAMPLE_RATE = 16000;
    private static final int CHUNK = 3200; // 100 ms
    private static final int MAX_BYTES = SAMPLE_RATE * 2 * 60 * 10; // 10 min

    public interface LevelListener {
        /** 0..1, on the capture thread. */
        void onLevel(float level);
    }

    private final Object lock = new Object();
    private byte[] data = new byte[SAMPLE_RATE * 2 * 10];
    private int size;
    private boolean stopped;
    private AudioRecord record;
    private Thread reader;

    /** One recogniser session's feed: the captured audio from {@code from}, then live. */
    public class Feed {
        private final ParcelFileDescriptor readEnd;
        private final ParcelFileDescriptor writeEnd;
        private final Thread writer;
        private volatile int position;
        private volatile boolean closed;
        private final int from;
        private final int burst, rate; // pacing: bytes at once, then bytes per ms
        private long startedAt;

        Feed(int from, int burst, int rate) throws java.io.IOException {
            final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            readEnd = pipe[0];
            writeEnd = pipe[1];
            position = from;
            this.from = from;
            this.burst = burst;
            this.rate = rate;
            writer = new Thread(this::write, "DictationFeed");
            writer.start();
        }

        public ParcelFileDescriptor source() {
            return readEnd;
        }

        /** How far this feed has written: the next session continues from here. */
        public int position() {
            return position;
        }

        private void write() {
            final byte[] buf = new byte[CHUNK];
            startedAt = android.os.SystemClock.elapsedRealtime();
            try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeEnd)) {
                while (!closed) {
                    // a replay must not arrive at once: the network recogniser overflows (MICROPHONE_AUDIO_BUFFER_OVERFLOW),
                    // the on-device one finalises the first utterance and drops the rest it already read → a short
                    // burst, then faster than real time until it catches up with the live edge
                    final long allowed = burst + (android.os.SystemClock.elapsedRealtime() - startedAt) * rate;
                    final long ahead = (position - from) - allowed;
                    if (ahead > 0) {
                        Thread.sleep(Math.max(1, ahead / rate));
                        continue;
                    }
                    final int n;
                    synchronized (lock) {
                        while (!closed && !stopped && size <= position) {
                            lock.wait();
                        }
                        if (closed || size <= position) break;
                        n = Math.min(CHUNK, size - position);
                        System.arraycopy(data, position, buf, 0, n);
                    }
                    out.write(buf, 0, n); // blocks while the recogniser hasn't read: replay goes at its pace
                    position += n;
                }
            } catch (Exception e) {
                if (!closed) Log.d(TAG, "feed closed: " + e);
            }
        }

        public void close() {
            closed = true;
            synchronized (lock) {
                lock.notifyAll();
            }
            writer.interrupt();
            try {
                readEnd.close();
            } catch (Exception ignore) {}
        }
    }

    @SuppressLint("MissingPermission") // the dictation starts from a voice recording: the permission is granted
    public boolean start(LevelListener levelListener) {
        final int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, Math.max(min, CHUNK * 4));
            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                record.release();
                record = null;
                return false;
            }
            record.startRecording();
        } catch (Exception e) {
            Log.e(TAG, "audio capture", e);
            if (record != null) record.release();
            record = null;
            return false;
        }
        reader = new Thread(() -> {
            final byte[] buf = new byte[CHUNK];
            while (!stopped) {
                final int n = record.read(buf, 0, buf.length);
                if (n <= 0) {
                    if (n < 0) Log.d(TAG, "audio read " + n);
                    break;
                }
                append(buf, n);
                levelListener.onLevel(level(buf, n));
            }
        }, "DictationAudio");
        reader.start();
        return true;
    }

    private void append(byte[] buf, int n) {
        synchronized (lock) {
            if (size + n > MAX_BYTES) return;
            if (size + n > data.length) {
                data = Arrays.copyOf(data, Math.min(MAX_BYTES, Math.max(data.length * 2, size + n)));
            }
            System.arraycopy(buf, 0, data, size, n);
            size += n;
            lock.notifyAll();
        }
    }

    // ---------------------------------------------------------------- [VOICE-LIVE] external source
    // The live transcript of a voice recording can't open a second microphone: the recorder's own PCM is pushed in
    // (already 16 kHz mono PCM16) instead of being read from an AudioRecord. Feeds, copies and stop() work as above.

    private volatile LevelListener externalLevel;
    private double externalSum;
    private int externalSamples;

    /** [VOICE-LIVE] A capture without a microphone of its own: audio arrives through {@link #push}. */
    public static DictationAudio external() {
        return new DictationAudio();
    }

    /** [VOICE-LIVE] 0..1 levels of the pushed audio, ~10 per second, on the pushing thread. */
    public void setLevelListener(LevelListener l) {
        externalLevel = l;
    }

    /** [VOICE-LIVE] Appends {@code n} bytes of 16 kHz mono PCM16 LE (any thread). Ignored once stopped. */
    public void push(byte[] buf, int n) {
        if (n <= 0) return;
        synchronized (lock) {
            if (stopped) return;
        }
        append(buf, n);
        final int samples = n / 2;
        for (int i = 0; i < samples; i++) {
            final short s = (short) ((buf[i * 2] & 0xFF) | (buf[i * 2 + 1] << 8));
            externalSum += (double) s * s;
        }
        externalSamples += samples;
        if (externalSamples >= CHUNK / 2) {
            final double rms = Math.sqrt(externalSum / Math.max(1, externalSamples));
            externalSum = 0;
            externalSamples = 0;
            final LevelListener l = externalLevel;
            if (l != null) {
                final double db = 20 * Math.log10(Math.max(1, rms));
                l.onLevel((float) Math.max(0, Math.min(1, (db - 42) / 30)));
            }
        }
    }

    private static float level(byte[] buf, int n) {
        double sum = 0;
        final int samples = n / 2;
        for (int i = 0; i < samples; i++) {
            final short s = (short) ((buf[i * 2] & 0xFF) | (buf[i * 2 + 1] << 8));
            sum += (double) s * s;
        }
        final double rms = Math.sqrt(sum / Math.max(1, samples));
        final double db = 20 * Math.log10(Math.max(1, rms));
        // silence ≈ 30–40 dB, speech ≈ 60–75 dB
        return (float) Math.max(0, Math.min(1, (db - 42) / 30));
    }

    public int size() {
        synchronized (lock) {
            return size;
        }
    }

    /** The capture is over: {@link #size} won't grow. */
    public boolean isStopped() {
        synchronized (lock) {
            return stopped;
        }
    }

    /** A copy of the captured audio [from, to). */
    public byte[] copy(int from, int to) {
        synchronized (lock) {
            from = Math.max(0, Math.min(from, size));
            to = Math.max(from, Math.min(to, size));
            return Arrays.copyOfRange(data, from, to);
        }
    }

    private static final int BYTES_PER_MS = SAMPLE_RATE * 2 / 1000;

    /** A replay from {@code from}: the network recogniser takes a 1.5 s burst then 2× real time, the on-device one
     *  0.5 s then 3×. */
    public Feed feed(int from, boolean network) {
        try {
            return new Feed(Math.max(0, Math.min(from, size())), network ? 1500 * BYTES_PER_MS : 500 * BYTES_PER_MS, (network ? 2 : 3) * BYTES_PER_MS);
        } catch (Exception e) {
            Log.e(TAG, "feed", e);
            return null;
        }
    }

    public void stop() {
        synchronized (lock) {
            stopped = true;
            lock.notifyAll();
        }
        if (record != null) {
            try {
                record.stop();
            } catch (Exception ignore) {}
            try {
                if (reader != null) reader.join(300);
            } catch (InterruptedException ignore) {}
            record.release();
            record = null;
        }
    }
}
