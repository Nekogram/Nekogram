package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;

/**
 * The video record button's halo: two soft blobs (#0A84FF at 20 %) around the 90 dp circle, one turned upside down, slowly turning against each other (7 s and 9 s a turn), breathing
 * (+6 % scale, 0.9 s each way, ease-in-out) and swelling with the voice (+12 % at full level). Paths from Figma, in pt.
 */
public class VideoMessageHalo {

    public static final int COLOR = 0xFF0A84FF;

    private final Path[] blobs = new Path[2];
    private final RectF[] bounds = new RectF[2];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final long startMs = SystemClock.uptimeMillis();
    private float level, levelVelocity;
    private long lastMs;

    public VideoMessageHalo() {
        blobs[0] = new Path();
        Path p = blobs[0];
        p.moveTo(87.7976f, 11.4416f);
        p.cubicTo(96.9988f, 20.3084f, 100.844f, 34.3302f, 102.149f, 47.9396f);
        p.cubicTo(103.453f, 61.549f, 102.08f, 74.6773f, 96.0375f, 84.85f);
        p.cubicTo(89.9262f, 95.0228f, 79.077f, 102.309f, 67.4038f, 106.02f);
        p.cubicTo(55.6619f, 109.732f, 43.1647f, 109.938f, 31.7661f, 106.158f);
        p.cubicTo(20.2989f, 102.446f, 9.99898f, 94.7478f, 4.64304f, 84.5751f);
        p.cubicTo(-0.644246f, 74.4024f, -0.918907f, 61.824f, 1.34707f, 49.7955f);
        p.cubicTo(3.61305f, 37.7669f, 8.41967f, 26.2883f, 16.8656f, 17.284f);
        p.cubicTo(25.3115f, 8.27983f, 37.4654f, 1.75005f, 50.7866f, 0.306629f);
        p.cubicTo(64.0391f, -1.1368f, 78.5963f, 2.50613f, 87.7976f, 11.4416f);
        p.close();
        blobs[1] = new Path();
        p = blobs[1];
        p.moveTo(82.4463f, 12.9378f);
        p.cubicTo(92.1931f, 20.7955f, 99.7248f, 31.5682f, 101.37f, 43.1014f);
        p.cubicTo(102.953f, 54.6345f, 98.6489f, 66.8647f, 92.5096f, 78.5245f);
        p.cubicTo(86.3703f, 90.121f, 78.3956f, 101.211f, 67.7627f, 105.203f);
        p.cubicTo(57.0664f, 109.258f, 43.7752f, 106.28f, 31.56f, 101.274f);
        p.cubicTo(19.408f, 96.3312f, 8.39532f, 89.3606f, 3.45859f, 79.5384f);
        p.cubicTo(-1.47814f, 69.7163f, -0.338896f, 56.9791f, 2.00289f, 44.6222f);
        p.cubicTo(4.40796f, 32.2653f, 8.01557f, 20.352f, 15.9903f, 12.1774f);
        p.cubicTo(23.965f, 4.06618f, 36.3701f, -0.242897f, 48.5221f, 0.0105778f);
        p.cubicTo(60.7373f, 0.264053f, 72.6994f, 5.14345f, 82.4463f, 12.9378f);
        p.close();
        // layer bounds: 102.6 × 108.9 and 101.7 × 107.1, anchored at their middles
        bounds[0] = new RectF(0, 0, 102.6f, 108.9f);
        bounds[1] = new RectF(0, 0, 101.7f, 107.1f);
        // in pixels, so the shape is rasterized at the size it is shown
        final Matrix density = new Matrix();
        density.setScale(AndroidUtilities.density, AndroidUtilities.density);
        for (int i = 0; i < 2; i++) {
            blobs[i].transform(density);
            density.mapRect(bounds[i]);
        }
    }

    /** The voice's loudness 0…1: the halo swells with it on a short critically damped spring (0.25 s). */
    public void setLevel(float target) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastMs == 0 ? 0.016f : Math.min(0.05f, (now - lastMs) / 1000f);
        lastMs = now;
        final float w = (float) (2 * Math.PI / 0.25f);
        // semi-implicit critically damped step
        final float x = Math.max(0f, Math.min(1f, target));
        levelVelocity += (w * w * (x - level) - 2 * w * levelVelocity) * dt;
        level += levelVelocity * dt;
    }

    /**
     * @param scale extra scale (the stop's shrink into the capsule: 1 → 0.3)
     * @param alpha 0…1
     */
    public void draw(Canvas canvas, float cx, float cy, float scale, float alpha, int color) {
        if (alpha <= 0) return;
        final float t = (SystemClock.uptimeMillis() - startMs) / 1000f;
        // breathing: ease-in-out up and down over 0.9 s each way, added on top
        final float phase = (t % 1.8f) / 0.9f;
        final float u = phase <= 1f ? phase : 2f - phase;
        final float breathe = 0.06f * (u * u * (3f - 2f * u));
        final float s = (1f + breathe + 0.12f * Math.max(0f, level)) * scale;
        paint.setColor(color);
        paint.setAlpha((int) (255 * 0.2f * alpha));
        for (int i = 0; i < 2; i++) {
            final float turn = (float) (360.0 * ((i == 0 ? t / 7.0 : -t / 9.0) % 1.0)) + (i == 0 ? 180f : 0f);
            matrix.reset();
            matrix.postTranslate(-bounds[i].width() / 2f, -bounds[i].height() / 2f);
            matrix.postRotate(turn);
            matrix.postScale(s, s);
            // the blobs sit 0.45 pt below the circle's middle
            matrix.postTranslate(cx, cy + 0.45f * s * AndroidUtilities.density);
            // the blob's own path under the canvas' matrix: the renderer keeps its rasterized shape across frames
            canvas.save();
            canvas.concat(matrix);
            canvas.drawPath(blobs[i], paint);
            canvas.restore();
        }
    }
}
