package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.function.IntSupplier;

/** An integer key of help.getAppConfig. */
public interface ConfigInt extends Config {
    int get();

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private int defaultValue;
        private IntSupplier defaultSupplier;
        private int min = Integer.MIN_VALUE;
        private int max = Integer.MAX_VALUE;
        private Integer valueForTrue;

        private Builder() {
        }

        /** The value until the server sends one; 0 if not set. */
        @NonNull
        public Builder defaultValue(int defaultValue) {
            this.defaultValue = defaultValue;
            this.defaultSupplier = null;
            return this;
        }

        /**
         * A default computed each time the value is read while neither the server nor the preferences gave one, for
         * a default that follows another key. Clamped to the range like a server value.
         */
        @NonNull
        public Builder defaultValue(@NonNull IntSupplier defaultValue) {
            this.defaultSupplier = defaultValue;
            return this;
        }

        /** The values the client accepts: one from the server outside them is clamped to the nearest bound. */
        @NonNull
        public Builder range(int min, int max) {
            if (min > max) {
                throw new IllegalArgumentException("range " + min + ".." + max);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        /**
         * Also takes a JSON boolean for a key the server sends either way: true is {@code valueForTrue}, false is 0, both
         * clamped to the range like a number; a value of any other type then counts as absent.
         */
        @NonNull
        public Builder acceptBoolean(int valueForTrue) {
            this.valueForTrue = valueForTrue;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigInt build(@NonNull ConfigRegistry registry) {
            final IntSupplier supplier;
            if (defaultSupplier != null) {
                supplier = defaultSupplier;
            } else {
                requireInRange(defaultValue >= min && defaultValue <= max, defaultValue);
                final int value = defaultValue;
                supplier = () -> value;
            }
            final ConfigIntImpl config = new ConfigIntImpl(requireName(), supplier, min, max, valueForTrue, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
