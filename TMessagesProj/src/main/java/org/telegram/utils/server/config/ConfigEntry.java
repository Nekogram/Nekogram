package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.tgnet.TLRPC;

import java.util.Collection;
import java.util.concurrent.CopyOnWriteArrayList;

/** The part of a key the config itself works with: taking the server's value, saving it, loading it back. */
abstract class ConfigEntry implements Config {
    private final String key;
    private String storageKey;
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

    ConfigEntry(@NonNull String key) {
        this.key = key;
    }

    @NonNull
    @Override
    public final String key() {
        return key;
    }

    /** The key's name in the preferences: {@link #key()} unless the builder gave another one. */
    @NonNull
    final String storageKey() {
        return storageKey != null ? storageKey : key;
    }

    /** Set by the builder before the key is registered, never later. */
    final void setStorageKey(@NonNull String storageKey) {
        this.storageKey = storageKey;
    }

    @Override
    public final void addListener(@NonNull Runnable listener) {
        listeners.addIfAbsent(listener);
    }

    @Override
    public final void removeListener(@NonNull Runnable listener) {
        listeners.remove(listener);
    }

    /** The key came with this value: true when it changed the value and was put into the editor. A value of a wrong type is ignored. */
    abstract boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLRPC.JSONValue value);

    /** The key didn't come in this config: true when that changed the value. */
    abstract boolean applyAbsent(@NonNull SharedPreferences.Editor editor);

    /** Reads the saved value; a missing or unreadable one gives the default. */
    abstract void load(@NonNull SharedPreferences preferences);

    /** Adds this key's listeners for {@link ConfigRegistry#dispatchChanges()}. */
    final void collectListeners(@NonNull Collection<Runnable> out) {
        out.addAll(listeners);
    }
}
