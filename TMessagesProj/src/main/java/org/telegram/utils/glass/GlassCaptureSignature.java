package org.telegram.utils.glass;

import android.view.View;

import androidx.annotation.Nullable;

import java.util.Arrays;

/**
 * What a capture's recording depends on, written in the same order every frame: a frame whose values differ from the
 * previous frame's needs the capture recorded again. Exact compare, no hashing; no allocation once the buffers grew.
 */
public class GlassCaptureSignature {

    private float[] current = new float[64];
    private float[] previous = new float[64];
    private int count;
    private int previousCount = -1;

    public void begin() {
        count = 0;
    }

    public void add(float value) {
        if (count == current.length) {
            current = Arrays.copyOf(current, count * 2);
        }
        current[count++] = value;
    }

    public void add(boolean value) {
        add(value ? 1f : 0f);
    }

    /**
     * The view's place, scroll, transform, alpha and visibility: what a capture applies by hand (not its content: that
     * is the scroll and attach hooks').
     */
    public void add(@Nullable View view) {
        if (view == null) {
            add(-1f);
            return;
        }
        add(view.getVisibility());
        add(view.getLeft());
        add(view.getTop());
        add(view.getRight());
        add(view.getBottom());
        add(view.getScrollX());
        add(view.getScrollY());
        add(view.getTranslationX());
        add(view.getTranslationY());
        add(view.getScaleX());
        add(view.getScaleY());
        add(view.getRotation());
        add(view.getRotationX());
        add(view.getRotationY());
        add(view.getPivotX());
        add(view.getPivotY());
        add(view.getAlpha());
    }

    /** Whether this frame's values differ from the previous frame's. */
    public boolean end() {
        boolean changed = count != previousCount;
        if (!changed) {
            for (int a = 0; a < count; a++) {
                // as bits: NaN equals itself here, -0 and 0 differ (a value written, not computed)
                if (Float.floatToRawIntBits(current[a]) != Float.floatToRawIntBits(previous[a])) {
                    changed = true;
                    break;
                }
            }
        }
        final float[] swap = previous;
        previous = current;
        current = swap.length >= previous.length ? swap : new float[previous.length];
        previousCount = count;
        return changed;
    }

    /** The next frame counts as changed whatever it writes. */
    public void reset() {
        previousCount = -1;
    }
}
