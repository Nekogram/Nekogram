package org.telegram.messenger.voip;

import android.content.SharedPreferences;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;

/**
 * Opus DRED (Deep REDundancy) in calls: every Opus packet carries up to 1 s of neural redundancy, from which a receiver
 * rebuilds lost speech (tgcalls group/GroupOpusDred.h). libopus is built with DRED but without its neural weights
 * (prebuild/build_opus.sh): a call gets DRED only with the weights blob, which this class downloads once at a call's
 * start (messages.getVoipModels), keeps outside the cache and hands to the call by path.
 * <p>
 * Server keys (AppGlobalConfig): {@code group_call_dred_loss} (group senders, as on iOS),
 * {@code android_killswitch_disable_group_call_dred_receive} (group listeners) and
 * {@code android_killswitch_disable_call_dred}, which turns all of it off: no call gets the weights, so 1:1 and group
 * calls run as without DRED, and nothing is downloaded. 1:1 calls are otherwise switched by tgcalls itself, from
 * {@code audio_dred} in the call's custom parameters. Devices of the low performance class do not rebuild from DRED in
 * group calls (1:1 calls take one setting for sending and receiving, so they keep both).
 */
public final class OpusDred {

    // The blob libopus 1.6.1's dnn/write_lpcnet_weights.c writes, the one the library was built for
    private static final long WEIGHTS_SIZE = 1_998_208;
    private static final String WEIGHTS_SHA256 = "f4aed08a74ad36089194989e17514f0d9cd17ecde4d5c866470ea764387a84c8";
    // The models messages.getVoipModels gives for this version: the first one is the blob
    private static final int VOIP_MODELS_VERSION = 1;

    // A group call waits this long for the blob at its first join, as on iOS; one wait in vain and later calls do not wait
    private static final long GROUP_CALL_WAIT_MS = 2000;
    private static final long RETRY_AFTER_MS = 60_000;
    // A download that has not ended by then counts as failed (a request or a file load that never answers)
    private static final long DOWNLOAD_TIMEOUT_MS = 120_000;

    private static final String PREFS_SIZE = "opus_dred_weights_size";
    private static final String PREFS_MODIFIED = "opus_dred_weights_modified";

    // The checked blob, read without I/O at call start; null until checked
    private static volatile String verifiedPath;
    private static boolean checkedOnDisk;
    private static boolean downloading;
    private static long lastFailureTime;
    private static boolean waitedInVain;
    // UI thread: group calls waiting for the blob, run once it is there or the download ends without it
    private static final ArrayList<Runnable> waiters = new ArrayList<>();
    private static int downloadGeneration;
    private static Runnable downloadCleanup;

    private OpusDred() {
    }

    /** What a group call's main instance passes to tgcalls (a screen share passes nothing). */
    public static final class GroupSettings {
        public final String weightsPath;
        public final int fixedPacketLossPercent;
        public final boolean receiveEnabled;

        GroupSettings(String weightsPath, int fixedPacketLossPercent, boolean receiveEnabled) {
            this.weightsPath = weightsPath;
            this.fixedPacketLossPercent = fixedPacketLossPercent;
            this.receiveEnabled = receiveEnabled;
        }

        /** No DRED: a screen share, a live story. */
        public static final GroupSettings NONE = new GroupSettings(null, 0, false);
    }

    // The server keys, each read in one place

    private static boolean isKilled(int account) {
        return MessagesController.getInstance(account).config.callDredKillswitch.get();
    }

    private static boolean isGroupReceiveKilled(int account) {
        return MessagesController.getInstance(account).config.groupCallDredReceiveKillswitch.get();
    }

    private static int groupLossPercent(int account) {
        return MessagesController.getInstance(account).config.groupCallDredLoss.get();
    }

    // Rebuilding from DRED costs about 6 ms of CPU per 10 ms of lost audio on a Cortex-A53, per speaker: low-end
    // devices listen without it (they still send it, a steady few percent of a core)
    private static boolean isLowEndDevice() {
        return SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW;
    }

    /** The blob for a 1:1 call, or null: no DRED. Never waits; starts the download for the next call. */
    public static String weightsForPrivateCall(int account) {
        if (isKilled(account)) {
            return null;
        }
        prefetch(account);
        return verifiedPath;
    }

    /** The DRED settings of a group call's main instance. Never waits; starts the download for the next call. */
    public static GroupSettings forGroupCall(int account) {
        if (isKilled(account)) {
            return GroupSettings.NONE;
        }
        prefetch(account);
        final String path = verifiedPath;
        if (path == null) {
            return GroupSettings.NONE;
        }
        return new GroupSettings(path, groupLossPercent(account), !isGroupReceiveKilled(account) && !isLowEndDevice());
    }

    /**
     * Runs {@code start} on the UI thread once the blob is there, or once the download ends without it, or after
     * {@link #GROUP_CALL_WAIT_MS}: at once when it is there already, when DRED is off, or when a wait of this process
     * already ran out.
     */
    public static void whenReadyForGroupCall(int account, Runnable start) {
        if (isKilled(account) || verifiedPath != null || waitedInVain) {
            start.run();
            return;
        }
        prefetch(account);
        // posted after prefetch's own UI step, so `downloading` says whether anything is on its way
        AndroidUtilities.runOnUIThread(() -> {
            if (verifiedPath != null || !downloading) {
                start.run();
                return;
            }
            final boolean[] done = new boolean[1];
            final Runnable[] timeout = new Runnable[1];
            final Runnable[] finish = new Runnable[1];
            finish[0] = () -> {
                if (done[0]) {
                    return;
                }
                done[0] = true;
                waiters.remove(finish[0]);
                AndroidUtilities.cancelRunOnUIThread(timeout[0]);
                start.run();
            };
            timeout[0] = () -> {
                if (done[0]) {
                    return;
                }
                waitedInVain = true;
                FileLog.d("OpusDred: no weights after " + GROUP_CALL_WAIT_MS + " ms, the call starts without DRED");
                finish[0].run();
            };
            waiters.add(finish[0]);
            AndroidUtilities.runOnUIThread(timeout[0], GROUP_CALL_WAIT_MS);
        });
    }

    // UI thread: the download ended, with the blob or without it
    private static void downloadEnded() {
        downloading = false;
        downloadGeneration++;
        if (downloadCleanup != null) {
            downloadCleanup.run();
            downloadCleanup = null;
        }
        final ArrayList<Runnable> run = new ArrayList<>(waiters);
        waiters.clear();
        for (Runnable waiter : run) {
            waiter.run();
        }
    }

    /** Gets the blob ready if it is not: checks the saved one, else downloads it. Any thread. */
    public static void prefetch(int account) {
        if (verifiedPath != null || isKilled(account)) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            if (verifiedPath != null || downloading) {
                return;
            }
            if (lastFailureTime != 0 && SystemClock.elapsedRealtime() - lastFailureTime < RETRY_AFTER_MS) {
                return;
            }
            downloading = true;
            final int generation = ++downloadGeneration;
            AndroidUtilities.runOnUIThread(() -> {
                if (downloading && downloadGeneration == generation) {
                    failed("timed out");
                }
            }, DOWNLOAD_TIMEOUT_MS);
            Utilities.globalQueue.postRunnable(() -> {
                if (!checkedOnDisk) {
                    checkedOnDisk = true;
                    final File file = weightsFile();
                    if (isSavedBlob(file) || (file.exists() && isTheBlob(file) && markSaved(file))) {
                        verifiedPath = file.getAbsolutePath();
                        AndroidUtilities.runOnUIThread(OpusDred::downloadEnded);
                        return;
                    }
                }
                AndroidUtilities.runOnUIThread(() -> download(account));
            });
        });
    }

    private static File weightsDir() {
        return new File(ApplicationLoader.getFilesDirFixed(), "opus_dred");
    }

    // Named by its hash: a path names one blob for good (the native side shares a blob by path)
    private static File weightsFile() {
        return new File(weightsDir(), "weights-" + WEIGHTS_SHA256.substring(0, 16) + ".bin");
    }

    private static SharedPreferences prefs() {
        return MessagesController.getGlobalMainSettings();
    }

    // Checked once: then its size and modification time stand for the hash
    private static boolean isSavedBlob(File file) {
        return file.exists() && file.length() == WEIGHTS_SIZE
            && prefs().getLong(PREFS_SIZE, -1) == file.length()
            && prefs().getLong(PREFS_MODIFIED, -1) == file.lastModified();
    }

    private static boolean markSaved(File file) {
        prefs().edit().putLong(PREFS_SIZE, file.length()).putLong(PREFS_MODIFIED, file.lastModified()).apply();
        return true;
    }

    private static boolean isTheBlob(File file) {
        if (file == null || file.length() != WEIGHTS_SIZE) {
            return false;
        }
        try (InputStream in = new FileInputStream(file)) {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            final byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return WEIGHTS_SHA256.equalsIgnoreCase(Utilities.bytesToHex(digest.digest()));
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    private static void failed(String reason) {
        FileLog.e("OpusDred: no weights: " + reason);
        lastFailureTime = SystemClock.elapsedRealtime();
        downloadEnded();
    }

    // UI thread
    private static void download(int account) {
        if (!UserConfig.getInstance(account).isClientActivated()) {
            failed("account " + account + " is not logged in");
            return;
        }
        final TLMethod_messages_getVoipModels request = new TLMethod_messages_getVoipModels();
        request.version = VOIP_MODELS_VERSION;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            TLRPC.Document document = null;
            if (response instanceof Vector) {
                final Vector<?> models = (Vector<?>) response;
                if (!models.objects.isEmpty() && models.objects.get(0) instanceof TLGen_VoipModel) {
                    document = ((TLGen_VoipModel) models.objects.get(0)).document;
                }
            }
            if (document == null || document.size != WEIGHTS_SIZE) {
                failed("messages.getVoipModels gave no blob of " + WEIGHTS_SIZE + " bytes" + (error != null ? ": " + error.text : ""));
                return;
            }
            loadDocument(account, document);
        }));
    }

    private static void loadDocument(int account, TLRPC.Document document) {
        final String name = FileLoader.getAttachFileName(document);
        final NotificationCenter center = NotificationCenter.getInstance(account);
        final NotificationCenter.NotificationCenterDelegate[] observer = new NotificationCenter.NotificationCenterDelegate[1];
        observer[0] = (id, acc, args) -> {
            if (args.length < 1 || !name.equals(args[0])) {
                return;
            }
            center.removeObserver(observer[0], NotificationCenter.fileLoaded);
            center.removeObserver(observer[0], NotificationCenter.fileLoadFailed);
            if (id == NotificationCenter.fileLoadFailed) {
                failed("download failed");
                return;
            }
            final File loaded = args.length > 1 && args[1] instanceof File ? (File) args[1] : FileLoader.getInstance(account).getPathToAttach(document, true);
            Utilities.globalQueue.postRunnable(() -> {
                final boolean saved = save(loaded);
                AndroidUtilities.runOnUIThread(() -> {
                    if (saved) {
                        verifiedPath = weightsFile().getAbsolutePath();
                        FileLog.d("OpusDred: weights saved");
                        downloadEnded();
                    } else {
                        failed("the downloaded file is not the blob");
                    }
                });
            });
        };
        center.addObserver(observer[0], NotificationCenter.fileLoaded);
        center.addObserver(observer[0], NotificationCenter.fileLoadFailed);
        downloadCleanup = () -> {
            center.removeObserver(observer[0], NotificationCenter.fileLoaded);
            center.removeObserver(observer[0], NotificationCenter.fileLoadFailed);
        };
        // cache type 1: kept by FileLoader in the cache, whatever the auto-download settings say
        FileLoader.getInstance(account).loadFile(document, null, FileLoader.PRIORITY_HIGH, 1);
    }

    // Copies a checked blob out of the cache (Clear Cache leaves it): to a temporary file, then renamed
    private static boolean save(File loaded) {
        if (!isTheBlob(loaded)) {
            return false;
        }
        final File dir = weightsDir();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return false;
        }
        final File target = weightsFile();
        final File temp = new File(dir, target.getName() + ".tmp");
        try (InputStream in = new FileInputStream(loaded); FileOutputStream out = new FileOutputStream(temp)) {
            final byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            out.getFD().sync();
        } catch (Exception e) {
            FileLog.e(e);
            temp.delete();
            return false;
        }
        if (!isTheBlob(temp) || !temp.renameTo(target)) {
            temp.delete();
            return false;
        }
        markSaved(target);
        loaded.delete();
        return true;
    }
}
