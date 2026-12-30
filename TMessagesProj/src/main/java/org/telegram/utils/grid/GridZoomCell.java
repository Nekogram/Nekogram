package org.telegram.utils.grid;

/**
 * A grid cell a zoom draws scaled (see GridZoomController): its picture follows the scale, its marks (a check box, a
 * label) keep their own size and their distance from the cell's edges.
 */
public interface GridZoomCell {

    /**
     * The scale the cell is drawn at (1 for none) and its check mark's size for the column count it shows (1 for its
     * own).
     */
    void setZoomScale(float scale, float markScale);
}
