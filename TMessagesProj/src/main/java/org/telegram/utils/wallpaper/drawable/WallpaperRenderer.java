package org.telegram.utils.wallpaper.drawable;

import android.graphics.Canvas;

/** Draws a prepared {@link WallpaperFrame}. Renderers own no bitmaps, only shader objects built over them. */
interface WallpaperRenderer {
    void draw(Canvas canvas, WallpaperFrame frame);
}
