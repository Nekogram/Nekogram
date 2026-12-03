package org.telegram.utils.gallery;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.os.SystemClock;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.MediaStore;

import androidx.annotation.MainThread;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.annotation.WorkerThread;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.io.File;
import java.util.ArrayList;

/**
 * The single owner of the device gallery: queries MediaStore on its own thread, publishes immutable
 * {@link GallerySnapshot}s on the UI thread. Nothing is queried until someone asks for the gallery;
 * after that MediaStore changes update it incrementally (see {@link GalleryUpdater}).
 */
public final class GalleryStore {

    public interface Listener {
        /**
         * Gallery thread, before the update is posted: work the UI step needs that should not run on the UI thread.
         * The result comes back in {@link #onGalleryUpdate}.
         */
        @WorkerThread
        default Object onPrepare(@Nullable GallerySnapshot previous, GallerySnapshot current) {
            return null;
        }

        /**
         * UI thread. {@code current} may equal {@code previous} when a load was requested with a guid and nothing changed.
         *
         * @param guids non-zero guids of the {@link #load(int)} calls this update answers
         */
        @MainThread
        void onGalleryUpdate(@Nullable GallerySnapshot previous, GallerySnapshot current, Object prepared, int[] guids);
    }

    /**
     * MediaStore notifies per row and in bursts. An incremental update reads only the changed rows: the first
     * change of a burst runs soon, a stream of changes (an import) at most once a second. A full scan (no
     * generations) reads every row, so it still waits until the burst is over.
     */
    private static final long CHANGE_FIRST_DELAY_MS = 300;
    private static final long CHANGE_MIN_INTERVAL_MS = 1000;
    private static final long CHANGE_QUIET_DELAY_MS = 2000;

    private static volatile GalleryStore instance;

    public static GalleryStore getInstance() {
        GalleryStore local = instance;
        if (local == null) {
            synchronized (GalleryStore.class) {
                local = instance;
                if (local == null) {
                    instance = local = new GalleryStore();
                }
            }
        }
        return local;
    }

    /** The store if someone already asked for the gallery, else null: nothing is created. */
    @Nullable
    public static GalleryStore peek() {
        return instance;
    }

    /** What a screen does with an update; static, so it cannot hold the screen strongly. */
    public interface Handler<T> {
        void onGalleryUpdate(T owner, GallerySnapshot current, int[] guids);
    }

    /**
     * A listener that holds its screen weakly, as NotificationCenter weak observers did: a screen that
     * is gone without unregistering is not kept alive by the store, and the listener drops itself.
     */
    public static <T> Listener weakListener(T owner, Handler<T> handler) {
        final java.lang.ref.WeakReference<T> ref = new java.lang.ref.WeakReference<>(owner);
        return new Listener() {
            @Override
            public void onGalleryUpdate(@Nullable GallerySnapshot previous, GallerySnapshot current, Object prepared, int[] guids) {
                final T o = ref.get();
                if (o == null) {
                    getInstance().removeListener(this);
                    return;
                }
                handler.onGalleryUpdate(o, current, guids);
            }
        };
    }

    private final DispatchQueue queue = new DispatchQueue("galleryStore", true, Process.THREAD_PRIORITY_BACKGROUND);
    private final GalleryUpdater updater;
    private final ArrayList<Listener> listeners = new ArrayList<>();

    // UI thread state
    private GallerySnapshot snapshot;
    private boolean requested;
    private boolean running;
    private int pendingMode = -1;
    private final ArrayList<Integer> pendingGuids = new ArrayList<>();
    private boolean changedWhilePaused;
    private boolean observing;
    private final Runnable changeRunnable = this::onChangeDelayed;
    private final GalleryChangeScheduler changeScheduler = new GalleryChangeScheduler(CHANGE_FIRST_DELAY_MS, CHANGE_MIN_INTERVAL_MS, CHANGE_QUIET_DELAY_MS);
    /** Whether the last update could have been incremental: written on the gallery thread. */
    private volatile boolean incrementalUpdates;

    private GalleryStore() {
        String cameraFolder = null;
        try {
            cameraFolder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).getAbsolutePath() + "/Camera/";
        } catch (Exception e) {
            FileLog.e(e);
        }
        updater = new GalleryUpdater(new MediaStoreGallerySource(ApplicationLoader.applicationContext), names(), cameraFolder);
    }

    private static GallerySnapshot.Names names() {
        return new GallerySnapshot.Names(
            LocaleController.getString(R.string.AllMedia),
            LocaleController.getString(R.string.AllPhotos),
            LocaleController.getString(R.string.AllVideos),
            LocaleController.getString(R.string.InternalStorage),
            VOLUME_ROOTS
        );
    }

    /**
     * The roots of the storage volumes, as the app's external files folders show them: the primary volume is the
     * internal storage, another one takes its description (the SD card's string below API 24). Read again after
     * VOLUME_ROOTS_TTL_MS, a volume may be mounted or removed meanwhile.
     */
    private static final GallerySnapshot.VolumeRoots VOLUME_ROOTS = new GallerySnapshot.VolumeRoots() {
        private ArrayList<File> roots;
        private long rootsTime;

        @Override
        public synchronized String rootName(String dir) {
            if ("/sdcard".equals(dir)) {
                return LocaleController.getString(R.string.InternalStorage);
            }
            final long now = SystemClock.elapsedRealtime();
            if (roots == null || now - rootsTime > VOLUME_ROOTS_TTL_MS) {
                roots = AndroidUtilities.getRootDirs();
                rootsTime = now;
            }
            for (int i = 0; i < roots.size(); i++) {
                final File root = roots.get(i);
                if (!dir.equals(root.getAbsolutePath())) {
                    continue;
                }
                if (i == 0) {
                    return LocaleController.getString(R.string.InternalStorage);
                }
                String description = null;
                if (Build.VERSION.SDK_INT >= 24) {
                    description = StorageVolumes.description(root);
                }
                return description != null && !description.isEmpty() ? description : LocaleController.getString(R.string.SdCard);
            }
            return null;
        }
    };
    private static final long VOLUME_ROOTS_TTL_MS = 10_000;

    /** StorageVolume (API 24): only this class names its type. */
    @RequiresApi(24)
    private static final class StorageVolumes {

        @Nullable
        static String description(File root) {
            try {
                final StorageManager manager = (StorageManager) ApplicationLoader.applicationContext.getSystemService(Context.STORAGE_SERVICE);
                final StorageVolume volume = manager != null ? manager.getStorageVolume(root) : null;
                return volume != null ? volume.getDescription(ApplicationLoader.applicationContext) : null;
            } catch (Exception e) {
                FileLog.e(e);
                return null;
            }
        }
    }

    /** The last published snapshot, or null before the first load finished. UI thread. */
    @MainThread
    @Nullable
    public GallerySnapshot snapshot() {
        return snapshot;
    }

    @MainThread
    public boolean isLoading() {
        return running || pendingMode >= 0;
    }

    @MainThread
    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    @MainThread
    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /**
     * Loads the gallery, or brings it up to date. Listeners get an update afterwards; with a non-zero
     * guid they get one even if nothing changed, so a screen waiting for its guid is always answered.
     */
    @MainThread
    public void load(int guid) {
        requested = true;
        startObserving();
        // while the first scan runs, a second request only needs the changes since it
        request(snapshot == null && !running ? GalleryUpdater.MODE_FULL : GalleryUpdater.MODE_UPDATE, guid);
    }

    /** After the app returns from background: observers may have missed changes meanwhile. */
    @MainThread
    public void onResume() {
        if (!requested) {
            return;
        }
        AndroidUtilities.cancelRunOnUIThread(changeRunnable);
        // a change that waited for its update is a known change: without generations a check would compare ids only
        final boolean changed = changedWhilePaused || changeScheduler.isScheduled();
        changeScheduler.cancel();
        changedWhilePaused = false;
        request(changed ? GalleryUpdater.MODE_UPDATE : GalleryUpdater.MODE_CHECK, 0);
    }

    /** Forgets everything and scans again, as after a permission grant. */
    @MainThread
    public void reload(int guid) {
        requested = true;
        startObserving();
        request(GalleryUpdater.MODE_FULL, guid);
    }

    @MainThread
    private void request(int mode, int guid) {
        if (guid != 0 && !pendingGuids.contains(guid)) {
            pendingGuids.add(guid);
        }
        pendingMode = Math.max(pendingMode, mode);
        if (!running) {
            runPending();
        }
    }

    @MainThread
    private void runPending() {
        final int mode = pendingMode;
        if (mode < 0) {
            return;
        }
        pendingMode = -1;
        final int[] guids = new int[pendingGuids.size()];
        for (int i = 0; i < guids.length; i++) {
            guids[i] = pendingGuids.get(i);
        }
        pendingGuids.clear();
        running = true;
        final GallerySnapshot previous = snapshot;
        final Listener[] targets = listeners.toArray(new Listener[0]);
        queue.postRunnable(() -> {
            final long start = SystemClock.elapsedRealtime();
            final long cpuStart = SystemClock.currentThreadTimeMillis();
            GalleryUpdater.Result result = null;
            try {
                updater.setNames(names());
                result = updater.update(mode);
                incrementalUpdates = updater.isIncremental();
            } catch (Throwable e) {
                // a failed or partial query is not the gallery: the previous snapshot stays
                FileLog.e(e);
            }
            final GallerySnapshot updated = result != null ? result.snapshot : updater.snapshot();
            // a failed first load still answers the screens waiting for it, with an empty gallery that is not kept:
            // they stop loading, and the next load scans again
            final GallerySnapshot current = updated != null ? updated : previous == null ? GallerySnapshot.EMPTY : null;
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("gallery: mode " + mode + (result == null ? " no change" : (result.full ? " full" : " incremental") + ", " + result.rowsRead + " rows read, " + current.size() + " items")
                    + " in " + (SystemClock.elapsedRealtime() - start) + " ms, cpu " + (SystemClock.currentThreadTimeMillis() - cpuStart) + " ms");
            }
            final boolean changed = current != null && current != previous;
            final Object[] prepared = new Object[targets.length];
            if (current != null && (changed || guids.length > 0)) {
                for (int i = 0; i < targets.length; i++) {
                    try {
                        prepared[i] = targets[i].onPrepare(previous, current);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                running = false;
                if (current != null && (changed || guids.length > 0)) {
                    if (updated != null) {
                        snapshot = current;
                    }
                    for (int i = 0; i < targets.length; i++) {
                        // a listener removed meanwhile (its screen closed) is not called
                        if (listeners.contains(targets[i])) {
                            targets[i].onGalleryUpdate(previous, current, prepared[i], guids);
                        }
                    }
                    // listeners added while the update ran see the snapshot without a prepare step
                    final Listener[] now = listeners.toArray(new Listener[0]);
                    for (Listener listener : now) {
                        if (indexOf(targets, listener) < 0 && listeners.contains(listener)) {
                            listener.onGalleryUpdate(previous, current, null, guids);
                        }
                    }
                }
                runPending();
            });
        });
    }

    private static int indexOf(Listener[] array, Listener listener) {
        for (int i = 0; i < array.length; i++) {
            if (array[i] == listener) {
                return i;
            }
        }
        return -1;
    }

    @MainThread
    private void startObserving() {
        if (observing) {
            return;
        }
        observing = true;
        final ContentObserver observer = new ContentObserver(null) {
            @Override
            public void onChange(boolean selfChange) {
                AndroidUtilities.runOnUIThread(() -> {
                    final long now = SystemClock.uptimeMillis();
                    final long runAt = changeScheduler.onChange(now, incrementalUpdates);
                    AndroidUtilities.cancelRunOnUIThread(changeRunnable);
                    AndroidUtilities.runOnUIThread(changeRunnable, Math.max(0, runAt - now));
                });
            }
        };
        try {
            ApplicationLoader.applicationContext.getContentResolver().registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer);
            ApplicationLoader.applicationContext.getContentResolver().registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @MainThread
    private void onChangeDelayed() {
        changeScheduler.onRun(SystemClock.uptimeMillis());
        if (ApplicationLoader.mainInterfacePaused) {
            // in background nobody looks at the gallery: onResume() checks it
            changedWhilePaused = true;
            return;
        }
        request(GalleryUpdater.MODE_UPDATE, 0);
    }
}
