package org.telegram.ui;

import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

/**
 * [NEWS] What News has already shown or asked, kept on the device per account: the feed cards' questions answered
 * (Added's archive and folders, For you's translation) and the pinch-to-zoom hint done. Settings themselves are the
 * server's (NewsSettings). Debug settings' Clear sent media cache shows them all again (resetAll).
 */
public class NewsHints {

    private static final String ARCHIVE = "news_src_archive_answered", FOLDERS = "news_src_folders_answered",
        TRANSLATE = "news_tr_answered", PINCH = "news_pinch_done";

    private static SharedPreferences prefs(int account) {
        return MessagesController.getMainSettings(account);
    }

    public static boolean isArchiveAnswered(int account) {
        return prefs(account).getBoolean(ARCHIVE, false);
    }

    public static void setArchiveAnswered(int account) {
        if (!isArchiveAnswered(account)) prefs(account).edit().putBoolean(ARCHIVE, true).apply();
    }

    public static boolean isFoldersAnswered(int account) {
        return prefs(account).getBoolean(FOLDERS, false);
    }

    public static void setFoldersAnswered(int account) {
        if (!isFoldersAnswered(account)) prefs(account).edit().putBoolean(FOLDERS, true).apply();
    }

    public static boolean isTranslateAnswered(int account) {
        return prefs(account).getBoolean(TRANSLATE, false);
    }

    public static void setTranslateAnswered(int account) {
        if (!isTranslateAnswered(account)) prefs(account).edit().putBoolean(TRANSLATE, true).apply();
    }

    public static boolean isPinchHintDone(int account) {
        return prefs(account).getBoolean(PINCH, false);
    }

    public static void setPinchHintDone(int account) {
        prefs(account).edit().putBoolean(PINCH, true).apply();
    }

    /** Every account's hints and cards show again; an open News rebuilds its feeds to show them now. */
    public static void resetAll() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            prefs(a).edit().remove(ARCHIVE).remove(FOLDERS).remove(TRANSLATE).remove(PINCH).apply();
            final int account = a;
            AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.newsSettingsUpdated));
        }
    }
}
