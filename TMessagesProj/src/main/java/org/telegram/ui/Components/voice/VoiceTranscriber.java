package org.telegram.ui.Components.voice;

import android.content.Context;

import org.telegram.messenger.AndroidUtilities;

import java.io.File;

/**
 * Transcript of the recorded voice preview (the "→A" tab, off for now). No recogniser is wired to it: the system's
 * speech service isn't used anywhere in the app, so it gives a clearly marked demo transcript.
 */
public class VoiceTranscriber {

    public static final String DEMO_TEXT = "Running 5 min late — grab us two seats by the window, please!";

    public interface Callback {
        void onPartial(String text);
        void onDone(String text, boolean real);
    }

    private static String cacheKey;
    private static String cacheText;
    private static boolean cacheReal;

    public static String cached(String key) {
        return key != null && key.equals(cacheKey) ? cacheText : null;
    }

    public static String key(String path, long startMs, long endMs) {
        File f = path == null ? null : new File(path);
        return path + "|" + startMs + "|" + endMs + "|" + (f != null ? f.length() : 0);
    }

    private final Context context;
    private final String path;
    private final long startMs, endMs;
    private final String key;
    private Callback callback;
    private volatile boolean cancelled;
    private boolean finished;

    public VoiceTranscriber(Context context, String path, long startMs, long endMs, Callback callback) {
        this.context = context.getApplicationContext();
        this.path = path;
        this.startMs = startMs;
        this.endMs = endMs;
        this.callback = callback;
        this.key = key(path, startMs, endMs);
    }

    public String getKey() {
        return key;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void start() {
        if (key.equals(cacheKey) && cacheText != null) {
            finish(cacheText, cacheReal);
            return;
        }
        finish(DEMO_TEXT, false);
    }

    private void finish(String text, boolean real) {
        AndroidUtilities.runOnUIThread(() -> {
            if (finished || cancelled) return;
            finished = true;
            String t = text == null ? "" : text.trim();
            if (t.length() > 0) {
                t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
            }
            cacheKey = key;
            cacheText = t;
            cacheReal = real;
            if (callback != null) callback.onDone(t, real);
        });
    }

    public void cancel() {
        cancelled = true;
        callback = null;
    }
}
