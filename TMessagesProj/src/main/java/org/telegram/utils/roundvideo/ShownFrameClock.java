package org.telegram.utils.roundvideo;

import android.media.MediaFormat;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.video.VideoFrameMetadataListener;

/**
 * Presentation time of the video frame on screen. The player's position runs ahead of what the
 * surface shows, so drawing that has to match the frame (a shaped round's shadow under its video)
 * takes the time of the last frame whose release time has come.
 */
@OptIn(markerClass = UnstableApi.class)
public final class ShownFrameClock implements VideoFrameMetadataListener {

    private static final int CAPACITY = 8;

    private final long[] releaseNs = new long[CAPACITY];
    private final long[] presentationUs = new long[CAPACITY];
    private int next, count;

    @Override
    public void onVideoFrameAboutToBeRendered(long presentationTimeUs, long releaseTimeNs, Format format, @Nullable MediaFormat mediaFormat) {
        if (releaseTimeNs == C.TIME_UNSET) {
            return;
        }
        synchronized (this) {
            releaseNs[next] = releaseTimeNs;
            presentationUs[next] = presentationTimeUs;
            next = (next + 1) % CAPACITY;
            count = Math.min(count + 1, CAPACITY);
        }
    }

    /** Frames are announced ahead of their release; the shown one is the latest already released. -1 if none is known. */
    public synchronized long getShownFrameMs(long nowNs) {
        long bestReleaseNs = Long.MIN_VALUE, bestUs = -1;
        for (int i = 0; i < count; i++) {
            if (releaseNs[i] <= nowNs && releaseNs[i] > bestReleaseNs) {
                bestReleaseNs = releaseNs[i];
                bestUs = presentationUs[i];
            }
        }
        return bestUs < 0 ? -1 : bestUs / 1000;
    }

    public synchronized void reset() {
        next = count = 0;
    }
}
