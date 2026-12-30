package org.telegram.utils.grid;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Pinch-to-zoom of a square-cell grid list: the column count follows the fingers continuously and settles on a whole
 * count when they lift.
 *
 * While it zooms the list is not moved: it is laid out at the densest whole count the zoom has reached (so it holds
 * every cell the zoom shows) and its children are drawn where {@link GridZoomModel} puts them, by the canvas, two
 * neighbouring counts crossfading; nothing else of the children changes. At the end the list is laid out once at the
 * count it settled on, exactly where the last frame drew it.
 *
 * The adapter's data may change while it zooms: the zoom watches the adapter and draws the new content from the next
 * frame on, the row of the cell under the fingers staying where it is. A change of the grid's shape (the tile, the
 * header, the lead cells, no items left) ends the zoom at the nearest count instead.
 *
 * The host is the list's owner: it describes the grid, lays the list out at a count, draws the children by the model
 * and keeps everything that follows the list's layout (a sheet over it, a fast scroll) still while {@link #isActive()}.
 */
public final class GridZoomController implements GridZoomGesture.Callback {

    public interface Host {
        /** A zoom may start around (x, y), in the list's coordinates: a pinch's focus, or the list's middle for animateTo. */
        boolean canZoom(float x, float y);

        /** Fills the model's content and every whole count's state for the grid as it is now. */
        void fillModel(@NonNull GridZoomModel model);

        /** The count the list is laid out at. */
        int getLayoutColumns();

        /**
         * The key of a child of the list (see GridZoomModel's keys), {@link GridZoomModel#KEY_NONE} for one not drawn
         * while zooming. Of the adapter's data as it is now: from the child's adapter position, not from what it was
         * bound to (a change moves children before it rebinds them).
         */
        int keyOf(@NonNull View child);

        /** What a key's item is, to find it after the data changes (see findKey); null for none. */
        @Nullable
        Object identityOf(int key);

        /** The key of an item {@link #identityOf} gave, in the data as it is now; {@link GridZoomModel#KEY_NONE} for one gone. */
        int findKey(@NonNull Object identity);

        /**
         * The cells' first row is where the list rests at its top (the list's scroll moves something with it, a sheet):
         * the cells' top stays where it is while zooming.
         */
        boolean isCellsTopFixed();

        /** The highest the cells' top may be while zooming (where the list's scroll still moves nothing else). */
        float getMaxCellsTop();

        /**
         * Lays the list out at {@code columns} with the cell of {@code key} at {@code keyTop} (a key of the model; for
         * {@link GridZoomModel#KEY_NONE} the first cells' row at {@code cellsTop}). The layout follows on the next frame.
         */
        void applyColumns(int columns, float cellsTop, int key, float keyTop);

        void cancelClicks();

        void onZoomStart();

        /** A frame of the zoom: everything drawn from the model (a decoration, the glass over the list) redraws. */
        void onZoomFrame();

        /** The list is laid out at {@code columns} where the zoom ended: everything that follows its layout goes on. */
        void onZoomEnd(int columns, boolean changed);

        /** Two fingers held the list and let go without a zoom: what waits for the list to be let go goes on. */
        void onListReleased();
    }

    private static final int IDLE = 0, PINCHING = 1, SETTLING = 2, FINISHING = 3;

    private final RecyclerView list;
    private final Host host;
    private final GridZoomModel model;
    private final GridZoomGesture gesture;

    private int state = IDLE;
    private int startColumns;
    private int layoutColumns;
    private boolean layoutPending;
    private float startCell;
    private int endColumns;
    private ValueAnimator settle;

    private final float[] places = new float[2];
    private final int[] range = new int[2];

    /* The adapter while active, and its changes the model has not taken yet */
    private RecyclerView.Adapter<?> observed;
    private boolean contentChanged, contentFollowUp, contentReshaped;
    /* Set while the zoom's own layout notifies the adapter (applyColumns) */
    private boolean applying;

    /* The cell under the focus, as of the content the model has: its key, item and rows in the pair's grids */
    private int focusKey = GridZoomModel.KEY_NONE;
    private Object focusIdentity;
    private final int[] focusRows = new int[2];

    private final RecyclerView.AdapterDataObserver observer = new RecyclerView.AdapterDataObserver() {
        @Override
        public void onChanged() {
            onContentChanged();
        }

        @Override
        public void onItemRangeInserted(int positionStart, int itemCount) {
            onContentChanged();
        }

        @Override
        public void onItemRangeRemoved(int positionStart, int itemCount) {
            onContentChanged();
        }

        @Override
        public void onItemRangeMoved(int fromPosition, int toPosition, int itemCount) {
            onContentChanged();
        }

        // a range changed in place is rebound where it is: its children are drawn as they are
    };

    private final Runnable contentFollowUpRunnable = this::followContentChange;

    public GridZoomController(@NonNull RecyclerView list, @NonNull Host host, int minColumns, int maxColumns) {
        this(list, host, new GridZoomModel(minColumns, maxColumns));
    }

    /** With the counts the grid may rest at, ascending (see GridZoomModel). */
    public GridZoomController(@NonNull RecyclerView list, @NonNull Host host, @NonNull int[] counts) {
        this(list, host, new GridZoomModel(counts));
    }

    private GridZoomController(@NonNull RecyclerView list, @NonNull Host host, @NonNull GridZoomModel model) {
        this.list = list;
        this.host = host;
        this.model = model;
        gesture = new GridZoomGesture(list, this);
    }

    /** Add to the list after its other touch listeners: they see a touch before a pinch takes it. */
    public GridZoomGesture getGesture() {
        return gesture;
    }

    public GridZoomModel getModel() {
        return model;
    }

    /** Zooming, settling or waiting for the last layout: the list's children are drawn by the model, not where they are. */
    public boolean isActive() {
        return state != IDLE;
    }

    /** Active, or two fingers on the list that may start a zoom: the list's own scroll settling waits. */
    public boolean isHoldingList() {
        return state != IDLE || gesture.isTracking();
    }

    /* Gesture */

    @Override
    public boolean canStartPinch(float focusX, float focusY) {
        return state == IDLE && host.canZoom(focusX, focusY);
    }

    @Override
    public void onPinchCandidate() {
        host.cancelClicks();
    }

    @Override
    public boolean onPinchBegin(float focusX, float focusY) {
        return state == IDLE && host.canZoom(focusX, focusY) && begin(focusX, focusY);
    }

    /**
     * Zooms to {@code columns} without fingers (a menu's zoom in or out), around the middle of the list's visible cells;
     * false if it can't start (a zoom on, no cells, not a count, or the host would not let a pinch start there).
     */
    public boolean animateTo(int columns) {
        if (state != IDLE || !model.isCount(columns) || list.getWidth() <= 0 || list.getHeight() <= 0) {
            return false;
        }
        final float top = Math.max(0, Math.min(list.getHeight(), host.getMaxCellsTop()));
        final float bottom = list.getHeight() - list.getPaddingBottom();
        final float focusX = list.getWidth() / 2f, focusY = bottom > top ? (top + bottom) / 2f : list.getHeight() / 2f;
        if (!host.canZoom(focusX, focusY)) {
            return false;
        }
        gesture.reset();
        if (!begin(focusX, focusY)) {
            return false;
        }
        settleTo(columns);
        return true;
    }

    private boolean begin(float focusX, float focusY) {
        list.stopScroll();
        host.fillModel(model);
        if (model.getItemCount() <= 0) {
            return false;
        }
        startColumns = layoutColumns = host.getLayoutColumns();
        if (!model.isCount(startColumns)) {
            return false;
        }
        final float top = measureCellsTop();
        if (Float.isNaN(top)) {
            return false;
        }
        model.setFrame(host.isCellsTopFixed(), Math.max(host.getMaxCellsTop(), top), list.getHeight());
        model.setFocus(focusX, focusY);
        model.start(startColumns, top);
        startCell = model.getCell();
        layoutPending = false;
        state = PINCHING;
        startObserving();
        rememberFocus();
        host.cancelClicks();
        host.onZoomStart();
        list.invalidate();
        return true;
    }

    /** The cells' top as the list is laid out now, from a child whose place the model knows; NaN for none. */
    private float measureCellsTop() {
        for (int i = 0, count = list.getChildCount(); i < count; i++) {
            final View child = list.getChildAt(i);
            final int key = host.keyOf(child);
            if (key == GridZoomModel.KEY_NONE) {
                continue;
            }
            if (key == GridZoomModel.KEY_TILE) {
                return child.getTop();
            }
            if (key == GridZoomModel.KEY_HEADER) {
                return child.getTop() + model.getHeaderHeight();
            }
            if (model.slotOf(key) >= 0) {
                return child.getTop() - model.wholeOffsetOf(key, startColumns);
            }
        }
        return Float.NaN;
    }

    @Override
    public void onPinch(float scale, float focusX, float focusY) {
        if (state != PINCHING) {
            return;
        }
        model.setFocus(focusX, focusY);
        update(startCell * scale);
    }

    @Override
    public void onPinchEnd(float velocity) {
        if (state != PINCHING) {
            return;
        }
        // a fling carries the count on in its direction: where the cell would be after a short while at that speed
        final float carried = Math.max(-0.4f, Math.min(0.4f, velocity * 0.12f));
        final int target = model.nearestColumns((float) (model.getCell() * Math.exp(carried)));
        settleTo(target);
    }

    @Override
    public boolean onTouchDown() {
        // a pinch still on at a new touch lost its fingers' end (another view took them)
        if (state == SETTLING || state == PINCHING) {
            // a new touch would land on cells drawn away from their views: the zoom ends now, the touch is not the list's
            finishNow();
            return true;
        }
        return state == FINISHING;
    }

    @Override
    public void onTouchReleased() {
        if (state == IDLE) {
            host.onListReleased();
        }
    }

    /* State */

    private void update(float cell) {
        update(cell, true);
    }

    private void update(float cell, boolean layout) {
        syncContent();
        model.setCell(cell);
        rememberFocus();
        if (layout) {
            ensureLayout();
        }
        list.invalidate();
        host.onZoomFrame();
    }

    /**
     * The list holds every cell the state shows: laid out at the densest count reached, around what is on screen
     * (again when a new pair's grid leaves it short).
     */
    private void ensureLayout() {
        final int dense = model.getProgress() > 0f ? model.getLargeColumns() : model.getSmallColumns();
        if (dense > layoutColumns) {
            layoutColumns = dense;
            relayout();
            return;
        }
        if (layoutPending || !model.itemsBetween(0, list.getHeight(), range)) {
            return;
        }
        int first = Integer.MAX_VALUE, last = Integer.MIN_VALUE;
        for (int i = 0, count = list.getChildCount(); i < count; i++) {
            final int key = host.keyOf(list.getChildAt(i));
            if (key >= 0) {
                first = Math.min(first, key);
                last = Math.max(last, key);
            }
        }
        if (first > range[0] || last < range[1]) {
            relayout();
        }
    }

    private void relayout() {
        layoutPending = true;
        if (model.itemsBetween(0, list.getHeight(), range)) {
            final int key = (range[0] + range[1]) / 2;
            final int grid = model.getProgress() > 0f ? GridZoomModel.LARGE : GridZoomModel.SMALL;
            model.placeOf(grid, key, places);
            applyColumns(layoutColumns, model.cellsTopOf(grid), key, places[1]);
        } else {
            applyColumns(layoutColumns, model.getCellsTop(), GridZoomModel.KEY_NONE, 0);
        }
    }

    private void applyColumns(int columns, float cellsTop, int key, float keyTop) {
        applying = true;
        try {
            host.applyColumns(columns, cellsTop, key, keyTop);
        } finally {
            applying = false;
        }
    }

    /** The list laid itself out: call from its onLayout. */
    public void onListLayout() {
        layoutPending = false;
        if (state == FINISHING) {
            state = IDLE;
            stopObserving();
            host.onZoomEnd(endColumns, endColumns != startColumns);
        }
    }

    private void settleTo(int columns) {
        state = SETTLING;
        endColumns = columns;
        final float from = model.getCell(), to = model.getCellSize(columns);
        final float logFrom = (float) Math.log(from), logTo = (float) Math.log(to);
        final float distance = Math.abs(logTo - logFrom);
        if (distance < 0.002f) {
            finish();
            return;
        }
        settle = ValueAnimator.ofFloat(0f, 1f);
        settle.setDuration((long) Math.min(280, 160 + distance * 300));
        settle.setInterpolator(new DecelerateInterpolator(1.5f));
        settle.addUpdateListener(a -> {
            if (state == SETTLING) {
                update((float) Math.exp(logFrom + (logTo - logFrom) * (float) a.getAnimatedValue()));
            }
        });
        settle.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (settle == animation) {
                    settle = null;
                    if (state == SETTLING) {
                        finish();
                    }
                }
            }
        });
        settle.start();
    }

    /** The settled count, exactly: the list laid out at it where the model has it; the zoom ends with that layout. */
    private void finish() {
        update(model.getCellSize(endColumns), false);
        state = FINISHING;
        layoutColumns = endColumns;
        final int grid = model.columnsOf(GridZoomModel.SMALL) == endColumns ? GridZoomModel.SMALL : GridZoomModel.LARGE;
        final float top = model.cellsTopOf(grid);
        if (model.itemsBetween(0, list.getHeight(), range)) {
            final int key = range[0];
            model.placeOf(grid, key, places);
            applyColumns(endColumns, top, key, places[1]);
        } else {
            applyColumns(endColumns, top, GridZoomModel.KEY_NONE, 0);
        }
        list.invalidate();
    }

    /** Ends a zoom at once, on the count nearest to its state (the list is laid out at it on the next frame). */
    public void finishNow() {
        if (state == PINCHING) {
            gesture.reset();
            endColumns = model.nearestColumns();
            state = SETTLING;
        }
        if (state == SETTLING) {
            if (settle != null) {
                final ValueAnimator animator = settle;
                settle = null;
                animator.cancel();
            }
            finish();
        }
    }

    /**
     * Ends a zoom with the list laid out, now: for a change the zoom can't go through (new data, another size, the
     * list leaving the screen). Its layout is requested; whatever reads the list's children before the next frame
     * reads them at the end count but not yet placed.
     */
    public void cancel() {
        if (state == IDLE) {
            return;
        }
        finishNow();
        if (state == FINISHING) {
            state = IDLE;
            layoutPending = false;
            stopObserving();
            host.onZoomEnd(endColumns, endColumns != startColumns);
        }
    }

    /* Content */

    private void startObserving() {
        stopObserving();
        observed = list.getAdapter();
        if (observed != null) {
            observed.registerAdapterDataObserver(observer);
        }
    }

    private void stopObserving() {
        if (observed != null) {
            observed.unregisterAdapterDataObserver(observer);
            observed = null;
        }
        list.removeCallbacks(contentFollowUpRunnable);
        contentChanged = contentFollowUp = contentReshaped = false;
        focusKey = GridZoomModel.KEY_NONE;
        focusIdentity = null;
    }

    private void onContentChanged() {
        if (applying || state == IDLE) {
            return;
        }
        // the model takes it once a batch of changes is over: at the next frame, or before drawing (syncContent)
        contentChanged = true;
        if (!contentFollowUp) {
            contentFollowUp = true;
            list.postOnAnimation(contentFollowUpRunnable);
        }
        list.invalidate();
    }

    private void rememberFocus() {
        if (contentChanged) {
            // the data is already the new one: what was under the focus is what the last state remembered
            return;
        }
        focusKey = model.focusKey();
        focusIdentity = focusKey >= 0 ? host.identityOf(focusKey) : null;
        model.pairRowsOf(focusKey, focusRows);
    }

    /**
     * Takes the adapter's changed data into the model, the row under the fingers staying where it is drawn: call
     * before drawing from the model. Changes nothing else (no layout): the rest follows at the next frame.
     */
    public void syncContent() {
        if (!contentChanged || state == IDLE) {
            return;
        }
        contentChanged = false;
        final boolean tile = model.hasTile();
        final int lead = model.getLeadCount(), header = model.getHeaderHeight();
        host.fillModel(model);
        if (model.getItemCount() <= 0 || model.hasTile() != tile || model.getLeadCount() != lead || model.getHeaderHeight() != header) {
            // another shape: the pair and the list's layout are not of it; the zoom ends at the next frame
            contentReshaped = true;
            return;
        }
        int key = focusKey;
        if (key >= 0) {
            key = focusIdentity != null ? host.findKey(focusIdentity) : GridZoomModel.KEY_NONE;
            if (key == GridZoomModel.KEY_NONE) {
                // gone: what took its place stays there
                key = Math.min(focusKey, model.getItemCount() - 1);
            }
        }
        model.rebase(key, focusRows);
        rememberFocus();
    }

    private void followContentChange() {
        contentFollowUp = false;
        if (state == IDLE) {
            return;
        }
        syncContent();
        if (contentReshaped) {
            contentReshaped = false;
            cancel();
            return;
        }
        if (state == FINISHING) {
            // the end's layout was asked for the old data: asked again where the new data is drawn
            finish();
        } else {
            ensureLayout();
        }
        list.invalidate();
        host.onZoomFrame();
    }
}
