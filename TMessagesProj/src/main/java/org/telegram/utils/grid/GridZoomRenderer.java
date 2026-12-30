package org.telegram.utils.grid;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Draws a zooming grid's list (see GridZoomController): its children where the model has them instead of where they
 * are laid out, the pair's two grids in passes — the small one's cells the large one covers opaque, the ones it does
 * not fading out, then the large one's fading in over them, each fade one layer bounded by what it draws.
 *
 * The list calls it from drawChild (a child laid out is not drawn while zooming), after its own dispatchDraw, and from
 * its glass capture. A child is drawn scaled from its laid-out size to the model's cell, clipped to the content's
 * width. A tile has no child of its own: the host draws it. The grid's first row may have rounded outer corners: they
 * are cut out of a fade's layer (what is under it shows), painted in the host's background colour when drawn directly,
 * or, with no such colour, cut out of a layer of just their band; the cells' own rounding is the host's to turn off while
 * zooming (a cell is drawn at other slots).
 */
public final class GridZoomRenderer {

    public interface Host {
        /** A child's key in the model (see GridZoomController.Host#keyOf). */
        int keyOf(@NonNull View child);

        /** Draws a child as the list draws it (the list's drawChild: the renderer lets it through meanwhile). */
        void drawChild(@NonNull Canvas canvas, @NonNull View child, long drawingTime);

        /** Draws the tile at its place now; {@code capture} for the glass capture. */
        default void drawTile(@NonNull Canvas canvas, float left, float top, float width, float height, boolean capture) {
        }

        /**
         * The radius of the first row's outer corners, 0 for none. The renderer draws them: the cells' own rounding is
         * off while zooming (a child drawn in both grids of a frame has one display list, whichever slot it is in).
         */
        default int getFirstRowCornerRadius() {
            return 0;
        }

        /**
         * What is under the grid where the first row's corners cut it, drawn there where there is no layer to cut; 0
         * when that is not one colour (a wallpaper, the glass): the corners are then cut in a layer of their band.
         */
        default int getBackgroundColor() {
            return 0;
        }
    }

    private final RecyclerView list;
    private final GridZoomController controller;
    private final Host host;

    private boolean drawingChild;
    private final float[] places = new float[2];
    private final float[] bounds = new float[4];
    private final float[] cornerRow = new float[3];
    private Path cornerPath;
    private int cornerRadius;
    private Paint cornerPaint, cornerCutPaint;

    public GridZoomRenderer(@NonNull RecyclerView list, @NonNull GridZoomController controller, @NonNull Host host) {
        this.list = list;
        this.controller = controller;
        this.host = host;
    }

    /** The zoom draws the list's children (see GridZoomController#isActive). */
    public boolean isActive() {
        return controller.isActive();
    }

    /** From the list's drawChild: whether to leave the child undrawn there (the zoom draws it, see draw). */
    public boolean skipsChild(@NonNull View child) {
        return !drawingChild && controller.isActive() && child.getLayoutParams() instanceof RecyclerView.LayoutParams;
    }

    /**
     * Draws the zoom's grids; {@code position} is the glass capture's area (null for the list's own draw). Call after
     * the list's dispatchDraw, and from its capture with the capturing decorations drawn first.
     */
    public void draw(@NonNull Canvas canvas, long drawingTime, @Nullable RectF position) {
        if (!controller.isActive()) {
            return;
        }
        // data changed since the last frame: drawn as it is now
        controller.syncContent();
        final GridZoomModel model = controller.getModel();
        for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
            for (int draw = GridZoomModel.DRAW_SOLID; draw <= GridZoomModel.DRAW_FADE_IN; draw++) {
                final float alpha = model.alphaOf(draw);
                if (alpha <= 0f || !passBounds(grid, draw, position)) {
                    continue;
                }
                final int count = canvas.getSaveCount();
                if (alpha < 1f) {
                    canvas.saveLayerAlpha(bounds[0], bounds[1], bounds[2], bounds[3], (int) (alpha * 255));
                    drawPass(canvas, drawingTime, grid, draw, position);
                    drawCorners(canvas, grid, true);
                } else if (host.getBackgroundColor() == 0 && cornersWithin(grid)) {
                    drawCuttingCorners(canvas, drawingTime, grid, draw, position);
                } else {
                    drawPass(canvas, drawingTime, grid, draw, position);
                    drawCorners(canvas, grid, false);
                }
                canvas.restoreToCount(count);
            }
        }
    }

    /** The bounds of what a pass draws, in bounds, within the list (or the capture's position); false for nothing. */
    private boolean passBounds(int grid, int draw, @Nullable RectF position) {
        final GridZoomModel model = controller.getModel();
        final float cell = model.getCell(), cellHeight = model.getCellHeight();
        float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, b = -Float.MAX_VALUE;
        if (model.hasTile() && model.drawOf(grid, GridZoomModel.KEY_TILE) == draw && model.placeOf(grid, GridZoomModel.KEY_TILE, places)) {
            l = places[0];
            t = places[1];
            r = places[0] + cell;
            b = places[1] + model.tileHeightOf(grid);
        }
        for (int i = 0, N = list.getChildCount(); i < N; i++) {
            final View child = list.getChildAt(i);
            final int key = host.keyOf(child);
            if (key == GridZoomModel.KEY_NONE || key == GridZoomModel.KEY_TILE || model.drawOf(grid, key) != draw || !model.placeOf(grid, key, places)) {
                continue;
            }
            final boolean header = key == GridZoomModel.KEY_HEADER;
            l = Math.min(l, header ? 0 : places[0]);
            t = Math.min(t, places[1]);
            r = Math.max(r, header ? list.getWidth() : places[0] + cell);
            b = Math.max(b, places[1] + (header ? child.getHeight() : cellHeight));
        }
        bounds[0] = Math.max(l, 0);
        bounds[1] = Math.max(t, position != null ? position.top : 0);
        bounds[2] = Math.min(r, list.getWidth());
        bounds[3] = Math.min(b, position != null ? position.bottom : list.getHeight());
        return bounds[0] < bounds[2] && bounds[1] < bounds[3];
    }

    private void drawPass(Canvas canvas, long drawingTime, int grid, int draw, @Nullable RectF position) {
        final GridZoomModel model = controller.getModel();
        final float cell = model.getCell(), cellHeight = model.getCellHeight();
        final float top = position != null ? position.top : 0, bottom = position != null ? position.bottom : list.getHeight();
        // a column shifted in from a side is cut at the content's edge
        final float contentLeft = model.getContentLeft(), contentRight = contentLeft + model.getContentWidth();
        if (model.hasTile() && model.drawOf(grid, GridZoomModel.KEY_TILE) == draw && model.placeOf(grid, GridZoomModel.KEY_TILE, places)) {
            final float height = model.tileHeightOf(grid);
            if (places[1] < bottom && places[1] + height > top) {
                host.drawTile(canvas, places[0], places[1], cell, height, position != null);
            }
        }
        for (int i = 0, N = list.getChildCount(); i < N; i++) {
            final View child = list.getChildAt(i);
            final int key = host.keyOf(child);
            if (key == GridZoomModel.KEY_NONE || key == GridZoomModel.KEY_TILE || child.getWidth() <= 0
                || model.drawOf(grid, key) != draw || !model.placeOf(grid, key, places)) {
                continue;
            }
            final float x = places[0], y = places[1];
            canvas.save();
            if (key == GridZoomModel.KEY_HEADER) {
                // full width, as it is: only its place follows the cells
                if (y > bottom || y + child.getHeight() < top) {
                    canvas.restore();
                    continue;
                }
                canvas.translate(0, y - child.getTop());
            } else {
                final float clipLeft = Math.max(x, contentLeft), clipRight = Math.min(x + cell, contentRight);
                if (y > bottom || y + cellHeight < top || clipRight <= clipLeft) {
                    canvas.restore();
                    continue;
                }
                // each side scaled on its own: a child laid out at another count is a pixel off the cell's aspect
                final float scaleX = cell / child.getWidth(), scaleY = child.getHeight() > 0 ? cellHeight / child.getHeight() : scaleX;
                canvas.clipRect(clipLeft, y, clipRight, y + cellHeight);
                canvas.translate(x, y);
                canvas.scale(scaleX, scaleY);
                canvas.translate(-child.getLeft(), -child.getTop());
            }
            drawingChild = true;
            try {
                host.drawChild(canvas, child, drawingTime);
            } finally {
                drawingChild = false;
            }
            canvas.restore();
        }
    }

    /**
     * An opaque pass whose corners are cut with no colour to paint them in: only the band of the corners is drawn in a
     * layer (cut there), the rest of the pass directly. Call after cornersWithin, which leaves the first row in cornerRow.
     */
    private void drawCuttingCorners(Canvas canvas, long drawingTime, int grid, int draw, @Nullable RectF position) {
        final float top = bounds[1], bottom = bounds[3];
        final float bandTop = Math.max(top, cornerRow[1]), bandBottom = Math.min(bottom, cornerRow[1] + host.getFirstRowCornerRadius());
        drawPassBetween(canvas, drawingTime, grid, draw, position, top, bandTop);
        drawPassBetween(canvas, drawingTime, grid, draw, position, bandBottom, bottom);
        final int count = canvas.save();
        canvas.clipRect(bounds[0], bandTop, bounds[2], bandBottom);
        canvas.saveLayerAlpha(bounds[0], bandTop, bounds[2], bandBottom, 255);
        drawPass(canvas, drawingTime, grid, draw, position);
        drawCorners(canvas, grid, true);
        canvas.restoreToCount(count);
    }

    private void drawPassBetween(Canvas canvas, long drawingTime, int grid, int draw, @Nullable RectF position, float top, float bottom) {
        if (top >= bottom) {
            return;
        }
        canvas.save();
        canvas.clipRect(bounds[0], top, bounds[2], bottom);
        drawPass(canvas, drawingTime, grid, draw, position);
        canvas.restore();
    }

    /** Whether a grid's first row's corners are within the pass's bounds (see passBounds). */
    private boolean cornersWithin(int grid) {
        final int r = host.getFirstRowCornerRadius();
        if (r <= 0) {
            return false;
        }
        controller.getModel().firstRowOf(grid, cornerRow);
        return cornerRow[1] < bounds[3] && cornerRow[1] + r > bounds[1];
    }

    /**
     * A grid's first row's outer corners, where that row is drawn (it moves on the zoom's lattice). In a fade's layer
     * they are cut out of it, so what is under the layer shows; drawn directly they are the background's colour.
     */
    private void drawCorners(Canvas canvas, int grid, boolean inLayer) {
        final int r = host.getFirstRowCornerRadius();
        if (r <= 0) {
            return;
        }
        final GridZoomModel model = controller.getModel();
        model.firstRowOf(grid, cornerRow);
        final float top = cornerRow[1];
        if (top + r < 0 || top > list.getHeight()) {
            return;
        }
        if (cornerPath == null || cornerRadius != r) {
            cornerRadius = r;
            cornerPath = new Path();
            cornerPath.moveTo(0, 0);
            cornerPath.lineTo(r, 0);
            cornerPath.arcTo(new RectF(0, 0, r * 2, r * 2), 270, -90, false);
            cornerPath.close();
        }
        final Paint paint;
        if (inLayer) {
            if (cornerCutPaint == null) {
                cornerCutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                cornerCutPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            }
            paint = cornerCutPaint;
        } else {
            if (cornerPaint == null) {
                cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            }
            paint = cornerPaint;
            paint.setColor(host.getBackgroundColor());
        }
        // a column shifted in from a side is cut at the content's edge (see drawPass)
        final float contentLeft = model.getContentLeft(), contentRight = contentLeft + model.getContentWidth();
        final float left = Math.max(cornerRow[0], contentLeft), right = Math.min(cornerRow[2], contentRight);
        canvas.save();
        canvas.translate(left, top);
        canvas.drawPath(cornerPath, paint);
        canvas.restore();
        canvas.save();
        canvas.translate(right, top);
        canvas.scale(-1, 1);
        canvas.drawPath(cornerPath, paint);
        canvas.restore();
    }
}
