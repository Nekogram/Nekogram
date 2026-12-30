package org.telegram.ui.ActionBar.theme;

import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

public class ThemeKey {
    public final String emoticon;
    public final String giftSlug;

    private ThemeKey(String emoji, String giftSlug) {
        this.emoticon = emoji;
        this.giftSlug = giftSlug;
    }

    public static ThemeKey ofEmoticon(String emoji) {
        return new ThemeKey(emoji, null);
    }

    public static ThemeKey ofGiftSlug(String slug) {
        return new ThemeKey(null, slug);
    }

    public static ThemeKey of(TLRPC.TL_theme theme) {
        return new ThemeKey(theme.emoticon, null);
    }

    public static TLGen_InputChatTheme toInputTheme(ThemeKey key) {
        if (key != null && !TextUtils.isEmpty(key.emoticon)) {
            TLGen_InputChatTheme_inputChatTheme inputChatTheme = new TLGen_InputChatTheme_inputChatTheme();
            inputChatTheme.emoticon = key.emoticon;
            return inputChatTheme;
        }
        if (key != null && !TextUtils.isEmpty(key.giftSlug)) {
            TLGen_InputChatTheme_inputChatThemeUniqueGift inputChatTheme = new TLGen_InputChatTheme_inputChatThemeUniqueGift();
            inputChatTheme.slug = key.giftSlug;
            return inputChatTheme;
        }

        return new TLGen_InputChatTheme_inputChatThemeEmpty();
    }

    public boolean isEmpty() {
        return TextUtils.isEmpty(emoticon) && TextUtils.isEmpty(giftSlug);
    }

    public String toSavedString() {
        if (giftSlug != null) {
            return "gift_" + giftSlug;
        }
        if (emoticon != null) {
            return "emoticon_" + emoticon;
        }
        return null;
    }

    public static ThemeKey fromSavedString(String string) {
        if (string == null) {
            return null;
        }

        if (string.startsWith("gift_")) {
            return new ThemeKey(null, string.substring(5));
        }
        if (string.startsWith("emoticon_")) {
            return new ThemeKey(string.substring(9), null);
        }
        if (!TextUtils.isEmpty(string)) {
            return new ThemeKey(string, null);
        }

        return null;
    }

    @Nullable
    public static ThemeKey of(TLGen_ChatTheme theme) {
        if (theme instanceof TLGen_ChatTheme_chatTheme) {
            return new ThemeKey(((TLGen_ChatTheme_chatTheme) theme).emoticon, null);
        } else if (theme instanceof TLGen_ChatTheme_chatThemeUniqueGift) {
            return new ThemeKey(null, ((TLGen_ChatTheme_chatThemeUniqueGift) theme).gift.slug);
        }
        return null;
    }

    @Nullable
    public static ThemeKey of(TLGen_InputChatTheme theme) {
        if (theme instanceof TLGen_InputChatTheme_inputChatTheme) {
            return new ThemeKey(((TLGen_InputChatTheme_inputChatTheme) theme).emoticon, null);
        } else if (theme instanceof TLGen_InputChatTheme_inputChatThemeUniqueGift) {
            return new ThemeKey(null, ((TLGen_InputChatTheme_inputChatThemeUniqueGift) theme).slug);
        }
        return null;
    }

    /** [THEME-FE0F] user 11-24: the server keeps a chat's theme as "⛄️" (with U+FE0F) while the theme list has "⛄" — the
     *  exact compare never matched, so the set theme was never applied when the chat opened. Keys compare without the
     *  emoji presentation selector. */
    private static String norm(String e) {
        return e == null ? null : e.replace("\uFE0F", "");
    }

    @Override
    public int hashCode() {
        final int hash1 = emoticon != null ? norm(emoticon).hashCode() : 0;
        final int hash2 = giftSlug != null ? giftSlug.hashCode() : 0;

        return hash1 ^ hash2;
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj instanceof ThemeKey) {
            ThemeKey key = (ThemeKey) obj;
            return TextUtils.equals(norm(this.emoticon), norm(key.emoticon)) && TextUtils.equals(this.giftSlug, key.giftSlug);
        }

        return false;
    }

    public static boolean equals(@Nullable ThemeKey key1, @Nullable ThemeKey key2) {
        if (key1 == key2) {
            return true;
        }

        if (key1 == null || key2 == null) {
            return false;
        }

        return key1.equals(key2);
    }
}
