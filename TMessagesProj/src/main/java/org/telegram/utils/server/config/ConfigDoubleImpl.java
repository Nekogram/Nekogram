package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

final class ConfigDoubleImpl extends ConfigEntry implements ConfigDouble {
    private final double defaultValue;
    private final double min;
    private final double max;
    private final double precision;
    private final AbsentPolicy absentPolicy;
    private volatile double value;

    ConfigDoubleImpl(@NonNull String key, double defaultValue, double min, double max, double precision, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.precision = precision;
        this.absentPolicy = absentPolicy;
        this.value = defaultValue;
    }

    private double clamp(double v) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public double get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonNumber)) {
            return false;
        }
        final double number = ((TLGen_JSONValue_jsonNumber) json).value;
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            return false;
        }
        final double newValue = clamp(number);
        if (newValue == value || Math.abs(newValue - value) < precision) {
            return false;
        }
        value = newValue;
        // Saved as the double's bits: a float would lose precision.
        editor.putLong(storageKey(), Double.doubleToRawLongBits(newValue));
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
        if (!preferences.contains(storageKey())) {
            value = defaultValue;
            return;
        }
        try {
            value = clamp(Double.longBitsToDouble(preferences.getLong(storageKey(), 0)));
        } catch (ClassCastException e) {
            // Saved as a float by the old AppGlobalConfig.
            try {
                value = clamp(preferences.getFloat(storageKey(), (float) defaultValue));
            } catch (ClassCastException e2) {
                FileLog.e(e2);
                value = defaultValue;
            }
        }
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value;
    }
}
