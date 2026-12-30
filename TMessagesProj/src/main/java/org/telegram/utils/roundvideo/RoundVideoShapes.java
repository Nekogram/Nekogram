package org.telegram.utils.roundvideo;

import android.graphics.Path;

import java.util.Arrays;

/**
 * Mask shapes of a video message as polar radius tables around the centre, one radius per ray, the same rays for
 * every shape, so any weighted mix of the tables is a valid outline: that is how one shape morphs into another.
 * Angle 0 points right, y goes down. The shapes are built as on iOS: the parametric heart from its centre of area,
 * inflated towards a circle and smoothed; a hexagon on a corner with corners rounded by arcs of 0.3; the superellipse
 * |x|^3.5 + |y|^3.5 = 1. Each is fitted inside the circle of the message (largest radius 1), the heart with a margin.
 */
public final class RoundVideoShapes {

    public static final int CIRCLE = 0;
    public static final int HEART = 1;
    public static final int HEXAGON = 2;
    public static final int SQUIRCLE = 3;
    public static final int COUNT = 4;

    public static final int SAMPLES = 512;

    private static final float[] COS = new float[SAMPLES];
    private static final float[] SIN = new float[SAMPLES];
    /** Radii in units of the circle's radius. */
    private static final float[][] PROFILES = new float[COUNT][];

    static {
        for (int i = 0; i < SAMPLES; i++) {
            final double a = angle(i);
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
        for (int shape = 0; shape < COUNT; shape++) {
            PROFILES[shape] = make(shape);
        }
    }

    private RoundVideoShapes() {
    }

    public static float cos(int i) {
        return COS[i];
    }

    public static float sin(int i) {
        return SIN[i];
    }

    /** Radii of {@code shape} in units of the circle's radius; shared, must not be changed. */
    public static float[] profile(int shape) {
        return PROFILES[shape];
    }

    /** Radius of {@code shape} at ray {@code i} in units of the side of its square (the circle's is 0.5). */
    public static float radius(int shape, int i) {
        return PROFILES[shape][i] * 0.5f;
    }

    /** Radius of the weighted mix of the shapes at ray {@code i}, in units of the square's side. Weights sum to 1. */
    public static float mixedRadius(float[] weights, int i) {
        float r = 0;
        for (int s = 0; s < COUNT; s++) {
            final float w = weights[s];
            if (w != 0) {
                r += w * PROFILES[s][i];
            }
        }
        return r * 0.5f;
    }

    /**
     * Outline of the weighted mix scaled to a square of {@code size} centred at (cx, cy):
     * x, y pairs into {@code out}, which holds at least {@code 2 * SAMPLES} floats.
     */
    public static void contour(float[] weights, float cx, float cy, float size, float[] out) {
        for (int i = 0; i < SAMPLES; i++) {
            final float r = mixedRadius(weights, i) * size;
            out[i * 2] = cx + r * COS[i];
            out[i * 2 + 1] = cy + r * SIN[i];
        }
    }

    /** {@code radii} (units of {@code r}) as a smooth path of quadratic curves through the samples' midpoints. */
    public static void outline(Path path, float[] radii, float cx, float cy, float r) {
        path.rewind();
        final int n = radii.length;
        float px = 0, py = 0;
        for (int i = 0; i <= n; i++) {
            final int j = i % n;
            final float x = cx + COS[j] * radii[j] * r, y = cy + SIN[j] * radii[j] * r;
            if (i == 0) {
                final float lx = cx + COS[n - 1] * radii[n - 1] * r, ly = cy + SIN[n - 1] * radii[n - 1] * r;
                path.moveTo((lx + x) / 2f, (ly + y) / 2f);
            } else {
                path.quadTo(px, py, (px + x) / 2f, (py + y) / 2f);
            }
            px = x;
            py = y;
        }
        path.close();
    }

    private static double angle(int i) {
        return 2.0 * Math.PI * i / SAMPLES;
    }

    private static float[] make(int shape) {
        final int n = SAMPLES;
        double[] design;
        switch (shape) {
            case HEART: {
                final double[] h = heartDesign();
                for (int i = 0; i < n; i++) {
                    h[i] = 0.48 + 0.52 * h[i];
                }
                design = symmetrized(smoothed(h, 0.12));
                break;
            }
            case HEXAGON:
                design = symmetrized(smoothed(hexagonDesign(0.3), 0.04));
                break;
            case SQUIRCLE:
                design = new double[n];
                for (int i = 0; i < n; i++) {
                    final double a = angle(i);
                    design[i] = Math.pow(Math.pow(Math.abs(Math.cos(a)), 3.5) + Math.pow(Math.abs(Math.sin(a)), 3.5), -1.0 / 3.5);
                }
                break;
            default:
                design = new double[n];
                Arrays.fill(design, 1.0);
        }
        double max = 0;
        for (double r : design) {
            max = Math.max(max, r);
        }
        final double fit = shape == HEART ? 0.96 : 1.0;
        final float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            out[i] = (float) (design[i] / max * fit);
        }
        return out;
    }

    private static double[] heartDesign() {
        final int steps = 20000;
        final double[] xs = new double[steps], ys = new double[steps];
        for (int k = 0; k < steps; k++) {
            final double t = 2.0 * Math.PI * k / steps, s = Math.sin(t);
            xs[k] = 16.0 * s * s * s;
            ys[k] = -(13.0 * Math.cos(t) - 5.0 * Math.cos(2.0 * t) - 2.0 * Math.cos(3.0 * t) - Math.cos(4.0 * t));
        }
        double area = 0, cx = 0, cy = 0;
        for (int k = 0; k < steps; k++) {
            final int j = (k + 1) % steps;
            final double cross = xs[k] * ys[j] - xs[j] * ys[k];
            area += cross;
            cx += (xs[k] + xs[j]) * cross;
            cy += (ys[k] + ys[j]) * cross;
        }
        area *= 0.5;
        cx /= 6.0 * area;
        cy /= 6.0 * area;
        for (int k = 0; k < steps; k++) {
            xs[k] -= cx;
            ys[k] -= cy;
        }
        final double[] r = polar(xs, ys);
        double largest = 0;
        for (double v : r) {
            largest = Math.max(largest, v);
        }
        for (int i = 0; i < r.length; i++) {
            r[i] /= largest;
        }
        return r;
    }

    private static double[] hexagonDesign(double corner) {
        final int m = 6, steps = 240;
        final double[] vx = new double[m], vy = new double[m];
        for (int k = 0; k < m; k++) {
            final double a = -Math.PI / 2.0 + Math.PI / 3.0 * k;
            vx[k] = Math.cos(a);
            vy[k] = Math.sin(a);
        }
        // per corner: entry point, arc centre, arc angles, exit point
        final double[][] c = new double[m][];
        for (int k = 0; k < m; k++) {
            final int p = (k - 1 + m) % m, q = (k + 1) % m;
            final double l1 = Math.hypot(vx[p] - vx[k], vy[p] - vy[k]), l2 = Math.hypot(vx[q] - vx[k], vy[q] - vy[k]);
            final double u1x = (vx[p] - vx[k]) / l1, u1y = (vy[p] - vy[k]) / l1;
            final double u2x = (vx[q] - vx[k]) / l2, u2y = (vy[q] - vy[k]) / l2;
            final double half = Math.acos(Math.max(-1, Math.min(1, u1x * u2x + u1y * u2y))) / 2.0;
            final double reach = corner / Math.tan(half);
            final double bx = u1x + u2x, by = u1y + u2y, bl = Math.hypot(bx, by);
            final double ccx = vx[k] + bx / bl * corner / Math.sin(half), ccy = vy[k] + by / bl * corner / Math.sin(half);
            final double ex = vx[k] + u1x * reach, ey = vy[k] + u1y * reach;
            final double xx = vx[k] + u2x * reach, xy = vy[k] + u2y * reach;
            final double from = Math.atan2(ey - ccy, ex - ccx);
            double sweep = Math.atan2(xy - ccy, xx - ccx) - from;
            while (sweep > Math.PI) {
                sweep -= 2 * Math.PI;
            }
            while (sweep < -Math.PI) {
                sweep += 2 * Math.PI;
            }
            c[k] = new double[]{ex, ey, ccx, ccy, from, from + sweep, xx, xy};
        }
        final double[] xs = new double[m * steps * 2], ys = new double[m * steps * 2];
        int idx = 0;
        for (int k = 0; k < m; k++) {
            final double[] prev = c[(k - 1 + m) % m];
            final double sx = prev[6], sy = prev[7];
            for (int j = 0; j < steps; j++) {
                final double s = (double) j / steps;
                xs[idx] = sx + (c[k][0] - sx) * s;
                ys[idx++] = sy + (c[k][1] - sy) * s;
            }
            for (int j = 0; j < steps; j++) {
                final double a = c[k][4] + (c[k][5] - c[k][4]) * j / steps;
                xs[idx] = c[k][2] + corner * Math.cos(a);
                ys[idx++] = c[k][3] + corner * Math.sin(a);
            }
        }
        return polar(xs, ys);
    }

    /** A closed polyline as the farthest crossing along each ray from the origin. */
    private static double[] polar(double[] xs, double[] ys) {
        final int n = SAMPLES, count = xs.length;
        final double[] radii = new double[n];
        for (int k = 0; k < count; k++) {
            final double ax = xs[k], ay = ys[k], bx = xs[(k + 1) % count], by = ys[(k + 1) % count];
            final double fromAngle = Math.atan2(ay, ax);
            double span = Math.atan2(by, bx) - fromAngle;
            if (span > Math.PI) {
                span -= 2 * Math.PI;
            }
            if (span < -Math.PI) {
                span += 2 * Math.PI;
            }
            final double low = span >= 0 ? fromAngle : fromAngle + span, high = span >= 0 ? fromAngle + span : fromAngle;
            final int first = (int) Math.ceil(low / (2 * Math.PI) * n), last = (int) Math.floor(high / (2 * Math.PI) * n);
            for (int i = first; i <= last; i++) {
                final double a = 2 * Math.PI * i / n, ux = Math.cos(a), uy = Math.sin(a);
                final double ex = bx - ax, ey = by - ay, den = ux * ey - uy * ex;
                if (Math.abs(den) < 1e-12) {
                    continue;
                }
                final double s = (ax * uy - ay * ux) / den;
                if (s < -1e-9 || s > 1 + 1e-9) {
                    continue;
                }
                final double d = (ax + s * ex) * ux + (ay + s * ey) * uy;
                final int index = ((i % n) + n) % n;
                if (d > 0) {
                    radii[index] = Math.max(radii[index], d);
                }
            }
        }
        return radii;
    }

    private static double[] smoothed(double[] v, double sigma) {
        final int n = v.length;
        final double step = 2 * Math.PI / n;
        final int reach = (int) Math.ceil(sigma / step * 3.0);
        if (reach <= 0) {
            return v;
        }
        final double[] w = new double[reach * 2 + 1];
        double total = 0;
        for (int k = -reach; k <= reach; k++) {
            final double x = k * step;
            w[k + reach] = Math.exp(-x * x / (2 * sigma * sigma));
            total += w[k + reach];
        }
        final double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            for (int k = -reach; k <= reach; k++) {
                sum += v[((i + k) % n + n) % n] * w[k + reach];
            }
            out[i] = sum / total;
        }
        return out;
    }

    /** Mirror-symmetric about the vertical axis. */
    private static double[] symmetrized(double[] v) {
        final int n = v.length;
        final double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            out[i] = (v[i] + v[((n / 2 - i) % n + n) % n]) / 2.0;
        }
        return out;
    }
}
