package org.telegram.ui.Components.Paint.Views;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Editable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.ui.Components.Paint.Swatch;
import org.telegram.ui.Stories.recorder.StoryCaptions;

import java.util.ArrayList;

/**
 * A story video's captions: a text entity (moved, scaled, coloured and aligned like any other) whose text is the
 * caption of the video's current moment. Editing it edits that moment's caption, the video paused meanwhile.
 */
public class CaptionsView extends TextPaintView {

    public interface PositionProvider {
        /** The video's position now, ms. */
        long get();
    }

    private static final int MAX_LINES = 3;

    private final ArrayList<StoryCaptions.Segment> segments = new ArrayList<>();
    private StoryCaptions.Segment current;
    private boolean loading;
    private boolean editing;
    private boolean settingText;
    private int maxWidth;
    private PositionProvider positionProvider;
    private PendingProvider pendingProvider;
    private Utilities.Callback<Boolean> onEditing;
    private Utilities.Callback<Long> onSeek;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) return;
            update();
            postOnAnimation(this);
        }
    };

    public CaptionsView(Context context, PointF position, int fontSize, Swatch swatch, int type) {
        super(context, position, fontSize, "", swatch, type);
        // a caption is cut to fit one line at the size the captions are made in (StoryCaptions); made larger, it wraps
        getEditText().setMaxLines(MAX_LINES);
        getEditText().setTallFrame(true);
        getEditText().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (settingText || !editing || current == null) return;
                current.text = new SpannableStringBuilder(s);
                current.words = StoryCaptions.retime(s, current);
                current.edited = true;
            }
        });
    }

    /**
     * Captions in the plain style (no frame) have a soft shadow: white text stays readable on a white picture. The
     * same in the editor, in the viewer's overlay and in the exported video.
     */
    public static void applyShadow(EditTextOutline editText, int type) {
        if (type == 3) {
            final float size = editText.getTextSize();
            editText.setShadowLayer(Math.max(1f, size * .09f), 0, size * .025f, 0x80000000);
        } else {
            editText.setShadowLayer(0, 0, 0, 0);
        }
    }

    @Override
    public void updateColor() {
        super.updateColor();
        if (getEditText() != null) applyShadow(getEditText(), getType());
    }

    @Override
    public void setBaseFontSize(int baseFontSize) {
        super.setBaseFontSize(baseFontSize);
        applyShadow(getEditText(), getType()); // it's as large as the text
    }

    public void setPositionProvider(PositionProvider provider) {
        positionProvider = provider;
    }

    public interface PendingProvider {
        /** The captions at {@code ms} of the video are still being made. */
        boolean isPendingAt(long ms);
    }

    /** While the captions of the video's current moment are being made, the placeholder is shown in their place. */
    public void setPendingProvider(PendingProvider provider) {
        pendingProvider = provider;
    }

    /** {@code true} when the current caption starts being edited, {@code false} when that ends. */
    public void setOnEditing(Utilities.Callback<Boolean> listener) {
        onEditing = listener;
    }

    /** Asked to show the video at a time (ms): the caption before / after the edited one starts being edited. */
    public void setOnSeek(Utilities.Callback<Long> listener) {
        onSeek = listener;
    }

    public boolean isEditing() {
        return editing;
    }

    public interface RangeProvider {
        /** The part of the video that is kept (its trim), ms; an end of 0: to the video's end. */
        long getStart();
        long getEnd();
    }

    private RangeProvider rangeProvider;

    /** Only the captions in the kept part of the video are gone to from the edited one (the video doesn't play outside it). */
    public void setRangeProvider(RangeProvider provider) {
        rangeProvider = provider;
    }

    private StoryCaptions.Segment neighbour(int delta) {
        final int index = current == null ? -1 : segments.indexOf(current);
        if (index < 0 || index + delta < 0 || index + delta >= segments.size()) return null;
        final StoryCaptions.Segment s = segments.get(index + delta);
        if (rangeProvider != null) {
            // a caption outside the trim: the video can't be shown there (seeked to it, it goes back to the trim's start)
            final long start = rangeProvider.getStart(), end = rangeProvider.getEnd();
            if (s.end <= start || end > start && s.start >= end) return null;
        }
        return s;
    }

    /** The text of the caption before ({@code delta} −1) or after (+1) the one being edited; null: there's none. */
    public CharSequence neighbourText(int delta) {
        final StoryCaptions.Segment s = editing ? neighbour(delta) : null;
        return s == null ? null : s.text == null ? "" : s.text;
    }

    /** While editing: goes on to edit the caption before (−1) or after (+1), the video shown where it starts. */
    public boolean editNeighbour(int delta) {
        final StoryCaptions.Segment s = editing ? neighbour(delta) : null;
        if (s == null) return false;
        current = s;
        settingText = true;
        setText(s.text == null ? "" : s.text);
        settingText = false;
        getEditText().setSelection(getEditText().length());
        if (onSeek != null) onSeek.run(rangeProvider != null ? Math.max(s.start, rangeProvider.getStart()) : s.start);
        return true;
    }

    /** Nothing recognized yet: a placeholder is shown instead of a caption. */
    public void setLoading(boolean loading) {
        if (this.loading == loading) return;
        this.loading = loading;
        updateHint();
    }

    public boolean isLoading() {
        return loading;
    }

    public ArrayList<StoryCaptions.Segment> getSegments() {
        return segments;
    }

    public void setSegments(ArrayList<StoryCaptions.Segment> list) {
        if (list != segments) {
            segments.clear();
            segments.addAll(list);
        }
        if (current != null && !segments.contains(current) && !editing) current = null;
        update();
    }

    public void addSegment(long start, long end, CharSequence text, int[] words) {
        final StoryCaptions.Segment s = new StoryCaptions.Segment();
        s.start = start;
        s.end = end;
        s.text = text;
        s.words = words;
        s.edited = true;
        segments.add(s);
    }

    /** There's a caption at the video's current moment: it can be edited. */
    public boolean canEdit() {
        update();
        return current != null;
    }

    private float selectionWidth = -1;

    /** The selection frame goes around a text this wide instead of the view (−1: the view), while it animates. */
    public void setSelectionWidth(float width) {
        if (selectionWidth == width) return;
        selectionWidth = width;
        updateSelectionView();
    }

    @Override
    protected float getSelectionWidth() {
        return selectionWidth >= 0 ? selectionWidth : super.getSelectionWidth();
    }

    /** Shows the caption of the video's current moment (none between captions); not while one is edited. */
    public void update() {
        if (editing || positionProvider == null) return;
        // not under a finger: the view changing its size mid-gesture reads as a huge drag of its handle (it grew and
        // turned when the first caption replaced the "…" being touched)
        if (touching) return;
        final long ms = positionProvider.get();
        StoryCaptions.Segment now = null;
        for (int i = 0; i < segments.size(); ++i) {
            final StoryCaptions.Segment s = segments.get(i);
            if (ms >= s.start && ms < s.end) {
                now = s;
                break;
            }
        }
        if (pendingProvider != null) {
            setLoading(now == null && pendingProvider.isPendingAt(ms));
        }
        final CharSequence text = now == null || now.text == null ? "" : now.text;
        if (now != current || !TextUtils.equals(text, getText())) {
            current = now;
            settingText = true;
            setText(text);
            settingText = false;
        }
        // the word being said
        getEditText().setSpokenWords(now == null ? null : now.words);
        getEditText().setSpokenTime(ms);
    }

    @Override
    protected void updateHint() {
        // no "Text" placeholder between captions; dots while the first ones are being recognized
        final EditTextOutline editText = getEditText();
        if (editText == null) return;
        if (loading && editText.getText().length() <= 0) {
            editText.setHint("…");
            editText.setHintTextColor(0x99ffffff);
        } else {
            editText.setHint(null);
        }
    }

    @Override
    public void setMaxWidth(int maxWidth) {
        this.maxWidth = maxWidth;
        super.setMaxWidth(maxWidth);
    }

    /** How wide a caption's text may be to fit the line (the view's maximum width without its paddings). */
    public float getLineWidth() {
        return maxWidth - getEditText().getPaddingLeft() - getEditText().getPaddingRight();
    }

    @Override
    public void beginEditing() {
        if (!editing) {
            editing = true;
            getEditText().setSpokenWords(null); // no highlight under the cursor
            if (onEditing != null) onEditing.run(true);
        }
        super.beginEditing();
    }

    @Override
    public void endEditing() {
        super.endEditing();
        if (editing) {
            editing = false;
            if (onEditing != null) onEditing.run(false);
            update();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(tick);
        postOnAnimation(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    /**
     * One timed text entity per caption, for the video's renderer: each of its own size (measured as the renderer lays
     * it out), around this view's centre, with this view's scale, rotation and style.
     */
    public void toMediaEntities(ArrayList<VideoEditedInfo.MediaEntity> out, int parentWidth, int parentHeight) {
        if (segments.isEmpty() || parentWidth <= 0 || parentHeight <= 0) return;
        final EditTextOutline measurer = new EditTextOutline(getContext());
        // not in a layout, and its text is set again after it was measured: TextView.checkForResize reads these
        measurer.setLayoutParams(new android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        measurer.setBackgroundColor(Color.TRANSPARENT);
        measurer.setPadding(AndroidUtilities.dp(7), AndroidUtilities.dp(7), AndroidUtilities.dp(7), AndroidUtilities.dp(7));
        final Typeface typeface = getTypeface() != null ? getTypeface().getTypeface() : null;
        if (typeface != null) measurer.setTypeface(typeface);
        measurer.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize());
        if (Build.VERSION.SDK_INT >= 23) measurer.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        if (getType() != 3) measurer.setFrameColor(Color.BLACK); // the framed styles are wider: their padding
        measurer.setHorizontallyScrolling(false);
        measurer.setMaxLines(MAX_LINES);
        if (maxWidth > 0) measurer.setMaxWidth(maxWidth);

        final float cx = getX() + getWidth() / 2f, cy = getY() + getHeight() / 2f;
        final float scale = getScaleX();
        for (int i = 0; i < segments.size(); ++i) {
            final StoryCaptions.Segment s = segments.get(i);
            final String text = s.text == null ? "" : s.text.toString();
            if (text.trim().isEmpty() || s.end <= s.start) continue;
            measurer.setText(text);
            measurer.measure(
                maxWidth > 0 ? View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST) : View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            );
            // a pixel more than the line needs: the renderer lays it out as wrapping text of this width
            final int w = measurer.getMeasuredWidth() + 1, h = measurer.getMeasuredHeight();
            if (w <= 0 || h <= 0) continue;

            final VideoEditedInfo.MediaEntity e = new VideoEditedInfo.MediaEntity();
            e.type = VideoEditedInfo.MediaEntity.TYPE_CAPTION;
            e.captionStart = s.start;
            e.captionEnd = s.end;
            e.captionWords = s.words == null ? null : s.words.clone();
            e.text = text;
            e.subType = (byte) getType();
            e.color = getSwatch().color;
            e.fontSize = getTextSize();
            e.textTypeface = getTypeface();
            e.textAlign = getAlign();
            e.viewWidth = w;
            e.viewHeight = h;
            e.width = w * scale / parentWidth;
            e.height = h * scale / parentHeight;
            e.x = (cx - w * scale / 2f) / parentWidth;
            e.y = (cy - h * scale / 2f) / parentHeight;
            e.rotation = (float) (-getRotation() * (Math.PI / 180));
            e.textViewX = cx / parentWidth;
            e.textViewY = cy / parentHeight;
            e.textViewWidth = w / (float) parentWidth;
            e.textViewHeight = h / (float) parentHeight;
            e.scale = scale;
            out.add(e);
        }
    }
}
