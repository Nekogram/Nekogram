package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

final class ConfigTimeImpl extends LongValueEntry implements ConfigTime {
    private final TimeUnit unit;

    ConfigTimeImpl(@NonNull String key, @NonNull LongSupplier defaultValue, long min, long max, @NonNull TimeUnit unit, @NonNull AbsentPolicy absentPolicy) {
        super(key, defaultValue, min, max, absentPolicy);
        this.unit = unit;
    }

    @Override
    public long get(@NonNull TimeUnit timeUnit) {
        return timeUnit.convert(value(), unit);
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value() + " " + unit;
    }
}
