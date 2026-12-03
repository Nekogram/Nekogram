package org.telegram.utils.wallpaper.drawable;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Wallpapers without a pattern: one color, or the gradient bitmap. */
final class PlainRenderers {

    private PlainRenderers() {
    }

    static WallpaperRenderer color() {
        return new Color();
    }

    static WallpaperRenderer gradient() {
        return new Gradient();
    }

    private static final class Color implements WallpaperRenderer {
        private final Paint paint = new Paint();

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            paint.setColor(f.solidColor);
            paint.setAlpha(f.alpha);
            canvas.drawRect(f.fillRect, paint);
        }
    }

    private static final class Gradient implements WallpaperRenderer {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            paint.setAlpha(f.alpha);
            canvas.save();
            canvas.concat(f.gradientMatrix);
            canvas.drawBitmap(f.gradient, 0, 0, paint);
            canvas.restore();
        }
    }
}
