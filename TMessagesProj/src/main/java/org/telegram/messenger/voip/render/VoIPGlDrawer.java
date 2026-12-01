package org.telegram.messenger.voip.render;

/**
 * WebRTC's {@code RendererCommon.GlDrawer} with what the call renderers add: the frame's original and rotated sizes
 * and a blurred variant (the background behind the video). The rendering surface target is the current EGL context
 * of the calling thread; the coordinates specify the viewport on it. {@link #release()} frees the GL resources.
 */
public interface VoIPGlDrawer {
    void drawOes(int oesTextureId, int originalWidth, int originalHeight, int rotatedWidth, int rotatedHeight, float[] texMatrix, int frameWidth, int frameHeight,
                 int viewportX, int viewportY, int viewportWidth, int viewportHeight, boolean blur);

    void drawRgb(int textureId, int originalWidth, int originalHeight, int rotatedWidth, int rotatedHeight, float[] texMatrix, int frameWidth, int frameHeight,
                 int viewportX, int viewportY, int viewportWidth, int viewportHeight, boolean blur);

    void drawYuv(int[] yuvTextures, int originalWidth, int originalHeight, int rotatedWidth, int rotatedHeight, float[] texMatrix, int frameWidth, int frameHeight,
                 int viewportX, int viewportY, int viewportWidth, int viewportHeight, boolean blur);

    void release();
}
