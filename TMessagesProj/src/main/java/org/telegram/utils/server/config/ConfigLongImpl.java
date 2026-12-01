package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.function.LongSupplier;

final class ConfigLongImpl extends LongValueEntry implements ConfigLong {
    ConfigLongImpl(@NonNull String key, @NonNull LongSupplier defaultValue, long min, long max, @NonNull AbsentPolicy absentPolicy) {
        super(key, defaultValue, min, max, absentPolicy);
    }

    @Override
    public long get() {
        return value();
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value();
    }
}
