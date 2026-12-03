package org.telegram.utils.gallery;

import java.util.Map;

/**
 * Where gallery rows come from: MediaStore in the app, a fake in tests. Every method runs on the
 * gallery thread and may throw: a failed update keeps the previous snapshot.
 */
public interface GallerySource {

    /** Rows of one query; arrays in any order. */
    final class Rows {
        public final GalleryItem[] photos;
        public final GalleryItem[] videos;
        public final Map<Integer, String> bucketNames;

        public Rows(GalleryItem[] photos, GalleryItem[] videos, Map<Integer, String> bucketNames) {
            this.photos = photos;
            this.videos = videos;
            this.bucketNames = bucketNames;
        }
    }

    /**
     * What tells whether rows changed since an earlier update. Generations only compare within one
     * database: a different {@link #database} (a re-created MediaStore, another set of volumes) needs a full scan.
     */
    final class SyncState {
        public final String database;
        public final long generation;

        public SyncState(String database, long generation) {
            this.database = database;
            this.generation = generation;
        }

        public boolean sameDatabase(SyncState other) {
            return other != null && database.equals(other.database);
        }
    }

    /** False without permission to read the gallery: the snapshot is then empty. */
    boolean canRead();

    /** Null when the platform has no generations (API 29 and below): every update is a full scan. Read before the queries it guards. */
    SyncState syncState() throws Exception;

    Rows queryAll() throws Exception;

    /** Rows modified (or added) after {@code generation}, among the rows {@link #queryAll} would return. */
    Rows queryModifiedSince(long generation) throws Exception;

    /** {@link GalleryItem#key()} of every row {@link #queryAll} would return now, ascending. */
    long[] queryKeys() throws Exception;

    /** Rows with these keys, those that still exist. */
    Rows queryByKeys(long[] keys) throws Exception;
}
