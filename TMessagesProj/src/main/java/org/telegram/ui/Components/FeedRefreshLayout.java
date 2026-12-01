package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.core.view.ViewCompat;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;

/** Pull-to-refresh overlay that leaves horizontal feed paging to the parent. */
public class FeedRefreshLayout extends FrameLayout implements Theme.Colorable {
    private Theme.ResourcesProvider themeResourcesProvider;
    private int themedProgressColor;

    @Override
    public void updateColors() {
        try {
            if (progress != null) {
                final int color = Theme.getColor(Theme.key_featuredStickers_addButton, themeResourcesProvider);
                if (color != themedProgressColor) {
                    progress.setColorSchemeColors(themedProgressColor = color);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
    private final View scrollingChild;
    private final FrameLayout indicator;
    private final androidx.swiperefreshlayout.widget.CircularProgressDrawable progress;
    private final Runnable onRefresh;
    private final int touchSlop;
    private float downX, downY, pull;
    private boolean eligible, dragging, refreshing;
    private int pointerId = -1;

    public FeedRefreshLayout(Context context, View scrollingChild, Theme.ResourcesProvider resourcesProvider, Runnable onRefresh) {
        super(context);
        this.scrollingChild = scrollingChild;
        this.onRefresh = onRefresh;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        addView(scrollingChild, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        indicator = new FrameLayout(context);
        ThemeBind.fillBackground(indicator, Theme.createRoundRectDrawable(dp(20), Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)), ThemeBind.of(Theme.key_windowBackgroundWhite), resourcesProvider);
        indicator.setElevation(dp(4));
        addView(indicator, LayoutHelper.createFrame(40, 40, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        progress = new androidx.swiperefreshlayout.widget.CircularProgressDrawable(context);
        progress.setStyle(androidx.swiperefreshlayout.widget.CircularProgressDrawable.DEFAULT);
        progress.setStrokeWidth(dp(2.25f));
        themeResourcesProvider = resourcesProvider;
        progress.setColorSchemeColors(themedProgressColor = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
        ImageView progressView = new ImageView(context);
        progressView.setImageDrawable(progress);
        indicator.addView(progressView, LayoutHelper.createFrame(32, 32, Gravity.CENTER));
        indicator.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ViewCompat.addAccessibilityAction(scrollingChild, LocaleController.getString(R.string.Refresh), (view, arguments) -> {
            if (!refreshing) {
                setRefreshing(true);
                onRefresh.run();
            }
            return true;
        });
        resetIndicator();
    }

    /**
     * Puts the drop on glass of the given look instead of the white disc with the stock elevation shadow,
     * e.g. the tabs pill's, so the header islands and the drop read as one set.
     */
    public void setIndicatorGlass(org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory factory,
                                  org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider colors) {
        indicator.setElevation(0);
        indicator.setBackground(factory.create(indicator).setColorProvider(colors).setRadius(dp(20)));
        // The glass's shadow and rim reach a few dp past the disc; let them draw instead of cutting them square.
        indicator.setClipToOutline(false);
        setClipChildren(false);
        setClipToPadding(false);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pointerId = event.getPointerId(0);
                downX = event.getX();
                downY = event.getY();
                eligible = !refreshing && !scrollingChild.canScrollVertically(-1);
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(pointerId);
                if (eligible && index >= 0) {
                    float dx = event.getX(index) - downX;
                    float dy = event.getY(index) - downY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) || dy < -touchSlop) {
                        eligible = false;
                    } else if (dy > touchSlop && dy > Math.abs(dx) && !scrollingChild.canScrollVertically(-1)) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                eligible = false;
                pointerId = -1;
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        int index = event.findPointerIndex(pointerId);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (index < 0) {
                    finishPull(false);
                    break;
                }
                pull = Math.min(dp(112), Math.max(0, (event.getY(index) - downY - touchSlop) * .5f));
                indicator.animate().cancel();
                indicator.setVisibility(VISIBLE);
                indicator.setAlpha(Math.min(1f, pull / dp(48)));
                indicator.setTranslationY((pull - dp(40)) / 2f);
                scrollingChild.animate().cancel();
                scrollingChild.setTranslationY(pull);
                float dragPercent = Math.min(1f, pull / dp(72));
                float adjustedPercent = Math.max(dragPercent - .4f, 0) * 5f / 3f;
                progress.setArrowEnabled(true);
                progress.setArrowScale(adjustedPercent);
                progress.setStartEndTrim(0, .8f * adjustedPercent);
                float overPull = Math.max(0, pull - dp(72)) / dp(80);
                progress.setProgressRotation((-.25f + .4f * adjustedPercent) * .5f + overPull);
                break;
            case MotionEvent.ACTION_UP:
                finishPull(pull >= dp(72));
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
                finishPull(false);
                break;
        }
        return true;
    }

    private void finishPull(boolean trigger) {
        dragging = eligible = false;
        pointerId = -1;
        getParent().requestDisallowInterceptTouchEvent(false);
        if (trigger) {
            setRefreshing(true);
            onRefresh.run();
        } else {
            setRefreshing(false);
        }
    }

    /** The drop comes out under a header that the list scrolls beneath. */
    public void setIndicatorTop(int top) {
        LayoutParams params = (LayoutParams) indicator.getLayoutParams();
        if (params.topMargin == top) return;
        params.topMargin = top;
        indicator.requestLayout();
    }

    public void setRefreshing(boolean refreshing) {
        boolean wasRefreshing = this.refreshing;
        this.refreshing = refreshing;
        indicator.animate().cancel();
        scrollingChild.animate().cancel();
        if (refreshing) {
            indicator.setVisibility(VISIBLE);
            if (!wasRefreshing) progress.start();
            indicator.animate().translationY(dp(16)).alpha(1).setDuration(180).start();
            scrollingChild.animate().translationY(dp(72)).setDuration(180).start();
        } else {
            scrollingChild.animate().translationY(0).setDuration(180).start();
            indicator.animate().translationY(-dp(20)).alpha(0).setDuration(180)
                    .withEndAction(this::resetIndicator).start();
        }
    }

    private void resetIndicator() {
        indicator.setVisibility(INVISIBLE);
        indicator.setTranslationY(-dp(48));
        indicator.setAlpha(0);
        progress.stop();
        pull = 0;
        scrollingChild.setTranslationY(0);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (refreshing && !progress.isRunning()) progress.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        progress.stop();
        indicator.animate().cancel();
        scrollingChild.animate().cancel();
        dragging = eligible = false;
        pointerId = -1;
        if (!refreshing) resetIndicator();
        super.onDetachedFromWindow();
    }
}
