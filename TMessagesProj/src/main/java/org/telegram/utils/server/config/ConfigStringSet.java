package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.Set;

/** An array-of-strings key of help.getAppConfig, read as a set; non-string items are skipped. The set can't be changed. */
public interface ConfigStringSet extends Config {
    @NonNull
    Set<String> get();

    default boolean contains(@NonNull String value) {
        return get().contains(value);
    }

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private Set<String> defaultValue = Collections.emptySet();

        private Builder() {
        }

        /** The value until the server sends one, copied; empty if not set. */
        @NonNull
        public Builder defaultValue(@NonNull Set<String> defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigStringSet build(@NonNull ConfigRegistry registry) {
            final ConfigStringSetImpl config = new ConfigStringSetImpl(requireName(), defaultValue, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
