package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.GenericProvider;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.utils.wallpaper.WallpaperGiftPatternPosition;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Animated four-point gradient wallpaper with an optional pattern mask, drawn the same on every
 * Android version. The reference look is the AGSL renderer of modern Android.
 *
 * The drawable owns all state and the CPU-derived bitmaps (see {@link WallpaperFrame}); on every draw
 * it picks a renderer by the canvas and the inputs:
 * - hardware canvas, API 33+: AGSL;
 * - hardware canvas, API 28-32, or any software canvas: ComposeShader;
 * - hardware canvas below API 28: two passes (gradient, then the ALPHA_8 mask);
 * each in four kinds: light or dark pattern, gradient or one color; plus two for no pattern.
 * The animated gift of a gift wallpaper is not drawn here: its own view places and draws it, see {@link #setGiftView}.
 *
 * {@link #setAlpha} is the transparency of the whole wallpaper; the pattern strength is
 * {@link #setPatternAlpha} and the intensity.
 */
public class MotionBackgroundDrawable extends Drawable {

    /** Told on the main thread after the pixels of a gradient bitmap changed in place. */
    public interface PixelsListener {
        void onPixelsChanged(@NonNull Bitmap bitmap);
    }

    /** Weak: a listener lives as long as its owner keeps it. */
    private static final WeakHashMap<PixelsListener, Boolean> pixelsListeners = new WeakHashMap<>();

    /**
     * Copies of the gradient (e.g. service backgrounds baked from it) follow its animation through this: a view
     * drawn before a change keeps its recorded drawing, so a copy has to change in place right away, as the
     * gradient bitmap itself does.
     */
    public static void addPixelsListener(@NonNull PixelsListener listener) {
        pixelsListeners.put(listener, Boolean.TRUE);
    }

    private static final int ANIMATION_CACHE_BITMAPS_COUNT = 3;

    static final int BACKEND_AGSL = 1;
    static final int BACKEND_COMPOSE = 2;
    static final int BACKEND_TWO_PASS = 3;

    private static final int KIND_LIGHT = 0;
    private static final int KIND_DARK = 1;
    private static final int KIND_LIGHT_SOLID = 2;
    private static final int KIND_DARK_SOLID = 3;
    /** Light gradient wallpapers with a black or white pattern: soft light computed instead of sampled. */
    private static final int KIND_LIGHT_BLACK = 4;
    private static final int KIND_LIGHT_WHITE_LOW = 5;
    private static final int KIND_LIGHT_WHITE_HIGH = 6;
    private static final int KIND_LIGHT_WHITE_MIXED = 7;
    private static final int KIND_COUNT = 8;

    /** Channel values up to this one are on the polynomial side of white soft light (g <= 0.25). */
    private static final int WHITE_LOW_MAX = 63;

    private final int[] colors = new int[]{
        0xff426D57,
        0xffF7E48B,
        0xff87A284,
        0xffFDF6CA
    };

    private long lastUpdateTime;
    private WeakReference<View> parentView;

    private boolean ignoreInterpolator;
    private final CubicBezierInterpolator interpolator = new CubicBezierInterpolator(0.33, 0.0, 0.0, 1.0);



    public float posAnimationProgress = 1.0f;
    private int phase;

    private Bitmap currentBitmap;
    private Bitmap gradientFromBitmap;
    private final Bitmap[] gradientToBitmap = new Bitmap[ANIMATION_CACHE_BITMAPS_COUNT];
    private final Paint cachePaint = new Paint();
    private Canvas gradientCanvas;
    private Canvas gradientFromCanvas;
    /**
     * Smallest and largest channel value in currentBitmap and in the animation cache bitmaps. A gradient blends its
     * colors with non-negative weights, so its pixels stay within the range of the colors' channels.
     */
    private int currentLow, currentHigh = 255, cacheLow, cacheHigh = 255;
    private BitmapShader bitmapShader;

    private int intensity = 100;
    private Bitmap patternBitmap;
    private boolean doNotScalePattern = true;
    private int patternColor = Color.BLACK;
    private float patternAlpha = 1f;
    private int alpha = 255;

    private boolean postInvalidateParent;
    private boolean fastAnimation;
    private GenericProvider<MotionBackgroundDrawable, Float> animationProgressProvider;
    private boolean rotationBack;
    private boolean rotatingPreview;
    private final Runnable updateAnimationRunnable = this::updateAnimation;

    private float indeterminateSpeedScale = 1f;
    private boolean isIndeterminateAnimation;
    private int bitmapWidth = 60;
    private int bitmapHeight = 80;

    private Bitmap patternGiftBitmap;
    private List<WallpaperGiftPatternPosition> giftPatternPositions;
    private int giftPosition = -1;
    private ImageReceiver giftImageReceiver;
    private View giftView;
    public boolean isAttached;

    private Runnable onStaticChanged;
    private boolean notifiedStatic;
    private boolean staticCheckPosted;
    private int lastHardwareBackend = -1;
    private final Runnable staticCheck = this::checkStatic;

    private boolean drawOutsideBounds;

    private int roundRadius;
    private Paint roundPaint;
    private BitmapShader roundShader;
    private final Matrix roundMatrix = new Matrix();
    private final RectF roundRect = new RectF();
    private android.graphics.Path roundPath;

    private final WallpaperFrame frame = new WallpaperFrame();
    private final WallpaperMemos.PatternMask patternMask = new WallpaperMemos.PatternMask();
    private final WallpaperMemos.SolidColor solidColor = new WallpaperMemos.SolidColor();
    private final WallpaperRenderer[][] renderers = new WallpaperRenderer[4][];
    private WallpaperRenderer plainColor, plainGradient;

    public MotionBackgroundDrawable() {
        super();
        init();
    }

    public MotionBackgroundDrawable(int c1, int c2, int c3, int c4, boolean preview) {
        this(c1, c2, c3, c4, 0, preview);
    }

    public MotionBackgroundDrawable(int c1, int c2, int c3, int c4, int rotation, boolean preview) {
        this(c1, c2, c3, c4, rotation, preview, false);
    }

    public MotionBackgroundDrawable(int c1, int c2, int c3, int c4, int rotation, boolean preview, boolean square) {
        super();
        if (square) {
            bitmapWidth = 80;
            bitmapHeight = 80;
        }
        setColors(c1, c2, c3, c4, rotation, false);
        init();
    }

    private void init() {
        currentBitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
        currentBitmap.setHasAlpha(false);
        for (int i = 0; i < ANIMATION_CACHE_BITMAPS_COUNT; i++) {
            gradientToBitmap[i] = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
            gradientToBitmap[i].setHasAlpha(false);
        }
        gradientCanvas = new Canvas(currentBitmap);

        gradientFromBitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
        gradientFromBitmap.setHasAlpha(false);
        gradientFromCanvas = new Canvas(gradientFromBitmap);

        generateGradient(currentBitmap, phase, interpolator.getInterpolation(posAnimationProgress));
    }

    /* Pattern colors, the same on every Android version */

    public static boolean isDark(int color1, int color2, int color3, int color4) {
        int averageColor = AndroidUtilities.getAverageColor(color1, color2 != 0 ? color2 : color1);
        if (color3 != 0) {
            averageColor = AndroidUtilities.getAverageColor(averageColor, color3);
        }
        if (color4 != 0) {
            averageColor = AndroidUtilities.getAverageColor(averageColor, color4);
        }
        float[] hsb = AndroidUtilities.RGBtoHSB(Color.red(averageColor), Color.green(averageColor), Color.blue(averageColor));
        return hsb[2] < 0.3f;
    }

    public static int getPatternColor(int color1, int color2, int color3, int color4) {
        return isDark(color1, color2, color3, color4) ? 0xffffffff : 0xff000000;
    }

    public int getPatternColor() {
        return getPatternColor(colors[0], colors[1], colors[2], colors[3]);
    }

    /**
     * Pattern color for previews that draw the pattern image themselves with an ImageReceiver instead of this
     * drawable: SOFT_LIGHT blending on API 29+, a translucent SRC_IN tint below. Goes away once the previews
     * draw the pattern through this drawable.
     */
    public static int getPreviewPatternColor(int color1, int color2, int color3, int color4) {
        final boolean softLight = Build.VERSION.SDK_INT >= 29;
        if (isDark(color1, color2, color3, color4)) {
            return softLight ? 0xffffffff : 0x7fffffff;
        }
        if (softLight) {
            return 0xff000000;
        }
        int averageColor = AndroidUtilities.getAverageColor(color1, color2 != 0 ? color2 : color1);
        if (color3 != 0) {
            averageColor = AndroidUtilities.getAverageColor(color3, averageColor);
        }
        if (color4 != 0) {
            averageColor = AndroidUtilities.getAverageColor(color4, averageColor);
        }
        return (AndroidUtilities.getPatternColor(averageColor, true) & 0x00ffffff) | 0x64000000;
    }

    public void setPatternColorFilter(int color) {
        patternColor = color;
        invalidateParent();
    }

    /* Getters */

    /** The gradient bitmap; the same instance for the drawable's lifetime, other views read it. */
    public Bitmap getBitmap() {
        return currentBitmap;
    }

    public BitmapShader getBitmapShader() {
        if (bitmapShader == null) {
            bitmapShader = new BitmapShader(currentBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        return bitmapShader;
    }

    public Bitmap getPatternBitmap() {
        return patternBitmap;
    }

    public int getIntensity() {
        return intensity;
    }

    public boolean hasPattern() {
        return patternBitmap != null;
    }

    private final RectF gradientRect = new RectF(), gradientBitmapRect = new RectF();
    private long patternGeneration;

    /**
     * Sets out to lay a copy of the gradient of a size where the wallpaper drawn in these bounds has it: the rect its
     * drawing stretches the gradient over.
     */
    public void getGradientMatrix(int bitmapWidth, int bitmapHeight, float left, float top, float right, float bottom, @NonNull Matrix out) {
        final Bitmap pattern = patternBitmap;
        if (pattern != null && intensity < 0) {
            gradientRect.set(left, top, right, bottom);
        } else {
            // the gradient covers the pattern's place, or the bounds without a pattern
            final Bitmap cover = pattern != null ? pattern : currentBitmap;
            final float w = right - left, h = bottom - top;
            final float scale = Math.max(w / cover.getWidth(), h / cover.getHeight());
            final float width = cover.getWidth() * scale, height = cover.getHeight() * scale;
            final float x = left + (w - width) / 2, y = top + (h - height) / 2;
            gradientRect.set(x, y, x + width, y + height);
        }
        gradientBitmapRect.set(0, 0, bitmapWidth, bitmapHeight);
        out.setRectToRect(gradientBitmapRect, gradientRect, Matrix.ScaleToFit.FILL);
    }

    /** Changes with the pattern and its intensity, which decide where the gradient lies. */
    public long getPatternGeneration() {
        return patternGeneration;
    }

    public int[] getColors() {
        return colors;
    }

    public int getPhase() {
        return phase;
    }

    public boolean isOneColor() {
        return colors[0] == colors[1] && colors[0] == colors[2] && colors[0] == colors[3];
    }

    /** All points of the generated gradient have one color (one or two equal colors count too). */
    private boolean isSolid() {
        final int c0 = colors[0];
        if (colors[2] == 0 && colors[3] == 0) {
            return colors[1] == 0 || colors[1] == c0;
        }
        if (colors[3] == 0) {
            return colors[1] == c0 && colors[2] == c0;
        }
        return colors[1] == c0 && colors[2] == c0 && colors[3] == c0;
    }

    @Override
    public int getIntrinsicWidth() {
        if (patternBitmap != null) {
            return patternBitmap.getWidth();
        }
        return super.getIntrinsicWidth();
    }

    @Override
    public int getIntrinsicHeight() {
        if (patternBitmap != null) {
            return patternBitmap.getHeight();
        }
        return super.getIntrinsicHeight();
    }

    /* Setters */

    public void setParentView(View view) {
        parentView = new WeakReference<>(view);
    }

    public void setPostInvalidateParent(boolean value) {
        postInvalidateParent = value;
    }

    public void setPatternBitmap(int intensity) {
        setPatternBitmap(intensity, patternBitmap, true);
    }

    public void setPatternBitmap(int intensity, Bitmap bitmap) {
        setPatternBitmap(intensity, bitmap, true);
    }

    /**
     * @param doNotScale a dark pattern within 0.8-1.4 of the cover scale is drawn 1:1 and repeated
     */
    public void setPatternBitmap(int intensity, Bitmap bitmap, boolean doNotScale) {
        this.intensity = intensity;
        this.patternBitmap = bitmap;
        this.doNotScalePattern = doNotScale;
        patternGeneration++;
        invalidateParent();
    }

    /**
     * The wallpaper is static: drawn in two passes and nothing in it animates (the gift is drawn by its own view,
     * see {@link #setGiftView}). The view that draws it may then
     * keep it in a hardware layer, so the two passes run once instead of on every frame of the window; the view
     * decides about its own layer, see {@link #setOnStaticChangedListener}.
     */
    public boolean isStatic() {
        return lastHardwareBackend == BACKEND_TWO_PASS
            && posAnimationProgress >= 1f
            && !isIndeterminateAnimation
            && patternAlpha >= 1f;
    }

    /** Called on the UI thread, never during a draw, when {@link #isStatic()} changes. */
    public void setOnStaticChangedListener(Runnable listener) {
        onStaticChanged = listener;
        notifiedStatic = isStatic();
    }

    /** Outside a draw pass: tells the listener at once, before the next frame starts an animation. */
    private void checkStatic() {
        staticCheckPosted = false;
        final boolean value = isStatic();
        if (value != notifiedStatic) {
            notifiedStatic = value;
            if (onStaticChanged != null) {
                onStaticChanged.run();
            }
        }
    }

    /** From draw(): the listener is told after the frame. */
    private void postStaticCheck() {
        if (onStaticChanged != null && !staticCheckPosted && isStatic() != notifiedStatic) {
            staticCheckPosted = true;
            AndroidUtilities.runOnUIThread(staticCheck);
        }
    }

    /**
     * Rounded corners for small previews. Done by the drawable, not by the renderers: without a pattern the
     * gradient is drawn as a rounded rect, with a pattern the canvas is clipped.
     */
    public void setRoundRadius(int radius) {
        roundRadius = radius;
        invalidateParent();
    }

    public void setPatternAlpha(float alpha) {
        this.patternAlpha = alpha;
        checkStatic();
        invalidateParent();
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSPARENT;
    }

    /* Gift wallpapers */

    public void setPatternGiftPositions(List<WallpaperGiftPatternPosition> giftPositions) {
        giftPatternPositions = giftPositions;
        invalidateParent();
    }

    public void setGiftPatternRandomSeed(long seed) {
        if (giftPatternPositions != null) {
            giftPosition = new Random(seed).nextInt(giftPatternPositions.size());
            invalidateParent();
        }
    }

    public void setGiftPatternBitmap(Bitmap bitmap) {
        patternGiftBitmap = bitmap;
        invalidateParent();
    }

    public void setGiftDrawable(TLRPC.Document document) {
        if (giftImageReceiver == null) {
            giftImageReceiver = new ImageReceiver();
            giftImageReceiver.setAlpha(0.5f);
            giftImageReceiver.setParentView(giftView);
            if (isAttached) {
                giftImageReceiver.onAttachedToWindow();
            }
        }
        giftImageReceiver.setImage(ImageLocation.getForDocument(document), "80_80", null, null, null, 0);
        giftImageReceiver.setAutoRepeatCount(1);
        giftImageReceiver.setAutoRepeat(1);
        invalidateParent();
    }

    /**
     * The view that draws the animated gift, null for none: the gift invalidates only that view, never the
     * wallpaper. The view places itself by {@link #getGiftPlacement} and draws the gift with {@link #drawGift}.
     */
    public void setGiftView(View view) {
        if (giftView == view) {
            return;
        }
        giftView = view;
        if (giftImageReceiver != null) {
            giftImageReceiver.setParentView(view);
        }
        invalidateParent();
    }

    /** Where the gift is, for the current bounds: the gift's own rectangle mapped to the canvas of draw(). */
    public static final class GiftPlacement {
        /** Center of the gift. */
        public float centerX, centerY;
        /** Size of the gift before the rotation. */
        public float width, height;
        /** Clockwise, in degrees, around the center. */
        public float rotation;
        /** Mirrored along its vertical axis after the rotation. */
        public boolean mirrored;
    }

    private final Matrix giftMatrix = new Matrix();
    private final float[] giftValues = new float[9];

    /** False when there is no gift to draw: no gift, no positions or the pattern is not loaded yet. */
    public boolean getGiftPlacement(GiftPlacement out) {
        if (!giftMatrix(giftMatrix)) {
            return false;
        }
        final RectF r = giftPatternPositions.get(giftPosition).rect;
        final float[] v = giftValues;
        giftMatrix.getValues(v);
        final float sx = (float) Math.hypot(v[Matrix.MSCALE_X], v[Matrix.MSKEW_Y]);
        final float sy = (float) Math.hypot(v[Matrix.MSKEW_X], v[Matrix.MSCALE_Y]);
        final float det = v[Matrix.MSCALE_X] * v[Matrix.MSCALE_Y] - v[Matrix.MSKEW_X] * v[Matrix.MSKEW_Y];
        v[0] = r.centerX();
        v[1] = r.centerY();
        giftMatrix.mapPoints(v, 0, v, 0, 1);
        out.centerX = v[0];
        out.centerY = v[1];
        out.width = r.width() * sx;
        out.height = r.height() * sy;
        giftMatrix.getValues(v);
        out.rotation = (float) Math.toDegrees(Math.atan2(v[Matrix.MSKEW_Y], v[Matrix.MSCALE_X]));
        out.mirrored = det < 0;
        return true;
    }

    /** Draws the gift into (0, 0, width, height) of the gift view's canvas. */
    public void drawGift(Canvas canvas, float width, float height) {
        if (giftImageReceiver != null) {
            giftImageReceiver.setImageCoords(0, 0, width, height);
            giftImageReceiver.draw(canvas);
        }
    }

    /** Gift pattern space to the canvas: the origin and the scale the pattern is drawn with. */
    private boolean giftMatrix(Matrix out) {
        final Bitmap pattern = patternBitmap;
        if (pattern == null || giftImageReceiver == null || giftPatternPositions == null || giftPosition < 0 || giftPosition >= giftPatternPositions.size()) {
            return false;
        }
        final Rect b = getBounds();
        final float w = b.width(), h = b.height();
        final int pw = pattern.getWidth(), ph = pattern.getHeight();
        final float coverScale = Math.max(w / pw, h / ph);
        final float x = b.left + (w - pw * coverScale) / 2;
        final float y = b.top + (h - ph * coverScale) / 2;
        float scale = coverScale;
        if (intensity < 0 && doNotScalePattern && scale <= 1.4f && scale >= 0.8f) {
            scale = 1f;
        }
        out.set(giftPatternPositions.get(giftPosition).matrix);
        out.postScale(scale, scale);
        out.postTranslate(x, y);
        return true;
    }

    public void onAttachedToWindow() {
        isAttached = true;
        if (giftImageReceiver != null) {
            giftImageReceiver.onAttachedToWindow();
        }
    }

    public void onDetachedFromWindow() {
        isAttached = false;
        if (giftImageReceiver != null) {
            giftImageReceiver.onDetachedFromWindow();
        }
    }

    /* Drawing */

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (roundRadius <= 0) {
            drawWallpaper(canvas);
            return;
        }
        final Rect b = getBounds();
        roundRect.set(b);
        if (patternBitmap == null && intensity >= 0) {
            drawRoundedGradient(canvas, b);
            updateAnimation();
            return;
        }
        if (roundPath == null) {
            roundPath = new android.graphics.Path();
        }
        roundPath.rewind();
        roundPath.addRoundRect(roundRect, roundRadius, roundRadius, android.graphics.Path.Direction.CW);
        canvas.save();
        canvas.clipPath(roundPath);
        drawWallpaper(canvas);
        canvas.restore();
    }

    private void drawRoundedGradient(Canvas canvas, Rect b) {
        if (roundPaint == null) {
            roundPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        }
        roundPaint.setAlpha(alpha);
        if (isSolid()) {
            roundPaint.setShader(null);
            roundPaint.setColor(solidColor.get(currentBitmap));
            roundPaint.setAlpha(alpha);
        } else {
            if (roundShader == null) {
                roundShader = new BitmapShader(currentBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            final float w = b.width(), h = b.height();
            final float scale = Math.max(w / currentBitmap.getWidth(), h / currentBitmap.getHeight());
            final float x = b.left + (w - currentBitmap.getWidth() * scale) / 2, y = b.top + (h - currentBitmap.getHeight() * scale) / 2;
            roundMatrix.setScale(scale, scale);
            roundMatrix.postTranslate(x, y);
            roundShader.setLocalMatrix(roundMatrix);
            roundPaint.setShader(roundShader);
        }
        canvas.drawRoundRect(roundRect, roundRadius, roundRadius, roundPaint);
    }

    private final RectF boundsF = new RectF();

    /** Lets the wallpaper fill the whole canvas around its bounds (the call screen rotates and scales it). */
    public void setDrawOutsideBounds(boolean drawOutsideBounds) {
        this.drawOutsideBounds = drawOutsideBounds;
    }

    /** A wallpaper never draws outside its bounds, unless {@link #setDrawOutsideBounds} allows it. */
    private void drawWallpaper(@NonNull Canvas canvas) {
        if (drawOutsideBounds) {
            drawClipped(canvas);
            return;
        }
        canvas.save();
        canvas.clipRect(getBounds());
        drawClipped(canvas);
        canvas.restore();
    }

    private void drawClipped(@NonNull Canvas canvas) {
        final Rect b = getBounds();
        final WallpaperFrame f = frame;
        final float w = b.width(), h = b.height();
        f.alpha = alpha;
        boundsF.set(b);
        f.gradient = currentBitmap;
        f.solid = isSolid();
        if (f.solid) {
            f.solidColor = solidColor.get(currentBitmap);
        }

        final Bitmap pattern = patternBitmap;
        WallpaperRenderer renderer;
        if (pattern == null) {
            if (intensity < 0) {
                // a dark wallpaper whose pattern is not loaded yet is black
                f.solidColor = Color.BLACK;
                f.fillRect.set(b);
                renderer = plainColor();
            } else {
                final float scale = Math.max(w / currentBitmap.getWidth(), h / currentBitmap.getHeight());
                final float width = currentBitmap.getWidth() * scale, height = currentBitmap.getHeight() * scale;
                final float x = b.left + (w - width) / 2, y = b.top + (h - height) / 2;
                f.fillRect.set(x, y, x + width, y + height);
                if (!drawOutsideBounds) {
                    f.fillRect.intersect(boundsF);
                }
                f.gradientMatrix.setScale(scale, scale);
                f.gradientMatrix.postTranslate(x, y);
                renderer = f.solid ? plainColor() : plainGradient();
            }
            if (canvas.isHardwareAccelerated()) {
                lastHardwareBackend = -1;
            }
            draw(canvas, renderer);
            postStaticCheck();
            updateAnimation();
            return;
        }

        f.mask = patternMask.get(pattern, patternGiftBitmap, giftPatternPositions, giftPosition);
        final int pw = pattern.getWidth(), ph = pattern.getHeight();
        final float coverScale = Math.max(w / pw, h / ph);
        final float x = b.left + (w - pw * coverScale) / 2;
        final float y = b.top + (h - ph * coverScale) / 2;
        final int strength = (int) (255 * patternAlpha);
        final int backend = backend(canvas);
        if (canvas.isHardwareAccelerated()) {
            lastHardwareBackend = backend;
        }

        if (intensity >= 0) {
            f.fillRect.set(x, y, x + pw * coverScale, y + ph * coverScale);
            setPatternTransform(f, coverScale, x, y);
            setRectToRect(f.gradientMatrix, currentBitmap, f.fillRect);
            f.fillRect.intersect(boundsF);
            f.softLightColor = ColorUtils.setAlphaComponent(patternColor, Color.alpha(patternColor) * strength * intensity / 25500);
            renderer = renderer(backend, f.solid ? KIND_LIGHT_SOLID : lightKind(backend));
            draw(canvas, renderer);
        } else {
            f.fillRect.set(b);
            setRectToRect(f.gradientMatrix, currentBitmap, f.fillRect);
            float scale = coverScale;
            if (doNotScalePattern && scale <= 1.4f && scale >= 0.8f) {
                // repeated 1:1 from the cover position, as the reference does
                scale = 1f;
            }
            setPatternTransform(f, scale, (int) x, (int) y);
            f.darkIntensity = MathUtils.clamp(strength * (-intensity) / 25500f, 0, 1);
            renderer = renderer(backend, f.solid ? KIND_DARK_SOLID : KIND_DARK);
            draw(canvas, renderer);
        }
        postStaticCheck();
        updateAnimation();
    }

    private void draw(Canvas canvas, WallpaperRenderer renderer) {
        renderer.draw(canvas, frame);
    }

    private static void setPatternTransform(WallpaperFrame f, float scale, float tx, float ty) {
        f.patternScale = scale;
        f.patternTx = tx;
        f.patternTy = ty;
        f.patternMatrix.setScale(scale, scale);
        f.patternMatrix.postTranslate(tx, ty);
    }

    private final RectF tmpRect = new RectF();

    private void setRectToRect(Matrix m, Bitmap bitmap, RectF dst) {
        tmpRect.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
        m.setRectToRect(tmpRect, dst, Matrix.ScaleToFit.FILL);
    }

    /* Renderer choice */

    private static int backend(Canvas canvas) {
        if (!canvas.isHardwareAccelerated()) {
            return BACKEND_COMPOSE;
        } else if (Build.VERSION.SDK_INT >= 33) {
            return BACKEND_AGSL;
        } else if (Build.VERSION.SDK_INT >= 28) {
            return BACKEND_COMPOSE;
        } else {
            return BACKEND_TWO_PASS;
        }
    }

    /**
     * A black or white pattern on AGSL gets the soft light computed in the shader, white by the side of 0.25 its
     * gradient's channels are on; any other color samples a soft light texture computed on the CPU.
     */
    private int lightKind(int backend) {
        final int rgb = patternColor & 0xffffff;
        if (backend == BACKEND_AGSL) {
            if (rgb == 0) {
                return KIND_LIGHT_BLACK;
            } else if (rgb == 0xffffff) {
                if (currentHigh <= WHITE_LOW_MAX) {
                    return KIND_LIGHT_WHITE_LOW;
                } else if (currentLow > WHITE_LOW_MAX) {
                    return KIND_LIGHT_WHITE_HIGH;
                }
                return KIND_LIGHT_WHITE_MIXED;
            }
        }
        return KIND_LIGHT;
    }

    private WallpaperRenderer renderer(int backend, int kind) {
        WallpaperRenderer[] set = renderers[backend];
        if (set == null) {
            set = renderers[backend] = new WallpaperRenderer[KIND_COUNT];
        }
        WallpaperRenderer r = set[kind];
        if (r == null) {
            r = set[kind] = createRenderer(backend, kind);
        }
        return r;
    }

    private static WallpaperRenderer createRenderer(int backend, int kind) {
        if (backend == BACKEND_AGSL && Build.VERSION.SDK_INT >= 33) {
            switch (kind) {
                case KIND_LIGHT: return AgslRenderers.light();
                case KIND_LIGHT_BLACK: return AgslRenderers.lightBlack();
                case KIND_LIGHT_WHITE_LOW: return AgslRenderers.lightWhiteLow();
                case KIND_LIGHT_WHITE_HIGH: return AgslRenderers.lightWhiteHigh();
                case KIND_LIGHT_WHITE_MIXED: return AgslRenderers.lightWhiteMixed();
                case KIND_DARK: return AgslRenderers.dark();
                case KIND_LIGHT_SOLID: return AgslRenderers.lightSolid();
                default: return AgslRenderers.darkSolid();
            }
        } else if (backend == BACKEND_TWO_PASS) {
            switch (kind) {
                case KIND_LIGHT: return TwoPassRenderers.light();
                case KIND_DARK: return TwoPassRenderers.dark();
                case KIND_LIGHT_SOLID: return TwoPassRenderers.lightSolid();
                default: return TwoPassRenderers.darkSolid();
            }
        } else {
            switch (kind) {
                case KIND_LIGHT: return ComposeRenderers.light();
                case KIND_DARK: return ComposeRenderers.dark();
                case KIND_LIGHT_SOLID: return ComposeRenderers.lightSolid();
                default: return ComposeRenderers.darkSolid();
            }
        }
    }

    private WallpaperRenderer plainColor() {
        if (plainColor == null) {
            plainColor = PlainRenderers.color();
        }
        return plainColor;
    }

    private WallpaperRenderer plainGradient() {
        if (plainGradient == null) {
            plainGradient = PlainRenderers.gradient();
        }
        return plainGradient;
    }

    /* Gradient animation */

    public void setPhase(int value) {
        phase = value;
        if (phase < 0) {
            phase = 0;
        } else if (phase > 7) {
            phase = 7;
        }
        generateGradient(currentBitmap, phase, interpolator.getInterpolation(posAnimationProgress));
    }

    public void rotatePreview(boolean back) {
        if (posAnimationProgress < 1.0f) {
            return;
        }
        rotatingPreview = true;
        posAnimationProgress = 0.0f;
        rotationBack = back;
        checkStatic();
        invalidateParent();
    }

    public float getPosAnimationProgress() {
        return posAnimationProgress;
    }

    public void setPosAnimationProgress(float posAnimationProgress) {
        this.posAnimationProgress = posAnimationProgress;
        updateAnimation();
    }

    public void switchToNextPosition() {
        switchToNextPosition(false);
    }

    public void switchToNextPosition(boolean fast) {
        if (posAnimationProgress < 1.0f || !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)) {
            invalidateParent();
            return;
        }
        rotatingPreview = false;
        rotationBack = false;
        fastAnimation = fast;
        posAnimationProgress = 0.0f;
        phase--;
        if (phase < 0) {
            phase = 7;
        }
        checkStatic();
        invalidateParent();
        gradientFromCanvas.drawBitmap(currentBitmap, 0, 0, null);
        cacheLow = currentLow;
        cacheHigh = currentHigh;
        generateNextGradient();
    }

    public void generateNextGradient() {
        for (int i = -1; i < ANIMATION_CACHE_BITMAPS_COUNT; i++) {
            float p = (i + 1) / (float) ANIMATION_CACHE_BITMAPS_COUNT;
            generateGradient(i < 0 ? gradientFromBitmap : gradientToBitmap[i], phase, p);
        }
    }

    public void switchToPrevPosition(boolean fast) {
        if (posAnimationProgress < 1.0f) {
            return;
        }
        rotatingPreview = false;
        fastAnimation = fast;
        rotationBack = true;
        posAnimationProgress = 0.0f;
        checkStatic();
        invalidateParent();
        generateGradient(gradientFromBitmap, phase, 0);
        generateNextGradient();
    }

    public void setColors(int c1, int c2, int c3, int c4) {
        setColors(c1, c2, c3, c4, 0, true);
    }

    public void setColors(int c1, int c2, int c3, int c4, Bitmap bitmap) {
        colors[0] = c1;
        colors[1] = c2;
        colors[2] = c3;
        colors[3] = c4;
        generateGradient(bitmap, phase, interpolator.getInterpolation(posAnimationProgress));
    }

    public void setColors(int c1, int c2, int c3, int c4, int rotation, boolean invalidate) {
        if (colors[0] == c1 && colors[1] == c2 && colors[2] == c3 && colors[3] == c4) {
            return;
        }
        colors[0] = c1;
        colors[1] = c2;
        colors[2] = c3;
        colors[3] = c4;
        if (currentBitmap != null) {
            generateGradient(currentBitmap, phase, interpolator.getInterpolation(posAnimationProgress));
            if (invalidate) {
                invalidateParent();
            }
        }
    }

    private final int[] meshColors = new int[4];

    // One or two colors are drawn as the same four-point gradient with neighbouring points of the same color.
    private void generateGradient(Bitmap bitmap, int phase, float progress) {
        final int[] source;
        if (colors[2] != 0 || colors[3] != 0) {
            source = colors;
        } else {
            final int second = colors[1] != 0 ? colors[1] : colors[0];
            meshColors[0] = colors[0];
            meshColors[1] = colors[0];
            meshColors[2] = second;
            meshColors[3] = second;
            source = meshColors;
        }
        Utilities.generateGradient(bitmap, phase, progress, source);

        // the native side blends three colors when the fourth is 0
        final int count = source[3] == 0 ? 3 : 4;
        int low = 255, high = 0;
        for (int i = 0; i < count; i++) {
            final int c = source[i];
            low = Math.min(low, Math.min(Color.red(c), Math.min(Color.green(c), Color.blue(c))));
            high = Math.max(high, Math.max(Color.red(c), Math.max(Color.green(c), Color.blue(c))));
        }
        if (bitmap == currentBitmap) {
            currentLow = low;
            currentHigh = high;
        } else if (bitmap == gradientFromBitmap) {
            // the first bitmap of the cache is always generated first
            cacheLow = low;
            cacheHigh = high;
        } else if (isCacheBitmap(bitmap)) {
            cacheLow = Math.min(cacheLow, low);
            cacheHigh = Math.max(cacheHigh, high);
        }
    }

    private boolean isCacheBitmap(Bitmap bitmap) {
        for (Bitmap b : gradientToBitmap) {
            if (b == bitmap) {
                return true;
            }
        }
        return false;
    }

    private void invalidateParent() {
        if (currentBitmap != null && Looper.myLooper() == Looper.getMainLooper() && !pixelsListeners.isEmpty()) {
            for (PixelsListener listener : pixelsListeners.keySet().toArray(new PixelsListener[0])) {
                if (listener != null) {
                    listener.onPixelsChanged(currentBitmap);
                }
            }
        }
        invalidateSelf();
        if (parentView != null && parentView.get() != null) {
            parentView.get().invalidate();
        }
        if (postInvalidateParent) {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.invalidateMotionBackground);
            updateAnimation();
            AndroidUtilities.cancelRunOnUIThread(updateAnimationRunnable);
            AndroidUtilities.runOnUIThread(updateAnimationRunnable, 16);
        }
    }

    public void setAnimationProgressProvider(GenericProvider<MotionBackgroundDrawable, Float> animationProgressProvider) {
        this.animationProgressProvider = animationProgressProvider;
        updateAnimation();
    }

    public float getIndeterminateSpeedScale() {
        return indeterminateSpeedScale;
    }

    public void setIndeterminateSpeedScale(float indeterminateSpeedScale) {
        this.indeterminateSpeedScale = indeterminateSpeedScale;
    }

    public boolean isIndeterminateAnimation() {
        return isIndeterminateAnimation;
    }

    public void setIndeterminateAnimation(boolean isIndeterminateAnimation) {
        if (!isIndeterminateAnimation && this.isIndeterminateAnimation) {
            float progressPerPhase = 1f / 8f;
            int phase = (int) (posAnimationProgress / progressPerPhase);
            posAnimationProgress = 1f - (posAnimationProgress - phase * progressPerPhase) / progressPerPhase;
            ignoreInterpolator = true;
        }
        this.isIndeterminateAnimation = isIndeterminateAnimation;
        checkStatic();
    }

    public void updateAnimation() {
        long newTime = SystemClock.elapsedRealtime();
        long dt = newTime - lastUpdateTime;
        if (dt > 20) {
            dt = 17;
        }
        lastUpdateTime = newTime;
        if (dt <= 1) {
            return;
        }

        if (isIndeterminateAnimation && posAnimationProgress == 1.0f) {
            posAnimationProgress = 0f;
        }
        if (posAnimationProgress < 1.0f) {
            float progress;
            boolean isNeedGenerateGradient = postInvalidateParent || rotatingPreview;
            if (isIndeterminateAnimation) {
                posAnimationProgress += (dt / 12000f) * indeterminateSpeedScale;
                if (posAnimationProgress >= 1.0f) {
                    posAnimationProgress = 0.0f;
                }
                float progressPerPhase = 1f / 8f;
                phase = (int) (posAnimationProgress / progressPerPhase);
                progress = 1f - (posAnimationProgress - phase * progressPerPhase) / progressPerPhase;
                isNeedGenerateGradient = true;
            } else {
                if (rotatingPreview) {
                    int stageBefore;
                    float progressBefore = interpolator.getInterpolation(posAnimationProgress);
                    if (progressBefore <= 0.25f) {
                        stageBefore = 0;
                    } else if (progressBefore <= 0.5f) {
                        stageBefore = 1;
                    } else if (progressBefore <= 0.75f) {
                        stageBefore = 2;
                    } else {
                        stageBefore = 3;
                    }
                    if (animationProgressProvider != null) {
                        posAnimationProgress = animationProgressProvider.provide(this);
                    } else {
                        posAnimationProgress += dt / (rotationBack ? 1000.0f : 2000.0f);
                    }
                    if (posAnimationProgress > 1.0f) {
                        posAnimationProgress = 1.0f;
                    }
                    if (animationProgressProvider == null && !ignoreInterpolator) {
                        progress = interpolator.getInterpolation(posAnimationProgress);
                    } else {
                        progress = posAnimationProgress;
                    }
                    if (ignoreInterpolator && (progress == 0 || progress == 1)) {
                        ignoreInterpolator = false;
                    }
                    if (stageBefore == 0 && progress > 0.25f ||
                            stageBefore == 1 && progress > 0.5f ||
                            stageBefore == 2 && progress > 0.75f) {
                        if (rotationBack) {
                            phase++;
                            if (phase > 7) {
                                phase = 0;
                            }
                        } else {
                            phase--;
                            if (phase < 0) {
                                phase = 7;
                            }
                        }
                    }
                    if (progress <= 0.25f) {
                        progress /= 0.25f;
                    } else if (progress <= 0.5f) {
                        progress = (progress - 0.25f) / 0.25f;
                    } else if (progress <= 0.75f) {
                        progress = (progress - 0.5f) / 0.25f;
                    } else {
                        progress = (progress - 0.75f) / 0.25f;
                    }
                    if (rotationBack) {
                        progress = 1.0f - progress;
                        if (posAnimationProgress >= 1.0f) {
                            phase++;
                            if (phase > 7) {
                                phase = 0;
                            }
                            progress = 1.0f;
                        }
                    }
                } else {
                    if (animationProgressProvider != null) {
                        posAnimationProgress = animationProgressProvider.provide(this);
                    } else {
                        posAnimationProgress += dt / (fastAnimation ? 300.0f : 500.0f);
                    }
                    if (posAnimationProgress > 1.0f) {
                        posAnimationProgress = 1.0f;
                    }
                    if (animationProgressProvider == null && !ignoreInterpolator) {
                        progress = interpolator.getInterpolation(posAnimationProgress);
                    } else {
                        progress = posAnimationProgress;
                    }
                    if (ignoreInterpolator && (progress == 0 || progress == 1)) {
                        ignoreInterpolator = false;
                    }
                    if (rotationBack) {
                        progress = 1.0f - progress;
                        if (posAnimationProgress >= 1.0f) {
                            phase++;
                            if (phase > 7) {
                                phase = 0;
                            }
                            progress = 1.0f;
                        }
                    }
                }
            }

            if (isNeedGenerateGradient) {
                generateGradient(currentBitmap, phase, progress);
            } else {
                // the cache bitmaps are blended with non-negative weights too
                currentLow = cacheLow;
                currentHigh = cacheHigh;
                if (progress != 1f) {
                    float part = 1f / ANIMATION_CACHE_BITMAPS_COUNT;
                    int i = (int) (progress / part);
                    if (i == 0) {
                        gradientCanvas.drawBitmap(gradientFromBitmap, 0, 0, null);
                    } else {
                        gradientCanvas.drawBitmap(gradientToBitmap[i - 1], 0, 0, null);
                    }
                    float alpha = (progress - i * part) / part;
                    cachePaint.setAlpha((int) (255 * alpha));
                    gradientCanvas.drawBitmap(gradientToBitmap[i], 0, 0, cachePaint);
                } else {
                    gradientCanvas.drawBitmap(gradientToBitmap[ANIMATION_CACHE_BITMAPS_COUNT - 1], 0, 0, cachePaint);
                }
            }
            invalidateParent();
        }
    }
}
