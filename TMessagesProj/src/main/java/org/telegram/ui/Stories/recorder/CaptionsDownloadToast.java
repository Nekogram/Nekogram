package org.telegram.ui.Stories.recorder;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.Bulletin;

/**
 * The toast of a speech model being downloaded (a video's captions, a voice message transcribed on the device):
 * "Downloading Russian Model…" over "12.4 MB / 35.6 MB" (updating), a looping download arrow, and Undo.
 */
public class CaptionsDownloadToast {

    private final Context context;
    private final FrameLayout container;
    private final BaseFragment fragment;
    private final Theme.ResourcesProvider resourcesProvider;
    private final String language;
    private final Runnable onUndo;
    private Bulletin.TwoLineAnimatedLottieLayout layout;
    private Bulletin bulletin;

    /** {@code onUndo}: the captions aren't wanted after all (the model goes on downloading: it's kept for the next time). */
    public CaptionsDownloadToast(Context context, FrameLayout container, Theme.ResourcesProvider resourcesProvider, String language, Runnable onUndo) {
        this.context = context;
        this.container = container;
        this.fragment = null;
        this.resourcesProvider = resourcesProvider;
        this.language = language;
        this.onUndo = onUndo;
    }

    /** Shown over {@code fragment} (its bulletin container), e.g. the chat a voice message is transcribed in. */
    public CaptionsDownloadToast(BaseFragment fragment, String language, Runnable onUndo) {
        this.context = fragment.getContext();
        this.container = null;
        this.fragment = fragment;
        this.resourcesProvider = fragment.getResourceProvider();
        this.language = language;
        this.onUndo = onUndo;
    }

    /** As {@link StoryCaptions.Listener#onDownload}. */
    public void update(boolean downloading, long read, long total) {
        if (!downloading) {
            hide();
            return;
        }
        final boolean first = layout == null;
        if (first) {
            layout = new Bulletin.TwoLineAnimatedLottieLayout(context, resourcesProvider);
            layout.imageView.setAutoRepeat(true);
            layout.setAnimation(R.raw.download_progress, 32, 32);
            layout.imageView.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
            layout.titleTextView.setText(LocaleController.formatString(R.string.StoryCaptionsDownloading, language));
            layout.setButton(new Bulletin.UndoButton(context, true, resourcesProvider).setUndoAction(() -> {
                bulletin = null;
                layout = null;
                onUndo.run();
            }));
            bulletin = fragment != null ? Bulletin.make(fragment, layout, -1) : Bulletin.make(container, layout, -1);
        }
        if (total > 0) {
            layout.setSubtitle(LocaleController.formatString(R.string.StoryCaptionsDownloadingSize, AndroidUtilities.formatFileSize(Math.min(read, total)), AndroidUtilities.formatFileSize(total)), !first);
        }
        if (first) {
            bulletin.show(true);
        }
    }

    public void hide() {
        layout = null;
        if (bulletin != null) {
            bulletin.hide();
            bulletin = null;
        }
    }
}
