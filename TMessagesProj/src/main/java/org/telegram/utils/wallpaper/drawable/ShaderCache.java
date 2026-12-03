package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Build;

import java.lang.ref.WeakReference;

/** A BitmapShader rebuilt only when the bitmap instance changes. */
final class ShaderCache {
    private final Shader.TileMode tileMode;
    private WeakReference<Bitmap> bitmap;
    private boolean nearest;
    BitmapShader shader;

    ShaderCache(Shader.TileMode tileMode) {
        this.tileMode = tileMode;
    }

    /** @return true when a new shader was created */
    boolean setup(Bitmap b) {
        if (shader != null && bitmap != null && bitmap.get() == b) {
            return false;
        }
        bitmap = new WeakReference<>(b);
        shader = new BitmapShader(b, tileMode, tileMode);
        applyFilter();
        return true;
    }

    /** Nearest sampling where the bitmap maps 1:1 (API 33+, as the reference renderer does). */
    void setNearest(boolean nearest) {
        if (this.nearest != nearest) {
            this.nearest = nearest;
            applyFilter();
        }
    }

    private void applyFilter() {
        if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shader.setFilterMode(nearest ? BitmapShader.FILTER_MODE_NEAREST : BitmapShader.FILTER_MODE_LINEAR);
        }
    }

    private static final Matrix tmpInverse = new Matrix();
    private static final float[] tmpPts = new float[4];

    /** Canvas to bitmap mapping of a scale+translate matrix: scaleX, scaleY, translateX, translateY. */
    static void toBitmapSpace(Matrix bitmapToCanvas, float[] out) {
        bitmapToCanvas.invert(tmpInverse);
        tmpPts[0] = 0;
        tmpPts[1] = 0;
        tmpPts[2] = 1;
        tmpPts[3] = 1;
        tmpInverse.mapPoints(tmpPts);
        out[0] = tmpPts[2] - tmpPts[0];
        out[1] = tmpPts[3] - tmpPts[1];
        out[2] = tmpPts[0];
        out[3] = tmpPts[1];
    }

    static boolean isOne(float x) {
        return Math.abs(x - 1.0f) <= 1e-4f;
    }
}
