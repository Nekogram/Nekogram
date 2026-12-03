package org.telegram.utils.gallery;

import java.util.Comparator;

/**
 * One MediaStore row of the device gallery. Immutable: a change of the row in MediaStore
 * produces a new item, so snapshots can share items safely between threads and versions.
 */
public final class GalleryItem {

    /** Gallery order: newest first, ties by the larger id first. Every album keeps this order. */
    public static final Comparator<GalleryItem> ORDER = GalleryItem::compareOrder;

    public final int id;
    public final int bucketId;
    public final boolean video;
    /** DATE_MODIFIED (seconds) on API 29+, DATE_TAKEN (milliseconds) below, as MediaController always used. */
    public final long date;
    public final String path;
    public final int orientation;
    /** Seconds, videos only. */
    public final int duration;
    public final int width;
    public final int height;
    public final long size;

    public GalleryItem(int id, int bucketId, boolean video, long date, String path, int orientation, int duration, int width, int height, long size) {
        this.id = id;
        this.bucketId = bucketId;
        this.video = video;
        this.date = date;
        this.path = path;
        this.orientation = orientation;
        this.duration = duration;
        this.width = width;
        this.height = height;
        this.size = size;
    }

    public static int compareOrder(GalleryItem a, GalleryItem b) {
        if (a.date != b.date) {
            return a.date > b.date ? -1 : 1;
        }
        if (a.video != b.video) {
            // photos and videos come from separate tables and their ids may coincide
            return a.video ? 1 : -1;
        }
        return Integer.compare(b.id, a.id);
    }

    /** Same row: photos and videos are different tables, so the id alone is not a key. */
    public boolean sameRow(GalleryItem other) {
        return id == other.id && video == other.video;
    }

    public boolean sameContent(GalleryItem other) {
        return id == other.id && video == other.video && bucketId == other.bucketId && date == other.date
            && orientation == other.orientation && duration == other.duration
            && width == other.width && height == other.height && size == other.size
            && (path == null ? other.path == null : path.equals(other.path));
    }

    /** Key of the row across both tables: videos get the high bit set. */
    public long key() {
        return key(id, video);
    }

    public static long key(int id, boolean video) {
        return (video ? 1L << 32 : 0L) | (id & 0xFFFFFFFFL);
    }

    @Override
    public String toString() {
        return (video ? "v" : "p") + id + "@" + date;
    }
}
