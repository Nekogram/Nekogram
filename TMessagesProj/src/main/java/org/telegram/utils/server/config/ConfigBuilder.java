package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** What every key's builder has: the name and the {@link AbsentPolicy}. */
public abstract class ConfigBuilder<B extends ConfigBuilder<B>> {
    private String name;
    private AbsentPolicy absentPolicy = AbsentPolicy.KEEP;
    private String storageKey;

    ConfigBuilder() {
    }

    /** The key's name in the server's JSON, also its name in the preferences. Required. */
    @NonNull
    public final B name(@NonNull String name) {
        this.name = name;
        return self();
    }

    /** The key's name in the preferences, when it differs from {@link #name}: keeps a value saved under an older name. */
    @NonNull
    public final B storageKey(@NonNull String storageKey) {
        this.storageKey = storageKey;
        return self();
    }

    /** {@link AbsentPolicy#KEEP} if not set. */
    @NonNull
    public final B ifAbsent(@NonNull AbsentPolicy absentPolicy) {
        this.absentPolicy = absentPolicy;
        return self();
    }

    @NonNull
    final String requireName() {
        if (name == null || name.isEmpty()) {
            throw new IllegalStateException("Config key without a name");
        }
        return name;
    }

    final void requireInRange(boolean inRange, Object defaultValue) {
        if (!inRange) {
            throw new IllegalStateException("Config key " + requireName() + ": default " + defaultValue + " is outside its range");
        }
    }

    @NonNull
    final AbsentPolicy absentPolicy() {
        return absentPolicy;
    }

    final void register(@NonNull ConfigRegistry registry, @NonNull ConfigEntry entry) {
        if (storageKey != null && !storageKey.isEmpty()) {
            entry.setStorageKey(storageKey);
        }
        registry.register(entry);
    }

    @SuppressWarnings("unchecked")
    private B self() {
        return (B) this;
    }
}
