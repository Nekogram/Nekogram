package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;

/**
 * One pass ComposeShader renderers: hardware canvas on API 28-32 and any software canvas.
 *
 * Every nested ComposeShader is one more blend per pixel, so the chains are kept to one blend where
 * possible; one color needs no ComposeShader at all (see Solid).
 * Light: gradient SRC_OVER (soft light gradient DST_IN pattern).
 * Dark: darkened gradient SRC_OVER inverted mask; the inverted mask is black with alpha 1 - a,
 * so the result is gradient * k * a and already opaque, no black underlay is needed.
 */
final class ComposeRenderers {

    private ComposeRenderers() {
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

    private static final PorterDuffXfermode SRC = new PorterDuffXfermode(PorterDuff.Mode.SRC);

    private static abstract class Base implements WallpaperRenderer {
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        final ShaderCache pattern = new ShaderCache(Shader.TileMode.REPEAT);
        private final float[] tmp = new float[4];

        /** @return true when the pattern shader was recreated */
        final boolean setupPattern(Bitmap mask, WallpaperFrame f) {
            final boolean changed = pattern.setup(mask);
            pattern.shader.setLocalMatrix(f.patternMatrix);
            ShaderCache.toBitmapSpace(f.patternMatrix, tmp);
            pattern.setNearest(ShaderCache.isOne(tmp[0]) && ShaderCache.isOne(tmp[1]));
            return changed;
        }

        final void drawShader(Canvas canvas, WallpaperFrame f) {
            if (f.alpha >= 255) {
                paint.setXfermode(SRC);
                paint.setAlpha(255);
            } else {
                paint.setXfermode(null);
                paint.setAlpha(f.alpha);
            }
            canvas.drawRect(f.fillRect, paint);
        }
    }

    private static final class Light extends Base {
        final ShaderCache gradient = new ShaderCache(Shader.TileMode.CLAMP);
        final ShaderCache softLight = new ShaderCache(Shader.TileMode.CLAMP);

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            boolean changed = setupPattern(f.mask, f);
            changed |= gradient.setup(f.gradient);
            changed |= softLight.setup(f.softLight());
            gradient.shader.setLocalMatrix(f.gradientMatrix);
            softLight.shader.setLocalMatrix(f.gradientMatrix);
            if (changed || paint.getShader() == null) {
                paint.setShader(new ComposeShader(
                    gradient.shader,
                    new ComposeShader(softLight.shader, pattern.shader, PorterDuff.Mode.DST_IN),
                    PorterDuff.Mode.SRC_OVER));
            }
            drawShader(canvas, f);
        }
    }

    private static final class Dark extends Base {
        final ShaderCache gradient = new ShaderCache(Shader.TileMode.CLAMP);

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            boolean changed = setupPattern(f.invertedMask(), f);
            changed |= gradient.setup(f.darkenedGradient());
            gradient.shader.setLocalMatrix(f.gradientMatrix);
            if (changed || paint.getShader() == null) {
                paint.setShader(new ComposeShader(gradient.shader, pattern.shader, PorterDuff.Mode.SRC_OVER));
            }
            drawShader(canvas, f);
        }
    }

    /**
     * One color: no ComposeShader. The ALPHA_8 mask as the shader takes the paint's color,
     * and a DST_OVER color filter puts the other color under it: paint * a + filter * (1 - a), opaque.
     */
    private static abstract class Solid extends Base {
        private int lastFilterColor;
        private boolean filterSet;

        final void drawMask(Canvas canvas, WallpaperFrame f, int paintColor, int filterColor) {
            setupPattern(f.mask, f);
            if (paint.getShader() != pattern.shader) {
                paint.setShader(pattern.shader);
            }
            if (!filterSet || lastFilterColor != filterColor) {
                filterSet = true;
                lastFilterColor = filterColor;
                paint.setColorFilter(new PorterDuffColorFilter(filterColor, PorterDuff.Mode.DST_OVER));
            }
            paint.setColor(paintColor);
            drawShader(canvas, f);
        }
    }

    /** soft light color * a + color * (1 - a) */
    private static final class LightSolid extends Solid {
        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawMask(canvas, f, f.softLightSolid(), f.solidColor);
        }
    }

    /** color * k * a + black * (1 - a) */
    private static final class DarkSolid extends Solid {
        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            drawMask(canvas, f, f.darkenedSolid(), Color.BLACK);
        }
    }
}
