package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Stories.recorder.HintView2;

/**
 * Time bubble over a held timeline handle. Lives in a host container above the timeline, since the
 * timeline itself has no room over its strip; positions come in the timeline's own coordinates.
 */
public class TimelineTimeHint {

    private final View timeline;
    private ViewGroup host;
    private HintView2 hint, tip;

    private final int[] timelineLocation = new int[2];
    private final int[] hostLocation = new int[2];
    private final StringBuilder text = new StringBuilder();

    public TimelineTimeHint(View timeline) {
        this.timeline = timeline;
    }

    /** The container to show the bubble in; it must enclose the space over the timeline. */
    public void setHost(ViewGroup host) {
        if (this.host == host) {
            return;
        }
        if (this.host != null) {
            if (hint != null) {
                this.host.removeView(hint);
                hint = null;
            }
            if (tip != null) {
                this.host.removeView(tip);
                tip = null;
            }
        }
        this.host = host;
    }

    /** Shows or moves the bubble so its tail points at {@code x, y} of the timeline. */
    public void show(float x, float y, long timeMs) {
        show(x, y, timeMs, -1);
    }

    /** As {@link #show(float, float, long)}, followed by the selection length when {@code selectionMs} is not negative. */
    public void show(float x, float y, long timeMs, long selectionMs) {
        if (host == null) {
            return;
        }
        if (hint == null) {
            hint = new HintView2(timeline.getContext(), HintView2.DIRECTION_BOTTOM)
                .setRounding(8)
                .setTextSize(13)
                .setTextTypeface(AndroidUtilities.bold())
                .setDuration(-1)
                .setHideByTouch(false)
                .useScale(true)
                .setInnerPadding(9, 5, 9, 6);
            hint.setPadding(dp(4), 0, dp(4), 0);
            host.addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP | Gravity.FILL_HORIZONTAL));
        }
        text.setLength(0);
        appendTime(timeMs);
        if (selectionMs >= 0) {
            text.append(" \u00B7 ");
            if (selectionMs < 60_000) {
                final long hundredths = selectionMs / 10 % 100;
                text.append(LocaleController.formatString(R.string.TimelineSecondsShort, (selectionMs / 1000) + "." + (hundredths < 10 ? "0" : "") + hundredths));
            } else {
                appendTime(selectionMs);
            }
        }
        hint.setText(text.toString(), false);
        timeline.getLocationInWindow(timelineLocation);
        host.getLocationInWindow(hostLocation);
        hint.showAt(timelineLocation[0] - hostLocation[0] + x, timelineLocation[1] - hostLocation[1] + y, true);
    }

    /** A one-time tip over {@code x, y} of the timeline that hides by itself. */
    public void showTip(float x, float y, CharSequence message) {
        if (host == null) {
            return;
        }
        if (tip == null) {
            tip = new HintView2(timeline.getContext(), HintView2.DIRECTION_BOTTOM)
                .setRounding(8)
                .setTextSize(13)
                .setDuration(3500)
                .setHideByTouch(true)
                .useScale(true)
                .setInnerPadding(11, 6, 11, 7);
            tip.setPadding(dp(8), 0, dp(8), 0);
            host.addView(tip, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.TOP | Gravity.FILL_HORIZONTAL));
        }
        tip.setText(message, false);
        timeline.getLocationInWindow(timelineLocation);
        host.getLocationInWindow(hostLocation);
        tip.showAt(timelineLocation[0] - hostLocation[0] + x, timelineLocation[1] - hostLocation[1] + y, true);
    }

    public void hideTip() {
        if (tip != null && tip.shown()) {
            tip.hide();
        }
    }

    public void hide() {
        if (hint != null && hint.shown()) {
            hint.hide();
        }
    }

    /** m:ss.cc, hundredths of a second. */
    private void appendTime(long ms) {
        ms = Math.max(0, ms);
        final long minutes = ms / 60_000;
        final long seconds = ms / 1000 % 60;
        final long hundredths = ms / 10 % 100;
        text.append(minutes).append(':');
        if (seconds < 10) text.append('0');
        text.append(seconds).append('.');
        if (hundredths < 10) text.append('0');
        text.append(hundredths);
    }
}
