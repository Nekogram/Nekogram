package org.telegram.utils.gallery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable state of the device gallery. Built off the UI thread, published as a whole, read from any thread.
 * Items are shared with the previous snapshot when their MediaStore row did not change.
 */
public final class GallerySnapshot {

    /** Names the root folder of a storage volume; null for any other folder. */
    public interface VolumeRoots {
        String rootName(String dir);
    }

    /**
     * Localized names of the All albums and of the storage root (the album of media in the root of a volume, which
     * MediaStore names by the root's folder or not at all), and the volumes' roots; supplied by the caller so this
     * class stays free of Android. Without volumeRoots, /storage/emulated/N and /sdcard are the storage root.
     */
    public static final class Names {
        public final String allMedia;
        public final String allPhotos;
        public final String allVideos;
        public final String storageRoot;
        public final VolumeRoots volumeRoots;

        public Names(String allMedia, String allPhotos, String allVideos) {
            this(allMedia, allPhotos, allVideos, "", null);
        }

        public Names(String allMedia, String allPhotos, String allVideos, String storageRoot, VolumeRoots volumeRoots) {
            this.allMedia = allMedia;
            this.allPhotos = allPhotos;
            this.allVideos = allVideos;
            this.storageRoot = storageRoot;
            this.volumeRoots = volumeRoots;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Names)) {
                return false;
            }
            final Names n = (Names) o;
            return allMedia.equals(n.allMedia) && allPhotos.equals(n.allPhotos) && allVideos.equals(n.allVideos) && storageRoot.equals(n.storageRoot)
                && volumeRoots == n.volumeRoots;
        }

        @Override
        public int hashCode() {
            return allMedia.hashCode() * 31 + allPhotos.hashCode();
        }
    }

    public static final GallerySnapshot EMPTY = build(0, new GalleryItem[0], new GalleryItem[0], Collections.emptyMap(), null, new Names("", "", ""));

    /** Grows with every published snapshot. */
    public final int version;
    /** Photos in {@link GalleryItem#ORDER}. */
    public final GalleryItem[] photos;
    /** Videos in {@link GalleryItem#ORDER}. */
    public final GalleryItem[] videos;
    /** Folder names by bucket id. */
    public final Map<Integer, String> bucketNames;
    public final String cameraFolder;
    public final Names names;

    /** Null when there is no such media. */
    public final GalleryAlbum allMedia, allPhotos, allVideos;
    /**
     * Albums in the order MediaController always listed them: the camera folder first, then All media,
     * All videos is inserted as the old scan did, then folders by their newest photo, then folders with videos only.
     * Screens sort the All albums to the top themselves.
     */
    public final List<GalleryAlbum> mediaAlbums;
    public final List<GalleryAlbum> photoAlbums;
    /** Bucket of the camera folder in {@link #mediaAlbums}, or null. */
    public final Integer mediaCameraBucketId;

    private final long[] sortedKeys;
    private final GalleryItem[] itemsByKey;

    private GallerySnapshot(int version, GalleryItem[] photos, GalleryItem[] videos, Map<Integer, String> bucketNames, String cameraFolder, Names names,
                            GalleryAlbum allMedia, GalleryAlbum allPhotos, GalleryAlbum allVideos,
                            List<GalleryAlbum> mediaAlbums, List<GalleryAlbum> photoAlbums, Integer mediaCameraBucketId) {
        this.version = version;
        this.photos = photos;
        this.videos = videos;
        this.bucketNames = bucketNames;
        this.cameraFolder = cameraFolder;
        this.names = names;
        this.allMedia = allMedia;
        this.allPhotos = allPhotos;
        this.allVideos = allVideos;
        this.mediaAlbums = mediaAlbums;
        this.photoAlbums = photoAlbums;
        this.mediaCameraBucketId = mediaCameraBucketId;

        // index by key: a primitive sort of key and position packed in one long (ids are 32 bits, keys 33)
        final int count = photos.length + videos.length;
        final long[] packed = new long[count];
        for (int i = 0; i < count; i++) {
            final GalleryItem item = i < photos.length ? photos[i] : videos[i - photos.length];
            packed[i] = (item.key() << INDEX_BITS) | i;
        }
        Arrays.sort(packed);
        final long[] keys = new long[count];
        final GalleryItem[] byKey = new GalleryItem[count];
        for (int i = 0; i < count; i++) {
            final int index = (int) (packed[i] & INDEX_MASK);
            keys[i] = packed[i] >>> INDEX_BITS;
            byKey[i] = index < photos.length ? photos[index] : videos[index - photos.length];
        }
        this.sortedKeys = keys;
        this.itemsByKey = byKey;
    }

    private static final int INDEX_BITS = 30;
    private static final long INDEX_MASK = (1L << INDEX_BITS) - 1;

    /** Rows ordered by {@link GalleryItem#key()}: positions for parallel arrays kept by snapshot consumers. */
    public int keyCount() {
        return sortedKeys.length;
    }

    public GalleryItem itemAtKeyIndex(int index) {
        return itemsByKey[index];
    }

    public long keyAt(int index) {
        return sortedKeys[index];
    }

    /** Position of a key in the key order, or a negative value. */
    public int indexOfKey(long key) {
        return Arrays.binarySearch(sortedKeys, key);
    }

    public int size() {
        return photos.length + videos.length;
    }

    public boolean isEmpty() {
        return photos.length == 0 && videos.length == 0;
    }

    public GalleryItem find(int id, boolean video) {
        final int index = Arrays.binarySearch(sortedKeys, GalleryItem.key(id, video));
        return index >= 0 ? itemsByKey[index] : null;
    }

    /** The same album in this snapshot, by kind and bucket, or null if it no longer exists. */
    public GalleryAlbum findAlbum(GalleryAlbum album) {
        if (album == null) {
            return null;
        }
        switch (album.kind) {
            case GalleryAlbum.KIND_ALL_MEDIA: return allMedia;
            case GalleryAlbum.KIND_ALL_PHOTOS: return allPhotos;
            case GalleryAlbum.KIND_ALL_VIDEOS: return allVideos;
        }
        final List<GalleryAlbum> list = album.kind == GalleryAlbum.KIND_BUCKET_PHOTOS ? photoAlbums : mediaAlbums;
        for (int i = 0, n = list.size(); i < n; i++) {
            final GalleryAlbum a = list.get(i);
            if (a.kind == album.kind && a.bucketId == album.bucketId) {
                return a;
            }
        }
        return null;
    }

    /**
     * Builds a snapshot from photos and videos, each already in {@link GalleryItem#ORDER}.
     * Album membership and order repeat the scan MediaController had, see {@link #mediaAlbums}.
     */
    public static GallerySnapshot build(int version, GalleryItem[] photos, GalleryItem[] videos, Map<Integer, String> bucketNames, String cameraFolder, Names names) {
        return build(version, photos, videos, bucketNames, cameraFolder, names, null);
    }

    /** Albums equal to those of {@code previous} are taken from it as the same objects, so consumers can skip them. */
    public static GallerySnapshot build(int version, GalleryItem[] photos, GalleryItem[] videos, Map<Integer, String> bucketNames, String cameraFolder, Names names, GallerySnapshot previous) {
        final ArrayList<AlbumBuilder> mediaSorted = new ArrayList<>();
        final ArrayList<AlbumBuilder> photoSorted = new ArrayList<>();
        final HashMap<Integer, AlbumBuilder> mediaByBucket = new HashMap<>();
        final HashMap<Integer, AlbumBuilder> photoByBucket = new HashMap<>();
        AlbumBuilder allPhotos = null, allVideos = null, allMedia = null;
        Integer mediaCamera = null, photoCamera = null;

        for (GalleryItem item : photos) {
            if (allPhotos == null) {
                allPhotos = new AlbumBuilder(GalleryAlbum.KIND_ALL_PHOTOS, 0, names.allPhotos, item, photos.length);
                photoSorted.add(0, allPhotos);
            }
            if (allMedia == null) {
                allMedia = new AlbumBuilder(GalleryAlbum.KIND_ALL_MEDIA, 0, names.allMedia, item, photos.length + videos.length);
                mediaSorted.add(0, allMedia);
            }
            allPhotos.add(item);
            allMedia.add(item);

            AlbumBuilder album = mediaByBucket.get(item.bucketId);
            if (album == null) {
                album = new AlbumBuilder(GalleryAlbum.KIND_BUCKET_MEDIA, item.bucketId, albumName(bucketNames.get(item.bucketId), item, names), item, 16);
                mediaByBucket.put(item.bucketId, album);
                if (mediaCamera == null && isCamera(cameraFolder, item)) {
                    mediaSorted.add(0, album);
                    mediaCamera = item.bucketId;
                } else {
                    mediaSorted.add(album);
                }
            }
            album.add(item);

            album = photoByBucket.get(item.bucketId);
            if (album == null) {
                album = new AlbumBuilder(GalleryAlbum.KIND_BUCKET_PHOTOS, item.bucketId, albumName(bucketNames.get(item.bucketId), item, names), item, 16);
                photoByBucket.put(item.bucketId, album);
                if (photoCamera == null && isCamera(cameraFolder, item)) {
                    photoSorted.add(0, album);
                    photoCamera = item.bucketId;
                } else {
                    photoSorted.add(album);
                }
            }
            album.add(item);
        }

        for (GalleryItem item : videos) {
            if (allVideos == null) {
                allVideos = new AlbumBuilder(GalleryAlbum.KIND_ALL_VIDEOS, 0, names.allVideos, item, videos.length);
                // the old scan counted All photos here although it is not in this list: kept for the same order
                int index = 0;
                if (allMedia != null) {
                    index++;
                }
                if (allPhotos != null) {
                    index++;
                }
                mediaSorted.add(Math.min(index, mediaSorted.size()), allVideos);
            }
            if (allMedia == null) {
                allMedia = new AlbumBuilder(GalleryAlbum.KIND_ALL_MEDIA, 0, names.allMedia, item, videos.length);
                mediaSorted.add(0, allMedia);
            }
            allVideos.add(item);
            allMedia.add(item);

            AlbumBuilder album = mediaByBucket.get(item.bucketId);
            if (album == null) {
                album = new AlbumBuilder(GalleryAlbum.KIND_BUCKET_MEDIA, item.bucketId, albumName(bucketNames.get(item.bucketId), item, names), item, 16);
                mediaByBucket.put(item.bucketId, album);
                if (mediaCamera == null && isCamera(cameraFolder, item)) {
                    mediaSorted.add(0, album);
                    mediaCamera = item.bucketId;
                } else {
                    mediaSorted.add(album);
                }
            }
            album.add(item);
        }

        final ArrayList<GalleryAlbum> mediaAlbums = new ArrayList<>(mediaSorted.size());
        GalleryAlbum allMediaAlbum = null, allVideosAlbum = null, allPhotosAlbum = null;
        for (int i = 0; i < mediaSorted.size(); i++) {
            final AlbumBuilder b = mediaSorted.get(i);
            // photos and videos of an album interleave by date; each half is already in order
            final GalleryAlbum album = reuse(previous, b.build(b.kind == GalleryAlbum.KIND_ALL_MEDIA || b.kind == GalleryAlbum.KIND_BUCKET_MEDIA));
            mediaAlbums.add(album);
            if (b == allMedia) {
                allMediaAlbum = album;
            } else if (b == allVideos) {
                allVideosAlbum = album;
            }
        }
        final ArrayList<GalleryAlbum> photoAlbums = new ArrayList<>(photoSorted.size());
        for (int i = 0; i < photoSorted.size(); i++) {
            final AlbumBuilder b = photoSorted.get(i);
            final GalleryAlbum album = reuse(previous, b.build(false));
            photoAlbums.add(album);
            if (b == allPhotos) {
                allPhotosAlbum = album;
            }
        }
        return new GallerySnapshot(version, photos, videos, bucketNames, cameraFolder, names,
            allMediaAlbum, allPhotosAlbum, allVideosAlbum,
            Collections.unmodifiableList(mediaAlbums), Collections.unmodifiableList(photoAlbums), mediaCamera);
    }

    private static GalleryAlbum reuse(GallerySnapshot previous, GalleryAlbum album) {
        final GalleryAlbum old = previous != null ? previous.findAlbum(album) : null;
        if (old == null || old.cover != album.cover || old.items.length != album.items.length
            || (old.name == null ? album.name != null : !old.name.equals(album.name))) {
            return album;
        }
        for (int i = 0; i < old.items.length; i++) {
            if (old.items[i] != album.items[i]) {
                return album;
            }
        }
        return old;
    }

    /**
     * A folder's album name. Media in the root of a volume (no folder of its own) is named by the volume, whatever
     * MediaStore gave for it (the root's folder name, or none). Otherwise the bucket name MediaStore gave; without one,
     * the name of the cover's folder.
     */
    static String albumName(String bucketName, GalleryItem cover, Names names) {
        final String path = cover != null ? cover.path : null;
        final int slash = path != null ? path.lastIndexOf('/') : -1;
        final String dir = slash > 0 ? path.substring(0, slash) : null;
        if (dir != null) {
            final String root = volumeRootName(dir, names);
            if (root != null) {
                return root;
            }
        }
        if (bucketName != null && !bucketName.isEmpty()) {
            return bucketName;
        }
        if (dir != null) {
            final String folder = dir.substring(dir.lastIndexOf('/') + 1);
            if (!folder.isEmpty()) {
                return folder;
            }
        }
        return names.storageRoot;
    }

    private static String volumeRootName(String dir, Names names) {
        if (names.volumeRoots != null) {
            return names.volumeRoots.rootName(dir);
        }
        return dir.matches("/storage/emulated/\\d+") || dir.equals("/sdcard") ? names.storageRoot : null;
    }

    private static boolean isCamera(String cameraFolder, GalleryItem item) {
        return cameraFolder != null && item.path != null && item.path.startsWith(cameraFolder);
    }

    private static final class AlbumBuilder {
        final int kind;
        final int bucketId;
        final String name;
        final GalleryItem cover;
        GalleryItem[] items;
        int count;
        /** Index of the first video: photos are added first, then videos, both in order. */
        int firstVideo = -1;

        AlbumBuilder(int kind, int bucketId, String name, GalleryItem cover, int capacity) {
            this.kind = kind;
            this.bucketId = bucketId;
            this.name = name;
            this.cover = cover;
            this.items = new GalleryItem[Math.max(1, capacity)];
        }

        void add(GalleryItem item) {
            if (item.video && firstVideo < 0) {
                firstVideo = count;
            }
            if (count == items.length) {
                items = Arrays.copyOf(items, count * 2);
            }
            items[count++] = item;
        }

        GalleryAlbum build(boolean mergeVideos) {
            GalleryItem[] result;
            if (mergeVideos && firstVideo > 0 && firstVideo < count) {
                result = merge(items, 0, firstVideo, items, firstVideo, count);
            } else {
                result = count == items.length ? items : Arrays.copyOf(items, count);
            }
            return new GalleryAlbum(kind, bucketId, name, cover, result);
        }
    }

    /** Merges two runs that are each in {@link GalleryItem#ORDER}. */
    static GalleryItem[] merge(GalleryItem[] a, int aFrom, int aTo, GalleryItem[] b, int bFrom, int bTo) {
        final GalleryItem[] out = new GalleryItem[(aTo - aFrom) + (bTo - bFrom)];
        int i = aFrom, j = bFrom, k = 0;
        while (i < aTo && j < bTo) {
            out[k++] = GalleryItem.compareOrder(a[i], b[j]) <= 0 ? a[i++] : b[j++];
        }
        while (i < aTo) {
            out[k++] = a[i++];
        }
        while (j < bTo) {
            out[k++] = b[j++];
        }
        return out;
    }
}
