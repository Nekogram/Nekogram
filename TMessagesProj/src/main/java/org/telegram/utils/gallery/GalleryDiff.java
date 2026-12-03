package org.telegram.utils.gallery;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Changes that turn one item list into another, both in {@link GalleryItem#ORDER}.
 * Operations are meant to be applied in order, as RecyclerView adapter notifications are:
 * each position counts the operations before it. A row whose date changed moves, which shows
 * here as a removal at the old place and an insertion at the new one.
 */
public final class GalleryDiff {

    public static final int REMOVE = 0;
    public static final int INSERT = 1;
    public static final int CHANGE = 2;

    /** Flat triples: type, position, count. */
    private final int[] ops;
    private final int opCount;
    public final int removed;
    public final int inserted;
    public final int changed;

    private GalleryDiff(int[] ops, int opCount, int removed, int inserted, int changed) {
        this.ops = ops;
        this.opCount = opCount;
        this.removed = removed;
        this.inserted = inserted;
        this.changed = changed;
    }

    public int size() {
        return opCount;
    }

    public boolean isEmpty() {
        return opCount == 0;
    }

    public int type(int index) {
        return ops[index * 3];
    }

    public int position(int index) {
        return ops[index * 3 + 1];
    }

    public int count(int index) {
        return ops[index * 3 + 2];
    }

    public interface Receiver {
        void onRemoved(int position, int count);
        void onInserted(int position, int count);
        void onChanged(int position, int count);
    }

    public void dispatch(Receiver receiver) {
        for (int i = 0; i < opCount; i++) {
            final int position = ops[i * 3 + 1], count = ops[i * 3 + 2];
            switch (ops[i * 3]) {
                case REMOVE: receiver.onRemoved(position, count); break;
                case INSERT: receiver.onInserted(position, count); break;
                case CHANGE: receiver.onChanged(position, count); break;
            }
        }
    }

    /** Positions shifted by {@code offset}, for lists shown after other cells (camera photos, a header). */
    public void dispatch(Receiver receiver, int offset) {
        for (int i = 0; i < opCount; i++) {
            final int position = ops[i * 3 + 1] + offset, count = ops[i * 3 + 2];
            switch (ops[i * 3]) {
                case REMOVE: receiver.onRemoved(position, count); break;
                case INSERT: receiver.onInserted(position, count); break;
                case CHANGE: receiver.onChanged(position, count); break;
            }
        }
    }

    public static GalleryDiff compute(GalleryItem[] from, GalleryItem[] to) {
        final Builder b = new Builder();
        int i = 0, j = 0;
        // position in the list being transformed: everything before it already equals to[0..j)
        while (i < from.length || j < to.length) {
            if (i < from.length && j < to.length) {
                final GalleryItem a = from[i], c = to[j];
                if (a == c) {
                    i++;
                    j++;
                    continue;
                }
                final int cmp = GalleryItem.compareOrder(a, c);
                if (cmp == 0) {
                    // same row at the same place (order keys are unique per row)
                    if (!a.sameContent(c)) {
                        b.add(CHANGE, j, 1);
                    }
                    i++;
                    j++;
                } else if (cmp < 0) {
                    b.add(REMOVE, j, 1);
                    i++;
                } else {
                    b.add(INSERT, j, 1);
                    j++;
                }
            } else if (i < from.length) {
                b.add(REMOVE, j, from.length - i);
                i = from.length;
            } else {
                b.add(INSERT, j, to.length - j);
                j = to.length;
            }
        }
        return b.build();
    }

    /** Applies the operations to a copy of {@code from}: for tests and checks. */
    public <T> ArrayList<T> applyTo(java.util.List<T> from, java.util.List<T> to) {
        final ArrayList<T> list = new ArrayList<>(from);
        int inserted = 0;
        for (int k = 0; k < opCount; k++) {
            final int position = ops[k * 3 + 1], count = ops[k * 3 + 2];
            switch (ops[k * 3]) {
                case REMOVE:
                    for (int n = 0; n < count; n++) {
                        list.remove(position);
                    }
                    break;
                case INSERT:
                    for (int n = 0; n < count; n++) {
                        list.add(position + n, to.get(position + n));
                    }
                    inserted += count;
                    break;
                case CHANGE:
                    for (int n = 0; n < count; n++) {
                        list.set(position + n, to.get(position + n));
                    }
                    break;
            }
        }
        return list;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("GalleryDiff[");
        for (int k = 0; k < opCount; k++) {
            if (k > 0) {
                sb.append(", ");
            }
            sb.append("RIC".charAt(ops[k * 3])).append(ops[k * 3 + 1]).append('x').append(ops[k * 3 + 2]);
        }
        return sb.append(']').toString();
    }

    private static final class Builder {
        int[] ops = new int[3 * 8];
        int count;
        int removed, inserted, changed;

        void add(int type, int position, int n) {
            switch (type) {
                case REMOVE: removed += n; break;
                case INSERT: inserted += n; break;
                case CHANGE: changed += n; break;
            }
            if (count > 0) {
                final int last = (count - 1) * 3;
                if (ops[last] == type) {
                    // a removal run stays at the same position; insertions and changes extend forward
                    if (type == REMOVE && ops[last + 1] == position) {
                        ops[last + 2] += n;
                        return;
                    }
                    if (type != REMOVE && ops[last + 1] + ops[last + 2] == position) {
                        ops[last + 2] += n;
                        return;
                    }
                }
            }
            if ((count + 1) * 3 > ops.length) {
                ops = Arrays.copyOf(ops, ops.length * 2);
            }
            ops[count * 3] = type;
            ops[count * 3 + 1] = position;
            ops[count * 3 + 2] = n;
            count++;
        }

        GalleryDiff build() {
            return new GalleryDiff(ops, count, removed, inserted, changed);
        }
    }
}
