package org.telegram.utils.grid;

/**
 * A grid of square cells, one span per column, with exact gaps: every cell is {@link #getCellSize()} pixels and every gap
 * {@link #getGap()} pixels, whatever rounding the layout manager uses. The list's span space is made divisible by the
 * columns: each span is exactly a cell and the gap after it (the last column's gap reaches into the right padding, which
 * is that much smaller), so a one-span item needs only a right inset of one gap. The pixels left over go to the sides
 * ({@link #getPaddingLeft()}, {@link #getPaddingRight()}).
 */
public final class GridSpacing {

    private int columns = 1;
    private int gap;
    private int cellSize;
    private int paddingLeft, paddingRight;

    /**
     * For a list {@code width} wide with {@code sidePadding} on each side (at least {@code gap}). Returns whether the
     * cell size, the columns or the padding changed.
     */
    public boolean update(int width, int sidePadding, int columns, int gap) {
        columns = Math.max(1, columns);
        gap = Math.max(0, gap);
        sidePadding = Math.max(sidePadding, gap);
        final int available = Math.max(0, width - sidePadding * 2);
        final int cellSize = Math.max(0, (available - gap * (columns - 1)) / columns);
        final int rest = Math.max(0, available - cellSize * columns - gap * (columns - 1));
        final int paddingLeft = sidePadding + rest / 2;
        final int paddingRight = sidePadding + (rest - rest / 2) - gap;
        final boolean changed = this.columns != columns || this.gap != gap || this.cellSize != cellSize
            || this.paddingLeft != paddingLeft || this.paddingRight != paddingRight;
        this.columns = columns;
        this.gap = gap;
        this.cellSize = cellSize;
        this.paddingLeft = paddingLeft;
        this.paddingRight = paddingRight;
        return changed;
    }

    /**
     * A gap that is {@code share} of the cells it separates, at least a pixel and at most {@code maxGap}: from the cell
     * the grid has with {@code maxGap} (the gap changes the cell by less than a pixel per column).
     */
    public static int scaledGap(int width, int sidePadding, int columns, int maxGap, float share) {
        columns = Math.max(1, columns);
        final int available = Math.max(0, width - Math.max(sidePadding, maxGap) * 2);
        final int cellSize = Math.max(0, (available - maxGap * (columns - 1)) / columns);
        return Math.max(Math.min(1, maxGap), Math.min(maxGap, Math.round(cellSize * share)));
    }

    public int getColumns() {
        return columns;
    }

    public int getGap() {
        return gap;
    }

    public int getCellSize() {
        return cellSize;
    }

    /** The cells with the gaps between them (without the last column's gap). */
    public int getContentWidth() {
        return cellSize * columns + gap * (columns - 1);
    }

    /** The list's left padding: where the first column starts. */
    public int getPaddingLeft() {
        return paddingLeft;
    }

    /** The list's right padding: one gap less than the space right of the last cell. */
    public int getPaddingRight() {
        return paddingRight;
    }

    /** The left of a cell in {@code column}, from the start of the content. */
    public int getCellLeft(int column) {
        return column * (cellSize + gap);
    }
}
