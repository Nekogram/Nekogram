package org.telegram.ui.Stars;

import androidx.media3.common.C;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.ui.Components.VideoPlayer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The music's pulse for a profile: the global player's decoded audio, analysed as it comes ({@link ProfileMusicAnalysis}),
 * sampled each frame at the player's position. Only while a profile listens ({@link #acquire}) is anything analysed; where
 * the analysis knows nothing yet (the first seconds, just after a seek), no pulse.
 */
public final class ProfileMusicPulseSource implements VideoPlayer.AudioPcmListener {

    public static final ProfileMusicPulseSource TAP = new ProfileMusicPulseSource();

    private static final int HOP = 512, WINDOW = 1024, LOG_WINDOW = 10;
    private static final double BASS_HZ = 150;

    private final ReentrantLock lock = new ReentrantLock();
    private volatile int users;

    private int sampleRate, channels, encoding;
    private ProfileMusicAnalysis analysis;
    /** Mono frames since the stream's last flush. */
    private long frames;
    private int generation;
    /** The stream's start in the track, seconds, from the player's position at its flush; NaN until known. */
    private double origin = Double.NaN;

    private final float[] window = new float[WINDOW];
    private int filled;
    private int sinceHop;
    private double hopSquares;
    private final float[] re = new float[WINDOW], im = new float[WINDOW];
    private final float[] hann = new float[WINDOW];
    private final float[] cos = new float[WINDOW / 2], sin = new float[WINDOW / 2];
    private final float[] lastMagnitude = new float[WINDOW / 2];

    /** Read on the UI thread after {@link #step}. */
    public double on;
    public final ProfileMusicAnalysis.Pulse music = new ProfileMusicAnalysis.Pulse();
    private final ProfileMusicAnalysis.Pulse sampled = new ProfileMusicAnalysis.Pulse();
    private boolean covered;

    private ProfileMusicPulseSource() {
        for (int i = 0; i < WINDOW; ++i) {
            hann[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / WINDOW));
        }
        for (int i = 0; i < WINDOW / 2; ++i) {
            cos[i] = (float) Math.cos(-2 * Math.PI * i / WINDOW);
            sin[i] = (float) Math.sin(-2 * Math.PI * i / WINDOW);
        }
    }

    public void acquire() {
        users++;
    }

    public void release() {
        users = Math.max(0, users - 1);
        if (users == 0) {
            on = 0;
            music.clear();
        }
    }

    @Override
    public void onPcmFlush(int sampleRate, int channelCount, int encoding) {
        lock.lock();
        try {
            if (analysis == null || this.sampleRate != sampleRate) {
                analysis = new ProfileMusicAnalysis((double) sampleRate / HOP);
            } else {
                analysis.reset();
            }
            this.sampleRate = sampleRate;
            this.channels = Math.max(1, channelCount);
            this.encoding = encoding;
            frames = 0;
            filled = 0;
            sinceHop = 0;
            hopSquares = 0;
            origin = Double.NaN;
            final int flushed = ++generation;
            // right after a seek or a new track the player stands at the stream's start
            AndroidUtilities.runOnUIThread(() -> {
                final long position = MediaController.getInstance().getCurrentPosition();
                lock.lock();
                try {
                    if (generation == flushed && position >= 0) {
                        origin = position / 1000.0;
                    }
                } finally {
                    lock.unlock();
                }
            });
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onPcm(ByteBuffer buffer) {
        final int bytesPerSample = encoding == C.ENCODING_PCM_FLOAT ? 4 : encoding == C.ENCODING_PCM_16BIT ? 2 : 0;
        if (analysis == null || bytesPerSample == 0) {
            return;
        }
        final ByteBuffer data = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN);
        final int frameBytes = bytesPerSample * channels;
        final int count = data.remaining() / frameBytes;
        int at = data.position();
        lock.lock();
        try {
            if (users <= 0) {
                // nobody listens: only the stream's clock goes on
                frames += count;
                filled = 0;
                sinceHop = 0;
                hopSquares = 0;
                return;
            }
            for (int f = 0; f < count; ++f) {
                float sum = 0;
                for (int c = 0; c < channels; ++c) {
                    sum += bytesPerSample == 2 ? data.getShort(at) / 32768f : data.getFloat(at);
                    at += bytesPerSample;
                }
                push(sum / channels);
            }
        } finally {
            lock.unlock();
        }
    }

    private void push(float x) {
        if (filled < WINDOW) {
            window[filled++] = x;
        } else {
            System.arraycopy(window, 1, window, 0, WINDOW - 1);
            window[WINDOW - 1] = x;
        }
        frames++;
        hopSquares += x * x;
        if (++sinceHop >= HOP) {
            sinceHop = 0;
            if (filled == WINDOW) {
                frame();
            }
            hopSquares = 0;
        }
    }

    /** One analysis frame on the last window: the bass's level, the whole's level, the spectral flux. */
    private void frame() {
        for (int i = 0; i < WINDOW; ++i) {
            re[Integer.reverse(i) >>> (32 - LOG_WINDOW)] = window[i] * hann[i];
        }
        Arrays.fill(im, 0);
        for (int size = 2; size <= WINDOW; size <<= 1) {
            final int half = size >> 1, step = WINDOW / size;
            for (int start = 0; start < WINDOW; start += size) {
                for (int k = 0; k < half; ++k) {
                    final int a = start + k, b = a + half;
                    final float wr = cos[k * step], wi = sin[k * step];
                    final float tr = re[b] * wr - im[b] * wi, ti = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - tr;
                    im[b] = im[a] - ti;
                    re[a] += tr;
                    im[a] += ti;
                }
            }
        }
        final int bassBins = Math.max(1, (int) (BASS_HZ * WINDOW / sampleRate));
        double bassEnergy = 0;
        float flux = 0;
        for (int k = 1; k < WINDOW / 2; ++k) {
            final float power = re[k] * re[k] + im[k] * im[k];
            if (k <= bassBins) {
                bassEnergy += power;
            }
            final float magnitude = (float) Math.log1p(Math.sqrt(power));
            flux += Math.max(0f, magnitude - lastMagnitude[k]);
            lastMagnitude[k] = magnitude;
        }
        final float bassDB = (float) (10 * Math.log10(bassEnergy + 1e-9));
        final float levelDB = (float) (10 * Math.log10(hopSquares / HOP + 1e-12));
        analysis.append((double) frames / sampleRate, bassDB, levelDB, flux);
    }

    /** Whether the global player plays the music of this profile's saved list, unpaused. */
    private static boolean isPlaying(int account, long dialogId) {
        final MediaController controller = MediaController.getInstance();
        final MessagesController.SavedMusicList list = controller.currentSavedMusicList;
        final MessageObject playing = controller.getPlayingMessageObject();
        return list != null && list.currentAccount == account && list.dialogId == dialogId && playing != null && !controller.isMessagePaused();
    }

    /** Steps the pulse to this frame for the profile of dialogId; {@link #on} and {@link #music} hold the result. */
    public void step(double dt, int account, long dialogId) {
        boolean known = false;
        if (users > 0 && isPlaying(account, dialogId)) {
            // the decoder holds the lock for a fit now and then: this frame keeps the last sample then
            if (lock.tryLock()) {
                try {
                    if (analysis != null && !Double.isNaN(origin)) {
                        final double t = MediaController.getInstance().getCurrentPosition() / 1000.0 - origin;
                        known = analysis.sample(t, sampled);
                    }
                } finally {
                    lock.unlock();
                }
            } else {
                known = covered;
            }
        }
        covered = known;
        final double target = known ? 1 : 0;
        on += (target - on) * (1 - Math.exp(-Math.min(Math.max(dt, 0), 0.1) / 0.35));
        if (on < 0.001 || !known) {
            if (on < 0.001) {
                on = 0;
            }
            music.clear();
            return;
        }
        music.beat = sampled.beat;
        music.bass = sampled.bass;
        music.energy = sampled.energy;
        music.recentCount = sampled.recentCount;
        for (int i = 0; i < sampled.recentCount; ++i) {
            music.recentSince[i] = sampled.recentSince[i];
            music.recentAccent[i] = sampled.recentAccent[i];
        }
    }

    /** This profile's music plays and the analysis knows it at the playhead (as of the last step). */
    public boolean isAnalysed() {
        return covered;
    }

    /** The music is on or still easing out: frames are needed. */
    public boolean needsFrames() {
        return on > 0.001 || users > 0 && covered;
    }

    /** The beats' springy push arriving delay seconds late (a wave from the avatar), summed over the last beats. */
    public double ripple(double delay) {
        double sum = 0;
        for (int i = 0; i < music.recentCount; ++i) {
            final double lag = music.recentSince[i] - delay;
            if (lag <= 0 || lag >= 3) continue;
            sum += Math.exp(-lag / 0.32) * Math.sin(lag * 13) * music.recentAccent[i];
        }
        return sum * on;
    }
}
