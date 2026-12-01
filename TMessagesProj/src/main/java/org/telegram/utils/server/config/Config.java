package org.telegram.utils.server.config;

import androidx.annotation.NonNull;

/** A key of help.getAppConfig. */
public interface Config {
    /** The key's name in the server's JSON, also its name in the preferences. */
    @NonNull
    String key();

    /** Runs on the thread that applied the new config, after it is saved; a listener added to several keys runs once per config. */
    void addListener(@NonNull Runnable listener);

    void removeListener(@NonNull Runnable listener);
}
