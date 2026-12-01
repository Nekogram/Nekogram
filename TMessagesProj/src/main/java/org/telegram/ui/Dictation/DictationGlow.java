// [DICTATION] The listening / enhancing glow of the input island: a luminous rim, a soft halo outside the glass, slow
// flowing blue · cyan · indigo light inside it (hot spots travelling around the rim, brighter with the voice level), an
// optional diagonal sweep for "Enhancing…", and fine drifting particles. AGSL RuntimeShader on API 33+, gradient + blur
// fallback below. Drawn by ChatInputViewsContainer right above the island's glass, under the text and buttons.
package org.telegram.ui.Dictation;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.BlendMode;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;

import java.util.Random;

public class DictationGlow {

    // ---- [DICT-NIGHT-HUE] user 11-12: Night voice-to-text follows the chat theme. The stock look (blue / cyan / violet) is
    // the base; a theme with another accent (the send button's colour) rotates the WHOLE Night palette by its hue offset from
    // the stock blue in HSV (saturation / value kept), so an orange theme gets orange / yellow / red light, a green one
    // green / azure, as bright and saturated as the stock. Grey / near-stock accents keep the stock blues.
    private static final float STOCK_HUE = 205f;
    private static float hueDeg;

    /** set from the theme's send colour (Night); 0 / a grey or stock-blue colour = the stock palette */
    public static void setNightAccent(int accent) {
        float deg = 0;
        if (accent != 0) {
            final float[] hsv = new float[3];
            Color.colorToHSV(accent | 0xFF000000, hsv);
            if (hsv[1] >= .25f && hsv[2] >= .25f) {
                deg = hsv[0] - STOCK_HUE;
                while (deg > 180) deg -= 360;
                while (deg < -180) deg += 360;
                if (Math.abs(deg) < 12) deg = 0;
            }
        }
        hueDeg = deg;
    }

    /** [DICT-NIGHT-HUE] a theme-neutral colour (e.g. the hint's blue-grey) given the theme's hue, saturation / value kept;
     *  identity for the stock theme */
    public static int nightHued(int color) {
        if (hueDeg == 0) return color;
        final float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = ((STOCK_HUE + hueDeg) % 360f + 360f) % 360f;
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    /** [DICT-NIGHT-HUE] changes whenever the theme's hue does (cache key) */
    public static float nightHueKey() {
        return hueDeg;
    }

    /** [DICT-NIGHT-HUE] the stardust's palette (Night / Day) in the theme's hues; null = the stock palette */
    public static int[] themeTones(boolean dark) {
        if (hueDeg == 0) return null;
        final int[] p = dark ? org.telegram.ui.Components.Stardust.darkPalette() : org.telegram.ui.Components.Stardust.lightPalette();
        for (int i = 0; i < p.length; i++) p[i] = nightTint(p[i]);
        return p;
    }

    /** [DICT-NIGHT-HUE] a stock (blue-based) colour re-hued for {@code accent}'s theme, independent of the dictation state
     *  (same rule as setNightAccent: grey / near-stock accents keep the stock colour) */
    public static int hueTo(int color, int accent) {
        if (accent == 0) return color;
        final float[] hsv = new float[3];
        Color.colorToHSV(accent | 0xFF000000, hsv);
        if (hsv[1] < .25f || hsv[2] < .25f) return color;
        float deg = hsv[0] - STOCK_HUE;
        while (deg > 180) deg -= 360;
        while (deg < -180) deg += 360;
        if (Math.abs(deg) < 12) return color;
        Color.colorToHSV(color, hsv);
        hsv[0] = ((hsv[0] + deg) % 360f + 360f) % 360f;
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    /** a stock Night colour → the theme's (identity for the stock theme) */
    public static int nightTint(int color) {
        if (hueDeg == 0) return color;
        final float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = ((hsv[0] + hueDeg) % 360f + 360f) % 360f;
        return Color.HSVToColor(Color.alpha(color), hsv);
    }

    private static final String SHADER =
        "uniform float2 uSize;\n" +
        "uniform float2 uOrigin;\n" +
        "uniform float uRadius;\n" +
        "uniform float uTime;\n" +
        "uniform float uIntensity;\n" +
        "uniform float uSweep;\n" +
        "uniform float uDark;\n" +
        "uniform float uHalo;\n" +
        "uniform float uDp;\n" +
        "uniform float uLevel;\n" +
        "uniform float uPulse;\n" +     // speech pulse: −1 = none, else 0..1 progress of a bright wave along the outline
        "uniform float uPulseAng;\n" +
        "uniform float3 uL0;\n" +   // light palette anchors (sea glass by default, derived from the chat theme)
        "uniform float3 uL1;\n" +
        "uniform float3 uL2;\n" +
        "uniform float3 uLHi;\n" +
        "uniform float uHaloW;\n" +   // Day constructor: halo width ×, halo strength ×, white lift, rim width ×, rim brightness ×
        "uniform float uHaloS;\n" +
        "uniform float uLift;\n" +
        "uniform float uRimW;\n" +
        "uniform float uRimB;\n" +
        "uniform float3 uRim;\n" +
        "uniform float uThin;\n" + // [DICT-NIGHT-THIN] 1 = a one-line field, 0 = two lines and taller (eased with the height)
        "uniform float uNStroke;\n" + // [VOICE-FIELD-GLOW-TUNE] Night only: rim stroke ×, glow (halo + inner band) ×, saturation ×
        "uniform float uNGlow;\n" +
        "uniform float uNSat;\n" +
        "uniform float uHue;\n" + // [DICT-NIGHT-HUE] Night: the theme's hue offset from the stock blue, in turns (0 = stock)
        "float3 hueShift(float3 c, float h) {\n" + // [DICT-NIGHT-HUE] rotate the hue, keep saturation / value (HSV)
        "  float mx = max(c.r, max(c.g, c.b)), mn = min(c.r, min(c.g, c.b)), d = mx - mn;\n" +
        "  if (d < 0.0001) return c;\n" +
        "  float hh = mx == c.r ? (c.g - c.b) / d : (mx == c.g ? 2.0 + (c.b - c.r) / d : 4.0 + (c.r - c.g) / d);\n" +
        "  hh = fract(hh / 6.0 + h);\n" +
        "  float3 k = clamp(abs(fract(hh + float3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);\n" +
        "  return mx * mix(float3(1.0), k, d / mx);\n" +
        "}\n" +
        "float sdRound(float2 p, float2 b, float r) {\n" +
        "  float2 q = abs(p) - b + r;\n" +
        "  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n" +
        "}\n" +
        // [DICT-NIGHT-SEAM] the rim hot spots / hue at an angle (the same formulas as below, reusable for blending)
        "float hotAt(float a, float t) {\n" +
        "  float h = 0.5 + 0.5 * sin(a * 2.0 + t * 1.15) * sin(a * 3.0 - t * 0.73 + 1.7);\n" +
        "  h = smoothstep(0.15, 1.0, h);\n" +
        "  return clamp(h * (0.75 + 0.6 * uLevel) + 0.12 * uLevel, 0.0, 1.0);\n" +
        "}\n" +
        "half4 main(float2 fc) {\n" +
        "  float2 hs = uSize * 0.5;\n" +
        "  float2 c = uOrigin + hs;\n" +
        "  float2 p = fc - c;\n" +
        "  float d = sdRound(p, hs, uRadius);\n" +
        "  float t = uTime;\n" + // (wave speed is applied to uTime on the CPU)
        "  float2 uv = (fc - uOrigin) / max(uSize.y, 1.0);\n" +
        "  float ang = atan(p.y / max(hs.y, 1.0), p.x / max(hs.x, 1.0));\n" +
        // hot spots travelling around the rim
        "  float hot = 0.5 + 0.5 * sin(ang * 2.0 + t * 1.15) * sin(ang * 3.0 - t * 0.73 + 1.7);\n" +
        "  hot = smoothstep(0.15, 1.0, hot);\n" +
        "  hot = clamp(hot * (0.75 + 0.6 * uLevel) + 0.12 * uLevel, 0.0, 1.0);\n" +
        // palette
        "  float3 cA = mix(uL0, float3(0.12, 0.40, 1.0), uDark);\n" +
        "  float3 cB = mix(uL1, float3(0.22, 0.86, 1.0), uDark);\n" +
        "  float3 cC = mix(uL2, float3(0.43, 0.33, 1.0), uDark);\n" +
        // [DICT-DAY-STILL] user 11-11, Day: the hues don't travel around the field — each side keeps its own wallpaper tone
        // (the colour clock runs in Night only; the halo's wave / pulse still move)
        "  float tc = t * uDark;\n" +
        "  float3 col = mix(cA, cB, 0.5 + 0.5 * sin(ang * 1.0 + tc * 0.9));\n" +
        "  col = mix(col, cC, 0.5 + 0.5 * sin(ang * 2.0 - tc * 0.6 + uv.x * 1.3));\n" +
        "  float dO = max(d, 0.0), dI = min(d, 0.0);\n" +
        // [DICT-DAY-OUTSIDE] user 11-11, Day: the glow lives outside the field (a stronger, cleaner halo, half the white
        // lift), the inside is clean white with only a thin light rim. [DICT-AA] user 11-11: both sides are computed and blended over ~1.4 dp across the edge (was a hard
        // if/else at d = 0: jagged, unsmoothed pixels along the field border in Day)
        "  float aO = 0.0; float3 cO = col;\n" +
        "  {\n" +
        // Light: a tighter, richer halo (no milky haze over the page); Dark unchanged
        "    float hw = mix(uHaloW, 1.0, uDark), hsx = mix(uHaloS, 1.0, uDark);\n" +
        "    float wav = 1.0 + (1.0 - uDark) * 0.40 * sin(ang * 3.0 + t * 1.3) * sin(ang * 2.0 - t * 0.8 + 1.1);\n" + // [DICT-DAY-WAVE] Day: the halo's reach waves along the outline
        "    float halo = exp(-dO / (uHalo * mix(0.22, 0.36, uDark) * hw * wav)) * (mix(0.58, 0.22, uDark) + mix(0.42, 0.78, uDark) * hot);\n" + // Light: emits outward
        "    halo *= 1.0 - smoothstep(uHalo * 0.7 * hw, uHalo * hw, dO);\n" +
        "    aO = clamp(halo * mix(1.0 + 0.35 * uLevel, 0.85, uDark) * hsx, 0.0, 1.0);\n" + // [DICT-DAY-VOICE] Day: calmer at rest, brighter with the voice
        // Day: a soft white LIFT halo underneath the coloured one (separates the field from busy wallpaper)
        "    float lift = (1.0 - uDark) * 0.5 * uLift * exp(-dO / (uHalo * 0.32 * hw)) * (1.0 - smoothstep(uHalo * 0.8 * hw, uHalo * 1.1 * hw, dO));\n" +
        "    cO = (cO * aO + float3(1.0) * lift * (1.0 - aO)) / max(aO + lift * (1.0 - aO), 0.0001);\n" +
        "    aO = aO + lift * (1.0 - aO);\n" +
        // [DICT-DAY-BORDER] user 11-11, Day: one gradient glow around the field with a small neat DARKENED border right on
        // the edge (the glow's own hue, deeper) — the field keeps its full size, the boundary still reads crisp
        "    float qb = dO / (0.6 * uDp);\n" +
        "    float bline = (1.0 - uDark) * exp(-qb * qb) * 0.26;\n" +
        "    float3 bc = mix(col, uRim, 0.5) * 0.72;\n" +
        "    cO = (cO * aO + bc * bline) / max(aO + bline, 0.0001);\n" +
        "    aO = min(1.0, aO + bline);\n" +
        "    aO *= mix(1.0, uNGlow, uDark);\n" + // [VOICE-FIELD-GLOW-TUNE]
        "  }\n" +
        "  float aI = 0.0; float3 cI = col;\n" +
        // [DICT-NIGHT-SEAM] user 11-12, Night: the angle from the field's centre flips from the top edge's to the bottom
        // edge's across its middle line, so the hues / hot spots met there in a hard seam. Away from the rim the inside now
        // blends the top and bottom edges' values smoothly across the middle (right at the rim: the true angle, so it still
        // meets the outer halo exactly). Day unchanged.
        "  {\n" +
        "    float mI = smoothstep(0.0, 9.0 * uDp, -dI) * uDark * 0.55;\n" + // user 11-12: a middle ground — keep most of the original aurora, only soften the seam
        "    if (mI > 0.0) {\n" +
        "      float wy = smoothstep(-0.35 * hs.y, 0.35 * hs.y, p.y);\n" +
        "      float aN = atan(-1.0, p.x / max(hs.x, 1.0)), aS = atan(1.0, p.x / max(hs.x, 1.0));\n" +
        "      float hb = mix(hotAt(aN, t), hotAt(aS, t), wy);\n" +
        "      float3 cN = mix(mix(cA, cB, 0.5 + 0.5 * sin(aN + tc * 0.9)), cC, 0.5 + 0.5 * sin(aN * 2.0 - tc * 0.6 + uv.x * 1.3));\n" +
        "      float3 cS = mix(mix(cA, cB, 0.5 + 0.5 * sin(aS + tc * 0.9)), cC, 0.5 + 0.5 * sin(aS * 2.0 - tc * 0.6 + uv.x * 1.3));\n" +
        "      hot = mix(hot, hb, mI);\n" +
        "      col = mix(col, mix(cN, cS, wy), mI);\n" +
        "    }\n" +
        "  }\n" +
        "  {\n" +
        "    float rim = exp(dI / (mix(0.9 * uRimW, 1.4, uDark) * uDp)) * (mix(0.62, 0.45, uDark) + mix(0.38, 0.55, uDark) * hot) * mix(uRimB, 1.0, uDark);\n" +
        // [DICT-NIGHT-THIN] user 11-12: the inner band also counts the OPPOSITE edge (top + bottom bands add up smoothly) — with
        // the nearest edge only, the two bands met in a hard crease along the middle of a short field
        "    float band = (exp(dI / (11.0 * uDp)) + exp(-(2.0 * hs.y + dI) / (11.0 * uDp))) * (0.25 + 0.75 * hot);\n" +
        "    float n = sin(uv.x * 3.1 + t * 0.8 + sin(uv.y * 4.0 - t * 0.5) * 1.2) * sin(uv.y * 5.0 - t * 0.6 + sin(uv.x * 2.3 + t * 0.4) * 1.4);\n" +
        "    n = 0.5 + 0.5 * n; n = n * n;\n" +
        // Light is RIM-LED: a crisp luminous rim + a second, slightly wider rim glow; the interior stays clean white
        // glass (only a ≤ 5.5 % tint that fades inward from the rim — no flowing blobs over the text). Dark unchanged.
        "    float inner = n * mix(0.0, 0.20, uDark) * (0.7 + 0.5 * uLevel);\n" + // Light: a clean inside, no flows
        "    float rim2 = exp(dI / (mix(1.8, 2.2, uDark) * uDp)) * (0.5 + 0.5 * hot);\n" +
        // [DICT-NIGHT-THIN] Night, one-line field: the inside glow + the clouds calmer (they crowd its middle); back to full
        // as the field grows to two lines, following its height (no step)
        "    float thinK = 1.0 - 0.45 * uThin * uDark;\n" +
        "    aI = rim * mix(0.22, 0.95, uDark) * mix(1.0, uNStroke, uDark) + rim2 * mix(0.02, 0.0, uDark) + (band * mix(0.0, 0.42, uDark) * mix(1.0, uNGlow, uDark) + inner) * thinK;\n" + // [VOICE-FIELD-GLOW-TUNE] × // Light: no inward smear
        "    cI = mix(col, mix(uLHi, float3(0.86, 0.95, 1.0), uDark), clamp(rim, 0.0, 1.0) * mix(0.12, 0.55, uDark));\n" +
        "    cI = mix(cI, uRim, (1.0 - uDark) * clamp(rim * 1.2, 0.0, 1.0) * 0.85);\n" + // Day: the rim in its own, deeper colour
        // Light: a brighter, cleaner field — a luminous white fill under the vivid flows (away from the rim)
        "    float wf = (1.0 - uDark) * 0.55 * (1.0 - clamp(rim * 1.3 + rim2 * 0.6, 0.0, 1.0));\n" +
        "    cI = (cI * aI + float3(1.0) * wf) / max(aI + wf, 0.0001);\n" +
        "    aI += wf;\n" +
        // Light: a crisp, bright inner rim line ~1.7 dp inside the edge (pale tint) — the boundary reads clearly
        "    float ql = (dI + 1.4 * uDp) / (0.6 * uDp);\n" +
        "    float hl = (1.0 - uDark) * exp(-ql * ql) * 0.6;\n" +
        "    float3 hlc = mix(uLHi, float3(1.0), 0.35);\n" +
        "    cI = (cI * aI + hlc * hl) / max(aI + hl, 0.0001);\n" +
        "    aI = min(1.0, aI + hl);\n" +
        "  }\n" +
        "  float kx = smoothstep(-0.7 * uDp, 0.7 * uDp, d);\n" +
        "  float a = mix(aI, aO, kx);\n" +
        "  float3 outc = (cI * aI * (1.0 - kx) + cO * aO * kx) / max(a, 0.0001);\n" +
        "  if (uPulse >= 0.0) {\n" +
        // a lighter wave (~30 % of the perimeter, soft falloff) travels ~0.6 turn along the border, blooming, then fades
        "    float head = uPulseAng + uPulse * 3.77;\n" +
        "    float da = abs(mod(ang - head + 3.14159, 6.28318) - 3.14159);\n" +
        "    float seg = exp(-da * da / 0.8) * sin(uPulse * 3.14159);\n" +
        // confined to the rim stroke: a gentle brightening along the outline, no bloom outside it
        "    float edge = exp(-abs(d) / (1.6 * uDp));\n" +
        "    float pa = seg * edge * 0.38;\n" +
        "    outc = mix(outc, mix(uLHi, float3(0.80, 0.93, 1.0), uDark), clamp(pa / max(a + pa, 0.0001), 0.0, 1.0));\n" +
        "    a += pa;\n" +
        "  }\n" +
        "  if (uSweep >= 0.0) {\n" +
        // the iPhone "Enhancing…" band: slanted (top leads), cyan-white core, blue edges, a purple haze trailing behind
        "    float x = (fc.x - uOrigin.x) / max(uSize.x, 1.0);\n" +
        "    float pos = mix(-0.35, 1.35, uSweep);\n" +
        "    float k = (x - pos + (fc.y - c.y) / max(uSize.x, 1.0) * 0.9) / 0.15;\n" +
        "    float core = exp(-k * k * 1.6);\n" +
        "    float body = exp(-k * k * 0.22);\n" +
        "    float trail = k < 0.0 ? exp(k * 0.32) * (1.0 - exp(-k * k * 0.5)) : 0.0;\n" +
        "    float inside = 1.0 - smoothstep(-1.0, 1.0, d);\n" +
        "    float near = exp(-max(d, 0.0) / (uHalo * 0.3));\n" +
        "    float m = inside * mix(0.22, 1.0, uDark) + 0.6 * near * (1.0 - inside);\n" +
        "    float3 cBand = mix(uL0, float3(0.18, 0.55, 1.0), uDark);\n" +
        "    float3 cCore = mix(uLHi, float3(0.62, 0.95, 1.0), uDark);\n" +
        "    float3 cTrail = mix(uL2, float3(0.42, 0.30, 0.95), uDark);\n" +
        "    float aB = body * 0.30 * m, aC = core * mix(0.30, 0.34, uDark) * m, aT = trail * mix(0.20, 0.26, uDark) * m;\n" +
        "    float sa = aB + aC + aT;\n" +
        "    float3 sc = (cBand * aB + cCore * aC + cTrail * aT) / max(sa, 0.0001);\n" +
        "    outc = mix(outc, sc, clamp(sa / max(a + sa, 0.0001), 0.0, 1.0));\n" +
        "    a += sa;\n" +
        "  }\n" +
        "  if (uDark > 0.5 && uHue != 0.0) outc = hueShift(clamp(outc, 0.0, 1.0), uHue);\n" + // [DICT-NIGHT-HUE]
        "  if (uDark > 0.5 && uNSat != 1.0) { float lu = dot(outc, float3(0.299, 0.587, 0.114)); outc = clamp(mix(float3(lu), outc, uNSat), 0.0, 1.0); }\n" + // [VOICE-FIELD-GLOW-TUNE]
        "  a = clamp(a * uIntensity, 0.0, 1.0);\n" +
        "  return half4(half3(outc * a), half(a));\n" +
        "}\n";

    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Object shader; // RuntimeShader
    private final Paint fallbackHalo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix fallbackMatrix = new Matrix();
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();
    private boolean dark = true;
    private final long t0 = SystemClock.uptimeMillis();

    // sparkles: fixed pool, no per-frame allocation
    private static final int MAX_PARTICLES = 140;
    private final float[] px = new float[MAX_PARTICLES], py = new float[MAX_PARTICLES];
    private final float[] vx = new float[MAX_PARTICLES], vy = new float[MAX_PARTICLES];
    private final float[] life = new float[MAX_PARTICLES], age = new float[MAX_PARTICLES];
    private final float[] size = new float[MAX_PARTICLES], phase = new float[MAX_PARTICLES];
    private final int[] tone = new int[MAX_PARTICLES];
    private final boolean[] alive = new boolean[MAX_PARTICLES];
    private final Random random = new Random();
    private long lastFrame;
    private float sweepEmit, rimEmit;
    private final android.graphics.Path clip = new android.graphics.Path();
    private final RectF lastBubble = new RectF();

    public DictationGlow() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                final RuntimeShader s = new RuntimeShader(SHADER);
                shader = s;
                shaderPaint.setShader(s);
            } catch (Throwable e) {
                shader = null;
            }
        }
        fallbackHalo.setStyle(Paint.Style.STROKE);
        fallbackRim.setStyle(Paint.Style.STROKE);
    }

    // light palette: aqua → sea green → sky blue, mint highlight (Day theme default)
    private final float[] light = {
        0.08f, 0.73f, 0.76f,   // deeper aqua
        0.10f, 0.74f, 0.52f,   // deeper sea green
        0.19f, 0.60f, 0.93f,   // deeper sky blue
        0.72f, 0.98f, 0.90f,   // mint highlight
    };
    private final int[] lightSpark = {0xFF14B3B6, 0xFF1FB487, 0xFF2D9FE3};

    /**
     * Light palette from the chat theme: the standard blue accent (hue ≈ 190–225°) keeps the sea-glass default; other
     * accents rotate the three anchors around their own hue so the glow harmonises with that theme.
     */
    private final int[] dayPal = new int[7]; // halo A, B, C, highlight, RIM, button teal, button blue

    /** [DICTATION] Day palette from the glow constructor (wallpaper average + accent → OKLCH palette). */
    public void setDayPalette(int wallpaperAvg, int accent) {
        DictationGlowConfig.resolve(wallpaperAvg, accent, dayPal);
        for (int i = 0; i < 3; i++) {
            light[i * 3] = Color.red(dayPal[i]) / 255f;
            light[i * 3 + 1] = Color.green(dayPal[i]) / 255f;
            light[i * 3 + 2] = Color.blue(dayPal[i]) / 255f;
            lightSpark[i] = dayPal[i];
        }
        light[9] = Color.red(dayPal[3]) / 255f;
        light[10] = Color.green(dayPal[3]) / 255f;
        light[11] = Color.blue(dayPal[3]) / 255f;
    }

    /** The resolved Day anchors (A, B, C, highlight) — for the dependent elements. */
    public int[] getDayPalette() {
        return dayPal;
    }

    public void setLightAccent(int accent) {
        final float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        final float h = hsv[0];
        final float[] hues;
        if (hsv[1] < 0.25f || (h >= 190 && h <= 228)) {
            hues = new float[]{181, 163, 203};
        } else {
            hues = new float[]{h - 22, h - 45, h + 8};
        }
        final float[] sat = {1.0f, 0.96f, 0.92f}, val = {0.80f, 0.72f, 0.94f}; // richer, deeper (contrast on the light page)
        for (int i = 0; i < 3; i++) {
            final int c = Color.HSVToColor(new float[]{(hues[i] + 360) % 360, sat[i], val[i]});
            light[i * 3] = Color.red(c) / 255f;
            light[i * 3 + 1] = Color.green(c) / 255f;
            light[i * 3 + 2] = Color.blue(c) / 255f;
            lightSpark[i] = Color.HSVToColor(new float[]{(hues[i] + 360) % 360, 0.95f, 0.70f});
        }
        final int hi = Color.HSVToColor(new float[]{(hues[1] + 360) % 360, 0.45f, 1f});
        light[9] = Color.red(hi) / 255f;
        light[10] = Color.green(hi) / 255f;
        light[11] = Color.blue(hi) / 255f;
    }

    private float pulse = -1f, pulseAng;

    /** [DICTATION] speech-onset wave along the outline: progress 0..1, or −1 when none. */
    public void setPulse(float progress, float startAngle) {
        pulse = progress;
        pulseAng = startAngle;
    }

    /**
     * [DICTATION] The border gradient's colour at a point (same formula / clock as the shader's rim colour), for icons
     * that pick up the border light. {@code bubble} = the field's rect in the same coordinates. Allocation-free.
     */
    public int borderColorAt(float x, float y, RectF bubble) {
        if (bubble == null || bubble.width() <= 0 || bubble.height() <= 0) return 0;
        final float t = ((SystemClock.uptimeMillis() - t0) % 3_600_000L) / 1000f * (dark ? 1f : DictationGlowConfig.get(DictationGlowConfig.SPEED));
        final float hx = bubble.width() / 2f, hy = bubble.height() / 2f;
        final float px = x - bubble.centerX(), py = y - bubble.centerY();
        final float ang = (float) Math.atan2(py / Math.max(hy, 1f), px / Math.max(hx, 1f));
        final float ux = (x - bubble.left) / Math.max(bubble.height(), 1f);
        float ar, ag, ab, br, bg, bb, cr, cg, cb;
        if (dark) {
            ar = .12f; ag = .40f; ab = 1f; br = .22f; bg = .86f; bb = 1f; cr = .43f; cg = .33f; cb = 1f;
        } else {
            ar = light[0]; ag = light[1]; ab = light[2]; br = light[3]; bg = light[4]; bb = light[5]; cr = light[6]; cg = light[7]; cb = light[8];
        }
        final float m1 = .5f + .5f * (float) Math.sin(ang + t * .9f);
        final float m2 = .5f + .5f * (float) Math.sin(ang * 2f - t * .6f + ux * 1.3f);
        final float r = (ar + (br - ar) * m1), g = (ag + (bg - ag) * m1), b = (ab + (bb - ab) * m1);
        final float rr = r + (cr - r) * m2, gg = g + (cg - g) * m2, bbb = b + (cb - b) * m2;
        final int out = Color.rgb(Math.round(Math.min(1f, rr) * 255), Math.round(Math.min(1f, gg) * 255), Math.round(Math.min(1f, bbb) * 255));
        return dark ? nightTint(out) : out; // [DICT-NIGHT-HUE]
    }

    // [VOICE-FIELD-GLOW-TUNE] Night-only multipliers (1 = the dictation's own look; the voice field sets its calmer ones)
    private float nStroke = 1f, nGlow = 1f, nSat = 1f;
    /** [VOICE-FIELD-RIM-STILL] Day: the bright rim's strength (1 = as tuned). The voice field takes it to 0 while an
     *  Enhance / style runs, so the band doesn't flash along the outline (it read as a glint). */
    public float dayRimK = 1f;

    public void setNightTune(float stroke, float glow, float saturation) {
        nStroke = stroke;
        nGlow = glow;
        nSat = saturation;
    }

    public void setDark(boolean dark) {
        if (this.dark == dark) return;
        this.dark = dark;
    }

    /**
     * @param bubble    the island's visible rect
     * @param intensity 0..1 overall
     * @param sweep     -1 = none, else 0..1 progress of the "Enhancing…" sweep
     * @param level     0..1 voice level
     */
    public void draw(Canvas canvas, RectF bubble, float radius, float intensity, float sweep, float level) {
        if (intensity <= 0.001f || bubble.width() <= 0 || bubble.height() <= 0) {
            lastFrame = 0;
            return;
        }
        // wave speed (Day constructor) scales the shader clock; Dark keeps 1×
        final float time = ((SystemClock.uptimeMillis() - t0) % 3_600_000L) / 1000f * (dark ? 1f : DictationGlowConfig.get(DictationGlowConfig.SPEED));
        final float halo = dp(26) + (dark ? dp(4) : dp(10)) * Math.max(0f, Math.min(1f, level)); // louder voice → the glow reaches further (Day: more, [DICT-DAY-VOICE])
        if (shader != null && Build.VERSION.SDK_INT >= 33) {
            final RuntimeShader s = (RuntimeShader) shader;
            s.setFloatUniform("uSize", bubble.width(), bubble.height());
            s.setFloatUniform("uOrigin", bubble.left, bubble.top);
            s.setFloatUniform("uRadius", Math.min(radius, bubble.height() / 2f));
            s.setFloatUniform("uTime", time);
            s.setFloatUniform("uIntensity", intensity);
            s.setFloatUniform("uSweep", sweep);
            s.setFloatUniform("uDark", dark ? 1f : 0f);
            final float thinT = Math.max(0f, Math.min(1f, (bubble.height() - dp(52)) / (float) (dp(70) - dp(52))));
            s.setFloatUniform("uHue", hueDeg / 360f);
            s.setFloatUniform("uNStroke", nStroke); // [VOICE-FIELD-GLOW-TUNE]
            s.setFloatUniform("uNGlow", nGlow);
            s.setFloatUniform("uNSat", nSat);
            s.setFloatUniform("uThin", 1f - thinT * thinT * (3f - 2f * thinT)); // [DICT-NIGHT-THIN] smoothstep 52 → 70 dp
            s.setFloatUniform("uHalo", halo);
            s.setFloatUniform("uDp", AndroidUtilities.density);
            s.setFloatUniform("uLevel", level);
            s.setFloatUniform("uPulse", pulse);
            s.setFloatUniform("uPulseAng", pulseAng);
            s.setFloatUniform("uL0", light[0], light[1], light[2]);
            s.setFloatUniform("uL1", light[3], light[4], light[5]);
            s.setFloatUniform("uL2", light[6], light[7], light[8]);
            s.setFloatUniform("uLHi", light[9], light[10], light[11]);
            s.setFloatUniform("uHaloW", DictationGlowConfig.get(DictationGlowConfig.HALO_WIDTH));
            s.setFloatUniform("uHaloS", DictationGlowConfig.get(DictationGlowConfig.HALO_STRENGTH));
            s.setFloatUniform("uLift", DictationGlowConfig.get(DictationGlowConfig.LIFT));
            s.setFloatUniform("uRimW", DictationGlowConfig.get(DictationGlowConfig.RIM_WIDTH));
            s.setFloatUniform("uRimB", DictationGlowConfig.get(DictationGlowConfig.RIM_BRIGHTNESS) * (dark ? 1f : dayRimK));
            s.setFloatUniform("uRim", Color.red(dayPal[4]) / 255f, Color.green(dayPal[4]) / 255f, Color.blue(dayPal[4]) / 255f);
            shaderPaint.setBlendMode(dark ? BlendMode.PLUS : BlendMode.SRC_OVER);
            canvas.drawRect(bubble.left - halo, bubble.top - halo, bubble.right + halo, bubble.bottom + halo, shaderPaint);
        } else {
            drawFallback(canvas, bubble, radius, intensity, sweep, level, time);
        }
        drawParticles(canvas, bubble, radius, intensity, sweep, level);
    }

    private void drawFallback(Canvas canvas, RectF bubble, float radius, float intensity, float sweep, float level, float time) {
        final int c1 = dark ? nightTint(0xFF1F6BFF) : 0xFF2EC4C6, c2 = dark ? nightTint(0xFF38D8FF) : 0xFF3CC9A0, c3 = dark ? nightTint(0xFF6E55FF) : 0xFF4FB3F0; // [DICT-NIGHT-HUE]
        final LinearGradient g = new LinearGradient(0, 0, bubble.width(), 0, new int[]{c1, c2, c3, c1}, null, Shader.TileMode.MIRROR);
        fallbackMatrix.reset();
        fallbackMatrix.postRotate(time * 40f, bubble.width() / 2f, bubble.height() / 2f);
        fallbackMatrix.postTranslate(bubble.left, bubble.top);
        g.setLocalMatrix(fallbackMatrix);
        fallbackHalo.setShader(g);
        fallbackHalo.setStrokeWidth(dp(10));
        fallbackHalo.setMaskFilter(new BlurMaskFilter(dp(12), BlurMaskFilter.Blur.NORMAL));
        fallbackHalo.setAlpha((int) (255 * Math.min(1f, intensity * (dark ? .7f * nGlow : .45f) * (0.8f + 0.2f * level)))); // [VOICE-FIELD-GLOW-TUNE]
        canvas.drawRoundRect(bubble, radius, radius, fallbackHalo);
        fallbackRim.setShader(g);
        fallbackRim.setStrokeWidth(dp(1.3f));
        fallbackRim.setAlpha((int) (255 * Math.min(1f, intensity * .9f * (dark ? nStroke : dayRimK)))); // [VOICE-FIELD-GLOW-TUNE] [VOICE-FIELD-RIM-STILL]
        tmp.set(bubble);
        tmp.inset(dp(.6f), dp(.6f));
        canvas.drawRoundRect(tmp, radius, radius, fallbackRim);
    }

    private int freeSlot() {
        int oldest = 0;
        float best = -1;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (!alive[i]) return i;
            final float u = age[i] / life[i];
            if (u > best) {
                best = u;
                oldest = i;
            }
        }
        return oldest;
    }

    private void spawnAt(float x, float y, float vxx, float vyy, float lifeS, float sizeDp) {
        final int i = freeSlot();
        px[i] = x;
        py[i] = y;
        vx[i] = vxx;
        vy[i] = vyy;
        life[i] = lifeS;
        age[i] = 0;
        size[i] = dp(sizeDp);
        phase[i] = random.nextFloat() * 6.28f;
        tone[i] = random.nextInt(3);
        alive[i] = true;
    }

    /** A few sparkles where a word just started forming (container coordinates, the word's box). */
    public void emitWord(float left, float top, float right, float bottom, float level) {
        final int n = 2 + (int) (level * 2.5f) + (random.nextFloat() < .5f ? 1 : 0);
        for (int k = 0; k < n; k++) {
            final float x = left + random.nextFloat() * Math.max(1, right - left);
            final float y = top + (0.15f + random.nextFloat() * 0.85f) * (bottom - top);
            final float sp = dp(3 + random.nextFloat() * 7);
            final double ang = -Math.PI / 2 + (random.nextFloat() - .5f) * 2.2f;
            spawnAt(x, y, (float) Math.cos(ang) * sp, (float) Math.sin(ang) * sp, .45f + random.nextFloat() * .55f, .55f + random.nextFloat() * .5f);
        }
    }

    private void spawnRim(RectF b, float level) {
        // [DICTATION] ambient pollen: anywhere along the field's BORDER band (0–5 dp inside the outline, where the glow
        // lives — never over the text), slow drift, small, long soft life
        final float w = b.width(), h = b.height();
        final float per = 2f * (w + h);
        float s0 = random.nextFloat() * per;
        final float in = dp(1) + random.nextFloat() * dp(4);
        float x, y;
        if (s0 < w) { x = b.left + s0; y = b.top + in; }
        else if ((s0 -= w) < h) { x = b.right - in; y = b.top + s0; }
        else if ((s0 -= h) < w) { x = b.right - s0; y = b.bottom - in; }
        else { s0 -= w; x = b.left + in; y = b.bottom - s0; }
        x = Math.max(b.left + dp(10), Math.min(b.right - dp(10), x));
        y = Math.max(b.top + dp(2), Math.min(b.bottom - dp(2), y));
        final float sp = dp(1.5f + random.nextFloat() * 3.5f);
        final double ang = random.nextFloat() * Math.PI * 2;
        spawnAt(x, y, (float) Math.cos(ang) * sp, (float) Math.sin(ang) * sp - dp(1), .9f + random.nextFloat() * 1.1f, .3f + random.nextFloat() * .38f);
    }

    private float pulseEmit;

    private void spawnPulseSpark(RectF b) {
        // the head on the outline (same angle parametrisation as the shader), a little behind it along the tail
        final float head = pulseAng + pulse * 3.77f - random.nextFloat() * .5f;
        final float c = (float) Math.cos(head), sn = (float) Math.sin(head);
        final float k = 1f / Math.max(Math.abs(c), Math.abs(sn)); // onto the rect's border
        final float x = b.centerX() + c * k * b.width() / 2f, y = b.centerY() + sn * k * b.height() / 2f;
        final float px = Math.max(b.left + dp(6), Math.min(b.right - dp(6), x)), py = Math.max(b.top + dp(1), Math.min(b.bottom - dp(1), y));
        final float sp = dp(4 + random.nextFloat() * 8);
        // outward (normal ≈ (c, s)) and backward along the tangent (−(−s, c))
        spawnAt(px, py, (c * .6f + sn * .8f) * sp, (sn * .6f - c * .8f) * sp, .4f + random.nextFloat() * .3f, .3f + random.nextFloat() * .35f);
    }

    private void spawnSweep(RectF b, float sweep) {
        // born in the band, left behind as it moves on (the trail on the iPhone)
        final float yN = random.nextFloat();
        final float y = b.top + dp(4) + yN * (b.height() - dp(8));
        final float pos = b.left + (-0.35f + 1.7f * sweep) * b.width();
        final float x = pos - (y - b.centerY()) * 0.9f - random.nextFloat() * dp(70) + dp(12);
        final float sp = dp(2 + random.nextFloat() * 6);
        spawnAt(x, y, (random.nextFloat() - .3f) * sp, (random.nextFloat() - .5f) * sp, .35f + random.nextFloat() * .45f, .32f + random.nextFloat() * .45f);
    }

    private void drawParticles(Canvas canvas, RectF b, float radius, float intensity, float sweep, float level) {
        final long now = SystemClock.uptimeMillis();
        final float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (intensity > .3f) {
            if (sweep >= 0 && sweep > .05f && sweep < .95f) {
                sweepEmit += dt * 95f; // denser, finer sparkle in the wider band
                while (sweepEmit >= 1f) {
                    sweepEmit -= 1f;
                    spawnSweep(b, sweep);
                }
            }
            // sparks trailing the speech pulse's head along the border (shared pool)
            if (pulse >= 0f) {
                pulseEmit += dt * 32f * (float) Math.sin(pulse * Math.PI); // a thin trail
                while (pulseEmit >= 1f) {
                    pulseEmit -= 1f;
                    spawnPulseSpark(b);
                }
            }
            // a gentle trickle with the voice
            // soft random rhythm (Poisson-ish via the random lives / positions), a little more sparkle with the voice
            rimEmit += dt * (sweep >= 0 ? 2f : 3.6f + 3f * level) * (.6f + .8f * random.nextFloat());
            while (rimEmit >= 1f) {
                rimEmit -= 1f;
                spawnRim(b, level);
            }
        }
        if (!lastBubble.equals(b)) {
            lastBubble.set(b);
            clip.rewind();
            clip.addRoundRect(b, radius, radius, android.graphics.Path.Direction.CW);
        }
        if (!dark) drawDust(canvas, b, radius, intensity, level, dt); // [DICT-DUST]
        canvas.save();
        canvas.clipPath(clip);
        for (int i = 0; i < MAX_PARTICLES; i++) {
            if (!alive[i]) continue;
            age[i] += dt;
            if (age[i] >= life[i]) {
                alive[i] = false;
                continue;
            }
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
            vx[i] *= 1f - .8f * dt;
            vy[i] *= 1f - .8f * dt;
            final float u = age[i] / life[i];
            // pop in fast, hold, fade out; crisp twinkle
            float a = Math.min(1f, u / .12f) * (1f - u * u);
            a *= 0.6f + 0.4f * (float) Math.sin(phase[i] + age[i] * 14f);
            a *= intensity;
            if (a <= 0.02f) continue;
            final int core, halo;
            if (dark) {
                core = nightTint(tone[i] == 0 ? 0xFFFFFFFF : (tone[i] == 1 ? 0xFFBFE6FF : 0xFFD2C4FF)); // white / blue / violet [DICT-NIGHT-HUE]
                halo = nightTint(tone[i] == 2 ? 0xFF9A7BFF : 0xFF6FB6FF);
            } else {
                core = lightSpark[tone[i]];
                halo = 0xFF9FF0DA;
            }
            // soft halo, then a crisp core
            particlePaint.setColor(halo);
            particlePaint.setAlpha((int) (255 * a * (dark ? .22f : .18f)));
            canvas.drawCircle(px[i], py[i], size[i] * 2.4f, particlePaint);
            particlePaint.setColor(core);
            particlePaint.setAlpha((int) (255 * Math.min(1f, a * (dark ? 1f : .85f))));
            canvas.drawCircle(px[i], py[i], size[i], particlePaint);
        }
        canvas.restore();
    }

    // [DICT-DUST] user 11-11, Day: micro dust shed by the glow — tiny grains leave the outline, most drifting OUT into the
    // halo (palette tones), some a little IN (lighter, clipped to the field); more with the voice
    private static final int MAX_DUST = 140;
    private final float[] dX = new float[MAX_DUST], dY = new float[MAX_DUST], dVX = new float[MAX_DUST], dVY = new float[MAX_DUST],
        dAge = new float[MAX_DUST], dLife = new float[MAX_DUST], dSize = new float[MAX_DUST], dPh = new float[MAX_DUST];
    private final int[] dTone = new int[MAX_DUST];
    private final boolean[] dAlive = new boolean[MAX_DUST], dIn = new boolean[MAX_DUST];
    private float dustEmit;

    private void spawnDust(RectF b, float radius) {
        int i = -1;
        for (int k = 0; k < MAX_DUST; k++) if (!dAlive[k]) { i = k; break; }
        if (i < 0) return;
        final float r = Math.min(radius, b.height() / 2f);
        final float straight = Math.max(0f, b.width() - 2 * r);
        final float per = 2 * straight + (float) (2 * Math.PI * r);
        float s = random.nextFloat() * per, x, y, nx, ny;
        if (s < straight) { x = b.left + r + s; y = b.top; nx = 0; ny = -1; }
        else if ((s -= straight) < straight) { x = b.right - r - s; y = b.bottom; nx = 0; ny = 1; }
        else {
            s -= straight;
            final double ang = s / r; // around both ends: right end then left end
            final boolean right = ang < Math.PI;
            final double a = right ? -Math.PI / 2 + ang : Math.PI / 2 + (ang - Math.PI);
            final float cx = right ? b.right - r : b.left + r, cy = b.centerY();
            nx = (float) Math.cos(a); ny = (float) Math.sin(a);
            x = cx + nx * r; y = cy + ny * r;
        }
        final boolean in = random.nextFloat() < .3f;
        final float sp = AndroidUtilities.dp(in ? 3 + 4 * random.nextFloat() : 6 + 12 * random.nextFloat());
        final float tang = (random.nextFloat() - .5f) * AndroidUtilities.dp(6);
        dX[i] = x; dY[i] = y;
        dVX[i] = (in ? -nx : nx) * sp + (-ny) * tang;
        dVY[i] = (in ? -ny : ny) * sp + nx * tang;
        dAge[i] = 0; dLife[i] = 1.1f + 1.2f * random.nextFloat();
        dSize[i] = AndroidUtilities.dpf2(.55f + .6f * random.nextFloat());
        dPh[i] = random.nextFloat() * 6.28f;
        dTone[i] = random.nextInt(3);
        dIn[i] = in;
        dAlive[i] = true;
    }

    private void drawDust(Canvas canvas, RectF b, float radius, float intensity, float level, float dt) {
        if (intensity > .3f) {
            dustEmit += dt * (30f + 55f * level); // [DICT-DUST] user 11-11: many more, more with the voice
            while (dustEmit >= 1f) { dustEmit -= 1f; spawnDust(b, radius); }
        }
        for (int pass = 0; pass < 2; pass++) { // 0: outside (unclipped), 1: inside (clipped to the field)
            if (pass == 1) { canvas.save(); canvas.clipPath(clip); }
            for (int i = 0; i < MAX_DUST; i++) {
                if (!dAlive[i] || dIn[i] != (pass == 1)) continue;
                if (pass == 0) {
                    dAge[i] += dt;
                    if (dAge[i] >= dLife[i]) { dAlive[i] = false; continue; }
                    dX[i] += dVX[i] * dt; dY[i] += dVY[i] * dt;
                    dVX[i] *= 1f - .6f * dt; dVY[i] *= 1f - .6f * dt;
                }
                final float u = dAge[i] / dLife[i];
                float a = Math.min(1f, u / .15f) * (1f - u) * (1f - u) * intensity;
                a *= .7f + .3f * (float) Math.sin(dPh[i] + dAge[i] * 9f);
                if (a <= .02f) continue;
                // bright and saturated enough to read on a light page: the palette tone deepened toward the rim colour outside,
                // a lighter tint inside the field
                final int c = dIn[i] ? androidx.core.graphics.ColorUtils.blendARGB(lightSpark[dTone[i]], 0xFFFFFFFF, .3f) : androidx.core.graphics.ColorUtils.blendARGB(lightSpark[dTone[i]], 0xFFFFFFFF, .82f); // user 11-11: outside — near white (a hint of the palette), lighter than the glow / wallpaper so they read
                particlePaint.setColor(c);
                particlePaint.setAlpha((int) (255 * Math.min(1f, a * (dIn[i] ? .8f : 1f))));
                canvas.drawCircle(dX[i], dY[i], dSize[i], particlePaint);
            }
            if (pass == 1) canvas.restore();
        }
        // the inside grains age too (pass 0 skipped them)
        for (int i = 0; i < MAX_DUST; i++) {
            if (!dAlive[i] || !dIn[i]) continue;
            dAge[i] += dt;
            if (dAge[i] >= dLife[i]) { dAlive[i] = false; continue; }
            dX[i] += dVX[i] * dt; dY[i] += dVY[i] * dt;
            dVX[i] *= 1f - .6f * dt; dVY[i] *= 1f - .6f * dt;
        }
    }

    public void resetParticles() {
        for (int i = 0; i < MAX_DUST; i++) dAlive[i] = false; // [DICT-DUST]
        for (int i = 0; i < MAX_PARTICLES; i++) alive[i] = false;
    }

    public static boolean isDark(int windowBackground) {
        return AndroidUtilities.computePerceivedBrightness(windowBackground) < .5f;
    }

    static int alpha(int color, float a) {
        return Color.argb((int) (Color.alpha(color) * a), Color.red(color), Color.green(color), Color.blue(color));
    }
}
