package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** A long key of help.getAppConfig. The server sends a double, so only values up to 2^53 come exactly. */
public interface ConfigLong extends Config {
    long get();

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private long defaultValue;
        private long min = Long.MIN_VALUE;
        private long max = Long.MAX_VALUE;

        private Builder() {
        }

        /** The value until the server sends one; 0 if not set. */
        @NonNull
        public Builder defaultValue(long defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** The values the client accepts: one from the server outside them is clamped to the nearest bound. */
        @NonNull
        public Builder range(long min, long max) {
            if (min > max) {
                throw new IllegalArgumentException("range " + min + ".." + max);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigLong build(@NonNull ConfigRegistry registry) {
            requireInRange(defaultValue >= min && defaultValue <= max, defaultValue);
            final long value = defaultValue;
            final ConfigLongImpl config = new ConfigLongImpl(requireName(), () -> value, min, max, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
