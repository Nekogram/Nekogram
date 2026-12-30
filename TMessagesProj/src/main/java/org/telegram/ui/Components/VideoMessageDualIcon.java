package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

/**
 * The Dual island: Telegram Android's dual-camera glyph (media_dual_camera2). On, the island fills blue
 * and the glyph is white; the dot stands in the corner the PiP is in, and flies round to another one when it moves.
 */
public class VideoMessageDualIcon extends Drawable {

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path(), gap = new Path(), broken = new Path();
    private float brokenAngle = Float.NaN, brokenCx, brokenCy;
    private int idleColor = 0xFF404040, activeColor = 0xFF2C9BF0;
    private float activeK, activeFrom, activeTo;
    private long activeStart;
    private float angle = -45f, angleFrom = -45f, angleTo = -45f; // the PiP's corner, degrees (−45: top right)
    private long angleStart;
    private float islandRadius;
    private final RectF rect = new RectF();

    public VideoMessageDualIcon() {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(AndroidUtilities.dpf2(1.66f));
    }

    public void setColors(int idle, int active) {
        idleColor = idle;
        activeColor = active;
        invalidateSelf();
    }

    /** The island's radius: when on, the glyph fills it blue. */
    public void setIslandRadius(float radius) {
        islandRadius = radius;
    }

    public void setActive(boolean active) {
        activeFrom = activeK;
        activeTo = active ? 1f : 0f;
        activeStart = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    public void setCorner(int corner) {
        // 0 top right, 1 bottom right, 2 bottom left, 3 top left; the shorter way round, clockwise for opposite
        final float target = -45f + 90f * corner;
        float delta = ((target - angle) % 360f + 540f) % 360f - 180f;
        if (Math.abs(Math.abs(delta) - 180f) < 1f) delta = 180f;
        angleFrom = angle;
        angleTo = angle + delta;
        angleStart = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        boolean running = false;
        final float ta = Math.min(1f, (now - activeStart) / 220f);
        activeK = activeFrom + (activeTo - activeFrom) * CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(ta);
        if (ta < 1f) running = true;
        final float tg = Math.min(1f, (now - angleStart) / 420f);
        angle = angleFrom + (angleTo - angleFrom) * CubicBezierInterpolator.EASE_OUT_BACK.getInterpolation(tg);
        if (tg < 1f) running = true;

        final float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
        if (activeK > 0 && islandRadius > 0) {
            fill.setColor(activeColor);
            fill.setAlpha((int) (255 * activeK));
            canvas.drawCircle(cx, cy, islandRadius, fill);
        }
        final int color = ColorUtils.blendARGB(idleColor, 0xFFFFFFFF, activeK);
        // Telegram Android's media_dual_camera2 (72-unit, 24 dp box): a phone's outline, broken round a filled dot in
        // its corner — the dot in the corner the PiP is in
        final float s = AndroidUtilities.dpf2(22) / 72f;
        final double rad = Math.toRadians(angle);
        final float px = cx + (float) (Math.cos(rad) * Math.sqrt(2.0)) * 12.5f * s;
        final float py = cy + (float) (Math.sin(rad) * Math.sqrt(2.0)) * 17.5f * s;
        // the outline with the gap cut out as one path, not erased in an offscreen layer: rebuilt only while the dot moves
        if (angle != brokenAngle || cx != brokenCx || cy != brokenCy) {
            brokenAngle = angle;
            brokenCx = cx;
            brokenCy = cy;
            stroke.setStrokeWidth(4.8f * s);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            rect.set(cx - 16.5f * s, cy - 25.5f * s, cx + 16.5f * s, cy + 25.5f * s);
            outline.rewind();
            outline.addRoundRect(rect, 6f * s, 6f * s, Path.Direction.CW);
            stroke.getFillPath(outline, broken);
            gap.rewind();
            gap.addCircle(px, py, 16.3f * s, Path.Direction.CW);
            broken.op(gap, Path.Op.DIFFERENCE);
        }
        fill.setColor(color);
        fill.setAlpha(255);
        canvas.drawPath(broken, fill);
        canvas.drawCircle(px, py, 11f * s, fill);
        if (running) invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() {
        return AndroidUtilities.dp(30);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(30);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
