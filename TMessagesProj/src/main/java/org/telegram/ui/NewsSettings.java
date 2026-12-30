package org.telegram.ui;

import android.content.SharedPreferences;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * [NEWS-SETTINGS] News's settings are the server's (FeedSettings, layer 237). The device keeps only a cache of them,
 * shown until the server answers: every answer (feed.getSettings, feed.getFeed, the setters, updateForYouSettings)
 * replaces it, and a change made here goes into it at once and to the server with the save requests below:
 * - Added's sources (archive, folders) through feed.getFeed with settings: FeedSourcesSettings;
 * - For you's translation through feed.setForYouSettings;
 * - the last tab through feed.setSelectedTab;
 * - hidden channels through feed.setChannelHidden (the list itself stays on the server).
 * NotificationCenter.newsSettingsUpdated follows a server answer that changed the cache. UI thread.
 */
public class NewsSettings {

    /** Added's sources card: none, the archive question, the folders question. */
    public static final int CARD_NONE = 0, CARD_ARCHIVE = 1, CARD_FOLDERS = 2;

    private static final String CACHE_KEY = "news_settings_cache";
    private static final String INTERESTS_KEY = "news_interests_cache";
    private static final NewsSettings[] instances = new NewsSettings[UserConfig.MAX_ACCOUNT_COUNT];

    private static NewsSettings get(int account) {
        if (instances[account] == null) {
            instances[account] = new NewsSettings();
            instances[account].read(account);
        }
        return instances[account];
    }

    // the defaults until a server answer is cached: translation is off
    private boolean includeArchive = true;
    private final HashSet<Integer> folders = new HashSet<>();
    private boolean openAdded;
    private boolean translateEnabled;
    /** For you's target; null: the app's language (kept while translation is off, the server has none then) */
    private String translateTarget;
    /** Don't translate; null: the server has no list yet */
    private HashSet<String> skipped;
    /** channels hidden from For you this session (the server keeps the list), so For you leaves them out at once */
    private final ArrayList<Long> hidden = new ArrayList<>();

    // MARK: the cache

    private void read(int account) {
        String value = MessagesController.getMainSettings(account).getString(CACHE_KEY, null);
        if (value == null) return;
        try {
            SerializedData data = new SerializedData(Base64.decode(value, Base64.DEFAULT));
            includeArchive = data.readBool(false);
            for (int i = 0, n = data.readInt32(false); i < n; i++) folders.add(data.readInt32(false));
            openAdded = data.readBool(false);
            translateEnabled = data.readBool(false);
            String to = data.readString(false);
            translateTarget = to.isEmpty() ? null : to;
            if (data.readBool(false)) {
                skipped = new HashSet<>();
                for (int i = 0, n = data.readInt32(false); i < n; i++) skipped.add(data.readString(false));
            }
            data.cleanup();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private void write(int account) {
        SerializedData data = new SerializedData();
        data.writeBool(includeArchive);
        data.writeInt32(folders.size());
        for (int id : folders) data.writeInt32(id);
        data.writeBool(openAdded);
        data.writeBool(translateEnabled);
        data.writeString(translateTarget == null ? "" : translateTarget);
        data.writeBool(skipped != null);
        if (skipped != null) {
            data.writeInt32(skipped.size());
            for (String code : skipped) data.writeString(code);
        }
        MessagesController.getMainSettings(account).edit().putString(CACHE_KEY, Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP)).apply();
        data.cleanup();
    }

    /** A server answer: it replaces the cache. Any thread. */
    public static void apply(int account, TLGen_FeedSettings settings) {
        if (settings == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            AndroidUtilities.runOnUIThread(() -> apply(account, settings));
            return;
        }
        // a choice made on another device answers the cards' questions
        if (settings.exclude_archive) NewsHints.setArchiveAnswered(account);
        if (!settings.filter_ids.isEmpty()) NewsHints.setFoldersAnswered(account);
        if (!TextUtils.isEmpty(settings.for_you_translate_to_lang)) NewsHints.setTranslateAnswered(account);
        NewsSettings s = get(account);
        boolean include = !settings.exclude_archive;
        HashSet<Integer> filter = new HashSet<>(settings.filter_ids);
        String to = settings.for_you_translate_to_lang;
        boolean enabled = !TextUtils.isEmpty(to);
        HashSet<String> skip = settings.for_you_do_not_translate_langs == null ? null : new HashSet<>(settings.for_you_do_not_translate_langs);
        boolean changed = include != s.includeArchive || !filter.equals(s.folders) || settings.open_added != s.openAdded
            || enabled != s.translateEnabled || enabled && !to.equals(s.translateTarget)
            || (skip == null ? s.skipped != null : !skip.equals(s.skipped));
        if (!changed) return;
        s.includeArchive = include;
        s.folders.clear();
        s.folders.addAll(filter);
        s.openAdded = settings.open_added;
        s.translateEnabled = enabled;
        if (enabled) s.translateTarget = to;
        s.skipped = skip;
        s.write(account);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.newsSettingsUpdated);
    }

    public static TLGen_FeedSettings settingsOf(TLGen_feed_FeedMessages response) {
        if (response instanceof TLGen_feed_FeedMessages_feedMessages) return ((TLGen_feed_FeedMessages_feedMessages) response).settings;
        if (response instanceof TLGen_feed_FeedMessages_feedMessagesNotModified) return ((TLGen_feed_FeedMessages_feedMessagesNotModified) response).settings;
        return null;
    }

    // MARK: requests

    /** News opens: the full settings from the server. */
    public static void load(int account) {
        ConnectionsManager.getInstance(account).sendRequest(new TLMethod_feed_getSettings(), (response, error) -> {
            if (response instanceof TLGen_FeedSettings) apply(account, (TLGen_FeedSettings) response);
        });
    }

    /**
     * Saves Added's sources as cached (a one-post feed.getFeed carries them); done gets whether the server took them.
     * filter_ids is always sent: without it the server keeps the saved folders, an empty one means every channel.
     */
    public static void saveSources(int account, Utilities.Callback<Boolean> done) {
        NewsSettings s = get(account);
        TLMethod_feed_getFeed req = new TLMethod_feed_getFeed();
        req.filter_id = 0;
        req.limit = 1;
        req.settings = new TLGen_FeedSourcesSettings();
        req.settings.exclude_archive = !s.includeArchive;
        req.settings.filter_ids = new ArrayList<>(s.folders);
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            TLGen_FeedSettings settings = response instanceof TLGen_feed_FeedMessages ? settingsOf((TLGen_feed_FeedMessages) response) : null;
            apply(account, settings);
            if (done != null) done.run(settings != null);
        }));
    }

    /**
     * Saves For you's translation as cached: the target while it is on (no target turns the translation off), and the
     * Don't translate list (without it the server keeps the saved one, an empty one clears it).
     */
    public static void saveForYou(int account, Utilities.Callback<Boolean> done) {
        NewsSettings s = get(account);
        TLMethod_feed_setForYouSettings req = new TLMethod_feed_setForYouSettings();
        if (s.translateEnabled) req.translate_to_lang = NewsTranslator.target(account);
        req.do_not_translate_langs = s.skipped == null ? new ArrayList<>() : new ArrayList<>(s.skipped);
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            boolean ok = response instanceof TLGen_FeedSettings;
            if (ok) apply(account, (TLGen_FeedSettings) response);
            if (done != null) done.run(ok);
        }));
    }

    /** The user picked a News tab (not a page load or a search). */
    public static void setSelectedTab(int account, boolean added) {
        NewsSettings s = get(account);
        if (s.openAdded == added) return;
        s.openAdded = added;
        s.write(account);
        TLMethod_feed_setSelectedTab req = new TLMethod_feed_setSelectedTab();
        req.open_added = added;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            if (response instanceof TLGen_FeedSettings) apply(account, (TLGen_FeedSettings) response);
        });
    }

    /** Hides a channel from For you (and its search), or lets it back; this session's list follows at once. */
    public static void setChannelHidden(int account, long chatId, boolean hide, Utilities.Callback<TLRPC.TL_error> done) {
        if (hide) addHiddenChannel(account, chatId);
        else removeHiddenChannel(account, chatId);
        MessagesController controller = MessagesController.getInstance(account);
        if (controller.getChat(chatId) == null) {
            // after a restart the channel may only be in the local database
            TLGen_Chat chat = org.telegram.messenger.MessagesStorage.getInstance(account).getChatSync(chatId);
            if (chat != null) controller.putChat(chat, true);
        }
        TLGen_InputChannel channel = controller.getInputChannel(chatId);
        if (channel == null || channel instanceof TLGen_InputChannel_inputChannelEmpty) {
            if (done != null) done.run(null);
            return;
        }
        TLMethod_feed_setChannelHidden req = new TLMethod_feed_setChannelHidden();
        req.channel = channel;
        req.hidden = hide;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null && hide && "HIDDEN_CHANNELS_LIMIT".equals(error.text)) removeHiddenChannel(account, chatId);
            if (done != null) done.run(error);
        }));
    }

    // MARK: [NEWS-SOURCES]

    public static boolean includesArchive(int account) {
        return get(account).includeArchive;
    }

    public static void setIncludesArchive(int account, boolean include) {
        NewsHints.setArchiveAnswered(account);
        NewsSettings s = get(account);
        s.includeArchive = include;
        s.write(account);
    }

    /** The folders whose channels Added shows (the server's filter_ids); empty: every channel. */
    public static HashSet<Integer> getShownFolders(int account) {
        return new HashSet<>(get(account).folders);
    }

    /**
     * The folders picked out of the offered ones. Every offered folder (or none) picked means no limit: an empty
     * filter_ids, every channel.
     */
    public static void setFolders(int account, Set<Integer> offered, Set<Integer> shown) {
        NewsHints.setFoldersAnswered(account);
        HashSet<Integer> filter = new HashSet<>(shown);
        if (filter.containsAll(offered)) filter.clear();
        NewsSettings s = get(account);
        s.folders.clear();
        s.folders.addAll(filter);
        s.write(account);
    }

    /** Broadcast channels in the archive (folder 1), as far as the dialogs are loaded. */
    public static int countArchivedChannels(int account) {
        MessagesController controller = MessagesController.getInstance(account);
        int count = 0;
        ArrayList<TLGen_Dialog> dialogs = controller.getDialogs(1);
        if (dialogs == null) return 0;
        for (TLGen_Dialog dialog : dialogs) {
            if (dialog == null || dialog.id >= 0) continue;
            TLGen_Chat chat = controller.getChat(-dialog.id);
            if (ChatObject.isChannelAndNotMegaGroup(chat) && !ChatObject.isNotInChat(chat)) count++;
        }
        return count;
    }

    /**
     * Whether a folder is offered as a source for Added: one of the user's own folders (not All Chats, not locked)
     * made of picked chats. A folder that picks chats by kind or state (Unread, Unmuted, Channels, Contacts, Bots…)
     * is left out.
     */
    public static boolean isSourceFolder(MessagesController.DialogFilter filter) {
        if (filter == null || filter.isDefault() || filter.locked) return false;
        int rules = MessagesController.DIALOG_FILTER_FLAG_ALL_CHATS
            | MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_READ
            | MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_MUTED;
        return (filter.flags & rules) == 0;
    }

    /** The user's source folders ({@link #isSourceFolder}) that hold at least one broadcast channel, in the folder tabs' order. */
    public static ArrayList<MessagesController.DialogFilter> foldersWithChannels(int account) {
        MessagesController controller = MessagesController.getInstance(account);
        AccountInstance instance = AccountInstance.getInstance(account);
        ArrayList<MessagesController.DialogFilter> result = new ArrayList<>();
        ArrayList<TLGen_Dialog> all = new ArrayList<>(controller.getAllDialogs());
        for (MessagesController.DialogFilter filter : controller.getDialogFilters()) {
            if (!isSourceFolder(filter)) continue;
            for (TLGen_Dialog dialog : all) {
                if (dialog == null || dialog.id >= 0) continue;
                TLGen_Chat chat = controller.getChat(-dialog.id);
                if (!ChatObject.isChannelAndNotMegaGroup(chat)) continue;
                if (filter.includesDialog(instance, dialog.id, dialog, true)) {
                    result.add(filter);
                    break;
                }
            }
        }
        return result;
    }

    /**
     * Whether Added leaves out this channel's posts (as the server does, for posts already on screen): an archived
     * channel when the archive is out, a channel in none of the picked folders. A channel added to News by hand
     * (in_news) always stays.
     */
    public static boolean isExcludedFromAdded(int account, long dialogId) {
        MessagesController controller = MessagesController.getInstance(account);
        TLGen_Chat chat = controller.getChat(-dialogId);
        if (chat == null || chat.in_news) return false;
        TLGen_Dialog dialog = controller.dialogs_dict.get(dialogId);
        if (dialog == null) return false;
        if (dialog.folder_id == 1 && !includesArchive(account)) return true;
        HashSet<Integer> shown = get(account).folders;
        if (shown.isEmpty()) return false;
        AccountInstance instance = AccountInstance.getInstance(account);
        for (MessagesController.DialogFilter filter : controller.getDialogFilters()) {
            if (filter == null || !shown.contains(filter.id)) continue;
            if (filter.includesDialog(instance, dialogId, dialog, true)) return false;
        }
        return true;
    }

    // MARK: the open tab

    /** The tab News opens on: Added if the user left it there, else For you. */
    public static boolean isOpenAdded(int account) {
        return get(account).openAdded;
    }

    // MARK: [NEWS-TRANSLATE]

    public static boolean isTranslateEnabled(int account) {
        return get(account).translateEnabled;
    }

    /** Saved with saveForYou; answered: the For you card's question is answered. */
    public static void setTranslate(int account, boolean answered, boolean enabled) {
        if (answered) NewsHints.setTranslateAnswered(account);
        NewsSettings s = get(account);
        s.translateEnabled = enabled;
        s.write(account);
    }

    /** The language News translates into; null = the app's language. */
    public static String getTranslateTarget(int account) {
        return get(account).translateTarget;
    }

    public static void setTranslateTarget(int account, String code) {
        NewsSettings s = get(account);
        s.translateTarget = code;
        s.write(account);
    }

    /** Languages (ISO 639-1) never translated in For you: the server's list; null until it has one. */
    public static HashSet<String> getSkippedLanguages(int account) {
        HashSet<String> skipped = get(account).skipped;
        return skipped == null ? null : new HashSet<>(skipped);
    }

    public static void setSkippedLanguages(int account, Set<String> codes) {
        NewsSettings s = get(account);
        s.skipped = new HashSet<>(codes);
        s.write(account);
    }

    /**
     * What Don't translate starts with when translation is turned on: the languages of the device's keyboards, less
     * the target; the device's language when no keyboard names one.
     */
    public static HashSet<String> defaultSkippedLanguages(int account) {
        HashSet<String> set = new HashSet<>();
        try {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) org.telegram.messenger.ApplicationLoader.applicationContext.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            for (android.view.inputmethod.InputMethodInfo method : imm.getEnabledInputMethodList()) {
                for (android.view.inputmethod.InputMethodSubtype subtype : imm.getEnabledInputMethodSubtypeList(method, true)) {
                    if (!"keyboard".equals(subtype.getMode())) continue;
                    String tag = android.os.Build.VERSION.SDK_INT >= 24 && !TextUtils.isEmpty(subtype.getLanguageTag()) ? subtype.getLanguageTag() : subtype.getLocale();
                    String code = NewsTranslator.normalize(tag);
                    if (!code.isEmpty() && org.telegram.ui.Components.TranslateAlert2.languageName(code) != null) set.add(code);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        if (set.isEmpty()) set.add(NewsActivity.systemLanguage());
        set.remove(NewsTranslator.target(account));
        return set;
    }

    // MARK: [NEWS-SETTINGS] hidden channels, as far as this session knows

    public static ArrayList<Long> getHiddenChannels(int account) {
        return new ArrayList<>(get(account).hidden);
    }

    public static void addHiddenChannel(int account, long chatId) {
        ArrayList<Long> hidden = get(account).hidden;
        hidden.remove(chatId);
        hidden.add(0, chatId);
    }

    public static void setHiddenChannels(int account, List<Long> chatIds) {
        ArrayList<Long> hidden = get(account).hidden;
        hidden.clear();
        hidden.addAll(chatIds);
    }

    public static void removeHiddenChannel(int account, long chatId) {
        get(account).hidden.remove(chatId);
    }

    // MARK: interests

    /** the last feed.getInterestCategories answer, with the selection as last saved; null: none yet */
    private TLGen_feed_InterestCategories_interestCategories interests;
    private boolean interestsRead;

    /** The cached interests (the topics and the selected ones), shown until the server answers; null: none cached. */
    public static TLGen_feed_InterestCategories_interestCategories getInterests(int account) {
        NewsSettings s = get(account);
        if (!s.interestsRead) {
            s.interestsRead = true;
            String value = MessagesController.getMainSettings(account).getString(INTERESTS_KEY, null);
            if (value != null) {
                try {
                    SerializedData data = new SerializedData(Base64.decode(value, Base64.DEFAULT));
                    TLGen_feed_InterestCategories cached = TLGen_feed_InterestCategories.TLdeserialize(data, data.readInt32(false), false);
                    if (cached instanceof TLGen_feed_InterestCategories_interestCategories) s.interests = (TLGen_feed_InterestCategories_interestCategories) cached;
                    data.cleanup();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        }
        return s.interests;
    }

    /** A feed.getInterestCategories answer: it replaces the cache. */
    public static void setInterests(int account, TLGen_feed_InterestCategories_interestCategories interests) {
        if (interests == null) return;
        NewsSettings s = get(account);
        s.interestsRead = true;
        s.interests = interests;
        s.writeInterests(account);
    }

    /** The server took a new selection (feed.setInterestCategories): the cached one follows. */
    public static void setSelectedInterests(int account, List<Integer> selected) {
        TLGen_feed_InterestCategories_interestCategories cached = getInterests(account);
        if (cached == null) return;
        cached.selected = new ArrayList<>(selected);
        get(account).writeInterests(account);
    }

    private void writeInterests(int account) {
        SerializedData data = new SerializedData();
        interests.serializeToStream(data);
        MessagesController.getMainSettings(account).edit().putString(INTERESTS_KEY, Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP)).apply();
        data.cleanup();
    }

    /** AI first, then an order that wraps into three balanced rows; unknown topics after them. */
    private static final String[] INTEREST_ORDER = {"ai", "psychology", "politics", "crypto", "biotech", "games", "sport", "health", "inspiration"};

    public static ArrayList<TLGen_feed_InterestCategory> orderInterests(List<TLGen_feed_InterestCategory> categories) {
        ArrayList<TLGen_feed_InterestCategory> ordered = new ArrayList<>(), rest = new ArrayList<>(categories);
        for (String name : INTEREST_ORDER) {
            for (int i = 0; i < rest.size(); i++) {
                TLGen_feed_InterestCategory category = rest.get(i);
                if (category.title != null && category.title.trim().equalsIgnoreCase(name)) {
                    ordered.add(category);
                    rest.remove(i);
                    break;
                }
            }
        }
        ordered.addAll(rest);
        return ordered;
    }
}
