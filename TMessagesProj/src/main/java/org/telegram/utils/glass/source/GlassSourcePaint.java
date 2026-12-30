package org.telegram.utils.glass.source;

import android.graphics.Paint;

import androidx.annotation.NonNull;

/**
 * A source any paint can fill with: it sets the paint's shader and the shader's matrix, or a plain color. The source
 * keeps nothing of a fill: the place is passed with every call, and a shader belongs to the paint it was set to.
 * Everything else of the paint (color filter, path effect, style) is the caller's.
 */
public interface GlassSourcePaint extends GlassSource {

    /**
     * Sets the paint up to fill with the source: it covers width x height (center crop, or where the source's own
     * placement lays it), and the canvas origin is at (x, y) of it. Alpha multiplies the source's own.
     */
    void applyTo(@NonNull Paint paint, float width, float height, float x, float y, float alpha);

    static int alpha(int alpha, float multiplier) {
        return Math.round(alpha * Math.max(0f, Math.min(1f, multiplier)));
    }
}
