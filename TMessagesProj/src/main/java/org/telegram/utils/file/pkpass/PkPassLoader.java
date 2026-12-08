package org.telegram.utils.file.pkpass;

import android.graphics.Bitmap;
import android.text.TextUtils;
import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Parses downloaded .pkpass documents off the UI thread and keeps a few recent results.
 */
public class PkPassLoader {

    /** parsed passes are bounded by the memory of their bitmaps, not by count */
    private static final int CACHE_BYTES = 24 * 1024 * 1024;
    private static final int MAX_FAILED = 512;

    private static DispatchQueue queue;
    private static final LruCache<Long, PkPass> cache = new LruCache<Long, PkPass>(CACHE_BYTES) {
        @Override
        protected int sizeOf(Long key, PkPass pass) {
            return Math.max(1, bytes(pass.icon) + bytes(pass.logo) + bytes(pass.strip) + bytes(pass.thumbnail) + bytes(pass.background) + bytes(pass.footer) + bytes(pass.barcode));
        }
    };
    /** documents that are not valid passes, kept apart so a large cache does not push them out */
    private static final LinkedHashMap<Long, Boolean> failed = new LinkedHashMap<Long, Boolean>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > MAX_FAILED;
        }
    };
    private static final HashMap<Long, ArrayList<Runnable>> pending = new HashMap<>();
    /** load() called again while a parse was pending: the file may have appeared after that parse looked for it */
    private static final HashSet<Long> recheck = new HashSet<>();

    private static int bytes(Bitmap bitmap) {
        return bitmap == null ? 0 : bitmap.getAllocationByteCount();
    }

    /** the pkpass_preview_disabled kill switch from the app config */
    public static boolean isDisabled(int account) {
        return MessagesController.getInstance(account).config.pkpassPreviewDisabled.get();
    }

    /** a pass small enough to be previewed, with previews allowed; known from the document before it is downloaded */
    public static boolean canPreview(int account, TLRPC.Document document) {
        return !isDisabled(account) && isPkPass(document) && document.size > 0 && document.size <= PkPassParser.MAX_ARCHIVE_SIZE && !failed.containsKey(document.id);
    }

    /** the pass could not be laid out or drawn: show the plain document from now on */
    public static void markFailed(long documentId) {
        cache.remove(documentId);
        failed.put(documentId, Boolean.TRUE);
    }

    public static boolean isPkPass(TLRPC.Document document) {
        if (document == null) {
            return false;
        }
        if ("application/vnd.apple.pkpass".equalsIgnoreCase(document.mime_type)) {
            return true;
        }
        String name = FileLoader.getDocumentFileName(document);
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".pkpass");
    }

    /** parsed pass, or null when not loaded yet or failed */
    public static PkPass get(long documentId) {
        return cache.get(documentId);
    }

    public static boolean isFailed(long documentId) {
        return failed.containsKey(documentId);
    }

    /**
     * Parses the document of the message if its file is on disk. onDone runs on the UI thread
     * when a result (pass or failure) appears in the cache; not called when the file is missing.
     */
    public static void load(int account, MessageObject messageObject, Runnable onDone) {
        final TLRPC.Document document = messageObject.getDocument();
        if (document == null) {
            return;
        }
        final long id = document.id;
        if (isDisabled(account) || cache.get(id) != null || failed.containsKey(id)) {
            return;
        }
        ArrayList<Runnable> callbacks = pending.get(id);
        if (callbacks != null) {
            if (onDone != null) {
                callbacks.add(onDone);
            }
            recheck.add(id);
            return;
        }
        callbacks = new ArrayList<>();
        if (onDone != null) {
            callbacks.add(onDone);
        }
        pending.put(id, callbacks);

        final TLRPC.Message message = messageObject.messageOwner;
        final String lang = LocaleController.getInstance().getCurrentLocale().getLanguage();
        final float density = AndroidUtilities.density;
        if (queue == null) {
            queue = new DispatchQueue("pkpass");
        }
        queue.postRunnable(() -> {
            File file = null;
            if (message != null && !TextUtils.isEmpty(message.attachPath)) {
                File f = new File(message.attachPath);
                if (f.exists()) {
                    file = f;
                }
            }
            if (file == null) {
                File f = FileLoader.getInstance(account).getPathToMessage(message);
                if (f != null && f.exists()) {
                    file = f;
                }
            }
            if (file == null) {
                AndroidUtilities.runOnUIThread(() -> {
                    ArrayList<Runnable> list = pending.remove(id);
                    if (recheck.remove(id)) {
                        // e.g. the download finished while this parse was looking for the file
                        if (list == null || list.isEmpty()) {
                            load(account, messageObject, null);
                        } else {
                            for (Runnable r : list) {
                                load(account, messageObject, r);
                            }
                        }
                    }
                });
                return;
            }
            PkPass result;
            try {
                PkPass pass = PkPassParser.parse(file, lang, density);
                if (pass.background != null) {
                    // Wallet shows the background image blurred
                    Bitmap blurred = pass.background.copy(Bitmap.Config.ARGB_8888, true);
                    if (blurred != null) {
                        Utilities.stackBlurBitmap(blurred, Math.max(4, Math.max(blurred.getWidth(), blurred.getHeight()) / 24));
                        pass.background.recycle();
                        pass.background = blurred;
                    }
                }
                result = pass;
            } catch (PkPassParser.PkPassException e) {
                FileLog.d("pkpass: " + e.getMessage());
                result = null;
            } catch (Throwable e) {
                FileLog.e(e);
                result = null;
            }
            final PkPass finalResult = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (finalResult != null) {
                    cache.put(id, finalResult);
                }
                if (cache.get(id) == null) {
                    // not a pass, or too large for the cache: parsing it again would loop
                    failed.put(id, Boolean.TRUE);
                }
                recheck.remove(id);
                ArrayList<Runnable> list = pending.remove(id);
                if (list != null) {
                    for (Runnable r : list) {
                        r.run();
                    }
                }
            });
        });
    }
}
