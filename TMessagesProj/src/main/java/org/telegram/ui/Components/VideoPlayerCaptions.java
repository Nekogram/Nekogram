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
import org.telegram.messenger.MessagesController;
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
 * the word being said highlighted as in a story's captions.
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
    private static final float TEXT_DP = 16;

    /** The user wants captions on videos (one setting for all of them). */
    public static boolean isWanted() {
        return MessagesController.getGlobalMainSettings().getBoolean(PREF, false);
    }

    private static void setWanted(boolean wanted) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(PREF, wanted).apply();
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
     * it's needed). Null: none.
     */
    public void setVideo(int account, StoryCaptions.Source source) {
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
            self[0] = captions = new StoryCaptions(source, 0, 0, () -> {
                if (captions != self[0]) return;
                // its language has a model: offered; started by itself only when wanted and with nothing to download
                if (isWanted() && captions.isModelReady()) start();
                host.onCaptionsStateChanged();
            });
            if (captions.isAvailable() && isWanted() && captions.isModelReady()) start(); // heard before
        }
        host.onCaptionsStateChanged();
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
        engine.setPosition(host::getVideoPosition);
        engine.setLookahead(LOOKAHEAD_CHUNKS);
        final TextPaint linePaint = new TextPaint(textView.getPaint());
        final float lineWidth = (host.getContainer().getWidth() > 0 ? host.getContainer().getWidth() : AndroidUtilities.displaySize.x) - dp(32) - textView.getPaddingLeft() - textView.getPaddingRight();
        engine.setLine(text -> linePaint.measureText(text, 0, text.length()), lineWidth * .96f);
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

    private void createView() {
        if (textView != null) {
            if (textView.getParent() == null) host.getContainer().addView(textView, host.getCaptionsViewIndex(), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 0, 16, 0));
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
        textView.setMaxLines(3);
        if (Build.VERSION.SDK_INT >= 23) textView.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        textView.setPadding(dp(7), dp(7), dp(7), dp(7));
        textView.setFrameColor(0x7f000000); // white text on a dark frame, as dark as the player's controls
        textView.setTextColor(Color.WHITE);
        textView.setTallFrame(true);
        textView.setAlpha(0f);
        textView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        host.getContainer().addView(textView, host.getCaptionsViewIndex(), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 16, 0, 16, 0));
    }

    /** The caption of the video's moment (asking for it to be made, if it isn't yet), in its place. */
    private void update() {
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
        final float y = host.getCaptionsBottom() - dp(8) - textView.getHeight();
        if (textView.getTranslationY() != y) textView.setTranslationY(y);
    }
}
