package org.telegram.utils.recorder.round;

import org.telegram.tlgen.*;

/**
 * The frame of a recording that may show two cameras: as wide as the round and taller (480 x 720 for a 480 round), the
 * small slot at the top, a 16 px gap, the big slot at the bottom. One camera alone takes the big slot. The big slot
 * sits on GL's origin, so a picture drawn over a round-sized viewport lands in it.
 */
final class RoundVideoFramePacking {

    static final int BIG = 0;
    static final int SMALL = 1;

    private RoundVideoFramePacking() {}

    /** Height of the frame for rounds of {@code side}: 720 for 480, a multiple of 16 for encoders. */
    static int frameHeight(int side) {
        final float scale = side / 480f;
        return (side + Math.round(16 * scale) + Math.round(224 * scale) + 15) / 16 * 16;
    }

    /** Left, top and side in pixels of slot {@code slot}, top-left origin. */
    static void slot(int slot, int side, int frameHeight, int[] out) {
        out[0] = 0;
        if (slot == BIG) {
            out[1] = frameHeight - side;
            out[2] = side;
        } else {
            out[1] = 0;
            out[2] = Math.round(224 * side / 480f);
        }
    }

    /** A track over the square {@code left, top, side} in pixels; the rect is in tenths of a pixel. */
    static TLGen_VideoMessageMappedTrack track(int left, int top, int side) {
        final TLGen_VideoMessageMappedTrack track = new TLGen_VideoMessageMappedTrack();
        track.rect = new TLGen_Rect();
        track.rect.x = left * 10;
        track.rect.y = top * 10;
        track.rect.w = side * 10;
        track.rect.h = side * 10;
        return track;
    }
}
