package org.telegram.ui.Components.voice;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.PlayPauseDrawable;

/**
 * "Text" tab of the new voice preview: a small voice tag (replay) + either a
 * "Transcribing…" shimmer (A2) or the editable transcript (A3).
 *
 * Content is anchored to the animated top edge of the input island
 * ({@link #setVisibleHeight}) so nothing jumps while the island grows/shrinks.
 */
public class VoiceTextPanel extends FrameLayout {

    public interface Delegate {
        /** y of the island's visible (clipped) top edge in this panel's coordinates, or NaN. */
        float getVisibleTop(View panel);
        void onTagClick();
        boolean isAudioPlaying();
        void onTextChanged();
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final Delegate delegate;
    public final EditTextBoldCursor editText;

    private final Paint tagPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final AnimatedTextView.AnimatedTextDrawable tagText;
    private final PlayPauseDrawable tagPlay;
    private LinearGradient shimmerGradient;
    private final Matrix shimmerMatrix = new Matrix();

    private final AnimatedFloat readyT = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat tagPressT = new AnimatedFloat(this, 0, 200, CubicBezierInterpolator.EASE_OUT_QUINT);
    private boolean ready;
    private boolean collapsing;
    private float visibleHeight = -1;
    /** 0 = voice mode (panel hidden), 1 = text mode. Drives the tag "fly-in" from the play button. */
    private float modeProgress = 1f;
    private final RectF tagRect = new RectF();
    private final String transcribingText = "Transcribing…";
    private boolean tagPressed;

    public VoiceTextPanel(Context context, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.delegate = delegate;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);

        tagText = new AnimatedTextView.AnimatedTextDrawable();
        tagText.setAnimationProperties(0.35f, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
        tagText.setCallback(this);
        tagText.setTextSize(dp(14));
        tagText.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM));
        tagText.setOverrideFullWidth(AndroidUtilities.displaySize.x);

        tagPlay = new PlayPauseDrawable(10);
        tagPlay.setParent(this);
        tagPlay.setCallback(this);
        tagPlay.setDuration(260);

        labelPaint.setTextSize(dp(15));

        editText = new EditTextBoldCursor(context) {
            @Override
            protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
                super.onTextChanged(text, start, lengthBefore, lengthAfter);
                if (VoiceTextPanel.this.delegate != null) VoiceTextPanel.this.delegate.onTextChanged();
            }
        };
        editText.setBackground(null);
        editText.setPadding(0, 0, 0, 0);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, SharedConfig.fontSize);
        editText.setMaxLines(6);
        editText.setGravity(Gravity.LEFT | Gravity.TOP);
        editText.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        editText.setInputType(EditorInfo.TYPE_CLASS_TEXT | EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE | EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setCursorSize(dp(20));
        editText.setCursorWidth(1.5f);
        editText.setHint("Nothing recognised — type here");
        editText.setVisibility(GONE);
        editText.setAlpha(0f);
        addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 10, 40, 6, 11));
        updateColors();
        setMinimumHeight(dp(44));
    }

    public void updateColors() {
        final int accent = Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider); // [VOICE-ONE-ACCENT]
        editText.setTextColor(Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider));
        editText.setHintTextColor(Theme.getColor(Theme.key_chat_messagePanelHint, resourcesProvider));
        editText.setCursorColor(accent);
        editText.setHandlesColor(accent);
        editText.setHighlightColor(Theme.multAlpha(accent, 0.25f));
        labelPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider), 0.5f));
        shimmerGradient = null;
        invalidate();
    }

    private String tagString = "0:01";
    private final TextPaint tagTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    public void setDuration(int seconds, boolean animated) {
        tagString = AndroidUtilities.formatDuration(Math.max(1, seconds), false);
        tagTextPaint.setTextSize(dp(14));
        tagTextPaint.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM));
        invalidate();
    }

    public void setTranscribing() {
        ready = false;
        editText.setVisibility(GONE);
        editText.setAlpha(0f);
        requestLayout();
        invalidate();
    }

    public void setTranscript(String text, boolean animated) {
        ready = true;
        editText.setText(text);
        try {
            editText.setSelection(editText.length());
        } catch (Exception ignore) {}
        editText.setVisibility(VISIBLE);
        if (!animated) {
            readyT.set(1f, true);
        }
        requestLayout();
        invalidate();
    }

    public boolean isReady() {
        return ready;
    }

    public String getText() {
        return editText.getText() == null ? "" : editText.getText().toString();
    }

    /** While collapsing (switching back to voice / sending) the panel reports the base height
     * so the island shrinks, while its content keeps riding the island's animated top edge. */
    public void setCollapsing(boolean collapsing) {
        if (this.collapsing != collapsing) {
            this.collapsing = collapsing;
            requestLayout();
        }
    }

    public void setModeProgress(float p) {
        modeProgress = p;
        invalidate();
    }

    public void setVisibleHeight(float h) {
        if (visibleHeight != h) {
            visibleHeight = h;
            updateAnchor();
            invalidate();
        }
    }

    private float anchorOffset() {
        if (delegate != null) {
            final float t = delegate.getVisibleTop(this);
            if (!Float.isNaN(t)) return t;
        }
        if (visibleHeight <= 0) return 0;
        return getHeight() - visibleHeight;
    }

    private void updateAnchor() {
        editText.setTranslationY(anchorOffset());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (collapsing || !ready) {
            setMeasuredDimension(getMeasuredWidth(), dp(44));
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updateAnchor();
    }

    @Override
    protected boolean verifyDrawable(@NonNull Drawable who) {
        return who == tagText || who == tagPlay || super.verifyDrawable(who);
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        final int accent = Theme.getColor(Theme.key_chat_messagePanelSend, resourcesProvider); // [VOICE-ONE-ACCENT]
        final float r = readyT.set(ready);
        final float top = anchorOffset();
        final float press = tagPressT.set(tagPressed);
        editText.setTranslationY(top);
        float grow = 1f;
        final float contentH = editText.getVisibility() == VISIBLE ? editText.getBottom() + dp(11) : dp(44);
        if (contentH > dp(44) + 1) {
            grow = Math.max(0f, Math.min(1f, (getHeight() - top - dp(44)) / (contentH - dp(44))));
        }
        final float fade = collapsing ? modeProgress * modeProgress * modeProgress : modeProgress;
        editText.setAlpha(fade * Math.min(r, grow * grow));

        // voice tag: flies in from the play button position of the voice capsule
        final float tagH = dp(26);
        final float tagW = dp(10 + 10 + 6 + 10) + tagTextPaint.measureText(tagString);
        final float tagX = dp(8);
        final float tagCy = top + lerp(dp(22), dp(8) + tagH / 2f, r);
        tagRect.set(tagX, tagCy - tagH / 2f, tagX + tagW, tagCy + tagH / 2f);
        final float tagScale = lerp(0.7f, 1f, modeProgress) * (1f - 0.06f * press);
        canvas.save();
        canvas.scale(tagScale, tagScale, tagRect.left, tagRect.centerY());
        final float tagAlpha = collapsing ? modeProgress * modeProgress : modeProgress;
        tagPaint.setColor(Theme.multAlpha(accent, 0.12f * tagAlpha));
        canvas.drawRoundRect(tagRect, tagH / 2f, tagH / 2f, tagPaint);
        final int sz = dp(10);
        tagPlay.setPause(delegate != null && delegate.isAudioPlaying());
        tagPlay.setColor(accent);
        tagPlay.setAlpha((int) (0xFF * tagAlpha));
        tagPlay.setBounds((int) (tagRect.left + dp(10)), (int) (tagCy - sz / 2f), (int) (tagRect.left + dp(10)) + sz, (int) (tagCy + sz / 2f));
        tagPlay.draw(canvas);
        tagTextPaint.setColor(Theme.multAlpha(accent, tagAlpha));
        canvas.drawText(tagString, tagRect.left + dp(10 + 10 + 6), tagCy - (tagTextPaint.descent() + tagTextPaint.ascent()) / 2f, tagTextPaint);
        canvas.restore();

        // A2: "Transcribing…" + shimmer line
        final float tr = (1f - r) * modeProgress;
        if (tr > 0) {
            final float lx = tagX + tagW + dp(12);
            final float rx = getWidth() - dp(12);
            final float dy = -dp(6) * r;
            labelPaint.setAlpha((int) (0xFF * 0.5f * tr) );
            labelPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider), 0.5f * tr));
            canvas.drawText(transcribingText, lx, top + dp(19) + dy, labelPaint);
            final float sy = top + dp(28) + dy;
            final int base = Theme.getColor(Theme.key_chat_messagePanelText, resourcesProvider);
            shimmerPaint.setColor(Theme.multAlpha(base, 0.08f * tr));
            AndroidUtilities.rectTmp.set(lx, sy, rx, sy + dp(6));
            canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(3), dp(3), shimmerPaint);
            // moving highlight
            final float w = rx - lx;
            if (w > 0) {
                if (shimmerGradient == null) {
                    shimmerGradient = new LinearGradient(0, 0, dp(90), 0, new int[]{0, Theme.multAlpha(base, 0.14f), 0}, null, Shader.TileMode.CLAMP);
                    shimmerHighlightPaint.setShader(shimmerGradient);
                }
                final float t = (SystemClock.elapsedRealtime() % 1300) / 1300f;
                shimmerMatrix.setTranslate(lx - dp(90) + (w + dp(90)) * CubicBezierInterpolator.EASE_BOTH.getInterpolation(t), 0);
                shimmerGradient.setLocalMatrix(shimmerMatrix);
                shimmerHighlightPaint.setAlpha((int) (0xFF * tr));
                canvas.drawRoundRect(AndroidUtilities.rectTmp, dp(3), dp(3), shimmerHighlightPaint);
                invalidate();
            }
        }
        super.dispatchDraw(canvas);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_DOWN && hitTag(ev)) {
            return true;
        }
        return super.onInterceptTouchEvent(ev);
    }

    private boolean hitTag(MotionEvent ev) {
        AndroidUtilities.rectTmp.set(tagRect);
        AndroidUtilities.rectTmp.inset(-dp(6), -dp(8));
        return AndroidUtilities.rectTmp.contains(ev.getX(), ev.getY());
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        final int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            if (hitTag(ev)) {
                tagPressed = true;
                invalidate();
                return true;
            }
            return false;
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (tagPressed) {
                tagPressed = false;
                if (a == MotionEvent.ACTION_UP && delegate != null) {
                    delegate.onTagClick();
                }
                invalidate();
                return true;
            }
        }
        return tagPressed;
    }
}
