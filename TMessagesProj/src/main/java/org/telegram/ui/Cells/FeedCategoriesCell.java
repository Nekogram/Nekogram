package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.graphics.drawable.Drawable;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.tl.TL_feed;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;
import java.util.HashSet;

/** Wrapping interest chips; selection snapshots keep adapter diffing deterministic. */
public class FeedCategoriesCell extends ViewGroup implements NotificationCenter.NotificationCenterDelegate {
    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView title;
    private final int currentAccount;

    public FeedCategoriesCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.currentAccount = currentAccount;
        setWillNotDraw(false);
        title = new TextView(context);
        title.setText(getString(R.string.NewsInterests));
        title.setTextSize(13);
        title.setTypeface(AndroidUtilities.bold());
        title.setIncludeFontPadding(false);
        title.setGravity(android.view.Gravity.CENTER_HORIZONTAL); // [NEWS-CENTER] the block is centred
        ThemeBind.textColor(title, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        addView(title);
    }

    private ArrayList<TL_feed.InterestCategory> boundCategories;

    private void bind(Model model) {
        if (boundCategories != null && boundCategories.equals(model.categories)) {
            for (int i = 0; i < model.categories.size(); i++) {
                TopicChip chip = (TopicChip) getChildAt(i + 1);
                int id = model.categories.get(i).id;
                chip.setChecked(model.selected.contains(id), true);
                chip.setOnClickListener(v -> model.onSelect.run(id));
            }
            return;
        }
        boundCategories = new ArrayList<>(model.categories);
        while (getChildCount() > 1) removeViewAt(getChildCount() - 1);
        for (TL_feed.InterestCategory category : model.categories) {
            TopicChip chip = new TopicChip(getContext());
            chip.setTextSize(13);
            chip.setTypeface(AndroidUtilities.bold());
            chip.setIncludeFontPadding(false);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setText(category.title);
            chip.setPadding(dp(8), 0, dp(11), 0);
            Drawable icon = null;
            if (category.emoji_document_id != 0) {
                chip.animatedEmoji = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(chip, dp(19));
                chip.animatedEmoji.setCurrentAccount(currentAccount);
                chip.animatedEmoji.set(category.emoji_document_id, false);
                icon = chip.animatedEmoji;
            } else if (category.emoji != null) {
                icon = Emoji.getEmojiDrawable(category.emoji);
                if (icon == null) icon = Emoji.getEmojiDrawable(category.emoji.replace("\uFE0F", ""));
                if (icon == null) chip.setText(category.emoji + " " + category.title);
            }
            if (icon != null) {
                icon.setBounds(0, 0, dp(19), dp(19));
                chip.setCompoundDrawablesRelative(icon, null, null, null);
                chip.setCompoundDrawablePadding(dp(5));
            }
            chip.setChecked(model.selected.contains(category.id), false);
            ScaleStateListAnimator.apply(chip);
            chip.setContentDescription(category.title);
            chip.setOnClickListener(v -> model.onSelect.run(category.id));
            addView(chip);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec), available = width - dp(28);
        // The title's box holds its whole line (13sp bold runs past 14dp: descenders were cut); the text stays where it was.
        title.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(20), MeasureSpec.EXACTLY));
        int x = 0, y = dp(36); // [NEWS-CENTER] +1dp above the title, +3dp under it
        for (int i = 1; i < getChildCount(); i++) {
            View chip = getChildAt(i);
            chip.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(dp(28), MeasureSpec.EXACTLY));
            if (x > 0 && x + chip.getMeasuredWidth() > available) { x = 0; y += dp(34); }
            x += chip.getMeasuredWidth() + dp(5);
        }
        setMeasuredDimension(width, y + (getChildCount() > 1 ? dp(28) : 0) + dp(13)); // [NEWS-CENTER] +1dp above the bottom line
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        title.layout(dp(14), dp(11), getWidth() - dp(14), dp(31));
        // [NEWS-CENTER] chips wrap as before, each row centred horizontally
        final int available = getWidth() - dp(28), n = getChildCount();
        int y = dp(36), i = 1;
        while (i < n) {
            int j = i, rowW = 0;
            while (j < n) {
                int w = getChildAt(j).getMeasuredWidth();
                int next = rowW == 0 ? w : rowW + dp(5) + w;
                if (rowW > 0 && next > available) break;
                rowW = next;
                j++;
            }
            int x = (getWidth() - rowW) / 2;
            for (int k = i; k < j; k++) {
                View chip = getChildAt(LocaleController.isRTL ? i + j - 1 - k : k);
                chip.layout(x, y, x + chip.getMeasuredWidth(), y + dp(28));
                x += chip.getMeasuredWidth() + dp(5);
            }
            i = j;
            y += dp(34);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawLine(dp(14), getHeight() - 1, getWidth() - dp(14), getHeight() - 1, Theme.dividerPaint);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.emojiLoaded);
    }
    @Override protected void onDetachedFromWindow() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.emojiLoaded);
        super.onDetachedFromWindow();
    }
    @Override public void didReceivedNotification(int id, int account, Object... args) {
        for (int i = 1; i < getChildCount(); i++) getChildAt(i).invalidate();
    }

    private class TopicChip extends TextView implements Theme.Colorable {
        AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable animatedEmoji;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF bounds = new RectF();
        private ValueAnimator animator;
        private float fill, touchX = -1, touchY;

        TopicChip(Context context) {
            super(context);
            setForeground(Theme.createSimpleSelectorRoundRectDrawable(dp(14), 0, Theme.multAlpha(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resourcesProvider), .25f)));
        }

        void setChecked(boolean checked, boolean animated) {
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
                // Selected: the accent of the Save Interests button under the chips (ButtonWithCounterView's fill).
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

    private static class Model {
        final ArrayList<TL_feed.InterestCategory> categories;
        final HashSet<Integer> selected;
        final Utilities.Callback<Integer> onSelect;
        Model(ArrayList<TL_feed.InterestCategory> categories, HashSet<Integer> selected, Utilities.Callback<Integer> onSelect) {
            this.categories = new ArrayList<>(categories);
            this.selected = new HashSet<>(selected);
            this.onSelect = onSelect;
        }
    }

    public static class Factory extends UItem.UItemFactory<FeedCategoriesCell> {
        static { setup(new Factory()); }
        @Override
        public FeedCategoriesCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new FeedCategoriesCell(context, currentAccount, resourcesProvider);
        }
        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((FeedCategoriesCell) view).bind((Model) item.object);
        }
        public static UItem of(ArrayList<TL_feed.InterestCategory> categories, HashSet<Integer> selected, Utilities.Callback<Integer> onSelect) {
            UItem item = UItem.ofFactory(Factory.class);
            item.object = new Model(categories, selected, onSelect);
            return item;
        }
        @Override
        public boolean isClickable() { return false; }
        @Override
        public boolean equals(UItem a, UItem b) { return true; }
        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            Model x = (Model) a.object, y = (Model) b.object;
            return x.categories.equals(y.categories) && x.selected.equals(y.selected);
        }
    }
}
