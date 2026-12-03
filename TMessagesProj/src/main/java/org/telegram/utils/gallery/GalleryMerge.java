package org.telegram.utils.gallery;

import java.util.Arrays;

/** Pure list operations of the incremental gallery update; kept apart from MediaStore for tests. */
public final class GalleryMerge {

    private GalleryMerge() {
    }

    /**
     * Applies changed rows to a list in {@link GalleryItem#ORDER}.
     *
     * @param previous    the list of the previous snapshot, in order
     * @param upserts     rows added or modified since then, any order; rows equal to the previous ones keep the previous objects
     * @param presentKeys {@link GalleryItem#key()} of every row that exists now, ascending; null when nothing was deleted
     * @return the new list in order, or {@code previous} itself when nothing changed
     */
    public static GalleryItem[] apply(GalleryItem[] previous, GalleryItem[] upserts, long[] presentKeys) {
        final GalleryItem[] sortedUpserts = upserts.clone();
        Arrays.sort(sortedUpserts, (a, b) -> Long.compare(a.key(), b.key()));
        final long[] upsertKeys = new long[sortedUpserts.length];
        for (int i = 0; i < sortedUpserts.length; i++) {
            upsertKeys[i] = sortedUpserts[i].key();
        }

        boolean changed = false;
        final GalleryItem[] kept = new GalleryItem[previous.length];
        int keptCount = 0;
        for (GalleryItem item : previous) {
            final long key = item.key();
            final int u = Arrays.binarySearch(upsertKeys, key);
            if (u >= 0) {
                if (item.sameContent(sortedUpserts[u])) {
                    // reported (a rescan, a touch of an unrelated column) but not changed for us: keep the object
                    sortedUpserts[u] = item;
                } else {
                    changed = true;
                }
                continue;
            }
            if (presentKeys != null && Arrays.binarySearch(presentKeys, key) < 0) {
                changed = true;
                continue;
            }
            kept[keptCount++] = item;
        }

        int addCount = 0;
        final GalleryItem[] added = new GalleryItem[sortedUpserts.length];
        for (GalleryItem item : sortedUpserts) {
            if (presentKeys != null && Arrays.binarySearch(presentKeys, item.key()) < 0) {
                // changed and then deleted before the id query
                continue;
            }
            added[addCount++] = item;
        }
        Arrays.sort(added, 0, addCount, GalleryItem.ORDER);

        if (!changed) {
            // every upsert is either equal to its previous row or new
            boolean anyNew = false;
            for (int i = 0; i < addCount; i++) {
                if (!containsSame(previous, added[i])) {
                    anyNew = true;
                    break;
                }
            }
            if (!anyNew) {
                return previous;
            }
        }

        // rows reported unchanged are in "added" as their previous objects, not in "kept"
        return GallerySnapshot.merge(kept, 0, keptCount, added, 0, addCount);
    }

    private static boolean containsSame(GalleryItem[] sorted, GalleryItem item) {
        final int index = Arrays.binarySearch(sorted, item, GalleryItem.ORDER);
        return index >= 0 && sorted[index] == item;
    }

    /** Ascending keys of a list, for {@link #apply}. */
    public static long[] sortedKeys(GalleryItem[] items) {
        final long[] keys = new long[items.length];
        for (int i = 0; i < items.length; i++) {
            keys[i] = items[i].key();
        }
        Arrays.sort(keys);
        return keys;
    }
}
