package org.telegram.utils.roundvideo;

import android.content.Context;
import android.opengl.GLES20;

import androidx.annotation.UiThread;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.GlShaderProgram;

import org.telegram.messenger.MessageObject;

import java.io.File;

/**
 * Composes a video message frame on the GPU by its display metadata: the output is a square
 * with each layer's source rect masked by its window shape, premultiplied, transparent outside
 * (or over black when {@code opaque}, for files saved to the gallery). Used by ExoPlayer through
 * setVideoEffects and by Transformer for export; masks come from the same contours as the
 * Canvas renderer, so the chat looks the same in both paths.
 */
public final class RoundVideoEffect implements GlEffect {

    private static final int MAX_OUTPUT_SIZE = 1280;

    /**
     * Side of the output square: the frame's shorter side, or for tracks packed into the frame the
     * largest track's, rounded up to a multiple of 16 as hardware encoders prefer.
     */
    static int outputSide(int inputWidth, int inputHeight, float trackScale) {
        final int frameSide = Math.min(inputWidth, inputHeight);
        int side = frameSide;
        if (trackScale < 1) {
            side = Math.min(frameSide, Math.max(16, (int) Math.ceil(frameSide * trackScale / 16) * 16));
        }
        return Math.min(MAX_OUTPUT_SIZE, side);
    }

    /** Replaced from the UI thread once the video's timebase is known; read on the GL thread. */
    private volatile RoundVideoTimeline timeline;
    private volatile long durationMs;
    private final boolean opaque;

    /**
     * @param durationMs duration of the video track, so that the times of looped playback, which keep
     *                   growing, map back into the video; 0 when there is no looping.
     */
    public RoundVideoEffect(RoundVideoTimeline timeline, long durationMs, boolean opaque) {
        this.timeline = timeline;
        this.durationMs = durationMs;
        this.opaque = opaque;
    }

    /**
     * The composition of a round with display metadata, or null for a plain round. Until the
     * video's timebase is read from {@code file} the default one is assumed, then swapped in.
     */
    @UiThread
    public static RoundVideoEffect forMessage(MessageObject messageObject, File file) {
        if (messageObject == null || !messageObject.isRoundVideo() || messageObject.getDocument() == null) {
            return null;
        }
        final long documentId = messageObject.getDocument().id;
        final RoundVideoTimeline timeline = messageObject.getRoundVideoTimeline(RoundVideoTimebase.get(documentId));
        if (timeline == null) {
            return null;
        }
        final long trackDurationMs = RoundVideoTimebase.getDurationMs(documentId);
        final RoundVideoEffect effect = new RoundVideoEffect(timeline, trackDurationMs > 0 ? trackDurationMs : (long) (messageObject.getDuration() * 1000), false);
        if (RoundVideoTimebase.get(documentId) <= 0) {
            RoundVideoTimebase.request(documentId, file, () -> effect.setTrack(messageObject.getRoundVideoTimeline(RoundVideoTimebase.get(documentId)), RoundVideoTimebase.getDurationMs(documentId)));
        }
        return effect;
    }

    /** The timeline compiled with the video's own timebase and, when known, the track's exact duration. */
    public void setTrack(RoundVideoTimeline timeline, long trackDurationMs) {
        if (timeline != null) {
            this.timeline = timeline;
        }
        if (trackDurationMs > 0 && durationMs > 0) {
            durationMs = trackDurationMs;
        }
    }

    @Override
    public GlShaderProgram toGlShaderProgram(Context context, boolean useHdr) throws VideoFrameProcessingException {
        return new Program(this);
    }

    private static final String VERTEX =
            "attribute vec4 aPosition;\n" +
            "uniform vec4 uWindow;\n" +
            "varying vec2 vLocal;\n" +
            "void main() {\n" +
            "  vLocal = aPosition.xy;\n" +
            "  vec2 p = uWindow.xy + aPosition.xy * uWindow.z;\n" +
            "  gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0);\n" +
            "}\n";

    /**
     * A layer's window: the frame's square in it, cut by the outline of its radii (16 bits in red and green, in units
     * of the window's half side), with a soft edge and the picture-in-picture rim; or the window's shadow.
     */
    private static final String FRAGMENT =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "uniform sampler2D uTexSampler;\n" +
            "uniform sampler2D uRadii;\n" +
            "uniform vec4 uSource;\n" +
            "uniform float uAlpha;\n" +
            "uniform float uEdge;\n" +
            "uniform float uRim;\n" +
            "uniform float uShadow;\n" +
            "varying vec2 vLocal;\n" +
            "float shapeSample(float k) {\n" +
            "  vec2 rg = texture2D(uRadii, vec2((k + 0.5) / " + RoundVideoShapes.SAMPLES + ".0, 0.5)).rg;\n" +
            "  return (rg.r * 65280.0 + rg.g * 255.0) / 65535.0;\n" +
            "}\n" +
            "float shapeRadius(vec2 p) {\n" +
            "  float u = fract(atan(p.y, p.x) / 6.28318531 + 1.0);\n" +
            "  float x = u * " + RoundVideoShapes.SAMPLES + ".0 - 0.5;\n" +
            "  float i = floor(x);\n" +
            "  float f = x - i;\n" +
            "  float r0 = shapeSample(i - 1.0), r1 = shapeSample(i), r2 = shapeSample(i + 1.0), r3 = shapeSample(i + 2.0);\n" +
            "  return 0.5 * (2.0 * r1 + (r2 - r0) * f + (2.0 * r0 - 5.0 * r1 + 4.0 * r2 - r3) * f * f + (3.0 * r1 - r0 - 3.0 * r2 + r3) * f * f * f);\n" +
            "}\n" +
            "void main() {\n" +
            "  vec2 p = vLocal * 2.0 - 1.0;\n" +
            "  float d = length(p);\n" +
            "  if (uShadow > 0.0) {\n" +
            "    float s = 1.0 - smoothstep(0.55, 1.0, d);\n" +
            "    gl_FragColor = vec4(0.0, 0.0, 0.0, s * s * uShadow);\n" +
            "    return;\n" +
            "  }\n" +
            "  float q = d / max(shapeRadius(p), 1e-3);\n" +
            "  float a = (1.0 - smoothstep(1.0 - uEdge, 1.0, q)) * uAlpha;\n" +
            "  if (a <= 0.0) discard;\n" +
            "  vec2 frame = uSource.xy + vLocal * uSource.zw;\n" +
            "  vec3 color = texture2D(uTexSampler, vec2(frame.x, 1.0 - frame.y)).rgb;\n" +
            "  float rim = smoothstep(1.0 - uEdge * 3.5, 1.0 - uEdge, q) * (1.0 - smoothstep(1.0 - uEdge, 1.0, q));\n" +
            "  color = mix(color, vec3(1.0), rim * uRim);\n" +
            "  gl_FragColor = vec4(color * a, a);\n" +
            "}\n";

    private static final class Program extends BaseGlShaderProgram {

        private final RoundVideoEffect effect;
        private final GlProgram glProgram;
        private final RoundVideoState state = new RoundVideoState();
        private final RoundVideoRadii[] radii = {new RoundVideoRadii(), new RoundVideoRadii()};
        private final float[] window = new float[4];
        private final float[] source = new float[4];
        private final float[] crop = new float[3];
        private int inputWidth, inputHeight, outputSide;

        Program(RoundVideoEffect effect) throws VideoFrameProcessingException {
            super(false, 1);
            this.effect = effect;
            try {
                glProgram = new GlProgram(VERTEX, FRAGMENT);
                glProgram.setBufferAttribute("aPosition", new float[]{
                        0, 0, 0, 1,
                        1, 0, 0, 1,
                        0, 1, 0, 1,
                        1, 1, 0, 1
                }, 4);
            } catch (GlUtil.GlException e) {
                throw new VideoFrameProcessingException(e);
            }
        }

        @Override
        public Size configure(int inputWidth, int inputHeight) {
            this.inputWidth = inputWidth;
            this.inputHeight = inputHeight;
            outputSide = outputSide(inputWidth, inputHeight, effect.timeline.getTrackScale());
            return new Size(outputSide, outputSide);
        }

        @Override
        public void drawFrame(int inputTexId, long presentationTimeUs) throws VideoFrameProcessingException {
            long timeMs = presentationTimeUs / 1000;
            final long durationMs = effect.durationMs;
            if (durationMs > 0) {
                timeMs %= durationMs;
            }
            effect.timeline.evaluate(Math.max(0, timeMs), state);
            try {
                if (effect.opaque) {
                    GLES20.glClearColor(0, 0, 0, 1);
                    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                }
                glProgram.use();
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0);
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
                boolean shadowed0 = false, shadowed1 = false;
                for (int k = 0; k < state.drawCount; k++) {
                    final int index = state.drawLayer[k];
                    final RoundVideoState.Layer layer = state.layers[index];
                    final float alpha = state.drawAlpha[k];
                    final boolean shadowed = index == 0 ? shadowed0 : shadowed1;
                    if (!shadowed && layer.window > 0) {
                        final float r = layer.size / 2;
                        final float half = r * RoundVideoDualLayout.SHADOW_SCALE;
                        window[0] = layer.cx - half;
                        window[1] = layer.cy + r * RoundVideoDualLayout.SHADOW_DROP - half;
                        window[2] = half * 2;
                        glProgram.setFloatsUniform("uWindow", window);
                        glProgram.setFloatUniform("uShadow", RoundVideoDualLayout.SHADOW_ALPHA * layer.window * alpha);
                        glProgram.bindAttributesAndUniforms();
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                    }
                    if (index == 0) {
                        shadowed0 = true;
                    } else {
                        shadowed1 = true;
                    }
                    glProgram.setFloatUniform("uShadow", 0);
                    glProgram.setSamplerTexIdUniform("uRadii", radii[index].texture(layer.shape), 1);
                    window[0] = layer.cx - layer.size / 2;
                    window[1] = layer.cy - layer.size / 2;
                    window[2] = layer.size;
                    glProgram.setFloatsUniform("uWindow", window);
                    cropSource(layer, source);
                    glProgram.setFloatsUniform("uSource", source);
                    glProgram.setFloatUniform("uAlpha", alpha);
                    glProgram.setFloatUniform("uEdge", Math.max(0.004f, 1.5f / Math.max(1f, layer.size * outputSide / 2)));
                    glProgram.setFloatUniform("uRim", RoundVideoDualLayout.RIM_ALPHA * layer.window);
                    glProgram.bindAttributesAndUniforms();
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                }
                GLES20.glDisable(GLES20.GL_BLEND);
                GlUtil.checkGlError();
            } catch (GlUtil.GlException e) {
                throw new VideoFrameProcessingException(e, presentationTimeUs);
            }
        }

        /** The window's square of the source, in 0..1 of the frame, as the Canvas renderer crops it. */
        private void cropSource(RoundVideoState.Layer layer, float[] out) {
            layer.cropSquare(inputWidth, inputHeight, RoundVideoRenderer.SEAM_INSET, crop);
            out[0] = crop[0] / inputWidth;
            out[1] = crop[1] / inputHeight;
            out[2] = crop[2] / inputWidth;
            out[3] = crop[2] / inputHeight;
        }

        @Override
        public void release() throws VideoFrameProcessingException {
            super.release();
            try {
                glProgram.delete();
                for (RoundVideoRadii r : radii) {
                    r.release();
                }
            } catch (GlUtil.GlException e) {
                throw new VideoFrameProcessingException(e);
            }
        }
    }
}
