package org.telegram.ui.ActionBar;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Adapters.FiltersView;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.utils.glass.source.GlassSourceCrossfade;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.utils.settings.SharedSettings;

import java.util.ArrayList;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;

/**
 * Lightweight header for the "simple glass" screens (settings-like lists under a progressive blur).
 * It mirrors the commonly used part of the {@link ActionBar} API: back button, centered title and
 * subtitle, menu with popup sub items, search and action mode. Buttons sit on glass pills; the
 * menu pill morphs into the search field and into the action mode pill.
 */
public class SimpleActionBar extends FrameLayout implements FactorAnimator.Target, NotificationCenter.NotificationCenterDelegate, Theme.Colorable, MenuOverlayHost, ItemOptions.ScrimOccluder {
    static final long DURATION = 380;
    /** The search fading in place when there is no menu button to morph from. */
    private static final long SEARCH_FADE_DURATION = 220;

    private static final int ANIMATOR_SEARCH = 0;
    private static final int ANIMATOR_ACTION_MODE = 1;
    private static final int ANIMATOR_SEARCH_CLEAR = 2;

    final Theme.ResourcesProvider resourcesProvider;

    private final BackButtonView backButton;
    private final TitleLayout titleLayout;
    private SimpleActionBarMenu menu;
    private SimpleActionBarMenu actionMode;
    private AnimatedTextView actionModeTitle;
    private AnimatedTextView actionModeSubtitle;
    private SimpleActionBarDoneButton doneButton;

    private FrameLayout searchLayout;
    private EditTextBoldCursor searchField;
    private ImageView searchClearButton;
    private TextView searchCaptionView;
    private LinearLayout searchFieldLayout;
    private ImageView searchCloseButton;
    private View searchCloseAnchor;
    /** The search opened with its close button on a circle of its own, grown out of {@link #searchCloseAnchor}. */
    private boolean searchCloseCircle;
    private final RectF searchCloseRect = new RectF();
    private LinearLayout searchFilterLayout;
    private final ArrayList<FiltersView.MediaFilterData> searchFilters = new ArrayList<>();
    private SimpleActionBarMenuItem searchItem;
    private CharSequence searchFieldHint;
    private CharSequence pendingSearchFieldText;
    private boolean searchFieldVisible;

    private boolean actionModeVisible;

    private BlurredBackgroundDrawable glassBack;
    private BlurredBackgroundDrawable glassMenu;
    private BlurredBackgroundDrawable glassDone;
    private BlurredBackgroundDrawable glassSearchClose;
    /** The title on glass of its own, see {@link #setTitleGlass}. */
    private BlurredBackgroundDrawable glassTitle;
    private boolean titleGlass;
    // the glass is there while the title is a button (its menu), it fades in and out with that
    private final AnimatedFloat titleGlassAlpha = new AnimatedFloat(this, 0, DURATION, CubicBezierInterpolator.EASE_OUT_QUINT);
    private float glassMenuRadius = -1;
    private BlurredBackgroundDrawableViewFactory glassFactory;
    private BlurredBackgroundColorProvider glassColorProvider;
    /** The glass of the buttons over a colored header (a profile); the menus stay on {@link #glassColorProvider}. */
    @Nullable
    private BlurredBackgroundColorProvider buttonsGlassColorProvider;
    /** The glass of the buttons when they have their own source, e.g. made like the buttons of a profile. */
    @Nullable
    private BlurredBackgroundDrawableViewFactory buttonsGlassFactory;

    private Utilities.Callback0Return<SimpleActionBarMenuOverlay> menuOverlayProvider;
    private SimpleActionBarMenuOverlay openMenuOverlay;
    private ActionBarMenuItem openMenuItem;

    private final BoolAnimator searchAnimator = new BoolAnimator(ANIMATOR_SEARCH, this, CubicBezierInterpolator.EASE_OUT_QUINT, DURATION);
    private final BoolAnimator actionModeAnimator = new BoolAnimator(ANIMATOR_ACTION_MODE, this, CubicBezierInterpolator.EASE_OUT_QUINT, DURATION);
    private final BoolAnimator searchClearAnimator = new BoolAnimator(ANIMATOR_SEARCH_CLEAR, this, CubicBezierInterpolator.EASE_OUT_QUINT, 250);

    private ActionBar.ActionBarMenuOnItemClick actionBarMenuOnItemClick;

    private boolean occupyStatusBar = true;
    private int extraHeight;
    private boolean animationsAllowed;
    private boolean attached;

    private int titleColor, subtitleColor, itemsColor, itemsActionModeColor, itemsBackgroundColor, itemsActionModeBackgroundColor;
    private boolean hasCustomTitleColor, hasCustomSubtitleColor, hasCustomItemsColor, hasCustomItemsActionModeColor, hasCustomItemsBackgroundColor, hasCustomItemsActionModeBackgroundColor;

    public SimpleActionBar(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setClipChildren(false);
        setWillNotDraw(false);
        resolveColors();

        titleLayout = new TitleLayout(context);
        addView(titleLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

        backButton = new BackButtonView(context);
        backButton.setVisibility(GONE);
        backButton.setContentDescription(LocaleController.getString(R.string.AccDescrGoBack));
        backButton.setOnClickListener(v -> {
            if (!actionModeVisible && searchFieldVisible) {
                closeSearchField();
                return;
            }
            onItemClick(-1);
        });
        addView(backButton, LayoutHelper.createFrame(46, 46, Gravity.TOP | Gravity.LEFT));
    }

    /* Glass */

    public void setupGlass(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundColorProvider colorProvider) {
        glassFactory = factory;
        glassColorProvider = colorProvider;
        createButtonsGlass();
    }

    private void createButtonsGlass() {
        final BlurredBackgroundDrawableViewFactory factory = buttonsGlassFactory != null ? buttonsGlassFactory : glassFactory;
        if (factory == null) {
            return;
        }
        final BlurredBackgroundColorProvider buttonsColors = buttonsGlassColorProvider != null ? buttonsGlassColorProvider : glassColorProvider;
        glassBack = factory.create(this).setColorProvider(buttonsColors).setRadius(dp(23)).setPadding(dp(6));
        glassMenu = factory.create(this).setColorProvider(buttonsColors).setRadius(dp(23)).setPadding(dp(6));
        glassDone = factory.create(this).setColorProvider(buttonsColors).setRadius(dp(23)).setPadding(dp(6));
        glassSearchClose = factory.create(this).setColorProvider(buttonsColors).setRadius(dp(23)).setPadding(dp(6));
        glassTitle = titleGlass ? factory.create(this).setColorProvider(buttonsColors).setRadius(dp(23)).setPadding(dp(6)) : null;
        glassMenuRadius = dp(23);
        invalidate();
    }

    /**
     * The title on a glass pill like the buttons', for a header over content that is not under a blur (a sheet of
     * photos), while it can be tapped ({@link #setTitleClickListener}); its menu (see {@link #openTitleMenu}) grows out
     * of that glass.
     */
    public void setTitleGlass(boolean value) {
        if (titleGlass != value) {
            titleGlass = value;
            createButtonsGlass();
        }
    }

    /**
     * The back, the done and the menu buttons on glass of their own source, set before {@link #setupGlass};
     * {@link #setMenuGlass} puts the menus on it too, so that they start as the button.
     */
    public void setButtonsGlass(@Nullable BlurredBackgroundDrawableViewFactory factory) {
        buttonsGlassFactory = factory;
        if (glassFactory != null) {
            createButtonsGlass();
        }
    }

    /**
     * The glass color of the back, the done and the menu buttons, e.g. tinted like the content of a colored header.
     * Call {@link #updateButtonsGlassColors()} when its colors change.
     */
    public void setButtonsGlassColorProvider(@Nullable BlurredBackgroundColorProvider provider) {
        buttonsGlassColorProvider = provider;
        final BlurredBackgroundColorProvider colors = provider != null ? provider : glassColorProvider;
        if (glassBack != null) {
            glassBack.setColorProvider(colors);
            glassMenu.setColorProvider(colors);
            glassDone.setColorProvider(colors);
            glassSearchClose.setColorProvider(colors);
        }
        if (glassTitle != null) {
            glassTitle.setColorProvider(colors);
        }
        invalidate();
    }

    public void updateButtonsGlassColors() {
        if (glassBack != null) {
            glassBack.updateColors();
            glassMenu.updateColors();
            glassDone.updateColors();
            glassSearchClose.updateColors();
        }
        if (glassTitle != null) {
            glassTitle.updateColors();
        }
        invalidate();
        if (openMenuOverlay != null) {
            openMenuOverlay.invalidate();
        }
    }

    /** The glass color of the buttons, a menu growing out of the pill starts with it. */
    @Override
    public int getButtonsGlassBackgroundColor() {
        final BlurredBackgroundColorProvider colors = buttonsGlassColorProvider != null ? buttonsGlassColorProvider : glassColorProvider;
        return colors != null ? colors.getBackgroundColor() : 0;
    }

    @Nullable
    private BlurredBackgroundColorProvider menuGlassColorProvider;

    /**
     * The glass color of the menus, when it is not the one of {@link #setupGlass} (a bar whose buttons have a color of
     * their own keeps the simple screens' menus); null: the bar's.
     */
    public void setMenuGlassColorProvider(@Nullable BlurredBackgroundColorProvider provider) {
        menuGlassColorProvider = provider;
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getMenuGlassColorProvider() {
        return menuGlassColorProvider != null ? menuGlassColorProvider : glassColorProvider;
    }

    @Nullable
    @Override
    public BlurredBackgroundColorProvider getButtonsGlassColorProvider() {
        return buttonsGlassColorProvider != null ? buttonsGlassColorProvider : glassColorProvider;
    }

    private boolean menuGlassStroke = true;

    /** Without the stroke of the menus' glass, e.g. over a colored header, where it would vanish at once on closing. */
    public void setMenuGlassStroke(boolean stroke) {
        menuGlassStroke = stroke;
    }

    @Override
    public boolean hasMenuGlassStroke() {
        return menuGlassStroke;
    }

    @Nullable
    private BlurredBackgroundDrawableViewFactory menuGlassFactory;
    @Nullable
    private GlassSourceCrossfade menuGlassSource;

    /**
     * The glass of the menus: the glass of the buttons going over to frosted glass by {@code source}'s progress,
     * see {@link #setMenuGlassFrostedProgress}; without a source the menus are on the glass of the buttons.
     */
    public void setMenuGlass(@Nullable BlurredBackgroundDrawableViewFactory factory, @Nullable GlassSourceCrossfade source) {
        menuGlassFactory = factory;
        menuGlassSource = source;
    }

    /** 0 while a menu is the button's glass, 1 once it is open: its frosted glass. */
    @Override
    public void setMenuGlassFrostedProgress(float progress) {
        if (menuGlassSource != null) {
            menuGlassSource.setProgress(progress);
        }
    }

    /** A new glass drawable of a menu owned by {@code owner}, like the ones of the buttons; null without glass. */
    @Nullable
    @Override
    public BlurredBackgroundDrawable createMenuGlass(View owner) {
        final BlurredBackgroundDrawableViewFactory factory = menuGlassFactory != null ? menuGlassFactory : glassFactory;
        if (factory == null) {
            return null;
        }
        return factory.create(owner).setColorProvider(glassColorProvider).setRadius(dp(23)).setPadding(dp(6));
    }

    /* Menu overlay */

    /** Where the menus open: the overlay of the fragment, see {@link BaseFragment#getSimpleMenuOverlay()}. */
    public void setMenuOverlayProvider(Utilities.Callback0Return<SimpleActionBarMenuOverlay> provider) {
        menuOverlayProvider = provider;
    }

    @Nullable
    SimpleActionBarMenuOverlay getMenuOverlay() {
        return menuOverlayProvider != null ? menuOverlayProvider.run() : null;
    }

    /** The overlay draws the glass of {@code item} while its menu is shown; null when it has closed. */
    @Override
    public void setMenuOverlay(@Nullable SimpleActionBarMenuOverlay overlay, @Nullable ActionBarMenuItem item) {
        openMenuOverlay = overlay;
        openMenuItem = item;
        invalidate();
    }

    /** The overlay showing a menu of this bar, opened or closing. */
    @Nullable
    @Override
    public Theme.ResourcesProvider getMenuResourcesProvider() {
        return resourcesProvider;
    }

    @Nullable
    @Override
    public SimpleActionBarMenuOverlay getOpenMenuOverlay() {
        return openMenuOverlay;
    }

    private boolean isMenuPillInOverlay() {
        return openMenuItem != null && openMenuItem.getParent() == menu;
    }

    /** The menu of the title (see {@link #openTitleMenu}) is shown: the overlay draws the title meanwhile. */
    private boolean isTitleInOverlay() {
        return openMenuOverlay != null && openMenuItem == null;
    }

    /** The menu pill with its buttons, or the title for the title's menu, drawn by the overlay while a menu grows out of it. */
    @Override
    public View getMenuView() {
        return isTitleInOverlay() && titleLayout.titleViews[0] != null ? titleLayout.titleViews[0] : menu;
    }

    /** The title's menu grows down from under the title, centered on it. */
    @Override
    public boolean isMenuCentered(@Nullable ActionBarMenuItem item) {
        return item == null;
    }

    /** A new glass of a menu draws flat for its first frames: the button's glass stays under it meanwhile. */
    @Override
    public boolean keepsButtonGlassUnderMenu() {
        return true;
    }

    /** Without {@link #setTitleGlass} the title has no glass: the glass of its menu fades in around it. */
    @Override
    public boolean hasGlassUnderMenu(@Nullable ActionBarMenuItem item) {
        return item != null || glassTitle != null;
    }

    /**
     * Opens the sub menu of {@code owner}, a button outside of this bar (one floating over a sheet while the bar is
     * hidden), out of {@code item} of the menu, as if it were {@code item}'s own sub menu.
     */
    public void openMenu(SimpleActionBarMenuItem item, ActionBarMenuItem owner) {
        final SimpleActionBarMenuOverlay overlay = getMenuOverlay();
        if (overlay == null) {
            owner.toggleSubMenu();
            return;
        }
        if (overlay.isShown(item) && overlay.isOpened()) {
            overlay.close(true);
            return;
        }
        owner.prepareSubMenu();
        owner.lendSubMenu(overlay, item);
        overlay.open(this, item, owner.getPopupLayout());
    }

    /** Opens {@code content} out of the title, e.g. a list of albums for the title that names the shown one. */
    public void openTitleMenu(ActionBarPopupWindow.ActionBarPopupWindowLayout content) {
        final SimpleActionBarMenuOverlay overlay = getMenuOverlay();
        if (overlay == null || titleLayout.titleViews[0] == null || getTitlesAlpha() <= 0) {
            return;
        }
        if (overlay.isShown(this) && overlay.isOpened()) {
            overlay.close(true);
            return;
        }
        overlay.open(this, content);
    }

    /**
     * Opens {@code content} (e.g. the layout of an {@link ItemOptions} that is not shown) as the menu of {@code item}
     * of this bar: it grows out of the menu pill like a sub menu, nested swipe back pages included. False without
     * an overlay, then the caller shows it as a popup.
     */
    public boolean openMenu(ActionBarMenuItem item, ActionBarPopupWindow.ActionBarPopupWindowLayout content) {
        final SimpleActionBarMenuOverlay overlay = getMenuOverlay();
        if (overlay == null || item == null || item.getParent() != menu) {
            return false;
        }
        overlay.open(this, item, content);
        return true;
    }

    private int rowHeight = -1;

    /**
     * The header row's height, for a bar that knows its window better than the display does (a sheet's own window);
     * -1, the default, is the action bars' height.
     */
    public void setRowHeight(int rowHeight) {
        if (this.rowHeight != rowHeight) {
            this.rowHeight = rowHeight;
            requestLayout();
            invalidate();
        }
    }

    private int getRowHeight() {
        return rowHeight >= 0 ? rowHeight : ActionBar.getCurrentActionBarHeight();
    }

    public boolean isMenuOverlayOpened() {
        return openMenuOverlay != null && openMenuOverlay.isOpened();
    }

    public void closeMenuOverlay(boolean animated) {
        if (openMenuOverlay != null) {
            openMenuOverlay.close(animated);
        }
    }

    /** The side padding of the title's pill, see {@link #setTitleClickListener}. */
    private static final int TITLE_PILL_PADDING = 18;

    // the text with its arrows (the start of a centered SimpleTextView's content, an arrow before the text included,
    // already counts the view's own x in the title layout)
    private float getTitlePillLeft() {
        return getTitlePillLeft(titleLayout.titleViews[0]);
    }

    private float getTitlePillRight() {
        return getTitlePillRight(titleLayout.titleViews[0]);
    }

    private float getTitlePillLeft(@Nullable SimpleTextView title) {
        return titleLayout.getX() + (title != null ? title.getTextStartX() : titleLayout.getWidth() / 2f) - dp(TITLE_PILL_PADDING);
    }

    private float getTitlePillRight(@Nullable SimpleTextView title) {
        final float textLeft = titleLayout.getX() + (title != null ? title.getTextStartX() : titleLayout.getWidth() / 2f);
        return textLeft + (title != null ? title.getTextWidth() + title.getSideDrawablesSize() : 0) + dp(TITLE_PILL_PADDING);
    }

    /**
     * The glass under {@code item} in this bar's coordinates. Returns true when it is the menu pill:
     * the menu then grows out of the whole pill, and the bar leaves the pill and its buttons to the
     * overlay while the menu is shown. Otherwise (an action mode item) it is the item's circle.
     */
    @Override
    public boolean getMenuItemGlassRect(ActionBarMenuItem item, RectF out) {
        if (item == null) {
            // the title's menu: a pill around the title
            final float cy = getRowTop() + getRowHeight() / 2f, half = dp(23);
            out.set(getTitlePillLeft(), cy - half, getTitlePillRight(), cy + half);
            return true;
        }
        if (item.getParent() == menu && getSearchFactor() == 0 && getActionModeFactor() == 0) {
            computeMenuPill(out);
            return true;
        }
        final float half = dp(23);
        final View itemMenu = (View) item.getParent();
        final float cx = (itemMenu != null ? itemMenu.getX() : 0) + item.getX() + item.getWidth() / 2f;
        final float cy = getRowTop() + getRowHeight() / 2f;
        out.set(cx - half, cy - half, cx + half, cy + half);
        return false;
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        animationsAllowed = attached;

        final int p = dp(6);

        if (glassBack != null && backButton.getVisibility() == VISIBLE && backButton.getAlpha() > 0) {
            final float cx = backButton.getX() + backButton.getWidth() / 2f, cy = backButton.getY() + backButton.getHeight() / 2f;
            final float hw = backButton.getWidth() / 2f * backButton.getScaleX(), hh = backButton.getHeight() / 2f * backButton.getScaleY();
            glassBack.setBounds((int) (cx - hw) - p, (int) (cy - hh) - p, (int) (cx + hw) + p, (int) (cy + hh) + p);
            glassBack.setAlpha((int) (255 * backButton.getAlpha()));
            glassBack.draw(canvas);
        }

        if (glassDone != null && doneButton != null && doneButton.drawsGlass() && doneButton.getVisibility() == VISIBLE && doneButton.getAlpha() > 0) {
            // the scaled button around its pivot (the centre, or the corner it keeps when compact)
            final float cx = getScaledCenter(doneButton.getX(), doneButton.getWidth(), doneButton.getPivotX(), doneButton.getScaleX()), cy = getScaledCenter(doneButton.getY(), doneButton.getHeight(), doneButton.getPivotY(), doneButton.getScaleY());
            final float hw = doneButton.getWidth() / 2f * doneButton.getScaleX(), hh = doneButton.getHeight() / 2f * doneButton.getScaleY();
            glassDone.setBounds((int) (cx - hw) - p, (int) (cy - hh) - p, (int) (cx + hw) + p, (int) (cy + hh) + p);
            glassDone.setAlpha((int) (255 * doneButton.getAlpha()));
            glassDone.draw(canvas);
        }

        // the glass is under a title with a menu: the shown one while it can be tapped, and one fading out with it; when
        // both have it, one pill goes from the old title's width to the new one's
        final float clickable = titleGlassAlpha.set(titleLayout.onClick != null && titleLayout.viewArrows[0] == TITLE_ARROW_MENU);
        if (glassTitle != null) {
            final float layoutAlpha = titleLayout.getVisibility() == VISIBLE ? titleLayout.getAlpha() : 0;
            float weight = 0, left = 0, right = 0;
            for (int i = 0; i < 2; i++) {
                final SimpleTextView title = titleLayout.titleViews[i];
                if (title == null || title.getVisibility() != VISIBLE || (i == 0 ? clickable <= 0 : titleLayout.viewArrows[1] != TITLE_ARROW_MENU)) {
                    continue;
                }
                final float a = title.getAlpha() * (i == 0 ? clickable : 1f);
                if (a > 0) {
                    weight += a;
                    left += a * getTitlePillLeft(title);
                    right += a * getTitlePillRight(title);
                }
            }
            final float alpha = layoutAlpha * Math.min(1f, weight);
            if (weight > 0 && alpha > 0) {
                getMenuItemGlassRect(null, titlePillRect);
                titlePillRect.left = left / weight;
                titlePillRect.right = right / weight;
                glassTitle.setBounds((int) titlePillRect.left - p, (int) titlePillRect.top - p, (int) titlePillRect.right + p, (int) titlePillRect.bottom + p);
                glassTitle.setAlpha(getGlassAlphaUnderMenu(isTitleInOverlay(), (int) (255 * alpha)));
                glassTitle.draw(canvas);
            }
        }

        if (glassMenu != null) {
            final float alpha = computeMenuPill(menuPillRect);
            // a menu growing out of the pill takes over its glass
            final boolean pillInOverlay = isMenuPillInOverlay();
            if (alpha > 0 && menuPillRect.width() > 0) {
                final float radius = menuPillRect.height() / 2f;
                if (Math.abs(radius - glassMenuRadius) > 0.5f) {
                    glassMenuRadius = radius;
                    glassMenu.setRadius(radius);
                }
                glassMenu.setBounds((int) menuPillRect.left - p, (int) menuPillRect.top - p, (int) menuPillRect.right + p, (int) menuPillRect.bottom + p);
                glassMenu.setAlpha(getGlassAlphaUnderMenu(pillInOverlay, (int) (255 * alpha * menuPillAlpha)));
                glassMenu.draw(canvas);
            }
        }

        if (glassSearchClose != null && computeSearchCloseGlass(searchCloseRect)) {
            glassSearchClose.setBounds((int) searchCloseRect.left - p, (int) searchCloseRect.top - p, (int) searchCloseRect.right + p, (int) searchCloseRect.bottom + p);
            glassSearchClose.setAlpha(255);
            glassSearchClose.draw(canvas);
        }

        super.dispatchDraw(canvas);
    }

    /**
     * The alpha of a glass of this bar that a menu grows out of: as it is while the menu's glass fades in over it (a new
     * glass starts flat), then barely visible, so that it stays recorded for when the menu closes into it again.
     */
    private int getGlassAlphaUnderMenu(boolean inOverlay, int alpha) {
        if (!inOverlay || openMenuOverlay == null || openMenuOverlay.getGlassAlpha() < 1f) {
            return alpha;
        }
        return Math.min(1, alpha);
    }

    private final RectF menuPillRect = new RectF(), titlePillRect = new RectF();
    private float menuPillAlpha = 1f;

    /** Fades the menu's glass pill, e.g. with the menu itself when a screen hides its header buttons. */
    public void setMenuPillAlpha(float alpha) {
        if (menuPillAlpha == alpha) return;
        menuPillAlpha = alpha;
        invalidate();
    }

    private final Path occlusionPath = new Path();
    private final RectF occlusionRect = new RectF();

    /** The glass pills over the content: the back and done buttons, the menu's pill, and screens' own glass children. */
    @Override
    public void getScrimOcclusions(Utilities.Callback<Path> shapes) {
        if (glassBack != null && backButton.getVisibility() == VISIBLE && backButton.getAlpha() > 0) {
            addButtonOcclusion(backButton, shapes);
        }
        if (glassDone != null && doneButton != null && doneButton.drawsGlass() && doneButton.getVisibility() == VISIBLE && doneButton.getAlpha() > 0) {
            addButtonOcclusion(doneButton, shapes);
        }
        if (glassMenu != null && computeMenuPill(occlusionRect) > 0 && occlusionRect.width() > 0) {
            occlusionPath.rewind();
            occlusionPath.addRoundRect(occlusionRect, occlusionRect.height() / 2f, occlusionRect.height() / 2f, Path.Direction.CW);
            shapes.run(occlusionPath);
        }
        if (glassSearchClose != null && computeSearchCloseGlass(occlusionRect)) {
            occlusionPath.rewind();
            occlusionPath.addRoundRect(occlusionRect, occlusionRect.height() / 2f, occlusionRect.height() / 2f, Path.Direction.CW);
            shapes.run(occlusionPath);
        }
        for (int i = 0, N = getChildCount(); i < N; i++) {
            final View child = getChildAt(i);
            if (isOwnChild(child) || child.getVisibility() != VISIBLE || child.getAlpha() <= 0 || !(child.getBackground() instanceof BlurredBackgroundDrawable)) continue;
            if (child == searchCloseAnchor && searchCloseCircle && getSearchFactor() > 0) continue; // its glass is the close button's now
            occlusionPath.rewind();
            occlusionPath.addPath(((BlurredBackgroundDrawable) child.getBackground()).getPath(), child.getX(), child.getY());
            shapes.run(occlusionPath);
        }
    }

    /** The centre, on one axis, of a view scaled by {@code scale} around {@code pivot}. */
    private static float getScaledCenter(float position, int size, float pivot, float scale) {
        return position + pivot + (size / 2f - pivot) * scale;
    }

    private void addButtonOcclusion(View button, Utilities.Callback<Path> shapes) {
        final float cx = getScaledCenter(button.getX(), button.getWidth(), button.getPivotX(), button.getScaleX()), cy = getScaledCenter(button.getY(), button.getHeight(), button.getPivotY(), button.getScaleY());
        final float hw = button.getWidth() / 2f * button.getScaleX(), hh = button.getHeight() / 2f * button.getScaleY();
        occlusionRect.set(cx - hw, cy - hh, cx + hw, cy + hh);
        occlusionPath.rewind();
        occlusionPath.addRoundRect(occlusionRect, hh, hh, Path.Direction.CW);
        shapes.run(occlusionPath);
    }

    /** Where the glass of the right pill starts. */
    public float getMenuPillLeft() {
        computeMenuPill(menuPillRect);
        return menuPillRect.left;
    }

    /**
     * Visible bounds of the right pill: the menu or the action mode buttons, morphing into the search field.
     * Returns the pill alpha; a pill narrower than a single button shrinks as a circle.
     */
    private float computeMenuPill(RectF rect) {
        final int p = dp(6);
        final float half = dp(23);
        final float cy = getRowTop() + getRowHeight() / 2f;
        final float s = getSearchFactor();
        final float a = getActionModeFactor();
        final float menuWidth = menu != null && menu.getVisibility() != GONE ? menu.getPillWidth() : 0;
        final float modeWidth = actionMode != null ? actionMode.getPillWidth() : 0;
        if (menuWidth <= 0 && modeWidth <= 0) {
            // no button to morph into (the search opens from the screen): the search pill fades in place, shrinking a little
            final float sk = s * (1f - a);
            final float inset = dp(12) * (1f - sk);
            final float hh = half * lerp(0.85f, 1f, sk);
            final float right = getWidth() - p - (searchCloseCircle ? half * 2 + p : 0);
            rect.set(getSearchPillLeft() + inset, cy - hh, right - inset, cy + hh);
            return sk;
        }
        final float width;
        final float fade;
        if (menuWidth <= 0) {
            // no regular menu: the action mode pill fades in place together with its buttons
            width = modeWidth;
            fade = a;
        } else if (modeWidth <= 0) {
            width = menuWidth;
            fade = 1f - a;
        } else {
            width = lerp(menuWidth, modeWidth, a);
            fade = 1f;
        }
        final float sk = s * (1f - a);
        // a pill narrower than a button shrinks as a circle; a fading pill shrinks a little
        final float k = Math.min(1f, width / (half * 2)) * lerp(0.8f, 1f, fade);

        float right = getWidth() - p - getDoneButtonSpace(false);
        float left = right - Math.max(width, half * 2);
        float top = cy - half, bottom = cy + half;
        if (k < 1f) {
            final float cx = (left + right) / 2f;
            final float hw = (right - left) / 2f - half * (1f - k);
            left = cx - hw;
            right = cx + hw;
            top = cy - half * k;
            bottom = cy + half * k;
        }
        rect.set(
            lerp(left, getSearchPillLeft(), sk),
            lerp(top, cy - half, sk),
            lerp(right, getWidth() - p, sk),
            lerp(bottom, cy + half, sk)
        );
        return lerp(Math.min(1f, width / (half * 2)) * fade, 1f, sk);
    }

    @Override
    protected boolean drawChild(@NonNull Canvas canvas, View child, long drawingTime) {
        if (child == menu && isMenuPillInOverlay() || child == titleLayout && isTitleInOverlay()) {
            return false; // the overlay draws the buttons (the title) inside the menu growing out of them
        }
        if (child == searchLayout && getSearchFactor() < 1f) {
            computeMenuPill(menuPillRect);
            canvas.save();
            canvas.clipRect(menuPillRect);
            final boolean result = super.drawChild(canvas, child, drawingTime);
            canvas.restore();
            return result;
        }
        return super.drawChild(canvas, child, drawingTime);
    }

    private float getSearchPillLeft() {
        return hasBackButton() ? dp(6 + 46 + 6) : dp(6);
    }

    /** The glass of the search's own close button, growing out of the anchor's glass. Returns false when not shown. */
    private boolean computeSearchCloseGlass(RectF rect) {
        final float s = getSearchFactor() * (1f - getActionModeFactor());
        if (!searchCloseCircle || s <= 0) {
            return false;
        }
        final int p = dp(6);
        final float half = dp(23);
        final float cy = getRowTop() + getRowHeight() / 2f;
        final float right = getWidth() - p, left = right - half * 2;
        final View anchor = searchCloseAnchor;
        if (anchor != null && anchor.getParent() == this && anchor.getVisibility() != GONE) {
            ((SearchCloseAnchor) anchor).getSearchCloseGlassRect(rect);
            rect.offset(anchor.getX(), anchor.getY());
        } else {
            rect.set(left, cy - half, right, cy + half);
        }
        rect.set(
            lerp(rect.left, left, s),
            lerp(rect.top, cy - half, s),
            lerp(rect.right, right, s),
            lerp(rect.bottom, cy + half, s)
        );
        return true;
    }

    /** Without a back button the close button appears only in action mode. */
    private boolean hasBackButton() {
        return backButton.drawable != null;
    }

    boolean isAnimationsAllowed() {
        return animationsAllowed && attached;
    }

    /* Layout */

    public void setOccupyStatusBar(boolean value) {
        if (occupyStatusBar != value) {
            occupyStatusBar = value;
            requestLayout();
        }
    }

    public boolean getOccupyStatusBar() {
        return occupyStatusBar;
    }

    public void setExtraHeight(int value) {
        if (extraHeight != value) {
            extraHeight = value;
            requestLayout();
        }
    }

    public int getExtraHeight() {
        return extraHeight;
    }

    /** The status bar's height of the bar's own window (a sheet's), -1 for the app's. */
    private int statusBarInset = -1;

    public void setStatusBarInset(int inset) {
        if (statusBarInset != inset) {
            statusBarInset = inset;
            requestLayout();
            invalidate();
        }
    }

    private int getRowTop() {
        return occupyStatusBar ? (statusBarInset >= 0 ? statusBarInset : AndroidUtilities.statusBarHeight) : 0;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int width = MeasureSpec.getSize(widthMeasureSpec);
        final int rowTop = getRowTop();
        final int rowHeight = getRowHeight();
        final int height = rowTop + rowHeight + extraHeight;
        final boolean hasBack = hasBackButton();

        final int buttonTop = rowTop + (rowHeight - dp(46)) / 2;
        setMargins(backButton, dp(6), buttonTop, 0);

        final float menuWidth = menu != null && menu.getVisibility() != GONE ? menu.getTargetPillWidth() : 0;
        final float doneSpace = getDoneButtonSpace(true);
        measureSideChildren(width, height);
        final int titleLeft = Math.max(hasBack ? dp(64) : dp(18), sideChildrenInsets[0]);
        final int titleRight = Math.max(menuWidth > 0 || doneSpace > 0 ? (int) (menuWidth + doneSpace) + dp(6 + 12) : dp(18), sideChildrenInsets[1]);
        titleLayout.setSideInsets(titleLeft, titleRight);
        setMargins(titleLayout, 0, rowTop, 0);
        titleLayout.getLayoutParams().height = rowHeight;

        if (menu != null) {
            setMargins(menu, 0, rowTop, dp(10));
            menu.getLayoutParams().height = rowHeight;
        }
        if (actionMode != null) {
            setMargins(actionMode, 0, rowTop, dp(10));
            actionMode.getLayoutParams().height = rowHeight;
        }
        if (actionModeTitle != null) {
            final float modeWidth = actionMode != null ? actionMode.getTargetPillWidth() : 0;
            final int right = (int) modeWidth + dp(6 + 12);
            if (hasActionModeSubtitle()) {
                setMargins(actionModeTitle, dp(66), rowTop + rowHeight / 2 - dp(22), right);
                actionModeTitle.getLayoutParams().height = dp(22);
                setMargins(actionModeSubtitle, dp(66), rowTop + rowHeight / 2 + dp(1), right);
                actionModeSubtitle.getLayoutParams().height = dp(18);
            } else {
                setMargins(actionModeTitle, dp(66), rowTop, right);
                actionModeTitle.getLayoutParams().height = rowHeight;
            }
        }
        if (searchLayout != null) {
            setMargins(searchLayout, (int) getSearchPillLeft(), buttonTop, dp(6) + (searchCloseCircle ? dp(46 + 6) : 0));
        }
        if (searchCloseButton != null) {
            setMargins(searchCloseButton, 0, buttonTop, dp(6));
        }
        if (doneButton != null) {
            setMargins(doneButton, 0, buttonTop, dp(6));
        }

        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    /** How far the title keeps from the left and the right edge to stay clear of the custom children there. */
    private final int[] sideChildrenInsets = new int[2];

    /**
     * Measures the custom children at a side of the row (a balance, an avatar) into {@link #sideChildrenInsets}, each side
     * on its own: the title stays centered while it fits and moves away from the wider side only when it has to; a
     * full-width child is a different row, not a side.
     */
    private void measureSideChildren(int width, int height) {
        sideChildrenInsets[0] = sideChildrenInsets[1] = 0;
        for (int i = 0, N = getChildCount(); i < N; i++) {
            final View child = getChildAt(i);
            if (isOwnChild(child) || child.getVisibility() == GONE) continue;
            final LayoutParams lp = (LayoutParams) child.getLayoutParams();
            final int horizontal = Gravity.getAbsoluteGravity(lp.gravity, getLayoutDirection()) & Gravity.HORIZONTAL_GRAVITY_MASK;
            if (lp.width == LayoutParams.MATCH_PARENT || horizontal != Gravity.LEFT && horizontal != Gravity.RIGHT) continue;
            measureChildWithMargins(child, MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), 0, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY), 0);
            final int side = horizontal == Gravity.LEFT ? 0 : 1;
            sideChildrenInsets[side] = Math.max(sideChildrenInsets[side], lp.leftMargin + child.getMeasuredWidth() + lp.rightMargin + dp(6));
        }
    }

    private boolean isOwnChild(View child) {
        return child == backButton || child == titleLayout || child == menu || child == actionMode || child == actionModeTitle || child == actionModeSubtitle || child == searchLayout || child == doneButton || child == searchCloseButton;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (doneCompact > 0) {
            // the compact button keeps its right edge: its pivot follows its width
            applyDoneButtonFactors();
        }
        // custom children (buttons added by screens) are centered in the header row, below the status bar
        final int rowTop = getRowTop();
        final int rowHeight = getRowHeight();
        final int width = right - left;
        for (int i = 0, N = getChildCount(); i < N; i++) {
            final View child = getChildAt(i);
            if (isOwnChild(child) || child.getVisibility() == GONE) {
                continue;
            }
            final LayoutParams lp = (LayoutParams) child.getLayoutParams();
            final int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
            final int horizontal = Gravity.getAbsoluteGravity(lp.gravity, getLayoutDirection()) & Gravity.HORIZONTAL_GRAVITY_MASK;
            final int l;
            if (horizontal == Gravity.RIGHT) {
                l = width - w - lp.rightMargin;
            } else if (horizontal == Gravity.CENTER_HORIZONTAL) {
                l = (width - w) / 2 + lp.leftMargin - lp.rightMargin;
            } else {
                l = lp.leftMargin;
            }
            final int t = rowTop + (rowHeight - h) / 2 + lp.topMargin - lp.bottomMargin;
            child.layout(l, t, l + w, t + h);
        }
    }

    private static void setMargins(View view, int left, int top, int right) {
        final MarginLayoutParams lp = (MarginLayoutParams) view.getLayoutParams();
        lp.leftMargin = left;
        lp.topMargin = top;
        lp.rightMargin = right;
    }

    private boolean forceSkipTouches;

    /** Lets touches that miss the buttons through to the content below, e.g. a collapsing header. */
    public void setForceSkipTouches(boolean value) {
        forceSkipTouches = value;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        super.onTouchEvent(event);
        return !forceSkipTouches;
    }

    /* Colors */

    private int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    private void resolveColors() {
        if (!hasCustomTitleColor) titleColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        if (!hasCustomSubtitleColor) subtitleColor = getThemedColor(Theme.key_windowBackgroundWhiteGrayText);
        if (!hasCustomItemsColor) itemsColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        if (!hasCustomItemsActionModeColor) itemsActionModeColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        if (!hasCustomItemsBackgroundColor) itemsBackgroundColor = getThemedColor(Theme.key_listSelector);
        if (!hasCustomItemsActionModeBackgroundColor) itemsActionModeBackgroundColor = getThemedColor(Theme.key_listSelector);
    }

    @Override
    public void updateColors() {
        resolveColors();
        titleLayout.updateColors();
        backButton.updateColors();
        if (menu != null) {
            menu.updateItemsColors();
        }
        if (actionMode != null) {
            actionMode.updateItemsColors();
        }
        if (actionModeTitle != null) {
            actionModeTitle.setTextColor(itemsActionModeColor);
        }
        if (doneButton != null) {
            doneButton.updateColors();
        }
        if (actionModeSubtitle != null) {
            actionModeSubtitle.setTextColor(subtitleColor);
        }
        if (searchField != null) {
            updateSearchColors();
        }
        if (glassBack != null) {
            glassBack.updateColors();
        }
        if (glassMenu != null) {
            glassMenu.updateColors();
        }
        if (glassTitle != null) {
            glassTitle.updateColors();
        }
        invalidate();
    }

    public void setTitleColor(int color) {
        hasCustomTitleColor = true;
        titleColor = color;
        titleLayout.updateColors();
    }

    public void setSubtitleColor(int color) {
        hasCustomSubtitleColor = true;
        subtitleColor = color;
        titleLayout.updateColors();
    }

    public void setItemsColor(int color, boolean isActionMode) {
        if (isActionMode) {
            hasCustomItemsActionModeColor = true;
            itemsActionModeColor = color;
        } else {
            hasCustomItemsColor = true;
            itemsColor = color;
        }
        updateColors();
    }

    public void setItemsBackgroundColor(int color, boolean isActionMode) {
        if (isActionMode) {
            hasCustomItemsActionModeBackgroundColor = true;
            itemsActionModeBackgroundColor = color;
        } else {
            hasCustomItemsBackgroundColor = true;
            itemsBackgroundColor = color;
        }
        updateColors();
    }

    int getItemsColor(boolean isActionMode) {
        return isActionMode ? itemsActionModeColor : itemsColor;
    }

    int getItemsBackgroundColor(boolean isActionMode) {
        return isActionMode ? itemsActionModeBackgroundColor : itemsBackgroundColor;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.didSetNewTheme);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        animationsAllowed = false;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.didSetNewTheme);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didSetNewTheme) {
            updateColors();
        }
    }

    /* Back button */

    public void setBackButtonImage(int resId) {
        setBackButtonDrawable(resId != 0 ? ContextCompat.getDrawable(getContext(), resId).mutate() : null);
    }

    public void setBackButtonDrawable(@Nullable Drawable drawable) {
        backButton.setDrawable(drawable);
        applyFactors();
        requestLayout();
    }

    /** Changes the icon of the back button with a shrink/grow animation; the glass circle stays in place. */
    public void setBackButtonImageAnimated(int resId) {
        final Drawable drawable = ContextCompat.getDrawable(getContext(), resId).mutate();
        final boolean hadBack = hasBackButton();
        backButton.replaceDrawable(drawable);
        if (!hadBack) {
            applyFactors();
            requestLayout();
        }
    }

    public Drawable getBackButtonDrawable() {
        return backButton.drawable;
    }

    public View getBackButton() {
        return backButton;
    }

    public void setBackButtonContentDescription(CharSequence description) {
        backButton.setContentDescription(description);
    }

    /* Title */

    public void setTitle(CharSequence value) {
        titleLayout.setTitle(value);
    }

    public void setTitleAnimated(CharSequence title, boolean fromBottom, long duration) {
        setTitleAnimated(title, fromBottom, duration, CubicBezierInterpolator.EASE_OUT_QUINT);
    }

    public void setTitleAnimated(CharSequence title, boolean fromBottom, long duration, Interpolator interpolator) {
        if (!isAnimationsAllowed()) {
            setTitle(title);
            return;
        }
        titleLayout.setTitleAnimated(title, fromBottom, duration, interpolator);
    }

    /** No arrow at the title. */
    public static final int TITLE_ARROW_NONE = 0;
    /** A drop down after a title that opens a menu (see {@link #openTitleMenu}); on glass with {@link #setTitleGlass}. */
    public static final int TITLE_ARROW_MENU = 1;
    /** A chevron after a title that leads on, e.g. to a preview; plain, never on glass. */
    public static final int TITLE_ARROW_FORWARD = 2;
    /** A chevron before a title that leads back; plain, never on glass. */
    public static final int TITLE_ARROW_BACK = 3;

    /**
     * As {@link #setTitleAnimated(CharSequence, boolean, long)}, the new title with or without the drop down arrow
     * (see {@link #setTitleClickListener}); the old title keeps its own arrow while it fades out.
     */
    public void setTitleAnimated(CharSequence title, boolean arrow, boolean fromBottom, long duration) {
        setTitleAnimated(title, arrow ? TITLE_ARROW_MENU : TITLE_ARROW_NONE, fromBottom, duration);
    }

    /**
     * As {@link #setTitleAnimated(CharSequence, boolean, long)}, the new title with its {@code arrow} (TITLE_ARROW_*);
     * the old title keeps its own arrow, and its glass, while it fades out.
     */
    public void setTitleAnimated(CharSequence title, int arrow, boolean fromBottom, long duration) {
        if (!isAnimationsAllowed()) {
            setTitle(title);
            setTitleClickListener(titleLayout.onClick, arrow);
            return;
        }
        titleLayout.arrow = arrow;
        titleLayout.setTitleAnimated(title, fromBottom, duration, CubicBezierInterpolator.EASE_OUT_QUINT);
        // the incoming view may still carry the arrow of the title it showed before
        titleLayout.applyArrow(0);
    }

    /**
     * A tap on the title calls {@code onClick}, e.g. to {@link #openTitleMenu}; null makes it a plain title again.
     * {@code arrow} puts a drop down arrow after it.
     */
    public void setTitleClickListener(@Nullable Runnable onClick, boolean arrow) {
        setTitleClickListener(onClick, arrow ? TITLE_ARROW_MENU : TITLE_ARROW_NONE);
    }

    /** As {@link #setTitleClickListener(Runnable, boolean)}, with the title's {@code arrow} (TITLE_ARROW_*). */
    public void setTitleClickListener(@Nullable Runnable onClick, int arrow) {
        titleLayout.onClick = onClick;
        invalidate();
        if (titleLayout.arrow != arrow || titleLayout.viewArrows[0] != arrow) {
            titleLayout.arrow = arrow;
            // the shown title; one that fades out keeps its own
            titleLayout.applyArrow(0);
            titleLayout.requestLayout();
        }
    }

    public String getTitle() {
        final CharSequence title = titleLayout.titleViews[0] != null ? titleLayout.titleViews[0].getText() : null;
        return title != null ? title.toString() : null;
    }

    public SimpleTextView getTitleTextView() {
        return titleLayout.titleViews[0];
    }

    /** Second title view, used by {@link #setTitleAnimated}; may be null. */
    public SimpleTextView getTitleTextView2() {
        return titleLayout.titleViews[1];
    }

    public Paint.FontMetricsInt getTitleFontMetricsInt() {
        titleLayout.createTitleView(0);
        return titleLayout.titleViews[0].getTextPaint().getFontMetricsInt();
    }

    public void setSubtitle(CharSequence value) {
        titleLayout.setSubtitle(value);
    }

    /** Changes a shown subtitle with a short slide and fade, e.g. a counter; shows or hides it at once. */
    public void setSubtitleAnimated(CharSequence value) {
        if (!isAnimationsAllowed()) {
            setSubtitle(value);
            return;
        }
        titleLayout.setSubtitleAnimated(value);
    }

    public String getSubtitle() {
        return titleLayout.subtitle != null ? titleLayout.subtitle.toString() : null;
    }

    public SimpleTextView getSubtitleTextView() {
        return titleLayout.subtitleView;
    }

    private float titlesAlpha = 1f;

    /** Extra alpha of the title and the subtitle, multiplied by the search and action mode fade. */
    public void setTitlesAlpha(float alpha) {
        if (titlesAlpha != alpha) {
            titlesAlpha = alpha;
            applyFactors();
        }
    }

    public float getTitlesAlpha() {
        return titlesAlpha;
    }

    /* Menu */

    public void setActionBarMenuOnItemClick(ActionBar.ActionBarMenuOnItemClick listener) {
        actionBarMenuOnItemClick = listener;
    }

    public ActionBar.ActionBarMenuOnItemClick getActionBarMenuOnItemClick() {
        return actionBarMenuOnItemClick;
    }

    void onItemClick(int id) {
        if (actionBarMenuOnItemClick != null) {
            actionBarMenuOnItemClick.onItemClick(id);
        }
    }

    boolean canOpenMenu() {
        return actionBarMenuOnItemClick == null || actionBarMenuOnItemClick.canOpenMenu();
    }

    public SimpleActionBarMenu createMenu() {
        if (menu == null) {
            menu = new SimpleActionBarMenu(getContext(), this, false);
            addView(menu, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT));
            applyFactors();
        }
        return menu;
    }

    public SimpleActionBarMenu getMenu() {
        return menu;
    }

    /* Done button */

    /**
     * Creates the confirm button right of the menu. Its color and shape follow the experimental
     * settings; the text ("Save", "Create", "Apply") is shown by the text shape and read by TalkBack.
     * A click on an active button calls the menu listener with {@code id}.
     */
    public SimpleActionBarDoneButton createDoneButton(int id, CharSequence text) {
        return createDoneButton(id, text, null, null);
    }

    /** The same with its own style and shape (null: from the settings), e.g. an accent text button whatever the settings. */
    public SimpleActionBarDoneButton createDoneButton(int id, CharSequence text, @Nullable SimpleActionBarDoneButton.Style style, @Nullable SimpleActionBarDoneButton.Shape shape) {
        if (doneButton == null) {
            doneButton = new SimpleActionBarDoneButton(getContext(), this, id, text,
                style != null ? style : SharedSettings.headerDoneButtonStyle.get(),
                shape != null ? shape : SharedSettings.headerDoneButtonShape.get());
            addView(doneButton, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 46, Gravity.TOP | Gravity.RIGHT));
            applyFactors();
        }
        return doneButton;
    }

    public SimpleActionBarDoneButton getDoneButton() {
        return doneButton;
    }

    /** Removes the done button, e.g. to create it again with another style. */
    public void removeDoneButton() {
        if (doneButton != null) {
            removeView(doneButton);
            doneButton = null;
            applyFactors();
            requestLayout();
        }
    }

    void onDoneButtonFactorChanged() {
        applyFactors();
    }

    /** See {@link #setDoneButtonCompact}. */
    private float doneCompact;
    private int doneCompactHeight, doneCompactTop;

    /**
     * Shrinks the done button, its text and padding with it, towards {@code height} with its top {@code top} under the
     * row's top and its right edge in place: for a header shown in a band lower than its row (a sheet's half state).
     * {@code progress} 0 is the button's own size.
     */
    public void setDoneButtonCompact(float progress, int height, int top) {
        if (doneCompact == progress && doneCompactHeight == height && doneCompactTop == top) {
            return;
        }
        doneCompact = progress;
        doneCompactHeight = height;
        doneCompactTop = top;
        applyDoneButtonFactors();
        invalidate();
    }

    private void applyDoneButtonFactors() {
        if (doneButton == null) {
            return;
        }
        final float hide = (1f - getSearchFactor()) * (1f - getActionModeFactor());
        final float visible = doneButton.getVisibleFactor() * hide;
        setAlphaAndVisibility(doneButton, visible);
        float scale = doneButton.drawsGlass() ? lerp(0.6f, 1f, visible) : lerp(0.8f, 1f, hide * doneButton.getShownFactor());
        if (doneCompact > 0 && doneCompactHeight > 0) {
            // from the right edge and from the compact top: the button stays where the band has room for it
            final int h = dp(46);
            scale *= lerp(1f, Math.min(1f, doneCompactHeight / (float) h), doneCompact);
            doneButton.setPivotX(doneButton.getWidth());
            doneButton.setPivotY(0);
            doneButton.setTranslationY(lerp(0, doneCompactTop - (getRowHeight() - h) / 2f, doneCompact));
        } else if (doneButton.getTranslationY() != 0 || doneButton.getPivotY() == 0 && doneButton.getHeight() > 0) {
            doneButton.setPivotX(doneButton.getWidth() / 2f);
            doneButton.setPivotY(doneButton.getHeight() / 2f);
            doneButton.setTranslationY(0);
        }
        doneButton.setScaleX(scale);
        doneButton.setScaleY(scale);
    }

    /** Width the done button takes from the right edge, including the gap before the menu pill. */
    private float getDoneButtonSpace(boolean target) {
        if (doneButton == null || doneButton.getVisibility() == GONE && target) {
            return 0;
        }
        final float visible = target ? doneButton.getTargetVisibleFactor() : doneButton.getVisibleFactor() * (1f - getSearchFactor()) * (1f - getActionModeFactor());
        return (doneButton.getButtonWidth() + dp(12)) * visible;
    }

    public void onMenuButtonPressed() {
        if (!actionModeVisible && menu != null) {
            menu.onMenuButtonPressed();
        }
    }

    /* Action mode */

    public SimpleActionBarMenu createActionMode() {
        if (actionMode == null) {
            actionMode = new SimpleActionBarMenu(getContext(), this, true);
            addView(actionMode, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT));

            actionModeTitle = new AnimatedTextView(getContext(), true, true, true);
            actionModeTitle.setTextSize(dp(18));
            actionModeTitle.setTypeface(AndroidUtilities.bold());
            actionModeTitle.setTextColor(itemsActionModeColor);
            actionModeTitle.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            actionModeTitle.setEllipsizeByGradient(true);
            actionModeTitle.setAnimationProperties(0.6f, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
            addView(actionModeTitle, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
            applyFactors();
        }
        return actionMode;
    }

    public SimpleActionBarMenu getActionMode() {
        return actionMode;
    }

    public boolean actionModeIsExist() {
        return actionMode != null;
    }

    public AnimatedTextView getActionModeTitle() {
        createActionMode();
        return actionModeTitle;
    }

    public void setActionModeTitle(CharSequence title, boolean animated) {
        createActionMode();
        actionModeTitle.setText(title, animated && isAnimationsAllowed() && actionModeVisible);
    }

    /** Second line under the action mode title, e.g. the number of the selected files; empty to hide. */
    public void setActionModeSubtitle(CharSequence subtitle, boolean animated) {
        createActionMode();
        if (actionModeSubtitle == null) {
            if (TextUtils.isEmpty(subtitle)) {
                return;
            }
            actionModeSubtitle = new AnimatedTextView(getContext(), true, true, true);
            actionModeSubtitle.setTextSize(dp(14));
            actionModeSubtitle.setTextColor(subtitleColor);
            actionModeSubtitle.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            actionModeSubtitle.setEllipsizeByGradient(true);
            actionModeSubtitle.setAnimationProperties(0.35f, 0, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
            addView(actionModeSubtitle, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 18, Gravity.TOP | Gravity.LEFT));
            applyFactors();
        }
        final boolean hadSubtitle = hasActionModeSubtitle();
        actionModeSubtitle.setText(subtitle, animated && isAnimationsAllowed() && actionModeVisible);
        actionModeSubtitle.setTag(TextUtils.isEmpty(subtitle) ? null : 1);
        if (hadSubtitle != hasActionModeSubtitle()) {
            requestLayout();
        }
    }

    private boolean hasActionModeSubtitle() {
        return actionModeSubtitle != null && actionModeSubtitle.getTag() != null;
    }

    public void setActionModeCount(int count, boolean animated) {
        setActionModeTitle(LocaleController.formatNumber(count, ' '), animated);
    }

    public void showActionMode() {
        showActionMode(true);
    }

    public void showActionMode(boolean animated) {
        if (actionMode == null || actionModeVisible) {
            return;
        }
        actionModeVisible = true;
        if (menu != null) {
            menu.hideAllPopupMenus();
        }
        if (searchField != null && searchFieldVisible) {
            AndroidUtilities.hideKeyboard(searchField);
        }
        actionModeAnimator.setValue(true, animated && isAnimationsAllowed());
        applyFactors();
        backButton.setActionMode(true, animated && isAnimationsAllowed());
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needCheckSystemBarColors);
    }

    public void hideActionMode() {
        if (actionMode == null || !actionModeVisible) {
            return;
        }
        actionModeVisible = false;
        actionMode.hideAllPopupMenus();
        actionModeAnimator.setValue(false, isAnimationsAllowed());
        applyFactors();
        backButton.setActionMode(false, isAnimationsAllowed());
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needCheckSystemBarColors);
    }

    public boolean isActionModeShowed() {
        return actionMode != null && actionModeVisible;
    }

    public float getActionModeFactor() {
        return actionModeAnimator.getFloatValue();
    }

    /* Search */

    void setSearchItem(@Nullable SimpleActionBarMenuItem item) {
        if (item == null && searchItem != null && searchFieldVisible) {
            closeSearchField(true);
        }
        searchItem = item;
    }

    private ActionBarMenuItem.ActionBarMenuItemSearchListener getSearchListener() {
        return searchItem != null ? searchItem.getSearchListener() : null;
    }

    public float getSearchFactor() {
        return searchAnimator.getFloatValue();
    }

    public boolean isSearchFieldVisible() {
        return searchFieldVisible;
    }

    public void setSearchFieldHint(CharSequence hint) {
        searchFieldHint = hint;
        if (searchField != null) {
            searchField.setHint(hint);
        }
    }

    public void setSearchFieldText(CharSequence text) {
        if (searchField == null) {
            pendingSearchFieldText = text;
            return;
        }
        searchField.setText(text);
        if (!TextUtils.isEmpty(text)) {
            searchField.setSelection(text.length());
        }
    }

    public EditTextBoldCursor getSearchField() {
        createSearchLayout();
        return searchField;
    }

    public void openSearchField(boolean animated) {
        openSearchField(true, animated);
    }

    public void openSearchField(String text, boolean animated) {
        if (openSearchField(true, animated) && text != null) {
            setSearchFieldText(text);
        }
    }

    public boolean openSearchField(boolean openKeyboard, boolean animated) {
        if (searchItem == null || searchFieldVisible || actionModeVisible) {
            return false;
        }
        final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
        if (listener != null) {
            listener.onPreToggleSearch();
            if (!listener.canToggleSearch()) {
                return false;
            }
        }
        createSearchLayout();
        setSearchCloseCircle(searchCloseAnchor != null && !hasMenuPill());
        searchFieldVisible = true;
        clearSearchFilters();
        if (menu != null) {
            menu.hideAllPopupMenus();
        }
        searchField.setText(pendingSearchFieldText != null ? pendingSearchFieldText : "");
        pendingSearchFieldText = null;
        searchField.requestFocus();
        if (openKeyboard) {
            AndroidUtilities.showKeyboard(searchField);
        }
        updateSearchInterpolator();
        searchAnimator.setValue(true, animated && isAnimationsAllowed());
        applyFactors();
        if (listener != null) {
            listener.onSearchExpand();
        }
        return true;
    }

    public void closeSearchField() {
        closeSearchField(true);
    }

    /**
     * A pill morphing from the menu button moves fast at the start; a pill fading in place (no menu button) needs a
     * softer curve, or it is gone within the first frames.
     */
    private void updateSearchInterpolator() {
        final boolean morphsFromMenu = hasMenuPill();
        searchAnimator.setInterpolator(morphsFromMenu ? CubicBezierInterpolator.EASE_OUT_QUINT : CubicBezierInterpolator.DEFAULT);
        searchAnimator.setDuration(morphsFromMenu ? DURATION : SEARCH_FADE_DURATION);
    }

    private boolean hasMenuPill() {
        return menu != null && menu.getVisibility() != GONE && menu.getPillWidth() > 0;
    }

    /**
     * A screen's button the search's close button grows out of when the bar has no menu button to morph the search
     * from: the search field then ends before a glass circle with the close button, which grows out of the anchor's
     * glass. The anchor must be a child of this bar implementing {@link SearchCloseAnchor}; null to drop it.
     */
    public void setSearchCloseAnchor(@Nullable View anchor) {
        if (anchor != null && !(anchor instanceof SearchCloseAnchor)) {
            throw new IllegalArgumentException("the anchor must implement SearchCloseAnchor");
        }
        if (searchCloseAnchor != null && searchCloseAnchor != anchor) {
            ((SearchCloseAnchor) searchCloseAnchor).setSearchCloseMorph(0f);
            setAlphaAndVisibility(searchCloseAnchor, 1f);
        }
        searchCloseAnchor = anchor;
        applyFactors();
    }

    /** See {@link #setSearchCloseAnchor}. */
    public interface SearchCloseAnchor {
        /** The bounds of the anchor's glass in its own coordinates. */
        void getSearchCloseGlassRect(RectF out);

        /** 0 shows the anchor as is; above 0 the bar draws its glass, the anchor hides its own and fades its content out. */
        void setSearchCloseMorph(float progress);
    }

    private void setSearchCloseCircle(boolean value) {
        if (searchCloseCircle == value) {
            return;
        }
        searchCloseCircle = value;
        searchClearButton.setVisibility(value ? GONE : VISIBLE);
        final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) searchFieldLayout.getLayoutParams();
        lp.rightMargin = dp(value ? 18 : 42);
        searchFieldLayout.setLayoutParams(lp);
        requestLayout();
    }

    public void closeSearchField(boolean closeKeyboard) {
        if (!searchFieldVisible) {
            return;
        }
        final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
        if (listener != null && !listener.canCollapseSearch()) {
            return;
        }
        searchFieldVisible = false;
        searchField.clearFocus();
        if (closeKeyboard) {
            AndroidUtilities.hideKeyboard(searchField);
        }
        updateSearchInterpolator();
        searchAnimator.setValue(false, isAnimationsAllowed());
        applyFactors();
        if (listener != null) {
            for (int i = 0; i < searchFilters.size(); i++) {
                if (searchFilters.get(i).removable) {
                    listener.onSearchFilterCleared(searchFilters.get(i));
                }
            }
        }
        clearSearchFilters();
        if (listener != null) {
            listener.onSearchCollapse();
        }
    }

    /**
     * Whether a back press stays in the header: it closes an open menu or the search field. A closing
     * menu takes it too: a back gesture whose touch has started closing the menu must not leave the screen.
     */
    public boolean hasBackAction() {
        return openMenuOverlay != null || !actionModeVisible && searchFieldVisible;
    }

    /** Closes an open menu or the search field. Returns true if the back press was consumed. */
    public boolean onBackPressed() {
        if (openMenuOverlay != null) {
            closeMenuOverlay(true);
            return true;
        }
        if (!actionModeVisible && searchFieldVisible) {
            closeSearchField();
            return true;
        }
        return false;
    }

    private void createSearchLayout() {
        if (searchLayout != null) {
            return;
        }
        final Context context = getContext();
        searchLayout = new FrameLayout(context);
        searchLayout.setVisibility(INVISIBLE);
        addView(searchLayout, indexOfChild(backButton), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 46, Gravity.TOP | Gravity.LEFT));


        searchFieldLayout = new LinearLayout(context);
        searchFieldLayout.setOrientation(LinearLayout.HORIZONTAL);
        searchLayout.addView(searchFieldLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.LEFT | Gravity.TOP, 18, 0, 42, 0));

        searchFilterLayout = new LinearLayout(context);
        searchFilterLayout.setOrientation(LinearLayout.HORIZONTAL);
        searchFilterLayout.setClipChildren(false);
        searchFieldLayout.addView(searchFilterLayout, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, Gravity.CENTER_VERTICAL));

        searchCaptionView = new TextView(context);
        searchCaptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        searchCaptionView.setSingleLine(true);
        searchCaptionView.setEllipsize(TextUtils.TruncateAt.END);
        searchCaptionView.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        searchCaptionView.setPadding(0, 0, dp(4), 0);
        searchCaptionView.setVisibility(GONE);
        searchFieldLayout.addView(searchCaptionView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));

        searchField = new EditTextBoldCursor(context) {
            @Override
            public boolean onKeyDown(int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_DEL && length() == 0 && hasRemovableSearchFilters()) {
                    removeLastSearchFilter();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DEL && length() == 0 && isSearchCaptionVisible()) {
                    clearSearchCaption();
                    return true;
                }
                return super.onKeyDown(keyCode, event);
            }
        };
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        searchField.setSingleLine(true);
        searchField.setBackground(null);
        searchField.setPadding(0, 0, 0, 0);
        searchField.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        searchField.setInputType(searchField.getInputType() | EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchField.setImeOptions(EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_ACTION_SEARCH);
        searchField.setTextIsSelectable(false);
        searchField.setCursorSize(dp(20));
        searchField.setCursorWidth(1.5f);
        if (searchFieldHint != null) {
            searchField.setHint(searchFieldHint);
        }
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || event != null && (event.getAction() == KeyEvent.ACTION_UP && event.getKeyCode() == KeyEvent.KEYCODE_SEARCH || event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                AndroidUtilities.hideKeyboard(searchField);
                final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
                if (listener != null) {
                    listener.onSearchPressed(searchField);
                }
            }
            return false;
        });
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                checkSearchClearButton();
                final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
                if (listener != null) {
                    listener.onTextChanged(searchField);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
        searchFieldLayout.addView(searchField, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f));

        searchClearButton = new ImageView(context);
        searchClearButton.setScaleType(ImageView.ScaleType.CENTER);
        searchClearButton.setImageResource(R.drawable.ic_close_white);
        searchClearButton.setContentDescription(LocaleController.getString(R.string.ClearButton));
        searchClearButton.setOnClickListener(v -> {
            if (searchField.length() != 0) {
                searchField.setText("");
            } else if (hasRemovableSearchFilters()) {
                while (hasRemovableSearchFilters()) {
                    removeLastSearchFilter();
                }
            } else if (isSearchCaptionVisible()) {
                clearSearchCaption();
            }
            searchField.requestFocus();
            AndroidUtilities.showKeyboard(searchField);
        });
        searchLayout.addView(searchClearButton, LayoutHelper.createFrame(42, 42, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 2, 0));

        // the close button on a glass circle of its own, see setSearchCloseAnchor: clears the query, then closes
        searchCloseButton = new ImageView(context);
        searchCloseButton.setScaleType(ImageView.ScaleType.CENTER);
        searchCloseButton.setImageResource(R.drawable.ic_close_white);
        searchCloseButton.setContentDescription(LocaleController.getString(R.string.Close));
        searchCloseButton.setVisibility(GONE);
        searchCloseButton.setOnClickListener(v -> {
            if (searchField.length() != 0) {
                searchField.setText("");
            } else if (isSearchCaptionVisible()) {
                clearSearchCaption();
            } else {
                closeSearchField();
            }
        });
        addView(searchCloseButton, LayoutHelper.createFrame(46, 46, Gravity.TOP | Gravity.RIGHT));

        updateSearchColors();
        checkSearchClearButton();
        onFactorChanged(ANIMATOR_SEARCH_CLEAR, searchClearAnimator.getFloatValue(), 0, null);
    }

    private void updateSearchColors() {
        searchField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchCaptionView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        searchField.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHighlightColor(getThemedColor(Theme.key_chat_inTextSelectionHighlight));
        searchField.setHandlesColor(getThemedColor(Theme.key_chat_TextSelectionCursor));
        // the clear button is as bright as the back and the close buttons
        searchClearButton.setColorFilter(new PorterDuffColorFilter(itemsColor, PorterDuff.Mode.SRC_IN));
        searchClearButton.setBackground(Theme.createSelectorDrawable(itemsBackgroundColor, 1));
        searchCloseButton.setColorFilter(new PorterDuffColorFilter(itemsColor, PorterDuff.Mode.SRC_IN));
        searchCloseButton.setBackground(Theme.createSelectorDrawable(itemsBackgroundColor, 1));
    }

    /** A non editable prefix of the search query, e.g. the selected color; null to hide. */
    public void setSearchFieldCaption(CharSequence caption) {
        createSearchLayout();
        searchCaptionView.setText(caption);
        searchCaptionView.setVisibility(TextUtils.isEmpty(caption) ? GONE : VISIBLE);
        checkSearchClearButton();
    }

    private boolean isSearchCaptionVisible() {
        return searchCaptionView != null && searchCaptionView.getVisibility() == VISIBLE;
    }

    /* Search filters: chips before the query, e.g. the type of the files searched for */

    public void setSearchFilter(FiltersView.MediaFilterData filter) {
        createSearchLayout();
        searchFilters.add(filter);
        onSearchFiltersChanged();
    }

    public void removeSearchFilter(FiltersView.MediaFilterData filter) {
        if (filter.removable && searchFilters.remove(filter)) {
            onSearchFiltersChanged();
        }
    }

    public void clearSearchFilters() {
        for (int i = searchFilters.size() - 1; i >= 0; i--) {
            if (searchFilters.get(i).removable) {
                searchFilters.remove(i);
            }
        }
        onSearchFiltersChanged();
    }

    private boolean hasRemovableSearchFilters() {
        for (int i = 0; i < searchFilters.size(); i++) {
            if (searchFilters.get(i).removable) {
                return true;
            }
        }
        return false;
    }

    /** Backspace in an empty query: the last chip is marked first, the next press removes it. */
    private void removeLastSearchFilter() {
        for (int i = searchFilters.size() - 1; i >= 0; i--) {
            final FiltersView.MediaFilterData filter = searchFilters.get(i);
            if (filter.removable) {
                removeSearchFilterByUser(filter);
                return;
            }
        }
    }

    private void removeSearchFilterByUser(FiltersView.MediaFilterData filter) {
        removeSearchFilter(filter);
        final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
        if (listener != null) {
            listener.onSearchFilterCleared(filter);
            listener.onTextChanged(searchField);
        }
    }

    private void onSearchFiltersChanged() {
        if (searchFilterLayout == null) {
            return;
        }
        for (int i = searchFilterLayout.getChildCount() - 1; i >= 0; i--) {
            final ActionBarMenuItem.SearchFilterView view = (ActionBarMenuItem.SearchFilterView) searchFilterLayout.getChildAt(i);
            if (!searchFilters.contains(view.getFilter())) {
                searchFilterLayout.removeViewAt(i);
            }
        }
        for (int i = 0; i < searchFilters.size(); i++) {
            final FiltersView.MediaFilterData filter = searchFilters.get(i);
            if (findSearchFilterView(filter) != null) {
                continue;
            }
            final ActionBarMenuItem.SearchFilterView view = filter.reaction != null
                ? new ActionBarMenuItem.ReactionFilterView(getContext(), resourcesProvider, false)
                : new ActionBarMenuItem.SearchFilterView(getContext(), resourcesProvider, false);
            view.setData(filter);
            view.setOnClickListener(v -> {
                if (!view.getFilter().removable) {
                    return;
                }
                if (!view.isSelectedForDelete()) {
                    view.setSelectedForDelete(true);
                } else {
                    removeSearchFilterByUser(view.getFilter());
                }
            });
            searchFilterLayout.addView(view, i, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT, 0, 0, 6, 0));
        }
        // the last chip is shown in full, the ones before it as icons
        for (int i = 0; i < searchFilterLayout.getChildCount(); i++) {
            ((ActionBarMenuItem.SearchFilterView) searchFilterLayout.getChildAt(i)).setExpanded(i == searchFilterLayout.getChildCount() - 1);
        }
        checkSearchClearButton();
    }

    @Nullable
    private ActionBarMenuItem.SearchFilterView findSearchFilterView(FiltersView.MediaFilterData filter) {
        for (int i = 0; i < searchFilterLayout.getChildCount(); i++) {
            final ActionBarMenuItem.SearchFilterView view = (ActionBarMenuItem.SearchFilterView) searchFilterLayout.getChildAt(i);
            if (view.getFilter() == filter) {
                return view;
            }
        }
        return null;
    }

    private void clearSearchCaption() {
        final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
        if (listener != null && !listener.canClearCaption()) {
            return;
        }
        searchCaptionView.setVisibility(GONE);
        checkSearchClearButton();
        if (listener != null) {
            listener.onCaptionCleared();
        }
    }

    private void checkSearchClearButton() {
        if (searchField == null) {
            return;
        }
        final ActionBarMenuItem.ActionBarMenuItemSearchListener listener = getSearchListener();
        final boolean visible = searchField.length() > 0 || isSearchCaptionVisible() && (listener == null || listener.showClearForCaption())
            || hasRemovableSearchFilters() || listener != null && listener.forceShowClear();
        searchClearAnimator.setValue(visible, isAnimationsAllowed() && searchFieldVisible);
        searchClearButton.setEnabled(visible);
    }

    /* Animations */

    @Override
    public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
        if (id == ANIMATOR_SEARCH_CLEAR) {
            if (searchClearButton != null) {
                searchClearButton.setAlpha(factor);
                searchClearButton.setScaleX(0.5f + 0.5f * factor);
                searchClearButton.setScaleY(0.5f + 0.5f * factor);
                // with its own close button the search has no clear button inside the field
                searchClearButton.setVisibility(searchCloseCircle ? GONE : factor > 0 ? VISIBLE : INVISIBLE);
            }
            return;
        }
        applyFactors();
    }

    private void applyFactors() {
        final float s = getSearchFactor();
        final float a = getActionModeFactor();
        final float sk = s * (1f - a);

        final float titleAlpha = (1f - s) * (1f - a) * titlesAlpha;
        final float titleScale = lerp(1f, 0.94f, Math.max(s, a));
        setAlphaAndVisibility(titleLayout, titleAlpha);
        titleLayout.setScaleX(titleScale);
        titleLayout.setScaleY(titleScale);

        applyDoneButtonFactors();
        if (menu != null) {
            menu.setTranslationX(-getDoneButtonSpace(false));
            final float menuAlpha = (1f - s) * (1f - a);
            setAlphaAndVisibility(menu, menuAlpha);
            final float scale = lerp(0.7f, 1f, menuAlpha);
            menu.setPivotX(menu.getWidth() - dp(19));
            menu.setPivotY(menu.getHeight() / 2f);
            menu.setScaleX(scale);
            menu.setScaleY(scale);
        }
        // custom children (screen buttons, avatars) behave like the menu
        final float customAlpha = (1f - s) * (1f - a);
        for (int i = 0, N = getChildCount(); i < N; i++) {
            final View child = getChildAt(i);
            if (isOwnChild(child) || child.getVisibility() == GONE) continue;
            if (child == searchCloseAnchor) {
                // the anchor's glass becomes the search's close button: the anchor hides it and fades its content
                final float morph = searchCloseCircle ? sk : 0f;
                ((SearchCloseAnchor) child).setSearchCloseMorph(morph);
                if (searchCloseCircle) {
                    setAlphaAndVisibility(child, morph >= 1f ? 0f : 1f);
                    continue;
                }
            }
            setAlphaAndVisibility(child, customAlpha);
        }
        if (actionMode != null) {
            setAlphaAndVisibility(actionMode, a);
            final float scale = lerp(0.7f, 1f, a);
            actionMode.setPivotX(actionMode.getWidth() - dp(19));
            actionMode.setPivotY(actionMode.getHeight() / 2f);
            actionMode.setScaleX(scale);
            actionMode.setScaleY(scale);
        }
        if (actionModeTitle != null) {
            setAlphaAndVisibility(actionModeTitle, a);
            actionModeTitle.setTranslationX(-dp(16) * (1f - a));
        }
        if (actionModeSubtitle != null) {
            setAlphaAndVisibility(actionModeSubtitle, a);
            actionModeSubtitle.setTranslationX(-dp(16) * (1f - a));
        }
        if (searchCloseButton != null) {
            final float c = searchCloseCircle ? sk : 0f;
            setAlphaAndVisibility(searchCloseButton, c);
            searchCloseButton.setScaleX(lerp(0.5f, 1f, c));
            searchCloseButton.setScaleY(lerp(0.5f, 1f, c));
        }
        if (searchLayout != null) {
            setAlphaAndVisibility(searchLayout, sk);
            computeMenuPill(menuPillRect);
            searchLayout.setTranslationX(Math.max(0, menuPillRect.left - getSearchPillLeft()));
        }
        if (hasBackButton()) {
            backButton.setVisibility(VISIBLE);
            backButton.setAlpha(1f);
            backButton.setScaleX(1f);
            backButton.setScaleY(1f);
        } else {
            backButton.setVisibility(a > 0 ? VISIBLE : GONE);
            backButton.setAlpha(a);
            backButton.setScaleX(lerp(0.6f, 1f, a));
            backButton.setScaleY(lerp(0.6f, 1f, a));
        }
        backButton.invalidate();
        invalidate();
    }

    private static void setAlphaAndVisibility(View view, float alpha) {
        view.setAlpha(alpha);
        view.setVisibility(alpha > 0 ? VISIBLE : INVISIBLE);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        backButton.setEnabled(enabled);
        if (menu != null) {
            menu.setEnabled(enabled);
        }
        if (doneButton != null) {
            doneButton.setEnabled(enabled);
        }
    }

    /* Back button view: crossfades its icon with a cross in action mode */

    private class BackButtonView extends View implements FactorAnimator.Target {
        private Drawable drawable;
        private Drawable replacedDrawable;
        private final Drawable closeDrawable;
        private final BoolAnimator closeAnimator = new BoolAnimator(0, this, CubicBezierInterpolator.EASE_OUT_QUINT, DURATION);
        private final FactorAnimator replaceAnimator = new FactorAnimator(1, this, CubicBezierInterpolator.EASE_OUT_QUINT, DURATION, 1f);

        BackButtonView(Context context) {
            super(context);
            closeDrawable = ContextCompat.getDrawable(context, R.drawable.ic_ab_close).mutate();
            updateColors();
        }

        void setDrawable(Drawable drawable) {
            replaceAnimator.cancel();
            replaceAnimator.forceFactor(1f);
            replacedDrawable = null;
            if (this.drawable != null) {
                this.drawable.setCallback(null);
            }
            this.drawable = drawable;
            if (drawable != null) {
                drawable.setCallback(this);
                if (!actionModeVisible) {
                    closeAnimator.setValue(false, false);
                }
            }
            updateColors();
            invalidate();
        }

        /** The old icon shrinks away and the new one grows in its place, the glass circle stays. */
        void replaceDrawable(Drawable drawable) {
            if (this.drawable == null || !isAnimationsAllowed()) {
                setDrawable(drawable);
                return;
            }
            final Drawable old = this.drawable;
            setDrawable(drawable);
            replacedDrawable = old;
            replaceAnimator.forceFactor(0f);
            replaceAnimator.animateTo(1f);
        }

        @Override
        protected boolean verifyDrawable(@NonNull Drawable who) {
            return who == drawable || who == replacedDrawable || super.verifyDrawable(who);
        }

        void updateColors() {
            setBackground(Theme.createSelectorDrawable(itemsBackgroundColor, 1));
            if (drawable instanceof BackDrawable) {
                ((BackDrawable) drawable).setColor(itemsColor);
                ((BackDrawable) drawable).setRotatedColor(itemsActionModeColor);
            } else if (drawable instanceof MenuDrawable) {
                ((MenuDrawable) drawable).setIconColor(itemsColor);
            } else if (drawable != null) {
                drawable.setColorFilter(new PorterDuffColorFilter(itemsColor, PorterDuff.Mode.SRC_IN));
            }
            closeDrawable.setColorFilter(new PorterDuffColorFilter(itemsActionModeColor, PorterDuff.Mode.SRC_IN));
            invalidate();
        }

        void setActionMode(boolean value, boolean animated) {
            if (drawable == null) {
                // the close button is shown alone: it scales in and out with the action mode
                if (value) {
                    closeAnimator.setValue(true, false);
                }
                return;
            }
            if (drawable instanceof BackDrawable) {
                ((BackDrawable) drawable).setRotation(value ? 1 : 0, animated);
                return;
            }
            closeAnimator.setValue(value, animated);
        }

        @Override
        public void onFactorChanged(int id, float factor, float fraction, FactorAnimator callee) {
            invalidate();
        }

        @Override
        public void onFactorChangeFinished(int id, float finalFactor, FactorAnimator callee) {
            if (id == 1 && finalFactor == 1f) {
                replacedDrawable = null;
            }
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            final float f = closeAnimator.getFloatValue();
            final float r = replaceAnimator.getFactor();
            if (replacedDrawable != null && r < 0.5f) {
                drawCentered(canvas, replacedDrawable, cx, cy, (1f - f) * (1f - r * 2f), 0);
            } else if (drawable != null && f < 1f) {
                drawCentered(canvas, drawable, cx, cy, (1f - f) * Math.min(1f, (r - 0.5f) * 2f + (replacedDrawable == null ? 1f : 0f)), -90f * f);
            }
            if (f > 0f) {
                drawCentered(canvas, closeDrawable, cx, cy, f, 90f * (1f - f));
            }
        }

        private void drawCentered(Canvas canvas, Drawable d, float cx, float cy, float alpha, float rotation) {
            int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
            if (w <= 0 || h <= 0) {
                w = h = dp(24);
            }
            // some drawables (BackDrawable) ignore their bounds, so the canvas is moved instead
            d.setBounds(0, 0, w, h);
            d.setAlpha((int) (255 * alpha));
            canvas.save();
            canvas.rotate(rotation, cx, cy);
            final float scale = lerp(0.6f, 1f, alpha);
            canvas.scale(scale, scale, cx, cy);
            canvas.translate(cx - w / 2f, cy - h / 2f);
            d.draw(canvas);
            canvas.restore();
        }

        @Override
        public void setAlpha(float alpha) {
            super.setAlpha(alpha);
            SimpleActionBar.this.invalidate();
        }

        @Override
        public void setTranslationX(float translationX) {
            super.setTranslationX(translationX);
            SimpleActionBar.this.invalidate();
        }
    }

    /* Title and subtitle, centered between the back button and the menu */

    private class TitleLayout extends FrameLayout {
        final SimpleTextView[] titleViews = new SimpleTextView[2];
        SimpleTextView subtitleView;
        /** The previous subtitle while it slides out, see {@link #setSubtitleAnimated}. */
        SimpleTextView subtitleOutView;
        CharSequence subtitle;
        private int leftInset, rightInset;
        Runnable onClick;
        /** The arrow of the title set next (TITLE_ARROW_*). */
        int arrow;
        /** The arrow each title view shows, with {@link #titleViews}: an outgoing title keeps its own. */
        final int[] viewArrows = new int[2];
        private boolean pressed;

        TitleLayout(Context context) {
            super(context);
            setClipChildren(false);
        }

        void applyArrow(int index) {
            final SimpleTextView view = titleViews[index];
            if (view == null) {
                return;
            }
            viewArrows[index] = arrow;
            view.setRightDrawable(null);
            view.setLeftDrawable(null);
            view.setDrawablePadding(dp(4));
            if (arrow == TITLE_ARROW_MENU) {
                final Drawable drawable = ContextCompat.getDrawable(getContext(), R.drawable.ic_arrow_drop_down).mutate();
                drawable.setColorFilter(new PorterDuffColorFilter(titleColor, PorterDuff.Mode.SRC_IN));
                // the triangle without the empty sides of the icon: the title and its pill are centred on what is seen
                view.setRightDrawable(new InsetDrawable(drawable, -dp(7), 0, -dp(7), 0));
                view.setRightDrawableTopPadding(-dp(1));
                view.setDrawablePadding(dp(6));
            } else if (arrow == TITLE_ARROW_FORWARD || arrow == TITLE_ARROW_BACK) {
                final Drawable drawable = ContextCompat.getDrawable(getContext(), arrow == TITLE_ARROW_FORWARD ? R.drawable.attach_arrow_right : R.drawable.attach_arrow_left).mutate();
                drawable.setColorFilter(new PorterDuffColorFilter(titleColor, PorterDuff.Mode.SRC_IN));
                if (arrow == TITLE_ARROW_FORWARD) {
                    view.setRightDrawable(drawable);
                    view.setRightDrawableTopPadding(dp(1));
                } else {
                    view.setLeftDrawable(drawable);
                    view.setLeftDrawableTopPadding(dp(1));
                }
            }
        }

        /** A tap on the title itself, not on the empty row around it. */
        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final SimpleTextView title = titleViews[0];
            if (onClick == null || title == null || title.getVisibility() != VISIBLE) {
                pressed = false;
                return false;
            }
            final float x = event.getX() + getX(), y = event.getY();
            // the pill around the text (see getMenuItemGlassRect), not the whole width the title view takes
            final boolean inside = x >= getTitlePillLeft() && x <= getTitlePillRight() && y >= 0 && y <= getHeight();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressed = inside;
                    return pressed;
                case MotionEvent.ACTION_UP:
                    if (pressed && inside) {
                        playSoundEffect(android.view.SoundEffectConstants.CLICK);
                        onClick.run();
                    }
                    pressed = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    pressed = false;
                    return true;
            }
            return pressed;
        }

        void setSideInsets(int left, int right) {
            if (leftInset != left || rightInset != right) {
                leftInset = left;
                rightInset = right;
                requestLayout();
            }
        }

        void createTitleView(int i) {
            if (titleViews[i] != null) {
                return;
            }
            final SimpleTextView view = new SimpleTextView(getContext());
            view.setGravity(Gravity.CENTER);
            view.setTypeface(AndroidUtilities.bold());
            view.setTextSize(17);
            view.setTextColor(titleColor);
            view.setEmojiColor(titleColor);
            view.setDrawablePadding(dp(4));
            view.setPadding(0, dp(8), 0, dp(8));
            view.setRightDrawableTopPadding(-dp(1));
            titleViews[i] = view;
            if (arrow != TITLE_ARROW_NONE) {
                applyArrow(i);
            }
            addView(view, 0, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));
        }

        void setTitle(CharSequence value) {
            createTitleView(0);
            if (titleViews[1] != null) {
                titleViews[1].animate().cancel();
                titleViews[1].setVisibility(GONE);
            }
            titleViews[0].animate().cancel();
            titleViews[0].setAlpha(1f);
            titleViews[0].setTranslationY(0);
            titleViews[0].setText(value);
            titleViews[0].setVisibility(TextUtils.isEmpty(value) ? INVISIBLE : VISIBLE);
            // a laid out text view keeps its width for a new text (shortened to it): measured again to the new one
            requestLayout();
        }

        void setTitleAnimated(CharSequence value, boolean fromBottom, long duration, Interpolator interpolator) {
            createTitleView(0);
            createTitleView(1);
            final SimpleTextView old = titleViews[0];
            titleViews[0] = titleViews[1];
            titleViews[1] = old;
            final int oldArrow = viewArrows[0];
            viewArrows[0] = viewArrows[1];
            viewArrows[1] = oldArrow;

            final SimpleTextView now = titleViews[0];
            now.animate().cancel();
            now.setText(value);
            now.setVisibility(VISIBLE);
            now.setAlpha(0f);
            now.setTranslationY(fromBottom ? dp(16) : -dp(16));
            now.animate().alpha(1f).translationY(0).setDuration(duration).setInterpolator(interpolator).start();

            old.animate().cancel();
            old.animate().alpha(0f).translationY(fromBottom ? -dp(16) : dp(16)).setDuration(duration).setInterpolator(interpolator)
                .withEndAction(() -> old.setVisibility(GONE)).start();
            requestLayout();
        }

        private SimpleTextView createSubtitleView() {
            final SimpleTextView view = new SimpleTextView(getContext());
            view.setGravity(Gravity.CENTER);
            view.setTextSize(14);
            view.setTextColor(subtitleColor);
            addView(view, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));
            return view;
        }

        void setSubtitle(CharSequence value) {
            subtitle = value;
            if (subtitleOutView != null) {
                subtitleOutView.animate().cancel();
                subtitleOutView.setVisibility(GONE);
            }
            if (subtitleView == null) {
                if (TextUtils.isEmpty(value)) {
                    return;
                }
                subtitleView = createSubtitleView();
            }
            subtitleView.animate().cancel();
            subtitleView.setAlpha(1f);
            subtitleView.setTranslationY(0);
            subtitleView.setText(value);
            subtitleView.setVisibility(TextUtils.isEmpty(value) ? GONE : VISIBLE);
            requestLayout();
        }

        void setSubtitleAnimated(CharSequence value) {
            if (!hasSubtitle() || TextUtils.isEmpty(value) || TextUtils.equals(subtitle, value)) {
                if (!TextUtils.equals(subtitle, value)) {
                    setSubtitle(value);
                }
                return;
            }
            subtitle = value;
            if (subtitleOutView == null) {
                subtitleOutView = createSubtitleView();
            }
            final SimpleTextView out = subtitleView;
            subtitleView = subtitleOutView;
            subtitleOutView = out;

            subtitleView.animate().cancel();
            subtitleView.setText(value);
            subtitleView.setVisibility(VISIBLE);
            subtitleView.setAlpha(0f);
            subtitleView.setTranslationY(dp(6));
            subtitleView.animate().alpha(1f).translationY(0).setDuration(DURATION).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();

            out.animate().cancel();
            out.animate().alpha(0f).translationY(-dp(6)).setDuration(DURATION).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT)
                .withEndAction(() -> out.setVisibility(GONE)).start();
            requestLayout();
        }

        private boolean isSubtitleView(View child) {
            return child == subtitleView || child == subtitleOutView;
        }

        void updateColors() {
            for (int i = 0; i < titleViews.length; i++) {
                final SimpleTextView view = titleViews[i];
                if (view != null) {
                    view.setTextColor(titleColor);
                    view.setEmojiColor(titleColor);
                    // the arrows are the bar's own; a screen's drawables on the title keep their colors
                    if (viewArrows[i] != TITLE_ARROW_NONE) {
                        final Drawable arrowDrawable = viewArrows[i] == TITLE_ARROW_BACK ? view.getLeftDrawable() : view.getRightDrawable();
                        if (arrowDrawable != null) {
                            arrowDrawable.setColorFilter(new PorterDuffColorFilter(titleColor, PorterDuff.Mode.SRC_IN));
                        }
                    }
                }
            }
            if (subtitleView != null) {
                subtitleView.setTextColor(subtitleColor);
            }
            if (subtitleOutView != null) {
                subtitleOutView.setTextColor(subtitleColor);
            }
        }

        private boolean hasSubtitle() {
            return subtitleView != null && subtitleView.getVisibility() != GONE;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int height = MeasureSpec.getSize(heightMeasureSpec);
            final int available = Math.max(0, width - leftInset - rightInset);
            for (SimpleTextView view : titleViews) {
                if (view != null && view.getVisibility() != GONE) {
                    measureToText(view, available, dp(24) + view.getPaddingTop() + view.getPaddingBottom());
                }
            }
            if (hasSubtitle()) {
                measureToText(subtitleView, available, dp(20));
            }
            if (subtitleOutView != null && subtitleOutView.getVisibility() != GONE) {
                measureToText(subtitleOutView, available, dp(20));
            }
            for (int i = 0, N = getChildCount(); i < N; i++) {
                final View child = getChildAt(i);
                if (child != titleViews[0] && child != titleViews[1] && !isSubtitleView(child) && child.getVisibility() != GONE) {
                    measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0);
                }
            }
            setMeasuredDimension(width, height);
        }

        /**
         * A text view as wide as its text with its arrows, at most {@code available} (then it ends with "…"): a view that
         * took the whole width between the insets would center its text there, not in the bar.
         */
        private void measureToText(SimpleTextView view, int available, int maxHeight) {
            final int heightSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            // its text or arrow may have changed since (a laid out view takes them in its old width, shortened): the
            // view's measure cache would give that width back for a spec it has seen
            view.forceLayout();
            view.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), heightSpec);
            final int fit = Math.min(available, view.getPaddingLeft() + view.getTextWidth() + view.getSideDrawablesSize() + view.getPaddingRight());
            if (fit != view.getMeasuredWidth()) {
                view.measure(MeasureSpec.makeMeasureSpec(fit, MeasureSpec.EXACTLY), heightSpec);
            }
        }

        /** Centered in the bar while it fits; else shifted away from the wider side; only then shortened. */
        private int centeredLeft(int width, int viewWidth) {
            return Math.max(leftInset, Math.min((width - viewWidth) / 2, width - rightInset - viewWidth));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            final int width = right - left;
            final int rowHeight = bottom - top;
            final boolean hasSubtitle = hasSubtitle();
            for (SimpleTextView view : titleViews) {
                if (view == null || view.getVisibility() == GONE) {
                    continue;
                }
                final int textTop = hasSubtitle
                    ? (rowHeight / 2 - view.getTextHeight()) / 2 + dp(5)
                    : (rowHeight - view.getTextHeight()) / 2;
                final int l = centeredLeft(width, view.getMeasuredWidth());
                final int t = textTop - view.getPaddingTop();
                view.layout(l, t, l + view.getMeasuredWidth(), t + view.getMeasuredHeight());
            }
            if (hasSubtitle) {
                for (SimpleTextView view : new SimpleTextView[] { subtitleView, subtitleOutView }) {
                    if (view == null || view.getVisibility() == GONE) {
                        continue;
                    }
                    final int textTop = rowHeight / 2 + (rowHeight / 2 - view.getTextHeight()) / 2 - dp(2);
                    final int l = centeredLeft(width, view.getMeasuredWidth());
                    view.layout(l, textTop, l + view.getMeasuredWidth(), textTop + view.getTextHeight());
                }
            }
            for (int i = 0, N = getChildCount(); i < N; i++) {
                final View child = getChildAt(i);
                if (child != titleViews[0] && child != titleViews[1] && !isSubtitleView(child) && child.getVisibility() != GONE) {
                    final LayoutParams lp = (LayoutParams) child.getLayoutParams();
                    final int l = lp.leftMargin;
                    final int t = (rowHeight - child.getMeasuredHeight()) / 2 + lp.topMargin - lp.bottomMargin;
                    child.layout(l, t, l + child.getMeasuredWidth(), t + child.getMeasuredHeight());
                }
            }
        }
    }
}
