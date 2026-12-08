package org.telegram.ui.Components;


import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public class UnreadCounterTextView extends View {

    private int currentCounter;
    private String currentCounterString;
    private int textWidth;
    private TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RectF rect = new RectF();
    private int circleWidth;
    private int rippleColor;

    private Drawable icon;
    private StaticLayout textLayout;
    private Drawable iconOut;
    private StaticLayout textLayoutOut;
    private int layoutTextWidth;
    private TextPaint layoutPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    Drawable selectableBackground;

    ValueAnimator replaceAnimator;
    float replaceProgress = 1f;
    boolean animatedFromBottom;
    int textColor;
    int panelBackgroundColor;
    int counterColor;
    CharSequence lastText;

    int textColorKey = Theme.key_chat_fieldOverlayText;

    // [NEWS-ADD-CHATS] the replace animation's timing and travel (defaults: 150 ms, linear, 18dp)
    private long replaceDuration = 150;
    private android.animation.TimeInterpolator replaceInterpolator;
    private float replaceDistance = 18;
    private int textColorKeyOut = -1;
    // [NEWS-ADD-CHATS] labels sharing their first words keep them still and roll only the rest
    private boolean rollChangedWords;
    private StaticLayout rollPrefix, rollOut, rollIn;
    private float rollPrefixWidth, rollOutWidth;

    public void setRollChangedWords(boolean roll) {
        rollChangedWords = roll;
    }

    private static int commonWordsPrefix(CharSequence a, CharSequence b) {
        if (a == null || b == null) return 0;
        int n = Math.min(a.length(), b.length()), i = 0;
        while (i < n && a.charAt(i) == b.charAt(i)) i++;
        if (i == a.length() || i == b.length()) return 0;
        // back to the end of the last whole word they share (its space included)
        while (i > 0 && a.charAt(i - 1) != ' ') i--;
        return i;
    }

    // [NEWS-ADD-CHATS] the leaving label can be gone before the replace ends (1 = the original crossfade)
    private float outEnd = 1f;

    public void setReplaceOutEnd(float end) {
        outEnd = end;
    }

    private float replaceTime = 1f;

    private float outAlpha() {
        if (outEnd >= 1f) return 1f - replaceProgress;
        return Math.max(0f, 1f - replaceTime / outEnd);
    }

    public void setReplaceAnimation(long duration, android.animation.TimeInterpolator interpolator, float distanceDp) {
        replaceDuration = duration;
        replaceInterpolator = interpolator;
        replaceDistance = distanceDp;
    }

    public UnreadCounterTextView(Context context) {
        super(context);
        textPaint.setTextSize(AndroidUtilities.dp(13));
        textPaint.setTypeface(AndroidUtilities.bold());

        layoutPaint.setTextSize(AndroidUtilities.dp(15));
        layoutPaint.setTypeface(AndroidUtilities.bold());
    }

    public void setText(CharSequence text, boolean animatedFromBottom) {
        if (lastText == text) {
            return;
        }
        final CharSequence previous = textLayout != null ? textLayout.getText() : null; // what is on screen
        final int previousWidth = layoutTextWidth;
        lastText = text;
        this.animatedFromBottom = animatedFromBottom;
        textLayoutOut = textLayout;
        iconOut = icon;
        layoutPaint.setTypeface(AndroidUtilities.bold());
        layoutTextWidth = (int) Math.ceil(Layout.getDesiredWidth(text, layoutPaint));
        icon = null;
        textLayout = new StaticLayout(text, layoutPaint, layoutTextWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        setContentDescription(text);
        invalidate();

        rollPrefix = rollOut = rollIn = null;
        final int common = rollChangedWords && iconOut == null ? commonWordsPrefix(previous, text) : 0;
        if (common > 0 && textLayoutOut != null) {
            CharSequence prefix = text.subSequence(0, common), out = previous.subSequence(common, previous.length()), in = text.subSequence(common, text.length());
            rollPrefixWidth = Layout.getDesiredWidth(prefix, layoutPaint);
            rollOutWidth = previousWidth;
            rollPrefix = new StaticLayout(prefix, layoutPaint, (int) Math.ceil(rollPrefixWidth), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
            rollOut = new StaticLayout(out, layoutPaint, (int) Math.ceil(Layout.getDesiredWidth(out, layoutPaint)), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
            rollIn = new StaticLayout(in, layoutPaint, (int) Math.ceil(Layout.getDesiredWidth(in, layoutPaint)), Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        }

        if (textLayoutOut != null || iconOut != null) {
            if (replaceAnimator != null) {
                replaceAnimator.cancel();
            }
            replaceProgress = 0;
            replaceTime = 0;
            replaceAnimator = ValueAnimator.ofFloat(0,1f);
            replaceAnimator.addUpdateListener(animation -> {
                replaceProgress = (float) animation.getAnimatedValue();
                replaceTime = animation.getAnimatedFraction();
                invalidate();
            });
            replaceAnimator.setDuration(replaceDuration);
            if (replaceInterpolator != null) replaceAnimator.setInterpolator(replaceInterpolator);
            replaceAnimator.start();
        }
    }

    public void setText(CharSequence text) {
        layoutPaint.setTypeface(AndroidUtilities.bold());
        layoutTextWidth = (int) Math.ceil(Layout.getDesiredWidth(text, layoutPaint));
        icon = null;
        textLayout = new StaticLayout(text, layoutPaint, layoutTextWidth, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        setContentDescription(text);
        invalidate();
    }

    public void setTextInfo(CharSequence text) {
        layoutPaint.setTypeface(null);
        layoutTextWidth = (int) Math.ceil(Layout.getDesiredWidth(text, layoutPaint));
        icon = null;
        textLayout = new StaticLayout(text, layoutPaint, layoutTextWidth + 1, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        setContentDescription(text);
        invalidate();
    }

    public void setTextInfo(Drawable icon, CharSequence text) {
        layoutPaint.setTypeface(null);
        layoutTextWidth = (int) Math.ceil(Layout.getDesiredWidth(text, layoutPaint));
        this.icon = icon;
        textLayout = new StaticLayout(text, layoutPaint, layoutTextWidth + 1, Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, true);
        setContentDescription(text);
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        if (selectableBackground != null) {
            selectableBackground.setState(getDrawableState());
        }
    }

    @Override
    public boolean verifyDrawable(Drawable drawable) {
        if (selectableBackground != null) {
            return selectableBackground == drawable || super.verifyDrawable(drawable);
        }
        return super.verifyDrawable(drawable);
    }

    @Override
    public void jumpDrawablesToCurrentState() {
        super.jumpDrawablesToCurrentState();
        if (selectableBackground != null) {
            selectableBackground.jumpToCurrentState();
        }
    }

    @Override
    public void dispatchDrawableHotspotChanged(float x, float y) {
        if (selectableBackground != null) {
            selectableBackground.setHotspot(x, y);
        }
    }

    protected Theme.ResourcesProvider getResourceProvider() {
        return null;
    }

    protected void updateCounter() {
    }

    protected float getTopOffset() {
        return 0;
    }

    public void setCounter(int newCount) {
        if (currentCounter != newCount) {
            currentCounter = newCount;
            if (currentCounter == 0) {
                currentCounterString = null;
                circleWidth = 0;
            } else {
                currentCounterString = AndroidUtilities.formatWholeNumber(currentCounter, 0);
                textWidth = (int) Math.ceil(textPaint.measureText(currentCounterString));
                int newWidth = Math.max(AndroidUtilities.dp(20), AndroidUtilities.dp(12) + textWidth);
                if (circleWidth != newWidth) {
                    circleWidth = newWidth;
                }
            }
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = textLayout;
        int color = Theme.getColor(isEnabled() ? textColorKey : Theme.key_windowBackgroundWhiteGrayText, getResourceProvider());
        if (textColor != color) {
            layoutPaint.setColor(textColor = color);
        }
        color = Theme.getColor(Theme.key_chat_messagePanelBackground, getResourceProvider());
        if (panelBackgroundColor != color) {
            textPaint.setColor(panelBackgroundColor = color);
        }
        color = Theme.getColor(Theme.key_chat_goDownButtonCounterBackground, getResourceProvider());
        if (counterColor != color) {
            paint.setColor(counterColor = color);
        }

        if (getParent() != null) {
            int contentWidth = getMeasuredWidth();
            int x = (getMeasuredWidth() - contentWidth) / 2;
            if (rippleColor != Theme.getColor(textColorKey, getResourceProvider()) || selectableBackground == null) {
                selectableBackground = Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(60), 0, ColorUtils.setAlphaComponent(rippleColor = Theme.getColor(textColorKey, getResourceProvider()), 26));
                selectableBackground.setCallback(this);
            }
            int start = (getLeft() + x) <= 0 ? x - AndroidUtilities.dp(20) : x;
            int end = x + contentWidth > ((View) getParent()).getMeasuredWidth() ? x + contentWidth + AndroidUtilities.dp(20) : x + contentWidth;
            selectableBackground.setBounds(
                    start, getMeasuredHeight() / 2 - contentWidth / 2,
                    end, getMeasuredHeight() / 2 + contentWidth / 2
            );
            selectableBackground.draw(canvas);
        }
        if (textLayout != null) {
            canvas.save();
            if (replaceProgress != 1f && rollPrefix != null) {
                // the shared words stay; the changed ones roll in their own clip as the width glides
                final int oldAlpha = layoutPaint.getAlpha();
                final float width = AndroidUtilities.lerp(rollOutWidth, layoutTextWidth, replaceProgress);
                final float x = (getMeasuredWidth() - width) / 2f - circleWidth / 2f, y = (getMeasuredHeight() - textLayout.getHeight()) / 2f + getTopOffset();
                final float distance = AndroidUtilities.dp(replaceDistance) * (animatedFromBottom ? 1f : -1f);
                canvas.save();
                canvas.translate(x, y);
                rollPrefix.draw(canvas);
                canvas.clipRect(rollPrefixWidth - AndroidUtilities.dp(1), -AndroidUtilities.dp(3), width + AndroidUtilities.dp(4), textLayout.getHeight() + AndroidUtilities.dp(3));
                canvas.save();
                canvas.translate(rollPrefixWidth, -distance * replaceProgress);
                layoutPaint.setAlpha((int) (oldAlpha * (1f - replaceProgress)));
                rollOut.draw(canvas);
                canvas.restore();
                canvas.translate(rollPrefixWidth, distance * (1f - replaceProgress));
                layoutPaint.setAlpha((int) (oldAlpha * replaceProgress));
                rollIn.draw(canvas);
                layoutPaint.setAlpha(oldAlpha);
                canvas.restore();
            } else if (replaceProgress != 1f && textLayoutOut != null) {
                int oldAlpha = layoutPaint.getAlpha();

                canvas.save();
                canvas.translate((getMeasuredWidth() - textLayoutOut.getWidth()) / 2 - circleWidth / 2, (getMeasuredHeight() - textLayout.getHeight()) / 2 + getTopOffset());
                canvas.translate(+(iconOut != null ? iconOut.getIntrinsicWidth() / 2 + AndroidUtilities.dp(3) : 0), (animatedFromBottom ? -1f : 1f) * AndroidUtilities.dp(replaceDistance) * replaceProgress);
                if (iconOut != null) {
                    iconOut.setBounds(
                            -iconOut.getIntrinsicWidth() - AndroidUtilities.dp(6),
                            (textLayout.getHeight() - iconOut.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1),
                            -AndroidUtilities.dp(6),
                            (textLayout.getHeight() + iconOut.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1)
                    );
                    iconOut.setAlpha((int) (oldAlpha * outAlpha()));
                    iconOut.draw(canvas);
                }
                if (textColorKeyOut != -1 && isEnabled()) layoutPaint.setColor(Theme.getColor(textColorKeyOut, getResourceProvider()));
                layoutPaint.setAlpha((int) (oldAlpha * outAlpha()));
                textLayoutOut.draw(canvas);
                if (textColorKeyOut != -1) layoutPaint.setColor(textColor);
                canvas.restore();

                canvas.save();
                canvas.translate((getMeasuredWidth() - layoutTextWidth) / 2 - circleWidth / 2, (getMeasuredHeight() - textLayout.getHeight()) / 2 + getTopOffset());
                canvas.translate(+(icon != null ? icon.getIntrinsicWidth() / 2 + AndroidUtilities.dp(3) : 0), (animatedFromBottom ? 1f : -1f) * AndroidUtilities.dp(replaceDistance) * (1f - replaceProgress));
                if (icon != null) {
                    icon.setBounds(
                            -icon.getIntrinsicWidth() - AndroidUtilities.dp(6),
                            (textLayout.getHeight() - icon.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1),
                            -AndroidUtilities.dp(6),
                            (textLayout.getHeight() + icon.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1)
                    );
                    icon.setAlpha((int) (oldAlpha * (replaceProgress)));
                    icon.draw(canvas);
                }
                layoutPaint.setAlpha((int) (oldAlpha * (replaceProgress)));
                textLayout.draw(canvas);
                canvas.restore();

                layoutPaint.setAlpha(oldAlpha);
            } else {
                textColorKeyOut = -1;
                canvas.translate((getMeasuredWidth() - layoutTextWidth) / 2 - circleWidth / 2 + (icon != null ? icon.getIntrinsicWidth() / 2 + AndroidUtilities.dp(3) : 0), (getMeasuredHeight() - textLayout.getHeight()) / 2 + getTopOffset());
                if (icon != null) {
                    icon.setBounds(
                            -icon.getIntrinsicWidth()-AndroidUtilities.dp(6),
                            (textLayout.getHeight() - icon.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1),
                            -AndroidUtilities.dp(6),
                            (textLayout.getHeight() + icon.getIntrinsicHeight()) / 2 + AndroidUtilities.dp(1)
                    );
                    icon.setAlpha(255);
                    icon.draw(canvas);
                }
                textLayout.draw(canvas);
            }

            canvas.restore();
        }

        if (currentCounterString != null) {
            if (layout != null) {
                int lineWidth = (int) Math.ceil(layout.getLineWidth(0));
                int x = (getMeasuredWidth() - lineWidth) / 2 + lineWidth - circleWidth / 2 + AndroidUtilities.dp(6);
                rect.set(x, getMeasuredHeight() / 2 - AndroidUtilities.dp(10), x + circleWidth, getMeasuredHeight() / 2 + AndroidUtilities.dp(10));
                canvas.drawRoundRect(rect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
                canvas.drawText(currentCounterString, rect.centerX() - textWidth / 2.0f, rect.top + AndroidUtilities.dp(14.5f), textPaint);
            }
        }
    }

    public void setTextColorKey(int textColorKey) {
        // [NEWS-ADD-CHATS] the leaving text keeps its colour
        if (this.textColorKey != textColorKey && replaceAnimator != null && replaceAnimator.isRunning() && textLayoutOut != null) {
            textColorKeyOut = this.textColorKey;
        }
        this.textColorKey = textColorKey;
        invalidate();
    }
}