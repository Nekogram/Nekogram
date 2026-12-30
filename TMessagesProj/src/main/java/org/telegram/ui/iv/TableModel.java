package org.telegram.ui.iv;

import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TableModel {

    public final TL_iv.pageBlockTable block;
    public int rowCount;
    public int colCount;
    public TLGen_PageTableCell[][] grid;
    public int[][] anchorR;
    public int[][] anchorC;
    private final ArrayList<TLGen_PageTableCell> anchorsRowMajor = new ArrayList<>();

    public TableModel(TL_iv.pageBlockTable block) {
        this.block = block;
        rebuildFromBlock();
    }

    public void rebuildFromBlock() {
        rowCount = block.rows == null ? 0 : block.rows.size();

        int estCols = 0;
        for (int r = 0; r < rowCount; r++) {
            TLGen_PageTableRow row = block.rows.get(r);
            int sum = 0;
            for (int i = 0; i < row.cells.size(); i++) {
                sum += spanCol(row.cells.get(i));
            }
            if (sum > estCols) estCols = sum;
        }

        TLGen_PageTableCell[][] tmpGrid = new TLGen_PageTableCell[Math.max(rowCount, 1)][Math.max(estCols, 1)];
        int[][] tmpAR = new int[Math.max(rowCount, 1)][Math.max(estCols, 1)];
        int[][] tmpAC = new int[Math.max(rowCount, 1)][Math.max(estCols, 1)];
        for (int r = 0; r < tmpAR.length; r++) {
            for (int c = 0; c < tmpAR[0].length; c++) {
                tmpAR[r][c] = -1;
                tmpAC[r][c] = -1;
            }
        }

        int filledCols = 0;
        for (int r = 0; r < rowCount; r++) {
            TLGen_PageTableRow row = block.rows.get(r);
            int c = 0;
            for (int i = 0; i < row.cells.size(); i++) {
                TLGen_PageTableCell cell = row.cells.get(i);
                int cs = spanCol(cell);
                int rs = spanRow(cell);

                while (c < estCols && tmpGrid[r][c] != null) c++;
                if (c + cs > estCols) {
                    int newCols = Math.max(c + cs, estCols * 2);
                    tmpGrid = growCols(tmpGrid, newCols);
                    tmpAR = growIntCols(tmpAR, newCols, -1);
                    tmpAC = growIntCols(tmpAC, newCols, -1);
                    estCols = newCols;
                }

                for (int rr = r; rr < r + rs && rr < rowCount; rr++) {
                    for (int cc = c; cc < c + cs; cc++) {
                        tmpGrid[rr][cc] = cell;
                        tmpAR[rr][cc] = r;
                        tmpAC[rr][cc] = c;
                    }
                }
                if (c + cs > filledCols) filledCols = c + cs;
                c += cs;
            }
        }

        colCount = filledCols;

        grid = new TLGen_PageTableCell[Math.max(rowCount, 1)][Math.max(colCount, 1)];
        anchorR = new int[Math.max(rowCount, 1)][Math.max(colCount, 1)];
        anchorC = new int[Math.max(rowCount, 1)][Math.max(colCount, 1)];
        for (int r = 0; r < rowCount; r++) {
            for (int c = 0; c < colCount; c++) {
                grid[r][c] = tmpGrid[r][c];
                anchorR[r][c] = tmpAR[r][c];
                anchorC[r][c] = tmpAC[r][c];
                if (grid[r][c] == null) {
                    TLGen_PageTableCell empty = newEmptyCell();
                    grid[r][c] = empty;
                    anchorR[r][c] = r;
                    anchorC[r][c] = c;
                    block.rows.get(r).cells.add(empty);
                }
            }
        }

        rebuildAnchorList();
    }

    public boolean isAnchor(int r, int c) {
        return r >= 0 && c >= 0 && r < rowCount && c < colCount
            && anchorR[r][c] == r && anchorC[r][c] == c;
    }

    public List<TLGen_PageTableCell> anchors() {
        return anchorsRowMajor;
    }

    public int flatIndexOfAnchor(TLGen_PageTableCell cell) {
        return anchorsRowMajor.indexOf(cell);
    }

    public TLGen_PageTableCell anchorAt(int flatIndex) {
        if (flatIndex < 0 || flatIndex >= anchorsRowMajor.size()) return null;
        return anchorsRowMajor.get(flatIndex);
    }

    public int anchorRowOf(TLGen_PageTableCell cell) {
        for (int r = 0; r < rowCount; r++) {
            for (int c = 0; c < colCount; c++) {
                if (grid[r][c] == cell) return anchorR[r][c];
            }
        }
        return -1;
    }

    public int anchorColOf(TLGen_PageTableCell cell) {
        for (int r = 0; r < rowCount; r++) {
            for (int c = 0; c < colCount; c++) {
                if (grid[r][c] == cell) return anchorC[r][c];
            }
        }
        return -1;
    }

    public static int spanCol(TLGen_PageTableCell cell) {
        return cell.colspan != 0 ? cell.colspan : 1;
    }

    public static int spanRow(TLGen_PageTableCell cell) {
        return cell.rowspan != 0 ? cell.rowspan : 1;
    }

    public static TLGen_PageTableCell newEmptyCell() {
        TLGen_PageTableCell cell = new TLGen_PageTableCell();
        applyPlainText(cell, "");
        return cell;
    }

    public static void setHeader(TLGen_PageTableCell cell, boolean header) {
        if (cell == null) return;
        cell.header = header;
        if (header) cell.flags |= TLObject.FLAG_0; else cell.flags &= ~TLObject.FLAG_0;
    }

    // Horizontal alignment: 0 = left, 1 = center, 2 = right.
    public static final int ALIGN_LEFT = 0, ALIGN_CENTER = 1, ALIGN_RIGHT = 2;
    // Vertical alignment: 0 = top, 1 = middle, 2 = bottom.
    public static final int VALIGN_TOP = 0, VALIGN_MIDDLE = 1, VALIGN_BOTTOM = 2;

    public static int alignOf(TLGen_PageTableCell cell) {
        if (cell == null) return ALIGN_LEFT;
        if (cell.align_right) return ALIGN_RIGHT;
        if (cell.align_center) return ALIGN_CENTER;
        return ALIGN_LEFT;
    }

    public static int valignOf(TLGen_PageTableCell cell) {
        if (cell == null) return VALIGN_TOP;
        if (cell.valign_bottom) return VALIGN_BOTTOM;
        if (cell.valign_middle) return VALIGN_MIDDLE;
        return VALIGN_TOP;
    }

    public static void setAlign(TLGen_PageTableCell cell, int align) {
        if (cell == null) return;
        cell.align_center = align == ALIGN_CENTER;
        cell.align_right = align == ALIGN_RIGHT;
        if (cell.align_center) cell.flags |= TLObject.FLAG_3; else cell.flags &= ~TLObject.FLAG_3;
        if (cell.align_right) cell.flags |= TLObject.FLAG_4; else cell.flags &= ~TLObject.FLAG_4;
    }

    public static void setVAlign(TLGen_PageTableCell cell, int valign) {
        if (cell == null) return;
        cell.valign_middle = valign == VALIGN_MIDDLE;
        cell.valign_bottom = valign == VALIGN_BOTTOM;
        if (cell.valign_middle) cell.flags |= TLObject.FLAG_5; else cell.flags &= ~TLObject.FLAG_5;
        if (cell.valign_bottom) cell.flags |= TLObject.FLAG_6; else cell.flags &= ~TLObject.FLAG_6;
    }

    public void addRow() {
        TLGen_PageTableRow row = new TLGen_PageTableRow();
        row.cells = new ArrayList<>();
        int cols = Math.max(colCount, 1);
        for (int c = 0; c < cols; c++) row.cells.add(newEmptyCell());
        block.rows.add(row);
        rebuildFromBlock();
    }

    public void addColumn() {
        if (block.rows.isEmpty()) {
            TLGen_PageTableRow row = new TLGen_PageTableRow();
            row.cells = new ArrayList<>();
            row.cells.add(newEmptyCell());
            block.rows.add(row);
        } else {
            for (TLGen_PageTableRow row : block.rows) {
                if (row.cells == null) row.cells = new ArrayList<>();
                row.cells.add(newEmptyCell());
            }
        }
        rebuildFromBlock();
    }

    public boolean insertRowAt(int idx) {
        if (rowCount == 0 || colCount == 0) { addRow(); return true; }
        if (idx < 0) idx = 0;
        if (idx > rowCount) idx = rowCount;
        final int insertAt = idx;
        IdentityHashMap<TLGen_PageTableCell, int[]> meta = new IdentityHashMap<>();
        boolean[] coveredCols = new boolean[colCount];
        for (TLGen_PageTableCell c : anchorsRowMajor) {
            int oldR = anchorRowOf(c), oldC = anchorColOf(c);
            int rs = spanRow(c), cs = spanCol(c);
            int newR = oldR >= insertAt ? oldR + 1 : oldR;
            int newRs = rs;
            if (oldR < insertAt && oldR + rs > insertAt) {
                newRs = rs + 1;
                for (int cc = oldC; cc < oldC + cs && cc < colCount; cc++) coveredCols[cc] = true;
            }
            meta.put(c, new int[] { newR, oldC, newRs, cs });
        }
        for (int c = 0; c < colCount; c++) {
            if (coveredCols[c]) continue;
            meta.put(newEmptyCell(), new int[] { insertAt, c, 1, 1 });
        }
        rewriteBlockRows(meta, rowCount + 1);
        rebuildFromBlock();
        return true;
    }

    public boolean insertColumnAt(int idx) {
        if (rowCount == 0 || colCount == 0) { addColumn(); return true; }
        if (idx < 0) idx = 0;
        if (idx > colCount) idx = colCount;
        final int insertAt = idx;
        IdentityHashMap<TLGen_PageTableCell, int[]> meta = new IdentityHashMap<>();
        boolean[] coveredRows = new boolean[rowCount];
        for (TLGen_PageTableCell c : anchorsRowMajor) {
            int oldR = anchorRowOf(c), oldC = anchorColOf(c);
            int rs = spanRow(c), cs = spanCol(c);
            int newC = oldC >= insertAt ? oldC + 1 : oldC;
            int newCs = cs;
            if (oldC < insertAt && oldC + cs > insertAt) {
                newCs = cs + 1;
                for (int rr = oldR; rr < oldR + rs && rr < rowCount; rr++) coveredRows[rr] = true;
            }
            meta.put(c, new int[] { oldR, newC, rs, newCs });
        }
        for (int r = 0; r < rowCount; r++) {
            if (coveredRows[r]) continue;
            meta.put(newEmptyCell(), new int[] { r, insertAt, 1, 1 });
        }
        rewriteBlockRows(meta, rowCount);
        rebuildFromBlock();
        return true;
    }

    public boolean mergeCells(Set<TLGen_PageTableCell> sel) {
        if (sel == null || sel.size() < 2) return false;
        int minR = Integer.MAX_VALUE, minC = Integer.MAX_VALUE, maxR = -1, maxC = -1;
        for (TLGen_PageTableCell c : sel) {
            int ar = anchorRowOf(c), ac = anchorColOf(c);
            int rs = spanRow(c), cs = spanCol(c);
            minR = Math.min(minR, ar); minC = Math.min(minC, ac);
            maxR = Math.max(maxR, ar + rs - 1); maxC = Math.max(maxC, ac + cs - 1);
        }
        HashSet<TLGen_PageTableCell> coveredAnchors = new HashSet<>();
        for (int r = minR; r <= maxR; r++) {
            for (int c = minC; c <= maxC; c++) {
                if (r < 0 || c < 0 || r >= rowCount || c >= colCount) return false;
                coveredAnchors.add(grid[r][c]);
            }
        }
        if (!coveredAnchors.equals(new HashSet<>(sel))) return false;

        StringBuilder mergedText = new StringBuilder();
        ArrayList<TLGen_PageTableCell> ordered = new ArrayList<>(coveredAnchors);
        Collections.sort(ordered, (a, b) -> {
            int ra = anchorRowOf(a), rb = anchorRowOf(b);
            if (ra != rb) return Integer.compare(ra, rb);
            return Integer.compare(anchorColOf(a), anchorColOf(b));
        });
        for (TLGen_PageTableCell c : ordered) {
            String t = readPlainText(c);
            if (!t.isEmpty()) {
                if (mergedText.length() > 0) mergedText.append("\n");
                mergedText.append(t);
            }
        }

        TLGen_PageTableCell topLeft = grid[minR][minC];
        int newCs = maxC - minC + 1;
        int newRs = maxR - minR + 1;
        topLeft.colspan = newCs > 1 ? newCs : 0;
        topLeft.rowspan = newRs > 1 ? newRs : 0;
        if (topLeft.colspan > 0) topLeft.flags |= TLObject.FLAG_1; else topLeft.flags &= ~TLObject.FLAG_1;
        if (topLeft.rowspan > 0) topLeft.flags |= TLObject.FLAG_2; else topLeft.flags &= ~TLObject.FLAG_2;
        applyPlainText(topLeft, mergedText.toString());

        for (TLGen_PageTableCell c : coveredAnchors) {
            if (c == topLeft) continue;
            int ar = anchorRowOf(c);
            if (ar >= 0 && ar < block.rows.size()) {
                block.rows.get(ar).cells.remove(c);
            }
        }
        rebuildFromBlock();
        return true;
    }

    public boolean unmergeCell(TLGen_PageTableCell anchorCell) {
        if (anchorCell == null) return false;
        int anchorR = anchorRowOf(anchorCell);
        int anchorC = anchorColOf(anchorCell);
        if (anchorR < 0 || anchorC < 0) return false;
        int rs = spanRow(anchorCell);
        int cs = spanCol(anchorCell);
        if (rs <= 1 && cs <= 1) return false;

        anchorCell.rowspan = 0;
        anchorCell.colspan = 0;
        anchorCell.flags &= ~TLObject.FLAG_1;
        anchorCell.flags &= ~TLObject.FLAG_2;

        for (int rr = anchorR; rr < anchorR + rs && rr < rowCount; rr++) {
            TLGen_PageTableRow row = block.rows.get(rr);
            ArrayList<Object[]> items = new ArrayList<>();
            for (TLGen_PageTableCell ec : row.cells) {
                items.add(new Object[] { ec, anchorColOf(ec) });
            }
            for (int cc = anchorC; cc < anchorC + cs; cc++) {
                if (rr == anchorR && cc == anchorC) continue;
                TLGen_PageTableCell nc = new TLGen_PageTableCell();
                nc.header = anchorCell.header;
                nc.align_center = anchorCell.align_center;
                nc.align_right = anchorCell.align_right;
                nc.valign_middle = anchorCell.valign_middle;
                nc.valign_bottom = anchorCell.valign_bottom;
                applyPlainText(nc, "");
                items.add(new Object[] { nc, cc });
            }
            Collections.sort(items, Comparator.comparingInt(a -> (int) a[1]));
            row.cells.clear();
            for (Object[] item : items) row.cells.add((TLGen_PageTableCell) item[0]);
        }
        rebuildFromBlock();
        return true;
    }

    public boolean deleteRows(java.util.Set<Integer> rowsToDelete) {
        if (rowsToDelete == null || rowsToDelete.isEmpty()) return false;
        boolean[] deleted = new boolean[rowCount];
        for (int r : rowsToDelete) if (r >= 0 && r < rowCount) deleted[r] = true;
        int newCount = 0;
        int[] newRowIndex = new int[rowCount];
        for (int r = 0; r < rowCount; r++) {
            newRowIndex[r] = newCount;
            if (!deleted[r]) newCount++;
        }
        if (newCount == 0) {
            block.rows.clear();
            rebuildFromBlock();
            return true;
        }
        java.util.IdentityHashMap<TLGen_PageTableCell, int[]> meta = new java.util.IdentityHashMap<>();
        for (TLGen_PageTableCell c : anchorsRowMajor) {
            int oldR = anchorRowOf(c);
            int oldC = anchorColOf(c);
            int rs = spanRow(c);
            int cs = spanCol(c);
            int firstKept = -1;
            int keptCount = 0;
            for (int r = oldR; r < oldR + rs && r < rowCount; r++) {
                if (!deleted[r]) {
                    if (firstKept < 0) firstKept = r;
                    keptCount++;
                }
            }
            if (firstKept < 0) continue;
            meta.put(c, new int[] { newRowIndex[firstKept], oldC, keptCount, cs });
        }
        rewriteBlockRows(meta, newCount);
        rebuildFromBlock();
        return true;
    }

    public boolean deleteColumns(java.util.Set<Integer> colsToDelete) {
        if (colsToDelete == null || colsToDelete.isEmpty()) return false;
        boolean[] deleted = new boolean[colCount];
        for (int c : colsToDelete) if (c >= 0 && c < colCount) deleted[c] = true;
        int newCount = 0;
        int[] newColIndex = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            newColIndex[c] = newCount;
            if (!deleted[c]) newCount++;
        }
        if (newCount == 0) {
            block.rows.clear();
            rebuildFromBlock();
            return true;
        }
        java.util.IdentityHashMap<TLGen_PageTableCell, int[]> meta = new java.util.IdentityHashMap<>();
        for (TLGen_PageTableCell c : anchorsRowMajor) {
            int oldR = anchorRowOf(c);
            int oldC = anchorColOf(c);
            int rs = spanRow(c);
            int cs = spanCol(c);
            int firstKept = -1;
            int keptCount = 0;
            for (int col = oldC; col < oldC + cs && col < colCount; col++) {
                if (!deleted[col]) {
                    if (firstKept < 0) firstKept = col;
                    keptCount++;
                }
            }
            if (firstKept < 0) continue;
            meta.put(c, new int[] { oldR, newColIndex[firstKept], rs, keptCount });
        }
        rewriteBlockRows(meta, rowCount);
        rebuildFromBlock();
        return true;
    }

    private void rewriteBlockRows(IdentityHashMap<TLGen_PageTableCell, int[]> meta, int newRowCount) {
        block.rows.clear();
        for (int newR = 0; newR < newRowCount; newR++) {
            final TLGen_PageTableRow row = new TLGen_PageTableRow();
            row.cells = new ArrayList<>();
            ArrayList<TLGen_PageTableCell> rowCells = new ArrayList<>();
            for (Map.Entry<TLGen_PageTableCell, int[]> e : meta.entrySet()) {
                if (e.getValue()[0] == newR) rowCells.add(e.getKey());
            }
            final IdentityHashMap<TLGen_PageTableCell, int[]> metaFinal = meta;
            Collections.sort(rowCells, Comparator.comparingInt(a -> metaFinal.get(a)[1]));
            for (TLGen_PageTableCell c : rowCells) {
                int[] m = meta.get(c);
                c.rowspan = m[2] > 1 ? m[2] : 0;
                c.colspan = m[3] > 1 ? m[3] : 0;
                if (c.rowspan != 0) c.flags |= TLObject.FLAG_2; else c.flags &= ~TLObject.FLAG_2;
                if (c.colspan != 0) c.flags |= TLObject.FLAG_1; else c.flags &= ~TLObject.FLAG_1;
                row.cells.add(c);
            }
            block.rows.add(row);
        }
    }

    public static void normalizeForSend(TL_iv.pageBlockTable t) {
        if (t == null) return;
        if (t.title == null) t.title = new TL_iv.textEmpty();
        if (t.rows == null) return;
        for (int r = 0; r < t.rows.size(); r++) {
            final TLGen_PageTableRow row = t.rows.get(r);
            if (row.cells == null) continue;
            for (int c = 0; c < row.cells.size(); c++) {
                TLGen_PageTableCell cell = row.cells.get(c);
                if (cell.text == null) {
                    applyPlainText(cell, "");
                } else {
                    cell.flags |= TLObject.FLAG_7;
                }
                if (cell.colspan > 1) cell.flags |= TLObject.FLAG_1; else cell.flags &= ~TLObject.FLAG_1;
                if (cell.rowspan > 1) cell.flags |= TLObject.FLAG_2; else cell.flags &= ~TLObject.FLAG_2;
            }
        }
    }

    public static String readPlainText(TLGen_PageTableCell cell) {
        if (cell == null || cell.text == null) return "";
        return RichTextStyle.plainOf(cell.text);
    }

    public static CharSequence readStyledText(TLGen_PageTableCell cell) {
        if (cell == null || cell.text == null) return "";
        return RichTextStyle.toSpannable(cell.text);
    }

    public static void applyPlainText(TLGen_PageTableCell cell, String text) {
        final TL_iv.textPlain plain = new TL_iv.textPlain();
        plain.text = text == null ? "" : text;
        cell.text = plain;
        cell.flags |= TLObject.FLAG_7;
        if (cell.colspan > 1) cell.flags |= TLObject.FLAG_1; else cell.flags &= ~TLObject.FLAG_1;
        if (cell.rowspan > 1) cell.flags |= TLObject.FLAG_2; else cell.flags &= ~TLObject.FLAG_2;
    }

    public static void applyStyledText(TLGen_PageTableCell cell, CharSequence styled) {
        cell.text = RichTextStyle.fromSpannable(styled);
        cell.flags |= TLObject.FLAG_7;
        if (cell.colspan > 1) cell.flags |= TLObject.FLAG_1; else cell.flags &= ~TLObject.FLAG_1;
        if (cell.rowspan > 1) cell.flags |= TLObject.FLAG_2; else cell.flags &= ~TLObject.FLAG_2;
    }

    private void rebuildAnchorList() {
        anchorsRowMajor.clear();
        LinkedHashSet<TLGen_PageTableCell> seen = new LinkedHashSet<>();
        for (int r = 0; r < rowCount; r++) {
            for (int c = 0; c < colCount; c++) {
                if (isAnchor(r, c)) {
                    if (seen.add(grid[r][c])) {
                        anchorsRowMajor.add(grid[r][c]);
                    }
                }
            }
        }
    }

    private static TLGen_PageTableCell[][] growCols(TLGen_PageTableCell[][] src, int newCols) {
        TLGen_PageTableCell[][] dst = new TLGen_PageTableCell[src.length][newCols];
        for (int r = 0; r < src.length; r++) {
            System.arraycopy(src[r], 0, dst[r], 0, src[r].length);
        }
        return dst;
    }

    private static int[][] growIntCols(int[][] src, int newCols, int fill) {
        int[][] dst = new int[src.length][newCols];
        for (int r = 0; r < src.length; r++) {
            int oldLen = src[r].length;
            System.arraycopy(src[r], 0, dst[r], 0, oldLen);
            for (int c = oldLen; c < newCols; c++) dst[r][c] = fill;
        }
        return dst;
    }
}
