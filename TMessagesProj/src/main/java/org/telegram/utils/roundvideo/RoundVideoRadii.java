package org.telegram.utils.roundvideo;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The outline of a shape mix as a {@link RoundVideoShapes#SAMPLES} x 1 texture for shaders: each radius in units of
 * the circle's, 16 bits, high byte in red and low in green. Uploaded only when the mix changes. GL thread only.
 */
public final class RoundVideoRadii {

    private final ByteBuffer bytes = ByteBuffer.allocateDirect(RoundVideoShapes.SAMPLES * 4).order(ByteOrder.nativeOrder());
    private final float[] weights = new float[RoundVideoShapes.COUNT];
    private int texture;
    private boolean uploaded;

    /** The texture of the mix of {@link RoundVideoShapes} by {@code shape} weights. */
    public int texture(float[] shape) {
        if (texture == 0) {
            final int[] id = new int[1];
            GLES20.glGenTextures(1, id, 0);
            texture = id[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        }
        boolean same = uploaded;
        for (int i = 0; same && i < RoundVideoShapes.COUNT; i++) {
            same = weights[i] == shape[i];
        }
        if (!same) {
            System.arraycopy(shape, 0, weights, 0, RoundVideoShapes.COUNT);
            bytes.position(0);
            for (int i = 0; i < RoundVideoShapes.SAMPLES; i++) {
                final int v = Math.max(0, Math.min(65535, Math.round(RoundVideoShapes.mixedRadius(shape, i) * 2 * 65535f)));
                bytes.put((byte) (v >> 8)).put((byte) (v & 0xFF)).put((byte) 0).put((byte) 255);
            }
            bytes.position(0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, RoundVideoShapes.SAMPLES, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes);
            uploaded = true;
        }
        return texture;
    }

    public void release() {
        if (texture != 0) {
            GLES20.glDeleteTextures(1, new int[]{texture}, 0);
            texture = 0;
        }
        uploaded = false;
    }
}
