package org.telegram.utils.grid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.util.Arrays;
import java.util.Collection;

/** Every case for square cells at every count, and for taller cells at counts with a jump (as stories have them). */
@RunWith(Parameterized.class)
public class GridZoomModelTest {

    private static final int WIDTH = 1080, SIDE = 6, GAP = 6, HEIGHT = 2400, BOTTOM = 150;

    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> configurations() {
        return Arrays.asList(
            new Object[]{"square 2..8", new int[]{2, 3, 4, 5, 6, 7, 8}, 1f},
            new Object[]{"tall 2..6,9", new int[]{2, 3, 4, 5, 6, 9}, 1.25f}
        );
    }

    private static int[] counts;
    private static float aspect;

    public GridZoomModelTest(String name, int[] counts, float aspect) {
        GridZoomModelTest.counts = counts;
        GridZoomModelTest.aspect = aspect;
    }

    private static int last() {
        return counts[counts.length - 1];
    }

    /** A cell's height for its width, as a list measures it. */
    private static int height(int cell) {
        return (int) (aspect * cell);
    }

    private static float rowPitch(GridZoomModel m, int n) {
        return m.getCellHeight(n) + gap(n);
    }

    /** The gaps get thinner with the cells, as the attach gallery has them. */
    private static int gap(int n) {
        return GridSpacing.scaledGap(WIDTH, SIDE, n, GAP, 1f / 56f);
    }

    private static GridZoomModel model(boolean tile, int lead, int items, int header) {
        final GridZoomModel m = new GridZoomModel(counts);
        content(m, tile, lead, items, header);
        return m;
    }

    /** New content as the host fills it: the content and every count's state. */
    private static GridZoomModel content(GridZoomModel m, boolean tile, int lead, int items, int header) {
        m.setContent(tile, lead, items, header, BOTTOM);
        final GridSpacing spacing = new GridSpacing();
        for (int n : counts) {
            spacing.update(WIDTH, SIDE, n, gap(n));
            m.setColumnState(n, spacing.getCellSize(), height(spacing.getCellSize()), spacing.getGap(), spacing.getPaddingLeft(), spacing.getContentWidth(), 40 * n);
        }
        return m;
    }

    private static GridGeometry geometry(int n, boolean tile, int lead, int items, int header) {
        final GridSpacing spacing = new GridSpacing();
        spacing.update(WIDTH, SIDE, n, gap(n));
        final GridGeometry g = new GridGeometry();
        g.columns = n;
        g.cellSize = spacing.getCellSize();
        g.cellHeight = height(spacing.getCellSize());
        g.gap = gap(n);
        g.left = spacing.getPaddingLeft();
        g.top = 700;
        g.headerHeight = header;
        g.hasTile = tile;
        g.leadingCells = lead;
        g.itemCount = items;
        return g;
    }

    @Test
    public void wholeCountsAreTheLayout() {
        final float[] place = new float[2];
        final float[] rect = new float[4];
        for (int t = 0; t <= 1; t++) {
            for (int lead = 0; lead <= 1; lead++) {
                for (int items : new int[]{0, 1, 2, 3, 5, 7, 8, 9, 40, 333}) {
                    final GridZoomModel m = model(t == 1, lead, items, t == 1 ? 0 : 120);
                    m.setFrame(true, 100000, HEIGHT);
                    for (int n : counts) {
                        final GridGeometry g = geometry(n, t == 1, lead, items, t == 1 ? 0 : 120);
                        m.start(n, g.cellsTop());
                        assertEquals(n, m.wholeColumns());
                        final int grid = m.wholeGrid();
                        assertEquals(n, m.columnsOf(grid));
                        for (int i = 0; i < items; i++) {
                            assertEquals(GridZoomModel.DRAW_SOLID, m.drawOf(grid, i));
                            assertEquals(GridZoomModel.DRAW_NONE, m.drawOf(1 - grid, i));
                            assertTrue(m.placeOf(grid, i, place));
                            g.rectOf(i, rect);
                            assertEquals("x n=" + n + " i=" + i, rect[0], place[0], 0.01f);
                            assertEquals("y n=" + n + " i=" + i, rect[1], place[1], 0.01f);
                            assertEquals(rect[1] - g.cellsTop(), m.wholeOffsetOf(i, n), 0.01f);
                        }
                        assertEquals(g.rowCount(), m.rowsAt(n));
                    }
                }
            }
        }
    }

    /** Where the large grid fades in over the small one, the small cell under it stays opaque; where nothing is, it fades. */
    @Test
    public void solidOnlyUnderTheLargeGrid() {
        final float[] a = new float[2], b = new float[2];
        for (int t = 0; t <= 1; t++) {
            final int items = 50;
            final GridZoomModel m = model(t == 1, 0, items, 0);
            for (float fx : new float[]{100, 900}) {
                m.setFrame(false, 300, HEIGHT);
                m.setFocus(fx, 1200);
                m.start(3, -800);
                for (float c = m.getMaxCell(); c >= m.getMinCell(); c -= 1.7f) {
                    m.setCell(c);
                    if (m.wholeGrid() >= 0) {
                        continue;
                    }
                    for (int i = -1; i < items; i++) {
                        final int key = i < 0 ? GridZoomModel.KEY_TILE : i;
                        final int draw = m.drawOf(GridZoomModel.SMALL, key);
                        if (draw == GridZoomModel.DRAW_NONE) {
                            continue;
                        }
                        m.placeOf(GridZoomModel.SMALL, key, a);
                        boolean covered = false;
                        for (int j = -1; j < items && !covered; j++) {
                            final int other = j < 0 ? GridZoomModel.KEY_TILE : j;
                            if (m.drawOf(GridZoomModel.LARGE, other) != GridZoomModel.DRAW_NONE && m.placeOf(GridZoomModel.LARGE, other, b)) {
                                // the tile covers its second row too
                                final float height = other == GridZoomModel.KEY_TILE ? m.tileHeightOf(GridZoomModel.LARGE) : m.getCellHeight();
                                covered = Math.abs(a[0] - b[0]) < 0.01f && a[1] > b[1] - 0.01f && a[1] + m.getCellHeight() < b[1] + height + 0.01f;
                            }
                        }
                        if (key == GridZoomModel.KEY_TILE && draw == GridZoomModel.DRAW_SOLID && m.drawOf(GridZoomModel.LARGE, key) == GridZoomModel.DRAW_NONE) {
                            // drawn once for both grids
                            continue;
                        }
                        assertEquals("key " + key + " at " + c, covered, draw == GridZoomModel.DRAW_SOLID);
                    }
                }
            }
        }
    }

    /** A count shared by two pairs is drawn in the same place by both: no jump as the cell passes it. */
    @Test
    public void gridsMoveContinuously() {
        for (boolean fixed : new boolean[]{false, true}) {
            final GridZoomModel m = model(false, 0, 500, 0);
            m.setFrame(fixed, 300, HEIGHT);
            m.setFocus(700, 1200);
            m.start(3, fixed ? 250 : -3000);
            final float[] lastTops = new float[last() + 1];
            Arrays.fill(lastTops, Float.NaN);
            for (int pass = 0; pass < 2; pass++) {
                for (int step = 0; step < 2000; step++) {
                    final float c = pass == 0 ? m.getMaxCell() - step * 0.5f : m.getMinCell() + step * 0.5f;
                    if (c < m.getMinCell() || c > m.getMaxCell()) {
                        break;
                    }
                    m.setCell(c);
                    final float[] tops = new float[last() + 1];
                    Arrays.fill(tops, Float.NaN);
                    for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                        final int n = m.columnsOf(grid);
                        tops[n] = m.cellsTopOf(grid);
                        if (fixed) {
                            assertEquals(250, tops[n], 0.01f);
                        }
                        if (!Float.isNaN(lastTops[n])) {
                            assertTrue("jump " + (tops[n] - lastTops[n]) + " of " + n + " at " + c, Math.abs(tops[n] - lastTops[n]) < 40);
                        }
                    }
                    System.arraycopy(tops, 0, lastTops, 0, tops.length);
                }
            }
        }
    }

    /** The cell under the fingers keeps its row through a pair; no grid leaves space under the content's end. */
    @Test
    public void focusRowStaysAndEndIsKept() {
        final float[] place = new float[2];
        final GridZoomModel m = model(true, 0, 500, 0);
        m.setFrame(false, 300, HEIGHT);
        m.setFocus(540, 1200);
        final GridGeometry g = geometry(3, true, 0, 500, 0);
        g.top = -5000;
        final int focused = g.itemAt(540, 1200);
        m.start(3, -5000);
        m.setCell(m.getCellSize(4));
        assertEquals(4, m.wholeColumns());
        assertTrue(m.placeOf(m.wholeGrid(), focused, place));
        assertTrue("row of " + focused + " at " + place[1], place[1] <= 1200 && place[1] + m.getCellHeight() >= 1200);

        for (int n : counts) {
            final GridZoomModel e = model(false, 0, 100, 0);
            e.setFrame(false, 300, HEIGHT);
            e.setFocus(540, 2000);
            final float pitch = rowPitch(e, 3);
            final float endTop = HEIGHT - (e.rowsAt(3) * pitch + 40 * 3 + BOTTOM);
            e.start(3, endTop);
            e.setCell(e.getCellSize(n));
            final int grid = e.wholeGrid();
            final float top = e.cellsTopOf(grid);
            final float end = top + e.rowsAt(n) * e.getRowPitch() + 40 * n + BOTTOM;
            assertTrue("n=" + n + " top " + top, top <= 300.01f);
            if (top < 299.99f) {
                assertTrue("n=" + n + " end " + end, end >= HEIGHT - 0.01f);
            }
        }
    }

    /** A list shorter than the screen is held at its top in every count: its rows don't travel during the zoom. */
    @Test
    public void shortListStaysInPlace() {
        final float[] place = new float[2];
        final int items = 12, top = 400;
        final GridZoomModel m = new GridZoomModel(counts);
        m.setContent(false, 0, items, 0, BOTTOM);
        final GridSpacing spacing = new GridSpacing();
        for (int n : counts) {
            spacing.update(WIDTH, SIDE, n, gap(n));
            final int rows = (items + n - 1) / n;
            final int cellHeight = height(spacing.getCellSize());
            // the space under the rows makes the list end at the bottom with the cells at the top
            m.setColumnState(n, spacing.getCellSize(), cellHeight, spacing.getGap(), spacing.getPaddingLeft(), spacing.getContentWidth(), Math.max(0, HEIGHT - BOTTOM - top - rows * (cellHeight + spacing.getGap())));
        }
        m.setFrame(false, top, HEIGHT);
        m.setFocus(540, 1500);
        m.start(2, top);
        for (float c = m.getCellSize(2); c >= m.getCellSize(6); c -= 2.3f) {
            m.setCell(c);
            for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                if (m.drawOf(grid, 0) == GridZoomModel.DRAW_NONE || !m.placeOf(grid, 0, place)) {
                    continue;
                }
                assertEquals("cell " + c + " grid " + grid, top, place[1], m.getRowPitch() / 2f);
            }
        }
    }

    @Test
    public void itemsBetweenCoversTheViewport() {
        final GridZoomModel m = model(true, 1, 300, 0);
        final int[] range = new int[2];
        final float[] place = new float[2];
        m.setFrame(false, 300, HEIGHT);
        m.setFocus(300, 1000);
        m.start(4, -1234);
        for (float c = m.getMinCell(); c <= m.getMaxCell(); c += 3.1f) {
            m.setCell(c);
            assertTrue(m.itemsBetween(0, HEIGHT, range));
            for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                for (int i = 0; i < 300; i++) {
                    if (m.drawOf(grid, i) == GridZoomModel.DRAW_NONE || !m.placeOf(grid, i, place)) {
                        continue;
                    }
                    if (place[1] + m.getCellHeight() > 0 && place[1] < HEIGHT && (i < range[0] || i > range[1])) {
                        fail("item " + i + " of grid " + grid + " visible but outside " + range[0] + ".." + range[1] + " at " + c);
                    }
                }
            }
        }
    }

    /**
     * Items inserted or removed before the cell under the focus: its row stays where both grids draw it, at every
     * progress (its column follows its new place in the row).
     */
    @Test
    public void changeBeforeTheFocusKeepsItsCell() {
        final float[] before = new float[2], after = new float[2];
        final int[] rows = new int[2];
        for (int t = 0; t <= 1; t++) {
            for (int delta : new int[]{1, 2, 5, 13, -1, -4}) {
                for (float c = 500f; c >= 160f; c -= 23f) {
                    final int items = 400;
                    final GridZoomModel m = model(t == 1, 0, items, 0);
                    m.setFrame(false, 300, HEIGHT);
                    m.setFocus(700, 1300);
                    // deep in the list: no grid is held at its top or end (see shorterListLeavesNoSpaceAtTheEnd)
                    m.start(3, -9000);
                    m.setCell(c);
                    final int key = m.focusKey();
                    assertTrue("focus on an item", key >= 20);
                    m.pairRowsOf(key, rows);
                    final float[][] places = new float[2][];
                    for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                        if (m.placeOf(grid, key, before)) {
                            places[grid] = before.clone();
                        }
                    }
                    final int pair = m.getSmallColumns();
                    final float progress = m.getProgress();
                    content(m, t == 1, 0, items + delta, 0);
                    m.rebase(key + delta, rows);
                    assertEquals(pair, m.getSmallColumns());
                    assertEquals(progress, m.getProgress(), 1e-6f);
                    for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                        if (places[grid] == null) {
                            continue;
                        }
                        assertTrue(m.placeOf(grid, key + delta, after));
                        final String at = "tile=" + t + " delta=" + delta + " cell=" + c + " grid=" + grid;
                        assertEquals(at, places[grid][1], after[1], 0.01f);
                    }
                }
            }
        }
    }

    /** A change after the cell under the focus moves nothing on screen. */
    @Test
    public void changeAfterTheFocusMovesNothing() {
        final float[] before = new float[2], after = new float[2];
        final int[] rows = new int[2];
        final GridZoomModel m = model(true, 0, 400, 0);
        m.setFrame(false, 300, HEIGHT);
        m.setFocus(300, 1100);
        m.start(4, -1500);
        m.setCell(260);
        final int key = m.focusKey();
        m.pairRowsOf(key, rows);
        final float smallTop = m.cellsTopOf(GridZoomModel.SMALL), largeTop = m.cellsTopOf(GridZoomModel.LARGE);
        m.placeOf(GridZoomModel.LARGE, 10, before);
        content(m, true, 0, 430, 0);
        m.rebase(key, rows);
        assertEquals(smallTop, m.cellsTopOf(GridZoomModel.SMALL), 0.01f);
        assertEquals(largeTop, m.cellsTopOf(GridZoomModel.LARGE), 0.01f);
        m.placeOf(GridZoomModel.LARGE, 10, after);
        assertEquals(before[1], after[1], 0.01f);
    }

    /** Under a sheet whose top follows the grid the cells' top stays; the content flows. */
    @Test
    public void fixedTopStays() {
        final int[] rows = new int[2];
        final GridZoomModel m = model(true, 0, 100, 0);
        m.setFrame(true, 900, HEIGHT);
        m.setFocus(500, 1500);
        m.start(3, 900);
        m.setCell(300);
        final float top = m.getCellsTop();
        final int key = m.focusKey();
        m.pairRowsOf(key, rows);
        content(m, true, 0, 103, 0);
        m.rebase(key + 3, rows);
        assertEquals(top, m.getCellsTop(), 0.01f);
    }

    /** Fewer items at the list's end: the grid is held so it leaves no space under the content. */
    @Test
    public void shorterListLeavesNoSpaceAtTheEnd() {
        final int[] rows = new int[2];
        final int items = 120;
        final GridZoomModel m = model(false, 0, items, 0);
        final int columns = 3;
        final float end = (m.rowsAt(columns) * rowPitch(m, columns)) + 40 * columns + BOTTOM;
        m.setFrame(false, 300, HEIGHT);
        m.setFocus(540, 2000);
        m.start(columns, HEIGHT - end);
        final int key = m.focusKey();
        m.pairRowsOf(key, rows);
        content(m, false, 0, items - 30, 0);
        m.rebase(key - 30, rows);
        final float pitch = rowPitch(m, columns);
        final float bottom = m.cellsTopOf(m.wholeGrid()) + m.rowsAt(columns) * pitch + 40 * columns + BOTTOM;
        assertTrue("bottom " + bottom, bottom >= HEIGHT - 0.01f);
    }

    /** Fewer items above the focus at the list's top: no grid leaves space over its first row. */
    @Test
    public void removedAboveAtTheTopLeavesNoSpace() {
        final int[] rows = new int[2];
        for (float c = 500f; c >= 160f; c -= 23f) {
            final GridZoomModel m = model(false, 0, 400, 0);
            m.setFrame(false, 300, HEIGHT);
            m.setFocus(700, 1300);
            m.start(3, -2000);
            m.setCell(c);
            final int key = m.focusKey();
            m.pairRowsOf(key, rows);
            content(m, false, 0, 396, 0);
            m.rebase(key - 4, rows);
            for (int grid = GridZoomModel.SMALL; grid <= GridZoomModel.LARGE; grid++) {
                m.setCell(m.getCellSize(m.columnsOf(grid)));
                assertTrue("cell=" + c + " grid=" + grid, m.getCellsTop() <= 300.01f);
                m.setCell(c);
            }
        }
    }

    /** The counts are a sequence: a pair is two neighbours in it, and a zoom passes every count on its way. */
    @Test
    public void pairsAreNeighboursInTheSequence() {
        final GridZoomModel m = model(false, 0, 300, 0);
        m.setFrame(false, 300, HEIGHT);
        m.setFocus(540, 1200);
        m.start(counts[0], -2000);
        final boolean[] seen = new boolean[last() + 1];
        for (float c = m.getMaxCell(); c >= m.getMinCell(); c -= 0.5f) {
            m.setCell(c);
            final int small = m.getSmallColumns(), large = m.getLargeColumns();
            assertTrue(m.isCount(small) && m.isCount(large));
            assertEquals(large, m.nextCount(small));
            seen[small] = seen[large] = true;
            assertEquals(m.getCellHeight(), m.getRowPitch() - m.getGap(), 0.01f);
        }
        for (int n : counts) {
            assertTrue("count " + n + " passed", seen[n]);
            assertEquals(n, m.nearestColumns(m.getCellSize(n)));
        }
        assertEquals(counts[0], m.previousCount(counts[0]));
        assertEquals(last(), m.nextCount(last()));
    }
}
