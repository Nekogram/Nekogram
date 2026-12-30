package org.telegram.ui.ActionBar;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.utils.glass.source.GlassSourceBitmap;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourcePaint;
import org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable;

import java.util.Arrays;

/**
 * Backgrounds of service elements over a wallpaper: date pills, action messages, side buttons, selected messages.
 * Over a wallpaper copy each type with a color matrix is a small bitmap with the matrix baked in, otherwise a plain
 * color. The copy may change its pixels in place (a gradient animation): a type is baked again when it is used
 * after that, so only the states in use are baked. Only the theme's state is kept here: the place of the wallpaper
 * comes with every fill, from the drawing view's {@link ServiceFill}.
 */
public final class ServiceBackground {

    /** Larger copies are baked smaller: the service fill is soft anyway, and it is baked again on every change. */
    private static final int MAX_BAKED_SIDE = 120;

    private final State[] states = new State[ServiceType.values().length];

    {
        for (int i = 0; i < states.length; i++) {
            states[i] = new State();
        }
    }

    private final Rect srcRect = new Rect(), dstRect = new Rect();
    private final PorterDuffXfermode srcMode = new PorterDuffXfermode(PorterDuff.Mode.SRC);
    private final GlassSourceBitmap rawSource = new GlassSourceBitmap();

    private int maxBakedSide = MAX_BAKED_SIDE;
    private int darken;
    private @Nullable Bitmap transitionFrom;
    private float transitionProgress = 1f;
    /** Changes with everything a baked bitmap depends on, except the source's pixels. */
    private int config;

    /** Kept here: the drawable holds its listeners weakly. */
    private final MotionBackgroundDrawable.PixelsListener pixelsListener = this::onPixelsChanged;

    public ServiceBackground() {
        MotionBackgroundDrawable.addPixelsListener(pixelsListener);
    }

    /**
     * A gradient copy changed in place: the states baked from it are baked again into the same bitmaps, so the
     * drawings recorded before show the new pixels, as they did when they used the gradient bitmap itself.
     */
    private void onPixelsChanged(Bitmap bitmap) {
        for (State v : states) {
            if (v.baked != null && v.source == bitmap && hasBitmap(v)) {
                bake(v);
            }
        }
    }

    public void setColor(@NonNull ServiceType type, int color) {
        final State v = state(type);
        v.color.setColor(color);
    }

    public int getColor(@NonNull ServiceType type) {
        return state(type).color.getColor();
    }

    /**
     * A small copy of the wallpaper for every type; null: plain colors. The placement lays the copy where the
     * wallpaper draws it; null: the copy covers the place centred, as a picture wallpaper does.
     */
    public void setSource(@Nullable Bitmap source, @Nullable GlassSourceBitmap.Placement placement) {
        for (ServiceType type : ServiceType.values()) {
            setSource(type, source, placement);
        }
    }

    /** The wallpaper copy of one type, e.g. a selection that keeps the gradient where the actions do not. */
    public void setSource(@NonNull ServiceType type, @Nullable Bitmap source, @Nullable GlassSourceBitmap.Placement placement) {
        final State v = state(type);
        v.placement = placement;
        v.bitmap.setPlacement(placement);
        if (v.source != source) {
            v.source = source;
            v.drawableSource = isHardware(source) ? source.copy(Bitmap.Config.ARGB_8888, false) : source;
            v.bakedConfig = -1;
        }
    }

    public @Nullable Bitmap getSource() {
        return state(ServiceType.ACTION).source;
    }

    /** Where the actions' copy is laid; null: it covers the place centred. */
    public @Nullable GlassSourceBitmap.Placement getPlacement() {
        return state(ServiceType.ACTION).placement;
    }

    /**
     * Bakes copies up to this side; a preview of a picture wallpaper keeps it sharp under the elements, as the
     * full size shader did.
     */
    public void setMaxBakedSide(int side) {
        if (maxBakedSide != side) {
            maxBakedSide = side;
            config++;
        }
    }

    /**
     * A color laid over the action states, baked into the copy or composited over the plain color: a preview
     * darkens its elements this way while the chat behind it has a gradient service.
     */
    public void setDarken(int color) {
        if (darken != color) {
            darken = color;
            config++;
        }
    }

    /**
     * The type over the wallpaper copy: the matrix is baked into its bitmap, alpha multiplies its fills. Null
     * matrix: the type stays a plain color.
     */
    public void setMatrix(@NonNull ServiceType type, @Nullable ColorMatrix matrix, int alpha) {
        final State v = state(type);
        final float[] values = matrix != null ? matrix.getArray() : null;
        v.alpha = alpha / 255f;
        if (Arrays.equals(values, v.matrixValues)) {
            return;
        }
        v.matrixValues = values != null ? values.clone() : null;
        v.hasMatrix = matrix != null;
        v.bakePaint.setColorFilter(matrix != null ? new ColorMatrixColorFilter(matrix) : null);
        v.bakedConfig = -1;
    }

    /** The copy fades in from another one by progress, e.g. on a chat theme change; null or 1: no fade. */
    public void setTransition(@Nullable Bitmap from, float progress) {
        if (progress >= 1f) {
            from = null;
        }
        if (transitionFrom != from || from != null && transitionProgress != progress) {
            transitionFrom = from;
            transitionProgress = progress;
            config++;
        }
    }

    /** Whether the action states are drawn from the wallpaper copy. */
    public boolean hasGradient() {
        return hasBitmap(state(ServiceType.ACTION));
    }

    /**
     * Sets up a paint of the caller to fill with the type: the wallpaper covers width x height and the canvas
     * origin is at (x, y) of it. Alpha multiplies the type's.
     */
    public void apply(@NonNull ServiceType type, @NonNull Paint paint, float width, float height, float x, float y, float alpha) {
        final State v = state(type);
        final GlassSourcePaint source = get(v);
        source.applyTo(paint, width, height, x, y, source == v.bitmap ? alpha * v.alpha : alpha);
    }

    /**
     * As {@link #apply}, with the type's wallpaper copy as it is, without the type's matrix, or with the
     * type's plain color: for callers with a color filter of their own.
     */
    public void applyRaw(@NonNull ServiceType type, @NonNull Paint paint, float width, float height, float x, float y, float alpha) {
        final State v = state(type);
        if (hasBitmap(v)) {
            rawSource.setBitmap(v.drawableSource);
            rawSource.setPlacement(v.placement);
            rawSource.applyTo(paint, width, height, x, y, alpha * v.alpha);
        } else {
            v.color.applyTo(paint, width, height, x, y, alpha);
        }
    }

    /**
     * The paint of the type's theme key, for code that asks for a theme paint by key and has no place of its own:
     * set up again on every call over the whole screen. Views use their {@link ServiceFill}.
     */
    public @NonNull Paint getKeyPaint(@NonNull ServiceType type) {
        final Paint paint = state(type).keyPaint;
        apply(type, paint, AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y, 0, 0, 1f);
        return paint;
    }

    private @NonNull State state(@NonNull ServiceType type) {
        return states[type.ordinal()];
    }

    private static boolean hasBitmap(State v) {
        return v.hasMatrix && v.drawableSource != null && !v.drawableSource.isRecycled();
    }

    private @NonNull GlassSourcePaint get(State v) {
        if (!hasBitmap(v)) {
            if (v != state(ServiceType.MESSAGE_SELECTED) && darken != 0) {
                v.darkenedColor.setColor(ColorUtils.compositeColors(darken, v.color.getColor()));
                return v.darkenedColor;
            }
            return v.color;
        }
        bake(v);
        return v.bitmap;
    }

    private void bake(State v) {
        final Bitmap source = v.drawableSource;
        final int generation = source.getGenerationId();
        if (v.bakedConfig == config && v.bakedGeneration == generation && v.baked != null) {
            return;
        }
        v.bakedConfig = config;
        v.bakedGeneration = generation;

        final float scale = Math.min(1f, (float) maxBakedSide / Math.max(source.getWidth(), source.getHeight()));
        final int width = Math.max(1, Math.round(source.getWidth() * scale));
        final int height = Math.max(1, Math.round(source.getHeight() * scale));
        if (v.baked == null || v.baked.getWidth() != width || v.baked.getHeight() != height) {
            v.baked = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            v.bakedCanvas = new Canvas(v.baked);
            v.bitmap.setBitmap(v.baked);
        }

        // the matrices are affine and a fade mixes by weights summing to 1: filtering each layer equals
        // filtering the mix. The first layer replaces the old pixels (the copies are opaque), so the bitmap is
        // never cleared in between
        dstRect.set(0, 0, width, height);
        v.bakePaint.setAlpha(0xFF);
        v.bakePaint.setXfermode(srcMode);
        final Bitmap from = transitionFrom != null && !transitionFrom.isRecycled() && !isHardware(transitionFrom) ? transitionFrom : null;
        if (from != null) {
            srcRect.set(0, 0, from.getWidth(), from.getHeight());
            v.bakedCanvas.drawBitmap(from, srcRect, dstRect, v.bakePaint);
            v.bakePaint.setXfermode(null);
            v.bakePaint.setAlpha(Math.round(0xFF * transitionProgress));
        }
        srcRect.set(0, 0, source.getWidth(), source.getHeight());
        v.bakedCanvas.drawBitmap(source, srcRect, dstRect, v.bakePaint);
        v.bakePaint.setXfermode(null);
        if (darken != 0 && v != state(ServiceType.MESSAGE_SELECTED)) {
            v.bakedCanvas.drawColor(darken);
        }
    }

    /** Bitmap.Config.HARDWARE does not exist before API 26: reading the field there throws. */
    private static boolean isHardware(@Nullable Bitmap bitmap) {
        return bitmap != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.getConfig() == Bitmap.Config.HARDWARE;
    }

    private static final class State {
        @Nullable float[] matrixValues;
        final GlassSourceBitmap bitmap = new GlassSourceBitmap();
        final GlassSourceColor color = new GlassSourceColor();
        final GlassSourceColor darkenedColor = new GlassSourceColor();
        final Paint bakePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Paint keyPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        @Nullable Bitmap source;
        @Nullable GlassSourceBitmap.Placement placement;
        /** The source, or its software copy where the source cannot be drawn into a bitmap. */
        @Nullable Bitmap drawableSource;
        boolean hasMatrix;
        float alpha = 1f;
        int bakedConfig = -1;
        int bakedGeneration;
        @Nullable Bitmap baked;
        @Nullable Canvas bakedCanvas;
    }
}
