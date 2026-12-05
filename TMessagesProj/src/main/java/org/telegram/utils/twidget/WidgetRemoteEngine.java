package org.telegram.utils.twidget;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.os.SystemClock;

import org.telegram.messenger.AppGlobalConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The engine in isolated processes (WidgetEngineService). From Android 10 each widget runs in a process of its own
 * while there are fewer than {@link #maxProcesses}: what breaks out of one widget's JavaScript engine finds no other widget's
 * state, callbacks or wallet, and a widget that crashes or hangs its process takes no other down with it. One more
 * process is kept started and warm (the spare), so a new widget does not wait for a process: the next session takes
 * the spare and a new spare starts behind it; when widget messages come in (a chat that loads, {@link #expect}) a few
 * more are started for them ahead of their sessions. A process a bot's widget ran in is kept a few seconds for that
 * bot's next widget (a chat scrolled through a bot's widgets reuses it); it never gets another bot's.
 *
 * <p>No process ever runs two bots' widgets (a bot is its id on one account). At the cap a widget joins its own
 * bot's process. A bot that has none takes a process from widgets that are off screen (kept running or being
 * measured; they start again when shown), else from a bot that holds several, whose widgets start again in its
 * other one; when each process shows a different bot's widget, the new one waits for a process.
 *
 * <p>Before Android 10 (no Context#bindIsolatedService), on low-RAM devices and with `widgets_processes` 1 in the app
 * config there is one process for every widget, as before: bound while sessions live and for a while after the last.
 * There a widget that broke out of its engine reaches every other widget's session.
 *
 * <p>When a process dies, its sessions are told once (WidgetSandboxSession#onEngineDied) and calls for them go
 * nowhere. One that does not answer (a session that is not made in time, a tick that is not handled) is given up the
 * same way: unbound, the system kills an isolated process at once.
 */
final class WidgetRemoteEngine extends WidgetEngine {
    static final WidgetRemoteEngine INSTANCE = new WidgetRemoteEngine();

    private static final long BIND_TIMEOUT_MS = 10_000, CREATE_TIMEOUT_MS = 15_000, IDLE_UNBIND_MS = 30_000,
            REUSE_MS = 5_000, BACKGROUND_TRIM_MS = 30_000, SPARE_RETRY_MS = 60_000, EXPECT_MS = 4_000, REFILL_MS = 250;
    // The spares beyond the one, for widgets that are about to start together (expect()).
    private static final int EXTRA_SPARES = 3;
    // The most processes the app config may ask for, and what it gets without a value: the chat keeps up to 4 widgets
    // running and measures 3 more off screen (WidgetMedia), so past 6 only a burst shares.
    private static final int PROCESSES_LIMIT = 8, PROCESSES_DEFAULT = 6;
    private static final int SPARE_FAILURES = 3;
    // What one large argument may add up to (IWidgetEngineCallback#part): a display list of the node limit is far less.
    private static final int MAX_LARGE = 16 * 1024 * 1024;
    // One textWidth call; the engine measures longer text in pieces (WidgetEngineBackend#TEXT_PIECE).
    static final int MAX_TEXT = 256 * 1024;
    // The engine's calls that may run in this process at once, of one session and of all: a session's engine calls
    // from its host and recorder threads, two at a time. A compromised engine can call from any number of threads, and
    // the calls take binder threads (16 a process) the system needs to reach the app; past these they are refused at
    // once.
    private static final int SESSION_CALLS = 4, ALL_CALLS = 12;
    // A session's signals: a running widget sends a few a frame (its work, its cursor, its diagnostics), so a second's
    // worth is far above any; the largest is a wallet call (WidgetGate#MAX_WALLET_CALL), the debug runners' reports
    // are below this too. Past them a signal is refused: each one is decoded here and most are posted to UI.
    private static final int SIGNALS_PER_SECOND = 1000, SIGNALS_BURST = 2000, MAX_SIGNAL = 1024 * 1024;

    private static final Executor DIRECT = Runnable::run;

    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    // The bound processes, the spares (started, warm, never used) among them; guarded by `lock`.
    private final ArrayList<EngineProcess> processes = new ArrayList<>();
    private final ArrayList<EngineProcess> spares = new ArrayList<>();
    // How many spares the widgets seen lately ask for, until `expectUntil` (elapsedRealtime); then one.
    private int expected;
    private long expectUntil;
    private final ConcurrentHashMap<Long, Client> clients = new ConcurrentHashMap<>();
    private final AtomicLong nextId = new AtomicLong();
    private final Semaphore calls = new Semaphore(ALL_CALLS);
    private Context context;
    // prewarm() was asked for: a process stays ready while the app is in the foreground; guarded by `lock`.
    private boolean kept, foreground = true;
    private int nextProcess, spareFailures;
    private long spareRetryAt;
    // Before Android 10 every binding is to the one service: bound again while the system still takes its process
    // down after an unbind, the new binding is left with no process and no word (seen on a Redmi: "isolated not
    // needed" killed the new process half a second later). So after a live process is let go, the next start waits
    // until this time (elapsedRealtime).
    private long settledAt;
    private static final long SETTLE_MS = 1_000;
    // Processes come from the app zygote (WidgetEngineService.Forked) until one fails to; guarded by `lock`.
    private boolean forked = Build.VERSION.SDK_INT >= 29;
    private Boolean lowRam;
    // Why no engine process can make a session here, null while one can: its kernel has no seccomp filter
    // (WidgetEngineService#NO_FILTER), or libtwidget.so is not in the app's native library directory or did not load
    // (WidgetEngineService#NO_LIBRARY). None is started again while the app runs; the next run looks again.
    private volatile String unsupported;
    // The native library directory was looked at; guarded by `lock`.
    private boolean libraryChecked;

    /** Debug (the runners): the number of processes, below 0 for the app config's. */
    static volatile int debugMaxProcesses = -1;
    /** Debug (the runners): processes from the app zygote or started plainly, for comparisons. */
    static volatile boolean debugForked = true;
    /** Debug (WidgetBootRunner's cold runs): no process is kept ready. */
    static volatile boolean debugNoSpare;
    // Debug (--ez noFilter true): the processes started from now on answer as on a kernel without seccomp.
    private volatile boolean debugNoFilter;

    /** Debug: see WidgetSandboxSession#setDebugNoFilter. The processes there are go, the next ones take the change. */
    void debugNoFilter(boolean noFilter) {
        if (debugNoFilter == noFilter) return;
        debugNoFilter = noFilter;
        unsupported = null;
        debugDrop();
    }

    private WidgetRemoteEngine() {}

    /** Debug (WidgetHostileClientCheck): the callback a session's engine calls, to call it as a compromised one would. */
    IWidgetEngineCallback debugCallback(long session) {
        return BuildVars.DEBUG_PRIVATE_VERSION ? clients.get(session) : null;
    }

    /** Debug (WidgetBootRunner): no engine process, so that the next session starts one. */
    void debugDrop() {
        ArrayList<EngineProcess> all;
        synchronized (lock) {
            all = new ArrayList<>(processes);
        }
        for (EngineProcess process : all) lost(process, null);
    }

    /** Debug (WidgetPoolCheck): the number of the process a session runs in, 0 when it has none. */
    int debugProcessOf(long session) {
        Client client = clients.get(session);
        return client == null || client.process.closed ? 0 : client.process.id;
    }

    /** Debug: "3 processes (1 spare), 2 sessions". */
    String debugState() {
        synchronized (lock) {
            return processes.size() + " processes (" + spares.size() + " spare), " + clients.size() + " sessions"
                    + (forked ? ", app zygote" : "");
        }
    }

    // How many engine processes there may be; 1: every widget in one.
    private int maxProcesses() {
        if (Build.VERSION.SDK_INT < 29) return 1;
        int debug = debugMaxProcesses;
        if (debug >= 0) return Math.max(1, Math.min(PROCESSES_LIMIT, debug));
        if (lowRam == null && context != null) {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            lowRam = manager != null && manager.isLowRamDevice();
        }
        if (lowRam != null && lowRam) return 1;
        int asked = PROCESSES_DEFAULT;
        try {
            asked = AppGlobalConfig.getInstance(UserConfig.selectedAccount).widgetsProcesses.get();
        } catch (Exception ignored) {
        }
        return Math.max(1, Math.min(PROCESSES_LIMIT, asked));
    }

    /**
     * A process started now, its library and bundles loaded, and kept ready while the app is in the foreground, so
     * that a widget's first frame does not wait for one (a few hundred ms on a weak phone): with a process per widget
     * the spare, else the one every widget runs in. An idle process takes no CPU, only its memory. Called once the
     * app is up and on every return to the foreground; cheap when the process is there. Any thread.
     */
    void prewarm(Context context) {
        synchronized (lock) {
            if (this.context == null) this.context = context.getApplicationContext();
            kept = true;
            foreground = true;
            main.removeCallbacks(trim);
            topUp();
        }
    }

    /**
     * A widget message came in that has no session yet (a chat that loads its messages): its session, and those of
     * the messages next to it, start within moments and each wants a process. A few are started now, while the chat
     * is still opening, so that only the first of them does not wait; unused, they go after a few seconds. Any thread.
     */
    void expect() {
        synchronized (lock) {
            if (!kept || !foreground || maxProcesses() <= 1) return;
            long now = SystemClock.elapsedRealtime();
            if (now >= expectUntil) expected = 1;
            expected = Math.min(1 + EXTRA_SPARES, expected + 1);
            expectUntil = now + EXPECT_MS;
            topUp();
        }
        main.removeCallbacks(refill);
        main.postDelayed(refill, EXPECT_MS + 50);
    }

    // The spares brought to their number: after a session took one (a moment later, the session's own start first),
    // and when expect()'s time is over.
    private final Runnable refill = () -> {
        synchronized (lock) {
            int wanted = SystemClock.elapsedRealtime() < expectUntil ? expected : 1;
            while (spares.size() > wanted) close(spares.get(spares.size() - 1));
            topUp();
        }
    };

    /** The app left the screen: after a while the processes no session runs in are let go; prewarm brings one back. */
    void background() {
        synchronized (lock) {
            foreground = false;
        }
        main.removeCallbacks(trim);
        main.postDelayed(trim, BACKGROUND_TRIM_MS);
    }

    private final Runnable trim = () -> {
        synchronized (lock) {
            if (foreground) return;
            for (EngineProcess process : new ArrayList<>(processes)) {
                if (process.live == 0) close(process);
            }
        }
    };

    /** One engine process and its binding; fields guarded by `lock`. */
    private final class EngineProcess implements ServiceConnection, IBinder.DeathRecipient {
        final int id;
        final boolean fromZygote;
        // Bound to run every widget (WidgetEngineService.EXTRA_SHARED): its threads are started as sessions come. One
        // that is not started them ahead, for at most WidgetEngineService.SESSIONS_PER_PROCESS sessions at a time.
        final boolean shared;
        // Null until bound and once closed.
        volatile IWidgetEngine engine;
        // Its sessions (`creating` of them still being made), whether it ever had one, and whose: the bot's key (0
        // when unknown, or mixed where there is one process for all).
        int live, creating;
        boolean used, closed, warm;
        long key;
        // From the engine's first call (Binder#getCallingPid), for its exit reason.
        volatile int pid;
        final long startedAt = SystemClock.uptimeMillis();
        final Runnable idle = () -> {
            synchronized (lock) {
                if (closed || live > 0 || maxProcesses() <= 1 && kept && foreground) return;
                close(this);
                topUp();
            }
        };

        EngineProcess(int id, boolean fromZygote, boolean shared) {
            this.id = id;
            this.fromZygote = fromZygote;
            this.shared = shared;
        }

        /** Has no thread for another session (a process of one widget's at its sessions' limit). */
        boolean full() {
            return !shared && live >= WidgetEngineService.SESSIONS_PER_PROCESS;
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            synchronized (lock) {
                if (closed) return;
                try {
                    binder.linkToDeath(this, 0);
                } catch (RemoteException error) {
                    return; // dead already: onServiceDisconnected follows
                }
                IWidgetEngine connected = IWidgetEngine.Stub.asInterface(binder);
                try {
                    // Before any other call: the engine's files open through it (Android 10+).
                    connected.files(WidgetFileGate.instance());
                } catch (RemoteException error) {
                    return; // dead already: onServiceDisconnected follows
                } catch (RuntimeException error) {
                    // A process whose library did not load (WidgetEngineService#NO_LIBRARY), or any other refusal:
                    // given up, and its waiting session fails.
                    String message = error.getMessage();
                    if (message != null && message.startsWith(WidgetEngineService.NO_LIBRARY)) off(WidgetEngineService.NO_LIBRARY, message);
                    close(this);
                    return;
                }
                engine = connected;
                if (BuildVars.LOGS_ENABLED)
                    android.util.Log.d("WidgetEngine", "process " + id + " up in " + (SystemClock.uptimeMillis() - startedAt) + " ms"
                            + (fromZygote ? " (app zygote)" : ""));
                if (warm) {
                    try {
                        connected.warmup();
                    } catch (RemoteException ignored) {
                    }
                }
                lock.notifyAll();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            lost(this, "died");
        }

        @Override
        public void onBindingDied(ComponentName name) {
            lost(this, "died");
        }

        @Override
        public void onNullBinding(ComponentName name) {
            lost(this, "no binding");
        }

        @Override
        public void binderDied() {
            lost(this, "died");
        }
    }

    // Guarded by `lock`: a new process, bound; it is up when its `engine` is.
    private EngineProcess start(boolean warm) {
        checkLibrary();
        if (unsupported != null) throw new IllegalStateException(unsupported);
        boolean zygote = forked && debugForked;
        boolean shared = maxProcesses() <= 1;
        EngineProcess created = new EngineProcess(++nextProcess, zygote, shared);
        created.warm = warm;
        Intent intent = new Intent(context, zygote ? WidgetEngineService.Forked.class : WidgetEngineService.class);
        intent.putExtra(WidgetEngineService.EXTRA_SHARED, shared);
        if (BuildVars.DEBUG_PRIVATE_VERSION && debugNoFilter) intent.putExtra("noFilter", true);
        // BIND_IMPORTANT: the engine runs at the client's scheduling group (top-app while the chat is shown), not
        // in `foreground`, where a weak phone keeps it on its slow cores and a press's claim comes too late.
        int flags = Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT;
        boolean bound;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                // The binding's calls come on a binder thread at once: a busy UI thread (a chat that opens) does not
                // hold a process's first session back. Each instance name is a service and a process of its own, never
                // one the system is still taking down (see `settledAt`).
                bound = context.bindIsolatedService(intent, flags, "w" + created.id, DIRECT, created);
            } else {
                bound = context.bindService(intent, created, flags);
            }
        } catch (RuntimeException error) {
            FileLog.e(error);
            bound = false;
        }
        if (!bound) {
            try {
                context.unbindService(created);
            } catch (RuntimeException ignored) {
            }
            if (zygote) {
                // Not from the app zygote on this device: plainly from now on.
                forked = false;
                return start(warm);
            }
            throw new IllegalStateException("Widget engine service is unavailable");
        }
        processes.add(created);
        return created;
    }

    /**
     * Guarded by `lock`: an engine process loads libtwidget.so from the app's native library directory alone. Where
     * an install lacks it there (the client's own library still loads, from the APK: NativeLoader), no process is
     * started for nothing. A build that loads its libraries from the APK (no extraction) has no file to look for: its
     * processes say it themselves (onServiceConnected).
     */
    private void checkLibrary() {
        if (libraryChecked || context == null) return;
        libraryChecked = true;
        try {
            ApplicationInfo info = context.getApplicationInfo();
            if ((info.flags & ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS) != 0 && info.nativeLibraryDir != null
                    && !new File(info.nativeLibraryDir, "libtwidget.so").isFile()) {
                off(WidgetEngineService.NO_LIBRARY, WidgetEngineService.NO_LIBRARY + ": no libtwidget.so in " + info.nativeLibraryDir);
            }
        } catch (RuntimeException error) {
            FileLog.e(error);
        }
    }

    /** Guarded by `lock`: no session can be made here (`reason`, the message every create fails with), for this run. */
    private void off(String reason, String details) {
        if (unsupported != null) return;
        unsupported = reason;
        // A missing library is the install's, and the loader's text says why: reported (once a run), as a crash
        // would have been.
        if (WidgetEngineService.NO_LIBRARY.equals(reason)) FileLog.e(new IllegalStateException("widgets are off: " + details));
        else FileLog.e("widgets are off: " + details);
        for (EngineProcess other : new ArrayList<>(processes)) {
            if (other.live == 0) close(other);
        }
    }

    // Guarded by `lock`: the process kept ready, when one is wanted and missing.
    private void topUp() {
        if (context == null || !kept || !foreground || debugNoSpare) return;
        checkLibrary();
        if (unsupported != null) return;
        int max = maxProcesses();
        try {
            long now = SystemClock.elapsedRealtime();
            if (Build.VERSION.SDK_INT < 29 && now < settledAt) {
                main.removeCallbacks(refill);
                main.postDelayed(refill, settledAt - now + 20);
                return;
            }
            // A process that dies before any session (SPARE_FAILURES in a row) is not started again ahead of one
            // until SPARE_RETRY_MS have passed: otherwise one that cannot start on a device is started every second.
            boolean mayStart = spareFailures < SPARE_FAILURES || now >= spareRetryAt;
            if (max <= 1) {
                if (processes.isEmpty() && mayStart) start(true);
                return;
            }
            int wanted = now < expectUntil ? expected : 1;
            while (spares.size() < wanted && processes.size() < max && mayStart) {
                spares.add(start(true));
            }
        } catch (RuntimeException error) {
            FileLog.e(error);
        }
    }

    /**
     * Guarded by `lock`: the process for a new session of the bot `key` (0: unknown, a process to itself), which it
     * now counts as one being made; null when each process shows another bot's widget (the caller waits). `evicted`
     * gets the sessions of a process taken for it, to be told once the lock is let go.
     */
    private EngineProcess acquire(long key, ArrayList<Client> evicted) {
        int max = maxProcesses();
        EngineProcess process = null;
        if (max > 1) {
            // The process this bot's last widget left a moment ago.
            if (key != 0) {
                for (EngineProcess candidate : processes) {
                    if (candidate.live == 0 && candidate.used && candidate.key == key && candidate.engine != null) {
                        process = candidate;
                        break;
                    }
                }
            }
            if (process == null && !spares.isEmpty()) {
                // One that is up before one that still starts.
                process = spares.get(0);
                for (EngineProcess candidate : spares) {
                    if (candidate.engine != null) {
                        process = candidate;
                        break;
                    }
                }
                spares.remove(process);
            }
            if (process == null) {
                // A new one; another bot's idle process makes room for it.
                if (processes.size() >= max) {
                    for (EngineProcess candidate : processes) {
                        if (candidate.live == 0 && candidate.used) {
                            close(candidate);
                            break;
                        }
                    }
                }
                if (processes.size() < max) process = start(false);
            }
            if (process == null && key != 0) {
                // The cap: with the bot's other widgets, where the fewest are.
                for (EngineProcess candidate : processes) {
                    if (candidate.used && candidate.key == key && !candidate.full() && (process == null || candidate.live < process.live))
                        process = candidate;
                }
            }
            if (process == null) {
                // Never into another bot's process: one is taken from widgets nobody looks at, or from a bot with several.
                EngineProcess victim = victim();
                if (victim == null) return null;
                Iterator<Map.Entry<Long, Client>> it = clients.entrySet().iterator();
                while (it.hasNext()) {
                    Client client = it.next().getValue();
                    if (client.process == victim) {
                        evicted.add(client);
                        it.remove();
                    }
                }
                if (BuildVars.LOGS_ENABLED)
                    android.util.Log.d("WidgetEngine", "process " + victim.id + " with " + victim.live + " sessions makes room for another bot");
                close(victim);
                process = start(false);
            }
        } else {
            // One process for all: a shared one, or one bound when there were several that still has room.
            for (EngineProcess candidate : processes) {
                if (!candidate.full()) {
                    process = candidate;
                    break;
                }
            }
            if (process == null) {
                // On the session's own thread: it may wait (WidgetSandboxSession#start is never on UI).
                long wait;
                while (Build.VERSION.SDK_INT < 29 && (wait = settledAt - SystemClock.elapsedRealtime()) > 0) {
                    try {
                        lock.wait(wait);
                    } catch (InterruptedException interrupted) {
                        throw new IllegalStateException("Widget engine did not start");
                    }
                    if (!processes.isEmpty()) return acquire(key, evicted);
                }
                process = start(false);
            }
        }
        main.removeCallbacks(process.idle);
        if (!process.used) process.key = key;
        else if (process.key != key) process.key = 0;
        process.used = true;
        process.live++;
        process.creating++;
        return process;
    }

    /**
     * Guarded by `lock`: at the cap, the process to take for a bot that has none. One whose widgets are all off
     * screen first. Else one of a bot that holds several, the one with the fewest widgets. Null when every process
     * shows a different bot's widget, or a session is still being made in each of the others.
     */
    private EngineProcess victim() {
        EngineProcess hidden = null, extra = null;
        for (EngineProcess candidate : processes) {
            if (!candidate.used || candidate.live == 0 || candidate.creating > 0) continue;
            boolean shown = false;
            for (Client client : clients.values()) {
                if (client.process == candidate && client.backend.session().shown()) {
                    shown = true;
                    break;
                }
            }
            if (!shown) {
                if (hidden == null || candidate.live < hidden.live) hidden = candidate;
                continue;
            }
            if (candidate.key == 0) continue;
            int owned = 0;
            for (EngineProcess other : processes) {
                if (other.used && other.key == candidate.key) owned++;
            }
            if (owned > 1 && (extra == null || candidate.live < extra.live)) extra = candidate;
        }
        return hidden != null ? hidden : extra;
    }

    // Guarded by `lock`: one session of `process` ended.
    private void release(EngineProcess process) {
        if (process.closed || --process.live > 0) return;
        // A session that waits for a process (acquire) may have this one, or its place.
        lock.notifyAll();
        main.removeCallbacks(process.idle);
        if (maxProcesses() <= 1) {
            if (!(kept && foreground)) main.postDelayed(process.idle, IDLE_UNBIND_MS);
        } else if (process.key != 0) {
            main.postDelayed(process.idle, REUSE_MS);
        } else {
            close(process);
            topUp();
        }
    }

    // Guarded by `lock`: `process` given up; unbound, the system kills an isolated process at once.
    private void close(EngineProcess process) {
        if (process.closed) return;
        process.closed = true;
        if (process.engine != null && process.engine.asBinder().isBinderAlive()) settledAt = SystemClock.elapsedRealtime() + SETTLE_MS;
        process.engine = null;
        processes.remove(process);
        spares.remove(process);
        main.removeCallbacks(process.idle);
        try {
            context.unbindService(process);
        } catch (RuntimeException ignored) {
        }
        lock.notifyAll();
    }

    /**
     * `process` is gone or given up (`why`, null when a debug run asked): its sessions are told, and it is unbound.
     * The system does not bring an isolated service back for a binding it keeps on every device (on MIUI 14 and One UI
     * no widget started again until the app restarted), so a dead binding is never waited on: the next session, or
     * the spare, binds afresh.
     */
    private void lost(EngineProcess process, String why) {
        ArrayList<Client> dead = new ArrayList<>();
        synchronized (lock) {
            if (process.closed) return;
            Iterator<Map.Entry<Long, Client>> it = clients.entrySet().iterator();
            while (it.hasNext()) {
                Client client = it.next().getValue();
                if (client.process == process) {
                    dead.add(client);
                    it.remove();
                }
            }
            if (why != null) {
                if (process.engine == null && process.fromZygote) forked = false; // never came up from the app zygote
                if (!process.used && ++spareFailures >= SPARE_FAILURES) spareRetryAt = SystemClock.elapsedRealtime() + SPARE_RETRY_MS;
            }
            close(process);
            topUp();
        }
        if (why != null) logExit(process, why, dead.size());
        for (Client client : dead) client.backend.session().onEngineDied();
    }

    // Why the process ended, for the log: the system's record of it (Android 11), which comes a moment after the death.
    private void logExit(EngineProcess process, String why, int sessions) {
        String line = "widget engine process " + process.id + " " + why + " with " + sessions + " sessions";
        android.util.Log.w("WidgetEngine", line);
        if (Build.VERSION.SDK_INT < 30 || process.pid == 0 || context == null) {
            FileLog.d(line);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            String reason = "";
            try {
                ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                List<android.app.ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), process.pid, 1);
                if (!exits.isEmpty()) {
                    android.app.ApplicationExitInfo exit = exits.get(0);
                    reason = ": exit reason " + exit.getReason() + ", status " + exit.getStatus() + ", " + exit.getDescription()
                            + ", rss " + (exit.getRss() >> 10) + " MB";
                }
            } catch (Exception ignored) {
            }
            android.util.Log.w("WidgetEngine", "process " + process.id + reason);
            FileLog.d(line + reason);
        }, 700);
    }

    @Override
    long create(Context context, String html, String theme, float width, float density,
            int cpuMultiplier, String locale, String storage, String sdk, String stoppedLabel, boolean visible,
            WidgetSandboxBackend backend) throws Exception {
        String off = unsupported;
        if (off != null) throw new IllegalStateException(off);
        long start = SystemClock.uptimeMillis();
        long key = backend.session().processKey;
        EngineProcess process = null;
        IWidgetEngine engine = null;
        boolean cold = false;
        ArrayList<Client> evicted = new ArrayList<>();
        try {
            synchronized (lock) {
                if (this.context == null) this.context = context.getApplicationContext();
                // A process that goes while it is waited for (the app zygote's first, where there is none) is tried once more.
                for (int attempt = 0; attempt < 2 && engine == null; attempt++) {
                    if (unsupported != null) throw new IllegalStateException(unsupported);
                    long deadline = SystemClock.elapsedRealtime() + BIND_TIMEOUT_MS;
                    // Every process shows another bot's widget: until one is hidden or closed.
                    while ((process = acquire(key, evicted)) == null) {
                        long left = deadline - SystemClock.elapsedRealtime();
                        if (left <= 0) throw new IllegalStateException("Widget engine: every process shows another bot's widget");
                        lock.wait(Math.min(left, 500));
                    }
                    cold |= process.engine == null;
                    while (process.engine == null && !process.closed) {
                        long left = deadline - SystemClock.elapsedRealtime();
                        if (left <= 0) break;
                        lock.wait(left);
                    }
                    engine = process.engine;
                    if (engine == null) {
                        process.creating--;
                        if (!process.closed) {
                            // A stuck binding is not waited on again.
                            if (process.fromZygote) forked = false;
                            close(process);
                        }
                    }
                }
                if (engine == null) throw new IllegalStateException("Widget engine did not start");
            }
        } finally {
            // Their process went to this session's bot: not their fault, and those on screen start again at once.
            for (Client client : evicted) client.backend.session().onEngineEvicted();
        }
        long bound = SystemClock.uptimeMillis() - start;
        // The next spare, once this session is on its way: starting a process now would take time from it.
        main.removeCallbacks(refill);
        main.postDelayed(refill, REFILL_MS);
        Client client = new Client(process, backend);
        final EngineProcess made = process;
        // An engine that takes the call and never answers it would hold this thread for good.
        Runnable stuck = () -> lost(made, "did not make a session in " + CREATE_TIMEOUT_MS + " ms");
        main.postDelayed(stuck, CREATE_TIMEOUT_MS);
        long nativeId;
        try {
            if (BuildVars.DEBUG_PRIVATE_VERSION) engine.debug(conformance, attackScan, limits);
            nativeId = engine.create(utf8(html), utf8(theme), width, density, cpuMultiplier, utf8(locale),
                    utf8(storage), utf8(sdk), utf8(stoppedLabel), visible, client);
        } catch (Exception error) {
            String message = error instanceof IllegalStateException ? error.getMessage() : null;
            synchronized (lock) {
                process.creating--;
                release(process);
                if (WidgetEngineService.NO_FILTER.equals(message)) {
                    off(WidgetEngineService.NO_FILTER, "the kernel has no seccomp filter for the engine's process");
                } else if (message != null && message.startsWith(WidgetEngineService.NO_LIBRARY)) {
                    off(WidgetEngineService.NO_LIBRARY, message);
                }
            }
            throw error;
        } finally {
            main.removeCallbacks(stuck);
        }
        client.nativeId = nativeId;
        if (BuildVars.LOGS_ENABLED)
            android.util.Log.d("WidgetEngine", "create " + (SystemClock.uptimeMillis() - start) + " ms in process " + process.id
                    + (cold ? " (" + bound + " ms to its start)" : ""));
        long id = nextId.incrementAndGet();
        clients.put(id, client);
        boolean died;
        synchronized (lock) {
            process.creating--;
            spareFailures = 0;
            // Died between the call and the put: lost() did not see this session.
            died = process.closed && clients.remove(id) != null;
        }
        if (died) backend.session().onEngineDied();
        return id;
    }

    @Override
    void destroy(long session) {
        Client client = clients.remove(session);
        if (client == null) return;
        IWidgetEngine engine = client.process.engine;
        if (engine != null) {
            try {
                engine.destroy(client.nativeId);
            } catch (RemoteException ignored) {
            }
        }
        synchronized (lock) {
            release(client.process);
        }
    }

    @Override
    void hung(long session) {
        Client client = clients.get(session);
        if (client != null) lost(client.process, "did not answer a tick");
    }

    private interface Call {
        void run(IWidgetEngine engine, long session) throws RemoteException;
    }

    private interface Body<T> {
        T run() throws Exception;
    }

    // Oneway: never waits for the engine. A dead one is told through lost().
    private void call(long session, Call call) {
        Client client = clients.get(session);
        IWidgetEngine engine = client == null ? null : client.process.engine;
        if (engine == null) return;
        try {
            call.run(engine, client.nativeId);
        } catch (RemoteException ignored) {
        }
    }

    @Override
    void visible(long session, boolean visible) {
        call(session, (e, id) -> e.visible(id, visible));
    }

    @Override
    void theme(long session, byte[] theme) {
        call(session, (e, id) -> e.theme(id, theme));
    }

    @Override
    void width(long session, float width) {
        call(session, (e, id) -> e.width(id, width));
    }

    @Override
    void data(long session, byte[] data) {
        call(session, (e, id) -> e.data(id, data));
    }

    @Override
    void safeArea(long session, byte[] area) {
        call(session, (e, id) -> e.safeArea(id, area));
    }

    @Override
    void answerRequest(long session, long request, int failure, byte[] result) {
        call(session, (e, id) -> e.answerRequest(id, request, failure, result));
    }

    @Override
    void repaint(long session) {
        call(session, IWidgetEngine::repaint);
    }

    @Override
    void tick(long session, float timeMs, boolean frame, boolean animate, boolean paint) {
        call(session, (e, id) -> e.tick(id, timeMs, frame, animate, paint));
    }

    @Override
    void touch(long session, int action, float x, float y, int pointer, boolean primary, boolean mouse, int modifiers,
            int button) {
        call(session, (e, id) -> e.touch(id, action, x, y, pointer, primary, mouse, modifiers, button));
    }

    @Override
    void hover(long session, int action, float x, float y, int modifiers) {
        call(session, (e, id) -> e.hover(id, action, x, y, modifiers));
    }

    /**
     * One session's calls from the engine, on binder threads, into its WidgetSandboxBackend as the native engine makes
     * them in-process. The other side may be compromised widget code: every argument is checked or fails safely here
     * (and in WidgetSandboxBackend, WidgetGate), and failures go back as IllegalStateException, which fails the
     * engine's call and nothing else.
     */
    private final class Client extends IWidgetEngineCallback.Stub {
        final EngineProcess process;
        final WidgetSandboxBackend backend;
        volatile long nativeId;
        private final ByteArrayOutputStream large = new ByteArrayOutputStream();
        private final Semaphore own = new Semaphore(SESSION_CALLS);
        // The signals it may send now, and when that was counted (SIGNALS_PER_SECOND); guarded by `this`.
        private double signals = SIGNALS_BURST;
        private long signalsAt = SystemClock.elapsedRealtime();

        private synchronized boolean signalAllowed() {
            long now = SystemClock.elapsedRealtime();
            signals = Math.min(SIGNALS_BURST, signals + (now - signalsAt) * (SIGNALS_PER_SECOND / 1000.0));
            signalsAt = now;
            if (signals < 1) return false;
            signals--;
            return true;
        }

        Client(EngineProcess process, WidgetSandboxBackend backend) {
            this.process = process;
            this.backend = backend;
        }

        /**
         * Every call from the engine that takes work runs here: whatever it throws, Errors too (an OutOfMemoryError,
         * a StackOverflowError), fails the engine's call as IllegalStateException and never leaves onTransact, where
         * an Error would end this process. No more than a few run at once (SESSION_CALLS, ALL_CALLS).
         */
        private <T> T guard(Body<T> body) {
            if (process.pid == 0) process.pid = Binder.getCallingPid();
            if (!own.tryAcquire()) throw new IllegalStateException("Widget engine: too many calls at once");
            try {
                if (!calls.tryAcquire()) throw new IllegalStateException("Widget engine: too many calls at once");
                try {
                    return body.run();
                } finally {
                    calls.release();
                }
            } catch (Throwable error) {
                throw new IllegalStateException(error.getClass().getSimpleName() + ": " + error.getMessage());
            } finally {
                own.release();
            }
        }

        // The large argument sent in parts before this call, or `value` itself.
        private synchronized byte[] large(byte[] value) {
            if (value != null) return value;
            byte[] whole = large.toByteArray();
            large.reset();
            return whole;
        }

        @Override
        public void part(byte[] value) {
            guard(() -> {
                synchronized (this) {
                    if (value == null || large.size() + value.length > MAX_LARGE) {
                        large.reset();
                        throw new IllegalStateException("Widget engine: argument too large");
                    }
                    large.write(value, 0, value.length);
                }
                return null;
            });
        }

        @Override
        public float[] defineFont(int id, byte[] families, float size, int weight, boolean italic, byte[] features) {
            return guard(() -> backend.defineFont(id, families, size, weight, italic, features));
        }

        @Override
        public float textWidth(int id, byte[] text) {
            return guard(() -> {
                if (text == null || text.length > MAX_TEXT) throw new IllegalArgumentException("Text too long");
                return backend.textWidth(id, text);
            });
        }

        @Override
        public void deleteFont(int id) {
            guard(() -> {
                backend.deleteFont(id);
                return null;
            });
        }

        @Override
        public void defineImage(int id, int width, int height, byte[] pixels) {
            guard(() -> {
                backend.defineImage(id, width, height, large(pixels));
                return null;
            });
        }

        @Override
        public void record(byte[] list, byte[] composition, double clock, int width, int height, float density,
                float layoutMs, int passes, int builds) {
            guard(() -> {
                byte[] whole = large(list);
                if (width < 0 || height < 0 || width > 16384 || height > 16384 || !(density > 0 && density <= 10))
                    throw new IllegalArgumentException("Frame size");
                backend.record(whole, composition == null ? new byte[] {'{', '}'} : composition, clock, width, height,
                        density, layoutMs, passes, builds);
                return null;
            });
        }

        @Override
        public void recordLayer(int index, int version, byte[] list) {
            guard(() -> {
                backend.recordLayer(index, version, large(list));
                return null;
            });
        }

        @Override
        public void selectableText(byte[] runs) {
            guard(() -> {
                backend.selectableText(large(runs));
                return null;
            });
        }

        @Override
        public void signal(int kind, byte[] message) {
            guard(() -> {
                byte[] whole = large(message);
                if (whole.length > MAX_SIGNAL) throw new IllegalArgumentException("Signal too long");
                if (!signalAllowed()) throw new IllegalStateException("Widget engine: too many signals");
                backend.signal(kind, whole);
                return null;
            });
        }

        // Flags and at most one post waiting (WidgetSandboxSession#onWorkerState), with no work to bound: outside
        // guard's count, where a refused call would lose a tick's answer. One-way calls to this object come one at a
        // time.
        @Override
        public void state(int bits, float delay) {
            try {
                backend.state(bits, delay);
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void canvasRun(int id, int width, int height, int[] ops) {
            guard(() -> {
                backend.canvasRun(id, width, height, ops == null ? new int[0] : ops);
                return null;
            });
        }

        @Override
        public byte[] canvasRead(int id, int x, int y, int width, int height) {
            return guard(() -> backend.canvasRead(id, x, y, width, height));
        }

        @Override
        public void canvasRelease(int id) {
            guard(() -> {
                backend.canvasRelease(id);
                return null;
            });
        }
    }
}
