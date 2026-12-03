package org.telegram.messenger;

import androidx.annotation.MainThread;
import androidx.annotation.Nullable;

import org.telegram.utils.gallery.GalleryAlbum;
import org.telegram.utils.gallery.GallerySnapshot;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * The gallery albums of one screen as {@link MediaController.AlbumEntry} views over a {@link GallerySnapshot},
 * with the screen's own {@link GalleryPhotoPool}: entries exist only for photos the screen touched and stay
 * the same objects while the screen lives. An album the snapshot did not change keeps its view. UI thread only.
 */
@MainThread
public final class GalleryAlbums {

    public final GalleryPhotoPool pool = new GalleryPhotoPool();

    private GallerySnapshot snapshot;
    private IdentityHashMap<GalleryAlbum, MediaController.AlbumEntry> views = new IdentityHashMap<>();

    /** Albums in the order screens always got them (see {@link GallerySnapshot#mediaAlbums}); new lists on every change. */
    public ArrayList<MediaController.AlbumEntry> mediaAlbums = new ArrayList<>();
    public ArrayList<MediaController.AlbumEntry> photoAlbums = new ArrayList<>();
    public MediaController.AlbumEntry allMedia, allPhotos, allVideos;

    @Nullable
    public GallerySnapshot snapshot() {
        return snapshot;
    }

    public boolean isLoaded() {
        return snapshot != null;
    }

    /**
     * Takes a newer snapshot. Entries of rows that are gone are dropped unless {@code keep} holds them.
     *
     * @return false when it is the snapshot already shown
     */
    public boolean update(@Nullable GallerySnapshot current, GalleryPhotoPool.Keep keep) {
        if (current == null || current == snapshot) {
            return false;
        }
        snapshot = current;
        pool.sync(current, keep);
        final IdentityHashMap<GalleryAlbum, MediaController.AlbumEntry> newViews = new IdentityHashMap<>();
        mediaAlbums = views(current.mediaAlbums, newViews);
        photoAlbums = views(current.photoAlbums, newViews);
        views = newViews;
        allMedia = current.allMedia != null ? newViews.get(current.allMedia) : null;
        allPhotos = current.allPhotos != null ? newViews.get(current.allPhotos) : null;
        allVideos = current.allVideos != null ? newViews.get(current.allVideos) : null;
        return true;
    }

    private ArrayList<MediaController.AlbumEntry> views(List<GalleryAlbum> albums, IdentityHashMap<GalleryAlbum, MediaController.AlbumEntry> newViews) {
        final ArrayList<MediaController.AlbumEntry> result = new ArrayList<>(albums.size());
        for (int i = 0; i < albums.size(); i++) {
            final GalleryAlbum album = albums.get(i);
            MediaController.AlbumEntry view = views.get(album);
            if (view == null) {
                view = new MediaController.AlbumEntry(album, pool);
            }
            newViews.put(album, view);
            result.add(view);
        }
        return result;
    }

    /** The same album among {@link #mediaAlbums} (by folder and kind), or null if it is gone. */
    @Nullable
    public MediaController.AlbumEntry findMedia(@Nullable MediaController.AlbumEntry album) {
        return find(mediaAlbums, album);
    }

    /** The same album among {@link #photoAlbums}, or null if it is gone. */
    @Nullable
    public MediaController.AlbumEntry findPhoto(@Nullable MediaController.AlbumEntry album) {
        return find(photoAlbums, album);
    }

    private static MediaController.AlbumEntry find(List<MediaController.AlbumEntry> list, MediaController.AlbumEntry album) {
        if (album == null) {
            return null;
        }
        for (int i = 0; i < list.size(); i++) {
            final MediaController.AlbumEntry entry = list.get(i);
            if (entry == album || entry.bucketId == album.bucketId && entry.videoOnly == album.videoOnly) {
                return entry;
            }
        }
        return null;
    }
}
