package org.telegram.ui.Components;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.Utilities;
import org.telegram.utils.glass.source.GlassSource;
import org.telegram.utils.glass.source.GlassSourceBitmap;

/**
 * The background of a profile with colours, on the whole screen: a radial gradient of its colours as a low-res bitmap
 * (generated natively, as the QR screen's backdrop, and upscaled bilinearly by the GPU: no gradient shader for every
 * pixel), its centre at about the avatar's height. The cards of the list are the same picture through a colour matrix,
 * a {@link GlassSourceBitmap}.
 */
public class ProfileBackdrop {

    /** Texels along the long side. */
    private static final float TEXELS = 160f;
    /** The gradient's centre, of the height: about the avatar, no fitting to it. */
    private static final float CENTER_Y = 0.2f;
    private static final float MIDDLE_STOP = 0.5f;

    private Bitmap bitmap, sectionsBitmap;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint sectionsPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF dst = new RectF();
    private final Matrix texelsMatrix = new Matrix();
    private final Matrix sectionsMatrix = new Matrix();
    private final GlassSourceBitmap sectionsSource = new GlassSourceBitmap();
    private final float[] geom = new float[7];
    private final int[] colors = new int[3];

    private int width, height, centerColor, edgeColor;
    private boolean dark;
    private float cell;

    public boolean isReady() {
        return bitmap != null;
    }

    private final RectF sourceRect = new RectF();
    private long generation;

    /**
     * The picture of the cards as a glass source, in the coordinates of the background: whatever is to be of the cards'
     * colour (the header's buttons) draws the same bitmap.
     */
    private final GlassSource sectionsGlassSource = new GlassSource() {
        @Override
        public void draw(@NonNull Canvas canvas, float left, float top, float right, float bottom) {
            if (sectionsBitmap == null) {
                return;
            }
            sectionsSource.setMatrix(texelsMatrix);
            sourceRect.set(left, top, right, bottom);
            sectionsSource.drawRoundRect(canvas, sourceRect, 0f, 0f, 1f);
        }

        @Override
        public long getGenerationId() {
            return generation;
        }
    };

    public GlassSource getSectionsSource() {
        return sectionsGlassSource;
    }

    /** The colour at the top of the screen, in its middle: what the header's blur fades into. */
    public int getTopColor() {
        return bitmap == null ? 0 : bitmap.getPixel(bitmap.getWidth() / 2, 0);
    }

    /**
     * Regenerates the bitmaps when anything changed; cheap otherwise.
     *
     * @return whether they changed: whatever draws them (the screen, the cards of the lists) is to be redrawn
     */
    public boolean update(int width, int height, int centerColor, int edgeColor, boolean dark) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        if (bitmap != null && this.width == width && this.height == height && this.centerColor == centerColor && this.edgeColor == edgeColor && this.dark == dark) {
            return false;
        }
        this.width = width;
        this.height = height;
        this.centerColor = centerColor;
        this.edgeColor = edgeColor;
        if (this.dark != dark || sectionsPaint.getColorFilter() == null) {
            this.dark = dark;
            sectionsPaint.setColorFilter(new ColorMatrixColorFilter(createSectionsMatrix(dark)));
        }

        cell = Math.max(width, height) / TEXELS;
        final int nx = (int) Math.ceil(width / cell) + 1, ny = (int) Math.ceil(height / cell) + 1;
        if (bitmap == null || bitmap.getWidth() != nx || bitmap.getHeight() != ny) {
            bitmap = Bitmap.createBitmap(nx, ny, Bitmap.Config.ARGB_8888);
            sectionsBitmap = Bitmap.createBitmap(nx, ny, Bitmap.Config.ARGB_8888);
        }

        final float centerX = width / 2f, centerY = height * CENTER_Y;
        geom[0] = 1f; // radial
        geom[1] = centerX;
        geom[2] = centerY;
        geom[3] = 0f;
        geom[4] = 0f;
        geom[5] = 1f / (float) Math.hypot(centerX, height - centerY); // the edge colour at the far corners
        geom[6] = MIDDLE_STOP;
        colors[0] = centerColor;
        colors[1] = ColorUtils.blendARGB(centerColor, edgeColor, 0.5f);
        colors[2] = edgeColor;
        Utilities.generateQrBackdrop(bitmap, null, cell, 1, geom, colors, null);

        sectionsBitmap.eraseColor(0);
        new Canvas(sectionsBitmap).drawBitmap(bitmap, 0, 0, sectionsPaint);
        sectionsSource.setBitmap(sectionsBitmap);
        generation++;

        // texel (i, j) lands on the point (i·cell, j·cell)
        texelsMatrix.setScale(cell, cell);
        texelsMatrix.postTranslate(-cell / 2f, -cell / 2f);
        return true;
    }

    /**
     * The cards: darker and more saturated than the background, standing out from it (about 0.75 of its brightness);
     * a bit less in the dark theme, where the background is dark already.
     */
    private static ColorMatrix createSectionsMatrix(boolean dark) {
        final ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(dark ? 1.25f : 1.4f);
        final ColorMatrix darker = new ColorMatrix();
        final float scale = dark ? 0.79f : 0.75f;
        darker.setScale(scale, scale, scale, 1f);
        matrix.postConcat(darker);
        return matrix;
    }

    /** The background in the coordinates it was generated for. */
    public void draw(@NonNull Canvas canvas, float alpha) {
        if (bitmap == null || alpha <= 0f) {
            return;
        }
        dst.set(-cell / 2f, -cell / 2f, (bitmap.getWidth() - 0.5f) * cell, (bitmap.getHeight() - 0.5f) * cell);
        paint.setAlpha(Math.round(0xFF * Math.min(1f, alpha)));
        canvas.drawBitmap(bitmap, null, dst, paint);
    }

    /**
     * A card in a canvas at (offsetX, offsetY) of the background (a list over it): the picture stays where the background
     * is.
     */
    public void drawSection(@NonNull Canvas canvas, @NonNull RectF rect, float topRadius, float bottomRadius, float alpha, float offsetX, float offsetY) {
        if (sectionsBitmap == null) {
            return;
        }
        sectionsMatrix.set(texelsMatrix);
        sectionsMatrix.postTranslate(-offsetX, -offsetY);
        sectionsSource.setMatrix(sectionsMatrix);
        sectionsSource.drawRoundRect(canvas, rect, topRadius, bottomRadius, alpha);
    }
}
