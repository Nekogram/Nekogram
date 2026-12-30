package org.telegram.utils.roundvideo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RoundVideoInsetTest {

    private static float distanceToPolyline(float px, float py, float[] edge) {
        final int n = edge.length / 2;
        float best = Float.MAX_VALUE;
        for (int j = 0; j < n; j++) {
            final int k = (j + 1) % n;
            final float ax = edge[j * 2], ay = edge[j * 2 + 1], ex = edge[k * 2] - ax, ey = edge[k * 2 + 1] - ay;
            final float lengthSq = ex * ex + ey * ey;
            float t = lengthSq > 0 ? ((px - ax) * ex + (py - ay) * ey) / lengthSq : 0;
            t = Math.max(0, Math.min(1, t));
            best = Math.min(best, (float) Math.hypot(px - (ax + ex * t), py - (ay + ey * t)));
        }
        return best;
    }

    private static void assertEquidistant(int shape) {
        final float size = 600, inset = 24, centre = size / 2;
        final float[] weights = new float[RoundVideoShapes.COUNT];
        weights[shape] = 1;
        final float[] edge = new float[RoundVideoShapes.SAMPLES * 2];
        final float[] scratch = new float[RoundVideoShapes.SAMPLES * 2];
        final float[] out = new float[RoundVideoShapes.SAMPLES * 2];
        RoundVideoShapes.contour(weights, centre, centre, size, edge);
        RoundVideoRenderer.offsetInwards(edge, centre, centre, inset, scratch, out);
        for (int i = 0; i < RoundVideoShapes.SAMPLES; i++) {
            assertEquals("shape " + shape + " point " + i, inset, distanceToPolyline(out[i * 2], out[i * 2 + 1], edge), inset * 0.08f);
        }
    }

    @Test
    public void circle() {
        assertEquidistant(RoundVideoShapes.CIRCLE);
    }

    @Test
    public void heart() {
        assertEquidistant(RoundVideoShapes.HEART);
    }

    @Test
    public void hexagon() {
        assertEquidistant(RoundVideoShapes.HEXAGON);
    }

    @Test
    public void squircle() {
        assertEquidistant(RoundVideoShapes.SQUIRCLE);
    }
}
