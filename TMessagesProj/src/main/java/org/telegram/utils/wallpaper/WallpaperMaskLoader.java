package org.telegram.utils.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Gets a screen sized pattern mask on demand: from {@link WallpaperMaskStore}, or by resolving the pattern by its slug,
 * downloading the SVG and rasterizing it. Requests for the same pattern share one job. Callbacks run on the UI thread.
 */
public final class WallpaperMaskLoader implements NotificationCenter.NotificationCenterDelegate {

    private static final DispatchQueue queue = new DispatchQueue("wallpaperMaskQueue");
    private static final WallpaperMaskLoader[] instances = new WallpaperMaskLoader[32];
    private static final String REJECTED_PREFIX = "rejected_";
    private static final long REJECTED_TIMEOUT = 24 * 60 * 60 * 1000L;
    private static final long RETRY_TIMEOUT = 60 * 1000L;

    private static class Job {
        final WallpaperMaskStore.Key key;
        final String slug;
        // set when the pattern can be requested from the server by its slug
        String wallpaperSlug;
        final ArrayList<Utilities.Callback<WallpaperBitmapHolder>> callbacks = new ArrayList<>();
        TLRPC.Document document;
        Object parentObject;
        boolean requestedBySlug;

        Job(WallpaperMaskStore.Key key, String slug) {
            this.key = key;
            this.slug = slug;
        }
    }

    private final int account;
    private final HashMap<String, Job> jobs = new HashMap<>();
    private final HashMap<String, Job> downloads = new HashMap<>();
    private final HashMap<String, Long> failedAt = new HashMap<>();

    private WallpaperMaskLoader(int account) {
        this.account = account;
    }

    private static WallpaperMaskLoader getInstance(int account) {
        WallpaperMaskLoader instance = instances[account];
        if (instance == null) {
            instance = instances[account] = new WallpaperMaskLoader(account);
        }
        return instance;
    }

    /** Pattern name used as the store key for a server wallpaper. */
    public static String getPatternName(TLGen_WallPaper wallPaper) {
        if (!TextUtils.isEmpty(wallPaper.slug)) {
            return wallPaper.slug;
        }
        return "id" + wallPaper.id;
    }

    public static void load(int account, TLGen_WallPaper wallPaper, Utilities.Callback<WallpaperBitmapHolder> callback) {
        final String name = getPatternName(wallPaper);
        final boolean hasSlug = !TextUtils.isEmpty(wallPaper.slug);
        AndroidUtilities.runOnUIThread(() -> getInstance(account).loadInternal(name, hasSlug, wallPaper.document, wallPaper, callback));
    }

    /**
     * @param document the pattern SVG document if it is already known, otherwise it is requested by the slug
     * @param callback receives the mask, or null if the pattern could not be loaded
     */
    public static void load(int account, String slug, @Nullable TLRPC.Document document, @Nullable Object parentObject, @Nullable Utilities.Callback<WallpaperBitmapHolder> callback) {
        AndroidUtilities.runOnUIThread(() -> getInstance(account).loadInternal(slug, true, document, parentObject, callback));
    }

    private void loadInternal(String slug, boolean hasSlug, TLRPC.Document document, Object parentObject, Utilities.Callback<WallpaperBitmapHolder> callback) {
        final WallpaperMaskStore.Key key = WallpaperMaskStore.Key.of(slug);
        final String name = key.fileName();
        final Long failed = failedAt.get(name);
        if (failed != null && SystemClock.elapsedRealtime() - failed < RETRY_TIMEOUT) {
            if (callback != null) {
                callback.run(null);
            }
            return;
        }
        Job job = jobs.get(name);
        if (job != null) {
            if (callback != null) {
                job.callbacks.add(callback);
            }
            return;
        }
        job = new Job(key, slug);
        job.wallpaperSlug = hasSlug ? slug : null;
        job.document = document;
        job.parentObject = parentObject;
        if (callback != null) {
            job.callbacks.add(callback);
        }
        jobs.put(name, job);

        final Job finalJob = job;
        queue.postRunnable(() -> {
            final WallpaperBitmapHolder holder = WallpaperMaskStore.isBundled(slug) ? WallpaperMaskStore.loadBundled() : WallpaperMaskStore.load(key);
            AndroidUtilities.runOnUIThread(() -> {
                if (holder != null) {
                    finish(finalJob, holder);
                } else if (finalJob.document != null) {
                    loadDocument(finalJob);
                } else {
                    requestWallpaper(finalJob);
                }
            });
        });
    }

    private void requestWallpaper(Job job) {
        if (job.requestedBySlug || !job.slug.equals(job.wallpaperSlug) || isRejected(job.slug)) {
            finish(job, null);
            return;
        }
        job.requestedBySlug = true;
        final TLMethod_account_getWallPaper req = new TLMethod_account_getWallPaper();
        final TLGen_InputWallPaper_inputWallPaperSlug inputWallPaper = new TLGen_InputWallPaper_inputWallPaperSlug();
        inputWallPaper.slug = job.slug;
        req.wallpaper = inputWallPaper;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLGen_WallPaper_wallPaper && ((TLGen_WallPaper_wallPaper) response).document != null) {
                final TLGen_WallPaper_wallPaper wallPaper = (TLGen_WallPaper_wallPaper) response;
                job.document = wallPaper.document;
                job.parentObject = wallPaper;
                loadDocument(job);
            } else {
                if (error != null) {
                    setRejected(job.slug);
                }
                finish(job, null);
            }
        }));
    }

    private void loadDocument(Job job) {
        final File file = FileLoader.getInstance(account).getPathToAttach(job.document, true);
        if (file.exists()) {
            rasterize(job, file);
            return;
        }
        final String fileName = FileLoader.getAttachFileName(job.document);
        if (downloads.isEmpty()) {
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.fileLoadFailed);
        }
        downloads.put(fileName, job);
        FileLoader.getInstance(account).loadFile(ImageLocation.getForDocument(job.document), job.parentObject != null ? job.parentObject : "wallpaper", null, FileLoader.PRIORITY_NORMAL, 1);
    }

    private void rasterize(Job job, File file) {
        queue.postRunnable(() -> {
            final WallpaperBitmapHolder holder = WallpaperMaskStore.loadOrCreate(job.key, () -> new FileInputStream(file));
            AndroidUtilities.runOnUIThread(() -> finish(job, holder));
        });
    }

    // A pattern the server does not know is not asked for again for a while: otherwise every launch would repeat the request.
    private boolean isRejected(String slug) {
        final long time = getPreferences().getLong(REJECTED_PREFIX + slug, 0);
        return time != 0 && Math.abs(System.currentTimeMillis() - time) < REJECTED_TIMEOUT;
    }

    private void setRejected(String slug) {
        getPreferences().edit().putLong(REJECTED_PREFIX + slug, System.currentTimeMillis()).apply();
    }

    private SharedPreferences getPreferences() {
        final boolean test = ConnectionsManager.getInstance(account).isTestBackend();
        return ApplicationLoader.applicationContext.getSharedPreferences(test ? "wallpaper_patterns_test" : "wallpaper_patterns", Context.MODE_PRIVATE);
    }

    private void finish(Job job, WallpaperBitmapHolder holder) {
        final String name = job.key.fileName();
        if (holder == null) {
            failedAt.put(name, SystemClock.elapsedRealtime());
        } else {
            failedAt.remove(name);
        }
        jobs.remove(name);
        for (int a = 0, N = job.callbacks.size(); a < N; a++) {
            job.callbacks.get(a).run(holder);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.fileLoaded && id != NotificationCenter.fileLoadFailed) {
            return;
        }
        final Job job = downloads.remove((String) args[0]);
        if (job == null) {
            return;
        }
        if (downloads.isEmpty()) {
            NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.fileLoaded);
            NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.fileLoadFailed);
        }
        if (id == NotificationCenter.fileLoaded) {
            rasterize(job, FileLoader.getInstance(account).getPathToAttach(job.document, true));
        } else {
            // the document we were given may be stale: ask the server for the pattern again
            requestWallpaper(job);
        }
    }
}
