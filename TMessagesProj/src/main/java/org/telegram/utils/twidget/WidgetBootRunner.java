package org.telegram.utils.twidget;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/**
 * Development: how long a widget takes to its first frame. Starts `burst` sessions at once, as a chat that opens on
 * several widgets does (through WidgetSandboxResources#IO, the chat's own queue), `count` times, `gapMs` apart, and
 * reports each session's steps from the moment the burst was asked for: the engine's session made, the first frame
 * recorded, the first frame of the loaded widget recorded. `cold`: every burst starts with no engine process.
 *
 * <p>Input: the stress kit's widgets (`stress/manifest.json`, ids that contain `filter`). Output: logcat lines, tag
 * {@value #TAG}.
 */
public final class WidgetBootRunner {
    private static final String TAG = "WidgetBoot";
    private static final long TIMEOUT_MS = 15_000;

    private final Activity activity;
    private final String filter;
    private final int count, gapMs, burst;
    private final boolean cold;
    // The sessions are announced `expectMs` before they start, as a chat that loads its messages announces its widgets
    // (WidgetSandboxSession#expectSession); below 0, not at all.
    private int expectMs = -1;
    // The sessions stay this long after they loaded (a look at the processes with all of them alive).
    private int holdMs;
    private final WidgetConformanceRunner.Progress progress;
    private final Handler main = new Handler(Looper.getMainLooper());

    public WidgetBootRunner(Activity activity, String filter, int count, int gapMs, int burst, boolean cold, WidgetConformanceRunner.Progress progress) {
        this.activity = activity;
        this.filter = TextUtils.isEmpty(filter) ? "dom-static/100" : filter;
        this.count = Math.max(1, count);
        this.gapMs = Math.max(0, gapMs);
        this.burst = Math.max(1, Math.min(8, burst));
        this.cold = cold;
        this.progress = progress;
    }

    public WidgetBootRunner setExpect(int ms) {
        expectMs = ms;
        return this;
    }

    public WidgetBootRunner setHold(int ms) {
        holdMs = ms;
        return this;
    }

    /** Background thread. */
    public void run() {
        try {
            File directory = new File(activity.getExternalFilesDir(null), "stress");
            JSONArray widgets = new JSONObject(WidgetConformanceRunner.read(new File(directory, "manifest.json"))).getJSONArray("widgets");
            ArrayList<String> pages = new ArrayList<>();
            for (int i = 0; i < widgets.length(); i++) {
                JSONObject widget = widgets.getJSONObject(i);
                if (widget.optString("id").contains(filter)) pages.add(WidgetConformanceRunner.read(new File(directory, widget.optString("file"))));
            }
            if (pages.isEmpty()) throw new IllegalStateException("no widget matches " + filter);
            WidgetEngine.limits(null);
            int widthPx = Math.round(390 * AndroidUtilities.density);
            // [position in the burst][step][rep]
            long[][][] times = new long[burst][3][count];
            // Cold: no process waits for a session, each burst starts its own.
            WidgetRemoteEngine.debugNoSpare = cold;
            WidgetRemoteEngine.INSTANCE.debugDrop();
            Thread.sleep(cold ? 700 : 2000);
            line(WidgetRemoteEngine.INSTANCE.debugState());
            for (int rep = 0; rep < count; rep++) {
                if (Thread.interrupted()) throw new InterruptedException();
                if (cold) {
                    WidgetRemoteEngine.INSTANCE.debugDrop();
                    Thread.sleep(700);
                }
                if (expectMs >= 0) {
                    for (int i = 0; i < burst; i++) WidgetSandboxSession.expectSession();
                    Thread.sleep(expectMs);
                }
                WidgetSandboxSession[] sessions = new WidgetSandboxSession[burst];
                for (int i = 0; i < burst; i++) {
                    sessions[i] = new WidgetSandboxSession(activity, pages.get((rep * burst + i) % pages.size()), false, 1);
                    sessions[i].setVisible(true);
                }
                long started = SystemClock.uptimeMillis();
                for (WidgetSandboxSession session : sessions) {
                    WidgetSandboxResources.IO.execute(() -> {
                        try {
                            session.start(widthPx, false);
                        } catch (Exception e) {
                            Log.e(TAG, "start", e);
                        }
                    });
                }
                while (SystemClock.uptimeMillis() - started < TIMEOUT_MS) {
                    boolean done = true;
                    for (WidgetSandboxSession session : sessions) done &= session.bootLoadedAt != 0;
                    if (done) break;
                    Thread.sleep(5);
                }
                StringBuilder line = new StringBuilder("rep " + rep + (cold ? " cold" : ""));
                for (int i = 0; i < burst; i++) {
                    WidgetSandboxSession s = sessions[i];
                    times[i][0][rep] = s.bootCreatedAt == 0 ? -1 : s.bootCreatedAt - started;
                    times[i][1][rep] = s.bootFirstFrameAt == 0 ? -1 : s.bootFirstFrameAt - started;
                    times[i][2][rep] = s.bootLoadedAt == 0 ? -1 : s.bootLoadedAt - started;
                    line.append(" · #").append(i).append(" session ").append(times[i][0][rep]).append(" first ").append(times[i][1][rep])
                            .append(" loaded ").append(times[i][2][rep]);
                }
                line(line.toString());
                if (holdMs > 0) {
                    line(WidgetRemoteEngine.INSTANCE.debugState());
                    Thread.sleep(holdMs);
                }
                main.post(() -> {
                    for (WidgetSandboxSession session : sessions) session.close();
                });
                Thread.sleep(gapMs);
            }
            for (int i = 0; i < burst; i++) {
                line(String.format(Locale.US, "#%d of %d%s · median/max ms · session %s · first frame %s · loaded frame %s", i, burst, cold ? " cold" : "",
                        stat(times[i][0]), stat(times[i][1]), stat(times[i][2])));
            }
            line(WidgetRemoteEngine.INSTANCE.debugState());
            line("done · " + count + " bursts of " + burst + " · " + filter);
        } catch (InterruptedException e) {
            line("interrupted");
        } catch (Exception e) {
            line("error · " + e);
            Log.e(TAG, "boot", e);
        } finally {
            WidgetRemoteEngine.debugNoSpare = false;
        }
    }

    private static String stat(long[] values) {
        long[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2] + "/" + sorted[sorted.length - 1];
    }

    private void line(String text) {
        Log.i(TAG, text);
        main.post(() -> progress.onLine(text));
    }
}
