package org.telegram.ui.ActionBar;

import android.graphics.RectF;
import android.view.View;

import androidx.annotation.Nullable;

import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;

/**
 * A glass header whose menus open in a {@link SimpleActionBarMenuOverlay}, growing out of the glass of its buttons:
 * {@link SimpleActionBar}, an {@link ActionBar} on glass, or a pill of its own (e.g. the channel's membership pill).
 */
public interface MenuOverlayHost {
    /** A new glass drawable of a menu owned by {@code owner}; null without glass. */
    @Nullable
    BlurredBackgroundDrawable createMenuGlass(View owner);

    @Nullable
    BlurredBackgroundColorProvider getMenuGlassColorProvider();

    /** The glass color of the buttons, a menu growing out of them starts with it. */
    int getButtonsGlassBackgroundColor();

    /** The colors of the buttons' glass: a menu growing out of them starts with their stroke and outline too. */
    @Nullable
    default BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
        return null;
    }

    boolean hasMenuGlassStroke();

    /** 0 while a menu is the button's glass, 1 once it is open. */
    void setMenuGlassFrostedProgress(float progress);

    /**
     * The glass the menu of {@code item} grows out of, in this view: true for the whole pill of the buttons
     * (then {@link #getMenuView()} is drawn by the overlay), false for a circle around the item.
     */
    boolean getMenuItemGlassRect(ActionBarMenuItem item, RectF out);

    /** The pill with its buttons, drawn by the overlay while a menu grows out of it; null when it stays in its place. */
    @Nullable
    View getMenuView();

    /** A view that stays in its place under the menu and is not dimmed with the screen: the cell of a long press menu. */
    @Nullable
    default View getMenuLiftedView() {
        return null;
    }

    /** The card of {@link #getMenuLiftedView()} in its coordinates: the dim leaves it out. Returns the radius of its corners. */
    default float getMenuLiftedShape(RectF out) {
        final View view = getMenuLiftedView();
        out.set(0, 0, view.getWidth(), view.getHeight());
        return 0;
    }

    /** The top part of the overlay, in px, that {@link #getMenuLiftedView()} is not lifted over (the header). */
    default int getMenuLiftedClipTop() {
        return 0;
    }

    /** The overlay draws the glass of {@code item} while its menu is shown; null when it has closed. */
    void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item);

    /** The overlay showing a menu of this header, opened or closing. */
    @Nullable
    SimpleActionBarMenuOverlay getOpenMenuOverlay();

    @Nullable
    Theme.ResourcesProvider getMenuResourcesProvider();

    /** The view the rects of {@link #getMenuItemGlassRect} are in. */
    default View getMenuHostView() {
        return (View) this;
    }

    /**
     * The menu grows upward out of a pill under it, centred on it, as the chip menu of the QR screen: the width leads,
     * the moving edge bulges, the rows ride the shape rigidly. Otherwise it grows down out of a header button.
     */
    default boolean isMenuFromPillBelow() {
        return false;
    }

    /** A menu growing up out of a pill below starts at the pill's start edge instead of being centred on it. */
    default boolean isMenuAlignedStart() {
        return false;
    }

    /**
     * The menu growing down out of a button is centred on it, as far as the screen lets it (a filter pill in a row);
     * otherwise its right edge stays on the button's, as from the header's buttons at the right.
     */
    default boolean isMenuCentered() {
        return false;
    }

    /** Whether the button the menu grows out of is on glass; without it the menu's glass appears as it grows (a bare icon). */
    default boolean hasButtonGlass() {
        return true;
    }

    /** [VOICE-LIVE-AI] a menu growing up out of a pill below it may also reach this far below the pill (room both ways) */
    default int getMenuExtraBelow() {
        return 0;
    }

    /** [VOICE-LIVE] the open menu's height cap in px (its rows scroll past it), 0 = only the screen limits it */
    default int getMenuMaxHeight() {
        return 0;
    }

    /**
     * The fill of a tinted pill without glass ({@link #hasButtonGlass()} false), 0 = none: the overlay paints it on the
     * growing shape, fading out as the glass fades in, and the pill's view is drawn without its own background meanwhile.
     */
    default int getMenuAnchorTint() {
        return 0;
    }

    /** [VOICE-LIVE-AI] the dim behind the open menu (0..255), -1 = the default */
    default int getMenuDimAlpha() {
        return -1;
    }

    /** How far above the top of the button's glass a menu growing down out of it starts. */
    default int getMenuRise() {
        return 0;
    }

    /** How far the open menu growing down out of the button moves from its place at the button's end edge, in px. */
    default int getMenuShiftX() {
        return 0;
    }

    default int getMenuShiftY() {
        return 0;
    }

    /**
     * Whether the pill's content fades out and the items fade in as the menu's shape visibly grows (a pill with text,
     * about as wide as its menu) rather than with its faster side.
     */
    default boolean isMenuContentFadeByShape() {
        return false;
    }
    /**
     * Whether the host keeps drawing the glass of the button under the menu's glass while that fades in (see
     * {@link SimpleActionBarMenuOverlay#getGlassAlpha()}); otherwise the menu's glass is the button's from the first frame.
     */
    default boolean keepsButtonGlassUnderMenu() {
        return false;
    }

    /** The menu of {@code item} (null: of the host's own pill) is centered under it, not at its right. */
    default boolean isMenuCentered(@Nullable ActionBarMenuItem item) {
        return false;
    }

    /**
     * Whether the pill the menu of {@code item} grows out of is glass already (it becomes the menu's glass); otherwise
     * the menu's glass fades in around it, e.g. around a title.
     */
    default boolean hasGlassUnderMenu(@Nullable ActionBarMenuItem item) {
        return true;
    }
}
