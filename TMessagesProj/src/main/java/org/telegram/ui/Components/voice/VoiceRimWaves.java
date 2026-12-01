// [VOICE-RIM-WAVES] [VOICE-RIM-GLOW] Night + iOS 27 glass, while a voice recording is held / locked: a FADING COLOUR
// OUTLINE along the input island's edge — from the right end (the button side) along the top and bottom edges toward the
// left — plus voice-driven particles that replace the old bar histogram. The outline: a 1.5 dp core (exp falloff) and a
// soft 4 dp glow at 0.3, PLUS, a blue-led palette drifting slowly along the path (blue ↔ cyan, violet only as a short
// accent), faded to 0 at 55 → 70 % of the field (with the level, smoothstep); brightness 0.2 (silence) → 1.0 (loud) on
// the smoothed level (attack τ 40 ms, release τ 180 ms). Particles: born on the lit outline (weighted toward the right),
// 0 → 110/s with the level (none below 0.06), thrown outward 12 → 60 dp/s with a slight leftward drift, 0.8–1.8 dp,
// 0.5–1.0 s, alpha (1 − u)², palette colours, a few inward ≤ 2 dp. AGSL (API 33+); fixed pools, no per-frame allocation,
// nothing when idle.
package org.telegram.ui.Components.voice;

import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.os.Build;

import org.telegram.messenger.AndroidUtilities;

public final class VoiceRimWaves {

    private static final String SHADER =
        "uniform float2 uSize;\n" +
        "uniform float2 uOrigin;\n" +
        "uniform float uRadius;\n" +
        "uniform float uDp;\n" +
        "uniform float uTime;\n" +
        "uniform float uK;\n" +
        "uniform float uLv;\n" +
        "uniform float uB;\n" +   // [VOICE-RIM-FOLLOW] the button's x (island centre = 0): the light follows it on a slide

        "uniform float3 uC0;\n" +
        "uniform float3 uC1;\n" +
        "uniform float3 uC2;\n" +
        "float sdRound(float2 p, float2 b, float r) {\n" +
        "  float2 q = abs(p) - b + r;\n" +
        "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n" +
        "}\n" +
        // blue ↔ cyan along the path, a short violet accent drifting through
        "float3 pal(float x) {\n" +
        "  float3 c = mix(uC0, uC1, 0.5 + 0.5 * sin(6.2832 * x));\n" +
        "  float v = fract(x * 0.37 + uTime * 0.03) - 0.5;\n" +
        "  return mix(c, uC2, 0.8 * exp(-v * v / 0.0072));\n" +
        "}\n" +
        "half4 main(float2 fc) {\n" +
        "  float2 hs = uSize * 0.5;\n" +
        "  float2 p = fc - (uOrigin + hs);\n" +
        "  float R = min(uRadius, hs.y);\n" +
        "  float d = sdRound(p, hs, R);\n" +   // > 0 outside
        "  if (abs(d) > 24.0 * uDp) return half4(0.0);\n" +   // [VOICE-RIM-NEAR-GLOW] the wider glow fits
        "  float cr = hs.x - R;\n" +
        "  float s0 = p.x > cr ? R * atan(abs(p.y), p.x - cr) : R * 1.5708 + (cr - p.x);\n" +
        // [VOICE-RIM-FOLLOW] user 11-25: sliding the button left bared the right end's hot cap (it sits under the button
        // at rest): distances are measured from the button; right of it the light dies fast
        "  float sb = uB >= cr ? 0.0 : R * 1.5708 + (cr - uB);\n" +
        "  float s = s0 >= sb ? s0 - sb : (sb - s0) * 3.0;\n" +
        "  float L = uSize.x;\n" +
        "  float fadeLen = (0.55 + 0.15 * uLv) * L;\n" +
        "  float decay = 1.0 - smoothstep(0.0, fadeLen, s);\n" +
        // [VOICE-RIM-NEAR] proximity to the button: 1 at the right end → 0 at 30 % of the length; the far part is unchanged
        "  float pn = 1.0 - smoothstep(0.0, 0.4 * L, s);\n" +   // [VOICE-RIM-NEAR-GLOW] 0.3 → 0.4 of the length
        "  float2 hp = p - float2(min(uB, hs.x), 0.0);\n" +
        "  float halo = (0.18 + 0.4 * uLv) * exp(-dot(hp, hp) / (196.0 * uDp * uDp));\n" +   // [VOICE-RIM-NEAR-GLOW] 14 dp halo, present even when quiet (was 0.25·lv, 10 dp)   // 10 dp soft halo on the button side
        "  if (decay <= 0.0 && halo < 0.002) return half4(0.0);\n" +
        "  float ad = abs(d);\n" +
        "  float core = exp(-ad / ((0.75 + 0.35 * pn) * uDp));\n" +             // 1.5 → 2.2 dp core near the button
        "  float glow = (0.3 + 0.45 * pn) * exp(-ad / ((2.0 + 3.0 * pn) * uDp));\n" +   // [VOICE-RIM-NEAR-GLOW] 4 → 10 dp, 0.3 → 0.75 near the button // 4 → 7 dp glow, 0.3 → 0.5
        "  float a = min(1.0, core + glow) * max(decay, 0.0) * (0.2 + 0.25 * pn + (0.8 - 0.25 * pn) * uLv) * (1.0 + 0.9 * pn) * uK;\n" +   // [VOICE-RIM-NEAR-GLOW] near the button it glows even at a quiet level
        "  a += halo * uK;\n" +
        "  float3 col = pal(s / max(fadeLen, 1.0) * 0.6 + uTime * 0.04);\n" +
        // no white-out: the added light's brightest channel stays ≤ 0.85, so a clip keeps the palette hue
        "  a = min(a, 0.85 / max(max(col.r, col.g), max(col.b, 0.001)));\n" +
        "  return half4(half3(col * a), half(a));\n" +
        "}\n";

    /** blue, cyan, mid blue (the record gem's Night mesh palette, VoiceGem.MESH_NIGHT[0..2] in Anim; inlined: no gem here) */
    private static final int[] PAL = {0xFF2F6BFF, 0xFF33C2FF, 0xFF4A9BFF};

    private Object shader; // RuntimeShader
    private final Paint paint = new Paint();
    private float lv; // smoothed level (attack 40 ms, release 180 ms)
    private long lastLevelMs;

    public VoiceRimWaves() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                final RuntimeShader s = new RuntimeShader(SHADER);
                for (int i = 0; i < 3; i++) {
                    final int c = PAL[i];
                    s.setFloatUniform("uC" + i, ((c >> 16) & 0xFF) / 255f, ((c >> 8) & 0xFF) / 255f, (c & 0xFF) / 255f);
                }
                shader = s;
                paint.setShader(s);
                paint.setBlendMode(BlendMode.PLUS);
            } catch (Throwable e) {
                shader = null;
            }
        }
    }

    public static boolean supported() {
        return Build.VERSION.SDK_INT >= 33;
    }

    private long t0;

    /** a new recording: silent level, no grains */
    public void reset(long now) {
        t0 = now;
        lv = 0f;
        lastLevelMs = now;
        for (int i = 0; i < GRAINS; i++) gLive[i] = false;
        lastGrainMs = 0;
        emitAcc = 0f;
    }

    /** feeds this frame's level (0..1): the asymmetric smoothing (attack τ 40 ms, release τ 180 ms) */
    public void update(float level, long now) {
        final float target = Math.max(0f, Math.min(1f, level));
        final float dt = Math.min(.1f, Math.max(0f, (now - lastLevelMs) / 1000f));
        lastLevelMs = now;
        final float tau = target > lv ? .040f : .180f;
        lv += (target - lv) * (1f - (float) Math.exp(-dt / tau));
    }

    /** draws the glow on {@code island} (radius {@code radius}) at {@code k} 0..1 */
    public void draw(Canvas canvas, RectF island, float radius, float k, float level, long now) {
        draw(canvas, island, radius, k, level, now, 0f);
    }

    /** {@code buttonShift}: the record button's offset from its resting place (px, ≤ 0 on a slide to cancel) */
    public void draw(Canvas canvas, RectF island, float radius, float k, float level, long now, float buttonShift) {
        if (shader == null || Build.VERSION.SDK_INT < 33 || k <= .003f || island.width() <= 0) return;
        final float dp = AndroidUtilities.density;
        final float t = ((now - t0) % 3_600_000L) / 1000f;
        final RuntimeShader s = (RuntimeShader) shader;
        s.setFloatUniform("uSize", island.width(), island.height());
        s.setFloatUniform("uOrigin", island.left, island.top);
        s.setFloatUniform("uRadius", Math.min(radius, island.height() / 2f));
        s.setFloatUniform("uDp", dp);
        s.setFloatUniform("uTime", t);
        s.setFloatUniform("uK", k);
        s.setFloatUniform("uLv", lv);
        s.setFloatUniform("uB", island.width() / 2f + Math.min(0f, buttonShift));
        final float pad = 24f * dp; // [VOICE-RIM-NEAR-GLOW] the wider glow + halo (was 16)
        canvas.drawRect(island.left - pad, island.top - pad, island.right + pad, island.bottom + pad, paint);
        drawGrains(canvas, island, Math.min(radius, island.height() / 2f), k, now, dp);
    }

    // [VOICE-RIM-GLOW] particles — the living histogram ------------------------------------------------------------
    private static final int GRAINS = 160;
    private final float[] gS = new float[GRAINS], gSide = new float[GRAINS], gV = new float[GRAINS], gDrift = new float[GRAINS],
        gAge = new float[GRAINS], gLife = new float[GRAINS], gA = new float[GRAINS];
    private final int[] gSize = new int[GRAINS], gCol = new int[GRAINS];
    private final boolean[] gLive = new boolean[GRAINS];
    private float emitAcc;
    private final java.util.Random rnd = new java.util.Random();
    private static final int CB = 3, AB = 3, SB = 2; // colour × alpha × size buckets
    private final float[][] bucket = new float[CB * AB * SB][GRAINS * 2];
    private final int[] bucketN = new int[CB * AB * SB];
    private final Paint grainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long lastGrainMs;
    private final float[] xy = new float[2];

    {
        grainPaint.setStrokeCap(Paint.Cap.ROUND);
        if (Build.VERSION.SDK_INT >= 29) grainPaint.setBlendMode(BlendMode.PLUS);
    }

    private static float smooth(float e0, float e1, float x) {
        final float u = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return u * u * (3f - 2f * u);
    }

    private void emit(float fadeLen, float dp) {
        int slot = -1;
        for (int i = 0; i < GRAINS; i++) if (!gLive[i]) { slot = i; break; }
        if (slot < 0) return; // pool full: skip (no stealing → no pops)
        // birth weighted toward the right: ∝ the outline's decay at the point (rejection)
        float s = 0f, w = 0f;
        for (int tries = 0; tries < 6; tries++) {
            s = rnd.nextFloat() * fadeLen;
            w = 1f - smooth(0f, fadeLen, s);
            if (rnd.nextFloat() < w) break;
        }
        spawn(slot, s, w, dp);
        // [VOICE-RIM-NEAR] emission × (1 + 0.5·p) at the birth position: a second grain there with probability 0.5·p
        if (rnd.nextFloat() < .5f * near(s)) {
            for (int i = 0; i < GRAINS; i++) if (!gLive[i]) { spawn(i, s + (rnd.nextFloat() - .5f) * 4f * dp, w, dp); break; }
        }
    }

    /** [VOICE-RIM-NEAR] 1 at the button end → 0 at 30 % of the field (smoothstep), as the shader's */
    private float near(float s) {
        return 1f - smooth(0f, .3f * fieldLen, s);
    }

    private float fieldLen = 1f;

    private void spawn(int slot, float s, float w, float dp) {
        gLive[slot] = true;
        gS[slot] = Math.max(0f, s);
        gSide[slot] = rnd.nextBoolean() ? 1f : -1f;
        final boolean inward = rnd.nextFloat() < .1f;
        gV[slot] = (inward ? -1f : 1f) * (12f + 48f * lv) * (1f + .3f * near(s)) * (.7f + .6f * rnd.nextFloat()) * dp; // [VOICE-RIM-NEAR] × (1 + 0.3·p)
        gDrift[slot] = (8f + 12f * rnd.nextFloat()) * dp;
        gAge[slot] = 0f;
        gLife[slot] = .5f + .5f * rnd.nextFloat();
        gSize[slot] = rnd.nextFloat() < .25f + .6f * lv ? 1 : 0; // 1.8 / 0.8 dp: bigger when louder
        final float c = rnd.nextFloat();
        gCol[slot] = c < .6f ? 0 : c < .92f ? 1 : 2;
        gA[slot] = Math.max(.25f, w);
    }

    /** outline point at path distance {@code s} from the right end, pushed {@code off} along the outward normal */
    private void outline(RectF r, float rad, float s, float side, float off) {
        final float cy = r.centerY(), cr = r.right - rad, arc = rad * 1.5708f;
        if (s < arc) {
            final float th = s / Math.max(rad, 1f);
            final float nx = (float) Math.cos(th), ny = (float) Math.sin(th) * -side;
            xy[0] = cr + (rad + off) * nx;
            xy[1] = cy + (rad + off) * ny;
        } else {
            xy[0] = cr - (s - arc);
            xy[1] = side > 0 ? r.top - off : r.bottom + off;
        }
    }

    private void drawGrains(Canvas canvas, RectF r, float rad, float k, long now, float dp) {
        final float dt = lastGrainMs == 0 ? 0f : Math.min(.05f, (now - lastGrainMs) / 1000f);
        lastGrainMs = now;
        final float L = r.width(), fadeLen = (.55f + .15f * lv) * L;
        fieldLen = Math.max(1f, L);
        if (lv > .06f && dt > 0f) { // speaking: 0 → 110 grains/s with the level
            emitAcc += 110f * lv * dt;
            while (emitAcc >= 1f) { emitAcc -= 1f; emit(fadeLen, dp); }
        } else {
            emitAcc = 0f;
        }
        boolean any = false;
        for (int b = 0; b < bucketN.length; b++) bucketN[b] = 0;
        for (int i = 0; i < GRAINS; i++) {
            if (!gLive[i]) continue;
            gAge[i] += dt;
            final float u = gAge[i] / gLife[i];
            if (u >= 1f) { gLive[i] = false; continue; }
            any = true;
            final float a = (1f - u) * (1f - u) * gA[i];
            if (a < .02f) continue;
            final float travel = (1f - (float) Math.exp(-3f * gAge[i])) / 3f; // decelerating
            final float off = Math.max(-2f * dp, gV[i] * travel); // inward grains stop at 2 dp
            final float s = gS[i] + gDrift[i] * gAge[i]; // slight leftward drift
            outline(r, rad, s, gSide[i], off);
            final int ab = a > .6f ? 2 : a > .3f ? 1 : 0;
            final int bi = (gCol[i] * AB + ab) * SB + gSize[i];
            final int n = bucketN[bi];
            bucket[bi][n * 2] = xy[0];
            bucket[bi][n * 2 + 1] = xy[1];
            bucketN[bi] = n + 1;
        }
        if (!any) return;
        for (int c = 0; c < CB; c++) for (int ab = 0; ab < AB; ab++) for (int sb = 0; sb < SB; sb++) {
            final int bi = (c * AB + ab) * SB + sb, n = bucketN[bi];
            if (n == 0) continue;
            grainPaint.setColor(PAL[c]);
            grainPaint.setAlpha((int) (255 * k * (ab == 2 ? .85f : ab == 1 ? .5f : .22f)));
            grainPaint.setStrokeWidth((sb == 1 ? 1.8f : .8f) * dp);
            canvas.drawPoints(bucket[bi], 0, n * 2, grainPaint);
        }
    }
}
