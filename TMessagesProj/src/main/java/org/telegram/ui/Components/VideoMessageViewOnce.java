package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.PathParser;

import org.intellij.lang.annotations.Language;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

/**
 * The "play once" island: it catches fire when turned on, burns while on and goes out with smoke. One critically damped spring (how far it is
 * alight) drives everything; the glyph turns as the front passes its middle. Fire and air are AGSL shaders (API 33+,
 * hardware canvas); otherwise the glass is only tinted and the glyph turns at the tap.
 */
public class VideoMessageViewOnce {

    private static final double CATCH_STIFFNESS = 7.5, OUT_STIFFNESS = 6.0, PUSH = 2.0;
    private static final float GLYPH_ON = 0.45f, GLYPH_OFF = 0.8f, SPARKS_AT = 0.7f, ALIGHT_AT = 0.9f;
    private static final float[] CRACKLES = {0.12f, 0.27f, 0.44f, 0.6f};
    private static final double SPARKS_LIFE = 1.0, SMOKE_LIFE = 1.8;
    private static final float SEED = 7.3f, AIR_SEED = 3.1f;
    private static final float SIDE = 52f;
    private static final float GLYPH_K = 22f / 24f; // the glyph at 22 dp
    // room round the island, in island sides: fire (flare over the top) and air (sparks and smoke)
    private static final float FIRE_T = 16f / 52f, FIRE_L = 6f / 52f, FIRE_B = 4f / 52f;
    private static final float AIR_T = 2.4f, AIR_L = 1.3f, AIR_B = 0.5f;
    private static final int TINT = 0xE6FF7320;

    private final View host;
    private View airHost;
    private final boolean shaders;
    private RuntimeShader fireShader, airShader;
    private final Paint firePaint = new Paint(), airPaint = new Paint();

    private float target, progress, velocity, cooling = 1f;
    private double flameTime, clock;
    private long lastTick;
    private boolean glyphOn;
    private final double[] sparks = {-1, -1};
    private final double[] smoke = {-1, -1};
    private final float[] smokeAmount = {0, 0};

    private float tintK;
    private final Anim tint = new Anim();
    private final Anim[] segStart = new Anim[6], segEnd = new Anim[6], segAlpha = new Anim[6];
    private final Anim hole = new Anim(), rim = new Anim();
    private long nudgeStart;
    private float nudgePeak;
    private int inkFrom, inkTo = 0;
    private long inkStart;
    private long inkDur;
    private CubicBezierInterpolator inkCurve = CubicBezierInterpolator.EASE_BOTH;
    private float press = 1f, pressV;
    private boolean pressed;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path figure = new Path();
    private final Path one = new Path();
    private final Matrix oneMatrix = new Matrix();
    private final RectF tmp = new RectF();
    private final RectF airRect = new RectF();
    private float airPt;
    private float airAlpha;
    private boolean airValid;

    // Telegram Android's msg_audio_once / msg_audio_once2: a solid left half, five dashes on the right; on, a disc
    // with the "1" cut out
    private static final float[] SEG_LO = {90f, 54, 18, -18, -54, -90};
    private static final float[] SEG_HI = {270f, 90, 54, 18, -18, -54};
    private static final float[] SHOWN_LO = {90f, 65.5f, 29.5f, -6.5f, -42.5f, -78.5f};
    private static final float[] SHOWN_HI = {270f, 78.5f, 42.5f, 6.5f, -29.5f, -65.5f};
    private static final float[] SEG_OPACITY = {1f, 1f, 1f, 1f, 1f, 1f};
    private static final float RADIUS = 10.26f, LINE = 1.77f, FULL_RIM = 11f;

    private static final CubicBezierInterpolator CLOSING = new CubicBezierInterpolator(0.25, 0.8, 0.3, 1.0);
    private static final CubicBezierInterpolator FILLING = new CubicBezierInterpolator(0.4, 0.0, 0.25, 1.0);
    private static final CubicBezierInterpolator CA_EASE_OUT = new CubicBezierInterpolator(0, 0, 0.58, 1);
    private static final CubicBezierInterpolator CA_EASE_IN = new CubicBezierInterpolator(0.42, 0, 1, 1);
    private static final CubicBezierInterpolator CA_EASE_BOTH = new CubicBezierInterpolator(0.42, 0, 0.58, 1);

    public VideoMessageViewOnce(View host) {
        this.host = host;
        shaders = Build.VERSION.SDK_INT >= 33;
        if (shaders) {
            try {
                fireShader = new RuntimeShader(FIRE);
                airShader = new RuntimeShader(AIR);
                firePaint.setShader(fireShader);
                airPaint.setShader(airShader);
            } catch (Throwable e) {
                FileLog.e(e);
                fireShader = null;
                airShader = null;
            }
        }
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 6; i++) {
            segStart[i] = new Anim().set(frac(i, SHOWN_LO[i]));
            segEnd[i] = new Anim().set(frac(i, SHOWN_HI[i]));
            segAlpha[i] = new Anim().set(SEG_OPACITY[i]);
        }
        hole.set(RADIUS);
        rim.set(RADIUS);
        buildOne();
    }

    public void setAirHost(View view) {
        airHost = view;
    }

    private boolean hasFire() {
        return fireShader != null;
    }

    public boolean isOn() {
        return target > 0.5f;
    }

    /** Catches (on) or goes out (off), from wherever it is now. */
    public void setOn(boolean on, int greyInk) {
        final float t = on ? 1f : 0f;
        if (t == target) return;
        final long now = SystemClock.uptimeMillis();
        tint.to(now, on ? 1f : 0f, 0, on ? 300 : 500, on ? CA_EASE_OUT : CA_EASE_BOTH);
        if (!hasFire()) {
            target = t;
            progress = t;
            turnGlyph(on, greyInk, now);
            invalidate();
            return;
        }
        final boolean wasOut = progress < 0.002f && Math.abs(velocity) < 0.01f && target == 0f;
        target = t;
        velocity += PUSH * (on ? 1f : -1f);
        if (on && wasOut) {
            flameTime = 0;
            cooling = 0f;
        }
        if (!on && progress > 0.2f) {
            final float amount = smoothstep(0.2f, 0.9f, progress);
            push(smoke, smokeAmount, clock, amount);
        }
        if (on) {
            ink(0xFFFFFFFF, now, 200, CA_EASE_OUT);
        } else if (!glyphOn) {
            ink(greyInk, now, 250, CA_EASE_BOTH);
        }
        lastTick = 0;
        invalidate();
    }

    /** Without animation (e.g. a new recording, a restored draft). */
    public void jump(boolean on, int greyInk) {
        target = progress = on ? 1f : 0f;
        velocity = 0f;
        cooling = on ? 0f : 1f;
        tint.set(on ? 1f : 0f);
        sparks[0] = sparks[1] = smoke[0] = smoke[1] = -1;
        glyphOn = on;
        for (int i = 0; i < 6; i++) {
            segStart[i].set(on ? 0f : frac(i, SHOWN_LO[i]));
            segEnd[i].set(on ? 1f : frac(i, SHOWN_HI[i]));
            segAlpha[i].set(on ? 1f : SEG_OPACITY[i]);
        }
        hole.set(on ? 0f : RADIUS);
        rim.set(on ? FULL_RIM : RADIUS);
        inkFrom = inkTo = on ? 0xFFFFFFFF : greyInk;
        inkDur = 0;
        nudgeStart = 0;
    }

    public void setPressed(boolean pressed) {
        if (this.pressed == pressed) return;
        this.pressed = pressed;
        invalidate();
    }

    public float glassScale() {
        return press;
    }

    private void invalidate() {
        host.invalidate();
        if (airHost != null) airHost.invalidate();
    }

    private void turnGlyph(boolean on, int greyInk, long now) {
        glyphOn = on;
        for (int i = 0; i < 6; i++) {
            final int order = on ? i : 5 - i;
            final long delay = (on ? 0 : 160) + 30L * order;
            segStart[i].to(now, on ? 0f : frac(i, SHOWN_LO[i]), delay, 220, CLOSING);
            segEnd[i].to(now, on ? 1f : frac(i, SHOWN_HI[i]), delay, 220, CLOSING);
            segAlpha[i].to(now, on ? 1f : SEG_OPACITY[i], delay, 220, CLOSING);
        }
        hole.to(now, on ? 0f : RADIUS, on ? 50 : 0, on ? 340 : 300, FILLING);
        rim.to(now, on ? FULL_RIM : RADIUS, on ? 50 : 0, on ? 340 : 300, FILLING);
        nudgeStart = now;
        nudgePeak = on ? 0.2f : 0.15f;
        turnStart = now;
        turnFrom = turnShown(now);
        turnTo = on ? 30f : 0f;
        if (on) burstStart = now;
        if (on) {
            if (inkTo != 0xFFFFFFFF) ink(0xFFFFFFFF, now, 200, CA_EASE_OUT);
        } else {
            ink(greyInk, now, 420, CA_EASE_IN);
        }
    }

    /** Advances the spring and the clocks once per frame (both hosts may ask). */
    public void tick(int greyInk) {
        final long now = SystemClock.uptimeMillis();
        if (lastTick == 0) lastTick = now - 16;
        final double dt = Math.min(Math.max((now - lastTick) / 1000.0, 0), 1.0 / 20.0);
        if (now == lastTick) return;
        lastTick = now;
        stepPress(dt);
        if (!hasFire()) return;
        clock += dt;
        flameTime += dt;
        final float before = progress;
        final double k = target > 0.5f ? CATCH_STIFFNESS : OUT_STIFFNESS;
        final double x0 = progress - target, v0 = velocity;
        final double b = v0 + k * x0;
        final double decay = Math.exp(-k * dt);
        progress = target + (float) ((x0 + b * dt) * decay);
        velocity = (float) ((v0 - k * b * dt) * decay);
        final float cool = target > 0.5f ? 0f : 1f;
        cooling += (cool - cooling) * (float) (1.0 - Math.exp(-dt / 0.07));
        if (Math.abs(progress - target) < 0.0005f && Math.abs(velocity) < 0.005f) {
            progress = target;
            velocity = 0f;
        }
        final float p = progress;
        if (target > 0.5f && !glyphOn && p >= GLYPH_ON) {
            turnGlyph(true, greyInk, now);
        } else if (target < 0.5f && glyphOn && p <= GLYPH_OFF) {
            turnGlyph(false, greyInk, now);
        }
        if (target > 0.5f && p > before) {
            for (float c : CRACKLES) {
                if (before < c && p >= c) haptic(HapticFeedbackConstants.CLOCK_TICK);
            }
            if (before < SPARKS_AT && p >= SPARKS_AT) push(sparks, null, clock, 0);
            if (before < ALIGHT_AT && p >= ALIGHT_AT) haptic(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        for (int i = 0; i < 2; i++) {
            if (sparks[i] >= 0 && clock - sparks[i] > SPARKS_LIFE) sparks[i] = -1;
            if (smoke[i] >= 0 && clock - smoke[i] > SMOKE_LIFE) smoke[i] = -1;
        }
    }

    private void haptic(int type) {
        try {
            host.performHapticFeedback(type, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
    }

    private void stepPress(double dt) {
        // glass under a finger: a 0.16 s spring out, no bounce; back on 0.3 s with bounce 0.2
        final float goal = pressed ? 1.2f : 1f;
        final double response = pressed ? 0.16 : 0.3, zeta = pressed ? 1.0 : 0.8;
        final double w = 2 * Math.PI / response;
        int n = Math.max(1, (int) Math.ceil(dt / 0.004));
        final double h = dt / n;
        for (int i = 0; i < n; i++) {
            final double a = -w * w * (press - goal) - 2 * zeta * w * pressV;
            pressV += a * h;
            press += pressV * h;
        }
        if (!pressed && Math.abs(press - 1f) < 0.0005f && Math.abs(pressV) < 0.005f) {
            press = 1f;
            pressV = 0f;
        }
    }

    private boolean airborne() {
        return sparks[0] >= 0 || sparks[1] >= 0 || smoke[0] >= 0 || smoke[1] >= 0 || bursting();
    }

    // the toggle's turn of the dashed ring (ease-out-back, 360 ms) and its burst of 4-point stars (380 ms)
    private static final long TURN_MS = 360, BURST_MS = 380;
    private long turnStart, burstStart;
    private float turnFrom, turnTo;
    private final Path star = new Path();
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float turnShown(long now) {
        if (turnStart == 0) return turnTo;
        final float t = Math.min(1f, (now - turnStart) / (float) TURN_MS);
        return turnFrom + (turnTo - turnFrom) * CubicBezierInterpolator.EASE_OUT_BACK.getInterpolation(t);
    }

    private boolean bursting() {
        return burstStart != 0 && SystemClock.uptimeMillis() - burstStart < BURST_MS;
    }

    private static final int[] BURST_HUES = {0xFFFF9A2E, 0xFFFFC23D, 0xFFFF5E5B, 0xFFFFB02E, 0xFFFF7A2E, 0xFFFF6A7E};
    private static final float[] BURST_SIZES = {1f, 0.72f, 0.88f, 0.66f, 1.06f, 0.78f};

    private void drawStar(Canvas canvas, float x, float y, float r) {
        final float w = r * 0.28f;
        star.rewind();
        star.moveTo(x, y - r);
        star.quadTo(x + w, y - w, x + r, y);
        star.quadTo(x + w, y + w, x, y + r);
        star.quadTo(x - w, y + w, x - r, y);
        star.quadTo(x - w, y - w, x, y - r);
        star.close();
        canvas.drawPath(star, starPaint);
    }

    private void drawBurst(Canvas canvas, float cx, float cy, float side, float alpha) {
        if (!bursting()) return;
        final float t = (SystemClock.uptimeMillis() - burstStart) / (float) BURST_MS;
        final float travel = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
        final float fade = 1f - t * t;
        for (int i = 0; i < 6; i++) {
            final double a = Math.toRadians(-90 + 60 * i + 15);
            final float d = side * (0.42f + 0.34f * travel);
            final float x = cx + (float) Math.cos(a) * d, y = cy + (float) Math.sin(a) * d;
            final float r = side * 0.07f * (1f - 0.4f * t) * BURST_SIZES[i];
            // hot sparks: a fire-coloured star, cooling from gold to its own hue, with a bright core
            final int hue = ColorUtils.blendARGB(0xFFFFE07A, BURST_HUES[i], Math.min(1f, t * 1.6f));
            starPaint.setColor(hue);
            starPaint.setAlpha((int) (255 * alpha * fade));
            drawStar(canvas, x, y, r);
            starPaint.setColor(0xFFFFF7DC);
            starPaint.setAlpha((int) (255 * alpha * fade * (1f - t)));
            drawStar(canvas, x, y, r * 0.45f);
        }
    }

    /** Still moving: the hosts keep drawing. */
    public boolean isAnimating() {
        final long now = SystemClock.uptimeMillis();
        if (progress != target || velocity != 0f || airborne() || pressed || press != 1f) return true;
        if (Math.abs(cooling - (target > 0.5f ? 0f : 1f)) > 0.002f) return true;
        if (now - nudgeStart < 700 || now - inkStart < inkDur || tint.running(now) || hole.running(now) || rim.running(now)) return true;
        for (int i = 0; i < 6; i++) if (segStart[i].running(now)) return true;
        return false;
    }

    /** Burning on, settled: a low frame rate is enough (30 fps). */
    public boolean isBurning() {
        return hasFire() && progress > 0.0005f;
    }

    /**
     * The island's tint, fire and glyph. The glass itself is drawn by the host, scaled by {@link #glassScale()}.
     * {@code island} in the host's coordinates; {@code alpha} the island's.
     */
    public void draw(Canvas canvas, RectF island, float alpha, int greyInk) {
        tick(greyInk);
        final long now = SystemClock.uptimeMillis();
        if (!glyphOn && target < 0.5f && inkDur == 0) inkTo = greyInk;
        final float cx = island.centerX(), cy = island.centerY(), side = island.width();
        tintK = tint.value(now);
        final float glass = press, content = 1f + (press - 1f) * 0.5f;
        if (tintK > 0.002f) {
            canvas.save();
            canvas.scale(glass, glass, cx, cy);
            tintPaint.setColor(TINT);
            tintPaint.setAlpha((int) (Color.alpha(TINT) * tintK * alpha));
            canvas.drawCircle(cx, cy, side / 2f, tintPaint);
            canvas.restore();
        }
        canvas.save();
        canvas.scale(content, content, cx, cy);
        if (hasFire() && canvas.isHardwareAccelerated() && (progress > 0.0005f || target > 0.5f)) {
            final float pt = side / SIDE;
            final float l = cx - side / 2f - side * FIRE_L, t = cy - side / 2f - side * FIRE_T;
            final float w = side * (1 + 2 * FIRE_L), h = side * (1 + FIRE_T + FIRE_B);
            fireShader.setFloatUniform("uSize", SIDE * (1 + 2 * FIRE_L), SIDE * (1 + FIRE_T + FIRE_B));
            fireShader.setFloatUniform("uCenter", SIDE * FIRE_L + SIDE / 2f, SIDE * FIRE_T + SIDE / 2f);
            fireShader.setFloatUniform("uRadius", SIDE / 2f);
            fireShader.setFloatUniform("uEdge", 0.36f);
            fireShader.setFloatUniform("uFront", -0.3f + 1.75f * progress);
            fireShader.setFloatUniform("uCooling", cooling);
            fireShader.setFloatUniform("uTime", (float) flameTime);
            fireShader.setFloatUniform("uSeed", SEED);
            fireShader.setFloatUniform("uOrigin", l, t);
            fireShader.setFloatUniform("uPt", pt);
            firePaint.setAlpha((int) (255 * alpha));
            canvas.drawRect(l, t, l + w, t + h, firePaint);
        }
        drawGlyph(canvas, cx, cy, alpha, now);
        canvas.restore();

        airValid = true;
        airAlpha = alpha;
        airPt = side * content;
        airRect.set(cx - airPt / 2f, cy - airPt / 2f, cx + airPt / 2f, cy + airPt / 2f);
        if (airHost != null && airborne()) airHost.invalidate();
        if (isAnimating()) {
            host.invalidate();
        } else if (isBurning()) {
            host.postInvalidateDelayed(33);
        }
    }

    /** Sparks and smoke over the island, drawn by a host that is not clipped round it; {@code dx, dy} map the island's
     *  host coordinates into this canvas. */
    public void drawAir(Canvas canvas, float dx, float dy) {
        if (airValid && bursting()) {
            drawBurst(canvas, airRect.centerX() + dx, airRect.centerY() + dy, airPt, airAlpha);
            host.invalidate();
        }
        if (!airValid || !hasFire() || !canvas.isHardwareAccelerated() || !airborne()) return;
        final float side = airPt, pt = side / SIDE;
        final float cx = airRect.centerX() + dx, cy = airRect.centerY() + dy;
        final float l = cx - side / 2f - side * AIR_L, t = cy - side / 2f - side * AIR_T;
        final float w = side * (1 + 2 * AIR_L), h = side * (1 + AIR_T + AIR_B);
        airShader.setFloatUniform("uSize", SIDE * (1 + 2 * AIR_L), SIDE * (1 + AIR_T + AIR_B));
        airShader.setFloatUniform("uCenter", SIDE * AIR_L + SIDE / 2f, SIDE * AIR_T + SIDE / 2f);
        airShader.setFloatUniform("uRadius", SIDE / 2f);
        airShader.setFloatUniform("uSeed", AIR_SEED);
        airShader.setFloatUniform("uSparks", sparks[0] >= 0 ? (float) (clock - sparks[0]) : -1f, sparks[1] >= 0 ? (float) (clock - sparks[1]) : -1f);
        airShader.setFloatUniform("uSmoke", smoke[0] >= 0 ? (float) (clock - smoke[0]) : -1f, smoke[1] >= 0 ? (float) (clock - smoke[1]) : -1f);
        airShader.setFloatUniform("uAmount", smokeAmount[0], smokeAmount[1]);
        airShader.setFloatUniform("uOrigin", l, t);
        airShader.setFloatUniform("uPt", pt);
        airPaint.setAlpha((int) (255 * airAlpha));
        canvas.drawRect(l, t, l + w, t + h, airPaint);
        host.invalidate();
    }

    private void drawGlyph(Canvas canvas, float cx, float cy, float alpha, long now) {
        final float d = AndroidUtilities.density;
        float scale = 1f;
        if (nudgeStart != 0) {
            final double decay = 9.0, damped = Math.sqrt(400.0 - decay * decay);
            final double peakT = Math.atan(damped / decay) / damped;
            final double unit = Math.exp(-decay * peakT) * Math.sin(damped * peakT);
            final double t = (now - nudgeStart) / 1000.0;
            if (t < Math.log(250.0) / decay) scale += (float) (nudgePeak * Math.exp(-decay * t) * Math.sin(damped * t) / unit);
            else nudgeStart = 0;
        }
        final int ink = inkNow(now);
        final float a = Color.alpha(ink) / 255f * alpha;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale * d * GLYPH_K, scale * d * GLYPH_K);
        strokePaint.setStrokeWidth(LINE);
        strokePaint.setColor(ink | 0xFF000000);
        tmp.set(-RADIUS, -RADIUS, RADIUS, RADIUS);
        final float turn = turnShown(now);
        if (turnStart != 0 && now - turnStart < TURN_MS) host.invalidate();
        canvas.save();
        canvas.rotate(turn - turnTo);
        for (int i = 0; i < 6; i++) {
            final float s = segStart[i].value(now), e = segEnd[i].value(now);
            final float lo = SEG_LO[i], len = SEG_HI[i] - SEG_LO[i];
            strokePaint.setAlpha((int) (255 * a * segAlpha[i].value(now)));
            canvas.drawArc(tmp, lo + len * s, Math.max(0.01f, len * (e - s)), false, strokePaint);
        }
        canvas.restore();
        final float r = rim.value(now), hl = Math.max(hole.value(now), 0.01f);
        figure.rewind();
        figure.setFillType(Path.FillType.EVEN_ODD);
        figure.addCircle(0, 0, r, Path.Direction.CW);
        figure.addCircle(0, 0, hl, Path.Direction.CW);
        figure.addPath(one);
        fillPaint.setColor(ink | 0xFF000000);
        fillPaint.setAlpha((int) (255 * a));
        canvas.drawPath(figure, fillPaint);
        canvas.restore();
    }

    private void ink(int color, long now, long dur, CubicBezierInterpolator curve) {
        inkFrom = inkNow(now);
        inkTo = color;
        inkStart = now;
        inkDur = dur;
        inkCurve = curve;
    }

    private int inkNow(long now) {
        if (inkDur <= 0 || now - inkStart >= inkDur) {
            inkDur = 0;
            return inkTo;
        }
        final float t = inkCurve.getInterpolation((now - inkStart) / (float) inkDur);
        return ColorUtils.blendARGB(inkFrom, inkTo, t);
    }

    private static void push(double[] slots, float[] amounts, double start, float amount) {
        int i = slots[0] < 0 ? 0 : slots[1] < 0 ? 1 : -1;
        if (i < 0) {
            slots[0] = slots[1];
            if (amounts != null) amounts[0] = amounts[1];
            i = 1;
        }
        slots[i] = start;
        if (amounts != null) amounts[i] = amount;
    }

    private static float frac(int i, float deg) {
        return (deg - SEG_LO[i]) / (SEG_HI[i] - SEG_LO[i]);
    }

    private static float smoothstep(float a, float b, float x) {
        final float t = Math.min(Math.max((x - a) / (b - a), 0f), 1f);
        return t * t * (3f - 2f * t);
    }

    private void buildOne() {
        one.set(PathParser.createPathFromPathData("M36.9307434,21.1292114 C35.7464172,21.1292114 34.5409424,21.5521851 33.0182373,22.5884705 L29.2326233,25.2320557 C28.1540405,25.9511108 27.6041748,26.7336121 27.6041748,27.6218567 C27.6041748,28.7850342 28.4712708,29.6521301 29.6344482,29.6521301 C30.24776,29.6521301 30.7764771,29.461792 31.6858704,28.8696289 L34.5832397,26.8182068 L34.7101318,26.8182068 L34.7101318,47.3747253 C34.7101318,49.2992554 35.7464172,50.4412842 37.5229065,50.4412842 C39.3205444,50.4412842 40.3568298,49.3204041 40.3568298,47.3747253 L40.3568298,24.6821899 C40.3568298,22.5461731 38.9821655,21.1292114 36.9307434,21.1292114 Z"));
        oneMatrix.setTranslate(-36f, -36f);
        oneMatrix.postScale(1f / 3f, 1f / 3f);
        one.transform(oneMatrix);
    }

    private static final class Anim {
        float from, to;
        long start, delay, dur;
        CubicBezierInterpolator curve;

        Anim set(float v) {
            from = to = v;
            dur = 0;
            return this;
        }

        void to(long now, float v, long delay, long dur, CubicBezierInterpolator curve) {
            from = value(now);
            to = v;
            start = now;
            this.delay = delay;
            this.dur = dur;
            this.curve = curve;
        }

        boolean running(long now) {
            return dur > 0 && now - start < delay + dur;
        }

        float value(long now) {
            if (dur <= 0) return to;
            final long el = now - start - delay;
            if (el <= 0) return from;
            if (el >= dur) {
                dur = 0;
                return to;
            }
            return from + (to - from) * curve.getInterpolation(el / (float) dur);
        }
    }

    @Language("AGSL")
    private static final String COMMON = """
        float fireHash(float2 p) {
            p = fract(p * float2(127.1, 311.7));
            p += dot(p, p + 19.19);
            return fract(p.x * p.y);
        }
        float fireNoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = fireHash(i);
            float b = fireHash(i + float2(1.0, 0.0));
            float c = fireHash(i + float2(0.0, 1.0));
            float d = fireHash(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }
        float fireFbm(float2 p) {
            float value = 0.0;
            float amplitude = 0.5;
            for (int i = 0; i < 4; i++) {
                value += amplitude * fireNoise(p);
                p = p * 2.07 + float2(1.7, 9.2);
                amplitude *= 0.5;
            }
            return value;
        }
        """;

    @Language("AGSL")
    private static final String FIRE = """
        uniform float2 uSize;
        uniform float2 uCenter;
        uniform float uRadius;
        uniform float uEdge;
        uniform float uFront;
        uniform float uCooling;
        uniform float uTime;
        uniform float uSeed;
        uniform float2 uOrigin;
        uniform float uPt;
        """ + COMMON + """
        float3 islandFire(float heat) {
            float3 c = mix(float3(0.7, 0.13, 0.05), float3(0.96, 0.33, 0.07), smoothstep(0.0, 0.38, heat));
            c = mix(c, float3(1.0, 0.52, 0.12), smoothstep(0.32, 0.68, heat));
            return mix(c, float3(1.0, 0.72, 0.27), smoothstep(0.66, 1.0, heat));
        }
        float3 flameFire(float heat) {
            float3 c = mix(float3(0.78, 0.12, 0.02), float3(1.0, 0.45, 0.04), smoothstep(0.0, 0.35, heat));
            c = mix(c, float3(1.0, 0.8, 0.26), smoothstep(0.35, 0.72, heat));
            return mix(c, float3(1.0, 0.97, 0.84), smoothstep(0.8, 1.0, heat));
        }
        half4 main(float2 fc) {
            float2 point = (fc - uOrigin) / uPt;
            float2 q = (point - uCenter) / uRadius;
            float r = length(q);
            float inside = 1.0 - smoothstep(1.0 - uEdge, 1.0, r);
            float up = 0.5 - 0.5 * q.y;
            float rag = fireFbm(q * 1.7 + uSeed) - 0.47;
            float field = up + rag * 0.32;
            float d = uFront - field;
            float soft = mix(0.025, 0.11, uCooling);
            float alight = smoothstep(-soft, soft, d);
            float n1 = fireFbm(float2(q.x * 0.9, q.y * 0.8 + uTime * 0.35) + uSeed);
            float n2 = fireNoise(q * 2.2 + float2(uSeed * 0.7, uTime * 0.9));
            float tongues = fireFbm(float2(q.x * 2.4 + uSeed * 1.7, q.y * 0.9 + uTime * 0.95));
            float lick = smoothstep(0.45, 0.8, tongues) * (1.0 - smoothstep(0.15, 0.95, up));
            float heat = 0.78 - 0.56 * up + (n1 - 0.47) * 0.62 + (n2 - 0.5) * 0.12 + lick * 0.35;
            float fresh = (1.0 - uCooling) * (1.0 - smoothstep(0.0, 0.3, d)) * 0.45;
            float dying = uCooling * (1.0 - smoothstep(0.0, 0.5, d));
            heat = clamp(heat + fresh - dying * 0.22 - uCooling * 0.06, 0.0, 1.0);
            float3 fill = islandFire(heat) * (0.97 + 0.03 * sin(uTime * 1.5 + n1 * 3.0));
            fill *= 0.9 + 0.1 * (1.0 - r * r * r * r);
            fill += (1.0 - smoothstep(0.0, 0.85, length(q - float2(-0.3, -0.62)))) * 0.09;
            float fillAlpha = inside * alight * 0.96 * (1.0 - 0.6 * dying);
            float3 rgb = fill * fillAlpha;
            float alpha = fillAlpha;

            float ahead = -d;
            float tongue = fireFbm(float2(q.x * 3.2 + uSeed, q.y * 1.3 + uTime * 3.0));
            float reach = 0.05 + 0.2 * smoothstep(0.3, 0.72, tongue);
            float flame = smoothstep(-0.02, 0.01, ahead) * (1.0 - smoothstep(reach * 0.45, reach, ahead));
            flame *= (1.0 - uCooling) * inside * smoothstep(-0.05, 0.2, uFront) * (1.0 - smoothstep(0.95, 1.12, uFront));
            float flameHeat = clamp(1.0 - ahead / reach, 0.0, 1.0);
            float flicker = 0.75 + 0.25 * fireNoise(q * 9.0 + float2(uSeed, -uTime * 10.0));
            float flameA = clamp(flame * (0.45 + 0.5 * flameHeat) * flicker, 0.0, 1.0);
            rgb = flameFire(0.1 + 0.85 * flameHeat * flameHeat) * flameA + rgb * (1.0 - flameA);
            alpha = flameA + alpha * (1.0 - flameA);

            float flare = smoothstep(0.82, 1.0, uFront) * (1.0 - smoothstep(1.02, 1.36, uFront)) * (1.0 - uCooling);
            if (flare > 0.001) {
                float around = atan(q.x, -q.y);
                float outR = r - 0.985;
                float arc = 1.0 - smoothstep(0.55, 1.05, abs(around));
                float lk = fireFbm(float2(around * 3.6 + uSeed * 1.3, outR * 2.6 - uTime * 4.2));
                float height = flare * (0.1 + 0.42 * smoothstep(0.32, 0.72, lk)) * arc;
                float tongueA = smoothstep(-0.05, 0.03, outR) * (1.0 - smoothstep(height * 0.3, height, outR)) * step(0.0, height - 0.002);
                float tongueHeat = clamp(1.0 - outR / max(height, 0.001), 0.0, 1.0);
                tongueA = clamp(tongueA * (0.4 + 0.55 * tongueHeat) * (0.8 + 0.2 * flicker), 0.0, 1.0) * (1.0 - inside * 0.6);
                rgb = flameFire(0.15 + 0.8 * tongueHeat) * tongueA + rgb * (1.0 - tongueA);
                alpha = tongueA + alpha * (1.0 - tongueA);
            }
            return half4(half3(rgb), half(alpha));
        }
        """;

    @Language("AGSL")
    private static final String AIR = """
        uniform float2 uSize;
        uniform float2 uCenter;
        uniform float uRadius;
        uniform float uSeed;
        uniform float2 uSparks;
        uniform float2 uSmoke;
        uniform float2 uAmount;
        uniform float2 uOrigin;
        uniform float uPt;
        """ + COMMON + """
        float4 sparkParam(int i) {
            if (i == 0) return float4(-0.62, 0.00, 2.9, 0.62);
            if (i == 1) return float4( 0.18, 0.03, 3.4, 0.74);
            if (i == 2) return float4( 0.74, 0.06, 2.2, 0.5);
            if (i == 3) return float4(-0.24, 0.09, 1.6, 0.42);
            if (i == 4) return float4( 0.46, 0.12, 2.7, 0.66);
            return float4(-0.9, 0.15, 1.9, 0.46);
        }
        float4 puffParam(int i) {
            if (i == 0) return float4( 0.00, 0.00, 0.85, 1.65);
            if (i == 1) return float4(-0.50, 0.03, 0.80, 1.55);
            if (i == 2) return float4( 0.55, 0.05, 0.78, 1.60);
            if (i == 3) return float4(-1.05, 0.07, 0.70, 1.30);
            if (i == 4) return float4( 1.10, 0.09, 0.68, 1.35);
            if (i == 5) return float4(-1.60, 0.11, 0.60, 1.20);
            if (i == 6) return float4( 1.65, 0.12, 0.58, 1.25);
            if (i == 7) return float4(-2.20, 0.14, 0.45, 1.05);
            if (i == 8) return float4( 2.25, 0.15, 0.45, 1.10);
            if (i == 9) return float4(-2.80, 0.17, 0.35, 0.95);
            return float4( 2.90, 0.18, 0.35, 0.95);
        }
        float4 sparkBurst(float2 q, float age) {
            float4 color = float4(0.0);
            for (int i = 0; i < 6; i++) {
                float4 spark = sparkParam(i);
                float fi = float(i);
                float h1 = fireHash(float2(fi * 1.37 + 0.11, 3.7));
                float h2 = fireHash(float2(fi * 2.11 + 5.3, 1.9));
                float t = age - spark.y;
                float life = spark.w;
                if (t > 0.0 && t < life) {
                    float around = spark.x;
                    float2 origin = float2(sin(around * 0.7), -cos(around * 0.7)) * 0.98;
                    float angle = around * 0.55 + (h1 - 0.5) * 0.3; // (up ± ~37°: none sideways into the composer)
                    float2 velocity = float2(sin(angle), -cos(angle)) * spark.z * 1.3;
                    float drag = 2.3;
                    float lift = 0.6 + 0.7 * h2;
                    float sway = 0.07 * sin(t * (8.0 + 7.0 * h1) + h2 * 6.28) * smoothstep(0.0, 0.15, t);
                    float travel = (1.0 - exp(-drag * t)) / drag;
                    float2 at = origin + velocity * travel + float2(sway, -lift * t * t);
                    float2 heading = velocity * exp(-drag * t) + float2(0.0, -2.0 * lift * t);
                    float2 tail = at - heading * 0.03;
                    float2 along = at - tail;
                    float h = clamp(dot(q - tail, along) / max(dot(along, along), 1e-6), 0.0, 1.0);
                    float dist = length(q - tail - along * h);
                    float fade = 1.0 - t / life;
                    float size = (0.03 + 0.024 * h2) * (0.55 + 0.45 * fade);
                    float flicker = 0.78 + 0.22 * sin(t * 47.0 + h1 * 6.28);
                    float head = exp(-dist * dist / (size * size)) * (0.25 + 0.75 * h * h);
                    float glow = exp(-dot(q - at, q - at) / (size * size * 10.0)) * 0.24;
                    float a = clamp((head + glow) * fade * (0.55 + 0.45 * fade) * flicker, 0.0, 1.0);
                    float3 hue = mix(float3(0.9, 0.24, 0.04), float3(1.0, 0.86, 0.45), fade * fade * (0.6 + 0.4 * h));
                    color = float4(hue * a, a) + color * (1.0 - a);
                }
            }
            return color;
        }
        float smokePuffs(float2 q, float age) {
            float density = 0.0;
            for (int i = 0; i < 11; i++) {
                float4 puff = puffParam(i);
                float t = age - puff.y;
                if (t > 0.0 && t < puff.w) {
                    float h = fireHash(float2(float(i) * 1.91 + 0.37, 7.1));
                    float2 normal = float2(sin(puff.x), -cos(puff.x));
                    float drag = 2.4;
                    float o = puff.z * (1.0 - exp(-drag * t)) / drag;
                    float rise = 0.35 * t + 0.85 * t * t;
                    float2 at = normal * (1.02 + o) + float2(0.0, -rise);
                    float size0 = 0.26 + 0.1 * h;
                    float size = size0 * (1.0 + 1.3 * t);
                    float2 d = q - at;
                    float fade = smoothstep(0.0, 0.16, t) * (1.0 - smoothstep(0.3 * puff.w, puff.w, t));
                    float weight = mix(0.45, 1.0, 0.5 + 0.5 * cos(puff.x));
                    density += exp(-dot(d, d) / (size * size)) * fade * weight * size0 / size;
                }
            }
            return density;
        }
        float4 smokeCloud(float2 q, float age, float amount, float seed) {
            float2 warp = float2(fireFbm(q * 1.8 + float2(seed, -age * 0.9)), fireFbm(q * 1.8 + float2(5.2 - seed, 3.1 - age * 0.9))) - 0.47;
            float2 p = q + warp * 0.34;
            float density = smokePuffs(p, age);
            if (density < 0.002) {
                return float4(0.0);
            }
            float grain = fireFbm(p * 3.1 + float2(seed * 1.7, -age * 1.6));
            density *= 0.45 + 1.1 * smoothstep(0.22, 0.72, grain);
            density *= smoothstep(0.88, 1.2, length(q));
            float a = amount * 0.4 * (1.0 - exp(-1.5 * density));
            float3 grey = mix(float3(0.62, 0.57, 0.53), float3(0.58, 0.58, 0.59), smoothstep(0.0, 0.7, age));
            return float4(grey * a, a);
        }
        half4 main(float2 fc) {
            float2 point = (fc - uOrigin) / uPt;
            float2 q = (point - uCenter) / uRadius;
            float4 color = float4(0.0);
            if (uSmoke.x >= 0.0) {
                float4 cloud = smokeCloud(q, uSmoke.x, uAmount.x, uSeed);
                color = cloud + color * (1.0 - cloud.a);
            }
            if (uSmoke.y >= 0.0) {
                float4 cloud = smokeCloud(q, uSmoke.y, uAmount.y, uSeed + 2.3);
                color = cloud + color * (1.0 - cloud.a);
            }
            if (uSparks.x >= 0.0) {
                float4 burst = sparkBurst(q, uSparks.x);
                color = burst + color * (1.0 - burst.a);
            }
            if (uSparks.y >= 0.0) {
                float4 burst = sparkBurst(q, uSparks.y);
                color = burst + color * (1.0 - burst.a);
            }
            float2 room = min(point, uSize - point);
            return half4(color * (smoothstep(0.0, 16.0, room.x) * smoothstep(0.0, 16.0, room.y)));
        }
        """;
}
