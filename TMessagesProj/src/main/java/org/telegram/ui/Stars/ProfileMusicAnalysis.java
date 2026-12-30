package org.telegram.ui.Stars;

import java.util.Arrays;

/**
 * The music analysed as it plays, for the profile's dance: the bass and the loudness, smoothed against a normalisation
 * re-fitted each second, and the beats by spectral-flux onsets, the tempo by autocorrelation (70-180 bpm, a prior at
 * 120) and the period and phase by a comb fit, on the last 10 s every second. The beat grid stays continuous: a fit within
 * 4 % of the tempo moves it 30 % of the way, a different tempo is taken once two fits agree. A jump in the stream's time
 * starts over. Times are seconds of the stream.
 */
public final class ProfileMusicAnalysis {

    /** The music at an instant. */
    public static final class Pulse {
        /** The beat's push: a soft 80 ms rise, a 0.28 s decay, the last beat's tail under the next. */
        public double beat;
        public double bass;
        public double energy;
        /** The last beats, the latest first: seconds since each and its strength. */
        public final double[] recentSince = new double[3];
        public final double[] recentAccent = new double[3];
        public int recentCount;

        void clear() {
            beat = bass = energy = 0;
            recentCount = 0;
        }
    }

    private static final double KEEP_SECONDS = 24, WINDOW_SECONDS = 10, INTERVAL = 1, LEAD = 0.5;
    private static final int MINIMUM_FRAMES = 210;

    public final double framesPerSecond;

    private int count;
    private double[] times = new double[1024];
    private float[] bassDB = new float[1024], levelDB = new float[1024], flux = new float[1024];
    private float[] bass = new float[1024], energy = new float[1024];
    private int smoothed;
    private boolean hasRange;
    private float bassLo, bassHi, levelLo, levelHi;
    private float bassValue, energyValue;

    private boolean hasGrid;
    private double gridPeriod, gridAnchor;
    private int gridAnchorIndex, gridBarPhase;
    private double pendingPeriod;
    private int pendingCount;
    private float[] onset;
    private double onsetStart;
    private double lastFitTime = Double.NEGATIVE_INFINITY;

    public ProfileMusicAnalysis(double framesPerSecond) {
        this.framesPerSecond = framesPerSecond;
    }

    public void reset() {
        count = 0;
        smoothed = 0;
        hasRange = false;
        bassValue = energyValue = 0;
        hasGrid = false;
        pendingCount = 0;
        onset = null;
        lastFitTime = Double.NEGATIVE_INFINITY;
    }

    /** The next frame of the stream: its time, the bass's and the whole's level (dB), the spectral flux. */
    public void append(double time, float bassLevel, float level, float spectralFlux) {
        if (count > 0) {
            final double dt = time - times[count - 1];
            if (dt <= 0.5 / framesPerSecond || dt > 0.25) {
                reset();
            }
        }
        if (count == times.length) {
            final int keep = (int) (KEEP_SECONDS * framesPerSecond);
            if (count > keep + 256) {
                drop(count - keep);
            } else {
                final int n = count * 2;
                times = Arrays.copyOf(times, n);
                bassDB = Arrays.copyOf(bassDB, n);
                levelDB = Arrays.copyOf(levelDB, n);
                flux = Arrays.copyOf(flux, n);
                bass = Arrays.copyOf(bass, n);
                energy = Arrays.copyOf(energy, n);
            }
        }
        times[count] = time;
        bassDB[count] = bassLevel;
        levelDB[count] = level;
        flux[count] = spectralFlux;
        count++;
        smoothPending();
        if (time - lastFitTime >= INTERVAL && count >= MINIMUM_FRAMES) {
            fit();
        }
    }

    private void drop(int n) {
        System.arraycopy(times, n, times, 0, count - n);
        System.arraycopy(bassDB, n, bassDB, 0, count - n);
        System.arraycopy(levelDB, n, levelDB, 0, count - n);
        System.arraycopy(flux, n, flux, 0, count - n);
        final int s = Math.min(n, smoothed);
        System.arraycopy(bass, s, bass, 0, smoothed - s);
        System.arraycopy(energy, s, energy, 0, smoothed - s);
        smoothed -= s;
        count -= n;
    }

    private static float smoothStep(float v, float x, double attack, double release, double rate) {
        final float up = (float) (1 - Math.exp(-1 / (attack * rate)));
        final float down = (float) (1 - Math.exp(-1 / (release * rate)));
        return v + (x - v) * (x > v ? up : down);
    }

    private static float normalized(float value, float lo, float hi) {
        return Math.min(Math.max((value - lo) / Math.max(hi - lo, 1e-3f), 0f), 1f);
    }

    private void smoothPending() {
        if (!hasRange) {
            return;
        }
        while (smoothed < count) {
            final int i = smoothed;
            bassValue = smoothStep(bassValue, normalized(bassDB[i], bassLo, bassHi), 0.02, 0.18, framesPerSecond);
            energyValue = smoothStep(energyValue, normalized(levelDB[i], levelLo, levelHi), 0.05, 0.4, framesPerSecond);
            bass[i] = bassValue;
            energy[i] = energyValue;
            smoothed++;
        }
    }

    /** The 10th and 98th percentiles: the envelope's floor and ceiling. */
    private static float[] range(float[] x, int n) {
        final float[] sorted = Arrays.copyOf(x, n);
        Arrays.sort(sorted);
        return new float[]{sorted[n / 10], sorted[n * 98 / 100]};
    }

    /** Onsets: the flux above its half-second mean, normalised by its 99th percentile. */
    private static float[] onsetEnvelope(float[] flux, int from, int to, double rate) {
        final int n = to - from;
        final int span = (int) (rate * 0.5);
        final double[] prefix = new double[n + 1];
        for (int i = 0; i < n; ++i) {
            prefix[i + 1] = prefix[i] + flux[from + i];
        }
        final float[] onset = new float[n];
        for (int i = 0; i < n; ++i) {
            final int a = Math.max(0, i - span), b = Math.min(n, i + span + 1);
            final float mean = (float) ((prefix[b] - prefix[a]) / (b - a));
            onset[i] = Math.max(0f, flux[from + i] - mean);
        }
        final float[] sorted = onset.clone();
        Arrays.sort(sorted);
        final float peak = Math.max(sorted[n * 99 / 100], 1e-6f);
        for (int i = 0; i < n; ++i) {
            onset[i] = Math.min(onset[i] / peak, 1.5f);
        }
        return onset;
    }

    private static float at(float[] onset, double x) {
        final int i = (int) Math.floor(x);
        if (i < 0 || i + 1 >= onset.length) {
            return 0f;
        }
        final float f = (float) (x - i);
        return onset[i] * (1 - f) + onset[i + 1] * f;
    }

    /** The tempo's lag in frames: autocorrelation over 70-180 bpm, weighted towards 120; 0 when none. */
    private static int tempoLag(float[] onset, double rate) {
        double best = 0;
        int bestLag = 0;
        final int minLag = (int) (60 * rate / 180), maxLag = (int) (60 * rate / 70);
        for (int lag = minLag; lag <= maxLag && lag < onset.length; ++lag) {
            double sum = 0;
            for (int i = 0; i < onset.length - lag; ++i) {
                sum += onset[i] * onset[i + lag];
            }
            final double bpm = 60 * rate / lag;
            final double l = Math.log(bpm / 120) / Math.log(2);
            final double weight = Math.exp(-0.5 * l * l);
            if (sum * weight > best) {
                best = sum * weight;
                bestLag = lag;
            }
        }
        return bestLag;
    }

    /** The period and the phase (frames) by a comb fit around the lag. */
    private static double[] combFit(float[] onset, int lag) {
        double period = lag, phase = 0, score = -1;
        for (double p = lag - 1; p <= lag + 1; p += 0.01) {
            for (double phi = 0; phi < p; phi += 0.5) {
                double s = 0;
                for (double x = phi; x < onset.length - 1; x += p) {
                    s += at(onset, x);
                }
                if (s > score) {
                    score = s;
                    period = p;
                    phase = phi;
                }
            }
        }
        return new double[]{period, phase};
    }

    /** A beat's accent: the strong beat of its bar at full, the others at 0.7, by the onset's strength there. */
    private static float accent(boolean isBarStart, float strength) {
        return (isBarStart ? 1f : 0.7f) * (0.55f + 0.45f * strength);
    }

    private int gridIndex(double t) {
        return gridAnchorIndex + (int) Math.floor((t - gridAnchor) / gridPeriod + 1e-9);
    }

    private double gridTime(int k) {
        return gridAnchor + (k - gridAnchorIndex) * gridPeriod;
    }

    private void fit() {
        final double rate = framesPerSecond;
        final int end = count;
        final int start = Math.max(0, end - (int) (WINDOW_SECONDS * rate));
        final double now = times[end - 1];
        lastFitTime = now;
        // the normalisation over everything kept, eased after the first
        final float[] b = range(bassDB, count), l = range(levelDB, count);
        if (hasRange) {
            bassLo += (b[0] - bassLo) * 0.3f;
            bassHi += (b[1] - bassHi) * 0.3f;
            levelLo += (l[0] - levelLo) * 0.3f;
            levelHi += (l[1] - levelHi) * 0.3f;
        } else {
            bassLo = b[0];
            bassHi = b[1];
            levelLo = l[0];
            levelHi = l[1];
            hasRange = true;
            smoothPending();
        }
        onset = onsetEnvelope(flux, start, end, rate);
        onsetStart = times[start];
        final int lag = tempoLag(onset, rate);
        if (lag <= 0) {
            return;
        }
        final double[] fit = combFit(onset, lag);
        final double period = fit[0] / rate;
        final double anchor = onsetStart + fit[1] / rate;
        final boolean isNew = !hasGrid;
        // the decoder is ahead of what is heard: the grid is kept continuous under the playhead, not at the newest frame
        updateGrid(period, anchor, Math.max(onsetStart, now - LEAD));
        if (hasGrid) {
            // the strong beat of each bar: the one of four with the most bass, over the window; it moves only for a
            // clearly stronger one, so the accent does not hop between fits
            final float[] sums = new float[4];
            final int first = gridIndex(onsetStart) + 1, last = gridIndex(now);
            for (int k = first; k <= last; ++k) {
                final int i = frameIndex(gridTime(k));
                if (i >= 0 && i < smoothed) {
                    sums[((k % 4) + 4) % 4] += bass[i];
                }
            }
            int best = 0;
            for (int i = 1; i < 4; ++i) {
                if (sums[i] > sums[best]) best = i;
            }
            if (isNew || sums[best] > sums[gridBarPhase] * 1.15f) {
                gridBarPhase = best;
            }
        }
    }

    private void updateGrid(double period, double anchor, double now) {
        if (!hasGrid) {
            hasGrid = true;
            gridPeriod = period;
            gridAnchor = anchor;
            gridAnchorIndex = 0;
            gridBarPhase = 0;
            pendingCount = 0;
            return;
        }
        final int k = gridIndex(now);
        final double beat = gridTime(k);
        if (Math.abs(period / gridPeriod - 1) < 0.04) {
            // the fit's beat nearest the grid's, and the grid moved 30 % of the way to it
            final double fitted = anchor + Math.rint((beat - anchor) / period) * period;
            gridPeriod += (period - gridPeriod) * 0.3;
            gridAnchor = beat + (fitted - beat) * 0.3;
            gridAnchorIndex = k;
            pendingCount = 0;
        } else {
            if (pendingCount > 0 && Math.abs(period / pendingPeriod - 1) < 0.04) {
                pendingCount++;
            } else {
                pendingCount = 1;
            }
            pendingPeriod = period;
            if (pendingCount >= 2) {
                // a new tempo: the fit's grid from its beat at or before now, the count going on
                gridAnchor = anchor + Math.floor((now - anchor) / period) * period;
                gridPeriod = period;
                gridAnchorIndex = k;
                pendingCount = 0;
            }
        }
    }

    /** The frame at or before t, -1 when none. */
    private int frameIndex(double t) {
        if (count == 0 || t < times[0]) {
            return -1;
        }
        int lo = 0, hi = count - 1;
        while (lo < hi) {
            final int mid = (lo + hi + 1) / 2;
            if (times[mid] <= t) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    private float strength(double t) {
        if (onset == null) {
            return 0.5f;
        }
        final double x = (t - onsetStart) * framesPerSecond;
        if (x < 0 || x >= onset.length - 1) {
            return 0.5f;
        }
        return Math.min(Math.max(at(onset, x), Math.max(at(onset, x - 1), at(onset, x + 1))), 1f);
    }

    private final double[] beatTimes = new double[3];
    private final float[] beatAccents = new float[3];

    private static double shape(double s) {
        final double rise = Math.min(s / 0.08, 1);
        return rise * rise * (3 - 2 * rise) * Math.exp(-Math.max(s - 0.08, 0) / 0.28);
    }

    /** The music at t into the stream, into out; false where nothing is known yet (before the first fit, after a jump). */
    public boolean sample(double t, Pulse out) {
        out.clear();
        if (!hasGrid) {
            return false;
        }
        final int i = frameIndex(t);
        if (i < 0 || i + 1 >= smoothed) {
            return false;
        }
        final float f = (float) Math.min(Math.max((t - times[i]) / Math.max(times[i + 1] - times[i], 1e-6), 0), 1);
        out.bass = bass[i] * (1 - f) + bass[i + 1] * f;
        out.energy = energy[i] * (1 - f) + energy[i + 1] * f;
        final int k = gridIndex(t);
        final double first = times[0];
        // the beat at or before t and the two before it, while they are in the music kept
        int n = 0;
        for (int j = k - 2; j <= k; ++j) {
            final double time = gridTime(j);
            if (time < first) continue;
            beatTimes[n] = time;
            beatAccents[n] = accent(((j % 4) + 4) % 4 == gridBarPhase, strength(time));
            n++;
        }
        if (n == 0) {
            return true;
        }
        final int lo = n - 1;
        final double loud = 0.35 + 0.65 * out.energy;
        final double since = t - beatTimes[lo];
        final double accent = beatAccents[lo] * loud;
        out.recentCount = 0;
        for (int j = 0; j < 3 && lo - j >= 0; ++j) {
            out.recentSince[j] = t - beatTimes[lo - j];
            out.recentAccent[j] = beatAccents[lo - j] * loud;
            out.recentCount++;
        }
        double beat = shape(since) * accent;
        if (lo > 0) {
            beat += shape(since + gridPeriod) * beatAccents[lo - 1] * loud;
        }
        out.beat = Math.min(beat, 1);
        return true;
    }
}
