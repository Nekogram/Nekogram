package org.telegram.messenger.simbinding;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import org.telegram.messenger.FileLog;
import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * A live Android snapshot for InputSimStatus: the ready SIM slots, whether the account's number is readable and
 * matches in them, and the network environment. Seq, trigger and check date are the caller's.
 *
 * Rules:
 * - only ready subscriptions are slots, so active_subscription_count always equals the number of slots;
 * - numbers are read only with the permission already granted, never asked for here;
 * - Matched needs a slot whose readable number is the account's; NumberMismatch needs every active slot readable
 *   and none matching, so an unreadable account SIM next to a foreign one is never reported as a mismatch;
 * - a transitional SIM state (PIN, not ready, unknown) gives no snapshot at all: it is neither absence nor presence;
 * - the anchor (the subscription this device bound) keeps continuity when the number can't be read.
 */
final class SimStatusReader {

    static final class Result {
        /** status, slots, count, matched subscription, ambiguous, env; fresh, seq, trigger and date are unset. */
        final TLGen_InputSimStatus status;
        /** The SIM state is between definite states: retry later instead of reporting. */
        final boolean transitional;

        Result(TLGen_InputSimStatus status, boolean transitional) {
            this.status = status;
            this.transitional = transitional;
        }

        int matchedSubscriptionId() {
            return status != null && (status.flags & TLObject.FLAG_1) != 0 ? status.matched_subscription_id : -1;
        }

        boolean isMatched() {
            return status != null && status.status == TLGen_SimMatchStatus.simMatchStatusMatched;
        }
    }

    private static final int MAX_SLOTS = 8;
    private static final int CARRIER_MAX_BYTES = 32;
    private static final int MIN_NUMBER_DIGITS = 7;

    private SimStatusReader() {
    }

    /** The runtime permission that lets the number of a SIM be read on this Android version. */
    static String numberPermission() {
        // before Android 10 the slot subscription ids also need READ_PHONE_STATE, and it covers the number there
        return Build.VERSION.SDK_INT >= 29 ? Manifest.permission.READ_PHONE_NUMBERS : Manifest.permission.READ_PHONE_STATE;
    }

    static boolean hasNumberPermission(Context context) {
        return context.checkSelfPermission(numberPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * @param accountPhone the account's number, digits only
     * @param anchorSubId  the subscription bound on this device, -1 when unknown
     */
    @SuppressLint("MissingPermission")
    static Result read(Context context, String accountPhone, int anchorSubId) {
        final TLGen_InputSimStatus s = new TLGen_InputSimStatus();
        s.env = readEnvironment(context);
        if (!SimInfoReader.hasTelephony(context)) {
            s.status = TLGen_SimMatchStatus.simMatchStatusUnsupported;
            setCount(s, 0);
            return new Result(s, false);
        }
        try {
            final TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) {
                return new Result(null, true);
            }
            final int slotCount = Math.min(MAX_SLOTS, Math.max(1, Build.VERSION.SDK_INT >= 30 ? tm.getActiveModemCount() : tm.getPhoneCount()));
            final boolean numberAllowed = hasNumberPermission(context);
            final boolean phoneStateAllowed = SimInfoReader.hasPhoneStatePermission(context);
            final List<SubscriptionInfo> infos = phoneStateAllowed ? activeSubscriptions(context) : null;
            final int dataSubId = Build.VERSION.SDK_INT >= 24 ? SubscriptionManager.getDefaultDataSubscriptionId() : -1;

            final ArrayList<TLGen_InputSimSlot> slots = new ArrayList<>();
            int absent = 0, transitional = 0, unknown = 0;
            for (int slot = 0; slot < slotCount; slot++) {
                final int state;
                if (Build.VERSION.SDK_INT >= 26) {
                    state = tm.getSimState(slot);
                } else if (slot == 0) {
                    state = tm.getSimState();
                } else {
                    // the state of a second slot can't be read before Android 8; the subscription list fills it in
                    state = infoOfSlot(infos, slot) != null ? TelephonyManager.SIM_STATE_READY : TelephonyManager.SIM_STATE_UNKNOWN;
                    if (state == TelephonyManager.SIM_STATE_UNKNOWN) {
                        // with the list readable a slot that isn't in it is empty; without the permission nothing is known of it
                        if (phoneStateAllowed) {
                            absent++;
                        } else {
                            unknown++;
                        }
                        continue;
                    }
                }
                if (state == TelephonyManager.SIM_STATE_ABSENT) {
                    absent++;
                    continue;
                }
                if (state != TelephonyManager.SIM_STATE_READY) {
                    transitional++;
                    continue;
                }
                final TLGen_InputSimSlot item = new TLGen_InputSimSlot();
                item.slot_index = slot;
                if (Build.VERSION.SDK_INT >= 26 || slot == 0) {
                    item.sim_state = state;
                    item.flags |= TLObject.FLAG_7;
                }
                final SubscriptionInfo info = infoOfSlot(infos, slot);
                int subId = Build.VERSION.SDK_INT >= 29 ? SimInfoReader.subscriptionIdOfSlot(context, slot) : -1;
                if (subId <= 0 && info != null) {
                    subId = info.getSubscriptionId();
                }
                if (subId > 0) {
                    item.subscription_id = subId;
                    item.flags |= TLObject.FLAG_0;
                    item.data_default = subId == dataSubId;
                }
                if (info != null && Build.VERSION.SDK_INT >= 28) {
                    item.embedded = info.isEmbedded();
                }
                final TelephonyManager subTm = subId > 0 && Build.VERSION.SDK_INT >= 24 ? tm.createForSubscriptionId(subId) : (slotCount == 1 ? tm : null);
                if (subTm != null) {
                    item.home_mcc_mnc = mccMnc(safe(subTm::getSimOperator));
                    item.carrier = carrier(safe(subTm::getSimOperatorName));
                }
                if (numberAllowed && subId > 0) {
                    final String number = readNumber(context, subTm, subId, info);
                    if (number != null) {
                        item.number_readable = true;
                        item.number_matches = numbersMatch(number, accountPhone);
                    }
                }
                slots.add(item);
            }

            if (slots.isEmpty()) {
                // a slot that can't be read may hold the SIM: no card is told only when every slot is seen empty
                if (transitional > 0 || unknown > 0 || absent == 0) {
                    return new Result(null, true);
                }
                s.status = TLGen_SimMatchStatus.simMatchStatusSimMissing;
                setCount(s, 0);
                return new Result(s, false);
            }

            s.slots = slots;
            setCount(s, slots.size());
            classify(s, slots, numberAllowed, anchorSubId);
            return new Result(s, false);
        } catch (Throwable e) {
            FileLog.e(e);
            return new Result(null, true);
        }
    }

    /** A status that claims nothing about the SIM, for a request that can't wait for a definite state. */
    static TLGen_InputSimStatus unknown(Context context) {
        final TLGen_InputSimStatus s = new TLGen_InputSimStatus();
        s.status = TLGen_SimMatchStatus.simMatchStatusUnsupported;
        s.env = readEnvironment(context);
        setCount(s, 0);
        return s;
    }

    private static void classify(TLGen_InputSimStatus s, ArrayList<TLGen_InputSimSlot> slots, boolean numberAllowed, int anchorSubId) {
        TLGen_InputSimSlot matched = null, anchor = null;
        int readable = 0, withId = 0;
        for (TLGen_InputSimSlot slot : slots) {
            final boolean hasId = (slot.flags & TLObject.FLAG_0) != 0;
            if (hasId) {
                withId++;
                if (slot.subscription_id == anchorSubId) {
                    anchor = slot;
                }
            }
            if (slot.number_readable) {
                readable++;
            }
            if (slot.number_matches && (matched == null || slot == anchor)) {
                matched = slot;
            }
        }
        if (!numberAllowed) {
            s.status = TLGen_SimMatchStatus.simMatchStatusNoPermission;
            setAnchor(s, slots, anchor, withId, anchorSubId > 0);
        } else if (matched != null) {
            s.status = TLGen_SimMatchStatus.simMatchStatusMatched;
            s.matched_subscription_id = matched.subscription_id;
            s.flags |= TLObject.FLAG_1;
        } else if (readable == slots.size()) {
            s.status = TLGen_SimMatchStatus.simMatchStatusNumberMismatch;
            if (anchor != null) {
                s.matched_subscription_id = anchor.subscription_id;
                s.flags |= TLObject.FLAG_1;
            }
        } else {
            // some SIM doesn't tell its number: it may be the account's one
            s.status = TLGen_SimMatchStatus.simMatchStatusNoNumberOnSim;
            if (anchor != null && !anchor.number_readable) {
                s.matched_subscription_id = anchor.subscription_id;
                s.flags |= TLObject.FLAG_1;
            } else if (anchorSubId <= 0) {
                TLGen_InputSimSlot only = null;
                int unreadable = 0;
                for (TLGen_InputSimSlot slot : slots) {
                    if (!slot.number_readable) {
                        unreadable++;
                        only = slot;
                    }
                }
                if (unreadable == 1 && (only.flags & TLObject.FLAG_0) != 0) {
                    s.matched_subscription_id = only.subscription_id;
                    s.flags |= TLObject.FLAG_1;
                } else {
                    s.ambiguous = unreadable > 1;
                }
            }
        }
    }

    /**
     * Continuity without a readable number: the anchor, else the only subscription, else ambiguous. A bound
     * subscription that is gone leaves no continuity, so another SIM is never named in its place.
     */
    private static void setAnchor(TLGen_InputSimStatus s, ArrayList<TLGen_InputSimSlot> slots, TLGen_InputSimSlot anchor, int withId, boolean anchorKnown) {
        if (anchor != null) {
            s.matched_subscription_id = anchor.subscription_id;
            s.flags |= TLObject.FLAG_1;
        } else if (anchorKnown) {
            return;
        } else if (slots.size() == 1 && withId == 1) {
            s.matched_subscription_id = slots.get(0).subscription_id;
            s.flags |= TLObject.FLAG_1;
        } else if (slots.size() > 1) {
            s.ambiguous = true;
        }
    }

    private static void setCount(TLGen_InputSimStatus s, int count) {
        s.active_subscription_count = count;
        s.flags |= TLObject.FLAG_4;
    }

    static boolean numbersMatch(String simNumber, String accountPhone) {
        final String a = stripNumber(simNumber);
        final String b = stripNumber(accountPhone);
        if (a.length() < MIN_NUMBER_DIGITS || b.length() < MIN_NUMBER_DIGITS) {
            return false;
        }
        // a SIM may keep the number without the country code or with a trunk prefix
        return a.equals(b) || (a.length() < b.length() ? b.endsWith(a) : a.endsWith(b));
    }

    private static String stripNumber(String s) {
        if (s == null) {
            return "";
        }
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(c);
            }
        }
        int start = 0;
        while (start < sb.length() && sb.charAt(start) == '0') {
            start++;
        }
        return sb.substring(start);
    }

    @SuppressLint("MissingPermission")
    private static String readNumber(Context context, TelephonyManager subTm, int subId, SubscriptionInfo info) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                final String number = sm != null ? sm.getPhoneNumber(subId) : null;
                if (!TextUtils.isEmpty(stripNumber(number))) {
                    return number;
                }
            }
            if (subTm != null) {
                final String number = subTm.getLine1Number();
                if (!TextUtils.isEmpty(stripNumber(number))) {
                    return number;
                }
            }
            if (info != null && Build.VERSION.SDK_INT < 33) {
                final String number = info.getNumber();
                if (!TextUtils.isEmpty(stripNumber(number))) {
                    return number;
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    @SuppressLint("MissingPermission")
    private static List<SubscriptionInfo> activeSubscriptions(Context context) {
        try {
            final SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            return sm != null ? sm.getActiveSubscriptionInfoList() : null;
        } catch (Throwable e) {
            return null;
        }
    }

    private static SubscriptionInfo infoOfSlot(List<SubscriptionInfo> infos, int slot) {
        if (infos == null) {
            return null;
        }
        for (SubscriptionInfo info : infos) {
            if (info.getSimSlotIndex() == slot) {
                return info;
            }
        }
        return null;
    }

    @SuppressLint("MissingPermission")
    static TLGen_InputSimEnvironment readEnvironment(Context context) {
        final TLGen_InputSimEnvironment env = new TLGen_InputSimEnvironment();
        try {
            final ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            final Network network = cm != null ? cm.getActiveNetwork() : null;
            final NetworkCapabilities caps = network != null ? cm.getNetworkCapabilities(network) : null;
            if (caps != null) {
                env.wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                env.cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                env.vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
            }
        } catch (Throwable ignore) {
        }
        try {
            env.airplane = Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        } catch (Throwable ignore) {
        }
        try {
            final TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null && !env.airplane) {
                env.roaming = tm.isNetworkRoaming();
                env.network_mcc_mnc = mccMnc(tm.getNetworkOperator());
            }
        } catch (Throwable ignore) {
        }
        return env;
    }

    private static String mccMnc(String value) {
        return value != null && value.matches("[0-9]{5,6}") ? value : null;
    }

    /** At most 32 stored bytes, cut on a character boundary. */
    private static String carrier(String value) {
        if (TextUtils.isEmpty(value)) {
            return null;
        }
        String s = value.trim();
        while (!s.isEmpty() && s.getBytes(StandardCharsets.UTF_8).length > CARRIER_MAX_BYTES) {
            s = s.substring(0, s.offsetByCodePoints(s.length(), -1));
        }
        return s.isEmpty() ? null : s;
    }

    private interface StringSource {
        String get();
    }

    private static String safe(StringSource source) {
        try {
            return source.get();
        } catch (Throwable e) {
            return null;
        }
    }
}
