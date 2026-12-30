package org.telegram.utils.recorder.round;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.util.Size;

import androidx.annotation.NonNull;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Dual camera on the preview: the other camera as a circle over the main picture. The file keeps both cameras apart,
 * packed into their slots, and the PiP, its moves and the swap travel as display metadata.
 *
 * <p>A camera texture (external OES) drawn into a square (its centred crop, the same as the main picture's), masked
 * to a circle with an anti-aliased edge and a hairline rim, over a soft shadow; or drawn full-frame with an opacity
 * (the swap's cross-fade). GL thread only.
 */
final class RoundVideoPipRenderer {

    private static final String VERTEX =
            "uniform mat4 uTextureMatrix;\n" +
            "attribute vec4 aPosition;\n" +
            "attribute vec4 aTextureCoord;\n" +
            "attribute vec2 aLocal;\n" +
            "varying vec2 vTextureCoord;\n" +
            "varying vec2 vLocal;\n" +
            "void main() {\n" +
            "    gl_Position = aPosition;\n" +
            "    vTextureCoord = (uTextureMatrix * vec4(aTextureCoord.xy, 0.0, 1.0)).xy;\n" +
            "    vLocal = aLocal;\n" +
            "}\n";

    private static final String FRAGMENT =
            "#extension GL_OES_EGL_image_external : require\n" +
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vTextureCoord;\n" +
            "varying vec2 vLocal;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "uniform float uEdge;\n" +     // the anti-aliased edge's width, in local units (0: no mask)
            "uniform float uAlpha;\n" +
            "uniform float uMorph;\n" +    // 0: the circle … 1: the main shape (uRadii)
            "uniform float uRim;\n" +
            "uniform sampler2D uRadii;\n" +
            RoundVideoShapeRenderer.SHAPE_RADIUS +
            "void main() {\n" +
            "    vec3 c = texture2D(sTexture, vTextureCoord).rgb;\n" +
            "    float a = 1.0;\n" +
            "    if (uEdge > 0.0) {\n" +
            "        float r = uMorph > 0.0 ? mix(1.0, shapeRadius(uRadii, vec2(vLocal.x, -vLocal.y)), uMorph) : 1.0;\n" +
            "        float d = length(vLocal) / r;\n" +
            "        a = 1.0 - smoothstep(1.0 - uEdge, 1.0, d);\n" +
            // a hairline of light just inside the edge (iOS: the glass disc's rim)
            "        float rim = smoothstep(1.0 - uEdge * 3.5, 1.0 - uEdge, d) * (1.0 - smoothstep(1.0 - uEdge, 1.0, d));\n" +
            "        c = mix(c, vec3(1.0), rim * 0.17 * uRim);\n" +
            "    }\n" +
            "    a *= uAlpha;\n" +
            "    gl_FragColor = vec4(c * a, a);\n" +
            "}\n";

    private static final String SHADOW_FRAGMENT =
            "precision mediump float;\n" +
            "varying vec2 vTextureCoord;\n" +
            "varying vec2 vLocal;\n" +
            "uniform float uAlpha;\n" +
            "void main() {\n" +
            "    float d = length(vLocal);\n" +
            "    float f = 1.0 - smoothstep(0.55, 1.0, d);\n" +
            "    float a = f * f * uAlpha;\n" +
            "    gl_FragColor = vec4(0.0, 0.0, 0.0, a);\n" +
            "}\n";

    private final int program, shadowProgram;
    private final int textureMatrixHandle, edgeHandle, alphaHandle, samplerHandle, morphHandle, radiiHandle, rimHandle;
    private final int shadowAlphaHandle, shadowMatrixHandle;
    private static final float[] LOCALS = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
    private final FloatBuffer positions = buffer(8), locals = buffer(8);
    private final float[] identity = new float[16];
    private final float[] tmp = new float[8];
    // the cameras' texture coordinates, by input size, crop, axes and rotation: at most both cameras, each both ways
    private final FloatBuffer[] coordinates = new FloatBuffer[4];
    private final int[] coordinatesKey = new int[4];
    private int coordinatesNext;

    RoundVideoPipRenderer() {
        program = link(VERTEX, FRAGMENT);
        textureMatrixHandle = GLES20.glGetUniformLocation(program, "uTextureMatrix");
        edgeHandle = GLES20.glGetUniformLocation(program, "uEdge");
        alphaHandle = GLES20.glGetUniformLocation(program, "uAlpha");
        samplerHandle = GLES20.glGetUniformLocation(program, "sTexture");
        morphHandle = GLES20.glGetUniformLocation(program, "uMorph");
        rimHandle = GLES20.glGetUniformLocation(program, "uRim");
        radiiHandle = GLES20.glGetUniformLocation(program, "uRadii");
        shadowProgram = link(VERTEX, SHADOW_FRAGMENT);
        shadowAlphaHandle = GLES20.glGetUniformLocation(shadowProgram, "uAlpha");
        shadowMatrixHandle = GLES20.glGetUniformLocation(shadowProgram, "uTextureMatrix");
        Matrix.setIdentityM(identity, 0);
        locals.put(LOCALS).position(0);
    }

    private FloatBuffer coordinates(@NonNull Size inputSize, int cropSize, boolean swapAxes, int displayRotation) {
        final int key = ((inputSize.getWidth() * 31 + inputSize.getHeight()) * 31 + cropSize) * 31 + displayRotation * 2 + (swapAxes ? 1 : 0);
        for (int i = 0; i < coordinates.length; i++) {
            if (coordinates[i] != null && coordinatesKey[i] == key) return coordinates[i];
        }
        final int slot = coordinatesNext;
        coordinatesNext = (coordinatesNext + 1) % coordinates.length;
        coordinates[slot] = RoundVideoOverlayRenderer.createCameraTextureBuffer(inputSize, cropSize, swapAxes, displayRotation);
        coordinatesKey[slot] = key;
        return coordinates[slot];
    }

    private static int link(String vs, String fs) {
        int v = RoundVideoOverlayRenderer.createShader(GLES20.GL_VERTEX_SHADER, vs);
        int f = RoundVideoOverlayRenderer.createShader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glBindAttribLocation(p, 0, "aPosition");
        GLES20.glBindAttribLocation(p, 1, "aTextureCoord");
        GLES20.glBindAttribLocation(p, 2, "aLocal");
        GLES20.glLinkProgram(p);
        int[] status = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new IllegalStateException("Unable to link PiP program: " + log);
        }
        return p;
    }

    private static FloatBuffer buffer(int n) {
        return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    /** Quad corners in strip order (bottom-left, bottom-right, top-left, top-right) for a square at (cx, cy) ± h. */
    private void square(float cx, float cy, float h) {
        tmp[0] = cx - h; tmp[1] = cy - h;
        tmp[2] = cx + h; tmp[3] = cy - h;
        tmp[4] = cx - h; tmp[5] = cy + h;
        tmp[6] = cx + h; tmp[7] = cy + h;
        positions.position(0);
        positions.put(tmp).position(0);
    }

    /**
     * A camera into a circle (or the whole frame when {@code radius} ≥ 1): {@code cx, cy, radius} in the frame's
     * units (0…1, y down); {@code edgePx} its edge's softness; the frame is {@code width} × {@code height} px.
     */
    void draw(int cameraTexture, @NonNull float[] matrix, @NonNull Size inputSize, int cropSize, int displayRotation,
              float cx, float cy, float radius, float alpha, boolean shadow, int width, int height) {
        draw(cameraTexture, matrix, inputSize, cropSize, displayRotation, cx, cy, radius, alpha, shadow, width, height, 0, 0f);
    }

    /** As above, its outline {@code morph} of the way from the circle to the shape of {@code radiiTexture}. */
    void draw(int cameraTexture, @NonNull float[] matrix, @NonNull Size inputSize, int cropSize, int displayRotation,
              float cx, float cy, float radius, float alpha, boolean shadow, int width, int height, int radiiTexture, float morph) {
        if (alpha <= 0.001f || radius <= 0.001f) return;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        final boolean full = radius >= 1f;
        // clip space: x right, y up
        final float clipX = cx * 2f - 1f, clipY = 1f - cy * 2f, clipR = radius * 2f;
        if (shadow && !full) {
            GLES20.glUseProgram(shadowProgram);
            // a soft shadow, a little larger and lower than the circle
            square(clipX, clipY - clipR * 0.06f, clipR * 1.10f); // (at rest it fades out before the frame's edge)
            bindAttributes(coordinates(inputSize, cropSize, false, displayRotation));
            GLES20.glUniformMatrix4fv(shadowMatrixHandle, 1, false, identity, 0);
            GLES20.glUniform1f(shadowAlphaHandle, 0.24f * alpha * (1f - Math.max(0f, Math.min(1f, morph)))); // (the main shape casts none)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }
        GLES20.glUseProgram(program);
        if (full) {
            square(0f, 0f, 1f);
        } else {
            square(clipX, clipY, clipR);
        }
        bindAttributes(coordinates(inputSize, cropSize, RoundVideoOverlayRenderer.swapsTextureAxes(matrix), displayRotation));
        GLES20.glUniformMatrix4fv(textureMatrixHandle, 1, false, matrix, 0);
        GLES20.glUniform1f(edgeHandle, full ? 0f : Math.max(0.004f, 1.5f / Math.max(1f, radius * width)));
        GLES20.glUniform1f(alphaHandle, alpha);
        GLES20.glUniform1f(morphHandle, radiiTexture != 0 ? Math.max(0f, Math.min(1f, morph)) : 0f);
        GLES20.glUniform1f(rimHandle, 1f - Math.max(0f, Math.min(1f, morph)));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, radiiTexture);
        GLES20.glUniform1i(radiiHandle, 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexture);
        GLES20.glUniform1i(samplerHandle, 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDisableVertexAttribArray(2);
    }

    private void bindAttributes(FloatBuffer coords) {
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, positions);
        coords.position(0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 8, coords);
        GLES20.glEnableVertexAttribArray(2);
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, 8, locals);
    }

    void release() {
        GLES20.glDeleteProgram(program);
        GLES20.glDeleteProgram(shadowProgram);
    }
}
