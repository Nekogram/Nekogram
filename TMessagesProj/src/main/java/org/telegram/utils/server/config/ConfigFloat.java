package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** A fractional number key, kept as a float, of help.getAppConfig. */
public interface ConfigFloat extends Config {
    float get();

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private float defaultValue;
        private float min = -Float.MAX_VALUE;
        private float max = Float.MAX_VALUE;

        private Builder() {
        }

        /** The value until the server sends one; 0 if not set. */
        @NonNull
        public Builder defaultValue(float defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** The values the client accepts: one from the server outside them is clamped to the nearest bound. */
        @NonNull
        public Builder range(float min, float max) {
            if (!(min <= max)) {
                throw new IllegalArgumentException("range " + min + ".." + max);
            }
            this.min = min;
            this.max = max;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigFloat build(@NonNull ConfigRegistry registry) {
            requireInRange(defaultValue >= min && defaultValue <= max, defaultValue);
            final ConfigFloatImpl config = new ConfigFloatImpl(requireName(), defaultValue, min, max, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
