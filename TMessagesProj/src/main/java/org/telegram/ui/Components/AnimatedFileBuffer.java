package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Shader;

public class AnimatedFileBuffer {
    private BitmapShader shader;
    public final Bitmap bitmap;
    public final int width;
    public final int height;
    public int time;
    public boolean opaque;

    private AnimatedFileBuffer(Bitmap bitmap) {
        this.bitmap = bitmap;
        this.width = bitmap.getWidth();
        this.height = bitmap.getHeight();
    }

    public BitmapShader getShader() {
        if (shader == null) {
            shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        return shader;
    }

    public static AnimatedFileBuffer of(int width, int height) {
        return new AnimatedFileBuffer(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888));
    }

    public static AnimatedFileBuffer of(Bitmap bitmap) {
        return new AnimatedFileBuffer(bitmap);
    }

    public void recycle() {
        bitmap.recycle();
        shader = null;
    }
}
