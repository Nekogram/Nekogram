package org.telegram.utils.twidget;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.telegram.ui.Components.WidgetSandboxPlayer;

/**
 * Development: runs widget-sandbox's renderer stress kit (packages/stress, CLIENTS.md) on the chat's widget renderer
 * and writes a run file (run.schema.json). Each widget runs alone in a stand-in bubble on screen, through the chat's
 * player (WidgetSandboxPlayer), in the asked pass: `measure` (compat, the quotas out of the way) or `production`
 * (the product's limits).
 *
 * <p>Input: `stress/manifest.json` and `stress/widgets/` in the app's external files. Output: one logcat line per
 * widget (tag {@value #TAG}) and `stress/run-<pass>.json`.
 */
public final class WidgetStressRunner {
    private static final String TAG = "WidgetStress";
    // The copies in jni/twidget, as in its patches/README.md, for the run file.
    private static final String SANDBOX_COMMIT = "733594c", TWIDGET_VERSION = "d6eabf2";
    private static final long LOAD_TIMEOUT_MS = 60_000;
    private static final long REST_MS = 1_000;
    private static final long COOL_MS = 20_000;

    private final Activity activity;
    private final ViewGroup container;
    private final File directory;
    private final String pass;
    private final String filter;
    private final long measureOverrideMs;
    private final String deviceClass;
    // Drags the widget sideways through the measuring window (`--ez drag true`): widgets that only move under a finger,
    // such as corpus/showcase/3d's orbits.
    private boolean drag;
    // The run that owns the process-wide debug switches (reports, limits): an interrupted run that ends after the next
    // one started must not turn them off under it.
    private static final java.util.concurrent.atomic.AtomicInteger generation = new java.util.concurrent.atomic.AtomicInteger();
    private final WidgetConformanceRunner.Progress progress;
    private final Handler main = new Handler(Looper.getMainLooper());

    public WidgetStressRunner setDrag(boolean drag) {
        this.drag = drag;
        return this;
    }

    public WidgetStressRunner(Activity activity, ViewGroup container, String pass, String filter, long measureMs, String deviceClass, WidgetConformanceRunner.Progress progress) {
        this.deviceClass = deviceClass;
        this.activity = activity;
        this.container = container;
        this.directory = new File(activity.getExternalFilesDir(null), "stress");
        this.pass = "production".equals(pass) ? "production" : "measure";
        this.filter = filter;
        this.measureOverrideMs = measureMs;
        this.progress = progress;
    }

    /** Background thread: runs the kit and writes the run file. */
    public void run() {
        int runId = generation.incrementAndGet();
        Bubble bubble = null;
        try {
            JSONObject manifest = new JSONObject(WidgetConformanceRunner.read(new File(directory, "manifest.json")));
            JSONObject defaults = manifest.optJSONObject("run");
            long warmupMs = defaults == null ? 2000 : defaults.optLong("warmupMs", 2000);
            long measureMs = measureOverrideMs > 0 ? measureOverrideMs : defaults == null ? 10000 : defaults.optLong("measureMs", 10000);
            int widthCss = defaults == null ? 390 : defaults.optInt("width", 390);

            JSONObject requested = new JSONObject()
                    .put("features", new JSONArray().put("webAnimations"))
                    .put("width", widthCss).put("theme", "light").put("warmupMs", warmupMs).put("measureMs", measureMs);
            JSONObject applied;
            if ("measure".equals(pass)) {
                applied = new JSONObject()
                        .put("policy", "compat").put("cpuQuotaMs", 10000).put("cpuQuotaWindowMs", 1000)
                        .put("mainThreadQuotaMs", 10000).put("maxTimers", 256).put("memoryLimitBytes", 64 << 20);
                WidgetEngine.limits(applied.toString().getBytes(StandardCharsets.UTF_8));
            } else {
                applied = new JSONObject().put("policy", "strict");
                WidgetEngine.limits(null);
            }
            for (java.util.Iterator<String> keys = applied.keys(); keys.hasNext(); ) {
                String key = keys.next();
                requested.put(key, applied.get(key));
            }
            WidgetEngine.conformance(true);

            Bubble created = new Bubble(activity, widthCss);
            bubble = created;
            uiRun(() -> container.addView(created, 0, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)));

            JSONArray widgets = manifest.getJSONArray("widgets");
            JSONArray runs = new JSONArray();
            for (int i = 0; i < widgets.length(); i++) {
                if (Thread.interrupted()) throw new InterruptedException();
                JSONObject widget = widgets.getJSONObject(i);
                String id = widget.optString("id");
                if (!TextUtils.isEmpty(filter) && !id.contains(filter)) continue;
                JSONObject entry = runWidget(created, widget, warmupMs, measureMs);
                runs.put(entry);
                line(summary(entry));
                JSONObject next = i + 1 < widgets.length() ? widgets.getJSONObject(i + 1) : null;
                boolean lastOfLoad = next == null || !next.optString("load").equals(widget.optString("load"));
                Thread.sleep(lastOfLoad && TextUtils.isEmpty(filter) ? COOL_MS : REST_MS);
            }

            JSONObject run = new JSONObject()
                    .put("kit", new JSONObject().put("version", manifest.optInt("version", 1)).put("commit", SANDBOX_COMMIT))
                    .put("platform", "android")
                    .put("client", "Telegram for Android")
                    .put("clientBuild", BuildVars.BUILD_VERSION_STRING)
                    .put("framework", SANDBOX_COMMIT)
                    .put("renderer", "twidget-core")
                    .put("rendererKind", "own")
                    .put("engine", "TwidgetCore (twidget " + TWIDGET_VERSION + ", widget-sandbox " + SANDBOX_COMMIT + "); renderer.msPerFrame: receive, animate, paint, serialise, parse and RenderNode recording per recorded frame; the RenderThread replay is in frames (FrameMetrics)")
                    .put("device", device())
                    .put("pass", pass)
                    .put("config", new JSONObject().put("requested", requested).put("applied", applied))
                    .put("date", iso(new Date()))
                    .put("runs", runs);
            File out = new File(directory, "run-" + pass + ".json");
            try (FileOutputStream stream = new FileOutputStream(out)) {
                stream.write(run.toString(2).getBytes(StandardCharsets.UTF_8));
            }
            line("done · " + runs.length() + " widgets · " + out);
        } catch (InterruptedException e) {
            line("interrupted");
        } catch (Exception e) {
            line("error · " + e);
            Log.e(TAG, "stress", e);
        } finally {
            if (generation.get() == runId) {
                WidgetEngine.conformance(false);
                WidgetEngine.limits(null);
            }
            Bubble shown = bubble;
            if (shown != null) main.post(() -> container.removeView(shown));
        }
    }

    private JSONObject runWidget(Bubble bubble, JSONObject widget, long warmupMs, long measureMs) throws Exception {
        String id = widget.optString("id");
        String html = WidgetConformanceRunner.read(new File(directory, widget.optString("file")));
        Probe probe = new Probe();
        JSONArray errors = new JSONArray();

        long created = SystemClock.uptimeMillis();
        WidgetSandboxSession session = ui(() -> bubble.show(id, html, probe));
        // 1–2: loaded (or dead), at most 60 s.
        Long bootMs = null;
        while (SystemClock.uptimeMillis() - created < LOAD_TIMEOUT_MS) {
            JSONObject d = session.diagnostics;
            probe.noteDead(d, created);
            if (d.optBoolean("loaded")) {
                bootMs = SystemClock.uptimeMillis() - created;
                break;
            }
            if (probe.dead != null) break;
            Thread.sleep(20);
        }
        if (bootMs == null && probe.dead == null) errors.put("not loaded in " + LOAD_TIMEOUT_MS + " ms");

        // 3–4: warm-up, then the window's start.
        Thread.sleep(warmupMs);
        JSONObject startDiag = session.diagnostics;
        long startOps = probe.ops;
        JSONObject startStress = probe.stress;
        Recorder recorder = new Recorder(session, probe, activity.getWindow());
        uiRun(recorder::start);
        long windowStart = SystemClock.uptimeMillis();
        // 5: measure, watching for a stop (and dragging, when asked: down, a sweep across in 16 ms steps, up).
        float dragY = 190, dragFrom = 60, dragTo = 330;
        int dragStep = 0;
        boolean forward = true;
        while (SystemClock.uptimeMillis() - windowStart < measureMs) {
            probe.noteDead(session.diagnostics, created);
            if (!drag) {
                Thread.sleep(100);
                continue;
            }
            float from = forward ? dragFrom : dragTo, to = forward ? dragTo : dragFrom;
            if (dragStep == 0) session.touch(0, from, dragY, 0, true);
            float x = from + (to - from) * Math.min(1f, dragStep / 40f);
            session.touch(1, x, dragY, 0, true);
            if (++dragStep > 40) {
                session.touch(2, to, dragY, 0, true);
                dragStep = 0;
                forward = !forward;
            }
            Thread.sleep(16);
        }
        // 6: the window's end.
        uiRun(recorder::stop);
        double seconds = (SystemClock.uptimeMillis() - windowStart) / 1000.0;
        JSONObject endDiag = session.diagnostics;
        probe.noteDead(endDiag, created);
        long endOps = probe.ops;
        JSONObject endStress = probe.stress;
        String thermal = thermal();
        // 7: destroy the host.
        ui(() -> {
            bubble.hide();
            return null;
        });

        JSONObject host = new JSONObject()
                .put("jsMsPerSec", rate(startDiag, endDiag, "jsMs", seconds))
                .put("opsPerSec", round((endOps - startOps) / seconds))
                .put("queriesPerSec", rate(startDiag, endDiag, "queries", seconds))
                .put("queryMsPerSec", rate(startDiag, endDiag, "queryMs", seconds))
                .put("nodes", endDiag.has("nodes") ? endDiag.optInt("nodes") : JSONObject.NULL)
                .put("memoryBytes", endDiag.has("memoryBytes") ? endDiag.optLong("memoryBytes") : JSONObject.NULL)
                .put("throttledTasks", endDiag.has("throttled") ? endDiag.optInt("throttled") - startDiag.optInt("throttled") : JSONObject.NULL)
                .put("maxBatchOps", probe.maxBatch);

        JSONObject widgetOut = new JSONObject();
        if (endStress != null) {
            Object fps = JSONObject.NULL, frames = JSONObject.NULL, jank = JSONObject.NULL;
            if (startStress != null && endStress.optDouble("t") > startStress.optDouble("t")) {
                int df = endStress.optInt("frames") - startStress.optInt("frames");
                fps = round(df * 1000.0 / (endStress.optDouble("t") - startStress.optDouble("t")));
                frames = df;
                jank = endStress.optInt("jank") - startStress.optInt("jank");
            }
            widgetOut.put("fps", fps).put("frames", frames).put("maxGap", recorder.maxGap < 0 ? JSONObject.NULL : recorder.maxGap)
                    .put("jank", jank).put("last", endStress);
        } else {
            widgetOut.put("fps", JSONObject.NULL).put("frames", JSONObject.NULL).put("maxGap", JSONObject.NULL)
                    .put("jank", JSONObject.NULL).put("last", JSONObject.NULL);
        }

        JSONObject diags = new JSONObject();
        String diagnostic = endDiag.optString("diagnostic");
        if (!TextUtils.isEmpty(diagnostic)) diags.put(diagnostic.split(":")[0], 1);
        String error = endDiag.optString("error");
        if (!TextUtils.isEmpty(error)) errors.put(error);

        return new JSONObject()
                .put("id", id)
                .put("load", widget.optString("load"))
                .put("value", widget.optDouble("value"))
                .put("loaded", bootMs != null)
                .put("bootMs", bootMs == null ? JSONObject.NULL : bootMs)
                .put("dead", probe.dead == null ? JSONObject.NULL : probe.dead)
                .put("diedAtMs", probe.diedAtMs < 0 ? JSONObject.NULL : probe.diedAtMs)
                .put("frames", recorder.frames(seconds))
                .put("renderer", recorder.renderer())
                .put("host", host)
                .put("widget", widgetOut)
                .put("thermal", thermal == null ? JSONObject.NULL : thermal)
                .put("errors", errors)
                .put("diags", diags);
    }

    private static Object rate(JSONObject start, JSONObject end, String key, double seconds) {
        if (!end.has(key)) return JSONObject.NULL;
        return round((end.optDouble(key) - start.optDouble(key, 0)) / seconds);
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static String summary(JSONObject entry) {
        JSONObject frames = entry.optJSONObject("frames");
        JSONObject renderer = entry.optJSONObject("renderer");
        JSONObject widget = entry.optJSONObject("widget");
        StringBuilder s = new StringBuilder(entry.optString("id"));
        if (!entry.isNull("dead")) s.append(" · DEAD ").append(entry.optString("dead"));
        if (widget != null && !widget.isNull("fps")) s.append(" · widget ").append(widget.optDouble("fps")).append(" fps");
        if (frames != null) s.append(" · p95 ").append(frames.optDouble("p95")).append(" ms · dropped ").append(frames.optDouble("dropped"));
        if (renderer != null) s.append(" · renderer ").append(renderer.optDouble("msPerFrame")).append(" ms");
        return s.toString();
    }

    private JSONObject device() throws Exception {
        android.view.Display display = activity.getWindowManager().getDefaultDisplay();
        boolean emulator = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.PRODUCT.contains("sdk");
        return new JSONObject()
                .put("model", Build.MODEL + (emulator ? " (emulator)" : ""))
                .put("os", "Android " + Build.VERSION.RELEASE)
                .put("class", deviceClass != null ? deviceClass : emulator ? "other" : "android")
                .put("refreshHz", round(display.getRefreshRate()))
                .put("dpr", AndroidUtilities.density)
                .put("ramMb", ramMb())
                .put("lowPowerMode", lowPowerMode());
    }

    private Object ramMb() {
        android.app.ActivityManager manager = (android.app.ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return JSONObject.NULL;
        android.app.ActivityManager.MemoryInfo info = new android.app.ActivityManager.MemoryInfo();
        manager.getMemoryInfo(info);
        return info.totalMem >> 20;
    }

    private Object lowPowerMode() {
        PowerManager power = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
        return power == null ? JSONObject.NULL : power.isPowerSaveMode();
    }

    private String thermal() {
        if (Build.VERSION.SDK_INT < 29) return null;
        PowerManager power = (PowerManager) activity.getSystemService(Context.POWER_SERVICE);
        if (power == null) return null;
        switch (power.getCurrentThermalStatus()) {
            case PowerManager.THERMAL_STATUS_NONE:
                return "nominal";
            case PowerManager.THERMAL_STATUS_LIGHT:
            case PowerManager.THERMAL_STATUS_MODERATE:
                return "fair";
            case PowerManager.THERMAL_STATUS_SEVERE:
                return "serious";
            default:
                return "critical";
        }
    }

    private static String iso(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(date);
    }

    private void line(String text) {
        Log.i(TAG, text);
        main.post(() -> progress.onLine(text));
    }

    private <T> T ui(java.util.concurrent.Callable<T> task) throws Exception {
        Object[] result = new Object[1];
        Exception[] failure = new Exception[1];
        CountDownLatch done = new CountDownLatch(1);
        main.post(() -> {
            try {
                result[0] = task.call();
            } catch (Exception e) {
                failure[0] = e;
            }
            done.countDown();
        });
        if (!done.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("UI thread busy");
        if (failure[0] != null) throw failure[0];
        @SuppressWarnings("unchecked") T value = (T) result[0];
        return value;
    }

    private void uiRun(Runnable task) throws Exception {
        ui(() -> {
            task.run();
            return null;
        });
    }

    /** What the session tells the runner: `data-stress`, the validated ops, the stop. */
    private static final class Probe {
        volatile JSONObject stress;
        volatile long ops;
        volatile int maxBatch;
        volatile String dead;
        volatile long diedAtMs = -1;
        // The data-stress values published since the window began, for its largest maxGap.
        volatile Recorder recorder;

        void on(int kind, String message) {
            if (kind == 17) {
                int n = Integer.parseInt(message);
                ops += n;
                if (n > maxBatch) maxBatch = n;
                return;
            }
            try {
                JSONObject value = new JSONObject(message);
                stress = value;
                Recorder r = recorder;
                if (r != null && value.has("maxGap")) r.noteGap(value.optDouble("maxGap"));
            } catch (Exception ignored) {
            }
        }

        void noteDead(JSONObject diagnostics, long created) {
            String reason = diagnostics.optString("dead");
            if (dead == null && !TextUtils.isEmpty(reason)) {
                dead = reason;
                diedAtMs = SystemClock.uptimeMillis() - created;
            }
        }
    }

    /** UI: the client's frames (Choreographer) and the renderer's per frame work over the measuring window. */
    private static final class Recorder implements Choreographer.FrameCallback {
        private final WidgetSandboxSession session;
        private final Probe probe;
        private final ArrayList<Double> intervals = new ArrayList<>();
        // Each recorded frame's work (WidgetSandboxSession#setWorkListener): receive, animate, paint, serialise, parse,
        // canvas, ms. Written on the worker.
        private final ArrayList<float[]> work = new ArrayList<>();
        // The window's frames from FrameMetrics: the UI thread's part and the RenderThread's (issue, swap, GPU), ms.
        private final ArrayList<double[]> metrics = new ArrayList<>();
        private final android.view.Window window;
        private android.view.Window.OnFrameMetricsAvailableListener metricsListener;
        private long lastNanos;
        private boolean running;
        private int displayOps = -1;
        volatile double maxGap = -1;
        private double refreshHz = 60;

        Recorder(WidgetSandboxSession session, Probe probe, android.view.Window window) {
            this.session = session;
            this.probe = probe;
            this.window = window;
        }

        void start() {
            running = true;
            probe.recorder = this;
            refreshHz = AndroidUtilities.screenRefreshRate > 0 ? AndroidUtilities.screenRefreshRate : 60;
            session.setWorkListener(frame -> {
                synchronized (work) {
                    work.add(frame);
                }
            });
            if (Build.VERSION.SDK_INT >= 24) {
                // The window's frames as the kit asks for them: the UI thread (input, animation, layout, draw), the
                // RenderThread (sync, command issue, swap), the GPU (API 31).
                metricsListener = (w, frame, dropped) -> {
                    double ui = (frame.getMetric(android.view.FrameMetrics.INPUT_HANDLING_DURATION)
                            + frame.getMetric(android.view.FrameMetrics.ANIMATION_DURATION)
                            + frame.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION)
                            + frame.getMetric(android.view.FrameMetrics.DRAW_DURATION)) / 1e6;
                    double render = (frame.getMetric(android.view.FrameMetrics.SYNC_DURATION)
                            + frame.getMetric(android.view.FrameMetrics.COMMAND_ISSUE_DURATION)
                            + frame.getMetric(android.view.FrameMetrics.SWAP_BUFFERS_DURATION)) / 1e6;
                    double gpu = Build.VERSION.SDK_INT >= 31 ? frame.getMetric(android.view.FrameMetrics.GPU_DURATION) / 1e6 : -1;
                    synchronized (metrics) {
                        metrics.add(new double[] {ui, render, gpu});
                    }
                };
                window.addOnFrameMetricsAvailableListener(metricsListener, new Handler(Looper.getMainLooper()));
            }
            Choreographer.getInstance().postFrameCallback(this);
        }

        void stop() {
            running = false;
            probe.recorder = null;
            session.setWorkListener(null);
            if (Build.VERSION.SDK_INT >= 24 && metricsListener != null) {
                try {
                    window.removeOnFrameMetricsAvailableListener(metricsListener);
                } catch (Exception ignored) {
                }
            }
            Choreographer.getInstance().removeFrameCallback(this);
        }

        void noteGap(double gap) {
            if (gap > maxGap) maxGap = gap;
        }

        @Override
        public void doFrame(long nanos) {
            if (!running) return;
            if (lastNanos != 0) intervals.add((nanos - lastNanos) / 1e6);
            lastNanos = nanos;
            displayOps = session.displayOps;
            Choreographer.getInstance().postFrameCallback(this);
        }

        JSONObject frames(double seconds) throws Exception {
            ArrayList<Double> sorted = new ArrayList<>(intervals);
            Collections.sort(sorted);
            double period = 1000.0 / refreshHz;
            long slots = 0, missed = 0;
            for (double interval : intervals) {
                long n = Math.max(1, Math.round(interval / period));
                slots += n;
                missed += n - 1;
            }
            return new JSONObject()
                    .put("count", intervals.size())
                    .put("p50", sorted.isEmpty() ? JSONObject.NULL : round(percentile(sorted, 0.5)))
                    .put("p95", sorted.isEmpty() ? JSONObject.NULL : round(percentile(sorted, 0.95)))
                    .put("max", sorted.isEmpty() ? JSONObject.NULL : round(sorted.get(sorted.size() - 1)))
                    .put("dropped", slots == 0 ? JSONObject.NULL : Math.round(missed * 10000.0 / slots) / 10000.0)
                    .put("longTaskMs", JSONObject.NULL)
                    .put("mainThreadMsPerSec", metricPerSec(0, seconds))
                    .put("renderThreadMsPerSec", metricPerSec(1, seconds))
                    .put("renderThreadP95Ms", renderThreadP95())
                    .put("gpuMsPerSec", metricPerSec(2, seconds));
        }

        /** FrameMetrics summed over the window, per second: 0 the UI thread, 1 the RenderThread, 2 the GPU. */
        private Object metricPerSec(int index, double seconds) {
            synchronized (metrics) {
                if (metrics.isEmpty() || seconds <= 0) return JSONObject.NULL;
                double sum = 0;
                for (double[] m : metrics) {
                    if (m[index] < 0) return JSONObject.NULL;
                    sum += m[index];
                }
                return round(sum / seconds);
            }
        }

        private Object renderThreadP95() {
            synchronized (metrics) {
                if (metrics.isEmpty()) return JSONObject.NULL;
                ArrayList<Double> render = new ArrayList<>();
                for (double[] m : metrics) render.add(m[1]);
                Collections.sort(render);
                return round(percentile(render, 0.95));
            }
        }

        /**
         * The renderer's own work per recorded frame, as twidget's stress runner counts it: the batches applied, the
         * animation ticks, the paint and what it costs to hand the list to Java and record it into a RenderNode. The
         * RenderThread's replay is apart, in `breakdown` (FrameMetrics, per client frame).
         */
        JSONObject renderer() throws Exception {
            ArrayList<float[]> frames;
            synchronized (work) {
                frames = new ArrayList<>(work);
            }
            JSONObject out = new JSONObject().put("displayListOps", displayOps < 0 ? JSONObject.NULL : displayOps);
            if (frames.isEmpty()) return out.put("msPerFrame", JSONObject.NULL).put("p95Ms", JSONObject.NULL);
            String[] names = {"receive", "animate", "paint", "serialize", "parse", "canvas"};
            double[] sums = new double[names.length];
            ArrayList<Double> totals = new ArrayList<>();
            for (float[] f : frames) {
                double total = 0;
                for (int i = 0; i < names.length; i++) {
                    sums[i] += f[i];
                    total += f[i];
                }
                totals.add(total);
            }
            Collections.sort(totals);
            double all = 0;
            for (double t : totals) all += t;
            JSONObject breakdown = new JSONObject().put("frames", frames.size());
            for (int i = 0; i < names.length; i++) breakdown.put(names[i], round(sums[i] / frames.size()));
            // The pipeline per recorded frame: ticks (vsyncs worked), rAF frames sent, the widget's frame-to-ops time.
            double ticks = 0, sent = 0, latency = 0;
            int latencies = 0;
            for (float[] f : frames) {
                if (f.length < 9) continue;
                ticks += f[6];
                sent += f[7];
                if (f[8] >= 0) {
                    latency += f[8];
                    latencies++;
                }
            }
            breakdown.put("ticksPerFrame", round(ticks / frames.size())).put("rafPerFrame", round(sent / frames.size()))
                    .put("opsLatency", latencies == 0 ? JSONObject.NULL : round(latency / latencies));
            double validate = 0, hop = 0;
            int batches = 0;
            for (float[] f : frames) {
                if (f.length < 11 || f[9] < 0) continue;
                validate += f[9];
                hop += f[10];
                batches++;
            }
            if (batches > 0) breakdown.put("validate", round(validate / batches)).put("hop", round(hop / batches));
            synchronized (metrics) {
                if (!metrics.isEmpty()) {
                    double ui = 0, render = 0, gpu = 0;
                    int gpuFrames = 0;
                    for (double[] m : metrics) {
                        ui += m[0];
                        render += m[1];
                        if (m[2] >= 0) {
                            gpu += m[2];
                            gpuFrames++;
                        }
                    }
                    breakdown.put("uiThreadPerClientFrame", round(ui / metrics.size()))
                            .put("renderThreadPerClientFrame", round(render / metrics.size()))
                            .put("gpuPerClientFrame", gpuFrames == 0 ? JSONObject.NULL : round(gpu / gpuFrames));
                }
            }
            return out.put("msPerFrame", round(all / frames.size()))
                    .put("p95Ms", round(percentile(totals, 0.95)))
                    .put("breakdown", breakdown);
        }

        private static double percentile(ArrayList<Double> sorted, double p) {
            int index = (int) Math.ceil(p * sorted.size()) - 1;
            return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
        }
    }

    /** The stand-in bubble: the chat's player in a view 390 dp wide, over the bubble's colour, clipped at its corners. */
    private static final class Bubble extends View implements WidgetSandboxPlayer.Host {
        private final WidgetSandboxPlayer player;
        private final int widthPx;
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private WidgetSandboxMessage message;

        Bubble(Context context, int widthCss) {
            super(context);
            widthPx = Math.round(widthCss * AndroidUtilities.density);
            player = new WidgetSandboxPlayer(this, AndroidUtilities.density);
        }

        WidgetSandboxSession show(String id, String html, Probe probe) {
            WidgetSandboxMessage created = new WidgetSandboxMessage(getContext(), 0, id, id, html, false, 1);
            created.setWidthPx(widthPx);
            message = created;
            player.bind(created);
            player.setVisible(true);
            created.activate();
            WidgetSandboxSession session = created.session();
            session.setStressListener(probe::on);
            requestLayout();
            invalidate();
            return session;
        }

        void hide() {
            WidgetSandboxMessage shown = message;
            message = null;
            player.unbind();
            if (shown != null) shown.release();
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(Math.min(widthPx, MeasureSpec.getSize(widthMeasureSpec)), player.heightPx());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight());
            clip.rewind();
            float radius = AndroidUtilities.dp(16);
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            canvas.drawColor(0xffffffff);
            if (player.draw(canvas, getWidth())) invalidate();
            canvas.restore();
        }

        @Override
        public void onWidgetResized() {
            requestLayout();
        }

        @Override
        public void invalidateWidget() {
            invalidate();
        }

        @Override
        public void disallowParentIntercept(boolean disallow) {
        }
    }
}
