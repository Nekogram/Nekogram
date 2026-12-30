package org.telegram.messenger.utils.tlutils;

import org.telegram.tlgen.*;

public class TLChatThemeHelper {
    private TLChatThemeHelper() {

    }

    public static TLGen_ChatTheme ofEmoticon(String emoticon) {
        final TLGen_ChatTheme_chatTheme theme = new TLGen_ChatTheme_chatTheme();
        theme.emoticon = emoticon;
        return theme;
    }

    public static String getEmoticon(TLGen_ChatTheme theme) {
        return theme instanceof TLGen_ChatTheme_chatTheme ? ((TLGen_ChatTheme_chatTheme) theme).emoticon : null;
    }
}
