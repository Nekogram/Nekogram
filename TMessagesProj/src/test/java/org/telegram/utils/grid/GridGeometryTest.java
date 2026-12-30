package org.telegram.utils.grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GridGeometryTest {

    private static GridGeometry grid(int columns, boolean tile, int leading, int items) {
        final GridGeometry g = new GridGeometry();
        g.columns = columns;
        g.cellSize = 100;
        g.gap = 4;
        g.left = 6;
        g.top = 500;
        g.hasTile = tile;
        g.leadingCells = leading;
        g.itemCount = items;
        return g;
    }

    /** The attach adapter: camera at 0, its space row at position == columns once the cells pass one row. */
    private static int adapterSlot(int columns, boolean camera, int leading, int items, int index) {
        int count = (camera ? 1 : 0) + leading + items;
        boolean spaceRow = camera && count > columns;
        int position = (camera ? 1 : 0) + leading + index;
        if (spaceRow && position >= columns) {
            position++;
        }
        return position;
    }

    @Test
    public void slotsFollowTheAdapter() {
        for (int columns = 2; columns <= 8; columns++) {
            for (int items = 0; items < 40; items++) {
                for (int leading = 0; leading <= 1; leading++) {
                    for (int t = 0; t <= 1; t++) {
                        final boolean tile = t == 1;
                        final GridGeometry g = grid(columns, tile, leading, items);
                        for (int i = 0; i < items; i++) {
                            final int slot = g.slotOf(i);
                            assertEquals(adapterSlot(columns, tile, leading, items, i), slot);
                            assertEquals(i, g.itemAtSlot(slot));
                            if (tile) {
                                assertFalse(slot == 0 || slot == columns && items + leading + 1 > columns);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    public void rectsAndContent() {
        final GridGeometry g = grid(3, true, 0, 10);
        final float[] r = new float[4];
        assertTrue(g.rectOf(GridGeometry.KEY_TILE, r));
        assertEquals(6, r[0], 0);
        assertEquals(500, r[1], 0);
        assertEquals(500 + 204, r[3], 0);
        assertTrue(g.rectOf(0, r));
        assertEquals(6 + 104, r[0], 0);
        assertTrue(g.rectOf(2, r));
        // slot 3 is under the tile: item 2 goes to slot 4
        assertEquals(6 + 104, r[0], 0);
        assertEquals(500 + 104, r[1], 0);
        assertEquals(4, g.rowCount());
        assertFalse(g.rectOf(10, r));
        assertEquals(500 + 4 * 104, g.contentHeight());
        assertEquals(2, g.itemAt(6 + 104 + 50, 500 + 104 + 10));
    }
}
