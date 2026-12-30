package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.FileStreamLoadOperation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Dictation.DictationAsr;
import org.telegram.ui.Stories.recorder.StoryCaptions;

import java.io.File;
import java.util.ArrayList;

/**
 * Live captions drawn directly over auto-playing videos inside {@link org.telegram.ui.Cells.ChatMessageCell}.
 *
 * Runs at most {@link #MAX_ACTIVE} (2) concurrent {@link StoryCaptions} instances at a time, sharing the loaded
 * {@link DictationAsr} model weights in RAM (read-only, reference-counted). Only starts when a speech model is
 * already downloaded (never triggers a background download) and {@link VideoPlayerCaptions#isChatAutoplayWanted()}
 * is true (On by default until the user explicitly turns live captions Off in the video player).
 */
public final class ChatAutoplayCaptions {

    private static final int MAX_ACTIVE = 2;
    private static final int LINES = 2;
    private static final float TEXT_DP = 12.5f;
    private static final long STALE_MS = 1500;
    private static final long DWELL_MS = 350; // wait before decoding/LID so fast-scrolled videos waste zero battery

    private static final ArrayList<Slot> active = new ArrayList<>(MAX_ACTIVE);
    private static final java.util.WeakHashMap<View, Pending> pending = new java.util.WeakHashMap<>();
    private static volatile int foregroundTranscriptions;
    private static boolean powerSaveCached;
    private static long powerSaveCheckedMs;
    private static TextPaint textPaint;
    private static Paint bgPaint;
    private static final RectF bgRect = new RectF();

    private static boolean isPowerSaveMode(long now) {
        if (Build.VERSION.SDK_INT < 21) return false;
        if (now - powerSaveCheckedMs >= 2000) {
            powerSaveCheckedMs = now;
            try {
                final PowerManager pm = (PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
                powerSaveCached = pm != null && pm.isPowerSaveMode();
            } catch (Throwable ignore) {
                powerSaveCached = false;
            }
        }
        return powerSaveCached;
    }

    /** Max concurrent autoplay captioning instances for this device: 2 on HIGH, 1 on AVERAGE, 0 (off) on LOW. */
    private static int maxActiveForDevice() {
        final int perf = SharedConfig.getDevicePerformanceClass();
        if (perf == SharedConfig.PERFORMANCE_CLASS_LOW) return 0;
        return perf == SharedConfig.PERFORMANCE_CLASS_HIGH ? MAX_ACTIVE : 1;
    }

    private static final class Pending {
        String key;
        long firstSeenMs;
        long lastSeenMs;
    }

    /** Called by {@link DictationAsr} while a user-initiated voice transcription is running so autoplay yields CPU cores. */
    public static void setForegroundTranscribing(boolean busy) {
        if (busy) {
            foregroundTranscriptions++;
        } else {
            foregroundTranscriptions = Math.max(0, foregroundTranscriptions - 1);
        }
    }

    private static final class Slot {
        final View cell;
        final int account;
        final MessageObject message;
        final String key; // account|dialogId|msgId|filePath
        StoryCaptions captions;
        ArrayList<StoryCaptions.Segment> segments;
        boolean started;
        boolean markedShown;
        long lastProgressMs;
        long lastDrawMs;
        float lineWidth;
        String layoutText;
        float layoutWidth;
        StaticLayout layout;
        float alpha;
        long lastAlphaMs;

        Slot(View cell, int account, MessageObject message, String key) {
            this.cell = cell;
            this.account = account;
            this.message = message;
            this.key = key;
            this.lastDrawMs = SystemClock.uptimeMillis();
            this.lastAlphaMs = this.lastDrawMs;
        }

        void destroy() {
            if (captions != null) {
                captions.destroy();
                captions = null;
            }
            segments = null;
            started = false;
            layout = null;
            layoutText = null;
        }
    }

    private ChatAutoplayCaptions() {}

    private static void ensurePaints() {
        if (textPaint == null) {
            textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(dp(TEXT_DP));
            textPaint.setTypeface(AndroidUtilities.bold());
        }
        if (bgPaint == null) {
            bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgPaint.setColor(0x88000000);
        }
    }

    /** Stops and destroys all active chat autoplay caption instances (e.g. when user turns captions Off in player). */
    public static void stopAll() {
        pending.clear();
        for (int i = active.size() - 1; i >= 0; i--) {
            final Slot s = active.remove(i);
            s.destroy();
            if (s.cell.isAttachedToWindow()) {
                s.cell.invalidate();
            }
        }
    }

    /** Releases any slot held by {@code cell} (detach, recycle, or video stopped). */
    public static void unbind(View cell) {
        pending.remove(cell);
        for (int i = active.size() - 1; i >= 0; i--) {
            if (active.get(i).cell == cell) {
                active.remove(i).destroy();
            }
        }
    }

    private static void pruneStale(long now) {
        for (int i = active.size() - 1; i >= 0; i--) {
            final Slot s = active.get(i);
            if (!s.cell.isAttachedToWindow() || now - s.lastDrawMs > STALE_MS) {
                active.remove(i).destroy();
            }
        }
    }

    private static Slot findSlot(View cell) {
        for (int i = 0; i < active.size(); i++) {
            final Slot s = active.get(i);
            if (s.cell == cell) return s;
        }
        return null;
    }

    /**
     * Called from {@link org.telegram.ui.Cells.ChatMessageCell} while drawing a video bubble.
     * Binds/updates the caption engine (if eligible and a slot is available) and draws the current subtitle pill.
     */
    public static void draw(
        View cell,
        Canvas canvas,
        int account,
        MessageObject message,
        AnimatedFileDrawable animation,
        ImageReceiver photoImage,
        int bottomMarginDp
    ) {
        if (cell == null || canvas == null || message == null || animation == null || photoImage == null) {
            if (cell != null) unbind(cell);
            return;
        }
        final long now = SystemClock.uptimeMillis();
        final int maxActive = maxActiveForDevice();
        if (maxActive <= 0
            || isPowerSaveMode(now)
            || !VideoPlayerCaptions.isChatAutoplayWanted()
            || !DictationAsr.isLocalTranscriptionAvailable(account)
            || !DictationAsr.anyDownloaded()
            || photoImage.getImageWidth() < dp(140)
            || photoImage.getImageHeight() < dp(100)) {
            unbind(cell);
            return;
        }
        if (!animation.hasBitmap()) {
            return; // wait for first decoded frame without destroying an existing slot
        }

        final TLRPC.Document doc = message.getDocument();
        final long docId = doc != null ? doc.id : 0;
        final String key = account + "|" + message.getDialogId() + "|" + message.getId() + "|" + docId;
        Slot slot = findSlot(cell);
        if (slot != null && !key.equals(slot.key)) {
            unbind(cell);
            slot = null;
        }
        if (slot == null) {
            if (!animation.isRunning() || foregroundTranscriptions > 0) {
                return;
            }
            Pending p = pending.get(cell);
            if (p == null || !key.equals(p.key) || now - p.lastSeenMs > DWELL_MS) {
                p = new Pending();
                p.key = key;
                p.firstSeenMs = now;
                p.lastSeenMs = now;
                pending.put(cell, p);
                return;
            }
            p.lastSeenMs = now;
            if (now - p.firstSeenMs < DWELL_MS) {
                return;
            }
            pruneStale(now);
            if (active.size() >= maxActive) {
                return; // cap at 2 (HIGH) or 1 (AVERAGE) concurrent captioning instances
            }
            final StoryCaptions.Source source = resolveSource(account, message, doc, animation);
            if (source == null) {
                return;
            }
            pending.remove(cell);
            slot = createSlot(cell, account, message, docId, source, key, Math.max(0, animation.getCurrentProgressMs()));
            if (slot == null) return;
            active.add(slot);
        }

        slot.lastDrawMs = now;
        slot.lastProgressMs = Math.max(0, animation.getCurrentProgressMs());

        ensurePaints();
        final float maxTextWidth = Math.max(dp(60), photoImage.getImageWidth() - dp(32));
        if (slot.captions != null) {
            if (Math.abs(maxTextWidth - slot.lineWidth) > dp(4)) {
                slot.lineWidth = maxTextWidth;
                final TextPaint measurePaint = new TextPaint(textPaint);
                slot.captions.setLines(text -> measurePaint.measureText(text, 0, text.length()), maxTextWidth * 0.96f, LINES);
            }
            if (slot.started) {
                slot.captions.isPendingAt(slot.lastProgressMs);
            }
        }

        StoryCaptions.Segment cur = null;
        final ArrayList<StoryCaptions.Segment> segs = slot.segments;
        if (segs != null) {
            final long ms = slot.lastProgressMs;
            for (int i = 0; i < segs.size(); i++) {
                final StoryCaptions.Segment s = segs.get(i);
                if (ms >= s.start && ms < s.end) {
                    cur = s;
                    break;
                }
            }
        }

        final String text = cur != null && !TextUtils.isEmpty(cur.text) ? cur.text.toString().trim() : null;
        final boolean show = !TextUtils.isEmpty(text);
        if (show && !slot.markedShown) {
            slot.markedShown = true;
            VideoPlayerCaptions.markAutoplayShown(account, message);
        }

        final float dt = Math.min(50, Math.max(0, now - slot.lastAlphaMs));
        slot.lastAlphaMs = now;
        if (show) {
            slot.alpha = Math.min(1f, slot.alpha + dt / 120f);
        } else {
            slot.alpha = Math.max(0f, slot.alpha - dt / 180f);
        }

        if (show && (!TextUtils.equals(text, slot.layoutText) || Math.abs(maxTextWidth - slot.layoutWidth) > dp(2))) {
            slot.layoutText = text;
            slot.layoutWidth = maxTextWidth;
            slot.layout = buildLayout(text, (int) Math.ceil(maxTextWidth));
        }

        if (slot.alpha <= 0.01f || slot.layout == null) {
            return;
        }

        final StaticLayout layout = slot.layout;
        float contentW = 0;
        final int lineCount = Math.min(layout.getLineCount(), LINES + 1);
        for (int i = 0; i < lineCount; i++) {
            contentW = Math.max(contentW, layout.getLineWidth(i));
        }
        final int contentH = layout.getLineBottom(lineCount - 1);
        final float padX = dp(8);
        final float padY = dp(4);
        final float pillW = Math.min(photoImage.getImageWidth() - dp(16), contentW + padX * 2);
        final float pillH = contentH + padY * 2;
        final float cx = photoImage.getImageX() + photoImage.getImageWidth() * 0.5f;
        final float bottom = photoImage.getImageY() + photoImage.getImageHeight() - dp(bottomMarginDp);
        final float top = bottom - pillH;
        if (top < photoImage.getImageY() + dp(4)) {
            return;
        }

        bgRect.set(cx - pillW * 0.5f, top, cx + pillW * 0.5f, bottom);
        final int saved = canvas.save();
        canvas.clipRect(
            photoImage.getImageX(),
            photoImage.getImageY(),
            photoImage.getImageX() + photoImage.getImageWidth(),
            photoImage.getImageY() + photoImage.getImageHeight()
        );
        final int prevBgAlpha = bgPaint.getAlpha();
        final int prevTextAlpha = textPaint.getAlpha();
        bgPaint.setAlpha(Utilities.clamp((int) (0x88 * slot.alpha), 255, 0));
        textPaint.setAlpha(Utilities.clamp((int) (255 * slot.alpha), 255, 0));
        canvas.drawRoundRect(bgRect, dp(7), dp(7), bgPaint);
        canvas.translate(cx - layout.getWidth() * 0.5f, top + padY);
        layout.draw(canvas);
        bgPaint.setAlpha(prevBgAlpha);
        textPaint.setAlpha(prevTextAlpha);
        canvas.restoreToCount(saved);
    }

    private static boolean isCompleteLocalFile(File file) {
        if (file == null || !file.exists() || file.length() <= 0) return false;
        final String name = file.getName();
        return !name.endsWith(".temp") && !name.endsWith(".preload");
    }

    private static StoryCaptions.Source resolveSource(int account, MessageObject message, TLRPC.Document doc, AnimatedFileDrawable animation) {
        try {
            // Telegram writes partial downloads to .temp and renames to .mp4 only when complete.
            // Checking !endsWith(".temp") works for multi-quality videos too (where animation.getFilePath()
            // is a complete 480p/720p file smaller than message.getDocument().size).
            final File animFile = animation.getFilePath();
            if (isCompleteLocalFile(animFile)) {
                return StoryCaptions.fromFile(animFile);
            }
            final File msgFile = FileLoader.getInstance(account).getPathToMessage(message.messageOwner);
            if (isCompleteLocalFile(msgFile)) {
                return StoryCaptions.fromFile(msgFile);
            }
            if (doc != null && message.canStreamVideo()) {
                final android.net.Uri uri = FileStreamLoadOperation.prepareUri(account, doc, message);
                if (uri != null) {
                    return StoryCaptions.fromStream(uri);
                }
            }
        } catch (Throwable ignore) {}
        return null;
    }

    private static Slot createSlot(View cell, int account, MessageObject message, long docId, StoryCaptions.Source source, String key, long initialProgressMs) {
        final Slot slot = new Slot(cell, account, message, key);
        slot.lastProgressMs = initialProgressMs;
        FileLog.d("Dictation: captions: autoplay bind " + key + " (" + (source.streamed() ? "tg" : "file") + "), active=" + (active.size() + 1));
        final StoryCaptions[] engineRef = new StoryCaptions[1];
        engineRef[0] = slot.captions = new StoryCaptions(
            source,
            () -> slot.lastProgressMs,
            VideoPlayerCaptions.heardIn(message, docId),
            heard -> VideoPlayerCaptions.keepHeard(account, message, docId, heard),
            () -> {
                if (slot.captions != engineRef[0]) return;
                // Only start if the model for the detected language is ALREADY downloaded/loaded (never auto-download).
                if (!VideoPlayerCaptions.isChatAutoplayWanted() || !engineRef[0].isModelReady()) {
                    unbind(cell);
                    return;
                }
                if (slot.started) return;
                slot.started = true;
                engineRef[0].start(0, 0, new StoryCaptions.Listener() {
                    @Override
                    public void onDownload(boolean downloading, long read, long total) {}

                    @Override
                    public void onSegments(ArrayList<StoryCaptions.Segment> segments, boolean done) {
                        if (slot.captions != engineRef[0]) return;
                        slot.segments = segments;
                        if (slot.cell.isAttachedToWindow()) {
                            slot.cell.invalidate();
                        }
                    }

                    @Override
                    public void onFailed() {
                        if (slot.captions == engineRef[0]) {
                            unbind(cell);
                        }
                    }
                });
            }
        );
        slot.captions.setLookahead(0); // current chunk only during chat autoplay
        slot.captions.setContext(DictationAsr.contextFor(account, message.getDialogId(), message));
        final StoryCaptions.Store store = VideoPlayerCaptions.createStore(account, message, docId);
        if (store != null) {
            slot.captions.setStore(store);
        }
        return slot;
    }

    private static StaticLayout buildLayout(String text, int maxWidth) {
        if (Build.VERSION.SDK_INT >= 23) {
            return StaticLayout.Builder.obtain(text, 0, text.length(), textPaint, maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setMaxLines(LINES + 1)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build();
        }
        return new StaticLayout(text, textPaint, maxWidth, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
    }
}
