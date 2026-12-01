package org.telegram.ui.Components;

import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;

/**
 * [DICTATION] Fine, iridescent, sparkling blue "stardust" — one look for the voice preview discard / trim and the Enhance
 * text rebuild. A fixed pool (no per-frame allocation); particles are counting-sorted into (size × hue × alpha) buckets
 * and drawn with a handful of drawPoints calls.
 *
 * Two kinds of particles:
 *  - drift: born at (x, y) after {@code delay}, float with a velocity + gentle turbulence + a slight upward lift, fade;
 *  - converge: fly from (x, y) to a target with an ease-out and fade out as they land (text assembling).
 * Light uses deep blue / violet with white-cored glints (reads on white); Dark is luminous (additive halo).
 */
public class Stardust {

    private static final int HUES = 8, ALPHAS = 3, SIZES = 3;
    private static final int BUCKETS = SIZES * HUES * ALPHAS;
    private static final int[] DARK = {0xFF5FB4FF, 0xFF38C6FF, 0xFF6FE0FF, 0xFFA6DCFF, 0xFF4FD8F0, 0xFF8FA6FF, 0xFF7EC8FF, 0xFFC4EEFF}; // cyan / light blue, a touch of blue; violet only as a rare accent
    private static final int[] LIGHT = {0xFF178FE5, 0xFF298ACF, 0xFF1E88F0, 0xFF2196F0, 0xFF178FE5, 0xFF1B7FD6, 0xFF2A9CF2, 0xFF4FB2F5}; // accent blue family, lighter-blue glints

    // [DUST-PLAIN-BLUE] solid bright-blue grains: no white cores, glints, sparkles or additive halo
    /** [DICT-NIGHT-HUE] a copy of the stock Night palette (to be re-hued for a chat theme) */
    public static int[] darkPalette() {
        return DARK.clone();
    }

    public static int[] lightPalette() {
        return LIGHT.clone();
    }

    public static final int[] PLAIN_BLUE = {0xFF3D9BFF, 0xFF2F86FF, 0xFF4FB0FF, 0xFF2E7BFF, 0xFF5AB8FF, 0xFF3A8FF5, 0xFF2A74E8, 0xFF62C0FF};
    /** [DUST-PLAIN-BLUE] draw every grain as a plain solid point in {@link #PLAIN_BLUE} (overrides the palette); sizes,
     *  alpha shimmer and motion unchanged */
    public boolean plainBlue;
    /** [VOICE-SEND-TONE] when set: every grain / glint halo takes these tones (overrides the stock blues + plainBlue's) */
    public int[] tones;
    private static int[] tonesCache;

    /** [VOICE-SEND-TONE] 8 tones of one colour: a touch deeper … lighter (Night a bit lighter overall), the same hue */
    public static int[] tonesOf(int c, boolean dark) {
        c |= 0xFF000000;
        final int[] cached = tonesCache;
        if (cached != null && cached[8] == c && (cached[9] != 0) == dark) return java.util.Arrays.copyOf(cached, HUES);
        final float[] mix = dark ? new float[]{0f, .10f, .22f, -.06f, .30f, .14f, -.03f, .40f} : new float[]{0f, -.08f, .10f, -.04f, .18f, -.12f, .05f, .28f};
        final int[] out = new int[HUES + 2];
        for (int i = 0; i < HUES; i++) {
            out[i] = mix[i] >= 0 ? androidx.core.graphics.ColorUtils.blendARGB(c, 0xFFFFFFFF, mix[i]) : androidx.core.graphics.ColorUtils.blendARGB(c, 0xFF000000, -mix[i]);
        }
        out[8] = c;
        out[9] = dark ? 1 : 0;
        tonesCache = out;
        return java.util.Arrays.copyOf(out, HUES);
    }

    private final int cap;
    private final float[] x, y, vx, vy, age, life, phase, hue, tx, ty, sx, sy;
    private final byte[] size, glint, conv;
    private final boolean[] fixedHue; // [VOICE-TRASH] the grain keeps its source colour (no hue cycling)
    /** [VOICE-TRASH] sucked grains keep their colour all the way into the bin: no white cores / glints on them */
    public boolean keepSuckColour;
    private int[] customPalette;
    /** [VOICE-TRASH] with keepSuckColour: this share of sucked grains are small white sparkles (soft twinkle); the rest
     *  stay plain palette-coloured grains */
    public float suckSparkle;
    private final float[] spts;
    private final float[] pdx, pdy; // [VOICE-TRASH] per-grain "poof" (a quick radial puff before the suction)
    private final float[] mx, my; // [VOICE-THROW] thrown grains: the cubic path's first handle (start + velocity · life / 3)
    private final boolean[] thrown;
    private int sN; // [VOICE-TRASH] ≤ HUES source colours (null = the stock blue palette)
    private int next, alive;
    private final float[] pts, gpts;
    private final int[] bucketN = new int[BUCKETS], bucketOff = new int[BUCKETS];
    private final short[] key;
    private int gN;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean dark;
    private long lastMs;
    private float clock;
    private int rng = 0x2F6E2B1;
    public float lift = AndroidUtilities.dp(16); // upward acceleration, px/s²

    public Stardust(int cap) {
        this.cap = cap;
        x = new float[cap]; y = new float[cap]; vx = new float[cap]; vy = new float[cap];
        age = new float[cap]; life = new float[cap]; phase = new float[cap]; hue = new float[cap];
        tx = new float[cap]; ty = new float[cap]; sx = new float[cap]; sy = new float[cap];
        size = new byte[cap]; glint = new byte[cap]; conv = new byte[cap];
        fixedHue = new boolean[cap];
        key = new short[cap];
        pts = new float[cap * 2];
        gpts = new float[cap * 2];
        spts = new float[cap * 2];
        pdx = new float[cap];
        pdy = new float[cap];
        mx = new float[cap];
        my = new float[cap];
        thrown = new boolean[cap];
        paint.setStrokeCap(Paint.Cap.ROUND);
        halo.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setDark(boolean dark) {
        plainBlue = dark; // [DUST-PLAIN-BLUE] user 11-24 (as in Anim): Night grains are plain bright colour — no white glint cores, no halos
        this.dark = dark;
        if (Build.VERSION.SDK_INT >= 29) halo.setBlendMode(dark ? BlendMode.PLUS : BlendMode.SRC_OVER);
    }

    /** [VOICE-TRASH] draw with these colours (indices for {@link #spawnSuck(float, float, float, float, float, float, float, float, int)}); null = stock */
    public void setPalette(int[] palette) {
        customPalette = palette;
    }

    public float rand() {
        int v = rng;
        v ^= v << 13;
        v ^= v >>> 17;
        v ^= v << 5;
        rng = v;
        return (v >>> 8) / 16777216f;
    }

    public boolean isAlive() {
        return alive > 0;
    }

    public void clear() {
        for (int i = 0; i < cap; i++) life[i] = 0;
        alive = 0;
        lastMs = 0;
    }

    private int slot() {
        // ring buffer: the oldest particle is reused when the pool is full
        final int i = next;
        next = (next + 1) % cap;
        if (life[i] <= 0) alive++;
        return i;
    }

    private void init(int i, float lifeS, float delayS) {
        life[i] = Math.max(.05f, lifeS);
        age[i] = -delayS;
        phase[i] = rand() * 6.2832f;
        hue[i] = rand() * HUES;
        fixedHue[i] = false;
        final float r = rand();
        size[i] = (byte) (r < .5f ? 0 : r < .86f ? 1 : 2);
        glint[i] = (byte) (rand() < .07f ? 1 : 0);
    }

    /** A drifting grain born at (px, py) after {@code delayS}; velocity in px/s. */
    public void spawn(float px, float py, float pvx, float pvy, float lifeS, float delayS) {
        final int i = slot();
        x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy;
        conv[i] = 0;
        init(i, lifeS, delayS);
    }

    /** A grain that flies from (px, py) onto (qx, qy) and fades as it lands. */
    public void spawnConverge(float px, float py, float qx, float qy, float lifeS, float delayS) {
        final int i = slot();
        sx[i] = x[i] = px; sy[i] = py; y[i] = py; tx[i] = qx; ty[i] = qy;
        vx[i] = vy[i] = 0;
        conv[i] = 1;
        init(i, lifeS, delayS);
    }

    /**
     * A grain sucked into (qx, qy): it floats off along a curve (control point (cx, cy)) and accelerates into the
     * target (ease-in), shrinking and brightening as it goes in.
     */
    /** live offset of every suck target (the bin tilts while the dust goes in), weighted by the landing progress */
    public float suckDx, suckDy;

    public void spawnSuck(float px, float py, float cx, float cy, float qx, float qy, float lifeS, float delayS) {
        final int i = slot();
        sx[i] = x[i] = px; sy[i] = y[i] = py; tx[i] = qx; ty[i] = qy;
        vx[i] = cx; vy[i] = cy; // the control point
        conv[i] = 2;
        init(i, lifeS, delayS);
        pdx[i] = pdy[i] = 0;
        thrown[i] = false;
        if (keepSuckColour) { // [VOICE-TRASH] glints only on the sparkle share, and those are the small grains
            glint[i] = (byte) (rand() < suckSparkle ? 1 : 0);
            if (glint[i] != 0) size[i] = 0;
        }
    }

    /** [VOICE-TRASH] a sucked grain with a fixed palette colour index (its source pixel's colour) */
    public void spawnSuck(float px, float py, float cx, float cy, float qx, float qy, float lifeS, float delayS, int hueIndex) {
        spawnSuck(px, py, cx, cy, qx, qy, lifeS, delayS);
        final int i = (next + cap - 1) % cap;
        hue[i] = Math.max(0, Math.min(HUES - 1, hueIndex));
        fixedHue[i] = true;
    }

    /** [VOICE-TRASH] the last spawned sucked grain first puffs out by (dx, dy) px (fast, decelerating), then is pulled in */
    public void setLastPuff(float dx, float dy) {
        final int i = (next + cap - 1) % cap;
        pdx[i] = dx;
        pdy[i] = dy;
    }

    /**
     * [VOICE-THROW] the last spawned sucked grain leaves its start WITH a velocity (pvx, pvy) px/s — the record button's
     * own speed at the release — instead of from rest: its path becomes a cubic (start, start + v·life/3, the control
     * point, the target) on linear time, so it glides on at the throw speed and curves into the target in one motion.
     */
    /** [VOICE-THROW] frame time (AnimationUtils) of the release (0 = not thrown): the first draw steps the clock from there */
    public long throwT0;

    public void setLastThrow(float pvx, float pvy) {
        final int i = (next + cap - 1) % cap;
        thrown[i] = true;
        mx[i] = sx[i] + pvx * life[i] / 3f;
        my[i] = sy[i] + pvy * life[i] / 3f;
    }

    public int aliveCount() {
        return alive;
    }

    /** Steps by real time and draws. Returns true while anything is alive (keep invalidating). */
    public boolean draw(Canvas canvas, float alphaMul) {
        if (alive <= 0) {
            lastMs = 0;
            return false;
        }
        final long now = SystemClock.uptimeMillis();
        // [VOICE-THROW] thrown: the first step covers the real time since the release (the first dust frame comes late)
        final float dt = lastMs == 0 ? (throwT0 != 0 ? Math.max(.016f, Math.min(.1f, (android.view.animation.AnimationUtils.currentAnimationTimeMillis() - throwT0) / 1000f)) : .016f) : Math.min(.05f, (now - lastMs) / 1000f);
        throwT0 = 0;
        lastMs = now;
        clock += dt;
        final float dp1 = AndroidUtilities.density;
        final float damp = (float) Math.pow(.35, dt);
        for (int b = 0; b < BUCKETS; b++) bucketN[b] = 0;
        gN = 0;
        sN = 0;
        int live = 0;
        for (int i = 0; i < cap; i++) {
            if (life[i] <= 0) {
                key[i] = -1;
                continue;
            }
            age[i] += dt;
            if (age[i] >= life[i]) {
                life[i] = 0;
                key[i] = -1;
                continue;
            }
            live++;
            if (age[i] < 0) {
                key[i] = -1;
                continue;
            }
            final float u = age[i] / life[i];
            final float ph = phase[i];
            float a;
            int sz = size[i];
            boolean bright = false;
            if (conv[i] == 2 && thrown[i]) { // [VOICE-THROW] cubic: leaves at the throw speed, no stop
                // time warp: start speed ×1 (the throw continuity), min ×0.73 at u = 1/3, end ×1.8 — accelerates into the
                // bin instead of slowing above it
                final float p = u + 0.8f * u * u * (u - 1f), q = 1f - p;
                final float b0 = q * q * q, b1 = 3f * q * q * p, b2 = 3f * q * p * p, b3 = p * p * p;
                x[i] = b0 * sx[i] + b1 * mx[i] + b2 * vx[i] + b3 * (tx[i] + suckDx);
                y[i] = b0 * sy[i] + b1 * my[i] + b2 * vy[i] + b3 * (ty[i] + suckDy);
                if (pdx[i] != 0 || pdy[i] != 0) {
                    final float out = (1f - (float) Math.exp(-age[i] / .045f)) * q * q;
                    x[i] += pdx[i] * out;
                    y[i] += pdy[i] * out;
                }
                if (p > .6f) sz = Math.max(0, sz - 1);
                if (p > .85f) sz = 0;
                a = Math.min(1f, u / .05f) * (p > .9f ? (1f - p) / .1f : 1f);
            } else if (conv[i] == 2) {
                final float p = (float) Math.pow(u, 2.1); // slow float-off, accelerating into the bin
                final float q = 1f - p;
                x[i] = q * q * sx[i] + 2f * q * p * vx[i] + p * p * (tx[i] + suckDx);
                y[i] = q * q * sy[i] + 2f * q * p * vy[i] + p * p * (ty[i] + suckDy);
                if (pdx[i] != 0 || pdy[i] != 0) { // [VOICE-TRASH] poof: out in ~0.1 s with deceleration, released as it is pulled in
                    final float out = (1f - (float) Math.exp(-age[i] / .045f)) * q * q;
                    x[i] += pdx[i] * out;
                    y[i] += pdy[i] * out;
                }
                if (p > .55f) sz = Math.max(0, sz - 1);
                if (p > .8f) sz = 0;
                bright = p > .72f && !keepSuckColour; // [VOICE-TRASH] no white-cored "brightening" as it goes in
                a = Math.min(1f, u / .07f) * (p > .9f ? (1f - p) / .1f : 1f);
            } else if (conv[i] != 0) {
                final float e = 1f - (1f - u) * (1f - u) * (1f - u);
                final float wob = (1f - u) * 2.2f * dp1;
                x[i] = sx[i] + (tx[i] - sx[i]) * e + wob * (float) Math.sin(ph + age[i] * 17f);
                y[i] = sy[i] + (ty[i] - sy[i]) * e + wob * (float) Math.cos(ph * 1.3f + age[i] * 15f);
                a = Math.min(1f, u / .15f) * (1f - u * u);
            } else {
                vx[i] *= damp;
                vy[i] = vy[i] * damp - lift * dt;
                x[i] += (vx[i] + 9f * dp1 * (float) Math.sin(ph + age[i] * 6.5f)) * dt;
                y[i] += (vy[i] + 7f * dp1 * (float) Math.cos(ph * 1.7f + age[i] * 5.5f)) * dt;
                // quick appear, long soft tail
                a = Math.min(1f, u / .07f) * (1f - u) * (1f - u * .35f);
            }
            a *= .78f + .22f * (float) Math.sin(ph * 2f + age[i] * 11f); // shimmer
            a *= alphaMul;
            if (a < .03f) {
                key[i] = -1;
                continue;
            }
            final int h = fixedHue[i] ? (int) hue[i] : ((int) (hue[i] + clock * 5f)) % HUES;
            final int al = a > .66f ? 2 : a > .33f ? 1 : 0;
            final int k = (sz * HUES + h) * ALPHAS + al;
            key[i] = (short) k;
            bucketN[k]++;
            if (plainBlue) {
                // [DUST-PLAIN-BLUE] no glints / sparkles
            } else if (keepSuckColour && conv[i] == 2) {
                // [VOICE-TRASH] sparkle share: a slow, soft twinkle (on ~half the time), fading with the grain
                if (glint[i] != 0 && a > .2f && (float) Math.sin(ph * 3f + age[i] * 13f) > -.1f) {
                    spts[sN++] = x[i];
                    spts[sN++] = y[i];
                }
            } else if (bright && a > .3f || glint[i] != 0 && (float) Math.sin(ph * 3f + age[i] * 24f) > .35f && a > .3f) {
                gpts[gN++] = x[i];
                gpts[gN++] = y[i];
            }
        }
        alive = live;
        int off = 0;
        for (int b = 0; b < BUCKETS; b++) {
            bucketOff[b] = off;
            off += bucketN[b] * 2;
            bucketN[b] = 0;
        }
        for (int i = 0; i < cap; i++) {
            final int k = key[i];
            if (k < 0 || life[i] <= 0) continue;
            final int o = bucketOff[k] + bucketN[k] * 2;
            pts[o] = x[i];
            pts[o + 1] = y[i];
            bucketN[k]++;
        }
        final int[] pal = tones != null ? tones : plainBlue ? PLAIN_BLUE : customPalette != null ? customPalette : dark ? DARK : LIGHT; // [DUST-PLAIN-BLUE] [VOICE-SEND-TONE]
        for (int sz = 0; sz < SIZES; sz++) {
            final float w = Math.max(1f, (sz == 0 ? .6f : sz == 1 ? 1f : 1.5f) * dp1);
            for (int h = 0; h < HUES; h++) {
                for (int al = 0; al < ALPHAS; al++) {
                    final int k = (sz * HUES + h) * ALPHAS + al;
                    final int n = bucketN[k];
                    if (n == 0) continue;
                    final float aa = (.3f + .35f * al) * (dark ? 1f : 1f);
                    if (dark && sz == 2 && !plainBlue) { // [DUST-PLAIN-BLUE] no PLUS halo
                        // luminous: a soft additive halo around the larger grains
                        halo.setColor(pal[h]);
                        halo.setAlpha((int) (255 * aa * .14f));
                        halo.setStrokeWidth(w * 2.6f);
                        canvas.drawPoints(pts, bucketOff[k], n * 2, halo);
                    }
                    paint.setColor(pal[h]);
                    paint.setAlpha((int) (255 * Math.min(1f, aa * (dark ? 1f : 1.15f))));
                    paint.setStrokeWidth(w);
                    canvas.drawPoints(pts, bucketOff[k], n * 2, paint);
                }
            }
        }
        if (gN > 0) {
            // twinkling glints: a coloured halo + a white core (on white the deep-blue halo carries the sparkle)
            halo.setColor(tones != null ? tones[HUES - 1] : dark ? 0xFF8FE2FF : 0xFF5CB8F5); // [VOICE-SEND-TONE]
            halo.setAlpha(dark ? 90 : 100);
            halo.setStrokeWidth(dp1 * (dark ? 2.4f : 2.0f));
            canvas.drawPoints(gpts, 0, gN, halo);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(255);
            paint.setStrokeWidth(Math.max(1f, dp1 * .9f));
            canvas.drawPoints(gpts, 0, gN, paint);
        }
        if (sN > 0) {
            // [VOICE-TRASH] sparkles: a faint halo in the palette's lightest blue + a small white core (smaller than a grain)
            halo.setColor(pal[HUES - 1]);
            halo.setAlpha(dark ? 80 : 90);
            halo.setStrokeWidth(dp1 * 1.9f);
            canvas.drawPoints(spts, 0, sN, halo);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(dark ? 235 : 255);
            paint.setStrokeWidth(Math.max(1f, dp1 * .75f));
            canvas.drawPoints(spts, 0, sN, paint);
        }
        return true;
    }
}
