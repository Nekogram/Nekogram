package org.telegram.utils.server.config;

/** What a key does when a config from the server comes without it. */
public enum AbsentPolicy {
    /** The last value the server sent stays. */
    KEEP,
    /** The value goes back to the default, the saved one is dropped. */
    RESET_TO_DEFAULT
}
