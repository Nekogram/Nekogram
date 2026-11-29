// [VOICE-LIVE] The voice recorder's mono PCM16 (48 kHz) → 16 kHz for the speech recogniser: a 63-tap windowed-sinc
// low-pass (Blackman, cut-off 7.2 kHz, ≈ −70 dB stop band past 8 kHz) evaluated only at every 3rd sample (polyphase
// decimation). Any integer ratio works (16 kHz input = copy). State carries across chunks, so chunk boundaries are seamless.
package org.telegram.ui.VoiceLive;

import java.nio.ByteBuffer;

final class VoiceLiveResampler {

    static final int OUT_RATE = 16000;
    private static final int TAPS = 63;

    private int inRate = -1;
    private int factor = 1;
    private float[] kernel;
    private final float[] history = new float[TAPS * 2]; // ring of the last TAPS inputs, mirrored (no wrap in the dot product)
    private int head;          // next write index in [0, TAPS)
    private int phase;         // input samples until the next output
    private byte[] out = new byte[4096];

    /** Recorder thread. Returns the number of 16 kHz bytes written to {@link #output()}. */
    int process(ByteBuffer buf, int len, int sampleRate) {
        if (sampleRate != inRate) configure(sampleRate);
        if (factor <= 0) return 0;
        final int samples = len / 2;
        final int maxOut = (samples / factor + 2) * 2;
        if (out.length < maxOut) out = new byte[maxOut];
        int o = 0;
        for (int i = 0; i < samples; i++) {
            // little-endian PCM16 (absolute reads: the recorder owns position / limit)
            final short s = (short) ((buf.get(i * 2) & 0xFF) | (buf.get(i * 2 + 1) << 8));
            if (factor == 1) {
                out[o++] = (byte) s;
                out[o++] = (byte) (s >> 8);
                continue;
            }
            final float x = s;
            history[head] = x;
            history[head + TAPS] = x;
            head++;
            if (head == TAPS) head = 0;
            if (++phase < factor) continue;
            phase = 0;
            // the oldest sample sits at head (just overwritten slot + 1): history[head .. head + TAPS)
            double acc = 0;
            final float[] k = kernel;
            for (int t = 0; t < TAPS; t++) {
                acc += k[t] * history[head + t];
            }
            int v = (int) Math.round(acc);
            if (v > 32767) v = 32767;
            else if (v < -32768) v = -32768;
            out[o++] = (byte) v;
            out[o++] = (byte) (v >> 8);
        }
        return o;
    }

    byte[] output() {
        return out;
    }

    int factor() {
        return factor;
    }

    private void configure(int sampleRate) {
        inRate = sampleRate;
        if (sampleRate <= 0 || sampleRate % OUT_RATE != 0) {
            factor = 0; // not an integer ratio: not expected from either recorder (both run at 48 kHz)
            return;
        }
        factor = sampleRate / OUT_RATE;
        head = 0;
        phase = 0;
        java.util.Arrays.fill(history, 0);
        if (factor == 1) return;
        kernel = new float[TAPS];
        final double fc = 7200.0 / sampleRate; // normalised cut-off (cycles / sample)
        final int m = TAPS - 1;
        double sum = 0;
        for (int i = 0; i < TAPS; i++) {
            final double n = i - m / 2.0;
            final double sinc = n == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * n) / (Math.PI * n);
            final double w = 0.42 - 0.5 * Math.cos(2 * Math.PI * i / m) + 0.08 * Math.cos(4 * Math.PI * i / m);
            kernel[i] = (float) (sinc * w);
            sum += kernel[i];
        }
        for (int i = 0; i < TAPS; i++) kernel[i] /= (float) sum; // unity DC gain
    }

    /** Self-check (logged once per run): a 1 kHz tone must pass at ≈ 0 dB, a 12 kHz one (would alias to 4 kHz) must not. */
    static String selfTest() {
        final StringBuilder sb = new StringBuilder();
        for (int freq : new int[]{1000, 12000}) {
            final VoiceLiveResampler r = new VoiceLiveResampler();
            final int n = 48000 / 5; // 200 ms
            final ByteBuffer b = ByteBuffer.allocate(n * 2);
            for (int i = 0; i < n; i++) {
                final short s = (short) (16000 * Math.sin(2 * Math.PI * freq * i / 48000.0));
                b.put(i * 2, (byte) s);
                b.put(i * 2 + 1, (byte) (s >> 8));
            }
            final int bytes = r.process(b, n * 2, 48000);
            final byte[] o = r.output();
            double sum = 0;
            int cnt = 0;
            for (int i = 200; i < bytes / 2; i++) { // skip the filter's warm-up
                final short s = (short) ((o[i * 2] & 0xFF) | (o[i * 2 + 1] << 8));
                sum += (double) s * s;
                cnt++;
            }
            final double rms = Math.sqrt(sum / Math.max(1, cnt));
            final double db = 20 * Math.log10(Math.max(1e-9, rms / (16000 / Math.sqrt(2))));
            sb.append(freq).append("Hz=").append(String.format(java.util.Locale.US, "%.1f", db)).append("dB ");
        }
        return sb.toString().trim();
    }
}
