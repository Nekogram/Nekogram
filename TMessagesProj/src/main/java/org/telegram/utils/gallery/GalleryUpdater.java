package org.telegram.utils.gallery;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Turns {@link GallerySource} queries into snapshots. Not thread safe: one gallery thread owns it.
 * <p>
 * With generations (API 30+) an update reads only rows modified since the last one plus the list of
 * row keys: keys that disappeared are deletions (also trashed, pending again, or no longer visible
 * with partial media access), unknown keys are fetched. Without generations every update is a full
 * scan, but unchanged rows keep their objects, so the result still diffs precisely.
 */
public final class GalleryUpdater {

    // modes grow in strength: pending requests merge into the strongest
    /** After the app was in background: observers may have missed changes. Without generations a full scan happens only if the row keys differ. */
    public static final int MODE_CHECK = 0;
    /** MediaStore reported a change. */
    public static final int MODE_UPDATE = 1;
    public static final int MODE_FULL = 2;

    public static final class Result {
        public final GallerySnapshot snapshot;
        public final boolean full;
        /** Rows read from the source, keys excluded. */
        public final int rowsRead;

        Result(GallerySnapshot snapshot, boolean full, int rowsRead) {
            this.snapshot = snapshot;
            this.full = full;
            this.rowsRead = rowsRead;
        }
    }

    /** More rows than this (and than a quarter of all) unknown to the snapshot: a full scan instead of fetching them by id. */
    private static final int FULL_SCAN_UNKNOWN_ROWS = 500;

    private final GallerySource source;
    private GallerySnapshot.Names names;
    private final String cameraFolder;

    private GallerySnapshot snapshot;
    private GallerySource.SyncState state;
    private int version;

    public GalleryUpdater(GallerySource source, GallerySnapshot.Names names, String cameraFolder) {
        this.source = source;
        this.names = names;
        this.cameraFolder = cameraFolder;
    }

    public GallerySnapshot snapshot() {
        return snapshot;
    }

    /** Whether the next update can read only changed rows (API 30+, one volume, the same database). */
    public boolean isIncremental() {
        return snapshot != null && state != null;
    }

    /** Album names in the current language: a change republishes the snapshot on the next update. */
    public void setNames(GallerySnapshot.Names names) {
        this.names = names;
    }

    /** @return the new snapshot, or null when nothing changed. On an exception the previous snapshot stays. */
    public Result update(int mode) throws Exception {
        if (!source.canRead()) {
            state = null;
            if (snapshot != null && snapshot.isEmpty()) {
                return null;
            }
            return publish(new GalleryItem[0], new GalleryItem[0], new HashMap<>(), true, 0);
        }
        final GallerySource.SyncState now = source.syncState();
        if (snapshot == null || mode == MODE_FULL || now == null || !now.sameDatabase(state)) {
            if (snapshot != null && now == null && mode == MODE_CHECK && names.equals(snapshot.names) && Arrays.equals(source.queryKeys(), keysOf(snapshot))) {
                return null;
            }
            return fullScan(now);
        }

        final GallerySource.Rows modified = source.queryModifiedSince(state.generation);
        final long[] keys = source.queryKeys();

        // keys nobody told us about: rows that became visible without a modification (partial access, un-trashed)
        long[] unknown = new long[8];
        int unknownCount = 0;
        final long[] modifiedKeys = sortedKeys(modified);
        for (long key : keys) {
            if (find(key) == null && Arrays.binarySearch(modifiedKeys, key) < 0) {
                if (unknownCount == unknown.length) {
                    unknown = Arrays.copyOf(unknown, unknownCount * 2);
                }
                unknown[unknownCount++] = key;
            }
        }
        if (unknownCount > Math.max(FULL_SCAN_UNKNOWN_ROWS, keys.length / 4)) {
            // most rows are new to us (permission granted, a card mounted): one query of all rows is cheaper than fetching by id
            return fullScan(now);
        }
        GallerySource.Rows fetched = null;
        if (unknownCount > 0) {
            fetched = source.queryByKeys(Arrays.copyOf(unknown, unknownCount));
        }

        final GalleryItem[] photoUpserts = concat(modified.photos, fetched != null ? fetched.photos : null);
        final GalleryItem[] videoUpserts = concat(modified.videos, fetched != null ? fetched.videos : null);
        final GalleryItem[] photos = GalleryMerge.apply(snapshot.photos, photoUpserts, keys);
        final GalleryItem[] videos = GalleryMerge.apply(snapshot.videos, videoUpserts, keys);
        final int read = photoUpserts.length + videoUpserts.length;
        state = now;
        final HashMap<Integer, String> bucketNames = new HashMap<>(snapshot.bucketNames);
        bucketNames.putAll(modified.bucketNames);
        if (fetched != null) {
            bucketNames.putAll(fetched.bucketNames);
        }
        if (photos == snapshot.photos && videos == snapshot.videos && bucketNames.equals(snapshot.bucketNames) && names.equals(snapshot.names)) {
            return null;
        }
        return publish(photos, videos, bucketNames, false, read);
    }

    private Result fullScan(GallerySource.SyncState now) throws Exception {
        final GallerySource.Rows rows = source.queryAll();
        final GalleryItem[] photos = reuse(rows.photos);
        final GalleryItem[] videos = reuse(rows.videos);
        Arrays.sort(photos, GalleryItem.ORDER);
        Arrays.sort(videos, GalleryItem.ORDER);
        final int read = rows.photos.length + rows.videos.length;
        state = now;
        if (snapshot != null && Arrays.equals(photos, snapshot.photos) && Arrays.equals(videos, snapshot.videos) && rows.bucketNames.equals(snapshot.bucketNames) && names.equals(snapshot.names)) {
            return null;
        }
        return publish(photos, videos, rows.bucketNames, true, read);
    }

    private Result publish(GalleryItem[] photos, GalleryItem[] videos, Map<Integer, String> bucketNames, boolean full, int read) {
        // names of folders that no longer have rows go away, so a later full scan compares equal
        final HashMap<Integer, String> used = new HashMap<>();
        for (GalleryItem item : photos) {
            used.put(item.bucketId, bucketNames.get(item.bucketId));
        }
        for (GalleryItem item : videos) {
            used.put(item.bucketId, bucketNames.get(item.bucketId));
        }
        snapshot = GallerySnapshot.build(++version, photos, videos, used, cameraFolder, names, snapshot);
        return new Result(snapshot, full, read);
    }

    private GalleryItem find(long key) {
        return snapshot.find((int) key, (key >>> 32) != 0);
    }

    /** Rows equal to the previous snapshot's keep the previous objects. */
    private GalleryItem[] reuse(GalleryItem[] rows) {
        final GalleryItem[] out = rows.clone();
        if (snapshot == null) {
            return out;
        }
        for (int i = 0; i < out.length; i++) {
            final GalleryItem previous = snapshot.find(out[i].id, out[i].video);
            if (previous != null && previous.sameContent(out[i])) {
                out[i] = previous;
            }
        }
        return out;
    }

    private static long[] keysOf(GallerySnapshot snapshot) {
        final long[] keys = new long[snapshot.size()];
        int k = 0;
        for (GalleryItem item : snapshot.photos) {
            keys[k++] = item.key();
        }
        for (GalleryItem item : snapshot.videos) {
            keys[k++] = item.key();
        }
        Arrays.sort(keys);
        return keys;
    }

    private static long[] sortedKeys(GallerySource.Rows rows) {
        final long[] keys = new long[rows.photos.length + rows.videos.length];
        int k = 0;
        for (GalleryItem item : rows.photos) {
            keys[k++] = item.key();
        }
        for (GalleryItem item : rows.videos) {
            keys[k++] = item.key();
        }
        Arrays.sort(keys);
        return keys;
    }

    private static GalleryItem[] concat(GalleryItem[] a, GalleryItem[] b) {
        if (b == null || b.length == 0) {
            return a;
        }
        final GalleryItem[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
