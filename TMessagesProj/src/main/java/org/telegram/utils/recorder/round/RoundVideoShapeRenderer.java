package org.telegram.utils.recorder.round;

import android.opengl.GLES20;

import androidx.annotation.NonNull;

import org.telegram.utils.roundvideo.RoundVideoShapes;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Cuts the on-screen preview to the shape (RoundVideoShapes): outside the outline the picture becomes transparent,
 * with a soft anti-aliased edge. The radii are a SAMPLES × 1 texture, 16 bits each, uploaded when the morph moves.
 */
final class RoundVideoShapeRenderer {

    private static final String VERTEX =
            "attribute vec4 aPosition;\n" +
            "varying vec2 vLocal;\n" +
            "void main() {\n" +
            "    gl_Position = aPosition;\n" +
            "    vLocal = vec2(aPosition.x, -aPosition.y);\n" + // y down, as the radii are
            "}\n";

    /** The shape's radius towards {@code p} (y down): Catmull-Rom through the 16-bit samples, so the outline is smooth
     *  at any size (linear interpolation leaves facets on the long curves). Needs highp. */
    static final String SHAPE_RADIUS =
            "float shapeSample(sampler2D t, float k) {\n" +
            "    vec2 rg = texture2D(t, vec2((k + 0.5) / " + RoundVideoShapes.SAMPLES + ".0, 0.5)).rg;\n" +
            "    return (rg.r * 65280.0 + rg.g * 255.0) / 65535.0;\n" +
            "}\n" +
            "float shapeRadius(sampler2D t, vec2 p) {\n" +
            "    float u = fract(atan(p.y, p.x) / 6.28318531 + 1.0);\n" +
            "    float x = u * " + RoundVideoShapes.SAMPLES + ".0 - 0.5;\n" +
            "    float i = floor(x);\n" +
            "    float f = x - i;\n" +
            "    float r0 = shapeSample(t, i - 1.0), r1 = shapeSample(t, i), r2 = shapeSample(t, i + 1.0), r3 = shapeSample(t, i + 2.0);\n" +
            "    return 0.5 * (2.0 * r1 + (r2 - r0) * f + (2.0 * r0 - 5.0 * r1 + 4.0 * r2 - r3) * f * f + (3.0 * r1 - r0 - 3.0 * r2 + r3) * f * f * f);\n" +
            "}\n";

    private static final String FRAGMENT =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vLocal;\n" +
            "uniform sampler2D uRadii;\n" +
            "uniform float uEdge;\n" +
            SHAPE_RADIUS +
            "void main() {\n" +
            "    float r = shapeRadius(uRadii, vLocal);\n" +
            "    float outside = smoothstep(r - uEdge, r + uEdge, length(vLocal));\n" +
            "    if (outside <= 0.0) discard;\n" +
            "    gl_FragColor = vec4(0.0, 0.0, 0.0, outside);\n" +
            "}\n";

    private final int program, radiiHandle, edgeHandle;
    private final int[] radiiTexture = new int[1];
    private final ByteBuffer radiiBytes = ByteBuffer.allocateDirect(RoundVideoShapes.SAMPLES * 4).order(ByteOrder.nativeOrder());
    private final FloatBuffer positions;

    RoundVideoShapeRenderer() {
        int v = RoundVideoOverlayRenderer.createShader(GLES20.GL_VERTEX_SHADER, VERTEX);
        int f = RoundVideoOverlayRenderer.createShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
        program = RoundVideoOverlayRenderer.createProgram(v, f);
        radiiHandle = GLES20.glGetUniformLocation(program, "uRadii");
        edgeHandle = GLES20.glGetUniformLocation(program, "uEdge");
        positions = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        positions.put(new float[]{-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f}).position(0);
        GLES20.glGenTextures(1, radiiTexture, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, radiiTexture[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    int radiiTextureId() {
        return radiiTexture[0];
    }

    void uploadRadii(@NonNull float[] radii) {
        radiiBytes.position(0);
        for (int i = 0; i < RoundVideoShapes.SAMPLES; i++) {
            // 16 bits (high byte in R, low in G): 8 bits stepped the edge by R/255, ~2 px on screen
            final int v = Math.max(0, Math.min(65535, Math.round(radii[i] * 65535f)));
            radiiBytes.put((byte) (v >> 8)).put((byte) (v & 0xFF)).put((byte) 0).put((byte) 255);
        }
        radiiBytes.position(0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, radiiTexture[0]);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, RoundVideoShapes.SAMPLES, 1, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, radiiBytes);
    }

    /** Clears what lies outside the shape in the current target (width × height). */
    void cut(int width, int height) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ZERO, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(program);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, positions);
        GLES20.glUniform1f(edgeHandle, 1.5f / Math.max(1f, width * 0.5f));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, radiiTexture[0]);
        GLES20.glUniform1i(radiiHandle, 1);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    void release() {
        GLES20.glDeleteProgram(program);
        GLES20.glDeleteTextures(1, radiiTexture, 0);
    }
}
