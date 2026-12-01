package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.Set;

/** An array key of help.getAppConfig read as a set of ids: numbers and numeric strings both count. The set can't be changed. */
public interface ConfigLongSet extends Config {
    @NonNull
    Set<Long> get();

    default boolean contains(long id) {
        return get().contains(id);
    }

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private Set<Long> defaultValue = Collections.emptySet();

        private Builder() {
        }

        /** The value until the server sends one, copied; empty if not set. */
        @NonNull
        public Builder defaultValue(@NonNull Set<Long> defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigLongSet build(@NonNull ConfigRegistry registry) {
            final ConfigLongSetImpl config = new ConfigLongSetImpl(requireName(), defaultValue, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
