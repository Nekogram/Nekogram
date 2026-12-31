// [DICTATION] tinyasr: on-device speech recognition (Zipformer2 models, int4, with punctuation, capitalization and their
// own end-of-turn head; Silero VAD beside them), linked into the native library. The models (one per set of languages:
// English / Russian / Ukrainian, English / Persian…) and so the languages are the server's list (DictationModels), plus
// any downloaded model it no longer lists. Their files (~35 MB each, + the 2.3 MB VAD) are not in the APK: they come
// from the server as Documents — from the speech settings (SpeechSettingsActivity),
// or when a voice recording starts in their languages — kept in the app's files, their updates checked for at most once
// a day (a model the compiled code can't read is rejected by tinyasr_load). Dictation runs on them alone: no system / network
// speech service is ever used. Voice messages can be transcribed
// with them too ("Transcribe voice messages locally"), with word timings. Models load on their own thread; each
// dictation / transcription runs on a thread of its own.
package org.telegram.ui.Dictation;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.nekomimi.nekogram.helpers.WhisperHelper;

public final class DictationAsr {

    private static final String VAD_FILE = "silero_vad.onnx";
    private static final String PAR_FILE = "tinypar.tpar"; // tinyasr 8: paragraphs of long transcriptions (~700 KB)
    private static final long VAD_BYTES = 2_300_000L; // until the server says (gzipped: less)
    private static final long UPDATE_CHECK_PERIOD = 24 * 60 * 60 * 1000L;

    /** One recognizer file and the languages it knows: base languages ("uz", as tinylid and the settings know them), and
     *  the file's own codes ("uz-Latn", "uz-Latin-Russian", "uz-Cyrl": a language's variants, tinyasr 3 on). */
    public static final class Model {
        public final String name; // its base languages, "en-ru-uk": the file's name
        public final String[] langs;
        volatile String[] tags; // the server's codes for it (its list entry); a downloaded file it no longer lists: langs
        private volatile String[] fileTags; // the loaded file's own codes (tinyasr_lang), over `tags`
        public volatile long bytes; // as downloaded (gzipped)

        private volatile long handle;
        private long paraHandle; // a second copy with tinypar, for voice messages alone (see acquireParagraphs); under `this`
        private boolean paraFailed; // the copy with tinypar couldn't load: not tried again until the files change
        private final Object paraLoading = new Object();
        private int users;                                     // sessions / transcriptions running on `handle` / `paraHandle`
        private final ArrayList<Long> retired = new ArrayList<>(); // replaced handles still in use
        private boolean loadStarted, downloading;
        private volatile float progress;
        private final ArrayList<Ready> waiting = new ArrayList<>();
        private final java.util.HashSet<String> requestedLangs = new java.util.HashSet<>();

        Model(String name, String[] langs, String[] tags, long bytes) {
            this.name = name;
            this.langs = langs;
            this.tags = tags;
            this.bytes = bytes;
        }

        /** The codes of base language {@code lang} (its variants), as the loaded file spells them (else the server's):
         *  in the server's order, then any of the file's the server doesn't list; when the server lists none of the
         *  file's, the one in the language's usual script first ({@link #usual}), then the file's order. A language in
         *  {@link #FIXED_ORDER} in that order instead. Empty: none. */
        public String[] variants(String lang) {
            final ArrayList<String> out = listed(lang);
            for (String[] order : FIXED_ORDER) {
                if (!base(order[0]).equals(lang)) continue;
                java.util.Collections.sort(out, (a, b) -> Integer.compare(indexOf(order, a), indexOf(order, b))); // stable
                break;
            }
            return out.toArray(new String[0]);
        }

        private ArrayList<String> listed(String lang) {
            final String[] server = tags, file = fileTags;
            final ArrayList<String> out = new ArrayList<>();
            for (String t : file != null ? file : server) {
                if (base(t).equals(lang)) out.add(t);
            }
            if (file == null) return out; // the server's own, in its order
            final ArrayList<String> ordered = new ArrayList<>(out.size());
            for (String s : server) {
                for (String t : out) { // BCP 47 codes: any case (the server may lower them)
                    if (t.equalsIgnoreCase(s) && !ordered.contains(t)) ordered.add(t);
                }
            }
            if (ordered.isEmpty()) {
                final String u = usual(out);
                if (u != null) {
                    out.remove(u);
                    out.add(0, u);
                }
                return out;
            }
            for (String t : out) {
                if (!ordered.contains(t)) ordered.add(t);
            }
            return ordered;
        }

        /** {@code langs} ("uz,en") in the file's codes: each language as its chosen variant ({@link #variant}). */
        String codes(String langs) {
            final StringBuilder b = new StringBuilder();
            for (String l : langs.split(",")) {
                if (b.length() > 0) b.append(',');
                b.append(variant(this, l));
            }
            return b.toString();
        }

        /** Shown in the settings. */
        public String size() {
            return AndroidUtilities.formatFileSize(bytes);
        }

        String file() {
            return name + ".tzf";
        }

        /** {@code lang}: a base language ("ku"), or one of its variants as tinylid tells them apart ("ku-Sorani"). */
        public boolean has(String lang) {
            final String b = base(lang);
            for (String l : langs) {
                if (l.equals(b)) return true;
            }
            return false;
        }
    }

    private static volatile Model[] modelArray = new Model[0];
    private static volatile String[] languageArray = new String[0];
    private static boolean modelsBuilt;

    /** The models, in the server's order (downloaded ones it no longer lists after them). */
    public static Model[] models() {
        if (!modelsBuilt) rebuildModels();
        return modelArray;
    }

    /** The settings' language rows: each model's languages the ones before it don't have (English and the like
     *  belong to the first model with them). */
    public static String[] languages() {
        if (!modelsBuilt) rebuildModels();
        return languageArray;
    }

    /** The server's list (or the downloaded files) changed: the models again, the ones there kept (loaded, downloading). */
    static synchronized void rebuildModels() {
        modelsBuilt = true;
        final Model[] old = modelArray;
        final ArrayList<Model> out = new ArrayList<>();
        final ArrayList<String[]> local = new ArrayList<>(); // downloaded files' codes, by their names
        final File[] files = dir().listFiles();
        if (files != null) {
            for (File f : files) {
                final String n = f.getName();
                if (n.endsWith(".tzf")) local.add(codesOfName(n.substring(0, n.length() - 4)));
            }
        }
        final ArrayList<TLGen_TranscriptionModel> list = DictationModels.cachedList();
        if (list != null) {
            for (TLGen_TranscriptionModel e : list) {
                if (!DictationModels.isModel(e)) continue;
                final String[] tags = e.languages.toArray(new String[0]);
                String[] name = tags; // a downloaded file with these codes keeps its name (order)
                for (String[] l : local) {
                    if (sameLangs(l, tags)) name = l;
                }
                addModel(out, old, name, tags, e.document.size);
            }
        }
        for (String[] l : local) {
            boolean listed = false;
            for (Model m : out) listed |= sameLangs(m.tags, l);
            if (!listed) addModel(out, old, l, l, new File(dir(), nameOf(l) + ".tzf").length());
        }
        // [ASR-VARIANTS] a model none of whose languages is its own best is skipped: another model has each of them, and
        // one in more or more concrete variants (version 2's en-ru-uz "uz", still listed, next to the Uzbek model's
        // "uz-Latn" / "uz-Latin-Russian" / "uz-Cyrl"; its en and ru are en-ru-uk's)
        // — or one other model has all of its languages, as well, and more of them ("id", still listed or downloaded, next
        // to "id-ms")
        for (boolean changed = true; changed; ) {
            changed = false;
            for (Model m : out) {
                boolean covered = true, worse = false;
                for (String l : m.langs) {
                    final int q = quality(m, l);
                    int best = 0;
                    for (Model o : out) {
                        if (o != m) best = Math.max(best, quality(o, l));
                    }
                    if (best < q || best == 0) {
                        covered = false;
                        break;
                    }
                    worse |= best > q;
                }
                // a model another one holds whole, and more ("id" next to "id-ms"): the larger one alone
                for (Model o : out) {
                    if (worse || o == m || o.langs.length <= m.langs.length) continue;
                    boolean holds = true;
                    for (String l : m.langs) holds &= quality(o, l) >= quality(m, l);
                    if (holds) covered = worse = true;
                }
                if (covered && worse) {
                    out.remove(m);
                    changed = true;
                    break;
                }
            }
        }
        final java.util.LinkedHashSet<String> langs = new java.util.LinkedHashSet<>();
        for (Model m : out) java.util.Collections.addAll(langs, m.langs);
        modelArray = out.toArray(new Model[0]);
        languageArray = langs.toArray(new String[0]);
    }

    private static void addModel(ArrayList<Model> out, Model[] old, String[] nameCodes, String[] tags, long bytes) {
        final String name = nameOf(nameCodes);
        final String[] langs = bases(java.util.Arrays.asList(tags));
        for (Model m : out) {
            if (m.name.equals(name)) return;
        }
        for (Model m : old) {
            if (m.name.equals(name)) {
                if (bytes > 0) m.bytes = bytes;
                m.tags = tags;
                out.add(m);
                return;
            }
        }
        out.add(new Model(name, langs, tags, bytes));
    }

    /** How well {@code m} offers base language {@code lang}: 0 not at all; more variants better, and a concrete one
     *  ("uz-Cyrl") better than the bare code ("uz"). */
    private static int quality(Model m, String lang) {
        final String[] v = m.variants(lang);
        boolean concrete = false;
        for (String t : v) concrete |= t.indexOf('-') >= 0;
        return v.length * 2 + (concrete ? 1 : 0);
    }

    /** A model's name (its file's, without .tzf) from its codes: plain codes joined by "-" as before ("en-ru-uk", "uz");
     *  with variants, the codes joined by "+" ("uz-Latn+uz-Latin-Russian+uz-Cyrl"), so it never takes an older model's
     *  name for the same language. */
    private static String nameOf(String[] codes) {
        for (String c : codes) {
            if (c.indexOf('-') >= 0) return TextUtils.join("+", codes);
        }
        return TextUtils.join("-", codes);
    }

    /** The codes a model's name stands for ({@link #nameOf} back). */
    private static String[] codesOfName(String name) {
        if (name.indexOf('+') >= 0) return name.split("\\+");
        final String[] parts = name.split("-");
        for (String p : parts) {
            if (!p.matches("[a-z]{2,3}")) return new String[]{name}; // one code with variants ("uz-Cyrl")
        }
        return parts;
    }

    /** Variants shown in this order whatever the server's (it sends each model's codes sorted, lowercased); the first is
     *  the default. Codes not here go after them. */
    private static final String[][] FIXED_ORDER = {
        {"uz-Latn", "uz-Latin-Russian", "uz-Cyrl"}, // TODO: the server's order, once it keeps it
    };

    private static int indexOf(String[] order, String code) {
        for (int i = 0; i < order.length; i++) {
            if (order[i].equalsIgnoreCase(code)) return i;
        }
        return order.length;
    }

    /** A code's base language: "uz-Latin-Russian" → "uz". */
    public static String base(String tag) {
        if (tag == null) return null;
        final int i = tag.indexOf('-');
        return (i < 0 ? tag : tag.substring(0, i)).toLowerCase(Locale.ROOT);
    }

    /** The distinct base languages of {@code tags}, in order. */
    private static String[] bases(java.util.Collection<String> tags) {
        final java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String t : tags) out.add(base(t));
        return out.toArray(new String[0]);
    }

    /** The variant of {@code lang} recognition uses with {@code m}: the one picked ({@link #setVariant}) if the model has
     *  it, else the model's first; {@code lang} itself for a model without variants of it. */
    public static String variant(Model m, String lang) {
        final String b = base(lang);
        if (b != null && !b.equals(lang)) { // a variant tinylid heard (Sorani, Kurmanji: languages of their own, not scripts): that one
            for (String t : m.variants(b)) {
                if (t.equalsIgnoreCase(lang)) return t;
            }
            lang = b;
        }
        final String[] v = m.variants(lang);
        if (v.length == 0) return lang;
        final String picked = prefs().getString("asr_variant_" + lang, null);
        for (String t : v) {
            if (t.equalsIgnoreCase(picked)) return t; // BCP 47 codes: any case (the server may lower them)
        }
        return v[0];
    }

    /** Of one language's codes, the plain one if the model has it ("hi" of "hi", "hi-Deva": the model's own default);
     *  else the one in its usual script with nothing more ("uz": Latin, CLDR's likely subtags → "uz-Latn", not
     *  "uz-Latin-Russian"); null: none, or no way to tell. */
    private static String usual(List<String> codes) {
        if (codes.size() < 2) return null;
        final String lang = base(codes.get(0));
        for (String c : codes) {
            if (c.equalsIgnoreCase(lang)) return c;
        }
        if (android.os.Build.VERSION.SDK_INT < 24) return null;
        final String script = android.icu.util.ULocale.addLikelySubtags(new android.icu.util.ULocale(lang)).getScript();
        if (TextUtils.isEmpty(script)) return null;
        for (String c : codes) {
            final String[] p = c.split("-");
            if (p.length == 2 && p[1].equalsIgnoreCase(script)) return c;
        }
        return null;
    }

    /** The variant picked for base language {@code lang} (e.g. "uz-Cyrl"); null: the model's first. */
    public static void setVariant(String lang, String tag) {
        prefs().edit().putString("asr_variant_" + lang, tag).apply();
    }

    private static boolean sameLangs(String[] a, String[] b) {
        final String[] x = new String[a.length], y = new String[b.length]; // codes: any case
        for (int i = 0; i < a.length; i++) x[i] = a[i].toLowerCase(Locale.ROOT);
        for (int i = 0; i < b.length; i++) y[i] = b[i].toLowerCase(Locale.ROOT);
        java.util.Arrays.sort(x);
        java.util.Arrays.sort(y);
        return java.util.Arrays.equals(x, y);
    }

    public interface Ready {
        /** On the main thread: the model is loaded (true), or couldn't be downloaded / loaded (false). */
        void done(boolean ok);
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();          // load
    private static final ExecutorService downloader = Executors.newSingleThreadExecutor();
    private static final ExecutorService vadDownloader = Executors.newSingleThreadExecutor(); // beside a model's download
    private static final ArrayList<Runnable> listeners = new ArrayList<>();

    private DictationAsr() {}

    // ---------------------------------------------------------------- settings

    private static SharedPreferences prefs() {
        return MessagesController.getGlobalMainSettings();
    }

    public static boolean isAutoDetect() {
        return prefs().getBoolean("asr_auto", true);
    }

    public static void setAutoDetect(boolean on) {
        prefs().edit().putBoolean("asr_auto", on).apply();
    }

    /** The speech settings' "Divide into paragraphs" (on by default): on-device transcriptions of voice messages longer than
     *  300 characters, and dictations once they stop, come in paragraphs, tinypar's ("\n" / "\n\n" words). They run on a
     *  copy of the model loaded with tinypar ({@link #acquireParagraphs}); captions (calls, stories) keep the plain one. */
    public static boolean isParagraphs() {
        return prefs().getBoolean("asr_paragraphs", true);
    }

    public static void setParagraphs(boolean on) {
        if (on == isParagraphs()) return;
        prefs().edit().putBoolean("asr_paragraphs", on).apply();
        if (on && anyDownloaded()) downloadPara(true); // asked for: on any network (the next transcription takes it)
        if (!on) dropParagraphs();
    }

    /** Betas, for debugging (the speech settings' "Show Detected Languages", off by default): a dictation shows
     *  tinylid's last verdict — its top languages, how sure, and how much speech it heard — above its buttons. */
    public static boolean isShowDetected() {
        return (org.telegram.messenger.BuildVars.DEBUG_VERSION || org.telegram.messenger.BuildVars.isBetaApp()) && prefs().getBoolean("asr_show_detected", false);
    }

    public static void setShowDetected(boolean on) {
        prefs().edit().putBoolean("asr_show_detected", on).apply();
    }

    /** The server has speech models: without them none of the speech features (dictation, the voice recording's live
     *  transcript, call captions, local transcription, the speech settings) is shown. */
    public static boolean isSupported() {
        return isAllowed(org.telegram.messenger.UserConfig.selectedAccount) && DictationModels.hasModels();
    }

    /** The speech_to_text app config lets {@code account}'s user have the speech features ("premium" / "enabled"). */
    public static boolean isAllowed(int account) {
        return org.telegram.messenger.UserConfig.isValidAccount(account)
            && org.telegram.messenger.MessagesController.getInstance(account).speechToTextAllowed();
    }

    /** user 11-14: the dictation features (dictation, the voice transcript, live captions) are offered — the server has
     *  models and a language pack is here or may download by itself (auto-download on for this network). The speech
     *  settings stay with {@link #isSupported} (a language can be downloaded there by hand). */
    public static boolean isUsable() {
        return isSupported() && (anyDownloaded() || DictationModels.canAutoDownload());
    }

    /** On-device transcription decodes a voice message whole into 16 kHz float samples (and the library copies them):
     *  a message whose samples would take this much or more (about 82 minutes) isn't transcribed on the device. */
    public static final long LOCAL_TRANSCRIPTION_MAX_BYTES = 300L * 1024 * 1024;

    /** A message of {@code durationSeconds} is short enough for {@link #LOCAL_TRANSCRIPTION_MAX_BYTES}. */
    public static boolean fitsLocalTranscription(double durationSeconds) {
        return durationSeconds * 16000 * 4 < LOCAL_TRANSCRIPTION_MAX_BYTES;
    }

    /** On-device transcription of voice messages. */
    public static boolean isLocalTranscriptionAvailable(int account) {
        return isAllowed(account) && DictationModels.hasModels();
    }

    /** Premium picks (default off: the server transcribes); without Premium it's always on the device (Cloud-based is
     *  Premium's), so buying or losing Premium switches to the other's. */
    public static boolean isLocalTranscription(int account) {
        if (!org.telegram.messenger.UserConfig.getInstance(account).isPremium()) return true;
        return WhisperHelper.useLocal(account);
    }

    public static void setLocalTranscription(int account, boolean on) {
        if (!org.telegram.messenger.UserConfig.getInstance(account).isPremium()) return;
        prefs().edit().putBoolean("asr_local_premium", on).apply();
    }

    /** Without Auto-Detect: the language is one dictation picks from (picked by hand — its model downloading if it
     *  isn't there yet —, or, none picked, a downloaded one). */
    public static boolean isLanguageEnabled(String lang) {
        final String set = prefs().getString("asr_langs", null);
        return set == null ? isLanguageUserDownloaded(lang) : ("," + set + ",").contains("," + lang + ",");
    }

    /** Without Auto-Detect and with exactly one language picked: that language (nothing to detect); else null. */
    public static String singleLanguage() {
        if (isAutoDetect()) return null;
        String one = null;
        for (String l : languages()) {
            if (!isLanguageEnabled(l)) continue;
            if (one != null) return null;
            one = l;
        }
        return one;
    }

    /** tinylid picks a dictation's language: with Auto-Detect, or among the languages picked when there are several of
     *  them (as on iOS: one of them at a time, not all decoded together). */
    public static boolean isLidPicking() {
        if (isAutoDetect()) return true;
        int n = 0;
        for (String l : languages()) {
            if (isLanguageEnabled(l) && ++n > 1) return true;
        }
        return false;
    }

    /** Leaves Auto-Detect for {@code lang} alone (the others can be added by hand then). */
    public static void selectLanguage(String lang) {
        prefs().edit().putBoolean("asr_auto", false).putString("asr_langs", lang).apply();
    }

    public static void setLanguageEnabled(String lang, boolean on) {
        final StringBuilder b = new StringBuilder();
        for (String l : languages()) {
            if (l.equals(lang) ? on : isLanguageEnabled(l)) {
                if (b.length() > 0) b.append(',');
                b.append(l);
            }
        }
        // user 11-14: the last language unticked → Auto-Detect again (never no language at all)
        final android.content.SharedPreferences.Editor e = prefs().edit().putString("asr_langs", b.toString());
        if (b.length() == 0) e.putBoolean("asr_auto", true);
        e.apply();
    }

    // ---------------------------------------------------------------- state for the settings

    /** {@code r} on the main thread whenever a download progresses or a model's state changes. */
    public static void addListener(Runnable r) {
        listeners.add(r);
    }

    public static void removeListener(Runnable r) {
        listeners.remove(r);
    }

    static void notifyChanged() {
        changed();
    }

    private static void changed() {
        AndroidUtilities.runOnUIThread(() -> {
            for (Runnable r : new ArrayList<>(listeners)) r.run();
        });
    }

    /** The model a language row belongs to. */
    public static Model modelOf(String lang) {
        Model best = null; // the one with the most / most concrete variants of it; the first of equals
        for (Model m : models()) {
            if (m.has(lang) && (best == null || quality(m, lang) > quality(best, lang))) best = m;
        }
        return best;
    }

    private static File dir() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "tinyasr");
    }

    /** Silero VAD's file, there once a speech model was downloaded (tinylid hears a file's speech with it too). */
    static File vadFile() {
        return new File(dir(), VAD_FILE);
    }

    public static boolean isDownloaded(Model m) {
        return m != null && new File(dir(), m.file()).exists() && new File(dir(), VAD_FILE).exists();
    }

    public static boolean isDownloading(Model m) {
        return m != null && m.downloading;
    }

    /** 0..1 while downloading. */
    public static float progress(Model m) {
        return m == null ? 0 : m.progress;
    }

    /** A language some downloaded model knows (English is in all, Russian in two). */
    public static boolean isLanguageDownloaded(String lang) {
        for (Model m : models()) {
            if (m.has(lang) && isDownloaded(m)) return true;
        }
        return false;
    }

    /** A language the user explicitly downloaded or selected (and whose model is on the device). */
    public static boolean isLanguageUserDownloaded(String lang) {
        return lang != null && isLanguageDownloaded(lang) && prefs().getBoolean("tinyasr_user_lang_" + lang, false);
    }

    /** Remembers that the user downloaded or selected {@code lang}. */
    public static void markLanguageDownloaded(String lang) {
        if (lang == null) return;
        prefs().edit().putBoolean("tinyasr_user_lang_" + lang, true).apply();
    }

    /** A model with the language is downloading; its progress (the furthest of them) in {@link #languageProgress}. */
    public static boolean isLanguageDownloading(String lang) {
        for (Model m : models()) {
            if (m.has(lang) && isDownloading(m)) return true;
        }
        return false;
    }

    /** A model with {@code lang} is downloading because the user requested {@code lang} specifically. */
    public static boolean isLanguageUserDownloading(String lang) {
        if (lang == null) return false;
        for (Model m : models()) {
            if (m.has(lang) && isDownloading(m)) {
                synchronized (m.requestedLangs) {
                    if (m.requestedLangs.contains(lang)) return true;
                }
            }
        }
        return false;
    }

    public static float languageProgress(String lang) {
        float p = 0;
        for (Model m : models()) {
            if (m.has(lang) && isDownloading(m)) p = Math.max(p, m.progress);
        }
        return p;
    }

    public static float userLanguageProgress(String lang) {
        if (lang == null) return 0;
        float p = 0;
        for (Model m : models()) {
            if (m.has(lang) && isDownloading(m)) {
                synchronized (m.requestedLangs) {
                    if (m.requestedLangs.contains(lang)) p = Math.max(p, m.progress);
                }
            }
        }
        return p;
    }

    public static boolean anyDownloaded() {
        for (Model m : models()) {
            if (isDownloaded(m)) return true;
        }
        return false;
    }

    public static boolean anyManualDownloaded() {
        for (Model m : models()) {
            if (isDownloaded(m) && isManual(m)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- missing files being downloaded

    /** Files (a model, the VAD, tinylid) downloading that weren't there yet: name → {read, total} bytes. */
    private static final java.util.concurrent.ConcurrentHashMap<String, long[]> missing = new java.util.concurrent.ConcurrentHashMap<>();

    static void missingStart(String file, long expected) {
        missing.putIfAbsent(file, new long[] {0, expected});
        changed();
    }

    static void missingProgress(String file, long read, long total) {
        final long[] t = missing.get(file);
        if (t == null) return;
        t[0] = read;
        if (total > 0) t[1] = total;
    }

    static void missingEnd(String file) {
        if (missing.remove(file) != null) changed();
    }

    /** {read, total} of all missing files downloading now (a dictation waits for them); false: none. */
    public static boolean missingProgress(long[] out) {
        long read = 0, total = 0;
        for (long[] t : missing.values()) {
            read += t[0];
            total += Math.max(t[0], t[1]);
        }
        out[0] = read;
        out[1] = total;
        return !missing.isEmpty();
    }

    /** From the settings: download {@code m} now (along with Silero VAD and tinylid). */
    public static void download(Model m) {
        download(m, (String) null);
    }

    /** From the settings or language menu: download {@code m} for {@code lang} (tracking {@code lang} as user-downloaded). */
    public static void download(Model m, String lang) {
        if (m == null) return;
        if (isDownloaded(m)) {
            if (lang != null) {
                markLanguageDownloaded(lang);
                changed();
            }
            return;
        }
        prefs().edit().putBoolean("tinyasr_manual_" + m.name, true).apply();
        if (lang != null) {
            synchronized (m.requestedLangs) {
                m.requestedLangs.add(lang);
            }
            if (m.downloading) {
                changed();
                return;
            }
        }
        download(m, false);
        DictationLid.ensureManual(ApplicationLoader.applicationContext);
    }

    /** {@code m} was asked for by hand (Download in the settings, a language picked in a dictation's menu), not downloaded
     *  by itself (a keyboard's language, tinylid's verdict on a voice message or in a call): only such a model gives a
     *  dictation's Auto-Detect languages beyond the keyboard's; one that came by itself serves voice messages and
     *  captions. One downloaded before this was remembered counts as come by itself. */
    public static boolean isManual(Model m) {
        return m != null && prefs().getBoolean("tinyasr_manual_" + m.name, false);
    }

    /** A downloaded model (or the VAD it runs with) has a newer file on the server, not downloaded by itself (off Wi-Fi
     *  / auto-download): the settings show Update for it. */
    public static boolean hasUpdate(Model m) {
        if (m == null || !isDownloaded(m)) return false;
        final ArrayList<TLGen_TranscriptionModel> list = DictationModels.cachedList();
        return DictationModels.hasUpdate(DictationModels.find(list, m.tags), new File(dir(), m.file()))
            || DictationModels.hasUpdate(DictationModels.find(list, DictationModels.VAD), new File(dir(), VAD_FILE))
            || isParagraphs() && DictationModels.hasUpdate(DictationModels.find(list, DictationModels.PAR), new File(dir(), PAR_FILE));
    }

    /** From the settings: the newer files of {@code m} now, on any network (the old ones serve until replaced). */
    public static void update(Model m) {
        if (m == null || !isDownloaded(m)) return;
        download(m, true);
        DictationLid.ensureManual(ApplicationLoader.applicationContext);
    }

    /** A downloaded model with the language has an update (see {@link #hasUpdate}); null: none. */
    public static Model updatableModel(String lang) {
        for (Model m : models()) {
            if (m.has(lang) && hasUpdate(m)) return m;
        }
        return null;
    }

    /** Removes the downloaded files (models in use are freed once nothing runs on them). */
    public static void deleteAll() {
        for (Model m : models()) {
            synchronized (m) {
                if (m.handle != 0) {
                    if (m.users > 0) {
                        m.retired.add(m.handle);
                    } else {
                        nativeFree(m.handle);
                    }
                    m.handle = 0;
                }
                retireParagraphs(m);
                m.loadStarted = false;
            }
            synchronized (m.requestedLangs) {
                m.requestedLangs.clear();
            }
        }
        final File[] files = dir().listFiles();
        if (files != null) {
            for (File f : files) f.delete();
        }
        DictationLid.delete(ApplicationLoader.applicationContext);
        final SharedPreferences.Editor e = prefs().edit();
        for (String key : prefs().getAll().keySet()) {
            if (key.startsWith("tinyasr_etag_") || key.startsWith("tinyasr_checked_") || key.startsWith("tinyasr_manual_") || key.startsWith("tinyasr_user_lang_")) e.remove(key);
        }
        e.apply();
        DictationModels.forgetAll();
        rebuildModels(); // the ones only the files kept go
        FileLog.d("Dictation: tinyasr: models, VAD, tinypar and tinylid deleted");
        changed();
    }

    // ---------------------------------------------------------------- routing

    /**
     * The model and languages (most likely first, comma-separated: "ru,uk") a recognition uses.
     */
    public static final class Route {
        public final Model model;
        public final String langs;
        final List<String> candidates; // the dictation's / chat's languages (app, keyboard…): tinylid may move to these

        Route(Model model, String langs, List<String> candidates) {
            this.model = model;
            this.langs = langs;
            this.candidates = candidates;
        }

        public String first() {
            final int i = langs.indexOf(',');
            return i < 0 ? langs : langs.substring(0, i);
        }

        @Override
        public String toString() {
            return model.name + ":" + langs;
        }

        /** What is recognized: the model and its codes for the languages, with the variants picked in the settings (an
         *  Uzbek in Cyrillic, a Chinese in Traditional): text made of it is of another variant once this changes. */
        public String recognized() {
            return model.name + ":" + model.codes(langs);
        }
    }

    private static boolean supported(String lang) {
        return modelOf(lang) != null;
    }

    /**
     * Dictation: with Auto-Detect, the candidates' languages (app, keyboard, device…) of the model of the first one tinyasr
     * knows; without it, the languages switched on in the settings. Null: the server's model list isn't known yet.
     */
    public static Route route(List<String> candidates) {
        final ArrayList<String> cand = new ArrayList<>();
        if (candidates != null) {
            for (String c : candidates) {
                final String l = Locale.forLanguageTag(c).getLanguage();
                if (!TextUtils.isEmpty(l) && !cand.contains(l)) cand.add(l);
            }
        }
        if (!isAutoDetect()) {
            final ArrayList<String> enabled = new ArrayList<>();
            for (String l : languages()) {
                if (isLanguageEnabled(l)) enabled.add(l);
            }
            if (!enabled.isEmpty()) {
                String first = enabled.get(0);
                for (String c : cand) {
                    if (enabled.contains(c)) {
                        first = c;
                        break;
                    }
                }
                return route(first, enabled, cand);
            }
        }
        for (String c : cand) {
            if (supported(c)) return route(c, cand, cand);
        }
        final Model[] all = models();
        if (all.length == 0) {
            DictationModels.refresh(); // none known yet: maybe next time
            return null;
        }
        Model m = null;
        for (Model d : all) {
            if (isDownloaded(d) && isManual(d)) { // one asked for by hand before one that came by itself
                m = d;
                break;
            }
        }
        for (Model d : all) {
            if (m == null && isDownloaded(d)) m = d;
        }
        if (m == null) m = all[0];
        return new Route(m, TextUtils.join(",", m.langs), cand);
    }

    /** {@code first}'s model (for a language in several, e.g. English: the one sharing the most of {@code others}, a
     *  downloaded one before another), in {@code first} and those of {@code others} it knows. */
    private static Route route(String first, List<String> others, List<String> candidates) {
        Model m = modelOf(first);
        if (m != null) {
            int best = -1;
            for (Model c : models()) {
                if (!c.has(first)) continue;
                int score = quality(c, first) * 1000 + (isDownloaded(c) ? 1 : 0); // [ASR-VARIANTS] more variants first
                for (String o : others) {
                    if (!first.equals(o) && c.has(o)) score += 10;
                }
                if (score > best) {
                    best = score;
                    m = c;
                }
            }
        }
        final StringBuilder b = new StringBuilder(first);
        for (String o : others) {
            if (!o.equals(first) && m.has(o)) b.append(',').append(o);
        }
        return new Route(m, b.toString(), candidates);
    }

    /**
     * The model tinylid's language {@code lang} would be recognized with, from {@code base} on: {@code base}'s if it has it,
     * else a downloaded one with it (Auto-Detect uses any downloaded language, not only the candidates), else — for one of
     * the candidates (app, keyboard…), or with {@code fetch} (tinylid is sure of it; never in a dictation: there only the
     * keyboard's languages and the models already downloaded) — the one to download. Null: no model, or one that isn't
     * downloaded for a language nobody asked for, or one {@link #allowed} rules out.
     * A dictation (not {@code file}, no {@code fetch}) takes a downloaded model only if it was downloaded by hand (see
     * isManual), or for a candidate, or for a language switched on in the settings: one that came by itself (for a
     * voice message, a call's captions) doesn't add its languages to the user's own speech.
     */
    private static Model modelFor(String lang, Route base, boolean file, boolean fetch) {
        lang = base(lang); // tinylid's "ku-Sorani": Kurdish's model
        if (!file && !isAutoDetect() && !isLanguageEnabled(lang)) return null; // languages picked: only those
        final List<String> cand = file ? null : base.candidates; // a voice message: not the keyboard's, no sibling rule
        if (base.model.has(lang) && allowed(lang, base.model, cand)) return base.model;
        final boolean dictation = !file && !fetch;
        final boolean asked = !dictation || cand != null && cand.contains(lang) || !isAutoDetect() && isLanguageEnabled(lang);
        for (Model c : models()) {
            if (c.has(lang) && isDownloaded(c) && (asked || isManual(c)) && allowed(lang, c, cand)) return c;
        }
        final Model m = modelOf(lang);
        if (m == null) return null;
        if (base.candidates != null && base.candidates.contains(lang)) return m;
        return fetch && allowed(lang, m, cand) ? m : null;
    }

    /**
     * [ASR-LANG-SIBLING] {@code lang} of {@code m} may be recognized: not a language the candidates (keyboard…) don't have
     * while they have another non-English one of the same model — en, ru keyboard + en-ru-uk: no uk (it's only there
     * because ru is); en-fa: fa is fine. Chosen by hand in the settings (Auto-Detect off): always.
     */
    private static boolean allowed(String lang, Model m, List<String> candidates) {
        if (candidates == null || "en".equals(lang) || candidates.contains(lang)) return true;
        if (!isAutoDetect() && isLanguageEnabled(lang)) return true;
        for (String c : candidates) {
            if (!"en".equals(c) && m.has(c)) return false;
        }
        return true;
    }

    /** A dictation, tinylid's sure language {@code lang}: its route from {@code base} on (see modelFor) — a candidate's
     *  model or a downloaded one, never one to download for a language the keyboard doesn't have — or null to stay. */
    public static Route routeFor(String lang, Route base) {
        final Model m = modelFor(lang, base, false, false);
        return m == null ? null : new Route(m, lang, base.candidates);
    }

    /** Call captions (someone else's speech), tinylid's sure language {@code lang}: as {@link #routeFor}, but a model
     *  that isn't downloaded may be (whenReady: with auto-download on). */
    public static Route routeForCaptions(String lang, Route base) {
        return routeFor(lang, base, false);
    }

    /** All base languages supported by any server model (for tinylid when no model is downloaded yet). */
    public static String allSupportedLidLanguages() {
        final String[] all = languages();
        return all.length == 0 ? null : TextUtils.join(",", all);
    }

    /**
     * The languages tinylid picks among in a dictation on {@code base} (for DictationLid.predict): the candidates (app,
     * keyboard…) and those of {@code lidLangs} with a route from here (see modelFor): the route's model's and the
     * downloaded models' — not a language whose model would have to be downloaded. The rest gives its probability to
     * its closest one of these (uk heard on an en, ru keyboard: ru), else to "other". Languages picked in the settings
     * (several, no Auto-Detect): those only, not the keyboard's.
     */
    public static String lidLanguages(String[] lidLangs, Route base) {
        final java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (base.candidates != null && isAutoDetect()) out.addAll(base.candidates);
        if (lidLangs != null) {
            for (String l : lidLangs) {
                if (!out.contains(l) && modelFor(l, base, false, false) != null) out.add(l);
            }
        }
        return TextUtils.join(",", out);
    }

    private static Route routeFor(String lang, Route base, boolean file) {
        final Model m = modelFor(lang, base, file, true);
        return m == null ? null : new Route(m, lang, base.candidates);
    }

    /**
     * tinylid not sure (a short phrase): the languages tinyasr can take (see modelFor) that it gives at least 10%, in the
     * model holding most of their probability, plus {@code base}'s first language if that model has it. tinyasr decodes in
     * each and keeps the surest. Languages picked in the settings (several, no Auto-Detect): the likeliest one only.
     */
    public static Route routeAmong(String[] lidLangs, float[] probs, Route base) {
        final Route r = routeAmong(lidLangs, probs, base, false);
        // languages picked: tinyasr in the likeliest one only (several decoded together lose to each other: ru → uk)
        return r != null && !isAutoDetect() && r.langs.indexOf(',') >= 0 ? new Route(r.model, r.first(), r.candidates) : r;
    }

    private static Route routeAmong(String[] lidLangs, float[] probs, Route base, boolean file) {
        if (lidLangs == null || probs == null || lidLangs.length != probs.length) return null;
        final Model[] all = models();
        if (all.length == 0) return null;
        final Model[] models = new Model[probs.length];
        final float[] mass = new float[all.length];
        for (int i = 0; i < probs.length; i++) {
            if (probs[i] < .1f || (models[i] = modelFor(lidLangs[i], base, file, false)) == null) continue;
            for (int k = 0; k < all.length; k++) {
                if (all[k] == models[i]) mass[k] += probs[i];
            }
        }
        int best = 0;
        for (int k = 1; k < all.length; k++) if (mass[k] > mass[best]) best = k;
        if (mass[best] == 0) return null;
        final Model m = all[best];
        final StringBuilder b = new StringBuilder();
        final Integer[] order = new Integer[probs.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> Float.compare(probs[y], probs[x]));
        for (int i : order) {
            if (probs[i] < .1f || models[i] != m) continue;
            if (b.length() > 0) b.append(',');
            b.append(lidLangs[i]);
        }
        final String current = base.first();
        if (m.has(current) && !hasBase(b.toString(), current)) b.append(',').append(current);
        return new Route(m, b.toString(), base.candidates);
    }

    /** {@code langs} (comma-separated) has {@code lang}'s base language, as itself or a variant ("ku-Sorani" has "ku"). */
    private static boolean hasBase(String langs, String lang) {
        final String b = base(lang);
        for (String l : langs.split(",")) {
            if (base(l).equals(b)) return true;
        }
        return false;
    }

    /** {@code m} is loaded: a recognition can start on it at once. */
    public static boolean isLoaded(Model m) {
        return m != null && m.handle != 0;
    }

    // ---------------------------------------------------------------- download + load

    /** A voice recording starts: have the route's model (download / update check) and load it. */
    public static void ensure(Route route) {
        if (route == null) return;
        final Model m = route.model;
        final boolean due = System.currentTimeMillis() - prefs().getLong("tinyasr_checked_" + m.name, 0) > UPDATE_CHECK_PERIOD;
        final boolean have = isDownloaded(m);
        if (have) preload(m);
        if (!have && !DictationModels.canAutoDownload()) return; // auto-download off: only a download asked for
        if (!have || due) {
            download(m, false);
        } else if (isParagraphs() && !new File(dir(), PAR_FILE).exists() && DictationModels.canAutoDownload()) {
            downloadPara(false); // tinypar came to the server after the model
        }
    }

    /** {@code ready} once {@code m} is loaded (at once if it is), downloading it first when it is missing. */
    public static void whenReady(Model m, Ready ready) {
        whenReady(m, false, ready);
    }

    /** {@link #whenReady}; {@code force}: the user asked for it — a missing model downloads on any network. */
    public static void whenReady(Model m, boolean force, Ready ready) {
        if (m.handle != 0) {
            ready.done(true);
            return;
        }
        if (!isDownloaded(m) && !force && !DictationModels.canAutoDownload()) { // auto-download off: not by itself
            ready.done(false);
            return;
        }
        m.waiting.add(ready);
        if (isDownloaded(m)) {
            preload(m);
        } else {
            download(m, false);
        }
    }

    private static void notifyReady(Model m, boolean ok) {
        AndroidUtilities.runOnUIThread(() -> {
            if (ok != (m.handle != 0)) return; // a later load / download decides
            final ArrayList<Ready> list = new ArrayList<>(m.waiting);
            m.waiting.clear();
            for (Ready r : list) r.done(ok);
        });
    }

    private static void preload(Model m) {
        if (m.loadStarted) return;
        m.loadStarted = true;
        executor.execute(() -> load(m));
    }

    /** On the executor: (re)loads {@code m}; a newer file replaces the one in use (freed once nothing runs on it). */
    private static void load(Model m) {
        final long t0 = SystemClock.elapsedRealtime();
        final File asr = new File(dir(), m.file()), vad = new File(dir(), VAD_FILE);
        try {
            final long h = nativeLoad(asr.getAbsolutePath(), vad.getAbsolutePath(), null);
            if (h == 0) {
                FileLog.e("Dictation: tinyasr: " + m.name + " rejected (" + asr.length() + " + " + vad.length() + " bytes)");
                // corrupt or from an incompatible version: downloaded again next time
                asr.delete();
                DictationModels.forget(asr);
                prefs().edit().remove("tinyasr_checked_" + m.name).apply();
                m.loadStarted = false;
                if (m.handle == 0) notifyReady(m, false);
                changed();
                return;
            }
            final String[] fileTags = nativeLangs(h);
            if (fileTags != null && fileTags.length > 0) m.fileTags = fileTags; // the file's own codes win
            synchronized (m) {
                final long old = m.handle;
                m.handle = h;
                if (old != 0) {
                    if (m.users > 0) {
                        m.retired.add(old);
                    } else {
                        nativeFree(old);
                    }
                }
                retireParagraphs(m); // from the old files: the next transcription loads the new ones
            }
            FileLog.d("Dictation: tinyasr: " + m.name + " loaded in " + (SystemClock.elapsedRealtime() - t0) + " ms");
            notifyReady(m, true);
        } catch (Throwable e) {
            FileLog.e("Dictation: tinyasr: load failed", e); // no native part on this build
            m.loadStarted = false;
            notifyReady(m, false);
        }
    }

    /** Downloads the model and the VAD (or only checks the server's list for newer ones), then loads new ones.
     *  {@code update}: newer files replace the ones there on any network (asked for from the settings). */
    private static void download(Model m, boolean update) {
        if (m.downloading) return;
        m.downloading = true;
        m.progress = 0;
        if (!new File(dir(), VAD_FILE).exists()) missingStart(VAD_FILE, DictationModels.size(DictationModels.VAD) > 0 ? DictationModels.size(DictationModels.VAD) : VAD_BYTES);
        if (!new File(dir(), m.file()).exists()) missingStart(m.file(), m.bytes);
        changed();
        downloadPara(update); // beside, not waited for: only voice messages and dictation use it
        downloader.execute(() -> {
            boolean ok = true, changed = false;
            dir().mkdirs();
            final ArrayList<TLGen_TranscriptionModel> list = DictationModels.list();
            // user 11-14: the VAD and the model at the same time (one after the other, the small VAD alone took ~2.3 s —
            // mostly the server's first-reply wait); model downloads stay one at a time, so the VAD is never fetched twice
            final java.util.concurrent.Future<Integer> vadF = vadDownloader.submit(() -> downloadFile(VAD_FILE, DictationModels.find(list, DictationModels.VAD), null, update));
            final int rm = downloadFile(m.file(), DictationModels.find(list, m.tags), m, update);
            int rv;
            try {
                rv = vadF.get();
            } catch (Exception e) {
                rv = -1;
            }
            for (int r : new int[] {rv, rm}) {
                if (r < 0) ok = false;
                if (r > 0) changed = true;
            }
            m.downloading = false;
            if (ok) prefs().edit().putLong("tinyasr_checked_" + m.name, System.currentTimeMillis()).apply();
            final boolean nowDownloaded = isDownloaded(m);
            synchronized (m.requestedLangs) {
                if (nowDownloaded) {
                    for (String l : m.requestedLangs) markLanguageDownloaded(l);
                }
                m.requestedLangs.clear();
            }
            if (nowDownloaded && (changed || m.handle == 0)) {
                m.loadStarted = true;
                executor.execute(() -> load(m));
            } else if (!nowDownloaded) {
                notifyReady(m, false);
            }
            changed();
        });
    }

    /** @return 1 downloaded, 0 up to date, -1 failed. A model's progress goes to {@code m}. */
    private static int downloadFile(String file, TLGen_TranscriptionModel entry, Model m, boolean update) {
        final File f = new File(dir(), file);
        if (entry == null && !f.exists()) FileLog.d("Dictation: tinyasr: " + file + " isn't on the server");
        final long[] lastNotify = {0};
        try {
            return DictationModels.download(entry, f, update, (read, total) -> {
                missingProgress(file, read, total);
                if (total <= 0) return;
                if (m != null) m.progress = Math.min(1f, read / (float) total);
                final long now = SystemClock.elapsedRealtime();
                if (now - lastNotify[0] > 100) {
                    lastNotify[0] = now;
                    changed();
                }
            });
        } finally {
            missingEnd(file);
        }
    }

    /** tinypar's file (on {@link #vadDownloader}: never fetched twice at once), when paragraphs are on and the server has
     *  it; a new one replaces the copies loaded with the old. {@code update}: a newer file replaces it on any network. */
    private static void downloadPara(boolean update) {
        if (!isParagraphs()) return;
        vadDownloader.execute(() -> {
            if (!isParagraphs()) return;
            final TLGen_TranscriptionModel entry = DictationModels.find(DictationModels.list(), DictationModels.PAR);
            if (entry == null) return; // not on the server (an older tinyasr's list): no paragraphs
            dir().mkdirs();
            if (DictationModels.download(entry, new File(dir(), PAR_FILE), update, null) > 0) dropParagraphs();
        });
    }

    /** The copies with tinypar go (freed once no transcription runs on them): paragraphs turned off, or a new tinypar. */
    private static void dropParagraphs() {
        for (Model m : models()) {
            synchronized (m) {
                retireParagraphs(m);
            }
        }
    }

    /** Under {@code m}'s lock. */
    private static void retireParagraphs(Model m) {
        if (m.paraHandle != 0) {
            if (m.users > 0) {
                m.retired.add(m.paraHandle);
            } else {
                nativeFree(m.paraHandle);
            }
            m.paraHandle = 0;
        }
        m.paraFailed = false;
    }

    /**
     * A voice message's transcription or a dictation: the copy of {@code m} with tinypar (loaded on this thread the first time, then kept
     * beside the plain one), when paragraphs are on and tinypar is here; else, or when it can't load, the plain one
     * ({@link #acquire}). The plain one must be loaded (whenReady): its files are known good then. Released with
     * {@link #release}.
     */
    private static long acquireParagraphs(Model m) {
        if (!isParagraphs() || !new File(dir(), PAR_FILE).exists()) return acquire(m);
        synchronized (m.paraLoading) { // one load at a time; the plain handle stays free to take meanwhile
            boolean load;
            synchronized (m) {
                load = m.paraHandle == 0 && !m.paraFailed && m.handle != 0;
            }
            if (load) {
                final long t0 = SystemClock.elapsedRealtime();
                long h = 0;
                try {
                    h = nativeLoad(new File(dir(), m.file()).getAbsolutePath(), new File(dir(), VAD_FILE).getAbsolutePath(), new File(dir(), PAR_FILE).getAbsolutePath());
                } catch (Throwable e) {
                    FileLog.e("Dictation: tinyasr: load with tinypar failed", e);
                }
                synchronized (m) {
                    if (h == 0) {
                        m.paraFailed = true;
                        FileLog.e("Dictation: tinyasr: " + m.name + " with tinypar rejected: no paragraphs");
                    } else if (m.paraHandle == 0 && m.handle != 0 && isParagraphs()) {
                        m.paraHandle = h;
                        FileLog.d("Dictation: tinyasr: " + m.name + " with tinypar loaded in " + (SystemClock.elapsedRealtime() - t0) + " ms");
                    } else {
                        nativeFree(h); // deleted or turned off meanwhile
                    }
                }
            }
            synchronized (m) {
                if (m.paraHandle != 0) {
                    m.users++;
                    return m.paraHandle;
                }
            }
        }
        return acquire(m);
    }

    private static long acquire(Model m) {
        synchronized (m) {
            if (m.handle != 0) m.users++;
            return m.handle;
        }
    }

    /** A handle {@link #acquireParagraphs} gave (0: none), released. */
    private static void release(Model m, long handle) {
        if (handle != 0) release(m);
    }

    private static void release(Model m) {
        synchronized (m) {
            if (--m.users > 0) return;
            for (long h : m.retired) nativeFree(h);
            m.retired.clear();
        }
    }

    // ---------------------------------------------------------------- live session

    /** One dictation: the captured audio from a point on, live, through a tinyasr session on its own thread. */
    public static final class Session {

        public interface Listener {
            /** On the main thread: the final text so far, and the words after it that may still change; {@code join}: they
             *  go on without a space (a Khmer syllable inside a word). [DICT-DRAFT] {@code openLen}: the first chars of
             *  {@code partial} the full-context (second) pass already gave — only the rest is the streaming pass's. */
            void onText(String committed, String partial, boolean join, int openLen);
        }

        public static final class Snapshot {
            public final String text;
            public final int[] timings;
            public final int pos;

            Snapshot(String text, int[] timings, int pos) {
                this.text = text;
                this.timings = timings;
                this.pos = pos;
            }
        }

        private static final int BYTES_PER_MS = DictationAudio.SAMPLE_RATE * 2 / 1000;
        private static final int MAX_PUSH = 320 * BYTES_PER_MS; // a replay goes in pieces, so the text keeps coming

        private final DictationAudio audio;
        private final Model model;
        private final String langs;
        private final Listener listener;
        private final StringBuilder committed = new StringBuilder();
        // [VOICE-FIELD] the committed words' timings (4 ints a word, see appendWords), for the voice field's trim
        private final ArrayList<Integer> commitTimes = new ArrayList<>();
        private volatile int[] uiTimes;
        private Snapshot uiSnapshot;
        private int timeOffsetMs;
        private int restoredLen, restoredTimes; // the restored text's chars / timings: before what this session's tinyasr heard
        private String partial = "";
        private int partialOpen; // [DICT-DRAFT] chars of partial from the second pass
        private boolean partialJoin;
        private volatile boolean stopping, cancelled;
        private volatile int readPos = -1; // [VOICE-FIELD] bytes of the audio pushed so far
        private volatile String heardLanguage; // the engine's own language switches (among the route's languages)
        private Runnable finished;

        public Session(DictationAudio audio, Route route, Listener listener) {
            this(audio, route, null, listener);
        }

        public Session(DictationAudio audio, Route route, Snapshot restore, Listener listener) {
            this.audio = audio;
            this.model = route.model;
            this.langs = route.langs;
            this.listener = listener;
            if (restore != null && !TextUtils.isEmpty(restore.text)) {
                committed.append(restore.text);
                if (restore.timings != null) {
                    for (int t : restore.timings) commitTimes.add(t);
                }
                uiTimes = restore.timings;
                uiSnapshot = restore;
                readPos = restore.pos;
            }
            restoredLen = committed.length();
            restoredTimes = commitTimes.size();
        }

        public Snapshot snapshot() {
            return uiSnapshot;
        }

        private Context biasingContext;

        public void setContext(Context context) {
            this.biasingContext = context;
        }

        public void start(int from) {
            new Thread(() -> run(from), "DictationAsr").start();
        }

        /** No more audio after what is captured now: the rest is recognized, the text frozen, then {@code done} (main thread). */
        public void finish(Runnable done) {
            finished = done;
            stopping = true;
        }

        public void cancel() {
            cancelled = true;
        }

        /** [VOICE-FIELD] how far into the audio this session has read (bytes of 16 kHz PCM16), or -1 before it starts */
        public int position() {
            return readPos;
        }

        /** the language the engine says it's hearing now (it switches among the route's languages by itself), or null */
        public String heardLanguage() {
            return heardLanguage;
        }

        /** [VOICE-FIELD] the committed words' timings as of the last text delivered (main thread), or null */
        public int[] committedTimings() {
            return uiTimes;
        }

        private void run(int from) {
            timeOffsetMs = from / BYTES_PER_MS;
            if (committed.length() > 0) post(null);
            // with paragraphs on: the copy of the model with tinypar (the first time loaded here, the audio waiting for it)
            final long m = acquireParagraphs(model);
            if (m == 0) {
                post(finished);
                return;
            }
            pinToFastCores();
            if (audio.isStopped()) {
                // the capture is over (a replay in another language after the stop): the full-context pass alone, no stream
                runFile(m, from);
                return;
            }
            final String codes = model.codes(langs); // the file's own codes: "uz" → the variant picked ("uz-Cyrl")
            final String start = codes.split(",")[0];
            final long s = nativeSessionNew(m, codes, start, beam(), !isHighPerformance());
            if (s != 0 && biasingContext != null && !biasingContext.isEmpty()) {
                nativeSessionSetContext(s, biasingContext.title, biasingContext.description, biasingContext.caption, 0f);
            }
            FileLog.d("Dictation: tinyasr: session " + model.name + " in " + codes + " (from " + start + "), audio from " + (from / BYTES_PER_MS) + " ms");
            int pos = from;
            long busy = 0;
            final long t0 = SystemClock.elapsedRealtime();
            try {
                while (!cancelled) {
                    final boolean stop = stopping; // read before the size: all audio captured until the stop goes in
                    final int size = audio.size();
                    if (size - pos >= 2) {
                        final int n = Math.min(MAX_PUSH, (size - pos) & ~1);
                        final byte[] pcm = audio.copy(pos, pos + n);
                        final long p0 = SystemClock.elapsedRealtime();
                        final String events = nativeSessionPush(s, pcm, 0, pcm.length);
                        busy += SystemClock.elapsedRealtime() - p0;
                        pos += n;
                        readPos = pos;
                        handle(events);
                        continue;
                    }
                    if (stop) {
                        handle(nativeSessionFinish(s));
                        FileLog.d("Dictation: tinyasr: finished, " + ((pos - from) / BYTES_PER_MS) + " ms of audio, " + busy + " ms busy, "
                            + (SystemClock.elapsedRealtime() - t0) + " ms in all");
                        break;
                    }
                    Thread.sleep(40);
                }
            } catch (InterruptedException ignore) {
            } finally {
                if (cancelled) {
                    FileLog.d("Dictation: tinyasr: cancelled, " + ((pos - from) / BYTES_PER_MS) + " ms of audio, " + busy + " ms busy, "
                        + (SystemClock.elapsedRealtime() - t0) + " ms in all");
                }
                nativeSessionFree(s);
                release(model);
            }
            post(finished);
        }

        private void runFile(long m, int from) {
            final long t0 = SystemClock.elapsedRealtime();
            final byte[] pcm16 = audio.copy(from, audio.size());
            readPos = from + pcm16.length;
            if (pcm16.length < 2) {
                release(model);
                try {
                    while (!stopping && !cancelled) Thread.sleep(10);
                } catch (InterruptedException ignore) {}
                post(finished);
                return;
            }
            final float[] pcm = new float[pcm16.length / 2];
            for (int i = 0; i < pcm.length; i++) pcm[i] = (short) ((pcm16[2 * i] & 0xff) | (pcm16[2 * i + 1] << 8)) / 32768f;
            final long f = nativeFileNew(m, model.codes(langs), beam());
            if (f != 0 && biasingContext != null && !biasingContext.isEmpty()) {
                nativeFileSetContext(f, biasingContext.title, biasingContext.description, biasingContext.caption, 0f);
            }
            try {
                if (f == 0) return;
                for (int off = 0; !cancelled && off < pcm.length; off += FILE_CHUNK_SAMPLES) {
                    final int len = Math.min(FILE_CHUNK_SAMPLES, pcm.length - off);
                    nativeFilePush(f, pcm, off, len);
                    String piece;
                    while (!cancelled && (piece = nativeFileNext(f)) != null) {
                        try {
                            appendWords(committed, new JSONArray(piece), null);
                        } catch (Exception e) {
                            FileLog.e("Dictation: tinyasr: unreadable words (" + (piece != null ? piece.length() : 0) + " chars): " + e.getClass().getSimpleName());
                        }
                        post(null);
                    }
                }
                if (!cancelled) {
                    nativeFileFinish(f);
                    String piece;
                    while (!cancelled && (piece = nativeFileNext(f)) != null) {
                        try {
                            appendWords(committed, new JSONArray(piece), null);
                        } catch (Exception e) {
                            FileLog.e("Dictation: tinyasr: unreadable words (" + (piece != null ? piece.length() : 0) + " chars): " + e.getClass().getSimpleName());
                        }
                        post(null);
                    }
                }
                FileLog.d("Dictation: tinyasr: file pass in " + langs + ", " + (pcm.length / 16) + " ms of audio in " + (SystemClock.elapsedRealtime() - t0) + " ms");
            } finally {
                if (f != 0) nativeFileFree(f);
                release(model);
                try {
                    while (!stopping && !cancelled) Thread.sleep(10); // finish() (the done callback) comes just after start()
                } catch (InterruptedException ignore) {}
                post(finished);
            }
        }

        private void post(Runnable done) {
            final String c = committed.toString(), p = partial;
            final boolean j = partialJoin;
            final int o = partialOpen;
            final int snapPos = Math.max(0, readPos);
            final String snapText = concat(c, p, j);
            final int[] tm = new int[commitTimes.size()];
            for (int k = 0; k < tm.length; k++) tm[k] = commitTimes.get(k);
            AndroidUtilities.runOnUIThread(() -> {
                if (cancelled) return;
                uiTimes = tm;
                if (snapPos > 0 && !snapText.isEmpty()) {
                    uiSnapshot = new Snapshot(snapText, tm, snapPos);
                }
                listener.onText(c, p, j, o);
                if (done != null) done.run();
            });
        }

        private void handle(String json) {
            if (json == null || json.length() <= 2) return;
            boolean changed = false;
            try {
                final JSONArray events = new JSONArray(json);
                for (int i = 0; i < events.length(); i++) {
                    final JSONObject e = events.getJSONObject(i);
                    switch (e.optString("type")) {
                        case "commit":
                            appendWords(committed, e.optJSONArray("words"), commitTimes, timeOffsetMs);
                            changed = true;
                            break;
                        case "partial": {
                            final StringBuilder b = new StringBuilder();
                            partialJoin = firstJoins(e.optJSONArray("open"), e.optJSONArray("tail"));
                            appendWords(b, e.optJSONArray("open"), null);
                            partialOpen = b.length();
                            appendWords(b, e.optJSONArray("tail"), null);
                            partial = b.toString();
                            changed = true;
                            break;
                        }
                        case "replace": {
                            // at finish, with tinypar: all the session's words again, in paragraphs (over 300 chars)
                            committed.setLength(restoredLen);
                            while (commitTimes.size() > restoredTimes) commitTimes.remove(commitTimes.size() - 1);
                            appendWords(committed, e.optJSONArray("words"), commitTimes, timeOffsetMs);
                            changed = true;
                            break;
                        }
                        case "language": {
                            final String lang = e.optString("lang");
                            FileLog.d("Dictation: tinyasr: language → " + lang);
                            if (!TextUtils.isEmpty(lang)) heardLanguage = base(lang); // the file's code → the language
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                FileLog.e("Dictation: tinyasr: unreadable events (" + (json != null ? json.length() : 0) + " chars): " + e.getClass().getSimpleName());
            }
            if (changed) post(null);
        }
    }

    /**
     * Someone else's live speech (call captions): the caller pushes 16 kHz mono PCM16 on its own thread and gets the text
     * back there. Not thread-safe.
     */
    public static final class Stream {

        public interface Listener {
            /** The final text of the current sentence so far, and the words after it that may still change; {@code join}:
             *  they go on without a space (a Khmer syllable inside a word). */
            void onText(String committed, String partial, boolean join);
            /** The current sentence ended (a pause the end-of-turn head is sure about): the next text starts a new one. */
            void onEndOfTurn();
        }

        private final Route route;
        private final Model model;
        private final Listener listener;
        private final StringBuilder committed = new StringBuilder();
        private String partial = "";
        private boolean partialJoin;
        private boolean endPending; // the turn ended while words were still open: ends once they are final
        private long session;

        /** Null when the route's model isn't loaded ({@link #whenReady} first). */
        public static Stream open(Route route, Listener listener) {
            final long m = acquire(route.model);
            if (m == 0) return null;
            final Stream s = new Stream(route, listener);
            final String codes = route.model.codes(route.langs);
            s.session = nativeSessionNew(m, codes, codes.split(",")[0], beam(), !isHighPerformance());
            if (s.session == 0) {
                release(route.model);
                return null;
            }
            return s;
        }

        private Stream(Route route, Listener listener) {
            this.route = route;
            this.model = route.model;
            this.listener = listener;
        }

        public void push(byte[] pcm, int offset, int length) {
            if (session != 0) handle(nativeSessionPush(session, pcm, offset, length));
        }

        public Route route() {
            return route;
        }

        /** Frees the session without recognizing the rest (a replay in another language replaces it). */
        public void discard() {
            if (session == 0) return;
            nativeSessionFree(session);
            session = 0;
            release(model);
        }

        /** Recognizes what was pushed but not yet final, then frees the session. */
        public void close() {
            if (session == 0) return;
            handle(nativeSessionFinish(session));
            nativeSessionFree(session);
            session = 0;
            release(model);
        }

        private void handle(String json) {
            if (json == null || json.length() <= 2) return;
            boolean changed = false, ended = endPending;
            try {
                final JSONArray events = new JSONArray(json);
                for (int i = 0; i < events.length(); i++) {
                    final JSONObject e = events.getJSONObject(i);
                    switch (e.optString("type")) {
                        case "commit":
                            appendWords(committed, e.optJSONArray("words"), null);
                            changed = true;
                            break;
                        case "partial": {
                            final StringBuilder b = new StringBuilder();
                            partialJoin = firstJoins(e.optJSONArray("open"), e.optJSONArray("tail"));
                            appendWords(b, e.optJSONArray("open"), null);
                            appendWords(b, e.optJSONArray("tail"), null);
                            partial = b.toString();
                            changed = true;
                            break;
                        }
                        case "eou":
                            if (e.optDouble("p") > .5) ended = true;
                            break;
                    }
                }
            } catch (Exception e) {
                FileLog.e("Dictation: tinyasr: unreadable events (" + (json != null ? json.length() : 0) + " chars): " + e.getClass().getSimpleName());
            }
            if (changed) listener.onText(committed.toString(), partial, partialJoin);
            endPending = ended && !partial.isEmpty();
            if (ended && partial.isEmpty() && committed.length() > 0) {
                committed.setLength(0);
                listener.onEndOfTurn();
            }
        }
    }

    private static boolean isBreak(String text) {
        return "\n".equals(text) || "\n\n".equals(text);
    }

    /** {@code text} then {@code more}: space-separated, unless {@code join} (see Session.Listener). */
    public static String concat(String text, String more, boolean join) {
        return text.isEmpty() ? more : more.isEmpty() ? text : join ? text + more : text + " " + more;
    }

    /** The first word of {@code a} (else of {@code b}) is written without a space before it (a Khmer syllable). */
    private static boolean firstJoins(JSONArray a, JSONArray b) {
        final JSONArray w = a != null && a.length() > 0 ? a : b;
        final JSONObject first = w != null ? w.optJSONObject(0) : null;
        return first != null && first.optBoolean("join");
    }

    /** Appends the words, space-separated (none before a word with "join": a Khmer syllable); with {@code timings}: char
     *  start, char end, start ms, end ms of each. tinypar's line / paragraph breaks ("\n", "\n\n" words, joined on both
     *  sides) go in as they are, without timings. */
    private static void appendWords(StringBuilder out, JSONArray words, ArrayList<Integer> timings) {
        appendWords(out, words, timings, 0);
    }

    private static void appendWords(StringBuilder out, JSONArray words, ArrayList<Integer> timings, int timeOffsetMs) {
        if (words == null) return;
        for (int i = 0; i < words.length(); i++) {
            final JSONObject w = words.optJSONObject(i);
            final String text = w != null ? w.optString("text") : "";
            if (text.isEmpty()) continue;
            if (isBreak(text)) {
                if (out.length() > 0) out.append(text);
                continue;
            }
            if (out.length() > 0 && !w.optBoolean("join")) out.append(' ');
            if (timings != null) {
                timings.add(out.length());
                timings.add(out.length() + text.length());
                timings.add(timeOffsetMs + Math.round((float) w.optDouble("start") * 1000));
                timings.add(timeOffsetMs + Math.round((float) w.optDouble("end") * 1000));
            }
            out.append(text);
        }
    }

    // ---------------------------------------------------------------- recorded file (voice messages)

    public interface FileListener {
        /** On the main thread: the text so far with its word timings (4 ints a word, see appendWords); null text = failed. */
        void onText(String text, int[] words, boolean done);

        /** On the main thread: failed because the model isn't on the device and can't download by itself (see
         *  {@link #needsManualDownload}). */
        default void onModelMissing() {
            onText(null, null, true);
        }

        /** {@link #onModelMissing} with the detected language code (e.g. "ru"), so settings can highlight its row. */
        default void onModelMissing(String language) {
            onModelMissing();
        }

        /** On the main thread: not transcribed here — tinylid heard a language it doesn't know ("other") or one no
         *  tinyasr model has; in the model's languages the text would be nonsense. */
        default void onUnknownLanguage() {
            onText(null, null, true);
        }

        /** On the main thread: the model {@code language} is recognized with isn't here and is downloading now (with
         *  what it needs beside it: the VAD) — {@code read} / {@code total} bytes; {@code downloading} false: it's no
         *  longer waited for (downloaded and loading, failed, or the transcription cancelled). */
        default void onDownload(String language, boolean downloading, long read, long total) {}
    }

    /** {@code m} can't be had now: not loaded, not on the device, and auto-download is off for this network —
     *  {@link #whenReady} gives up at once; only the speech settings can download it. */
    public static boolean needsManualDownload(Model m) {
        return m != null && m.handle == 0 && !isDownloaded(m) && !DictationModels.canAutoDownload();
    }

    /**
     * A voice message (.ogg, Opus) or a round video message (.mp4) → its text, piece by piece; returns a cancel. tinylid hears the message's first 30 s
     * of speech and picks the language (unsure: the languages it considers likely, tinyasr chooses) — whatever the
     * languages picked in the settings (those are the user's own; a message may be in another, its model downloading);
     * without a verdict (no tinylid here, too little speech), {@code route}. A language tinylid doesn't know, or one no
     * model has, isn't transcribed: {@link FileListener#onUnknownLanguage}.
     */
    /** Raw text context for OOV biasing: tinyasr extracts rare multi-piece words using the model's BPE vocab. */
    public static final class Context {
        public final String title;       // contact name, group name, or channel name (highest priority)
        public final String description; // channel/group description or contact bio
        public final String caption;     // video/media caption

        public Context(String title, String description, String caption) {
            this.title = title;
            this.description = description;
            this.caption = caption;
        }

        public boolean isEmpty() {
            return TextUtils.isEmpty(title) && TextUtils.isEmpty(description) && TextUtils.isEmpty(caption);
        }
    }

    /** Collects chat title (contact/group/channel name), description/bio, and optional message caption (with code
     *  blocks, URLs, emails, phones, and bot commands stripped via {@link TLRPC.MessageEntity}) for context biasing. */
    public static Context contextFor(int account, long dialogId, org.telegram.messenger.MessageObject message) {
        final String caption = message != null && message.messageOwner != null
            ? stripEntities(message.messageOwner.message, message.messageOwner.entities)
            : (message != null && message.caption != null ? message.caption.toString() : null);
        return contextFor(account, dialogId, caption);
    }

    /** Collects chat title (contact/group/channel name), description/bio, and optional media caption for context biasing. */
    public static Context contextFor(int account, long dialogId, CharSequence caption) {
        String title = null;
        String description = null;
        if (dialogId != 0) {
            try {
                final MessagesController mc = MessagesController.getInstance(account);
                if (dialogId > 0) {
                    final TLGen_User user = mc.getUser(dialogId);
                    if (user != null) {
                        final String name = org.telegram.messenger.ContactsController.formatName(user.first_name, user.last_name);
                        final String uname = org.telegram.messenger.UserObject.getPublicUsername(user);
                        title = !TextUtils.isEmpty(uname) ? (TextUtils.isEmpty(name) ? uname : name + " " + uname) : name;
                    }
                    final TLGen_UserFull full = mc.getUserFull(dialogId);
                    if (full != null) description = full.about;
                } else {
                    final long chatId = -dialogId;
                    final TLGen_Chat chat = mc.getChat(chatId);
                    if (chat != null) {
                        final String uname = org.telegram.messenger.ChatObject.getPublicUsername(chat);
                        title = !TextUtils.isEmpty(uname) ? (TextUtils.isEmpty(chat.title) ? uname : chat.title + " " + uname) : chat.title;
                    }
                    final TLGen_ChatFull full = mc.getChatFull(chatId);
                    if (full != null) description = full.about;
                }
            } catch (Throwable ignore) {}
        }
        final String cap = caption != null ? caption.toString() : null;
        final Context ctx = new Context(stripNoise(title), stripNoise(description), stripNoise(cap));
        return ctx.isEmpty() ? null : ctx;
    }

    /** Removes non-speech entities (code blocks, inline code, URLs, emails, phones, bot commands, bank cards). */
    private static String stripEntities(String text, ArrayList<TLRPC.MessageEntity> entities) {
        if (TextUtils.isEmpty(text) || entities == null || entities.isEmpty()) return text;
        final int n = text.length();
        final boolean[] drop = new boolean[n];
        boolean any = false;
        for (int i = 0; i < entities.size(); i++) {
            final TLRPC.MessageEntity e = entities.get(i);
            if (e instanceof TLRPC.TL_messageEntityPre
                || e instanceof TLRPC.TL_messageEntityCode
                || e instanceof TLRPC.TL_messageEntityUrl
                || e instanceof TLRPC.TL_messageEntityEmail
                || e instanceof TLRPC.TL_messageEntityPhone
                || e instanceof TLRPC.TL_messageEntityBotCommand
                || e instanceof TLRPC.TL_messageEntityBankCard) {
                final int a = Math.max(0, Math.min(n, e.offset));
                final int b = Math.max(a, Math.min(n, e.offset + e.length));
                if (b > a) {
                    java.util.Arrays.fill(drop, a, b, true);
                    any = true;
                }
            }
        }
        if (!any) return text;
        final StringBuilder out = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            out.append(drop[i] ? ' ' : text.charAt(i));
        }
        return out.toString();
    }

    private static final java.util.regex.Pattern NOISE_PATTERN = java.util.regex.Pattern.compile(
        "(?is)```.*?```|`[^`]+`|\\b(?:https?://|www\\.|t\\.me/)\\S+|\\S+@\\S+\\.\\S+"
    );

    private static String stripNoise(String text) {
        if (TextUtils.isEmpty(text)) return null;
        final String cleaned = NOISE_PATTERN.matcher(text).replaceAll(" ").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    /** Incremental 16 kHz mono float audio source (decoded on demand in small chunks, never holding the whole file). */
    public interface AudioSource extends AutoCloseable {
        /** Reads up to {@code len} samples into {@code out[off..]}; returns samples read, or 0 on EOF. */
        int read(float[] out, int off, int len) throws Exception;

        @Override
        void close();
    }

    private static final int FILE_CHUNK_SAMPLES = 48000; // 3 s at 16 kHz: bounded sliding window inside tinyasr, fast first words
    private static final int LID_INITIAL_SECONDS = 6;    // decode only 6 s first for tinylid (~18 ms decode + ~40 ms LID)
    private static final int LID_SECOND_SECONDS = 30;    // stepped fallback before 90 s when first 6 s isn't sure yet

    /** Opens an incremental 16 kHz mono decoder: .ogg (Opus) via {@link #nativeDecodeOpen}, anything else (e.g. .mp4)
     *  via {@link org.telegram.ui.Stories.recorder.StoryCaptions#openAudio}. */
    private static AudioSource openAudioStream(String path) {
        try {
            final File f = new File(path);
            if (isOgg(path)) {
                final int[] err = new int[3];
                final long handle = nativeDecodeOpen(path, err);
                if (handle == 0) {
                    FileLog.d("Dictation: tinyasr: nativeDecodeOpen failed err=" + err[0] + " errno=" + err[1] + " len=" + f.length());
                    return null;
                }
                return new AudioSource() {
                    private long h = handle;

                    @Override
                    public int read(float[] out, int off, int len) {
                        final long cur = h;
                        if (cur == 0) return 0;
                        final int n = nativeDecodeRead(cur, out, off, len);
                        return Math.max(0, n);
                    }

                    @Override
                    public synchronized void close() {
                        if (h != 0) {
                            nativeDecodeClose(h);
                            h = 0;
                        }
                    }
                };
            }
            final AudioSource s = org.telegram.ui.Stories.recorder.StoryCaptions.openAudio(f);
            if (s == null) {
                FileLog.d("Dictation: tinyasr: openAudio returned null (not ogg, exists=" + f.exists() + " canRead=" + f.canRead() + " len=" + f.length() + ")");
            }
            return s;
        } catch (Throwable e) {
            FileLog.e("Dictation: tinyasr: openAudioStream failed", e);
            return null;
        }
    }

    /** Reads up to {@code targetTotal} samples from {@code stream} into {@code chunks} (5 s slices), returning true if EOF. */
    private static boolean readPrefix(AudioSource stream, ArrayList<float[]> chunks, int[] totalSamples, int targetTotal, boolean[] cancelled) throws Exception {
        while (!cancelled[0] && totalSamples[0] < targetTotal) {
            final int want = Math.min(FILE_CHUNK_SAMPLES, targetTotal - totalSamples[0]);
            final float[] buf = new float[want];
            int got = 0;
            while (!cancelled[0] && got < want) {
                final int r = stream.read(buf, got, want - got);
                if (r <= 0) {
                    if (got > 0) {
                        chunks.add(java.util.Arrays.copyOf(buf, got));
                        totalSamples[0] += got;
                    }
                    return true;
                }
                got += r;
            }
            if (got > 0) {
                chunks.add(got == buf.length ? buf : java.util.Arrays.copyOf(buf, got));
                totalSamples[0] += got;
            }
        }
        return false;
    }

    /** Copies buffered prefix chunks into a contiguous array for tinylid (at most {@link #LID_FILE_SECONDS} s). */
    private static float[] concatPrefix(ArrayList<float[]> chunks, int totalSamples) {
        final int n = Math.min(totalSamples, LID_FILE_SECONDS * 16000);
        final float[] out = new float[n];
        int at = 0;
        for (int i = 0; i < chunks.size() && at < n; i++) {
            final float[] c = chunks.get(i);
            final int take = Math.min(c.length, n - at);
            System.arraycopy(c, 0, out, at, take);
            at += take;
        }
        return out;
    }

    /** The file starts as an Ogg stream does ("OggS"). */
    private static boolean isOgg(String path) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(path)) {
            final byte[] b = new byte[4];
            final int n = in.read(b);
            if (n == 4 && b[0] == 'O' && b[1] == 'g' && b[2] == 'g' && b[3] == 'S') return true;
            FileLog.d("Dictation: tinyasr: isOgg=false read=" + n + " magic=" + String.format(Locale.US, "%02x%02x%02x%02x", b[0] & 0xff, b[1] & 0xff, b[2] & 0xff, b[3] & 0xff));
            return false;
        } catch (java.io.IOException e) {
            FileLog.d("Dictation: tinyasr: isOgg io error: " + e);
            return false;
        }
    }

    public static Runnable transcribeFile(String path, Route route, FileListener listener) {
        return transcribeFile(path, route, null, listener);
    }

    public static Runnable transcribeFile(String path, Route route, Context context, FileListener listener) {
        final boolean[] cancelled = {false};
        DictationLid.ensureForFile(ApplicationLoader.applicationContext);
        // the chat's model (tinylid's verdict, nearly always) loads, with tinypar, while the first chunks are decoded and heard
        if (route != null && !isLoaded(route.model) && isDownloaded(route.model)) {
            whenReady(route.model, ok -> {
                if (ok) new Thread(() -> release(route.model, acquireParagraphs(route.model)), "DictationAsr").start();
            });
        }
        new Thread(() -> {
            final long t0 = SystemClock.elapsedRealtime();
            final AudioSource stream = openAudioStream(path);
            if (stream == null) {
                FileLog.d("Dictation: tinyasr: can't decode " + path);
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled[0]) listener.onText(null, null, true);
                });
                return;
            }
            final ArrayList<float[]> prefix = new ArrayList<>();
            final int[] totalSamples = {0};
            boolean eof = false;
            Route detected = route;
            try {
                eof = readPrefix(stream, prefix, totalSamples, LID_INITIAL_SECONDS * 16000, cancelled);
                if (cancelled[0]) {
                    stream.close();
                    return;
                }
                if (totalSamples[0] == 0) {
                    stream.close();
                    FileLog.d("Dictation: tinyasr: empty audio " + path);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled[0]) listener.onText(null, null, true);
                    });
                    return;
                }
                FileLog.d("Dictation: tinyasr: first " + totalSamples[0] / 16 + " ms decoded in " + (SystemClock.elapsedRealtime() - t0) + " ms");
                final String[] sure = new String[1];
                detected = detectRoute(concatPrefix(prefix, totalSamples[0]), route, sure);
                if (!cancelled[0] && !eof && sure[0] == null && totalSamples[0] < LID_SECOND_SECONDS * 16000) {
                    eof = readPrefix(stream, prefix, totalSamples, LID_SECOND_SECONDS * 16000, cancelled);
                    if (!cancelled[0]) {
                        detected = detectRoute(concatPrefix(prefix, totalSamples[0]), route, sure);
                    }
                }
                if (!cancelled[0] && !eof && sure[0] == null && totalSamples[0] < LID_FILE_SECONDS * 16000) {
                    eof = readPrefix(stream, prefix, totalSamples, LID_FILE_SECONDS * 16000, cancelled);
                    if (!cancelled[0]) {
                        detected = detectRoute(concatPrefix(prefix, totalSamples[0]), route, sure);
                    }
                }
                // tinylid heard "other" (or nothing it's sure of, with no model for it), and one language is picked in the
                // settings: that one (it hears some speakers' Sorani as "other")
                final String single = detected == null && sure[0] == null ? singleLanguage() : null;
                if (single != null && route != null) {
                    detected = routeFor(single, route, true);
                    FileLog.d("Dictation: tinylid: file, unknown language: the only one picked → " + detected);
                }
            } catch (Throwable e) {
                FileLog.e("Dictation: tinyasr: prefix decode failed", e);
                stream.close();
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled[0]) listener.onText(null, null, true);
                });
                return;
            }
            if (cancelled[0]) {
                stream.close();
                return;
            }
            final Route r = detected;
            final boolean prefixEof = eof;
            if (prefixEof) stream.close();
            final AudioSource remaining = prefixEof ? null : stream;
            AndroidUtilities.runOnUIThread(() -> {
                if (cancelled[0]) {
                    if (remaining != null) remaining.close();
                    return;
                }
                if (r == null) {
                    if (remaining != null) remaining.close();
                    listener.onUnknownLanguage();
                    return;
                }
                // the model tinylid picked may not be here yet: its download shows (else nothing would for minutes)
                final Runnable[] progress = {null};
                if (!isLoaded(r.model) && !isDownloaded(r.model) && !needsManualDownload(r.model)) {
                    final String language = DictationController.languageName(r.first());
                    final long[] bytes = new long[2];
                    progress[0] = () -> {
                        if (progress[0] == null) return;
                        if (cancelled[0] || !isDownloading(r.model)) {
                            if (cancelled[0] || isDownloaded(r.model)) { // loading it now (a moment), or not wanted
                                removeListener(progress[0]);
                                progress[0] = null;
                                listener.onDownload(language, false, 0, 0);
                            }
                            return;
                        }
                        missingProgress(bytes);
                        listener.onDownload(language, true, bytes[0], bytes[1]);
                    };
                    addListener(progress[0]);
                }
                whenReady(r.model, ok -> {
                    if (progress[0] != null) {
                        removeListener(progress[0]);
                        progress[0] = null;
                        listener.onDownload(null, false, 0, 0);
                    }
                    if (cancelled[0]) {
                        if (remaining != null) remaining.close();
                        return;
                    }
                    if (!ok) {
                        if (remaining != null) remaining.close();
                        if (needsManualDownload(r.model)) listener.onModelMissing(r.first()); // tinylid may have picked a model that isn't here
                        else listener.onText(null, null, true);
                        return;
                    }
                    new Thread(() -> {
                        try {
                            transcribeStream(prefix, remaining, r, context, listener, cancelled, true);
                        } catch (Throwable e) {
                            FileLog.e("Dictation: tinyasr: transcription failed", e);
                            if (remaining != null) remaining.close();
                            AndroidUtilities.runOnUIThread(() -> {
                                if (!cancelled[0]) listener.onText(null, null, true);
                            });
                        }
                    }, "DictationAsrFile").start();
                });
            });
        }, "DictationAsrFile").start();
        return () -> cancelled[0] = true;
    }

    // ---------------------------------------------------------------- decoded audio (story captions)

    /**
     * On a background thread: the route for the speech in {@code pcm} (16 kHz mono), by tinylid's verdict alone. Null:
     * no verdict (no tinylid here, too little speech), or a language no model has.
     */
    public static Route detectRoute(float[] pcm) {
        return detectRoute(pcm, (String[]) null, null);
    }

    /**
     * {@link #detectRoute(float[])}; {@code heardOut[0]}: what is worth remembering of the video it came from (see
     * {@link #routeHeard}), when tinylid was sure — the route's languages ("ru,uk"), or "-" and its language no model
     * has ("-fr", "-other") — else null (no verdict, or an unsure one: nothing to remember, it's heard again next
     * time); {@code sureOut[0]}: whether tinylid was sure of the route's language (an unsure one: a guess, which more of
     * the speech may correct).
     */
    public static Route detectRoute(float[] pcm, String[] heardOut, boolean[] sureOut) {
        if (heardOut != null) heardOut[0] = null;
        if (sureOut != null) sureOut[0] = false;
        DictationLid.ensureForFile(ApplicationLoader.applicationContext);
        final Route base = route(null);
        if (base == null || pcm == null || pcm.length == 0) return null;
        final String[] sure = new String[1];
        final Route r = detectRoute(pcm, base, sure);
        if (r == base) return null; // base: nothing heard, not a verdict
        if (sure[0] != null && heardOut != null) heardOut[0] = r != null ? r.langs : "-" + sure[0];
        if (sureOut != null) sureOut[0] = sure[0] != null && r != null;
        return r;
    }

    /**
     * What {@link #detectRoute(float[], String[])} heard in a video before → its route now (the models may have changed
     * since: a language may have a model now, or another one). Null: none — {@code known[0]} says whether that is
     * known (the languages heard have no model) or not (the server's model list isn't here yet: hear it again).
     */
    public static Route routeHeard(String heard, boolean[] known) {
        known[0] = false;
        if (TextUtils.isEmpty(heard)) return null;
        final Route base = route(null);
        if (base == null) return null;
        known[0] = true;
        final boolean none = heard.startsWith("-");
        final String[] langs = (none ? heard.substring(1) : heard).split(",");
        final Route first = routeFor(langs[0], base, true);
        if (first == null || none && ("other".equals(langs[0]) || "nospeech".equals(langs[0]))) return null;
        final StringBuilder b = new StringBuilder(first.langs);
        for (int i = 1; i < langs.length; i++) {
            if (first.model.has(langs[i]) && !hasBase(b.toString(), langs[i])) b.append(',').append(langs[i]);
        }
        return new Route(first.model, b.toString(), base.candidates);
    }

    /**
     * {@code pcm} (16 kHz mono) → its text with word timings, piece by piece, on {@code route}; returns a cancel. The
     * user asked for it: a missing model downloads on any network ({@link #isDownloading}, {@link #progress}).
     */
    public static Runnable transcribe(float[] pcm, Route route, FileListener listener) {
        return transcribe(pcm, route, null, listener);
    }

    public static Runnable transcribe(float[] pcm, Route route, Context context, FileListener listener) {
        final ArrayList<float[]> chunks = new ArrayList<>(1);
        if (pcm != null && pcm.length > 0) chunks.add(pcm);
        return transcribe(chunks, null, route, context, listener);
    }

    /**
     * Incremental {@code stream} (16 kHz mono, decoded on demand) → its text with word timings, piece by piece, on
     * {@code route}; closes {@code stream} when finished or cancelled.
     */
    public static Runnable transcribe(AudioSource stream, Route route, FileListener listener) {
        return transcribe(stream, route, null, listener);
    }

    public static Runnable transcribe(AudioSource stream, Route route, Context context, FileListener listener) {
        return transcribe(null, stream, route, context, listener);
    }

    private static Runnable transcribe(ArrayList<float[]> prefix, AudioSource stream, Route route, Context context, FileListener listener) {
        final boolean[] cancelled = {false};
        whenReady(route.model, true, ok -> {
            if (cancelled[0]) {
                if (stream != null) stream.close();
                return;
            }
            if (!ok) {
                if (stream != null) stream.close();
                listener.onText(null, null, true);
                return;
            }
            new Thread(() -> {
                try {
                    transcribeStream(prefix, stream, route, context, listener, cancelled, false); // captions: the plain model, no paragraphs
                } catch (Throwable e) {
                    FileLog.e("Dictation: tinyasr: transcription failed", e);
                    if (stream != null) stream.close();
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!cancelled[0]) listener.onText(null, null, true);
                    });
                }
            }, "DictationAsrFile").start();
        });
        return () -> cancelled[0] = true;
    }

    private static final int LID_FILE_SECONDS = 90; // audio tinylid's speech (first 30 s of it) is looked for in
    private static final long LID_WAIT_MS = 30000; // tinylid not there yet: how long a voice message waits for it
    // A voice message or a video with less speech than this: its language among those a dictation's is (see
    // fileLidLanguages) — tinylid tells a few seconds apart from a hundred languages poorly; with more, from all of them.
    private static final int LID_FILE_SHORT_MS = 5000;

    /**
     * A file's languages for tinylid when its speech is short: a dictation's in its chat — {@code base}'s candidates (the
     * chat's server languages), else the keyboard's (then the device's, the app's…) — and the downloaded models' (see
     * {@link #lidLanguages}).
     */
    private static String fileLidLanguages(Route base) {
        final List<String> candidates = base.candidates != null && !base.candidates.isEmpty() ? base.candidates
            : DictationLanguages.keyboard(ApplicationLoader.applicationContext);
        return lidLanguages(DictationLid.languages(), new Route(base.model, base.langs, candidates));
    }

    /** On a background thread: the route tinylid's verdict on the file gives; without a verdict, {@code fallback}; null
     *  when the verdict is a language nothing here can recognize ("other", or one no model has). */
    private static Route detectRoute(float[] pcm, Route fallback) {
        return detectRoute(pcm, fallback, null);
    }

    /** {@code sureOut[0]}: tinylid's language when it was sure of it ("ru", "other"), else null. */
    private static Route detectRoute(float[] pcm, Route fallback, String[] sureOut) {
        final int n = Math.min(pcm.length, LID_FILE_SECONDS * 16000);
        final byte[] pcm16 = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            final int v = Math.max(-32768, Math.min(32767, Math.round(pcm[i] * 32768f)));
            pcm16[i * 2] = (byte) v;
            pcm16[i * 2 + 1] = (byte) (v >> 8);
        }
        final int[] speechMs = {0};
        final long t0 = SystemClock.elapsedRealtime();
        DictationLid.awaitLoad(LID_WAIT_MS); // the first time: still downloading / loading
        final String shortLangs = fileLidLanguages(fallback);
        final float[] probs = DictationLid.predictNow(pcm16, 500, speechMs, LID_FILE_SHORT_MS, shortLangs);
        final DictationLid.Verdict v = DictationLid.verdict(probs, .6f);
        Route r = null;
        if (v != null && v.sure) {
            if (sureOut != null) sureOut[0] = v.lang;
            r = routeFor(v.lang, fallback, true); // null: a language no model knows
        } else if (v != null && !("other".equals(v.lang) && v.p >= .6f)) {
            r = routeAmong(DictationLid.languages(), probs, fallback, true); // null: none of the likely ones has a model
        }
        if (r == null && (v == null || "nospeech".equals(v.lang))) r = fallback; // no verdict, or nothing said (older models)
        FileLog.d("Dictation: tinylid: file, " + speechMs[0] + " ms speech in " + (SystemClock.elapsedRealtime() - t0) + " ms"
            + (speechMs[0] < LID_FILE_SHORT_MS && probs != null && !TextUtils.isEmpty(shortLangs) ? " among " + shortLangs : "") + ": " + v
            + " → " + (r != null ? r : "unknown language"));
        return r;
    }

    /** {@code paragraphs}: a voice message's text, on the copy of the model with tinypar when there is one
     *  ({@link #acquireParagraphs}); else (a story's captions) the plain model. Streams {@code prefix} (if any) followed
     *  by {@code stream} (if any) in 5 s chunks, draining words after each push and always closing {@code stream}. */
    private static void transcribeStream(ArrayList<float[]> prefix, AudioSource stream, Route route, Context context, FileListener listener, boolean[] cancelled, boolean paragraphs) {
        if (paragraphs) org.telegram.ui.Components.ChatAutoplayCaptions.setForegroundTranscribing(true);
        pinToFastCores();
        final Model model = route.model;
        final long m = paragraphs ? acquireParagraphs(model) : acquire(model);
        final long t0 = SystemClock.elapsedRealtime();
        final long f = m == 0 ? 0 : nativeFileNew(m, model.codes(route.langs), beam());
        if (f != 0 && context != null && !context.isEmpty()) {
            nativeFileSetContext(f, context.title, context.description, context.caption, 0f);
        }
        if (f == 0) {
            if (paragraphs) org.telegram.ui.Components.ChatAutoplayCaptions.setForegroundTranscribing(false);
            if (stream != null) stream.close();
            if (m != 0) release(model);
            FileLog.d("Dictation: tinyasr: can't transcribe");
            AndroidUtilities.runOnUIThread(() -> {
                if (!cancelled[0]) listener.onText(null, null, true);
            });
            return;
        }
        final StringBuilder text = new StringBuilder();
        final ArrayList<Integer> timings = new ArrayList<>();
        final boolean[] first = {true};
        try {
            if (prefix != null) {
                for (int i = 0; !cancelled[0] && i < prefix.size(); i++) {
                    final float[] buf = prefix.set(i, null); // release each prefix chunk as soon as pushed
                    if (buf == null || buf.length == 0) continue;
                    for (int off = 0; !cancelled[0] && off < buf.length; off += FILE_CHUNK_SAMPLES) {
                        final int len = Math.min(FILE_CHUNK_SAMPLES, buf.length - off);
                        nativeFilePush(f, buf, off, len);
                        drainFilePieces(f, t0, first, text, timings, listener, cancelled);
                    }
                }
                prefix.clear();
            }
            if (stream != null && !cancelled[0]) {
                final float[] buf = new float[FILE_CHUNK_SAMPLES];
                while (!cancelled[0]) {
                    final int n;
                    try {
                        n = stream.read(buf, 0, FILE_CHUNK_SAMPLES);
                    } catch (Throwable e) {
                        FileLog.e("Dictation: tinyasr: stream read failed", e);
                        break;
                    }
                    if (n <= 0) break;
                    nativeFilePush(f, buf, 0, n);
                    drainFilePieces(f, t0, first, text, timings, listener, cancelled);
                }
            }
            if (!cancelled[0]) {
                nativeFileFinish(f);
                drainFilePieces(f, t0, first, text, timings, listener, cancelled);
            }
            FileLog.d("Dictation: tinyasr: file " + route + " in " + nativeFileLang(f) + ", " + text.length() + " chars in " + (SystemClock.elapsedRealtime() - t0) + " ms");
        } finally {
            if (paragraphs) org.telegram.ui.Components.ChatAutoplayCaptions.setForegroundTranscribing(false);
            if (stream != null) stream.close();
            nativeFileFree(f);
            release(model);
        }
        post(listener, cancelled, text.toString(), timings, true);
    }

    private static void drainFilePieces(long f, long t0, boolean[] first, StringBuilder text, ArrayList<Integer> timings, FileListener listener, boolean[] cancelled) {
        String piece;
        while (!cancelled[0] && (piece = nativeFileNext(f)) != null) {
            if (first[0]) {
                first[0] = false;
                FileLog.d("Dictation: tinyasr: file, first words in " + (SystemClock.elapsedRealtime() - t0) + " ms");
            }
            try {
                appendWords(text, new JSONArray(piece), timings);
            } catch (Exception e) {
                FileLog.e("Dictation: tinyasr: unreadable words (" + piece.length() + " chars): " + e.getClass().getSimpleName());
            }
            post(listener, cancelled, text.toString(), timings, false);
        }
    }

    private static void post(FileListener listener, boolean[] cancelled, String text, ArrayList<Integer> timings, boolean done) {
        final int[] words = new int[timings.size()];
        for (int i = 0; i < words.length; i++) words[i] = timings.get(i);
        AndroidUtilities.runOnUIThread(() -> {
            if (!cancelled[0]) listener.onText(text, words, done);
        });
    }

    /** True on high-end devices where multi-language re-decodes, wider beam, and full replays from 0 ms are affordable. */
    public static boolean isHighPerformance() {
        return SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_HIGH;
    }

    /** The beam width of tinyasr's full-context passes (the streaming text is always greedy): 4 (the library's default)
     *  on high-end devices, 2 on low/average devices. */
    static int beam() {
        return isHighPerformance() ? 4 : 2;
    }

    private static int version;

    /** The speech library's version (its API and the model files it reads), 1 without the native part (also asked by
     *  FileRefController: an expired model reference is refreshed with the same getTranscriptionModels request). */
    public static int version() {
        if (version == 0) {
            try {
                version = nativeVersion();
            } catch (Throwable e) {
                version = 1;
            }
        }
        return version;
    }

    /** The calling thread: on the fast cores only (big.LITTLE), where inference runs ~4x faster. */
    static void pinToFastCores() {
        try {
            nativePinFast();
        } catch (Throwable ignore) {}
    }

    private static native void nativePinFast();
    /** {@code paraPath}: tinypar's file, or null (no paragraphs). */
    private static native long nativeLoad(String asrPath, String vadPath, String paraPath);
    private static native void nativeFree(long models);
    private static native int nativeVersion();
    /** The loaded models' language codes (tinyasr 3: the file names them), in its order. */
    private static native String[] nativeLangs(long models);
    private static native long nativeSessionNew(long models, String langs, String startLang, int beam, boolean lowCpu);
    private static native String nativeSessionPush(long session, byte[] pcm, int offset, int length);
    private static native String nativeSessionFinish(long session);
    private static native void nativeSessionSetContext(long session, String title, String description, String caption, float score);
    private static native void nativeSessionFree(long session);
    private static native long nativeDecodeOpen(String oggPath, int[] err);
    private static native int nativeDecodeRead(long handle, float[] dst, int offset, int maxLen);
    private static native void nativeDecodeClose(long handle);
    private static native long nativeFileNew(long models, String langs, int beam);
    private static native void nativeFileSetContext(long file, String title, String description, String caption, float score);
    private static native void nativeFilePush(long file, float[] pcm, int offset, int length);
    private static native void nativeFileFinish(long file);
    private static native String nativeFileNext(long file);
    private static native String nativeFileLang(long file);
    private static native void nativeFileFree(long file);
}
