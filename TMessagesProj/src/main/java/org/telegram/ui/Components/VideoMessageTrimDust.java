package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;

import java.util.Arrays;

/**
 * The preview strip's trimmed ends turn to dust as a handle cuts across them: every
 * 1.5 dp grain breaks off 0.012–0.09 s after the kept block's rounded end passes over it and blows up and outwards
 * (the start's dust left, the end's right), shrinking and fading over ~0.85 s. Moved back, the block takes in what
 * hasn't broken off yet; three cuts are remembered per column and end.
 */
public class VideoMessageTrimDust {

    private static final float LIFETIME = 0.85f;
    private static final float SETTLED = LIFETIME * 1.3f + 0.1f;
    private static final int GENERATIONS = 3;
    private static final float NEVER = -1.0e7f;

    private final RectF rect = new RectF();
    private int columns, rows;
    private int[] colors;
    private float[] cutIn, cutOut; // [(end * columns + column) * GENERATIONS + generation]
    private final long epoch = SystemClock.uptimeMillis();
    private float[] verts;
    private int[] vcolors;
    private final Paint paint = new Paint();

    /** The strip's picture (its colours at grain resolution, {@code columns × rows}), lying at {@code rect}. */
    public void setPicture(Bitmap grains, RectF rect, float keptL, float keptR) {
        final int c = grains.getWidth(), r = grains.getHeight();
        final boolean same = this.rect.equals(rect) && c == columns && r == rows && cutIn != null;
        colors = new int[c * r];
        grains.getPixels(colors, 0, c, 0, 0, c, r);
        if (same) return;
        this.rect.set(rect);
        columns = c;
        rows = r;
        cutIn = new float[2 * columns * GENERATIONS];
        cutOut = new float[2 * columns * GENERATIONS];
        Arrays.fill(cutIn, NEVER);
        Arrays.fill(cutOut, -1f);
        update(keptL, keptR, -1000f);
    }

    private boolean homing;
    private float homeX, homeY, sweepStart = NEVER, sweepDur = 1f;

    /** Deleting: the whole strip breaks off from its left end to its right over {@code sweep} s, after {@code delay} s,
     *  and every grain is drawn into the trash (see {@link #setHome}). */
    public void sweepIntoHome(float delay, float sweep) {
        sweepIntoHome(delay, sweep, rect.left, rect.right);
    }

    private float sweepFrom, sweepTo;

    /** As above, the break-off running from {@code fromX} to {@code toX} (the part of the strip still there). */
    public void sweepIntoHome(float delay, float sweep, float fromX, float toX) {
        if (cutIn == null) return;
        sweepFrom = Math.max(rect.left, fromX);
        sweepTo = Math.max(sweepFrom + 1f, Math.min(rect.right, toX));
        homing = true;
        sweepStart = now() + delay;
        sweepDur = Math.max(0.01f, sweep);
        Arrays.fill(cutIn, NEVER);
        Arrays.fill(cutOut, -1f);
        for (int column = 0; column < columns; column++) {
            final float x = rect.left + (column + 0.5f) * rect.width() / columns;
            cutIn[column * GENERATIONS] = sweepStart + sweepDur * Math.max(0f, Math.min(1f, (x - sweepFrom) / (sweepTo - sweepFrom)));
        }
    }

    public void setHome(float x, float y) {
        homeX = x;
        homeY = y;
    }

    /** Where the sweep has got to (x in the strip's coordinates): right of it the strip is still whole. */
    public float sweepFront() {
        if (!homing) return rect.left;
        final float k = Math.max(0f, Math.min(1f, (now() - sweepStart) / sweepDur));
        return sweepFrom + (sweepTo - sweepFrom) * k;
    }

    public boolean isSweeping() {
        return homing && now() < sweepStart + sweepDur + SETTLED;
    }

    /** The strip's mean tone (opaque), or {@code fallback} before the picture is in. */
    public int averageColor(int fallback) {
        if (colors == null || colors.length == 0) return fallback;
        long r = 0, g = 0, b = 0, n = 0;
        for (int c : colors) {
            if ((c >>> 24) < 128) continue;
            r += (c >> 16) & 0xFF; g += (c >> 8) & 0xFF; b += c & 0xFF; n++;
        }
        if (n == 0) return fallback;
        return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    public boolean hasPicture() {
        return colors != null;
    }

    /** Fine dust for trimming (about 2 px grains), breaking off right at the strip's smooth edge. */
    public static float fineGrain() {
        return Math.max(2f, AndroidUtilities.density * 0.75f);
    }

    private float cornerRadius = -1f;

    /** The strip's end-cap radius (as its clip), so the grains of the corners break off as that rounded edge passes. */
    public void setCornerRadius(float r) {
        cornerRadius = r;
    }

    public static int grainColumns(float width) {
        return Math.max(1, Math.round(width / (AndroidUtilities.density * 1.5f)));
    }

    /** The part kept now (x in the strip's coordinates); true if something was cut. */
    public boolean setKept(float keptL, float keptR) {
        if (cutIn == null) return false;
        return update(keptL, keptR, now());
    }

    private float now() {
        return (SystemClock.uptimeMillis() - epoch) / 1000f;
    }

    private boolean update(float keptL, float keptR, float now) {
        boolean cutting = false;
        for (int end = 0; end < 2; end++) {
            for (int column = 0; column < columns; column++) {
                final float x = rect.left + (column + 0.5f) * rect.width() / columns;
                final boolean out = end == 0 ? x < keptL : x > keptR;
                final int index = (end * columns + column) * GENERATIONS;
                final boolean isCut = cutIn[index] > NEVER && cutOut[index] < 0f;
                if (out && !isCut) {
                    for (int older = GENERATIONS - 1; older > 0; older--) {
                        cutIn[index + older] = cutIn[index + older - 1];
                        cutOut[index + older] = cutOut[index + older - 1];
                    }
                    cutIn[index] = now;
                    cutOut[index] = -1f;
                    cutting = true;
                } else if (!out && isCut) {
                    cutOut[index] = now;
                }
            }
        }
        return cutting;
    }

    public boolean isFlying() {
        if (cutIn == null) return false;
        final float now = now();
        for (float t : cutIn) if (t > NEVER && now - t < SETTLED) return true;
        return false;
    }

    private static int hash(int x) {
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        x *= 0x846ca68b;
        x ^= x >>> 16;
        return x;
    }

    private static float random(int grain, int salt) {
        return (hash(grain * 0x9e3779b9 + salt) >>> 8) * (1f / 16777216f);
    }

    /** Draws the grains, {@code dx, dy} mapping the strip's coordinates into this canvas. */
    public void draw(Canvas canvas, float dx, float dy, float alpha) {
        if (cutIn == null || colors == null) return;
        final float time = now();
        final float pt = AndroidUtilities.density;
        final float cell = rect.width() / columns;
        final float radius = cornerRadius >= 0f ? Math.min(cornerRadius, rect.height() / 2f) : rect.height() / 2f;
        final int grains = columns * rows;
        int n = 0;
        final boolean mesh = Build.VERSION.SDK_INT >= 29 || !canvas.isHardwareAccelerated();
        for (int slot = 0; slot < 2 * GENERATIONS; slot++) {
            final int end = slot / GENERATIONS, generation = slot % GENERATIONS;
            for (int grain = 0; grain < grains; grain++) {
                final int cx = grain % columns, cy = grain / columns;
                final float p0x = rect.left + (cx + 0.5f) * cell;
                final float p0y = rect.top + (cy + 0.5f) / rows * rect.height();
                final float ddy = Math.max(0f, Math.abs(p0y - (rect.top + rect.height() / 2f)) - (rect.height() / 2f - radius));
                final float inset = radius - (float) Math.sqrt(Math.max(radius * radius - ddy * ddy, 0f));
                final float along = p0x + (end == 0 ? -inset : inset);
                final int column = (int) Math.max(0, Math.min(columns - 1, Math.floor((along - rect.left) / cell)));
                final int ci = (end * columns + column) * GENERATIONS + generation;
                final float cutT = cutIn[ci];
                if (cutT < -1.0e6f) continue;
                final int color = colors[grain];
                if ((color >>> 24) < 3) continue;
                final int seed = grain * (int) 2654435761L ^ Float.floatToIntBits(cutT);
                final float r1 = random(seed, 1), r2 = random(seed, 2), r3 = random(seed, 3), r4 = random(seed, 4), r5 = random(seed, 5), r6 = random(seed, 6);
                final float breakTime = cutT + 0.012f + 0.08f * r1;
                final float back = cutOut[ci];
                if (back >= 0f && breakTime > back) continue;
                final float age = time - breakTime;
                float px, py, size, a;
                if (homing) {
                    if (time < cutT) continue; // still part of the whole strip
                    final float life = 0.34f + 0.16f * r2;
                    final float e = Math.max(0f, age) / life;
                    if (e >= 1f) continue;
                    final float u = e * e;
                    final float lift = (14f + 26f * r3) * pt;
                    final float mx = p0x + (homeX - p0x) * (0.35f + 0.3f * r4), my = Math.min(p0y, homeY) - lift;
                    final float iu = 1f - u;
                    px = iu * iu * p0x + 2f * iu * u * mx + u * u * homeX + (r5 - 0.5f) * 4f * pt * (1f - u);
                    py = iu * iu * p0y + 2f * iu * u * my + u * u * homeY + (r6 - 0.5f) * 4f * pt * (1f - u);
                    size = cell * (1.05f - 0.55f * e) * (r1 > 0.93f ? 1.5f : 1f);
                    a = e < 0.8f ? 1f : (1f - e) / 0.2f;
                } else if (age < 0f) {
                    px = p0x;
                    py = p0y;
                    size = cell + 1f;
                    a = 1f;
                } else {
                    final float life = LIFETIME * (0.7f + 0.6f * r2);
                    final float e = age / life;
                    if (e >= 1f) continue;
                    final float side = end == 0 ? -1f : 1f;
                    final float vx = side * (4f + 30f * r3) * pt, vy = -(12f + 40f * r4) * pt;
                    final float lx = side * (24f + 46f * r5) * pt, ly = -(40f + 70f * r6) * pt;
                    final float sx = (float) Math.sin(age * 7f + r5 * 6.283f) * 6f * e * pt;
                    final float sy = (float) Math.cos(age * 5f + r6 * 6.283f) * 6f * e * pt;
                    px = p0x + vx * age + 0.5f * lx * age * age + sx;
                    py = p0y + vy * age + 0.5f * ly * age * age + sy;
                    size = cell * (1.05f + (0.35f - 1.05f) * e) * (r1 > 0.93f ? 1.6f : 1f);
                    final float f = Math.max(0f, Math.min(1f, (e - 0.4f) / 0.6f));
                    a = 1f - f * f * (3f - 2f * f);
                }
                final int ca = (int) ((color >>> 24) * a * alpha);
                if (ca <= 0) continue;
                final int c = (ca << 24) | (color & 0xFFFFFF);
                if (!mesh) {
                    paint.setColor(c);
                    canvas.drawRect(px + dx - size / 2f, py + dy - size / 2f, px + dx + size / 2f, py + dy + size / 2f, paint);
                    continue;
                }
                if (verts == null || verts.length < (n + 1) * 12) {
                    final int cap = Math.max(4096, (n + 1) * 2);
                    final float[] nv = new float[cap * 12];
                    final int[] nc = new int[cap * 6];
                    if (verts != null) {
                        System.arraycopy(verts, 0, nv, 0, n * 12);
                        System.arraycopy(vcolors, 0, nc, 0, n * 6);
                    }
                    verts = nv;
                    vcolors = nc;
                }
                final float l = px + dx - size / 2f, t = py + dy - size / 2f, r = l + size, b = t + size;
                final int v = n * 12;
                verts[v] = l; verts[v + 1] = t; verts[v + 2] = r; verts[v + 3] = t; verts[v + 4] = l; verts[v + 5] = b;
                verts[v + 6] = r; verts[v + 7] = t; verts[v + 8] = l; verts[v + 9] = b; verts[v + 10] = r; verts[v + 11] = b;
                final int k = n * 6;
                for (int i = 0; i < 6; i++) vcolors[k + i] = c;
                n++;
            }
        }
        if (mesh && n > 0) {
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n * 12, verts, 0, null, 0, vcolors, 0, null, 0, 0, paint);
        }
    }
}
