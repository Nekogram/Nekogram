package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

import java.util.function.LongSupplier;

/** A key holding a long: {@link ConfigLong} and {@link ConfigTime}. */
abstract class LongValueEntry extends ConfigEntry {
    // 2^63 as a double; Long.MAX_VALUE itself rounds up to it.
    private static final double LONG_LIMIT = 9.223372036854775807E18;

    private final LongSupplier defaultValue;
    private final long min;
    private final long max;
    private final AbsentPolicy absentPolicy;
    // Set while the value came from the server or the preferences; otherwise value() reads the default.
    private volatile boolean hasValue;
    private volatile long value;

    LongValueEntry(@NonNull String key, @NonNull LongSupplier defaultValue, long min, long max, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.absentPolicy = absentPolicy;
    }

    private long clamp(long v) {
        return Math.max(min, Math.min(max, v));
    }

    final long value() {
        return hasValue ? value : clamp(defaultValue.getAsLong());
    }

    @Override
    final boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonNumber)) {
            return false;
        }
        final double number = ((TLGen_JSONValue_jsonNumber) json).value;
        // Only a whole number that fits: a fraction, NaN or an overflow keeps the last value instead of a truncated one.
        if (number != Math.rint(number) || number < -LONG_LIMIT || number >= LONG_LIMIT) {
            return false;
        }
        final long newValue = clamp((long) number);
        if (newValue == value()) {
            return false;
        }
        value = newValue;
        hasValue = true;
        editor.putLong(storageKey(), newValue);
        return true;
    }

    @Override
    final boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || !hasValue) {
            return false;
        }
        final long before = value;
        hasValue = false;
        editor.remove(storageKey());
        return before != value();
    }

    @Override
    final void load(@NonNull SharedPreferences preferences) {
        try {
            if (preferences.contains(storageKey())) {
                value = clamp(preferences.getLong(storageKey(), 0));
                hasValue = true;
            } else {
                hasValue = false;
            }
        } catch (ClassCastException e) {
            FileLog.e(e);
            hasValue = false;
        }
    }
}
