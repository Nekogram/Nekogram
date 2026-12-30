package org.telegram.ui.ActionBar;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

/**
 * A cell of the content (a tile of a grid) as a host of a {@link SimpleActionBarMenuOverlay}: the long press menu. Unlike
 * a button the cell doesn't turn into the menu: it stays in its place, not dimmed, and the menu's glass grows out of its
 * edge to a place under it, or over it when there is no room below.
 */
public class SimpleCellMenuHost extends SimpleButtonMenuHost {
    private static final int START_SIZE = 40;
    private static final int GAP = 6;

    private final SimpleActionBarMenuOverlay overlay;
    @Nullable
    private final Utilities.Callback0Return<Integer> coveredTop;

    private float cardInsetX, cardInsetY, cardRadius;
    private View cell;
    private boolean above;

    /** {@code coveredTop}: how much of the top of the overlay is covered by the header, a cell is not lifted over it. */
    public SimpleCellMenuHost(SimpleActionBarMenuOverlay overlay, BaseFragmentSimpleGlass glass, Theme.ResourcesProvider resourcesProvider, @Nullable Utilities.Callback0Return<Integer> coveredTop) {
        super(overlay, glass, resourcesProvider);
        this.overlay = overlay;
        this.coveredTop = coveredTop;
    }

    public boolean isFor(SimpleActionBarMenuOverlay overlay) {
        return this.overlay == overlay;
    }

    /** The card the cell draws, inset in its bounds by {@code insetX, insetY} px: it is not dimmed. */
    public SimpleCellMenuHost setCard(float insetX, float insetY, float radius) {
        cardInsetX = insetX;
        cardInsetY = insetY;
        cardRadius = radius;
        return this;
    }

    /** Shows {@code options} (without swipe back pages) as the menu of {@code cell}; nothing while another menu is open. */
    public void show(View cell, ItemOptions options) {
        if (overlay.isOpened()) {
            return;
        }
        if (overlay.isShown(this)) {
            overlay.close(false); // still closing into another cell
        }
        this.cell = cell;
        setButton(cell);
        final ViewGroup layout = options.getLayout();
        layout.measure(
            View.MeasureSpec.makeMeasureSpec(cell.getRootView().getWidth(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        above = overlay.isMenuBetterAbove(cell, layout.getMeasuredHeight() + dp(GAP));
        options.setMenuOverlay(overlay, this).show();
    }

    @Override
    public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
        final float cx = cell.getWidth() / 2f, half = dp(START_SIZE) / 2f;
        final float top = above ? 0 : cell.getHeight() - dp(START_SIZE);
        out.set(cx - half, top, cx + half, top + dp(START_SIZE));
        return true;
    }

    @Nullable
    @Override
    public View getMenuView() {
        return null;
    }

    @Nullable
    @Override
    public View getMenuLiftedView() {
        return cell;
    }

    @Override
    public float getMenuLiftedShape(RectF out) {
        out.set(cardInsetX, cardInsetY, cell.getWidth() - cardInsetX, cell.getHeight() - cardInsetY);
        return cardRadius;
    }

    @Override
    public int getMenuLiftedClipTop() {
        return coveredTop != null ? coveredTop.run() : 0;
    }

    @Override
    protected void onShown(@NonNull View button, boolean shown) {
        // the cell stays visible
    }

    @Override
    public boolean hasGlassUnderMenu(@Nullable ActionBarMenuItem item) {
        return false;
    }

    @Override
    public boolean isMenuCentered() {
        return true;
    }

    @Override
    public boolean isMenuFromPillBelow() {
        return above;
    }

    @Override
    public int getMenuShiftY() {
        return dp(START_SIZE + GAP);
    }

    @Override
    public int getMenuExtraBelow() {
        return -dp(START_SIZE + GAP);
    }
}
