package org.telegram.ui;

import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LanguageDetector;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * [NEWS-TRANSLATE] For you's translation (FeedSettings.for_you_translate_to_lang; Premium, or feed_translations_mode_nopremium), on demand: only posts
 * on screen are translated (check), as a chat does. A post's language is detected on the device (LanguageDetector);
 * posts in another language that the user didn't list under "Don't translate" are gathered for a moment and sent in one
 * batch (feed.translatePosts: posts of any channels, up to 20 and 32000 characters), at once when a batch is full.
 * Posts show at once, "Translating…" until their translation arrives. Translations are kept on the device by post,
 * edit and target language. Added is never translated.
 */
public class NewsTranslator {
    public static final int STATE_NONE = 0, STATE_TRANSLATING = 1, STATE_TRANSLATED = 2, STATE_ORIGINAL = 3;
    /** a detected language that no detector could name: translated anyway, shown without its name */
    public static final String UNKNOWN = "?";

    private static final int BATCH = 20, BATCH_CHARS = 32000;
    /** as chats group their translations (TranslateController) */
    private static final int GROUPING_DELAY = 80;

    private final int account;
    private final Utilities.Callback<TLRPC.Message> onChanged;
    /** detected languages by post ("" none) */
    private final HashMap<String, String> languages = new HashMap<>();
    /** detections running, with what waits on each */
    private final java.util.HashMap<String, ArrayList<Runnable>> detecting = new java.util.HashMap<>();
    /** posts queued or in a request, by post and target */
    private final HashSet<String> translating = new HashSet<>();
    /**
     * posts the server had no translation of, or whose request failed, by post and target: not asked again this
     * session, and shown as they are
     */
    private final HashSet<String> untranslatable = new HashSet<>();
    /** requests in flight */
    private final ArrayList<Batch> sending = new ArrayList<>();

    /** One feed.translatePosts: its posts, and those still wanted (the others left the list). */
    private static class Batch {
        final ArrayList<TLRPC.Message> posts;
        final String[] keys;
        final HashSet<String> live = new HashSet<>();
        int requestId;
        boolean cancelled;

        Batch(ArrayList<TLRPC.Message> posts, String to) {
            this.posts = posts;
            keys = new String[posts.size()];
            for (int i = 0; i < posts.size(); i++) live.add(keys[i] = cacheKey(posts.get(i), to));
        }
    }
    /** posts the user switched back to their original */
    private final HashSet<String> shownOriginal = new HashSet<>();
    private final ArrayList<TLRPC.Message> queue = new ArrayList<>();
    private Runnable flush;
    private int queuedChars;
    private boolean stopped; // the server refused (a quota): no more requests this session

    public NewsTranslator(int account, Utilities.Callback<TLRPC.Message> onChanged) {
        this.account = account;
        this.onChanged = onChanged;
        Cache.get(account).load(null);
    }

    /** Whether For you is translated now: turned on, and offered to this user (MessagesController.newsTranslationAllowed). */
    public static boolean isActive(int account) {
        // nothing is assumed before the server's settings arrive
        return NewsSettings.isTranslateEnabled(account) && MessagesController.getInstance(account).newsTranslationAllowed();
    }

    /** The language posts are translated into: the one picked in News Settings, else the app's. */
    public static String target(int account) {
        String picked = NewsSettings.getTranslateTarget(account);
        if (!TextUtils.isEmpty(picked)) return normalize(picked);
        String lang = TranslateController.currentLanguage();
        return lang == null ? "en" : normalize(lang);
    }

    static String key(TLRPC.Message m) {
        return MessageObject.getDialogId(m) + "_" + m.id;
    }

    private static String cacheKey(TLRPC.Message m, String to) {
        return key(m) + "_" + m.edit_date + ">" + to;
    }

    static String normalize(String lang) {
        if (lang == null) return "";
        lang = lang.toLowerCase();
        int cut = lang.indexOf('-');
        if (cut < 0) cut = lang.indexOf('_');
        return cut > 0 ? lang.substring(0, cut) : lang;
    }

    private static boolean hasText(TLRPC.Message m) {
        return m != null && m.id > 0 && !TextUtils.isEmpty(m.message);
    }

    // MARK: what a post shows

    public int state(TLRPC.Message m) {
        if (!hasText(m) || !isActive(account)) return STATE_NONE;
        final String to = target(account), k = key(m);
        final boolean translated = hasTranslation(m, to); // (a cached one also names the language)
        // a language put on Don't translate leaves its posts as they are, a translation already made included
        if (isSkipped(languages.get(k))) return STATE_NONE;
        if (translated) return shownOriginal.contains(k) ? STATE_ORIGINAL : STATE_TRANSLATED;
        String lang = languages.get(k);
        if (lang == null) return STATE_NONE;
        if (!wanted(lang, to) || untranslatable.contains(cacheKey(m, to)) || stopped) return STATE_NONE;
        return STATE_TRANSLATING;
    }

    /** The language the post was translated from (UNKNOWN when no detector named it), or null. */
    public String sourceLanguage(TLRPC.Message m) {
        if (m == null) return null;
        String lang = languages.get(key(m));
        if (TextUtils.isEmpty(lang) && m.originalLanguage != null) lang = normalize(m.originalLanguage);
        return TextUtils.isEmpty(lang) ? null : lang;
    }

    /** Show Original / Show Translation. */
    public void toggleOriginal(TLRPC.Message m) {
        final String k = key(m);
        if (!shownOriginal.remove(k)) shownOriginal.add(k);
        onChanged.run(m);
    }

    private boolean hasTranslation(TLRPC.Message m, String to) {
        if (m.translatedText != null && to.equals(m.translatedToLanguage) && !TextUtils.isEmpty(m.translatedText.text)) return true;
        Translation cached = Cache.get(account).get(cacheKey(m, to));
        if (cached == null) return false;
        m.translatedText = cached.text;
        m.translatedToLanguage = to;
        if (!TextUtils.isEmpty(cached.from) && languages.get(key(m)) == null) languages.put(key(m), cached.from);
        return true;
    }

    private boolean isSkipped(String lang) {
        if (TextUtils.isEmpty(lang)) return false;
        java.util.HashSet<String> skip = NewsSettings.getSkippedLanguages(account);
        return skip != null && skip.contains(lang);
    }

    private boolean wanted(String lang, String to) {
        if (lang == null || lang.isEmpty() || "und".equals(lang) || lang.equals(to)) return false;
        java.util.HashSet<String> skip = NewsSettings.getSkippedLanguages(account);
        return skip == null || !skip.contains(lang);
    }

    // MARK: posts on screen

    /** A post on (or near) the screen: its language detected, then queued for the next batch if it needs translating. */
    public void check(TLRPC.Message m) {
        if (!hasText(m) || !isActive(account) || stopped) return;
        Cache.get(account).load(() -> detect(m, () -> {
            final String to = target(account);
            if (hasTranslation(m, to)) {
                onChanged.run(m);
                return;
            }
            final String ck = cacheKey(m, to);
            if (!wanted(languages.get(key(m)), to) || untranslatable.contains(ck) || translating.contains(ck)) return;
            translating.add(ck);
            queue.add(m);
            onChanged.run(m); // Translating…
            queuedChars += m.message.length();
            if (queue.size() >= BATCH || queuedChars >= BATCH_CHARS) {
                // a full batch goes at once
                if (flush != null) AndroidUtilities.cancelRunOnUIThread(flush);
                flush();
            } else if (flush == null) {
                AndroidUtilities.runOnUIThread(flush = this::flush, GROUPING_DELAY);
            }
        }));
    }

    /**
     * A post further down, not on screen yet: its language is found in advance (no request), so it shows Translating…
     * the moment it is bound, and a translation already on the device right away.
     */
    public void detectAhead(TLRPC.Message m) {
        if (!hasText(m) || !isActive(account) || stopped) return;
        final String k = key(m);
        if (languages.containsKey(k) || detecting.containsKey(k)) return;
        Cache.get(account).load(() -> {
            if (hasTranslation(m, target(account))) {
                onChanged.run(m);
                return;
            }
            detect(m, () -> onChanged.run(m));
        });
    }

    private void detect(TLRPC.Message m, Runnable then) {
        final String k = key(m);
        if (languages.containsKey(k)) {
            then.run();
            return;
        }
        ArrayList<Runnable> waiting = detecting.get(k);
        if (waiting != null) {
            // already being detected (ahead of the screen): this waits on the same answer
            waiting.add(then);
            return;
        }
        if (m.originalLanguage != null) {
            languages.put(k, normalize(m.originalLanguage));
            then.run();
            return;
        }
        final String to = target(account);
        final Utilities.Callback<String> done = result -> {
            String lang = normalize(result);
            if ((lang.isEmpty() || "und".equals(lang)) && mostlyOtherScript(m.message, to)) {
                // the detector gave up on a short, mixed post: its script's main language, or one with no name
                lang = scriptLanguage(m.message);
            }
            languages.put(k, lang);
            ArrayList<Runnable> all = detecting.remove(k);
            if (all != null) for (Runnable r : all) r.run();
        };
        ArrayList<Runnable> all = new ArrayList<>();
        all.add(then);
        detecting.put(k, all);
        try {
            LanguageDetector.detectLanguage(m.message,
                result -> AndroidUtilities.runOnUIThread(() -> done.run(result)),
                error -> AndroidUtilities.runOnUIThread(() -> done.run("")));
        } catch (Exception e) {
            done.run("");
        }
    }

    private static String scriptLanguage(String text) {
        int cyrillic = 0, arabic = 0, han = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) continue;
            Character.UnicodeScript script = Character.UnicodeScript.of(c);
            if (script == Character.UnicodeScript.CYRILLIC) cyrillic++;
            else if (script == Character.UnicodeScript.ARABIC) arabic++;
            else if (script == Character.UnicodeScript.HAN) han++;
        }
        int top = Math.max(cyrillic, Math.max(arabic, han));
        if (top == 0) return UNKNOWN;
        return top == cyrillic ? "ru" : top == arabic ? "ar" : "zh";
    }

    /** Whether most letters of the text are outside the target's script (Latin or not). */
    private static boolean mostlyOtherScript(String text, String to) {
        int latin = 0, other = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) continue;
            if (Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN) latin++; else other++;
        }
        boolean latinTarget = !"ru".equals(to) && !"uk".equals(to) && !"ar".equals(to) && !"fa".equals(to) && !"zh".equals(to) && !"ja".equals(to) && !"ko".equals(to);
        int total = latin + other;
        return total >= 8 && (latinTarget ? other > total * .5f : latin > total * .5f);
    }

    private void flush() {
        flush = null;
        queuedChars = 0;
        final String to = target(account);
        ArrayList<TLRPC.Message> posts = new ArrayList<>(queue);
        queue.clear();
        for (ArrayList<TLRPC.Message> batch : batches(posts)) send(batch, to);
    }

    private static ArrayList<ArrayList<TLRPC.Message>> batches(List<TLRPC.Message> posts) {
        ArrayList<ArrayList<TLRPC.Message>> result = new ArrayList<>();
        ArrayList<TLRPC.Message> batch = new ArrayList<>();
        int chars = 0;
        for (TLRPC.Message m : posts) {
            int length = m.message == null ? 0 : m.message.length();
            if (!batch.isEmpty() && (batch.size() >= BATCH || chars + length > BATCH_CHARS)) {
                result.add(batch);
                batch = new ArrayList<>();
                chars = 0;
            }
            batch.add(m);
            chars += length;
        }
        if (!batch.isEmpty()) result.add(batch);
        return result;
    }

    private void send(ArrayList<TLRPC.Message> posts, String to) {
        final Batch batch = new Batch(posts, to);
        TLMethod_feed_translatePosts req = new TLMethod_feed_translatePosts();
        for (TLRPC.Message m : posts) {
            translating.add(cacheKey(m, to));
            TLGen_InputFeedPost_inputFeedPost post = new TLGen_InputFeedPost_inputFeedPost();
            post.peer = MessagesController.getInstance(account).getInputPeer(MessageObject.getDialogId(m));
            post.msg_id = m.id;
            req.posts.add(post);
        }
        req.to_lang = to;
        sending.add(batch);
        batch.requestId = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            sending.remove(batch);
            if (batch.cancelled) return;
            ArrayList<TLRPC.TL_textWithEntities> result = response instanceof TLGen_messages_TranslatedText ? ((TLGen_messages_TranslatedText) response).result : null;
            if (error != null) {
                FileLog.d("news translate: " + error.text);
                if (error.text != null && (error.text.contains("QUOTA") || error.text.contains("PREMIUM") || error.text.contains("FLOOD"))) stopped = true;
            }
            for (int i = 0; i < posts.size(); i++) {
                final String ck = batch.keys[i];
                // a post that left the list was let go: a later request may have it now
                if (!batch.live.contains(ck)) continue;
                TLRPC.Message m = posts.get(i);
                translating.remove(ck);
                // in the posts' order; an empty text for a post the server couldn't read
                TLRPC.TL_textWithEntities text = result != null && i < result.size() ? result.get(i) : null;
                if (text == null || TextUtils.isEmpty(text.text) || TextUtils.equals(text.text, m.message)) {
                    // no translation, or the request failed: remembered, not asked again; the post shows as it is
                    untranslatable.add(ck);
                } else {
                    m.translatedText = text;
                    m.translatedToLanguage = to;
                    Cache.get(account).put(ck, languages.get(key(m)), text);
                }
                onChanged.run(m);
            }
        }));
    }

    /**
     * For you's list now holds only these posts (by key): the others were refreshed away or removed. Their queued or
     * requested translations are dropped, and a request none of whose posts is left is cancelled.
     */
    public void retain(java.util.Set<String> present) {
        final String to = target(account);
        for (int i = queue.size() - 1; i >= 0; i--) {
            TLRPC.Message m = queue.get(i);
            if (present.contains(key(m))) continue;
            queue.remove(i);
            translating.remove(cacheKey(m, to));
            queuedChars -= m.message == null ? 0 : m.message.length();
        }
        if (queue.isEmpty()) {
            queuedChars = 0;
            if (flush != null) {
                AndroidUtilities.cancelRunOnUIThread(flush);
                flush = null;
            }
        }
        for (int b = sending.size() - 1; b >= 0; b--) {
            Batch batch = sending.get(b);
            for (int i = 0; i < batch.posts.size(); i++) {
                final String ck = batch.keys[i];
                if (!batch.live.contains(ck) || present.contains(key(batch.posts.get(i)))) continue;
                batch.live.remove(ck);
                translating.remove(ck);
            }
            if (batch.live.isEmpty()) {
                // every post of it is gone: the request itself goes
                batch.cancelled = true;
                sending.remove(b);
                ConnectionsManager.getInstance(account).cancelRequest(batch.requestId, true);
            }
        }
    }

    // MARK: the device's translations

    private static class Translation {
        String from;
        TLRPC.TL_textWithEntities text;
    }

    /** The last translations, by post, edit and target language, kept in a file per account. */
    private static class Cache {
        private static final int MAX = 600;
        private static final Cache[] instances = new Cache[UserConfig.MAX_ACCOUNT_COUNT];

        static Cache get(int account) {
            if (instances[account] == null) instances[account] = new Cache(account);
            return instances[account];
        }

        private final int account;
        private final LinkedHashMap<String, Translation> entries = new LinkedHashMap<String, Translation>(64, .75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Translation> eldest) {
                return size() > MAX;
            }
        };
        private boolean loaded, loading;
        private final ArrayList<Runnable> waiting = new ArrayList<>();
        private Runnable save;

        private Cache(int account) {
            this.account = account;
        }

        private File file() {
            return new File(ApplicationLoader.getFilesDirFixed(), "news_translations_" + account + ".dat");
        }

        void load(Runnable then) {
            if (loaded) {
                if (then != null) then.run();
                return;
            }
            if (then != null) waiting.add(then);
            if (loading) return;
            loading = true;
            Utilities.globalQueue.postRunnable(() -> {
                final LinkedHashMap<String, Translation> read = new LinkedHashMap<>();
                try {
                    File f = file();
                    if (f.exists()) {
                        SerializedData data = new SerializedData(f);
                        int version = data.readInt32(false);
                        int count = version == 1 ? data.readInt32(false) : 0;
                        for (int i = 0; i < count; i++) {
                            String key = data.readString(false);
                            Translation e = new Translation();
                            e.from = data.readString(false);
                            e.text = TLRPC.TL_textWithEntities.TLdeserialize(data, data.readInt32(false), false);
                            if (key != null && e.text != null) read.put(key, e);
                        }
                        data.cleanup();
                    }
                } catch (Exception e) {
                    FileLog.e(e);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    for (Map.Entry<String, Translation> e : read.entrySet()) if (!entries.containsKey(e.getKey())) entries.put(e.getKey(), e.getValue());
                    loaded = true;
                    loading = false;
                    ArrayList<Runnable> run = new ArrayList<>(waiting);
                    waiting.clear();
                    for (Runnable r : run) r.run();
                });
            });
        }

        Translation get(String key) {
            return entries.get(key);
        }

        void put(String key, String from, TLRPC.TL_textWithEntities text) {
            Translation e = new Translation();
            e.from = from == null ? "" : from;
            e.text = text;
            entries.put(key, e);
            if (save != null) AndroidUtilities.cancelRunOnUIThread(save);
            AndroidUtilities.runOnUIThread(save = this::save, 2000);
        }

        private void save() {
            save = null;
            final ArrayList<Map.Entry<String, Translation>> copy = new ArrayList<>(entries.entrySet());
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    SerializedData data = new SerializedData();
                    data.writeInt32(1);
                    data.writeInt32(copy.size());
                    for (Map.Entry<String, Translation> e : copy) {
                        data.writeString(e.getKey());
                        data.writeString(e.getValue().from);
                        e.getValue().text.serializeToStream(data);
                    }
                    File tmp = new File(file().getPath() + ".tmp");
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        out.write(data.toByteArray());
                    }
                    data.cleanup();
                    if (!tmp.renameTo(file())) FileLog.d("news translations: can't save");
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
    }
}
