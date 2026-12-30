package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class ConfigStringSetImpl extends ConfigEntry implements ConfigStringSet {
    private final Set<String> defaultValue;
    private final AbsentPolicy absentPolicy;
    private volatile Set<String> value;

    ConfigStringSetImpl(@NonNull String key, @NonNull Set<String> defaultValue, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = Collections.unmodifiableSet(new HashSet<>(defaultValue));
        this.absentPolicy = absentPolicy;
        this.value = this.defaultValue;
    }

    @NonNull
    @Override
    public Set<String> get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonArray)) {
            return false;
        }
        final TLGen_JSONValue_jsonArray array = (TLGen_JSONValue_jsonArray) json;
        final HashSet<String> newValue = new HashSet<>();
        for (int a = 0, N = array.value.size(); a < N; a++) {
            final TLGen_JSONValue item = array.value.get(a);
            if (item instanceof TLGen_JSONValue_jsonString && ((TLGen_JSONValue_jsonString) item).value != null) {
                newValue.add(((TLGen_JSONValue_jsonString) item).value);
            }
        }
        if (newValue.equals(value)) {
            return false;
        }
        value = Collections.unmodifiableSet(newValue);
        editor.putStringSet(storageKey(), new HashSet<>(newValue));
        return true;
    }

    @Override
    boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || value.equals(defaultValue)) {
            return false;
        }
        value = defaultValue;
        editor.remove(storageKey());
        return true;
    }

    @Override
    void load(@NonNull SharedPreferences preferences) {
        try {
            final Set<String> stored = preferences.getStringSet(storageKey(), null);
            value = stored == null ? defaultValue : Collections.unmodifiableSet(new HashSet<>(stored));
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
