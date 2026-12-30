package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;

/**
 * Precision mode of a trim timeline: while a handle is held, the strip zooms in around it,
 * so the finger moves the handle in finer time steps. Holding the finger near a strip edge
 * pans the zoomed window further in that direction.
 * <p>
 * Positions are strip fractions: 0 is the left edge of the unzoomed strip, 1 is its right edge.
 * The zoomed mapping is {@code f * factor + offset}, blended with identity by the zoom animation.
 */
public class TimelinePrecisionZoom {

    public interface Callback {
        /** The window panned under a still finger: apply it as a finger move by {@code dx} pixels. */
        void onPan(float dx);
    }

    private static final long TARGET_WINDOW_MS = 2500;
    private static final float MIN_FACTOR = 2f;
    private static final float MAX_FACTOR = 12f;
    /** Pan speed at the very edge, in zoomed strip widths per second. */
    private static final float PAN_SPEED = 1f;
    private static final String TIP_KEY = "timelinePrecisionTipShown";

    private final View view;
    private final Callback callback;
    private final AnimatedFloat zoom;

    private boolean active;
    private float factor = 1f;
    private float offset;

    private float fingerX;
    private float stripLeft, stripWidth;
    private boolean panning;
    private long lastPanTime;
    /** Edge panning waits for the finger to move from where precision mode began, so a handle held near an edge stays put. */
    private float armX = Float.NaN;
    private boolean panArmed;

    private long lastHeldTime;
    private boolean heldTimeKnown, atLimit;

    public TimelinePrecisionZoom(View view, Callback callback) {
        this.view = view;
        this.callback = callback;
        this.zoom = new AnimatedFloat(view, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
    }

    /**
     * Zoom factor that shows about {@link #TARGET_WINDOW_MS} of a strip that spans {@code stripDurationMs}.
     * Whole, so every thumbnail splits into an exact number of zoomed frames.
     */
    public static float factorFor(long stripDurationMs) {
        return Math.round(Utilities.clamp(stripDurationMs / (float) TARGET_WINDOW_MS, MAX_FACTOR, MIN_FACTOR));
    }

    /** The factor the strip zooms to, whole; meaningful while {@link #isZoomed()}. */
    public int getFactor() {
        return (int) factor;
    }

    /** Zooms in so that the strip point {@code anchor} stays where it is. */
    public void start(float anchor, float factor) {
        if (factor <= 1f) {
            return;
        }
        this.factor = factor;
        this.offset = Utilities.clamp(anchor * (1f - factor), 0f, 1f - factor);
        active = true;
        armX = Float.NaN;
        panArmed = false;
        heldTimeKnown = false;
        atLimit = false;
        markTipShown();
        try {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        } catch (Exception ignore) {}
        view.invalidate();
    }

    public void stop() {
        if (!active) {
            return;
        }
        active = false;
        stopPanning();
        view.invalidate();
    }

    /**
     * A firm haptic when the finger pushes the held handle against a limit: {@code pushed} with no change of
     * {@code timeMs}. Once per contact; moving off the limit re-arms it.
     */
    public void onHeldTime(long timeMs, boolean pushed) {
        if (!active) {
            return;
        }
        if (!heldTimeKnown) {
            heldTimeKnown = true;
            lastHeldTime = timeMs;
            return;
        }
        if (timeMs == lastHeldTime) {
            if (pushed && !atLimit) {
                atLimit = true;
                AndroidUtilities.vibrate(view);
            }
            return;
        }
        atLimit = false;
        lastHeldTime = timeMs;
    }

    /** Whether to tell about precision mode: once, and never to someone who already found it. */
    public static boolean shouldShowTip() {
        return !MessagesController.getGlobalMainSettings().getBoolean(TIP_KEY, false);
    }

    public static void markTipShown() {
        if (shouldShowTip()) {
            MessagesController.getGlobalMainSettings().edit().putBoolean(TIP_KEY, true).apply();
        }
    }

    /** Drops the zoom at once, for a new touch that starts while the zoom-out still runs. */
    public void reset() {
        active = false;
        stopPanning();
        zoom.set(0, true);
    }

    public boolean isActive() {
        return active;
    }

    /** True while the strip is drawn zoomed, including the zoom-out after release. */
    public boolean isZoomed() {
        return zoom.get() > 0f;
    }

    /** Advances the zoom animation; call once at the start of each draw. */
    public void update() {
        zoom.set(active);
    }

    /** The zoom animation, 0 unzoomed to 1 zoomed. */
    public float getProgress() {
        return zoom.get();
    }

    public float getScale() {
        return 1f + (factor - 1f) * zoom.get();
    }

    public float getOffset() {
        return offset * zoom.get();
    }

    public float toScreen(float f) {
        return f * getScale() + getOffset();
    }

    public float fromScreen(float f) {
        return (f - getOffset()) / getScale();
    }

    /**
     * Pans the zoomed window so that strip point {@code f} (the held handle) stays inside it, with room for the
     * handle's grip. During an edge pan the handle may not fall behind the edge zone: a handle stopped by a limit
     * stops the panning instead of rolling away from the finger.
     */
    public void keepVisible(float f) {
        if (!active || stripWidth <= 0) {
            return;
        }
        final float margin = Math.min(dp(14) / stripWidth, .25f);
        float lo = margin, hi = 1f - margin;
        if (!Float.isNaN(panFromOffset)) {
            final float before = f * factor + panFromOffset;
            final float zone = edgeZone() / stripWidth;
            final float slack = 1f / stripWidth;
            if (offset < panFromOffset) {
                lo = Math.max(lo, Math.min(before, 1f - zone) - slack);
            } else if (offset > panFromOffset) {
                hi = Math.min(hi, Math.max(before, zone) + slack);
            }
        }
        final float x = f * factor + offset;
        float target = offset;
        if (x < lo) {
            target = lo - f * factor;
        } else if (x > hi) {
            target = hi - f * factor;
        }
        target = Utilities.clamp(target, 0f, 1f - factor);
        if (target != offset) {
            offset = target;
            view.invalidate();
        }
    }

    /** Reports the finger while zoomed; pans when it rests in an edge zone of the strip. */
    public void setFinger(float x, float stripLeft, float stripWidth) {
        this.fingerX = x;
        this.stripLeft = stripLeft;
        this.stripWidth = stripWidth;
        if (active && !panArmed) {
            if (Float.isNaN(armX)) {
                armX = x;
            } else if (Math.abs(x - armX) > AndroidUtilities.touchSlop) {
                panArmed = true;
            }
        }
        if (active && panDirection() != 0) {
            if (!panning) {
                panning = true;
                lastPanTime = SystemClock.uptimeMillis();
                view.postOnAnimation(panTick);
            }
        } else {
            stopPanning();
        }
    }

    private void stopPanning() {
        if (panning) {
            panning = false;
            view.removeCallbacks(panTick);
        }
    }

    private float edgeZone() {
        return Math.min(dp(40), stripWidth / 4f);
    }

    /** Signed edge depth: negative near the left edge, positive near the right, 0 elsewhere. */
    private float panDirection() {
        if (stripWidth <= 0 || !panArmed) {
            return 0;
        }
        final float zone = edgeZone();
        if (fingerX < stripLeft + zone) {
            return -Utilities.clamp((stripLeft + zone - fingerX) / zone, 1f, 0f);
        } else if (fingerX > stripLeft + stripWidth - zone) {
            return Utilities.clamp((fingerX - (stripLeft + stripWidth - zone)) / zone, 1f, 0f);
        }
        return 0;
    }

    /** The offset before the current pan step, while its callback runs; NaN otherwise. */
    private float panFromOffset = Float.NaN;

    private final Runnable panTick = new Runnable() {
        @Override
        public void run() {
            if (!panning) {
                return;
            }
            final float direction = panDirection();
            if (!active || direction == 0) {
                panning = false;
                return;
            }
            final long now = SystemClock.uptimeMillis();
            final float dt = Math.min(now - lastPanTime, 32) / 1000f;
            lastPanTime = now;

            final float wasOffset = offset;
            offset = Utilities.clamp(offset - direction * PAN_SPEED * dt, 0f, 1f - factor);
            final float moved = offset - wasOffset;
            if (moved != 0) {
                panFromOffset = wasOffset;
                callback.onPan(-moved * zoom.get() * stripWidth);
                panFromOffset = Float.NaN;
            }
            if (offset == wasOffset) {
                // At the window's end, or the held handle is stopped by a limit: nothing moves until the finger does.
                panning = false;
                return;
            }
            view.invalidate();
            view.postOnAnimation(this);
        }
    };
}
