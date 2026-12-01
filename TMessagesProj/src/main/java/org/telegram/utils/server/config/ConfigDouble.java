package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** A fractional number key of help.getAppConfig. */
public interface ConfigDouble extends Config {
    double get();

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private double defaultValue;
        private double min = -Double.MAX_VALUE;
        private double max = Double.MAX_VALUE;
        private double precision;

        private Builder() {
        }

        /** The value until the server sends one; 0 if not set. */
        @NonNull
        public Builder defaultValue(double defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** The values the client accepts: one from the server outside them is clamped to the nearest bound. */
        @NonNull
        public Builder range(double min, double max) {
            if (!(min <= max)) {
                throw new IllegalArgumentException("range " + min + ".." + max);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        /** A server value that differs from the current one by less than this is ignored; 0 (exact) if not set. */
        @NonNull
        public Builder precision(double precision) {
            if (!(precision >= 0)) {
                throw new IllegalArgumentException("precision " + precision);
            }
            this.precision = precision;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigDouble build(@NonNull ConfigRegistry registry) {
            requireInRange(defaultValue >= min && defaultValue <= max, defaultValue);
            final ConfigDoubleImpl config = new ConfigDoubleImpl(requireName(), defaultValue, min, max, precision, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
