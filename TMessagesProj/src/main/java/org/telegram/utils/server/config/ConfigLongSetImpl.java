package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class ConfigLongSetImpl extends ConfigEntry implements ConfigLongSet {
    private final Set<Long> defaultValue;
    private final AbsentPolicy absentPolicy;
    private volatile Set<Long> value;

    ConfigLongSetImpl(@NonNull String key, @NonNull Set<Long> defaultValue, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = Collections.unmodifiableSet(new HashSet<>(defaultValue));
        this.absentPolicy = absentPolicy;
        this.value = this.defaultValue;
    }

    @NonNull
    @Override
    public Set<Long> get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonArray)) {
            return false;
        }
        final TLGen_JSONValue_jsonArray array = (TLGen_JSONValue_jsonArray) json;
        final HashSet<Long> newValue = new HashSet<>();
        for (int a = 0, N = array.value.size(); a < N; a++) {
            final TLGen_JSONValue item = array.value.get(a);
            if (item instanceof TLGen_JSONValue_jsonNumber) {
                final double number = ((TLGen_JSONValue_jsonNumber) item).value;
                if (number == Math.rint(number) && Math.abs(number) < 9.223372036854775807E18) {
                    newValue.add((long) number);
                }
            } else if (item instanceof TLGen_JSONValue_jsonString) {
                // Ids past 2^53 come as strings: a JSON number would lose their low digits.
                final Long id = parse(((TLGen_JSONValue_jsonString) item).value);
                if (id != null) {
                    newValue.add(id);
                }
            }
        }
        if (newValue.equals(value)) {
            return false;
        }
        value = Collections.unmodifiableSet(newValue);
        final HashSet<String> stored = new HashSet<>();
        for (Long id : newValue) {
            stored.add(Long.toString(id));
        }
        editor.putStringSet(storageKey(), stored);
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
            if (stored == null) {
                value = defaultValue;
                return;
            }
            final HashSet<Long> newValue = new HashSet<>();
            for (String s : stored) {
                final Long id = parse(s);
                if (id != null) {
                    newValue.add(id);
                }
            }
            value = Collections.unmodifiableSet(newValue);
        } catch (ClassCastException e) {
            FileLog.e(e);
            value = defaultValue;
        }
    }

    private static Long parse(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value;
    }
}
