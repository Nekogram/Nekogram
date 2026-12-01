package org.telegram.utils.wallpaper;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.regex.Pattern;

/** File helpers shared by the wallpaper code. */
public final class WallpaperFiles {

    private static final int CLEANUP_VERSION = 1;
    private static final String CLEANUP_KEY = "wallpaperFilesCleanup";

    // pictures the previous storage kept in the files directory: accent patterns, chat theme photos and their thumbnails
    private static final Pattern legacyFile = Pattern.compile("^(.+_\\d+_.+_v\\d+(_debug)?\\.jpg|-?\\d+_-?\\d+\\.jpg|wallpaper_thumb_-?\\d+\\.png)$");

    private static final Object saveLock = new Object();

    private WallpaperFiles() {

    }

    /** Writes to a temporary file and renames it, so that the target file is either absent or complete. */
    public static boolean saveBitmap(Bitmap bitmap, Bitmap.CompressFormat format, int quality, File toFile) {
        if (bitmap == null || toFile == null) {
            return false;
        }
        synchronized (saveLock) {
            final File tmpFile = new File(toFile.getParentFile(), toFile.getName() + ".tmp");
            boolean saved = false;
            try {
                try (FileOutputStream stream = new FileOutputStream(tmpFile)) {
                    if (!bitmap.compress(format, quality, stream)) {
                        return false;
                    }
                    stream.flush();
                    stream.getFD().sync();
                }
                saved = tmpFile.renameTo(toFile);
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

    private static volatile File picturesDirectory;

    /**
     * The directory of pictures that cannot be created again: a photo the user set as a wallpaper
     * and the wallpaper of a custom theme. It is not a cache and is never cleaned by size.
     */
    public static File getPicturesDirectory() {
        File dir = picturesDirectory;
        if (dir == null) {
            dir = new File(ApplicationLoader.getFilesDirFixed(), "wallpaper");
            dir.mkdirs();
            picturesDirectory = dir;
        }
        return dir;
    }

    private static volatile File legacyDirectory;

    /** For tests: the directory of pictures and the directory where older versions kept them. */
    public static void setPicturesDirectory(File dir, File legacyDir) {
        if (dir != null) {
            dir.mkdirs();
        }
        picturesDirectory = dir;
        legacyDirectory = legacyDir;
    }

    /** The file of a wallpaper picture chosen by the user, by the name kept in its settings. */
    public static File userPicture(String name) {
        return picture(TextUtils.isEmpty(name) ? null : name);
    }

    /** The file of the wallpaper of a custom theme, by the wallpaper link written in the theme. */
    public static File themePicture(String link) {
        return picture(TextUtils.isEmpty(link) ? null : Utilities.MD5(link) + ".wp");
    }

    // A picture that an older version left in the files directory is moved on first use.
    private static File picture(String name) {
        final File dir = getPicturesDirectory();
        if (name == null) {
            return new File(dir, ".none");
        }
        final File file = new File(dir, name);
        if (!file.exists()) {
            synchronized (saveLock) {
                final File legacyDir = legacyDirectory;
                final File legacy = new File(legacyDir != null ? legacyDir : ApplicationLoader.getFilesDirFixed(), name);
                if (legacy.isFile() && !file.exists() && !legacy.renameTo(file)) {
                    return legacy;
                }
            }
        }
        return file;
    }

    /** Copies through a temporary file, so that the target file is either absent or complete. */
    public static boolean copy(File fromFile, File toFile) {
        if (fromFile == null || toFile == null) {
            return false;
        }
        if (fromFile.equals(toFile)) {
            return true;
        }
        synchronized (saveLock) {
            final File tmpFile = new File(toFile.getParentFile(), toFile.getName() + ".tmp");
            boolean saved = false;
            try {
                try (FileInputStream source = new FileInputStream(fromFile); FileOutputStream stream = new FileOutputStream(tmpFile)) {
                    stream.getChannel().transferFrom(source.getChannel(), 0, source.getChannel().size());
                    stream.getFD().sync();
                }
                saved = tmpFile.renameTo(toFile);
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

    /** Removes, once, the derived pictures that older versions stored in the files directory. */
    public static void deleteLegacyFiles() {
        final SharedPreferences preferences = MessagesController.getGlobalMainSettings();
        if (preferences.getInt(CLEANUP_KEY, 0) >= CLEANUP_VERSION) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final File dir = ApplicationLoader.getFilesDirFixed();
                final String[] names = dir.list();
                if (names != null) {
                    for (String name : names) {
                        if (legacyFile.matcher(name).matches()) {
                            new File(dir, name).delete();
                        }
                    }
                }
                final File rasterizedDir = new File(dir, "rasterized/wallpaper");
                final File[] rasterized = rasterizedDir.listFiles();
                if (rasterized != null) {
                    for (File file : rasterized) {
                        file.delete();
                    }
                }
                rasterizedDir.delete();
                preferences.edit().putInt(CLEANUP_KEY, CLEANUP_VERSION).apply();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }
}
