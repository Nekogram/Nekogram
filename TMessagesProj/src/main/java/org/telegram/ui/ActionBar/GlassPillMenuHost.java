package org.telegram.ui.ActionBar;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.RectF;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

/**
 * A screen's glass pill (a filter, a balance) as a host of a {@link SimpleActionBarMenuOverlay}: the menu grows out of
 * the pill's glass as the menus of the header's buttons. The pill is a frame with its glass as the background, inset by
 * {@code glassPadding}; its content (the texts, without the glass) is drawn by the overlay while the menu grows out of it,
 * the pill itself is hidden meanwhile.
 */
public class GlassPillMenuHost implements MenuOverlayHost {
    private final BaseFragmentSimpleGlass glass;
    private final BlurredBackgroundColorProvider colors;
    private final Theme.ResourcesProvider resourcesProvider;
    private final int glassPadding;

    private FrameLayout pill;
    private View content;
    private SimpleActionBarMenuOverlay overlay;
    private boolean centered;
    private boolean shown;

    public GlassPillMenuHost(BaseFragmentSimpleGlass glass, BlurredBackgroundColorProvider colors, Theme.ResourcesProvider resourcesProvider, int glassPadding) {
        this.glass = glass;
        this.colors = colors;
        this.resourcesProvider = resourcesProvider;
        this.glassPadding = glassPadding;
    }

    /**
     * Shows {@code options} growing out of {@code pill}; {@code centered}: the menu centred on the pill (a pill in a row),
     * otherwise at the pill's edge (a pill at the screen's edge). Returns false when it can't (then nothing is shown).
     */
    public boolean show(FrameLayout pill, View content, boolean centered, @Nullable SimpleActionBarMenuOverlay overlay, ItemOptions options) {
        // not isLaidOut(): it is reset when the screen comes back (a fragment over it closed) though the pill is laid out
        if (overlay == null || overlay.isOpened() || !pill.isAttachedToWindow() || pill.getWidth() <= 0
                || !(options.getLayout() instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout)) {
            return false;
        }
        set(pill, content, centered, overlay);
        // without a popup window ItemOptions#dismiss only runs this
        options.setOnDismiss(() -> overlay.close(true));
        overlay.open(this, (ActionBarPopupWindow.ActionBarPopupWindowLayout) options.getLayout());
        return true;
    }

    private void set(FrameLayout pill, View content, boolean centered, SimpleActionBarMenuOverlay overlay) {
        if (shown && this.pill != null && this.pill != pill) {
            this.pill.setVisibility(View.VISIBLE);
        }
        this.pill = pill;
        this.content = content;
        this.centered = centered;
        this.overlay = overlay;
    }

    @Nullable
    @Override
    public BlurredBackgroundDrawable createMenuGlass(View owner) {
        return glass.menuFactory.create(owner).setColorProvider(colors).setRadius(dp(23)).setPadding(dp(6));
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getMenuGlassColorProvider() {
        return colors;
    }

    @Override
    public int getButtonsGlassBackgroundColor() {
        return colors.getBackgroundColor();
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
        return colors;
    }

    @Override
    public boolean hasMenuGlassStroke() {
        return true;
    }

    @Override
    public void setMenuGlassFrostedProgress(float progress) {
        if (glass.menuGlassSource != null) {
            glass.menuGlassSource.setProgress(progress);
        }
    }

    @Override
    public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
        out.set(glassPadding, glassPadding, pill.getWidth() - glassPadding, pill.getHeight() - glassPadding);
        return true;
    }

    @Override
    public View getMenuView() {
        return content;
    }

    @Override
    public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
        shown = overlay != null;
        // the overlay draws the pill's glass and its content while the menu is shown
        pill.setVisibility(shown ? View.INVISIBLE : View.VISIBLE);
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
        return pill;
    }

    @Override
    public boolean isMenuCentered() {
        return centered;
    }

    /** The pill's text stays until the shape has visibly grown out of it. */
    @Override
    public boolean isMenuContentFadeByShape() {
        return true;
    }

    /** As the chat's header menu: the menu starts a little above the pill. */
    @Override
    public int getMenuRise() {
        return dp(8);
    }
}
