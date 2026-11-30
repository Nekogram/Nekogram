package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.MenuOverlayHost;
import org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.utils.glass.source.GlassSourceCrossfade;

/**
 * [VOICE-LIVE-AI] A menu that grows out of a pill, in the screen's {@link SimpleActionBarMenuOverlay} — the chat's ⋮ menu
 * code (glass, morph out of the pill, rows riding the shape, folding back on an outside tap), for any pill: its glass
 * rect / owner come from a {@link PillGlass}, its content (label, chevron) is a view the overlay draws while morphing.
 */
public class PillMenu implements MenuOverlayHost {
    /** The glass the pill is drawn on: where it is, hidden while the menu is shown. */
    public interface PillGlass {
        View getGlassOwner();

        /** The shape of the pill's glass in {@link #getGlassOwner()}. */
        void getGlassRect(RectF out);

        void setGlassHidden(boolean hidden);
    }

    private final Context context;
    private final View menuView;
    private final PillGlass pill;
    private final SimpleActionBarMenuOverlay overlay;
    private final BlurredBackgroundDrawableViewFactory glassFactory;
    @Nullable
    private final GlassSourceCrossfade glassSource;
    private final BlurredBackgroundColorProvider menuColors;
    private final BlurredBackgroundColorProvider pillColors;
    private final Theme.ResourcesProvider resourcesProvider;
    private final ActionBarPopupWindow.ActionBarPopupWindowLayout layout;

    private boolean shown, fromBelow = true, wasOpen;
    private int extraBelow;

    @Override
    public int getMenuExtraBelow() {
        return extraBelow;
    }
    private int bottomLimitInWindow = -1, rowsHeight, maxHeight;

    /** [VOICE-LIVE] the menu's height cap (dp, the glass' padding included); its rows scroll past it */
    public PillMenu setMaxHeight(int dp) {
        maxHeight = dp(dp);
        return this;
    }

    @Override
    public int getMenuMaxHeight() {
        return maxHeight;
    }

    /** rows never grow below this window y (the composer's top) */
    public PillMenu setBottomLimit(int windowY) {
        bottomLimitInWindow = windowY;
        return this;
    }
    private Runnable pendingAction, onClosed;

    public PillMenu(Context context, View menuView, PillGlass pill, SimpleActionBarMenuOverlay overlay,
                    BlurredBackgroundDrawableViewFactory glassFactory, @Nullable GlassSourceCrossfade glassSource,
                    BlurredBackgroundColorProvider menuColors, BlurredBackgroundColorProvider pillColors,
                    Theme.ResourcesProvider resourcesProvider) {
        this.context = context;
        this.menuView = menuView;
        this.pill = pill;
        this.overlay = overlay;
        this.glassFactory = glassFactory;
        this.glassSource = glassSource;
        this.menuColors = menuColors;
        this.pillColors = pillColors;
        this.resourcesProvider = resourcesProvider;
        // [ASR-VARIANTS] with a swipeback, as the chat's ⋮ menu: a row may open a second page (openPage)
        layout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, org.telegram.messenger.R.drawable.popup_fixed_alert2, resourcesProvider, ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_USE_SWIPEBACK);
    }

    /** [ASR-VARIANTS] Slides in a second page (e.g. a language's variants): Back on top, then {@code rows}, each folding the
     *  menu back and running its action, as {@link #addRow}. Back (or a swipe) returns to the first page. */
    public PillMenu openPage(java.util.List<View> rows, java.util.List<Runnable> actions, int heightDp) {
        final ActionBarPopupWindow.ActionBarPopupWindowLayout page = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, org.telegram.messenger.R.drawable.popup_fixed_alert2, resourcesProvider);
        final org.telegram.ui.ActionBar.ActionBarMenuSubItem back = ActionBarMenuItem.addItem(page, org.telegram.messenger.R.drawable.msg_arrow_back,
            org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.Back), false, resourcesProvider);
        back.setOnClickListener(v -> layout.getSwipeBack().closeForeground());
        page.addView(new ActionBarPopupWindow.GapView(context, resourcesProvider), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        for (int i = 0; i < rows.size(); i++) {
            final View row = rows.get(i);
            final Runnable action = actions.get(i);
            row.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), .12f), Theme.RIPPLE_MASK_ALL));
            row.setMinimumWidth(dp(220));
            row.setOnClickListener(v -> {
                if (!overlay.isOpened()) return;
                pendingAction = action;
                overlay.close(true);
            });
            page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, heightDp));
        }
        layout.getSwipeBack().openForeground(layout.addViewToSwipeBack(page));
        return this;
    }

    /** A row of any view (its own icon / text); tapping it folds the menu back and then runs {@code action}. */
    public PillMenu addRow(View row, int heightDp, Runnable action) {
        row.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), .12f), Theme.RIPPLE_MASK_ALL));
        row.setMinimumWidth(dp(220));
        row.setOnClickListener(v -> {
            if (!overlay.isOpened()) return;
            pendingAction = action;
            overlay.close(true);
        });
        layout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, heightDp));
        rowsHeight += dp(heightDp);
        return this;
    }

    private org.telegram.messenger.Utilities.Callback<Float> onProgress;

    /** the morph's progress: 0 = the pill, 1 = the open menu (both ways) */
    public PillMenu setOnProgress(org.telegram.messenger.Utilities.Callback<Float> onProgress) {
        this.onProgress = onProgress;
        return this;
    }

    public PillMenu setOnClosed(Runnable onClosed) {
        this.onClosed = onClosed;
        return this;
    }

    public void show() {
        if (isShowing()) return;
        // user 11-13: it grows where there is room for its rows — the keyboard counts as taken space: down when the
        // rows fit between the pill and the keyboard / screen bottom, otherwise up (or the larger side)
        final RectF r = new RectF();
        pill.getGlassRect(r);
        final View owner = pill.getGlassOwner();
        final int[] loc = new int[2];
        owner.getLocationInWindow(loc);
        final android.graphics.Rect visible = new android.graphics.Rect();
        owner.getWindowVisibleDisplayFrame(visible);
        float need = rowsHeight + dp(24); // the rows + the glass' padding (a measure here came back empty)
        if (maxHeight > 0) need = Math.min(need, maxHeight);
        final int bottom = bottomLimitInWindow > 0 ? Math.min(visible.bottom, bottomLimitInWindow) : visible.bottom;
        final float below = bottom - (loc[1] + r.bottom), above = (loc[1] + r.top) - visible.top;
        fromBelow = !(below >= need || below > above);
        // user 11-13: neither side fits (keyboard up): grow up AND down over the pill, using the room on both sides
        extraBelow = fromBelow && above < need ? (int) Math.max(0, Math.min(below - dp(8), need - above)) : 0;
        pendingAction = null;
        overlay.setOnClosed(() -> {
            final Runnable action = pendingAction;
            pendingAction = null;
            // the picked action first (it may tell the pill's owner to hold its state), then the close bookkeeping
            if (action != null) action.run();
            if (onClosed != null) onClosed.run();
        });
        overlay.open(this, layout);
    }

    public boolean isShowing() {
        return overlay.isShown(this);
    }

    public void dismiss() {
        pendingAction = null;
        if (isShowing()) overlay.close(true);
    }

    /* MenuOverlayHost */

    @Nullable
    @Override
    public BlurredBackgroundDrawable createMenuGlass(View owner) {
        return glassFactory.create(owner).setColorProvider(menuColors).setRadius(dp(22)).setPadding(dp(6));
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getMenuGlassColorProvider() {
        return menuColors;
    }

    @Override
    public int getButtonsGlassBackgroundColor() {
        return pillColors.getBackgroundColor();
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
        return pillColors;
    }

    @Override
    public boolean hasMenuGlassStroke() {
        return true; // user 11-13: a thin light edge + the menus' soft shadow, so it doesn't melt into the frost
    }

    @Override
    public void setMenuGlassFrostedProgress(float progress) {
        if (glassSource != null) glassSource.setProgress(progress);
        if (onProgress != null) onProgress.run(progress);
        // user 11-13: the fold's settling tail left an empty pill glass over the real one (~0.5 s, no label): once the
        // menu is back at the pill size, it ends there and the pill (with its label) is itself again
        if (progress > .9f) wasOpen = true;
        if (wasOpen && progress < .06f && !overlay.isOpened() && shown) {
            wasOpen = false;
            overlay.post(() -> overlay.close(false));
        }
    }

    @Override
    public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
        pill.getGlassRect(out);
        // user 11-13: the menu sits a little past the pill's edge so it fully covers the neighbouring pill's rim
        if (fromBelow) out.bottom += dp(6); else out.top -= dp(6);
        return true;
    }

    @Override
    public View getMenuView() {
        return menuView;
    }

    @Override
    public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
        shown = overlay != null;
        pill.setGlassHidden(shown);
    }

    @Nullable
    @Override
    public SimpleActionBarMenuOverlay getOpenMenuOverlay() {
        return shown ? overlay : null;
    }

    @Nullable
    @Override
    public Theme.ResourcesProvider getMenuResourcesProvider() {
        return resourcesProvider;
    }

    @NonNull
    @Override
    public View getMenuHostView() {
        return pill.getGlassOwner();
    }

    @Override
    public boolean isMenuFromPillBelow() {
        return fromBelow;
    }

    @Override
    public int getMenuDimAlpha() {
        return 0x33; // user 11-13: 20 % darker behind the menu, so it stands out
    }

    @Override
    public boolean isMenuCentered() {
        return true; // growing down: centred on the pill as far as the screen lets it
    }
}
