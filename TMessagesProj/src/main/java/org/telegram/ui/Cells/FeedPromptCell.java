package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;
import java.util.HashSet;

/**
 * [NEWS-PROMPT] The feed's service card: optional art, title, subtitle, chips, buttons and a close ×. A new state fades
 * over while the height glides; a dismissed card folds away. The interests block (FeedCategoriesCell) is one of these.
 */
public class FeedPromptCell extends ViewGroup implements NotificationCenter.NotificationCenterDelegate {
    protected final Theme.ResourcesProvider resourcesProvider;
    protected final int currentAccount;
    protected final TextView title;
    protected final ArrayList<Chip> chips = new ArrayList<>();
    protected final ArrayList<PromptButton> buttons = new ArrayList<>();
    private TextView subtitle;
    private View art;
    private ImageView close;

    private int artTop, titleTop, titleHeight, subtitleTop, chipsTop, buttonsTop, naturalHeight;

    public FeedPromptCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.currentAccount = currentAccount;
        setWillNotDraw(false);
        title = new TextView(context);
        title.setTextSize(13);
        title.setTypeface(AndroidUtilities.bold());
        title.setIncludeFontPadding(false);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        addView(title);
    }

    // MARK: parts

    protected void setSubtitle(CharSequence text) {
        if (TextUtils.isEmpty(text)) {
            if (subtitle != null) subtitle.setVisibility(GONE);
            return;
        }
        if (subtitle == null) {
            subtitle = new TextView(getContext());
            subtitle.setTextSize(13);
            subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
            subtitle.setLineSpacing(dp(1.5f), 1f);
            subtitle.setIncludeFontPadding(false);
            ThemeBind.textColor(subtitle, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
            addView(subtitle);
        }
        subtitle.setVisibility(VISIBLE);
        subtitle.setText(text);
    }

    protected void setArt(View view) {
        if (art == view) return;
        if (art != null) removeView(art);
        art = view;
        if (art != null) addView(art);
    }

    protected void setClose(Runnable onClose) {
        if (onClose == null) {
            if (close != null) close.setVisibility(GONE);
            return;
        }
        if (close == null) {
            // as the chat list hint's dismiss (DialogsHintCell)
            close = new ImageView(getContext());
            close.setScaleType(ImageView.ScaleType.FIT_CENTER);
            close.setImageResource(R.drawable.msg_close);
            close.setPadding(dp(6), dp(6), dp(6), dp(6));
            ThemeBind.colorFilter(close, Theme.key_windowBackgroundWhiteGrayText, resourcesProvider, PorterDuff.Mode.SRC_IN);
            close.setBackground(Theme.AdaptiveRipple.filledCircle());
            close.setContentDescription(LocaleController.getString(R.string.Close));
            addView(close);
        }
        close.setVisibility(VISIBLE);
        close.setOnClickListener(v -> onClose.run());
    }

    protected Chip addChip(CharSequence text, Drawable icon) {
        Chip chip = new Chip(getContext());
        chip.setTextSize(13);
        chip.setTypeface(AndroidUtilities.bold());
        chip.setIncludeFontPadding(false);
        chip.setGravity(Gravity.CENTER);
        chip.setText(text);
        chip.setPadding(dp(icon != null ? 8 : 11), 0, dp(11), 0);
        if (icon != null) {
            icon.setBounds(0, 0, dp(19), dp(19));
            chip.setCompoundDrawablesRelative(icon, null, null, null);
            chip.setCompoundDrawablePadding(dp(5));
        }
        ScaleStateListAnimator.apply(chip);
        chip.setContentDescription(text);
        chips.add(chip);
        addView(chip);
        return chip;
    }

    protected PromptButton addButton(CharSequence text, boolean primary) {
        PromptButton button = new PromptButton(getContext(), primary);
        button.setText(text);
        button.setContentDescription(text);
        buttons.add(button);
        addView(button);
        return button;
    }

    protected void clearChipsAndButtons() {
        for (Chip chip : chips) removeView(chip);
        for (PromptButton button : buttons) removeView(button);
        chips.clear();
        buttons.clear();
    }

    // MARK: layout

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec), available = width - (bare ? BARE_START + dp(14) : dp(28));
        boolean hasClose = close != null && close.getVisibility() == VISIBLE;
        int textWidth = width - 2 * dp(hasClose ? 40 : 14);
        int y = dp(11);
        if (art != null) {
            LayoutParams lp = art.getLayoutParams();
            art.measure(MeasureSpec.makeMeasureSpec(lp != null && lp.width > 0 ? lp.width : available, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(lp != null && lp.height > 0 ? lp.height : dp(64), MeasureSpec.EXACTLY));
            artTop = dp(15);
            y = artTop + art.getMeasuredHeight() + dp(13);
        }
        if (hasClose) close.measure(MeasureSpec.makeMeasureSpec(dp(36), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(36), MeasureSpec.EXACTLY));
        // the title's box holds its whole line (descenders were cut); a longer title wraps
        title.measure(MeasureSpec.makeMeasureSpec(textWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        if (title.getLineCount() <= 1) {
            title.measure(MeasureSpec.makeMeasureSpec(textWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(20), MeasureSpec.EXACTLY));
        }
        titleTop = y;
        titleHeight = title.getMeasuredHeight();
        y += titleHeight + dp(5);
        if (bare) {
            // [NEWS-SETTINGS] chips alone in a settings island: no title, no divider
            titleHeight = 0;
            y = dp(10);
        }
        if (subtitle != null && subtitle.getVisibility() == VISIBLE) {
            subtitle.measure(MeasureSpec.makeMeasureSpec(textWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            subtitleTop = y - dp(1);
            y = subtitleTop + subtitle.getMeasuredHeight() + dp(9);
        }
        chipsTop = y;
        int x = 0;
        for (Chip chip : chips) {
            chip.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(28), MeasureSpec.EXACTLY));
            if (x > 0 && x + chip.getMeasuredWidth() > available) { x = 0; y += dp(34); }
            x += chip.getMeasuredWidth() + dp(5);
        }
        if (!chips.isEmpty()) y += dp(28);
        if (!buttons.isEmpty()) {
            if (!chips.isEmpty()) y += dp(12);
            else y += dp(2);
            buttonsTop = y;
            int rowWidth = 0;
            for (PromptButton button : buttons) {
                button.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(PromptButton.HEIGHT), MeasureSpec.EXACTLY));
                rowWidth += button.getMeasuredWidth() + (rowWidth > 0 ? dp(8) : 0);
            }
            // side by side the buttons share the width equally
            int widest = 0;
            for (PromptButton button : buttons) widest = Math.max(widest, button.getMeasuredWidth());
            int shared = Math.min(widest, (available - dp(8) * (buttons.size() - 1)) / buttons.size());
            for (PromptButton button : buttons) {
                button.measure(MeasureSpec.makeMeasureSpec(shared, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(PromptButton.HEIGHT), MeasureSpec.EXACTLY));
            }
            y += dp(PromptButton.HEIGHT);
        }
        // a card ending with its title ends 10dp under the title box
        if (chips.isEmpty() && buttons.isEmpty() && (subtitle == null || subtitle.getVisibility() != VISIBLE) && !bare) {
            y -= dp(art != null ? 8 : 5);
        }
        naturalHeight = y + dp(bare ? 14 : 13);
        int height = naturalHeight;
        if (heightFrom >= 0) height = Math.round(AndroidUtilities.lerp(heightFrom, naturalHeight, heightProgress));
        height = Math.round(height * fold);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        final int width = getWidth();
        if (art != null) {
            int left = (width - art.getMeasuredWidth()) / 2;
            art.layout(left, artTop, left + art.getMeasuredWidth(), artTop + art.getMeasuredHeight());
        }
        if (close != null && close.getVisibility() == VISIBLE) {
            close.layout(width - dp(8) - dp(36), dp(4), width - dp(8), dp(40));
        }
        boolean hasClose = close != null && close.getVisibility() == VISIBLE;
        int textLeft = dp(hasClose ? 40 : 14);
        title.layout(textLeft, titleTop, width - textLeft, titleTop + titleHeight);
        if (subtitle != null && subtitle.getVisibility() == VISIBLE) {
            subtitle.layout(textLeft, subtitleTop, width - textLeft, subtitleTop + subtitle.getMeasuredHeight());
        }
        final int available = width - (bare ? BARE_START + dp(14) : dp(28)), n = chips.size();
        int y = chipsTop, i = 0;
        while (i < n) {
            int j = i, rowW = 0;
            while (j < n) {
                int w = chips.get(j).getMeasuredWidth();
                int next = rowW == 0 ? w : rowW + dp(5) + w;
                if (rowW > 0 && next > available) break;
                rowW = next;
                j++;
            }
            int x = bare ? (LocaleController.isRTL ? width - BARE_START - rowW : BARE_START) : (width - rowW) / 2;
            for (int k = i; k < j; k++) {
                View chip = chips.get(LocaleController.isRTL ? i + j - 1 - k : k);
                chip.layout(x, y, x + chip.getMeasuredWidth(), y + dp(28));
                x += chip.getMeasuredWidth() + dp(5);
            }
            i = j;
            y += dp(34);
        }
        if (!buttons.isEmpty()) {
            int rowW = 0;
            for (PromptButton button : buttons) rowW += button.getMeasuredWidth() + (rowW > 0 ? dp(8) : 0);
            int x = (width - rowW) / 2;
            for (int k = 0; k < buttons.size(); k++) {
                View button = buttons.get(LocaleController.isRTL ? buttons.size() - 1 - k : k);
                button.layout(x, buttonsTop, x + button.getMeasuredWidth(), buttonsTop + button.getMeasuredHeight());
                x += button.getMeasuredWidth() + dp(8);
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bare) return;
        canvas.drawLine(dp(14), getHeight() - 1, getWidth() - dp(14), getHeight() - 1, Theme.dividerPaint);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        // a folding or gliding card shows only what fits its current height
        boolean clip = fold < 1f || heightFrom >= 0;
        if (clip) {
            canvas.save();
            canvas.clipRect(0, 0, getWidth(), getHeight() - 1);
        }
        super.dispatchDraw(canvas);
        if (clip) canvas.restore();
    }

    // MARK: motion

    private float fold = 1f;
    private int heightFrom = -1;
    private float heightProgress = 1f;
    private ValueAnimator foldAnimator, stateAnimator;

    /** The card folds up (content fading, height to zero), then {@code done} takes it out of the list. */
    public void foldAway(Runnable done) {
        if (foldAnimator != null) return;
        if (!isAttachedToWindow() || getHeight() == 0) {
            if (done != null) done.run();
            return;
        }
        final boolean[] called = new boolean[1];
        final Runnable finish = () -> {
            if (called[0]) return;
            called[0] = true;
            if (done != null) done.run();
        };
        foldAnimator = ValueAnimator.ofFloat(1f, 0f);
        foldAnimator.addUpdateListener(a -> {
            fold = (float) a.getAnimatedValue();
            float contentAlpha = Math.max(0f, (fold - .35f) / .65f);
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setAlpha(contentAlpha);
            requestLayout();
            if (fold * naturalHeight < 1f) finish.run();
        });
        foldAnimator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                finish.run();
            }
        });
        foldAnimator.setDuration(380);
        foldAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        foldAnimator.start();
    }

    protected void resetFold() {
        if (foldAnimator != null) {
            foldAnimator.removeAllListeners();
            foldAnimator.cancel();
            foldAnimator = null;
        }
        if (fold < 1f) {
            fold = 1f;
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setAlpha(1f);
            requestLayout();
        }
    }

     /** A new state: the old content fades out, the new one in, while the height glides. */
    protected void morphTo(Runnable rebuild) {
        if (!isAttachedToWindow() || getHeight() == 0) {
            if (stateAnimator != null) stateAnimator.cancel();
            rebuild.run();
            return;
        }
        if (stateAnimator != null) {
            stateAnimator.removeAllListeners();
            stateAnimator.cancel();
        }
        final int from = getHeight();
        ValueAnimator out = ValueAnimator.ofFloat(1f, 0f);
        stateAnimator = out;
        out.addUpdateListener(a -> {
            float v = (float) a.getAnimatedValue();
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setAlpha(v);
        });
        out.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                heightFrom = from;
                heightProgress = 0f;
                rebuild.run();
                for (int i = 0; i < getChildCount(); i++) {
                    getChildAt(i).setAlpha(0f);
                    getChildAt(i).setTranslationY(dp(6));
                }
                ValueAnimator in = ValueAnimator.ofFloat(0f, 1f);
                stateAnimator = in;
                in.addUpdateListener(a -> {
                    heightProgress = (float) a.getAnimatedValue();
                    float alpha = Math.min(1f, heightProgress * 1.4f);
                    for (int i = 0; i < getChildCount(); i++) {
                        getChildAt(i).setAlpha(alpha);
                        getChildAt(i).setTranslationY(dp(6) * (1f - heightProgress));
                    }
                    requestLayout();
                });
                in.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        heightFrom = -1;
                        heightProgress = 1f;
                        for (int i = 0; i < getChildCount(); i++) {
                            getChildAt(i).setAlpha(1f);
                            getChildAt(i).setTranslationY(0);
                        }
                        requestLayout();
                    }
                });
                in.setDuration(360);
                in.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                in.start();
            }
        });
        out.setDuration(130);
        out.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        out.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.emojiLoaded);
    }
    @Override protected void onDetachedFromWindow() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded);
        if (stateAnimator != null) stateAnimator.end();
        super.onDetachedFromWindow();
    }
    @Override public void didReceivedNotification(int id, int account, Object... args) {
        for (Chip chip : chips) chip.invalidate();
    }

    // MARK: chip

    /** The interests' chip: a 10% accent pill, filled with the Save button's accent from the touch point once selected. */
    public class Chip extends TextView implements Theme.Colorable {
        AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable animatedEmoji;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF bounds = new RectF();
        private ValueAnimator animator;
        private float fill, touchX = -1, touchY;

        public Chip(Context context) {
            super(context);
            setForeground(Theme.createSimpleSelectorRoundRectDrawable(dp(14), 0, Theme.multAlpha(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider), .25f)));
        }

        public void setChecked(boolean checked, boolean animated) {
            if (animated && isSelected() == checked) return;
            setSelected(checked);
            if (animator != null) animator.cancel();
            if (!animated) {
                fill = checked ? 1 : 0;
                updateTextColor();
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(fill, checked ? 1 : 0);
            animator.setDuration(280);
            animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            animator.addUpdateListener(a -> {
                fill = (float) a.getAnimatedValue();
                updateTextColor();
                invalidate();
            });
            animator.start();
        }

        private boolean textColorApplied;

        @Override
        public void updateColors() {
            try {
                if (textColorApplied) {
                    updateTextColor();
                }
                final int rippleColor = Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider), .25f);
                if (rippleColor != lastRippleColor) {
                    lastRippleColor = rippleColor;
                    Theme.setSelectorDrawableColor(getForeground(), rippleColor, true);
                }
                invalidate();
            } catch (Exception e) {
                FileLog.e(e);
            }
        }

        private int lastRippleColor;

        private void updateTextColor() {
            textColorApplied = true;
            final int color = ColorUtils.blendARGB(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider),
                    Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider), fill);
            if (getCurrentTextColor() != color) {
                setTextColor(color);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchX = event.getX();
                touchY = event.getY();
            }
            return super.onTouchEvent(event);
        }

        @Override protected void onDraw(Canvas canvas) {
            int blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider);
            bounds.set(0, 0, getWidth(), getHeight());
            clip.rewind();
            clip.addRoundRect(bounds, dp(14), dp(14), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            paint.setColor(Theme.multAlpha(blue, .10f));
            canvas.drawRect(bounds, paint);
            if (fill > 0) {
                float x = touchX < 0 ? getWidth() / 2f : touchX;
                float y = touchX < 0 ? getHeight() / 2f : touchY;
                float radius = (float) Math.hypot(Math.max(x, getWidth() - x), Math.max(y, getHeight() - y));
                clip.rewind();
                clip.addCircle(x, y, radius * fill, Path.Direction.CW);
                canvas.clipPath(clip);
                // selected: the Save button's accent
                paint.setColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
                canvas.drawRect(bounds, paint);
            }
            canvas.restore();
            super.onDraw(canvas);
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animatedEmoji != null) animatedEmoji.attach();
        }
        @Override protected void onDetachedFromWindow() {
            if (animator != null) animator.cancel();
            fill = isSelected() ? 1 : 0;
            updateTextColor();
            if (animatedEmoji != null) animatedEmoji.detach();
            super.onDetachedFromWindow();
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.CheckBox");
            info.setCheckable(true);
            info.setChecked(isSelected());
        }
        @Override protected boolean verifyDrawable(Drawable who) {
            return who == animatedEmoji || super.verifyDrawable(who);
        }
    }

    // MARK: button

     /** The card's button: primary (accent fill) or secondary (10% accent); disabled keeps its fill, label at 60%. */
    public class PromptButton extends TextView implements Theme.Colorable {
        static final int HEIGHT = 30;
        private final boolean primary;

        PromptButton(Context context, boolean primary) {
            super(context);
            this.primary = primary;
            setTextSize(14);
            setTypeface(AndroidUtilities.bold());
            setIncludeFontPadding(false);
            setGravity(Gravity.CENTER);
            setSingleLine();
            setEllipsize(TextUtils.TruncateAt.END);
            setPadding(dp(14), 0, dp(14), 0);
            setMinWidth(dp(72));
            ScaleStateListAnimator.apply(this, .04f, 1.2f);
            updateColors();
        }

        @Override public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            updateColors();
        }

        @Override public void updateColors() {
            int accent = Theme.getColor(primary ? Theme.key_featuredStickers_addButton : Theme.key_windowBackgroundWhiteBlueText, resourcesProvider);
            int text = Theme.getColor(primary ? Theme.key_featuredStickers_buttonText : Theme.key_windowBackgroundWhiteBlueText, resourcesProvider);
            setTextColor(isEnabled() ? text : Theme.multAlpha(text, .6f));
            setBackground(Theme.createRoundRectDrawable(dp(HEIGHT / 2f), primary ? accent : Theme.multAlpha(accent, .10f)));
            setForeground(Theme.createSimpleSelectorRoundRectDrawable(dp(HEIGHT / 2f), 0,
                Theme.multAlpha(primary ? text : accent, primary ? .18f : .25f)));
            invalidate();
        }

    }

    // MARK: the generic card

    public static class ChipSpec {
        public final String id;
        public final CharSequence text;
        public final String emoji;
        public long emojiDocumentId;
        public ChipSpec(String id, CharSequence text, String emoji) {
            this.id = id;
            this.text = text;
            this.emoji = emoji;
        }
    }

    public static class ButtonSpec {
        public final CharSequence text;
        public final boolean primary;
        public final boolean enabled;
        public final Runnable onClick;
        public ButtonSpec(CharSequence text, boolean primary, boolean enabled, Runnable onClick) {
            this.text = text;
            this.primary = primary;
            this.enabled = enabled;
            this.onClick = onClick;
        }
    }

    /** One card in the list: its identity (key) and its state; an art factory builds the picture over the title. */
    public static class Prompt {
        public String key;
        public String stateKey;
        public CharSequence title, subtitle;
        /** [NEWS-SETTINGS] just the chip rows (a block inside a settings island): no title, no divider. */
        public boolean bare;
        public Utilities.CallbackReturn<Context, View> art;
        /** [NEWS-PINCH-HINT] the gesture shown (true = out); a change crossfades the art and the title */
        public Boolean pinchOut;
        public String artKey;
        public Runnable onClose;
        public final ArrayList<ChipSpec> chips = new ArrayList<>();
        public final HashSet<String> selected = new HashSet<>();
        public Utilities.Callback<String> onChip;
        public final ArrayList<ButtonSpec> buttons = new ArrayList<>();
        /** Set once the card is to leave: the bound cell folds, then calls this. */
        public Runnable folded;

        public Prompt(String key, String stateKey) {
            this.key = key;
            this.stateKey = stateKey;
        }

        String signature() {
            StringBuilder sb = new StringBuilder(stateKey).append('|').append(bare).append('|').append(title).append('|').append(subtitle).append('|').append(artKey).append('|').append(onClose != null);
            for (ChipSpec chip : chips) sb.append('|').append(chip.id).append(selected.contains(chip.id) ? '+' : '-');
            for (ButtonSpec button : buttons) sb.append('|').append(button.text).append(button.enabled);
            return sb.append('|').append(folded != null).toString();
        }
    }

    private Prompt bound;
    private String boundState, boundArtKey;

    private void bind(Prompt prompt) {
        boolean sameCard = bound != null && bound.key.equals(prompt.key);
        boolean stateChange = sameCard && !TextUtils.equals(boundState, prompt.stateKey);
        if (!sameCard || prompt.folded == null && (fold < 1f || foldAnimator != null)) {
            // a card shown again in a cell that folded one away starts whole
            resetFold();
            if (stateAnimator != null) stateAnimator.end();
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).setAlpha(1f);
                getChildAt(i).setTranslationY(0);
            }
        }
        bound = prompt;
        if (stateChange) {
            boundState = prompt.stateKey;
            morphTo(() -> apply(bound, false));
        } else if (sameCard && boundState != null) {
            // the same state: chips and buttons update in place
            updateInPlace(prompt);
        } else {
            boundState = prompt.stateKey;
            apply(prompt, false);
        }
        if (prompt.folded != null) foldAway(prompt.folded);
    }

    private boolean bare;
    /** the chip tapped last (an anchor for its menu) */
    public static View lastChip;
    /** a chip block's start in a settings island (the header text's left edge) */
    private static final int BARE_START = org.telegram.messenger.AndroidUtilities.dp(20);

    private void apply(Prompt prompt, boolean animated) {
        bare = prompt.bare;
        title.setVisibility(bare ? GONE : VISIBLE);
        title.setText(prompt.title);
        setSubtitle(prompt.subtitle);
        if (!TextUtils.equals(boundArtKey, prompt.artKey)) {
            boundArtKey = prompt.artKey;
            setArt(prompt.art != null ? prompt.art.run(getContext()) : null);
        }
        setClose(prompt.onClose);
        clearChipsAndButtons();
        for (ChipSpec spec : prompt.chips) {
            Drawable icon = null;
            AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable customEmoji = null;
            if (spec.emojiDocumentId != 0) {
                icon = customEmoji = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(null, dp(19));
                customEmoji.setCurrentAccount(currentAccount);
                customEmoji.set(spec.emojiDocumentId, false);
            } else if (spec.emoji != null) {
                icon = Emoji.getEmojiDrawable(spec.emoji);
                if (icon == null) icon = Emoji.getEmojiDrawable(spec.emoji.replace("️", ""));
            }
            CharSequence text = icon == null && spec.emoji != null ? spec.emoji + " " + spec.text : spec.text;
            Chip chip = addChip(Emoji.replaceEmoji(text, null, false), icon);
            chip.setTag(spec.id);
            if (customEmoji != null) {
                chip.animatedEmoji = customEmoji;
                customEmoji.setParentView(chip);
                if (chip.isAttachedToWindow()) customEmoji.attach();
            }
            chip.setChecked(prompt.selected.contains(spec.id), false);
            chip.setOnClickListener(v -> { lastChip = v; if (bound != null && bound.onChip != null) bound.onChip.run(spec.id); });
        }
        for (int i = 0; i < prompt.buttons.size(); i++) {
            ButtonSpec spec = prompt.buttons.get(i);
            PromptButton button = addButton(spec.text, spec.primary);
            button.setEnabled(spec.enabled);
            final int index = i;
            button.setOnClickListener(v -> {
                if (bound != null && index < bound.buttons.size() && bound.buttons.get(index).enabled) bound.buttons.get(index).onClick.run();
            });
        }
        requestLayout();
    }

    private void updateInPlace(Prompt prompt) {
        boolean sameShape = prompt.chips.size() == chips.size() && prompt.buttons.size() == buttons.size();
        for (int i = 0; sameShape && i < chips.size(); i++) {
            sameShape = TextUtils.equals((String) chips.get(i).getTag(), prompt.chips.get(i).id) && TextUtils.equals(chips.get(i).getText().toString(), prompt.chips.get(i).text.toString());
        }
        if (!sameShape) {
            // [NEWS-TRANSLATE] chips came or went: the kept ones stay, new ones fade in, the height glides
            final HashSet<String> before = new HashSet<>();
            for (Chip chip : chips) if (chip.getTag() instanceof String) before.add((String) chip.getTag());
            final int from = getHeight();
            apply(prompt, false);
            if (isAttachedToWindow() && from > 0 && foldAnimator == null) {
                for (Chip chip : chips) if (!before.contains(chip.getTag())) chip.setAlpha(0f);
                if (stateAnimator != null) stateAnimator.cancel();
                heightFrom = from;
                heightProgress = 0f;
                ValueAnimator grow = ValueAnimator.ofFloat(0f, 1f);
                stateAnimator = grow;
                grow.addUpdateListener(a -> {
                    heightProgress = (float) a.getAnimatedValue();
                    for (Chip chip : chips) if (!before.contains(chip.getTag())) chip.setAlpha(Math.min(1f, heightProgress * 1.3f));
                    requestLayout();
                });
                grow.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        heightFrom = -1;
                        heightProgress = 1f;
                        for (Chip chip : chips) chip.setAlpha(1f);
                        requestLayout();
                    }
                });
                grow.setDuration(320);
                grow.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
                grow.start();
            }
            return;
        }
        if (!TextUtils.equals(title.getText(), prompt.title)) {
            // the title crossfades; its height stays one line
            final CharSequence text = prompt.title;
            title.animate().cancel();
            title.animate().alpha(0f).setDuration(125).withEndAction(() -> {
                title.setText(text);
                title.animate().alpha(1f).setDuration(125).withEndAction(null).start();
            }).start();
        }
        if (art instanceof FeedPinchArt && prompt.pinchOut != null) ((FeedPinchArt) art).setPinchOut(prompt.pinchOut, true);
        setSubtitle(prompt.subtitle);
        setClose(prompt.onClose);
        for (int i = 0; i < chips.size(); i++) chips.get(i).setChecked(prompt.selected.contains(prompt.chips.get(i).id), true);
        for (int i = 0; i < buttons.size(); i++) {
            PromptButton button = buttons.get(i);
            ButtonSpec spec = prompt.buttons.get(i);
            if (!TextUtils.equals(button.getText(), spec.text)) button.setText(spec.text);
            button.setEnabled(spec.enabled);
        }
    }

    public static class Factory extends UItem.UItemFactory<FeedPromptCell> {
        static { setup(new Factory()); }
        @Override
        public FeedPromptCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new FeedPromptCell(context, currentAccount, resourcesProvider);
        }
        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((FeedPromptCell) view).bind((Prompt) item.object);
        }
        public static UItem of(Prompt prompt) {
            UItem item = UItem.ofFactory(Factory.class);
            item.object = prompt;
            item.object2 = prompt.signature();
            return item;
        }
        @Override
        public boolean isClickable() { return false; }
        @Override
        public boolean equals(UItem a, UItem b) {
            return ((Prompt) a.object).key.equals(((Prompt) b.object).key);
        }
        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return TextUtils.equals((String) a.object2, (String) b.object2);
        }
    }
}
