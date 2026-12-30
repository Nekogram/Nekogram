package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

final class ConfigBooleanImpl extends ConfigEntry implements ConfigBoolean {
    private final boolean defaultValue;
    private final AbsentPolicy absentPolicy;
    private volatile boolean value;

    ConfigBooleanImpl(@NonNull String key, boolean defaultValue, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.absentPolicy = absentPolicy;
        this.value = defaultValue;
    }

    @Override
    public boolean get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonBool)) {
            return false;
        }
        final boolean newValue = ((TLGen_JSONValue_jsonBool) json).value;
        if (newValue == value) {
            return false;
        }
        value = newValue;
        editor.putBoolean(storageKey(), newValue);
        return true;
    }

    @Override
    boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || value == defaultValue) {
            return false;
        }
        value = defaultValue;
        editor.remove(storageKey());
        return true;
    }

    @Override
    void load(@NonNull SharedPreferences preferences) {
        try {
            value = preferences.getBoolean(storageKey(), defaultValue);
        } catch (ClassCastException e) {
            FileLog.e(e);
            value = defaultValue;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value;
    }
}
