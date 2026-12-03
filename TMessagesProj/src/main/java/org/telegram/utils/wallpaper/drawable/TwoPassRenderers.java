package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Two pass renderers for a hardware canvas below API 28, where ComposeShader is not accelerated:
 * the gradient first, then the ALPHA_8 pattern mask over it.
 *
 * Light: gradient, then the mask with a BitmapShader of the soft light gradient: g(1-a) + S a.
 * Dark: gradient multiplied by the strength on the CPU, then the inverted mask in black: g k a.
 * The mask is always drawn as concat(matrix) + drawBitmap(mask, 0, 0): with drawBitmap(src, dst)
 * old HWUI on Adreno maps the paint's shader to other coordinates.
 * An alpha below 255 is applied to each pass, which is not exact over a non-black background.
 */
final class TwoPassRenderers {

    private TwoPassRenderers() {
    }

    static WallpaperRenderer light() {
        return new Light();
    }

    static WallpaperRenderer dark() {
        return new Dark();
    }

    static WallpaperRenderer lightSolid() {
        return new LightSolid();
    }

    static WallpaperRenderer darkSolid() {
        return new DarkSolid();
    }

    private static abstract class Base implements WallpaperRenderer {
        final Paint gradientPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Paint colorPaint = new Paint();
        final Paint maskPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

        final void drawGradient(Canvas canvas, Bitmap gradient, WallpaperFrame f) {
            gradientPaint.setAlpha(f.alpha);
            canvas.save();
            canvas.concat(f.gradientMatrix);
            canvas.drawBitmap(gradient, 0, 0, gradientPaint);
            canvas.restore();
        }

        final void drawColor(Canvas canvas, int color, WallpaperFrame f) {
            colorPaint.setColor(color);
            colorPaint.setAlpha(f.alpha);
            canvas.drawRect(f.fillRect, colorPaint);
        }

        /** The light pattern covers the fill rect: one bitmap. */
        final void drawMask(Canvas canvas, Bitmap mask, WallpaperFrame f) {
            maskPaint.setAlpha(f.alpha);
            canvas.save();
            canvas.concat(f.patternMatrix);
            canvas.drawBitmap(mask, 0, 0, maskPaint);
            canvas.restore();
        }

        /** The dark pattern repeats over the fill rect when drawn 1:1: one bitmap per tile. */
        final void drawMaskTiled(Canvas canvas, Bitmap mask, WallpaperFrame f) {
            maskPaint.setShader(null);
            maskPaint.setColor(Color.BLACK);
            maskPaint.setAlpha(f.alpha);
            final RectF r = f.fillRect;
            final float s = f.patternScale;
            final float tw = mask.getWidth() * s, th = mask.getHeight() * s;
            final int i0 = (int) Math.floor((r.left - f.patternTx) / tw);
            final int i1 = (int) Math.ceil((r.right - f.patternTx) / tw);
            final int j0 = (int) Math.floor((r.top - f.patternTy) / th);
            final int j1 = (int) Math.ceil((r.bottom - f.patternTy) / th);
            for (int j = j0; j < j1; j++) {
                for (int i = i0; i < i1; i++) {
                    canvas.save();
                    canvas.translate(f.patternTx + i * tw, f.patternTy + j * th);
                    canvas.scale(s, s);
                    canvas.drawBitmap(mask, 0, 0, maskPaint);
                    canvas.restore();
                }
            }
        }
    }

    private static final class Light extends Base {
        private final ShaderCache softLight = new ShaderCache(Shader.TileMode.CLAMP);
        private final Matrix local = new Matrix();
        private final Matrix inverse = new Matrix();

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawGradient(canvas, f.gradient, f);
            softLight.setup(f.softLight());
            // the shader is evaluated in mask space: gradient to canvas, then canvas to mask
            f.patternMatrix.invert(inverse);
            local.set(f.gradientMatrix);
            local.postConcat(inverse);
            final BitmapShader shader = softLight.shader;
            shader.setLocalMatrix(local);
            maskPaint.setShader(shader);
            drawMask(canvas, f.mask, f);
        }
    }

    private static final class LightSolid extends Base {
        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawColor(canvas, f.solidColor, f);
            maskPaint.setShader(null);
            maskPaint.setColor(f.softLightSolid());
            drawMask(canvas, f.mask, f);
        }
    }

    private static final class Dark extends Base {
        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawGradient(canvas, f.darkenedGradient(), f);
            drawMaskTiled(canvas, f.invertedMask(), f);
        }
    }

    private static final class DarkSolid extends Base {
        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawColor(canvas, f.darkenedSolid(), f);
            drawMaskTiled(canvas, f.invertedMask(), f);
        }
    }
}
