package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * [NEWS-PINCH-HINT] The pinch hint, ported from the iOS animation: two touches pinch the middle of three list rows into
 * an expanded post (pinch out) or back (pinch in). Geometry in iOS points scaled by K.
 */
public class FeedPinchArt extends View {
    private static final float K = 0.9f; // iOS pt -> dp
    public static final int WIDTH = Math.round(159 * K), HEIGHT = Math.round(95 * K);
    // the gestured half (touches, 633 ms pinch, a hold) then the way back without touches (a hold, a 250 ms morph, a pause)
    private static final long HALF = 1500, BACK = 1700, LOOP = HALF + BACK, BACK_START = 440, BACK_DURATION = 250;
    private static final CubicBezierInterpolator MORPH = new CubicBezierInterpolator(0.4, 0, 0.2, 1);

    private boolean pinchOut;
    // [NEWS-PINCH-HINT] a mode switch crossfades from the previous loop to the new one
    private boolean prevPinchOut;
    private long prevStart, switchedAt = -1;
    private static final long SWITCH = 250;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), trail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private long start = SystemClock.uptimeMillis();

    // touches (card pt): Pinch out starts together on the middle row and ends apart
    private static final float[] TOGETHER = {69.1f, 53.9f, 89.5f, 41.6f}, APART = {35.0f, 74.4f, 123.7f, 21.1f};
    private static final float DOT_R = 9.6f;

    public FeedPinchArt(Context context, boolean pinchOut, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.pinchOut = pinchOut;
        this.resourcesProvider = resourcesProvider;
        setLayoutParams(new ViewGroup.LayoutParams(dp(WIDTH), dp(HEIGHT)));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static float seg(float ms, float from, float duration) {
        return Math.max(0f, Math.min(1f, (ms - from) / duration));
    }

    private static float pt(float v) {
        return AndroidUtilities.dpf2(v * K);
    }

    private void bar(Canvas canvas, int accent, float alpha, float x, float y, float w, float h, float r) {
        if (alpha <= 0f || w <= 0f || h <= 0f) return;
        fill.setColor(Theme.multAlpha(accent, alpha));
        rect.set(pt(x), pt(y), pt(x + w), pt(y + h));
        canvas.drawRoundRect(rect, pt(r), pt(r), fill);
    }

    private static float l(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** The list's mode changed: the hint turns to the other gesture, crossfading from where it was. */
    public void setPinchOut(boolean out, boolean animated) {
        if (out == pinchOut) return;
        final long now = SystemClock.uptimeMillis();
        if (animated && isAttachedToWindow()) {
            prevPinchOut = pinchOut;
            prevStart = start;
            switchedAt = now;
        } else {
            switchedAt = -1;
        }
        pinchOut = out;
        start = now;
        invalidate();
    }

    private float alpha = 1f;

    @Override
    protected void onDraw(Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        final float c = switchedAt < 0 ? 1f : Math.min(1f, (now - switchedAt) / (float) SWITCH);
        if (c >= 1f) switchedAt = -1;
        final int accent0 = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        rect.set(0, 0, getWidth(), getHeight());
        fill.setColor(Theme.multAlpha(accent0, .106f));
        canvas.drawRoundRect(rect, pt(18), pt(18), fill);
        if (c < 1f) {
            alpha = 1f - c;
            drawLoop(canvas, prevPinchOut, prevStart, now);
        }
        alpha = c;
        drawLoop(canvas, pinchOut, start, now);
        alpha = 1f;
        invalidate();
    }

    private void drawLoop(Canvas canvas, boolean pinchOut, long start, long now) {
        final float t = (now - start) % LOOP;
        // one loop: the card's gesture with touches, then the morph back without touches
        final boolean firstHalf = t < HALF;
        final boolean out = firstHalf == pinchOut;
        final float ms = (firstHalf ? t : t - HALF) + 567f;
        final float back = t - HALF;
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        final float W = getWidth(), H = getHeight();

        rect.set(0, 0, W, H);
        final float content = alpha;
        final float m = MORPH.getInterpolation(firstHalf ? seg(ms, 1033, 633) : seg(back, BACK_START, BACK_DURATION));
        final float p = out ? m : 1f - m;

        canvas.save();
        clip.rewind();
        clip.addRoundRect(rect, pt(18), pt(18), Path.Direction.CW);
        canvas.clipPath(clip);
        if (content > 0f) {
            final float shift = 60f * p, side = content * (1f - p);
            // the rows above and below slide out of the card and fade
            bar(canvas, accent, .47f * side, 9.7f, 10.3f - shift, 7.3f, 7.3f, 3.65f);
            bar(canvas, accent, .35f * side, 19.7f, 12f - shift, 34.3f, 4.3f, 2.15f);
            bar(canvas, accent, .20f * side, 10f, 20f - shift, 107.3f, 3.3f, 1.65f);
            bar(canvas, accent, .20f * side, 10f, 26f - shift, 83.7f, 3.3f, 1.65f);
            bar(canvas, accent, .275f * side, 127.3f, 10f - shift, 22f, 22f, 5.3f);
            bar(canvas, accent, .153f * side, 10f, 35f - shift, 139f, .5f, 0f);
            bar(canvas, accent, .153f * side, 10f, 62.7f + shift, 139f, .5f, 0f);
            bar(canvas, accent, .47f * side, 9.7f, 66f + shift, 7.3f, 7.3f, 3.65f);
            bar(canvas, accent, .35f * side, 19.7f, 67.7f + shift, 40.3f, 4.3f, 2.15f);
            bar(canvas, accent, .20f * side, 10f, 75.7f + shift, 129.3f, 3.7f, 1.85f);
            bar(canvas, accent, .20f * side, 10f, 81.7f + shift, 99.7f, 3.3f, 1.65f);
            // the middle row becomes the post: every rect from its compact place to its expanded one on the same p
            float s = l(7.3f, 14.3f, p);
            bar(canvas, accent, .47f * content, 9.7f, l(38f, 7.7f, p), s, s, s / 2f);
            float nh = l(4.3f, 5.3f, p);
            bar(canvas, accent, .35f * content, l(19.7f, 29.7f, p), l(39.7f, 10.7f, p), l(34.3f, 46f, p), nh, nh / 2f);
            float lh = l(3.7f, 4.7f, p);
            bar(canvas, accent, .20f * content, l(10f, 30f, p), l(47.7f, 21f, p), l(107.7f, 117.3f, p), lh, lh / 2f);
            bar(canvas, accent, .20f * content, l(10f, 30f, p), l(53.7f, 28.7f, p), l(83.7f, 111.3f, p), lh, lh / 2f);
            bar(canvas, accent, .20f * content * p, l(10f, 30f, p), l(53.7f, 36.7f, p), l(83.7f, 79.7f, p), lh, lh / 2f);
            bar(canvas, accent, .275f * content, l(127.3f, 29.7f, p), l(37.7f, 46.7f, p), l(22f, 100f, p), l(22f, 41f, p), l(5.3f, 7.3f, p));
        }
        canvas.restore();

        // the touches: land with an ease-out, ride with the morph, lift with a short fade; trails behind them
        // landing: the dot fades in while growing, a soft halo ripples out
        final float land = CubicBezierInterpolator.EASE_OUT.getInterpolation(seg(ms, 567, 200));
        final float halo = seg(ms, 600, 400);
        final float lift = seg(ms, 1733, 150);
        final float trailFade = 1f - seg(ms, 1733, 233);
        if (firstHalf && land > 0f && lift < 1f) { // touches only on the gestured half
            final float[] from = out ? TOGETHER : APART, to = out ? APART : TOGETHER;
            for (int i = 0; i < 2; i++) {
                float sx = from[i * 2], sy = from[i * 2 + 1];
                float x = l(sx, to[i * 2], m), y = l(sy, to[i * 2 + 1], m);
                float r = l(6.7f, DOT_R, land) * (1f + .15f * lift);
                if (halo > 0f && halo < 1f) {
                    fill.setColor(Theme.multAlpha(accent, .22f * (1f - halo) * alpha));
                    canvas.drawCircle(pt(x), pt(y), pt(DOT_R * l(1.2f, 1.65f, halo)), fill);
                }
                // the dot and its trail in one layer, so no seam shows while they fade
                final float layerAlpha = land * (1f - lift) * alpha;
                if (layerAlpha <= 0f) continue;
                float travelled = (float) Math.hypot(x - sx, y - sy);
                rect.set(pt(Math.min(sx, x) - r - 1), pt(Math.min(sy, y) - r - 1), pt(Math.max(sx, x) + r + 1), pt(Math.max(sy, y) + r + 1));
                final int sc = canvas.saveLayerAlpha(rect, Math.round(255 * layerAlpha));
                if (travelled > .5f && trailFade > 0f) {
                    float ux = (x - sx) / travelled, uy = (y - sy) / travelled;
                    trail.setShader(new LinearGradient(pt(sx), pt(sy), pt(sx + travelled), pt(sy),
                        Theme.multAlpha(accent, 0f), Theme.multAlpha(accent, .45f * trailFade), Shader.TileMode.CLAMP));
                    canvas.save();
                    canvas.rotate((float) Math.toDegrees(Math.atan2(uy, ux)), pt(sx), pt(sy));
                    rect.set(pt(sx), pt(sy - r), pt(sx + travelled), pt(sy + r));
                    canvas.drawRoundRect(rect, pt(r), pt(r), trail);
                    canvas.restore();
                }
                fill.setColor(accent);
                canvas.drawCircle(pt(x), pt(y), pt(r), fill);
                canvas.restoreToCount(sc);
            }
        }
    }
}
