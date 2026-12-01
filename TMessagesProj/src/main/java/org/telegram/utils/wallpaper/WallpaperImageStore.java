package org.telegram.utils.wallpaper;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Disk store of ready to draw wallpaper pictures made from downloaded documents: screen sized photos and thumbnails.
 * Like {@link WallpaperMaskStore} it holds only derived data: a missing file is produced again from its source.
 */
public final class WallpaperImageStore {

    private static volatile File directory;

    private WallpaperImageStore() {

    }

    /** Name of the screen sized picture of a photo wallpaper. */
    public static String photoName(long wallpaperId) {
        return "photo_" + wallpaperId + "_w" + WallpaperMaskStore.screenWidth();
    }

    /** Name of the small preview of a chat theme's wallpaper. */
    public static String thumbName(long themeId) {
        return "thumb_" + themeId;
    }

    public static void setDirectory(File dir) {
        directory = dir;
    }

    private static File getFile(String name) {
        File dir = directory;
        if (dir == null) {
            directory = dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "wallpaper/image");
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, name);
    }

    public static boolean contains(String name) {
        return getFile(name).exists();
    }

    /** Returns null when there is no such picture; an unreadable file is removed. */
    @Nullable
    public static Bitmap load(String name) {
        final File file = getFile(name);
        if (!file.exists()) {
            return null;
        }
        Bitmap bitmap = null;
        try {
            bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (bitmap == null) {
            file.delete();
        }
        return bitmap;
    }

    /** Writes through a temporary file: the picture is either absent or complete. */
    public static boolean save(String name, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) {
            return false;
        }
        final File file = getFile(name);
        final File tmpFile = new File(file.getParentFile(), name + "." + Thread.currentThread().getId() + ".tmp");
        boolean saved = false;
        try {
            try (FileOutputStream stream = new FileOutputStream(tmpFile)) {
                final boolean compressed;
                if (bitmap.hasAlpha()) {
                    compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
                } else {
                    compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream);
                }
                if (!compressed) {
                    return false;
                }
                stream.flush();
                stream.getFD().sync();
            }
            saved = tmpFile.renameTo(file);
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (!saved) {
                tmpFile.delete();
            }
        }
        return saved;
    }
}
