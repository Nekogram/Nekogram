package org.telegram.ui.bots;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewTreeObserver;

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
 * A menu of a chip under the message field of an agent bot chat (the model, the effort): it opens in the screen's
 * {@link SimpleActionBarMenuOverlay}, the menu's glass growing up out of the chip, and goes along with the chip when it
 * moves (the keyboard opening or closing).
 */
public abstract class AgentChipMenu implements MenuOverlayHost {

    /** The glass of the menus, from the chat: the input island's going over to the frosted one as a menu opens. */
    public static class Glass {
        public final SimpleActionBarMenuOverlay overlay;
        public final BlurredBackgroundDrawableViewFactory factory;
        @Nullable
        public final GlassSourceCrossfade source;
        public final BlurredBackgroundColorProvider menuColors;
        public final BlurredBackgroundColorProvider pillColors;

        public Glass(SimpleActionBarMenuOverlay overlay, BlurredBackgroundDrawableViewFactory factory, @Nullable GlassSourceCrossfade source,
                     BlurredBackgroundColorProvider menuColors, BlurredBackgroundColorProvider pillColors) {
            this.overlay = overlay;
            this.factory = factory;
            this.source = source;
            this.menuColors = menuColors;
            this.pillColors = pillColors;
        }
    }

    protected final int currentAccount;
    protected final View chip;
    protected final SimpleActionBarMenuOverlay overlay;
    protected final Theme.ResourcesProvider resourcesProvider;
    private final Glass glass;

    protected final ActionBarPopupWindow.ActionBarPopupWindowLayout layout;

    private boolean shown;
    // the chip's own fill, off while the overlay draws the chip (the overlay paints the fill on the growing shape)
    private Drawable chipBackground;

    // the chip moves with the keyboard: the menu goes along with it
    private final int[] chipPosition = new int[2];
    private int chipY = Integer.MIN_VALUE;
    private final ViewTreeObserver.OnPreDrawListener chipWatcher = this::onChipPreDraw;
    private ViewTreeObserver watchedObserver;

    protected AgentChipMenu(int currentAccount, View chip, Glass glass, Theme.ResourcesProvider resourcesProvider) {
        this.currentAccount = currentAccount;
        this.chip = chip;
        this.glass = glass;
        this.overlay = glass.overlay;
        this.resourcesProvider = resourcesProvider;
        layout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(chip.getContext(), 0, resourcesProvider, ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_DONT_USE_SCROLLVIEW);
    }

    /** Fills the menu before it opens; false when there is nothing to show. */
    protected abstract boolean onPrepare();

    /** The menu has opened (true) or has closed (false). */
    protected void onShown(boolean shown) {}

    /** Settings changed (here or in another session): the menu follows. */
    public void update() {}

    public void show() {
        if (isShowing() || !chip.isAttachedToWindow() || chip.getWidth() == 0 || !onPrepare()) return;
        overlay.setOnClosed(null);
        overlay.open(this, layout);
    }

    public boolean isShowing() {
        return overlay.isShown(this);
    }

    /** Pours the menu back into the chip. */
    public void dismiss() {
        if (isShowing()) {
            overlay.close(true);
        }
    }

    protected int getColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    private boolean onChipPreDraw() {
        chip.getLocationInWindow(chipPosition);
        if (chipPosition[1] != chipY) {
            chipY = chipPosition[1];
            overlay.updateMenuPosition();
        }
        return true;
    }

    /* MenuOverlayHost */

    @Nullable
    @Override
    public BlurredBackgroundDrawable createMenuGlass(View owner) {
        return glass.factory.create(owner).setColorProvider(glass.menuColors).setRadius(dp(22)).setPadding(dp(6));
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getMenuGlassColorProvider() {
        return glass.menuColors;
    }

    @Override
    public int getButtonsGlassBackgroundColor() {
        return glass.pillColors.getBackgroundColor();
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
        return glass.pillColors;
    }

    @Override
    public boolean hasMenuGlassStroke() {
        return true;
    }

    @Override
    public void setMenuGlassFrostedProgress(float progress) {
        if (glass.source != null) {
            glass.source.setProgress(progress);
        }
    }

    @Override
    public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
        out.set(0, 0, chip.getWidth(), chip.getHeight());
        return true;
    }

    @Override
    public View getMenuView() {
        return chip;
    }

    @NonNull
    @Override
    public View getMenuHostView() {
        return chip;
    }

    @Override
    public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
        final boolean wasShown = shown;
        shown = overlay != null;
        // the overlay draws the chip while the menu grows out of it
        chip.setAlpha(shown ? 0f : 1f);
        if (getMenuAnchorTint() != 0 && shown != wasShown) {
            if (shown) {
                chipBackground = chip.getBackground();
                chip.setBackground(null);
            } else if (chipBackground != null) {
                chip.setBackground(chipBackground);
                chipBackground = null;
            }
        }
        if (watchedObserver != null) {
            if (watchedObserver.isAlive()) {
                watchedObserver.removeOnPreDrawListener(chipWatcher);
            }
            watchedObserver = null;
        }
        if (shown) {
            chip.getLocationInWindow(chipPosition);
            chipY = chipPosition[1];
            watchedObserver = chip.getViewTreeObserver();
            watchedObserver.addOnPreDrawListener(chipWatcher);
        }
        onShown(shown);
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

    @Override
    public boolean isMenuFromPillBelow() {
        return true;
    }

    @Override
    public boolean isMenuAlignedStart() {
        return true;
    }

    @Override
    public boolean hasButtonGlass() {
        // a tinted chip on the input island: the menu's glass appears over it
        return false;
    }
}
