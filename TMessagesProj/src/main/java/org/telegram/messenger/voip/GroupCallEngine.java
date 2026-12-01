package org.telegram.messenger.voip;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.MessagesController;

/**
 * The tgcalls engine of a group call (video chats, conferences, RTC live stories), chosen per call:
 * "reference" (GroupInstanceReferenceImpl, on WebRTC's PeerConnection, the default) or "custom"
 * (GroupInstanceCustomImpl, the engine the app used before), by AppGlobalConfig.groupCallEngine so a
 * server config can roll the calls back.
 */
public final class GroupCallEngine {

    public static final String NAME_REFERENCE = "reference";
    public static final String NAME_CUSTOM = "custom";

    /** Debug override of the config value (debug settings), empty = server value. */
    public static final String DEBUG_OVERRIDE_KEY = "dbg_group_call_engine";

    private GroupCallEngine() {
    }

    /** Whether a group call started now runs on the reference engine; an unknown value is the default. */
    public static boolean isReference(int account) {
        return !NAME_CUSTOM.equals(getName(account));
    }

    public static String getName(int account) {
        final String override = getDebugOverride();
        if (!TextUtils.isEmpty(override)) {
            return override;
        }
        return MessagesController.getInstance(account).config.groupCallEngine.get();
    }

    public static String getDebugOverride() {
        return MessagesController.getGlobalMainSettings().getString(DEBUG_OVERRIDE_KEY, "");
    }

    public static void setDebugOverride(String value) {
        final SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
        if (TextUtils.isEmpty(value)) {
            editor.remove(DEBUG_OVERRIDE_KEY);
        } else {
            editor.putString(DEBUG_OVERRIDE_KEY, value);
        }
        editor.apply();
    }
}
