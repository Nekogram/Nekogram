package org.telegram.utils.server.config;

import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A string key of help.getAppConfig; the value may be null when neither the server nor the default gives one. */
public interface ConfigString extends Config {
    @Nullable
    String get();

    default boolean is(@Nullable String value) {
        return TextUtils.equals(get(), value);
    }

    @NonNull
    static Builder builder() {
        return new Builder();
    }

    final class Builder extends ConfigBuilder<Builder> {
        private String defaultValue;

        private Builder() {
        }

        /** The value until the server sends one; null if not set. */
        @NonNull
        public Builder defaultValue(@Nullable String defaultValue) {
            this.defaultValue = defaultValue;
            return this;
        }

        /** Creates the key and adds it to the registry; a name already there throws. */
        @NonNull
        public ConfigString build(@NonNull ConfigRegistry registry) {
            final ConfigStringImpl config = new ConfigStringImpl(requireName(), defaultValue, absentPolicy());
            register(registry, config);
            return config;
        }
    }
}
