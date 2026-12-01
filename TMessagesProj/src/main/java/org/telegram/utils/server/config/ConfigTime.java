package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** A duration key of help.getAppConfig: the server sends a number in the key's own unit, callers read it in theirs. */
public interface ConfigTime extends Config {
    long get(@NonNull TimeUnit timeUnit);

    default long getMillis() {
        return get(TimeUnit.MILLISECONDS);
    }

    default long getSeconds() {
        return get(TimeUnit.SECONDS);
    }

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private long defaultValue;
        private LongSupplier defaultSupplier;
        private long min = 0;
        private long max = Long.MAX_VALUE;
        private TimeUnit unit;

        private Builder() {
        }

        /** The value until the server sends one, in {@link #unit}; 0 if not set. */
        @NonNull
        public Builder defaultValue(long defaultValue) {
            this.defaultValue = defaultValue;
            this.defaultSupplier = null;
            return this;
        }

        /**
         * A default, in {@link #unit}, computed each time the value is read while neither the server nor the
         * preferences gave one, for a default that depends on something else. Clamped to the range like a server value.
         */
        @NonNull
        public Builder defaultValue(@NonNull LongSupplier defaultValue) {
            this.defaultSupplier = defaultValue;
            return this;
        }

        /** The unit the server sends the number in. Required. */
        @NonNull
        public Builder unit(@NonNull TimeUnit unit) {
            this.unit = unit;
            return this;
        }

        /** The values the client accepts, in {@link #unit}; 0 and up if not set: one from the server outside them is clamped to the nearest bound. */
        @NonNull
        public Builder range(long min, long max) {
            if (min > max) {
                throw new IllegalArgumentException("range " + min + ".." + max);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        @NonNull
        private LongSupplier supplier() {
            if (defaultSupplier != null) {
                return defaultSupplier;
            }
            final long value = defaultValue;
            return () -> value;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigTime build(@NonNull ConfigRegistry registry) {
            if (defaultSupplier == null) {
                requireInRange(defaultValue >= min && defaultValue <= max, defaultValue);
            }
            if (unit == null) {
                throw new IllegalStateException("ConfigTime " + requireName() + " without a unit");
            }
            final ConfigTimeImpl config = new ConfigTimeImpl(requireName(), supplier(), min, max, unit, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
