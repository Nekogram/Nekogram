package org.telegram.utils.gallery;

/**
 * An album of a {@link GallerySnapshot}: All media, All photos, All videos or one folder (bucket).
 * Items are in {@link GalleryItem#ORDER}; the array is never modified after the snapshot is built.
 */
public final class GalleryAlbum {

    public static final int KIND_ALL_MEDIA = 0;
    public static final int KIND_ALL_PHOTOS = 1;
    public static final int KIND_ALL_VIDEOS = 2;
    /** Photos and videos of one folder. */
    public static final int KIND_BUCKET_MEDIA = 3;
    /** Photos only of one folder. */
    public static final int KIND_BUCKET_PHOTOS = 4;

    public final int kind;
    /** 0 for the All albums. */
    public final int bucketId;
    public final String name;
    /** The item the album was created with, as MediaController picked album covers: the newest photo, or the newest video without photos. */
    public final GalleryItem cover;
    public final GalleryItem[] items;

    public GalleryAlbum(int kind, int bucketId, String name, GalleryItem cover, GalleryItem[] items) {
        this.kind = kind;
        this.bucketId = bucketId;
        this.name = name;
        this.cover = cover;
        this.items = items;
    }

    public boolean videoOnly() {
        return kind == KIND_ALL_VIDEOS;
    }

    /** Same album in another snapshot. */
    public boolean sameAlbum(GalleryAlbum other) {
        return other != null && kind == other.kind && bucketId == other.bucketId;
    }

    public int size() {
        return items.length;
    }
}
