// [DICTATION] The on-device speech models' files, from the server (messages.getTranscriptionModels, layer 234): one
// Document per tinyasr line (by its languages: these make DictationAsr's models and languages), tinylid ("tinylid"), the Silero VAD ("silero-vad")
// and tinypar ("tinypar", tinyasr 8: the paragraphs of long transcriptions), each gzipped.
// The list is asked for the speech library's version (tinyasr_version) once a day, after an app update, and from the speech settings,
// and kept (with each entry's Document) for offline use. A Document downloads through FileLoader into the cache, is
// unzipped into its place and the cache copy dropped; the Document's id is remembered with the file. A newer Document for
// a file that's there downloads only on Wi-Fi with auto-download on, the old file serving until it replaces it. No list
// (an empty one, or the method failing): no on-device speech features at all (see hasModels).
package org.telegram.ui.Dictation;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

final class DictationModels {

    static final String LID = "tinylid";
    static final String VAD = "silero-vad";
    static final String PAR = "tinypar";
    private static final long CHECK_PERIOD = 24 * 60 * 60 * 1000L;
    private static final long EMPTY_CHECK_PERIOD = 60 * 60 * 1000L; // none for this app yet: they may come any time
    private static final long MIN_FETCH_PERIOD = 60 * 1000L; // the method's flood limit: 20 a minute
    private static final long FETCH_WAIT_MS = 20000;
    private static final long STALL_MS = 120000;
    private static final String PREFS_LIST = "speech_models", PREFS_CHECKED = "speech_models_checked",
        PREFS_BUILD = "speech_models_build", PREFS_DOC = "speech_doc_";

    public interface Progress {
        /** On the downloading thread: {@code read} of {@code total} (gzipped) bytes. */
        void on(long read, long total);
    }

    private static ArrayList<TLRPC.TL_transcriptionModel> list; // null: never fetched
    private static long lastFetch;
    private static CountDownLatch fetching;

    private DictationModels() {}

    private static SharedPreferences prefs() {
        return MessagesController.getGlobalMainSettings();
    }

    /** The account the list is asked and the files downloaded with: a production one (a test server's has no models,
     *  and the list is the same for all accounts). */
    private static int account() {
        return UserConfig.getProductionAccount();
    }

    // ---------------------------------------------------------------- the list

    private static synchronized ArrayList<TLRPC.TL_transcriptionModel> cached() {
        if (list == null) {
            final String s = prefs().getString(PREFS_LIST, null);
            if (s == null) return null;
            try {
                final SerializedData data = new SerializedData(Base64.decode(s, Base64.DEFAULT));
                final int n = data.readInt32(true);
                final ArrayList<TLRPC.TL_transcriptionModel> l = new ArrayList<>(n);
                for (int i = 0; i < n; i++) l.add(TLRPC.TL_transcriptionModel.TLdeserialize(data, data.readInt32(true), true));
                data.cleanup();
                list = l;
            } catch (Throwable e) {
                FileLog.e("Dictation: speech models: cached list unreadable", e);
                prefs().edit().remove(PREFS_LIST).apply();
            }
        }
        return list;
    }

    private static void store(ArrayList<TLRPC.TL_transcriptionModel> l) {
        final SerializedData data = new SerializedData();
        data.writeInt32(l.size());
        for (TLRPC.TL_transcriptionModel m : l) m.serializeToStream(data);
        prefs().edit()
            .putString(PREFS_LIST, Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP))
            .putLong(PREFS_CHECKED, System.currentTimeMillis())
            .putString(PREFS_BUILD, BuildVars.BUILD_VERSION_STRING + "/" + DictationAsr.version())
            .apply();
        data.cleanup();
    }

    private static long lastDueCheck;

    /**
     * The server has speech models for this app (a tinyasr line in its list): the on-device speech features (dictation,
     * the live transcript of voice recordings, call captions, local transcription of voice messages, the speech
     * settings) exist only then. Not known yet: no, while the list is asked for.
     */
    static boolean hasModels() {
        final long now = SystemClock.elapsedRealtime();
        if (lastDueCheck == 0 || now - lastDueCheck > MIN_FETCH_PERIOD) { // asked while things draw: the prefs once a minute
            lastDueCheck = now;
            if (due()) fetch();
        }
        final ArrayList<TLRPC.TL_transcriptionModel> l = cached();
        if (l == null) return false;
        for (TLRPC.TL_transcriptionModel m : l) {
            if (isModel(m)) return true;
        }
        return false;
    }

    /** A tinyasr line's entry (not tinylid's, the VAD's or tinypar's). */
    static boolean isModel(TLRPC.TL_transcriptionModel m) {
        return !m.languages.isEmpty() && !m.languages.contains(LID) && !m.languages.contains(VAD) && !m.languages.contains(PAR);
    }

    /** The list known so far (null: never fetched). */
    static ArrayList<TLRPC.TL_transcriptionModel> cachedList() {
        return cached();
    }

    /** The list's last fetch is a day old (an empty one: an hour, or not this launch), from an older app, or there's none. */
    private static boolean due() {
        final ArrayList<TLRPC.TL_transcriptionModel> l = cached();
        final long age = System.currentTimeMillis() - prefs().getLong(PREFS_CHECKED, 0);
        return l == null
            || age > (l.isEmpty() ? EMPTY_CHECK_PERIOD : CHECK_PERIOD)
            || l.isEmpty() && lastFetch == 0
            || !(BuildVars.BUILD_VERSION_STRING + "/" + DictationAsr.version()).equals(prefs().getString(PREFS_BUILD, null));
    }

    /** From the speech settings: asks for the list again (not more than once a minute), in the background. */
    static void refresh() {
        final CountDownLatch l = fetch();
        if (l != null) new Thread(() -> await(l), "DictationModels").start();
    }

    /** On a background thread: the list, fetched first if it's {@link #due} (waiting for it a while). */
    static ArrayList<TLRPC.TL_transcriptionModel> list() {
        if (due()) {
            final CountDownLatch l = fetch();
            if (l != null) await(l);
        }
        return cached();
    }

    /** On a background thread: the list asked for again now (not more than once a minute: then the one known so far),
     *  whatever its age — tinylid's own update check. */
    static ArrayList<TLRPC.TL_transcriptionModel> fresh() {
        final CountDownLatch l = fetch();
        if (l != null) await(l);
        return cached();
    }

    private static void await(CountDownLatch l) {
        try {
            l.await(FETCH_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignore) {}
    }

    /** Sends messages.getTranscriptionModels (or joins the one on its way); null: one was sent too recently. */
    private static synchronized CountDownLatch fetch() {
        if (fetching != null) return fetching;
        final long now = SystemClock.elapsedRealtime();
        if (lastFetch != 0 && now - lastFetch < MIN_FETCH_PERIOD) return null;
        final int account = account();
        if (!UserConfig.isValidAccount(account)) return null;
        lastFetch = now;
        final CountDownLatch latch = fetching = new CountDownLatch(1);
        final TLRPC.TL_messages_getTranscriptionModels req = new TLRPC.TL_messages_getTranscriptionModels();
        req.version = DictationAsr.version(); // the server gives no model newer than the library compiled in
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
            if (res instanceof Vector) {
                final ArrayList<TLRPC.TL_transcriptionModel> l = new ArrayList<>();
                for (Object o : ((Vector<?>) res).objects) {
                    if (o instanceof TLRPC.TL_transcriptionModel && ((TLRPC.TL_transcriptionModel) o).document instanceof TLRPC.TL_document) {
                        l.add((TLRPC.TL_transcriptionModel) o);
                    }
                }
                synchronized (DictationModels.class) {
                    list = l;
                    store(l);
                }
                FileLog.d("Dictation: speech models: " + l.size() + " from the server");
                DictationAsr.rebuildModels();
                DictationAsr.notifyChanged();
            } else {
                FileLog.d("Dictation: speech models: list failed: " + (err != null ? err.text : null));
            }
            synchronized (DictationModels.class) {
                fetching = null;
            }
            latch.countDown();
        });
        return latch;
    }

    /** The list's entry with exactly {@code langs} (a tinyasr line's, or {@link #LID} / {@link #VAD} / {@link #PAR}); null: none. */
    static TLRPC.TL_transcriptionModel find(ArrayList<TLRPC.TL_transcriptionModel> l, String... langs) {
        if (l == null) return null;
        final String[] want = langs.clone();
        Arrays.sort(want);
        for (TLRPC.TL_transcriptionModel m : l) {
            final String[] have = m.languages.toArray(new String[0]);
            Arrays.sort(have);
            if (Arrays.equals(want, have)) return m;
        }
        return null;
    }

    /** The (gzipped) size of the entry with {@code langs} in the list known so far, or 0. */
    static long size(String... langs) {
        final TLRPC.TL_transcriptionModel m = find(cached(), langs);
        return m != null ? m.document.size : 0;
    }

    // ---------------------------------------------------------------- files

    static void forget(File f) {
        prefs().edit().remove(PREFS_DOC + f.getName()).apply();
    }

    /** All the files' Document ids (after their files were deleted). */
    static void forgetAll() {
        final SharedPreferences.Editor e = prefs().edit();
        for (String key : prefs().getAll().keySet()) {
            if (key.startsWith(PREFS_DOC)) e.remove(key);
        }
        e.apply();
    }

    /** user 11-14: the auto-download preset of the network now (Wi-Fi / mobile / roaming) is on — a missing model, the
     *  VAD or tinylid may download by itself; off: only what the user asks for (the settings, a language picked) */
    public static boolean canAutoDownload() {
        final DownloadController dc = DownloadController.getInstance(account());
        final int type = ApplicationLoader.getAutodownloadNetworkType();
        final DownloadController.Preset p = type == org.telegram.messenger.StatsController.TYPE_WIFI ? dc.getCurrentWiFiPreset()
            : type == org.telegram.messenger.StatsController.TYPE_ROAMING ? dc.getCurrentRoamingPreset() : dc.getCurrentMobilePreset();
        return p != null && p.enabled;
    }

    /** A newer Document for a file that's there replaces it in the background: on Wi-Fi, with auto-download on. */
    private static boolean canUpdate() {
        return ApplicationLoader.isConnectedToWiFi() && DownloadController.getInstance(account()).getCurrentWiFiPreset().enabled;
    }

    /** {@code f} is there but from another Document than {@code m}'s: an update the background download skips off Wi-Fi /
     *  auto-download (the speech settings offer it). */
    static boolean hasUpdate(TLRPC.TL_transcriptionModel m, File f) {
        return m != null && f.exists() && prefs().getLong(PREFS_DOC + f.getName(), 0) != m.document.id;
    }

    static int download(TLRPC.TL_transcriptionModel m, File f, Progress progress) {
        return download(m, f, false, progress);
    }

    /**
     * On a background thread: has {@code m}'s file at {@code f} — downloaded and unzipped if it's missing, or replaced if
     * it's from another Document (see {@link #canUpdate}; {@code update}: asked for from the settings, on any network).
     * @return 1 downloaded, 0 there already, -1 failed.
     */
    static int download(TLRPC.TL_transcriptionModel m, File f, boolean update, Progress progress) {
        if (m == null) return f.exists() ? 0 : -1;
        final TLRPC.Document doc = m.document;
        final String key = PREFS_DOC + f.getName();
        if (f.exists()) {
            if (prefs().getLong(key, 0) == doc.id) return 0;
            if (!update && !canUpdate()) {
                FileLog.d("Dictation: speech models: " + f.getName() + " has an update, not on Wi-Fi / auto-download");
                return 0;
            }
        }
        final long t0 = SystemClock.elapsedRealtime();
        final File gz = load(doc, progress);
        if (gz == null) return -1;
        final File tmp = new File(f.getParentFile(), f.getName() + ".part");
        try {
            f.getParentFile().mkdirs();
            try (InputStream raw = new BufferedInputStream(new FileInputStream(gz)); OutputStream out = new FileOutputStream(tmp)) {
                raw.mark(2);
                final boolean gzipped = raw.read() == 0x1f && raw.read() == 0x8b;
                raw.reset();
                final InputStream in = gzipped ? new GZIPInputStream(raw, 1 << 16) : raw;
                final byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (!tmp.renameTo(f)) {
                FileLog.d("Dictation: speech models: couldn't store " + f.getName());
                return -1;
            }
            prefs().edit().putLong(key, doc.id).apply();
            FileLog.d("Dictation: speech models: " + f.getName() + " (" + TextUtils.join(",", m.languages) + " v" + m.version + "), "
                + gz.length() + " → " + f.length() + " bytes in " + (SystemClock.elapsedRealtime() - t0) + " ms");
            return 1;
        } catch (Throwable e) {
            FileLog.e("Dictation: speech models: " + f.getName() + " unzip failed", e);
            return -1;
        } finally {
            tmp.delete();
            gz.delete();
        }
    }

    /** On a background thread: downloads {@code doc} through FileLoader into the cache; its file, or null. */
    private static File load(TLRPC.Document doc, Progress progress) {
        final int account = account();
        final FileLoader loader = FileLoader.getInstance(account);
        final File path = loader.getPathToAttach(doc, true);
        if (path.exists()) return path;
        final String name = FileLoader.getAttachFileName(doc);
        final CountDownLatch done = new CountDownLatch(1);
        final File[] result = new File[1];
        final long[] lastEvent = {SystemClock.elapsedRealtime()};
        final NotificationCenter.NotificationCenterDelegate observer = new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int acc, Object... args) {
                if (args.length == 0 || !name.equals(args[0])) return;
                lastEvent[0] = SystemClock.elapsedRealtime();
                if (id == NotificationCenter.fileLoadProgressChanged) {
                    if (progress != null) progress.on((Long) args[1], (Long) args[2]);
                    return;
                }
                if (id == NotificationCenter.fileLoaded) {
                    result[0] = args.length > 1 && args[1] instanceof File ? (File) args[1] : path;
                } else if (id == NotificationCenter.fileLoadFailed) {
                    FileLog.d("Dictation: speech models: " + name + " download failed (" + (args.length > 1 ? args[1] : "") + ")");
                    // a stale file reference among other things: the list is asked for again next time
                    prefs().edit().remove(PREFS_CHECKED).apply();
                } else {
                    return;
                }
                done.countDown();
            }
        };
        final int[] events = {NotificationCenter.fileLoadProgressChanged, NotificationCenter.fileLoaded, NotificationCenter.fileLoadFailed};
        AndroidUtilities.runOnUIThread(() -> {
            final NotificationCenter nc = NotificationCenter.getInstance(account);
            for (int e : events) nc.addObserver(observer, e);
            loader.loadFile(doc, "speech_model", FileLoader.PRIORITY_HIGH, 1);
        });
        try {
            // no word from FileLoader for this long: given up on (the next recording tries again)
            while (!done.await(10, TimeUnit.SECONDS)) {
                if (SystemClock.elapsedRealtime() - lastEvent[0] > STALL_MS) {
                    FileLog.d("Dictation: speech models: " + name + " download stalled");
                    break;
                }
            }
        } catch (InterruptedException ignore) {
        } finally {
            AndroidUtilities.runOnUIThread(() -> {
                final NotificationCenter nc = NotificationCenter.getInstance(account);
                for (int e : events) nc.removeObserver(observer, e);
            });
        }
        return result[0] != null && result[0].exists() ? result[0] : null;
    }
}
