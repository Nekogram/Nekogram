package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** A boolean key of help.getAppConfig. */
public interface ConfigBoolean extends Config {
    boolean get();

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private boolean defaultValue;

        private Builder() {
        }

        /** The value until the server sends one; false if not set. */
        @NonNull
        public Builder defaultValue(boolean defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigBoolean build(@NonNull ConfigRegistry registry) {
            final ConfigBooleanImpl config = new ConfigBooleanImpl(requireName(), defaultValue, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
