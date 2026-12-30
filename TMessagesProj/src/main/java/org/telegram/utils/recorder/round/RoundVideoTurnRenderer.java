package org.telegram.utils.recorder.round;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * The single-camera switch: the shaped picture turns over as one rigid object around its vertical axis,
 * in perspective, the old picture on its front and the new one on its back; the outline (the shape, sampled in the
 * object's own plane) turns with it and stays crisp. The object is scaled so its near edge never leaves the circle.
 * GL thread only.
 */
final class RoundVideoTurnRenderer {

    static final float DURATION_MS = 460f;
    private static final float DISTANCE = 3.4f;

    private static final String VERTEX =
            "attribute vec2 aSheet;\n" +
            "uniform float uCos;\n" +
            "uniform float uSin;\n" +
            "uniform vec2 uScale;\n" +
            "varying vec2 vSheet;\n" +
            "void main() {\n" +
            "    float z = aSheet.x * uSin;\n" +
            "    float w = (" + DISTANCE + " - z) / " + DISTANCE + ";\n" +
            "    gl_Position = vec4(aSheet.x * uCos * uScale.x, aSheet.y * uScale.y, 0.0, w);\n" +
            "    vSheet = aSheet;\n" +
            "}\n";

    private static final String FRAGMENT =
            "#extension GL_OES_standard_derivatives : enable\n" +
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vSheet;\n" +
            "uniform sampler2D uFace;\n" +
            "uniform sampler2D uFaceOver;\n" +
            "uniform float uOver;\n" +
            "uniform float uMirror;\n" +
            "uniform float uShade;\n" +
            "uniform float uShaped;\n" +
            "uniform sampler2D uRadii;\n" +
            RoundVideoShapeRenderer.SHAPE_RADIUS +
            "void main() {\n" +
            "    vec2 p = vec2(vSheet.x, -vSheet.y);\n" + // y down, as the radii are
            "    float r = uShaped > 0.5 ? shapeRadius(uRadii, p) : 1.0;\n" +
            "    float m = length(p) - r;\n" +
            "    float aa = max(fwidth(m), 1e-4);\n" +
            "    float a = 1.0 - smoothstep(-aa, aa, m);\n" +
            "    if (a <= 0.0) discard;\n" +
            "    vec2 uv = vec2(0.5 + 0.5 * vSheet.x * uMirror, 0.5 + 0.5 * vSheet.y);\n" +
            "    vec3 c = texture2D(uFace, uv).rgb;\n" +
            "    if (uOver > 0.0) c = mix(c, texture2D(uFaceOver, uv).rgb, uOver);\n" +
            "    c *= uShade;\n" +
            "    gl_FragColor = vec4(c * a, a);\n" +
            "}\n";

    private final int program, cosHandle, sinHandle, scaleHandle, faceHandle, overHandle, overMixHandle, mirrorHandle, shadeHandle,
            shapedHandle, radiiHandle;
    private final FloatBuffer quad;

    RoundVideoTurnRenderer() {
        final int v = RoundVideoOverlayRenderer.createShader(GLES20.GL_VERTEX_SHADER, VERTEX);
        final int f = RoundVideoOverlayRenderer.createShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, v);
        GLES20.glAttachShader(program, f);
        GLES20.glBindAttribLocation(program, 0, "aSheet");
        GLES20.glLinkProgram(program);
        final int[] status = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            final String log = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new IllegalStateException("Unable to link turn program: " + log);
        }
        cosHandle = GLES20.glGetUniformLocation(program, "uCos");
        sinHandle = GLES20.glGetUniformLocation(program, "uSin");
        scaleHandle = GLES20.glGetUniformLocation(program, "uScale");
        faceHandle = GLES20.glGetUniformLocation(program, "uFace");
        overHandle = GLES20.glGetUniformLocation(program, "uFaceOver");
        overMixHandle = GLES20.glGetUniformLocation(program, "uOver");
        mirrorHandle = GLES20.glGetUniformLocation(program, "uMirror");
        shadeHandle = GLES20.glGetUniformLocation(program, "uShade");
        shapedHandle = GLES20.glGetUniformLocation(program, "uShaped");
        radiiHandle = GLES20.glGetUniformLocation(program, "uRadii");
        quad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(new float[]{-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f}).position(0);
    }

    static float ease(float g) {
        g = Math.min(Math.max(g, 0f), 1f);
        return g < 0.5f ? 4f * g * g * g : 1f - (float) Math.pow(-2f * g + 2f, 3) / 2f;
    }

    /** The object's largest projected radius at angle {@code theta} (unit circle at rest), for the fit. */
    private static float reach(float theta) {
        final float c = (float) Math.cos(theta), s = (float) Math.sin(theta);
        float reach = 1f;
        for (int i = 0; i <= 64; i++) {
            final float x = -1f + i / 32f, y = (float) Math.sqrt(Math.max(0f, 1f - x * x));
            final float k = DISTANCE / (DISTANCE - x * s);
            reach = Math.max(reach, k * (float) Math.hypot(x * c, y));
        }
        return reach;
    }

    /**
     * Draws the object at turn {@code g} (0 front up … 1 turned over) over the current target ({@code width × height}).
     * Each side is a 2D texture with another one laid over it at {@code over} (0 none … 1 only the other);
     * {@code radiiTexture} is the shape's (0: the circle).
     */
    void draw(float g, int frontTexture, int frontOverTexture, float frontOver,
              int backTexture, int backOverTexture, float backOver, int radiiTexture, int width, int height) {
        final float theta = (float) Math.PI * ease(g);
        final float c = (float) Math.cos(theta), s = (float) Math.sin(theta);
        final boolean front = c >= 0f;
        final float side = Math.min(width, height);
        final float fit = 1f / reach(theta);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(program);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, quad);
        GLES20.glUniform1f(cosHandle, c);
        GLES20.glUniform1f(sinHandle, s);
        GLES20.glUniform2f(scaleHandle, fit * side / width, fit * side / height);
        GLES20.glUniform1f(mirrorHandle, front ? 1f : -1f);
        GLES20.glUniform1f(shadeHandle, 0.78f + 0.22f * Math.abs(c));
        GLES20.glUniform1f(overMixHandle, front ? frontOver : backOver);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, front ? frontTexture : backTexture);
        GLES20.glUniform1i(faceHandle, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, front ? frontOverTexture : backOverTexture);
        GLES20.glUniform1i(overHandle, 2);
        GLES20.glUniform1f(shapedHandle, radiiTexture != 0 ? 1f : 0f);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, radiiTexture);
        GLES20.glUniform1i(radiiHandle, 1);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    void release() {
        GLES20.glDeleteProgram(program);
    }
}
