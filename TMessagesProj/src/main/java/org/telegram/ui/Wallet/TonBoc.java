package org.telegram.ui.Wallet;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;

/**
 * Minimal TON bag-of-cells helper: builds a StateInit BOC from separate code and data BOCs (the server sends
 * payments.starGiftOnchainOfferTxInitState as two cells, the engine takes one StateInit BOC). Cells are copied
 * byte for byte; only the new root is created.
 */
public final class TonBoc {

    private TonBoc() {}

    private static final int MAGIC = 0xb5ee9c72;

    private static final class Cell {
        int d1, d2;
        byte[] data;
        int[] refs;
    }

    /** One parsed bag: cells in serialization order and the index of the (single) root. */
    private static final class Bag {
        ArrayList<Cell> cells = new ArrayList<>();
        int root;
    }

    /**
     * StateInit = split_depth:(Maybe) special:(Maybe TickTock) code:(Maybe ^Cell) data:(Maybe ^Cell) library:(Maybe ^Cell).
     * Either part may be null.
     */
    public static byte[] stateInit(byte[] code, byte[] data) {
        final Bag codeBag = code != null && code.length > 0 ? parse(code) : null;
        final Bag dataBag = data != null && data.length > 0 ? parse(data) : null;

        final ArrayList<Cell> cells = new ArrayList<>();
        final Cell root = new Cell();
        cells.add(root);
        final ArrayList<Integer> rootRefs = new ArrayList<>();
        if (codeBag != null) rootRefs.add(append(cells, codeBag));
        if (dataBag != null) rootRefs.add(append(cells, dataBag));

        // 5 data bits: 0 (no split_depth), 0 (no special), code?, data?, 0 (no library); then the completion tag.
        int bits = (codeBag != null ? 0b00100 : 0) | (dataBag != null ? 0b00010 : 0);
        root.data = new byte[] { (byte) ((bits << 3) | 0b100) };
        root.refs = new int[rootRefs.size()];
        for (int i = 0; i < root.refs.length; i++) root.refs[i] = rootRefs.get(i);
        root.d1 = root.refs.length;
        root.d2 = 1; // 5 bits: floor(5/8) + ceil(5/8)
        return serialize(cells);
    }

    // Appends a bag's cells after the existing ones, shifting its reference indices; returns its root's new index.
    private static int append(ArrayList<Cell> cells, Bag bag) {
        final int offset = cells.size();
        for (Cell c : bag.cells) {
            final Cell copy = new Cell();
            copy.d1 = c.d1;
            copy.d2 = c.d2;
            copy.data = c.data;
            copy.refs = new int[c.refs.length];
            for (int i = 0; i < c.refs.length; i++) copy.refs[i] = c.refs[i] + offset;
            cells.add(copy);
        }
        return bag.root + offset;
    }

    private static Bag parse(byte[] boc) {
        int p = 0;
        final int magic = readInt(boc, p, 4); p += 4;
        if (magic != MAGIC) throw new IllegalArgumentException("Unsupported BOC");
        final int flags = boc[p++] & 0xFF;
        final boolean hasIdx = (flags & 0x80) != 0;
        final int sizeBytes = flags & 0x07;
        final int offBytes = boc[p++] & 0xFF;
        final int cellsCount = readInt(boc, p, sizeBytes); p += sizeBytes;
        final int rootsCount = readInt(boc, p, sizeBytes); p += sizeBytes;
        p += sizeBytes; // absent
        p += offBytes; // tot_cells_size
        if (rootsCount != 1) throw new IllegalArgumentException("Expected one root cell");
        final int root = readInt(boc, p, sizeBytes); p += sizeBytes;
        if (hasIdx) p += cellsCount * offBytes;

        final Bag bag = new Bag();
        bag.root = root;
        for (int i = 0; i < cellsCount; i++) {
            final Cell cell = new Cell();
            cell.d1 = boc[p++] & 0xFF;
            cell.d2 = boc[p++] & 0xFF;
            if ((cell.d1 & 0x10) != 0) throw new IllegalArgumentException("Cells with cached hashes are not supported");
            final int refsCount = cell.d1 & 0x07;
            final int dataLength = (cell.d2 + 1) / 2;
            cell.data = new byte[dataLength];
            System.arraycopy(boc, p, cell.data, 0, dataLength);
            p += dataLength;
            cell.refs = new int[refsCount];
            for (int r = 0; r < refsCount; r++) {
                cell.refs[r] = readInt(boc, p, sizeBytes);
                p += sizeBytes;
            }
            bag.cells.add(cell);
        }
        return bag;
    }

    private static byte[] serialize(ArrayList<Cell> cells) {
        final int sizeBytes = bytesFor(cells.size());
        int totalSize = 0;
        for (Cell c : cells) totalSize += 2 + c.data.length + c.refs.length * sizeBytes;
        final int offBytes = Math.max(1, bytesFor(totalSize));

        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt(out, MAGIC, 4);
        out.write(0x40 | sizeBytes); // has_crc32c, no index, no cache bits
        out.write(offBytes);
        writeInt(out, cells.size(), sizeBytes);
        writeInt(out, 1, sizeBytes); // roots
        writeInt(out, 0, sizeBytes); // absent
        writeInt(out, totalSize, offBytes);
        writeInt(out, 0, sizeBytes); // root index
        for (Cell c : cells) {
            out.write(c.d1);
            out.write(c.d2);
            out.write(c.data, 0, c.data.length);
            for (int ref : c.refs) writeInt(out, ref, sizeBytes);
        }
        final byte[] body = out.toByteArray();
        final int crc = crc32c(body);
        final byte[] result = new byte[body.length + 4];
        System.arraycopy(body, 0, result, 0, body.length);
        // crc32c is stored little-endian
        result[body.length] = (byte) crc;
        result[body.length + 1] = (byte) (crc >>> 8);
        result[body.length + 2] = (byte) (crc >>> 16);
        result[body.length + 3] = (byte) (crc >>> 24);
        return result;
    }

    private static int bytesFor(int value) {
        int n = 1;
        while (n < 4 && (value >>> (8 * n)) != 0) n++;
        return n;
    }

    private static int readInt(byte[] b, int p, int size) {
        int v = 0;
        for (int i = 0; i < size; i++) v = (v << 8) | (b[p + i] & 0xFF);
        return v;
    }

    private static void writeInt(ByteArrayOutputStream out, int value, int size) {
        for (int i = size - 1; i >= 0; i--) out.write((value >>> (8 * i)) & 0xFF);
    }

    private static int[] crcTable;

    private static int crc32c(byte[] data) {
        if (crcTable == null) {
            final int[] table = new int[256];
            for (int i = 0; i < 256; i++) {
                int c = i;
                for (int k = 0; k < 8; k++) c = (c & 1) != 0 ? (c >>> 1) ^ 0x82F63B78 : c >>> 1;
                table[i] = c;
            }
            crcTable = table;
        }
        int crc = 0xFFFFFFFF;
        for (byte b : data) crc = crcTable[(crc ^ b) & 0xFF] ^ (crc >>> 8);
        return ~crc;
    }
}
