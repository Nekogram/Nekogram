package org.telegram.ui.Stars;

/**
 * The gift's symbol repeated in its drop, a snow globe: the stars drift on a slow flow, turn and twinkle; shaken, they
 * swirl up and settle slowly. Positions are in drop radii from its middle; the drop's centre and radius in dp.
 */
public final class ProfileGiftSparkles {

    public static final int COUNT = 16;
    /** Numbers a star in {@link #pack}. */
    public static final int STRIDE = 8;

    private final double[] x = new double[COUNT], y = new double[COUNT], vx = new double[COUNT], vy = new double[COUNT];
    private final double[] size = new double[COUNT], phase = new double[COUNT], tilt = new double[COUNT], spin = new double[COUNT], rate = new double[COUNT], weight = new double[COUNT];
    private final boolean[] front = new boolean[COUNT], keep = new boolean[COUNT];
    private final double[] spreadX = new double[COUNT], spreadY = new double[COUNT];

    private boolean hasLast;
    private double lastX, lastY, velocityX, velocityY, accelerationX, accelerationY;
    /** How stirred the globe is: shaking raises it, it settles by itself. */
    private double stir;
    /** The stars keep this far from the wall. */
    private static final double WALL = 0.78;

    private long rng;

    public ProfileGiftSparkles(long seed) {
        rng = seed;
        for (int i = 0; i < COUNT; ++i) {
            final double angle = random() * 2 * Math.PI;
            final double r = 0.15 + 0.62 * Math.sqrt(random());
            final boolean big = random() < 0.3;
            x[i] = Math.cos(angle) * r;
            y[i] = Math.sin(angle) * r;
            size[i] = big ? 0.085 + 0.03 * random() : 0.055 + 0.025 * random();
            phase[i] = random() * 2 * Math.PI;
            tilt[i] = (random() - 0.5) * 0.9;
            spin[i] = (random() - 0.5) * 0.5;
            rate[i] = 0.5 + 0.5 * random();
            front[i] = i % 3 != 0;
            weight[i] = big ? 1.3 : 0.9;
            // a held drop has half as many stars, each three times as large
            keep[i] = i % 2 == 0;
        }
    }

    private double random() {
        rng = rng * 6364136223846793005L + 1442695040888963407L;
        return (rng >>> 11) / (double) (1L << 53);
    }

    /** `grow`: how large the drop is (which stars are out and how much room each needs). */
    public void step(double rawDt, double centerX, double centerY, double radius, double grow) {
        final double dt = Math.min(Math.max(rawDt, 0), 1.0 / 30.0);
        final boolean had = hasLast;
        final double px0 = lastX, py0 = lastY;
        hasLast = true;
        lastX = centerX;
        lastY = centerY;
        if (dt <= 0 || !had || radius <= 1) {
            return;
        }
        // the drop's velocity and acceleration, smoothed over frames
        final double rawVX = (centerX - px0) / dt, rawVY = (centerY - py0) / dt;
        final double prevVX = velocityX, prevVY = velocityY;
        final double kv = 1 - Math.exp(-dt / 0.03);
        velocityX += (rawVX - velocityX) * kv;
        velocityY += (rawVY - velocityY) * kv;
        final double ka = 1 - Math.exp(-dt / 0.05);
        accelerationX += ((velocityX - prevVX) / dt - accelerationX) * ka;
        accelerationY += ((velocityY - prevVY) / dt - accelerationY) * ka;
        // inertia against the drop's acceleration, in radii
        final double inertia = 0.9 / radius;
        final double pushX = -accelerationX * inertia, pushY = -accelerationY * inertia;
        // shaking stirs the globe; it calms down in about three seconds
        final double shake = Math.hypot(accelerationX, accelerationY) / radius;
        stir = Math.min(stir + shake * dt * 0.08, 1);
        stir *= Math.exp(-dt / 1.6);
        // the stars keep apart and off the gift in the middle; a held drop has fewer, with more room each
        final double big = Math.min(Math.max(grow, 0), 1);
        final double reach = 0.34 + 0.18 * big;
        for (int i = 0; i < COUNT; ++i) {
            spreadX[i] = spreadY[i] = 0;
        }
        for (int i = 0; i < COUNT; ++i) {
            if (!keep[i] && big >= 0.5) continue;
            for (int j = i + 1; j < COUNT; ++j) {
                if (!keep[j] && big >= 0.5) continue;
                final double dx = x[i] - x[j], dy = y[i] - y[j];
                final double d = Math.max(Math.hypot(dx, dy), 0.001);
                if (d >= reach) continue;
                final double f = (reach - d) / reach * 2.4;
                spreadX[i] += dx / d * f;
                spreadY[i] += dy / d * f;
                spreadX[j] -= dx / d * f;
                spreadY[j] -= dy / d * f;
            }
        }
        for (int i = 0; i < COUNT; ++i) {
            final double px = x[i], py = y[i];
            final double r = Math.hypot(px, py);
            // at rest a faint flow around; stirred, a whirl with eddies of each star's own
            final double swirl = 0.08 + 0.9 * stir;
            double flowX = -py * swirl, flowY = px * swirl;
            if (stir > 0.02) {
                final double eddy = Math.sin(px * 5 + phase[i] * 3) * Math.cos(py * 4 - phase[i]);
                flowX += eddy * 1.2 * stir;
                flowY += Math.cos(px * 4 + phase[i]) * 1.2 * stir;
            }
            final double drag = 3 - 1.8 * stir;
            double ax = pushX * weight[i] + (flowX - vx[i]) * drag;
            double ay = pushY * weight[i] + (flowY - vy[i]) * drag;
            // snow is heavier than the liquid: it sinks a little while the globe is calm
            ay += 0.03 * weight[i] * (1 - stir);
            ax += spreadX[i];
            ay += spreadY[i];
            final double gift = 0.36 + 0.06 * big;
            if (r < gift && r > 0.001) {
                ax += px / r * (gift - r) * 6;
                ay += py / r * (gift - r) * 6;
            }
            // the wall is a soft spring
            if (r > WALL) {
                final double over = r - WALL;
                ax -= px / r * over * 90;
                ay -= py / r * over * 90;
            }
            vx[i] += ax * dt;
            vy[i] += ay * dt;
            final double speed = Math.hypot(vx[i], vy[i]);
            if (speed > 5) {
                vx[i] *= 5 / speed;
                vy[i] *= 5 / speed;
            }
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            // never through the glass
            final double out = Math.hypot(x[i], y[i]);
            if (out > 0.88) {
                x[i] *= 0.88 / out;
                y[i] *= 0.88 / out;
            }
        }
    }

    /**
     * The stars this frame for the drop's shader, {@link #STRIDE} numbers a star: x, y in dp from the drop's middle, size,
     * the turn's cos and sin, the symbol's and the halo's opacity, 1 in front of the gift. On the beat they flare and spread a little. Returns how many.
     */
    public int pack(float[] out, double radius, double time, double grow, double beat) {
        final double big = Math.min(Math.max(grow, 0), 1);
        int n = 0;
        for (int i = 0; i < COUNT; ++i) {
            final double presence = keep[i] ? 1 : 1 - big;
            if (presence < 0.02) continue;
            final double twinkle = Math.min((0.5 + 0.5 * Math.sin(time * rate[i] + phase[i])) * presence * (1 + 0.8 * beat), 1);
            final double s = size[i] * radius * (0.8 + 0.2 * twinkle) * (keep[i] ? 1 + 2 * big : 1) * (1 + 0.45 * beat);
            final double spread = radius * (1 + 0.1 * beat);
            final double angle = -(tilt[i] + spin[i] * time);
            final int o = n * STRIDE;
            out[o] = (float) (x[i] * spread);
            out[o + 1] = (float) (y[i] * spread);
            out[o + 2] = (float) s;
            out[o + 3] = (float) Math.cos(angle);
            out[o + 4] = (float) Math.sin(angle);
            out[o + 5] = (float) ((0.35 + 0.55 * twinkle) * presence);
            out[o + 6] = (float) (0.4 * twinkle);
            out[o + 7] = front[i] ? 1 : 0;
            n++;
        }
        return n;
    }
}
