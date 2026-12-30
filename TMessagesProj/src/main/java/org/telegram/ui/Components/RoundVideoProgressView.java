package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.widget.FrameLayout;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

/** Draws the round-video recording progress: an arc under the circle, concentric with it, filling left → right. */
public final class RoundVideoProgressView extends FrameLayout {
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG) {
        @Override
        public void setAlpha(int alpha) {
            super.setAlpha(alpha);
            backgroundPaint.setAlpha(Math.round(alpha * 0.20f));
            invalidate();
        }
    };
    private final RectF arcBounds = new RectF();

    private float progress;

    private float arcInset;
    private float arcReveal = 1f;
    private final Paint arcShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public RoundVideoProgressView(Context context) {
        super(context);
        configureStroke(backgroundPaint, 0.20f);
        configureStroke(progressPaint, 1f);
        arcShadowPaint.setStyle(Paint.Style.STROKE);
        arcShadowPaint.setStrokeCap(Paint.Cap.ROUND);
        arcShadowPaint.setStrokeWidth(AndroidUtilities.dp(4) + AndroidUtilities.dpf2(1.5f));
        setWillNotDraw(false);
    }

    private float flashK;
    private boolean day;

    /** Day: no shade under the arc, its track a little stronger instead. */
    public void setDayTheme(boolean day) {
        if (this.day == day) return;
        this.day = day;
        invalidate();
    }

    /** The front light's white behind it (0 … 1): the arc turns black on a black-alpha track. */
    public void setFlashK(float k) {
        if (flashK == k) return;
        flashK = k;
        final int c = ColorUtils.blendARGB(Color.WHITE, Color.BLACK, k);
        progressPaint.setColor(Color.argb(progressPaint.getAlpha(), Color.red(c), Color.green(c), Color.blue(c)));
        backgroundPaint.setColor(Color.argb(backgroundPaint.getAlpha(), Color.red(c), Color.green(c), Color.blue(c)));
        invalidate();
    }

    /** Returns the paint controlling the whole arc's opacity. */
    public Paint getPaint() {
        return progressPaint;
    }

    /** {@code inset}: the circle's inset in this view. */
    public void setArcInset(float inset) {
        arcInset = inset;
        invalidate();
    }

    private float[] shapeRadii;
    private final Path arcPath = new Path();
    private final PathMeasure arcMeasure = new PathMeasure();
    private final Path arcSeg = new Path();

    /** The recorder's shape (radii as RoundVideoShapes, null: the circle): the arc runs along its bottom edge, the same
     *  gap under it, springing with it. */
    public void setShapeRadii(float[] radii) {
        shapeRadii = radii;
        invalidate();
    }

    private static float radiusAt(float[] radii, float deg) {
        final int n = radii.length;
        float f = (float) (((deg % 360f) + 360f) % 360f / 360f * n);
        final int i0 = (int) f % n, i1 = (i0 + 1) % n;
        f -= (int) f;
        return radii[i0] + (radii[i1] - radii[i0]) * f;
    }

    private float arcFade = 1f;

    /** 0..1: the arc's opacity (it goes when the recording stops, comes back on resume). */
    public void setArcFade(float fade) {
        if (arcFade == fade) return;
        arcFade = fade;
        invalidate();
    }

    /** 0..1: the arc draws out from its middle to its ends (on open). */
    public void setArcReveal(float reveal) {
        if (arcReveal == reveal) return;
        arcReveal = reveal;
        invalidate();
    }

    /** Sets normalized recorded progress. */
    public void setProgress(float progress) {
        float value = clamp(progress, 0f, 1f);
        if (this.progress == value) return;
        this.progress = value;
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (arcFade <= 0.004f) return;
        if (arcFade < 1f) {
            final int sc = canvas.saveLayerAlpha(0, getHeight() / 2f, getWidth(), getHeight(), Math.round(255 * arcFade));
            drawArc(canvas);
            canvas.restoreToCount(sc);
        } else {
            drawArc(canvas);
        }
    }

    /** The same arc along the shape's bottom: points at the shape's radius + the gap, from right to left (as the arc). */
    private void drawShapeArc(Canvas canvas, float[] radii, float cx, float cy, float circleR, float span, float shown) {
        final float gap = AndroidUtilities.dp(20) + AndroidUtilities.dp(2);
        final float from = 90f + span / 2f, to = 90f - span / 2f;
        arcPath.rewind();
        final int steps = 48;
        for (int k = 0; k <= steps; k++) {
            final float deg = from + (to - from) * k / steps;
            final double a = Math.toRadians(deg);
            final float rr = radiusAt(radii, deg) * circleR + gap;
            final float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr;
            if (k == 0) arcPath.moveTo(x, y); else arcPath.lineTo(x, y);
        }
        arcMeasure.setPath(arcPath, false);
        final float len = arcMeasure.getLength();
        final float k0 = 0.5f - 0.5f * shown / span, k1 = 0.5f + 0.5f * shown / span;
        final int a = progressPaint.getAlpha();
        arcSeg.rewind();
        arcMeasure.getSegment(len * k0, len * k1, arcSeg, true);
        arcShadowPaint.setColor(Color.BLACK);
        arcShadowPaint.setAlpha(day ? 0 : Math.round(a * 0.06f));
        canvas.drawPath(arcSeg, arcShadowPaint);
        backgroundPaint.setAlpha(Math.round(a * ((day ? 0.30f : 0.25f) - 0.10f * flashK)));
        canvas.drawPath(arcSeg, backgroundPaint);
        final float filledEnd = Math.min(k1, Math.max(k0, progress));
        if (filledEnd > k0) {
            arcSeg.rewind();
            arcMeasure.getSegment(len * k0, len * filledEnd, arcSeg, true);
            canvas.drawPath(arcSeg, progressPaint);
        }
    }

    /** The bottom arc: 20 dp under the circle's edge, 120 dp long. */
    private void drawArc(Canvas canvas) {
        final float cx = getWidth() / 2f, cy = getHeight() / 2f;
        final float circleR = Math.min(getWidth(), getHeight()) / 2f - arcInset;
        final float r = circleR + AndroidUtilities.dp(20) + AndroidUtilities.dp(2);
        final float span = (float) Math.toDegrees(AndroidUtilities.dp(120) / r);
        final float shown = span * Math.max(0f, Math.min(1f, arcReveal));
        if (shown <= 0.01f) return;
        final float[] radii = shapeRadii;
        if (radii != null) {
            drawShapeArc(canvas, radii, cx, cy, circleR, span, shown);
            return;
        }
        arcBounds.set(cx - r, cy - r, cx + r, cy + r);
        final int a = progressPaint.getAlpha();
        // a hairline of shade so the white arc reads over a light backdrop too
        arcShadowPaint.setColor(Color.BLACK);
        arcShadowPaint.setAlpha(day ? 0 : Math.round(a * 0.06f));
        canvas.drawArc(arcBounds, 90f + shown / 2f, -shown, false, arcShadowPaint);
        backgroundPaint.setAlpha(Math.round(a * ((day ? 0.30f : 0.25f) - 0.10f * flashK)));
        canvas.drawArc(arcBounds, 90f + shown / 2f, -shown, false, backgroundPaint);
        final float filled = span * progress;
        final float start = 90f + span / 2f;
        // clipped to the revealed middle part
        final float lo = 90f - shown / 2f, hi = 90f + shown / 2f;
        final float from = Math.min(hi, start), to = Math.max(lo, start - filled);
        if (from - to > 0.01f) {
            canvas.drawArc(arcBounds, from, -(from - to), false, progressPaint);
        }
    }

    private static void configureStroke(Paint paint, float alpha) {
        paint.setColor(Color.WHITE);
        paint.setAlpha(Math.round(255f * alpha));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(AndroidUtilities.dp(4));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
