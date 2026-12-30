package org.telegram.utils.server.config;

import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

final class ConfigStringImpl extends ConfigEntry implements ConfigString {
    private final String defaultValue;
    private final AbsentPolicy absentPolicy;
    private volatile String value;

    ConfigStringImpl(@NonNull String key, @Nullable String defaultValue, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.absentPolicy = absentPolicy;
        this.value = defaultValue;
    }

    @Nullable
    @Override
    public String get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonString)) {
            return false;
        }
        final String newValue = ((TLGen_JSONValue_jsonString) json).value;
        if (TextUtils.equals(newValue, value)) {
            return false;
        }
        value = newValue;
        editor.putString(storageKey(), newValue);
        return true;
    }

    @Override
    boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || TextUtils.equals(value, defaultValue)) {
            return false;
        }
        value = defaultValue;
        editor.remove(storageKey());
        return true;
    }

    @Override
    void load(@NonNull SharedPreferences preferences) {
        try {
            value = preferences.getString(storageKey(), defaultValue);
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
