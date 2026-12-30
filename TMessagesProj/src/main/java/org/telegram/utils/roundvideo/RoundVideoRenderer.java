package org.telegram.utils.roundvideo;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import androidx.annotation.UiThread;

import java.util.Arrays;

/**
 * Draws a video message frame by its {@link RoundVideoState} on a Canvas: each layer is its source
 * rect of the frame, centre-cropped into its window and masked by the window's shape. The same
 * geometry ({@link #layerPath}) builds the masks of the GL path, so both match.
 */
public final class RoundVideoRenderer {

    /** Pixels of the drawn frame kept off a source rect edge that borders the other track: codec blocks and filtering leak across the seam. */
    static final float SEAM_INSET = 2;

    /** Ray at -90°, the top: where progress starts. */
    private static final int TOP = RoundVideoShapes.SAMPLES * 3 / 4;

    /** Scratch of {@link #layerMatrix}, which runs on the UI thread only. */
    private static final float[] CROP = new float[3];

    private final RoundVideoState state = new RoundVideoState();
    private final RoundVideoState built = new RoundVideoState();
    private boolean hasBuilt;
    private float builtX, builtY, builtSize;

    private final Path[] layerPaths = {new Path(), new Path()};
    private final Path outline = new Path();
    private final float[] contour = new float[RoundVideoShapes.SAMPLES * 2];
    private final InsetContour shadow = new InsetContour();
    private final InsetContour track = new InsetContour();
    private final Matrix matrix = new Matrix();
    private final Matrix orient = new Matrix();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix shadowMatrix = new Matrix();
    private RadialGradient shadowShader;
    private static final float[] SHADOW_STOPS = {0, 0.55f, 0.65f, 0.75f, 0.85f, 0.95f, 1};

    {
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setColor(0xFFFFFFFF);
    }

    private Bitmap shaderBitmap;
    private BitmapShader ownShader;

    public RoundVideoState getState() {
        return state;
    }

    /** Sets the state of {@code timeMs}, or the plain round when there is no timeline. */
    public void setTime(RoundVideoTimeline timeline, long timeMs) {
        if (timeline == null) {
            state.setDefault(0, 0);
        } else {
            timeline.evaluate(Math.max(0, timeMs), state);
        }
    }

    public void setDefault(int frameWidth, int frameHeight) {
        state.setDefault(frameWidth, frameHeight);
    }

    /** Whether the state is anything but a circle with one layer, i.e. the plain round drawing would be wrong. */
    public boolean isPlainCircle() {
        return state.shape[RoundVideoShapes.CIRCLE] == 1 && !state.isDrawn(RoundVideoState.SECONDARY);
    }

    /** Silhouette of the message in a square of {@code size} at (x, y). */
    public Path getOutline(float x, float y, float size) {
        ensurePaths(x, y, size);
        return outline;
    }

    /**
     * Draws {@code frame} (the whole video frame, any scale) into the square of {@code size} at (x, y).
     * {@code frameShader}, when given, is a CLAMP BitmapShader of {@code frame} owned by the caller.
     */
    public void draw(Canvas canvas, Bitmap frame, Shader frameShader, float x, float y, float size, float alpha) {
        draw(canvas, frame, frameShader, x, y, size, alpha, 0, 0);
    }

    /**
     * Like {@link #draw(Canvas, Bitmap, Shader, float, float, float, float)} for a bitmap that is shown turned
     * clockwise by {@code orientation} degrees and then mirrored by {@code invert} (1 horizontally, 2 vertically):
     * source rects refer to the frame as shown, and the masks stay upright.
     */
    public void draw(Canvas canvas, Bitmap frame, Shader frameShader, float x, float y, float size, float alpha, int orientation, int invert) {
        if (frame == null || frame.isRecycled() || size <= 0 || alpha <= 0) {
            return;
        }
        ensurePaths(x, y, size);
        final Shader shader = frameShader != null ? frameShader : shaderOf(frame);
        paint.setShader(shader);
        final int bw = frame.getWidth(), bh = frame.getHeight();
        final boolean oriented = orientFrame(bw, bh, orientation, invert, orient);
        final int degrees = ((orientation % 360) + 360) % 360;
        final boolean sideways = degrees == 90 || degrees == 270;
        final int fw = sideways ? bh : bw, fh = sideways ? bw : bh;
        int shadowed = 0;
        for (int k = 0; k < state.drawCount; k++) {
            final int index = state.drawLayer[k];
            final RoundVideoState.Layer layer = state.layers[index];
            final float drawAlpha = alpha * state.drawAlpha[k];
            if ((shadowed & (1 << index)) == 0 && layer.window > 0) {
                drawWindowShadow(canvas, layer, x, y, size, drawAlpha);
            }
            shadowed |= 1 << index;
            layerMatrix(layer, fw, fh, x, y, size, matrix);
            if (oriented) {
                matrix.preConcat(orient);
            }
            shader.setLocalMatrix(matrix);
            paint.setAlpha((int) (255 * drawAlpha));
            canvas.drawPath(layerPaths[index], paint);
            if (layer.window > 0) {
                drawWindowRim(canvas, layer, x, y, size, drawAlpha);
            }
        }
        paint.setShader(null);
    }

    /** The soft shadow under a picture-in-picture window, as the recorder draws it. */
    private void drawWindowShadow(Canvas canvas, RoundVideoState.Layer layer, float x, float y, float size, float alpha) {
        final float r = layer.size * size / 2;
        if (r <= 0) {
            return;
        }
        if (shadowShader == null) {
            final int stops = SHADOW_STOPS.length;
            final int[] colors = new int[stops];
            for (int i = 0; i < stops; i++) {
                final float t = SHADOW_STOPS[i], s = 1 - smoothStep(0.55f, 1, t);
                colors[i] = (int) (255 * s * s) << 24;
            }
            shadowShader = new RadialGradient(0, 0, 1, colors, SHADOW_STOPS, Shader.TileMode.CLAMP);
        }
        final float half = r * RoundVideoDualLayout.SHADOW_SCALE;
        shadowMatrix.setScale(half, half);
        shadowMatrix.postTranslate(x + layer.cx * size, y + layer.cy * size + r * RoundVideoDualLayout.SHADOW_DROP);
        shadowShader.setLocalMatrix(shadowMatrix);
        shadowPaint.setShader(shadowShader);
        shadowPaint.setAlpha((int) (255 * RoundVideoDualLayout.SHADOW_ALPHA * layer.window * alpha));
        canvas.drawCircle(x + layer.cx * size, y + layer.cy * size + r * RoundVideoDualLayout.SHADOW_DROP, half, shadowPaint);
    }

    /** The hairline of light just inside a window's edge. */
    private void drawWindowRim(Canvas canvas, RoundVideoState.Layer layer, float x, float y, float size, float alpha) {
        final float r = layer.size * size / 2;
        final float width = Math.min(r * 0.1f, 2.5f);
        if (r <= width) {
            return;
        }
        rimPaint.setStrokeWidth(width);
        rimPaint.setAlpha((int) (255 * RoundVideoDualLayout.RIM_ALPHA * 0.5f * layer.window * alpha));
        canvas.drawCircle(x + layer.cx * size, y + layer.cy * size, r - width, rimPaint);
    }

    private static float smoothStep(float edge0, float edge1, float v) {
        final float t = Math.max(0, Math.min(1, (v - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }

    /**
     * Matrix from bitmap pixels ({@code width} x {@code height}) to the frame as shown: turned clockwise by
     * {@code orientation}, then mirrored by {@code invert}. False when it is the identity.
     */
    static boolean orientFrame(int width, int height, int orientation, int invert, Matrix out) {
        out.reset();
        final int degrees = ((orientation % 360) + 360) % 360;
        int shownWidth = width, shownHeight = height;
        if (degrees == 90) {
            out.setRotate(90);
            out.postTranslate(height, 0);
            shownWidth = height;
            shownHeight = width;
        } else if (degrees == 180) {
            out.setRotate(180);
            out.postTranslate(width, height);
        } else if (degrees == 270) {
            out.setRotate(270);
            out.postTranslate(0, width);
            shownWidth = height;
            shownHeight = width;
        }
        if (invert == 1 || invert == 2) {
            out.postScale(invert == 1 ? -1 : 1, invert == 2 ? -1 : 1, shownWidth / 2f, shownHeight / 2f);
        }
        return !out.isIdentity();
    }

    /** Fills the silhouette, e.g. a placeholder before the first frame. */
    public void drawOutline(Canvas canvas, float x, float y, float size, Paint fill) {
        canvas.drawPath(getOutline(x, y, size), fill);
    }

    /**
     * Silhouette shrunk by {@code inset} on every side: every point of it lies {@code inset} inside the
     * edge, so notches and tips keep the same gap; the plain round's circle of radius {@code size / 2 - inset}.
     */
    public Path getInsetOutline(float x, float y, float size, float inset) {
        shadow.update(state.shape, x, y, size, inset);
        return shadow.path;
    }

    /** The whole progress track: the silhouette inset like {@link #getInsetOutline}. */
    public Path getTrack(float x, float y, float size, float inset) {
        track.update(state.shape, x, y, size, inset);
        return track.path;
    }

    /**
     * The part of the track from the top clockwise up to {@code progress} (0..1), as the plain round's
     * arc from -90° sweeping {@code 360 * progress}. Progress maps to the ray angle, so a touch
     * converts back by its angle around the centre.
     */
    public void trackProgress(float x, float y, float size, float inset, float progress, Path out) {
        track.update(state.shape, x, y, size, inset);
        final float[] points = track.points;
        final int samples = RoundVideoShapes.SAMPLES;
        final float steps = Math.max(0, Math.min(1, progress)) * samples;
        final int whole = (int) steps;
        out.rewind();
        out.moveTo(points[TOP * 2], points[TOP * 2 + 1]);
        for (int k = 1; k <= whole; k++) {
            final int i = (TOP + k) % samples;
            out.lineTo(points[i * 2], points[i * 2 + 1]);
        }
        final float fraction = steps - whole;
        if (fraction > 0 && whole < samples) {
            final int a = (TOP + whole) % samples, b = (a + 1) % samples;
            out.lineTo(points[a * 2] + (points[b * 2] - points[a * 2]) * fraction, points[a * 2 + 1] + (points[b * 2 + 1] - points[a * 2 + 1]) * fraction);
        }
    }

    /** Point of the track at {@code progress}, where {@link #trackProgress} ends: x, y into {@code out}. */
    public void trackPoint(float x, float y, float size, float inset, float progress, float[] out) {
        track.update(state.shape, x, y, size, inset);
        final float[] points = track.points;
        final int samples = RoundVideoShapes.SAMPLES;
        final float steps = (progress - (float) Math.floor(progress)) * samples;
        final int whole = (int) steps;
        final float fraction = steps - whole;
        final int a = (TOP + whole) % samples, b = (a + 1) % samples;
        out[0] = points[a * 2] + (points[b * 2] - points[a * 2]) * fraction;
        out[1] = points[a * 2 + 1] + (points[b * 2 + 1] - points[a * 2 + 1]) * fraction;
    }

    /** Distance from the centre to the silhouette along {@code angle} (radians, y down), in units of the square's side. */
    public float radiusAt(float angle) {
        final int samples = RoundVideoShapes.SAMPLES;
        float steps = (float) (angle / (2 * Math.PI)) * samples;
        steps -= (float) Math.floor(steps / samples) * samples;
        final int a = Math.min(samples - 1, (int) steps), b = (a + 1) % samples;
        final float fraction = steps - a;
        final float ra = RoundVideoShapes.mixedRadius(state.shape, a), rb = RoundVideoShapes.mixedRadius(state.shape, b);
        return ra + (rb - ra) * fraction;
    }

    /**
     * Matrix from frame pixels ({@code frameWidth} x {@code frameHeight}) to the layer's window in the square
     * of {@code size} at (x, y): the source rect centre-cropped to a square that fills the window.
     */
    @UiThread
    public static void layerMatrix(RoundVideoState.Layer layer, int frameWidth, int frameHeight, float x, float y, float size, Matrix out) {
        final float[] crop = CROP;
        layer.cropSquare(frameWidth, frameHeight, SEAM_INSET, crop);
        final float scale = layer.size * size / crop[2];
        out.setTranslate(-(crop[0] + crop[2] / 2), -(crop[1] + crop[2] / 2));
        out.postScale(scale, scale);
        out.postTranslate(x + layer.cx * size, y + layer.cy * size);
    }

    /** Mask path of one layer in the square of {@code size} at (x, y). */
    public void layerPath(RoundVideoState.Layer layer, float x, float y, float size, Path out) {
        RoundVideoShapes.contour(layer.shape, x + layer.cx * size, y + layer.cy * size, layer.size * size, contour);
        toPath(contour, out);
    }

    private void ensurePaths(float x, float y, float size) {
        if (hasBuilt && builtX == x && builtY == y && builtSize == size && built.same(state)) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            layerPath(state.layers[i], x, y, size, layerPaths[i]);
        }
        RoundVideoShapes.contour(state.shape, x + size / 2, y + size / 2, size, contour);
        toPath(contour, outline);
        built.set(state);
        builtX = x;
        builtY = y;
        builtSize = size;
        hasBuilt = true;
    }

    /** Closed polyline through the contour points of {@link RoundVideoShapes#contour}. */
    static void toPath(float[] points, Path out) {
        out.rewind();
        out.moveTo(points[0], points[1]);
        for (int i = 1; i < RoundVideoShapes.SAMPLES; i++) {
            out.lineTo(points[i * 2], points[i * 2 + 1]);
        }
        out.close();
    }

    /**
     * Contour of the silhouette offset inwards by the inset, rebuilt only when the shape or the square
     * changes. Point i stays on ray i from the centre, so progress keeps mapping to the ray angle.
     */
    private static final class InsetContour {
        final Path path = new Path();
        final float[] points = new float[RoundVideoShapes.SAMPLES * 2];
        private final float[] edge = new float[RoundVideoShapes.SAMPLES * 2];
        private final float[] offset = new float[RoundVideoShapes.SAMPLES * 2];
        private final float[] shape = new float[RoundVideoShapes.COUNT];
        private float x, y, size, inset;
        private boolean valid;

        void update(float[] weights, float x, float y, float size, float inset) {
            if (valid && this.x == x && this.y == y && this.size == size && this.inset == inset && Arrays.equals(shape, weights)) {
                return;
            }
            final float cx = x + size / 2, cy = y + size / 2;
            if (inset <= 0 || size <= 2 * inset) {
                RoundVideoShapes.contour(weights, cx, cy, Math.max(0, size - 2 * inset), points);
            } else {
                RoundVideoShapes.contour(weights, cx, cy, size, edge);
                offsetInwards(edge, cx, cy, inset, offset, points);
            }
            toPath(points, path);
            System.arraycopy(weights, 0, shape, 0, shape.length);
            this.x = x;
            this.y = y;
            this.size = size;
            this.inset = inset;
            valid = true;
        }
    }

    /** Rays to either side searched for the offset outline: an inset far smaller than the shape stays local. */
    private static final int OFFSET_REACH = RoundVideoShapes.SAMPLES / 8;

    /**
     * Moves every edge point {@code inset} along its inward normal, then puts point i where ray i from the
     * centre first meets that offset polyline: past a corner sharper than the inset the moved points
     * cross over, and the nearest crossing is the corner of the offset shape.
     */
    static void offsetInwards(float[] edge, float cx, float cy, float inset, float[] scratch, float[] out) {
        final int n = edge.length / 2;
        for (int i = 0; i < n; i++) {
            final int prev = (i + n - 1) % n, next = (i + 1) % n;
            float nx = -(edge[next * 2 + 1] - edge[prev * 2 + 1]);
            float ny = edge[next * 2] - edge[prev * 2];
            final float length = (float) Math.hypot(nx, ny);
            if (length > 0) {
                nx /= length;
                ny /= length;
            }
            if (nx * (cx - edge[i * 2]) + ny * (cy - edge[i * 2 + 1]) < 0) {
                nx = -nx;
                ny = -ny;
            }
            scratch[i * 2] = edge[i * 2] + nx * inset;
            scratch[i * 2 + 1] = edge[i * 2 + 1] + ny * inset;
        }
        for (int i = 0; i < n; i++) {
            final float dx = edge[i * 2] - cx, dy = edge[i * 2 + 1] - cy;
            final float radius = (float) Math.hypot(dx, dy);
            if (radius <= inset) {
                out[i * 2] = cx;
                out[i * 2 + 1] = cy;
                continue;
            }
            final float ux = dx / radius, uy = dy / radius;
            float nearest = Float.MAX_VALUE;
            for (int w = -OFFSET_REACH; w < OFFSET_REACH; w++) {
                final int j = ((i + w) % n + n) % n;
                final int k = (j + 1) % n;
                final float ax = scratch[j * 2] - cx, ay = scratch[j * 2 + 1] - cy;
                final float ex = scratch[k * 2] - scratch[j * 2], ey = scratch[k * 2 + 1] - scratch[j * 2 + 1];
                final float denominator = ux * ey - uy * ex;
                if (Math.abs(denominator) < 1e-9f) {
                    continue;
                }
                final float t = (ax * ey - ay * ex) / denominator;
                final float s = (ax * uy - ay * ux) / denominator;
                if (t > 0 && s >= 0 && s <= 1 && t < nearest) {
                    nearest = t;
                }
            }
            float distance = nearest == Float.MAX_VALUE ? radius - inset : Math.min(nearest, radius - inset * 0.5f);
            // Inside a notch the offset is an arc around its tip, which the chord between moved points cuts.
            for (int pass = 0; pass < 4 && distance > 0; pass++) {
                final float gap = distanceToEdge(cx + ux * distance, cy + uy * distance, edge, i);
                if (gap >= inset * 0.99f) {
                    break;
                }
                distance = Math.max(0, distance - (inset - gap));
            }
            out[i * 2] = cx + ux * distance;
            out[i * 2 + 1] = cy + uy * distance;
        }
    }

    private static float distanceToEdge(float px, float py, float[] edge, int around) {
        final int n = edge.length / 2;
        float best = Float.MAX_VALUE;
        for (int w = -OFFSET_REACH; w < OFFSET_REACH; w++) {
            final int j = ((around + w) % n + n) % n;
            final int k = (j + 1) % n;
            final float ax = edge[j * 2], ay = edge[j * 2 + 1], ex = edge[k * 2] - ax, ey = edge[k * 2 + 1] - ay;
            final float lengthSq = ex * ex + ey * ey;
            final float t = lengthSq > 0 ? Math.max(0, Math.min(1, ((px - ax) * ex + (py - ay) * ey) / lengthSq)) : 0;
            final float dx = px - (ax + ex * t), dy = py - (ay + ey * t);
            best = Math.min(best, dx * dx + dy * dy);
        }
        return (float) Math.sqrt(best);
    }

    private Shader shaderOf(Bitmap frame) {
        if (shaderBitmap != frame || ownShader == null) {
            shaderBitmap = frame;
            ownShader = new BitmapShader(frame, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        return ownShader;
    }
}
