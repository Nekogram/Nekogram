package org.telegram.ui.Wallet;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/**
 * A loading tile of the wallet's collectibles grid, as tall as the gift tiles beside it: their height comes from their
 * content (the picture, the price pill), not from a constant of {@link FlickerLoadingView}.
 */
class CollectibleFlickerCell extends FlickerLoadingView {

    /** The height a gift tile of the grid was measured at last, for the other tiles when there is none on screen. */
    static int lastGiftCellHeight;

    CollectibleFlickerCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, resourcesProvider);
        setIsSingleCell(true);
        setViewType(STAR_GIFT_SELECT);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int height = giftCellHeight(this);
        if (height <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height);
    }

    /** The tallest gift tile laid out in the grid, else the last one measured, 0 without either. */
    static int giftCellHeight(View tile) {
        int height = 0;
        if (tile.getParent() instanceof ViewGroup) {
            final ViewGroup parent = (ViewGroup) tile.getParent();
            for (int i = 0; i < parent.getChildCount(); i++) {
                final View child = parent.getChildAt(i);
                if (child instanceof WalletGiftCell && child.getMeasuredHeight() > 0) {
                    height = Math.max(height, child.getMeasuredHeight());
                }
            }
        }
        return height > 0 ? height : lastGiftCellHeight;
    }

    public static class Factory extends UItem.UItemFactory<CollectibleFlickerCell> {
        static { setup(new Factory()); }

        @Override
        public CollectibleFlickerCell createView(Context context, RecyclerListView list, int account, int guid, Theme.ResourcesProvider provider) {
            return new CollectibleFlickerCell(context, provider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView list) {
            view.requestLayout();
        }

        public static UItem of(int id) {
            final UItem item = UItem.ofFactory(Factory.class).setSpanCount(1);
            item.id = id;
            return item;
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.id == b.id;
        }

        @Override
        public boolean isClickable() {
            return false;
        }
    }
}
