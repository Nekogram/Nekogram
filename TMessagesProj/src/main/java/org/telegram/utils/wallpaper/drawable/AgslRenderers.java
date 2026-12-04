package org.telegram.utils.wallpaper.drawable;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

import androidx.annotation.RequiresApi;

import org.intellij.lang.annotations.Language;

/**
 * One pass AGSL renderers, API 33+ on a hardware canvas.
 *
 * Child shaders carry their transforms as local matrices and are evaluated at the fragment
 * position: Skia then computes the texture coordinates outside the fragment shader, which measured
 * a few percent faster on Adreno than transforming the coordinates in AGSL.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class AgslRenderers {

    private AgslRenderers() {
    }

    static WallpaperRenderer light() {
        return new Light();
    }

    /** Soft light of black, computed per pixel: no soft light texture. */
    static WallpaperRenderer lightBlack() {
        return new LightComputed(LIGHT_BLACK);
    }

    /** Soft light of white on a gradient whose channels are all at most 0.25: the polynomial part only. */
    static WallpaperRenderer lightWhiteLow() {
        return new LightComputed(LIGHT_WHITE_LOW);
    }

    /** Soft light of white on a gradient whose channels are all above 0.25: the square root part only. */
    static WallpaperRenderer lightWhiteHigh() {
        return new LightComputed(LIGHT_WHITE_HIGH);
    }

    /** Soft light of white on a gradient with channels on both sides of 0.25: the smaller of both parts. */
    static WallpaperRenderer lightWhiteMixed() {
        return new LightComputed(LIGHT_WHITE_MIXED);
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

    /** mix(gradient, soft light gradient, pattern alpha) */
    @Language("AGSL")
    private static final String LIGHT =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        uniform shader shaderGradientSoftLight;
        half4 main(float2 p) {
            half a = shaderPattern.eval(p).a;
            half4 gradient = shaderGradient.eval(p);
            half4 gradientSoftLight = shaderGradientSoftLight.eval(p);
            return half4(mix(gradient.rgb, gradientSoftLight.rgb, a), 1.0);
        }
        """;

    /*
     * Soft light of an opaque black or white source over the opaque gradient g, per channel, as Skia defines it:
     *   black: g * g
     *   white: 16g³ - 12g² + 4g for g <= 0.25, sqrt(g) above (both 0.5 with slope 1 at 0.25)
     * mixed with the gradient by the pattern alpha times the strength (the pattern color's alpha).
     */

    @Language("AGSL")
    private static final String LIGHT_BLACK =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        uniform half strength;
        half4 main(float2 p) {
            half3 g = shaderGradient.eval(p).rgb;
            return half4(mix(g, g * g, strength * shaderPattern.eval(p).a), 1.0);
        }
        """;

    @Language("AGSL")
    private static final String LIGHT_WHITE_LOW =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        uniform half strength;
        half4 main(float2 p) {
            half3 g = shaderGradient.eval(p).rgb;
            half3 s = ((16.0 * g - 12.0) * g + 4.0) * g;
            return half4(mix(g, s, strength * shaderPattern.eval(p).a), 1.0);
        }
        """;

    @Language("AGSL")
    private static final String LIGHT_WHITE_HIGH =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        uniform half strength;
        half4 main(float2 p) {
            half3 g = shaderGradient.eval(p).rgb;
            return half4(mix(g, sqrt(g), strength * shaderPattern.eval(p).a), 1.0);
        }
        """;

    /**
     * Both parts touch at 0.25 and the polynomial stays below the root up to about 0.18 and above it past 0.25,
     * so their minimum is the exact value except on 0.18..0.25, where it is off by at most 0.2 / 255.
     * Selecting the part with step() measured slower than sampling a soft light texture.
     */
    @Language("AGSL")
    private static final String LIGHT_WHITE_MIXED =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        uniform half strength;
        half4 main(float2 p) {
            half3 g = shaderGradient.eval(p).rgb;
            half3 s = min(((16.0 * g - 12.0) * g + 4.0) * g, sqrt(g));
            return half4(mix(g, s, strength * shaderPattern.eval(p).a), 1.0);
        }
        """;

    /** gradient * pattern alpha, on black; the gradient is multiplied by the intensity on the CPU */
    @Language("AGSL")
    private static final String DARK =
        """
        uniform shader shaderPattern;
        uniform shader shaderGradient;
        half4 main(float2 p) {
            return half4(shaderGradient.eval(p).rgb * shaderPattern.eval(p).a, 1.0);
        }
        """;

    @Language("AGSL")
    private static final String LIGHT_SOLID =
        """
        uniform shader shaderPattern;
        layout(color) uniform half4 colorGradient;
        layout(color) uniform half4 colorSoftLight;
        half4 main(float2 p) {
            half a = shaderPattern.eval(p).a;
            return half4(mix(colorGradient.rgb, colorSoftLight.rgb, a), 1.0);
        }
        """;

    /** the color is multiplied by the intensity on the CPU */
    @Language("AGSL")
    private static final String DARK_SOLID =
        """
        uniform shader shaderPattern;
        layout(color) uniform half4 color;
        half4 main(float2 p) {
            return half4(color.rgb * shaderPattern.eval(p).a, 1.0);
        }
        """;

    private static final PorterDuffXfermode SRC = new PorterDuffXfermode(PorterDuff.Mode.SRC);

    private static abstract class Base implements WallpaperRenderer {
        final Paint paint = new Paint();
        final RuntimeShader shader;
        final ShaderCache pattern = new ShaderCache(Shader.TileMode.REPEAT);
        private final float[] tmp = new float[4];
        private final Matrix lastPatternMatrix = new Matrix();
        private final Matrix lastGradientMatrix = new Matrix();
        private boolean gradientMatrixSet;

        Base(@Language("AGSL") String source) {
            shader = new RuntimeShader(source);
            paint.setShader(shader);
        }

        /**
         * A child's local matrix reaches the RuntimeShader only when the child is set again,
         * so it is set on every change of the bitmap or the matrix.
         */
        final void setupPattern(WallpaperFrame f) {
            final boolean created = pattern.setup(f.mask);
            if (created || !lastPatternMatrix.equals(f.patternMatrix)) {
                lastPatternMatrix.set(f.patternMatrix);
                pattern.shader.setLocalMatrix(f.patternMatrix);
                ShaderCache.toBitmapSpace(f.patternMatrix, tmp);
                pattern.setNearest(ShaderCache.isOne(tmp[0]) && ShaderCache.isOne(tmp[1]));
                shader.setInputBuffer("shaderPattern", pattern.shader);
            }
        }

        /** @return true when the gradient matrix changed since the last frame */
        final boolean gradientMatrixChanged(WallpaperFrame f) {
            if (!gradientMatrixSet || !lastGradientMatrix.equals(f.gradientMatrix)) {
                gradientMatrixSet = true;
                lastGradientMatrix.set(f.gradientMatrix);
                return true;
            }
            return false;
        }

        final void setupChild(String name, ShaderCache child, Bitmap bitmap, Matrix matrix, boolean matrixChanged) {
            if (child.setup(bitmap) || matrixChanged) {
                child.shader.setLocalMatrix(matrix);
                shader.setInputBuffer(name, child.shader);
            }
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

        Light() {
            super(LIGHT);
        }

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            setupPattern(f);
            final boolean moved = gradientMatrixChanged(f);
            setupChild("shaderGradient", gradient, f.gradient, f.gradientMatrix, moved);
            setupChild("shaderGradientSoftLight", softLight, f.softLight(), f.gradientMatrix, moved);
            drawShader(canvas, f);
        }
    }

    /** Soft light computed from the gradient in the shader; the strength is a uniform instead of a baked texture. */
    private static final class LightComputed extends Base {
        final ShaderCache gradient = new ShaderCache(Shader.TileMode.CLAMP);
        private int lastStrength = -1;

        LightComputed(@Language("AGSL") String source) {
            super(source);
        }

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            setupPattern(f);
            setupChild("shaderGradient", gradient, f.gradient, f.gradientMatrix, gradientMatrixChanged(f));
            final int strength = Color.alpha(f.softLightColor);
            if (strength != lastStrength) {
                lastStrength = strength;
                shader.setFloatUniform("strength", strength / 255f);
            }
            drawShader(canvas, f);
        }
    }

    private static final class Dark extends Base {
        final ShaderCache gradient = new ShaderCache(Shader.TileMode.CLAMP);

        Dark() {
            super(DARK);
        }

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            setupPattern(f);
            setupChild("shaderGradient", gradient, f.darkenedGradient(), f.gradientMatrix, gradientMatrixChanged(f));
            drawShader(canvas, f);
        }
    }

    private static final class LightSolid extends Base {
        private int lastColor, lastSoftLight;
        private boolean colorsSet;

        LightSolid() {
            super(LIGHT_SOLID);
        }

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            setupPattern(f);
            final int softLight = f.softLightSolid();
            if (!colorsSet || lastColor != f.solidColor || lastSoftLight != softLight) {
                colorsSet = true;
                lastColor = f.solidColor;
                lastSoftLight = softLight;
                shader.setColorUniform("colorGradient", f.solidColor);
                shader.setColorUniform("colorSoftLight", softLight);
            }
            drawShader(canvas, f);
        }
    }

    private static final class DarkSolid extends Base {
        private int lastColor;
        private boolean colorSet;

        DarkSolid() {
            super(DARK_SOLID);
        }

        @Override
        public void draw(Canvas canvas, WallpaperFrame f) {
            setupPattern(f);
            final int color = f.darkenedSolid();
            if (!colorSet || lastColor != color) {
                colorSet = true;
                lastColor = color;
                shader.setColorUniform("color", color);
            }
            drawShader(canvas, f);
        }
    }
}
