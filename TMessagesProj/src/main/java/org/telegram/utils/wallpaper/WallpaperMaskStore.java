package org.telegram.utils.wallpaper;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.utils.file.pgm.PGMImage;
import org.telegram.tgnet.SerializedData;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Disk store of rasterized wallpaper pattern masks (ALPHA_8 bitmap + gift slots).
 * A mask depends only on the pattern and the raster width (the SVG is scaled to the width, the height follows from its aspect ratio),
 * so one file serves every theme, accent and chat using that pattern.
 * Everything here is derived data: a missing or unreadable file is simply rasterized again.
 */
public final class WallpaperMaskStore {

    private static final int VERSION = 1;
    private static final int MAX_WIDTH = 1440;
    // The pattern of the default wallpaper is bundled with the app; many built-in accents refer to it by this slug.
    private static final String BUNDLED_PATTERN_SLUG = "fqv01SQemVIBAAAApND8LDRUhRU";
    private static final String BUNDLED_PATTERN_NAME = "r-default_pattern";
    private static final String POSITIONS_COMMENT = "patterns = ";
    private static final SvgHelper.ScaleMode SCALE_MODE = SvgHelper.ScaleMode.ByWidth;

    public interface Source {
        /** Opens the pattern SVG, or returns null when it is not available locally. */
        @Nullable
        InputStream open() throws Exception;
    }

    public static final class Key {
        public final String pattern;
        public final int width;

        private Key(String pattern, int width) {
            this.pattern = pattern;
            this.width = width;
        }

        /** Mask of a server pattern at the width used for full screen wallpapers. */
        public static Key of(String slug) {
            return of(slug, screenWidth());
        }

        public static Key of(String slug, int width) {
            if (BUNDLED_PATTERN_SLUG.equals(slug)) {
                return new Key(BUNDLED_PATTERN_NAME, width);
            }
            return new Key("s-" + sanitize(slug), width);
        }

        /** Mask of the pattern bundled with the app. */
        public static Key ofBundled() {
            return new Key(BUNDLED_PATTERN_NAME, screenWidth());
        }

        String fileName() {
            return pattern + "_w" + width + "_v" + VERSION + ".pgm.gz";
        }

        private static String sanitize(String value) {
            final StringBuilder builder = new StringBuilder(value.length());
            for (int a = 0, N = value.length(); a < N; a++) {
                final char c = value.charAt(a);
                final boolean allowed = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '_';
                builder.append(allowed ? c : '.');
            }
            return builder.toString();
        }
    }

    private static final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private static volatile File directory;

    private WallpaperMaskStore() {

    }

    /** Width of a full screen mask: the narrow side of the display, but no more than {@link #MAX_WIDTH}. */
    public static int screenWidth() {
        return Math.min(MAX_WIDTH, Math.min(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y));
    }

    public static void setDirectory(File dir) {
        directory = dir;
    }

    private static File getDirectory() {
        File dir = directory;
        if (dir == null) {
            dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "wallpaper/mask");
            directory = dir;
            WallpaperFiles.deleteLegacyFiles();
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static File getFile(Key key) {
        return new File(getDirectory(), key.fileName());
    }

    private static Object getLock(Key key) {
        final String name = key.fileName();
        Object lock = locks.get(name);
        if (lock == null) {
            final Object newLock = new Object();
            lock = locks.putIfAbsent(name, newLock);
            if (lock == null) {
                lock = newLock;
            }
        }
        return lock;
    }

    public static boolean contains(Key key) {
        return getFile(key).exists();
    }

    public static boolean isBundled(String slug) {
        return BUNDLED_PATTERN_SLUG.equals(slug);
    }

    /** Mask of the bundled pattern: read from disk or rasterized from the app's resources. */
    @Nullable
    public static WallpaperBitmapHolder loadBundled() {
        return loadOrCreate(Key.ofBundled(), () -> ApplicationLoader.applicationContext.getResources().openRawResource(R.raw.default_pattern));
    }

    /** Screen sized mask of a pattern if it can be had without the network: from disk, or from resources for the bundled one. */
    @Nullable
    public static WallpaperBitmapHolder loadLocal(String slug) {
        return isBundled(slug) ? loadBundled() : load(Key.of(slug));
    }

    /** Reads the mask from disk. Returns null when there is none; an unreadable file is removed. */
    @Nullable
    public static WallpaperBitmapHolder load(Key key) {
        synchronized (getLock(key)) {
            return read(getFile(key));
        }
    }

    /**
     * Reads the mask from disk or rasterizes it from the source and stores it.
     * Blocks the calling thread; concurrent calls for the same key produce the mask once.
     */
    @Nullable
    public static WallpaperBitmapHolder loadOrCreate(Key key, Source source) {
        synchronized (getLock(key)) {
            final File file = getFile(key);
            WallpaperBitmapHolder holder = read(file);
            if (holder != null) {
                return holder;
            }
            holder = rasterize(key, source);
            if (holder != null) {
                write(file, holder);
            }
            return holder;
        }
    }

    @Nullable
    private static WallpaperBitmapHolder rasterize(Key key, Source source) {
        if (source == null) {
            return null;
        }
        try (InputStream sourceStream = source.open()) {
            if (sourceStream == null) {
                return null;
            }
            final BufferedInputStream stream = new BufferedInputStream(sourceStream, 64 * 1024);
            if (isRasterImage(stream)) {
                final Bitmap bitmap = decodeMask(stream, key.width);
                return bitmap != null ? new WallpaperBitmapHolder(bitmap, WallpaperBitmapHolder.MODE_PATTERN, null) : null;
            }
            final SvgHelper.SvgResult result = SvgHelper.getMask(stream, key.width, key.width, SCALE_MODE);
            final Bitmap bitmap = result != null ? result.getBitmap() : null;
            if (bitmap == null) {
                return null;
            }
            return new WallpaperBitmapHolder(bitmap, WallpaperBitmapHolder.MODE_PATTERN, result.getGiftPatternPositions());
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    // Old patterns are PNG pictures rather than SVG.
    private static boolean isRasterImage(BufferedInputStream stream) throws IOException {
        final byte[] header = new byte[4];
        stream.mark(header.length);
        final int read = stream.read(header);
        stream.reset();
        if (read < header.length) {
            return false;
        }
        final boolean png = header[0] == (byte) 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G';
        final boolean jpeg = header[0] == (byte) 0xff && header[1] == (byte) 0xd8;
        return png || jpeg;
    }

    @Nullable
    private static Bitmap decodeMask(InputStream stream, int width) {
        Bitmap bitmap = BitmapFactory.decodeStream(stream);
        if (bitmap == null) {
            return null;
        }
        if (bitmap.getWidth() != width) {
            final int height = Math.max(1, Math.round(bitmap.getHeight() * (width / (float) bitmap.getWidth())));
            final Bitmap scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true);
            if (scaledBitmap != bitmap) {
                bitmap.recycle();
                bitmap = scaledBitmap;
            }
        }
        final Bitmap alphaBitmap = bitmap.extractAlpha();
        bitmap.recycle();
        return alphaBitmap;
    }

    @Nullable
    private static WallpaperBitmapHolder read(File file) {
        if (!file.exists()) {
            return null;
        }
        Bitmap bitmap = null;
        List<WallpaperGiftPatternPosition> positions = null;
        try (
            InputStream fileStream = new FileInputStream(file);
            InputStream gzipStream = new GZIPInputStream(fileStream, 64 * 1024)
        ) {
            final ArrayList<String> comments = new ArrayList<>(1);
            bitmap = PGMImage.read(gzipStream, comments);
            // reaching the end of the stream makes gzip verify its checksum
            while (gzipStream.read() != -1) {

            }
            for (int a = 0, N = comments.size(); a < N; a++) {
                final String comment = comments.get(a);
                if (comment.startsWith(POSITIONS_COMMENT)) {
                    positions = deserializePositions(comment.substring(POSITIONS_COMMENT.length()));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
            if (bitmap != null) {
                bitmap.recycle();
                bitmap = null;
            }
            file.delete();
        }
        if (bitmap == null) {
            return null;
        }
        return new WallpaperBitmapHolder(bitmap, WallpaperBitmapHolder.MODE_PATTERN, positions);
    }

    private static boolean write(File file, WallpaperBitmapHolder holder) {
        final File tmpFile = new File(file.getParentFile(), file.getName() + ".tmp");
        boolean saved = false;
        Bitmap alphaBitmap = null;
        try {
            final Bitmap bitmap;
            if (holder.bitmap.getConfig() == Bitmap.Config.ALPHA_8) {
                bitmap = holder.bitmap;
            } else {
                bitmap = alphaBitmap = holder.bitmap.extractAlpha();
            }
            List<String> comments = null;
            if (holder.giftPatternPositions != null && !holder.giftPatternPositions.isEmpty()) {
                comments = Collections.singletonList(POSITIONS_COMMENT + serializePositions(holder.giftPatternPositions));
            }
            try (FileOutputStream fileStream = new FileOutputStream(tmpFile)) {
                final GZIPOutputStream gzipStream = new GZIPOutputStream(new BufferedOutputStream(fileStream, 64 * 1024));
                PGMImage.write(bitmap, gzipStream, comments);
                gzipStream.finish();
                gzipStream.flush();
                fileStream.getFD().sync();
            }
            saved = tmpFile.renameTo(file);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (alphaBitmap != null) {
                alphaBitmap.recycle();
            }
            if (!saved) {
                tmpFile.delete();
            }
        }
        return saved;
    }

    private static String serializePositions(List<WallpaperGiftPatternPosition> positions) {
        final SerializedData data = new SerializedData(WallpaperGiftPatternPosition.SERIALIZED_BUFFER_SIZE * positions.size());
        for (int a = 0, N = positions.size(); a < N; a++) {
            positions.get(a).serialize(data);
        }
        final String result = Utilities.bytesToHex(data.toByteArray());
        data.cleanup();
        return result;
    }

    private static List<WallpaperGiftPatternPosition> deserializePositions(String hex) {
        final byte[] buffer = Utilities.hexToBytes(hex);
        final int count = buffer.length / WallpaperGiftPatternPosition.SERIALIZED_BUFFER_SIZE;
        final SerializedData data = new SerializedData(buffer);
        final ArrayList<WallpaperGiftPatternPosition> positions = new ArrayList<>(count);
        for (int a = 0; a < count; a++) {
            positions.add(WallpaperGiftPatternPosition.deserialize(data));
        }
        data.cleanup();
        return positions;
    }
}
