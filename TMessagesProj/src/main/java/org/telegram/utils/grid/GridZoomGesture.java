package org.telegram.utils.grid;

import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;

/**
 * Pinch on a list: its total scale since it started (a pure function of the two fingers, never re-based) and its focus.
 *
 * A second finger in a place the callback allows takes the touch from the list at once (the list stops scrolling,
 * its children get a CANCEL, a sheet around it is not dragged by it): two fingers never scroll the grid. The pinch
 * starts once the fingers' distance has changed clearly, and ends when one of the two lifts; the rest of the touch
 * is dropped.
 */
public class GridZoomGesture implements RecyclerView.OnItemTouchListener {

    public interface Callback {
        /** A second finger came down: whether a pinch may start there (in the list's coordinates). */
        boolean canStartPinch(float focusX, float focusY);

        /** Two fingers took the touch: pending clicks and long presses of the list go. */
        void onPinchCandidate();

        /** The pinch is recognized: whether it starts (false leaves the touch to the list). */
        boolean onPinchBegin(float focusX, float focusY);

        /** {@code scale}: the fingers' distance over their distance when the pinch began. */
        void onPinch(float scale, float focusX, float focusY);

        /** The pinch ended: {@code velocity} of the scale's logarithm, per second. */
        void onPinchEnd(float velocity);

        /** A new touch came down: whether this touch is taken from the list (and dropped), a settling zoom ending now. */
        boolean onTouchDown();

        /** A touch this listener took is over (its last finger up, or cancelled). */
        void onTouchReleased();
    }

    private static final int IDLE = 0, CANDIDATE = 1, PINCHING = 2, DROPPING = 3;

    private final RecyclerView list;
    private final Callback callback;
    private final float touchSlop;
    private final float minSpan;

    private int state = IDLE;
    private int pointerA = -1, pointerB = -1;
    private float candidateSpan;
    private float startSpan;

    private static final int SAMPLES = 6;
    private final long[] sampleTimes = new long[SAMPLES];
    private final float[] sampleValues = new float[SAMPLES];
    private int sampleCount, sampleNext;

    public GridZoomGesture(@NonNull RecyclerView list, @NonNull Callback callback) {
        this.list = list;
        this.callback = callback;
        touchSlop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        minSpan = AndroidUtilities.dp(48);
    }

    /** Two fingers hold the touch: a pinch or one about to start. */
    public boolean isTracking() {
        return state == CANDIDATE || state == PINCHING;
    }

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                state = IDLE;
                if (callback.onTouchDown()) {
                    state = DROPPING;
                    return true;
                }
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (state == IDLE && e.getPointerCount() == 2) {
                    final float x = (e.getX(0) + e.getX(1)) / 2f, y = (e.getY(0) + e.getY(1)) / 2f;
                    if (callback.canStartPinch(x, y)) {
                        pointerA = e.getPointerId(0);
                        pointerB = e.getPointerId(1);
                        candidateSpan = span(e, 0, 1);
                        state = CANDIDATE;
                        disallowParentIntercept();
                        callback.onPinchCandidate();
                        return true;
                    }
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                state = IDLE;
                return false;
        }
        return false;
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        if (state == CANDIDATE || state == PINCHING) {
            // a list may let its parents intercept again as it handles an event (RecyclerListView does on every
            // one): asked again before the next reaches them
            disallowParentIntercept();
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                if (state != CANDIDATE && state != PINCHING) {
                    return;
                }
                final int a = e.findPointerIndex(pointerA), b = e.findPointerIndex(pointerB);
                if (a < 0 || b < 0) {
                    end();
                    return;
                }
                final float span = span(e, a, b);
                final float x = (e.getX(a) + e.getX(b)) / 2f, y = (e.getY(a) + e.getY(b)) / 2f;
                if (state == CANDIDATE) {
                    final float threshold = Math.max(touchSlop, candidateSpan * 0.04f);
                    if (Math.abs(span - candidateSpan) > threshold && !begin(span, x, y)) {
                        state = DROPPING;
                    }
                    return;
                }
                final float scale = Math.max(span, minSpan) / startSpan;
                addSample((float) Math.log(scale));
                callback.onPinch(scale, x, y);
                break;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                final int id = e.getPointerId(e.getActionIndex());
                if (id == pointerA || id == pointerB) {
                    end();
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                end();
                callback.onTouchReleased();
                break;
        }
    }

    private void end() {
        if (state == CANDIDATE) {
            state = DROPPING;
            return;
        }
        if (state != PINCHING) {
            return;
        }
        // the rest of the touch (a finger still down) stays with this listener, which does nothing with it
        state = DROPPING;
        pointerA = pointerB = -1;
        callback.onPinchEnd(velocity());
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
    }

    private void disallowParentIntercept() {
        final ViewParent parent = list.getParent();
        if (parent != null) {
            parent.requestDisallowInterceptTouchEvent(true);
        }
    }

    private boolean begin(float span, float x, float y) {
        if (!callback.onPinchBegin(x, y)) {
            state = IDLE;
            return false;
        }
        state = PINCHING;
        startSpan = Math.max(span, minSpan);
        sampleCount = 0;
        sampleNext = 0;
        addSample(0f);
        return true;
    }

    /** Drops a pinch without ending it (its owner ends the zoom itself): the rest of the touch is dropped. */
    public void reset() {
        if (state == PINCHING) {
            state = DROPPING;
            pointerA = pointerB = -1;
        }
    }

    private float span(MotionEvent e, int a, int b) {
        return (float) Math.hypot(e.getX(a) - e.getX(b), e.getY(a) - e.getY(b));
    }

    private void addSample(float value) {
        sampleTimes[sampleNext] = System.nanoTime();
        sampleValues[sampleNext] = value;
        sampleNext = (sampleNext + 1) % SAMPLES;
        sampleCount = Math.min(SAMPLES, sampleCount + 1);
    }

    /** Of the log scale, per second: over the last samples back to ~80 ms. */
    private float velocity() {
        if (sampleCount < 2) {
            return 0f;
        }
        final int last = (sampleNext - 1 + SAMPLES) % SAMPLES;
        final long now = sampleTimes[last];
        int oldest = last;
        for (int i = 1; i < sampleCount; i++) {
            final int index = (last - i + SAMPLES) % SAMPLES;
            if (now - sampleTimes[index] > 100_000_000L) {
                break;
            }
            oldest = index;
        }
        final long dt = now - sampleTimes[oldest];
        if (dt < 8_000_000L || System.nanoTime() - now > 100_000_000L) {
            // no movement in the last moment before the lift: no fling
            return 0f;
        }
        return (sampleValues[last] - sampleValues[oldest]) / (dt / 1e9f);
    }
}
