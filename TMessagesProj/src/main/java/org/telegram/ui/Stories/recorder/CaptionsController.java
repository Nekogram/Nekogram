package org.telegram.ui.Stories.recorder;

import static org.telegram.messenger.LocaleController.getString;

import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Layout;
import android.text.TextPaint;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Paint.Views.CaptionsView;
import org.telegram.ui.Components.Paint.Views.EditTextOutline;
import org.telegram.ui.Components.Paint.Views.EntityView;
import org.telegram.ui.Dictation.DictationAsr;

import java.io.File;
import java.util.ArrayList;

/**
 * The captions of a video in an editor — the story editor (PaintView) or a chat's video editor (LPhotoPaintView): hears
 * the video's language ({@link StoryCaptions}), makes the captions entity when the Captions widget is pressed (with the
 * toast of the model's download), and, while a caption is edited, shows the captions next to it ({@link CaptionSwitcher}).
 * The editor is its {@link Host}: it makes the entity's view its own way and gives the video.
 */
public class CaptionsController {

    /** Of the usual text size (a ninth of the editor's width): the size slider's range for captions, and their size at first. */
    public static final float MIN_SIZE = .3f, DEFAULT_SIZE = .5f, MAX_SIZE = 1.1f;

    public interface Host {
        /** The editor's own view: the switcher is added to it (and measured by it, see {@link #measure}). */
        FrameLayout getEditorView();
        /** Where toasts are shown. */
        FrameLayout getBulletinContainer();
        Theme.ResourcesProvider getResourcesProvider();
        /** A new captions entity in the editor, not selected ({@link #attach} called on it). */
        CaptionsView createCaptionsView();
        /** The captions entity there is, or null. */
        CaptionsView findCaptionsView();
        void removeEntity(EntityView view);
        void appearAnimation(View view);
        /** The video's position now, ms. */
        long getVideoPosition();
        /** Shows the video at {@code ms}; not at all when it can't be seeked in (it would start over instead). */
        void seekVideo(long ms);
        /** A caption starts ({@code true}) or stops being edited: the video waits meanwhile. */
        void pauseVideo(boolean pause);
        /** The part of the video that is kept (its trim), ms; an end of 0: to the video's end. */
        long getTrimStart();
        long getTrimEnd();
    }

    private final Host host;
    private final StoryCaptions captions;
    private CaptionsDownloadToast downloadToast;
    private Runnable onAvailable;

    /** Null when the speech features aren't there for {@code account}, or there's no video file. */
    public static CaptionsController create(int account, File video, Host host) {
        if (video == null || !video.exists() || !DictationAsr.isLocalTranscriptionAvailable(account)) return null;
        return new CaptionsController(video, host);
    }

    private CaptionsController(File video, Host host) {
        this.host = host;
        captions = new StoryCaptions(video, host.getTrimStart(), host.getTrimEnd(), () -> {
            if (onAvailable != null) onAvailable.run();
        });
    }

    /** Once captions can be made of the video (speech in a language with a model was heard): the widget may appear. */
    public void setOnAvailable(Runnable listener) {
        onAvailable = listener;
    }

    /** The Captions widget is offered: captions can be made and there's no captions entity yet. */
    public boolean canAdd() {
        return captions.isAvailable() && host.findCaptionsView() == null;
    }

    /** A captions view was made (new, or of saved entities): it follows the video, and edits pause and seek it. */
    public void attach(CaptionsView view) {
        view.setPositionProvider(host::getVideoPosition);
        view.setOnEditing(editing -> {
            host.pauseVideo(editing);
            showNavigation(editing ? view : null);
        });
        view.setOnSeek(host::seekVideo);
        view.setRangeProvider(new CaptionsView.RangeProvider() {
            @Override
            public long getStart() {
                return host.getTrimStart();
            }

            @Override
            public long getEnd() {
                return host.getTrimEnd();
            }
        });
    }

    /** The Captions widget: the captions entity at once (no editing), its text coming as the speech is recognized. */
    public void add() {
        if (!canAdd()) return;
        final CaptionsView view = host.createCaptionsView();
        view.setLoading(true);
        // "…" wherever the video is until that part's captions are made (they're made there first, see StoryCaptions)
        view.setPendingProvider(captions::isPendingAt);
        host.appearAnimation(view);
        captions.stop();
        captions.setPosition(host::getVideoPosition);
        // each caption fits one line of the entity as it is now (its font and size)
        final TextPaint linePaint = new TextPaint(view.getEditText().getPaint());
        captions.setLine(text -> linePaint.measureText(text, 0, text.length()), view.getLineWidth() * .96f);
        hideBulletin();
        final CaptionsDownloadToast toast = downloadToast = new CaptionsDownloadToast(view.getContext(), host.getBulletinContainer(), host.getResourcesProvider(), captions.languageName(), () -> {
            captions.stop();
            if (view.getParent() != null) {
                host.removeEntity(view);
            }
        });
        captions.start(host.getTrimStart(), host.getTrimEnd(), new StoryCaptions.Listener() {
            @Override
            public void onDownload(boolean downloading, long read, long total) {
                toast.update(downloading, read, total);
            }

            @Override
            public void onSegments(ArrayList<StoryCaptions.Segment> segments, boolean done) {
                if (view.getParent() == null) {
                    captions.stop(); // deleted meanwhile
                    return;
                }
                view.setSegments(segments);
            }

            @Override
            public void onFailed() {
                hideBulletin();
                if (view.getParent() != null) {
                    host.removeEntity(view);
                }
                BulletinFactory.of(host.getBulletinContainer(), host.getResourcesProvider()).createSimpleBulletin(R.raw.error, getString(R.string.StoryCaptionsFailed)).show(true);
            }
        });
    }

    private void hideBulletin() {
        if (downloadToast != null) {
            downloadToast.hide();
            downloadToast = null;
        }
    }

    /** The editor's view has left its window. */
    public void onDetached() {
        showNavigation(null);
        hideBulletin();
        host.pauseVideo(false);
    }

    /** The editor is closed for good. */
    public void destroy() {
        captions.destroy();
        hideBulletin();
    }

    // ---------------------------------------------------------------- the captions next to the edited one

    private CaptionSwitcher switcher;
    private CaptionsView navigationView;
    private final float[] point = new float[2];
    private final float[] textOrigin = new float[3];
    private float switchFromWidth;
    private final Runnable navigationTick = new Runnable() {
        @Override
        public void run() {
            if (navigationView == null || switcher == null) return;
            updateNavigation();
            switcher.postOnAnimation(this);
        }
    };

    /** The editor measures only the children it names: the switcher, covering it, here. */
    public void measure(int width, int height) {
        if (switcher != null) {
            switcher.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        }
    }

    private void showNavigation(CaptionsView view) {
        if (switcher != null) {
            switcher.finishSwitch();
            switcher.removeCallbacks(navigationTick);
        }
        navigationView = view;
        if (view == null) {
            if (switcher != null) {
                switcher.setTexts(null, null);
                switcher.setVisibility(View.GONE);
            }
            return;
        }
        if (switcher == null) {
            switcher = new CaptionSwitcher(view.getContext());
            switcher.setOnClick(this::switchCaption);
            switcher.setOnSwitchProgress(t -> {
                final CaptionsView v = navigationView;
                if (v == null) return;
                if (t >= 1f) {
                    // the texts have landed: the caption itself again, the frame around it
                    v.getEditText().setAlpha(1f);
                    v.setSelectionWidth(-1);
                } else {
                    // to the width the view really has got since (not one guessed when the switch began: a pixel off
                    // is a jump at the end)
                    v.setSelectionWidth(AndroidUtilities.lerp(switchFromWidth, v.getMeasuredWidth(), t));
                }
            });
            host.getEditorView().addView(switcher, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
        switcher.setVisibility(View.VISIBLE);
        navigationTick.run();
    }

    /** {@code point} in {@code view} → in its window, through every transformation on the way up. */
    private static void mapToWindow(View view, float[] point) {
        while (view != null) {
            view.getMatrix().mapPoints(point);
            point[0] += view.getLeft();
            point[1] += view.getTop();
            if (!(view.getParent() instanceof View)) break;
            view = (View) view.getParent();
            point[0] -= view.getScrollX();
            point[1] -= view.getScrollY();
        }
    }

    /** ({@code x}, {@code y}) of the caption's view → in the switcher: its x returned, its y left in {@code point[1]}. */
    private float map(CaptionsView view, float x, float y) {
        point[0] = point[1] = 0;
        mapToWindow(switcher, point);
        final float ox = point[0], oy = point[1];
        point[0] = x;
        point[1] = y;
        mapToWindow(view, point);
        point[1] -= oy;
        return point[0] -= ox;
    }

    /** The box the caption's lines are laid out in: its left and top from the view's middle, and its width, in the view's pixels. */
    private static void textOrigin(CaptionsView view, float[] out) {
        final EditTextOutline editText = view.getEditText();
        final Layout layout = editText.getLayout();
        final float top = layout != null && layout.getLineCount() > 0 ? editText.getBaseline() - layout.getLineBaseline(0) : editText.getExtendedPaddingTop();
        out[0] = editText.getLeft() + editText.getCompoundPaddingLeft() - editText.getScrollX() - view.getWidth() / 2f;
        out[1] = editText.getTop() + top - view.getHeight() / 2f;
        out[2] = editText.getWidth() - editText.getCompoundPaddingLeft() - editText.getCompoundPaddingRight();
    }

    /** Tells the switcher where the caption is on screen now, and which captions are next to it. */
    private void updateNavigation() {
        final CaptionsView view = navigationView;
        if (view == null || switcher == null) return;
        final float w = view.getWidth(), h = view.getHeight();
        // its corners and the middles of its sides on screen: the box around it, how it's turned and scaled
        float top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (int i = 0; i < 4; ++i) {
            map(view, i % 2 == 0 ? 0 : w, i < 2 ? 0 : h);
            top = Math.min(top, point[1]);
            bottom = Math.max(bottom, point[1]);
        }
        final float cx = map(view, w / 2f, h / 2f), cy = point[1];
        final float rx = map(view, w, h / 2f) - cx, ry = point[1] - cy;
        final float scale = w <= 0 ? 1f : (float) Math.hypot(rx, ry) / (w / 2f);
        textOrigin(view, textOrigin);
        switcher.setCaption(
            cx, cy, top, bottom, (float) Math.toDegrees(Math.atan2(ry, rx)), scale,
            view.getEditText().getPaint(), view.getEditText().getCurrentTextColor(),
            textOrigin[0], textOrigin[1], textOrigin[2],
            view.getEditText().getLayout() != null ? view.getEditText().getLayout().getAlignment() : null
        );
        if (view.getParent() == null) {
            switcher.setTexts(null, null);
        } else {
            switcher.setTexts(view.neighbourText(-1), view.neighbourText(+1));
        }
    }

    /** A pill was pressed: the caption before (−1) or after (+1) is edited now, the switcher animating the change. */
    private void switchCaption(int delta) {
        final CaptionsView view = navigationView;
        if (view == null || switcher == null || view.neighbourText(delta) == null) return;
        switcher.finishSwitch();
        final String was = view.getText().toString();
        switchFromWidth = view.getMeasuredWidth();
        final float[] wasOrigin = new float[3];
        textOrigin(view, wasOrigin);
        if (!view.editNeighbour(delta)) return;
        // (not updateNavigation() first: the pills must still show the old neighbours when the switch starts — their
        // texts are what flies and fades)
        switcher.startSwitch(delta, was, wasOrigin[0], wasOrigin[1], wasOrigin[2], view.neighbourText(-1), view.neighbourText(+1));
        view.getEditText().setAlpha(0f); // the flying text stands in for it
        view.setSelectionWidth(switchFromWidth);
    }
}
