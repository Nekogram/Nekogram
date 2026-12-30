package org.telegram.ui.bots;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.Random;

/**
 * The effort slider of the agent model menu: a 28dp capsule track with a light blue → blue → violet fill up to the knob,
 * fine dust drifting in the fill (denser and faster with every stop), stop dots, a white 40×22 knob that swells while held
 * and stretches on a quick drag, two rim-light glints running clockwise round the fill. At the last stop the look turns
 * violet, the grains curve into the knob, a light wave runs along the rim and the knob bounces once (+ haptic).
 * Drag anywhere / tap a stop; it settles on the nearest.
 */
public class AgentEffortSlider extends View {

    public interface Listener {
        void onStop(int stop);
    }

    private static final int[] G = { 0xFF6CC6FF, 0xFF2F8CF6, 0xFF7A5CFF };
    private static final int[] G_MAX = { 0xFF9A86FF, 0xFF5634F0, 0xFF6A3BFF };
    private static final CubicBezierInterpolator EASE_OUT_QUINT = new CubicBezierInterpolator(0.23, 1, 0.32, 1);
    private static final CubicBezierInterpolator FAST_OUT_SLOW_IN = new CubicBezierInterpolator(0.4, 0, 0.2, 1);
    private static final CubicBezierInterpolator WAVE_EASE = new CubicBezierInterpolator(0.42, 0, 0.58, 1);

    /** Room round the track for the Max halo (its blur would be cut off by the view's bounds). */
    public static final int HALO = 14;

    private final Theme.ResourcesProvider resourcesProvider;
    private final int n;
    private final int pad = dp(HALO);
    private Listener listener;

    private float pos;
    private float press;
    private float push;
    private float maxT;
    private boolean atMax;
    private ValueAnimator posAnimator, pressAnimator, pushAnimator, maxAnimator;

    // touch
    private boolean dragging, drag;
    private float downX, downPos;
    private int lastTick;
    private final int touchSlop;

    // per-frame state
    private static final int MAX = 64;
    private final float[] px = new float[MAX], py = new float[MAX], ps = new float[MAX], pv = new float[MAX], ph = new float[MAX];
    private final long start = System.nanoTime();
    private long last;
    private float flow, wavePhase, stretch, lastPos = -1f, glint, breath;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path fillPath = new Path();
    private final Path contour = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();
    private final float[] point = new float[2];
    private RimProfiles profiles;
    private LinearGradient fillGradient;
    private int fillGradientW, fillGradient0, fillGradient1, fillGradient2;

    public AgentEffortSlider(Context context, int stops, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.n = stops;
        this.resourcesProvider = resourcesProvider;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        rimPaint.setDither(true);
        if (Build.VERSION.SDK_INT >= 29) {
            rimPaint.setBlendMode(BlendMode.PLUS);
        } else {
            rimPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        }
        final Random r = new Random(27);
        for (int i = 0; i < MAX; ++i) {
            px[i] = r.nextFloat();
            py[i] = r.nextFloat() * 2f - 1f;
            ps[i] = .5f + r.nextFloat();
            pv[i] = .6f + r.nextFloat() * .8f;
            ph[i] = r.nextFloat() * (float) Math.PI * 2f;
            r.nextFloat();
        }
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The stop from outside (the settings): moves there unless the finger is on it. */
    public void setStop(int stop, boolean animated) {
        if (dragging || drag) return;
        if (posAnimator != null && posAnimator.isRunning()) return;
        if (Math.abs(pos - stop) < .001f) return;
        if (animated) {
            animatePos(stop);
        } else {
            pos = stop;
            atMax = pos > n - 1.5f;
            maxT = atMax ? 1f : 0f;
            invalidate();
        }
    }

    public int getStop() {
        return Math.round(pos);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(28) + 2 * pad, MeasureSpec.EXACTLY));
    }

    private float knobX(float p) {
        final float kw = dp(40), in = dp(3);
        return in + kw / 2f + (getWidth() - 2 * pad - 2 * in - kw) * p / (n - 1);
    }

    private float posForX(float x) {
        final float kw = dp(40), in = dp(3);
        return Utilities.clamp((x - in - kw / 2f) / Math.max(1f, getWidth() - 2 * pad - 2 * in - kw) * (n - 1), n - 1, 0);
    }

    /* Animations */

    private void setPos(float value) {
        pos = value;
        final boolean max = pos > n - 1.5f;
        if (max != atMax) {
            atMax = max;
            if (maxAnimator != null) maxAnimator.cancel();
            maxAnimator = ValueAnimator.ofFloat(maxT, max ? 1f : 0f);
            maxAnimator.addUpdateListener(a -> maxT = (float) a.getAnimatedValue());
            maxAnimator.setDuration(420);
            maxAnimator.setInterpolator(FAST_OUT_SLOW_IN);
            maxAnimator.start();
        }
        invalidate();
    }

    private void animatePos(int stop) {
        if (posAnimator != null) posAnimator.cancel();
        final float from = pos;
        posAnimator = ValueAnimator.ofFloat(from, stop);
        posAnimator.addUpdateListener(a -> setPos((float) a.getAnimatedValue()));
        posAnimator.setDuration(Math.max(180, (long) (Math.abs(stop - from) * 220)));
        posAnimator.setInterpolator(EASE_OUT_QUINT);
        posAnimator.start();
    }

    private void held(boolean on) {
        if (pressAnimator != null) pressAnimator.cancel();
        pressAnimator = ValueAnimator.ofFloat(press, on ? 1f : 0f);
        pressAnimator.addUpdateListener(a -> {
            press = (float) a.getAnimatedValue();
            invalidate();
        });
        pressAnimator.setDuration(on ? 220 : 300);
        pressAnimator.setInterpolator(on ? EASE_OUT_QUINT : new OvershootInterpolator(1.3f));
        pressAnimator.start();
    }

    private void bounce() {
        wavePhase = 0f;
        if (pushAnimator != null) pushAnimator.cancel();
        pushAnimator = ValueAnimator.ofFloat(0f, 1f);
        pushAnimator.addUpdateListener(a -> push = (float) a.getAnimatedValue());
        pushAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                push = 0f;
            }
        });
        pushAnimator.setDuration(460);
        pushAnimator.start();
    }

    private void haptic(boolean strong) {
        try {
            if (strong) {
                performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            } else {
                performHapticFeedback(Build.VERSION.SDK_INT >= 27 ? HapticFeedbackConstants.TEXT_HANDLE_MOVE : HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            }
        } catch (Exception ignore) {}
    }

    private void settle(int stop, boolean user) {
        final float from = pos;
        final boolean toMax = stop == n - 1 && from < n - 1 - .001f;
        animatePos(stop);
        if (toMax || user && stop == n - 1) {
            haptic(true);
            bounce();
        } else if (user) {
            haptic(false);
        }
        if (listener != null) {
            listener.onStop(stop);
        }
    }

    /* Touch */

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                held(true);
                if (posAnimator != null) posAnimator.cancel();
                downX = event.getX() - pad;
                downPos = pos;
                drag = Math.abs(downX - knobX(downPos)) < dp(40);
                dragging = drag;
                lastTick = Math.round(downPos);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                final float dx = event.getX() - pad - downX;
                if (!drag && Math.abs(dx) > touchSlop) {
                    drag = true;
                    dragging = true;
                }
                if (drag) {
                    final float v = Utilities.clamp(downPos + dx / Math.max(1f, knobX(n - 1) - knobX(0)) * (n - 1), n - 1, 0);
                    setPos(v);
                    final int s = Math.round(v);
                    if (s != lastTick && Math.abs(v - s) < .12f) {
                        lastTick = s;
                        haptic(false);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                held(false);
                final boolean wasDrag = drag;
                dragging = false;
                drag = false;
                if (wasDrag) {
                    settle(Math.round(pos), true);
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    settle(Math.round(posForX(downX)), true);
                }
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    /* Drawing */

    private static int lerpColor(int a, int b, float t) {
        return ColorUtils.blendARGB(a, b, Utilities.clamp(t, 1f, 0f));
    }

    private static float win(float x, float a, float b) {
        final float v = Utilities.clamp((x - a) / (b - a), 1f, 0f);
        return v * v * (3 - 2 * v);
    }

    private int gradAt(float t, int g0, int g1, int g2) {
        final float x = Utilities.clamp(t, 1f, 0f);
        return x < .5f ? lerpColor(g0, g1, x * 2f) : lerpColor(g1, g2, (x - .5f) * 2f);
    }

    /** A vivid, saturated, lighter shade of a fill colour: what the rim light adds onto the fill. */
    private static int vividTint(int c) {
        final float[] hsl = new float[3];
        ColorUtils.colorToHSL(c, hsl);
        hsl[1] = 1f;
        hsl[2] = .6f;
        hsl[0] = (hsl[0] + 6f) % 360f;
        return ColorUtils.HSLToColor(hsl);
    }

    /** A stop mark on the fill: the strip's hue, fully saturated and light. */
    private static int brightMark(int c) {
        final float[] hsl = new float[3];
        ColorUtils.colorToHSL(c | 0xFF000000, hsl);
        hsl[1] = Math.min(1f, hsl[1] * 1.25f + .15f);
        hsl[2] = .82f;
        return ColorUtils.HSLToColor(hsl);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final long now = System.nanoTime();
        final float dt = last == 0 ? 0f : Math.min(.05f, (now - last) / 1e9f);
        last = now;
        final float t = (now - start) / 1e9f;
        final float w = getWidth() - 2 * pad, h = getHeight() - 2 * pad, rad = h / 2f, cy = h / 2f;
        canvas.save();
        canvas.translate(pad, pad);
        final float u1 = dpf2(1);
        final float kwPx = dp(40);
        final boolean night = resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
        final int textColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);

        final float pvv = pos;
        final float u = Utilities.clamp(pvv - (n - 2), 1f, 0f); // the Max amount
        final float energy = pvv / (n - 1);
        final float mT = maxT;
        final int g0 = lerpColor(G[0], G_MAX[0], mT), g1 = lerpColor(G[1], G_MAX[1], mT), g2 = lerpColor(G[2], G_MAX[2], mT);

        // at Max a soft violet halo round the track
        if (mT > .01f) {
            shadowPaint.setColor(Color.argb(1, 0, 0, 0));
            shadowPaint.setShadowLayer(12 * u1, 0, 0, Color.argb((int) (255 * (night ? .55f : .42f) * mT), 0x7A, 0x5C, 0xFF));
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, rad, rad, shadowPaint);
        }
        // the track
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(night ? Theme.multAlpha(lerpColor(textColor, accent, .45f), .10f) : Theme.multAlpha(textColor, .07f));
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, rad, rad, paint);

        // the knob's drawn size: + 8dp wide / 2dp tall while held, + up to 10dp stretch along a quick drag
        final float kx = knobX(pvv);
        final float moved = lastPos < 0 ? 0f : Math.abs(pvv - lastPos) * (knobX(1) - knobX(0));
        lastPos = pvv;
        stretch += ((dragging ? Math.min(10 * u1, moved * .9f) : 0f) - stretch) * (dragging ? .25f : .4f);
        final float pr = press;
        final float drawKw = kwPx + 8 * u1 * pr + stretch;
        final float drawKh = 22 * u1 + 2 * u1 * Utilities.clamp(pr, 1f, 0f);
        final float inset = (h - drawKh) / 2f;
        final float dkx = Utilities.clamp(kx, w - inset - drawKw / 2f, inset + drawKw / 2f);
        final float fillR = dkx + drawKw / 2f + inset;
        final float fw = Math.max(1f, fillR);

        // the fill: its gradient lies over the whole track (the fill uncovers it)
        if (fillGradient == null || fillGradientW != (int) w || fillGradient0 != g0 || fillGradient1 != g1 || fillGradient2 != g2) {
            fillGradientW = (int) w;
            fillGradient0 = g0;
            fillGradient1 = g1;
            fillGradient2 = g2;
            fillGradient = new LinearGradient(0, 0, w, 0, new int[] { g0, g1, g2 }, new float[] { 0f, .5f, 1f }, Shader.TileMode.CLAMP);
        }
        paint.setColor(Color.WHITE); // opaque: the paint's alpha would fade the shader
        paint.setShader(fillGradient);
        rect.set(0, 0, fillR, h);
        canvas.drawRoundRect(rect, rad, rad, paint);
        paint.setShader(null);

        // the dust in the fill
        flow += dt * (8 * u1 + 62 * u1 * (float) Math.pow(energy, 1.5) + 120 * u1 * u * u * (3f - 2f * u));
        fillPath.rewind();
        fillPath.addRoundRect(rect, rad, rad, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(fillPath);
        final float density = 8f + 40f * energy;
        final float travel = w + 20 * u1;
        for (int i = 0; i < MAX; ++i) {
            if (i >= density + 1) break;
            float x = -10 * u1 + ((px[i] * travel + flow * pv[i]) % travel);
            if (x > fillR) continue;
            float y = cy + py[i] * (h / 2f - 6 * u1) + (float) Math.sin(t * .9f * pv[i] + ph[i]) * 2 * u1;
            final float knobFade = Utilities.clamp((kx - kwPx / 2f - x) / (8 * u1), 1f, 0f);
            float fx = Utilities.clamp(x / (14 * u1), 1f, 0f) * (knobFade + (1f - knobFade) * u);
            if (u > .01f) {
                // at Max the grains curve round the knob as into its gravity
                final float reach = 40 * u1;
                final float st = kx - kwPx / 2f - reach;
                if (x > st) {
                    final float q = Math.min(1f, (x - st) / (reach + kwPx / 2f));
                    final float side = py[i] >= 0 ? 1f : -1f;
                    final float ang = (float) Math.PI + side * q * (float) Math.PI * 1.7f;
                    final float orb = lerp(reach * .75f, 9 * u1, q);
                    final float ox = kx + (float) Math.cos(ang) * orb * 1.15f;
                    final float oy = cy + (float) Math.sin(ang) * orb * .42f;
                    final float k = u * q * q * (3f - 2f * q);
                    x += (ox - x) * k;
                    y += (oy - y) * k;
                    fx *= 1f - u * q * q * q;
                }
            }
            final float tw = .6f + .4f * (float) Math.sin(t * 1.6f * pv[i] + ph[i] * 3f);
            final float a = fx * tw * Math.min(1f, density - i) * (.45f + .2f * energy);
            if (a <= .01f) continue;
            paint.setColor(Theme.multAlpha(Color.WHITE, Math.min(1f, a)));
            canvas.drawCircle(x, y, (.35f + .3f * ps[i]) * u1, paint);
        }
        if (u > .01f) {
            // a wave of light running along the fill's rim at Max
            wavePhase += dt;
            final float wp = (wavePhase % 2.6f) / 1.3f;
            if (wp < 1f) {
                final float e = WAVE_EASE.getInterpolation(wp);
                final float wx = -40 * u1 + (fw + 80 * u1) * e;
                final int wc = Theme.multAlpha(lerpColor(gradAt(wx / w, g0, g1, g2), Color.WHITE, .55f), .95f * u * (float) Math.sin(wp * Math.PI));
                final float sw = 1.4f * u1;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                paint.setColor(Color.WHITE);
                paint.setShader(new LinearGradient(wx - 36 * u1, 0, wx + 36 * u1, 0, new int[] { 0, wc, 0 }, null, Shader.TileMode.CLAMP));
                rect.set(sw / 2f, sw / 2f, fillR - sw / 2f, h - sw / 2f);
                canvas.drawRoundRect(rect, rad - sw / 2f, rad - sw / 2f, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        canvas.restore();

        // the stops: dots in the track (a bright tint of the strip on the fill, grey outside)
        for (int i = 0; i < n; ++i) {
            final float sx = knobX(i);
            if (Math.abs(sx - kx) < kwPx / 2f + 2 * u1) continue;
            paint.setColor(sx < kx ? brightMark(gradAt(sx / w, g0, g1, g2)) : Theme.multAlpha(textColor, night ? .35f : .25f));
            canvas.drawCircle(sx, cy, 2.5f * u1, paint);
        }

        drawGlints(canvas, dt, u1, w, h, cy, fillR, kx, kwPx, mT, g0, g1, g2);

        // the push at Max: the knob bounces once
        final float pu = push;
        final float kScale = pu > 0f ? 1f + .08f * (float) (Math.sin(Math.min(1f, pu * 2.2f) * Math.PI) * Math.exp(-pu * 2.5)) : 1f;
        final float kw = drawKw * kScale, kh = drawKh * kScale;
        rect.set(dkx - kw / 2f, cy - kh / 2f, dkx + kw / 2f, cy + kh / 2f);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(rect, kh / 2f, kh / 2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, .6f * u1));
        paint.setColor(0x0F000000);
        canvas.drawRoundRect(rect, kh / 2f, kh / 2f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();

        if (isAttachedToWindow() && getAlpha() > 0) {
            invalidate(); // the dust drifts
        }
    }

    /**
     * Two highlights on the fill's outline, half a lap apart, both running clockwise at ~61 dp/s (faster at Max): a wide
     * glow in a vivid lighter shade of the fill and a narrow near-white core on the very edge, added (PLUS) onto the fill,
     * clipped to it; dimming round the knob end.
     */
    private void drawGlints(Canvas canvas, float dt, float u1, float w, float h, float cy, float fillR, float kx, float kwPx, float mT, int g0, int g1, int g2) {
        final float L = 0, T = 0, R = fillR, B = h, cr = (B - T) / 2f;
        if (R - L <= 2 * cr) return;
        contour.rewind();
        contour.moveTo(L, cy);
        rect.set(L, T, L + 2 * cr, B);
        contour.arcTo(rect, 180f, 90f, false);
        contour.lineTo(R - cr, T);
        rect.set(R - 2 * cr, T, R, B);
        contour.arcTo(rect, 270f, 180f, false);
        contour.lineTo(L + cr, B);
        rect.set(L, T, L + 2 * cr, B);
        contour.arcTo(rect, 90f, 90f, false);
        pathMeasure.setPath(contour, false);
        final float len = pathMeasure.getLength();
        if (len <= 0) return;
        glint = (glint + dt * lerp(61f, 100f, mT) * u1 / len) % 1f;
        breath += dt;
        final float gap = .5f + .03f * (float) Math.sin(breath * 2f * Math.PI / 2.4f);
        final float span = 46 * u1;
        final float knobL = kx - kwPx / 2f;
        if (profiles == null || profiles.u1 != u1) {
            profiles = new RimProfiles(u1);
        }
        final float rr = h / 2f;

        canvas.save();
        canvas.clipPath(fillPath);
        for (int g = 0; g < 2; ++g) {
            final float centre = (g == 0 ? glint : glint + gap) * len;
            final float cd = (centre % len + len) % len;
            pathMeasure.getPosTan(cd, point, null);
            final float cpx = point[0], cpy = point[1];
            final float atKnob = win(cpx, knobL - 6 * u1, knobL + 4 * u1);
            final float k = 1f - .6f * atKnob;
            final int vivid = vividTint(gradAt(cpx / w, g0, g1, g2));
            final float bx0 = cpx - span / 2f, bx1 = cpx + span / 2f;
            for (int pass = 0; pass < 2; ++pass) {
                final int col = pass == 0 ? Theme.multAlpha(vivid, .5f * k) : Theme.multAlpha(lerpColor(vivid, Color.WHITE, .75f), .55f * k);
                final int c1 = col & 0x00FFFFFF;
                final RadialGradient env = new RadialGradient(cpx, cpy, span / 2f, new int[] { col, col, c1 }, new float[] { 0f, .34f, 1f }, Shader.TileMode.CLAMP);
                final RimProfiles.Curve curve = pass == 0 ? profiles.glow : profiles.core;
                final float m0 = Math.max(rr, bx0), m1 = Math.min(fillR - rr, bx1);
                if (m1 > m0) {
                    rimPaint.setShader(new ComposeShader(profiles.linear(curve, h), env, PorterDuff.Mode.MULTIPLY));
                    canvas.drawRect(m0, 0, m1, h, rimPaint);
                }
                for (int end = 0; end < 2; ++end) {
                    final float ex = end == 0 ? rr : fillR - rr;
                    final float x0 = end == 0 ? 0 : ex, x1 = end == 0 ? ex : fillR;
                    if (Math.min(x1, bx1) <= Math.max(x0, bx0)) continue;
                    rimPaint.setShader(new ComposeShader(profiles.radial(curve, ex, cy, rr), env, PorterDuff.Mode.MULTIPLY));
                    canvas.drawRect(x0, 0, x1, h, rimPaint);
                }
            }
        }
        rimPaint.setShader(null);
        canvas.restore();
    }

    /**
     * The rim light's falloff from the fill's edge inward, as smooth 32-stop curves (white with alpha): glow, an eased fade
     * over 10 dp; core, a tight exponential on the edge. Built into a vertical gradient for the capsule's straight part or a
     * radial one for a rounded end.
     */
    private static class RimProfiles {
        static class Curve {
            final float[] d;
            final int[] a;

            Curve(float[] d, int[] a) {
                this.d = d;
                this.a = a;
            }
        }

        interface Fn {
            float f(float x);
        }

        final float u1;
        final Curve glow, core;

        RimProfiles(float u1) {
            this.u1 = u1;
            glow = curve(32, 10f * u1, x -> (float) Math.pow(Math.max(0.0, 1.0 - x / (10f * u1)), 2.2));
            final float e4 = (float) Math.exp(-4f / .9f);
            core = curve(32, 4f * u1, x -> ((float) Math.exp(-x / (.9f * u1)) - e4) / (1f - e4));
        }

        private static Curve curve(int n, float reach, Fn f) {
            final float[] d = new float[n];
            final int[] a = new int[n];
            for (int i = 0; i < n; ++i) {
                d[i] = reach * i / (n - 1);
                final float v = Utilities.clamp(f.f(d[i]), 1f, 0f);
                a[i] = Color.argb(Math.round(255 * v), 255, 255, 255);
            }
            return new Curve(d, a);
        }

        Shader linear(Curve c, float h) {
            final int n = c.d.length;
            final float[] pos = new float[2 * n + 2];
            final int[] col = new int[2 * n + 2];
            for (int i = 0; i < n; ++i) {
                pos[i] = c.d[i] / h;
                col[i] = c.a[i];
            }
            pos[n] = Math.min(.5f, c.d[n - 1] / h + .0001f);
            col[n] = 0x00FFFFFF;
            pos[n + 1] = Math.max(.5f, 1f - c.d[n - 1] / h - .0001f);
            col[n + 1] = 0x00FFFFFF;
            for (int i = 0; i < n; ++i) {
                pos[2 * n + 1 - i] = 1f - c.d[i] / h;
                col[2 * n + 1 - i] = c.a[i];
            }
            return new LinearGradient(0, 0, 0, h, col, pos, Shader.TileMode.CLAMP);
        }

        Shader radial(Curve c, float cx, float cy, float r) {
            final int n = c.d.length;
            final float[] pos = new float[n + 1];
            final int[] col = new int[n + 1];
            pos[0] = 0f;
            col[0] = 0x00FFFFFF;
            for (int i = 0; i < n; ++i) {
                pos[n - i] = Utilities.clamp(1f - c.d[i] / r, 1f, .0001f);
                col[n - i] = c.a[i];
            }
            return new RadialGradient(cx, cy, r, col, pos, Shader.TileMode.CLAMP);
        }
    }
}
