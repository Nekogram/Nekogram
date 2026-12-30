package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

import java.util.function.IntSupplier;

final class ConfigIntImpl extends ConfigEntry implements ConfigInt {
    private final IntSupplier defaultValue;
    private final int min;
    private final int max;
    // Non-null: a JSON boolean is taken too, true as this value and false as 0.
    private final Integer valueForTrue;
    private final AbsentPolicy absentPolicy;
    // Set while the value came from the server or the preferences; otherwise get() reads the default.
    private volatile boolean hasValue;
    private volatile int value;

    ConfigIntImpl(@NonNull String key, @NonNull IntSupplier defaultValue, int min, int max, Integer valueForTrue, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.valueForTrue = valueForTrue;
        this.absentPolicy = absentPolicy;
    }

    private int clamp(int v) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public int get() {
        return hasValue ? value : clamp(defaultValue.getAsInt());
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        final double number;
        if (json instanceof TLGen_JSONValue_jsonNumber) {
            number = ((TLGen_JSONValue_jsonNumber) json).value;
        } else if (valueForTrue != null && json instanceof TLGen_JSONValue_jsonBool) {
            number = ((TLGen_JSONValue_jsonBool) json).value ? valueForTrue : 0;
        } else if (valueForTrue != null) {
            // a key the server sends either way: any other type counts as absent
            return applyAbsent(editor);
        } else {
            return false;
        }
        // Only a whole number that fits: a fraction, NaN or an overflow keeps the last value instead of a truncated one.
        if (number != Math.rint(number) || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
            return false;
        }
        final int newValue = clamp((int) number);
        if (newValue == get()) {
            return false;
        }
        value = newValue;
        hasValue = true;
        editor.putInt(storageKey(), newValue);
        return true;
    }

    @Override
    boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || !hasValue) {
            return false;
        }
        final int before = value;
        hasValue = false;
        editor.remove(storageKey());
        return before != get();
    }

    @Override
    void load(@NonNull SharedPreferences preferences) {
        try {
            if (preferences.contains(storageKey())) {
                value = clamp(preferences.getInt(storageKey(), 0));
                hasValue = true;
            } else {
                hasValue = false;
            }
        } catch (ClassCastException e) {
            FileLog.e(e);
            hasValue = false;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + get();
    }
}
