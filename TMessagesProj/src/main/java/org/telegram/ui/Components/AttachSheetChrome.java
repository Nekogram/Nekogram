package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * What the attach sheet draws itself, under and over its layouts, from {@link AttachSheetMetrics} alone: its one
 * background (never with a layout's alpha), the handle, and the shape the layouts are clipped to while they are switched.
 */
final class AttachSheetChrome {

    /** The radius of the sheet's top corners while it is round (the background drawable's own). */
    static final int CORNER_DP = 12;
    /**
     * How far the background's rounded top corner reaches down from its edge and in from its side: the fixed corner of
     * its nine-patch, which holds the whole arc in every density. What is under the sheet's edge and is not the sheet
     * lies inside these two squares.
     */
    static final int CORNER_EXTENT_DP = 24;

    private final Drawable background;
    private final int backgroundPaddingTop;
    private final Paint cornerPaint = new Paint();
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clipPath = new Path();
    private final float[] clipRadii = new float[8];
    private float clipPathTop = Float.NaN, clipPathRadius, clipPathLeft, clipPathRight, clipPathBottom;

    AttachSheetChrome(@NonNull Drawable background, int backgroundPaddingTop) {
        this.background = background;
        this.backgroundPaddingTop = backgroundPaddingTop;
    }

    /**
     * The sheet's background from its edge down past the container's bottom, opaque wherever its color is; as the sheet
     * squares at the top of the screen its corners fill in, except {@code hole}, which a layout covers itself. Then the
     * handle.
     */
    void drawBehind(@NonNull Canvas canvas, @NonNull AttachSheetMetrics m, int width, float handleAlpha, int handleColor, @Nullable RectF hole) {
        final int top = Math.round(m.sheetTop);
        if (hole == null) {
            drawBackground(canvas, m, width, top);
        } else {
            // around a layout that covers the hole itself (see ChatAttachAlert#getSheetBackgroundHole): in rectangles, a
            // clip without a hole in it is a scissor, one with a hole needs a stencil pass
            final float bottom = m.containerHeight + dp(45) + backgroundPaddingTop;
            drawBackgroundPart(canvas, m, width, top, 0, top - backgroundPaddingTop, width, hole.top);
            drawBackgroundPart(canvas, m, width, top, 0, hole.bottom, width, bottom);
            drawBackgroundPart(canvas, m, width, top, 0, hole.top, hole.left, hole.bottom);
            drawBackgroundPart(canvas, m, width, top, hole.right, hole.top, width, hole.bottom);
        }
        final int alpha = (int) (Color.alpha(handleColor) * handleAlpha * m.round);
        if (alpha > 0) {
            final float y = top - backgroundPaddingTop + dp(20);
            final int w = dp(36);
            rect.set((width - w) / 2f, y, (width + w) / 2f, y + dp(4));
            handlePaint.setColor(handleColor);
            handlePaint.setAlpha(alpha);
            canvas.drawRoundRect(rect, dp(2), dp(2), handlePaint);
        }
    }

    private void drawBackgroundPart(@NonNull Canvas canvas, @NonNull AttachSheetMetrics m, int width, int top, float left, float partTop, float right, float partBottom) {
        if (right <= left || partBottom <= partTop) {
            return;
        }
        canvas.save();
        canvas.clipRect(left, partTop, right, partBottom);
        drawBackground(canvas, m, width, top);
        canvas.restore();
    }

    private void drawBackground(@NonNull Canvas canvas, @NonNull AttachSheetMetrics m, int width, int top) {
        background.setAlpha(255);
        background.setBounds(0, top - backgroundPaddingTop, width, m.containerHeight + dp(45) + backgroundPaddingTop);
        background.draw(canvas);
        if (m.round < 1f) {
            // only the corners differ from a square top
            cornerPaint.setColor(m.backgroundColor);
            cornerPaint.setAlpha((int) (Color.alpha(m.backgroundColor) * (1f - m.round)));
            final int extent = dp(CORNER_EXTENT_DP);
            canvas.drawRect(m.columnLeft, top, m.columnLeft + extent, top + extent, cornerPaint);
            canvas.drawRect(m.columnRight - extent, top, m.columnRight, top + extent, cornerPaint);
        }
    }

    /** Clips {@code canvas} (the container's) to the sheet's body: nothing of a layout above its edge or outside its column. */
    void clipToBody(@NonNull Canvas canvas, @NonNull AttachSheetMetrics m) {
        final float radius = dp(CORNER_DP) * m.round;
        final float bottom = m.containerHeight + dp(45);
        if (radius < 1f) {
            canvas.clipRect(m.columnLeft, m.sheetTop, m.columnRight, bottom);
            return;
        }
        if (clipPathTop != m.sheetTop || clipPathRadius != radius || clipPathLeft != m.columnLeft || clipPathRight != m.columnRight || clipPathBottom != bottom) {
            clipPathTop = m.sheetTop;
            clipPathRadius = radius;
            clipPathLeft = m.columnLeft;
            clipPathRight = m.columnRight;
            clipPathBottom = bottom;
            clipPath.rewind();
            rect.set(m.columnLeft, m.sheetTop, m.columnRight, bottom);
            clipRadii[0] = clipRadii[1] = clipRadii[2] = clipRadii[3] = radius;
            clipPath.addRoundRect(rect, clipRadii, Path.Direction.CW);
        }
        canvas.clipPath(clipPath);
    }
}
