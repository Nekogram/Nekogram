// [GIFT-MARKET-NEW] Glass menu that grows out of its anchor (sort pill, balance island, gift sheet ⋮): the shape animates
// from the anchor's rect / radius to the menu's (260 ms ease-out cubic), the rows fade in just after; closing folds it back
// into the anchor (240 ms). Real backdrop blur (API 31+) of whatever the host draws, light / dark glass, thin rim, soft shadow.
package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;

public class GiftMarketMorphMenu extends FrameLayout {

    /** Draws what lies under the menu, in this view's coordinates (the menu fills its parent). */
    public interface Backdrop {
        void draw(Canvas canvas);
    }

    private final View anchor;
    private final Theme.ResourcesProvider rp;
    private final Backdrop backdrop;
    private LinearLayout column; // the page shown (the first, or one opened by openPage)
    private LinearLayout firstPage;
    private final FrameLayout pages; // [DICTATION] the pages, side by side while one slides over the other
    private final android.widget.ScrollView scroll; // holds the column: scrolls past maxHeight
    private int maxHeight = Integer.MAX_VALUE;
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint anchorFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF from = new RectF(), to = new RectF(), cur = new RectF();
    private final Path path = new Path();
    private final boolean dark;
    private int tintAlpha, rimColor;
    private final int textColor;
    private boolean lightContent; // [GIFT-MARKET-NEW] tinted glass with white rows (gift sheet ⋮)
    private int anchorFillColor;
    private float anchorInset;
    private int minWidth = dp(220);
    private int extraWidth;
    private float progress;
    private android.animation.ValueAnimator animator;
    private boolean closing;
    private Object node; // android.graphics.RenderNode (API 31+)
    private Drawable anchorBg;
    private Runnable onClosed;

    private static final android.animation.TimeInterpolator EASE_OUT_CUBIC = new CubicBezierInterpolator(.33, 1, .68, 1);

    public GiftMarketMorphMenu(Context context, View anchor, Theme.ResourcesProvider resourcesProvider, Backdrop backdrop) {
        super(context);
        this.anchor = anchor;
        this.rp = resourcesProvider;
        this.backdrop = backdrop;
        setWillNotDraw(false);
        setClipChildren(false);
        final int white = Theme.getColor(Theme.key_windowBackgroundWhite, rp);
        textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, rp);
        dark = AndroidUtilities.computePerceivedBrightness(white) < .5f;
        tint.setColor(Theme.multAlpha(white, android.os.Build.VERSION.SDK_INT >= 31 ? (dark ? .78f : .74f) : .97f));
        tintAlpha = tint.getAlpha();
        anchorFillColor = Theme.multAlpha(textColor, .06f); // = the chip's own fill (chipBackground)
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(dp(.66f));
        rim.setColor(rimColor = dark ? 0x24FFFFFF : 0x17000000);
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, dp(6), 0, dp(6));
        scroll = new android.widget.ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        pages = new FrameLayout(context);
        pages.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(pages, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setOnClickListener(v -> close(null)); // tap outside
    }

    /** The anchor's own fill at t = 0 (the chip's 6% grey by default; the white island, the cover glass…). */
    public GiftMarketMorphMenu setAnchorFill(int color) {
        anchorFillColor = color;
        return this;
    }

    /** Tinted glass like the anchor button (e.g. the gift sheet's backdrop-tinted ⋮): this fill over the blur, a light rim
     *  and WHITE rows, so the button → menu morph is one continuous piece of glass. Call before adding rows. */
    public GiftMarketMorphMenu setTintedGlass(int fill) {
        tint.setColor(fill);
        tintAlpha = Color.alpha(fill);
        rimColor = 0; // [GIFT-MARKET-NEW] no glass rim: just the blurred, tinted plate (as the gift sheet's buttons)
        rim.setColor(rimColor);
        lightContent = true;
        return this;
    }

    private void styleRow(ActionBarMenuSubItem sub) {
        if (!lightContent) return;
        sub.setColors(0xFFFFFFFF, 0xFFFFFFFF);
        sub.setSelectorColor(0x26FFFFFF);
        sub.setBackground(Theme.createSelectorDrawable(0x26FFFFFF, Theme.RIPPLE_MASK_ALL));
    }

    /** Inset of the anchor's visible shape inside its view (e.g. the ⋮ circle keeps 2 dp rim room). */
    public GiftMarketMorphMenu setAnchorInset(float px) {
        anchorInset = px;
        return this;
    }

    /** [DICTATION] the menu is at most this tall; its rows scroll inside. */
    public GiftMarketMorphMenu setMaxHeight(int dpHeight) {
        maxHeight = dp(dpHeight);
        return this;
    }

    public GiftMarketMorphMenu setMinWidth(int dpWidth) {
        minWidth = dp(dpWidth);
        return this;
    }

    /** Content-hugging width: the rows' natural width + this (e.g. the ⋮ menu keeps ≤ 32 dp from the text to the edge). */
    public GiftMarketMorphMenu setExtraWidth(int dpWidth) {
        extraWidth = dp(dpWidth);
        return this;
    }

    private org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable morphGlass;

    /** [MENU-ONE-GLASS] the anchor's OWN glass (same factory + colours as the pill): the morph is that glass growing into
     *  the menu — no own backdrop / tint / rim / stand-in plate, so nothing swaps or cross-fades at either end */
    private int overlapTop, overlapBottom;

    /** [MENU-OVERLAP] a grow-up menu without room above may span [top, bottom] (menu coords), covering what's under it */
    public GiftMarketMorphMenu setOverlapRange(int top, int bottom) {
        overlapTop = top;
        overlapBottom = bottom;
        return this;
    }

    private Runnable anchorSync;

    /** [MENU-ANCHOR-SYNC] puts the stand-in anchor on the real one's current rect (read every closing frame) */
    public GiftMarketMorphMenu setAnchorSync(Runnable r) {
        anchorSync = r;
        return this;
    }

    public interface AnchorContent {
        void draw(Canvas canvas, float alpha);
    }
    private AnchorContent anchorContent;

    /** [MENU-ONE-GLASS] draws the anchor's label / icon on the morph glass (menu coords) at the anchor's fading alpha */
    public GiftMarketMorphMenu setAnchorContent(AnchorContent c) {
        anchorContent = c;
        return this;
    }

    public GiftMarketMorphMenu setMorphGlass(org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable glass) {
        morphGlass = glass;
        return this;
    }

    private boolean growFromAnchor;

    /** [MENU-FROM-ANCHOR] growing up: the menu's bottom edge stays on the anchor's bottom (it grows OUT of the anchor,
     *  covering it, instead of appearing above it); left-aligned with the anchor, centred on it if that doesn't fit */
    public GiftMarketMorphMenu setGrowFromAnchor(boolean on) {
        growFromAnchor = on;
        return this;
    }

    private boolean keepAnchorBg;

    /** [GIFT-MARKET-NEW] leave the anchor's background alone (e.g. glass + ripple layers: restoring the ripple's alpha at the
     *  end of the fold flashed the leftover press highlight) */
    public GiftMarketMorphMenu setKeepAnchorBackground(boolean keep) {
        keepAnchorBg = keep;
        return this;
    }

    public GiftMarketMorphMenu setOnClosed(Runnable onClosed) {
        this.onClosed = onClosed;
        return this;
    }

    public boolean isClosing() {
        return closing;
    }

    /** Check-mark row (sort / filter choice); the action runs as the menu starts folding back. */
    public GiftMarketMorphMenu addCheck(CharSequence text, boolean checked, Runnable action) {
        final ActionBarMenuSubItem sub = new ActionBarMenuSubItem(getContext(), 1, false, false, rp);
        sub.setPadding(dp(18), 0, dp(18), 0);
        sub.setText(text);
        sub.setChecked(checked);
        sub.setColors(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, rp), Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, rp));
        sub.setSelectorColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, rp), .12f));
        sub.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
        sub.setOnClickListener(v -> close(action));
        styleRow(sub);
        column.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        return this;
    }

    // [DICTATION] grow upwards from the anchor (the dictation styles island sits above the input, the menu opens over the chat)
    private boolean growUp;

    public GiftMarketMorphMenu setGrowUp(boolean growUp) {
        this.growUp = growUp;
        return this;
    }

    /** [DICTATION] a custom row (e.g. custom-emoji icon + title); the action runs as the menu starts folding back. */
    public GiftMarketMorphMenu addRow(View row, int heightDp, Runnable action) {
        row.setBackground(Theme.createSelectorDrawable(lightContent ? 0x26FFFFFF : Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
        if (action != null) row.setOnClickListener(v -> close(action));
        column.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, heightDp));
        return this;
    }

    public GiftMarketMorphMenu addGap() {
        final View gap = new View(getContext());
        gap.setBackgroundColor(lightContent ? 0x1AFFFFFF : Theme.multAlpha(textColor, .06f));
        column.addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        return this;
    }

    /** Takes the rows an ItemOptions built (icons, values, red items…) instead of showing its popup. Each row keeps its
     *  own click: it runs its action, then ItemOptions.dismiss() → this menu folds back. */
    public GiftMarketMorphMenu addItems(ItemOptions o) {
        for (View v : o.takeItems()) {
            if (v instanceof ActionBarPopupWindow.GapView) {
                addGap();
                continue;
            }
            if (v instanceof ActionBarMenuSubItem) {
                v.setMinimumWidth(0);
                v.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
                styleRow((ActionBarMenuSubItem) v);
            }
            column.addView(v, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        o.setOnDismiss(() -> close(null));
        return this;
    }

    // ---------------------------------------------------------------- [DICTATION] pages (swipeback)

    private android.animation.ValueAnimator pageAnimator;
    private final RectF pageFrom = new RectF(), pageTo = new RectF();
    private int firstPageScroll; // where the first page was scrolled to when a page opened over it (back returns there)

    /** Slides in a second page over this one (e.g. a language's variants): a Back row on top, then {@code rows} (each
     *  runs its action as the menu folds back, as {@link #addRow}); the glass resizes to it. Back / the back key return. */
    public GiftMarketMorphMenu openPage(java.util.List<View> rows, java.util.List<Runnable> actions, int heightDp) {
        final LinearLayout page = new LinearLayout(getContext());
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(6), 0, dp(6));
        final ActionBarMenuSubItem back = new ActionBarMenuSubItem(getContext(), false, false, rp);
        back.setTextAndIcon(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.Back), org.telegram.messenger.R.drawable.msg_arrow_back);
        back.setPadding(dp(18), 0, dp(18), 0);
        back.setColors(textColor, Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, rp));
        back.setBackground(Theme.createSelectorDrawable(lightContent ? 0x26FFFFFF : Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
        styleRow(back);
        back.setOnClickListener(v -> closePage());
        page.addView(back, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, heightDp));
        final View gap = new View(getContext());
        gap.setBackgroundColor(lightContent ? 0x1AFFFFFF : Theme.multAlpha(textColor, .06f));
        page.addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        for (int i = 0; i < rows.size(); i++) {
            final View row = rows.get(i);
            final Runnable action = actions.get(i);
            row.setBackground(Theme.createSelectorDrawable(lightContent ? 0x26FFFFFF : Theme.multAlpha(textColor, .08f), Theme.RIPPLE_MASK_ALL));
            if (action != null) row.setOnClickListener(v -> close(action));
            page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, heightDp));
        }
        firstPage = column;
        slideTo(page, true);
        return this;
    }

    /** On a page opened by {@link #openPage}: back to the first one. */
    public boolean isInPage() {
        return firstPage != null;
    }

    /** Back to the first page (false: already there). */
    public boolean closePage() {
        if (firstPage == null || closing) return false;
        final LinearLayout first = firstPage;
        firstPage = null;
        slideTo(first, false);
        return true;
    }

    /** {@code next} slides in from the right ({@code forward}) or the left, the shown page out the other way; the glass
     *  resizes between their sizes (260 ms, ease-out). */
    private void slideTo(LinearLayout next, boolean forward) {
        if (pageAnimator != null) pageAnimator.end();
        final LinearLayout prev = column;
        // each page keeps its own scroll: the one coming in shows from its own place (a new page from its top, the first
        // page where it was left) while the scroll view still stands at the one going out; set for real at the end
        final int fromY = scroll.getScrollY(), toY = forward ? 0 : firstPageScroll;
        if (forward) firstPageScroll = fromY;
        pageFrom.set(to);
        column = next;
        if (next.getParent() == null) pages.addView(next, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < next.getChildCount(); i++) { // rows shown as is (the open cascade is over)
            final View c = next.getChildAt(i);
            c.setAlpha(1f);
            c.setTranslationY(0);
            c.setScaleX(1f);
            c.setScaleY(1f);
        }
        computeRects();
        pageTo.set(to);
        to.set(pageFrom);
        final float dir = forward ? 1f : -1f;
        pageAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        pageAnimator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            to.set(AndroidUtilities.lerp(pageFrom.left, pageTo.left, t), AndroidUtilities.lerp(pageFrom.top, pageTo.top, t),
                AndroidUtilities.lerp(pageFrom.right, pageTo.right, t), AndroidUtilities.lerp(pageFrom.bottom, pageTo.bottom, t));
            final float w = Math.max(pageFrom.width(), pageTo.width());
            prev.setTranslationX(-dir * w * t);
            prev.setAlpha(1f - t);
            next.setTranslationX(dir * w * (1f - t));
            next.setTranslationY(fromY - toY);
            next.setAlpha(t);
            requestLayout();
            invalidate();
        });
        pageAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                pageAnimator = null;
                pages.removeView(prev);
                prev.setTranslationX(0);
                prev.setAlpha(1f);
                next.setTranslationX(0);
                next.setTranslationY(0);
                next.setAlpha(1f);
                scroll.scrollTo(0, toY); // same frame as the offset going: no jump
                to.set(pageTo);
                requestLayout();
                invalidate();
            }
        });
        pageAnimator.setDuration(260);
        pageAnimator.setInterpolator(EASE_OUT_CUBIC);
        pageAnimator.start();
    }

    private void computeRects() {
        computeFrom();
        column.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int maxH = maxHeight;
        if (growUp && overlapBottom > 0) maxH = Math.min(maxH, overlapBottom - overlapTop); // [MENU-OVERLAP] may cover what's below
        else if (growUp && from.top > 0) maxH = Math.min(maxH, (int) from.top - dp(16)); // never past the top of the screen
        if (!growUp && getHeight() > 0) maxH = Math.min(maxH, getHeight() - dp(16)); // [DICTATION] never taller than the screen
        final int w = Math.max(minWidth, column.getMeasuredWidth() + extraWidth), h = Math.min(column.getMeasuredHeight(), Math.max(dp(48), maxH));
        // grows from the anchor's near corner: left-anchored on the left half, right-anchored on the right half
        float l = from.centerX() > getWidth() / 2f ? from.right - w : from.left;
        if (l + w > getWidth() - dp(8)) l = getWidth() - dp(8) - w;
        l = Math.max(dp(8), l);
        if (growUp && growFromAnchor) { // [MENU-FROM-ANCHOR]
            float gl = from.left;
            if (gl + w > getWidth() - dp(8)) gl = from.centerX() - w / 2f;
            gl = Math.max(dp(8), Math.min(getWidth() - dp(8) - w, gl));
            if (overlapBottom > 0 && from.bottom - h < overlapTop) { // [MENU-OVERLAP] no room above: it grows down over the content
                final float top = overlapTop;
                to.set(gl, top, gl + w, Math.min(top + h, Math.max(from.bottom, overlapBottom)));
                return;
            }
            final float top = Math.max(dp(8), from.bottom - h);
            to.set(gl, top, gl + w, from.bottom);
            return;
        }
        if (growUp) { // [DICTATION] the menu sits ABOVE its anchor (the island stays visible and tappable below it)
            final float top = Math.max(dp(8), from.top - dp(8) - h);
            to.set(l, top, l + w, top + h);
            return;
        }
        // [DICTATION] an anchor low on the screen: the menu moves up to stay on it whole (it was cut off below, its last
        // rows out of reach), the rest scrolls inside
        float top = from.top;
        if (getHeight() > 0 && top + h > getHeight() - dp(8)) top = Math.max(dp(8), getHeight() - dp(8) - h);
        to.set(l, top, l + w, top + h);
    }

    /** The anchor's resting rect. Re-read every frame while closing: the action may have changed the anchor (the sort
     *  pill's label "Date" → "Price" changes its width), and the fold must land on its NEW size, not jump at the end. */
    private void computeFrom() {
        // [MENU-ANCHOR-SYNC] a moving anchor (the voice field grew) is re-placed — only while folding back: on open a layout
        // pass mid-spring re-anchored the whole menu to the moved pill (user 11-25: a sharp shift in the last frames)
        if (anchorSync != null && closing) anchorSync.run();
        final int[] a = new int[2], me = new int[2];
        anchor.getLocationInWindow(a);
        getLocationInWindow(me);
        // the anchor's UNtransformed rect: a pressed anchor is still scaled down (ScaleStateListAnimator) when the menu
        // opens, and the fold must end exactly where the button rests, or it jumps by a few px at the hand-off
        final float ax = a[0] - me[0] - anchor.getPivotX() * (1f - anchor.getScaleX()) - anchor.getTranslationX();
        final float ay = a[1] - me[1] - anchor.getPivotY() * (1f - anchor.getScaleY()) - anchor.getTranslationY();
        from.set(ax, ay, ax + anchor.getWidth(), ay + anchor.getHeight());
        from.inset(anchorInset, anchorInset);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (pageAnimator == null) computeRects(); // a page sliding in sets the size itself
        scroll.measure(MeasureSpec.makeMeasureSpec((int) to.width(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((int) to.height(), MeasureSpec.EXACTLY));
        scroll.layout((int) to.left, (int) to.top, (int) to.right, (int) to.bottom);
    }

    public void open() {
        // the morphing shape IS the anchor from frame 0: the anchor's own background and view are hidden at once, its
        // label / icon are drawn inside the shape (same place) and cross-fade out as the rows come in
        anchorBg = anchor.getBackground();
        applyProgress(progress); // rows start hidden, anchor fully visible
        openSpring(); // [GIFT-MARKET-NEW] soft spring with a hint of overshoot: the glass "breathes" out of the button
    }

    private androidx.dynamicanimation.animation.SpringAnimation spring;

    private void openSpring() {
        if (animator != null) animator.cancel();
        final androidx.dynamicanimation.animation.FloatValueHolder holder = new androidx.dynamicanimation.animation.FloatValueHolder(progress * 1000f);
        spring = new androidx.dynamicanimation.animation.SpringAnimation(holder)
            .setSpring(new androidx.dynamicanimation.animation.SpringForce(1000f).setStiffness(560f).setDampingRatio(.86f));
        spring.addUpdateListener((a, value, velocity) -> applyProgress(value / 1000f));
        spring.start();
    }

    /** Shape, rows and the real anchor for a progress value (may exceed 1 a little on the spring's overshoot). */
    private void applyProgress(float value) {
        progress = value;
        // [GIFT-MARKET-NEW] the whole content view also grows from the anchor (90% → 100%, rides the spring's overshoot)
        if (!to.isEmpty()) {
            scroll.setPivotX(Math.max(0f, Math.min(to.width(), from.centerX() - to.left)));
            scroll.setPivotY(Math.max(0f, Math.min(to.height(), from.centerY() - to.top)));
            final float s = .90f + .10f * Math.max(0f, value);
            scroll.setScaleX(s);
            scroll.setScaleY(s);
        }
        // rows cascade top → bottom: each fades + slides 6 dp + scales from 96%, ~22 ms apart in progress terms; the delay
        // stops growing after the 7th row, or the rows further down (a scrolling list) never got fully opaque at value 1
        final int n = column.getChildCount();
        for (int i = 0; i < n; ++i) {
            final View child = column.getChildAt(i);
            final float local = Math.max(0f, Math.min(1f, (value - .30f - Math.min(i, 6) * .045f) / .42f));
            final float e = 1f - (1f - local) * (1f - local); // ease-out
            child.setAlpha(e);
            child.setTranslationY(-dp(6) * (1f - e));
            child.setScaleX(.96f + .04f * e);
            child.setScaleY(.96f + .04f * e);
        }
        // the REAL anchor fades (not a copy drawn in here): a glass button's OVERLAY / COLOR_BURN rims only look right
        // composited over the actual cover, so the first / last frames are the resting button itself, nothing to jump
        anchor.setAlpha(1f - Math.max(0f, Math.min(1f, (value - .10f) / .45f)));
        // [GIFT-MARKET-NEW] the anchor's OWN background fades with the shape (under the menu) instead of a stand-in fill
        // painted over it: the stand-in covered the island's text / avatar and they popped back on the last frame
        if (anchorBg != null && !keepAnchorBg) anchorBg.setAlpha(Math.round(255 * (1f - Math.max(0f, Math.min(1f, value)))));
        invalidate();
    }

    public void close(Runnable after) {
        if (closing) return;
        closing = true;
        if (after != null) after.run(); // e.g. the pill label updates as the menu folds back into it
        closeSpring(() -> { // exact reverse: rows fade first, then the shape settles into the anchor (no overshoot)
            if (anchorBg != null && !keepAnchorBg) anchorBg.setAlpha(255);
            anchor.setAlpha(1f);
            if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
            if (onClosed != null) onClosed.run();
        });
    }

    /** [GIFT-MARKET-NEW] fold-back on a critically damped spring: a continuous deceleration into the anchor's exact rect,
     *  the anchor's own background + content fading in under the shrinking glass, no linear tail and no last-frame swap. */
    private void closeSpring(Runnable end) {
        if (animator != null) animator.cancel();
        if (spring != null) spring.cancel();
        final androidx.dynamicanimation.animation.FloatValueHolder holder = new androidx.dynamicanimation.animation.FloatValueHolder(progress * 1000f);
        spring = new androidx.dynamicanimation.animation.SpringAnimation(holder)
            .setSpring(new androidx.dynamicanimation.animation.SpringForce(0f).setStiffness(650f).setDampingRatio(1f));
        spring.setMinimumVisibleChange(1f);
        spring.addUpdateListener((a, value, velocity) -> applyProgress(Math.max(0f, value / 1000f)));
        spring.addEndListener((a, canceled, value, velocity) -> {
            applyProgress(0f);
            if (end != null) end.run();
        });
        spring.start();
    }

    private void animateTo(float target, long duration, Runnable end) {
        if (animator != null) animator.cancel();
        if (spring != null) spring.cancel();
        animator = android.animation.ValueAnimator.ofFloat(progress, target);
        animator.addUpdateListener(v -> applyProgress((float) v.getAnimatedValue()));
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                if (end != null) end.run();
            }
        });
        animator.setDuration(duration);
        animator.setInterpolator(EASE_OUT_CUBIC);
        animator.start();
    }

    private void drawBackdrop(Canvas canvas, int w, int h) {
        if (android.os.Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated() || backdrop == null || w <= 0 || h <= 0) return;
        android.graphics.RenderNode n = (android.graphics.RenderNode) node;
        if (n == null) {
            n = new android.graphics.RenderNode("marketMorphBlur");
            // [GIFT-MARKET-NEW] richer glass: a bit more blur + a saturation lift (as the market's other glass)
            final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(1.35f);
            n.setRenderEffect(android.graphics.RenderEffect.createChainEffect(
                android.graphics.RenderEffect.createColorFilterEffect(new android.graphics.ColorMatrixColorFilter(cm)),
                android.graphics.RenderEffect.createBlurEffect(dp(22), dp(22), android.graphics.Shader.TileMode.CLAMP)));
            node = n;
        }
        // record the backdrop with a margin around the menu: the blur samples real content beyond the edge instead of
        // clamping the border pixels (that clamp read as a hard straight line across the gift)
        final int m = dp(24);
        n.setPosition(0, 0, w + 2 * m, h + 2 * m);
        final android.graphics.RecordingCanvas rc = n.beginRecording(w + 2 * m, h + 2 * m);
        try {
            rc.translate(m - cur.left, m - cur.top);
            backdrop.draw(rc);
        } finally {
            n.endRecording();
        }
        canvas.save();
        canvas.translate(cur.left - m, cur.top - m);
        canvas.drawRenderNode(n);
        canvas.restore();
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (from.isEmpty() && getWidth() > 0) computeRects();
        if (closing) computeFrom(); // [GIFT-MARKET-NEW] fold onto the anchor's current (possibly re-labelled) size
        final float p = progress;
        cur.set(AndroidUtilities.lerp(from.left, to.left, p), AndroidUtilities.lerp(from.top, to.top, p),
            AndroidUtilities.lerp(from.right, to.right, p), AndroidUtilities.lerp(from.bottom, to.bottom, p));
        if (cur.width() <= 1 || cur.height() <= 1) return;
        final float pc0 = Math.max(0f, Math.min(1f, p));
        // [MENU-FROM-ANCHOR] user 11-24: growing out of a pill, the half-transparent glass showed the bright bubbles behind
        // it for a few frames and then went dark (read as a blink) — the plate turns opaque ~2.5× faster than the shape grows
        final float pc = growFromAnchor && !closing ? Math.min(1f, pc0 * 2.5f) : pc0; // closing: the glass fades evenly as the pill returns
        final float r = AndroidUtilities.lerp(from.height() / 2f, dp(16), pc0);
        path.rewind();
        path.addRoundRect(cur, r, r, Path.Direction.CW);
        // soft shadow outside the shape only (the glass is translucent)
        if (pc > 0) {
            canvas.save();
            if (android.os.Build.VERSION.SDK_INT >= 26) canvas.clipOutPath(path); else canvas.clipPath(path, android.graphics.Region.Op.DIFFERENCE);
            shadow.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhite, rp), .01f));
            // [GIFT-MARKET-NEW] crisp, short shadow (Figma "Glass / Island · Raised"): a soft 6 dp one + a 1 dp contact edge
            shadow.setShadowLayer(dp(6), 0, dp(1.5f), Theme.multAlpha(0xFF000000, (dark ? .30f : .10f) * pc));
            canvas.drawRoundRect(cur, r, r, shadow);
            shadow.setShadowLayer(dp(1), 0, dp(.5f), Theme.multAlpha(0xFF000000, (dark ? .25f : .07f) * pc));
            canvas.drawRoundRect(cur, r, r, shadow);
            canvas.restore();
        }
        if (morphGlass != null && pc < 1f) { // [MENU-ONE-GLASS] one shape: it starts as the pill's own glass and its style
            // turns into the menu's regular background as it grows (below); no second object over it
            morphGlass.setRadius(r);
            morphGlass.setBounds((int) cur.left, (int) cur.top, (int) Math.ceil(cur.right), (int) Math.ceil(cur.bottom));
            morphGlass.setAlpha((int) (255 * (1f - pc)));
            morphGlass.draw(canvas);
        }
        if (anchorContent != null && anchor.getAlpha() > 0f) {
            canvas.save();
            canvas.clipPath(path);
            anchorContent.draw(canvas, anchor.getAlpha());
            canvas.restore();
        }
        canvas.save();
        canvas.clipPath(path);
        // blur + glass tint grow in with the size; the anchor's fill fades out → identical to the anchor at t = 0
        if (pc > 0f) {
            final int save = canvas.saveLayerAlpha(cur.left, cur.top, cur.right, cur.bottom, (int) (255 * pc));
            drawBackdrop(canvas, (int) Math.ceil(cur.width()), (int) Math.ceil(cur.height()));
            canvas.restoreToCount(save);
        }
        tint.setAlpha((int) (tintAlpha * pc));
        canvas.drawRect(cur, tint);
        if (anchorBg == null && Color.alpha(anchorFillColor) > 0) {
            anchorFill.setColor(anchorFillColor);
            anchorFill.setAlpha(Math.round(Color.alpha(anchorFillColor) * (1f - pc)));
            canvas.drawRect(cur, anchorFill);
        }
        canvas.restore();
        canvas.save();
        canvas.clipPath(path);
        super.dispatchDraw(canvas); // rows, clipped by the growing shape
        canvas.restore();
        rim.setAlpha((int) (android.graphics.Color.alpha(rimColor) * pc));
        AndroidUtilities.rectTmp.set(cur.left + dp(.33f), cur.top + dp(.33f), cur.right - dp(.33f), cur.bottom - dp(.33f));
        canvas.drawRoundRect(AndroidUtilities.rectTmp, r, r, rim);
    }
}
