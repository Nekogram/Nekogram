// [DICTATION] The field's border light on the glass islands around it (stop drop, Enhance, undo): a soft reflection of
// the flowing border colour on the side facing the field, and a thin specular rim. Shared, allocation-free.
package org.telegram.ui.Dictation;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;

final class GlassLight {

    private static final Paint reflect = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final LinearGradient up = new LinearGradient(0, 0, 0, 1, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP);
    private static final LinearGradient rimG = new LinearGradient(0, 0, 0, 1, new int[]{0xD9FFFFFF, 0x33FFFFFF, 0x0DFFFFFF, 0x26FFFFFF},
        new float[]{0f, .4f, .75f, 1f}, Shader.TileMode.CLAMP);
    private static final Matrix m = new Matrix();
    private static final RectF r = new RectF();

    static {
        reflect.setShader(up);
        rim.setShader(rimG);
        rim.setStyle(Paint.Style.STROKE);
    }

    private GlassLight() {}

    private static final int STEPS = 48;
    private static int lightA = 0xFF00A9B4, lightB = 0xFF1E8EE6;

    /** Day anchors from the glow constructor (cached filters are rebuilt). */
    static void setLightColors(int a, int b) {
        if (lightA == a && lightB == b) return;
        lightA = a;
        lightB = b;
        java.util.Arrays.fill(filters[0], null);
    }
    private static final android.graphics.ColorFilter[][] filters = new android.graphics.ColorFilter[2][STEPS + 1];

    /** The border's current colour step (same palette / speed as the glow's flow), 0..STEPS. */
    private static int borderStep() {
        final double t = SystemClock.uptimeMillis() / 1000.0;
        return Math.round((.5f + .5f * (float) Math.sin(t * .9 + 1.3)) * STEPS);
    }

    /** Cached SRC_IN filters — at most STEPS + 1 per theme, never one per frame. */
    private static android.graphics.ColorFilter filter(boolean dark) {
        final int k = borderStep();
        android.graphics.ColorFilter f = filters[dark ? 1 : 0][k];
        if (f == null) {
            final float ph = k / (float) STEPS;
            final int col = dark ? DictationGlow.nightTint(ColorUtils.blendARGB(0xFF1F6BFF, 0xFF8E5BFF, ph)) : ColorUtils.blendARGB(lightA, lightB, ph); // Light: the constructor palette [DICT-NIGHT-HUE]
            f = filters[dark ? 1 : 0][k] = new android.graphics.PorterDuffColorFilter(col, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        return f;
    }

    /** Lower part of the shape (towards the field) picks up the border colour, brighter while a speech wave passes. */
    static void drawReflection(Canvas c, float l, float t, float rr, float b, float radius, boolean dark, float alpha, float boost) {
        if (alpha <= 0.01f) return;
        reflect.setColorFilter(filter(dark));
        m.setScale(1, (b - t) * .65f);
        m.postTranslate(0, t + (b - t) * .35f);
        up.setLocalMatrix(m);
        reflect.setAlpha((int) (255 * alpha * Math.min(1f, (dark ? .26f : .2f) + .11f * boost)));
        r.set(l, t, rr, b);
        c.drawRoundRect(r, radius, radius, reflect);
    }

    static void drawSpecularRim(Canvas c, float l, float t, float rr, float b, float radius, float alpha) {
        if (alpha <= 0.01f) return;
        m.setScale(1, b - t);
        m.postTranslate(0, t);
        rimG.setLocalMatrix(m);
        rim.setStrokeWidth(Math.max(1f, AndroidUtilities.dpf2(.75f)));
        rim.setAlpha((int) (255 * alpha));
        final float in = AndroidUtilities.dpf2(.4f);
        r.set(l + in, t + in, rr - in, b - in);
        c.drawRoundRect(r, radius - in, radius - in, rim);
    }
}
