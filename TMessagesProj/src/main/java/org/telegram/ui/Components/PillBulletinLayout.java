package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.util.Consumer;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.quickforward.BlurVisibilityDrawable;

/** Compact, opt-in channel action bulletin. Dimensions and keyframes match Toast / Bulletin · Pill. */
public class PillBulletinLayout extends Bulletin.Layout {
    private final LinearLayout content;
    private final TextView textView;
    private final RLottieImageView image;
    private final RectF pill = new RectF();
    private final Path clip = new Path();
    private final BlurVisibilityDrawable blurredContent;
    private ValueAnimator animator;
    private float widthProgress = 1, heightProgress = 1, contentProgress = 1, backgroundAlpha = 1;

    public PillBulletinLayout(Context context, Theme.ResourcesProvider resourcesProvider, Drawable icon, CharSequence text) {
        super(context, resourcesProvider);
        setPadding(dp(4), dp(4), dp(4), dp(4));
        setBackground(0x80000000, 24);
        content = new LinearLayout(context);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(16), 0, dp(16), 0);
        image = new RLottieImageView(context);
        image.setImageDrawable(icon);
        image.setColorFilter(Color.WHITE);
        content.addView(image, LayoutHelper.createLinear(24, 24));
        textView = new TextView(context);
        textView.setTextColor(Color.WHITE);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setGravity(Gravity.CENTER_VERTICAL);
        textView.setMaxLines(2);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        textView.setText(text);
        content.addView(textView, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 12, 0, 0, 0));
        addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER));
        blurredContent = new BlurVisibilityDrawable((canvas, alpha) -> {
            int save = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), alpha);
            drawChild(canvas, content, getDrawingTime());
            canvas.restoreToCount(save);
        });
    }

    public PillBulletinLayout(Context context, Theme.ResourcesProvider resourcesProvider, int iconRawId, CharSequence text) {
        this(context, resourcesProvider, (Drawable) null, text);
        image.setAnimation(iconRawId, 24, 24);
    }

    @Override protected void onShow() {
        super.onShow();
        image.playAnimation();
    }

    // [NEWS-ADD-CHATS] hug the icon + text instead of the fixed 304 width
    private boolean hugContent;
    public PillBulletinLayout setHugContent(boolean hug) {
        hugContent = hug;
        if (hug) {
            content.setPadding(dp(14), 0, dp(16), 0);
            ((LinearLayout.LayoutParams) textView.getLayoutParams()).leftMargin = dp(10);
        }
        requestLayout();
        return this;
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = Math.min(dp(304), Math.max(0, MeasureSpec.getSize(widthMeasureSpec) - dp(24)));
        if (hugContent) {
            final int textWidth = (int) Math.ceil(android.text.Layout.getDesiredWidth(textView.getText(), textView.getPaint()));
            final int hug = getPaddingLeft() + getPaddingRight() + content.getPaddingLeft() + content.getPaddingRight() + dp(24) + ((LinearLayout.LayoutParams) textView.getLayoutParams()).leftMargin + textWidth;
            width = Math.min(width, hug);
        }
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY));
    }

    @Override protected CharSequence getAccessibilityText() {
        return textView.getText();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        float width = (getWidth() - dp(8)) * widthProgress;
        float height = dp(48) * heightProgress;
        pill.set((getWidth() - width) / 2, (getHeight() - height) / 2, (getWidth() + width) / 2, (getHeight() + height) / 2);
        background.setBounds(Math.round(pill.left), Math.round(pill.top), Math.round(pill.right), Math.round(pill.bottom));
        background.setAlpha(Math.round(255 * backgroundAlpha));
        background.draw(canvas);
        background.setAlpha(255);
        if (contentProgress > 0) {
            canvas.save();
            clip.rewind();
            clip.addRoundRect(pill, height / 2, height / 2, Path.Direction.CW);
            canvas.clipPath(clip);
            if (contentProgress < 1 && !blurredContent.hasBitmap()) {
                blurredContent.render(getWidth(), getHeight(), dp(3), 2);
            }
            blurredContent.setBounds(0, 0, getWidth(), getHeight());
            blurredContent.setAlpha(Math.round(255 * contentProgress));
            blurredContent.draw(canvas);
            canvas.restore();
        }
    }

    @Override public Transition createTransition() {
        return new Transition() {
            @Override public void animateEnter(Bulletin.Layout layout, Runnable start, Runnable end, Consumer<Float> update, int bottomOffset) {
                animate(true, start, end, update, bottomOffset);
            }
            @Override public void animateExit(Bulletin.Layout layout, Runnable start, Runnable end, Consumer<Float> update, int bottomOffset) {
                animate(false, start, end, update, bottomOffset);
            }
        };
    }

    private void animate(boolean entering, Runnable start, Runnable end, Consumer<Float> update, int bottomOffset) {
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
            transitionRunningEnter = false;
        }
        blurredContent.recycle();
        Bulletin.Layout.IN_OUT_OFFSET_Y.setValue(this, 0);
        if (start != null) start.run();
        // [NEWS-ADD-CHATS] a hugging toast appears whole, fading and scaling in
        final boolean appearWhole = entering && hugContent;
        animator = ValueAnimator.ofFloat(0, appearWhole ? 220 : entering ? 320 : 180);
        animator.setDuration(appearWhole ? 220 : entering ? 320 : 180);
        animator.setInterpolator(null);
        animator.addUpdateListener(animation -> {
            float ms = (float) animation.getAnimatedValue();
            if (appearWhole) {
                final float t = 1f - (float) Math.pow(1f - clamp(ms / 220), 3);
                widthProgress = heightProgress = contentProgress = 1f;
                backgroundAlpha = 1f;
                setAlpha(t);
                setScaleX(.92f + .08f * t);
                setScaleY(.92f + .08f * t);
                if (update != null) update.accept(0f);
                invalidate();
                return;
            }
            if (entering) {
                if (ms <= 200) {
                    float t = clamp(ms / 200);
                    widthProgress = (1 - (1 - t) * (1 - t)) * (304f / 296f);
                } else {
                    float t = clamp((ms - 200) / 120);
                    widthProgress = 1 + (8f / 296f) * (1 - t) * (1 - t);
                }
                heightProgress = ms < 160 ? 1 - (float) Math.pow(1 - ms / 160, 3) : 1 + (float) Math.sin(Math.PI * clamp((ms - 160) / 160)) / 48;
                contentProgress = clamp((ms - 130) / 70);
                backgroundAlpha = clamp(ms / 160);
            } else {
                contentProgress = 1 - clamp(ms / 60);
                float t = clamp(ms / 150);
                widthProgress = 1 - (1 - 36f / 296f) * (float) Math.pow(t, .7);
                heightProgress = 1 - (1 - 18f / 48f) * t * t;
                backgroundAlpha = (1 - .15f * t) * (1 - clamp((ms - 150) / 30));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                float radius = entering ? dp(6) * (1 - clamp(ms / 160)) : dp(3) * (1 + clamp(ms / 180));
                setRenderEffect(radius > .01f ? RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL) : null);
            }
            if (update != null) update.accept(0f);
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                animator = null;
                if (end != null) end.run();
            }
        });
        if (appearWhole) {
            widthProgress = heightProgress = contentProgress = backgroundAlpha = 1;
            setAlpha(0f);
            setScaleX(.92f);
            setScaleY(.92f);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRenderEffect(null);
        } else if (entering) {
            widthProgress = heightProgress = contentProgress = backgroundAlpha = 0;
        } else {
            setAlpha(1f);
            setScaleX(1f);
            setScaleY(1f);
        }
        animator.start();
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1, value)); }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
            animator = null;
        }
        blurredContent.recycle();
    }
}
