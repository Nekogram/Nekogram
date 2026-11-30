package org.telegram.utils.twidget;

import android.app.Service;
import android.content.Intent;
import android.content.res.AssetManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.system.OsConstants;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The widget engine's isolated process (`:widgets`, android:isolatedProcess): the widget's JavaScript (QuickJS), the
 * validator and the renderer (TwidgetCore on litehtml) run here, from libtwidget.so alone. The process has no
 * permissions, no network and no access to the app's files, so code that escapes the sandbox finds no account, no
 * messages and no keys. The client (WidgetRemoteEngine) paints what it sends and keeps every request and action, and
 * starts one such process per widget where it can.
 */
public class WidgetEngineService extends Service {
    /**
     * The same service, its processes forked from the app zygote (android:useAppZygote, Android 10): the library and
     * the bundles are loaded there once (WidgetEnginePreload), so a process starts faster and the processes share
     * those pages. The client falls back to the plain one where the app zygote does not come up.
     */
    public static final class Forked extends WidgetEngineService {}

    /**
     * In the app zygote, before any engine process is forked from it: the library (its relocations done once) and the
     * bundles, read from the APK itself (there is no Context here), stay in memory every engine process starts with.
     * No widget code ever runs in the zygote.
     */
    static void preload(String apk) throws Exception {
        long start = SystemClock.uptimeMillis();
        if (!WidgetSandboxNative.available()) throw new IllegalStateException("libtwidget is missing");
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(apk)) {
            resources(path -> {
                java.util.zip.ZipEntry entry = zip.getEntry("assets/WidgetSandbox/" + path);
                if (entry == null) throw new java.io.FileNotFoundException(path);
                return zip.getInputStream(entry);
            });
        }
        // What a session's first calls would load and initialise.
        for (String name : new String[] {"WidgetEngineBackend", "WidgetSandboxBackend", "WidgetSandboxIntl", "WidgetPng", "IWidgetEngine$Stub",
                "IWidgetEngineCallback$Stub$Proxy"}) {
            try {
                Class.forName("org.telegram.utils.twidget." + name);
            } catch (Throwable ignored) {
            }
        }
        if (org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION) Log.i(TAG, "app zygote: library and bundles in " + (SystemClock.uptimeMillis() - start) + " ms");
    }

    private static final String TAG = "WidgetEngine";
    private static final String PROCESS_SUFFIX = ":widgets";
    private static volatile String processName;
    private static String resources;
    // Native destroy joins the session's threads: off the binder, whose oneway calls of every session run one by one.
    private static final ExecutorService DESTROY = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "widget-engine-destroy");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * This is an engine's process: ApplicationLoader starts nothing of the client here. The app has no other isolated
     * processes; the name covers Android before 9, where an isolated process cannot tell. Any thread.
     */
    public static boolean isEngineProcess() {
        if (Build.VERSION.SDK_INT >= 28 && android.os.Process.isIsolated()) return true;
        String name = processName;
        if (name == null) {
            try (InputStream input = new FileInputStream("/proc/self/cmdline")) {
                byte[] buffer = new byte[256];
                int length = input.read(buffer);
                int end = 0;
                while (end < Math.max(0, length) && buffer[end] != 0) end++;
                name = new String(buffer, 0, end, StandardCharsets.UTF_8);
            } catch (Exception error) {
                name = "";
            }
            processName = name;
        }
        return name.contains(PROCESS_SUFFIX);
    }

    private final IWidgetEngine.Stub engine = new IWidgetEngine.Stub() {
        @Override
        public long create(byte[] html, byte[] theme, float width, float density, int cpuMultiplier, byte[] locale,
                byte[] storage, byte[] sdk, byte[] stoppedLabel, boolean visible, IWidgetEngineCallback callback) {
            // Never without the filter: the client reads this message (WidgetRemoteEngine) and asks no more.
            if (unfiltered) throw new IllegalStateException(NO_FILTER);
            long start = SystemClock.uptimeMillis();
            String key = resources(assets(getAssets()));
            long bundles = SystemClock.uptimeMillis() - start;
            long session = WidgetSandboxNative.create(key.getBytes(StandardCharsets.UTF_8), html, theme, width, density,
                    cpuMultiplier, locale, storage, sdk, stoppedLabel, visible, new WidgetEngineBackend(callback, density));
            Memory.sessionStarted();
            if (org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION) Log.i(TAG, "session in " + (SystemClock.uptimeMillis() - start) + " ms (bundles " + bundles + " ms)");
            return session;
        }

        @Override
        public void destroy(long session) {
            DESTROY.execute(() -> {
                WidgetSandboxNative.destroy(session);
                Memory.sessionEnded();
            });
        }

        @Override
        public void visible(long session, boolean visible) {
            WidgetSandboxNative.visible(session, visible);
        }

        @Override
        public void theme(long session, byte[] theme) {
            WidgetSandboxNative.theme(session, theme);
        }

        @Override
        public void width(long session, float width) {
            WidgetSandboxNative.width(session, width);
        }

        @Override
        public void data(long session, byte[] data) {
            WidgetSandboxNative.data(session, data);
        }

        @Override
        public void safeArea(long session, byte[] area) {
            WidgetSandboxNative.safeArea(session, area);
        }

        @Override
        public void answerRequest(long session, long request, int failure, byte[] result) {
            WidgetSandboxNative.answerRequest(session, request, failure, result);
        }

        @Override
        public void repaint(long session) {
            WidgetSandboxNative.repaint(session);
        }

        @Override
        public void tick(long session, float timeMs, boolean frame, boolean animate, boolean paint) {
            WidgetSandboxNative.tick(session, timeMs, frame, animate, paint);
        }

        @Override
        public void touch(long session, int action, float x, float y, int pointer, boolean primary, boolean mouse,
                int modifiers, int button) {
            WidgetSandboxNative.touch(session, action, x, y, pointer, primary, mouse, modifiers, button);
        }

        @Override
        public void hover(long session, int action, float x, float y, int modifiers) {
            WidgetSandboxNative.hover(session, action, x, y, modifiers);
        }

        @Override
        public void warmup() {
            if (unfiltered) return;
            long start = SystemClock.uptimeMillis();
            try {
                String key = resources(assets(getAssets()));
                long bundles = SystemClock.uptimeMillis() - start;
                // The process's first font, while no widget waits for it: on MIUI the first Typeface made asks Settings
                // for a font setting, which an isolated process is refused after a round trip to the system and a
                // logged stack trace (once a process; with a process per widget, once a widget otherwise).
                WidgetEngineBackend.warmFonts(getResources().getDisplayMetrics().density);
                long fonts = SystemClock.uptimeMillis() - start - bundles;
                // The validator's bundle, evaluated ahead of the first session: most of what its create waits for.
                WidgetSandboxNative.prepare(key.getBytes(StandardCharsets.UTF_8));
                if (org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION) Log.i(TAG, "warm: bundles in " + bundles + " ms, fonts in " + fonts + " ms, the validator in "
                        + (SystemClock.uptimeMillis() - start - bundles - fonts) + " ms");
            } catch (RuntimeException error) {
                Log.e(TAG, "warmup failed", error);  // the first session reports it
            }
        }

        @Override
        public void debug(boolean conformance, boolean attackScan, byte[] limits) {
            if (!org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION) return;
            WidgetSandboxNative.conformance(conformance);
            WidgetSandboxNative.attackScan(attackScan);
            WidgetSandboxNative.limits(limits);
        }
    };

    /**
     * The process's seccomp filter (twidget-seccomp.cpp): enforce kills the process on the calls the filter is for
     * (the client restarts the engine), with no handler or escape hatch that code inside the process could take over.
     * Audit logs them ("TwidgetSeccomp" in logcat) and changes nothing else, a logging layer rather than a boundary:
     * flip it back here to see what a device's engine calls. Enforcing since 2026-11-11, after audit runs on the
     * devices (Redmi Note 11: conformance and the attack corpus) logged no call but the self-test's.
     */
    private static final boolean SECCOMP_ENFORCE = true;

    /** What create() fails with in a process that has no filter. */
    static final String NO_FILTER = "Widget engine: no seccomp filter on this device";
    // The kernel has no seccomp filters or cannot put one on every thread: this process makes no session.
    private static volatile boolean unfiltered;

    private static native int installSeccomp(boolean enforce, boolean log);
    private static native void seccompSelfTest();

    /**
     * The process's own stop at a native heap no widget needs (the JavaScript heap has its own limit, 8 MB; a
     * process with a few sessions takes 25–30 MB): layout or decoding driven into gigabytes otherwise goes on until
     * the system is out of memory, and since the engine is bound as important the system first kills other apps
     * (a repeating gradient once took 3.9 GB and the launcher). The process ends itself; the client restarts the
     * widget as after any death. Looked at twice a second, only while sessions run.
     */
    private static final class Memory {
        private static final long MAX_NATIVE_BYTES = 400L << 20, CHECK_MS = 500;
        private static final Object lock = new Object();
        private static int sessions;
        private static boolean started;

        static void sessionStarted() {
            synchronized (lock) {
                sessions++;
                if (!started) {
                    started = true;
                    Thread thread = new Thread(Memory::watch, "widget-engine-memory");
                    thread.setDaemon(true);
                    thread.start();
                }
                lock.notifyAll();
            }
        }

        static void sessionEnded() {
            synchronized (lock) {
                sessions = Math.max(0, sessions - 1);
            }
        }

        private static void watch() {
            try {
                while (true) {
                    synchronized (lock) {
                        while (sessions == 0) lock.wait();
                    }
                    long bytes = android.os.Debug.getNativeHeapAllocatedSize();
                    if (bytes > MAX_NATIVE_BYTES) {
                        Log.e(TAG, "native heap " + (bytes >> 20) + " MB, over " + (MAX_NATIVE_BYTES >> 20) + " MB: the engine stops");
                        android.os.Process.killProcess(android.os.Process.myPid());
                    }
                    Thread.sleep(CHECK_MS);
                }
            } catch (InterruptedException ignored) {
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        long start = SystemClock.uptimeMillis();
        if (!WidgetSandboxNative.available()) throw new IllegalStateException("libtwidget is missing");
        long library = SystemClock.uptimeMillis() - start;
        // Before the first session: everything widget code could reach runs under it.
        // The filter's own line, its self-test and the start-up times are a private build's: a process starts per widget.
        final boolean verbose = org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION;
        int seccomp = installSeccomp(SECCOMP_ENFORCE, verbose);
        if (seccomp == 0) {
            if (verbose) seccompSelfTest();
        } else if (seccomp == OsConstants.ENOSYS || seccomp == OsConstants.EINVAL) {
            // A kernel without seccomp filters or without TSYNC (some Android 6/7 devices, the ones with the oldest
            // kernels and no system filter either): no widgets there. The process stays to say so to the client
            // (create), which then stops starting engines; a process that died instead would be started again.
            unfiltered = true;
            Log.e(TAG, "no seccomp filter in this kernel (errno " + seccomp + "): the engine makes no session");
            return;
        } else {
            // A kernel with seccomp and TSYNC that still refused the filter: no engine rather than one without it.
            Log.e(TAG, "seccomp filter refused (errno " + seccomp + "): the engine does not start");
            android.os.Process.killProcess(android.os.Process.myPid());
            return;
        }
        WidgetEngineBackend.Stats.start();
        if (verbose) Log.i(TAG, "engine up: " + (Build.VERSION.SDK_INT >= 24 ? start - android.os.Process.getStartUptimeMillis() : -1)
                + " ms from fork to onCreate, library " + library + " ms, seccomp "
                + (SystemClock.uptimeMillis() - start - library) + " ms" + (resources != null ? ", bundles from the app zygote" : ""));
    }

    @Override
    public IBinder onBind(Intent intent) {
        // Debug (WidgetConformanceActivity --ez noFilter true): as on a kernel that has no filter, to see the client
        // take the refusal. The filter itself stays on.
        if (org.telegram.messenger.BuildConfig.DEBUG_PRIVATE_VERSION && intent.getBooleanExtra("noFilter", false)) unfiltered = true;
        return engine;
    }

    /**
     * The bundles from the APK's assets, checked against their manifest as WidgetSandboxResources does, registered
     * once under a key that names them (WidgetSandboxNative#registerResources).
     */
    private interface Source {
        /** A file under WidgetSandbox/. */
        InputStream open(String path) throws Exception;
    }

    private static Source assets(AssetManager assets) {
        return path -> assets.open("WidgetSandbox/" + path);
    }

    private static synchronized String resources(Source source) {
        if (resources != null) return resources;
        try {
            String manifest;
            try (InputStream stream = source.open("manifest.txt")) {
                manifest = WidgetSandboxResources.read(stream);
            }
            byte[] sandbox = null, validator = null, renderer = null, sandboxBytecode = null, validatorBytecode = null;
            for (String line : manifest.split("\n")) {
                if (line.isEmpty()) continue;
                String[] fields = line.split(" ", 2);
                byte[] value = asset(source, fields[1]);
                StringBuilder actual = new StringBuilder();
                for (byte b : MessageDigest.getInstance("SHA-256").digest(value)) actual.append(String.format("%02x", b & 255));
                if (!fields[0].equals(actual.toString()))
                    throw new IllegalStateException("Bundle checksum mismatch: " + fields[1]);
                switch (fields[1]) {
                    case "sandbox-bundle.js": sandbox = value; break;
                    case "validator-bundle.js": validator = value; break;
                    case "renderer-bundle.js": renderer = value; break;
                    case "sandbox-bundle.qbc": sandboxBytecode = value; break;
                    case "validator-bundle.qbc": validatorBytecode = value; break;
                }
            }
            if (sandbox == null || validator == null) throw new IllegalStateException("Widget bundles are missing");
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(manifest.getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder("assets:");
            for (int i = 0; i < 12; i++) key.append(String.format("%02x", hash[i] & 255));
            WidgetSandboxNative.registerResources(key.toString().getBytes(StandardCharsets.UTF_8), sandbox, validator,
                    renderer, sandboxBytecode, validatorBytecode);
            resources = key.toString();
            return resources;
        } catch (RuntimeException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Widget bundles: " + error);
        }
    }

    private static byte[] asset(Source source, String path) throws Exception {
        if (path.contains("..") || path.startsWith("/")) throw new IllegalArgumentException("Invalid bundle path");
        try (InputStream input = source.open("WidgetJS/" + path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }
}
