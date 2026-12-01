package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.MenuOverlayHost;
import org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.chat.layouts.ChatActivityChannelButtonsLayout;
import org.telegram.utils.glass.source.GlassSourceCrossfade;

/**
 * The menu of the channel's membership pill: it opens in the screen's {@link SimpleActionBarMenuOverlay}, the pill's glass
 * grows upward into the menu as the QR screen's chip menu does and goes over to the frosted glass of the menus.
 * The overlay owns the menu's glass; the pill keeps its own and hides it while the menu is shown.
 */
public class ChannelMembershipMenu implements MenuOverlayHost {
    /** The glass the pill is drawn on (the input island of the chat): where it is, hidden while the menu is shown. */
    public interface PillGlass {
        View getGlassOwner();

        /** The shape of the pill's glass in {@link #getGlassOwner()}. */
        void getGlassRect(RectF out);

        void setGlassHidden(boolean hidden);
    }

    private final ChatActivityChannelButtonsLayout source;
    private final PillGlass pill;
    private final SimpleActionBarMenuOverlay overlay;
    private final BlurredBackgroundDrawableViewFactory glassFactory;
    @Nullable
    private final GlassSourceCrossfade glassSource;
    private final BlurredBackgroundColorProvider menuColors;
    private final BlurredBackgroundColorProvider pillColors;
    private final Theme.ResourcesProvider resourcesProvider;
    private final ActionBarPopupWindow.ActionBarPopupWindowLayout layout;

    private boolean shown;
    private Runnable pendingAction;

    /**
     * @param glassFactory the glass of the menu, made of {@code glassSource}: the pill's glass going over to the frosted one
     * @param pillColors the colors of the pill's glass (the input island's), the menu starts with them
     */
    public ChannelMembershipMenu(ChatActivityChannelButtonsLayout source, PillGlass pill, SimpleActionBarMenuOverlay overlay,
                                 BlurredBackgroundDrawableViewFactory glassFactory, @Nullable GlassSourceCrossfade glassSource,
                                 BlurredBackgroundColorProvider menuColors, BlurredBackgroundColorProvider pillColors,
                                 Theme.ResourcesProvider resourcesProvider) {
        this.source = source;
        this.pill = pill;
        this.overlay = overlay;
        this.glassFactory = glassFactory;
        this.glassSource = glassSource;
        this.menuColors = menuColors;
        this.pillColors = pillColors;
        this.resourcesProvider = resourcesProvider;
        layout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(source.getContext(), resourcesProvider);
    }

    /** Removes the rows: the menu is built again for each opening. */
    public ChannelMembershipMenu clear() {
        layout.removeInnerViews();
        return this;
    }

    public ChannelMembershipMenu add(int icon, CharSequence text, Runnable action) {
        return add(icon, text, false, action);
    }

    public ChannelMembershipMenu add(int icon, CharSequence text, boolean destructive, Runnable action) {
        final ActionBarMenuSubItem row = new ActionBarMenuSubItem(source.getContext(), false, false, resourcesProvider);
        row.setPadding(dp(18), 0, dp(18), 0);
        row.setMinimumWidth(dp(232));
        row.setTextAndIcon(text, icon);
        row.setColorKeys(destructive ? Theme.key_text_RedRegular : Theme.key_actionBarDefaultSubmenuItem, destructive ? Theme.key_text_RedRegular : Theme.key_actionBarDefaultSubmenuItemIcon);
        row.setSelectorColorKey(destructive ? Theme.key_text_RedRegular : Theme.key_actionBarDefaultSubmenuItem, .12f);
        row.setOnClickListener(v -> {
            if (!overlay.isOpened()) {
                return;
            }
            // the action runs once the menu has poured back into the pill
            pendingAction = action;
            overlay.close(true);
        });
        layout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        return this;
    }

    public void show() {
        if (isShowing() || !source.getContainer().isAttachedToWindow() || source.getContainer().getWidth() == 0) {
            return;
        }
        pendingAction = null;
        overlay.setOnClosed(() -> {
            final Runnable action = pendingAction;
            pendingAction = null;
            if (action != null) {
                action.run();
            }
        });
        overlay.open(this, layout);
    }

    public boolean isShowing() {
        return overlay.isShown(this);
    }

    /** Pours the menu back into the pill, without an action. */
    public void dismiss() {
        pendingAction = null;
        if (isShowing()) {
            overlay.close(true);
        }
    }

    /** Closes the menu at once, without its action. */
    public void dismissImmediately() {
        pendingAction = null;
        if (isShowing()) {
            overlay.close(false);
        }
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
        return true;
    }

    @Override
    public void setMenuGlassFrostedProgress(float progress) {
        if (glassSource != null) {
            glassSource.setProgress(progress);
        }
    }

    @Override
    public boolean getMenuItemGlassRect(@Nullable ActionBarMenuItem item, RectF out) {
        pill.getGlassRect(out);
        return true;
    }

    @Override
    public View getMenuView() {
        return source.getContainer();
    }

    @Override
    public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
        shown = overlay != null;
        // the overlay draws the pill's glass and its label while the menu is shown
        source.setCenterMenuVisible(shown);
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
        return true;
    }
}
