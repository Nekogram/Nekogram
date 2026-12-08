package org.telegram.messenger.simbinding;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import org.telegram.messenger.FileLog;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.tl.TL_account;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the SIM cards of the device without runtime permissions (SIM states per slot, subscription ids,
 * carrier names); with READ_PHONE_STATE granted the active subscription list fills gaps on old systems.
 *
 * The result is deliberately three-way: only a definitive absence is ABSENT, every transitional or unreadable
 * state (not ready, PIN/PUK, boot, some airplane modes) is UNKNOWN and must never be reported as a missing SIM.
 */
public final class SimInfoReader {

    public static final int STATUS_UNKNOWN = 0;
    public static final int STATUS_PRESENT = 1;
    public static final int STATUS_ABSENT = 2;
    /** The device has no telephony at all (tablet, TV, Chromebook): it can never hold the account's SIM. */
    public static final int STATUS_NO_TELEPHONY = 3;

    public static final class Snapshot {
        public final int status;
        /** Subscription ids of the SIM cards that are ready, may be empty when the system doesn't tell. */
        public final int[] subIds;
        /** Carrier names, parallel to {@link #subIds}; entries may be null. */
        public final String[] carriers;
        /** Carrier of the only (or the default SMS) SIM when subscription ids are unknown. */
        public final String carrier;

        Snapshot(int status, int[] subIds, String[] carriers, String carrier) {
            this.status = status;
            this.subIds = subIds;
            this.carriers = carriers;
            this.carrier = carrier;
        }

        public boolean hasSubId(int subId) {
            for (int id : subIds) {
                if (id == subId) {
                    return true;
                }
            }
            return false;
        }

        public String carrierOf(int subId) {
            for (int i = 0; i < subIds.length; i++) {
                if (subIds[i] == subId) {
                    return carriers[i];
                }
            }
            return null;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder("sim{status=").append(status).append(", subs=[");
            for (int i = 0; i < subIds.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(subIds[i]).append(':').append(carriers[i]);
            }
            return sb.append("], carrier=").append(carrier).append('}').toString();
        }
    }

    private SimInfoReader() {
    }

    public static boolean hasTelephony(Context context) {
        try {
            return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    public static Snapshot read(Context context) {
        if (!hasTelephony(context)) {
            return new Snapshot(STATUS_NO_TELEPHONY, new int[0], new String[0], null);
        }
        try {
            final TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) {
                return new Snapshot(STATUS_UNKNOWN, new int[0], new String[0], null);
            }
            final int slots;
            if (Build.VERSION.SDK_INT >= 30) {
                slots = tm.getActiveModemCount();
            } else {
                slots = tm.getPhoneCount();
            }
            int ready = 0, absent = 0;
            final ArrayList<Integer> ids = new ArrayList<>();
            final ArrayList<String> names = new ArrayList<>();
            for (int slot = 0; slot < Math.max(1, slots); slot++) {
                final int state;
                if (Build.VERSION.SDK_INT >= 26) {
                    state = tm.getSimState(slot);
                } else if (slot == 0) {
                    state = tm.getSimState();
                } else {
                    state = TelephonyManager.SIM_STATE_UNKNOWN;
                }
                if (state == TelephonyManager.SIM_STATE_ABSENT) {
                    absent++;
                } else if (state == TelephonyManager.SIM_STATE_READY) {
                    ready++;
                    if (Build.VERSION.SDK_INT >= 29) {
                        final int subId = subscriptionIdOfSlot(context, slot);
                        if (subId >= 0 && !ids.contains(subId)) {
                            ids.add(subId);
                            names.add(carrierOf(tm, subId));
                        }
                    }
                }
            }
            if (ready > 0 && ids.isEmpty()) {
                fillFromSubscriptionList(context, tm, ids, names);
            }
            if (ready == 1 && ids.isEmpty() && Build.VERSION.SDK_INT >= 24) {
                final int subId = SubscriptionManager.getDefaultSmsSubscriptionId();
                if (subId >= 0) {
                    ids.add(subId);
                    names.add(carrierOf(tm, subId));
                }
            }
            final int status;
            if (ready > 0) {
                status = STATUS_PRESENT;
            } else if (absent >= Math.max(1, slots) && !isAirplaneModeOn(context)) {
                status = STATUS_ABSENT;
            } else {
                status = STATUS_UNKNOWN;
            }
            final int[] subIds = new int[ids.size()];
            final String[] carriers = new String[ids.size()];
            for (int i = 0; i < subIds.length; i++) {
                subIds[i] = ids.get(i);
                carriers[i] = names.get(i);
            }
            String carrier = null;
            if (status == STATUS_PRESENT) {
                carrier = subIds.length > 0 ? carriers[0] : emptyToNull(tm.getSimOperatorName());
            }
            return new Snapshot(status, subIds, carriers, carrier);
        } catch (Throwable e) {
            FileLog.e(e);
            return new Snapshot(STATUS_UNKNOWN, new int[0], new String[0], null);
        }
    }

    public static boolean hasPhoneStatePermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Ready subscriptions for the diagnostics (slot, Telephony SIM state, home MCC/MNC), at most 8. Null when some
     * ready SIM has no known subscription id (no READ_PHONE_STATE on Android 9 and older): the caller then sends
     * only the count. {@code outReady[0]} gets the number of ready SIM slots in any case.
     */
    @SuppressLint("MissingPermission")
    public static ArrayList<TL_account.inputSimBindDiagnosticSubscription> readSubscriptions(Context context, int[] outReady) {
        outReady[0] = 0;
        final ArrayList<TL_account.inputSimBindDiagnosticSubscription> list = new ArrayList<>();
        if (!hasTelephony(context)) {
            return list;
        }
        try {
            final TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) {
                return null;
            }
            final int slots = Build.VERSION.SDK_INT >= 30 ? tm.getActiveModemCount() : tm.getPhoneCount();
            boolean idsUnknown = false;
            for (int slot = 0; slot < Math.max(1, slots); slot++) {
                final int state;
                if (Build.VERSION.SDK_INT >= 26) {
                    state = tm.getSimState(slot);
                } else if (slot == 0) {
                    state = tm.getSimState();
                } else {
                    idsUnknown = true;
                    continue;
                }
                if (state != TelephonyManager.SIM_STATE_READY) {
                    continue;
                }
                outReady[0]++;
                final int subId = Build.VERSION.SDK_INT >= 29 ? subscriptionIdOfSlot(context, slot) : -1;
                if (subId < 0) {
                    idsUnknown = true;
                    continue;
                }
                list.add(diagnosticSubscription(tm, subId, slot, state));
            }
            if (idsUnknown && hasPhoneStatePermission(context)) {
                final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                final List<SubscriptionInfo> infos = sm != null ? sm.getActiveSubscriptionInfoList() : null;
                if (infos != null) {
                    list.clear();
                    for (SubscriptionInfo info : infos) {
                        final int slot = info.getSimSlotIndex();
                        final int state = Build.VERSION.SDK_INT >= 26 && slot >= 0 ? tm.getSimState(slot) : -1;
                        list.add(diagnosticSubscription(tm, info.getSubscriptionId(), slot, state));
                    }
                    outReady[0] = Math.max(outReady[0], list.size());
                    idsUnknown = false;
                }
            }
            while (list.size() > 8) {
                list.remove(list.size() - 1);
            }
            outReady[0] = Math.min(outReady[0], 8);
            return idsUnknown ? null : list;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static TL_account.inputSimBindDiagnosticSubscription diagnosticSubscription(TelephonyManager tm, int subId, int slot, int state) {
        final TL_account.inputSimBindDiagnosticSubscription s = new TL_account.inputSimBindDiagnosticSubscription();
        s.subscription_id = subId;
        if (slot >= 0 && slot <= 7) {
            s.slot_index = slot;
            s.flags |= TLObject.FLAG_0;
        }
        if (state >= 0) {
            s.sim_state = state;
            s.flags |= TLObject.FLAG_1;
        }
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                // the SIM's home network, not the one it is roaming in
                final String mccMnc = tm.createForSubscriptionId(subId).getSimOperator();
                if (mccMnc != null && mccMnc.matches("[0-9]{5,6}")) {
                    s.home_mcc_mnc = mccMnc;
                }
            } catch (Throwable ignore) {
            }
        }
        return s;
    }

    private static int subscriptionIdOfSlot(Context context, int slot) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                final int id = SubscriptionManager.getSubscriptionId(slot);
                return SubscriptionManager.isValidSubscriptionId(id) ? id : -1;
            }
            final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) {
                return -1;
            }
            final int[] ids = sm.getSubscriptionIds(slot);
            return ids != null && ids.length > 0 ? ids[0] : -1;
        } catch (Throwable e) {
            return -1;
        }
    }

    @SuppressLint("MissingPermission")
    private static void fillFromSubscriptionList(Context context, TelephonyManager tm, ArrayList<Integer> ids, ArrayList<String> names) {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            final List<SubscriptionInfo> list = sm != null ? sm.getActiveSubscriptionInfoList() : null;
            if (list == null) {
                return;
            }
            for (SubscriptionInfo info : list) {
                final int subId = info.getSubscriptionId();
                if (!ids.contains(subId)) {
                    ids.add(subId);
                    final CharSequence name = info.getCarrierName();
                    names.add(name != null ? emptyToNull(name.toString()) : carrierOf(tm, subId));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static String carrierOf(TelephonyManager tm, int subId) {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                return emptyToNull(tm.createForSubscriptionId(subId).getSimOperatorName());
            }
            return emptyToNull(tm.getSimOperatorName());
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean isAirplaneModeOn(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String emptyToNull(String s) {
        return TextUtils.isEmpty(s) ? null : s;
    }
}
