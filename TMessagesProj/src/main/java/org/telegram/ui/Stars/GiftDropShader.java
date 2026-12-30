package org.telegram.ui.Stars;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

/**
 * A gift's glass drop round the profile's avatar (AGSL, Android 13+): the lens over what is behind it, the body drawn under
 * the gift and the glass front drawn over it, the symbol's stars in both. Local units are dp, the drop's centre at (0, 0).
 * The only class that touches RuntimeShader, RenderNode and RenderEffect for the drops.
 */
@RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
public final class GiftDropShader {

    /** How far (dp) the drop's shape can reach this frame, as shapeReach() of gift_drop.agsl; the halo past it. */
    private float shapeReach, haloReach;

    /** The body's circle (dp, round the drop's centre): its shape and the halo; the shader draws nothing past it. */
    public float bodyReach() {
        return shapeReach + haloReach;
    }

    /** The lens's capture reaches this many drop radii beyond the drop: past the rim's largest pull (and the sway's). */
    private static final float LENS_REACH = (1.47f + 0.02f) * 1.1f;
    private static final int STARS_UNIFORM = 128;

    private static String code;
    private static Shader empty;

    public final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint front = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RuntimeShader bodyShader, frontShader, lensShader;
    private final RuntimeShader[] shaders;
    private final RenderNode lensNode = new RenderNode("giftLens");
    private final float[] stars = new float[STARS_UNIFORM];

    private GiftDropShader(RuntimeShader bodyShader, RuntimeShader frontShader, RuntimeShader lensShader) {
        this.bodyShader = bodyShader;
        this.frontShader = frontShader;
        this.lensShader = lensShader;
        shaders = new RuntimeShader[]{bodyShader, frontShader, lensShader};
        body.setShader(bodyShader);
        front.setShader(frontShader);
    }

    /** A drop of the gift's colour (its backdrop's centre), or null when the shader fails to compile. */
    @Nullable
    public static GiftDropShader create(int color) {
        try {
            if (code == null) {
                code = AndroidUtilities.readRes(R.raw.gift_drop);
                empty = new BitmapShader(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            final RuntimeShader bodyShader = new RuntimeShader(code);
            final RuntimeShader frontShader = new RuntimeShader(code);
            final RuntimeShader lensShader = new RuntimeShader(code);
            bodyShader.setFloatUniform("front", 0f);
            frontShader.setFloatUniform("front", 1f);
            lensShader.setFloatUniform("front", 2f);
            lensShader.setFloatUniform("lensDim", 0f);
            for (RuntimeShader shader : new RuntimeShader[]{bodyShader, frontShader, lensShader}) {
                shader.setColorUniform("tint", color);
                shader.setFloatUniform("pullSquash", 0f, 0f, 0f, 0f);
                shader.setFloatUniform("starCount", 0f);
                shader.setFloatUniform("hasIcon", 0f);
                shader.setInputShader("icon", empty);
                shader.setInputShader("content", empty);
            }
            return new GiftDropShader(bodyShader, frontShader, lensShader);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    /** The symbol's atlas, see {@link ProfileGiftSymbol}. */
    public void setIcon(Bitmap atlas) {
        final BitmapShader shader = new BitmapShader(atlas, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        for (RuntimeShader s : new RuntimeShader[]{bodyShader, frontShader}) {
            s.setInputShader("icon", shader);
            s.setFloatUniform("hasIcon", 1f);
        }
    }

    /** The stars this frame, {@link ProfileGiftSparkles#pack}. */
    public void setStars(float[] packed, int count) {
        count = Math.min(count, STARS_UNIFORM / ProfileGiftSparkles.STRIDE);
        System.arraycopy(packed, 0, stars, 0, count * ProfileGiftSparkles.STRIDE);
        for (RuntimeShader s : new RuntimeShader[]{bodyShader, frontShader}) {
            s.setFloatUniform("stars", stars);
            s.setFloatUniform("starCount", count);
        }
    }

    /**
     * The drop this frame: its radius (dp), the size of a pixel in dp as it is drawn, the time (s), the liquid's flow
     * phase, the edge's wobble, the shade behind the avatar, the glow, the fill (1, more when held), the liquid's pull and
     * a knock's dent (dp), and its opacity.
     */
    public void set(float radius, float pixel, float time, float flow, float wobble, float dim, float glow, float fill, float pullX, float pullY, float squashX, float squashY, float alpha) {
        final int a = (int) (0xFF * alpha);
        final float pull = (float) Math.hypot(pullX, pullY);
        shapeReach = radius * (1.25f + 0.9f * Math.min(pull / radius, 0.8f)) + 0.45f * pull + 2f;
        haloReach = 5f * Utilities.clamp(radius * 0.12f, 4.5f, 2f);
        for (RuntimeShader shader : shaders) {
            shader.setFloatUniform("radius", radius);
            shader.setFloatUniform("pixel", pixel);
            shader.setFloatUniform("motion", time, flow, wobble, dim);
            shader.setFloatUniform("extra", glow, fill);
            shader.setFloatUniform("pullSquash", pullX, pullY, squashX, squashY);
        }
        body.setAlpha(a);
        front.setAlpha(a);
        lensNode.setAlpha(alpha);
    }

    /**
     * The lens: what is behind the drop ({@code source}, in the canvas's coordinates) refracted by it, the drop at (cx, cy)
     * of {@code radius} dp, {@code dpScale} pixels a dp, darkened by {@code dim}. After {@link #set}.
     */
    public void drawLens(Canvas canvas, RenderNode source, float cx, float cy, float radius, float dpScale, float dim) {
        final int half = (int) Math.ceil(radius * (1.1f + LENS_REACH) * dpScale) + 2;
        final int left = (int) Math.floor(cx) - half, top = (int) Math.floor(cy) - half;
        lensNode.setPosition(0, 0, half * 2, half * 2);
        final RecordingCanvas c = lensNode.beginRecording(half * 2, half * 2);
        c.translate(-left, -top);
        c.drawRenderNode(source);
        lensNode.endRecording();
        lensShader.setFloatUniform("pixel", 1f / dpScale);
        lensShader.setFloatUniform("lensCenter", cx - left, cy - top);
        lensShader.setFloatUniform("lensScale", dpScale);
        lensShader.setFloatUniform("lensDim", dim);
        // the effect keeps the uniforms it was made with
        lensNode.setRenderEffect(RenderEffect.createRuntimeShaderEffect(lensShader, "content"));
        canvas.save();
        // the capture is wide for the rim's pull, the lens is drawn only where the drop can be
        final float shown = shapeReach * dpScale + 1;
        canvas.clipRect(cx - shown, cy - shown, cx + shown, cy + shown);
        canvas.translate(left, top);
        canvas.drawRenderNode(lensNode);
        canvas.restore();
    }

    /** What the lenses refract: recorded each frame by the view that draws the drops, in its coordinates. */
    public static final class Backdrop {
        public final RenderNode node = new RenderNode("giftLensBackdrop");

        public Canvas begin(int width, int height) {
            node.setPosition(0, 0, width, height);
            return node.beginRecording(width, height);
        }

        public void end() {
            node.endRecording();
        }
    }
}
