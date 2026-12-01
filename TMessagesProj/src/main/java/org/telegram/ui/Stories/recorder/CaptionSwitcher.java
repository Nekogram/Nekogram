package org.telegram.ui.Stories.recorder;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.ButtonBounce;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.Text;

/**
 * While a caption of a story's video is edited: the caption before it in a pill above the text and the one after it in
 * a pill below, each between two arrows. Pressing one goes on to edit that caption: its text flies out of the pill into
 * the caption's place, growing to the caption's size, while the text that was edited flies into the other pill,
 * shrinking; the pills take their new widths meanwhile.
 *
 * Covers its parent, drawing everything itself (the parent lays out only the children it knows); takes only the
 * touches on the pills.
 */
public class CaptionSwitcher extends View {

    private static final long SWITCH_MS = 320;
    private static final float TEXT_DP = 14, HEIGHT_DP = 30, ARROW_DP = 14, PAD_DP = 10, GAP_DP = 7, DISTANCE_DP = 8;

    private final class Pill {
        final int delta; // −1: the caption before, above the text; +1: the one after, below
        final Drawable arrow;
        final ButtonBounce bounce = new ButtonBounce(CaptionSwitcher.this);
        final AnimatedFloat shown = new AnimatedFloat(CaptionSwitcher.this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
        final AnimatedFloat width = new AnimatedFloat(CaptionSwitcher.this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
        final RectF bounds = new RectF();
        String string;
        Text text;
        // while switching: what it showed before
        Text oldText;
        float oldWidth;
        boolean hadText;

        Pill(int delta) {
            this.delta = delta;
            arrow = getContext().getResources().getDrawable(delta < 0 ? R.drawable.caption_arrow_up : R.drawable.caption_arrow_down).mutate();
        }

        float fullWidth(Text t) {
            return t == null ? 0 : dp(PAD_DP + ARROW_DP + GAP_DP) + t.getWidth() + dp(GAP_DP + ARROW_DP + PAD_DP);
        }

        void set(String s) {
            if (TextUtils.equals(s, string)) return;
            string = s;
            text = s == null ? null : new Text(s, TEXT_DP, AndroidUtilities.bold()).ellipsize(Math.max(dp(40), getWidth() - dp(48 + 2 * (PAD_DP + ARROW_DP + GAP_DP))));
            invalidate();
        }

        float centerY() {
            final float h = dp(HEIGHT_DP);
            return delta < 0 ? Math.max(dp(8) + h / 2f, captionTop - dp(DISTANCE_DP) - h / 2f) : captionBottom + dp(DISTANCE_DP) + h / 2f;
        }
    }

    private final Pill[] pills = {new Pill(-1), new Pill(+1)};
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint flyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Pill pressed;

    // the caption on screen, in this view's coordinates
    // its middle; the top and bottom of the box around it; how it's turned (degrees) and scaled there; where its
    // text is laid out from its middle, in its own (unscaled, unturned) pixels: the left and top of the lines' box,
    // and how wide that box is (the text wraps in it)
    private float captionX, captionY, captionTop, captionBottom, captionRotation, captionScale = 1f, captionTextX, captionTextY, captionTextWidth;
    private Layout.Alignment captionAlignment = Layout.Alignment.ALIGN_CENTER;
    private int captionColor = 0xFFFFFFFF;
    private float shadowRadius, shadowDx, shadowDy;
    private int shadowColor;
    private float flyOutTextX, flyOutTextY, flyOutTextWidth; // the same of the caption that was edited before the switch

    // the flying texts laid out as the caption lays its text out (one line, or wrapped into two or three)
    private final StaticLayout[] flyLayouts = new StaticLayout[2];
    private final String[] flyLayoutTexts = new String[2];
    private final float[] flyLayoutSizes = new float[4]; // width, text size of each

    private StaticLayout flyLayout(int index, String text, float width) {
        final int w = Math.max(1, (int) Math.ceil(width));
        if (flyLayouts[index] == null || !text.equals(flyLayoutTexts[index]) || flyLayoutSizes[index * 2] != w || flyLayoutSizes[index * 2 + 1] != flyPaint.getTextSize()) {
            flyLayoutTexts[index] = text;
            flyLayoutSizes[index * 2] = w;
            flyLayoutSizes[index * 2 + 1] = flyPaint.getTextSize();
            flyLayouts[index] = StaticLayout.Builder.obtain(text, 0, text.length(), flyPaint, w)
                .setAlignment(captionAlignment)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .setIncludePad(true)
                .setMaxLines(3)
                .build();
        }
        return flyLayouts[index];
    }

    // the switch going on
    private long switchStart;
    private Pill switchFrom;
    private String flyIn, flyOut;

    private Utilities.Callback<Integer> onClick;
    private Utilities.Callback<Float> onSwitchProgress;

    public CaptionSwitcher(Context context) {
        super(context);
    }

    /** A pill was pressed: −1 the caption before, +1 the one after. */
    public void setOnClick(Utilities.Callback<Integer> listener) {
        onClick = listener;
    }

    /** While a switch animates: how far it is, 0..1 (eased); 1 once, when it ends. */
    public void setOnSwitchProgress(Utilities.Callback<Float> listener) {
        onSwitchProgress = listener;
    }

    /**
     * Where the caption is on screen now and how its text is drawn there, so that a text flying into its place ends
     * exactly on the real one: its middle ({@code x}, {@code y}), the {@code top} and {@code bottom} of the box around
     * it, its {@code rotation} (degrees) and {@code scale} there, the view's own {@code paint}, and where the text
     * is laid out from the view's middle in the view's own pixels ({@code textX}, {@code textY}: the left and top of
     * the lines' box, {@code textWidth}: its width, {@code alignment}: of the lines in it).
     */
    public void setCaption(float x, float y, float top, float bottom, float rotation, float scale, TextPaint paint, int color, float textX, float textY, float textWidth, Layout.Alignment alignment) {
        // the pills follow the caption (it moves up as the keyboard opens)
        final boolean moved = captionX != x || captionY != y || captionTop != top || captionBottom != bottom;
        captionX = x;
        captionY = y;
        captionTop = top;
        captionBottom = bottom;
        captionRotation = rotation;
        captionScale = scale;
        captionTextX = textX;
        captionTextY = textY;
        captionTextWidth = textWidth;
        if (alignment != null && alignment != captionAlignment) {
            captionAlignment = alignment;
            flyLayouts[0] = flyLayouts[1] = null;
        }
        captionColor = color;
        flyPaint.set(paint);
        flyPaint.setTextAlign(Paint.Align.LEFT);
        // the caption's shadow (the plain style): drawn with the flying text's own alpha, see drawFlying
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            shadowRadius = paint.getShadowLayerRadius();
            shadowDx = paint.getShadowLayerDx();
            shadowDy = paint.getShadowLayerDy();
            shadowColor = paint.getShadowLayerColor();
        } else {
            shadowRadius = 0;
        }
        if (moved || isSwitching()) invalidate();
    }

    /** The captions before and after the edited one (null: none), when not {@link #isSwitching}. */
    public void setTexts(CharSequence before, CharSequence after) {
        if (isSwitching()) return;
        pills[0].set(before == null ? null : before.toString());
        pills[1].set(after == null ? null : after.toString());
    }

    public boolean isSwitching() {
        return switchFrom != null;
    }

    /**
     * The edited caption has become the one {@code delta} from it: {@code was} was edited until now, {@code before} and
     * {@code after} are its neighbours from now on.
     */
    public void startSwitch(int delta, CharSequence was, float wasTextX, float wasTextY, float wasTextWidth, CharSequence before, CharSequence after) {
        finishSwitch();
        flyOutTextX = wasTextX;
        flyOutTextY = wasTextY;
        flyOutTextWidth = wasTextWidth;
        final Pill from = pills[delta < 0 ? 0 : 1];
        for (Pill p : pills) {
            p.oldText = p.text;
            p.hadText = p.text != null;
            p.oldWidth = p.width.get();
        }
        flyIn = from.string;
        flyOut = was == null ? "" : was.toString();
        pills[0].set(before == null ? null : before.toString());
        pills[1].set(after == null ? null : after.toString());
        switchFrom = from;
        switchStart = SystemClock.elapsedRealtime();
        invalidate();
    }

    /** Ends the switch animation at once. */
    public void finishSwitch() {
        if (switchFrom == null) return;
        switchFrom = null;
        for (Pill p : pills) {
            p.oldText = null;
            p.width.set(p.fullWidth(p.text), true);
        }
        if (onSwitchProgress != null) onSwitchProgress.run(1f);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w == oldw) return;
        for (Pill p : pills) { // their texts are cut to this view's width
            final String s = p.string;
            p.string = null;
            p.text = null;
            p.set(s);
        }
    }

    private static float range(float t, float from, float to) {
        return Utilities.clamp((t - from) / (to - from), 1f, 0f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float e = 1f;
        boolean switching = switchFrom != null;
        if (switching) {
            final float t = (SystemClock.elapsedRealtime() - switchStart) / (float) SWITCH_MS;
            if (t >= 1f) {
                finishSwitch();
                switching = false;
            } else {
                e = CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(t);
                if (onSwitchProgress != null) onSwitchProgress.run(e);
                invalidate();
            }
        }
        for (Pill p : pills) {
            final float shown = p.shown.set(p.text != null);
            final float target = p.fullWidth(p.text);
            final float width;
            float textAlpha = 1f, oldTextAlpha = 0f;
            if (switching) {
                // from what it showed to what it shows now, in step with the flying texts
                width = lerp(p.hadText ? p.oldWidth : target, p.text != null ? target : p.oldWidth, e);
                p.width.set(width, true);
                if (p == switchFrom) {
                    oldTextAlpha = 1f - range(e, 0f, .25f); // its text leaves for the caption
                    textAlpha = range(e, .5f, 1f);
                } else {
                    oldTextAlpha = 1f - range(e, 0f, .4f);
                    textAlpha = range(e, .75f, 1f); // the text that was edited lands here
                }
            } else {
                width = p.width.set(target, shown <= 0);
            }
            if (shown <= 0 || width <= 0) {
                p.bounds.setEmpty();
                continue;
            }
            final float cy = p.centerY(), h = dp(HEIGHT_DP);
            final float cx = Utilities.clamp(captionX, getWidth() - dp(8) - width / 2f, dp(8) + width / 2f);
            p.bounds.set(cx - width / 2f, cy - h / 2f, cx + width / 2f, cy + h / 2f);
            final float scale = p.bounce.getScale(.04f) * lerp(.8f, 1f, shown);
            canvas.save();
            canvas.scale(scale, scale, cx, cy);
            backgroundPaint.setColor(Theme.multAlpha(0x8C000000, shown));
            canvas.drawRoundRect(p.bounds, h / 2f, h / 2f, backgroundPaint);
            final int arrow = dp(ARROW_DP);
            p.arrow.setAlpha((int) (0xD9 * shown));
            for (int side = 0; side < 2; ++side) {
                final int left = (int) (side == 0 ? p.bounds.left + dp(PAD_DP) : p.bounds.right - dp(PAD_DP) - arrow);
                p.arrow.setBounds(left, (int) (cy - arrow / 2f), left + arrow, (int) (cy - arrow / 2f) + arrow);
                p.arrow.draw(canvas);
            }
            canvas.save();
            canvas.clipRect(p.bounds.left + dp(PAD_DP + ARROW_DP), p.bounds.top, p.bounds.right - dp(PAD_DP + ARROW_DP), p.bounds.bottom);
            if (p.oldText != null && oldTextAlpha > 0) {
                p.oldText.draw(canvas, cx - p.oldText.getWidth() / 2f, cy, 0xFFFFFFFF, .85f * shown * oldTextAlpha);
            }
            if (p.text != null && textAlpha > 0) {
                p.text.draw(canvas, cx - p.text.getWidth() / 2f, cy, 0xFFFFFFFF, .85f * shown * textAlpha);
            }
            canvas.restore();
            canvas.restore();
        }
        if (switching) {
            final Pill from = switchFrom, to = pills[from == pills[0] ? 1 : 0];
            // out of the pressed pill, into the caption's place
            drawFlying(canvas, 0, flyIn, from, 1f - e, captionTextX, captionTextY, captionTextWidth, range(e, 0f, .25f));
            // out of the caption's place, into the other pill
            drawFlying(canvas, 1, flyOut, to, e, flyOutTextX, flyOutTextY, flyOutTextWidth, 1f - range(e, .75f, 1f));
        }
    }

    /**
     * {@code text} somewhere between the caption's place ({@code t} 0: drawn exactly as the caption's view draws it —
     * the view's paint under the view's own scale and rotation, its lines laid out in a box as wide as the view's and
     * placed where the view's is) and {@code pill} ({@code t} 1: upright, the pills' size, the lines' box around its
     * middle).
     */
    private void drawFlying(Canvas canvas, int index, String text, Pill pill, float t, float textX, float textY, float textWidth, float alpha) {
        if (TextUtils.isEmpty(text) || alpha <= 0 || textWidth <= 0) return;
        flyPaint.setColor(Theme.multAlpha(captionColor, alpha));
        // a shadow layer keeps its own alpha whatever the text's is: faded by hand, or it stays black under fading text
        if (shadowRadius > 0) {
            flyPaint.setShadowLayer(shadowRadius, shadowDx, shadowDy, Theme.multAlpha(shadowColor, alpha * alpha));
        } else {
            flyPaint.clearShadowLayer();
        }
        final StaticLayout layout = flyLayout(index, text, textWidth);
        final float pillScale = dpf2(TEXT_DP) / Math.max(1f, flyPaint.getTextSize());
        final float pillTextX = -layout.getWidth() / 2f, pillTextY = -layout.getHeight() / 2f;
        final float scale = lerp(captionScale, pillScale, t);
        canvas.save();
        canvas.translate(lerp(captionX, pill.bounds.isEmpty() ? captionX : pill.bounds.centerX(), t), lerp(captionY, pill.centerY(), t));
        canvas.rotate(lerp(captionRotation, 0f, t));
        canvas.scale(scale, scale);
        canvas.translate(lerp(textX, pillTextX, t), lerp(textY, pillTextY, t));
        layout.draw(canvas);
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            pressed = null;
            for (Pill p : pills) {
                if (p.text != null && p.bounds.contains(event.getX(), event.getY())) {
                    pressed = p;
                    p.bounce.setPressed(true);
                    return true;
                }
            }
            return false; // not on a pill: whatever is under this view
        }
        if (pressed == null) return false;
        if (event.getAction() == MotionEvent.ACTION_MOVE) {
            if (!pressed.bounds.contains(event.getX(), event.getY())) {
                pressed.bounce.setPressed(false);
                pressed = null;
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            final Pill p = pressed;
            pressed = null;
            p.bounce.setPressed(false);
            if (event.getAction() == MotionEvent.ACTION_UP && onClick != null) onClick.run(p.delta);
        }
        return true;
    }
}
