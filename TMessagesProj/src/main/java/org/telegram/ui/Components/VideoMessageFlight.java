package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;

import org.telegram.messenger.AndroidUtilities;

/**
 * The sent circle's way into the chat: one throw — it rises and
 * swoops along an arc down into the bubble, only shrinking on the way, stretched along its speed and leaning into the
 * turn, lifted on a soft shadow — and settles with its momentum (a spring along the arc: response 0.5 s, damping 0.74,
 * ~3 % past and back).
 */
public final class VideoMessageFlight {

    private static final float RESPONSE = 0.5f, DAMPING = 0.74f;
    private static final long DURATION_MS = 640;

    private VideoMessageFlight() {
    }

    /**
     * @param view   what flies (its pivot is put at the circle's centre)
     * @param pivotX the circle's centre in the view's own coordinates
     * @param dx     from the circle's centre to the bubble's, px (screen)
     * @param scale  the bubble's size / the circle's
     */
    public static ValueAnimator create(View view, float pivotX, float pivotY, float dx, float dy, float scale) {
        view.setPivotX(pivotX);
        view.setPivotY(pivotY);
        final float baseTx = view.getTranslationX(), baseTy = view.getTranslationY();
        final float distance = Math.max(1f, (float) Math.hypot(dx, dy));
        // up first and on towards it, then down into it: the control point a third of the way across, above the start
        final float cxp = dx * 0.35f, cyp = Math.min(0f, dy) - distance * 0.14f;
        final float referenceSpeed = distance / 0.3f;
        final float baseZ = view.getTranslationZ();
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(DURATION_MS);
        a.setInterpolator(new LinearInterpolator());
        final float[] prev = new float[3]; // t, x, y
        prev[0] = -1;
        a.addUpdateListener(an -> {
            final float t = an.getAnimatedFraction() * DURATION_MS / 1000f;
            final float u = an.getAnimatedFraction() >= 1f ? 1f : VideoMessageGenieView.spring(t, RESPONSE, DAMPING);
            final float v = 1f - u;
            final float x = 2f * u * v * cxp + u * u * dx;
            final float y = 2f * u * v * cyp + u * u * dy;
            float vx = 0, vy = 0;
            if (prev[0] >= 0 && t > prev[0]) {
                vx = (x - prev[1]) / (t - prev[0]);
                vy = (y - prev[2]) / (t - prev[0]);
            }
            prev[0] = t; prev[1] = x; prev[2] = y;
            final float speed = (float) Math.hypot(vx, vy);
            final float pace = Math.min(speed / referenceSpeed, 1f);
            final float size = 1f + (scale - 1f) * u;
            // stretched along the way it goes (axis-aligned approximation of R(a)·S(s, 1/s)·R(-a))
            final float stretch = 1f + 0.1f * pace;
            final float angle = (float) Math.atan2(vy, vx);
            final float c2 = (float) (Math.cos(angle) * Math.cos(angle)), s2 = 1f - c2;
            final float sx = stretch * c2 + s2 / stretch, sy = stretch * s2 + c2 / stretch;
            final float lean = Math.max(-1f, Math.min(1f, vx / referenceSpeed)) * 0.12f;
            view.setTranslationX(baseTx + x);
            view.setTranslationY(baseTy + y);
            view.setScaleX(size * (speed > 0 ? sx : 1f));
            view.setScaleY(size * (speed > 0 ? sy : 1f));
            view.setRotation((float) Math.toDegrees(lean));
            // lifted off the screen on the way, set down as it lands
            final float lift = (float) Math.sin(Math.PI * Math.max(0f, Math.min(1f, u)));
            view.setTranslationZ(baseZ + AndroidUtilities.dp(14) * lift);
        });
        return a;
    }
}
