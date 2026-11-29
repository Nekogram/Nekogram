package org.telegram.ui.Components.voip;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

import org.telegram.ui.Components.CubicBezierInterpolator;

/** The Live Captions menu icon (24 × 24, the menu icons' line style): a caption frame with two rows of text, struck
 *  through while captions are off. Toggling draws / erases the strike, the text rows retype, the frame gives a nudge. */
public class LiveCaptionsDrawable extends Drawable {

    private static final float[][] ROWS = { // x0, x1, y in the 24-unit box: two rows of "words"
        {7f, 9.5f, 10.25f}, {12f, 17f, 10.25f},
        {7f, 13f, 13.75f}, {15.5f, 17f, 13.75f},
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF();
    private float progress; // 0: struck through (off), 1: on
    private boolean on;
    private ValueAnimator animator;
    private int alpha = 255;

    public LiveCaptionsDrawable(boolean on) {
        this.on = on;
        progress = on ? 1f : 0f;
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        clearPaint.setStyle(Paint.Style.STROKE);
        clearPaint.setStrokeCap(Paint.Cap.ROUND);
        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    public void setOn(boolean on, boolean animated) {
        if (this.on == on && (animator != null || progress == (on ? 1f : 0f))) return;
        this.on = on;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!animated) {
            progress = on ? 1f : 0f;
            invalidateSelf();
            return;
        }
        animator = ValueAnimator.ofFloat(progress, on ? 1f : 0f);
        animator.setDuration(on ? 420 : 340);
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidateSelf();
        });
        animator.start();
    }

    public boolean isOn() {
        return on;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final float s = Math.min(b.width(), b.height()) / 24f;
        final float strokeWidth = dp(1.33f);
        paint.setStrokeWidth(strokeWidth);
        paint.setAlpha(alpha);
        clearPaint.setStrokeWidth(strokeWidth * 1.5f);

        final int save = canvas.saveLayerAlpha(b.left, b.top, b.right, b.bottom, 255);
        canvas.translate(b.centerX() - 12f * s, b.centerY() - 12f * s);

        // a nudge mid-toggle: the frame shrinks a little and comes back
        final float t = on ? progress : 1f - progress;
        final float nudge = 1f - .1f * (float) Math.sin(Math.PI * t) * (t < 1f && t > 0f ? 1f : 0f);
        canvas.save();
        canvas.scale(nudge, nudge, 12f * s, 12f * s);
        frame.set(3.5f * s, 5.5f * s, 20.5f * s, 18.5f * s);
        canvas.drawRoundRect(frame, 3.5f * s, 3.5f * s, paint);
        // the rows retype left to right when captions turn on
        for (int i = 0; i < ROWS.length; i++) {
            final float[] r = ROWS[i];
            float k = 1f;
            if (on && progress < 1f) {
                k = Math.max(0f, Math.min(1f, (progress - i * .12f) / .5f));
            }
            if (k <= 0f) continue;
            final float x1 = r[0] + (r[1] - r[0]) * k;
            canvas.drawLine(r[0] * s, r[2] * s, x1 * s, r[2] * s, paint);
        }
        canvas.restore();

        // the strike: drawn from the top left as captions turn off, with a gap cut along its side
        final float strike = 1f - progress;
        if (strike > 0f) {
            final float x0 = 3.75f * s, y0 = 3.75f * s, len = 16.5f * s;
            final float x1 = x0 + len * strike, y1 = y0 + len * strike;
            final float gap = strokeWidth * .8f;
            canvas.drawLine(x0 + gap, y0 - gap, x1 + gap, y1 - gap, clearPaint);
            canvas.drawLine(x0, y0, x1, y1, paint);
        }
        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return dp(24);
    }

    @Override
    public int getIntrinsicHeight() {
        return dp(24);
    }
}
