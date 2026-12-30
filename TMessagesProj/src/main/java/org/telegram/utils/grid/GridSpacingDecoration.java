package org.telegram.utils.grid;

import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * The gaps of a {@link GridSpacing} grid: every span is a cell and its gap, so each item gets the gap as its right inset
 * (a full-width item then ends where the last cell does), and a cell gets the gap below it.
 */
public class GridSpacingDecoration extends RecyclerView.ItemDecoration {

    private final GridSpacing spacing;

    public GridSpacingDecoration(@NonNull GridSpacing spacing) {
        this.spacing = spacing;
    }

    /** Whether the item is a cell (gets the gap below it) rather than a row over more spans. */
    protected boolean isCell(@NonNull View view, @NonNull RecyclerView parent) {
        // the layout manager assigns the spans before it measures the item with its insets
        return !(view.getLayoutParams() instanceof GridLayoutManager.LayoutParams) || ((GridLayoutManager.LayoutParams) view.getLayoutParams()).getSpanSize() == 1;
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        outRect.set(0, 0, spacing.getGap(), isCell(view, parent) ? spacing.getGap() : 0);
    }
}
