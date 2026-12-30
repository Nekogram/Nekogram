package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.AnimationUtils;

import androidx.annotation.NonNull;

import org.telegram.utils.roundvideo.RoundVideoShapes;

/**
 * The video-message circle pouring out of the chat's video button like a window out of the Dock, and back into it on
 * cancel.
 *
 * <p>A {@link Canvas#drawVertices} mesh: horizontal rows across a funnel from the
 * circle's sides to the button's mouth; the picture is turned about its middle in texture space (the swirl), the more
 * the deeper the row is in the funnel, so the outline stays clean. Coming out: the top rides a spring (0.46 / 0.84), the
 * bottom a softer one 0.04 s behind (0.56 / 0.9), squashing a little with the top's deceleration. Going back (0.32 s):
 * a breath up, then down the bending funnel, faster and faster, winding up. Turned back mid-way: from where it was.
 */
public class VideoMessageGenieView extends View {

    public interface Callback {
        void onFinished(boolean open);
    }

    public interface MouthShift {
        float dx();
    }

    public MouthShift mouthShift;
    private float[] shape;

    /** The recorder's shape (radii, null: the circle): the picture is cut to it as the circle on screen is. */
    public void setShape(float[] radii) {
        shape = radii;
    }

    private static final int ROWS = 120;
    private static final float REVEAL = 0.5f, ABSORB = 0.32f;

    private final float[] verts = new float[(ROWS + 1) * 2 * 2];
    private final float[] texs = new float[(ROWS + 1) * 2 * 2];
    private final short[] indices = new short[ROWS * 6];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint meshPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF circle = new RectF();
    private final RectF mouth = new RectF();
    private BitmapShader discShader;
    private float duration;
    private boolean turned;
    private float fromSlide, fromCurve, fromTwist, turnedSpeed;
    private float shownSlide, shownCurve = 1f, shownTwist, shownSpeed;

    private Bitmap disc; // the picture, already cut to a circle (square, transparent corners)
    private boolean open;
    private boolean running;
    private long startMs;
    private Callback callback;
    private float dimAlpha;

    public VideoMessageGenieView(Context context) {
        super(context);
        setVisibility(GONE);
        for (int j = 0, k = 0; j < ROWS; j++) {
            final short a = (short) (j * 2), b = (short) (a + 1), c = (short) (a + 2), d = (short) (a + 3);
            indices[k++] = a; indices[k++] = b; indices[k++] = c;
            indices[k++] = b; indices[k++] = d; indices[k++] = c;
        }
    }

    /** Builds the circular picture once per run: {@code source} centre-cropped into the circle. */
    private void prepareDisc(Bitmap source, int size) {
        size = Math.max(64, Math.min(size, 720));
        if (disc == null || disc.getWidth() != size) {
            if (disc != null) disc.recycle();
            disc = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        }
        disc.eraseColor(Color.TRANSPARENT);
        Canvas c = new Canvas(disc);
        c.scale((size - 4f) / size, (size - 4f) / size, size / 2f, size / 2f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (source != null && !source.isRecycled()) {
            BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float s = Math.max(size / (float) source.getWidth(), size / (float) source.getHeight());
            m.setScale(s, s);
            m.postTranslate((size - source.getWidth() * s) / 2f, (size - source.getHeight() * s) / 2f);
            shader.setLocalMatrix(m);
            p.setShader(shader);
        } else {
            p.setColor(0xFF3A3F46);
        }
        final Path outline = new Path();
        if (shape != null) {
            RoundVideoShapes.outline(outline, shape, size / 2f, size / 2f, size / 2f);
        } else {
            outline.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW);
        }
        c.drawPath(outline, p);
        if (dimAlpha > 0) {
            dimPaint.setColor(Color.BLACK);
            dimPaint.setAlpha((int) (255 * dimAlpha));
            c.drawPath(outline, dimPaint);
        }
        discShader = new BitmapShader(disc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        paint.setShader(discShader);
    }

    /**
     * @param circleRect the circle's final place (this view's coordinates)
     * @param mouthRect  the video button (this view's coordinates)
     * @param dim        the placeholder's dim over the picture (0..1), so the hand-off to the real circle is invisible
     */
    public void start(boolean open, Bitmap picture, RectF circleRect, RectF mouthRect, float dim, Callback callback) {
        if (!open && running && this.open && disc != null) {
            // let go on its way out: back from where it has got to, in as much less time as it has less far to go
            this.open = false;
            this.callback = callback;
            turned = true;
            fromSlide = shownSlide;
            fromCurve = shownCurve;
            fromTwist = shownTwist;
            turnedSpeed = Math.max(shownSpeed, 0f);
            duration = ABSORB * (0.45f + 0.55f * clamp01(shownSlide));
            mouth.set(mouthRect);
            startMs = SystemClock.uptimeMillis() - 8;
            invalidate();
            return;
        }
        turned = false;
        duration = open ? REVEAL : ABSORB;
        shownSlide = open ? 0f : 1f;
        shownCurve = open ? 1f : 0f;
        shownTwist = 0f;
        shownSpeed = 0f;
        this.open = open;
        this.callback = callback;
        this.dimAlpha = dim;
        circle.set(circleRect);
        mouth.set(mouthRect);
        prepareDisc(picture, (int) circle.width());
        startMs = SystemClock.uptimeMillis();
        running = true;
        setVisibility(VISIBLE);
        invalidate();
    }

    public boolean isRunning() {
        return running;
    }

    public void stop() {
        running = false;
        callback = null;
        dust = null;
        dustDone = null;
        removeDustOverlay();
        setVisibility(GONE);
    }

    /** Analytic spring from 0 to 1 at rest (SwiftUI-style response / damping). */
    static float spring(float t, float response, float damping) {
        if (t <= 0) return 0;
        final double w0 = 2 * Math.PI / response;
        if (damping >= 1f) {
            return (float) (1 - (1 + w0 * t) * Math.exp(-w0 * t));
        }
        final double wd = w0 * Math.sqrt(1 - damping * damping);
        final double e = Math.exp(-damping * w0 * t);
        return (float) (1 - e * (Math.cos(wd * t) + damping * w0 / wd * Math.sin(wd * t)));
    }

    private final float[] topS = new float[3], bottomS = new float[3];

    /** {@link #spring} with its velocity and its acceleration (in its own ω², 1 at the start). */
    private static void spring3(float t, float response, float damping, float[] out) {
        if (t <= 0) {
            out[0] = out[1] = out[2] = 0;
            return;
        }
        final double w0 = 2 * Math.PI / response;
        final double wd = w0 * Math.sqrt(1 - damping * damping);
        final double e = Math.exp(-damping * w0 * t);
        final double value = 1 - e * (Math.cos(wd * t) + damping * w0 / wd * Math.sin(wd * t));
        final double velocity = e * w0 * w0 / wd * Math.sin(wd * t);
        out[0] = (float) value;
        out[1] = (float) velocity;
        out[2] = (float) (-(value - 1) - 2 * damping * velocity / w0);
    }

    private static float smoothstep(float x) {
        x = clamp01(x);
        return x * x * (3f - 2f * x);
    }

    private static float smoothstepEdge(float e0, float e1, float x) {
        return smoothstep((x - e0) / (e1 - e0));
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private VideoMessageDust dust;
    private Runnable dustDone;

    private Drawable dustOverlay;
    private View dustRoot;
    private final int[] dustLoc = new int[2], dustRootLoc = new int[2];

    /** Draws the trash's dust tornado instead, over the whole window (the composer and its trash
     *  included: the grains go into the bin, not behind the field). */
    public void startDust(VideoMessageDust dust, Runnable onDone) {
        running = false;
        removeDustOverlay();
        this.dust = dust;
        this.dustDone = onDone;
        final View root = getRootView();
        if (root == null || root == this) {
            setVisibility(VISIBLE);
            invalidate();
            return;
        }
        dustRoot = root;
        dustOverlay = new Drawable() {
            @Override
            public void draw(@NonNull Canvas canvas) {
                final VideoMessageDust d = VideoMessageGenieView.this.dust;
                if (d == null) return;
                getLocationInWindow(dustLoc);
                root.getLocationInWindow(dustRootLoc);
                canvas.save();
                canvas.translate(dustLoc[0] - dustRootLoc[0], dustLoc[1] - dustRootLoc[1]);
                final boolean fading = drawFadeSnap(canvas);
                final boolean more = d.draw(canvas) || fading;
                canvas.restore();
                if (more) invalidateSelf();
                else post(VideoMessageGenieView.this::finishDust);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
        dustOverlay.setBounds(0, 0, root.getWidth(), root.getHeight());
        root.getOverlay().add(dustOverlay);
        setVisibility(GONE);
        dustOverlay.invalidateSelf();
    }

    private Bitmap fadeSnap;
    private final RectF fadeRect = new RectF(), fadeDst = new RectF();
    private final Paint fadePaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private long fadeStartMs;
    private static final float FADE_MS = 220f;

    /** A part left out of the dust (the dual PiP): it fades and shrinks in place as the dust starts. */
    public void setDustFadeSnap(Bitmap snap, RectF rect) {
        fadeSnap = snap;
        if (rect != null) fadeRect.set(rect);
        fadeStartMs = AnimationUtils.currentAnimationTimeMillis();
    }

    private boolean drawFadeSnap(Canvas canvas) {
        final Bitmap snap = fadeSnap;
        if (snap == null) return false;
        final float t = Math.min(1f, (AnimationUtils.currentAnimationTimeMillis() - fadeStartMs) / FADE_MS);
        if (t >= 1f) {
            fadeSnap = null;
            snap.recycle();
            return false;
        }
        final float e = 1f - (1f - t) * (1f - t), s = 1f - 0.15f * e;
        final float hw = fadeRect.width() / 2f * s, hh = fadeRect.height() / 2f * s;
        fadeDst.set(fadeRect.centerX() - hw, fadeRect.centerY() - hh, fadeRect.centerX() + hw, fadeRect.centerY() + hh);
        fadePaint.setAlpha((int) (255 * (1f - e)));
        canvas.drawBitmap(snap, null, fadeDst, fadePaint);
        return true;
    }

    private void finishDust() {
        if (dust == null) return;
        dust = null;
        removeDustOverlay();
        final Runnable r = dustDone;
        dustDone = null;
        if (r != null) r.run();
    }

    private void removeDustOverlay() {
        if (fadeSnap != null) {
            fadeSnap.recycle();
            fadeSnap = null;
        }
        if (dustOverlay != null && dustRoot != null) dustRoot.getOverlay().remove(dustOverlay);
        dustOverlay = null;
        dustRoot = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (dust != null) {
            if (dust.draw(canvas)) {
                invalidate();
            } else {
                dust = null;
                setVisibility(GONE);
                final Runnable r = dustDone;
                dustDone = null;
                if (r != null) r.run();
            }
            return;
        }
        if (!running || disc == null) return;
        final float progress = clamp01((SystemClock.uptimeMillis() - startMs) / 1000f / duration);
        final boolean done = progress >= 1f;
        float slide, curve, twist, squash = 0f;
        if (!open) {
            final float bend = Math.min(progress / 0.42f, 1f);
            final float straighten = smoothstep(1f - bend * bend * (3f - 2f * bend));
            final float breath = 0.015f * (float) Math.sin(Math.PI * Math.min(progress / 0.24f, 1f));
            final float fall = clamp01((progress - 0.1f) / 0.9f);
            slide = 1f - (float) Math.pow(fall, 2.2) + breath;
            curve = 1f - straighten;
            twist = fall * fall;
            if (turned) {
                final float p = progress;
                final float carry = turnedSpeed * duration * p * (1f - p) * (1f - p);
                slide = fromSlide * (1f - (float) Math.pow(p, 2.2)) + carry;
                curve = fromCurve + (1f - fromCurve) * smoothstep(p / 0.42f);
                twist = fromTwist * (1f - smoothstep(p / 0.45f)) + fall * fall;
            }
        } else {
            final float seconds = progress * REVEAL;
            spring3(seconds, 0.46f, 0.84f, topS);
            spring3(seconds - 0.04f, 0.56f, 0.9f, bottomS);
            final float rest = smoothstep((progress - 0.92f) / 0.08f);
            slide = topS[0] + (1f - topS[0]) * rest;
            shownSpeed = topS[1] * (1f - rest);
            curve = (1f - bottomS[0]) * (1f - rest);
            twist = -1.15f * curve;
            squash = Math.min(Math.max(-topS[2] * 0.1f, -0.03f), 0.03f) * clamp01(bottomS[0]) * (1f - rest);
        }
        shownSlide = slide;
        shownCurve = curve;
        shownTwist = twist;

        final float ox = circle.left, oy = circle.top, cw = circle.width(), ch = circle.height();
        final float mx = mouth.centerX() + (mouthShift != null ? mouthShift.dx() : 0f), my = mouth.centerY(), mw = mouth.width() * 0.4f;
        final float midX = ox + cw / 2f, midY = oy + ch / 2f;
        final float top = lerp(my, oy, slide);
        final float reach = Math.max(my - oy, 1f);
        final float edge0 = Math.min(ch / reach, 0.99f);
        final float size = disc.getWidth();
        int vi = 0;
        for (int j = 0; j <= ROWS; j++) {
            final float v = j / (float) ROWS;
            float y = Math.min(top + v * ch, my);
            final float t = clamp01((y - oy) / reach);
            float bendK = (1f - (float) Math.cos(Math.PI * t)) * 0.5f * curve;
            bendK = lerp(bendK, 1f, smoothstepEdge(edge0, 1f, t));
            final float left = lerp(ox, mx - mw, bendK);
            final float right = lerp(ox + cw, mx + mw, bendK);
            final float yy = midY + (y - midY) * (1f - squash);
            final float angle = twist * t * t;
            final float c = (float) Math.cos(angle), n = (float) Math.sin(angle);
            for (int i = 0; i <= 1; i++) {
                final float x = lerp(left, right, i);
                verts[vi] = midX + (x - midX) * (1f + squash);
                verts[vi + 1] = yy;
                final float dx = i - 0.5f, dy = v - 0.5f;
                texs[vi] = 2f + (0.5f + dx * c - dy * n) * (size - 4f);
                texs[vi + 1] = 2f + (0.5f + dx * n + dy * c) * (size - 4f);
                vi += 2;
            }
        }
        if (Build.VERSION.SDK_INT >= 29 || !canvas.isHardwareAccelerated()) {
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, vi, verts, 0, texs, 0, null, 0, indices, 0, indices.length, paint);
        } else {
            canvas.drawBitmapMesh(disc, 1, ROWS, verts, 0, null, 0, meshPaint);
        }

        if (done) {
            running = false;
            setVisibility(GONE);
            if (callback != null) {
                final Callback cb = callback;
                callback = null;
                cb.onFinished(open);
            }
        } else {
            invalidate();
        }
    }
}
