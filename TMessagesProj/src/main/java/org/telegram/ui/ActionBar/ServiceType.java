package org.telegram.ui.ActionBar;

/** What a service background fills: each type has its own color, matrix and baked copy of the wallpaper. */
public enum ServiceType {
    /** Service messages, date pills, buttons and reactions over the wallpaper. */
    ACTION,
    /** The pressed state of {@link #ACTION}. */
    ACTION_SELECTED,
    /** The highlight of a selected message. */
    MESSAGE_SELECTED
}
