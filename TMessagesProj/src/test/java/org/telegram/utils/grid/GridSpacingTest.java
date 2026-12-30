package org.telegram.utils.grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GridSpacingTest {

    @Test
    public void spanSpaceIsDivisible() {
        final GridSpacing spacing = new GridSpacing();
        for (int gap = 0; gap <= 9; gap++) {
            for (int columns = 1; columns <= 9; columns++) {
                for (int width = 120; width <= 3200; width++) {
                    final int side = Math.max(gap, 5);
                    spacing.update(width, side, columns, gap);
                    final int spanSpace = width - spacing.getPaddingLeft() - spacing.getPaddingRight();
                    // every span is a cell and its gap: no rounding in the layout manager
                    assertEquals(columns * (spacing.getCellSize() + gap), spanSpace);
                    assertTrue(spacing.getPaddingRight() >= 0);
                    // the cells are centered: the sides differ by the rounding pixel at most
                    final int rightSpace = width - spacing.getPaddingLeft() - spacing.getContentWidth();
                    assertTrue(Math.abs(spacing.getPaddingLeft() - rightSpace) <= 1);
                    assertTrue(spacing.getPaddingLeft() - side < columns);
                }
            }
        }
    }

    @Test
    public void reportsChanges() {
        final GridSpacing spacing = new GridSpacing();
        assertTrue(spacing.update(1080, 5, 3, 5));
        assertFalse(spacing.update(1080, 5, 3, 5));
        assertTrue(spacing.update(1080, 5, 4, 5));
    }
}
