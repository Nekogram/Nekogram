package org.telegram.utils.roundvideo;

import androidx.annotation.UiThread;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/** Video track timescales and durations of documents, read once from their files in the background. */
public final class RoundVideoTimebase {

    private static final HashMap<Long, long[]> known = new HashMap<>();
    private static final HashSet<Long> pending = new HashSet<>();
    /** Callers waiting for a document; they stay through a failed read until one succeeds. */
    private static final HashMap<Long, ArrayList<Runnable>> waiting = new HashMap<>();

    private RoundVideoTimebase() {
    }

    /** The timescale, or 0 while it is unknown. */
    @UiThread
    public static int get(long documentId) {
        final long[] track = known.get(documentId);
        return track != null ? (int) track[0] : 0;
    }

    /** Duration of the video track in milliseconds, or 0 while it is unknown. */
    @UiThread
    public static long getDurationMs(long documentId) {
        final long[] track = known.get(documentId);
        return track != null ? track[1] : 0;
    }

    /**
     * Reads the timescale from {@code file} unless it is known or being read; {@code onReady} runs on
     * the UI thread once it is, also when another caller's read finds it. A file without its moov yet
     * can be requested again later.
     */
    @UiThread
    public static void request(long documentId, File file, Runnable onReady) {
        if (known.containsKey(documentId)) {
            return;
        }
        if (onReady != null) {
            ArrayList<Runnable> list = waiting.get(documentId);
            if (list == null) {
                waiting.put(documentId, list = new ArrayList<>());
            }
            if (!list.contains(onReady)) {
                list.add(onReady);
            }
        }
        if (file == null || !pending.add(documentId)) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final long[] track = Mp4Timescale.readTrack(file);
            AndroidUtilities.runOnUIThread(() -> {
                pending.remove(documentId);
                if (track != null) {
                    known.put(documentId, track);
                    final ArrayList<Runnable> list = waiting.remove(documentId);
                    if (list != null) {
                        for (Runnable runnable : list) {
                            runnable.run();
                        }
                    }
                }
            });
        });
    }
}
