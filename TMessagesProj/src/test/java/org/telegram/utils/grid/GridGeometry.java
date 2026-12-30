package org.telegram.utils.grid;

/**
 * Where every item of a media grid lies for a given number of columns, without a layout: the same arithmetic as the
 * list's GridLayoutManager with {@link GridSpacing}, so a transition between two column counts can place each item at
 * both ends exactly as the list will lay it out.
 *
 * The grid, from its content's top: an optional full-width header row, then cells by slots (a slot is a cell's place in
 * reading order, {@code columns} per row): an optional tile in slot 0 that is two rows tall (it keeps slot
 * {@code columns}, the one below it, empty), then the items. Then an optional full-width footer. Items are counted
 * from 0; the tile is {@link #KEY_TILE}.
 */
public final class GridGeometry {

    public static final int KEY_TILE = -1;

    public int columns = 3;
    public int cellSize;
    /** A cell's height: {@link #cellSize} for square cells. */
    public int cellHeight = -1;
    public int gap;
    /** The content's left (the list's left padding) and top (its top padding), in the list's coordinates. */
    public int left, top;
    /** A full-width row above the cells, 0 if none. */
    public int headerHeight;
    /** A two-row tile in slot 0. */
    public boolean hasTile;
    /** Cells before the items that are not items (an avatar constructor): they take slots right after the tile. */
    public int leadingCells;
    public int itemCount;
    /** A full-width row under the cells (the extra space that lets a short grid scroll), 0 if none. */
    public int footerHeight;
    /** The list's bottom padding. */
    public int bottomPadding;

    public GridGeometry set(GridGeometry other) {
        columns = other.columns;
        cellSize = other.cellSize;
        cellHeight = other.cellHeight;
        gap = other.gap;
        left = other.left;
        top = other.top;
        headerHeight = other.headerHeight;
        hasTile = other.hasTile;
        leadingCells = other.leadingCells;
        itemCount = other.itemCount;
        footerHeight = other.footerHeight;
        bottomPadding = other.bottomPadding;
        return this;
    }

    public int cellHeight() {
        return cellHeight < 0 ? cellSize : cellHeight;
    }

    public int rowHeight() {
        return cellHeight() + gap;
    }

    /** Slots before the first item. */
    private int firstItemSlot() {
        return (hasTile ? 1 : 0) + leadingCells;
    }

    /** The tile keeps the slot under it only while a second row exists (as the adapter's space row). */
    private boolean hasTileSpace() {
        return hasTile && firstItemSlot() + itemCount > columns;
    }

    /** The slot of item {@code index}, past the tile's empty slot under it. */
    public int slotOf(int index) {
        int slot = firstItemSlot() + index;
        if (hasTileSpace() && slot >= columns) {
            slot++;
        }
        return slot;
    }

    public int slotCount() {
        return firstItemSlot() + itemCount + (hasTileSpace() ? 1 : 0);
    }

    public int rowCount() {
        // as the list lays it out: a tile with no second row hangs into what follows (the footer)
        return (slotCount() + columns - 1) / columns;
    }

    /** The top of the cells' first row, in the list's coordinates at scroll 0. */
    public int cellsTop() {
        return top + headerHeight;
    }

    public float slotLeft(int slot) {
        return left + (slot % columns) * (cellSize + gap);
    }

    public float slotTop(int slot) {
        return cellsTop() + (slot / columns) * rowHeight();
    }

    /** The item's (or the tile's) rect at scroll 0, into {@code out} as left, top, right, bottom; false for no such key. */
    public boolean rectOf(int key, float[] out) {
        final int slot;
        float height = cellHeight();
        if (key == KEY_TILE) {
            if (!hasTile) {
                return false;
            }
            slot = 0;
            height = cellHeight() * 2 + gap;
        } else if (key >= 0 && key < itemCount) {
            slot = slotOf(key);
        } else {
            return false;
        }
        out[0] = slotLeft(slot);
        out[1] = slotTop(slot);
        out[2] = out[0] + cellSize;
        out[3] = out[1] + height;
        return true;
    }

    /** The whole content's height: padding, header, rows (each with the gap under it), footer, bottom padding. */
    public int contentHeight() {
        return top + headerHeight + rowCount() * rowHeight() + footerHeight + bottomPadding;
    }

    /** The largest scroll of a list {@code viewportHeight} tall: no space past the content's end. */
    public int maxScroll(int viewportHeight) {
        return Math.max(0, contentHeight() - viewportHeight);
    }

    /** The item whose cell is at (x, y) at scroll 0, or the nearest item of that row; -1 above the cells or without items. */
    public int itemAt(float x, float y) {
        if (itemCount <= 0) {
            return -1;
        }
        final float rowY = y - cellsTop();
        int row = (int) Math.floor(rowY / rowHeight());
        int column = (int) Math.floor((x - left) / (cellSize + gap));
        column = Math.max(0, Math.min(columns - 1, column));
        row = Math.max(0, row);
        int slot = row * columns + column;
        return itemAtSlot(slot);
    }

    /** The item in {@code slot}, or the nearest one by reading order. */
    public int itemAtSlot(int slot) {
        int index = slot - firstItemSlot();
        if (hasTileSpace() && slot > columns) {
            index--;
        }
        return Math.max(0, Math.min(itemCount - 1, index));
    }
}
