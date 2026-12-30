package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Color;
import android.os.Build;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.Paint.Views.EditTextOutline;
import org.telegram.ui.Dictation.DictationAsr;
import org.telegram.ui.Stories.recorder.CaptionsDownloadToast;
import org.telegram.ui.Stories.recorder.StoryCaptions;

import java.io.File;
import java.util.ArrayList;

/**
 * Live captions of a video being watched (the media viewer's player), made on the device as the captions of a story's
 * video are ({@link StoryCaptions}: the speech is recognized where the video is, and follows a seek).
 *
 * They're offered only for a video whose language was heard and has a speech model ({@link #isAvailable}). Whether
 * they're wanted is one setting for all videos: the next video in a language with a model here starts with captions
 * by itself. A language whose model isn't on the device downloads nothing by itself: the captions wait, off, for the
 * user to turn them on ({@link #toggle}), and the model downloads then.
 *
 * The caption of the video's moment is shown centred, above whatever is at the bottom ({@link Host#getCaptionsBottom}),
 * the word being said highlighted as in a story's captions: up to two lines of what is said together.
 *
 * The language heard in a message's video is kept with the message ({@link TLRPC.Message#videoSpeechLanguage}): opened
 * again, its captions start with no hearing first.
 */
public class VideoPlayerCaptions {

    public interface Host {
        /** Where the captions are drawn (the viewer's container) and toasts shown. */
        FrameLayout getContainer();
        Theme.ResourcesProvider getResourcesProvider();
        /** The video's position now, ms. */
        long getVideoPosition();
        /** The y in the container the captions end above: the media's own caption, the player's controls, the screen's bottom. */
        float getCaptionsBottom();
        /** Where among the container's children the captions go (−1: on top): under what must stay over them. */
        int getCaptionsViewIndex();
        /** {@link #isAvailable} or {@link #isActive} changed: the menu item shows it. */
        void onCaptionsStateChanged();
    }

    private static final String PREF = "asr_video_captions";
    private static final String PREF_EXPLICIT = "asr_video_captions_explicit";
    private static final float TEXT_DP = 16;
    private static final int LINES = 2; // of one caption
    private static final float MAX_LINE_DP = 460; // a wide screen (unfolded, landscape): lines still read at a glance

    // Recent messages that actually showed live captions during chat autoplay (up to 16): opening any of them
    // in the player enables live captions there too unless the user explicitly turned captions off in the player.
    private static final java.util.LinkedHashSet<String> AUTOPLAY_SHOWN = new java.util.LinkedHashSet<>();

    /** The user wants captions on videos in the player (default Off until toggled On). */
    public static boolean isWanted() {
        return MessagesController.getGlobalMainSettings().getBoolean(PREF, false);
    }

    /** Auto-playing videos in chat bubbles show live captions by default until the user explicitly turns them Off in the player. */
    public static boolean isChatAutoplayWanted() {
        final android.content.SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        return !prefs.getBoolean(PREF_EXPLICIT, false) || prefs.getBoolean(PREF, false);
    }

    private static void setWanted(boolean wanted) {
        MessagesController.getGlobalMainSettings().edit()
            .putBoolean(PREF, wanted)
            .putBoolean(PREF_EXPLICIT, true)
            .apply();
        if (!wanted) {
            AUTOPLAY_SHOWN.clear();
            ChatAutoplayCaptions.stopAll();
        }
    }

    private static String autoplayKey(int account, MessageObject message) {
        if (message == null || message.messageOwner == null) return null;
        return account + "|" + message.getDialogId() + "|" + message.getId();
    }

    /** Records that {@code message} displayed live captions during chat autoplay, so opening it in the player enables them too. */
    public static void markAutoplayShown(int account, MessageObject message) {
        final String key = autoplayKey(account, message);
        if (key == null) return;
        synchronized (AUTOPLAY_SHOWN) {
            AUTOPLAY_SHOWN.remove(key);
            AUTOPLAY_SHOWN.add(key);
            while (AUTOPLAY_SHOWN.size() > 16) {
                final java.util.Iterator<String> it = AUTOPLAY_SHOWN.iterator();
                it.next();
                it.remove();
            }
        }
    }

    public static boolean wasAutoplayShown(int account, MessageObject message) {
        final String key = autoplayKey(account, message);
        if (key == null) return false;
        synchronized (AUTOPLAY_SHOWN) {
            return AUTOPLAY_SHOWN.contains(key);
        }
    }

    private final Host host;
    private StoryCaptions captions;
    private String video; // its source's key
    private boolean active;
    private CaptionsDownloadToast toast;
    private EditTextOutline textView;
    private ArrayList<StoryCaptions.Segment> segments;
    private StoryCaptions.Segment current;
    private boolean shown;
    private float lineWidth;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!active || textView == null || !textView.isAttachedToWindow()) return;
            update();
            textView.postOnAnimation(this);
        }
    };

    public VideoPlayerCaptions(Host host) {
        this.host = host;
    }

    // the chunk the video is in and the one after it: an hour of video isn't captioned for the minute watched
    private static final int LOOKAHEAD_CHUNKS = 1;

    /**
     * The video being watched: a file on the device, or one being streamed (its audio is read through the loader as
     * it's needed), of {@code message} (where the language heard in it is kept; null: a video of no message). Null:
     * none.
     */
    public void setVideo(int account, StoryCaptions.Source source, MessageObject message) {
        if (source != null && !DictationAsr.isLocalTranscriptionAvailable(account)) source = null;
        final String key = source == null ? null : source.key();
        if (TextUtils.equals(key, video)) return;
        stop();
        if (captions != null) {
            captions.destroy();
            captions = null;
        }
        video = key;
        if (source != null) {
            final StoryCaptions[] self = new StoryCaptions[1];
            final long document = message != null && message.getDocument() != null ? message.getDocument().id : 0;
            final boolean autoStart = isWanted() || (isChatAutoplayWanted() && wasAutoplayShown(account, message));
            self[0] = captions = new StoryCaptions(source, host::getVideoPosition, heardIn(message, document), heard -> keepHeard(account, message, document, heard), () -> {
                if (captions != self[0]) return;
                // its language has a model: offered; started by itself when wanted (or handed off from chat autoplay) and nothing to download
                if (autoStart && captions.isModelReady()) start();
                host.onCaptionsStateChanged();
            });
            captions.setLookahead(LOOKAHEAD_CHUNKS);
            if (message != null) {
                captions.setContext(DictationAsr.contextFor(account, message.getDialogId(), message));
            }
            final StoryCaptions.Store store = createStore(account, message, document);
            if (store != null) captions.setStore(store);
        }
        host.onCaptionsStateChanged();
    }

    /** What is heard in {@code message}'s video ({@code document}) can be kept with it (a message on the server). */
    static boolean isKept(MessageObject message, long document) {
        return message != null && message.messageOwner != null && document != 0 && message.getId() > 0 && !message.scheduled;
    }

    static StoryCaptions.Store createStore(int account, MessageObject message, long document) {
        if (!isKept(message, document)) return null;
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final long dialogId = message.getDialogId();
        final int id = message.getId();
        return new StoryCaptions.Store() {
            @Override
            public void load(Utilities.Callback<ArrayList<StoryCaptions.Kept>> done) {
                storage.loadVideoCaptions(dialogId, id, document, done);
            }

            @Override
            public void save(StoryCaptions.Kept chunk) {
                storage.saveVideoCaption(dialogId, id, document, chunk);
            }
        };
    }

    // Bumped by "Delete all local transcriptions": what was heard before it ("<document>|<epoch>|<heard>"), in messages
    // already in memory too, is not used, and is heard again.
    private static final String EPOCH_KEY = "videoCaptionsEpoch";

    private static int epoch() {
        return MessagesController.getGlobalMainSettings().getInt(EPOCH_KEY, 0);
    }

    /** What was heard in videos (their languages, their captions) is forgotten: each is heard again when it's played. */
    public static void forgetHeard() {
        MessagesController.getGlobalMainSettings().edit().putInt(EPOCH_KEY, epoch() + 1).apply();
        StoryCaptions.forgetHeard();
        AUTOPLAY_SHOWN.clear();
        ChatAutoplayCaptions.stopAll();
    }

    /** What was heard in {@code message}'s video ({@code document}) before, or null. */
    static String heardIn(MessageObject message, long document) {
        if (!isKept(message, document)) return null;
        final String kept = message.messageOwner.videoSpeechLanguage;
        final String prefix = document + "|" + epoch() + "|";
        return kept != null && kept.startsWith(prefix) ? kept.substring(prefix.length()) : null;
    }

    /** What was heard in {@code message}'s video ({@code document}), kept with the message: not heard again next time. */
    static void keepHeard(int account, MessageObject message, long document, String heard) {
        if (!isKept(message, document)) return;
        final String kept = document + "|" + epoch() + "|" + heard;
        if (kept.equals(message.messageOwner.videoSpeechLanguage)) return;
        message.messageOwner.videoSpeechLanguage = kept;
        MessagesStorage.getInstance(account).updateMessageCustomParams(message.getDialogId(), message.messageOwner);
    }

    /** Speech in a language a speech model knows was heard in the video: live captions are offered. */
    public boolean isAvailable() {
        return captions != null && captions.isAvailable();
    }

    /** Captions are being made and shown. */
    public boolean isActive() {
        return active;
    }

    /** The menu item was pressed: on (the model downloading if it isn't here) or off, for this and the next videos. */
    public void toggle() {
        if (!isAvailable()) return;
        if (active) {
            setWanted(false);
            stop();
        } else {
            setWanted(true);
            start();
        }
        host.onCaptionsStateChanged();
    }

    private void start() {
        if (active || captions == null || !captions.isAvailable()) return;
        active = true;
        createView();
        final StoryCaptions engine = captions;
        lineWidth = 0; // this engine's lines: set now
        updateLineWidth();
        toast = new CaptionsDownloadToast(textView.getContext(), host.getContainer(), host.getResourcesProvider(), engine.languageName(), () -> {
            // not after all: off, as if the item was pressed again
            if (captions == engine && active) toggle();
        });
        final CaptionsDownloadToast thisToast = toast;
        engine.start(0, 0, new StoryCaptions.Listener() {
            @Override
            public void onDownload(boolean downloading, long read, long total) {
                thisToast.update(downloading, read, total);
            }

            @Override
            public void onSegments(ArrayList<StoryCaptions.Segment> list, boolean done) {
                if (captions == engine) segments = list;
            }

            @Override
            public void onFailed() {
                if (captions != engine) return;
                stop();
                host.onCaptionsStateChanged();
            }
        });
        textView.removeCallbacks(tick);
        textView.postOnAnimation(tick);
    }

    private void stop() {
        if (captions != null) captions.stop();
        if (toast != null) {
            toast.hide();
            toast = null;
        }
        active = false;
        segments = null;
        current = null;
        if (textView != null) {
            textView.removeCallbacks(tick);
            textView.animate().cancel();
            textView.setAlpha(0f);
            shown = false;
        }
    }

    /** The viewer is closed. */
    public void destroy() {
        setVideoNull();
        if (textView != null) {
            AndroidUtilities.removeFromParent(textView);
            textView = null;
        }
    }

    private void setVideoNull() {
        stop();
        if (captions != null) {
            captions.destroy();
            captions = null;
        }
        video = null;
    }

    /** The captions' lines as wide as the container allows now (it turns, a foldable unfolds): the captions re-cut. */
    private void updateLineWidth() {
        final int width = host.getContainer().getWidth() > 0 ? host.getContainer().getWidth() : AndroidUtilities.displaySize.x;
        final float line = Math.min(width - dp(32), dp(MAX_LINE_DP)) - textView.getPaddingLeft() - textView.getPaddingRight();
        if (line == lineWidth || line <= 0) return;
        lineWidth = line;
        textView.setMaxWidth((int) Math.ceil(line) + textView.getPaddingLeft() + textView.getPaddingRight());
        final TextPaint linePaint = new TextPaint(textView.getPaint());
        if (captions != null) captions.setLines(text -> linePaint.measureText(text, 0, text.length()), line * .96f, LINES);
    }

    private void createView() {
        if (textView != null) {
            if (textView.getParent() == null) host.getContainer().addView(textView, host.getCaptionsViewIndex(), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 16, 0, 16, 0));
            return;
        }
        // a story's captions' own text view: its frame behind the lines, the word being said highlighted
        textView = new EditTextOutline(host.getContainer().getContext()) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                return false; // only shown
            }
        };
        textView.setEnabled(false);
        textView.setFocusable(false);
        textView.setClickable(false);
        textView.setBackgroundColor(Color.TRANSPARENT);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, TEXT_DP);
        textView.setTypeface(AndroidUtilities.bold());
        textView.setGravity(Gravity.CENTER);
        textView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        textView.setHorizontallyScrolling(false);
        textView.setMaxLines(LINES + 1); // a caption cut for two lines may break in three
        if (Build.VERSION.SDK_INT >= 23) {
            textView.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED); // two lines of about the same width
            textView.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        }
        textView.setPadding(dp(7), dp(7), dp(7), dp(7));
        textView.setFrameColor(0x7f000000); // white text on a dark frame, as dark as the player's controls
        textView.setTextColor(Color.WHITE);
        textView.setTallFrame(true);
        textView.setAlpha(0f);
        textView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        host.getContainer().addView(textView, host.getCaptionsViewIndex(), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 16, 0, 16, 0));
    }

    /** The caption of the video's moment (asking for it to be made, if it isn't yet), in its place. */
    private void update() {
        updateLineWidth();
        final long ms = host.getVideoPosition();
        if (captions != null) captions.isPendingAt(ms); // made where the video is first
        StoryCaptions.Segment now = null;
        if (segments != null) {
            for (int i = 0; i < segments.size(); ++i) {
                final StoryCaptions.Segment s = segments.get(i);
                if (ms >= s.start && ms < s.end) {
                    now = s;
                    break;
                }
            }
        }
        final boolean show = now != null && !TextUtils.isEmpty(now.text);
        if (show) {
            if (now != current || !TextUtils.equals(now.text, textView.getText())) {
                current = now;
                textView.setText(now.text);
            }
            textView.setSpokenWords(now.words);
            textView.setSpokenTime(ms);
        }
        if (show != shown) {
            shown = show;
            textView.animate().cancel();
            textView.animate().alpha(show ? 1f : 0f).setDuration(show ? 120 : 180).start();
        }
        // by its bottom (laid out at the container's): a caption of another number of lines is in place at once, not a
        // frame later when its new height is known
        final float y = host.getCaptionsBottom() - dp(8) - host.getContainer().getHeight();
        if (textView.getTranslationY() != y) textView.setTranslationY(y);
    }
}
