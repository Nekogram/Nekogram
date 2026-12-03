package org.telegram.utils.gallery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

public class GalleryUpdaterTest {

    static final GallerySnapshot.Names NAMES = new GallerySnapshot.Names("All media", "All photos", "All videos");
    static final String CAMERA = "/sdcard/DCIM/Camera/";

    /** A MediaStore stand-in: rows with generations, hidden rows (pending, trashed, not selected) and a database id. */
    static final class FakeSource implements GallerySource {
        static final class Row {
            GalleryItem item;
            long generation;
            boolean hidden;
        }

        final TreeMap<Long, Row> rows = new TreeMap<>();
        final HashMap<Integer, String> buckets = new HashMap<>();
        long generation = 1;
        String database = "db1";
        boolean generations = true;
        boolean canRead = true;
        int failNext;
        int queryAllCount, modifiedCount, keysCount, byKeysCount;

        void put(GalleryItem item, boolean hidden) {
            final Row row = new Row();
            row.item = item;
            row.generation = ++generation;
            row.hidden = hidden;
            rows.put(item.key(), row);
        }

        private void maybeFail() throws Exception {
            if (failNext > 0) {
                failNext--;
                throw new IllegalStateException("query failed");
            }
        }

        private Rows collect(java.util.function.Predicate<Row> filter) {
            final ArrayList<GalleryItem> photos = new ArrayList<>(), videos = new ArrayList<>();
            final HashMap<Integer, String> names = new HashMap<>();
            for (Row row : rows.values()) {
                if (row.hidden || !filter.test(row)) {
                    continue;
                }
                (row.item.video ? videos : photos).add(row.item);
                names.put(row.item.bucketId, buckets.get(row.item.bucketId));
            }
            return new Rows(photos.toArray(new GalleryItem[0]), videos.toArray(new GalleryItem[0]), names);
        }

        @Override
        public boolean canRead() {
            return canRead;
        }

        @Override
        public SyncState syncState() throws Exception {
            maybeFail();
            return generations ? new SyncState(database, generation) : null;
        }

        @Override
        public Rows queryAll() throws Exception {
            maybeFail();
            queryAllCount++;
            return collect(r -> true);
        }

        @Override
        public Rows queryModifiedSince(long g) throws Exception {
            maybeFail();
            modifiedCount++;
            return collect(r -> r.generation > g);
        }

        @Override
        public long[] queryKeys() throws Exception {
            maybeFail();
            keysCount++;
            final Rows all = collect(r -> true);
            return GalleryMerge.sortedKeys(concat(all.photos, all.videos));
        }

        @Override
        public Rows queryByKeys(long[] keys) throws Exception {
            maybeFail();
            byKeysCount++;
            return collect(r -> Arrays.binarySearch(keys, r.item.key()) >= 0);
        }
    }

    static GalleryItem[] concat(GalleryItem[] a, GalleryItem[] b) {
        final GalleryItem[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    static String describe(GallerySnapshot s) {
        final StringBuilder sb = new StringBuilder();
        describeAlbums(sb, "media", s.mediaAlbums);
        describeAlbums(sb, "photo", s.photoAlbums);
        sb.append("camera=").append(s.mediaCameraBucketId);
        return sb.toString();
    }

    static void describeAlbums(StringBuilder sb, String title, List<GalleryAlbum> albums) {
        sb.append(title).append(":\n");
        for (GalleryAlbum a : albums) {
            sb.append(' ').append(a.kind).append('/').append(a.bucketId).append(' ').append(a.name).append(" cover=").append(a.cover).append(" [");
            for (GalleryItem i : a.items) {
                sb.append(i).append(':').append(i.size).append(':').append(i.bucketId).append(' ');
            }
            sb.append("]\n");
        }
    }

    static GalleryItem randomItem(Random random, int id, boolean video) {
        final int bucket = 1 + random.nextInt(6);
        final String dir = bucket == 1 ? CAMERA : "/sdcard/Pictures/b" + bucket + "/";
        return new GalleryItem(id, bucket, video, random.nextInt(200), dir + id, video ? 0 : 90 * random.nextInt(4),
            video ? random.nextInt(100) : 0, 100, 100, random.nextInt(1000));
    }

    static FakeSource randomSource(Random random, int count) {
        final FakeSource source = new FakeSource();
        for (int b = 1; b <= 8; b++) {
            source.buckets.put(b, b == 1 ? "Camera" : "Folder " + b);
        }
        for (int i = 0; i < count; i++) {
            source.put(randomItem(random, i + 1, random.nextInt(5) == 0), false);
        }
        return source;
    }

    /** Applies one random change; ids stay unique across photos and videos, as in MediaStore. */
    static void mutate(Random random, FakeSource source, int[] nextId) {
        final ArrayList<Long> keys = new ArrayList<>(source.rows.keySet());
        final int op = random.nextInt(9);
        if (keys.isEmpty() || op == 0) {
            final int id = nextId[0]++;
            source.put(randomItem(random, id, random.nextInt(5) == 0), random.nextInt(4) == 0);
            return;
        }
        final FakeSource.Row row = source.rows.get(keys.get(random.nextInt(keys.size())));
        final GalleryItem i = row.item;
        switch (op) {
            case 1: // delete
                source.rows.remove(i.key());
                break;
            case 2: // touched: new date, moves in the order
                source.put(new GalleryItem(i.id, i.bucketId, i.video, random.nextInt(200), i.path, i.orientation, i.duration, i.width, i.height, i.size), row.hidden);
                break;
            case 3: // moved to another folder
                final int bucket = 1 + random.nextInt(8);
                source.put(new GalleryItem(i.id, bucket, i.video, i.date, "/sdcard/x" + bucket + "/" + i.id, i.orientation, i.duration, i.width, i.height, i.size), row.hidden);
                break;
            case 4: // rewritten in place
                source.put(new GalleryItem(i.id, i.bucketId, i.video, i.date, i.path, i.orientation, i.duration, i.width, i.height, random.nextInt(1000)), row.hidden);
                break;
            case 5: // trashed or pending: hidden with a modification
                row.hidden = !row.hidden;
                row.generation = ++source.generation;
                break;
            case 6: // visibility changed without a modification: partial access selection
                row.hidden = !row.hidden;
                break;
            case 7: // reported as modified but nothing we read changed
                row.generation = ++source.generation;
                break;
            case 8: // a folder renamed: every row of it gets a new path
                source.buckets.put(i.bucketId, "Renamed " + random.nextInt(100));
                for (FakeSource.Row r : source.rows.values()) {
                    if (r.item.bucketId == i.bucketId) {
                        r.generation = ++source.generation;
                    }
                }
                break;
        }
    }

    @Test
    public void incrementalEqualsFull() throws Exception {
        for (int seed = 0; seed < 60; seed++) {
            final Random random = new Random(seed);
            final FakeSource source = randomSource(random, random.nextInt(120));
            final int[] nextId = {10_000};
            final GalleryUpdater incremental = new GalleryUpdater(source, NAMES, CAMERA);
            incremental.update(GalleryUpdater.MODE_UPDATE);
            for (int step = 0; step < 80; step++) {
                final int changes = 1 + random.nextInt(4);
                for (int c = 0; c < changes; c++) {
                    mutate(random, source, nextId);
                }
                final GallerySnapshot before = incremental.snapshot();
                final GalleryUpdater.Result result = incremental.update(GalleryUpdater.MODE_UPDATE);
                final GallerySnapshot after = incremental.snapshot();
                if (result == null) {
                    assertSame(before, after);
                }
                final GalleryUpdater full = new GalleryUpdater(source, NAMES, CAMERA);
                full.update(GalleryUpdater.MODE_FULL);
                assertEquals("seed " + seed + " step " + step, describe(full.snapshot()), describe(after));
                // album diffs replay exactly
                for (GalleryAlbum album : after.mediaAlbums) {
                    final GalleryAlbum old = before.findAlbum(album);
                    final GalleryItem[] from = old != null ? old.items : new GalleryItem[0];
                    final GalleryDiff diff = GalleryDiff.compute(from, album.items);
                    assertEquals(GalleryDiffTest.contents(Arrays.asList(album.items)), GalleryDiffTest.contents(diff.applyTo(Arrays.asList(from), Arrays.asList(album.items))));
                }
            }
        }
    }

    @Test
    public void unchangedRowsKeepTheirObjects() throws Exception {
        final Random random = new Random(7);
        final FakeSource source = randomSource(random, 50);
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        final GallerySnapshot first = updater.snapshot();
        final GalleryItem fresh = randomItem(random, 999, false);
        source.put(fresh, false);
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        final GallerySnapshot second = updater.snapshot();
        for (GalleryItem item : first.photos) {
            assertSame(item, second.find(item.id, item.video));
        }
        assertEquals(1, source.queryAllCount);
        // albums the new row is not in are the same objects: screens can skip them
        for (GalleryAlbum album : second.mediaAlbums) {
            if (album.kind == GalleryAlbum.KIND_BUCKET_MEDIA && album.bucketId != fresh.bucketId) {
                assertSame(first.findAlbum(album), album);
            }
        }
        if (second.allVideos != null) {
            assertSame(first.allVideos, second.allVideos);
        }
        // the incremental pass read one row, not the table
        final GalleryDiff diff = GalleryDiff.compute(first.allMedia.items, second.allMedia.items);
        assertEquals(1, diff.inserted);
        assertEquals(0, diff.removed);
    }

    @Test
    public void nothingChangedPublishesNothing() throws Exception {
        final FakeSource source = randomSource(new Random(3), 30);
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertNull(updater.update(GalleryUpdater.MODE_CHECK));
        // a full scan of the same rows publishes nothing either
        assertNull(updater.update(GalleryUpdater.MODE_FULL));
        source.generations = false;
        assertNull(updater.update(GalleryUpdater.MODE_CHECK));
        assertEquals(2, source.queryAllCount);
    }

    @Test
    public void databaseChangeForcesFullScan() throws Exception {
        final FakeSource source = randomSource(new Random(5), 30);
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        source.database = "db2";
        source.generation = 0; // generations restart in a new database
        source.put(randomItem(new Random(1), 500, false), false);
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertEquals(2, source.queryAllCount);
        assertEquals(0, source.modifiedCount);
    }

    @Test
    public void failedQueryKeepsSnapshot() throws Exception {
        final FakeSource source = randomSource(new Random(9), 30);
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        final GallerySnapshot before = updater.snapshot();
        source.put(randomItem(new Random(2), 700, false), false);
        source.failNext = 1;
        try {
            updater.update(GalleryUpdater.MODE_UPDATE);
            fail();
        } catch (IllegalStateException expected) {
        }
        assertSame(before, updater.snapshot());
        // the next update still sees the change: the generation baseline did not move
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertNotNull(updater.snapshot().find(700, false));
    }

    @Test
    public void noPermissionIsEmpty() throws Exception {
        final FakeSource source = randomSource(new Random(11), 30);
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        source.canRead = false;
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertTrue(updater.snapshot().isEmpty());
        assertNull(updater.update(GalleryUpdater.MODE_UPDATE));
        source.canRead = true;
        assertNotNull(updater.update(GalleryUpdater.MODE_UPDATE));
        assertEquals(source.queryKeys().length, updater.snapshot().size());
    }

    @Test
    public void manyUnknownRowsTakeAFullScan() throws Exception {
        // rows hidden from the start (no media permission yet) become visible without a modification
        final FakeSource source = randomSource(new Random(17), 0);
        final Random random = new Random(1);
        for (int i = 0; i < 2000; i++) {
            source.put(randomItem(random, i + 1, false), true);
        }
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        assertTrue(updater.snapshot().isEmpty());
        for (FakeSource.Row row : source.rows.values()) {
            row.hidden = false;
        }
        final GalleryUpdater.Result result = updater.update(GalleryUpdater.MODE_UPDATE);
        assertTrue(result.full);
        assertEquals(0, source.byKeysCount);
        assertEquals(2000, updater.snapshot().size());
        // a few such rows are fetched by id
        source.rows.values().iterator().next().hidden = true;
        updater.update(GalleryUpdater.MODE_UPDATE);
        source.rows.values().iterator().next().hidden = false;
        assertTrue(!updater.update(GalleryUpdater.MODE_UPDATE).full);
        assertEquals(1, source.byKeysCount);
    }

    @Test
    public void withoutGenerationsEveryUpdateIsFull() throws Exception {
        final Random random = new Random(13);
        final FakeSource source = randomSource(random, 40);
        source.generations = false;
        final int[] nextId = {5000};
        final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
        updater.update(GalleryUpdater.MODE_UPDATE);
        for (int step = 0; step < 50; step++) {
            mutate(random, source, nextId);
            updater.update(GalleryUpdater.MODE_UPDATE);
            final GalleryUpdater full = new GalleryUpdater(source, NAMES, CAMERA);
            full.update(GalleryUpdater.MODE_FULL);
            assertEquals(describe(full.snapshot()), describe(updater.snapshot()));
        }
        assertEquals(0, source.modifiedCount);
    }

    /** The album order and contents MediaController built before the store, transcribed. */
    static String legacy(FakeSource source) {
        final GallerySource.Rows rows = source.collect(r -> true);
        final List<GalleryItem> photos = new ArrayList<>(Arrays.asList(rows.photos));
        final List<GalleryItem> videos = new ArrayList<>(Arrays.asList(rows.videos));
        photos.sort(GalleryItem.ORDER);
        videos.sort(GalleryItem.ORDER);
        final class Album {
            int kind, bucketId;
            String name;
            GalleryItem cover;
            final ArrayList<GalleryItem> items = new ArrayList<>();
        }
        final ArrayList<Album> mediaSorted = new ArrayList<>(), photoSorted = new ArrayList<>();
        final Map<Integer, Album> mediaAlbums = new HashMap<>(), photoAlbums = new HashMap<>();
        Album allPhotos = null, allVideos = null, allMedia = null;
        Integer mediaCamera = null, photoCamera = null;
        for (GalleryItem p : photos) {
            if (allPhotos == null) {
                allPhotos = new Album();
                allPhotos.kind = 1; allPhotos.name = NAMES.allPhotos; allPhotos.cover = p;
                photoSorted.add(0, allPhotos);
            }
            if (allMedia == null) {
                allMedia = new Album();
                allMedia.kind = 0; allMedia.name = NAMES.allMedia; allMedia.cover = p;
                mediaSorted.add(0, allMedia);
            }
            allPhotos.items.add(p);
            allMedia.items.add(p);
            Album a = mediaAlbums.get(p.bucketId);
            if (a == null) {
                a = new Album();
                a.kind = 3; a.bucketId = p.bucketId; a.name = rows.bucketNames.get(p.bucketId); a.cover = p;
                mediaAlbums.put(p.bucketId, a);
                if (mediaCamera == null && p.path.startsWith(CAMERA)) {
                    mediaSorted.add(0, a);
                    mediaCamera = p.bucketId;
                } else {
                    mediaSorted.add(a);
                }
            }
            a.items.add(p);
            a = photoAlbums.get(p.bucketId);
            if (a == null) {
                a = new Album();
                a.kind = 4; a.bucketId = p.bucketId; a.name = rows.bucketNames.get(p.bucketId); a.cover = p;
                photoAlbums.put(p.bucketId, a);
                if (photoCamera == null && p.path.startsWith(CAMERA)) {
                    photoSorted.add(0, a);
                    photoCamera = p.bucketId;
                } else {
                    photoSorted.add(a);
                }
            }
            a.items.add(p);
        }
        for (GalleryItem v : videos) {
            if (allVideos == null) {
                allVideos = new Album();
                allVideos.kind = 2; allVideos.name = NAMES.allVideos; allVideos.cover = v;
                int index = 0;
                if (allMedia != null) index++;
                if (allPhotos != null) index++;
                mediaSorted.add(index, allVideos);
            }
            if (allMedia == null) {
                allMedia = new Album();
                allMedia.kind = 0; allMedia.name = NAMES.allMedia; allMedia.cover = v;
                mediaSorted.add(0, allMedia);
            }
            allVideos.items.add(v);
            allMedia.items.add(v);
            Album a = mediaAlbums.get(v.bucketId);
            if (a == null) {
                a = new Album();
                a.kind = 3; a.bucketId = v.bucketId; a.name = rows.bucketNames.get(v.bucketId); a.cover = v;
                mediaAlbums.put(v.bucketId, a);
                if (mediaCamera == null && v.path.startsWith(CAMERA)) {
                    mediaSorted.add(0, a);
                    mediaCamera = v.bucketId;
                } else {
                    mediaSorted.add(a);
                }
            }
            a.items.add(v);
        }
        for (Album a : mediaSorted) {
            a.items.sort(GalleryItem.ORDER);
        }
        final StringBuilder sb = new StringBuilder();
        for (int pass = 0; pass < 2; pass++) {
            sb.append(pass == 0 ? "media" : "photo").append(":\n");
            for (Album a : pass == 0 ? mediaSorted : photoSorted) {
                sb.append(' ').append(a.kind).append('/').append(a.bucketId).append(' ').append(a.name).append(" cover=").append(a.cover).append(" [");
                for (GalleryItem i : a.items) {
                    sb.append(i).append(':').append(i.size).append(':').append(i.bucketId).append(' ');
                }
                sb.append("]\n");
            }
        }
        sb.append("camera=").append(mediaCamera);
        return sb.toString();
    }

    @Test
    public void albumsMatchTheOldScan() throws Exception {
        for (int seed = 0; seed < 200; seed++) {
            final Random random = new Random(seed);
            final FakeSource source = randomSource(random, random.nextInt(80));
            if (seed % 3 == 0) {
                // only videos, or only photos
                final boolean keepVideos = seed % 2 == 0;
                source.rows.values().removeIf(r -> r.item.video != keepVideos);
            }
            final GalleryUpdater updater = new GalleryUpdater(source, NAMES, CAMERA);
            updater.update(GalleryUpdater.MODE_FULL);
            assertEquals("seed " + seed, legacy(source), describe(updater.snapshot()));
        }
    }
}
