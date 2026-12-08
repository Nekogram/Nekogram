package org.telegram.messenger.simbinding;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.SystemClock;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BaseController;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.tl.TL_account;

/**
 * SIM binding (India, DoT), diagnostics only: this client never binds, reports the SIM or freezes itself. It only
 * sends account.reportSimBindDiagnostics observations ({@link SimBindDiagnostics}) while the server enables them for
 * the account, at the triggers of the spec that apply without a binding: foreground, resume, background, SIM change,
 * login and logout.
 *
 * Threading: everything runs on the stage queue; {@link #getState()} may be read from any thread.
 */
public class SimBindController extends BaseController {

    private static final long SIM_DEBOUNCE_MS = 5_000;

    private static final SimBindController[] Instance = new SimBindController[UserConfig.MAX_ACCOUNT_COUNT];

    public static SimBindController getInstance(int num) {
        SimBindController local = Instance[num];
        if (local == null) {
            synchronized (SimBindController.class) {
                local = Instance[num];
                if (local == null) {
                    Instance[num] = local = new SimBindController(num);
                }
            }
        }
        return local;
    }

    private final SimBindDiagnostics diagnostics;
    /** The account's state as the server last pushed it; null until an updateSimBindState comes. */
    private volatile TL_account.simBindState state;
    /** Device time (seconds) when the state came, for cached_state_age_seconds. */
    private int stateTime;
    private Runnable pendingSimDiag;
    /** elapsedRealtime when the app went to the background, 0 before the first time. */
    private static volatile long backgroundSince;

    private SimBindController(int num) {
        super(num);
        diagnostics = new SimBindDiagnostics(num);
    }

    public TL_account.simBindState getState() {
        return state;
    }

    // region inputs

    /** updateSimBindState came in: kept only for the diagnostics. */
    public void processUpdate(TL_account.updateSimBindState update) {
        if (update == null || update.state == null) {
            return;
        }
        Utilities.stageQueue.postRunnable(() -> {
            state = update.state;
            stateTime = (int) (System.currentTimeMillis() / 1000);
        });
    }

    /** Timer tick of the account (stage queue): retries of the diagnostics upload. */
    public void onTimerTick() {
        if (!getUserConfig().isClientActivated()) {
            return;
        }
        if (diagnostics.isEnabled()) {
            ensureSimListener();
        }
        diagnostics.onTick();
    }

    /** A new authorization of this account (the controller was just cleaned up for it). */
    public void onLogin() {
        Utilities.stageQueue.postRunnable(() -> diagnostics.setPendingLogin(diagEvent(SimBindDiagnostics.TRIGGER_LOGIN)));
    }

    /** help.getAppConfig of this account was applied. */
    public void onAppConfig() {
        Utilities.stageQueue.postRunnable(diagnostics::onConfigChanged);
    }

    /**
     * Explicit logout: {@code sendLogOut} (auth.logOut) runs after one bounded diagnostics upload, or at once when
     * diagnostics are off. The local logout doesn't wait for it.
     */
    public void beforeLogout(Runnable sendLogOut) {
        final boolean enabled = diagnostics.isEnabled();
        Utilities.stageQueue.postRunnable(() -> diagnostics.beforeLogout(enabled, enabled ? diagEvent(SimBindDiagnostics.TRIGGER_LOGOUT) : null, sendLogOut));
    }

    public void cleanup() {
        Utilities.stageQueue.postRunnable(() -> {
            state = null;
            stateTime = 0;
            if (pendingSimDiag != null) {
                Utilities.stageQueue.cancelRunnable(pendingSimDiag);
                pendingSimDiag = null;
            }
            diagnostics.cleanup();
        });
    }

    /** {@code backgroundSeconds} is -1 on the first time after the start. */
    private void onForeground(int backgroundSeconds) {
        Utilities.stageQueue.postRunnable(() -> {
            if (!getUserConfig().isClientActivated() || !diagnostics.isEnabled()) {
                return;
            }
            final TL_account.inputSimBindDiagnosticEvent e = diagEvent(backgroundSeconds < 0 ? SimBindDiagnostics.TRIGGER_FOREGROUND : SimBindDiagnostics.TRIGGER_RESUME);
            if (backgroundSeconds >= 0) {
                e.background_seconds = Math.min(31_536_000, backgroundSeconds);
                e.flags |= TLObject.FLAG_2;
            }
            if (currentAccount == UserConfig.selectedAccount) {
                e.ui_event = "main_shown";
            }
            diagnostics.add(e);
        });
    }

    private void onSimEvent() {
        if (!getUserConfig().isClientActivated() || !diagnostics.isEnabled()) {
            return;
        }
        // one snapshot after the burst of state broadcasts of a change
        if (pendingSimDiag != null) {
            Utilities.stageQueue.cancelRunnable(pendingSimDiag);
        }
        pendingSimDiag = () -> {
            pendingSimDiag = null;
            diag(SimBindDiagnostics.TRIGGER_SUBSCRIPTION_CHANGED);
        };
        Utilities.stageQueue.postRunnable(pendingSimDiag, SIM_DEBOUNCE_MS);
    }

    public static void onAppForeground() {
        final long since = backgroundSince;
        final int backgroundSeconds = since == 0 ? -1 : (int) Math.max(0, (SystemClock.elapsedRealtime() - since) / 1000);
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                getInstance(a).onForeground(backgroundSeconds);
            }
        }
    }

    public static void onAppBackground() {
        backgroundSince = SystemClock.elapsedRealtime();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                final SimBindController c = getInstance(a);
                Utilities.stageQueue.postRunnable(() -> c.diag(SimBindDiagnostics.TRIGGER_BACKGROUND));
            }
        }
    }

    // endregion

    // region diagnostics

    private void diag(String trigger) {
        if (!diagnostics.isEnabled()) {
            return;
        }
        diagnostics.add(diagEvent(trigger));
    }

    /** A full local snapshot for a diagnostics event: unknown values stay absent, never zeros. */
    private TL_account.inputSimBindDiagnosticEvent diagEvent(String trigger) {
        final Context context = ApplicationLoader.applicationContext;
        final TL_account.inputSimBindDiagnosticEvent e = new TL_account.inputSimBindDiagnosticEvent();
        e.event_id = SimBindDiagnostics.newId();
        e.trigger = trigger;
        e.network = networkKind(context);
        // the device clock at the snapshot, even when it is wrong
        e.client_date = (int) (System.currentTimeMillis() / 1000);
        final long start = SystemClock.elapsedRealtime();
        final SimInfoReader.Snapshot snap = SimInfoReader.read(context);
        final int[] ready = new int[1];
        e.subscriptions = SimInfoReader.readSubscriptions(context, ready);
        e.check_duration_ms = (int) Math.min(3_600_000, SystemClock.elapsedRealtime() - start);
        e.active_subscription_count = ready[0];
        e.flags |= TLObject.FLAG_1 | TLObject.FLAG_3;
        e.sim_present = snap.status == SimInfoReader.STATUS_PRESENT;
        if (snap.status == SimInfoReader.STATUS_PRESENT) {
            e.sim = makeSimInfo(snap);
        }
        if (state != null && stateTime > 0) {
            e.cached_state_age_seconds = Math.max(0, Math.min(31_536_000, e.client_date - stateTime));
            e.flags |= TLObject.FLAG_9;
        }
        return e;
    }

    /** The SIM at the snapshot: the only ready subscription, or an ambiguous mark when there are several. */
    private static TL_account.inputSimInfo makeSimInfo(SimInfoReader.Snapshot snap) {
        final TL_account.inputSimInfo info = new TL_account.inputSimInfo();
        if (snap.subIds.length == 1) {
            info.subscription_id = snap.subIds[0];
            info.flags |= TLObject.FLAG_0;
        } else if (snap.subIds.length > 1) {
            info.ambiguous = true;
        }
        info.carrier = snap.carrier;
        if ((info.flags & TLObject.FLAG_0) == 0 && !info.ambiguous && TextUtils.isEmpty(info.carrier)) {
            return null;
        }
        return info;
    }

    private static String networkKind(Context context) {
        try {
            final ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            final Network network = cm != null ? cm.getActiveNetwork() : null;
            final NetworkCapabilities caps = network != null ? cm.getNetworkCapabilities(network) : null;
            if (caps == null) {
                return "offline";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                return "wifi";
            }
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                return "cellular";
            }
            return "other";
        } catch (Throwable e) {
            return "other";
        }
    }

    // endregion

    // region SIM events

    private static volatile boolean simListenerRegistered;

    private static void ensureSimListener() {
        if (simListenerRegistered) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (simListenerRegistered) {
                return;
            }
            simListenerRegistered = true;
            final Context context = ApplicationLoader.applicationContext;
            if (!SimInfoReader.hasTelephony(context)) {
                return;
            }
            try {
                ContextCompat.registerReceiver(context, new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        dispatchSimEvent();
                    }
                }, new IntentFilter("android.intent.action.SIM_STATE_CHANGED"), ContextCompat.RECEIVER_NOT_EXPORTED);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            try {
                final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                if (sm != null) {
                    final SubscriptionManager.OnSubscriptionsChangedListener listener = new SubscriptionManager.OnSubscriptionsChangedListener() {
                        private boolean first = true;

                        @Override
                        public void onSubscriptionsChanged() {
                            if (first) {
                                // the listener reports the current list right after registration
                                first = false;
                                return;
                            }
                            dispatchSimEvent();
                        }
                    };
                    if (Build.VERSION.SDK_INT >= 30) {
                        sm.addOnSubscriptionsChangedListener(context.getMainExecutor(), listener);
                    } else {
                        sm.addOnSubscriptionsChangedListener(listener);
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static void dispatchSimEvent() {
        Utilities.stageQueue.postRunnable(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                final SimBindController c = Instance[a];
                if (c != null) {
                    c.onSimEvent();
                }
            }
        });
    }

    // endregion
}
