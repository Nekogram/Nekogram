package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;

// [STYLE-PICKER] Chat Settings › Message style: Bubbles / Plain as two preview cards with a sliding label pill
public class MessageStylePickerView extends View {

    public interface Delegate {
        void onStyleSelected(int style, float cardCenterX);
    }

    private static final int COUNT = 2;
    public static final long DURATION = 420;
    private static final long TOTAL = 500;
    private static final long ROW_STAGGER = 85, LINES_OUT = 85, BUBBLE_OUT_START = 45, BUBBLE_OUT = 105, BUBBLE_IN_START = 150, BUBBLE_IN = 130;
    private static final long LINES_IN_START = 215, LINE_STAGGER = 40, LINE_IN = 120;
    public static final CubicBezierInterpolator CURVE = new CubicBezierInterpolator(0.25, 0.1, 0.25, 1);

    private static final float[][] LINES = {{.17f, .56f, .37f}, {.14f, .52f, .36f}};
    private static final boolean[][] ROW_BUBBLES = {{true, true}, {false, false}};
    private static final float[][] ROW_CENTERS = {{.275f, .715f}, {.30f, .70f}};

    private final Theme.ResourcesProvider resourcesProvider;
    private Delegate delegate;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final RectF cards[] = new RectF[COUNT];
    private final String[] labels = new String[COUNT];
    private final float[] labelWidths = new float[COUNT];

    private int selected;
    private final float[] tint = new float[COUNT];
    private final float[] tintFrom = new float[COUNT];
    private float pillX, pillW, pillFromX, pillFromW;
    private float progress = 1f;
    private ValueAnimator animator;
    private int pressedIndex = -1;

    public MessageStylePickerView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        for (int i = 0; i < COUNT; i++) {
            cards[i] = new RectF();
        }
        textPaint.setTextSize(dp(14));
        textPaint.setTypeface(AndroidUtilities.bold());
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2));
        labels[SharedConfig.MESSAGE_STYLE_BUBBLES] = LocaleController.getString(R.string.MessageStyleBubbles);
        labels[SharedConfig.MESSAGE_STYLE_PLAIN] = LocaleController.getString(R.string.MessageStylePlain);
        selected = SharedConfig.getMessageStyle();
        tint[selected] = 1f;
        pillX = -1;
        setFocusable(true);
    }

    public void setDelegate(Delegate delegate) {
        this.delegate = delegate;
    }

    public void setSelected(int style, boolean animated) {
        if (style < 0 || style >= COUNT || style == selected && animated) {
            return;
        }
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        selected = style;
        if (!animated || pillX < 0) {
            for (int i = 0; i < COUNT; i++) {
                tint[i] = i == style ? 1f : 0f;
            }
            progress = 1f;
            pillX = -1;
            invalidate();
            return;
        }
        System.arraycopy(tint, 0, tintFrom, 0, COUNT);
        pillFromX = pillX;
        pillFromW = pillW;
        progress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(TOTAL);
        animator.setInterpolator(null);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private float selectorProgress() {
        return Math.min(1f, progress * TOTAL / DURATION);
    }

    private static float phase(float elapsed, long start, long duration) {
        return Math.max(0f, Math.min(1f, (elapsed - start) / duration));
    }

    private int horizontalPadding() {
        return dp(14);
    }

    private float cardHeight(float cardWidth) {
        return Math.round(cardWidth * 0.5f);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final float cardWidth = (width - horizontalPadding() * 2 - dp(12) * (COUNT - 1)) / (float) COUNT;
        final int height = (int) (dp(10) + cardHeight(cardWidth) + dp(12) + dp(28) + dp(14));
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        final float cardWidth = (getWidth() - horizontalPadding() * 2 - dp(12) * (COUNT - 1)) / (float) COUNT;
        final float cardHeight = cardHeight(cardWidth);
        for (int i = 0; i < COUNT; i++) {
            final float x = horizontalPadding() + i * (cardWidth + dp(12));
            cards[i].set(x, dp(10), x + cardWidth, dp(10) + cardHeight);
        }
    }

    private int color(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int background = color(Theme.key_windowBackgroundWhite);
        final int accent = color(Theme.key_featuredStickers_addButton);
        final int gray = color(Theme.key_windowBackgroundWhiteGrayText2);
        final boolean dark = AndroidUtilities.computePerceivedBrightness(background) < .5f;

        for (int i = 0; i < COUNT; i++) {
            final float target = i == selected ? 1f : 0f;
            final float t = progress >= 1f ? target : lerp(tintFrom[i], target, CURVE.getInterpolation(selectorProgress()));
            tint[i] = t;
            drawCard(canvas, i, t, i == selected && progress < 1f ? progress * TOTAL : -1f, background, accent, gray, dark);
        }

        for (int i = 0; i < COUNT; i++) {
            labelWidths[i] = textPaint.measureText(labels[i]);
        }
        final float pillHeight = dp(28);
        final float labelY = cards[0].bottom + dp(12);
        final float targetW = labelWidths[selected] + dp(24);
        final float targetX = cards[selected].centerX() - targetW / 2f;
        if (pillX < 0 || progress >= 1f) {
            pillX = targetX;
            pillW = targetW;
        } else {
            final float p = CURVE.getInterpolation(selectorProgress());
            pillX = lerp(pillFromX, targetX, p);
            pillW = lerp(pillFromW, targetW, p);
        }

        final float baseline = labelY + pillHeight / 2f - (textPaint.descent() + textPaint.ascent()) / 2f;
        textPaint.setColor(color(Theme.key_windowBackgroundWhiteBlackText));
        for (int i = 0; i < COUNT; i++) {
            canvas.drawText(labels[i], cards[i].centerX() - labelWidths[i] / 2f, baseline, textPaint);
        }

        rect.set(pillX, labelY, pillX + pillW, labelY + pillHeight);
        paint.setColor(accent);
        canvas.drawRoundRect(rect, pillHeight / 2f, pillHeight / 2f, paint);
        canvas.save();
        path.rewind();
        path.addRoundRect(rect, pillHeight / 2f, pillHeight / 2f, Path.Direction.CW);
        canvas.clipPath(path);
        textPaint.setColor(color(Theme.key_featuredStickers_buttonText));
        for (int i = 0; i < COUNT; i++) {
            canvas.drawText(labels[i], cards[i].centerX() - labelWidths[i] / 2f, baseline, textPaint);
        }
        canvas.restore();

        if (progress < 1f) {
            invalidate();
        }
    }

    private void drawCard(Canvas canvas, int index, float t, float elapsed, int background, int accent, int gray, boolean dark) {
        final RectF card = cards[index];
        final float w = card.width(), h = card.height();
        final float r = dp(12);

        final int plainArea, bubbleArea, bubble, ink;
        if (dark) {
            final int neutral = color(Theme.key_switchTrack);
            plainArea = ColorUtils.blendARGB(ColorUtils.blendARGB(background, neutral, .12f), ColorUtils.blendARGB(background, accent, .14f), t);
            bubbleArea = ColorUtils.blendARGB(ColorUtils.blendARGB(background, neutral, .20f), ColorUtils.blendARGB(background, accent, .24f), t);
            bubble = ColorUtils.blendARGB(ColorUtils.blendARGB(background, neutral, .32f), ColorUtils.blendARGB(background, accent, .40f), t);
            ink = ColorUtils.blendARGB(ColorUtils.blendARGB(background, neutral, .62f), ColorUtils.blendARGB(background, accent, .88f), t);
        } else {
            plainArea = ColorUtils.blendARGB(ColorUtils.blendARGB(background, gray, .06f), ColorUtils.blendARGB(background, accent, .08f), t);
            bubbleArea = ColorUtils.blendARGB(ColorUtils.blendARGB(background, gray, .16f), ColorUtils.blendARGB(background, accent, .22f), t);
            bubble = background;
            ink = ColorUtils.blendARGB(ColorUtils.blendARGB(background, gray, .50f), ColorUtils.blendARGB(background, accent, .62f), t);
        }

        if (t > 0f) {
            ringPaint.setColor(accent);
            ringPaint.setAlpha((int) (255 * t));
            rect.set(card);
            rect.inset(-dp(3), -dp(3));
            canvas.drawRoundRect(rect, r + dp(3), r + dp(3), ringPaint);
        }

        paint.setColor(index == SharedConfig.MESSAGE_STYLE_PLAIN ? plainArea : bubbleArea);
        canvas.drawRoundRect(card, r, r, paint);

        linePaint.setStrokeWidth(Math.max(dpf2(2.2f), w * .026f));
        linePaint.setColor(ink);
        final boolean[] bubbles = ROW_BUBBLES[index];
        final float[] centers = ROW_CENTERS[index];
        final float stroke = linePaint.getStrokeWidth();
        for (int row = 0; row < 2; row++) {
            final float re = elapsed - row * ROW_STAGGER;
            float bubbleScale = 1f, linesOut = 1f;
            if (elapsed >= 0) {
                linesOut = 1f - CubicBezierInterpolator.EASE_IN.getInterpolation(phase(re, 0, LINES_OUT));
                bubbleScale = re < BUBBLE_IN_START
                    ? 1f - CubicBezierInterpolator.EASE_IN.getInterpolation(phase(re, BUBBLE_OUT_START, BUBBLE_OUT))
                    : CubicBezierInterpolator.EASE_OUT.getInterpolation(phase(re, BUBBLE_IN_START, BUBBLE_IN));
            }
            final float cy = card.top + h * centers[row];
            final float avatarR = w * .052f;
            final float avatarX = card.left + w * .15f;
            final float lineX = card.left + w * .29f;
            final float lineGap = h * .08f;
            float avatarY = cy;
            float lineEnd = card.right - w * .06f;
            if (bubbles[row]) {
                final float bl = card.left + w * .24f;
                final float br = card.left + w * (row == 1 ? .83f : .895f);
                final float bt = cy - h * .15f, bb = cy + h * .15f;
                lineEnd = br - w * .032f - stroke / 2f - dp(2);
                avatarY = bb - avatarR - h * .01f;
                final float right = bl + (br - bl) * bubbleScale;
                if (right - bl > dpf2(1.5f)) {
                    final float br2 = Math.min(w * .045f, (right - bl) / 2f);
                    paint.setColor(bubble);
                    rect.set(bl, bt, right, bb);
                    canvas.drawRoundRect(rect, br2, br2, paint);
                    path.rewind();
                    path.moveTo(bl + br2, bb);
                    path.lineTo(bl - w * .03f * Math.min(1f, bubbleScale * 3f), bb);
                    path.quadTo(bl, bb - h * .02f, bl, bb - h * .09f);
                    path.close();
                    canvas.drawPath(path, paint);
                }
            }
            paint.setColor(bubbles[row] ? bubble : ink);
            canvas.drawCircle(avatarX, avatarY, avatarR, paint);
            for (int k = 0; k < 3; k++) {
                float len = Math.min(w * LINES[row][k], lineEnd - lineX);
                if (elapsed >= 0) {
                    len *= re < LINES_IN_START ? linesOut : CubicBezierInterpolator.EASE_OUT.getInterpolation(phase(re, LINES_IN_START + k * LINE_STAGGER, LINE_IN));
                }
                if (len > stroke * .25f) {
                    final float y = cy + (k - 1) * lineGap;
                    canvas.drawLine(lineX, y, lineX + len, y, linePaint);
                }
            }
        }
    }

    private int indexAt(float x) {
        for (int i = 0; i < COUNT; i++) {
            final float half = dp(6);
            if (x >= cards[i].left - half && x <= cards[i].right + half) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressedIndex = indexAt(event.getX());
            return pressedIndex >= 0;
        } else if (action == MotionEvent.ACTION_UP) {
            final int index = indexAt(event.getX());
            if (index >= 0 && index == pressedIndex) {
                select(index);
            }
            pressedIndex = -1;
            return true;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            pressedIndex = -1;
        }
        return pressedIndex >= 0;
    }

    private void select(int index) {
        if (index == selected) {
            return;
        }
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
        setSelected(index, true);
        if (delegate != null) {
            delegate.onStyleSelected(index, cards[index].centerX());
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Button");
        info.setClickable(true);
        info.setText(LocaleController.getString(R.string.MessageStyle) + ", " + labels[selected]);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        select((selected + 1) % COUNT);
        return true;
    }
}
