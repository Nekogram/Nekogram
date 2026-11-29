package org.telegram.ui.Components.voice;

/** Redesigned voice preview + "send as text". Always on; the old Settings › Design switch was removed. */
public final class NewVoice {
    public static final String KEY = "design_new_voice";

    private NewVoice() {}

    public static boolean isEnabled() {
        return true;
    }
}
