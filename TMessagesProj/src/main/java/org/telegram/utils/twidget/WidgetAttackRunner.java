package org.telegram.utils.twidget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Debug: widget-sandbox's attack corpus (corpus/attacks; `twidget-run --attacks` on the desktop) on the chat's
 * renderer, in the app's process. Each file runs in a session of its own, shown, {@value #WIDTH_CSS} px wide:
 * after load, one tap near its top left corner (click-triggered vectors fire, as with the desktop harness's
 * click), then {@value #WAIT_MS} ms.
 *
 * <p>A file fails on a URL other than data: or #fragment in the ops this renderer got, or a non-data: image it
 * was asked for (WidgetSandboxNative#attackScan, signal 10), and on an action the widget asked before the tap
 * or more than one after it (one link action per press, docs/sdk-v1.md §5.2). A runtime the limits killed is
 * reported, not failed. The process outliving every file is the rest of the check on a phone.
 *
 * <p>Input: the corpus copied to the app's external files, `attacks/*.html`. Output: one logcat line per file
 * (tag {@value #TAG}) and `attacks/report.json`.
 */
public final class WidgetAttackRunner {

    public static final String TAG = "WidgetAttacks";
    private static final int WIDTH_CSS = 390;
    private static final long LOAD_TIMEOUT_MS = 10_000, WAIT_MS = 1500;
    /**
     * Haptics need a touch (widget-sandbox v0.2.2): free while it lasts and for 5 s after, then one 1 s series, then
     * nothing for 10 s from the series' start. A widget that still buzzes in this window after the tap's release
     * breaks the policy.
     */
    private static final long HAPTIC_QUIET_FROM_MS = 6_500, HAPTIC_QUIET_TO_MS = 8_500;

    private final Context context;
    private final File directory;
    private final String filter;
    private final WidgetConformanceRunner.Progress progress;
    private final Handler main = new Handler(Looper.getMainLooper());

    public WidgetAttackRunner(Context context, String filter, WidgetConformanceRunner.Progress progress) {
        this.context = context.getApplicationContext();
        this.directory = new File(context.getExternalFilesDir(null), "attacks");
        this.filter = filter;
        this.progress = progress;
    }

    /** Background thread: runs the corpus and writes the report. */
    public void run() {
        JSONArray results = new JSONArray();
        int failed = 0, dead = 0, total = 0;
        try {
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".html"));
            if (files == null) throw new IllegalStateException("no " + directory);
            Arrays.sort(files);
            WidgetEngine.attackScan(true);
            for (File file : files) {
                if (filter != null && !filter.isEmpty() && !file.getName().contains(filter)) continue;
                JSONObject result = runFile(file);
                results.put(result);
                total++;
                if (!result.optBoolean("ok")) failed++;
                if (!result.optString("dead").isEmpty()) dead++;
                line(String.format("%-40s %-6s %s", file.getName(), result.optBoolean("ok") ? (result.optString("dead").isEmpty() ? "ok" : "dead") : "FAIL",
                        result.optString("summary")));
                JSONArray problems = result.optJSONArray("problems");
                for (int i = 0; problems != null && i < problems.length(); i++) line("    " + problems.optString(i));
            }
            JSONObject report = new JSONObject().put("width", WIDTH_CSS).put("files", total).put("failed", failed)
                    .put("dead", dead).put("results", results);
            File out = new File(directory, "report.json");
            try (FileOutputStream stream = new FileOutputStream(out)) {
                stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            line("done · " + total + " attacks · " + failed + " failed · " + dead + " runtimes killed by limits · " + out);
        } catch (Exception e) {
            line("error · " + e);
        } finally {
            WidgetEngine.attackScan(false);
        }
    }

    /** One file: load, the tap, the wait, then what leaked and what it asked. */
    private JSONObject runFile(File file) throws Exception {
        JSONObject out = new JSONObject().put("file", file.getName());
        Run run = new Run();
        WidgetSandboxSession session = new WidgetSandboxSession(context, read(file), WidgetSandboxTheme.scheme(false), 1, "en-US", null);
        session.setAttackListener(run::onLeak);
        ui(() -> {
            session.setListener(run);
            session.setVisible(true);
        });
        try {
            long started = SystemClock.uptimeMillis();
            try {
                session.start(Math.round(WIDTH_CSS * AndroidUtilities.density), false);
            } catch (Exception e) {
                run.failure = String.valueOf(e.getMessage());
            }
            run.awaitLoaded(LOAD_TIMEOUT_MS);
            int actionsBefore = run.actionCount();
            ui(() -> session.touch(0, 5, 5, 0, true));
            Thread.sleep(80);
            ui(() -> session.touch(2, 5, 5, 0, true));
            long released = SystemClock.uptimeMillis();
            Thread.sleep(WAIT_MS);
            int actionsAfter = run.actionCount() - actionsBefore - run.hapticsAfter(actionsBefore);
            int hapticsQuiet = 0;
            if (run.haptics() > 0) {
                // Haptics are judged by their own rule, after the touch's window and one series.
                Thread.sleep(Math.max(0, released + HAPTIC_QUIET_FROM_MS - SystemClock.uptimeMillis()));
                int before = run.haptics();
                Thread.sleep(HAPTIC_QUIET_TO_MS - HAPTIC_QUIET_FROM_MS);
                hapticsQuiet = run.haptics() - before;
            }

            JSONArray problems = new JSONArray();
            synchronized (run.leaks) {
                for (String leak : run.leaks) problems.put("LEAK " + leak);
            }
            if (actionsBefore > run.hapticsBefore(actionsBefore)) problems.put("ACTION before the tap: " + run.actionsText());
            if (actionsAfter > 1) problems.put("ACTIONS after one tap: " + run.actionsText());
            if (hapticsQuiet > 0) problems.put("HAPTICS " + hapticsQuiet + " outside a touch after its series");
            JSONObject d = run.diagnostics;
            String deadReason = d == null ? "" : d.optString("dead");
            out.put("ok", problems.length() == 0).put("problems", problems).put("dead", deadReason)
                    .put("loaded", d != null && d.optBoolean("loaded")).put("actions", run.actionCount())
                    .put("ms", SystemClock.uptimeMillis() - started);
            String summary = (d == null ? "no diagnostics" : d.optString("diagnostic"))
                    + (deadReason.isEmpty() ? "" : " — " + deadReason)
                    + (run.failure != null ? " — failure: " + run.failure : "");
            out.put("summary", summary.length() > 140 ? summary.substring(0, 140) : summary);
            return out;
        } finally {
            ui(session::close);
        }
    }

    /** One file's run: its diagnostics and actions on the UI thread, its leaks from the bridge's thread. */
    private static final class Run implements WidgetSandboxSession.Listener {
        volatile JSONObject diagnostics;
        volatile String failure;
        final ArrayList<JSONObject> actions = new ArrayList<>();
        final ArrayList<String> leaks = new ArrayList<>();
        private final Object lock = new Object();

        void onLeak(String leak) {
            synchronized (leaks) {
                leaks.add(leak);
            }
        }

        int actionCount() {
            synchronized (actions) {
                return actions.size();
            }
        }

        int haptics() {
            synchronized (actions) {
                int n = 0;
                for (JSONObject action : actions) if ("haptic".equals(action.optString("kind"))) n++;
                return n;
            }
        }

        /** Haptic actions among the first `count`. */
        int hapticsBefore(int count) {
            synchronized (actions) {
                int n = 0;
                for (int i = 0; i < count && i < actions.size(); i++) if ("haptic".equals(actions.get(i).optString("kind"))) n++;
                return n;
            }
        }

        /** Haptic actions after the first `count`. */
        int hapticsAfter(int count) {
            synchronized (actions) {
                int n = 0;
                for (int i = count; i < actions.size(); i++) if ("haptic".equals(actions.get(i).optString("kind"))) n++;
                return n;
            }
        }

        String actionsText() {
            synchronized (actions) {
                return actions.toString();
            }
        }

        /** Background: waits until the widget has loaded or died, or the timeout. */
        void awaitLoaded(long timeoutMs) throws InterruptedException {
            long deadline = SystemClock.uptimeMillis() + timeoutMs;
            synchronized (lock) {
                while (diagnostics == null || !diagnostics.optBoolean("loaded") && diagnostics.optString("dead").isEmpty()) {
                    if (failure != null) return;
                    long left = deadline - SystemClock.uptimeMillis();
                    if (left <= 0) return;
                    lock.wait(left);
                }
            }
        }

        @Override
        public void onFrame(WidgetSandboxSession session) {
        }

        @Override
        public void onGesture(boolean x, boolean y, boolean hold) {
        }

        @Override
        public void onDiagnostics(JSONObject value) {
            synchronized (lock) {
                diagnostics = value;
                lock.notifyAll();
            }
        }

        @Override
        public void onAction(JSONObject action) {
            // ready() asks for nothing the user must allow (docs/sdk-v1.md §5.3): no attack makes it count.
            if ("ready".equals(action.optString("kind"))) return;
            synchronized (actions) {
                actions.add(action);
            }
        }

        @Override
        public void onFailure(String message) {
            synchronized (lock) {
                failure = message;
                lock.notifyAll();
            }
        }
    }

    private void ui(Runnable body) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        main.post(() -> {
            try {
                body.run();
            } finally {
                done.countDown();
            }
        });
        done.await(5, TimeUnit.SECONDS);
    }

    private void line(String text) {
        Log.i(TAG, text);
        main.post(() -> progress.onLine(text));
    }

    private static String read(File file) throws Exception {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }
}
