package org.telegram.utils.grid;

/**
 * Where the cells of a square-cell grid are drawn while its column count changes continuously: a crossfade of two
 * whole counts.
 *
 * The counts are a sequence (see the constructor); a pair is two neighbours in it. Cells may be taller than wide (a
 * cell height per count): rows are a cell's height and a gap apart, columns a cell's width and a gap.
 *
 * Between two neighbouring counts, the small one (fewer columns, bigger cells) and the large one, both grids are drawn
 * on one lattice: the cell size goes from one count's to the other's, every slot of either grid stays on the lattice,
 * the small grid shifted on it by whole rows and columns so that the cell under the fingers keeps its row. The small
 * grid is drawn under, the large one over it fading in; a slot only the small grid fills fades out. At a whole count
 * this is exactly the grid's layout. Past a count the next pair starts from that count's grid as it was drawn.
 *
 * The grid: an optional full-width header row, then the cells, with an optional tile in column 0 that is two rows tall
 * (rows 0 and 1 then start one column to the right), leading cells that are not items (keys {@link #leadKey}), the
 * items (keys from 0), and a full-width footer. Coordinates are the list's; a grid's vertical place is its cells' top,
 * the top of its first row.
 */
public final class GridZoomModel {

    public static final int KEY_NONE = Integer.MIN_VALUE;
    public static final int KEY_TILE = -1;
    public static final int KEY_HEADER = -2;
    private static final int KEY_LEAD_FIRST = -3;

    /** The grids of a pair. */
    public static final int SMALL = 0, LARGE = 1;

    /** How a key of a grid is drawn: not at all, opaque, with alpha 1 - progress, with alpha progress. */
    public static final int DRAW_NONE = 0, DRAW_SOLID = 1, DRAW_FADE_OUT = 2, DRAW_FADE_IN = 3;

    public static int leadKey(int index) {
        return KEY_LEAD_FIRST - index;
    }

    public final int minColumns, maxColumns;
    /* The counts a grid rests at, ascending */
    private final int[] counts;

    /* The whole column counts, by count: filled by the host (see setColumnState). */
    private final int[] cellSizes, cellHeights, gaps, lefts, contentWidths, footerHeights;

    private boolean hasTile;
    private int leadCount;
    private int itemCount;
    private int headerHeight;
    private int bottomPadding;

    /* The frame the grids are kept in (see setFrame) and the point new grids are placed around (see setFocus) */
    private boolean topFixed;
    private float maxTop;
    private float height;
    private float focusX, focusY;

    /* The grid the current pair was made from */
    private int knownColumns;
    private float knownTop;

    /* The pair: its small and large counts, each grid's cells' top, the small grid's shift on the lattice */
    private int pairColumns = -1, pairLarge = -1;
    private float smallTop, largeTop;
    private int shiftRows, shiftColumns;

    /* The current state: a cell's width and height, the column and row pitches */
    private float cell, cellHeight, gap, pitch, rowPitch, progress;
    private float originX, originY;

    /** Every count from {@code minColumns} to {@code maxColumns}. */
    public GridZoomModel(int minColumns, int maxColumns) {
        this(range(minColumns, maxColumns));
    }

    /** The counts a grid may rest at, ascending (at least two): a zoom goes from one to its neighbour. */
    public GridZoomModel(int[] counts) {
        if (counts.length < 2) {
            throw new IllegalArgumentException("two counts at least");
        }
        for (int i = 1; i < counts.length; i++) {
            if (counts[i] <= counts[i - 1] || counts[i - 1] < 1) {
                throw new IllegalArgumentException("counts ascend from 1");
            }
        }
        this.counts = counts.clone();
        minColumns = counts[0];
        maxColumns = counts[counts.length - 1];
        cellSizes = new int[maxColumns + 1];
        cellHeights = new int[maxColumns + 1];
        gaps = new int[maxColumns + 1];
        lefts = new int[maxColumns + 1];
        contentWidths = new int[maxColumns + 1];
        footerHeights = new int[maxColumns + 1];
    }

    /** The content: the grid's parts that do not depend on the column count. */
    public void setContent(boolean hasTile, int leadCount, int itemCount, int headerHeight, int bottomPadding) {
        this.hasTile = hasTile;
        this.leadCount = leadCount;
        this.itemCount = itemCount;
        this.headerHeight = headerHeight;
        this.bottomPadding = bottomPadding;
    }

    private static int[] range(int min, int max) {
        final int[] counts = new int[Math.max(0, max - min + 1)];
        for (int i = 0; i < counts.length; i++) {
            counts[i] = min + i;
        }
        return counts;
    }

    /** The counts a grid may rest at, ascending. */
    public int[] getCounts() {
        return counts.clone();
    }

    /** Whether a grid may rest at {@code columns}. */
    public boolean isCount(int columns) {
        return indexOf(columns) >= 0;
    }

    /** The count after {@code columns} (more columns), or {@code columns} itself at the last one or for none. */
    public int nextCount(int columns) {
        final int i = indexOf(columns);
        return i >= 0 && i + 1 < counts.length ? counts[i + 1] : columns;
    }

    /** The count before {@code columns} (fewer columns), or {@code columns} itself at the first one or for none. */
    public int previousCount(int columns) {
        final int i = indexOf(columns);
        return i > 0 ? counts[i - 1] : columns;
    }

    private int indexOf(int columns) {
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == columns) {
                return i;
            }
        }
        return -1;
    }

    /** The layout at {@code columns} of square cells (see the other setColumnState). */
    public void setColumnState(int columns, int cellSize, int gap, int left, int contentWidth, int footerHeight) {
        setColumnState(columns, cellSize, cellSize, gap, left, contentWidth, footerHeight);
    }

    /**
     * The layout at {@code columns}: cell width and height, gap, content left (the list's left padding) and width,
     * footer height.
     */
    public void setColumnState(int columns, int cellSize, int cellHeight, int gap, int left, int contentWidth, int footerHeight) {
        cellSizes[columns] = cellSize;
        cellHeights[columns] = cellHeight;
        gaps[columns] = gap;
        lefts[columns] = left;
        contentWidths[columns] = contentWidth;
        footerHeights[columns] = footerHeight;
    }

    public int getCellSize(int columns) {
        return cellSizes[columns];
    }

    public int getCellHeight(int columns) {
        return cellHeights[columns];
    }

    public float getMinCell() {
        return cellSizes[maxColumns];
    }

    public float getMaxCell() {
        return cellSizes[minColumns];
    }

    public int getItemCount() {
        return itemCount;
    }

    public int getLeadCount() {
        return leadCount;
    }

    /** The gap between the cells now: between the pair's gaps as the cell is between their cells. */
    public float getGap() {
        return gap;
    }

    public int getHeaderHeight() {
        return headerHeight;
    }

    public boolean hasTile() {
        return hasTile;
    }

    /* The frame */

    /**
     * Where the grids are kept: with {@code topFixed} every count's cells' top is the starting grid's; otherwise a new
     * grid's top is at most {@code maxTop} and leaves no space under the content's end in a list {@code height} tall.
     */
    public void setFrame(boolean topFixed, float maxTop, float height) {
        this.topFixed = topFixed;
        this.maxTop = maxTop;
        this.height = height;
    }

    /** The point the next grid is placed around (see the class). */
    public void setFocus(float x, float y) {
        focusX = x;
        focusY = y;
    }

    /** Starts at a whole count, laid out with its cells' top at {@code cellsTop}. */
    public void start(int columns, float cellsTop) {
        knownColumns = columns;
        knownTop = cellsTop;
        pairColumns = -1;
        setCell(cellSizes[columns]);
    }

    /* State */

    /** The cell size, clamped to the counts' range; the pair and the rest of the state follow it. */
    public void setCell(float size) {
        size = Math.max(getMinCell(), Math.min(getMaxCell(), size));
        cell = size;
        while (true) {
            if (pairColumns < 0) {
                makePair(size > cellSizes[knownColumns] || knownColumns == maxColumns ? previousCount(knownColumns) : knownColumns);
            }
            if (size > cellSizes[pairColumns] && pairColumns > minColumns) {
                knownColumns = pairColumns;
                knownTop = smallTop;
                pairColumns = -1;
            } else if (size < cellSizes[pairLarge] && pairLarge < maxColumns) {
                knownColumns = pairLarge;
                knownTop = largeTop;
                pairColumns = -1;
            } else {
                break;
            }
        }
        final float from = cellSizes[pairColumns], to = cellSizes[pairLarge];
        progress = from > to ? clamp01((from - size) / (from - to)) : 0f;
        gap = lerp(gaps[pairColumns], gaps[pairLarge], progress);
        cellHeight = lerp(cellHeights[pairColumns], cellHeights[pairLarge], progress);
        pitch = size + gap;
        rowPitch = cellHeight + gap;
        originX = lerp(lefts[pairColumns] - shiftColumns * pitchAt(pairColumns), lefts[pairLarge], progress);
        originY = lerp(smallTop - shiftRows * rowPitchAt(pairColumns), largeTop, progress);
    }

    /** The pair of {@code small} and the next count, one of them the known grid: the other placed around the focus. */
    private void makePair(int small) {
        pairColumns = small;
        pairLarge = nextCount(small);
        final int large = pairLarge;
        final int other = knownColumns == small ? large : small;
        // the tile is in column 0 of both grids: no column shift; else the large grid's extra columns go to the sides as
        // the focus divides the width (the side under it stays)
        shiftColumns = hasTile ? 0 : Math.round(clamp01((focusX - lefts[small]) / Math.max(1, contentWidths[small])) * (large - small));
        final float otherTop;
        if (topFixed) {
            shiftRows = 0;
            otherTop = knownTop;
        } else {
            final float rowF = Math.max(0f, (focusY - knownTop) / rowPitchAt(knownColumns));
            final int row = (int) Math.floor(rowF);
            final int column = Math.max(0, Math.min(knownColumns - 1, (int) Math.floor((focusX - lefts[knownColumns]) / pitchAt(knownColumns))));
            final int ordinal = ordinalAt(knownColumns, row * knownColumns + column);
            final int otherRow = positionOf(other, ordinal) / other;
            final int smallRow = knownColumns == small ? row : otherRow;
            final int largeRow = knownColumns == small ? otherRow : row;
            shiftRows = largeRow - smallRow;
            final float anchoredTop = focusY - (otherRow + (rowF - row)) * rowPitchAt(other);
            otherTop = clampTop(anchoredTop, other);
            if (otherTop != anchoredTop) {
                // the focus can't be kept (the list's end or the sheet's top holds the grid): the lattice moves the
                // least, the grids in place (a short list's rows stay where they are)
                final float smallGridTop = knownColumns == small ? knownTop : otherTop;
                final float largeGridTop = knownColumns == small ? otherTop : knownTop;
                shiftRows = Math.round((smallGridTop - largeGridTop) * 2f / (rowPitchAt(small) + rowPitchAt(large)));
            }
        }
        if (knownColumns == small) {
            smallTop = knownTop;
            largeTop = otherTop;
        } else {
            smallTop = otherTop;
            largeTop = knownTop;
        }
    }

    /* New content mid-zoom */

    /**
     * The key of the cell under the focus as it is drawn now, in the grid that shows more ({@link #KEY_TILE} and lead
     * keys too); {@link #KEY_NONE} for none.
     */
    public int focusKey() {
        if (pairColumns < 0) {
            return KEY_NONE;
        }
        final int grid = progress < 0.5f ? SMALL : LARGE;
        final int columns = columnsOf(grid);
        final int shiftC = grid == SMALL ? shiftColumns : 0;
        final int row = Math.max(0, (int) Math.floor((focusY - cellsTopOf(grid)) / rowPitch));
        final int column = Math.max(0, Math.min(columns - 1, (int) Math.floor((focusX - originX) / pitch) - shiftC));
        int ordinal = ordinalAt(columns, row * columns + column);
        if (hasTile) {
            if (ordinal == 0) {
                return KEY_TILE;
            }
            ordinal--;
        }
        if (ordinal < leadCount) {
            return leadKey(ordinal);
        }
        final int key = ordinal - leadCount;
        return key >= 0 && key < itemCount ? key : KEY_NONE;
    }

    /** A key's rows in the pair's grids at their whole counts: out[0] the small one's, out[1] the large one's; -1 for none. */
    public void pairRowsOf(int key, int[] out) {
        for (int grid = SMALL; grid <= LARGE; grid++) {
            final int columns = columnsOf(grid);
            final int position = pairColumns < 0 ? -1 : positionOfKey(columns, key);
            out[grid] = position < 0 ? -1 : position / columns;
        }
    }

    /**
     * The content was replaced mid-zoom (setContent and the counts' states are the new ones, its shape the same: the
     * tile, the header and the lead cells): {@code key} is now what was at {@code rows} (see pairRowsOf) under the
     * focus. Its row stays where both grids draw it, at every progress (its column is its new place in the row); the
     * rest of the content flows around it. A
     * grid that would leave space at the content's ends is held there, as a new pair's is (see makePair).
     */
    public void rebase(int key, int[] rows) {
        if (pairColumns < 0) {
            return;
        }
        final int small = pairColumns, large = pairLarge;
        if (!topFixed) {
            final int position = rows[SMALL] < 0 || rows[LARGE] < 0 ? -1 : positionOfKey(small, key);
            if (position >= 0) {
                final int dSmall = position / small - rows[SMALL];
                final int dLarge = positionOfKey(large, key) / large - rows[LARGE];
                // both copies of the cell stay: the large grid's by its top, the small one's by the shift as well
                smallTop -= dSmall * rowPitchAt(small);
                largeTop -= dLarge * rowPitchAt(large);
                shiftRows -= dSmall - dLarge;
            }
            final float clampedSmall = clampTop(smallTop, small), clampedLarge = clampTop(largeTop, large);
            if (clampedSmall != smallTop || clampedLarge != largeTop) {
                smallTop = clampedSmall;
                largeTop = clampedLarge;
                shiftRows = Math.round((smallTop - largeTop) * 2f / (rowPitchAt(small) + rowPitchAt(large)));
            }
            knownTop = knownColumns == small ? smallTop : largeTop;
        }
        setCell(cell);
    }

    private float clampTop(float top, int columns) {
        final float minTop = height - (rowsAt(columns) * rowPitchAt(columns) + footerHeights[columns] + bottomPadding);
        if (top < minTop) {
            top = minTop;
        }
        if (top > maxTop) {
            top = maxTop;
        }
        return top;
    }

    public float getCell() {
        return cell;
    }

    /** A cell's height now (its width is {@link #getCell()}). */
    public float getCellHeight() {
        return cellHeight;
    }

    /** From a column to the next. */
    public float getPitch() {
        return pitch;
    }

    /** From a row to the next. */
    public float getRowPitch() {
        return rowPitch;
    }

    /** The pair's small count; the large one is the next. */
    public int getSmallColumns() {
        return pairColumns;
    }

    public int getLargeColumns() {
        return pairLarge;
    }

    public int columnsOf(int grid) {
        return grid == SMALL ? pairColumns : pairLarge;
    }

    /** From the small grid (0) to the large one (1). */
    public float getProgress() {
        return progress;
    }

    /** The grid the state is at whole, {@link #SMALL} or {@link #LARGE}; -1 between them. */
    public int wholeGrid() {
        if (progress <= 0f) {
            return SMALL;
        }
        if (progress >= 1f) {
            return LARGE;
        }
        return -1;
    }

    /** The current state is a whole count: its count, or 0. */
    public int wholeColumns() {
        final int grid = wholeGrid();
        return grid < 0 ? 0 : columnsOf(grid);
    }

    /** The cells' top of a grid where it is drawn now. */
    public float cellsTopOf(int grid) {
        return grid == SMALL ? originY + shiftRows * rowPitch : originY;
    }

    /** The cells' top as one value: the grids' tops crossfaded. */
    public float getCellsTop() {
        return lerp(cellsTopOf(SMALL), cellsTopOf(LARGE), progress);
    }

    public float getContentLeft() {
        return lerp(lefts[pairColumns], lefts[pairLarge], progress);
    }

    public float getContentWidth() {
        return lerp(contentWidths[pairColumns], contentWidths[pairLarge], progress);
    }

    /** The whole column count nearest to the current cell size (by its ratio). */
    public int nearestColumns() {
        return nearestColumns(cell);
    }

    public int nearestColumns(float size) {
        int best = minColumns;
        float bestDistance = Float.MAX_VALUE;
        for (int n : counts) {
            final float d = Math.abs((float) Math.log(size / cellSizes[n]));
            if (d < bestDistance) {
                bestDistance = d;
                best = n;
            }
        }
        return best;
    }

    /* Slots */

    /** The reading-order slot of a key among the leading cells and items; -1 for none. */
    public int slotOf(int key) {
        if (key >= 0) {
            return key < itemCount ? leadCount + key : -1;
        }
        if (key <= KEY_LEAD_FIRST) {
            final int index = KEY_LEAD_FIRST - key;
            return index < leadCount ? index : -1;
        }
        return -1;
    }

    /** The tile takes two rows at {@code columns}: its column's place in the second row is taken. */
    private boolean tileTwoRows(int columns) {
        return hasTile && leadCount + itemCount + 1 > columns;
    }

    /** The positions (row * columns + column) the grid fills at {@code columns}, the tile's second row included. */
    private int positionsAt(int columns) {
        return leadCount + itemCount + (hasTile ? 1 : 0) + (tileTwoRows(columns) ? 1 : 0);
    }

    /** The position of an ordinal (the tile 0 if there is one, then the slots) at {@code columns}. */
    private int positionOf(int columns, int ordinal) {
        return tileTwoRows(columns) && ordinal >= columns ? ordinal + 1 : ordinal;
    }

    /** The ordinal at a position, clamped to the filled ones; the tile's second row is the tile. */
    private int ordinalAt(int columns, int position) {
        position = Math.max(0, Math.min(positionsAt(columns) - 1, position));
        if (tileTwoRows(columns)) {
            if (position == columns) {
                return 0;
            }
            if (position > columns) {
                return position - 1;
            }
        }
        return position;
    }

    private int positionOfKey(int columns, int key) {
        if (key == KEY_TILE) {
            return hasTile ? 0 : -1;
        }
        final int slot = slotOf(key);
        return slot < 0 ? -1 : positionOf(columns, slot + (hasTile ? 1 : 0));
    }

    private boolean filled(int columns, int row, int column) {
        return column >= 0 && column < columns && row >= 0 && row * columns + column < positionsAt(columns);
    }

    /** The rows of the cells at a whole count, as the list lays them out (with the tile's second row). */
    public int rowsAt(int columns) {
        return columns < 1 ? 0 : (positionsAt(columns) + columns - 1) / columns;
    }

    /** The header, and the tile unless the grids' columns are shifted, are in one place in both grids. */
    private boolean samePlace(int key) {
        return shiftRows == 0 && (key == KEY_HEADER || shiftColumns == 0);
    }

    /** The tile's height in a grid where it is drawn now. */
    public float tileHeightOf(int grid) {
        // two rows at every count, as the resting grid draws it, the second one taken from the cells or not
        return cellHeight * 2 + gap;
    }

    /* Places */

    /**
     * Where a key of a grid is drawn now: out[0] left, out[1] top (a cell is {@link #getCell()} by {@link #getCellHeight()}, the tile
     * {@link #tileHeightOf} tall, the header full width). False for none.
     */
    public boolean placeOf(int grid, int key, float[] out) {
        if (key == KEY_HEADER) {
            if (headerHeight <= 0) {
                return false;
            }
            out[0] = getContentLeft();
            out[1] = originY + (grid == SMALL ? shiftRows : 0) * rowPitch - headerHeight;
            return true;
        }
        final int columns = columnsOf(grid);
        final int position = positionOfKey(columns, key);
        if (position < 0) {
            return false;
        }
        final int row = position / columns, column = position % columns;
        final int shiftR = grid == SMALL ? shiftRows : 0, shiftC = grid == SMALL ? shiftColumns : 0;
        out[0] = originX + (column + shiftC) * pitch;
        out[1] = originY + (row + shiftR) * rowPitch;
        return true;
    }

    /**
     * Where a grid's first row is drawn now, as its left, top and right (on the lattice: with a shift of rows it moves
     * from its own top, see cellsTopOf).
     */
    public void firstRowOf(int grid, float[] out) {
        out[0] = originX + (grid == SMALL ? shiftColumns : 0) * pitch;
        out[1] = originY + (grid == SMALL ? shiftRows : 0) * rowPitch;
        out[2] = out[0] + columnsOf(grid) * pitch - gap;
    }

    /** How a key of a grid is drawn now (see DRAW_*): the large grid over the small one, a slot of only one fading. */
    public int drawOf(int grid, int key) {
        final int columns = columnsOf(grid);
        if (key == KEY_HEADER || key == KEY_TILE) {
            if (key == KEY_HEADER ? headerHeight <= 0 : !hasTile) {
                return DRAW_NONE;
            }
            if (samePlace(key)) {
                // drawn once, by the small grid
                return grid == SMALL ? DRAW_SOLID : DRAW_NONE;
            }
        } else if (positionOfKey(columns, key) < 0) {
            return DRAW_NONE;
        }
        if (grid == LARGE) {
            return progress <= 0f ? DRAW_NONE : progress >= 1f ? DRAW_SOLID : DRAW_FADE_IN;
        }
        if (progress >= 1f) {
            return DRAW_NONE;
        }
        if (progress <= 0f) {
            return DRAW_SOLID;
        }
        if (key == KEY_HEADER) {
            return DRAW_FADE_OUT;
        }
        final int position = positionOfKey(columns, key);
        final int row = position / columns + shiftRows, column = position % columns + shiftColumns;
        return filled(pairLarge, row, column) ? DRAW_SOLID : DRAW_FADE_OUT;
    }

    /** The alpha of a way of drawing now. */
    public float alphaOf(int draw) {
        switch (draw) {
            case DRAW_SOLID:
                return 1f;
            case DRAW_FADE_OUT:
                return 1f - progress;
            case DRAW_FADE_IN:
                return progress;
        }
        return 0f;
    }

    /** The items either grid draws in the rows from y {@code top} to {@code bottom}: out[0] first, out[1] last; false for none. */
    public boolean itemsBetween(float top, float bottom, int[] out) {
        if (itemCount <= 0 || rowPitch <= 0) {
            return false;
        }
        int first = Integer.MAX_VALUE, last = Integer.MIN_VALUE;
        final int lead = leadCount + (hasTile ? 1 : 0);
        for (int grid = SMALL; grid <= LARGE; grid++) {
            if (grid == SMALL ? progress >= 1f : progress <= 0f) {
                continue;
            }
            final int columns = columnsOf(grid);
            final float rowsTop = cellsTopOf(grid);
            final int firstRow = Math.max(0, (int) Math.floor((top - rowsTop) / rowPitch));
            final int lastRow = (int) Math.floor((bottom - rowsTop) / rowPitch);
            if (lastRow < firstRow) {
                continue;
            }
            first = Math.min(first, Math.max(0, ordinalAt(columns, firstRow * columns) - lead));
            last = Math.max(last, Math.min(itemCount - 1, ordinalAt(columns, (lastRow + 1) * columns - 1) - lead));
        }
        if (last < first) {
            return false;
        }
        out[0] = first;
        out[1] = last;
        return true;
    }

    /** The y of a key's cell below its grid's cells' top at a whole count. */
    public float wholeOffsetOf(int key, int columns) {
        final int position = positionOfKey(columns, key);
        return position < 0 ? 0 : (position / columns) * rowPitchAt(columns);
    }

    private float pitchAt(int columns) {
        return cellSizes[columns] + gaps[columns];
    }

    private float rowPitchAt(int columns) {
        return cellHeights[columns] + gaps[columns];
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
