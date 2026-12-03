package org.telegram.utils.gallery;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.TextUtils;

import androidx.annotation.RequiresApi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Set;
import java.util.TreeSet;

/** {@link GallerySource} over MediaStore Images and Video of the external storage. */
public final class MediaStoreGallerySource implements GallerySource {

    private static final int BY_KEYS_CHUNK = 500;

    private final Context context;
    /** DATE_MODIFIED since API 29, DATE_TAKEN before it, as the gallery always sorted. */
    private final String dateColumn = Build.VERSION.SDK_INT > 28 ? MediaStore.MediaColumns.DATE_MODIFIED : MediaStore.Images.Media.DATE_TAKEN;

    public MediaStoreGallerySource(Context context) {
        this.context = context;
    }

    @Override
    public boolean canRead() {
        if (Build.VERSION.SDK_INT < 23) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public SyncState syncState() {
        if (Build.VERSION.SDK_INT < 30) {
            return null;
        }
        return syncState30();
    }

    @RequiresApi(30)
    private SyncState syncState30() {
        // generation_modified of rows is per volume: with more than one volume the rows of external
        // cannot be compared with one number, so such devices get full scans
        final Set<String> volumes = new TreeSet<>(MediaStore.getExternalVolumeNames(context));
        if (volumes.size() != 1) {
            return null;
        }
        final String volume = volumes.iterator().next();
        final String database = volume + ":" + MediaStore.getVersion(context, volume);
        return new SyncState(database, MediaStore.getGeneration(context, volume));
    }

    @Override
    public Rows queryAll() {
        return query(null, null);
    }

    @Override
    public Rows queryModifiedSince(long generation) {
        return query(MediaStore.MediaColumns.GENERATION_MODIFIED + " > ?", new String[]{Long.toString(generation)});
    }

    @Override
    public long[] queryKeys() {
        final long[] photos = ids(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false);
        final long[] videos = ids(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true);
        final long[] keys = Arrays.copyOf(photos, photos.length + videos.length);
        System.arraycopy(videos, 0, keys, photos.length, videos.length);
        Arrays.sort(keys);
        return keys;
    }

    @Override
    public Rows queryByKeys(long[] keys) {
        final ArrayList<String> photoIds = new ArrayList<>(), videoIds = new ArrayList<>();
        for (long key : keys) {
            ((key >>> 32) != 0 ? videoIds : photoIds).add(Integer.toString((int) key));
        }
        final ArrayList<GalleryItem> photos = new ArrayList<>(), videos = new ArrayList<>();
        final HashMap<Integer, String> names = new HashMap<>();
        for (int from = 0; from < photoIds.size(); from += BY_KEYS_CHUNK) {
            final java.util.List<String> chunk = photoIds.subList(from, Math.min(photoIds.size(), from + BY_KEYS_CHUNK));
            read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, MediaStore.MediaColumns._ID + " IN (" + TextUtils.join(",", chunk) + ")", null, photos, names);
        }
        for (int from = 0; from < videoIds.size(); from += BY_KEYS_CHUNK) {
            final java.util.List<String> chunk = videoIds.subList(from, Math.min(videoIds.size(), from + BY_KEYS_CHUNK));
            read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, MediaStore.MediaColumns._ID + " IN (" + TextUtils.join(",", chunk) + ")", null, videos, names);
        }
        return new Rows(photos.toArray(new GalleryItem[0]), videos.toArray(new GalleryItem[0]), names);
    }

    private Rows query(String selection, String[] args) {
        final ArrayList<GalleryItem> photos = new ArrayList<>(), videos = new ArrayList<>();
        final HashMap<Integer, String> names = new HashMap<>();
        read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, selection, args, photos, names);
        read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, selection, args, videos, names);
        return new Rows(photos.toArray(new GalleryItem[0]), videos.toArray(new GalleryItem[0]), names);
    }

    private void read(Uri uri, boolean video, String selection, String[] args, ArrayList<GalleryItem> out, HashMap<Integer, String> names) {
        final String[] projection = video ? new String[]{
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.BUCKET_ID, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DATA, dateColumn, MediaStore.Video.Media.DURATION,
            MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.SIZE
        } : new String[]{
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.BUCKET_ID, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DATA, dateColumn, MediaStore.Images.Media.ORIENTATION,
            MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.SIZE
        };
        final ContentResolver resolver = context.getContentResolver();
        // nearly in gallery order (ties aside), so the sort after the query has little to do; a second
        // sort column here would make MediaProvider sort without its date index
        final String order = dateColumn + " DESC";
        try (Cursor cursor = resolver.query(uri, projection, selection, args, order)) {
            if (cursor == null) {
                throw new IllegalStateException("MediaStore returned no cursor for " + uri);
            }
            out.ensureCapacity(out.size() + cursor.getCount());
            while (cursor.moveToNext()) {
                final String path = cursor.getString(3);
                if (TextUtils.isEmpty(path)) {
                    continue;
                }
                final int bucketId = cursor.getInt(1);
                if (!names.containsKey(bucketId)) {
                    names.put(bucketId, cursor.getString(2));
                }
                final int id = cursor.getInt(0);
                final long date = cursor.getLong(4);
                // the old scan never read the rotation of videos: thumbnails and the viewer handle it themselves
                final int orientation = video ? 0 : cursor.getInt(5);
                final int duration = video ? (int) (cursor.getLong(5) / 1000) : 0;
                out.add(new GalleryItem(id, bucketId, video, date, path, orientation, duration, cursor.getInt(6), cursor.getInt(7), cursor.getLong(8)));
            }
        }
    }

    private long[] ids(Uri uri, boolean video) {
        // the same rows queryAll returns: it skips rows without a path
        final String hasPath = MediaStore.MediaColumns.DATA + " IS NOT NULL AND " + MediaStore.MediaColumns.DATA + " != ''";
        try (Cursor cursor = context.getContentResolver().query(uri, new String[]{MediaStore.MediaColumns._ID}, hasPath, null, null)) {
            if (cursor == null) {
                throw new IllegalStateException("MediaStore returned no cursor for " + uri);
            }
            final long[] keys = new long[cursor.getCount()];
            int count = 0;
            while (cursor.moveToNext() && count < keys.length) {
                keys[count++] = GalleryItem.key(cursor.getInt(0), video);
            }
            return count == keys.length ? keys : Arrays.copyOf(keys, count);
        }
    }
}
