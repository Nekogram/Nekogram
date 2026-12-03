package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;

/**
 * Everything a renderer needs for one draw: prepared by the drawable, read by the renderer.
 * Derived bitmaps (soft light, darkened gradient, inverted mask) are computed on first request
 * and memoized, so only what the chosen renderer asks for is ever computed.
 */
final class WallpaperFrame {

    /** Drawable alpha, the transparency of the whole wallpaper. */
    int alpha = 255;

    /** Area the renderer fills: the pattern rectangle for a light wallpaper, the bounds for a dark one. */
    final RectF fillRect = new RectF();

    /** Gradient bitmap to canvas. */
    final Matrix gradientMatrix = new Matrix();
    /** Pattern mask to canvas: scale {@link #patternScale}, then translate to the tile origin. */
    final Matrix patternMatrix = new Matrix();
    float patternScale = 1f;
    float patternTx, patternTy;

    Bitmap gradient;
    /** All gradient points have one color: renderers draw {@link #solidColor} instead of sampling. */
    boolean solid;
    int solidColor;

    /** ALPHA_8 pattern with gifts, null without a pattern. */
    Bitmap mask;
    /** Light wallpaper: pattern color with the pattern strength as its alpha, the soft light source. */
    int softLightColor;
    /** Dark wallpaper: pattern strength, 0..1. */
    float darkIntensity;

    private final WallpaperMemos.SoftLight softLight = new WallpaperMemos.SoftLight();
    private final WallpaperMemos.SoftLightSolid softLightSolid = new WallpaperMemos.SoftLightSolid();
    private final WallpaperMemos.Darkened darkened = new WallpaperMemos.Darkened();
    private final WallpaperMemos.InvertedMask invertedMask = new WallpaperMemos.InvertedMask();

    Bitmap softLight() {
        return softLight.get(gradient, softLightColor);
    }

    int softLightSolid() {
        return softLightSolid.get(solidColor, softLightColor);
    }

    Bitmap darkenedGradient() {
        return darkened.get(gradient, darkIntensity);
    }

    int darkenedSolid() {
        return WallpaperMemos.Darkened.darken(solidColor, darkIntensity);
    }

    /** Built on the first request and kept for the drawable's lifetime; rebuilt when the mask changes. */
    Bitmap invertedMask() {
        return invertedMask.get(mask);
    }

}
